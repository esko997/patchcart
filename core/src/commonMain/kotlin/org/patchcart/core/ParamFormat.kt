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
                0 -> "SCALE ${arrayOf("CHROM", "MAJOR", "MINOR", "PENT", "DORIAN")[v.roundToInt().coerceIn(0, 4)]}"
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
            else -> pct
        }
    }

    fun jackName(kind: ModuleKind, portIdx: Int, isOut: Boolean): String = when (kind) {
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
