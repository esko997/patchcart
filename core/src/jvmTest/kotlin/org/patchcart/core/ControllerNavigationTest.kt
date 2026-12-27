package org.patchcart.core

import org.cartridgeui.CartSurface
import org.cartridgeui.Cart
import org.cartridgeui.Px
import org.junit.Assert.*
import org.junit.Test

/** Exercise the rendered rack, lower deck and modal menus through handheld input sequences. */
class ControllerNavigationTest {
    private class Duo {
        private val storage = object : PatchStorage {
            override fun saveSlot(slot: Int, json: String) = false
            override fun loadSlot(slot: Int): String? = null
            override fun slotExists(slot: Int) = false
        }
        val session = RackSession(NullDspBridge, storage).apply {
            gamepadConnected = true
            dualDisplayActive = true
            isTouchDevice = true
            onCopyToClipboard = { _, _ -> true }
            onReadFromClipboard = { null }
            onSharePatch = { _, _ -> }
            onImportPatchRequested = {}
        }
        private val painter = RackPainter(session)
        private val screens = Array(2) { Px(object : CartSurface {
            override fun blitPixels(argb: IntArray, width: Int, height: Int, left: Float, top: Float, scale: Int) {}
        }) }
        var now = 100L
        val vp get() = session.activeViewport()

