package org.patchcart.cartridge

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Whole-pixel Cartridge software canvas.
 * Draws into a reused ARGB [IntArray] and flushes once via [CartSurface.blitPixels].
 * Supports integer zoom steps ([zoomOutSteps]) so large modular racks zoom out cleanly without blur.
 */
class Px(private val surface: CartSurface) {
    var k: Int = 1
        private set
    var w: Int = 0
        private set
    var h: Int = 0
        private set
    private var ox: Float = 0f
    private var oy: Float = 0f

    var full: Boolean = true
        private set
    var blink: Int = 0
        private set

    private var buffer = IntArray(0)

    // Clip rectangle in canvas coordinates (for rack scrolling viewports)
    private var clipX0 = 0
    private var clipY0 = 0
    private var clipX1 = 0
    private var clipY1 = 0

    fun begin(width: Int, height: Int, zoomOutSteps: Int = 0, full: Boolean = true, nowMs: Long = 0L, blinking: Boolean = true) {
        var scale = 1
        while (width / (scale + 1) >= Cart.MIN_WIDTH && height / (scale + 1) >= Cart.MIN_HEIGHT) scale++
        scale = (scale - zoomOutSteps).coerceAtLeast(1)
        k = scale
        w = (width / scale).coerceAtLeast(1)
        h = (height / scale).coerceAtLeast(1)
        ox = ((width - w * scale) / 2).toFloat()
        oy = ((height - h * scale) / 2).toFloat()
        this.full = full
        blink = if (full && blinking) ((nowMs / 400L) % 2L).toInt() else 0
        if (buffer.size != w * h) buffer = IntArray(w * h) else buffer.fill(Cart.NIGHT)
        resetClip()
    }

    fun setClip(x: Int, y: Int, cw: Int, ch: Int) {
        clipX0 = x.coerceIn(0, w)
        clipY0 = y.coerceIn(0, h)
        clipX1 = (x + cw).coerceIn(clipX0, w)
        clipY1 = (y + ch).coerceIn(clipY0, h)
    }

    fun resetClip() {
        clipX0 = 0; clipY0 = 0; clipX1 = w; clipY1 = h
    }

    fun end() {
        surface.blitPixels(buffer, w, h, ox, oy, k)
    }

    fun lx(physX: Float): Int = ((physX - ox) / k).toInt()
    fun ly(physY: Float): Int = ((physY - oy) / k).toInt()

