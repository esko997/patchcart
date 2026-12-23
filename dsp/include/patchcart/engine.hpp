#pragma once

#include "dsp_types.hpp"
#include "module.hpp"
#include "modules.hpp"
#include "wav_recorder.hpp"
#include "takes.hpp"

#include <atomic>
#include <memory>
#include <mutex>
#include <unordered_map>
#include <vector>

namespace patchcart {

// Compiled, immutable execution plan swapped atomically into the real-time audio thread.
struct CompiledPlan {
    uint32_t generation = 0, midiGeneration = 0;
    std::shared_ptr<const SampleBank> bank, impulse;
    struct Node {
        Module* mod = nullptr;
        int32_t moduleId = -1;
        int numInputs = 0;
        int numOutputs = 0;
        // Flat index into Plan::portBuffers for each input and output port
        int inBufIdx[MAX_PORTS]{};
        int outBufIdx[MAX_PORTS]{};
        bool inConnected[MAX_PORTS]{};
        bool silenceInTail = false;
    };

    struct CopyOp {
        int srcBuf = -1;
        int dstBuf = -1;
        bool isFeedback = false; // true = reads previous block's buffer with rail clamp
    };

    struct CvModOp {
        int srcBuf = -1;
        int paramIdx = 0;
        bool isFeedback = false;
    };

    struct BusTap {
        int busChannel = 0;      // 0..5
        int srcBuf = -1;         // module output feeding this bus channel
    };

    struct BusRecv {
        int busChannel = 0;      // 0..5
        int dstBuf = -1;         // target input receiving this bus channel
        bool isFeedback = false;
    };

    std::vector<Node> order;             // Modules in topological execution order
    std::vector<CopyOp> preModuleCopies; // Organized by module step via offsets below
    std::vector<int> copyOffset;         // size = order.size() + 2
    std::vector<CvModOp> preModuleCvMods;// CV Expander Wing modulation ops per module
    std::vector<int> cvModOffset;        // size = order.size() + 1

    // Backing buffers owned by this plan (no RT allocations!)
    // Total buffers = total output ports + total input ports + BUS_CHANNELS
    bool hasDesk = false;
    int totalBuffers = 0;
    int busBufBase = 0;                  // indices [busBufBase .. busBufBase + BUS_CHANNELS - 1]
    std::vector<float> buffers;          // size = totalBuffers * BLOCK_SIZE (current block)
    // Only summed or feedback inputs need their own mutable buffers.
    std::vector<int> sumBuffers;
    std::vector<float> signedPeaks, heldPeaks;
    float peakL = 0, peakR = 0, heldL = 0, heldR = 0;

    struct BusModuleEntry {
        int32_t moduleId = -1;
        int bank = 0; // 0..BUS_BANKS-1
    };

    // Keep shared ownership of modules alive until plan is retired off the audio thread
    std::vector<std::shared_ptr<Module>> keepAlive;
    // Also map BUS_6 module IDs + banks so telemetry mirrors each bank's 6 channel LEDs accurately
    std::vector<BusModuleEntry> busModules;
};

class Engine {
public:
    explicit Engine(float sampleRate = 48000.0f);
    ~Engine();

    // Non-copyable
    Engine(const Engine&) = delete;
    Engine& operator=(const Engine&) = delete;

    // --- Control / UI thread API (mutex-protected, never blocks RT audio!) ---
    void setSampleRate(float sampleRate);
    float sampleRate() const noexcept { return sampleRate_.load(std::memory_order_relaxed); }

    int32_t addModule(ModuleType type, int32_t requestedId = -1);
    bool removeModule(int32_t moduleId);
    void setParam(int32_t moduleId, int paramIndex, float value);
    void setCvAtten(int32_t moduleId, int paramIndex, float norm01);
    float getParam(int32_t moduleId, int paramIndex) const;

    int32_t addCable(int32_t fromMod, int32_t fromPort, int32_t toMod, int32_t toPort, int32_t requestedId = -1);
    bool removeCable(int32_t cableId);
    bool removeCablesForPort(int32_t modId, int32_t portIdx, bool isOutput);
    void clearPatch();

    // Compiles a new topological execution plan and atomically publishes it to the audio thread.
    void commit();

