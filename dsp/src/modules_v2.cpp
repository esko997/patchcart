#include "patchcart/modules.hpp"
#include <cmath>

namespace patchcart {

// ============================================================================
// 21. ADD·P — Precision Adder (calibrated 1V/Oct summing + Oct/Semi transpose)
// In:  0=IN1, 1=IN2, 2=IN3, 3=IN4
// Out: 0=SUM, 1=INV
// Params: 0=OCT (-3..+3), 1=SEMI (0..1 -> -12..+12), 2..5=SIGN1..4 (0=+, 1=-)
// ============================================================================
PrecisionAdder::PrecisionAdder(int32_t id)
    : Module(id, ModuleType::ADD_PREC, /*in*/4, /*out*/2, /*params*/6) {
    setParam(0, 0.0f);  // OCT 0
    setParam(1, 0.5f);  // SEMI 0
    setParam(2, 0.0f);  // SIGN1 +
    setParam(3, 0.0f);  // SIGN2 +
    setParam(4, 0.0f);  // SIGN3 +
    setParam(5, 0.0f);  // SIGN4 +
}

void PrecisionAdder::process(const ProcessContext& ctx) noexcept {
    const float oct = std::clamp(std::round(getParam(0)), -3.0f, 3.0f);
    const float semi = std::round((std::clamp(getParam(1), 0.0f, 1.0f) - 0.5f) * 24.0f);
    const float transV = oct + semi * (1.0f / 12.0f);
    const float s0 = (getParam(2) >= 0.5f) ? -1.0f : 1.0f;
    const float s1 = (getParam(3) >= 0.5f) ? -1.0f : 1.0f;
    const float s2 = (getParam(4) >= 0.5f) ? -1.0f : 1.0f;
    const float s3 = (getParam(5) >= 0.5f) ? -1.0f : 1.0f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        float sum = transV;
        if (ctx.inputConnected[0]) sum += s0 * ctx.inputs[0][i];
        if (ctx.inputConnected[1]) sum += s1 * ctx.inputs[1][i];
        if (ctx.inputConnected[2]) sum += s2 * ctx.inputs[2][i];
        if (ctx.inputConnected[3]) sum += s3 * ctx.inputs[3][i];
        ctx.outputs[0][i] = sum;
        ctx.outputs[1][i] = -sum;
        lastOut_ = sum;
    }
}

void PrecisionAdder::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = lastOut_;
}

// ============================================================================
// 22. SM·4 — 4-Channel Switched Mult (Steevio live improv workhorse)
// In:  0=IN_A, 1=IN_B (normals to IN_A), 2..5=TOG1..4
// Out: 0=OUT1, 1=OUT2, 2=OUT3, 3=OUT4, 4=SUM
// Params: 0..3=CH1..4 (0/1), 4=MODE (0=LATCH, 1=MOM)
// ============================================================================
SwitchedMult::SwitchedMult(int32_t id)
    : Module(id, ModuleType::SW_MULT, /*in*/6, /*out*/5, /*params*/5) {
    setParam(0, 1.0f);
    setParam(1, 1.0f);
    setParam(2, 0.0f);
    setParam(3, 0.0f);
    setParam(4, 0.0f); // LATCH
    reset(48000.0f);
}

void SwitchedMult::reset(float /*sampleRate*/) noexcept {
    for (int c = 0; c < 4; ++c) {
        const float p = getParam(c);
        gateState_[c] = p >= 0.5f;
        lastParam_[c] = p;
        tog_[c].reset();
    }
}

void SwitchedMult::process(const ProcessContext& ctx) noexcept {
    const bool momMode = getParam(4) >= 0.5f;
    for (int c = 0; c < 4; ++c) {
        const float p = getParam(c);
        if (std::fabs(p - lastParam_[c]) > 0.25f) {
            gateState_[c] = (p >= 0.5f);
            lastParam_[c] = p;
        }
    }

    const float* inA = ctx.inputs[0];
    const float* inB = ctx.inputConnected[1] ? ctx.inputs[1] : ctx.inputs[0];
    const bool hasA = ctx.inputConnected[0];
    const bool hasB = ctx.inputConnected[1] || hasA;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float vA = hasA ? inA[i] : 0.0f;
        const float vB = hasB ? inB[i] : 0.0f;
        float sum = 0.0f;
        for (int c = 0; c < 4; ++c) {
            bool active = gateState_[c];
            if (ctx.inputConnected[2 + c]) {
                const bool rose = tog_[c].process(ctx.inputs[2 + c][i]);
                if (momMode) {
                    active = tog_[c].high || gateState_[c];
                } else if (rose) {
                    gateState_[c] = !gateState_[c];
                    active = gateState_[c];
                }
            }
            const float out = active ? ((c < 2) ? vA : vB) : 0.0f;
            ctx.outputs[c][i] = out;
            sum += out;
        }
        ctx.outputs[4][i] = sum;
    }
}