    fun rect(x: Int, y: Int, rw: Int, rh: Int, color: Int) {
        if (rw <= 0 || rh <= 0) return
        val x0 = x.coerceAtLeast(clipX0)
        val x1 = (x + rw).coerceAtMost(clipX1)
        val y0 = y.coerceAtLeast(clipY0)
        val y1 = (y + rh).coerceAtMost(clipY1)
        if (x0 >= x1 || y0 >= y1) return
        val alpha = color ushr 24
        if (alpha == 0) return
        if (alpha == 255) {
            for (row in y0 until y1) {
                val base = row * w
                buffer.fill(color, base + x0, base + x1)
            }
        } else {
            val inv = 255 - alpha
            val sr = (color ushr 16) and 0xFF
            val sg = (color ushr 8) and 0xFF
            val sb = color and 0xFF
            for (row in y0 until y1) {
                val base = row * w
                for (col in x0 until x1) {
                    val dst = buffer[base + col]
                    val dr = (dst ushr 16) and 0xFF
                    val dg = (dst ushr 8) and 0xFF
                    val db = dst and 0xFF
                    val r = (sr * alpha + dr * inv) / 255
                    val g = (sg * alpha + dg * inv) / 255
                    val b = (sb * alpha + db * inv) / 255
                    buffer[base + col] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
    }

    fun text(s: String, x: Int, y: Int, color: Int, scale: Int = 1) {
        var cx = x
        for (i in s.indices) {
            val ch = s[i]
            if (ch != ' ') {
                val runs = CartFont.runs(ch)
                for (r in runs.indices) {
                    val run = runs[r]
                    rect(cx + ((run shr 4) and 15) * scale, y + (run shr 8) * scale, (run and 15) * scale, scale, color)
                }
            }
            cx += CartFont.ADVANCE * scale
        }
    }

    fun textWidth(s: String, scale: Int = 1): Int = CartFont.width(s, scale)
    fun textCenter(s: String, cx: Int, y: Int, color: Int, scale: Int = 1) = text(s, cx - textWidth(s, scale) / 2, y, color, scale)
    fun textRight(s: String, right: Int, y: Int, color: Int, scale: Int = 1) = text(s, right - textWidth(s, scale), y, color, scale)

    // ---- Shared Cartridge primitives -----------------------------------------

    fun frame(x: Int, y: Int, fw: Int, fh: Int, fill: Int = Cart.DUSK, edge: Int = Cart.SLATE) {
        rect(x, y, fw, fh, Cart.INK)
        rect(x + 1, y + 1, fw - 2, fh - 2, edge)
        rect(x + 2, y + 2, fw - 3, fh - 3, Cart.DEEP)
        rect(x + 2, y + 2, fw - 4, fh - 4, fill)
    }

    fun cap(x: Int, y: Int, label: String, color: Int): Int {
        val cw = textWidth(label) + 4
        rect(x + 1, y, cw - 2, 9, color)
        rect(x, y + 1, cw, 7, color)
        text(label, x + 2, y + 1, Cart.INK)
        return cw
    }

    fun corners(x: Int, y: Int, cw: Int, ch: Int, color: Int) {
        rect(x, y, 4, 1, color); rect(x, y, 1, 4, color)
        rect(x + cw - 4, y, 4, 1, color); rect(x + cw - 1, y, 1, 4, color)
        rect(x, y + ch - 1, 4, 1, color); rect(x, y + ch - 4, 1, 4, color)
        rect(x + cw - 4, y + ch - 1, 4, 1, color); rect(x + cw - 1, y + ch - 4, 1, 4, color)
    }

    fun cursor(x: Int, y: Int, cw: Int, ch: Int, held: Boolean) =
        corners(x - blink, y - blink, cw + 2 * blink, ch + 2 * blink, if (held) Cart.WHITE else Cart.GOLD)

    fun button(x: Int, y: Int, bw: Int, bh: Int, label: String, lit: Boolean, accent: Int, focused: Boolean, held: Boolean) {
        rect(x, y, bw, bh, Cart.INK)
        rect(x + 1, y + 1, bw - 2, bh - 2, if (lit) accent else Cart.DEEP)
        rect(x + 1, y + bh - 2, bw - 2, 1, if (lit) Cart.DEEP else Cart.BAR)
        val tc = if (lit) Cart.INK else if (focused) (if (held) Cart.WHITE else Cart.GOLD) else Cart.BONE
        textCenter(label, x + bw / 2, y + (bh - CartFont.HEIGHT) / 2, tc)
        if (focused) cursor(x - 1, y - 1, bw + 2, bh + 2, held)
    }

    fun disc(cx: Int, cy: Int, radius: Int, color: Int) {
        val r = radius.coerceIn(0, MAX_RADIUS)
        val half = halves(r)
        for (dy in -r..r) {
            val hw = half[abs(dy)]
            rect(cx - hw, cy + dy, 2 * hw + 1, 1, color)
        }
    }

    fun ring(cx: Int, cy: Int, radius: Int, color: Int) {
        val r = radius.coerceIn(0, MAX_RADIUS)
        val half = halves(r)
        for (dy in -r..r) {
            val hw = half[abs(dy)]
            val inner = half[abs(dy) + 1]
            if (inner < 0) {
                rect(cx - hw, cy + dy, 2 * hw + 1, 1, color)
            } else {
                val run = (hw - inner).coerceAtLeast(1)
                rect(cx - hw, cy + dy, run, 1, color)
                rect(cx + hw - run + 1, cy + dy, run, 1, color)
            }
        }
    }

    fun line(x0: Int, y0: Int, x1: Int, y1: Int, color: Int, thick: Int = 1) {
        var cx = x0
        var cy = y0
        val dx = abs(x1 - x0)
        val dy = abs(y1 - y0)
        val sx = if (x0 < x1) 1 else -1
        val sy = if (y0 < y1) 1 else -1
        var err = dx - dy
        while (true) {
            rect(cx, cy, thick, thick, color)
            if (cx == x1 && cy == y1) break
            val e2 = 2 * err
            if (e2 > -dy) { err -= dy; cx += sx }
            if (e2 < dx) { err += dx; cy += sy }
        }
    }

    fun dial(cx: Int, cy: Int, r: Int, normVal: Float, accent: Int, focused: Boolean, held: Boolean, flashAmt: Float) {
        val pos = (normVal.coerceIn(0f, 1f) * 100f).roundToInt()
        val lit = (normVal.coerceIn(0f, 1f) * 11f).roundToInt()
        val reach = r + 4
        for (i in 0..10) {
            val tx = cx + (DIAL_COS[i * 10] * reach).roundToInt()
            val ty = cy + (DIAL_SIN[i * 10] * reach).roundToInt()
            val big = i % 5 == 0
            val isLit = i < lit || (i == 0 && normVal > 0.01f)
            val col = if (isLit) (if (flashAmt > 0.2f && i == lit - 1) Cart.WHITE else accent) else Cart.SLATE
            rect(tx - 1, ty - 1, if (big) 3 else 2, if (big) 3 else 2, col)
        }
        disc(cx, cy + 2, r, Cart.INK)
        disc(cx, cy, r, if (flashAmt > 0.25f) Cart.WHITE else Cart.INK)
        disc(cx, cy, r - 1, if (focused) Cart.FOG else Cart.SLATE)
        disc(cx, cy + 1, r - 2, if (focused) Cart.DEEP else Cart.BAND)
        disc(cx, cy, r - 2, if (focused) Cart.SLATE else Cart.DEEP)

        val c = DIAL_COS[pos]
        val s = DIAL_SIN[pos]
        val inner = r * 0.22f
        val outer = r - 1.8f
        val ptrColor = if (held || flashAmt > 0.2f) Cart.WHITE else if (focused) Cart.GOLD else Cart.BONE
        line(
            cx + (c * inner).roundToInt(), cy + (s * inner).roundToInt(),
            cx + (c * outer).roundToInt(), cy + (s * outer).roundToInt(),
            ptrColor, 2,
        )
        if (full && flashAmt > 0.1f) {
            for (i in 0..2) {
                val ang = i * 2.1f + flashAmt * 2.5f
                val dist = r + 5f + (1f - flashAmt) * 5f
                rect(cx + (cos(ang) * dist).roundToInt(), cy + (sin(ang) * dist).roundToInt(), 1, 1, Cart.GOLD)
            }
        }
        if (focused) cursor(cx - r - 6, cy - r - 6, (r + 6) * 2 + 1, (r + 6) * 2 + 1, held)
    }

    /**
     * Eurorack patch jack with output plate contrast and bipolar voltage LED (-10V..+10V).
     */
    fun jack(
        cx: Int, cy: Int, color: Int, isOutput: Boolean, plugged: Boolean,
        signalVolts: Float, focused: Boolean, pendingSource: Boolean, snapTarget: Boolean,
    ) {
        if (isOutput) {
            rect(cx - 6, cy - 6, 13, 13, Cart.INK)
            rect(cx - 5, cy - 5, 11, 11, Cart.mix(Cart.BAND, color, 0.22f))
        }
        disc(cx, cy, 4, Cart.INK)
        ring(cx, cy, 3, if (snapTarget) Cart.WHITE else if (pendingSource) Cart.GOLD else color)
        disc(cx, cy, 2, Cart.NIGHT)
        if (plugged) rect(cx - 1, cy - 1, 3, 3, color)

        val norm = (signalVolts / 5.0f).coerceIn(-1f, 1f)
        val mag = abs(norm)
        val ledCol = when {
            mag <= 0.06f -> Cart.BAND
            norm >= 0f -> Cart.mix(Cart.DEEP, Cart.lane(0), mag)
            else -> Cart.mix(Cart.DEEP, Cart.ERROR, mag)
        }
        rect(cx + 4, cy - 5, 2, 2, ledCol)
        if (focused || snapTarget) cursor(cx - 7, cy - 7, 15, 15, pendingSource || snapTarget)
    }

    /**
     * Pixel-art catenary patch cable with subtle ink shadow, dim/hide opacity, and optional signal pulse.
     */
    fun cable(x0: Int, y0: Int, x1: Int, y1: Int, color: Int, sagPx: Float, alpha: Int, pulsePhase: Float) {
        if (alpha <= 0) return
        val mx = (x0 + x1) * 0.5f
        val dist = hypot((x1 - x0).toDouble(), (y1 - y0).toDouble()).toFloat()
        val drop = sagPx + minOf(52f, dist * 0.26f + 10f)
        val my = maxOf(y0, y1) + drop

        val shadowCol = Cart.withAlpha(Cart.INK, (alpha * 7) / 10)
        val wireCol = Cart.withAlpha(color, alpha)
        val steps = 22

        var px = x0; var py = y0
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            val u = 1f - t
            val nx = (u * u * x0 + 2f * u * t * mx + t * t * x1).roundToInt()
            val ny = (u * u * y0 + 2f * u * t * my + t * t * y1).roundToInt()
            line(px, py + 1, nx, ny + 1, shadowCol, 2)
            px = nx; py = ny
        }
        px = x0; py = y0
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            val u = 1f - t
            val nx = (u * u * x0 + 2f * u * t * mx + t * t * x1).roundToInt()
            val ny = (u * u * y0 + 2f * u * t * my + t * t * y1).roundToInt()
            line(px, py, nx, ny, wireCol, 2)
            px = nx; py = ny
        }
        if (full && alpha >= 200 && pulsePhase >= 0f) {
            val t = pulsePhase % 1f
            val u = 1f - t
            val sx = (u * u * x0 + 2f * u * t * mx + t * t * x1).roundToInt()
            val sy = (u * u * y0 + 2f * u * t * my + t * t * y1).roundToInt()
            rect(sx, sy, 2, 2, Cart.WHITE)
        }
        rect(x0 - 2, y0 - 2, 5, 5, Cart.INK); rect(x0 - 1, y0 - 1, 3, 3, color)
        rect(x1 - 2, y1 - 2, 5, 5, Cart.INK); rect(x1 - 1, y1 - 1, 3, 3, color)
    }

    private companion object {
        const val MAX_RADIUS = 48
        val DIAL_COS = FloatArray(101) { cos((135.0 + it * 2.7) * PI / 180.0).toFloat() }
        val DIAL_SIN = FloatArray(101) { sin((135.0 + it * 2.7) * PI / 180.0).toFloat() }
        val discCache = arrayOfNulls<IntArray>(MAX_RADIUS + 2)

        fun halves(r: Int): IntArray {
            discCache[r]?.let { return it }
            val edge = (r + 0.5) * (r + 0.5)
            return IntArray(r + 2) { dy -> if (dy > r) -1 else sqrt(edge - dy * dy).toInt() }.also { discCache[r] = it }
        }
    }
}

/**
 * Zero-allocation hit & spatial-focus target registry built during drawing.
 */
class HitMap {
    private var ids = IntArray(128)
    private var xs = IntArray(128)
    private var ys = IntArray(128)
    private var ws = IntArray(128)
    private var hs = IntArray(128)
    private var cxs = IntArray(128)
    private var cys = IntArray(128)
    private var kinds = IntArray(128)
    var count: Int = 0
        private set

