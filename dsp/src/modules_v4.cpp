#include "patchcart/modules.hpp"
#include <cmath>

namespace patchcart {

// ============================================================================
// 41. JOY·1 — 2D Joystick Axis Generator (Wiard JAG-style 4-Quadrant Vector Core)
// In:  0=X_CV (±5V), 1=Y_CV (±5V)
// Out: 0=NORTH (+Y 0..10V), 1=SOUTH (-Y 0..10V), 2=EAST (+X 0..10V), 3=WEST (-X 0..10V),
//      4=RADIAL (0..10V), 5=X_OUT (±5V), 6=Y_OUT (±5V)
// Params: 0=POS_X (0..1 -> -1..+1), 1=POS_Y (0..1 -> -1..+1),
//         2=REC (0/1), 3=LOOP (0/1), 4=SPEED (0..1 -> 0.25x..4x)
// ============================================================================
JoystickAxis::JoystickAxis(int32_t id)
    : Module(id, ModuleType::JOY_AXIS, /*in*/2, /*out*/7, /*params*/5) {
    setParam(0, 0.50f); // POS_X center
    setParam(1, 0.50f); // POS_Y center
    setParam(2, 0.0f);  // REC off
    setParam(3, 0.0f);  // LOOP off
    setParam(4, 0.45f); // SPEED 1x
    reset(48000.0f);
}

void JoystickAxis::reset(float /*sampleRate*/) noexcept {
    recCount_ = 0;
    playPhase_ = 0.0f;
    recDiv_ = 0;
    wasRec_ = false;
    curX_ = curY_ = 0.0f;
    xSm_.reset(0.0f);
    ySm_.reset(0.0f);
}

void JoystickAxis::process(const ProcessContext& ctx) noexcept {
    const float targetX = (std::clamp(getParam(0), 0.0f, 1.0f) - 0.5f) * 2.0f;
    const float targetY = (std::clamp(getParam(1), 0.0f, 1.0f) - 0.5f) * 2.0f;
    const bool rec  = getParam(2) >= 0.5f;
    const bool loop = getParam(3) >= 0.5f;
    const float spd = 0.25f * std::exp2(std::clamp(getParam(4), 0.0f, 1.0f) * 4.0f);

    if (rec && !wasRec_) {
        recCount_ = 0;
        recDiv_ = 0;
        playPhase_ = 0.0f;
    }
    wasRec_ = rec;

    const float smX = xSm_.step(targetX);
    const float smY = ySm_.step(targetY);

    // Record motion points at ~40 Hz while REC is held/armed
    if (rec) {
        if (++recDiv_ >= 36) {
            recDiv_ = 0;
            if (recCount_ < REC_LEN) {
                recX_[recCount_] = smX;
                recY_[recCount_] = smY;
                ++recCount_;
            } else {
                // Ring overwrite once full
                recX_[static_cast<int>(playPhase_) % REC_LEN] = smX;
                recY_[static_cast<int>(playPhase_) % REC_LEN] = smY;
                playPhase_ = std::fmod(playPhase_ + 1.0f, static_cast<float>(REC_LEN));
            }
        }
    }

    for (int i = 0; i < ctx.blockSize; ++i) {
        float px = smX;
        float py = smY;
        if (!rec && loop && recCount_ >= 4) {
            playPhase_ += (40.0f * spd) * ctx.invSampleRate;
            while (playPhase_ >= static_cast<float>(recCount_)) playPhase_ -= static_cast<float>(recCount_);
            const int i0 = static_cast<int>(playPhase_) % recCount_;
            const int i1 = (i0 + 1) % recCount_;
            const float f = playPhase_ - std::floor(playPhase_);
            px = recX_[i0] * (1.0f - f) + recX_[i1] * f;
            py = recY_[i0] * (1.0f - f) + recY_[i1] * f;
        }
        if (ctx.inputConnected[0]) px += ctx.inputs[0][i] * 0.2f;
        if (ctx.inputConnected[1]) py += ctx.inputs[1][i] * 0.2f;
        px = std::clamp(px, -1.0f, 1.0f);
        py = std::clamp(py, -1.0f, 1.0f);

        const float north  = std::max(0.0f,  py) * GATE_HIGH_V;
        const float south  = std::max(0.0f, -py) * GATE_HIGH_V;
        const float east   = std::max(0.0f,  px) * GATE_HIGH_V;
        const float west   = std::max(0.0f, -px) * GATE_HIGH_V;
        const float radial = std::min(1.0f, std::sqrt(px * px + py * py)) * GATE_HIGH_V;

        ctx.outputs[0][i] = north;
        ctx.outputs[1][i] = south;
        ctx.outputs[2][i] = east;
        ctx.outputs[3][i] = west;
        ctx.outputs[4][i] = radial;
        ctx.outputs[5][i] = px * AUDIO_NOMINAL_V;
        ctx.outputs[6][i] = py * AUDIO_NOMINAL_V;
        curX_ = px;
        curY_ = py;
    }
}

void JoystickAxis::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = curX_;
    aux[1] = curY_;
    aux[2] = static_cast<float>(recCount_);
}

