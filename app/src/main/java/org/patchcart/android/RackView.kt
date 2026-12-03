package org.patchcart.android

import android.content.Context
import android.graphics.Canvas
import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import org.cartridgeui.Cart
import org.cartridgeui.Px
import org.cartridgeui.android.AndroidCartSurface
import org.patchcart.core.RackPainter
import org.patchcart.core.RackSession
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Renders one [org.patchcart.core.RackViewport] at 60 fps using Cartridge whole-pixel integer scaling.
 * Supports full phone/tablet multi-touch gestures:
 * - 1 finger: dial drag (+ sideways fine-tune, double-tap reset), jack drag/tap, long-press jack unplug / title edit
 * - 2 fingers: drag anywhere to pan rack + pinch to step integer zoom
 * - 3 fingers hold: peek Touch Gestures help overlay
 */
class RackView(
    context: Context,
    private val session: RackSession,
    private val painter: RackPainter,
    private val displayIndex: Int,
    private val batteryProvider: () -> Int,
    private val onTouchActiveChanged: ((Boolean) -> Unit)? = null,
) : View(context) {

    private val surface = AndroidCartSurface()
    private val px = Px(surface)
    private var running = false

    // Safe area insets (camera punch-hole / display cutout on phones like Z Fold 8 / S25)
    private var safeLeft = 0
    private var safeTop = 0
    private var safeRight = 0
    private var safeBottom = 0

    // Multi-touch gesture tracking
    private var multiTouchActive = false
    private var threeFingerHeld = false
    private var prevMidX = 0f
    private var prevMidY = 0f
    private var prevPinchDist = 0f
    private var pinchAccum = 0f

    // Single-finger long-press detector (320 ms on jack -> unplug, on title -> edit module)
    private var lpDownPhysX = 0f
    private var lpDownPhysY = 0f
    private var lpDownLx = 0
    private var lpDownLy = 0
    private var lpFired = false
    private val longPressTask = Runnable {
        lpFired = session.onTouchLongPress(displayIndex, lpDownLx, lpDownLy, SystemClock.uptimeMillis())
        if (lpFired) invalidate()
    }

    private val frameTick = object : Runnable {
        override fun run() {
            if (!running) return
            if (displayIndex == 0) session.refreshTelemetry()
            invalidate()
            postOnAnimation(this)
        }
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Suppress Android's green/teal OS focus outline so ONLY our Cartridge active-screen gold border renders!
            defaultFocusHighlightEnabled = false
        }
        setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val cut = insets.displayCutout
                safeLeft = cut?.safeInsetLeft ?: 0
                safeTop = cut?.safeInsetTop ?: 0
                safeRight = cut?.safeInsetRight ?: 0
                safeBottom = cut?.safeInsetBottom ?: 0
            }
            insets
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestApplyInsets()
        running = true
        postOnAnimation(frameTick)
    }

    override fun onDetachedFromWindow() {
        running = false
        removeCallbacks(frameTick)
        removeCallbacks(longPressTask)
        surface.release()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val availW = (width - safeLeft - safeRight).coerceAtLeast(1)
        val availH = (height - safeTop - safeBottom).coerceAtLeast(1)
        if (availW <= 1 || availH <= 1) return

        val now = SystemClock.uptimeMillis()
        val vp = session.viewports[displayIndex]
        var baseScale = 1
        while (availW / (baseScale + 1) >= Cart.MIN_WIDTH && availH / (baseScale + 1) >= Cart.MIN_HEIGHT) baseScale++
        vp.maxZoomOutSteps = (baseScale - 1).coerceAtLeast(0)
        vp.zoomOutSteps = vp.zoomOutSteps.coerceIn(0, vp.maxZoomOutSteps)
        canvas.save()
        canvas.translate(safeLeft.toFloat(), safeTop.toFloat())
        surface.canvas = canvas
        px.begin(availW, availH, zoomOutSteps = vp.zoomOutSteps, full = session.fullJuice, nowMs = now)
        painter.draw(px, displayIndex, now, batteryProvider())
        px.end()
        surface.canvas = null
        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val now = SystemClock.uptimeMillis()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> onTouchActiveChanged?.invoke(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> onTouchActiveChanged?.invoke(false)
        }
        val count = event.pointerCount

        // 3-finger hold -> Touch Gestures cheat sheet
        if (count >= 3 && (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN || event.actionMasked == MotionEvent.ACTION_MOVE)) {
            removeCallbacks(longPressTask)
            multiTouchActive = true
            if (!threeFingerHeld) {
                threeFingerHeld = true
                session.onThreeFingerHold(true, now)
                invalidate()
            }
            return true
        }
        if (threeFingerHeld && (event.actionMasked == MotionEvent.ACTION_POINTER_UP || event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL)) {
            if (count <= 3) {
                threeFingerHeld = false
                session.onThreeFingerHold(false, now)
                invalidate()
            }
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                multiTouchActive = false
            }
            return true
        }

        // 2-finger pan + pinch integer zoom
        if (count == 2) {
            removeCallbacks(longPressTask)
            val x0 = event.getX(0); val y0 = event.getY(0)
            val x1 = event.getX(1); val y1 = event.getY(1)
            val midX = (x0 + x1) * 0.5f
            val midY = (y0 + y1) * 0.5f
            val dist = hypot((x1 - x0).toDouble(), (y1 - y0).toDouble()).toFloat()
            if (!multiTouchActive || event.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
                multiTouchActive = true
                session.cancelActiveTouchDrags()
                prevMidX = midX; prevMidY = midY
                prevPinchDist = dist
                pinchAccum = 0f
            } else if (event.actionMasked == MotionEvent.ACTION_MOVE) {
                val dxLog = ((midX - prevMidX) / px.k.coerceAtLeast(1)).toInt()
                val dyLog = ((midY - prevMidY) / px.k.coerceAtLeast(1)).toInt()
                if (dxLog != 0 || dyLog != 0) {
                    session.onTwoFingerPan(displayIndex, dxLog, dyLog)
                    prevMidX = midX; prevMidY = midY
                }
                val dDist = dist - prevPinchDist
                prevPinchDist = dist
                pinchAccum += dDist
                if (pinchAccum > 110f) {
                    session.onPinchZoom(displayIndex, -1, now) // pinch out -> zoom in
                    pinchAccum = 0f
                } else if (pinchAccum < -110f) {
                    session.onPinchZoom(displayIndex, +1, now) // pinch in -> zoom out
                    pinchAccum = 0f
                }
                invalidate()
            }
            return true
        }

        if (multiTouchActive) {
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                multiTouchActive = false
            }
            return true
        }

        // Single-finger interaction
        val adjX = event.x - safeLeft
        val adjY = event.y - safeTop
        val lx = px.lx(adjX)
        val ly = px.ly(adjY)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lpFired = false
                lpDownPhysX = adjX; lpDownPhysY = adjY
                lpDownLx = lx; lpDownLy = ly
                removeCallbacks(longPressTask)
                postDelayed(longPressTask, 320L)
                session.onTouchDown(displayIndex, lx, ly, adjX, adjY, now)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(adjX - lpDownPhysX) > 16f || abs(adjY - lpDownPhysY) > 16f) {
                    removeCallbacks(longPressTask)
                }
                if (!lpFired) {
                    session.onTouchMove(displayIndex, lx, ly, adjX, adjY, now)
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressTask)
                if (!lpFired) {
                    session.onTouchUp(displayIndex, lx, ly, now)
                }
                lpFired = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
