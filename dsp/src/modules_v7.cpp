#include "patchcart/modules.hpp"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace patchcart {

namespace {

inline uint32_t nextU32(uint32_t& s) noexcept {
    s = s * 1664525u + 1013904223u;
    return s;
}

inline float rand01(uint32_t& s) noexcept {
    return static_cast<float>((nextU32(s) >> 8) & 0xFFFFFFu) * (1.0f / 16777216.0f);
}

inline float randBip(uint32_t& s) noexcept {
    return rand01(s) * 2.0f - 1.0f;
}

inline float readInterpMask(const std::vector<float>& buf, int mask, float pos) noexcept {
    const int i0 = static_cast<int>(std::floor(pos)) & mask;
    const int i1 = (i0 + 1) & mask;
    const float frac = pos - std::floor(pos);
    return buf[i0] + frac * (buf[i1] - buf[i0]);
}

inline float readInterpMod(const std::vector<float>& buf, int len, float pos) noexcept {
    float p = std::fmod(pos, static_cast<float>(len));
    if (p < 0.0f) p += static_cast<float>(len);
    const int i0 = static_cast<int>(p);
    const int i1 = (i0 + 1 >= len) ? 0 : (i0 + 1);
    const float frac = p - static_cast<float>(i0);
    return buf[i0] + frac * (buf[i1] - buf[i0]);
}

} // namespace

// ============================================================================
// 76. SH·2 — Dedicated Dual Sample & Hold / Track & Hold
// ============================================================================
CvSh2::CvSh2(int32_t id)
    : Module(id, ModuleType::CV_SH2, /*in*/4, /*out*/2, /*params*/4) {
    setParam(0, 0.0f); // SLEW A
    setParam(1, 0.0f); // MODE A (0=S&H, 1=T&H)
    setParam(2, 0.0f); // SLEW B
    setParam(3, 1.0f); // MODE B (0=S&H, 1=T&H)
    reset(48000.0f);
}

void CvSh2::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    trig_[0].reset(); trig_[1].reset();
    held_[0] = held_[1] = 0.0f;
    out_[0] = out_[1] = 0.0f;
    flash_[0] = flash_[1] = 0.0f;
}

void CvSh2::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float slewP[2] = { std::clamp(getParam(0), 0.0f, 1.0f), std::clamp(getParam(2), 0.0f, 1.0f) };
    const bool thMode[2] = { getParam(1) >= 0.5f, getParam(3) >= 0.5f };
    float coeff[2];
    for (int ch = 0; ch < 2; ++ch) {
        coeff[ch] = (slewP[ch] < 0.01f) ? 1.0f : (1.0f - std::exp(-1.0f / ((0.001f + slewP[ch] * slewP[ch] * 0.25f) * sr)));
    }
    const float flashDecay = std::exp(-1.0f / (0.06f * sr));

    for (int s = 0; s < n; ++s) {
        for (int ch = 0; ch < 2; ++ch) {
            const int inIdx = ch * 2;
            const int trgIdx = ch * 2 + 1;
            const float sig = ctx.inputConnected[inIdx] ? ctx.inputs[inIdx][s] : (randBip(rng_) * 5.0f);
            const float clkV = ctx.inputConnected[trgIdx] ? ctx.inputs[trgIdx][s] : 0.0f;
            if (thMode[ch]) {
                // Track & Hold: follows input while gate > 2V, freezes when gate falls low!
                if (clkV >= GATE_RISE_V) {
                    held_[ch] = sig;
                    flash_[ch] = 1.0f;
                }
            } else {
                // Sample & Hold: latches input on rising edge of trigger!
                if (trig_[ch].process(clkV)) {
                    held_[ch] = sig;
                    flash_[ch] = 1.0f;
                }
            }
            out_[ch] += coeff[ch] * (held_[ch] - out_[ch]);
            flash_[ch] *= flashDecay;
            if (ctx.outputs[ch]) ctx.outputs[ch][s] = sanitizeVolt(out_[ch]);
        }
    }
}

// ============================================================================
// 77. FDIV·2 — Dual VC Frequency Divider & Undertone Generator
// ============================================================================
OscFdiv2::OscFdiv2(int32_t id)
    : Module(id, ModuleType::OSC_FDIV2, /*in*/4, /*out*/4, /*params*/6) {
    setParam(0, 0.12f); // DIV A (/2)
    setParam(1, 0.20f); // DIV B (/3..4)
    setParam(2, 0.70f); // MIX A
    setParam(3, 0.65f); // MIX B
    setParam(4, 0.45f); // DRY/SUB balance
    setParam(5, 0.0f);  // MODE (0=AUDIO ±5V, 1=CLK 0..10V, 2=UNDERTONE SAW)
    reset(48000.0f);
}

void OscFdiv2::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    prevHigh_[0] = prevHigh_[1] = false;
    count_[0] = count_[1] = 0;
    flip_[0] = flip_[1] = false;
    sawPhase_[0] = sawPhase_[1] = 0.0f;
    sampsSinceEdge_[0] = sampsSinceEdge_[1] = 0;
    estPeriod_[0] = estPeriod_[1] = 200.0f;
}

