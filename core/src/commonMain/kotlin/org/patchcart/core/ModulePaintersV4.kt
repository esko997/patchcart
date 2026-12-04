package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.Px
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Bespoke Cartridge pixel-art faceplates for all 12 Wave 4 modules (fixed 3U height = 228 px):
 * JOY·1, ALIS·1, WOBL·1, SLOP·2, MTX·3, SHFT·4, BRST·1, COMB·1, CRSH·1, TUN·1, SEM·12, DIO·18.
 */
internal object ModulePaintersV4 {

    private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    fun drawBody(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        when (m.kind) {
            ModuleKind.JOY_AXIS -> drawJoyAxis(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.ALIS_OSC -> drawAlisOsc(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.WOBL_LFO -> drawWoblLfo(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.SLOP_2   -> drawSlop2(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.MTX_3    -> drawMtx3(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.SHFT_4   -> drawShft4(rp, px, vp, m, x, y, w, h)
            ModuleKind.BRST_1   -> drawBrst1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.COMB_1   -> drawComb1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.CRSH_1   -> drawCrsh1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.TUN_1    -> drawTun1(rp, px, vp, m, x, y, w, h)
            ModuleKind.VCF_SEM  -> drawSem12(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VCF_DIO  -> drawDio18(rp, px, vp, m, x, y, w, h, nowMs)
            else -> ModulePaintersV5.drawBody(rp, px, vp, m, x, y, w, h, nowMs)
        }
    }

    // ---- 41. JOY·1 (2D Joystick Axis Generator — 4-Quad N/S/E/W + Radial + Motion Loop) ----
    private fun drawJoyAxis(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val rec  = rp.session.doc.param(m.id, 2) >= 0.5f
        val loop = rp.session.doc.param(m.id, 3) >= 0.5f
        val curX = rp.session.telemetry.auxVal(m.id, 0).coerceIn(-1f, 1f)
        val curY = rp.session.telemetry.auxVal(m.id, 1).coerceIn(-1f, 1f)

        if (m.isWideActive()) {
            // Studio Wide Mode (236 px): Giant 140×140 standalone tactile X/Y vector pad + right telemetry/control bay!
            val padS = 140
            val padX = x + 8
            val padY = y + 18
            px.frame(padX, padY, padS, padS, Cart.INK, if (rec) Cart.ERROR else Cart.GOLD)
            val cx = padX + padS / 2
            val cy = padY + padS / 2
            for (g in 1..3) {
                val off = (padS * g) / 4
                px.rect(padX + off, padY + 3, 1, padS - 6, Cart.DEEP)
                px.rect(padX + 3, padY + off, padS - 6, 1, Cart.DEEP)
            }
            px.rect(cx, padY + 3, 1, padS - 6, Cart.BAND)
            px.rect(padX + 3, cy, padS - 6, 1, Cart.BAND)
            px.ring(cx, cy, 32, Cart.DEEP)
            px.ring(cx, cy, 58, Cart.DEEP)
            px.textCenter("N", cx, padY + 4, Cart.lane(0))
            px.textCenter("S", cx, padY + padS - 11, Cart.lane(1))
            px.text("W", padX + 4, cy - 3, Cart.lane(2))
            px.textRight("E", padX + padS - 4, cy - 3, Cart.lane(3))

            val dotX = cx + (curX * 60f).roundToInt()
            val dotY = cy - (curY * 60f).roundToInt()
            px.line(cx, cy, dotX, dotY, Cart.lane(6), 1)
            px.disc(dotX, dotY, 5, if (rec) Cart.ERROR else Cart.GOLD)
            px.disc(dotX, dotY, 2, Cart.WHITE)
            if (!rp.isLayoutOnly) vp.hits.add(TargetId.pack(TargetId.KIND_KEY, m.id, 98), TargetId.KIND_KEY, padX, padY, padS, padS, cx, cy)

            // Right telemetry & controls column (x+154..x+228)
            val rx = x + 154
            val rw = 74
            px.frame(rx, y + 18, rw, 48, Cart.INK, Cart.SLATE)
            val rad = kotlin.math.hypot(curX.toDouble(), curY.toDouble()).toFloat().coerceIn(0f, 1f)
            fun axisBar(lbl: String, v01: Float, by: Int, col: Int) {
                px.text(lbl, rx + 4, by, col)
                px.rect(rx + 18, by + 1, rw - 23, 6, Cart.DEEP)
                val fw = (v01.coerceIn(0f, 1f) * (rw - 23)).roundToInt()
                if (fw > 0) px.rect(rx + 18, by + 1, fw, 6, col)
            }
            axisBar("X", (curX + 1f) * 0.5f, y + 23, Cart.lane(6))
            axisBar("Y", (curY + 1f) * 0.5f, y + 37, Cart.lane(0))
            axisBar("R", rad,                 y + 51, Cart.GOLD)

            rp.drawBtn(px, vp, m.id, 0, rx,      y + 72, 35, 14, if (rec) "●REC" else "REC", rec, Cart.ERROR)
            rp.drawBtn(px, vp, m.id, 1, rx + 38, y + 72, 36, 14, if (loop) "LOOP" else "1-SH", loop, Cart.GOLD)
            rp.drawDial(px, vp, m.id, 4, "SPD", rx + rw / 2, y + 112, 9, Cart.lane(6), nowMs)
            rp.drawJack(px, vp, m.id, 0, false, "XCV", rx + 18, y + 150, Cart.lane(4))
            rp.drawJack(px, vp, m.id, 1, false, "YCV", rx + 56, y + 150, Cart.lane(4))

            // Clean bottom 7-output strip
            val jy = y + h - 26
            rp.drawJack(px, vp, m.id, 0, true, "N",   x + 22,  jy, Cart.lane(0))
            rp.drawJack(px, vp, m.id, 1, true, "S",   x + 54,  jy, Cart.lane(1))
            rp.drawJack(px, vp, m.id, 2, true, "E",   x + 86,  jy, Cart.lane(3))
            rp.drawJack(px, vp, m.id, 3, true, "W",   x + 118, jy, Cart.lane(2))
            rp.drawJack(px, vp, m.id, 4, true, "RAD", x + 150, jy, Cart.GOLD)
            rp.drawJack(px, vp, m.id, 5, true, "X±",  x + 182, jy, Cart.lane(6))
            rp.drawJack(px, vp, m.id, 6, true, "Y±",  x + 214, jy, Cart.lane(6))
            return
        }

        // Interactive 92x92 2D Vector Joystick Pad!
        val padS = 92
        val padX = x + (w - padS) / 2
        val padY = y + 16
        px.frame(padX, padY, padS, padS, Cart.INK, if (rec) Cart.ERROR else Cart.GOLD)
        val cx = padX + padS / 2
        val cy = padY + padS / 2
        px.rect(cx, padY + 3, 1, padS - 6, Cart.BAND)
        px.rect(padX + 3, cy, padS - 6, 1, Cart.BAND)
        px.ring(cx, cy, 34, Cart.DEEP)
        px.textCenter("N", cx, padY + 4, Cart.lane(0))
        px.textCenter("S", cx, padY + padS - 11, Cart.lane(1))
        px.text("W", padX + 4, cy - 3, Cart.lane(2))
        px.textRight("E", padX + padS - 4, cy - 3, Cart.lane(3))

        // Live glowing vector arm & handle
        val dotX = cx + (curX * 38f).roundToInt()
        val dotY = cy - (curY * 38f).roundToInt()
        px.line(cx, cy, dotX, dotY, Cart.lane(6), 1)
        px.disc(dotX, dotY, 4, if (rec) Cart.ERROR else Cart.GOLD)
        px.disc(dotX, dotY, 2, Cart.WHITE)
        if (!rp.isLayoutOnly) vp.hits.add(TargetId.pack(TargetId.KIND_KEY, m.id, 98), TargetId.KIND_KEY, padX, padY, padS, padS, cx, cy)

        // REC / LOOP buttons + SPEED dial
        rp.drawBtn(px, vp, m.id, 0, x + 7,  y + 112, 34, 13, if (rec) "●REC" else "REC", rec, Cart.ERROR)
        rp.drawBtn(px, vp, m.id, 1, x + 44, y + 112, 36, 13, if (loop) "LOOP" else "1-SH", loop, Cart.GOLD)
        rp.drawDial(px, vp, m.id, 4, "SPD", x + w - 21, y + 124, 7, Cart.lane(6), nowMs)

        // 2 CV Inputs + 7 Vector Outputs (N, S, E, W, R, X, Y)
        val jy1 = y + h - 74; val jy2 = y + h - 46; val jy3 = y + h - 20
        rp.drawJack(px, vp, m.id, 0, false, "XCV", x + 22, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 1, false, "YCV", x + 52, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 4, true,  "RAD", x + 94, jy1, Cart.GOLD)

        rp.drawJack(px, vp, m.id, 0, true,  "N",   x + 17, jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, true,  "S",   x + 47, jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 2, true,  "E",   x + 77, jy2, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 3, true,  "W",   x + 107, jy2, Cart.lane(2))

        rp.drawJack(px, vp, m.id, 5, true,  "X±",  x + 38, jy3, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 6, true,  "Y±",  x + w - 38, jy3, Cart.lane(6))
    }

    // ---- 42. ALIS·1 (Variable-Clock Aliasing Digital & Chord Oscillator) ----
    private fun drawAlisOsc(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val mode = rp.session.doc.param(m.id, 4).roundToInt().coerceIn(0, 3)
        val mNames = arrayOf("ALIAS", "CHORD", "TABLE", "D-NOIS")
        val bits = 2 + (rp.session.doc.param(m.id, 2) * 10f).roundToInt()
        val sr = rp.session.doc.param(m.id, 1)

        // Stepped digital staircase visualizer!
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.lane(0))
        val stepW = (10 - (sr * 8f).roundToInt()).coerceIn(2, 10)
        val midY = dy + dh / 2
        val anim = if (px.full) (nowMs % 10000L) * 0.005f else 0f
        var sx = dx + 3
        while (sx < dx + dw - 4) {
            val ph = ((sx - dx).toFloat() / dw) * (PI * 4).toFloat() + anim
            val raw = sin(ph) + (if (mode == 1) 0.5f * sin(ph * 1.5f) else 0f)
            val q = (raw * (bits / 2f)).roundToInt() / (bits / 2f).coerceAtLeast(1f)
            val yy = (midY - q.coerceIn(-1f, 1f) * 9f).roundToInt()
            px.rect(sx, yy, (stepW - 1).coerceAtLeast(1), 2, Cart.lane(0))
            sx += stepW
        }

        rp.drawBtn(px, vp, m.id, 0, x + 8, y + 47, w - 16, 12, "MODE: ${mNames[mode]}", true, Cart.lane(0))

        rp.drawDial(px, vp, m.id, 0, "FREQ",  x + 26, y + 82, 9, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 1, "SRATE", x + w - 26, y + 82, 9, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "BITS",  x + 26, y + 124, 8, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 3, "MORPH", x + w - 26, y + 124, 8, Cart.lane(2), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "V/O", x + 20, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "SRC", x + w / 2, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, false, "MRP", x + w - 20, jy1, Cart.lane(2))

        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + 20, jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, true,  "SUB", x + w / 2, jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 2, true,  "1BT", x + w - 20, jy2, Cart.FOG)
    }

    // ---- 43. WOBL·1 (Physics / Chaos Dual-Pendulum LFO) ----
    private fun drawWoblLfo(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val shape = rp.session.doc.param(m.id, 3).roundToInt().coerceIn(0, 4)
        val sNames = arrayOf("BASIC", "TWANG", "PENDLM", "STEPPD", "TWIN")
        val o1 = rp.session.telemetry.auxVal(m.id, 0).coerceIn(-1f, 1f)
        val o2 = rp.session.telemetry.auxVal(m.id, 1).coerceIn(-1f, 1f)

        // Live animated dual-pendulum bob graphic!
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 30
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.lane(4))
        val pivX = dx + dw / 2; val pivY = dy + 4
        val b1x = pivX + (o1 * 24f).roundToInt(); val b1y = dy + 15
        val b2x = b1x + (o2 * 16f).roundToInt();  val b2y = dy + 25
        px.line(pivX, pivY, b1x, b1y, Cart.FOG, 1)
        px.line(b1x, b1y, b2x, b2y, Cart.lane(4), 1)
        px.disc(b1x, b1y, 3, Cart.lane(4))
        px.disc(b2x, b2y, 3, Cart.GOLD)

        rp.drawBtn(px, vp, m.id, 0, x + 8, y + 49, w - 16, 12, sNames[shape], true, Cart.lane(4))

        rp.drawDial(px, vp, m.id, 0, "FREQ", x + w / 2, y + 82, 10, Cart.lane(4), nowMs)
        rp.drawDial(px, vp, m.id, 1, "MOD",  x + 24, y + 124, 8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "PHS",  x + w - 24, y + 124, 8, Cart.lane(6), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "FRQ", x + 19, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 1, false, "MOD", x + w / 2, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, false, "SNC", x + w - 19, jy1, Cart.lane(3))

        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + 19, jy2, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 1, true,  "PHS", x + w / 2, jy2, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 2, true,  "TRG", x + w - 19, jy2, Cart.lane(2))
    }

    // ---- 44. SLOP·2 (Dual Patch-Programmable Slope Generator) ----
    private fun drawSlop2(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val l1 = rp.session.doc.param(m.id, 2) >= 0.5f
        val l2 = rp.session.doc.param(m.id, 5) >= 0.5f
        val v1 = rp.session.telemetry.auxVal(m.id, 0).coerceIn(0f, 1f)
        val v2 = rp.session.telemetry.auxVal(m.id, 1).coerceIn(0f, 1f)

        px.frame(x + 6, y + 16, w - 12, 18, Cart.INK, Cart.SLATE)
        px.rect(x + 10, y + 20, ((w / 2 - 14) * v1).roundToInt(), 10, Cart.lane(2))
        px.rect(x + w / 2 + 2, y + 20, ((w / 2 - 14) * v2).roundToInt(), 10, Cart.GOLD)

        rp.drawBtn(px, vp, m.id, 0, x + 7,  y + 37, 46, 12, if (l1) "1:CYC" else "1:TRG", l1, Cart.lane(2))
        rp.drawBtn(px, vp, m.id, 1, x + 59, y + 37, 46, 12, if (l2) "2:CYC" else "2:TRG", l2, Cart.GOLD)

        rp.drawDial(px, vp, m.id, 0, "R1", x + 22, y + 70, 7, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 1, "F1", x + 48, y + 70, 7, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 3, "R2", x + 74, y + 70, 7, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 4, "F2", x + 98, y + 70, 7, Cart.GOLD, nowMs)

        val jy1 = y + h - 104; val jy2 = y + h - 76; val jy3 = y + h - 48; val jy4 = y + h - 20
        rp.drawJack(px, vp, m.id, 0, false, "T1", x + 20, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "R1", x + 44, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, false, "F1", x + 68, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 3, false, "T2", x + 92, jy1, Cart.lane(3))

        rp.drawJack(px, vp, m.id, 4, false, "R2", x + 26, jy2, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 5, false, "F2", x + 56, jy2, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, true,  "EOR", x + 88, jy2, Cart.lane(2))

        rp.drawJack(px, vp, m.id, 0, true,  "O1", x + 22, jy3, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 1, true,  "O2", x + 56, jy3, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, true,  "EOC", x + 90, jy3, Cart.lane(3))

        rp.drawJack(px, vp, m.id, 4, true,  "SUM", x + 22, jy4, Cart.BONE)
        rp.drawJack(px, vp, m.id, 5, true,  "OR",  x + 56, jy4, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 6, true,  "DIF", x + 90, jy4, Cart.lane(6))
    }

    // ---- 45. MTX·3 (3x3 Bipolar Attenuverting Matrix Mixer) ----
    private fun drawMtx3(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        // 3x3 grid of compact bipolar matrix dials!
        for (r in 0..2) {
            for (c in 0..2) {
                val pIdx = r * 3 + c
                val cx = x + 20 + c * 34
                val cy = y + 34 + r * 38
                val v = rp.session.doc.param(m.id, pIdx)
                val accent = if (v > 0.54f) Cart.lane(0) else if (v < 0.46f) Cart.ERROR else Cart.FOG
                rp.drawDial(px, vp, m.id, pIdx, "${r + 1}:${c + 1}", cx, cy, 7, accent, nowMs)
            }
        }
        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN1", x + 20, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "IN2", x + w / 2, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 2, false, "IN3", x + w - 20, jy1, Cart.lane(2))

        rp.drawJack(px, vp, m.id, 0, true,  "O1",  x + 20, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true,  "O2",  x + w / 2, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, true,  "O3",  x + w - 20, jy2, Cart.GOLD)
    }

    // ---- 46. SHFT·4 (4-Stage Analog Shift Register) ----
    private fun drawShft4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int) {
        // 4 live stage voltage LED bars
        px.frame(x + 6, y + 16, w - 12, 86, Cart.INK, Cart.SLATE)
        for (s in 0..3) {
            val v = rp.session.telemetry.auxVal(m.id, s)
            val norm = ((v + 5f) / 10f).coerceIn(0f, 1f)
            val ry = y + 22 + s * 19
            px.text("S${s + 1}", x + 10, ry + 3, Cart.lane(s))
            px.rect(x + 24, ry + 2, w - 34, 9, Cart.DEEP)
            val fill = (norm * (w - 36)).roundToInt().coerceAtLeast(2)
            px.rect(x + 25, ry + 3, fill, 7, Cart.lane(s))
        }
        px.textCenter("CV CANON 4-STG", x + w / 2, y + 108, Cart.FOG)

        val jy1 = y + h - 82; val jy2 = y + h - 52; val jy3 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN",  x + 18, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "CLK", x + w / 2, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 2, false, "RST", x + w - 18, jy1, Cart.lane(2))

        rp.drawJack(px, vp, m.id, 0, true,  "S1",  x + 18, jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, true,  "S2",  x + w / 2, jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 2, true,  "S3",  x + w - 18, jy2, Cart.lane(2))

        rp.drawJack(px, vp, m.id, 3, true,  "S4",  x + 26, jy3, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 4, true,  "AVG", x + w - 26, jy3, Cart.GOLD)
    }

    // ---- 47. BRST·1 (Ratchet / Bouncing-Ball Burst Generator) ----
    private fun drawBrst1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val left = rp.session.telemetry.auxVal(m.id, 0).roundToInt()
        val hits = 1 + (rp.session.doc.param(m.id, 0) * 15f).roundToInt()
        val accel = (rp.session.doc.param(m.id, 2) - 0.5f) * 2f

        // Bouncing-ball pulse spacing preview!
        px.frame(x + 6, y + 16, w - 12, 24, Cart.INK, Cart.SLATE)
        var bx = x + 10f
        var step = 12f
        val showN = hits.coerceAtMost(12)
        for (i in 0 until showN) {
            if (bx > x + w - 12) break
            val active = left > 0 && (showN - i) == left
            val bh = (14f * (1f - i.toFloat() / (showN + 2))).roundToInt().coerceAtLeast(4)
            px.rect(bx.roundToInt(), y + 36 - bh, 3, bh, if (active) Cart.WHITE else Cart.lane(3))
            step = (step * (1f - accel * 0.28f)).coerceIn(3.5f, 16f)
            bx += step
        }

        rp.drawBtn(px, vp, m.id, 0, x + 10, y + 43, w - 20, 13, "► PING ($hits×)", left > 0, Cart.GOLD)

        rp.drawDial(px, vp, m.id, 0, "HITS", x + 24, y + 80, 8, Cart.lane(3), nowMs)
        rp.drawDial(px, vp, m.id, 1, "RATE", x + w - 24, y + 80, 8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "ACCL", x + 24, y + 122, 8, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 3, "PROB", x + w - 24, y + 122, 8, Cart.FOG, nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "TRG", x + 19, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "CNT", x + w / 2, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, false, "RAT", x + w - 19, jy1, Cart.lane(4))

        rp.drawJack(px, vp, m.id, 0, true,  "BST", x + 19, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true,  "EOB", x + w / 2, jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, true,  "ENV", x + w - 19, jy2, Cart.lane(0))
    }