void SwitchedMult::fillAuxTelemetry(float aux[4]) const noexcept {
    for (int c = 0; c < 4; ++c) aux[c] = gateState_[c] ? 1.0f : 0.0f;
}

// ============================================================================
// 23. LFSR·1 — Generic Linear Feedback Shift Register (slow CV to audio noise)
// In:  0=CLK (normals internal), 1=DATA (bit flip/inject), 2=RST
// Out: 0=DAC (±5V stepped), 1=BIT0, 2=BIT3, 3=BIT7, 4=NOISE (±5V 1-bit)
// Params: 0=RATE, 1=PROB, 2=LEN (4..16), 3=TAPS (0=MAX,1=FIB,2=GAL,3=RING), 4=SCALE
// ============================================================================
LfsrRegister::LfsrRegister(int32_t id)
    : Module(id, ModuleType::LFSR_REG, /*in*/3, /*out*/5, /*params*/5) {
    setParam(0, 0.25f); // RATE (~12 Hz)
    setParam(1, 0.10f); // PROB (mostly locked loop, occasional mutation)
    setParam(2, 0.33f); // LEN (8 bits)
    setParam(3, 0.0f);  // TAPS (MAX length)
    setParam(4, 0.80f); // SCALE
    reset(48000.0f);
}

void LfsrRegister::reset(float /*sampleRate*/) noexcept {
    reg_ = 0xACE1u;
    phase_ = 0.0f;
    clk_.reset();
    rst_.reset();
}

void LfsrRegister::process(const ProcessContext& ctx) noexcept {
    const float rateNorm = std::clamp(getParam(0), 0.0f, 1.0f);
    // Exponential rate from 0.5 Hz (slow generative) up to 18 kHz (pitched digital noise)
    const float rateHz = 0.5f * std::pow(36000.0f, rateNorm);
    const float prob = std::clamp(getParam(1), 0.0f, 1.0f);
    const int len = std::clamp(4 + static_cast<int>(std::lround(std::clamp(getParam(2), 0.0f, 1.0f) * 12.0f)), 4, 16);
    const int taps = std::clamp(static_cast<int>(std::lround(getParam(3))), 0, 3);
    const float scale = std::clamp(getParam(4), 0.0f, 1.0f) * AUDIO_NOMINAL_V;
    const uint16_t mask = static_cast<uint16_t>((len == 16) ? 0xFFFFu : ((1u << len) - 1u));

    for (int i = 0; i < ctx.blockSize; ++i) {
        if (ctx.inputConnected[2] && rst_.process(ctx.inputs[2][i])) {
            reg_ = static_cast<uint16_t>(0xACE1u & mask);
            if (reg_ == 0u) reg_ = 1u;
            phase_ = 0.0f;
        }

        bool stepNow = false;
        if (ctx.inputConnected[0]) {
            stepNow = clk_.process(ctx.inputs[0][i]);
        } else {
            phase_ += rateHz * ctx.invSampleRate;
            if (phase_ >= 1.0f) {
                phase_ -= std::floor(phase_);
                stepNow = true;
            }
        }

        if (stepNow) {
            const uint16_t top = static_cast<uint16_t>((reg_ >> (len - 1)) & 1u);
            uint16_t fb = top;
            if (taps == 0) {
                // Maximal-ish XOR taps scaled to current register length
                const uint16_t t1 = static_cast<uint16_t>((reg_ >> std::max(0, len - 2)) & 1u);
                const uint16_t t2 = static_cast<uint16_t>((reg_ >> std::max(0, len - 4)) & 1u);
                const uint16_t t3 = static_cast<uint16_t>((reg_ >> (len / 2)) & 1u);
                fb = top ^ t1 ^ t2 ^ t3;
            } else if (taps == 1) {
                // Sparse 2-tap Fibonacci
                const uint16_t t1 = static_cast<uint16_t>((reg_ >> std::max(0, len - 3)) & 1u);
                fb = top ^ t1;
            } else if (taps == 2) {
                // 3-tap asymmetric
                const uint16_t t1 = static_cast<uint16_t>((reg_ >> 1) & 1u);
                const uint16_t t2 = static_cast<uint16_t>((reg_ >> std::max(0, len - 2)) & 1u);
                fb = top ^ t1 ^ t2;
            } else {
                // Pure ring shift (0-tap rotating loop)
                fb = top;
            }

            if (ctx.inputConnected[1] && ctx.inputs[1][i] >= GATE_RISE_V) {
                fb ^= 1u;
            }
            if (prob > 0.001f) {
                rng_ = rng_ * 1664525u + 1013904223u;
                const float u = static_cast<float>(rng_ >> 8) * (1.0f / 16777216.0f);
                if (u < prob) fb ^= 1u;
            }

            reg_ = static_cast<uint16_t>(((reg_ << 1) | (fb & 1u)) & mask);
            if (reg_ == 0u && prob < 0.99f) reg_ = 1u;
        }

        const uint8_t byteVal = static_cast<uint8_t>(reg_ & 0xFFu);
        const float dacNorm = (static_cast<float>(byteVal) * (1.0f / 127.5f)) - 1.0f;
        ctx.outputs[0][i] = dacNorm * scale;
        ctx.outputs[1][i] = (reg_ & 1u) ? GATE_HIGH_V : 0.0f;
        ctx.outputs[2][i] = (reg_ & 8u) ? GATE_HIGH_V : 0.0f;
        ctx.outputs[3][i] = (reg_ & 128u) ? GATE_HIGH_V : 0.0f;
        ctx.outputs[4][i] = (reg_ & 1u) ? AUDIO_NOMINAL_V : -AUDIO_NOMINAL_V;
    }
}

