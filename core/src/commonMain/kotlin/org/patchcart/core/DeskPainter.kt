package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.Px
import kotlin.math.roundToInt

/**
 * Dedicated 16-Channel Cartridge Mixing Desk console (`ViewportMode.DESK`).
 * Purely additive alongside in-rack mixers (MIX·4, VCA·4, OUT·M, REC·1):
 * patch any signal into `DSK·4` to feed channels 1..16 or Aux Send/Return A & B,
 * and mix on a full console surface with auto-labeled strips, 3-band EQ, channel comp,
 * Aux A/B sends, Mute/Solo/Stereo-Link, vertical faders, glowing VU meters, and a pinned
 * right-hand Master Bus strip with Glue Comp & 24-bit stereo WAV recording.
 */
internal fun RackPainter.drawDeskView(px: Px, vp: RackViewport, nowMs: Long) {
    val desk = session.doc.desk
    desk.ensureSize()

    val top = Cart.HEADER + 3
    val areaH = (px.h - Cart.HEADER - bottomChromeH() - 6).coerceAtLeast(160)
    val masterW = if (px.w < 440) 74 else 86
    val masterX = px.w - masterW - 4
    val leftX = 4
    val stripsAvailW = (masterX - leftX - 4).coerceAtLeast(120)

    val stripW = 54
    val stripGap = 3
    val visCount = desk.visibleChannels.coerceIn(4, 16)
    val ctlColW = 24
    val totalStripsW = visCount * (stripW + stripGap) + ctlColW + 4

    vp.maxScrollX = (totalStripsW - stripsAvailW).coerceAtLeast(0)
    vp.maxScrollY = 0
    vp.scrollX = vp.scrollX.coerceIn(0, vp.maxScrollX)
    vp.scrollY = 0

    // Background console recess
    px.frame(leftX, top, stripsAvailW, areaH, Cart.NIGHT, Cart.BAND)

    // Scrollable channel strips (0 until visCount)
    vp.hits.beginDeskStrips(leftX + stripsAvailW)
    px.setClip(leftX, top, stripsAvailW, areaH)
    val anySolo = (0 until 16).any { desk.channels[it].solo }
    for (ch in 0 until visCount) {
        val sx = leftX + 2 + ch * (stripW + stripGap) - vp.scrollX
        if (sx + stripW <= leftX + 1 || sx >= leftX + stripsAvailW - 1) continue
        drawChannelStrip(px, vp, ch, sx, top + 2, stripW, areaH - 4, anySolo)
    }

    // +4 CH / -4 CH expand/collapse column at right end of strips
    val cx = leftX + 2 + visCount * (stripW + stripGap) - vp.scrollX
    if (cx + ctlColW > leftX + 1 && cx < leftX + stripsAvailW - 1) {
        px.frame(cx, top + 2, ctlColW, areaH - 4, Cart.DUSK, Cart.SLATE)
        px.textCenter("${visCount}CH", cx + ctlColW / 2, top + 8, Cart.FOG)
        if (visCount < 16) {
            val addTid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_DESK_BTN, 16 * 16 + 12)
            val addFoc = isFocused(vp, addTid)
            px.button(cx + 2, top + 24, ctlColW - 4, 24, "+4", false, Cart.lane(0), addFoc, false)
            vp.hits.add(addTid, TargetId.KIND_BTN, cx + 2, top + 24, ctlColW - 4, 24)
        }
        if (visCount > 4) {
            val subTid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_DESK_BTN, 16 * 16 + 13)
            val subFoc = isFocused(vp, subTid)
            px.button(cx + 2, top + 54, ctlColW - 4, 20, "-4", false, Cart.SLATE, subFoc, false)
            vp.hits.add(subTid, TargetId.KIND_BTN, cx + 2, top + 54, ctlColW - 4, 20)
        }
        px.textCenter("DSK", cx + ctlColW / 2, top + areaH - 22, Cart.GOLD)
        px.textCenter("·4", cx + ctlColW / 2, top + areaH - 13, Cart.GOLD)
    }

    // Horizontal scroll bar indicator if strips overflow viewport
    px.resetClip()
    vp.hits.endDeskStrips()
    if (vp.maxScrollX > 0) {
        val barW = stripsAvailW - 8
        val thumbW = ((stripsAvailW.toFloat() / totalStripsW.toFloat()) * barW).roundToInt().coerceIn(20, barW)
        val thumbX = leftX + 4 + ((vp.scrollX.toFloat() / vp.maxScrollX.toFloat()) * (barW - thumbW)).roundToInt()
        px.rect(leftX + 4, top + areaH - 3, barW, 2, Cart.DEEP)
        px.rect(thumbX, top + areaH - 3, thumbW, 2, Cart.GOLD)
    }

    // Pinned Right-Hand MASTER STRIP (always visible!)
    drawMasterStrip(px, vp, masterX, top, masterW, areaH, nowMs)
}

