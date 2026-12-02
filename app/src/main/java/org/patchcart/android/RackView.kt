package org.patchcart.android

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import org.patchcart.cartridge.Px
import org.patchcart.core.RackPainter
import org.patchcart.core.RackSession

/**
 * Renders one [org.patchcart.core.RackViewport] at 60 fps using Cartridge whole-pixel integer scaling.
 */
class RackView(
    context: Context,
    private val session: RackSession,
    private val painter: RackPainter,
    private val displayIndex: Int,
    private val batteryProvider: () -> Int,
) : View(context) {

    private val surface = AndroidCartSurface()
    private val px = Px(surface)
    private var running = false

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
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        postOnAnimation(frameTick)
    }

    override fun onDetachedFromWindow() {
        running = false
        removeCallbacks(frameTick)
        surface.release()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        val now = SystemClock.uptimeMillis()
        val vp = session.viewports[displayIndex]
        surface.canvas = canvas
        px.begin(width, height, zoomOutSteps = vp.zoomOutSteps, full = session.fullJuice, nowMs = now)
        painter.draw(px, displayIndex, now, batteryProvider())
        px.end()
        surface.canvas = null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val now = SystemClock.uptimeMillis()
        val lx = px.lx(event.x)
        val ly = px.ly(event.y)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                session.onTouchDown(displayIndex, lx, ly, event.y, now)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                session.onTouchMove(displayIndex, lx, ly, event.y, now)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                session.onTouchUp(displayIndex, lx, ly, now)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
