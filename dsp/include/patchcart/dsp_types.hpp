#pragma once

#include <cstdint>
#include <cmath>
#include <algorithm>

namespace patchcart {

// Eurorack voltage & block constants
constexpr int BLOCK_SIZE = 32;            // 0.67 ms @ 48 kHz
constexpr int MAX_PORTS = 16;             // Max inputs or outputs per module
constexpr int MAX_PARAMS = 24;            // Max float parameters per module
constexpr int MAX_MODULES = 128;
constexpr int MAX_CABLES = 512;
constexpr int BUS_CHANNELS = 6;           // BUS·6 channels B1..B6
constexpr int SCOPE_SAMPLES = 64;

constexpr float AUDIO_NOMINAL_V = 5.0f;   // ±5V = 10 Vpp nominal audio
constexpr float GATE_HIGH_V     = 10.0f;  // +10V gate/trig high
constexpr float GATE_RISE_V     = 2.0f;   // Schmitt trigger rising threshold
constexpr float GATE_FALL_V     = 0.5f;   // Schmitt trigger falling threshold
constexpr float RAIL_CLAMP_V    = 15.0f;  // Feedback/rail saturation ceiling
constexpr float C4_HZ           = 261.6255653005986f;
constexpr float PI_F            = 3.14159265358979323846f;
constexpr float TWO_PI_F        = 6.28318530717958647692f;

enum class ModuleType : int32_t {
    VCO_COMPLEX = 0,  // VCO·1 Complex Analog VCO
    VCF_SVF     = 1,  // VCF·1 Cytomic ZDF SVF
    ENV_FUNC    = 2,  // ENV·1 Dual Function / Slew
    LFO_NOISE   = 3,  // LFO·1 Dual LFO + Noise + S&H
    SEQ_8       = 4,  // SEQ·8 8-Step Sequencer
    BUS_6       = 5,  // BUS·6 Inter-Display Bus Link
    OUT_MASTER  = 6,  // OUT·M Master Stereo Out + Scope
    VCA_MIX     = 7,  // VCA·2 Dual VCA + 4-Ch Mixer
    DLY_BBD     = 8,  // DLY·1 Stereo BBD / Tape Delay
    KEYS_PAD    = 9,  // KEYS·1 Touch Plate / Pad Controller
    REC_WAV     = 10, // REC·1 Stereo 24-bit WAV Tape Recorder
    VCO_TZFM    = 11, // VCO·2 Thru-Zero FM / Hard Sync VCO
    VCF_LADDER  = 12, // VCF·2 24dB Ladder + Resonant Phaser
    ENV_ADSR    = 13, // ENV·2 Classic ADSR
    FOLD_RING   = 14, // FOLD·1 Wavefolder + 4Q Ring Mod
    REV_SPRING  = 15, // REV·1 Stereo Spring / Space Reverb
    CLK_LOGIC   = 16, // CLK·D Clock Divider + Logic + Bernoulli
    UTIL_ATTEN  = 17, // UTIL·1 Dual Attenuverter + Offset + Mult
    A151_SWITCH = 18, // SW·4 Sequential Switch
    A156_QUANT  = 19, // QNT·2 Dual Scale Quantizer
    A170_SLEW   = 20, // SLW·2 Dual Slew Limiter
    ADD_PREC    = 21, // ADD·P Precision Adder
    SW_MULT     = 22, // SM·4 Switched Mult (4-Ch)
    LFSR_REG    = 23, // LFSR·1 Linear Feedback Shift Register
    CXO_DUAL    = 24, // CXO·1 West Coast Complex Dual Oscillator
    LPG_DUAL    = 25, // LPG·2 Dual Vactrol Low-Pass Gate
    QAD_ENV     = 26, // QAD·4 Quad Cascading AD Envelope
    SCOP_CRT    = 27, // SCOP·2 Dual-Trace + XY Lissajous CRT
    COMP_RECT   = 28, // COMP·1 Window Comparator + Rectifier
    POL_SCALE   = 29, // POL·2 Dual Scaler / Polarizer
    MIC_ENV     = 30, // MIC·1 Mic / Ext Input + Env Follower + Gate
    MIX_4       = 31, // MIX·4 4-Ch Stereo Panning Mixer + Mutes
    EUCL_4      = 32, // EUCL·4 Quad Euclidean Rhythm Generator
    NOIS_SH     = 33, // NOIS·1 Multi-Color Noise + Dual S&H / T&H
    XFAD_2      = 34, // XFAD·2 Dual CV Crossfader / Morph Switch
    BOOL_4      = 35, // BOOL·4 Analog & Gate Logic (AND/OR/XOR/MIN/MAX/AVG)
    FFB_4       = 36, // FFB·4 4-Band Resonant Fixed Filter Bank
    VCF_JUNE    = 37, // JUN·6 Warm 24dB OTA Low-Pass + HPF + Stereo Chorus
    VCF_SK20    = 38, // SK·20 Dual Sallen-Key HP+LP Diode Screamer
    PLL_SYNC    = 39, // PLL·1 Analog Phase-Locked Loop (Audio & CV)
    PHS_VC      = 40, // PHS·1 DC-Coupled VC Resonant Phaser (Audio & CV)
};

struct CableSpec {
    int32_t id = 0;
    int32_t fromModule = -1;
    int32_t fromPort   = -1;
    int32_t toModule   = -1;
    int32_t toPort     = -1;
};

struct ModuleTelemetry {
    int32_t moduleId = -1;
    float inPeak[MAX_PORTS]{};
    float outPeak[MAX_PORTS]{};
    float aux[4]{};
};

struct EngineTelemetry {
    uint64_t frameCounter = 0;
    float masterPeakL = 0.0f;
    float masterPeakR = 0.0f;
    float cpuLoadPct  = 0.0f;
    float scope[SCOPE_SAMPLES]{};
    float crtA[SCOPE_SAMPLES]{};
    float crtB[SCOPE_SAMPLES]{};
    float busPeak[BUS_CHANNELS]{};
    int32_t moduleCount = 0;
    ModuleTelemetry modules[MAX_MODULES]{};
};

inline float sanitizeVolt(float v) noexcept {
    if (!std::isfinite(v)) return 0.0f;
    if (v > RAIL_CLAMP_V) return RAIL_CLAMP_V;
    if (v < -RAIL_CLAMP_V) return -RAIL_CLAMP_V;
    return v;
}

inline float fastTanh(float x) noexcept {
    if (x < -3.0f) return -1.0f;
    if (x >  3.0f) return  1.0f;
    const float x2 = x * x;
    return x * (27.0f + x2) / (27.0f + 9.0f * x2);
}

inline float softLimitAudio(float volts) noexcept {
    const float norm = volts / AUDIO_NOMINAL_V;
    return fastTanh(norm * 0.85f) * 1.17647f;
}

inline float voltsToHz(float vOct) noexcept {
    const float clamped = std::clamp(vOct, -6.0f, 8.0f);
    return C4_HZ * std::exp2(clamped);
}

} // namespace patchcart
