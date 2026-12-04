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

// Quantize a semitone offset to one of 16 musical scales (0..4 match legacy indices!)
inline int quantizeSemi(int semi, int scaleIdx, int rootKey = 0) noexcept {
    static constexpr uint16_t MASKS[16] = {
        0x0FFFu, // 0  Chromatic
        0x0AB5u, // 1  Major
        0x05ADu, // 2  Natural Minor
        0x04A9u, // 3  Minor Pentatonic
        0x06ADu, // 4  Dorian
        0x0295u, // 5  Major Pentatonic
        0x05ABu, // 6  Phrygian
        0x0AD5u, // 7  Lydian
        0x06B5u, // 8  Mixolydian
        0x09ADu, // 9  Harmonic Minor
        0x0AADu, // 10 Melodic Minor
        0x04E9u, // 11 Blues
        0x0555u, // 12 Whole Tone
        0x018Du, // 13 Hirajoshi
        0x04A3u, // 14 In Sen
        0x0B6Du, // 15 Diminished
    };
    const uint16_t mask = MASKS[std::clamp(scaleIdx, 0, 15)];
    const int rel = semi - rootKey;
    const int oct = (rel >= 0) ? (rel / 12) : ((rel - 11) / 12);
    const int note = rel - oct * 12;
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
    return oct * 12 + best + rootKey;
}

// Scale degree -> semitone offset for harmonizer / Markov walker (16 musical scales)
inline int degreeToSemi(int degree, int scaleIdx) noexcept {
    static constexpr int LEN[16] = { 12, 7, 7, 5, 7, 5, 7, 7, 7, 7, 7, 6, 6, 5, 5, 8 };
    static constexpr int NOTES[16][12] = {
        { 0,1,2,3,4,5,6,7,8,9,10,11 }, // 0  Chromatic
        { 0,2,4,5,7,9,11, 0,0,0,0,0 }, // 1  Major
        { 0,2,3,5,7,8,10, 0,0,0,0,0 }, // 2  Natural Minor
        { 0,3,5,7,10, 0,0,0,0,0,0,0 }, // 3  Minor Pentatonic
        { 0,2,3,5,7,9,10, 0,0,0,0,0 }, // 4  Dorian
        { 0,2,4,7,9,  0,0,0,0,0,0,0 }, // 5  Major Pentatonic
        { 0,1,3,5,7,8,10, 0,0,0,0,0 }, // 6  Phrygian
        { 0,2,4,6,7,9,11, 0,0,0,0,0 }, // 7  Lydian
        { 0,2,4,5,7,9,10, 0,0,0,0,0 }, // 8  Mixolydian
        { 0,2,3,5,7,8,11, 0,0,0,0,0 }, // 9  Harmonic Minor
        { 0,2,3,5,7,9,11, 0,0,0,0,0 }, // 10 Melodic Minor
        { 0,3,5,6,7,10, 0,0,0,0,0,0 }, // 11 Blues
        { 0,2,4,6,8,10, 0,0,0,0,0,0 }, // 12 Whole Tone
        { 0,2,3,7,8,  0,0,0,0,0,0,0 }, // 13 Hirajoshi
        { 0,1,5,7,10, 0,0,0,0,0,0,0 }, // 14 In Sen
        { 0,2,3,5,6,8,9,11, 0,0,0,0 }, // 15 Diminished
    };
    const int sc = std::clamp(scaleIdx, 0, 15);
    const int len = LEN[sc];
    const int oct = (degree >= 0) ? (degree / len) : ((degree - len + 1) / len);
    const int idx = degree - oct * len;
    return oct * 12 + NOTES[sc][idx];
}

} // namespace

// ============================================================================
// 65. LANE·8 (SEQ_DUAL8) — 8-Step Dual Lane Sequencer (A-155 / A-155-2 + A-154 + Independent Row B)
// ============================================================================
SeqDual8::SeqDual8(int32_t id)
    : Module(id, ModuleType::SEQ_DUAL8, /*in*/9, /*out*/6, /*params*/45) {
    setParam(0, 0.45f); // BPM A (~130)
    setParam(1, 1.0f);  // RUN A
    setParam(2, 8.0f);  // LAST A (1..8, backward-compatible with legacy LEN)
    setParam(3, 0.0f);  // DIR A (0=FWD, 1=REV, 2=PEND, 3=RND, 4=CV ADDR)
    setParam(4, 0.08f); // GLIDE A
    static constexpr float DEF_A[8] = { 0.0f, 0.25f, 0.50f, 0.35f, 0.65f, 0.50f, 0.80f, 0.40f };
    static constexpr float DEF_B[8] = { 0.85f, 0.30f, 0.60f, 0.25f, 0.90f, 0.40f, 0.70f, 0.50f };
    static constexpr float DEF_SW[8] = { 1.0f, 2.0f, 1.0f, 0.0f, 1.0f, 2.0f, 1.0f, 2.0f }; // 0=OFF, 1=TR1, 2=TR2
    for (int i = 0; i < 8; ++i) {
        setParam(5 + i, DEF_A[i]);
        setParam(13 + i, DEF_B[i]);
        setParam(21 + i, DEF_SW[i]);
    }
    setParam(29, 1.0f);  // FIRST A (1..8)
    setParam(30, 1.0f);  // RANGE A (0=1V, 1=2V default, 2=4V, 3=QNT 2V)
    setParam(31, 0.22f); // GATE W
    setParam(32, 0.0f);  // SKIP OFF
    setParam(33, 0.0f);  // MAN STEP A
    setParam(34, 0.0f);  // MAN RST A
    // Independent Row B controls (exposed in Wide Studio Mode!)
    setParam(35, 0.0f);  // INDEP (0=LINKED, 1=INDEPENDENT ROW B)
    setParam(36, 1.0f);  // RUN B
    setParam(37, 1.0f);  // FIRST B (1..8)
    setParam(38, 8.0f);  // LAST B (1..8)
    setParam(39, 0.0f);  // DIR B (0=FWD, 1=REV, 2=PEND, 3=RND, 4=CV ADDR)
    setParam(40, 2.0f);  // RANGE B (0=1V, 1=2V, 2=5V default, 3=QNT 2V)
    setParam(41, 0.08f); // GLIDE B
    setParam(42, 0.45f); // BPM B
    setParam(43, 0.0f);  // MAN STEP B
    setParam(44, 0.0f);  // MAN RST B
    reset(48000.0f);
}

void SeqDual8::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    clkTrig_.reset(); rstTrig_.reset();
    clkBTrig_.reset(); rstBTrig_.reset();
    phase_ = phaseB_ = 0.0f;
    samplesSinceClk_ = samplesSinceClkB_ = static_cast<int>(sampleRate * 0.125f);
    estStepSamples_  = estStepSamplesB_  = static_cast<int>(sampleRate * 0.125f);
    step_ = stepB_ = 0;
    effFirst_ = 0;
    effLast_ = 7;
    pendDir_ = pendDirB_ = 1;
    cvASlew_ = cvBSlew_ = 0.0f;
    trig1Cnt_ = trig2Cnt_ = eosCnt_ = 0;
    prevManStep_ = getParam(33);
    prevManRst_ = getParam(34);
    prevManStepB_ = getParam(43);
    prevManRstB_ = getParam(44);
}

