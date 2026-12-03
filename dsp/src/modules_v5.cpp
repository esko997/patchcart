#include "patchcart/modules.hpp"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace patchcart {

namespace {

inline float whiteNoise(uint32_t& state) noexcept {
    state = state * 1664525u + 1013904223u;
    return static_cast<float>(static_cast<int32_t>(state)) * (1.0f / 2147483648.0f);
}

} // namespace

// ============================================================================
// 53. PLUK·1 — Physical Plucked / Bowed String Voice
// ============================================================================
VoxPluck::VoxPluck(int32_t id)
    : Module(id, ModuleType::VOX_PLUK, /*in*/4, /*out*/2, /*params*/6) {
    setParam(0, 0.50f); // TUNE (C4)
    setParam(1, 0.72f); // DAMP (decay/sustain)
    setParam(2, 0.65f); // BRIGHT
    setParam(3, 0.32f); // POS (pick position bridge <-> neck)
    setParam(4, 0.40f); // BODY resonance
    setParam(5, 0.0f);  // EXCITER (0=PICK, 1=MALLET, 2=BOW, 3=NOISE)
    buf_.assign(MAX_STR, 0.0f);
    reset(48000.0f);
}

void VoxPluck::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    std::fill(buf_.begin(), buf_.end(), 0.0f);
    writeIdx_ = 0;
    dampLp_ = 0.0f;
    bodyIc1_ = bodyIc2_ = 0.0f;
    excEnv_ = ampEnv_ = 0.0f;
    accent_ = 1.0f;
    trig_.reset();
    tuneSm_.reset(getParam(0));
    dampSm_.reset(getParam(1));
}

void VoxPluck::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const float bright = std::clamp(getParam(2), 0.0f, 1.0f);
    const float pos    = std::clamp(getParam(3), 0.05f, 0.90f);
    const float body   = std::clamp(getParam(4), 0.0f, 1.0f);
    const int excMode  = std::clamp(static_cast<int>(std::lround(getParam(5))), 0, 3);

    const float gBody = std::tan(PI_F * std::clamp(180.0f + body * 420.0f, 80.0f, 1800.0f) * invSr);
    const float kBody = 0.45f;
    const float a1B = 1.0f / (1.0f + gBody * (gBody + kBody));
    const float a2B = gBody * a1B;
    const float a3B = gBody * a2B;

    const float excDecay = (excMode == 1) ? std::exp(-1.0f / (0.008f * sr))
                         : (excMode == 3) ? std::exp(-1.0f / (0.035f * sr))
                         : std::exp(-1.0f / (0.0035f * sr));
    const float ampDecay = std::exp(-1.0f / (0.12f * sr));

    for (int s = 0; s < n; ++s) {
        const float vOct   = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float trV    = ctx.inputConnected[1] ? ctx.inputs[1][s] : 0.0f;
        const float accV   = ctx.inputConnected[2] ? ctx.inputs[2][s] : 0.0f;
        const float dampCv = ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.1f : 0.0f;

        if (trig_.process(trV)) {
            excEnv_ = 1.0f;
            ampEnv_ = 1.0f;
            accent_ = 1.0f + std::clamp(accV * 0.12f, 0.0f, 1.2f);
        }

        const float tune = tuneSm_.step(getParam(0));
        const float damp = std::clamp(dampSm_.step(getParam(1)) + dampCv, 0.0f, 1.0f);
        const float hz = std::clamp(voltsToHz((tune - 0.5f) * 4.0f + vOct), 32.0f, 3800.0f);
        const float delaySamps = std::clamp(sr / hz, 4.0f, static_cast<float>(MAX_STR - 4));

        const int dInt = static_cast<int>(delaySamps);
        const float frac = delaySamps - static_cast<float>(dInt);
        const int r0 = (writeIdx_ - dInt + MAX_STR) & (MAX_STR - 1);
        const int r1 = (r0 - 1 + MAX_STR) & (MAX_STR - 1);
        const float delayed = buf_[r0] + frac * (buf_[r1] - buf_[r0]);

        // Pick-position comb notch (bridge <-> neck)
        const int pInt = std::max(1, static_cast<int>(delaySamps * pos));
        const int rp = (writeIdx_ - pInt + MAX_STR) & (MAX_STR - 1);
        const float picked = delayed - 0.45f * buf_[rp];

        // Exciter energy
        float exc = 0.0f;
        if (excMode == 2) {
            // Continuous bow friction when gate high or triggered
            const float bowGate = (trV >= GATE_RISE_V) ? 1.0f : excEnv_;
            const float friction = fastTanh((whiteNoise(rng_) * 0.12f + delayed * 1.4f) * (1.2f + bright * 2.0f));
            exc = bowGate * 0.16f * accent_ * (friction + 0.15f * whiteNoise(rng_));
        } else if (excEnv_ > 1e-4f) {
            const float nz = whiteNoise(rng_);
            if (excMode == 1) {
                // Warm mallet pulse (soft half-sine + dull thump)
                exc = excEnv_ * accent_ * (0.45f + 0.35f * nz);
            } else {
                exc = excEnv_ * accent_ * nz * (0.55f + 0.65f * bright);
            }
            excEnv_ *= excDecay;
        }

        // Lossy waveguide damping filter
        const float lpCoeff = std::clamp(0.08f + bright * 0.88f, 0.05f, 0.96f);
        dampLp_ += lpCoeff * (delayed - dampLp_);
        const float fb = 0.84f + damp * 0.156f;
        const float nextSample = fastTanh((dampLp_ * fb + exc) * 0.92f);
        buf_[writeIdx_] = nextSample;
        writeIdx_ = (writeIdx_ + 1) & (MAX_STR - 1);

        // Acoustic wood body resonator (SVF bandpass blend)
        const float v3 = picked - bodyIc2_;
        const float v1 = a1B * bodyIc1_ + a2B * v3;
        const float v2 = bodyIc2_ + a2B * bodyIc1_ + a3B * v3;
        bodyIc1_ = 2.0f * v1 - bodyIc1_;
        bodyIc2_ = 2.0f * v2 - bodyIc2_;
        const float outSig = (picked * (1.0f - body * 0.35f) + v1 * body * 1.15f) * 5.2f;

        ampEnv_ = std::max(ampEnv_ * ampDecay, std::min(1.0f, std::fabs(nextSample) * 1.8f));
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(outSig);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(ampEnv_ * 10.0f);
    }
}

// ============================================================================
// 54. ACID·3 — Squelchy Acid Bassline Voice (Slide + 18dB Diode + Env)
// ============================================================================
VoxAcid3::VoxAcid3(int32_t id)
    : Module(id, ModuleType::VOX_ACID, /*in*/4, /*out*/2, /*params*/7) {
    setParam(0, 0.25f); // TUNE (C3 bass!)
    setParam(1, 0.32f); // CUT
    setParam(2, 0.68f); // RESO
    setParam(3, 0.72f); // ENVMOD
    setParam(4, 0.38f); // DECAY
    setParam(5, 0.35f); // DRIVE
    setParam(6, 0.0f);  // WAVE (0=SAW, 1=SQR)
    reset(48000.0f);
}

void VoxAcid3::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    phase_ = 0.0f;
    slidedPitch_ = 0.0f;
    filtEnv_ = ampEnv_ = accBoost_ = 0.0f;
    std::memset(s_, 0, sizeof(s_));
    prevGate_ = false;
    cutSm_.reset(getParam(1));
    resSm_.reset(getParam(2));
}

