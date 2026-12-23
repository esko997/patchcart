#include "patchcart/modules.hpp"
#include "patchcart/live.hpp"
#include <cmath>
#include <algorithm>

namespace patchcart {

// ============================================================================
// 1. VCO·1 — Complex Analog VCO
// ============================================================================
VcoComplex::VcoComplex(int32_t id)
    : Module(id, ModuleType::VCO_COMPLEX, /*in*/4, /*out*/3, /*params*/6) {
    setParam(0, 0.42f); // COARSE normalized 0..1 -> -2..+2 oct
    setParam(1, 0.50f); // FINE normalized 0..1 -> -0.5..+0.5 st
    setParam(2, 0.0f);  // WAVE: 0=SAW, 1=TRI, 2=PLS
    setParam(3, 0.35f); // FOLD 0..1
    setParam(4, 0.25f); // FM_AMT 0..1
    setParam(5, 0.50f); // PW 0..1
    reset(48000.0f);
}

void VcoComplex::reset(float /*sampleRate*/) noexcept {
    phase_ = 0.0f;
    subPhase_ = 0.0f;
    triIntegrator_ = 0.0f;
    coarseSm_.reset(getParam(0));
    foldSm_.reset(getParam(3));
    fmSm_.reset(getParam(4));
    pwSm_.reset(getParam(5));
}

void VcoComplex::process(const ProcessContext& ctx) noexcept {
    const float coarseNorm = coarseSm_.step(getParam(0));
    const float fineNorm   = getParam(1);
    const int wave         = std::clamp(static_cast<int>(std::lround(getParam(2))), 0, 2);
    const float foldBase   = foldSm_.step(getParam(3));
    const float fmAmt      = fmSm_.step(getParam(4));
    const float pwBase     = pwSm_.step(getParam(5));

    const float baseOct = (coarseNorm - 0.5f) * 4.0f + (fineNorm - 0.5f) * (1.0f / 12.0f);

    const float* inVoct = ctx.inputs[0];
    const float* inFm   = ctx.inputs[1];
    const float* inFold = ctx.inputs[2];
    const float* inPwm  = ctx.inputs[3];

    float* outMain = ctx.outputs[0];
    float* outSub  = ctx.outputs[1];
    float* outSine = ctx.outputs[2];

    const float invSr = ctx.invSampleRate;
    const int n = ctx.blockSize;

    for (int i = 0; i < n; ++i) {
        const float vOct = baseOct + (ctx.inputConnected[0] ? inVoct[i] : 0.0f);
        float hz = voltsToHz(vOct);
        if (ctx.inputConnected[1]) {
            // Through-zero-safe linear/exp hybrid FM
            hz += inFm[i] * fmAmt * hz * 0.45f;
        }
        hz = std::clamp(hz, 1.0f, ctx.sampleRate * 0.44f);
        const float dt = hz * invSr;

        phase_ += dt;
        if (phase_ >= 1.0f) {
            phase_ -= 1.0f;
            subPhase_ += 0.5f;
            if (subPhase_ >= 1.0f) subPhase_ -= 1.0f;
        }

        const float pw = std::clamp(0.08f + pwBase * 0.84f + (ctx.inputConnected[3] ? inPwm[i] * 0.07f : 0.0f), 0.05f, 0.95f);

        float raw = 0.0f;
        if (wave == 0) {
            // PolyBLEP Sawtooth
            raw = 2.0f * phase_ - 1.0f - polyBlep(phase_, dt);
        } else if (wave == 1) {
            // Integrated PolyBLEP Square -> clean anti-aliased Triangle
            float sq = (phase_ < 0.5f ? 1.0f : -1.0f);
            sq += polyBlep(phase_, dt);
            sq -= polyBlep(std::fmod(phase_ + 0.5f, 1.0f), dt);
            triIntegrator_ = dt * sq * 4.0f + (1.0f - dt * 0.25f) * triIntegrator_;
            raw = std::clamp(triIntegrator_, -1.2f, 1.2f);
        } else {
            // PolyBLEP Pulse
            raw = (phase_ < pw ? 1.0f : -1.0f);
            raw += polyBlep(phase_, dt);
            float p2 = phase_ - pw;
            if (p2 < 0.0f) p2 += 1.0f;
            raw -= polyBlep(p2, dt);
        }

        // Smooth West Coast wavefolder (2-stage sine fold)
        const float fold = std::clamp(foldBase + (ctx.inputConnected[2] ? inFold[i] * 0.1f : 0.0f), 0.0f, 1.0f);
        float shaped = raw;
        if (fold > 0.005f) {
            const float drive = 1.0f + fold * 4.2f;
            const float folded = std::sin(raw * drive * 1.5707963f);
            shaped = raw * (1.0f - fold) + folded * fold;
        }

        const float sub  = (subPhase_ < 0.5f ? 1.0f : -1.0f);
        const float sine = std::sin(phase_ * TWO_PI_F);

        outMain[i] = shaped * AUDIO_NOMINAL_V;
        outSub[i]  = sub    * AUDIO_NOMINAL_V;
        outSine[i] = sine   * AUDIO_NOMINAL_V;
    }
}

// ============================================================================
// 2. VCF·1 — Cytomic ZDF State-Variable Filter (LP / BP / HP)
// ============================================================================
VcfSvf::VcfSvf(int32_t id)
    : Module(id, ModuleType::VCF_SVF, /*in*/4, /*out*/3, /*params*/5) {
    setParam(0, 0.56f); // CUTOFF
    setParam(1, 0.48f); // RES
    setParam(2, 0.62f); // CV_AMT
    setParam(3, 0.0f);  // MODE (0=LP, 1=BP, 2=HP)
    setParam(4, 0.25f); // DRIVE
    reset(48000.0f);
}

void VcfSvf::reset(float /*sampleRate*/) noexcept {
    ic1eq_ = 0.0f;
    ic2eq_ = 0.0f;
    cutSm_.reset(getParam(0));
    resSm_.reset(getParam(1));
    driveSm_.reset(getParam(4));
}

void VcfSvf::process(const ProcessContext& ctx) noexcept {
    const float cutBase  = cutSm_.step(getParam(0));
    const float resBase  = resSm_.step(getParam(1));
    const float cvAmt    = getParam(2);
    const int mode       = std::clamp(static_cast<int>(std::lround(getParam(3))), 0, 2);
    const float drive    = 1.0f + driveSm_.step(getParam(4)) * 2.0f;

    const float* inSig  = ctx.inputs[0];
    const float* inCv   = ctx.inputs[1];
    const float* inFm   = ctx.inputs[2];
    const float* inRes  = ctx.inputs[3];

    float* outMain = ctx.outputs[0];
    float* outLp   = ctx.outputs[1];
    float* outHp   = ctx.outputs[2];

    const float invSr = ctx.invSampleRate;
    const float maxHz = ctx.sampleRate * 0.43f;
    const int n = ctx.blockSize;

    // Base cutoff in octaves above 24 Hz (0..1 -> 24 Hz .. ~15.5 kHz)
    const float baseOct = cutBase * 9.35f;

    for (int i = 0; i < n; ++i) {
        float oct = baseOct;
        if (ctx.inputConnected[1]) oct += inCv[i] * cvAmt * 0.55f;
        if (ctx.inputConnected[2]) oct += inFm[i] * 0.40f;
        const float hz = std::clamp(24.0f * std::exp2(std::clamp(oct, -1.0f, 10.0f)), 18.0f, maxHz);

        const float res = std::clamp(resBase + (ctx.inputConnected[3] ? inRes[i] * 0.1f : 0.0f), 0.0f, 0.985f);
        const float k = 2.0f - 1.96f * res; // approaches self-oscillation smoothly at res ~ 0.98

        const float g = std::tan(PI_F * hz * invSr);
        const float a1 = 1.0f / (1.0f + g * (g + k));
        const float a2 = g * a1;
        const float a3 = g * a2;

        // Input normalized to ±1 with warm analog drive
        const float v0 = fastTanh((ctx.inputConnected[0] ? inSig[i] / AUDIO_NOMINAL_V : 0.0f) * drive);
        const float v3 = v0 - ic2eq_;
        const float v1 = a1 * ic1eq_ + a2 * v3;
        const float v2 = ic2eq_ + a2 * ic1eq_ + a3 * v3;

        // Gentle saturation inside feedback integrators keeps self-oscillation warm and bounded
        ic1eq_ = fastTanh((2.0f * v1 - ic1eq_) * 0.92f) * 1.087f;
        ic2eq_ = fastTanh((2.0f * v2 - ic2eq_) * 0.92f) * 1.087f;

        const float lp = v2;
        const float bp = v1;
        const float hp = v0 - k * v1 - v2;

        const float sel = (mode == 0) ? lp : (mode == 1 ? bp : hp);
        outMain[i] = sel * AUDIO_NOMINAL_V;
        outLp[i]   = lp  * AUDIO_NOMINAL_V;
        outHp[i]   = hp  * AUDIO_NOMINAL_V;
    }
}

// ============================================================================
// 3. ENV·1 — Dual Function / Slew Generator
// ============================================================================
EnvFunction::EnvFunction(int32_t id)
    : Module(id, ModuleType::ENV_FUNC, /*in*/3, /*out*/2, /*params*/5) {
    setParam(0, 0.08f); // RISE
    setParam(1, 0.44f); // FALL
    setParam(2, 0.0f);  // LOOP
    setParam(3, 0.55f); // CURVE (0=lin..1=exp)
    setParam(4, 0.0f);  // MANUAL_TRIG (incremented on UI PING tap for Krell kickstarts!)
    reset(48000.0f);
}

void EnvFunction::reset(float /*sampleRate*/) noexcept {
    stage_ = Stage::IDLE;
    level_ = 0.0f;
    eocSamples_ = 0;
    lastTrigPulse_ = getParam(4);
    trig_.reset();
}

void EnvFunction::process(const ProcessContext& ctx) noexcept {
    const float riseParam = std::clamp(getParam(0), 0.0f, 1.0f);
    const float fallParam = std::clamp(getParam(1), 0.0f, 1.0f);
    const bool loop       = getParam(2) >= 0.5f;
    const float curve     = std::clamp(getParam(3), 0.0f, 1.0f);
    const float trigPulse = getParam(4);
    bool manualTrig = false;
    if (trigPulse != lastTrigPulse_) {
        lastTrigPulse_ = trigPulse;
        manualTrig = true;
    }

    const float* inTrig = ctx.inputs[0];
    const float* inSlew = ctx.inputs[1];
    const float* inMod  = ctx.inputs[2];

    float* outEnv = ctx.outputs[0];
    float* outEoc = ctx.outputs[1];

    const float invSr = ctx.invSampleRate;
    const int n = ctx.blockSize;

    // 1.5 ms .. 3.5 s exponential time mapping
    const float riseSec = 0.0015f * std::exp2(riseParam * 11.2f);
    const float fallSec = 0.0040f * std::exp2(fallParam * 10.5f);

    for (int i = 0; i < n; ++i) {
        const float modScale = ctx.inputConnected[2] ? std::exp2(std::clamp(-inMod[i] * 0.25f, -3.0f, 3.0f)) : 1.0f;
        const float rStep = invSr / std::max(0.0005f, riseSec * modScale);
        const float fStep = invSr / std::max(0.0008f, fallSec * modScale);

        if (ctx.inputConnected[1] && !ctx.inputConnected[0]) {
            // Slew limiter mode on input 1
            const float target = std::clamp(inSlew[i] / 10.0f, -1.0f, 1.0f);
            if (target > level_) level_ = std::min(target, level_ + rStep);
            else                 level_ = std::max(target, level_ - fStep);
        } else {
            // Triggered / looping AR function generator
            if (manualTrig) {
                stage_ = Stage::RISE;
                manualTrig = false;
            }
            if (ctx.inputConnected[0] && trig_.process(inTrig[i])) {
                stage_ = Stage::RISE;
            }
            if (loop && stage_ == Stage::IDLE) {
                stage_ = Stage::RISE;
            }
            if (stage_ == Stage::RISE) {
                level_ += rStep;
                if (level_ >= 1.0f) {
                    level_ = 1.0f;
                    stage_ = Stage::FALL;
                }
            } else if (stage_ == Stage::FALL) {
                level_ -= fStep;
                if (level_ <= 0.0f) {
                    level_ = 0.0f;
                    stage_ = loop ? Stage::RISE : Stage::IDLE;
                    eocSamples_ = static_cast<int>(ctx.sampleRate * 0.005f); // 5 ms EOC pulse
                }
            }
        }

        // Apply linear-to-exponential shaping
        const float shaped = (level_ >= 0.0f)
            ? level_ * (1.0f - curve) + (level_ * level_) * curve
            : level_;
        outEnv[i] = shaped * 10.0f;

        if (eocSamples_ > 0) {
            outEoc[i] = GATE_HIGH_V;
            --eocSamples_;
        } else {
            outEoc[i] = 0.0f;
        }
    }
}

void EnvFunction::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = level_;
    aux[1] = static_cast<float>(stage_);
    aux[2] = 0.0f;
    aux[3] = 0.0f;
}