void OscFdiv2::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float divBase[2] = { std::clamp(getParam(0), 0.0f, 1.0f), std::clamp(getParam(1), 0.0f, 1.0f) };
    const float mixA = std::clamp(getParam(2), 0.0f, 1.0f);
    const float mixB = std::clamp(getParam(3), 0.0f, 1.0f);
    const float dryLvl = std::clamp(getParam(4), 0.0f, 1.0f);
    const int mode = std::clamp(static_cast<int>(std::lround(getParam(5))), 0, 2);

    for (int s = 0; s < n; ++s) {
        const float inA = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float inB = ctx.inputConnected[2] ? ctx.inputs[2][s] : inA; // B normals to A!
        const float inSig[2] = { inA, inB };
        const float divCv[2] = {
            ctx.inputConnected[1] ? ctx.inputs[1][s] * 0.12f : 0.0f,
            ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.12f : 0.0f,
        };

        float chOut[2]{};
        for (int ch = 0; ch < 2; ++ch) {
            const int d = 1 + std::clamp(static_cast<int>(std::lround((divBase[ch] + divCv[ch]) * 15.0f)), 0, 15);
            effDiv_[ch] = d;
            sampsSinceEdge_[ch]++;
            const bool high = prevHigh_[ch] ? (inSig[ch] > -0.15f) : (inSig[ch] > 0.15f);
            const bool rising = high && !prevHigh_[ch];
            prevHigh_[ch] = high;

            if (rising) {
                if (sampsSinceEdge_[ch] > 2 && sampsSinceEdge_[ch] < 48000) {
                    estPeriod_[ch] = 0.8f * estPeriod_[ch] + 0.2f * static_cast<float>(sampsSinceEdge_[ch]);
                }
                sampsSinceEdge_[ch] = 0;
                count_[ch]++;
                if (count_[ch] >= d) {
                    count_[ch] = 0;
                    flip_[ch] = !flip_[ch];
                    sawPhase_[ch] = 0.0f;
                }
            }

            if (mode == 1) {
                // Clock/Gate divider output (0..+10V)
                chOut[ch] = (count_[ch] < std::max(1, d / 2)) ? GATE_HIGH_V : 0.0f;
            } else if (mode == 2) {
                // Undertone Sawtooth subharmonic!
                const float dt = 1.0f / std::max(4.0f, estPeriod_[ch] * static_cast<float>(d));
                sawPhase_[ch] += dt;
                if (sawPhase_[ch] >= 1.0f) sawPhase_[ch] -= std::floor(sawPhase_[ch]);
                chOut[ch] = (2.0f * sawPhase_[ch] - 1.0f) * AUDIO_NOMINAL_V;
            } else {
                // Classic audio-rate ±5V sub-octave square divider
                chOut[ch] = flip_[ch] ? AUDIO_NOMINAL_V : -AUDIO_NOMINAL_V;
            }
        }

        const float xorOut = (flip_[0] != flip_[1]) ? AUDIO_NOMINAL_V : -AUDIO_NOMINAL_V;
        const float sum = std::tanh((inA * dryLvl + chOut[0] * mixA + chOut[1] * mixB) * 0.14f) * AUDIO_NOMINAL_V;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(chOut[0]);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(chOut[1]);
        if (ctx.outputs[2]) ctx.outputs[2][s] = sanitizeVolt(sum);
        if (ctx.outputs[3]) ctx.outputs[3][s] = sanitizeVolt(xorOut);
    }
}

// ============================================================================
// 78. ALU·8 — Patchable Analog & 8-Bit Computer / Rungler ALU
// ============================================================================
CvAlu8::CvAlu8(int32_t id)
    : Module(id, ModuleType::CV_ALU8, /*in*/4, /*out*/5, /*params*/5) {
    setParam(0, 0.0f); // OP (0=RUNGLER, 1=XOR, 2=AND, 3=ADD, 4=DIFF, 5=BIT-SHFT)
    setParam(1, 0.85f);// BITS (2..8)
    setParam(2, 0.50f);// THRESH (-5V..+5V)
    setParam(3, 0.25f);// PROB / CHAOS
    setParam(4, 0.05f);// GLIDE
    reset(48000.0f);
}

void CvAlu8::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    clkTrig_.reset(); rstTrig_.reset();
    reg_ = 0x5Au;
    dacTarget_ = dacSlew_ = aluOut_ = 0.0f;
    carryCnt_ = 0;
}

void CvAlu8::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const int op = std::clamp(static_cast<int>(std::lround(getParam(0))), 0, 5);
    const int bits = 2 + std::clamp(static_cast<int>(std::lround(getParam(1) * 6.0f)), 0, 6);
    const uint32_t bitMask = (1u << bits) - 1u;
    const float thresh = (std::clamp(getParam(2), 0.0f, 1.0f) - 0.5f) * 10.0f;
    const float chaos = std::clamp(getParam(3), 0.0f, 1.0f);
    const float glide = std::clamp(getParam(4), 0.0f, 1.0f);
    const float slew = (glide < 0.01f) ? 1.0f : (1.0f - std::exp(-1.0f / ((0.001f + glide * glide * 0.14f) * sr)));
    const int pulseSamps = std::max(1, static_cast<int>(0.008f * sr));

    for (int s = 0; s < n; ++s) {
        const float inA = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float inB = ctx.inputConnected[1] ? ctx.inputs[1][s] : 0.0f;
        if (ctx.inputConnected[3] && rstTrig_.process(ctx.inputs[3][s])) {
            reg_ = 0x5Au;
        }
        const uint32_t qA = static_cast<uint32_t>(std::clamp(std::lround((inA * 0.1f + 0.5f) * static_cast<float>(bitMask)), 0L, static_cast<long>(bitMask)));
        const uint32_t qB = static_cast<uint32_t>(std::clamp(std::lround((inB * 0.1f + 0.5f) * static_cast<float>(bitMask)), 0L, static_cast<long>(bitMask)));

        const bool clocked = ctx.inputConnected[2] && clkTrig_.process(ctx.inputs[2][s]);
        if (clocked) {
            uint32_t res = reg_;
            bool carry = false;
            if (op == 0) {
                // Classic Benjolin / Rungler chaotic shift register!
                const uint32_t dataBit = (inA > thresh) ? 1u : 0u;
                const uint32_t fbBit = ((reg_ >> (bits - 1)) ^ dataBit) & 1u;
                const uint32_t flip = (rand01(rng_) < chaos * 0.35f) ? 1u : 0u;
                res = ((static_cast<uint32_t>(reg_) << 1) | (fbBit ^ flip)) & bitMask;
                carry = ((reg_ >> (bits - 1)) & 1u) != 0u;
            } else if (op == 1) {
                res = (qA ^ qB) & bitMask;
                carry = (res == 0u);
            } else if (op == 2) {
                res = (qA & qB) & bitMask;
                carry = (res > (bitMask >> 1));
            } else if (op == 3) {
                const uint32_t sum = qA + qB + (reg_ & 1u);
                carry = sum > bitMask;
                res = sum & bitMask;
            } else if (op == 4) {
                carry = qA < qB;
                res = (qA - qB) & bitMask;
            } else {
                // Bit-shift rotate with B-injected carry!
                const uint32_t inBit = (inB > thresh) ? 1u : ((reg_ >> (bits - 1)) & 1u);
                carry = ((reg_ >> (bits - 1)) & 1u) != 0u;
                res = ((static_cast<uint32_t>(reg_) << 1) | inBit) & bitMask;
            }
            reg_ = static_cast<uint8_t>(res & 0xFFu);
            dacTarget_ = (static_cast<float>(res) / std::max(1.0f, static_cast<float>(bitMask)) * 2.0f - 1.0f) * AUDIO_NOMINAL_V;
            if (carry) carryCnt_ = pulseSamps;
        }

        // Continuous or clocked analog/digital ALU result
        if (op == 3) aluOut_ = std::clamp(inA + inB, -10.0f, 10.0f);
        else if (op == 4) aluOut_ = std::clamp(inA - inB, -10.0f, 10.0f);
        else aluOut_ = dacSlew_;

        dacSlew_ += slew * (dacTarget_ - dacSlew_);
        const float cmpGate = (inA > (ctx.inputConnected[1] ? inB : thresh)) ? GATE_HIGH_V : 0.0f;
        const float msbGate = ((reg_ & (1u << (bits - 1))) != 0u) ? GATE_HIGH_V : 0.0f;
        const float cryTrig = (carryCnt_ > 0) ? (--carryCnt_, GATE_HIGH_V) : 0.0f;

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(dacSlew_);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(aluOut_);
        if (ctx.outputs[2]) ctx.outputs[2][s] = cmpGate;
        if (ctx.outputs[3]) ctx.outputs[3][s] = msbGate;
        if (ctx.outputs[4]) ctx.outputs[4][s] = cryTrig;
    }
}