void VoxAcid3::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const float baseOct = (getParam(0) - 0.5f) * 4.0f;
    const float envMod  = std::clamp(getParam(3), 0.0f, 1.0f);
    const float decayP  = std::clamp(getParam(4), 0.0f, 1.0f);
    const float drive   = 1.0f + std::clamp(getParam(5), 0.0f, 1.0f) * 4.5f;
    const bool isSquare = getParam(6) >= 0.5f;

    const float slideCoeff = 1.0f - std::exp(-1.0f / (0.055f * sr));
    const float ampAtk = 1.0f - std::exp(-1.0f / (0.002f * sr));
    const float ampRel = std::exp(-1.0f / (0.025f * sr));

    for (int s = 0; s < n; ++s) {
        const float vOct   = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float gateV  = ctx.inputConnected[1] ? ctx.inputs[1][s] : 0.0f;
        const float accV   = ctx.inputConnected[2] ? ctx.inputs[2][s] : 0.0f;
        const float slideV = ctx.inputConnected[3] ? ctx.inputs[3][s] : 0.0f;

        const bool gateHigh = gateV >= GATE_RISE_V;
        const bool accented = accV >= GATE_RISE_V;
        const bool sliding  = slideV >= GATE_RISE_V;

        if (gateHigh && !prevGate_) {
            filtEnv_ = 1.0f;
            accBoost_ = accented ? 1.0f : 0.0f;
        }
        prevGate_ = gateHigh;

        if (sliding) slidedPitch_ += slideCoeff * (vOct - slidedPitch_);
        else         slidedPitch_ = vOct;

        const float decSec = accented ? (0.05f + decayP * 0.18f) : (0.06f + decayP * 0.85f);
        filtEnv_ *= std::exp(-1.0f / (decSec * sr));
        if (gateHigh) ampEnv_ += ampAtk * (1.0f - ampEnv_);
        else          ampEnv_ *= ampRel;

        const float hz = std::clamp(voltsToHz(baseOct + slidedPitch_), 20.0f, 8000.0f);
        const float dt = hz * invSr;
        phase_ += dt;
        if (phase_ >= 1.0f) phase_ -= 1.0f;

        float osc = 2.0f * phase_ - 1.0f - polyBlep(phase_, dt);
        if (isSquare) {
            const float pw = 0.48f;
            float sq = (phase_ < pw ? 1.0f : -1.0f);
            sq += polyBlep(phase_, dt);
            float t2 = phase_ - pw; if (t2 < 0.0f) t2 += 1.0f;
            sq -= polyBlep(t2, dt);
            osc = sq * 0.88f;
        }

        // 18dB asymmetric acid diode ladder
        const float cutNorm = std::clamp(cutSm_.step(getParam(1)) + filtEnv_ * (envMod * 0.72f + accBoost_ * 0.25f), 0.0f, 1.0f);
        const float fc = std::clamp(45.0f * std::pow(2.0f, cutNorm * 8.2f), 35.0f, sr * 0.42f);
        const float g = std::min(0.85f, 1.0f - std::exp(-TWO_PI_F * fc * invSr));
        const float k = std::clamp(resSm_.step(getParam(2)) + accBoost_ * 0.12f, 0.0f, 0.99f) * 3.85f;

        float x = fastTanh(osc * (0.9f + accBoost_ * 0.35f) - k * (s_[2] - 0.14f * s_[3]));
        s_[0] += g * (fastTanh(x + 0.07f * x * x) - s_[0]);
        s_[1] += g * (s_[0] - s_[1]);
        s_[2] += g * (s_[1] - s_[2]);
        s_[3] += (g * 0.55f) * (s_[2] - s_[3]);

        const float outV = fastTanh(s_[2] * drive * (1.0f + accBoost_ * 0.35f)) * ampEnv_ * 5.2f;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(outV);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(filtEnv_ * 10.0f);
    }
}

// ============================================================================
// 55. BELL·2 — 2-Op Thru-Zero FM & West Coast Bell Voice
// ============================================================================
VoxBell2::VoxBell2(int32_t id)
    : Module(id, ModuleType::VOX_BELL, /*in*/4, /*out*/2, /*params*/7) {
    setParam(0, 0.50f); // TUNE (C4)
    setParam(1, 4.0f);  // RATIO (0..7: 0.5, 1, 1.5, 2, 2.76 BELL, 3, 4, 5.4 CLNG)
    setParam(2, 0.58f); // INDEX
    setParam(3, 0.36f); // IDECAY
    setParam(4, 0.55f); // ADECAY
    setParam(5, 0.20f); // FOLD
    setParam(6, 0.12f); // FDBK
    reset(48000.0f);
}

void VoxBell2::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    carPhase_ = modPhase_ = prevMod_ = 0.0f;
    idxEnv_ = ampEnv_ = 0.0f;
    trig_.reset();
    tuneSm_.reset(getParam(0));
    idxSm_.reset(getParam(2));
}

void VoxBell2::process(const ProcessContext& ctx) noexcept {
    static constexpr float RATIOS[8] = { 0.5f, 1.0f, 1.5f, 2.0f, 2.756f, 3.0f, 4.0f, 5.404f };
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const float ratio  = RATIOS[std::clamp(static_cast<int>(std::lround(getParam(1))), 0, 7)];
    const float iDec   = 0.015f * std::pow(2.0f, std::clamp(getParam(3), 0.0f, 1.0f) * 7.5f);
    const float aDec   = 0.030f * std::pow(2.0f, std::clamp(getParam(4), 0.0f, 1.0f) * 7.5f);
    const float foldP  = std::clamp(getParam(5), 0.0f, 1.0f);
    const float fdbk   = std::clamp(getParam(6), 0.0f, 1.0f) * 1.4f;
    const float iMul   = std::exp(-1.0f / (iDec * sr));
    const float aMul   = std::exp(-1.0f / (aDec * sr));

    for (int s = 0; s < n; ++s) {
        const float vOct  = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float trV   = ctx.inputConnected[1] ? ctx.inputs[1][s] : 0.0f;
        const float idxCv = ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.1f : 0.0f;
        const float fldCv = ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.1f : 0.0f;

        if (trig_.process(trV)) {
            idxEnv_ = 1.0f;
            ampEnv_ = 1.0f;
        }
        idxEnv_ *= iMul;
        ampEnv_ *= aMul;

        const float tune = tuneSm_.step(getParam(0));
        const float hz = std::clamp(voltsToHz((tune - 0.5f) * 4.0f + vOct), 20.0f, 12000.0f);

        modPhase_ += hz * ratio * invSr;
        if (modPhase_ >= 1.0f) modPhase_ -= std::floor(modPhase_);
        const float modSig = std::sin(TWO_PI_F * modPhase_ + fdbk * prevMod_);
        prevMod_ = modSig;

        const float idx = std::clamp(idxSm_.step(getParam(2)) + idxCv, 0.0f, 1.5f) * idxEnv_ * 5.5f;
        // Thru-zero FM carrier increment
        const float dtCar = (hz * invSr) * (1.0f + modSig * idx);
        carPhase_ += dtCar;
        carPhase_ -= std::floor(carPhase_);
        float sig = std::sin(TWO_PI_F * carPhase_);

        const float fld = std::clamp(foldP + fldCv, 0.0f, 1.0f);
        if (fld > 0.01f) {
            sig = std::sin(sig * (1.0f + fld * 4.2f) * (PI_F * 0.5f));
        }

        const float vactEnv = ampEnv_ * (0.4f + 0.6f * ampEnv_); // smooth organic vactrol tail
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(sig * vactEnv * 5.0f);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(vactEnv * 10.0f);
    }
}

