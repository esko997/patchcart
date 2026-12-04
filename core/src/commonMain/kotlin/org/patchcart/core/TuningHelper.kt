package org.patchcart.core

import kotlin.math.abs

/**
 * Magnetic detent notches and one-tap concert pitch auto-tuning (0V = C4 261.63 Hz, A4 = 440.0 Hz)
 * for all pitched oscillators and bipolar center-zero dials.
 */
object TuningHelper {

    data class Notch(val value: Float, val label: String, val strong: Boolean = false)
    data class TuneAction(val label: String, val paramUpdates: List<Pair<Int, Float>>, val statusMsg: String)

    // Standard ±2 oct pitch dials (VCO·1, VCO·2, ALIS·1, COMB·1): (v - 0.5) * 4.0 oct from C4
    private val PITCH_4OCT_NOTCHES = listOf(
        Notch(0.2500f, "C3 (130.8 Hz)", false),
        Notch(0.5000f, "C4 (261.6 Hz · 0V STD)", true),
        Notch(0.6875f, "A4 (440.0 Hz)", true),
        Notch(0.7500f, "C5 (523.3 Hz)", false),
    )

    // ±3 oct pitch dial (CXO·1 Carrier): (v - 0.5) * 6.0 oct from C4
    private val PITCH_6OCT_NOTCHES = listOf(
        Notch(1f / 3f, "C3 (130.8 Hz)", false),
        Notch(0.5000f, "C4 (261.6 Hz · 0V STD)", true),
        Notch(0.6250f, "A4 (440.0 Hz)", true),
        Notch(2f / 3f, "C5 (523.3 Hz)", false),
    )

    // CXO·1 Modulator ratio notches: (v - 0.5) * 5.0 oct offset
    private val CXO_MOD_NOTCHES = listOf(
        Notch(0.3000f, "RATIO 1:2 (-1 OCT)", false),
        Notch(0.5000f, "RATIO 1:1 (UNISON)", true),
        Notch(0.6170f, "RATIO 3:2 (FIFTH)", false),
        Notch(0.7000f, "RATIO 2:1 (+1 OCT)", true),
    )

    private val CENTER_NOTCH = listOf(Notch(0.5000f, "CENTER 0", false))

    fun notchesFor(kind: ModuleKind, paramIdx: Int): List<Notch> = when (kind) {
        ModuleKind.VCO_COMPLEX -> when (paramIdx) {
            0 -> PITCH_4OCT_NOTCHES
            1, 5 -> CENTER_NOTCH
            else -> emptyList()
        }
        ModuleKind.VCO_TZFM -> when (paramIdx) {
            0 -> PITCH_4OCT_NOTCHES
            3 -> CENTER_NOTCH
            else -> emptyList()
        }
        ModuleKind.ALIS_OSC,
        ModuleKind.VOX_PLUK, ModuleKind.VOX_ACID, ModuleKind.VOX_BELL,
        ModuleKind.VOX_DRON, ModuleKind.VOX_FORM, ModuleKind.VOX_CHIP,
        ModuleKind.VOX_RESO3, ModuleKind.OSC_WAVE1, ModuleKind.OSC_HARM8, ModuleKind.OSC_PD1,
        ModuleKind.OSC_QVCO4, ModuleKind.VOX_CENT3 -> if (paramIdx == 0) PITCH_4OCT_NOTCHES else if (kind == ModuleKind.OSC_QVCO4 && paramIdx in 6..9) CENTER_NOTCH else emptyList()
        ModuleKind.CV_VOIC4 -> if (paramIdx == 7) CENTER_NOTCH else emptyList()
        ModuleKind.PLAY_ESP1 -> if (paramIdx == 7) CENTER_NOTCH else emptyList()
        ModuleKind.FX_LOOP4 -> if (paramIdx in 12..15 || paramIdx in 20..23) CENTER_NOTCH else emptyList()
        ModuleKind.OSC_RING2 -> when (paramIdx) {
            0 -> PITCH_4OCT_NOTCHES
            3, 8 -> CENTER_NOTCH
            else -> emptyList()
        }
        ModuleKind.MOD_CP3 -> if (paramIdx == 5) CENTER_NOTCH else emptyList()
        ModuleKind.OSC_PHAS2 -> when (paramIdx) {
            0 -> PITCH_4OCT_NOTCHES
            1 -> CXO_MOD_NOTCHES
            4 -> CENTER_NOTCH
            else -> emptyList()
        }
        ModuleKind.DRM_BRK8 -> if (paramIdx == 1) CENTER_NOTCH else emptyList()
        ModuleKind.CV_TOOL6 -> if (paramIdx in 0..2) CENTER_NOTCH else emptyList()
        ModuleKind.ENV_FUNC4 -> if (paramIdx in 8..11 || paramIdx == 2 || paramIdx == 6) CENTER_NOTCH else emptyList()
        ModuleKind.FX_DYN2 -> if (paramIdx == 4) CENTER_NOTCH else emptyList()
        ModuleKind.FX_VOC8 -> if (paramIdx == 0) CENTER_NOTCH else emptyList()
        ModuleKind.FX_DRIV1 -> if (paramIdx == 1 || paramIdx == 2) CENTER_NOTCH else emptyList()
        ModuleKind.FX_FLNG1 -> if (paramIdx == 3) CENTER_NOTCH else emptyList()
        ModuleKind.FX_RAIN8 -> if (paramIdx == 2 || paramIdx == 3) CENTER_NOTCH else emptyList()
        ModuleKind.FX_GRAN1 -> if (paramIdx == 3) CENTER_NOTCH else emptyList()
        ModuleKind.CV_ALU8 -> if (paramIdx == 2) CENTER_NOTCH else emptyList()
        ModuleKind.DRM_ZAP -> when (paramIdx) {
            0 -> PITCH_4OCT_NOTCHES
            1 -> CENTER_NOTCH
            else -> emptyList()
        }
        ModuleKind.COMB_1 -> when (paramIdx) {
            0 -> PITCH_4OCT_NOTCHES
            1 -> CENTER_NOTCH
            else -> emptyList()
        }
        ModuleKind.CXO_DUAL -> when (paramIdx) {
            0 -> PITCH_6OCT_NOTCHES
            1 -> CXO_MOD_NOTCHES
            4 -> CENTER_NOTCH
            else -> emptyList()
        }
        ModuleKind.FOLD_RING -> if (paramIdx == 1) CENTER_NOTCH else emptyList()
        ModuleKind.UTIL_ATTEN, ModuleKind.POL_SCALE -> CENTER_NOTCH
        ModuleKind.A156_QUANT -> if (paramIdx == 2) CENTER_NOTCH else emptyList()
        ModuleKind.ADD_PREC -> if (paramIdx == 1) CENTER_NOTCH else emptyList()
        ModuleKind.COMP_RECT -> if (paramIdx == 0) CENTER_NOTCH else emptyList()
        ModuleKind.MIX_4 -> if (paramIdx in 4..7) CENTER_NOTCH else emptyList()
        ModuleKind.NOIS_SH -> if (paramIdx == 1) CENTER_NOTCH else emptyList()
        ModuleKind.FFB_4 -> if (paramIdx == 5) CENTER_NOTCH else emptyList()
        ModuleKind.PLL_SYNC -> if (paramIdx == 2) CENTER_NOTCH else emptyList()
        ModuleKind.PHS_VC -> if (paramIdx == 1) CENTER_NOTCH else emptyList()
        ModuleKind.MTX_3 -> CENTER_NOTCH
        ModuleKind.BRST_1 -> if (paramIdx == 2) CENTER_NOTCH else emptyList()
        else -> emptyList()
    }