    // Loads the default Fenix Acid Drift patch (matching the Cartridge mockup).
    void loadDefaultFenixPatch();

    // Reads the latest lock-free UI telemetry snapshot (safe at 60 fps from UI thread).
    EngineTelemetry readTelemetry() const noexcept;
    // Master, scopes and Desk (220), active module records (37 each), take status and MIDI bar (2).
    static constexpr int TELEMETRY_FLOATS = 222 + MAX_MODULES * 37;
    int packTelemetry(float* out, int capacity) const noexcept;

    // Configures output folder for REC·1 stereo 24-bit WAV takes.
    void setRecordingDir(const std::string& dir) { takeDir_ = dir; recorder_.setOutputDirectory(dir); }
    void takeCommand(const std::string& name, int op, int first, int last) { player_.command(takeDir_, name, op, first, last, int(sampleRate())); }
    void takeInfo(float* out) const { player_.poll(out); }
    MidiPort midi;
    bool loadSample(const std::string& path, bool impulse = false);
    int recorderStatus() const { return recorder_.status(); }
    // Only after the audio callback has stopped, including route recovery.
    void streamStopped() {
        recorder_.stop();
        deskRecPrevArm_ = false;
        midi.endGraph();
    }
    std::string lastSavedWavPath() const { return recorder_.lastSavedPath(); }

    // Lock-free clickless master mute (kills all output immediately with ~3ms ramp).
    void setMasterMute(bool muted) noexcept { masterMuted_.store(muted, std::memory_order_relaxed); }
    bool masterMuted() const noexcept { return masterMuted_.load(std::memory_order_relaxed); }

    // Lock-free subtle tactile 3.5 mm jack click SFX (post-recorder: never baked into WAV takes!).
    void triggerJackClick(bool plugIn) noexcept {
        pendingJackClick_.store(plugIn ? 1 : 2, std::memory_order_release);
    }

    // Lock-free Dedicated Mixing Desk control API (16 strips + Master Strip w/ Bus Comp & 24-bit WAV Rec)
    void setDeskChannelParam(int ch, int paramIndex, float value) noexcept;
    void setDeskMasterParam(int paramIndex, float value) noexcept;
    void resetDeskDefaults() noexcept;

    // Configure before the first commit, while the host is stopped.
    void offline(uint32_t seed, float (*stems)[BLOCK_SIZE], int64_t dryFrames) {
        offline_ = true;
        seed_ = seed;
        stems_ = stems;
        dryFrames_ = dryFrames;
    }
    void markSource(int32_t id) { sources_.push_back(id); }

    // --- Real-time audio thread API (ZERO allocations, ZERO locks!) ---
    // Pushes normalized [-1.0, +1.0] mono mic samples into a lock-free SPSC ring (safe from input callback).
    void pushMicSamples(const float* monoSamples, int count) noexcept;

    // Renders `numFrames` interleaved stereo float samples [-1.0, +1.0] into `interleavedOut`.
    void render(float* interleavedOut, int numFrames) noexcept;

    // Helper for benchmarks / tests: process exactly one 32-sample internal block.
    void processBlock(float outL[BLOCK_SIZE], float outR[BLOCK_SIZE], int64_t blockTimeNs=0) noexcept;

private:
    std::shared_ptr<CompiledPlan> buildPlanLocked();
    void processDesk(float* outL, float* outR, float sr) noexcept;
    bool deskWasActive_ = false;
    void processBlockWithPlan(CompiledPlan& plan, float outL[BLOCK_SIZE], float outR[BLOCK_SIZE], int64_t blockTimeNs=0) noexcept;

    bool offline_ = false;
    uint32_t seed_ = 0;
    int64_t dryFrames_ = 0;
    std::vector<int32_t> sources_;
    float (*stems_)[BLOCK_SIZE] = nullptr;
    mutable std::mutex ctrlMutex_;
    std::atomic<float> sampleRate_{ 48000.0f };

    int32_t nextModuleId_ = 1;
    int32_t nextCableId_  = 1;
    std::unordered_map<int32_t, std::shared_ptr<Module>> modules_;
    std::vector<CableSpec> cables_;

