package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.Px
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Bespoke Cartridge pixel-art faceplates for Wave 11 (v1.2.0-dev, 113 modules total, 3U = 228 px):
 * - MRPH·4 (4-Corner Vector Scene Morph Pad, Compact 164px / Studio Wide 296px)
 * - PROB·4 (4-Lane CV + Gate Probability & Scene Sequencer, Compact 180px / Studio Wide 312px)
 * - OTA·2  (Dual 12/24 dB Vintage OTA Filter + Linked HPF, 146px)
 * - CP3·3  (Overdriving 3-Ch Vintage Analog Mixer, 126px)
 * - RING·2 (Screaming Dual Ring-Mod VCO, 152px)
 */
internal object ModulePaintersV11 {

    fun drawBody(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        when (m.kind) {
            ModuleKind.CV_MRPH4  -> drawCvMrph4(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.SEQ_PROB4 -> drawSeqProb4(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VCF_OTA2  -> drawVcfOta2(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.MOD_CP3   -> drawModCp3(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.OSC_RING2 -> drawOscRing2(rp, px, vp, m, x, y, w, h, nowMs)
            else -> drawLivePanel(rp, px, vp, m, x, y, w, nowMs)
        }
    }

    /** Draggable vertical bar control backed directly by a standard `KIND_DIAL` paramIdx (`0..1`). */
    private fun drawVertBar(
        rp: RackPainter, px: Px, vp: RackViewport,
        modId: Int, paramIdx: Int, label: String,
        bx: Int, by: Int, bw: Int, bh: Int,
        fillCol: Int, active: Boolean, showLabel: Boolean = true,
    ) {
        if (rp.isLayoutOnly) return
        val tid = TargetId.pack(TargetId.KIND_DIAL, modId, paramIdx)
        val foc = rp.isFocused(vp, tid)
        val v = rp.session.doc.param(modId, paramIdx).coerceIn(0f, 1f)
        val barH = if (showLabel) (bh - 11).coerceAtLeast(8) else (bh - 2).coerceAtLeast(8)
        px.rect(bx + 1, by + 1, (bw - 2).coerceAtLeast(2), barH, Cart.DEEP)
        val fillH = (v * barH).roundToInt().coerceIn(0, barH)
        if (fillH > 0) {
            val fy = by + 1 + (barH - fillH)
            px.rect(bx + 2, fy, (bw - 4).coerceAtLeast(2), fillH, if (foc) Cart.WHITE else if (active) Cart.GOLD else fillCol)
            px.rect(bx + 2, fy, (bw - 4).coerceAtLeast(2), 2, Cart.WHITE)
        }
        val modDelta = rp.session.liveKnobModDelta(modId, paramIdx)
        if (modDelta != null) {
            val eff = (v + modDelta).coerceIn(0f, 1f)
            val my = by + 1 + (barH - (eff * barH).roundToInt().coerceIn(0, barH))
            px.rect(bx + 1, (my - 1).coerceIn(by + 1, by + barH - 1), (bw - 2).coerceAtLeast(2), 3, Cart.GOLD)
            px.rect(bx + 2, my.coerceIn(by + 1, by + barH), (bw - 4).coerceAtLeast(2), 1, Cart.WHITE)
        }
        if (showLabel && label.isNotEmpty()) {
            px.textCenter(label, bx + bw / 2, by + bh - 9, if (foc || active) Cart.GOLD else Cart.FOG)
        }
        if (foc) px.corners(bx, by, bw, bh, Cart.GOLD)
        vp.hits.add(tid, TargetId.KIND_DIAL, bx, by, bw, bh, bx + bw / 2, by + barH / 2)
    }

    // ---- 108. MRPH·4 — 4-Corner Vector Scene Morph Pad ----
    private fun drawCvMrph4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val doc = rp.session.doc
        val mx = doc.param(m.id, 0).coerceIn(0f, 1f)
        val my = doc.param(m.id, 1).coerceIn(0f, 1f)
        val rngIdx = doc.param(m.id, 3).roundToInt().coerceIn(0, 2)
        val editC  = doc.param(m.id, 4).roundToInt().coerceIn(0, 3)
        val rngLbl = arrayOf("0..5V", "±5V", "0..10V")[rngIdx]
        val cNames = arrayOf("NW", "NE", "SW", "SE")
        val cCols  = intArrayOf(Cart.lane(6), Cart.GOLD, Cart.lane(2), Cart.lane(4))

        fun drawMorphPad(px0: Int, py0: Int, pw: Int, ph: Int) {
            val padId = TargetId.pack(TargetId.KIND_KEY, m.id, 98)
            val foc = rp.isFocused(vp, padId)
            px.frame(px0, py0, pw, ph, Cart.INK, if (foc) Cart.GOLD else Cart.SLATE)
            // Subtle center crosshairs
            px.rect(px0 + 2, py0 + ph / 2, pw - 4, 1, Cart.BAND)
            px.rect(px0 + pw / 2, py0 + 2, 1, ph - 4, Cart.BAND)

            val dotX = px0 + 6 + (mx * (pw - 12)).roundToInt()
            val dotY = py0 + 6 + (my * (ph - 12)).roundToInt()

            // Vector weight lines from crosshair to all 4 corners
            px.line(px0 + 4, py0 + 4, dotX, dotY, if (editC == 0) Cart.lane(6) else Cart.BAND)
            px.line(px0 + pw - 5, py0 + 4, dotX, dotY, if (editC == 1) Cart.GOLD else Cart.BAND)
            px.line(px0 + 4, py0 + ph - 5, dotX, dotY, if (editC == 2) Cart.lane(2) else Cart.BAND)
            px.line(px0 + pw - 5, py0 + ph - 5, dotX, dotY, if (editC == 3) Cart.lane(4) else Cart.BAND)

            // Corner labels
            px.text("NW", px0 + 3, py0 + 3, if (editC == 0) Cart.WHITE else Cart.lane(6))
            px.textRight("NE", px0 + pw - 3, py0 + 3, if (editC == 1) Cart.WHITE else Cart.GOLD)
            px.text("SW", px0 + 3, py0 + ph - 10, if (editC == 2) Cart.WHITE else Cart.lane(2))
            px.textRight("SE", px0 + pw - 3, py0 + ph - 10, if (editC == 3) Cart.WHITE else Cart.lane(4))

            // Glowing morph puck
            px.ring(dotX, dotY, 6, Cart.GOLD)
            px.disc(dotX, dotY, 3, Cart.WHITE)
            vp.hits.add(padId, TargetId.KIND_KEY, px0, py0, pw, ph, px0 + pw / 2, py0 + ph / 2)
        }

        if (m.isWideActive()) {
            // Studio Wide Mode (296 px): Giant 108×108 Morph Pad + Live 4-Ch Output Meters + 4 Corner Bar Sliders!
            drawMorphPad(x + 8, y + 18, 108, 108)

            // Center live 4-channel interpolated CV output meters
            val mx0 = x + 122; val my0 = y + 18; val mw = 52; val mh = 108
            px.frame(mx0, my0, mw, mh, Cart.INK, Cart.SLATE)
            px.textCenter("LIVE CV", mx0 + mw / 2, my0 + 3, Cart.FOG)
            for (c in 0 until 4) {
                val lv = rp.session.telemetry.auxVal(m.id, c).coerceIn(0f, 1f)
                val bx = mx0 + 4 + c * 11
                val barMax = 76
                px.rect(bx, my0 + 16, 9, barMax, Cart.DEEP)
                val bh = (lv * barMax).roundToInt().coerceIn(0, barMax)
                if (bh > 0) {
                    px.rect(bx + 1, my0 + 16 + (barMax - bh), 7, bh, cCols[c])
                    px.rect(bx + 1, my0 + 16 + (barMax - bh), 7, 2, Cart.WHITE)
                }
                px.textCenter("${c + 1}", bx + 4, my0 + mh - 11, Cart.BONE)
            }

            // Right side: 4 direct corner pills + 4 corner CV vertical bars + SLEW / RNG / RND
            val rx = x + 180
            for (k in 0 until 4) {
                rp.drawBtn(px, vp, m.id, 10 + k, rx + k * 27, y + 18, 25, 15, cNames[k], editC == k, cCols[k])
            }
            for (c in 0 until 4) {
                drawVertBar(rp, px, vp, m.id, 6 + editC * 4 + c, "C${c + 1}", rx + c * 27, y + 37, 25, 68, cCols[editC], true)
            }

            // Control strip below pad/bars
            rp.drawDial(px, vp, m.id, 2, "SLEW", x + 36, y + 150, 7, Cart.lane(6), nowMs)
            rp.drawBtn(px, vp, m.id, 0, x + 70,  y + 138, 56, 15, rngLbl, true, Cart.GOLD)
            rp.drawBtn(px, vp, m.id, 2, x + 132, y + 138, 60, 15, "RND ${cNames[editC]}", false, Cart.ERROR)
            px.text("EDIT: ${cNames[editC]}", x + 202, y + 142, cCols[editC])

            // Jack bay: 4 IN left + 4 OUT right
            val jy = y + h - 30
            rp.drawJack(px, vp, m.id, 0, false, "X",   x + 24,  jy, Cart.lane(6))
            rp.drawJack(px, vp, m.id, 1, false, "Y",   x + 56,  jy, Cart.lane(6))
            rp.drawJack(px, vp, m.id, 2, false, "RND", x + 88,  jy, Cart.ERROR)
            rp.drawJack(px, vp, m.id, 3, false, "SLW", x + 120, jy, Cart.GOLD)
            px.rect(x + 146, jy - 12, 1, 24, Cart.SLATE)
            rp.drawJack(px, vp, m.id, 0, true,  "CV1", x + 172, jy, cCols[0])
            rp.drawJack(px, vp, m.id, 1, true,  "CV2", x + 206, jy, cCols[1])
            rp.drawJack(px, vp, m.id, 2, true,  "CV3", x + 240, jy, cCols[2])
            rp.drawJack(px, vp, m.id, 3, true,  "CV4", x + 274, jy, cCols[3])
            return
        }

        // Compact Mode (164 px): 64×64 Morph Pad + 2×2 Corner Pills + Live CV Strip + 5 Dials + 8 Jacks
        drawMorphPad(x + 6, y + 18, 64, 64)

        // Right of pad: 2×2 corner pills (sub 10..13)
        rp.drawBtn(px, vp, m.id, 10, x + 74,  y + 18, 40, 14, "NW", editC == 0, cCols[0])
        rp.drawBtn(px, vp, m.id, 11, x + 116, y + 18, 40, 14, "NE", editC == 1, cCols[1])
        rp.drawBtn(px, vp, m.id, 12, x + 74,  y + 34, 40, 14, "SW", editC == 2, cCols[2])
        rp.drawBtn(px, vp, m.id, 13, x + 116, y + 34, 40, 14, "SE", editC == 3, cCols[3])

        // Compact live 4-channel horizontal meter strip
        px.frame(x + 74, y + 50, 82, 14, Cart.INK, Cart.SLATE)
        for (c in 0 until 4) {
            val lv = rp.session.telemetry.auxVal(m.id, c).coerceIn(0f, 1f)
            val bx = x + 77 + c * 19
            px.rect(bx, y + 53, 16, 8, Cart.DEEP)
            val bw = (lv * 16f).roundToInt().coerceIn(0, 16)
            if (bw > 0) px.rect(bx, y + 53, bw, 8, cCols[c])
        }

        // RNG & RND pills
        rp.drawBtn(px, vp, m.id, 0, x + 74,  y + 67, 40, 15, rngLbl, true, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 2, x + 116, y + 67, 40, 15, "RND", false, Cart.ERROR)

        // 5 Dials: SLEW + 4 active corner CV values
        val xs5 = col5(x, w)
        rp.drawDial(px, vp, m.id, 2,                "SLW", xs5[0], y + 110, 6, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 6 + editC * 4,    "C1",  xs5[1], y + 110, 6, cCols[editC], nowMs)
        rp.drawDial(px, vp, m.id, 6 + editC * 4 + 1,"C2",  xs5[2], y + 110, 6, cCols[editC], nowMs)
        rp.drawDial(px, vp, m.id, 6 + editC * 4 + 2,"C3",  xs5[3], y + 110, 6, cCols[editC], nowMs)
        rp.drawDial(px, vp, m.id, 6 + editC * 4 + 3,"C4",  xs5[4], y + 110, 6, cCols[editC], nowMs)

        // 4 IN + 4 OUT jacks
        val xs4 = col4(x, w)
        val jy1 = y + h - 56; val jy2 = y + h - 24
        rp.drawJack(px, vp, m.id, 0, false, "X",   xs4[0], jy1, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 1, false, "Y",   xs4[1], jy1, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 2, false, "RND", xs4[2], jy1, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 3, false, "SLW", xs4[3], jy1, Cart.GOLD)

        rp.drawJack(px, vp, m.id, 0, true,  "CV1", xs4[0], jy2, cCols[0])
        rp.drawJack(px, vp, m.id, 1, true,  "CV2", xs4[1], jy2, cCols[1])
        rp.drawJack(px, vp, m.id, 2, true,  "CV3", xs4[2], jy2, cCols[2])
        rp.drawJack(px, vp, m.id, 3, true,  "CV4", xs4[3], jy2, cCols[3])
    }

    // ---- 109. PROB·4 — 4-Lane CV + Gate Probability & Scene Sequencer ----
    private fun drawSeqProb4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val doc = rp.session.doc
        val runOn    = doc.param(m.id, 1) >= 0.5f
        val sceneIdx = doc.param(m.id, 2).roundToInt().coerceIn(0, 3)
        val scaleIdx = doc.param(m.id, 3).roundToInt().coerceIn(0, 15)
        val editLane = doc.param(m.id, 4).roundToInt().coerceIn(0, 3)
        val len      = doc.param(m.id, 5).roundToInt().coerceIn(1, 8)
        val muteMask = doc.param(m.id, 14).roundToInt().coerceIn(0, 15)

        val curStep  = rp.session.telemetry.auxVal(m.id, 0).roundToInt().coerceIn(0, 7)
        val gateMask = rp.session.telemetry.auxVal(m.id, 1).roundToInt()
        val liveScn  = rp.session.telemetry.auxVal(m.id, 2).roundToInt().coerceIn(0, 3)

        val scLbl = ParamFormat.WAVE6_SCALES[scaleIdx]
        val laneCols = intArrayOf(Cart.lane(4), Cart.GOLD, Cart.lane(6), Cart.lane(2))

        if (m.isWideActive()) {
            // Studio Wide Mode (312 px): Full 4×8 interactive probability bar matrix + S1..S4 + M1..M4 + 9 Dials + 12 Jacks!
            rp.drawBtn(px, vp, m.id, 0, x + 6, y + 16, 30, 14, if (runOn) "RUN" else "STP", runOn, Cart.lane(4))
            for (sc in 0 until 4) {
                rp.drawBtn(px, vp, m.id, 10 + sc, x + 39 + sc * 25, y + 16, 23, 14, "S${sc + 1}", sceneIdx == sc || liveScn == sc, Cart.GOLD)
            }
            rp.drawBtn(px, vp, m.id, 2, x + 142, y + 16, 48, 14, scLbl, true, Cart.lane(6))
            rp.drawBtn(px, vp, m.id, 3, x + 193, y + 16, 32, 14, "L:$len", true, Cart.lane(4))
            rp.drawBtn(px, vp, m.id, 4, x + 228, y + 16, 36, 14, "ROLL", false, Cart.ERROR)
            px.textRight("STP:${curStep + 1}", x + w - 6, y + 20, Cart.GOLD)

            // 4×8 Probability Matrix (4 rows × 25px = 100px: y+33 .. y+133)
            for (l in 0 until 4) {
                val ry = y + 33 + l * 25
                val muted = (muteMask and (1 shl l)) != 0
                val gateHi = (gateMask and (1 shl l)) != 0
                rp.drawBtn(px, vp, m.id, 20 + l, x + 6, ry + 3, 24, 19, if (muted) "M${l + 1}" else "L${l + 1}", !muted, if (gateHi) Cart.WHITE else laneCols[l])
                for (s in 0 until 8) {
                    val bx = x + 34 + s * 34
                    val active = (s == curStep)
                    val inLen = (s < len)
                    val col = if (muted || !inLen) Cart.SLATE else if (active && gateHi) Cart.WHITE else laneCols[l]
                    drawVertBar(rp, px, vp, m.id, 16 + l * 8 + s, "", bx, ry + 1, 32, 23, col, active && inLen, showLabel = false)
                }
            }

            // 9 Studio Dials: BPM + R1..R4 + G1..G4 (centered at x+20 + i*34)
            val dy = y + 154
            rp.drawDial(px, vp, m.id, 0, "BPM", x + 20, dy, 6, Cart.GOLD, nowMs)
            for (l in 0 until 4) {
                rp.drawDial(px, vp, m.id, 6 + l,  "R${l + 1}", x + 20 + (1 + l) * 34, dy, 6, laneCols[l], nowMs)
            }
            for (l in 0 until 4) {
                rp.drawDial(px, vp, m.id, 10 + l, "G${l + 1}", x + 20 + (5 + l) * 34, dy, 6, Cart.lane(6), nowMs)
            }

            // Bottom Jack Bay: 4 IN left + 8 OUT right
            val jy = y + h - 30
            rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 17,  jy, Cart.lane(4))
            rp.drawJack(px, vp, m.id, 1, false, "RST", x + 41,  jy, Cart.lane(4))
            rp.drawJack(px, vp, m.id, 2, false, "SCN", x + 65,  jy, Cart.GOLD)
            rp.drawJack(px, vp, m.id, 3, false, "PRB", x + 89,  jy, Cart.ERROR)
            px.rect(x + 105, jy - 12, 1, 24, Cart.SLATE)
            rp.drawJack(px, vp, m.id, 0, true,  "G1",  x + 121, jy, laneCols[0])
            rp.drawJack(px, vp, m.id, 1, true,  "G2",  x + 145, jy, laneCols[1])
            rp.drawJack(px, vp, m.id, 2, true,  "G3",  x + 169, jy, laneCols[2])
            rp.drawJack(px, vp, m.id, 3, true,  "G4",  x + 193, jy, laneCols[3])
            rp.drawJack(px, vp, m.id, 4, true,  "C1",  x + 221, jy, laneCols[0])
            rp.drawJack(px, vp, m.id, 5, true,  "C2",  x + 245, jy, laneCols[1])
            rp.drawJack(px, vp, m.id, 6, true,  "C3",  x + 269, jy, laneCols[2])
            rp.drawJack(px, vp, m.id, 7, true,  "C4",  x + 293, jy, laneCols[3])
            return
        }

        // Compact Mode (180 px): Top strip + Lane tabs + 8 Probability Bars + 3 Dials + 4 IN / 8 OUT
        rp.drawBtn(px, vp, m.id, 0, x + 6,   y + 16, 28, 14, if (runOn) "RUN" else "STP", runOn, Cart.lane(4))
        rp.drawBtn(px, vp, m.id, 1, x + 36,  y + 16, 24, 14, "S${sceneIdx + 1}", true, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 2, x + 62,  y + 16, 46, 14, scLbl, true, Cart.lane(6))
        rp.drawBtn(px, vp, m.id, 3, x + 110, y + 16, 28, 14, "L:$len", true, Cart.lane(4))
        rp.drawBtn(px, vp, m.id, 4, x + 140, y + 16, 34, 14, "ROLL", false, Cart.ERROR)

        // Lane tabs L1..L4 (sub 30..33) + Mute toggle for active lane (sub 20+editLane)
        for (l in 0 until 4) {
            val muted = (muteMask and (1 shl l)) != 0
            val gateHi = (gateMask and (1 shl l)) != 0
            val lbl = if (muted) "·${l + 1}" else if (gateHi) "●${l + 1}" else "L${l + 1}"
            rp.drawBtn(px, vp, m.id, 30 + l, x + 6 + l * 33, y + 33, 31, 14, lbl, editLane == l, if (muted) Cart.SLATE else laneCols[l])
        }
        val selMuted = (muteMask and (1 shl editLane)) != 0
        rp.drawBtn(px, vp, m.id, 20 + editLane, x + 140, y + 33, 34, 14, if (selMuted) "MUTE" else "ON", !selMuted, if (selMuted) Cart.ERROR else laneCols[editLane])

        // 8 vertical probability bars for editLane
        val gateSel = (gateMask and (1 shl editLane)) != 0
        for (s in 0 until 8) {
            val bx = x + 6 + s * 21
            val active = (s == curStep)
            val inLen = (s < len)
            val col = if (selMuted || !inLen) Cart.SLATE else if (active && gateSel) Cart.WHITE else laneCols[editLane]
            drawVertBar(rp, px, vp, m.id, 16 + editLane * 8 + s, "${s + 1}", bx, y + 51, 20, 48, col, active && inLen)
        }

        // 3 Dials: BPM, Ratchet(lane), Glide(lane)
        val xs3 = col3(x, w)
        rp.drawDial(px, vp, m.id, 0,             "BPM", xs3[0], y + 122, 6, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 6 + editLane,  "RTC", xs3[1], y + 122, 6, laneCols[editLane], nowMs)
        rp.drawDial(px, vp, m.id, 10 + editLane, "GLD", xs3[2], y + 122, 6, Cart.lane(6), nowMs)

        // Jacks: Row 1 = 4 IN, Row 2 = 8 OUT (21 px pitch across 180 px)
        val xs4 = col4(x, w)
        val jy1 = y + h - 56; val jy2 = y + h - 24
        rp.drawJack(px, vp, m.id, 0, false, "CLK", xs4[0], jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 1, false, "RST", xs4[1], jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, false, "SCN", xs4[2], jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "PRB", xs4[3], jy1, Cart.ERROR)

        val outLbls = arrayOf("G1", "G2", "G3", "G4", "C1", "C2", "C3", "C4")
        for (i in 0 until 8) {
            rp.drawJack(px, vp, m.id, i, true, outLbls[i], x + 17 + i * 21, jy2, laneCols[i % 4])
        }
    }

    // ---- 110. OTA·2 — Dual 12/24 dB Vintage OTA Filter + Linked HPF ----
    private fun drawVcfOta2(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val doc = rp.session.doc
        val cut    = doc.param(m.id, 0).coerceIn(0f, 1f)
        val res    = doc.param(m.id, 1).coerceIn(0f, 1f)
        val hpf    = doc.param(m.id, 2).coerceIn(0f, 1f)
        val slope12 = doc.param(m.id, 3) >= 0.5f
        val route  = doc.param(m.id, 4).roundToInt().coerceIn(0, 2)
        val spread = if (route == 1) doc.param(m.id, 8).coerceIn(0f, 1f) * 0.16f else 0f

        // Live OTA frequency response plot (combined 6 dB pre-HPF + 12/24 dB resonant LP)
        val gx = x + 6; val gy = y + 16; val gw = w - 12; val gh = 32
        px.frame(gx, gy, gw, gh, Cart.INK, Cart.SLATE)
        val slopeMul = if (slope12) 1.5f else 3.2f
        val channels = if (route == 1) 2 else 1
        for (ch in 0 until channels) {
            val cPos = (cut + if (route == 1) (if (ch == 0) -spread else spread) else 0f).coerceIn(0.05f, 0.95f)
            val col = if (ch == 0) Cart.lane(2) else Cart.GOLD
            var prevY = -1
            for (i in 0 until (gw - 4) step 2) {
                val f = i.toFloat() / (gw - 4).toFloat()
                val hpAtt = if (hpf < 0.015f || f >= hpf) 1f else (f / hpf).coerceIn(0.15f, 1f)
                val lpAtt = if (f <= cPos) 1f else (1f - ((f - cPos) * slopeMul)).coerceIn(0.05f, 1f)
                val dist = abs(f - cPos)
                val peak = if (dist < 0.10f) res * 0.55f * (1f - dist / 0.10f) else 0f
                val mag = (hpAtt * lpAtt + peak).coerceIn(0.05f, 1.35f)
                val py = gy + gh - 3 - ((mag / 1.35f) * (gh - 6)).roundToInt()
                if (prevY >= 0) px.line(gx + 2 + i - 2, prevY, gx + 2 + i, py, col)
                prevY = py
            }
        }

        // Mode toggles: 24dB/12dB + STEREO/DUAL/SERIES
        val routeLbl = arrayOf("STEREO", "DUAL SPRD", "SERIES")[route]
        rp.drawBtn(px, vp, m.id, 0, x + 6,  y + 52, 54, 14, if (slope12) "12 dB" else "24 dB", true, Cart.lane(2))
        rp.drawBtn(px, vp, m.id, 1, x + 63, y + 52, 77, 14, routeLbl, true, Cart.GOLD)

        // Hero dials: CUT, RES, HPF
        val xs3 = col3(x, w)
        rp.drawDial(px, vp, m.id, 0, "CUT", xs3[0], y + 90, 9, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 1, "RES", xs3[1], y + 90, 9, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "HPF", xs3[2], y + 90, 8, Cart.lane(6), nowMs)

        // Secondary dials: CV, KEY, DRV, SPD
        val xs4 = col4(x, w)
        rp.drawDial(px, vp, m.id, 5, "CV",  xs4[0], y + 132, 6, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 6, "KEY", xs4[1], y + 132, 6, Cart.lane(1), nowMs)
        rp.drawDial(px, vp, m.id, 7, "DRV", xs4[2], y + 132, 6, Cart.ERROR, nowMs)
        rp.drawDial(px, vp, m.id, 8, "SPD", xs4[3], y + 132, 6, Cart.GOLD, nowMs)

        // Jacks: 6 IN + 2 OUT
        val xs6 = col6(x, w)
        val jy1 = y + h - 56; val jy2 = y + h - 24
        rp.drawJack(px, vp, m.id, 0, false, "L",   xs6[0], jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 1, false, "R",   xs6[1], jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "CUT", xs6[2], jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "RES", xs6[3], jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 4, false, "HPF", xs6[4], jy1, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 5, false, "V/O", xs6[5], jy1, Cart.lane(1))

        rp.drawJack(px, vp, m.id, 0, true, "OUT L", x + 46, jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 1, true, "OUT R", x + 100, jy2, Cart.lane(2))
    }

    // ---- 111. CP3·3 — Overdriving 3-Ch Vintage Analog Mixer ----
    private fun drawModCp3(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val doc = rp.session.doc
        val clipMode = doc.param(m.id, 6).roundToInt().coerceIn(0, 2)
        val sat = rp.session.telemetry.auxVal(m.id, 0).coerceIn(0f, 1f)
        val clipLbl = arrayOf("ASYM CP3", "TUBE SOFT", "HARD CLIP")[clipMode]

        // Warm segmented transistor saturation meter
        val gx = x + 6; val gy = y + 16; val gw = w - 12; val gh = 22
        px.frame(gx, gy, gw, gh, Cart.INK, Cart.SLATE)
        px.text("SAT", gx + 4, gy + 7, Cart.FOG)
        val segs = 10
        val segX0 = gx + 26
        val segW = ((gw - 30) / segs).coerceAtLeast(5)
        val lit = (sat * segs).roundToInt().coerceIn(0, segs)
        for (i in 0 until segs) {
            val col = when {
                i >= lit -> Cart.DEEP
                i >= 7 -> Cart.ERROR
                i >= 4 -> Cart.GOLD
                else -> Cart.lane(4)
            }
            px.rect(segX0 + i * segW, gy + 5, segW - 2, 12, col)
        }

        // Clip circuit selector
        rp.drawBtn(px, vp, m.id, 0, x + 6, y + 42, w - 12, 15, clipLbl, true, if (clipMode == 0) Cart.ERROR else Cart.GOLD)

        // Row 1 Dials: CH 1..3
        val xs3 = col3(x, w)
        rp.drawDial(px, vp, m.id, 0, "CH1", xs3[0], y + 82,  8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 1, "CH2", xs3[1], y + 82,  8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "CH3", xs3[2], y + 82,  8, Cart.GOLD, nowMs)

        // Row 2 Dials: DRV, FEED, TONE
        rp.drawDial(px, vp, m.id, 3, "DRV", xs3[0], y + 124, 8, Cart.ERROR, nowMs)
        rp.drawDial(px, vp, m.id, 4, "FED", xs3[1], y + 124, 8, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 5, "TON", xs3[2], y + 124, 8, Cart.lane(2), nowMs)

        // Jacks: 4 IN + 2 OUT (+OUT / -OUT)
        val xs4 = col4(x, w)
        val jy1 = y + h - 56; val jy2 = y + h - 24
        rp.drawJack(px, vp, m.id, 0, false, "I1",  xs4[0], jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, false, "I2",  xs4[1], jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, false, "I3",  xs4[2], jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "DRV", xs4[3], jy1, Cart.ERROR)

        rp.drawJack(px, vp, m.id, 0, true, "+OUT", x + 38, jy2, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 1, true, "-OUT", x + 88, jy2, Cart.lane(6))
    }

    // ---- 112. RING·2 — Screaming Dual Ring-Mod VCO ----
    private fun drawOscRing2(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val doc = rp.session.doc
        val w1   = doc.param(m.id, 1).roundToInt().coerceIn(0, 3)
        val w2   = doc.param(m.id, 4).roundToInt().coerceIn(0, 3)
        val oct2 = doc.param(m.id, 5).roundToInt().coerceIn(0, 3)
        val xor  = doc.param(m.id, 6) >= 0.5f
        val sync = doc.param(m.id, 9) >= 0.5f

        val w1Lbl = arrayOf("TRI", "SAW", "PW", "NOS")[w1]
        val w2Lbl = arrayOf("SAW", "SQR", "NRW", "RNG")[w2]
        val octLbl = arrayOf("-1", "0", "+1", "+2")[oct2]

        // Top twin-oscillator + Ring-Mod diagram banner
        val gx = x + 6; val gy = y + 16; val gw = w - 12; val gh = 20
        px.frame(gx, gy, gw, gh, Cart.INK, Cart.SLATE)
        px.text("O1:$w1Lbl", gx + 5, gy + 6, Cart.lane(1))
        px.textCenter(if (xor) "⊕ XOR" else "× 4Q", gx + gw / 2, gy + 6, if (xor) Cart.ERROR else Cart.GOLD)
        px.textRight("O2:$w2Lbl", gx + gw - 5, gy + 6, Cart.lane(2))

        // 4 top mode pills: W1, W2, OCT, RING
        rp.drawBtn(px, vp, m.id, 0, x + 6,   y + 40, 33, 14, w1Lbl, true, Cart.lane(1))
        rp.drawBtn(px, vp, m.id, 1, x + 42,  y + 40, 33, 14, w2Lbl, true, Cart.lane(2))
        rp.drawBtn(px, vp, m.id, 2, x + 78,  y + 40, 30, 14, "O:$octLbl", true, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 3, x + 111, y + 40, 35, 14, if (xor) "XOR" else "4Q", xor, Cart.ERROR)

        // Row 1 Dials: TUNE 1, TUNE 2, BAL
        val xs3 = col3(x, w)
        rp.drawDial(px, vp, m.id, 0, "TN1", xs3[0], y + 80, 8, Cart.lane(1), nowMs)
        rp.drawDial(px, vp, m.id, 3, "TN2", xs3[1], y + 80, 8, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 8, "BAL", xs3[2], y + 80, 8, Cart.GOLD, nowMs)

        // Row 2: PW1 dial, XMOD dial, SYNC toggle
        rp.drawDial(px, vp, m.id, 2, "PW1", xs3[0], y + 122, 7, Cart.lane(1), nowMs)
        rp.drawDial(px, vp, m.id, 7, "XMD", xs3[1], y + 122, 7, Cart.ERROR, nowMs)
        rp.drawBtn(px, vp, m.id, 4, x + 104, y + 114, 42, 16, if (sync) "SYN:ON" else "SYNC", sync, Cart.GOLD)

        // Jacks: 6 IN + 4 OUT
        val xs6 = col6(x, w)
        val xs4 = col4(x, w)
        val jy1 = y + h - 56; val jy2 = y + h - 24
        rp.drawJack(px, vp, m.id, 0, false, "V1",  xs6[0], jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "V2",  xs6[1], jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "FM",  xs6[2], jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "PW",  xs6[3], jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 4, false, "RNG", xs6[4], jy1, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 5, false, "SYN", xs6[5], jy1, Cart.GOLD)

        rp.drawJack(px, vp, m.id, 0, true, "MIX", xs4[0], jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true, "RNG", xs4[1], jy2, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 2, true, "O1",  xs4[2], jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 3, true, "O2",  xs4[3], jy2, Cart.lane(2))
    }

    private fun col3(x: Int, w: Int): IntArray {
        val m = 24; val span = (w - m * 2).coerceAtLeast(40)
        return intArrayOf(x + m, x + m + span / 2, x + w - m)
    }
    private fun col4(x: Int, w: Int): IntArray {
        val m = 21; val span = (w - m * 2).coerceAtLeast(60)
        return intArrayOf(x + m, x + m + span / 3, x + m + (span * 2) / 3, x + w - m)
    }
    private fun col5(x: Int, w: Int): IntArray {
        val m = 18; val span = (w - m * 2).coerceAtLeast(64)
        return intArrayOf(x + m, x + m + span / 4, x + m + span / 2, x + m + (span * 3) / 4, x + w - m)
    }
    private fun col6(x: Int, w: Int): IntArray {
        val m = 15; val span = (w - m * 2).coerceAtLeast(70)
        return IntArray(6) { i -> x + m + (span * i) / 5 }
    }
}
