#include "patchcart/modules.hpp"
#include "patchcart/wav_recorder.hpp"

#include <algorithm>
#include <cmath>

namespace patchcart {

// ============================================================================
// 7. VCA·2 — Dual VCA + 4-Ch Mixer
// ============================================================================
VcaMixer::VcaMixer(int32_t id)
    : Module(id, ModuleType::VCA_MIX, /*in*/6, /*out*/3, /*params*/5) {
    setParam(0, 0.80f); // LVL1
    setParam(1, 0.80f); // LVL2
    setParam(2, 0.65f); // LVL3
    setParam(3, 0.65f); // LVL4
    setParam(4, 1.0f);  // EXP curve default
    reset(48000.0f);
}

void VcaMixer::reset(float /*sampleRate*/) noexcept {
    for (int i = 0; i < 4; ++i) sm_[i].reset(getParam(i));
}

void VcaMixer::process(const ProcessContext& ctx) noexcept {
    const float l1 = sm_[0].step(std::clamp(getParam(0), 0.0f, 1.0f));
    const float l2 = sm_[1].step(std::clamp(getParam(1), 0.0f, 1.0f));
    const float l3 = sm_[2].step(std::clamp(getParam(2), 0.0f, 1.0f));
    const float l4 = sm_[3].step(std::clamp(getParam(3), 0.0f, 1.0f));
    const bool expCurve = getParam(4) >= 0.5f;

    const int n = ctx.blockSize;
    for (int i = 0; i < n; ++i) {
        auto cvGain = [&](int cvPort) {
            if (!ctx.inputConnected[cvPort]) return 1.0f;
            float g = std::clamp(ctx.inputs[cvPort][i] / 10.0f, 0.0f, 1.2f);
            return expCurve ? g * g : g;
        };
        const float o1 = (ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f) * l1 * cvGain(1);
        const float o2 = (ctx.inputConnected[2] ? ctx.inputs[2][i] : 0.0f) * l2 * cvGain(3);
        const float o3 = (ctx.inputConnected[4] ? ctx.inputs[4][i] : 0.0f) * l3;
        const float o4 = (ctx.inputConnected[5] ? ctx.inputs[5][i] : 0.0f) * l4;

        ctx.outputs[0][i] = o1;
        ctx.outputs[1][i] = o2;
        ctx.outputs[2][i] = fastTanh((o1 + o2 + o3 + o4) / 8.0f) * 8.0f;
    }
}

// ============================================================================
// 8. DLY·1 — Stereo BBD / Tape Delay
// ============================================================================
DelayBbd::DelayBbd(int32_t id)
    : Module(id, ModuleType::DLY_BBD, /*in*/4, /*out*/2, /*params*/5),
      bufL_(MAX_DELAY, 0.0f), bufR_(MAX_DELAY, 0.0f) {
    setParam(0, 0.36f); // TIME
    setParam(1, 0.45f); // FDBK
    setParam(2, 0.34f); // MIX
    setParam(3, 0.65f); // TONE
    setParam(4, 0.35f); // SPREAD
    reset(48000.0f);
}

void DelayBbd::reset(float /*sampleRate*/) noexcept {
    std::fill(bufL_.begin(), bufL_.end(), 0.0f);
    std::fill(bufR_.begin(), bufR_.end(), 0.0f);
    writeIdx_ = 0;
    lpL_ = lpR_ = 0.0f;
    modPhase_ = 0.0f;
    timeSm_.reset(getParam(0));
    fdbkSm_.reset(getParam(1));
    mixSm_.reset(getParam(2));
}

void DelayBbd::process(const ProcessContext& ctx) noexcept {
    const float timeBase = timeSm_.step(std::clamp(getParam(0), 0.0f, 1.0f));
    const float fdbkBase = fdbkSm_.step(std::clamp(getParam(1), 0.0f, 0.95f));
    const float mix      = mixSm_.step(std::clamp(getParam(2), 0.0f, 1.0f));
    const float tone     = 0.08f + std::clamp(getParam(3), 0.0f, 1.0f) * 0.72f;
    const float spread   = std::clamp(getParam(4), 0.0f, 1.0f);

    const float* inL = ctx.inputs[0];
    const float* inR = ctx.inputConnected[1] ? ctx.inputs[1] : ctx.inputs[0];
    const int mask = MAX_DELAY - 1;
    const int n = ctx.blockSize;

    for (int i = 0; i < n; ++i) {
        modPhase_ += 0.45f * ctx.invSampleRate;
        if (modPhase_ >= 1.0f) modPhase_ -= 1.0f;
        const float wow = std::sin(modPhase_ * TWO_PI_F) * 0.0018f;

        float tNorm = timeBase + (ctx.inputConnected[2] ? ctx.inputs[2][i] * 0.08f : 0.0f);
        tNorm = std::clamp(tNorm, 0.0f, 1.0f);
        const float delaySecL = 0.015f + tNorm * tNorm * 1.05f + wow;
        const float delaySecR = delaySecL * (1.0f - spread * 0.25f);

        auto readTap = [&](const std::vector<float>& b, float dSec) {
            const float dSamp = std::clamp(dSec * ctx.sampleRate, 2.0f, static_cast<float>(MAX_DELAY - 4));
            float rPos = static_cast<float>(writeIdx_) - dSamp;
            while (rPos < 0.0f) rPos += static_cast<float>(MAX_DELAY);
            const int i0 = static_cast<int>(rPos) & mask;
            const int i1 = (i0 + 1) & mask;
            const float frac = rPos - std::floor(rPos);
            return b[i0] + (b[i1] - b[i0]) * frac;
        };

        const float tapL = readTap(bufL_, delaySecL);
        const float tapR = readTap(bufR_, delaySecR);

        // BBD/tape dark damping in feedback loop
        lpL_ += (tapL - lpL_) * tone;
        lpR_ += (tapR - lpR_) * tone;

        const float fb = std::clamp(fdbkBase + (ctx.inputConnected[3] ? ctx.inputs[3][i] * 0.08f : 0.0f), 0.0f, 0.94f);
        const float dryL = ctx.inputConnected[0] ? inL[i] : 0.0f;
        const float dryR = (ctx.inputConnected[1] || ctx.inputConnected[0]) ? inR[i] : 0.0f;

        // Subtle ping-pong crossfeed with analog saturation
        bufL_[writeIdx_] = fastTanh((dryL + (lpL_ * 0.72f + lpR_ * 0.28f) * fb) / 6.5f) * 6.5f;
        bufR_[writeIdx_] = fastTanh((dryR + (lpR_ * 0.72f + lpL_ * 0.28f) * fb) / 6.5f) * 6.5f;
        writeIdx_ = (writeIdx_ + 1) & mask;

        ctx.outputs[0][i] = dryL * (1.0f - mix * 0.5f) + lpL_ * mix;
        ctx.outputs[1][i] = dryR * (1.0f - mix * 0.5f) + lpR_ * mix;
    }
}

// ============================================================================
// 9. KEYS·1 — Touch Plate / Gamepad Controller
// ============================================================================
KeysPad::KeysPad(int32_t id)
    : Module(id, ModuleType::KEYS_PAD, /*in*/0, /*out*/4, /*params*/6) {
    setParam(0, 0.0f);  // NOTE_SEMI
    setParam(1, 0.0f);  // GATE
    setParam(2, 0.0f);  // OCT (-2..+2)
    setParam(3, 0.10f); // GLIDE
    setParam(4, 0.50f); // PAD_X
    setParam(5, 0.50f); // PAD_Y
    reset(48000.0f);
}

void KeysPad::reset(float /*sampleRate*/) noexcept {
    currentPitchV_ = 0.0f;
    xSm_.reset(0.5f);
    ySm_.reset(0.5f);
}

void KeysPad::process(const ProcessContext& ctx) noexcept {
    const float targetV = getParam(2) + (getParam(0) / 12.0f);
    const float gateV   = (getParam(1) >= 0.5f) ? GATE_HIGH_V : 0.0f;
    const float glide   = std::clamp(getParam(3), 0.0f, 1.0f);
    const float px      = (xSm_.step(std::clamp(getParam(4), 0.0f, 1.0f)) - 0.5f) * 10.0f; // ±5V
    const float py      = ySm_.step(std::clamp(getParam(5), 0.0f, 1.0f)) * 10.0f;          // 0..+10V

    const float coeff = (glide < 0.01f) ? 1.0f : (1.0f - std::exp(-ctx.invSampleRate / (0.004f + glide * glide * 0.35f)));
    const int n = ctx.blockSize;
    for (int i = 0; i < n; ++i) {
        currentPitchV_ += (targetV - currentPitchV_) * coeff;
        ctx.outputs[0][i] = currentPitchV_;
        ctx.outputs[1][i] = gateV;
        ctx.outputs[2][i] = px;
        ctx.outputs[3][i] = py;
    }
}

// ============================================================================
// 10. REC·1 — Stereo 24-bit WAV Tape Recorder
// ============================================================================
TapeRecorderMod::TapeRecorderMod(int32_t id)
    : Module(id, ModuleType::REC_WAV, /*in*/3, /*out*/2, /*params*/2) {
    setParam(0, 0.0f); // REC_ARM
    setParam(1, 0.0f); // SAVE_PULSE
}

void TapeRecorderMod::reset(float /*sampleRate*/) noexcept {
    lastArm_ = false;
    lastSavePulse_ = getParam(1);
    gateTrig_.reset();
    peakL_ = peakR_ = 0.0f;
}

void TapeRecorderMod::process(const ProcessContext& ctx) noexcept {
    const bool arm = getParam(0) >= 0.5f;
    const float savePulse = getParam(1);

    if (ctx.recorder) {
        if (savePulse != lastSavePulse_) {
            lastSavePulse_ = savePulse;
            lastArm_ = arm;
            ctx.recorder->select(id(), false);
        } else if (arm != lastArm_) {
            lastArm_ = arm;
            ctx.recorder->select(id(), arm);
        }
    }

    const float* inL = ctx.inputs[0];
    const float* inR = ctx.inputConnected[1] ? ctx.inputs[1] : ctx.inputs[0];
    float normL[BLOCK_SIZE];
    float normR[BLOCK_SIZE];
    float pkL = 0.0f, pkR = 0.0f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float vL = ctx.inputConnected[0] ? inL[i] : 0.0f;
        const float vR = (ctx.inputConnected[1] || ctx.inputConnected[0]) ? inR[i] : 0.0f;
        ctx.outputs[0][i] = vL;
        ctx.outputs[1][i] = vR;
        normL[i] = softLimitAudio(vL);
        normR[i] = softLimitAudio(vR);
        pkL = std::max(pkL, std::fabs(normL[i]));
        pkR = std::max(pkR, std::fabs(normR[i]));
    }
    peakL_ = pkL;
    peakR_ = pkR;

