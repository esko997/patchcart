package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.Px
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Curated per-module CV Expander Wing registry (Option B + per-jack bipolar attenuverters):
 * Exposes ONLY continuous `0..1` dials that do NOT already have a dedicated base-panel CV jack,
 * bolted onto the right edge of the module's 3U faceplate when `m.expanded == true`.
 *
 * Virtual port IDs (`CV_PORT_BASE + paramIdx`) match C++ `patchcart::CV_EXPANDER_PORT_BASE` (64) 1:1.
 * Virtual attenuverter dial IDs (`CV_ATTEN_BASE + paramIdx`) pack into `TargetId.KIND_DIAL` cleanly.
 */
data class CvExpanderSlot(
    val paramIdx: Int,
    val label: String,
    val accentLane: Int = 4,
)

object CvExpanderRegistry {
    const val CV_PORT_BASE = 64
    const val CV_ATTEN_BASE = 256
    const val DEFAULT_ATTEN = 0.875f // +75% positive depth so patching modulates immediately!

    private const val COL_W = 54
    private const val ROW_H = 34
    private const val MAX_ROWS_PER_COL = 6

    private fun s(p: Int, lbl: String, lane: Int = 4) = CvExpanderSlot(p, lbl, lane)

    /** Curated list of continuous un-CV'd dials for [kind], or empty if [kind] needs no CV expander. */
    fun slotsFor(kind: ModuleKind): List<CvExpanderSlot> = when (kind) {
        // Core Synth & FX
        ModuleKind.VCO_COMPLEX -> listOf(s(1, "FINE", 0), s(4, "FM·A", 0))
        ModuleKind.VCF_SVF     -> listOf(s(1, "RES", 1), s(2, "ENV", 2), s(4, "DRV", 1))
        ModuleKind.ENV_FUNC    -> listOf(s(0, "RISE", 2), s(1, "FALL", 2), s(3, "CRV", 4))
        ModuleKind.LFO_NOISE   -> listOf(s(1, "LVL", 4))
        ModuleKind.SEQ_8       -> listOf(s(0, "BPM", 3))
        ModuleKind.OUT_MASTER  -> listOf(s(0, "LVL", 6))
        ModuleKind.VCA_MIX     -> listOf(s(0, "LV1", 4), s(1, "LV2", 4), s(2, "AX3", 4), s(3, "AX4", 4))
        ModuleKind.DLY_BBD     -> listOf(s(1, "FDBK", 5), s(2, "MIX", 5), s(3, "TONE", 5), s(4, "SPRD", 5))
        ModuleKind.VCO_TZFM    -> listOf(s(3, "FINE", 0))
        ModuleKind.VCF_LADDER  -> listOf(s(2, "ENV", 2), s(4, "DRV", 1))
        ModuleKind.ENV_ADSR    -> listOf(s(0, "ATK", 2), s(1, "DEC", 2), s(2, "SUS", 6), s(3, "REL", 2))
        ModuleKind.FOLD_RING   -> listOf(s(1, "SYM", 7), s(2, "RING", 7))
        ModuleKind.REV_SPRING  -> listOf(s(0, "DEC", 5), s(1, "DAMP", 5))
        ModuleKind.CLK_LOGIC   -> listOf(s(0, "BPM", 3), s(1, "PROB", 3))
        ModuleKind.UTIL_ATTEN  -> listOf(s(0, "ATN1", 4), s(1, "OFF1", 4), s(2, "ATN2", 4), s(3, "OFF2", 4))
        ModuleKind.A156_QUANT  -> listOf(s(2, "OCT", 1))
        ModuleKind.A170_SLEW   -> listOf(s(0, "SLW", 4), s(1, "RISE", 2), s(2, "FALL", 2))

        // Wave 2
        ModuleKind.LFSR_REG    -> listOf(s(0, "RATE", 3), s(1, "PROB", 4), s(2, "LEN", 6), s(4, "SCAL", 4))
        ModuleKind.CXO_DUAL    -> listOf(s(4, "SYM", 0))
        ModuleKind.LPG_DUAL    -> listOf(s(0, "OFS1", 1), s(1, "DEC1", 2), s(3, "OFS2", 1), s(4, "DEC2", 2))
        ModuleKind.QAD_ENV     -> listOf(
            s(0, "A1", 2), s(1, "D1", 2), s(2, "A2", 2), s(3, "D2", 2),
            s(4, "A3", 2), s(5, "D3", 2), s(6, "A4", 2), s(7, "D4", 2),
        )
        ModuleKind.COMP_RECT   -> listOf(s(0, "THR", 4), s(1, "WIN", 4))
        ModuleKind.POL_SCALE   -> listOf(s(1, "OFFA", 4), s(3, "OFFB", 4))
        ModuleKind.MIC_ENV     -> listOf(s(0, "GAIN", 7), s(1, "ATK", 2), s(2, "REL", 2), s(3, "THR", 3))

        // Wave 3
        ModuleKind.MIX_4       -> listOf(s(0, "LV1", 6), s(1, "LV2", 6), s(2, "LV3", 6), s(3, "LV4", 6))
        ModuleKind.EUCL_4      -> listOf(s(0, "BPM", 3), s(2, "FIL1", 3), s(3, "ROT", 3), s(4, "FIL2", 3), s(6, "FIL3", 3), s(8, "FIL4", 3))
        ModuleKind.NOIS_SH     -> listOf(s(0, "RATE", 4), s(1, "TONE", 4), s(2, "SLEW", 4))
        ModuleKind.BOOL_4      -> listOf(s(0, "THR", 4))
        ModuleKind.FFB_4       -> listOf(s(0, "B1", 1), s(1, "B2", 1), s(2, "B3", 1), s(3, "B4", 1), s(4, "Q", 6))
        ModuleKind.VCF_JUNE    -> listOf(s(1, "RES", 1), s(2, "CVAM", 2), s(3, "HPF", 1), s(5, "CHOR", 5))
        ModuleKind.VCF_SK20    -> listOf(s(1, "HRES", 7), s(3, "LRES", 7), s(4, "DRV", 7))
        ModuleKind.PLL_SYNC    -> listOf(s(0, "LAG", 6), s(1, "MULT", 0), s(2, "RNG", 4))
        ModuleKind.PHS_VC      -> listOf(s(1, "FDBK", 5), s(2, "MIX", 5), s(4, "RATE", 4), s(5, "DPTH", 5))

        // Wave 4
        ModuleKind.JOY_AXIS    -> listOf(s(4, "SPD", 4))
        ModuleKind.ALIS_OSC    -> listOf(s(2, "BITS", 7), s(3, "SUB", 0))
        ModuleKind.WOBL_LFO    -> listOf(s(2, "DAMP", 4))
        ModuleKind.SLOP_2      -> listOf(s(2, "CRV1", 2), s(5, "CRV2", 2))
        ModuleKind.MTX_3       -> listOf(
            s(0, "1→1", 4), s(1, "2→1", 4), s(2, "3→1", 4),
            s(3, "1→2", 4), s(4, "2→2", 4), s(5, "3→2", 4),
            s(6, "1→3", 4), s(7, "2→3", 4), s(8, "3→3", 4),
        )
        ModuleKind.BRST_1      -> listOf(s(2, "ACCL", 3), s(3, "PROB", 3))
        ModuleKind.COMB_1      -> listOf(s(2, "DAMP", 5), s(3, "MIX", 5))
        ModuleKind.CRSH_1      -> listOf(s(1, "BITS", 7), s(2, "MIX", 7))
        ModuleKind.VCF_SEM     -> listOf(s(1, "RES", 1), s(3, "DRV", 1))
        ModuleKind.VCF_DIO     -> listOf(s(1, "RES", 3), s(3, "DRV", 3))

        // Wave 5 Synth & Drum Voices
        ModuleKind.VOX_PLUK    -> listOf(s(2, "BRGT", 0), s(3, "POS", 0), s(4, "BODY", 0))
        ModuleKind.VOX_ACID    -> listOf(s(1, "CUT", 4), s(2, "RES", 4), s(3, "ENV", 2), s(4, "DEC", 2), s(5, "DRV", 7))
        ModuleKind.VOX_BELL    -> listOf(s(3, "IDEC", 6), s(4, "ADEC", 2), s(6, "HARM", 6))
        ModuleKind.VOX_DRON    -> listOf(s(2, "DET", 5), s(4, "RES", 1), s(5, "CHOR", 5))
        ModuleKind.VOX_FORM    -> listOf(s(3, "RES", 2), s(4, "BRTH", 2), s(5, "DEC", 2))
        ModuleKind.VOX_CHIP    -> listOf(s(3, "SPD", 1), s(4, "VIB", 1), s(5, "DEC", 2))
        ModuleKind.DRM_POPK    -> listOf(s(1, "KDEC", 3), s(2, "BTON", 3), s(3, "CTON", 3), s(4, "PNCH", 7), s(5, "LVL", 3))
        ModuleKind.DRM_MTL78   -> listOf(s(0, "HTON", 7), s(2, "TTON", 7), s(3, "GSPD", 3), s(4, "GLEN", 3), s(5, "LVL", 7))
        ModuleKind.DRM_MINIP   -> listOf(s(0, "BDTN", 3), s(1, "SDTN", 3), s(2, "QJTN", 3), s(3, "CYDC", 3), s(4, "AGE", 7), s(5, "LVL", 3))
        ModuleKind.DRM_ZAP     -> listOf(s(3, "SNAP", 2), s(4, "NOIS", 2))
        ModuleKind.DRM_CLNG    -> listOf(s(3, "DEC", 7), s(4, "GRIT", 7), s(5, "SNAP", 7))
        ModuleKind.DRM_BONG    -> listOf(s(1, "LO.D", 2), s(2, "VACT", 0), s(3, "FM", 0), s(4, "WOOD", 0), s(5, "DEC", 2))

        // Wave 6 Sequencers & Mod
        ModuleKind.SEQ_DUAL8   -> listOf(s(0, "BPM", 3), s(31, "GTW", 2))
        ModuleKind.SEQ_GRID8   -> listOf(s(17, "BPM", 2))
        ModuleKind.SEQ_CART4   -> listOf(s(18, "GLD", 6))
        ModuleKind.SEQ_TURG1   -> listOf(s(2, "SCAL", 4), s(4, "GATE", 4))
        ModuleKind.CLK_POLY6   -> listOf(s(0, "BPM", 3))
        ModuleKind.SEQ_MARK1   -> listOf(s(2, "DENS", 5), s(5, "OCT", 5))
        ModuleKind.CLK_SWNG4   -> listOf(s(0, "BPM", 3), s(3, "HUM", 3), s(5, "GATE", 3))
        ModuleKind.MOD_QUADL   -> listOf(s(2, "LVL", 4))
        ModuleKind.MOD_CURV8   -> listOf(s(0, "RATE", 5))

        // Wave 7
        ModuleKind.CV_SH2      -> listOf(s(0, "SLWA", 4), s(2, "SLWB", 4))
        ModuleKind.OSC_FDIV2   -> listOf(s(2, "LVLA", 0), s(3, "LVLB", 0), s(4, "SUB", 0))
        ModuleKind.CV_ALU8     -> listOf(s(1, "PROB", 6), s(2, "THR", 6), s(3, "SCAL", 6), s(4, "SLW", 6))
        ModuleKind.FX_RAIN8    -> listOf(s(2, "PTCH", 5), s(3, "TILT", 5), s(4, "MIX", 5))
        ModuleKind.FX_CLUD1    -> listOf(s(3, "DAMP", 6), s(4, "MIX", 6))
        ModuleKind.FX_GRAN1    -> listOf(s(1, "SIZE", 1), s(2, "DENS", 1), s(4, "MIX", 1))
        ModuleKind.VOX_RESO3   -> listOf(s(3, "DAMP", 0), s(4, "POS", 0))
        ModuleKind.MOD_CHAO1   -> listOf(s(2, "SCAL", 2))
        ModuleKind.FX_TAPE3    -> listOf(s(1, "DPTH", 5), s(3, "WARM", 5), s(4, "MIX", 5))

        // Wave 8
        ModuleKind.ENV_FUNC4   -> listOf(
            s(0, "RIS1", 2), s(1, "FAL1", 2), s(2, "CRV1", 4),
            s(4, "RIS4", 2), s(5, "FAL4", 2), s(6, "CRV4", 4),
            s(8, "ATN1", 4), s(9, "ATN2", 4), s(10, "ATN3", 4), s(11, "ATN4", 4),
        )
        ModuleKind.ENV_MSEG1   -> listOf(s(0, "DLY", 2), s(1, "ATK", 2), s(2, "HLD", 2), s(4, "SUS", 6), s(5, "REL", 2), s(7, "CRV", 4))
        ModuleKind.MOD_VCA4    -> listOf(s(0, "LV1", 4), s(1, "LV2", 4), s(2, "LV3", 4), s(3, "LV4", 4), s(4, "CRV", 4))
        ModuleKind.FX_DYN2     -> listOf(s(0, "THR", 3), s(1, "RAT", 3), s(2, "REL", 3), s(3, "MKP", 3))
        ModuleKind.OSC_WAVE1   -> listOf(s(3, "SUB", 0))
        ModuleKind.OSC_HARM8   -> listOf(
            s(3, "DET", 0), s(4, "H1", 0), s(5, "H2", 0), s(6, "H3", 0), s(7, "H4", 0),
            s(8, "H5", 0), s(9, "H6", 0), s(10, "H7", 0), s(11, "H8", 0),
        )
        ModuleKind.FX_VOC8     -> listOf(s(1, "REL", 6), s(2, "SIBL", 6), s(3, "Q", 6), s(4, "MIX", 6))
        ModuleKind.FX_DRIV1    -> listOf(s(1, "BIAS", 7), s(2, "TILT", 7), s(3, "MIX", 7))
        ModuleKind.FX_FLNG1    -> listOf(s(1, "DPTH", 5), s(3, "FDBK", 5), s(4, "MIX", 5))

        // Wave 9 (100-Module Milestone!)
        ModuleKind.DRM_BRK8    -> listOf(s(0, "BPM", 3), s(3, "DEC", 2), s(4, "12B", 7))
        ModuleKind.MOD_OCTA8   -> listOf(s(0, "RATE", 4), s(2, "LVL", 0), s(3, "SPRD", 6), s(4, "JITT", 2))
        ModuleKind.CV_TOOL6    -> listOf(s(0, "MX.A", 6), s(1, "MX.B", 6), s(2, "OFFS", 4), s(3, "SLEW", 4))
        ModuleKind.OSC_PD1     -> listOf(s(2, "L2.T", 6), s(3, "DCW", 2), s(4, "DEC", 2))
        ModuleKind.OSC_PHAS2   -> listOf(s(3, "FOLD", 2), s(4, "SYM", 0))

        // Wave 10 (v1.1.0)
        ModuleKind.SEQ_STAG8   -> listOf(s(28, "GLID", 4), s(29, "GT.W", 4), s(30, "BPM", 4))
        ModuleKind.SEQ_DICE1   -> listOf(s(5, "VAR", 1), s(6, "RNG", 1), s(7, "BIAS", 1), s(18, "GT.W", 1))
        ModuleKind.OSC_QVCO4   -> listOf(s(4, "PW", 0), s(5, "FM", 0), s(10, "DRFT", 0), s(11, "DRIV", 0))
        ModuleKind.CV_VOIC4    -> listOf(s(5, "LEAD", 6), s(6, "STRM", 6), s(7, "OCT", 6))
        ModuleKind.MOD_WOGL1   -> listOf(s(2, "INFL", 2), s(4, "AUDP", 2), s(5, "SLEW", 2), s(6, "BRST", 2))
        ModuleKind.VOX_CENT3   -> listOf(s(1, "TONC", 7), s(7, "DEC", 7), s(8, "DET", 7), s(9, "DRIV", 7))
        ModuleKind.PLAY_ESP1   -> listOf(s(0, "GAIN", 5), s(1, "LO.C", 5), s(3, "ATK", 5), s(4, "REL", 5))
        ModuleKind.FX_LOOP4    -> listOf(s(3, "WOBL", 3), s(4, "TONE", 3), s(5, "MIX", 3), s(8, "L1", 3), s(9, "L2", 3), s(10, "L3", 3), s(11, "L4", 3))

        // Wave 11 (v1.2.0)
        ModuleKind.CV_MRPH4    -> listOf(s(6, "NW1", 6), s(10, "NE1", 6), s(14, "SW1", 6), s(18, "SE1", 6))
        ModuleKind.SEQ_PROB4   -> listOf(s(0, "BPM", 2), s(6, "RT1", 2), s(7, "RT2", 2), s(10, "GL1", 6))
        ModuleKind.VCF_OTA2    -> listOf(s(5, "CV.A", 5), s(6, "KEY", 5), s(7, "DRIV", 7), s(8, "SPRD", 6))
        ModuleKind.MOD_CP3     -> listOf(s(0, "CH1", 7), s(1, "CH2", 7), s(2, "CH3", 7), s(4, "FEED", 7), s(5, "TONE", 6))
        ModuleKind.OSC_RING2   -> listOf(s(7, "XMOD", 0), s(8, "BAL", 0))

        // Pure routing, display, or fully base-CV'd modules (skip to keep UX crisp!)
        else -> emptyList()
    }