void LfsrRegister::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = static_cast<float>(reg_ & 0xFFu);
    aux[1] = static_cast<float>(4 + static_cast<int>(std::lround(std::clamp(getParam(2), 0.0f, 1.0f) * 12.0f)));
}

// ============================================================================
// 24. CXO·1 — West Coast Complex Dual Oscillator (Carrier + Modulator + TZFM + Fold)
// In:  0=V/OCT, 1=MOD_V/O (normals to V/OCT), 2=FM_CV, 3=FOLD_CV, 4=EXT_FM
// Out: 0=TIMBRE (folded), 1=CAR (pure sine), 2=MOD, 3=RM (4-quadrant ring mod)
// Params: 0=CAR_FREQ, 1=MOD_RATIO, 2=FM_INDEX, 3=FOLD, 4=SYMM, 5=MOD_RANGE (0=AUD,1=LFO)
// ============================================================================
ComplexDualOsc::ComplexDualOsc(int32_t id)
    : Module(id, ModuleType::CXO_DUAL, /*in*/5, /*out*/4, /*params*/6) {
    setParam(0, 0.50f); // CAR_FREQ (C4)
    setParam(1, 0.45f); // MOD_RATIO (~1.5x)
    setParam(2, 0.25f); // FM_INDEX
    setParam(3, 0.30f); // FOLD
    setParam(4, 0.50f); // SYMM
    setParam(5, 0.0f);  // AUDIO range
    reset(48000.0f);
}

void ComplexDualOsc::reset(float /*sampleRate*/) noexcept {
    carPhase_ = 0.0f;
    modPhase_ = 0.0f;
    carSm_.reset(getParam(0));
    modSm_.reset(getParam(1));
    idxSm_.reset(getParam(2));
    foldSm_.reset(getParam(3));
    symSm_.reset(getParam(4));
}