// ============================================================================
// 56. DRON·3 — Paraphonic 4-Osc Chord / Drone Swarm Voice
// ============================================================================
VoxDrone3::VoxDrone3(int32_t id)
    : Module(id, ModuleType::VOX_DRON, /*in*/4, /*out*/2, /*params*/6) {
    setParam(0, 0.35f); // TUNE
    setParam(1, 4.0f);  // CHORD (0=OCT, 1=5TH, 2=MIN, 3=MAJ, 4=MIN7, 5=MAJ9, 6=SUS4, 7=CLUST)
    setParam(2, 0.28f); // DETUNE
    setParam(3, 0.55f); // CUT
    setParam(4, 0.35f); // DRIFT
    setParam(5, 0.52f); // CHORUS
    reset(48000.0f);
}

void VoxDrone3::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    std::memset(phases_, 0, sizeof(phases_));
    for (int i = 0; i < 4; ++i) driftPhases_[i] = i * 0.27f;
    lpL_ = lpR_ = 0.0f;
    gateEnv_ = 1.0f;
    std::memset(chorusL_, 0, sizeof(chorusL_));
    std::memset(chorusR_, 0, sizeof(chorusR_));
    chorusIdx_ = 0;
    chorusPhase_ = 0.0f;
    tuneSm_.reset(getParam(0));
    cutSm_.reset(getParam(3));
}

void VoxDrone3::process(const ProcessContext& ctx) noexcept {
    static constexpr float CHORDS[8][4] = {
        { 0.0f, 12.0f, -12.0f, 24.0f }, // OCT
        { 0.0f,  7.0f,  12.0f, 19.0f }, // 5TH
        { 0.0f,  3.0f,   7.0f, 12.0f }, // MIN
        { 0.0f,  4.0f,   7.0f, 12.0f }, // MAJ
        { 0.0f,  3.0f,   7.0f, 10.0f }, // MIN7
        { 0.0f,  4.0f,  11.0f, 14.0f }, // MAJ9
        { 0.0f,  5.0f,   7.0f, 12.0f }, // SUS4
        { 0.0f,  2.0f,   5.0f,  9.0f }, // CLUST
    };
    const int n = ctx.blockSize;
    const float invSr = ctx.invSampleRate;
    const float detune = std::clamp(getParam(2), 0.0f, 1.0f);
    const float drift  = std::clamp(getParam(4), 0.0f, 1.0f);
    const float chorus = std::clamp(getParam(5), 0.0f, 1.0f);
    const float baseChord = std::clamp(getParam(1), 0.0f, 7.0f);
    const float gateSlew = 1.0f - std::exp(-1.0f / (0.015f * ctx.sampleRate));

    for (int s = 0; s < n; ++s) {
        const float vOct   = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float crdCv  = ctx.inputConnected[1] ? ctx.inputs[1][s] * 0.7f : 0.0f;
        const float cutCv  = ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.08f : 0.0f;
        const float tgtGate = ctx.inputConnected[3] ? (ctx.inputs[3][s] >= GATE_RISE_V ? 1.0f : 0.0f) : 1.0f;
        gateEnv_ += gateSlew * (tgtGate - gateEnv_);

        const int chordIdx = std::clamp(static_cast<int>(std::lround(baseChord + crdCv)), 0, 7);
        const float rootOct = (tuneSm_.step(getParam(0)) - 0.5f) * 4.0f + vOct;

        float sumL = 0.0f, sumR = 0.0f;
        for (int v = 0; v < 4; ++v) {
            driftPhases_[v] += (0.11f + v * 0.07f) * (0.4f + drift * 2.5f) * invSr;
            if (driftPhases_[v] >= 1.0f) driftPhases_[v] -= 1.0f;
            const float dSemis = (static_cast<float>(v) - 1.5f) * detune * 0.28f
                               + std::sin(TWO_PI_F * driftPhases_[v]) * drift * 0.14f;
            const float hz = std::clamp(voltsToHz(rootOct + (CHORDS[chordIdx][v] + dSemis) / 12.0f), 20.0f, 10000.0f);
            const float dt = hz * invSr;
            phases_[v] += dt;
            if (phases_[v] >= 1.0f) phases_[v] -= 1.0f;
            const float saw = 2.0f * phases_[v] - 1.0f - polyBlep(phases_[v], dt);
            const float pan = (v == 0 || v == 2) ? 0.35f : 0.65f;
            sumL += saw * (1.0f - pan) * 0.42f;
            sumR += saw * pan * 0.42f;
        }

        const float cut = std::clamp(cutSm_.step(getParam(3)) + cutCv, 0.02f, 1.0f);
        const float fc = std::clamp(80.0f * std::pow(2.0f, cut * 7.5f), 60.0f, ctx.sampleRate * 0.42f);
        const float g = 1.0f - std::exp(-TWO_PI_F * fc * invSr);
        lpL_ += g * (sumL - lpL_);
        lpR_ += g * (sumR - lpR_);

        // Lush quadrature stereo chorus
        chorusL_[chorusIdx_] = lpL_;
        chorusR_[chorusIdx_] = lpR_;
        chorusPhase_ += 0.42f * invSr;
        if (chorusPhase_ >= 1.0f) chorusPhase_ -= 1.0f;
        const float dL = 220.0f + 130.0f * std::sin(TWO_PI_F * chorusPhase_);
        const float dR = 220.0f + 130.0f * std::cos(TWO_PI_F * chorusPhase_);
        const int iL = (chorusIdx_ - static_cast<int>(dL) + CHORUS_LEN) & (CHORUS_LEN - 1);
        const int iR = (chorusIdx_ - static_cast<int>(dR) + CHORUS_LEN) & (CHORUS_LEN - 1);
        chorusIdx_ = (chorusIdx_ + 1) & (CHORUS_LEN - 1);

        const float outL = fastTanh((lpL_ + chorus * 0.55f * chorusR_[iL]) * 1.15f) * gateEnv_ * 4.8f;
        const float outR = fastTanh((lpR_ + chorus * 0.55f * chorusL_[iR]) * 1.15f) * gateEnv_ * 4.8f;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(outL);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(outR);
    }
}

// ============================================================================
// 57. FORM·1 — Vocal Formant & Phase-Distortion Voice
// ============================================================================
VoxFormant1::VoxFormant1(int32_t id)
    : Module(id, ModuleType::VOX_FORM, /*in*/4, /*out*/2, /*params*/6) {
    setParam(0, 0.42f); // TUNE
    setParam(1, 0.25f); // VOWEL (0=A .. 0.25=E .. 0.5=I .. 0.75=O .. 1.0=U)
    setParam(2, 0.50f); // SHIFT (bass <-> soprano formant shift)
    setParam(3, 0.65f); // RESO (vowel focus)
    setParam(4, 0.14f); // BREATH
    setParam(5, 0.55f); // DECAY
    reset(48000.0f);
}

void VoxFormant1::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    phase_ = 0.0f;
    env_ = 0.0f;
    std::memset(fIc1_, 0, sizeof(fIc1_));
    std::memset(fIc2_, 0, sizeof(fIc2_));
    prevGate_ = false;
    tuneSm_.reset(getParam(0));
    vowelSm_.reset(getParam(1));
}