    fun supportsExpander(kind: ModuleKind): Boolean = slotsFor(kind).isNotEmpty()

    fun wingWidthPx(kind: ModuleKind): Int {
        val n = slotsFor(kind).size
        if (n == 0) return 0
        val cols = if (n > MAX_ROWS_PER_COL) 2 else 1
        return cols * COL_W + 4
    }

    fun slotLabel(kind: ModuleKind, paramIdx: Int): String =
        slotsFor(kind).firstOrNull { it.paramIdx == paramIdx }?.label
            ?: ParamFormat.paramControlName(kind, paramIdx).take(5)
}

/**
 * Draws the bolted-on right-hand **CV Expander Wing** (with per-jack bipolar attenuverter dials)
 * when [mod].expanded is true, OR registers compact hidden cable-anchor badges when collapsed so
 * patched CV Expander cables remain active and cleanly anchored!
 */
internal fun RackPainter.drawCvExpanderWing(
    px: Px,
    vp: RackViewport,
    mod: ModuleInstance,
    wingX: Int,
    y: Int,
    wingW: Int,
    h: Int,
    nowMs: Long,
) {
    val slots = CvExpanderRegistry.slotsFor(mod.kind)
    if (slots.isEmpty() || wingW <= 0) return

    val accent = mod.kind.accentColor()
    val cols = if (slots.size > 6) 2 else 1
    val rowsPerCol = (slots.size + cols - 1) / cols
    val bodyTop = y + 17
    val rowH = ((h - 22) / rowsPerCol.coerceAtLeast(1)).coerceIn(28, 34)

    if (!isLayoutOnly) {
        // Wing frame bolted flush to the module's right seam
        px.frame(wingX, y, wingW, h, Cart.INK, accent)
        px.rect(wingX, y + 1, 1, h - 2, Cart.BAND) // subtle seam groove
        px.rect(wingX + 2, y + 2, wingW - 4, 11, Cart.DUSK)
        px.rect(wingX + 2, y + 12, wingW - 4, 1, Cart.GOLD)
        px.textCenter(if (cols == 1) "CV EXP" else "CV EXPANDER", wingX + wingW / 2, y + 4, Cart.GOLD)
    }

    val colW = (wingW - 4) / cols
    for ((idx, slot) in slots.withIndex()) {
        val col = idx / rowsPerCol
        val row = idx % rowsPerCol
        val rx = wingX + 2 + col * colW
        val ry = bodyTop + row * rowH
        val cy = ry + rowH / 2 - 2
        val jackX = rx + 14
        val dialX = rx + colW - 14
        val portId = CvExpanderRegistry.CV_PORT_BASE + slot.paramIdx
        val slotCol = Cart.lane(slot.accentLane)

        // CV Input Jack (always records coordinates even in isLayoutOnly!)
        drawJack(px, vp, mod.id, portId, false, slot.label, jackX, cy, slotCol)

        if (!isLayoutOnly) {
            // Subtle row divider
            if (row > 0) px.rect(rx + 2, ry - 1, colW - 4, 1, Cart.DEEP)
            // Mini bipolar attenuverter dial right next to the CV jack!
            val attSub = CvExpanderRegistry.CV_ATTEN_BASE + slot.paramIdx
            val attTid = TargetId.pack(TargetId.KIND_DIAL, mod.id, attSub)
            val foc = isFocused(vp, attTid)
            val held = foc && session.heldAdjust
            val attVal = mod.cvAttenValue(slot.paramIdx)
            val attCol = when {
                abs(attVal - 0.5f) < 0.04f -> Cart.SLATE
                attVal > 0.5f -> Cart.lane(0) // + positive depth
                else -> Cart.lane(2)          // - inverted depth
            }
            px.dial(dialX, cy, 5, attVal, attCol, foc, held, 0f)
            val pct = ((attVal - 0.5f) * 200f).roundToInt()
            val pTxt = if (pct == 0) "0" else if (pct > 0) "+$pct" else "$pct"
            px.textCenter(pTxt, dialX, cy + 8, if (foc) Cart.GOLD else Cart.FOG)
            vp.hits.add(attTid, TargetId.KIND_DIAL, dialX - 8, cy - 8, 17, 22, dialX, cy)
        }
    }
}

