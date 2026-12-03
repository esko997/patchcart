#include "patchcart/modules.hpp"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace patchcart {

namespace {

inline float readInterpMask(const std::vector<float>& buf, int mask, float pos) noexcept {
    const int i0 = static_cast<int>(std::floor(pos)) & mask;
    const int i1 = (i0 + 1) & mask;
    const float frac = pos - std::floor(pos);
    return buf[i0] + frac * (buf[i1] - buf[i0]);
}

// Smoothly maps 0..1 knob to exponential time in seconds (0.001s .. 4.0s)
inline float slopeSec(float p) noexcept {
    return 0.0015f * std::pow(2.0f, std::clamp(p, 0.0f, 1.0f) * 11.4f);
}

} // namespace

// ============================================================================
// 85. DSK·4 — 4-Ch Mixing Desk Send & Aux Return Bridge
// ============================================================================
PlayDsk4::PlayDsk4(int32_t id)
    : Module(id, ModuleType::PLAY_DSK4, /*in*/4, /*out*/4, /*params*/1) {
    setParam(0, 0.0f); // BANK: 0=CH 1-4, 1=CH 5-8, 2=CH 9-12, 3=CH 13-16, 4=AUX SEND/RET
    reset(48000.0f);
}

void PlayDsk4::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
}

void PlayDsk4::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const int bank = std::clamp(static_cast<int>(std::lround(getParam(0))), 0, 4);

    if (bank < 4) {
        const int base = bank * 4;
        for (int p = 0; p < 4; ++p) {
            const int ch = base + p;
            if (ctx.inputConnected[p] && ctx.deskIn[ch]) {
                for (int s = 0; s < n; ++s) {
                    ctx.deskIn[ch][s] = sanitizeVolt(ctx.deskIn[ch][s] + ctx.inputs[p][s]);
                }
            }
        }
    } else {
        // Bank 4 (AUX): Inputs 0/1 -> Aux Return A L/R, Inputs 2/3 -> Aux Return B L/R (R normals to L!)
        if (ctx.inputConnected[0] && ctx.deskAuxRetA[0]) {
            const float* inL = ctx.inputs[0];
            const float* inR = ctx.inputConnected[1] ? ctx.inputs[1] : inL;
            for (int s = 0; s < n; ++s) {
                ctx.deskAuxRetA[0][s] = sanitizeVolt(ctx.deskAuxRetA[0][s] + inL[s]);
                if (ctx.deskAuxRetA[1]) ctx.deskAuxRetA[1][s] = sanitizeVolt(ctx.deskAuxRetA[1][s] + inR[s]);
            }
        }
        if (ctx.inputConnected[2] && ctx.deskAuxRetB[0]) {
            const float* inL = ctx.inputs[2];
            const float* inR = ctx.inputConnected[3] ? ctx.inputs[3] : inL;
            for (int s = 0; s < n; ++s) {
                ctx.deskAuxRetB[0][s] = sanitizeVolt(ctx.deskAuxRetB[0][s] + inL[s]);
                if (ctx.deskAuxRetB[1]) ctx.deskAuxRetB[1][s] = sanitizeVolt(ctx.deskAuxRetB[1][s] + inR[s]);
            }
        }
    }

    // All DSK·4 banks expose Aux Send A L/R (outs 0,1) & Aux Send B L/R (outs 2,3)!
    for (int s = 0; s < n; ++s) {
        if (ctx.outputs[0]) ctx.outputs[0][s] = ctx.deskAuxSendA[0] ? ctx.deskAuxSendA[0][s] : 0.0f;
        if (ctx.outputs[1]) ctx.outputs[1][s] = ctx.deskAuxSendA[1] ? ctx.deskAuxSendA[1][s] : 0.0f;
        if (ctx.outputs[2]) ctx.outputs[2][s] = ctx.deskAuxSendB[0] ? ctx.deskAuxSendB[0][s] : 0.0f;
        if (ctx.outputs[3]) ctx.outputs[3][s] = ctx.deskAuxSendB[1] ? ctx.deskAuxSendB[1][s] : 0.0f;
    }
}

// ============================================================================
// 86. FUNC·4 — 4-Ch Analog Function Computer (Slew/Trig/Curve/Attenuverters/Sum/Inv/OR)
// ============================================================================
EnvFunc4::EnvFunc4(int32_t id)
    : Module(id, ModuleType::ENV_FUNC4, /*in*/8, /*out*/7, /*params*/12) {
    setParam(0, 0.14f); // RISE 1
    setParam(1, 0.42f); // FALL 1
    setParam(2, 0.72f); // CURVE 1 (0=LOG, 0.5=LIN, 1=EXP)
    setParam(3, 1.0f);  // CYCLE 1
    setParam(4, 0.06f); // RISE 4
    setParam(5, 0.50f); // FALL 4
    setParam(6, 0.75f); // CURVE 4
    setParam(7, 0.0f);  // CYCLE 4
    setParam(8, 0.85f); // ATTN 1 (0.5=0, 1=+1, 0=-1)
    setParam(9, 0.50f); // ATTN 2 (Ch2 +10V normalled!)
    setParam(10, 0.50f);// ATTN 3 (Ch3 +5V normalled!)
    setParam(11, 0.85f);// ATTN 4
    reset(48000.0f);
}

void EnvFunc4::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    trig_[0].reset(); trig_[1].reset();
    val_[0] = val_[1] = 0.0f;
    rising_[0] = rising_[1] = false;
    eorHigh_ = eocHigh_ = false;
}

