#include "patchcart/modules.hpp"

#include <algorithm>
#include <array>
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

inline float polyBlep(float t, float dt) noexcept {
    if (dt <= 1e-7f) return 0.0f;
    if (t < dt) {
        const float x = t / dt;
        return x + x - x * x - 1.0f;
    } else if (t > 1.0f - dt) {
        const float x = (t - 1.0f) / dt;
        return x * x + x + x + 1.0f;
    }
    return 0.0f;
}

// 16 musical scales (matching QNT·2 / CART·4 / TURG·1 / MARK·1)
inline int quantizeSemi16(int semi, int scaleIdx, int rootKey = 0) noexcept {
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

inline int degreeToSemi16(int degree, int scaleIdx) noexcept {
    static constexpr int LEN[16] = { 12, 7, 7, 5, 7, 5, 7, 7, 7, 7, 7, 6, 6, 5, 5, 8 };
    static constexpr int NOTES[16][12] = {
        { 0,1,2,3,4,5,6,7,8,9,10,11 }, // 0  Chromatic
        { 0,2,4,5,7,9,11, 0,0,0,0,0 }, // 1  Major
        { 0,2,3,5,7,8,10, 0,0,0,0,0 }, // 2  Natural Minor
        { 0,3,5,7,10, 0,0,0,0,0,0,0 }, // 3  Minor Pentatonic
        { 0,2,3,5,7,9,10, 0,0,0,0,0 }, // 4  Dorian
        { 0,2,4,7,9, 0,0,0,0,0,0,0 },  // 5  Major Pentatonic
        { 0,1,3,5,7,8,10, 0,0,0,0,0 }, // 6  Phrygian
        { 0,2,4,6,7,9,11, 0,0,0,0,0 }, // 7  Lydian
        { 0,2,4,5,7,9,10, 0,0,0,0,0 }, // 8  Mixolydian
        { 0,2,3,5,7,8,11, 0,0,0,0,0 }, // 9  Harmonic Minor
        { 0,2,3,5,7,9,11, 0,0,0,0,0 }, // 10 Melodic Minor
        { 0,3,5,6,7,10, 0,0,0,0,0,0 }, // 11 Blues
        { 0,2,4,6,8,10, 0,0,0,0,0,0 }, // 12 Whole Tone
        { 0,2,3,7,8, 0,0,0,0,0,0,0 },  // 13 Hirajoshi
        { 0,1,5,7,10, 0,0,0,0,0,0,0 }, // 14 In Sen
        { 0,2,3,5,6,8,9,11, 0,0,0,0 }, // 15 Diminished
    };
    const int sc = std::clamp(scaleIdx, 0, 15);
    const int n = LEN[sc];
    const int oct = (degree >= 0) ? (degree / n) : ((degree - n + 1) / n);
    const int idx = degree - oct * n;
    return oct * 12 + NOTES[sc][idx];
}

inline int semiToDegree16(int semi, int scaleIdx, int rootKey) noexcept {
    static constexpr int LEN[16] = { 12, 7, 7, 5, 7, 5, 7, 7, 7, 7, 7, 6, 6, 5, 5, 8 };
    const int sc = std::clamp(scaleIdx, 0, 15);
    const int n = LEN[sc];
    const int rel = semi - rootKey;
    const int oct = (rel >= 0) ? (rel / 12) : ((rel - 11) / 12);
    const int note = rel - oct * 12;
    int bestIdx = 0;
    int bestDist = 99;
    for (int i = 0; i < n; ++i) {
        const int s = degreeToSemi16(i, sc);
        const int d = std::abs(s - note);
        if (d < bestDist) {
            bestDist = d;
            bestIdx = i;
        }
    }
    return oct * n + bestIdx;
}

inline float median3(float a, float b, float c) noexcept {
    if (a > b) std::swap(a, b);
    if (b > c) std::swap(b, c);
    if (a > b) std::swap(a, b);
    return b;
}

} // namespace

// ============================================================================
// 100. STAG·8 — 8-Stage Pulse-Count Performance Sequencer
// ============================================================================
SeqStag8::SeqStag8(int32_t id)
    : Module(id, ModuleType::SEQ_STAG8, /*in*/4, /*out*/4, /*params*/32) {
    static constexpr float kDefPitch[8] = { 0.00f, 0.21f, 0.30f, 0.42f, 0.50f, 0.63f, 0.50f, 0.30f };
    static constexpr float kDefPulse[8] = { 2.0f,  1.0f,  3.0f,  1.0f,  2.0f,  1.0f,  2.0f,  1.0f  };
    static constexpr float kDefMode[8]  = { 1.0f,  0.0f,  2.0f,  4.0f,  1.0f,  5.0f,  0.0f,  3.0f  };
    for (int i = 0; i < 8; ++i) {
        setParam(i,      kDefPitch[i]); // 0..7   Stage 1..8 Pitch (0..1 -> 0..24 st)
        setParam(8 + i,  kDefPulse[i]); // 8..15  Stage 1..8 Pulse Count (1..8)
        setParam(16 + i, kDefMode[i]);  // 16..23 Stage 1..8 Gate Mode (0=1ST,1=ALL,2=HOLD,3=REST,4=RATCH,5=SLIDE)
    }
    setParam(24, 3.0f);  // SCALE (Minor Pentatonic)
    setParam(25, 0.0f);  // ROOT (C)
    setParam(26, 0.0f);  // DIR (0=FWD, 1=REV, 2=PING, 3=RAND)
    setParam(27, 8.0f);  // LEN (1..8 stages)
    setParam(28, 0.30f); // GLIDE
    setParam(29, 0.55f); // GATE_W
    setParam(30, 0.42f); // INT_BPM (~119 BPM)
    setParam(31, 0.0f);  // EDIT_STG (0..7)
    reset(48000.0f);
}

void SeqStag8::reset(float sampleRate) noexcept {
    clkTrig_.reset();
    rstTrig_.reset();
    clkPhase_ = 0.0f;
    samplesSinceClk_ = static_cast<int>(sampleRate * 0.125f);
    estStepSamples_  = static_cast<int>(sampleRate * 0.125f);
    curStage_ = 0;
    curPulse_ = 0;
    pingDir_ = 1;
    targetPitchV_ = 0.0f;
    curPitchV_ = 0.0f;
    sliding_ = false;
    gateCnt_ = 0;
    gateHigh_ = false;
    ratchRem_ = 0;
    ratchPeriod_ = 2000;
    ratchTimer_ = 0;
    ratchPulse_ = 0;
    eosPulse_ = 0;
    rng_ = 0x57A60008u ^ static_cast<uint32_t>(id_ * 977);
}