// ============================================================================
// 42. ALIS·1 — Variable-Clock Aliasing Digital & Chord Oscillator
// In:  0=V/OCT, 1=SR_CV, 2=MORPH_CV
// Out: 0=OUT (±5V aliased DAC), 1=SUB (±5V), 2=BIT_NS (±5V 1-bit)
// Params: 0=PITCH, 1=SRATE (300Hz..48kHz), 2=BITS (2..12), 3=MORPH (chord/wave), 4=MODE (0=ALIAS,1=CHORD,2=TABLE,3=D-NOIS)
// ============================================================================
AliasDigitalOsc::AliasDigitalOsc(int32_t id)
    : Module(id, ModuleType::ALIS_OSC, /*in*/3, /*out*/3, /*params*/5) {
    setParam(0, 0.50f); // PITCH (C4)
    setParam(1, 0.42f); // SRATE (~3.5 kHz juicy aliasing!)
    setParam(2, 0.55f); // BITS (~7-bit)
    setParam(3, 0.35f); // MORPH
    setParam(4, 0.0f);  // ALIAS mode
    reset(48000.0f);
}

void AliasDigitalOsc::reset(float /*sampleRate*/) noexcept {
    ph_[0] = ph_[1] = ph_[2] = 0.0f;
    dacPhase_ = 0.0f;
    held_ = 0.0f;
    pitchSm_.reset(getParam(0));
    srSm_.reset(getParam(1));
    morphSm_.reset(getParam(3));
}