void SeqDual8::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float bpmA = 40.0f + std::clamp(getParam(0), 0.0f, 1.0f) * 200.0f;
    const bool runA = getParam(1) >= 0.5f;
    const int baseLastA  = std::clamp(static_cast<int>(std::lround(getParam(2))), 1, 8) - 1;
    const int baseDirA   = std::clamp(static_cast<int>(std::lround(getParam(3))), 0, 4);
    const float glidePA  = std::clamp(getParam(4), 0.0f, 1.0f);
    const int baseFirstA = std::clamp(static_cast<int>(std::lround(getParam(29))), 1, 8) - 1;
    const int rangeA     = std::clamp(static_cast<int>(std::lround(getParam(30))), 0, 3);
    const float gateW    = std::clamp(getParam(31), 0.05f, 0.95f);
    const bool skipOff   = getParam(32) >= 0.5f;

    const bool indepB    = getParam(35) >= 0.5f;
    const bool runB      = getParam(36) >= 0.5f;
    int firstB = std::clamp(static_cast<int>(std::lround(getParam(37))), 1, 8) - 1;
    int lastB  = std::clamp(static_cast<int>(std::lround(getParam(38))), 1, 8) - 1;
    if (firstB > lastB) std::swap(firstB, lastB);
    const int spanB      = lastB - firstB + 1;
    const int baseDirB   = std::clamp(static_cast<int>(std::lround(getParam(39))), 0, 4);
    const int rangeB     = std::clamp(static_cast<int>(std::lround(getParam(40))), 0, 3);
    const float glidePB  = std::clamp(getParam(41), 0.0f, 1.0f);
    const float bpmB     = 40.0f + std::clamp(getParam(42), 0.0f, 1.0f) * 200.0f;

    bool manualStepA = false;
    if (std::fabs(getParam(33) - prevManStep_) > 0.25f) { prevManStep_ = getParam(33); manualStepA = true; }
    bool manualRstA = false;
    if (std::fabs(getParam(34) - prevManRst_) > 0.25f) { prevManRst_ = getParam(34); manualRstA = true; }
    bool manualStepB = false;
    if (std::fabs(getParam(43) - prevManStepB_) > 0.25f) { prevManStepB_ = getParam(43); manualStepB = true; }
    bool manualRstB = false;
    if (std::fabs(getParam(44) - prevManRstB_) > 0.25f) { prevManRstB_ = getParam(44); manualRstB = true; }

    const float stepHzA = (bpmA / 60.0f) * 4.0f;
    const float stepHzB = (bpmB / 60.0f) * 4.0f;
    const int minPulseSamps = std::max(1, static_cast<int>(0.008f * sr));

    for (int s = 0; s < n; ++s) {
        samplesSinceClk_  = std::min(samplesSinceClk_  + 1, static_cast<int>(sr * 2.0f));
        samplesSinceClkB_ = std::min(samplesSinceClkB_ + 1, static_cast<int>(sr * 2.0f));

        int firstA = baseFirstA + (ctx.inputConnected[5] ? static_cast<int>(std::lround(ctx.inputs[5][s] * 1.4f)) : 0);
        int lastA  = baseLastA  + (ctx.inputConnected[6] ? static_cast<int>(std::lround(ctx.inputs[6][s] * 1.4f)) : 0);
        firstA = std::clamp(firstA, 0, 7);
        lastA  = std::clamp(lastA,  0, 7);
        if (firstA > lastA) std::swap(firstA, lastA);
        effFirst_ = firstA;
        effLast_  = lastA;
        const int spanA = lastA - firstA + 1;

        const bool extRstA = ctx.inputConnected[1] && rstTrig_.process(ctx.inputs[1][s]);
        if (manualRstA || extRstA) {
            manualRstA = false;
            step_ = firstA;
            phase_ = 0.0f;
            pendDir_ = 1;
        }

        bool advanceA = manualStepA;
        manualStepA = false;
        if (ctx.inputConnected[0]) {
            if (clkTrig_.process(ctx.inputs[0][s])) {
                advanceA = true;
                estStepSamples_ = std::clamp(samplesSinceClk_, 480, static_cast<int>(sr * 1.5f));
                samplesSinceClk_ = 0;
            }
        } else if (runA) {
            phase_ += stepHzA * ctx.invSampleRate;
            if (phase_ >= 1.0f) {
                phase_ -= 1.0f;
                advanceA = true;
                estStepSamples_ = std::max(480, static_cast<int>(sr / stepHzA));
                samplesSinceClk_ = 0;
            }
        }

        const int prevStepA = step_;
        if (baseDirA == 4) {
            const float addrV = ctx.inputConnected[4] ? ctx.inputs[4][s] : 0.0f;
            const float norm = std::clamp(addrV * 0.2f, 0.0f, 0.999f);
            step_ = firstA + static_cast<int>(std::floor(norm * static_cast<float>(spanA)));
            if (step_ != prevStepA) advanceA = true;
        } else if (advanceA) {
            const int dir = (ctx.inputConnected[2] && ctx.inputs[2][s] >= GATE_RISE_V) ? 1 : baseDirA;
            for (int tries = 0; tries < spanA; ++tries) {
                if (spanA <= 1) {
                    step_ = firstA; eosCnt_ = minPulseSamps;
                } else if (dir == 0) {
                    if (step_ < firstA || step_ >= lastA) { step_ = firstA; eosCnt_ = minPulseSamps; }
                    else step_++;
                } else if (dir == 1) {
                    if (step_ <= firstA || step_ > lastA) { step_ = lastA; eosCnt_ = minPulseSamps; }
                    else step_--;
                } else if (dir == 2) {
                    step_ += pendDir_;
                    if (step_ >= lastA) { step_ = lastA; pendDir_ = -1; }
                    else if (step_ <= firstA) { step_ = firstA; pendDir_ = 1; eosCnt_ = minPulseSamps; }
                } else {
                    step_ = firstA + static_cast<int>(nextU32(rng_) % static_cast<uint32_t>(spanA));
                    if (step_ == firstA) eosCnt_ = minPulseSamps;
                }
                if (!skipOff || std::lround(getParam(21 + step_)) != 0) break;
            }
            if (ctx.inputConnected[4]) {
                const int off = static_cast<int>(std::lround(ctx.inputs[4][s] * 1.4f));
                step_ = firstA + (((step_ - firstA + off) % spanA) + spanA) % spanA;
            }
        }
        step_ = std::clamp(step_, 0, 7);

        // Independent Row B engine (or lock-stepped to Row A when LINKed!)
        bool advanceB = false;
        if (!indepB) {
            stepB_ = step_;
            estStepSamplesB_ = estStepSamples_;
            advanceB = advanceA;
        } else {
            const bool extRstB = ctx.inputConnected[8] ? rstBTrig_.process(ctx.inputs[8][s]) : extRstA;
            if (manualRstB || extRstB) {
                manualRstB = false;
                stepB_ = firstB;
                phaseB_ = 0.0f;
                pendDirB_ = 1;
            }
            advanceB = manualStepB;
            manualStepB = false;
            if (ctx.inputConnected[7]) {
                if (clkBTrig_.process(ctx.inputs[7][s])) {
                    advanceB = true;
                    estStepSamplesB_ = std::clamp(samplesSinceClkB_, 480, static_cast<int>(sr * 1.5f));
                    samplesSinceClkB_ = 0;
                }
            } else if (runB) {
                phaseB_ += stepHzB * ctx.invSampleRate;
                if (phaseB_ >= 1.0f) {
                    phaseB_ -= 1.0f;
                    advanceB = true;
                    estStepSamplesB_ = std::max(480, static_cast<int>(sr / stepHzB));
                    samplesSinceClkB_ = 0;
                }
            }
            const int prevStepB = stepB_;
            if (baseDirB == 4) {
                const float addrV = ctx.inputConnected[4] ? ctx.inputs[4][s] : 0.0f;
                const float norm = std::clamp(addrV * 0.2f, 0.0f, 0.999f);
                stepB_ = firstB + static_cast<int>(std::floor(norm * static_cast<float>(spanB)));
                if (stepB_ != prevStepB) advanceB = true;
            } else if (advanceB) {
                const int dirB = (ctx.inputConnected[2] && ctx.inputs[2][s] >= GATE_RISE_V) ? 1 : baseDirB;
                for (int tries = 0; tries < spanB; ++tries) {
                    if (spanB <= 1) {
                        stepB_ = firstB;
                    } else if (dirB == 0) {
                        stepB_ = (stepB_ < firstB || stepB_ >= lastB) ? firstB : (stepB_ + 1);
                    } else if (dirB == 1) {
                        stepB_ = (stepB_ <= firstB || stepB_ > lastB) ? lastB : (stepB_ - 1);
                    } else if (dirB == 2) {
                        stepB_ += pendDirB_;
                        if (stepB_ >= lastB) { stepB_ = lastB; pendDirB_ = -1; }
                        else if (stepB_ <= firstB) { stepB_ = firstB; pendDirB_ = 1; }
                    } else {
                        stepB_ = firstB + static_cast<int>(nextU32(rng_) % static_cast<uint32_t>(spanB));
                    }
                    if (!skipOff || std::lround(getParam(21 + stepB_)) != 0) break;
                }
            }
            stepB_ = std::clamp(stepB_, 0, 7);
        }

        if (advanceA) {
            const int gateSampsA = std::max(minPulseSamps, static_cast<int>(static_cast<float>(estStepSamples_) * gateW));
            const int swA = std::clamp(static_cast<int>(std::lround(getParam(21 + step_))), 0, 2);
            if (swA == 1) trig1Cnt_ = gateSampsA;
            else if (!indepB && swA == 2) trig2Cnt_ = gateSampsA;
        }
        if (indepB && advanceB) {
            const int gateSampsB = std::max(minPulseSamps, static_cast<int>(static_cast<float>(estStepSamplesB_) * gateW));
            const int swB = std::clamp(static_cast<int>(std::lround(getParam(21 + stepB_))), 0, 2);
            if (swB == 2) trig2Cnt_ = gateSampsB;
        }

        const float gAmtA = std::clamp(glidePA + (ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.08f : 0.0f), 0.0f, 1.0f);
        const float slewA = (gAmtA < 0.01f) ? 1.0f : (1.0f - std::exp(-1.0f / ((0.002f + gAmtA * gAmtA * 0.16f) * sr)));
        const float gAmtB = indepB ? glidePB : gAmtA;
        const float slewB = (gAmtB < 0.01f) ? 1.0f : (1.0f - std::exp(-1.0f / ((0.002f + gAmtB * gAmtB * 0.16f) * sr)));

        const float rawA = std::clamp(getParam(5 + step_), 0.0f, 1.0f);
        const float targetA = (rangeA == 0) ? (rawA * 1.0f)
                            : (rangeA == 1) ? (rawA * 2.0f)
                            : (rangeA == 2) ? (rawA * 4.0f)
                            : (std::round(rawA * 24.0f) / 12.0f);
        const float rawB = std::clamp(getParam(13 + stepB_), 0.0f, 1.0f);
        const float targetB = (rangeB == 0) ? (rawB * 1.0f)
                            : (rangeB == 1) ? (rawB * 2.0f)
                            : (rangeB == 2) ? (rawB * 5.0f)
                            : (std::round(rawB * 24.0f) / 12.0f);
        cvASlew_ += slewA * (targetA - cvASlew_);
        cvBSlew_ += slewB * (targetB - cvBSlew_);

        const bool h1 = (trig1Cnt_ > 0);
        if (trig1Cnt_ > 0) trig1Cnt_--;
        const bool h2 = (trig2Cnt_ > 0);
        if (trig2Cnt_ > 0) trig2Cnt_--;
        const bool hEos = (eosCnt_ > 0);
        if (eosCnt_ > 0) eosCnt_--;

        const float t1 = h1 ? GATE_HIGH_V : 0.0f;
        const float t2 = h2 ? GATE_HIGH_V : 0.0f;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(cvASlew_);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(cvBSlew_);
        if (ctx.outputs[2]) ctx.outputs[2][s] = t1;
        if (ctx.outputs[3]) ctx.outputs[3][s] = t2;
        if (ctx.outputs[4]) ctx.outputs[4][s] = (h1 || h2) ? GATE_HIGH_V : 0.0f;
        if (ctx.outputs[5]) ctx.outputs[5][s] = hEos ? GATE_HIGH_V : 0.0f;
    }
}