void ComplexDualOsc::process(const ProcessContext& ctx) noexcept {
    const float carOct = (carSm_.step(std::clamp(getParam(0), 0.0f, 1.0f)) - 0.5f) * 6.0f;
    const float modOct = (modSm_.step(std::clamp(getParam(1), 0.0f, 1.0f)) - 0.5f) * 5.0f;
    const float fmBase = idxSm_.step(std::clamp(getParam(2), 0.0f, 1.0f));
    const float foldBase = foldSm_.step(std::clamp(getParam(3), 0.0f, 1.0f));
    const float symm = (symSm_.step(std::clamp(getParam(4), 0.0f, 1.0f)) - 0.5f) * 1.6f;
    const float lfoDrop = (getParam(5) >= 0.5f) ? -6.0f : 0.0f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float vCar = ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f;
        const float vMod = ctx.inputConnected[1] ? ctx.inputs[1][i] : vCar;

        const float modHz = voltsToHz(vMod + carOct + modOct + lfoDrop);
        modPhase_ += modHz * ctx.invSampleRate;
        if (modPhase_ >= 1.0f) modPhase_ -= std::floor(modPhase_);
        const float modSin = std::sin(modPhase_ * TWO_PI_F);

        const float fmCv = ctx.inputConnected[2] ? (ctx.inputs[2][i] * 0.1f) : 0.0f;
        const float idx = std::clamp(fmBase + fmCv, 0.0f, 1.5f) * 5.0f;
        const float extFm = ctx.inputConnected[4] ? (ctx.inputs[4][i] * 0.4f) : 0.0f;

        const float carHz = voltsToHz(vCar + carOct);
        // True thru-zero linear FM: phase can reverse smoothly when mod * idx < -1
        const float dtCar = (carHz * ctx.invSampleRate) * (1.0f + modSin * idx + extFm);
        carPhase_ += dtCar;
        carPhase_ -= std::floor(carPhase_);
        if (carPhase_ < 0.0f) carPhase_ += 1.0f;

        const float carSin = std::sin(carPhase_ * TWO_PI_F);

        // West Coast timbre wavefolder (smooth sinusoidal folding + asymmetry)
        const float fCv = ctx.inputConnected[3] ? (ctx.inputs[3][i] * 0.1f) : 0.0f;
        const float drive = 1.0f + std::clamp(foldBase + fCv, 0.0f, 1.5f) * 5.5f;
        const float x = carSin * drive + symm;
        const float folded = std::sin(x + 0.55f * std::sin(x * 1.5f));

        ctx.outputs[0][i] = folded * AUDIO_NOMINAL_V;
        ctx.outputs[1][i] = carSin * AUDIO_NOMINAL_V;
        ctx.outputs[2][i] = modSin * AUDIO_NOMINAL_V;
        ctx.outputs[3][i] = (carSin * modSin) * AUDIO_NOMINAL_V;
    }
}

// ============================================================================
// 25. LPG·2 — Dual Vactrol Low-Pass Gate (LP / BOTH / VCA)
// In:  0=IN1, 1=CV1, 2=IN2 (normals IN1), 3=CV2 (normals CV1)
// Out: 0=OUT1, 1=OUT2, 2=MIX
// Params: 0=OFFS1, 1=DECAY1, 2=MODE1(0=LP,1=BOTH,2=VCA), 3=OFFS2, 4=DECAY2, 5=MODE2
// ============================================================================
DualLpg::DualLpg(int32_t id)
    : Module(id, ModuleType::LPG_DUAL, /*in*/4, /*out*/3, /*params*/6) {
    setParam(0, 0.05f); // OFFS1
    setParam(1, 0.45f); // DECAY1
    setParam(2, 1.0f);  // BOTH
    setParam(3, 0.05f); // OFFS2
    setParam(4, 0.55f); // DECAY2
    setParam(5, 1.0f);  // BOTH
    reset(48000.0f);
}

void DualLpg::reset(float /*sampleRate*/) noexcept {
    for (int c = 0; c < 2; ++c) {
        ch_[c].env = 0.0f;
        ch_[c].lp1 = 0.0f;
        ch_[c].lp2 = 0.0f;
    }
}