/**
 * When a module is collapsed (`!mod.expanded`) or folded, anchors any already-patched CV Expander
 * cables (`toPort >= 64`) to a glowing `CV` terminal badge on the module's right edge so modulation
 * stays live and visible even after closing the Expander Wing!
 */
internal fun RackPainter.anchorCollapsedCvExpanderCables(
    px: Px,
    vp: RackViewport,
    mod: ModuleInstance,
    anchorX: Int,
    anchorY: Int,
) {
    val activeCvPorts = session.doc.cables
        .asSequence()
        .filter { it.toModule == mod.id && it.toPort >= CvExpanderRegistry.CV_PORT_BASE }
        .map { it.toPort }
        .distinct()
        .toList()
    if (activeCvPorts.isEmpty()) return

    for (p in activeCvPorts) {
        val tid = TargetId.pack(TargetId.KIND_JACK_IN, mod.id, p)
        vp.jackX[tid] = anchorX
        vp.jackY[tid] = anchorY
        vp.jackColor[tid] = Cart.GOLD
    }
    if (!isLayoutOnly) {
        // Tiny glowing gold "CV" tab badge showing active background expander modulation!
        px.rect(anchorX - 11, anchorY - 5, 11, 10, Cart.INK)
        px.rect(anchorX - 10, anchorY - 4, 9, 8, Cart.GOLD)
        px.text("CV", anchorX - 10, anchorY - 3, Cart.ON_ACCENT)
    }
}
