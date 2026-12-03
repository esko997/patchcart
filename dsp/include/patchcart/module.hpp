#pragma once

#include "dsp_types.hpp"
#include <atomic>
#include <cstring>

namespace patchcart {

struct ProcessContext {
    float sampleRate = 48000.0f;
    float invSampleRate = 1.0f / 48000.0f;
    int blockSize = BLOCK_SIZE;

    // Input buffers for this module (length blockSize, already summed from all cables).
    // inputConnected[i] tells the module whether any cable is plugged into input i (for normalling).
    const float* inputs[MAX_PORTS]{};
    bool inputConnected[MAX_PORTS]{};

    // Output buffers for this module (length blockSize).
    float* outputs[MAX_PORTS]{};

    // Shared global bus accumulators for BUS·6 modules (6 channels × BLOCK_SIZE)
    float* busWrite[BUS_CHANNELS]{};
    const float* busRead[BUS_CHANNELS]{};

    // Master output destination (only used by OUT_MASTER)
    float* masterL = nullptr;
    float* masterR = nullptr;

    // Scope ring write target (only used by OUT_MASTER)
    float* scopeOut = nullptr;
    int* scopeWriteIdx = nullptr;

    // Shared lock-free WAV recorder (only used by REC_WAV)
    class WavRecorder* recorder = nullptr;

    // Dedicated SCOP·2 dual-trace CRT buffers & live mic input block
    float* crtA = nullptr;
    float* crtB = nullptr;
    int* crtWriteIdx = nullptr;
    const float* micBlock = nullptr;

    // Dedicated 16-channel Mixing Desk buffers (written by DSK·4 modules, summed zero-latency!)
    float* deskIn[DESK_CHANNELS]{};
    const float* deskAuxSendA[2]{};
    const float* deskAuxSendB[2]{};
    float* deskAuxRetA[2]{};
    float* deskAuxRetB[2]{};
};

struct SchmittTrigger {
    bool high = false;
    bool process(float v) noexcept {
        bool rose = false;
        if (!high && v >= GATE_RISE_V) {
            high = true;
            rose = true;
        } else if (high && v <= GATE_FALL_V) {
            high = false;
        }
        return rose;
    }
    void reset() noexcept { high = false; }
};

struct ParamSmoother {
    float current = 0.0f;
    float coeff = 0.08f; // per-block or per-sample smoothing

    void reset(float v) noexcept { current = v; }
    float step(float target) noexcept {
        current += (target - current) * coeff;
        return current;
    }
};

class Module {
public:
    Module(int32_t id, ModuleType type, int numInputs, int numOutputs, int numParams)
        : id_(id), type_(type), numInputs_(numInputs), numOutputs_(numOutputs), numParams_(numParams) {
        for (int i = 0; i < MAX_PARAMS; ++i) {
            params_[i].store(0.0f, std::memory_order_relaxed);
        }
    }
    virtual ~Module() = default;

    int32_t id() const noexcept { return id_; }
    ModuleType type() const noexcept { return type_; }
    int numInputs() const noexcept { return numInputs_; }
    int numOutputs() const noexcept { return numOutputs_; }
    int numParams() const noexcept { return numParams_; }

    // Safe to call from UI thread (lock-free atomic float)
    void setParam(int index, float value) noexcept {
        if (index >= 0 && index < numParams_) {
            params_[index].store(value, std::memory_order_relaxed);
        }
    }
    float getParam(int index) const noexcept {
        if (index >= 0 && index < numParams_) {
            return params_[index].load(std::memory_order_relaxed);
        }
        return 0.0f;
    }

    virtual void reset(float sampleRate) noexcept { (void)sampleRate; }
    virtual void process(const ProcessContext& ctx) noexcept = 0;
    virtual void fillAuxTelemetry(float aux[4]) const noexcept {
        aux[0] = aux[1] = aux[2] = aux[3] = 0.0f;
    }

protected:
    int32_t id_;
    ModuleType type_;
    int numInputs_;
    int numOutputs_;
    int numParams_;
    std::atomic<float> params_[MAX_PARAMS];
};

// PolyBLEP residual for anti-aliased saw & pulse oscillators
inline float polyBlep(float t, float dt) noexcept {
    if (dt <= 0.0f) return 0.0f;
    if (t < dt) {
        t /= dt;
        return t + t - t * t - 1.0f;
    }
    if (t > 1.0f - dt) {
        t = (t - 1.0f) / dt;
        return t * t + t + t + 1.0f;
    }
    return 0.0f;
}

} // namespace patchcart
