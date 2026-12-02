#pragma once

#include "module.hpp"
#include <memory>

namespace patchcart {

// ============================================================================
// 1. VCO·1 — Complex Analog VCO (PolyBLEP + Wavefolder + FM + Sub)
// Inputs:  0=V/OCT, 1=FM, 2=FOLD_CV, 3=PWM
// Outputs: 0=MAIN (±5V), 1=SUB (±5V), 2=SINE (±5V)
// Params:  0=COARSE (-3..+3 oct, default 0), 1=FINE (-0.5..+0.5 st),
//          2=WAVE (0=SAW, 1=TRI, 2=PLS), 3=FOLD (0..1), 4=FM_AMT (0..1), 5=PW (0.1..0.9)
// ============================================================================
class VcoComplex final : public Module {
public:
    explicit VcoComplex(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;

private:
    float phase_ = 0.0f;
    float subPhase_ = 0.0f;
    float triIntegrator_ = 0.0f;
    ParamSmoother coarseSm_, foldSm_, fmSm_, pwSm_;
};

// ============================================================================
// 2. VCF·1 — Cytomic ZDF State-Variable Filter (LP / BP / HP + Drive)
// Inputs:  0=IN, 1=CV (1V/oct-scaled cutoff mod), 2=FM (attenuated audio-rate mod), 3=RES_CV
// Outputs: 0=OUT (±5V), 1=LP, 2=HP
// Params:  0=CUTOFF (0..1 -> 20 Hz..16 kHz), 1=RES (0..1), 2=CV_AMT (-1..+1),
//          3=MODE (0=LP, 1=BP, 2=HP), 4=DRIVE (0..1)
// ============================================================================
class VcfSvf final : public Module {
public:
    explicit VcfSvf(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;

private:
    float ic1eq_ = 0.0f;
    float ic2eq_ = 0.0f;
    ParamSmoother cutSm_, resSm_, driveSm_;
};

// ============================================================================
// 3. ENV·1 — Dual Function / Slew Generator (Fenix/Maths style)
// Inputs:  0=TRIG, 1=SLEW_IN, 2=MOD_CV
// Outputs: 0=ENV (0..+10V), 1=EOC (+10V pulse)
// Params:  0=RISE (0..1), 1=FALL (0..1), 2=LOOP (0/1), 3=CURVE (0=lin..1=exp)
// ============================================================================
class EnvFunction final : public Module {
public:
    explicit EnvFunction(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;

private:
    enum class Stage { IDLE, RISE, FALL };
    Stage stage_ = Stage::IDLE;
    float level_ = 0.0f;
    int eocSamples_ = 0;
    SchmittTrigger trig_;
};

// ============================================================================
// 4. LFO·1 — Dual LFO + White/Pink Noise + Sample & Hold
// Inputs:  0=RATE_CV, 1=RST
// Outputs: 0=OUT_A (±5V), 1=OUT_B (inverted/quadrature ±5V), 2=NOISE (±5V), 3=SH (±5V)
// Params:  0=RATE (0..1 -> 0.05..30 Hz), 1=AMT (0..1), 2=SHAPE (0=SIN,1=TRI,2=SAW,3=SQ,4=SH)
// ============================================================================
class LfoDualNoise final : public Module {
public:
    explicit LfoDualNoise(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;

private:
    float phase_ = 0.0f;
    float heldVal_ = 0.0f;
    uint32_t rng_[4]{ 0x12345678u, 0x9ABCDEF0u, 0xCAFEBABEu, 0x0FEDCBA9u };
    SchmittTrigger rst_;
    float nextNoise() noexcept;
};

// ============================================================================
// 5. SEQ·8 — 8-Step Pitch & Gate Sequencer with Internal Clock
// Inputs:  0=CLK_IN (optional, normals to internal clock), 1=RST_IN
// Outputs: 0=PITCH (1V/oct), 1=GATE (+10V), 2=CLK_OUT (+10V)
// Params:  0=BPM (0..1 -> 40..220 BPM), 1=RUN (0/1),
//          2..9 = STEP_PITCH[0..7] (semitones -12..+24),
//          10..17 = STEP_GATE[0..7] (0/1)
// ============================================================================
class Seq8 final : public Module {
public:
    explicit Seq8(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;
    void fillAuxTelemetry(float aux[4]) const noexcept override;

private:
    int step_ = 0;
    float clockPhase_ = 0.0f;
    int gateSamplesLeft_ = 0;
    SchmittTrigger clkTrig_;
    SchmittTrigger rstTrig_;
};

// ============================================================================
// 6. BUS·6 — 6-Channel Inter-Display / Multi-Skiff Bus Link
// Inputs:  0..5 = SEND B1..B6 (actively summed into global bus channels 0..5)
// Outputs: 0..5 = RECV B1..B6 (reads global bus channels 0..5)
// Params:  none
// ============================================================================
class BusLink final : public Module {
public:
    explicit BusLink(int32_t id);
    void process(const ProcessContext& ctx) noexcept override;
};

// ============================================================================
// 7. OUT·M — Master Stereo Out + Soft Limiter + Oscilloscope Tap
// Inputs:  0=IN_L, 1=IN_R (normals to IN_L if unpatched)
// Outputs: none (writes ctx.masterL / ctx.masterR)
// Params:  0=LEVEL (0..1)
// ============================================================================
class MasterOut final : public Module {
public:
    explicit MasterOut(int32_t id);
    void reset(float sampleRate) noexcept override;
    void process(const ProcessContext& ctx) noexcept override;

private:
    ParamSmoother lvlSm_;
};

std::unique_ptr<Module> createModule(int32_t id, ModuleType type);

} // namespace patchcart