void VoxFormant1::process(const ProcessContext& ctx) noexcept {
    // Classic 5-vowel (A, E, I, O, U) formant tables (Hz): F1, F2, F3
    static constexpr float VOWEL_F[5][3] = {
        { 730.0f, 1090.0f, 2440.0f }, // A
        { 530.0f, 1840.0f, 2480.0f }, // E
        { 270.0f, 2290.0f, 3010.0f }, // I
        { 570.0f,  840.0f, 2410.0f }, // O
        { 300.0f,  870.0f, 2240.0f }, // U
    };
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const float shiftP = std::clamp(getParam(2), 0.0f, 1.0f);
    const float resoP  = std::clamp(getParam(3), 0.0f, 1.0f);
    const float breath = std::clamp(getParam(4), 0.0f, 1.0f);
    const float decSec = 0.04f + std::clamp(getParam(5), 0.0f, 1.0f) * 1.4f;
    const float decMul = std::exp(-1.0f / (decSec * sr));
    const float atkCoeff = 1.0f - std::exp(-1.0f / (0.008f * sr));
    const float kQ = std::clamp(0.32f - resoP * 0.25f, 0.055f, 0.4f);

    for (int s = 0; s < n; ++s) {
        const float vOct   = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float gateV  = ctx.inputConnected[1] ? ctx.inputs[1][s] : 0.0f;
        const float vwlCv  = ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.1f : 0.0f;
        const float shfCv  = ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.1f : 0.0f;

        const bool gateHigh = ctx.inputConnected[1] ? (gateV >= GATE_RISE_V) : true;
        if (gateHigh) env_ += atkCoeff * (1.0f - env_);
        else          env_ *= decMul;
        prevGate_ = gateHigh;

        const float hz = std::clamp(voltsToHz((tuneSm_.step(getParam(0)) - 0.5f) * 4.0f + vOct), 30.0f, 4000.0f);
        phase_ += hz * invSr;
        if (phase_ >= 1.0f) phase_ -= 1.0f;

        // Phase-distorted glottal pulse source + whisper breath noise
        const float d = 0.22f;
        const float pd = (phase_ < d) ? (0.5f * phase_ / d) : (0.5f + 0.5f * (phase_ - d) / (1.0f - d));
        const float glottal = -std::cos(TWO_PI_F * pd) + breath * 0.55f * whiteNoise(rng_);

        const float vPos = std::clamp(vowelSm_.step(getParam(1)) + vwlCv, 0.0f, 1.0f) * 4.0f;
        const int i0 = std::clamp(static_cast<int>(vPos), 0, 3);
        const float fr = vPos - static_cast<float>(i0);
        const float shiftMul = std::pow(2.0f, (std::clamp(shiftP + shfCv, 0.0f, 1.0f) - 0.5f) * 1.4f);

        float formantSum = 0.0f;
        static constexpr float BAND_GAIN[3] = { 1.0f, 0.65f, 0.38f };
        for (int b = 0; b < 3; ++b) {
            const float fHz = (VOWEL_F[i0][b] + fr * (VOWEL_F[i0 + 1][b] - VOWEL_F[i0][b])) * shiftMul;
            const float g = std::tan(PI_F * std::clamp(fHz, 90.0f, sr * 0.42f) * invSr);
            const float a1 = 1.0f / (1.0f + g * (g + kQ));
            const float a2 = g * a1;
            const float a3 = g * a2;
            const float v3 = glottal - fIc2_[b];
            const float v1 = a1 * fIc1_[b] + a2 * v3;
            const float v2 = fIc2_[b] + a2 * fIc1_[b] + a3 * v3;
            fIc1_[b] = 2.0f * v1 - fIc1_[b];
            fIc2_[b] = 2.0f * v2 - fIc2_[b];
            formantSum += v1 * BAND_GAIN[b];
        }

        const float outV = fastTanh(formantSum * 1.45f) * env_ * 5.0f;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(outV);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(env_ * 10.0f);
    }
}

// ============================================================================
// 58. CHIP·4 — Lo-Fi Game-Chip & Hardware Fast-Arp Voice
// ============================================================================
VoxChip4::VoxChip4(int32_t id)
    : Module(id, ModuleType::VOX_CHIP, /*in*/4, /*out*/2, /*params*/6) {
    setParam(0, 0.50f); // TUNE (C4)
    setParam(1, 1.0f);  // WAVE (0=12.5%, 1=25%, 2=50%, 3=4-BIT TRI)
    setParam(2, 1.0f);  // ARP (0=OFF, 1=MIN, 2=MAJ, 3=OCT, 4=5TH, 5=DIM)
    setParam(3, 0.55f); // ARPSPD (15..60 Hz classic tracker speed!)
    setParam(4, 0.18f); // VIB
    setParam(5, 0.48f); // DECAY
    reset(48000.0f);
}

void VoxChip4::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    phase_ = vibPhase_ = arpPhase_ = 0.0f;
    arpStep_ = 0;
    env_ = 0.0f;
    prevGate_ = false;
    tuneSm_.reset(getParam(0));
}

void VoxChip4::process(const ProcessContext& ctx) noexcept {
    static constexpr int ARPS[6][3] = {
        { 0, 0,  0 }, // OFF
        { 0, 3,  7 }, // MIN
        { 0, 4,  7 }, // MAJ
        { 0, 12, 0 }, // OCT
        { 0, 7, 12 }, // 5TH
        { 0, 3,  6 }, // DIM
    };
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const int waveMode = std::clamp(static_cast<int>(std::lround(getParam(1))), 0, 3);
    const int baseArp  = std::clamp(static_cast<int>(std::lround(getParam(2))), 0, 5);
    const float arpHz  = 12.0f + std::clamp(getParam(3), 0.0f, 1.0f) * 52.0f;
    const float vibAmt = std::clamp(getParam(4), 0.0f, 1.0f) * 0.45f;
    const float decSec = 0.03f + std::clamp(getParam(5), 0.0f, 1.0f) * 1.1f;
    const float decMul = std::exp(-1.0f / (decSec * sr));

    for (int s = 0; s < n; ++s) {
        const float vOct  = ctx.inputConnected[0] ? ctx.inputs[0][s] : 0.0f;
        const float gateV = ctx.inputConnected[1] ? ctx.inputs[1][s] : 0.0f;
        const float arpCv = ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.6f : 0.0f;
        const float pwCv  = ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.06f : 0.0f;

        const bool gateHigh = gateV >= GATE_RISE_V;
        if (gateHigh && !prevGate_) {
            env_ = 1.0f;
            arpStep_ = 0;
            arpPhase_ = 0.0f;
        }
        prevGate_ = gateHigh;
        env_ *= decMul;
        if (gateHigh && env_ < 0.25f) env_ = 0.25f;

        arpPhase_ += arpHz * invSr;
        if (arpPhase_ >= 1.0f) {
            arpPhase_ -= 1.0f;
            arpStep_ = (arpStep_ + 1) % 3;
        }
        vibPhase_ += 6.2f * invSr;
        if (vibPhase_ >= 1.0f) vibPhase_ -= 1.0f;

        const int arpMode = std::clamp(static_cast<int>(std::lround(static_cast<float>(baseArp) + arpCv)), 0, 5);
        const float semis = static_cast<float>(ARPS[arpMode][arpStep_]) + std::sin(TWO_PI_F * vibPhase_) * vibAmt;
        const float hz = std::clamp(voltsToHz((tuneSm_.step(getParam(0)) - 0.5f) * 4.0f + vOct + semis / 12.0f), 28.0f, 12000.0f);
        const float dt = hz * invSr;
        phase_ += dt;
        if (phase_ >= 1.0f) phase_ -= 1.0f;

        float sig = 0.0f;
        if (waveMode == 3) {
            // 4-bit stepped NES/GB triangle (16 discrete steps!)
            const int idx = static_cast<int>(phase_ * 32.0f) & 31;
            const int step = (idx < 16) ? idx : (31 - idx);
            sig = (static_cast<float>(step) / 7.5f) - 1.0f;
        } else {
            const float basePw = (waveMode == 0) ? 0.125f : (waveMode == 1) ? 0.25f : 0.50f;
            const float pw = std::clamp(basePw + pwCv, 0.06f, 0.94f);
            sig = (phase_ < pw) ? 1.0f : -1.0f;
            sig += polyBlep(phase_, dt);
            float t2 = phase_ - pw; if (t2 < 0.0f) t2 += 1.0f;
            sig -= polyBlep(t2, dt);
        }

        // Quantize envelope lightly like a 4-bit hardware DAC envelope
        const float qEnv = std::floor(env_ * 15.0f + 0.5f) / 15.0f;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(sig * qEnv * 4.8f);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(qEnv * 10.0f);
    }
}