// ============================================================================
// 66. GRID·8 — 8-Channel x 16-Step Polyrhythmic Trigger Matrix (Circadian-inspired)
// ============================================================================
SeqGrid8::SeqGrid8(int32_t id)
    : Module(id, ModuleType::SEQ_GRID8, /*in*/3, /*out*/8, /*params*/20) {
    // Classic starter groove pattern across 8 channels (16-bit step bitmasks!)
    static constexpr uint32_t DEF_MASKS[8] = {
        0x1111u, // CH1: 4-on-floor kick (steps 0,4,8,12)
        0x1010u, // CH2: backbeat snare (steps 4,12)
        0xAAAAu, // CH3: off-beat hats
        0x4484u, // CH4: syncopated bongo
        0x0101u, // CH5: guiro / accent
        0x2082u, // CH6: clave / zap
        0x0040u, // CH7: fill / clang
        0x8001u, // CH8: bar accent
    };
    for (int ch = 0; ch < 8; ++ch) {
        setParam(ch, static_cast<float>(DEF_MASKS[ch]));
        setParam(9 + ch, 16.0f); // per-channel polymeter length (1..16)
    }
    setParam(8, 0.0f);   // mute bitmask (bit ch = 1 -> muted)
    setParam(17, 0.45f); // BPM (~120)
    setParam(18, 1.0f);  // RUN
    setParam(19, 0.0f);  // UI page (0=1-8, 1=9-16)
    reset(48000.0f);
}

void SeqGrid8::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    clkTrig_.reset(); rstTrig_.reset(); rotTrig_.reset();
    phase_ = 0.0f;
    totalSteps_ = 0;
    started_ = false;
    masterStep_ = 0;
    rotOffset_ = 0;
    std::memset(chStep_, 0, sizeof(chStep_));
    std::memset(trigCnt_, 0, sizeof(trigCnt_));
}