// ============================================================================
// 4. LFO·1 — Dual LFO + White Noise + Sample & Hold
// ============================================================================
LfoDualNoise::LfoDualNoise(int32_t id)
    : Module(id, ModuleType::LFO_NOISE, /*in*/2, /*out*/4, /*params*/3) {
    setParam(0, 0.34f); // RATE
    setParam(1, 0.55f); // AMT
    setParam(2, 0.0f);  // SHAPE (0=SIN,1=TRI,2=SAW,3=SQ,4=SH)
    reset(48000.0f);
}

void LfoDualNoise::reset(float /*sampleRate*/) noexcept {
    phase_ = 0.0f;
    heldVal_ = 0.0f;
    rst_.reset();
}

float LfoDualNoise::nextNoise() noexcept {
    // xoshiro128++ fast deterministic PRNG
    auto rotl = [](uint32_t x, int k) { return (x << k) | (x >> (32 - k)); };
    const uint32_t result = rotl(rng_[0] + rng_[3], 7) + rng_[0];
    const uint32_t t = rng_[1] << 9;
    rng_[2] ^= rng_[0];
    rng_[3] ^= rng_[1];
    rng_[1] ^= rng_[2];
    rng_[0] ^= rng_[3];
    rng_[2] ^= t;
    rng_[3] = rotl(rng_[3], 11);
    return (static_cast<float>(result >> 8) * (1.0f / 8388608.0f)) - 1.0f;
}

