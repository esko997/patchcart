#include "patchcart/modules.hpp"

#include <algorithm>
#include <array>
#include <cmath>
#include <cstring>

namespace patchcart {

namespace {

inline float nextRandBip(uint32_t& s) noexcept {
    s = s * 1664525u + 1013904223u;
    return (static_cast<float>(s >> 8) * (1.0f / 8388608.0f)) - 1.0f;
}

// ============================================================================
// Shared Procedural 1969 Studio Breakbeat Kit Bank (baked once into RAM!)
// 5 authentic-feeling 16-slice 1-bar grooves -> room reverb + tape + bus comp!
// ============================================================================
struct BreakKitBank {
    static constexpr int NUM_KITS = 5;
    static constexpr int LOOP_LEN = 65536; // 16 exact equal slices of 4096 samples!
    static constexpr int SLICE_LEN = LOOP_LEN / 16;

    std::array<std::vector<float>, NUM_KITS> L;
    std::array<std::vector<float>, NUM_KITS> R;

    BreakKitBank() {
        for (int k = 0; k < NUM_KITS; ++k) {
            L[k].assign(LOOP_LEN, 0.0f);
            R[k].assign(LOOP_LEN, 0.0f);
            bakeKit(k, L[k], R[k]);
        }
    }

    static void addKick(std::vector<float>& bL, std::vector<float>& bR, int pos, float vel, float fStart, float fEnd, float decayS) {
        const int len = 7200;
        float ph = 0.0f;
        uint32_t rng = 0x11223344u ^ static_cast<uint32_t>(pos);
        for (int i = 0; i < len; ++i) {
            const float t = static_cast<float>(i) / 48000.0f;
            const float env = std::exp(-t / decayS);
            const float f = fEnd + (fStart - fEnd) * std::exp(-t / 0.018f);
            ph += f / 48000.0f;
            const float body = std::sin(ph * TWO_PI_F) * env;
            const float click = nextRandBip(rng) * std::exp(-t / 0.0025f) * 0.45f;
            const float v = (body + click) * vel;
            const int idx = (pos + i) & (LOOP_LEN - 1);
            bL[idx] += v * 0.96f;
            bR[idx] += v * 0.96f;
        }
    }

    static void addSnare(std::vector<float>& bL, std::vector<float>& bR, int pos, float vel, float toneHz, float snapDec, bool ghost) {
        const int len = ghost ? 4800 : 9600;
        float ph1 = 0.0f, ph2 = 0.0f;
        float lp = 0.0f, hp = 0.0f;
        uint32_t rng = 0x55667788u ^ static_cast<uint32_t>(pos * 7);
        for (int i = 0; i < len; ++i) {
            const float t = static_cast<float>(i) / 48000.0f;
            const float bodyEnv = std::exp(-t / (ghost ? 0.025f : 0.055f));
            const float wireEnv = std::exp(-t / snapDec);
            const float f1 = toneHz * (1.0f + 0.35f * std::exp(-t / 0.010f));
            ph1 += f1 / 48000.0f;
            ph2 += (f1 * 1.63f) / 48000.0f;
            const float head = (std::sin(ph1 * TWO_PI_F) * 0.65f + std::sin(ph2 * TWO_PI_F) * 0.35f) * bodyEnv;
            const float n = nextRandBip(rng);
            lp += 0.42f * (n - lp);
            hp += 0.09f * (lp - hp);
            const float wires = (lp - hp) * wireEnv * (ghost ? 0.72f : 1.15f);
            const float v = (head * (ghost ? 0.45f : 0.78f) + wires) * vel;
            const int idx = (pos + i) & (LOOP_LEN - 1);
            bL[idx] += v * 0.94f;
            bR[idx] += v * 1.02f;
        }
    }

    static void addCymbal(std::vector<float>& bL, std::vector<float>& bR, int pos, float vel, float decayS, float pan, bool ride) {
        const int len = ride ? 14000 : 6400;
        static constexpr float RATIOS[6] = { 1.0f, 1.342f, 1.718f, 2.134f, 2.681f, 3.317f };
        float ph[6]{};
        float hp1 = 0.0f, hp2 = 0.0f;
        uint32_t rng = 0x99AABBCCu ^ static_cast<uint32_t>(pos * 13);
        const float baseHz = ride ? 415.0f : 560.0f;
        for (int i = 0; i < len; ++i) {
            const float t = static_cast<float>(i) / 48000.0f;
            const float env = std::exp(-t / decayS);
            float met = 0.0f;
            for (int m = 0; m < 6; ++m) {
                ph[m] += (baseHz * RATIOS[m]) / 48000.0f;
                if (ph[m] >= 1.0f) ph[m] -= 1.0f;
                met += (ph[m] < 0.5f ? 1.0f : -1.0f);
            }
            const float ping = ride ? std::sin(t * TWO_PI_F * 4650.0f) * std::exp(-t / 0.012f) * 0.35f : 0.0f;
            const float raw = met * 0.14f + nextRandBip(rng) * 0.42f;
            hp1 += 0.35f * (raw - hp1);
            const float h1 = raw - hp1;
            hp2 += 0.22f * (h1 - hp2);
            const float v = ((h1 - hp2) * env + ping) * vel;
            const int idx = (pos + i) & (LOOP_LEN - 1);
            bL[idx] += v * (1.0f - pan * 0.35f);
            bR[idx] += v * (0.65f + pan * 0.35f);
        }
    }