// ============================================================================
// 79. RAIN·8 — 8-Tap Rhythmic Pitch & Comb Stereo Delay
// ============================================================================
FxRain8::FxRain8(int32_t id)
    : Module(id, ModuleType::FX_RAIN8, /*in*/5, /*out*/2, /*params*/8),
      bufL_(BUF_LEN, 0.0f), bufR_(BUF_LEN, 0.0f) {
    setParam(0, 0.42f); // TIME
    setParam(1, 0.48f); // FDBK
    setParam(2, 0.50f); // PITCH (-12..+12 st; 0.50 = 0 st!)
    setParam(3, 0.50f); // TILT / FILTER
    setParam(4, 0.45f); // MIX
    setParam(5, 1.0f);  // PATTERN (0=EVEN, 1=EUCLID, 2=BOUNCE, 3=ACCEL, 4=DECEL, 5=PING-PONG)
    setParam(6, 4.0f);  // TAPS (0..6 -> 2..8 taps, default 6)
    setParam(7, 0.0f);  // MODE (0=ECHO, 1=COMB, 2=FREEZE)
    reset(48000.0f);
}

void FxRain8::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    std::fill(bufL_.begin(), bufL_.end(), 0.0f);
    std::fill(bufR_.begin(), bufR_.end(), 0.0f);
    writeIdx_ = 0;
    pitchPh_ = 0.0f;
    lpL_ = lpR_ = hpL_ = hpR_ = combL_ = combR_ = env_ = 0.0f;
    clkTrig_.reset();
    sampsSinceClk_ = 0;
    clkPeriod_ = sampleRate * 0.5f;
    clkLocked_ = false;
    timeSm_.coeff = 1.0f - std::exp(-1.0f / (0.03f * sampleRate)); timeSm_.reset(getParam(0));
    fdbkSm_.coeff = 1.0f - std::exp(-1.0f / (0.02f * sampleRate)); fdbkSm_.reset(getParam(1));
    mixSm_.coeff  = 1.0f - std::exp(-1.0f / (0.02f * sampleRate)); mixSm_.reset(getParam(4));
}

