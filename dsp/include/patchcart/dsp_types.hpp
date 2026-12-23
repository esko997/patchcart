#pragma once

#include <cstdint>
#include <cmath>
#include <algorithm>

namespace patchcart {

// Eurorack voltage & block constants
constexpr int BLOCK_SIZE = 32;            // 0.67 ms @ 48 kHz
constexpr int MAX_PORTS = 16;             // Max inputs or outputs per module
constexpr int MAX_PARAMS = 48;            // Max float parameters per module (supports dual independent lanes & 4x4 scene banks)
constexpr int CV_EXPANDER_PORT_BASE = 64; // Virtual input port `64 + paramIdx` modulates paramIdx via CV Expander Wing!
constexpr int MAX_MODULES = 128;
constexpr int MAX_CABLES = 512;
constexpr int BUS_CHANNELS = 6;           // Ports per BUS·6 module (6 sends + 6 receives)
constexpr int BUS_BANKS    = 4;           // 4 selectable Bus Banks (A:1-6, B:7-12, C:13-18, D:19-24)
constexpr int TOTAL_BUS_CHANNELS = BUS_CHANNELS * BUS_BANKS; // 24 independent virtual summing rails!
constexpr int DESK_CHANNELS      = 16;  // 16-channel dedicated Mixing Desk console (4 banks of DSK·4!)
constexpr int DESK_CH_PARAMS     = 11;  // Gain, Pan, Mute, Solo, EqLow, EqMid, EqHigh, Comp, SendA, SendB, StereoLink
constexpr int DESK_MASTER_PARAMS = 6;   // MasterGain, MasterComp, AuxRetA, AuxRetB, RecArm, RecSave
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
    JOY_AXIS    = 41, // JOY·1 2D Joystick Axis Generator (4-Quad + Radial + Loop)
    ALIS_OSC    = 42, // ALIS·1 Variable-Clock Aliasing Digital & Chord Osc
    WOBL_LFO    = 43, // WOBL·1 Physics / Chaos Dual-Pendulum LFO
    SLOP_2      = 44, // SLOP·2 Dual Patch-Programmable Slope Generator
    MTX_3       = 45, // MTX·3 3x3 Bipolar Attenuverting Matrix Mixer
    SHFT_4      = 46, // SHFT·4 4-Stage Analog Shift Register
    BRST_1      = 47, // BRST·1 Ratchet / Bouncing-Ball Burst Generator
    COMB_1      = 48, // COMB·1 1V/Oct Tuned Comb / Karplus-Strong Resonator
    CRSH_1      = 49, // CRSH·1 External-Clockable Sample-Rate & Bit Crusher
    TUN_1       = 50, // TUN·1 Chromatic Tuner + A440 / C4 Reference Sine
    VCF_SEM     = 51, // SEM·12 State-12 2-Pole Morph Filter (LP<->Notch<->HP)
    VCF_DIO     = 52, // DIO·18 Acid-18 Asymmetric Diode Ladder Filter
    // Wave 5 — All-in-One Synth Voices (53..58) & Esoteric Vintage Drum Voices (59..64)
    VOX_PLUK    = 53, // PLUK·1 Physical Plucked / Bowed String Voice
    VOX_ACID    = 54, // ACID·3 Squelchy Acid Bassline Voice (Slide + 18dB Diode + Env)
    VOX_BELL    = 55, // BELL·2 2-Op Thru-Zero FM & West Coast Bell Voice
    VOX_DRON    = 56, // DRON·3 Paraphonic 4-Osc Chord / Drone Swarm Voice
    VOX_FORM    = 57, // FORM·1 Vocal Formant & Phase-Distortion Voice
    VOX_CHIP    = 58, // CHIP·4 Lo-Fi Game-Chip & Hardware Fast-Arp Voice
    DRM_POPK    = 59, // POP·K Compu-Box Woody Kick, Bongo & Clave (CR-78 inspired)
    DRM_MTL78   = 60, // MTL·78 Compu-Box Metallic Hat, Tambourine & Guiro Scraper
    DRM_MINIP   = 61, // MINI·P Pop-Box Lounge Percussion (BD / Brush SD / Quijada / Cym)
    DRM_ZAP     = 62, // ZAP·1 Disco Syndrum Analog Pitch-Sweep Drum
    DRM_CLNG    = 63, // CLNG·1 Industrial Metallic FM Clang & Anvil Perc
    DRM_BONG    = 64, // BONG·2 Dual West Coast Vactrol Bongo / Timbale
    // Wave 6 — Sequencers, Compositional Harmony, Polymetric Clocks & Modulation (65..75)
    SEQ_DUAL8   = 65, // DUAL·8 Dual-Row 8-Step CV + 3-Way Trigger Switch Sequencer
    SEQ_GRID8   = 66, // GRID·8 8-Channel x 16-Step Polyrhythmic Trigger Matrix
    SEQ_CART4   = 67, // CART·4 4x4 Cartesian X/Y Matrix Sequencer
    SEQ_TURG1   = 68, // TURG·1 Probabilistic Looping Melody Machine
    CLK_POLY6   = 69, // POLY·6 6-Channel Polyphonic Tempo & Phase Matrix
    CV_PROG4    = 70, // PROG·4 4-Bar Harmonic Chord Progression & Transposer
    CV_CHRD3    = 71, // CHRD·3 Diatonic Scale Harmonizer (3-Voice Voicing)
    SEQ_MARK1   = 72, // MARK·1 Melodic Gravity / Markov Note Walker
    CLK_SWNG4   = 73, // SWNG·4 Master Groove Clock (Swing / Humanize / Triplet / Accent)
    MOD_QUADL   = 74, // QUAD·L Quad Phase-Locked LFO Bank
    MOD_CURV8   = 75, // CURV·8 8-Stage Drawable Motion / Automation Sequencer
    // Wave 7 — Dedicated S&H, VC Freq Divider, Analog/Bit Computer, Multi-Tap/Cloud/Granular/Modal/Chaos/Tape FX (76..84)
    CV_SH2      = 76, // SH·2 Dedicated Dual Sample & Hold / Track & Hold
    OSC_FDIV2   = 77, // FDIV·2 Dual VC Frequency Divider & Undertone Generator
    CV_ALU8     = 78, // ALU·8 Patchable Analog & 8-Bit Computer / Rungler ALU
    FX_RAIN8    = 79, // RAIN·8 8-Tap Rhythmic Pitch & Comb Stereo Delay
    FX_CLUD1    = 80, // CLUD·1 Fully VC-able Shimmer & Freeze Cloud Reverb
    FX_GRAN1    = 81, // GRAN·1 Live Granular Micro-Looper & Texture Cloud
    VOX_RESO3   = 82, // RESO·3 Sympathetic Triple Modal Physical Resonator
    MOD_CHAO1   = 83, // CHAO·1 3D Strange Attractor Chaos Modulator (Lorenz/Rossler/Halvorsen)
    FX_TAPE3    = 84, // TAPE·3 Stereo Ensemble Chorus & VHS Tape Wobble
    // Phase 2 + Wave 8 — Mixing Desk Bridge & 9 New Studio/Analog/Spectral Modules (85..94 -> 95 total!)
    PLAY_DSK4   = 85, // DSK·4 4-Ch Desk Send & Aux Return Bridge (CH 1-16 + AUX A/B)
    ENV_FUNC4   = 86, // FUNC·4 4-Ch Analog Function Computer (Slew/Trig/Curve/Attenuverter/Sum/OR)
    ENV_MSEG1   = 87, // MSEG·1 6-Stage Looping & Bouncing-Ball Envelope (DAHDSR)
    MOD_VCA4    = 88, // VCA·4 Quad Cascading VCA & Mixer
    FX_DYN2     = 89, // DYN·2 Sidechain Bus Compressor + DJ Performance Isolator
    OSC_WAVE1   = 90, // WAVE·1 Morphing 8-Bank Wavetable & Spectral Oscillator
    OSC_HARM8   = 91, // HARM·8 8-Harmonic Additive Drawbar Oscillator
    FX_VOC8     = 92, // VOC·8 8-Band Analog Filter-Bank Vocoder
    FX_DRIV1    = 93, // DRIV·1 Multi-Stage Analog Saturator / Tube / Fuzz + Tilt EQ
    FX_FLNG1    = 94, // FLNG·1 Through-Zero Stereo BBD Flanger & Barberpole Phaser
    // Wave 9 — 100-Module Milestone! Breakbeat Chopper, 8-Ch Master Mod, Toolbox, PD & TZPM Complex Osc (95..99)
    DRM_BRK8    = 95, // BRK·8 16-Slice Breakbeat Chopper & Live Resampler (5 Procedural Kits + Live Cap)
    MOD_OCTA8   = 96, // OCTA·8 8-Channel Master Clock-Synced Modulation Engine
    CV_TOOL6    = 97, // TOOL·6 6-in-1 Analog Utility Toolbox (Inv/Rect, Mix, Edge Trig, Max, Slew, Noise)
    OSC_PD1     = 98, // PD·1 Phase-Distortion & Resonant Windowed Synth Oscillator
    OSC_PHAS2   = 99, // PHAS·2 Dual Thru-Zero Linear Phase-Mod & Wave-Bus Complex Oscillator
    // Wave 10 (v1.1.0) — Post-1.0 Wave: Stage Seq, Dice Seq, Quad VCO, Voice-Lead Chord, Woggle, Centroid, ESP, 4-Track Tape Looper (100..107)
    SEQ_STAG8   = 100, // STAG·8 8-Stage Pulse-Count Performance Sequencer
    SEQ_DICE1   = 101, // DICE·1 Stochastic Rhythm + Melody Dice Sequencer
    OSC_QVCO4   = 102, // QVCO·4 Quad Precision 1V/Oct & Chord/Unison VCO
    CV_VOIC4    = 103, // VOIC·4 4-Voice Inversion & Voice-Leading Chord Quantizer
    MOD_WOGL1   = 104, // WOGL·1 Audio-Rate Chaos Randomizer + Attractor Snap
    VOX_CENT3   = 105, // CENT·3 3-Voice Harmonic Centroid & Vowel-Tilt Synth
    PLAY_ESP1   = 106, // ESP·1 External Signal Processor & Pitch-to-CV Extractor
    FX_LOOP4    = 107, // LOOP·4 4-Track Micro-Cassette Varispeed Looper
    // Wave 11 (v1.2.0) — Vector Scene Morph, 4-Lane Prob Seq, Dual OTA Filter, CP3 Mixer, Dual Ring-Mod VCO (108..112)
    CV_MRPH4    = 108, // MRPH·4 4-Corner Vector Scene Morph Pad
    SEQ_PROB4   = 109, // PROB·4 4-Lane CV + Gate Probability & Scene Sequencer
    VCF_OTA2    = 110, // OTA·2 Dual 12/24 dB Vintage OTA Filter + HPF
    MOD_CP3     = 111, // CP3·3 Overdriving 3-Ch Vintage Analog Mixer
    OSC_RING2   = 112, // RING·2 Screaming Dual Ring-Mod VCO
    MIDI_IN = 113,
    MIDI_SYNC = 114,
    MIDI_SEND = 115,
    FX_SAMPLE = 116,
    MOD_MOVE = 117,
    FX_GRAIN = 118,
    CV_SCENE = 119,
    FX_IR = 120,
    CV_CALC = 121,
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
    float deskPeak[DESK_CHANNELS]{};
    float deskMasterPeakL = 0.0f;
    float deskMasterPeakR = 0.0f;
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