// ============================================================================
// 59. POP·K — Vintage Compu-Box Woody Kick, Bongo & Clave (CR-78 inspired)
// ============================================================================
DrmPopKick::DrmPopKick(int32_t id)
    : Module(id, ModuleType::DRM_POPK, /*in*/4, /*out*/3, /*params*/6) {
    setParam(0, 0.42f); // K.TUN (woody kick ~52 Hz)
    setParam(1, 0.50f); // K.DEC
    setParam(2, 0.52f); // B.TUN (analog bongo ~210 Hz)
    setParam(3, 0.42f); // B.DEC
    setParam(4, 0.58f); // CLAVE pitch (~1.8 kHz wood knock)
    setParam(5, 0.55f); // PUNCH
    reset(48000.0f);
}

void DrmPopKick::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    kTrig_.reset(); bTrig_.reset(); cTrig_.reset();
    kPhase_ = kEnv_ = kPitchEnv_ = 0.0f;
    bPhase_ = bEnv_ = bPitchEnv_ = 0.0f;
    cIc1_ = cIc2_ = cEnv_ = 0.0f;
}

void DrmPopKick::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const float kBaseHz = 36.0f + std::clamp(getParam(0), 0.0f, 1.0f) * 58.0f;
    const float kDecMul = std::exp(-1.0f / ((0.06f + std::clamp(getParam(1), 0.0f, 1.0f) * 0.55f) * sr));
    const float kPchMul = std::exp(-1.0f / (0.018f * sr));
    const float bBaseHz = 130.0f + std::clamp(getParam(2), 0.0f, 1.0f) * 280.0f;
    const float bDecMul = std::exp(-1.0f / ((0.035f + std::clamp(getParam(3), 0.0f, 1.0f) * 0.28f) * sr));
    const float bPchMul = std::exp(-1.0f / (0.012f * sr));
    const float clvHz   = 1100.0f + std::clamp(getParam(4), 0.0f, 1.0f) * 1800.0f;
    const float punch   = 1.0f + std::clamp(getParam(5), 0.0f, 1.0f) * 1.4f;

    const float gC = std::tan(PI_F * std::clamp(clvHz, 600.0f, sr * 0.35f) * invSr);
    const float kC = 0.055f;
    const float a1C = 1.0f / (1.0f + gC * (gC + kC));
    const float a2C = gC * a1C;
    const float a3C = gC * a2C;

    for (int s = 0; s < n; ++s) {
        const float tunMul = ctx.inputConnected[3] ? std::pow(2.0f, std::clamp(ctx.inputs[3][s], -2.0f, 2.0f)) : 1.0f;
        if (ctx.inputConnected[0] && kTrig_.process(ctx.inputs[0][s])) {
            kEnv_ = 1.0f; kPitchEnv_ = 1.0f; kPhase_ = 0.0f;
        }
        if (ctx.inputConnected[1] && bTrig_.process(ctx.inputs[1][s])) {
            bEnv_ = 1.0f; bPitchEnv_ = 1.0f; bPhase_ = 0.0f;
        }
        float cExc = 0.0f;
        if (ctx.inputConnected[2] && cTrig_.process(ctx.inputs[2][s])) {
            cExc = 2.6f;
            cEnv_ = 1.0f;
        }

        // Woody bridged-T kick
        const float kHz = (kBaseHz * tunMul) * (1.0f + kPitchEnv_ * 1.65f);
        kPhase_ += kHz * invSr;
        if (kPhase_ >= 1.0f) kPhase_ -= 1.0f;
        const float kSig = fastTanh((std::sin(TWO_PI_F * kPhase_) + 0.18f * kPitchEnv_ * std::sin(TWO_PI_F * 2.0f * kPhase_)) * punch) * kEnv_;
        kEnv_ *= kDecMul;
        kPitchEnv_ *= kPchMul;

        // Hollow analog bongo/conga
        const float bHz = (bBaseHz * tunMul) * (1.0f + bPitchEnv_ * 0.55f);
        bPhase_ += bHz * invSr;
        if (bPhase_ >= 1.0f) bPhase_ -= 1.0f;
        const float bSig = fastTanh(std::sin(TWO_PI_F * bPhase_) * 1.25f) * bEnv_ * 0.85f;
        bEnv_ *= bDecMul;
        bPitchEnv_ *= bPchMul;

        // Resonant damped wood clave
        const float v3 = cExc - cIc2_;
        const float v1 = a1C * cIc1_ + a2C * v3;
        const float v2 = cIc2_ + a2C * cIc1_ + a3C * v3;
        cIc1_ = 2.0f * v1 - cIc1_;
        cIc2_ = 2.0f * v2 - cIc2_;
        cEnv_ *= 0.996f;
        const float cSig = fastTanh(v1 * 1.6f) * 0.72f;

        const float prc = bSig + cSig;
        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(fastTanh((kSig + prc) * 0.92f) * 5.2f);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(kSig * 5.2f);
        if (ctx.outputs[2]) ctx.outputs[2][s] = sanitizeVolt(prc * 5.0f);
    }
}

// ============================================================================
// 60. MTL·78 — Compu-Box Metallic Hat, Tambourine & Guiro Scraper
// ============================================================================
DrmMetal78::DrmMetal78(int32_t id)
    : Module(id, ModuleType::DRM_MTL78, /*in*/4, /*out*/3, /*params*/6) {
    setParam(0, 0.50f); // METAL pitch spread
    setParam(1, 0.34f); // H.DEC (hat decay)
    setParam(2, 0.48f); // TAMB (tambourine shimmer)
    setParam(3, 0.55f); // G.SPD (guiro ridge scrape rate)
    setParam(4, 0.52f); // G.LEN (guiro scrape length)
    setParam(5, 0.62f); // TONE
    reset(48000.0f);
}

void DrmMetal78::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    hTrig_.reset(); tTrig_.reset(); gTrig_.reset();
    std::memset(oscPhases_, 0, sizeof(oscPhases_));
    hEnv_ = tEnv_ = tDelay_ = gEnv_ = gScrapePhase_ = 0.0f;
    hpState_ = bpIc1_ = bpIc2_ = gIc1_ = gIc2_ = 0.0f;
}