void EnvFunc4::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float invSr = ctx.invSampleRate;
    const float rBase[2] = { getParam(0), getParam(4) };
    const float fBase[2] = { getParam(1), getParam(5) };
    const float crv[2]   = { std::clamp(getParam(2), 0.0f, 1.0f), std::clamp(getParam(6), 0.0f, 1.0f) };
    const bool cyc[2]    = { getParam(3) >= 0.5f, getParam(7) >= 0.5f };
    const float attn[4]  = {
        (std::clamp(getParam(8),  0.0f, 1.0f) - 0.5f) * 2.0f,
        (std::clamp(getParam(9),  0.0f, 1.0f) - 0.5f) * 2.0f,
        (std::clamp(getParam(10), 0.0f, 1.0f) - 0.5f) * 2.0f,
        (std::clamp(getParam(11), 0.0f, 1.0f) - 0.5f) * 2.0f,
    };

    for (int s = 0; s < n; ++s) {
        for (int ch = 0; ch < 2; ++ch) {
            const int trgIn = (ch == 0) ? 0 : 5;
            const int sigIn = (ch == 0) ? 1 : 6;
            const int bthIn = (ch == 0) ? 2 : 7;
            const float bothCv = ctx.inputConnected[bthIn] ? ctx.inputs[bthIn][s] * -0.08f : 0.0f; // +CV = faster!
            const float rTime = slopeSec(rBase[ch] + bothCv);
            const float fTime = slopeSec(fBase[ch] + bothCv);

            if (ctx.inputConnected[sigIn]) {
                // Continuous Signal Slew Limiter mode (tracks SIG IN with independent Rise/Fall & Curve!)
                const float tgt = ctx.inputs[sigIn][s];
                const float diff = tgt - val_[ch];
                const float tSec = (diff >= 0.0f) ? rTime : fTime;
                const float linStep = (10.0f / tSec) * invSr;
                const float expStep = (std::fabs(diff) * (4.0f / tSec)) * invSr;
                const float step = linStep * (1.0f - std::fabs(crv[ch] - 0.5f) * 1.4f) + expStep * (std::fabs(crv[ch] - 0.5f) * 1.4f);
                if (diff > 0.0f) { val_[ch] = std::min(tgt, val_[ch] + step); rising_[ch] = true; }
                else             { val_[ch] = std::max(tgt, val_[ch] - step); rising_[ch] = false; }
            } else {
                // Triggered / Cycling Function Generator mode (0..+10V)
                if (ctx.inputConnected[trgIn] && trig_[ch].process(ctx.inputs[trgIn][s])) {
                    rising_[ch] = true;
                }
                if (cyc[ch] && !rising_[ch] && val_[ch] <= 0.02f) {
                    rising_[ch] = true;
                }
                if (rising_[ch]) {
                    const float norm = std::clamp(val_[ch] * 0.1f, 0.0f, 1.0f);
                    // Log = fast start/slow top; Exp = slow start/snappy top
                    const float shape = (crv[ch] < 0.5f)
                        ? (1.8f - norm * 1.3f)
                        : (0.45f + norm * 1.6f);
                    const float blend = 1.0f + (shape - 1.0f) * std::fabs(crv[ch] - 0.5f) * 2.0f;
                    val_[ch] += (10.0f / rTime) * blend * invSr;
                    if (val_[ch] >= 10.0f) { val_[ch] = 10.0f; rising_[ch] = false; }
                } else if (val_[ch] > 0.0f) {
                    const float norm = std::clamp(val_[ch] * 0.1f, 0.0f, 1.0f);
                    const float shape = (crv[ch] > 0.5f)
                        ? (0.25f + norm * 2.2f)  // classic snappy exponential decay!
                        : (1.7f - norm * 1.1f);  // logarithmic punchy plateau!
                    const float blend = 1.0f + (shape - 1.0f) * std::fabs(crv[ch] - 0.5f) * 2.0f;
                    val_[ch] -= (10.0f / fTime) * blend * invSr;
                    if (val_[ch] <= 0.0f) val_[ch] = 0.0f;
                }
            }
        }

        eorHigh_ = (!rising_[0] && val_[0] > 0.05f);
        eocHigh_ = (!rising_[1] && val_[1] <= 0.05f);

        const float ch1 = val_[0] * attn[0];
        const float ch2 = (ctx.inputConnected[3] ? ctx.inputs[3][s] : 10.0f) * attn[1];
        const float ch3 = (ctx.inputConnected[4] ? ctx.inputs[4][s] : 5.0f) * attn[2];
        const float ch4 = val_[1] * attn[3];
        const float sumV = std::clamp(ch1 + ch2 + ch3 + ch4, -10.0f, 10.0f);
        const float orMax = std::max(std::max(ch1, ch2), std::max(ch3, ch4));

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(val_[0]);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(val_[1]);
        if (ctx.outputs[2]) ctx.outputs[2][s] = eorHigh_ ? GATE_HIGH_V : 0.0f;
        if (ctx.outputs[3]) ctx.outputs[3][s] = eocHigh_ ? GATE_HIGH_V : 0.0f;
        if (ctx.outputs[4]) ctx.outputs[4][s] = sanitizeVolt(sumV);
        if (ctx.outputs[5]) ctx.outputs[5][s] = sanitizeVolt(-sumV);
        if (ctx.outputs[6]) ctx.outputs[6][s] = sanitizeVolt(orMax);
    }
}

// ============================================================================
// 87. MSEG·1 — 6-Stage Looping & Bouncing-Ball Envelope (DAHDSR)
// ============================================================================
EnvMseg1::EnvMseg1(int32_t id)
    : Module(id, ModuleType::ENV_MSEG1, /*in*/4, /*out*/3, /*params*/8) {
    setParam(0, 0.0f);  // DLY
    setParam(1, 0.12f); // ATK
    setParam(2, 0.08f); // HLD
    setParam(3, 0.42f); // DEC
    setParam(4, 0.55f); // SUS
    setParam(5, 0.35f); // REL
    setParam(6, 0.0f);  // MODE (0=1-SHOT, 1=LOOP, 2=BOUNCE)
    setParam(7, 0.65f); // CURVE
    reset(48000.0f);
}

void EnvMseg1::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    stage_ = 0; stageTime_ = 0.0f; level_ = 0.0f; bounceAmp_ = 1.0f;
    prevGate_ = false; eocCnt_ = 0;
}