void SeqGrid8::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float bpm = 40.0f + std::clamp(getParam(17), 0.0f, 1.0f) * 200.0f;
    const bool running = getParam(18) >= 0.5f;
    const float stepHz = (bpm / 60.0f) * 4.0f;
    const int pulseSamps = std::max(1, static_cast<int>(0.008f * sr));
    const uint32_t muteMask = static_cast<uint32_t>(std::max(0L, std::lround(getParam(8))));

    for (int s = 0; s < n; ++s) {
        if (ctx.inputConnected[1] && rstTrig_.process(ctx.inputs[1][s])) {
            totalSteps_ = 0; started_ = false; masterStep_ = 0; rotOffset_ = 0; phase_ = 0.0f;
            std::memset(chStep_, 0, sizeof(chStep_));
        }
        if (ctx.inputConnected[2] && rotTrig_.process(ctx.inputs[2][s])) {
            rotOffset_ = (rotOffset_ + 1) & 15;
        }
        bool advance = false;
        if (ctx.inputConnected[0]) {
            if (clkTrig_.process(ctx.inputs[0][s])) advance = true;
        } else if (running) {
            phase_ += stepHz * ctx.invSampleRate;
            if (phase_ >= 1.0f) { phase_ -= 1.0f; advance = true; }
        }

        if (advance) {
            if (!started_) { started_ = true; totalSteps_ = 0; }
            else { totalSteps_++; }
            masterStep_ = static_cast<int>(totalSteps_ & 15u);
            for (int ch = 0; ch < 8; ++ch) {
                const int len = std::clamp(static_cast<int>(std::lround(getParam(9 + ch))), 1, 16);
                const int bit = static_cast<int>((totalSteps_ + static_cast<uint32_t>(rotOffset_)) % static_cast<uint32_t>(len));
                chStep_[ch] = bit;
                if ((muteMask & (1u << ch)) != 0u) continue;
                const uint32_t pat = static_cast<uint32_t>(std::max(0L, std::lround(getParam(ch))));
                if ((pat & (1u << bit)) != 0u) {
                    trigCnt_[ch] = pulseSamps;
                }
            }
        }

        for (int ch = 0; ch < 8; ++ch) {
            const float v = (trigCnt_[ch] > 0) ? (--trigCnt_[ch], GATE_HIGH_V) : 0.0f;
            if (ctx.outputs[ch]) ctx.outputs[ch][s] = v;
        }
    }
}

// ============================================================================
// 67. CART·4 — 4x4 Cartesian X/Y Matrix Sequencer
// ============================================================================
SeqCart4::SeqCart4(int32_t id)
    : Module(id, ModuleType::SEQ_CART4, /*in*/4, /*out*/3, /*params*/19) {
    static constexpr float DEF_GRID[16] = {
        0.0f,  3.0f,  7.0f, 10.0f,
        2.0f,  5.0f,  7.0f, 12.0f,
        3.0f,  7.0f, 10.0f, 14.0f,
        5.0f, 10.0f, 12.0f, 15.0f,
    };
    for (int i = 0; i < 16; ++i) setParam(i, DEF_GRID[i]);
    setParam(16, 1.0f); // MODE (0=WRAP, 1=SNAKE, 2=PING-PONG, 3=RANDOM)
    setParam(17, 2.0f); // SCALE (0=CHROM, 1=MAJ, 2=MIN, 3=PENT, 4=DOR)
    setParam(18, 0.05f);// GLIDE
    reset(48000.0f);
}

void SeqCart4::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    xTrig_.reset(); yTrig_.reset(); rstTrig_.reset(); rndTrig_.reset();
    curX_ = curY_ = 0; dirX_ = dirY_ = 1;
    cvSlew_ = 0.0f; gateCnt_ = 0;
}

void SeqCart4::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const int mode = std::clamp(static_cast<int>(std::lround(getParam(16))), 0, 3);
    const int scale = std::clamp(static_cast<int>(std::lround(getParam(17))), 0, 15);
    const float glide = std::clamp(getParam(18), 0.0f, 1.0f);
    const float slew = (glide < 0.01f) ? 1.0f : (1.0f - std::exp(-1.0f / ((0.002f + glide * glide * 0.14f) * sr)));
    const int gateSamps = std::max(1, static_cast<int>(0.025f * sr));

    for (int s = 0; s < n; ++s) {
        if (ctx.inputConnected[2] && rstTrig_.process(ctx.inputs[2][s])) {
            curX_ = curY_ = 0; dirX_ = dirY_ = 1;
        }
        bool stepped = false;
        if (ctx.inputConnected[3] && rndTrig_.process(ctx.inputs[3][s])) {
            curX_ = static_cast<int>(nextU32(rng_) & 3u);
            curY_ = static_cast<int>(nextU32(rng_) & 3u);
            stepped = true;
        }
        if (ctx.inputConnected[0] && xTrig_.process(ctx.inputs[0][s])) {
            stepped = true;
            if (mode == 3) {
                curX_ = static_cast<int>(nextU32(rng_) & 3u);
            } else if (mode == 2) {
                curX_ += dirX_;
                if (curX_ >= 3) { curX_ = 3; dirX_ = -1; }
                else if (curX_ <= 0) { curX_ = 0; dirX_ = 1; }
            } else if (mode == 1) {
                curX_ += dirX_;
                if (curX_ > 3) { curX_ = 3; dirX_ = -1; curY_ = (curY_ + 1) & 3; }
                else if (curX_ < 0) { curX_ = 0; dirX_ = 1; curY_ = (curY_ + 1) & 3; }
            } else {
                curX_ = (curX_ + 1) & 3;
            }
        }
        if (ctx.inputConnected[1] && yTrig_.process(ctx.inputs[1][s])) {
            stepped = true;
            if (mode == 3) {
                curY_ = static_cast<int>(nextU32(rng_) & 3u);
            } else if (mode == 2) {
                curY_ += dirY_;
                if (curY_ >= 3) { curY_ = 3; dirY_ = -1; }
                else if (curY_ <= 0) { curY_ = 0; dirY_ = 1; }
            } else {
                curY_ = (curY_ + 1) & 3;
            }
        }
        if (stepped) gateCnt_ = gateSamps;

        const int cellIdx = curY_ * 4 + curX_;
        const int semi = quantizeSemi(static_cast<int>(std::lround(getParam(cellIdx))), scale);
        const float targetVo = static_cast<float>(semi) / 12.0f;
        cvSlew_ += slew * (targetVo - cvSlew_);

        const float gV = (gateCnt_ > 0) ? (--gateCnt_, GATE_HIGH_V) : 0.0f;
        const float xyCv = ((curX_ * 1.25f) + (curY_ * 0.3125f)); // 0..5V combined Cartesian CV
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(cvSlew_);
        if (ctx.outputs[1]) ctx.outputs[1][s] = gV;
        if (ctx.outputs[2]) ctx.outputs[2][s] = sanitizeVolt(xyCv);
    }
}

// ============================================================================
// 68. TURG·1 — Probabilistic Looping Melody Machine (Turing-style)
// ============================================================================
SeqTuring1::SeqTuring1(int32_t id)
    : Module(id, ModuleType::SEQ_TURG1, /*in*/4, /*out*/3, /*params*/6) {
    setParam(0, 0.88f); // LOCK (0=inv loop, 0.5=random, 1.0=locked loop)
    setParam(1, 4.0f);  // LEN (0=2, 1=4, 2=5, 3=7, 4=8, 5=12, 6=16)
    setParam(2, 0.45f); // RANGE (1..4 octaves)
    setParam(3, 3.0f);  // SCALE (0=CHROM, 1=MAJ, 2=MIN, 3=PENT, 4=DOR)
    setParam(4, 0.78f); // DENS (gate probability)
    setParam(5, 0.0f);  // RESERVED
    reset(48000.0f);
}

void SeqTuring1::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    clkTrig_.reset(); rstTrig_.reset();
    reg_ = 0xA5C3u;
    lastCv_ = 0.0f;
    gateCnt_ = pulseCnt_ = 0;
}