void AliasDigitalOsc::process(const ProcessContext& ctx) noexcept {
    // Musical 3-note chord semitone intervals for CHORD mode
    static constexpr float CHORD_INT[6][2] = {
        { 0.0f,  7.0f },  // Power 5th
        { 3.0f,  7.0f },  // Minor triad
        { 4.0f,  7.0f },  // Major triad
        { 3.0f, 10.0f },  // Min 7th
        { 4.0f, 11.0f },  // Maj 7th
        { 5.0f,  7.0f },  // Sus4
    };

    const float pBase = (pitchSm_.step(std::clamp(getParam(0), 0.0f, 1.0f)) - 0.5f) * 4.0f;
    const float srBase = srSm_.step(std::clamp(getParam(1), 0.0f, 1.0f));
    const int bits = std::clamp(2 + static_cast<int>(std::lround(std::clamp(getParam(2), 0.0f, 1.0f) * 10.0f)), 2, 12);
    const float levels = static_cast<float>((1 << bits) - 1) * 0.5f;
    const float morphBase = morphSm_.step(std::clamp(getParam(3), 0.0f, 1.0f));
    const int mode = std::clamp(static_cast<int>(std::lround(getParam(4))), 0, 3);

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float vOct = ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f;
        const float f0 = voltsToHz(vOct + pBase);
        const float morph = std::clamp(morphBase + (ctx.inputConnected[2] ? ctx.inputs[2][i] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float srNorm = std::clamp(srBase + (ctx.inputConnected[1] ? ctx.inputs[1][i] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float dacHz = 300.0f * std::pow(160.0f, srNorm);

        // Advance oscillator phases continuously; sample deliberately un-antialiased at variable DAC clock!
        const int chordIdx = std::clamp(static_cast<int>(morph * 5.99f), 0, 5);
        const float f1 = (mode == 1) ? voltsToHz(vOct + pBase + CHORD_INT[chordIdx][0] / 12.0f) : f0 * 1.5f;
        const float f2 = (mode == 1) ? voltsToHz(vOct + pBase + CHORD_INT[chordIdx][1] / 12.0f) : f0 * 2.0f;

        ph_[0] += f0 * ctx.invSampleRate; if (ph_[0] >= 1.0f) ph_[0] -= std::floor(ph_[0]);
        ph_[1] += f1 * ctx.invSampleRate; if (ph_[1] >= 1.0f) ph_[1] -= std::floor(ph_[1]);
        ph_[2] += f2 * ctx.invSampleRate; if (ph_[2] >= 1.0f) ph_[2] -= std::floor(ph_[2]);

        dacPhase_ += dacHz * ctx.invSampleRate;
        if (dacPhase_ >= 1.0f) {
            dacPhase_ -= std::floor(dacPhase_);
            float raw = 0.0f;
            if (mode == 0) {
                // Deliberately naive aliasing saw/pulse/FM blend
                const float saw = 2.0f * ph_[0] - 1.0f;
                const float pls = (ph_[0] < (0.15f + morph * 0.7f)) ? 1.0f : -1.0f;
                raw = saw * (1.0f - morph) + pls * morph;
            } else if (mode == 1) {
                // 3-voice lo-fi digital chord
                const float s0 = (2.0f * ph_[0] - 1.0f);
                const float s1 = (2.0f * ph_[1] - 1.0f);
                const float s2 = (2.0f * ph_[2] - 1.0f);
                raw = (s0 + s1 + s2) * 0.36f;
            } else if (mode == 2) {
                // Stepped harmonic wavetable
                const float h = 1.0f + morph * 7.0f;
                raw = 0.65f * std::sin(ph_[0] * TWO_PI_F) + 0.35f * std::sin(ph_[0] * TWO_PI_F * std::round(h));
            } else {
                // Clocked digital XOR noise pitched by DAC rate & morph
                const uint32_t bit = ((lfsr_ >> 0) ^ (lfsr_ >> 2) ^ (lfsr_ >> 3) ^ (lfsr_ >> 5)) & 1u;
                lfsr_ = (lfsr_ >> 1) | (bit << 15);
                raw = (static_cast<float>(lfsr_ & 0xFFu) / 127.5f) - 1.0f;
                raw = raw * (0.4f + 0.6f * morph) + ((ph_[0] < 0.5f) ? 0.35f : -0.35f) * (1.0f - morph);
            }
            // Bit-depth quantize
            held_ = std::round(std::clamp(raw, -1.0f, 1.0f) * levels) / levels;
        }

        ctx.outputs[0][i] = held_ * AUDIO_NOMINAL_V;
        ctx.outputs[1][i] = (ph_[0] < 0.5f ? 1.0f : -1.0f) * AUDIO_NOMINAL_V;
        ctx.outputs[2][i] = (held_ >= 0.0f ? 1.0f : -1.0f) * AUDIO_NOMINAL_V;
    }
}

// ============================================================================
// 43. WOBL·1 — Physics / Chaos Dual-Pendulum LFO (5 Physical Models)
// In:  0=FREQ_CV, 1=MOD_CV, 2=SYNC
// Out: 0=OUT (±5V), 1=PHASED (±5V), 2=TRIG (+10V)
// Params: 0=FREQ, 1=MOD (chaos/damping/bounce), 2=PHASE, 3=SHAPE (0=BASIC,1=TWANG,2=PEND,3=STEP,4=TWIN)
// ============================================================================
WobblePhysicsLfo::WobblePhysicsLfo(int32_t id)
    : Module(id, ModuleType::WOBL_LFO, /*in*/3, /*out*/3, /*params*/4) {
    setParam(0, 0.38f); // FREQ
    setParam(1, 0.55f); // MOD
    setParam(2, 0.25f); // PHASE
    setParam(3, 2.0f);  // PENDULUM default (alive!)
    reset(48000.0f);
}

void WobblePhysicsLfo::reset(float /*sampleRate*/) noexcept {
    phase_ = 0.0f;
    p1_ = 0.7f; v1_ = 0.2f;
    p2_ = -0.4f; v2_ = -0.15f;
    held1_ = held2_ = 0.0f;
    trigSamples_ = 0;
    lastOut1_ = lastOut2_ = 0.0f;
    sync_.reset();
}

void WobblePhysicsLfo::process(const ProcessContext& ctx) noexcept {
    const float freqBase = std::clamp(getParam(0), 0.0f, 1.0f);
    const float modBase  = std::clamp(getParam(1), 0.0f, 1.0f);
    const float phOff    = std::clamp(getParam(2), 0.0f, 1.0f);
    const int shape      = std::clamp(static_cast<int>(std::lround(getParam(3))), 0, 4);
    const int trigLen    = static_cast<int>(ctx.sampleRate * 0.008f);

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float fCv = ctx.inputConnected[0] ? (ctx.inputs[0][i] * 0.1f) : 0.0f;
        const float hz  = 0.08f * std::exp2(std::clamp(freqBase + fCv, 0.0f, 1.0f) * 8.5f);
        const float mod = std::clamp(modBase + (ctx.inputConnected[1] ? ctx.inputs[1][i] * 0.1f : 0.0f), 0.0f, 1.0f);

        bool wrapped = false;
        if (ctx.inputConnected[2] && sync_.process(ctx.inputs[2][i])) {
            phase_ = 0.0f;
            wrapped = true;
            // Excite physical oscillator on sync trigger!
            v1_ += 1.4f;
            v2_ -= 0.9f;
        }
        phase_ += hz * ctx.invSampleRate;
        if (phase_ >= 1.0f) {
            phase_ -= std::floor(phase_);
            wrapped = true;
        }
        if (wrapped) trigSamples_ = trigLen;

        // Coupled nonlinear spring/pendulum physics step (bounded & rock-solid!)
        const float dt = std::min(0.025f, hz * ctx.invSampleRate * TWO_PI_F);
        const float kCouple = 0.6f + mod * 2.2f;
        const float damp = 0.9992f - (1.0f - mod) * 0.002f;
        const float a1 = -p1_ - kCouple * (p1_ - p2_) - 0.35f * p1_ * p1_ * p1_;
        const float a2 = -1.37f * p2_ + kCouple * (p1_ - p2_) + 0.45f * std::sin(phase_ * TWO_PI_F);
        v1_ = std::clamp((v1_ + a1 * dt) * damp, -3.5f, 3.5f);
        v2_ = std::clamp((v2_ + a2 * dt) * damp, -3.5f, 3.5f);
        p1_ = std::clamp(p1_ + v1_ * dt, -1.5f, 1.5f);
        p2_ = std::clamp(p2_ + v2_ * dt, -1.5f, 1.5f);
        // Keep energy alive if it decays too low
        if (std::fabs(p1_) + std::fabs(v1_) < 0.08f) v1_ += 0.6f;

        float o1 = 0.0f, o2 = 0.0f;
        if (shape == 0) {
            // Basic morphing LFO
            o1 = std::sin(phase_ * TWO_PI_F);
            o2 = std::sin((phase_ + phOff) * TWO_PI_F);
            o1 = o1 * (1.0f - mod) + fastTanh(o1 * 3.5f) * mod;
            o2 = o2 * (1.0f - mod) + fastTanh(o2 * 3.5f) * mod;
        } else if (shape == 1) {
            // Twang: damped plucked spring per cycle!
            const float env = std::exp(-phase_ * (1.5f + (1.0f - mod) * 5.0f));
            const float oscFreq = 2.0f + mod * 5.0f;
            o1 = std::sin(phase_ * TWO_PI_F * oscFreq) * env;
            o2 = std::sin((phase_ + phOff) * TWO_PI_F * oscFreq) * env;
        } else if (shape == 2) {
            // Double pendulum chaos
            o1 = fastTanh(p1_ * 1.1f);
            o2 = fastTanh((p2_ * (1.0f - phOff) + p1_ * phOff) * 1.1f);
        } else if (shape == 3) {
            // Stepped chaos (samples pendulum each cycle)
            if (wrapped) {
                held1_ = fastTanh(p1_ * 1.2f);
                held2_ = fastTanh(p2_ * 1.2f);
            }
            o1 = held1_;
            o2 = held2_;
        } else {
            // Phased Twin harmonic LFO
            o1 = 0.7f * std::sin(phase_ * TWO_PI_F) + 0.3f * std::sin(phase_ * TWO_PI_F * (2.0f + mod * 3.0f));
            o2 = 0.7f * std::sin((phase_ + phOff) * TWO_PI_F) + 0.3f * std::cos((phase_ + phOff) * TWO_PI_F * (2.0f + mod * 3.0f));
        }

        ctx.outputs[0][i] = o1 * AUDIO_NOMINAL_V;
        ctx.outputs[1][i] = o2 * AUDIO_NOMINAL_V;
        ctx.outputs[2][i] = (trigSamples_ > 0) ? (--trigSamples_, GATE_HIGH_V) : 0.0f;
        lastOut1_ = o1;
        lastOut2_ = o2;
    }
}

void WobblePhysicsLfo::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = lastOut1_;
    aux[1] = lastOut2_;
}

// ============================================================================
// 44. SLOP·2 — Dual Patch-Programmable Slope Generator (Independent Rise/Fall CV + Logic Mix)
// In:  0=TRIG1, 1=RISE1_CV, 2=FALL1_CV, 3=TRIG2, 4=RISE2_CV, 5=FALL2_CV
// Out: 0=OUT1 (0..10V), 1=OUT2 (0..10V), 2=EOR1, 3=EOC2, 4=SUM, 5=OR_MAX, 6=DIFF
// Params: 0=RISE1, 1=FALL1, 2=LOOP1, 3=RISE2, 4=FALL2, 5=LOOP2
// ============================================================================
DualSlopeGen::DualSlopeGen(int32_t id)
    : Module(id, ModuleType::SLOP_2, /*in*/6, /*out*/7, /*params*/6) {
    setParam(0, 0.10f); setParam(1, 0.42f); setParam(2, 0.0f);
    setParam(3, 0.25f); setParam(4, 0.55f); setParam(5, 1.0f); // Ch 2 looping!
    reset(48000.0f);
}

void DualSlopeGen::reset(float /*sampleRate*/) noexcept {
    for (int c = 0; c < 2; ++c) {
        ch_[c].st = Slope::St::IDLE;
        ch_[c].lvl = 0.0f;
        ch_[c].eorSamples = ch_[c].eocSamples = 0;
        ch_[c].trig.reset();
    }
}

void DualSlopeGen::process(const ProcessContext& ctx) noexcept {
    const float rBase[2] = { std::clamp(getParam(0), 0.0f, 1.0f), std::clamp(getParam(3), 0.0f, 1.0f) };
    const float fBase[2] = { std::clamp(getParam(1), 0.0f, 1.0f), std::clamp(getParam(4), 0.0f, 1.0f) };
    const bool  loop[2]  = { getParam(2) >= 0.5f, getParam(5) >= 0.5f };
    const int trigLen = static_cast<int>(ctx.sampleRate * 0.005f);

    for (int i = 0; i < ctx.blockSize; ++i) {
        float outV[2] = { 0.0f, 0.0f };
        for (int c = 0; c < 2; ++c) {
            auto& s = ch_[c];
            const int pBase = c * 3;
            if (ctx.inputConnected[pBase] && s.trig.process(ctx.inputs[pBase][i])) {
                s.st = Slope::St::RISE;
            }
            if (loop[c] && s.st == Slope::St::IDLE) s.st = Slope::St::RISE;

            const float rCv = ctx.inputConnected[pBase + 1] ? ctx.inputs[pBase + 1][i] * 0.08f : 0.0f;
            const float fCv = ctx.inputConnected[pBase + 2] ? ctx.inputs[pBase + 2][i] * 0.08f : 0.0f;
            const float rSec = 0.0008f * std::exp2(std::clamp(rBase[c] + rCv, 0.0f, 1.0f) * 11.5f);
            const float fSec = 0.0008f * std::exp2(std::clamp(fBase[c] + fCv, 0.0f, 1.0f) * 11.5f);

            if (s.st == Slope::St::RISE) {
                s.lvl += ctx.invSampleRate / rSec;
                if (s.lvl >= 1.0f) {
                    s.lvl = 1.0f;
                    s.st = Slope::St::FALL;
                    s.eorSamples = trigLen;
                }
            } else if (s.st == Slope::St::FALL) {
                s.lvl -= ctx.invSampleRate / fSec;
                if (s.lvl <= 0.0f) {
                    s.lvl = 0.0f;
                    s.st = loop[c] ? Slope::St::RISE : Slope::St::IDLE;
                    s.eocSamples = trigLen;
                }
            }
            outV[c] = s.lvl * GATE_HIGH_V;
        }
        ctx.outputs[0][i] = outV[0];
        ctx.outputs[1][i] = outV[1];
        ctx.outputs[2][i] = (ch_[0].eorSamples > 0) ? (--ch_[0].eorSamples, GATE_HIGH_V) : 0.0f;
        ctx.outputs[3][i] = (ch_[1].eocSamples > 0) ? (--ch_[1].eocSamples, GATE_HIGH_V) : 0.0f;
        ctx.outputs[4][i] = (outV[0] + outV[1]) * 0.5f;
        ctx.outputs[5][i] = std::max(outV[0], outV[1]);
        ctx.outputs[6][i] = outV[0] - outV[1];
    }
}

void DualSlopeGen::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = ch_[0].lvl;
    aux[1] = ch_[1].lvl;
}

