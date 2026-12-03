package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.CartFont
import org.cartridgeui.Px
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Cartridge pixel-art rack painter with strict Eurorack fixed 3U row height ([ROW_HEIGHT_3U] = 228 px).
 * Zooming out reveals wider horizontal racks and multiple stacked 3U rows rather than stretching modules vertically.
 */
class RackPainter(val session: RackSession) {

    /** True while recording off-screen module jack coordinates so cables never disappear when scrolling. */
    var isLayoutOnly: Boolean = false
        internal set

    companion object {
        /** Canonical fixed Eurorack 3U faceplate height in Cartridge pixels. */
        const val ROW_HEIGHT_3U = 228
        const val ROW_GAP = 4
        const val MOD_GAP = 3
    }

    fun draw(px: Px, displayIndex: Int, nowMs: Long, batteryPct: Int = 84) {
        val vp = session.viewports[displayIndex.coerceIn(0, 1)]
        vp.viewW = px.w
        vp.viewH = px.h
        vp.hits.clear()
        vp.moduleRects.clear()
        vp.jackX.clear()
        vp.jackY.clear()
        vp.jackColor.clear()

        px.rect(0, 0, px.w, px.h, Cart.NIGHT)

        val case = session.doc.cases.getOrNull(vp.caseIndex) ?: session.doc.cases.firstOrNull()
        drawHeader(px, vp, case)

        when (vp.mode) {
            ViewportMode.OVERVIEW -> drawOverview(px, vp)
            ViewportMode.PERFORM -> drawPerformDeck(px, vp, nowMs)
            ViewportMode.RACK -> if (case != null) drawRackCase(px, vp, case, nowMs)
        }

        // Macro learn mode pulsing top banner (when picking a target dial in the rack)
        if (session.macroLearnIdx >= 0 && session.menuKind == MenuKind.NONE) {
            val mNum = session.macroLearnIdx + 1
            val by = Cart.HEADER + 2
            val bw = (px.w - 16).coerceAtMost(310)
            val bx = (px.w - bw) / 2
            px.frame(bx, by, bw, 15, Cart.INK, Cart.GOLD)
            px.text("BINDING M$mNum · TAP ANY DIAL", bx + 7, by + 4, Cart.GOLD)
            val cx = bx + bw - 42
            px.rect(cx, by + 2, 38, 11, Cart.ERROR)
            px.textCenter("CANCEL", cx + 19, by + 4, Cart.WHITE)
            vp.hits.add(TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_CANCEL_BIND), TargetId.KIND_HEADER, cx - 2, by, 42, 15)
        }

        // Draw Cartridge modal menu overlay on the active display if open
        if (session.menuKind != MenuKind.NONE && session.activeDisplay == displayIndex) {
            drawMenuOverlay(px, vp)
        }

        // Draw floating thumb-offset value / jack-snap pill above finger on touch drag
        if (session.touchPillDisplay == displayIndex && session.touchPillText.isNotEmpty() && session.menuKind == MenuKind.NONE) {
            val txt = session.touchPillText
            val pw = px.textWidth(txt) + 10
            val ph = 13
            val px0 = (session.touchPillX - pw / 2).coerceIn(4, (px.w - pw - 4).coerceAtLeast(4))
            val py0 = session.touchPillY.coerceIn(Cart.HEADER + 2, px.h - Cart.FOOTER - ph - 2)
            px.frame(px0, py0, pw, ph, Cart.INK, Cart.GOLD)
            px.text(txt, px0 + 5, py0 + 3, Cart.WHITE)
        }

        drawFooter(px, vp, batteryPct, nowMs)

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

        var rx = px.w - 5
        val cpuTxt = "${session.telemetry.cpuLoadPct.roundToInt()}%"
        px.textRight(cpuTxt, rx, 6, Cart.lane(0))
        rx -= px.textWidth(cpuTxt) + 7

        var activeBus = 0
        for (i in 0 until 6) if (abs(session.telemetry.busPeak[i]) > 0.05f) activeBus++
        val busTxt = "B:$activeBus"
        px.textRight(busTxt, rx, 6, if (activeBus > 0) Cart.lane(6) else Cart.FOG)
        rx -= px.textWidth(busTxt) + 7

        // Compact Cartridge header action chips (reachable by touch OR D-pad UP!)
        fun hdrChip(label: String, subIdx: Int, lit: Boolean, accent: Int) {
            val w = px.textWidth(label) + 6
            rx -= w
            val tid = TargetId.pack(TargetId.KIND_HEADER, 0, subIdx)
            val foc = isFocused(vp, tid)
            px.rect(rx, 3, w, 12, if (lit) accent else Cart.DEEP)
            px.text(label, rx + 3, 6, if (lit) Cart.ON_ACCENT else if (foc) Cart.GOLD else Cart.BONE)
            if (foc) px.corners(rx - 1, 2, w + 2, 14, Cart.GOLD)
            vp.hits.add(tid, TargetId.KIND_HEADER, rx, 0, w, Cart.HEADER)
            rx -= 3
        }

        hdrChip("?", TargetId.HDR_HELP, session.menuKind == MenuKind.HELP, Cart.GOLD)
        hdrChip("INFO", TargetId.HDR_INFO, session.menuKind == MenuKind.INFO, Cart.lane(6))
        hdrChip("Z${px.k}×", TargetId.HDR_ZOOM, vp.zoomOutSteps > 0, Cart.GOLD)
        hdrChip("MUTE", TargetId.HDR_MUTE, session.masterMuted, Cart.ERROR)
        hdrChip("MACR", TargetId.HDR_PERF, vp.mode == ViewportMode.PERFORM, Cart.lane(2))
        hdrChip("EDIT", TargetId.HDR_EDIT, session.menuKind == MenuKind.MODULE_EDIT, Cart.lane(3))
        hdrChip("PATCH", TargetId.HDR_PATCH, session.menuKind == MenuKind.PATCHES, Cart.lane(1))
        hdrChip("+MOD", TargetId.HDR_ADD, session.menuKind == MenuKind.ADD_MODULE, Cart.lane(0))