void FxRain8::process(const ProcessContext& ctx) noexcept {
    // 6 distinct rhythmic tap-spacing grids (normalized 0..1 across total delay span)
    static constexpr float PATS[6][8] = {
        { 0.125f, 0.250f, 0.375f, 0.500f, 0.625f, 0.750f, 0.875f, 1.000f }, // EVEN
        { 0.125f, 0.312f, 0.500f, 0.625f, 0.812f, 0.937f, 0.968f, 1.000f }, // EUCLID
        { 0.060f, 0.140f, 0.250f, 0.390f, 0.550f, 0.720f, 0.880f, 1.000f }, // BOUNCE
        { 0.260f, 0.480f, 0.660f, 0.800f, 0.900f, 0.955f, 0.985f, 1.000f }, // ACCEL
        { 0.040f, 0.095f, 0.175f, 0.285f, 0.425f, 0.595f, 0.790f, 1.000f }, // DECEL
        { 0.125f, 0.250f, 0.375f, 0.500f, 0.625f, 0.750f, 0.875f, 1.000f }, // PING-PONG
    };
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float timeP = std::clamp(getParam(0), 0.0f, 1.0f);
    const float fdbkP = std::clamp(getParam(1), 0.0f, 1.0f);
    const float pitchP = std::clamp(getParam(2), 0.0f, 1.0f);
    const float tiltP = std::clamp(getParam(3), 0.0f, 1.0f);
    const float mixP = std::clamp(getParam(4), 0.0f, 1.0f);
    const int patIdx = std::clamp(static_cast<int>(std::lround(getParam(5))), 0, 5);
    const int taps = 2 + std::clamp(static_cast<int>(std::lround(getParam(6))), 0, 6);
    const int mode = std::clamp(static_cast<int>(std::lround(getParam(7))), 0, 2);
    activeTaps_ = taps;
    const bool freeze = (mode == 2);
    const bool combMode = (mode == 1);

    // Dual-window granular pitch shift ratio (-12..+12 st)
    const float lpAlpha = (tiltP < 0.5f) ? (0.04f + tiltP * 1.6f) : 0.92f;
    const float hpAlpha = (tiltP > 0.5f) ? ((tiltP - 0.5f) * 0.22f) : 0.002f;

    for (int s = 0; s < n; ++s) {
        if (ctx.inputConnected[2]) {
            sampsSinceClk_++;
            if (clkTrig_.process(ctx.inputs[2][s])) {
                if (sampsSinceClk_ > 240 && sampsSinceClk_ < static_cast<int>(sr * 2.5f)) {
                    clkPeriod_ = 0.75f * clkPeriod_ + 0.25f * static_cast<float>(sampsSinceClk_);
                    clkLocked_ = true;
                }
                sampsSinceClk_ = 0;
            }
        } else {
            clkLocked_ = false;
        }

        const float inL = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float inR = ctx.inputConnected[1] ? ctx.inputs[1][s] : inL;
        const float tCv = ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.08f : 0.0f;
        const float fCv = ctx.inputConnected[4] ? ctx.inputs[4][s] * 0.08f : 0.0f;

        const float tSm = timeSm_.step(std::clamp(timeP + tCv, 0.0f, 1.0f));
        const float fb = std::clamp(fdbkSm_.step(fdbkP + fCv), 0.0f, 0.94f);
        const float mix = mixSm_.step(mixP);

        float spanSamps = combMode
            ? (sr * (0.004f + tSm * tSm * 0.045f)) // Tuned comb-resonator range (4..49 ms!)
            : (clkLocked_ ? std::clamp(clkPeriod_ * (0.5f + tSm * 3.5f), sr * 0.04f, sr * 2.2f)
                          : (sr * (0.035f + tSm * tSm * 1.45f)));
        spanSamps = std::clamp(spanSamps, 32.0f, static_cast<float>(BUF_LEN - 4096));

        float tapL = 0.0f, tapR = 0.0f;
        const float tapScale = 1.0f / std::sqrt(static_cast<float>(taps));
        for (int t = 0; t < taps; ++t) {
            const float dSamps = std::max(8.0f, PATS[patIdx][t] * spanSamps);
            const float rPos = static_cast<float>(writeIdx_) - dSamps;
            const float sL = readInterpMask(bufL_, BUF_MASK, rPos);
            const float sR = readInterpMask(bufR_, BUF_MASK, rPos);
            const float gain = (1.0f - 0.06f * static_cast<float>(t)) * tapScale;
            if (patIdx == 5) {
                // Hard alternating ping-pong stereo spread
                if ((t & 1) == 0) tapL += (sL + sR) * 0.55f * gain;
                else              tapR += (sL + sR) * 0.55f * gain;
            } else {
                const float pan = ((t & 1) == 0) ? 0.72f : 0.28f;
                tapL += (sL * pan + sR * (1.0f - pan)) * gain;
                tapR += (sR * pan + sL * (1.0f - pan)) * gain;
            }
        }

        // Smooth dual-head pitch shifter in feedback loop when PITCH != center!
        const float semi = (pitchP - 0.5f) * 24.0f;
        float fbL = tapL, fbR = tapR;
        if (std::fabs(semi) > 0.25f) {
            const float ratio = std::pow(2.0f, semi / 12.0f);
            const float winSamps = 1536.0f;
            pitchPh_ += (1.0f - ratio) / winSamps;
            pitchPh_ -= std::floor(pitchPh_);
            const float ph2 = pitchPh_ + 0.5f - std::floor(pitchPh_ + 0.5f);
            const float w1 = 0.5f - 0.5f * std::cos(TWO_PI_F * pitchPh_);
            const float w2 = 0.5f - 0.5f * std::cos(TWO_PI_F * ph2);
            const float d1 = 32.0f + pitchPh_ * winSamps;
            const float d2 = 32.0f + ph2 * winSamps;
            fbL = readInterpMask(bufL_, BUF_MASK, static_cast<float>(writeIdx_) - d1) * w1
                + readInterpMask(bufL_, BUF_MASK, static_cast<float>(writeIdx_) - d2) * w2;
            fbR = readInterpMask(bufR_, BUF_MASK, static_cast<float>(writeIdx_) - d1) * w1
                + readInterpMask(bufR_, BUF_MASK, static_cast<float>(writeIdx_) - d2) * w2;
        }

        // Tilt tone filter in feedback path
        lpL_ += lpAlpha * (fbL - lpL_);
        lpR_ += lpAlpha * (fbR - lpR_);
        hpL_ += hpAlpha * (lpL_ - hpL_);
        hpR_ += hpAlpha * (lpR_ - hpR_);
        const float filtL = (tiltP > 0.5f) ? (lpL_ - hpL_) : lpL_;
        const float filtR = (tiltP > 0.5f) ? (lpR_ - hpR_) : lpR_;

        if (!freeze) {
            bufL_[writeIdx_] = std::tanh((inL + filtL * fb) * 0.16f) * 6.25f;
            bufR_[writeIdx_] = std::tanh((inR + filtR * fb) * 0.16f) * 6.25f;
        } else {
            // Lossless frozen rhythmic cloud loop!
            bufL_[writeIdx_] = std::tanh(readInterpMask(bufL_, BUF_MASK, static_cast<float>(writeIdx_) - spanSamps) * 0.16f) * 6.25f;
            bufR_[writeIdx_] = std::tanh(readInterpMask(bufR_, BUF_MASK, static_cast<float>(writeIdx_) - spanSamps) * 0.16f) * 6.25f;
        }
        writeIdx_ = (writeIdx_ + 1) & BUF_MASK;

        const float outL = inL * (1.0f - mix) + tapL * mix;
        const float outR = inR * (1.0f - mix) + tapR * mix;
        env_ = env_ * 0.999f + (std::fabs(tapL) + std::fabs(tapR)) * 0.0005f;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(outL);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(outR);
    }
}

// ============================================================================
// 80. CLUD·1 — Fully VC-able Shimmer & Freeze Cloud Reverb
// ============================================================================
FxCloud1::FxCloud1(int32_t id)
    : Module(id, ModuleType::FX_CLUD1, /*in*/6, /*out*/2, /*params*/6),
      shimBuf_(4096, 0.0f) {
    for (int i = 0; i < 4; ++i) lines_[i].assign(LINE_LEN, 0.0f);
    setParam(0, 0.58f); // SIZE
    setParam(1, 0.68f); // DECAY
    setParam(2, 0.35f); // SHIMMER (+1 oct)
    setParam(3, 0.40f); // DAMP
    setParam(4, 0.48f); // MIX
    setParam(5, 0.0f);  // FREEZE
    reset(48000.0f);
}

void FxCloud1::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    for (int i = 0; i < 4; ++i) {
        std::fill(lines_[i].begin(), lines_[i].end(), 0.0f);
        wIdx_[i] = 0; lp_[i] = 0.0f;
    }
    std::fill(shimBuf_.begin(), shimBuf_.end(), 0.0f);
    shimW_ = 0; shimPh_ = 0.0f; modPh_ = 0.0f;
    sizeSm_.coeff = 1.0f - std::exp(-1.0f / (0.03f * sampleRate)); sizeSm_.reset(getParam(0));
    decSm_.coeff  = 1.0f - std::exp(-1.0f / (0.02f * sampleRate)); decSm_.reset(getParam(1));
    mixSm_.coeff  = 1.0f - std::exp(-1.0f / (0.02f * sampleRate)); mixSm_.reset(getParam(4));
}

