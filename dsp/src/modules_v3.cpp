#include "patchcart/modules.hpp"
#include <cmath>

namespace patchcart {

// ============================================================================
// 31. MIX·4 — 4-Ch Stereo Panning Mixer + Per-Channel Mutes
// In:  0..3=IN1..4, 4..7=PAN1_CV..PAN4_CV
// Out: 0=OUT_L, 1=OUT_R
// Params: 0..3=LVL1..4, 4..7=PAN1..4, 8..11=MUTE1..4 (0=LIVE, 1=MUTE)
// ============================================================================
StereoMixer4::StereoMixer4(int32_t id)
    : Module(id, ModuleType::MIX_4, /*in*/8, /*out*/2, /*params*/12) {
    for (int c = 0; c < 4; ++c) {
        setParam(c, 0.75f);     // LVL
        setParam(4 + c, 0.50f); // PAN center
        setParam(8 + c, 0.0f);  // MUTE off
    }
    reset(48000.0f);
}

void StereoMixer4::reset(float /*sampleRate*/) noexcept {
    for (int c = 0; c < 4; ++c) {
        lvlSm_[c].reset(getParam(c));
        peaks_[c] = 0.0f;
    }
}

void StereoMixer4::process(const ProcessContext& ctx) noexcept {
    float lvls[4], pans[4];
    for (int c = 0; c < 4; ++c) {
        const bool muted = getParam(8 + c) >= 0.5f;
        lvls[c] = lvlSm_[c].step(muted ? 0.0f : std::clamp(getParam(c), 0.0f, 1.0f));
        pans[c] = std::clamp(getParam(4 + c), 0.0f, 1.0f);
        peaks_[c] = 0.0f;
    }

    for (int i = 0; i < ctx.blockSize; ++i) {
        float sumL = 0.0f, sumR = 0.0f;
        for (int c = 0; c < 4; ++c) {
            if (!ctx.inputConnected[c]) continue;
            const float sig = ctx.inputs[c][i] * lvls[c];
            const float pCv = ctx.inputConnected[4 + c] ? (ctx.inputs[4 + c][i] * 0.1f) : 0.0f;
            const float p = std::clamp(pans[c] + pCv, 0.0f, 1.0f);
            // Constant-power pan approximation
            const float gL = std::cos(p * (PI_F * 0.5f));
            const float gR = std::sin(p * (PI_F * 0.5f));
            sumL += sig * gL;
            sumR += sig * gR;
            const float a = std::fabs(sig) * 0.2f;
            if (a > peaks_[c]) peaks_[c] = std::min(a, 1.0f);
        }
        ctx.outputs[0][i] = fastTanh(sumL / 9.0f) * 9.0f;
        ctx.outputs[1][i] = fastTanh(sumR / 9.0f) * 9.0f;
    }
}

void StereoMixer4::fillAuxTelemetry(float aux[4]) const noexcept {
    for (int c = 0; c < 4; ++c) aux[c] = peaks_[c];
}

// ============================================================================
// 32. EUCL·4 — Quad Euclidean Rhythm Generator
// In:  0=CLK (normals internal), 1=RST
// Out: 0..3=TRG1..4, 4=ACC (accent when >=2 channels hit simultaneously)
// Params: 0=BPM, for c=0..3: 1+c*3=STEPS(1..16), 2+c*3=HITS(0..16), 3+c*3=ROT(0..15)
// ============================================================================
Euclidean4::Euclidean4(int32_t id)
    : Module(id, ModuleType::EUCL_4, /*in*/2, /*out*/5, /*params*/13) {
    setParam(0, 0.45f); // ~121 BPM
    // Musical default polyrhythmic Euclidean set: 16/4, 16/5, 12/5, 8/3
    setParam(1, 1.0f);  setParam(2, 0.25f); setParam(3, 0.0f);
    setParam(4, 1.0f);  setParam(5, 0.31f); setParam(6, 0.12f);
    setParam(7, 0.73f); setParam(8, 0.42f); setParam(9, 0.0f);
    setParam(10, 0.47f); setParam(11, 0.38f); setParam(12, 0.20f);
    reset(48000.0f);
}

void Euclidean4::reset(float /*sampleRate*/) noexcept {
    stepCount_ = 0;
    phase_ = 0.0f;
    for (int i = 0; i < 5; ++i) pulseLeft_[i] = 0;
    clk_.reset();
    rst_.reset();
}

void Euclidean4::process(const ProcessContext& ctx) noexcept {
    const float bpm = 40.0f + std::clamp(getParam(0), 0.0f, 1.0f) * 180.0f;
    const float hz = (bpm / 60.0f) * 4.0f; // 16th-note pulses
    const int pulseLen = static_cast<int>(ctx.sampleRate * 0.008f);

    int steps[4], hits[4], rots[4];
    for (int c = 0; c < 4; ++c) {
        steps[c] = std::clamp(1 + static_cast<int>(std::lround(std::clamp(getParam(1 + c * 3), 0.0f, 1.0f) * 15.0f)), 1, 16);
        hits[c]  = std::clamp(static_cast<int>(std::lround(std::clamp(getParam(2 + c * 3), 0.0f, 1.0f) * static_cast<float>(steps[c]))), 0, steps[c]);
        rots[c]  = std::clamp(static_cast<int>(std::lround(std::clamp(getParam(3 + c * 3), 0.0f, 1.0f) * 15.0f)), 0, 15);
    }

    for (int i = 0; i < ctx.blockSize; ++i) {
        if (ctx.inputConnected[1] && rst_.process(ctx.inputs[1][i])) {
            stepCount_ = 0;
            phase_ = 0.0f;
        }
        bool tick = false;
        if (ctx.inputConnected[0]) {
            tick = clk_.process(ctx.inputs[0][i]);
        } else {
            phase_ += hz * ctx.invSampleRate;
            if (phase_ >= 1.0f) {
                phase_ -= std::floor(phase_);
                tick = true;
            }
        }
        if (tick) {
            int hitTotal = 0;
            for (int c = 0; c < 4; ++c) {
                const int s = steps[c];
                const int h = hits[c];
                const int idx = static_cast<int>((stepCount_ + static_cast<uint32_t>(rots[c])) % static_cast<uint32_t>(s));
                if (h > 0 && ((idx * h) % s) < h) {
                    pulseLeft_[c] = pulseLen;
                    ++hitTotal;
                }
            }
            if (hitTotal >= 2) pulseLeft_[4] = pulseLen;
            ++stepCount_;
        }
        for (int o = 0; o < 5; ++o) {
            if (pulseLeft_[o] > 0) {
                ctx.outputs[o][i] = GATE_HIGH_V;
                --pulseLeft_[o];
            } else {
                ctx.outputs[o][i] = 0.0f;
            }
        }
    }
}

void Euclidean4::fillAuxTelemetry(float aux[4]) const noexcept {
    for (int c = 0; c < 4; ++c) {
        const int s = std::clamp(1 + static_cast<int>(std::lround(std::clamp(getParam(1 + c * 3), 0.0f, 1.0f) * 15.0f)), 1, 16);
        aux[c] = static_cast<float>(stepCount_ % static_cast<uint32_t>(s));
    }
}

// ============================================================================
// 33. NOIS·1 — Multi-Color Noise + External-Clocked Dual S&H / Track & Hold
// In:  0=CLK_A (normals internal), 1=IN_A (normals White), 2=CLK_B (normals CLK_A), 3=IN_B (normals Pink)
// Out: 0=WHITE, 1=PINK, 2=RED, 3=METAL (6-osc hat cluster), 4=SH_A, 5=TH_B
// Params: 0=RATE, 1=METAL_TUNE, 2=SLEW_A, 3=MODE_B (0=S&H, 1=T&H)
// ============================================================================
NoiseSampleHold::NoiseSampleHold(int32_t id)
    : Module(id, ModuleType::NOIS_SH, /*in*/4, /*out*/6, /*params*/4) {
    setParam(0, 0.35f); // RATE (~4 Hz fallback)
    setParam(1, 0.50f); // METAL_TUNE
    setParam(2, 0.0f);  // SLEW_A (crisp stepped)
    setParam(3, 1.0f);  // MODE_B = Track & Hold
    reset(48000.0f);
}

void NoiseSampleHold::reset(float /*sampleRate*/) noexcept {
    p0_ = p1_ = p2_ = red_ = 0.0f;
    for (int i = 0; i < 6; ++i) mPh_[i] = 0.0f;
    clkPhase_ = 0.0f;
    shA_ = shASlew_ = shB_ = 0.0f;
    clkA_.reset();
    clkB_.reset();
}

float NoiseSampleHold::nextWhite() noexcept {
    auto rotl = [](uint32_t x, int k) { return (x << k) | (x >> (32 - k)); };
    const uint32_t res = rotl(rng_[0] + rng_[3], 7) + rng_[0];
    const uint32_t t = rng_[1] << 9;
    rng_[2] ^= rng_[0]; rng_[3] ^= rng_[1]; rng_[1] ^= rng_[2]; rng_[0] ^= rng_[3];
    rng_[2] ^= t; rng_[3] = rotl(rng_[3], 11);
    return (static_cast<float>(res >> 8) * (1.0f / 8388608.0f)) - 1.0f;
}

void NoiseSampleHold::process(const ProcessContext& ctx) noexcept {
    static constexpr float METAL_FREQS[6] = { 205.3f, 304.4f, 369.6f, 522.7f, 540.0f, 800.0f };
    const float rateHz = 0.25f * std::pow(160.0f, std::clamp(getParam(0), 0.0f, 1.0f));
    const float mScale = std::exp2((std::clamp(getParam(1), 0.0f, 1.0f) - 0.5f) * 3.0f);
    const float slewNorm = std::clamp(getParam(2), 0.0f, 1.0f);
    const float slewCoeff = (slewNorm < 0.01f) ? 1.0f
        : (1.0f - std::exp(-ctx.invSampleRate / (0.002f + slewNorm * slewNorm * 0.45f)));
    const bool thMode = getParam(3) >= 0.5f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float w = nextWhite();
        // Compact 3-pole Paul Kellet pink filter
        p0_ = 0.99765f * p0_ + w * 0.0990460f;
        p1_ = 0.96300f * p1_ + w * 0.2965164f;
        p2_ = 0.57000f * p2_ + w * 1.0526913f;
        const float pink = std::clamp((p0_ + p1_ + p2_ + w * 0.1848f) * 0.22f, -1.0f, 1.0f);

        // Red/Brown noise (leaky integrator)
        red_ = std::clamp(red_ * 0.992f + w * 0.085f, -1.0f, 1.0f);

        // 6 inharmonic metallic square cluster
        int mSum = 0;
        for (int k = 0; k < 6; ++k) {
            mPh_[k] += METAL_FREQS[k] * mScale * ctx.invSampleRate;
            if (mPh_[k] >= 1.0f) mPh_[k] -= 1.0f;
            mSum += (mPh_[k] < 0.5f) ? 1 : -1;
        }
        const float metal = static_cast<float>(mSum) * (1.0f / 6.0f);

        const float wV = w * AUDIO_NOMINAL_V;
        const float pV = pink * AUDIO_NOMINAL_V;

        bool trigA = false;
        bool gateA = false;
        if (ctx.inputConnected[0]) {
            trigA = clkA_.process(ctx.inputs[0][i]);
            gateA = clkA_.high;
        } else {
            clkPhase_ += rateHz * ctx.invSampleRate;
            if (clkPhase_ >= 1.0f) {
                clkPhase_ -= std::floor(clkPhase_);
                trigA = true;
            }
            gateA = clkPhase_ < 0.35f;
        }

        const float srcA = ctx.inputConnected[1] ? ctx.inputs[1][i] : wV;
        if (trigA) shA_ = srcA;
        shASlew_ += (shA_ - shASlew_) * slewCoeff;

        bool trigB = trigA;
        bool gateB = gateA;
        if (ctx.inputConnected[2]) {
            trigB = clkB_.process(ctx.inputs[2][i]);
            gateB = clkB_.high;
        }
        const float srcB = ctx.inputConnected[3] ? ctx.inputs[3][i] : pV;
        if (thMode) {
            if (gateB) shB_ = srcB; // Track while high, hold when low!
        } else {
            if (trigB) shB_ = srcB;
        }

        ctx.outputs[0][i] = wV;
        ctx.outputs[1][i] = pV;
        ctx.outputs[2][i] = red_ * AUDIO_NOMINAL_V;
        ctx.outputs[3][i] = metal * AUDIO_NOMINAL_V;
        ctx.outputs[4][i] = shASlew_;
        ctx.outputs[5][i] = shB_;
    }
}