void DrmMetal78::process(const ProcessContext& ctx) noexcept {
    static constexpr float METAL_HZ[6] = { 311.0f, 463.0f, 619.0f, 839.0f, 1187.0f, 1699.0f };
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const float metalMul = 0.55f + std::clamp(getParam(0), 0.0f, 1.0f) * 1.15f;
    const float hDecBase = std::clamp(getParam(1), 0.0f, 1.0f);
    const float tambAmt  = std::clamp(getParam(2), 0.0f, 1.0f);
    const float gRateHz  = 18.0f + std::clamp(getParam(3), 0.0f, 1.0f) * 65.0f;
    const float gDecMul  = std::exp(-1.0f / ((0.06f + std::clamp(getParam(4), 0.0f, 1.0f) * 0.42f) * sr));
    const float tone     = std::clamp(getParam(5), 0.0f, 1.0f);

    const float bpFc = 3200.0f + tone * 5200.0f;
    const float gB = std::tan(PI_F * std::clamp(bpFc, 1200.0f, sr * 0.40f) * invSr);
    const float kB = 0.35f;
    const float a1B = 1.0f / (1.0f + gB * (gB + kB));
    const float a2B = gB * a1B;
    const float a3B = gB * a2B;

    const float gG = std::tan(PI_F * std::clamp(1350.0f + tone * 1400.0f, 700.0f, sr * 0.35f) * invSr);
    const float kG = 0.16f;
    const float a1G = 1.0f / (1.0f + gG * (gG + kG));
    const float a2G = gG * a1G;
    const float a3G = gG * a2G;

    for (int s = 0; s < n; ++s) {
        const float decCv = ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.08f : 0.0f;
        if (ctx.inputConnected[0] && hTrig_.process(ctx.inputs[0][s])) hEnv_ = 1.0f;
        if (ctx.inputConnected[1] && tTrig_.process(ctx.inputs[1][s])) { tEnv_ = 1.0f; tDelay_ = 0.042f * sr; }
        if (ctx.inputConnected[2] && gTrig_.process(ctx.inputs[2][s])) { gEnv_ = 1.0f; gScrapePhase_ = 0.0f; }

        // Authentic 6-oscillator Schmitt-trigger square metallic network!
        float metal = 0.0f;
        for (int i = 0; i < 6; ++i) {
            oscPhases_[i] += METAL_HZ[i] * metalMul * invSr;
            if (oscPhases_[i] >= 1.0f) oscPhases_[i] -= 1.0f;
            metal += (oscPhases_[i] < 0.5f) ? (1.0f / 6.0f) : (-1.0f / 6.0f);
        }
        const float nz = whiteNoise(rng_);
        const float rawMtl = metal * 0.72f + nz * 0.35f;

        // Highpass + resonant metallic bandpass
        hpState_ += 0.35f * (rawMtl - hpState_);
        const float hp = rawMtl - hpState_;
        const float v3B = hp - bpIc2_;
        const float v1B = a1B * bpIc1_ + a2B * v3B;
        const float v2B = bpIc2_ + a2B * bpIc1_ + a3B * v3B;
        bpIc1_ = 2.0f * v1B - bpIc1_;
        bpIc2_ = 2.0f * v2B - bpIc2_;

        const float hDecSec = 0.015f + std::clamp(hDecBase + decCv, 0.0f, 1.0f) * 0.45f;
        hEnv_ *= std::exp(-1.0f / (hDecSec * sr));

        // Double-shake tambourine / maraca
        if (tDelay_ > 0.0f) {
            tDelay_ -= 1.0f;
            if (tDelay_ <= 0.0f) tEnv_ = std::max(tEnv_, 0.85f);
        }
        tEnv_ *= std::exp(-1.0f / ((0.035f + tambAmt * 0.14f) * sr));
        const float hatTamb = (v1B * hEnv_ * 1.45f) + ((v1B * 0.65f + nz * 0.45f) * tEnv_ * (0.65f + tambAmt * 0.85f));

        // Ratcheted CR-78 Guiro Scraper!
        gScrapePhase_ += gRateHz * (0.65f + 0.55f * gEnv_) * invSr;
        if (gScrapePhase_ >= 1.0f) gScrapePhase_ -= 1.0f;
        const float ridgePulse = (gScrapePhase_ < 0.28f) ? (1.0f - gScrapePhase_ / 0.28f) : 0.0f;
        const float gExc = ridgePulse * gEnv_ * (0.75f + 0.45f * nz);
        const float v3G = gExc - gIc2_;
        const float v1G = a1G * gIc1_ + a2G * v3G;
        const float v2G = gIc2_ + a2G * gIc1_ + a3G * v3G;
        gIc1_ = 2.0f * v1G - gIc1_;
        gIc2_ = 2.0f * v2G - gIc2_;
        gEnv_ *= gDecMul;
        const float guiro = fastTanh(v1G * 2.2f);

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(fastTanh((hatTamb + guiro) * 0.9f) * 5.0f);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(fastTanh(hatTamb) * 5.0f);
        if (ctx.outputs[2]) ctx.outputs[2][s] = sanitizeVolt(guiro * 5.0f);
    }
}

// ============================================================================
// 61. MINI·P — Pop-Box Lounge Percussion (MiniPops-7 inspired)
// ============================================================================
DrmMiniPop::DrmMiniPop(int32_t id)
    : Module(id, ModuleType::DRM_MINIP, /*in*/4, /*out*/2, /*params*/6) {
    setParam(0, 0.50f); // TUNE
    setParam(1, 0.58f); // SNARE brush/snap
    setParam(2, 0.65f); // QUIJ (quijada jawbone rattle)
    setParam(3, 0.52f); // BRUSH (cymbal air)
    setParam(4, 0.48f); // DECAY
    setParam(5, 0.38f); // AGE (studio clean <-> dusty 1966 organ box)
    reset(48000.0f);
}

void DrmMiniPop::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    bdTrig_.reset(); sdTrig_.reset(); qujTrig_.reset(); cymTrig_.reset();
    bdPhase_ = bdEnv_ = sdBodyPhase_ = sdEnv_ = 0.0f;
    qujPhase_ = qujVibPhase_ = qujEnv_ = cymEnv_ = 0.0f;
    bpIc1_ = bpIc2_ = ageLp_ = 0.0f;
}