    fun clear() { count = 0 }

    fun add(id: Int, kind: Int, x: Int, y: Int, w: Int, h: Int, cx: Int = x + w / 2, cy: Int = y + h / 2) {
        if (count == ids.size) {
            val n = ids.size * 2
            ids = ids.copyOf(n); xs = xs.copyOf(n); ys = ys.copyOf(n); ws = ws.copyOf(n)
            hs = hs.copyOf(n); cxs = cxs.copyOf(n); cys = cys.copyOf(n); kinds = kinds.copyOf(n)
        }
        val i = count++
        ids[i] = id; kinds[i] = kind; xs[i] = x; ys[i] = y; ws[i] = w; hs[i] = h; cxs[i] = cx; cys[i] = cy
    }

    fun at(x: Int, y: Int): Int {
        for (i in count - 1 downTo 0) {
            if (x >= xs[i] && x < xs[i] + ws[i] && y >= ys[i] && y < ys[i] + hs[i]) return ids[i]
        }
        return -1
    }

    fun kindOf(id: Int): Int {
        val i = indexOf(id); return if (i < 0) -1 else kinds[i]
    }
    fun cxOf(id: Int): Int {
        val i = indexOf(id); return if (i < 0) 0 else cxs[i]
    }
    fun cyOf(id: Int): Int {
        val i = indexOf(id); return if (i < 0) 0 else cys[i]
    }