void NoiseSampleHold::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = shASlew_;
    aux[1] = shB_;
}

// ============================================================================
// 34. XFAD·2 — Dual CV Crossfader / Morph Switch
// In:  0=A1, 1=B1, 2=CV1, 3=A2, 4=B2, 5=CV2 (normals to CV1)
// Out: 0=OUT1, 1=OUT2
// Params: 0=MIX1, 1=MIX2, 2=LAW (0=LIN for CV, 1=EQP for Audio)
// ============================================================================
DualCrossfader::DualCrossfader(int32_t id)
    : Module(id, ModuleType::XFAD_2, /*in*/6, /*out*/2, /*params*/3) {
    setParam(0, 0.50f);
    setParam(1, 0.50f);
    setParam(2, 0.0f);
}

void DualCrossfader::process(const ProcessContext& ctx) noexcept {
    const float m1 = std::clamp(getParam(0), 0.0f, 1.0f);
    const float m2 = std::clamp(getParam(1), 0.0f, 1.0f);
    const bool eqp = getParam(2) >= 0.5f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float cv1 = ctx.inputConnected[2] ? (ctx.inputs[2][i] * 0.1f) : 0.0f;
        const float cv2 = ctx.inputConnected[5] ? (ctx.inputs[5][i] * 0.1f) : cv1;
        const float p1 = std::clamp(m1 + cv1, 0.0f, 1.0f);
        const float p2 = std::clamp(m2 + cv2, 0.0f, 1.0f);

        const float a1 = ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f;
        const float b1 = ctx.inputConnected[1] ? ctx.inputs[1][i] : 0.0f;
        const float a2 = ctx.inputConnected[3] ? ctx.inputs[3][i] : 0.0f;
        const float b2 = ctx.inputConnected[4] ? ctx.inputs[4][i] : 0.0f;

        if (eqp) {
            ctx.outputs[0][i] = a1 * std::cos(p1 * PI_F * 0.5f) + b1 * std::sin(p1 * PI_F * 0.5f);
            ctx.outputs[1][i] = a2 * std::cos(p2 * PI_F * 0.5f) + b2 * std::sin(p2 * PI_F * 0.5f);
        } else {
            ctx.outputs[0][i] = a1 * (1.0f - p1) + b1 * p1;
            ctx.outputs[1][i] = a2 * (1.0f - p2) + b2 * p2;
        }
        lastPos_[0] = p1;
        lastPos_[1] = p2;
    }
}

