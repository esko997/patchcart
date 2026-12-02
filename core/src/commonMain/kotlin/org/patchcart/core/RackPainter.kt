package org.patchcart.core

import org.patchcart.cartridge.Cart
import org.patchcart.cartridge.CartFont
import org.patchcart.cartridge.Px
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Cartridge pixel-art painter for PatchCart.
 * Draws any [RackViewport] (normal Rack or zoomed-out Overview/Navigator) with all 7 Phase A modules,
 * live DSP telemetry (oscilloscope, VU bars, active sequencer step, bipolar jack LEDs, mirrored BUS lanes),
 * pixel catenary cables, header/footer chrome, and dual-display focus border.
 */
class RackPainter(private val session: RackSession) {

    fun draw(px: Px, displayIndex: Int, nowMs: Long, batteryPct: Int = 84) {
        val vp = session.viewports[displayIndex.coerceIn(0, 1)]
        vp.hits.clear()
        vp.jackX.clear()
        vp.jackY.clear()
        vp.jackColor.clear()

        px.rect(0, 0, px.w, px.h, Cart.NIGHT)

        val case = session.doc.cases.getOrNull(vp.caseIndex) ?: session.doc.cases.firstOrNull()
        drawHeader(px, vp, case)

        if (vp.mode == ViewportMode.OVERVIEW) {
            drawOverview(px, vp)
        } else if (case != null) {
            drawRackCase(px, vp, case, nowMs)
        }

        drawFooter(px, vp, batteryPct, nowMs)

        // Gold focus border when dual display is active
        if (session.dualDisplayActive && session.activeDisplay == displayIndex) {
            px.rect(0, 0, px.w, 1, Cart.GOLD)
            px.rect(0, px.h - 1, px.w, 1, Cart.GOLD)
            px.rect(0, 0, 1, px.h, Cart.GOLD)
            px.rect(px.w - 1, 0, 1, px.h, Cart.GOLD)
        }
    }

    private fun drawHeader(px: Px, vp: RackViewport, case: RackCase?) {
        px.frame(0, 0, px.w, Cart.HEADER, Cart.DUSK, Cart.SLATE)
        val title = case?.name ?: "PATCHCART"
        px.text(title, 6, 6, Cart.BONE)
        val nx = 6 + px.textWidth(title) + 9
        if (nx + px.textWidth(session.doc.name) < px.w - 120) {
            px.text(session.doc.name, nx, 6, Cart.GOLD)
        }

        var rx = px.w - 6
        val cpuTxt = "CPU ${session.telemetry.cpuLoadPct.roundToInt()}%"
        px.textRight(cpuTxt, rx, 6, Cart.lane(0))
        rx -= px.textWidth(cpuTxt) + 9

        var activeBus = 0
        for (i in 0 until 6) if (abs(session.telemetry.busPeak[i]) > 0.05f) activeBus++
        val busTxt = "BUS:$activeBus/6"
        px.textRight(busTxt, rx, 6, if (activeBus > 0) Cart.lane(6) else Cart.FOG)
        rx -= px.textWidth(busTxt) + 10

        // Single-display skiff tabs in header
        if (!session.dualDisplayActive && session.doc.cases.size > 1) {
            for (ci in session.doc.cases.lastIndex downTo 0) {
                val lbl = "S${ci + 1}"
                val tw = px.textWidth(lbl) + 6
                rx -= tw
                val on = vp.caseIndex == ci
                if (on) px.rect(rx, 3, tw, 12, Cart.SLATE)
                px.text(lbl, rx + 3, 6, if (on) Cart.GOLD else Cart.FOG)
                vp.hits.add(TargetId.pack(TargetId.KIND_TAB, 0, ci), TargetId.KIND_TAB, rx, 0, tw, Cart.HEADER)
                rx -= 3
            }
        }
    }