    static void addBongo(std::vector<float>& bL, std::vector<float>& bR, int pos, float vel, float hz, float pan) {
        const int len = 5400;
        float ph = 0.0f;
        uint32_t rng = 0xCAFEBABEu ^ static_cast<uint32_t>(pos * 3);
        for (int i = 0; i < len; ++i) {
            const float t = static_cast<float>(i) / 48000.0f;
            const float env = std::exp(-t / 0.048f);
            const float f = hz * (1.0f + 0.45f * std::exp(-t / 0.008f));
            ph += f / 48000.0f;
            const float slap = nextRandBip(rng) * std::exp(-t / 0.003f) * 0.35f;
            const float v = (std::sin(ph * TWO_PI_F) * env + slap) * vel;
            const int idx = (pos + i) & (LOOP_LEN - 1);
            bL[idx] += v * (1.0f - pan * 0.45f);
            bR[idx] += v * (0.55f + pan * 0.45f);
        }
    }

    static void bakeKit(int kit, std::vector<float>& bL, std::vector<float>& bR) {
        auto stepPos = [](int step, int swingPx = 0) -> int {
            return (step * SLICE_LEN + ((step & 1) ? swingPx : 0)) & (LOOP_LEN - 1);
        };

        if (kit == 0) {
            // 0. BROTHER — Classic syncopated 1969 soul-funk breakbeat w/ sizzling ride & ghost snares!
            for (int s = 0; s < 16; s += 2) {
                addCymbal(bL, bR, stepPos(s, 110), (s == 0 || s == 8) ? 0.58f : 0.42f, (s == 14) ? 0.24f : 0.14f, 0.75f, true);
            }
            addKick(bL, bR, stepPos(0), 1.05f, 150.0f, 52.0f, 0.11f);
            addKick(bL, bR, stepPos(2), 0.92f, 145.0f, 50.0f, 0.10f);
            addSnare(bL, bR, stepPos(4), 1.05f, 198.0f, 0.088f, false);
            addSnare(bL, bR, stepPos(7, 90), 0.36f, 215.0f, 0.042f, true);
            addSnare(bL, bR, stepPos(9, 70), 0.32f, 210.0f, 0.038f, true);
            addKick(bL, bR, stepPos(10), 0.98f, 148.0f, 52.0f, 0.11f);
            addKick(bL, bR, stepPos(11, 80), 0.72f, 142.0f, 50.0f, 0.08f);
            addSnare(bL, bR, stepPos(12), 1.08f, 196.0f, 0.095f, false);
            addSnare(bL, bR, stepPos(15, 100), 0.44f, 212.0f, 0.045f, true);
        } else if (kit == 1) {
            // 1. THINK — Tight choppy funk break w/ crisp 16th hats & barking snare
            for (int s = 0; s < 16; ++s) {
                addCymbal(bL, bR, stepPos(s, 95), (s & 1) ? 0.28f : 0.45f, (s == 6 || s == 14) ? 0.15f : 0.038f, 0.30f, false);
            }
            addKick(bL, bR, stepPos(0), 1.05f, 162.0f, 56.0f, 0.095f);
            addSnare(bL, bR, stepPos(4), 1.08f, 224.0f, 0.072f, false);
            addSnare(bL, bR, stepPos(7, 80), 0.40f, 232.0f, 0.036f, true);
            addKick(bL, bR, stepPos(8), 0.88f, 158.0f, 55.0f, 0.09f);
            addKick(bL, bR, stepPos(10), 0.95f, 155.0f, 54.0f, 0.09f);
            addSnare(bL, bR, stepPos(12), 1.08f, 220.0f, 0.078f, false);
            addSnare(bL, bR, stepPos(14), 0.55f, 228.0f, 0.050f, true);
        } else if (kit == 2) {
            // 2. APACHE — Tribal funk break w/ rolling woody bongos & big snare
            for (int s = 0; s < 16; s += 2) {
                addCymbal(bL, bR, stepPos(s, 75), 0.36f, 0.055f, 0.65f, false);
            }
            addKick(bL, bR, stepPos(0), 1.05f, 138.0f, 48.0f, 0.12f);
            addBongo(bL, bR, stepPos(2), 0.72f, 290.0f, 0.25f);
            addBongo(bL, bR, stepPos(3, 60), 0.60f, 385.0f, 0.75f);
            addSnare(bL, bR, stepPos(4), 1.02f, 188.0f, 0.085f, false);
            addBongo(bL, bR, stepPos(6), 0.75f, 260.0f, 0.20f);
            addBongo(bL, bR, stepPos(7, 60), 0.68f, 360.0f, 0.80f);
            addKick(bL, bR, stepPos(8), 0.90f, 135.0f, 48.0f, 0.11f);
            addKick(bL, bR, stepPos(10), 0.98f, 138.0f, 48.0f, 0.11f);
            addSnare(bL, bR, stepPos(12), 1.05f, 185.0f, 0.090f, false);
            addBongo(bL, bR, stepPos(14), 0.78f, 320.0f, 0.30f);
            addBongo(bL, bR, stepPos(15, 70), 0.70f, 415.0f, 0.80f);
        } else if (kit == 3) {
            // 3. HOTPANT — Shuffling crisp open-hat & snappy hip-hop break
            for (int s = 0; s < 16; ++s) {
                const bool open = (s == 2 || s == 10 || s == 14);
                addCymbal(bL, bR, stepPos(s, 140), open ? 0.50f : 0.26f, open ? 0.18f : 0.032f, 0.45f, false);
            }
            addKick(bL, bR, stepPos(0), 1.12f, 140.0f, 46.0f, 0.125f);
            addSnare(bL, bR, stepPos(4), 1.02f, 205.0f, 0.080f, false);
            addKick(bL, bR, stepPos(7, 130), 0.85f, 135.0f, 45.0f, 0.10f);
            addKick(bL, bR, stepPos(9, 120), 0.78f, 135.0f, 45.0f, 0.095f);
            addSnare(bL, bR, stepPos(12), 1.06f, 202.0f, 0.085f, false);
            addSnare(bL, bR, stepPos(15, 130), 0.38f, 218.0f, 0.040f, true);
        } else {
            // 4. ELECTRO — Punchy 80s analog drum-box break w/ metallic rim & snap
            for (int s = 0; s < 16; ++s) {
                addCymbal(bL, bR, stepPos(s, 0), (s % 4 == 2) ? 0.52f : 0.30f, (s == 14) ? 0.22f : 0.028f, 0.60f, false);
            }
            addKick(bL, bR, stepPos(0), 1.15f, 180.0f, 42.0f, 0.15f);
            addSnare(bL, bR, stepPos(4), 1.05f, 240.0f, 0.095f, false);
            addKick(bL, bR, stepPos(6), 0.96f, 175.0f, 42.0f, 0.13f);
            addBongo(bL, bR, stepPos(9), 0.65f, 520.0f, 0.70f);
            addKick(bL, bR, stepPos(10), 1.00f, 175.0f, 42.0f, 0.13f);
            addSnare(bL, bR, stepPos(12), 1.08f, 240.0f, 0.105f, false);
            addKick(bL, bR, stepPos(14), 0.82f, 170.0f, 44.0f, 0.10f);
        }

        // Studio Room Glue Pass: short wooden-room reflections + pumping drum-bus compressor + tape warmth!
        static constexpr int RM_D1 = 547, RM_D2 = 883, RM_D3 = 1237, RM_D4 = 1699;
        float rm1 = 0.0f, rm2 = 0.0f;
        float compEnv = 0.0f;
        // Two passes around the circular loop so bar-end room tail wraps seamlessly into beat 1!
        std::vector<float> tmpL(LOOP_LEN, 0.0f), tmpR(LOOP_LEN, 0.0f);
        for (int pass = 0; pass < 2; ++pass) {
            for (int i = 0; i < LOOP_LEN; ++i) {
                const float dryL = bL[i];
                const float dryR = bR[i];
                const float r1 = bL[(i - RM_D1) & (LOOP_LEN - 1)] * 0.24f + bR[(i - RM_D3) & (LOOP_LEN - 1)] * 0.18f;
                const float r2 = bR[(i - RM_D2) & (LOOP_LEN - 1)] * 0.24f + bL[(i - RM_D4) & (LOOP_LEN - 1)] * 0.18f;
                rm1 += 0.22f * (r1 - rm1);
                rm2 += 0.22f * (r2 - rm2);

                float xL = dryL + rm1 * 0.55f;
                float xR = dryR + rm2 * 0.55f;

                // Aggressive pumping 1969 drum-bus compressor (kick ducks room & ride tail!)
                const float det = std::max(std::fabs(xL), std::fabs(xR));
                const float coeff = (det > compEnv) ? 0.045f : 0.00055f;
                compEnv += coeff * (det - compEnv);
                float gr = 1.0f;
                if (compEnv > 0.34f) {
                    gr = 1.0f / (1.0f + (compEnv - 0.34f) * 3.8f);
                }
                // Warm analog tape drive + makeup gain
                xL = fastTanh(xL * gr * 1.65f) * 0.92f;
                xR = fastTanh(xR * gr * 1.65f) * 0.92f;
                if (pass == 1) {
                    tmpL[i] = xL;
                    tmpR[i] = xR;
                }
            }
        }
        bL.swap(tmpL);
        bR.swap(tmpR);
    }
};

const BreakKitBank& getBreakKitBank() {
    static const BreakKitBank bank;
    return bank;
}

} // namespace

// ============================================================================
// 95. BRK·8 — 16-Slice Breakbeat Chopper & Live Resampler
// ============================================================================
DrmBrk8::DrmBrk8(int32_t id)
    : Module(id, ModuleType::DRM_BRK8, /*in*/6, /*out*/3, /*params*/8),
      liveBuf_(LOOP_LEN, 0.0f) {
    (void)getBreakKitBank(); // ensure baked once
    setParam(0, 0.55f); // BPM (~146 BPM classic jungle/breakbeat!)
    setParam(1, 0.50f); // PITCH (0 st)
    setParam(2, 0.00f); // STUT (off)
    setParam(3, 0.92f); // DECAY (full overlapping slices)
    setParam(4, 0.15f); // CRUSH (subtle vintage 12-bit warmth)
    setParam(5, 0.00f); // KIT (0=BROTHER, 1=THINK, 2=APACHE, 3=HOTPANT, 4=ELECTRO, 5=LIVE IN)
    setParam(6, 0.00f); // REV (0=FWD, 1=REV)
    setParam(7, 1.00f); // RUN
    reset(48000.0f);
}

void DrmBrk8::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    std::fill(liveBuf_.begin(), liveBuf_.end(), 0.0f);
    liveWrite_ = 0;
    clkPhase_ = 0.0f;
    samplesSinceClk_ = SLICE_LEN;
    estStepSamples_ = SLICE_LEN;
    curSlice_ = 0;
    seqSlice_ = 0;
    readPos_ = 0.0f;
    sliceEnv_ = 1.0f;
    stutCounter_ = 0;
    stutPeriod_ = SLICE_LEN / 2;
    stutActive_ = false;
    sliceProg_ = 0.0f;
    liveProg_ = 0.0f;
    trigPulse_ = 0;
    crushHoldL_ = crushHoldR_ = 0.0f;
    crushPhase_ = 0.0f;
    clkTrig_.reset();
    rstTrig_.reset();
}

