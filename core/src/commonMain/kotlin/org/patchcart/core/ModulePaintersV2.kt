package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.Px
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Bespoke Cartridge pixel-art faceplates for the 10 Stage 2 modules (fixed 3U height = 228 px):
 * ADD·P, SM·4, LFSR·1, CXO·1, LPG·2, QAD·4, SCOP·2, COMP·1, POL·2, MIC·1.
 */
internal object ModulePaintersV2 {

    fun drawBody(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        when (m.kind) {
            ModuleKind.ADD_PREC  -> drawAddPrec(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.SW_MULT   -> drawSwMult(rp, px, vp, m, x, y, w, h)
            ModuleKind.LFSR_REG  -> drawLfsr(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.CXO_DUAL  -> drawCxo(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.LPG_DUAL  -> drawLpg(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.QAD_ENV   -> drawQad(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.SCOP_CRT  -> drawScopCrt(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.COMP_RECT -> drawCompRect(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.POL_SCALE -> drawPolScale(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.MIC_ENV   -> drawMicEnv(rp, px, vp, m, x, y, w, h, nowMs)
            else -> ModulePaintersV3.drawBody(rp, px, vp, m, x, y, w, h, nowMs)
        }
    }

    // ---- 21. ADD·P (Precision 1V/Oct Adder) ----
    private fun drawAddPrec(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val outV = rp.session.telemetry.auxVal(m.id, 0)
        val oct = rp.session.doc.param(m.id, 0).roundToInt().coerceIn(-3, 3)
        px.frame(x + 6, y + 16, w - 12, 16, Cart.INK, Cart.SLATE)
        val vTenths = (outV * 100f).roundToInt() / 100f
        px.textCenter("${if (vTenths >= 0f) "+" else ""}${vTenths}V", x + w / 2, y + 21, Cart.lane(1))

        // Octave - / display / +
        rp.drawBtn(px, vp, m.id, 0, x + 6,  y + 36, 20, 13, "O-", false, Cart.BONE)
        px.textCenter("${if (oct >= 0) "+" else ""}${oct}V", x + w / 2, y + 39, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 1, x + w - 26, y + 36, 20, 13, "O+", false, Cart.BONE)

        // Semitone transpose dial
        rp.drawDial(px, vp, m.id, 1, "SEMI", x + w / 2, y + 72, 9, Cart.lane(1), nowMs)

        // 4 Sign toggles (+/-)
        for (i in 0..3) {
            val inv = rp.session.doc.param(m.id, 2 + i) >= 0.5f
            rp.drawBtn(px, vp, m.id, 2 + i, x + 6 + i * 18, y + 106, 16, 13, if (inv) "-" else "+", inv, if (inv) Cart.ERROR else Cart.lane(0))
        }
        px.textCenter("1V/OCT SUM", x + w / 2, y + 125, Cart.FOG)

        val jy1 = y + h - 82; val jy2 = y + h - 52; val jy3 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "I1",  x + 24, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "I2",  x + w - 24, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 2, false, "I3",  x + 24, jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 3, false, "I4",  x + w - 24, jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 0, true,  "SUM", x + 24, jy3, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true,  "INV", x + w - 24, jy3, Cart.ERROR)
    }

    // ---- 22. SM·4 (4-Channel Switched Mult — Steevio Live Improv Workhorse) ----
    private fun drawSwMult(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int) {
        val mom = rp.session.doc.param(m.id, 4) >= 0.5f
        rp.drawBtn(px, vp, m.id, 4, x + 8, y + 16, w - 16, 12, if (mom) "MOMENTARY" else "LATCH SW", mom, Cart.GOLD)

        // 4 chunky illuminated toggle switches with live LED state
        val cols = intArrayOf(Cart.lane(0), Cart.lane(1), Cart.lane(2), Cart.lane(3))
        for (c in 0..3) {
            val active = rp.session.telemetry.auxVal(m.id, c) >= 0.5f || rp.session.doc.param(m.id, c) >= 0.5f
            val bx = x + 7 + (c % 2) * 38
            val by = y + 33 + (c / 2) * 26
            rp.drawBtn(px, vp, m.id, c, bx, by, 35, 22, "CH${c + 1}", active, cols[c])
        }

        // Inputs: IN A / IN B + TOG1..4
        val jy1 = y + h - 108; val jy2 = y + h - 78; val jy3 = y + h - 48; val jy4 = y + h - 20
        rp.drawJack(px, vp, m.id, 0, false, "INA", x + 22, jy1, Cart.BONE)
        rp.drawJack(px, vp, m.id, 1, false, "INB", x + 48, jy1, Cart.BONE)
        rp.drawJack(px, vp, m.id, 4, true,  "SUM", x + 74, jy1, Cart.GOLD)

        rp.drawJack(px, vp, m.id, 2, false, "T1", x + 15, jy2, Cart.FOG)
        rp.drawJack(px, vp, m.id, 3, false, "T2", x + 36, jy2, Cart.FOG)
        rp.drawJack(px, vp, m.id, 4, false, "T3", x + 57, jy2, Cart.FOG)
        rp.drawJack(px, vp, m.id, 5, false, "T4", x + 76, jy2, Cart.FOG)

        rp.drawJack(px, vp, m.id, 0, true,  "O1", x + 22, jy3, cols[0])
        rp.drawJack(px, vp, m.id, 1, true,  "O2", x + w - 22, jy3, cols[1])
        rp.drawJack(px, vp, m.id, 2, true,  "O3", x + 22, jy4, cols[2])
        rp.drawJack(px, vp, m.id, 3, true,  "O4", x + w - 22, jy4, cols[3])
    }

    // ---- 23. LFSR·1 (Generic Linear Feedback Shift Register) ----
    private fun drawLfsr(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val bits = rp.session.telemetry.auxVal(m.id, 0).roundToInt()
        val len = 4 + (rp.session.doc.param(m.id, 2) * 12f).roundToInt()
        val taps = rp.session.doc.param(m.id, 3).roundToInt().coerceIn(0, 3)
        val tNames = arrayOf("MAX", "FIB", "ASYM", "RING")

        // 8-bit shift register LED window
        px.frame(x + 6, y + 16, w - 12, 22, Cart.INK, Cart.SLATE)
        for (b in 0..7) {
            val on = ((bits shr (7 - b)) and 1) != 0
            px.rect(x + 11 + b * 9, y + 21, 7, 12, if (on) Cart.lane(4) else Cart.DEEP)
            if (on) px.rect(x + 11 + b * 9, y + 21, 7, 2, Cart.WHITE)
        }

        rp.drawBtn(px, vp, m.id, 0, x + 8, y + 41, w - 16, 12, "TAP:${tNames[taps]} ${len}B", true, Cart.lane(4))

        rp.drawDial(px, vp, m.id, 0, "RATE", x + 24, y + 76, 8, Cart.lane(4), nowMs)
        rp.drawDial(px, vp, m.id, 1, "PROB", x + w - 24, y + 76, 8, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 2, "LEN",  x + 24, y + 116, 7, Cart.FOG, nowMs)
        rp.drawDial(px, vp, m.id, 4, "SCL",  x + w - 24, y + 116, 7, Cart.GOLD, nowMs)

        val jy1 = y + h - 78; val jy2 = y + h - 50; val jy3 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 18, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "DAT", x + 46, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, false, "RST", x + 74, jy1, Cart.lane(2))

        rp.drawJack(px, vp, m.id, 0, true,  "DAC", x + 22, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 4, true,  "NS1", x + w - 22, jy2, Cart.FOG)

        rp.drawJack(px, vp, m.id, 1, true,  "B0",  x + 18, jy3, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, true,  "B3",  x + 46, jy3, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 3, true,  "B7",  x + 74, jy3, Cart.lane(4))
    }

    // ---- 24. CXO·1 (West Coast Complex Dual Oscillator) ----
    private fun drawCxo(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 30
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.lane(0))
        val fm = rp.session.doc.param(m.id, 2)
        val fold = rp.session.doc.param(m.id, 3)
        val sym = (rp.session.doc.param(m.id, 4) - 0.5f) * 1.4f
        val lfo = rp.session.doc.param(m.id, 5) >= 0.5f
        val midY = dy + dh / 2
        px.rect(dx + 3, midY, dw - 6, 1, Cart.BAND)
        var prevY = midY
        val anim = if (px.full) (nowMs % 10000L) * 0.006f else 0f
        for (i in 0 until dw - 6) {
            val t = (i.toFloat() / (dw - 6)) * (PI * 4).toFloat() + anim
            val car = sin(t + fm * 3.8f * sin(t * 1.5f))
            val xw = car * (1f + fold * 4.5f) + sym
            val v = sin(xw + 0.5f * sin(xw * 1.5f))
            val yy = (midY - v * 10f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, Cart.lane(0), 1)
            prevY = yy
        }

        rp.drawBtn(px, vp, m.id, 0, x + 16, y + 49, w - 32, 12, if (lfo) "MOD: LFO" else "MOD: AUDIO", lfo, Cart.lane(6))

        rp.drawDial(px, vp, m.id, 0, "CAR",  x + 28, y + 82, 10, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 1, "MOD",  x + w - 28, y + 82, 10, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 2, "FM",   x + 22, y + 124, 7, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 3, "FOLD", x + w / 2, y + 124, 8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 4, "SYMM", x + w - 22, y + 124, 7, Cart.lane(7), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "V/O", x + 16, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "MVO", x + 38, jy1, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 2, false, "FM",  x + 60, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 3, false, "FLD", x + 82, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 4, false, "EXT", x + 102, jy1, Cart.FOG)

        rp.drawJack(px, vp, m.id, 0, true,  "TMB", x + 18, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true,  "CAR", x + 46, jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 2, true,  "MOD", x + 74, jy2, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 3, true,  "RNG", x + 100, jy2, Cart.lane(7))
    }

    // ---- 25. LPG·2 (Dual Vactrol Low-Pass Gate) ----
    private fun drawLpg(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val mNames = arrayOf("LP", "BOTH", "VCA")
        val env1 = rp.session.telemetry.auxVal(m.id, 0).coerceIn(0f, 1f)
        val env2 = rp.session.telemetry.auxVal(m.id, 1).coerceIn(0f, 1f)
        val m1 = rp.session.doc.param(m.id, 2).roundToInt().coerceIn(0, 2)
        val m2 = rp.session.doc.param(m.id, 5).roundToInt().coerceIn(0, 2)

        // Glowing CdS vactrol lamp pair
        px.frame(x + 6, y + 16, w - 12, 18, Cart.INK, Cart.SLATE)
        px.disc(x + 26, y + 25, 5, if (env1 > 0.08f) Cart.GOLD else Cart.DEEP)
        px.rect(x + 12, y + 30, (env1 * 28f).roundToInt(), 2, Cart.lane(5))
        px.disc(x + w - 26, y + 25, 5, if (env2 > 0.08f) Cart.GOLD else Cart.DEEP)
        px.rect(x + w - 40, y + 30, (env2 * 28f).roundToInt(), 2, Cart.lane(5))

        rp.drawBtn(px, vp, m.id, 0, x + 6,  y + 38, 38, 12, "1:${mNames[m1]}", true, Cart.lane(5))
        rp.drawBtn(px, vp, m.id, 1, x + 48, y + 38, 38, 12, "2:${mNames[m2]}", true, Cart.lane(5))

        rp.drawDial(px, vp, m.id, 0, "OFF1", x + 24, y + 72, 8, Cart.FOG, nowMs)
        rp.drawDial(px, vp, m.id, 1, "DEC1", x + w - 24, y + 72, 8, Cart.lane(5), nowMs)
        rp.drawDial(px, vp, m.id, 3, "OFF2", x + 24, y + 114, 8, Cart.FOG, nowMs)
        rp.drawDial(px, vp, m.id, 4, "DEC2", x + w - 24, y + 114, 8, Cart.lane(5), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "I1",  x + 15, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "CV1", x + 36, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "I2",  x + 57, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 3, false, "CV2", x + 77, jy1, Cart.lane(2))

        rp.drawJack(px, vp, m.id, 0, true,  "O1",  x + 20, jy2, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 1, true,  "O2",  x + 46, jy2, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 2, true,  "MIX", x + 72, jy2, Cart.GOLD)
    }

    // ---- 26. QAD·4 (Quad Cascading AD Envelope Generator) ----
    private fun drawQad(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val casc = rp.session.doc.param(m.id, 8) >= 0.5f
        val loop = rp.session.doc.param(m.id, 9) >= 0.5f

        // 4 animated cascading envelope bars
        px.frame(x + 6, y + 16, w - 12, 24, Cart.INK, Cart.SLATE)
        for (c in 0..3) {
            val lvl = rp.session.telemetry.auxVal(m.id, c).coerceIn(0f, 1f)
            val bx = x + 12 + c * 25
            val bh = (lvl * 16f).roundToInt()
            px.rect(bx, y + 20, 18, 16, Cart.DEEP)
            if (bh > 0) px.rect(bx, y + 36 - bh, 18, bh, Cart.lane(2))
            if (c < 3 && casc) px.text("→", bx + 19, y + 25, Cart.GOLD)
        }

        rp.drawBtn(px, vp, m.id, 0, x + 7,  y + 43, 49, 12, if (casc) "CASC:ON" else "INDEP", casc, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 1, x + 60, y + 43, 49, 12, if (loop) "LOOP:ON" else "1-SHOT", loop, Cart.lane(2))

        // 4 columns of compact Attack / Decay dials
        for (c in 0..3) {
            val cx = x + 17 + c * 27
            rp.drawDial(px, vp, m.id, c * 2,     "A${c + 1}", cx, y + 76, 7, Cart.lane(2), nowMs)
            rp.drawDial(px, vp, m.id, c * 2 + 1, "D${c + 1}", cx, y + 116, 7, Cart.lane(2), nowMs)
        }

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "T1", x + 17, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "T2", x + 44, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 2, false, "T3", x + 71, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 3, false, "T4", x + 98, jy1, Cart.lane(3))

        rp.drawJack(px, vp, m.id, 0, true,  "E1", x + 14, jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 1, true,  "E2", x + 36, jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, true,  "E3", x + 58, jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 3, true,  "E4", x + 80, jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 4, true,  "MX", x + 102, jy2, Cart.GOLD)
    }

    // ---- 27. SCOP·2 (Dual-Trace + XY Lissajous CRT Oscilloscope) ----
    private fun drawScopCrt(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val xyMode = rp.session.doc.param(m.id, 2) >= 0.5f
        val trigOn = rp.session.doc.param(m.id, 3) >= 0.5f
        val crtA = rp.session.telemetry.crtA
        val crtB = rp.session.telemetry.crtB

        // Big recessed Cartridge CRT screen (compact 122×104 or Studio Wide 244×132!)
        val wide = m.isWideActive()
        val sx = x + 6; val sy = y + 16; val sw = w - 12; val sh = if (wide) 130 else 104
        px.frame(sx, sy, sw, sh, Cart.INK, Cart.lane(6))
        val midX = sx + sw / 2
        val midY = sy + sh / 2

        // Crisp CRT graticule grid
        for (gx in sx + 16 until sx + sw - 4 step 16) px.rect(gx, sy + 2, 1, sh - 4, Cart.DEEP)
        for (gy in sy + 16 until sy + sh - 4 step 16) px.rect(sx + 2, gy, sw - 4, 1, Cart.DEEP)
        px.rect(sx + 2, midY, sw - 4, 1, Cart.BAND)
        px.rect(midX, sy + 2, 1, sh - 4, Cart.BAND)

        if (xyMode) {
            // Phosphor X-Y Lissajous vector trace!
            val radX = (sw / 2 - 6).toFloat()
            val radY = (sh / 2 - 6).toFloat()
            var prevX = midX
            var prevY = midY
            for (i in crtA.indices) {
                val pxX = (midX + crtA[i].coerceIn(-1.1f, 1.1f) * radX).roundToInt().coerceIn(sx + 2, sx + sw - 3)
                val pxY = (midY - crtB[i].coerceIn(-1.1f, 1.1f) * radY).roundToInt().coerceIn(sy + 2, sy + sh - 3)
                if (i > 0) {
                    val col = if (i > crtA.size - 14) Cart.WHITE else if (i > crtA.size - 32) Cart.lane(0) else Cart.lane(6)
                    px.line(prevX, prevY, pxX, pxY, col, 1)
                }
                prevX = pxX; prevY = pxY
            }
            px.disc(prevX, prevY, 2, Cart.WHITE)
            px.text("X-Y", sx + 4, sy + 4, Cart.GOLD)
        } else {
            // Dual-trace T-Y oscilloscope with optional rising zero-cross alignment
            var startOff = 0
            if (trigOn) {
                for (i in 1 until 32) {
                    if (crtA[i - 1] <= 0f && crtA[i] > 0f) { startOff = i; break }
                }
            }
            val traceLen = 32
            val innerW = sw - 6
            var prevYa = midY
            var prevYb = midY
            for (i in 0 until innerW) {
                val idx = (startOff + (i * traceLen / innerW)).coerceIn(0, crtA.lastIndex)
                val ya = (midY - crtA[idx].coerceIn(-1.15f, 1.15f) * (sh / 2 - 8)).roundToInt().coerceIn(sy + 2, sy + sh - 3)
                val yb = (midY - crtB[idx].coerceIn(-1.15f, 1.15f) * (sh / 2 - 8)).roundToInt().coerceIn(sy + 2, sy + sh - 3)
                if (i > 0) {
                    px.line(sx + 2 + i, prevYb, sx + 3 + i, yb, Cart.lane(2), 1)
                    px.line(sx + 2 + i, prevYa, sx + 3 + i, ya, Cart.lane(0), 1)
                }
                prevYa = ya; prevYb = yb
            }
            px.text("A", sx + 4, sy + 4, Cart.lane(0))
            px.text("B", sx + 12, sy + 4, Cart.lane(2))
        }

        // Live Vpp telemetry inside CRT bottom edge
        val vppA = ((rp.session.telemetry.auxVal(m.id, 0) * 10f).roundToInt() / 10f)
        val vppB = ((rp.session.telemetry.auxVal(m.id, 1) * 10f).roundToInt() / 10f)
        px.text("A:${vppA}V", sx + 4, sy + sh - 9, Cart.lane(0))
        px.textRight("B:${vppB}V", sx + sw - 4, sy + sh - 9, Cart.lane(2))

        // Mode & Trig buttons + Time/Gain dials + Jacks
        if (wide) {
            rp.drawBtn(px, vp, m.id, 0, x + 8, y + 154, 62, 14, if (xyMode) "X-Y LISS" else "T-Y DUAL", xyMode, Cart.GOLD)
            rp.drawBtn(px, vp, m.id, 1, x + 8, y + 174, 62, 14, if (trigOn) "TRG:RISE" else "FREE RUN", trigOn, Cart.lane(6))

            rp.drawDial(px, vp, m.id, 0, "TIME", x + 98,  y + 176, 9, Cart.lane(6), nowMs)
            rp.drawDial(px, vp, m.id, 1, "GAIN", x + 134, y + 176, 9, Cart.lane(0), nowMs)

            rp.drawJack(px, vp, m.id, 0, false, "IN A", x + 176, y + 166, Cart.lane(0))
            rp.drawJack(px, vp, m.id, 1, false, "IN B", x + 218, y + 166, Cart.lane(2))
            rp.drawJack(px, vp, m.id, 0, true,  "TH A", x + 176, y + 200, Cart.FOG)
            rp.drawJack(px, vp, m.id, 1, true,  "TH B", x + 218, y + 200, Cart.FOG)
            return
        }

        rp.drawBtn(px, vp, m.id, 0, x + 7,  y + 124, 58, 13, if (xyMode) "X-Y LISS" else "T-Y DUAL", xyMode, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 1, x + 69, y + 124, 58, 13, if (trigOn) "TRG:RISE" else "FREE RUN", trigOn, Cart.lane(6))

        rp.drawDial(px, vp, m.id, 0, "TIME", x + 36, y + 158, 8, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 1, "GAIN", x + w - 36, y + 158, 8, Cart.lane(0), nowMs)

        val jy = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN A", x + 18, jy, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "IN B", x + 50, jy, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 0, true,  "TH A", x + 84, jy, Cart.FOG)
        rp.drawJack(px, vp, m.id, 1, true,  "TH B", x + 116, jy, Cart.FOG)
    }

    // ---- 28. COMP·1 (Window Comparator + Full/Half Rectifier) ----
    private fun drawCompRect(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val gt = rp.session.telemetry.auxVal(m.id, 0) >= 0.5f
        val win = rp.session.telemetry.auxVal(m.id, 1) >= 0.5f
        px.frame(x + 6, y + 16, w - 12, 18, Cart.INK, Cart.SLATE)
        px.rect(x + 10, y + 20, 26, 10, if (gt) Cart.lane(0) else Cart.DEEP)
        px.text("GT", x + 17, y + 22, if (gt) Cart.INK else Cart.FOG)
        px.rect(x + 44, y + 20, 30, 10, if (win) Cart.GOLD else Cart.DEEP)
        px.text("WIN", x + 49, y + 22, if (win) Cart.INK else Cart.FOG)

        rp.drawDial(px, vp, m.id, 0, "THRESH", x + w / 2, y + 58, 10, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 1, "WINDOW", x + w / 2, y + 102, 9, Cart.GOLD, nowMs)

        val jy1 = y + h - 82; val jy2 = y + h - 52; val jy3 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "INA", x + 24, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 1, false, "INB", x + w - 24, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  ">",   x + 18, jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, true,  "<",   x + 42, jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, true,  "WIN", x + 66, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, true,  "|A|", x + 24, jy3, Cart.lane(7))
        rp.drawJack(px, vp, m.id, 4, true,  "+A",  x + w - 24, jy3, Cart.lane(7))
    }

    // ---- 29. POL·2 (Dual Scaler / Polarizer + Sum/Diff) ----
    private fun drawPolScale(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val vA = (rp.session.telemetry.auxVal(m.id, 0) * 10f).roundToInt() / 10f
        val vB = (rp.session.telemetry.auxVal(m.id, 1) * 10f).roundToInt() / 10f
        px.frame(x + 6, y + 16, w - 12, 16, Cart.INK, Cart.SLATE)
        px.text("A:${vA}", x + 9, y + 21, if (vA >= 0f) Cart.lane(0) else Cart.ERROR)
        px.textRight("B:${vB}", x + w - 9, y + 21, if (vB >= 0f) Cart.lane(1) else Cart.ERROR)

        rp.drawDial(px, vp, m.id, 0, "GN·A", x + 23, y + 56, 8, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 1, "OF·A", x + w - 23, y + 56, 8, Cart.FOG, nowMs)
        rp.drawDial(px, vp, m.id, 2, "GN·B", x + 23, y + 100, 8, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 3, "OF·B", x + w - 23, y + 100, 8, Cart.FOG, nowMs)

        val jy1 = y + h - 82; val jy2 = y + h - 52; val jy3 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IA",  x + 22, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 1, false, "CVA", x + w - 22, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "IB",  x + 22, jy2, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 3, false, "CVB", x + w - 22, jy2, Cart.lane(2))

        rp.drawJack(px, vp, m.id, 0, true,  "OA",  x + 14, jy3, Cart.lane(7))
        rp.drawJack(px, vp, m.id, 1, true,  "OB",  x + 35, jy3, Cart.lane(7))
        rp.drawJack(px, vp, m.id, 2, true,  "SUM", x + 56, jy3, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, true,  "DIF", x + 76, jy3, Cart.lane(6))
    }

    // ---- 30. MIC·1 (Mic / Ext Input + Envelope Follower + Gate Extractor) ----
    private fun drawMicEnv(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val envV = rp.session.telemetry.auxVal(m.id, 0).coerceIn(0f, 10f)
        val gate = rp.session.telemetry.auxVal(m.id, 1) >= 0.5f
        val live = rp.session.doc.param(m.id, 4) >= 0.5f

        // Live envelope bar + gate indicator
        px.frame(x + 6, y + 16, w - 12, 20, Cart.INK, if (live) Cart.ERROR else Cart.SLATE)
        val barW = ((envV / 10f) * (w - 30)).roundToInt().coerceIn(0, w - 30)
        px.rect(x + 10, y + 21, w - 30, 10, Cart.DEEP)
        if (barW > 0) px.rect(x + 10, y + 21, barW, 10, if (gate) Cart.GOLD else Cart.lane(0))
        px.disc(x + w - 13, y + 26, 3, if (gate) Cart.ERROR else Cart.BAND)

        rp.drawBtn(px, vp, m.id, 0, x + 8, y + 40, w - 16, 13, if (live) "● MIC LIVE" else "MIC MUTED", live, Cart.ERROR)

        rp.drawDial(px, vp, m.id, 0, "GAIN", x + 24, y + 76, 8, Cart.ERROR, nowMs)
        rp.drawDial(px, vp, m.id, 3, "THR",  x + w - 24, y + 76, 8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 1, "ATK",  x + 24, y + 118, 8, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 2, "REL",  x + w - 24, y + 118, 8, Cart.lane(2), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "EXT", x + w / 2, jy1, Cart.FOG)
        rp.drawJack(px, vp, m.id, 0, true,  "AUD", x + 18, jy2, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 1, true,  "ENV", x + 45, jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, true,  "GAT", x + 72, jy2, Cart.GOLD)
    }
}