void EnvMseg1::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float invSr = ctx.invSampleRate;
    const float dlyP = std::clamp(getParam(0), 0.0f, 1.0f);
    const float atkP = std::clamp(getParam(1), 0.0f, 1.0f);
    const float hldP = std::clamp(getParam(2), 0.0f, 1.0f);
    const float decP = std::clamp(getParam(3), 0.0f, 1.0f);
    const float susP = std::clamp(getParam(4), 0.0f, 1.0f);
    const float relP = std::clamp(getParam(5), 0.0f, 1.0f);
    const int mode   = std::clamp(static_cast<int>(std::lround(getParam(6))), 0, 2);
    const float crv  = std::clamp(getParam(7), 0.0f, 1.0f);
    const int eocSamps = std::max(1, static_cast<int>(0.010f * ctx.sampleRate));

    for (int s = 0; s < n; ++s) {
        const bool gate = ctx.inputConnected[0] && (ctx.inputs[0][s] >= GATE_RISE_V);
        const bool rst  = ctx.inputConnected[3] && (ctx.inputs[3][s] >= GATE_RISE_V);
        if (rst) { stage_ = 0; level_ = 0.0f; }
        if (gate && !prevGate_) {
            stage_ = (dlyP > 0.02f) ? 1 : 2;
            stageTime_ = 0.0f;
            bounceAmp_ = 1.0f;
        } else if (!gate && prevGate_ && stage_ != 0 && mode == 0) {
            stage_ = 6;
        }
        prevGate_ = gate;

        if (mode == 1 && stage_ == 0) {
            stage_ = 2; stageTime_ = 0.0f; bounceAmp_ = 1.0f;
        }

        const float rateMul = std::pow(2.0f, ctx.inputConnected[1] ? std::clamp(ctx.inputs[1][s] * 0.4f, -2.0f, 2.0f) : 0.0f);
        const float decCv   = ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.08f : 0.0f;
        const float dt = invSr * rateMul;

        if (stage_ == 1) {
            stageTime_ += dt;
            if (stageTime_ >= dlyP * dlyP * 1.5f) { stage_ = 2; stageTime_ = 0.0f; }
        } else if (stage_ == 2) {
            const float aSec = std::max(0.001f, slopeSec(atkP) * (mode == 2 ? bounceAmp_ : 1.0f));
            level_ += (bounceAmp_ / aSec) * dt;
            if (level_ >= bounceAmp_) {
                level_ = bounceAmp_;
                stage_ = (hldP > 0.02f && mode != 2) ? 3 : 4;
                stageTime_ = 0.0f;
            }
        } else if (stage_ == 3) {
            stageTime_ += dt;
            if (stageTime_ >= hldP * hldP * 1.2f) { stage_ = 4; stageTime_ = 0.0f; }
        } else if (stage_ == 4) {
            const float dSec = std::max(0.004f, slopeSec(decP + decCv) * (mode == 2 ? bounceAmp_ : 1.0f));
            const float target = (mode == 0 && gate) ? susP : 0.0f;
            const float rate = (1.0f / dSec) * (0.4f + crv * 1.8f * std::max(0.08f, level_ - target));
            level_ -= rate * dt;
            if (level_ <= target + 0.002f) {
                level_ = target;
                if (mode == 2) {
                    // Bouncing-ball physics: each bounce loses energy & speeds up!
                    bounceAmp_ *= 0.68f;
                    if (bounceAmp_ > 0.08f) { stage_ = 2; }
                    else { stage_ = 0; level_ = 0.0f; eocCnt_ = eocSamps; }
                } else if (mode == 1) {
                    stage_ = 2; eocCnt_ = eocSamps;
                } else if (gate) {
                    stage_ = 5;
                } else {
                    stage_ = 0; eocCnt_ = eocSamps;
                }
            }
        } else if (stage_ == 5) {
            level_ = susP;
            if (!gate) stage_ = 6;
        } else if (stage_ == 6) {
            const float rSec = std::max(0.004f, slopeSec(relP));
            level_ -= (1.0f / rSec) * (0.35f + crv * 1.8f * std::max(0.06f, level_)) * dt;
            if (level_ <= 0.001f) { level_ = 0.0f; stage_ = 0; eocCnt_ = eocSamps; }
        }

        const float envV = std::clamp(level_, 0.0f, 1.0f) * 10.0f;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(envV);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(10.0f - envV);
        if (ctx.outputs[2]) ctx.outputs[2][s] = (eocCnt_ > 0) ? (--eocCnt_, GATE_HIGH_V) : 0.0f;
    }
}

// ============================================================================
// 88. VCA·4 — Quad Cascading VCA & Mixer
// ============================================================================
ModVca4::ModVca4(int32_t id)
    : Module(id, ModuleType::MOD_VCA4, /*in*/8, /*out*/4, /*params*/5) {
    setParam(0, 0.80f);
    setParam(1, 0.80f);
    setParam(2, 0.80f);
    setParam(3, 0.80f);
    setParam(4, 0.50f); // Response curve (0=LIN .. 1=EXP)
    reset(48000.0f);
}

void ModVca4::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
}

void ModVca4::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float lvls[4] = {
        std::clamp(getParam(0), 0.0f, 1.0f),
        std::clamp(getParam(1), 0.0f, 1.0f),
        std::clamp(getParam(2), 0.0f, 1.0f),
        std::clamp(getParam(3), 0.0f, 1.0f),
    };
    const float expAmt = std::clamp(getParam(4), 0.0f, 1.0f);

    for (int s = 0; s < n; ++s) {
        float mix = 0.0f;
        for (int ch = 0; ch < 4; ++ch) {
            const float inSig = ctx.inputConnected[ch * 2] ? ctx.inputs[ch * 2][s] : 0.0f;
            float g = lvls[ch];
            if (ctx.inputConnected[ch * 2 + 1]) {
                const float cv = std::clamp(ctx.inputs[ch * 2 + 1][s] * 0.125f, 0.0f, 1.25f);
                const float shaped = cv * (1.0f - expAmt) + (cv * cv) * expAmt;
                g *= shaped;
            }
            const float outV = inSig * g;
            mix += outV;
            if (ctx.outputs[ch]) {
                // Channels 0..2 output their own VCA; Channel 3 outputs cascading mix of all 4!
                ctx.outputs[ch][s] = sanitizeVolt(ch == 3 ? std::tanh(mix * 0.14f) * 7.0f : outV);
            }
        }
    }
}