void DrmBrk8::process(const ProcessContext& ctx) noexcept {
    const auto& bank = getBreakKitBank();
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;

    const float bpm = 80.0f + std::clamp(getParam(0), 0.0f, 1.0f) * 120.0f;
    const float pitchBase = (std::clamp(getParam(1), 0.0f, 1.0f) - 0.5f) * 2.0f; // ±1 oct
    const float stutBase  = std::clamp(getParam(2), 0.0f, 1.0f);
    const float decP      = std::clamp(getParam(3), 0.0f, 1.0f);
    const float crushP    = std::clamp(getParam(4), 0.0f, 1.0f);
    const int kit         = std::clamp(static_cast<int>(std::lround(getParam(5))), 0, 5);
    const bool rev        = getParam(6) >= 0.5f;
    const bool run        = getParam(7) >= 0.5f;

    const bool extClk = ctx.inputConnected[0];
    const float intStepHz = (bpm / 60.0f) * 4.0f; // 16th-note slice clock
    const int trigSamps = std::max(1, static_cast<int>(0.004f * sr));
    const float envDecay = (decP > 0.94f) ? 1.0f : std::exp(-1.0f / ((0.015f + decP * decP * 0.45f) * sr));

    for (int s = 0; s < n; ++s) {
        // Continuous 1-bar live resampling into liveBuf_ whenever AUD IN is patched!
        if (ctx.inputConnected[5]) {
            liveBuf_[liveWrite_] = std::clamp(ctx.inputs[5][s] * 0.2f, -1.2f, 1.2f);
            liveWrite_ = (liveWrite_ + 1) & (LOOP_LEN - 1);
            liveProg_ = static_cast<float>(liveWrite_) / static_cast<float>(LOOP_LEN);
        }

        if (ctx.inputConnected[1] && rstTrig_.process(ctx.inputs[1][s])) {
            seqSlice_ = 0;
            curSlice_ = 0;
            clkPhase_ = 0.0f;
            readPos_ = rev ? static_cast<float>(SLICE_LEN - 1) : 0.0f;
            sliceEnv_ = 1.0f;
            stutCounter_ = 0;
        }

        bool stepTick = false;
        ++samplesSinceClk_;
        if (extClk) {
            if (clkTrig_.process(ctx.inputs[0][s])) {
                estStepSamples_ = std::clamp(samplesSinceClk_, 800, 24000);
                samplesSinceClk_ = 0;
                stepTick = true;
            }
        } else if (run) {
            clkPhase_ += intStepHz * invSr;
            if (clkPhase_ >= 1.0f) {
                clkPhase_ -= 1.0f;
                estStepSamples_ = std::clamp(static_cast<int>(sr / intStepHz), 800, 24000);
                samplesSinceClk_ = 0;
                stepTick = true;
            }
        }

        if (stepTick) {
            if (ctx.inputConnected[2]) {
                // SLICE CV: 0..+5V (or ±5V wrapped) picks any of the 16 slices!
                const float cv = ctx.inputs[2][s];
                const float norm = (cv < 0.0f) ? (cv * 0.1f + 0.5f) : (cv * 0.2f);
                curSlice_ = std::clamp(static_cast<int>(std::floor(norm * 16.0f)), 0, 15);
            } else {
                curSlice_ = seqSlice_;
                seqSlice_ = (seqSlice_ + 1) & 15;
            }
            readPos_ = static_cast<float>(curSlice_ * SLICE_LEN + (rev ? (SLICE_LEN - 1) : 0));
            sliceEnv_ = 1.0f;
            stutCounter_ = 0;
            trigPulse_ = trigSamps;
        }

        // Stutter / Jungle Snare Roll Retrigger!
        const float stut = std::clamp(stutBase + (ctx.inputConnected[4] ? ctx.inputs[4][s] * 0.15f : 0.0f), 0.0f, 1.0f);
        stutActive_ = (stut > 0.18f);
        if (stutActive_ && (run || extClk)) {
            const float div = (stut > 0.80f) ? 8.0f : (stut > 0.55f) ? 4.0f : 2.0f;
            stutPeriod_ = std::max(240, static_cast<int>(static_cast<float>(estStepSamples_) / div));
            ++stutCounter_;
            if (stutCounter_ >= stutPeriod_) {
                stutCounter_ = 0;
                readPos_ = static_cast<float>(curSlice_ * SLICE_LEN + (rev ? (SLICE_LEN - 1) : 0));
                sliceEnv_ = 1.0f;
                trigPulse_ = trigSamps;
            }
        }

        float outL = 0.0f, outR = 0.0f;
        if (run || extClk) {
            const float vOct = pitchBase + (ctx.inputConnected[3] ? std::clamp(ctx.inputs[3][s], -3.0f, 3.0f) : 0.0f);
            // Match baked slice length to tempo, then apply pitch shift!
            const float tempoRatio = static_cast<float>(SLICE_LEN) / static_cast<float>(std::max(800, estStepSamples_));
            const float stepInc = tempoRatio * std::exp2(vOct);

            const int i0 = static_cast<int>(std::floor(readPos_)) & (LOOP_LEN - 1);
            const int i1 = (i0 + 1) & (LOOP_LEN - 1);
            const float frac = readPos_ - std::floor(readPos_);

            float sL = 0.0f, sR = 0.0f;
            if (kit < BreakKitBank::NUM_KITS) {
                sL = bank.L[kit][i0] + frac * (bank.L[kit][i1] - bank.L[kit][i0]);
                sR = bank.R[kit][i0] + frac * (bank.R[kit][i1] - bank.R[kit][i0]);
            } else {
                const float mono = liveBuf_[i0] + frac * (liveBuf_[i1] - liveBuf_[i0]);
                sL = sR = mono;
            }

            // Optional vintage 12-bit / sample-rate crunch!
            if (crushP > 0.02f) {
                const float srDiv = 1.0f + crushP * crushP * 11.0f;
                crushPhase_ += 1.0f / srDiv;
                if (crushPhase_ >= 1.0f) {
                    crushPhase_ -= 1.0f;
                    const float steps = 256.0f - crushP * 240.0f; // down to crunchy 4-bit!
                    crushHoldL_ = std::round(sL * steps) / steps;
                    crushHoldR_ = std::round(sR * steps) / steps;
                }
                sL = crushHoldL_;
                sR = crushHoldR_;
            }

            outL = sL * sliceEnv_ * AUDIO_NOMINAL_V;
            outR = sR * sliceEnv_ * AUDIO_NOMINAL_V;

            readPos_ += rev ? -stepInc : stepInc;
            if (readPos_ < 0.0f) readPos_ += static_cast<float>(LOOP_LEN);
            if (readPos_ >= static_cast<float>(LOOP_LEN)) readPos_ -= static_cast<float>(LOOP_LEN);

            const float relInSlice = (readPos_ - static_cast<float>(curSlice_ * SLICE_LEN)) / static_cast<float>(SLICE_LEN);
            sliceProg_ = std::clamp(relInSlice, 0.0f, 1.0f);
            sliceEnv_ *= envDecay;
        }

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(outL);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(outR);
        if (ctx.outputs[2]) ctx.outputs[2][s] = (trigPulse_ > 0) ? (--trigPulse_, GATE_HIGH_V) : 0.0f;
    }
}