void SeqStag8::process(const ProcessContext& ctx) noexcept {
    const int scale   = std::clamp(static_cast<int>(std::lround(getParam(24))), 0, 15);
    const int rootKey = std::clamp(static_cast<int>(std::lround(getParam(25))), 0, 11);
    const int baseDir = std::clamp(static_cast<int>(std::lround(getParam(26))), 0, 3);
    const int len     = std::clamp(static_cast<int>(std::lround(getParam(27))), 1, 8);
    const float glide = std::clamp(getParam(28), 0.0f, 1.0f);
    const float gateW = std::clamp(getParam(29), 0.05f, 0.95f);
    const float bpm   = 60.0f + std::clamp(getParam(30), 0.0f, 1.0f) * 140.0f;
    const float intStepHz = (bpm / 60.0f) * 4.0f; // 16th-note internal clock
    const float dtInt = intStepHz * ctx.invSampleRate;

    const bool extClk = ctx.inputConnected[0];
    const float* inClk   = ctx.inputs[0];
    const float* inRst   = ctx.inputs[1];
    const float* inDirCv = ctx.inputs[2];
    const float* inTrans = ctx.inputs[3];

    float* outPitch = ctx.outputs[0];
    float* outGate  = ctx.outputs[1];
    float* outRatch = ctx.outputs[2];
    float* outEos   = ctx.outputs[3];

    const float glideTau = 0.004f + glide * 0.16f;
    const float glideCoeff = 1.0f - std::exp(-ctx.invSampleRate / glideTau);
    const int trigSamps = std::max(1, static_cast<int>(ctx.sampleRate * 0.005f));

    for (int i = 0; i < ctx.blockSize; ++i) {
        samplesSinceClk_ = std::min(samplesSinceClk_ + 1, static_cast<int>(ctx.sampleRate * 2.0f));

        if (ctx.inputConnected[1] && rstTrig_.process(inRst[i])) {
            curStage_ = 0;
            curPulse_ = 0;
            pingDir_ = 1;
        }

        bool tick = false;
        if (extClk) {
            if (clkTrig_.process(inClk[i])) {
                tick = true;
                estStepSamples_ = std::clamp(samplesSinceClk_, 480, static_cast<int>(ctx.sampleRate * 1.5f));
                samplesSinceClk_ = 0;
            }
        } else {
            clkPhase_ += dtInt;
            if (clkPhase_ >= 1.0f) {
                clkPhase_ -= 1.0f;
                tick = true;
                estStepSamples_ = std::max(480, static_cast<int>(ctx.sampleRate / intStepHz));
                samplesSinceClk_ = 0;
            }
        }

        if (tick) {
            if (curStage_ >= len) curStage_ = 0;
            const int stgPulses = std::clamp(static_cast<int>(std::lround(getParam(8 + curStage_))), 1, 8);
            const int stgMode   = std::clamp(static_cast<int>(std::lround(getParam(16 + curStage_))), 0, 5);
            const int rawSemi   = static_cast<int>(std::lround(std::clamp(getParam(curStage_), 0.0f, 1.0f) * 24.0f));
            const int qSemi     = quantizeSemi16(rawSemi, scale, rootKey);
            targetPitchV_       = static_cast<float>(qSemi) / 12.0f;

            sliding_ = (stgMode == 5);
            if (!sliding_) curPitchV_ = targetPitchV_;

            const int stepGateLen = std::max(trigSamps, static_cast<int>(static_cast<float>(estStepSamples_) * gateW));
            switch (stgMode) {
                case 0: // 1ST pulse only
                    if (curPulse_ == 0) gateCnt_ = stepGateLen;
                    break;
                case 1: // ALL pulses
                    gateCnt_ = stepGateLen;
                    break;
                case 2: // HOLD across entire stage
                    gateCnt_ = estStepSamples_ + trigSamps;
                    break;
                case 3: // REST
                    gateCnt_ = 0;
                    break;
                case 4: // RATCH (3x burst per pulse!)
                    gateCnt_ = std::max(trigSamps, estStepSamples_ / 6);
                    ratchPeriod_ = std::max(trigSamps * 2, estStepSamples_ / 3);
                    ratchTimer_ = ratchPeriod_;
                    ratchRem_ = 2;
                    ratchPulse_ = trigSamps;
                    break;
                case 5: // SLIDE (legato glide + trigger on first pulse)
                    gateCnt_ = estStepSamples_ + trigSamps;
                    break;
            }

            // Advance pulse / stage
            curPulse_++;
            if (curPulse_ >= stgPulses) {
                curPulse_ = 0;
                int dir = baseDir;
                if (ctx.inputConnected[2]) {
                    const int cvOff = static_cast<int>(std::lround(inDirCv[i] * 0.4f));
                    dir = ((dir + cvOff) % 4 + 4) % 4;
                }
                if (len <= 1) {
                    curStage_ = 0;
                    eosPulse_ = trigSamps;
                } else if (dir == 0) { // FWD
                    curStage_++;
                    if (curStage_ >= len) { curStage_ = 0; eosPulse_ = trigSamps; }
                } else if (dir == 1) { // REV
                    curStage_--;
                    if (curStage_ < 0) { curStage_ = len - 1; eosPulse_ = trigSamps; }
                } else if (dir == 2) { // PING-PONG
                    curStage_ += pingDir_;
                    if (curStage_ >= len - 1) { curStage_ = len - 1; pingDir_ = -1; }
                    else if (curStage_ <= 0)  { curStage_ = 0; pingDir_ = 1; eosPulse_ = trigSamps; }
                } else { // RAND
                    curStage_ = static_cast<int>(nextU32(rng_) % static_cast<uint32_t>(len));
                    if (curStage_ == 0) eosPulse_ = trigSamps;
                }
            }
        }

        if (ratchRem_ > 0) {
            if (--ratchTimer_ <= 0) {
                ratchRem_--;
                ratchTimer_ = ratchPeriod_;
                ratchPulse_ = trigSamps;
                gateCnt_ = std::max(gateCnt_, std::max(trigSamps, ratchPeriod_ / 2));
            }
        }

        if (sliding_) {
            curPitchV_ += (targetPitchV_ - curPitchV_) * glideCoeff;
        }
        const float transV = ctx.inputConnected[3] ? inTrans[i] : 0.0f;

        gateHigh_ = (gateCnt_ > 0);
        if (gateCnt_ > 0) gateCnt_--;
        const bool ratchHi = (ratchPulse_ > 0);
        if (ratchPulse_ > 0) ratchPulse_--;
        const bool eosHi = (eosPulse_ > 0);
        if (eosPulse_ > 0) eosPulse_--;

        outPitch[i] = sanitizeVolt(curPitchV_ + transV);
        outGate[i]  = gateHigh_ ? GATE_HIGH_V : 0.0f;
        outRatch[i] = ratchHi   ? GATE_HIGH_V : 0.0f;
        outEos[i]   = eosHi     ? GATE_HIGH_V : 0.0f;
    }
}

// ============================================================================
// 101. DICE·1 — Stochastic Rhythm + Melody Dice Sequencer
// ============================================================================
SeqDice1::SeqDice1(int32_t id)
    : Module(id, ModuleType::SEQ_DICE1, /*in*/4, /*out*/4, /*params*/19) {
    setParam(0, 4.0f);   // SCALE (Dorian)
    setParam(1, 0.0f);   // ROOT (C)
    setParam(2, 0.0f);   // RHY_LOCK (0=LIVE, 1=LOCKED)
    setParam(3, 0.0f);   // MEL_LOCK (0=LIVE, 1=LOCKED)
    setParam(4, 0.65f);  // DENSITY
    setParam(5, 0.32f);  // VARIATION
    setParam(6, 0.55f);  // RANGE (1..3 oct)
    setParam(7, 0.45f);  // BIAS
    setParam(8, 16.0f);  // LEN (4..16)
    setParam(9, 0.0f);   // REROLL button
    static constexpr float kDefDeg[7] = { 0.95f, 0.42f, 0.78f, 0.38f, 0.88f, 0.52f, 0.68f };
    for (int d = 0; d < 7; ++d) setParam(10 + d, kDefDeg[d]);
    setParam(17, 0.42f); // INT_BPM
    setParam(18, 0.50f); // GATE_LEN
    reset(48000.0f);
}

void SeqDice1::rollRhythm(float density, float variation) noexcept {
    for (int i = 0; i < 16; ++i) {
        const float beatBoost = ((i & 3) == 0) ? 0.18f : (((i & 1) == 0) ? 0.05f : -0.08f);
        rhyHit_[i]   = rand01(rng_) < std::clamp(density + beatBoost, 0.05f, 0.98f);
        rhyAcc_[i]   = rhyHit_[i] && (rand01(rng_) < 0.25f + variation * 0.35f);
        rhyRatch_[i] = rhyHit_[i] && (rand01(rng_) < variation * 0.28f);
    }
    rhyHit_[0] = true; // anchor downbeat
}

void SeqDice1::rollMelody(float range, float bias) noexcept {
    float weights[7];
    float sum = 0.0f;
    for (int d = 0; d < 7; ++d) {
        weights[d] = std::max(0.02f, getParam(10 + d));
        sum += weights[d];
    }
    const int maxOct = std::clamp(1 + static_cast<int>(std::lround(range * 2.0f)), 1, 3);
    for (int i = 0; i < 16; ++i) {
        float pick = rand01(rng_) * sum;
        int deg = 0;
        for (int d = 0; d < 7; ++d) {
            pick -= weights[d];
            if (pick <= 0.0f) { deg = d; break; }
        }
        melDeg_[i] = deg;
        const float octR = rand01(rng_) + (bias - 0.5f) * 0.7f;
        melOct_[i] = std::clamp(static_cast<int>(std::floor(octR * static_cast<float>(maxOct))), 0, maxOct - 1);
        melVel_[i] = 1.6f + rand01(rng_) * 3.4f;
    }
}

void SeqDice1::reset(float sampleRate) noexcept {
    clkTrig_.reset();
    rstTrig_.reset();
    rerollTrig_.reset();
    prevRerollParam_ = getParam(9);
    clkPhase_ = 0.0f;
    samplesSinceClk_ = static_cast<int>(sampleRate * 0.125f);
    estStepSamples_  = static_cast<int>(sampleRate * 0.125f);
    stepIdx_ = 0;
    lastDegree_ = 0;
    curPitchV_ = 0.0f;
    curVelV_ = 3.0f;
    gateCnt_ = 0;
    gateHigh_ = false;
    accCnt_ = 0;
    ratchTimer_ = 0;
    rng_ = 0xD1CE0001u ^ static_cast<uint32_t>(id_ * 1301);
    rollRhythm(getParam(4), getParam(5));
    rollMelody(getParam(6), getParam(7));
}