    // One audio reader pins its current plan. Only the control thread frees it.
    CompiledPlan* acquirePlan() noexcept;
    std::atomic<CompiledPlan*> pinned_{nullptr};
    std::atomic<CompiledPlan*> activePlan_{ nullptr };
    std::shared_ptr<CompiledPlan> currentOwnedPlan_;
    std::vector<std::shared_ptr<CompiledPlan>> retiredPlans_;

    // Leftover block accumulator when host callback size isn't a multiple of BLOCK_SIZE
    float leftoverL_[BLOCK_SIZE]{};
    float leftoverR_[BLOCK_SIZE]{};
    int leftoverRead_ = BLOCK_SIZE;

    // Oscilloscope ring buffers (audio thread writes, copied to telemetry)
    float scopeRing_[SCOPE_SAMPLES]{};
    int scopeWriteIdx_ = 0;
    float crtRingA_[SCOPE_SAMPLES]{};
    float crtRingB_[SCOPE_SAMPLES]{};
    int crtWriteIdx_ = 0;

    // Lock-free SPSC microphone input ring (AAudio input thread -> audio render thread)
    static constexpr int MIC_RING_SIZE = 4096;
    float micRing_[MIC_RING_SIZE]{};
    std::atomic<uint32_t> micWrite_{ 0 };
    std::atomic<uint32_t> micRead_{ 0 };
    float micBlock_[BLOCK_SIZE]{};

    // Writer never touches the active or reader-pinned slot.
    mutable std::mutex telemetryReaders_;
    mutable std::atomic<int> reading_{-1};
    float cpu_ = 0;
    EngineTelemetry telemetryBuf_[3]{};
    std::atomic<int> telemetryReadIdx_{ 0 };
    uint64_t blockCounter_ = 0;
    mutable std::atomic<uint64_t> displayedFrame_{0};

    // Shared lock-free 24-bit stereo WAV tape recorder (used by REC·1 and DESK Master)
    WavRecorder recorder_;
    std::string takeDir_;
    std::shared_ptr<const SampleBank> bank_, impulse_;
    TakePlayer player_;

    // Dedicated 16-channel Mixing Desk DSP state (zero-allocation, purely additive to OUT·M!)
    struct DeskStripDsp {
        float lpLow = 0.0f;
        float midIc1 = 0.0f, midIc2 = 0.0f;
        float lpHigh = 0.0f;
        float compEnv = 0.0f;
        float peak = 0.0f;
        bool active = false;
    };
    std::atomic<float> deskChParams_[DESK_CHANNELS][DESK_CH_PARAMS]{};
    std::atomic<float> deskMasterParams_[DESK_MASTER_PARAMS]{};
    DeskStripDsp deskStrip_[DESK_CHANNELS]{};
    float deskInBuf_[DESK_CHANNELS][BLOCK_SIZE]{};
    float deskAuxSendA_[2][BLOCK_SIZE]{};
    float deskAuxSendB_[2][BLOCK_SIZE]{};
    float deskAuxRetA_[2][BLOCK_SIZE]{};
    float deskAuxRetB_[2][BLOCK_SIZE]{};
    float deskMasterCompEnv_ = 0.0f;
    float deskMasterPeakL_ = 0.0f;
    float deskMasterPeakR_ = 0.0f;
    bool deskRecPrevArm_ = false;
    float deskRecLastSave_ = 0.0f;

    // Clickless master mute & preset-swap fade-in state
    std::atomic<bool> masterMuted_{ false };
    float muteGain_ = 1.0f;
    uint32_t patchGeneration_ = 0, midiGeneration_ = 0; // control thread
    uint32_t recordingGraph_ = 0, midiGraph_ = 0; // audio thread
    int64_t nextBlockTimeNs_ = 0;
    uint32_t lastSeenGeneration_ = 0;
    float swapGain_ = 1.0f;

    // Tactile jack-plug micro-click transient state (audio thread only, triggered lock-free)
    std::atomic<int> pendingJackClick_{ 0 };
    float clickEnv_ = 0.0f;
    float clickDecay_ = 0.96f;
    float clickPhase1_ = 0.0f;
    float clickPhase2_ = 0.0f;
    float clickInc1_ = 0.0f;
    float clickInc2_ = 0.0f;
    float clickAmp_ = 0.0f;
};

} // namespace patchcart