// ============================================================================
// 89. DYN·2 — Sidechain Bus Compressor + DJ Performance Isolator
// ============================================================================
FxDyn2::FxDyn2(int32_t id)
    : Module(id, ModuleType::FX_DYN2, /*in*/4, /*out*/2, /*params*/8) {
    setParam(0, 0.45f); // THRESH
    setParam(1, 0.55f); // RATIO
    setParam(2, 0.35f); // RELEASE
    setParam(3, 0.35f); // MAKEUP
    setParam(4, 0.50f); // DJ SWEEP (0=LP, 0.5=OPEN, 1=HP)
    setParam(5, 0.0f);  // KILL LO
    setParam(6, 0.0f);  // KILL MID
    setParam(7, 0.0f);  // KILL HI
    reset(48000.0f);
}

void FxDyn2::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    env_ = grMeter_ = 0.0f;
    loL_ = loR_ = hiL_ = hiR_ = 0.0f;
    djIc1L_ = djIc2L_ = djIc1R_ = djIc2R_ = 0.0f;
}

void FxDyn2::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const float thrP   = std::clamp(getParam(0), 0.0f, 1.0f);
    const float ratP   = std::clamp(getParam(1), 0.0f, 1.0f);
    const float relP   = std::clamp(getParam(2), 0.0f, 1.0f);
    const float mkP    = std::clamp(getParam(3), 0.0f, 1.0f);
    const float swpBase = std::clamp(getParam(4), 0.0f, 1.0f);
    const bool killLo  = getParam(5) >= 0.5f;
    const bool killMid = getParam(6) >= 0.5f;
    const bool killHi  = getParam(7) >= 0.5f;

    const float atk = 1.0f - std::exp(-1.0f / (0.004f * sr));
    const float rel = 1.0f - std::exp(-1.0f / ((0.030f + relP * relP * 0.45f) * sr));
    const float thr = 0.85f - thrP * 0.72f;
    const float slope = 1.5f + ratP * 10.0f;
    const float makeup = 1.0f + mkP * 1.4f;
    const float loAlpha = 1.0f - std::exp(-TWO_PI_F * 220.0f * invSr);
    const float hiAlpha = 1.0f - std::exp(-TWO_PI_F * 2800.0f * invSr);

    for (int s = 0; s < n; ++s) {
        const float inL = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float inR = ctx.inputConnected[1] ? ctx.inputs[1][s] : inL;
        const float det = ctx.inputConnected[2]
            ? std::fabs(ctx.inputs[2][s]) * 0.18f // External Sidechain Key!
            : std::max(std::fabs(inL), std::fabs(inR)) * 0.2f;

        env_ += ((det > env_) ? atk : rel) * (det - env_);
        float gr = 1.0f;
        if (env_ > thr) {
            gr = 1.0f / (1.0f + (env_ - thr) * slope);
        }
        grMeter_ = 1.0f - gr;

        float l = inL * gr * makeup;
        float r = inR * gr * makeup;

        // 3-Band DJ Kill Isolator
        loL_ += loAlpha * (l - loL_); loR_ += loAlpha * (r - loR_);
        hiL_ += hiAlpha * (l - hiL_); hiR_ += hiAlpha * (r - hiR_);
        const float midL = hiL_ - loL_, midR = hiR_ - loR_;
        const float topL = l - hiL_,    topR = r - hiR_;
        l = (killLo ? 0.0f : loL_) + (killMid ? 0.0f : midL) + (killHi ? 0.0f : topL);
        r = (killLo ? 0.0f : loR_) + (killMid ? 0.0f : midR) + (killHi ? 0.0f : topR);

        // One-Knob DJ LP <-> Open <-> HP Sweep Filter
        const float swp = std::clamp(swpBase + (ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.09f : 0.0f), 0.0f, 1.0f);
        if (std::fabs(swp - 0.5f) > 0.03f) {
            const bool isHp = swp > 0.5f;
            const float amt = isHp ? ((swp - 0.5f) * 2.0f) : (swp * 2.0f);
            const float fc = isHp ? (45.0f * std::pow(2.0f, amt * 7.5f)) : (45.0f * std::pow(2.0f, amt * 8.4f));
            const float g = std::tan(PI_F * std::clamp(fc, 30.0f, sr * 0.42f) * invSr);
            const float k = 0.65f;
            const float a1 = 1.0f / (1.0f + g * (g + k));
            const float a2 = g * a1;
            const float a3 = g * a2;
            const float v3L = l - djIc2L_; const float v1L = a1 * djIc1L_ + a2 * v3L; const float v2L = djIc2L_ + a2 * djIc1L_ + a3 * v3L;
            djIc1L_ = 2.0f * v1L - djIc1L_; djIc2L_ = 2.0f * v2L - djIc2L_;
            const float v3R = r - djIc2R_; const float v1R = a1 * djIc1R_ + a2 * v3R; const float v2R = djIc2R_ + a2 * djIc1R_ + a3 * v3R;
            djIc1R_ = 2.0f * v1R - djIc1R_; djIc2R_ = 2.0f * v2R - djIc2R_;
            l = isHp ? (l - k * v1L - v2L) : v2L;
            r = isHp ? (r - k * v1R - v2R) : v2R;
        }

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(fastTanh(l * 0.16f) * 6.25f);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(fastTanh(r * 0.16f) * 6.25f);
    }
}

