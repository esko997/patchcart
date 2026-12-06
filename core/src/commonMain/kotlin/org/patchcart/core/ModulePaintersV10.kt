package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.Px
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Bespoke Cartridge pixel-art faceplates for Wave 10 (v1.1.0, 108 modules total, 3U = 228 px):
 * - STAG·8 (8-Stage Pulse Sequencer, Wide 312px)
 * - DICE·1 (Stochastic Rhythm + Melody Dice, Wide 296px)
 * - QVCO·4 (Quad Precision 1V/Oct & Chord/Unison VCO)
 * - VOIC·4 (4-Voice Inversion & Voice-Leading Chord Quantizer)
 * - WOGL·1 (Audio-Rate Chaos Randomizer + Attractor Snap)
 * - CENT·3 (3-Voice Harmonic Centroid & Vowel-Tilt Synth)
 * - ESP·1  (External Signal Processor & Pitch-to-CV)
 * - LOOP·4 (4-Track Micro-Cassette Varispeed Looper, Wide 312px)
 */
internal object ModulePaintersV10 {

    fun drawBody(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        when (m.kind) {
            ModuleKind.SEQ_STAG8 -> drawSeqStag8(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.SEQ_DICE1 -> drawSeqDice1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.OSC_QVCO4 -> drawOscQvco4(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.CV_VOIC4  -> drawCvVoic4(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.MOD_WOGL1 -> drawModWogl1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VOX_CENT3 -> drawVoxCent3(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.PLAY_ESP1 -> drawPlayEsp1(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.FX_LOOP4  -> drawFxLoop4(rp, px, vp, m, x, y, w, h, nowMs)
            else -> ModulePaintersV11.drawBody(rp, px, vp, m, x, y, w, h, nowMs)
        }
    }

    /** Draggable vertical bar control backed directly by a standard `KIND_DIAL` paramIdx (`0..1`). */
    private fun drawVertBar(
        rp: RackPainter, px: Px, vp: RackViewport,
        modId: Int, paramIdx: Int, label: String,
        bx: Int, by: Int, bw: Int, bh: Int,
        fillCol: Int, active: Boolean,
    ) {
        if (rp.isLayoutOnly) return
        val tid = TargetId.pack(TargetId.KIND_DIAL, modId, paramIdx)
        val foc = rp.isFocused(vp, tid)
        val v = rp.session.doc.param(modId, paramIdx).coerceIn(0f, 1f)
        val barH = (bh - 12).coerceAtLeast(10)
        px.rect(bx + 1, by + 1, bw - 2, barH, Cart.DEEP)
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
        px.textCenter(label, bx + bw / 2, by + bh - 9, if (foc || active) Cart.GOLD else Cart.FOG)
        if (foc) px.corners(bx, by, bw, bh, Cart.GOLD)
        vp.hits.add(tid, TargetId.KIND_DIAL, bx, by, bw, bh, bx + bw / 2, by + barH / 2)
    }

    // ---- 100. STAG·8 — 8-Stage Pulse-Count Performance Sequencer ----
    private fun drawSeqStag8(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val doc = rp.session.doc
        val scaleIdx = doc.param(m.id, 24).roundToInt().coerceIn(0, 15)
        val dirIdx   = doc.param(m.id, 26).roundToInt().coerceIn(0, 3)
        val len      = doc.param(m.id, 27).roundToInt().coerceIn(1, 8)
        val editStg  = doc.param(m.id, 31).roundToInt().coerceIn(0, 7)
        val curStage = rp.session.telemetry.auxVal(m.id, 0).roundToInt().coerceIn(0, 7)
        val curPulse = rp.session.telemetry.auxVal(m.id, 1).roundToInt().coerceIn(0, 7)
        val gateHi   = rp.session.telemetry.auxVal(m.id, 3) >= 0.5f

        val scLbl  = ParamFormat.WAVE6_SCALES[scaleIdx]
        val dirLbl = arrayOf("FWD", "REV", "PNG", "RND")[dirIdx]
        val modeShort = arrayOf("1ST", "ALL", "HLD", "RST", "RTC", "SLD")

        if (m.isWideActive()) {
            // Studio Wide Mode (312 px): All 8 stages side-by-side (Pitch bar + 1-tap Pulse + 1-tap Gate Mode)!
            val gx = x + 6; val gy = y + 16; val gw = w - 12
            val colW = gw / 8 // 37px per stage -> 8*37 = 296 <= 300!
            val startX = x + (w - colW * 8) / 2
            for (s in 0 until 8) {
                val cx = startX + s * colW
                val active = (s == curStage)
                val inLen = (s < len)
                val pulses = doc.param(m.id, 8 + s).roundToInt().coerceIn(1, 8)
                val gMode  = doc.param(m.id, 16 + s).roundToInt().coerceIn(0, 5)

                // Stage frame + pulse dots header
                px.frame(cx + 1, gy, colW - 2, 102, Cart.INK, if (active) Cart.GOLD else if (inLen) Cart.SLATE else Cart.BAND)
                // Active pulse indicator strip (up to 8 tiny pips across top)
                val pipStart = cx + 4
                for (p in 0 until pulses) {
                    val lit = active && (p <= curPulse)
                    px.rect(pipStart + p * 3, gy + 3, 2, 3, if (lit) (if (gateHi) Cart.WHITE else Cart.GOLD) else if (inLen) Cart.lane(4) else Cart.BAND)
                }
                // Draggable Pitch bar (params 0..7)
                drawVertBar(rp, px, vp, m.id, s, "S${s + 1}", cx + 3, gy + 8, colW - 6, 56, if (inLen) Cart.lane(4) else Cart.SLATE, active)
                // Direct 1-tap Pulse count button (sub 20..27)
                rp.drawBtn(px, vp, m.id, 20 + s, cx + 3, gy + 66, colW - 6, 15, "×$pulses", active, Cart.GOLD)
                // Direct 1-tap Gate Mode button (sub 30..37)
                val mCol = when (gMode) { 3 -> Cart.FOG; 4 -> Cart.ERROR; 5 -> Cart.lane(6); else -> Cart.lane(4) }
                rp.drawBtn(px, vp, m.id, 30 + s, cx + 3, gy + 83, colW - 6, 15, modeShort[gMode], gMode != 3 && inLen, mCol)
            }

            // Global controls row
            rp.drawBtn(px, vp, m.id, 0, x + 8,   y + 124, 52, 14, scLbl, true, Cart.lane(4))
            rp.drawBtn(px, vp, m.id, 1, x + 64,  y + 124, 42, 14, dirLbl, true, Cart.GOLD)
            rp.drawBtn(px, vp, m.id, 2, x + 110, y + 124, 42, 14, "L:$len", true, Cart.lane(6))

            rp.drawDial(px, vp, m.id, 28, "GLD", x + 178, y + 134, 7, Cart.lane(6), nowMs)
            rp.drawDial(px, vp, m.id, 29, "GTW", x + 226, y + 134, 7, Cart.lane(4), nowMs)
            rp.drawDial(px, vp, m.id, 30, "BPM", x + 274, y + 134, 7, Cart.GOLD, nowMs)

            // Jack bay (4 IN left, 4 OUT right)
            val jy = y + h - 30
            rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 22,  jy, Cart.lane(4))
            rp.drawJack(px, vp, m.id, 1, false, "RST", x + 56,  jy, Cart.lane(4))
            rp.drawJack(px, vp, m.id, 2, false, "DIR", x + 90,  jy, Cart.GOLD)
            rp.drawJack(px, vp, m.id, 3, false, "TRN", x + 124, jy, Cart.lane(1))
            px.rect(x + 150, jy - 12, 1, 24, Cart.SLATE)
            rp.drawJack(px, vp, m.id, 0, true,  "PIT", x + 176, jy, Cart.lane(1))
            rp.drawJack(px, vp, m.id, 1, true,  "GAT", x + 214, jy, Cart.lane(4))
            rp.drawJack(px, vp, m.id, 2, true,  "RTC", x + 252, jy, Cart.ERROR)
            rp.drawJack(px, vp, m.id, 3, true,  "EOS", x + 290, jy, Cart.GOLD)
            return
        }

        // Compact Mode (176 px): 8-stage interactive timeline bar + focused stage editor + global controls
        val sx = x + 6; val sy = y + 16; val sw = w - 12
        px.frame(sx, sy, sw, 40, Cart.INK, Cart.SLATE)
        val cellW = (sw - 4) / 8 // 20px each
        for (s in 0 until 8) {
            val bx = sx + 2 + s * cellW
            val playing = (s == curStage)
            val sel = (s == editStg)
            val inLen = (s < len)
            val pV = doc.param(m.id, s).coerceIn(0f, 1f)
            val pulses = doc.param(m.id, 8 + s).roundToInt().coerceIn(1, 8)
            val barH = (pV * 20f).roundToInt().coerceIn(2, 20)
            px.rect(bx + 2, sy + 24 - barH, cellW - 4, barH, if (playing) Cart.GOLD else if (sel) Cart.WHITE else if (inLen) Cart.lane(4) else Cart.BAND)
            px.textCenter("$pulses", bx + cellW / 2, sy + 27, if (playing || sel) Cart.GOLD else Cart.FOG)
            if (sel) px.corners(bx, sy + 1, cellW, 38, Cart.GOLD)
            vp.hits.add(TargetId.pack(TargetId.KIND_BTN, m.id, 10 + s), TargetId.KIND_BTN, bx, sy + 1, cellW, 38)
        }

        // Selected stage controls row
        val selPulses = doc.param(m.id, 8 + editStg).roundToInt().coerceIn(1, 8)
        val selMode = doc.param(m.id, 16 + editStg).roundToInt().coerceIn(0, 5)
        rp.drawDial(px, vp, m.id, editStg, "S${editStg + 1}", x + 28, y + 76, 7, Cart.GOLD, nowMs)
        rp.drawBtn(px, vp, m.id, 3, x + 54,  y + 62, 34, 15, "×$selPulses", true, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 4, x + 92,  y + 62, 36, 15, modeShort[selMode], selMode != 3, Cart.lane(4))
        rp.drawBtn(px, vp, m.id, 2, x + 132, y + 62, 36, 15, "L:$len", true, Cart.lane(6))

        rp.drawBtn(px, vp, m.id, 0, x + 54,  y + 81, 56, 14, scLbl, true, Cart.lane(4))
        rp.drawBtn(px, vp, m.id, 1, x + 114, y + 81, 54, 14, dirLbl, true, Cart.GOLD)

        rp.drawDial(px, vp, m.id, 28, "GLD", x + 32,  y + 118, 6, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 29, "GTW", x + 88,  y + 118, 6, Cart.lane(4), nowMs)
        rp.drawDial(px, vp, m.id, 30, "BPM", x + 144, y + 118, 6, Cart.GOLD, nowMs)

        // 2 rows of 4 jacks at bottom
        val jy1 = y + h - 56; val jy2 = y + h - 24
        val jx = col4(x, w)
        rp.drawJack(px, vp, m.id, 0, false, "CLK", jx[0], jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 1, false, "RST", jx[1], jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, false, "DIR", jx[2], jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "TRN", jx[3], jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 0, true,  "PIT", jx[0], jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, true,  "GAT", jx[1], jy2, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, true,  "RTC", jx[2], jy2, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 3, true,  "EOS", jx[3], jy2, Cart.GOLD)
    }

    // ---- 101. DICE·1 — Stochastic Rhythm + Melody Dice Sequencer ----
    private fun drawSeqDice1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val doc = rp.session.doc
        val scaleIdx = doc.param(m.id, 0).roundToInt().coerceIn(0, 15)
        val rhyLock  = doc.param(m.id, 2) >= 0.5f
        val melLock  = doc.param(m.id, 3) >= 0.5f
        val len      = doc.param(m.id, 8).roundToInt().coerceIn(4, 16)
        val curStep  = rp.session.telemetry.auxVal(m.id, 0).roundToInt().coerceIn(0, 15)
        val curDeg   = rp.session.telemetry.auxVal(m.id, 1).roundToInt().coerceIn(0, 6)
        val gateHi   = rp.session.telemetry.auxVal(m.id, 3) >= 0.5f
        val scLbl    = ParamFormat.WAVE6_SCALES[scaleIdx]

        if (m.isWideActive()) {
            // Studio Wide Mode (296 px): 7-slider Scale-Degree Probability Mixer + 16-step groove strip + tactile Lock/Roll pads!
            val gx = x + 8; val gy = y + 16; val gw = 164; val gh = 84
            px.frame(gx, gy, gw, gh, Cart.INK, if (melLock) Cart.GOLD else Cart.lane(1))
            val colW = (gw - 8) / 7 // 22px each
            val degNames = arrayOf("1", "2", "3", "4", "5", "6", "7")
            for (d in 0 until 7) {
                drawVertBar(rp, px, vp, m.id, 10 + d, "D${degNames[d]}", gx + 4 + d * colW, gy + 4, colW - 1, gh - 8, Cart.lane(1), d == curDeg && gateHi)
            }

            // Right side: Lock pads + Big ROLL DICE pad + Scale/Len
            val rx = x + 178; val rw = w - 186 // 110px
            rp.drawBtn(px, vp, m.id, 1, rx, y + 16, rw, 16, if (rhyLock) "■ RHY LOCK" else "○ RHY LIVE", rhyLock, Cart.GOLD)
            rp.drawBtn(px, vp, m.id, 2, rx, y + 36, rw, 16, if (melLock) "■ MEL LOCK" else "○ MEL LIVE", melLock, Cart.lane(6))
            rp.drawBtn(px, vp, m.id, 3, rx, y + 56, rw, 22, "⚄ ROLL DICE", gateHi, Cart.lane(1))
            rp.drawBtn(px, vp, m.id, 0, rx, y + 83, 62, 16, scLbl, true, Cart.lane(1))
            rp.drawBtn(px, vp, m.id, 4, rx + 66, y + 83, rw - 66, 16, "L:$len", true, Cart.BONE)

            // 16-step live playhead indicator strip
            val py = y + 104
            px.frame(x + 8, py, w - 16, 14, Cart.INK, Cart.SLATE)
            val stW = (w - 22) / 16
            for (s in 0 until 16) {
                val bx = x + 11 + s * stW
                val active = (s == curStep)
                val inLen = (s < len)
                px.rect(bx, py + 3, (stW - 2).coerceAtLeast(4), 8, if (active) Cart.GOLD else if (inLen && (s % 4 == 0)) Cart.lane(1) else if (inLen) Cart.SLATE else Cart.DEEP)
            }

            // 5 dials row
            rp.drawDial(px, vp, m.id, 4,  "DENS", x + 34,  y + 138, 7, Cart.lane(1), nowMs)
            rp.drawDial(px, vp, m.id, 5,  "VAR",  x + 92,  y + 138, 7, Cart.GOLD, nowMs)
            rp.drawDial(px, vp, m.id, 6,  "RNG",  x + 150, y + 138, 7, Cart.lane(6), nowMs)
            rp.drawDial(px, vp, m.id, 7,  "BIAS", x + 208, y + 138, 7, Cart.lane(4), nowMs)
            rp.drawDial(px, vp, m.id, 17, "BPM",  x + 264, y + 138, 7, Cart.BONE, nowMs)

            // Jack bay (4 IN left, 4 OUT right)
            val jy = y + h - 30
            rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 22,  jy, Cart.lane(4))
            rp.drawJack(px, vp, m.id, 1, false, "RST", x + 56,  jy, Cart.lane(4))
            rp.drawJack(px, vp, m.id, 2, false, "DNS", x + 90,  jy, Cart.lane(1))
            rp.drawJack(px, vp, m.id, 3, false, "ROL", x + 124, jy, Cart.GOLD)
            px.rect(x + 146, jy - 12, 1, 24, Cart.SLATE)
            rp.drawJack(px, vp, m.id, 0, true,  "PIT", x + 168, jy, Cart.lane(1))
            rp.drawJack(px, vp, m.id, 1, true,  "GAT", x + 204, jy, Cart.lane(4))
            rp.drawJack(px, vp, m.id, 2, true,  "ACC", x + 240, jy, Cart.ERROR)
            rp.drawJack(px, vp, m.id, 3, true,  "VEL", x + 274, jy, Cart.GOLD)
            return
        }

        // Compact Mode (172 px)
        val gx = x + 6; val gy = y + 16; val gw = w - 12
        px.frame(gx, gy, gw, 32, Cart.INK, if (rhyLock || melLock) Cart.GOLD else Cart.lane(1))
        val colW = (gw - 6) / 7
        for (d in 0 until 7) {
            val v = doc.param(m.id, 10 + d).coerceIn(0f, 1f)
            val bh = (v * 20f).roundToInt().coerceIn(2, 20)
            val bx = gx + 3 + d * colW
            px.rect(bx + 2, gy + 24 - bh, colW - 4, bh, if (d == curDeg && gateHi) Cart.GOLD else Cart.lane(1))
            px.textCenter("${d + 1}", bx + colW / 2, gy + 24, if (d == curDeg) Cart.GOLD else Cart.FOG)
        }

        // Lock & Roll buttons
        rp.drawBtn(px, vp, m.id, 1, x + 6,   y + 52, 50, 15, if (rhyLock) "■ RHY" else "○ RHY", rhyLock, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 2, x + 60,  y + 52, 50, 15, if (melLock) "■ MEL" else "○ MEL", melLock, Cart.lane(6))
        rp.drawBtn(px, vp, m.id, 3, x + 114, y + 52, 52, 15, "⚄ ROLL", gateHi, Cart.lane(1))

        rp.drawBtn(px, vp, m.id, 0, x + 6,  y + 71, 96, 14, scLbl, true, Cart.lane(1))
        rp.drawBtn(px, vp, m.id, 4, x + 106, y + 71, 60, 14, "LEN:$len", true, Cart.BONE)

        val xs4 = col4(x, w)
        rp.drawDial(px, vp, m.id, 4,  "DENS", xs4[0], y + 108, 6, Cart.lane(1), nowMs)
        rp.drawDial(px, vp, m.id, 5,  "VAR",  xs4[1], y + 108, 6, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 6,  "RNG",  xs4[2], y + 108, 6, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 17, "BPM",  xs4[3], y + 108, 6, Cart.BONE, nowMs)

        val jy1 = y + h - 56; val jy2 = y + h - 24
        rp.drawJack(px, vp, m.id, 0, false, "CLK", xs4[0], jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 1, false, "RST", xs4[1], jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, false, "DNS", xs4[2], jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 3, false, "ROL", xs4[3], jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 0, true,  "PIT", xs4[0], jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, true,  "GAT", xs4[1], jy2, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, true,  "ACC", xs4[2], jy2, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 3, true,  "VEL", xs4[3], jy2, Cart.GOLD)
    }

    // ---- 102. QVCO·4 — Quad Precision 1V/Oct & Chord/Unison VCO ----
    private fun drawOscQvco4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val doc = rp.session.doc
        val modeIdx = doc.param(m.id, 1).roundToInt().coerceIn(0, 3)
        val waveIdx = doc.param(m.id, 2).roundToInt().coerceIn(0, 3)
        val modeLbl = arrayOf("INDEP", "UNISN", "CHORD", "OCTAV")[modeIdx]
        val waveLbl = arrayOf("SAW", "TRI", "PLS", "SIN")[waveIdx]

        // 4 live VCO activity LEDs + mode/wave selector bar
        rp.drawBtn(px, vp, m.id, 0, x + 8,  y + 18, 86, 15, "M:$modeLbl", true, Cart.lane(0))
        rp.drawBtn(px, vp, m.id, 1, x + 98, y + 18, 62, 15, "W:$waveLbl", true, Cart.GOLD)

        // Row 1: TUNE, SPREAD, PW, FM
        val xs4 = col4(x, w)
        rp.drawDial(px, vp, m.id, 0, "TUNE", xs4[0], y + 54, 7, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 3, "SPRD", xs4[1], y + 54, 7, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 4, "PW",   xs4[2], y + 54, 6, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 5, "FM",   xs4[3], y + 54, 6, Cart.lane(2), nowMs)

        // Row 2: 4 individual oscillator trims (T1..T4)
        rp.drawDial(px, vp, m.id, 6, "T1", xs4[0], y + 98, 6, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 7, "T2", xs4[1], y + 98, 6, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 8, "T3", xs4[2], y + 98, 6, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 9, "T4", xs4[3], y + 98, 6, Cart.BONE, nowMs)

        // Jack Bay: 6 IN (row 1: V1..V4 + row 2 left: FM, SPR) & 5 OUT (row 2 right + row 3)
        val jy1 = y + 140; val jy2 = y + 170; val jy3 = y + h - 24
        val xs5 = col5(x, w)
        rp.drawJack(px, vp, m.id, 0, false, "V1",  xs4[0], jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "V2",  xs4[1], jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 2, false, "V3",  xs4[2], jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 3, false, "V4",  xs4[3], jy1, Cart.lane(1))

        rp.drawJack(px, vp, m.id, 4, false, "FM",  x + 42,  jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 5, false, "SPR", x + 126, jy2, Cart.GOLD)

        rp.drawJack(px, vp, m.id, 0, true,  "O1",  xs5[0], jy3, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, true,  "O2",  xs5[1], jy3, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 2, true,  "O3",  xs5[2], jy3, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 3, true,  "O4",  xs5[3], jy3, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 4, true,  "MIX", xs5[4], jy3, Cart.GOLD)
    }

    // ---- 103. VOIC·4 — 4-Voice Inversion & Voice-Leading Chord Quantizer ----
    private fun drawCvVoic4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val doc = rp.session.doc
        val scIdx   = doc.param(m.id, 0).roundToInt().coerceIn(0, 15)
        val keyIdx  = doc.param(m.id, 1).roundToInt().coerceIn(0, 11)
        val qualIdx = doc.param(m.id, 2).roundToInt().coerceIn(0, 7)
        val invIdx  = doc.param(m.id, 3).roundToInt().coerceIn(0, 3)
        val voicIdx = doc.param(m.id, 4).roundToInt().coerceIn(0, 3)
        val bassLck = doc.param(m.id, 8) >= 0.5f
        val latch   = doc.param(m.id, 9) >= 0.5f

        val scLbl   = ParamFormat.WAVE6_SCALES[scIdx]
        val keyLbl  = arrayOf("C","C#","D","D#","E","F","F#","G","G#","A","A#","B")[keyIdx]
        val qualLbl = arrayOf("DIAT","MAJ7","MIN7","DOM7","SUS4","ADD9","MIN9","DIM7")[qualIdx]
        val invLbl  = arrayOf("ROOT","1ST","2ND","3RD")[invIdx]
        val voicLbl = arrayOf("CLOS","DRP2","OPEN","WIDE")[voicIdx]

        // Live 4-note chord display bar!
        px.frame(x + 6, y + 16, w - 12, 18, Cart.INK, Cart.lane(6))
        val notes = arrayOf("C","C#","D","D#","E","F","F#","G","G#","A","A#","B")
        val nStep = (w - 16) / 4
        for (v in 0 until 4) {
            val semi = rp.session.telemetry.auxVal(m.id, v).roundToInt()
            val nm = notes[((semi % 12) + 12) % 12]
            val oct = 4 + (if (semi >= 0) semi / 12 else (semi - 11) / 12)
            px.textCenter("$nm$oct", x + 8 + v * nStep + nStep / 2, y + 21, if (v == 0 && bassLck) Cart.GOLD else Cart.WHITE)
        }

        // Row 1: Scale, Key, Quality
        rp.drawBtn(px, vp, m.id, 0, x + 6,   y + 38, 56, 14, scLbl, true, Cart.lane(6))
        rp.drawBtn(px, vp, m.id, 1, x + 65,  y + 38, 32, 14, keyLbl, true, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 2, x + 100, y + 38, 54, 14, qualLbl, true, Cart.lane(1))

        // Row 2: Inversion, Voicing, BassLock, Latch
        rp.drawBtn(px, vp, m.id, 3, x + 6,   y + 55, 38, 14, invLbl, invIdx > 0, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 4, x + 47,  y + 55, 38, 14, voicLbl, voicIdx > 0, Cart.lane(6))
        rp.drawBtn(px, vp, m.id, 5, x + 88,  y + 55, 32, 14, "BAS", bassLck, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 6, x + 123, y + 55, 31, 14, if (latch) "LTC" else "CNT", latch, Cart.lane(4))

        // Dials: LEAD, STRUM, OCT
        val xs3 = col3(x, w)
        rp.drawDial(px, vp, m.id, 5, "LEAD", xs3[0], y + 92, 7, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 6, "STRM", xs3[1], y + 92, 7, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 7, "OCT",  xs3[2], y + 92, 7, Cart.BONE, nowMs)

        // Jacks: 5 IN, 5 OUT
        val xs5 = col5(x, w)
        val jy1 = y + h - 58; val jy2 = y + h - 24
        rp.drawJack(px, vp, m.id, 0, false, "ROT", xs5[0], jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "INV", xs5[1], jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, false, "QUL", xs5[2], jy1, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 3, false, "TRG", xs5[3], jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 4, false, "SPR", xs5[4], jy1, Cart.BONE)

        rp.drawJack(px, vp, m.id, 0, true,  "V1",  xs5[0], jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true,  "V2",  xs5[1], jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 2, true,  "V3",  xs5[2], jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 3, true,  "V4",  xs5[3], jy2, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 4, true,  "GT",  xs5[4], jy2, Cart.lane(4))
    }