void SeqTuring1::process(const ProcessContext& ctx) noexcept {
    static constexpr int LENS[7] = { 2, 4, 5, 7, 8, 12, 16 };
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float lockBase = std::clamp(getParam(0), 0.0f, 1.0f);
    const int lenBase = std::clamp(static_cast<int>(std::lround(getParam(1))), 0, 6);
    const float octRange = 0.5f + std::clamp(getParam(2), 0.0f, 1.0f) * 3.0f;
    const int scale = std::clamp(static_cast<int>(std::lround(getParam(3))), 0, 15);
    const float dens = std::clamp(getParam(4), 0.0f, 1.0f);
    const int gateSamps = std::max(1, static_cast<int>(0.028f * sr));
    const int plsSamps  = std::max(1, static_cast<int>(0.008f * sr));

    for (int s = 0; s < n; ++s) {
        if (ctx.inputConnected[1] && rstTrig_.process(ctx.inputs[1][s])) {
            reg_ = 0xA5C3u;
        }
        if (ctx.inputConnected[0] && clkTrig_.process(ctx.inputs[0][s])) {
            const float lock = std::clamp(lockBase + (ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.1f : 0.0f), 0.0f, 1.0f);
            const int lenIdx = std::clamp(lenBase + (ctx.inputConnected[3] ? static_cast<int>(std::lround(ctx.inputs[3][s] * 0.6f)) : 0), 0, 6);
            const int len = LENS[lenIdx];

            const uint16_t outBit = (reg_ >> (len - 1)) & 1u;
            uint16_t fbBit = outBit;
            // Probability of flipping bit: 0% at lock=1, 50% at lock=0.5, 100% at lock=0 (double-length inverted loop!)
            const float flipProb = 1.0f - lock;
            if (rand01(rng_) < flipProb) fbBit ^= 1u;
            reg_ = static_cast<uint16_t>(((reg_ << 1) | fbBit) & 0xFFFFu);

            // Top 8 bits -> quantized pitch CV
            const float norm = static_cast<float>(reg_ & 0xFFu) * (1.0f / 255.0f);
            const int rawSemi = static_cast<int>(std::lround(norm * octRange * 12.0f));
            lastCv_ = static_cast<float>(quantizeSemi(rawSemi, scale)) / 12.0f;

            if (outBit != 0u) pulseCnt_ = plsSamps;
            if (norm <= dens) gateCnt_ = gateSamps;
        }

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(lastCv_);
        if (ctx.outputs[1]) ctx.outputs[1][s] = (gateCnt_ > 0) ? (--gateCnt_, GATE_HIGH_V) : 0.0f;
        if (ctx.outputs[2]) ctx.outputs[2][s] = (pulseCnt_ > 0) ? (--pulseCnt_, GATE_HIGH_V) : 0.0f;
    }
}

// ============================================================================
// 69. POLY·6 — 6-Channel Polyphonic Tempo & Phase Matrix (TEMPI-inspired + Flair!)
// ============================================================================
ClkPoly6::ClkPoly6(int32_t id)
    : Module(id, ModuleType::CLK_POLY6, /*in*/4, /*out*/6, /*params*/16) {
    setParam(0, 0.45f); // BPM (~120)
    setParam(1, 1.0f);  // RUN
    setParam(2, 0.0f);  // PHASE shift (odd/even syncopation!)
    setParam(3, 1.0f);  // MOD mode (0=NONE, 1=ROTATE, 2=HALF-TIME, 3=PING-MUTE, 4=HUMAN)
    // Default musical ratios: index 6 = 1x; 0..12 = /8,/6,/5,/4,/3,/2, 1x, x2,x3,x4,x5,x6,x8
    static constexpr float DEF_R[6] = { 6.0f, 5.0f, 7.0f, 4.0f, 8.0f, 3.0f }; // 1x, /2, x2, /3, x3, /4
    for (int i = 0; i < 6; ++i) {
        setParam(4 + i, DEF_R[i]);
        setParam(10 + i, 0.0f); // unmuted
    }
    reset(48000.0f);
}

void ClkPoly6::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    extClk_.reset(); rstTrig_.reset(); modTrig_.reset();
    samplesSinceExt_ = 0;
    extPeriod_ = sampleRate * 0.5f;
    extLocked_ = false;
    masterPhase_ = 0.0f;
    std::memset(chPhase_, 0, sizeof(chPhase_));
    std::memset(trigCnt_, 0, sizeof(trigCnt_));
    rotShift_ = 0;
    halfTime_ = false;
    pingMuteIdx_ = -1;
}

void ClkPoly6::process(const ProcessContext& ctx) noexcept {
    static constexpr float RATIO_VALS[13] = {
        1.0f/8.0f, 1.0f/6.0f, 1.0f/5.0f, 1.0f/4.0f, 1.0f/3.0f, 1.0f/2.0f,
        1.0f,
        2.0f, 3.0f, 4.0f, 5.0f, 6.0f, 8.0f
    };
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float bpm = 40.0f + std::clamp(getParam(0), 0.0f, 1.0f) * 200.0f;
    const bool running = getParam(1) >= 0.5f;
    const float phBase = std::clamp(getParam(2), 0.0f, 1.0f);
    const int modMode = std::clamp(static_cast<int>(std::lround(getParam(3))), 0, 4);
    const int pulseSamps = std::max(1, static_cast<int>(0.008f * sr));

    for (int s = 0; s < n; ++s) {
        if (ctx.inputConnected[1] && rstTrig_.process(ctx.inputs[1][s])) {
            masterPhase_ = 0.0f;
            std::memset(chPhase_, 0, sizeof(chPhase_));
            rotShift_ = 0; halfTime_ = false; pingMuteIdx_ = -1;
        }
        if (ctx.inputConnected[2] && modTrig_.process(ctx.inputs[2][s])) {
            if (modMode == 1) rotShift_ = (rotShift_ + 1) % 6;
            else if (modMode == 2) halfTime_ = !halfTime_;
            else if (modMode == 3) pingMuteIdx_ = (pingMuteIdx_ + 1) % 6;
        }

        float baseHz = (bpm / 60.0f) * 2.0f; // 8th-note base pulse
        if (ctx.inputConnected[0]) {
            samplesSinceExt_++;
            if (extClk_.process(ctx.inputs[0][s])) {
                if (samplesSinceExt_ > 120 && samplesSinceExt_ < static_cast<int>(sr * 4.0f)) {
                    extPeriod_ = 0.7f * extPeriod_ + 0.3f * static_cast<float>(samplesSinceExt_);
                    extLocked_ = true;
                }
                samplesSinceExt_ = 0;
            }
            if (extLocked_) baseHz = sr / std::max(120.0f, extPeriod_);
        } else if (!running) {
            baseHz = 0.0f;
        }
        if (halfTime_) baseHz *= 0.5f;

        const float phOff = std::clamp(phBase + (ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.1f : 0.0f), 0.0f, 0.95f);
        const float hum = (modMode == 4) ? (1.0f + (rand01(rng_) - 0.5f) * 0.06f) : 1.0f;

        for (int ch = 0; ch < 6; ++ch) {
            const int srcCh = (ch + rotShift_) % 6;
            const int rIdx = std::clamp(static_cast<int>(std::lround(getParam(4 + srcCh))), 0, 12);
            const float ratio = RATIO_VALS[rIdx];
            const bool muted = (getParam(10 + ch) >= 0.5f) || (modMode == 3 && pingMuteIdx_ == ch);

            const float prev = chPhase_[ch];
            chPhase_[ch] += baseHz * ratio * hum * ctx.invSampleRate;
            const float offset = ((ch & 1) != 0) ? (phOff * 0.5f) : 0.0f;
            float pPrev = prev + offset; pPrev -= std::floor(pPrev);
            float pCur  = chPhase_[ch] + offset; pCur -= std::floor(pCur);
            if (chPhase_[ch] >= 1.0f) chPhase_[ch] -= std::floor(chPhase_[ch]);

            if (!muted && baseHz > 0.0f && pCur < pPrev) {
                trigCnt_[ch] = pulseSamps;
            }
            const float v = (trigCnt_[ch] > 0) ? (--trigCnt_[ch], GATE_HIGH_V) : 0.0f;
            if (ctx.outputs[ch]) ctx.outputs[ch][s] = v;
        }
    }
}

