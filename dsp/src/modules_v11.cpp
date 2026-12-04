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

inline int quantizeSemi16v11(int semi, int scaleIdx) noexcept {
    static constexpr uint16_t MASKS[16] = {
        0x0FFFu, 0x0AB5u, 0x05ADu, 0x04A9u, 0x06ADu, 0x0295u, 0x05ABu, 0x0AD5u,
        0x06B5u, 0x09ADu, 0x0AADu, 0x04E9u, 0x0555u, 0x018Du, 0x04A3u, 0x0B6Du,
    };
    const uint16_t mask = MASKS[std::clamp(scaleIdx, 0, 15)];
    const int oct = (semi >= 0) ? (semi / 12) : ((semi - 11) / 12);
    const int note = semi - oct * 12;
    int best = note;
    int bestDist = 99;
    for (int d = 0; d < 12; ++d) {
        if ((mask & (1u << d)) != 0u) {
            const int dist = std::abs(d - note);
            if (dist < bestDist) {
                bestDist = dist;
                best = d;
            }
        }
    }
    return oct * 12 + best;
}

} // namespace

// ============================================================================
// 108. MRPH·4 — 4-Corner Vector Scene Morph Pad
// ============================================================================
CvMrph4::CvMrph4(int32_t id)
    : Module(id, ModuleType::CV_MRPH4, /*in*/4, /*out*/4, /*params*/22) {
    setParam(0, 0.50f); // X
    setParam(1, 0.50f); // Y
    setParam(2, 0.20f); // SLEW
    setParam(3, 0.0f);  // RANGE (0=0..5V, 1=±5V, 2=0..10V)
    setParam(4, 0.0f);  // EDIT_CORNER (0=NW, 1=NE, 2=SW, 3=SE)
    setParam(5, 0.0f);  // RAND button
    // 4 musical contrasting corner snapshots (NW, NE, SW, SE)
    static constexpr float kDef[16] = {
        0.15f, 0.85f, 0.25f, 0.60f, // NW (dark / wide)
        0.85f, 0.75f, 0.90f, 0.30f, // NE (bright / intense)
        0.25f, 0.20f, 0.80f, 0.90f, // SW (sub / deep)
        0.92f, 0.35f, 0.15f, 0.78f, // SE (snappy / wild)
    };
    for (int i = 0; i < 16; ++i) setParam(6 + i, kDef[i]);
    reset(48000.0f);
}

void CvMrph4::reset(float /*sampleRate*/) noexcept {
    rndTrig_.reset();
    for (int i = 0; i < 4; ++i) curNorm_[i] = 0.5f;
    prevRandP_ = getParam(5);
    rng_ = 0xAA800004u ^ static_cast<uint32_t>(id_ * 919);
}

