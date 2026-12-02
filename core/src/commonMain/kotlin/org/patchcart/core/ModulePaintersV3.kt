package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.Px
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Bespoke Cartridge pixel-art faceplates for all 10 Wave 3 modules (fixed 3U height = 228 px):
 * MIX·4, EUCL·4, NOIS·1, XFAD·2, BOOL·4, FFB·4, JUN·6, SK·20, PLL·1, PHS·1.
 */
internal object ModulePaintersV3 {

    fun drawBody(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        when (m.kind) {
            ModuleKind.MIX_4    -> drawMix4(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.EUCL_4   -> drawEucl4(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.NOIS_SH  -> drawNoisSh(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.XFAD_2   -> drawXfad2(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.BOOL_4   -> drawBool4(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.FFB_4    -> drawFfb4(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VCF_JUNE -> drawJune6(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VCF_SK20 -> drawSk20(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.PLL_SYNC -> drawPll1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.PHS_VC   -> drawPhs1(rp, px, vp, m, x, y, w, h, nowMs)
            else -> ModulePaintersV4.drawBody(rp, px, vp, m, x, y, w, h, nowMs)
        }
    }

    // ---- 31. MIX·4 (4-Ch Stereo Panning Mixer + Mutes) ----
    private fun drawMix4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        // 4 live channel peak meters at top
        px.frame(x + 6, y + 16, w - 12, 18, Cart.INK, Cart.SLATE)
        for (c in 0..3) {
            val pk = rp.session.telemetry.auxVal(m.id, c).coerceIn(0f, 1f)
            val muted = rp.session.doc.param(m.id, 8 + c) >= 0.5f
            val bx = x + 11 + c * 25
            val bh = (pk * 12f).roundToInt()
            px.rect(bx, y + 19, 18, 12, Cart.DEEP)
            if (bh > 0 && !muted) px.rect(bx, y + 31 - bh, 18, bh, Cart.lane(c))
            if (muted) px.textCenter("M", bx + 9, y + 22, Cart.ERROR)
        }

        // 4 Mute toggles + Level & Pan dials
        for (c in 0..3) {
            val cx = x + 17 + c * 27
            val muted = rp.session.doc.param(m.id, 8 + c) >= 0.5f
            rp.drawBtn(px, vp, m.id, c, cx - 11, y + 38, 22, 12, if (muted) "M${c + 1}" else "${c + 1}", muted, Cart.ERROR)
            rp.drawDial(px, vp, m.id, c,     "L${c + 1}", cx, y + 72, 7, Cart.lane(c), nowMs)
            rp.drawDial(px, vp, m.id, 4 + c, "P${c + 1}", cx, y + 112, 7, Cart.FOG, nowMs)
        }

        val jy1 = y + h - 76; val jy2 = y + h - 48; val jy3 = y + h - 20
        for (c in 0..3) {
            val cx = x + 17 + c * 27
            rp.drawJack(px, vp, m.id, c,     false, "I${c + 1}", cx, jy1, Cart.lane(c))
            rp.drawJack(px, vp, m.id, 4 + c, false, "P${c + 1}", cx, jy2, Cart.FOG)
        }
        rp.drawJack(px, vp, m.id, 0, true, "OUT L", x + 36, jy3, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true, "OUT R", x + w - 36, jy3, Cart.GOLD)
    }

    // ---- 32. EUCL·4 (Quad Euclidean Rhythm Generator) ----
    private fun drawEucl4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        // 4 live Euclidean step grids (up to 16 steps each!)
        px.frame(x + 6, y + 16, w - 12, 42, Cart.INK, Cart.SLATE)
        for (c in 0..3) {
            val steps = 1 + (rp.session.doc.param(m.id, 1 + c * 3) * 15f).roundToInt()
            val hits = (rp.session.doc.param(m.id, 2 + c * 3) * steps).roundToInt().coerceIn(0, steps)
            val rot = (rp.session.doc.param(m.id, 3 + c * 3) * 15f).roundToInt()
            val cur = rp.session.telemetry.auxVal(m.id, c).roundToInt() % steps.coerceAtLeast(1)
            val ry = y + 20 + c * 9
            for (s in 0 until steps) {
                val idx = (s + rot) % steps
                val isHit = hits > 0 && ((idx * hits) % steps) < hits
                val col = when {
                    s == cur && isHit -> Cart.WHITE
                    s == cur -> Cart.GOLD
                    isHit -> Cart.lane(c)
                    else -> Cart.DEEP
                }
                px.rect(x + 10 + s * 6, ry, 5, 6, col)
            }
        }

        // BPM dial + 4 channel Steps/Hits mini-dials
        rp.drawDial(px, vp, m.id, 0, "BPM", x + 20, y + 82, 8, Cart.GOLD, nowMs)
        for (c in 0..3) {
            val cx = x + 46 + c * 22
            rp.drawDial(px, vp, m.id, 1 + c * 3, "S${c + 1}", cx, y + 82, 6, Cart.FOG, nowMs)
            rp.drawDial(px, vp, m.id, 2 + c * 3, "H${c + 1}", cx, y + 120, 6, Cart.lane(c), nowMs)
        }
        rp.drawDial(px, vp, m.id, 3, "ROT", x + 20, y + 120, 6, Cart.lane(3), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 36, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "RST", x + w - 36, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 0, true,  "T1",  x + 15, jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, true,  "T2",  x + 38, jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 2, true,  "T3",  x + 61, jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 3, true,  "T4",  x + 84, jy2, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 4, true,  "ACC", x + 107, jy2, Cart.GOLD)
    }

    // ---- 33. NOIS·1 (Multi-Color Noise + External-Clocked Dual S&H / Track & Hold) ----
    private fun drawNoisSh(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val shA = (rp.session.telemetry.auxVal(m.id, 0) * 10f).roundToInt() / 10f
        val shB = (rp.session.telemetry.auxVal(m.id, 1) * 10f).roundToInt() / 10f
        val th = rp.session.doc.param(m.id, 3) >= 0.5f

        px.frame(x + 6, y + 16, w - 12, 18, Cart.INK, Cart.SLATE)
        px.text("A:${shA}V", x + 9, y + 22, Cart.lane(4))
        px.textRight("B:${shB}V", x + w - 9, y + 22, Cart.GOLD)

        rp.drawBtn(px, vp, m.id, 0, x + 8, y + 38, w - 16, 12, if (th) "CH B: T&H" else "CH B: S&H", th, Cart.lane(4))

        rp.drawDial(px, vp, m.id, 0, "RATE", x + 24, y + 72, 8, Cart.lane(4), nowMs)
        rp.drawDial(px, vp, m.id, 1, "METL", x + w - 24, y + 72, 8, Cart.FOG, nowMs)
        rp.drawDial(px, vp, m.id, 2, "SLEW", x + w / 2, y + 106, 8, Cart.GOLD, nowMs)

        val jy1 = y + h - 80; val jy2 = y + h - 50; val jy3 = y + h - 20
        rp.drawJack(px, vp, m.id, 0, false, "CKA", x + 15, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "INA", x + 37, jy1, Cart.FOG)
        rp.drawJack(px, vp, m.id, 2, false, "CKB", x + 59, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 3, false, "INB", x + 81, jy1, Cart.FOG)

        rp.drawJack(px, vp, m.id, 0, true,  "WHT", x + 15, jy2, Cart.WHITE)
        rp.drawJack(px, vp, m.id, 1, true,  "PNK", x + 37, jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, true,  "RED", x + 59, jy2, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 3, true,  "MTL", x + 81, jy2, Cart.lane(6))

        rp.drawJack(px, vp, m.id, 4, true,  "S&H A", x + 28, jy3, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 5, true,  if (th) "T&H B" else "S&H B", x + w - 28, jy3, Cart.GOLD)
    }

    // ---- 34. XFAD·2 (Dual CV Crossfader / Morph Switch) ----
    private fun drawXfad2(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val eqp = rp.session.doc.param(m.id, 2) >= 0.5f
        val p1 = rp.session.telemetry.auxVal(m.id, 0).coerceIn(0f, 1f)
        val p2 = rp.session.telemetry.auxVal(m.id, 1).coerceIn(0f, 1f)

        px.frame(x + 6, y + 16, w - 12, 18, Cart.INK, Cart.SLATE)
        px.rect(x + 10, y + 20, w - 20, 4, Cart.DEEP)
        px.rect(x + 10 + ((w - 26) * p1).roundToInt(), y + 19, 6, 6, Cart.lane(6))
        px.rect(x + 10, y + 27, w - 20, 4, Cart.DEEP)
        px.rect(x + 10 + ((w - 26) * p2).roundToInt(), y + 26, 6, 6, Cart.GOLD)

        rp.drawBtn(px, vp, m.id, 0, x + 8, y + 38, w - 16, 12, if (eqp) "EQ-POWER" else "LIN CV", eqp, Cart.lane(6))

        rp.drawDial(px, vp, m.id, 0, "A↔B 1", x + w / 2, y + 72, 9, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 1, "A↔B 2", x + w / 2, y + 114, 9, Cart.GOLD, nowMs)

        val jy1 = y + h - 80; val jy2 = y + h - 50; val jy3 = y + h - 20
        rp.drawJack(px, vp, m.id, 0, false, "A1", x + 18, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "B1", x + 42, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 2, false, "CV1", x + 66, jy1, Cart.lane(4))

        rp.drawJack(px, vp, m.id, 3, false, "A2", x + 18, jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 4, false, "B2", x + 42, jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 5, false, "CV2", x + 66, jy2, Cart.lane(4))

        rp.drawJack(px, vp, m.id, 0, true,  "O1", x + 26, jy3, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 1, true,  "O2", x + w - 26, jy3, Cart.GOLD)
    }

    // ---- 35. BOOL·4 (Analog & Gate Logic) ----
    private fun drawBool4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val gAnd = rp.session.telemetry.auxVal(m.id, 0) >= 0.5f
        val gOr  = rp.session.telemetry.auxVal(m.id, 1) >= 0.5f
        val gXor = rp.session.telemetry.auxVal(m.id, 2) >= 0.5f

        px.frame(x + 6, y + 16, w - 12, 22, Cart.INK, Cart.SLATE)
        px.rect(x + 9,  y + 21, 19, 12, if (gAnd) Cart.lane(0) else Cart.DEEP); px.text("&&", x + 13, y + 24, if (gAnd) Cart.ON_ACCENT else Cart.FOG)
        px.rect(x + 31, y + 21, 19, 12, if (gOr)  Cart.lane(3) else Cart.DEEP); px.text("OR", x + 35, y + 24, if (gOr) Cart.ON_ACCENT else Cart.FOG)
        px.rect(x + 53, y + 21, 19, 12, if (gXor) Cart.GOLD    else Cart.DEEP); px.text("XR", x + 57, y + 24, if (gXor) Cart.ON_ACCENT else Cart.FOG)

        rp.drawDial(px, vp, m.id, 0, "THRESH", x + w / 2, y + 66, 11, Cart.BONE, nowMs)
        px.textCenter("GATE + ANALOG", x + w / 2, y + 96, Cart.FOG)

        val jy1 = y + h - 82; val jy2 = y + h - 52; val jy3 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN A", x + 24, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "IN B", x + w - 24, jy1, Cart.lane(3))

        rp.drawJack(px, vp, m.id, 0, true,  "AND", x + 17, jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, true,  "OR",  x + 41, jy2, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 2, true,  "XOR", x + 65, jy2, Cart.GOLD)

        rp.drawJack(px, vp, m.id, 3, true,  "MIN", x + 17, jy3, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 4, true,  "MAX", x + 41, jy3, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 5, true,  "AVG", x + 65, jy3, Cart.lane(6))
    }

    // ---- 36. FFB·4 (4-Band Resonant Fixed Filter Bank) ----
    private fun drawFfb4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        // 4-band EQ curve preview
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        for (b in 0..3) {
            val g = rp.session.doc.param(m.id, b)
            val bh = (g * (dh - 8)).roundToInt().coerceAtLeast(2)
            px.rect(dx + 8 + b * 22, dy + dh - 4 - bh, 14, bh, Cart.lane(5 - (b % 2)))
        }

        val labels = arrayOf("140", "480", "1.5K", "4.2K")
        for (b in 0..3) {
            val cx = x + 16 + b * 25
            rp.drawDial(px, vp, m.id, b, labels[b], cx, y + 66, 7, Cart.lane(5), nowMs)
        }
        rp.drawDial(px, vp, m.id, 4, "RES",   x + 30, y + 112, 8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 5, "SHIFT", x + w - 30, y + 112, 8, Cart.lane(6), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN",  x + 30, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "SHF", x + w - 30, jy1, Cart.lane(4))

        rp.drawJack(px, vp, m.id, 0, true,  "MIX", x + 22, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true,  "ODD", x + 54, jy2, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 2, true,  "EVN", x + 86, jy2, Cart.lane(1))
    }

    // ---- 37. JUN·6 (June 6 Warm 24dB OTA Low-Pass + Static HPF + Stereo Chorus) ----
    private fun drawJune6(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val cut = rp.session.doc.param(m.id, 0)
        val res = rp.session.doc.param(m.id, 1)
        val hpf = rp.session.doc.param(m.id, 3).roundToInt().coerceIn(0, 3)
        val chr = rp.session.doc.param(m.id, 4).roundToInt().coerceIn(0, 2)

        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 26
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.lane(1))
        val cutX = 8 + (cut * (dw - 18)).roundToInt()
        var prevY = dy + dh - 4
        for (i in 0 until dw - 6) {
            val d = (i - cutX) / 6f
            val resp = ((1f / (1f + exp(d * 2.1f))) * 0.65f + exp(-d * d * 2.5f) * res * 0.85f).coerceIn(0f, 1.1f)
            val yy = (dy + dh - 4 - resp * 17f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, Cart.lane(1), 1)
            prevY = yy
        }

        val hNames = arrayOf("HP:0", "HP:1", "HP:2", "HP:3")
        val cNames = arrayOf("CH:0", "CH:I", "CH:II")
        rp.drawBtn(px, vp, m.id, 0, x + 6,  y + 46, 40, 12, hNames[hpf], hpf > 0, Cart.lane(0))
        rp.drawBtn(px, vp, m.id, 1, x + 50, y + 46, 40, 12, cNames[chr], chr > 0, Cart.GOLD)

        rp.drawDial(px, vp, m.id, 0, "CUT", x + w / 2, y + 80, 11, Cart.lane(1), nowMs)
        rp.drawDial(px, vp, m.id, 1, "RES", x + 22, y + 122, 8, Cart.lane(1), nowMs)
        rp.drawDial(px, vp, m.id, 2, "CV",  x + w - 22, y + 122, 8, Cart.lane(2), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN", x + 20, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "CV", x + 48, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "FM", x + 76, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT L", x + 28, jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, true,  "OUT R", x + w - 28, jy2, Cart.GOLD)
    }

    // ---- 38. SK·20 (Key-20 Dual Sallen-Key HP+LP Screamer) ----
    private fun drawSk20(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val hp = rp.session.doc.param(m.id, 0)
        val lp = rp.session.doc.param(m.id, 2)
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 26
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.ERROR)
        val hx = 6 + (hp * (dw - 18)).roundToInt()
        val lx = 6 + (lp * (dw - 18)).roundToInt()
        var prevY = dy + dh - 4
        for (i in 0 until dw - 6) {
            val hResp = 1f / (1f + exp(-(i - hx) / 5f))
            val lResp = 1f / (1f + exp((i - lx) / 5f))
            val peak = exp(-((i - hx) / 4f) * ((i - hx) / 4f)) * rp.session.doc.param(m.id, 1) * 0.7f +
                exp(-((i - lx) / 4f) * ((i - lx) / 4f)) * rp.session.doc.param(m.id, 3) * 0.7f
            val yv = (hResp * lResp * 0.65f + peak).coerceIn(0f, 1.15f)
            val yy = (dy + dh - 4 - yv * 17f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, Cart.ERROR, 1)
            prevY = yy
        }

        rp.drawDial(px, vp, m.id, 0, "HPF",  x + 25, y + 66, 9, Cart.ERROR, nowMs)
        rp.drawDial(px, vp, m.id, 1, "HPK",  x + w - 25, y + 66, 8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "LPF",  x + 25, y + 114, 9, Cart.ERROR, nowMs)
        rp.drawDial(px, vp, m.id, 3, "LPK",  x + w - 25, y + 114, 8, Cart.GOLD, nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN",   x + 20, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "HPCV", x + 48, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "LPCV", x + 76, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT",  x + 30, jy2, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 1, true,  "HP O", x + w - 30, jy2, Cart.FOG)
    }

    // ---- 39. PLL·1 (Analog Phase-Locked Loop — Audio & CV) ----
    private fun drawPll1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val locked = rp.session.telemetry.auxVal(m.id, 0) >= 0.5f
        val pfd = rp.session.doc.param(m.id, 3) >= 0.5f
        val wave = rp.session.doc.param(m.id, 4).roundToInt().coerceIn(0, 2)
        val wNames = arrayOf("SQR", "SAW", "TRI")

        px.frame(x + 6, y + 16, w - 12, 18, Cart.INK, if (locked) Cart.lane(0) else Cart.SLATE)
        px.disc(x + 15, y + 25, 4, if (locked) Cart.lane(0) else Cart.DEEP)
        px.text(if (locked) "LOCKED" else "TRACKING", x + 24, y + 22, if (locked) Cart.lane(0) else Cart.FOG)

        rp.drawBtn(px, vp, m.id, 0, x + 6,  y + 38, 40, 12, if (pfd) "PFD" else "XOR", pfd, Cart.lane(6))
        rp.drawBtn(px, vp, m.id, 1, x + 50, y + 38, 40, 12, wNames[wave], true, Cart.GOLD)

        rp.drawDial(px, vp, m.id, 0, "LAG",  x + 24, y + 74, 8, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 1, "MULT", x + w - 24, y + 74, 8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "RNG",  x + w / 2, y + 110, 8, Cart.lane(0), nowMs)

        val jy1 = y + h - 78; val jy2 = y + h - 48; val jy3 = y + h - 20
        rp.drawJack(px, vp, m.id, 0, false, "SIG", x + 28, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "FM",  x + w - 28, jy1, Cart.lane(4))

        rp.drawJack(px, vp, m.id, 0, true,  "VCO", x + 20, jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, true,  "CMP", x + 48, jy2, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 2, true,  "SUB", x + 76, jy2, Cart.lane(1))

        rp.drawJack(px, vp, m.id, 3, true,  "LPF", x + 28, jy3, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 4, true,  "LCK", x + w - 28, jy3, Cart.lane(2))
    }

    // ---- 40. PHS·1 (DC-Coupled 4/6/8-Stage VC Resonant Phaser — Audio & CV!) ----
    private fun drawPhs1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val freq = rp.session.doc.param(m.id, 0)
        val stages = 4 + rp.session.doc.param(m.id, 3).roundToInt().coerceIn(0, 2) * 2
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 26
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.lane(5))
        val anim = if (px.full) (nowMs % 10000L) * 0.002f else 0f
        var prevY = dy + dh / 2
        for (i in 0 until dw - 6) {
            val ph = (i.toFloat() / (dw - 6) + freq) * stages * 0.5f * PI.toFloat() + anim
            val yv = 0.65f - abs(sin(ph)) * 0.55f
            val yy = (dy + dh - 4 - yv * 18f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, Cart.lane(5), 1)
            prevY = yy
        }

        rp.drawBtn(px, vp, m.id, 0, x + 10, y + 46, w - 20, 12, "DC $stages-STAGE", true, Cart.lane(5))

        rp.drawDial(px, vp, m.id, 0, "FREQ", x + 24, y + 80, 8, Cart.lane(5), nowMs)
        rp.drawDial(px, vp, m.id, 1, "FDBK", x + w - 24, y + 80, 8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "MIX",  x + 24, y + 122, 7, Cart.lane(5), nowMs)
        rp.drawDial(px, vp, m.id, 4, "LFO",  x + w - 24, y + 122, 7, Cart.lane(4), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN",  x + 26, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "CV",  x + w - 26, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + 26, jy2, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 1, true,  "AP",  x + w - 26, jy2, Cart.lane(6))
    }
}