void DualCrossfader::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = lastPos_[0];
    aux[1] = lastPos_[1];
}

// ============================================================================
// 35. BOOL·4 — Analog & Gate Logic (AND, OR, XOR, MIN, MAX, AVG)
// In:  0=IN_A, 1=IN_B
// Out: 0=AND, 1=OR, 2=XOR, 3=MIN, 4=MAX, 5=AVG
// Params: 0=THRESH (-2..+5V)
// ============================================================================
BoolAnalogLogic::BoolAnalogLogic(int32_t id)
    : Module(id, ModuleType::BOOL_4, /*in*/2, /*out*/6, /*params*/1) {
    setParam(0, 0.45f); // ~+1.15V
}

void BoolAnalogLogic::process(const ProcessContext& ctx) noexcept {
    const float th = -2.0f + std::clamp(getParam(0), 0.0f, 1.0f) * 7.0f;
    for (int i = 0; i < ctx.blockSize; ++i) {
        const float a = ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f;
        const float b = ctx.inputConnected[1] ? ctx.inputs[1][i] : 0.0f;
        const bool hiA = a >= th;
        const bool hiB = b >= th;
        const bool gAnd = hiA && hiB;
        const bool gOr  = hiA || hiB;
        const bool gXor = hiA != hiB;

        ctx.outputs[0][i] = gAnd ? GATE_HIGH_V : 0.0f;
        ctx.outputs[1][i] = gOr  ? GATE_HIGH_V : 0.0f;
        ctx.outputs[2][i] = gXor ? GATE_HIGH_V : 0.0f;
        ctx.outputs[3][i] = std::min(a, b);
        ctx.outputs[4][i] = std::max(a, b);
        ctx.outputs[5][i] = 0.5f * (a + b);

        lastGates_[0] = gAnd ? 1.0f : 0.0f;
        lastGates_[1] = gOr  ? 1.0f : 0.0f;
        lastGates_[2] = gXor ? 1.0f : 0.0f;
    }
}