void DualLpg::process(const ProcessContext& ctx) noexcept {
    const float offs[2] = { std::clamp(getParam(0), 0.0f, 1.0f), std::clamp(getParam(3), 0.0f, 1.0f) };
    const float dec[2]  = { std::clamp(getParam(1), 0.0f, 1.0f), std::clamp(getParam(4), 0.0f, 1.0f) };
    const int mode[2]   = {
        std::clamp(static_cast<int>(std::lround(getParam(2))), 0, 2),
        std::clamp(static_cast<int>(std::lround(getParam(5))), 0, 2)
    };

    const float atkCoeff = 1.0f - std::exp(-ctx.invSampleRate / 0.0028f); // ~2.8 ms vactrol strike
    float relBase[2];
    for (int c = 0; c < 2; ++c) {
        const float tau = 0.030f + std::pow(dec[c], 2.2f) * 1.35f;
        relBase[c] = 1.0f - std::exp(-ctx.invSampleRate / tau);
    }

    const float* inBuf[2] = {
        ctx.inputs[0],
        ctx.inputConnected[2] ? ctx.inputs[2] : ctx.inputs[0]
    };
    const bool inConn[2] = {
        ctx.inputConnected[0],
        ctx.inputConnected[2] || ctx.inputConnected[0]
    };
    const float* cvBuf[2] = {
        ctx.inputs[1],
        ctx.inputConnected[3] ? ctx.inputs[3] : ctx.inputs[1]
    };
    const bool cvConn[2] = {
        ctx.inputConnected[1],
        ctx.inputConnected[3] || ctx.inputConnected[1]
    };

    for (int i = 0; i < ctx.blockSize; ++i) {
        float out[2] = { 0.0f, 0.0f };
        for (int c = 0; c < 2; ++c) {
            const float target = std::clamp(offs[c] + (cvConn[c] ? std::max(0.0f, cvBuf[c][i] * 0.1f) : 0.0f), 0.0f, 1.0f);
            float& e = ch_[c].env;
            if (target > e) {
                e += (target - e) * atkCoeff;
            } else {
                // Organic nonlinear CdS photoresistor tail: decays slower as brightness drops!
                const float slowTail = relBase[c] * (0.28f + 0.72f * e);
                e += (target - e) * slowTail;
            }

            const float sig = inConn[c] ? inBuf[c][i] : 0.0f;
            if (mode[c] == 2) {
                // Pure VCA mode
                out[c] = sig * e;
            } else {
                // 2-pole gentle resonant vactrol low-pass (55 Hz .. 13.5 kHz)
                const float fc = 55.0f * std::pow(245.0f, e);
                const float g = std::clamp(1.0f - std::exp(-TWO_PI_F * fc * ctx.invSampleRate), 0.002f, 0.92f);
                const float fb = (ch_[c].lp1 - ch_[c].lp2) * (0.35f + 0.35f * e);
                ch_[c].lp1 += (fastTanh((sig + fb) / 8.0f) * 8.0f - ch_[c].lp1) * g;
                ch_[c].lp2 += (ch_[c].lp1 - ch_[c].lp2) * g;
                const float vca = (mode[c] == 1) ? std::sqrt(std::max(0.0f, e)) : 1.0f;
                out[c] = ch_[c].lp2 * vca;
            }
            ctx.outputs[c][i] = out[c];
        }
        ctx.outputs[2][i] = out[0] + out[1];
    }
}

void DualLpg::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = ch_[0].env;
    aux[1] = ch_[1].env;
}

// ============================================================================
// 26. QAD·4 — Quad Cascading AD Envelope Generator
// In:  0..3=TRIG1..4
// Out: 0..3=ENV1..4 (0..+10V), 4=MIX (analog OR max)
// Params: 0..7=A1,D1,A2,D2,A3,D3,A4,D4, 8=CASCADE(0/1), 9=LOOP(0/1)
// ============================================================================
QuadCascadingAd::QuadCascadingAd(int32_t id)
    : Module(id, ModuleType::QAD_ENV, /*in*/4, /*out*/5, /*params*/10) {
    setParam(0, 0.05f); setParam(1, 0.35f);
    setParam(2, 0.12f); setParam(3, 0.45f);
    setParam(4, 0.20f); setParam(5, 0.55f);
    setParam(6, 0.10f); setParam(7, 0.40f);
    setParam(8, 1.0f);  // CASCADE ON
    setParam(9, 0.0f);  // LOOP OFF
    reset(48000.0f);
}

void QuadCascadingAd::reset(float /*sampleRate*/) noexcept {
    for (int c = 0; c < 4; ++c) {
        st_[c] = Stage::IDLE;
        lvl_[c] = 0.0f;
        trig_[c].reset();
    }
}