void LfoDualNoise::process(const ProcessContext& ctx) noexcept {
    const float rateNorm = std::clamp(getParam(0), 0.0f, 1.0f);
    const float amt      = std::clamp(getParam(1), 0.0f, 1.0f);
    const int shape      = std::clamp(static_cast<int>(std::lround(getParam(2))), 0, 4);

    const float* inRate = ctx.inputs[0];
    const float* inRst  = ctx.inputs[1];

    float* outA     = ctx.outputs[0];
    float* outB     = ctx.outputs[1];
    float* outNoise = ctx.outputs[2];
    float* outSh    = ctx.outputs[3];

    const float invSr = ctx.invSampleRate;
    const float baseHz = 0.05f * std::exp2(rateNorm * 9.2f); // 0.05 Hz .. ~29.5 Hz
    const int n = ctx.blockSize;

    for (int i = 0; i < n; ++i) {
        if (ctx.inputConnected[1] && rst_.process(inRst[i])) {
            phase_ = 0.0f;
        }
        const float hz = ctx.inputConnected[0]
            ? std::clamp(baseHz * std::exp2(std::clamp(inRate[i] * 0.5f, -4.0f, 4.0f)), 0.01f, 80.0f)
            : baseHz;

        const float nVal = nextNoise();
        phase_ += hz * invSr;
        if (phase_ >= 1.0f) {
            phase_ -= 1.0f;
            heldVal_ = nVal;
        }

        float a = 0.0f;
        float b = 0.0f;
        switch (shape) {
            case 0: // Sine + Cosine quadrature
                a = std::sin(phase_ * TWO_PI_F);
                b = std::cos(phase_ * TWO_PI_F);
                break;
            case 1: // Triangle
                a = 1.0f - 4.0f * std::fabs(phase_ - 0.5f);
                b = -a;
                break;
            case 2: // Saw
                a = 2.0f * phase_ - 1.0f;
                b = -a;
                break;
            case 3: // Square
                a = (phase_ < 0.5f) ? 1.0f : -1.0f;
                b = -a;
                break;
            default: // S&H
                a = heldVal_;
                b = -heldVal_;
                break;
        }

        outA[i]     = a * amt * AUDIO_NOMINAL_V;
        outB[i]     = b * amt * AUDIO_NOMINAL_V;
        outNoise[i] = nVal * AUDIO_NOMINAL_V;
        outSh[i]    = heldVal_ * amt * AUDIO_NOMINAL_V;
    }
}