    if (ctx.recorder) {
        int start = 0;
        // Split at each edge. A trigger shorter than a block is still a take.
        if (ctx.inputConnected[2] || gateTrig_.high) {
            for (int i = 0; i < ctx.blockSize; ++i) {
                const bool wasHigh = gateTrig_.high;
                gateTrig_.process(ctx.inputConnected[2] ? ctx.inputs[2][i] : 0.f);
                if (gateTrig_.high == wasHigh) continue;
                if (i > start) ctx.recorder->pushBlock(id(), normL+start, normR+start, i-start);
                ctx.recorder->select(id(), gateTrig_.high);
                start = i;
            }
        }
        ctx.recorder->pushBlock(id(), normL+start, normR+start, ctx.blockSize-start);
        lastRecActive_ = ctx.recorder->owns(id());
        if (lastRecActive_) lastRecSec_ = ctx.recorder->recordedSeconds();
    }
}

void TapeRecorderMod::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = lastRecActive_ ? 1.0f : 0.0f;
    aux[1] = lastRecSec_;
    aux[2] = peakL_;
    aux[3] = peakR_;
}

// ============================================================================
// 11. VCO·2 — Thru-Zero FM / Hard Sync VCO
// ============================================================================
VcoTzfm::VcoTzfm(int32_t id)
    : Module(id, ModuleType::VCO_TZFM, /*in*/3, /*out*/3, /*params*/4) {
    setParam(0, 0.50f); // COARSE
    setParam(1, 0.45f); // TZFM_AMT
    setParam(2, 0.0f);  // SHAPE (0=SIN, 1=SAW, 2=PLS)
    setParam(3, 0.50f); // FINE
    reset(48000.0f);
}

