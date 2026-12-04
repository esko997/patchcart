package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.Px
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Bespoke Cartridge pixel-art faceplates for all 11 Wave 6 modules (fixed 3U height = 228 px):
 * - Sequencers & Groove Clocks: DUAL·8, GRID·8, CART·4, TURG·1, POLY·6, MARK·1, SWNG·4
 * - Compositional Harmony: PROG·4, CHRD·3
 * - Modulation: QUAD·L, CURV·8
 */
internal object ModulePaintersV6 {

    fun drawBody(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        when (m.kind) {
            ModuleKind.SEQ_DUAL8 -> drawSeqDual8(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.SEQ_GRID8 -> drawSeqGrid8(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.SEQ_CART4 -> drawSeqCart4(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.SEQ_TURG1 -> drawSeqTurg1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.CLK_POLY6 -> drawClkPoly6(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.CV_PROG4  -> drawCvProg4(rp, px, vp, m, x, y, w, h)
            ModuleKind.CV_CHRD3  -> drawCvChrd3(rp, px, vp, m, x, y, w, h)
            ModuleKind.SEQ_MARK1 -> drawSeqMark1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.CLK_SWNG4 -> drawClkSwng4(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.MOD_QUADL -> drawModQuadL(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.MOD_CURV8 -> drawModCurv8(rp, px, vp, m, x, y, w, h, nowMs)
            else -> ModulePaintersV7.drawBody(rp, px, vp, m, x, y, w, h, nowMs)
        }
    }

    // ---- 65. LANE·8 (SEQ_DUAL8) — 8-Step Dual Lane Sequencer (A-155 / A-155-2 + A-154) ----
    private fun drawToggle3Way(
        rp: RackPainter, px: Px, vp: RackViewport,
        modId: Int, subIdx: Int, x: Int, y: Int, w: Int, h: Int,
        state: Int, active: Boolean,
    ) {
        val tid = TargetId.pack(TargetId.KIND_BTN, modId, subIdx)
        val foc = rp.isFocused(vp, tid)
        val col = when (state) {
            1 -> Cart.lane(2) // UP: TRIG 1
            2 -> Cart.GOLD    // DN: TRIG 2
            else -> Cart.FOG  // MID: OFF / SKIP
        }
        px.frame(x, y, w, h, Cart.INK, if (foc) Cart.GOLD else if (state > 0 && active) col else Cart.SLATE)
        // Authentic vertical 3-position chrome hardware toggle slot + knob
        val slotX = x + 3
        val slotW = 5
        val slotY = y + 3
        val slotH = (h - 6).coerceAtLeast(9)
        px.rect(slotX, slotY, slotW, slotH, Cart.DEEP)
        val knobY = when (state) {
            1 -> slotY               // UP = TRIG 1
            2 -> slotY + slotH - 4   // DOWN = TRIG 2
            else -> slotY + (slotH - 4) / 2 // CENTER = OFF
        }
        px.rect(slotX - 1, knobY, slotW + 2, 4, if (state > 0 && active) col else Cart.BONE)
        val lbl = when (state) { 1 -> "1"; 2 -> "2"; else -> "-" }
        px.text(lbl, x + 11, y + (h - 7) / 2, if (state > 0 && active) col else Cart.FOG)
        if (foc) px.corners(x - 1, y - 1, w + 2, h + 2, Cart.GOLD)
        if (!rp.isLayoutOnly) vp.hits.add(tid, TargetId.KIND_BTN, x, y, w, h)
    }

    private fun drawSeqDual8(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val doc = rp.session.doc
        val acc = Cart.lane(3)
        val running = doc.param(m.id, 1) >= 0.5f
        val last  = doc.param(m.id, 2).roundToInt().coerceIn(1, 8)
        val dir   = doc.param(m.id, 3).roundToInt().coerceIn(0, 4)
        val first = doc.param(m.id, 29).roundToInt().coerceIn(1, 8)
        val rngA  = doc.param(m.id, 30).roundToInt().coerceIn(0, 3)
        val skp   = doc.param(m.id, 32) >= 0.5f
        val dirNames = arrayOf("FWD", "REV", "PND", "RND", "CV")
        val rngNames = arrayOf("1V", "2V", "4V", "QNT")
        val curStep = rp.session.telemetry.auxVal(m.id, 0).roundToInt().coerceIn(0, 7)
        val curStepB = rp.session.telemetry.auxVal(m.id, 1).roundToInt().coerceIn(0, 7)
        val lo = minOf(first, last) - 1
        val hi = maxOf(first, last) - 1

        if (m.isWideActive()) {
            // Studio Wide Mode (352 px): Full A-155 + A-154 Hardware Deck with Independent Row A & Row B Playheads!
            val indepB  = doc.param(m.id, 35) >= 0.5f
            val runB    = doc.param(m.id, 36) >= 0.5f
            val firstB  = doc.param(m.id, 37).roundToInt().coerceIn(1, 8)
            val lastB   = doc.param(m.id, 38).roundToInt().coerceIn(1, 8)
            val dirB    = doc.param(m.id, 39).roundToInt().coerceIn(0, 4)
            val rngB    = doc.param(m.id, 40).roundToInt().coerceIn(0, 3)
            val rngBNames = arrayOf("1V", "2V", "5V", "QNT")
            val loB = if (indepB) minOf(firstB, lastB) - 1 else lo
            val hiB = if (indepB) maxOf(firstB, lastB) - 1 else hi
            val playB = if (indepB) curStepB else curStep

            // Row A controller strip (y + 15)
            rp.drawBtn(px, vp, m.id, 0, x + 6,   y + 15, 36, 12, if (running) "A:RUN" else "A:STP", running, Cart.lane(1))
            rp.drawBtn(px, vp, m.id, 6, x + 44,  y + 15, 20, 12, "ST", false, Cart.BONE)
            rp.drawBtn(px, vp, m.id, 7, x + 66,  y + 15, 20, 12, "RS", false, Cart.ERROR)
            rp.drawBtn(px, vp, m.id, 3, x + 88,  y + 15, 24, 12, "F$first", true, Cart.GOLD)
            rp.drawBtn(px, vp, m.id, 1, x + 114, y + 15, 24, 12, "L$last",  true, Cart.GOLD)
            rp.drawBtn(px, vp, m.id, 2, x + 140, y + 15, 28, 12, dirNames[dir], true, Cart.lane(6))
            rp.drawBtn(px, vp, m.id, 4, x + 170, y + 15, 26, 12, rngNames[rngA], true, Cart.lane(1))
            rp.drawBtn(px, vp, m.id, 5, x + 198, y + 15, 24, 12, "SKP", skp, Cart.lane(2))

            // Row B independent controller strip (y + 29)
            rp.drawBtn(px, vp, m.id, 20, x + 6,   y + 29, 36, 12, if (indepB) "INDEP" else "LINK", indepB, Cart.lane(5))
            rp.drawBtn(px, vp, m.id, 21, x + 44,  y + 29, 36, 12, if (runB) "B:RUN" else "B:STP", indepB && runB, Cart.lane(5))
            rp.drawBtn(px, vp, m.id, 22, x + 82,  y + 29, 18, 12, "ST", indepB, Cart.BONE)
            rp.drawBtn(px, vp, m.id, 23, x + 102, y + 29, 18, 12, "RS", indepB, Cart.ERROR)
            rp.drawBtn(px, vp, m.id, 24, x + 122, y + 29, 22, 12, "F$firstB", indepB, Cart.lane(5))
            rp.drawBtn(px, vp, m.id, 25, x + 146, y + 29, 22, 12, "L$lastB",  indepB, Cart.lane(5))
            rp.drawBtn(px, vp, m.id, 26, x + 170, y + 29, 26, 12, dirNames[dirB], indepB, Cart.lane(6))
            rp.drawBtn(px, vp, m.id, 27, x + 198, y + 29, 24, 12, rngBNames[rngB], indepB, Cart.lane(5))

            // 5 right-hand timing/glide dials (Row A: BPM/GLD/GTW; Row B: BPB/GLB)
            rp.drawDial(px, vp, m.id, 0,  "BPA", x + 238, y + 26, 5, Cart.lane(1), nowMs)
            rp.drawDial(px, vp, m.id, 4,  "GLA", x + 262, y + 26, 5, Cart.lane(1), nowMs)
            rp.drawDial(px, vp, m.id, 31, "GTW", x + 286, y + 26, 5, Cart.GOLD, nowMs)
            rp.drawDial(px, vp, m.id, 42, "BPB", x + 312, y + 26, 5, if (indepB) Cart.lane(5) else Cart.SLATE, nowMs)
            rp.drawDial(px, vp, m.id, 41, "GLB", x + 336, y + 26, 5, if (indepB) Cart.lane(5) else Cart.SLATE, nowMs)

            val colW = 41
            val startX = x + (w - colW * 8) / 2 // x + 12 .. x + 340
            for (i in 0 until 8) {
                val colX = startX + i * colW
                val cx = colX + colW / 2
                val activeA = i in lo..hi
                val activeB = i in loB..hiB
                val playingA = i == curStep
                val playingB = i == playB
                val borderCol = when {
                    playingA && playingB -> Cart.GOLD
                    playingA -> Cart.GOLD
                    playingB -> Cart.lane(5)
                    activeA || activeB -> Cart.SLATE
                    else -> Cart.BAND
                }
                px.frame(colX + 1, y + 48, colW - 2, 120, Cart.INK, borderCol)
                // Dual LED lamps (left = Row A gold, right = Row B pink) + step number
                px.disc(colX + 9, y + 56, 3, if (playingA) Cart.GOLD else if (activeA) Cart.DEEP else Cart.INK)
                if (playingA) px.rect(colX + 8, y + 55, 2, 2, Cart.WHITE)
                px.textCenter("${i + 1}", cx, y + 53, if (playingA || playingB) Cart.WHITE else Cart.FOG)
                px.disc(colX + colW - 9, y + 56, 3, if (playingB) Cart.lane(5) else if (activeB) Cart.DEEP else Cart.INK)
                if (playingB) px.rect(colX + colW - 10, y + 55, 2, 2, Cart.WHITE)

                // Row A & Row B real rotary knobs!
                rp.drawDial(px, vp, m.id, 5 + i,  "A${i + 1}", cx, y + 78,  7, if (activeA) Cart.lane(1) else Cart.SLATE, nowMs)
                rp.drawDial(px, vp, m.id, 13 + i, "B${i + 1}", cx, y + 114, 7, if (activeB) Cart.lane(5) else Cart.SLATE, nowMs)

                // 3-Way Hardware Toggle Switch (sub 10..17)
                val sw = doc.param(m.id, 21 + i).roundToInt().coerceIn(0, 2)
                drawToggle3Way(rp, px, vp, m.id, 10 + i, colX + 6, y + 144, colW - 12, 20, sw, activeA || activeB)
            }

            // Jack bay: 9 IN left (incl. CKB, RSB!) + 6 OUT right
            val jy = y + h - 30
            rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 15,  jy, acc)
            rp.drawJack(px, vp, m.id, 1, false, "RST", x + 35,  jy, Cart.FOG)
            rp.drawJack(px, vp, m.id, 2, false, "REV", x + 55,  jy, Cart.lane(6))
            rp.drawJack(px, vp, m.id, 3, false, "GLD", x + 75,  jy, Cart.lane(4))
            rp.drawJack(px, vp, m.id, 4, false, "ADR", x + 95,  jy, Cart.GOLD)
            rp.drawJack(px, vp, m.id, 5, false, "FST", x + 115, jy, Cart.BONE)
            rp.drawJack(px, vp, m.id, 6, false, "LST", x + 135, jy, Cart.BONE)
            rp.drawJack(px, vp, m.id, 7, false, "CKB", x + 155, jy, Cart.lane(5))
            rp.drawJack(px, vp, m.id, 8, false, "RSB", x + 175, jy, Cart.lane(5))
            px.rect(x + 188, jy - 12, 1, 24, Cart.SLATE)
            rp.drawJack(px, vp, m.id, 0, true,  "CVA", x + 202, jy, Cart.lane(1))
            rp.drawJack(px, vp, m.id, 1, true,  "CVB", x + 229, jy, Cart.lane(5))
            rp.drawJack(px, vp, m.id, 2, true,  "TR1", x + 256, jy, Cart.lane(2))
            rp.drawJack(px, vp, m.id, 3, true,  "TR2", x + 283, jy, Cart.GOLD)
            rp.drawJack(px, vp, m.id, 4, true,  "T12", x + 310, jy, Cart.WHITE)
            rp.drawJack(px, vp, m.id, 5, true,  "EOS", x + 337, jy, Cart.lane(4))
            return
        }

        // Compact Mode (198 px): A-155-2 Compact Controller + Dual Lane Bars + 3-Way Hardware Toggles!
        rp.drawBtn(px, vp, m.id, 0, x + 6,   y + 16, 28, 12, if (running) "RUN" else "STP", running, acc)
        rp.drawBtn(px, vp, m.id, 6, x + 36,  y + 16, 18, 12, "ST", false, Cart.BONE)
        rp.drawBtn(px, vp, m.id, 7, x + 56,  y + 16, 18, 12, "RS", false, Cart.ERROR)
        rp.drawBtn(px, vp, m.id, 3, x + 76,  y + 16, 22, 12, "F$first", true, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 1, x + 100, y + 16, 22, 12, "L$last",  true, Cart.GOLD)

        rp.drawBtn(px, vp, m.id, 2, x + 6,  y + 30, 36, 12, dirNames[dir], true, Cart.lane(6))
        rp.drawBtn(px, vp, m.id, 4, x + 44, y + 30, 36, 12, rngNames[rngA], true, Cart.lane(1))
        rp.drawBtn(px, vp, m.id, 5, x + 82, y + 30, 28, 12, "SKP", skp, Cart.lane(2))

        rp.drawDial(px, vp, m.id, 0,  "BPM", x + 136, y + 26, 5, acc, nowMs)
        rp.drawDial(px, vp, m.id, 4,  "GLD", x + 160, y + 26, 5, Cart.lane(1), nowMs)
        rp.drawDial(px, vp, m.id, 31, "GTW", x + 183, y + 26, 5, Cart.GOLD, nowMs)

        val colW = 21
        val colGap = 2
        val gridX = x + 8
        val rowAY = y + 52
        val rowAH = 28
        val rowBY = y + 83
        val rowBH = 28
        val swY = y + 114

        for (i in 0 until 8) {
            val sx = gridX + i * (colW + colGap)
            val active = i in lo..hi
            val playing = i == curStep

            // Step LED indicator bar above each column
            px.rect(sx + 4, y + 46, colW - 8, 4, if (playing) Cart.GOLD else if (active) Cart.SLATE else Cart.DEEP)
            if (playing) px.rect(sx + 7, y + 47, colW - 14, 2, Cart.WHITE)

            // Row A CV bar (KIND_SEQ_STEP, sub = 0..7)
            val tidA = TargetId.pack(TargetId.KIND_SEQ_STEP, m.id, i)
            val focA = rp.isFocused(vp, tidA)
            val valA = doc.param(m.id, 5 + i).coerceIn(0f, 1f)
            px.frame(sx, rowAY, colW, rowAH, if (playing) Cart.SLATE else Cart.INK, if (focA) Cart.GOLD else if (playing) Cart.WHITE else Cart.SLATE)
            val fillA = (valA * (rowAH - 4)).roundToInt().coerceAtLeast(2)
            px.rect(sx + 2, rowAY + rowAH - 2 - fillA, colW - 4, fillA, if (!active) Cart.DEEP else if (playing) Cart.GOLD else Cart.lane(1))
            if (focA) px.cursor(sx - 1, rowAY - 1, colW + 2, rowAH + 2, rp.session.heldAdjust)
            if (!rp.isLayoutOnly) vp.hits.add(tidA, TargetId.KIND_SEQ_STEP, sx, rowAY, colW, rowAH)

            // Row B Mod CV bar (KIND_SEQ_STEP, sub = 8..15)
            val tidB = TargetId.pack(TargetId.KIND_SEQ_STEP, m.id, 8 + i)
            val focB = rp.isFocused(vp, tidB)
            val valB = doc.param(m.id, 13 + i).coerceIn(0f, 1f)
            px.frame(sx, rowBY, colW, rowBH, if (playing) Cart.SLATE else Cart.INK, if (focB) Cart.GOLD else if (playing) Cart.WHITE else Cart.SLATE)
            val fillB = (valB * (rowBH - 4)).roundToInt().coerceAtLeast(2)
            px.rect(sx + 2, rowBY + rowBH - 2 - fillB, colW - 4, fillB, if (!active) Cart.DEEP else if (playing) Cart.GOLD else Cart.lane(5))
            if (focB) px.cursor(sx - 1, rowBY - 1, colW + 2, rowBH + 2, rp.session.heldAdjust)
            if (!rp.isLayoutOnly) vp.hits.add(tidB, TargetId.KIND_SEQ_STEP, sx, rowBY, colW, rowBH)

            // 3-Way Hardware Toggle Switch (0=OFF, 1=TR1, 2=TR2)
            val sw = doc.param(m.id, 21 + i).roundToInt().coerceIn(0, 2)
            drawToggle3Way(rp, px, vp, m.id, 10 + i, sx, swY, colW, 19, sw, active)
        }

        // 7 IN (top row) + 6 OUT (bottom row)
        val jy1 = y + h - 54; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 17,  jy1, acc)
        rp.drawJack(px, vp, m.id, 1, false, "RST", x + 44,  jy1, Cart.FOG)
        rp.drawJack(px, vp, m.id, 2, false, "REV", x + 71,  jy1, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 3, false, "GLD", x + 98,  jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 4, false, "ADR", x + 125, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 5, false, "FST", x + 152, jy1, Cart.BONE)
        rp.drawJack(px, vp, m.id, 6, false, "LST", x + 179, jy1, Cart.BONE)

        rp.drawJack(px, vp, m.id, 0, true,  "CVA", x + 21,  jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, true,  "CVB", x + 52,  jy2, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 2, true,  "TR1", x + 83,  jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 3, true,  "TR2", x + 114, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 4, true,  "T12", x + 145, jy2, Cart.WHITE)
        rp.drawJack(px, vp, m.id, 5, true,  "EOS", x + 176, jy2, Cart.lane(4))
    }

    // ---- 66. GRID·8 — 8-Channel x 16-Step Polyrhythmic Trigger Matrix ----
    private fun drawSeqGrid8(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(2)
        val running = rp.session.doc.param(m.id, 18) >= 0.5f
        val pageMode = rp.session.doc.param(m.id, 19).roundToInt().coerceIn(0, 2)
        val wide16 = pageMode == 2 && w >= 320
        val page = if (pageMode == 1) 1 else 0
        val muteMask = rp.session.doc.param(m.id, 8).roundToInt().coerceAtLeast(0)
        val curStep = rp.session.telemetry.auxVal(m.id, 0).roundToInt().coerceIn(0, 15)
        val packed03 = rp.session.telemetry.auxVal(m.id, 2).roundToInt()
        val packed47 = rp.session.telemetry.auxVal(m.id, 3).roundToInt()

        // Top controls + compact BPM dial (page button cycles 1-8 -> 9-16 -> ALL 16 WIDE!)
        val pageLbl = when (pageMode) { 0 -> "1-8"; 1 -> "9-16"; else -> "1-16" }
        rp.drawBtn(px, vp, m.id, 0, x + 6,   y + 16, 26, 12, if (running) "RUN" else "STP", running, acc)
        rp.drawBtn(px, vp, m.id, 1, x + 34,  y + 16, 32, 12, pageLbl, true, if (wide16) Cart.lane(0) else Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 2, x + 68,  y + 16, 26, 12, "ROT", false, Cart.lane(6))
        rp.drawBtn(px, vp, m.id, 3, x + 96,  y + 16, 28, 12, "FIL", false, Cart.lane(0))
        rp.drawBtn(px, vp, m.id, 4, x + 126, y + 16, 24, 12, "CLR", false, Cart.ERROR)
        if (wide16) {
            px.text("8×16 WIDE POLYMETER GRID", x + 158, y + 19, Cart.FOG)
        }
        rp.drawDial(px, vp, m.id, 17, "BPM", x + w - 22, y + 26, 7, acc, nowMs)

        // 8x8 (or 8x16 WIDE!) Neon Trigger Grid + Mute + Per-Channel Polymeter Length!
        val gx0 = x + 28
        val gy0 = y + 48
        val rowH = 13
        val cellW = 16
        val cellStep = 18
        val cols = if (wide16) 16 else 8
        if (wide16) {
            // Crisp beat-group vertical bar divider between steps 1-8 and 9-16
            px.rect(gx0 + 8 * cellStep + 1, gy0 - 2, 2, 8 * rowH + 2, Cart.GOLD)
        }
        for (ch in 0 until 8) {
            val ry = gy0 + ch * rowH
            val chCol = Cart.lane(ch)
            val muted = (muteMask and (1 shl ch)) != 0
            val pat = rp.session.doc.param(m.id, ch).roundToInt().coerceAtLeast(0)
            val chLen = rp.session.doc.param(m.id, 9 + ch).roundToInt().coerceIn(1, 16)

            // Left Mute button (sub = 20 + ch)
            rp.drawBtn(px, vp, m.id, 20 + ch, x + 6, ry, 18, 11, if (muted) "M" else "${ch + 1}", !muted, chCol)

            // 8 or 16 step pads (sub = 100 + ch * cols + col)
            val chActiveBit = if (ch < 4) (packed03 ushr (ch * 4)) and 0xF else (packed47 ushr ((ch - 4) * 4)) and 0xF
            for (col in 0 until cols) {
                val bitIdx = if (wide16) col else (page * 8 + col)
                val on = (pat and (1 shl bitIdx)) != 0
                val inLen = bitIdx < chLen
                val isPlayhead = chActiveBit == bitIdx
                val barGap = if (wide16 && col >= 8) 4 else 0
                val cx = gx0 + col * cellStep + barGap
                val tid = TargetId.pack(TargetId.KIND_BTN, m.id, 100 + ch * cols + col)
                val foc = rp.isFocused(vp, tid)
                val fill = when {
                    !inLen -> Cart.INK
                    on && isPlayhead -> Cart.WHITE
                    on -> if (muted) Cart.SLATE else chCol
                    isPlayhead -> Cart.SLATE
                    (col % 4) == 0 -> Cart.BAND
                    else -> Cart.DEEP
                }
                val edge = when {
                    foc -> Cart.GOLD
                    isPlayhead -> Cart.GOLD
                    on -> chCol
                    else -> Cart.SLATE
                }
                px.frame(cx, ry, cellW, 11, fill, edge)
                if (on && inLen && !isPlayhead && !muted) {
                    px.rect(cx + 3, ry + 3, cellW - 6, 5, Cart.mix(chCol, Cart.WHITE, 0.35f))
                }
                if (foc) px.cursor(cx - 1, ry - 1, cellW + 2, 13, false)
                if (!rp.isLayoutOnly) vp.hits.add(tid, TargetId.KIND_BTN, cx, ry, cellW, 11)
            }

            // Right Polymeter length pill (sub = 30 + ch)
            rp.drawBtn(px, vp, m.id, 30 + ch, x + w - 24, ry, 18, 11, "$chLen", chLen != 16, Cart.GOLD)
        }

        // Jacks: 3 ins on left + 8 trigger outs on right
        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 20, jy1, acc)
        rp.drawJack(px, vp, m.id, 1, false, "RST", x + 46, jy1, Cart.FOG)
        rp.drawJack(px, vp, m.id, 2, false, "ROT", x + 72, jy1, Cart.lane(6))
        px.text("STP:${(curStep + 1).toString().padStart(2, '0')}/16", x + 10, jy2 - 3, Cart.GOLD)

        if (wide16) {
            for (i in 0 until 8) {
                rp.drawJack(px, vp, m.id, i, true, "T${i + 1}", x + 114 + i * 29, jy1 + 14, Cart.lane(i))
            }
        } else {
            for (i in 0 until 4) {
                rp.drawJack(px, vp, m.id, i,     true, "T${i + 1}", x + 106 + i * 24, jy1, Cart.lane(i))
                rp.drawJack(px, vp, m.id, i + 4, true, "T${i + 5}", x + 106 + i * 24, jy2, Cart.lane(i + 4))
            }
        }
    }

    // ---- 67. CART·4 — 4x4 Cartesian X/Y Matrix Sequencer ----
    private fun drawSeqCart4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(6)
        val mode = rp.session.doc.param(m.id, 16).roundToInt().coerceIn(0, 3)
        val scale = rp.session.doc.param(m.id, 17).roundToInt().coerceIn(0, ParamFormat.WAVE6_SCALES.lastIndex)
        val modeNames = arrayOf("WRAP", "SNAKE", "PING", "RND")
        val curX = rp.session.telemetry.auxVal(m.id, 0).roundToInt().coerceIn(0, 3)
        val curY = rp.session.telemetry.auxVal(m.id, 1).roundToInt().coerceIn(0, 3)

        rp.drawBtn(px, vp, m.id, 0, x + 6,      y + 16, 62, 12, "MD:${modeNames[mode]}", true, acc)
        rp.drawBtn(px, vp, m.id, 1, x + 72,     y + 16, 68, 12, "SC:${ParamFormat.WAVE6_SCALES[scale]}", true, Cart.GOLD)

        // 4x4 Cartesian Note Matrix (sub = 10 + cellIdx)
        val gx0 = x + 6
        val gy0 = y + 34
        val cw = 24
        val ch = 22
        val gap = 2
        val notes = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        for (cy in 0 until 4) {
            for (cx in 0 until 4) {
                val cellIdx = cy * 4 + cx
                val semi = rp.session.doc.param(m.id, cellIdx).roundToInt().coerceIn(0, 24)
                val active = (cx == curX && cy == curY)
                val noteTxt = "${notes[semi % 12]}${4 + semi / 12}"
                val px0 = gx0 + cx * (cw + gap)
                val py0 = gy0 + cy * (ch + gap)
                rp.drawBtn(px, vp, m.id, 10 + cellIdx, px0, py0, cw, ch, noteTxt, active, if (active) Cart.GOLD else acc)
            }
        }

        // Right column: GLIDE dial + RND grid button
        rp.drawDial(px, vp, m.id, 18, "GLD", x + w - 19, y + 60, 8, Cart.lane(1), nowMs)
        rp.drawBtn(px, vp, m.id, 2, x + w - 32, y + 104, 26, 16, "RND", false, Cart.lane(2))

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "XCK", x + 20,  jy1, acc)
        rp.drawJack(px, vp, m.id, 1, false, "YCK", x + 55,  jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, false, "RST", x + 90,  jy1, Cart.FOG)
        rp.drawJack(px, vp, m.id, 3, false, "RND", x + 125, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 0, true,  "V/O", x + 32,  jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, true,  "GAT", x + 73,  jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, true,  "XY",  x + 114, jy2, acc)
    }

    // ---- 68. TURG·1 — Probabilistic Looping Melody Machine ----
    private fun drawSeqTurg1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(4)
        val regBits = rp.session.telemetry.auxVal(m.id, 0).roundToInt() and 0xFF
        val lenIdx = rp.session.doc.param(m.id, 1).roundToInt().coerceIn(0, 6)
        val scIdx = rp.session.doc.param(m.id, 3).roundToInt().coerceIn(0, ParamFormat.WAVE6_SCALES.lastIndex)

        // 8-LED Shift Register Display
        val bx = x + 7; val by = y + 16; val bw = w - 14; val bh = 16
        px.frame(bx, by, bw, bh, Cart.INK, Cart.SLATE)
        for (bit in 0 until 8) {
            val on = (regBits and (1 shl (7 - bit))) != 0
            val lx = bx + 5 + bit * 12
            px.rect(lx, by + 4, 8, 8, if (on) Cart.GOLD else Cart.DEEP)
            if (on) px.rect(lx + 2, by + 6, 4, 4, Cart.WHITE)
        }

        rp.drawBtn(px, vp, m.id, 0, x + 7,  y + 36, 46, 12, "LN:${ParamFormat.TURG_LENS[lenIdx]}", true, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 1, x + 57, y + 36, 54, 12, ParamFormat.WAVE6_SCALES[scIdx], true, acc)

        // Hero LOCK dial with INV / RND / LCK legend
        rp.drawDial(px, vp, m.id, 0, "LOCK", x + w / 2, y + 74, 13, Cart.GOLD, nowMs)
        px.text("INV", x + 10, y + 70, Cart.lane(6))
        px.textRight("LCK", x + w - 10, y + 70, acc)

        rp.drawDial(px, vp, m.id, 2, "RNG",  x + 30,     y + 122, 8, Cart.lane(1), nowMs)
        rp.drawDial(px, vp, m.id, 4, "DENS", x + w - 30, y + 122, 8, Cart.lane(2), nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 17,  jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "RST", x + 45,  jy1, Cart.FOG)
        rp.drawJack(px, vp, m.id, 2, false, "LCK", x + 73,  jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "LEN", x + 101, jy1, acc)
        rp.drawJack(px, vp, m.id, 0, true,  "V/O", x + 27,  jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, true,  "GAT", x + 59,  jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, true,  "PLS", x + 91,  jy2, acc)
    }

