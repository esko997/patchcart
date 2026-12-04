package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.Px
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Bespoke Cartridge pixel-art faceplates for all 9 Wave 7 modules (fixed 3U height = 228 px):
 * - SH·2, FDIV·2, ALU·8, RAIN·8, CLUD·1, GRAN·1, RESO·3, CHAO·1, TAPE·3
 */
internal object ModulePaintersV7 {

    fun drawBody(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        when (m.kind) {
            ModuleKind.CV_SH2    -> drawCvSh2(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.OSC_FDIV2 -> drawOscFdiv2(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.CV_ALU8   -> drawCvAlu8(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.FX_RAIN8  -> drawFxRain8(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.FX_CLUD1  -> drawFxClud1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.FX_GRAN1  -> drawFxGran1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VOX_RESO3 -> drawVoxReso3(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.MOD_CHAO1 -> drawModChao1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.FX_TAPE3  -> drawFxTape3(rp, px, vp, m, x, y, w, h, nowMs)
            else -> ModulePaintersV8.drawBody(rp, px, vp, m, x, y, w, h, nowMs)
        }
    }

    // ---- 76. SH·2 — Dedicated Dual Sample & Hold / Track & Hold ----
    private fun drawCvSh2(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val vA = rp.session.telemetry.auxVal(m.id, 0).coerceIn(-5f, 5f)
        val vB = rp.session.telemetry.auxVal(m.id, 1).coerceIn(-5f, 5f)
        val flA = rp.session.telemetry.auxVal(m.id, 2) > 0.25f
        val flB = rp.session.telemetry.auxVal(m.id, 3) > 0.25f
        val thA = rp.session.doc.param(m.id, 1) >= 0.5f
        val thB = rp.session.doc.param(m.id, 3) >= 0.5f

        // Live dual bipolar ±5V meter strip + sample flash LEDs
        val bx = x + 6; val by = y + 16; val bw = w - 12
        px.frame(bx, by, bw, 24, Cart.INK, Cart.SLATE)
        val midX = bx + bw / 2
        px.rect(midX, by + 2, 1, 20, Cart.BAND)
        val barA = ((vA / 5f) * (bw / 2 - 8)).roundToInt()
        if (barA >= 0) px.rect(midX, by + 4, barA.coerceAtLeast(2), 6, Cart.lane(4))
        else px.rect(midX + barA, by + 4, (-barA).coerceAtLeast(2), 6, Cart.lane(4))
        px.rect(bx + 3, by + 5, 4, 4, if (flA) Cart.WHITE else Cart.DEEP)

        val barB = ((vB / 5f) * (bw / 2 - 8)).roundToInt()
        if (barB >= 0) px.rect(midX, by + 14, barB.coerceAtLeast(2), 6, Cart.GOLD)
        else px.rect(midX + barB, by + 14, (-barB).coerceAtLeast(2), 6, Cart.GOLD)
        px.rect(bx + 3, by + 15, 4, 4, if (flB) Cart.WHITE else Cart.DEEP)

        rp.drawBtn(px, vp, m.id, 0, x + 6, y + 44, w - 12, 13, if (thA) "A: TRACK&HLD" else "A: SAMPLE&HLD", thA, Cart.lane(4))
        rp.drawDial(px, vp, m.id, 0, "SLW A", x + w / 2, y + 74, 8, Cart.lane(4), nowMs)

        rp.drawBtn(px, vp, m.id, 1, x + 6, y + 100, w - 12, 13, if (thB) "B: TRACK&HLD" else "B: SAMPLE&HLD", thB, Cart.GOLD)
        rp.drawDial(px, vp, m.id, 2, "SLW B", x + w / 2, y + 130, 8, Cart.GOLD, nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "INA", x + 15, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 1, false, "T.A", x + 36, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 2, false, "INB", x + 58, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "T.B", x + 79, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT A", x + 28, jy2, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 1, true,  "OUT B", x + w - 28, jy2, Cart.GOLD)
    }

    // ---- 77. FDIV·2 — Dual VC Frequency Divider & Undertone Generator ----
    private fun drawOscFdiv2(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(0)
        val mode = rp.session.doc.param(m.id, 5).roundToInt().coerceIn(0, 2)
        val effA = rp.session.telemetry.auxVal(m.id, 0).roundToInt().coerceIn(1, 16)
        val effB = rp.session.telemetry.auxVal(m.id, 1).roundToInt().coerceIn(1, 16)
        val modeLbls = arrayOf("MODE: AUDIO ±5V", "MODE: CLOCK 10V", "MODE: UNDERTONE")

        // Live /N ratio LED readout
        px.frame(x + 7, y + 16, w - 14, 16, Cart.INK, Cart.SLATE)
        px.text("A:/$effA", x + 12, y + 20, acc)
        px.textRight("B:/$effB", x + w - 12, y + 20, Cart.GOLD)

        rp.drawBtn(px, vp, m.id, 0, x + 7, y + 36, w - 14, 13, modeLbls[mode], true, acc)

        rp.drawDial(px, vp, m.id, 0, "DIV A", x + 28,     y + 72,  10, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "DIV B", x + w - 28, y + 72,  10, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "MIX A", x + 22,     y + 118, 7, acc, nowMs)
        rp.drawDial(px, vp, m.id, 4, "DRY",   x + w / 2,  y + 118, 7, Cart.FOG, nowMs)
        rp.drawDial(px, vp, m.id, 3, "MIX B", x + w - 22, y + 118, 7, Cart.GOLD, nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "INA", x + 16, jy1, acc)
        rp.drawJack(px, vp, m.id, 1, false, "CVA", x + 43, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, false, "INB", x + 70, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "CVB", x + 97, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "D.A", x + 16, jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "D.B", x + 43, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, true,  "MIX", x + 70, jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 3, true,  "XOR", x + 97, jy2, Cart.lane(2))
    }

    // ---- 78. ALU·8 — Patchable Analog & 8-Bit Computer / Rungler ALU ----
    private fun drawCvAlu8(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(6)
        val regBits = rp.session.telemetry.auxVal(m.id, 0).roundToInt() and 0xFF
        val op = rp.session.doc.param(m.id, 0).roundToInt().coerceIn(0, 5)

        // 8-LED Live ALU Bit Register
        val bx = x + 7; val by = y + 16; val bw = w - 14
        px.frame(bx, by, bw, 18, Cart.INK, Cart.SLATE)
        for (bit in 0 until 8) {
            val on = (regBits and (1 shl (7 - bit))) != 0
            val lx = bx + 5 + bit * 13
            px.rect(lx, by + 5, 9, 8, if (on) Cart.GOLD else Cart.DEEP)
            if (on) px.rect(lx + 2, by + 7, 5, 4, Cart.WHITE)
        }

        rp.drawBtn(px, vp, m.id, 0, x + 7, y + 38, w - 14, 13, "OP: ${ParamFormat.ALU8_OPS[op]}", true, acc)

        rp.drawDial(px, vp, m.id, 1, "BITS", x + 30,     y + 76,  9, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "THRS", x + w - 30, y + 76,  9, acc, nowMs)
        rp.drawDial(px, vp, m.id, 3, "CHAO", x + 30,     y + 120, 9, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 4, "GLD",  x + w - 30, y + 120, 9, Cart.lane(1), nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "INA", x + 18,  jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "INB", x + 48,  jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, false, "CLK", x + 78,  jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 3, false, "RST", x + 106, jy1, Cart.FOG)
        rp.drawJack(px, vp, m.id, 0, true,  "DAC", x + 14,  jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true,  "ALU", x + 38,  jy2, acc)
        rp.drawJack(px, vp, m.id, 2, true,  "A>B", x + 62,  jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 3, true,  "BIT", x + 86,  jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 4, true,  "CRY", x + 110, jy2, Cart.ERROR)
    }

    // ---- 79. RAIN·8 — 8-Tap Rhythmic Pitch & Comb Stereo Delay ----
    private fun drawFxRain8(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(5)
        val patIdx = rp.session.doc.param(m.id, 5).roundToInt().coerceIn(0, 5)
        val taps = 2 + rp.session.doc.param(m.id, 6).roundToInt().coerceIn(0, 6)
        val mode = rp.session.doc.param(m.id, 7).roundToInt().coerceIn(0, 2)
        val env = rp.session.telemetry.auxVal(m.id, 0).coerceIn(0f, 1f)

        // Visual 8-tap rhythm spacing bar graph!
        val pats = arrayOf(
            floatArrayOf(0.12f, 0.25f, 0.37f, 0.50f, 0.62f, 0.75f, 0.87f, 0.98f),
            floatArrayOf(0.12f, 0.31f, 0.50f, 0.62f, 0.81f, 0.91f, 0.95f, 0.99f),
            floatArrayOf(0.06f, 0.14f, 0.25f, 0.39f, 0.55f, 0.72f, 0.88f, 0.99f),
            floatArrayOf(0.26f, 0.48f, 0.66f, 0.80f, 0.89f, 0.94f, 0.97f, 0.99f),
            floatArrayOf(0.04f, 0.10f, 0.18f, 0.29f, 0.43f, 0.60f, 0.79f, 0.98f),
            floatArrayOf(0.12f, 0.25f, 0.37f, 0.50f, 0.62f, 0.75f, 0.87f, 0.98f),
        )
        if (m.isWideActive()) {
            // Studio Wide Mode (264 px): large 8-tap timeline + direct 1-tap pattern/mode/tap pills + single roomy dial & jack rows!
            val bx = x + 6; val by = y + 16; val bw = w - 12; val bh = 44
            px.frame(bx, by, bw, bh, Cart.INK, if (mode == 2) Cart.lane(6) else acc)
            for (q in 1..3) {
                val qx = bx + (bw * q) / 4
                px.rect(qx, by + 2, 1, bh - 4, Cart.DEEP)
            }
            for (t in 0 until 8) {
                val tx = bx + 6 + (pats[patIdx][t] * (bw - 18)).roundToInt()
                val active = t < taps
                val th = if (active) ((1f - t * 0.08f) * (20f + env * 12f)).roundToInt().coerceIn(8, 32) else 4
                val col = when {
                    !active -> Cart.BAND
                    mode == 2 -> Cart.lane(6)
                    (t and 1) == 0 -> acc
                    else -> Cart.GOLD
                }
                px.rect(tx, by + bh - 10 - th, 6, th, col)
                if (active) px.rect(tx, by + bh - 10 - th, 6, 2, Cart.WHITE)
                px.textCenter("${t + 1}", tx + 3, by + bh - 8, if (active) Cart.BONE else Cart.FOG)
            }
            px.text(ParamFormat.RAIN8_PATS[patIdx], bx + 4, by + 3, acc)
            px.textRight("${ParamFormat.RAIN8_MODES[mode]} · ${taps}TP", bx + bw - 4, by + 3, Cart.GOLD)

            // Direct 6 rhythm pattern pills (sub 10..15)
            val shortPats = arrayOf("EVEN", "EUCL", "BOUN", "ACCL", "DECL", "PING")
            for (pi in 0 until 6) {
                rp.drawBtn(px, vp, m.id, 10 + pi, x + 7 + pi * 42, y + 63, 40, 12, shortPats[pi], patIdx == pi, acc)
            }
            // Direct 3 engine mode pills (sub 20..22) + 7 direct tap-count pills (sub 30..36)
            for (mi in 0 until 3) {
                val mCol = if (mi == 2) Cart.lane(6) else if (mi == 1) Cart.lane(2) else acc
                rp.drawBtn(px, vp, m.id, 20 + mi, x + 7 + mi * 36, y + 79, 34, 12, ParamFormat.RAIN8_MODES[mi], mode == mi, mCol)
            }
            for (ti in 0 until 7) {
                rp.drawBtn(px, vp, m.id, 30 + ti, x + 123 + ti * 19, y + 79, 17, 12, "${ti + 2}", taps == ti + 2, Cart.GOLD)
            }

            // Roomy single studio row of 5 large knobs
            rp.drawDial(px, vp, m.id, 0, "TIME", x + 30,  y + 124, 10, acc, nowMs)
            rp.drawDial(px, vp, m.id, 1, "FDBK", x + 81,  y + 124, 10, Cart.GOLD, nowMs)
            rp.drawDial(px, vp, m.id, 2, "PTCH", x + 132, y + 124, 10, Cart.lane(6), nowMs)
            rp.drawDial(px, vp, m.id, 3, "TILT", x + 183, y + 124, 10, Cart.lane(1), nowMs)
            rp.drawDial(px, vp, m.id, 4, "MIX",  x + 234, y + 124, 10, Cart.BONE, nowMs)

            // Clean studio jack bay
            val jy = y + h - 34
            rp.drawJack(px, vp, m.id, 0, false, "INL",  x + 24,  jy, Cart.lane(0))
            rp.drawJack(px, vp, m.id, 1, false, "INR",  x + 58,  jy, Cart.lane(0))
            rp.drawJack(px, vp, m.id, 2, false, "CLK",  x + 92,  jy, Cart.lane(3))
            rp.drawJack(px, vp, m.id, 3, false, "T.CV", x + 126, jy, acc)
            rp.drawJack(px, vp, m.id, 4, false, "F.CV", x + 160, jy, Cart.GOLD)
            px.rect(x + 182, jy - 12, 1, 26, Cart.SLATE)
            rp.drawJack(px, vp, m.id, 0, true,  "OUTL", x + 204, jy, acc)
            rp.drawJack(px, vp, m.id, 1, true,  "OUTR", x + 240, jy, acc)
            return
        }

        val bx = x + 6; val by = y + 16; val bw = w - 12; val bh = 22
        px.frame(bx, by, bw, bh, Cart.INK, Cart.SLATE)
        for (t in 0 until taps) {
            val tx = bx + 4 + (pats[patIdx][t] * (bw - 10)).roundToInt()
            val th = ((1f - t * 0.08f) * (10f + env * 7f)).roundToInt().coerceIn(4, 16)
            val col = if (mode == 2) Cart.lane(6) else if ((t and 1) == 0) acc else Cart.GOLD
            px.rect(tx, by + bh - 3 - th, 3, th, col)
        }

        // 3 top mode buttons: PATTERN, TAPS, ECHO/COMB/FRZ
        rp.drawBtn(px, vp, m.id, 0, x + 6,  y + 41, 50, 12, ParamFormat.RAIN8_PATS[patIdx], true, acc)
        rp.drawBtn(px, vp, m.id, 1, x + 58, y + 41, 34, 12, "${taps}TP", true, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 2, x + 94, y + 41, 44, 12, ParamFormat.RAIN8_MODES[mode], mode > 0, if (mode == 2) Cart.lane(6) else Cart.lane(2))

        // 5 dials (3 top, 2 bottom)
        rp.drawDial(px, vp, m.id, 0, "TIME", x + 26,     y + 76,  8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "FDBK", x + w / 2,  y + 76,  8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "PTCH", x + w - 26, y + 76,  8, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 3, "TILT", x + 44,     y + 118, 8, Cart.lane(1), nowMs)
        rp.drawDial(px, vp, m.id, 4, "MIX",  x + w - 44, y + 118, 8, Cart.BONE, nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "INL", x + 16,  jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "INR", x + 44,  jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 2, false, "CLK", x + 72,  jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 3, false, "T.CV",x + 100, jy1, acc)
        rp.drawJack(px, vp, m.id, 4, false, "F.CV",x + 128, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 0, true,  "OUT L", x + 46, jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "OUT R", x + w - 46, jy2, acc)
    }

    // ---- 80. CLUD·1 — Fully VC-able Shimmer & Freeze Cloud Reverb ----
    private fun drawFxClud1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(6)
        val frz = rp.session.doc.param(m.id, 5) >= 0.5f

        rp.drawBtn(px, vp, m.id, 0, x + 8, y + 16, w - 16, 14, if (frz) "★ CLOUD FROZEN ★" else "FREEZE CLOUD", frz, if (frz) Cart.GOLD else acc)

        rp.drawDial(px, vp, m.id, 0, "SIZE", x + 26,     y + 54,  9, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "DEC",  x + w / 2,  y + 54,  9, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "SHIM", x + w - 26, y + 54,  9, Cart.lane(5), nowMs)
        rp.drawDial(px, vp, m.id, 3, "DAMP", x + 38,     y + 102, 8, Cart.FOG, nowMs)
        rp.drawDial(px, vp, m.id, 4, "MIX",  x + w - 38, y + 102, 8, Cart.BONE, nowMs)

        val jy1 = y + h - 78; val jy2 = y + h - 50; val jy3 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "INL", x + 22,     jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "INR", x + w / 2,  jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 5, false, "FRZ", x + w - 22, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, false, "SZ.C", x + 22,     jy2, acc)
        rp.drawJack(px, vp, m.id, 3, false, "DC.C", x + w / 2,  jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 4, false, "SH.C", x + w - 22, jy2, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT L", x + 38, jy3, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "OUT R", x + w - 38, jy3, acc)
    }

    // ---- 81. GRAN·1 — Live Granular Micro-Looper & Texture Cloud ----
    private fun drawFxGran1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(1)
        val frz = rp.session.doc.param(m.id, 5) >= 0.5f
        val wrPos = rp.session.telemetry.auxVal(m.id, 0).coerceIn(0f, 1f)
        val grains = rp.session.telemetry.auxVal(m.id, 1).roundToInt().coerceIn(0, 8)
        val lookback = rp.session.doc.param(m.id, 0).coerceIn(0f, 1f)

        // Live granular capture buffer bar + playhead + grain dots!
        val bx = x + 6; val by = y + 16; val bw = w - 12; val bh = 18
        px.frame(bx, by, bw, bh, Cart.INK, if (frz) Cart.GOLD else Cart.SLATE)
        val wx = bx + 3 + (wrPos * (bw - 6)).roundToInt()
        px.rect(wx, by + 2, 2, bh - 4, if (frz) Cart.ERROR else Cart.lane(0))
        val gxPos = ((wrPos - lookback + 1f) % 1f)
        val gx = bx + 3 + (gxPos * (bw - 6)).roundToInt()
        px.rect(gx - 2, by + 4, 5, bh - 8, Cart.GOLD)
        for (i in 0 until grains) {
            val ox = bx + 4 + (((gxPos + i * 0.07f) % 1f) * (bw - 8)).roundToInt()
            px.rect(ox, by + 3 + (i % 3) * 4, 2, 2, acc)
        }

        rp.drawBtn(px, vp, m.id, 0, x + 7, y + 38, w - 14, 12, if (frz) "FROZEN ($grains GRN)" else "FREEZE ($grains GRN)", frz, Cart.GOLD)

        rp.drawDial(px, vp, m.id, 0, "POS",  x + 26,     y + 74,  8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 1, "SIZE", x + w / 2,  y + 74,  8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 2, "DENS", x + w - 26, y + 74,  8, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 3, "PTCH", x + 38,     y + 118, 8, Cart.lane(5), nowMs)
        rp.drawDial(px, vp, m.id, 4, "MIX",  x + w - 38, y + 118, 8, Cart.BONE, nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "INL", x + 15, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "INR", x + 38, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 2, false, "POS", x + 61, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "PTC", x + 84, jy1, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 4, false, "FRZ", x + 107,jy1, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 0, true,  "OUT L", x + 38, jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "OUT R", x + w - 38, jy2, acc)
    }

    // ---- 82. RESO·3 — Sympathetic Triple Modal Physical Resonator ----
    private fun drawVoxReso3(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(0)
        val model = rp.session.doc.param(m.id, 5).roundToInt().coerceIn(0, 2)
        val str = rp.session.doc.param(m.id, 1).coerceIn(0f, 1f)
        val brt = rp.session.doc.param(m.id, 2).coerceIn(0f, 1f)

        // 8-mode harmonic spectrum strip!
        val bx = x + 6; val by = y + 16; val bw = w - 12; val bh = 18
        px.frame(bx, by, bw, bh, Cart.INK, Cart.SLATE)
        for (i in 0 until 8) {
            val mx = bx + 6 + i * 13
            val mh = (4 + (1f - i * 0.08f * (1.2f - brt)) * 10f).roundToInt().coerceIn(3, 13)
            val col = if ((i and 1) == 0) acc else Cart.GOLD
            px.rect(mx, by + bh - 2 - mh, 7, mh, if (str > 0.6f && i > 3) Cart.lane(6) else col)
        }

        rp.drawBtn(px, vp, m.id, 0, x + 7, y + 38, w - 14, 12, "MOD: ${ParamFormat.RESO3_MODELS[model]}", true, acc)

        rp.drawDial(px, vp, m.id, 0, "TUNE", x + 26,     y + 74,  8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "STRC", x + w / 2,  y + 74,  8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "BRGT", x + w - 26, y + 74,  8, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 3, "DAMP", x + 38,     y + 118, 8, Cart.lane(5), nowMs)
        rp.drawDial(px, vp, m.id, 4, "POS",  x + w - 38, y + 118, 8, Cart.BONE, nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "EXC", x + 18,  jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 1, false, "V/O", x + 46,  jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 2, false, "STR", x + 75,  jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "BRT", x + 104, jy1, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 0, true,  "ODD L",  x + 36, jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "EVEN R", x + w - 36, jy2, Cart.GOLD)
    }

    // ---- 83. CHAO·1 — 3D Strange Attractor Chaos Modulator ----
    private fun drawModChao1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(2)
        val att = rp.session.doc.param(m.id, 3).roundToInt().coerceIn(0, 2)
        val xn = rp.session.telemetry.auxVal(m.id, 0).coerceIn(-1f, 1f)
        val yn = rp.session.telemetry.auxVal(m.id, 1).coerceIn(-1f, 1f)
        val zn = rp.session.telemetry.auxVal(m.id, 2).coerceIn(0f, 1f)

        // Live 3D Strange Attractor Butterfly Scope!
        val sx = x + 7; val sy = y + 16; val sw = w - 14; val sh = 38
        px.frame(sx, sy, sw, sh, Cart.INK, Cart.SLATE)
        val midX = sx + sw / 2; val midY = sy + sh / 2
        px.rect(midX, sy + 2, 1, sh - 4, Cart.BAND)
        px.rect(sx + 2, midY, sw - 4, 1, Cart.BAND)
        // Stylized faint figure-8 attractor wings behind live glowing orbit dot
        for (i in 0 until 20) {
            val t = i * (2f * PI.toFloat() / 20f)
            val wx = midX + (sin(t) * (sw * 0.36f)).roundToInt()
            val wy = midY + (sin(t * 2f) * (sh * 0.28f)).roundToInt()
            px.rect(wx, wy, 1, 1, Cart.SLATE)
        }
        val dotX = (midX + xn * (sw / 2 - 5)).roundToInt().coerceIn(sx + 3, sx + sw - 4)
        val dotY = (midY - yn * (sh / 2 - 5)).roundToInt().coerceIn(sy + 3, sy + sh - 4)
        px.disc(dotX, dotY, 3, Cart.mix(acc, Cart.GOLD, zn))
        px.rect(dotX, dotY, 1, 1, Cart.WHITE)

        rp.drawBtn(px, vp, m.id, 0, x + 7, y + 58, w - 14, 12, ParamFormat.CHAO1_ATTS[att], true, acc)

        rp.drawDial(px, vp, m.id, 0, "SPD",  x + 28,     y + 92,  9, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "CHAO", x + w - 28, y + 92,  9, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "SCAL", x + w / 2,  y + 132, 8, Cart.lane(6), nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "SPD", x + 22, jy1, acc)
        rp.drawJack(px, vp, m.id, 1, false, "CHS", x + 56, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, false, "RST", x + 90, jy1, Cart.FOG)
        rp.drawJack(px, vp, m.id, 0, true,  "X",   x + 16, jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "Y",   x + 43, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, true,  "Z",   x + 70, jy2, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 3, true,  "TRG", x + 97, jy2, Cart.lane(3))
    }

    // ---- 84. TAPE·3 — Stereo Ensemble Chorus & VHS Tape Wobble ----
    private fun drawFxTape3(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(5)
        val mode = rp.session.doc.param(m.id, 5).roundToInt().coerceIn(0, 2)

        // Retro animated cassette / VHS dual-reel window!
        val sx = x + 7; val sy = y + 16; val sw = w - 14; val sh = 20
        px.frame(sx, sy, sw, sh, Cart.INK, Cart.SLATE)
        val ang = if (px.full) (nowMs % 4000L) * 0.004f else 0f
        for (reel in 0..1) {
            val rx = if (reel == 0) sx + 22 else sx + sw - 22
            val ry = sy + 10
            px.ring(rx, ry, 6, acc)
            px.line(rx, ry, rx + (cos(ang) * 5f).roundToInt(), ry + (sin(ang) * 5f).roundToInt(), Cart.GOLD, 1)
        }
        px.rect(sx + 30, sy + 9, sw - 60, 2, Cart.FOG)

        rp.drawBtn(px, vp, m.id, 0, x + 7, y + 39, w - 14, 12, "MODE: ${ParamFormat.TAPE3_MODES[mode]}", true, acc)

        rp.drawDial(px, vp, m.id, 0, "RATE", x + 26,     y + 74,  8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "DPTH", x + w / 2,  y + 74,  8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "WOBL", x + w - 26, y + 74,  8, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 3, "WARM", x + 36,     y + 118, 8, Cart.lane(3), nowMs)
        rp.drawDial(px, vp, m.id, 4, "MIX",  x + w - 36, y + 118, 8, Cart.BONE, nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "INL", x + 17,  jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "INR", x + 45,  jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 2, false, "RT.C",x + 73,  jy1, acc)
        rp.drawJack(px, vp, m.id, 3, false, "WB.C",x + 101, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT L", x + 36, jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "OUT R", x + w - 36, jy2, acc)
    }
}