void BoolAnalogLogic::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = lastGates_[0];
    aux[1] = lastGates_[1];
    aux[2] = lastGates_[2];
}

// ============================================================================
// 36. FFB·4 — 4-Band Resonant Fixed Filter Bank (West Coast / Percussion Sculptor)
// In:  0=IN, 1=SHIFT_CV
// Out: 0=MIX, 1=ODD (B1+B3), 2=EVEN (B2+B4)
// Params: 0..3=B1..B4 gains, 4=RES (Q), 5=SHIFT (±1.5 oct)
// ============================================================================
FixedFilterBank4::FixedFilterBank4(int32_t id)
    : Module(id, ModuleType::FFB_4, /*in*/2, /*out*/3, /*params*/6) {
    setParam(0, 0.70f); // LOW 140 Hz
    setParam(1, 0.80f); // LMID 480 Hz
    setParam(2, 0.75f); // HMID 1.5 kHz
    setParam(3, 0.65f); // HIGH 4.2 kHz
    setParam(4, 0.55f); // RES
    setParam(5, 0.50f); // SHIFT 0 oct
    reset(48000.0f);
}

void FixedFilterBank4::reset(float /*sampleRate*/) noexcept {
    for (int b = 0; b < 4; ++b) {
        ic1_[b] = ic2_[b] = 0.0f;
        gainSm_[b].reset(getParam(b));
    }
}