void VcoTzfm::reset(float /*sampleRate*/) noexcept {
    phase_ = 0.0f;
    prevSync_ = 0.0f;
    coarseSm_.reset(getParam(0));
    fmSm_.reset(getParam(1));
}

void VcoTzfm::process(const ProcessContext& ctx) noexcept {
    const float baseOct = (coarseSm_.step(getParam(0)) - 0.5f) * 4.0f + (getParam(3) - 0.5f) * (1.0f / 12.0f);
    const float fmDepth = fmSm_.step(std::clamp(getParam(1), 0.0f, 1.0f));
    const int shape     = std::clamp(static_cast<int>(std::lround(getParam(2))), 0, 2);

    for (int i = 0; i < ctx.blockSize; ++i) {
        if (ctx.inputConnected[2]) {
            const float s = ctx.inputs[2][i];
            if (prevSync_ <= 0.0f && s > 0.0f) phase_ = 0.0f;
            prevSync_ = s;
        }
        const float vOct = baseOct + (ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f);
        float hz = voltsToHz(vOct);
        if (ctx.inputConnected[1]) {
            // True thru-zero linear FM: frequency can smoothly pass through 0 Hz and reverse phase!
            hz += (ctx.inputs[1][i] / AUDIO_NOMINAL_V) * fmDepth * hz * 3.5f;
        }
        hz = std::clamp(hz, -ctx.sampleRate * 0.42f, ctx.sampleRate * 0.42f);
        phase_ += hz * ctx.invSampleRate;
        phase_ -= std::floor(phase_);

        const float sinV = std::sin(phase_ * TWO_PI_F);
        const float sawV = 2.0f * phase_ - 1.0f;
        const float plsV = (phase_ < 0.5f) ? 1.0f : -1.0f;
        const float mainV = (shape == 0) ? sinV : (shape == 1 ? sawV : plsV);

        ctx.outputs[0][i] = mainV * AUDIO_NOMINAL_V;
        ctx.outputs[1][i] = sinV  * AUDIO_NOMINAL_V;
        ctx.outputs[2][i] = plsV  * AUDIO_NOMINAL_V;
    }
}