// ============================================================================
// 96. OCTA·8 — 8-Channel Master Clock-Synced Modulation Engine
// ============================================================================
ModOcta8::ModOcta8(int32_t id)
    : Module(id, ModuleType::MOD_OCTA8, /*in*/3, /*out*/8, /*params*/7) {
    setParam(0, 0.45f); // RATE / BPM
    setParam(1, 0.35f); // SHAPE
    setParam(2, 0.85f); // LEVEL
    setParam(3, 0.50f); // SPREAD
    setParam(4, 0.12f); // JITTER
    setParam(5, 0.00f); // BANK (0=POLYLFO, 1=GATES, 2=STEP CV, 3=ENVELOP, 4=SHIFT 8, 5=HYBRID)
    setParam(6, 1.00f); // RUN
    reset(48000.0f);
}

void ModOcta8::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    clkPhase_ = 0.0f;
    stepCount_ = 0;
    std::memset(chPhase_, 0, sizeof(chPhase_));
    std::memset(chVal_, 0, sizeof(chVal_));
    std::memset(chEnv_, 0, sizeof(chEnv_));
    std::memset(chPulse_, 0, sizeof(chPulse_));
    std::memset(shiftReg_, 0, sizeof(shiftReg_));
    for (int i = 0; i < 8; ++i) chStep_[i] = nextRandBip(rng_) * 3.5f;
    clkTrig_.reset();
    rstTrig_.reset();
}