// ============================================================================
// 45. MTX·3 — 3x3 Bipolar Attenuverting Matrix Mixer
// In:  0=IN1, 1=IN2, 2=IN3
// Out: 0=OUT1, 1=OUT2, 2=OUT3
// Params: 0..8 = row-major gains (row*3 + col, 0..1 -> -1.0..+1.0, 0.5 = 0)
// ============================================================================
MatrixMixer3::MatrixMixer3(int32_t id)
    : Module(id, ModuleType::MTX_3, /*in*/3, /*out*/3, /*params*/9) {
    // Diagonal unity (+1), off-diagonals 0 (center)
    for (int i = 0; i < 9; ++i) setParam(i, (i % 4 == 0) ? 1.0f : 0.5f);
}

void MatrixMixer3::process(const ProcessContext& ctx) noexcept {
    float g[9];
    for (int i = 0; i < 9; ++i) g[i] = (std::clamp(getParam(i), 0.0f, 1.0f) - 0.5f) * 2.0f;
    outPk_[0] = outPk_[1] = outPk_[2] = 0.0f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float x0 = ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f;
        const float x1 = ctx.inputConnected[1] ? ctx.inputs[1][i] : 0.0f;
        const float x2 = ctx.inputConnected[2] ? ctx.inputs[2][i] : 0.0f;
        for (int r = 0; r < 3; ++r) {
            const float y = x0 * g[r * 3] + x1 * g[r * 3 + 1] + x2 * g[r * 3 + 2];
            ctx.outputs[r][i] = y;
            const float a = std::fabs(y) * 0.2f;
            if (a > outPk_[r]) outPk_[r] = std::min(a, 1.0f);
        }
    }
}