void SeqDice1::process(const ProcessContext& ctx) noexcept {
    const int scale   = std::clamp(static_cast<int>(std::lround(getParam(0))), 0, 15);
    const int rootKey = std::clamp(static_cast<int>(std::lround(getParam(1))), 0, 11);
    rhyLocked_        = getParam(2) >= 0.5f;
    melLocked_        = getParam(3) >= 0.5f;
    const float densBase = std::clamp(getParam(4), 0.0f, 1.0f);
    const float var   = std::clamp(getParam(5), 0.0f, 1.0f);
    const float range = std::clamp(getParam(6), 0.0f, 1.0f);
    const float bias  = std::clamp(getParam(7), 0.0f, 1.0f);
    const int len     = std::clamp(static_cast<int>(std::lround(getParam(8))), 4, 16);
    const float rerollP = getParam(9);
    const float bpm   = 60.0f + std::clamp(getParam(17), 0.0f, 1.0f) * 140.0f;
    const float gateW = std::clamp(getParam(18), 0.10f, 0.90f);
    const float intStepHz = (bpm / 60.0f) * 4.0f;
    const float dtInt = intStepHz * ctx.invSampleRate;

    if (std::fabs(rerollP - prevRerollParam_) > 0.25f) {
        prevRerollParam_ = rerollP;
        if (!rhyLocked_ || (rhyLocked_ && melLocked_)) rollRhythm(densBase, var);
        if (!melLocked_ || (rhyLocked_ && melLocked_)) rollMelody(range, bias);
    }

    const bool extClk = ctx.inputConnected[0];
    const float* inClk    = ctx.inputs[0];
    const float* inRst    = ctx.inputs[1];
    const float* inDensCv = ctx.inputs[2];
    const float* inReroll = ctx.inputs[3];

    float* outPitch = ctx.outputs[0];
    float* outGate  = ctx.outputs[1];
    float* outAcc   = ctx.outputs[2];
    float* outVel   = ctx.outputs[3];

    const int trigSamps = std::max(1, static_cast<int>(ctx.sampleRate * 0.005f));

    for (int i = 0; i < ctx.blockSize; ++i) {
        samplesSinceClk_ = std::min(samplesSinceClk_ + 1, static_cast<int>(ctx.sampleRate * 2.0f));
        const float dens = std::clamp(densBase + (ctx.inputConnected[2] ? inDensCv[i] * 0.1f : 0.0f), 0.02f, 0.99f);

        if (ctx.inputConnected[3] && rerollTrig_.process(inReroll[i])) {
            if (!rhyLocked_) rollRhythm(dens, var);
            if (!melLocked_) rollMelody(range, bias);
        }
        if (ctx.inputConnected[1] && rstTrig_.process(inRst[i])) {
            stepIdx_ = 0;
        }

        bool tick = false;
        if (extClk) {
            if (clkTrig_.process(inClk[i])) {
                tick = true;
                estStepSamples_ = std::clamp(samplesSinceClk_, 480, static_cast<int>(ctx.sampleRate * 1.5f));
                samplesSinceClk_ = 0;
            }
        } else {
            clkPhase_ += dtInt;
            if (clkPhase_ >= 1.0f) {
                clkPhase_ -= 1.0f;
                tick = true;
                estStepSamples_ = std::max(480, static_cast<int>(ctx.sampleRate / intStepHz));
                samplesSinceClk_ = 0;
            }
        }

        if (tick) {
            const int s = stepIdx_ % len;
            bool hit = rhyHit_[s];
            bool acc = rhyAcc_[s];
            bool ratch = rhyRatch_[s];
            if (!rhyLocked_) {
                const float beatBoost = ((s & 3) == 0) ? 0.18f : (((s & 1) == 0) ? 0.04f : -0.06f);
                hit = rand01(rng_) < std::clamp(dens + beatBoost, 0.04f, 0.98f);
                acc = hit && (rand01(rng_) < 0.25f + var * 0.35f);
                ratch = hit && (rand01(rng_) < var * 0.25f);
                rhyHit_[s] = hit;
                rhyAcc_[s] = acc;
                rhyRatch_[s] = ratch;
            }

            if (hit) {
                int deg = melDeg_[s];
                int oct = melOct_[s];
                float vel = melVel_[s];
                if (!melLocked_) {
                    float sum = 0.0f;
                    for (int d = 0; d < 7; ++d) sum += std::max(0.02f, getParam(10 + d));
                    float pick = rand01(rng_) * sum;
                    deg = 0;
                    for (int d = 0; d < 7; ++d) {
                        pick -= std::max(0.02f, getParam(10 + d));
                        if (pick <= 0.0f) { deg = d; break; }
                    }
                    const int maxOct = std::clamp(1 + static_cast<int>(std::lround(range * 2.0f)), 1, 3);
                    const float octR = rand01(rng_) + (bias - 0.5f) * 0.7f;
                    oct = std::clamp(static_cast<int>(std::floor(octR * static_cast<float>(maxOct))), 0, maxOct - 1);
                    vel = 1.6f + rand01(rng_) * 3.4f;
                    melDeg_[s] = deg;
                    melOct_[s] = oct;
                    melVel_[s] = vel;
                }
                lastDegree_ = deg;
                const int semi = degreeToSemi16(deg, scale) + oct * 12 + rootKey;
                curPitchV_ = static_cast<float>(semi) / 12.0f;
                curVelV_ = acc ? std::min(5.0f, vel + 1.2f) : vel;
                gateCnt_ = std::max(trigSamps, static_cast<int>(static_cast<float>(estStepSamples_) * gateW));
                if (acc) accCnt_ = trigSamps;
                if (ratch) ratchTimer_ = std::max(trigSamps * 2, estStepSamples_ / 2);
            }
            stepIdx_ = (stepIdx_ + 1) % len;
        }

        if (ratchTimer_ > 0) {
            if (--ratchTimer_ == 0) {
                gateCnt_ = std::max(gateCnt_, std::max(trigSamps, estStepSamples_ / 4));
            }
        }

        gateHigh_ = (gateCnt_ > 0);
        if (gateCnt_ > 0) gateCnt_--;
        const bool accHi = (accCnt_ > 0);
        if (accCnt_ > 0) accCnt_--;

        outPitch[i] = sanitizeVolt(curPitchV_);
        outGate[i]  = gateHigh_ ? GATE_HIGH_V : 0.0f;
        outAcc[i]   = accHi     ? GATE_HIGH_V : 0.0f;
        outVel[i]   = sanitizeVolt(curVelV_);
    }
}

// ============================================================================
// 102. QVCO·4 — Quad Precision 1V/Oct & Chord/Unison VCO
// ============================================================================
OscQvco4::OscQvco4(int32_t id)
    : Module(id, ModuleType::OSC_QVCO4, /*in*/6, /*out*/5, /*params*/12) {
    setParam(0, 0.50f);  // TUNE (C4)
    setParam(1, 2.0f);   // MODE (0=INDEP, 1=UNISON, 2=CHORD, 3=OCTAVE)
    setParam(2, 0.0f);   // WAVE (0=SAW, 1=TRI, 2=PLS, 3=SIN)
    setParam(3, 0.28f);  // SPREAD
    setParam(4, 0.50f);  // PW / SHAPE
    setParam(5, 0.0f);   // FM AMT
    setParam(6, 0.50f);  // TRIM 1
    setParam(7, 0.50f);  // TRIM 2
    setParam(8, 0.50f);  // TRIM 3
    setParam(9, 0.50f);  // TRIM 4
    setParam(10, 0.14f); // DRIFT
    setParam(11, 0.25f); // DRIVE
    reset(48000.0f);
}

void OscQvco4::reset(float /*sampleRate*/) noexcept {
    for (int v = 0; v < 4; ++v) {
        phase_[v]   = 0.17f * static_cast<float>(v);
        triInt_[v]  = 0.0f;
        driftPh_[v] = 0.23f * static_cast<float>(v);
    }
    tuneSm_.reset(getParam(0));
    spreadSm_.reset(getParam(3));
    pwSm_.reset(getParam(4));
    lastMode_ = 0;
    mixPeak_ = 0.0f;
}