void FxCloud1::process(const ProcessContext& ctx) noexcept {
    static constexpr float BASE_TAPS[4] = { 1487.0f, 1933.0f, 2503.0f, 3251.0f };
    const int n = ctx.blockSize;
    const float invSr = ctx.invSampleRate;
    const float sizeBase = std::clamp(getParam(0), 0.0f, 1.0f);
    const float decBase = std::clamp(getParam(1), 0.0f, 1.0f);
    const float shimBase = std::clamp(getParam(2), 0.0f, 1.0f);
    const float damp = std::clamp(getParam(3), 0.0f, 1.0f);
    const float mixP = std::clamp(getParam(4), 0.0f, 1.0f);
    const bool manFrz = getParam(5) >= 0.5f;
    const float lpAlpha = 0.08f + (1.0f - damp) * 0.75f;

    for (int s = 0; s < n; ++s) {
        const float inL = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float inR = ctx.inputConnected[1] ? ctx.inputs[1][s] : inL;
        const float sz = sizeSm_.step(std::clamp(sizeBase + (ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.1f : 0.0f), 0.05f, 1.0f));
        const float dc = decSm_.step(std::clamp(decBase + (ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.1f : 0.0f), 0.0f, 0.99f));
        const float sh = std::clamp(shimBase + (ctx.inputConnected[4] ? ctx.inputs[4][s] * 0.1f : 0.0f), 0.0f, 0.85f);
        const bool frz = manFrz || (ctx.inputConnected[5] && ctx.inputs[5][s] >= GATE_RISE_V);
        const float mix = mixSm_.step(mixP);

        modPh_ += 0.37f * invSr;
        if (modPh_ >= 1.0f) modPh_ -= 1.0f;
        const float lfo = std::sin(TWO_PI_F * modPh_) * 14.0f;

        float r[4];
        for (int i = 0; i < 4; ++i) {
            const float d = std::clamp(BASE_TAPS[i] * (0.35f + sz * 1.45f) + ((i & 1) ? lfo : -lfo), 64.0f, static_cast<float>(LINE_LEN - 64));
            r[i] = readInterpMask(lines_[i], LINE_MASK, static_cast<float>(wIdx_[i]) - d);
            lp_[i] += lpAlpha * (r[i] - lp_[i]);
        }

        // +1 octave dual-window shimmer pitch shifter on mono tank sum
        const float tankMono = (lp_[0] + lp_[1] + lp_[2] + lp_[3]) * 0.25f;
        shimBuf_[shimW_] = tankMono;
        shimW_ = (shimW_ + 1) & 4095;
        shimPh_ += 1.0f / 1024.0f; // ratio 2.0 -> phase speed (ratio-1)/win
        if (shimPh_ >= 1.0f) shimPh_ -= 1.0f;
        const float ph2 = shimPh_ + 0.5f - std::floor(shimPh_ + 0.5f);
        const float w1 = 0.5f - 0.5f * std::cos(TWO_PI_F * shimPh_);
        const float w2 = 0.5f - 0.5f * std::cos(TWO_PI_F * ph2);
        const float shimSig = readInterpMask(shimBuf_, 4095, static_cast<float>(shimW_) - 32.0f - (1.0f - shimPh_) * 1024.0f) * w1
                            + readInterpMask(shimBuf_, 4095, static_cast<float>(shimW_) - 32.0f - (1.0f - ph2) * 1024.0f) * w2;

        // 4x4 Householder orthogonal feedback matrix
        const float sum = (lp_[0] + lp_[1] + lp_[2] + lp_[3]) * 0.5f;
        const float g = frz ? 0.998f : (0.28f + dc * 0.68f);
        const float inGain = frz ? 0.0f : 0.45f;
        const float inject[4] = {
            inL * inGain + shimSig * sh * 0.45f,
            inR * inGain + shimSig * sh * 0.45f,
            inL * inGain * 0.7f,
            inR * inGain * 0.7f,
        };
        for (int i = 0; i < 4; ++i) {
            const float fb = (sum - lp_[i]) * g + inject[i];
            lines_[i][wIdx_[i]] = std::tanh(fb * 0.16f) * 6.25f;
            wIdx_[i] = (wIdx_[i] + 1) & LINE_MASK;
        }

        const float wetL = (r[0] + r[2] - r[1] * 0.3f) * 0.72f;
        const float wetR = (r[1] + r[3] - r[0] * 0.3f) * 0.72f;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(inL * (1.0f - mix) + wetL * mix);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(inR * (1.0f - mix) + wetR * mix);
    }
}

// ============================================================================
// 81. GRAN·1 — Live Granular Micro-Looper & Texture Cloud
// ============================================================================
FxGran1::FxGran1(int32_t id)
    : Module(id, ModuleType::FX_GRAN1, /*in*/5, /*out*/2, /*params*/6),
      capL_(CAP_LEN, 0.0f), capR_(CAP_LEN, 0.0f) {
    setParam(0, 0.25f); // POS (lookback position)
    setParam(1, 0.45f); // SIZE (grain length)
    setParam(2, 0.58f); // DENS (grain rate)
    setParam(3, 0.50f); // PITCH (-12..+12 st)
    setParam(4, 0.55f); // MIX
    setParam(5, 0.0f);  // FREEZE
    reset(48000.0f);
}

void FxGran1::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    std::fill(capL_.begin(), capL_.end(), 0.0f);
    std::fill(capR_.begin(), capR_.end(), 0.0f);
    writeIdx_ = 0;
    for (auto& g : grains_) g.active = false;
    spawnAcc_ = 0.0f;
    activeGrains_ = 0;
    mixSm_.coeff = 1.0f - std::exp(-1.0f / (0.02f * sampleRate)); mixSm_.reset(getParam(4));
}