// ============================================================================
// 12. VCF·2 — 24dB Saturating Ladder Filter + 4-Stage Resonant Phaser
// ============================================================================
VcfLadderPhaser::VcfLadderPhaser(int32_t id)
    : Module(id, ModuleType::VCF_LADDER, /*in*/3, /*out*/1, /*params*/5) {
    setParam(0, 0.52f); // CUTOFF
    setParam(1, 0.55f); // RES
    setParam(2, 0.60f); // CV_AMT
    setParam(3, 0.0f);  // MODE (0=LADDER24, 1=PHASER)
    setParam(4, 0.40f); // DRIVE
    reset(48000.0f);
}

void VcfLadderPhaser::reset(float /*sampleRate*/) noexcept {
    for (int i = 0; i < 4; ++i) s_[i] = ap_[i] = 0.0f;
    phFb_ = 0.0f;
    cutSm_.reset(getParam(0));
    resSm_.reset(getParam(1));
}

void VcfLadderPhaser::process(const ProcessContext& ctx) noexcept {
    const float cutBase = cutSm_.step(std::clamp(getParam(0), 0.0f, 1.0f));
    const float resBase = resSm_.step(std::clamp(getParam(1), 0.0f, 1.0f));
    const float cvAmt   = getParam(2);
    const bool phaser   = getParam(3) >= 0.5f;
    const float drive   = 1.0f + std::clamp(getParam(4), 0.0f, 1.0f) * 2.5f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        float oct = cutBase * 9.0f + (ctx.inputConnected[1] ? ctx.inputs[1][i] * cvAmt * 0.55f : 0.0f);
        const float hz = std::clamp(28.0f * std::exp2(std::clamp(oct, -1.0f, 9.5f)), 20.0f, ctx.sampleRate * 0.38f);
        const float res = std::clamp(resBase + (ctx.inputConnected[2] ? ctx.inputs[2][i] * 0.1f : 0.0f), 0.0f, 0.96f);
        const float x = ctx.inputConnected[0] ? (ctx.inputs[0][i] / AUDIO_NOMINAL_V) : 0.0f;

        if (!phaser) {
            // 4-pole nonlinear transistor ladder (2x oversampled for crisp high-Q stability)
            const float fc = std::clamp(hz * (ctx.invSampleRate * 0.5f), 0.0005f, 0.32f);
            const float f = std::min(0.85f, TWO_PI_F * fc);
            const float fb = res * 3.85f;
            float out = 0.0f;
            for (int os = 0; os < 2; ++os) {
                float u = fastTanh((x * drive) - fb * s_[3]);
                s_[0] += f * (fastTanh(u)     - fastTanh(s_[0]));
                s_[1] += f * (fastTanh(s_[0]) - fastTanh(s_[1]));
                s_[2] += f * (fastTanh(s_[1]) - fastTanh(s_[2]));
                s_[3] += f * (fastTanh(s_[2]) - fastTanh(s_[3]));
                out = s_[3];
            }
            ctx.outputs[0][i] = out * AUDIO_NOMINAL_V * 1.15f;
        } else {
            // 4-stage resonant analog phaser
            const float w = std::tan(PI_F * std::min(hz, ctx.sampleRate * 0.25f) * ctx.invSampleRate);
            const float a = (1.0f - w) / (1.0f + w);
            float y = fastTanh(x * drive + phFb_ * res * 0.82f);
            for (int st = 0; st < 4; ++st) {
                const float ny = a * y + ap_[st];
                ap_[st] = y - a * ny;
                y = ny;
            }
            phFb_ = y;
            ctx.outputs[0][i] = (0.5f * x + 0.5f * y) * AUDIO_NOMINAL_V;
        }
    }
}

// ============================================================================
// 13. ENV·2 — Classic ADSR Envelope
// ============================================================================
EnvAdsr::EnvAdsr(int32_t id)
    : Module(id, ModuleType::ENV_ADSR, /*in*/2, /*out*/2, /*params*/4) {
    setParam(0, 0.05f); // A
    setParam(1, 0.35f); // D
    setParam(2, 0.55f); // S
    setParam(3, 0.42f); // R
    reset(48000.0f);
}

void EnvAdsr::reset(float /*sampleRate*/) noexcept {
    stage_ = Stage::IDLE;
    level_ = 0.0f;
    gate_.reset();
    retrig_.reset();
}