void FixedFilterBank4::process(const ProcessContext& ctx) noexcept {
    static constexpr float BASE_HZ[4] = { 140.0f, 480.0f, 1500.0f, 4200.0f };
    float gains[4];
    for (int b = 0; b < 4; ++b) gains[b] = gainSm_[b].step(std::clamp(getParam(b), 0.0f, 1.0f)) * 1.8f;
    const float res = std::clamp(getParam(4), 0.0f, 1.0f);
    const float k = 0.90f - res * 0.80f; // damping (0.90 wide .. 0.10 ringing)
    const float shiftOct = (std::clamp(getParam(5), 0.0f, 1.0f) - 0.5f) * 3.0f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float x = ctx.inputConnected[0] ? (ctx.inputs[0][i] / AUDIO_NOMINAL_V) : 0.0f;
        const float cvOct = ctx.inputConnected[1] ? (ctx.inputs[1][i] * 0.4f) : 0.0f;
        const float mul = std::exp2(std::clamp(shiftOct + cvOct, -2.5f, 2.5f));

        float bandOut[4];
        for (int b = 0; b < 4; ++b) {
            const float fc = std::clamp(BASE_HZ[b] * mul, 35.0f, ctx.sampleRate * 0.42f);
            const float g = std::tan(PI_F * fc * ctx.invSampleRate);
            const float a1 = 1.0f / (1.0f + g * (g + k));
            const float a2 = g * a1;
            const float a3 = g * a2;
            const float v3 = x - ic2_[b];
            const float v1 = a1 * ic1_[b] + a2 * v3;
            const float v2 = ic2_[b] + a2 * ic1_[b] + a3 * v3;
            ic1_[b] = fastTanh((2.0f * v1 - ic1_[b]) * 0.95f) * 1.052f;
            ic2_[b] = fastTanh((2.0f * v2 - ic2_[b]) * 0.95f) * 1.052f;
            bandOut[b] = v1 * gains[b] * AUDIO_NOMINAL_V;
        }
        const float odd  = bandOut[0] + bandOut[2];
        const float even = bandOut[1] + bandOut[3];
        ctx.outputs[0][i] = odd + even;
        ctx.outputs[1][i] = odd;
        ctx.outputs[2][i] = even;
    }
}

// ============================================================================
// 37. JUN·6 — Warm 24dB OTA Low-Pass + Static HPF + Stereo BBD Chorus
// In:  0=IN, 1=CV, 2=FM
// Out: 0=OUT_L, 1=OUT_R
// Params: 0=CUTOFF, 1=RES, 2=CV_AMT, 3=HPF (0..3), 4=CHORUS (0=OFF,1=I,2=II), 5=DRIVE
// ============================================================================
VcfJune::VcfJune(int32_t id)
    : Module(id, ModuleType::VCF_JUNE, /*in*/3, /*out*/2, /*params*/6) {
    chBuf_.assign(CH_LEN, 0.0f);
    setParam(0, 0.62f); // CUTOFF
    setParam(1, 0.38f); // RES
    setParam(2, 0.55f); // CV_AMT
    setParam(3, 0.0f);  // HPF OFF
    setParam(4, 1.0f);  // CHORUS I
    setParam(5, 0.25f); // DRIVE
    reset(48000.0f);
}

void VcfJune::reset(float /*sampleRate*/) noexcept {
    for (int k = 0; k < 4; ++k) s_[k] = 0.0f;
    hpPrevIn_ = hpPrevOut_ = 0.0f;
    std::fill(chBuf_.begin(), chBuf_.end(), 0.0f);
    chWrite_ = 0;
    chPhase_ = 0.0f;
    cutSm_.reset(getParam(0));
    resSm_.reset(getParam(1));
}

void VcfJune::process(const ProcessContext& ctx) noexcept {
    static constexpr float HP_HZ[4] = { 0.0f, 80.0f, 220.0f, 520.0f };
    const float cutBase = cutSm_.step(std::clamp(getParam(0), 0.0f, 1.0f));
    const float resBase = resSm_.step(std::clamp(getParam(1), 0.0f, 1.0f));
    const float cvAmt   = std::clamp(getParam(2), 0.0f, 1.0f);
    const int hpfMode   = std::clamp(static_cast<int>(std::lround(getParam(3))), 0, 3);
    const int chMode    = std::clamp(static_cast<int>(std::lround(getParam(4))), 0, 2);
    const float drive   = 1.0f + std::clamp(getParam(5), 0.0f, 1.0f) * 2.2f;

    const float hpAlpha = (hpfMode == 0) ? 1.0f
        : (1.0f / (1.0f + TWO_PI_F * HP_HZ[hpfMode] * ctx.invSampleRate));
    const float chRateHz = (chMode == 2) ? 0.86f : 0.51f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        float x = ctx.inputConnected[0] ? (ctx.inputs[0][i] / AUDIO_NOMINAL_V) : 0.0f;
        if (hpfMode > 0) {
            const float yHp = hpAlpha * (hpPrevOut_ + x - hpPrevIn_);
            hpPrevIn_ = x;
            hpPrevOut_ = yHp;
            x = yHp;
        }

        const float cv = (ctx.inputConnected[1] ? ctx.inputs[1][i] * 0.08f * cvAmt : 0.0f)
                       + (ctx.inputConnected[2] ? ctx.inputs[2][i] * 0.05f : 0.0f);
        const float cutNorm = std::clamp(cutBase + cv, 0.0f, 1.0f);
        const float fc = 22.0f * std::exp2(cutNorm * 9.5f);
        const float g = std::clamp(1.0f - std::exp(-TWO_PI_F * fc * ctx.invSampleRate), 0.001f, 0.82f);

        // Warm OTA 4-pole cascade with smooth self-oscillation ceiling
        const float fb = resBase * 3.85f * fastTanh(s_[3] * 1.15f);
        float u = fastTanh((x * drive - fb) * 0.85f) * 1.176f;
        for (int k = 0; k < 4; ++k) {
            s_[k] += (u - s_[k]) * g;
            u = s_[k];
        }
        const float filtV = s_[3] * AUDIO_NOMINAL_V;

        if (chMode == 0) {
            ctx.outputs[0][i] = filtV;
            ctx.outputs[1][i] = filtV;
        } else {
            chBuf_[chWrite_] = filtV;
            chPhase_ += chRateHz * ctx.invSampleRate;
            if (chPhase_ >= 1.0f) chPhase_ -= 1.0f;
            const float tri = 1.0f - 4.0f * std::fabs(chPhase_ - 0.5f); // -1..+1
            const float depthMs = (chMode == 2) ? 2.4f : 1.7f;
            const float dL = (4.8f + tri * depthMs) * 0.001f * ctx.sampleRate;
            const float dR = (4.8f - tri * depthMs) * 0.001f * ctx.sampleRate;

            auto readInterp = [&](float d) -> float {
                float pos = static_cast<float>(chWrite_) - d;
                while (pos < 0.0f) pos += CH_LEN;
                const int i0 = static_cast<int>(pos) & (CH_LEN - 1);
                const int i1 = (i0 + 1) & (CH_LEN - 1);
                const float f = pos - std::floor(pos);
                return chBuf_[i0] * (1.0f - f) + chBuf_[i1] * f;
            };
            const float wetL = readInterp(dL);
            const float wetR = readInterp(dR);
            chWrite_ = (chWrite_ + 1) & (CH_LEN - 1);
            ctx.outputs[0][i] = filtV * 0.65f + wetL * 0.55f;
            ctx.outputs[1][i] = filtV * 0.65f + wetR * 0.55f;
        }
    }
}

