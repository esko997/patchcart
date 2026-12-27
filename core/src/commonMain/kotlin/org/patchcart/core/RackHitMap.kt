package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.HitMap
import kotlin.math.abs

/**
 * Touch uses z-order, including a modal's hit boxes. A controller needs the underlying layout
 * even if B and a direction arrive in the same frame. Keep the control centres in reusable
 * arrays and give the fixed top bar its own horizontal row, independent of rack scrolling.
 */
class RackHitMap internal constructor(private val vp: RackViewport) {
    private val touch = HitMap()
    private var ids = IntArray(128)
    private var xs = IntArray(128)
    private var ys = IntArray(128)
    private var size = 0
    private var modal = false
    private var bottom = 0
    // The mixer scrolls behind a fixed Master strip. Keep its controls out of that strip.
    internal var scrollRight = 0
        private set
    private var pinnedStart = Int.MAX_VALUE
    val count: Int get() = touch.count

    fun clear(bottomHeight: Int = Cart.FOOTER) {
        touch.clear()
        size = 0
        modal = false
        bottom = vp.viewH - bottomHeight
        scrollRight = vp.viewW
        pinnedStart = Int.MAX_VALUE
    }

    internal fun beginDeskStrips(right: Int) {
        scrollRight = right
    }

    internal fun endDeskStrips() { pinnedStart = size }

    internal fun beginMenu() {
        touch.clear()
        modal = true
    }

    fun add(id: Int, kind: Int, x: Int, y: Int, w: Int, h: Int, cx: Int = x + w / 2, cy: Int = y + h / 2) {
        val touchWidth = if (modal || scrollRight == vp.viewW || size >= pinnedStart) w else minOf(w, scrollRight - x)
        if (touchWidth > 0) touch.add(id, kind, x, y, touchWidth, h, cx, cy)
        if (modal) return
        // XY touch surfaces aren't notes. The A button must never trigger note 98 or 99.
        if (kind == TargetId.KIND_KEY && TargetId.subIdx(id) in 98..99) return
        if (kind == TargetId.KIND_HEADER && TargetId.modId(id) == 0 && y > 0 && index(id) >= 0) return
        if (size == ids.size) {
            ids = ids.copyOf(size * 2)
            xs = xs.copyOf(size * 2)
            ys = ys.copyOf(size * 2)
        }
        ids[size] = id
        xs[size] = cx
        ys[size] = cy
        size++
    }

    fun at(x: Int, y: Int): Int = touch.at(x, y)
    fun nearest(x: Int, y: Int, maxRadius: Int, kindFilter: Int = -1, excludeId: Int = -1): Int =
        touch.nearest(x, y, maxRadius, kindFilter, excludeId)
    fun cxOf(id: Int): Int = touch.cxOf(id)
    fun cyOf(id: Int): Int = touch.cyOf(id)

    private fun index(id: Int): Int {
        for (i in 0 until size) if (ids[i] == id) return i
        return -1
    }

    private fun header(i: Int) = i >= 0 && ys[i] == Cart.HEADER / 2 &&
        TargetId.kind(ids[i]) == TargetId.KIND_HEADER && TargetId.modId(ids[i]) == 0
    internal fun isHeader(id: Int) = header(index(id))
    internal fun isPinned(id: Int) = index(id) >= pinnedStart
    internal fun focusX(id: Int): Int = xs[index(id)]
    internal fun focusY(id: Int): Int = ys[index(id)]

    private fun visible(i: Int): Boolean {
        if (i < 0 || xs[i] !in 0 until vp.viewW || (i < pinnedStart && xs[i] >= scrollRight)) return false
        if (TargetId.kind(ids[i]) == TargetId.KIND_HEADER && TargetId.modId(ids[i]) == 0)
            return ys[i] in 0 until vp.viewH
        return ys[i] in Cart.HEADER until bottom
    }

    internal fun isVisible(id: Int) = visible(index(id))

    private fun nearestHeader(x: Int): Int {
        var best = -1
        var distance = Int.MAX_VALUE
        for (i in 0 until size) if (header(i) && visible(i)) {
            val d = abs(xs[i] - x)
            if (d < distance) {
                best = ids[i]
                distance = d
            }
        }
        return best
    }

    fun firstId(): Int {
        for (i in 0 until size) if (!header(i) && visible(i)) return ids[i]
        return nearestHeader(0)
    }

    /** A module may replace the usual first dial with a switch, sequencer or another panel. */
    internal fun restoreFocus(previous: Int): Int {
        if (isVisible(previous)) return previous
        val mod = TargetId.modId(previous)
        if (previous > 0 && mod in 1 until 0xFE00) {
            var title = -1
            for (i in 0 until size) if (TargetId.modId(ids[i]) == mod && visible(i)) {
                if (TargetId.kind(ids[i]) != TargetId.KIND_HEADER) return ids[i]
                title = ids[i]
            }
            if (title > 0) return title
        }
        return firstId()
    }

    fun moveSpatial(currentId: Int, dx: Int, dy: Int): Int {
        val from = index(currentId)
        if (from < 0) return if (dy < 0) nearestHeader(0) else firstId()
        val inHeader = header(from)
        if (inHeader && dy < 0) return currentId
        val alongBar = inHeader && dy == 0
        var best = -1
        var score = Int.MAX_VALUE
        for (i in 0 until size) {
            if (i == from || header(i) != alongBar) continue
            // DOWN returns from a fixed bar to a control that's actually in view. Within the
            // rack we may also move to a partially drawn module and pan it into view.
            if (inHeader && !visible(i)) continue
            val x = xs[i] - xs[from]
            val y = ys[i] - ys[from]
            val along = x * dx + y * dy
            if (along <= 3) continue
            val cost = 10 * along + 23 * abs(x * dy - y * dx)
            if (cost < score) {
                score = cost
                best = ids[i]
            }
        }
        if (best < 0 && !inHeader && dy < 0) best = nearestHeader(xs[from])
        return if (best >= 0) best else currentId
    }
}