void MatrixMixer3::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = outPk_[0]; aux[1] = outPk_[1]; aux[2] = outPk_[2];
}

// ============================================================================
// 46. SHFT·4 — 4-Stage Analog Shift Register (CV Canon / Chord Generator)
// In:  0=CV_IN, 1=CLK, 2=RST
// Out: 0=S1, 1=S2, 2=S3, 3=S4, 4=AVG
// Params: 0=GLIDE (0..1)
// ============================================================================
AnalogShiftReg4::AnalogShiftReg4(int32_t id)
    : Module(id, ModuleType::SHFT_4, /*in*/3, /*out*/5, /*params*/1) {
    setParam(0, 0.0f);
    reset(48000.0f);
}

void AnalogShiftReg4::reset(float /*sampleRate*/) noexcept {
    for (int s = 0; s < 4; ++s) stages_[s] = 0.0f;
    clk_.reset(); rst_.reset();
}

void AnalogShiftReg4::process(const ProcessContext& ctx) noexcept {
    for (int i = 0; i < ctx.blockSize; ++i) {
        if (ctx.inputConnected[2] && rst_.process(ctx.inputs[2][i])) {
            for (int s = 0; s < 4; ++s) stages_[s] = 0.0f;
        }
        if (ctx.inputConnected[1] && clk_.process(ctx.inputs[1][i])) {
            stages_[3] = stages_[2];
            stages_[2] = stages_[1];
            stages_[1] = stages_[0];
            stages_[0] = ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f;
        }
        ctx.outputs[0][i] = stages_[0];
        ctx.outputs[1][i] = stages_[1];
        ctx.outputs[2][i] = stages_[2];
        ctx.outputs[3][i] = stages_[3];
        ctx.outputs[4][i] = 0.25f * (stages_[0] + stages_[1] + stages_[2] + stages_[3]);
    }
}

void AnalogShiftReg4::fillAuxTelemetry(float aux[4]) const noexcept {
    for (int s = 0; s < 4; ++s) aux[s] = stages_[s];
}

// ============================================================================
// 47. BRST·1 — Ratchet / Bouncing-Ball Burst Generator
// In:  0=TRIG, 1=COUNT_CV, 2=RATE_CV
// Out: 0=BURST (+10V), 1=EOB (+10V end-of-burst), 2=ENV (decaying ramp across burst!)
// Params: 0=COUNT (1..16), 1=RATE, 2=ACCEL (0..1 -> decel..steady..bouncing accel), 3=PROB, 4=MANUAL_PING
// ============================================================================
BurstGenerator::BurstGenerator(int32_t id)
    : Module(id, ModuleType::BRST_1, /*in*/3, /*out*/3, /*params*/5) {
    setParam(0, 0.35f); // ~6 hits
    setParam(1, 0.55f); // ~14 Hz
    setParam(2, 0.72f); // bouncing-ball acceleration!
    setParam(3, 1.00f); // 100% prob
    setParam(4, 0.0f);  // manual ping
    reset(48000.0f);
}

void BurstGenerator::reset(float /*sampleRate*/) noexcept {
    hitsLeft_ = totalHits_ = 0;
    timer_ = 0.0f;
    curInterval_ = 0.08f;
    pulseLeft_ = eobLeft_ = 0;
    lastManual_ = getParam(4);
    trig_.reset();
}