// ============================================================================
// 38. SK·20 — Dual Sallen-Key HP + LP Diode-Clipped Screamer
// In:  0=IN, 1=HP_CV, 2=LP_CV (normals HP_CV)
// Out: 0=OUT (HP->LP), 1=HP_OUT
// Params: 0=HP_CUT, 1=HP_PEAK, 2=LP_CUT, 3=LP_PEAK, 4=CV_AMT, 5=DRIVE
// ============================================================================
VcfSk20::VcfSk20(int32_t id)
    : Module(id, ModuleType::VCF_SK20, /*in*/3, /*out*/2, /*params*/6) {
    setParam(0, 0.12f); // HP_CUT
    setParam(1, 0.35f); // HP_PEAK
    setParam(2, 0.65f); // LP_CUT
    setParam(3, 0.60f); // LP_PEAK
    setParam(4, 0.55f); // CV_AMT
    setParam(5, 0.45f); // DRIVE
    reset(48000.0f);
}

void VcfSk20::reset(float /*sampleRate*/) noexcept {
    hp1_ = hp2_ = lp1_ = lp2_ = 0.0f;
    hpSm_.reset(getParam(0));
    lpSm_.reset(getParam(2));
}

void VcfSk20::process(const ProcessContext& ctx) noexcept {
    const float hpBase = hpSm_.step(std::clamp(getParam(0), 0.0f, 1.0f));
    const float hpRes  = std::clamp(getParam(1), 0.0f, 1.0f) * 2.15f;
    const float lpBase = lpSm_.step(std::clamp(getParam(2), 0.0f, 1.0f));
    const float lpRes  = std::clamp(getParam(3), 0.0f, 1.0f) * 2.15f;
    const float cvAmt  = std::clamp(getParam(4), 0.0f, 1.0f);
    const float drive  = 1.0f + std::clamp(getParam(5), 0.0f, 1.0f) * 3.0f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float raw = ctx.inputConnected[0] ? (ctx.inputs[0][i] / AUDIO_NOMINAL_V) * drive : 0.0f;
        const float hpCv = ctx.inputConnected[1] ? ctx.inputs[1][i] * 0.08f * cvAmt : 0.0f;
        const float lpCv = ctx.inputConnected[2] ? ctx.inputs[2][i] * 0.08f * cvAmt : hpCv;

        // Stage 1: Sallen-Key Resonant High-Pass with diode-clipped peak feedback
        const float fcHp = 28.0f * std::exp2(std::clamp(hpBase + hpCv, 0.0f, 1.0f) * 8.5f);
        const float gHp = std::clamp(1.0f - std::exp(-TWO_PI_F * fcHp * ctx.invSampleRate), 0.001f, 0.85f);
        const float hpFb = fastTanh((hp1_ - hp2_) * hpRes);
        const float hpIn = raw + hpFb;
        hp1_ += (hpIn - hp1_) * gHp;
        const float hpMid = hpIn - hp1_;
        hp2_ += (hpMid - hp2_) * gHp;
        const float hpOut = hpMid - hp2_;

        // Stage 2: Sallen-Key Resonant Low-Pass with diode-clipped screamer feedback
        const float fcLp = 35.0f * std::exp2(std::clamp(lpBase + lpCv, 0.0f, 1.0f) * 8.8f);
        const float gLp = std::clamp(1.0f - std::exp(-TWO_PI_F * fcLp * ctx.invSampleRate), 0.001f, 0.85f);
        const float lpFb = fastTanh((lp1_ - lp2_) * lpRes);
        lp1_ += (fastTanh(hpOut + lpFb) - lp1_) * gLp;
        lp2_ += (lp1_ - lp2_) * gLp;

        ctx.outputs[0][i] = lp2_ * AUDIO_NOMINAL_V;
        ctx.outputs[1][i] = hpOut * AUDIO_NOMINAL_V;
    }
}

