package org.patchcart.core

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Formats module parameters and jack descriptions in real musical / Eurorack units
 * (Hz, kHz, ms, BPM, V, semitones, scale names) for Cartridge footer readouts.
 */
object ParamFormat {
    private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    fun formatParam(kind: ModuleKind, paramIdx: Int, v: Float): String {
        if (kind.nativeId >= 113) return liveValue(kind,paramIdx,v)
        val pct = "${(v * 100f).roundToInt()}%"
        return when (kind) {
            ModuleKind.VCO_COMPLEX -> when (paramIdx) {
                0 -> "FREQ ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "FINE ${signedTenths((v - 0.5f) * 1.0f)} ST"
                2 -> "WAVE ${arrayOf("SAW", "TRI", "PLS")[v.roundToInt().coerceIn(0, 2)]}"
                3 -> "FOLD $pct"
                4 -> "FM $pct"
                5 -> "PW ${(8 + v * 84).roundToInt()}%"
                else -> pct
            }
            ModuleKind.VCF_SVF -> when (paramIdx) {
                0 -> "CUT ${hzStr(24.0 * 2.0.pow(v * 9.35))}"
                1 -> "RES $pct"
                2 -> "ENV $pct"
                3 -> "MODE ${arrayOf("LP", "BP", "HP")[v.roundToInt().coerceIn(0, 2)]}"
                4 -> "DRIVE $pct"
                else -> pct
            }
            ModuleKind.ENV_FUNC -> when (paramIdx) {
                0 -> "RISE ${msStr(1.5 * 2.0.pow(v * 11.2))}"
                1 -> "FALL ${msStr(4.0 * 2.0.pow(v * 10.5))}"
                2 -> if (v >= 0.5f) "LOOP ON" else "ONE-SHOT"
                3 -> "CURVE $pct"
                else -> pct
            }
            ModuleKind.LFO_NOISE -> when (paramIdx) {
                0 -> "RATE ${hzStr(0.05 * 2.0.pow(v * 9.2))}"
                1 -> "AMT ±${((v * 50f).roundToInt() / 10f)}V"
                2 -> "SHAPE ${arrayOf("SINE", "TRI", "SAW", "SQR", "S&H")[v.roundToInt().coerceIn(0, 4)]}"
                else -> pct
            }
            ModuleKind.SEQ_8 -> when (paramIdx) {
                0 -> "TEMPO ${(40f + v * 180f).roundToInt()} BPM"
                1 -> if (v >= 0.5f) "RUN" else "STOP"
                in 2..9 -> "STEP ${paramIdx - 1} ${noteName(v.roundToInt())}"
                in 10..17 -> "STEP ${paramIdx - 9} GATE ${if (v >= 0.5f) "ON" else "OFF"}"
                else -> pct
            }
            ModuleKind.BUS_6 -> when (paramIdx) {
                0 -> arrayOf("BANK A (B1-B6)", "BANK B (B7-B12)", "BANK C (B13-B18)", "BANK D (B19-B24)")[v.roundToInt().coerceIn(0, 3)]
                else -> pct
            }
            ModuleKind.OUT_MASTER -> "LEVEL $pct"
            ModuleKind.VCA_MIX -> when (paramIdx) {
                0 -> "CH1 $pct"; 1 -> "CH2 $pct"; 2 -> "AUX3 $pct"; 3 -> "AUX4 $pct"
                4 -> if (v >= 0.5f) "EXP VCA" else "LIN VCA"
                else -> pct
            }
            ModuleKind.DLY_BBD -> when (paramIdx) {
                0 -> "TIME ${msStr(15.0 + v * v * 1050.0)}"
                1 -> "FDBK $pct"
                2 -> "MIX $pct"
                3 -> "TONE $pct"
                4 -> "SPREAD $pct"
                else -> pct
            }
            ModuleKind.KEYS_PAD -> when (paramIdx) {
                0 -> "NOTE ${noteName(v.roundToInt())}"
                2 -> "OCT C${v.roundToInt() + 4}"
                3 -> "GLIDE ${msStr(4.0 + v * v * 350.0)}"
                else -> pct
            }
            ModuleKind.VCO_TZFM -> when (paramIdx) {
                0 -> "FREQ ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "TZFM $pct"
                2 -> "WAVE ${arrayOf("SIN", "SAW", "PLS")[v.roundToInt().coerceIn(0, 2)]}"
                3 -> "FINE ${signedTenths((v - 0.5f) * 1.0f)} ST"
                else -> pct
            }
            ModuleKind.VCF_LADDER -> when (paramIdx) {
                0 -> "CUT ${hzStr(28.0 * 2.0.pow(v * 9.0))}"
                1 -> "RES $pct"
                2 -> "CV $pct"
                3 -> if (v >= 0.5f) "PHASER 4ST" else "LADDER 24DB"
                4 -> "DRIVE $pct"
                else -> pct
            }
            ModuleKind.ENV_ADSR -> when (paramIdx) {
                0 -> "ATK ${msStr(1.5 * 2.0.pow(v * 10.5))}"
                1 -> "DEC ${msStr(4.0 * 2.0.pow(v * 10.5))}"
                2 -> "SUS ${(v * 100f).roundToInt()}%"
                3 -> "REL ${msStr(4.0 * 2.0.pow(v * 11.0))}"
                else -> pct
            }
            ModuleKind.FOLD_RING -> when (paramIdx) {
                0 -> "FOLD ${(1.0 + v * 6.0).let { (it * 10).roundToInt() / 10f }}×"
                1 -> "SYMM ${signedTenths((v - 0.5f) * 2f)}"
                2 -> "RING $pct"
                else -> pct
            }
            ModuleKind.REV_SPRING -> when (paramIdx) {
                0 -> "DECAY $pct"
                1 -> "DAMP $pct"
                2 -> "MIX $pct"
                3 -> if (v >= 0.5f) "SPACE" else "SPRING"
                else -> pct
            }
            ModuleKind.CLK_LOGIC -> when (paramIdx) {
                0 -> "BPM ${(40f + v * 180f).roundToInt()}"
                1 -> "PROB $pct"
                2 -> if (v >= 0.5f) "XOR" else "AND"
                else -> pct
            }
            ModuleKind.UTIL_ATTEN -> when (paramIdx) {
                0 -> "ATTN A ${signedPct((v - 0.5f) * 200f)}"
                1 -> "OFFS A ${signedTenths((v - 0.5f) * 10f)}V"
                2 -> "ATTN B ${signedPct((v - 0.5f) * 200f)}"
                3 -> "OFFS B ${signedTenths((v - 0.5f) * 10f)}V"
                else -> pct
            }
            ModuleKind.A151_SWITCH -> "STEPS ${v.roundToInt().coerceIn(0, 2) + 2}"
            ModuleKind.A156_QUANT -> when (paramIdx) {
                0 -> "SCALE ${WAVE6_SCALES[v.roundToInt().coerceIn(0, WAVE6_SCALES.lastIndex)]}"
                1 -> "ROOT ${NOTE_NAMES[v.roundToInt().coerceIn(0, 11)]}"
                2 -> "OCT ${signedInt(((v - 0.5f) * 4f).roundToInt())}"
                else -> pct
            }
            ModuleKind.A170_SLEW -> when (paramIdx) {
                0 -> "TIME1 ${msStr(1.0 + v.toDouble().pow(2.5) * 800.0)}"
                1 -> "RISE2 ${msStr(1.0 + v.toDouble().pow(2.5) * 800.0)}"
                2 -> "FALL2 ${msStr(1.0 + v.toDouble().pow(2.5) * 800.0)}"
                else -> pct
            }
            ModuleKind.ADD_PREC -> when (paramIdx) {
                0 -> "OCT ${signedInt(v.roundToInt())}"
                1 -> "SEMI ${signedInt(((v - 0.5f) * 24f).roundToInt())} ST"
                in 2..5 -> "IN${paramIdx - 1} ${if (v >= 0.5f) "INV (-)" else "ADD (+)"}"
                else -> pct
            }
            ModuleKind.SW_MULT -> when (paramIdx) {
                in 0..3 -> "CH${paramIdx + 1} ${if (v >= 0.5f) "ON" else "OFF"}"
                4 -> if (v >= 0.5f) "MOMENTARY" else "LATCH"
                else -> pct
            }
            ModuleKind.LFSR_REG -> when (paramIdx) {
                0 -> "RATE ${hzStr(0.5 * 36000.0.pow(v.toDouble()))}"
                1 -> "PROB $pct"
                2 -> "LEN ${4 + (v * 12f).roundToInt()} BIT"
                3 -> "TAPS ${arrayOf("MAX", "FIB", "ASYM", "RING")[v.roundToInt().coerceIn(0, 3)]}"
                4 -> "SCALE ±${((v * 50f).roundToInt() / 10f)}V"
                else -> pct
            }
            ModuleKind.CXO_DUAL -> when (paramIdx) {
                0 -> "CAR ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 6.0))}"
                1 -> "MOD ${signedTenths((v - 0.5f) * 5f)} OCT"
                2 -> "FM IDX $pct"
                3 -> "FOLD $pct"
                4 -> "SYMM ${signedTenths((v - 0.5f) * 2f)}"
                5 -> if (v >= 0.5f) "MOD: LFO" else "MOD: AUDIO"
                else -> pct
            }
            ModuleKind.LPG_DUAL -> when (paramIdx) {
                0 -> "OFF1 $pct"
                1 -> "DEC1 ${msStr(30.0 + v.toDouble().pow(2.2) * 1350.0)}"
                2 -> "M1 ${arrayOf("LP", "BOTH", "VCA")[v.roundToInt().coerceIn(0, 2)]}"
                3 -> "OFF2 $pct"
                4 -> "DEC2 ${msStr(30.0 + v.toDouble().pow(2.2) * 1350.0)}"
                5 -> "M2 ${arrayOf("LP", "BOTH", "VCA")[v.roundToInt().coerceIn(0, 2)]}"
                else -> pct
            }
            ModuleKind.QAD_ENV -> when (paramIdx) {
                0, 2, 4, 6 -> "A${paramIdx / 2 + 1} ${msStr(1.5 + v.toDouble().pow(2.5) * 2000.0)}"
                1, 3, 5, 7 -> "D${paramIdx / 2 + 1} ${msStr(4.0 + v.toDouble().pow(2.5) * 2800.0)}"
                8 -> if (v >= 0.5f) "CASCADE ON" else "INDEP"
                9 -> if (v >= 0.5f) "LOOP ON" else "ONE-SHOT"
                else -> pct
            }
            ModuleKind.SCOP_CRT -> when (paramIdx) {
                0 -> "TIME ${arrayOf("1×", "2×", "4×", "8×", "16×", "32×")[(v * 5f).roundToInt().coerceIn(0, 5)]}"
                1 -> "GAIN ${((0.25f + v * 2.25f) * 10f).roundToInt() / 10f}×"
                2 -> if (v >= 0.5f) "X-Y LISSAJOUS" else "T-Y DUAL"
                3 -> if (v >= 0.5f) "TRIG RISE" else "FREE RUN"
                else -> pct
            }
            ModuleKind.COMP_RECT -> when (paramIdx) {
                0 -> "THRESH ${signedTenths((v - 0.5f) * 10f)}V"
                1 -> "WIN ±${((0.2f + v * 4.8f) * 10f).roundToInt() / 10f}V"
                else -> pct
            }
            ModuleKind.POL_SCALE -> when (paramIdx) {
                0 -> "GAIN A ${signedTenths((v - 0.5f) * 4f)}×"
                1 -> "OFFS A ${signedTenths((v - 0.5f) * 10f)}V"
                2 -> "GAIN B ${signedTenths((v - 0.5f) * 4f)}×"
                3 -> "OFFS B ${signedTenths((v - 0.5f) * 10f)}V"
                else -> pct
            }
            ModuleKind.MIC_ENV -> when (paramIdx) {
                0 -> "GAIN ${((0.5f + v * v * 15.5f) * 10f).roundToInt() / 10f}×"
                1 -> "ATK ${msStr(1.0 + v * v * 120.0)}"
                2 -> "REL ${msStr(15.0 + v.toDouble().pow(2.2) * 800.0)}"
                3 -> "THRESH ${((0.4f + v * 7.6f) * 10f).roundToInt() / 10f}V"
                4 -> if (v >= 0.5f) "MIC LIVE" else "MIC MUTE"
                else -> pct
            }
            ModuleKind.MIX_4 -> when (paramIdx) {
                in 0..3 -> "CH${paramIdx + 1} $pct"
                in 4..7 -> "PAN${paramIdx - 3} ${panStr(v)}"
                in 8..11 -> "MUTE${paramIdx - 7} ${if (v >= 0.5f) "ON" else "OFF"}"
                else -> pct
            }
            ModuleKind.EUCL_4 -> when (paramIdx) {
                0 -> "BPM ${(40f + v * 180f).roundToInt()}"
                1, 4, 7, 10 -> "CH${(paramIdx - 1) / 3 + 1} LEN ${1 + (v * 15f).roundToInt()}"
                2, 5, 8, 11 -> "CH${(paramIdx - 2) / 3 + 1} HITS ${(v * 16f).roundToInt()}"
                3, 6, 9, 12 -> "CH${(paramIdx - 3) / 3 + 1} ROT ${(v * 15f).roundToInt()}"
                else -> pct
            }
            ModuleKind.NOIS_SH -> when (paramIdx) {
                0 -> "RATE ${hzStr(0.25 * 160.0.pow(v.toDouble()))}"
                1 -> "TUNE ${signedTenths((v - 0.5f) * 3f)} OCT"
                2 -> "SLEW ${msStr(2.0 + v * v * 450.0)}"
                3 -> if (v >= 0.5f) "CH B: T&H" else "CH B: S&H"
                else -> pct
            }
            ModuleKind.XFAD_2 -> when (paramIdx) {
                0 -> "MIX1 $pct"
                1 -> "MIX2 $pct"
                2 -> if (v >= 0.5f) "EQ-POWER" else "LINEAR"
                else -> pct
            }
            ModuleKind.BOOL_4 -> "THR ${signedTenths(-2f + v * 7f)}V"
            ModuleKind.FFB_4 -> when (paramIdx) {
                0 -> "LOW $pct"; 1 -> "LMID $pct"; 2 -> "HMID $pct"; 3 -> "HIGH $pct"
                4 -> "RES $pct"
                5 -> "SHIFT ${signedTenths((v - 0.5f) * 3f)} OCT"
                else -> pct
            }
            ModuleKind.VCF_JUNE -> when (paramIdx) {
                0 -> "CUT ${hzStr(22.0 * 2.0.pow(v * 9.5))}"
                1 -> "RES $pct"
                2 -> "CV $pct"
                3 -> "HPF ${arrayOf("OFF", "LOW", "MID", "HI")[v.roundToInt().coerceIn(0, 3)]}"
                4 -> "CHR ${arrayOf("OFF", "I", "II")[v.roundToInt().coerceIn(0, 2)]}"
                5 -> "DRIVE $pct"
                else -> pct
            }
            ModuleKind.VCF_SK20 -> when (paramIdx) {
                0 -> "HP ${hzStr(28.0 * 2.0.pow(v * 8.5))}"
                1 -> "HP PK $pct"
                2 -> "LP ${hzStr(35.0 * 2.0.pow(v * 8.8))}"
                3 -> "LP PK $pct"
                4 -> "CV $pct"
                5 -> "DRIVE $pct"
                else -> pct
            }
            ModuleKind.PLL_SYNC -> when (paramIdx) {
                0 -> "LAG $pct"
                1 -> "MULT ${1 + (v * 15f).roundToInt()}×"
                2 -> "RANGE ${signedTenths((v - 0.5f) * 6f)} OCT"
                3 -> if (v >= 0.5f) "COMP: PFD" else "COMP: XOR"
                4 -> "WAVE ${arrayOf("SQR", "SAW", "TRI")[v.roundToInt().coerceIn(0, 2)]}"
                else -> pct
            }
            ModuleKind.PHS_VC -> when (paramIdx) {
                0 -> "FREQ ${hzStr(0.4 * 20000.0.pow(v.toDouble()))}"
                1 -> "FDBK ${signedPct((v - 0.5f) * 184f)}"
                2 -> "MIX $pct"
                3 -> "${4 + v.roundToInt().coerceIn(0, 2) * 2} STAGES"
                4 -> "LFO ${hzStr(0.04 * 2.0.pow(v * 8.0))}"
                5 -> "DEPTH $pct"
                else -> pct
            }
            ModuleKind.JOY_AXIS -> when (paramIdx) {
                0 -> "X ${signedPct((v - 0.5f) * 200f)}"
                1 -> "Y ${signedPct((v - 0.5f) * 200f)}"
                2 -> if (v >= 0.5f) "REC MOTION" else "LIVE PAD"
                3 -> if (v >= 0.5f) "LOOP ON" else "LOOP OFF"
                4 -> "SPD ${((0.25 * 2.0.pow(v * 4.0)) * 10).roundToInt() / 10.0}×"
                else -> pct
            }
            ModuleKind.ALIS_OSC -> when (paramIdx) {
                0 -> "FREQ ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "SR ${hzStr(300.0 * 160.0.pow(v.toDouble()))}"
                2 -> "${2 + (v * 10f).roundToInt()} BIT"
                3 -> "MORPH $pct"
                4 -> arrayOf("ALIAS", "CHORD", "TABLE", "D-NOIS")[v.roundToInt().coerceIn(0, 3)]
                else -> pct
            }
            ModuleKind.WOBL_LFO -> when (paramIdx) {
                0 -> "FREQ ${hzStr(0.08 * 2.0.pow(v * 8.5))}"
                1 -> "MOD $pct"
                2 -> "PH ${(v * 360f).roundToInt()}°"
                3 -> arrayOf("BASIC", "TWANG", "PENDLM", "STEPPD", "TWIN")[v.roundToInt().coerceIn(0, 4)]
                else -> pct
            }
            ModuleKind.SLOP_2 -> when (paramIdx) {
                0 -> "R1 ${msStr(0.8 * 2.0.pow(v * 11.5))}"
                1 -> "F1 ${msStr(0.8 * 2.0.pow(v * 11.5))}"
                2 -> if (v >= 0.5f) "CH1 LOOP" else "CH1 1-SH"
                3 -> "R2 ${msStr(0.8 * 2.0.pow(v * 11.5))}"
                4 -> "F2 ${msStr(0.8 * 2.0.pow(v * 11.5))}"
                5 -> if (v >= 0.5f) "CH2 LOOP" else "CH2 1-SH"
                else -> pct
            }
            ModuleKind.MTX_3 -> "M${paramIdx / 3 + 1}${paramIdx % 3 + 1} ${signedPct((v - 0.5f) * 200f)}"
            ModuleKind.SHFT_4 -> "GLIDE $pct"
            ModuleKind.BRST_1 -> when (paramIdx) {
                0 -> "HITS ${1 + (v * 15f).roundToInt()}"
                1 -> "RATE ${hzStr(2.0 * 2.0.pow(v * 5.2))}"
                2 -> "ACCEL ${signedPct((v - 0.5f) * 200f)}"
                3 -> "PROB $pct"
                else -> "BURST!"
            }
            ModuleKind.COMB_1 -> when (paramIdx) {
                0 -> "FREQ ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "FDBK ${signedPct((v - 0.5f) * 194f)}"
                2 -> "DAMP $pct"
                3 -> "MIX $pct"
                else -> pct
            }
            ModuleKind.CRSH_1 -> when (paramIdx) {
                0 -> "SR ${hzStr(80.0 * 600.0.pow(v.toDouble()))}"
                1 -> "${1 + (v * 11f).roundToInt()} BIT"
                2 -> "MIX $pct"
                else -> pct
            }
            ModuleKind.TUN_1 -> if (v >= 0.5f) "REF C4 (261.6Hz)" else "REF A4 (440.0Hz)"
            ModuleKind.VCF_SEM -> when (paramIdx) {
                0 -> "CUT ${hzStr(24.0 * 2.0.pow(v * 9.3))}"
                1 -> "RES $pct"
                2 -> "MORPH ${if (v < 0.35f) "LP" else if (v < 0.65f) "NOTCH" else "HP"} $pct"
                3 -> "CV $pct"
                else -> pct
            }
            ModuleKind.VCF_DIO -> when (paramIdx) {
                0 -> "CUT ${hzStr(28.0 * 2.0.pow(v * 9.0))}"
                1 -> "RES $pct"
                2 -> "CV $pct"
                3 -> "DRIVE $pct"
                else -> pct
            }
            ModuleKind.VOX_PLUK -> when (paramIdx) {
                0 -> "TUNE ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "DAMP $pct"
                2 -> "BRIGHT $pct"
                3 -> "POS $pct"
                4 -> "BODY $pct"
                5 -> "EXC ${arrayOf("PICK", "MALLET", "BOW", "NOISE")[v.roundToInt().coerceIn(0, 3)]}"
                else -> pct
            }
            ModuleKind.VOX_ACID -> when (paramIdx) {
                0 -> "TUNE ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "CUT ${hzStr(45.0 * 2.0.pow(v * 8.2))}"
                2 -> "RESO $pct"
                3 -> "ENV $pct"
                4 -> "DECAY ${msStr(60.0 + v * 850.0)}"
                5 -> "DRIVE $pct"
                6 -> if (v >= 0.5f) "WAVE SQUARE" else "WAVE SAW"
                else -> pct
            }
            ModuleKind.VOX_BELL -> when (paramIdx) {
                0 -> "TUNE ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "RATIO ${arrayOf("0.5×", "1:1", "3:2", "2:1", "2.76 BELL", "3:1", "4:1", "5.4 CLNG")[v.roundToInt().coerceIn(0, 7)]}"
                2 -> "INDEX $pct"
                3 -> "IDEC ${msStr(15.0 * 2.0.pow(v * 7.5))}"
                4 -> "ADEC ${msStr(30.0 * 2.0.pow(v * 7.5))}"
                5 -> "FOLD $pct"
                6 -> "FDBK $pct"
                else -> pct
            }
            ModuleKind.VOX_DRON -> when (paramIdx) {
                0 -> "TUNE ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "CHORD ${arrayOf("OCT", "5TH", "MIN", "MAJ", "MIN7", "MAJ9", "SUS4", "CLUST")[v.roundToInt().coerceIn(0, 7)]}"
                2 -> "DETUNE $pct"
                3 -> "CUT ${hzStr(80.0 * 2.0.pow(v * 7.5))}"
                4 -> "DRIFT $pct"
                5 -> "CHORUS $pct"
                else -> pct
            }
            ModuleKind.VOX_FORM -> when (paramIdx) {
                0 -> "TUNE ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "VOWEL ${arrayOf("A", "E", "I", "O", "U")[(v * 4f).roundToInt().coerceIn(0, 4)]} $pct"
                2 -> "SHIFT $pct"
                3 -> "RESO $pct"
                4 -> "BREATH $pct"
                5 -> "DECAY ${msStr(40.0 + v * 1400.0)}"
                else -> pct
            }
            ModuleKind.VOX_CHIP -> when (paramIdx) {
                0 -> "TUNE ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "WAVE ${arrayOf("12.5% PLS", "25% PLS", "50% SQR", "4-BIT TRI")[v.roundToInt().coerceIn(0, 3)]}"
                2 -> "ARP ${arrayOf("OFF", "MINOR", "MAJOR", "OCTAVE", "FIFTH", "DIM")[v.roundToInt().coerceIn(0, 5)]}"
                3 -> "ARPSPD ${(12f + v * 52f).roundToInt()} Hz"
                4 -> "VIB $pct"
                5 -> "DECAY ${msStr(30.0 + v * 1100.0)}"
                else -> pct
            }
            ModuleKind.DRM_POPK -> when (paramIdx) {
                0 -> "KTUN ${(36f + v * 58f).roundToInt()} Hz"
                1 -> "KDEC ${msStr(60.0 + v * 550.0)}"
                2 -> "BTUN ${(130f + v * 280f).roundToInt()} Hz"
                3 -> "BDEC ${msStr(35.0 + v * 280.0)}"
                4 -> "CLAVE ${hzStr(1100.0 + v * 1800.0)}"
                5 -> "PUNCH $pct"
                else -> pct
            }
            ModuleKind.DRM_MTL78 -> when (paramIdx) {
                0 -> "METAL $pct"
                1 -> "HDEC ${msStr(15.0 + v * 450.0)}"
                2 -> "TAMB $pct"
                3 -> "GSPD ${(18f + v * 65f).roundToInt()} Hz"
                4 -> "GLEN ${msStr(60.0 + v * 420.0)}"
                5 -> "TONE $pct"
                else -> pct
            }
            ModuleKind.DRM_MINIP -> when (paramIdx) {
                0 -> "TUNE $pct"
                1 -> "SNARE $pct"
                2 -> "QUIJ $pct"
                3 -> "BRUSH $pct"
                4 -> "DECAY $pct"
                5 -> "AGE $pct"
                else -> pct
            }
            ModuleKind.DRM_ZAP -> when (paramIdx) {
                0 -> "PITCH ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "SWEEP ${signedPct((v - 0.5f) * 200f)}"
                2 -> "STIME ${msStr(15.0 + v * 550.0)}"
                3 -> "DECAY ${msStr(40.0 + v * 1100.0)}"
                4 -> "SNAP $pct"
                5 -> "CURVE ${arrayOf("EXP", "LIN", "BOUNCE")[v.roundToInt().coerceIn(0, 2)]}"
                else -> pct
            }
            ModuleKind.DRM_CLNG -> when (paramIdx) {
                0 -> "PITCH ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "METAL $pct"
                2 -> "CHAOS $pct"
                3 -> "DECAY ${msStr(30.0 + v * 1200.0)}"
                4 -> "GRIT $pct"
                5 -> "SNAP $pct"
                else -> pct
            }
            ModuleKind.DRM_BONG -> when (paramIdx) {
                0 -> "LO.P ${(85f + v * 260f).roundToInt()} Hz"
                1 -> "LO.D ${msStr(30.0 + v * 420.0)}"
                2 -> "HI.P ${(145f + v * 420f).roundToInt()} Hz"
                3 -> "HI.D ${msStr(25.0 + v * 360.0)}"
                4 -> "FM $pct"
                5 -> "VACT $pct"
                else -> pct
            }
            ModuleKind.SEQ_DUAL8 -> when (paramIdx) {
                0 -> "${(40f + v * 200f).roundToInt()} BPM"
                1 -> if (v >= 0.5f) "RUN" else "STOP"
                2 -> "LAST ${v.roundToInt().coerceIn(1, 8)}"
                3 -> "DIR ${arrayOf("FWD", "REV", "PEND", "RND", "CV ADDR")[v.roundToInt().coerceIn(0, 4)]}"
                4 -> "GLIDE $pct"
                in 5..12 -> "A${paramIdx - 4} ${noteName((v * 24f).roundToInt())}"
                in 13..20 -> "B${paramIdx - 12} ${((v * 50f).roundToInt() / 10.0)}V"
                in 21..28 -> "S${paramIdx - 20} ${arrayOf("OFF", "TR1", "TR2")[v.roundToInt().coerceIn(0, 2)]}"
                29 -> "FIRST ${v.roundToInt().coerceIn(1, 8)}"
                30 -> "RNG ${arrayOf("1V", "2V", "4V", "QNT 2V")[v.roundToInt().coerceIn(0, 3)]}"
                31 -> "GATE $pct"
                32 -> if (v >= 0.5f) "SKIP OFF" else "PLAY OFF"
                33 -> "STEP +1"
                34 -> "RESET"
                35 -> if (v >= 0.5f) "ROW B: INDEP" else "ROW B: LINKED"
                36 -> if (v >= 0.5f) "B:RUN" else "B:STOP"
                37 -> "B:FIRST ${v.roundToInt().coerceIn(1, 8)}"
                38 -> "B:LAST ${v.roundToInt().coerceIn(1, 8)}"
                39 -> "B:DIR ${arrayOf("FWD", "REV", "PEND", "RND", "CV ADDR")[v.roundToInt().coerceIn(0, 4)]}"
                40 -> "B:RNG ${arrayOf("1V", "2V", "5V", "QNT 2V")[v.roundToInt().coerceIn(0, 3)]}"
                41 -> "B:GLD $pct"
                42 -> "B:${(40f + v * 200f).roundToInt()} BPM"
                43 -> "B:STEP +1"
                44 -> "B:RESET"
                else -> pct
            }
            ModuleKind.SEQ_GRID8 -> when (paramIdx) {
                in 0..7 -> "CH${paramIdx + 1} MASK"
                8 -> "MUTES"
                in 9..16 -> "L${paramIdx - 8} ${v.roundToInt().coerceIn(1, 16)}"
                17 -> "${(40f + v * 200f).roundToInt()} BPM"
                18 -> if (v >= 0.5f) "RUN" else "STOP"
                19 -> when (v.roundToInt().coerceIn(0, 2)) {
                    0 -> "STEPS 1-8"
                    1 -> "STEPS 9-16"
                    else -> "ALL 16 WIDE"
                }
                else -> pct
            }
            ModuleKind.SEQ_CART4 -> when (paramIdx) {
                in 0..15 -> "C${paramIdx + 1} ${noteName(v.roundToInt())}"
                16 -> "MODE ${arrayOf("WRAP", "SNAKE", "PING", "RND")[v.roundToInt().coerceIn(0, 3)]}"
                17 -> "SCALE ${WAVE6_SCALES[v.roundToInt().coerceIn(0, WAVE6_SCALES.lastIndex)]}"
                18 -> "GLIDE $pct"
                else -> pct
            }
            ModuleKind.SEQ_TURG1 -> when (paramIdx) {
                0 -> when {
                    v >= 0.96f -> "LOCKED"
                    v <= 0.04f -> "INV LOOP"
                    else -> "LOCK $pct"
                }
                1 -> "LEN ${TURG_LENS[v.roundToInt().coerceIn(0, 6)]}"
                2 -> "RNG ${((0.5f + v * 3f) * 10f).roundToInt() / 10.0} OCT"
                3 -> "SCALE ${WAVE6_SCALES[v.roundToInt().coerceIn(0, WAVE6_SCALES.lastIndex)]}"
                4 -> "DENS $pct"
                else -> pct
            }
            ModuleKind.CLK_POLY6 -> when (paramIdx) {
                0 -> "${(40f + v * 200f).roundToInt()} BPM"
                1 -> if (v >= 0.5f) "RUN" else "STOP"
                2 -> "PHASE ${(v * 180f).roundToInt()}°"
                3 -> "MOD ${POLY6_MODS[v.roundToInt().coerceIn(0, 4)]}"
                in 4..9 -> "CH${paramIdx - 3} ${POLY6_RATIOS[v.roundToInt().coerceIn(0, 12)]}"
                in 10..15 -> "CH${paramIdx - 9} ${if (v >= 0.5f) "MUTE" else "ON"}"
                else -> pct
            }
            ModuleKind.CV_PROG4 -> when (paramIdx) {
                0 -> "DIV ${arrayOf("4", "8", "16", "32")[v.roundToInt().coerceIn(0, 3)]}"
                in 2..5 -> "B${paramIdx - 1} ${NOTE_NAMES[v.roundToInt().coerceIn(0, 11)]}"
                in 6..9 -> "B${paramIdx - 5} ${PROG4_QUALS[v.roundToInt().coerceIn(0, 5)]}"
                else -> pct
            }
            ModuleKind.CV_CHRD3 -> when (paramIdx) {
                0 -> "SCALE ${WAVE6_SCALES[v.roundToInt().coerceIn(0, WAVE6_SCALES.lastIndex)]}"
                1 -> "KEY ${NOTE_NAMES[v.roundToInt().coerceIn(0, 11)]}"
                2 -> "VOIC ${CHRD3_VOICINGS[v.roundToInt().coerceIn(0, 4)]}"
                3 -> if (v >= 0.5f) "SPREAD +OCT" else "SPREAD NORM"
                else -> pct
            }
            ModuleKind.SEQ_MARK1 -> when (paramIdx) {
                0 -> "GRAV $pct"
                1 -> "LEAP $pct"
                2 -> "DENS $pct"
                3 -> "SCALE ${WAVE6_SCALES[v.roundToInt().coerceIn(0, WAVE6_SCALES.lastIndex)]}"
                4 -> "KEY ${NOTE_NAMES[v.roundToInt().coerceIn(0, 11)]}"
                5 -> "RNG ${((1f + v * 2f) * 10f).roundToInt() / 10.0} OCT"
                else -> pct
            }
            ModuleKind.CLK_SWNG4 -> when (paramIdx) {
                0 -> "${(40f + v * 200f).roundToInt()} BPM"
                1 -> if (v >= 0.5f) "RUN" else "STOP"
                2 -> "SWING ${(50f + v * 22f).roundToInt()}%"
                3 -> "HUMAN $pct"
                4 -> "ACC /${arrayOf(2, 3, 4, 6, 8)[v.roundToInt().coerceIn(0, 4)]}"
                5 -> "PW $pct"
                else -> pct
            }
            ModuleKind.MOD_QUADL -> when (paramIdx) {
                0 -> "RATE ${hzStr(0.05 * 2.0.pow(v * 8.5))}"
                1 -> "SPRD $pct"
                2 -> "DEPTH $pct"
                3 -> "MODE ${QUADL_MODES[v.roundToInt().coerceIn(0, 3)]}"
                4 -> "WAVE ${QUADL_SHAPES[v.roundToInt().coerceIn(0, 3)]}"
                5 -> if (v >= 0.5f) "±5V BI" else "0-10V UNI"
                else -> pct
            }
            ModuleKind.MOD_CURV8 -> when (paramIdx) {
                0 -> "RATE ${hzStr(0.25 * 2.0.pow(v * 6.5))}"
                1 -> "SMTH $pct"
                2 -> if (v >= 0.5f) "LOOP" else "1-SHOT"
                3 -> if (v >= 0.5f) "±5V BI" else "0-5V UNI"
                4 -> "LEN ${v.roundToInt().coerceIn(1, 8)}"
                in 5..12 -> "S${paramIdx - 4} $pct"
                else -> pct
            }
            ModuleKind.CV_SH2 -> when (paramIdx) {
                0 -> "SLW A $pct"
                1 -> if (v >= 0.5f) "A: T&H" else "A: S&H"
                2 -> "SLW B $pct"
                3 -> if (v >= 0.5f) "B: T&H" else "B: S&H"
                else -> pct
            }
            ModuleKind.OSC_FDIV2 -> when (paramIdx) {
                0 -> "DIV A /${1 + (v * 15f).roundToInt()}"
                1 -> "DIV B /${1 + (v * 15f).roundToInt()}"
                2 -> "MIX A $pct"
                3 -> "MIX B $pct"
                4 -> "DRY $pct"
                5 -> arrayOf("AUDIO ±5V", "CLOCK 10V", "UNDERTONE")[v.roundToInt().coerceIn(0, 2)]
                else -> pct
            }
            ModuleKind.CV_ALU8 -> when (paramIdx) {
                0 -> "OP ${ALU8_OPS[v.roundToInt().coerceIn(0, 5)]}"
                1 -> "${2 + (v * 6f).roundToInt()} BITS"
                2 -> "THR ${signedTenths((v - 0.5f) * 10f)}V"
                3 -> "CHAOS $pct"
                4 -> "GLIDE $pct"
                else -> pct
            }
            ModuleKind.FX_RAIN8 -> when (paramIdx) {
                0 -> "TIME ${msStr(35.0 + v * v * 1450.0)}"
                1 -> "FDBK $pct"
                2 -> "PTCH ${signedInt(((v - 0.5f) * 24f).roundToInt())} ST"
                3 -> "TILT ${signedPct((v - 0.5f) * 200f)}"
                4 -> "MIX $pct"
                5 -> "PAT ${RAIN8_PATS[v.roundToInt().coerceIn(0, 5)]}"
                6 -> "${2 + v.roundToInt().coerceIn(0, 6)} TAPS"
                7 -> RAIN8_MODES[v.roundToInt().coerceIn(0, 2)]
                else -> pct
            }
            ModuleKind.FX_CLUD1 -> when (paramIdx) {
                0 -> "SIZE $pct"
                1 -> "DECAY $pct"
                2 -> "SHIM $pct"
                3 -> "DAMP $pct"
                4 -> "MIX $pct"
                5 -> if (v >= 0.5f) "FROZEN" else "LIVE"
                else -> pct
            }
            ModuleKind.FX_GRAN1 -> when (paramIdx) {
                0 -> "POS $pct"
                1 -> "SIZE ${msStr(18.0 + v * v * 300.0)}"
                2 -> "DENS ${(2f + v * 26f).roundToInt()} Hz"
                3 -> "PTCH ${signedInt(((v - 0.5f) * 24f).roundToInt())} ST"
                4 -> "MIX $pct"
                5 -> if (v >= 0.5f) "FROZEN" else "LIVE"
                else -> pct
            }
            ModuleKind.VOX_RESO3 -> when (paramIdx) {
                0 -> "TUNE ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "STRC $pct"
                2 -> "BRGT $pct"
                3 -> "DAMP $pct"
                4 -> "POS $pct"
                5 -> RESO3_MODELS[v.roundToInt().coerceIn(0, 2)]
                else -> pct
            }
            ModuleKind.MOD_CHAO1 -> when (paramIdx) {
                0 -> "SPD ${hzStr(0.25 * 2.0.pow(v * 9.5))}"
                1 -> "CHAOS $pct"
                2 -> "SCALE $pct"
                3 -> CHAO1_ATTS[v.roundToInt().coerceIn(0, 2)]
                else -> pct
            }
            ModuleKind.FX_TAPE3 -> when (paramIdx) {
                0 -> "RATE ${hzStr(0.22 + v * 2.8)}"
                1 -> "DEPTH $pct"
                2 -> "WOBL $pct"
                3 -> "WARM $pct"
                4 -> "MIX $pct"
                5 -> TAPE3_MODES[v.roundToInt().coerceIn(0, 2)]
                else -> pct
            }
            ModuleKind.PLAY_DSK4 -> DSK4_BANKS[v.roundToInt().coerceIn(0, 4)]
            ModuleKind.ENV_FUNC4 -> when (paramIdx) {
                0 -> "RISE1 ${msStr(1.5 * 2.0.pow(v * 11.4))}"
                1 -> "FALL1 ${msStr(1.5 * 2.0.pow(v * 11.4))}"
                2 -> "CRV1 ${if (v < 0.35f) "LOG" else if (v > 0.65f) "EXP" else "LIN"}"
                3 -> if (v >= 0.5f) "CYC1 ON" else "CYC1 OFF"
                4 -> "RISE4 ${msStr(1.5 * 2.0.pow(v * 11.4))}"
                5 -> "FALL4 ${msStr(1.5 * 2.0.pow(v * 11.4))}"
                6 -> "CRV4 ${if (v < 0.35f) "LOG" else if (v > 0.65f) "EXP" else "LIN"}"
                7 -> if (v >= 0.5f) "CYC4 ON" else "CYC4 OFF"
                8, 9, 10, 11 -> "ATN${paramIdx - 7} ${signedPct((v - 0.5f) * 200f)}"
                else -> pct
            }
            ModuleKind.ENV_MSEG1 -> when (paramIdx) {
                0 -> "DLY ${msStr(v * v * 1500.0)}"
                1 -> "ATK ${msStr(1.5 * 2.0.pow(v * 11.4))}"
                2 -> "HLD ${msStr(v * v * 1200.0)}"
                3 -> "DEC ${msStr(1.5 * 2.0.pow(v * 11.4))}"
                4 -> "SUS $pct"
                5 -> "REL ${msStr(1.5 * 2.0.pow(v * 11.4))}"
                6 -> MSEG1_MODES[v.roundToInt().coerceIn(0, 2)]
                7 -> "CRV $pct"
                else -> pct
            }
            ModuleKind.MOD_VCA4 -> when (paramIdx) {
                in 0..3 -> "LVL${paramIdx + 1} $pct"
                4 -> if (v < 0.3f) "LIN" else if (v > 0.7f) "EXP" else "HYB $pct"
                else -> pct
            }
            ModuleKind.FX_DYN2 -> when (paramIdx) {
                0 -> "THR $pct"
                1 -> "RAT ${(1.5f + v * 10f).roundToInt()}:1"
                2 -> "REL ${msStr(30.0 + v * v * 450.0)}"
                3 -> "MKP +${(v * 12f).roundToInt()}dB"
                4 -> when {
                    v < 0.46f -> "DJ LP ${(v * 200f).roundToInt()}%"
                    v > 0.54f -> "DJ HP ${((v - 0.5f) * 200f).roundToInt()}%"
                    else -> "DJ OPEN"
                }
                5 -> if (v >= 0.5f) "LO KILL" else "LO LIVE"
                6 -> if (v >= 0.5f) "MID KILL" else "MID LIVE"
                7 -> if (v >= 0.5f) "HI KILL" else "HI LIVE"
                else -> pct
            }
            ModuleKind.OSC_WAVE1 -> when (paramIdx) {
                0 -> "${noteName(((v - 0.5f) * 48f).roundToInt())} ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "MORPH $pct"
                2 -> "FOLD $pct"
                3 -> "SUB $pct"
                4 -> WAVE1_BANKS[v.roundToInt().coerceIn(0, 7)]
                else -> pct
            }
            ModuleKind.OSC_HARM8 -> when (paramIdx) {
                0 -> "${noteName(((v - 0.5f) * 48f).roundToInt())} ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "TILT ${signedPct((v - 0.5f) * 200f)}"
                2 -> "O/E ${if (v < 0.42f) "ODD" else if (v > 0.58f) "EVEN" else "BAL"}"
                3 -> "DET $pct"
                in 4..11 -> "H${paramIdx - 3} $pct"
                else -> pct
            }
            ModuleKind.FX_VOC8 -> when (paramIdx) {
                0 -> "SHFT ${signedInt(((v - 0.5f) * 24f).roundToInt())}ST"
                1 -> "REL ${msStr(12.0 + v * v * 250.0)}"
                2 -> "SIBL $pct"
                3 -> "Q $pct"
                4 -> "MIX $pct"
                else -> pct
            }
            ModuleKind.FX_DRIV1 -> when (paramIdx) {
                0 -> "DRIV $pct"
                1 -> "BIAS ${signedPct((v - 0.5f) * 200f)}"
                2 -> "TILT ${signedPct((v - 0.5f) * 200f)}"
                3 -> "MIX $pct"
                4 -> DRIV1_MODES[v.roundToInt().coerceIn(0, 3)]
                else -> pct
            }
            ModuleKind.FX_FLNG1 -> when (paramIdx) {
                0 -> "RATE ${hzStr(0.05 * 2.0.pow(v * 6.8))}"
                1 -> "DPTH $pct"
                2 -> "MAN $pct"
                3 -> "FDBK ${signedPct((v - 0.5f) * 200f)}"
                4 -> "MIX $pct"
                5 -> FLNG1_MODES[v.roundToInt().coerceIn(0, 3)]
                else -> pct
            }
            ModuleKind.DRM_BRK8 -> when (paramIdx) {
                0 -> "${(80 + v * 120).roundToInt()} BPM"
                1 -> "PTCH ${signedInt(((v - 0.5f) * 24f).roundToInt())}ST"
                2 -> if (v < 0.18f) "STUT OFF" else if (v < 0.55f) "ROLL /2" else if (v < 0.80f) "ROLL /4" else "ROLL /8"
                3 -> "DEC $pct"
                4 -> "CRSH $pct"
                5 -> BRK8_KITS[v.roundToInt().coerceIn(0, 5)]
                6 -> if (v >= 0.5f) "REV ON" else "FWD"
                7 -> if (v >= 0.5f) "RUN" else "STOP"
                else -> pct
            }
            ModuleKind.MOD_OCTA8 -> when (paramIdx) {
                0 -> "RATE ${hzStr(0.5 + v * v * 11.5)}"
                1 -> "SHP $pct"
                2 -> "LVL $pct"
                3 -> "SPRD $pct"
                4 -> "JITT $pct"
                5 -> OCTA8_BANKS[v.roundToInt().coerceIn(0, 5)]
                6 -> if (v >= 0.5f) "RUN" else "STOP"
                else -> pct
            }
            ModuleKind.CV_TOOL6 -> when (paramIdx) {
                0 -> "MX.A ${signedPct((v - 0.5f) * 200f)}"
                1 -> "MX.B ${signedPct((v - 0.5f) * 200f)}"
                2 -> "OFFS ${signedTenths((v - 0.5f) * 10f)}V"
                3 -> "SLEW ${msStr(1.0 + v * v * 450.0)}"
                else -> pct
            }
            ModuleKind.OSC_PD1 -> when (paramIdx) {
                0 -> "${noteName(((v - 0.5f) * 48f).roundToInt())} ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "DIST $pct"
                2 -> "L2 ${signedInt(((v - 0.5f) * 24f).roundToInt())}ST"
                3 -> "DCW $pct"
                4 -> "DEC ${msStr(25.0 + v * v * 1400.0)}"
                5 -> PD1_WAVES[v.roundToInt().coerceIn(0, 6)]
                6 -> if (v >= 0.5f) "RING ON" else "MIX"
                else -> pct
            }
            ModuleKind.OSC_PHAS2 -> when (paramIdx) {
                0 -> "${noteName(((v - 0.5f) * 48f).roundToInt())} ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "RAT ${signedInt(((v - 0.5f) * 60f).roundToInt())}ST"
                2 -> "TZPM $pct"
                3 -> "FOLD $pct"
                4 -> "SYM ${signedPct((v - 0.5f) * 200f)}"
                5 -> arrayOf("SYM", "FOLD", "PWM", "RING", "AM")[(v * 4f).roundToInt().coerceIn(0, 4)]
                6 -> if (v >= 0.5f) "SYNC ON" else "SYNC OFF"
                7 -> if (v >= 0.5f) "MOD LFO" else "MOD AUD"
                else -> pct
            }
            // Wave 10 (v1.1.0)
            ModuleKind.SEQ_STAG8 -> when (paramIdx) {
                in 0..7 -> "S${paramIdx + 1} +${(v * 24f).roundToInt()}ST"
                in 8..15 -> "S${paramIdx - 7} ×${v.roundToInt().coerceIn(1, 8)}"
                in 16..23 -> arrayOf("1ST", "ALL", "HOLD", "REST", "RATCH", "SLIDE")[v.roundToInt().coerceIn(0, 5)]
                24 -> WAVE6_SCALES[v.roundToInt().coerceIn(0, 15)]
                25 -> "KEY ${NOTE_NAMES[v.roundToInt().coerceIn(0, 11)]}"
                26 -> arrayOf("FWD", "REV", "PING", "RAND")[v.roundToInt().coerceIn(0, 3)]
                27 -> "${v.roundToInt().coerceIn(1, 8)} STG"
                28 -> "GLD ${(4 + (v * 160f).roundToInt())}MS"
                29 -> "GATE $pct"
                30 -> "${(60f + v * 140f).roundToInt()} BPM"
                31 -> "STAGE ${v.roundToInt().coerceIn(0, 7) + 1}"
                else -> pct
            }
            ModuleKind.SEQ_DICE1 -> when (paramIdx) {
                0 -> WAVE6_SCALES[v.roundToInt().coerceIn(0, 15)]
                1 -> "KEY ${NOTE_NAMES[v.roundToInt().coerceIn(0, 11)]}"
                2 -> if (v >= 0.5f) "RHY LOCK" else "RHY LIVE"
                3 -> if (v >= 0.5f) "MEL LOCK" else "MEL LIVE"
                4 -> "DENS $pct"
                5 -> "VAR $pct"
                6 -> "${(1 + (v * 2f).roundToInt()).coerceIn(1, 3)} OCT"
                7 -> "BIAS $pct"
                8 -> "${v.roundToInt().coerceIn(4, 16)} STP"
                9 -> "REROLL"
                in 10..16 -> "D${paramIdx - 9} $pct"
                17 -> "${(60f + v * 140f).roundToInt()} BPM"
                18 -> "GATE $pct"
                else -> pct
            }
            ModuleKind.OSC_QVCO4 -> when (paramIdx) {
                0 -> "${noteName(((v - 0.5f) * 48f).roundToInt())} ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> arrayOf("INDEP", "UNISON", "CHORD", "OCTAVE")[v.roundToInt().coerceIn(0, 3)]
                2 -> arrayOf("SAW", "TRI", "PLS", "SIN")[v.roundToInt().coerceIn(0, 3)]
                3 -> "SPRD $pct"
                4 -> "PW ${(10 + (v * 80f).roundToInt())}%"
                5 -> "FM $pct"
                in 6..9 -> "T${paramIdx - 5} ${signedInt(((v - 0.5f) * 14f).roundToInt())}ST"
                10 -> "DRFT $pct"
                11 -> "DRIV $pct"
                else -> pct
            }
            ModuleKind.CV_VOIC4 -> when (paramIdx) {
                0 -> WAVE6_SCALES[v.roundToInt().coerceIn(0, 15)]
                1 -> "KEY ${NOTE_NAMES[v.roundToInt().coerceIn(0, 11)]}"
                2 -> arrayOf("DIAT", "MAJ7", "MIN7", "DOM7", "SUS4", "ADD9", "MIN9", "DIM7")[v.roundToInt().coerceIn(0, 7)]
                3 -> arrayOf("ROOT", "1ST", "2ND", "3RD")[v.roundToInt().coerceIn(0, 3)]
                4 -> arrayOf("CLOSE", "DROP2", "OPEN", "WIDE")[v.roundToInt().coerceIn(0, 3)]
                5 -> "LEAD $pct"
                6 -> "${(v * 120f).roundToInt()} MS"
                7 -> "${signedInt(((v - 0.5f) * 4f).roundToInt())} OCT"
                8 -> if (v >= 0.5f) "BASS LCK" else "BASS FREE"
                9 -> if (v >= 0.5f) "LATCH" else "CONT"
                else -> pct
            }
            ModuleKind.MOD_WOGL1 -> when (paramIdx) {
                0 -> hzStr(0.35 * 2.0.pow(v * 6.8))
                1 -> "CHAOS $pct"
                2 -> "INFL $pct"
                3 -> arrayOf("FREE", "SNAP 8", "SNAP 16")[v.roundToInt().coerceIn(0, 2)]
                4 -> hzStr(55.0 * 2.0.pow(v * 5.0))
                5 -> "SLEW $pct"
                6 -> "BRST $pct"
                7 -> if (v >= 0.5f) "UNI 0..5V" else "BIP ±5V"
                else -> pct
            }
            ModuleKind.VOX_CENT3 -> when (paramIdx) {
                0 -> "${noteName(((v - 0.5f) * 48f).roundToInt())} ${hzStr(130.8128 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> "TONC $pct"
                2 -> "CENT $pct"
                3 -> "FLUX $pct"
                4 -> arrayOf("MAJ", "MIN", "5TH", "SUS4", "MAJ7", "MIN7", "OCT", "JUST")[v.roundToInt().coerceIn(0, 7)]
                5 -> arrayOf("A", "E", "I", "O", "U")[(v * 4f).roundToInt().coerceIn(0, 4)] + " $pct"
                6 -> if (v >= 0.5f) "FROZEN" else "LIVE"
                7 -> "DEC ${(45 + (v * 2100f).roundToInt())}MS"
                8 -> "DET $pct"
                9 -> "DRIV $pct"
                10 -> "LVL $pct"
                else -> pct
            }
            ModuleKind.PLAY_ESP1 -> when (paramIdx) {
                0 -> "+${(v * 36f).roundToInt()} dB"
                1 -> "LO ${hzStr(20.0 * 2.0.pow(v * 6.6))}"
                2 -> "HI ${hzStr(220.0 * 2.0.pow(v * 6.0))}"
                3 -> "ATK ${(1 + (v * 149f).roundToInt())}MS"
                4 -> "REL ${(15 + (v * 785f).roundToInt())}MS"
                5 -> "THR $pct"
                6 -> "TRK $pct"
                7 -> "OFS ${signedInt(((v - 0.5f) * 48f).roundToInt())}ST"
                8 -> if (v >= 0.5f) "QNT SEMI" else "QNT FREE"
                else -> pct
            }
            ModuleKind.FX_LOOP4 -> when (paramIdx) {
                0 -> "TRK ${v.roundToInt().coerceIn(0, 3) + 1}"
                1 -> if (v >= 0.5f) "OVERDUB" else "PLAY"
                2 -> "DUB $pct"
                3 -> "WOBL $pct"
                4 -> "TONE $pct"
                5 -> "MIX $pct"
                6 -> "${v.roundToInt().coerceIn(0, 3) + 1}S LOOP"
                7 -> "CLEAR"
                in 8..11 -> "L${paramIdx - 7} $pct"
                in 12..15 -> {
                    val mul = 2.0.pow((v - 0.5) * 2.0)
                    "S${paramIdx - 11} ${(mul * 100.0).roundToInt() / 100.0}×"
                }
                in 16..19 -> if (v >= 0.5f) "T${paramIdx - 15} REV" else "T${paramIdx - 15} FWD"
                in 20..23 -> "P${paramIdx - 19} ${signedPct((v - 0.5f) * 200f)}"
                24 -> if (v >= 0.5f) "PAUSED" else "RUN"
                else -> pct
            }
            // Wave 11 (v1.2.0-dev)
            ModuleKind.CV_MRPH4 -> when (paramIdx) {
                0 -> "X $pct"
                1 -> "Y $pct"
                2 -> "SLEW ${msStr(2.0 + v * v * 350.0)}"
                3 -> arrayOf("0..5V", "±5V", "0..10V")[v.roundToInt().coerceIn(0, 2)]
                4 -> arrayOf("NW", "NE", "SW", "SE")[v.roundToInt().coerceIn(0, 3)]
                5 -> "RAND"
                in 6..21 -> {
                    val cNames = arrayOf("NW", "NE", "SW", "SE")
                    val ci = (paramIdx - 6) / 4
                    val ch = ((paramIdx - 6) % 4) + 1
                    "${cNames[ci]} C$ch $pct"
                }
                else -> pct
            }
            ModuleKind.SEQ_PROB4 -> when (paramIdx) {
                0 -> "${(50f + v * 180f).roundToInt()} BPM"
                1 -> if (v >= 0.5f) "RUN" else "STOP"
                2 -> "SCENE S${v.roundToInt().coerceIn(0, 3) + 1}"
                3 -> WAVE6_SCALES[v.roundToInt().coerceIn(0, 15)]
                4 -> "LANE ${v.roundToInt().coerceIn(0, 3) + 1}"
                5 -> "LEN ${v.roundToInt().coerceIn(1, 8)}"
                in 6..9 -> "R${paramIdx - 5} $pct"
                in 10..13 -> "G${paramIdx - 9} $pct"
                14 -> "MUTES"
                15 -> "REROLL"
                in 16..47 -> {
                    val l = (paramIdx - 16) / 8 + 1
                    val s = (paramIdx - 16) % 8 + 1
                    "L${l}·S$s $pct"
                }
                else -> pct
            }
            ModuleKind.VCF_OTA2 -> when (paramIdx) {
                0 -> "CUT ${hzStr(26.0 * 2.0.pow(v * 9.3))}"
                1 -> "RES $pct"
                2 -> if (v < 0.015f) "HPF OFF" else "HPF ${hzStr(18.0 * 2.0.pow(v * 7.5))}"
                3 -> if (v >= 0.5f) "12 dB" else "24 dB"
                4 -> arrayOf("STEREO", "DUAL SPRD", "SERIES")[v.roundToInt().coerceIn(0, 2)]
                5 -> "CV $pct"
                6 -> "KEY $pct"
                7 -> "DRV $pct"
                8 -> "SPRD $pct"
                else -> pct
            }
            ModuleKind.MOD_CP3 -> when (paramIdx) {
                in 0..2 -> "CH${paramIdx + 1} $pct"
                3 -> "DRV $pct"
                4 -> "FEED $pct"
                5 -> "TONE $pct"
                6 -> arrayOf("ASYM CP3", "TUBE", "HARD")[v.roundToInt().coerceIn(0, 2)]
                else -> pct
            }
            ModuleKind.OSC_RING2 -> when (paramIdx) {
                0 -> "${noteName(((v - 0.5f) * 48f).roundToInt())} ${hzStr(261.6256 * 2.0.pow((v - 0.5) * 4.0))}"
                1 -> arrayOf("TRI", "SAW", "PW", "NOIS")[v.roundToInt().coerceIn(0, 3)]
                2 -> "PW ${(8 + (v * 84f).roundToInt())}%"
                3 -> "T2 ${signedInt(((v - 0.5f) * 24f).roundToInt())}ST"
                4 -> arrayOf("SAW", "SQR", "NARW", "RING")[v.roundToInt().coerceIn(0, 3)]
                5 -> "OCT ${arrayOf("-1", "0", "+1", "+2")[v.roundToInt().coerceIn(0, 3)]}"
                6 -> if (v >= 0.5f) "XOR RING" else "4Q RING"
                7 -> "XMOD $pct"
                8 -> "BAL $pct"
                9 -> if (v >= 0.5f) "SYNC ON" else "SYNC OFF"
                else -> pct
            }
            else -> pct
        }
    }