void BurstGenerator::process(const ProcessContext& ctx) noexcept {
    const float cntBase = std::clamp(getParam(0), 0.0f, 1.0f);
    const float ratBase = std::clamp(getParam(1), 0.0f, 1.0f);
    const float accel   = (std::clamp(getParam(2), 0.0f, 1.0f) - 0.5f) * 2.0f; // -1..+1
    const float prob    = std::clamp(getParam(3), 0.0f, 1.0f);
    const int pulseLen  = static_cast<int>(ctx.sampleRate * 0.005f);

    bool manual = false;
    const float mp = getParam(4);
    if (mp != lastManual_) { lastManual_ = mp; manual = true; }

    for (int i = 0; i < ctx.blockSize; ++i) {
        bool fire = manual;
        manual = false;
        if (ctx.inputConnected[0] && trig_.process(ctx.inputs[0][i])) fire = true;
        if (fire) {
            const float cNorm = std::clamp(cntBase + (ctx.inputConnected[1] ? ctx.inputs[1][i] * 0.1f : 0.0f), 0.0f, 1.0f);
            const float rNorm = std::clamp(ratBase + (ctx.inputConnected[2] ? ctx.inputs[2][i] * 0.1f : 0.0f), 0.0f, 1.0f);
            totalHits_ = 1 + static_cast<int>(std::lround(cNorm * 15.0f));
            hitsLeft_ = totalHits_;
            const float hz = 2.0f * std::exp2(rNorm * 5.2f); // 2..74 Hz
            curInterval_ = 1.0f / hz;
            timer_ = 0.0f;
        }

        if (hitsLeft_ > 0) {
            timer_ -= ctx.invSampleRate;
            if (timer_ <= 0.0f) {
                rng_ = rng_ * 1664525u + 1013904223u;
                const float u = static_cast<float>(rng_ >> 8) * (1.0f / 16777216.0f);
                if (u <= prob) pulseLeft_ = pulseLen;
                --hitsLeft_;
                if (hitsLeft_ == 0) {
                    eobLeft_ = pulseLen;
                } else {
                    // Bouncing-ball physics: accel > 0 shrinks interval, accel < 0 stretches it
                    const float mult = std::pow(2.0f, -accel * 0.38f);
                    curInterval_ = std::clamp(curInterval_ * mult, 0.008f, 0.65f);
                    timer_ = curInterval_;
                }
            }
        }

        ctx.outputs[0][i] = (pulseLeft_ > 0) ? (--pulseLeft_, GATE_HIGH_V) : 0.0f;
        ctx.outputs[1][i] = (eobLeft_ > 0) ? (--eobLeft_, GATE_HIGH_V) : 0.0f;
        const float envV = (totalHits_ > 0 && hitsLeft_ > 0)
            ? (static_cast<float>(hitsLeft_) / static_cast<float>(totalHits_)) * GATE_HIGH_V
            : 0.0f;
        ctx.outputs[2][i] = envV;
    }
}

void BurstGenerator::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = static_cast<float>(hitsLeft_);
    aux[1] = static_cast<float>(totalHits_);
}

// ============================================================================
// 48. COMB·1 — 1V/Oct Tuned Comb / Karplus-Strong Resonator
// In:  0=IN, 1=V/OCT, 2=FDBK_CV
// Out: 0=OUT (±5V)
// Params: 0=PITCH, 1=FDBK (0..1 -> -0.97..+0.97, 0.5=0), 2=DAMP, 3=MIX
// ============================================================================
TunedCombResonator::TunedCombResonator(int32_t id)
    : Module(id, ModuleType::COMB_1, /*in*/3, /*out*/1, /*params*/4) {
    buf_.assign(MAX_COMB, 0.0f);
    setParam(0, 0.50f); // PITCH C4
    setParam(1, 0.94f); // +0.88 resonant Karplus-Strong decay
    setParam(2, 0.35f); // DAMP
    setParam(3, 0.80f); // MIX
    reset(48000.0f);
}

void TunedCombResonator::reset(float /*sampleRate*/) noexcept {
    std::fill(buf_.begin(), buf_.end(), 0.0f);
    writeIdx_ = 0;
    dampState_ = 0.0f;
    pitchSm_.reset(getParam(0));
    fbSm_.reset(getParam(1));
}

void TunedCombResonator::process(const ProcessContext& ctx) noexcept {
    const float pBase  = (pitchSm_.step(std::clamp(getParam(0), 0.0f, 1.0f)) - 0.5f) * 4.0f;
    const float fbBase = (fbSm_.step(std::clamp(getParam(1), 0.0f, 1.0f)) - 0.5f) * 1.94f;
    const float damp   = 1.0f - std::clamp(getParam(2), 0.0f, 1.0f) * 0.85f;
    const float mix    = std::clamp(getParam(3), 0.0f, 1.0f);

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float dry  = ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f;
        const float vOct = ctx.inputConnected[1] ? ctx.inputs[1][i] : 0.0f;
        const float hz   = std::clamp(voltsToHz(vOct + pBase), 24.0f, 4200.0f);
        const float delaySamp = std::clamp((ctx.sampleRate / hz) - 0.5f, 4.0f, static_cast<float>(MAX_COMB - 4));

        float rPos = static_cast<float>(writeIdx_) - delaySamp;
        while (rPos < 0.0f) rPos += MAX_COMB;
        const int i0 = static_cast<int>(rPos) & (MAX_COMB - 1);
        const int i1 = (i0 + 1) & (MAX_COMB - 1);
        const float frac = rPos - std::floor(rPos);
        const float delayed = buf_[i0] * (1.0f - frac) + buf_[i1] * frac;

        dampState_ += (delayed - dampState_) * damp;
        const float fb = std::clamp(fbBase + (ctx.inputConnected[2] ? ctx.inputs[2][i] * 0.1f : 0.0f), -0.975f, 0.975f);
        buf_[writeIdx_] = fastTanh((dry + dampState_ * fb) / 8.5f) * 8.5f;
        writeIdx_ = (writeIdx_ + 1) & (MAX_COMB - 1);

        ctx.outputs[0][i] = dry * (1.0f - mix) + dampState_ * mix;
    }
}