void FxGran1::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float posBase = std::clamp(getParam(0), 0.0f, 1.0f);
    const float sizeP = std::clamp(getParam(1), 0.0f, 1.0f);
    const float densP = std::clamp(getParam(2), 0.0f, 1.0f);
    const float pitchBase = std::clamp(getParam(3), 0.0f, 1.0f);
    const float mixP = std::clamp(getParam(4), 0.0f, 1.0f);
    const bool manFrz = getParam(5) >= 0.5f;

    const float grainSamps = (0.018f + sizeP * sizeP * 0.30f) * sr;
    const float spawnHz = 2.0f + densP * 26.0f;

    for (int s = 0; s < n; ++s) {
        const float inL = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float inR = ctx.inputConnected[1] ? ctx.inputs[1][s] : inL;
        const bool frz = manFrz || (ctx.inputConnected[4] && ctx.inputs[4][s] >= GATE_RISE_V);
        const float mix = mixSm_.step(mixP);

        if (!frz) {
            capL_[writeIdx_] = inL;
            capR_[writeIdx_] = inR;
            writeIdx_++;
            if (writeIdx_ >= CAP_LEN) writeIdx_ = 0;
        }

        spawnAcc_ += spawnHz * ctx.invSampleRate;
        if (spawnAcc_ >= 1.0f) {
            spawnAcc_ -= 1.0f;
            for (auto& g : grains_) {
                if (!g.active) {
                    const float posN = std::clamp(posBase + (ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.1f : 0.0f), 0.0f, 1.0f);
                    const float semi = ((pitchBase - 0.5f) * 24.0f) + (ctx.inputConnected[3] ? ctx.inputs[3][s] * 12.0f : 0.0f);
                    g.active = true;
                    g.speed = std::clamp(std::pow(2.0f, semi / 12.0f), 0.25f, 4.0f);
                    const float jitter = rand01(rng_) * 1200.0f;
                    const float back = 64.0f + posN * static_cast<float>(CAP_LEN - 4096) + jitter;
                    g.readPos = static_cast<float>(writeIdx_) - back;
                    if (g.readPos < 0.0f) g.readPos += static_cast<float>(CAP_LEN);
                    g.phase = 0.0f;
                    g.phaseInc = 1.0f / std::max(64.0f, grainSamps);
                    const float pan = 0.15f + rand01(rng_) * 0.70f;
                    g.panL = std::cos(pan * 1.5707963f);
                    g.panR = std::sin(pan * 1.5707963f);
                    break;
                }
            }
        }

        float wetL = 0.0f, wetR = 0.0f;
        int cnt = 0;
        for (auto& g : grains_) {
            if (!g.active) continue;
            cnt++;
            const float win = 0.5f - 0.5f * std::cos(TWO_PI_F * g.phase);
            const float gl = readInterpMod(capL_, CAP_LEN, g.readPos);
            const float gr = readInterpMod(capR_, CAP_LEN, g.readPos);
            wetL += gl * win * g.panL;
            wetR += gr * win * g.panR;
            g.readPos += g.speed;
            if (g.readPos >= static_cast<float>(CAP_LEN)) g.readPos -= static_cast<float>(CAP_LEN);
            g.phase += g.phaseInc;
            if (g.phase >= 1.0f) g.active = false;
        }
        activeGrains_ = cnt;
        const float norm = 0.62f;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(inL * (1.0f - mix) + wetL * norm * mix);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(inR * (1.0f - mix) + wetR * norm * mix);
    }
}

// ============================================================================
// 82. RESO·3 — Sympathetic Triple Modal Physical Resonator
// ============================================================================
VoxReso3::VoxReso3(int32_t id)
    : Module(id, ModuleType::VOX_RESO3, /*in*/4, /*out*/2, /*params*/6) {
    setParam(0, 0.50f); // TUNE (C4 = 0.50)
    setParam(1, 0.25f); // STRUCT (harmonic -> bell -> plate)
    setParam(2, 0.65f); // BRIGHT
    setParam(3, 0.68f); // DAMP (decay)
    setParam(4, 0.35f); // POS (strike position)
    setParam(5, 0.0f);  // MODEL (0=MODAL, 1=SYMPATH, 2=STRING)
    reset(48000.0f);
}

void VoxReso3::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    std::memset(ic1_, 0, sizeof(ic1_));
    std::memset(ic2_, 0, sizeof(ic2_));
    pingTrig_.reset();
    pingEnv_ = 0.0f;
    tuneSm_.coeff   = 1.0f - std::exp(-1.0f / (0.01f * sampleRate)); tuneSm_.reset(getParam(0));
    structSm_.coeff = 1.0f - std::exp(-1.0f / (0.02f * sampleRate)); structSm_.reset(getParam(1));
}

void VoxReso3::process(const ProcessContext& ctx) noexcept {
    static constexpr float SYMP_RATIOS[8] = { 1.0f, 1.498f, 2.0f, 2.997f, 4.0f, 5.04f, 6.0f, 7.98f };
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float tuneP = std::clamp(getParam(0), 0.0f, 1.0f);
    const float strBase = std::clamp(getParam(1), 0.0f, 1.0f);
    const float brtBase = std::clamp(getParam(2), 0.0f, 1.0f);
    const float dampP = std::clamp(getParam(3), 0.0f, 1.0f);
    const float posP = std::clamp(getParam(4), 0.0f, 1.0f);
    const int model = std::clamp(static_cast<int>(std::lround(getParam(5))), 0, 2);
    const float pingDecay = std::exp(-1.0f / (0.004f * sr));

    for (int s = 0; s < n; ++s) {
        const float excIn = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        if (ctx.inputConnected[0] && pingTrig_.process(excIn)) {
            pingEnv_ = 1.0f;
        }
        // Combines direct audio excitation + crisp mallet impulse when pinged by a trigger/gate!
        const float mallet = pingEnv_ * (0.65f + 0.35f * randBip(rng_)) * 3.8f;
        pingEnv_ *= pingDecay;
        const float excite = excIn * 0.22f + mallet;

        const float vo = (tuneSm_.step(tuneP) - 0.5f) * 4.0f + (ctx.inputConnected[1] ? ctx.inputs[1][s] : 0.0f);
        const float f0 = std::clamp(261.6256f * std::pow(2.0f, vo), 32.0f, 4200.0f);
        const float st = structSm_.step(std::clamp(strBase + (ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.1f : 0.0f), 0.0f, 1.0f));
        const float br = std::clamp(brtBase + (ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.1f : 0.0f), 0.05f, 1.0f);

        float oddSum = 0.0f, evenSum = 0.0f;
        const float qBase = 16.0f + dampP * dampP * 240.0f;

        for (int m = 0; m < NUM_MODES; ++m) {
            const float k = static_cast<float>(m + 1);
            float ratio = k;
            if (model == 0) {
                // Modal bar/bell inharmonicity stiffness curve: f_k = k * sqrt(1 + B * k^2)
                const float stiff = st * st * 0.38f;
                ratio = k * std::sqrt(1.0f + stiff * k * k);
            } else if (model == 1) {
                // Sympathetic strings tuned to octaves/fifths + slight detune
                ratio = SYMP_RATIOS[m] * (1.0f + (st - 0.25f) * 0.06f * static_cast<float>(m));
            } else {
                // Warm bowed/plucked harmonic string with subtle dispersion
                ratio = k * (1.0f + st * 0.015f * k * k);
            }
            const float fm = f0 * ratio;
            if (fm >= sr * 0.44f) continue;

            // Strike position modulates harmonic amplitude sinusoidally (classic physical string node!)
            const float posGain = 0.35f + 0.65f * std::fabs(std::sin(PI_F * k * (0.08f + posP * 0.84f)));
            const float brtGain = std::pow(br, 0.45f * static_cast<float>(m));
            const float g = std::tan(PI_F * fm * ctx.invSampleRate);
            const float q = std::max(4.0f, qBase / (1.0f + 0.22f * static_cast<float>(m)));
            const float kDamp = 1.0f / q;
            const float a1 = 1.0f / (1.0f + g * (g + kDamp));
            const float a2 = g * a1;
            const float a3 = g * a2;
            const float v3 = excite - ic2_[m];
            const float v1 = a1 * ic1_[m] + a2 * v3;
            const float v2 = ic2_[m] + a2 * ic1_[m] + a3 * v3;
            ic1_[m] = 2.0f * v1 - ic1_[m];
            ic2_[m] = 2.0f * v2 - ic2_[m];
            const float modeOut = v1 * posGain * brtGain;
            if ((m & 1) == 0) oddSum += modeOut;
            else              evenSum += modeOut;
        }

        const float outL = std::tanh(oddSum * 0.35f) * AUDIO_NOMINAL_V;
        const float outR = std::tanh(evenSum * 0.35f) * AUDIO_NOMINAL_V;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(outL);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(outR);
    }
}