        fun paint() {
            now += 32L
            for (i in 0..1) {
                val px = screens[i]
                px.begin(if (i == 0) 1920 else 1280, if (i == 0) 1080 else 960, 0, true, now)
                painter.draw(px, i, now)
                px.end()
            }
        }
        fun open(kind: MenuKind) { session.openMenu(kind, now); paint() }
        fun dir(dx: Int = 0, dy: Int = 0) { session.onDpad(dx, dy, false, now); paint() }
        fun a() { session.onButtonADown(now); session.onButtonAUp(now + 8); paint() }
        fun header(button: Int) = TargetId.pack(TargetId.KIND_HEADER, 0, button)
        fun assertOnScreen(id: Int) {
            assertTrue("outside width: $id", vp.hits.cxOf(id) in 1 until vp.viewW)
            assertTrue("outside height: $id", vp.hits.cyOf(id) in 1 until vp.viewH - Cart.FOOTER)
        }
        fun visibleRow() {
            val id = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, session.menuCursor)
            assertEquals("visible selection on display ${session.activeDisplay}", id, vp.hits.at(vp.hits.cxOf(id), vp.hits.cyOf(id)))
        }
    }

    @Test fun firstUpAndAOnWelcomeStartsUnpatched() = with(Duo()) {
        assertTrue(session.maybeShowWelcome(now))
        paint()
        dir(dy = -1)
        assertEquals(2, session.menuCursor)
        visibleRow()
        a()
        assertEquals(MenuKind.NONE, session.menuKind)
        assertEquals("STUDIO STARTER", session.doc.name)
        assertTrue(session.doc.cables.isEmpty())
        assertEquals(-1, session.tutorialStep)
    }

    @Test fun switchingScreensWhileTurningADialStopsTheAdjustment() = with(Duo()) {
        paint()
        val module = session.doc.cases.first().rows.first().moduleIds.first()
        vp.focusTargetId = TargetId.pack(TargetId.KIND_DIAL, module, 0)
        session.onButtonADown(now)
        assertTrue(session.heldAdjust)
        session.switchDisplayOrCase(now)
        assertFalse(session.heldAdjust)
        assertEquals(1, session.activeDisplay)
        val initial = vp.focusTargetId
        dir(dy = -1)
        assertNotEquals(initial, vp.focusTargetId)
    }

    @Test fun moduleJumpsLandOnTheRequestedModuleAcrossTheCatalog() = with(Duo()) {
        val patch = PatchDocument(name = "NAVIGATION")
        patch.cases += RackCase(0, "WALL", mutableListOf(RackRow()))
        patch.cases += RackCase(1, "EMPTY", mutableListOf(RackRow()))
        for ((i, kind) in ModuleKind.entries.withIndex()) {
            patch.addModuleToRow(kind, 0, i / 8)
            if (kind.supportsWideMode()) patch.addModuleToRow(kind, 0, i / 8).wide = true
        }
        session.doc = patch
        // The second viewport starts with the zero scroll limits from a different, empty case.
        session.viewports[1].mode = ViewportMode.RACK
        paint()
        for (display in 0..1) for (m in patch.modules.asReversed()) {
            assertTrue(session.focusModuleById(display, m.id, now))
            paint()
            val id = vp.focusTargetId
            assertEquals("display $display: ${m.kind} wide=${m.wide}", m.id, TargetId.modId(id))
            assertTrue("visible: ${m.kind}", vp.hits.isVisible(id))
            if (m.kind == ModuleKind.A156_QUANT) assertEquals(TargetId.KIND_BTN, TargetId.kind(id))
        }
    }

    @Test fun bothHeaderRowsAreTraversableWithoutFallingIntoTheRackOrPanningIt() = with(Duo()) {
        paint()
        for (mode in ViewportMode.entries) for (display in 0..1) {
            session.activeDisplay = display
            vp.mode = mode
            paint()
            vp.scrollX = vp.maxScrollX
            vp.scrollY = vp.maxScrollY
            paint()
            val x = vp.scrollX
            val y = vp.scrollY
            val chips = mutableListOf(TargetId.HDR_ADD, TargetId.HDR_PATCH, TargetId.HDR_EDIT,
                TargetId.HDR_PERF, TargetId.HDR_DESK, TargetId.HDR_MUTE, TargetId.HDR_LOCK)
            if (mode == ViewportMode.RACK && vp.viewW >= 420) chips += TargetId.HDR_ORGANIZE
            chips.addAll(listOf(TargetId.HDR_ZOOM, TargetId.HDR_INFO, TargetId.HDR_HELP))
            vp.focusTargetId = header(chips.first())
            for (direction in listOf(1, -1)) {
                val order = if (direction == 1) chips else chips.reversed()
                for (chip in order) {
                    val id = header(chip)
                    assertEquals("$mode display $display moving $direction to $chip", id, vp.focusTargetId)
                    assertOnScreen(id)
                    assertTrue("top bar $chip", vp.hits.cyOf(id) < Cart.HEADER)
                    dir(dx = direction)
                }
                assertEquals("stay at the edge", header(order.last()), vp.focusTargetId)
                assertEquals(x, vp.scrollX)
                assertEquals(y, vp.scrollY)
            }
        }
    }

    @Test fun upAndDownFromAnOffsetModuleAreReversible() = with(Duo()) {
        paint()
        val module = session.doc.cases[0].rows.first().moduleIds.first()
        val start = TargetId.pack(TargetId.KIND_HEADER, module, TargetId.HDR_MOD_TITLE)
        vp.focusTargetId = start
        dir(dy = -1)
        assertTrue(vp.hits.isHeader(vp.focusTargetId))
        dir(dy = 1)
        assertEquals(start, vp.focusTargetId)
    }

    @Test fun upFromTheFirstModuleThenEditRetainsTheCorrectModuleOnEachScreen() = with(Duo()) {
        for (display in 0..1) {
            session.activeDisplay = display
            vp.mode = ViewportMode.RACK
            paint()
            val mod = session.doc.cases[vp.caseIndex].rows.first().moduleIds.first()
            vp.focusTargetId = TargetId.pack(TargetId.KIND_HEADER, mod, TargetId.HDR_MOD_TITLE)
            dir(dy = -1)
            val edit = header(TargetId.HDR_EDIT)
            repeat(12) {
                if (vp.focusTargetId != edit) dir(dx = if (vp.hits.cxOf(vp.focusTargetId) < vp.hits.cxOf(edit)) 1 else -1)
            }
            assertEquals(edit, vp.focusTargetId)
            a()
            assertEquals(MenuKind.MODULE_EDIT, session.menuKind)
            assertEquals(mod, session.menuTargetModId)
            session.onButtonB(now)
            paint()
        }
    }

    @Test fun rapidMenuCloseAndRightKeepsTheControllerOnTheHeader() = with(Duo()) {
        paint()
        vp.focusTargetId = header(TargetId.HDR_PATCH)
        a()
        assertEquals(MenuKind.PATCHES, session.menuKind)
        session.onButtonB(now)
        dir(dx = 1)
        assertEquals(header(TargetId.HDR_EDIT), vp.focusTargetId)
    }

    @Test fun editOnADeckOffersAChoiceAndFocusesTheSelectedModule() = with(Duo()) {
        paint()
        session.switchDisplayOrCase(now)
        vp.focusTargetId = header(TargetId.HDR_EDIT)
        a()
        assertEquals(MenuKind.PICK_MODULE_TO_EDIT, session.menuKind)
        dir(dy = 1)
        val selected = session.allModulesForJump()[1]
        a()
        assertEquals(MenuKind.MODULE_EDIT, session.menuKind)
        assertEquals(selected.third.id, session.menuTargetModId)
        assertEquals(selected.first, vp.caseIndex)
        assertEquals(ViewportMode.RACK, vp.mode)
    }

    @Test fun theOtherScreenCannotMoveOrDismissAnOpenMenu() = with(Duo()) {
        for (display in 0..1) {
            session.activeDisplay = display
            open(MenuKind.PATCHES)
            val other = 1 - display
            session.onTouchDown(other, 20, 30, 80f, 120f, now)
            session.onTwoFingerPan(other, 0, -300)
            session.onTouchUp(other, 20, 30, now)
            assertEquals(display, session.activeDisplay)
            assertEquals(0, session.menuCursor)
            assertEquals(MenuKind.PATCHES, session.menuKind)
            session.onButtonB(now)
        }
    }

    @Test fun cancelingATouchDoesNotLoadThePatchUnderIt() = with(Duo()) {
        open(MenuKind.PATCHES)
        val old = session.doc
        val id = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, 1)
        val x = vp.hits.cxOf(id)
        val y = vp.hits.cyOf(id)
        session.onTouchDown(0, x, y, x * 4f, y * 4f, now)
        session.onTouchCancel(0, now + 4)
        session.onTouchUp(0, x, y, now + 5)
        assertSame(old, session.doc)
        assertEquals(MenuKind.PATCHES, session.menuKind)
    }

    @Test fun tappingAPinnedControlOnOverviewDoesNotPanTheTopScreen() = with(Duo()) {
        session.viewports[1].mode = ViewportMode.OVERVIEW
        paint()
        val bottom = session.viewports[1]
        val id = header(TargetId.HDR_PATCH)
        val x = bottom.hits.cxOf(id)
        val y = bottom.hits.cyOf(id)
        session.onTouchDown(1, x, y, x * 4f, y * 4f, now)
        session.onTouchUp(1, x, y, now + 30)
        assertEquals(MenuKind.PATCHES, session.menuKind)
        assertEquals(1, session.activeDisplay)
        assertEquals(0, session.viewports[0].scrollX)
    }

    @Test fun mixerScrollsChannelsClearOfThePinnedMasterOnTheLowerDisplay() = with(Duo()) {
        session.activeDisplay = 1
        vp.mode = ViewportMode.DESK
        session.doc.desk.visibleChannels = 16
        paint()
        fun dial(channel: Int, param: Int) = TargetId.pack(TargetId.KIND_DIAL, TargetId.MOD_DESK_DIAL, channel * 16 + param)
        val fifth = dial(4, 4)
        assertFalse(vp.hits.isVisible(fifth))
        vp.focusTargetId = dial(3, 5)
        dir(dx = 1)
        assertEquals(fifth, vp.focusTargetId)
        assertTrue(vp.scrollX > 0)
        assertTrue(vp.hits.isVisible(fifth))
        assertTrue(vp.hits.cxOf(fifth) < vp.hits.scrollRight)
        val x = vp.scrollX
        vp.focusTargetId = dial(16, 2)
        dir(dx = 1)
        assertEquals(dial(16, 3), vp.focusTargetId)
        assertEquals(x, vp.scrollX)
    }

    @Test fun theTwoMutesAreIndependentFocusTargetsForTheSameAction() = with(Duo()) {
        session.activeDisplay = 1
        paint()
        val top = header(TargetId.HDR_MUTE)
        val deck = header(TargetId.HDR_DECK_MUTE)
        assertTrue(vp.hits.cyOf(top) < Cart.HEADER)
        assertTrue(vp.hits.cyOf(deck) > Cart.HEADER)
        val wasMuted = session.masterMuted
        vp.focusTargetId = top
        a()
        assertNotEquals(wasMuted, session.masterMuted)
        vp.focusTargetId = deck
        a()
        assertEquals(wasMuted, session.masterMuted)
    }

    @Test fun downAfterR3AndSelectAlwaysUsesTheVisibleScreen() = with(Duo()) {
        paint()
        val primary = header(TargetId.HDR_PATCH)
        vp.focusTargetId = primary
        session.switchDisplayOrCase(now)
        assertEquals(1, session.activeDisplay)
        assertOnScreen(vp.focusTargetId)
        repeat(4) {
            session.toggleOverviewOnSecondary(now)
            paint()
            assertOnScreen(vp.focusTargetId)
            if (vp.mode != ViewportMode.OVERVIEW) {
                vp.focusTargetId = header(TargetId.HDR_HELP)
                dir(dy = 1)
                assertOnScreen(vp.focusTargetId)
                assertTrue(vp.hits.cyOf(vp.focusTargetId) >= Cart.HEADER)
            }
        }
        session.switchDisplayOrCase(now)
        assertEquals(0, session.activeDisplay)
        assertEquals(primary, vp.focusTargetId)
    }

    @Test fun blankSkiffFromEitherDisplayLeavesAnEditableRackAndNoStaleTutorial() {
        for (display in 0..1) for (wrap in listOf(false, true)) with(Duo()) {
            session.startFirstPatchTutorial(now)
            session.activeDisplay = display
            session.viewports[0].mode = ViewportMode.DESK
            session.viewports[1].mode = ViewportMode.PERFORM
            vp.activeRowIndex = 3
            val original = session.doc.name
            open(MenuKind.PATCHES)
            dir(dx = 1)
            assertEquals(1, session.patchMenuTab)
            if (wrap) dir(dy = -1) else repeat(PatchDocument.PREBUILT_SYSTEMS.size) { dir(dy = 1); visibleRow() }
            assertEquals(PatchDocument.PREBUILT_SYSTEMS.size, session.menuCursor)
            visibleRow()
            a()
            assertEquals("BLANK SKIFF", session.doc.name)
            assertTrue(session.doc.cables.isEmpty())
            assertEquals(MenuKind.NONE, session.menuKind)
            assertEquals(-1, session.tutorialStep)
            assertEquals(ViewportMode.RACK, session.viewports[0].mode)
            assertEquals(ViewportMode.RACK, vp.mode)
            assertEquals(0, vp.activeRowIndex)
            assertEquals(TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_ADD), vp.focusTargetId)
            a()
            assertEquals(MenuKind.ADD_MODULE, session.menuKind)
            session.onButtonB(now)
            session.undo(now)
            assertEquals(original, session.doc.name)
        }
    }

    @Test fun scrollingThenSwitchingToControllerNeverActsOnAnInvisibleItem() = with(Duo()) {
        session.patchMenuTab = 0
        open(MenuKind.PATCHES)
        session.scrollMenuByRows(50)
        paint()
        assertTrue(session.menuLastComputedStart > 0)
        val selected = session.menuCursor
        visibleRow()
        a()
        assertEquals(PatchDocument.FEATURED_PRESETS[selected].build().name, session.doc.name)
    }

    @Test fun patchToolsUseTheVisibleActionsAndReturnToTheSameListItem() = with(Duo()) {
        val calls = mutableListOf<String>()
        val initial = session.doc
        session.onCopyToClipboard = { _, raw -> calls += if (raw.startsWith("PC1:")) "COPY" else "JSON"; true }
        session.onReadFromClipboard = { calls += "PASTE"; null }
        session.onSharePatch = { _, _ -> calls += "SHARE" }
        session.onImportPatchRequested = { calls += "FILE" }
        session.activeDisplay = 1
        open(MenuKind.PATCHES)
        dir(dx = 1)
        dir(dy = -1)
        val blank = session.menuCursor
        val cables = session.cableVisibility
        session.cycleCables(now) // X while PATCH is open
        paint()
        for (tool in PatchTool.entries) {
            assertEquals(tool, session.patchTool)
            val hit = TargetId.pack(TargetId.KIND_BTN, tool.target, 0)
            assertOnScreen(hit)
            a()
            assertSame(initial, session.doc)
            dir(dx = 1)
        }
        assertEquals(listOf("COPY", "JSON", "PASTE", "SHARE", "FILE"), calls)
        assertEquals(cables, session.cableVisibility)
        assertEquals(PatchTool.COPY, session.patchTool)
        session.onButtonB(now)
        assertNull(session.patchTool)
        assertEquals(1, session.patchMenuTab)
        assertEquals(blank, session.menuCursor)
        a()
        assertEquals("BLANK SKIFF", session.doc.name)
    }

    @Test fun toolsSkipUnsupportedActionsAndClearOnTabOrMenuChange() = with(Duo()) {
        session.onCopyToClipboard = null
        session.onSharePatch = null
        open(MenuKind.PATCHES)
        session.cycleCables(now)
        assertEquals(PatchTool.PASTE, session.patchTool)
        dir(dx = -1)
        assertEquals(PatchTool.FILE, session.patchTool)
        session.panRackHorizontal(110, now)
        assertNull(session.patchTool)
        session.cycleCables(now)
        open(MenuKind.INFO)
        assertNull(session.patchTool)
    }

    @Test fun leavingTheLibraryResetsItsGridEvenBeforeAnotherPaint() = with(Duo()) {
        open(MenuKind.INFO)
        repeat(14) { dir(dy = 1) }
        a()
        assertTrue(session.library)
        session.openMenu(MenuKind.PATCHES, now)
        session.onDpad(1, 0, false, now + 1)
        session.onDpad(0, -1, false, now + 2)
        session.onButtonADown(now + 3)
        session.onButtonAUp(now + 4)
        assertFalse(session.library)
        assertEquals("BLANK SKIFF", session.doc.name)
    }
}
