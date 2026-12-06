package org.patchcart.core

/**
 * Maps every module's built-in (native faceplate) CV input jack to the parameter dial it modulates,
 * so ANY CV-modulated knob — whether patched into a built-in CV jack OR a bolted-on CV Expander jack —
 * displays the exact same live yellow rim indicator dot!
 */
data class NativeCvLink(
    val inPort: Int,
    val paramIdx: Int,
    val scale: Float = 0.10f,
    val attenParamIdx: Int = -1,
)

object NativeCvMap {
    private fun cv(inPort: Int, paramIdx: Int, scale: Float = 0.10f, attenParamIdx: Int = -1) =
        NativeCvLink(inPort, paramIdx, scale, attenParamIdx)

    fun linksFor(kind: ModuleKind): List<NativeCvLink> = when (kind) {
        // Core Synth & FX
        ModuleKind.VCO_COMPLEX -> listOf(cv(0, 0, 0.25f), cv(1, 0, 0.08f, 4), cv(2, 3), cv(3, 5))
        ModuleKind.VCF_SVF     -> listOf(cv(1, 0, 0.10f, 2), cv(2, 0, 0.08f), cv(3, 1))
        ModuleKind.ENV_FUNC    -> listOf(cv(2, 0), cv(2, 1))
        ModuleKind.LFO_NOISE   -> listOf(cv(0, 0))
        ModuleKind.VCA_MIX     -> listOf(cv(1, 0), cv(3, 1))
        ModuleKind.DLY_BBD     -> listOf(cv(2, 0), cv(3, 1))
        ModuleKind.VCO_TZFM    -> listOf(cv(0, 0, 0.25f), cv(1, 0, 0.10f, 1))
        ModuleKind.VCF_LADDER  -> listOf(cv(1, 0, 0.10f, 2), cv(2, 1))
        ModuleKind.FOLD_RING   -> listOf(cv(2, 0))
        ModuleKind.REV_SPRING  -> listOf(cv(2, 2))

        // Wave 2
        ModuleKind.CXO_DUAL    -> listOf(cv(0, 0, 0.25f), cv(1, 1, 0.25f), cv(2, 2), cv(3, 3))
        ModuleKind.LPG_DUAL    -> listOf(cv(1, 0), cv(3, 3))
        ModuleKind.POL_SCALE   -> listOf(cv(1, 0), cv(3, 2))

        // Wave 3
        ModuleKind.MIX_4       -> listOf(cv(4, 4), cv(5, 5), cv(6, 6), cv(7, 7))
        ModuleKind.XFAD_2      -> listOf(cv(2, 0), cv(5, 1))
        ModuleKind.FFB_4       -> listOf(cv(1, 5))
        ModuleKind.VCF_JUNE    -> listOf(cv(1, 0, 0.10f, 2), cv(2, 0, 0.08f))
        ModuleKind.VCF_SK20    -> listOf(cv(1, 0), cv(2, 2))
        ModuleKind.PLL_SYNC    -> listOf(cv(1, 1))
        ModuleKind.PHS_VC      -> listOf(cv(1, 0))

        // Wave 4
        ModuleKind.ALIS_OSC    -> listOf(cv(0, 0, 0.25f), cv(1, 1), cv(2, 2))
        ModuleKind.WOBL_LFO    -> listOf(cv(0, 0), cv(1, 1))
        ModuleKind.SLOP_2      -> listOf(cv(1, 0), cv(2, 1), cv(4, 3), cv(5, 4))
        ModuleKind.BRST_1      -> listOf(cv(1, 0), cv(2, 1))
        ModuleKind.COMB_1      -> listOf(cv(1, 0, 0.25f), cv(2, 1))
        ModuleKind.CRSH_1      -> listOf(cv(2, 0))
        ModuleKind.VCF_SEM     -> listOf(cv(1, 0), cv(2, 2))
        ModuleKind.VCF_DIO     -> listOf(cv(1, 0), cv(2, 0, 0.06f))

        // Wave 5 Synth & Drum Voices
        ModuleKind.VOX_PLUK    -> listOf(cv(0, 0, 0.25f), cv(3, 1))
        ModuleKind.VOX_ACID    -> listOf(cv(0, 0, 0.25f), cv(2, 1, 0.06f))
        ModuleKind.VOX_BELL    -> listOf(cv(0, 0, 0.25f), cv(2, 2), cv(3, 5))
        ModuleKind.VOX_DRON    -> listOf(cv(0, 0, 0.25f), cv(2, 3))
        ModuleKind.VOX_FORM    -> listOf(cv(0, 0, 0.25f), cv(2, 1), cv(3, 2))
        ModuleKind.VOX_CHIP    -> listOf(cv(0, 0, 0.25f))
        ModuleKind.DRM_POPK    -> listOf(cv(3, 0))
        ModuleKind.DRM_MTL78   -> listOf(cv(3, 1))
        ModuleKind.DRM_ZAP     -> listOf(cv(1, 0, 0.25f), cv(2, 1), cv(3, 3))
        ModuleKind.DRM_CLNG    -> listOf(cv(1, 0, 0.25f), cv(2, 1), cv(3, 2))
        ModuleKind.DRM_BONG    -> listOf(cv(2, 0, 0.25f), cv(3, 2, 0.25f))

        // Wave 6 Sequencers & Mod
        ModuleKind.SEQ_DUAL8   -> listOf(cv(3, 4))
        ModuleKind.SEQ_TURG1   -> listOf(cv(2, 0))
        ModuleKind.CLK_POLY6   -> listOf(cv(3, 2))
        ModuleKind.SEQ_MARK1   -> listOf(cv(2, 0), cv(3, 1))
        ModuleKind.CLK_SWNG4   -> listOf(cv(2, 2))
        ModuleKind.MOD_QUADL   -> listOf(cv(0, 0), cv(1, 1))
        ModuleKind.MOD_CURV8   -> listOf(cv(2, 1))

        // Wave 7
        ModuleKind.OSC_FDIV2   -> listOf(cv(1, 0), cv(3, 1))
        ModuleKind.FX_RAIN8    -> listOf(cv(3, 0), cv(4, 1))
        ModuleKind.FX_CLUD1    -> listOf(cv(2, 0), cv(3, 1), cv(4, 2))
        ModuleKind.FX_GRAN1    -> listOf(cv(2, 0), cv(3, 3))
        ModuleKind.VOX_RESO3   -> listOf(cv(1, 0, 0.25f), cv(2, 1), cv(3, 2))
        ModuleKind.MOD_CHAO1   -> listOf(cv(0, 0), cv(1, 1))
        ModuleKind.FX_TAPE3    -> listOf(cv(2, 0), cv(3, 2))

        // Wave 8
        ModuleKind.ENV_MSEG1   -> listOf(cv(2, 3))
        ModuleKind.MOD_VCA4    -> listOf(cv(1, 0), cv(3, 1), cv(5, 2), cv(7, 3))
        ModuleKind.FX_DYN2     -> listOf(cv(3, 4))
        ModuleKind.OSC_WAVE1   -> listOf(cv(0, 0, 0.25f), cv(1, 1), cv(3, 2))
        ModuleKind.OSC_HARM8   -> listOf(cv(0, 0, 0.25f), cv(1, 1), cv(2, 2))
        ModuleKind.FX_VOC8     -> listOf(cv(2, 0))
        ModuleKind.FX_DRIV1    -> listOf(cv(2, 0))
        ModuleKind.FX_FLNG1    -> listOf(cv(2, 0), cv(3, 2))

        // Wave 9
        ModuleKind.DRM_BRK8    -> listOf(cv(3, 1, 0.25f), cv(4, 2))
        ModuleKind.MOD_OCTA8   -> listOf(cv(2, 1))
        ModuleKind.OSC_PD1     -> listOf(cv(0, 0, 0.25f), cv(1, 1))
        ModuleKind.OSC_PHAS2   -> listOf(cv(0, 0, 0.25f), cv(1, 1, 0.20f), cv(2, 2), cv(3, 5))

        // Wave 10
        ModuleKind.SEQ_DICE1   -> listOf(cv(2, 4))
        ModuleKind.OSC_QVCO4   -> listOf(cv(0, 0, 0.25f), cv(4, 0, 0.08f, 5), cv(5, 3))
        ModuleKind.MOD_WOGL1   -> listOf(cv(1, 0), cv(2, 1))
        ModuleKind.VOX_CENT3   -> listOf(cv(0, 0, 0.25f), cv(2, 2), cv(3, 3), cv(4, 5))
        ModuleKind.PLAY_ESP1   -> listOf(cv(1, 2), cv(2, 5))
        ModuleKind.FX_LOOP4    -> listOf(cv(4, 12), cv(4, 13), cv(4, 14), cv(4, 15), cv(5, 2))

        // Wave 11
        ModuleKind.CV_MRPH4    -> listOf(cv(3, 2))
        ModuleKind.VCF_OTA2    -> listOf(cv(2, 0, 0.10f, 5), cv(3, 1), cv(4, 2), cv(5, 0, 0.11f, 6))
        ModuleKind.MOD_CP3     -> listOf(cv(3, 3))
        ModuleKind.OSC_RING2   -> listOf(cv(0, 0, 0.25f), cv(1, 3, 0.25f), cv(2, 0, 0.08f), cv(3, 2, 0.08f), cv(4, 8))

        else -> emptyList()
    }
}