// ============================================================================
// 83. CHAO·1 — 3D Strange Attractor Chaos Modulator (Lorenz / Rossler / Halvorsen)
// ============================================================================
ModChaos1::ModChaos1(int32_t id)
    : Module(id, ModuleType::MOD_CHAO1, /*in*/3, /*out*/4, /*params*/4) {
    setParam(0, 0.38f); // SPEED
    setParam(1, 0.55f); // CHAOS
    setParam(2, 0.80f); // SCALE
    setParam(3, 0.0f);  // ATTRACTOR (0=LORENZ, 1=ROSSLER, 2=HALVORSEN)
    reset(48000.0f);
}

void ModChaos1::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    rstTrig_.reset();
    cx_ = 0.25f; cy_ = 0.1f; cz_ = 1.0f;
    xNorm_ = yNorm_ = zNorm_ = 0.0f;
    prevSign_ = false;
    trigCnt_ = 0;
}

void ModChaos1::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float spdBase = std::clamp(getParam(0), 0.0f, 1.0f);
    const float chsBase = std::clamp(getParam(1), 0.0f, 1.0f);
    const float scale = std::clamp(getParam(2), 0.0f, 1.0f);
    const int att = std::clamp(static_cast<int>(std::lround(getParam(3))), 0, 2);
    const int pulseSamps = std::max(1, static_cast<int>(0.010f * sr));

    for (int s = 0; s < n; ++s) {
        if (ctx.inputConnected[2] && rstTrig_.process(ctx.inputs[2][s])) {
            cx_ = 0.25f; cy_ = 0.1f; cz_ = 1.0f;
        }
        const float spd = std::clamp(spdBase + (ctx.inputConnected[0] ? ctx.inputs[0][s] * 0.1f : 0.0f), 0.0f, 1.2f);
        const float chs = std::clamp(chsBase + (ctx.inputConnected[1] ? ctx.inputs[1][s] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float dt = std::min(0.008f, (0.25f * std::pow(2.0f, spd * 9.5f)) * ctx.invSampleRate);

        float dx = 0.0f, dy = 0.0f, dz = 0.0f;
        if (att == 0) {
            // Lorenz butterfly attractor
            const float sigma = 10.0f;
            const float rho = 22.0f + chs * 10.0f;
            const float beta = 8.0f / 3.0f;
            dx = sigma * (cy_ - cx_);
            dy = cx_ * (rho - cz_) - cy_;
            dz = cx_ * cy_ - beta * cz_;
        } else if (att == 1) {
            // Rossler spiral chaos attractor
            const float a = 0.2f;
            const float b = 0.2f;
            const float c = 3.5f + chs * 3.5f;
            dx = -cy_ - cz_;
            dy = cx_ + a * cy_;
            dz = b + cz_ * (cx_ - c);
        } else {
            // Halvorsen 3-fold symmetric attractor
            const float a = 1.4f + (1.0f - chs) * 0.45f;
            dx = -a * cx_ - 4.0f * cy_ - 4.0f * cz_ - cy_ * cy_;
            dy = -a * cy_ - 4.0f * cz_ - 4.0f * cx_ - cz_ * cz_;
            dz = -a * cz_ - 4.0f * cx_ - 4.0f * cy_ - cx_ * cx_;
        }
        cx_ += dx * dt;
        cy_ += dy * dt;
        cz_ += dz * dt;

        // Safety recovery if parameters are slammed
        if (!std::isfinite(cx_) || !std::isfinite(cy_) || !std::isfinite(cz_) ||
            std::fabs(cx_) > 80.0f || std::fabs(cy_) > 80.0f || std::fabs(cz_) > 80.0f) {
            cx_ = 0.25f; cy_ = 0.1f; cz_ = 1.0f;
        }

        const float normDiv = (att == 0) ? 22.0f : ((att == 1) ? 10.0f : 9.0f);
        xNorm_ = std::clamp(cx_ / normDiv, -1.0f, 1.0f);
        yNorm_ = std::clamp(cy_ / normDiv, -1.0f, 1.0f);
        zNorm_ = (att == 0) ? std::clamp(cz_ / 45.0f, 0.0f, 1.0f) : std::clamp((cz_ / normDiv) * 0.5f + 0.5f, 0.0f, 1.0f);

        const bool sign = xNorm_ >= 0.0f;
        if (sign != prevSign_) {
            prevSign_ = sign;
            trigCnt_ = pulseSamps;
        }

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(xNorm_ * 5.0f * scale);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(yNorm_ * 5.0f * scale);
        if (ctx.outputs[2]) ctx.outputs[2][s] = sanitizeVolt(zNorm_ * 5.0f * scale);
        if (ctx.outputs[3]) ctx.outputs[3][s] = (trigCnt_ > 0) ? (--trigCnt_, GATE_HIGH_V) : 0.0f;
    }
}

// ============================================================================
// 84. TAPE·3 — Stereo Ensemble Chorus & VHS Tape Wobble
// ============================================================================
FxTape3::FxTape3(int32_t id)
    : Module(id, ModuleType::FX_TAPE3, /*in*/4, /*out*/2, /*params*/6),
      bufL_(BUF_LEN, 0.0f), bufR_(BUF_LEN, 0.0f) {
    setParam(0, 0.36f); // RATE
    setParam(1, 0.58f); // DEPTH
    setParam(2, 0.28f); // WOBBLE (wow & flutter)
    setParam(3, 0.42f); // WARMTH (tape sat + HF rolloff + subtle hiss)
    setParam(4, 0.55f); // MIX
    setParam(5, 1.0f);  // MODE (0=DIMENS, 1=ENSEMB, 2=VHS TAPE)
    reset(48000.0f);
}

void FxTape3::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    std::fill(bufL_.begin(), bufL_.end(), 0.0f);
    std::fill(bufR_.begin(), bufR_.end(), 0.0f);
    wIdx_ = 0;
    ensPh_[0] = 0.0f; ensPh_[1] = 1.0f / 3.0f; ensPh_[2] = 2.0f / 3.0f;
    wowPh_ = flutPh_ = lpL_ = lpR_ = 0.0f;
    mixSm_.coeff = 1.0f - std::exp(-1.0f / (0.02f * sampleRate)); mixSm_.reset(getParam(4));
}

