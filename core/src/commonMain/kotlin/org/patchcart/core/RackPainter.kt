package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.CartFont
import org.cartridgeui.Px
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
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
        const val ROW_GAP_TOUCH = 10
        const val MOD_GAP = 3
        /** Height of the thumb-friendly bottom Touch Action Bar when active. */
        const val TOUCH_BAR_H = 22
    }

    internal fun bottomChromeH(): Int = Cart.FOOTER + if (session.showTouchBar()) TOUCH_BAR_H else 0

    /** Computes visible start index for a scrollable modal list, respecting touch/wheel [RackSession.menuScrollOffset]. */
    private fun menuListStart(total: Int, visible: Int, rowH: Int, focusIdx: Int = session.menuCursor): Int {
        session.menuLastVisibleRows = visible.coerceAtLeast(1)
        session.menuLastRowHeight = rowH.coerceAtLeast(12)
        val maxStart = (total - visible).coerceAtLeast(0)
        val start = if (session.menuScrollOffset >= 0) {
            session.menuScrollOffset.coerceIn(0, maxStart)
        } else {
            (focusIdx - visible / 2).coerceIn(0, maxStart)
        }
        session.menuLastComputedStart = start
        return start
    }

    /** Draws a crisp vertical scrollbar track + thumb when a modal list overflows its visible rows. */
    private fun drawMenuScrollbar(px: Px, x: Int, y: Int, h: Int, total: Int, visible: Int, start: Int) {
        if (total <= visible || h < 16) return
        px.rect(x, y, 3, h, Cart.INK)
        val thumbH = ((visible.toFloat() / total) * h).roundToInt().coerceIn(10, h)
        val maxStart = (total - visible).coerceAtLeast(1)
        val thumbY = y + ((start.toFloat() / maxStart) * (h - thumbH)).roundToInt()
        px.rect(x, thumbY, 3, thumbH, Cart.GOLD)
    }

    fun draw(px: Px, displayIndex: Int, nowMs: Long, batteryPct: Int = 84) {
        val vp = session.viewports[displayIndex.coerceIn(0, 1)]
        vp.viewW = px.w
        vp.viewH = px.h
        if (displayIndex == 0) session.advanceLive(nowMs)
        session.tickEdgeAutoPan(displayIndex, nowMs)
        vp.hits.clear(bottomChromeH())
        vp.moduleRects.clear()
        vp.rowTops.clear()
        vp.jackX.clear()
        vp.jackY.clear()
        vp.jackColor.clear()

        px.rect(0, 0, px.w, px.h, Cart.NIGHT)

        val case = session.doc.cases.getOrNull(vp.caseIndex) ?: session.doc.cases.firstOrNull()

        when (vp.mode) {
            ViewportMode.OVERVIEW -> drawOverview(px, vp)
            ViewportMode.PERFORM -> drawPerformDeck(px, vp, nowMs)
            ViewportMode.DESK -> drawDeskView(px, vp, nowMs)
            ViewportMode.RACK -> if (case != null) drawRackCase(px, vp, case, nowMs)
        }

        // Draw top bar AFTER rack/desk/perform so header pixels AND header HitMap boxes ALWAYS sit on top of scrolled modules!
        drawHeader(px, vp, case)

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
        } else if (session.tutorialStep in 0..4 && session.menuKind == MenuKind.NONE && vp.mode == ViewportMode.RACK) {
            // Interactive 5-step "60s First Patch" spotlight beacons + top guidance pill
            val pulse = ((nowMs / 220L) % 2L).toInt()
            val (srcId, dstId) = session.tutorialBeaconTargets()
            for (tid in intArrayOf(srcId, dstId)) {
                if (tid <= 0) continue
                val jx = vp.jackX[tid]
                val jy = vp.jackY[tid]
                if (jx != null && jy != null) {
                    if (jx in 4..(px.w - 4) && jy in (Cart.HEADER + 4)..(px.h - bottomChromeH() - 4)) {
                        val r = 9 + pulse * 2
                        px.corners(jx - r, jy - r, r * 2 + 1, r * 2 + 1, Cart.GOLD)
                    } else {
                        // Off-screen tutorial target beacon: show a pulsing edge arrow pointing straight toward it!
                        val modLbl = session.doc.moduleById(TargetId.modId(tid))?.label ?: "MOD"
                        val ey = jy.coerceIn(Cart.HEADER + 26, (px.h - bottomChromeH() - 22).coerceAtLeast(Cart.HEADER + 26))
                        if (jx > px.w - 4) {
                            val txt = "$modLbl →"
                            val pw = px.textWidth(txt) + 8
                            val bx = px.w - pw - 2 - pulse * 2
                            px.frame(bx, ey - 7, pw, 14, Cart.INK, Cart.GOLD)
                            px.text(txt, bx + 4, ey - 4, Cart.GOLD)
                        } else if (jx < 4) {
                            val txt = "← $modLbl"
                            val pw = px.textWidth(txt) + 8
                            val bx = 2 + pulse * 2
                            px.frame(bx, ey - 7, pw, 14, Cart.INK, Cart.GOLD)
                            px.text(txt, bx + 4, ey - 4, Cart.GOLD)
                        } else if (jy > px.h - bottomChromeH() - 4) {
                            val txt = "↓ $modLbl"
                            val pw = px.textWidth(txt) + 8
                            val bx = jx.coerceIn(4, (px.w - pw - 4).coerceAtLeast(4))
                            val by = px.h - bottomChromeH() - 18 - pulse * 2
                            px.frame(bx, by, pw, 14, Cart.INK, Cart.GOLD)
                            px.text(txt, bx + 4, by + 3, Cart.GOLD)
                        }
                    }
                } else if (TargetId.kind(tid) == TargetId.KIND_DIAL) {
                    val mr = vp.moduleRects.firstOrNull { it.modId == TargetId.modId(tid) }
                    if (mr != null) {
                        val r = 1 + pulse
                        px.corners(mr.x - r, mr.y - r, mr.w + r * 2, mr.h + r * 2, Cart.GOLD)
                    }
                } else if (TargetId.kind(tid) == TargetId.KIND_HEADER) {
                    val hx = vp.hits.cxOf(tid)
                    val hy = vp.hits.cyOf(tid)
                    if (hx > 0 && hy > 0) {
                        val rw = 26 + pulse * 2
                        px.corners(hx - rw / 2, 1, rw, Cart.HEADER - 2, Cart.GOLD)
                    }
                }
            }
            val banner = session.tutorialBannerText()
            if (banner != null) {
                val by = Cart.HEADER + 2
                val bw = (px.w - 12).coerceAtMost(332)
                val bx = (px.w - bw) / 2
                px.frame(bx, by, bw, 16, Cart.INK, Cart.GOLD)
                val maxC = ((bw - 46) / CartFont.ADVANCE).coerceAtLeast(16)
                val drawTxt = if (banner.length > maxC) banner.take(maxC - 1) + "…" else banner
                px.text(drawTxt, bx + 6, by + 4, Cart.GOLD)
                val sx = bx + bw - 38
                px.rect(sx, by + 2, 34, 12, Cart.DEEP)
                px.textCenter("SKIP×", sx + 17, by + 4, Cart.FOG)
                vp.hits.add(TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_TUTORIAL_SKIP), TargetId.KIND_HEADER, sx - 2, by, 38, 16)
            }
        }

        // Visual edge auto-pan chevrons while dragging a cable toward the viewport border
        if (session.dragCableFromTarget > 0 && session.dragDisplay == displayIndex && session.menuKind == MenuKind.NONE) {
            val midY = Cart.HEADER + (px.h - Cart.HEADER - bottomChromeH()) / 2
            val pulse = ((nowMs / 160L) % 2L).toInt() * 2
            if (session.edgeAutoPanDirX > 0) {
                px.frame(px.w - 18 - pulse, midY - 10, 16, 20, Cart.INK, Cart.GOLD)
                px.textCenter("»", px.w - 10 - pulse, midY - 4, Cart.GOLD)
            } else if (session.edgeAutoPanDirX < 0) {
                px.frame(2 + pulse, midY - 10, 16, 20, Cart.INK, Cart.GOLD)
                px.textCenter("«", 10 + pulse, midY - 4, Cart.GOLD)
            }
            if (session.edgeAutoPanDirY > 0) {
                val by = px.h - bottomChromeH() - 18 - pulse
                px.frame(px.w / 2 - 12, by, 24, 15, Cart.INK, Cart.GOLD)
                px.textCenter("▼", px.w / 2, by + 4, Cart.GOLD)
            } else if (session.edgeAutoPanDirY < 0) {
                val by = Cart.HEADER + 4 + pulse
                px.frame(px.w / 2 - 12, by, 24, 15, Cart.INK, Cart.GOLD)
                px.textCenter("▲", px.w / 2, by + 4, Cart.GOLD)
            }
        }

        // Floating pending tap-to-patch pill (stays visible while panning/zooming across wide racks!)
        if (vp.pendingJackId > 0 && session.menuKind == MenuKind.NONE && vp.mode == ViewportMode.RACK) {
            val lbl = session.pendingJackLabel(vp)
            if (lbl != null) {
                val txt = "CABLE: $lbl → TAP TARGET"
                val maxW = (px.w - 12).coerceAtLeast(140)
                val bw = (px.textWidth(txt) + 34).coerceAtMost(maxW)
                val bx = (px.w - bw) / 2
                val by = px.h - bottomChromeH() - 18
                px.frame(bx, by, bw, 15, Cart.INK, Cart.GOLD)
                val maxC = ((bw - 28) / CartFont.ADVANCE).coerceAtLeast(12)
                val drawTxt = if (txt.length > maxC) txt.take(maxC - 1) + "…" else txt
                px.text(drawTxt, bx + 6, by + 4, Cart.GOLD)
                val cx = bx + bw - 18
                px.rect(cx, by + 2, 15, 11, Cart.ERROR)
                px.textCenter("×", cx + 8, by + 4, Cart.WHITE)
                vp.hits.add(TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_CANCEL_PATCH), TargetId.KIND_HEADER, cx - 2, by, 20, 16)
            }
        }

        // Draw thumb-friendly bottom Touch Action Bar right above Footer (phone / touch-only UX)
        if (session.showTouchBar() && session.menuKind == MenuKind.NONE) {
            if (session.touchPanMode && vp.mode == ViewportMode.RACK) {
                // Crisp cyan inner rack frame so safe PAN mode is unmistakable at a glance!
                val rh = px.h - Cart.HEADER - bottomChromeH()
                px.rect(0, Cart.HEADER, px.w, 2, Cart.lane(6))
                px.rect(0, Cart.HEADER + rh - 2, px.w, 2, Cart.lane(6))
                px.rect(0, Cart.HEADER, 2, rh, Cart.lane(6))
                px.rect(px.w - 2, Cart.HEADER, 2, rh, Cart.lane(6))
            }
            drawTouchBar(px, vp)
        }

        // Re-establish a visible cursor after scrolling, selecting a new deck or loading a patch.
        if (session.gamepadConnected && session.menuKind == MenuKind.NONE &&
            session.activeDisplay == displayIndex && !session.heldAdjust && session.heldKeyModId < 0) {
            vp.focusTargetId = vp.hits.restoreFocus(vp.focusTargetId)
        }

        // Draw Cartridge modal menu overlay on the active display if open
        if (session.menuKind != MenuKind.NONE && session.activeDisplay == displayIndex) {
            drawMenuOverlay(px, vp)
        }

        // Smart-docked 2× Magnified Knob Loupe HUD (docks opposite finger so thumb never hides dial value!)
        val loupeDrawn = if (session.showKnobLoupe() && session.menuKind == MenuKind.NONE) {
            drawKnobLoupe(px, vp, displayIndex)
        } else false

        // Draw floating thumb-offset value / jack-snap / module-drag pill above finger on touch drag
        if (!loupeDrawn && session.touchPillDisplay == displayIndex && session.touchPillText.isNotEmpty() && session.menuKind == MenuKind.NONE) {
            val txt = session.touchPillText
            val pw = px.textWidth(txt) + 10
            val ph = 13
            val px0 = (session.touchPillX - pw / 2).coerceIn(4, (px.w - pw - 4).coerceAtLeast(4))
            val py0 = session.touchPillY.coerceIn(Cart.HEADER + 2, px.h - bottomChromeH() - ph - 2)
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
        val title = when (vp.mode) {
            ViewportMode.DESK -> "MIXING DESK · ${session.doc.name}"
            ViewportMode.PERFORM -> "MACR · ${session.doc.name}"
            else -> case?.name ?: "PATCHCART"
        }

        var rx = px.w - 5
        val cpuPct = session.telemetry.cpuLoadPct.roundToInt().coerceIn(0, 99)
        val cpuTxt = "$cpuPct%"
        px.textRight(cpuTxt, rx, 6, Cart.lane(0))
        // Fixed 3-char ("99%") slot width so jumping between 1-digit and 2-digit CPU% NEVER jitters the header!
        rx -= px.textWidth("99%") + 7

        var activeBus = 0
        for (i in 0 until 6) if (abs(session.telemetry.busPeak[i]) > 0.05f) activeBus++
        val busTxt = "B:$activeBus"
        if (px.w >= 360) {
            px.textRight(busTxt, rx, 6, if (activeBus > 0) Cart.lane(6) else Cart.FOG)
            rx -= px.textWidth("B:6") + 7
        }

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

        val compactTouchHeader = session.showTouchBar() && px.w < 480
        val menu = if (session.activeDisplay == vp.displayIndex) session.menuKind else MenuKind.NONE
        hdrChip("?", TargetId.HDR_HELP, menu == MenuKind.HELP, Cart.GOLD)
        if (!compactTouchHeader) hdrChip("CONF", TargetId.HDR_INFO, menu == MenuKind.INFO, Cart.lane(6))
        hdrChip("Z${px.k}×", TargetId.HDR_ZOOM, vp.zoomOutSteps > 0, Cart.GOLD)
        if (!compactTouchHeader && px.w >= 420 && vp.mode == ViewportMode.RACK) {
            hdrChip("ORGN", TargetId.HDR_ORGANIZE, false, Cart.lane(4))
        }
        hdrChip("LCK", TargetId.HDR_LOCK, session.rackLocked, Cart.GOLD)
        hdrChip("MUTE", TargetId.HDR_MUTE, session.masterMuted, Cart.ERROR)
        if (!compactTouchHeader) {
            hdrChip("DESK", TargetId.HDR_DESK, vp.mode == ViewportMode.DESK, Cart.GOLD)
            hdrChip("MACR", TargetId.HDR_PERF, vp.mode == ViewportMode.PERFORM, Cart.lane(2))
            hdrChip("EDIT", TargetId.HDR_EDIT, menu == MenuKind.MODULE_EDIT || menu == MenuKind.PICK_MODULE_TO_EDIT, Cart.lane(3))
            hdrChip("PATCH", TargetId.HDR_PATCH, menu == MenuKind.PATCHES, Cart.lane(1))
            hdrChip("+MOD", TargetId.HDR_ADD, menu == MenuKind.ADD_MODULE, Cart.lane(0))
        }

        // Single-display skiff tabs if not dual display
        if (!session.dualDisplayActive && session.doc.cases.size > 1) {
            for (ci in session.doc.cases.lastIndex downTo 0) {
                val lbl = "S${ci + 1}"
                val tw = px.textWidth(lbl) + 6
                if (rx - tw < 64) break
                rx -= tw
                val on = vp.caseIndex == ci
                if (on) px.rect(rx, 3, tw, 12, Cart.SLATE)
                px.text(lbl, rx + 3, 6, if (on) Cart.GOLD else Cart.FOG)
                val tid = TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_TAB_BASE + ci)
                if (isFocused(vp, tid)) px.corners(rx - 1, 2, tw + 2, 14, Cart.GOLD)
                vp.hits.add(tid, TargetId.KIND_HEADER, rx, 0, tw, Cart.HEADER)
                rx -= 3
            }
        }
        // Draw title cleanly truncated to the remaining left-side header space so it never collides with chips!
        val maxChars = (rx - 10) / CartFont.ADVANCE
        if (maxChars < 4) return
        val drawTitle = if (title.length > maxChars) title.take((maxChars - 1).coerceAtLeast(1)) + "…" else title
        px.text(drawTitle, 6, 6, Cart.BONE)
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
        val areaH = px.h - Cart.HEADER - bottomChromeH() - 8
        val pad = 6
        val innerW = px.w - pad * 2

        // Top Strip: Macro Switchboard title + Master MUTE kill button + compact Master Scope + Stereo VU
        val stripH = 26
        px.frame(pad, top, innerW, stripH, Cart.DUSK, Cart.SLATE)
        drawBtn(px, vp, TargetId.MOD_SCENE, 0, pad+4, top+4, 46, 18,
            if (session.sceneDeck) "PADS" else "SCENES", session.sceneDeck, Cart.GOLD)
        if (session.sceneDeck) {
            drawBtn(px, vp, TargetId.MOD_SCENE, 9, pad+52, top+4, 54, 18, "${session.doc.fadeMs}MS", false, Cart.lane(2))
            val bpm = session.doc.barBpm
            drawBtn(px, vp, TargetId.MOD_SCENE, 10, pad+108, top+4, 54, 18,
                when {
                    session.doc.midiQuantize -> "MIDI"
                    bpm == 0 -> "NOW"
                    else -> "$bpm BPM"
                }, bpm > 0 || session.doc.midiQuantize, Cart.lane(3))
            drawBtn(px, vp, TargetId.MOD_SCENE, 11, pad+164, top+4, 36, 18, "RST", false, Cart.GOLD)
        } else {
            px.text("LIVE", pad + 56, top + 9, Cart.GOLD)
        }

        // Direct kill-all-sound button inside MACR deck (also bound to L3!)
        val muteW = 46
        val muteX = pad + innerW - muteW - 56
        val muteTid = TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_DECK_MUTE)
        val muteFoc = isFocused(vp, muteTid)
        px.button(muteX, top + 5, muteW, 16, if (session.masterMuted) "MUTED" else "MUTE", session.masterMuted, Cart.ERROR, muteFoc, false)
        vp.hits.add(muteTid, TargetId.KIND_HEADER, muteX, top + 4, muteW, 18)

        val scopeW = (innerW / 4).coerceIn(58, 120)
        val sx = muteX - scopeW - 6
        if (sx > pad + (if (session.sceneDeck) 204 else 90)) {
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
        if (session.midiLabel.contains("OUT")) {
            drawBtn(px, vp, TargetId.MOD_SCENE, 20, muteX + muteW + 4, top + 5,
                46, 16, "PANIC", false, Cart.ERROR)
        } else {
            val vux = pad + innerW - 50
            val litL = (session.telemetry.masterPeakL * 9f).roundToInt().coerceIn(0, 8)
            val litR = (session.telemetry.masterPeakR * 9f).roundToInt().coerceIn(0, 8)
            for (i in 0 until 8) {
                val col = if (i >= 6) Cart.ERROR else if (i >= 4) Cart.GOLD else Cart.lane(0)
                px.rect(vux + i * 5, top + 6, 4, 5, if (i < litL) col else Cart.DEEP)
                px.rect(vux + i * 5, top + 14, 4, 5, if (i < litR) col else Cart.DEEP)
            }
        }

        // Section 1: 8 Tactile Switchboard Pads (2 rows x 4 cols)
        val padsTop = top + stripH + 6
        val padsH = ((areaH - stripH - 12) * 0.44f).roundToInt().coerceIn(66, 98)
        val gap = 4
        val colW = (innerW - gap * 3) / 4
        val rowH = (padsH - gap) / 2

        if (session.sceneDeck) {
            val h = (padsH - 6) / 3
            fun rowButton(row: Int, col: Int, count: Int, sub: Int, label: String, lit: Boolean) {
                val w = innerW / count
                drawBtn(px, vp, TargetId.MOD_SCENE, sub, pad + col * w, padsTop + row * (h+2),
                    w-2, h, label, lit, if (row == 1) Cart.GOLD else Cart.lane(col % 6))
            }
            for (i in 0..3) {
                val slot = session.sceneBank*4+i
                val saved = slot in session.doc.scenes
                val action = when {
                    !saved -> "EMPTY"
                    session.activeScene == slot && session.sceneQueued -> "WAIT S${slot+1}"
                    else -> "PLAY S${slot+1}"
                }
                rowButton(0, i, 4, i+1, action, session.activeScene == slot)
                rowButton(1, i, 4, i+5, if (saved) "SAVE S${slot+1}" else "STORE S${slot+1}", false)
            }
            val mask = session.doc.sceneMask
            rowButton(2, 7, 8, 19, if (session.sceneBank == 0) "1-4" else "5-8",true)
            for (i in 0..6) rowButton(2, i, 8, i+12, if (i == 6) "DESK" else "M${i+1}", mask and (1 shl i) != 0)
        } else {
            val pads = session.collectPerfPads()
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
        }

        // Section 2: 6 Bindable Macro Dials (6 cols x 1 row)
        val macTop = padsTop + padsH + 6
        val macH = (top + areaH - macTop).coerceAtLeast(68)
        px.frame(pad, macTop, innerW, macH, Cart.DUSK, Cart.SLATE)
        val slotW = (innerW - 8) / 6
        val dialR = minOf(slotW / 2 - 8, (macH - 48) / 2).coerceIn(8, 13)
        val dialCy = macTop + 8 + dialR
        val btnY = macTop + macH - 16
        val trackTop = dialCy + dialR + 36
        val trackBottom = btnY - 26
        vp.macroTrackTop = trackTop
        vp.macroTrackHeight = if (trackBottom - trackTop >= 52) trackBottom - trackTop else 0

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
            px.textCenter(cntTxt.take((slotW - 4) / 6), cx, dialCy + dialR + 14, if (mk.bindings.isEmpty()) Cart.FOG else accent)
            if (vp.macroTrackHeight > 0) {
                val thumb = trackBottom - (mk.value * vp.macroTrackHeight).roundToInt()
                val half = (slotW / 2 - 6).coerceIn(10, 20)
                px.frame(cx-half, trackTop-7, half*2+1, vp.macroTrackHeight+15, Cart.NIGHT, Cart.SLATE)
                for (step in 0..10) {
                    val y = trackTop + step * vp.macroTrackHeight / 10
                    val reach = if (step % 5 == 0) half-3 else half/2
                    px.rect(cx-reach, y, reach*2+1, 1, Cart.BAND)
                }
                px.rect(cx-2, trackTop, 5, vp.macroTrackHeight, Cart.INK)
                px.rect(cx-1, thumb, 3, trackBottom-thumb+1, accent)
                px.frame(cx-half+2, thumb-5, half*2-3, 11, accent, if (foc) Cart.GOLD else Cart.INK)
                px.rect(cx-half+5, thumb, half*2-9, 1, Cart.INK)
                px.textCenter("${(mk.value*100).roundToInt()}%", cx, trackBottom+12, Cart.BONE)
                vp.hits.add(tid, TargetId.KIND_DIAL, cx-slotW/2+1, macTop+1, slotW-2, btnY-macTop-3, cx, dialCy)
            } else {
                vp.hits.add(tid, TargetId.KIND_DIAL, cx - dialR - 6, dialCy - dialR - 6,
                    (dialR + 6) * 2 + 1, (dialR + 6) * 2 + 16, cx, dialCy)
            }

            if (session.sceneDeck) {
                drawBtn(px,vp,TargetId.MOD_MACRO_BIND,30+i,cx-slotW/2+2,btnY,slotW-4,12,session.midiBinding(i),session.learnCC==i,Cart.GOLD)
            } else if (mk.bindings.isNotEmpty() && slotW >= 62) {
                val inv = mk.bindings.first().min > mk.bindings.first().max
                val bw = (slotW - 12) / 3
                drawBtn(px, vp, TargetId.MOD_MACRO_BIND, i, cx - bw - bw / 2 - 2, btnY, bw, 12, "BND", session.macroLearnIdx == i, Cart.GOLD)
                drawBtn(px, vp, TargetId.MOD_MACRO_BIND, 20 + i, cx - bw / 2, btnY, bw, 12, "INV", inv, Cart.lane(2))
                drawBtn(px, vp, TargetId.MOD_MACRO_BIND, 10 + i, cx + bw / 2 + 2, btnY, bw, 12, "CLR", false, Cart.ERROR)
            } else if (mk.bindings.isNotEmpty() && slotW >= 54) {
                val bw = (slotW - 10) / 2
                drawBtn(px, vp, TargetId.MOD_MACRO_BIND, i, cx - bw - 1, btnY, bw, 12, "BND", session.macroLearnIdx == i, Cart.GOLD)
                drawBtn(px, vp, TargetId.MOD_MACRO_BIND, 10 + i, cx + 1, btnY, bw, 12, "CLR", false, Cart.ERROR)
            } else {
                val bw = (slotW - 8).coerceAtMost(44)
                drawBtn(px, vp, TargetId.MOD_MACRO_BIND, i, cx - bw / 2, btnY, bw, 12, "BIND", session.macroLearnIdx == i, Cart.GOLD)
            }
        }
    }

    /**
     * Smart-docked 2× Magnified Knob Loupe HUD:
     * Renders a crisp enlarged dial + musical readout + live CV mod rim + FINE precision bar in the
     * opposite top corner from your finger/knob so your thumb never obscures the value you're dialing!
     */
    private fun drawKnobLoupe(px: Px, vp: RackViewport, displayIndex: Int): Boolean {
        val target = when {
            session.dragDialTarget > 0 && session.dragDisplay == displayIndex -> session.dragDialTarget
            session.heldAdjust && session.activeDisplay == displayIndex &&
                vp.focusTargetId > 0 && TargetId.kind(vp.focusTargetId) == TargetId.KIND_DIAL -> vp.focusTargetId
            else -> return false
        }
        val modId = TargetId.modId(target)
        val sub = TargetId.subIdx(target)

        val title: String
        val valTxt: String
        val value: Float
        val accent: Int
        var modDelta = 0f

        when {
            modId == TargetId.MOD_MACRO_DIAL -> {
                val mk = session.doc.macros.getOrNull(sub) ?: return false
                title = "MACRO · ${mk.name.take(7)}"
                value = mk.value.coerceIn(0f, 1f)
                valTxt = "${(value * 100f).roundToInt()}%"
                accent = Cart.lane(sub % 8)
            }
            modId == TargetId.MOD_DESK_DIAL -> {
                value = session.getDeskDialValue(sub).coerceIn(0f, 1f)
                val full = session.formatDeskDial(sub, value)
                val parts = full.split(" ", limit = 2)
                title = "DESK · ${parts.getOrNull(0)?.take(7) ?: "CH"}"
                valTxt = parts.getOrNull(1) ?: full
                accent = Cart.GOLD
            }
            sub >= CvExpanderRegistry.CV_ATTEN_BASE -> {
                val m = session.doc.moduleById(modId) ?: return false
                val realP = sub - CvExpanderRegistry.CV_ATTEN_BASE
                val lbl = CvExpanderRegistry.slotLabel(m.kind, realP)
                value = session.doc.cvAtten(modId, realP).coerceIn(0f, 1f)
                val pct = ((value - 0.5f) * 200f).roundToInt()
                title = "${m.label} · $lbl CV"
                valTxt = if (pct > 0) "+$pct%" else "$pct%"
                accent = if (value >= 0.5f) Cart.lane(0) else Cart.lane(2)
            }
            else -> {
                val m = session.doc.moduleById(modId) ?: return false
                val pName = ParamFormat.paramControlName(m.kind, sub).take(7)
                value = session.doc.param(modId, sub).coerceIn(0f, 1f)
                title = "${m.label} · $pName"
                valTxt = ParamFormat.formatParam(m.kind, sub, value)
                accent = m.kind.accentColor()
                modDelta = session.liveCvExpanderModDelta(modId, sub) ?: 0f
            }
        }

        val lw = 144
        val lh = 56
        val ptrX = if (session.dragDialTarget > 0) session.dragPointerX else vp.hits.cxOf(target)
        val dockRight = ptrX < px.w / 2
        val lx = if (dockRight) (px.w - lw - 6).coerceAtLeast(4) else 6
        val ly = Cart.HEADER + 5

        // Crisp Cartridge HUD card
        px.frame(lx, ly, lw, lh, Cart.withAlpha(Cart.INK, 240), if (session.dialNotchLabel.isNotEmpty()) Cart.GOLD else accent)
        px.rect(lx + 2, ly + 2, lw - 4, 2, if (session.dialNotchLabel.isNotEmpty()) Cart.GOLD else accent)

        // Left: 2× magnified dial (radius = 16) + live CV mod dot
        val dcx = lx + 25
        val dcy = ly + 31
        val dr = 16
        px.dial(dcx, dcy, dr, value, accent, true, true, 0f)
        if (kotlin.math.abs(modDelta) > 0.005f) {
            val eff = (value + modDelta).coerceIn(0f, 1f)
            val rad = (135.0 + eff * 270.0) * PI / 180.0
            val reach = dr + 4
            val mx = dcx + (cos(rad) * reach).roundToInt()
            val my = dcy + (sin(rad) * reach).roundToInt()
            px.rect(mx - 1, my - 1, 3, 3, Cart.GOLD)
            px.rect(mx, my, 1, 1, Cart.WHITE)
        }

        // Right: title, bold musical value readout, NOTCH / FINE status & precision slide meter
        val tx = lx + 48
        val maxC = ((lw - 52) / CartFont.ADVANCE).coerceAtLeast(10)
        px.text(title.take(maxC), tx, ly + 8, accent)
        px.rect(tx, ly + 18, lw - 52, 13, Cart.NIGHT)
        px.text(valTxt.take(maxC), tx + 3, ly + 21, Cart.WHITE)

        val statusY = ly + 35
        when {
            session.dialNotchLabel.isNotEmpty() -> {
                px.rect(tx, statusY, lw - 52, 11, Cart.GOLD)
                px.text("● ${session.dialNotchLabel.take(maxC - 2)}", tx + 3, statusY + 2, Cart.ON_ACCENT)
            }
            session.dialFineActive -> {
                px.rect(tx, statusY, lw - 52, 11, Cart.lane(6))
                px.text("FINE 3.5×", tx + 4, statusY + 2, Cart.ON_ACCENT)
            }
            else -> {
                px.text("SLIDE ↔ FINE", tx, statusY, Cart.FOG)
                val barW = lw - 54
                px.rect(tx, statusY + 9, barW, 3, Cart.DEEP)
                val fillW = (session.dialSideFineRatio * barW).roundToInt().coerceIn(0, barW)
                if (fillW > 0) px.rect(tx, statusY + 9, fillW, 3, Cart.lane(6))
            }
        }
        return true
    }

    /** Thumb-friendly bottom Touch Action Bar (shown on touch-only devices without a gamepad, or when forced ON in CONF). */
    private fun drawTouchBar(px: Px, vp: RackViewport) {
        val y = px.h - Cart.FOOTER - TOUCH_BAR_H
        px.frame(0, y, px.w, TOUCH_BAR_H, Cart.DUSK, Cart.SLATE)
        val skfLbl = if (session.doc.cases.size > 1) "S${vp.caseIndex + 1}/${session.doc.cases.size}" else "SKF1"
        val pad = 3
        val gap = 2
        val count = 8
        val bw = ((px.w - pad * 2 - gap * (count - 1)) / count).coerceAtLeast(28)
        val patchLbl = if (bw < 34) "PTCH" else "PATCH"
        val items = arrayOf(
            Triple("PAN",    TargetId.HDR_PAN_MODE,   Cart.lane(6) to session.touchPanMode),
            Triple("+MOD",   TargetId.HDR_ADD,        Cart.lane(0) to (session.menuKind == MenuKind.ADD_MODULE)),
            Triple(patchLbl, TargetId.HDR_PATCH,      Cart.lane(1) to (session.menuKind == MenuKind.PATCHES)),
            Triple("EDIT",   TargetId.HDR_EDIT,       Cart.lane(3) to (session.menuKind == MenuKind.MODULE_EDIT)),
            Triple(skfLbl,   TargetId.HDR_NEXT_SKIFF, Cart.lane(6) to (vp.caseIndex > 0)),
            Triple("MACR",   TargetId.HDR_PERF,       Cart.lane(2) to (vp.mode == ViewportMode.PERFORM)),
            Triple("DESK",   TargetId.HDR_DESK,       Cart.GOLD    to (vp.mode == ViewportMode.DESK)),
            Triple("CONF",   TargetId.HDR_INFO,       Cart.lane(5) to (session.menuKind == MenuKind.INFO)),
        )
        val bh = TOUCH_BAR_H - 4
        for ((i, item) in items.withIndex()) {
            val (lbl, subIdx, style) = item
            val (accent, lit) = style
            val bx = pad + i * (bw + gap)
            val by = y + 2
            px.frame(bx, by, bw, bh, if (lit) accent else Cart.DEEP, if (lit) Cart.WHITE else accent)
            px.textCenter(lbl, bx + bw / 2, by + (bh - 7) / 2, if (lit) Cart.ON_ACCENT else Cart.BONE)
            val tid = TargetId.pack(TargetId.KIND_HEADER, 0, subIdx)
            if (isFocused(vp, tid) && !vp.hits.isHeader(tid)) px.corners(bx, by, bw, bh, Cart.GOLD)
            vp.hits.add(tid, TargetId.KIND_HEADER, bx, y, bw, TOUCH_BAR_H)
        }
    }

    private fun drawRackCase(px: Px, vp: RackViewport, case: RackCase, nowMs: Long) {
        val bottomH = bottomChromeH()
        val rowGap = if (session.showTouchBar()) ROW_GAP_TOUCH else ROW_GAP
        val topMargin = if (session.showTouchBar()) 6 else 2
        val areaTop = Cart.HEADER + topMargin
        val areaH = px.h - Cart.HEADER - bottomH - topMargin - 2
        val rowCount = case.rows.size.coerceAtLeast(1)

        // Compute total rack dimensions using STRICT fixed 3U row height!
        var maxRowW = 0
        for (row in case.rows) {
            var rw = 0
            for (i in row.moduleIds.indices) {
                val m = session.doc.moduleById(row.moduleIds[i]) ?: continue
                rw += m.displayWidthPx() + if (i > 0) MOD_GAP else 0
            }
            if (rw > maxRowW) maxRowW = rw
        }
        val totalH = rowCount * ROW_HEIGHT_3U + (rowCount - 1) * rowGap
        val maxScrollX = (maxRowW + 8 - px.w).coerceAtLeast(0)
        val maxScrollY = (totalH + 4 - areaH).coerceAtLeast(0)
        vp.maxScrollX = maxScrollX
        vp.maxScrollY = maxScrollY
        vp.scrollX = vp.scrollX.coerceIn(0, maxScrollX)
        vp.scrollY = vp.scrollY.coerceIn(0, maxScrollY)

        px.setClip(0, Cart.HEADER, px.w, px.h - Cart.HEADER - bottomH)

        val needOffscreenJacks = session.cableVisibility != CableVisibility.HIDE ||
            vp.pendingJackId > 0 ||
            session.dragCableFromTarget > 0

        for (rIdx in case.rows.indices) {
            val row = case.rows[rIdx]
            val ry = areaTop + rIdx * (ROW_HEIGHT_3U + rowGap) - vp.scrollY
            vp.rowTops += (rIdx to ry)
            val rowVisible = ry + ROW_HEIGHT_3U >= Cart.HEADER && ry <= px.h - bottomH
            if (!rowVisible && !needOffscreenJacks) continue

            if (rowVisible) {
                // Crisp Eurorack aluminum-slate mounting rails behind each 3U row (wider safe touch-pan handle in touch mode!)
                px.rect(0, ry, px.w, 2, Cart.BAR)
                px.rect(0, ry + ROW_HEIGHT_3U - 2, px.w, 2, Cart.BAR)
                if (session.showTouchBar() && rIdx > 0) {
                    val railY = ry - rowGap + 2
                    px.rect(0, railY, px.w, rowGap - 4, Cart.DEEP)
                    for (rx in 12 until px.w step 24) px.rect(rx, railY + (rowGap - 4) / 2, 4, 1, Cart.SLATE)
                }
            }

            var rw = 0
            for (i in row.moduleIds.indices) {
                val m = session.doc.moduleById(row.moduleIds[i]) ?: continue
                rw += m.displayWidthPx() + if (i > 0) MOD_GAP else 0
            }
            var x = if (rw + 8 <= px.w && maxScrollX == 0) {
                when (session.rackAlign) {
                    RackAlign.LEFT -> 4
                    RackAlign.CENTER -> (px.w - rw) / 2
                    RackAlign.RIGHT -> (px.w - rw - 4).coerceAtLeast(4)
                }
            } else {
                4 - vp.scrollX
            }

            for ((slotIdx, modId) in row.moduleIds.withIndex()) {
                val mod = session.doc.moduleById(modId) ?: continue
                val mw = mod.displayWidthPx()
                val modVisible = rowVisible && x + mw >= -20 && x <= px.w + 20
                val baseW = mod.baseWidthPx()
                val wingW = (mw - baseW).coerceAtLeast(0)
                if (mod.folded) {
                    if (modVisible) {
                        isLayoutOnly = false
                        drawFoldedModuleSpine(px, vp, mod, x, ry, mw, ROW_HEIGHT_3U, rIdx, slotIdx, nowMs)
                    } else if (needOffscreenJacks) {
                        isLayoutOnly = true
                        registerFoldedJackTerminals(vp, mod, x, ry, mw, ROW_HEIGHT_3U)
                        isLayoutOnly = false
                    }
                } else if (modVisible) {
                    isLayoutOnly = false
                    drawModuleShell(px, vp, mod.id, x, ry, baseW, ROW_HEIGHT_3U, mod.label, mod.kind.accentColor(), mod.kind.category == ModuleCategory.CV, rIdx, slotIdx, mw, nowMs)
                    ModulePainters.drawBody(this, px, vp, mod, x, ry, baseW, ROW_HEIGHT_3U, nowMs)
                    if (mod.expanded && wingW > 0) {
                        drawCvExpanderWing(px, vp, mod, x + baseW, ry, wingW, ROW_HEIGHT_3U, nowMs)
                    } else {
                        anchorCollapsedCvExpanderCables(px, vp, mod, x + baseW - 2, ry + 26)
                    }
                } else if (needOffscreenJacks) {
                    // Record off-screen jack positions (zero pixels, zero hitboxes) so cables spanning off-screen never vanish!
                    isLayoutOnly = true
                    px.setClip(0, 0, 0, 0)
                    ModulePainters.drawBody(this, px, vp, mod, x, ry, baseW, ROW_HEIGHT_3U, nowMs)
                    if (mod.expanded && wingW > 0) {
                        drawCvExpanderWing(px, vp, mod, x + baseW, ry, wingW, ROW_HEIGHT_3U, nowMs)
                    } else {
                        anchorCollapsedCvExpanderCables(px, vp, mod, x + baseW - 2, ry + 26)
                    }
                    isLayoutOnly = false
                    px.setClip(0, Cart.HEADER, px.w, px.h - Cart.HEADER - bottomH)
                }
                x += mw + MOD_GAP
            }
        }
        isLayoutOnly = false

        drawCables(px, vp, nowMs)

        // Glowing gold drop insertion bar + floating module ghost while dragging a module by its title bar!
        if (session.dragModId > 0 && session.dragDisplay == vp.displayIndex) {
            val gx = session.dragModDropGuideX
            val gy = session.dragModDropGuideY
            px.rect(gx - 1, gy, 3, ROW_HEIGHT_3U, Cart.GOLD)
            px.rect(gx - 4, gy, 9, 3, Cart.WHITE)
            px.rect(gx - 4, gy + ROW_HEIGHT_3U - 3, 9, 3, Cart.WHITE)
            val dm = session.doc.moduleById(session.dragModId)
            if (dm != null) {
                val gw = (px.textWidth(dm.label) + 18).coerceAtLeast(52)
                val ghostX = (session.dragPointerX - gw / 2).coerceIn(2, (px.w - gw - 2).coerceAtLeast(2))
                val ghostY = (session.dragPointerY - 9).coerceIn(Cart.HEADER + 2, px.h - bottomH - 20)
                px.frame(ghostX, ghostY, gw, 16, Cart.withAlpha(Cart.INK, 230), Cart.GOLD)
                px.rect(ghostX + 2, ghostY + 2, 3, 12, dm.kind.accentColor())
                px.textCenter(dm.label, ghostX + gw / 2 + 2, ghostY + 4, Cart.WHITE)
            }
        }

        // Subtle horizontal/vertical scrollbars when zoomed in on a wide or multi-row rack
        if (maxScrollX > 0) {
            val barW = ((px.w.toFloat() / (maxRowW + 8)) * (px.w - 16)).roundToInt().coerceAtLeast(24)
            val barX = 8 + ((vp.scrollX.toFloat() / maxScrollX) * (px.w - 16 - barW)).roundToInt()
            px.rect(barX, px.h - bottomH - 3, barW, 2, Cart.FOG)
        }
        if (maxScrollY > 0) {
            val trackH = areaH - 8
            val barH = ((areaH.toFloat() / totalH) * trackH).roundToInt().coerceAtLeast(20)
            val barY = areaTop + 4 + ((vp.scrollY.toFloat() / maxScrollY) * (trackH - barH)).roundToInt()
            px.rect(px.w - 3, barY, 2, barH, Cart.FOG)
        }

        px.resetClip()
    }

    private fun drawModuleShell(px: Px, vp: RackViewport, modId: Int, x: Int, y: Int, w: Int, h: Int, title: String, accent: Int, isCvStyle: Boolean, rowIdx: Int, slotIdx: Int, fullSpanW: Int, nowMs: Long) {
        val isDragged = session.dragModId == modId
        val isModFocused = session.menuKind == MenuKind.NONE &&
            session.activeDisplay == vp.displayIndex &&
            session.focusedModIdForViewport(vp) == modId
        val flash = if (isModFocused && session.focusedModId == modId) {
            (1f - (nowMs - session.focusedModFlashMs) / 360f).coerceIn(0f, 1f)
        } else 0f

        val fill = if (isCvStyle) Cart.BAND else Cart.NIGHT
        val baseEdge = if (isDragged) Cart.GOLD else if (isCvStyle) Cart.FOG else Cart.SLATE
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
        // Record faceplate rect outside HitMap for touch tap-to-focus & drag-to-reorder!
        vp.moduleRects += ModuleRect(modId, x, y, fullSpanW, h, rowIdx, slotIdx)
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

    /** Registers top/bottom cable terminal coordinates for a folded module so all cables remain visible & intact! */
    private fun registerFoldedJackTerminals(vp: RackViewport, mod: ModuleInstance, x: Int, y: Int, w: Int, h: Int) {
        val cx = x + w / 2
        val inY = y + 32
        val outY = y + h - 22
        val col = mod.kind.accentColor()
        for (p in 0 until mod.kind.numInputs) {
            val tid = TargetId.pack(TargetId.KIND_JACK_IN, mod.id, p)
            vp.jackX[tid] = cx; vp.jackY[tid] = inY; vp.jackColor[tid] = col
        }
        for (p in 0 until mod.kind.numOutputs) {
            val tid = TargetId.pack(TargetId.KIND_JACK_OUT, mod.id, p)
            vp.jackX[tid] = cx; vp.jackY[tid] = outY; vp.jackColor[tid] = col
        }
        // Keep any CV Expander cables anchored on folded spine too!
        for (cb in session.doc.cables) {
            if (cb.toModule == mod.id && cb.toPort >= CvExpanderRegistry.CV_PORT_BASE) {
                val tid = TargetId.pack(TargetId.KIND_JACK_IN, mod.id, cb.toPort)
                vp.jackX[tid] = cx; vp.jackY[tid] = inY; vp.jackColor[tid] = Cart.GOLD
            }
        }
    }

    /** Draws a sleek 28px Eurorack spine strip for a folded/collapsed module (tap/A unfolds, drag moves, right-click edits). */
    private fun drawFoldedModuleSpine(px: Px, vp: RackViewport, mod: ModuleInstance, x: Int, y: Int, w: Int, h: Int, rowIdx: Int, slotIdx: Int, nowMs: Long) {
        registerFoldedJackTerminals(vp, mod, x, y, w, h)
        val accent = mod.kind.accentColor()
        val isCvStyle = mod.kind.category == ModuleCategory.CV
        val tid = TargetId.pack(TargetId.KIND_HEADER, mod.id, TargetId.HDR_MOD_UNFOLD)
        val foc = isFocused(vp, tid) || (session.menuKind == MenuKind.NONE && session.activeDisplay == vp.displayIndex && session.focusedModIdForViewport(vp) == mod.id)
        val flash = if (foc && session.focusedModId == mod.id) (1f - (nowMs - session.focusedModFlashMs) / 360f).coerceIn(0f, 1f) else 0f

        val fill = if (isCvStyle) Cart.BAND else Cart.NIGHT
        val edge = if (foc) Cart.mix(Cart.GOLD, Cart.WHITE, flash * 0.85f) else Cart.SLATE
        px.frame(x, y, w, h, fill, edge)
        px.rect(x + 2, y + 2, w - 4, 2, accent)
        px.rect(x + 2, y + h - 4, w - 4, 2, accent)

        // Expand [+] badge at top
        px.rect(x + 4, y + 7, w - 8, 12, if (foc) Cart.GOLD else Cart.DEEP)
        px.textCenter("+", x + w / 2, y + 9, if (foc) Cart.ON_ACCENT else Cart.GOLD)

        // Cable count & top/bottom terminal dots
        val nIn = session.doc.cables.count { it.toModule == mod.id }
        val nOut = session.doc.cables.count { it.fromModule == mod.id }
        if (nIn > 0) {
            px.disc(x + w / 2, y + 32, 4, Cart.DEEP)
            px.disc(x + w / 2, y + 32, 2, accent)
        }
        if (nOut > 0) {
            px.disc(x + w / 2, y + h - 22, 4, Cart.DEEP)
            px.disc(x + w / 2, y + h - 22, 2, Cart.GOLD)
        }

        // Live signal activity LED
        var peak = 0f
        for (p in 0 until minOf(mod.kind.numOutputs, 8)) {
            val v = kotlin.math.abs(session.telemetry.outPeak(mod.id, p))
            if (v > peak) peak = v
        }
        val ledCol = if (peak > 0.25f) Cart.GOLD else Cart.DEEP
        px.rect(x + w / 2 - 2, y + 44, 4, 4, ledCol)

        // Stacked vertical module label down the spine
        val chars = mod.label.take(8)
        val startY = y + 58
        for (i in chars.indices) {
            px.textCenter(chars[i].toString(), x + w / 2, startY + i * 11, if (foc) Cart.GOLD else accent)
        }
        val totalCables = nIn + nOut
        if (totalCables > 0) {
            px.textCenter("${totalCables}C", x + w / 2, y + h - 38, Cart.FOG)
        }

        vp.moduleRects += ModuleRect(mod.id, x, y, w, h, rowIdx, slotIdx)
        if (isFocused(vp, tid)) px.cursor(x + 1, y + 1, w - 2, h - 2, false)
        vp.hits.add(tid, TargetId.KIND_HEADER, x, y, w, h)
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
        // Live CV modulation rim indicator dot (for BOTH built-in CV jacks & bolted-on CV Expander jacks!)
        val modDelta = session.liveKnobModDelta(modId, paramIdx)
        if (modDelta != null) {
            val eff = (v + modDelta).coerceIn(0f, 1f)
            val rad = (135.0 + eff * 270.0) * PI / 180.0
            val reach = r + 4
            val mx = cx + (cos(rad) * reach).roundToInt()
            val my = cy + (sin(rad) * reach).roundToInt()
            px.rect(mx - 1, my - 1, 3, 3, Cart.GOLD)
            px.rect(mx, my, 1, 1, Cart.WHITE)
        }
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
        val sig = when {
            isOut -> session.telemetry.outPeak(modId, portIdx)
            portIdx >= CvExpanderRegistry.CV_PORT_BASE -> {
                var sum = 0f
                for (cb in session.doc.cables) {
                    if (cb.toModule == modId && cb.toPort == portIdx) {
                        sum += session.telemetry.outPeak(cb.fromModule, cb.fromPort)
                    }
                }
                sum
            }
            else -> session.telemetry.inPeak(modId, portIdx)
        }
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

    // ---- Modal Cartridge Menus (+MOD / PATCHES / MODULE EDIT / GUIDE) ------

    private val previewVp = RackViewport(displayIndex = -1)

    /**
     * Renders [kind]'s authentic 1:1 Cartridge faceplate inside `[clipX, clipY, clipW, clipH]`
     * using a non-serialized scratch module so `+MOD` and `MODULE_GUIDE` share zero duplicated art
     * and measure exact live `(cx, cy)` positions of every knob, button, and jack!
     */
    private fun renderPreviewFaceplate(
        px: Px,
        kind: ModuleKind,
        fx: Int,
        fy: Int,
        clipX: Int,
        clipY: Int,
        clipW: Int,
        clipH: Int,
        wide: Boolean = false,
    ) {
        val useWide = wide && kind.supportsWideMode()
        val params = session.doc.defaultParamsFor(kind)
        if (useWide && kind == ModuleKind.SEQ_GRID8 && params.size > 19) params[19] = 2f
        val scratch = ModuleInstance(TargetId.MOD_PREVIEW_SCRATCH, kind, params, kind.title, wide = useWide)
        session.doc.previewModule = scratch
        previewVp.hits.clear()
        previewVp.moduleRects.clear()
        previewVp.jackX.clear()
        previewVp.jackY.clear()
        previewVp.jackColor.clear()
        px.setClip(clipX, clipY, clipW, clipH)
        val mw = scratch.baseWidthPx()
        val isCv = kind.category == ModuleCategory.CV
        val accent = kind.accentColor()
        px.frame(fx, fy, mw, ROW_HEIGHT_3U, if (isCv) Cart.BAND else Cart.NIGHT, Cart.SLATE)
        px.rect(fx + 3, fy + 3, 2, 2, Cart.FOG)
        px.rect(fx + mw - 5, fy + 3, 2, 2, Cart.FOG)
        px.rect(fx + 3, fy + ROW_HEIGHT_3U - 5, 2, 2, Cart.FOG)
        px.rect(fx + mw - 5, fy + ROW_HEIGHT_3U - 5, 2, 2, Cart.FOG)
        px.rect(fx + 7, fy + 2, mw - 14, 11, if (isCv) Cart.DUSK else Cart.BAR)
        px.rect(fx + 7, fy + 12, mw - 14, 1, accent)
        px.textCenter(kind.title, fx + mw / 2, fy + 4, accent)
        isLayoutOnly = false
        ModulePainters.drawBody(this, px, previewVp, scratch, fx, fy, mw, ROW_HEIGHT_3U, 0L)
        px.resetClip()
        session.doc.previewModule = null
    }

    private fun drawMenuOverlay(px: Px, vp: RackViewport) {
        // Dim backdrop
        px.rect(0, Cart.HEADER, px.w, px.h - Cart.HEADER - Cart.FOOTER, Cart.withAlpha(Cart.INK, 196))

        val wantWide = session.menuKind == MenuKind.ADD_MODULE || session.menuKind == MenuKind.MODULE_GUIDE
        val wideGuideBoost = session.menuKind == MenuKind.MODULE_GUIDE && session.guideWide && session.guideKind.supportsWideMode()
        val mw = if (wideGuideBoost) (px.w - 12).coerceIn(260, 680) else if (wantWide) (px.w - 16).coerceIn(250, 580) else (px.w - 32).coerceIn(248, 360)
        val mh = if (wantWide) (px.h - Cart.HEADER - Cart.FOOTER - 10).coerceIn(170, 286) else (px.h - Cart.HEADER - Cart.FOOTER - 16).coerceIn(168, 244)
        val mx = (px.w - mw) / 2
        val my = Cart.HEADER + (px.h - Cart.HEADER - Cart.FOOTER - mh) / 2

        // Replace the touch layer only. A quick B + direction still needs the underlying rack.
        vp.hits.beginMenu()
        px.frame(mx, my, mw, mh, Cart.DUSK, Cart.GOLD)

        val title = when (session.menuKind) {
            MenuKind.ADD_MODULE -> if (session.replaceTargetModId > 0) {
                "REPLACE ${session.doc.moduleById(session.replaceTargetModId)?.label ?: "MOD"} WITH:"
            } else {
                "ADD MODULE TO RACK"
            }
            MenuKind.PATCHES -> "PATCHES · PRESETS & SYSTEMS"
            MenuKind.WELCOME -> "WELCOME TO PATCHCART"
            MenuKind.MODULE_EDIT -> "EDIT MODULE: ${session.doc.moduleById(session.menuTargetModId)?.label ?: ""}"
            MenuKind.MODULE_GUIDE -> "GUIDE: ${session.guideKind.title} · ${session.guideKind.fullName}"
            MenuKind.HELP -> if (session.gamepadConnected) "CONTROLS & KEYBINDS (L2+R2)" else "TOUCH GESTURES (3-FINGER HOLD)"
            MenuKind.INFO -> if (session.library) "TAKE LIBRARY" else "CONFIG & AUDIO ENGINE"
            MenuKind.VALUE_PICKER -> session.pickerTitle
            MenuKind.MODULE_JUMP -> "JUMP TO MODULE (L2+↓)"
            MenuKind.PICK_MODULE_TO_EDIT -> "CHOOSE A MODULE TO EDIT"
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
        if (session.library && session.menuKind == MenuKind.INFO) {
            val n = session.diagnostics.wavTakes.size
            val pos = if (n > 0) session.takeIndex+1 else 0
            val titleText = if (n == 0) "RECORD VIA DESK OR REC·1" else session.takeTitle
            px.text("$pos/$n  ${if (session.starred) "*" else ""}${titleText.take((mw-80)/6)}", mx+8, y, Cart.BONE)
            y += 11
            val info = session.takeInfo
            val waveH = (mh - 134).coerceIn(18, 78)
            val waveW = mw - 16
            px.rect(mx+8, y, waveW, waveH, Cart.INK)
            for (i in 0 until 80) {
                val x = mx+8+i*waveW/80
                val h = (info[2+i]*waveH).toInt().coerceIn(1,waveH)
                val color = if (100*i/80 in session.trimIn until session.trimOut) Cart.lane(0) else Cart.SLATE
                px.rect(x,y+(waveH-h)/2,(waveW/80-1).coerceAtLeast(1),h,color)
            }
            if (info[0] == 2f) {
                val playX = mx + 8 + (info[82].coerceIn(0f, 1f) * (waveW-1)).roundToInt()
                px.rect(playX, y, 1, waveH, Cart.WHITE)
            }
            y += waveH + 3
            val secs = (info[1]*10).roundToInt()/10f
            val state = when (info[0].toInt()) { 2 -> "PLAY"; 4 -> "TRIM"; -1 -> "ERROR"; else -> "" }
            px.text("${secs}S  IN ${session.trimIn}%  OUT ${session.trimOut}%  $state",mx+8,y,Cart.GOLD)
            drawBtn(px,vp,TargetId.MOD_MENU_ITEM,16,mx+mw-91,y-3,52,12,"SAMPLE",session.menuCursor==16,Cart.GOLD)
            drawBtn(px,vp,TargetId.MOD_MENU_ITEM,17,mx+mw-36,y-3,28,12,"IR",session.menuCursor==17,Cart.GOLD)
            y += 11
            val h = (my+mh-y-3)/4
            val w = (mw-12)/4
            for ((i,label) in session.takeActions.withIndex()) {
                val x = mx+6+i%4*w
                val by = y+i/4*h
                px.button(x,by,w-2,h-2,label,false,Cart.lane(i/4),i==session.menuCursor,false)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN,TargetId.MOD_MENU_ITEM,i),TargetId.KIND_BTN,x,by,w-2,h-2)
            }
            return
        }
        if (session.menuKind == MenuKind.ADD_MODULE) {
            val isReplace = session.replaceTargetModId > 0
            val splitPane = mw >= 380
            val listX = mx + 6
            val listW = if (splitPane) (mw * 46) / 100 else mw - 12

            if (!isReplace) {
                // Destination Skiff -> Row picker strip (tappable pills; X = Skiff, Y = Row on controller)
                val dstCaseIdx = session.addTargetCaseIndex.coerceIn(0, session.doc.cases.lastIndex.coerceAtLeast(0))
                val dstCase = session.doc.cases.getOrNull(dstCaseIdx)
                val rowTotal = dstCase?.rows?.size ?: 1
                val dstRowIdx = session.addTargetRowIndex.coerceIn(0, rowTotal)
                val caseLbl = "S${dstCaseIdx + 1}:${(dstCase?.name ?: "SKIFF").substringAfter("· ").take(10)} ▾"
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
                val on = session.menuSearchQuery.isBlank() && ci == session.menuCategory
                px.rect(tx, y, tw, 12, if (on) Cart.GOLD else Cart.DEEP)
                px.text(cat.label, tx + 3, y + 3, if (on) Cart.ON_ACCENT else Cart.BONE)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_CAT, ci), TargetId.KIND_BTN, tx, y, tw, 13)
                tx += tw + 2
            }
            y += 14

            // Quick Search & Cross-Category Tag Filter bar (type on keyboard, tap FIND on phone, tap tags, OR L1/R1 on controller!)
            var sx = mx + 6
            val qTxt = if (session.menuSearchQuery.isBlank()) {
                when {
                    session.gamepadConnected -> "L1/R1 TAG:"
                    session.onRequestTextInput != null -> "FIND: TAP…"
                    else -> "FIND: TYPE…"
                }
            } else {
                "FIND: ${session.menuSearchQuery}_"
            }
            val qw = (px.textWidth(qTxt) + 8).coerceIn(66, 126)
            px.frame(sx, y, qw, 12, Cart.INK, if (session.menuSearchQuery.isNotBlank()) Cart.GOLD else Cart.SLATE)
            px.text(qTxt, sx + 4, y + 2, if (session.menuSearchQuery.isNotBlank()) Cart.GOLD else Cart.FOG)
            vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_SEARCH_BOX, 0), TargetId.KIND_BTN, sx, y, qw, 13)
            sx += qw + 4
            for ((ti, tag) in RackSession.SEARCH_TAGS.withIndex()) {
                val lbl = if (tag.isEmpty()) "ALL" else tag
                val tw = px.textWidth(lbl) + 6
                if (sx + tw > mx + mw - 6) break
                val active = (tag.isEmpty() && session.menuSearchQuery.isBlank()) ||
                    (tag.isNotEmpty() && session.menuSearchQuery.equals(tag, ignoreCase = true))
                px.rect(sx, y, tw, 12, if (active) Cart.lane(6) else Cart.DEEP)
                px.text(lbl, sx + 3, y + 2, if (active) Cart.ON_ACCENT else Cart.FOG)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_SEARCH_TAG, ti), TargetId.KIND_BTN, sx, y, tw, 12)
                sx += tw + 2
            }
            y += 15

            val mods = session.modulesInMenuCategory()
            val items = mutableListOf<Triple<String, String, Int>>()
            for (k in mods) items += Triple(k.title, k.fullName, k.accentColor())
            if (!isReplace) {
                items += Triple("+ BUS·6", "Add 6-Ch Bus Link (Banks A-D)", Cart.lane(6))
                items += Triple("+ ROW", "Add another 3U row to skiff", Cart.lane(6))
                items += Triple("+ SKIFF", "Create new Rack Case / Skiff", Cart.GOLD)
            }

            val selKind = mods.getOrNull(session.menuCursor)
            val bodyTopY = y

            // On narrow screens, draw a crisp 2-line blurb + [? GUIDE] strip above the list
            if (!splitPane && selKind != null) {
                val g = ModuleGuides.guideFor(selKind)
                val lines = ModuleGuides.wrapText(g.summary, ((mw - 68) / CartFont.ADVANCE).coerceAtLeast(16)).take(2)
                px.frame(mx + 6, y, mw - 12, 24, Cart.INK, Cart.SLATE)
                for ((li, ln) in lines.withIndex()) px.text(ln, mx + 10, y + 3 + li * 9, Cart.BONE)
                val gx = mx + mw - 54
                px.rect(gx, y + 5, 44, 14, Cart.DEEP)
                px.rect(gx, y + 18, 44, 1, Cart.GOLD)
                px.textCenter("? GUIDE", gx + 22, y + 8, Cart.GOLD)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_GUIDE_OPEN, session.menuCursor), TargetId.KIND_BTN, gx, y + 3, 46, 18)
                y += 27
            }

            val rowStep = if (session.showTouchBar()) 18 else 16
            val rowH = rowStep - 2
            val listAreaH = (my + mh - 6 - y).coerceAtLeast(rowStep * 3)
            val visible = (listAreaH / rowStep).coerceAtLeast(3)
            val start = menuListStart(items.size, visible, rowStep)
            val hasScroll = items.size > visible
            val itemW = if (hasScroll) listW - 5 else listW
            val maxNameChars = ((itemW - 58) / CartFont.ADVANCE).coerceAtLeast(8)
            var ly = y
            for (idx in start until minOf(items.size, start + visible)) {
                val item = items[idx]
                val sel = idx == session.menuCursor
                px.rect(listX, ly, itemW, rowH, if (sel) Cart.SLATE else Cart.NIGHT)
                if (sel) px.corners(listX - 1, ly - 1, itemW + 2, rowH + 2, Cart.GOLD)
                px.text(item.first, listX + 5, ly + (rowH - 7) / 2, item.third)
                val descTxt = if (item.second.length > maxNameChars) item.second.take(maxNameChars - 1) + "…" else item.second
                px.text(descTxt, listX + 52, ly + (rowH - 7) / 2, if (sel) Cart.WHITE else Cart.BONE)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, idx), TargetId.KIND_BTN, listX, ly, itemW, rowH)
                ly += rowStep
            }
            drawMenuScrollbar(px, listX + listW - 3, y, visible * rowStep - 2, items.size, visible, start)

            // Right-hand live preview + blurb + Blueprint card on wide screens!
            if (splitPane) {
                val rx = listX + listW + 6
                val rw = mx + mw - 6 - rx
                val rh = my + mh - 6 - bodyTopY
                px.frame(rx, bodyTopY, rw, rh, Cart.INK, Cart.SLATE)
                if (selKind != null) {
                    val g = ModuleGuides.guideFor(selKind)
                    px.rect(rx + 2, bodyTopY + 2, rw - 4, 13, Cart.BAR)
                    px.text(selKind.title, rx + 6, bodyTopY + 5, selKind.accentColor())
                    px.textRight("${selKind.numInputs} IN · ${selKind.numOutputs} OUT", rx + rw - 6, bodyTopY + 5, Cart.FOG)

                    val showArt = rw >= 210 && rh >= 140
                    val textX = rx + 6
                    val artW = if (showArt) selKind.widthPx.coerceAtMost(rw / 2) else 0
                    val textW = if (showArt) (rw - artW - 14).coerceAtLeast(84) else rw - 12
                    val maxC = (textW / CartFont.ADVANCE).coerceAtLeast(12)

                    var ty = bodyTopY + 19
                    px.text(selKind.fullName.take(maxC), textX, ty, Cart.GOLD); ty += 11
                    for (ln in ModuleGuides.wrapText(g.summary, maxC).take(5)) {
                        if (ty + 9 > bodyTopY + rh - 24) break
                        px.text(ln, textX, ty, Cart.BONE); ty += 9
                    }
                    ty += 3
                    if (ty + 18 <= bodyTopY + rh - 22) {
                        px.text("PATCH TIP:", textX, ty, Cart.lane(0)); ty += 9
                        for (ln in ModuleGuides.wrapText(g.patchTip, maxC).take(4)) {
                            if (ty + 9 > bodyTopY + rh - 22) break
                            px.text(ln, textX, ty, Cart.FOG); ty += 9
                        }
                    }

                    // Live 1:1 authentic faceplate preview on the right half of the card!
                    if (showArt) {
                        val ax = rx + rw - artW - 4
                        val ay = bodyTopY + 18
                        val ah = (rh - 42).coerceAtLeast(60)
                        px.frame(ax - 1, ay - 1, artW + 2, ah + 2, Cart.DEEP, Cart.BAND)
                        val offsetX = ax + ((artW - selKind.widthPx) / 2).coerceAtMost(0)
                        renderPreviewFaceplate(px, selKind, offsetX, ay, ax, ay, artW, ah)
                    }

                    // Action buttons at bottom of preview card: [? BLUEPRINT] + [+ ADD / ⇄ REPLACE]
                    val by = bodyTopY + rh - 18
                    val bw = (rw - 16) / 2
                    px.frame(rx + 5, by, bw, 14, Cart.DEEP, Cart.lane(6))
                    val bpLbl = if (session.gamepadConnected) "[R3] BLUEPRINT" else "? BLUEPRINT"
                    px.textCenter(bpLbl, rx + 5 + bw / 2, by + 3, Cart.lane(6))
                    vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_GUIDE_OPEN, session.menuCursor), TargetId.KIND_BTN, rx + 5, by, bw, 14)

                    val actLbl = if (isReplace) "⇄ REPLACE" else "+ ADD MOD"
                    px.frame(rx + 10 + bw, by, bw, 14, Cart.GOLD, Cart.WHITE)
                    px.textCenter(actLbl, rx + 10 + bw + bw / 2, by + 3, Cart.ON_ACCENT)
                    vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, session.menuCursor), TargetId.KIND_BTN, rx + 10 + bw, by, bw, 14)
                } else {
                    val info = items.getOrNull(session.menuCursor)
                    if (info != null) {
                        px.text(info.first, rx + 8, bodyTopY + 10, info.third)
                        var ty = bodyTopY + 24
                        for (ln in ModuleGuides.wrapText(info.second, ((rw - 16) / CartFont.ADVANCE).coerceAtLeast(14))) {
                            px.text(ln, rx + 8, ty, Cart.BONE); ty += 10
                        }
                    }
                }
            }
        } else if (session.menuKind == MenuKind.MODULE_GUIDE) {
            drawModuleGuideModal(px, vp, mx, my, mw, mh, y)
        } else if (session.menuKind == MenuKind.WELCOME) {
            px.textCenter("${ModuleKind.entries.size} MODULES · PURE C++ DSP · ZERO CLOUD", mx + mw / 2, y + 2, Cart.lane(6))
            y += 14
            px.textCenter("HOW WOULD YOU LIKE TO START?", mx + mw / 2, y, Cart.BONE)
            y += 14
            val cards = arrayOf(
                Triple("▶ PLAY A LIVE PATCH", "LOAD STUDIO DESK JAM · INSTANT MUSIC", Cart.lane(0)),
                Triple("60s FIRST PATCH (5 STEPS)", "PATCH YOUR FIRST SYNTH & LOCK THE RACK", Cart.GOLD),
                Triple("START UNPATCHED", "CLEAN STUDIO STARTER SKIFF · ZERO CABLES", Cart.BONE),
            )
            val cardH = 34
            val cardGap = 6
            for (idx in cards.indices) {
                val (hdr, sub, col) = cards[idx]
                val sel = idx == session.menuCursor
                val rw = mw - 20
                px.frame(mx + 10, y, rw, cardH, if (sel) Cart.SLATE else Cart.NIGHT, if (sel) Cart.GOLD else Cart.SLATE)
                if (sel) px.corners(mx + 9, y - 1, rw + 2, cardH + 2, Cart.GOLD)
                val maxC = ((rw - 14) / CartFont.ADVANCE).coerceAtLeast(16)
                px.text(if (hdr.length > maxC) hdr.take(maxC - 1) + "…" else hdr, mx + 17, y + 7, if (sel) Cart.WHITE else col)
                px.text(if (sub.length > maxC) sub.take(maxC - 1) + "…" else sub, mx + 17, y + 19, Cart.FOG)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, idx), TargetId.KIND_BTN, mx + 10, y, rw, cardH)
                y += cardH + cardGap
            }
            px.textCenter("TIP: REPLAY THE 60s GUIDE ANYTIME IN CONF", mx + mw / 2, my + mh - 14, Cart.FOG)
        } else if (session.menuKind == MenuKind.PATCHES) {
            val tabNames = arrayOf(
                "PRESETS (${PatchDocument.FEATURED_PRESETS.size})",
                "SYSTEMS (${PatchDocument.PREBUILT_SYSTEMS.size})",
                "MY SAVES",
            )
            val tabW = (mw - 18) / 3
            var tx = mx + 6
            for (ti in tabNames.indices) {
                val on = ti == session.patchMenuTab.coerceIn(0, 2)
                px.rect(tx, y, tabW, 13, if (on) Cart.GOLD else Cart.DEEP)
                px.textCenter(tabNames[ti], tx + tabW / 2, y + 3, if (on) Cart.ON_ACCENT else Cart.BONE)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_PATCH_TAB, ti), TargetId.KIND_BTN, tx, y, tabW, 14)
                tx += tabW + 3
            }
            y += 16

            // Instant Patch Transfer toolbar (always visible on every PATCHES tab!)
            val transferBtns = PatchTool.entries.filter { it.available(session) }
            val narrowModal = mw < 310
            if (transferBtns.isNotEmpty()) {
                val n = transferBtns.size
                val gap = 3
                val bw = (mw - 12 - gap * (n - 1)) / n
                var bx = mx + 6
                for (tool in transferBtns) {
                    val lbl = if (narrowModal) tool.compact else tool.label
                    val col = when (tool) {
                        PatchTool.COPY -> Cart.lane(6)
                        PatchTool.JSON -> Cart.BONE
                        PatchTool.PASTE -> Cart.GOLD
                        PatchTool.SHARE -> Cart.lane(1)
                        PatchTool.FILE -> Cart.lane(4)
                    }
                    val focused = session.patchTool == tool
                    px.frame(bx, y, bw, 13, if (focused) Cart.GOLD else Cart.DEEP, if (focused) Cart.WHITE else col)
                    px.textCenter(lbl, bx + bw / 2, y + 3, if (focused) Cart.ON_ACCENT else col)
                    vp.hits.add(TargetId.pack(TargetId.KIND_BTN, tool.target, 0), TargetId.KIND_BTN, bx, y, bw, 14)
                    bx += bw + gap
                }
                y += 16
            }

            when (session.patchMenuTab.coerceIn(0, 2)) {
                0 -> {
                    val items = PatchDocument.FEATURED_PRESETS
                    val cardH = 26
                    val rowStep = cardH + 3
                    val visible = ((my + mh - 6 - y) / rowStep).coerceAtLeast(3)
                    val start = menuListStart(items.size, visible, rowStep)
                    val listTopY = y
                    val scrollPad = if (items.size > visible) 6 else 0
                    for (idx in start until minOf(items.size, start + visible)) {
                        val entry = items[idx]
                        val sel = session.patchTool == null && idx == session.menuCursor
                        val rw = mw - 12 - scrollPad
                        px.rect(mx + 6, y, rw, cardH, if (sel) Cart.SLATE else Cart.NIGHT)
                        if (sel) px.corners(mx + 5, y - 1, rw + 2, cardH + 2, Cart.GOLD)
                        val maxC = ((rw - 12) / CartFont.ADVANCE).coerceAtLeast(14)
                        val tLbl = "▶ ${entry.name}"
                        px.text(if (tLbl.length > maxC) tLbl.take(maxC - 1) + "…" else tLbl, mx + 12, y + 4, if (sel) Cart.WHITE else Cart.lane(0))
                        px.text(if (entry.subtitle.length > maxC) entry.subtitle.take(maxC - 1) + "…" else entry.subtitle, mx + 12, y + 15, Cart.FOG)
                        vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, idx), TargetId.KIND_BTN, mx + 6, y, rw, cardH)
                        y += rowStep
                    }
                    drawMenuScrollbar(px, mx + mw - 8, listTopY, visible * rowStep - 2, items.size, visible, start)
                }
                1 -> {
                    val items = PatchDocument.PREBUILT_SYSTEMS
                    val total = items.size + 1
                    val cardH = 25
                    val rowStep = cardH + 2
                    val visible = ((my + mh - 6 - y) / rowStep).coerceAtLeast(3)
                    val start = menuListStart(total, visible, rowStep)
                    val listTopY = y
                    val scrollPad = if (total > visible) 6 else 0
                    for (idx in start until minOf(total, start + visible)) {
                        val sel = session.patchTool == null && idx == session.menuCursor
                        val rw = mw - 12 - scrollPad
                        px.rect(mx + 6, y, rw, cardH, if (sel) Cart.SLATE else Cart.NIGHT)
                        if (sel) px.corners(mx + 5, y - 1, rw + 2, cardH + 2, Cart.GOLD)
                        val maxC = ((rw - 12) / CartFont.ADVANCE).coerceAtLeast(14)
                        if (idx < items.size) {
                            val entry = items[idx]
                            val tLbl = "☐ ${entry.name}"
                            px.text(if (tLbl.length > maxC) tLbl.take(maxC - 1) + "…" else tLbl, mx + 12, y + 4, if (sel) Cart.WHITE else Cart.GOLD)
                            px.text(if (entry.subtitle.length > maxC) entry.subtitle.take(maxC - 1) + "…" else entry.subtitle, mx + 12, y + 14, Cart.FOG)
                        } else {
                            px.text("+ NEW BLANK SKIFF", mx + 12, y + 4, if (sel) Cart.WHITE else Cart.lane(6))
                            px.text("EMPTY RACK WITH BUS·6 & OUT·M ONLY", mx + 12, y + 14, Cart.FOG)
                        }
                        vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, idx), TargetId.KIND_BTN, mx + 6, y, rw, cardH)
                        y += rowStep
                    }
                    drawMenuScrollbar(px, mx + mw - 8, listTopY, visible * rowStep - 2, total, visible, start)
                }
                else -> {
                    val named = session.storage.listNamedPatches()
                    val draftHint = if (session.patchNameDraft.isBlank()) {
                        if (session.onRequestTextInput != null) "+ SAVE NAMED PATCH (TAP TO NAME)" else "+ SAVE NAMED PATCH (TYPE NAME)"
                    } else {
                        "+ SAVE AS: \"${session.patchNameDraft}_\""
                    }
                    val rows = mutableListOf<Triple<String, Int, Int>>() // (label, color, namedIdxOrNeg1)
                    rows += Triple(draftHint, Cart.lane(6), -1)
                    for ((ni, nm) in named.withIndex()) rows += Triple("USER · $nm", Cart.GOLD, ni)
                    for (s in 0 until 4) {
                        val tag = if (session.storage.slotExists(s)) "SAVED" else "EMPTY"
                        rows += Triple("LOAD SLOT ${s + 1} ($tag)", Cart.lane(1), -1)
                    }
                    for (s in 0 until 4) {
                        rows += Triple("SAVE TO SLOT ${s + 1}", Cart.GOLD, -1)
                    }
                    val rowStep = if (session.showTouchBar()) 16 else 14
                    val rowH = rowStep - 1
                    val visible = ((my + mh - 6 - y) / rowStep).coerceAtLeast(4)
                    val start = menuListStart(rows.size, visible, rowStep)
                    val listTopY = y
                    val scrollPad = if (rows.size > visible) 6 else 0
                    val canShareNamed = session.onSharePatch != null
                    val canCopyNamed = session.onCopyToClipboard != null
                    val actionBtnCount = 1 + (if (canShareNamed) 1 else 0) + (if (canCopyNamed) 1 else 0)
                    for (idx in start until minOf(rows.size, start + visible)) {
                        val (lbl, col, namedIdx) = rows[idx]
                        val sel = session.patchTool == null && idx == session.menuCursor
                        val rightBtnsW = if (namedIdx >= 0) actionBtnCount * 18 + 2 else 0
                        val rowW = mw - 12 - rightBtnsW - scrollPad
                        px.rect(mx + 6, y, rowW, rowH, if (sel) Cart.SLATE else Cart.NIGHT)
                        if (sel) px.corners(mx + 5, y - 1, rowW + 2, rowH + 2, Cart.GOLD)
                        val maxC = ((rowW - 10) / CartFont.ADVANCE).coerceAtLeast(10)
                        val drawLbl = if (lbl.length > maxC) lbl.take(maxC - 1) + "…" else lbl
                        px.text(drawLbl, mx + 12, y + (rowH - 7) / 2, if (sel) Cart.WHITE else col)
                        vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, idx), TargetId.KIND_BTN, mx + 6, y, rowW, rowH)
                        if (namedIdx >= 0) {
                            var bx = mx + mw - 22 - scrollPad
                            px.rect(bx, y, 16, rowH, Cart.DEEP)
                            px.textCenter("×", bx + 8, y + (rowH - 7) / 2, Cart.ERROR)
                            vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_NAMED_DEL, namedIdx), TargetId.KIND_BTN, bx, y, 16, rowH)
                            if (canShareNamed) {
                                bx -= 18
                                px.rect(bx, y, 16, rowH, Cart.DEEP)
                                px.textCenter("↗", bx + 8, y + (rowH - 7) / 2, Cart.lane(1))
                                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_PATCH_SHARE, namedIdx + 1), TargetId.KIND_BTN, bx, y, 16, rowH)
                            }
                            if (canCopyNamed) {
                                bx -= 18
                                px.rect(bx, y, 16, rowH, Cart.DEEP)
                                px.textCenter("C", bx + 8, y + (rowH - 7) / 2, Cart.lane(6))
                                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_PATCH_COPY, namedIdx + 1), TargetId.KIND_BTN, bx, y, 16, rowH)
                            }
                        }
                        y += rowStep
                    }
                    drawMenuScrollbar(px, mx + mw - 8, listTopY, visible * rowStep - 2, rows.size, visible, start)
                }
            }
        } else if (session.menuKind == MenuKind.MODULE_EDIT) {
            val editMod = session.doc.moduleById(session.menuTargetModId)
            if (editMod != null) {
                val g = ModuleGuides.guideFor(editMod.kind)
                val maxC = ((mw - 26) / CartFont.ADVANCE).coerceAtLeast(18)
                val blurb = ModuleGuides.wrapText(g.summary, maxC).take(2)
                px.frame(mx + 8, y, mw - 16, 22, Cart.INK, Cart.SLATE)
                for ((li, ln) in blurb.withIndex()) px.text(ln, mx + 12, y + 3 + li * 9, Cart.BONE)
                y += 25
            }
            val foldLbl = if (editMod?.folded == true) "▾ UNFOLD MODULE (EXPAND PANEL)" else "▸ FOLD MODULE (COLLAPSE TO 28PX)"
            val expSlots = if (editMod != null) CvExpanderRegistry.slotsFor(editMod.kind) else emptyList()
            val actions = mutableListOf(
                "← MOVE MODULE LEFT" to Cart.BONE,
                "→ MOVE MODULE RIGHT" to Cart.BONE,
                "↑ MOVE UP A ROW" to Cart.lane(6),
                "↓ MOVE DOWN A ROW (+NEW ROW)" to Cart.lane(6),
                "⇄ MOVE TO NEXT SKIFF / RACK" to Cart.GOLD,
                "⇄ REPLACE MODULE (KEEP CABLES)" to Cart.lane(0),
                "? MODULE GUIDE (ANNOTATED BLUEPRINT)" to Cart.GOLD,
                foldLbl to Cart.lane(5),
            )
            if (editMod != null && editMod.kind.supportsWideMode()) {
                val wLbl = if (editMod.isWideActive()) {
                    "⇔ COMPACT FACEPLATE (${editMod.kind.widthPx}PX)"
                } else {
                    "⇔ WIDE STUDIO MODE (${editMod.kind.wideWidthPx()}PX)"
                }
                actions += (wLbl to Cart.lane(6))
            }
            if (expSlots.isNotEmpty() && editMod != null) {
                val expLbl = if (editMod.expanded) "⊟ COLLAPSE CV EXPANDER WING" else "⊞ EXPAND CV WING (${expSlots.size} CV JACKS)"
                actions += (expLbl to Cart.GOLD)
            }
            actions += ("× DELETE MODULE & CABLES" to Cart.ERROR)
            for (t in session.moduleEditTuneActions()) {
                actions += (t.label to Cart.lane(0))
            }
            val rowStep = if (session.showTouchBar()) 16 else 14
            val rowH = rowStep - 1
            val visible = ((my + mh - 6 - y) / rowStep).coerceAtLeast(4)
            val start = menuListStart(actions.size, visible, rowStep)
            val listTopY = y
            val scrollPad = if (actions.size > visible) 6 else 0
            for (idx in start until minOf(actions.size, start + visible)) {
                val pair = actions[idx]
                val sel = idx == session.menuCursor
                val rw = mw - 20 - scrollPad
                px.rect(mx + 10, y, rw, rowH, if (sel) Cart.SLATE else Cart.NIGHT)
                if (sel) px.corners(mx + 9, y - 1, rw + 2, rowH + 2, Cart.GOLD)
                px.text(pair.first, mx + 16, y + (rowH - 7) / 2, if (sel) Cart.WHITE else pair.second)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, idx), TargetId.KIND_BTN, mx + 10, y, rw, rowH)
                y += rowStep
            }
            drawMenuScrollbar(px, mx + mw - 8, listTopY, visible * rowStep - 2, actions.size, visible, start)
        } else if (session.menuKind == MenuKind.HELP) {
            val binds = if (session.gamepadConnected) arrayOf(
                "D-PAD"      to "Up to bar · Down to rack · B+pad jump",
                "HOLD A+LS"  to "Turn knob · HOLD A on btn: pick list",
                "A / B"      to "Plug/toggle · B: cancel/unplug/gate",
                "X / Y"      to "Cycle cables / integer zoom",
                "R3 / L1·R1" to "Switch screen/skiff · Pan rack",
                "SELECT"     to "Bottom rack / macros / desk / map",
                "START / R2" to "Patches (+Blank) · Add module",
                "L2+↑ / ↓"   to "Master MUTE  ·  Module Jump Finder",
                "L2+→ / ←"   to "Follow cable to peer  ·  Jump back",
                "L2+B / X·Y" to "Edit/Tune module · Undo / Redo",
                "L2+START"   to "CONF (Theme, Align, Haptics, WAV)",
                "TAP MOD"    to "Tap any module to snap cursor there",
            ) else arrayOf(
                "DRAG DIAL"  to "Up/down turns · slide side = FINE",
                "2× DIAL"    to "Double-tap dial resets to default",
                "HOLD BTN"   to "Long-press mode btn opens value list",
                "DRAG JACK"  to "Drag jack-to-jack (or tap → tap)",
                "HOLD JACK"  to "Long-press plugged jack to unplug",
                "DRAG TITLE" to "Hold+drag module title to reorder",
                "2F HOLD"    to "Two-finger hold opens Edit/Wing/Guide",
                "MENU SWIPE" to "Swipe up/down lists · ↔ switches cat",
                "2F DRAG"    to "Two-finger drag or skiff rail pans",
                "2F PINCH"   to "Pinch steps integer zoom (down to 1×)",
                "3F HOLD"    to "Hold 3 fingers to peek gestures",
                "DESK/MACR"  to "16-Ch Mixing Desk (F4) · Macro Deck",
                "CONF/PATCH" to "Theme/Align/TouchBar · +Blank/Racks",
            )
            for ((k, desc) in binds) {
                if (y + 11 > my + mh - 4) break
                px.cap(mx + 8, y, k, if (k.startsWith("A") || k.startsWith("HOLD") || k.startsWith("DRAG") || k.startsWith("MENU")) Cart.lane(0) else if (k.startsWith("L2") || k.startsWith("R3")) Cart.lane(2) else Cart.FOG)
                px.text(desc, mx + 82, y + 1, Cart.BONE)
                y += 12
            }
        } else if (session.menuKind == MenuKind.VALUE_PICKER) {
            val curVal = session.doc.param(session.pickerModId, session.pickerParamIdx).roundToInt() - session.pickerValueOffset
            val rowStep = if (session.showTouchBar()) 16 else 14
            val rowH = rowStep - 1
            val visible = ((my + mh - 6 - y) / rowStep).coerceAtLeast(4)
            val start = menuListStart(session.pickerOptions.size, visible, rowStep)
            val listTopY = y
            val scrollPad = if (session.pickerOptions.size > visible) 6 else 0
            for (idx in start until minOf(session.pickerOptions.size, start + visible)) {
                val opt = session.pickerOptions[idx]
                val sel = idx == session.menuCursor
                val isCur = idx == curVal
                val rw = mw - 20 - scrollPad
                px.rect(mx + 10, y, rw, rowH, if (sel) Cart.SLATE else Cart.NIGHT)
                if (sel) px.corners(mx + 9, y - 1, rw + 2, rowH + 2, Cart.GOLD)
                val prefix = if (isCur) "● " else "  "
                px.text("$prefix$opt", mx + 16, y + (rowH - 7) / 2, if (sel) Cart.WHITE else if (isCur) Cart.GOLD else Cart.BONE)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, idx), TargetId.KIND_BTN, mx + 10, y, rw, rowH)
                y += rowStep
            }
            drawMenuScrollbar(px, mx + mw - 8, listTopY, visible * rowStep - 2, session.pickerOptions.size, visible, start)
        } else if (session.menuKind == MenuKind.MODULE_JUMP || session.menuKind == MenuKind.PICK_MODULE_TO_EDIT) {
            val entries = session.allModulesForJump()
            val rowStep = if (session.showTouchBar()) 16 else 14
            val rowH = rowStep - 1
            val visible = ((my + mh - 6 - y) / rowStep).coerceAtLeast(4)
            val start = menuListStart(entries.size, visible, rowStep)
            val listTopY = y
            val scrollPad = if (entries.size > visible) 6 else 0
            for (idx in start until minOf(entries.size, start + visible)) {
                val (ci, ri, mod) = entries[idx]
                val sel = idx == session.menuCursor
                val rw = mw - 16 - scrollPad
                px.rect(mx + 8, y, rw, rowH, if (sel) Cart.SLATE else Cart.NIGHT)
                if (sel) px.corners(mx + 7, y - 1, rw + 2, rowH + 2, Cart.GOLD)
                val ty = y + (rowH - 7) / 2
                px.text("S${ci + 1}·R${ri + 1}", mx + 12, ty, Cart.FOG)
                px.text(mod.label, mx + 52, ty, mod.kind.accentColor())
                px.text(mod.kind.fullName, mx + 102, ty, if (sel) Cart.WHITE else Cart.BONE)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, idx), TargetId.KIND_BTN, mx + 8, y, rw, rowH)
                y += rowStep
            }
            drawMenuScrollbar(px, mx + mw - 7, listTopY, visible * rowStep - 2, entries.size, visible, start)
        } else if (session.menuKind == MenuKind.INFO) {
            val d = session.diagnostics
            val modeStr = if (d.exclusive) "AAUDIO EXCLUSIVE" else "AAUDIO SHARED"
            val latStr = "${(d.latencyMs * 10f).roundToInt() / 10f} ms"
            px.text("ENGINE: $modeStr · ${d.sampleRate} Hz", mx + 10, y, Cart.lane(0)); y += 11
            px.text("BURST: ${d.framesPerBurst} fr (~$latStr) · XRUNS: ${d.xRunCount}", mx + 10, y, Cart.BONE); y += 11
            px.text("RACK: ${session.doc.modules.size} MODS · ${session.doc.cables.size} CABLES · CPU ${session.telemetry.cpuLoadPct.roundToInt()}%", mx + 10, y, Cart.lane(6)); y += 13

            val btns = arrayOf(
                "THEME: ${Cart.theme.displayName} (TAP TO SWITCH)" to Cart.GOLD,
                "RACK ALIGN: ${session.rackAlign.label} (LEFT / CENTER / RIGHT)" to Cart.lane(2),
                "TOUCH BAR: ${session.touchBarMode.label} (AUTO / ON / OFF)" to Cart.lane(5),
                "SPLIT VIEW: ${session.splitViewMode.label} (TABLET / FOLD AUTO)" to Cart.lane(1),
                "KNOB LOUPE: ${session.knobLoupeMode.label} (ON / TOUCH / OFF)" to Cart.lane(0),
                "HAPTICS: ${session.hapticStrength.label} (OFF / SOFT / CRISP / STRONG)" to Cart.lane(6),
                "JACK CLICK SFX: ${if (session.jackClickEnabled) "ON" else "OFF"}" to Cart.lane(4),
                "PITCH & CENTER NOTCHES: ${if (session.detentsEnabled) "ON" else "OFF"}" to Cart.lane(0),
                "LEGACY MODULES IN +MOD: ${if (session.showLegacyModules) "SHOW (ALL)" else "HIDDEN (4)"}" to (if (session.showLegacyModules) Cart.lane(3) else Cart.FOG),
                (if (session.masterMuted) "MASTER MUTE: ON (L3 TO UNMUTE)" else "MASTER MUTE: LIVE (L3 TO SILENCE)") to Cart.ERROR,
                "60s FIRST PATCH GUIDE (5 STEPS)" to Cart.GOLD,
                "UNDO LAST EDIT (L2+X)" to Cart.BONE,
                "REDO EDIT (L2+Y)" to Cart.lane(1),
                "ORGANIZE RACK (SHORTEST CABLES)" to Cart.lane(4),
                "TAKE LIBRARY" to Cart.GOLD,
                "MIDI · ${session.midiLabel}" to Cart.lane(2),
                "MIDI PANIC · RELEASE NOTES" to Cart.ERROR,
                "LOAD PCM WAV · SMP / GRAIN" to Cart.lane(3),
                "REFRESH · ${if (session.adaptiveRedraw) "AUTO · 30 FPS IDLE" else "FULL"}" to Cart.lane(0),
            )
            val rowStep = 13
            val visible = ((my + mh - 24 - y) / rowStep).coerceAtLeast(5)
            val start = menuListStart(btns.size, visible, rowStep)
            val listTopY = y
            val scrollPad = if (btns.size > visible) 6 else 0
            for (idx in start until minOf(btns.size, start + visible)) {
                val pair = btns[idx]
                val sel = idx == session.menuCursor
                val rw = mw - 20 - scrollPad
                px.rect(mx + 10, y, rw, 12, if (sel) Cart.SLATE else Cart.NIGHT)
                if (sel) px.corners(mx + 9, y - 1, rw + 2, 14, Cart.GOLD)
                px.text(pair.first, mx + 16, y + 2, if (sel) Cart.WHITE else pair.second)
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, idx), TargetId.KIND_BTN, mx + 10, y, rw, 12)
                y += rowStep
            }
            drawMenuScrollbar(px, mx + mw - 8, listTopY, visible * rowStep - 1, btns.size, visible, start)
            y += 3
            val quick = d.wavTakes.isNotEmpty() && session.onShareWavTake != null
            if (quick) {
                drawBtn(px,vp,TargetId.MOD_MENU_WAV_SHARE,0,mx+mw-103,my+mh-19,46,15,"SHARE",false,Cart.GOLD)
                drawBtn(px,vp,TargetId.MOD_MENU_WAV_EXPORT,0,mx+mw-55,my+mh-19,46,15,"MUSIC",false,Cart.GOLD)
            }
            drawBtn(px, vp, TargetId.MOD_MENU_WAV_SHARE, 4095, mx+8, my+mh-19, mw-(if (quick) 115 else 16), 15,
                "TAKE LIBRARY · ${d.wavTakes.size} WAV", false, Cart.GOLD)
        }
    }

    /**
     * Annotated Blueprint Modal (`MenuKind.MODULE_GUIDE`):
     * Left side renders the module's real 1:1 Cartridge faceplate; right side shows either
     * OVERVIEW (summary, usage, patch tip), CONTROLS (numbered callouts + gold leader line to live knob/button),
     * or JACKS (numbered callouts + gold leader line to live jack). Adapts cleanly to narrow screens!
     */
    private fun drawModuleGuideModal(px: Px, vp: RackViewport, mx: Int, my: Int, mw: Int, mh: Int, topY: Int) {
        val kind = session.guideKind
        val g = ModuleGuides.guideFor(kind)
        val tabNames = arrayOf("1.OVERVIEW", "2.CONTROLS", "3.JACKS")
        var tx = mx + 8
        for (ti in tabNames.indices) {
            val tw = px.textWidth(tabNames[ti]) + 10
            val on = ti == session.guideTab
            px.rect(tx, topY, tw, 13, if (on) Cart.GOLD else Cart.DEEP)
            px.text(tabNames[ti], tx + 5, topY + 3, if (on) Cart.ON_ACCENT else Cart.BONE)
            vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_GUIDE_TAB, ti), TargetId.KIND_BTN, tx, topY, tw, 13)
            tx += tw + 4
        }
        val useWide = session.guideWide && kind.supportsWideMode()
        if (kind.supportsWideMode()) {
            val wLbl = if (useWide) "⇔ WIDE" else "⇔ COMPACT"
            val wTw = px.textWidth(wLbl) + 10
            px.rect(tx, topY, wTw, 13, if (useWide) Cart.lane(6) else Cart.DEEP)
            px.text(wLbl, tx + 5, topY + 3, if (useWide) Cart.ON_ACCENT else Cart.lane(6))
            vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_GUIDE_WIDE, 0), TargetId.KIND_BTN, tx, topY, wTw, 13)
        }
        px.textRight("${kind.numInputs} IN · ${kind.numOutputs} OUT · ${kind.category.label}", mx + mw - 8, topY + 3, Cart.FOG)

        val bodyY = topY + 16
        val bodyH = (my + mh - 6 - bodyY).coerceAtLeast(80)
        val showArt = mw >= 360
        val effFaceW = if (useWide) kind.wideWidthPx() else kind.widthPx
        val maxArtPct = if (useWide) 56 else 42
        val artBoxW = if (showArt) effFaceW.coerceIn(92, (mw * maxArtPct) / 100) + 8 else 0
        val artBoxX = mx + 6
        val infoX = if (showArt) artBoxX + artBoxW + 8 else mx + 8
        val infoW = (mx + mw - 6 - infoX).coerceAtLeast(120)

        // Render live 1:1 faceplate on the left (and capture live coordinates of every dial/btn/jack!)
        val faceX = artBoxX + ((artBoxW - effFaceW) / 2).coerceAtLeast(2)
        val faceY = bodyY + 2
        if (showArt) {
            px.frame(artBoxX, bodyY, artBoxW, bodyH, Cart.INK, if (useWide) Cart.lane(6) else Cart.SLATE)
            renderPreviewFaceplate(px, kind, faceX, faceY, artBoxX + 1, bodyY + 1, artBoxW - 2, bodyH - 2, wide = useWide)
        } else {
            // Still capture coordinates invisibly if needed
            renderPreviewFaceplate(px, kind, mx + 8, bodyY, 0, 0, 0, 0, wide = useWide)
        }

        if (session.guideTab == 0) {
            session.guideItemCount = 0
            px.frame(infoX, bodyY, infoW, bodyH, Cart.INK, Cart.SLATE)
            val maxC = ((infoW - 12) / CartFont.ADVANCE).coerceAtLeast(14)
            var cy = bodyY + 6
            px.text("OVERVIEW", infoX + 6, cy, Cart.GOLD); cy += 10
            for (ln in ModuleGuides.wrapText(g.summary, maxC)) {
                if (cy + 9 > bodyY + bodyH - 6) break
                px.text(ln, infoX + 6, cy, Cart.WHITE); cy += 9
            }
            cy += 5
            if (cy + 18 <= bodyY + bodyH - 6) {
                px.text("HOW TO USE", infoX + 6, cy, Cart.lane(6)); cy += 10
                for (ln in ModuleGuides.wrapText(g.howToUse, maxC)) {
                    if (cy + 9 > bodyY + bodyH - 6) break
                    px.text(ln, infoX + 6, cy, Cart.BONE); cy += 9
                }
            }
            cy += 5
            if (cy + 18 <= bodyY + bodyH - 6) {
                px.text("PATCH IDEA", infoX + 6, cy, Cart.lane(0)); cy += 10
                for (ln in ModuleGuides.wrapText(g.patchTip, maxC)) {
                    if (cy + 9 > bodyY + bodyH - 6) break
                    px.text(ln, infoX + 6, cy, Cart.FOG); cy += 9
                }
            }
            return
        }

        // Build numbered callout list for CONTROLS (tab 1) or JACKS (tab 2) directly from live rendered faceplate targets!
        val callouts = collectGuideCallouts(kind, session.guideTab)

        session.guideItemCount = callouts.size
        if (callouts.isEmpty()) return
        val activeIdx = session.menuCursor.coerceIn(0, callouts.lastIndex)
        session.menuCursor = activeIdx

        px.frame(infoX, bodyY, infoW, bodyH, Cart.INK, Cart.SLATE)
        val rowH = 22
        val visible = ((bodyH - 8) / rowH).coerceAtLeast(3)
        val start = menuListStart(callouts.size, visible, rowH, focusIdx = activeIdx)
        val scrollPad = if (callouts.size > visible) 6 else 0
        val maxTitleC = ((infoW - 26 - scrollPad) / CartFont.ADVANCE).coerceAtLeast(12)
        val maxDescC = ((infoW - 14 - scrollPad) / CartFont.ADVANCE).coerceAtLeast(14)

        var activeRowY = bodyY + 12
        var ry = bodyY + 4
        for (idx in start until minOf(callouts.size, start + visible)) {
            val c = callouts[idx]
            val sel = idx == activeIdx
            if (sel) activeRowY = ry + rowH / 2
            val rw = infoW - 6 - scrollPad
            px.rect(infoX + 3, ry, rw, rowH - 2, if (sel) Cart.SLATE else Cart.NIGHT)
            if (sel) px.corners(infoX + 2, ry - 1, rw + 2, rowH, Cart.GOLD)
            // Number badge
            px.rect(infoX + 5, ry + 2, 14, 9, if (sel) Cart.GOLD else Cart.DEEP)
            px.textCenter("${idx + 1}", infoX + 12, ry + 3, if (sel) Cart.ON_ACCENT else c.color)
            val tStr = if (c.title.length > maxTitleC) c.title.take(maxTitleC - 1) + "…" else c.title
            px.text(tStr, infoX + 22, ry + 3, if (sel) Cart.WHITE else c.color)
            val dStr = if (c.desc.length > maxDescC) c.desc.take(maxDescC - 1) + "…" else c.desc
            px.text(dStr, infoX + 7, ry + 12, if (sel) Cart.BONE else Cart.FOG)
            vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_GUIDE_ITEM, idx), TargetId.KIND_BTN, infoX + 3, ry, rw, rowH - 2)
            ry += rowH
        }
        drawMenuScrollbar(px, infoX + infoW - 6, bodyY + 4, visible * rowH - 2, callouts.size, visible, start)

        // Draw numbered callout pins directly on the faceplate + bright GOLD orthogonal leader line for active item!
        if (showArt) {
            for (idx in callouts.indices) {
                val c = callouts[idx]
                if (c.pinX <= artBoxX || c.pinY <= bodyY || c.pinY >= bodyY + bodyH - 4) continue
                val sel = idx == activeIdx
                val bx = c.pinX.coerceIn(artBoxX + 7, artBoxX + artBoxW - 7)
                val by = c.pinY.coerceIn(bodyY + 7, bodyY + bodyH - 7)
                if (sel) {
                    // Crisp elbow leader line from live control/jack pin right across to its breakdown row!
                    val elbowX = artBoxX + artBoxW + 4
                    px.line(bx, by, elbowX, by, Cart.GOLD, 2)
                    px.line(elbowX, by, elbowX, activeRowY, Cart.GOLD, 2)
                    px.line(elbowX, activeRowY, infoX + 2, activeRowY, Cart.GOLD, 2)
                    px.disc(bx, by, 6, Cart.INK)
                    px.disc(bx, by, 5, Cart.GOLD)
                    px.textCenter("${idx + 1}", bx, by - 3, Cart.ON_ACCENT)
                } else {
                    px.disc(bx, by, 5, Cart.INK)
                    px.ring(bx, by, 4, c.color)
                    px.textCenter("${idx + 1}", bx, by - 3, Cart.WHITE)
                }
                vp.hits.add(TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_GUIDE_ITEM, idx), TargetId.KIND_BTN, bx - 7, by - 7, 15, 15)
            }
        }
    }

    internal data class GuideCallout(
        val title: String,
        val desc: String,
        val pinX: Int,
        val pinY: Int,
        val color: Int,
        val targetKind: Int,
        val subIdx: Int,
    )

    /**
     * Collects authoritative Blueprint callouts directly from the live rendered `previewVp`
     * (guaranteed 1:1 pin alignment with actual controls & jacks on the faceplate, zero guessed mappings!).
     */
    internal fun collectGuideCallouts(kind: ModuleKind, tab: Int): List<GuideCallout> {
        val out = mutableListOf<GuideCallout>()
        if (tab == 1) {
            val raw = mutableListOf<GuideCallout>()
            val acc = kind.accentColor()
            fun probe(tKind: Int, sub: Int) {
                val tid = TargetId.pack(tKind, TargetId.MOD_PREVIEW_SCRATCH, sub)
                val cx = previewVp.hits.cxOf(tid)
                val cy = previewVp.hits.cyOf(tid)
                if (cx == 0 && cy == 0) return
                val meta = ModuleGuides.controlMeta(kind, tKind, sub)
                raw += GuideCallout(meta.title, meta.desc, cx, cy, acc, tKind, sub)
            }
            for (pIdx in 0 until kind.numParams) probe(TargetId.KIND_DIAL, pIdx)
            for (bSub in 0..37) probe(TargetId.KIND_BTN, bSub)
            if (kind == ModuleKind.SEQ_GRID8) probe(TargetId.KIND_BTN, 100)
            for (sSub in 0..15) probe(TargetId.KIND_SEQ_STEP, sSub)
            for (kSub in intArrayOf(5, 0, 98, 99)) probe(TargetId.KIND_KEY, kSub)

            // Order top-to-bottom (14 px visual rows), then left-to-right, and deduplicate grouped multi-pill/pad banks!
            raw.sortWith(compareBy<GuideCallout> { it.pinY / 14 }.thenBy { it.pinX })
            val seenGroups = HashSet<String>()
            for (c in raw) {
                val grp = ModuleGuides.controlMeta(kind, c.targetKind, c.subIdx).groupKey
                if (seenGroups.add(grp)) out += c
            }
        } else if (tab == 2) {
            for (p in 0 until kind.numInputs) {
                val tid = TargetId.pack(TargetId.KIND_JACK_IN, TargetId.MOD_PREVIEW_SCRATCH, p)
                val jx = previewVp.jackX[tid] ?: continue
                val jy = previewVp.jackY[tid] ?: continue
                val shortLbl = ParamFormat.jackName(kind, p, isOut = false)
                val (fullName, desc) = ParamFormat.jackMeta(kind, p, isOut = false)
                out += GuideCallout("IN $shortLbl · $fullName", desc, jx, jy, Cart.lane(6), TargetId.KIND_JACK_IN, p)
            }
            for (p in 0 until kind.numOutputs) {
                val tid = TargetId.pack(TargetId.KIND_JACK_OUT, TargetId.MOD_PREVIEW_SCRATCH, p)
                val jx = previewVp.jackX[tid] ?: continue
                val jy = previewVp.jackY[tid] ?: continue
                val shortLbl = ParamFormat.jackName(kind, p, isOut = true)
                val (fullName, desc) = ParamFormat.jackMeta(kind, p, isOut = true)
                out += GuideCallout("OUT $shortLbl · $fullName", desc, jx, jy, Cart.GOLD, TargetId.KIND_JACK_OUT, p)
            }
        }
        return out
    }

    /** Test helper: renders [kind]'s Blueprint faceplate (compact or Studio Wide) into `previewVp` and returns all live callouts for [tab]. */
    internal fun auditGuideCalloutsForTest(px: Px, kind: ModuleKind, tab: Int, wide: Boolean = false): List<GuideCallout> {
        val useWide = wide && kind.supportsWideMode()
        val effW = if (useWide) kind.wideWidthPx() else kind.widthPx
        renderPreviewFaceplate(px, kind, 20, 20, 10, 10, effW + 20, ROW_HEIGHT_3U + 20, wide = useWide)
        return collectGuideCallouts(kind, tab)
    }

    private fun drawCables(px: Px, vp: RackViewport, nowMs: Long) {
        val alpha = when (session.cableVisibility) {
            CableVisibility.FULL -> 235
            CableVisibility.DIM -> 82
            CableVisibility.HIDE -> 0
        }
        if (alpha > 0) {
            val spotMod = if (session.cableSpotlightEnabled && session.cableVisibility == CableVisibility.FULL && session.menuKind == MenuKind.NONE) {
                session.focusedModIdForViewport(vp)
            } else -1
            val hasSpotlight = spotMod > 0 && session.doc.cables.any { it.fromModule == spotMod || it.toModule == spotMod }
            for (i in session.doc.cables.indices) {
                val c = session.doc.cables[i]
                val outTid = TargetId.pack(TargetId.KIND_JACK_OUT, c.fromModule, c.fromPort)
                val inTid = TargetId.pack(TargetId.KIND_JACK_IN, c.toModule, c.toPort)
                val x0 = vp.jackX[outTid] ?: continue
                val y0 = vp.jackY[outTid] ?: continue
                val x1 = vp.jackX[inTid] ?: continue
                val y1 = vp.jackY[inTid] ?: continue
                val lit = !hasSpotlight || c.fromModule == spotMod || c.toModule == spotMod
                val cAlpha = if (hasSpotlight) (if (lit) 245 else 78) else alpha
                val sway = if (px.full) sin(nowMs * 0.002f + i * 1.3f) * 1.4f else 0f
                val pulse = if (px.full && lit) ((nowMs * 0.00055f + i * 0.19f) % 1f) else -1f
                px.cable(x0, y0, x1, y1, Cart.lane(c.colorLane), sway, cAlpha, pulse)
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
            // NEVER visually tether a pending cable onto a knob/button/header! Only preview onto opposite-polarity I/O jacks.
            if (x0 != null && y0 != null && vp.focusTargetId > 0 &&
                TargetId.isJack(vp.focusTargetId) &&
                TargetId.kind(vp.focusTargetId) != TargetId.kind(vp.pendingJackId)
            ) {
                val fx = vp.hits.cxOf(vp.focusTargetId)
                val fy = vp.hits.cyOf(vp.focusTargetId)
                if (fx > 0 && fy > 0) {
                    px.cable(x0, y0, fx, fy, col, 4f, 240, -1f)
                }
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
                session.menuKind == MenuKind.MODULE_GUIDE && session.guideKind.supportsWideMode() -> arrayOf("←→" to "TAB", "↑↓" to "INSPECT", "X" to "WIDE", "B/R3" to "BACK")
                session.menuKind == MenuKind.MODULE_GUIDE -> arrayOf("←→" to "TAB", "↑↓" to "INSPECT", "A" to "NEXT TAB", "B/R3" to "BACK")
                session.menuKind == MenuKind.ADD_MODULE && session.replaceTargetModId > 0 -> arrayOf("A" to "REPLACE", "R3" to "GUIDE", "←→" to "CAT", "B" to "CANCEL")
                session.menuKind == MenuKind.ADD_MODULE -> arrayOf("A" to "ADD", "R3" to "GUIDE", "X" to "SKIFF", "Y" to "ROW", "←→" to "CAT")
                session.patchTool != null -> arrayOf("←→" to "TOOL", "A" to "USE", "B" to "BACK")
                session.menuKind == MenuKind.PATCHES && PatchTool.entries.any { it.available(session) } ->
                    arrayOf("←→" to "TAB", "X" to "TOOLS", "A" to "SELECT", "B" to "CLOSE")
                session.menuKind == MenuKind.PATCHES -> arrayOf("←→" to "TAB", "A" to "SELECT", "B" to "CLOSE")
                session.menuKind != MenuKind.NONE -> arrayOf("A" to "SELECT", "B" to "CLOSE")
                session.dualDisplayActive && vp.displayIndex != session.activeDisplay -> arrayOf("R3" to "FOCUS HERE", "SELECT" to "DECK")
                session.l2ModifierHeld && !session.heldAdjust -> arrayOf("↑" to "MUTE", "↓" to "FIND", "→" to "CABLE", "←" to "BACK", "B" to "EDIT", "X" to "UNDO")
                vp.pendingJackId > 0 -> arrayOf("A" to "PLUG", "B" to "CANCEL", "X" to "CABLES")
                session.heldAdjust -> arrayOf("L-STK" to "ROTATE", "L2" to "FINE")
                vp.hits.isHeader(vp.focusTargetId) -> arrayOf("A" to "OPEN", "↓" to "RETURN", "R3" to if (session.dualDisplayActive) "SCREEN" else "SKIFF")
                session.focusedModIdForViewport(vp) > 0 -> arrayOf("L2+B" to "EDIT", "B+DP" to "JUMP", "L2+" to "SHORTCUTS", "A" to "TURN")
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
        val bTxt = "${batteryPct.coerceIn(0, 100)}%"
        px.textRight(bTxt, right, y + 3, Cart.FOG)
        val bx = right - px.textWidth("100%") - 15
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