void EnvAdsr::process(const ProcessContext& ctx) noexcept {
    const float aSec = 0.0015f * std::exp2(std::clamp(getParam(0), 0.0f, 1.0f) * 10.5f);
    const float dSec = 0.0040f * std::exp2(std::clamp(getParam(1), 0.0f, 1.0f) * 10.5f);
    const float sus  = std::clamp(getParam(2), 0.0f, 1.0f);
    const float rSec = 0.0040f * std::exp2(std::clamp(getParam(3), 0.0f, 1.0f) * 11.0f);

    const float aCoeff = 1.0f - std::exp(-ctx.invSampleRate / aSec);
    const float dCoeff = 1.0f - std::exp(-ctx.invSampleRate / dSec);
    const float rCoeff = 1.0f - std::exp(-ctx.invSampleRate / rSec);

    for (int i = 0; i < ctx.blockSize; ++i) {
        const bool gRose = ctx.inputConnected[0] && gate_.process(ctx.inputs[0][i]);
        const bool rRose = ctx.inputConnected[1] && retrig_.process(ctx.inputs[1][i]);
        if (gRose || rRose) stage_ = Stage::ATTACK;
        else if (!gate_.high && stage_ != Stage::IDLE) stage_ = Stage::RELEASE;

        switch (stage_) {
            case Stage::ATTACK:
                level_ += (1.05f - level_) * aCoeff;
                if (level_ >= 1.0f) { level_ = 1.0f; stage_ = Stage::DECAY; }
                break;
            case Stage::DECAY:
                level_ += (sus - level_) * dCoeff;
                if (std::fabs(level_ - sus) < 0.002f) { level_ = sus; stage_ = Stage::SUSTAIN; }
                break;
            case Stage::SUSTAIN:
                level_ += (sus - level_) * 0.01f;
                break;
            case Stage::RELEASE:
                level_ += (0.0f - level_) * rCoeff;
                if (level_ < 0.0005f) { level_ = 0.0f; stage_ = Stage::IDLE; }
                break;
            case Stage::IDLE:
                level_ = 0.0f;
                break;
        }
        ctx.outputs[0][i] = level_ * 10.0f;
        ctx.outputs[1][i] = (1.0f - level_) * 10.0f;
    }
}

void EnvAdsr::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = level_;
    aux[1] = static_cast<float>(stage_);
}

// ============================================================================
// 14. FOLD·1 — Multi-Stage Wavefolder + 4-Quadrant Ring Modulator
// ============================================================================
FoldRing::FoldRing(int32_t id)
    : Module(id, ModuleType::FOLD_RING, /*in*/3, /*out*/2, /*params*/3) {
    setParam(0, 0.55f); // FOLDS
    setParam(1, 0.50f); // SYMM
    setParam(2, 0.50f); // RING_MIX
    reset(48000.0f);
}

void FoldRing::reset(float /*sampleRate*/) noexcept {
    foldSm_.reset(getParam(0));
    symSm_.reset(getParam(1));
    ringSm_.reset(getParam(2));
}