// ============================================================================
// 90. WAVE·1 — Morphing 8-Bank Wavetable & Spectral Oscillator
// ============================================================================
OscWave1::OscWave1(int32_t id)
    : Module(id, ModuleType::OSC_WAVE1, /*in*/4, /*out*/2, /*params*/5) {
    setParam(0, 0.50f); // PITCH (C4)
    setParam(1, 0.35f); // MORPH
    setParam(2, 0.15f); // FOLD
    setParam(3, 0.30f); // SUB LVL
    setParam(4, 0.0f);  // BANK (0..7: ANALOG, ORGAN, GLASS, VOCAL, BRASS, BELL, METAL, CHIP)
    reset(48000.0f);
}

void OscWave1::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    phase_ = subPhase_ = 0.0f;
    tuneSm_.coeff = 1.0f - std::exp(-1.0f / (0.008f * sampleRate)); tuneSm_.reset(getParam(0));
    morphSm_.coeff = 1.0f - std::exp(-1.0f / (0.015f * sampleRate)); morphSm_.reset(getParam(1));
}

void OscWave1::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float invSr = ctx.invSampleRate;
    const float pitchP = std::clamp(getParam(0), 0.0f, 1.0f);
    const float morphBase = std::clamp(getParam(1), 0.0f, 1.0f);
    const float foldBase = std::clamp(getParam(2), 0.0f, 1.0f);
    const float subLvl = std::clamp(getParam(3), 0.0f, 1.0f);
    const int bankBase = std::clamp(static_cast<int>(std::lround(getParam(4))), 0, 7);

    for (int s = 0; s < n; ++s) {
        const float vo = (tuneSm_.step(pitchP) - 0.5f) * 4.0f + (ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f);
        const float hz = std::clamp(voltsToHz(vo), 16.0f, 14000.0f);
        const float dt = hz * invSr;
        phase_ += dt;
        if (phase_ >= 1.0f) { phase_ -= 1.0f; subPhase_ += 0.5f; if (subPhase_ >= 1.0f) subPhase_ -= 1.0f; }

        const float m = morphSm_.step(std::clamp(morphBase + (ctx.inputConnected[1] ? ctx.inputs[1][s] * 0.1f : 0.0f), 0.0f, 1.0f));
        const int bank = std::clamp(bankBase + (ctx.inputConnected[2] ? static_cast<int>(std::lround(ctx.inputs[2][s] * 0.8f)) : 0), 0, 7);
        const float fold = std::clamp(foldBase + (ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.1f : 0.0f), 0.0f, 1.0f);

        const float p = phase_ * TWO_PI_F;
        float w = 0.0f;
        switch (bank) {
            case 0: { // ANALOG: Sine -> Tri -> Saw -> PWM
                const float s0 = std::sin(p);
                const float s1 = 2.0f * phase_ - 1.0f;
                const float s2 = (phase_ < (0.15f + m * 0.35f)) ? 0.9f : -0.9f;
                w = (m < 0.5f) ? (s0 * (1.0f - m * 2.0f) + s1 * (m * 2.0f))
                               : (s1 * (2.0f - m * 2.0f) + s2 * (m * 2.0f - 1.0f));
                break;
            }
            case 1: // ORGAN: additive drawbar sweep
                w = 0.55f * std::sin(p) + (0.4f * m) * std::sin(2.0f * p) + (0.3f * (1.0f - m)) * std::sin(3.0f * p)
                  + (0.28f * m) * std::sin(4.0f * p) + (0.2f * m * m) * std::sin(6.0f * p);
                break;
            case 2: // GLASS: crystalline odd/even FM shimmer
                w = std::sin(p + std::sin(3.0f * p) * (0.2f + m * 2.1f)) * 0.85f;
                break;
            case 3: { // VOCAL: formant-windowed harmonic peak
                const float fMult = 2.0f + m * 6.5f;
                const float win = 0.5f - 0.5f * std::cos(p);
                w = std::sin(p * fMult) * win * 1.35f;
                break;
            }
            case 4: // BRASS: phase-distorted rich saw
                w = std::sin(p + std::sin(p) * (0.5f + m * 2.6f));
                break;
            case 5: // BELL: inharmonic ratio morph
                w = 0.6f * std::sin(p + std::sin(p * (2.0f + m * 1.414f)) * (0.5f + m * 2.0f)) + 0.35f * std::sin(p * 2.756f);
                break;
            case 6: // METAL: ring-modulated harmonic cluster
                w = std::sin(p * (1.0f + std::floor(m * 3.0f))) * std::cos(p * (1.5f + m * 4.5f));
                break;
            default: { // CHIP: 4-bit stepped wavetable!
                const float raw = std::sin(p + m * 2.0f * std::sin(2.0f * p));
                w = std::round(raw * (3.0f + (1.0f - m) * 5.0f)) / (3.0f + (1.0f - m) * 5.0f);
                break;
            }
        }

        if (fold > 0.01f) {
            w = std::sin(w * (1.0f + fold * 4.0f) * 1.5707963f);
        }
        const float sub = (subPhase_ < 0.5f) ? 1.0f : -1.0f;
        const float out = fastTanh((w + sub * subLvl * 0.45f) * 0.85f) * AUDIO_NOMINAL_V;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(out);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(sub * AUDIO_NOMINAL_V);
    }
}

// ============================================================================
// 91. HARM·8 — 8-Harmonic Additive Drawbar Oscillator
// ============================================================================
OscHarm8::OscHarm8(int32_t id)
    : Module(id, ModuleType::OSC_HARM8, /*in*/3, /*out*/2, /*params*/12) {
    setParam(0, 0.50f); // PITCH (C4)
    setParam(1, 0.50f); // TILT
    setParam(2, 0.50f); // ODD/EVEN balance
    setParam(3, 0.08f); // DETUNE spread
    static constexpr float DEF_H[8] = { 1.0f, 0.60f, 0.45f, 0.30f, 0.25f, 0.18f, 0.12f, 0.10f };
    for (int i = 0; i < 8; ++i) setParam(4 + i, DEF_H[i]);
    reset(48000.0f);
}

