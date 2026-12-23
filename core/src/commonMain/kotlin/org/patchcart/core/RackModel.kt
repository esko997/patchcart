package org.patchcart.core

import kotlinx.serialization.Serializable
import org.cartridgeui.Cart
import kotlin.math.roundToInt

@Serializable
enum class ModuleCategory(val label: String) {
    VOX("VOX"),
    DRUM("DRUM"),
    OSC("OSC"),
    FILTER("FILT"),
    ENV("ENV"),
    MOD("MOD"),
    FX("FX"),
    SEQ("SEQ"),
    PLAY("PLAY"),
    CV("CV"),
}

/** All PatchCart modules matching C++ `patchcart::ModuleType` ordinals 1:1. */
@Serializable
enum class ModuleKind(
    val nativeId: Int,
    val title: String,
    val fullName: String,
    val category: ModuleCategory,
    val widthPx: Int,
    val accentLane: Int,
    val numInputs: Int,
    val numOutputs: Int,
    val numParams: Int,
) {
    VCO_COMPLEX(0,  "VCO·1",  "Complex Analog VCO",      ModuleCategory.OSC,    92,  0, 4, 3, 6),
    VCF_SVF(1,      "VCF·1",  "ZDF State-Var Filter",    ModuleCategory.FILTER, 88,  1, 4, 3, 5),
    ENV_FUNC(2,     "ENV·1",  "Dual Function / Slew",    ModuleCategory.ENV,    78,  2, 3, 2, 5),
    LFO_NOISE(3,    "LFO·1",  "Dual LFO + Noise / S&H",  ModuleCategory.MOD,    82,  4, 2, 4, 3),
    SEQ_8(4,        "SEQ·8",  "8-Step Sequencer",        ModuleCategory.SEQ,    148, 3, 2, 3, 18),
    BUS_6(5,        "BUS·6",  "6-Ch Bus Link (Banks A-D)", ModuleCategory.MOD,  58, 6, 6, 6, 1),
    OUT_MASTER(6,   "OUT·M",  "Master Stereo Out",       ModuleCategory.PLAY,   72,  7, 2, 0, 1),
    VCA_MIX(7,      "VCA·2",  "Dual VCA + 4-Ch Mixer",   ModuleCategory.MOD,    90,  0, 6, 3, 5),
    DLY_BBD(8,      "DLY·1",  "Stereo BBD / Tape Delay", ModuleCategory.FX,     88,  5, 4, 2, 5),
    KEYS_PAD(9,     "KEYS·1", "Touch Plate + XY Pad",    ModuleCategory.PLAY,   206, 0, 0, 4, 6),
    REC_WAV(10,     "REC·1",  "Stereo 24-Bit WAV Tape",  ModuleCategory.PLAY,   124, 2, 3, 2, 2),
    VCO_TZFM(11,    "VCO·2",  "Thru-Zero FM / Sync VCO", ModuleCategory.OSC,    92,  0, 3, 3, 4),
    VCF_LADDER(12,  "VCF·2",  "24dB Ladder + Phaser",    ModuleCategory.FILTER, 88,  1, 3, 1, 5),
    ENV_ADSR(13,    "ENV·2",  "Classic ADSR Envelope",   ModuleCategory.ENV,    84,  2, 2, 2, 4),
    FOLD_RING(14,   "FOLD·1", "Wavefolder + Ring Mod",   ModuleCategory.FX,     84,  7, 3, 2, 3),
    REV_SPRING(15,  "REV·1",  "Spring / Space Reverb",   ModuleCategory.FX,     86,  5, 3, 2, 4),
    CLK_LOGIC(16,   "CLK·D",  "Clock Div + Logic/Prob",  ModuleCategory.SEQ,    88,  3, 3, 6, 3),
    UTIL_ATTEN(17,  "UTIL·1", "Attenuverter + Mult",     ModuleCategory.MOD,    82,  7, 3, 5, 4),
    A151_SWITCH(18, "SW·4",   "4-Step Seq Switch",       ModuleCategory.CV,     80,  3, 7, 5, 1),
    A156_QUANT(19,  "QNT·2",  "Dual Scale Quantizer",    ModuleCategory.CV,     86,  1, 3, 3, 3),
    A170_SLEW(20,   "SLW·2",  "Dual Slew Limiter",       ModuleCategory.CV,     78,  4, 2, 2, 3),
    ADD_PREC(21,    "ADD·P",  "Precision 1V/Oct Adder",  ModuleCategory.CV,     84,  1, 4, 2, 6),
    SW_MULT(22,     "SM·4",   "4-Ch Switched Mult",      ModuleCategory.CV,     88,  3, 6, 5, 5),
    LFSR_REG(23,    "LFSR·1", "Linear Feedback Shift",   ModuleCategory.MOD,    92,  4, 3, 5, 5),
    CXO_DUAL(24,    "CXO·1",  "Complex Dual Oscillator", ModuleCategory.OSC,    114, 0, 5, 4, 6),
    LPG_DUAL(25,    "LPG·2",  "Dual Vactrol LPG",        ModuleCategory.FILTER, 92,  5, 4, 3, 6),
    QAD_ENV(26,     "QAD·4",  "Quad Cascading AD Env",   ModuleCategory.ENV,    116, 2, 4, 5, 10),
    SCOP_CRT(27,    "SCOP·2", "Dual-Trace + XY CRT",     ModuleCategory.PLAY,   134, 6, 2, 2, 4),
    COMP_RECT(28,   "COMP·1", "Window Comp + Rectifier", ModuleCategory.CV,     84,  7, 2, 5, 2),
    POL_SCALE(29,   "POL·2",  "Dual Scaler / Polarizer", ModuleCategory.CV,     88,  7, 4, 4, 4),
    MIC_ENV(30,     "MIC·1",  "Mic + Env Follower/Gate", ModuleCategory.PLAY,   90,  2, 1, 3, 5),
    MIX_4(31,       "MIX·4",  "4-Ch Stereo Pan Mixer",   ModuleCategory.PLAY,   116, 0, 8, 2, 12),
    EUCL_4(32,      "EUCL·4", "Quad Euclidean Rhythm",   ModuleCategory.SEQ,    122, 3, 2, 5, 13),
    NOIS_SH(33,     "NOIS·1", "Color Noise + Dual S&H",  ModuleCategory.MOD,    96,  4, 4, 6, 4),
    XFAD_2(34,      "XFAD·2", "Dual CV Crossfader",      ModuleCategory.CV,     84,  6, 6, 2, 3),
    BOOL_4(35,      "BOOL·4", "Analog & Gate Logic",     ModuleCategory.CV,     82,  3, 2, 6, 1),
    FFB_4(36,       "FFB·4",  "4-Band Fixed Filter",     ModuleCategory.FILTER, 108, 5, 2, 3, 6),
    VCF_JUNE(37,    "JUN·6",  "June 6 Warm OTA Filter",  ModuleCategory.FILTER, 96,  1, 3, 2, 6),
    VCF_SK20(38,    "SK·20",  "Key-20 Dual HP/LP Filt",  ModuleCategory.FILTER, 96,  2, 3, 2, 6),
    PLL_SYNC(39,    "PLL·1",  "Analog Phase-Lock Loop",  ModuleCategory.OSC,    96,  6, 2, 5, 5),
    PHS_VC(40,      "PHS·1",  "DC-Coupled VC Phaser",    ModuleCategory.FX,     94,  5, 2, 2, 6),
    JOY_AXIS(41,    "JOY·1",  "2D Joystick Axis Gen",    ModuleCategory.PLAY,   124, 6, 2, 7, 5),
    ALIS_OSC(42,    "ALIS·1", "Aliasing Digital/Chord",  ModuleCategory.OSC,    102, 0, 3, 3, 5),
    WOBL_LFO(43,    "WOBL·1", "Physics Pendulum LFO",    ModuleCategory.MOD,    96,  4, 3, 3, 4),
    SLOP_2(44,      "SLOP·2", "Dual Slope + Logic Mix",  ModuleCategory.ENV,    112, 2, 6, 7, 6),
    MTX_3(45,       "MTX·3",  "3×3 Bipolar Matrix Mix",  ModuleCategory.CV,     108, 7, 3, 3, 9),
    SHFT_4(46,      "SHFT·4", "4-Stage Analog Shift",    ModuleCategory.CV,     88,  1, 3, 5, 1),
    BRST_1(47,      "BRST·1", "Bouncing Burst/Ratchet",  ModuleCategory.SEQ,    96,  3, 3, 3, 5),
    COMB_1(48,      "COMB·1", "1V/Oct Tuned Comb Res",   ModuleCategory.FX,     88,  5, 3, 1, 4),
    CRSH_1(49,      "CRSH·1", "Clockable Bit/SR Crush",  ModuleCategory.FX,     86,  7, 3, 1, 3),
    TUN_1(50,       "TUN·1",  "Chromatic Tuner + A440",  ModuleCategory.PLAY,   92,  0, 1, 2, 1),
    VCF_SEM(51,     "SEM·12", "State-12 Morph Filter",   ModuleCategory.FILTER, 92,  1, 3, 2, 4),
    VCF_DIO(52,     "DIO·18", "Acid-18 Diode Ladder",    ModuleCategory.FILTER, 88,  3, 3, 1, 4),
    // Wave 5 — All-in-One Synth Voices (53..58) & Esoteric Vintage Drum Voices (59..64)
    VOX_PLUK(53,    "PLUK·1", "Physical Plucked Voice",  ModuleCategory.VOX,    114, 0, 4, 2, 6),
    VOX_ACID(54,    "ACID·3", "Squelchy Acid Voice",     ModuleCategory.VOX,    120, 4, 4, 2, 7),
    VOX_BELL(55,    "BELL·2", "2-Op TZFM Bell Voice",    ModuleCategory.VOX,    116, 6, 4, 2, 7),
    VOX_DRON(56,    "DRON·3", "4-Osc Chord Drone Voice", ModuleCategory.VOX,    122, 5, 4, 2, 6),
    VOX_FORM(57,    "FORM·1", "Vocal Formant Voice",     ModuleCategory.VOX,    118, 2, 4, 2, 6),
    VOX_CHIP(58,    "CHIP·4", "Lo-Fi Game-Chip + Arp",   ModuleCategory.VOX,    116, 1, 4, 2, 6),
    DRM_POPK(59,    "POP·K",  "Compu-Box Kick/Bng/Clv",  ModuleCategory.DRUM,   118, 3, 4, 3, 6),
    DRM_MTL78(60,   "MTL·78", "Compu-Box Hat/Tamb/Gui",  ModuleCategory.DRUM,   122, 7, 4, 3, 6),
    DRM_MINIP(61,   "MINI·P", "Pop-Box Lounge Perc",     ModuleCategory.DRUM,   122, 3, 4, 2, 6),
    DRM_ZAP(62,     "ZAP·1",  "Disco Syndrum Sweep",     ModuleCategory.DRUM,   114, 2, 4, 2, 6),
    DRM_CLNG(63,    "CLNG·1", "Industrial FM Clang",     ModuleCategory.DRUM,   114, 7, 4, 2, 6),
    DRM_BONG(64,    "BONG·2", "West Coast LPG Bongo",    ModuleCategory.DRUM,   118, 0, 4, 3, 6),
    // Wave 6 — Sequencers, Compositional Harmony, Polymetric Clocks & Modulation (65..75)
    SEQ_DUAL8(65,   "LANE·8", "8-Step Dual Lane Seq",    ModuleCategory.SEQ,    198, 3, 9, 6, 45),
    SEQ_GRID8(66,   "GRID·8", "8-Ch Polyrhythm Matrix",  ModuleCategory.SEQ,    198, 2, 3, 8, 20),
    SEQ_CART4(67,   "CART·4", "4×4 Cartesian X/Y Seq",   ModuleCategory.SEQ,    146, 6, 4, 3, 19),
    SEQ_TURG1(68,   "TURG·1", "Probabilistic Loop Seq",  ModuleCategory.SEQ,    118, 4, 4, 3, 6),
    CLK_POLY6(69,   "POLY·6", "6-Ch Tempo & Phase Mat",  ModuleCategory.SEQ,    150, 3, 4, 6, 16),
    CV_PROG4(70,    "PROG·4", "4-Bar Chord Sequencer",   ModuleCategory.CV,     146, 1, 3, 5, 10),
    CV_CHRD3(71,    "CHRD·3", "Diatonic 3-Voice Harm",   ModuleCategory.CV,     106, 1, 3, 3, 4),
    SEQ_MARK1(72,   "MARK·1", "Markov Melody Walker",    ModuleCategory.SEQ,    118, 5, 4, 3, 6),
    CLK_SWNG4(73,   "SWNG·4", "Master Groove Clock",     ModuleCategory.SEQ,    114, 3, 3, 4, 6),
    MOD_QUADL(74,   "QUAD·L", "Quad Phase-Locked LFO",   ModuleCategory.MOD,    114, 4, 3, 4, 6),
    MOD_CURV8(75,   "CURV·8", "8-Stage Motion Curve",    ModuleCategory.MOD,    150, 5, 3, 2, 13),
    // Wave 7 — Dedicated S&H, VC Freq Divider, Analog/Bit Computer & VC FX / Modal / Chaos (76..84)
    CV_SH2(76,      "SH·2",   "Dual Sample & Track Hold",ModuleCategory.CV,     94,  4, 4, 2, 4),
    OSC_FDIV2(77,   "FDIV·2", "Dual VC Freq Divider",    ModuleCategory.OSC,    112, 0, 4, 4, 6),
    CV_ALU8(78,     "ALU·8",  "Analog & 8-Bit Computer", ModuleCategory.CV,     124, 6, 4, 5, 5),
    FX_RAIN8(79,    "RAIN·8", "8-Tap Pitch & Comb Delay",ModuleCategory.FX,     144, 5, 5, 2, 8),
    FX_CLUD1(80,    "CLUD·1", "VC Shimmer Cloud Reverb", ModuleCategory.FX,     126, 6, 6, 2, 6),
    FX_GRAN1(81,    "GRAN·1", "Live Granular Looper",    ModuleCategory.FX,     122, 1, 5, 2, 6),
    VOX_RESO3(82,   "RESO·3", "Modal Physical Resonator",ModuleCategory.VOX,    122, 0, 4, 2, 6),
    MOD_CHAO1(83,   "CHAO·1", "3D Attractor Chaos Mod",  ModuleCategory.MOD,    112, 2, 3, 4, 4),
    FX_TAPE3(84,    "TAPE·3", "Ensemble Chorus + Tape",  ModuleCategory.FX,     118, 5, 4, 2, 6),
    // Phase 2 + Wave 8 — Mixing Desk Rack Bridge (85) & Studio/Analog/Spectral Wave 8 (86..94)
    PLAY_DSK4(85,   "DSK·4",  "4-Ch Mixing Desk Bridge", ModuleCategory.PLAY,   92,  6, 4, 4, 1),
    ENV_FUNC4(86,   "FUNC·4", "4-Ch Function Computer",  ModuleCategory.ENV,    150, 2, 8, 7, 12),
    ENV_MSEG1(87,   "MSEG·1", "6-Stage Bounce Envelope", ModuleCategory.ENV,    128, 2, 4, 3, 8),
    MOD_VCA4(88,    "VCA·4",  "Quad Cascading VCA Mix",  ModuleCategory.MOD,    116, 4, 8, 4, 5),
    FX_DYN2(89,     "DYN·2",  "Sidechain Bus Comp + DJ", ModuleCategory.FX,     128, 3, 4, 2, 8),
    OSC_WAVE1(90,   "WAVE·1", "8-Bank Morph Wavetable",  ModuleCategory.OSC,    118, 0, 4, 2, 5),
    OSC_HARM8(91,   "HARM·8", "8-Harmonic Drawbar Osc",  ModuleCategory.OSC,    144, 0, 3, 2, 12),
    FX_VOC8(92,     "VOC·8",  "8-Band Analog Vocoder",   ModuleCategory.FX,     130, 6, 3, 2, 5),
    FX_DRIV1(93,    "DRIV·1", "Analog Tube/Fuzz Drive",  ModuleCategory.FX,     110, 7, 3, 2, 5),
    FX_FLNG1(94,    "FLNG·1", "TZ Flanger & Barberpole", ModuleCategory.FX,     122, 5, 4, 2, 6),
    // Wave 9 — 100-Module Milestone! Breakbeat Chopper, 8-Ch Master Mod, Toolbox, PD & TZPM Complex Osc (95..99)
    DRM_BRK8(95,    "BRK·8",  "Breakbeat Slice Chopper", ModuleCategory.DRUM,   148, 3, 6, 3, 8),
    MOD_OCTA8(96,   "OCTA·8", "8-Ch Master Mod Engine",  ModuleCategory.MOD,    148, 4, 3, 8, 7),
    CV_TOOL6(97,    "TOOL·6", "6-in-1 Analog Toolbox",   ModuleCategory.CV,     138, 6, 6, 8, 4),
    OSC_PD1(98,     "PD·1",   "Phase-Distortion Osc",    ModuleCategory.OSC,    122, 0, 4, 2, 7),
    OSC_PHAS2(99,   "PHAS·2", "Dual TZPM Complex Osc",   ModuleCategory.OSC,    138, 0, 5, 3, 8),
    // Wave 10 (v1.1.0) — 108 Modules Total!
    SEQ_STAG8(100,  "STAG·8", "8-Stage Pulse Sequencer", ModuleCategory.SEQ,    176, 4, 4, 4, 32),
    SEQ_DICE1(101,  "DICE·1", "Rhythm + Melody Dice",    ModuleCategory.SEQ,    172, 1, 4, 4, 19),
    OSC_QVCO4(102,  "QVCO·4", "Quad Precision VCO",      ModuleCategory.OSC,    168, 0, 6, 5, 12),
    CV_VOIC4(103,   "VOIC·4", "4-Voice Chord Quantizer", ModuleCategory.CV,     160, 6, 5, 5, 10),
    MOD_WOGL1(104,  "WOGL·1", "Audio Chaos Randomizer",  ModuleCategory.MOD,    148, 2, 4, 6, 8),
    VOX_CENT3(105,  "CENT·3", "Harmonic Centroid Synth", ModuleCategory.VOX,    156, 7, 6, 3, 11),
    PLAY_ESP1(106,  "ESP·1",  "External Sig + Pitch CV", ModuleCategory.PLAY,   152, 5, 3, 5, 9),
    FX_LOOP4(107,   "LOOP·4", "4-Trk Cassette Looper",   ModuleCategory.FX,     180, 3, 6, 6, 25),
    // Wave 11 (v1.2.0) — 113 Modules Total!
    CV_MRPH4(108,   "MRPH·4", "4-Corner Scene Morph",    ModuleCategory.CV,     164, 6, 4, 4, 22),
    SEQ_PROB4(109,  "PROB·4", "4-Lane Prob + Scene Seq", ModuleCategory.SEQ,    180, 2, 4, 8, 48),
    VCF_OTA2(110,   "OTA·2",  "Dual 12/24dB OTA Filter", ModuleCategory.FILTER, 146, 5, 6, 2, 9),
    MOD_CP3(111,    "CP3·3",  "Overdriving 3-Ch Mixer",  ModuleCategory.MOD,    126, 7, 4, 2, 7),
    OSC_RING2(112,  "RING·2", "Dual Ring-Mod VCO",       ModuleCategory.OSC,    152, 0, 6, 4, 10),
    MIDI_IN(113, "MIDI·1", "MIDI Keyboard to CV", ModuleCategory.PLAY, 184, 1, 0, 7, 4),
    MIDI_SYNC(114, "SYNC·1", "MIDI Clock and Transport", ModuleCategory.SEQ, 184, 2, 2, 4, 4),
    MIDI_SEND(115, "SEND·4", "CV to MIDI Notes and CC", ModuleCategory.PLAY, 184, 3, 7, 0, 6),
    FX_SAMPLE(116, "SMP·1", "Sample Player and Slicer", ModuleCategory.PLAY, 184, 4, 4, 3, 6),
    MOD_MOVE(117, "MOVE·4", "Four Lane Motion Recorder", ModuleCategory.MOD, 184, 5, 6, 4, 8),
    FX_GRAIN(118, "GRAIN·1", "Sample Grain Cloud", ModuleCategory.FX, 184, 6, 3, 2, 6),
    CV_SCENE(119, "SCENE·8", "Performance Scene Launcher", ModuleCategory.CV, 184, 0, 4, 2, 2),
    FX_IR(120, "IR·1", "Short Impulse Convolver", ModuleCategory.FX, 184, 1, 2, 1, 3),
    CV_CALC(121, "CALC·1", "Programmable CV Formula", ModuleCategory.CV, 184, 2, 4, 2, 5);

    fun accentColor(): Int = when (this) {
        OUT_MASTER, SW_MULT, JOY_AXIS, PLAY_DSK4, CV_MRPH4 -> Cart.GOLD
        REC_WAV, MIC_ENV, VCF_SK20, PLAY_ESP1, MOD_CP3 -> Cart.ERROR
        A151_SWITCH, A156_QUANT, A170_SLEW, ADD_PREC, COMP_RECT, POL_SCALE, XFAD_2, BOOL_4, MTX_3, SHFT_4, CV_PROG4, CV_CHRD3, CV_SH2, CV_ALU8, CV_TOOL6, CV_VOIC4 -> Cart.BONE
        else -> Cart.lane(accentLane)
    }

    /** Optional "Studio Wide Mode" width for curated complex/visual modules (`0` = compact-only). */
    fun wideWidthPx(): Int = when (this) {
        SEQ_DUAL8 -> 352
        SEQ_GRID8 -> 348
        FX_RAIN8  -> 264
        JOY_AXIS  -> 236
        DRM_BRK8  -> 280
        OSC_HARM8 -> 256
        FX_VOC8   -> 252
        MOD_CURV8 -> 268
        SCOP_CRT  -> 256
        SEQ_STAG8 -> 312
        SEQ_DICE1 -> 296
        FX_LOOP4  -> 312
        CV_MRPH4  -> 296
        SEQ_PROB4 -> 312
        else -> 0
    }

    fun supportsWideMode(): Boolean = wideWidthPx() > 0

    /**
     * Modules superseded by richer successors (`FUNC·4`, `UTIL·1`, `VCA·4`, `VOIC·4`).
     * Hidden in `+MOD` / `REPLACE` by default to keep the browser crisp (toggle in `CONF -> LEGACY MODULES`),
     * while remaining 100% live in DSP & backward-compatible with all saved patches and presets.
     */
    fun isLegacySuperseded(): Boolean = when (this) {
        SLOP_2, POL_SCALE, VCA_MIX, CV_CHRD3 -> true
        else -> false
    }
}