// ============================================================================
// 5. SEQ·8 — 8-Step Pitch & Gate Sequencer + Internal Clock
// ============================================================================
Seq8::Seq8(int32_t id)
    : Module(id, ModuleType::SEQ_8, /*in*/2, /*out*/3, /*params*/18) {
    setParam(0, 0.45f); // BPM (~121 BPM)
    setParam(1, 1.0f);  // RUN = ON
    const float defaultSteps[8] = { 0, 3, 7, 10, 12, 7, 5, 3 };
    const float defaultGates[8] = { 1, 1, 0,  1,  1, 0, 1, 1 };
    for (int i = 0; i < 8; ++i) {
        setParam(2 + i, defaultSteps[i]);
        setParam(10 + i, defaultGates[i]);
    }
    reset(48000.0f);
}

void Seq8::reset(float /*sampleRate*/) noexcept {
    step_ = 0;
    clockPhase_ = 0.0f;
    gateSamplesLeft_ = 0;
    clkTrig_.reset();
    rstTrig_.reset();
}

void Seq8::process(const ProcessContext& ctx) noexcept {
    const float bpmNorm = std::clamp(getParam(0), 0.0f, 1.0f);
    const bool running  = getParam(1) >= 0.5f;
    const float bpm     = 40.0f + bpmNorm * 180.0f;
    const float stepHz  = (bpm / 60.0f) * 2.0f; // 8th-note steps

    const float* inClk = ctx.inputs[0];
    const float* inRst = ctx.inputs[1];

    float* outPitch = ctx.outputs[0];
    float* outGate  = ctx.outputs[1];
    float* outClk   = ctx.outputs[2];

    const float invSr = ctx.invSampleRate;
    const int gateLen = std::max(32, static_cast<int>(ctx.sampleRate / (stepHz * 2.0f)));
    const int n = ctx.blockSize;

    for (int i = 0; i < n; ++i) {
        if (ctx.inputConnected[1] && rstTrig_.process(inRst[i])) {
            step_ = 0;
            clockPhase_ = 0.0f;
        }

        bool advance = false;
        if (ctx.inputConnected[0]) {
            advance = clkTrig_.process(inClk[i]);
        } else if (running) {
            if (clockPhase_ == 0.0f && gateSamplesLeft_ == 0 && step_ == 0) {
                // Fire step 0 cleanly on start
                if (getParam(10 + step_) >= 0.5f) gateSamplesLeft_ = gateLen;
            }
            clockPhase_ += stepHz * invSr;
            if (clockPhase_ >= 1.0f) {
                clockPhase_ -= 1.0f;
                advance = true;
            }
        }

        if (advance) {
            step_ = (step_ + 1) & 7;
            if (getParam(10 + step_) >= 0.5f) {
                gateSamplesLeft_ = gateLen;
            } else {
                gateSamplesLeft_ = 0;
            }
        }

        const float semi = getParam(2 + step_);
        outPitch[i] = semi / 12.0f; // 1V/oct relative to C4 (0V)

        if (gateSamplesLeft_ > 0) {
            outGate[i] = GATE_HIGH_V;
            --gateSamplesLeft_;
        } else {
            outGate[i] = 0.0f;
        }
        outClk[i] = (clockPhase_ < 0.25f && running) ? GATE_HIGH_V : 0.0f;
    }
}