void QuadCascadingAd::process(const ProcessContext& ctx) noexcept {
    const bool cascade = getParam(8) >= 0.5f;
    const bool loop    = getParam(9) >= 0.5f;

    float aInc[4], dDec[4];
    for (int c = 0; c < 4; ++c) {
        const float aSec = 0.0015f + std::pow(std::clamp(getParam(c * 2), 0.0f, 1.0f), 2.5f) * 2.0f;
        const float dSec = 0.0040f + std::pow(std::clamp(getParam(c * 2 + 1), 0.0f, 1.0f), 2.5f) * 2.8f;
        aInc[c] = ctx.invSampleRate / aSec;
        dDec[c] = 1.0f - std::exp(-ctx.invSampleRate / (dSec * 0.35f));
    }

    for (int i = 0; i < ctx.blockSize; ++i) {
        if (loop && st_[0] == Stage::IDLE && st_[1] == Stage::IDLE &&
            st_[2] == Stage::IDLE && st_[3] == Stage::IDLE) {
            st_[0] = Stage::ATTACK;
        }

        float mixMax = 0.0f;
        for (int c = 0; c < 4; ++c) {
            if (ctx.inputConnected[c] && trig_[c].process(ctx.inputs[c][i])) {
                st_[c] = Stage::ATTACK;
            }
            if (st_[c] == Stage::ATTACK) {
                lvl_[c] += aInc[c];
                if (lvl_[c] >= 1.0f) {
                    lvl_[c] = 1.0f;
                    st_[c] = Stage::DECAY;
                    if (cascade && c < 3) {
                        st_[c + 1] = Stage::ATTACK;
                    }
                }
            } else if (st_[c] == Stage::DECAY) {
                lvl_[c] -= lvl_[c] * dDec[c];
                if (lvl_[c] <= 0.0015f) {
                    lvl_[c] = 0.0f;
                    st_[c] = Stage::IDLE;
                    if (loop && c == 3) {
                        st_[0] = Stage::ATTACK;
                    }
                }
            }
            const float outV = lvl_[c] * GATE_HIGH_V;
            ctx.outputs[c][i] = outV;
            if (outV > mixMax) mixMax = outV;
        }
        ctx.outputs[4][i] = mixMax;
    }
}

void QuadCascadingAd::fillAuxTelemetry(float aux[4]) const noexcept {
    for (int c = 0; c < 4; ++c) aux[c] = lvl_[c];
}

// ============================================================================
// 27. SCOP·2 — Dual-Trace + XY Lissajous CRT Oscilloscope
// In:  0=CH_A, 1=CH_B
// Out: 0=THRU_A, 1=THRU_B
// Params: 0=TIME (decimation), 1=GAIN, 2=MODE (0=T-Y, 1=X-Y), 3=TRIG (0=FREE, 1=RISE)
// ============================================================================
DualCrtScope::DualCrtScope(int32_t id)
    : Module(id, ModuleType::SCOP_CRT, /*in*/2, /*out*/2, /*params*/4) {
    setParam(0, 0.35f); // TIME (4x decimation)
    setParam(1, 0.50f); // GAIN (1.0x)
    setParam(2, 0.0f);  // MODE (T-Y)
    setParam(3, 1.0f);  // TRIG (RISE)
    reset(48000.0f);
}

void DualCrtScope::reset(float /*sampleRate*/) noexcept {
    decCounter_ = 0;
    vppA_ = vppB_ = 0.0f;
    minA_ = maxA_ = minB_ = maxB_ = 0.0f;
    vppWindow_ = 0;
}