void ModOcta8::fillAuxTelemetry(float aux[4]) const noexcept {
    int p0 = 0, p1 = 0;
    for (int i = 0; i < 4; ++i) {
        const int n0 = std::clamp(static_cast<int>(std::fabs(chVal_[i]) * 1.5f), 0, 15);
        const int n1 = std::clamp(static_cast<int>(std::fabs(chVal_[i + 4]) * 1.5f), 0, 15);
        p0 |= (n0 << (i * 4));
        p1 |= (n1 << (i * 4));
    }
    aux[0] = static_cast<float>(p0);
    aux[1] = static_cast<float>(p1);
}

void ModOcta8::process(const ProcessContext& ctx) noexcept {
    static constexpr float DIV_RATES[8] = { 0.125f, 0.25f, 0.3333f, 0.5f, 1.0f, 1.5f, 2.0f, 3.0f };
    static constexpr int STEP_DIVS[8]   = { 1, 2, 3, 4, 5, 6, 8, 12 };
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;

    const float rateP = std::clamp(getParam(0), 0.0f, 1.0f);
    const float shpBase = std::clamp(getParam(1), 0.0f, 1.0f);
    const float lvl   = std::clamp(getParam(2), 0.0f, 1.0f);
    const float sprd  = std::clamp(getParam(3), 0.0f, 1.0f);
    const float jit   = std::clamp(getParam(4), 0.0f, 1.0f);
    const int bank    = std::clamp(static_cast<int>(std::lround(getParam(5))), 0, 5);
    const bool run    = getParam(6) >= 0.5f;

    const float baseHz = 0.5f + rateP * rateP * 11.5f;
    const int pulseSamps = std::max(1, static_cast<int>(0.012f * sr));
    const bool extClk = ctx.inputConnected[0];

    for (int s = 0; s < n; ++s) {
        if (ctx.inputConnected[1] && rstTrig_.process(ctx.inputs[1][s])) {
            stepCount_ = 0;
            clkPhase_ = 0.0f;
            std::memset(chPhase_, 0, sizeof(chPhase_));
        }

        const float modCv = ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.1f : 0.0f;
        const float shape = std::clamp(shpBase + modCv, 0.0f, 1.0f);

        bool tick = false;
        if (extClk) {
            tick = clkTrig_.process(ctx.inputs[0][s]);
        } else if (run) {
            clkPhase_ += baseHz * invSr;
            if (clkPhase_ >= 1.0f) {
                clkPhase_ -= 1.0f;
                tick = true;
            }
        }

        if (tick) {
            ++stepCount_;
            // Shift register cascade for Bank 4
            for (int c = 7; c > 0; --c) shiftReg_[c] = shiftReg_[c - 1];
            shiftReg_[0] = nextRandBip(rng_) * 5.0f;

            for (int c = 0; c < 8; ++c) {
                const int d = STEP_DIVS[c];
                if ((stepCount_ % static_cast<uint32_t>(d)) == 0u) {
                    const float passProb = 1.0f - jit * 0.45f;
                    if ((nextRandBip(rng_) * 0.5f + 0.5f) <= passProb) {
                        chStep_[c] = nextRandBip(rng_) * 5.0f;
                        chEnv_[c] = 1.0f;
                        chPulse_[c] = pulseSamps;
                    }
                }
            }
        }

        for (int c = 0; c < 8; ++c) {
            const float fMul = 0.4f + sprd * 1.6f;
            const float chHz = baseHz * DIV_RATES[c] * fMul * (1.0f + jit * 0.06f * static_cast<float>(c));
            if (run || extClk) {
                chPhase_[c] += chHz * invSr;
                if (chPhase_[c] >= 1.0f) chPhase_[c] -= 1.0f;
            }
            const float envDec = std::exp(-1.0f / ((0.04f + (1.0f - shape) * 0.65f + c * 0.05f) * sr));
            chEnv_[c] *= envDec;

            auto shapeLfo = [&](float ph) noexcept -> float {
                const float sinV = std::sin(ph * TWO_PI_F);
                const float sawV = 2.0f * ph - 1.0f;
                const float sqrV = (ph < 0.5f) ? 1.0f : -1.0f;
                return (shape < 0.5f)
                    ? (sinV * (1.0f - shape * 2.0f) + sawV * (shape * 2.0f))
                    : (sawV * (2.0f - shape * 2.0f) + sqrV * (shape * 2.0f - 1.0f));
            };

            float outV = 0.0f;
            switch (bank) {
                case 0: // POLYLFO
                    outV = shapeLfo(chPhase_[c]) * 5.0f * lvl;
                    break;
                case 1: // GATES
                    outV = (chPulse_[c] > 0) ? (--chPulse_[c], GATE_HIGH_V) : 0.0f;
                    break;
                case 2: // STEP CV
                    outV = chStep_[c] * lvl;
                    break;
                case 3: // ENVELOPE
                    outV = chEnv_[c] * 10.0f * lvl;
                    break;
                case 4: // SHIFT 8
                    outV = shiftReg_[c] * lvl;
                    break;
                default: // HYBRID: 0-1 LFO, 2-3 ENV, 4-5 STEP, 6-7 GATES
                    if (c < 2)      outV = shapeLfo(chPhase_[c]) * 5.0f * lvl;
                    else if (c < 4) outV = chEnv_[c] * 10.0f * lvl;
                    else if (c < 6) outV = chStep_[c] * lvl;
                    else            outV = (chPulse_[c] > 0) ? (--chPulse_[c], GATE_HIGH_V) : 0.0f;
                    break;
            }
            chVal_[c] = outV;
            if (ctx.outputs[c]) ctx.outputs[c][s] = sanitizeVolt(outV);
        }
    }
}