// ============================================================================
// 49. CRSH·1 — External-Clockable Sample-Rate & Bit Crusher
// In:  0=IN, 1=CLK_IN (external sample clock!), 2=SR_CV
// Out: 0=OUT
// Params: 0=SRATE (80Hz..48kHz), 1=BITS (1..12), 2=MIX
// ============================================================================
BitSrCrusher::BitSrCrusher(int32_t id)
    : Module(id, ModuleType::CRSH_1, /*in*/3, /*out*/1, /*params*/3) {
    setParam(0, 0.55f); // SRATE
    setParam(1, 0.45f); // ~6 bits
    setParam(2, 1.00f); // 100% wet
    reset(48000.0f);
}

void BitSrCrusher::reset(float /*sampleRate*/) noexcept {
    srPhase_ = 0.0f;
    held_ = 0.0f;
    extClk_.reset();
}

void BitSrCrusher::process(const ProcessContext& ctx) noexcept {
    const float srBase = std::clamp(getParam(0), 0.0f, 1.0f);
    const int bits = std::clamp(1 + static_cast<int>(std::lround(std::clamp(getParam(1), 0.0f, 1.0f) * 11.0f)), 1, 12);
    const float steps = static_cast<float>(1 << bits) * 0.5f;
    const float mix = std::clamp(getParam(2), 0.0f, 1.0f);

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float dry = ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f;
        bool sampleNow = false;
        if (ctx.inputConnected[1]) {
            sampleNow = extClk_.process(ctx.inputs[1][i]);
        } else {
            const float srNorm = std::clamp(srBase + (ctx.inputConnected[2] ? ctx.inputs[2][i] * 0.1f : 0.0f), 0.0f, 1.0f);
            const float hz = 80.0f * std::pow(600.0f, srNorm);
            srPhase_ += hz * ctx.invSampleRate;
            if (srPhase_ >= 1.0f) {
                srPhase_ -= std::floor(srPhase_);
                sampleNow = true;
            }
        }
        if (sampleNow) {
            const float norm = std::clamp(dry / AUDIO_NOMINAL_V, -1.0f, 1.0f);
            held_ = (std::round(norm * steps) / steps) * AUDIO_NOMINAL_V;
        }
        ctx.outputs[0][i] = dry * (1.0f - mix) + held_ * mix;
    }
}

// ============================================================================
// 50. TUN·1 — Chromatic Zero-Cross Pitch Tuner + Concert A440 / C4 Reference Sine
// In:  0=IN
// Out: 0=THRU, 1=REF_OUT (±5V pure calibration sine: A4=440Hz or C4=261.63Hz)
// Params: 0=REF_NOTE (0=A4 440Hz, 1=C4 261.63Hz)
// ============================================================================
ChromaticTuner::ChromaticTuner(int32_t id)
    : Module(id, ModuleType::TUN_1, /*in*/1, /*out*/2, /*params*/1) {
    setParam(0, 0.0f); // A4 = 440.0 Hz standard
    reset(48000.0f);
}

void ChromaticTuner::reset(float /*sampleRate*/) noexcept {
    refPhase_ = 0.0f;
    prevIn_ = 0.0f;
    samplesSinceCross_ = 0;
    lastCrossFrac_ = 0.0f;
    estHz_ = 0.0f;
    rms_ = 0.0f;
}

void ChromaticTuner::process(const ProcessContext& ctx) noexcept {
    const float refHz = (getParam(0) >= 0.5f) ? C4_HZ : 440.0f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float x = ctx.inputConnected[0] ? ctx.inputs[0][i] : 0.0f;
        ctx.outputs[0][i] = x;

        rms_ += (std::fabs(x) - rms_) * 0.002f;
        ++samplesSinceCross_;
        if (prevIn_ <= 0.0f && x > 0.0f && rms_ > 0.15f) {
            const float frac = -prevIn_ / std::max(1e-6f, x - prevIn_);
            const float period = static_cast<float>(samplesSinceCross_) + frac - lastCrossFrac_;
            lastCrossFrac_ = frac;
            if (period >= 8.0f && period <= ctx.sampleRate / 24.0f) {
                const float hz = ctx.sampleRate / period;
                estHz_ = (estHz_ <= 1.0f || std::fabs(hz - estHz_) > estHz_ * 0.25f)
                    ? hz
                    : (estHz_ * 0.85f + hz * 0.15f);
            }
            samplesSinceCross_ = 0;
        }
        if (samplesSinceCross_ > static_cast<int>(ctx.sampleRate * 0.15f)) {
            estHz_ = 0.0f;
        }
        prevIn_ = x;

        refPhase_ += refHz * ctx.invSampleRate;
        if (refPhase_ >= 1.0f) refPhase_ -= 1.0f;
        ctx.outputs[1][i] = std::sin(refPhase_ * TWO_PI_F) * AUDIO_NOMINAL_V;
    }
}

void ChromaticTuner::fillAuxTelemetry(float aux[4]) const noexcept {
    aux[0] = estHz_;
    aux[1] = rms_;
}

// ============================================================================
// 51. SEM·12 — State-12 2-Pole Continuously Morphable Filter (LP <-> Notch <-> HP + BP)
// In:  0=IN, 1=CV, 2=MORPH_CV
// Out: 0=MORPH_OUT, 1=BP_OUT
// Params: 0=CUTOFF, 1=RES, 2=MORPH (0=LP, 0.5=NOTCH, 1=HP), 3=CV_AMT
// ============================================================================
VcfSem12::VcfSem12(int32_t id)
    : Module(id, ModuleType::VCF_SEM, /*in*/3, /*out*/2, /*params*/4) {
    setParam(0, 0.58f); // CUTOFF
    setParam(1, 0.42f); // RES
    setParam(2, 0.0f);  // LP
    setParam(3, 0.55f); // CV_AMT
    reset(48000.0f);
}

