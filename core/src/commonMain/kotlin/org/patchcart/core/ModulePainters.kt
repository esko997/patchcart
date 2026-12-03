package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.Px
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Bespoke Cartridge pixel-art faceplates for all 21 v1 modules (fixed 3U height = 228 px).
 */
internal object ModulePainters {

    fun drawBody(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        when (m.kind) {
            ModuleKind.VCO_COMPLEX -> drawVco(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VCF_SVF     -> drawVcf(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.ENV_FUNC    -> drawEnv(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.LFO_NOISE   -> drawLfo(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.SEQ_8       -> drawSeq(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.BUS_6       -> drawBus(rp, px, vp, m, x, y, w, h)
            ModuleKind.OUT_MASTER  -> drawMasterOut(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VCA_MIX     -> drawVcaMix(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.DLY_BBD     -> drawDelay(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.KEYS_PAD    -> drawKeysPad(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.REC_WAV     -> drawRecWav(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VCO_TZFM    -> drawVcoTzfm(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VCF_LADDER  -> drawVcfLadder(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.ENV_ADSR    -> drawEnvAdsr(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.FOLD_RING   -> drawFoldRing(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.REV_SPRING  -> drawReverb(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.CLK_LOGIC   -> drawClkLogic(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.UTIL_ATTEN  -> drawUtil(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.A151_SWITCH -> drawA151(rp, px, vp, m, x, y, w, h)
            ModuleKind.A156_QUANT  -> drawA156(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.A170_SLEW   -> drawA170(rp, px, vp, m, x, y, w, h, nowMs)
            else -> ModulePaintersV2.drawBody(rp, px, vp, m, x, y, w, h, nowMs)
        }
    }

    // ---- 0. VCO·1 ----
    private fun drawVco(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        val midY = dy + dh / 2
        px.rect(dx + 3, midY, dw - 6, 1, Cart.BAND)
        val wave = rp.session.doc.param(m.id, 2).roundToInt().coerceIn(0, 2)
        val fold = rp.session.doc.param(m.id, 3)
        val drive = 1f + fold * 4f
        var prevY = midY
        val innerW = dw - 6
        val anim = if (px.full) (nowMs % 10000L) * 0.008f else 0f
        for (i in 0 until innerW) {
            val ph = (i.toFloat() / innerW) * (PI * 4).toFloat() + anim
            val raw = when (wave) {
                0 -> (((ph / PI.toFloat()) % 2f + 2f) % 2f) - 1f
                1 -> 2f * abs((((ph / PI.toFloat()) % 2f + 2f) % 2f) - 1f) - 1f
                else -> if (sin(ph) >= 0f) 0.85f else -0.85f
            }
            val yy = (midY - sin(raw * drive * 1.25f) * 9f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, Cart.lane(0), 1)
            prevY = yy
        }
        val names = arrayOf("SAW", "TRI", "PLS")
        for (i in 0..2) rp.drawBtn(px, vp, m.id, i, x + 6 + i * 27, y + 47, 25, 12, names[i], wave == i, Cart.lane(0))
        rp.drawDial(px, vp, m.id, 0, "FREQ", x + w / 2, y + 80, 12, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 3, "FOLD", x + 24, y + 124, 8, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 4, "FM",   x + w - 24, y + 124, 8, Cart.lane(0), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "V/O", x + 20, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "FM",  x + 46, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, false, "FLD", x + 72, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + 22, jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, true,  "SUB", x + 46, jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 2, true,  "SIN", x + 70, jy2, Cart.lane(0))
    }

    // ---- 1. VCF·1 ----
    private fun drawVcf(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        val cut = rp.session.doc.param(m.id, 0)
        val res = rp.session.doc.param(m.id, 1)
        val mode = rp.session.doc.param(m.id, 3).roundToInt().coerceIn(0, 2)
        val cutX = 6 + (cut * (dw - 18)).roundToInt()
        var prevY = dy + dh - 5
        for (i in 0 until dw - 6) {
            val dist = (i - cutX) / 9f
            val resp = when (mode) {
                0 -> 1f / (1f + exp(dist * 1.4f))
                1 -> exp(-dist * dist * 0.65f)
                else -> 1f / (1f + exp(-dist * 1.4f))
            }
            val yv = (resp * 0.65f + exp(-dist * dist * 2.2f) * res * 0.85f).coerceIn(0f, 1.15f)
            val yy = (dy + dh - 4 - yv * 18f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, Cart.lane(1), 1)
            prevY = yy
        }
        val names = arrayOf("LP", "BP", "HP")
        for (i in 0..2) rp.drawBtn(px, vp, m.id, i, x + 7 + i * 25, y + 47, 23, 12, names[i], mode == i, Cart.lane(1))
        rp.drawDial(px, vp, m.id, 0, "CUT", x + w / 2, y + 80, 12, Cart.lane(1), nowMs)
        rp.drawDial(px, vp, m.id, 1, "RES", x + 23, y + 124, 8, Cart.lane(1), nowMs)
        rp.drawDial(px, vp, m.id, 2, "ENV", x + w - 23, y + 124, 8, Cart.lane(2), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN",  x + 20, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "CV",  x + 44, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "FM",  x + 68, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + 44, jy2, Cart.lane(1))
    }

    // ---- 2. ENV·1 ----
    private fun drawEnv(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        val rise = rp.session.doc.param(m.id, 0)
        val fall = rp.session.doc.param(m.id, 1)
        val loop = rp.session.doc.param(m.id, 2) >= 0.5f
        val ax = dx + 4 + (rise * 24f).roundToInt()
        val fx = (ax + 6 + (fall * 28f).roundToInt()).coerceAtMost(dx + dw - 5)
        px.line(dx + 4, dy + dh - 4, ax, dy + 5, Cart.lane(2), 1)
        px.line(ax, dy + 5, fx, dy + dh - 4, Cart.lane(2), 1)
        val lvlH = (rp.session.telemetry.auxVal(m.id, 0).coerceIn(0f, 1f) * (dh - 8)).roundToInt()
        if (lvlH > 0) px.rect(dx + dw - 6, dy + dh - 4 - lvlH, 3, lvlH, Cart.GOLD)

        rp.drawBtn(px, vp, m.id, 0, x + 6,  y + 47, 36, 12, if (loop) "LOOP" else "1-SH", loop, Cart.lane(2))
        rp.drawBtn(px, vp, m.id, 1, x + 44, y + 47, 28, 12, "PING", false, Cart.GOLD)
        rp.drawDial(px, vp, m.id, 0, "RISE", x + w / 2, y + 80, 10, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 1, "FALL", x + w / 2, y + 122, 10, Cart.lane(2), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "TRG", x + 22, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "MOD", x + w - 22, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "ENV", x + 22, jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 1, true,  "EOC", x + w - 22, jy2, Cart.lane(3))
    }

    // ---- 3. LFO·1 ----
    private fun drawLfo(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        val midY = dy + dh / 2
        px.rect(dx + 3, midY, dw - 6, 1, Cart.BAND)
        val shape = rp.session.doc.param(m.id, 2).roundToInt().coerceIn(0, 4)
        val amt = rp.session.doc.param(m.id, 1)
        val anim = if (px.full) (nowMs % 10000L) * 0.004f else 0f
        var prevY = midY
        for (i in 0 until dw - 6) {
            val t = (i.toFloat() / (dw - 6)) * (PI * 2).toFloat() + anim
            val v = when (shape) {
                0 -> sin(t)
                1 -> 1f - 4f * abs(((t / (PI * 2).toFloat()) % 1f + 1f) % 1f - 0.5f)
                2 -> 2f * (((t / (PI * 2).toFloat()) % 1f + 1f) % 1f) - 1f
                3 -> if (sin(t) >= 0f) 1f else -1f
                else -> sin((t * 1.8f).toInt() * 3.7f)
            } * amt
            val yy = (midY - v * 9f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, Cart.lane(4), 1)
            prevY = yy
        }
        val names = arrayOf("SINE", "TRI", "SAW", "SQR", "S&H")
        rp.drawBtn(px, vp, m.id, 0, x + 12, y + 47, w - 24, 12, names[shape], true, Cart.lane(4))
        rp.drawDial(px, vp, m.id, 0, "RATE", x + w / 2, y + 80, 10, Cart.lane(4), nowMs)
        rp.drawDial(px, vp, m.id, 1, "AMT",  x + w / 2, y + 122, 10, Cart.lane(4), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "CV",  x + 22, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 1, false, "RST", x + w - 22, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 0, true,  "A",   x + 20, jy2, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, true,  "NS",  x + 41, jy2, Cart.FOG)
        rp.drawJack(px, vp, m.id, 3, true,  "S&H", x + 62, jy2, Cart.lane(4))
    }

    // ---- 4. SEQ·8 ----
    private fun drawSeq(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val activeStep = rp.session.telemetry.auxVal(m.id, 0).roundToInt().coerceIn(0, 7)
        val running = rp.session.doc.param(m.id, 1) >= 0.5f
        val gx = x + 7; val gy = y + 18; val barW = 14; val gap = 3; val barH = 58
        px.frame(gx - 2, gy - 2, 8 * (barW + gap) + 2, barH + 18, Cart.INK, Cart.SLATE)
        for (i in 0 until 8) {
            val bx = gx + i * (barW + gap)
            val semi = rp.session.doc.param(m.id, 2 + i).coerceIn(0f, 12f)
            val gateOn = rp.session.doc.param(m.id, 10 + i) >= 0.5f
            val cur = i == activeStep && running
            val fillH = (4 + (semi / 12f) * (barH - 8)).roundToInt()
            val col = if (cur) Cart.GOLD else if (gateOn) Cart.lane(3) else Cart.SLATE
            px.rect(bx, gy + barH - fillH, barW, fillH, col)
            if (cur) px.rect(bx, gy + barH - fillH, barW, 2, Cart.WHITE)
            // Pitch bar hit target (A+stick/drag adjusts pitch, B toggles gate)
            val tid = TargetId.pack(TargetId.KIND_SEQ_STEP, m.id, i)
            if (!rp.isLayoutOnly) {
                if (rp.isFocused(vp, tid)) px.cursor(bx - 1, gy - 1, barW + 2, barH + 2, rp.session.heldAdjust)
                vp.hits.add(tid, TargetId.KIND_SEQ_STEP, bx, gy, barW, barH)
            }

            // Dedicated visible Step Gate ON/OFF toggle button right below each pitch bar (tap or press A!)
            val gBy = gy + barH + 3
            val gTid = TargetId.pack(TargetId.KIND_BTN, m.id, 10 + i)
            val gFoc = rp.isFocused(vp, gTid)
            px.rect(bx, gBy, barW, 11, Cart.INK)
            px.rect(bx + 1, gBy + 1, barW - 2, 9, if (gateOn) (if (cur) Cart.GOLD else Cart.lane(2)) else Cart.DEEP)
            px.textCenter(if (gateOn) "●" else "○", bx + barW / 2, gBy + 2, if (gateOn) Cart.ON_ACCENT else Cart.FOG)
            if (!rp.isLayoutOnly) {
                if (gFoc) px.cursor(bx - 1, gBy - 1, barW + 2, 13, false)
                vp.hits.add(gTid, TargetId.KIND_BTN, bx, gBy, barW, 12)
            }
        }
        px.text("GATES: TAP ●/○ OR B", x + 10, y + 96, Cart.FOG)
        rp.drawBtn(px, vp, m.id, 0, x + 10, y + 108, 48, 15, if (running) "► RUN" else "■ STOP", running, Cart.lane(3))
        val bpm = (40f + rp.session.doc.param(m.id, 0) * 180f).roundToInt()
        px.text("$bpm BPM", x + 10, y + 128, Cart.FOG)
        rp.drawDial(px, vp, m.id, 0, "TEMPO", x + 106, y + 116, 11, Cart.lane(3), nowMs)

        val jy = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 22, jy, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "RST", x + 54, jy, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 0, true,  "PIT", x + 92, jy, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, true,  "GAT", x + 126, jy, Cart.lane(2))
    }

    // ---- 5. BUS·6 (4 Selectable Banks: A=B1-B6, B=B7-B12, C=B13-B18, D=B19-B24) ----
    private fun drawBus(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int) {
        val bank = rp.session.doc.param(m.id, 0).roundToInt().coerceIn(0, 3)
        val bankTags = arrayOf("A:1-6", "B:7-12", "C:13-18", "D:19-24")
        val bankAccents = intArrayOf(Cart.lane(6), Cart.lane(0), Cart.lane(2), Cart.lane(3))
        rp.drawBtn(px, vp, m.id, 0, x + 5, y + 16, w - 10, 12, bankTags[bank], bank > 0, bankAccents[bank])

        val baseCh = bank * 6 + 1
        val cols = intArrayOf(Cart.lane(1), Cart.lane(2), Cart.lane(4), Cart.lane(3), Cart.lane(6), Cart.lane(6))
        val spacing = ((h - 36) / 6).coerceAtLeast(28)
        for (i in 0 until 6) {
            val cy = y + 42 + i * spacing
            val active = abs(rp.session.telemetry.outPeak(m.id, i)) > 0.05f
            if (active) {
                px.rect(x + 4, cy - 6, w - 8, 13, Cart.BAND)
                px.rect(x + 4, cy - 6, 2, 13, bankAccents[bank])
            }
            rp.drawJack(px, vp, m.id, i, false, "", x + 13, cy, cols[i])
            px.textCenter("B${baseCh + i}", x + w / 2, cy - 3, if (active) Cart.BONE else Cart.FOG)
            rp.drawJack(px, vp, m.id, i, true, "", x + w - 13, cy, cols[i])
        }
    }

    // ---- 6. OUT·M ----
    private fun drawMasterOut(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 5; val dy = y + 16; val dw = w - 10; val dh = 46
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        val midY = dy + dh / 2
        px.rect(dx + 3, midY, dw - 6, 1, Cart.BAND)
        var prevY = midY
        val innerW = dw - 6
        for (i in 0 until innerW) {
            val idx = (i * rp.session.telemetry.scope.size / innerW).coerceIn(0, rp.session.telemetry.scope.lastIndex)
            val yy = (midY - rp.session.telemetry.scope[idx] * 17f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, Cart.GOLD, 1)
            prevY = yy
        }
        val vy = y + 67
        val litL = (rp.session.telemetry.masterPeakL * 11f).roundToInt().coerceIn(0, 10)
        val litR = (rp.session.telemetry.masterPeakR * 11f).roundToInt().coerceIn(0, 10)
        px.text("L", x + 7, vy, Cart.FOG); px.text("R", x + 7, vy + 9, Cart.FOG)
        for (i in 0 until 10) {
            val col = if (i >= 8) Cart.ERROR else if (i >= 6) Cart.GOLD else Cart.lane(0)
            px.rect(x + 15 + i * 5, vy, 4, 6, if (i < litL) col else Cart.DEEP)
            px.rect(x + 15 + i * 5, vy + 9, 4, 6, if (i < litR) col else Cart.DEEP)
        }
        rp.drawDial(px, vp, m.id, 0, "LEVEL", x + w / 2, y + 114, 12, Cart.GOLD, nowMs)
        val jy = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN L", x + 20, jy, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 1, false, "IN R", x + w - 20, jy, Cart.lane(5))
    }

    // ---- 7. VCA·2 (Dual VCA + 4-Ch Mixer) ----
    private fun drawVcaMix(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val exp = rp.session.doc.param(m.id, 4) >= 0.5f
        rp.drawBtn(px, vp, m.id, 0, x + 10, y + 17, w - 20, 12, if (exp) "EXP VCA" else "LIN VCA", exp, Cart.lane(0))

        rp.drawDial(px, vp, m.id, 0, "CH1", x + 24, y + 52, 8, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 1, "CH2", x + w - 24, y + 52, 8, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 2, "AUX3", x + 24, y + 96, 8, Cart.FOG, nowMs)
        rp.drawDial(px, vp, m.id, 3, "AUX4", x + w - 24, y + 96, 8, Cart.FOG, nowMs)

        val jy1 = y + h - 82; val jy2 = y + h - 52; val jy3 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN1", x + 19, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "CV1", x + 45, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "IN2", x + 71, jy1, Cart.lane(0))

        rp.drawJack(px, vp, m.id, 3, false, "CV2", x + 19, jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 4, false, "AX3", x + 45, jy2, Cart.FOG)
        rp.drawJack(px, vp, m.id, 5, false, "AX4", x + 71, jy2, Cart.FOG)

        rp.drawJack(px, vp, m.id, 0, true,  "O1",  x + 19, jy3, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, true,  "O2",  x + 45, jy3, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 2, true,  "MIX", x + 71, jy3, Cart.GOLD)
    }

    // ---- 8. DLY·1 (Stereo BBD / Tape Delay) ----
    private fun drawDelay(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        val time = rp.session.doc.param(m.id, 0)
        val fdbk = rp.session.doc.param(m.id, 1)
        val step = 4 + (time * 10f).roundToInt()
        var amp = 1f
        var tx = dx + 5
        while (tx < dx + dw - 5 && amp > 0.08f) {
            val th = (amp * (dh - 9)).roundToInt().coerceAtLeast(2)
            px.rect(tx, dy + dh - 4 - th, 2, th, if (tx == dx + 5) Cart.BONE else Cart.lane(5))
            amp *= (0.28f + fdbk * 0.65f)
            tx += step
        }
        rp.drawDial(px, vp, m.id, 0, "TIME", x + w / 2, y + 66, 10, Cart.lane(5), nowMs)
        rp.drawDial(px, vp, m.id, 1, "FDBK", x + 23, y + 112, 8, Cart.lane(5), nowMs)
        rp.drawDial(px, vp, m.id, 2, "MIX",  x + w - 23, y + 112, 8, Cart.lane(5), nowMs)
        rp.drawDial(px, vp, m.id, 3, "TONE", x + 23, y + 150, 7, Cart.FOG, nowMs)
        rp.drawDial(px, vp, m.id, 4, "SPRD", x + w - 23, y + 150, 7, Cart.FOG, nowMs)

        val jy = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN",  x + 16, jy, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 2, false, "CV",  x + 36, jy, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "L",   x + 56, jy, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 1, true,  "R",   x + 74, jy, Cart.lane(5))
    }

    // ---- 9. KEYS·1 (Playable Pixel Keyboard + XY Mod Pad) ----
    private fun drawKeysPad(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val heldSemi = if (rp.session.doc.param(m.id, 1) >= 0.5f) rp.session.doc.param(m.id, 0).roundToInt() else -1
        val oct = rp.session.doc.param(m.id, 2).roundToInt() + 4

        // Top row: Oct -/+, Glide dial, and XY Touch Mod Pad!
        rp.drawBtn(px, vp, m.id, 0, x + 8,  y + 20, 22, 14, "O-", false, Cart.lane(0))
        px.text("C$oct", x + 34, y + 23, Cart.GOLD)
        rp.drawBtn(px, vp, m.id, 1, x + 52, y + 20, 22, 14, "O+", false, Cart.lane(0))
        rp.drawDial(px, vp, m.id, 3, "GLIDE", x + 98, y + 36, 8, Cart.lane(0), nowMs)

        // XY Pad
        val padX = x + 138; val padY = y + 17; val padW = 60; val padH = 48
        px.frame(padX, padY, padW, padH, Cart.INK, Cart.lane(6))
        px.rect(padX + padW / 2, padY + 3, 1, padH - 6, Cart.BAND)
        px.rect(padX + 3, padY + padH / 2, padW - 6, 1, Cart.BAND)
        val dotX = padX + 4 + (rp.session.doc.param(m.id, 4) * (padW - 10)).roundToInt()
        val dotY = padY + padH - 6 - (rp.session.doc.param(m.id, 5) * (padH - 10)).roundToInt()
        px.rect(dotX - 2, dotY - 2, 5, 5, Cart.GOLD)
        if (!rp.isLayoutOnly) vp.hits.add(TargetId.pack(TargetId.KIND_KEY, m.id, 99), TargetId.KIND_KEY, padX, padY, padW, padH)

        // Playable 1-octave keyboard
        val whites = intArrayOf(0, 2, 4, 5, 7, 9, 11, 12)
        val wNames = arrayOf("C", "D", "E", "F", "G", "A", "B", "C")
        val kx = x + 8; val ky = y + 72; val kw = 23; val kh = 96
        for (i in whites.indices) {
            val n = whites[i]
            val bx = kx + i * (kw + 1)
            val dn = heldSemi == n
            px.rect(bx, ky, kw, kh, Cart.INK)
            px.rect(bx + 1, ky + 1, kw - 2, kh - 2, if (dn) Cart.GOLD else Cart.BONE)
            px.rect(bx + 1, ky + kh - 4, kw - 2, 3, if (dn) Cart.lane(3) else Cart.FOG)
            px.textCenter(wNames[i], bx + kw / 2, ky + kh - 14, Cart.INK)
            val kid = TargetId.pack(TargetId.KIND_KEY, m.id, n)
            if (!rp.isLayoutOnly) {
                if (rp.isFocused(vp, kid)) px.cursor(bx, ky, kw, kh, dn)
                vp.hits.add(kid, TargetId.KIND_KEY, bx, ky, kw, kh, bx + kw / 2, ky + kh - 16)
            }
        }
        val blacks = arrayOf(0 to 1, 1 to 3, 3 to 6, 4 to 8, 5 to 10)
        for ((slot, n) in blacks) {
            val bx = kx + slot * (kw + 1) + 16
            val dn = heldSemi == n
            px.rect(bx, ky, 15, 54, Cart.INK)
            px.rect(bx + 1, ky + 1, 13, 51, if (dn) Cart.lane(0) else Cart.DUSK)
            px.rect(bx + 2, ky + 2, 11, 2, if (dn) Cart.WHITE else Cart.SLATE)
            val kid = TargetId.pack(TargetId.KIND_KEY, m.id, n)
            if (!rp.isLayoutOnly) {
                if (rp.isFocused(vp, kid)) px.cursor(bx - 1, ky - 1, 17, 56, dn)
                vp.hits.add(kid, TargetId.KIND_KEY, bx, ky, 15, 54)
            }
        }

        val jy = y + h - 22
        rp.drawJack(px, vp, m.id, 0, true, "V/O", x + 36,  jy, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, true, "GAT", x + 82,  jy, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, true, "X",   x + 128, jy, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 3, true, "Y",   x + 172, jy, Cart.lane(4))
    }

    // ---- 10. REC·1 (Stereo 24-bit WAV Tape Recorder) ----
    private fun drawRecWav(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val recActive = rp.session.telemetry.auxVal(m.id, 0) >= 0.5f || rp.session.doc.param(m.id, 0) >= 0.5f
        val recSec = rp.session.telemetry.auxVal(m.id, 1)
        val pkL = rp.session.telemetry.auxVal(m.id, 2)
        val pkR = rp.session.telemetry.auxVal(m.id, 3)

        val dx = x + 7; val dy = y + 16; val dw = w - 14; val dh = 58
        px.frame(dx, dy, dw, dh, Cart.INK, if (recActive) Cart.ERROR else Cart.SLATE)
        val r1x = dx + 28; val r2x = dx + dw - 28; val ry = dy + 23
        val angBase = if (recActive && px.full) (nowMs % 10000L) * 0.0045f else 0f
        for (rx in intArrayOf(r1x, r2x)) {
            px.disc(rx, ry, 13, Cart.BAND)
            px.ring(rx, ry, 13, if (recActive) Cart.BONE else Cart.FOG)
            px.disc(rx, ry, 4, Cart.INK)
            px.ring(rx, ry, 4, Cart.GOLD)
            for (s in 0..2) {
                val a = angBase + s * (PI.toFloat() * 2f / 3f)
                px.line(
                    rx + (cos(a) * 5f).roundToInt(), ry + (sin(a) * 5f).roundToInt(),
                    rx + (cos(a) * 11f).roundToInt(), ry + (sin(a) * 11f).roundToInt(),
                    if (recActive) Cart.ERROR else Cart.SLATE, 1,
                )
            }
        }
        px.rect(r1x, ry + 13, r2x - r1x, 1, Cart.FOG)
        val mins = (recSec.toInt() / 60).toString().padStart(2, '0')
        val secs = (recSec.toInt() % 60).toString().padStart(2, '0')
        val tenths = ((recSec * 10f).toInt() % 10)
        if (recActive && (!px.full || px.blink == 0)) px.disc(dx + 12, dy + dh - 9, 3, Cart.ERROR)
        px.text("$mins:$secs.$tenths", dx + 20, dy + dh - 12, if (recActive) Cart.WHITE else Cart.FOG)
        px.textRight("24B", dx + dw - 6, dy + dh - 12, Cart.SLATE)

        // Stereo VU
        val litL = (pkL * 13f).roundToInt().coerceIn(0, 12)
        val litR = (pkR * 13f).roundToInt().coerceIn(0, 12)
        for (i in 0 until 12) {
            val col = if (i >= 10) Cart.ERROR else if (i >= 7) Cart.GOLD else Cart.lane(0)
            px.rect(x + 14 + i * 8, y + 82, 6, 4, if (i < litL) col else Cart.DEEP)
            px.rect(x + 14 + i * 8, y + 88, 6, 4, if (i < litR) col else Cart.DEEP)
        }

        rp.drawBtn(px, vp, m.id, 0, x + 10, y + 102, 50, 16, if (recActive) "● REC" else "REC", recActive, Cart.ERROR)
        rp.drawBtn(px, vp, m.id, 1, x + 64, y + 102, 50, 16, "■ SAVE", false, Cart.GOLD)
        px.textCenter("STEREO 24-BIT WAV", x + w / 2, y + 126, Cart.FOG)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN L", x + 26, jy1, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 1, false, "IN R", x + 62, jy1, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 2, false, "TRG",  x + 98, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 0, true,  "TH L", x + 38, jy2, Cart.FOG)
        rp.drawJack(px, vp, m.id, 1, true,  "TH R", x + 86, jy2, Cart.FOG)
    }

    // ---- 11. VCO·2 (Thru-Zero FM / Hard Sync) ----
    private fun drawVcoTzfm(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.lane(6))
        val fm = rp.session.doc.param(m.id, 1)
        val shape = rp.session.doc.param(m.id, 2).roundToInt().coerceIn(0, 2)
        val midY = dy + dh / 2
        var prevY = midY
        for (i in 0 until dw - 6) {
            val t = i.toFloat() / (dw - 6) * (PI * 4).toFloat()
            val v = sin(t + fm * 4.5f * sin(t * 1.5f))
            val yy = (midY - v * 9f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, Cart.lane(6), 1)
            prevY = yy
        }
        val names = arrayOf("SIN", "SAW", "PLS")
        for (i in 0..2) rp.drawBtn(px, vp, m.id, i, x + 6 + i * 27, y + 47, 25, 12, names[i], shape == i, Cart.lane(6))
        rp.drawDial(px, vp, m.id, 0, "FREQ", x + w / 2, y + 80, 12, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 1, "TZFM", x + 24, y + 124, 8, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 3, "FINE", x + w - 24, y + 124, 8, Cart.FOG, nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "V/O", x + 20, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "TZF", x + 46, jy1, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 2, false, "SNC", x + 72, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + 22, jy2, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, true,  "SIN", x + 46, jy2, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 2, true,  "PLS", x + 70, jy2, Cart.lane(0))
    }

    // ---- 12. VCF·2 (24dB Ladder + Resonant Phaser) ----
    private fun drawVcfLadder(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val phaser = rp.session.doc.param(m.id, 3) >= 0.5f
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        val cut = rp.session.doc.param(m.id, 0)
        val res = rp.session.doc.param(m.id, 1)
        var prevY = dy + dh - 5
        for (i in 0 until dw - 6) {
            val yv = if (phaser) {
                val p = (i.toFloat() / (dw - 6) + cut) * 4f * PI.toFloat()
                (0.55f - abs(sin(p)) * (0.3f + res * 0.5f)).coerceIn(0.05f, 1f)
            } else {
                val cutX = 6 + (cut * (dw - 18)).roundToInt()
                val dist = (i - cutX) / 6f
                ((1f / (1f + exp(dist * 2.2f))) * 0.65f + exp(-dist * dist * 2.8f) * res * 0.9f).coerceIn(0f, 1.1f)
            }
            val yy = (dy + dh - 4 - yv * 18f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, if (phaser) Cart.lane(5) else Cart.lane(1), 1)
            prevY = yy
        }
        rp.drawBtn(px, vp, m.id, 0, x + 8, y + 47, w - 16, 12, if (phaser) "PHASER 4ST" else "LADDER 24", phaser, if (phaser) Cart.lane(5) else Cart.lane(1))
        rp.drawDial(px, vp, m.id, 0, "CUT", x + w / 2, y + 80, 12, Cart.lane(1), nowMs)
        rp.drawDial(px, vp, m.id, 1, "RES", x + 23, y + 124, 8, Cart.lane(1), nowMs)
        rp.drawDial(px, vp, m.id, 2, "CV",  x + w - 23, y + 124, 8, Cart.lane(2), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN",  x + 20, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "CV",  x + 44, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "RES", x + 68, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + 44, jy2, Cart.lane(1))
    }

    // ---- 13. ENV·2 (Classic ADSR) ----
    private fun drawEnvAdsr(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        val a = rp.session.doc.param(m.id, 0); val d = rp.session.doc.param(m.id, 1)
        val s = rp.session.doc.param(m.id, 2); val r = rp.session.doc.param(m.id, 3)
        val x0 = dx + 4
        val x1 = x0 + 4 + (a * 16f).roundToInt()
        val x2 = x1 + 4 + (d * 16f).roundToInt()
        val x3 = (x2 + 10).coerceAtMost(dx + dw - 14)
        val x4 = (x3 + 4 + (r * 12f).roundToInt()).coerceAtMost(dx + dw - 4)
        val yBot = dy + dh - 4; val yTop = dy + 5
        val ySus = yBot - (s * (yBot - yTop)).roundToInt()
        px.line(x0, yBot, x1, yTop, Cart.lane(2), 1)
        px.line(x1, yTop, x2, ySus, Cart.lane(2), 1)
        px.line(x2, ySus, x3, ySus, Cart.lane(2), 1)
        px.line(x3, ySus, x4, yBot, Cart.lane(2), 1)

        rp.drawDial(px, vp, m.id, 0, "A", x + 23, y + 66, 8, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 1, "D", x + w - 23, y + 66, 8, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 2, "S", x + 23, y + 114, 8, Cart.lane(2), nowMs)
        rp.drawDial(px, vp, m.id, 3, "R", x + w - 23, y + 114, 8, Cart.lane(2), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "GAT", x + 24, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 1, false, "RTG", x + w - 24, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 0, true,  "ENV", x + 24, jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 1, true,  "INV", x + w - 24, jy2, Cart.FOG)
    }

    // ---- 14. FOLD·1 (Wavefolder + Ring Mod) ----
    private fun drawFoldRing(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        val f = rp.session.doc.param(m.id, 0)
        val sym = (rp.session.doc.param(m.id, 1) - 0.5f) * 1.4f
        val midY = dy + dh / 2
        var prevY = midY
        for (i in 0 until dw - 6) {
            val inp = (i.toFloat() / (dw - 6)) * 2f - 1f
            val yy = (midY - sin((inp + sym) * (1f + f * 5.5f) * 1.57f) * 9f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, Cart.lane(7), 1)
            prevY = yy
        }
        rp.drawDial(px, vp, m.id, 0, "FOLD", x + w / 2, y + 68, 10, Cart.lane(7), nowMs)
        rp.drawDial(px, vp, m.id, 1, "SYMM", x + 23, y + 116, 8, Cart.lane(7), nowMs)
        rp.drawDial(px, vp, m.id, 2, "RING", x + w - 23, y + 116, 8, Cart.lane(3), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "X",   x + 18, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "Y",   x + 42, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, false, "CV",  x + 66, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 0, true,  "FLD", x + 26, jy2, Cart.lane(7))
        rp.drawJack(px, vp, m.id, 1, true,  "RNG", x + 58, jy2, Cart.lane(3))
    }

    // ---- 15. REV·1 (Spring / Space Reverb) ----
    private fun drawReverb(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val space = rp.session.doc.param(m.id, 3) >= 0.5f
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        if (!space) {
            // Spring coil graphic
            for (i in 0 until dw - 10 step 4) {
                px.line(dx + 4 + i, dy + 6, dx + 6 + i, dy + dh - 6, Cart.lane(5), 1)
                px.line(dx + 6 + i, dy + dh - 6, dx + 8 + i, dy + 6, Cart.FOG, 1)
            }
        } else {
            // Starry Space tank graphic
            val pts = intArrayOf(8, 7, 20, 18, 34, 9, 48, 16, 60, 8, 28, 12, 42, 20, 56, 19)
            for (i in pts.indices step 2) {
                val c = if (((nowMs / 350L + i) % 3L) == 0L) Cart.WHITE else Cart.lane(5)
                px.rect(dx + pts[i], dy + pts[i + 1], 2, 2, c)
            }
        }
        rp.drawBtn(px, vp, m.id, 0, x + 10, y + 47, w - 20, 12, if (space) "SPACE" else "SPRING", space, Cart.lane(5))
        rp.drawDial(px, vp, m.id, 0, "DECAY", x + w / 2, y + 80, 10, Cart.lane(5), nowMs)
        rp.drawDial(px, vp, m.id, 1, "DAMP",  x + 23, y + 124, 8, Cart.FOG, nowMs)
        rp.drawDial(px, vp, m.id, 2, "MIX",   x + w - 23, y + 124, 8, Cart.lane(5), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN L", x + 20, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 1, false, "IN R", x + 44, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 2, false, "CV",   x + 68, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "OUTL", x + 24, jy2, Cart.lane(5))
        rp.drawJack(px, vp, m.id, 1, true,  "OUTR", x + 62, jy2, Cart.lane(5))
    }

    // ---- 16. CLK·D (Clock Divider + Logic + Bernoulli) ----
    private fun drawClkLogic(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val cnt = rp.session.telemetry.auxVal(m.id, 0).roundToInt()
        val xor = rp.session.doc.param(m.id, 2) >= 0.5f
        // 8-step beat LED strip
        px.frame(x + 6, y + 16, w - 12, 16, Cart.INK, Cart.SLATE)
        for (i in 0..7) {
            px.rect(x + 11 + i * 8, y + 21, 6, 6, if (i == (cnt and 7)) Cart.GOLD else Cart.DEEP)
        }
        rp.drawBtn(px, vp, m.id, 0, x + 14, y + 36, w - 28, 12, if (xor) "XOR GATE" else "AND GATE", xor, Cart.lane(3))
        rp.drawDial(px, vp, m.id, 0, "BPM",  x + 24, y + 72, 9, Cart.lane(3), nowMs)
        rp.drawDial(px, vp, m.id, 1, "PROB", x + w - 24, y + 72, 9, Cart.lane(2), nowMs)

        val jy1 = y + h - 82; val jy2 = y + h - 52; val jy3 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 18, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "INB", x + 44, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 2, false, "RST", x + 70, jy1, Cart.lane(2))

        rp.drawJack(px, vp, m.id, 0, true,  "/2",  x + 18, jy2, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, true,  "/4",  x + 44, jy2, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 2, true,  "/8",  x + 70, jy2, Cart.lane(3))

        rp.drawJack(px, vp, m.id, 3, true,  "LOG", x + 18, jy3, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 4, true,  "CH1", x + 44, jy3, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 5, true,  "CH2", x + 70, jy3, Cart.lane(4))
    }

    // ---- 17. UTIL·1 (Dual Attenuverter + Offset + Mult) ----
    private fun drawUtil(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val v = rp.session.telemetry.auxVal(m.id, 0)
        val txt = "${if (v >= 0) "+" else ""}${(v * 10f).roundToInt() / 10f}V"
        px.frame(x + 8, y + 16, w - 16, 16, Cart.INK, Cart.SLATE)
        px.textCenter(txt, x + w / 2, y + 21, if (v >= 0f) Cart.lane(0) else Cart.ERROR)

        rp.drawDial(px, vp, m.id, 0, "AT·A", x + 22, y + 54, 8, Cart.lane(7), nowMs)
        rp.drawDial(px, vp, m.id, 1, "OF·A", x + w - 22, y + 54, 8, Cart.FOG, nowMs)
        rp.drawDial(px, vp, m.id, 2, "AT·B", x + 22, y + 98, 8, Cart.lane(7), nowMs)
        rp.drawDial(px, vp, m.id, 3, "OF·B", x + w - 22, y + 98, 8, Cart.FOG, nowMs)

        val jy1 = y + h - 82; val jy2 = y + h - 52; val jy3 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "INA", x + 18, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 1, false, "INB", x + 41, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 2, false, "MLT", x + 64, jy1, Cart.FOG)

        rp.drawJack(px, vp, m.id, 0, true,  "OA",  x + 24, jy2, Cart.lane(7))
        rp.drawJack(px, vp, m.id, 1, true,  "OB",  x + w - 24, jy2, Cart.lane(7))

        rp.drawJack(px, vp, m.id, 2, true,  "M1",  x + 18, jy3, Cart.FOG)
        rp.drawJack(px, vp, m.id, 3, true,  "M2",  x + 41, jy3, Cart.FOG)
        rp.drawJack(px, vp, m.id, 4, true,  "M3",  x + 64, jy3, Cart.FOG)
    }

    // ---- 18. A-151 (Doepfer Sequential Switch) ----
    private fun drawA151(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int) {
        val activeStep = rp.session.telemetry.auxVal(m.id, 0).roundToInt().coerceIn(0, 3)
        val numSteps = 2 + rp.session.doc.param(m.id, 0).roundToInt().coerceIn(0, 2)

        px.textCenter("SEQ SWITCH", x + w / 2, y + 17, Cart.FOG)
        rp.drawBtn(px, vp, m.id, 0, x + 10, y + 27, w - 20, 13, "STEPS: $numSteps", true, Cart.lane(3))

        // 4 glowing Doepfer LEDs + paired IN/OUT rows for channels 1..4
        for (ch in 0..3) {
            val cy = y + 58 + ch * 28
            val active = ch == activeStep
            val enabled = ch < numSteps
            px.disc(x + w / 2, cy, 4, if (active) Cart.ERROR else if (enabled) Cart.DEEP else Cart.INK)
            px.textCenter("${ch + 1}", x + w / 2, cy - 3, if (active) Cart.WHITE else Cart.FOG)
            rp.drawJack(px, vp, m.id, 3 + ch, false, "", x + 16, cy, Cart.lane(1))
            rp.drawJack(px, vp, m.id, 1 + ch, true,  "", x + w - 16, cy, Cart.lane(3))
        }

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "CLK", x + 22, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 1, false, "RST", x + w - 22, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "I/O", x + 22, jy2, Cart.BONE)
        rp.drawJack(px, vp, m.id, 0, true,  "COM", x + w - 22, jy2, Cart.GOLD)
    }

    // ---- 19. A-156 (Doepfer Dual Scale Quantizer) ----
    private fun drawA156(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val scale = rp.session.doc.param(m.id, 0).roundToInt().coerceIn(0, 4)
        val root  = rp.session.doc.param(m.id, 1).roundToInt().coerceIn(0, 11)
        val sNames = arrayOf("CHROM", "MAJOR", "MINOR", "PENT", "DORIAN")
        val rNames = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        val masks = intArrayOf(0b111111111111, 0b101010110101, 0b010110101101, 0b010010101001, 0b011010101101)

        // 12-semitone scale LED bar
        px.frame(x + 6, y + 17, w - 12, 22, Cart.INK, Cart.SLATE)
        for (semi in 0..11) {
            val inScale = (masks[scale] and (1 shl ((semi - root + 12) % 12))) != 0
            px.rect(x + 10 + semi * 5, y + 22, 4, 12, if (semi == root) Cart.GOLD else if (inScale) Cart.lane(1) else Cart.BAND)
        }

        rp.drawBtn(px, vp, m.id, 0, x + 8,  y + 44, w - 16, 13, sNames[scale], true, Cart.lane(1))
        rp.drawBtn(px, vp, m.id, 1, x + 16, y + 61, w - 32, 13, "ROOT: ${rNames[root]}", false, Cart.GOLD)
        rp.drawDial(px, vp, m.id, 2, "OCT", x + w / 2, y + 104, 10, Cart.BONE, nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN1", x + 18, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "TRG", x + 43, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 2, false, "IN2", x + 68, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 0, true,  "Q1",  x + 18, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true,  "CHG", x + 43, jy2, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, true,  "Q2",  x + 68, jy2, Cart.lane(1))
    }

    // ---- 20. A-170 (Doepfer Dual Slew Limiter) ----
    private fun drawA170(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        px.textCenter("DUAL SLEW", x + w / 2, y + 17, Cart.FOG)
        rp.drawDial(px, vp, m.id, 0, "TIME1", x + w / 2, y + 48, 10, Cart.BONE, nowMs)
        px.rect(x + 8, y + 74, w - 16, 1, Cart.SLATE)
        rp.drawDial(px, vp, m.id, 1, "RISE2", x + w / 2, y + 96, 9, Cart.lane(4), nowMs)
        rp.drawDial(px, vp, m.id, 2, "FALL2", x + w / 2, y + 136, 9, Cart.lane(4), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "IN1", x + 22, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "IN2", x + w - 22, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "O1",  x + 22, jy2, Cart.BONE)
        rp.drawJack(px, vp, m.id, 1, true,  "O2",  x + w - 22, jy2, Cart.lane(4))
    }
}