    private fun drawOverview(px: Px, vp: RackViewport) {
        val top = Cart.HEADER + 4
        val bottom = px.h - Cart.FOOTER - 4
        val mainCase = session.doc.cases.firstOrNull() ?: return
        px.text("RACK NAVIGATOR · TAP TO PAN TOP DISPLAY", 8, top, Cart.FOG)
        val y = top + 14
        val rowH = (bottom - y - 6).coerceAtLeast(60)
        var x = 8
        for (modId in mainCase.rows.firstOrNull()?.moduleIds.orEmpty()) {
            val m = session.doc.moduleById(modId) ?: continue
            val mw = (m.kind.widthPx / 2).coerceAtLeast(28)
            px.frame(x, y, mw, rowH, Cart.BAND, m.kind.accentColor())
            px.textCenter(m.label, x + mw / 2, y + 6, m.kind.accentColor())
            x += mw + 3
        }
        // Highlight current Top Viewport camera window
        val camX = 8 + session.viewports[0].scrollX / 2
        val camW = (px.w / 2).coerceAtMost(x - 8).coerceAtLeast(40)
        px.corners(camX, y - 2, camW, rowH + 4, Cart.GOLD)
    }

    private fun drawRackCase(px: Px, vp: RackViewport, case: RackCase, nowMs: Long) {
        val top = Cart.HEADER + 3
        val bottom = px.h - Cart.FOOTER - 3
        val availH = bottom - top
        val rowCount = case.rows.size.coerceAtLeast(1)
        val rowH = ((availH - (rowCount - 1) * 3) / rowCount).coerceAtLeast(160)

        px.setClip(0, Cart.HEADER, px.w, px.h - Cart.HEADER - Cart.FOOTER)

        for (rIdx in case.rows.indices) {
            val row = case.rows[rIdx]
            val ry = top + rIdx * (rowH + 3) - vp.scrollY

            var totalW = 0
            for (i in row.moduleIds.indices) {
                val m = session.doc.moduleById(row.moduleIds[i]) ?: continue
                totalW += m.kind.widthPx + if (i > 0) 3 else 0
            }
            val maxScroll = (totalW + 8 - px.w).coerceAtLeast(0)
            if (vp.scrollX > maxScroll) vp.scrollX = maxScroll

            var x = if (totalW + 8 <= px.w) (px.w - totalW) / 2 else 4 - vp.scrollX

            for (modId in row.moduleIds) {
                val mod = session.doc.moduleById(modId) ?: continue
                val mw = mod.kind.widthPx
                if (x + mw >= -16 && x <= px.w + 16) {
                    drawModule(px, vp, mod, x, ry, mw, rowH, nowMs)
                }
                x += mw + 3
            }
        }

        // Draw patch cables over modules inside this viewport
        drawCables(px, vp, nowMs)
        px.resetClip()
    }

    private fun drawModuleShell(px: Px, x: Int, y: Int, w: Int, h: Int, title: String, accent: Int) {
        px.frame(x, y, w, h, Cart.NIGHT, Cart.SLATE)
        px.rect(x + 3, y + 3, 2, 2, Cart.FOG)
        px.rect(x + w - 5, y + 3, 2, 2, Cart.FOG)
        px.rect(x + 3, y + h - 5, 2, 2, Cart.FOG)
        px.rect(x + w - 5, y + h - 5, 2, 2, Cart.FOG)
        px.rect(x + 7, y + 2, w - 14, 11, Cart.BAR)
        px.rect(x + 7, y + 12, w - 14, 1, accent)
        px.textCenter(title, x + w / 2, y + 4, accent)
    }

    private fun drawDial(px: Px, vp: RackViewport, modId: Int, paramIdx: Int, label: String, cx: Int, cy: Int, r: Int, accent: Int, nowMs: Long) {
        val tid = TargetId.pack(TargetId.KIND_DIAL, modId, paramIdx)
        val foc = isFocused(vp, tid)
        val held = foc && session.heldAdjust
        val v = session.doc.param(modId, paramIdx)
        px.dial(cx, cy, r, v, accent, foc, held, session.flashAmount(modId, paramIdx, nowMs))
        px.textCenter(label, cx, cy + r + 7, if (foc) Cart.GOLD else Cart.BONE)
        vp.hits.add(tid, TargetId.KIND_DIAL, cx - r - 6, cy - r - 6, (r + 6) * 2 + 1, (r + 6) * 2 + 14, cx, cy)
    }