void VcfSem12::reset(float /*sampleRate*/) noexcept {
    ic1_ = ic2_ = 0.0f;
    cutSm_.reset(getParam(0));
    resSm_.reset(getParam(1));
    morphSm_.reset(getParam(2));
}

void VcfSem12::process(const ProcessContext& ctx) noexcept {
    const float cutBase = cutSm_.step(std::clamp(getParam(0), 0.0f, 1.0f));
    const float resBase = resSm_.step(std::clamp(getParam(1), 0.0f, 1.0f));
    const float mBase   = morphSm_.step(std::clamp(getParam(2), 0.0f, 1.0f));
    const float cvAmt   = std::clamp(getParam(3), 0.0f, 1.0f);
    const float k = 1.95f - resBase * 1.82f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float x = ctx.inputConnected[0] ? (ctx.inputs[0][i] / AUDIO_NOMINAL_V) : 0.0f;
        const float cv = ctx.inputConnected[1] ? (ctx.inputs[1][i] * 0.08f * cvAmt) : 0.0f;
        const float fc = 24.0f * std::exp2(std::clamp(cutBase + cv, 0.0f, 1.0f) * 9.3f);
        const float g = std::tan(PI_F * std::min(fc, ctx.sampleRate * 0.42f) * ctx.invSampleRate);
        const float a1 = 1.0f / (1.0f + g * (g + k));
        const float a2 = g * a1;
        const float a3 = g * a2;
        const float v3 = x - ic2_;
        const float v1 = a1 * ic1_ + a2 * v3;
        const float v2 = ic2_ + a2 * ic1_ + a3 * v3;
        ic1_ = fastTanh((2.0f * v1 - ic1_) * 0.94f) * 1.064f;
        ic2_ = fastTanh((2.0f * v2 - ic2_) * 0.94f) * 1.064f;

        const float lp = v2;
        const float bp = v1;
        const float hp = x - k * v1 - v2;
        const float notch = lp + hp;

        const float m = std::clamp(mBase + (ctx.inputConnected[2] ? ctx.inputs[2][i] * 0.1f : 0.0f), 0.0f, 1.0f);
        const float morphed = (m < 0.5f)
            ? (lp * (1.0f - m * 2.0f) + notch * (m * 2.0f))
            : (notch * (1.0f - (m - 0.5f) * 2.0f) + hp * ((m - 0.5f) * 2.0f));

        ctx.outputs[0][i] = morphed * AUDIO_NOMINAL_V;
        ctx.outputs[1][i] = bp * AUDIO_NOMINAL_V;
    }
}

// ============================================================================
// 52. DIO·18 — Acid-18 Asymmetric Diode Ladder Filter
// In:  0=IN, 1=CV, 2=ACCENT
// Out: 0=OUT
// Params: 0=CUTOFF, 1=RES, 2=CV_AMT, 3=DRIVE
// ============================================================================
VcfDiode18::VcfDiode18(int32_t id)
    : Module(id, ModuleType::VCF_DIO, /*in*/3, /*out*/1, /*params*/4) {
    setParam(0, 0.50f); // CUTOFF
    setParam(1, 0.65f); // RES (acid squelch!)
    setParam(2, 0.65f); // CV_AMT
    setParam(3, 0.45f); // DRIVE
    reset(48000.0f);
}

void VcfDiode18::reset(float /*sampleRate*/) noexcept {
    for (int k = 0; k < 4; ++k) s_[k] = 0.0f;
    cutSm_.reset(getParam(0));
    resSm_.reset(getParam(1));
}

void VcfDiode18::process(const ProcessContext& ctx) noexcept {
    const float cutBase = cutSm_.step(std::clamp(getParam(0), 0.0f, 1.0f));
    const float resBase = resSm_.step(std::clamp(getParam(1), 0.0f, 1.0f));
    const float cvAmt   = std::clamp(getParam(2), 0.0f, 1.0f);
    const float drive   = 1.0f + std::clamp(getParam(3), 0.0f, 1.0f) * 3.2f;

    for (int i = 0; i < ctx.blockSize; ++i) {
        const float x = ctx.inputConnected[0] ? (ctx.inputs[0][i] / AUDIO_NOMINAL_V) : 0.0f;
        const float acc = ctx.inputConnected[2] ? std::max(0.0f, ctx.inputs[2][i] * 0.08f) : 0.0f;
        const float cv = (ctx.inputConnected[1] ? ctx.inputs[1][i] * 0.08f * cvAmt : 0.0f) + acc * 0.55f;
        const float fc = 28.0f * std::exp2(std::clamp(cutBase + cv, 0.0f, 1.0f) * 9.0f);
        const float g  = std::clamp(1.0f - std::exp(-TWO_PI_F * fc * ctx.invSampleRate), 0.001f, 0.84f);

        // Asymmetric diode ladder (3-pole dominant 18dB/oct + slight 4th-pole feedback asymmetry)
        const float fb = (resBase + acc * 0.25f) * 3.6f * fastTanh(s_[3] * 1.15f + 0.08f);
        const float u0 = fastTanh((x * drive - fb) * 0.9f) * 1.12f;
        s_[0] += (u0 - s_[0] + 0.22f * s_[1]) * g;
        s_[1] += (fastTanh(s_[0] * 1.05f) - s_[1] + 0.18f * s_[2]) * g;
        s_[2] += (s_[1] - s_[2]) * g;
        s_[3] += (s_[2] - s_[3]) * (g * 0.65f);

        ctx.outputs[0][i] = s_[2] * AUDIO_NOMINAL_V;
    }
}

} // namespace patchcart