void DualCrtScope::process(const ProcessContext& ctx) noexcept {
    static constexpr int DEC_STEPS[6] = { 1, 2, 4, 8, 16, 32 };
    const int decIdx = std::clamp(static_cast<int>(std::lround(std::clamp(getParam(0), 0.0f, 1.0f) * 5.0f)), 0, 5);
    const int dec = DEC_STEPS[decIdx];
    const float gain = 0.25f + std::clamp(getParam(1), 0.0f, 1.0f) * 2.25f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float a = ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f;
        const float b = ctx.inputConnected[1] ? ctx.inputs[1][i] : 0.0f;
        ctx.outputs[0][i] = a;
        ctx.outputs[1][i] = b;

        if (vppWindow_ == 0) {
            minA_ = maxA_ = a;
            minB_ = maxB_ = b;
        } else {
            if (a < minA_) minA_ = a;
            if (a > maxA_) maxA_ = a;
            if (b < minB_) minB_ = b;
            if (b > maxB_) maxB_ = b;
        }
        if (++vppWindow_ >= 2048) {
            vppA_ = maxA_ - minA_;
            vppB_ = maxB_ - minB_;
            vppWindow_ = 0;
        }

        if (++decCounter_ >= dec) {
            decCounter_ = 0;
            if (ctx.crtA && ctx.crtB && ctx.crtWriteIdx) {
                const int idx = *ctx.crtWriteIdx;
                ctx.crtA[idx] = std::clamp((a / AUDIO_NOMINAL_V) * gain, -1.5f, 1.5f);
                ctx.crtB[idx] = std::clamp((b / AUDIO_NOMINAL_V) * gain, -1.5f, 1.5f);
                *ctx.crtWriteIdx = (idx + 1) & (SCOPE_SAMPLES - 1);
            }
        }
    }
}

void DualCrtScope::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = vppA_;
    aux[1] = vppB_;
    aux[2] = getParam(2);
    aux[3] = getParam(1);
}

// ============================================================================
// 28. COMP·1 — Window Comparator + Full/Half Rectifier
// In:  0=IN_A, 1=IN_B (dynamic threshold offset)
// Out: 0=GT (+10V), 1=LT (+10V), 2=WIN (+10V), 3=FULL (|A|), 4=HALF (max(0,A))
// Params: 0=THRESH (-5..+5V), 1=WINDOW (0.2..5V)
// ============================================================================
ComparatorRect::ComparatorRect(int32_t id)
    : Module(id, ModuleType::COMP_RECT, /*in*/2, /*out*/5, /*params*/2) {
    setParam(0, 0.50f); // THRESH 0V
    setParam(1, 0.25f); // WINDOW ~1.4V
}

void ComparatorRect::process(const ProcessContext& ctx) noexcept {
    const float thBase = (std::clamp(getParam(0), 0.0f, 1.0f) - 0.5f) * 10.0f;
    const float win = 0.2f + std::clamp(getParam(1), 0.0f, 1.0f) * 4.8f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float a = ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f;
        const float th = thBase + (ctx.inputConnected[1] ? ctx.inputs[1][i] : 0.0f);
        const bool gt = (a > th);
        const bool inWin = (std::fabs(a - th) <= win);

        ctx.outputs[0][i] = gt ? GATE_HIGH_V : 0.0f;
        ctx.outputs[1][i] = gt ? 0.0f : GATE_HIGH_V;
        ctx.outputs[2][i] = inWin ? GATE_HIGH_V : 0.0f;
        ctx.outputs[3][i] = std::fabs(a);
        ctx.outputs[4][i] = (a > 0.0f) ? a : 0.0f;
        lastGt_ = gt;
        lastWin_ = inWin;
    }
}

void ComparatorRect::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = lastGt_ ? 1.0f : 0.0f;
    aux[1] = lastWin_ ? 1.0f : 0.0f;
}

// ============================================================================
// 29. POL·2 — Dual Bipolar Scaler / Polarizer + Sum/Diff
// In:  0=IN_A, 1=CV_A, 2=IN_B, 3=CV_B
// Out: 0=OUT_A, 1=OUT_B, 2=SUM, 3=DIFF
// Params: 0=GAIN_A (-2..+2), 1=OFFS_A (-5..+5V), 2=GAIN_B (-2..+2), 3=OFFS_B (-5..+5V)
// ============================================================================
DualPolarizer::DualPolarizer(int32_t id)
    : Module(id, ModuleType::POL_SCALE, /*in*/4, /*out*/4, /*params*/4) {
    setParam(0, 0.75f); // GAIN_A (+1.0x)
    setParam(1, 0.50f); // OFFS_A (0V)
    setParam(2, 0.25f); // GAIN_B (-1.0x)
    setParam(3, 0.50f); // OFFS_B (0V)
}