    /**
     * Applies gentle magnetic snapping around any notch for `(kind, paramIdx)`.
     * Returns `(snappedValue, matchedNotchOrNull)`.
     */
    fun applyDetent(kind: ModuleKind, paramIdx: Int, rawValue: Float, tolerance: Float = 0.018f): Pair<Float, Notch?> {
        val notches = notchesFor(kind, paramIdx)
        for (n in notches) {
            if (abs(rawValue - n.value) <= tolerance) {
                return n.value to n
            }
        }
        return rawValue to null
    }

    /** Context-aware one-tap tuning actions shown inside MODULE EDIT (`L2 + B` / hold module title). */
    fun editActionsFor(kind: ModuleKind): List<TuneAction> = when (kind) {
        ModuleKind.VCO_COMPLEX -> listOf(
            TuneAction("♪ TUNE → C4 (0V, A4=440 STD)", listOf(0 to 0.5000f, 1 to 0.5000f), "TUNED TO C4 (261.6 Hz · A4=440)"),
            TuneAction("♪ TUNE → A4 (440.0 Hz)", listOf(0 to 0.6875f, 1 to 0.5000f), "TUNED TO A4 (440.0 Hz)"),
        )
        ModuleKind.VCO_TZFM -> listOf(
            TuneAction("♪ TUNE → C4 (0V, A4=440 STD)", listOf(0 to 0.5000f, 3 to 0.5000f), "TUNED TO C4 (261.6 Hz · A4=440)"),
            TuneAction("♪ TUNE → A4 (440.0 Hz)", listOf(0 to 0.6875f, 3 to 0.5000f), "TUNED TO A4 (440.0 Hz)"),
        )
        ModuleKind.ALIS_OSC, ModuleKind.COMB_1,
        ModuleKind.VOX_PLUK, ModuleKind.VOX_ACID, ModuleKind.VOX_BELL,
        ModuleKind.VOX_DRON, ModuleKind.VOX_FORM, ModuleKind.VOX_CHIP,
        ModuleKind.VOX_RESO3, ModuleKind.OSC_WAVE1, ModuleKind.OSC_HARM8, ModuleKind.OSC_PD1, ModuleKind.OSC_PHAS2,
        ModuleKind.OSC_QVCO4, ModuleKind.VOX_CENT3, ModuleKind.OSC_RING2 -> listOf(
            TuneAction("♪ TUNE → C4 (0V, A4=440 STD)", listOf(0 to 0.5000f), "TUNED TO C4 (261.6 Hz · A4=440)"),
            TuneAction("♪ TUNE → A4 (440.0 Hz)", listOf(0 to 0.6875f), "TUNED TO A4 (440.0 Hz)"),
        )
        ModuleKind.CXO_DUAL -> listOf(
            TuneAction("♪ TUNE CAR → C4 (0V, A4=440)", listOf(0 to 0.5000f), "CARRIER TUNED TO C4 (A4=440)"),
            TuneAction("♪ TUNE CAR → A4 (440.0 Hz)", listOf(0 to 0.6250f), "CARRIER TUNED TO A4 (440.0 Hz)"),
            TuneAction("♪ MOD RATIO → 1:1 / 3:2 / 2:1", listOf(1 to 0.5000f), "MODULATOR SNAPPED TO 1:1 UNISON"),
        )
        else -> emptyList()
    }
}
