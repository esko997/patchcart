package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.Px
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Bespoke Cartridge pixel-art faceplates for Phase 2 (`DSK·4`) and all 9 Wave 8 modules (3U = 228 px):
 * - DSK·4, FUNC·4, MSEG·1, VCA·4, DYN·2, WAVE·1, HARM·8, VOC·8, DRIV·1, FLNG·1
 */
internal object ModulePaintersV8 {

    fun drawBody(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        when (m.kind) {
            ModuleKind.PLAY_DSK4 -> drawPlayDsk4(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.ENV_FUNC4 -> drawEnvFunc4(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.ENV_MSEG1 -> drawEnvMseg1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.MOD_VCA4  -> drawModVca4(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.FX_DYN2   -> drawFxDyn2(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.OSC_WAVE1 -> drawOscWave1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.OSC_HARM8 -> drawOscHarm8(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.FX_VOC8   -> drawFxVoc8(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.FX_DRIV1  -> drawFxDriv1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.FX_FLNG1  -> drawFxFlng1(rp, px, vp, m, x, y, w, h, nowMs)
            else -> ModulePaintersV9.drawBody(rp, px, vp, m, x, y, w, h, nowMs)
        }
    }

    // ---- 85. DSK·4 — 4-Ch Mixing Desk Bridge & Aux Send/Return ----
    private fun drawPlayDsk4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val bank = rp.session.doc.param(m.id, 0).roundToInt().coerceIn(0, 4)
        val bankName = ParamFormat.DSK4_BANKS[bank]
        rp.drawBtn(px, vp, m.id, 0, x + 5, y + 18, w - 10, 15, bankName, true, Cart.GOLD)

        // Live 4-channel mini VU bridge monitor
        val bx = x + 6; val by = y + 38; val bw = w - 12; val bh = 46
        px.frame(bx, by, bw, bh, Cart.INK, Cart.SLATE)
        val colW = (bw - 8) / 4
        for (i in 0 until 4) {
            val ch = if (bank < 4) bank * 4 + i else i
            val pk = if (bank < 4) rp.session.telemetry.deskPeak.getOrElse(ch) { 0f }
                     else (abs(rp.session.telemetry.inPeak(m.id, i)) / 5f).coerceIn(0f, 1f)
            val barH = (pk.coerceIn(0f, 1f) * (bh - 14)).roundToInt()
            val rx = bx + 4 + i * colW
            px.rect(rx + 2, by + 4, colW - 4, bh - 14, Cart.DEEP)
            if (barH > 0) {
                val col = if (pk > 0.85f) Cart.ERROR else if (pk > 0.6f) Cart.GOLD else Cart.lane(0)
                px.rect(rx + 2, by + 4 + (bh - 14 - barH), colW - 4, barH, col)
            }
            val tag = if (bank < 4) "${bank * 4 + i + 1}" else arrayOf("AL", "AR", "BL", "BR")[i]
            px.textCenter(tag, rx + colW / 2, by + bh - 8, Cart.FOG)
        }

        // Direct hint pill to open the console
        px.textCenter("→ DESK (F4)", x + w / 2, y + 90, Cart.GOLD)
        px.textCenter(if (bank < 4) "SEND TO STRIPS" else "AUX A/B RETURN", x + w / 2, y + 101, Cart.FOG)

        val inLabels = if (bank < 4) {
            val b = bank * 4 + 1
            arrayOf("C$b", "C${b + 1}", "C${b + 2}", "C${b + 3}")
        } else {
            arrayOf("RAL", "RAR", "RBL", "RBR")
        }
        val xs = col4(x, w)
        for (i in 0 until 4) rp.drawJack(px, vp, m.id, i, false, inLabels[i], xs[i], y + 132, Cart.GOLD)
        px.textCenter("AUX SENDS OUT", x + w / 2, y + 160, Cart.lane(5))
        val outLabels = arrayOf("SAL", "SAR", "SBL", "SBR")
        for (i in 0 until 4) rp.drawJack(px, vp, m.id, i, true, outLabels[i], xs[i], y + 186, if (i < 2) Cart.lane(5) else Cart.lane(1))
    }

    // ---- 86. FUNC·4 — 4-Ch Analog Function Computer ----
    private fun drawEnvFunc4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val v1 = (rp.session.telemetry.auxVal(m.id, 0) / 10f).coerceIn(0f, 1f)
        val v4 = (rp.session.telemetry.auxVal(m.id, 1) / 10f).coerceIn(0f, 1f)
        val cyc1 = rp.session.doc.param(m.id, 3) >= 0.5f
        val cyc4 = rp.session.doc.param(m.id, 7) >= 0.5f

        // Dual live Ch1 & Ch4 function-level meters + EOR/EOC LEDs
        val bx = x + 6; val by = y + 16; val bw = w - 12
        px.frame(bx, by, bw, 16, Cart.INK, Cart.SLATE)
        val half = (bw - 10) / 2
        px.rect(bx + 3, by + 4, half, 8, Cart.DEEP)
        px.rect(bx + 3, by + 4, (v1 * half).roundToInt().coerceAtLeast(1), 8, Cart.lane(2))
        px.rect(bx + bw - 3 - half, by + 4, half, 8, Cart.DEEP)
        px.rect(bx + bw - 3 - half, by + 4, (v4 * half).roundToInt().coerceAtLeast(1), 8, Cart.GOLD)

        val c1 = x + 20; val c2 = x + 56; val c3 = x + 94; val c4 = x + 130
        rp.drawDial(px, vp, m.id, 0, "RIS1", c1, y + 46, 6, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 8, "ATN1", c2, y + 46, 6, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 9, "ATN2", c3, y + 46, 6, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 4, "RIS4", c4, y + 46, 6, Cart.GOLD, nowMs)

        rp.drawDial(px, vp, m.id, 1, "FAL1", c1, y + 73, 6, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 2, "CRV1", c2, y + 73, 6, Cart.lane(4), nowMs)
        rp.drawDial(px, vp, m.id, 6, "CRV4", c3, y + 73, 6, Cart.lane(4), nowMs)
        rp.drawDial(px, vp, m.id, 5, "FAL4", c4, y + 73, 6, Cart.GOLD, nowMs)

        rp.drawBtn(px, vp, m.id, 0, x + 6, y + 95, 30, 14, "CYC", cyc1, Cart.lane(2))
        rp.drawDial(px, vp, m.id, 10, "ATN3", c2, y + 101, 6, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 11, "ATN4", c3, y + 101, 6, Cart.BONE, nowMs)
        rp.drawBtn(px, vp, m.id, 1, x + w - 36, y + 95, 30, 14, "CYC", cyc4, Cart.GOLD)

        // Jacks: 8 inputs + 7 outputs in 3 crisp 5-column rows
        val xs5 = colN(x, w, 5)
        rp.drawJack(px, vp, m.id, 0, false, "TR1", xs5[0], y + 132, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "SG1", xs5[1], y + 132, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "BT1", xs5[2], y + 132, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 3, false, "IN2", xs5[3], y + 132, Cart.BONE)
        rp.drawJack(px, vp, m.id, 4, false, "IN3", xs5[4], y + 132, Cart.BONE)

        rp.drawJack(px, vp, m.id, 5, false, "TR4", xs5[0], y + 162, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 6, false, "SG4", xs5[1], y + 162, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 7, false, "BT4", xs5[2], y + 162, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "O.1", xs5[3], y + 162, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 1, true,  "O.4", xs5[4], y + 162, Cart.GOLD)

        rp.drawJack(px, vp, m.id, 2, true,  "EOR", xs5[0], y + 194, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 3, true,  "EOC", xs5[1], y + 194, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 4, true,  "SUM", xs5[2], y + 194, Cart.WHITE)
        rp.drawJack(px, vp, m.id, 5, true,  "INV", xs5[3], y + 194, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 6, true,  "OR",  xs5[4], y + 194, Cart.GOLD)
    }

    // ---- 87. MSEG·1 — 6-Stage Looping & Bouncing-Ball Envelope ----
    private fun drawEnvMseg1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dly = rp.session.doc.param(m.id, 0)
        val atk = rp.session.doc.param(m.id, 1)
        val hld = rp.session.doc.param(m.id, 2)
        val dec = rp.session.doc.param(m.id, 3)
        val sus = rp.session.doc.param(m.id, 4)
        val rel = rp.session.doc.param(m.id, 5)
        val mode = rp.session.doc.param(m.id, 6).roundToInt().coerceIn(0, 2)
        val liveLvl = rp.session.telemetry.auxVal(m.id, 1).coerceIn(0f, 1f)

        // Contour OLED
        val sx = x + 6; val sy = y + 16; val sw = w - 12; val sh = 34
        px.frame(sx, sy, sw, sh, Cart.INK, Cart.SLATE)
        val bot = sy + sh - 4
        val top = sy + 4
        val span = (bot - top).toFloat()
        if (mode == 2) {
            // Bouncing-ball physics contour preview
            var bx = sx + 4
            var amp = 1.0f
            while (bx < sx + sw - 6 && amp > 0.1f) {
                val segW = (24f * amp * (0.4f + dec * 0.8f)).roundToInt().coerceAtLeast(4)
                val peakY = (bot - amp * span).roundToInt()
                val midX = (bx + segW / 3).coerceAtMost(sx + sw - 4)
                val endX = (bx + segW).coerceAtMost(sx + sw - 4)
                px.line(bx, bot, midX, peakY, Cart.GOLD, 1)
                px.line(midX, peakY, endX, bot, Cart.lane(2), 1)
                bx = endX
                amp *= 0.68f
            }
        } else {
            val total = (0.15f + dly + atk + hld + dec + 0.35f + rel).coerceAtLeast(0.5f)
            val usable = (sw - 8).toFloat()
            val x0 = sx + 4
            val x1 = x0 + (dly / total * usable).roundToInt()
            val x2 = x1 + ((atk + 0.08f) / total * usable).roundToInt()
            val x3 = x2 + (hld / total * usable).roundToInt()
            val x4 = x3 + ((dec + 0.08f) / total * usable).roundToInt()
            val x5 = x4 + (0.28f / total * usable).roundToInt()
            val x6 = (sx + sw - 4)
            val susY = (bot - sus * span).roundToInt()
            px.line(x0, bot, x1, bot, Cart.FOG, 1)
            px.line(x1, bot, x2, top, Cart.GOLD, 1)
            px.line(x2, top, x3, top, Cart.lane(2), 1)
            px.line(x3, top, x4, susY, Cart.lane(2), 1)
            px.line(x4, susY, x5, susY, Cart.lane(6), 1)
            px.line(x5, susY, x6, bot, Cart.lane(2), 1)
        }
        // Live level bar on right rim of contour display
        val lvH = (liveLvl * (sh - 6)).roundToInt()
        if (lvH > 0) px.rect(sx + sw - 4, bot - lvH, 2, lvH, Cart.WHITE)

        rp.drawBtn(px, vp, m.id, 0, x + 6, y + 54, w - 12, 13, "MODE: ${ParamFormat.MSEG1_MODES[mode]}", mode > 0, Cart.GOLD)

        val xs4 = col4(x, w)
        rp.drawDial(px, vp, m.id, 0, "DLY", xs4[0], y + 83, 6, Cart.FOG, nowMs)
        rp.drawDial(px, vp, m.id, 1, "ATK", xs4[1], y + 83, 6, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "HLD", xs4[2], y + 83, 6, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 3, "DEC", xs4[3], y + 83, 6, Cart.lane(2), nowMs)

        val xs3 = col3(x, w)
        rp.drawDial(px, vp, m.id, 4, "SUS", xs3[0], y + 114, 7, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 5, "REL", xs3[1], y + 114, 7, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 7, "CRV", xs3[2], y + 114, 7, Cart.lane(4), nowMs)

        rp.drawJack(px, vp, m.id, 0, false, "GAT", xs4[0], y + 150, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "SPD", xs4[1], y + 150, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, false, "DEC", xs4[2], y + 150, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 3, false, "RST", xs4[3], y + 150, Cart.lane(3))

        rp.drawJack(px, vp, m.id, 0, true, "ENV", xs3[0], y + 188, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true, "INV", xs3[1], y + 188, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 2, true, "EOC", xs3[2], y + 188, Cart.lane(3))
    }

    // ---- 88. VCA·4 — Quad Cascading VCA & Mixer ----
    private fun drawModVca4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        // 4 live VCA activity bars + cascading mix arrow legend
        val bx = x + 6; val by = y + 16; val bw = w - 12
        px.frame(bx, by, bw, 18, Cart.INK, Cart.SLATE)
        val segW = (bw - 8) / 4
        for (i in 0 until 4) {
            val pk = (abs(rp.session.telemetry.outPeak(m.id, i)) / 5f).coerceIn(0f, 1f)
            val rx = bx + 4 + i * segW
            px.rect(rx + 1, by + 3, segW - 3, 6, Cart.DEEP)
            val fw = (pk * (segW - 3)).roundToInt()
            if (fw > 0) px.rect(rx + 1, by + 3, fw, 6, if (i == 3) Cart.GOLD else Cart.lane(4))
            px.textCenter(if (i == 3) "MIX" else "${i + 1}→", rx + segW / 2, by + 11, Cart.FOG)
        }

        val xs4 = col4(x, w)
        rp.drawDial(px, vp, m.id, 0, "LV1", xs4[0], y + 50, 6, Cart.lane(4), nowMs)
        rp.drawDial(px, vp, m.id, 1, "LV2", xs4[1], y + 50, 6, Cart.lane(4), nowMs)
        rp.drawDial(px, vp, m.id, 2, "LV3", xs4[2], y + 50, 6, Cart.lane(4), nowMs)
        rp.drawDial(px, vp, m.id, 3, "LV4", xs4[3], y + 50, 6, Cart.GOLD, nowMs)

        rp.drawDial(px, vp, m.id, 4, "LIN↔EXP", x + w / 2, y + 84, 8, Cart.BONE, nowMs)

        for (i in 0 until 4) rp.drawJack(px, vp, m.id, i * 2, false, "I${i + 1}", xs4[i], y + 120, Cart.lane(0))
        for (i in 0 until 4) rp.drawJack(px, vp, m.id, i * 2 + 1, false, "C${i + 1}", xs4[i], y + 154, Cart.lane(4))
        for (i in 0 until 4) rp.drawJack(px, vp, m.id, i, true, if (i == 3) "MIX" else "O${i + 1}", xs4[i], y + 190, if (i == 3) Cart.GOLD else Cart.lane(4))
    }

    // ---- 89. DYN·2 — Sidechain Bus Compressor + DJ Performance Isolator ----
    private fun drawFxDyn2(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val gr = rp.session.telemetry.auxVal(m.id, 0).coerceIn(0f, 1f)
        val kLo = rp.session.doc.param(m.id, 5) >= 0.5f
        val kMd = rp.session.doc.param(m.id, 6) >= 0.5f
        val kHi = rp.session.doc.param(m.id, 7) >= 0.5f

        // Gain Reduction LED meter (lights right-to-left like classic studio bus comp!)
        val gx = x + 6; val gy = y + 16; val gw = w - 12
        px.frame(gx, gy, gw, 17, Cart.INK, Cart.SLATE)
        px.text("GR", gx + 3, gy + 5, Cart.FOG)
        val segs = 10
        val segArea = gw - 22
        val lit = (gr * segs * 1.4f).roundToInt().coerceIn(0, segs)
        for (i in 0 until segs) {
            val sx = gx + gw - 4 - ((i + 1) * segArea) / segs
            val sw = (segArea / segs - 1).coerceAtLeast(3)
            val col = when {
                i >= lit -> Cart.DEEP
                i >= 7 -> Cart.ERROR
                i >= 4 -> Cart.GOLD
                else -> Cart.lane(3)
            }
            px.rect(sx, gy + 4, sw, 9, col)
        }

        val xs4 = col4(x, w)
        rp.drawDial(px, vp, m.id, 0, "THR", xs4[0], y + 50, 6, Cart.lane(3), nowMs)
        rp.drawDial(px, vp, m.id, 1, "RAT", xs4[1], y + 50, 6, Cart.lane(3), nowMs)
        rp.drawDial(px, vp, m.id, 2, "REL", xs4[2], y + 50, 6, Cart.lane(3), nowMs)
        rp.drawDial(px, vp, m.id, 3, "MKP", xs4[3], y + 50, 6, Cart.GOLD, nowMs)

        // Hero DJ LP <-> OPEN <-> HP Sweep dial
        rp.drawDial(px, vp, m.id, 4, "DJ LP↔HP", x + w / 2, y + 84, 9, Cart.GOLD, nowMs)

        // 3 DJ Isolator Band Kill buttons
        val kbW = (w - 16) / 3
        rp.drawBtn(px, vp, m.id, 0, x + 5, y + 111, kbW, 13, "K·LO", kLo, Cart.ERROR)
        rp.drawBtn(px, vp, m.id, 1, x + 8 + kbW, y + 111, kbW, 13, "K·MD", kMd, Cart.ERROR)
        rp.drawBtn(px, vp, m.id, 2, x + 11 + kbW * 2, y + 111, kbW, 13, "K·HI", kHi, Cart.ERROR)

        rp.drawJack(px, vp, m.id, 0, false, "INL", xs4[0], y + 150, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "INR", xs4[1], y + 150, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 2, false, "KEY", xs4[2], y + 150, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 3, false, "SWP", xs4[3], y + 150, Cart.GOLD)

        rp.drawJack(px, vp, m.id, 0, true, "OUTL", x + w / 3, y + 188, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true, "OUTR", x + (w * 2) / 3, y + 188, Cart.GOLD)
    }

    // ---- 90. WAVE·1 — Morphing 8-Bank Wavetable & Spectral Oscillator ----
    private fun drawOscWave1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val morph = rp.session.doc.param(m.id, 1).coerceIn(0f, 1f)
        val fold = rp.session.doc.param(m.id, 2).coerceIn(0f, 1f)
        val bank = rp.session.doc.param(m.id, 4).roundToInt().coerceIn(0, 7)

        // Real-time wavetable visualizer matching C++ bank math!
        val sx = x + 6; val sy = y + 16; val sw = w - 12; val sh = 34
        px.frame(sx, sy, sw, sh, Cart.INK, Cart.lane(0))
        val midY = sy + sh / 2
        px.rect(sx + 2, midY, sw - 4, 1, Cart.BAND)
        var prevY = midY
        for (i in 0 until sw - 4) {
            val ph = i.toFloat() / (sw - 4).toFloat()
            val p = ph * (2.0 * PI)
            var v = when (bank) {
                0 -> {
                    val s0 = sin(p).toFloat()
                    val s1 = 2f * ph - 1f
                    val s2 = if (ph < 0.15f + morph * 0.35f) 0.9f else -0.9f
                    if (morph < 0.5f) s0 * (1f - morph * 2f) + s1 * (morph * 2f)
                    else s1 * (2f - morph * 2f) + s2 * (morph * 2f - 1f)
                }
                1 -> (0.55 * sin(p) + 0.4 * morph * sin(2 * p) + 0.3 * (1 - morph) * sin(3 * p) + 0.28 * morph * sin(4 * p)).toFloat()
                2 -> (sin(p + sin(3 * p) * (0.2 + morph * 2.1)) * 0.85).toFloat()
                3 -> (sin(p * (2.0 + morph * 6.5)) * (0.5 - 0.5 * cos(p)) * 1.2).toFloat()
                4 -> sin(p + sin(p) * (0.5 + morph * 2.6)).toFloat()
                5 -> (0.6 * sin(p + sin(p * (2.0 + morph * 1.414)) * (0.5 + morph * 2.0)) + 0.35 * sin(p * 2.756)).toFloat()
                6 -> (sin(p * (1.0 + floor(morph * 3.0))) * cos(p * (1.5 + morph * 4.5))).toFloat()
                else -> {
                    val raw = sin(p + morph * 2.0 * sin(2 * p))
                    val steps = 3.0 + (1.0 - morph) * 5.0
                    ((raw * steps).roundToInt() / steps).toFloat()
                }
            }
            if (fold > 0.01f) v = sin(v * (1f + fold * 4f) * (PI / 2.0)).toFloat()
            val yy = (midY - v.coerceIn(-1f, 1f) * (sh / 2 - 4)).roundToInt()
            if (i > 0) px.line(sx + 2 + i - 1, prevY, sx + 2 + i, yy, Cart.lane(0), 1)
            prevY = yy
        }

        rp.drawBtn(px, vp, m.id, 0, x + 6, y + 54, w - 12, 13, "BANK: ${ParamFormat.WAVE1_BANKS[bank]}", true, Cart.lane(0))

        val cL = x + w / 3; val cR = x + (w * 2) / 3
        rp.drawDial(px, vp, m.id, 0, "FREQ", cL, y + 84, 7, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 1, "MRPH", cR, y + 84, 7, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "FOLD", cL, y + 115, 7, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 3, "SUB",  cR, y + 115, 7, Cart.BONE, nowMs)

        val xs4 = col4(x, w)
        rp.drawJack(px, vp, m.id, 0, false, "V/O", xs4[0], y + 152, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "MRP", xs4[1], y + 152, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, false, "BNK", xs4[2], y + 152, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 3, false, "FLD", xs4[3], y + 152, Cart.lane(2))

        rp.drawJack(px, vp, m.id, 0, true, "OUT", cL, y + 190, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, true, "SUB", cR, y + 190, Cart.BONE)
    }

    // ---- 91. HARM·8 — 8-Harmonic Additive Drawbar Oscillator ----
    private fun drawOscHarm8(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val wide = m.isWideActive()
        // 8 Interactive Drawbar sliders (params 4..11 via KIND_SEQ_STEP sub 0..7!)
        val gx = x + 6; val gy = y + 16; val gw = w - 12; val gh = if (wide) 84 else 68
        px.frame(gx, gy, gw, gh, Cart.INK, Cart.SLATE)
        val colW = (gw - 4) / 8
        val barAreaH = gh - 14
        for (i in 0 until 8) {
            val v = rp.session.doc.param(m.id, 4 + i).coerceIn(0f, 1f)
            val bx = gx + 2 + i * colW
            val tid = TargetId.pack(TargetId.KIND_SEQ_STEP, m.id, i)
            val foc = rp.isFocused(vp, tid)
            val fillH = (v * barAreaH).roundToInt()
            val barCol = if (i % 2 == 0) Cart.lane(0) else Cart.GOLD
            val padIn = if (wide) 4 else 2
            px.rect(bx + padIn, gy + 3, colW - padIn * 2, barAreaH, Cart.DEEP)
            if (fillH > 0) {
                val fy = gy + 3 + (barAreaH - fillH)
                px.rect(bx + padIn, fy, colW - padIn * 2, fillH, if (foc) Cart.WHITE else barCol)
                if (wide) px.rect(bx + padIn, fy, colW - padIn * 2, 3, Cart.WHITE) // tactile drawbar handle cap!
            }
            px.textCenter(if (wide) "${i + 1}×" else "${i + 1}", bx + colW / 2, gy + gh - 9, if (foc) Cart.GOLD else Cart.FOG)
            if (foc) px.corners(bx, gy + 1, colW, gh - 2, Cart.GOLD)
            vp.hits.add(tid, TargetId.KIND_SEQ_STEP, bx, gy + 2, colW, gh - 4, bx + colW / 2, gy + 3 + barAreaH / 2)
        }

        if (wide) {
            rp.drawDial(px, vp, m.id, 0, "FREQ", x + 36,  y + 132, 9, Cart.lane(0), nowMs)
            rp.drawDial(px, vp, m.id, 1, "TILT", x + 98,  y + 132, 9, Cart.GOLD, nowMs)
            rp.drawDial(px, vp, m.id, 2, "O/E",  x + 160, y + 132, 9, Cart.lane(6), nowMs)
            rp.drawDial(px, vp, m.id, 3, "DET",  x + 220, y + 132, 9, Cart.lane(2), nowMs)

            val jy = y + h - 34
            rp.drawJack(px, vp, m.id, 0, false, "V/O", x + 28,  jy, Cart.lane(1))
            rp.drawJack(px, vp, m.id, 1, false, "TLT", x + 68,  jy, Cart.GOLD)
            rp.drawJack(px, vp, m.id, 2, false, "O/E", x + 108, jy, Cart.lane(6))
            px.rect(x + 134, jy - 12, 1, 26, Cart.SLATE)
            rp.drawJack(px, vp, m.id, 0, true,  "ALL", x + 168, jy, Cart.lane(0))
            rp.drawJack(px, vp, m.id, 1, true,  "EVN", x + 218, jy, Cart.GOLD)
            return
        }

        val xs4 = col4(x, w)
        rp.drawDial(px, vp, m.id, 0, "FREQ", xs4[0], y + 106, 6, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 1, "TILT", xs4[1], y + 106, 6, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "O/E",  xs4[2], y + 106, 6, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 3, "DET",  xs4[3], y + 106, 6, Cart.lane(2), nowMs)

        val xs3 = col3(x, w)
        rp.drawJack(px, vp, m.id, 0, false, "V/O", xs3[0], y + 148, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "TLT", xs3[1], y + 148, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, false, "O/E", xs3[2], y + 148, Cart.lane(6))

        rp.drawJack(px, vp, m.id, 0, true, "ALL", x + w / 3, y + 188, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, true, "EVN", x + (w * 2) / 3, y + 188, Cart.GOLD)
    }

    // ---- 92. VOC·8 — 8-Band Analog Filter-Bank Vocoder ----
    private fun drawFxVoc8(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val wide = m.isWideActive()
        val p0 = rp.session.telemetry.auxVal(m.id, 0).roundToInt()
        val p1 = rp.session.telemetry.auxVal(m.id, 1).roundToInt()

        // Live 8-Band Spectrum Analyzer OLED (compact 46px or Studio Wide 68px w/ freq labels!)
        val sx = x + 6; val sy = y + 16; val sw = w - 12; val sh = if (wide) 68 else 46
        px.frame(sx, sy, sw, sh, Cart.INK, Cart.lane(6))
        val colW = (sw - 6) / 8
        val bandHz = arrayOf("120", "250", "450", "800", "1.4K", "2.4K", "4K", "6K")
        for (b in 0 until 8) {
            val nib = if (b < 4) (p0 ushr (b * 4)) and 0xF else (p1 ushr ((b - 4) * 4)) and 0xF
            val norm = nib / 15f
            val bh = (norm * (sh - 13)).roundToInt()
            val bx = sx + 3 + b * colW
            val padIn = if (wide) 3 else 1
            px.rect(bx + padIn, sy + 3, colW - padIn * 2, sh - 13, Cart.DEEP)
            if (bh > 0) {
                val col = when {
                    norm > 0.8f -> Cart.ERROR
                    norm > 0.5f -> Cart.GOLD
                    else -> if (b % 2 == 0) Cart.lane(6) else Cart.lane(0)
                }
                px.rect(bx + padIn, sy + 3 + (sh - 13 - bh), colW - padIn * 2, bh, col)
            }
            px.textCenter(if (wide) bandHz[b] else "${b + 1}", bx + colW / 2, sy + sh - 8, Cart.FOG)
        }

        if (wide) {
            rp.drawDial(px, vp, m.id, 0, "SHFT", x + 28,  y + 118, 9, Cart.GOLD, nowMs)
            rp.drawDial(px, vp, m.id, 1, "REL",  x + 77,  y + 118, 9, Cart.lane(6), nowMs)
            rp.drawDial(px, vp, m.id, 2, "SIBL", x + 126, y + 118, 9, Cart.BONE, nowMs)
            rp.drawDial(px, vp, m.id, 3, "Q",    x + 175, y + 118, 9, Cart.lane(6), nowMs)
            rp.drawDial(px, vp, m.id, 4, "MIX",  x + 224, y + 118, 9, Cart.lane(0), nowMs)

            val jy = y + h - 34
            rp.drawJack(px, vp, m.id, 0, false, "MOD",  x + 28,  jy, Cart.lane(3))
            rp.drawJack(px, vp, m.id, 1, false, "CAR",  x + 68,  jy, Cart.lane(0))
            rp.drawJack(px, vp, m.id, 2, false, "SHF",  x + 108, jy, Cart.GOLD)
            px.rect(x + 134, jy - 12, 1, 26, Cart.SLATE)
            rp.drawJack(px, vp, m.id, 0, true,  "OD.L", x + 168, jy, Cart.lane(6))
            rp.drawJack(px, vp, m.id, 1, true,  "EV.R", x + 216, jy, Cart.lane(6))
            return
        }

        val xs3 = col3(x, w)
        rp.drawDial(px, vp, m.id, 0, "SHFT", xs3[0], y + 82, 7, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 1, "REL",  xs3[1], y + 82, 7, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 2, "SIBL", xs3[2], y + 82, 7, Cart.BONE, nowMs)

        rp.drawDial(px, vp, m.id, 3, "Q",   x + w / 3, y + 116, 7, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 4, "MIX", x + (w * 2) / 3, y + 116, 7, Cart.lane(0), nowMs)

        rp.drawJack(px, vp, m.id, 0, false, "MOD", xs3[0], y + 152, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "CAR", xs3[1], y + 152, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 2, false, "SHF", xs3[2], y + 152, Cart.GOLD)

        rp.drawJack(px, vp, m.id, 0, true, "OD.L", x + w / 3, y + 190, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 1, true, "EV.R", x + (w * 2) / 3, y + 190, Cart.lane(6))
    }

    // ---- 93. DRIV·1 — Multi-Stage Analog Saturator / Tube / Fuzz + Tilt EQ ----
    private fun drawFxDriv1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val drv = rp.session.doc.param(m.id, 0)
        val bias = (rp.session.doc.param(m.id, 1) - 0.5f) * 1.2f
        val mode = rp.session.doc.param(m.id, 4).roundToInt().coerceIn(0, 3)

        // Live transfer curve visualizer
        val sx = x + 6; val sy = y + 16; val sw = w - 12; val sh = 26
        px.frame(sx, sy, sw, sh, Cart.INK, Cart.lane(7))
        val midY = sy + sh / 2
        px.rect(sx + 2, midY, sw - 4, 1, Cart.BAND)
        var prevY = midY
        val g = 1f + drv * drv * 8f
        for (i in 0 until sw - 4) {
            val u = ((i.toFloat() / (sw - 4)) * 2f - 1f) * g + bias
            val yv = when (mode) {
                0 -> kotlin.math.tanh(u.toDouble()).toFloat()
                1 -> if (u >= 0f) kotlin.math.tanh((u * 1.25f).toDouble()).toFloat() else (u / (1f - u * 0.8f)).coerceIn(-1f, 1f)
                2 -> (u * 2.5f).coerceIn(-1f, 1f) * 0.85f + 0.15f * sin(u * 4f)
                else -> sin(u * 2.2f)
            }.coerceIn(-1f, 1f)
            val yy = (midY - yv * (sh / 2 - 3)).roundToInt()
            if (i > 0) px.line(sx + 2 + i - 1, prevY, sx + 2 + i, yy, Cart.lane(7), 1)
            prevY = yy
        }

        rp.drawBtn(px, vp, m.id, 0, x + 6, y + 46, w - 12, 14, "CIRC: ${ParamFormat.DRIV1_MODES[mode]}", true, Cart.lane(7))

        val cL = x + w / 3; val cR = x + (w * 2) / 3
        rp.drawDial(px, vp, m.id, 0, "DRIV", cL, y + 80, 8, Cart.lane(7), nowMs)
        rp.drawDial(px, vp, m.id, 1, "BIAS", cR, y + 80, 8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "TILT", cL, y + 114, 8, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 3, "MIX",  cR, y + 114, 8, Cart.lane(0), nowMs)

        val xs3 = col3(x, w)
        rp.drawJack(px, vp, m.id, 0, false, "INL", xs3[0], y + 152, Cart.lane(7))
        rp.drawJack(px, vp, m.id, 1, false, "INR", xs3[1], y + 152, Cart.lane(7))
        rp.drawJack(px, vp, m.id, 2, false, "DRV", xs3[2], y + 152, Cart.GOLD)

        rp.drawJack(px, vp, m.id, 0, true, "OUTL", cL, y + 190, Cart.lane(7))
        rp.drawJack(px, vp, m.id, 1, true, "OUTR", cR, y + 190, Cart.lane(7))
    }

