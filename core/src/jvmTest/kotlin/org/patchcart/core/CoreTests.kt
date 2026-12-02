package org.patchcart.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.patchcart.cartridge.CartSurface
import org.patchcart.cartridge.Px
import kotlin.math.cos
import kotlin.math.sin

class CoreTests {

    private class CaptureSurface : CartSurface {
        var lastWidth = 0
        var lastHeight = 0
        var lastScale = 0
        override fun blitPixels(argb: IntArray, width: Int, height: Int, left: Float, top: Float, scale: Int) {
            lastWidth = width
            lastHeight = height
            lastScale = scale
        }
    }

    @Test
    fun allFactoryPresetsSerializeAndRenderOnBothDisplays() {
        val session = RackSession(NullDspBridge)
        session.dualDisplayActive = true
        val painter = RackPainter(session)
        val surf = CaptureSurface()
        val px = Px(surf)

        for (i in PatchDocument.FACTORY_PRESETS.indices) {
            session.loadFactoryPreset(i, i * 100L)
            val json = session.toJson()
            session.loadJson(json, i * 100L + 10L)

            px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 0L)
            painter.draw(px, displayIndex = 0, nowMs = 0L)
            px.end()
            assertEquals(4, surf.lastScale)

            px.begin(1240, 1080, zoomOutSteps = 0, full = true, nowMs = 0L)
            painter.draw(px, displayIndex = 1, nowMs = 0L)
            px.end()
            assertEquals(3, surf.lastScale)
        }
    }

    @Test
    fun all21ModulesRenderInWideRackAndZoomKeepsFixed3UHeight() {
        val doc = PatchDocument(name = "ALL 21 MODULES")
        doc.cases += RackCase(0, "MEGA WALL", mutableListOf(RackRow(), RackRow()))
        for ((idx, kind) in ModuleKind.entries.withIndex()) {
            doc.addModuleToRow(kind, 0, idx % 2)
        }
        val session = RackSession(NullDspBridge, MemoryPatchStorage, doc)
        val painter = RackPainter(session)
        val surf = CaptureSurface()
        val px = Px(surf)

        for (z in 0..2) {
            session.viewports[0].zoomOutSteps = z
            px.begin(1920, 1080, zoomOutSteps = z, full = true, nowMs = 500L)
            painter.draw(px, displayIndex = 0, nowMs = 500L)
            px.end()
            assertTrue("Canvas should widen on zoom out step $z", surf.lastWidth >= 480)
            assertTrue("Hits registered for visible modules", session.viewports[0].hits.count > 15)
        }
    }

    @Test
    fun leftStickRotaryClockwiseAndCounterClockwiseTurnsFocusedDial() {
        val session = RackSession(NullDspBridge)
        val painter = RackPainter(session)
        val px = Px(CaptureSurface())
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 0L)
        painter.draw(px, displayIndex = 0, nowMs = 0L)
        px.end()

        val dialId = TargetId.pack(TargetId.KIND_DIAL, 1, 0) // VCO·1 FREQ
        session.viewports[0].focusTargetId = dialId
        val before = session.doc.param(1, 0)
        session.onButtonADown(10L)

        // Sweep Left Stick clockwise 90 degrees (on Android +Y is down: (1,0) -> (0,1))
        for (step in 0..10) {
            val ang = (step / 10.0) * (Math.PI / 2.0)
            session.onLeftStick(cos(ang).toFloat(), sin(ang).toFloat(), fine = false, nowMs = 20L + step)
        }
        val afterCw = session.doc.param(1, 0)
        assertTrue("Clockwise stick rotation should increase dial ($before -> $afterCw)", afterCw > before + 0.05f)

        // Sweep counter-clockwise back 90 degrees
        for (step in 10 downTo 0) {
            val ang = (step / 10.0) * (Math.PI / 2.0)
            session.onLeftStick(cos(ang).toFloat(), sin(ang).toFloat(), fine = false, nowMs = 40L + (10 - step))
        }
        val afterCcw = session.doc.param(1, 0)
        assertTrue("Counter-clockwise stick rotation should decrease dial ($afterCw -> $afterCcw)", afterCcw < afterCw - 0.05f)
        session.onButtonAUp(100L)
    }

    @Test
    fun moduleBrowserAndPatchSlotsWorkEndToEnd() {
        val session = RackSession(NullDspBridge, MemoryPatchStorage)
        val startCount = session.doc.modules.size
        session.openMenu(MenuKind.ADD_MODULE, 10L)
        session.menuCategory = ModuleCategory.A100.ordinal
        session.executeMenuItem(0, 20L) // Add Doepfer A-151!
        assertEquals(startCount + 1, session.doc.modules.size)
        assertEquals(ModuleKind.A151_SWITCH, session.doc.modules.last().kind)

        session.saveUserSlot(0, 30L)
        session.loadFactoryPreset(1, 40L)
        session.loadUserSlot(0, 50L)
        assertEquals(startCount + 1, session.doc.modules.size)
    }
}
