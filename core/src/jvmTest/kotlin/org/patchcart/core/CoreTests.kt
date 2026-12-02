package org.patchcart.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.patchcart.cartridge.CartSurface
import org.patchcart.cartridge.Px

class CoreTests {

    private class CaptureSurface : CartSurface {
        var lastWidth = 0
        var lastHeight = 0
        var lastScale = 0
        var pixels = IntArray(0)
        override fun blitPixels(argb: IntArray, width: Int, height: Int, left: Float, top: Float, scale: Int) {
            lastWidth = width
            lastHeight = height
            lastScale = scale
            pixels = argb.copyOf()
        }
    }

    @Test
    fun defaultPatchSerializesRoundTrip() {
        val session = RackSession(NullDspBridge)
        val json = session.toJson()
        val session2 = RackSession(NullDspBridge)
        session2.loadJson(json, 100L)
        assertEquals(session.doc.modules.size, session2.doc.modules.size)
        assertEquals(session.doc.cables.size, session2.doc.cables.size)
        assertEquals(session.doc.cases.size, session2.doc.cases.size)
    }

    @Test
    fun thorDualDisplayRendersCrispCanvasAndSpatialCursorMoves() {
        val session = RackSession(NullDspBridge)
        session.dualDisplayActive = true
        val painter = RackPainter(session)

        val topSurf = CaptureSurface()
        val topPx = Px(topSurf)
        topPx.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 0L)
        painter.draw(topPx, displayIndex = 0, nowMs = 0L)
        topPx.end()

        assertEquals(4, topSurf.lastScale)
        assertEquals(480, topSurf.lastWidth)
        assertEquals(270, topSurf.lastHeight)
        assertTrue("Top display should register interactive targets", session.viewports[0].hits.count > 20)

        // Test integer zoom-out step (k=4 -> k=3 -> 640x360 canvas)
        session.cycleZoom(0, 100L)
        topPx.begin(1920, 1080, zoomOutSteps = session.viewports[0].zoomOutSteps, full = true, nowMs = 100L)
        painter.draw(topPx, displayIndex = 0, nowMs = 100L)
        topPx.end()
        assertEquals(3, topSurf.lastScale)
        assertEquals(640, topSurf.lastWidth)

        // Spatial D-pad movement
        session.viewports[0].focusTargetId = session.viewports[0].hits.firstId()
        val start = session.viewports[0].focusTargetId
        session.onDpad(1, 0, fine = false, nowMs = 200L)
        assertTrue("D-pad right should snap to another control", session.viewports[0].focusTargetId != start)
    }
}