@Serializable
data class ModuleInstance(
    val id: Int,
    val kind: ModuleKind,
    val params: MutableList<Float>,
    val label: String = kind.title,
    var folded: Boolean = false,
    var expanded: Boolean = false,
    var wide: Boolean = false,
    val cvAtten: MutableMap<Int, Float> = mutableMapOf(),
) {
    fun cvAttenValue(paramIdx: Int): Float = cvAtten[paramIdx] ?: CvExpanderRegistry.DEFAULT_ATTEN

    /** True when this module is currently rendered in Studio Wide Mode. */
    fun isWideActive(): Boolean = when {
        kind == ModuleKind.SEQ_GRID8 -> wide || (params.getOrNull(19)?.roundToInt() ?: 0) >= 2
        else -> wide && kind.supportsWideMode()
    }

    /** Base faceplate width (supports optional Studio Wide Mode on curated flagship modules!). */
    fun baseWidthPx(): Int = if (isWideActive()) kind.wideWidthPx() else kind.widthPx

    fun displayWidthPx(): Int = when {
        folded -> FOLDED_WIDTH_PX
        expanded && CvExpanderRegistry.supportsExpander(kind) -> baseWidthPx() + CvExpanderRegistry.wingWidthPx(kind)
        else -> baseWidthPx()
    }

    companion object {
        const val FOLDED_WIDTH_PX = 28
    }
}

@Serializable
data class RackRow(
    val moduleIds: MutableList<Int> = mutableListOf(),
)

@Serializable
data class RackCase(
    val id: Int,
    val name: String,
    val rows: MutableList<RackRow> = mutableListOf(RackRow()),
)

@Serializable
data class PatchCable(
    val id: Int,
    val fromModule: Int,
    val fromPort: Int,
    val toModule: Int,
    val toPort: Int,
    val colorLane: Int = 0,
)

@Serializable
data class MacroBinding(
    val modId: Int,
    val paramIdx: Int,
    val min: Float = 0f,
    val max: Float = 1f,
)

@Serializable
data class MacroKnob(
    var name: String,
    var value: Float = 0.5f,
    val bindings: MutableList<MacroBinding> = mutableListOf(),
)

/** Single channel strip on the dedicated 16-channel Mixing Desk (purely additive alongside in-rack mixers). */
@Serializable
data class DeskChannel(
    var gain: Float = 0.75f,
    var pan: Float = 0.50f,
    var mute: Boolean = false,
    var solo: Boolean = false,
    var eqLow: Float = 0.50f,
    var eqMid: Float = 0.50f,
    var eqHigh: Float = 0.50f,
    var comp: Float = 0.0f,
    var sendA: Float = 0.0f,
    var sendB: Float = 0.0f,
    var stereoLink: Boolean = false,
) {
    fun paramValue(p: Int): Float = when (p) {
        0 -> gain
        1 -> pan
        2 -> if (mute) 1f else 0f
        3 -> if (solo) 1f else 0f
        4 -> eqLow
        5 -> eqMid
        6 -> eqHigh
        7 -> comp
        8 -> sendA
        9 -> sendB
        10 -> if (stereoLink) 1f else 0f
        else -> 0f
    }

    fun setParamValue(p: Int, v: Float) {
        val c = v.coerceIn(0f, 1f)
        when (p) {
            0 -> gain = c
            1 -> pan = c
            2 -> mute = c >= 0.5f
            3 -> solo = c >= 0.5f
            4 -> eqLow = c
            5 -> eqMid = c
            6 -> eqHigh = c
            7 -> comp = c
            8 -> sendA = c
            9 -> sendB = c
            10 -> stereoLink = c >= 0.5f
        }
    }

    companion object {
        fun defaultParamValue(p: Int): Float = when (p) {
            0 -> 0.75f
            1, 4, 5, 6 -> 0.50f
            else -> 0.0f
        }
    }
}

/** Dedicated 16-channel Mixing Desk + Master Bus + 24-bit WAV recorder state saved per patch. */
@Serializable
data class DeskState(
    var visibleChannels: Int = 8,
    val channels: MutableList<DeskChannel> = MutableList(16) { DeskChannel() },
    var masterGain: Float = 0.78f,
    var masterComp: Float = 0.18f,
    var auxRetA: Float = 0.75f,
    var auxRetB: Float = 0.75f,
    @kotlinx.serialization.Transient var recArm: Boolean = false,
    @kotlinx.serialization.Transient var recSaveCounter: Int = 0,
) {
    fun ensureSize() {
        while (channels.size < 16) channels += DeskChannel()
        visibleChannels = visibleChannels.coerceIn(4, 16)
    }

    fun masterParamValue(p: Int): Float = when (p) {
        0 -> masterGain
        1 -> masterComp
        2 -> auxRetA
        3 -> auxRetB
        4 -> if (recArm) 1f else 0f
        5 -> recSaveCounter.toFloat()
        else -> 0f
    }

    fun setMasterParamValue(p: Int, v: Float) {
        val c = v.coerceIn(0f, 1f)
        when (p) {
            0 -> masterGain = c
            1 -> masterComp = c
            2 -> auxRetA = c
            3 -> auxRetB = c
            4 -> recArm = c >= 0.5f
            5 -> recSaveCounter = v.roundToInt()
        }
    }

    companion object {
        fun defaultMasterParamValue(p: Int): Float = when (p) {
            0 -> 0.78f
            1 -> 0.18f
            2, 3 -> 0.75f
            else -> 0.0f
        }
    }
}

@Serializable
data class LiveScene(val macros: List<Float>, val mutes: Int)