    // ---- 104. WOGL·1 — Audio-Rate Chaos Randomizer + Attractor Snap ----
    private fun drawModWogl1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val doc = rp.session.doc
        val snapIdx = doc.param(m.id, 3).roundToInt().coerceIn(0, 2)
        val uni     = doc.param(m.id, 7) >= 0.5f
        val stepV   = rp.session.telemetry.auxVal(m.id, 0)
        val smthV   = rp.session.telemetry.auxVal(m.id, 1)
        val clkHi   = rp.session.telemetry.auxVal(m.id, 3) >= 0.5f
        val snapLbl = arrayOf("FREE", "SNAP 8", "SNAP 16")[snapIdx]

        // Live chaos bar display
        val gx = x + 6; val gy = y + 16; val gw = w - 12
        px.frame(gx, gy, gw, 20, Cart.INK, if (snapIdx > 0) Cart.GOLD else Cart.lane(2))
        val midX = gx + gw / 2
        val halfW = (gw - 8) / 2
        val sOff = ((stepV / 5f).coerceIn(-1f, 1f) * halfW).roundToInt()
        val mOff = ((smthV / 5f).coerceIn(-1f, 1f) * halfW).roundToInt()
        px.rect(midX, gy + 2, 1, 16, Cart.SLATE)
        px.rect(minOf(midX, midX + sOff), gy + 4, kotlin.math.abs(sOff).coerceAtLeast(2), 5, Cart.lane(2))
        px.rect(minOf(midX, midX + mOff), gy + 11, kotlin.math.abs(mOff).coerceAtLeast(2), 5, Cart.GOLD)
        if (clkHi) px.rect(gx + gw - 7, gy + 3, 4, 4, Cart.WHITE)