    // ---- 69. POLY·6 — 6-Channel Polyphonic Tempo & Phase Matrix ----
    private fun drawClkPoly6(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(3)
        val running = rp.session.doc.param(m.id, 1) >= 0.5f
        val modMode = rp.session.doc.param(m.id, 3).roundToInt().coerceIn(0, 4)
        val rotShift = rp.session.telemetry.auxVal(m.id, 0).roundToInt()

        rp.drawBtn(px, vp, m.id, 0, x + 6,  y + 16, 36, 12, if (running) "RUN" else "STP", running, acc)
        rp.drawBtn(px, vp, m.id, 1, x + 45, y + 16, 74, 12, "MOD:${ParamFormat.POLY6_MODS[modMode]}", modMode > 0, Cart.GOLD)
        px.text("R+$rotShift", x + 123, y + 18, if (rotShift > 0) Cart.GOLD else Cart.FOG)

        rp.drawDial(px, vp, m.id, 0, "BPM", x + 36,     y + 44, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 2, "PHS", x + w - 36, y + 44, 8, Cart.lane(6), nowMs)

        // 6 Channels in 2x3 matrix: Ratio button (sub=10+ch) + Live Mute toggle (sub=20+ch)
        for (ch in 0 until 6) {
            val col = ch % 2
            val row = ch / 2
            val cx = x + 6 + col * 70
            val cy = y + 74 + row * 24
            val rIdx = rp.session.doc.param(m.id, 4 + ch).roundToInt().coerceIn(0, 12)
            val muted = rp.session.doc.param(m.id, 10 + ch) >= 0.5f
            val chCol = Cart.lane(ch)
            rp.drawBtn(px, vp, m.id, 10 + ch, cx,      cy, 44, 18, "${ch + 1}:${ParamFormat.POLY6_RATIOS[rIdx]}", !muted, chCol)
            rp.drawBtn(px, vp, m.id, 20 + ch, cx + 46, cy, 20, 18, if (muted) "M" else "●", !muted, if (muted) Cart.ERROR else chCol)
        }

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 22,  jy1, acc)
        rp.drawJack(px, vp, m.id, 1, false, "RST", x + 57,  jy1, Cart.FOG)
        rp.drawJack(px, vp, m.id, 2, false, "MOD", x + 92,  jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "PHS", x + 127, jy1, Cart.lane(6))
        for (ch in 0 until 6) {
            rp.drawJack(px, vp, m.id, ch, true, "${ch + 1}", x + 15 + ch * 24, jy2, Cart.lane(ch))
        }
    }

    // ---- 70. PROG·4 — 4-Bar Harmonic Chord Progression & Transposer ----
    private fun drawCvProg4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int) {
        val acc = Cart.lane(1)
        val divIdx = rp.session.doc.param(m.id, 0).roundToInt().coerceIn(0, 3)
        val divLbls = arrayOf("4 CLK/BAR", "8 CLK/BAR", "16 CLK/BAR", "32 CLK/BAR")
        val curBar = rp.session.telemetry.auxVal(m.id, 0).roundToInt().coerceIn(0, 3)
        val notes = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

        rp.drawBtn(px, vp, m.id, 0, x + 8, y + 16, w - 16, 13, "DIV: ${divLbls[divIdx]}", true, Cart.GOLD)

        // 4 Bar Chord Cards
        val cardW = 31
        val gap = 3
        val startX = x + 6
        val cardY = y + 34
        for (bar in 0 until 4) {
            val cx = startX + bar * (cardW + gap)
            val active = bar == curBar
            px.frame(cx, cardY, cardW, 108, if (active) Cart.SLATE else Cart.DEEP, if (active) Cart.GOLD else Cart.SLATE)
            px.textCenter("BAR${bar + 1}", cx + cardW / 2, cardY + 5, if (active) Cart.GOLD else Cart.FOG)
            px.rect(cx + 6, cardY + 16, cardW - 12, 3, if (active) Cart.GOLD else Cart.INK)

            val root = rp.session.doc.param(m.id, 2 + bar).roundToInt().coerceIn(0, 11)
            val qual = rp.session.doc.param(m.id, 6 + bar).roundToInt().coerceIn(0, 5)
            rp.drawBtn(px, vp, m.id, 10 + bar, cx + 2, cardY + 24, cardW - 4, 28, notes[root], active, Cart.GOLD)
            rp.drawBtn(px, vp, m.id, 20 + bar, cx + 2, cardY + 58, cardW - 4, 24, ParamFormat.PROG4_QUALS[qual], active, acc)
            px.textCenter("${notes[root]}${ParamFormat.PROG4_QUALS[qual].take(3)}", cx + cardW / 2, cardY + 90, if (active) Cart.WHITE else Cart.BONE)
        }

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 32,  jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "RST", x + 73,  jy1, Cart.FOG)
        rp.drawJack(px, vp, m.id, 2, false, "ADV", x + 114, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 0, true,  "RT",  x + 17,  jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true,  "3R",  x + 45,  jy2, acc)
        rp.drawJack(px, vp, m.id, 2, true,  "5T",  x + 73,  jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 3, true,  "7T",  x + 101, jy2, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 4, true,  "BR",  x + 129, jy2, Cart.lane(2))
    }

    // ---- 71. CHRD·3 — Diatonic Scale Harmonizer ----
    private fun drawCvChrd3(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int) {
        val acc = Cart.lane(1)
        val sc = rp.session.doc.param(m.id, 0).roundToInt().coerceIn(0, ParamFormat.WAVE6_SCALES.lastIndex)
        val key = rp.session.doc.param(m.id, 1).roundToInt().coerceIn(0, 11)
        val voic = rp.session.doc.param(m.id, 2).roundToInt().coerceIn(0, 4)
        val spread = rp.session.doc.param(m.id, 3) >= 0.5f
        val notes = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        val masks = ParamFormat.SCALE_MASKS

        // Mini 12-semitone scale visualizer
        val sx = x + 7; val sy = y + 17; val sw = w - 14
        px.frame(sx, sy, sw, 14, Cart.INK, Cart.SLATE)
        val mask = masks[sc]
        for (semi in 0 until 12) {
            val rel = (semi - key + 12) % 12
            val inScale = (mask and (1 shl rel)) != 0
            val isRoot = semi == key
            val kx = sx + 4 + semi * 7
            px.rect(kx, sy + 3, 5, 8, when {
                isRoot -> Cart.GOLD
                inScale -> acc
                else -> Cart.DEEP
            })
        }

        rp.drawBtn(px, vp, m.id, 0, x + 7, y + 38,  w - 14, 18, "SC: ${ParamFormat.WAVE6_SCALES[sc]}", true, acc)
        rp.drawBtn(px, vp, m.id, 1, x + 7, y + 62,  w - 14, 18, "KEY: ${notes[key]}", true, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 2, x + 7, y + 86,  w - 14, 18, "VC: ${ParamFormat.CHRD3_VOICINGS[voic]}", true, Cart.lane(6))
        rp.drawBtn(px, vp, m.id, 3, x + 7, y + 110, w - 14, 18, if (spread) "SPREAD: +OCT" else "SPREAD: NORM", spread, Cart.lane(5))

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "V/O", x + 22, jy1, acc)
        rp.drawJack(px, vp, m.id, 1, false, "VOI", x + 53, jy1, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 2, false, "KEY", x + 84, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 0, true,  "RT",  x + 22, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true,  "H1",  x + 53, jy2, acc)
        rp.drawJack(px, vp, m.id, 2, true,  "H2",  x + 84, jy2, Cart.lane(0))
    }

    // ---- 72. MARK·1 — Melodic Gravity / Markov Note Walker ----
    private fun drawSeqMark1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(5)
        val sc = rp.session.doc.param(m.id, 3).roundToInt().coerceIn(0, ParamFormat.WAVE6_SCALES.lastIndex)
        val key = rp.session.doc.param(m.id, 4).roundToInt().coerceIn(0, 11)
        val curDeg = rp.session.telemetry.auxVal(m.id, 0).roundToInt().coerceIn(0, 15)
        val notes = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

        // Gravity ladder display (highlights Root, Fifth & active walker degree)
        val bx = x + 7; val by = y + 16; val bw = w - 14
        px.frame(bx, by, bw, 15, Cart.INK, Cart.SLATE)
        for (d in 0 until 12) {
            val dx = bx + 4 + d * 8
            val isCur = (curDeg % 12) == d
            val isAnchor = d == 0 || d == 4 || d == 7
            px.rect(dx, by + 3, 6, 9, when {
                isCur -> Cart.GOLD
                isAnchor -> Cart.SLATE
                else -> Cart.DEEP
            })
        }

        rp.drawBtn(px, vp, m.id, 0, x + 7,  y + 35, 62, 13, ParamFormat.WAVE6_SCALES[sc], true, acc)
        rp.drawBtn(px, vp, m.id, 1, x + 73, y + 35, 38, 13, "K:${notes[key]}", true, Cart.GOLD)

        rp.drawDial(px, vp, m.id, 0, "GRV",  x + 30,     y + 72,  9, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 1, "LEAP", x + w - 30, y + 72,  9, acc, nowMs)
        rp.drawDial(px, vp, m.id, 2, "DENS", x + 30,     y + 118, 9, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 5, "RNG",  x + w - 30, y + 118, 9, Cart.lane(1), nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 17,  jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "RST", x + 45,  jy1, Cart.FOG)
        rp.drawJack(px, vp, m.id, 2, false, "GRV", x + 73,  jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "LP",  x + 101, jy1, acc)
        rp.drawJack(px, vp, m.id, 0, true,  "V/O", x + 27,  jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, true,  "GAT", x + 59,  jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, true,  "ACC", x + 91,  jy2, Cart.GOLD)
    }

    // ---- 73. SWNG·4 — Master Groove Clock ----
    private fun drawClkSwng4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(3)
        val running = rp.session.doc.param(m.id, 1) >= 0.5f
        val accIdx = rp.session.doc.param(m.id, 4).roundToInt().coerceIn(0, 4)
        val accDivs = arrayOf(2, 3, 4, 6, 8)
        val swg = rp.session.doc.param(m.id, 2).coerceIn(0f, 1f)
        val beat = rp.session.telemetry.auxVal(m.id, 0).roundToInt().coerceIn(0, 7)

        rp.drawBtn(px, vp, m.id, 0, x + 7,  y + 16, 44, 12, if (running) "RUN" else "STOP", running, acc)
        rp.drawBtn(px, vp, m.id, 1, x + 55, y + 16, 52, 12, "ACC:/${accDivs[accIdx]}", true, Cart.GOLD)

        // Visual swing timing grid (shows odd ticks sliding later as SWING rises!)
        val gx = x + 7; val gy = y + 32; val gw = w - 14
        px.frame(gx, gy, gw, 12, Cart.INK, Cart.SLATE)
        for (i in 0 until 8) {
            val oddShift = if ((i and 1) != 0) (swg * 5f).roundToInt() else 0
            val tx = gx + 5 + i * 11 + oddShift
            val active = i == beat
            px.rect(tx, gy + 2, 3, 8, if (active) Cart.GOLD else if ((i and 1) != 0) Cart.lane(6) else acc)
        }

        rp.drawDial(px, vp, m.id, 0, "BPM", x + 30,     y + 70,  9, acc, nowMs)
        rp.drawDial(px, vp, m.id, 2, "SWG", x + w - 30, y + 70,  9, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 3, "HUM", x + 30,     y + 116, 9, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 5, "PW",  x + w - 30, y + 116, 9, Cart.lane(2), nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 24, jy1, acc)
        rp.drawJack(px, vp, m.id, 1, false, "RST", x + 57, jy1, Cart.FOG)
        rp.drawJack(px, vp, m.id, 2, false, "SWG", x + 90, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 0, true,  "MN",  x + 16, jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "SW",  x + 43, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, true,  "TR",  x + 71, jy2, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 3, true,  "AC",  x + 98, jy2, Cart.lane(2))
    }

    // ---- 74. QUAD·L — Quad Phase-Locked LFO Bank ----
    private fun drawModQuadL(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(4)
        val mode = rp.session.doc.param(m.id, 3).roundToInt().coerceIn(0, 3)
        val shape = rp.session.doc.param(m.id, 4).roundToInt().coerceIn(0, 3)
        val bipolar = rp.session.doc.param(m.id, 5) >= 0.5f

        // 4-phase scope strip
        val sx = x + 7; val sy = y + 16; val sw = w - 14; val sh = 20
        px.frame(sx, sy, sw, sh, Cart.INK, Cart.SLATE)
        val anim = if (px.full) (nowMs % 6000L) * 0.004f else 0f
        for (lfo in 0 until 4) {
            val col = Cart.lane(lfo)
            val phaseOff = when (mode) {
                1 -> lfo * 0.25f * (2f * PI.toFloat())
                2 -> lfo * rp.session.doc.param(m.id, 1) * 2.0f
                else -> lfo * 0.6f
            }
            var py = sy + sh / 2
            for (i in 0 until sw - 4 step 2) {
                val p = (i.toFloat() / (sw - 4)) * (2f * PI.toFloat()) + anim + phaseOff
                val wv = when (shape) {
                    0 -> sin(p)
                    1 -> 2f * abs((((p / PI.toFloat()) % 2f + 2f) % 2f) - 1f) - 1f
                    2 -> (((p / PI.toFloat()) % 2f + 2f) % 2f) - 1f
                    else -> if (sin(p) >= 0f) 0.85f else -0.85f
                }
                val ny = (sy + sh / 2 - wv * 7f).roundToInt()
                if (i > 0) px.line(sx + i, py, sx + 2 + i, ny, col, 1)
                py = ny
            }
        }

        rp.drawBtn(px, vp, m.id, 0, x + 6,  y + 39, 44, 12, ParamFormat.QUADL_MODES[mode], true, acc)
        rp.drawBtn(px, vp, m.id, 1, x + 52, y + 39, 30, 12, ParamFormat.QUADL_SHAPES[shape], true, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 2, x + 84, y + 39, 24, 12, if (bipolar) "±5" else "10", bipolar, Cart.lane(6))

        rp.drawDial(px, vp, m.id, 0, "RATE", x + w / 2,  y + 76,  11, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "SPRD", x + 30,     y + 120, 8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "DPTH", x + w - 30, y + 120, 8, Cart.lane(1), nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "RT",  x + 24, jy1, acc)
        rp.drawJack(px, vp, m.id, 1, false, "SP",  x + 57, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, false, "RST", x + 90, jy1, Cart.FOG)
        rp.drawJack(px, vp, m.id, 0, true,  "L1",  x + 16, jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, true,  "L2",  x + 43, jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 2, true,  "L3",  x + 71, jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 3, true,  "L4",  x + 98, jy2, Cart.lane(3))
    }

    // ---- 75. CURV·8 — 8-Stage Drawable Motion / Automation Sequencer ----
    private fun drawModCurv8(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val wide = m.isWideActive()
        val acc = Cart.lane(5)
        val loop = rp.session.doc.param(m.id, 2) >= 0.5f
        val bipolar = rp.session.doc.param(m.id, 3) >= 0.5f
        val len = rp.session.doc.param(m.id, 4).roundToInt().coerceIn(1, 8)
        val smooth = rp.session.doc.param(m.id, 1).coerceIn(0f, 1f)
        val curStep = rp.session.telemetry.auxVal(m.id, 0).roundToInt().coerceIn(0, 7)

        if (wide) {
            rp.drawBtn(px, vp, m.id, 0, x + 7,   y + 16, 56, 13, if (loop) "LOOP" else "1-SH", loop, acc)
            rp.drawBtn(px, vp, m.id, 1, x + 67,  y + 16, 52, 13, if (bipolar) "±5V" else "0-5V", bipolar, Cart.lane(6))
            rp.drawBtn(px, vp, m.id, 2, x + 123, y + 16, 52, 13, "LEN:$len", true, Cart.GOLD)
            px.textRight("STG ${curStep + 1}/$len", x + w - 8, y + 19, Cart.GOLD)

            // Giant 8-Stage Draggable Motion Curve Editor (30px wide bars × 84px tall!)
            val gx0 = x + 7
            val gy0 = y + 33
            val barW = 30
            val gap = 2
            val barH = 82
            var prevCx = 0
            var prevCy = 0
            for (i in 0 until 8) {
                val sx = gx0 + i * (barW + gap)
                val tid = TargetId.pack(TargetId.KIND_SEQ_STEP, m.id, i)
                val foc = rp.isFocused(vp, tid)
                val v = rp.session.doc.param(m.id, 5 + i).coerceIn(0f, 1f)
                val active = i < len
                val playing = i == curStep

                px.frame(sx, gy0, barW, barH, if (playing) Cart.SLATE else Cart.INK, if (foc) Cart.GOLD else if (playing) Cart.WHITE else Cart.SLATE)
                val fh = (v * (barH - 14)).roundToInt().coerceAtLeast(3)
                val topY = gy0 + barH - 11 - fh
                px.rect(sx + 3, topY, barW - 6, fh, if (!active) Cart.DEEP else if (playing) Cart.GOLD else Cart.mix(acc, Cart.INK, 0.35f))
                px.rect(sx + 3, topY, barW - 6, 3, if (playing) Cart.WHITE else acc)
                px.textCenter("${i + 1}", sx + barW / 2, gy0 + barH - 9, if (playing) Cart.GOLD else Cart.FOG)

                val cx = sx + barW / 2
                if (i > 0 && active && smooth > 0.1f) {
                    px.line(prevCx, prevCy, cx, topY, Cart.GOLD, 1)
                }
                prevCx = cx; prevCy = topY

                if (foc) px.cursor(sx - 1, gy0 - 1, barW + 2, barH + 2, rp.session.heldAdjust)
                if (!rp.isLayoutOnly) vp.hits.add(tid, TargetId.KIND_SEQ_STEP, sx, gy0, barW, barH)
            }

            // Roomy bottom studio layout: 2 big dials left, 5 clean jacks right
            rp.drawDial(px, vp, m.id, 0, "RATE", x + 36, y + 162, 10, acc, nowMs)
            rp.drawDial(px, vp, m.id, 1, "SMTH", x + 84, y + 162, 10, Cart.GOLD, nowMs)
            px.rect(x + 114, y + 132, 1, 78, Cart.SLATE)

            rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 140, y + 150, Cart.lane(3))
            rp.drawJack(px, vp, m.id, 1, false, "RST", x + 188, y + 150, Cart.FOG)
            rp.drawJack(px, vp, m.id, 2, false, "SMT", x + 236, y + 150, Cart.GOLD)
            rp.drawJack(px, vp, m.id, 0, true,  "CV",  x + 164, y + 194, acc)
            rp.drawJack(px, vp, m.id, 1, true,  "EOC", x + 216, y + 194, Cart.lane(2))
            return
        }

        rp.drawBtn(px, vp, m.id, 0, x + 6,  y + 16, 46, 12, if (loop) "LOOP" else "1-SH", loop, acc)
        rp.drawBtn(px, vp, m.id, 1, x + 55, y + 16, 42, 12, if (bipolar) "±5V" else "0-5V", bipolar, Cart.lane(6))
        rp.drawBtn(px, vp, m.id, 2, x + 100, y + 16, 44, 12, "LEN:$len", true, Cart.GOLD)

        // 8 Drawable Vertical Motion Bars (KIND_SEQ_STEP, sub = 0..7 -> params 5..12) + Spline Overlay!
        val gx0 = x + 7
        val gy0 = y + 34
        val barW = 15
        val gap = 2
        val barH = 62
        var prevCx = 0
        var prevCy = 0
        for (i in 0 until 8) {
            val sx = gx0 + i * (barW + gap)
            val tid = TargetId.pack(TargetId.KIND_SEQ_STEP, m.id, i)
            val foc = rp.isFocused(vp, tid)
            val v = rp.session.doc.param(m.id, 5 + i).coerceIn(0f, 1f)
            val active = i < len
            val playing = i == curStep

            px.frame(sx, gy0, barW, barH, if (playing) Cart.SLATE else Cart.INK, if (foc) Cart.GOLD else if (playing) Cart.WHITE else Cart.SLATE)
            val fh = (v * (barH - 6)).roundToInt().coerceAtLeast(2)
            val topY = gy0 + barH - 3 - fh
            px.rect(sx + 2, topY, barW - 4, fh, if (!active) Cart.DEEP else if (playing) Cart.GOLD else Cart.mix(acc, Cart.INK, 0.35f))
            px.rect(sx + 2, topY, barW - 4, 2, if (playing) Cart.WHITE else acc)

            val cx = sx + barW / 2
            if (i > 0 && active && smooth > 0.1f) {
                px.line(prevCx, prevCy, cx, topY, Cart.GOLD, 1)
            }
            prevCx = cx; prevCy = topY

            if (foc) px.cursor(sx - 1, gy0 - 1, barW + 2, barH + 2, rp.session.heldAdjust)
            if (!rp.isLayoutOnly) vp.hits.add(tid, TargetId.KIND_SEQ_STEP, sx, gy0, barW, barH)
        }

        rp.drawDial(px, vp, m.id, 0, "RATE", x + 42,     y + 124, 9, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "SMTH", x + w - 42, y + 124, 9, Cart.GOLD, nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 32,  jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "RST", x + 75,  jy1, Cart.FOG)
        rp.drawJack(px, vp, m.id, 2, false, "SMT", x + 118, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 0, true,  "CV",  x + 48,  jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "EOC", x + 102, jy2, Cart.lane(2))
    }
}