void DrmMiniPop::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const float tunMul = 0.65f + std::clamp(getParam(0), 0.0f, 1.0f) * 0.9f;
    const float snareP = std::clamp(getParam(1), 0.0f, 1.0f);
    const float quijP  = std::clamp(getParam(2), 0.0f, 1.0f);
    const float brushP = std::clamp(getParam(3), 0.0f, 1.0f);
    const float decScale = 0.55f + std::clamp(getParam(4), 0.0f, 1.0f) * 1.45f;
    const float age    = std::clamp(getParam(5), 0.0f, 1.0f);

    const float gB = std::tan(PI_F * std::clamp(2200.0f + brushP * 3800.0f, 1000.0f, sr * 0.40f) * invSr);
    const float kB = 0.42f;
    const float a1B = 1.0f / (1.0f + gB * (gB + kB));
    const float a2B = gB * a1B;
    const float a3B = gB * a2B;
    const float ageCoeff = std::clamp(1.0f - age * 0.78f, 0.14f, 1.0f);

    for (int s = 0; s < n; ++s) {
        if (ctx.inputConnected[0] && bdTrig_.process(ctx.inputs[0][s]))  { bdEnv_ = 1.0f; bdPhase_ = 0.0f; }
        if (ctx.inputConnected[1] && sdTrig_.process(ctx.inputs[1][s]))  { sdEnv_ = 1.0f; sdBodyPhase_ = 0.0f; }
        if (ctx.inputConnected[2] && qujTrig_.process(ctx.inputs[2][s])) { qujEnv_ = 1.0f; qujPhase_ = 0.0f; qujVibPhase_ = 0.0f; }
        if (ctx.inputConnected[3] && cymTrig_.process(ctx.inputs[3][s])) { cymEnv_ = 1.0f; }

        // Soft thumpy MiniPops bass drum
        bdPhase_ += (64.0f * tunMul) * (1.0f + bdEnv_ * 0.65f) * invSr;
        if (bdPhase_ >= 1.0f) bdPhase_ -= 1.0f;
        const float bd = std::sin(TWO_PI_F * bdPhase_) * bdEnv_ * 0.95f;
        bdEnv_ *= std::exp(-1.0f / (0.11f * decScale * sr));

        // Filtered brush noise shared by snare & cymbal
        const float nz = whiteNoise(rng_);
        const float v3 = nz - bpIc2_;
        const float v1 = a1B * bpIc1_ + a2B * v3;
        const float v2 = bpIc2_ + a2B * bpIc1_ + a3B * v3;
        bpIc1_ = 2.0f * v1 - bpIc1_;
        bpIc2_ = 2.0f * v2 - bpIc2_;

        // Papery brushed snare
        sdBodyPhase_ += (195.0f * tunMul) * invSr;
        if (sdBodyPhase_ >= 1.0f) sdBodyPhase_ -= 1.0f;
        const float sd = (std::sin(TWO_PI_F * sdBodyPhase_) * 0.35f + v1 * (0.75f + snareP * 0.9f)) * sdEnv_;
        sdEnv_ *= std::exp(-1.0f / (0.085f * decScale * sr));

        // Quirky vibrating Quijada / jawbone rattle!
        qujVibPhase_ += (28.0f + quijP * 26.0f) * invSr;
        if (qujVibPhase_ >= 1.0f) qujVibPhase_ -= 1.0f;
        const float rattle = 0.5f + 0.5f * std::sin(TWO_PI_F * qujVibPhase_);
        qujPhase_ += (760.0f * tunMul) * (1.0f + 0.14f * quijP * std::sin(TWO_PI_F * qujVibPhase_)) * invSr;
        if (qujPhase_ >= 1.0f) qujPhase_ -= 1.0f;
        const float quj = std::sin(TWO_PI_F * qujPhase_) * (0.45f + 0.55f * rattle) * qujEnv_ * 0.85f;
        qujEnv_ *= std::exp(-1.0f / (0.22f * decScale * sr));

        // Airy brushed cymbal
        const float cym = (v1 * 0.7f + (nz - v2) * 0.45f) * cymEnv_ * (0.55f + brushP * 0.65f);
        cymEnv_ *= std::exp(-1.0f / (0.28f * decScale * sr));

        float mix = bd + sd + quj + cym;
        ageLp_ += ageCoeff * (mix - ageLp_);
        const float aged = fastTanh(ageLp_ * (1.0f + age * 0.75f));

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(aged * 5.0f);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(fastTanh((quj + cym) * 1.15f) * 5.0f);
    }
}

// ============================================================================
// 62. ZAP·1 — Disco Syndrum Analog Pitch-Sweep Drum
// ============================================================================
DrmZapSyndrum::DrmZapSyndrum(int32_t id)
    : Module(id, ModuleType::DRM_ZAP, /*in*/4, /*out*/2, /*params*/6) {
    setParam(0, 0.42f); // PITCH
    setParam(1, 0.72f); // SWEEP (0.5 = zero; >0.5 down-sweep pew, <0.5 up-sweep!)
    setParam(2, 0.40f); // STIME (sweep speed)
    setParam(3, 0.48f); // DECAY
    setParam(4, 0.25f); // SNAP (click/noise transient)
    setParam(5, 0.0f);  // CURVE (0=EXP, 1=LIN, 2=BOUNCE)
    reset(48000.0f);
}

void DrmZapSyndrum::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    trig_.reset();
    phase_ = ampEnv_ = swpEnv_ = snapEnv_ = bouncePhase_ = 0.0f;
}

void DrmZapSyndrum::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const float baseOct = (std::clamp(getParam(0), 0.0f, 1.0f) - 0.5f) * 4.0f;
    const float swpBase = (std::clamp(getParam(1), 0.0f, 1.0f) - 0.5f) * 6.0f; // ±3 octaves!
    const float swpSec  = 0.015f + std::clamp(getParam(2), 0.0f, 1.0f) * 0.55f;
    const float decBase = std::clamp(getParam(3), 0.0f, 1.0f);
    const float snapAmt = std::clamp(getParam(4), 0.0f, 1.0f);
    const int curveMode = std::clamp(static_cast<int>(std::lround(getParam(5))), 0, 2);

    const float swpMul  = std::exp(-1.0f / (swpSec * sr));
    const float swpLin  = 1.0f / (swpSec * sr);
    const float snapMul = std::exp(-1.0f / (0.006f * sr));

    for (int s = 0; s < n; ++s) {
        const float vOct  = ctx.inputConnected[1] ? ctx.inputs[1][s] : 0.0f;
        const float swpCv = ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.4f : 0.0f;
        const float decCv = ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.08f : 0.0f;

        if (ctx.inputConnected[0] && trig_.process(ctx.inputs[0][s])) {
            ampEnv_ = 1.0f;
            swpEnv_ = 1.0f;
            snapEnv_ = 1.0f;
            bouncePhase_ = 0.0f;
        }

        if (curveMode == 1) swpEnv_ = std::max(0.0f, swpEnv_ - swpLin);
        else                swpEnv_ *= swpMul;

        float swpShape = swpEnv_;
        if (curveMode == 2) {
            bouncePhase_ += (12.0f / (0.15f + swpSec)) * invSr;
            swpShape = swpEnv_ * (0.55f + 0.45f * std::cos(TWO_PI_F * bouncePhase_));
        }

        const float decSec = 0.04f + std::clamp(decBase + decCv, 0.0f, 1.0f) * 1.1f;
        ampEnv_ *= std::exp(-1.0f / (decSec * sr));
        snapEnv_ *= snapMul;

        const float hz = std::clamp(voltsToHz(baseOct + vOct + (swpBase + swpCv) * swpShape), 24.0f, 11000.0f);
        phase_ += hz * invSr;
        if (phase_ >= 1.0f) phase_ -= 1.0f;

        // Warm analog sine/triangle hybrid + transient snap
        const float tri = 4.0f * std::fabs(phase_ - 0.5f) - 1.0f;
        const float core = 0.72f * std::sin(TWO_PI_F * phase_) + 0.28f * tri;
        const float sig = fastTanh((core * ampEnv_ + whiteNoise(rng_) * snapEnv_ * snapAmt * 0.85f) * 1.15f);

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(sig * 5.2f);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(ampEnv_ * 10.0f);
    }
}

// ============================================================================
// 63. CLNG·1 — Industrial Metallic FM Clang & Anvil Perc
// ============================================================================
DrmClangFm::DrmClangFm(int32_t id)
    : Module(id, ModuleType::DRM_CLNG, /*in*/4, /*out*/2, /*params*/6) {
    setParam(0, 0.48f); // PITCH
    setParam(1, 0.62f); // METAL (inharmonic ratio spread)
    setParam(2, 0.55f); // CHAOS (3-op cross-FM + ring)
    setParam(3, 0.45f); // DECAY
    setParam(4, 0.42f); // GRIT (clip/drive)
    setParam(5, 0.35f); // SNAP (metallic hammer strike)
    reset(48000.0f);
}