void CvMrph4::process(const ProcessContext& ctx) noexcept {
    const float xBase   = std::clamp(getParam(0), 0.0f, 1.0f);
    const float yBase   = std::clamp(getParam(1), 0.0f, 1.0f);
    const float slewB   = std::clamp(getParam(2), 0.0f, 1.0f);
    const int rangeMode = std::clamp(static_cast<int>(std::lround(getParam(3))), 0, 2);
    const int editCorn  = std::clamp(static_cast<int>(std::lround(getParam(4))), 0, 3);
    const float randP   = getParam(5);

    if (std::fabs(randP - prevRandP_) > 0.25f) {
        prevRandP_ = randP;
        for (int c = 0; c < 4; ++c) {
            setParam(6 + editCorn * 4 + c, rand01(rng_));
        }
    }

    float corners[4][4];
    for (int k = 0; k < 4; ++k) {
        for (int c = 0; c < 4; ++c) {
            corners[k][c] = std::clamp(getParam(6 + k * 4 + c), 0.0f, 1.0f);
        }
    }

    const float* inX    = ctx.inputs[0];
    const float* inY    = ctx.inputs[1];
    const float* inRnd  = ctx.inputs[2];
    const float* inSlew = ctx.inputs[3];

    for (int i = 0; i < ctx.blockSize; ++i) {
        if (ctx.inputConnected[2] && rndTrig_.process(inRnd[i])) {
            for (int k = 0; k < 4; ++k) {
                for (int c = 0; c < 4; ++c) {
                    const float rv = rand01(rng_);
                    corners[k][c] = rv;
                    setParam(6 + k * 4 + c, rv);
                }
            }
        }

        const float x = std::clamp(xBase + (ctx.inputConnected[0] ? inX[i] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float y = std::clamp(yBase + (ctx.inputConnected[1] ? inY[i] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float sl = std::clamp(slewB + (ctx.inputConnected[3] ? inSlew[i] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float tau = 0.002f + sl * sl * 0.35f;
        const float coeff = 1.0f - std::exp(-ctx.invSampleRate / tau);

        const float wNW = (1.0f - x) * (1.0f - y);
        const float wNE = x * (1.0f - y);
        const float wSW = (1.0f - x) * y;
        const float wSE = x * y;

        for (int c = 0; c < 4; ++c) {
            const float target = corners[0][c] * wNW + corners[1][c] * wNE + corners[2][c] * wSW + corners[3][c] * wSE;
            curNorm_[c] += (target - curNorm_[c]) * coeff;
            const float vOut = (rangeMode == 0) ? (curNorm_[c] * 5.0f)
                             : (rangeMode == 1) ? ((curNorm_[c] - 0.5f) * 10.0f)
                             : (curNorm_[c] * 10.0f);
            ctx.outputs[c][i] = sanitizeVolt(vOut);
        }
    }
}

// ============================================================================
// 109. PROB·4 — 4-Lane CV + Gate Probability & Scene Sequencer
// ============================================================================
SeqProb4::SeqProb4(int32_t id)
    : Module(id, ModuleType::SEQ_PROB4, /*in*/4, /*out*/8, /*params*/48) {
    setParam(0, 0.44f); // BPM
    setParam(1, 1.0f);  // RUN
    setParam(2, 0.0f);  // SCENE (0..3 -> S1..S4)
    setParam(3, 3.0f);  // SCALE (Minor Pentatonic)
    setParam(4, 0.0f);  // EDIT_LANE (0..3)
    setParam(5, 8.0f);  // LEN (1..8)
    for (int l = 0; l < 4; ++l) {
        setParam(6 + l,  0.15f + 0.08f * static_cast<float>(l)); // RATCH 1..4
        setParam(10 + l, 0.10f * static_cast<float>(l));         // GLIDE 1..4
    }
    setParam(14, 0.0f); // MUTE_MASK (bit 0..3)
    setParam(15, 0.0f); // REROLL button

    // 4 musical starter lanes (8 steps each: probability + CV height)
    static constexpr float kLanes[4][8] = {
        { 0.95f, 0.25f, 0.70f, 0.15f, 0.90f, 0.35f, 0.65f, 0.45f }, // Lane 1
        { 0.20f, 0.85f, 0.40f, 0.75f, 0.15f, 0.90f, 0.50f, 0.80f }, // Lane 2
        { 0.80f, 0.50f, 0.30f, 0.90f, 0.60f, 0.25f, 0.85f, 0.40f }, // Lane 3
        { 0.60f, 0.00f, 0.85f, 0.55f, 0.00f, 0.75f, 0.35f, 0.95f }, // Lane 4
    };
    for (int l = 0; l < 4; ++l) {
        for (int s = 0; s < 8; ++s) {
            setParam(16 + l * 8 + s, kLanes[l][s]);
        }
    }
    reset(48000.0f);
}

void SeqProb4::reset(float sampleRate) noexcept {
    clkTrig_.reset();
    rstTrig_.reset();
    clkPhase_ = 0.0f;
    samplesSinceClk_ = static_cast<int>(sampleRate * 0.125f);
    estStepSamples_  = static_cast<int>(sampleRate * 0.125f);
    curStep_ = 0;
    gateMask_ = 0;
    lastScene_ = 0;
    lastMuteMask_ = 0;
    for (int l = 0; l < 4; ++l) {
        gateCnt_[l] = 0;
        ratchRem_[l] = 0;
        ratchPeriod_[l] = 2000;
        ratchTimer_[l] = 0;
        targetCv_[l] = curCv_[l] = 0.0f;
    }
    prevRerollP_ = getParam(15);
    rng_ = 0x980B0004u ^ static_cast<uint32_t>(id_ * 1103);
}

void SeqProb4::process(const ProcessContext& ctx) noexcept {
    const float bpm    = 50.0f + std::clamp(getParam(0), 0.0f, 1.0f) * 180.0f;
    const bool running = getParam(1) >= 0.5f;
    const int baseScn  = std::clamp(static_cast<int>(std::lround(getParam(2))), 0, 3);
    const int scale    = std::clamp(static_cast<int>(std::lround(getParam(3))), 0, 15);
    const int len      = std::clamp(static_cast<int>(std::lround(getParam(5))), 1, 8);
    const int muteMask = std::clamp(static_cast<int>(std::lround(getParam(14))), 0, 15);
    const float reroll = getParam(15);
    lastMuteMask_ = muteMask;

    if (std::fabs(reroll - prevRerollP_) > 0.25f) {
        prevRerollP_ = reroll;
        for (int p = 16; p < 48; ++p) {
            setParam(p, (rand01(rng_) < 0.25f) ? 0.0f : (0.25f + rand01(rng_) * 0.75f));
        }
    }

    float ratchP[4], glideCoeff[4];
    for (int l = 0; l < 4; ++l) {
        ratchP[l] = std::clamp(getParam(6 + l), 0.0f, 1.0f);
        const float g = std::clamp(getParam(10 + l), 0.0f, 1.0f);
        glideCoeff[l] = (g < 0.02f) ? 1.0f : (1.0f - std::exp(-ctx.invSampleRate / (0.004f + g * g * 0.16f)));
    }

    const float stepHz = (bpm / 60.0f) * 4.0f;
    const float dtInt = stepHz * ctx.invSampleRate;
    const int trigSamps = std::max(1, static_cast<int>(ctx.sampleRate * 0.005f));

    const bool extClk = ctx.inputConnected[0];
    const float* inClk   = ctx.inputs[0];
    const float* inRst   = ctx.inputs[1];
    const float* inScene = ctx.inputs[2];
    const float* inProb  = ctx.inputs[3];

    for (int i = 0; i < ctx.blockSize; ++i) {
        samplesSinceClk_ = std::min(samplesSinceClk_ + 1, static_cast<int>(ctx.sampleRate * 2.0f));
        if (ctx.inputConnected[1] && rstTrig_.process(inRst[i])) {
            curStep_ = 0;
            clkPhase_ = 0.0f;
        }

        bool tick = false;
        if (extClk) {
            if (clkTrig_.process(inClk[i])) {
                tick = true;
                estStepSamples_ = std::clamp(samplesSinceClk_, 480, static_cast<int>(ctx.sampleRate * 1.5f));
                samplesSinceClk_ = 0;
            }
        } else if (running) {
            clkPhase_ += dtInt;
            if (clkPhase_ >= 1.0f) {
                clkPhase_ -= 1.0f;
                tick = true;
                estStepSamples_ = std::max(480, static_cast<int>(ctx.sampleRate / stepHz));
                samplesSinceClk_ = 0;
            }
        }

        const int scn = std::clamp(baseScn + (ctx.inputConnected[2] ? static_cast<int>(std::lround(inScene[i] * 0.6f)) : 0), 0, 3);
        lastScene_ = scn;
        const float probBias = ctx.inputConnected[3] ? (inProb[i] * 0.12f) : 0.0f;

        if (tick) {
            // 4 instant performance scenes transform the 4x8 matrix musically:
            // S1=Original, S2=Sparse/Half-prob, S3=Rotated+Accent, S4=Dense/Double-Ratchet!
            for (int l = 0; l < 4; ++l) {
                if ((muteMask & (1 << l)) != 0) continue;
                const int effStep = (scn == 2) ? ((curStep_ + l + 2) % len) : (curStep_ % len);
                float baseP = std::clamp(getParam(16 + l * 8 + effStep), 0.0f, 1.0f);
                if (baseP <= 0.01f) continue;

                float fireP = baseP + probBias;
                if (scn == 1) fireP *= 0.55f;
                else if (scn == 3) fireP = std::min(1.0f, fireP + 0.25f);
                fireP = std::clamp(fireP, 0.0f, 1.0f);

                if (rand01(rng_) < fireP) {
                    const int semiRaw = static_cast<int>(std::lround(baseP * 24.0f)) + (scn == 2 ? 7 : 0);
                    const int qSemi = quantizeSemi16v11(semiRaw, scale);
                    targetCv_[l] = static_cast<float>(qSemi) / 12.0f;

                    const float rChance = (scn == 3) ? std::min(1.0f, ratchP[l] * 1.8f + 0.15f) : ratchP[l];
                    if (rChance > 0.05f && rand01(rng_) < rChance) {
                        const int divs = (rChance > 0.65f) ? 4 : 2;
                        ratchPeriod_[l] = std::max(trigSamps * 2, estStepSamples_ / divs);
                        ratchTimer_[l] = ratchPeriod_[l];
                        ratchRem_[l] = divs - 1;
                        gateCnt_[l] = std::max(trigSamps, ratchPeriod_[l] / 2);
                    } else {
                        gateCnt_[l] = std::max(trigSamps, estStepSamples_ / 2);
                    }
                }
            }
            curStep_ = (curStep_ + 1) % len;
        }

        int gm = 0;
        for (int l = 0; l < 4; ++l) {
            if (ratchRem_[l] > 0 && --ratchTimer_[l] <= 0) {
                ratchRem_[l]--;
                ratchTimer_[l] = ratchPeriod_[l];
                gateCnt_[l] = std::max(trigSamps, ratchPeriod_[l] / 2);
            }
            curCv_[l] += (targetCv_[l] - curCv_[l]) * glideCoeff[l];
            const bool hi = (gateCnt_[l] > 0);
            if (gateCnt_[l] > 0) gateCnt_[l]--;
            if (hi) gm |= (1 << l);
            ctx.outputs[l][i]     = hi ? GATE_HIGH_V : 0.0f;
            ctx.outputs[4 + l][i] = sanitizeVolt(curCv_[l]);
        }
        gateMask_ = gm;
    }
}

// ============================================================================
// 110. OTA·2 — Dual 12/24 dB Vintage OTA Filter + Linked HPF
// ============================================================================
VcfOta2::VcfOta2(int32_t id)
    : Module(id, ModuleType::VCF_OTA2, /*in*/6, /*out*/2, /*params*/9) {
    setParam(0, 0.58f); // CUTOFF
    setParam(1, 0.38f); // RES (bass-compensated OTA resonance)
    setParam(2, 0.05f); // HPF (linked 6 dB/oct pre-HPF)
    setParam(3, 0.0f);  // SLOPE (0=24dB 4-pole, 1=12dB 2-pole)
    setParam(4, 0.0f);  // ROUTE (0=STEREO, 1=DUAL SPREAD, 2=SERIES 36dB)
    setParam(5, 0.60f); // CV AMT
    setParam(6, 0.50f); // KEY TRK
    setParam(7, 0.30f); // DRIVE
    setParam(8, 0.25f); // SPREAD
    reset(48000.0f);
}

void VcfOta2::reset(float /*sampleRate*/) noexcept {
    for (int ch = 0; ch < 2; ++ch) {
        hp_[ch] = hpPrev_[ch] = 0.0f;
        for (int st = 0; st < 4; ++st) s_[ch][st] = 0.0f;
    }
    cutSm_.reset(getParam(0));
    resSm_.reset(getParam(1));
    hpfSm_.reset(getParam(2));
}

void VcfOta2::process(const ProcessContext& ctx) noexcept {
    const float cutBase = cutSm_.step(getParam(0));
    const float resBase = resSm_.step(getParam(1));
    const float hpfBase = hpfSm_.step(getParam(2));
    const bool slope12  = getParam(3) >= 0.5f;
    const int route     = std::clamp(static_cast<int>(std::lround(getParam(4))), 0, 2);
    const float cvAmt   = std::clamp(getParam(5), 0.0f, 1.0f);
    const float keyTrk  = std::clamp(getParam(6), 0.0f, 1.0f);
    const float drive   = 1.0f + std::clamp(getParam(7), 0.0f, 1.0f) * 2.4f;
    const float spread  = (route == 1) ? (std::clamp(getParam(8), 0.0f, 1.0f) * 0.16f) : 0.0f;

    const float* inL   = ctx.inputs[0];
    const float* inR   = ctx.inputConnected[1] ? ctx.inputs[1] : ctx.inputs[0];
    const float* inCut = ctx.inputs[2];
    const float* inRes = ctx.inputs[3];
    const float* inHpf = ctx.inputs[4];
    const float* inVo  = ctx.inputs[5];

    float* outL = ctx.outputs[0];
    float* outR = ctx.outputs[1];

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float cutMod = (ctx.inputConnected[2] ? inCut[i] * 0.1f * cvAmt : 0.0f)
                           + (ctx.inputConnected[5] ? inVo[i] * 0.11f * keyTrk : 0.0f);
        const float res = std::clamp(resBase + (ctx.inputConnected[3] ? inRes[i] * 0.1f : 0.0f), 0.0f, 0.99f);
        const float hpfN = std::clamp(hpfBase + (ctx.inputConnected[4] ? inHpf[i] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float hpfHz = 18.0f * std::exp2(hpfN * 7.5f); // 18 .. 3250 Hz
        const float hpAlpha = 1.0f / (1.0f + TWO_PI_F * hpfHz * ctx.invSampleRate);

        float chOut[2];
        const float rawIn[2] = {
            ctx.inputConnected[0] ? (inL[i] / AUDIO_NOMINAL_V) : 0.0f,
            (ctx.inputConnected[0] || ctx.inputConnected[1]) ? (inR[i] / AUDIO_NOMINAL_V) : 0.0f,
        };

        for (int ch = 0; ch < 2; ++ch) {
            const float sigIn = (route == 2 && ch == 1) ? chOut[0] : rawIn[ch];
            // Linked warm 6 dB/oct pre-HPF
            hp_[ch] = hpAlpha * (hp_[ch] + sigIn - hpPrev_[ch]);
            hpPrev_[ch] = sigIn;
            const float xIn = (hpfN < 0.015f) ? sigIn : hp_[ch];

            const float cNorm = std::clamp(cutBase + cutMod + (ch == 0 ? -spread : spread), 0.0f, 1.0f);
            const float fc = std::clamp(26.0f * std::exp2(cNorm * 9.3f), 22.0f, ctx.sampleRate * 0.40f);
            const float g = std::clamp(std::tan(PI_F * fc * ctx.invSampleRate), 0.001f, 0.95f);
            const float G = g / (1.0f + g);

            // Vintage OTA feedback with gentle bass compensation (keeps low-end lush when resonance rises!)
            const float k = res * (slope12 ? 2.15f : 3.75f);
            const float fbTap = slope12 ? s_[ch][1] : s_[ch][3];
            const float u = fastTanh((xIn * (1.0f + res * 0.42f) - k * fbTap) * drive);

            // 4 cascaded saturating 1-pole OTA stages (TPT / trapezoidal)
            float v = u;
            for (int st = 0; st < 4; ++st) {
                const float vn = (v - s_[ch][st]) * G;
                const float yn = fastTanh(vn + s_[ch][st]);
                s_[ch][st] = yn + vn;
                v = yn;
            }
            chOut[ch] = slope12 ? s_[ch][1] : s_[ch][3];
        }

        if (route == 2) {
            outL[i] = sanitizeVolt(chOut[1] * AUDIO_NOMINAL_V);
            outR[i] = sanitizeVolt(chOut[1] * AUDIO_NOMINAL_V);
        } else {
            outL[i] = sanitizeVolt(chOut[0] * AUDIO_NOMINAL_V);
            outR[i] = sanitizeVolt(chOut[1] * AUDIO_NOMINAL_V);
        }
    }
}

// ============================================================================
// 111. CP3·3 — Overdriving 3-Ch Vintage Analog Mixer
// ============================================================================
ModCp3::ModCp3(int32_t id)
    : Module(id, ModuleType::MOD_CP3, /*in*/4, /*out*/2, /*params*/7) {
    setParam(0, 0.78f); // CH 1
    setParam(1, 0.78f); // CH 2
    setParam(2, 0.65f); // CH 3
    setParam(3, 0.55f); // DRIVE
    setParam(4, 0.15f); // FEED (internal phase-inverted feedback warmth)
    setParam(5, 0.55f); // TONE
    setParam(6, 0.0f);  // CLIP (0=ASYM CP3, 1=TUBE SOFT, 2=HARD)
    reset(48000.0f);
}

void ModCp3::reset(float /*sampleRate*/) noexcept {
    fbState_ = 0.0f;
    lpState_ = 0.0f;
    satPeak_ = 0.0f;
    drvSm_.reset(getParam(3));
}

void ModCp3::process(const ProcessContext& ctx) noexcept {
    const float g1 = std::clamp(getParam(0), 0.0f, 1.0f) * 1.45f;
    const float g2 = std::clamp(getParam(1), 0.0f, 1.0f) * 1.45f;
    const float g3 = std::clamp(getParam(2), 0.0f, 1.0f) * 1.45f;
    const float drvBase = drvSm_.step(getParam(3));
    const float feed    = std::clamp(getParam(4), 0.0f, 1.0f) * 0.45f;
    const float tone    = std::clamp(getParam(5), 0.0f, 1.0f);
    const int clipMode  = std::clamp(static_cast<int>(std::lround(getParam(6))), 0, 2);

    const float lpHz = 1200.0f * std::exp2(tone * 3.8f);
    const float lpCoeff = std::clamp(TWO_PI_F * lpHz * ctx.invSampleRate / (1.0f + TWO_PI_F * lpHz * ctx.invSampleRate), 0.02f, 0.98f);

    float pk = 0.0f;
    for (int i = 0; i < ctx.blockSize; ++i) {
        const float s1 = ctx.inputConnected[0] ? (ctx.inputs[0][i] / AUDIO_NOMINAL_V) * g1 : 0.0f;
        const float s2 = ctx.inputConnected[1] ? (ctx.inputs[1][i] / AUDIO_NOMINAL_V) * g2 : 0.0f;
        const float s3 = ctx.inputConnected[2] ? (ctx.inputs[2][i] / AUDIO_NOMINAL_V) * g3 : 0.0f;
        const float drvN = std::clamp(drvBase + (ctx.inputConnected[3] ? ctx.inputs[3][i] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float gain = 0.85f + drvN * 4.5f;

        const float sum = (s1 + s2 + s3 - fbState_ * feed) * gain;
        float sat = 0.0f;
        if (clipMode == 0) {
            // Authentic CP3 asymmetric discrete transistor clipping (warm even harmonics!)
            const float pos = fastTanh(sum * 1.15f + 0.18f) - 0.178f;
            const float neg = fastTanh(sum * 0.82f - 0.10f) + 0.099f;
            sat = (sum >= 0.0f) ? pos : neg;
        } else if (clipMode == 1) {
            sat = fastTanh(sum);
        } else {
            sat = std::clamp(sum * 0.9f, -1.0f, 1.0f);
        }

        lpState_ += (sat - lpState_) * lpCoeff;
        const float outN = lpState_ * 0.85f + sat * 0.15f;
        fbState_ = outN;
        pk = std::max(pk, std::fabs(sum));

        const float outV = sanitizeVolt(outN * AUDIO_NOMINAL_V);
        ctx.outputs[0][i] = outV;
        ctx.outputs[1][i] = -outV; // Classic CP3 inverted output!
    }
    satPeak_ = std::min(1.0f, pk * 0.35f);
}

// ============================================================================
// 112. RING·2 — Screaming Dual Ring-Mod VCO
// ============================================================================
OscRing2::OscRing2(int32_t id)
    : Module(id, ModuleType::OSC_RING2, /*in*/6, /*out*/4, /*params*/10) {
    setParam(0, 0.50f); // TUNE 1 (C4)
    setParam(1, 1.0f);  // WAVE 1 (0=TRI, 1=SAW, 2=PW, 3=NOISE)
    setParam(2, 0.45f); // PW 1
    setParam(3, 0.50f); // TUNE 2 (±12 st)
    setParam(4, 3.0f);  // WAVE 2 (0=SAW, 1=SQR, 2=NARW, 3=RING)
    setParam(5, 1.0f);  // OCT 2 (0=-1, 1=0, 2=+1, 3=+2)
    setParam(6, 1.0f);  // RING TYPE (0=ANALOG 4Q, 1=SCREAM XOR)
    setParam(7, 0.18f); // X-MOD (VCO2 -> VCO1 FM)
    setParam(8, 0.50f); // BAL (VCO1 vs VCO2/RING)
    setParam(9, 0.0f);  // SYNC
    reset(48000.0f);
}

void OscRing2::reset(float /*sampleRate*/) noexcept {
    ph1_ = ph2_ = 0.0f;
    triInt1_ = 0.0f;
    prevOut2_ = 0.0f;
    rng_ = 0x81660002u ^ static_cast<uint32_t>(id_ * 613);
    t1Sm_.reset(getParam(0));
    t2Sm_.reset(getParam(3));
    pwSm_.reset(getParam(2));
    syncTrig_.reset();
}

void OscRing2::process(const ProcessContext& ctx) noexcept {
    const float t1Base  = t1Sm_.step(getParam(0));
    const int wave1     = std::clamp(static_cast<int>(std::lround(getParam(1))), 0, 3);
    const float pwBase  = pwSm_.step(getParam(2));
    const float t2Base  = t2Sm_.step(getParam(3));
    const int wave2     = std::clamp(static_cast<int>(std::lround(getParam(4))), 0, 3);
    const int oct2      = std::clamp(static_cast<int>(std::lround(getParam(5))), 0, 3) - 1;
    const bool xorRing  = getParam(6) >= 0.5f;
    const float xmod    = std::clamp(getParam(7), 0.0f, 1.0f);
    const float bal     = std::clamp(getParam(8), 0.0f, 1.0f);
    const bool hardSync = getParam(9) >= 0.5f;

    const float baseOct1 = (t1Base - 0.5f) * 4.0f;
    const float semi2    = (t2Base - 0.5f) * 24.0f + static_cast<float>(oct2 * 12);

    const float* inVo1  = ctx.inputs[0];
    const float* inVo2  = ctx.inputConnected[1] ? ctx.inputs[1] : ctx.inputs[0];
    const float* inFm   = ctx.inputs[2];
    const float* inPw   = ctx.inputs[3];
    const float* inRng  = ctx.inputs[4];
    const float* inSync = ctx.inputs[5];

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float vo1 = ctx.inputConnected[0] ? inVo1[i] : 0.0f;
        const float vo2 = (ctx.inputConnected[0] || ctx.inputConnected[1]) ? inVo2[i] : 0.0f;
        const float fmV = ctx.inputConnected[2] ? inFm[i] * 0.25f : 0.0f;
        const float pw  = std::clamp(0.08f + (pwBase + (ctx.inputConnected[3] ? inPw[i] * 0.08f : 0.0f)) * 0.84f, 0.06f, 0.94f);

        const float hz1 = std::clamp(C4_HZ * std::exp2(std::clamp(baseOct1 + vo1 + fmV + prevOut2_ * xmod * 1.4f, -5.0f, 6.0f)), 10.0f, ctx.sampleRate * 0.42f);
        const float hz2 = std::clamp(C4_HZ * std::exp2(std::clamp(baseOct1 + vo2 + semi2 / 12.0f + fmV, -5.0f, 6.0f)), 10.0f, ctx.sampleRate * 0.42f);
        const float dt1 = hz1 * ctx.invSampleRate;
        const float dt2 = hz2 * ctx.invSampleRate;

        if (ctx.inputConnected[5] && syncTrig_.process(inSync[i])) {
            ph1_ = 0.0f;
        }
        ph1_ += dt1;
        bool wrapped1 = false;
        if (ph1_ >= 1.0f) { ph1_ -= 1.0f; wrapped1 = true; }
        if (hardSync && wrapped1) ph2_ = 0.0f;
        ph2_ += dt2;
        if (ph2_ >= 1.0f) ph2_ -= 1.0f;

        // VCO 1 (Tri / Saw / PW / White Noise)
        float v1 = 0.0f;
        if (wave1 == 0) {
            float sq = (ph1_ < 0.5f ? 1.0f : -1.0f) + polyBlep(ph1_, dt1);
            float p2 = ph1_ + 0.5f; if (p2 >= 1.0f) p2 -= 1.0f;
            sq -= polyBlep(p2, dt1);
            triInt1_ = dt1 * sq * 4.0f + (1.0f - dt1 * 0.25f) * triInt1_;
            v1 = std::clamp(triInt1_, -1.2f, 1.2f);
        } else if (wave1 == 1) {
            v1 = 2.0f * ph1_ - 1.0f - polyBlep(ph1_, dt1);
        } else if (wave1 == 2) {
            v1 = (ph1_ < pw ? 1.0f : -1.0f) + polyBlep(ph1_, dt1);
            float p2 = ph1_ - pw; if (p2 < 0.0f) p2 += 1.0f;
            v1 -= polyBlep(p2, dt1);
        } else {
            v1 = randBip(rng_);
        }

        // VCO 2 (Saw / Square / Narrow Pulse / Screaming Ring)
        float v2Raw = 0.0f;
        if (wave2 == 0) {
            v2Raw = 2.0f * ph2_ - 1.0f - polyBlep(ph2_, dt2);
        } else if (wave2 == 1) {
            v2Raw = (ph2_ < 0.5f ? 1.0f : -1.0f) + polyBlep(ph2_, dt2);
            float p2 = ph2_ + 0.5f; if (p2 >= 1.0f) p2 -= 1.0f;
            v2Raw -= polyBlep(p2, dt2);
        } else {
            const float narw = 0.16f;
            v2Raw = (ph2_ < narw ? 1.0f : -1.0f) + polyBlep(ph2_, dt2);
            float p2 = ph2_ - narw; if (p2 < 0.0f) p2 += 1.0f;
            v2Raw -= polyBlep(p2, dt2);
        }
        prevOut2_ = v2Raw;

        // Hard-wired Analog 4Q or Screaming Digital XOR Ring Modulator!
        const float ringSig = xorRing
            ? (((ph1_ < 0.5f) != (ph2_ < 0.5f)) ? 1.0f : -1.0f)
            : (v1 * v2Raw);

        const float v2ForMix = (wave2 == 3) ? ringSig : v2Raw;
        const float mixBal = std::clamp(bal + (ctx.inputConnected[4] ? inRng[i] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float mixSig = fastTanh((v1 * (1.0f - mixBal) + v2ForMix * mixBal) * 1.45f);

        ctx.outputs[0][i] = sanitizeVolt(mixSig * AUDIO_NOMINAL_V);
        ctx.outputs[1][i] = sanitizeVolt(ringSig * AUDIO_NOMINAL_V);
        ctx.outputs[2][i] = sanitizeVolt(v1 * AUDIO_NOMINAL_V);
        ctx.outputs[3][i] = sanitizeVolt(v2Raw * AUDIO_NOMINAL_V);
    }
}

} // namespace patchcart