    val WAVE6_SCALES = arrayOf(
        "CHROM", "MAJOR", "MINOR", "P.MIN", "DORIAN",
        "P.MAJ", "PHRYG", "LYDIAN", "MIXOL", "H.MIN",
        "M.MIN", "BLUES", "WHOLE", "HIRAJ", "INSEN", "DIMIN",
    )
    val SCALE_FULL_NAMES = listOf(
        "CHROMATIC", "MAJOR (IONIAN)", "NATURAL MINOR", "MINOR PENTATONIC", "DORIAN",
        "MAJOR PENTATONIC", "PHRYGIAN", "LYDIAN", "MIXOLYDIAN", "HARMONIC MINOR",
        "MELODIC MINOR", "BLUES", "WHOLE TONE", "HIRAJOSHI", "IN SEN", "DIMINISHED",
    )
    val SCALE_MASKS = intArrayOf(
        0x0FFF, 0x0AB5, 0x05AD, 0x04A9, 0x06AD,
        0x0295, 0x05AB, 0x0AD5, 0x06B5, 0x09AD,
        0x0AAD, 0x04E9, 0x0555, 0x018D, 0x04A3, 0x0B6D,
    )
    val TURG_LENS = arrayOf(2, 4, 5, 7, 8, 12, 16)
    val POLY6_RATIOS = arrayOf("/8", "/6", "/5", "/4", "/3", "/2", "1×", "×2", "×3", "×4", "×5", "×6", "×8")
    val POLY6_MODS = arrayOf("NONE", "ROTATE", "HALF-T", "P-MUTE", "HUMAN")
    val PROG4_QUALS = arrayOf("MAJ", "MIN", "7", "MAJ7", "SUS4", "DIM")
    val CHRD3_VOICINGS = arrayOf("CLOSE", "OPEN", "DROP2", "SUS", "POWER")
    val QUADL_MODES = arrayOf("FREE", "QUAD90", "PHASE", "DIVIDE")
    val QUADL_SHAPES = arrayOf("SINE", "TRI", "SAW", "SQR")
    val ALU8_OPS = arrayOf("RUNGLER", "BIT XOR", "BIT AND", "ADD SUM", "SUB DIF", "BIT SHF")
    val RAIN8_PATS = arrayOf("EVEN", "EUCLID", "BOUNCE", "ACCEL", "DECEL", "PINGPG")
    val RAIN8_MODES = arrayOf("ECHO", "COMB", "FREEZE")
    val RESO3_MODELS = arrayOf("MODAL BAR", "SYMPATH", "STRING")
    val CHAO1_ATTS = arrayOf("LORENZ", "ROSSLER", "HALVORS")
    val TAPE3_MODES = arrayOf("DIMENS", "ENSEMB", "VHS TAPE")
    val DSK4_BANKS = arrayOf("CH 1–4", "CH 5–8", "CH 9–12", "CH 13–16", "AUX RET")
    val MSEG1_MODES = arrayOf("1-SHOT", "LOOP", "BOUNCE")
    val WAVE1_BANKS = arrayOf("ANALOG", "ORGAN", "GLASS", "VOCAL", "BRASS", "BELL", "METAL", "CHIP")
    val DRIV1_MODES = arrayOf("TAPE", "TUBE", "FUZZ", "FOLD")
    val FLNG1_MODES = arrayOf("TZ-FLNG", "JET", "BARB UP", "BARB DN")
    val BRK8_KITS = arrayOf("BROTHER", "THINK", "APACHE", "HOTPANT", "ELECTRO", "LIVE IN")
    val OCTA8_BANKS = arrayOf("POLYLFO", "GATES", "STEP CV", "ENVELOP", "SHIFT 8", "HYBRID")
    val PD1_WAVES = arrayOf("PD SAW", "PD SQR", "PD PLS", "DBL SIN", "RES SAW", "RES TRI", "RES TRP")