    /** Finds nearest target of [kindFilter] (or any if < 0) within [maxRadius] px. */
    fun nearest(x: Int, y: Int, maxRadius: Int, kindFilter: Int = -1, excludeId: Int = -1): Int {
        var best = -1
        var bestDist2 = maxRadius * maxRadius
        for (i in 0 until count) {
            if (ids[i] == excludeId) continue
            if (kindFilter >= 0 && kinds[i] != kindFilter) continue
            val dx = cxs[i] - x
            val dy = cys[i] - y
            val d2 = dx * dx + dy * dy
            if (d2 <= bestDist2) { bestDist2 = d2; best = ids[i] }
        }
        return best
    }

    /** Spatial D-pad cursor snap in direction ([dx], [dy]). */
    fun moveSpatial(currentId: Int, dx: Int, dy: Int): Int {
        if (count == 0) return -1
        val cur = indexOf(currentId).let { if (it < 0) 0 else it }
        val sx = cxs[cur]; val sy = cys[cur]
        var best = -1
        var bestScore = Float.POSITIVE_INFINITY
        for (i in 0 until count) {
            if (i == cur) continue
            val vx = (cxs[i] - sx).toFloat()
            val vy = (cys[i] - sy).toFloat()
            val along = vx * dx + vy * dy
            if (along <= 3f) continue
            val perp = abs(vx * dy - vy * dx)
            val score = along + perp * 2.3f
            if (score < bestScore) { bestScore = score; best = ids[i] }
        }
        return if (best >= 0) best else ids[cur]
    }

    fun firstId(): Int = if (count > 0) ids[0] else -1

    private fun indexOf(id: Int): Int {
        for (i in 0 until count) if (ids[i] == id) return i
        return -1
    }
}