// ============================================================================
// 39. PLL·1 — Analog Phase-Locked Loop (4046-style Audio & CV Synth)
// In:  0=SIG_IN (audio or slow CV/clock), 1=FM_CV
// Out: 0=VCO (±5V), 1=COMP (raw phase detector), 2=SUB (/2), 3=LPF (tracking CV), 4=LOCK (+10V)
// Params: 0=LAG (loop filter), 1=MULT (1..16), 2=RANGE, 3=COMP (0=XOR,1=PFD), 4=WAVE (0=SQR,1=SAW,2=TRI)
// ============================================================================
PllSynth::PllSynth(int32_t id)
    : Module(id, ModuleType::PLL_SYNC, /*in*/2, /*out*/5, /*params*/5) {
    setParam(0, 0.45f); // LAG
    setParam(1, 0.0f);  // MULT 1x
    setParam(2, 0.50f); // RANGE center
    setParam(3, 1.0f);  // PFD (locks cleanly over wide octave ranges!)
    setParam(4, 0.0f);  // SQR
    reset(48000.0f);
}

void PllSynth::reset(float /*sampleRate*/) noexcept {
    vcoPhase_ = 0.0f;
    divCount_ = 0;
    fbSq_ = inSq_ = subSq_ = false;
    pfdState_ = 0;
    lpfCv_ = 0.0f;
    errAvg_ = 1.0f;
    locked_ = false;
    inEdge_.reset();
    fbEdge_.reset();
}

void PllSynth::process(const ProcessContext& ctx) noexcept {
    const float lagNorm = std::clamp(getParam(0), 0.0f, 1.0f);
    // Loop filter corner: fast glitchy (~180 Hz) down to syrupy portamento (~1.2 Hz)
    const float lpfHz = 180.0f * std::pow(0.0065f, lagNorm);
    const float lpfC = std::clamp(1.0f - std::exp(-TWO_PI_F * lpfHz * ctx.invSampleRate), 0.0001f, 0.6f);
    const int mult = std::clamp(1 + static_cast<int>(std::lround(std::clamp(getParam(1), 0.0f, 1.0f) * 15.0f)), 1, 16);
    const float rangeOct = (std::clamp(getParam(2), 0.0f, 1.0f) - 0.5f) * 6.0f;
    const bool usePfd = getParam(3) >= 0.5f;
    const int wave = std::clamp(static_cast<int>(std::lround(getParam(4))), 0, 2);

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float sig = ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f;
        const bool prevIn = inSq_;
        if (!inSq_ && sig > 0.25f) inSq_ = true;
        else if (inSq_ && sig < -0.25f) inSq_ = false;
        const bool inRose = (!prevIn && inSq_);

        const bool prevFb = fbSq_;
        // Internal VCO advances
        const float fmCv = ctx.inputConnected[1] ? ctx.inputs[1][i] : 0.0f;
        const float vcoHz = voltsToHz(rangeOct + lpfCv_ * 3.5f + fmCv);
        vcoPhase_ += vcoHz * ctx.invSampleRate;
        if (vcoPhase_ >= 1.0f) {
            vcoPhase_ -= std::floor(vcoPhase_);
            subSq_ = !subSq_;
            if (++divCount_ >= mult) {
                divCount_ = 0;
                fbSq_ = !fbSq_;
            }
        }
        const bool fbRose = (!prevFb && fbSq_);

        // Phase detector (XOR or 3-state edge-triggered PFD)
        float compV = 0.0f;
        if (usePfd) {
            if (inRose && !fbRose) pfdState_ = std::min(1, pfdState_ + 1);
            else if (fbRose && !inRose) pfdState_ = std::max(-1, pfdState_ - 1);
            else if (inRose && fbRose) pfdState_ = 0;
            compV = static_cast<float>(pfdState_);
        } else {
            compV = (inSq_ != fbSq_) ? 1.0f : -1.0f;
        }

        // Loop filter integrates phase error into VCO pitch CV
        lpfCv_ = std::clamp(lpfCv_ + (compV - lpfCv_ * 0.12f) * lpfC * 1.6f, -2.5f, 2.5f);
        errAvg_ += (std::fabs(compV) - errAvg_) * 0.002f;
        locked_ = ctx.inputConnected[0] && (errAvg_ < 0.45f);

        const float vcoWave = (wave == 0)
            ? ((vcoPhase_ < 0.5f) ? 1.0f : -1.0f)
            : (wave == 1 ? (2.0f * vcoPhase_ - 1.0f) : (1.0f - 4.0f * std::fabs(vcoPhase_ - 0.5f)));

        ctx.outputs[0][i] = vcoWave * AUDIO_NOMINAL_V;
        ctx.outputs[1][i] = compV * AUDIO_NOMINAL_V;
        ctx.outputs[2][i] = subSq_ ? AUDIO_NOMINAL_V : -AUDIO_NOMINAL_V;
        ctx.outputs[3][i] = lpfCv_ * 2.0f;
        ctx.outputs[4][i] = locked_ ? GATE_HIGH_V : 0.0f;
    }
}