void DualPolarizer::process(const ProcessContext& ctx) noexcept {
    const float gA0 = (std::clamp(getParam(0), 0.0f, 1.0f) - 0.5f) * 4.0f;
    const float oA  = (std::clamp(getParam(1), 0.0f, 1.0f) - 0.5f) * 10.0f;
    const float gB0 = (std::clamp(getParam(2), 0.0f, 1.0f) - 0.5f) * 4.0f;
    const float oB  = (std::clamp(getParam(3), 0.0f, 1.0f) - 0.5f) * 10.0f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float gA = std::clamp(gA0 + (ctx.inputConnected[1] ? ctx.inputs[1][i] * 0.2f : 0.0f), -2.5f, 2.5f);
        const float gB = std::clamp(gB0 + (ctx.inputConnected[3] ? ctx.inputs[3][i] * 0.2f : 0.0f), -2.5f, 2.5f);
        const float outA = (ctx.inputConnected[0] ? ctx.inputs[0][i] * gA : 0.0f) + oA;
        const float outB = (ctx.inputConnected[2] ? ctx.inputs[2][i] * gB : 0.0f) + oB;
        ctx.outputs[0][i] = outA;
        ctx.outputs[1][i] = outB;
        ctx.outputs[2][i] = outA + outB;
        ctx.outputs[3][i] = outA - outB;
        lastA_ = outA;
        lastB_ = outB;
    }
}

void DualPolarizer::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = lastA_;
    aux[1] = lastB_;
}

// ============================================================================
// 30. MIC·1 — Mic / Ext Input + Envelope Follower + Gate Extractor
// In:  0=EXT_IN (optional override; otherwise reads live AAudio mic)
// Out: 0=AUDIO (±5V), 1=ENV (0..+10V), 2=GATE (+10V)
// Params: 0=GAIN, 1=ATTACK, 2=RELEASE, 3=THRESH, 4=LIVE (0=MUTE, 1=LIVE)
// ============================================================================
MicEnvFollower::MicEnvFollower(int32_t id)
    : Module(id, ModuleType::MIC_ENV, /*in*/1, /*out*/3, /*params*/5) {
    setParam(0, 0.45f); // GAIN
    setParam(1, 0.15f); // ATTACK
    setParam(2, 0.35f); // RELEASE
    setParam(3, 0.25f); // THRESH
    setParam(4, 0.0f);  // MUTE by default (safe against speaker feedback!)
    reset(48000.0f);
}

void MicEnvFollower::reset(float /*sampleRate*/) noexcept {
    env_ = 0.0f;
    gate_ = false;
}

void MicEnvFollower::process(const ProcessContext& ctx) noexcept {
    const float gain = 0.5f + std::pow(std::clamp(getParam(0), 0.0f, 1.0f), 2.0f) * 15.5f;
    const float aSec = 0.001f + std::pow(std::clamp(getParam(1), 0.0f, 1.0f), 2.0f) * 0.12f;
    const float rSec = 0.015f + std::pow(std::clamp(getParam(2), 0.0f, 1.0f), 2.2f) * 0.80f;
    const float threshV = 0.4f + std::clamp(getParam(3), 0.0f, 1.0f) * 7.6f;
    const bool live = getParam(4) >= 0.5f;

    const float cA = 1.0f - std::exp(-ctx.invSampleRate / aSec);
    const float cR = 1.0f - std::exp(-ctx.invSampleRate / rSec);

    for (int i = 0; i < ctx.blockSize; ++i) {
        float raw = 0.0f;
        if (ctx.inputConnected[0]) {
            raw = ctx.inputs[0][i];
        } else if (live && ctx.micBlock != nullptr) {
            raw = ctx.micBlock[i] * AUDIO_NOMINAL_V;
        }
        const float audio = fastTanh((raw * gain) / 7.5f) * 7.5f;
        const float rect = std::min(std::fabs(audio) * 2.0f, GATE_HIGH_V);
        env_ += (rect - env_) * ((rect > env_) ? cA : cR);

        if (!gate_ && env_ >= threshV) gate_ = true;
        else if (gate_ && env_ <= threshV * 0.72f) gate_ = false;

        ctx.outputs[0][i] = audio;
        ctx.outputs[1][i] = env_;
        ctx.outputs[2][i] = gate_ ? GATE_HIGH_V : 0.0f;
    }
}

void MicEnvFollower::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = env_;
    aux[1] = gate_ ? 1.0f : 0.0f;
    aux[2] = getParam(4);
}

} // namespace patchcart