void Seq8::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = static_cast<float>(step_);
    aux[1] = clockPhase_;
    aux[2] = gateSamplesLeft_ > 0 ? 1.0f : 0.0f;
    aux[3] = 0.0f;
}

// ============================================================================
// 6. BUS·6 — Inter-Display / Multi-Skiff Bus Link
// (Engine resolves BUS_6 channels directly as zero-latency virtual summing rails!)
// ============================================================================
BusLink::BusLink(int32_t id)
    : Module(id, ModuleType::BUS_6, /*in*/BUS_CHANNELS, /*out*/BUS_CHANNELS, /*params*/1) {
    setParam(0, 0.0f); // Bank 0..3 (A:1-6, B:7-12, C:13-18, D:19-24)
}

void BusLink::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    for (int ch = 0; ch < BUS_CHANNELS; ++ch) {
        if (ctx.outputs[ch] && ctx.busRead[ch]) {
            std::memcpy(ctx.outputs[ch], ctx.busRead[ch], sizeof(float) * n);
        }
    }
}

// ============================================================================
// 7. OUT·M — Master Stereo Out + Soft Limiter + Oscilloscope
// ============================================================================
MasterOut::MasterOut(int32_t id)
    : Module(id, ModuleType::OUT_MASTER, /*in*/2, /*out*/0, /*params*/1) {
    setParam(0, 0.76f); // LEVEL
    reset(48000.0f);
}

void MasterOut::reset(float /*sampleRate*/) noexcept {
    lvlSm_.reset(getParam(0));
}