// ============================================================================
// 70. PROG·4 — 4-Bar Harmonic Chord Progression & Transposer
// ============================================================================
CvProg4::CvProg4(int32_t id)
    : Module(id, ModuleType::CV_PROG4, /*in*/3, /*out*/5, /*params*/10) {
    setParam(0, 1.0f); // DIV (0=4, 1=8, 2=16, 3=32 clocks per bar)
    setParam(1, 0.0f); // reserved
    // Classic musical progression: C min -> Ab maj -> Bb maj -> G 7!
    setParam(2, 0.0f);  setParam(6, 1.0f); // Bar 1: C Minor
    setParam(3, 8.0f);  setParam(7, 0.0f); // Bar 2: Ab Major
    setParam(4, 10.0f); setParam(8, 0.0f); // Bar 3: Bb Major
    setParam(5, 7.0f);  setParam(9, 2.0f); // Bar 4: G7
    reset(48000.0f);
}

void CvProg4::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    clkTrig_.reset(); rstTrig_.reset(); advTrig_.reset();
    barIdx_ = 0; clkCount_ = 0; barTrigCnt_ = 0;
}

void CvProg4::process(const ProcessContext& ctx) noexcept {
    static constexpr int DIVS[4] = { 4, 8, 16, 32 };
    // Intervals (root, 3rd, 5th, 7th) for 6 qualities: MAJ, MIN, 7, MAJ7, SUS4, DIM
    static constexpr int QUAL[6][4] = {
        { 0, 4, 7, 12 }, // MAJ
        { 0, 3, 7, 10 }, // MIN
        { 0, 4, 7, 10 }, // 7
        { 0, 4, 7, 11 }, // MAJ7
        { 0, 5, 7, 12 }, // SUS4
        { 0, 3, 6,  9 }, // DIM
    };
    const int n = ctx.blockSize;
    const int div = DIVS[std::clamp(static_cast<int>(std::lround(getParam(0))), 0, 3)];
    const int pulseSamps = std::max(1, static_cast<int>(0.012f * ctx.sampleRate));

    for (int s = 0; s < n; ++s) {
        if (ctx.inputConnected[1] && rstTrig_.process(ctx.inputs[1][s])) {
            barIdx_ = 0; clkCount_ = 0; barTrigCnt_ = pulseSamps;
        }
        bool nextBar = false;
        if (ctx.inputConnected[2] && advTrig_.process(ctx.inputs[2][s])) {
            nextBar = true;
        }
        if (ctx.inputConnected[0] && clkTrig_.process(ctx.inputs[0][s])) {
            clkCount_++;
            if (clkCount_ >= div) {
                clkCount_ = 0;
                nextBar = true;
            }
        }
        if (nextBar) {
            barIdx_ = (barIdx_ + 1) & 3;
            barTrigCnt_ = pulseSamps;
        }

        const int root = std::clamp(static_cast<int>(std::lround(getParam(2 + barIdx_))), 0, 11);
        const int q = std::clamp(static_cast<int>(std::lround(getParam(6 + barIdx_))), 0, 5);
        for (int v = 0; v < 4; ++v) {
            if (ctx.outputs[v]) ctx.outputs[v][s] = sanitizeVolt(static_cast<float>(root + QUAL[q][v]) / 12.0f);
        }
        if (ctx.outputs[4]) ctx.outputs[4][s] = (barTrigCnt_ > 0) ? (--barTrigCnt_, GATE_HIGH_V) : 0.0f;
    }
}

// ============================================================================
// 71. CHRD·3 — Diatonic Scale Harmonizer (3-Voice Voicing)
// ============================================================================
CvChrd3::CvChrd3(int32_t id)
    : Module(id, ModuleType::CV_CHRD3, /*in*/3, /*out*/3, /*params*/4) {
    setParam(0, 2.0f);  // SCALE (0=CHROM, 1=MAJ, 2=MIN, 3=PENT, 4=DOR)
    setParam(1, 0.0f);  // KEY (C..B)
    setParam(2, 0.0f);  // VOICING (0=CLOSE, 1=OPEN, 2=DROP-2, 3=SUS, 4=POWER)
    setParam(3, 0.0f);  // SPREAD (+oct on top harmony)
    reset(48000.0f);
}

void CvChrd3::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
}

void CvChrd3::process(const ProcessContext& ctx) noexcept {
    // Diatonic degree offsets for (harm1, harm2) across 5 voicings
    static constexpr int H1[5] = { 2, 4, 2, 3, 4 }; // 3rd, 5th, 3rd, 4th, 5th
    static constexpr int H2[5] = { 4, 9, 6, 4, 7 }; // 5th, 10th, 7th, 5th, Oct
    const int n = ctx.blockSize;
    const int scale = std::clamp(static_cast<int>(std::lround(getParam(0))), 0, 15);
    const int baseKey = std::clamp(static_cast<int>(std::lround(getParam(1))), 0, 11);
    const int baseVoic = std::clamp(static_cast<int>(std::lround(getParam(2))), 0, 4);
    const int spreadOct = (getParam(3) >= 0.5f) ? 12 : 0;

    for (int s = 0; s < n; ++s) {
        const float inVo = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const int voic = std::clamp(baseVoic + (ctx.inputConnected[1] ? static_cast<int>(std::lround(ctx.inputs[1][s] * 0.5f)) : 0), 0, 4);
        const int key  = (baseKey + (ctx.inputConnected[2] ? static_cast<int>(std::lround(ctx.inputs[2][s] * 12.0f)) : 0) + 120) % 12;

        const int inSemi = static_cast<int>(std::lround(inVo * 12.0f));
        const int qSemi = quantizeSemi(inSemi, scale, key);
        // Find closest diatonic degree for qSemi
        int bestDeg = 0;
        int bestErr = 999;
        for (int d = -24; d <= 36; ++d) {
            const int scSemi = degreeToSemi(d, scale) + key;
            const int err = std::abs(scSemi - qSemi);
            if (err < bestErr) { bestErr = err; bestDeg = d; }
        }
        const int s0 = degreeToSemi(bestDeg, scale) + key;
        const int s1 = degreeToSemi(bestDeg + H1[voic], scale) + key;
        const int s2 = degreeToSemi(bestDeg + H2[voic], scale) + key + spreadOct;

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(static_cast<float>(s0) / 12.0f);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(static_cast<float>(s1) / 12.0f);
        if (ctx.outputs[2]) ctx.outputs[2][s] = sanitizeVolt(static_cast<float>(s2) / 12.0f);
    }
}

// ============================================================================
// 72. MARK·1 — Melodic Gravity / Markov Note Walker
// ============================================================================
SeqMarkov1::SeqMarkov1(int32_t id)
    : Module(id, ModuleType::SEQ_MARK1, /*in*/4, /*out*/3, /*params*/6) {
    setParam(0, 0.55f); // GRAVITY (pull toward Root/5th)
    setParam(1, 0.35f); // LEAP (stepwise <-> wide arpeggio)
    setParam(2, 0.80f); // DENSITY (note vs rest)
    setParam(3, 2.0f);  // SCALE (MIN)
    setParam(4, 0.0f);  // KEY (C)
    setParam(5, 0.50f); // RANGE (octaves)
    reset(48000.0f);
}