void OscQvco4::process(const ProcessContext& ctx) noexcept {
    static constexpr float kChords[8][4] = {
        { 0.0f,  4.0f,  7.0f, 12.0f }, // Major
        { 0.0f,  3.0f,  7.0f, 12.0f }, // Minor
        { 0.0f,  4.0f,  7.0f, 11.0f }, // Maj7
        { 0.0f,  3.0f,  7.0f, 10.0f }, // Min7
        { 0.0f,  4.0f,  7.0f, 10.0f }, // Dom7
        { 0.0f,  5.0f,  7.0f, 12.0f }, // Sus4
        { 0.0f,  4.0f,  7.0f, 14.0f }, // Add9
        { 0.0f,  7.0f, 12.0f, 19.0f }, // 5th Stack
    };
    static constexpr float kOctStack[4] = { -12.0f, 0.0f, 12.0f, 24.0f };
    static constexpr float kUnisonPos[4] = { -1.5f, -0.5f, 0.5f, 1.5f };
    static constexpr float kDriftRates[4] = { 0.19f, 0.27f, 0.33f, 0.41f };

    const float tuneBase   = tuneSm_.step(getParam(0));
    const int mode         = std::clamp(static_cast<int>(std::lround(getParam(1))), 0, 3);
    const int wave         = std::clamp(static_cast<int>(std::lround(getParam(2))), 0, 3);
    const float spreadBase = spreadSm_.step(getParam(3));
    const float pw         = std::clamp(0.10f + pwSm_.step(getParam(4)) * 0.80f, 0.10f, 0.90f);
    const float fmAmt      = std::clamp(getParam(5), 0.0f, 1.0f) * 2.0f;
    const float driftAmt   = std::clamp(getParam(10), 0.0f, 1.0f) * 0.018f; // up to ~22 cents
    const float drive      = 1.0f + std::clamp(getParam(11), 0.0f, 1.0f) * 2.2f;
    lastMode_ = mode;

    float trimSemi[4];
    for (int v = 0; v < 4; ++v) trimSemi[v] = (getParam(6 + v) - 0.5f) * 14.0f; // ±7 st

    const float* inVo[4] = { ctx.inputs[0], ctx.inputs[1], ctx.inputs[2], ctx.inputs[3] };
    const float* inFm    = ctx.inputs[4];
    const float* inSprCv = ctx.inputs[5];

    float* outV[4] = { ctx.outputs[0], ctx.outputs[1], ctx.outputs[2], ctx.outputs[3] };
    float* outMix  = ctx.outputs[4];

    const float baseOct = (tuneBase - 0.5f) * 4.0f; // ±2 oct around C4
    float pk = 0.0f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float spr = std::clamp(spreadBase + (ctx.inputConnected[5] ? inSprCv[i] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float fmV = ctx.inputConnected[4] ? inFm[i] * 0.2f * fmAmt : 0.0f;
        const int chordIdx = std::clamp(static_cast<int>(std::floor(spr * 7.999f)), 0, 7);

        float sum = 0.0f;
        for (int v = 0; v < 4; ++v) {
            driftPh_[v] += kDriftRates[v] * ctx.invSampleRate;
            if (driftPh_[v] >= 1.0f) driftPh_[v] -= 1.0f;
            const float driftOct = std::sin(driftPh_[v] * TWO_PI_F) * driftAmt;

            // Inputs 2..4 normal to V/O 1 when unpatched!
            const float voIn = ctx.inputConnected[v] ? inVo[v][i] : (ctx.inputConnected[0] ? inVo[0][i] : 0.0f);
            float modeSemi = 0.0f;
            if (mode == 1) { // UNISON
                modeSemi = kUnisonPos[v] * spr * 0.45f; // up to ±67 cents lush swarm
            } else if (mode == 2) { // CHORD
                modeSemi = kChords[chordIdx][v];
            } else if (mode == 3) { // OCTAVE
                modeSemi = kOctStack[v] + kUnisonPos[v] * spr * 0.15f;
            } else { // INDEP (subtle detune spread)
                modeSemi = kUnisonPos[v] * spr * 0.08f;
            }

            const float oct = baseOct + voIn + (trimSemi[v] + modeSemi) / 12.0f + driftOct + fmV;
            const float hz = std::clamp(C4_HZ * std::exp2(std::clamp(oct, -5.0f, 6.0f)), 8.0f, ctx.sampleRate * 0.42f);
            const float dt = hz * ctx.invSampleRate;

            phase_[v] += dt;
            if (phase_[v] >= 1.0f) phase_[v] -= 1.0f;

            float sig = 0.0f;
            if (wave == 0) { // PolyBLEP Saw
                sig = 2.0f * phase_[v] - 1.0f - polyBlep(phase_[v], dt);
            } else if (wave == 1) { // PolyBLEP Triangle
                float sq = (phase_[v] < 0.5f ? 1.0f : -1.0f);
                sq += polyBlep(phase_[v], dt);
                float p2 = phase_[v] + 0.5f;
                if (p2 >= 1.0f) p2 -= 1.0f;
                sq -= polyBlep(p2, dt);
                triInt_[v] = dt * sq * 4.0f + (1.0f - dt * 0.25f) * triInt_[v];
                sig = std::clamp(triInt_[v], -1.2f, 1.2f);
            } else if (wave == 2) { // PolyBLEP Pulse
                sig = (phase_[v] < pw ? 1.0f : -1.0f);
                sig += polyBlep(phase_[v], dt);
                float p2 = phase_[v] - pw;
                if (p2 < 0.0f) p2 += 1.0f;
                sig -= polyBlep(p2, dt);
            } else { // Sine
                sig = std::sin(phase_[v] * TWO_PI_F);
            }

            const float outS = sanitizeVolt(sig * AUDIO_NOMINAL_V);
            outV[v][i] = outS;
            sum += sig * 0.34f;
        }

        const float mixV = sanitizeVolt(fastTanh(sum * drive) * AUDIO_NOMINAL_V);
        outMix[i] = mixV;
        pk = std::max(pk, std::fabs(mixV));
    }
    mixPeak_ = pk;
}

// ============================================================================
// 103. VOIC·4 — 4-Voice Inversion & Voice-Leading Chord Quantizer
// ============================================================================
CvVoic4::CvVoic4(int32_t id)
    : Module(id, ModuleType::CV_VOIC4, /*in*/5, /*out*/5, /*params*/10) {
    setParam(0, 1.0f);  // SCALE (Major)
    setParam(1, 0.0f);  // KEY (C)
    setParam(2, 0.0f);  // QUALITY (0=DIATONIC,1=MAJ7,2=MIN7,3=DOM7,4=SUS4,5=ADD9,6=MIN9,7=DIM7)
    setParam(3, 0.0f);  // INVERSION (0=ROOT,1=1ST,2=2ND,3=3RD)
    setParam(4, 0.0f);  // VOICING (0=CLOSE,1=DROP2,2=OPEN,3=WIDE)
    setParam(5, 0.65f); // LEAD (voice-leading pull)
    setParam(6, 0.15f); // STRUM (0..120ms)
    setParam(7, 0.50f); // OCTAVE (-2..+2)
    setParam(8, 1.0f);  // BASS_LOCK (1=anchor V1 bass root)
    setParam(9, 0.0f);  // TRIG_MODE (0=CONT, 1=LATCH)
    reset(48000.0f);
}

void CvVoic4::reset(float /*sampleRate*/) noexcept {
    strumTrig_.reset();
    curSemi_[0] = targetSemi_[0] = 0;
    curSemi_[1] = targetSemi_[1] = 4;
    curSemi_[2] = targetSemi_[2] = 7;
    curSemi_[3] = targetSemi_[3] = 11;
    for (int v = 0; v < 4; ++v) strumDelay_[v] = 0;
    lastKeySig_ = -999999;
    strumGateCnt_ = 0;
    initialized_ = false;
}

void CvVoic4::process(const ProcessContext& ctx) noexcept {
    static constexpr int kQualOffsets[8][4] = {
        { 0, 4, 7, 11 }, // 0 DIATONIC (computed from scale degrees below!)
        { 0, 4, 7, 11 }, // 1 MAJ7
        { 0, 3, 7, 10 }, // 2 MIN7
        { 0, 4, 7, 10 }, // 3 DOM7
        { 0, 5, 7, 12 }, // 4 SUS4
        { 0, 4, 7, 14 }, // 5 ADD9
        { 0, 3, 7, 14 }, // 6 MIN9
        { 0, 3, 6,  9 }, // 7 DIM7
    };

    const int scale   = std::clamp(static_cast<int>(std::lround(getParam(0))), 0, 15);
    const int rootKey = std::clamp(static_cast<int>(std::lround(getParam(1))), 0, 11);
    const int qualBase = std::clamp(static_cast<int>(std::lround(getParam(2))), 0, 7);
    const int invBase  = std::clamp(static_cast<int>(std::lround(getParam(3))), 0, 3);
    const int voicBase = std::clamp(static_cast<int>(std::lround(getParam(4))), 0, 3);
    const float leadAmt = std::clamp(getParam(5), 0.0f, 1.0f);
    const float strumMs = std::clamp(getParam(6), 0.0f, 1.0f) * 120.0f;
    const int octOff    = static_cast<int>(std::lround((getParam(7) - 0.5f) * 4.0f)) * 12;
    const bool bassLock = getParam(8) >= 0.5f;
    const bool latchMode = getParam(9) >= 0.5f;

    const float* inRoot = ctx.inputs[0];
    const float* inInv  = ctx.inputs[1];
    const float* inQual = ctx.inputs[2];
    const float* inStrum = ctx.inputs[3];
    const float* inSpread = ctx.inputs[4];

    float* outV[4] = { ctx.outputs[0], ctx.outputs[1], ctx.outputs[2], ctx.outputs[3] };
    float* outGate = ctx.outputs[4];
    const int trigSamps = std::max(1, static_cast<int>(ctx.sampleRate * 0.008f));

    for (int i = 0; i < ctx.blockSize; ++i) {
        const bool trigRose = ctx.inputConnected[3] && strumTrig_.process(inStrum[i]);
        const float rootV   = ctx.inputConnected[0] ? inRoot[i] : 0.0f;
        const int rawSemi   = static_cast<int>(std::lround(rootV * 12.0f));
        const int qRoot     = quantizeSemi16(rawSemi, scale, rootKey) + octOff;

        const int inv  = std::clamp(invBase + (ctx.inputConnected[1] ? static_cast<int>(std::lround(inInv[i] * 0.5f)) : 0), 0, 3);
        const int qual = std::clamp(qualBase + (ctx.inputConnected[2] ? static_cast<int>(std::lround(inQual[i] * 0.8f)) : 0), 0, 7);
        const int voic = std::clamp(voicBase + (ctx.inputConnected[4] ? static_cast<int>(std::lround(inSpread[i] * 0.5f)) : 0), 0, 3);

        const int sig = (qRoot + 128) * 1024 + qual * 64 + inv * 16 + voic * 4 + (bassLock ? 1 : 0);
        const bool shouldUpdate = (!initialized_) || trigRose || (!latchMode && sig != lastKeySig_);

        if (shouldUpdate) {
            int notes[4];
            if (qual == 0) {
                // Diatonic 7th chord built cleanly from the active 16-scale degrees!
                const int deg0 = semiToDegree16(qRoot, scale, rootKey);
                notes[0] = degreeToSemi16(deg0,     scale) + rootKey;
                notes[1] = degreeToSemi16(deg0 + 2, scale) + rootKey;
                notes[2] = degreeToSemi16(deg0 + 4, scale) + rootKey;
                notes[3] = degreeToSemi16(deg0 + 6, scale) + rootKey;
            } else {
                for (int v = 0; v < 4; ++v) notes[v] = qRoot + kQualOffsets[qual][v];
            }

            // Apply chord inversion (raise bottom `inv` notes by +1 octave)
            for (int k = 0; k < inv; ++k) notes[k] += 12;
            std::sort(notes, notes + 4);

            // Apply voicing spread (CLOSE, DROP2, OPEN, WIDE)
            if (voic == 1) { // DROP-2: drop 2nd highest voice down an octave
                notes[2] -= 12;
                std::sort(notes, notes + 4);
            } else if (voic == 2) { // OPEN
                notes[1] += 12;
                notes[3] += 12;
                std::sort(notes, notes + 4);
            } else if (voic == 3) { // WIDE
                notes[0] -= 12;
                notes[2] += 12;
                notes[3] += 12;
            }

            // Voice-leading smoothness: pull each voice to the closest octave to its previous pitch!
            if (initialized_ && leadAmt > 0.25f) {
                const int startV = bassLock ? 1 : 0;
                const int maxDist = (leadAmt > 0.7f) ? 6 : 9;
                for (int v = startV; v < 4; ++v) {
                    int n = notes[v];
                    const int prev = curSemi_[v];
                    while (n - prev > maxDist) n -= 12;
                    while (prev - n > maxDist) n += 12;
                    notes[v] = n;
                }
            }
            if (bassLock) notes[0] = qRoot;

            const int stepDelay = static_cast<int>(strumMs * 0.001f * ctx.sampleRate * 0.333f);
            for (int v = 0; v < 4; ++v) {
                targetSemi_[v] = notes[v];
                if (!initialized_ || stepDelay <= 0) {
                    curSemi_[v] = notes[v];
                    strumDelay_[v] = 0;
                } else {
                    strumDelay_[v] = v * stepDelay;
                }
            }
            if (initialized_) strumGateCnt_ = trigSamps;
            lastKeySig_ = sig;
            initialized_ = true;
        }

        for (int v = 0; v < 4; ++v) {
            if (strumDelay_[v] > 0) {
                if (--strumDelay_[v] == 0) {
                    curSemi_[v] = targetSemi_[v];
                    strumGateCnt_ = trigSamps;
                }
            } else {
                curSemi_[v] = targetSemi_[v];
            }
            outV[v][i] = sanitizeVolt(static_cast<float>(curSemi_[v]) / 12.0f);
        }

        outGate[i] = (strumGateCnt_ > 0) ? GATE_HIGH_V : 0.0f;
        if (strumGateCnt_ > 0) strumGateCnt_--;
    }
}

// ============================================================================
// 104. WOGL·1 — Audio-Rate Chaos Randomizer + Attractor Snap
// ============================================================================
ModWogl1::ModWogl1(int32_t id)
    : Module(id, ModuleType::MOD_WOGL1, /*in*/4, /*out*/6, /*params*/8) {
    setParam(0, 0.42f); // RATE (internal clock)
    setParam(1, 0.55f); // CHAOS
    setParam(2, 0.50f); // INFLUENCE (ego/id)
    setParam(3, 0.0f);  // SNAP (0=FREE, 1=SNAP 8, 2=SNAP 16)
    setParam(4, 0.46f); // AUDIO_P (Woggle VCO pitch)
    setParam(5, 0.45f); // SLEW
    setParam(6, 0.40f); // BURST_D
    setParam(7, 0.0f);  // BIPOLAR (0=±5V, 1=0..5V)
    reset(48000.0f);
}

void ModWogl1::reset(float /*sampleRate*/) noexcept {
    clkTrig_.reset();
    clkPhase_ = 0.0f;
    clkHigh_ = false;
    steppedV_ = 0.0f;
    smoothV_ = 0.0f;
    smoothTarget_ = 0.0f;
    woglPh_ = 0.0f;
    ringPh_ = 0.0f;
    snapWrite_ = 0;
    snapRead_ = 0;
    lastSnapMode_ = 0;
    burstRem_ = 0;
    burstTimer_ = 0;
    burstPulse_ = 0;
    rng_ = 0x90661E01u ^ static_cast<uint32_t>(id_ * 733);
    for (int i = 0; i < 16; ++i) {
        snapStep_[i]   = randBip(rng_) * 4.0f;
        snapSmooth_[i] = randBip(rng_) * 3.5f;
    }
}

void ModWogl1::process(const ProcessContext& ctx) noexcept {
    const float rateBase  = std::clamp(getParam(0), 0.0f, 1.0f);
    const float chaosBase = std::clamp(getParam(1), 0.0f, 1.0f);
    const float influence = std::clamp(getParam(2), 0.0f, 1.0f);
    const int snapParam   = std::clamp(static_cast<int>(std::lround(getParam(3))), 0, 2);
    const float audioP    = std::clamp(getParam(4), 0.0f, 1.0f);
    const float slew      = std::clamp(getParam(5), 0.0f, 1.0f);
    const float burstD    = std::clamp(getParam(6), 0.0f, 1.0f);
    const bool unipolar   = getParam(7) >= 0.5f;

    const bool extClk = ctx.inputConnected[0];
    const float* inClk   = ctx.inputs[0];
    const float* inRate  = ctx.inputs[1];
    const float* inChaos = ctx.inputs[2];
    const float* inSnap  = ctx.inputs[3];

    float* outStep  = ctx.outputs[0];
    float* outSmth  = ctx.outputs[1];
    float* outWogl  = ctx.outputs[2];
    float* outRing  = ctx.outputs[3];
    float* outBurst = ctx.outputs[4];
    float* outClk   = ctx.outputs[5];

    const float slewTau = 0.002f + slew * 0.28f;
    const float slewCoeff = 1.0f - std::exp(-ctx.invSampleRate / slewTau);
    const int trigSamps = std::max(1, static_cast<int>(ctx.sampleRate * 0.004f));

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float rNorm = std::clamp(rateBase + (ctx.inputConnected[1] ? inRate[i] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float clkHz = 0.35f * std::exp2(rNorm * 6.8f); // 0.35 .. 39 Hz
        const float chaos = std::clamp(chaosBase + (ctx.inputConnected[2] ? inChaos[i] * 0.1f : 0.0f), 0.0f, 1.0f);

        int snapMode = snapParam;
        if (ctx.inputConnected[3] && inSnap[i] >= GATE_RISE_V) {
            snapMode = (snapParam == 0) ? 1 : snapParam; // Gate on SNAP TRG engages Attractor Snap!
        }
        lastSnapMode_ = snapMode;

        bool tick = false;
        if (extClk) {
            tick = clkTrig_.process(inClk[i]);
            clkHigh_ = clkTrig_.high;
        } else {
            clkPhase_ += clkHz * ctx.invSampleRate;
            if (clkPhase_ >= 1.0f) {
                clkPhase_ -= 1.0f;
                tick = true;
            }
            clkHigh_ = (clkPhase_ < 0.35f);
        }

        if (tick) {
            if (snapMode == 0) {
                // Free chaotic woggle walk: blends ego inertia with wild chaotic jumps
                const float jump = randBip(rng_) * (1.2f + chaos * 4.5f);
                const float nextS = steppedV_ * (1.0f - influence * 0.85f) + jump * (0.35f + influence * 0.65f);
                steppedV_ = std::clamp(nextS, -5.0f, 5.0f);
                smoothTarget_ = std::clamp(smoothTarget_ * 0.4f + randBip(rng_) * 5.0f * (0.3f + chaos * 0.7f), -5.0f, 5.0f);
                snapStep_[snapWrite_]   = steppedV_;
                snapSmooth_[snapWrite_] = smoothTarget_;
                snapWrite_ = (snapWrite_ + 1) & 15;
                snapRead_  = snapWrite_;
            } else {
                // Attractor Snap groove-freeze! Loops the last 8 or 16 chaotic steps cleanly!
                const int loopLen = (snapMode == 1) ? 8 : 16;
                const int idx = ((snapWrite_ - loopLen + (snapRead_ % loopLen)) % 16 + 16) & 15;
                steppedV_     = snapStep_[idx];
                smoothTarget_ = snapSmooth_[idx];
                snapRead_     = (snapRead_ + 1) % loopLen;
            }

            if (rand01(rng_) < burstD) {
                burstRem_ = 1 + static_cast<int>(rand01(rng_) * (2.0f + chaos * 4.0f));
                burstTimer_ = std::max(trigSamps * 2, static_cast<int>(ctx.sampleRate / std::max(8.0f, clkHz * 4.0f)));
                burstPulse_ = trigSamps;
            }
        }

        if (burstRem_ > 0 && --burstTimer_ <= 0) {
            burstRem_--;
            burstTimer_ = std::max(trigSamps * 2, static_cast<int>(ctx.sampleRate / std::max(12.0f, clkHz * 5.0f)));
            burstPulse_ = trigSamps;
        }

        smoothV_ += (smoothTarget_ - smoothV_) * slewCoeff;

        // Audio-rate Woggle VCO & Ring-Mod Chaos VCO
        const float baseAudioHz = 55.0f * std::exp2(audioP * 5.0f); // 55 .. 1760 Hz
        const float woglHz = std::clamp(baseAudioHz * std::exp2((steppedV_ * 0.25f + smoothV_ * 0.20f) * (0.2f + chaos)), 20.0f, 9000.0f);
        const float ringHz = std::clamp(baseAudioHz * 1.414f * std::exp2(smoothV_ * 0.35f * (0.3f + chaos)), 20.0f, 9000.0f);
        woglPh_ += woglHz * ctx.invSampleRate;
        if (woglPh_ >= 1.0f) woglPh_ -= 1.0f;
        ringPh_ += ringHz * ctx.invSampleRate;
        if (ringPh_ >= 1.0f) ringPh_ -= 1.0f;

        const float wSin = std::sin(woglPh_ * TWO_PI_F);
        const float rSin = std::sin(ringPh_ * TWO_PI_F);

        const float stepOut = unipolar ? (steppedV_ * 0.5f + 2.5f) : steppedV_;
        const float smthOut = unipolar ? (smoothV_  * 0.5f + 2.5f) : smoothV_;

        outStep[i]  = sanitizeVolt(stepOut);
        outSmth[i]  = sanitizeVolt(smthOut);
        outWogl[i]  = sanitizeVolt(wSin * AUDIO_NOMINAL_V);
        outRing[i]  = sanitizeVolt(wSin * rSin * AUDIO_NOMINAL_V);
        outBurst[i] = (burstPulse_ > 0) ? GATE_HIGH_V : 0.0f;
        outClk[i]   = clkHigh_ ? GATE_HIGH_V : 0.0f;
        if (burstPulse_ > 0) burstPulse_--;
    }
}

// ============================================================================
// 105. CENT·3 — 3-Voice Harmonic Centroid & Vowel-Tilt Additive Synth
// ============================================================================
VoxCent3::VoxCent3(int32_t id)
    : Module(id, ModuleType::VOX_CENT3, /*in*/6, /*out*/3, /*params*/11) {
    setParam(0, 0.45f); // TUNE
    setParam(1, 0.50f); // TONIC (harmonic spread)
    setParam(2, 0.48f); // CENTROID (spectral center of gravity)
    setParam(3, 0.40f); // FLUX (harmonic width & shimmer)
    setParam(4, 0.0f);  // INTERVAL (0=MAJ,1=MIN,2=FIFTH,3=SUS4,4=MAJ7,5=MIN7,6=OCT,7=JUST)
    setParam(5, 0.50f); // TILT (Vowel formant A-E-I-O-U)
    setParam(6, 0.0f);  // FREEZE (Spectral Freeze)
    setParam(7, 0.62f); // DECAY (internal LPG)
    setParam(8, 0.18f); // DETUNE
    setParam(9, 0.25f); // DRIVE
    setParam(10, 0.85f);// LEVEL
    reset(48000.0f);
}

void VoxCent3::reset(float /*sampleRate*/) noexcept {
    gateTrig_.reset();
    phase_[0] = 0.0f;
    phase_[1] = 0.31f;
    phase_[2] = 0.67f;
    shimmerPh_ = 0.0f;
    frozen_ = false;
    env_ = 0.0f;
    lastCent_ = 0.48f;
    lastTilt_ = 0.50f;
    for (int h = 0; h < 8; ++h) frozenWeights_[h] = 1.0f / static_cast<float>(h + 1);
    tuneSm_.reset(getParam(0));
    centSm_.reset(getParam(2));
    tiltSm_.reset(getParam(5));
}

void VoxCent3::process(const ProcessContext& ctx) noexcept {
    // 3-voice harmonic interval ratios (tonic, middle, upper)
    static constexpr float kIntervals[8][3] = {
        { 1.0f, 1.25992f, 1.49831f }, // 0 MAJ (1, M3, P5)
        { 1.0f, 1.18921f, 1.49831f }, // 1 MIN (1, m3, P5)
        { 1.0f, 1.49831f, 2.00000f }, // 2 FIFTH (1, P5, Oct)
        { 1.0f, 1.33484f, 1.49831f }, // 3 SUS4 (1, P4, P5)
        { 1.0f, 1.25992f, 1.88775f }, // 4 MAJ7 (1, M3, M7)
        { 1.0f, 1.18921f, 1.78180f }, // 5 MIN7 (1, m3, m7)
        { 1.0f, 2.00000f, 3.00000f }, // 6 OCT (1, 2x, 3x)
        { 1.0f, 1.25000f, 1.50000f }, // 7 JUST (pure 4:5:6!)
    };
    // 5 vowel formant profiles across 8 partials (A, E, I, O, U)
    static constexpr float kVowels[5][8] = {
        { 1.00f, 0.85f, 0.95f, 0.65f, 0.45f, 0.30f, 0.18f, 0.10f }, // A
        { 0.90f, 0.55f, 0.40f, 0.85f, 0.95f, 0.60f, 0.35f, 0.20f }, // E
        { 0.95f, 0.30f, 0.20f, 0.35f, 0.65f, 0.95f, 0.80f, 0.50f }, // I
        { 1.00f, 0.95f, 0.55f, 0.28f, 0.18f, 0.12f, 0.08f, 0.05f }, // O
        { 1.00f, 0.65f, 0.22f, 0.12f, 0.10f, 0.08f, 0.05f, 0.04f }, // U
    };

    const float tuneBase = tuneSm_.step(getParam(0));
    const float tonic    = std::clamp(getParam(1), 0.0f, 1.0f);
    const float centBase = centSm_.step(getParam(2));
    const float fluxBase = std::clamp(getParam(3), 0.0f, 1.0f);
    const int intIdx     = std::clamp(static_cast<int>(std::lround(getParam(4))), 0, 7);
    const float tiltBase = tiltSm_.step(getParam(5));
    const bool freezeBtn = getParam(6) >= 0.5f;
    const float decay    = std::clamp(getParam(7), 0.0f, 1.0f);
    const float detune   = std::clamp(getParam(8), 0.0f, 1.0f) * 0.012f;
    const float drive    = 1.0f + std::clamp(getParam(9), 0.0f, 1.0f) * 2.0f;
    const float level    = std::clamp(getParam(10), 0.0f, 1.0f);

    const bool hasGate   = ctx.inputConnected[1];
    const float* inVo    = ctx.inputs[0];
    const float* inGate  = ctx.inputs[1];
    const float* inCent  = ctx.inputs[2];
    const float* inFlux  = ctx.inputs[3];
    const float* inTilt  = ctx.inputs[4];
    const float* inFrz   = ctx.inputs[5];

    float* outHarm  = ctx.outputs[0];
    float* outNoise = ctx.outputs[1];
    float* outSub   = ctx.outputs[2];

    const float decCoeff = std::exp(-ctx.invSampleRate / (0.045f + decay * 2.1f));
    const float baseOct  = (tuneBase - 0.5f) * 4.0f;

    // Compute block-rate partial weights (frozen or live centroid × vowel tilt!)
    const bool wantFreeze = freezeBtn || (ctx.inputConnected[5] && inFrz[0] >= GATE_RISE_V);
    const float centNow = std::clamp(centBase + (ctx.inputConnected[2] ? inCent[0] * 0.1f : 0.0f), 0.0f, 1.0f);
    const float fluxNow = std::clamp(fluxBase + (ctx.inputConnected[3] ? inFlux[0] * 0.1f : 0.0f), 0.0f, 1.0f);
    const float tiltNow = std::clamp(tiltBase + (ctx.inputConnected[4] ? inTilt[0] * 0.1f : 0.0f), 0.0f, 1.0f);
    lastCent_ = centNow;
    lastTilt_ = tiltNow;

    float w[8];
    if (wantFreeze && frozen_) {
        for (int h = 0; h < 8; ++h) w[h] = frozenWeights_[h];
    } else {
        const float centerH = 0.5f + centNow * 6.8f; // partial 1..8
        const float sigma   = 0.75f + fluxNow * 3.0f;
        const float inv2s2  = 1.0f / (2.0f * sigma * sigma);
        const float vPos    = tiltNow * 4.0f;
        const int v0        = std::clamp(static_cast<int>(std::floor(vPos)), 0, 3);
        const float vf      = std::clamp(vPos - static_cast<float>(v0), 0.0f, 1.0f);
        float normSum = 0.0f;
        for (int h = 0; h < 8; ++h) {
            const float d = static_cast<float>(h) - centerH;
            const float bell = std::exp(-(d * d) * inv2s2);
            const float vow  = kVowels[v0][h] * (1.0f - vf) + kVowels[v0 + 1][h] * vf;
            w[h] = bell * vow;
            normSum += w[h];
        }
        const float invN = (normSum > 1e-4f) ? (1.0f / normSum) : 1.0f;
        for (int h = 0; h < 8; ++h) {
            w[h] *= invN;
            frozenWeights_[h] = w[h];
        }
    }
    frozen_ = wantFreeze;

    const float spreadScale = 0.5f + tonic; // tonic scales chord voicing width subtly

    for (int i = 0; i < ctx.blockSize; ++i) {
        if (hasGate) {
            if (gateTrig_.process(inGate[i])) env_ = 1.0f;
            if (gateTrig_.high) env_ += (1.0f - env_) * 0.02f;
            else env_ *= decCoeff;
        } else {
            env_ += (1.0f - env_) * 0.005f; // lush continuous drone when unpatched
        }

        const float vo = ctx.inputConnected[0] ? inVo[i] : 0.0f;
        const float f0 = std::clamp(C4_HZ * 0.5f * std::exp2(std::clamp(baseOct + vo, -4.0f, 5.0f)), 24.0f, 3500.0f);

        shimmerPh_ += (0.8f + fluxNow * 5.2f) * ctx.invSampleRate;
        if (shimmerPh_ >= 1.0f) shimmerPh_ -= 1.0f;
        const float shim = std::sin(shimmerPh_ * TWO_PI_F) * fluxNow * 0.14f;

        float triadSum = 0.0f;
        float chimeSum = 0.0f;
        for (int v = 0; v < 3; ++v) {
            const float ratio = 1.0f + (kIntervals[intIdx][v] - 1.0f) * (v == 0 ? 1.0f : std::clamp(spreadScale, 0.5f, 1.5f));
            const float det = (v == 1 ? detune : (v == 2 ? -detune : 0.0f));
            const float fV = std::clamp(f0 * ratio * (1.0f + det), 20.0f, ctx.sampleRate * 0.25f);
            phase_[v] += fV * ctx.invSampleRate;
            if (phase_[v] >= 1.0f) phase_[v] -= 1.0f;

            // Chebyshev / harmonic recurrence for fast zero-alloc 8-partial additive synthesis!
            const float th = phase_[v] * TWO_PI_F;
            const float c1 = std::cos(th);
            const float s1 = std::sin(th);
            float sn = s1, cn = c1;
            float vOut = 0.0f;
            for (int h = 0; h < 8; ++h) {
                if (fV * static_cast<float>(h + 1) < ctx.sampleRate * 0.44f) {
                    vOut += sn * w[h];
                }
                const float nextS = sn * c1 + cn * s1;
                const float nextC = cn * c1 - sn * s1;
                sn = nextS;
                cn = nextC;
            }
            triadSum += vOut * 0.52f;
            chimeSum += std::sin(th * (2.0f + static_cast<float>(v)) + vOut * (1.8f + fluxNow * 3.0f) + shim) * 0.38f;
        }

        const float subSig = std::sin(phase_[0] * TWO_PI_F) * 0.75f + std::sin(phase_[0] * PI_F) * 0.25f;
        const float amp = env_ * level;

        outHarm[i]  = sanitizeVolt(fastTanh(triadSum * drive) * amp * AUDIO_NOMINAL_V);
        outNoise[i] = sanitizeVolt(fastTanh(chimeSum * drive) * amp * AUDIO_NOMINAL_V);
        outSub[i]   = sanitizeVolt(subSig * amp * AUDIO_NOMINAL_V);
    }
}

// ============================================================================
// 106. ESP·1 — External Signal Processor & Pitch-to-CV Extractor
// ============================================================================
PlayEsp1::PlayEsp1(int32_t id)
    : Module(id, ModuleType::PLAY_ESP1, /*in*/3, /*out*/5, /*params*/9) {
    setParam(0, 0.45f); // GAIN (+0..+36 dB)
    setParam(1, 0.14f); // LOW CUT (HPF)
    setParam(2, 0.85f); // HIGH CUT (LPF)
    setParam(3, 0.12f); // ENV ATK
    setParam(4, 0.38f); // ENV REL
    setParam(5, 0.28f); // THRESH
    setParam(6, 0.25f); // TRACK_GL (pitch smoothing)
    setParam(7, 0.50f); // PITCH_OFS (±2 oct)
    setParam(8, 0.0f);  // QUANT (0=FREE, 1=SEMI)
    reset(48000.0f);
}

void PlayEsp1::reset(float sampleRate) noexcept {
    hp1_ = hp2_ = hpPrev1_ = hpPrev2_ = 0.0f;
    lp1_ = lp2_ = 0.0f;
    envV_ = 0.0f;
    gateHigh_ = false;
    clipFlag_ = false;
    zcArmed_ = false;
    samplesSinceZc_ = 0;
    const float c4Per = sampleRate / C4_HZ;
    periodHist_[0] = periodHist_[1] = periodHist_[2] = c4Per;
    histIdx_ = 0;
    smoothPeriod_ = c4Per;
    detectedHz_ = C4_HZ;
    heldPitchV_ = 0.0f;
}

void PlayEsp1::process(const ProcessContext& ctx) noexcept {
    const float gainDb   = std::clamp(getParam(0), 0.0f, 1.0f) * 36.0f;
    const float gainLin  = std::exp2(gainDb / 6.0206f);
    const float hpHz     = 20.0f * std::exp2(std::clamp(getParam(1), 0.0f, 1.0f) * 6.6f); // 20 .. 1940 Hz
    const float lpBase   = std::clamp(getParam(2), 0.0f, 1.0f);
    const float atkTau   = 0.001f + std::clamp(getParam(3), 0.0f, 1.0f) * 0.149f;
    const float relTau   = 0.015f + std::clamp(getParam(4), 0.0f, 1.0f) * 0.785f;
    const float thrBase  = std::clamp(getParam(5), 0.02f, 0.98f);
    const float trkGlide = std::clamp(getParam(6), 0.0f, 1.0f);
    const float pitchOfs = (getParam(7) - 0.5f) * 4.0f; // ±2 oct
    const bool quantSemi = getParam(8) >= 0.5f;

    const float atkCoeff = 1.0f - std::exp(-ctx.invSampleRate / atkTau);
    const float relCoeff = 1.0f - std::exp(-ctx.invSampleRate / relTau);
    const float hpAlpha  = 1.0f / (1.0f + TWO_PI_F * hpHz * ctx.invSampleRate);
    const float pitchAlpha = 0.04f + (1.0f - trkGlide) * 0.35f;

    const bool hasIn = ctx.inputConnected[0];
    const float* inSig  = hasIn ? ctx.inputs[0] : ctx.micBlock;
    const float* inBpf  = ctx.inputs[1];
    const float* inThr  = ctx.inputs[2];

    float* outAmp   = ctx.outputs[0];
    float* outBpf   = ctx.outputs[1];
    float* outEnv   = ctx.outputs[2];
    float* outTrig  = ctx.outputs[3];
    float* outPitch = ctx.outputs[4];

    const int minPer = std::max(12, static_cast<int>(ctx.sampleRate / 2200.0f));
    const int maxPer = static_cast<int>(ctx.sampleRate / 45.0f);
    bool clipped = false;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float rawV = (inSig != nullptr) ? (hasIn ? inSig[i] : inSig[i] * AUDIO_NOMINAL_V) : 0.0f;
        const float driven = (rawV / AUDIO_NOMINAL_V) * gainLin;
        if (std::fabs(driven) > 1.2f) clipped = true;
        const float ampV = fastTanh(driven) * AUDIO_NOMINAL_V;

        // 2-pole HPF -> 2-pole LPF bandpass
        const float lpNorm = std::clamp(lpBase + (ctx.inputConnected[1] ? inBpf[i] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float lpHz   = std::clamp(220.0f * std::exp2(lpNorm * 6.0f), 120.0f, ctx.sampleRate * 0.42f);
        const float lpCoeff = std::clamp(TWO_PI_F * lpHz * ctx.invSampleRate / (1.0f + TWO_PI_F * lpHz * ctx.invSampleRate), 0.001f, 0.95f);

        hp1_ = hpAlpha * (hp1_ + ampV - hpPrev1_);
        hpPrev1_ = ampV;
        hp2_ = hpAlpha * (hp2_ + hp1_ - hpPrev2_);
        hpPrev2_ = hp1_;

        lp1_ += (hp2_ - lp1_) * lpCoeff;
        lp2_ += (lp1_ - lp2_) * lpCoeff;
        const float bpfV = lp2_;

        // Envelope follower (0..10V) + Schmitt trigger extractor
        const float rectV = std::min(10.0f, std::fabs(bpfV) * 2.2f);
        const float c = (rectV > envV_) ? atkCoeff : relCoeff;
        envV_ += (rectV - envV_) * c;

        const float thrV = std::clamp(thrBase + (ctx.inputConnected[2] ? inThr[i] * 0.1f : 0.0f), 0.02f, 0.98f) * 8.0f;
        if (!gateHigh_ && envV_ >= thrV) gateHigh_ = true;
        else if (gateHigh_ && envV_ <= thrV * 0.65f) gateHigh_ = false;

        // Pitch-to-CV extractor (hysteresis zero-crossing + 3-point median outlier filter)
        samplesSinceZc_ = std::min(samplesSinceZc_ + 1, maxPer + 100);
        const float hyst = std::max(0.08f, envV_ * 0.06f);
        if (bpfV < -hyst) {
            zcArmed_ = true;
        } else if (zcArmed_ && bpfV >= hyst) {
            zcArmed_ = false;
            if (envV_ > 0.25f && samplesSinceZc_ >= minPer && samplesSinceZc_ <= maxPer) {
                periodHist_[histIdx_] = static_cast<float>(samplesSinceZc_);
                histIdx_ = (histIdx_ + 1) % 3;
                const float med = median3(periodHist_[0], periodHist_[1], periodHist_[2]);
                smoothPeriod_ += (med - smoothPeriod_) * pitchAlpha;
                detectedHz_ = std::clamp(ctx.sampleRate / std::max(1.0f, smoothPeriod_), 45.0f, 2200.0f);
                float vo = std::log2(detectedHz_ / C4_HZ);
                if (quantSemi) vo = std::round(vo * 12.0f) / 12.0f;
                heldPitchV_ = vo;
            }
            samplesSinceZc_ = 0;
        }

        outAmp[i]   = sanitizeVolt(ampV);
        outBpf[i]   = sanitizeVolt(bpfV);
        outEnv[i]   = sanitizeVolt(envV_);
        outTrig[i]  = gateHigh_ ? GATE_HIGH_V : 0.0f;
        outPitch[i] = sanitizeVolt(heldPitchV_ + pitchOfs);
    }
    clipFlag_ = clipped;
}

// ============================================================================
// 107. LOOP·4 — 4-Track Micro-Cassette Varispeed Looper
// ============================================================================
FxLoop4::FxLoop4(int32_t id)
    : Module(id, ModuleType::FX_LOOP4, /*in*/6, /*out*/6, /*params*/25) {
    for (int t = 0; t < 4; ++t) {
        trkBuf_[t].assign(MAX_LOOP_SAMPLES, 0.0f);
    }
    setParam(0, 0.0f);   // SEL_TRK (0..3)
    setParam(1, 0.0f);   // REC (0=PLAY, 1=OVERDUB)
    setParam(2, 0.84f);  // DUB_FB (tape retention)
    setParam(3, 0.22f);  // WOBBLE (wow & flutter)
    setParam(4, 0.72f);  // TONE (cassette head LPF)
    setParam(5, 0.75f);  // MIX (dry/wet)
    setParam(6, 1.0f);   // SYNC_LEN (0=1s,1=2s,2=3s,3=4s)
    setParam(7, 0.0f);   // CLEAR button
    for (int t = 0; t < 4; ++t) {
        setParam(8 + t,  0.85f); // LVL 1..4
        setParam(12 + t, 0.50f); // SPD 1..4 (0.50 = 1.0x)
        setParam(16 + t, 0.0f);  // REV 1..4
    }
    setParam(20, 0.22f); // PAN 1
    setParam(21, 0.42f); // PAN 2
    setParam(22, 0.58f); // PAN 3
    setParam(23, 0.78f); // PAN 4
    setParam(24, 0.0f);  // PAUSE (0=RUN, 1=PAUSE)
    reset(48000.0f);
}

void FxLoop4::reset(float sampleRate) noexcept {
    for (int t = 0; t < 4; ++t) {
        std::fill(trkBuf_[t].begin(), trkBuf_[t].end(), 0.0f);
        readPos_[t]   = 0.0f;
        headPhase_[t] = 0.0f;
        toneLp_[t]    = 0.0f;
        wobblePh_[t]  = 0.21f * static_cast<float>(t);
    }
    clkTrig_.reset();
    samplesSinceClk_ = static_cast<int>(sampleRate * 0.5f);
    clkPeriod_       = static_cast<int>(sampleRate * 0.5f);
    clkLocked_       = false;
    prevClearParam_  = getParam(7);
}

void FxLoop4::process(const ProcessContext& ctx) noexcept {
    static constexpr float kWobbleRates[4] = { 0.41f, 0.53f, 0.67f, 0.79f };

    const int selTrk    = std::clamp(static_cast<int>(std::lround(getParam(0))), 0, 3);
    const bool recBtn   = getParam(1) >= 0.5f;
    const float dubBase = std::clamp(getParam(2), 0.0f, 1.0f);
    const float wobble  = std::clamp(getParam(3), 0.0f, 1.0f);
    const float tone    = std::clamp(getParam(4), 0.0f, 1.0f);
    const float mix     = std::clamp(getParam(5), 0.0f, 1.0f);
    const int syncLen   = std::clamp(static_cast<int>(std::lround(getParam(6))), 0, 3);
    const float clearP  = getParam(7);
    const bool paused   = getParam(24) >= 0.5f;

    if (std::fabs(clearP - prevClearParam_) > 0.25f) {
        prevClearParam_ = clearP;
        std::fill(trkBuf_[selTrk].begin(), trkBuf_[selTrk].end(), 0.0f);
    }

    float lvl[4], spd[4], panL[4], panR[4];
    bool rev[4];
    for (int t = 0; t < 4; ++t) {
        lvl[t] = std::clamp(getParam(8 + t), 0.0f, 1.0f);
        // 0.0 -> 0.5x (-1 oct), 0.5 -> 1.0x, 1.0 -> 2.0x (+1 oct)
        spd[t] = std::exp2((std::clamp(getParam(12 + t), 0.0f, 1.0f) - 0.5f) * 2.0f);
        rev[t] = getParam(16 + t) >= 0.5f;
        const float p = std::clamp(getParam(20 + t), 0.0f, 1.0f);
        panL[t] = std::cos(p * PI_F * 0.5f);
        panR[t] = std::sin(p * PI_F * 0.5f);
    }

    const float toneHz    = 650.0f * std::exp2(tone * 4.4f); // 650 .. 13.7 kHz
    const float toneCoeff = std::clamp(TWO_PI_F * toneHz * ctx.invSampleRate / (1.0f + TWO_PI_F * toneHz * ctx.invSampleRate), 0.01f, 0.98f);

    const float* inL    = ctx.inputs[0];
    const float* inR    = ctx.inputConnected[1] ? ctx.inputs[1] : ctx.inputs[0];
    const float* inClk  = ctx.inputs[2];
    const float* inRec  = ctx.inputs[3];
    const float* inSpd  = ctx.inputs[4];
    const float* inDub  = ctx.inputs[5];

    float* outMixL = ctx.outputs[0];
    float* outMixR = ctx.outputs[1];
    float* outTrk[4] = { ctx.outputs[2], ctx.outputs[3], ctx.outputs[4], ctx.outputs[5] };

    for (int i = 0; i < ctx.blockSize; ++i) {
        if (ctx.inputConnected[2]) {
            samplesSinceClk_ = std::min(samplesSinceClk_ + 1, MAX_LOOP_SAMPLES);
            if (clkTrig_.process(inClk[i])) {
                clkPeriod_ = std::clamp(samplesSinceClk_, 2400, MAX_LOOP_SAMPLES / 4);
                samplesSinceClk_ = 0;
                clkLocked_ = true;
            }
        } else {
            clkLocked_ = false;
        }

        const int targetLen = clkLocked_
            ? std::clamp(clkPeriod_ * (syncLen + 1) * 4, 4800, MAX_LOOP_SAMPLES)
            : std::clamp(static_cast<int>(ctx.sampleRate * static_cast<float>(syncLen + 1)), 4800, MAX_LOOP_SAMPLES);
        const float fLen = static_cast<float>(targetLen);

        const float dryL = ctx.inputConnected[0] ? inL[i] : 0.0f;
        const float dryR = (ctx.inputConnected[0] || ctx.inputConnected[1]) ? inR[i] : 0.0f;
        const float monoIn = (dryL + dryR) * (0.5f / AUDIO_NOMINAL_V);

        const bool overdub = recBtn || (ctx.inputConnected[3] && inRec[i] >= GATE_RISE_V);
        const float dubFb  = std::clamp(dubBase + (ctx.inputConnected[5] ? inDub[i] * 0.08f : 0.0f), 0.0f, 0.995f);
        const float spdMul = ctx.inputConnected[4] ? std::exp2(std::clamp(inSpd[i] * 0.25f, -1.0f, 1.0f)) : 1.0f;

        float wetL = 0.0f, wetR = 0.0f;
        for (int t = 0; t < 4; ++t) {
            wobblePh_[t] += kWobbleRates[t] * ctx.invSampleRate;
            if (wobblePh_[t] >= 1.0f) wobblePh_[t] -= 1.0f;
            const float wobMod = 1.0f + std::sin(wobblePh_[t] * TWO_PI_F) * wobble * 0.018f;

            float pos = readPos_[t];
            while (pos >= fLen) pos -= fLen;
            while (pos < 0.0f)  pos += fLen;

            const int i0 = static_cast<int>(pos);
            const int i1 = (i0 + 1 < targetLen) ? (i0 + 1) : 0;
            const float frac = pos - static_cast<float>(i0);
            const float rawTape = trkBuf_[t][i0] * (1.0f - frac) + trkBuf_[t][i1] * frac;

            // Sound-on-sound overdub onto selected track with soft micro-cassette saturation!
            if (!paused && overdub && t == selTrk) {
                const float written = fastTanh((trkBuf_[t][i0] * dubFb + monoIn) * (1.0f + wobble * 0.35f));
                trkBuf_[t][i0] = written;
            }

            toneLp_[t] += (rawTape - toneLp_[t]) * toneCoeff;
            const float trkSig = toneLp_[t] * lvl[t];
            outTrk[t][i] = sanitizeVolt(trkSig * AUDIO_NOMINAL_V);
            wetL += trkSig * panL[t] * 0.72f;
            wetR += trkSig * panR[t] * 0.72f;

            if (!paused) {
                const float step = spd[t] * spdMul * wobMod * (rev[t] ? -1.0f : 1.0f);
                pos += step;
                if (pos >= fLen) pos -= fLen;
                if (pos < 0.0f)  pos += fLen;
                readPos_[t] = pos;
            }
            headPhase_[t] = pos / fLen;
        }

        const float wetOutL = fastTanh(wetL) * AUDIO_NOMINAL_V;
        const float wetOutR = fastTanh(wetR) * AUDIO_NOMINAL_V;
        outMixL[i] = sanitizeVolt(dryL * (1.0f - mix * 0.5f) + wetOutL * mix);
        outMixR[i] = sanitizeVolt(dryR * (1.0f - mix * 0.5f) + wetOutR * mix);
    }
}

} // namespace patchcart