        // Snap & Range buttons
        rp.drawBtn(px, vp, m.id, 0, x + 6,  y + 40, 82, 14, snapLbl, snapIdx > 0, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 1, x + 92, y + 40, 50, 14, if (uni) "0..5V" else "±5V", uni, Cart.lane(2))

        // 2x3 Dials
        val xs3 = col3(x, w)
        rp.drawDial(px, vp, m.id, 0, "RATE", xs3[0], y + 74,  6, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 1, "CHAO", xs3[1], y + 74,  6, Cart.ERROR, nowMs)
        rp.drawDial(px, vp, m.id, 2, "INFL", xs3[2], y + 74,  6, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 4, "AUDP", xs3[0], y + 114, 6, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 5, "SLEW", xs3[1], y + 114, 6, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 6, "BRST", xs3[2], y + 114, 6, Cart.lane(4), nowMs)

        // Jacks: 4 IN + 6 OUT
        val xs4 = col4(x, w)
        val jy1 = y + h - 58; val jy2 = y + h - 24
        rp.drawJack(px, vp, m.id, 0, false, "CLK", xs4[0], jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 1, false, "RAT", xs4[1], jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "CHO", xs4[2], jy1, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 3, false, "SNP", xs4[3], jy1, Cart.GOLD)

        val xs6 = col6(x, w)
        rp.drawJack(px, vp, m.id, 0, true,  "STP", xs6[0], jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 1, true,  "SMT", xs6[1], jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, true,  "WOG", xs6[2], jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 3, true,  "RNG", xs6[3], jy2, Cart.lane(7))
        rp.drawJack(px, vp, m.id, 4, true,  "BRS", xs6[4], jy2, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 5, true,  "CLK", xs6[5], jy2, Cart.lane(4))
    }

    // ---- 105. CENT·3 — 3-Voice Harmonic Centroid & Vowel-Tilt Synth ----
    private fun drawVoxCent3(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val doc = rp.session.doc
        val intIdx = doc.param(m.id, 4).roundToInt().coerceIn(0, 7)
        val frozen = doc.param(m.id, 6) >= 0.5f || rp.session.telemetry.auxVal(m.id, 2) >= 0.5f
        val cent   = rp.session.telemetry.auxVal(m.id, 0).coerceIn(0f, 1f)
        val tilt   = rp.session.telemetry.auxVal(m.id, 1).coerceIn(0f, 1f)
        val intLbl = arrayOf("MAJ", "MIN", "5TH", "SUS4", "MAJ7", "MIN7", "OCT", "JUST")[intIdx]

        // Mini spectral centroid + vowel visualizer
        val gx = x + 6; val gy = y + 16; val gw = w - 12
        px.frame(gx, gy, gw, 26, Cart.INK, if (frozen) Cart.lane(6) else Cart.lane(7))
        val barW = (gw - 10) / 8
        for (p in 0 until 8) {
            val d = p.toFloat() - (0.5f + cent * 6.8f)
            val amp = kotlin.math.exp(-(d * d) / 4.5f)
            val bh = (amp * 18f).roundToInt().coerceIn(2, 18)
            px.rect(gx + 5 + p * barW, gy + 22 - bh, (barW - 2).coerceAtLeast(3), bh, if (frozen) Cart.lane(6) else Cart.lane(7))
        }
        val vowChar = arrayOf("A", "E", "I", "O", "U")[(tilt * 4f).roundToInt().coerceIn(0, 4)]
        px.text(vowChar, gx + gw - 10, gy + 3, Cart.GOLD)

        // Interval & Freeze buttons
        rp.drawBtn(px, vp, m.id, 0, x + 6,  y + 46, 74, 14, "INT:$intLbl", true, Cart.lane(7))
        rp.drawBtn(px, vp, m.id, 1, x + 84, y + 46, 66, 14, if (frozen) "❄ FRZ" else "FREEZE", frozen, Cart.lane(6))

        // 2x4 Dials
        val xs4 = col4(x, w)
        rp.drawDial(px, vp, m.id, 0,  "TUNE", xs4[0], y + 80,  6, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 1,  "TONC", xs4[1], y + 80,  6, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2,  "CENT", xs4[2], y + 80,  6, Cart.lane(7), nowMs)
        rp.drawDial(px, vp, m.id, 3,  "FLUX", xs4[3], y + 80,  6, Cart.lane(6), nowMs)

        rp.drawDial(px, vp, m.id, 5,  "TILT", xs4[0], y + 120, 6, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 7,  "DEC",  xs4[1], y + 120, 6, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 8,  "DET",  xs4[2], y + 120, 6, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 10, "LVL",  xs4[3], y + 120, 6, Cart.lane(7), nowMs)

        // 6 IN (top jack row) + 3 OUT (bottom jack row)
        val xs6 = col6(x, w)
        val jy1 = y + h - 56; val jy2 = y + h - 24
        rp.drawJack(px, vp, m.id, 0, false, "V/O", xs6[0], jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "GAT", xs6[1], jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, false, "CNT", xs6[2], jy1, Cart.lane(7))
        rp.drawJack(px, vp, m.id, 3, false, "FLX", xs6[3], jy1, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 4, false, "TLT", xs6[4], jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 5, false, "FRZ", xs6[5], jy1, Cart.lane(6))

        val xs3 = col3(x, w)
        rp.drawJack(px, vp, m.id, 0, true, "HARM", xs3[0], jy2, Cart.lane(7))
        rp.drawJack(px, vp, m.id, 1, true, "CHIM", xs3[1], jy2, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 2, true, "SUB",  xs3[2], jy2, Cart.GOLD)
    }

    // ---- 106. ESP·1 — External Signal Processor & Pitch-to-CV ----
    private fun drawPlayEsp1(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val doc = rp.session.doc
        val quant = doc.param(m.id, 8) >= 0.5f
        val envV  = rp.session.telemetry.auxVal(m.id, 0).coerceIn(0f, 10f)
        val gateH = rp.session.telemetry.auxVal(m.id, 1) >= 0.5f
        val detHz = rp.session.telemetry.auxVal(m.id, 2).coerceIn(20f, 3000f)
        val clip  = rp.session.telemetry.auxVal(m.id, 3) >= 0.5f

        // Live Pitch-to-CV + Env meter readout
        val gx = x + 6; val gy = y + 16; val gw = w - 12
        px.frame(gx, gy, gw, 26, Cart.INK, if (clip) Cart.ERROR else if (gateH) Cart.GOLD else Cart.SLATE)
        val hzTxt = "${detHz.roundToInt()} HZ"
        px.text(hzTxt, gx + 5, gy + 4, if (gateH) Cart.GOLD else Cart.BONE)
        if (clip) px.textRight("CLIP", gx + gw - 5, gy + 4, Cart.ERROR)
        else if (gateH) px.textRight("TRIG", gx + gw - 5, gy + 4, Cart.lane(4))
        // Envelope bar
        val barW = ((envV / 10f) * (gw - 10)).roundToInt().coerceIn(0, gw - 10)
        px.rect(gx + 5, gy + 16, gw - 10, 5, Cart.DEEP)
        if (barW > 0) px.rect(gx + 5, gy + 16, barW, 5, if (clip) Cart.ERROR else Cart.lane(5))

        // Quantize toggle
        rp.drawBtn(px, vp, m.id, 0, x + 6, y + 46, w - 12, 14, if (quant) "PITCH QNT: SEMI" else "PITCH QNT: FREE", quant, Cart.GOLD)

        // 2x4 Dials
        val xs4 = col4(x, w)
        rp.drawDial(px, vp, m.id, 0, "GAIN", xs4[0], y + 80,  6, Cart.ERROR, nowMs)
        rp.drawDial(px, vp, m.id, 1, "LO.C", xs4[1], y + 80,  6, Cart.lane(5), nowMs)
        rp.drawDial(px, vp, m.id, 2, "HI.C", xs4[2], y + 80,  6, Cart.lane(5), nowMs)
        rp.drawDial(px, vp, m.id, 5, "THR",  xs4[3], y + 80,  6, Cart.GOLD, nowMs)

        rp.drawDial(px, vp, m.id, 3, "ATK",  xs4[0], y + 120, 6, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 4, "REL",  xs4[1], y + 120, 6, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 6, "SMTH", xs4[2], y + 120, 6, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 7, "OFS",  xs4[3], y + 120, 6, Cart.BONE, nowMs)

        // Jacks: 3 IN + 5 OUT
        val xs3 = col3(x, w)
        val xs5 = col5(x, w)
        val jy1 = y + h - 56; val jy2 = y + h - 24
        rp.drawJack(px, vp, m.id, 0, false, "IN",  xs3[0], jy1, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 1, false, "BPF", xs3[1], jy1, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 2, false, "THR", xs3[2], jy1, Cart.GOLD)

        rp.drawJack(px, vp, m.id, 0, true,  "AMP", xs5[0], jy2, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 1, true,  "BPF", xs5[1], jy2, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 2, true,  "ENV", xs5[2], jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 3, true,  "TRG", xs5[3], jy2, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 4, true,  "PIT", xs5[4], jy2, Cart.GOLD)
    }

    // ---- 107. LOOP·4 — 4-Track Micro-Cassette Varispeed Looper ----
    private fun drawFxLoop4(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val doc = rp.session.doc
        val selTrk  = doc.param(m.id, 0).roundToInt().coerceIn(0, 3)
        val recOn   = doc.param(m.id, 1) >= 0.5f
        val syncLen = doc.param(m.id, 6).roundToInt().coerceIn(0, 3)
        val paused  = doc.param(m.id, 24) >= 0.5f
        val lenLbl  = "${syncLen + 1}S"

        if (m.isWideActive()) {
            // Studio Wide Mode (312 px): 4 side-by-side Micro-Cassette Tape Decks with spinning reels, vertical faders, SPD & REV!
            val gx = x + 6; val gy = y + 16; val gw = w - 12
            val deckW = gw / 4 // 75px per track -> 4*75 = 300
            val startX = x + (w - deckW * 4) / 2

            for (t in 0 until 4) {
                val tx = startX + t * deckW
                val selected = (t == selTrk)
                val revOn = doc.param(m.id, 16 + t) >= 0.5f
                val headPh = rp.session.telemetry.auxVal(m.id, t).coerceIn(0f, 1f)
                val recording = selected && recOn && !paused

                px.frame(tx + 1, gy, deckW - 2, 108, Cart.INK, if (recording) Cart.ERROR else if (selected) Cart.GOLD else Cart.SLATE)
                // Track select button header (sub 10..13)
                rp.drawBtn(px, vp, m.id, 10 + t, tx + 3, gy + 3, deckW - 6, 13, if (recording) "● T${t + 1}" else "TRK ${t + 1}", selected, if (recording) Cart.ERROR else Cart.GOLD)

                // Cassette window with twin spinning reels + playhead progress line!
                val wx = tx + 5; val wy = gy + 19; val ww = deckW - 10; val wh = 22
                px.rect(wx, wy, ww, wh, Cart.DEEP)
                val ang = headPh * TWO_PI_F * 4f
                for (ri in 0..1) {
                    val rcx = wx + (if (ri == 0) 15 else ww - 15)
                    val rcy = wy + 10
                    px.ring(rcx, rcy, 6, if (recording) Cart.ERROR else Cart.lane(3))
                    val sx = rcx + (cos(ang) * 4.5f).roundToInt()
                    val sy = rcy + (sin(ang) * 4.5f).roundToInt()
                    px.line(rcx, rcy, sx, sy, if (selected) Cart.GOLD else Cart.WHITE)
                }
                val phX = wx + 2 + ((ww - 4) * headPh).roundToInt()
                px.rect(wx + 2, wy + wh - 3, ww - 4, 2, Cart.BAND)
                px.rect(phX - 1, wy + wh - 4, 3, 4, if (recording) Cart.ERROR else Cart.GOLD)

                // Left side: vertical LVL fader (KIND_DIAL param 8+t); Right side: SPD dial (12+t) + REV pill (20+t)
                drawVertBar(rp, px, vp, m.id, 8 + t, "L${t + 1}", tx + 5, gy + 44, 22, 60, Cart.lane(3), selected)
                rp.drawDial(px, vp, m.id, 12 + t, "SPD", tx + 48, gy + 60, 7, Cart.GOLD, nowMs)
                rp.drawBtn(px, vp, m.id, 20 + t, tx + 31, gy + 86, 38, 15, if (revOn) "◀REV" else "FWD▶", revOn, Cart.lane(6))
            }

            // Master transport + 4 studio tape dials
            rp.drawBtn(px, vp, m.id, 1, x + 8,   y + 129, 44, 15, if (recOn) "●REC" else "REC", recOn, Cart.ERROR)
            rp.drawBtn(px, vp, m.id, 2, x + 55,  y + 129, 32, 15, lenLbl, true, Cart.lane(3))
            rp.drawBtn(px, vp, m.id, 3, x + 90,  y + 129, 34, 15, "CLR", false, Cart.ERROR)
            rp.drawBtn(px, vp, m.id, 4, x + 127, y + 129, 32, 15, if (paused) "▶" else "⏸", paused, Cart.GOLD)

            rp.drawDial(px, vp, m.id, 2, "DUB", x + 182, y + 139, 6, Cart.ERROR, nowMs)
            rp.drawDial(px, vp, m.id, 3, "WOB", x + 218, y + 139, 6, Cart.lane(3), nowMs)
            rp.drawDial(px, vp, m.id, 4, "TON", x + 254, y + 139, 6, Cart.lane(6), nowMs)
            rp.drawDial(px, vp, m.id, 5, "MIX", x + 290, y + 139, 6, Cart.GOLD, nowMs)

            // 6 IN (left half) + 6 OUT (right half)
            val jy = y + h - 30
            rp.drawJack(px, vp, m.id, 0, false, "L",   x + 18,  jy, Cart.lane(3))
            rp.drawJack(px, vp, m.id, 1, false, "R",   x + 42,  jy, Cart.lane(3))
            rp.drawJack(px, vp, m.id, 2, false, "CLK", x + 66,  jy, Cart.lane(4))
            rp.drawJack(px, vp, m.id, 3, false, "REC", x + 90,  jy, Cart.ERROR)
            rp.drawJack(px, vp, m.id, 4, false, "SPD", x + 114, jy, Cart.GOLD)
            rp.drawJack(px, vp, m.id, 5, false, "DUB", x + 138, jy, Cart.lane(6))
            px.rect(x + 154, jy - 12, 1, 24, Cart.SLATE)
            rp.drawJack(px, vp, m.id, 0, true,  "ML",  x + 170, jy, Cart.GOLD)
            rp.drawJack(px, vp, m.id, 1, true,  "MR",  x + 196, jy, Cart.GOLD)
            rp.drawJack(px, vp, m.id, 2, true,  "T1",  x + 222, jy, Cart.lane(3))
            rp.drawJack(px, vp, m.id, 3, true,  "T2",  x + 248, jy, Cart.lane(3))
            rp.drawJack(px, vp, m.id, 4, true,  "T3",  x + 274, jy, Cart.lane(3))
            rp.drawJack(px, vp, m.id, 5, true,  "T4",  x + 298, jy, Cart.lane(3))
            return
        }

        // Compact Mode (180 px): 4 track tabs + live playhead bars + active track LVL/SPD/REV + master tape controls
        val gx = x + 6; val gy = y + 16; val gw = w - 12
        val tabW = gw / 4 // 42px each
        for (t in 0 until 4) {
            val tx = gx + t * tabW
            val selected = (t == selTrk)
            val revOn = doc.param(m.id, 16 + t) >= 0.5f
            val headPh = rp.session.telemetry.auxVal(m.id, t).coerceIn(0f, 1f)
            val recording = selected && recOn && !paused
            rp.drawBtn(px, vp, m.id, 10 + t, tx + 1, gy, tabW - 2, 14, if (revOn) "◀T${t + 1}" else "T${t + 1}", selected, if (recording) Cart.ERROR else Cart.GOLD)
            // Mini playhead progress strip under each tab
            px.rect(tx + 2, gy + 16, tabW - 4, 4, Cart.DEEP)
            val pxPos = tx + 2 + ((tabW - 6) * headPh).roundToInt()
            px.rect(pxPos, gy + 16, 3, 4, if (recording) Cart.ERROR else if (selected) Cart.GOLD else Cart.lane(3))
        }

        // Transport row: REC, REV(sel), LEN, CLR, PAUSE
        val selRev = doc.param(m.id, 16 + selTrk) >= 0.5f
        rp.drawBtn(px, vp, m.id, 1, x + 6,   y + 40, 38, 15, if (recOn) "●REC" else "REC", recOn, Cart.ERROR)
        rp.drawBtn(px, vp, m.id, 5, x + 47,  y + 40, 32, 15, if (selRev) "REV" else "FWD", selRev, Cart.lane(6))
        rp.drawBtn(px, vp, m.id, 2, x + 82,  y + 40, 28, 15, lenLbl, true, Cart.lane(3))
        rp.drawBtn(px, vp, m.id, 3, x + 113, y + 40, 30, 15, "CLR", false, Cart.ERROR)
        rp.drawBtn(px, vp, m.id, 4, x + 146, y + 40, 28, 15, if (paused) "▶" else "⏸", paused, Cart.GOLD)

        // Row 1 Dials: Active track LVL, SPD + global DUB, MIX
        val xs4 = col4(x, w)
        rp.drawDial(px, vp, m.id, 8 + selTrk,  "LVL", xs4[0], y + 78,  6, Cart.lane(3), nowMs)
        rp.drawDial(px, vp, m.id, 12 + selTrk, "SPD", xs4[1], y + 78,  6, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2,           "DUB", xs4[2], y + 78,  6, Cart.ERROR, nowMs)
        rp.drawDial(px, vp, m.id, 5,           "MIX", xs4[3], y + 78,  6, Cart.lane(6), nowMs)

        // Row 2 Dials: WOB, TON, PAN(sel)
        val xs3 = col3(x, w)
        rp.drawDial(px, vp, m.id, 3,            "WOB", xs3[0], y + 118, 6, Cart.lane(3), nowMs)
        rp.drawDial(px, vp, m.id, 4,            "TON", xs3[1], y + 118, 6, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 20 + selTrk,  "PAN", xs3[2], y + 118, 6, Cart.BONE, nowMs)

        // 6 IN + 6 OUT
        val xs6 = col6(x, w)
        val jy1 = y + h - 56; val jy2 = y + h - 24
        rp.drawJack(px, vp, m.id, 0, false, "L",   xs6[0], jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "R",   xs6[1], jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 2, false, "CLK", xs6[2], jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 3, false, "REC", xs6[3], jy1, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 4, false, "SPD", xs6[4], jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 5, false, "DUB", xs6[5], jy1, Cart.lane(6))

        rp.drawJack(px, vp, m.id, 0, true,  "ML",  xs6[0], jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true,  "MR",  xs6[1], jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, true,  "T1",  xs6[2], jy2, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 3, true,  "T2",  xs6[3], jy2, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 4, true,  "T3",  xs6[4], jy2, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 5, true,  "T4",  xs6[5], jy2, Cart.lane(3))
    }

    private const val TWO_PI_F = (2.0 * PI).toFloat()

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