    // ---- 94. FLNG·1 — Through-Zero Stereo BBD Flanger & Barberpole Phaser ----
    private fun drawFxFlng1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val rate = rp.session.doc.param(m.id, 0)
        val mode = rp.session.doc.param(m.id, 5).roundToInt().coerceIn(0, 3)

        // Animated barberpole / through-zero notch visualizer
        val sx = x + 6; val sy = y + 16; val sw = w - 12; val sh = 22
        px.frame(sx, sy, sw, sh, Cart.INK, Cart.lane(5))
        val phase = ((nowMs * (0.04 + rate * 0.35)).toInt())
        for (i in 0 until 6) {
            val dir = if (mode == 3) -1 else 1
            val pxPos = if (mode >= 2) {
                ((i * (sw - 8) / 6 + dir * phase) % (sw - 8) + (sw - 8)) % (sw - 8)
            } else {
                val ph = sin((nowMs * (0.001 + rate * 0.008)) + i * 0.7)
                ((0.5 + 0.45 * ph) * (sw - 8)).roundToInt()
            }
            px.rect(sx + 3 + pxPos, sy + 3, 3, sh - 6, if (i % 2 == 0) Cart.lane(5) else Cart.GOLD)
        }

        rp.drawBtn(px, vp, m.id, 0, x + 6, y + 42, w - 12, 14, "MODE: ${ParamFormat.FLNG1_MODES[mode]}", true, Cart.lane(5))