void SeqMarkov1::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    clkTrig_.reset(); rstTrig_.reset();
    curDegree_ = 0;
    curVo_ = 0.0f;
    gateCnt_ = accCnt_ = 0;
}

void SeqMarkov1::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float grvBase = std::clamp(getParam(0), 0.0f, 1.0f);
    const float leapBase = std::clamp(getParam(1), 0.0f, 1.0f);
    const float dens = std::clamp(getParam(2), 0.0f, 1.0f);
    const int scale = std::clamp(static_cast<int>(std::lround(getParam(3))), 0, 15);
    const int key = std::clamp(static_cast<int>(std::lround(getParam(4))), 0, 11);
    const int maxDeg = 5 + static_cast<int>(std::lround(std::clamp(getParam(5), 0.0f, 1.0f) * 14.0f));
    const int gateSamps = std::max(1, static_cast<int>(0.030f * sr));
    const int accSamps  = std::max(1, static_cast<int>(0.015f * sr));

    for (int s = 0; s < n; ++s) {
        if (ctx.inputConnected[1] && rstTrig_.process(ctx.inputs[1][s])) {
            curDegree_ = 0;
        }
        if (ctx.inputConnected[0] && clkTrig_.process(ctx.inputs[0][s])) {
            if (rand01(rng_) <= dens) {
                const float grv = std::clamp(grvBase + (ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.1f : 0.0f), 0.0f, 1.0f);
                const float leap = std::clamp(leapBase + (ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.1f : 0.0f), 0.0f, 1.0f);
                const int prev = curDegree_;
                const float r = rand01(rng_);
                if (r < grv * 0.45f) {
                    // Harmonic pull toward Root (0) or Fifth (4)
                    curDegree_ = (rand01(rng_) < 0.65f) ? 0 : 4;
                } else {
                    const int maxStep = 1 + static_cast<int>(leap * 5.0f);
                    const int delta = (rand01(rng_) < 0.5f ? 1 : -1) * (1 + static_cast<int>(rand01(rng_) * maxStep));
                    curDegree_ = std::clamp(curDegree_ + delta, 0, maxDeg);
                }
                curVo_ = static_cast<float>(degreeToSemi(curDegree_, scale) + key) / 12.0f;
                gateCnt_ = gateSamps;
                if (std::abs(curDegree_ - prev) >= 3 || curDegree_ == 0) accCnt_ = accSamps;
            }
        }
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(curVo_);
        if (ctx.outputs[1]) ctx.outputs[1][s] = (gateCnt_ > 0) ? (--gateCnt_, GATE_HIGH_V) : 0.0f;
        if (ctx.outputs[2]) ctx.outputs[2][s] = (accCnt_ > 0) ? (--accCnt_, GATE_HIGH_V) : 0.0f;
    }
}

// ============================================================================
// 73. SWNG·4 — Master Groove Clock (Swing / Humanize / Triplet / Accent)
// ============================================================================
ClkSwing4::ClkSwing4(int32_t id)
    : Module(id, ModuleType::CLK_SWNG4, /*in*/3, /*out*/4, /*params*/6) {
    setParam(0, 0.45f); // BPM (~120)
    setParam(1, 1.0f);  // RUN
    setParam(2, 0.35f); // SWING (50%..72%)
    setParam(3, 0.15f); // HUMAN (micro-timing jitter)
    setParam(4, 2.0f);  // ACC_N (0=2, 1=3, 2=4, 3=6, 4=8)
    setParam(5, 0.35f); // PW (gate length)
    reset(48000.0f);
}

void ClkSwing4::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    extClk_.reset(); rstTrig_.reset();
    phase_ = tripPhase_ = 0.0f;
    beatCount_ = 0;
    swingDelaySamps_ = -1;
    std::memset(trigCnt_, 0, sizeof(trigCnt_));
    samplesSinceExt_ = 0;
    extPeriod_ = sampleRate * 0.125f;
    extLocked_ = false;
}

void ClkSwing4::process(const ProcessContext& ctx) noexcept {
    static constexpr int ACC_DIVS[5] = { 2, 3, 4, 6, 8 };
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float bpm = 40.0f + std::clamp(getParam(0), 0.0f, 1.0f) * 200.0f;
    const bool running = getParam(1) >= 0.5f;
    const float swgBase = std::clamp(getParam(2), 0.0f, 1.0f);
    const float human = std::clamp(getParam(3), 0.0f, 1.0f);
    const int accN = ACC_DIVS[std::clamp(static_cast<int>(std::lround(getParam(4))), 0, 4)];
    const int pulseSamps = std::max(1, static_cast<int>((0.006f + std::clamp(getParam(5), 0.0f, 1.0f) * 0.035f) * sr));

    for (int s = 0; s < n; ++s) {
        if (ctx.inputConnected[1] && rstTrig_.process(ctx.inputs[1][s])) {
            phase_ = tripPhase_ = 0.0f; beatCount_ = 0; swingDelaySamps_ = -1;
        }

        float stepHz = (bpm / 60.0f) * 4.0f; // 16th notes
        bool stepTick = false;
        if (ctx.inputConnected[0]) {
            samplesSinceExt_++;
            if (extClk_.process(ctx.inputs[0][s])) {
                if (samplesSinceExt_ > 120 && samplesSinceExt_ < static_cast<int>(sr * 2.0f)) {
                    extPeriod_ = 0.7f * extPeriod_ + 0.3f * static_cast<float>(samplesSinceExt_);
                    extLocked_ = true;
                }
                samplesSinceExt_ = 0;
                stepTick = true;
            }
            if (extLocked_) stepHz = sr / std::max(120.0f, extPeriod_);
        } else if (running) {
            phase_ += stepHz * ctx.invSampleRate;
            if (phase_ >= 1.0f) { phase_ -= 1.0f; stepTick = true; }
        }

        if (running || ctx.inputConnected[0]) {
            tripPhase_ += stepHz * 0.75f * ctx.invSampleRate; // Triplet groove ratio!
            if (tripPhase_ >= 1.0f) {
                tripPhase_ -= 1.0f;
                trigCnt_[2] = pulseSamps;
            }
        }

        if (stepTick) {
            trigCnt_[0] = pulseSamps; // Straight MAIN
            const float swg = std::clamp(swgBase + (ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.1f : 0.0f), 0.0f, 1.0f);
            const float periodSamps = sr / std::max(0.5f, stepHz);
            const float jitter = human * rand01(rng_) * periodSamps * 0.12f;
            if ((beatCount_ & 1) == 0) {
                if (jitter < 4.0f) trigCnt_[1] = pulseSamps;
                else swingDelaySamps_ = static_cast<int>(jitter);
            } else {
                // Odd 16th note pushed late by swing (up to +44% of a 16th = 72% swing!)
                swingDelaySamps_ = std::max(1, static_cast<int>(periodSamps * swg * 0.44f + jitter));
            }
            if ((beatCount_ % accN) == 0) trigCnt_[3] = pulseSamps;
            beatCount_++;
        }

        if (swingDelaySamps_ > 0) {
            swingDelaySamps_--;
            if (swingDelaySamps_ == 0) {
                trigCnt_[1] = pulseSamps;
                swingDelaySamps_ = -1;
            }
        }

        for (int i = 0; i < 4; ++i) {
            if (ctx.outputs[i]) ctx.outputs[i][s] = (trigCnt_[i] > 0) ? (--trigCnt_[i], GATE_HIGH_V) : 0.0f;
        }
    }
}