// ============================================================================
// 97. TOOL·6 — 6-in-1 Analog Utility Toolbox
// ============================================================================
CvTool6::CvTool6(int32_t id)
    : Module(id, ModuleType::CV_TOOL6, /*in*/6, /*out*/8, /*params*/4) {
    setParam(0, 0.75f); // MIX A (+50%)
    setParam(1, 0.75f); // MIX B (+50%)
    setParam(2, 0.50f); // OFFSET (0V)
    setParam(3, 0.28f); // SLEW
    reset(48000.0f);
}

void CvTool6::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    prevEdg_ = 0.0f;
    edgHigh_ = false;
    risePulse_ = fallPulse_ = 0;
    slewState_ = 0.0f;
}

void CvTool6::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float aGain = (std::clamp(getParam(0), 0.0f, 1.0f) - 0.5f) * 2.0f;
    const float bGain = (std::clamp(getParam(1), 0.0f, 1.0f) - 0.5f) * 2.0f;
    const float offs  = (std::clamp(getParam(2), 0.0f, 1.0f) - 0.5f) * 10.0f;
    const float slwP  = std::clamp(getParam(3), 0.0f, 1.0f);
    const float slwC  = 1.0f - std::exp(-1.0f / ((0.001f + slwP * slwP * 0.45f) * sr));
    const int trigS   = std::max(1, static_cast<int>(0.006f * sr));

    for (int s = 0; s < n; ++s) {
        const float invIn = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float mixA  = ctx.inputConnected[1] ? ctx.inputs[1][s] : 0.0f;
        const float mixB  = ctx.inputConnected[2] ? ctx.inputs[2][s] : 0.0f;
        const float edgIn = ctx.inputConnected[3] ? ctx.inputs[3][s] : invIn;
        const float orA   = ctx.inputConnected[4] ? ctx.inputs[4][s] : mixA;
        const float slwIn = ctx.inputConnected[5] ? ctx.inputs[5][s] : invIn;

        // Rising / Falling Edge Trigger Extractor (hysteresis around +1.0V / +0.2V)
        if (!edgHigh_ && edgIn >= 1.0f) {
            edgHigh_ = true;
            risePulse_ = trigS;
        } else if (edgHigh_ && edgIn <= 0.2f) {
            edgHigh_ = false;
            fallPulse_ = trigS;
        }
        prevEdg_ = edgIn;

        slewState_ += slwC * (slwIn - slewState_);
        const float noiseV = nextRandBip(rng_) * AUDIO_NOMINAL_V;

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(-invIn);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(std::fabs(invIn));
        if (ctx.outputs[2]) ctx.outputs[2][s] = sanitizeVolt(mixA * aGain + mixB * bGain + offs);
        if (ctx.outputs[3]) ctx.outputs[3][s] = (risePulse_ > 0) ? (--risePulse_, GATE_HIGH_V) : 0.0f;
        if (ctx.outputs[4]) ctx.outputs[4][s] = (fallPulse_ > 0) ? (--fallPulse_, GATE_HIGH_V) : 0.0f;
        if (ctx.outputs[5]) ctx.outputs[5][s] = sanitizeVolt(std::max(orA, mixB));
        if (ctx.outputs[6]) ctx.outputs[6][s] = sanitizeVolt(slewState_);
        if (ctx.outputs[7]) ctx.outputs[7][s] = sanitizeVolt(noiseV);
    }
}