        val xs3 = col3(x, w)
        rp.drawDial(px, vp, m.id, 0, "RATE", xs3[0], y + 76, 7, Cart.lane(5), nowMs)
        rp.drawDial(px, vp, m.id, 1, "DPTH", xs3[1], y + 76, 7, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "MAN",  xs3[2], y + 76, 7, Cart.BONE, nowMs)

        rp.drawDial(px, vp, m.id, 3, "FDBK", x + w / 3, y + 110, 7, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 4, "MIX",  x + (w * 2) / 3, y + 110, 7, Cart.lane(0), nowMs)

        val xs4 = col4(x, w)
        rp.drawJack(px, vp, m.id, 0, false, "INL", xs4[0], y + 150, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 1, false, "INR", xs4[1], y + 150, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 2, false, "RAT", xs4[2], y + 150, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 3, false, "MAN", xs4[3], y + 150, Cart.GOLD)

        rp.drawJack(px, vp, m.id, 0, true, "OUTL", x + w / 3, y + 188, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 1, true, "OUTR", x + (w * 2) / 3, y + 188, Cart.lane(5))
    }

    private fun col3(x: Int, w: Int): IntArray = intArrayOf(x + w / 6, x + w / 2, x + (w * 5) / 6)
    private fun col4(x: Int, w: Int): IntArray = intArrayOf(x + w / 8, x + (w * 3) / 8, x + (w * 5) / 8, x + (w * 7) / 8)
    private fun colN(x: Int, w: Int, n: Int): IntArray = IntArray(n) { i -> x + ((i * 2 + 1) * w) / (n * 2) }
}