private fun RackPainter.drawChannelStrip(
    px: Px,
    vp: RackViewport,
    ch: Int,
    x: Int,
    y: Int,
    w: Int,
    h: Int,
    anySolo: Boolean,
) {
    val strip = session.doc.desk.channels[ch]
    val srcModId = session.deskChannelSourceModId(ch)
    val srcMod = if (srcModId > 0) session.doc.moduleById(srcModId) else null
    val label = session.deskChannelLabel(ch)
    val accent = srcMod?.kind?.accentColor() ?: Cart.lane(ch % 8)
    val dimmed = strip.mute || (anySolo && !strip.solo)

    // Channel frame
    px.frame(x, y, w, h, if (dimmed) Cart.NIGHT else Cart.DUSK, if (srcMod != null) accent else Cart.SLATE)
    // Colored top header bar
    px.rect(x + 1, y + 1, w - 2, 13, if (dimmed) Cart.DEEP else Cart.BAND)
    px.rect(x + 1, y + 1, w - 2, 2, accent)
    px.textCenter(label.take(7), x + w / 2, y + 5, if (dimmed) Cart.FOG else Cart.WHITE)

    // Live signal activity dot in header right
    val peak = session.telemetry.deskPeak.getOrElse(ch) { 0f }
    if (peak > 0.02f) {
        px.rect(x + w - 5, y + 5, 3, 3, if (peak > 0.85f) Cart.ERROR else Cart.lane(0))
    }

    // Mini dial helper for channel EQ / Comp / Sends / Pan
    fun miniDial(pIdx: Int, lbl: String, cx: Int, cy: Int, col: Int) {
        val sub = ch * 16 + pIdx
        val tid = TargetId.pack(TargetId.KIND_DIAL, TargetId.MOD_DESK_DIAL, sub)
        val foc = isFocused(vp, tid)
        val held = foc && session.heldAdjust
        val v = strip.paramValue(pIdx)
        px.dial(cx, cy, 4, v, col, foc, held, 0f)
        px.textCenter(lbl, cx, cy + 7, if (foc) Cart.GOLD else Cart.FOG)
        vp.hits.add(tid, TargetId.KIND_DIAL, cx - 9, cy - 8, 18, 21, cx, cy)
    }

    val colL = x + 14
    val colR = x + w - 14
    // Row 1: EQ LOW & EQ MID
    miniDial(4, "LO", colL, y + 23, Cart.lane(3))
    miniDial(5, "MD", colR, y + 23, Cart.lane(2))
    // Row 2: EQ HIGH & COMP
    miniDial(6, "HI", colL, y + 45, Cart.lane(6))
    miniDial(7, "CP", colR, y + 45, Cart.GOLD)
    // Row 3: AUX A & AUX B sends
    miniDial(8, "A>", colL, y + 67, Cart.lane(5))
    miniDial(9, "B>", colR, y + 67, Cart.lane(1))

    // Row 4: PAN + optional Stereo Link on even channels (1-2, 3-4, ...)
    if (ch % 2 == 0) {
        miniDial(1, "PN", colL, y + 89, Cart.BONE)
        val lkTid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_DESK_BTN, ch * 16 + 10)
        val lkFoc = isFocused(vp, lkTid)
        px.button(x + 27, y + 83, 22, 13, "LK", strip.stereoLink, Cart.lane(6), lkFoc, false)
        vp.hits.add(lkTid, TargetId.KIND_BTN, x + 27, y + 83, 22, 13)
    } else {
        miniDial(1, "PAN", x + w / 2, y + 89, Cart.BONE)
    }

    // Row 5: MUTE & SOLO tactile buttons
    val msY = y + 104
    val mTid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_DESK_BTN, ch * 16 + 2)
    val sTid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_DESK_BTN, ch * 16 + 3)
    px.button(x + 4, msY, 21, 13, "M", strip.mute, Cart.ERROR, isFocused(vp, mTid), false)
    vp.hits.add(mTid, TargetId.KIND_BTN, x + 4, msY, 21, 13)
    px.button(x + w - 25, msY, 21, 13, "S", strip.solo, Cart.GOLD, isFocused(vp, sTid), false)
    vp.hits.add(sTid, TargetId.KIND_BTN, x + w - 25, msY, 21, 13)

    // Bottom: Vertical Fader + 14-Segment Glowing VU Meter
    val fTop = msY + 17
    val fBot = y + h - 7
    val fH = (fBot - fTop).coerceAtLeast(44)
    val faderSub = ch * 16 + 0
    val faderTid = TargetId.pack(TargetId.KIND_DIAL, TargetId.MOD_DESK_DIAL, faderSub)
    val faderFoc = isFocused(vp, faderTid)
    val faderHeld = faderFoc && session.heldAdjust
    drawVerticalFader(px, x + 7, fTop, 22, fH, strip.gain, accent, faderFoc, faderHeld)
    vp.hits.add(faderTid, TargetId.KIND_DIAL, x + 4, fTop - 2, 28, fH + 4, x + 18, fTop + fH / 2)

    // 14-segment VU meter beside fader
    drawVerticalVu(px, x + 34, fTop, 13, fH, peak, dimmed)
}