    fun jackName(kind: ModuleKind, portIdx: Int, isOut: Boolean): String {
        if (!isOut && portIdx >= CvExpanderRegistry.CV_PORT_BASE) {
            return "${CvExpanderRegistry.slotLabel(kind, portIdx - CvExpanderRegistry.CV_PORT_BASE)} CV"
        }
        livePanels[kind]?.let { return (if (isOut) it.outputs else it.inputs).getOrNull(portIdx) ?: "PORT" }
        return when (kind) {
        ModuleKind.VCO_COMPLEX -> if (isOut) arrayOf("OUT", "SUB", "SIN").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/OCT", "FM", "FOLD", "PWM").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VCF_SVF     -> if (isOut) arrayOf("OUT", "LP", "HP").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN", "CV", "FM", "RES").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.ENV_FUNC    -> if (isOut) arrayOf("ENV", "EOC").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("TRIG", "SLEW", "MOD").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.LFO_NOISE   -> if (isOut) arrayOf("OUT A", "OUT B", "NOISE", "S&H").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("RATE CV", "RST").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.SEQ_8       -> if (isOut) arrayOf("PITCH", "GATE", "CLK").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK IN", "RST").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.BUS_6       -> "${if (isOut) "RECV" else "SEND"} B${portIdx + 1}"
        ModuleKind.OUT_MASTER  -> arrayOf("IN L", "IN R").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VCA_MIX     -> if (isOut) arrayOf("OUT 1", "OUT 2", "MIX").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN 1", "CV 1", "IN 2", "CV 2", "AUX 3", "AUX 4").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.DLY_BBD     -> if (isOut) arrayOf("OUT L", "OUT R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN L", "IN R", "TIME CV", "FDBK CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.KEYS_PAD    -> arrayOf("V/OCT", "GATE", "PAD X", "PAD Y").getOrElse(portIdx) { "O$portIdx" }
        ModuleKind.REC_WAV     -> if (isOut) arrayOf("THRU L", "THRU R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN L", "IN R", "REC TRG").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VCO_TZFM    -> if (isOut) arrayOf("OUT", "SIN", "PLS").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/OCT", "TZFM", "SYNC").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VCF_LADDER  -> if (isOut) "OUT" else arrayOf("IN", "CV", "RES").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.ENV_ADSR    -> if (isOut) arrayOf("ENV", "INV").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("GATE", "RETRIG").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.FOLD_RING   -> if (isOut) arrayOf("FOLD", "RING").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN X", "IN Y", "FOLD CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.REV_SPRING  -> if (isOut) arrayOf("OUT L", "OUT R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN L", "IN R", "MIX CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.CLK_LOGIC   -> if (isOut) arrayOf("/2", "/4", "/8", "LOGIC", "CH A", "CH B").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK", "IN B", "RST").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.UTIL_ATTEN  -> if (isOut) arrayOf("OUT A", "OUT B", "MULT 1", "MULT 2", "MULT 3").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN A", "IN B", "MULT IN").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.A151_SWITCH -> if (isOut) arrayOf("COM OUT", "CH1", "CH2", "CH3", "CH4").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK", "RST", "COM IN", "IN 1", "IN 2", "IN 3", "IN 4").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.A156_QUANT  -> if (isOut) arrayOf("Q1", "CHG TRG", "Q2").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN 1", "TRIG", "IN 2").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.A170_SLEW   -> if (isOut) arrayOf("OUT 1", "OUT 2").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN 1", "IN 2").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.ADD_PREC    -> if (isOut) arrayOf("SUM", "INV").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN 1", "IN 2", "IN 3", "IN 4").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.SW_MULT     -> if (isOut) arrayOf("OUT 1", "OUT 2", "OUT 3", "OUT 4", "SUM").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN A", "IN B", "TOG 1", "TOG 2", "TOG 3", "TOG 4").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.LFSR_REG    -> if (isOut) arrayOf("DAC", "BIT 0", "BIT 3", "BIT 7", "NOISE").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK", "DATA", "RST").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.CXO_DUAL    -> if (isOut) arrayOf("TIMBRE", "CAR", "MOD", "RING").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/OCT", "MOD V/O", "FM CV", "FLD CV", "EXT FM").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.LPG_DUAL    -> if (isOut) arrayOf("OUT 1", "OUT 2", "MIX").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN 1", "CV 1", "IN 2", "CV 2").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.QAD_ENV     -> if (isOut) arrayOf("ENV 1", "ENV 2", "ENV 3", "ENV 4", "MIX").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("TRG 1", "TRG 2", "TRG 3", "TRG 4").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.SCOP_CRT    -> if (isOut) arrayOf("THRU A", "THRU B").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CH A / X", "CH B / Y").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.COMP_RECT   -> if (isOut) arrayOf("A > B", "A <= B", "WINDOW", "FULL |A|", "HALF +A").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN A", "IN B / TH").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.POL_SCALE   -> if (isOut) arrayOf("OUT A", "OUT B", "SUM", "DIFF").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN A", "CV A", "IN B", "CV B").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.MIC_ENV     -> if (isOut) arrayOf("AUDIO", "ENV", "GATE").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("EXT IN").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.MIX_4       -> if (isOut) arrayOf("OUT L", "OUT R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN 1", "IN 2", "IN 3", "IN 4", "PAN1 CV", "PAN2 CV", "PAN3 CV", "PAN4 CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.EUCL_4      -> if (isOut) arrayOf("TRG 1", "TRG 2", "TRG 3", "TRG 4", "ACCENT").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK IN", "RST").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.NOIS_SH     -> if (isOut) arrayOf("WHITE", "PINK", "RED", "METAL", "S&H A", "T&H B").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK A", "IN A", "CLK B", "IN B").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.XFAD_2      -> if (isOut) arrayOf("OUT 1", "OUT 2").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("A1", "B1", "CV 1", "A2", "B2", "CV 2").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.BOOL_4      -> if (isOut) arrayOf("AND", "OR", "XOR", "MIN", "MAX", "AVG").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN A", "IN B").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.FFB_4       -> if (isOut) arrayOf("MIX", "ODD", "EVEN").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN", "SHIFT CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VCF_JUNE    -> if (isOut) arrayOf("OUT L", "OUT R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN", "CV", "FM").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VCF_SK20    -> if (isOut) arrayOf("OUT", "HP OUT").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN", "HP CV", "LP CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.PLL_SYNC    -> if (isOut) arrayOf("VCO", "COMP", "SUB /2", "LPF CV", "LOCK").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("SIG IN", "FM CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.PHS_VC      -> if (isOut) arrayOf("OUT", "ALLPASS").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN", "FREQ CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.JOY_AXIS    -> if (isOut) arrayOf("NORTH", "SOUTH", "EAST", "WEST", "RADIAL", "X ±5V", "Y ±5V").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("X CV", "Y CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.ALIS_OSC    -> if (isOut) arrayOf("OUT", "SUB", "BIT NS").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/OCT", "SR CV", "MORPH CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.WOBL_LFO    -> if (isOut) arrayOf("OUT", "PHASED", "TRIG").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("FREQ CV", "MOD CV", "SYNC").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.SLOP_2      -> if (isOut) arrayOf("OUT 1", "OUT 2", "EOR 1", "EOC 2", "SUM", "OR MAX", "DIFF").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("TRG 1", "R1 CV", "F1 CV", "TRG 2", "R2 CV", "F2 CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.MTX_3       -> if (isOut) arrayOf("OUT 1", "OUT 2", "OUT 3").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN 1", "IN 2", "IN 3").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.SHFT_4      -> if (isOut) arrayOf("STG 1", "STG 2", "STG 3", "STG 4", "AVG").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CV IN", "CLK", "RST").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.BRST_1      -> if (isOut) arrayOf("BURST", "EOB", "ENV").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("TRIG", "CNT CV", "RATE CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.COMB_1      -> if (isOut) "OUT" else arrayOf("IN", "V/OCT", "FDBK CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.CRSH_1      -> if (isOut) "OUT" else arrayOf("IN", "CLK IN", "SR CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.TUN_1       -> if (isOut) arrayOf("THRU", "REF SIN").getOrElse(portIdx) { "O$portIdx" }
                                  else "IN"
        ModuleKind.VCF_SEM     -> if (isOut) arrayOf("MORPH", "BP").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN", "CV", "MORPH CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VCF_DIO     -> if (isOut) "OUT" else arrayOf("IN", "CV", "ACCENT").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VOX_PLUK    -> if (isOut) arrayOf("OUT", "ENV").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/OCT", "TRIG", "ACCENT", "DAMP CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VOX_ACID    -> if (isOut) arrayOf("OUT", "ENV").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/OCT", "GATE", "ACCENT", "SLIDE").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VOX_BELL    -> if (isOut) arrayOf("OUT", "ENV").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/OCT", "TRIG", "IDX CV", "FOLD CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VOX_DRON    -> if (isOut) arrayOf("OUT L", "OUT R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/OCT", "CHORD CV", "CUT CV", "GATE").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VOX_FORM    -> if (isOut) arrayOf("OUT", "ENV").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/OCT", "GATE", "VOWEL CV", "SHIFT CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VOX_CHIP    -> if (isOut) arrayOf("OUT", "ENV").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/OCT", "GATE", "ARP CV", "PW CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.DRM_POPK    -> if (isOut) arrayOf("MIX", "KICK", "PERC").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("KICK TRG", "BONGO TRG", "CLAVE TRG", "TUNE CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.DRM_MTL78   -> if (isOut) arrayOf("MIX", "HAT+TMB", "GUIRO").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("HAT TRG", "TAMB TRG", "GUIRO TRG", "DEC CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.DRM_MINIP   -> if (isOut) arrayOf("MIX", "AUX").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("BD TRG", "SD TRG", "QUIJ TRG", "CYM TRG").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.DRM_ZAP     -> if (isOut) arrayOf("OUT", "ENV").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("TRIG", "V/OCT", "SWEEP CV", "DEC CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.DRM_CLNG    -> if (isOut) arrayOf("OUT", "ENV").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("TRIG", "V/OCT", "METAL CV", "CHAOS CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.DRM_BONG    -> if (isOut) arrayOf("MIX", "LO OUT", "HI OUT").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("LO TRIG", "HI TRIG", "LO V/O", "HI V/O").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.SEQ_DUAL8   -> if (isOut) arrayOf("CV A", "CV B", "TRIG 1", "TRIG 2", "TRIG 1+2", "EOS").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK IN", "RST", "REV", "GLD CV", "ADDR CV", "FIRST CV", "LAST CV", "CLK B", "RST B").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.SEQ_GRID8   -> if (isOut) "TRG ${portIdx + 1}"
                                  else arrayOf("CLK IN", "RST", "ROT").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.SEQ_CART4   -> if (isOut) arrayOf("V/OCT", "GATE", "XY CV").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("X CLK", "Y CLK", "RST", "RND").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.SEQ_TURG1   -> if (isOut) arrayOf("V/OCT", "GATE", "PULSE").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK IN", "RST", "LCK CV", "LEN CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.CLK_POLY6   -> if (isOut) "CH ${portIdx + 1}"
                                  else arrayOf("CLK IN", "RST", "MOD", "PHS CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.CV_PROG4    -> if (isOut) arrayOf("ROOT", "3RD", "5TH", "7TH", "BAR").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK IN", "RST", "ADV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.CV_CHRD3    -> if (isOut) arrayOf("ROOT", "HRM 1", "HRM 2").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/OCT", "VOIC CV", "KEY CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.SEQ_MARK1   -> if (isOut) arrayOf("V/OCT", "GATE", "ACC").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK IN", "RST", "GRV CV", "LEAP CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.CLK_SWNG4   -> if (isOut) arrayOf("MAIN", "SWNG", "TRIP", "ACC").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK IN", "RST", "SWG CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.MOD_QUADL   -> if (isOut) "LFO ${portIdx + 1}"
                                  else arrayOf("RATE CV", "SPRD CV", "RST").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.MOD_CURV8   -> if (isOut) arrayOf("CV OUT", "EOC").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK IN", "RST", "SMTH CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.CV_SH2      -> if (isOut) arrayOf("OUT A", "OUT B").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN A", "TRG A", "IN B", "TRG B").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.OSC_FDIV2   -> if (isOut) arrayOf("DIV A", "DIV B", "MIX", "XOR").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN A", "DIV A CV", "IN B", "DIV B CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.CV_ALU8     -> if (isOut) arrayOf("DAC CV", "ALU OUT", "A > B", "BIT", "CARRY").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN A", "IN B", "CLK", "RST").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.FX_RAIN8    -> if (isOut) arrayOf("OUT L", "OUT R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN L", "IN R", "CLK IN", "TIME CV", "FDBK CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.FX_CLUD1    -> if (isOut) arrayOf("OUT L", "OUT R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN L", "IN R", "SIZE CV", "DEC CV", "SHIM CV", "FRZ GATE").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.FX_GRAN1    -> if (isOut) arrayOf("OUT L", "OUT R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN L", "IN R", "POS CV", "PITCH CV", "FRZ GATE").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VOX_RESO3   -> if (isOut) arrayOf("ODD L", "EVEN R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("EXCITE", "V/OCT", "STRC CV", "BRGT CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.MOD_CHAO1   -> if (isOut) arrayOf("X ±5V", "Y ±5V", "Z 0-5V", "LOBE TRG").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("SPD CV", "CHAOS CV", "RST").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.FX_TAPE3    -> if (isOut) arrayOf("OUT L", "OUT R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN L", "IN R", "RATE CV", "WOBL CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.PLAY_DSK4   -> if (isOut) arrayOf("AUX A L", "AUX A R", "AUX B L", "AUX B R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("DESK IN 1", "DESK IN 2", "DESK IN 3", "DESK IN 4").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.ENV_FUNC4   -> if (isOut) arrayOf("OUT 1", "OUT 4", "EOR 1", "EOC 4", "SUM", "INV SUM", "OR MAX").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("TRIG 1", "SIG 1", "BOTH 1", "IN 2 (+10V)", "IN 3 (+5V)", "TRIG 4", "SIG 4", "BOTH 4").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.ENV_MSEG1   -> if (isOut) arrayOf("ENV", "INV", "EOC").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("GATE", "SPD CV", "DEC CV", "RST").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.MOD_VCA4    -> if (isOut) arrayOf("OUT 1", "OUT 2", "OUT 3", "MIX").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN 1", "CV 1", "IN 2", "CV 2", "IN 3", "CV 3", "IN 4", "CV 4").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.FX_DYN2     -> if (isOut) arrayOf("OUT L", "OUT R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN L", "IN R", "SIDECHAIN", "SWEEP CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.OSC_WAVE1   -> if (isOut) arrayOf("OUT", "SUB").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/OCT", "MORPH CV", "BANK CV", "FOLD CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.OSC_HARM8   -> if (isOut) arrayOf("ALL OUT", "EVEN OUT").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/OCT", "TILT CV", "ODD/EV CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.FX_VOC8     -> if (isOut) arrayOf("ODD L", "EVEN R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("MOD IN", "CAR IN", "SHIFT CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.FX_DRIV1    -> if (isOut) arrayOf("OUT L", "OUT R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN L", "IN R", "DRIVE CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.FX_FLNG1    -> if (isOut) arrayOf("OUT L", "OUT R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN L", "IN R", "RATE CV", "MAN CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.DRM_BRK8    -> if (isOut) arrayOf("OUT L", "OUT R", "SLICE TRG").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK IN", "RST", "SLICE CV", "PITCH V/O", "STUT CV", "AUD CAP").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.MOD_OCTA8   -> if (isOut) "MOD ${portIdx + 1}"
                                  else arrayOf("CLK IN", "RST", "MOD CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.CV_TOOL6    -> if (isOut) arrayOf("INV -IN", "RECT |IN|", "MIX OUT", "RISE TRG", "FALL TRG", "OR MAX", "SLEW", "NOISE").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("INV IN", "MIX A", "MIX B", "EDGE IN", "OR A", "SLEW IN").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.OSC_PD1     -> if (isOut) arrayOf("OUT", "DCW ENV").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/OCT", "DIST CV", "TRIG", "SYNC").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.OSC_PHAS2   -> if (isOut) arrayOf("FINAL", "CARRIER", "MOD OUT").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CAR V/O", "MOD V/O", "IDX CV", "BUS CV", "EXT PM").getOrElse(portIdx) { "I$portIdx" }
        // Wave 10 (v1.1.0)
        ModuleKind.SEQ_STAG8   -> if (isOut) arrayOf("PITCH", "GATE", "RATCH", "EOS").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK", "RST", "DIR CV", "TRANS").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.SEQ_DICE1   -> if (isOut) arrayOf("PITCH", "GATE", "ACC", "VEL").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK", "RST", "DENS CV", "REROLL").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.OSC_QVCO4   -> if (isOut) arrayOf("OUT 1", "OUT 2", "OUT 3", "OUT 4", "MIX").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/O 1", "V/O 2", "V/O 3", "V/O 4", "FM", "SPRD CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.CV_VOIC4    -> if (isOut) arrayOf("V1", "V2", "V3", "V4", "STRM GT").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("ROOT V/O", "INV CV", "QUAL CV", "STRM TRG", "SPRD CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.MOD_WOGL1   -> if (isOut) arrayOf("STEP", "SMTH", "WOGL", "RING", "BURST", "CLK OUT").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK", "RATE CV", "CHAOS CV", "SNAP TRG").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VOX_CENT3   -> if (isOut) arrayOf("HARM", "CHIME", "SUB").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/OCT", "GATE", "CENT CV", "FLUX CV", "TILT CV", "FREEZE").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.PLAY_ESP1   -> if (isOut) arrayOf("AMP OUT", "BPF OUT", "ENV", "TRIG", "PITCH").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN", "BPF CV", "THR CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.FX_LOOP4    -> if (isOut) arrayOf("MIX L", "MIX R", "TRK 1", "TRK 2", "TRK 3", "TRK 4").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN L", "IN R", "CLK", "REC TRG", "SPD CV", "DUB CV").getOrElse(portIdx) { "I$portIdx" }
        // Wave 11 (v1.2.0-dev)
        ModuleKind.CV_MRPH4    -> if (isOut) arrayOf("CV 1", "CV 2", "CV 3", "CV 4").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("X CV", "Y CV", "RND TRG", "SLEW CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.SEQ_PROB4   -> if (isOut) arrayOf("G1", "G2", "G3", "G4", "CV 1", "CV 2", "CV 3", "CV 4").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("CLK", "RST", "SCN CV", "PRB CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.VCF_OTA2    -> if (isOut) arrayOf("OUT L", "OUT R").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN L", "IN R", "CUT CV", "RES CV", "HPF CV", "V/OCT").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.MOD_CP3     -> if (isOut) arrayOf("+OUT", "-OUT").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("IN 1", "IN 2", "IN 3", "DRV CV").getOrElse(portIdx) { "I$portIdx" }
        ModuleKind.OSC_RING2   -> if (isOut) arrayOf("MIX", "RING", "VCO 1", "VCO 2").getOrElse(portIdx) { "O$portIdx" }
                                  else arrayOf("V/O 1", "V/O 2", "FM", "PW CV", "RNG CV", "SYNC").getOrElse(portIdx) { "I$portIdx" }
        else -> "PORT"
        }
    }

    /** Returns (Full Parameter Name, concise help description) for discoverable footer readouts. */
    fun paramMeta(kind: ModuleKind, paramIdx: Int): Pair<String, String> = when (kind) {
        ModuleKind.VCO_COMPLEX -> when (paramIdx) {
            0 -> "Pitch" to "base oscillator frequency (1V/oct)"
            1 -> "Fine Tune" to "detune in semitones"
            2 -> "Waveform" to "saw, triangle, or pulse core"
            3 -> "Wavefold" to "harmonic folding drive"
            4 -> "FM Depth" to "frequency modulation index"
            5 -> "Pulse Width" to "duty cycle of pulse wave"
            else -> "Param" to ""
        }
        ModuleKind.VCF_SVF -> when (paramIdx) {
            0 -> "Cutoff" to "filter corner frequency"
            1 -> "Resonance" to "peak emphasis & self-oscillation"
            2 -> "Env Amount" to "CV modulation depth"
            3 -> "Filter Mode" to "low-pass, band-pass, or high-pass"
            4 -> "Drive" to "input saturation warmth"
            else -> "Param" to ""
        }
        ModuleKind.ENV_FUNC -> when (paramIdx) {
            0 -> "Rise Time" to "attack / upward slew speed"
            1 -> "Fall Time" to "decay / downward slew speed"
            2 -> "Cycle Mode" to "loop as LFO or trigger once"
            3 -> "Curve" to "linear to exponential slope"
            4 -> "Manual Ping" to "fires one cycle (great for Krell)"
            else -> "Param" to ""
        }
        ModuleKind.LFO_NOISE -> when (paramIdx) {
            0 -> "LFO Rate" to "modulation speed in Hz"
            1 -> "Output Level" to "CV amplitude up to ±5V"
            2 -> "LFO Shape" to "sine, tri, saw, square, or S&H"
            else -> "Param" to ""
        }
        ModuleKind.SEQ_8 -> when (paramIdx) {
            0 -> "Tempo" to "internal 16th-note clock BPM"
            1 -> "Transport" to "run or stop sequence"
            in 2..9 -> "Step Pitch" to "note offset from C4"
            in 10..17 -> "Step Gate" to "enable or mute trigger"
            else -> "Param" to ""
        }
        ModuleKind.BUS_6 -> "Bus Bank" to "selects 6-channel inter-display summing bank (A:1–6 .. D:19–24)"
        ModuleKind.OUT_MASTER -> "Master Level" to "final stereo output volume"
        ModuleKind.REC_WAV -> when (paramIdx) {
            0 -> "Record Arm" to "starts or stops 24-bit stereo WAV tape recording"
            else -> "Save Take" to "finalizes and writes the recorded WAV take to storage"
        }
        ModuleKind.VCA_MIX -> when (paramIdx) {
            in 0..3 -> "Channel Level" to "VCA/aux gain into mix"
            4 -> "Response" to "exponential or linear VCA curve"
            else -> "Param" to ""
        }
        ModuleKind.DLY_BBD -> when (paramIdx) {
            0 -> "Delay Time" to "echo spacing (15ms to 1.1s)"
            1 -> "Feedback" to "repeat decay amount"
            2 -> "Wet Mix" to "dry vs echoed signal"
            3 -> "Tape Tone" to "darkens repeat highs"
            4 -> "Stereo Spread" to "left/right echo offset"
            else -> "Param" to ""
        }
        ModuleKind.KEYS_PAD -> when (paramIdx) {
            3 -> "Glide" to "portamento slide between notes"
            else -> "Keyboard" to "playable 1V/oct pitch & gate"
        }
        ModuleKind.VCO_TZFM -> when (paramIdx) {
            0 -> "Pitch" to "carrier base frequency"
            1 -> "Thru-Zero FM" to "linear phase-reversing FM depth"
            2 -> "Waveform" to "sine, saw, or pulse carrier"
            3 -> "Fine Tune" to "fine pitch offset"
            else -> "Param" to ""
        }
        ModuleKind.VCF_LADDER -> when (paramIdx) {
            0 -> "Cutoff" to "24dB ladder or phaser center"
            1 -> "Resonance" to "feedback peak emphasis"
            2 -> "CV Depth" to "cutoff modulation amount"
            3 -> "Topology" to "24dB ladder or 4-stage phaser"
            4 -> "Drive" to "transistor saturation"
            else -> "Param" to ""
        }
        ModuleKind.ENV_ADSR -> when (paramIdx) {
            0 -> "Attack" to "rise time to peak"
            1 -> "Decay" to "fall time to sustain"
            2 -> "Sustain" to "held level while gate is high"
            3 -> "Release" to "fade time after gate off"
            else -> "Param" to ""
        }
        ModuleKind.FOLD_RING -> when (paramIdx) {
            0 -> "Fold Drive" to "multi-stage wavefolding depth"
            1 -> "Symmetry" to "adds even harmonics bias"
            2 -> "Ring Mix" to "4-quadrant X×Y ring modulation"
            else -> "Param" to ""
        }
        ModuleKind.REV_SPRING -> when (paramIdx) {
            0 -> "Decay" to "reverb tail length"
            1 -> "Damping" to "high-frequency absorption"
            2 -> "Wet Mix" to "dry vs reverberant blend"
            3 -> "Tank Mode" to "metallic spring or lush space"
            else -> "Param" to ""
        }
        ModuleKind.CLK_LOGIC -> when (paramIdx) {
            0 -> "Master Clock" to "internal tempo in BPM"
            1 -> "Probability" to "% chance pulse routes to CH1 vs CH2"
            2 -> "Logic Gate" to "AND or XOR combination"
            else -> "Param" to ""
        }
        ModuleKind.UTIL_ATTEN -> when (paramIdx) {
            0, 2 -> "Attenuverter" to "scales & inverts CV (-100%..+100%)"
            1, 3 -> "DC Offset" to "adds fixed voltage (-5V..+5V)"
            else -> "Param" to ""
        }
        ModuleKind.A151_SWITCH -> "Switch Steps" to "cycles 2, 3, or 4 active routes"
        ModuleKind.A156_QUANT -> when (paramIdx) {
            0 -> "Musical Scale" to "snaps incoming CV to scale tones"
            1 -> "Root Key" to "tonic note of active scale"
            2 -> "Octave Shift" to "transposes output in ±1V steps"
            else -> "Param" to ""
        }
        ModuleKind.A170_SLEW -> when (paramIdx) {
            0 -> "Slew Time" to "symmetric glide/portamento speed"
            1 -> "Rise Slew" to "upward smoothing time"
            2 -> "Fall Slew" to "downward smoothing time"
            else -> "Param" to ""
        }
        ModuleKind.ADD_PREC -> when (paramIdx) {
            0 -> "Octave" to "exact ±1V octave transposition"
            1 -> "Semitones" to "calibrated 1/12V transpose"
            in 2..5 -> "Input Polarity" to "add (+) or subtract (-) input"
            else -> "Param" to ""
        }
        ModuleKind.SW_MULT -> when (paramIdx) {
            in 0..3 -> "Route Switch" to "mutes or opens signal branch"
            4 -> "Switch Mode" to "toggle latch or hold momentary"
            else -> "Param" to ""
        }
        ModuleKind.LFSR_REG -> when (paramIdx) {
            0 -> "Clock Rate" to "slow generative CV to pitched noise"
            1 -> "Probability" to "% chance feedback bit flips each step"
            2 -> "Register Length" to "loop pattern size (4 to 16 bits)"
            3 -> "Tap Matrix" to "XOR feedback polynomial preset"
            4 -> "DAC Scale" to "stepped CV voltage range"
            else -> "Param" to ""
        }
        ModuleKind.CXO_DUAL -> when (paramIdx) {
            0 -> "Carrier Pitch" to "main oscillator frequency"
            1 -> "Modulator Ratio" to "mod oscillator pitch offset"
            2 -> "FM Index" to "thru-zero FM modulation depth"
            3 -> "Timbre Fold" to "West Coast wavefolder harmonics"
            4 -> "Symmetry" to "biases wavefolder for even overtones"
            5 -> "Mod Range" to "audio-rate FM or slow LFO"
            else -> "Param" to ""
        }
        ModuleKind.LPG_DUAL -> when (paramIdx) {
            0, 3 -> "Gate Offset" to "resting openness without CV"
            1, 4 -> "Vactrol Decay" to "organic photoresistor ring tail"
            2, 5 -> "Gate Mode" to "low-pass, combo LPG, or VCA"
            else -> "Param" to ""
        }
        ModuleKind.QAD_ENV -> when (paramIdx) {
            0, 2, 4, 6 -> "Attack" to "envelope rise speed"
            1, 3, 5, 7 -> "Decay" to "envelope fall tail"
            8 -> "Cascade" to "chains EOC of each env to next"
            9 -> "Cycle Loop" to "retriggers Ch1 after Ch4 finishes"
            else -> "Param" to ""
        }
        ModuleKind.SCOP_CRT -> when (paramIdx) {
            0 -> "Timebase" to "horizontal sweep decimation"
            1 -> "Vertical Gain" to "trace zoom scale"
            2 -> "Display Mode" to "dual T-Y waveform or X-Y Lissajous"
            3 -> "Trigger Sync" to "locks trace on rising zero-cross"
            else -> "Param" to ""
        }
        ModuleKind.COMP_RECT -> when (paramIdx) {
            0 -> "Threshold" to "voltage trip point (-5V..+5V)"
            1 -> "Window Width" to "gate range around threshold"
            else -> "Param" to ""
        }
        ModuleKind.POL_SCALE -> when (paramIdx) {
            0, 2 -> "Bipolar Gain" to "scales & inverts up to ±2×"
            1, 3 -> "DC Offset" to "shifts voltage up to ±5V"
            else -> "Param" to ""
        }
        ModuleKind.MIC_ENV -> when (paramIdx) {
            0 -> "Preamp Gain" to "boosts mic or external input"
            1 -> "Follower Attack" to "envelope transient response"
            2 -> "Follower Release" to "envelope decay smoothness"
            3 -> "Gate Threshold" to "level required to fire gate"
            4 -> "Mic Live" to "enables live device microphone"
            else -> "Param" to ""
        }
        ModuleKind.MIX_4 -> when (paramIdx) {
            in 0..3 -> "Channel Level" to "fader gain into stereo bus"
            in 4..7 -> "Stereo Pan" to "left-to-right placement"
            in 8..11 -> "Channel Mute" to "silences channel cleanly"
            else -> "Param" to ""
        }
        ModuleKind.EUCL_4 -> when (paramIdx) {
            0 -> "Tempo" to "internal 16th-note clock BPM"
            1, 4, 7, 10 -> "Pattern Steps" to "loop length (1 to 16 steps)"
            2, 5, 8, 11 -> "Euclidean Hits" to "evenly spaced triggers in loop"
            3, 6, 9, 12 -> "Rotation" to "shifts rhythm start phase"
            else -> "Param" to ""
        }
        ModuleKind.NOIS_SH -> when (paramIdx) {
            0 -> "Internal Rate" to "fallback S&H clock if unpatched"
            1 -> "Metal Pitch" to "tunes 6-osc metallic cymbal noise"
            2 -> "S&H Slew" to "glides stepped random voltages"
            3 -> "Ch B Mode" to "sample-and-hold or track-and-hold"
            else -> "Param" to ""
        }
        ModuleKind.XFAD_2 -> when (paramIdx) {
            0, 1 -> "Crossfade" to "morphs smoothly from A to B"
            2 -> "Fade Law" to "linear for CV or equal-power audio"
            else -> "Param" to ""
        }
        ModuleKind.BOOL_4 -> "Logic Threshold" to "voltage trip point for AND/OR/XOR"
        ModuleKind.FFB_4 -> when (paramIdx) {
            0 -> "Low Band" to "140 Hz resonant band gain"
            1 -> "Low-Mid Band" to "480 Hz resonant band gain"
            2 -> "High-Mid Band" to "1.5 kHz resonant band gain"
            3 -> "High Band" to "4.2 kHz resonant band gain"
            4 -> "Band Q" to "resonator sharpness / ring"
            5 -> "Spectral Shift" to "shifts all 4 bands together"
            else -> "Param" to ""
        }
        ModuleKind.VCF_JUNE -> when (paramIdx) {
            0 -> "Cutoff" to "warm 24dB OTA low-pass corner"
            1 -> "Resonance" to "smooth self-oscillating peak"
            2 -> "CV Amount" to "cutoff modulation depth"
            3 -> "Static HPF" to "4-step bass rolloff switch"
            4 -> "BBD Chorus" to "lush stereo triangle chorus I/II"
            5 -> "Drive" to "OTA input warmth"
            else -> "Param" to ""
        }
        ModuleKind.VCF_SK20 -> when (paramIdx) {
            0 -> "HP Cutoff" to "resonant high-pass corner"
            1 -> "HP Peak" to "diode-clipped high-pass scream"
            2 -> "LP Cutoff" to "resonant low-pass corner"
            3 -> "LP Peak" to "diode-clipped low-pass scream"
            4 -> "CV Depth" to "modulation amount to cutoffs"
            5 -> "Input Drive" to "pre-filter overdrive grit"
            else -> "Param" to ""
        }
        ModuleKind.PLL_SYNC -> when (paramIdx) {
            0 -> "Loop Lag" to "tracking slew (glitchy to smooth)"
            1 -> "Multiplier" to "divides feedback for 1×..16× pitch"
            2 -> "VCO Range" to "internal VCO center octave"
            3 -> "Comparator" to "XOR ring-like or wide-lock PFD"
            4 -> "VCO Wave" to "square, saw, or triangle output"
            else -> "Param" to ""
        }
        ModuleKind.PHS_VC -> when (paramIdx) {
            0 -> "Center Freq" to "all-pass corner (0.4Hz CV to 8kHz)"
            1 -> "Feedback" to "bipolar notch/peak resonance"
            2 -> "Phaser Mix" to "blend dry with phase-shifted wet"
            3 -> "All-Pass Stages" to "4, 6, or 8 cascaded poles"
            4 -> "Sweep LFO" to "internal modulation speed"
            5 -> "LFO Depth" to "set 0% for pure external CV"
            else -> "Param" to ""
        }
        ModuleKind.JOY_AXIS -> when (paramIdx) {
            0, 1 -> "Vector Axis" to "2D position driving N/S/E/W + Radial"
            2 -> "Motion Rec" to "records finger gesture on 2D pad"
            3 -> "Motion Loop" to "replays recorded 2D orbit forever"
            4 -> "Loop Speed" to "playback rate of recorded orbit"
            else -> "Param" to ""
        }
        ModuleKind.ALIS_OSC -> when (paramIdx) {
            0 -> "Pitch" to "base frequency (notches on C4 & A440)"
            1 -> "DAC Clock" to "variable sample rate (aliasing grit!)"
            2 -> "Bit Depth" to "2 to 12-bit DAC quantization"
            3 -> "Morph / Chord" to "wave shape or 3-note chord type"
            4 -> "Osc Mode" to "alias, chord, table, or digital noise"
            else -> "Param" to ""
        }
        ModuleKind.WOBL_LFO -> when (paramIdx) {
            0 -> "Rate" to "base physics clock speed"
            1 -> "Chaos / Mod" to "spring coupling, bounce, or chaos"
            2 -> "Phase Offset" to "phase spread between OUT & PHASED"
            3 -> "Physics Model" to "basic, twang, pendulum, stepped, twin"
            else -> "Param" to ""
        }
        ModuleKind.SLOP_2 -> when (paramIdx) {
            0, 3 -> "Rise Time" to "upward slope speed (CV-able)"
            1, 4 -> "Fall Time" to "downward slope speed (CV-able)"
            2, 5 -> "Cycle Mode" to "loop as LFO/VCO or trigger once"
            else -> "Param" to ""
        }
        ModuleKind.MTX_3 -> "Matrix Node" to "bipolar routing gain (-100%..+100%)"
        ModuleKind.SHFT_4 -> "Shift Register" to "clocks CV down 4 canon stages"
        ModuleKind.BRST_1 -> when (paramIdx) {
            0 -> "Burst Count" to "number of triggers per hit (1..16)"
            1 -> "Burst Rate" to "initial trigger speed in Hz"
            2 -> "Acceleration" to "bouncing-ball speed up or slow down"
            3 -> "Probability" to "% chance each burst hit fires"
            else -> "Manual Burst" to "fires one burst immediately"
        }
        ModuleKind.COMB_1 -> when (paramIdx) {
            0 -> "Resonator Pitch" to "1V/oct tuned comb frequency"
            1 -> "Feedback" to "string/pipe decay (+even/-odd modes)"
            2 -> "Damping" to "high-frequency string absorption"
            3 -> "Wet Mix" to "dry vs resonant comb blend"
            else -> "Param" to ""
        }
        ModuleKind.CRSH_1 -> when (paramIdx) {
            0 -> "Sample Rate" to "internal decimation clock (or CLK IN)"
            1 -> "Bit Depth" to "1 to 12-bit amplitude crusher"
            2 -> "Wet Mix" to "dry vs crushed signal"
            else -> "Param" to ""
        }
        ModuleKind.TUN_1 -> "Reference Pitch" to "pure A4 (440 Hz) or C4 (261.6 Hz) sine"
        ModuleKind.VCF_SEM -> when (paramIdx) {
            0 -> "Cutoff" to "12dB state-variable corner frequency"
            1 -> "Resonance" to "smooth 2-pole peak emphasis"
            2 -> "Filter Morph" to "sweeps LP ↔ Notch ↔ HP smoothly"
            3 -> "CV Depth" to "cutoff modulation depth"
            else -> "Param" to ""
        }
        ModuleKind.VCF_DIO -> when (paramIdx) {
            0 -> "Cutoff" to "18dB diode ladder corner frequency"
            1 -> "Resonance" to "asymmetric acid squelch peak"
            2 -> "CV Amount" to "envelope/LFO cutoff sweep"
            3 -> "Input Drive" to "diode saturation grit"
            else -> "Param" to ""
        }
        ModuleKind.VOX_PLUK -> when (paramIdx) {
            0 -> "String Pitch" to "1V/oct waveguide string fundamental"
            1 -> "String Damping" to "sustain length of plucked/bowed string"
            2 -> "Brightness" to "high-harmonic string crispness"
            3 -> "Pick Position" to "bridge (twangy) ↔ neck (warm hollow)"
            4 -> "Body Resonance" to "acoustic wood soundboard blend"
            else -> "Exciter" to "pick, warm mallet, continuous bow, or noise"
        }
        ModuleKind.VOX_ACID -> when (paramIdx) {
            0 -> "Bass Pitch" to "1V/oct acid voice pitch (default C3)"
            1 -> "Filter Cutoff" to "18dB diode ladder corner frequency"
            2 -> "Resonance" to "squelchy acid resonance peak"
            3 -> "Env Mod" to "depth of filter envelope sweep"
            4 -> "Decay" to "filter sweep decay time"
            5 -> "Overdrive" to "post-filter acid distortion grit"
            else -> "Waveform" to "sawtooth or hollow square core"
        }
        ModuleKind.VOX_BELL -> when (paramIdx) {
            0 -> "Carrier Pitch" to "1V/oct fundamental note pitch"
            1 -> "FM Ratio" to "harmonic or inharmonic bell ratio"
            2 -> "FM Index" to "peak thru-zero modulation brightness"
            3 -> "Index Decay" to "how fast FM overtones mellow out"
            4 -> "Amp Decay" to "vactrol-like amplitude ring tail"
            5 -> "Wavefold" to "West Coast harmonic folding"
            else -> "Mod Feedback" to "self-modulation brassy/gritty edge"
        }
        ModuleKind.VOX_DRON -> when (paramIdx) {
            0 -> "Root Pitch" to "1V/oct chord root frequency"
            1 -> "Chord Voicing" to "4-oscillator chord interval map"
            2 -> "Detune Swarm" to "analog spread across 4 voices"
            3 -> "Filter Cutoff" to "warm low-pass tone shaper"
            4 -> "Pitch Drift" to "slow organic stereo LFO wander"
            else -> "Stereo Chorus" to "lush quadrature stereo widening"
        }
        ModuleKind.VOX_FORM -> when (paramIdx) {
            0 -> "Voice Pitch" to "1V/oct vocal glottal fundamental"
            1 -> "Vowel Morph" to "sweeps formants smoothly A ↔ E ↔ I ↔ O ↔ U"
            2 -> "Formant Shift" to "shifts throat size (bass ↔ soprano)"
            3 -> "Formant Focus" to "sharpness of vocal resonance peaks"
            4 -> "Breath Noise" to "whisper air mixed into vocal tract"
            else -> "Release Decay" to "note tail after gate closes"
        }
        ModuleKind.VOX_CHIP -> when (paramIdx) {
            0 -> "Chip Pitch" to "1V/oct game-chip fundamental"
            1 -> "Chip Wave" to "12.5%, 25%, 50% pulse or 4-bit triangle"
            2 -> "Chord Arp" to "built-in tracker-style fast arpeggio"
            3 -> "Arp Speed" to "hardware arpeggio step rate (12–64 Hz)"
            4 -> "Vibrato" to "classic chiptune pitch wobble"
            else -> "Decay" to "4-bit stepped envelope decay"
        }
        ModuleKind.DRM_POPK -> when (paramIdx) {
            0 -> "Kick Tune" to "woody bridged-T kick pitch"
            1 -> "Kick Decay" to "kick boom duration"
            2 -> "Bongo Tune" to "analog bongo/conga resonator pitch"
            3 -> "Bongo Decay" to "bongo ring length"
            4 -> "Clave Pitch" to "damped twin-T woodblock/clave tone"
            else -> "Punch Drive" to "warm vintage analog saturation"
        }
        ModuleKind.DRM_MTL78 -> when (paramIdx) {
            0 -> "Metal Spread" to "tunes 6-oscillator Schmitt metallic bank"
            1 -> "Hat Decay" to "tight tick ↔ shimmery open hi-hat"
            2 -> "Tambourine" to "double-shake tambourine shimmer"
            3 -> "Guiro Speed" to "ratcheted guiro scraper ridge rate"
            4 -> "Guiro Length" to "duration of guiro scrape burst"
            else -> "Metal Tone" to "resonant bandpass brightness"
        }
        ModuleKind.DRM_MINIP -> when (paramIdx) {
            0 -> "Box Tune" to "master tuning of Pop-Box resonators"
            1 -> "Brush Snare" to "papery brushed snare noise level"
            2 -> "Quijada" to "vibrato-rattled jawbone woodblock depth"
            3 -> "Cymbal Brush" to "airy filtered brushed cymbal shine"
            4 -> "Master Decay" to "overall percussion ring time"
            else -> "Vintage Age" to "studio clean ↔ dusty 1966 lounge box"
        }
        ModuleKind.DRM_ZAP -> when (paramIdx) {
            0 -> "Base Pitch" to "resting drum pitch (1V/oct)"
            1 -> "Sweep Depth" to "bipolar pitch sweep (+down pew / -up)"
            2 -> "Sweep Time" to "how fast pitch sweeps to rest"
            3 -> "Drum Decay" to "overall voice decay length"
            4 -> "Strike Snap" to "transient stick click & noise burst"
            else -> "Bend Curve" to "exponential, linear, or disco bounce"
        }
        ModuleKind.DRM_CLNG -> when (paramIdx) {
            0 -> "Clang Pitch" to "fundamental metallic pitch (1V/oct)"
            1 -> "Metal Spread" to "inharmonic overtone ratio spread"
            2 -> "FM Chaos" to "3-operator cross-FM & ring depth"
            3 -> "Ring Decay" to "metallic anvil/pipe ring length"
            4 -> "Grit Drive" to "industrial wave-clipping distortion"
            else -> "Hammer Snap" to "initial metallic strike transient"
        }
        ModuleKind.DRM_BONG -> when (paramIdx) {
            0 -> "Low Pitch" to "low West Coast bongo fundamental"
            1 -> "Low Decay" to "low voice strike decay"
            2 -> "High Pitch" to "high bongo/timbale fundamental"
            3 -> "High Decay" to "high voice strike decay"
            4 -> "Timbale FM" to "woody FM overtone ping depth"
            else -> "Vactrol Tail" to "organic LPG ring & brightness tail"
        }
        ModuleKind.SEQ_DUAL8 -> when (paramIdx) {
            0 -> "Row A Tempo" to "internal Row A clock BPM when CLK IN is unpatched"
            1 -> "Start / Stop A" to "starts or pauses Row A step clock"
            2 -> "Last Step A" to "end step of Row A active loop bracket (1..8)"
            3 -> "Direction A" to "Row A playhead: FWD, REV, PENDULUM, RANDOM, or CV ADDR"
            4 -> "Row A Glide" to "portamento slew on CV A (and CV B when LINKED)"
            in 5..12 -> "Row A Step ${paramIdx - 4}" to "Row A voltage knob (1V / 2V / 4V / QNT 2V range)"
            in 13..20 -> "Row B Step ${paramIdx - 12}" to "Row B voltage knob (1V / 2V / 5V / QNT 2V range)"
            in 21..28 -> "3-Way Trigger Switch" to "up = TRIG 1, center = OFF/SKIP, down = TRIG 2"
            29 -> "First Step A" to "start step of Row A active loop bracket (1..8)"
            30 -> "Row A Range" to "1V, 2V, 4V, or quantized 2V chromatic snap"
            31 -> "Gate Width" to "trigger pulse length from 8 ms up to legato gate"
            32 -> "Skip Off Steps" to "when ON, steps switched to center OFF are skipped"
            33 -> "Manual Step A" to "advances Row A playhead one step forward immediately"
            34 -> "Manual Reset A" to "resets Row A playhead back to FIRST A immediately"
            35 -> "Row B Mode" to "LINKED (follows Row A) or INDEP (independent Row B playhead)"
            36 -> "Start / Stop B" to "starts or pauses independent Row B clock"
            37 -> "First Step B" to "start step of Row B independent loop bracket (1..8)"
            38 -> "Last Step B" to "end step of Row B independent loop bracket (1..8)"
            39 -> "Direction B" to "Row B independent playhead: FWD, REV, PEND, RND, or CV ADDR"
            40 -> "Row B Range" to "Row B CV scale: 1V, 2V, 5V, or quantized 2V chromatic snap"
            41 -> "Row B Glide" to "independent portamento slew on Row B CV"
            42 -> "Row B Tempo" to "independent Row B BPM when CLK B is unpatched"
            43 -> "Manual Step B" to "advances Row B playhead one step forward immediately"
            else -> "Manual Reset B" to "resets Row B playhead back to FIRST B immediately"
        }
        ModuleKind.SEQ_GRID8 -> when (paramIdx) {
            in 0..7 -> "Channel ${paramIdx + 1} Steps" to "16-step trigger pattern bitmask"
            8 -> "Channel Mutes" to "live performance mute switches"
            in 9..16 -> "Channel ${paramIdx - 8} Length" to "independent polymeter loop length (1..16)"
            17 -> "Internal Tempo" to "16th-note clock when CLK IN is unpatched"
            18 -> "Run / Stop" to "starts or pauses internal clock"
            else -> "Pattern Page" to "switches visible 8×8 grid between steps 1-8 and 9-16"
        }
        ModuleKind.SEQ_CART4 -> when (paramIdx) {
            in 0..15 -> "Grid Note" to "quantized pitch for cell (${paramIdx % 4 + 1},${paramIdx / 4 + 1})"
            16 -> "Traversal Mode" to "wrap, snake, ping-pong, or random walk"
            17 -> "Scale Quantizer" to "snaps 4×4 matrix notes to musical scale"
            else -> "Portamento Glide" to "smooths pitch transitions between cells"
        }
        ModuleKind.SEQ_TURG1 -> when (paramIdx) {
            0 -> "Loop Lock" to "100%=locked loop, 50%=random, 0%=double-length inverted loop"
            1 -> "Loop Length" to "shift-register loop length (2..16 steps)"
            2 -> "Octave Range" to "melodic pitch span (0.5..3.5 octaves)"
            3 -> "Scale Quantizer" to "quantizes shift-register output to musical scale"
            else -> "Gate Density" to "probability of firing gate on each clock step"
        }
        ModuleKind.CLK_POLY6 -> when (paramIdx) {
            0 -> "Master Tempo" to "internal BPM when CLK IN is unpatched"
            1 -> "Run / Stop" to "starts or pauses all 6 clock channels"
            2 -> "Phase Syncopation" to "offsets odd channels for instant polyrhythmic groove"
            3 -> "MOD Input Action" to "MOD trigger rotates ratios, half-times, ping-mutes, or humanizes"
            in 4..9 -> "Channel ${paramIdx - 3} Ratio" to "division or multiplication (/8..×8)"
            else -> "Channel ${paramIdx - 9} Mute" to "live performance mute toggle"
        }
        ModuleKind.CV_PROG4 -> when (paramIdx) {
            0 -> "Bar Length" to "clocks per chord stage (4, 8, 16, or 32)"
            in 2..5 -> "Bar ${paramIdx - 1} Root" to "chord root note (C..B)"
            else -> "Bar ${paramIdx - 5} Quality" to "MAJ, MIN, 7, MAJ7, SUS4, or DIM voicing"
        }
        ModuleKind.CV_CHRD3 -> when (paramIdx) {
            0 -> "Harmony Scale" to "diatonic scale used to build harmonies"
            1 -> "Key Root" to "musical key center (C..B)"
            2 -> "Voicing Style" to "close, open, drop-2, suspended, or power chord"
            else -> "Octave Spread" to "lifts top harmony voice up one octave"
        }
        ModuleKind.SEQ_MARK1 -> when (paramIdx) {
            0 -> "Tonal Gravity" to "pull back toward scale root and fifth"
            1 -> "Melodic Leap" to "stepwise motion ↔ wide arpeggio leaps"
            2 -> "Note Density" to "probability of playing note vs rest"
            3 -> "Scale" to "diatonic note palette"
            4 -> "Key Root" to "musical key center (C..B)"
            else -> "Octave Range" to "vertical pitch range for melody walker"
        }
        ModuleKind.CLK_SWNG4 -> when (paramIdx) {
            0 -> "Master Tempo" to "internal BPM when CLK IN is unpatched"
            1 -> "Run / Stop" to "starts or pauses master groove clock"
            2 -> "Swing Feel" to "delays odd 16th notes (50% straight → 72% heavy shuffle)"
            3 -> "Humanize Jitter" to "subtle organic micro-timing drift"
            4 -> "Accent Interval" to "fires ACC pulse every 2, 3, 4, 6, or 8 steps"
            else -> "Pulse Width" to "gate duration of output clock pulses"
        }
        ModuleKind.MOD_QUADL -> when (paramIdx) {
            0 -> "Master Rate" to "base LFO frequency (0.05 Hz .. 18 Hz)"
            1 -> "Spread / Phase" to "frequency spread or phase fan across the 4 LFOs"
            2 -> "Mod Depth" to "output amplitude scaling"
            3 -> "Sync Mode" to "free spread, true 90° quadrature, phase fan, or clock divide"
            4 -> "Waveform" to "sine, triangle, ramp saw, or square"
            else -> "Polarity" to "±5V bipolar or 0..+10V unipolar"
        }
        ModuleKind.MOD_CURV8 -> when (paramIdx) {
            0 -> "Internal Rate" to "playback speed when CLK IN is unpatched"
            1 -> "Curve Smooth" to "stepped bars (0%) ↔ silky spline automation (100%)"
            2 -> "Loop Mode" to "continuous loop or one-shot automation curve"
            3 -> "Polarity" to "0..+5V unipolar or ±5V bipolar CV"
            4 -> "Stage Length" to "active stages (1..8)"
            else -> "Stage ${paramIdx - 4} Level" to "automation curve height for step ${paramIdx - 4}"
        }
        ModuleKind.CV_SH2 -> when (paramIdx) {
            0 -> "Slew A" to "portamento glide on Channel A held voltage"
            1 -> "Mode A" to "Sample & Hold (edge) or Track & Hold (gate)"
            2 -> "Slew B" to "portamento glide on Channel B held voltage"
            else -> "Mode B" to "Sample & Hold (edge) or Track & Hold (gate)"
        }
        ModuleKind.OSC_FDIV2 -> when (paramIdx) {
            0 -> "Divide Ratio A" to "integer frequency divider /1../16 (CV-able)"
            1 -> "Divide Ratio B" to "second divider /1../16 (normals to IN A)"
            2 -> "Mix A Level" to "sub-octave A level in summed MIX"
            3 -> "Mix B Level" to "sub-octave B level in summed MIX"
            4 -> "Dry Level" to "original input level blended into MIX"
            else -> "Output Mode" to "±5V audio square, 0..10V clock, or undertone saw"
        }
        ModuleKind.CV_ALU8 -> when (paramIdx) {
            0 -> "ALU Operation" to "Rungler shift, XOR, AND, ADD, DIFF, or Bit-Shift"
            1 -> "Bit Resolution" to "active shift/ALU width (2 to 8 bits)"
            2 -> "Logic Threshold" to "analog-to-digital comparator threshold (-5V..+5V)"
            3 -> "Chaos Inject" to "probabilistic bit-flip injection in Rungler mode"
            else -> "DAC Glide" to "smooths stepped 8-bit DAC output"
        }
        ModuleKind.FX_RAIN8 -> when (paramIdx) {
            0 -> "Delay Span" to "total time across all 8 rhythmic taps (or CLK sync)"
            1 -> "Feedback" to "regeneration through pitch shifter & tilt filter"
            2 -> "Feedback Pitch" to "-12 to +12 semitone pitch shimmer in feedback loop"
            3 -> "Tilt Filter" to "dark low-pass (left) ↔ bright high-pass (right)"
            4 -> "Dry / Wet Mix" to "blend direct input with 8-tap stereo echoes"
            5 -> "Tap Rhythm" to "Even, Euclid, Bounce, Accel, Decel, or Ping-Pong"
            6 -> "Active Taps" to "number of rhythmic delay taps (2..8)"
            else -> "Delay Engine" to "Echo delay, tuned Comb resonator, or infinite Freeze"
        }
        ModuleKind.FX_CLUD1 -> when (paramIdx) {
            0 -> "Cloud Size" to "spatial tank length (VC-able via SZ.C)"
            1 -> "Decay Time" to "reverb tail length up to near-infinite wash"
            2 -> "Octave Shimmer" to "+1 octave pitch-shifted feedback sparkle (VC-able)"
            3 -> "High Damping" to "softens bright overtones inside the reverb cloud"
            4 -> "Dry / Wet Mix" to "blend dry signal with stereo shimmer cloud"
            else -> "Infinite Freeze" to "freezes current reverb tail forever (also FRZ gate!)"
        }
        ModuleKind.FX_GRAN1 -> when (paramIdx) {
            0 -> "Buffer Position" to "scrubs lookback point across 2-second capture loop"
            1 -> "Grain Size" to "window length per grain (18 ms .. 320 ms)"
            2 -> "Grain Density" to "rate of overlapping Hann-windowed grains"
            3 -> "Grain Pitch" to "-12 to +12 semitone grain playback speed (VC-able)"
            4 -> "Dry / Wet Mix" to "blend live input with granular cloud"
            else -> "Freeze Buffer" to "locks the 2-second capture loop for scrubbing"
        }
        ModuleKind.VOX_RESO3 -> when (paramIdx) {
            0 -> "Resonator Pitch" to "1V/oct fundamental note pitch (C4 = center)"
            1 -> "Structure" to "morphs harmonic string ↔ marimba ↔ bell ↔ plate"
            2 -> "Brightness" to "high-mode overtone shimmer & sustain"
            3 -> "Damping" to "short wooden knock ↔ long singing chime"
            4 -> "Strike Position" to "moves physical strike node across modes"
            else -> "Resonator Model" to "Modal bar/bell, Sympathetic strings, or Bowed string"
        }
        ModuleKind.MOD_CHAO1 -> when (paramIdx) {
            0 -> "Orbit Speed" to "glacial modulation drift up to audio-rate chaos"
            1 -> "Chaos Depth" to "stable orbit ↔ wild strange-attractor bifurcation"
            2 -> "Output Scale" to "attenuates X, Y, and Z voltage amplitude"
            else -> "Attractor Law" to "Lorenz butterfly, Rössler spiral, or Halvorsen 3-fold"
        }
        ModuleKind.FX_TAPE3 -> when (paramIdx) {
            0 -> "Ensemble Rate" to "speed of 3-phase chorus & tape wow LFOs"
            1 -> "Chorus Depth" to "stereo widening & pitch shimmer intensity"
            2 -> "Tape Wobble" to "analog wow & flutter pitch drift (VC-able)"
            3 -> "Tape Warmth" to "soft magnetic saturation, HF rolloff & subtle hiss"
            4 -> "Dry / Wet Mix" to "blend dry signal with stereo ensemble/tape"
            else -> "Stereo Mode" to "Dimension chorus, 3-phase Ensemble, or VHS Tape"
        }
        ModuleKind.PLAY_DSK4 -> "Desk Bank" to "routes 4 inputs to Desk strips 1–16 or stereo Aux A/B Returns"
        ModuleKind.ENV_FUNC4 -> when (paramIdx) {
            0, 4 -> "Rise Time" to "attack or upward slew speed"
            1, 5 -> "Fall Time" to "decay or downward slew speed"
            2, 6 -> "Slope Curve" to "logarithmic ↔ linear ↔ exponential response"
            3, 7 -> "Cycle Toggle" to "self-oscillate as audio/LFO function generator"
            in 8..11 -> "Attenuverter ${paramIdx - 7}" to "bipolar level into SUM / INV / OR bus (Ch2=+10V, Ch3=+5V norm)"
            else -> "Function" to ""
        }
        ModuleKind.ENV_MSEG1 -> when (paramIdx) {
            0 -> "Pre-Delay" to "wait time after gate before attack begins"
            1 -> "Attack" to "rise time to peak"
            2 -> "Hold" to "flat plateau duration at peak"
            3 -> "Decay" to "fall time to sustain (or bounce spacing)"
            4 -> "Sustain" to "held level while gate is active"
            5 -> "Release" to "fade time after gate drops"
            6 -> "Envelope Mode" to "1-Shot DAHDSR, Looping LFO, or Bouncing-Ball physics"
            else -> "Slope Curve" to "linear to snappy exponential decay shape"
        }
        ModuleKind.MOD_VCA4 -> when (paramIdx) {
            in 0..3 -> "Channel ${paramIdx + 1} Gain" to "VCA level (Ch 4 output sums cascading mix)"
            else -> "Response Curve" to "linear (CV) ↔ exponential (audio punch)"
        }
        ModuleKind.FX_DYN2 -> when (paramIdx) {
            0 -> "Threshold" to "compression trigger level (supports external Sidechain)"
            1 -> "Ratio" to "gentle glue (2:1) up to hard limiting (11:1)"
            2 -> "Release" to "pumping recovery speed"
            3 -> "Makeup Gain" to "boosts compressed signal"
            4 -> "DJ Sweep" to "center=open, left=Low-Pass sweep, right=High-Pass sweep"
            5, 6, 7 -> "Band Kill" to "instant DJ isolator band mute"
            else -> "Dynamics" to ""
        }
        ModuleKind.OSC_WAVE1 -> when (paramIdx) {
            0 -> "Pitch" to "1V/oct fundamental frequency (0V = C4)"
            1 -> "Table Morph" to "scans smoothly across selected wavetable"
            2 -> "Wavefold" to "adds rich folded overtones post-table"
            3 -> "Sub Level" to "blends -1 octave square sub into main out"
            else -> "Wavetable Bank" to "8 distinct spectral wavetable banks"
        }
        ModuleKind.OSC_HARM8 -> when (paramIdx) {
            0 -> "Pitch" to "1V/oct fundamental frequency (0V = C4)"
            1 -> "Spectral Tilt" to "darkens lows or brightens upper harmonics"
            2 -> "Odd / Even" to "crossfades hollow odd vs lush even harmonics"
            3 -> "Harmonic Detune" to "stretches upper partials into bells & shimmer"
            in 4..11 -> "Harmonic ${paramIdx - 3} Drawbar" to "additive sine partial level (drag across bars)"
            else -> "Harmonic" to ""
        }
        ModuleKind.FX_VOC8 -> when (paramIdx) {
            0 -> "Formant Shift" to "shifts synthesis filter bank ±1 octave (robot ↔ chipmunk)"
            1 -> "Envelope Release" to "smoothing time of the 8 band followers"
            2 -> "Sibilance" to "bypasses high-frequency consonants from MOD for clarity"
            3 -> "Filter Q" to "band sharpness from smooth choir to razor robotics"
            else -> "Dry / Wet Mix" to "blends carrier with 8-band vocoded stereo out"
        }
        ModuleKind.FX_DRIV1 -> when (paramIdx) {
            0 -> "Saturation Drive" to "input gain into analog waveshaper"
            1 -> "Asymmetric Bias" to "shifts DC bias for rich even-order tube harmonics"
            2 -> "Tilt EQ" to "one-knob dark warmth ↔ bright bite tone balance"
            3 -> "Dry / Wet Mix" to "parallel compression/saturation blend"
            else -> "Analog Circuit" to "Warm Tape, Triode Tube, Octave Fuzz, or Wave-Fold"
        }
        ModuleKind.FX_FLNG1 -> when (paramIdx) {
            0 -> "Sweep Rate" to "flanger / barberpole modulation speed"
            1 -> "Sweep Depth" to "comb excursion range"
            2 -> "Manual Delay" to "base comb notch center (VC-able)"
            3 -> "Regen Feedback" to "positive metallic jet ↔ negative hollow pipe"
            4 -> "Dry / Wet Mix" to "blend dry with stereo flanger/phaser"
            else -> "Sweep Mode" to "Through-Zero Flanger, Jet, Barberpole Up, or Barberpole Down"
        }
        ModuleKind.DRM_BRK8 -> when (paramIdx) {
            0 -> "Break Tempo" to "internal 16th-slice BPM (auto-syncs when CLK patched)"
            1 -> "Slice Pitch" to "gritty vintage jungle repitch (-12..+12 st)"
            2 -> "Stutter Roll" to "retrigger slice at /2, /4, or /8 snare-rush speed"
            3 -> "Slice Decay" to "tight choppy gate ↔ full overlapping room tail"
            4 -> "12-Bit Crunch" to "vintage sampler decimation & quantization grit"
            5 -> "Break Kit" to "5 procedurally baked studio breaks + Live Capture buffer"
            6 -> "Reverse Mode" to "flips active slice playback backward"
            else -> "Transport" to "run or stop internal slice clock"
        }
        ModuleKind.MOD_OCTA8 -> when (paramIdx) {
            0 -> "Master Rate" to "base modulation speed across all 8 channels"
            1 -> "Global Shape" to "morphs smooth sine/swell ↔ sharp saw/square/snappy"
            2 -> "Output Level" to "scales voltage depth of M1–M8"
            3 -> "Ratio Spread" to "widens polyrhythmic division spread across M1–M8"
            4 -> "Organic Jitter" to "adds subtle probability & analog drift"
            5 -> "Mod Bank" to "PolyLFO, Gates, Step CV, Envelope, Shift-8, or Hybrid"
            else -> "Transport" to "run or pause master modulation clock"
        }
        ModuleKind.CV_TOOL6 -> when (paramIdx) {
            0 -> "Mix A Atten" to "bipolar gain (-100%..+100%) on Mix A"
            1 -> "Mix B Atten" to "bipolar gain (-100%..+100%) on Mix B"
            2 -> "DC Offset" to "adds -5V..+5V constant shift to MIX out"
            else -> "Slew Time" to "portamento/smoothing time on SLEW out"
        }
        ModuleKind.OSC_PD1 -> when (paramIdx) {
            0 -> "Pitch" to "1V/oct fundamental frequency (0V = C4)"
            1 -> "Phase Distort" to "bends phase kink or sweeps resonant PD harmonics"
            2 -> "Line 2 Tune" to "detunes or harmonizes second PD oscillator (±1 oct)"
            3 -> "DCW Env Amt" to "depth of built-in percussive distortion envelope"
            4 -> "DCW Decay" to "decay speed of built-in distortion envelope"
            5 -> "PD Waveform" to "Saw, Sqr, Pulse, Double-Sine, or 3 Resonant PD waves"
            else -> "Ring Mode" to "multiplies Line 1 × Line 2 for metallic timbres"
        }
        ModuleKind.OSC_PHAS2 -> when (paramIdx) {
            0 -> "Carrier Pitch" to "1V/oct main oscillator pitch (0V = C4)"
            1 -> "Mod Ratio" to "modulator pitch offset (±2.5 oct)"
            2 -> "TZPM Index" to "thru-zero linear phase modulation depth (pitch-stable!)"
            3 -> "Wavefold" to "wave-shaper / folder drive intensity"
            4 -> "Symmetry" to "biases wave-bus symmetry & PWM duty cycle"
            5 -> "Wave-Bus" to "morphs continuously: SYM → FOLD → PWM → RING → AM"
            6 -> "Cross-Sync" to "hard-syncs carrier phase to modulator wrap"
            else -> "Mod Range" to "switches modulator between Audio-rate & slow LFO"
        }
        // Wave 10 (v1.1.0)
        ModuleKind.SEQ_STAG8 -> when (paramIdx) {
            in 0..7 -> "Stage ${paramIdx + 1} Pitch" to "quantized pitch offset for stage ${paramIdx + 1}"
            in 8..15 -> "Stage ${paramIdx - 7} Pulses" to "how many clock pulses stage ${paramIdx - 7} holds (1–8)"
            in 16..23 -> "Stage ${paramIdx - 15} Gate" to "1ST, ALL, HOLD, REST, RATCH (3× burst), or SLIDE"
            24 -> "Scale" to "quantizer scale (16 musical scales)"
            25 -> "Root Key" to "tonic key transpose (C..B)"
            26 -> "Direction" to "playhead mode: FWD, REV, PING-PONG, or RAND"
            27 -> "Stage Length" to "number of active stages (1–8)"
            28 -> "Glide Time" to "portamento slew time on SLIDE stages"
            29 -> "Gate Width" to "duty cycle of triggered pulse gates"
            30 -> "Internal BPM" to "fallback clock tempo when CLK is unpatched"
            else -> "Selected Stage" to "stage currently focused for compact editing"
        }
        ModuleKind.SEQ_DICE1 -> when (paramIdx) {
            0 -> "Scale" to "quantizer scale (16 musical scales)"
            1 -> "Root Key" to "tonic key transpose (C..B)"
            2 -> "Rhythm Lock" to "freezes the 16-step rhythm dice loop while melody mutates"
            3 -> "Melody Lock" to "freezes the 16-step melody loop while rhythm mutates"
            4 -> "Density" to "probability of firing notes on each step"
            5 -> "Variation" to "accent & ratchet probability on active notes"
            6 -> "Octave Range" to "melodic pitch span (1 to 3 octaves)"
            7 -> "Octave Bias" to "tilts dice toward lower or upper octaves"
            8 -> "Loop Length" to "active step length when locked (4–16 steps)"
            9 -> "Roll Dice" to "immediately rolls fresh patterns for unlocked lanes"
            in 10..16 -> "Degree ${paramIdx - 9} Weight" to "relative probability of rolling scale degree ${paramIdx - 9}"
            17 -> "Internal BPM" to "fallback clock tempo when CLK is unpatched"
            else -> "Gate Width" to "duration of generated note gates"
        }
        ModuleKind.OSC_QVCO4 -> when (paramIdx) {
            0 -> "Master Tune" to "1V/oct base pitch across all 4 VCO cores"
            1 -> "Stack Mode" to "INDEP (4×1V/oct), UNISON swarm, CHORD stack, or OCTAVE"
            2 -> "Waveform" to "PolyBLEP Saw, Triangle, Pulse, or Sine"
            3 -> "Spread" to "unison detune width or chord voicing selector"
            4 -> "Pulse Width" to "duty cycle when Waveform = PLS"
            5 -> "FM Depth" to "shared exponential FM depth across all 4 oscillators"
            in 6..9 -> "VCO ${paramIdx - 5} Trim" to "individual pitch offset (±7 semitones)"
            10 -> "Analog Drift" to "gentle independent thermal pitch wander"
            else -> "Mix Drive" to "warm analog saturation on the summed MIX bus"
        }
        ModuleKind.CV_VOIC4 -> when (paramIdx) {
            0 -> "Scale" to "quantizer scale for ROOT and diatonic chords"
            1 -> "Key" to "tonic scale root (C..B)"
            2 -> "Chord Quality" to "DIATONIC 7th or explicit MAJ7/MIN7/DOM7/SUS4/ADD9/MIN9/DIM7"
            3 -> "Inversion" to "rotates chord voices: ROOT, 1ST, 2ND, or 3RD inversion"
            4 -> "Voicing" to "CLOSE, DROP-2, OPEN, or WIDE stereo spread"
            5 -> "Voice Leading" to "smoothly folds upper voices to nearest octave on chord changes"
            6 -> "Strum Time" to "staggers V1→V4 note updates for harp/guitar arpeggio sweeps"
            7 -> "Octave" to "master octave transpose (±2 oct)"
            8 -> "Bass Lock" to "anchors V1 on root pitch while V2–V4 voice-lead smoothly"
            else -> "Trigger Mode" to "CONT (continuous) or LATCH on STRUM TRG rising edge"
        }
        ModuleKind.MOD_WOGL1 -> when (paramIdx) {
            0 -> "Internal Rate" to "clock speed when external CLK is unpatched"
            1 -> "Chaos" to "stepped/smooth/VCO woggle instability & divergence"
            2 -> "Influence" to "ego/id blend from smooth inertia to wild jumps"
            3 -> "Attractor Snap" to "FREE chaos, or lock last 8 / 16 chaotic steps into a groove loop!"
            4 -> "Audio Pitch" to "base frequency of erratic WOGL & RING audio oscillators"
            5 -> "Smooth Slew" to "inertia on the SMTH random CV output"
            6 -> "Burst Density" to "probability & length of clock-rate trigger bursts"
            else -> "Voltage Range" to "bipolar ±5V or unipolar 0..+5V CV outs"
        }
        ModuleKind.VOX_CENT3 -> when (paramIdx) {
            0 -> "Pitch" to "base 1V/oct fundamental across the 3 phase-locked voices"
            1 -> "Tonic Spread" to "scales harmonic interval spread across the 3 voices"
            2 -> "Centroid" to "spectral center of gravity across 8 harmonic partials"
            3 -> "Flux" to "harmonic bandwidth & glassy phase-modulation shimmer"
            4 -> "Interval" to "3-voice chord voicing (MAJ, MIN, 5TH, SUS4, MAJ7, MIN7, OCT, JUST)"
            5 -> "Vowel Tilt" to "morphs spectral formant shape across A-E-I-O-U vowels"
            6 -> "Spectral Freeze" to "locks current harmonic partial weights in place"
            7 -> "Decay" to "internal vactrol LPG decay (drones continuously if GATE unpatched)"
            8 -> "Detune" to "choral shimmer between the 3 voices"
            9 -> "Drive" to "warm harmonic saturation"
            else -> "Level" to "master output gain"
        }
        ModuleKind.PLAY_ESP1 -> when (paramIdx) {
            0 -> "Preamp Gain" to "+0 to +36 dB analog soft-clipping input stage"
            1 -> "Low Cut" to "2-pole high-pass filter cutoff (20 Hz–2 kHz)"
            2 -> "High Cut" to "2-pole low-pass filter cutoff (220 Hz–14 kHz)"
            3 -> "Env Attack" to "envelope follower rise time (1–150 ms)"
            4 -> "Env Release" to "envelope follower decay time (15–800 ms)"
            5 -> "Gate Threshold" to "envelope level required to fire TRIG output"
            6 -> "Track Smooth" to "smoothing on the real-time pitch-to-CV extractor"
            7 -> "Pitch Offset" to "±2 octave calibration offset on extracted PITCH CV"
            else -> "Quantize" to "FREE continuous pitch tracking or SEMI chromatic snap"
        }
        ModuleKind.FX_LOOP4 -> when (paramIdx) {
            0 -> "Active Track" to "selects cassette track 1–4 for REC overdub & CLEAR"
            1 -> "Overdub Rec" to "live sound-on-sound overdub onto the selected track"
            2 -> "Dub Feedback" to "tape retention during overdub (<85% fades old layers gently)"
            3 -> "Tape Wobble" to "micro-cassette wow, flutter & warm saturation"
            4 -> "Tape Tone" to "cassette head high-frequency rolloff"
            5 -> "Dry/Wet Mix" to "blends input signal with the 4 tape tracks"
            6 -> "Loop Window" to "1s / 2s / 3s / 4s loop length (or synced multiples of CLK)"
            7 -> "Clear Track" to "erases audio on the selected cassette track"
            in 8..11 -> "Track ${paramIdx - 7} Level" to "cassette playback fader for track ${paramIdx - 7}"
            in 12..15 -> "Track ${paramIdx - 11} Speed" to "varispeed playback 0.5× (-1 oct) to 2.0× (+1 oct)"
            in 16..19 -> "Track ${paramIdx - 15} Rev" to "flips tape direction between forward & reverse"
            in 20..23 -> "Track ${paramIdx - 19} Pan" to "stereo pan position of track ${paramIdx - 19}"
            else -> "Tape Pause" to "pauses/resumes all 4 micro-cassette tape heads"
        }
        // Wave 11 (v1.2.0-dev)
        ModuleKind.CV_MRPH4 -> when (paramIdx) {
            0 -> "Morph X" to "horizontal blend across West (NW/SW) ↔ East (NE/SE) corners"
            1 -> "Morph Y" to "vertical blend across North (NW/NE) ↔ South (SW/SE) corners"
            2 -> "Morph Slew" to "silky portamento smoothing across all 4 CV outputs"
            3 -> "Voltage Range" to "output span: 0..+5V, ±5V bipolar, or 0..+10V"
            4 -> "Edit Corner" to "selects NW, NE, SW, or SE corner snapshot for editing"
            5 -> "Randomize Corner" to "rolls 4 fresh CV values for the active corner snapshot"
            in 6..21 -> "Corner CV ${((paramIdx - 6) % 4) + 1}" to "stored CV value for output ${((paramIdx - 6) % 4) + 1} in active corner"
            else -> "Morph" to ""
        }
        ModuleKind.SEQ_PROB4 -> when (paramIdx) {
            0 -> "Internal Tempo" to "16th-note clock BPM when CLK is unpatched"
            1 -> "Run / Stop" to "starts or pauses internal 4-lane clock"
            2 -> "Performance Scene" to "S1 Normal, S2 Sparse, S3 Rotated+5th, S4 Dense+Ratchet"
            3 -> "Scale Quantizer" to "snaps generated CV 1–4 pitches to 16 musical scales"
            4 -> "Edit Lane" to "selects Lane 1–4 for compact probability bar editing"
            5 -> "Loop Length" to "active step length across all 4 lanes (1..8 steps)"
            in 6..9 -> "Lane ${paramIdx - 5} Ratchet" to "probability of 2×/4× burst ratchets on active hits"
            in 10..13 -> "Lane ${paramIdx - 9} Glide" to "portamento slew time on CV output ${paramIdx - 9}"
            14 -> "Lane Mutes" to "live performance mute toggles for Lanes 1–4"
            15 -> "Reroll Matrix" to "generates a fresh 4×8 probability & melody matrix"
            in 16..47 -> "Step Probability" to "bar height sets BOTH trigger probability and quantized CV pitch"
            else -> "Prob" to ""
        }
        ModuleKind.VCF_OTA2 -> when (paramIdx) {
            0 -> "Cutoff" to "dual OTA low-pass corner frequency (26 Hz–16 kHz)"
            1 -> "Resonance" to "bass-compensated OTA resonance up to warm self-oscillation"
            2 -> "Linked HPF" to "smooth 6 dB/oct pre-filter high-pass rumble & sculpt stage"
            3 -> "Filter Slope" to "switches between 24 dB/oct 4-pole and 12 dB/oct 2-pole"
            4 -> "Routing Mode" to "STEREO linked, DUAL SPREAD stereo offset, or SERIES 36 dB"
            5 -> "CV Depth" to "modulation amount from CUT CV input"
            6 -> "Key Tracking" to "1V/oct keyboard tracking depth from V/OCT jack"
            7 -> "Input Drive" to "warm saturating OTA input overdrive"
            else -> "Stereo Spread" to "left/right cutoff detune in DUAL SPREAD mode"
        }
        ModuleKind.MOD_CP3 -> when (paramIdx) {
            in 0..2 -> "Channel ${paramIdx + 1} Gain" to "hot discrete input gain for Channel ${paramIdx + 1}"
            3 -> "Overdrive" to "pushes transistor summing bus into asymmetric saturation"
            4 -> "Inv Feedback" to "internal phase-inverted feedback warmth & punch"
            5 -> "Warmth Tone" to "tames harsh clipping highs for velvety bass & drums"
            else -> "Clip Circuit" to "ASYM CP3 discrete, warm TUBE soft-clip, or HARD clip"
        }
        ModuleKind.OSC_RING2 -> when (paramIdx) {
            0 -> "VCO 1 Pitch" to "master 1V/oct frequency (tracks both VCOs unless V/O 2 patched)"
            1 -> "VCO 1 Wave" to "Triangle, Saw, Variable Pulse, or White Noise"
            2 -> "VCO 1 Pulse Width" to "duty cycle of VCO 1 pulse wave (CV-able via PW CV)"
            3 -> "VCO 2 Detune" to "±12 semitone fine/interval pitch offset for VCO 2"
            4 -> "VCO 2 Wave" to "Saw, Square, Narrow Pulse, or Screaming Ring-Mod"
            5 -> "VCO 2 Octave" to "octave switch for VCO 2 (-1, 0, +1, +2 oct)"
            6 -> "Ring Circuit" to "Analog 4-Quadrant multiply or Screaming Digital XOR"
            7 -> "Cross-FM Depth" to "routes VCO 2 into VCO 1 exponential FM for gritty growl"
            8 -> "Mix Balance" to "crossfades VCO 1 ↔ VCO 2 / Ring into saturated MIX out"
            else -> "Hard Sync" to "locks VCO 2 phase to VCO 1 wrap for searing lead sweeps"
        }
        else -> (livePanels[kind]?.controls?.getOrNull(paramIdx) ?: kind.title) to kind.fullName
    }

    /** Formats a parameter readout into (short, medium, full) strings so the footer picks the richest fit! */
    fun statusTiers(modLabel: String, kind: ModuleKind, paramIdx: Int, v: Float): Triple<String, String, String> {
        val valStr = formatParam(kind, paramIdx, v)
        val (fullName, desc) = paramMeta(kind, paramIdx)
        val short = "$modLabel $valStr"
        val medium = if (fullName.isNotEmpty()) "$valStr · $fullName" else short
        val full = if (desc.isNotEmpty()) "$valStr · $fullName - $desc" else medium
        return Triple(short, medium, full)
    }

    /** Returns a crisp, human-readable control name (e.g. CUTOFF, DECAY, FOLD, RATE) for Macro knob auto-relabeling. */
    fun paramControlName(kind: ModuleKind, paramIdx: Int): String {
        val raw = formatParam(kind, paramIdx, 0.5f).substringBefore(' ').trim().uppercase()
        return when (raw) {
            "CUT" -> "CUTOFF"
            "RES" -> "RESO"
            "ATK" -> "ATTACK"
            "DEC" -> "DECAY"
            "SUS" -> "SUSTAIN"
            "REL" -> "RELEASE"
            "FDBK" -> "FEEDBK"
            "DRV" -> "DRIVE"
            "AMT" -> "AMOUNT"
            "MOD" -> "MOD"
            else -> if (raw.isNotEmpty() && !raw.endsWith("%")) raw.take(8) else "PARAM ${paramIdx + 1}"
        }
    }

    /** Returns (Full Jack Name, concise explanation) for every jack across all 95 modules (incl. CV Expander jacks). */
    fun jackMeta(kind: ModuleKind, portIdx: Int, isOut: Boolean): Pair<String, String> {
        if (!isOut && portIdx >= CvExpanderRegistry.CV_PORT_BASE) {
            val pIdx = portIdx - CvExpanderRegistry.CV_PORT_BASE
            val (pName, pDesc) = paramMeta(kind, pIdx)
            val tail = if (pDesc.isNotEmpty()) " ($pDesc)" else ""
            return "Expander CV: $pName" to "modulates $pName via bipolar attenuverter (±5V)$tail"
        }
        // Module-specific overrides where jack role is specialized
        when (kind) {
            ModuleKind.BUS_6 -> return if (isOut) {
                "Bus Receive B${portIdx + 1}" to "receives summed signal from Bus channel ${portIdx + 1} across skiffs"
            } else {
                "Bus Send B${portIdx + 1}" to "sends signal onto shared Bus channel ${portIdx + 1} (zero latency)"
            }
            ModuleKind.ENV_FUNC -> if (isOut && portIdx == 1) return "End of Cycle" to "fires +10V trigger when fall finishes (Krell feedback!)"
            ModuleKind.SLOP_2 -> if (isOut) when (portIdx) {
                2 -> return "End of Rise 1" to "fires +10V trigger when Ch1 reaches peak"
                3 -> return "End of Cycle 2" to "fires +10V trigger when Ch2 finishes fall"
                5 -> return "Analog OR Max" to "outputs whichever slope voltage is higher"
                6 -> return "Difference" to "outputs Ch1 minus Ch2 bipolar CV"
            }
            ModuleKind.JOY_AXIS -> if (isOut) when (portIdx) {
                0 -> return "North Vector (+Y)" to "0..+10V strength as stick pushes UP"
                1 -> return "South Vector (-Y)" to "0..+10V strength as stick pushes DOWN"
                2 -> return "East Vector (+X)" to "0..+10V strength as stick pushes RIGHT"
                3 -> return "West Vector (-X)" to "0..+10V strength as stick pushes LEFT"
                4 -> return "Radial Vector" to "0..+10V distance from center to rim"
                5 -> return "X Axis (±5V)" to "bipolar horizontal joystick CV"
                6 -> return "Y Axis (±5V)" to "bipolar vertical joystick CV"
            }
            ModuleKind.PHS_VC -> if (isOut && portIdx == 1) return "All-Pass Out" to "100% phase-shifted audio or DC-coupled CV"
            ModuleKind.SCOP_CRT -> return when {
                !isOut && portIdx == 0 -> "Scope Ch A / X" to "green T-Y trace or X axis in Lissajous mode"
                !isOut && portIdx == 1 -> "Scope Ch B / Y" to "pink T-Y trace or Y axis in Lissajous mode"
                else -> "Buffered Thru" to "unmodified pass-through copy of input"
            }
            ModuleKind.TUN_1 -> if (isOut && portIdx == 1) return "Reference Sine" to "pure concert A4 (440 Hz) or C4 (261.6 Hz) calibration tone"
            ModuleKind.CRSH_1 -> if (!isOut && portIdx == 1) return "External Sample Clock" to "triggers sample-rate decimation from another VCO/clock"
            ModuleKind.COMP_RECT -> if (isOut) when (portIdx) {
                0 -> return "Greater Than" to "+10V gate while In A is above threshold"
                1 -> return "Less/Equal" to "+10V inverted gate while In A <= threshold"
                2 -> return "Window Gate" to "+10V gate while In A is inside window around threshold"
                3 -> return "Full Rectifier" to "outputs |A| (folds negative voltage positive)"
                4 -> return "Half Rectifier" to "passes positive voltage only (clips below 0V)"
            }
            ModuleKind.BOOL_4 -> if (isOut) when (portIdx) {
                0 -> return "Logic AND" to "+10V gate when both A and B exceed threshold"
                1 -> return "Logic OR" to "+10V gate when either A or B exceeds threshold"
                2 -> return "Logic XOR" to "+10V gate when A and B differ"
                3 -> return "Analog Min" to "continuous lower voltage of A and B"
                4 -> return "Analog Max" to "continuous higher voltage of A and B"
                5 -> return "Analog Average" to "midpoint (A + B) / 2 voltage"
            }
            ModuleKind.PLL_SYNC -> if (isOut) when (portIdx) {
                0 -> return "Tracked VCO" to "internal oscillator locked & multiplied to input"
                1 -> return "Phase Comparator" to "raw XOR/PFD error signal (sync/ring harmonics)"
                2 -> return "Sub-Octave /2" to "square wave one octave below PLL VCO"
                3 -> return "Loop Filter CV" to "smoothed pitch-tracking control voltage"
                4 -> return "Lock Gate" to "+10V gate while PLL is locked to input"
            }
            ModuleKind.NOIS_SH -> if (isOut) when (portIdx) {
                0 -> return "White Noise" to "flat full-spectrum random audio/CV"
                1 -> return "Pink Noise" to "warm -3dB/oct filtered noise"
                2 -> return "Red Noise" to "deep bassy -6dB/oct Brownian rumble"
                3 -> return "Metallic Noise" to "6 inharmonic square oscillators for hats/cymbals"
                4 -> return "Sample & Hold A" to "latches In A (or white noise) on rising Clk A"
                5 -> return "Track/Sample B" to "tracks while gate high, holds when low (or S&H)"
            }
            ModuleKind.FFB_4 -> if (isOut) when (portIdx) {
                1 -> return "Odd Bands (1+3)" to "sum of 140Hz + 1.5kHz bands (stereo split)"
                2 -> return "Even Bands (2+4)" to "sum of 480Hz + 4.2kHz bands (stereo split)"
            }
            ModuleKind.LFSR_REG -> if (isOut) when (portIdx) {
                0 -> return "Stepped DAC CV" to "8-bit weighted stepped melody/noise (±5V)"
                1, 2, 3 -> return "Register Bit Gate" to "+10V rhythmic gate tapped from shift register bit"
                4 -> return "1-Bit Digital Noise" to "bipolar ±5V clocked shift-register bit stream"
            }
            ModuleKind.SW_MULT -> if (!isOut && portIdx >= 2) return "Toggle Gate ${portIdx - 1}" to "flips or gates channel ${portIdx - 1} switch"
            ModuleKind.MIC_ENV -> when {
                !isOut -> return "External Override" to "patch any signal here to use as envelope follower without mic"
                portIdx == 0 -> return "Preamp Audio" to "gained mic or external audio (±5V)"
                portIdx == 1 -> return "Envelope Follower" to "0..+10V CV tracking input loudness"
                portIdx == 2 -> return "Extracted Gate" to "+10V trigger whenever loudness crosses threshold"
            }
            ModuleKind.BRST_1 -> if (isOut) when (portIdx) {
                0 -> return "Burst Triggers" to "+10V ratcheting / bouncing-ball trigger pulses"
                1 -> return "End of Burst" to "fires +10V trigger after final burst hit"
                2 -> return "Burst Decay Env" to "0..+10V stepped decay ramp across the burst"
            }
            ModuleKind.SHFT_4 -> if (isOut) when (portIdx) {
                in 0..3 -> return "Shift Stage ${portIdx + 1}" to "input CV delayed by ${portIdx + 1} clock pulse(s)"
                4 -> return "Stage Average" to "average voltage across all 4 shift stages"
            }
            else -> {}
        }

        // General Eurorack jack dictionary by standardized short label
        val name = jackName(kind, portIdx, isOut)
        return when (name) {
            "V/OCT" -> "1V/Oct Pitch" to if (isOut) "pitch CV (1V per octave, 0V = C4)" else "tracks 1 volt per octave (0V = C4)"
            "MOD V/O" -> "Modulator 1V/Oct" to "independent modulator pitch (normals to carrier V/OCT)"
            "FM", "EXT FM" -> "FM Input" to "frequency modulation input (±5V)"
            "TZFM" -> "Thru-Zero FM" to "linear phase-reversing FM input (±5V)"
            "SYNC" -> "Hard Sync" to "resets oscillator/LFO phase on rising edge"
            "PWM" -> "Pulse Width CV" to "modulates square/pulse duty cycle"
            "FOLD", "FLD CV", "FOLD CV" -> if (isOut) "Wavefolder Out" to "harmonically folded audio (±5V)" else "Wavefold CV" to "modulates wavefolding drive"
            "TIMBRE" -> "Timbre Out" to "carrier oscillator through West Coast wavefolder (±5V)"
            "CAR" -> "Carrier Sine" to "pure carrier sine output (±5V)"
            "MOD" -> if (isOut) "Modulator Out" to "modulator oscillator output (±5V)" else "Time/Mod CV" to "modulates rise/fall speed or depth"
            "RING" -> "Ring Mod Out" to "4-quadrant X×Y ring modulation (±5V)"
            "OUT", "MAIN" -> "Audio/Signal Out" to "main module output (±5V)"
            "SUB" -> "Sub-Octave Out" to "square wave one octave down (±5V)"
            "SIN" -> "Sine Out" to "pure fundamental sine wave (±5V)"
            "PLS" -> "Pulse Out" to "variable pulse/square wave (±5V)"
            "LP" -> "Low-Pass Out" to "12dB low-pass filtered output"
            "HP", "HP OUT" -> "High-Pass Out" to "high-pass filtered output"
            "BP" -> "Band-Pass Out" to "resonant band-pass output"
            "MORPH" -> "Morph Filter Out" to "continuous LP ↔ Notch ↔ HP output"
            "IN", "IN 1", "IN 2", "IN 3", "IN 4", "IN A", "IN B", "IN X", "IN Y", "SIG IN" ->
                "Signal Input" to "audio or CV input (±5V nominal)"
            "IN L", "IN R" -> "Stereo Input" to "stereo audio input (R normals to L)"
            "OUT L", "OUT R" -> "Stereo Output" to "left/right stereo output (±5V)"
            "THRU", "THRU L", "THRU R" -> "Pass-Through" to "buffered copy of input signal"
            "CV", "CV 1", "CV 2", "CV A", "CV B", "HP CV", "LP CV", "FREQ CV", "MORPH CV", "SHIFT CV", "SR CV", "TIME CV", "FDBK CV", "MIX CV", "RATE CV", "CNT CV", "FM CV", "X CV", "Y CV" ->
                "Control Voltage In" to "modulates parameter from LFO, envelope, or sequencer"
            "RES" -> "Resonance CV" to "modulates filter resonance/Q peak"
            "ACCENT" -> if (isOut) "Accent Out" to "fires +10V when 2+ Euclidean tracks hit together" else "Accent CV" to "boosts filter cutoff, resonance & punch"
            "GATE", "GAT" -> "Gate" to if (isOut) "+10V gate held high during note" else "holds envelope/circuit active while > +2V"
            "TRIG", "TRG 1", "TRG 2", "TRG 3", "TRG 4", "RETRIG", "REC TRG" ->
                "Trigger" to if (isOut) "+10V short trigger pulse" else "fires cycle on rising edge (> +2V)"
            "CLK", "CLK IN", "CLK A", "CLK B" ->
                "Clock" to if (isOut) "+10V clock pulse output" else "advances step or samples on rising edge"
            "RST" -> "Reset Input" to "resets counter/pattern to step 1 on rising edge"
            "ENV", "ENV 1", "ENV 2", "ENV 3", "ENV 4" -> "Envelope Out" to "0..+10V unipolar modulation contour"
            "INV" -> "Inverted Out" to "polarity-inverted copy of output"
            "MIX" -> "Summed Mix Out" to "combined output of all active channels"
            "SUM" -> "Precision Sum Out" to "exact summed voltage of active inputs"
            "DIFF" -> "Difference Out" to "Channel A minus Channel B"
            "PITCH" -> "Pitch CV Out" to "1V/oct quantized note voltage (0V = C4)"
            "Q1", "Q2" -> "Quantized Pitch" to "1V/oct CV snapped cleanly to active musical scale"
            "CHG TRG" -> "Note Change Trig" to "fires +10V trigger whenever quantized note changes"
            "/2", "/4", "/8" -> "Clock Divider $name" to "+10V clock divided by ${name.drop(1)}"
            "LOGIC" -> "Logic Gate Out" to "+10V AND/XOR gate combination"
            "CH A", "CH B" -> "Bernoulli Out" to "probabilistic trigger routed by PROB knob"
            "COM IN", "COM OUT" -> "Common Switch I/O" to "shared bus routed sequentially across CH1..4"
            "MULT IN" -> "Buffered Mult In" to "splits input identically to MULT 1..3 (normals to Out A)"
            "MULT 1", "MULT 2", "MULT 3" -> "Buffered Mult Out" to "exact 1:1 copy of Mult input"
            "PAD X", "PAD Y" -> "Touch Pad Axis" to "expressive modulation from XY touch pad"
            "SLEW" -> "Slew Input" to "smooths incoming CV using Rise & Fall knobs"
            "DATA" -> "Bit Inject In" to "flips shift register input bit when > +2V"
            "NOISE" -> "White Noise Out" to "random full-spectrum ±5V audio/CV"
            "S&H" -> "Sample & Hold Out" to "stepped random voltage updated each cycle"
            "AUX 3", "AUX 4" -> "Aux Mix Input" to "extra mixer channel summed directly into MIX"
            else -> name to (if (isOut) "module output jack" else "module input jack")
        }
    }

    /** Formats a jack focus readout into (short, medium, full) tiers for dynamic footer display! */
    fun jackStatusTiers(
        modLabel: String,
        kind: ModuleKind,
        portIdx: Int,
        isOut: Boolean,
        peerSummary: String? = null,
    ): Triple<String, String, String> {
        val jName = jackName(kind, portIdx, isOut)
        val (fullName, desc) = jackMeta(kind, portIdx, isOut)
        val dir = if (isOut) "OUT" else "IN"
        return if (peerSummary != null) {
            val short = "$modLabel $jName $peerSummary"
            val medium = "$modLabel $jName $peerSummary · $fullName"
            val full = "$modLabel $jName $peerSummary · $fullName (B:UNPLUG)"
            Triple(short, medium, full)
        } else {
            val short = "$modLabel $jName ($dir)"
            val medium = "$jName ($dir) · $fullName"
            val full = "$jName ($dir) · $fullName - $desc"
            Triple(short, medium, full)
        }
    }

    private fun panStr(v: Float): String {
        val n = ((v - 0.5f) * 200f).roundToInt()
        return when {
            n in -4..4 -> "C"
            n < 0 -> "L${-n}"
            else -> "R$n"
        }
    }

    private fun hzStr(hz: Double): String = when {
        hz >= 1000.0 -> "${((hz / 100.0).roundToInt() / 10.0)} kHz"
        hz >= 10.0 -> "${hz.roundToInt()} Hz"
        else -> "${((hz * 10.0).roundToInt() / 10.0)} Hz"
    }

    private fun msStr(ms: Double): String = when {
        ms >= 1000.0 -> "${((ms / 100.0).roundToInt() / 10.0)} s"
        ms >= 10.0 -> "${ms.roundToInt()} ms"
        else -> "${((ms * 10.0).roundToInt() / 10.0)} ms"
    }

    private fun noteName(semiFromC4: Int): String {
        val pc = ((semiFromC4 % 12) + 12) % 12
        val oct = 4 + (semiFromC4 - pc) / 12
        return "${NOTE_NAMES[pc]}$oct"
    }

    private fun signedTenths(v: Float): String {
        val t = (v * 10f).roundToInt() / 10f
        return if (t >= 0f) "+$t" else "$t"
    }

    private fun signedPct(v: Float): String {
        val n = v.roundToInt()
        return if (n >= 0) "+$n%" else "$n%"
    }

    private fun signedInt(n: Int): String = if (n >= 0) "+$n" else "$n"
}