void OscHarm8::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    std::memset(phases_, 0, sizeof(phases_));
    tuneSm_.coeff = 1.0f - std::exp(-1.0f / (0.008f * sampleRate)); tuneSm_.reset(getParam(0));
}

void OscHarm8::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const float pitchP = std::clamp(getParam(0), 0.0f, 1.0f);
    const float tiltBase = std::clamp(getParam(1), 0.0f, 1.0f);
    const float oeBase = std::clamp(getParam(2), 0.0f, 1.0f);
    const float detune = std::clamp(getParam(3), 0.0f, 1.0f) * 0.015f;
    float hLvl[8];
    for (int i = 0; i < 8; ++i) hLvl[i] = std::clamp(getParam(4 + i), 0.0f, 1.0f);

    for (int s = 0; s < n; ++s) {
        const float vo = (tuneSm_.step(pitchP) - 0.5f) * 4.0f + (ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f);
        const float f0 = std::clamp(voltsToHz(vo), 16.0f, 6000.0f);
        const float tilt = std::clamp(tiltBase + (ctx.inputConnected[1] ? ctx.inputs[1][s] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float oe   = std::clamp(oeBase   + (ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.1f : 0.0f), 0.0f, 1.0f);

        float sumAll = 0.0f, sumEven = 0.0f;
        for (int k = 0; k < 8; ++k) {
            const float mult = static_cast<float>(k + 1) * (1.0f + detune * static_cast<float>(k));
            const float fk = f0 * mult;
            if (fk >= sr * 0.45f) continue;
            phases_[k] += fk * invSr;
            if (phases_[k] >= 1.0f) phases_[k] -= std::floor(phases_[k]);
            const float tiltW = std::pow(static_cast<float>(k + 1), (tilt - 0.5f) * 1.6f);
            const float oeW = ((k & 1) == 0) ? (1.4f - oe) : (0.4f + oe);
            const float amp = hLvl[k] * tiltW * oeW * 0.36f;
            const float v = std::sin(phases_[k] * TWO_PI_F) * amp;
            sumAll += v;
            if ((k & 1) == 1) sumEven += v;
        }
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(fastTanh(sumAll * 0.85f) * AUDIO_NOMINAL_V);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(fastTanh(sumEven * 1.15f) * AUDIO_NOMINAL_V);
    }
}

// ============================================================================
// 92. VOC·8 — 8-Band Analog Filter-Bank Vocoder
// ============================================================================
FxVoc8::FxVoc8(int32_t id)
    : Module(id, ModuleType::FX_VOC8, /*in*/3, /*out*/2, /*params*/5) {
    setParam(0, 0.50f); // FORMANT SHIFT
    setParam(1, 0.30f); // ENV RELEASE
    setParam(2, 0.35f); // SIBILANCE
    setParam(3, 0.60f); // Q SHARPNESS
    setParam(4, 1.00f); // MIX
    reset(48000.0f);
}

void FxVoc8::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    std::memset(modIc1_, 0, sizeof(modIc1_)); std::memset(modIc2_, 0, sizeof(modIc2_));
    std::memset(carIc1_, 0, sizeof(carIc1_)); std::memset(carIc2_, 0, sizeof(carIc2_));
    std::memset(bandEnv_, 0, sizeof(bandEnv_));
    sibHp_ = 0.0f;
}

void FxVoc8::fillAuxTelemetry(float aux[4]) const noexcept {
    int p0 = 0, p1 = 0;
    for (int i = 0; i < 4; ++i) {
        p0 |= (std::clamp(static_cast<int>(bandEnv_[i] * 15.0f), 0, 15) << (i * 4));
        p1 |= (std::clamp(static_cast<int>(bandEnv_[i + 4] * 15.0f), 0, 15) << (i * 4));
    }
    aux[0] = static_cast<float>(p0);
    aux[1] = static_cast<float>(p1);
}

void FxVoc8::process(const ProcessContext& ctx) noexcept {
    static constexpr float BAND_HZ[BANDS] = { 160.0f, 310.0f, 540.0f, 920.0f, 1500.0f, 2400.0f, 3900.0f, 6400.0f };
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const float shfBase = std::clamp(getParam(0), 0.0f, 1.0f);
    const float relP = std::clamp(getParam(1), 0.0f, 1.0f);
    const float sibl = std::clamp(getParam(2), 0.0f, 1.0f);
    const float qP = std::clamp(getParam(3), 0.0f, 1.0f);
    const float mix = std::clamp(getParam(4), 0.0f, 1.0f);

    const float atk = 1.0f - std::exp(-1.0f / (0.004f * sr));
    const float rel = 1.0f - std::exp(-1.0f / ((0.012f + relP * relP * 0.25f) * sr));
    const float kDamp = 1.0f / (3.0f + qP * 8.0f);

    for (int s = 0; s < n; ++s) {
        const float modIn = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float carIn = ctx.inputConnected[1] ? ctx.inputs[1][s] : 0.0f;
        const float shiftRatio = std::pow(2.0f, (shfBase - 0.5f) * 2.0f + (ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.2f : 0.0f));

        // High-pass sibilance bypass from modulator
        sibHp_ += 0.35f * (modIn - sibHp_);
        const float sib = (modIn - sibHp_) * sibl * 0.35f;

        float oddSum = 0.0f, evenSum = 0.0f;
        for (int b = 0; b < BANDS; ++b) {
            // Analysis bandpass on MOD
            const float fm = std::clamp(BAND_HZ[b], 40.0f, sr * 0.42f);
            const float gm = std::tan(PI_F * fm * invSr);
            const float am1 = 1.0f / (1.0f + gm * (gm + kDamp));
            const float am2 = gm * am1, am3 = gm * am2;
            const float mv3 = modIn - modIc2_[b];
            const float mv1 = am1 * modIc1_[b] + am2 * mv3;
            const float mv2 = modIc2_[b] + am2 * modIc1_[b] + am3 * mv3;
            modIc1_[b] = 2.0f * mv1 - modIc1_[b];
            modIc2_[b] = 2.0f * mv2 - modIc2_[b];

            const float det = std::fabs(mv1) * 0.45f;
            bandEnv_[b] += ((det > bandEnv_[b]) ? atk : rel) * (det - bandEnv_[b]);

            // Synthesis bandpass on CAR (formant-shifted!)
            const float fc = std::clamp(BAND_HZ[b] * shiftRatio, 45.0f, sr * 0.42f);
            const float gc = std::tan(PI_F * fc * invSr);
            const float ac1 = 1.0f / (1.0f + gc * (gc + kDamp));
            const float ac2 = gc * ac1, ac3 = gc * ac2;
            const float cv3 = carIn - carIc2_[b];
            const float cv1 = ac1 * carIc1_[b] + ac2 * cv3;
            const float cv2 = carIc2_[b] + ac2 * carIc1_[b] + ac3 * cv3;
            carIc1_[b] = 2.0f * cv1 - carIc1_[b];
            carIc2_[b] = 2.0f * cv2 - carIc2_[b];

            const float bandOut = cv1 * std::min(2.5f, bandEnv_[b] * 2.2f);
            if ((b & 1) == 0) oddSum += bandOut;
            else              evenSum += bandOut;
        }
        const float outL = carIn * (1.0f - mix) + fastTanh((oddSum + sib) * 0.25f) * 5.0f * mix;
        const float outR = carIn * (1.0f - mix) + fastTanh((evenSum + sib) * 0.25f) * 5.0f * mix;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(outL);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(outR);
    }
}