    private fun drawJack(px: Px, vp: RackViewport, modId: Int, portIdx: Int, isOut: Boolean, label: String, cx: Int, cy: Int, color: Int) {
        val kind = if (isOut) TargetId.KIND_JACK_OUT else TargetId.KIND_JACK_IN
        val tid = TargetId.pack(kind, modId, portIdx)
        val foc = isFocused(vp, tid)
        val plugged = session.doc.isJackPlugged(modId, portIdx, isOut)
        val pending = vp.pendingJackId == tid
        val sig = if (isOut) session.telemetry.outPeak(modId, portIdx) else session.telemetry.inPeak(modId, portIdx)
        var snap = false
        if (session.dragCableFromTarget > 0 && session.dragDisplay == vp.displayIndex && session.dragCableFromTarget != tid) {
            if (hypot((session.dragPointerX - cx).toDouble(), (session.dragPointerY - cy).toDouble()) < 14.0) snap = true
        }
        px.jack(cx, cy, color, isOut, plugged, sig, foc, pending, snap)
        if (label.isNotEmpty()) {
            px.textCenter(label, cx, cy + 8, if (foc) Cart.GOLD else if (isOut) color else Cart.FOG)
        }
        vp.hits.add(tid, kind, cx - 10, cy - 10, 21, 24, cx, cy)
        vp.jackX[tid] = cx
        vp.jackY[tid] = cy
        vp.jackColor[tid] = color
    }

    private fun drawBtn(px: Px, vp: RackViewport, modId: Int, subIdx: Int, x: Int, y: Int, w: Int, h: Int, label: String, lit: Boolean, accent: Int) {
        val tid = TargetId.pack(TargetId.KIND_BTN, modId, subIdx)
        val foc = isFocused(vp, tid)
        px.button(x, y, w, h, label, lit, accent, foc, foc && session.heldAdjust)
        vp.hits.add(tid, TargetId.KIND_BTN, x, y, w, h)
    }

    private fun isFocused(vp: RackViewport, tid: Int): Boolean =
        session.activeDisplay == vp.displayIndex && vp.focusTargetId == tid

    // ---- Individual Phase A Module Painters --------------------------------