    // ---- 48. COMB·1 (1V/Oct Tuned Comb / Karplus-Strong Resonator) ----
    private fun drawComb1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 26
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.lane(5))
        // Comb harmonic teeth graphic
        for (tx in dx + 5 until dx + dw - 5 step 6) {
            px.rect(tx, dy + 6, 2, dh - 10, Cart.lane(5))
            px.rect(tx, dy + 5, 2, 2, Cart.GOLD)
        }
        rp.drawDial(px, vp, m.id, 0, "FREQ", x + w / 2, y + 66, 10, Cart.lane(5), nowMs)
        rp.drawDial(px, vp, m.id, 1, "FDBK", x + 23, y + 112, 8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "DAMP", x + w - 23, y + 112, 8, Cart.FOG, nowMs)
        rp.drawDial(px, vp, m.id, 3, "MIX",  x + w / 2, y + 144, 7, Cart.lane(5), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN",  x + 18, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "V/O", x + w / 2, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 2, false, "FB",  x + w - 18, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + w / 2, jy2, Cart.GOLD)
    }

    // ---- 49. CRSH·1 (External-Clockable Sample-Rate & Bit Crusher) ----
    private fun drawCrsh1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val bits = 1 + (rp.session.doc.param(m.id, 1) * 11f).roundToInt()
        px.frame(x + 6, y + 16, w - 12, 22, Cart.INK, Cart.lane(7))
        px.textCenter("$bits-BIT DECIM", x + w / 2, y + 24, Cart.GOLD)

        rp.drawDial(px, vp, m.id, 0, "SRATE", x + w / 2, y + 62, 10, Cart.lane(7), nowMs)
        rp.drawDial(px, vp, m.id, 1, "BITS",  x + 23, y + 112, 8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "MIX",   x + w - 23, y + 112, 8, Cart.FOG, nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN",  x + 18, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "CLK", x + w / 2, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 2, false, "CV",  x + w - 18, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + w / 2, jy2, Cart.lane(7))
    }

    // ---- 50. TUN·1 (Chromatic Pixel Tuner + Concert A440 / C4 Reference Sine) ----
    private fun drawTun1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int) {
        val hz = rp.session.telemetry.auxVal(m.id, 0)
        val refC4 = rp.session.doc.param(m.id, 0) >= 0.5f

        // Large chromatic tuner OLED window!
        val sx = x + 6; val sy = y + 16; val sw = w - 12; val sh = 82
        px.frame(sx, sy, sw, sh, Cart.INK, Cart.lane(0))

        if (hz > 24f && hz < 8000f) {
            val midi = 69.0 + 12.0 * (ln(hz / 440.0) / ln(2.0))
            val nearest = midi.roundToInt()
            val cents = ((midi - nearest) * 100.0).roundToInt().coerceIn(-50, 50)
            val pc = ((nearest % 12) + 12) % 12
            val oct = (nearest / 12) - 1
            val inTune = kotlin.math.abs(cents) <= 5
            val noteCol = if (inTune) Cart.lane(0) else Cart.GOLD

            px.textCenter("${NOTE_NAMES[pc]}$oct", x + w / 2, sy + 12, noteCol, 2)
            px.textCenter("${(hz * 10f).roundToInt() / 10f} Hz", x + w / 2, sy + 36, Cart.BONE)

            // Cents meter bar (-50c .. 0 .. +50c)
            val mx = sx + 8; val mw = sw - 16; val my = sy + 52
            px.rect(mx, my, mw, 6, Cart.DEEP)
            px.rect(mx + mw / 2, my - 2, 1, 10, Cart.WHITE)
            val needleX = mx + mw / 2 + ((cents / 50f) * (mw / 2 - 2)).roundToInt()
            px.rect(needleX - 1, my - 1, 3, 8, noteCol)
            px.textCenter("${if (cents >= 0) "+" else ""}${cents}¢", x + w / 2, sy + 66, noteCol)
        } else {
            px.textCenter("---", x + w / 2, sy + 18, Cart.FOG, 2)
            px.textCenter("PATCH OSC", x + w / 2, sy + 46, Cart.SLATE)
            px.textCenter("A4 = 440Hz", x + w / 2, sy + 64, Cart.FOG)
        }

        rp.drawBtn(px, vp, m.id, 0, x + 8, y + 106, w - 16, 15, if (refC4) "REF: C4 262" else "REF: A4 440", true, Cart.GOLD)
        px.textCenter("CONCERT REF SIN", x + w / 2, y + 128, Cart.FOG)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN",   x + w / 2, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 0, true,  "THRU", x + 24, jy2, Cart.FOG)
        rp.drawJack(px, vp, m.id, 1, true,  "REF",  x + w - 24, jy2, Cart.GOLD)
    }

    // ---- 51. SEM·12 (State-12 2-Pole Morph Filter) ----
    private fun drawSem12(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val cut = rp.session.doc.param(m.id, 0)
        val res = rp.session.doc.param(m.id, 1)
        val morph = rp.session.doc.param(m.id, 2)
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 26
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.lane(1))
        val cutX = 6 + (cut * (dw - 18)).roundToInt()
        var prevY = dy + dh - 4
        for (i in 0 until dw - 6) {
            val d = (i - cutX) / 7f
            val lp = 1f / (1f + exp(d * 1.6f))
            val hp = 1f / (1f + exp(-d * 1.6f))
            val notch = (lp + hp).coerceAtMost(1f)
            val base = if (morph < 0.5f) lp * (1f - morph * 2f) + notch * (morph * 2f)
            else notch * (1f - (morph - 0.5f) * 2f) + hp * ((morph - 0.5f) * 2f)
            val yv = (base * 0.65f + exp(-d * d * 2f) * res * 0.75f).coerceIn(0f, 1.1f)
            val yy = (dy + dh - 4 - yv * 17f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, Cart.lane(1), 1)
            prevY = yy
        }
        px.textCenter("LP ↔ NTCH ↔ HP", x + w / 2, y + 46, Cart.FOG)

        rp.drawDial(px, vp, m.id, 0, "CUT",   x + w / 2, y + 74, 11, Cart.lane(1), nowMs)
        rp.drawDial(px, vp, m.id, 2, "MORPH", x + 23, y + 122, 8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 1, "RES",   x + w - 23, y + 122, 8, Cart.lane(1), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN",  x + 19, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "CV",  x + w / 2, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "MRP", x + w - 19, jy1, Cart.GOLD)

        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + 28, jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, true,  "BP",  x + w - 28, jy2, Cart.lane(6))
    }

    // ---- 52. DIO·18 (Acid-18 Asymmetric Diode Ladder Filter) ----
    private fun drawDio18(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val cut = rp.session.doc.param(m.id, 0)
        val res = rp.session.doc.param(m.id, 1)
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 26
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.lane(3))
        val cutX = 6 + (cut * (dw - 18)).roundToInt()
        var prevY = dy + dh - 4
        for (i in 0 until dw - 6) {
            val d = (i - cutX) / 6.5f
            val yv = ((1f / (1f + exp(d * 1.9f))) * 0.65f + exp(-d * d * 2.6f) * res * 0.9f).coerceIn(0f, 1.15f)
            val yy = (dy + dh - 4 - yv * 17f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, Cart.lane(3), 1)
            prevY = yy
        }
        px.textCenter("18dB DIODE", x + w / 2, y + 46, Cart.GOLD)

        rp.drawDial(px, vp, m.id, 0, "CUT", x + w / 2, y + 74, 11, Cart.lane(3), nowMs)
        rp.drawDial(px, vp, m.id, 1, "RES", x + 23, y + 122, 8, Cart.lane(3), nowMs)
        rp.drawDial(px, vp, m.id, 3, "DRV", x + w - 23, y + 122, 8, Cart.ERROR, nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN",  x + 18, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "CV",  x + w / 2, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "ACC", x + w - 18, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + w / 2, jy2, Cart.lane(3))
    }
}