void PllSynth::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = locked_ ? 1.0f : 0.0f;
    aux[1] = lpfCv_;
}

// ============================================================================
// 40. PHS·1 — DC-Coupled 4/6/8-Stage VC Resonant Phaser (Works on Audio & CV!)
// In:  0=IN (audio or slow CV/LFO), 1=CV
// Out: 0=OUT (dry+wet notches), 1=ALLPASS (100% phase-shifted for quadrature CV!)
// Params: 0=FREQ (0.4 Hz .. 8 kHz), 1=FDBK (-0.92..+0.92), 2=MIX, 3=STAGES (0=4,1=6,2=8), 4=LFO_RATE, 5=LFO_AMT
// ============================================================================
VcPhaser::VcPhaser(int32_t id)
    : Module(id, ModuleType::PHS_VC, /*in*/2, /*out*/2, /*params*/6) {
    setParam(0, 0.45f); // FREQ
    setParam(1, 0.72f); // FDBK (+0.4)
    setParam(2, 0.55f); // MIX
    setParam(3, 1.0f);  // 6 stages
    setParam(4, 0.28f); // LFO_RATE
    setParam(5, 0.35f); // LFO_AMT
    reset(48000.0f);
}

void VcPhaser::reset(float /*sampleRate*/) noexcept {
    for (int s = 0; s < 8; ++s) { x1_[s] = y1_[s] = 0.0f; }
    fb_ = 0.0f;
    lfoPhase_ = 0.0f;
    freqSm_.reset(getParam(0));
    fbSm_.reset(getParam(1));
}

void VcPhaser::process(const ProcessContext& ctx) noexcept {
    const float fBase   = freqSm_.step(std::clamp(getParam(0), 0.0f, 1.0f));
    const float fbGain  = (fbSm_.step(std::clamp(getParam(1), 0.0f, 1.0f)) - 0.5f) * 1.84f;
    const float mix     = std::clamp(getParam(2), 0.0f, 1.0f);
    const int stages    = 4 + std::clamp(static_cast<int>(std::lround(getParam(3))), 0, 2) * 2;
    const float lfoHz   = 0.04f * std::exp2(std::clamp(getParam(4), 0.0f, 1.0f) * 8.0f);
    const float lfoAmt  = std::clamp(getParam(5), 0.0f, 1.0f) * 0.40f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        lfoPhase_ += lfoHz * ctx.invSampleRate;
        if (lfoPhase_ >= 1.0f) lfoPhase_ -= 1.0f;
        const float lfo = std::sin(lfoPhase_ * TWO_PI_F) * lfoAmt;

        const float cv = ctx.inputConnected[1] ? (ctx.inputs[1][i] * 0.08f) : 0.0f;
        const float fNorm = std::clamp(fBase + cv + lfo, 0.0f, 1.0f);
        // Sweeps from 0.4 Hz (true CV-rate phase shifting!) up to 8 kHz (audio-rate notches!)
        const float fc = 0.4f * std::pow(20000.0f, fNorm);
        const float k = std::tan(PI_F * std::min(fc, ctx.sampleRate * 0.40f) * ctx.invSampleRate);
        const float a = (1.0f - k) / (1.0f + k);

        const float dry = ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f;
        float sig = dry + fastTanh((fb_ * fbGain) / 9.0f) * 9.0f;
        for (int s = 0; s < stages; ++s) {
            // 100% DC-coupled bilinear first-order all-pass: H(0) = +1!
            const float y = a * (sig - y1_[s]) + x1_[s];
            x1_[s] = sig;
            y1_[s] = y;
            sig = y;
        }
        fb_ = sig;

        ctx.outputs[0][i] = dry * (1.0f - mix) + (dry + sig) * 0.5f * mix;
        ctx.outputs[1][i] = sig;
    }
}

} // namespace patchcart