void MasterOut::process(const ProcessContext& ctx) noexcept {
    const float lvl = lvlSm_.step(std::clamp(getParam(0), 0.0f, 1.0f));
    const float* inL = ctx.inputs[0];
    const float* inR = ctx.inputConnected[1] ? ctx.inputs[1] : ctx.inputs[0]; // L->R normalled!
    const int n = ctx.blockSize;

    for (int i = 0; i < n; ++i) {
        const float vL = ctx.inputConnected[0] ? inL[i] : 0.0f;
        const float vR = (ctx.inputConnected[1] || ctx.inputConnected[0]) ? inR[i] : 0.0f;
        const float outL = softLimitAudio(vL * lvl);
        const float outR = softLimitAudio(vR * lvl);
        if (ctx.masterL) ctx.masterL[i] += outL;
        if (ctx.masterR) ctx.masterR[i] += outR;

        // Decimate 4:1 into 64-sample scope ring (~5.3 ms window @ 48 kHz)
        if (ctx.scopeOut && ctx.scopeWriteIdx && ((i & 3) == 0)) {
            const int idx = *ctx.scopeWriteIdx;
            ctx.scopeOut[idx] = 0.5f * (outL + outR);
            *ctx.scopeWriteIdx = (idx + 1) & (SCOPE_SAMPLES - 1);
        }
    }
}