void DrmClangFm::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    trig_.reset();
    std::memset(ph_, 0, sizeof(ph_));
    env_ = snapEnv_ = bpIc1_ = bpIc2_ = 0.0f;
}

void DrmClangFm::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const float baseOct = (std::clamp(getParam(0), 0.0f, 1.0f) - 0.5f) * 4.0f;
    const float mtlBase = std::clamp(getParam(1), 0.0f, 1.0f);
    const float chsBase = std::clamp(getParam(2), 0.0f, 1.0f);
    const float decMul  = std::exp(-1.0f / ((0.03f + std::clamp(getParam(3), 0.0f, 1.0f) * 1.2f) * sr));
    const float grit    = 1.0f + std::clamp(getParam(4), 0.0f, 1.0f) * 5.0f;
    const float snapAmt = std::clamp(getParam(5), 0.0f, 1.0f);
    const float snapMul = std::exp(-1.0f / (0.005f * sr));

    for (int s = 0; s < n; ++s) {
        const float vOct  = ctx.inputConnected[1] ? ctx.inputs[1][s] : 0.0f;
        const float mtlCv = ctx.inputConnected[2] ? ctx.inputs[2][s] * 0.1f : 0.0f;
        const float chsCv = ctx.inputConnected[3] ? ctx.inputs[3][s] * 0.1f : 0.0f;
        if (ctx.inputConnected[0] && trig_.process(ctx.inputs[0][s])) {
            env_ = 1.0f;
            snapEnv_ = 1.0f;
        }
        env_ *= decMul;
        snapEnv_ *= snapMul;

        const float hz = std::clamp(voltsToHz(baseOct + vOct), 35.0f, 6000.0f);
        const float mtl = std::clamp(mtlBase + mtlCv, 0.0f, 1.0f);
        const float chs = std::clamp(chsBase + chsCv, 0.0f, 1.0f);
        const float r1 = 1.414f + mtl * 1.95f;
        const float r2 = 2.718f + mtl * 3.15f;

        ph_[2] += hz * r2 * invSr; if (ph_[2] >= 1.0f) ph_[2] -= std::floor(ph_[2]);
        const float o2 = std::sin(TWO_PI_F * ph_[2]);
        ph_[1] += hz * r1 * (1.0f + o2 * chs * 2.4f) * invSr; ph_[1] -= std::floor(ph_[1]);
        const float o1 = std::sin(TWO_PI_F * ph_[1]);
        ph_[0] += hz * (1.0f + (o1 * 1.8f + o2 * 1.1f) * chs * env_) * invSr; ph_[0] -= std::floor(ph_[0]);
        const float o0 = std::sin(TWO_PI_F * ph_[0]);

        const float ring = o0 * o1 * (0.4f + chs * 0.6f) + o0 * 0.65f + o2 * 0.25f;
        const float raw  = (ring + whiteNoise(rng_) * snapEnv_ * snapAmt) * env_;
        const float out  = fastTanh(raw * grit);

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(out * 5.0f);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(env_ * 10.0f);
    }
}

// ============================================================================
// 64. BONG·2 — Dual West Coast Vactrol Bongo / Timbale
// ============================================================================
DrmVactrolBongo::DrmVactrolBongo(int32_t id)
    : Module(id, ModuleType::DRM_BONG, /*in*/4, /*out*/3, /*params*/6) {
    setParam(0, 0.35f); // LO.P (~165 Hz low bongo)
    setParam(1, 0.48f); // LO.D
    setParam(2, 0.62f); // HI.P (~310 Hz high bongo/timbale)
    setParam(3, 0.38f); // HI.D
    setParam(4, 0.45f); // FM (woody timbale ping)
    setParam(5, 0.55f); // VACT (vactrol ring/tail)
    reset(48000.0f);
}

void DrmVactrolBongo::reset(float sampleRate) noexcept {
    Module::reset(sampleRate);
    for (int i = 0; i < 2; ++i) {
        trig_[i].reset();
        carPh_[i] = modPh_[i] = env_[i] = vact_[i] = lp_[i] = 0.0f;
    }
}

void DrmVactrolBongo::process(const ProcessContext& ctx) noexcept {
    const int n = ctx.blockSize;
    const float sr = ctx.sampleRate;
    const float invSr = ctx.invSampleRate;
    const float fmAmt = std::clamp(getParam(4), 0.0f, 1.0f);
    const float vactP = std::clamp(getParam(5), 0.0f, 1.0f);
    const float baseHz[2] = {
        85.0f  + std::clamp(getParam(0), 0.0f, 1.0f) * 260.0f,
        145.0f + std::clamp(getParam(2), 0.0f, 1.0f) * 420.0f,
    };
    const float decMul[2] = {
        std::exp(-1.0f / ((0.03f + std::clamp(getParam(1), 0.0f, 1.0f) * 0.42f) * sr)),
        std::exp(-1.0f / ((0.025f + std::clamp(getParam(3), 0.0f, 1.0f) * 0.36f) * sr)),
    };
    const float vactRise = 1.0f - std::exp(-1.0f / (0.0025f * sr));
    const float vactFall = 1.0f - std::exp(-1.0f / ((0.04f + vactP * 0.38f) * sr));

    for (int s = 0; s < n; ++s) {
        float voice[2] = { 0.0f, 0.0f };
        for (int i = 0; i < 2; ++i) {
            if (ctx.inputConnected[i] && trig_[i].process(ctx.inputs[i][s])) {
                env_[i] = 1.0f;
                carPh_[i] = 0.0f;
            }
            env_[i] *= decMul[i];
            // Nonlinear vactrol cell response (fast strike, velvety organic tail)
            const float target = env_[i];
            vact_[i] += (target > vact_[i] ? vactRise : vactFall) * (target - vact_[i]);

            const float vOct = ctx.inputConnected[2 + i] ? ctx.inputs[2 + i][s] : 0.0f;
            const float xNudge = (i == 0) ? (vact_[1] * 0.08f) : 0.0f;
            const float hz = std::clamp(baseHz[i] * std::pow(2.0f, vOct) * (1.0f + env_[i] * 0.38f + xNudge), 40.0f, 4500.0f);

            modPh_[i] += hz * 2.41f * invSr;
            if (modPh_[i] >= 1.0f) modPh_[i] -= 1.0f;
            const float mod = std::sin(TWO_PI_F * modPh_[i]) * fmAmt * 2.8f * env_[i];
            carPh_[i] += hz * invSr;
            if (carPh_[i] >= 1.0f) carPh_[i] -= 1.0f;
            const float raw = std::sin(TWO_PI_F * carPh_[i] + mod);

            // Low-pass gate tracks vactrol brightness naturally
            const float fc = 140.0f + vact_[i] * vact_[i] * (2800.0f + fmAmt * 3200.0f);
            const float g = 1.0f - std::exp(-TWO_PI_F * std::clamp(fc, 80.0f, sr * 0.40f) * invSr);
            lp_[i] += g * (raw - lp_[i]);
            voice[i] = fastTanh(lp_[i] * 1.35f) * vact_[i];
        }

        if (ctx.outputs[0]) ctx.outputs[0][s] = sanitizeVolt(fastTanh((voice[0] + voice[1]) * 0.9f) * 5.2f);
        if (ctx.outputs[1]) ctx.outputs[1][s] = sanitizeVolt(voice[0] * 5.2f);
        if (ctx.outputs[2]) ctx.outputs[2][s] = sanitizeVolt(voice[1] * 5.2f);
    }
}

} // namespace patchcart