void FoldRing::process(const ProcessContext& ctx) noexcept {
    const float folds = foldSm_.step(std::clamp(getParam(0), 0.0f, 1.0f));
    const float sym   = (symSm_.step(std::clamp(getParam(1), 0.0f, 1.0f)) - 0.5f) * 1.4f;
    const float rMix  = ringSm_.step(std::clamp(getParam(2), 0.0f, 1.0f));

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float a = ctx.inputConnected[0] ? (ctx.inputs[0][i] / AUDIO_NOMINAL_V) : 0.0f;
        const float b = ctx.inputConnected[1] ? (ctx.inputs[1][i] / AUDIO_NOMINAL_V) : 0.0f;
        const float f = std::clamp(folds + (ctx.inputConnected[2] ? ctx.inputs[2][i] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float gain = 1.0f + f * 6.0f;
        const float folded = std::sin((a + sym) * gain * 1.5707963f);
        const float ring = fastTanh(a * b * 1.6f);

        ctx.outputs[0][i] = folded * AUDIO_NOMINAL_V;
        ctx.outputs[1][i] = (folded * (1.0f - rMix) + ring * rMix) * AUDIO_NOMINAL_V;
    }
}

// ============================================================================
// 15. REV·1 — Stereo Spring / Space Reverb (4-Line Modulated Hadamard FDN)
// ============================================================================
ReverbSpringSpace::ReverbSpringSpace(int32_t id)
    : Module(id, ModuleType::REV_SPRING, /*in*/3, /*out*/2, /*params*/4) {
    for (int i = 0; i < 4; ++i) lines_[i].assign(LENS[i], 0.0f);
    setParam(0, 0.58f); // DECAY
    setParam(1, 0.45f); // DAMP
    setParam(2, 0.35f); // MIX
    setParam(3, 0.0f);  // MODE (0=SPRING, 1=SPACE)
    reset(48000.0f);
}

void ReverbSpringSpace::reset(float /*sampleRate*/) noexcept {
    for (int i = 0; i < 4; ++i) {
        std::fill(lines_[i].begin(), lines_[i].end(), 0.0f);
        idx_[i] = 0;
        damp_[i] = 0.0f;
    }
    std::fill(std::begin(apBuf_), std::end(apBuf_), 0.0f);
    apIdx_ = 0;
    mixSm_.reset(getParam(2));
    decaySm_.reset(getParam(0));
}

void ReverbSpringSpace::process(const ProcessContext& ctx) noexcept {
    const float decay = 0.45f + decaySm_.step(std::clamp(getParam(0), 0.0f, 1.0f)) * 0.47f;
    const float damp  = 0.15f + (1.0f - std::clamp(getParam(1), 0.0f, 1.0f)) * 0.72f;
    const float mixB  = mixSm_.step(std::clamp(getParam(2), 0.0f, 1.0f));
    const bool space  = getParam(3) >= 0.5f;

    const float* inL = ctx.inputs[0];
    const float* inR = ctx.inputConnected[1] ? ctx.inputs[1] : ctx.inputs[0];

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float dryL = ctx.inputConnected[0] ? inL[i] : 0.0f;
        const float dryR = (ctx.inputConnected[1] || ctx.inputConnected[0]) ? inR[i] : 0.0f;
        float mono = 0.5f * (dryL + dryR);

        // Spring chirp allpass diffuser at input
        const float apD = apBuf_[apIdx_];
        const float apG = space ? 0.5f : 0.72f;
        const float apIn = mono + apD * apG;
        apBuf_[apIdx_] = apIn;
        apIdx_ = (apIdx_ + 1) & 255;
        const float diff = apD - apIn * apG;

        float d[4];
        for (int k = 0; k < 4; ++k) {
            const float raw = lines_[k][idx_[k]];
            damp_[k] += (raw - damp_[k]) * damp;
            d[k] = damp_[k];
        }

        // 4x4 Hadamard orthogonal mixing matrix (energy-preserving!)
        const float s0 = 0.5f * (d[0] + d[1] + d[2] + d[3]);
        const float s1 = 0.5f * (d[0] - d[1] + d[2] - d[3]);
        const float s2 = 0.5f * (d[0] + d[1] - d[2] - d[3]);
        const float s3 = 0.5f * (d[0] - d[1] - d[2] + d[3]);

        const float fb = space ? decay : (decay * 0.90f);
        lines_[0][idx_[0]] = fastTanh((diff * 0.45f + s0 * fb) / 7.5f) * 7.5f;
        lines_[1][idx_[1]] = fastTanh((dryL * 0.35f + s1 * fb) / 7.5f) * 7.5f;
        lines_[2][idx_[2]] = fastTanh((dryR * 0.35f + s2 * fb) / 7.5f) * 7.5f;
        lines_[3][idx_[3]] = fastTanh((-diff * 0.40f + s3 * fb) / 7.5f) * 7.5f;

        for (int k = 0; k < 4; ++k) {
            if (++idx_[k] >= LENS[k]) idx_[k] = 0;
        }

        const float wetL = 0.5f * (d[0] + d[1] - d[2]);
        const float wetR = 0.5f * (d[0] - d[1] + d[3]);
        const float mix = std::clamp(mixB + (ctx.inputConnected[2] ? ctx.inputs[2][i] * 0.1f : 0.0f), 0.0f, 1.0f);

        ctx.outputs[0][i] = dryL * (1.0f - mix * 0.5f) + wetL * mix;
        ctx.outputs[1][i] = dryR * (1.0f - mix * 0.5f) + wetR * mix;
    }
}

// ============================================================================
// 16. CLK·D — Clock Divider + Gate Logic + Bernoulli Probability Gate
// ============================================================================
ClockLogic::ClockLogic(int32_t id)
    : Module(id, ModuleType::CLK_LOGIC, /*in*/3, /*out*/6, /*params*/3) {
    setParam(0, 0.45f); // BPM
    setParam(1, 0.50f); // PROB
    setParam(2, 0.0f);  // LOGIC (0=AND, 1=XOR)
    reset(48000.0f);
}

void ClockLogic::reset(float /*sampleRate*/) noexcept {
    count_ = 0;
    phase_ = 0.0f;
    chanceSide_ = false;
    clk_.reset(); inB_.reset(); rst_.reset();
}

void ClockLogic::process(const ProcessContext& ctx) noexcept {
    const float bpm = 40.0f + std::clamp(getParam(0), 0.0f, 1.0f) * 180.0f;
    const float hz  = (bpm / 60.0f) * 4.0f; // 16th clock
    const float prob = std::clamp(getParam(1), 0.0f, 1.0f);
    const bool xorMode = getParam(2) >= 0.5f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        if (ctx.inputConnected[2] && rst_.process(ctx.inputs[2][i])) {
            count_ = 0;
            phase_ = 0.0f;
        }
        bool rising = false;
        bool clkHigh = false;
        if (ctx.inputConnected[0]) {
            rising = clk_.process(ctx.inputs[0][i]);
            clkHigh = clk_.high;
        } else {
            phase_ += hz * ctx.invSampleRate;
            if (phase_ >= 1.0f) { phase_ -= 1.0f; rising = true; }
            clkHigh = (phase_ < 0.45f);
        }
        if (rising) {
            ++count_;
            rng_ = rng_ * 1664525u + 1013904223u;
            const float u = static_cast<float>(rng_ >> 8) * (1.0f / 16777216.0f);
            chanceSide_ = (u < prob);
        }
        const bool bHigh = ctx.inputConnected[1] ? (inB_.process(ctx.inputs[1][i]), inB_.high) : ((count_ & 1u) != 0u);
        const bool logicHigh = xorMode ? (clkHigh != bHigh) : (clkHigh && bHigh);

        ctx.outputs[0][i] = ((count_ & 1u) == 0u && clkHigh) ? GATE_HIGH_V : 0.0f;
        ctx.outputs[1][i] = ((count_ & 3u) == 0u && clkHigh) ? GATE_HIGH_V : 0.0f;
        ctx.outputs[2][i] = ((count_ & 7u) == 0u && clkHigh) ? GATE_HIGH_V : 0.0f;
        ctx.outputs[3][i] = logicHigh ? GATE_HIGH_V : 0.0f;
        ctx.outputs[4][i] = (clkHigh &&  chanceSide_) ? GATE_HIGH_V : 0.0f;
        ctx.outputs[5][i] = (clkHigh && !chanceSide_) ? GATE_HIGH_V : 0.0f;
    }
}