private fun RackPainter.drawMasterStrip(
    px: Px,
    vp: RackViewport,
    x: Int,
    y: Int,
    w: Int,
    h: Int,
    nowMs: Long,
) {
    val desk = session.doc.desk
    px.frame(x, y, w, h, Cart.DUSK, Cart.GOLD)
    px.rect(x + 1, y + 1, w - 2, 14, Cart.BAND)
    px.rect(x + 1, y + 1, w - 2, 2, Cart.GOLD)
    px.textCenter("MASTER", x + w / 2, y + 5, Cart.GOLD)

    fun mDial(pIdx: Int, lbl: String, cx: Int, cy: Int, col: Int) {
        val sub = 16 * 16 + pIdx
        val tid = TargetId.pack(TargetId.KIND_DIAL, TargetId.MOD_DESK_DIAL, sub)
        val foc = isFocused(vp, tid)
        val held = foc && session.heldAdjust
        px.dial(cx, cy, 5, desk.masterParamValue(pIdx), col, foc, held, 0f)
        px.textCenter(lbl, cx, cy + 7, if (foc) Cart.GOLD else Cart.BONE)
        vp.hits.add(tid, TargetId.KIND_DIAL, cx - 9, cy - 8, 18, 21, cx, cy)
    }

    // Top Master Bus controls: GLUE COMP + AUX RETURNS A & B
    val c1 = x + 17
    val c2 = x + w - 17
    mDial(1, "GLUE", x + w / 2, y + 25, Cart.GOLD)
    mDial(2, "RT A", c1, y + 48, Cart.lane(5))
    mDial(3, "RT B", c2, y + 48, Cart.lane(1))

    // Built-in 24-bit Stereo WAV Recorder Deck (REC + SAVE)
    val recY = y + 66
    val recTid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_DESK_BTN, 16 * 16 + 4)
    val savTid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_DESK_BTN, 16 * 16 + 5)
    val recPulse = desk.recArm && ((nowMs / 350L) % 2L == 0L)
    val halfBtn = (w - 10) / 2
    px.button(x + 4, recY, halfBtn, 14, if (desk.recArm) "REC*" else "REC", desk.recArm || recPulse, Cart.ERROR, isFocused(vp, recTid), false)
    vp.hits.add(recTid, TargetId.KIND_BTN, x + 4, recY, halfBtn, 14)
    px.button(x + 6 + halfBtn, recY, halfBtn, 14, "SAVE", false, Cart.lane(0), isFocused(vp, savTid), false)
    vp.hits.add(savTid, TargetId.KIND_BTN, x + 6 + halfBtn, recY, halfBtn, 14)

    // Master Fader + Dual Stereo L/R VU Meters
    val fTop = recY + 19
    val fBot = y + h - 8
    val fH = (fBot - fTop).coerceAtLeast(48)
    val mfTid = TargetId.pack(TargetId.KIND_DIAL, TargetId.MOD_DESK_DIAL, 16 * 16 + 0)
    val mfFoc = isFocused(vp, mfTid)
    val mfHeld = mfFoc && session.heldAdjust
    val faderW = (w / 2 - 6).coerceAtLeast(22)
    drawVerticalFader(px, x + 7, fTop, faderW, fH, desk.masterGain, Cart.GOLD, mfFoc, mfHeld)
    vp.hits.add(mfTid, TargetId.KIND_DIAL, x + 4, fTop - 2, faderW + 6, fH + 4, x + 7 + faderW / 2, fTop + fH / 2)

    // Stereo L & R VU meters
    val vuX = x + 12 + faderW
    val vuW = ((x + w - 5 - vuX - 2) / 2).coerceAtLeast(7)
    drawVerticalVu(px, vuX, fTop, vuW, fH, session.telemetry.deskMasterPeakL.coerceAtLeast(session.telemetry.masterPeakL), session.masterMuted)
    drawVerticalVu(px, vuX + vuW + 2, fTop, vuW, fH, session.telemetry.deskMasterPeakR.coerceAtLeast(session.telemetry.masterPeakR), session.masterMuted)
}

