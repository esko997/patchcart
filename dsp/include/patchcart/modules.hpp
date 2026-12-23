#pragma once

#include "module.hpp"
#include <memory>
#include <vector>

namespace patchcart {

// ============================================================================
// Phase A Core Modules (0..6)
// ============================================================================
class VcoComplex final : public Module {
public:
    explicit VcoComplex(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float phase_ = 0.0f;
    float subPhase_ = 0.0f;
    float triIntegrator_ = 0.0f;
    ParamSmoother coarseSm_, foldSm_, fmSm_, pwSm_;
};

class VcfSvf final : public Module {
public:
    explicit VcfSvf(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float ic1eq_ = 0.0f;
    float ic2eq_ = 0.0f;
    ParamSmoother cutSm_, resSm_, driveSm_;
};

class EnvFunction final : public Module {
public:
    explicit EnvFunction(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    enum class Stage { IDLE, RISE, FALL };
    Stage stage_ = Stage::IDLE;
    float level_ = 0.0f;
    int eocSamples_ = 0;
    float lastTrigPulse_ = 0.0f;
    SchmittTrigger trig_;
};

class LfoDualNoise final : public Module {
public:
    explicit LfoDualNoise(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float phase_ = 0.0f;
    float heldVal_ = 0.0f;
    void seedRandom(uint32_t seed) noexcept override { rng_[0] ^= seed; }
    uint32_t rng_[4]{ 0x12345678u, 0x9ABCDEF0u, 0xCAFEBABEu, 0x0FEDCBA9u };
    SchmittTrigger rst_;
    float nextNoise() noexcept;
};

class Seq8 final : public Module {
public:
    explicit Seq8(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    int step_ = 0;
    float clockPhase_ = 0.0f;
    int gateSamplesLeft_ = 0;
    SchmittTrigger clkTrig_;
    SchmittTrigger rstTrig_;
};

class BusLink final : public Module {
public:
    explicit BusLink(int32_t id);
    void process(const ProcessContext& ctx) noexcept override;
};

class MasterOut final : public Module {
public:
    explicit MasterOut(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    ParamSmoother lvlSm_;
};

// ============================================================================
// Phase B Fenix II-Inspired Modules (7..17)
// ============================================================================

// 7. VCA·2 — Dual VCA + 4-Ch Mixer
// In:  0=IN1, 1=CV1, 2=IN2, 3=CV2, 4=AUX3, 5=AUX4
// Out: 0=OUT1, 1=OUT2, 2=MIX (all 4 summed)
// Params: 0=LVL1, 1=LVL2, 2=LVL3, 3=LVL4, 4=EXP_CURVE (0=lin, 1=exp)
class VcaMixer final : public Module {
public:
    explicit VcaMixer(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    ParamSmoother sm_[4];
};

// 8. DLY·1 — Stereo BBD / Tape Delay
// In:  0=IN_L, 1=IN_R (normals to IN_L), 2=TIME_CV, 3=FDBK_CV
// Out: 0=OUT_L, 1=OUT_R
// Params: 0=TIME (0..1 -> 15ms..1.1s), 1=FDBK (0..1), 2=MIX (0..1), 3=TONE (0..1), 4=SPREAD (0..1)
class DelayBbd final : public Module {
public:
    explicit DelayBbd(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    static constexpr int MAX_DELAY = 65536; // > 1.3s @ 48kHz
    std::vector<float> bufL_, bufR_;
    int writeIdx_ = 0;
    float lpL_ = 0.0f, lpR_ = 0.0f;
    float modPhase_ = 0.0f;
    ParamSmoother timeSm_, fdbkSm_, mixSm_;
};

// 9. KEYS·1 — Touch Plate / Pad Playable Controller
// In:  none
// Out: 0=V/OCT, 1=GATE (+10V), 2=MOD_X (±5V), 3=MOD_Y (0..+10V)
// Params: 0=NOTE_SEMI (0..24), 1=GATE (0/1), 2=OCT (-2..+2), 3=GLIDE (0..1), 4=PAD_X (0..1), 5=PAD_Y (0..1)
class KeysPad final : public Module {
public:
    explicit KeysPad(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float currentPitchV_ = 0.0f;
    ParamSmoother xSm_, ySm_;
};

// 10. REC·1 — Stereo 24-bit WAV Tape Recorder
// In:  0=IN_L, 1=IN_R (normals to IN_L), 2=GATE_REC
// Out: 0=THRU_L, 1=THRU_R
// Params: 0=REC_ARM (0/1), 1=SAVE_PULSE (incremented to finalize)
class TapeRecorderMod final : public Module {
public:
    explicit TapeRecorderMod(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    bool lastArm_ = false;
    float lastSavePulse_ = 0.0f;
    SchmittTrigger gateTrig_;
    float lastRecSec_ = 0.0f;
    bool lastRecActive_ = false;
    float peakL_ = 0.0f, peakR_ = 0.0f;
};

// 11. VCO·2 — Thru-Zero FM / Hard Sync VCO
// In:  0=V/OCT, 1=TZFM (linear thru-zero), 2=SYNC
// Out: 0=MAIN, 1=SINE, 2=PULSE
// Params: 0=COARSE, 1=TZFM_AMT, 2=SHAPE (0=SIN,1=SAW,2=PLS), 3=FINE
class VcoTzfm final : public Module {
public:
    explicit VcoTzfm(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float phase_ = 0.0f;
    float prevSync_ = 0.0f;
    ParamSmoother coarseSm_, fmSm_;
};

// 12. VCF·2 — 24dB Nonlinear Ladder Filter + 4-Stage Resonant Phaser
// In:  0=IN, 1=CV, 2=RES_CV
// Out: 0=OUT
// Params: 0=CUTOFF, 1=RES, 2=CV_AMT, 3=MODE (0=LADDER24, 1=PHASER), 4=DRIVE
class VcfLadderPhaser final : public Module {
public:
    explicit VcfLadderPhaser(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float s_[4]{};
    float ap_[4]{};
    float phFb_ = 0.0f;
    ParamSmoother cutSm_, resSm_;
};

// 13. ENV·2 — Classic ADSR Envelope
// In:  0=GATE, 1=RETRIG
// Out: 0=ENV (0..+10V), 1=INV (+10..0V)
// Params: 0=A, 1=D, 2=S, 3=R
class EnvAdsr final : public Module {
public:
    explicit EnvAdsr(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    enum class Stage { IDLE, ATTACK, DECAY, SUSTAIN, RELEASE };
    Stage stage_ = Stage::IDLE;
    float level_ = 0.0f;
    SchmittTrigger gate_, retrig_;
};

// 14. FOLD·1 — Multi-Stage Wavefolder + 4-Quadrant Ring Modulator
// In:  0=IN_A, 1=IN_B (ring carrier), 2=FOLD_CV
// Out: 0=FOLD_OUT, 1=RING_OUT
// Params: 0=FOLDS, 1=SYMM, 2=RING_MIX
class FoldRing final : public Module {
public:
    explicit FoldRing(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    ParamSmoother foldSm_, symSm_, ringSm_;
};

// 15. REV·1 — Stereo Spring / Space Reverb (4-line modulated FDN)
// In:  0=IN_L, 1=IN_R (normals to IN_L), 2=MIX_CV
// Out: 0=OUT_L, 1=OUT_R
// Params: 0=DECAY, 1=DAMP, 2=MIX, 3=MODE (0=SPRING, 1=SPACE)
class ReverbSpringSpace final : public Module {
public:
    explicit ReverbSpringSpace(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    static constexpr int LENS[4] = { 1307, 1723, 2111, 2687 };
    std::vector<float> lines_[4];
    int idx_[4]{};
    float damp_[4]{};
    float apBuf_[256]{};
    int apIdx_ = 0;
    ParamSmoother mixSm_, decaySm_;
};

// 16. CLK·D — Clock Divider + Gate Logic + Bernoulli Chance
// In:  0=CLK_IN (normals to internal clock), 1=IN_B (logic), 2=RST
// Out: 0=DIV2, 1=DIV4, 2=DIV8, 3=LOGIC (AND/XOR), 4=CHANCE_A, 5=CHANCE_B
// Params: 0=BPM, 1=PROB (0..1), 2=LOGIC_MODE (0=AND, 1=XOR)
class ClockLogic final : public Module {
public:
    explicit ClockLogic(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    uint32_t count_ = 0;
    float phase_ = 0.0f;
    bool chanceSide_ = false;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x51A7F321u;
    SchmittTrigger clk_, inB_, rst_;
};

// 17. UTIL·1 — Dual Attenuverter + Offset + 1->3 Buffered Mult
// In:  0=IN_A, 1=IN_B, 2=MULT_IN
// Out: 0=OUT_A, 1=OUT_B, 2=MULT_1, 3=MULT_2, 4=MULT_3
// Params: 0=ATTEN_A (0..1 -> -1..+1), 1=OFFS_A (0..1 -> -5..+5V), 2=ATTEN_B, 3=OFFS_B
class UtilAttenMult final : public Module {
public:
    explicit UtilAttenMult(int32_t id);
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    float lastOutA_ = 0.0f;
};

// ============================================================================
// Doepfer A-100 Classic Modules (18..20)
// ============================================================================

// 18. A-151 — Doepfer Sequential Switch (4-step I/O router)
// In:  0=CLK, 1=RST, 2=COM_IN, 3=CH1_IN, 4=CH2_IN, 5=CH3_IN, 6=CH4_IN
// Out: 0=COM_OUT, 1=CH1_OUT, 2=CH2_OUT, 3=CH3_OUT, 4=CH4_OUT
// Params: 0=STEPS (0=2, 1=3, 2=4)
class DoepferA151 final : public Module {
public:
    explicit DoepferA151(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    int step_ = 0;
    SchmittTrigger clk_, rst_;
};

// 19. A-156 — Doepfer Dual 1V/Oct Scale Quantizer
// In:  0=IN_1, 1=TRIG_1 (optional), 2=IN_2
// Out: 0=OUT_1, 1=CHG_TRIG_1, 2=OUT_2
// Params: 0=SCALE (0=CHROM,1=MAJ,2=MIN,3=PENT_MIN,4=DORIAN), 1=ROOT (0..11), 2=OCT_SHIFT (-2..+2)
class DoepferA156 final : public Module {
public:
    explicit DoepferA156(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    float quantizeVolt(float v, int scaleIdx, int rootSemi, float octShift) const noexcept;
    float lastQ1_ = 0.0f;
    int trigSamples_ = 0;
    SchmittTrigger trig1_;
};

// 20. SLW·2 — Dual Slew Limiter
class DoepferA170 final : public Module {
public:
    explicit DoepferA170(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float val1_ = 0.0f;
    float val2_ = 0.0f;
};

// ============================================================================
// Stage 2 Bread-and-Butter Utility, West Coast, CRT & Mic Modules (21..30)
// ============================================================================

// 21. ADD·P — Precision Adder (calibrated 1V/oct summing + octave/semi transpose)
class PrecisionAdder final : public Module {
public:
    explicit PrecisionAdder(int32_t id);
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    float lastOut_ = 0.0f;
};

// 22. SM·4 — 4-Channel Switched Mult (1->4 or 2x 1->2, Latch/Mom + Gate toggles)
class SwitchedMult final : public Module {
public:
    explicit SwitchedMult(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    bool gateState_[4]{ true, true, true, true };
    SchmittTrigger tog_[4];
    float lastParam_[4]{ 1.0f, 1.0f, 1.0f, 1.0f };
};

// 23. LFSR·1 — Generic Linear Feedback Shift Register (slow CV to audio-rate noise)
class LfsrRegister final : public Module {
public:
    explicit LfsrRegister(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    uint16_t reg_ = 0xACE1u;
    float phase_ = 0.0f;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x9E3779B9u;
    SchmittTrigger clk_, rst_;
};

// 24. CXO·1 — West Coast Complex Dual Oscillator (Carrier + Modulator + TZFM + Fold)
class ComplexDualOsc final : public Module {
public:
    explicit ComplexDualOsc(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float carPhase_ = 0.0f;
    float modPhase_ = 0.0f;
    ParamSmoother carSm_, modSm_, idxSm_, foldSm_, symSm_;
};

// 25. LPG·2 — Dual Vactrol Low-Pass Gate (LP / BOTH / VCA)
class DualLpg final : public Module {
public:
    explicit DualLpg(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    struct Chan {
        float env = 0.0f;
        float lp1 = 0.0f;
        float lp2 = 0.0f;
    } ch_[2];
};

// 26. QAD·4 — Quad Cascading AD Envelope Generator
class QuadCascadingAd final : public Module {
public:
    explicit QuadCascadingAd(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    enum class Stage { IDLE, ATTACK, DECAY };
    Stage st_[4]{ Stage::IDLE, Stage::IDLE, Stage::IDLE, Stage::IDLE };
    float lvl_[4]{};
    SchmittTrigger trig_[4];
};

// 27. SCOP·2 — Dual-Trace + XY Lissajous CRT Oscilloscope
class DualCrtScope final : public Module {
public:
    explicit DualCrtScope(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    int decCounter_ = 0;
    float vppA_ = 0.0f, vppB_ = 0.0f;
    float minA_ = 0.0f, maxA_ = 0.0f, minB_ = 0.0f, maxB_ = 0.0f;
    int vppWindow_ = 0;
};

// 28. COMP·1 — Window Comparator + Full/Half Rectifier
class ComparatorRect final : public Module {
public:
    explicit ComparatorRect(int32_t id);
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    bool lastGt_ = false;
    bool lastWin_ = false;
};

// 29. POL·2 — Dual Bipolar Scaler / Polarizer + Sum/Diff
class DualPolarizer final : public Module {
public:
    explicit DualPolarizer(int32_t id);
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    float lastA_ = 0.0f, lastB_ = 0.0f;
};

// 30. MIC·1 — External / Mic Input + Envelope Follower + Gate Extractor
class MicEnvFollower final : public Module {
public:
    explicit MicEnvFollower(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    float env_ = 0.0f;
    bool gate_ = false;
};

// ============================================================================
// Wave 3 Bread-and-Butter, Classic Filters, PLL & DC-Coupled Phaser (31..40)
// ============================================================================

// 31. MIX·4 — 4-Ch Stereo Panning Mixer + Mutes
class StereoMixer4 final : public Module {
public:
    explicit StereoMixer4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    ParamSmoother lvlSm_[4];
    float peaks_[4]{};
};

// 32. EUCL·4 — Quad Euclidean Rhythm Generator
class Euclidean4 final : public Module {
public:
    explicit Euclidean4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    uint32_t stepCount_ = 0;
    float phase_ = 0.0f;
    int pulseLeft_[5]{};
    SchmittTrigger clk_, rst_;
};

// 33. NOIS·1 — Multi-Color Noise + External-Clocked Dual S&H / Track & Hold
class NoiseSampleHold final : public Module {
public:
    explicit NoiseSampleHold(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    void seedRandom(uint32_t seed) noexcept override { rng_[0] ^= seed; }
    uint32_t rng_[4]{ 0x243F6A88u, 0x85A308D3u, 0x13198A2Eu, 0x03707344u };
    float p0_ = 0.0f, p1_ = 0.0f, p2_ = 0.0f;
    float red_ = 0.0f;
    float mPh_[6]{};
    float clkPhase_ = 0.0f;
    float shA_ = 0.0f, shASlew_ = 0.0f, shB_ = 0.0f;
    SchmittTrigger clkA_, clkB_;
    float nextWhite() noexcept;
};

// 34. XFAD·2 — Dual CV Crossfader / Morph Switch
class DualCrossfader final : public Module {
public:
    explicit DualCrossfader(int32_t id);
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    float lastPos_[2]{ 0.5f, 0.5f };
};

// 35. BOOL·4 — Analog & Gate Logic (AND/OR/XOR/MIN/MAX/AVG)
class BoolAnalogLogic final : public Module {
public:
    explicit BoolAnalogLogic(int32_t id);
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    float lastGates_[3]{};
};

// 36. FFB·4 — 4-Band Resonant Fixed Filter Bank
class FixedFilterBank4 final : public Module {
public:
    explicit FixedFilterBank4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float ic1_[4]{};
    float ic2_[4]{};
    ParamSmoother gainSm_[4];
};

// 37. JUN·6 — Warm 24dB OTA Low-Pass + Static HPF + Stereo Chorus
class VcfJune final : public Module {
public:
    explicit VcfJune(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    static constexpr int CH_LEN = 2048;
    float s_[4]{};
    float hpPrevIn_ = 0.0f, hpPrevOut_ = 0.0f;
    std::vector<float> chBuf_;
    int chWrite_ = 0;
    float chPhase_ = 0.0f;
    ParamSmoother cutSm_, resSm_;
};

// 38. SK·20 — Dual Sallen-Key HP + LP Diode-Clipped Screamer
class VcfSk20 final : public Module {
public:
    explicit VcfSk20(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float hp1_ = 0.0f, hp2_ = 0.0f;
    float lp1_ = 0.0f, lp2_ = 0.0f;
    ParamSmoother hpSm_, lpSm_;
};

// 39. PLL·1 — Analog Phase-Locked Loop (4046-style Audio & CV Synth)
class PllSynth final : public Module {
public:
    explicit PllSynth(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    float vcoPhase_ = 0.0f;
    int divCount_ = 0;
    bool fbSq_ = false;
    bool inSq_ = false;
    int pfdState_ = 0; // -1, 0, +1
    float lpfCv_ = 0.0f;
    float errAvg_ = 0.0f;
    bool locked_ = false;
    bool subSq_ = false;
    SchmittTrigger inEdge_, fbEdge_;
};

// 40. PHS·1 — DC-Coupled 4/6/8-Stage VC Resonant Phaser (Audio & CV!)
class VcPhaser final : public Module {
public:
    explicit VcPhaser(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float x1_[8]{};
    float y1_[8]{};
    float fb_ = 0.0f;
    float lfoPhase_ = 0.0f;
    ParamSmoother freqSm_, fbSm_;
};

// ============================================================================
// Wave 4 Joystick Axis, Aliasing Digital, Physics LFO & Utilities (41..52)
// ============================================================================

// 41. JOY·1 — 2D Joystick Axis Generator (4-Quadrant N/S/E/W + Radial + Motion Loop)
class JoystickAxis final : public Module {
public:
    explicit JoystickAxis(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    static constexpr int REC_LEN = 128;
    float recX_[REC_LEN]{};
    float recY_[REC_LEN]{};
    int recCount_ = 0;
    float playPhase_ = 0.0f;
    int recDiv_ = 0;
    bool wasRec_ = false;
    ParamSmoother xSm_, ySm_;
    float curX_ = 0.0f, curY_ = 0.0f;
};

// 42. ALIS·1 — Variable-Clock Aliasing Digital & Chord Oscillator
class AliasDigitalOsc final : public Module {
public:
    explicit AliasDigitalOsc(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float ph_[3]{};
    float dacPhase_ = 0.0f;
    float held_ = 0.0f;
    uint32_t lfsr_ = 0xBEEF1234u;
    ParamSmoother pitchSm_, srSm_, morphSm_;
};

// 43. WOBL·1 — Physics / Chaos Dual-Pendulum LFO
class WobblePhysicsLfo final : public Module {
public:
    explicit WobblePhysicsLfo(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    float phase_ = 0.0f;
    float p1_ = 0.7f, v1_ = 0.0f;
    float p2_ = -0.4f, v2_ = 0.0f;
    float held1_ = 0.0f, held2_ = 0.0f;
    int trigSamples_ = 0;
    float lastOut1_ = 0.0f, lastOut2_ = 0.0f;
    SchmittTrigger sync_;
};

// 44. SLOP·2 — Dual Patch-Programmable Slope Generator (Independent Rise/Fall CV + Logic Mix)
class DualSlopeGen final : public Module {
public:
    explicit DualSlopeGen(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    struct Slope {
        enum class St { IDLE, RISE, FALL } st = St::IDLE;
        float lvl = 0.0f;
        int eorSamples = 0;
        int eocSamples = 0;
        SchmittTrigger trig;
    } ch_[2];
};

// 45. MTX·3 — 3x3 Bipolar Attenuverting Matrix Mixer
class MatrixMixer3 final : public Module {
public:
    explicit MatrixMixer3(int32_t id);
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    float outPk_[3]{};
};

// 46. SHFT·4 — 4-Stage Analog Shift Register
class AnalogShiftReg4 final : public Module {
public:
    explicit AnalogShiftReg4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    float stages_[4]{};
    SchmittTrigger clk_, rst_;
};

// 47. BRST·1 — Ratchet / Bouncing-Ball Burst Generator
class BurstGenerator final : public Module {
public:
    explicit BurstGenerator(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    int hitsLeft_ = 0;
    int totalHits_ = 0;
    float timer_ = 0.0f;
    float curInterval_ = 0.08f;
    int pulseLeft_ = 0;
    int eobLeft_ = 0;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x71C23B19u;
    float lastManual_ = 0.0f;
    SchmittTrigger trig_;
};

// 48. COMB·1 — 1V/Oct Tuned Comb / Karplus-Strong Resonator
class TunedCombResonator final : public Module {
public:
    explicit TunedCombResonator(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    static constexpr int MAX_COMB = 4096;
    std::vector<float> buf_;
    int writeIdx_ = 0;
    float dampState_ = 0.0f;
    ParamSmoother pitchSm_, fbSm_;
};

// 49. CRSH·1 — External-Clockable Sample-Rate & Bit Crusher
class BitSrCrusher final : public Module {
public:
    explicit BitSrCrusher(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float srPhase_ = 0.0f;
    float held_ = 0.0f;
    SchmittTrigger extClk_;
};

// 50. TUN·1 — Chromatic Pitch Tuner + Concert A440 / C4 Reference Sine
class ChromaticTuner final : public Module {
public:
    explicit ChromaticTuner(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    float refPhase_ = 0.0f;
    float prevIn_ = 0.0f;
    int samplesSinceCross_ = 0;
    float lastCrossFrac_ = 0.0f;
    float estHz_ = 0.0f;
    float rms_ = 0.0f;
};

// 51. SEM·12 — State-12 2-Pole Continuously Morphable Filter (LP <-> Notch <-> HP + BP)
class VcfSem12 final : public Module {
public:
    explicit VcfSem12(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float ic1_ = 0.0f, ic2_ = 0.0f;
    ParamSmoother cutSm_, resSm_, morphSm_;
};

// 52. DIO·18 — Acid-18 Asymmetric 18dB Diode Ladder Filter
class VcfDiode18 final : public Module {
public:
    explicit VcfDiode18(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float s_[4]{};
    ParamSmoother cutSm_, resSm_;
};

// ============================================================================
// Wave 5 — 6 All-in-One Synth Voices (53..58) & 6 Esoteric Drum Voices (59..64)
// ============================================================================

// 53. PLUK·1 — Physical Plucked / Bowed String Voice
class VoxPluck final : public Module {
public:
    explicit VoxPluck(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    static constexpr int MAX_STR = 4096;
    std::vector<float> buf_;
    int writeIdx_ = 0;
    float dampLp_ = 0.0f;
    float bodyIc1_ = 0.0f, bodyIc2_ = 0.0f;
    float excEnv_ = 0.0f;
    float ampEnv_ = 0.0f;
    float accent_ = 1.0f;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x51A7F321u;
    SchmittTrigger trig_;
    ParamSmoother tuneSm_, dampSm_;
};

// 54. ACID·3 — Squelchy Acid Bassline Voice (Slide + 18dB Diode Ladder + Env)
class VoxAcid3 final : public Module {
public:
    explicit VoxAcid3(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float phase_ = 0.0f;
    float slidedPitch_ = 0.0f;
    float filtEnv_ = 0.0f;
    float ampEnv_ = 0.0f;
    float accBoost_ = 0.0f;
    float s_[4]{};
    bool prevGate_ = false;
    ParamSmoother cutSm_, resSm_;
};

// 55. BELL·2 — 2-Op Thru-Zero FM & West Coast Bell Voice
class VoxBell2 final : public Module {
public:
    explicit VoxBell2(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float carPhase_ = 0.0f;
    float modPhase_ = 0.0f;
    float prevMod_ = 0.0f;
    float idxEnv_ = 0.0f;
    float ampEnv_ = 0.0f;
    SchmittTrigger trig_;
    ParamSmoother tuneSm_, idxSm_;
};

// 56. DRON·3 — Paraphonic 4-Osc Chord / Drone Swarm Voice
class VoxDrone3 final : public Module {
public:
    explicit VoxDrone3(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float phases_[4]{};
    float driftPhases_[4]{};
    float lpL_ = 0.0f, lpR_ = 0.0f;
    float gateEnv_ = 1.0f;
    static constexpr int CHORUS_LEN = 1024;
    float chorusL_[CHORUS_LEN]{};
    float chorusR_[CHORUS_LEN]{};
    int chorusIdx_ = 0;
    float chorusPhase_ = 0.0f;
    ParamSmoother tuneSm_, cutSm_;
};

// 57. FORM·1 — Vocal Formant & Phase-Distortion Voice
class VoxFormant1 final : public Module {
public:
    explicit VoxFormant1(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float phase_ = 0.0f;
    float env_ = 0.0f;
    float fIc1_[3]{}, fIc2_[3]{};
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x7711A9B3u;
    bool prevGate_ = false;
    ParamSmoother tuneSm_, vowelSm_;
};

// 58. CHIP·4 — Lo-Fi Game-Chip & Hardware Fast-Arp Voice
class VoxChip4 final : public Module {
public:
    explicit VoxChip4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float phase_ = 0.0f;
    float vibPhase_ = 0.0f;
    float arpPhase_ = 0.0f;
    int arpStep_ = 0;
    float env_ = 0.0f;
    bool prevGate_ = false;
    ParamSmoother tuneSm_;
};

// 59. POP·K — Vintage Compu-Box Woody Kick, Bongo & Clave (CR-78 inspired)
class DrmPopKick final : public Module {
public:
    explicit DrmPopKick(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    SchmittTrigger kTrig_, bTrig_, cTrig_;
    float kPhase_ = 0.0f, kEnv_ = 0.0f, kPitchEnv_ = 0.0f;
    float bPhase_ = 0.0f, bEnv_ = 0.0f, bPitchEnv_ = 0.0f;
    float cIc1_ = 0.0f, cIc2_ = 0.0f, cEnv_ = 0.0f;
};

// 60. MTL·78 — Vintage Compu-Box Metallic Hat, Tambourine & Guiro Scraper
class DrmMetal78 final : public Module {
public:
    explicit DrmMetal78(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    SchmittTrigger hTrig_, tTrig_, gTrig_;
    float oscPhases_[6]{};
    float hEnv_ = 0.0f;
    float tEnv_ = 0.0f, tDelay_ = 0.0f;
    float gEnv_ = 0.0f, gScrapePhase_ = 0.0f;
    float hpState_ = 0.0f, bpIc1_ = 0.0f, bpIc2_ = 0.0f;
    float gIc1_ = 0.0f, gIc2_ = 0.0f;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0xC781978u;
};

// 61. MINI·P — Pop-Box Lounge Percussion (BD / Brush Snare / Quijada / Brushed Cymbal)
class DrmMiniPop final : public Module {
public:
    explicit DrmMiniPop(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    SchmittTrigger bdTrig_, sdTrig_, qujTrig_, cymTrig_;
    float bdPhase_ = 0.0f, bdEnv_ = 0.0f;
    float sdBodyPhase_ = 0.0f, sdEnv_ = 0.0f;
    float qujPhase_ = 0.0f, qujVibPhase_ = 0.0f, qujEnv_ = 0.0f;
    float cymEnv_ = 0.0f;
    float bpIc1_ = 0.0f, bpIc2_ = 0.0f;
    float ageLp_ = 0.0f;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x66196607u;
};

// 62. ZAP·1 — Disco Syndrum Analog Pitch-Sweep Drum
class DrmZapSyndrum final : public Module {
public:
    explicit DrmZapSyndrum(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    SchmittTrigger trig_;
    float phase_ = 0.0f;
    float ampEnv_ = 0.0f;
    float swpEnv_ = 0.0f;
    float snapEnv_ = 0.0f;
    float bouncePhase_ = 0.0f;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0xD15C077u;
};

// 63. CLNG·1 — Industrial Metallic FM Clang & Anvil Perc
class DrmClangFm final : public Module {
public:
    explicit DrmClangFm(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    SchmittTrigger trig_;
    float ph_[3]{};
    float env_ = 0.0f;
    float snapEnv_ = 0.0f;
    float bpIc1_ = 0.0f, bpIc2_ = 0.0f;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0xC1A96001u;
};

// 64. BONG·2 — Dual West Coast Vactrol Bongo / Timbale
class DrmVactrolBongo final : public Module {
public:
    explicit DrmVactrolBongo(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    SchmittTrigger trig_[2];
    float carPh_[2]{};
    float modPh_[2]{};
    float env_[2]{};
    float vact_[2]{};
    float lp_[2]{};
};

// ============================================================================
// Wave 6 — Sequencers, Compositional Harmony, Polymetric Clocks & Modulation (65..75)
// ============================================================================

// 65. LANE·8 (SEQ_DUAL8) — 8-Step Dual Lane Sequencer (A-155 / A-155-2 + A-154 + Independent Row B in Wide)
class SeqDual8 final : public Module {
public:
    explicit SeqDual8(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(step_);
        aux[1] = static_cast<float>(stepB_);
        aux[2] = static_cast<float>(effFirst_);
        aux[3] = static_cast<float>(effLast_);
    }
private:
    SchmittTrigger clkTrig_, rstTrig_, clkBTrig_, rstBTrig_;
    float phase_ = 0.0f, phaseB_ = 0.0f;
    int samplesSinceClk_ = 12000, samplesSinceClkB_ = 12000;
    int estStepSamples_ = 12000, estStepSamplesB_ = 12000;
    int step_ = 0, stepB_ = 0;
    int effFirst_ = 0, effLast_ = 7;
    int pendDir_ = 1, pendDirB_ = 1;
    float cvASlew_ = 0.0f, cvBSlew_ = 0.0f;
    int trig1Cnt_ = 0, trig2Cnt_ = 0, eosCnt_ = 0;
    float prevManStep_ = 0.0f, prevManRst_ = 0.0f;
    float prevManStepB_ = 0.0f, prevManRstB_ = 0.0f;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0xA1550008u;
};

// 66. GRID·8 — 8-Channel x 16-Step Polyrhythmic Trigger Matrix (Circadian-inspired)
class SeqGrid8 final : public Module {
public:
    explicit SeqGrid8(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(masterStep_);
        aux[1] = static_cast<float>(rotOffset_);
        aux[2] = static_cast<float>((chStep_[0] & 15) | ((chStep_[1] & 15) << 4) |
                                    ((chStep_[2] & 15) << 8) | ((chStep_[3] & 15) << 12));
        aux[3] = static_cast<float>((chStep_[4] & 15) | ((chStep_[5] & 15) << 4) |
                                    ((chStep_[6] & 15) << 8) | ((chStep_[7] & 15) << 12));
    }
private:
    SchmittTrigger clkTrig_, rstTrig_, rotTrig_;
    float phase_ = 0.0f;
    uint32_t totalSteps_ = 0;
    bool started_ = false;
    int masterStep_ = 0;
    int chStep_[8]{};
    int trigCnt_[8]{};
    int rotOffset_ = 0;
};

// 67. CART·4 — 4x4 Cartesian X/Y Matrix Sequencer
class SeqCart4 final : public Module {
public:
    explicit SeqCart4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(curX_);
        aux[1] = static_cast<float>(curY_);
    }
private:
    SchmittTrigger xTrig_, yTrig_, rstTrig_, rndTrig_;
    int curX_ = 0, curY_ = 0;
    int dirX_ = 1, dirY_ = 1;
    float cvSlew_ = 0.0f;
    int gateCnt_ = 0;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0xCA470004u;
};

// 68. TURG·1 — Probabilistic Looping Melody Machine (Turing-style)
class SeqTuring1 final : public Module {
public:
    explicit SeqTuring1(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(reg_ & 0xFFu);
        aux[1] = lastCv_;
    }
private:
    SchmittTrigger clkTrig_, rstTrig_;
    uint16_t reg_ = 0xA5C3u;
    float lastCv_ = 0.0f;
    int gateCnt_ = 0;
    int pulseCnt_ = 0;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x7081954u;
};

// 69. POLY·6 — 6-Channel Polyphonic Tempo & Phase Matrix (TEMPI-inspired + Phase/Rotate Flair)
class ClkPoly6 final : public Module {
public:
    explicit ClkPoly6(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(rotShift_);
        aux[1] = halfTime_ ? 1.0f : 0.0f;
    }
private:
    SchmittTrigger extClk_, rstTrig_, modTrig_;
    int samplesSinceExt_ = 0;
    float extPeriod_ = 24000.0f;
    bool extLocked_ = false;
    float masterPhase_ = 0.0f;
    float chPhase_[6]{};
    int trigCnt_[6]{};
    int rotShift_ = 0;
    bool halfTime_ = false;
    int pingMuteIdx_ = -1;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x90170006u;
};

// 70. PROG·4 — 4-Bar Harmonic Chord Progression & Transposer
class CvProg4 final : public Module {
public:
    explicit CvProg4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(barIdx_);
        aux[1] = static_cast<float>(clkCount_);
    }
private:
    SchmittTrigger clkTrig_, rstTrig_, advTrig_;
    int barIdx_ = 0;
    int clkCount_ = 0;
    int barTrigCnt_ = 0;
};

// 71. CHRD·3 — Diatonic Scale Harmonizer (3-Voice Voicing)
class CvChrd3 final : public Module {
public:
    explicit CvChrd3(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
};

// 72. MARK·1 — Melodic Gravity / Markov Note Walker
class SeqMarkov1 final : public Module {
public:
    explicit SeqMarkov1(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(curDegree_);
    }
private:
    SchmittTrigger clkTrig_, rstTrig_;
    int curDegree_ = 0;
    float curVo_ = 0.0f;
    int gateCnt_ = 0;
    int accCnt_ = 0;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0xAA4C0001u;
};

// 73. SWNG·4 — Master Groove Clock (Swing / Humanize / Triplet / Accent)
class ClkSwing4 final : public Module {
public:
    explicit ClkSwing4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(beatCount_ & 7);
    }
private:
    SchmittTrigger extClk_, rstTrig_;
    float phase_ = 0.0f;
    float tripPhase_ = 0.0f;
    int beatCount_ = 0;
    int swingDelaySamps_ = -1;
    int trigCnt_[4]{};
    int samplesSinceExt_ = 0;
    float extPeriod_ = 24000.0f;
    bool extLocked_ = false;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x50160004u;
};

// 74. QUAD·L — Quad Phase-Locked LFO Bank
class ModQuadLfo final : public Module {
public:
    explicit ModQuadLfo(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    SchmittTrigger rstTrig_;
    float phases_[4]{};
};

// 75. CURV·8 — 8-Stage Drawable Motion / Automation Sequencer
class ModCurv8 final : public Module {
public:
    explicit ModCurv8(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(step_);
        aux[1] = outVal_;
    }
private:
    SchmittTrigger clkTrig_, rstTrig_;
    float phase_ = 0.0f;
    int step_ = 0;
    bool doneOneShot_ = false;
    float outVal_ = 0.0f;
    int eocCnt_ = 0;
};

// ============================================================================
// Wave 7 — Dedicated S&H, VC Freq Divider, Analog/Bit Computer & VC FX (76..84)
// ============================================================================

// 76. SH·2 — Dedicated Dual Sample & Hold / Track & Hold
class CvSh2 final : public Module {
public:
    explicit CvSh2(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = out_[0];
        aux[1] = out_[1];
        aux[2] = flash_[0];
        aux[3] = flash_[1];
    }
private:
    SchmittTrigger trig_[2];
    float held_[2]{};
    float out_[2]{};
    float flash_[2]{};
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x54200002u;
};

// 77. FDIV·2 — Dual VC Frequency Divider & Undertone Generator
class OscFdiv2 final : public Module {
public:
    explicit OscFdiv2(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(effDiv_[0]);
        aux[1] = static_cast<float>(effDiv_[1]);
    }
private:
    bool prevHigh_[2]{};
    int count_[2]{};
    int effDiv_[2]{ 2, 3 };
    bool flip_[2]{};
    float sawPhase_[2]{};
    int sampsSinceEdge_[2]{};
    float estPeriod_[2]{ 200.0f, 200.0f };
};

// 78. ALU·8 — Patchable Analog & 8-Bit Computer / Rungler ALU
class CvAlu8 final : public Module {
public:
    explicit CvAlu8(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(reg_ & 0xFFu);
        aux[1] = dacSlew_;
    }
private:
    SchmittTrigger clkTrig_, rstTrig_;
    uint8_t reg_ = 0x5Au;
    float dacTarget_ = 0.0f;
    float dacSlew_ = 0.0f;
    float aluOut_ = 0.0f;
    int carryCnt_ = 0;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0xA1080008u;
};

// 79. RAIN·8 — 8-Tap Rhythmic Pitch & Comb Stereo Delay
class FxRain8 final : public Module {
public:
    explicit FxRain8(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = env_;
        aux[1] = static_cast<float>(activeTaps_);
    }
private:
    static constexpr int BUF_LEN = 131072; // 2.73s @ 48 kHz
    static constexpr int BUF_MASK = BUF_LEN - 1;
    std::vector<float> bufL_, bufR_;
    int writeIdx_ = 0;
    float pitchPh_ = 0.0f;
    float lpL_ = 0.0f, lpR_ = 0.0f;
    float hpL_ = 0.0f, hpR_ = 0.0f;
    float combL_ = 0.0f, combR_ = 0.0f;
    float env_ = 0.0f;
    int activeTaps_ = 6;
    SchmittTrigger clkTrig_;
    int sampsSinceClk_ = 0;
    float clkPeriod_ = 24000.0f;
    bool clkLocked_ = false;
    ParamSmoother timeSm_, fdbkSm_, mixSm_;
};

// 80. CLUD·1 — Fully VC-able Shimmer & Freeze Cloud Reverb
class FxCloud1 final : public Module {
public:
    explicit FxCloud1(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    static constexpr int LINE_LEN = 8192;
    static constexpr int LINE_MASK = LINE_LEN - 1;
    std::vector<float> lines_[4];
    std::vector<float> shimBuf_;
    int wIdx_[4]{};
    int shimW_ = 0;
    float shimPh_ = 0.0f;
    float lp_[4]{};
    float modPh_ = 0.0f;
    ParamSmoother sizeSm_, decSm_, mixSm_;
};

// 81. GRAN·1 — Live Granular Micro-Looper & Texture Cloud
class FxGran1 final : public Module {
public:
    explicit FxGran1(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(writeIdx_) / static_cast<float>(CAP_LEN);
        aux[1] = static_cast<float>(activeGrains_);
    }
private:
    static constexpr int CAP_LEN = 96000; // 2.0s @ 48 kHz
    struct Grain {
        bool active = false;
        float readPos = 0.0f;
        float speed = 1.0f;
        float phase = 0.0f;
        float phaseInc = 0.001f;
        float panL = 0.7f, panR = 0.7f;
    };
    std::vector<float> capL_, capR_;
    int writeIdx_ = 0;
    Grain grains_[8];
    float spawnAcc_ = 0.0f;
    int activeGrains_ = 0;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x6AA10001u;
    ParamSmoother mixSm_;
};

// 82. RESO·3 — Sympathetic Triple Modal Physical Resonator
class VoxReso3 final : public Module {
public:
    explicit VoxReso3(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    static constexpr int NUM_MODES = 8;
    float ic1_[NUM_MODES]{};
    float ic2_[NUM_MODES]{};
    SchmittTrigger pingTrig_;
    float pingEnv_ = 0.0f;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0xAE500003u;
    ParamSmoother tuneSm_, structSm_;
};

// 83. CHAO·1 — 3D Strange Attractor Chaos Modulator
class ModChaos1 final : public Module {
public:
    explicit ModChaos1(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = xNorm_;
        aux[1] = yNorm_;
        aux[2] = zNorm_;
    }
private:
    SchmittTrigger rstTrig_;
    float cx_ = 0.1f, cy_ = 0.0f, cz_ = 0.0f;
    float xNorm_ = 0.0f, yNorm_ = 0.0f, zNorm_ = 0.0f;
    bool prevSign_ = false;
    int trigCnt_ = 0;
};

// 84. TAPE·3 — Stereo Ensemble Chorus & VHS Tape Wobble
class FxTape3 final : public Module {
public:
    explicit FxTape3(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    static constexpr int BUF_LEN = 4096;
    static constexpr int BUF_MASK = BUF_LEN - 1;
    std::vector<float> bufL_, bufR_;
    int wIdx_ = 0;
    float ensPh_[3]{};
    float wowPh_ = 0.0f;
    float flutPh_ = 0.0f;
    float lpL_ = 0.0f, lpR_ = 0.0f;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x7A9E0003u;
    ParamSmoother mixSm_;
};

// ============================================================================
// Phase 2 + Wave 8 — Mixing Desk Bridge & 9 Studio/Analog/Spectral Modules (85..94)
// ============================================================================

// 85. DSK·4 — 4-Ch Mixing Desk Send & Aux Return Bridge
class PlayDsk4 final : public Module {
public:
    explicit PlayDsk4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
};

// 86. FUNC·4 — 4-Ch Analog Function Computer (Slew/Trig/Log-Exp/Attenuverters/Sum/Inv/OR)
class EnvFunc4 final : public Module {
public:
    explicit EnvFunc4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = val_[0];
        aux[1] = val_[1];
    }
private:
    SchmittTrigger trig_[2];
    float val_[2]{};
    bool rising_[2]{};
    bool eorHigh_ = false;
    bool eocHigh_ = false;
};

// 87. MSEG·1 — 6-Stage Looping & Bouncing-Ball Envelope (DAHDSR)
class EnvMseg1 final : public Module {
public:
    explicit EnvMseg1(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(stage_);
        aux[1] = level_;
    }
private:
    int stage_ = 0; // 0=IDLE, 1=DLY, 2=ATK, 3=HLD, 4=DEC, 5=SUS, 6=REL
    float stageTime_ = 0.0f;
    float level_ = 0.0f;
    float bounceAmp_ = 1.0f;
    bool prevGate_ = false;
    int eocCnt_ = 0;
};

// 88. VCA·4 — Quad Cascading VCA & Mixer
class ModVca4 final : public Module {
public:
    explicit ModVca4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
};

// 89. DYN·2 — Sidechain Bus Compressor + DJ Performance Isolator
class FxDyn2 final : public Module {
public:
    explicit FxDyn2(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override { aux[0] = grMeter_; }
private:
    float env_ = 0.0f;
    float grMeter_ = 0.0f;
    float loL_ = 0.0f, loR_ = 0.0f;
    float hiL_ = 0.0f, hiR_ = 0.0f;
    float djIc1L_ = 0.0f, djIc2L_ = 0.0f, djIc1R_ = 0.0f, djIc2R_ = 0.0f;
};

// 90. WAVE·1 — Morphing 8-Bank Wavetable & Spectral Oscillator
class OscWave1 final : public Module {
public:
    explicit OscWave1(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float phase_ = 0.0f;
    float subPhase_ = 0.0f;
    ParamSmoother tuneSm_, morphSm_;
};

// 91. HARM·8 — 8-Harmonic Additive Drawbar Oscillator
class OscHarm8 final : public Module {
public:
    explicit OscHarm8(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float phases_[8]{};
    ParamSmoother tuneSm_;
};

// 92. VOC·8 — 8-Band Analog Filter-Bank Vocoder
class FxVoc8 final : public Module {
public:
    explicit FxVoc8(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    static constexpr int BANDS = 8;
    float modIc1_[BANDS]{}, modIc2_[BANDS]{};
    float carIc1_[BANDS]{}, carIc2_[BANDS]{};
    float bandEnv_[BANDS]{};
    float sibHp_ = 0.0f;
};

// 93. DRIV·1 — Multi-Stage Analog Saturator / Tube / Fuzz + Tilt EQ
class FxDriv1 final : public Module {
public:
    explicit FxDriv1(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float lpL_ = 0.0f, lpR_ = 0.0f;
    float dcL_ = 0.0f, dcR_ = 0.0f;
};

// 94. FLNG·1 — Through-Zero Stereo BBD Flanger & Barberpole Phaser
class FxFlng1 final : public Module {
public:
    explicit FxFlng1(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    static constexpr int BUF_LEN = 2048;
    static constexpr int BUF_MASK = BUF_LEN - 1;
    std::vector<float> bufL_, bufR_;
    int wIdx_ = 0;
    float lfoPh_ = 0.0f;
    float fbL_ = 0.0f, fbR_ = 0.0f;
    float apStateL_[6]{}, apStateR_[6]{};
};

// ============================================================================
// Wave 9 — 100-Module Milestone! (95..99)
// ============================================================================

// 95. BRK·8 — 16-Slice Breakbeat Chopper & Live Resampler
class DrmBrk8 final : public Module {
public:
    explicit DrmBrk8(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(curSlice_);
        aux[1] = stutActive_ ? 1.0f : 0.0f;
        aux[2] = sliceProg_;
        aux[3] = liveProg_;
    }
private:
    static constexpr int LOOP_LEN = 65536;
    static constexpr int SLICE_LEN = LOOP_LEN / 16; // 4096 samples per 16th slice
    std::vector<float> liveBuf_;
    int liveWrite_ = 0;
    float clkPhase_ = 0.0f;
    int samplesSinceClk_ = 4096;
    int estStepSamples_ = 4096;
    int curSlice_ = 0;
    int seqSlice_ = 0;
    float readPos_ = 0.0f;
    float sliceEnv_ = 1.0f;
    int stutCounter_ = 0;
    int stutPeriod_ = 2048;
    bool stutActive_ = false;
    float sliceProg_ = 0.0f;
    float liveProg_ = 0.0f;
    int trigPulse_ = 0;
    float crushHoldL_ = 0.0f, crushHoldR_ = 0.0f;
    float crushPhase_ = 0.0f;
    SchmittTrigger clkTrig_, rstTrig_;
};

// 96. OCTA·8 — 8-Channel Master Clock-Synced Modulation Engine
class ModOcta8 final : public Module {
public:
    explicit ModOcta8(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;
private:
    float clkPhase_ = 0.0f;
    uint32_t stepCount_ = 0;
    float chPhase_[8]{};
    float chVal_[8]{};
    float chStep_[8]{};
    float chEnv_[8]{};
    int chPulse_[8]{};
    float shiftReg_[8]{};
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x9E3779B9u;
    SchmittTrigger clkTrig_, rstTrig_;
};

// 97. TOOL·6 — 6-in-1 Analog Utility Toolbox
class CvTool6 final : public Module {
public:
    explicit CvTool6(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float prevEdg_ = 0.0f;
    bool edgHigh_ = false;
    int risePulse_ = 0, fallPulse_ = 0;
    float slewState_ = 0.0f;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x243F6A88u;
};

// 98. PD·1 — Phase-Distortion & Resonant Windowed Synth Oscillator
class OscPd1 final : public Module {
public:
    explicit OscPd1(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float ph1_ = 0.0f, ph2_ = 0.0f;
    float env_ = 0.0f;
    ParamSmoother tuneSm_, distSm_;
    SchmittTrigger trig_, sync_;
};

// 99. PHAS·2 — Dual Thru-Zero Linear Phase-Mod & Wave-Bus Complex Oscillator
class OscPhas2 final : public Module {
public:
    explicit OscPhas2(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float carPh_ = 0.0f, modPh_ = 0.0f;
    float prevCar_ = 0.0f;
    ParamSmoother carSm_, ratSm_, idxSm_;
};

// ============================================================================
// Wave 10 (v1.1.0) — 100..107 (108 Modules Total!)
// ============================================================================

// 100. STAG·8 — 8-Stage Pulse-Count Performance Sequencer
class SeqStag8 final : public Module {
public:
    explicit SeqStag8(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(curStage_);
        aux[1] = static_cast<float>(curPulse_);
        aux[2] = curPitchV_;
        aux[3] = gateHigh_ ? 1.0f : 0.0f;
    }
private:
    SchmittTrigger clkTrig_, rstTrig_;
    float clkPhase_ = 0.0f;
    int samplesSinceClk_ = 12000;
    int estStepSamples_ = 12000;
    int curStage_ = 0;
    int curPulse_ = 0;
    int pingDir_ = 1;
    float targetPitchV_ = 0.0f;
    float curPitchV_ = 0.0f;
    bool sliding_ = false;
    int gateCnt_ = 0;
    bool gateHigh_ = false;
    int ratchRem_ = 0;
    int ratchPeriod_ = 2000;
    int ratchTimer_ = 0;
    int ratchPulse_ = 0;
    int eosPulse_ = 0;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x57A60008u;
};

// 101. DICE·1 — Stochastic Rhythm + Melody Dice Sequencer
class SeqDice1 final : public Module {
public:
    explicit SeqDice1(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(stepIdx_);
        aux[1] = static_cast<float>(lastDegree_);
        aux[2] = static_cast<float>((rhyLocked_ ? 1 : 0) | (melLocked_ ? 2 : 0));
        aux[3] = gateHigh_ ? 1.0f : 0.0f;
    }
private:
    void rollRhythm(float density, float variation) noexcept;
    void rollMelody(float range, float bias) noexcept;
    SchmittTrigger clkTrig_, rstTrig_, rerollTrig_;
    float prevRerollParam_ = 0.0f;
    float clkPhase_ = 0.0f;
    int samplesSinceClk_ = 12000;
    int estStepSamples_ = 12000;
    int stepIdx_ = 0;
    int lastDegree_ = 0;
    bool rhyLocked_ = false;
    bool melLocked_ = false;
    bool rhyHit_[16]{};
    bool rhyAcc_[16]{};
    bool rhyRatch_[16]{};
    int melDeg_[16]{};
    int melOct_[16]{};
    float melVel_[16]{};
    float curPitchV_ = 0.0f;
    float curVelV_ = 3.0f;
    int gateCnt_ = 0;
    bool gateHigh_ = false;
    int accCnt_ = 0;
    int ratchTimer_ = 0;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0xD1CE0001u;
};

// 102. QVCO·4 — Quad Precision 1V/Oct & Chord/Unison VCO
class OscQvco4 final : public Module {
public:
    explicit OscQvco4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(lastMode_);
        aux[1] = mixPeak_;
    }
private:
    float phase_[4]{};
    float triInt_[4]{};
    float driftPh_[4]{};
    ParamSmoother tuneSm_, spreadSm_, pwSm_;
    int lastMode_ = 0;
    float mixPeak_ = 0.0f;
};

// 103. VOIC·4 — 4-Voice Inversion & Voice-Leading Chord Quantizer
class CvVoic4 final : public Module {
public:
    explicit CvVoic4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        for (int i = 0; i < 4; ++i) aux[i] = static_cast<float>(curSemi_[i]);
    }
private:
    SchmittTrigger strumTrig_;
    int curSemi_[4]{ 0, 4, 7, 11 };
    int targetSemi_[4]{ 0, 4, 7, 11 };
    int strumDelay_[4]{};
    int lastKeySig_ = -999999;
    int strumGateCnt_ = 0;
    bool initialized_ = false;
};

// 104. WOGL·1 — Audio-Rate Chaos Randomizer + Attractor Snap
class ModWogl1 final : public Module {
public:
    explicit ModWogl1(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = steppedV_;
        aux[1] = smoothV_;
        aux[2] = static_cast<float>(lastSnapMode_);
        aux[3] = clkHigh_ ? 1.0f : 0.0f;
    }
private:
    SchmittTrigger clkTrig_;
    float clkPhase_ = 0.0f;
    bool clkHigh_ = false;
    float steppedV_ = 0.0f;
    float smoothV_ = 0.0f;
    float smoothTarget_ = 0.0f;
    float woglPh_ = 0.0f;
    float ringPh_ = 0.0f;
    float snapStep_[16]{};
    float snapSmooth_[16]{};
    int snapWrite_ = 0;
    int snapRead_ = 0;
    int lastSnapMode_ = 0;
    int burstRem_ = 0;
    int burstTimer_ = 0;
    int burstPulse_ = 0;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x90661E01u;
};

// 105. CENT·3 — 3-Voice Harmonic Centroid & Vowel-Tilt Additive Synth
class VoxCent3 final : public Module {
public:
    explicit VoxCent3(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = lastCent_;
        aux[1] = lastTilt_;
        aux[2] = frozen_ ? 1.0f : 0.0f;
        aux[3] = env_;
    }
private:
    SchmittTrigger gateTrig_;
    float phase_[3]{};
    float shimmerPh_ = 0.0f;
    float frozenWeights_[8]{};
    bool frozen_ = false;
    float env_ = 0.0f;
    float lastCent_ = 0.5f;
    float lastTilt_ = 0.5f;
    ParamSmoother tuneSm_, centSm_, tiltSm_;
};

// 106. ESP·1 — External Signal Processor & Pitch-to-CV Extractor
class PlayEsp1 final : public Module {
public:
    explicit PlayEsp1(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = envV_;
        aux[1] = gateHigh_ ? 1.0f : 0.0f;
        aux[2] = detectedHz_;
        aux[3] = clipFlag_ ? 1.0f : 0.0f;
    }
private:
    float hp1_ = 0.0f, hp2_ = 0.0f, hpPrev1_ = 0.0f, hpPrev2_ = 0.0f;
    float lp1_ = 0.0f, lp2_ = 0.0f;
    float envV_ = 0.0f;
    bool gateHigh_ = false;
    bool clipFlag_ = false;
    // Zero-crossing period tracker with 3-sample median rejection
    bool zcArmed_ = false;
    int samplesSinceZc_ = 0;
    float periodHist_[3]{ 183.0f, 183.0f, 183.0f };
    int histIdx_ = 0;
    float smoothPeriod_ = 183.0f;
    float detectedHz_ = 261.6256f;
    float heldPitchV_ = 0.0f;
};

// 107. LOOP·4 — 4-Track Micro-Cassette Varispeed Looper
class FxLoop4 final : public Module {
public:
    explicit FxLoop4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        for (int i = 0; i < 4; ++i) aux[i] = headPhase_[i];
    }
private:
    static constexpr int MAX_LOOP_SAMPLES = 192000; // 4.0s @ 48 kHz per track (~3.07 MB total)
    std::vector<float> trkBuf_[4];
    float readPos_[4]{};
    float headPhase_[4]{};
    float toneLp_[4]{};
    float wobblePh_[4]{};
    SchmittTrigger clkTrig_;
    int samplesSinceClk_ = 24000;
    int clkPeriod_ = 24000;
    bool clkLocked_ = false;
    float prevClearParam_ = 0.0f;
};

// ============================================================================
// Wave 11 (v1.2.0) — 108..112 (113 Modules Total!)
// ============================================================================

// 108. MRPH·4 — 4-Corner Vector Scene Morph Pad
class CvMrph4 final : public Module {
public:
    explicit CvMrph4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        for (int i = 0; i < 4; ++i) aux[i] = curNorm_[i];
    }
private:
    SchmittTrigger rndTrig_;
    float curNorm_[4]{ 0.5f, 0.5f, 0.5f, 0.5f };
    float prevRandP_ = 0.0f;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0xAA800004u;
};

// 109. PROB·4 — 4-Lane CV + Gate Probability & Scene Sequencer
class SeqProb4 final : public Module {
public:
    explicit SeqProb4(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = static_cast<float>(curStep_);
        aux[1] = static_cast<float>(gateMask_);
        aux[2] = static_cast<float>(lastScene_);
        aux[3] = static_cast<float>(lastMuteMask_);
    }
private:
    SchmittTrigger clkTrig_, rstTrig_;
    float clkPhase_ = 0.0f;
    int samplesSinceClk_ = 12000;
    int estStepSamples_ = 12000;
    int curStep_ = 0;
    int gateMask_ = 0;
    int lastScene_ = 0;
    int lastMuteMask_ = 0;
    int gateCnt_[4]{};
    int ratchRem_[4]{};
    int ratchPeriod_[4]{ 2000, 2000, 2000, 2000 };
    int ratchTimer_[4]{};
    float targetCv_[4]{};
    float curCv_[4]{};
    float prevRerollP_ = 0.0f;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x980B0004u;
};

// 110. OTA·2 — Dual 12/24 dB Vintage OTA Filter + Linked HPF
class VcfOta2 final : public Module {
public:
    explicit VcfOta2(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float hp_[2]{}, hpPrev_[2]{};
    float s_[2][4]{};
    ParamSmoother cutSm_, resSm_, hpfSm_;
};

// 111. CP3·3 — Overdriving 3-Ch Vintage Analog Mixer
class ModCp3 final : public Module {
public:
    explicit ModCp3(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override {
        aux[0] = satPeak_;
    }
private:
    float fbState_ = 0.0f;
    float lpState_ = 0.0f;
    float satPeak_ = 0.0f;
    ParamSmoother drvSm_;
};

// 112. RING·2 — Screaming Dual Ring-Mod VCO
class OscRing2 final : public Module {
public:
    explicit OscRing2(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
private:
    float ph1_ = 0.0f, ph2_ = 0.0f;
    float triInt1_ = 0.0f;
    float prevOut2_ = 0.0f;
    void seedRandom(uint32_t seed) noexcept override { rng_ ^= seed; }
    uint32_t rng_ = 0x81660002u;
    ParamSmoother t1Sm_, t2Sm_, pwSm_;
    SchmittTrigger syncTrig_;
};

std::unique_ptr<Module> createModule(int32_t id, ModuleType type);

} // namespace patchcart