void ClockLogic::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = static_cast<float>(count_ & 7u);
    aux[1] = chanceSide_ ? 1.0f : 0.0f;
}

// ============================================================================
// 17. UTIL·1 — Dual Attenuverter + DC Offset + 1->3 Buffered Mult
// ============================================================================
UtilAttenMult::UtilAttenMult(int32_t id)
    : Module(id, ModuleType::UTIL_ATTEN, /*in*/3, /*out*/5, /*params*/4) {
    setParam(0, 0.75f); // ATTEN_A (+0.5)
    setParam(1, 0.50f); // OFFS_A (0V)
    setParam(2, 0.25f); // ATTEN_B (-0.5)
    setParam(3, 0.50f); // OFFS_B (0V)
}

void UtilAttenMult::process(const ProcessContext& ctx) noexcept {
    const float aA = (getParam(0) - 0.5f) * 2.0f;
    const float oA = (getParam(1) - 0.5f) * 10.0f;
    const float aB = (getParam(2) - 0.5f) * 2.0f;
    const float oB = (getParam(3) - 0.5f) * 10.0f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float outA = (ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f) * aA + oA;
        const float outB = (ctx.inputConnected[1] ? ctx.inputs[1][i] : 0.0f) * aB + oB;
        const float mult = ctx.inputConnected[2] ? ctx.inputs[2][i] : outA; // normals to OUT_A!
        ctx.outputs[0][i] = outA;
        ctx.outputs[1][i] = outB;
        ctx.outputs[2][i] = mult;
        ctx.outputs[3][i] = mult;
        ctx.outputs[4][i] = mult;
        lastOutA_ = outA;
    }
}

void UtilAttenMult::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = lastOutA_;
}

// ============================================================================
// 18. A-151 — Doepfer Sequential Switch (4-step)
// ============================================================================
DoepferA151::DoepferA151(int32_t id)
    : Module(id, ModuleType::A151_SWITCH, /*in*/7, /*out*/5, /*params*/1) {
    setParam(0, 2.0f); // 0=2 steps, 1=3 steps, 2=4 steps
}

void DoepferA151::reset(float /*sampleRate*/) noexcept {
    step_ = 0;
    clk_.reset(); rst_.reset();
}

void DoepferA151::process(const ProcessContext& ctx) noexcept {
    const int numSteps = 2 + std::clamp(static_cast<int>(std::lround(getParam(0))), 0, 2);
    for (int i = 0; i < ctx.blockSize; ++i) {
        if (ctx.inputConnected[1] && rst_.process(ctx.inputs[1][i])) step_ = 0;
        if (ctx.inputConnected[0] && clk_.process(ctx.inputs[0][i])) step_ = (step_ + 1) % numSteps;

        // 4->1 mux into COM_OUT (from CH1..CH4 inputs)
        const int srcPort = 3 + step_;
        ctx.outputs[0][i] = ctx.inputConnected[srcPort] ? ctx.inputs[srcPort][i] : 0.0f;

        // 1->4 demux from COM_IN into CH1..CH4 outputs
        const float comIn = ctx.inputConnected[2] ? ctx.inputs[2][i] : 0.0f;
        for (int ch = 0; ch < 4; ++ch) {
            ctx.outputs[1 + ch][i] = (ch == step_) ? comIn : 0.0f;
        }
    }
}

void DoepferA151::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = static_cast<float>(step_);
}

// ============================================================================
// 19. A-156 — Doepfer Dual 1V/Oct Scale Quantizer
// ============================================================================
DoepferA156::DoepferA156(int32_t id)
    : Module(id, ModuleType::A156_QUANT, /*in*/3, /*out*/3, /*params*/3) {
    setParam(0, 3.0f); // PENT_MIN default (super musical!)
    setParam(1, 0.0f); // ROOT C
    setParam(2, 0.5f); // OCT_SHIFT 0
}

void DoepferA156::reset(float /*sampleRate*/) noexcept {
    lastQ1_ = 0.0f;
    trigSamples_ = 0;
    trig1_.reset();
}