private fun drawVerticalFader(
    px: Px,
    x: Int,
    y: Int,
    w: Int,
    h: Int,
    value: Float,
    accent: Int,
    focused: Boolean,
    held: Boolean,
) {
    val v = value.coerceIn(0f, 1f)
    // Recessed fader well
    px.frame(x, y, w, h, Cart.INK, if (held) Cart.WHITE else if (focused) Cart.GOLD else Cart.BAND)
    val cx = x + w / 2
    // Center track slot
    px.rect(cx - 1, y + 4, 2, h - 8, Cart.DEEP)
    // Unity (0 dB = 0.75) gold tick marks
    val unityY = y + 5 + ((1f - 0.75f) * (h - 10)).roundToInt()
    px.rect(x + 2, unityY, 3, 1, Cart.GOLD)
    px.rect(x + w - 5, unityY, 3, 1, Cart.GOLD)

    // Illuminated fill under fader cap
    val capH = 9
    val travel = (h - capH - 4).coerceAtLeast(4)
    val capY = y + 2 + ((1f - v) * travel).roundToInt()
    val fillH = (y + h - 3) - (capY + capH)
    if (fillH > 0) px.rect(cx - 1, capY + capH, 2, fillH, accent)

    // Tactile Cartridge fader cap
    val capCol = when {
        held -> Cart.WHITE
        focused -> Cart.GOLD
        else -> Cart.BONE
    }
    px.rect(x + 2, capY, w - 4, capH, Cart.BAND)
    px.rect(x + 3, capY + 1, w - 6, capH - 2, capCol)
    // Center dark grip groove
    px.rect(x + 4, capY + capH / 2, w - 8, 1, Cart.INK)
}

private fun drawVerticalVu(
    px: Px,
    x: Int,
    y: Int,
    w: Int,
    h: Int,
    peak: Float,
    dimmed: Boolean,
) {
    px.frame(x, y, w, h, Cart.INK, Cart.BAND)
    val segs = 14
    val innerH = (h - 4).coerceAtLeast(segs)
    val lit = (peak.coerceIn(0f, 1.15f) * segs).roundToInt().coerceIn(0, segs)
    for (i in 0 until segs) {
        val syTop = y + h - 2 - ((i + 1) * innerH) / segs
        val syBot = y + h - 2 - (i * innerH) / segs
        val sh = (syBot - syTop - 1).coerceAtLeast(1)
        val col = when {
            i >= lit -> Cart.DEEP
            dimmed -> Cart.SLATE
            i >= 12 -> Cart.ERROR
            i >= 9 -> Cart.GOLD
            else -> Cart.lane(0)
        }
        px.rect(x + 2, syTop, (w - 4).coerceAtLeast(2), sh, col)
    }
}