void FxTape3::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const float rateBase = std::clamp(getParam(0), 0.0f, 1.0f);
    const float depth = std::clamp(getParam(1), 0.0f, 1.0f);
    const float woblBase = std::clamp(getParam(2), 0.0f, 1.0f);
    const float warmth = std::clamp(getParam(3), 0.0f, 1.0f);
    const float mixP = std::clamp(getParam(4), 0.0f, 1.0f);
    const int mode = std::clamp(static_cast<int>(std::lround(getParam(5))), 0, 2);

    const float lpCut = 0.92f - warmth * 0.70f;
    const float drive = 0.16f + warmth * 0.24f;

    for (int s = 0; s < n; ++s) {
        const float inL = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float inR = ctx.inputConnected[1] ? ctx.inputs[1][s] : inL;
        const float rate = std::clamp(rateBase + (ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.1f : 0.0f), 0.02f, 1.2f);
        const float wobl = std::clamp(woblBase + (ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float mix = mixSm_.step(mixP);

        bufL_[wIdx_] = inL;
        bufR_[wIdx_] = inR;

        // Tape wow (0.45 Hz) + flutter (6.3 Hz) pitch modulation
        wowPh_ += (0.35f + rate * 0.6f) * invSr;
        if (wowPh_ >= 1.0f) wowPh_ -= 1.0f;
        flutPh_ += (5.2f + rate * 3.8f) * invSr;
        if (flutPh_ >= 1.0f) flutPh_ -= 1.0f;
        const float tapeMod = (std::sin(TWO_PI_F * wowPh_) * 0.78f + std::sin(TWO_PI_F * flutPh_) * 0.22f) * wobl * (0.008f * sr);

        const float ensHz = 0.22f + rate * 2.8f;
        for (int i = 0; i < 3; ++i) {
            ensPh_[i] += ensHz * invSr;
            if (ensPh_[i] >= 1.0f) ensPh_[i] -= 1.0f;
        }

        float wetL = 0.0f, wetR = 0.0f;
        if (mode == 0) {
            // Dimension-style dual cross-stereo BBD chorus
            const float m1 = std::sin(TWO_PI_F * ensPh_[0]) * depth * (0.0045f * sr);
            const float dL = std::clamp(0.007f * sr + m1 + tapeMod, 8.0f, 3800.0f);
            const float dR = std::clamp(0.007f * sr - m1 + tapeMod, 8.0f, 3800.0f);
            wetL = readInterpMask(bufL_, BUF_MASK, static_cast<float>(wIdx_) - dL) * 0.72f
                 + readInterpMask(bufR_, BUF_MASK, static_cast<float>(wIdx_) - dR) * 0.35f;
            wetR = readInterpMask(bufR_, BUF_MASK, static_cast<float>(wIdx_) - dR) * 0.72f
                 + readInterpMask(bufL_, BUF_MASK, static_cast<float>(wIdx_) - dL) * 0.35f;
        } else if (mode == 1) {
            // Classic 3-phase 120° Solina-style string ensemble chorus!
            float v[3];
            for (int i = 0; i < 3; ++i) {
                const float lfo = std::sin(TWO_PI_F * ensPh_[i]) * depth * (0.0055f * sr);
                const float d = std::clamp((0.009f + 0.002f * i) * sr + lfo + tapeMod, 8.0f, 3800.0f);
                v[i] = readInterpMask((i == 1) ? bufR_ : bufL_, BUF_MASK, static_cast<float>(wIdx_) - d);
            }
            wetL = (v[0] * 0.65f + v[1] * 0.45f + v[2] * 0.25f) * 0.78f;
            wetR = (v[2] * 0.65f + v[1] * 0.45f + v[0] * 0.25f) * 0.78f;
        } else {
            // VHS lo-fi tape drift with stereo head-azimuth skew + subtle tape hiss
            const float dL = std::clamp(0.012f * sr + tapeMod * 1.45f, 8.0f, 3800.0f);
            const float dR = std::clamp(0.0125f * sr + tapeMod * 1.40f + std::sin(TWO_PI_F * ensPh_[0]) * depth * 0.002f * sr, 8.0f, 3800.0f);
            const float hiss = randBip(rng_) * warmth * 0.045f;
            wetL = readInterpMask(bufL_, BUF_MASK, static_cast<float>(wIdx_) - dL) + hiss;
            wetR = readInterpMask(bufR_, BUF_MASK, static_cast<float>(wIdx_) - dR) - hiss;
        }

        // Tape saturation & warm HF rolloff
        const float satL = std::tanh(wetL * drive) / drive;
        const float satR = std::tanh(wetR * drive) / drive;
        lpL_ += lpCut * (satL - lpL_);
        lpR_ += lpCut * (satR - lpR_);

        wIdx_ = (wIdx_ + 1) & BUF_MASK;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(inL * (1.0f - mix) + lpL_ * mix);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(inR * (1.0f - mix) + lpR_ * mix);
    }
}

} // namespace patchcart