std::unique_ptr<Module> createModule(int32_t id, ModuleType type) {
    switch (type) {
        case ModuleType::VCO_COMPLEX: return std::make_unique<VcoComplex>(id);
        case ModuleType::VCF_SVF:     return std::make_unique<VcfSvf>(id);
        case ModuleType::ENV_FUNC:    return std::make_unique<EnvFunction>(id);
        case ModuleType::LFO_NOISE:   return std::make_unique<LfoDualNoise>(id);
        case ModuleType::SEQ_8:       return std::make_unique<Seq8>(id);
        case ModuleType::BUS_6:       return std::make_unique<BusLink>(id);
        case ModuleType::OUT_MASTER:  return std::make_unique<MasterOut>(id);
        case ModuleType::VCA_MIX:     return std::make_unique<VcaMixer>(id);
        case ModuleType::DLY_BBD:     return std::make_unique<DelayBbd>(id);
        case ModuleType::KEYS_PAD:    return std::make_unique<KeysPad>(id);
        case ModuleType::REC_WAV:     return std::make_unique<TapeRecorderMod>(id);
        case ModuleType::VCO_TZFM:    return std::make_unique<VcoTzfm>(id);
        case ModuleType::VCF_LADDER:  return std::make_unique<VcfLadderPhaser>(id);
        case ModuleType::ENV_ADSR:    return std::make_unique<EnvAdsr>(id);
        case ModuleType::FOLD_RING:   return std::make_unique<FoldRing>(id);
        case ModuleType::REV_SPRING:  return std::make_unique<ReverbSpringSpace>(id);
        case ModuleType::CLK_LOGIC:   return std::make_unique<ClockLogic>(id);
        case ModuleType::UTIL_ATTEN:  return std::make_unique<UtilAttenMult>(id);
        case ModuleType::A151_SWITCH: return std::make_unique<DoepferA151>(id);
        case ModuleType::A156_QUANT:  return std::make_unique<DoepferA156>(id);
        case ModuleType::A170_SLEW:   return std::make_unique<DoepferA170>(id);
        case ModuleType::ADD_PREC:    return std::make_unique<PrecisionAdder>(id);
        case ModuleType::SW_MULT:     return std::make_unique<SwitchedMult>(id);
        case ModuleType::LFSR_REG:    return std::make_unique<LfsrRegister>(id);
        case ModuleType::CXO_DUAL:    return std::make_unique<ComplexDualOsc>(id);
        case ModuleType::LPG_DUAL:    return std::make_unique<DualLpg>(id);
        case ModuleType::QAD_ENV:     return std::make_unique<QuadCascadingAd>(id);
        case ModuleType::SCOP_CRT:    return std::make_unique<DualCrtScope>(id);
        case ModuleType::COMP_RECT:   return std::make_unique<ComparatorRect>(id);
        case ModuleType::POL_SCALE:   return std::make_unique<DualPolarizer>(id);
        case ModuleType::MIC_ENV:     return std::make_unique<MicEnvFollower>(id);
        case ModuleType::MIX_4:       return std::make_unique<StereoMixer4>(id);
        case ModuleType::EUCL_4:      return std::make_unique<Euclidean4>(id);
        case ModuleType::NOIS_SH:     return std::make_unique<NoiseSampleHold>(id);
        case ModuleType::XFAD_2:      return std::make_unique<DualCrossfader>(id);
        case ModuleType::BOOL_4:      return std::make_unique<BoolAnalogLogic>(id);
        case ModuleType::FFB_4:       return std::make_unique<FixedFilterBank4>(id);
        case ModuleType::VCF_JUNE:    return std::make_unique<VcfJune>(id);
        case ModuleType::VCF_SK20:    return std::make_unique<VcfSk20>(id);
        case ModuleType::PLL_SYNC:    return std::make_unique<PllSynth>(id);
        case ModuleType::PHS_VC:      return std::make_unique<VcPhaser>(id);
        case ModuleType::JOY_AXIS:    return std::make_unique<JoystickAxis>(id);
        case ModuleType::ALIS_OSC:    return std::make_unique<AliasDigitalOsc>(id);
        case ModuleType::WOBL_LFO:    return std::make_unique<WobblePhysicsLfo>(id);
        case ModuleType::SLOP_2:      return std::make_unique<DualSlopeGen>(id);
        case ModuleType::MTX_3:       return std::make_unique<MatrixMixer3>(id);
        case ModuleType::SHFT_4:      return std::make_unique<AnalogShiftReg4>(id);
        case ModuleType::BRST_1:      return std::make_unique<BurstGenerator>(id);
        case ModuleType::COMB_1:      return std::make_unique<TunedCombResonator>(id);
        case ModuleType::CRSH_1:      return std::make_unique<BitSrCrusher>(id);
        case ModuleType::TUN_1:       return std::make_unique<ChromaticTuner>(id);
        case ModuleType::VCF_SEM:     return std::make_unique<VcfSem12>(id);
        case ModuleType::VCF_DIO:     return std::make_unique<VcfDiode18>(id);
        case ModuleType::VOX_PLUK:    return std::make_unique<VoxPluck>(id);
        case ModuleType::VOX_ACID:    return std::make_unique<VoxAcid3>(id);
        case ModuleType::VOX_BELL:    return std::make_unique<VoxBell2>(id);
        case ModuleType::VOX_DRON:    return std::make_unique<VoxDrone3>(id);
        case ModuleType::VOX_FORM:    return std::make_unique<VoxFormant1>(id);
        case ModuleType::VOX_CHIP:    return std::make_unique<VoxChip4>(id);
        case ModuleType::DRM_POPK:    return std::make_unique<DrmPopKick>(id);
        case ModuleType::DRM_MTL78:   return std::make_unique<DrmMetal78>(id);
        case ModuleType::DRM_MINIP:   return std::make_unique<DrmMiniPop>(id);
        case ModuleType::DRM_ZAP:     return std::make_unique<DrmZapSyndrum>(id);
        case ModuleType::DRM_CLNG:    return std::make_unique<DrmClangFm>(id);
        case ModuleType::DRM_BONG:    return std::make_unique<DrmVactrolBongo>(id);
        case ModuleType::SEQ_DUAL8:   return std::make_unique<SeqDual8>(id);
        case ModuleType::SEQ_GRID8:   return std::make_unique<SeqGrid8>(id);
        case ModuleType::SEQ_CART4:   return std::make_unique<SeqCart4>(id);
        case ModuleType::SEQ_TURG1:   return std::make_unique<SeqTuring1>(id);
        case ModuleType::CLK_POLY6:   return std::make_unique<ClkPoly6>(id);
        case ModuleType::CV_PROG4:    return std::make_unique<CvProg4>(id);
        case ModuleType::CV_CHRD3:    return std::make_unique<CvChrd3>(id);
        case ModuleType::SEQ_MARK1:   return std::make_unique<SeqMarkov1>(id);
        case ModuleType::CLK_SWNG4:   return std::make_unique<ClkSwing4>(id);
        case ModuleType::MOD_QUADL:   return std::make_unique<ModQuadLfo>(id);
        case ModuleType::MOD_CURV8:   return std::make_unique<ModCurv8>(id);
        case ModuleType::CV_SH2:      return std::make_unique<CvSh2>(id);
        case ModuleType::OSC_FDIV2:   return std::make_unique<OscFdiv2>(id);
        case ModuleType::CV_ALU8:     return std::make_unique<CvAlu8>(id);
        case ModuleType::FX_RAIN8:    return std::make_unique<FxRain8>(id);
        case ModuleType::FX_CLUD1:    return std::make_unique<FxCloud1>(id);
        case ModuleType::FX_GRAN1:    return std::make_unique<FxGran1>(id);
        case ModuleType::VOX_RESO3:   return std::make_unique<VoxReso3>(id);
        case ModuleType::MOD_CHAO1:   return std::make_unique<ModChaos1>(id);
        case ModuleType::FX_TAPE3:    return std::make_unique<FxTape3>(id);
        case ModuleType::PLAY_DSK4:   return std::make_unique<PlayDsk4>(id);
        case ModuleType::ENV_FUNC4:   return std::make_unique<EnvFunc4>(id);
        case ModuleType::ENV_MSEG1:   return std::make_unique<EnvMseg1>(id);
        case ModuleType::MOD_VCA4:    return std::make_unique<ModVca4>(id);
        case ModuleType::FX_DYN2:     return std::make_unique<FxDyn2>(id);
        case ModuleType::OSC_WAVE1:   return std::make_unique<OscWave1>(id);
        case ModuleType::OSC_HARM8:   return std::make_unique<OscHarm8>(id);
        case ModuleType::FX_VOC8:     return std::make_unique<FxVoc8>(id);
        case ModuleType::FX_DRIV1:    return std::make_unique<FxDriv1>(id);
        case ModuleType::FX_FLNG1:    return std::make_unique<FxFlng1>(id);
        case ModuleType::DRM_BRK8:    return std::make_unique<DrmBrk8>(id);
        case ModuleType::MOD_OCTA8:   return std::make_unique<ModOcta8>(id);
        case ModuleType::CV_TOOL6:    return std::make_unique<CvTool6>(id);
        case ModuleType::OSC_PD1:     return std::make_unique<OscPd1>(id);
        case ModuleType::OSC_PHAS2:   return std::make_unique<OscPhas2>(id);
        case ModuleType::SEQ_STAG8:   return std::make_unique<SeqStag8>(id);
        case ModuleType::SEQ_DICE1:   return std::make_unique<SeqDice1>(id);
        case ModuleType::OSC_QVCO4:   return std::make_unique<OscQvco4>(id);
        case ModuleType::CV_VOIC4:    return std::make_unique<CvVoic4>(id);
        case ModuleType::MOD_WOGL1:   return std::make_unique<ModWogl1>(id);
        case ModuleType::VOX_CENT3:   return std::make_unique<VoxCent3>(id);
        case ModuleType::PLAY_ESP1:   return std::make_unique<PlayEsp1>(id);
        case ModuleType::FX_LOOP4:    return std::make_unique<FxLoop4>(id);
        case ModuleType::CV_MRPH4:    return std::make_unique<CvMrph4>(id);
        case ModuleType::SEQ_PROB4:   return std::make_unique<SeqProb4>(id);
        case ModuleType::VCF_OTA2:    return std::make_unique<VcfOta2>(id);
        case ModuleType::MOD_CP3:     return std::make_unique<ModCp3>(id);
        case ModuleType::MIDI_IN: return std::make_unique<LiveModule>(id,type,0,7,std::initializer_list<float>{0.0f, 0.007874f, 0.582677f, 0.083333f});
        case ModuleType::MIDI_SYNC: return std::make_unique<LiveModule>(id,type,2,4,std::initializer_list<float>{0.5f, 0.4f, 0.0f, 0.0f});
        case ModuleType::MIDI_SEND: return std::make_unique<LiveModule>(id,type,7,0,std::initializer_list<float>{0.0f, 0.007874f, 0.582677f, 0.086614f, 0.559055f, 0.5f});
        case ModuleType::FX_SAMPLE: return std::make_unique<LiveModule>(id,type,4,3,std::initializer_list<float>{0.0f, 1.0f, 0.5f, 0.0f, 0.0f, 0.0f});
        case ModuleType::MOD_MOVE: return std::make_unique<LiveModule>(id,type,6,4,std::initializer_list<float>{0.0f, 0.25f, 0.5f, 0.0f, 0.5f, 0.5f, 0.5f, 0.5f});
        case ModuleType::FX_GRAIN: return std::make_unique<LiveModule>(id,type,3,2,std::initializer_list<float>{0.5f, 0.4f, 0.5f, 0.2f, 0.5f, 0.6f});
        case ModuleType::CV_SCENE: return std::make_unique<LiveModule>(id,type,4,2,std::initializer_list<float>{0.0f, 0.0f});
        case ModuleType::FX_IR: return std::make_unique<LiveModule>(id,type,2,1,std::initializer_list<float>{0.5f, 1.0f, 0.5f});
        case ModuleType::CV_CALC: return std::make_unique<LiveModule>(id,type,4,2,std::initializer_list<float>{0.0f, 0.0f, 0.0f, 0.5f, 0.5f});
        case ModuleType::OSC_RING2:   return std::make_unique<OscRing2>(id);
    }
    return nullptr;
}

} // namespace patchcart