@Serializable
data class PatchDocument(
    var name: String = "ACID DRIFT",
    val cases: MutableList<RackCase> = mutableListOf(),
    val modules: MutableList<ModuleInstance> = mutableListOf(),
    val cables: MutableList<PatchCable> = mutableListOf(),
    var nextModuleId: Int = 1,
    var nextCableId: Int = 1,
    val macros: MutableList<MacroKnob> = defaultMacros(),
    val desk: DeskState = DeskState(),
    val scenes: MutableMap<Int, LiveScene> = mutableMapOf(),
    var fadeMs: Int = 250,
    var sceneMask: Int = 127,
    var barBpm: Int = 0,
    var midiQuantize: Boolean = false,
) {
    /** Non-serialized scratch module used solely to render authentic 1:1 faceplates in +MOD / MODULE_GUIDE. */
    @kotlinx.serialization.Transient
    var previewModule: ModuleInstance? = null

    // Cache positions, checking the ID after any list insertion or replacement.
    @kotlinx.serialization.Transient
    private val positions = IntArray(256)
    fun moduleById(id: Int): ModuleInstance? {
        if (previewModule?.id == id) return previewModule
        val bucket = id and 255
        val m = modules.getOrNull(positions[bucket])
        if (m?.id == id) return m
        val index = modules.indexOfFirst { it.id == id }
        if (index < 0) return null
        positions[bucket] = index
        return modules[index]
    }

    fun forStorage() = copy(modules = modules.mapTo(mutableListOf()) {
        when (it.kind) {
            ModuleKind.REC_WAV -> it.copy(params = mutableListOf(0f, 0f))
            ModuleKind.MOD_MOVE -> it.copy(params = it.params.toMutableList().apply { this[0] = 0f })
            ModuleKind.CV_SCENE -> it.copy(params = it.params.toMutableList().apply { this[1] = 0f })
            else -> it
        }
    })

    fun param(modId: Int, idx: Int): Float {
        val m = moduleById(modId) ?: return 0f
        return if (idx in m.params.indices) m.params[idx] else 0f
    }

    fun setParam(modId: Int, idx: Int, value: Float) {
        val m = moduleById(modId) ?: return
        if (idx in m.params.indices) m.params[idx] = value
    }

    fun cvAtten(modId: Int, pIdx: Int): Float =
        moduleById(modId)?.cvAttenValue(pIdx) ?: CvExpanderRegistry.DEFAULT_ATTEN

    fun setCvAtten(modId: Int, pIdx: Int, value: Float) {
        val m = moduleById(modId) ?: return
        m.cvAtten[pIdx] = value.coerceIn(0f, 1f)
    }

    fun isJackPlugged(modId: Int, portIdx: Int, isOutput: Boolean): Boolean =
        cables.any {
            if (isOutput) it.fromModule == modId && it.fromPort == portIdx
            else it.toModule == modId && it.toPort == portIdx
        }

    fun addModuleToRow(kind: ModuleKind, caseIndex: Int, rowIndex: Int, customLabel: String? = null): ModuleInstance {
        val id = nextModuleId++
        val inst = ModuleInstance(id, kind, defaultParamsFor(kind), customLabel ?: kind.title)
        modules += inst
        val c = cases.getOrNull(caseIndex) ?: RackCase(cases.size, "SKIFF ${cases.size + 1}").also { cases += it }
        while (c.rows.size <= rowIndex) c.rows += RackRow()
        c.rows[rowIndex].moduleIds += id
        return inst
    }

    fun removeModuleById(modId: Int): Boolean {
        val removed = modules.removeAll { it.id == modId }
        if (!removed) return false
        cables.removeAll { it.fromModule == modId || it.toModule == modId }
        for (mk in macros) mk.bindings.removeAll { it.modId == modId }
        for (c in cases) for (r in c.rows) r.moduleIds.removeAll { it == modId }
        return true
    }

    /**
     * Replaces [oldModId] in-place at its exact `(case, row, slot)` with a fresh [newKind] instance,
     * preserving compatible cables (`fromPort < newKind.numOutputs` / `toPort < newKind.numInputs`)
     * re-pointed to the new module ID and clearing stale macro bindings.
     * Returns `(newInstance, keptCableCount)` or `null` if [oldModId] was not found.
     */
    fun replaceModuleById(oldModId: Int, newKind: ModuleKind): Pair<ModuleInstance, Int>? {
        val modIdx = modules.indexOfFirst { it.id == oldModId }
        if (modIdx < 0) return null
        val newId = nextModuleId++
        val newInst = ModuleInstance(newId, newKind, defaultParamsFor(newKind), newKind.title)
        modules[modIdx] = newInst

        // Swap in exact slot across cases/rows
        for (c in cases) {
            for (r in c.rows) {
                val slotIdx = r.moduleIds.indexOf(oldModId)
                if (slotIdx >= 0) {
                    r.moduleIds[slotIdx] = newId
                }
            }
        }

        // Preserve compatible cables (re-pointed to newId); drop incompatible overflow ports
        var kept = 0
        val updated = mutableListOf<PatchCable>()
        for (cb in cables) {
            val touchesFrom = cb.fromModule == oldModId
            val touchesTo = cb.toModule == oldModId
            if (!touchesFrom && !touchesTo) {
                updated += cb
                continue
            }
            val newFromMod = if (touchesFrom) newId else cb.fromModule
            val newToMod = if (touchesTo) newId else cb.toModule
            val fromOk = !touchesFrom || cb.fromPort in 0 until newKind.numOutputs
            val toOk = !touchesTo || (
                cb.toPort in 0 until newKind.numInputs ||
                    (cb.toPort >= CvExpanderRegistry.CV_PORT_BASE &&
                        CvExpanderRegistry.slotsFor(newKind).any { it.paramIdx == cb.toPort - CvExpanderRegistry.CV_PORT_BASE })
                )
            if (fromOk && toOk) {
                updated += cb.copy(fromModule = newFromMod, toModule = newToMod)
                kept++
            }
        }
        cables.clear()
        cables.addAll(updated)

        // Clear macro bindings targeting the replaced module (param indices changed)
        for (mk in macros) mk.bindings.removeAll { it.modId == oldModId }
        return newInst to kept
    }

    fun moveModuleInRow(modId: Int, delta: Int): Boolean {
        for (c in cases) {
            for (r in c.rows) {
                val idx = r.moduleIds.indexOf(modId)
                if (idx >= 0) {
                    val dst = (idx + delta).coerceIn(0, r.moduleIds.lastIndex)
                    if (dst == idx) return false
                    r.moduleIds.removeAt(idx)
                    r.moduleIds.add(dst, modId)
                    return true
                }
            }
        }
        return false
    }

    /** Moves [modId] up (-1) or down (+1) one 3U row inside its current skiff (creating a new row if needed). */
    fun moveModuleRow(modId: Int, deltaRow: Int): Int? {
        if (deltaRow == 0) return null
        for (c in cases) {
            for (rIdx in c.rows.indices) {
                val r = c.rows[rIdx]
                val idx = r.moduleIds.indexOf(modId)
                if (idx >= 0) {
                    val dstRow = rIdx + deltaRow
                    if (dstRow < 0) return null
                    r.moduleIds.removeAt(idx)
                    while (c.rows.size <= dstRow) c.rows += RackRow()
                    val targetRow = c.rows[dstRow]
                    targetRow.moduleIds.add(idx.coerceAtMost(targetRow.moduleIds.size), modId)
                    // Clean up trailing empty rows beyond the target row
                    while (c.rows.size > 1 && c.rows.last().moduleIds.isEmpty() && c.rows.lastIndex > dstRow) {
                        c.rows.removeAt(c.rows.lastIndex)
                    }
                    return dstRow
                }
            }
        }
        return null
    }

    /**
     * Moves [modId] to an exact `(targetCaseIdx, targetRowIdx, insertBeforeIdx)` slot (intra-row or cross-row),
     * used by title-bar drag-to-reorder on both PC and touchscreen. Returns true only if the position changed.
     */
    fun moveModuleToSlot(modId: Int, targetCaseIdx: Int, targetRowIdx: Int, insertBeforeIdx: Int): Boolean {
        var srcCaseIdx = -1
        var srcRowIdx = -1
        var srcIdx = -1
        for (ci in cases.indices) {
            val c = cases[ci]
            for (ri in c.rows.indices) {
                val idx = c.rows[ri].moduleIds.indexOf(modId)
                if (idx >= 0) {
                    srcCaseIdx = ci; srcRowIdx = ri; srcIdx = idx
                    break
                }
            }
            if (srcCaseIdx >= 0) break
        }
        if (srcCaseIdx < 0) return false
        val dstCase = cases.getOrNull(targetCaseIdx) ?: return false
        val clampedRow = targetRowIdx.coerceIn(0, dstCase.rows.size)
        val sameRow = srcCaseIdx == targetCaseIdx && srcRowIdx == clampedRow
        val adjIdx = if (sameRow && srcIdx < insertBeforeIdx) insertBeforeIdx - 1 else insertBeforeIdx
        if (sameRow && adjIdx == srcIdx) return false

        val srcRow = cases[srcCaseIdx].rows[srcRowIdx]
        srcRow.moduleIds.removeAt(srcIdx)
        while (dstCase.rows.size <= clampedRow) dstCase.rows += RackRow()
        val dstRow = dstCase.rows[clampedRow]
        dstRow.moduleIds.add(adjIdx.coerceIn(0, dstRow.moduleIds.size), modId)

        // Clean up trailing empty rows beyond the destination row
        val srcCase = cases[srcCaseIdx]
        while (srcCase.rows.size > 1 && srcCase.rows.last().moduleIds.isEmpty() &&
            !(srcCaseIdx == targetCaseIdx && srcCase.rows.lastIndex == clampedRow)
        ) {
            srcCase.rows.removeAt(srcCase.rows.lastIndex)
        }
        return true
    }

    /** Moves [modId] to the next RackCase / Skiff (creating SKIFF 2 if only one exists). Returns destination name. */
    fun moveModuleToNextSkiff(modId: Int): Pair<Int, String>? {
        for (ci in cases.indices) {
            val c = cases[ci]
            for (r in c.rows) {
                val idx = r.moduleIds.indexOf(modId)
                if (idx >= 0) {
                    if (cases.size < 2) {
                        cases += RackCase(cases.size, "SKIFF ${cases.size + 1}")
                    }
                    val dstCaseIdx = (ci + 1) % cases.size
                    r.moduleIds.removeAt(idx)
                    val dstCase = cases[dstCaseIdx]
                    if (dstCase.rows.isEmpty()) dstCase.rows += RackRow()
                    dstCase.rows[0].moduleIds += modId
                    return dstCaseIdx to dstCase.name
                }
            }
        }
        return null
    }

    fun defaultParamsFor(kind: ModuleKind): MutableList<Float> = when (kind) {
        ModuleKind.VCO_COMPLEX -> mutableListOf(0.50f, 0.50f, 0.0f, 0.35f, 0.25f, 0.50f)
        ModuleKind.VCF_SVF     -> mutableListOf(0.56f, 0.48f, 0.62f, 0.0f, 0.25f)
        ModuleKind.ENV_FUNC    -> mutableListOf(0.08f, 0.44f, 0.0f, 0.55f, 0.0f)
        ModuleKind.LFO_NOISE   -> mutableListOf(0.34f, 0.55f, 0.0f)
        ModuleKind.SEQ_8       -> mutableListOf(
            0.45f, 1.0f,
            0f, 3f, 7f, 10f, 12f, 7f, 5f, 3f,
            1f, 1f, 0f, 1f, 1f, 0f, 1f, 1f,
        )
        ModuleKind.BUS_6       -> mutableListOf(0f) // Bank 0=A(1-6), 1=B(7-12), 2=C(13-18), 3=D(19-24)
        ModuleKind.OUT_MASTER  -> mutableListOf(0.76f)
        ModuleKind.VCA_MIX     -> mutableListOf(0.85f, 0.80f, 0.65f, 0.65f, 1.0f)
        ModuleKind.DLY_BBD     -> mutableListOf(0.36f, 0.45f, 0.34f, 0.65f, 0.35f)
        ModuleKind.KEYS_PAD    -> mutableListOf(0.0f, 0.0f, 0.0f, 0.10f, 0.50f, 0.50f)
        ModuleKind.REC_WAV     -> mutableListOf(0.0f, 0.0f)
        ModuleKind.VCO_TZFM    -> mutableListOf(0.50f, 0.45f, 0.0f, 0.50f)
        ModuleKind.VCF_LADDER  -> mutableListOf(0.52f, 0.55f, 0.60f, 0.0f, 0.40f)
        ModuleKind.ENV_ADSR    -> mutableListOf(0.05f, 0.35f, 0.55f, 0.42f)
        ModuleKind.FOLD_RING   -> mutableListOf(0.55f, 0.50f, 0.45f)
        ModuleKind.REV_SPRING  -> mutableListOf(0.58f, 0.45f, 0.35f, 0.0f)
        ModuleKind.CLK_LOGIC   -> mutableListOf(0.45f, 0.55f, 0.0f)
        ModuleKind.UTIL_ATTEN  -> mutableListOf(0.75f, 0.50f, 0.25f, 0.50f)
        ModuleKind.A151_SWITCH -> mutableListOf(2.0f)
        ModuleKind.A156_QUANT  -> mutableListOf(3.0f, 0.0f, 0.5f)
        ModuleKind.A170_SLEW   -> mutableListOf(0.30f, 0.25f, 0.55f)
        ModuleKind.ADD_PREC    -> mutableListOf(0.0f, 0.50f, 0.0f, 0.0f, 0.0f, 0.0f)
        ModuleKind.SW_MULT     -> mutableListOf(1.0f, 1.0f, 0.0f, 0.0f, 0.0f)
        ModuleKind.LFSR_REG    -> mutableListOf(0.25f, 0.10f, 0.33f, 0.0f, 0.80f)
        ModuleKind.CXO_DUAL    -> mutableListOf(0.50f, 0.45f, 0.25f, 0.30f, 0.50f, 0.0f)
        ModuleKind.LPG_DUAL    -> mutableListOf(0.05f, 0.45f, 1.0f, 0.05f, 0.55f, 1.0f)
        ModuleKind.QAD_ENV     -> mutableListOf(0.05f, 0.35f, 0.12f, 0.45f, 0.20f, 0.55f, 0.10f, 0.40f, 1.0f, 0.0f)
        ModuleKind.SCOP_CRT    -> mutableListOf(0.35f, 0.50f, 0.0f, 1.0f)
        ModuleKind.COMP_RECT   -> mutableListOf(0.50f, 0.25f)
        ModuleKind.POL_SCALE   -> mutableListOf(0.75f, 0.50f, 0.25f, 0.50f)
        ModuleKind.MIC_ENV     -> mutableListOf(0.45f, 0.15f, 0.35f, 0.25f, 0.0f)
        ModuleKind.MIX_4       -> mutableListOf(0.75f, 0.75f, 0.75f, 0.75f, 0.50f, 0.50f, 0.50f, 0.50f, 0.0f, 0.0f, 0.0f, 0.0f)
        ModuleKind.EUCL_4      -> mutableListOf(0.45f, 1.0f, 0.25f, 0.0f, 1.0f, 0.31f, 0.12f, 0.73f, 0.42f, 0.0f, 0.47f, 0.38f, 0.20f)
        ModuleKind.NOIS_SH     -> mutableListOf(0.35f, 0.50f, 0.0f, 1.0f)
        ModuleKind.XFAD_2      -> mutableListOf(0.50f, 0.50f, 0.0f)
        ModuleKind.BOOL_4      -> mutableListOf(0.45f)
        ModuleKind.FFB_4       -> mutableListOf(0.70f, 0.80f, 0.75f, 0.65f, 0.55f, 0.50f)
        ModuleKind.VCF_JUNE    -> mutableListOf(0.62f, 0.38f, 0.55f, 0.0f, 1.0f, 0.25f)
        ModuleKind.VCF_SK20    -> mutableListOf(0.12f, 0.35f, 0.65f, 0.60f, 0.55f, 0.45f)
        ModuleKind.PLL_SYNC    -> mutableListOf(0.45f, 0.0f, 0.50f, 1.0f, 0.0f)
        ModuleKind.PHS_VC      -> mutableListOf(0.45f, 0.72f, 0.55f, 1.0f, 0.28f, 0.35f)
        ModuleKind.JOY_AXIS    -> mutableListOf(0.50f, 0.50f, 0.0f, 0.0f, 0.45f)
        ModuleKind.ALIS_OSC    -> mutableListOf(0.50f, 0.42f, 0.55f, 0.35f, 0.0f)
        ModuleKind.WOBL_LFO    -> mutableListOf(0.38f, 0.55f, 0.25f, 2.0f)
        ModuleKind.SLOP_2      -> mutableListOf(0.10f, 0.42f, 0.0f, 0.25f, 0.55f, 1.0f)
        ModuleKind.MTX_3       -> mutableListOf(1.0f, 0.5f, 0.5f, 0.5f, 1.0f, 0.5f, 0.5f, 0.5f, 1.0f)
        ModuleKind.SHFT_4      -> mutableListOf(0.0f)
        ModuleKind.BRST_1      -> mutableListOf(0.35f, 0.55f, 0.72f, 1.00f, 0.0f)
        ModuleKind.COMB_1      -> mutableListOf(0.50f, 0.94f, 0.35f, 0.80f)
        ModuleKind.CRSH_1      -> mutableListOf(0.55f, 0.45f, 1.00f)
        ModuleKind.TUN_1       -> mutableListOf(0.0f)
        ModuleKind.VCF_SEM     -> mutableListOf(0.58f, 0.42f, 0.0f, 0.55f)
        ModuleKind.VCF_DIO     -> mutableListOf(0.50f, 0.65f, 0.65f, 0.45f)
        ModuleKind.VOX_PLUK    -> mutableListOf(0.50f, 0.72f, 0.65f, 0.32f, 0.40f, 0.0f)
        ModuleKind.VOX_ACID    -> mutableListOf(0.25f, 0.32f, 0.68f, 0.72f, 0.38f, 0.35f, 0.0f)
        ModuleKind.VOX_BELL    -> mutableListOf(0.50f, 4.0f, 0.58f, 0.36f, 0.55f, 0.20f, 0.12f)
        ModuleKind.VOX_DRON    -> mutableListOf(0.35f, 4.0f, 0.28f, 0.55f, 0.35f, 0.52f)
        ModuleKind.VOX_FORM    -> mutableListOf(0.42f, 0.25f, 0.50f, 0.65f, 0.14f, 0.55f)
        ModuleKind.VOX_CHIP    -> mutableListOf(0.50f, 1.0f, 1.0f, 0.55f, 0.18f, 0.48f)
        ModuleKind.DRM_POPK    -> mutableListOf(0.42f, 0.50f, 0.52f, 0.42f, 0.58f, 0.55f)
        ModuleKind.DRM_MTL78   -> mutableListOf(0.50f, 0.34f, 0.48f, 0.55f, 0.52f, 0.62f)
        ModuleKind.DRM_MINIP   -> mutableListOf(0.50f, 0.58f, 0.65f, 0.52f, 0.48f, 0.38f)
        ModuleKind.DRM_ZAP     -> mutableListOf(0.42f, 0.72f, 0.40f, 0.48f, 0.25f, 0.0f)
        ModuleKind.DRM_CLNG    -> mutableListOf(0.48f, 0.62f, 0.55f, 0.45f, 0.42f, 0.35f)
        ModuleKind.DRM_BONG    -> mutableListOf(0.35f, 0.48f, 0.62f, 0.38f, 0.45f, 0.55f)
        ModuleKind.SEQ_DUAL8   -> mutableListOf(
            0.45f, 1.0f, 8.0f, 0.0f, 0.08f,
            0.0f, 0.25f, 0.50f, 0.35f, 0.65f, 0.50f, 0.80f, 0.40f,
            0.85f, 0.30f, 0.60f, 0.25f, 0.90f, 0.40f, 0.70f, 0.50f,
            1.0f, 2.0f, 1.0f, 0.0f, 1.0f, 2.0f, 1.0f, 2.0f,
            1.0f, 1.0f, 0.22f, 0.0f, 0.0f, 0.0f, // 29..34: FIRST A, RANGE A (2V), GATE W, SKIP OFF, MAN STEP A, MAN RST A
            0.0f, 1.0f, 1.0f, 8.0f, 0.0f, 2.0f, 0.08f, 0.45f, 0.0f, 0.0f, // 35..44: INDEP, RUN B, FIRST B, LAST B, DIR B, RANGE B (5V), GLD B, BPM B, STEP B, RST B
        )
        ModuleKind.SEQ_GRID8   -> mutableListOf(
            0x1111.toFloat(), 0x1010.toFloat(), 0xAAAA.toFloat(), 0x4484.toFloat(),
            0x0101.toFloat(), 0x2082.toFloat(), 0x0040.toFloat(), 0x8001.toFloat(),
            0.0f,
            16f, 16f, 16f, 16f, 16f, 16f, 16f, 16f,
            0.45f, 1.0f, 0.0f,
        )
        ModuleKind.SEQ_CART4   -> mutableListOf(
            0f, 3f, 7f, 10f,
            2f, 5f, 7f, 12f,
            3f, 7f, 10f, 14f,
            5f, 10f, 12f, 15f,
            1f, 2f, 0.05f,
        )
        ModuleKind.SEQ_TURG1   -> mutableListOf(0.88f, 4.0f, 0.45f, 3.0f, 0.78f, 0.0f)
        ModuleKind.CLK_POLY6   -> mutableListOf(
            0.45f, 1.0f, 0.0f, 1.0f,
            6f, 5f, 7f, 4f, 8f, 3f,
            0f, 0f, 0f, 0f, 0f, 0f,
        )
        ModuleKind.CV_PROG4    -> mutableListOf(1.0f, 0.0f, 0f, 8f, 10f, 7f, 1f, 0f, 0f, 2f)
        ModuleKind.CV_CHRD3    -> mutableListOf(2.0f, 0.0f, 0.0f, 0.0f)
        ModuleKind.SEQ_MARK1   -> mutableListOf(0.55f, 0.35f, 0.80f, 2.0f, 0.0f, 0.50f)
        ModuleKind.CLK_SWNG4   -> mutableListOf(0.45f, 1.0f, 0.35f, 0.15f, 2.0f, 0.35f)
        ModuleKind.MOD_QUADL   -> mutableListOf(0.38f, 0.45f, 0.80f, 1.0f, 0.0f, 1.0f)
        ModuleKind.MOD_CURV8   -> mutableListOf(
            0.35f, 0.65f, 1.0f, 0.0f, 8.0f,
            0.15f, 0.45f, 0.85f, 0.60f, 0.95f, 0.50f, 0.30f, 0.10f,
        )
        ModuleKind.CV_SH2      -> mutableListOf(0.0f, 0.0f, 0.0f, 1.0f)
        ModuleKind.OSC_FDIV2   -> mutableListOf(0.12f, 0.20f, 0.70f, 0.65f, 0.45f, 0.0f)
        ModuleKind.CV_ALU8     -> mutableListOf(0.0f, 0.85f, 0.50f, 0.25f, 0.05f)
        ModuleKind.FX_RAIN8    -> mutableListOf(0.42f, 0.48f, 0.50f, 0.50f, 0.45f, 1.0f, 4.0f, 0.0f)
        ModuleKind.FX_CLUD1    -> mutableListOf(0.58f, 0.68f, 0.35f, 0.40f, 0.48f, 0.0f)
        ModuleKind.FX_GRAN1    -> mutableListOf(0.25f, 0.45f, 0.58f, 0.50f, 0.55f, 0.0f)
        ModuleKind.VOX_RESO3   -> mutableListOf(0.50f, 0.25f, 0.65f, 0.68f, 0.35f, 0.0f)
        ModuleKind.MOD_CHAO1   -> mutableListOf(0.38f, 0.55f, 0.80f, 0.0f)
        ModuleKind.FX_TAPE3    -> mutableListOf(0.36f, 0.58f, 0.28f, 0.42f, 0.55f, 1.0f)
        ModuleKind.PLAY_DSK4   -> mutableListOf(0.0f)
        ModuleKind.ENV_FUNC4   -> mutableListOf(0.14f, 0.42f, 0.72f, 1.0f, 0.06f, 0.50f, 0.75f, 0.0f, 0.85f, 0.50f, 0.50f, 0.85f)
        ModuleKind.ENV_MSEG1   -> mutableListOf(0.0f, 0.12f, 0.08f, 0.42f, 0.55f, 0.35f, 0.0f, 0.65f)
        ModuleKind.MOD_VCA4    -> mutableListOf(0.80f, 0.80f, 0.80f, 0.80f, 0.50f)
        ModuleKind.FX_DYN2     -> mutableListOf(0.45f, 0.55f, 0.35f, 0.35f, 0.50f, 0.0f, 0.0f, 0.0f)
        ModuleKind.OSC_WAVE1   -> mutableListOf(0.50f, 0.35f, 0.15f, 0.30f, 0.0f)
        ModuleKind.OSC_HARM8   -> mutableListOf(0.50f, 0.50f, 0.50f, 0.08f, 1.0f, 0.60f, 0.45f, 0.30f, 0.25f, 0.18f, 0.12f, 0.10f)
        ModuleKind.FX_VOC8     -> mutableListOf(0.50f, 0.30f, 0.35f, 0.60f, 1.00f)
        ModuleKind.FX_DRIV1    -> mutableListOf(0.48f, 0.50f, 0.50f, 0.85f, 1.0f)
        ModuleKind.FX_FLNG1    -> mutableListOf(0.30f, 0.65f, 0.35f, 0.72f, 0.55f, 0.0f)
        ModuleKind.DRM_BRK8    -> mutableListOf(0.55f, 0.50f, 0.00f, 0.92f, 0.15f, 0.0f, 0.0f, 1.0f)
        ModuleKind.MOD_OCTA8   -> mutableListOf(0.45f, 0.35f, 0.85f, 0.50f, 0.12f, 0.0f, 1.0f)
        ModuleKind.CV_TOOL6    -> mutableListOf(0.75f, 0.75f, 0.50f, 0.28f)
        ModuleKind.OSC_PD1     -> mutableListOf(0.50f, 0.42f, 0.50f, 0.45f, 0.38f, 4.0f, 0.0f)
        ModuleKind.OSC_PHAS2   -> mutableListOf(0.50f, 0.50f, 0.38f, 0.32f, 0.50f, 0.25f, 0.0f, 0.0f)
        // Wave 10 (v1.1.0)
        ModuleKind.SEQ_STAG8   -> mutableListOf(
            0.00f, 0.21f, 0.30f, 0.42f, 0.50f, 0.63f, 0.50f, 0.30f, // 0..7 Pitch
            2.0f,  1.0f,  3.0f,  1.0f,  2.0f,  1.0f,  2.0f,  1.0f,  // 8..15 Pulses (1..8)
            1.0f,  0.0f,  2.0f,  4.0f,  1.0f,  5.0f,  0.0f,  3.0f,  // 16..23 Gate Modes
            3.0f,  0.0f,  0.0f,  8.0f,  0.30f, 0.55f, 0.42f, 0.0f,  // 24..31 Scale, Root, Dir, Len, Glide, GateW, BPM, EditStg
        )
        ModuleKind.SEQ_DICE1   -> mutableListOf(
            4.0f, 0.0f, 0.0f, 0.0f, 0.65f, 0.32f, 0.55f, 0.45f, 16.0f, 0.0f, // 0..9
            0.95f, 0.42f, 0.78f, 0.38f, 0.88f, 0.52f, 0.68f, // 10..16 D1..D7
            0.42f, 0.50f, // 17..18 BPM, GateLen
        )
        ModuleKind.OSC_QVCO4   -> mutableListOf(0.50f, 2.0f, 0.0f, 0.28f, 0.50f, 0.0f, 0.50f, 0.50f, 0.50f, 0.50f, 0.14f, 0.25f)
        ModuleKind.CV_VOIC4    -> mutableListOf(1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.65f, 0.15f, 0.50f, 1.0f, 0.0f)
        ModuleKind.MOD_WOGL1   -> mutableListOf(0.42f, 0.55f, 0.50f, 0.0f, 0.46f, 0.45f, 0.40f, 0.0f)
        ModuleKind.VOX_CENT3   -> mutableListOf(0.45f, 0.50f, 0.48f, 0.40f, 0.0f, 0.50f, 0.0f, 0.62f, 0.18f, 0.25f, 0.85f)
        ModuleKind.PLAY_ESP1   -> mutableListOf(0.45f, 0.14f, 0.85f, 0.12f, 0.38f, 0.28f, 0.25f, 0.50f, 0.0f)
        ModuleKind.FX_LOOP4    -> mutableListOf(
            0.0f, 0.0f, 0.84f, 0.22f, 0.72f, 0.75f, 1.0f, 0.0f, // 0..7 Sel, Rec, DubFb, Wobble, Tone, Mix, SyncLen, Clear
            0.85f, 0.85f, 0.85f, 0.85f, // 8..11 Lvl 1..4
            0.50f, 0.50f, 0.50f, 0.50f, // 12..15 Spd 1..4
            0.0f,  0.0f,  0.0f,  0.0f,  // 16..19 Rev 1..4
            0.22f, 0.42f, 0.58f, 0.78f, // 20..23 Pan 1..4
            0.0f, // 24 Pause
        )
        // Wave 11 (v1.2.0)
        ModuleKind.CV_MRPH4    -> mutableListOf(
            0.50f, 0.50f, 0.20f, 0.0f, 0.0f, 0.0f, // 0..5 X, Y, Slew, Range, EditCorner, Rand
            0.15f, 0.85f, 0.25f, 0.60f, // 6..9 NW
            0.85f, 0.75f, 0.90f, 0.30f, // 10..13 NE
            0.25f, 0.20f, 0.80f, 0.90f, // 14..17 SW
            0.92f, 0.35f, 0.15f, 0.78f, // 18..21 SE
        )
        ModuleKind.SEQ_PROB4   -> mutableListOf(
            0.44f, 1.0f, 0.0f, 3.0f, 0.0f, 8.0f, // 0..5 BPM, Run, Scene, Scale, EditLane, Len
            0.15f, 0.23f, 0.31f, 0.39f, // 6..9 Ratch 1..4
            0.00f, 0.10f, 0.20f, 0.30f, // 10..13 Glide 1..4
            0.0f, 0.0f, // 14..15 MuteMask, Reroll
            0.95f, 0.25f, 0.70f, 0.15f, 0.90f, 0.35f, 0.65f, 0.45f, // 16..23 Lane 1
            0.20f, 0.85f, 0.40f, 0.75f, 0.15f, 0.90f, 0.50f, 0.80f, // 24..31 Lane 2
            0.80f, 0.50f, 0.30f, 0.90f, 0.60f, 0.25f, 0.85f, 0.40f, // 32..39 Lane 3
            0.60f, 0.00f, 0.85f, 0.55f, 0.00f, 0.75f, 0.35f, 0.95f, // 40..47 Lane 4
        )
        ModuleKind.VCF_OTA2    -> mutableListOf(0.58f, 0.38f, 0.05f, 0.0f, 0.0f, 0.60f, 0.50f, 0.30f, 0.25f)
        ModuleKind.MOD_CP3     -> mutableListOf(0.78f, 0.78f, 0.65f, 0.55f, 0.15f, 0.55f, 0.0f)
        ModuleKind.MIDI_IN -> mutableListOf(0f, 0.007874f, 0.582677f, 0.083333f)
        ModuleKind.MIDI_SYNC -> mutableListOf(0.5f, 0.4f, 0f, 0f)
        ModuleKind.MIDI_SEND -> mutableListOf(0f, 0.007874f, 0.582677f, 0.086614f, 0.559055f, 0.5f)
        ModuleKind.FX_SAMPLE -> mutableListOf(0f, 1f, 0.5f, 0f, 0f, 0f)
        ModuleKind.MOD_MOVE -> mutableListOf(0f, 0.25f, 0.5f, 0f, 0.5f, 0.5f, 0.5f, 0.5f)
        ModuleKind.FX_GRAIN -> mutableListOf(0.5f, 0.4f, 0.5f, 0.2f, 0.5f, 0.6f)
        ModuleKind.CV_SCENE -> mutableListOf(0f, 0f)
        ModuleKind.FX_IR -> mutableListOf(0.5f, 1f, 0.5f)
        ModuleKind.CV_CALC -> mutableListOf(0f, 0f, 0f, 0.5f, 0.5f)
        ModuleKind.OSC_RING2   -> mutableListOf(0.50f, 1.0f, 0.45f, 0.50f, 3.0f, 1.0f, 1.0f, 0.18f, 0.50f, 0.0f)
    }

    companion object {
        fun defaultMacros(): MutableList<MacroKnob> = mutableListOf(
            MacroKnob("MACRO 1", 0.50f),
            MacroKnob("MACRO 2", 0.50f),
            MacroKnob("MACRO 3", 0.50f),
            MacroKnob("MACRO 4", 0.50f),
            MacroKnob("MACRO 5", 0.50f),
            MacroKnob("MACRO 6", 0.50f),
        )

        data class CuratedPatchEntry(
            val name: String,
            val subtitle: String,
            val build: () -> PatchDocument,
        )

        /**
         * Curated patches for local synthesis, sample performance and external MIDI control.
         * Every preset has all 6 MACR performance macros pre-bound and balanced gain staging.
         */
        val FEATURED_PRESETS: List<CuratedPatchEntry> = listOf(
            CuratedPatchEntry(
                "STUDIO DESK JAM",
                "4-CH MIXING DESK GROOVE · DRUMS, ACID & AUX FX",
                ::studioDeskJamPatch,
            ),
            CuratedPatchEntry(
                "JUNGLE CHOP LAB",
                "16-SLICE BREAKBEAT CHOPPER · TZPM BASS & DUB FX",
                ::jungleChopLabPatch,
            ),
            CuratedPatchEntry(
                "WEST COAST PLUCK",
                "TZFM WAVEFOLDER PLUCKS · CHANCE & SPRING REVERB",
                ::westCoastBuchlaPatch,
            ),
            CuratedPatchEntry(
                "SHIMMER RAIN LAB",
                "MODAL RESONATOR · 8-TAP PITCH DELAY & CLOUD FX",
                ::shimmerRainLabPatch,
            ),
            CuratedPatchEntry(
                "KRELL GARDEN",
                "SELF-PLAYING GENERATIVE PATCH · ZERO MANUAL NOTES",
                ::krellGardenPatch,
            ),
            CuratedPatchEntry("RACK PILOT", "LOCAL ACID VOICE + MIDI OUT · 8 LIVE SCENES", ::rackPilotPatch),
            CuratedPatchEntry("SIX SENDS", "MIDI CONTROL ONLY · CH 1 · CC 20-25", ::sixSendsPatch),
            CuratedPatchEntry("TAKE BLOOM", "LOAD WAV OR TAKE · LOOP + GRAINS ON DESK 1-4", ::takeBloomPatch),
        )

        /**
         * Curated unpatched jumping-off rigs (silent on boot, zero cables) for the SYSTEMS tab.
         */
        val PREBUILT_SYSTEMS: List<CuratedPatchEntry> = listOf(
            CuratedPatchEntry(
                "STUDIO STARTER",
                "CLASSIC SUBTRACTIVE VOICE + SEQ · BEST FIRST RACK",
                ::studioStarterUnpatchedPatch,
            ),
            CuratedPatchEntry(
                "SOLAR LAB II",
                "3-ROW 24-MODULE ALL-IN-ONE MODULAR LAB",
                ::solarLab2UnpatchedPatch,
            ),
            CuratedPatchEntry(
                "WEST COAST LAB",
                "COMPLEX DUAL OSC, LPGS, RESONATOR & FUNCTIONS",
                ::westCoastUnpatchedPatch,
            ),
            CuratedPatchEntry(
                "JUNGLE BREAKS RIG",
                "BREAKBEAT CHOPPER, ACID VOICE, OCTA·8 & DUB FX",
                ::jungleBreaksUnpatchedPatch,
            ),
            CuratedPatchEntry(
                "POLYRHYTHM STUDIO",
                "WIDE 16-STEP GRID·8, EUCL·4, DRUMS & DESK BRIDGE",
                ::polyrhythmStudioUnpatchedPatch,
            ),
        )

        val FACTORY_PRESETS: List<Pair<String, () -> PatchDocument>> = listOf(
            "STUDIO STARTER (UNPATCHED)" to ::studioStarterUnpatchedPatch,
            "STUDIO DESK JAM" to ::studioDeskJamPatch,
            "JUNGLE CHOP LAB" to ::jungleChopLabPatch,
            "SOLAR LAB II (UNPATCHED)" to ::solarLab2UnpatchedPatch,
            "JUNGLE BREAKS RIG (UNPATCHED)" to ::jungleBreaksUnpatchedPatch,
            "WEST COAST LAB (UNPATCHED)" to ::westCoastUnpatchedPatch,
            "POLYRHYTHM STUDIO (UNPATCHED)" to ::polyrhythmStudioUnpatchedPatch,
            "HARMONIC VOCODER LAB" to ::harmonicVocoderLabPatch,
            "ACID DRIFT" to ::defaultFenixPatch,
            "SHIMMER RAIN LAB" to ::shimmerRainLabPatch,
            "ANALOG BIT ENGINE" to ::analogBitEnginePatch,
            "POLYRHYTHM MATRIX" to ::polyrhythmMatrixPatch,
            "CARTESIAN HARMONY" to ::cartesianHarmonyPatch,
            "COMPU-POP JAM" to ::compuPopJamPatch,
            "ESOTERIC SYNDROME" to ::esotericSyndromePatch,
            "IMPROV LIVE RIG" to ::improvLiveRigPatch,
            "VECTOR ALIAS LAB" to ::vectorAliasLabPatch,
            "KRELL GARDEN" to ::krellGardenPatch,
            "WEST COAST PLUCK" to ::westCoastBuchlaPatch,
            "CLASSIC CV LAB" to ::doepferA100Patch,
            "CHAOS TAPE DRONE" to ::chaosTapeDronePatch,
        )

        /**
         * Default startup rig: restrained, classic unpatched starter system (silent on boot!) with
         * TWO 3U rows on Skiff A (top screen), Skiff B expansion ready, and 6 pre-bound MACR macros
         * (bottom screen opens directly to MACR).
         */
        fun studioStarterUnpatchedPatch(): PatchDocument {
            val doc = PatchDocument(name = "STUDIO STARTER")
            doc.cases += RackCase(0, "SKIFF A · STUDIO STARTER", mutableListOf(RackRow(), RackRow()))
            doc.cases += RackCase(1, "SKIFF B · EXPANSION", mutableListOf(RackRow()))

            // Skiff A, Row 1: Classic subtractive voice + stereo delay + CRT scope + Master Out
            val vco  = doc.addModuleToRow(ModuleKind.VCO_COMPLEX, 0, 0, "VCO·1").id
            val vcf  = doc.addModuleToRow(ModuleKind.VCF_SVF,     0, 0, "VCF·1").id
            val env  = doc.addModuleToRow(ModuleKind.ENV_ADSR,    0, 0, "ENV·2").id
            val vca  = doc.addModuleToRow(ModuleKind.VCA_MIX,     0, 0, "VCA·2").id
            val dly  = doc.addModuleToRow(ModuleKind.DLY_BBD,     0, 0, "DLY·1").id
            doc.addModuleToRow(ModuleKind.SCOP_CRT,               0, 0, "SCOP·2")
            doc.addModuleToRow(ModuleKind.OUT_MASTER,             0, 0, "OUT·M")

            // Skiff A, Row 2: Classic modular sequencing, clock, CV & utilities (direct vertical patching!)
            val seq  = doc.addModuleToRow(ModuleKind.SEQ_8,       0, 1, "SEQ·8").id
            doc.addModuleToRow(ModuleKind.CLK_LOGIC,              0, 1, "CLK·D")
            doc.addModuleToRow(ModuleKind.LFO_NOISE,              0, 1, "LFO·1")
            doc.addModuleToRow(ModuleKind.A156_QUANT,             0, 1, "QNT·2")
            doc.addModuleToRow(ModuleKind.A170_SLEW,              0, 1, "SLW·2")
            doc.addModuleToRow(ModuleKind.SW_MULT,                0, 1, "SM·4")
            doc.addModuleToRow(ModuleKind.UTIL_ATTEN,             0, 1, "UTIL·1")
            doc.addModuleToRow(ModuleKind.BUS_6,                  0, 1, "BUS↔B")

            // Skiff B: Ready for expansion whenever you add modules or switch bottom screen to RACK
            doc.addModuleToRow(ModuleKind.BUS_6,                  1, 0, "BUS↔A")

            // Pre-bound macros so MACR is immediately useful once patched!
            doc.macros[0].apply { name = "CUTOFF"; value = 0.56f; bindings += MacroBinding(vcf, 0, 0.08f, 0.96f) }
            doc.macros[1].apply { name = "RESO";   value = 0.48f; bindings += MacroBinding(vcf, 1, 0.0f, 0.90f) }
            doc.macros[2].apply { name = "FOLD";   value = 0.35f; bindings += MacroBinding(vco, 3, 0.0f, 0.95f) }
            doc.macros[3].apply { name = "DECAY";  value = 0.38f; bindings += MacroBinding(env, 1, 0.05f, 0.85f); bindings += MacroBinding(env, 3, 0.05f, 0.85f) }
            doc.macros[4].apply { name = "DELAY";  value = 0.34f; bindings += MacroBinding(dly, 2, 0.0f, 0.80f); bindings += MacroBinding(dly, 1, 0.10f, 0.80f) }
            doc.macros[5].apply { name = "TEMPO";  value = 0.45f; bindings += MacroBinding(seq, 0, 0.10f, 0.90f) }
            return doc
        }

        /** Audible without hardware. No MIDI device is selected by a patch. */
        fun rackPilotPatch(): PatchDocument {
            val d = PatchDocument(name = "RACK PILOT")
            d.cases += RackCase(0, "PILOT", mutableListOf(RackRow(), RackRow()))
            d.cases += RackCase(1, "MOTION", mutableListOf(RackRow(), RackRow()))
            val seq = d.addModuleToRow(ModuleKind.SEQ_8, 0, 0)
            seq.params[0] = 80f / 180f
            val send = d.addModuleToRow(ModuleKind.MIDI_SEND, 0, 0)
            val acid = d.addModuleToRow(ModuleKind.VOX_ACID, 0, 0)
            val out = d.addModuleToRow(ModuleKind.OUT_MASTER, 0, 0)
            val clock = d.addModuleToRow(ModuleKind.MIDI_SYNC, 0, 1)
            clock.params[1] = 0.6f // divide 24 PPQN into eighth notes
            clock.params[2] = 1f
            clock.params[3] = 1f
            val move = d.addModuleToRow(ModuleKind.MOD_MOVE, 0, 1)
            d.addModuleToRow(ModuleKind.MIDI_IN, 0, 1)
            d.addModuleToRow(ModuleKind.CV_SCENE, 1, 0)
            d.addModuleToRow(ModuleKind.CV_CALC, 1, 0)
            d.addModuleToRow(ModuleKind.FX_SAMPLE, 1, 1)
            d.addModuleToRow(ModuleKind.FX_GRAIN, 1, 1)
            d.addModuleToRow(ModuleKind.FX_IR, 1, 1)
            wire(d, clock.id, 0, seq.id, 0, 2)
            wire(d, clock.id, 2, seq.id, 1, 1)
            for (i in 0..1) {
                wire(d, seq.id, i, acid.id, i, i)
                wire(d, seq.id, i, send.id, i, i)
            }
            wire(d, acid.id, 0, out.id, 0, 3)
            wire(d, acid.id, 1, send.id, 4, 4)
            wire(d, move.id, 0, send.id, 3, 5)
            val labels = listOf("CUTOFF","RESO","ENV","DECAY","DRIVE","VOLUME")
            for (i in labels.indices) {
                val target = if (i == 5) out else acid
                val idx = if (i == 5) 0 else i+1
                d.macros[i] = MacroKnob(labels[i],target.params[idx],mutableListOf(MacroBinding(target.id,idx)))
            }
            d.scenes[0] = LiveScene(d.macros.map { it.value }, 0)
            for (i in 1..7) {
                val amount = i / 7f
                d.scenes[i] = LiveScene(listOf(.14f+.58f*amount,.28f+.45f*amount,
                    .24f+.64f*amount, if (i%2==0) .18f else .68f, .14f+.6f*amount,.72f),0)
            }
            return d
        }

        /** Six freely assignable CCs. No clock, notes or local synth audio. */
        fun sixSendsPatch(): PatchDocument {
            val d = PatchDocument(name = "SIX SENDS", fadeMs = 1000)
            d.cases += RackCase(0, "SENDS", mutableListOf(RackRow(), RackRow()))
            d.cases += RackCase(1, "LIVE")
            for (row in 0..1) {
                val motion = d.addModuleToRow(ModuleKind.MOD_MOVE, 0, row)
                val send = d.addModuleToRow(ModuleKind.MIDI_SEND, 0, row)
                for (lane in 0..2) {
                    val i = row * 3 + lane
                    val cc = 20 + i
                    motion.params[4 + lane] = 0f
                    send.params[1 + lane] = cc / 127f
                    wire(d, motion.id, lane, send.id, 3 + lane, i)
                    d.macros[i] = MacroKnob("CC $cc", 0f, mutableListOf(MacroBinding(motion.id, 4 + lane)))
                }
            }
            d.addModuleToRow(ModuleKind.CV_SCENE, 1, 0)
            d.addModuleToRow(ModuleKind.MIDI_IN, 1, 0)
            d.addModuleToRow(ModuleKind.MIDI_SYNC, 1, 0) // receive only
            d.scenes[0] = LiveScene(List(6) { 0f }, 0)
            for (i in 0..5) d.scenes[i+1] = LiveScene(List(6) { if (it == i) .75f else .1f }, 0)
            d.scenes[7] = LiveScene(List(6) { .5f }, 0)
            return d
        }

        /** Two stereo layers from the same take. No external MIDI or clock needed. */
        fun takeBloomPatch(): PatchDocument {
            val d = PatchDocument(name = "TAKE BLOOM", fadeMs = 2000)
            d.cases += RackCase(0, "BLOOM", mutableListOf(RackRow(), RackRow()))
            d.cases += RackCase(1, "CONTROL")
            val sample = d.addModuleToRow(ModuleKind.FX_SAMPLE, 0, 0)
            val grain = d.addModuleToRow(ModuleKind.FX_GRAIN, 0, 0)
            val desk = d.addModuleToRow(ModuleKind.PLAY_DSK4, 0, 0)
            val scan = d.addModuleToRow(ModuleKind.LFO_NOISE, 0, 1)
            val scale = d.addModuleToRow(ModuleKind.CV_CALC, 0, 1)
            d.addModuleToRow(ModuleKind.CV_SCENE, 0, 1)
            d.addModuleToRow(ModuleKind.MOD_MOVE, 1, 0)
            d.addModuleToRow(ModuleKind.FX_IR, 1, 0)
            sample.params[3] = 1f
            grain.params[5] = .84f
            scan.params[0] = .16f
            scan.params[1] = .72f
            wire(d, scan.id, 0, scale.id, 0, 4)
            wire(d, scale.id, 0, grain.id, 1, 5)
            for (i in 0..3) {
                val layer = if (i < 2) sample else grain
                wire(d, layer.id, i % 2, desk.id, i, i)
                d.desk.channels[i].apply {
                    gain = if (i < 2) .55f else .47f
                    stereoLink = i % 2 == 0
                }
            }
            fun macro(i: Int, name: String, m: ModuleInstance, param: Int, v: Float, hi: Float = 1f) {
                d.macros[i] = MacroKnob(name, v, mutableListOf(MacroBinding(m.id, param, 0f, hi)))
                m.params[param] = v * hi
            }
            macro(0, "LOOP", sample, 2, .5f)
            macro(1, "SCAN", scale, 3, .64f, .5f)
            macro(2, "POS", grain, 0, .5f)
            macro(3, "SIZE", grain, 1, .45f)
            macro(4, "PITCH", grain, 4, .25f)
            macro(5, "SPRAY", grain, 3, .24f)
            val both = d.macros.map { it.value }
            d.scenes[0] = LiveScene(both, 12) // loop only
            d.scenes[1] = LiveScene(both, 0)
            d.scenes[2] = LiveScene(both, 3)  // grains only
            d.scenes[3] = LiveScene(listOf(.25f, .5f, .35f, .72f, .75f, .15f), 0)
            d.scenes[4] = LiveScene(listOf(.5f, .08f, .25f, .82f, .5f, .12f), 3)
            d.scenes[5] = LiveScene(listOf(.25f, .72f, .6f, .16f, .5f, .8f), 0)
            d.scenes[6] = LiveScene(listOf(.75f, .6f, .5f, .32f, .25f, .3f), 0)
            d.scenes[7] = LiveScene(listOf(.25f, .95f, .5f, .8f, .25f, .5f), 0)
            return d
        }

        /** Clean blank starter skiff with just BUS·6 and OUT·M. */
        fun blankPatch(): PatchDocument {
            val doc = PatchDocument(name = "BLANK SKIFF")
            doc.cases += RackCase(0, "SKIFF A", mutableListOf(RackRow()))
            doc.cases += RackCase(1, "SKIFF B", mutableListOf(RackRow()))
            doc.addModuleToRow(ModuleKind.BUS_6, 0, 0, "BUS↔B")
            doc.addModuleToRow(ModuleKind.OUT_MASTER, 0, 0, "OUT·M")
            doc.addModuleToRow(ModuleKind.BUS_6, 1, 0, "BUS↔A")
            return doc
        }

        private fun wire(doc: PatchDocument, fm: Int, fp: Int, tm: Int, tp: Int, lane: Int) {
            doc.cables += PatchCable(doc.nextCableId++, fm, fp, tm, tp, lane)
        }

        /** Preset 1: Acid Drift (dual-screen flagship showcase with VCA, BBD Delay, Tape WAV, Keys). */
        fun defaultFenixPatch(): PatchDocument {
            val doc = PatchDocument(name = "ACID DRIFT")
            doc.cases += RackCase(0, "SKIFF A · VOICE+FX", mutableListOf(RackRow()))
            doc.cases += RackCase(1, "SKIFF B · MOD+TAPE", mutableListOf(RackRow(), RackRow()))

            // Top Display (Row 0 of Case 0)
            val vco  = doc.addModuleToRow(ModuleKind.VCO_COMPLEX, 0, 0, "VCO·1").id
            doc.setParam(vco, 0, 0.25f) // Exact C3 (-1 oct, concert A4=440!)
            val vcf  = doc.addModuleToRow(ModuleKind.VCF_SVF,     0, 0, "VCF·1").id
            val env  = doc.addModuleToRow(ModuleKind.ENV_FUNC,    0, 0, "ENV·1").id
            val vca  = doc.addModuleToRow(ModuleKind.VCA_MIX,     0, 0, "VCA·2").id
            val dly  = doc.addModuleToRow(ModuleKind.DLY_BBD,     0, 0, "DLY·1").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,       0, 0, "BUS↔B").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER,  0, 0, "OUT·M").id

            // Bottom Display Row 0: Seq + LFO + Tape WAV + Bus B
            val seq  = doc.addModuleToRow(ModuleKind.SEQ_8,       1, 0, "SEQ·8").id
            val lfo  = doc.addModuleToRow(ModuleKind.LFO_NOISE,   1, 0, "LFO·1").id
            val rec  = doc.addModuleToRow(ModuleKind.REC_WAV,     1, 0, "REC·1").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,       1, 0, "BUS↔A").id

            // Bottom Display Row 1: Keys + Fold + Util
            doc.addModuleToRow(ModuleKind.KEYS_PAD,   1, 1, "KEYS·1")
            doc.addModuleToRow(ModuleKind.FOLD_RING,  1, 1, "FOLD·1")
            doc.addModuleToRow(ModuleKind.UTIL_ATTEN, 1, 1, "UTIL·1")

            // Patch B -> Bus -> A -> Delay -> Out + Bus back to Tape WAV!
            wire(doc, seq, 0, busB, 0, 1) // Pitch -> B1
            wire(doc, seq, 1, busB, 1, 2) // Gate  -> B2
            wire(doc, lfo, 0, busB, 2, 4) // LFO   -> B3

            wire(doc, busA, 0, vco, 0, 1)
            wire(doc, busA, 1, env, 0, 2)
            wire(doc, busA, 2, vcf, 2, 4)
            wire(doc, vco,  0, vcf, 0, 0)
            wire(doc, env,  0, vcf, 1, 2)
            wire(doc, vcf,  0, vca, 0, 1)
            wire(doc, env,  0, vca, 1, 2)
            wire(doc, vca,  2, dly, 0, 0)
            wire(doc, dly,  0, outM, 0, 5)
            wire(doc, dly,  1, outM, 1, 5)
            wire(doc, dly,  0, busA, 4, 6) // Send stereo mix back to Bottom Tape REC!
            wire(doc, dly,  1, busA, 5, 6)
            wire(doc, busB, 4, rec,  0, 6)
            wire(doc, busB, 5, rec,  1, 6)
            return doc
        }

        /** Preset 2: West Coast Pluck (Thru-Zero FM + Wavefolder + Bernoulli + Spring Reverb). */
        fun westCoastBuchlaPatch(): PatchDocument {
            val doc = PatchDocument(name = "WEST COAST PLUCK")
            doc.cases += RackCase(0, "SKIFF A · PLUCK", mutableListOf(RackRow()))
            doc.cases += RackCase(1, "SKIFF B · CHANCE", mutableListOf(RackRow()))

            val vco1 = doc.addModuleToRow(ModuleKind.VCO_COMPLEX, 0, 0, "MOD·V").id
            val vco2 = doc.addModuleToRow(ModuleKind.VCO_TZFM,    0, 0, "TZFM").id
            val fold = doc.addModuleToRow(ModuleKind.FOLD_RING,   0, 0, "FOLD·1").id
            val env  = doc.addModuleToRow(ModuleKind.ENV_FUNC,    0, 0, "ENV·1").id
            val vca  = doc.addModuleToRow(ModuleKind.VCA_MIX,     0, 0, "VCA·2").id
            val rev  = doc.addModuleToRow(ModuleKind.REV_SPRING,  0, 0, "REV·1").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,       0, 0, "BUS↔B").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER,  0, 0, "OUT·M").id

            val clk  = doc.addModuleToRow(ModuleKind.CLK_LOGIC,   1, 0, "CLK·D").id
            val lfo  = doc.addModuleToRow(ModuleKind.LFO_NOISE,   1, 0, "LFO·1").id
            val qnt  = doc.addModuleToRow(ModuleKind.A156_QUANT,  1, 0, "QNT·2").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,       1, 0, "BUS↔A").id

            doc.setParam(vco1, 0, 0.62f)
            doc.setParam(vco2, 1, 0.68f)
            doc.setParam(env,  1, 0.32f)
            doc.setParam(rev,  2, 0.45f)

            wire(doc, lfo, 3, qnt, 0, 4) // S&H -> A-156 Pentatonic Quantizer
            wire(doc, clk, 4, qnt, 1, 3) // Bernoulli trig -> Quantizer sample
            wire(doc, qnt, 0, busB, 0, 1)
            wire(doc, clk, 4, busB, 1, 2)

            wire(doc, busA, 0, vco2, 0, 1)
            wire(doc, busA, 1, env,  0, 2)
            wire(doc, vco1, 2, vco2, 1, 0) // Sine -> TZFM
            wire(doc, vco2, 0, fold, 0, 0)
            wire(doc, env,  0, fold, 2, 2) // Envelope sweeps wavefolder!
            wire(doc, fold, 0, vca,  0, 7)
            wire(doc, env,  0, vca,  1, 2)
            wire(doc, vca,  2, rev,  0, 5)
            wire(doc, rev,  0, outM, 0, 5)
            wire(doc, rev,  1, outM, 1, 5)

            doc.macros[0].apply { name = "FM IDX";  value = 0.68f; bindings += MacroBinding(vco2, 1, 0.05f, 0.95f) }
            doc.macros[1].apply { name = "FOLD";    value = 0.45f; bindings += MacroBinding(fold, 0, 0.05f, 0.95f) }
            doc.macros[2].apply { name = "DECAY";   value = 0.32f; bindings += MacroBinding(env,  1, 0.06f, 0.85f) }
            doc.macros[3].apply { name = "MOD FRQ"; value = 0.62f; bindings += MacroBinding(vco1, 0, 0.15f, 0.90f) }
            doc.macros[4].apply { name = "CHANCE";  value = 0.55f; bindings += MacroBinding(clk,  2, 0.10f, 0.95f) }
            doc.macros[5].apply { name = "SPRING";  value = 0.45f; bindings += MacroBinding(rev,  2, 0.05f, 0.85f) }
            return doc
        }

        /** Preset 3: Classic CV Lab with SW·4 Sequential Switch, QNT·2 Quantizer, SLW·2 Slew & 24dB Ladder. */
        fun doepferA100Patch(): PatchDocument {
            val doc = PatchDocument(name = "CLASSIC CV LAB")
            doc.cases += RackCase(0, "CV LAB UPPER", mutableListOf(RackRow()))
            doc.cases += RackCase(1, "CV LAB LOWER", mutableListOf(RackRow()))

            val vco  = doc.addModuleToRow(ModuleKind.VCO_COMPLEX, 0, 0, "VCO·1").id
            val lad  = doc.addModuleToRow(ModuleKind.VCF_LADDER,  0, 0, "VCF·2").id
            val adsr = doc.addModuleToRow(ModuleKind.ENV_ADSR,    0, 0, "ENV·2").id
            val vca  = doc.addModuleToRow(ModuleKind.VCA_MIX,     0, 0, "VCA·2").id
            val dly  = doc.addModuleToRow(ModuleKind.DLY_BBD,     0, 0, "DLY·1").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,       0, 0, "BUS↔B").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER,  0, 0, "OUT·M").id

            val clk  = doc.addModuleToRow(ModuleKind.CLK_LOGIC,   1, 0, "CLK·D").id
            val seq  = doc.addModuleToRow(ModuleKind.SEQ_8,       1, 0, "SEQ·8").id
            val sw   = doc.addModuleToRow(ModuleKind.A151_SWITCH, 1, 0, "SW·4").id
            val qnt  = doc.addModuleToRow(ModuleKind.A156_QUANT,  1, 0, "QNT·2").id
            val slew = doc.addModuleToRow(ModuleKind.A170_SLEW,   1, 0, "SLW·2").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,       1, 0, "BUS↔A").id

            doc.setParam(qnt, 0, 4.0f) // Dorian scale
            doc.setParam(slew, 0, 0.22f)

            wire(doc, clk,  1, sw,   0, 3) // DIV4 -> A-151 clock
            wire(doc, seq,  0, sw,   3, 1) // SEQ -> CH1
            wire(doc, seq,  0, sw,   4, 1) // SEQ -> CH2
            wire(doc, sw,   0, qnt,  0, 1) // COM -> A-156
            wire(doc, qnt,  0, slew, 0, 1) // Quant -> A-170 Slew
            wire(doc, slew, 0, busB, 0, 1)
            wire(doc, seq,  1, busB, 1, 2)

            wire(doc, busA, 0, vco,  0, 1)
            wire(doc, busA, 1, adsr, 0, 2)
            wire(doc, vco,  0, lad,  0, 0)
            wire(doc, adsr, 0, lad,  1, 2)
            wire(doc, lad,  0, vca,  0, 1)
            wire(doc, adsr, 0, vca,  1, 2)
            wire(doc, vca,  2, dly,  0, 5)
            wire(doc, dly,  0, outM, 0, 5)
            wire(doc, dly,  1, outM, 1, 5)
            return doc
        }

        /** Preset 4: Evolving Chaos Tape Drone (Cross-FM + Phaser + Space Reverb + Tape Recorder). */
        fun chaosTapeDronePatch(): PatchDocument {
            val doc = PatchDocument(name = "CHAOS TAPE DRONE")
            doc.cases += RackCase(0, "SKIFF A · DRONE", mutableListOf(RackRow()))
            doc.cases += RackCase(1, "SKIFF B · TAPE",  mutableListOf(RackRow()))

            val vco1 = doc.addModuleToRow(ModuleKind.VCO_COMPLEX, 0, 0, "VCO·1").id
            val vco2 = doc.addModuleToRow(ModuleKind.VCO_TZFM,    0, 0, "VCO·2").id
            val phs  = doc.addModuleToRow(ModuleKind.VCF_LADDER,  0, 0, "PHASE").id
            val rev  = doc.addModuleToRow(ModuleKind.REV_SPRING,  0, 0, "SPACE").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,       0, 0, "BUS↔B").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER,  0, 0, "OUT·M").id

            val lfo  = doc.addModuleToRow(ModuleKind.LFO_NOISE,   1, 0, "LFO·1").id
            val util = doc.addModuleToRow(ModuleKind.UTIL_ATTEN,  1, 0, "UTIL·1").id
            val rec  = doc.addModuleToRow(ModuleKind.REC_WAV,     1, 0, "REC·1").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,       1, 0, "BUS↔A").id

            doc.setParam(vco1, 0, 0.25f)
            doc.setParam(vco2, 0, 0.37f)
            doc.setParam(vco2, 1, 0.55f)
            doc.setParam(phs,  3, 1.0f) // Phaser mode!
            doc.setParam(phs,  1, 0.72f)
            doc.setParam(rev,  3, 1.0f) // Space mode!
            doc.setParam(rev,  0, 0.82f)
            doc.setParam(rev,  2, 0.65f)
            doc.setParam(lfo,  0, 0.16f)

            wire(doc, lfo,  0, util, 0, 4)
            wire(doc, util, 0, busB, 2, 4)
            wire(doc, busA, 2, phs,  1, 4)
            wire(doc, vco1, 2, vco2, 1, 0)
            wire(doc, vco2, 0, phs,  0, 0)
            wire(doc, phs,  0, rev,  0, 1)
            wire(doc, rev,  0, outM, 0, 5)
            wire(doc, rev,  1, outM, 1, 5)
            wire(doc, rev,  0, busA, 4, 6)
            wire(doc, rev,  1, busA, 5, 6)
            wire(doc, busB, 4, rec,  0, 6)
            wire(doc, busB, 5, rec,  1, 6)
            return doc
        }

        /** Preset 2: Improv Live Rig — interconnected subsystems routed via SM·4 Switched Mults + Macros + CRT Scope. */
        fun improvLiveRigPatch(): PatchDocument {
            val doc = PatchDocument(name = "IMPROV LIVE RIG")
            doc.cases += RackCase(0, "SKIFF A · VOICES+CRT", mutableListOf(RackRow()))
            doc.cases += RackCase(1, "SKIFF B · SYSTEMS+SM4", mutableListOf(RackRow(), RackRow()))

            // Top Row: West Coast Complex Dual Osc + Dual LPG + CRT Scope + Delay + Reverb + Bus + Master
            val cxo  = doc.addModuleToRow(ModuleKind.CXO_DUAL,   0, 0, "CXO·1").id
            val lpg  = doc.addModuleToRow(ModuleKind.LPG_DUAL,   0, 0, "LPG·2").id
            val scop = doc.addModuleToRow(ModuleKind.SCOP_CRT,   0, 0, "SCOP·2").id
            val dly  = doc.addModuleToRow(ModuleKind.DLY_BBD,    0, 0, "DLY·1").id
            val rev  = doc.addModuleToRow(ModuleKind.REV_SPRING, 0, 0, "REV·1").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,      0, 0, "BUS↔B").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER, 0, 0, "OUT·M").id

            // Bottom Row 0: Interacting Generative Systems + Switched Mults + Precision Adder
            val clk  = doc.addModuleToRow(ModuleKind.CLK_LOGIC,  1, 0, "CLK·D").id
            val lfsr = doc.addModuleToRow(ModuleKind.LFSR_REG,   1, 0, "LFSR·1").id
            val qnt  = doc.addModuleToRow(ModuleKind.A156_QUANT, 1, 0, "QNT·2").id
            val add  = doc.addModuleToRow(ModuleKind.ADD_PREC,   1, 0, "ADD·P").id
            val sm1  = doc.addModuleToRow(ModuleKind.SW_MULT,    1, 0, "SM·4 A").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,      1, 0, "BUS↔A").id

            // Bottom Row 1: Quad Cascading Envelopes + Comparator + Polarizer + Second SM·4 + Mic Follower
            val qad  = doc.addModuleToRow(ModuleKind.QAD_ENV,    1, 1, "QAD·4").id
            val comp = doc.addModuleToRow(ModuleKind.COMP_RECT,  1, 1, "COMP·1").id
            val pol  = doc.addModuleToRow(ModuleKind.POL_SCALE,  1, 1, "POL·2").id
            val sm2  = doc.addModuleToRow(ModuleKind.SW_MULT,    1, 1, "SM·4 B").id
            doc.addModuleToRow(ModuleKind.MIC_ENV,               1, 1, "MIC·1")

            // Musical defaults
            doc.setParam(qnt,  0, 3.0f)  // Minor pentatonic
            doc.setParam(lfsr, 1, 0.12f) // Evolving mutation
            doc.setParam(lfsr, 4, 0.45f) // Musical 2-oct pitch span
            doc.setParam(qad,  8, 1.0f)  // Cascade ON
            doc.setParam(qad,  9, 1.0f)  // Loop ON for self-running waves!
            doc.setParam(cxo,  2, 0.28f) // FM index
            doc.setParam(cxo,  3, 0.36f) // Wavefold timbre
            doc.setParam(sm1,  0, 1.0f)  // Voice pitch active
            doc.setParam(sm1,  1, 1.0f)  // LPG ping active
            doc.setParam(sm1,  2, 0.0f)  // Cross-mod fold toggle
            doc.setParam(sm1,  3, 0.0f)  // Harmonic transpose toggle
            doc.setParam(sm2,  0, 1.0f)  // QAD cascade ping active
            doc.setParam(sm2,  1, 0.0f)  // Comparator burst active
            doc.setParam(rev,  3, 1.0f)  // Space reverb
            doc.setParam(rev,  2, 0.38f)

            // Subsystem wiring (Skiff B -> Bus B)
            wire(doc, clk,  0, lfsr, 0, 3) // Clock -> LFSR
            wire(doc, lfsr, 0, qnt,  0, 4) // LFSR DAC -> Quantizer
            wire(doc, clk,  4, qnt,  1, 3) // Bernoulli -> Quantizer sample
            wire(doc, qnt,  0, add,  0, 1) // Quantized melody -> Precision Adder
            wire(doc, sm1,  3, add,  1, 3) // Switched transpose -> Precision Adder
            wire(doc, lfsr, 2, sm1,  0, 4) // LFSR bit3 -> SM·4 A IN_A
            wire(doc, clk,  0, sm1,  1, 3) // Clock -> SM·4 A IN_B
            wire(doc, add,  0, busB, 0, 1) // Pitch -> B1
            wire(doc, clk,  4, qad,  0, 2) // Chance trig -> QAD·4 trig 1
            wire(doc, qad,  4, sm2,  0, 2) // QAD·4 Mix -> SM·4 B IN_A
            wire(doc, qad,  0, comp, 0, 7) // QAD·4 Env1 -> Comparator
            wire(doc, comp, 3, pol,  0, 7) // Rectified wave -> Polarizer
            wire(doc, pol,  0, sm2,  1, 7) // Polarized CV -> SM·4 B IN_B
            wire(doc, sm2,  0, busB, 1, 2) // Switched QAD -> B2 (LPG strike!)
            wire(doc, sm2,  2, busB, 2, 7) // Switched Pol -> B3 (CXO Fold CV!)

            // Skiff A Voice -> Dual LPG -> CRT Scope -> Delay -> Reverb -> Master Out
            wire(doc, busA, 0, cxo,  0, 1) // B1 Pitch -> CXO
            wire(doc, busA, 2, cxo,  3, 7) // B3 Mod   -> CXO Fold CV
            wire(doc, cxo,  0, lpg,  0, 0) // CXO Timbre -> LPG Ch1
            wire(doc, cxo,  3, lpg,  2, 4) // CXO RingMod -> LPG Ch2
            wire(doc, busA, 1, lpg,  1, 2) // B2 Strike  -> LPG CV1 (normals CV2!)
            wire(doc, lpg,  2, scop, 0, 6) // LPG Mix -> CRT Ch A
            wire(doc, cxo,  2, scop, 1, 0) // CXO Mod -> CRT Ch B (great for XY Lissajous!)
            wire(doc, scop, 0, dly,  0, 5) // CRT Thru A -> Delay
            wire(doc, dly,  0, rev,  0, 5)
            wire(doc, dly,  1, rev,  1, 5)
            wire(doc, rev,  0, outM, 0, 5)
            wire(doc, rev,  1, outM, 1, 5)

            // Pre-wired Steevio Performance Macros!
            doc.macros[0].apply { name = "TIMBRE";  value = 0.36f; bindings += MacroBinding(cxo, 3, 0.05f, 0.95f) }
            doc.macros[1].apply { name = "FM IDX";  value = 0.28f; bindings += MacroBinding(cxo, 2, 0.0f, 0.85f) }
            doc.macros[2].apply { name = "LPG RNG"; value = 0.48f; bindings += MacroBinding(lpg, 1, 0.10f, 0.92f); bindings += MacroBinding(lpg, 4, 0.15f, 0.95f) }
            doc.macros[3].apply { name = "MUTATE";  value = 0.12f; bindings += MacroBinding(lfsr, 1, 0.0f, 0.65f) }
            doc.macros[4].apply { name = "DELAY";   value = 0.34f; bindings += MacroBinding(dly, 2, 0.0f, 0.80f); bindings += MacroBinding(dly, 1, 0.15f, 0.82f) }
            doc.macros[5].apply { name = "SPACE";   value = 0.38f; bindings += MacroBinding(rev, 2, 0.05f, 0.85f) }
            return doc
        }

        /** Preset 3: Krell Garden — self-generating feedback patch (ENV EOC -> NOIS S&H -> Pitch, Filter, Rise/Fall + Retrig!). */
        fun krellGardenPatch(): PatchDocument {
            val doc = PatchDocument(name = "KRELL GARDEN")
            doc.cases += RackCase(0, "SKIFF A · KRELL VOICE", mutableListOf(RackRow()))
            doc.cases += RackCase(1, "SKIFF B · SELF-GEN CV", mutableListOf(RackRow()))

            val cxo  = doc.addModuleToRow(ModuleKind.CXO_DUAL,  0, 0, "CXO·1").id
            val jun  = doc.addModuleToRow(ModuleKind.VCF_JUNE,  0, 0, "JUN·6").id
            val lpg  = doc.addModuleToRow(ModuleKind.LPG_DUAL,  0, 0, "LPG·2").id
            val scop = doc.addModuleToRow(ModuleKind.SCOP_CRT,  0, 0, "SCOP·2").id
            val rev  = doc.addModuleToRow(ModuleKind.REV_SPRING,0, 0, "REV·1").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,     0, 0, "BUS↔B").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER,0, 0, "OUT·M").id

            val env  = doc.addModuleToRow(ModuleKind.ENV_FUNC,  1, 0, "ENV·1").id
            val nois = doc.addModuleToRow(ModuleKind.NOIS_SH,   1, 0, "NOIS·1").id
            val qnt  = doc.addModuleToRow(ModuleKind.A156_QUANT,1, 0, "QNT·2").id
            val phs  = doc.addModuleToRow(ModuleKind.PHS_VC,    1, 0, "PHS·1").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,     1, 0, "BUS↔A").id

            // Kickstart ENV·1 cleanly on load via param 4 + self-retrigger via EOC -> TRIG!
            doc.setParam(env, 0, 0.16f)
            doc.setParam(env, 1, 0.38f)
            doc.setParam(env, 2, 0.0f)
            doc.setParam(env, 4, 1.0f) // triggers first cycle immediately!
            doc.setParam(qnt, 0, 3.0f) // Minor pentatonic
            doc.setParam(phs, 0, 0.12f) // Slow CV-rate all-pass phase shift!
            doc.setParam(jun, 4, 2.0f) // Chorus II stereo sheen
            doc.setParam(rev, 3, 1.0f) // Space reverb
            doc.setParam(rev, 2, 0.45f)

            wire(doc, env,  1, nois, 0, 2) // EOC -> NOIS CLK_A (samples fresh random voltage each note!)
            wire(doc, env,  1, env,  0, 3) // EOC -> ENV TRIG (1-block safe Krell feedback loop!)
            wire(doc, nois, 4, qnt,  0, 4) // S&H A -> Quantizer pitch
            wire(doc, nois, 5, env,  2, 4) // T&H B -> Modulates ENV rise/fall duration!
            wire(doc, nois, 4, phs,  0, 5) // S&H A -> DC-coupled CV Phaser!
            wire(doc, qnt,  0, busB, 0, 1) // Pitch -> B1
            wire(doc, env,  0, busB, 1, 2) // Env -> B2
            wire(doc, phs,  1, busB, 2, 5) // Phase-shifted CV -> B3

            wire(doc, busA, 0, cxo,  0, 1) // B1 -> CXO Pitch
            wire(doc, busA, 2, cxo,  3, 5) // B3 -> CXO Wavefold CV
            wire(doc, cxo,  0, jun,  0, 0) // CXO -> June 6 Filter + Chorus
            wire(doc, busA, 1, jun,  1, 2) // B2 -> June 6 Cutoff CV
            wire(doc, jun,  0, lpg,  0, 1)
            wire(doc, jun,  1, lpg,  2, 1)
            wire(doc, busA, 1, lpg,  1, 2) // B2 -> Dual LPG strike
            wire(doc, lpg,  0, scop, 0, 6)
            wire(doc, lpg,  1, scop, 1, 0)
            wire(doc, scop, 0, rev,  0, 5)
            wire(doc, scop, 1, rev,  1, 5)
            wire(doc, rev,  0, outM, 0, 5)
            wire(doc, rev,  1, outM, 1, 5)

            doc.macros[0].apply { name = "RISE";   value = 0.16f; bindings += MacroBinding(env, 0, 0.02f, 0.65f) }
            doc.macros[1].apply { name = "FALL";   value = 0.38f; bindings += MacroBinding(env, 1, 0.08f, 0.85f) }
            doc.macros[2].apply { name = "CUTOFF"; value = 0.62f; bindings += MacroBinding(jun, 0, 0.15f, 0.92f) }
            doc.macros[3].apply { name = "FOLD";   value = 0.30f; bindings += MacroBinding(cxo, 3, 0.0f, 0.90f) }
            doc.macros[4].apply { name = "CV PHS"; value = 0.12f; bindings += MacroBinding(phs, 0, 0.02f, 0.55f) }
            doc.macros[5].apply { name = "SPACE";  value = 0.45f; bindings += MacroBinding(rev, 2, 0.05f, 0.85f) }
            return doc
        }

        /** Preset: Vector Alias Lab — 2D Joystick Axis Generator + Aliasing Digital/Chord Osc + Physics Pendulum LFO + Comb + SEM-12 + DIO-18 + Tuner. */
        fun vectorAliasLabPatch(): PatchDocument {
            val doc = PatchDocument(name = "VECTOR ALIAS LAB")
            doc.cases += RackCase(0, "SKIFF A · ALIAS+FILT", mutableListOf(RackRow()))
            doc.cases += RackCase(1, "SKIFF B · JOY+CHAOS", mutableListOf(RackRow()))

            val alis = doc.addModuleToRow(ModuleKind.ALIS_OSC, 0, 0, "ALIS·1").id
            val sem  = doc.addModuleToRow(ModuleKind.VCF_SEM,  0, 0, "SEM·12").id
            val dio  = doc.addModuleToRow(ModuleKind.VCF_DIO,  0, 0, "DIO·18").id
            val comb = doc.addModuleToRow(ModuleKind.COMB_1,   0, 0, "COMB·1").id
            val crsh = doc.addModuleToRow(ModuleKind.CRSH_1,   0, 0, "CRSH·1").id
            val mtx  = doc.addModuleToRow(ModuleKind.MTX_3,    0, 0, "MTX·3").id
            val tun  = doc.addModuleToRow(ModuleKind.TUN_1,    0, 0, "TUN·1").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,    0, 0, "BUS↔B").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER, 0, 0, "OUT·M").id

            val joy  = doc.addModuleToRow(ModuleKind.JOY_AXIS, 1, 0, "JOY·1").id
            val wobl = doc.addModuleToRow(ModuleKind.WOBL_LFO, 1, 0, "WOBL·1").id
            val brst = doc.addModuleToRow(ModuleKind.BRST_1,   1, 0, "BRST·1").id
            val shft = doc.addModuleToRow(ModuleKind.SHFT_4,   1, 0, "SHFT·4").id
            val qnt  = doc.addModuleToRow(ModuleKind.A156_QUANT, 1, 0, "QNT·2").id
            val slop = doc.addModuleToRow(ModuleKind.SLOP_2,   1, 0, "SLOP·2").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,    1, 0, "BUS↔A").id

            doc.setParam(alis, 4, 1.0f) // CHORD mode
            doc.setParam(alis, 1, 0.45f)
            doc.setParam(qnt,  0, 3.0f) // Minor pentatonic
            doc.setParam(brst, 4, 1.0f)

            wire(doc, wobl, 0, joy,  0, 4) // Pendulum X -> JOY X CV
            wire(doc, wobl, 1, joy,  1, 4) // Pendulum Y -> JOY Y CV
            wire(doc, wobl, 2, brst, 0, 3) // Pendulum trig -> Bouncing Burst
            wire(doc, joy,  5, qnt,  0, 6) // JOY X -> Quantizer
            wire(doc, wobl, 2, shft, 1, 3) // Clock -> Analog Shift Register
            wire(doc, qnt,  0, shft, 0, 1) // Quantized -> Shift Reg
            wire(doc, shft, 0, busB, 0, 1) // S1 pitch -> B1
            wire(doc, joy,  0, busB, 1, 6) // JOY North -> B2 (SEM morph)
            wire(doc, joy,  4, busB, 2, 6) // JOY Radial -> B3 (ALIS sample rate!)
            wire(doc, brst, 0, busB, 3, 3) // Burst -> B4 (Comb pluck!)
            wire(doc, slop, 1, busB, 4, 2) // Slope2 -> B5 (DIO cutoff CV)

            wire(doc, busA, 0, alis, 0, 1)
            wire(doc, busA, 2, alis, 1, 6)
            wire(doc, busA, 0, comb, 1, 1)
            wire(doc, busA, 3, comb, 0, 3)
            wire(doc, alis, 0, tun,  0, 0) // Monitor ALIS pitch live in TUN·1!
            wire(doc, tun,  0, sem,  0, 0)
            wire(doc, busA, 1, sem,  2, 6)
            wire(doc, alis, 1, dio,  0, 0)
            wire(doc, busA, 4, dio,  1, 2)
            wire(doc, comb, 0, crsh, 0, 5)
            wire(doc, sem,  0, mtx,  0, 1)
            wire(doc, dio,  0, mtx,  1, 3)
            wire(doc, crsh, 0, mtx,  2, 7)
            wire(doc, mtx,  0, outM, 0, 5)
            wire(doc, mtx,  1, outM, 1, 5)

            doc.macros[0].apply { name = "SRATE";  value = 0.45f; bindings += MacroBinding(alis, 1, 0.05f, 0.95f) }
            doc.macros[1].apply { name = "CHORD";  value = 0.35f; bindings += MacroBinding(alis, 3, 0.0f, 1.0f) }
            doc.macros[2].apply { name = "MORPH";  value = 0.20f; bindings += MacroBinding(sem,  2, 0.0f, 1.0f) }
            doc.macros[3].apply { name = "CHAOS";  value = 0.55f; bindings += MacroBinding(wobl, 1, 0.05f, 0.95f) }
            doc.macros[4].apply { name = "COMB";   value = 0.80f; bindings += MacroBinding(comb, 3, 0.0f, 1.0f) }
            doc.macros[5].apply { name = "CRUSH";  value = 0.55f; bindings += MacroBinding(crsh, 0, 0.05f, 0.95f) }
            return doc
        }

        /** Wave 5 Preset A: Vintage CR-78/MiniPops Compu-Box rhythm section + ACID·3 bass + PLUK·1 melody! */
        fun compuPopJamPatch(): PatchDocument {
            val doc = PatchDocument(name = "COMPU-POP JAM")
            doc.cases += RackCase(0, "SKIFF A · VOX+DRUMS", mutableListOf(RackRow(), RackRow()))
            doc.cases += RackCase(1, "SKIFF B · CLOCK+SEQ", mutableListOf(RackRow()))

            // Row 1: Complete voices + mixer + stereo delay + Master Out
            val acid = doc.addModuleToRow(ModuleKind.VOX_ACID,   0, 0, "ACID·3").id
            val pluk = doc.addModuleToRow(ModuleKind.VOX_PLUK,   0, 0, "PLUK·1").id
            val mix  = doc.addModuleToRow(ModuleKind.MIX_4,      0, 0, "MIX·4").id
            val dly  = doc.addModuleToRow(ModuleKind.DLY_BBD,    0, 0, "DLY·1").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER, 0, 0, "OUT·M").id

            // Row 2: Esoteric Vintage Compu-Box drums (POP·K + MTL·78 + MINI·P)
            val popk = doc.addModuleToRow(ModuleKind.DRM_POPK,   0, 1, "POP·K").id
            val mtl  = doc.addModuleToRow(ModuleKind.DRM_MTL78,  0, 1, "MTL·78").id
            val mini = doc.addModuleToRow(ModuleKind.DRM_MINIP,  0, 1, "MINI·P").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,      0, 1, "BUS↔B").id

            // Skiff B: Euclidean polyrhythm + Acid sequencer + Clock
            val seq  = doc.addModuleToRow(ModuleKind.SEQ_8,      1, 0, "SEQ·8").id
            val eucl = doc.addModuleToRow(ModuleKind.EUCL_4,     1, 0, "EUCL·4").id
            val clk  = doc.addModuleToRow(ModuleKind.CLK_LOGIC,  1, 0, "CLK·D").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,      1, 0, "BUS↔A").id

            doc.setParam(seq, 0, 0.46f) // ~123 BPM
            doc.setParam(eucl, 0, 4f); doc.setParam(eucl, 1, 16f) // Ch1: Kick 4/16
            doc.setParam(eucl, 2, 7f); doc.setParam(eucl, 3, 16f) // Ch2: Bongo/Hat 7/16
            doc.setParam(eucl, 4, 3f); doc.setParam(eucl, 5, 16f) // Ch3: Guiro/Quijada 3/16
            doc.setParam(eucl, 6, 5f); doc.setParam(eucl, 7, 16f) // Ch4: Pluck/Snare 5/16

            // Clock & triggers over Bus B -> Bus A
            wire(doc, seq,  1, eucl, 0, 3)
            wire(doc, seq,  1, clk,  0, 3)
            wire(doc, seq,  0, busB, 0, 1) // Pitch -> B1
            wire(doc, seq,  1, busB, 1, 2) // Gate  -> B2
            wire(doc, eucl, 0, busB, 2, 3) // Kick  -> B3
            wire(doc, eucl, 1, busB, 3, 4) // Hat   -> B4
            wire(doc, eucl, 2, busB, 4, 6) // Guiro -> B5
            wire(doc, eucl, 3, busB, 5, 0) // Pluck -> B6

            // Voices & Drums on Skiff A
            wire(doc, busA, 0, acid, 0, 1); wire(doc, busA, 1, acid, 1, 2)
            wire(doc, busA, 0, pluk, 0, 1); wire(doc, busA, 5, pluk, 1, 0)
            wire(doc, busA, 2, popk, 0, 3); wire(doc, busA, 3, popk, 1, 4); wire(doc, busA, 4, popk, 2, 6)
            wire(doc, busA, 3, mtl,  0, 4); wire(doc, busA, 5, mtl,  1, 0); wire(doc, busA, 4, mtl,  2, 6)
            wire(doc, busA, 2, mini, 0, 3); wire(doc, busA, 5, mini, 1, 0); wire(doc, busA, 4, mini, 2, 6)

            wire(doc, acid, 0, mix,  0, 4)
            wire(doc, pluk, 0, dly,  0, 0)
            wire(doc, dly,  0, mix,  1, 0)
            wire(doc, popk, 0, mix,  2, 3)
            wire(doc, mtl,  0, mix,  3, 7)
            wire(doc, mini, 0, mix,  3, 3)
            wire(doc, mix,  0, outM, 0, 5)
            wire(doc, mix,  1, outM, 1, 5)

            doc.macros[0].apply { name = "ACID CUT"; value = 0.35f; bindings += MacroBinding(acid, 1, 0.08f, 0.92f) }
            doc.macros[1].apply { name = "ACID RES"; value = 0.68f; bindings += MacroBinding(acid, 2, 0.15f, 0.95f) }
            doc.macros[2].apply { name = "PLUK DMP"; value = 0.72f; bindings += MacroBinding(pluk, 1, 0.15f, 0.96f) }
            doc.macros[3].apply { name = "GUIRO";    value = 0.55f; bindings += MacroBinding(mtl,  3, 0.10f, 0.95f) }
            doc.macros[4].apply { name = "POP AGE";  value = 0.38f; bindings += MacroBinding(mini, 5, 0.0f, 1.0f) }
            doc.macros[5].apply { name = "TEMPO";    value = 0.46f; bindings += MacroBinding(seq,  0, 0.12f, 0.88f) }
            return doc
        }

        /** Wave 5 Preset B: Paraphonic DRON·3 + Vocal FORM·1 + BELL·2 + ZAP·1/CLNG·1/BONG·2! */
        fun esotericSyndromePatch(): PatchDocument {
            val doc = PatchDocument(name = "ESOTERIC SYNDROME")
            doc.cases += RackCase(0, "SKIFF A · SYNTH+PERC", mutableListOf(RackRow(), RackRow()))
            doc.cases += RackCase(1, "SKIFF B · MOD+SEQ", mutableListOf(RackRow()))

            val dron = doc.addModuleToRow(ModuleKind.VOX_DRON,   0, 0, "DRON·3").id
            val form = doc.addModuleToRow(ModuleKind.VOX_FORM,   0, 0, "FORM·1").id
            val bell = doc.addModuleToRow(ModuleKind.VOX_BELL,   0, 0, "BELL·2").id
            val rev  = doc.addModuleToRow(ModuleKind.REV_SPRING, 0, 0, "REV·1").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER, 0, 0, "OUT·M").id
            doc.setParam(outM, 0, .27f) // Leave headroom for the sources summed at OUT.

            val chip = doc.addModuleToRow(ModuleKind.VOX_CHIP,   0, 1, "CHIP·4").id
            val zap  = doc.addModuleToRow(ModuleKind.DRM_ZAP,    0, 1, "ZAP·1").id
            val clng = doc.addModuleToRow(ModuleKind.DRM_CLNG,   0, 1, "CLNG·1").id
            val bong = doc.addModuleToRow(ModuleKind.DRM_BONG,   0, 1, "BONG·2").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,      0, 1, "BUS↔B").id

            val seq  = doc.addModuleToRow(ModuleKind.SEQ_8,      1, 0, "SEQ·8").id
            val wobl = doc.addModuleToRow(ModuleKind.WOBL_LFO,   1, 0, "WOBL·1").id
            val clk  = doc.addModuleToRow(ModuleKind.CLK_LOGIC,  1, 0, "CLK·D").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,      1, 0, "BUS↔A").id

            wire(doc, seq,  1, clk,  0, 3)
            wire(doc, seq,  0, busB, 0, 1) // Pitch -> B1
            wire(doc, seq,  1, busB, 1, 2) // Gate  -> B2
            wire(doc, clk,  0, busB, 2, 3) // /2    -> B3
            wire(doc, clk,  1, busB, 3, 4) // /4    -> B4
            wire(doc, wobl, 0, busB, 4, 6) // Chaos -> B5

            wire(doc, busA, 4, form, 2, 6) // Wobble morphs vocal vowel A-E-I-O-U!
            wire(doc, busA, 0, bell, 0, 1); wire(doc, busA, 2, bell, 1, 3)
            wire(doc, busA, 0, chip, 0, 1); wire(doc, busA, 3, chip, 1, 4)
            wire(doc, busA, 3, zap,  0, 2)
            wire(doc, busA, 2, bong, 0, 0); wire(doc, busA, 1, bong, 1, 0)
            wire(doc, busA, 3, clng, 0, 7)

            wire(doc, dron, 0, outM, 0, 5); wire(doc, dron, 1, outM, 1, 5)
            wire(doc, form, 0, rev,  0, 2); wire(doc, bell, 0, rev,  1, 6)
            wire(doc, chip, 0, rev,  0, 1)
            wire(doc, rev,  0, outM, 0, 5); wire(doc, rev,  1, outM, 1, 5)
            wire(doc, zap,  0, outM, 0, 2); wire(doc, bong, 0, outM, 1, 0)
            wire(doc, clng, 0, outM, 0, 7)

            doc.macros[0].apply { name = "VOWEL";  value = 0.25f; bindings += MacroBinding(form, 1, 0.0f, 1.0f) }
            doc.macros[1].apply { name = "DRONE";  value = 0.55f; bindings += MacroBinding(dron, 3, 0.08f, 0.95f) }
            doc.macros[2].apply { name = "BELL FM";value = 0.58f; bindings += MacroBinding(bell, 2, 0.05f, 1.0f) }
            doc.macros[3].apply { name = "ZAP SWP";value = 0.72f; bindings += MacroBinding(zap,  1, 0.05f, 0.95f) }
            doc.macros[4].apply { name = "CLANG";  value = 0.62f; bindings += MacroBinding(clng, 1, 0.0f, 1.0f) }
            doc.macros[5].apply { name = "SPACE";  value = 0.55f; bindings += MacroBinding(rev,  2, 0.0f, 0.90f) }
            return doc
        }

        /** Wave 6 Preset A: Polyrhythm Matrix (GRID·8 + POLY·6 + SWNG·4 + DUAL·8 + CURV·8 + ACID·3 + Drums). */
        fun polyrhythmMatrixPatch(): PatchDocument {
            val doc = PatchDocument(name = "POLYRHYTHM MATRIX")
            doc.cases += RackCase(0, "SKIFF A · SEQ+CLOCK", mutableListOf(RackRow(), RackRow()))
            doc.cases += RackCase(1, "SKIFF B · VOX+DRUMS", mutableListOf(RackRow()))

            // Skiff A Row 0: SWNG·4 -> POLY·6 -> GRID·8 + BUS
            val swng = doc.addModuleToRow(ModuleKind.CLK_SWNG4,  0, 0, "SWNG·4").id
            val poly = doc.addModuleToRow(ModuleKind.CLK_POLY6,  0, 0, "POLY·6").id
            val grid = doc.addModuleToRow(ModuleKind.SEQ_GRID8,  0, 0, "GRID·8").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,      0, 0, "BUS↔B").id

            // Skiff A Row 1: DUAL·8 + CURV·8 + ACID·3 + MIX·4 + OUT·M
            val dual = doc.addModuleToRow(ModuleKind.SEQ_DUAL8,  0, 1, "LANE·8").id
            val curv = doc.addModuleToRow(ModuleKind.MOD_CURV8,  0, 1, "CURV·8").id
            val acid = doc.addModuleToRow(ModuleKind.VOX_ACID,   0, 1, "ACID·3").id
            val mix  = doc.addModuleToRow(ModuleKind.MIX_4,      0, 1, "MIX·4").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER, 0, 1, "OUT·M").id

            // Skiff B Row 0: Drum voices + Bus B
            val popk = doc.addModuleToRow(ModuleKind.DRM_POPK,   1, 0, "POP·K").id
            val mtl  = doc.addModuleToRow(ModuleKind.DRM_MTL78,  1, 0, "MTL·78").id
            val bong = doc.addModuleToRow(ModuleKind.DRM_BONG,   1, 0, "BONG·2").id
            val dly  = doc.addModuleToRow(ModuleKind.DLY_BBD,    1, 0, "DLY·1").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,      1, 0, "BUS↔A").id

            // Polymetric groove!
            doc.setParam(grid, 11, 12f) // CH3 hats = 12 steps polymeter
            doc.setParam(grid, 12, 10f) // CH4 bongo = 10 steps polymeter

            // Clocking
            wire(doc, swng, 0, poly, 0, 3) // Straight clock -> POLY·6
            wire(doc, swng, 1, grid, 0, 3) // Swung clock -> GRID·8
            wire(doc, swng, 3, poly, 2, 2) // Accent -> POLY·6 MOD (rotates clock ratios!)
            wire(doc, poly, 0, dual, 0, 1) // POLY 1x -> DUAL·8 CLK
            wire(doc, poly, 3, curv, 0, 5) // POLY /3 -> CURV·8 motion CLK

            // Acid bassline from DUAL·8 + CURV·8 filter sweep
            wire(doc, dual, 0, acid, 0, 1) // Row A -> V/O
            wire(doc, dual, 2, acid, 1, 2) // TR1 -> GATE
            wire(doc, dual, 3, acid, 2, 3) // TR2 -> ACCENT
            wire(doc, curv, 0, acid, 3, 5) // Motion Curve -> CUT CV

            // Send drum triggers to Skiff B over Bus 1..4, audio returns on Bus 5..6
            wire(doc, grid, 0, busA, 0, 3) // T1 Kick -> B1
            wire(doc, grid, 2, busA, 1, 4) // T3 Hat -> B2
            wire(doc, grid, 3, busA, 2, 6) // T4 Bongo -> B3
            wire(doc, grid, 4, busA, 3, 2) // T5 Guiro -> B4

            wire(doc, busB, 0, popk, 0, 3); wire(doc, busB, 2, popk, 1, 6)
            wire(doc, busB, 1, mtl,  0, 4); wire(doc, busB, 3, mtl,  2, 2)
            wire(doc, busB, 2, bong, 0, 0); wire(doc, busB, 3, bong, 1, 0)
            wire(doc, popk, 0, busB, 4, 3); wire(doc, mtl,  0, busB, 4, 4)
            wire(doc, bong, 0, dly,  0, 0); wire(doc, dly,  0, busB, 5, 5)

            // Final stereo mix on Skiff A
            wire(doc, acid, 0, mix, 0, 4)
            wire(doc, busA, 4, mix, 1, 3)
            wire(doc, busA, 5, mix, 2, 5)
            wire(doc, mix,  0, outM, 0, 5)
            wire(doc, mix,  1, outM, 1, 5)

            doc.macros[0].apply { name = "SWING";   value = 0.35f; bindings += MacroBinding(swng, 2, 0.0f, 1.0f) }
            doc.macros[1].apply { name = "PHASE";   value = 0.00f; bindings += MacroBinding(poly, 2, 0.0f, 0.9f) }
            doc.macros[2].apply { name = "ACID CUT";value = 0.32f; bindings += MacroBinding(acid, 1, 0.08f, 0.92f) }
            doc.macros[3].apply { name = "CURV SM"; value = 0.65f; bindings += MacroBinding(curv, 1, 0.0f, 1.0f) }
            doc.macros[4].apply { name = "DELAY";   value = 0.34f; bindings += MacroBinding(dly,  2, 0.0f, 0.80f) }
            doc.macros[5].apply { name = "TEMPO";   value = 0.45f; bindings += MacroBinding(swng, 0, 0.12f, 0.88f) }
            return doc
        }

        /** Wave 6 Preset B: Cartesian Harmony (CART·4 + PROG·4 + CHRD·3 + TURG·1 + MARK·1 + QUAD·L). */
        fun cartesianHarmonyPatch(): PatchDocument {
            val doc = PatchDocument(name = "CARTESIAN HARMONY")
            doc.cases += RackCase(0, "SKIFF A · HARMONY", mutableListOf(RackRow(), RackRow()))
            doc.cases += RackCase(1, "SKIFF B · VOICES", mutableListOf(RackRow()))

            // Skiff A Row 0: POLY·6 + CART·4 + PROG·4 + CHRD·3
            val poly = doc.addModuleToRow(ModuleKind.CLK_POLY6,  0, 0, "POLY·6").id
            val cart = doc.addModuleToRow(ModuleKind.SEQ_CART4,  0, 0, "CART·4").id
            val prog = doc.addModuleToRow(ModuleKind.CV_PROG4,   0, 0, "PROG·4").id
            val chrd = doc.addModuleToRow(ModuleKind.CV_CHRD3,   0, 0, "CHRD·3").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,      0, 0, "BUS↔B").id

            // Skiff A Row 1: TURG·1 + MARK·1 + QUAD·L + PLUK·1 + OUT·M
            val turg = doc.addModuleToRow(ModuleKind.SEQ_TURG1,  0, 1, "TURG·1").id
            val mark = doc.addModuleToRow(ModuleKind.SEQ_MARK1,  0, 1, "MARK·1").id
            val quad = doc.addModuleToRow(ModuleKind.MOD_QUADL,  0, 1, "QUAD·L").id
            val pluk = doc.addModuleToRow(ModuleKind.VOX_PLUK,   0, 1, "PLUK·1").id
            val rev  = doc.addModuleToRow(ModuleKind.REV_SPRING, 0, 1, "REV·1").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER, 0, 1, "OUT·M").id

            // Skiff B Row 0: BELL·2 + DRON·3 + MIX·4 + BUS
            val bell = doc.addModuleToRow(ModuleKind.VOX_BELL,   1, 0, "BELL·2").id
            val dron = doc.addModuleToRow(ModuleKind.VOX_DRON,   1, 0, "DRON·3").id
            val mix  = doc.addModuleToRow(ModuleKind.MIX_4,      1, 0, "MIX·4").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,      1, 0, "BUS↔A").id

            doc.setParam(rev, 3, 1.0f) // Space reverb mode
            doc.setParam(rev, 2, 0.45f)

            // Polymetric clocks drive Cartesian X/Y, Chord Progression, Turing Loop & Markov Walker
            wire(doc, poly, 0, cart, 0, 3) // 1x -> CART X
            wire(doc, poly, 3, cart, 1, 4) // /3 -> CART Y
            wire(doc, poly, 1, prog, 0, 1) // /2 -> PROG·4 CLK
            wire(doc, poly, 2, turg, 0, 4) // 2x -> TURG·1 CLK
            wire(doc, poly, 4, mark, 0, 5) // 3x -> MARK·1 CLK

            // Harmonizer follows CART·4 transposed by PROG·4 chord root!
            wire(doc, cart, 0, chrd, 0, 1)
            wire(doc, prog, 0, chrd, 2, 1)
            wire(doc, chrd, 0, pluk, 0, 0) // Root -> PLUK·1
            wire(doc, cart, 1, pluk, 1, 2) // Gate -> PLUK·1
            wire(doc, quad, 0, pluk, 2, 4) // Quad LFO 0° -> Pluck damping

            // Send harmony & Markov/Turing over Bus A -> Skiff B voices
            wire(doc, chrd, 1, busA, 0, 1) // Harm 1 -> B1
            wire(doc, turg, 1, busA, 1, 2) // Turing Gate -> B2
            wire(doc, prog, 0, busA, 2, 6) // Chord Root -> B3 (Dron)
            wire(doc, quad, 1, busA, 3, 4) // Quad LFO 90° -> B4

            wire(doc, busB, 0, bell, 0, 1)
            wire(doc, busB, 1, bell, 1, 2)
            wire(doc, busB, 3, bell, 2, 4)
            wire(doc, busB, 2, dron, 0, 6)
            wire(doc, busB, 3, dron, 2, 4)
            wire(doc, bell, 0, mix,  0, 6)
            wire(doc, dron, 0, mix,  1, 5)
            wire(doc, mix,  0, busB, 4, 5)
            wire(doc, mix,  1, busB, 5, 5)

            // Space mix out
            wire(doc, pluk, 0, rev, 0, 0)
            wire(doc, busA, 4, rev, 0, 5)
            wire(doc, busA, 5, rev, 1, 5)
            wire(doc, rev,  0, outM, 0, 5)
            wire(doc, rev,  1, outM, 1, 5)

            doc.macros[0].apply { name = "TURG LCK"; value = 0.88f; bindings += MacroBinding(turg, 0, 0.0f, 1.0f) }
            doc.macros[1].apply { name = "GRAVITY";  value = 0.55f; bindings += MacroBinding(mark, 0, 0.0f, 1.0f) }
            doc.macros[2].apply { name = "QUAD RT";  value = 0.38f; bindings += MacroBinding(quad, 0, 0.05f, 0.85f) }
            doc.macros[3].apply { name = "PLUK DMP"; value = 0.72f; bindings += MacroBinding(pluk, 1, 0.15f, 0.96f) }
            doc.macros[4].apply { name = "SPACE";    value = 0.45f; bindings += MacroBinding(rev,  2, 0.05f, 0.90f) }
            doc.macros[5].apply { name = "TEMPO";    value = 0.45f; bindings += MacroBinding(poly, 0, 0.12f, 0.88f) }
            return doc
        }

        /** Wave 7 Preset A: Shimmer Rain Lab (RESO·3 + RAIN·8 + CLUD·1 + GRAN·1 + TAPE·3 + CHAO·1). */
        fun shimmerRainLabPatch(): PatchDocument {
            val doc = PatchDocument(name = "SHIMMER RAIN LAB")
            doc.cases += RackCase(0, "SKIFF A · MODAL+CLOUD", mutableListOf(RackRow(), RackRow()))
            doc.cases += RackCase(1, "SKIFF B · MOD+CLOCK", mutableListOf(RackRow()))

            // Row 0: RESO·3 -> RAIN·8 -> CLUD·1 -> OUT·M
            val reso = doc.addModuleToRow(ModuleKind.VOX_RESO3,  0, 0, "RESO·3").id
            val rain = doc.addModuleToRow(ModuleKind.FX_RAIN8,   0, 0, "RAIN·8").id
            val clud = doc.addModuleToRow(ModuleKind.FX_CLUD1,   0, 0, "CLUD·1").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER, 0, 0, "OUT·M").id

            // Row 1: PLUK·1 -> GRAN·1 -> TAPE·3 + MIX·4 + BUS
            val pluk = doc.addModuleToRow(ModuleKind.VOX_PLUK,   0, 1, "PLUK·1").id
            val gran = doc.addModuleToRow(ModuleKind.FX_GRAN1,   0, 1, "GRAN·1").id
            val tape = doc.addModuleToRow(ModuleKind.FX_TAPE3,   0, 1, "TAPE·3").id
            val mix  = doc.addModuleToRow(ModuleKind.MIX_4,      0, 1, "MIX·4").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,      0, 1, "BUS↔B").id

            // Skiff B: POLY·6 + TURG·1 + CHAO·1 + SH·2 + BUS
            val poly = doc.addModuleToRow(ModuleKind.CLK_POLY6,  1, 0, "POLY·6").id
            val turg = doc.addModuleToRow(ModuleKind.SEQ_TURG1,  1, 0, "TURG·1").id
            val chao = doc.addModuleToRow(ModuleKind.MOD_CHAO1,  1, 0, "CHAO·1").id
            val sh2  = doc.addModuleToRow(ModuleKind.CV_SH2,     1, 0, "SH·2").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,      1, 0, "BUS↔A").id

            doc.setParam(rain, 2, 0.79f) // +7 st (perfect fifth shimmer feedback!)
            doc.setParam(clud, 2, 0.45f) // lush +1 oct cloud shimmer
            doc.setParam(gran, 3, 0.75f) // +6 st grain sparkles

            wire(doc, poly, 0, turg, 0, 3)
            wire(doc, poly, 1, sh2,  1, 4) // /2 triggers S&H A (noise)
            wire(doc, turg, 0, busB, 0, 1) // Pitch -> B1
            wire(doc, turg, 1, busB, 1, 2) // Gate -> B2
            wire(doc, poly, 0, busB, 2, 3) // Clock -> B3
            wire(doc, chao, 0, busB, 3, 2) // Chaos X -> B4
            wire(doc, chao, 2, busB, 4, 6) // Chaos Z -> B5
            wire(doc, poly, 3, busB, 5, 4) // /3 trig -> B6

            wire(doc, busA, 1, reso, 0, 2); wire(doc, busA, 0, reso, 1, 1); wire(doc, busA, 3, reso, 2, 2)
            wire(doc, busA, 0, pluk, 0, 1); wire(doc, busA, 5, pluk, 1, 4)

            wire(doc, reso, 0, rain, 0, 0); wire(doc, reso, 1, rain, 1, 0); wire(doc, busA, 2, rain, 2, 3)
            wire(doc, rain, 0, clud, 0, 5); wire(doc, rain, 1, clud, 1, 5); wire(doc, busA, 4, clud, 2, 6)
            wire(doc, pluk, 0, gran, 0, 0); wire(doc, busA, 3, gran, 2, 2)
            wire(doc, gran, 0, tape, 0, 1); wire(doc, gran, 1, tape, 1, 1)

            wire(doc, clud, 0, mix, 0, 6); wire(doc, clud, 1, mix, 1, 6)
            wire(doc, tape, 0, mix, 2, 5); wire(doc, tape, 1, mix, 3, 5)
            wire(doc, mix,  0, outM, 0, 5); wire(doc, mix, 1, outM, 1, 5)

            doc.macros[0].apply { name = "RAIN FB";  value = 0.48f; bindings += MacroBinding(rain, 1, 0.05f, 0.90f) }
            doc.macros[1].apply { name = "SHIMMER";  value = 0.45f; bindings += MacroBinding(clud, 2, 0.0f, 0.85f) }
            doc.macros[2].apply { name = "GRAN POS"; value = 0.25f; bindings += MacroBinding(gran, 0, 0.0f, 1.0f) }
            doc.macros[3].apply { name = "RESO STR"; value = 0.25f; bindings += MacroBinding(reso, 1, 0.0f, 0.95f) }
            doc.macros[4].apply { name = "TAPE WOB"; value = 0.28f; bindings += MacroBinding(tape, 2, 0.0f, 0.95f) }
            doc.macros[5].apply { name = "TEMPO";    value = 0.45f; bindings += MacroBinding(poly, 0, 0.12f, 0.88f) }
            return doc
        }

        /** Wave 7 Preset B: Analog Bit Engine (VCO·1 -> FDIV·2 + ALU·8 + SH·2 + CHAO·1 + RAIN·8 Comb!). */
        fun analogBitEnginePatch(): PatchDocument {
            val doc = PatchDocument(name = "ANALOG BIT ENGINE")
            doc.cases += RackCase(0, "SKIFF A · BIT+SUB", mutableListOf(RackRow(), RackRow()))
            doc.cases += RackCase(1, "SKIFF B · COMPUTER", mutableListOf(RackRow()))

            val vco  = doc.addModuleToRow(ModuleKind.VCO_COMPLEX, 0, 0, "VCO·1").id
            val fdiv = doc.addModuleToRow(ModuleKind.OSC_FDIV2,   0, 0, "FDIV·2").id
            val vcf  = doc.addModuleToRow(ModuleKind.VCF_DIO,     0, 0, "DIO·18").id
            val rain = doc.addModuleToRow(ModuleKind.FX_RAIN8,    0, 0, "RAIN·8").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER,  0, 0, "OUT·M").id
            doc.setParam(outM, 0, .58f) // Leave headroom for the sources summed at OUT.

            val grid = doc.addModuleToRow(ModuleKind.SEQ_GRID8,   0, 1, "GRID·8").id
            val popk = doc.addModuleToRow(ModuleKind.DRM_POPK,    0, 1, "POP·K").id
            val clng = doc.addModuleToRow(ModuleKind.DRM_CLNG,    0, 1, "CLNG·1").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,       0, 1, "BUS↔B").id

            val sh2  = doc.addModuleToRow(ModuleKind.CV_SH2,      1, 0, "SH·2").id
            val alu  = doc.addModuleToRow(ModuleKind.CV_ALU8,     1, 0, "ALU·8").id
            val qnt  = doc.addModuleToRow(ModuleKind.A156_QUANT,  1, 0, "QNT·2").id
            val chao = doc.addModuleToRow(ModuleKind.MOD_CHAO1,   1, 0, "CHAO·1").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,       1, 0, "BUS↔A").id

            doc.setParam(rain, 7, 1.0f) // Comb Resonator mode!
            doc.setParam(rain, 4, 0.38f)

            // GRID·8 clocks computer on Skiff B
            wire(doc, grid, 0, popk, 0, 3)
            wire(doc, grid, 2, clng, 0, 7)
            wire(doc, grid, 0, busA, 0, 3) // Clock -> B1
            wire(doc, grid, 1, busA, 1, 2) // Accent -> B2

            wire(doc, busB, 0, sh2, 1, 3)  // S&H A clock
            wire(doc, chao, 0, sh2, 2, 2); wire(doc, busB, 1, sh2, 3, 2) // T&H B tracks Chaos X
            wire(doc, sh2,  0, alu, 0, 4); wire(doc, chao, 1, alu, 1, 2); wire(doc, busB, 0, alu, 2, 3)
            wire(doc, alu,  0, qnt, 0, 6); wire(doc, busB, 0, qnt, 1, 3)
            wire(doc, qnt,  0, busB, 2, 1) // Quantized ALU melody -> B3
            wire(doc, alu,  0, busB, 3, 6) // Raw Rungler CV -> B4 (modulates FDIV!)
            wire(doc, chao, 2, busB, 4, 2) // Chaos Z -> B5 (filter sweep)

            wire(doc, busA, 2, vco,  0, 1)
            wire(doc, vco,  0, fdiv, 0, 0)
            wire(doc, busA, 3, fdiv, 1, 6) // Rungler switches sub-octave ratios!
            wire(doc, fdiv, 2, vcf,  0, 0)
            wire(doc, busA, 4, vcf,  1, 2)
            wire(doc, vcf,  0, rain, 0, 3)
            wire(doc, popk, 0, outM, 0, 3); wire(doc, popk, 0, outM, 1, 3)
            wire(doc, clng, 0, rain, 1, 7)
            wire(doc, rain, 0, outM, 0, 5); wire(doc, rain, 1, outM, 1, 5)

            doc.macros[0].apply { name = "DIV A";   value = 0.12f; bindings += MacroBinding(fdiv, 0, 0.0f, 0.8f) }
            doc.macros[1].apply { name = "ALU BIT"; value = 0.85f; bindings += MacroBinding(alu,  1, 0.0f, 1.0f) }
            doc.macros[2].apply { name = "DIO CUT"; value = 0.50f; bindings += MacroBinding(vcf,  0, 0.08f, 0.92f) }
            doc.macros[3].apply { name = "COMB TM"; value = 0.42f; bindings += MacroBinding(rain, 0, 0.05f, 0.90f) }
            doc.macros[4].apply { name = "CHAOS";   value = 0.55f; bindings += MacroBinding(chao, 1, 0.0f, 1.0f) }
            doc.macros[5].apply { name = "TEMPO";   value = 0.45f; bindings += MacroBinding(grid, 17, 0.12f, 0.88f) }
            return doc
        }

        /** Wave 8 + Mixing Desk Preset A: Studio Desk Jam (DSK·4 CH1-4 + AUX A->RAIN·8 + AUX B->CLUD·1 + FUNC·4 + WAVE·1 + DYN·2). */
        fun studioDeskJamPatch(): PatchDocument {
            val doc = PatchDocument(name = "STUDIO DESK JAM")
            doc.cases += RackCase(0, "SKIFF A · VOICES+DESK", mutableListOf(RackRow(), RackRow()))
            doc.cases += RackCase(1, "SKIFF B · AUX FX+MOD", mutableListOf(RackRow()))

            // Row 0: WAVE·1 -> VCA·4, ACID·3, POP·K, DSK·4 (CH 1-4)
            val wave = doc.addModuleToRow(ModuleKind.OSC_WAVE1, 0, 0, "WAVE·1").id
            val vcf  = doc.addModuleToRow(ModuleKind.VCF_SEM,   0, 0, "SEM·12").id
            val vca4 = doc.addModuleToRow(ModuleKind.MOD_VCA4,  0, 0, "VCA·4").id
            val acid = doc.addModuleToRow(ModuleKind.VOX_ACID,  0, 0, "ACID·3").id
            val popk = doc.addModuleToRow(ModuleKind.DRM_POPK,  0, 0, "POP·K").id
            val dsk1 = doc.addModuleToRow(ModuleKind.PLAY_DSK4, 0, 0, "DSK 1-4").id

            // Row 1: GRID·8 + DUAL·8 + FUNC·4 + DYN·2 (sidechain!) + BUS
            val grid = doc.addModuleToRow(ModuleKind.SEQ_GRID8, 0, 1, "GRID·8").id
            val dual = doc.addModuleToRow(ModuleKind.SEQ_DUAL8, 0, 1, "LANE·8").id
            val func = doc.addModuleToRow(ModuleKind.ENV_FUNC4, 0, 1, "FUNC·4").id
            val dyn  = doc.addModuleToRow(ModuleKind.FX_DYN2,   0, 1, "DYN·2").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,     0, 1, "BUS↔B").id

            // Skiff B: Shared Console Aux FX Rack (DSK·4 AUX -> RAIN·8 + CLUD·1 -> DSK·4 AUX RET!)
            val dskX = doc.addModuleToRow(ModuleKind.PLAY_DSK4, 1, 0, "DSK AUX").id
            val rain = doc.addModuleToRow(ModuleKind.FX_RAIN8,  1, 0, "RAIN·8").id
            val clud = doc.addModuleToRow(ModuleKind.FX_CLUD1,  1, 0, "CLUD·1").id
            val driv = doc.addModuleToRow(ModuleKind.FX_DRIV1,  1, 0, "DRIV·1").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,     1, 0, "BUS↔A").id

            doc.setParam(dsk1, 0, 0.0f) // CH 1-4
            doc.setParam(dskX, 0, 4.0f) // AUX RET bank!
            doc.setParam(wave, 4, 2.0f) // GLASS FM wavetable
            doc.setParam(driv, 4, 1.0f) // TUBE warmth
            doc.setParam(driv, 3, 0.45f)

            // Configure 8-strip Desk mix with tasteful Aux A (delay) & Aux B (shimmer cloud) sends!
            doc.desk.visibleChannels = 8
            doc.desk.channels[0].apply { gain = 0.78f; pan = 0.38f; sendA = 0.42f; sendB = 0.35f; comp = 0.25f }
            doc.desk.channels[1].apply { gain = 0.74f; pan = 0.62f; sendA = 0.28f; sendB = 0.18f; eqHigh = 0.60f }
            doc.desk.channels[2].apply { gain = 0.84f; pan = 0.50f; eqLow = 0.62f; comp = 0.45f }
            doc.desk.channels[3].apply { gain = 0.72f; pan = 0.50f; sendB = 0.40f }

            // Clock & triggers
            wire(doc, grid, 0, popk, 0, 3) // Kick
            wire(doc, grid, 1, popk, 1, 2) // Bongo
            wire(doc, grid, 2, dual, 0, 3) // DUAL·8 step clock
            wire(doc, grid, 3, func, 5, 2) // FUNC·4 Ch4 envelope trigger

            // WAVE·1 -> SEM·12 -> VCA·4 -> DYN·2 (sidechained by Kick!) -> Desk CH1
            wire(doc, dual, 0, wave, 0, 1)
            wire(doc, func, 0, wave, 1, 2) // FUNC·4 Ch1 cycling LFO morphs wavetable!
            wire(doc, wave, 0, vcf,  0, 0)
            wire(doc, func, 4, vcf,  1, 4) // FUNC·4 SUM modulates SEM cutoff
            wire(doc, vcf,  0, vca4, 0, 0)
            wire(doc, func, 1, vca4, 1, 2) // FUNC·4 Ch4 shapes VCA·4 Ch1
            wire(doc, vca4, 0, dyn,  0, 0)
            wire(doc, popk, 1, dyn,  2, 3) // Kick ducks WAVE·1 via DYN·2 Sidechain!
            wire(doc, dyn,  0, dsk1, 0, 0) // -> Desk CH 1

            // ACID·3 -> Desk CH 2
            wire(doc, dual, 0, acid, 0, 1)
            wire(doc, dual, 2, acid, 1, 2)
            wire(doc, dual, 3, acid, 2, 3)
            wire(doc, acid, 0, dsk1, 1, 4) // -> Desk CH 2

            // POP·K -> Desk CH 3 & BUS->DRIV·1 -> Desk CH 4
            wire(doc, popk, 0, dsk1, 2, 3) // -> Desk CH 3
            wire(doc, popk, 2, busA, 0, 7)
            wire(doc, busB, 0, driv, 0, 7)
            wire(doc, driv, 0, busB, 1, 7)
            wire(doc, busA, 1, dsk1, 3, 7) // -> Desk CH 4 (Tube-driven Perc!)

            // Shared Console Aux Sends A & B -> RAIN·8 & CLUD·1 -> Back into DSK AUX Returns!
            wire(doc, dskX, 0, rain, 0, 5); wire(doc, dskX, 1, rain, 1, 5)
            wire(doc, rain, 0, dskX, 0, 5); wire(doc, rain, 1, dskX, 1, 5)
            wire(doc, dskX, 2, clud, 0, 6); wire(doc, dskX, 3, clud, 1, 6)
            wire(doc, clud, 0, dskX, 2, 6); wire(doc, clud, 1, dskX, 3, 6)

            doc.macros[0].apply { name = "WAVE MRP"; value = 0.35f; bindings += MacroBinding(wave, 1, 0.0f, 1.0f) }
            doc.macros[1].apply { name = "DJ SWEEP"; value = 0.50f; bindings += MacroBinding(dyn,  4, 0.05f, 0.95f) }
            doc.macros[2].apply { name = "ACID CUT"; value = 0.32f; bindings += MacroBinding(acid, 1, 0.08f, 0.92f) }
            doc.macros[3].apply { name = "FUNC FAL"; value = 0.50f; bindings += MacroBinding(func, 5, 0.05f, 0.95f) }
            doc.macros[4].apply { name = "TUBE DRV"; value = 0.48f; bindings += MacroBinding(driv, 0, 0.0f, 1.0f) }
            doc.macros[5].apply { name = "TEMPO";    value = 0.45f; bindings += MacroBinding(grid, 17, 0.12f, 0.88f) }
            return doc
        }

        /** Wave 8 Preset B: Harmonic Vocoder Lab (HARM·8 + VOC·8 + MSEG·1 Bounce + DRIV·1 + FLNG·1 + VCA·4). */
        fun harmonicVocoderLabPatch(): PatchDocument {
            val doc = PatchDocument(name = "HARMONIC VOCODER LAB")
            doc.cases += RackCase(0, "SKIFF A · HARM+VOC", mutableListOf(RackRow(), RackRow()))
            doc.cases += RackCase(1, "SKIFF B · MOD+CLOCK", mutableListOf(RackRow()))

            // Row 0: HARM·8 + MINI·P (modulator!) -> VOC·8 -> FLNG·1 -> OUT·M
            val harm = doc.addModuleToRow(ModuleKind.OSC_HARM8,  0, 0, "HARM·8").id
            val minp = doc.addModuleToRow(ModuleKind.DRM_MINIP,  0, 0, "MINI·P").id
            val voc  = doc.addModuleToRow(ModuleKind.FX_VOC8,    0, 0, "VOC·8").id
            val flng = doc.addModuleToRow(ModuleKind.FX_FLNG1,   0, 0, "FLNG·1").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER, 0, 0, "OUT·M").id
            doc.setParam(outM, 0, .48f) // Leave headroom for the sources summed at OUT.

            // Row 1: WAVE·1 -> DRIV·1 -> VCA·4 + MSEG·1 (Bounce!) + BUS
            val wave = doc.addModuleToRow(ModuleKind.OSC_WAVE1,  0, 1, "WAVE·1").id
            val driv = doc.addModuleToRow(ModuleKind.FX_DRIV1,   0, 1, "DRIV·1").id
            val vca4 = doc.addModuleToRow(ModuleKind.MOD_VCA4,   0, 1, "VCA·4").id
            val mseg = doc.addModuleToRow(ModuleKind.ENV_MSEG1,  0, 1, "MSEG·1").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,      0, 1, "BUS↔B").id

            // Skiff B: POLY·6 + PROG·4 + FUNC·4 + BUS
            val poly = doc.addModuleToRow(ModuleKind.CLK_POLY6,  1, 0, "POLY·6").id
            val prog = doc.addModuleToRow(ModuleKind.CV_PROG4,   1, 0, "PROG·4").id
            val func = doc.addModuleToRow(ModuleKind.ENV_FUNC4,  1, 0, "FUNC·4").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,      1, 0, "BUS↔A").id

            doc.setParam(mseg, 6, 2.0f) // Bouncing-Ball envelope mode!
            doc.setParam(flng, 5, 2.0f) // Barberpole Endless Rising Phaser!
            doc.setParam(wave, 4, 4.0f) // BRASS table

            // Clock & chord progression on Skiff B
            wire(doc, poly, 0, prog, 0, 3)
            wire(doc, prog, 0, busB, 0, 1) // Root -> B1
            wire(doc, prog, 2, busB, 1, 1) // 5th -> B2
            wire(doc, poly, 0, busB, 2, 3) // 1x clk -> B3
            wire(doc, poly, 1, busB, 3, 2) // /2 trig -> B4
            wire(doc, poly, 3, busB, 4, 4) // /3 trig -> B5
            wire(doc, func, 0, busB, 5, 6) // FUNC·4 cycling mod -> B6

            // Carrier (HARM·8) + Modulator (MINI·P rhythm) -> VOC·8 -> FLNG·1
            wire(doc, busA, 0, harm, 0, 1)
            wire(doc, busA, 5, harm, 1, 6) // FUNC·4 sweeps spectral tilt!
            wire(doc, busA, 2, minp, 0, 3)
            wire(doc, busA, 3, minp, 1, 2)
            wire(doc, busA, 4, minp, 2, 4)
            wire(doc, minp, 0, voc,  0, 3) // Rhythmic modulator
            wire(doc, harm, 0, voc,  1, 0) // Rich 8-harmonic carrier!
            wire(doc, voc,  0, flng, 0, 6); wire(doc, voc, 1, flng, 1, 6)

            // Secondary bouncing-ball lead: WAVE·1 -> DRIV·1 -> VCA·4 (shaped by MSEG·1 BOUNCE!)
            wire(doc, busA, 1, wave, 0, 1)
            wire(doc, busA, 3, mseg, 0, 2) // Triggers bouncing ball!
            wire(doc, wave, 0, driv, 0, 7)
            wire(doc, driv, 0, vca4, 0, 7)
            wire(doc, mseg, 0, vca4, 1, 2)

            // Sum to OUT·M
            wire(doc, flng, 0, outM, 0, 5); wire(doc, flng, 1, outM, 1, 5)
            wire(doc, vca4, 0, outM, 0, 4); wire(doc, vca4, 0, outM, 1, 4)

            doc.macros[0].apply { name = "VOC SHFT"; value = 0.50f; bindings += MacroBinding(voc,  0, 0.05f, 0.95f) }
            doc.macros[1].apply { name = "HARM TLT"; value = 0.50f; bindings += MacroBinding(harm, 1, 0.0f, 1.0f) }
            doc.macros[2].apply { name = "BOUNC DC"; value = 0.42f; bindings += MacroBinding(mseg, 3, 0.08f, 0.85f) }
            doc.macros[3].apply { name = "BARB RT";  value = 0.30f; bindings += MacroBinding(flng, 0, 0.05f, 0.85f) }
            doc.macros[4].apply { name = "DRIVE";    value = 0.48f; bindings += MacroBinding(driv, 0, 0.0f, 1.0f) }
            doc.macros[5].apply { name = "TEMPO";    value = 0.45f; bindings += MacroBinding(poly, 0, 0.12f, 0.88f) }
            return doc
        }

        /** Wave 9 Playable Demo: Jungle Chop Lab (BRK·8 + OCTA·8 + PD·1 + PHAS·2 + TOOL·6 + DYN·2 + DSK·4). */
        fun jungleChopLabPatch(): PatchDocument {
            val doc = PatchDocument(name = "JUNGLE CHOP LAB")
            doc.cases += RackCase(0, "SKIFF A · CHOP+SYNTH", mutableListOf(RackRow(), RackRow()))
            doc.cases += RackCase(1, "SKIFF B · MOD+FX", mutableListOf(RackRow()))

            // Row 0: BRK·8 -> DYN·2 -> DSK·4 + PD·1 + PHAS·2
            val brk  = doc.addModuleToRow(ModuleKind.DRM_BRK8,  0, 0, "BRK·8").id
            val pd1  = doc.addModuleToRow(ModuleKind.OSC_PD1,   0, 0, "PD·1").id
            val phas = doc.addModuleToRow(ModuleKind.OSC_PHAS2, 0, 0, "PHAS·2").id
            val dyn  = doc.addModuleToRow(ModuleKind.FX_DYN2,   0, 0, "DYN·2").id
            val dsk  = doc.addModuleToRow(ModuleKind.PLAY_DSK4, 0, 0, "DSK 1-4").id

            // Row 1: OCTA·8 + TOOL·6 + TURG·1 + VCA·4 + BUS
            val octa = doc.addModuleToRow(ModuleKind.MOD_OCTA8, 0, 1, "OCTA·8").id
            val tool = doc.addModuleToRow(ModuleKind.CV_TOOL6,  0, 1, "TOOL·6").id
            val turg = doc.addModuleToRow(ModuleKind.SEQ_TURG1, 0, 1, "TURG·1").id
            val vca4 = doc.addModuleToRow(ModuleKind.MOD_VCA4,  0, 1, "VCA·4").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,     0, 1, "BUS↔B").id

            // Skiff B: Shared Console Aux FX (DSK AUX -> RAIN·8 + CLUD·1)
            val dskX = doc.addModuleToRow(ModuleKind.PLAY_DSK4, 1, 0, "DSK AUX").id
            val rain = doc.addModuleToRow(ModuleKind.FX_RAIN8,  1, 0, "RAIN·8").id
            val clud = doc.addModuleToRow(ModuleKind.FX_CLUD1,  1, 0, "CLUD·1").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,     1, 0, "BUS↔A").id

            doc.setParam(brk,  0, 0.72f) // ~166 BPM crisp jungle tempo!
            doc.setParam(octa, 5, 5.0f)  // HYBRID bank (LFO + ENV + STEP + GATES)
            doc.setParam(dskX, 0, 4.0f)  // AUX RET bank
            doc.desk.visibleChannels = 8
            doc.desk.channels[0].apply { gain = 0.84f; comp = 0.45f; sendA = 0.25f }
            doc.desk.channels[1].apply { gain = 0.72f; pan = 0.35f; sendA = 0.40f; sendB = 0.32f }
            doc.desk.channels[2].apply { gain = 0.70f; pan = 0.65f; sendB = 0.45f }

            // Breakbeat slice trigger clocks TURG·1 + OCTA·8; OCTA·8 animates PD·1 & PHAS·2!
            wire(doc, brk,  2, turg, 0, 3)
            wire(doc, brk,  2, octa, 0, 3)
            wire(doc, octa, 0, tool, 0, 4)
            wire(doc, turg, 0, pd1,  0, 1)
            wire(doc, turg, 1, pd1,  2, 2) // DCW trig!
            wire(doc, tool, 1, pd1,  1, 6) // Rectified LFO -> PD DIST
            wire(doc, turg, 0, phas, 0, 1)
            wire(doc, octa, 2, phas, 2, 2) // Env -> TZPM IDX
            wire(doc, octa, 1, phas, 3, 5) // LFO -> Wave-Bus
            wire(doc, pd1,  0, vca4, 0, 0); wire(doc, pd1,  1, vca4, 1, 2)
            wire(doc, phas, 0, vca4, 2, 6); wire(doc, octa, 3, vca4, 3, 4)

            wire(doc, brk,  0, dyn,  0, 3); wire(doc, brk,  1, dyn,  1, 3)
            wire(doc, dyn,  0, dsk,  0, 3) // Desk CH1: BRK·8 through DYN·2!
            wire(doc, vca4, 0, dsk,  1, 0) // Desk CH2: PD·1!
            wire(doc, vca4, 1, dsk,  2, 6) // Desk CH3: PHAS·2!
            wire(doc, dskX, 0, rain, 0, 5); wire(doc, dskX, 1, rain, 1, 5)
            wire(doc, rain, 0, dskX, 0, 5); wire(doc, rain, 1, dskX, 1, 5)
            wire(doc, dskX, 2, clud, 0, 6); wire(doc, dskX, 3, clud, 1, 6)
            wire(doc, clud, 0, dskX, 2, 6); wire(doc, clud, 1, dskX, 3, 6)

            doc.macros[0].apply { name = "BRK STUT"; value = 0.00f; bindings += MacroBinding(brk,  2, 0.0f, 0.90f) }
            doc.macros[1].apply { name = "BRK PTCH"; value = 0.50f; bindings += MacroBinding(brk,  1, 0.15f, 0.85f) }
            doc.macros[2].apply { name = "DJ SWEEP"; value = 0.50f; bindings += MacroBinding(dyn,  4, 0.05f, 0.95f) }
            doc.macros[3].apply { name = "PD DIST";  value = 0.42f; bindings += MacroBinding(pd1,  1, 0.05f, 0.98f) }
            doc.macros[4].apply { name = "TZPM IDX"; value = 0.38f; bindings += MacroBinding(phas, 2, 0.0f, 0.95f) }
            doc.macros[5].apply { name = "BRK BPM";  value = 0.72f; bindings += MacroBinding(brk,  0, 0.25f, 0.95f) }
            return doc
        }

        /**
         * Canned Unpatched Studio Rack #1: Classic 3-Row 24-Module Dutch Semi-Modular Layout (`SOLAR LAB II`).
         * Completely unpatched (zero cables, silent on load) — ready to explore with your own patch cords!
         */
        fun solarLab2UnpatchedPatch(): PatchDocument {
            val doc = PatchDocument(name = "SOLAR LAB II")
            doc.cases += RackCase(0, "SOLAR LAB II · 3-ROW LAB", mutableListOf(RackRow(), RackRow(), RackRow()))

            // Row 0: Oscillators, Noise/S&H, Dual Filters, Phaser & Wavefolder/Ring
            doc.addModuleToRow(ModuleKind.VCO_COMPLEX, 0, 0, "OSC 1")
            doc.addModuleToRow(ModuleKind.VCO_TZFM,    0, 0, "OSC 2")
            doc.addModuleToRow(ModuleKind.CXO_DUAL,    0, 0, "OSC 3")
            doc.addModuleToRow(ModuleKind.NOIS_SH,     0, 0, "NOIS·S&H")
            doc.addModuleToRow(ModuleKind.VCF_SVF,     0, 0, "SVF·12")
            doc.addModuleToRow(ModuleKind.VCF_LADDER,  0, 0, "LADR·24")
            doc.addModuleToRow(ModuleKind.PHS_VC,      0, 0, "PHASER")
            doc.addModuleToRow(ModuleKind.FOLD_RING,   0, 0, "FOLD·RM")

            // Row 1: Modulation, Envelopes, Slew, Quad VCA, Mixer & Delay
            doc.addModuleToRow(ModuleKind.LFO_NOISE,   0, 1, "LFO 1")
            doc.addModuleToRow(ModuleKind.MOD_QUADL,   0, 1, "QUAD·L")
            doc.addModuleToRow(ModuleKind.ENV_ADSR,    0, 1, "ADSR 1")
            doc.addModuleToRow(ModuleKind.ENV_FUNC,    0, 1, "SLOPE")
            doc.addModuleToRow(ModuleKind.A170_SLEW,   0, 1, "SLEW")
            doc.addModuleToRow(ModuleKind.MOD_VCA4,    0, 1, "VCA·4")
            doc.addModuleToRow(ModuleKind.MIX_4,       0, 1, "MIX·4")
            doc.addModuleToRow(ModuleKind.DLY_BBD,     0, 1, "BBD·DLY")

            // Row 2: Sequencer, Clock/Logic, Comparator, Utilities, 3x3 Matrix, Scope, Desk Bridge & Master Out
            doc.addModuleToRow(ModuleKind.SEQ_DUAL8,   0, 2, "LANE·8")
            doc.addModuleToRow(ModuleKind.CLK_LOGIC,   0, 2, "CLK·LOG")
            doc.addModuleToRow(ModuleKind.COMP_RECT,   0, 2, "COMP·1")
            doc.addModuleToRow(ModuleKind.CV_TOOL6,    0, 2, "TOOL·6")
            doc.addModuleToRow(ModuleKind.MTX_3,       0, 2, "MTX·3")
            doc.addModuleToRow(ModuleKind.SCOP_CRT,    0, 2, "CRT·2")
            doc.addModuleToRow(ModuleKind.PLAY_DSK4,   0, 2, "DSK·4")
            doc.addModuleToRow(ModuleKind.OUT_MASTER,  0, 2, "OUT·M")
            return doc
        }

        /** Canned Unpatched Studio Rack #2: Jungle Breaks & Acid Desk Rig (ready to patch!). */
        fun jungleBreaksUnpatchedPatch(): PatchDocument {
            val doc = PatchDocument(name = "JUNGLE BREAKS RIG")
            doc.cases += RackCase(0, "JUNGLE BREAKS · UNPATCHED", mutableListOf(RackRow(), RackRow()))

            doc.addModuleToRow(ModuleKind.DRM_BRK8,  0, 0, "BRK·8")
            doc.addModuleToRow(ModuleKind.VOX_ACID,  0, 0, "ACID·3")
            doc.addModuleToRow(ModuleKind.OSC_PD1,   0, 0, "PD·1")
            doc.addModuleToRow(ModuleKind.FX_DRIV1,  0, 0, "DRIV·1")
            doc.addModuleToRow(ModuleKind.FX_DYN2,   0, 0, "DYN·2")
            doc.addModuleToRow(ModuleKind.PLAY_DSK4, 0, 0, "DSK 1-4")

            doc.addModuleToRow(ModuleKind.MOD_OCTA8, 0, 1, "OCTA·8")
            doc.addModuleToRow(ModuleKind.SEQ_GRID8, 0, 1, "GRID·8")
            doc.addModuleToRow(ModuleKind.SEQ_TURG1, 0, 1, "TURG·1")
            doc.addModuleToRow(ModuleKind.CV_TOOL6,  0, 1, "TOOL·6")
            doc.addModuleToRow(ModuleKind.FX_RAIN8,  0, 1, "RAIN·8")
            doc.addModuleToRow(ModuleKind.OUT_MASTER,0, 1, "OUT·M")
            return doc
        }

        /** Canned Unpatched Studio Rack #3: West Coast Complex & Physical Modeling Skiff (ready to patch!). */
        fun westCoastUnpatchedPatch(): PatchDocument {
            val doc = PatchDocument(name = "WEST COAST LAB")
            doc.cases += RackCase(0, "WEST COAST · UNPATCHED", mutableListOf(RackRow(), RackRow()))

            doc.addModuleToRow(ModuleKind.CXO_DUAL,  0, 0, "CXO·1")
            doc.addModuleToRow(ModuleKind.OSC_PHAS2, 0, 0, "PHAS·2")
            doc.addModuleToRow(ModuleKind.LPG_DUAL,  0, 0, "LPG·2")
            doc.addModuleToRow(ModuleKind.VOX_RESO3, 0, 0, "RESO·3")
            doc.addModuleToRow(ModuleKind.FX_CLUD1,  0, 0, "CLUD·1")
            doc.addModuleToRow(ModuleKind.OUT_MASTER,0, 0, "OUT·M")

            doc.addModuleToRow(ModuleKind.ENV_FUNC4, 0, 1, "FUNC·4")
            doc.addModuleToRow(ModuleKind.MOD_OCTA8, 0, 1, "OCTA·8")
            doc.addModuleToRow(ModuleKind.CV_SH2,    0, 1, "SH·2")
            doc.addModuleToRow(ModuleKind.SEQ_TURG1, 0, 1, "TURG·1")
            doc.addModuleToRow(ModuleKind.DRM_BONG,  0, 1, "BONG·2")
            doc.addModuleToRow(ModuleKind.CV_TOOL6,  0, 1, "TOOL·6")
            return doc
        }

        /** Canned Unpatched Studio Rack #4: Polyrhythm Studio with wide 16-step GRID·8, EUCL·4, drums & Desk Bridge. */
        fun polyrhythmStudioUnpatchedPatch(): PatchDocument {
            val doc = PatchDocument(name = "POLYRHYTHM STUDIO")
            doc.cases += RackCase(0, "POLYRHYTHM · UNPATCHED", mutableListOf(RackRow(), RackRow()))

            val grid = doc.addModuleToRow(ModuleKind.SEQ_GRID8, 0, 0, "GRID·8").id
            doc.setParam(grid, 19, 2.0f) // Open right into wide ALL 16 mode!
            doc.addModuleToRow(ModuleKind.DRM_POPK,   0, 0, "POP·K")
            doc.addModuleToRow(ModuleKind.DRM_MTL78,  0, 0, "MTL·78")
            doc.addModuleToRow(ModuleKind.VOX_ACID,   0, 0, "ACID·3")
            doc.addModuleToRow(ModuleKind.PLAY_DSK4,  0, 0, "DSK 1-4")

            doc.addModuleToRow(ModuleKind.EUCL_4,     0, 1, "EUCL·4")
            doc.addModuleToRow(ModuleKind.CLK_SWNG4,  0, 1, "SWNG·4")
            doc.addModuleToRow(ModuleKind.VOX_PLUK,   0, 1, "PLUK·1")
            doc.addModuleToRow(ModuleKind.A156_QUANT, 0, 1, "QNT·2")
            doc.addModuleToRow(ModuleKind.DLY_BBD,    0, 1, "DLY·1")
            doc.addModuleToRow(ModuleKind.OUT_MASTER, 0, 1, "OUT·M")
            return doc
        }
    }
}