// ============================================================================
// 98. PD·1 — Phase-Distortion & Resonant Windowed Synth Oscillator
// ============================================================================
OscPd1::OscPd1(int32_t id)
    : Module(id, ModuleType::OSC_PD1, /*in*/4, /*out*/2, /*params*/7) {
    setParam(0, 0.50f); // FREQ (C4)
    setParam(1, 0.42f); // DIST (DCW depth)
    setParam(2, 0.50f); // LINE 2 DETUNE (0.5 = unison)
    setParam(3, 0.45f); // ENV AMT
    setParam(4, 0.38f); // DECAY
    setParam(5, 4.00f); // WAVE (0=SAW, 1=SQR, 2=PLS, 3=DBLSIN, 4=RES-SAW, 5=RES-TRI, 6=RES-TRP)
    setParam(6, 0.00f); // RING toggle
    reset(48000.0f);
}

void OscPd1::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    ph1_ = ph2_ = 0.0f;
    env_ = 0.0f;
    tuneSm_.coeff = 1.0f - std::exp(-1.0f / (0.008f * sampleRate)); tuneSm_.reset(getParam(0));
    distSm_.coeff = 1.0f - std::exp(-1.0f / (0.012f * sampleRate)); distSm_.reset(getParam(1));
    trig_.reset();
    sync_.reset();
}

void OscPd1::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;

    const float pitchP  = std::clamp(getParam(0), 0.0f, 1.0f);
    const float distP   = std::clamp(getParam(1), 0.0f, 1.0f);
    const float detP    = std::clamp(getParam(2), 0.0f, 1.0f);
    const float envAmt  = std::clamp(getParam(3), 0.0f, 1.0f);
    const float decP    = std::clamp(getParam(4), 0.0f, 1.0f);
    const int wave      = std::clamp(static_cast<int>(std::lround(getParam(5))), 0, 6);
    const bool ring     = getParam(6) >= 0.5f;

    const float envDec = std::exp(-1.0f / ((0.025f + decP * decP * 1.4f) * sr));
    const float line2Ratio = std::exp2((detP - 0.5f) * 2.0f); // ±1 oct around Line 1

    auto evalPd = [&](float ph, float d) noexcept -> float {
        const float k = 0.5f - d * 0.47f; // kink moves from 0.5 (pure sine) down to 0.03 (sharp!)
        switch (wave) {
            case 0: { // PD SAW
                const float w = (ph < k) ? (0.5f * ph / k) : (0.5f + 0.5f * (ph - k) / (1.0f - k));
                return -std::cos(w * TWO_PI_F);
            }
            case 1: { // PD SQUARE
                const float h = (ph < 0.5f) ? ph : (ph - 0.5f);
                const float kk = k * 0.5f;
                const float w = (h < kk) ? (0.25f * h / kk) : (0.25f + 0.25f * (h - kk) / (0.5f - kk));
                return -std::cos((w + (ph >= 0.5f ? 0.5f : 0.0f)) * TWO_PI_F);
            }
            case 2: { // PD PULSE
                const float w = (ph < k) ? (ph / k) : 1.0f;
                return -std::cos(w * TWO_PI_F);
            }
            case 3: { // DOUBLE SINE
                const float w = (ph < k) ? (ph / k) : (1.0f + (ph - k) / (1.0f - k));
                return -std::cos(w * TWO_PI_F);
            }
            case 4: { // RESONANT SAW (classic CZ glassy filter sweep!)
                const float resMult = 1.0f + d * 13.0f;
                return (1.0f - ph) * (-std::cos(ph * resMult * TWO_PI_F));
            }
            case 5: { // RESONANT TRIANGLE
                const float resMult = 1.0f + d * 13.0f;
                const float win = (ph < 0.5f) ? (2.0f * ph) : (2.0f * (1.0f - ph));
                return win * (-std::cos(ph * resMult * TWO_PI_F));
            }
            default: { // RESONANT TRAPEZOID
                const float resMult = 1.0f + d * 13.0f;
                const float win = (ph < 0.5f) ? 1.0f : (2.0f * (1.0f - ph));
                return win * (-std::cos(ph * resMult * TWO_PI_F));
            }
        }
    };

    for (int s = 0; s < n; ++s) {
        if (ctx.inputConnected[2] && trig_.process(ctx.inputs[2][s])) {
            env_ = 1.0f;
        }
        if (ctx.inputConnected[3] && sync_.process(ctx.inputs[3][s])) {
            ph1_ = 0.0f;
            ph2_ = 0.0f;
        }

        const float vo = (tuneSm_.step(pitchP) - 0.5f) * 4.0f + (ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f);
        const float hz = std::clamp(voltsToHz(vo), 16.0f, 14000.0f);
        ph1_ += hz * invSr;
        if (ph1_ >= 1.0f) ph1_ -= std::floor(ph1_);
        ph2_ += std::min(hz * line2Ratio, sr * 0.45f) * invSr;
        if (ph2_ >= 1.0f) ph2_ -= std::floor(ph2_);

        const float dCv = ctx.inputConnected[1] ? ctx.inputs[1][s] * 0.1f : 0.0f;
        const float d = std::clamp(distSm_.step(distP) + dCv + env_ * envAmt, 0.0f, 1.0f);

        const float y1 = evalPd(ph1_, d);
        const float y2 = evalPd(ph2_, d);
        const float sig = ring ? (y1 * y2) : (0.58f * y1 + 0.42f * y2);

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(fastTanh(sig * 1.05f) * AUDIO_NOMINAL_V);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(env_ * 10.0f);
        env_ *= envDec;
    }
}