// ============================================================================
// 93. DRIV·1 — Multi-Stage Analog Saturator / Tube / Fuzz + Tilt EQ
// ============================================================================
FxDriv1::FxDriv1(int32_t id)
    : Module(id, ModuleType::FX_DRIV1, /*in*/3, /*out*/2, /*params*/5) {
    setParam(0, 0.48f); // DRIVE
    setParam(1, 0.50f); // BIAS (symmetry)
    setParam(2, 0.50f); // TILT EQ
    setParam(3, 0.85f); // MIX
    setParam(4, 1.0f);  // CIRCUIT (0=TAPE, 1=TUBE, 2=FUZZ, 3=FOLD)
    reset(48000.0f);
}

void FxDriv1::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    lpL_ = lpR_ = dcL_ = dcR_ = 0.0f;
}

void FxDriv1::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float drvBase = std::clamp(getParam(0), 0.0f, 1.0f);
    const float bias = (std::clamp(getParam(1), 0.0f, 1.0f) - 0.5f) * 1.4f;
    const float tilt = (std::clamp(getParam(2), 0.0f, 1.0f) - 0.5f) * 2.0f;
    const float mix = std::clamp(getParam(3), 0.0f, 1.0f);
    const int mode = std::clamp(static_cast<int>(std::lround(getParam(4))), 0, 3);
    const float lpAlpha = 1.0f - std::exp(-TWO_PI_F * 950.0f * ctx.invSampleRate);

    auto shape = [&](float x, float g) noexcept -> float {
        const float u = x * 0.2f * g + bias;
        float y = 0.0f;
        if (mode == 0)      y = std::tanh(u); // Warm Tape
        else if (mode == 1) y = (u >= 0.0f) ? std::tanh(u * 1.25f) : (u / (1.0f - u * 0.8f)); // Asymmetric Triode Tube!
        else if (mode == 2) y = std::clamp(u * 2.8f, -1.0f, 1.0f) * 0.85f + 0.15f * std::sin(u * 4.0f); // Octave Fuzz
        else                y = std::sin(u * 2.2f); // Hard Wave-Fold
        return y * 5.0f;
    };

    for (int s = 0; s < n; ++s) {
        const float inL = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float inR = ctx.inputConnected[1] ? ctx.inputs[1][s] : inL;
        const float d = std::clamp(drvBase + (ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float g = 1.0f + d * d * 14.0f;

        float wL = shape(inL, g);
        float wR = shape(inR, g);
        // DC block after asymmetric bias
        dcL_ += 0.002f * (wL - dcL_); wL -= dcL_;
        dcR_ += 0.002f * (wR - dcR_); wR -= dcR_;
        // Tilt EQ
        lpL_ += lpAlpha * (wL - lpL_); lpR_ += lpAlpha * (wR - lpR_);
        const float hiL = wL - lpL_, hiR = wR - lpR_;
        wL = lpL_ * (1.0f - tilt * 0.45f) + hiL * (1.0f + tilt * 0.55f);
        wR = lpR_ * (1.0f - tilt * 0.45f) + hiR * (1.0f + tilt * 0.55f);

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(inL * (1.0f - mix) + wL * mix);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(inR * (1.0f - mix) + wR * mix);
    }
}

// ============================================================================
// 94. FLNG·1 — Through-Zero Stereo BBD Flanger & Barberpole Phaser
// ============================================================================
FxFlng1::FxFlng1(int32_t id)
    : Module(id, ModuleType::FX_FLNG1, /*in*/4, /*out*/2, /*params*/6),
      bufL_(BUF_LEN, 0.0f), bufR_(BUF_LEN, 0.0f) {
    setParam(0, 0.30f); // RATE
    setParam(1, 0.65f); // DEPTH
    setParam(2, 0.35f); // MANUAL
    setParam(3, 0.72f); // FDBK (0.5=0, >0.5=+pos, <0.5=-neg hollow!)
    setParam(4, 0.55f); // MIX
    setParam(5, 0.0f);  // MODE (0=TZ-FLNG, 1=JET, 2=BARB-UP, 3=BARB-DN)
    reset(48000.0f);
}

void FxFlng1::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    std::fill(bufL_.begin(), bufL_.end(), 0.0f);
    std::fill(bufR_.begin(), bufR_.end(), 0.0f);
    wIdx_ = 0; lfoPh_ = 0.0f; fbL_ = fbR_ = 0.0f;
    std::memset(apStateL_, 0, sizeof(apStateL_));
    std::memset(apStateR_, 0, sizeof(apStateR_));
}

