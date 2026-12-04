package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.Px
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Bespoke Cartridge pixel-art faceplates for Wave 9 (100-Module Milestone! 3U = 228 px):
 * - BRK·8 (Breakbeat Slice Chopper), OCTA·8 (8-Ch Master Mod Engine),
 *   TOOL·6 (6-in-1 Analog Toolbox), PD·1 (Phase-Distortion Synth Osc), PHAS·2 (Dual TZPM Complex Osc).
 */
internal object ModulePaintersV9 {

    fun drawBody(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        when (m.kind) {
            ModuleKind.DRM_BRK8  -> drawDrmBrk8(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.MOD_OCTA8 -> drawModOcta8(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.CV_TOOL6  -> drawCvTool6(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.OSC_PD1   -> drawOscPd1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.OSC_PHAS2 -> drawOscPhas2(rp, px, vp, m, x, y, w, h, nowMs)
            else -> ModulePaintersV10.drawBody(rp, px, vp, m, x, y, w, h, nowMs)
        }
    }

    // ---- 95. BRK·8 — 16-Slice Breakbeat Chopper & Live Resampler ----
    private fun drawDrmBrk8(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val kit = rp.session.doc.param(m.id, 5).roundToInt().coerceIn(0, 5)
        val rev = rp.session.doc.param(m.id, 6) >= 0.5f
        val run = rp.session.doc.param(m.id, 7) >= 0.5f
        val curSlice = rp.session.telemetry.auxVal(m.id, 0).roundToInt().coerceIn(0, 15)
        val stutOn = rp.session.telemetry.auxVal(m.id, 1) >= 0.5f

        if (m.isWideActive()) {
            // Studio Wide Mode (280 px): Giant 16-slice transient ribbon + direct 6-kit selector pills + roomy dials & jack bay!
            val sx = x + 6; val sy = y + 16; val sw = w - 12; val sh = 46
            px.frame(sx, sy, sw, sh, Cart.INK, if (stutOn) Cart.ERROR else Cart.lane(3))
            val sliceW = (sw - 4) / 16
            for (i in 0 until 16) {
                val bx = sx + 2 + i * sliceW
                val active = i == curSlice
                if (active) px.rect(bx, sy + 2, sliceW, sh - 12, if (stutOn) Cart.ERROR else Cart.GOLD)
                val amp = when {
                    i == 0 || i == 4 || i == 10 || i == 12 -> 14
                    i == 2 || i == 6 || i == 8 || i == 14 -> 9
                    else -> 5
                }
                val midY = sy + (sh - 10) / 2 + 2
                val barCol = if (active) Cart.ON_ACCENT else if (i % 4 == 0) Cart.lane(3) else Cart.lane(6)
                px.rect(bx + 2, midY - amp, (sliceW - 4).coerceAtLeast(3), amp * 2, barCol)
                if (i > 0) px.rect(bx, sy + 2, 1, sh - 4, if (i % 4 == 0) Cart.SLATE else Cart.BAND)
                px.textCenter("${i + 1}", bx + sliceW / 2, sy + sh - 8, if (active) Cart.GOLD else Cart.FOG)
            }

            // Direct 6-kit selector pills (sub 10..15)
            val shortKits = arrayOf("BROTH", "THINK", "APACH", "HOTPT", "ELCTR", "LIVE")
            for (ki in 0 until 6) {
                rp.drawBtn(px, vp, m.id, 10 + ki, x + 9 + ki * 44, y + 66, 42, 13, shortKits[ki], kit == ki, Cart.lane(3))
            }

            // Transport REV/RUN + 5 spacious studio dials
            rp.drawBtn(px, vp, m.id, 1, x + 8, y + 88,  36, 14, "REV", rev, Cart.lane(2))
            rp.drawBtn(px, vp, m.id, 2, x + 8, y + 106, 36, 14, "RUN", run, Cart.lane(0))

            rp.drawDial(px, vp, m.id, 0, "BPM",  x + 70,  y + 114, 9, Cart.lane(3), nowMs)
            rp.drawDial(px, vp, m.id, 1, "PTCH", x + 116, y + 114, 9, Cart.GOLD, nowMs)
            rp.drawDial(px, vp, m.id, 2, "STUT", x + 162, y + 114, 9, Cart.ERROR, nowMs)
            rp.drawDial(px, vp, m.id, 3, "DEC",  x + 208, y + 114, 9, Cart.lane(2), nowMs)
            rp.drawDial(px, vp, m.id, 4, "12B",  x + 254, y + 114, 9, Cart.lane(7), nowMs)

            // Clean single horizontal studio jack bay (9 jacks)
            val jy = y + h - 34
            rp.drawJack(px, vp, m.id, 0, false, "CLK",  x + 20,  jy, Cart.lane(3))
            rp.drawJack(px, vp, m.id, 1, false, "RST",  x + 49,  jy, Cart.lane(3))
            rp.drawJack(px, vp, m.id, 2, false, "SLC",  x + 78,  jy, Cart.GOLD)
            rp.drawJack(px, vp, m.id, 3, false, "V/O",  x + 107, jy, Cart.lane(1))
            rp.drawJack(px, vp, m.id, 4, false, "STT",  x + 136, jy, Cart.ERROR)
            rp.drawJack(px, vp, m.id, 5, false, "CAP",  x + 165, jy, Cart.lane(7))
            px.rect(x + 182, jy - 12, 1, 26, Cart.SLATE)
            rp.drawJack(px, vp, m.id, 0, true,  "OUTL", x + 198, jy, Cart.lane(3))
            rp.drawJack(px, vp, m.id, 1, true,  "OUTR", x + 228, jy, Cart.lane(3))
            rp.drawJack(px, vp, m.id, 2, true,  "TRG",  x + 258, jy, Cart.GOLD)
            return
        }

        // 16-Slice Breakbeat Waveform + Live Playhead Display
        val sx = x + 6; val sy = y + 16; val sw = w - 12; val sh = 28
        px.frame(sx, sy, sw, sh, Cart.INK, if (stutOn) Cart.ERROR else Cart.lane(3))
        val sliceW = (sw - 4) / 16
        for (i in 0 until 16) {
            val bx = sx + 2 + i * sliceW
            val active = i == curSlice
            if (active) px.rect(bx, sy + 2, sliceW, sh - 4, if (stutOn) Cart.ERROR else Cart.GOLD)
            // Stylized transient silhouette per slice (kicks/snares/ghosts)
            val amp = when {
                i == 0 || i == 4 || i == 10 || i == 12 -> 10
                i == 2 || i == 6 || i == 8 || i == 14 -> 7
                else -> 4
            }
            val midY = sy + sh / 2
            val barCol = if (active) Cart.ON_ACCENT else if (i % 4 == 0) Cart.lane(3) else Cart.lane(6)
            px.rect(bx + 2, midY - amp, (sliceW - 4).coerceAtLeast(2), amp * 2, barCol)
            if (i > 0) px.rect(bx, sy + 2, 1, sh - 4, Cart.BAND)
        }

        // Top control buttons: KIT picker + REV + RUN
        rp.drawBtn(px, vp, m.id, 0, x + 6, y + 48, 66, 13, ParamFormat.BRK8_KITS[kit], true, Cart.lane(3))
        rp.drawBtn(px, vp, m.id, 1, x + 75, y + 48, 32, 13, "REV", rev, Cart.lane(2))
        rp.drawBtn(px, vp, m.id, 2, x + 110, y + 48, 32, 13, "RUN", run, Cart.lane(0))

        // 5 Dials (Row 1: BPM, PTCH, STUT | Row 2: DEC, CRSH)
        val xs3 = col3(x, w)
        rp.drawDial(px, vp, m.id, 0, "BPM",  xs3[0], y + 80, 7, Cart.lane(3), nowMs)
        rp.drawDial(px, vp, m.id, 1, "PTCH", xs3[1], y + 80, 7, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "STUT", xs3[2], y + 80, 7, Cart.ERROR, nowMs)

        rp.drawDial(px, vp, m.id, 3, "DEC",  x + w / 3, y + 114, 7, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 4, "12B",  x + (w * 2) / 3, y + 114, 7, Cart.lane(7), nowMs)

        // Jacks: 6 Inputs across 6 cols? Use 2 crisp rows: 5 ins + 4 bottom (AUD IN + OUT L/R + TRG)!
        val xs5 = colN(x, w, 5)
        rp.drawJack(px, vp, m.id, 0, false, "CLK", xs5[0], y + 150, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "RST", xs5[1], y + 150, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 2, false, "SLC", xs5[2], y + 150, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "V/O", xs5[3], y + 150, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 4, false, "STT", xs5[4], y + 150, Cart.ERROR)

        val xs4 = col4(x, w)
        rp.drawJack(px, vp, m.id, 5, false, "CAP", xs4[0], y + 188, Cart.lane(7))
        rp.drawJack(px, vp, m.id, 0, true,  "OUTL", xs4[1], y + 188, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, true,  "OUTR", xs4[2], y + 188, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 2, true,  "TRG",  xs4[3], y + 188, Cart.GOLD)
    }

    // ---- 96. OCTA·8 — 8-Channel Master Clock-Synced Modulation Engine ----
    private fun drawModOcta8(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val bank = rp.session.doc.param(m.id, 5).roundToInt().coerceIn(0, 5)
        val run = rp.session.doc.param(m.id, 6) >= 0.5f
        val p0 = rp.session.telemetry.auxVal(m.id, 0).roundToInt()
        val p1 = rp.session.telemetry.auxVal(m.id, 1).roundToInt()

        // Live 8-channel OLED bar monitor
        val sx = x + 6; val sy = y + 16; val sw = w - 12; val sh = 30
        px.frame(sx, sy, sw, sh, Cart.INK, Cart.lane(4))
        val colW = (sw - 6) / 8
        for (c in 0 until 8) {
            val nib = if (c < 4) (p0 ushr (c * 4)) and 0xF else (p1 ushr ((c - 4) * 4)) and 0xF
            val norm = nib / 15f
            val bh = (norm * (sh - 10)).roundToInt()
            val bx = sx + 3 + c * colW
            px.rect(bx + 1, sy + 2, colW - 2, sh - 10, Cart.DEEP)
            if (bh > 0) px.rect(bx + 1, sy + 2 + (sh - 10 - bh), colW - 2, bh, Cart.lane(c % 8))
            px.textCenter("${c + 1}", bx + colW / 2, sy + sh - 7, Cart.FOG)
        }

        // Bank selector + Run
        rp.drawBtn(px, vp, m.id, 0, x + 6, y + 50, 96, 13, "BANK: ${ParamFormat.OCTA8_BANKS[bank]}", true, Cart.lane(4))
        rp.drawBtn(px, vp, m.id, 1, x + 106, y + 50, 36, 13, "RUN", run, Cart.lane(0))

        // 5 Dials across 2 neat rows
        val xs3 = col3(x, w)
        rp.drawDial(px, vp, m.id, 0, "RATE", xs3[0], y + 81, 6, Cart.lane(4), nowMs)
        rp.drawDial(px, vp, m.id, 1, "SHP",  xs3[1], y + 81, 6, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "LVL",  xs3[2], y + 81, 6, Cart.lane(0), nowMs)

        rp.drawDial(px, vp, m.id, 3, "SPRD", x + w / 3, y + 109, 6, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 4, "JITT", x + (w * 2) / 3, y + 109, 6, Cart.lane(2), nowMs)

        // Jacks: Row 1 = 3 Inputs (CLK, RST, MOD) + M1..M2; Row 2 = M3..M8? Cleaner: 3 rows of jacks!
        // Let's keep 3 Inputs on y+138 (CLK, RST, MOD) and 8 Outputs across 2 crisp 4-col rows (y+166, y+196)!
        rp.drawJack(px, vp, m.id, 0, false, "CLK", xs3[0], y + 138, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "RST", xs3[1], y + 138, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 2, false, "MOD", xs3[2], y + 138, Cart.GOLD)

        val xs4 = col4(x, w)
        for (i in 0 until 4) rp.drawJack(px, vp, m.id, i,     true, "M${i + 1}", xs4[i], y + 168, Cart.lane(i))
        for (i in 0 until 4) rp.drawJack(px, vp, m.id, i + 4, true, "M${i + 5}", xs4[i], y + 196, Cart.lane(i + 4))
    }

    // ---- 97. TOOL·6 — 6-in-1 Analog Utility Toolbox ----
    private fun drawCvTool6(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        px.textCenter("INV·MIX·EDG·OR·SLW", x + w / 2, y + 17, Cart.FOG)

        // 4 Dials across 4 cols
        val xs4 = col4(x, w)
        rp.drawDial(px, vp, m.id, 0, "MX.A", xs4[0], y + 40, 6, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 1, "MX.B", xs4[1], y + 40, 6, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 2, "OFFS", xs4[2], y + 40, 6, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 3, "SLEW", xs4[3], y + 40, 6, Cart.lane(4), nowMs)

        // 6 Inputs in 2 compact rows + 8 Outputs in 2 compact 4-col rows (zero overlap!)
        val xs3 = col3(x, w)
        rp.drawJack(px, vp, m.id, 0, false, "INV.I", xs3[0], y + 76, Cart.BONE)
        rp.drawJack(px, vp, m.id, 1, false, "MIX.A", xs3[1], y + 76, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 2, false, "MIX.B", xs3[2], y + 76, Cart.lane(6))

        rp.drawJack(px, vp, m.id, 3, false, "EDG.I", xs3[0], y + 108, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 4, false, "OR.A",  xs3[1], y + 108, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 5, false, "SLW.I", xs3[2], y + 108, Cart.lane(4))

        // Divider bar before 8 Utility Outputs
        px.rect(x + 6, y + 128, w - 12, 1, Cart.SLATE)
        rp.drawJack(px, vp, m.id, 0, true, "-INV", xs4[0], y + 148, Cart.BONE)
        rp.drawJack(px, vp, m.id, 1, true, "|RC|", xs4[1], y + 148, Cart.BONE)
        rp.drawJack(px, vp, m.id, 2, true, "MIX",  xs4[2], y + 148, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 3, true, "RISE", xs4[3], y + 148, Cart.lane(3))

        rp.drawJack(px, vp, m.id, 4, true, "FALL", xs4[0], y + 186, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 5, true, "MAX",  xs4[1], y + 186, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 6, true, "SLEW", xs4[2], y + 186, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 7, true, "NOIS", xs4[3], y + 186, Cart.WHITE)
    }

    // ---- 98. PD·1 — Phase-Distortion & Resonant Windowed Synth Oscillator ----
    private fun drawOscPd1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dist = rp.session.doc.param(m.id, 1).coerceIn(0f, 1f)
        val wave = rp.session.doc.param(m.id, 5).roundToInt().coerceIn(0, 6)
        val ring = rp.session.doc.param(m.id, 6) >= 0.5f

        // Real-time Phase-Distortion waveform visualizer
        val sx = x + 6; val sy = y + 16; val sw = w - 12; val sh = 30
        px.frame(sx, sy, sw, sh, Cart.INK, Cart.lane(0))
        val midY = sy + sh / 2
        px.rect(sx + 2, midY, sw - 4, 1, Cart.BAND)
        var prevY = midY
        val k = 0.5f - dist * 0.47f
        for (i in 0 until sw - 4) {
            val ph = i.toFloat() / (sw - 4).toFloat()
            val v = when (wave) {
                0 -> {
                    val wp = if (ph < k) 0.5f * ph / k else 0.5f + 0.5f * (ph - k) / (1f - k)
                    -cos(wp * 2.0 * PI).toFloat()
                }
                1 -> {
                    val hp = if (ph < 0.5f) ph else ph - 0.5f
                    val kk = k * 0.5f
                    val wp = if (hp < kk) 0.25f * hp / kk else 0.25f + 0.25f * (hp - kk) / (0.5f - kk)
                    -cos((wp + if (ph >= 0.5f) 0.5f else 0f) * 2.0 * PI).toFloat()
                }
                2 -> -cos((if (ph < k) ph / k else 1f) * 2.0 * PI).toFloat()
                3 -> -cos((if (ph < k) ph / k else 1f + (ph - k) / (1f - k)) * 2.0 * PI).toFloat()
                4 -> (1f - ph) * (-cos(ph * (1f + dist * 10f) * 2.0 * PI).toFloat())
                5 -> (if (ph < 0.5f) 2f * ph else 2f * (1f - ph)) * (-cos(ph * (1f + dist * 10f) * 2.0 * PI).toFloat())
                else -> (if (ph < 0.5f) 1f else 2f * (1f - ph)) * (-cos(ph * (1f + dist * 10f) * 2.0 * PI).toFloat())
            }
            val yy = (midY - v.coerceIn(-1f, 1f) * (sh / 2 - 3)).roundToInt()
            if (i > 0) px.line(sx + 2 + i - 1, prevY, sx + 2 + i, yy, Cart.lane(0), 1)
            prevY = yy
        }

        rp.drawBtn(px, vp, m.id, 0, x + 6, y + 50, 74, 13, ParamFormat.PD1_WAVES[wave], true, Cart.lane(0))
        rp.drawBtn(px, vp, m.id, 1, x + 84, y + 50, 32, 13, "RNG", ring, Cart.GOLD)

        val xs3 = col3(x, w)
        rp.drawDial(px, vp, m.id, 0, "FREQ", xs3[0], y + 81, 6, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 1, "DIST", xs3[1], y + 81, 6, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "L2.T", xs3[2], y + 81, 6, Cart.lane(6), nowMs)

        rp.drawDial(px, vp, m.id, 3, "DCW",  x + w / 3, y + 113, 7, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 4, "DEC",  x + (w * 2) / 3, y + 113, 7, Cart.lane(2), nowMs)

        val xs4 = col4(x, w)
        rp.drawJack(px, vp, m.id, 0, false, "V/O", xs4[0], y + 150, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "DST", xs4[1], y + 150, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, false, "TRG", xs4[2], y + 150, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 3, false, "SNC", xs4[3], y + 150, Cart.lane(6))

        rp.drawJack(px, vp, m.id, 0, true, "OUT", x + w / 3, y + 188, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, true, "ENV", x + (w * 2) / 3, y + 188, Cart.lane(2))
    }

    // ---- 99. PHAS·2 — Dual Thru-Zero Phase-Mod & Wave-Bus Complex Oscillator ----
    private fun drawOscPhas2(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val bus = rp.session.doc.param(m.id, 5)
        val syncOn = rp.session.doc.param(m.id, 6) >= 0.5f
        val lfoRng = rp.session.doc.param(m.id, 7) >= 0.5f

        // Wave-Bus Stage Strip indicator (SYM -> FOLD -> PWM -> RING -> AM)
        val bx = x + 6; val by = y + 16; val bw = w - 12
        px.frame(bx, by, bw, 16, Cart.INK, Cart.lane(0))
        val stageNames = arrayOf("SYM", "FLD", "PWM", "RNG", "AM")
        val sw = (bw - 4) / 5
        val activeStage = (bus * 4f).roundToInt().coerceIn(0, 4)
        for (i in 0 until 5) {
            val sx = bx + 2 + i * sw
            val on = i == activeStage
            if (on) px.rect(sx, by + 2, sw, 12, Cart.GOLD)
            px.textCenter(stageNames[i], sx + sw / 2, by + 4, if (on) Cart.ON_ACCENT else Cart.FOG)
        }

        // Sync + Mod Range toggles
        rp.drawBtn(px, vp, m.id, 0, x + 6, y + 36, 58, 13, if (syncOn) "SYNC: ON" else "SYNC:OFF", syncOn, Cart.lane(3))
        rp.drawBtn(px, vp, m.id, 1, x + w - 64, y + 36, 58, 13, if (lfoRng) "MOD: LFO" else "MOD: AUD", lfoRng, Cart.lane(4))

        // 6 Dials (2 rows x 3 cols)
        val xs3 = col3(x, w)
        rp.drawDial(px, vp, m.id, 0, "CAR",  xs3[0], y + 68, 7, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 1, "RAT",  xs3[1], y + 68, 7, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 2, "TZPM", xs3[2], y + 68, 7, Cart.GOLD, nowMs)

        rp.drawDial(px, vp, m.id, 3, "FOLD", xs3[0], y + 104, 7, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 4, "SYM",  xs3[1], y + 104, 7, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 5, "BUS",  xs3[2], y + 104, 7, Cart.GOLD, nowMs)

        // Jacks: 5 Inputs + 3 Outputs
        val xs5 = colN(x, w, 5)
        rp.drawJack(px, vp, m.id, 0, false, "V/O", xs5[0], y + 148, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "M.V", xs5[1], y + 148, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 2, false, "IDX", xs5[2], y + 148, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "BUS", xs5[3], y + 148, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 4, false, "EPM", xs5[4], y + 148, Cart.lane(0))

        rp.drawJack(px, vp, m.id, 0, true, "FIN", xs3[0], y + 188, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true, "CAR", xs3[1], y + 188, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 2, true, "MOD", xs3[2], y + 188, Cart.lane(6))
    }

    private fun col3(x: Int, w: Int): IntArray = intArrayOf(x + w / 6, x + w / 2, x + (w * 5) / 6)
    private fun col4(x: Int, w: Int): IntArray = intArrayOf(x + w / 8, x + (w * 3) / 8, x + (w * 5) / 8, x + (w * 7) / 8)
    private fun colN(x: Int, w: Int, n: Int): IntArray = IntArray(n) { i -> x + ((i * 2 + 1) * w) / (n * 2) }
}