        // Single-display skiff tabs if not dual display
        if (!session.dualDisplayActive && session.doc.cases.size > 1) {
            for (ci in session.doc.cases.lastIndex downTo 0) {
                val lbl = "S${ci + 1}"
                val tw = px.textWidth(lbl) + 6
                if (rx - tw < 6 + px.textWidth(title) + 8) break
                rx -= tw
                val on = vp.caseIndex == ci
                if (on) px.rect(rx, 3, tw, 12, Cart.SLATE)
                px.text(lbl, rx + 3, 6, if (on) Cart.GOLD else Cart.FOG)
                vp.hits.add(TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_TAB_BASE + ci), TargetId.KIND_HEADER, rx, 0, tw, Cart.HEADER)
                rx -= 3
            }
        }
    }

    private fun drawOverview(px: Px, vp: RackViewport) {
        val top = Cart.HEADER + 5
        val mainCase = session.doc.cases.firstOrNull() ?: return
        px.text("RACK NAVIGATOR · TAP TO PAN TOP DISPLAY", 8, top, Cart.FOG)
        var y = top + 14
        for (row in mainCase.rows) {
            val rowH = 56
            var x = 8
            for (modId in row.moduleIds) {
                val m = session.doc.moduleById(modId) ?: continue
                val mw = (m.kind.widthPx / 2).coerceAtLeast(28)
                px.frame(x, y, mw, rowH, Cart.BAND, m.kind.accentColor())
                px.textCenter(m.label, x + mw / 2, y + 6, m.kind.accentColor())
                x += mw + 2
            }
            val camX = 8 + session.viewports[0].scrollX / 2
            val camW = (px.w / 2).coerceAtMost((x - 8).coerceAtLeast(40))
            px.corners(camX, y - 2, camW, rowH + 4, Cart.GOLD)
            y += rowH + 8
        }
    }

    /**
     * Stage 3: Steevio-Style Live Performance Switchboard & Bindable Macro Deck.
     * Displays 8 live Switched-Mult / transport routing switches + 6 bindable Macro dials + live Master Scope/VU.
     */
    private fun drawPerformDeck(px: Px, vp: RackViewport, nowMs: Long) {
        val top = Cart.HEADER + 4
        val areaH = px.h - Cart.HEADER - Cart.FOOTER - 8
        val pad = 6
        val innerW = px.w - pad * 2

        // Top Strip: Macro Switchboard title + Master MUTE kill button + compact Master Scope + Stereo VU
        val stripH = 26
        px.frame(pad, top, innerW, stripH, Cart.DUSK, Cart.SLATE)
        px.text("MACRO SWITCHBOARD · ${session.doc.name}", pad + 6, top + 5, Cart.GOLD)
        px.text("SM·4 / MIX MUTES + 6 MACROS", pad + 6, top + 15, Cart.FOG)

        // Direct kill-all-sound button inside MACR deck (also bound to L3!)
        val muteW = 46
        val muteX = pad + innerW - muteW - 56
        val muteTid = TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_MUTE)
        val muteFoc = isFocused(vp, muteTid)
        px.button(muteX, top + 5, muteW, 16, if (session.masterMuted) "MUTED" else "MUTE", session.masterMuted, Cart.ERROR, muteFoc, false)
        vp.hits.add(muteTid, TargetId.KIND_HEADER, muteX, top + 4, muteW, 18)

        val scopeW = (innerW / 4).coerceIn(58, 120)
        val sx = muteX - scopeW - 6
        if (sx > pad + 128) {
            px.frame(sx, top + 3, scopeW, stripH - 6, Cart.INK, Cart.lane(6))
            val midY = top + stripH / 2
            px.rect(sx + 2, midY, scopeW - 4, 1, Cart.BAND)
            var prevY = midY
            val sw = scopeW - 4
            for (i in 0 until sw) {
                val idx = (i * session.telemetry.scope.size / sw).coerceIn(0, session.telemetry.scope.lastIndex)
                val yy = (midY - session.telemetry.scope[idx] * 8f).roundToInt()
                if (i > 0) px.line(sx + 1 + i, prevY, sx + 2 + i, yy, Cart.lane(0), 1)
                prevY = yy
            }
        }
        val vux = pad + innerW - 50
        val litL = (session.telemetry.masterPeakL * 9f).roundToInt().coerceIn(0, 8)
        val litR = (session.telemetry.masterPeakR * 9f).roundToInt().coerceIn(0, 8)
        for (i in 0 until 8) {
            val col = if (i >= 6) Cart.ERROR else if (i >= 4) Cart.GOLD else Cart.lane(0)
            px.rect(vux + i * 5, top + 6, 4, 5, if (i < litL) col else Cart.DEEP)
            px.rect(vux + i * 5, top + 14, 4, 5, if (i < litR) col else Cart.DEEP)
        }

        // Section 1: 8 Tactile Switchboard Pads (2 rows x 4 cols)
        val padsTop = top + stripH + 6
        val padsH = ((areaH - stripH - 12) * 0.44f).roundToInt().coerceIn(66, 98)
        val pads = session.collectPerfPads()
        val gap = 4
        val colW = (innerW - gap * 3) / 4
        val rowH = (padsH - gap) / 2

        for (i in 0 until 8) {
            val col = i % 4
            val row = i / 4
            val bx = pad + col * (colW + gap)
            val by = padsTop + row * (rowH + gap)
            val binding = pads.getOrNull(i)
            val tid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_PERF_PAD, i)
            val foc = isFocused(vp, tid)
            if (binding != null) {
                val on = session.doc.param(binding.modId, binding.paramIdx) >= 0.5f
                val accent = Cart.lane(binding.accentLane)
                px.frame(bx, by, colW, rowH, if (on) Cart.BAND else Cart.NIGHT, if (on) accent else Cart.SLATE)
                px.rect(bx + 2, by + 2, colW - 4, 3, if (on) accent else Cart.DEEP)
                px.text(binding.label, bx + 5, by + 8, if (on) Cart.WHITE else Cart.BONE)
                px.text(binding.subLabel, bx + 5, by + 18, if (on) accent else Cart.FOG)
                val badge = if (on) "ON" else "OFF"
                px.textRight(badge, bx + colW - 5, by + rowH - 11, if (on) Cart.GOLD else Cart.SLATE)
                if (foc) px.corners(bx - 1, by - 1, colW + 2, rowH + 2, Cart.GOLD)
                vp.hits.add(tid, TargetId.KIND_BTN, bx, by, colW, rowH)
            } else {
                px.frame(bx, by, colW, rowH, Cart.NIGHT, Cart.DEEP)
                px.textCenter("ADD SM·4", bx + colW / 2, by + rowH / 2 - 3, Cart.SLATE)
            }
        }

        // Section 2: 6 Bindable Macro Dials (6 cols x 1 row)
        val macTop = padsTop + padsH + 6
        val macH = (top + areaH - macTop).coerceAtLeast(68)
        px.frame(pad, macTop, innerW, macH, Cart.DUSK, Cart.SLATE)
        val slotW = (innerW - 8) / 6
        val dialR = (minOf(slotW / 2 - 8, macH / 4)).coerceIn(8, 13)
        val dialCy = macTop + 14 + dialR

        for (i in 0 until 6) {
            val mk = session.doc.macros.getOrNull(i) ?: continue
            val cx = pad + 4 + i * slotW + slotW / 2
            val accent = Cart.lane(i)
            val tid = TargetId.pack(TargetId.KIND_DIAL, TargetId.MOD_MACRO_DIAL, i)
            val foc = isFocused(vp, tid)
            val held = foc && session.heldAdjust
            px.dial(cx, dialCy, dialR, mk.value, accent, foc, held, 0f)
            px.textCenter(mk.name.take(8), cx, dialCy + dialR + 5, if (foc) Cart.GOLD else Cart.BONE)
            val cntTxt = when (mk.bindings.size) {
                0 -> "UNBOUND"
                1 -> session.doc.moduleById(mk.bindings[0].modId)?.label ?: "1× BOUND"
                else -> "${mk.bindings.size}× BOUND"
            }
            px.textCenter(cntTxt, cx, dialCy + dialR + 14, if (mk.bindings.isEmpty()) Cart.FOG else accent)
            vp.hits.add(tid, TargetId.KIND_DIAL, cx - dialR - 6, dialCy - dialR - 6, (dialR + 6) * 2 + 1, (dialR + 6) * 2 + 16, cx, dialCy)

            val btnY = macTop + macH - 16
            if (mk.bindings.isNotEmpty() && slotW >= 54) {
                val bw = (slotW - 10) / 2
                drawBtn(px, vp, TargetId.MOD_MACRO_BIND, i, cx - bw - 1, btnY, bw, 12, "BND", session.macroLearnIdx == i, Cart.GOLD)
                drawBtn(px, vp, TargetId.MOD_MACRO_BIND, 10 + i, cx + 1, btnY, bw, 12, "CLR", false, Cart.ERROR)
            } else {
                val bw = (slotW - 8).coerceAtMost(44)
                drawBtn(px, vp, TargetId.MOD_MACRO_BIND, i, cx - bw / 2, btnY, bw, 12, "BIND", session.macroLearnIdx == i, Cart.GOLD)
            }
        }
    }

    private fun drawRackCase(px: Px, vp: RackViewport, case: RackCase, nowMs: Long) {
        val areaTop = Cart.HEADER + 2
        val areaH = px.h - Cart.HEADER - Cart.FOOTER - 4
        val rowCount = case.rows.size.coerceAtLeast(1)

        // Compute total rack dimensions using STRICT fixed 3U row height!
        var maxRowW = 0
        for (row in case.rows) {
            var rw = 0
            for (i in row.moduleIds.indices) {
                val m = session.doc.moduleById(row.moduleIds[i]) ?: continue
                rw += m.kind.widthPx + if (i > 0) MOD_GAP else 0
            }
            if (rw > maxRowW) maxRowW = rw
        }
        val totalH = rowCount * ROW_HEIGHT_3U + (rowCount - 1) * ROW_GAP
        val maxScrollX = (maxRowW + 8 - px.w).coerceAtLeast(0)
        val maxScrollY = (totalH + 4 - areaH).coerceAtLeast(0)
        vp.maxScrollX = maxScrollX
        vp.maxScrollY = maxScrollY
        vp.scrollX = vp.scrollX.coerceIn(0, maxScrollX)
        vp.scrollY = vp.scrollY.coerceIn(0, maxScrollY)

        px.setClip(0, Cart.HEADER, px.w, px.h - Cart.HEADER - Cart.FOOTER)

        val needOffscreenJacks = session.cableVisibility != CableVisibility.HIDE ||
            vp.pendingJackId > 0 ||
            session.dragCableFromTarget > 0

        for (rIdx in case.rows.indices) {
            val row = case.rows[rIdx]
            val ry = areaTop + rIdx * (ROW_HEIGHT_3U + ROW_GAP) - vp.scrollY
            val rowVisible = ry + ROW_HEIGHT_3U >= Cart.HEADER && ry <= px.h - Cart.FOOTER
            if (!rowVisible && !needOffscreenJacks) continue

            if (rowVisible) {
                // Crisp Eurorack aluminum-slate mounting rails behind each 3U row!
                px.rect(0, ry, px.w, 2, Cart.BAR)
                px.rect(0, ry + ROW_HEIGHT_3U - 2, px.w, 2, Cart.BAR)
            }

            var rw = 0
            for (i in row.moduleIds.indices) {
                val m = session.doc.moduleById(row.moduleIds[i]) ?: continue
                rw += m.kind.widthPx + if (i > 0) MOD_GAP else 0
            }
            var x = if (rw + 8 <= px.w && maxScrollX == 0) (px.w - rw) / 2 else 4 - vp.scrollX

            for (modId in row.moduleIds) {
                val mod = session.doc.moduleById(modId) ?: continue
                val mw = mod.kind.widthPx
                val modVisible = rowVisible && x + mw >= -20 && x <= px.w + 20
                if (modVisible) {
                    isLayoutOnly = false
                    drawModuleShell(px, vp, mod.id, x, ry, mw, ROW_HEIGHT_3U, mod.label, mod.kind.accentColor(), mod.kind.category == ModuleCategory.CV, nowMs)
                    ModulePainters.drawBody(this, px, vp, mod, x, ry, mw, ROW_HEIGHT_3U, nowMs)
                } else if (needOffscreenJacks) {
                    // Record off-screen jack positions (zero pixels, zero hitboxes) so cables spanning off-screen never vanish!
                    isLayoutOnly = true
                    px.setClip(0, 0, 0, 0)
                    ModulePainters.drawBody(this, px, vp, mod, x, ry, mw, ROW_HEIGHT_3U, nowMs)
                    isLayoutOnly = false
                    px.setClip(0, Cart.HEADER, px.w, px.h - Cart.HEADER - Cart.FOOTER)
                }
                x += mw + MOD_GAP
            }
        }
        isLayoutOnly = false

        drawCables(px, vp, nowMs)

        // Subtle horizontal/vertical scrollbars when zoomed in on a wide or multi-row rack
        if (maxScrollX > 0) {
            val barW = ((px.w.toFloat() / (maxRowW + 8)) * (px.w - 16)).roundToInt().coerceAtLeast(24)
            val barX = 8 + ((vp.scrollX.toFloat() / maxScrollX) * (px.w - 16 - barW)).roundToInt()
            px.rect(barX, px.h - Cart.FOOTER - 3, barW, 2, Cart.FOG)
        }
        if (maxScrollY > 0) {
            val trackH = areaH - 8
            val barH = ((areaH.toFloat() / totalH) * trackH).roundToInt().coerceAtLeast(20)
            val barY = areaTop + 4 + ((vp.scrollY.toFloat() / maxScrollY) * (trackH - barH)).roundToInt()
            px.rect(px.w - 3, barY, 2, barH, Cart.FOG)
        }

        px.resetClip()
    }

    private fun drawModuleShell(px: Px, vp: RackViewport, modId: Int, x: Int, y: Int, w: Int, h: Int, title: String, accent: Int, isCvStyle: Boolean, nowMs: Long) {
        val isModFocused = session.menuKind == MenuKind.NONE &&
            session.activeDisplay == vp.displayIndex &&
            session.focusedModIdForViewport(vp) == modId
        val flash = if (isModFocused && session.focusedModId == modId) {
            (1f - (nowMs - session.focusedModFlashMs) / 360f).coerceIn(0f, 1f)
        } else 0f

        val fill = if (isCvStyle) Cart.BAND else Cart.NIGHT
        val baseEdge = if (isCvStyle) Cart.FOG else Cart.SLATE
        val edge = if (isModFocused) Cart.mix(Cart.GOLD, Cart.WHITE, flash * 0.85f) else baseEdge
        px.frame(x, y, w, h, fill, edge)
        if (isModFocused) {
            // Crisp active-module perimeter glow + bright 360ms arrival border flash so you never lose your cursor!
            val glowCol = Cart.mix(Cart.GOLD, Cart.WHITE, flash)
            px.rect(x, y, w, 1, glowCol)
            px.rect(x, y + h - 1, w, 1, glowCol)
            px.rect(x, y, 1, h, glowCol)
            px.rect(x + w - 1, y, 1, h, glowCol)
            if (flash > 0.12f) {
                val innerCol = Cart.mix(accent, Cart.WHITE, flash * 0.7f)
                px.rect(x + 2, y + 2, w - 4, 1, innerCol)
                px.rect(x + 2, y + h - 3, w - 4, 1, innerCol)
                px.rect(x + 2, y + 2, 1, h - 4, innerCol)
                px.rect(x + w - 3, y + 2, 1, h - 4, innerCol)
            }
        }
        // Record faceplate rect outside HitMap for touch tap-to-focus (never an invisible D-pad cursor stop!)
        vp.moduleRects += ModuleRect(modId, x, y, w, h)
        // Corner mounting screws
        val screwCol = if (isModFocused) Cart.GOLD else Cart.FOG
        px.rect(x + 3, y + 3, 2, 2, screwCol)
        px.rect(x + w - 5, y + 3, 2, 2, screwCol)
        px.rect(x + 3, y + h - 5, 2, 2, screwCol)
        px.rect(x + w - 5, y + h - 5, 2, 2, screwCol)
        // Title plate (lights up gold when module owns cursor; tap focuses module; long-press or A opens EDIT)
        val titleBg = if (isModFocused) Cart.mix(Cart.GOLD, Cart.WHITE, flash * 0.45f) else if (isCvStyle) Cart.DUSK else Cart.BAR
        val titleFg = if (isModFocused) Cart.ON_ACCENT else accent
        px.rect(x + 7, y + 2, w - 14, 11, titleBg)
        px.rect(x + 7, y + 12, w - 14, 1, if (isModFocused) Cart.WHITE else accent)
        px.textCenter(title, x + w / 2, y + 4, titleFg)
        val titleTid = TargetId.pack(TargetId.KIND_HEADER, modId, TargetId.HDR_MOD_TITLE)
        if (isFocused(vp, titleTid)) px.cursor(x + 6, y + 1, w - 12, 13, false)
        vp.hits.add(titleTid, TargetId.KIND_HEADER, x + 4, y, w - 8, 14)
    }

    // ---- Shared control drawing helpers used by ModulePainters -------------

    fun isFocused(vp: RackViewport, tid: Int): Boolean =
        session.menuKind == MenuKind.NONE && session.activeDisplay == vp.displayIndex && vp.focusTargetId == tid

    fun drawDial(px: Px, vp: RackViewport, modId: Int, paramIdx: Int, label: String, cx: Int, cy: Int, r: Int, accent: Int, nowMs: Long) {
        if (isLayoutOnly) return
        val tid = TargetId.pack(TargetId.KIND_DIAL, modId, paramIdx)
        val foc = isFocused(vp, tid)
        val held = foc && session.heldAdjust
        val v = session.doc.param(modId, paramIdx)
        px.dial(cx, cy, r, v, accent, foc, held, session.flashAmount(modId, paramIdx, nowMs))
        px.textCenter(label, cx, cy + r + 7, if (foc) Cart.GOLD else Cart.BONE)
        vp.hits.add(tid, TargetId.KIND_DIAL, cx - r - 6, cy - r - 6, (r + 6) * 2 + 1, (r + 6) * 2 + 14, cx, cy)
    }

    fun drawJack(px: Px, vp: RackViewport, modId: Int, portIdx: Int, isOut: Boolean, label: String, cx: Int, cy: Int, color: Int) {
        val kind = if (isOut) TargetId.KIND_JACK_OUT else TargetId.KIND_JACK_IN
        val tid = TargetId.pack(kind, modId, portIdx)
        vp.jackX[tid] = cx
        vp.jackY[tid] = cy
        vp.jackColor[tid] = color
        if (isLayoutOnly) return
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
    }

    fun drawBtn(px: Px, vp: RackViewport, modId: Int, subIdx: Int, x: Int, y: Int, w: Int, h: Int, label: String, lit: Boolean, accent: Int) {
        if (isLayoutOnly) return
        val tid = TargetId.pack(TargetId.KIND_BTN, modId, subIdx)
        val foc = isFocused(vp, tid)
        px.button(x, y, w, h, label, lit, accent, foc, foc && session.heldAdjust)
        vp.hits.add(tid, TargetId.KIND_BTN, x, y, w, h)
    }

    // ---- Modal Cartridge Menus (+MOD / PATCHES / MODULE EDIT) --------------

    private fun drawMenuOverlay(px: Px, vp: RackViewport) {
        // Dim backdrop
        px.rect(0, Cart.HEADER, px.w, px.h - Cart.HEADER - Cart.FOOTER, Cart.withAlpha(Cart.INK, 190))

        val mw = (px.w - 36).coerceIn(240, 348)
        val mh = (px.h - Cart.HEADER - Cart.FOOTER - 18).coerceIn(160, 224)
        val mx = (px.w - mw) / 2
        val my = Cart.HEADER + (px.h - Cart.HEADER - Cart.FOOTER - mh) / 2

        // Clear underlying hits so touches only target the modal menu
        vp.hits.clear()
        px.frame(mx, my, mw, mh, Cart.DUSK, Cart.GOLD)

        val title = when (session.menuKind) {
            MenuKind.ADD_MODULE -> if (session.replaceTargetModId > 0) {
                "REPLACE ${session.doc.moduleById(session.replaceTargetModId)?.label ?: "MOD"} WITH:"
            } else {
                "ADD MODULE TO RACK"
            }
            MenuKind.PATCHES -> "PATCHES & FACTORY PRESETS"
            MenuKind.MODULE_EDIT -> "EDIT MODULE: ${session.doc.moduleById(session.menuTargetModId)?.label ?: ""}"
            MenuKind.HELP -> if (session.gamepadConnected) "CONTROLS & KEYBINDS (L2+R2)" else "TOUCH GESTURES (3-FINGER HOLD)"
            MenuKind.INFO -> "AUDIO ENGINE & WAV TAKES"
            MenuKind.VALUE_PICKER -> session.pickerTitle
            MenuKind.MODULE_JUMP -> "JUMP TO MODULE (L2+↓)"
            MenuKind.NONE -> ""
        }
        px.rect(mx + 2, my + 2, mw - 4, 14, Cart.BAR)
        px.text(title, mx + 8, my + 5, Cart.GOLD)
        // Close [X]
        val cx = mx + mw - 18
        px.rect(cx, my + 3, 14, 12, Cart.DEEP)
        px.text("X", cx + 4, my + 5, Cart.ERROR)
        vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_CLOSE, 0), TargetId.KIND_BTN, cx - 2, my, 18, 18)

        var y = my + 19
        if (session.menuKind == MenuKind.ADD_MODULE) {
            val isReplace = session.replaceTargetModId > 0
            if (!isReplace) {
                // Destination Skiff -> Row picker strip (tappable pills; X = Skiff, Y = Row on controller)
                val dstCaseIdx = session.addTargetCaseIndex.coerceIn(0, session.doc.cases.lastIndex.coerceAtLeast(0))
                val dstCase = session.doc.cases.getOrNull(dstCaseIdx)
                val rowTotal = dstCase?.rows?.size ?: 1
                val dstRowIdx = session.addTargetRowIndex.coerceIn(0, rowTotal)
                val caseLbl = "S${dstCaseIdx + 1}:${(dstCase?.name ?: "SKIFF").substringAfter("· ").take(12)} ▾"
                val rowLbl = if (dstRowIdx >= rowTotal) "+NEW ROW ${rowTotal + 1} ▾" else "ROW ${dstRowIdx + 1}/$rowTotal ▾"

                var dx = mx + 6
                px.text("TO:", dx, y + 3, Cart.FOG)
                dx += px.textWidth("TO:") + 3
                if (session.gamepadConnected) {
                    px.cap(dx, y + 1, "X", Cart.lane(1))
                    dx += px.textWidth("X") + 6
                }
                val cw = (px.textWidth(caseLbl) + 6).coerceAtMost(mw - 132)
                px.rect(dx, y, cw, 12, Cart.DEEP)
                px.rect(dx, y + 11, cw, 1, Cart.GOLD)
                px.text(caseLbl, dx + 3, y + 2, Cart.GOLD)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_DEST_CASE, 0), TargetId.KIND_BTN, dx, y, cw, 13)
                dx += cw + 3

                px.text("→", dx, y + 2, Cart.FOG)
                dx += px.textWidth("→") + 3
                if (session.gamepadConnected) {
                    px.cap(dx, y + 1, "Y", Cart.lane(3))
                    dx += px.textWidth("Y") + 6
                }
                val rwChip = (px.textWidth(rowLbl) + 6).coerceAtMost((mx + mw - 6 - dx).coerceAtLeast(48))
                px.rect(dx, y, rwChip, 12, Cart.DEEP)
                px.rect(dx, y + 11, rwChip, 1, Cart.lane(6))
                px.text(rowLbl, dx + 3, y + 2, if (dstRowIdx >= rowTotal) Cart.GOLD else Cart.lane(6))
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_DEST_ROW, 0), TargetId.KIND_BTN, dx, y, rwChip, 13)
                y += 15
            }

            // Category strip (wraps onto a second line cleanly on narrow portrait screens!)
            var tx = mx + 6
            for ((ci, cat) in ModuleCategory.entries.withIndex()) {
                val tw = px.textWidth(cat.label) + 6
                if (tx + tw > mx + mw - 6 && tx > mx + 6) {
                    tx = mx + 6
                    y += 14
                }
                val on = ci == session.menuCategory
                px.rect(tx, y, tw, 12, if (on) Cart.GOLD else Cart.DEEP)
                px.text(cat.label, tx + 3, y + 3, if (on) Cart.ON_ACCENT else Cart.BONE)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_CAT, ci), TargetId.KIND_BTN, tx, y, tw, 13)
                tx += tw + 2
            }
            y += 15

            val mods = session.modulesInMenuCategory()
            val items = mutableListOf<Triple<String, String, Int>>()
            for (k in mods) items += Triple(k.title, k.fullName, k.accentColor())
            if (!isReplace) {
                items += Triple("+ BUS·6", "Add 6-Ch Bus Link (Banks A-D: B1-B24)", Cart.lane(6))
                items += Triple("+ ROW", "Add another 3U row to this skiff", Cart.lane(6))
                items += Triple("+ SKIFF", "Create a new Rack Case / Skiff", Cart.GOLD)
            }

            val visible = ((my + mh - 6 - y) / 16).coerceAtLeast(4)
            val start = (session.menuCursor - visible / 2).coerceIn(0, (items.size - visible).coerceAtLeast(0))
            for (idx in start until minOf(items.size, start + visible)) {
                val item = items[idx]
                val sel = idx == session.menuCursor
                px.rect(mx + 6, y, mw - 12, 14, if (sel) Cart.SLATE else Cart.NIGHT)
                if (sel) px.corners(mx + 5, y - 1, mw - 10, 16, Cart.GOLD)
                px.text(item.first, mx + 12, y + 3, item.third)
                px.text(item.second, mx + 64, y + 3, if (sel) Cart.WHITE else Cart.BONE)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, idx), TargetId.KIND_BTN, mx + 6, y, mw - 12, 14)
                y += 16
            }
        } else if (session.menuKind == MenuKind.PATCHES) {
            val rows = mutableListOf<Pair<String, Int>>()
            rows += ("+ NEW BLANK PATCH" to Cart.GOLD)
            for ((name, _) in PatchDocument.FACTORY_PRESETS) rows += ("PRESET · $name" to Cart.lane(0))
            for (s in 0 until 4) {
                val tag = if (session.storage.slotExists(s)) "SAVED" else "EMPTY"
                rows += ("LOAD SLOT ${s + 1} ($tag)" to Cart.lane(1))
            }
            for (s in 0 until 4) {
                rows += ("SAVE TO SLOT ${s + 1}" to Cart.GOLD)
            }
            val visible = ((my + mh - 6 - y) / 14).coerceAtLeast(4)
            val start = (session.menuCursor - visible / 2).coerceIn(0, (rows.size - visible).coerceAtLeast(0))
            for (idx in start until minOf(rows.size, start + visible)) {
                val (lbl, col) = rows[idx]
                val sel = idx == session.menuCursor
                px.rect(mx + 6, y, mw - 12, 13, if (sel) Cart.SLATE else Cart.NIGHT)
                if (sel) px.corners(mx + 5, y - 1, mw - 10, 15, Cart.GOLD)
                px.text(lbl, mx + 12, y + 3, if (sel) Cart.WHITE else col)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, idx), TargetId.KIND_BTN, mx + 6, y, mw - 12, 13)
                y += 14
            }
        } else if (session.menuKind == MenuKind.MODULE_EDIT) {
            val actions = mutableListOf(
                "← MOVE MODULE LEFT" to Cart.BONE,
                "→ MOVE MODULE RIGHT" to Cart.BONE,
                "↑ MOVE UP A ROW" to Cart.lane(6),
                "↓ MOVE DOWN A ROW (+NEW ROW)" to Cart.lane(6),
                "⇄ MOVE TO NEXT SKIFF / RACK" to Cart.GOLD,
                "⇄ REPLACE MODULE (KEEP CABLES)" to Cart.lane(0),
                "× DELETE MODULE & CABLES" to Cart.ERROR,
            )
            for (t in session.moduleEditTuneActions()) {
                actions += (t.label to Cart.lane(0))
            }
            val visible = ((my + mh - 6 - y) / 15).coerceAtLeast(4)
            val start = (session.menuCursor - visible / 2).coerceIn(0, (actions.size - visible).coerceAtLeast(0))
            for (idx in start until minOf(actions.size, start + visible)) {
                val pair = actions[idx]
                val sel = idx == session.menuCursor
                px.rect(mx + 10, y, mw - 20, 14, if (sel) Cart.SLATE else Cart.NIGHT)
                if (sel) px.corners(mx + 9, y - 1, mw - 18, 16, Cart.GOLD)
                px.text(pair.first, mx + 16, y + 3, if (sel) Cart.WHITE else pair.second)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, idx), TargetId.KIND_BTN, mx + 10, y, mw - 20, 14)
                y += 15
            }
        } else if (session.menuKind == MenuKind.HELP) {
            val binds = if (session.gamepadConnected) arrayOf(
                "D-PAD"      to "Snap cursor · HOLD B+DPAD: jump mod",
                "HOLD A+LS"  to "Turn knob · HOLD A on btn: pick list",
                "A / B"      to "Plug/toggle · B: cancel/unplug/gate",
                "X / Y"      to "Cycle cables / integer zoom",
                "R3 / L1·R1" to "Switch screen/skiff · Pan wide rack",
                "SELECT"     to "Toggle MACR deck / bottom nav",
                "START / R2" to "Patches (+Blank) · Add module",
                "L2+↑ / ↓"   to "Master MUTE  ·  Module Jump Finder",
                "L2+→ / ←"   to "Follow cable to peer  ·  Jump back",
                "L2+B / X·Y" to "Edit/Tune module · Undo / Redo",
                "L2+START"   to "INFO (Theme, Haptics, Notches, WAV)",
                "TAP MOD"    to "Tap any module to snap cursor there",
            ) else arrayOf(
                "DRAG DIAL"  to "Up/down turns · slide side = FINE",
                "2× DIAL"    to "Double-tap dial resets to default",
                "HOLD BTN"   to "Long-press mode btn opens value list",
                "DRAG JACK"  to "Drag jack-to-jack (or tap → tap)",
                "HOLD JACK"  to "Long-press plugged jack to unplug",
                "HOLD TITLE" to "Long-press module title to edit/tune",
                "2F DRAG"    to "Two-finger drag pans anywhere",
                "2F PINCH"   to "Pinch steps integer zoom (down to 1×)",
                "3F HOLD"    to "Hold 3 fingers to peek gestures",
                "MACR/MUTE"  to "Macro Switchboard · Kill-all Mute",
                "INFO/PATCH" to "Themes/Haptics/WAV · +Blank/Presets",
            )
            for ((k, desc) in binds) {
                if (y + 11 > my + mh - 4) break
                px.cap(mx + 8, y, k, if (k.startsWith("A") || k.startsWith("HOLD") || k.startsWith("DRAG")) Cart.lane(0) else if (k.startsWith("L2") || k.startsWith("R3")) Cart.lane(2) else Cart.FOG)
                px.text(desc, mx + 82, y + 1, Cart.BONE)
                y += 12
            }
        } else if (session.menuKind == MenuKind.VALUE_PICKER) {
            val curVal = session.doc.param(session.pickerModId, session.pickerParamIdx).roundToInt() - session.pickerValueOffset
            val visible = ((my + mh - 6 - y) / 14).coerceAtLeast(4)
            val start = (session.menuCursor - visible / 2).coerceIn(0, (session.pickerOptions.size - visible).coerceAtLeast(0))
            for (idx in start until minOf(session.pickerOptions.size, start + visible)) {
                val opt = session.pickerOptions[idx]
                val sel = idx == session.menuCursor
                val isCur = idx == curVal
                px.rect(mx + 10, y, mw - 20, 13, if (sel) Cart.SLATE else Cart.NIGHT)
                if (sel) px.corners(mx + 9, y - 1, mw - 18, 15, Cart.GOLD)
                val prefix = if (isCur) "● " else "  "
                px.text("$prefix$opt", mx + 16, y + 3, if (sel) Cart.WHITE else if (isCur) Cart.GOLD else Cart.BONE)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, idx), TargetId.KIND_BTN, mx + 10, y, mw - 20, 13)
                y += 14
            }
        } else if (session.menuKind == MenuKind.MODULE_JUMP) {
            val entries = session.allModulesForJump()
            val visible = ((my + mh - 6 - y) / 14).coerceAtLeast(4)
            val start = (session.menuCursor - visible / 2).coerceIn(0, (entries.size - visible).coerceAtLeast(0))
            for (idx in start until minOf(entries.size, start + visible)) {
                val (ci, ri, mod) = entries[idx]
                val sel = idx == session.menuCursor
                px.rect(mx + 8, y, mw - 16, 13, if (sel) Cart.SLATE else Cart.NIGHT)
                if (sel) px.corners(mx + 7, y - 1, mw - 14, 15, Cart.GOLD)
                px.text("S${ci + 1}·R${ri + 1}", mx + 12, y + 3, Cart.FOG)
                px.text(mod.label, mx + 52, y + 3, mod.kind.accentColor())
                px.text(mod.kind.fullName, mx + 102, y + 3, if (sel) Cart.WHITE else Cart.BONE)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, idx), TargetId.KIND_BTN, mx + 8, y, mw - 16, 13)
                y += 14
            }
        } else if (session.menuKind == MenuKind.INFO) {
            val d = session.diagnostics
            val modeStr = if (d.exclusive) "AAUDIO EXCLUSIVE" else "AAUDIO SHARED"
            val latStr = "${(d.latencyMs * 10f).roundToInt() / 10f} ms"
            px.text("ENGINE: $modeStr · ${d.sampleRate} Hz", mx + 10, y, Cart.lane(0)); y += 11
            px.text("BURST: ${d.framesPerBurst} fr (~$latStr) · XRUNS: ${d.xRunCount}", mx + 10, y, Cart.BONE); y += 11
            px.text("RACK: ${session.doc.modules.size} MODS · ${session.doc.cables.size} CABLES · CPU ${session.telemetry.cpuLoadPct.roundToInt()}%", mx + 10, y, Cart.lane(6)); y += 13

            val btns = arrayOf(
                "THEME: ${Cart.theme.displayName} (TAP TO SWITCH)" to Cart.GOLD,
                "HAPTICS / RUMBLE: ${if (session.hapticsEnabled) "ON" else "OFF"}" to Cart.lane(6),
                "PITCH & CENTER NOTCHES: ${if (session.detentsEnabled) "ON" else "OFF"}" to Cart.lane(0),
                (if (session.masterMuted) "MASTER MUTE: ON (L3 TO UNMUTE)" else "MASTER MUTE: LIVE (L3 TO SILENCE)") to Cart.ERROR,
                "UNDO LAST EDIT (L2+X)" to Cart.BONE,
                "REDO EDIT (L2+Y)" to Cart.lane(1),
            )
            for ((idx, pair) in btns.withIndex()) {
                val sel = idx == session.menuCursor
                px.rect(mx + 10, y, mw - 20, 12, if (sel) Cart.SLATE else Cart.NIGHT)
                if (sel) px.corners(mx + 9, y - 1, mw - 18, 14, Cart.GOLD)
                px.text(pair.first, mx + 16, y + 2, if (sel) Cart.WHITE else pair.second)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, idx), TargetId.KIND_BTN, mx + 10, y, mw - 20, 12)
                y += 13
            }
            y += 3
            px.text("WAV TAKES (${d.wavTakes.size}):", mx + 10, y, Cart.ERROR); y += 10
            if (d.wavTakes.isEmpty()) {
                px.text("  (None yet — arm REC·1 & SAVE)", mx + 10, y, Cart.FOG)
            } else {
                for (take in d.wavTakes.take(2)) {
                    if (y + 10 > my + mh - 4) break
                    px.text("  • $take", mx + 10, y, Cart.BONE)
                    y += 10
                }
            }
        }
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
        if (session.dragCableFromTarget > 0 && session.dragDisplay == vp.displayIndex) {
            val x0 = vp.jackX[session.dragCableFromTarget]
            val y0 = vp.jackY[session.dragCableFromTarget]
            val col = vp.jackColor[session.dragCableFromTarget] ?: Cart.GOLD
            if (x0 != null && y0 != null) {
                px.cable(x0, y0, session.dragPointerX, session.dragPointerY, col, 6f, 240, -1f)
            }
        }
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

        if (session.gamepadConnected) {
            val hints = when {
                session.menuKind == MenuKind.HELP -> arrayOf("B" to "CLOSE")
                session.menuKind == MenuKind.ADD_MODULE && session.replaceTargetModId > 0 -> arrayOf("A" to "REPLACE", "←→" to "CAT", "B" to "CANCEL")
                session.menuKind == MenuKind.ADD_MODULE -> arrayOf("A" to "ADD", "X" to "SKIFF", "Y" to "ROW", "←→" to "CAT", "B" to "CLOSE")
                session.menuKind != MenuKind.NONE -> arrayOf("A" to "SELECT", "B" to "CLOSE", "←→" to "CAT")
                session.l2ModifierHeld && !session.heldAdjust -> arrayOf("↑" to "MUTE", "↓" to "FIND", "→" to "CABLE", "←" to "BACK", "B" to "EDIT", "X" to "UNDO")
                vp.pendingJackId > 0 -> arrayOf("A" to "PLUG", "B" to "CANCEL", "X" to "CABLES")
                session.heldAdjust -> arrayOf("L-STK" to "ROTATE", "L2" to "FINE")
                else -> arrayOf("L2+" to "SHORTCUTS", "B+DP" to "JUMP", "A" to "TURN", "X" to "CABLE")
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
        } else {
            // Touch-only phone/tablet footer: zero controller button caps; tappable Cartridge action pills!
            fun touchPill(label: String, subIdx: Int, accent: Int, active: Boolean = false) {
                val w = px.textWidth(label) + 6
                if (x + w > px.w - 130) return
                px.rect(x, y + 2, w, 10, if (active) accent else Cart.DEEP)
                px.text(label, x + 3, y + 3, if (active) Cart.INK else accent)
                if (session.menuKind == MenuKind.NONE) {
                    vp.hits.add(TargetId.pack(TargetId.KIND_HEADER, 0, subIdx), TargetId.KIND_HEADER, x, y, w, Cart.FOOTER)
                }
                x += w + 4
            }
            val cabLbl = when (session.cableVisibility) {
                CableVisibility.FULL -> "CABLE:ON"
                CableVisibility.DIM -> "CABLE:DIM"
                CableVisibility.HIDE -> "CABLE:OFF"
            }
            touchPill(cabLbl, TargetId.HDR_CABLES, Cart.lane(1), session.cableVisibility != CableVisibility.FULL)
            touchPill("UNDO", TargetId.HDR_UNDO, Cart.GOLD)
            touchPill("REDO", TargetId.HDR_REDO, Cart.FOG)
            if (!session.dualDisplayActive && session.doc.cases.size > 1) {
                touchPill("SKIFF", TargetId.HDR_NEXT_SKIFF, Cart.lane(6))
            }
        }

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
        // Dynamically pick the richest parameter description that fits cleanly in the remaining footer width!
        val chosen = when {
            session.statusFull.length <= maxChars -> session.statusFull
            session.statusMedium.length <= maxChars -> session.statusMedium
            session.statusMessage.length <= maxChars -> session.statusMessage
            else -> session.statusMessage.substring(0, (maxChars - 1).coerceAtLeast(1)) + "…"
        }
        px.textRight(chosen, right, y + 3, blinkCol)
    }
}