// ============================================================================
// 74. QUAD·L — Quad Phase-Locked LFO Bank
// ============================================================================
ModQuadLfo::ModQuadLfo(int32_t id)
    : Module(id, ModuleType::MOD_QUADL, /*in*/3, /*out*/4, /*params*/6) {
    setParam(0, 0.38f); // RATE
    setParam(1, 0.45f); // SPREAD (phase/detune/div)
    setParam(2, 0.80f); // DEPTH
    setParam(3, 1.0f);  // MODE (0=FREE, 1=QUAD 90°, 2=PHASE, 3=DIVIDE)
    setParam(4, 0.0f);  // SHAPE (0=SINE, 1=TRI, 2=SAW, 3=SQR)
    setParam(5, 1.0f);  // BIPOLAR (±5V) vs UNIPOLAR (0..+10V)
    reset(48000.0f);
}

void ModQuadLfo::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    rstTrig_.reset();
    std::memset(phases_, 0, sizeof(phases_));
}

void ModQuadLfo::process(const ProcessContext& ctx) noexcept {
    static constexpr float DIV_RATIOS[4] = { 1.0f, 0.5f, 1.0f / 3.0f, 0.25f };
    const int n = ctx.blockSize;
    const float invSr = ctx.invSampleRate;
    const float rateP = std::clamp(getParam(0), 0.0f, 1.0f);
    const float spreadP = std::clamp(getParam(1), 0.0f, 1.0f);
    const float depth = std::clamp(getParam(2), 0.0f, 1.0f);
    const int mode = std::clamp(static_cast<int>(std::lround(getParam(3))), 0, 3);
    const int shape = std::clamp(static_cast<int>(std::lround(getParam(4))), 0, 3);
    const bool bipolar = getParam(5) >= 0.5f;

    for (int s = 0; s < n; ++s) {
        if (ctx.inputConnected[2] && rstTrig_.process(ctx.inputs[2][s])) {
            std::memset(phases_, 0, sizeof(phases_));
        }
        const float rCv = ctx.inputConnected[0] ? ctx.inputs[0][s] * 0.12f : 0.0f;
        const float mCv = ctx.inputConnected[1] ? ctx.inputs[1][s] * 0.1f : 0.0f;
        const float baseHz = 0.05f * std::pow(2.0f, std::clamp(rateP + rCv, 0.0f, 1.2f) * 8.5f);
        const float spr = std::clamp(spreadP + mCv, 0.0f, 1.0f);

        phases_[0] += baseHz * invSr;
        if (phases_[0] >= 1.0f) phases_[0] -= std::floor(phases_[0]);

        for (int i = 0; i < 4; ++i) {
            float p = phases_[0];
            if (mode == 0) {
                // Free spread ratios
                if (i > 0) {
                    const float mult = 1.0f + static_cast<float>(i) * (0.15f + spr * 0.85f);
                    phases_[i] += baseHz * mult * invSr;
                    if (phases_[i] >= 1.0f) phases_[i] -= std::floor(phases_[i]);
                    p = phases_[i];
                }
            } else if (mode == 1) {
                p = phases_[0] + static_cast<float>(i) * 0.25f; // True 0/90/180/270 quadrature!
            } else if (mode == 2) {
                p = phases_[0] + static_cast<float>(i) * spr * 0.33f; // Continuous phase fan
            } else {
                if (i > 0) {
                    phases_[i] += baseHz * DIV_RATIOS[i] * invSr;
                    if (phases_[i] >= 1.0f) phases_[i] -= std::floor(phases_[i]);
                    p = phases_[i];
                }
            }
            p -= std::floor(p);

            float w = 0.0f;
            if (shape == 0) w = std::sin(TWO_PI_F * p);
            else if (shape == 1) w = 4.0f * std::fabs(p - 0.5f) - 1.0f;
            else if (shape == 2) w = 2.0f * p - 1.0f;
            else w = (p < 0.5f) ? 1.0f : -1.0f;

            const float outV = bipolar ? (w * 5.0f * depth) : ((w * 0.5f + 0.5f) * 10.0f * depth);
            if (ctx.outputs[i]) ctx.outputs[i][s] = sanitizeVolt(outV);
        }
    }
}

// ============================================================================
// 75. CURV·8 — 8-Stage Drawable Motion / Automation Sequencer
// ============================================================================
ModCurv8::ModCurv8(int32_t id)
    : Module(id, ModuleType::MOD_CURV8, /*in*/3, /*out*/2, /*params*/13) {
    setParam(0, 0.35f); // RATE (internal clock)
    setParam(1, 0.65f); // SMOOTH (0=stepped, 1=silky spline)
    setParam(2, 1.0f);  // LOOP (1=loop, 0=one-shot)
    setParam(3, 0.0f);  // BIPOLAR (0=0..+5V, 1=±5V)
    setParam(4, 8.0f);  // LEN (1..8)
    static constexpr float DEF_C[8] = { 0.15f, 0.45f, 0.85f, 0.60f, 0.95f, 0.50f, 0.30f, 0.10f };
    for (int i = 0; i < 8; ++i) setParam(5 + i, DEF_C[i]);
    reset(48000.0f);
}

void ModCurv8::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    clkTrig_.reset(); rstTrig_.reset();
    phase_ = 0.0f; step_ = 0; doneOneShot_ = false; outVal_ = 0.0f; eocCnt_ = 0;
}

void ModCurv8::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float rateHz = 0.25f * std::pow(2.0f, std::clamp(getParam(0), 0.0f, 1.0f) * 6.5f);
    const float smBase = std::clamp(getParam(1), 0.0f, 1.0f);
    const bool loop = getParam(2) >= 0.5f;
    const bool bipolar = getParam(3) >= 0.5f;
    const int len = std::clamp(static_cast<int>(std::lround(getParam(4))), 1, 8);
    const int eocSamps = std::max(1, static_cast<int>(0.010f * sr));

    for (int s = 0; s < n; ++s) {
        if (ctx.inputConnected[1] && rstTrig_.process(ctx.inputs[1][s])) {
            step_ = 0; phase_ = 0.0f; doneOneShot_ = false;
        }
        bool advance = false;
        if (ctx.inputConnected[0]) {
            if (clkTrig_.process(ctx.inputs[0][s])) advance = true;
        } else if (!doneOneShot_) {
            phase_ += rateHz * ctx.invSampleRate;
            if (phase_ >= 1.0f) { phase_ -= 1.0f; advance = true; }
        }
        if (advance && !doneOneShot_) {
            step_++;
            if (step_ >= len) {
                eocCnt_ = eocSamps;
                if (loop) step_ = 0;
                else { step_ = len - 1; doneOneShot_ = true; }
            }
        }

        const float sm = std::clamp(smBase + (ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float tgt = std::clamp(getParam(5 + step_), 0.0f, 1.0f);
        const float coeff = (sm < 0.02f) ? 1.0f : (1.0f - std::exp(-1.0f / ((0.002f + sm * sm * 0.18f) * sr)));
        outVal_ += coeff * (tgt - outVal_);

        const float outV = bipolar ? ((outVal_ * 2.0f - 1.0f) * 5.0f) : (outVal_ * 5.0f);
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(outV);
        if (ctx.outputs[1]) ctx.outputs[1][s] = (eocCnt_ > 0) ? (--eocCnt_, GATE_HIGH_V) : 0.0f;
    }
}

} // namespace patchcart