// ============================================================================
// 99. PHAS·2 — Dual Thru-Zero Linear Phase-Mod & Wave-Bus Complex Oscillator
// ============================================================================
OscPhas2::OscPhas2(int32_t id)
    : Module(id, ModuleType::OSC_PHAS2, /*in*/5, /*out*/3, /*params*/8) {
    setParam(0, 0.50f); // CAR PITCH (C4)
    setParam(1, 0.50f); // MOD RATIO (1:1 unison)
    setParam(2, 0.38f); // TZPM INDEX
    setParam(3, 0.32f); // FOLD / SHAPE
    setParam(4, 0.50f); // SYM / PWM
    setParam(5, 0.25f); // WAVE-BUS MORPH (SYM -> FOLD -> PWM -> RING -> AM)
    setParam(6, 0.00f); // CROSS-SYNC
    setParam(7, 0.00f); // MOD RANGE (0=AUDIO, 1=LFO)
    reset(48000.0f);
}

void OscPhas2::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    carPh_ = modPh_ = prevCar_ = 0.0f;
    carSm_.coeff = 1.0f - std::exp(-1.0f / (0.008f * sampleRate)); carSm_.reset(getParam(0));
    ratSm_.coeff = 1.0f - std::exp(-1.0f / (0.010f * sampleRate)); ratSm_.reset(getParam(1));
    idxSm_.coeff = 1.0f - std::exp(-1.0f / (0.010f * sampleRate)); idxSm_.reset(getParam(2));
}

void OscPhas2::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float invSr = ctx.invSampleRate;

    const float carP  = std::clamp(getParam(0), 0.0f, 1.0f);
    const float ratP  = std::clamp(getParam(1), 0.0f, 1.0f);
    const float idxP  = std::clamp(getParam(2), 0.0f, 1.0f);
    const float foldP = std::clamp(getParam(3), 0.0f, 1.0f);
    const float symP  = std::clamp(getParam(4), 0.0f, 1.0f);
    const float busP  = std::clamp(getParam(5), 0.0f, 1.0f);
    const bool syncOn = getParam(6) >= 0.5f;
    const bool lfoRng = getParam(7) >= 0.5f;

    for (int s = 0; s < n; ++s) {
        const float cVo = (carSm_.step(carP) - 0.5f) * 4.0f + (ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f);
        const float mVo = (ctx.inputConnected[1] ? ctx.inputs[1][s] : cVo) + (ratSm_.step(ratP) - 0.5f) * 5.0f;
        const float cHz = std::clamp(voltsToHz(cVo), 16.0f, 14000.0f);
        const float mHz = lfoRng ? (0.08f * std::exp2(ratP * 7.5f)) : std::clamp(voltsToHz(mVo), 16.0f, 16000.0f);

        modPh_ += mHz * invSr;
        bool modWrapped = false;
        if (modPh_ >= 1.0f) { modPh_ -= std::floor(modPh_); modWrapped = true; }
        carPh_ += cHz * invSr;
        if (carPh_ >= 1.0f) carPh_ -= std::floor(carPh_);
        if (syncOn && modWrapped) carPh_ = 0.0f;

        const float modSig = std::sin(modPh_ * TWO_PI_F);
        const float extPm  = ctx.inputConnected[4] ? ctx.inputs[4][s] * 0.2f : 0.0f;
        const float idxCv  = ctx.inputConnected[2] ? std::clamp(ctx.inputs[2][s] * 0.2f, 0.0f, 1.5f) : 1.0f;
        const float pmIdx  = idxSm_.step(idxP) * idxCv * 3.8f;

        // True Thru-Zero Linear Phase Modulation (rock-solid pitch stability at any depth!)
        const float carSig = std::sin(carPh_ * TWO_PI_F + (modSig + extPm) * pmIdx * PI_F);

        // 5-Stage Continuous Wave-Bus (0=SYM -> 0.25=FOLD -> 0.5=PWM -> 0.75=RING -> 1.0=AM)
        const float bus = std::clamp(busP + (ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.1f : 0.0f), 0.0f, 1.0f) * 4.0f;
        const float symBias = (symP - 0.5f) * 1.4f;
        const float wSym  = fastTanh((carSig + symBias) * (1.2f + foldP * 2.5f)) - fastTanh(symBias);
        const float wFold = std::sin((carSig + symBias * 0.5f) * (1.0f + foldP * 5.2f) * 1.5707963f);
        const float wPwm  = (carSig > (symP - 0.5f) * 1.5f) ? 0.92f : -0.92f;
        const float wRing = carSig * modSig;
        const float wAm   = carSig * (0.5f + 0.5f * modSig);

        float finalSig = wSym;
        if (bus < 1.0f)      finalSig = wSym  * (1.0f - bus) + wFold * bus;
        else if (bus < 2.0f) finalSig = wFold * (2.0f - bus) + wPwm  * (bus - 1.0f);
        else if (bus < 3.0f) finalSig = wPwm  * (3.0f - bus) + wRing * (bus - 2.0f);
        else                 finalSig = wRing * (4.0f - bus) + wAm   * (bus - 3.0f);

        prevCar_ = carSig;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(fastTanh(finalSig * 0.95f) * AUDIO_NOMINAL_V);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(carSig * AUDIO_NOMINAL_V);
        if (ctx.outputs[2]) ctx.outputs[2][s] = sanitizeVolt(modSig * AUDIO_NOMINAL_V);
    }
}

} // namespace patchcart