float DoepferA156::quantizeVolt(float v, int scaleIdx, int rootSemi, float octShift) const noexcept {
    static constexpr uint16_t MASKS[16] = {
        0x0FFFu, // 0  Chromatic (0..11)
        0x0AB5u, // 1  Major (0,2,4,5,7,9,11)
        0x05ADu, // 2  Natural Minor (0,2,3,5,7,8,10)
        0x04A9u, // 3  Minor Pentatonic (0,3,5,7,10)
        0x06ADu, // 4  Dorian (0,2,3,5,7,9,10)
        0x0295u, // 5  Major Pentatonic (0,2,4,7,9)
        0x05ABu, // 6  Phrygian (0,1,3,5,7,8,10)
        0x0AD5u, // 7  Lydian (0,2,4,6,7,9,11)
        0x06B5u, // 8  Mixolydian (0,2,4,5,7,9,10)
        0x09ADu, // 9  Harmonic Minor (0,2,3,5,7,8,11)
        0x0AADu, // 10 Melodic Minor (0,2,3,5,7,9,11)
        0x04E9u, // 11 Blues (0,3,5,6,7,10)
        0x0555u, // 12 Whole Tone (0,2,4,6,8,10)
        0x018Du, // 13 Hirajoshi (0,2,3,7,8)
        0x04A3u, // 14 In Sen (0,1,5,7,10)
        0x0B6Du, // 15 Diminished / Octatonic (0,2,3,5,6,8,9,11)
    };
    const uint16_t mask = MASKS[std::clamp(scaleIdx, 0, 15)];
    const float totalSemi = v * 12.0f - static_cast<float>(rootSemi);
    int base = static_cast<int>(std::lround(totalSemi));
    int best = base;
    int bestDist = 99;
    for (int d = -6; d <= 6; ++d) {
        const int cand = base + d;
        const int pc = ((cand % 12) + 12) % 12;
        if ((mask & (1u << pc)) != 0u) {
            if (std::abs(d) < bestDist) { bestDist = std::abs(d); best = cand; }
        }
    }
    return (static_cast<float>(best + rootSemi) / 12.0f) + octShift;
}

void DoepferA156::process(const ProcessContext& ctx) noexcept {
    const int scale = std::clamp(static_cast<int>(std::lround(getParam(0))), 0, 15);
    const int root  = std::clamp(static_cast<int>(std::lround(getParam(1))), 0, 11);
    const float oct = std::round((getParam(2) - 0.5f) * 4.0f);

    for (int i = 0; i < ctx.blockSize; ++i) {
        const bool sampleNow = !ctx.inputConnected[1] || trig1_.process(ctx.inputs[1][i]);
        if (sampleNow) {
            const float q1 = quantizeVolt(ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f, scale, root, oct);
            if (std::fabs(q1 - lastQ1_) > 0.01f) {
                lastQ1_ = q1;
                trigSamples_ = static_cast<int>(ctx.sampleRate * 0.006f);
            }
        }
        const float q2 = quantizeVolt(ctx.inputConnected[2] ? ctx.inputs[2][i] : 0.0f, scale, root, oct);
        ctx.outputs[0][i] = lastQ1_;
        ctx.outputs[1][i] = (trigSamples_ > 0) ? (--trigSamples_, GATE_HIGH_V) : 0.0f;
        ctx.outputs[2][i] = q2;
    }
}

void DoepferA156::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = lastQ1_;
}

// ============================================================================
// 20. A-170 — Doepfer Dual Slew Limiter
// ============================================================================
DoepferA170::DoepferA170(int32_t id)
    : Module(id, ModuleType::A170_SLEW, /*in*/2, /*out*/2, /*params*/3) {
    setParam(0, 0.30f); // TIME_1 (symmetric)
    setParam(1, 0.25f); // RISE_2
    setParam(2, 0.55f); // FALL_2
}

void DoepferA170::reset(float /*sampleRate*/) noexcept {
    val1_ = val2_ = 0.0f;
}

void DoepferA170::process(const ProcessContext& ctx) noexcept {
    const float t1 = 0.001f + std::pow(std::clamp(getParam(0), 0.0f, 1.0f), 2.5f) * 0.8f;
    const float r2 = 0.001f + std::pow(std::clamp(getParam(1), 0.0f, 1.0f), 2.5f) * 0.8f;
    const float f2 = 0.001f + std::pow(std::clamp(getParam(2), 0.0f, 1.0f), 2.5f) * 0.8f;

    const float c1 = 1.0f - std::exp(-ctx.invSampleRate / t1);
    const float cr = 1.0f - std::exp(-ctx.invSampleRate / r2);
    const float cf = 1.0f - std::exp(-ctx.invSampleRate / f2);

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float in1 = ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f;
        const float in2 = ctx.inputConnected[1] ? ctx.inputs[1][i] : 0.0f;
        val1_ += (in1 - val1_) * c1;
        val2_ += (in2 - val2_) * (in2 >= val2_ ? cr : cf);
        ctx.outputs[0][i] = val1_;
        ctx.outputs[1][i] = val2_;
    }
}

} // namespace patchcart