    private fun drawModule(px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = m.kind.accentColor()
        drawModuleShell(px, x, y, w, h, m.label, acc)
        when (m.kind) {
            ModuleKind.VCO_COMPLEX -> drawVco(px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VCF_SVF     -> drawVcf(px, vp, m, x, y, w, h, nowMs)
            ModuleKind.ENV_FUNC    -> drawEnv(px, vp, m, x, y, w, h, nowMs)
            ModuleKind.LFO_NOISE   -> drawLfo(px, vp, m, x, y, w, h, nowMs)
            ModuleKind.SEQ_8       -> drawSeq(px, vp, m, x, y, w, h, nowMs)
            ModuleKind.BUS_6       -> drawBus(px, vp, m, x, y, w, h)
            ModuleKind.OUT_MASTER  -> drawMasterOut(px, vp, m, x, y, w, h, nowMs)
        }
    }

    private fun drawVco(px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        val midY = dy + dh / 2
        px.rect(dx + 3, midY, dw - 6, 1, Cart.BAND)
        val wave = session.doc.param(m.id, 2).roundToInt().coerceIn(0, 2)
        val fold = session.doc.param(m.id, 3)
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
            val shaped = sin(raw * drive * 1.25f)
            val yy = (midY - shaped * 9f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, Cart.lane(0), 1)
            prevY = yy
        }

        val names = arrayOf("SAW", "TRI", "PLS")
        for (i in 0..2) {
            drawBtn(px, vp, m.id, i, x + 6 + i * 27, y + 47, 25, 12, names[i], wave == i, Cart.lane(0))
        }
        drawDial(px, vp, m.id, 0, "FREQ", x + w / 2, y + 80, 12, Cart.lane(0), nowMs)
        drawDial(px, vp, m.id, 3, "FOLD", x + 24, y + 124, 8, Cart.lane(0), nowMs)
        drawDial(px, vp, m.id, 4, "FM",   x + w - 24, y + 124, 8, Cart.lane(0), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        drawJack(px, vp, m.id, 0, false, "V/O", x + 20, jy1, Cart.lane(1))
        drawJack(px, vp, m.id, 1, false, "FM",  x + 46, jy1, Cart.lane(4))
        drawJack(px, vp, m.id, 2, false, "FLD", x + 72, jy1, Cart.lane(2))
        drawJack(px, vp, m.id, 0, true,  "OUT", x + 30, jy2, Cart.lane(0))
        drawJack(px, vp, m.id, 1, true,  "SUB", x + 62, jy2, Cart.lane(0))
    }

    private fun drawVcf(px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        val cut = session.doc.param(m.id, 0)
        val res = session.doc.param(m.id, 1)
        val mode = session.doc.param(m.id, 3).roundToInt().coerceIn(0, 2)
        val cutX = 6 + (cut * (dw - 18)).roundToInt()
        var prevY = dy + dh - 5
        for (i in 0 until dw - 6) {
            val dist = (i - cutX) / 9f
            val resp = when (mode) {
                0 -> 1f / (1f + exp(dist * 1.4f))
                1 -> exp(-dist * dist * 0.65f)
                else -> 1f / (1f + exp(-dist * 1.4f))
            }
            val peak = exp(-dist * dist * 2.2f) * res * 0.85f
            val yv = (resp * 0.65f + peak).coerceIn(0f, 1.15f)
            val yy = (dy + dh - 4 - yv * 18f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, Cart.lane(1), 1)
            prevY = yy
        }

        val names = arrayOf("LP", "BP", "HP")
        for (i in 0..2) {
            drawBtn(px, vp, m.id, i, x + 7 + i * 25, y + 47, 23, 12, names[i], mode == i, Cart.lane(1))
        }
        drawDial(px, vp, m.id, 0, "CUT", x + w / 2, y + 80, 12, Cart.lane(1), nowMs)
        drawDial(px, vp, m.id, 1, "RES", x + 23, y + 124, 8, Cart.lane(1), nowMs)
        drawDial(px, vp, m.id, 2, "ENV", x + w - 23, y + 124, 8, Cart.lane(2), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        drawJack(px, vp, m.id, 0, false, "IN",  x + 20, jy1, Cart.lane(0))
        drawJack(px, vp, m.id, 1, false, "CV",  x + 44, jy1, Cart.lane(2))
        drawJack(px, vp, m.id, 2, false, "FM",  x + 68, jy1, Cart.lane(4))
        drawJack(px, vp, m.id, 0, true,  "OUT", x + 44, jy2, Cart.lane(1))
    }

    private fun drawEnv(px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        val rise = session.doc.param(m.id, 0)
        val fall = session.doc.param(m.id, 1)
        val loop = session.doc.param(m.id, 2) >= 0.5f
        val ax = dx + 4 + (rise * 24f).roundToInt()
        val fx = (ax + 6 + (fall * 28f).roundToInt()).coerceAtMost(dx + dw - 5)
        px.line(dx + 4, dy + dh - 4, ax, dy + 5, Cart.lane(2), 1)
        px.line(ax, dy + 5, fx, dy + dh - 4, Cart.lane(2), 1)
        val lvl = session.telemetry.auxVal(m.id, 0).coerceIn(0f, 1f)
        val lvlH = (lvl * (dh - 8)).roundToInt()
        if (lvlH > 0) px.rect(dx + dw - 6, dy + dh - 4 - lvlH, 3, lvlH, Cart.GOLD)

        drawBtn(px, vp, m.id, 0, x + 10, y + 47, w - 20, 12, if (loop) "LOOP:ON" else "ONE-SHT", loop, Cart.lane(2))
        drawDial(px, vp, m.id, 0, "RISE", x + w / 2, y + 80, 10, Cart.lane(2), nowMs)
        drawDial(px, vp, m.id, 1, "FALL", x + w / 2, y + 122, 10, Cart.lane(2), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        drawJack(px, vp, m.id, 0, false, "TRG", x + 22, jy1, Cart.lane(2))
        drawJack(px, vp, m.id, 2, false, "MOD", x + w - 22, jy1, Cart.lane(4))
        drawJack(px, vp, m.id, 0, true,  "ENV", x + 22, jy2, Cart.lane(2))
        drawJack(px, vp, m.id, 1, true,  "EOC", x + w - 22, jy2, Cart.lane(3))
    }

    private fun drawLfo(px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 6; val dy = y + 16; val dw = w - 12; val dh = 28
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        val midY = dy + dh / 2
        px.rect(dx + 3, midY, dw - 6, 1, Cart.BAND)
        val shape = session.doc.param(m.id, 2).roundToInt().coerceIn(0, 4)
        val amt = session.doc.param(m.id, 1)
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
        drawBtn(px, vp, m.id, 0, x + 12, y + 47, w - 24, 12, names[shape], true, Cart.lane(4))
        drawDial(px, vp, m.id, 0, "RATE", x + w / 2, y + 80, 10, Cart.lane(4), nowMs)
        drawDial(px, vp, m.id, 1, "AMT",  x + w / 2, y + 122, 10, Cart.lane(4), nowMs)

        val jy1 = y + h - 52; val jy2 = y + h - 22
        drawJack(px, vp, m.id, 0, false, "CV",  x + 22, jy1, Cart.lane(4))
        drawJack(px, vp, m.id, 1, false, "RST", x + w - 22, jy1, Cart.lane(3))
        drawJack(px, vp, m.id, 0, true,  "A",   x + 22, jy2, Cart.lane(4))
        drawJack(px, vp, m.id, 3, true,  "S&H", x + w - 22, jy2, Cart.lane(4))
    }

    private fun drawSeq(px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val activeStep = session.telemetry.auxVal(m.id, 0).roundToInt().coerceIn(0, 7)
        val running = session.doc.param(m.id, 1) >= 0.5f

        val gx = x + 7; val gy = y + 18; val barW = 14; val gap = 3; val barH = 58
        px.frame(gx - 2, gy - 2, 8 * (barW + gap) + 2, barH + 18, Cart.INK, Cart.SLATE)
        for (i in 0 until 8) {
            val bx = gx + i * (barW + gap)
            val semi = session.doc.param(m.id, 2 + i).coerceIn(0f, 12f)
            val gateOn = session.doc.param(m.id, 10 + i) >= 0.5f
            val cur = i == activeStep && running
            val fillH = (4 + (semi / 12f) * (barH - 8)).roundToInt()
            val col = if (cur) Cart.GOLD else if (gateOn) Cart.lane(3) else Cart.SLATE
            px.rect(bx, gy + barH - fillH, barW, fillH, col)
            if (cur) px.rect(bx, gy + barH - fillH, barW, 2, Cart.WHITE)
            px.rect(bx + 3, gy + barH + 4, 8, 5, if (gateOn) (if (cur) Cart.WHITE else Cart.lane(2)) else Cart.BAND)
            val tid = TargetId.pack(TargetId.KIND_SEQ_STEP, m.id, i)
            if (isFocused(vp, tid)) px.cursor(bx - 1, gy - 1, barW + 2, barH + 12, session.heldAdjust)
            vp.hits.add(tid, TargetId.KIND_SEQ_STEP, bx, gy, barW, barH + 12)
        }

        drawBtn(px, vp, m.id, 0, x + 10, y + 106, 48, 15, if (running) "► RUN" else "■ STOP", running, Cart.lane(3))
        val bpm = (40f + session.doc.param(m.id, 0) * 180f).roundToInt()
        px.text("$bpm BPM", x + 10, y + 126, Cart.FOG)
        drawDial(px, vp, m.id, 0, "TEMPO", x + 106, y + 114, 11, Cart.lane(3), nowMs)

        val jy = y + h - 22
        drawJack(px, vp, m.id, 0, false, "CLK", x + 22, jy, Cart.lane(3))
        drawJack(px, vp, m.id, 1, false, "RST", x + 54, jy, Cart.lane(3))
        drawJack(px, vp, m.id, 0, true,  "PIT", x + 92, jy, Cart.lane(1))
        drawJack(px, vp, m.id, 1, true,  "GAT", x + 126, jy, Cart.lane(2))
    }

    private fun drawBus(px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int) {
        val labels = arrayOf("B1", "B2", "B3", "B4", "B5", "B6")
        val cols = intArrayOf(Cart.lane(1), Cart.lane(2), Cart.lane(4), Cart.lane(3), Cart.lane(6), Cart.lane(6))
        val spacing = ((h - 24) / 6).coerceAtLeast(24)
        for (i in 0 until 6) {
            val cy = y + 26 + i * spacing
            val active = abs(session.telemetry.busPeak[i]) > 0.05f
            if (active) {
                px.rect(x + 4, cy - 6, w - 8, 13, Cart.BAND)
                px.rect(x + 4, cy - 6, 2, 13, Cart.lane(6))
            }
            // Left jack = SEND (input into bus), Right jack = RECV (output from bus)
            drawJack(px, vp, m.id, i, false, "", x + 13, cy, cols[i])
            px.textCenter(labels[i], x + w / 2, cy - 3, if (active) Cart.BONE else Cart.FOG)
            drawJack(px, vp, m.id, i, true, "", x + w - 13, cy, cols[i])
        }
    }

    private fun drawMasterOut(px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val dx = x + 5; val dy = y + 16; val dw = w - 10; val dh = 46
        px.frame(dx, dy, dw, dh, Cart.INK, Cart.SLATE)
        val midY = dy + dh / 2
        px.rect(dx + 3, midY, dw - 6, 1, Cart.BAND)
        var prevY = midY
        val innerW = dw - 6
        for (i in 0 until innerW) {
            val idx = (i * session.telemetry.scope.size / innerW).coerceIn(0, session.telemetry.scope.lastIndex)
            val yy = (midY - session.telemetry.scope[idx] * 17f).roundToInt()
            if (i > 0) px.line(dx + 2 + i, prevY, dx + 3 + i, yy, Cart.GOLD, 1)
            prevY = yy
        }

        val vy = y + 67
        val litL = (session.telemetry.masterPeakL * 11f).roundToInt().coerceIn(0, 10)
        val litR = (session.telemetry.masterPeakR * 11f).roundToInt().coerceIn(0, 10)
        px.text("L", x + 7, vy, Cart.FOG)
        px.text("R", x + 7, vy + 9, Cart.FOG)
        for (i in 0 until 10) {
            val col = if (i >= 8) Cart.ERROR else if (i >= 6) Cart.GOLD else Cart.lane(0)
            px.rect(x + 15 + i * 5, vy, 4, 6, if (i < litL) col else Cart.DEEP)
            px.rect(x + 15 + i * 5, vy + 9, 4, 6, if (i < litR) col else Cart.DEEP)
        }

        drawDial(px, vp, m.id, 0, "LEVEL", x + w / 2, y + 114, 12, Cart.GOLD, nowMs)

        val jy = y + h - 22
        drawJack(px, vp, m.id, 0, false, "IN L", x + 20, jy, Cart.lane(5))
        drawJack(px, vp, m.id, 1, false, "IN R", x + w - 20, jy, Cart.lane(5))
    }

    private fun drawCables(px: Px, vp: RackViewport, nowMs: Long) {
        val alpha = when (session.cableVisibility) {
            CableVisibility.FULL -> 235
            CableVisibility.DIM -> 82
            CableVisibility.HIDE -> 0
        }
        if (alpha > 0) {
            for (i in session.doc.cables.indices) {
                val c = session.doc.cables[i]
                val outTid = TargetId.pack(TargetId.KIND_JACK_OUT, c.fromModule, c.fromPort)
                val inTid = TargetId.pack(TargetId.KIND_JACK_IN, c.toModule, c.toPort)
                val x0 = vp.jackX[outTid] ?: continue
                val y0 = vp.jackY[outTid] ?: continue
                val x1 = vp.jackX[inTid] ?: continue
                val y1 = vp.jackY[inTid] ?: continue
                val sway = if (px.full) sin(nowMs * 0.002f + i * 1.3f) * 1.4f else 0f
                val pulse = if (px.full) ((nowMs * 0.00055f + i * 0.19f) % 1f) else -1f
                px.cable(x0, y0, x1, y1, Cart.lane(c.colorLane), sway, alpha, pulse)
            }
        }
        // Live dragged cable
        if (session.dragCableFromTarget > 0 && session.dragDisplay == vp.displayIndex) {
            val x0 = vp.jackX[session.dragCableFromTarget]
            val y0 = vp.jackY[session.dragCableFromTarget]
            val col = vp.jackColor[session.dragCableFromTarget] ?: Cart.GOLD
            if (x0 != null && y0 != null) {
                px.cable(x0, y0, session.dragPointerX, session.dragPointerY, col, 6f, 240, -1f)
            }
        }
        // Live controller pending cable
        if (vp.pendingJackId > 0) {
            val x0 = vp.jackX[vp.pendingJackId]
            val y0 = vp.jackY[vp.pendingJackId]
            val col = vp.jackColor[vp.pendingJackId] ?: Cart.GOLD
            if (x0 != null && y0 != null && vp.focusTargetId > 0) {
                px.cable(x0, y0, vp.hits.cxOf(vp.focusTargetId), vp.hits.cyOf(vp.focusTargetId), col, 4f, 240, -1f)
            }
        }
    }

    private fun drawFooter(px: Px, vp: RackViewport, batteryPct: Int, nowMs: Long) {
        val y = px.h - Cart.FOOTER
        px.frame(0, y, px.w, Cart.FOOTER, Cart.DUSK, Cart.SLATE)
        var x = 5
        val hints = if (vp.pendingJackId > 0) {
            arrayOf("A" to "PLUG", "B" to "CANCEL", "X" to "CABLES")
        } else {
            arrayOf("A" to "EDIT", "B" to "UNPLUG", "X" to "CABLES", "Y" to "ZOOM", "L/R" to "SKIFF")
        }
        for ((k, lbl) in hints) {
            val cw = px.textWidth(k) + 4
            val w = cw + 3 + px.textWidth(lbl) + 6
            if (x + w > px.w - 135) break
            val col = when (k) {
                "A" -> Cart.lane(0); "B" -> Cart.lane(2); "X" -> Cart.lane(1); "Y" -> Cart.lane(3); else -> Cart.FOG
            }
            px.cap(x, y + 2, k, col)
            px.text(lbl, x + cw + 3, y + 3, Cart.BONE)
            x += w
        }

        // Battery indicator
        var right = px.w - 5
        val bTxt = "$batteryPct%"
        px.textRight(bTxt, right, y + 3, Cart.FOG)
        val bx = right - px.textWidth(bTxt) - 15
        px.rect(bx, y + 4, 11, 6, Cart.FOG)
        px.rect(bx + 1, y + 5, 9, 4, Cart.DUSK)
        px.rect(bx + 11, y + 6, 1, 2, Cart.FOG)
        px.rect(bx + 2, y + 6, (7 * batteryPct.coerceIn(0, 100)) / 100, 2, Cart.lane(0))
        right = bx - 6

        val age = (nowMs - session.statusTimeMs) / 700f
        val blinkCol = if (px.full && age < 1f && (age * 6f).toInt() % 2 == 0) Cart.WHITE else Cart.GOLD
        val maxChars = ((right - x - 4) / CartFont.ADVANCE).coerceAtLeast(4)
        val msg = if (session.statusMessage.length <= maxChars) session.statusMessage
        else session.statusMessage.substring(0, maxChars - 1) + "…"
        px.textRight(msg, right, y + 3, blinkCol)
    }
}