void FxFlng1::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const float rateBase = std::clamp(getParam(0), 0.0f, 1.0f);
    const float depth = std::clamp(getParam(1), 0.0f, 1.0f);
    const float manBase = std::clamp(getParam(2), 0.0f, 1.0f);
    const float fb = (std::clamp(getParam(3), 0.0f, 1.0f) - 0.5f) * 1.72f;
    const float mix = std::clamp(getParam(4), 0.0f, 1.0f);
    const int mode = std::clamp(static_cast<int>(std::lround(getParam(5))), 0, 3);

    for (int s = 0; s < n; ++s) {
        const float inL = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float inR = ctx.inputConnected[1] ? ctx.inputs[1][s] : inL;
        const float rate = std::clamp(rateBase + (ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.1f : 0.0f), 0.0f, 1.2f);
        const float man  = std::clamp(manBase  + (ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.1f : 0.0f), 0.0f, 1.0f);

        const float hz = 0.05f * std::pow(2.0f, rate * 6.8f);
        lfoPh_ += hz * invSr;
        if (lfoPh_ >= 1.0f) lfoPh_ -= 1.0f;

        float wetL = 0.0f, wetR = 0.0f;
        if (mode <= 1) {
            // Through-Zero / Jet Stereo Flanger
            const float refD = (mode == 0) ? (0.0032f * sr) : 2.0f;
            const float lfoL = std::sin(TWO_PI_F * lfoPh_);
            const float lfoR = std::sin(TWO_PI_F * (lfoPh_ + 0.25f));
            const float maxD = (mode == 0) ? (0.0064f * sr) : (0.011f * sr);
            const float dL = std::clamp((man + lfoL * depth * 0.45f) * maxD + 4.0f, 2.0f, 1800.0f);
            const float dR = std::clamp((man + lfoR * depth * 0.45f) * maxD + 4.0f, 2.0f, 1800.0f);

            bufL_[wIdx_] = std::tanh((inL + fbL_ * fb) * 0.16f) * 6.25f;
            bufR_[wIdx_] = std::tanh((inR + fbR_ * fb) * 0.16f) * 6.25f;

            const float dryRefL = (mode == 0) ? readInterpMask(bufL_, BUF_MASK, static_cast<float>(wIdx_) - refD) : inL;
            const float dryRefR = (mode == 0) ? readInterpMask(bufR_, BUF_MASK, static_cast<float>(wIdx_) - refD) : inR;
            const float tapL = readInterpMask(bufL_, BUF_MASK, static_cast<float>(wIdx_) - dL);
            const float tapR = readInterpMask(bufR_, BUF_MASK, static_cast<float>(wIdx_) - dR);
            fbL_ = tapL; fbR_ = tapR;
            wetL = (mode == 0) ? (dryRefL - tapL) : (inL + tapL * 0.85f);
            wetR = (mode == 0) ? (dryRefR - tapR) : (inR + tapR * 0.85f);
            wIdx_ = (wIdx_ + 1) & BUF_MASK;
        } else {
            // Shepard / Barberpole Endless Rising or Falling 6-Stage All-Pass Phaser!
            const float dir = (mode == 2) ? lfoPh_ : (1.0f - lfoPh_);
            const float p2 = dir + 0.5f - std::floor(dir + 0.5f);
            const float w1 = 0.5f - 0.5f * std::cos(TWO_PI_F * dir);
            const float w2 = 0.5f - 0.5f * std::cos(TWO_PI_F * p2);
            const float fc1 = 140.0f * std::pow(2.0f, (man * 0.4f + dir * depth) * 5.2f);
            const float fc2 = 140.0f * std::pow(2.0f, (man * 0.4f + p2  * depth) * 5.2f);
            const float c1 = std::clamp((std::tan(PI_F * std::min(fc1, sr * 0.4f) * invSr) - 1.0f) / (std::tan(PI_F * std::min(fc1, sr * 0.4f) * invSr) + 1.0f), -0.98f, 0.98f);
            const float c2 = std::clamp((std::tan(PI_F * std::min(fc2, sr * 0.4f) * invSr) - 1.0f) / (std::tan(PI_F * std::min(fc2, sr * 0.4f) * invSr) + 1.0f), -0.98f, 0.98f);

            float yL1 = inL + fbL_ * fb * 0.55f;
            float yR1 = inR + fbR_ * fb * 0.55f;
            for (int st = 0; st < 3; ++st) {
                const float oL = c1 * yL1 + apStateL_[st]; apStateL_[st] = yL1 - c1 * oL; yL1 = oL;
                const float oR = c1 * yR1 + apStateR_[st]; apStateR_[st] = yR1 - c1 * oR; yR1 = oR;
            }
            float yL2 = inL + fbL_ * fb * 0.55f;
            float yR2 = inR + fbR_ * fb * 0.55f;
            for (int st = 3; st < 6; ++st) {
                const float oL = c2 * yL2 + apStateL_[st]; apStateL_[st] = yL2 - c2 * oL; yL2 = oL;
                const float oR = c2 * yR2 + apStateR_[st]; apStateR_[st] = yR2 - c2 * oR; yR2 = oR;
            }
            wetL = yL1 * w1 + yL2 * w2;
            wetR = yR1 * w1 + yR2 * w2;
            fbL_ = fastTanh(wetL * 0.16f) * 6.25f;
            fbR_ = fastTanh(wetR * 0.16f) * 6.25f;
        }

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(inL * (1.0f - mix) + wetL * mix);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(inR * (1.0f - mix) + wetR * mix);
    }
}

} // namespace patchcart
