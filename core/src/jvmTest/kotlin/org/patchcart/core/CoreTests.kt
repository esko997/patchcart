package org.patchcart.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.cartridgeui.Cart
import org.cartridgeui.CartSurface
import org.cartridgeui.CartTheme
import org.cartridgeui.Px
import kotlin.math.cos
import kotlin.math.sin

class CoreTests {

    private class CaptureSurface : CartSurface {
        var lastWidth = 0
        var lastHeight = 0
        var lastScale = 0
        var lastPixels: IntArray = IntArray(0)
        override fun blitPixels(argb: IntArray, width: Int, height: Int, left: Float, top: Float, scale: Int) {
            lastWidth = width
            lastHeight = height
            lastScale = scale
            lastPixels = argb.copyOf()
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
        session.menuCategory = ModuleCategory.CV.ordinal
        session.executeMenuItem(0, 20L) // Add SW·4!
        assertEquals(startCount + 1, session.doc.modules.size)
        assertEquals(ModuleKind.A151_SWITCH, session.doc.modules.last().kind)

        session.saveUserSlot(0, 30L)
        session.loadFactoryPreset(1, 40L)
        session.loadUserSlot(0, 50L)
        assertEquals(startCount + 1, session.doc.modules.size)
    }

    @Test
    fun polishFeaturesHelpOverlayMusicalUnitsUndoAndMultiDeviceAspects() {
        // Real musical readouts
        assertTrue(ParamFormat.formatParam(ModuleKind.VCO_COMPLEX, 0, 0.5f).contains("262 Hz"))
        assertTrue(ParamFormat.formatParam(ModuleKind.SEQ_8, 0, 0.5f).contains("BPM"))
        assertTrue(ParamFormat.formatParam(ModuleKind.DLY_BBD, 0, 0.5f).contains("ms"))

        // Hold L2+R2 help overlay & Info overlay
        val session = RackSession(NullDspBridge, MemoryPatchStorage)
        val painter = RackPainter(session)
        val px = Px(CaptureSurface())

        session.setHelpHold(true, 10L)
        assertEquals(MenuKind.HELP, session.menuKind)
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 10L)
        painter.draw(px, displayIndex = 0, nowMs = 10L)
        px.end()
        session.setHelpHold(false, 20L)
        assertEquals(MenuKind.NONE, session.menuKind)

        // Undo / Redo on module addition
        val beforeCount = session.doc.modules.size
        session.openMenu(MenuKind.ADD_MODULE, 30L)
        session.executeMenuItem(0, 40L)
        assertEquals(beforeCount + 1, session.doc.modules.size)
        session.undo(50L)
        assertEquals(beforeCount, session.doc.modules.size)
        session.redo(60L)
        assertEquals(beforeCount + 1, session.doc.modules.size)

        // Multi-device aspect ratios: Retroid Pocket Duo (1080x1920 + 1280x960), Z Fold 8 unfolded (~1812x2176), S25 (1440x3120)
        for ((w, h) in listOf(1080 to 1920, 1280 to 960, 1812 to 2176, 1440 to 3120)) {
            px.begin(w, h, zoomOutSteps = 0, full = true, nowMs = 70L)
            painter.draw(px, displayIndex = 0, nowMs = 70L)
            px.end()
            assertTrue("Canvas should render cleanly at ${w}x${h}", px.w >= 320 && px.h >= 240)
        }
    }

    @Test
    fun all100ModulesThemesMuteBlankPatchKrellTuningAndHapticNotches() {
        // 1. All 113 modules exist and contain zero third-party brand/artist trademarks
        assertEquals(122, ModuleKind.entries.size)
        val banned = listOf(
            "DOEPFER", "BUCHLA", "FENIX", "STEEVIO", "JUNO", "MS-20", "WIARD",
            "A-151", "A-155", "A-156", "A-170", "ROLAND", "KORG", "SIMMONS",
            "CR-78", "MINIPOPS", "TB-303", "TEMPI", "CIRCADIAN", "TURING", "RENE", "MAKE NOISE",
            "RAINMAKER", "INTELLIJEL", "MUTABLE", "RINGS", "CLOUDS", "BENJOLIN",
            "MATHS", "VEILS", "SSL", "SOLINA", "OCTOCONTROLLER", "MINDPHASER", "WMD", "SSF", "AMEN",
        )
        for (k in ModuleKind.entries) {
            val hay = "${k.title} ${k.fullName}".uppercase()
            for (b in banned) {
                val re = Regex("(^|[^A-Z0-9])${Regex.escape(b)}([^A-Z0-9]|$)")
                assertTrue("Trademark '$b' leaked in $hay", !re.containsMatchIn(hay))
            }
        }
        for ((presetName, _) in PatchDocument.FACTORY_PRESETS) {
            val hay = presetName.uppercase()
            for (b in banned) {
                val re = Regex("(^|[^A-Z0-9])${Regex.escape(b)}([^A-Z0-9]|$)")
                assertTrue("Trademark '$b' leaked in preset $presetName", !re.containsMatchIn(hay))
            }
        }

        // 0. Default startup rig is restrained, completely unpatched (silent!), with 6 pre-bound macros
        val session = RackSession(NullDspBridge, MemoryPatchStorage)
        assertEquals("STUDIO STARTER", session.doc.name)
        assertEquals(0, session.doc.cables.size)
        assertTrue("Starter rig has pre-bound macros", session.doc.macros.all { it.bindings.isNotEmpty() })

        // 1. Row & Skiff module movement (Up/Down rows + Move to Next Skiff)
        val starterVco = session.doc.modules.first { it.kind == ModuleKind.VCO_COMPLEX }
        val movedDownRow = session.doc.moveModuleRow(starterVco.id, +1)
        assertEquals(1, movedDownRow)
        assertTrue(session.doc.cases[0].rows[1].moduleIds.contains(starterVco.id))
        val movedUpRow = session.doc.moveModuleRow(starterVco.id, -1)
        assertEquals(0, movedUpRow)
        val movedSkiff = session.doc.moveModuleToNextSkiff(starterVco.id)
        assertTrue("Should move VCO·1 to Skiff B", movedSkiff != null && movedSkiff.first == 1)
        assertTrue(session.doc.cases[1].rows[0].moduleIds.contains(starterVco.id))
        // Move back to Skiff A for subsequent tests
        session.doc.moveModuleToNextSkiff(starterVco.id)

        // 2. Full 3-tier jack hints & explanations
        val (jShort, jMed, jFull) = ParamFormat.jackStatusTiers("ENV·1", ModuleKind.ENV_FUNC, 1, isOut = true)
        assertTrue(jShort.contains("EOC"))
        assertTrue(jMed.contains("End of Cycle"))
        assertTrue(jFull.contains("Krell"))

        // 3. Load IMPROV LIVE RIG, VECTOR ALIAS LAB & KRELL GARDEN presets
        val painter = RackPainter(session)
        val px = Px(CaptureSurface())
        val improvIdx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == "IMPROV LIVE RIG" }
        val vectorIdx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == "VECTOR ALIAS LAB" }
        val krellIdx  = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == "KRELL GARDEN" }
        assertTrue("IMPROV LIVE RIG preset exists", improvIdx >= 0)
        assertTrue("VECTOR ALIAS LAB preset exists", vectorIdx >= 0)
        assertTrue("KRELL GARDEN preset exists", krellIdx >= 0)

        // 4. Auto-tune & Magnetic Detent Notches + Haptic Tick verification!
        var hapticTicks = 0
        var strongTicks = 0
        session.onHapticTick = { strong -> hapticTicks++; if (strong) strongTicks++ }
        val vco = session.doc.modules.first { it.kind == ModuleKind.VCO_COMPLEX }
        // Sweeping near A440 (0.6875) snaps cleanly and fires a strong haptic tick!
        val matched = session.updateDialWithDetent(vco.id, 0, 0.682f, fine = false, nowMs = 50L)
        assertTrue("Should snap to A4 = 440.0 Hz notch", matched != null && matched.label.contains("440"))
        assertEquals(0.6875f, session.doc.param(vco.id, 0), 0.0005f)
        assertTrue("Strong haptic tick fired on A440 detent", hapticTicks >= 1 && strongTicks >= 1)

        // One-tap EDIT menu auto-tune back to C4 (0V = C4, A4=440 STD)
        session.menuTargetModId = vco.id
        session.menuKind = MenuKind.MODULE_EDIT
        assertEquals(12, session.menuItemCount()) // L, R, Up, Dn, Skiff, Replace, Guide, Fold, Expand CV, Del + C4 + A440!
        session.executeMenuItem(10, 60L) // TUNE -> C4!
        assertEquals(0.5000f, session.doc.param(vco.id, 0), 0.0005f)
        assertEquals(0.5000f, session.doc.param(vco.id, 1), 0.0005f)

        // 4. Load VECTOR ALIAS LAB and render both displays (incl. TUN·1 live A440 Hz readout & JOY·1 pad)
        session.loadFactoryPreset(vectorIdx, 80L)
        val tun = session.doc.modules.first { it.kind == ModuleKind.TUN_1 }
        session.telemetry.aux[tun.id][0] = 440.0f
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 85L)
        painter.draw(px, displayIndex = 0, nowMs = 85L)
        px.end()
        px.begin(1240, 1080, zoomOutSteps = 0, full = true, nowMs = 85L)
        painter.draw(px, displayIndex = 1, nowMs = 85L)
        px.end()

        session.loadFactoryPreset(improvIdx, 100L)
        assertEquals(8, session.collectPerfPads().size)

        // Render MACR deck across all 3 CartThemes (CARTRIDGE, DARK, LIGHT)
        val origTheme = Cart.theme
        try {
            session.togglePerformMode(0, 110L)
            assertEquals(ViewportMode.PERFORM, session.viewports[0].mode)
            for (th in CartTheme.entries) {
                Cart.theme = th
                px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 120L)
                painter.draw(px, displayIndex = 0, nowMs = 120L)
                px.end()
                assertTrue("MACR mode should register pad + macro + mute hits in $th", session.viewports[0].hits.count >= 14)
            }
            session.cycleTheme(125L)
            assertEquals(Cart.theme.name, MemoryPatchStorage.loadTheme())
        } finally {
            Cart.theme = origTheme
        }

        // Turning Macro 0 ("TIMBRE") drives CXO·1 wavefolder smoothly
        val cxo = session.doc.modules.first { it.kind == ModuleKind.CXO_DUAL }
        session.setMacroValue(0, 0.9f, 130L)
        assertTrue("Macro 0 should drive CXO fold", session.doc.param(cxo.id, 3) > 0.8f)

        // Macro learn flow binds a new dial cleanly
        session.bindMacroToDial(5, cxo.id, 4, 140L)
        assertTrue("Macro 5 now binds CXO symmetry", session.doc.macros[5].bindings.any { it.modId == cxo.id && it.paramIdx == 4 })

        // KRELL GARDEN preset loads & renders cleanly with CRT traces
        session.loadFactoryPreset(krellIdx, 150L)
        for (i in 0 until 64) {
            session.telemetry.crtA[i] = sin(i * 0.2f).toFloat()
            session.telemetry.crtB[i] = cos(i * 0.3f).toFloat()
        }
        val scop = session.doc.modules.first { it.kind == ModuleKind.SCOP_CRT }
        session.updateParam(scop.id, 2, 1.0f, 160L) // X-Y Lissajous mode!
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 160L)
        painter.draw(px, displayIndex = 0, nowMs = 160L)
        px.end()

        // Blank patch + Undo
        session.newBlankPatch(165L)
        assertEquals("BLANK SKIFF", session.doc.name)
        assertEquals(3, session.doc.modules.size)
        session.undo(166L)
        assertEquals("KRELL GARDEN", session.doc.name)

        // Controller header chip activation (MACR, MUTE, INFO reachable via D-pad + A!)
        session.viewports[0].focusTargetId = TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_MUTE)
        session.onButtonADown(167L)
        assertTrue("Pressing A on focused MUTE header chip should mute audio", session.masterMuted)
        session.toggleMasterMute(168L)
        assertTrue("Toggling mute restores live audio", !session.masterMuted)

        // Dynamic 3-tier parameter descriptions
        val (short, med, full) = ParamFormat.statusTiers("LFSR·1", ModuleKind.LFSR_REG, 1, 0.32f)
        assertTrue(short.contains("PROB 32%"))
        assertTrue(med.contains("Probability"))
        assertTrue(full.length > med.length)

        // Touch-only 3-finger hold gesture shows Touch Gestures help sheet
        session.gamepadConnected = false
        session.onThreeFingerHold(true, 170L)
        assertEquals(MenuKind.HELP, session.menuKind)
        px.begin(1440, 3120, zoomOutSteps = 0, full = true, nowMs = 170L)
        painter.draw(px, displayIndex = 0, nowMs = 170L)
        px.end()
        session.onThreeFingerHold(false, 180L)
        assertEquals(MenuKind.NONE, session.menuKind)

        // v0.9.0 controller ergonomics: Hold-B module jump, Hold-A Value Picker, L2 chords, SEQ·8 gate buttons!
        val acidIdx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == "ACID DRIFT" }
        session.loadFactoryPreset(acidIdx, 200L) // ACID DRIFT (patched cables)
        session.gamepadConnected = true
        val firstMod = session.doc.cases[0].rows[0].moduleIds[0]
        val secondMod = session.doc.cases[0].rows[0].moduleIds[1]
        session.focusModuleById(0, firstMod, 205L)
        assertEquals(firstMod, TargetId.modId(session.viewports[0].focusTargetId))
        assertTrue(session.jumpModuleSpatial(+1, 0, 210L))
        assertEquals(secondMod, TargetId.modId(session.viewports[0].focusTargetId))

        // L2 + Up toggles Master Mute; L2 + Down opens Module Jump Finder
        assertTrue(!session.masterMuted)
        assertTrue(session.onL2ShortcutDpad(0, -1, 215L))
        assertTrue("L2+Up should mute master audio", session.masterMuted)
        session.onL2ShortcutDpad(0, -1, 216L) // unmute
        assertTrue(session.onL2ShortcutDpad(0, +1, 220L))
        assertEquals(MenuKind.MODULE_JUMP, session.menuKind)
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 220L)
        painter.draw(px, displayIndex = 0, nowMs = 220L)
        px.end()
        session.executeMenuItem(0, 225L)
        assertEquals(MenuKind.NONE, session.menuKind)

        // L2 + Right follows cable from VCO·1 OUT -> VCF·1 IN, L2 + Left jumps back!
        val vcoId = session.doc.modules.first { it.kind == ModuleKind.VCO_COMPLEX }.id
        val vcfId = session.doc.modules.first { it.kind == ModuleKind.VCF_SVF }.id
        session.viewports[0].focusTargetId = TargetId.pack(TargetId.KIND_JACK_OUT, vcoId, 0)
        assertTrue(session.onL2ShortcutDpad(+1, 0, 230L))
        assertEquals(vcfId, TargetId.modId(session.viewports[0].focusTargetId))
        assertTrue(session.onL2ShortcutDpad(-1, 0, 235L))
        assertEquals(vcoId, TargetId.modId(session.viewports[0].focusTargetId))

        // Hold A on QNT·2 Scale button opens Value Picker with all 16 scales!
        val qnt = session.doc.addModuleToRow(ModuleKind.A156_QUANT, 0, 0)
        session.viewports[0].focusTargetId = TargetId.pack(TargetId.KIND_BTN, qnt.id, 0)
        assertTrue(session.onButtonAHold(240L))
        assertEquals(MenuKind.VALUE_PICKER, session.menuKind)
        assertEquals(16, session.pickerOptions.size)
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 240L)
        painter.draw(px, displayIndex = 0, nowMs = 240L)
        px.end()
        session.executeMenuItem(4, 245L) // DORIAN!
        assertEquals(4.0f, session.doc.param(qnt.id, 0), 0.01f)

        // SEQ·8 dedicated gate button toggles step gate directly!
        val seq = session.doc.modules.first { it.kind == ModuleKind.SEQ_8 }
        val beforeGate = session.doc.param(seq.id, 10)
        session.viewports[0].focusTargetId = TargetId.pack(TargetId.KIND_BTN, seq.id, 10)
        session.onButtonADown(250L)
        assertTrue("SEQ·8 dedicated gate button toggled step 1 gate", session.doc.param(seq.id, 10) != beforeGate)
    }

    @Test
    fun playtestV091DefaultLayoutAddTargetOffscreenCablesAndTabletZoom() {
        val session = RackSession(NullDspBridge, MemoryPatchStorage)
        val painter = RackPainter(session)
        val px = Px(CaptureSurface())

        // 1. Default unpatched startup rig: 2 rows on top Skiff A, 0 cables, bottom screen opens on MACR!
        assertEquals("STUDIO STARTER", session.doc.name)
        assertEquals(0, session.doc.cables.size)
        assertEquals(2, session.doc.cases[0].rows.size)
        assertTrue(session.doc.cases[0].rows[0].moduleIds.isNotEmpty())
        assertTrue(session.doc.cases[0].rows[1].moduleIds.isNotEmpty())
        assertEquals(ViewportMode.RACK, session.viewports[0].mode)
        assertEquals(ViewportMode.PERFORM, session.viewports[1].mode)

        // 2. Add module destination selector: pick Skiff -> Row (including +NEW ROW)!
        session.openMenu(MenuKind.ADD_MODULE, 10L)
        assertEquals(0, session.addTargetCaseIndex)
        assertEquals(0, session.addTargetRowIndex)
        session.cycleAddTargetRow(+1, 12L) // Row 2 (index 1) of Skiff A
        assertEquals(1, session.addTargetRowIndex)
        val row1Before = session.doc.cases[0].rows[1].moduleIds.size
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 15L)
        painter.draw(px, displayIndex = 0, nowMs = 15L)
        px.end()
        session.executeMenuItem(0, 20L)
        assertEquals(row1Before + 1, session.doc.cases[0].rows[1].moduleIds.size)

        // Pick Skiff B -> +NEW ROW (creates row 2 on Skiff B automatically!)
        session.openMenu(MenuKind.ADD_MODULE, 25L)
        session.cycleAddTargetCase(+1, 26L)
        assertEquals(1, session.addTargetCaseIndex)
        session.cycleAddTargetRow(+1, 27L) // Skiff B has 1 row -> index 1 = +NEW ROW
        assertEquals(1, session.addTargetRowIndex)
        session.executeMenuItem(0, 30L)
        assertEquals(2, session.doc.cases[1].rows.size)
        assertEquals(1, session.doc.cases[1].rows[1].moduleIds.size)
        assertEquals(1, session.viewports[0].caseIndex)

        // 3. Off-screen module scrolling MUST keep jack positions populated so cables never disappear!
        session.viewports[0].caseIndex = 0
        val vcoId = session.doc.cases[0].rows[0].moduleIds.first()
        val lastRow1Id = session.doc.cases[0].rows[1].moduleIds.last()
        session.doc.cables += PatchCable(session.doc.nextCableId++, vcoId, 0, lastRow1Id, 0, 0)
        // Scroll far right & down on a compact viewport so vcoId (Row 0, left) is completely off-screen!
        session.viewports[0].scrollX = 400
        session.viewports[0].scrollY = 230
        px.begin(1280, 720, zoomOutSteps = 0, full = true, nowMs = 40L)
        painter.draw(px, displayIndex = 0, nowMs = 40L)
        px.end()
        val offscreenOutTid = TargetId.pack(TargetId.KIND_JACK_OUT, vcoId, 0)
        val visibleInTid = TargetId.pack(TargetId.KIND_JACK_IN, lastRow1Id, 0)
        assertTrue("Off-screen source jack must stay recorded for cables", session.viewports[0].jackX.containsKey(offscreenOutTid))
        assertTrue("Destination jack must stay recorded for cables", session.viewports[0].jackX.containsKey(visibleInTid))

        // 4. Tablet deep zoom-out beyond -2 (e.g. 2560x1600 tablet: baseScale=6 -> maxZoomOutSteps=5 -> 6x down to 1x!)
        session.viewports[0].maxZoomOutSteps = 5
        session.viewports[0].zoomOutSteps = 0
        for (expected in 1..5) {
            session.onPinchZoom(0, +1, 50L + expected)
            assertEquals(expected, session.viewports[0].zoomOutSteps)
        }
        px.begin(2560, 1600, zoomOutSteps = 5, full = true, nowMs = 60L)
        assertEquals(1, px.k)
        painter.draw(px, displayIndex = 0, nowMs = 60L)
        px.end()
        // cycleZoom wraps cleanly after maxZoomOutSteps
        session.cycleZoom(0, 65L)
        assertEquals(0, session.viewports[0].zoomOutSteps)
    }

    @Test
    fun playtestV092MacroRelabelNoInvisibleCursorStopModuleFlashAndMultiBankBus() {
        val session = RackSession(NullDspBridge, MemoryPatchStorage)
        val painter = RackPainter(session)
        val px = Px(CaptureSurface())

        // 1. Macro knob auto-relabels to the assigned control name (e.g. RELEASE, CUTOFF)
        val env = session.doc.modules.first { it.kind == ModuleKind.ENV_ADSR }
        session.doc.macros[0].bindings.clear()
        session.doc.macros[0].name = "MACRO 1"
        session.bindMacroToDial(0, env.id, 3, 10L) // ENV·2 param 3 = Release
        assertEquals("RELEASE", session.doc.macros[0].name)

        // 2. Moving cursor right from ADSR 'S' (param 2) lands directly on 'R' (param 3) with NO invisible stop!
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 20L)
        painter.draw(px, displayIndex = 0, nowMs = 20L)
        px.end()
        val sTid = TargetId.pack(TargetId.KIND_DIAL, env.id, 2)
        val rTid = TargetId.pack(TargetId.KIND_DIAL, env.id, 3)
        session.viewports[0].focusTargetId = sTid
        session.onDpad(+1, 0, fine = false, nowMs = 25L)
        assertEquals("D-pad Right from ADSR S must land directly on R with no invisible stop", rTid, session.viewports[0].focusTargetId)

        // 3. Crossing from one module to another updates focusedModId & focusedModFlashMs for border arrival flash!
        val vco = session.doc.modules.first { it.kind == ModuleKind.VCO_COMPLEX }
        session.focusModuleById(0, vco.id, 100L)
        assertEquals(vco.id, session.focusedModId)
        assertEquals(100L, session.focusedModFlashMs)
        session.focusModuleById(0, env.id, 200L)
        assertEquals(env.id, session.focusedModId)
        assertEquals(200L, session.focusedModFlashMs)

        // 4. Adding more BUS·6 modules via +MOD and switching Bus Banks A-D (B1-B24)
        val beforeBus = session.doc.modules.count { it.kind == ModuleKind.BUS_6 }
        session.openMenu(MenuKind.ADD_MODULE, 210L)
        val quickBusIdx = session.modulesInMenuCategory().size // + BUS·6 quick item
        session.executeMenuItem(quickBusIdx, 215L)
        assertEquals(beforeBus + 1, session.doc.modules.count { it.kind == ModuleKind.BUS_6 })
        val newBus = session.doc.modules.last { it.kind == ModuleKind.BUS_6 }
        assertTrue(session.openValuePickerForButton(newBus.id, 0, 220L))
        assertEquals(4, session.pickerOptions.size)
        session.executeMenuItem(2, 225L) // BANK C (B13-B18)
        assertEquals(2f, session.doc.param(newBus.id, 0), 0.01f)
    }

    @Test
    fun wave5SynthAndEsotericDrumVoicesRenderAndPickCleanly() {
        val session = RackSession(NullDspBridge, MemoryPatchStorage)
        val painter = RackPainter(session)
        val px = Px(CaptureSurface())

        // All 113 ModuleKinds exist & VOX (8 incl. RESO·3, CENT·3) / DRUM (7 incl. BRK·8) categories are populated
        assertEquals(122, ModuleKind.entries.size)
        assertEquals(8, ModuleKind.entries.count { it.category == ModuleCategory.VOX })
        assertEquals(7, ModuleKind.entries.count { it.category == ModuleCategory.DRUM })

        // Render both Wave 5 factory presets (COMPU-POP JAM & ESOTERIC SYNDROME) cleanly!
        for (presetName in listOf("COMPU-POP JAM", "ESOTERIC SYNDROME")) {
            val idx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == presetName }
            assertTrue("Preset $presetName must exist", idx >= 0)
            session.loadFactoryPreset(idx, 10L)
            px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 20L)
            painter.draw(px, displayIndex = 0, nowMs = 20L)
            px.end()
            px.begin(1280, 800, zoomOutSteps = 1, full = true, nowMs = 25L)
            painter.draw(px, displayIndex = 0, nowMs = 25L)
            px.end()
        }

        // Value Picker on BELL·2 FM ratios (8 options) & DRON·3 Chords (8 options) & CHIP·4 Arps (6 options)
        val bell = session.doc.modules.first { it.kind == ModuleKind.VOX_BELL }
        assertTrue(session.openValuePickerForButton(bell.id, 0, 30L))
        assertEquals(8, session.pickerOptions.size)
        session.executeMenuItem(7, 35L) // 5.4 CLANG
        assertEquals(7f, session.doc.param(bell.id, 1), 0.01f)

        val dron = session.doc.modules.first { it.kind == ModuleKind.VOX_DRON }
        assertTrue(session.openValuePickerForButton(dron.id, 0, 40L))
        assertEquals(8, session.pickerOptions.size)
        session.executeMenuItem(5, 45L) // MAJ9
        assertEquals(5f, session.doc.param(dron.id, 1), 0.01f)

        // Concert Auto-Tune works on Wave 5 Synth Voices!
        assertTrue(TuningHelper.editActionsFor(ModuleKind.VOX_PLUK).isNotEmpty())
        assertTrue(TuningHelper.editActionsFor(ModuleKind.VOX_ACID).isNotEmpty())
        assertEquals("EXC PICK", ParamFormat.formatParam(ModuleKind.VOX_PLUK, 5, 0f))
        assertTrue(ParamFormat.paramControlName(ModuleKind.VOX_ACID, 1) == "CUTOFF")
    }

    @Test
    fun wave6SequencersHarmonyModulationAndReplaceModuleWorkEndToEnd() {
        val session = RackSession(NullDspBridge, MemoryPatchStorage)
        val painter = RackPainter(session)
        val px = Px(CaptureSurface())

        // 1. Render both Wave 6 factory presets cleanly at desktop & handheld aspect ratios!
        for (presetName in listOf("POLYRHYTHM MATRIX", "CARTESIAN HARMONY")) {
            val idx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == presetName }
            assertTrue("Preset $presetName must exist", idx >= 0)
            session.loadFactoryPreset(idx, 10L)
            px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 20L)
            painter.draw(px, displayIndex = 0, nowMs = 20L)
            px.end()
            px.begin(1280, 800, zoomOutSteps = 1, full = true, nowMs = 25L)
            painter.draw(px, displayIndex = 1, nowMs = 25L)
            px.end()
        }

        // 2. Test Wave 6 Value Pickers (with both 0-based enums & 1-based length offsets!)
        val polyIdx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == "POLYRHYTHM MATRIX" }
        session.loadFactoryPreset(polyIdx, 30L)
        val poly = session.doc.modules.first { it.kind == ModuleKind.CLK_POLY6 }
        assertTrue(session.openValuePickerForButton(poly.id, 10, 35L)) // CH1 Ratio
        assertEquals(13, session.pickerOptions.size)
        session.executeMenuItem(12, 40L) // x8
        assertEquals(12f, session.doc.param(poly.id, 4), 0.01f)

        val dual = session.doc.modules.first { it.kind == ModuleKind.SEQ_DUAL8 }
        assertTrue(session.openValuePickerForButton(dual.id, 1, 45L)) // LEN 1..8 (1-based offset!)
        assertEquals(8, session.pickerOptions.size)
        assertEquals(1, session.pickerValueOffset)
        session.executeMenuItem(4, 50L) // index 4 + offset 1 = 5 steps!
        assertEquals(5f, session.doc.param(dual.id, 2), 0.01f)

        val grid = session.doc.modules.first { it.kind == ModuleKind.SEQ_GRID8 }
        val beforePat = session.doc.param(grid.id, 0).toInt()
        // Toggle CH1 Step 2 via button sub=101
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 55L)
        painter.draw(px, displayIndex = 0, nowMs = 55L)
        px.end()
        session.viewports[0].focusTargetId = TargetId.pack(TargetId.KIND_BTN, grid.id, 101)
        session.onButtonADown(60L)
        assertEquals(beforePat xor (1 shl 1), session.doc.param(grid.id, 0).toInt())

        // 3. Test "Replace Module" inside MODULE_EDIT (keeps exact slot & compatible cables + supports Undo!)
        val acid = session.doc.modules.first { it.kind == ModuleKind.VOX_ACID }
        val acidRow = session.doc.cases[0].rows[1]
        val acidSlot = acidRow.moduleIds.indexOf(acid.id)
        val acidCableCount = session.doc.cables.count { it.fromModule == acid.id || it.toModule == acid.id }
        assertTrue("ACID·3 should be patched in POLYRHYTHM MATRIX", acidSlot >= 0 && acidCableCount >= 4)

        session.menuTargetModId = acid.id
        session.menuKind = MenuKind.MODULE_EDIT
        session.executeMenuItem(5, 70L) // "⇄ REPLACE MODULE (KEEP CABLES)"
        assertEquals(MenuKind.ADD_MODULE, session.menuKind)
        assertEquals(acid.id, session.replaceTargetModId)
        // Pick PLUK·1 (index 0 in VOX category, which also has 4 ins / 2 outs!)
        assertEquals(ModuleCategory.VOX.ordinal, session.menuCategory)
        session.executeMenuItem(0, 75L)
        assertEquals(MenuKind.NONE, session.menuKind)
        assertEquals(-1, session.replaceTargetModId)

        val replacedId = session.doc.cases[0].rows[1].moduleIds[acidSlot]
        val replacedMod = session.doc.moduleById(replacedId)!!
        assertEquals(ModuleKind.VOX_PLUK, replacedMod.kind)
        val keptCables = session.doc.cables.count { it.fromModule == replacedId || it.toModule == replacedId }
        assertEquals("All compatible cables should survive Replace Module", acidCableCount, keptCables)

        // Undo restores ACID·3 cleanly!
        session.undo(80L)
        val restoredId = session.doc.cases[0].rows[1].moduleIds[acidSlot]
        assertEquals(ModuleKind.VOX_ACID, session.doc.moduleById(restoredId)?.kind)
    }

    @Test
    fun wave7ModulesModuleFoldingSplitBrowserAndAnnotatedBlueprintGuideWorkEndToEnd() {
        val session = RackSession(NullDspBridge, MemoryPatchStorage)
        val painter = RackPainter(session)
        val px = Px(CaptureSurface())

        // 1. Every single one of the 85 modules has a rich guide entry (summary + howToUse + patchTip)
        for (k in ModuleKind.entries) {
            val g = ModuleGuides.guideFor(k)
            assertTrue("Missing guide summary for ${k.title}", g.summary.length > 20)
            assertTrue("Missing howToUse for ${k.title}", g.howToUse.length > 15)
            assertTrue("Missing patchTip for ${k.title}", g.patchTip.length > 15)
        }

        // 2. Render both Wave 7 factory presets (SHIMMER RAIN LAB & ANALOG BIT ENGINE) cleanly!
        for (presetName in listOf("SHIMMER RAIN LAB", "ANALOG BIT ENGINE")) {
            val idx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == presetName }
            assertTrue("Preset $presetName must exist", idx >= 0)
            session.loadFactoryPreset(idx, 10L)
            px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 20L)
            painter.draw(px, displayIndex = 0, nowMs = 20L)
            px.end()
            px.begin(1280, 800, zoomOutSteps = 0, full = true, nowMs = 25L)
            painter.draw(px, displayIndex = 1, nowMs = 25L)
            px.end()
        }

        // 3. Test Wave 7 Value Pickers (RAIN·8 patterns/taps/modes, ALU·8 ops, RESO·3 models)
        val rainIdx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == "SHIMMER RAIN LAB" }
        session.loadFactoryPreset(rainIdx, 30L)
        val rain = session.doc.modules.first { it.kind == ModuleKind.FX_RAIN8 }
        assertTrue(session.openValuePickerForButton(rain.id, 0, 35L))
        assertEquals(6, session.pickerOptions.size)
        session.executeMenuItem(5, 40L) // PING-PONG
        assertEquals(5f, session.doc.param(rain.id, 5), 0.01f)

        // 4. Test Module Folding (collapses to 28px spine, keeps cables intact, persists in JSON, supports Undo!)
        val origWidth = rain.displayWidthPx()
        assertEquals(144, origWidth)
        val rainCablesBefore = session.doc.cables.count { it.fromModule == rain.id || it.toModule == rain.id }
        assertTrue(session.toggleFoldModule(rain.id, 50L))
        assertTrue(rain.folded)
        assertEquals(ModuleInstance.FOLDED_WIDTH_PX, rain.displayWidthPx())
        assertEquals(rainCablesBefore, session.doc.cables.count { it.fromModule == rain.id || it.toModule == rain.id })
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 55L)
        painter.draw(px, displayIndex = 0, nowMs = 55L)
        px.end()
        // All folded jack terminals must still be registered for cables!
        assertTrue(session.viewports[0].jackX.containsKey(TargetId.pack(TargetId.KIND_JACK_OUT, rain.id, 0)))
        session.undo(60L)
        assertTrue(!session.doc.moduleById(rain.id)!!.folded)

        // 5. Test Split-Pane +MOD browser (with live faceplate preview) + Annotated Blueprint MODULE_GUIDE (all 3 tabs!)
        session.openMenu(MenuKind.ADD_MODULE, 70L)
        px.begin(1920, 1080, zoomOutSteps = 1, full = true, nowMs = 75L)
        painter.draw(px, displayIndex = 0, nowMs = 75L)
        px.end()

        session.openModuleGuide(ModuleKind.FX_RAIN8, returnTo = MenuKind.ADD_MODULE, nowMs = 80L)
        for (tab in 0..2) {
            session.guideTab = tab
            px.begin(1920, 1080, zoomOutSteps = 1, full = true, nowMs = 85L + tab)
            painter.draw(px, displayIndex = 0, nowMs = 85L + tab)
            px.end()
            // Also verify compact handheld layout renders cleanly without crash!
            px.begin(960, 540, zoomOutSteps = 0, full = true, nowMs = 90L + tab)
            painter.draw(px, displayIndex = 0, nowMs = 90L + tab)
            px.end()
        }
        assertTrue("JACKS tab should list all 7 jacks of RAIN·8", session.guideItemCount == 7)
        // Pressing B returns back to ADD_MODULE!
        session.onButtonB(100L)
        assertEquals(MenuKind.ADD_MODULE, session.menuKind)
    }

    @Test
    fun v014RefinementsMixingDeskAndWave8ModulesWorkEndToEnd() {
        val session = RackSession(NullDspBridge, MemoryPatchStorage)
        val painter = RackPainter(session)
        val px = Px(CaptureSurface())

        // 1. Phase 1 Refinements: +MOD Cross-Category Tags + L1/R1 Controller Cycling + Free-Text Search
        session.openMenu(MenuKind.ADD_MODULE, 10L)
        session.applySearchTag("CLOCK", 12L)
        val clkMatches = session.modulesInMenuCategory()
        assertTrue("Cross-tag CLOCK should span categories (POLY·6, FDIV·2, OCTA·8, BRK·8)",
            clkMatches.contains(ModuleKind.CLK_POLY6) && clkMatches.contains(ModuleKind.OSC_FDIV2) && clkMatches.contains(ModuleKind.MOD_OCTA8))
        session.applySearchTag("WEST", 14L)
        assertTrue("Cross-tag WEST should match CXO·1, LPG·2, FUNC·4, PHAS·2",
            session.modulesInMenuCategory().containsAll(listOf(ModuleKind.CXO_DUAL, ModuleKind.LPG_DUAL, ModuleKind.ENV_FUNC4, ModuleKind.OSC_PHAS2)))
        // L1 / R1 (panRackHorizontal) cycles quick-filter tags on controller!
        session.panRackHorizontal(+110, 15L)
        assertEquals("MIX", session.menuSearchQuery)
        session.onMenuBackspace(16L)
        session.onMenuTextChar('X', 17L)
        assertEquals("MIX", session.menuSearchQuery)
        px.begin(1920, 1080, zoomOutSteps = 1, full = true, nowMs = 18L)
        painter.draw(px, displayIndex = 0, nowMs = 18L)
        px.end()
        session.onButtonB(19L)

        // 2. Phase 1 Refinements: Unlimited Named User Patches (save / list / load / delete)
        session.patchNameDraft = "MY DESK JAM"
        session.saveNamedPatchQuick(20L)
        val namedList = session.storage.listNamedPatches()
        assertTrue("Named patch list must contain saved patch", namedList.contains("MY DESK JAM"))
        session.openMenu(MenuKind.PATCHES, 22L)
        px.begin(1920, 1080, zoomOutSteps = 1, full = true, nowMs = 23L)
        painter.draw(px, displayIndex = 0, nowMs = 23L)
        px.end()
        session.loadNamedPatch("MY DESK JAM", 25L)
        assertEquals("MY DESK JAM", session.doc.name)
        session.deleteNamedPatch("MY DESK JAM", 26L)
        assertTrue(!session.storage.listNamedPatches().contains("MY DESK JAM"))

        // 3. Phase 1 Refinements: Invertible Macro Bindings (swaps min <-> max)
        val m0 = session.doc.macros[0]
        assertTrue(m0.bindings.isNotEmpty())
        val origMin = m0.bindings[0].min
        val origMax = m0.bindings[0].max
        session.viewports[0].mode = ViewportMode.PERFORM
        px.begin(1920, 1080, zoomOutSteps = 1, full = true, nowMs = 30L)
        painter.draw(px, displayIndex = 0, nowMs = 30L)
        px.end()
        session.viewports[0].focusTargetId = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MACRO_BIND, 20)
        session.onButtonADown(32L)
        assertEquals(origMax, session.doc.macros[0].bindings[0].min, 0.001f)
        assertEquals(origMin, session.doc.macros[0].bindings[0].max, 0.001f)

        // 4. Phase 2 Dedicated Mixing Desk: STUDIO DESK JAM preset, auto-labeled strips, expand +4 CH, Mute/Solo/Link, Fader, WAV Rec, JSON persistence!
        val deskIdx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == "STUDIO DESK JAM" }
        assertTrue("STUDIO DESK JAM preset must exist", deskIdx >= 0)
        session.loadFactoryPreset(deskIdx, 40L)
        assertEquals("STUDIO DESK JAM should open secondary viewport on DESK", ViewportMode.DESK, session.viewports[1].mode)
        assertEquals("CH1 auto-labels from DYN·2 patched into DSK·4", "DYN·2", session.deskChannelLabel(0))
        assertEquals("CH2 auto-labels from ACID·3 patched into DSK·4", "ACID·3", session.deskChannelLabel(1))
        assertEquals("CH3 auto-labels from POP·K patched into DSK·4", "POP·K", session.deskChannelLabel(2))
        assertEquals("Unpatched CH5 falls back to CH 5", "CH 5", session.deskChannelLabel(4))

        session.toggleDeskMode(0, 45L)
        assertEquals(ViewportMode.DESK, session.viewports[0].mode)
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 50L)
        painter.draw(px, displayIndex = 0, nowMs = 50L)
        px.end()
        px.begin(960, 540, zoomOutSteps = 0, full = true, nowMs = 52L)
        painter.draw(px, displayIndex = 0, nowMs = 52L)
        px.end()

        // Expand 8 -> 12 -> 16 channels, toggle Mute/Solo/Link & REC ARM, adjust fader, verify JSON round-trip!
        session.viewports[0].focusTargetId = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_DESK_BTN, 16 * 16 + 12)
        session.onButtonADown(55L)
        assertEquals(12, session.doc.desk.visibleChannels)
        session.setDeskDialValue(0 * 16 + 0, 0.90f, 56L)
        assertEquals(0.90f, session.doc.desk.channels[0].gain, 0.001f)
        session.viewports[0].focusTargetId = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_DESK_BTN, 0 * 16 + 2)
        session.onButtonADown(57L)
        assertTrue(session.doc.desk.channels[0].mute)
        val savedJson = session.toJson()
        session.loadJson(savedJson, 60L)
        assertEquals(12, session.doc.desk.visibleChannels)
        assertEquals(0.90f, session.doc.desk.channels[0].gain, 0.001f)
        assertTrue(session.doc.desk.channels[0].mute)

        // 5. Phase 3 Wave 8 Modules: HARMONIC VOCODER LAB + HARM·8 interactive drawbars + WAVE·1 Value Picker + Auto-Tune!
        val vocIdx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == "HARMONIC VOCODER LAB" }
        assertTrue("HARMONIC VOCODER LAB preset must exist", vocIdx >= 0)
        session.loadFactoryPreset(vocIdx, 70L)
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 75L)
        painter.draw(px, displayIndex = 0, nowMs = 75L)
        px.end()
        val wave = session.doc.modules.first { it.kind == ModuleKind.OSC_WAVE1 }
        assertTrue(session.openValuePickerForButton(wave.id, 0, 80L))
        assertEquals(8, session.pickerOptions.size)
        session.executeMenuItem(7, 82L) // CHIP 4-BIT
        assertEquals(7f, session.doc.param(wave.id, 4), 0.01f)
        assertTrue(TuningHelper.editActionsFor(ModuleKind.OSC_WAVE1).isNotEmpty())
        assertTrue(TuningHelper.editActionsFor(ModuleKind.OSC_HARM8).isNotEmpty())
        // Live Voltage Probe appears in footer when focusing a jack!
        val harm = session.doc.modules.first { it.kind == ModuleKind.OSC_HARM8 }
        session.telemetry.outPeaks[harm.id][0] = 3.4f
        session.viewports[0].focusTargetId = TargetId.pack(TargetId.KIND_JACK_OUT, harm.id, 0)
        session.onDpad(0, 0, fine = false, nowMs = 85L)
        // Directly describe jack to confirm live voltage tag
        session.viewports[0].mode = ViewportMode.RACK
        session.onTouchDown(0, session.viewports[0].jackX[TargetId.pack(TargetId.KIND_JACK_OUT, harm.id, 0)] ?: 10, session.viewports[0].jackY[TargetId.pack(TargetId.KIND_JACK_OUT, harm.id, 0)] ?: 10, 0f, 0f, 90L)
        assertTrue("Status should contain live voltage probe tag", session.statusMessage.contains("V]"))
    }

    @Test
    fun cvExpanderWingAttenuvertersLiveRimModAndCollapsedAnchorsWorkEndToEnd() {
        val session = RackSession(NullDspBridge, MemoryPatchStorage)
        val painter = RackPainter(session)
        val px = Px(CaptureSurface())

        // Load STUDIO DESK JAM (contains ACID·3 with 5 un-CV'd dials, FUNC·4 with 10 un-CV'd dials, and DSK·4 with 0!)
        val deskIdx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == "STUDIO DESK JAM" }
        session.loadFactoryPreset(deskIdx, 10L)

        // 1. Option B registry: ACID·3 exposes 5 un-CV'd dials (1-col wing), FUNC·4 exposes 10 (2-col wing), DSK·4 exposes 0!
        val acid = session.doc.modules.first { it.kind == ModuleKind.VOX_ACID }
        val func = session.doc.modules.first { it.kind == ModuleKind.ENV_FUNC4 }
        val dsk  = session.doc.modules.first { it.kind == ModuleKind.PLAY_DSK4 }
        assertEquals(5, CvExpanderRegistry.slotsFor(acid.kind).size)
        assertEquals(10, CvExpanderRegistry.slotsFor(func.kind).size)
        assertEquals(0, CvExpanderRegistry.slotsFor(dsk.kind).size)
        assertTrue(!session.toggleExpandCvModule(dsk.id, 12L))

        // 2. Expand ACID·3 (1-col) & FUNC·4 (2-col), check widths & render cleanly!
        val baseAcidW = acid.displayWidthPx()
        val baseFuncW = func.displayWidthPx()
        assertTrue(session.toggleExpandCvModule(acid.id, 15L))
        assertTrue(session.toggleExpandCvModule(func.id, 16L))
        assertTrue(acid.expanded && acid.displayWidthPx() > baseAcidW + 40)
        assertTrue(func.expanded && func.displayWidthPx() > baseFuncW + 90)

        // Patch FUNC·4 OUT 1 -> ACID·3 CUT CV Expander jack (toPort = 64 + 1)!
        val cvPort = CvExpanderRegistry.CV_PORT_BASE + 1
        val cb = PatchCable(session.doc.nextCableId++, func.id, 0, acid.id, cvPort, 2)
        session.doc.cables += cb
        session.telemetry.outPeaks[func.id][0] = 4.0f // +4.0V live CV!

        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 20L)
        painter.draw(px, displayIndex = 0, nowMs = 20L)
        px.end()

        val expJackTid = TargetId.pack(TargetId.KIND_JACK_IN, acid.id, cvPort)
        assertTrue("Expanded CV jack must be registered in jackX", session.viewports[0].jackX.containsKey(expJackTid))
        assertEquals("CUT CV", ParamFormat.jackName(acid.kind, cvPort, isOut = false))

        // 3. Bipolar Attenuverter dial (default +75%, magnetic 0% center notch, negative inversion, JSON round-trip!)
        assertEquals(0.875f, session.doc.cvAtten(acid.id, 1), 0.001f)
        val deltaPos = session.liveCvExpanderModDelta(acid.id, 1)!!
        assertTrue("Default +75% attenuverter should produce positive mod delta", deltaPos > 0.25f)

        val notch = session.updateDialWithDetent(acid.id, CvExpanderRegistry.CV_ATTEN_BASE + 1, 0.51f, fine = false, nowMs = 25L)
        assertTrue("Center 0% notch should snap cleanly", notch != null)
        assertEquals(0.5f, session.doc.cvAtten(acid.id, 1), 0.001f)
        assertEquals(0.0f, session.liveCvExpanderModDelta(acid.id, 1)!!, 0.001f)

        session.updateCvAtten(acid.id, 1, 0.0f, 28L) // -100% inverted!
        assertTrue("Negative attenuverter must invert modulation delta", session.liveCvExpanderModDelta(acid.id, 1)!! < -0.35f)

        // 4. Collapsing the CV Expander Wing keeps the cable anchored to the right-edge CV badge!
        assertTrue(session.toggleExpandCvModule(acid.id, 30L))
        assertTrue(!acid.expanded)
        assertEquals(baseAcidW, acid.displayWidthPx())
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 35L)
        painter.draw(px, displayIndex = 0, nowMs = 35L)
        px.end()
        assertTrue("Collapsed CV expander cable must stay anchored!", session.viewports[0].jackX.containsKey(expJackTid))

        // 5. JSON round-trip preserves expanded state & cvAtten map!
        val json = session.toJson()
        session.loadJson(json, 40L)
        assertTrue(session.doc.moduleById(func.id)!!.expanded)
        assertEquals(0.0f, session.doc.cvAtten(acid.id, 1), 0.001f)
    }

    @Test
    fun wave9HundredModulesConfAlignAndCannedUnpatchedRacksWorkEndToEnd() {
        val session = RackSession(NullDspBridge, MemoryPatchStorage)
        val painter = RackPainter(session)
        val px = Px(CaptureSurface())

        // 1. CONF menu Rack Align cycles CENTER -> LEFT -> RIGHT -> CENTER and persists!
        assertEquals(RackAlign.CENTER, session.rackAlign)
        session.openMenu(MenuKind.INFO, 10L)
        assertEquals(19, session.menuItemCount())
        session.executeMenuItem(1, 12L) // RACK ALIGN -> LEFT
        assertEquals(RackAlign.LEFT, session.rackAlign)
        assertEquals("LEFT", MemoryPatchStorage.loadStringPref("rack_align", "CENTER"))
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 14L)
        painter.draw(px, displayIndex = 0, nowMs = 14L)
        px.end()
        session.executeMenuItem(1, 16L) // RIGHT
        assertEquals(RackAlign.RIGHT, session.rackAlign)
        session.executeMenuItem(1, 18L) // back to CENTER
        assertEquals(RackAlign.CENTER, session.rackAlign)

        // 2. Canned Unpatched Studio Racks: SOLAR LAB II (24 mods, 3 rows, 0 cables), JUNGLE BREAKS RIG, WEST COAST LAB!
        val solarIdx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == "SOLAR LAB II (UNPATCHED)" }
        assertTrue("SOLAR LAB II (UNPATCHED) must exist", solarIdx >= 0)
        session.loadFactoryPreset(solarIdx, 20L)
        assertEquals(24, session.doc.modules.size)
        assertEquals(3, session.doc.cases[0].rows.size)
        assertEquals(0, session.doc.cables.size)
        px.begin(1920, 1080, zoomOutSteps = 1, full = true, nowMs = 22L)
        painter.draw(px, displayIndex = 0, nowMs = 22L)
        px.end()

        for (rackName in listOf("JUNGLE BREAKS RIG (UNPATCHED)", "WEST COAST LAB (UNPATCHED)")) {
            val idx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == rackName }
            assertTrue("$rackName must exist", idx >= 0)
            session.loadFactoryPreset(idx, 30L)
            assertEquals(0, session.doc.cables.size)
            px.begin(1920, 1080, zoomOutSteps = 1, full = true, nowMs = 32L)
            painter.draw(px, displayIndex = 0, nowMs = 32L)
            px.end()
        }

        // 3. Wave 9 Playable Demo (JUNGLE CHOP LAB) + Value Pickers (BRK·8, OCTA·8, PD·1) + Tuning (PD·1, PHAS·2)!
        val chopIdx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == "JUNGLE CHOP LAB" }
        assertTrue("JUNGLE CHOP LAB must exist", chopIdx >= 0)
        session.loadFactoryPreset(chopIdx, 40L)
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 42L)
        painter.draw(px, displayIndex = 0, nowMs = 42L)
        px.end()

        val brk = session.doc.modules.first { it.kind == ModuleKind.DRM_BRK8 }
        assertTrue(session.openValuePickerForButton(brk.id, 0, 45L))
        assertEquals(6, session.pickerOptions.size) // 5 procedural kits + LIVE IN!
        session.executeMenuItem(2, 46L) // APACHE
        assertEquals(2f, session.doc.param(brk.id, 5), 0.01f)

        val octa = session.doc.modules.first { it.kind == ModuleKind.MOD_OCTA8 }
        assertTrue(session.openValuePickerForButton(octa.id, 0, 48L))
        assertEquals(6, session.pickerOptions.size)

        val pd1 = session.doc.modules.first { it.kind == ModuleKind.OSC_PD1 }
        assertTrue(session.openValuePickerForButton(pd1.id, 0, 50L))
        assertEquals(7, session.pickerOptions.size)
        assertTrue(TuningHelper.editActionsFor(ModuleKind.OSC_PD1).isNotEmpty())
        assertTrue(TuningHelper.editActionsFor(ModuleKind.OSC_PHAS2).isNotEmpty())
    }

    @Test
    fun v017TouchFirstDragReorder16ScalesAndCvExpanderAuditWorkEndToEnd() {
        val session = RackSession(NullDspBridge, MemoryPatchStorage)
        val painter = RackPainter(session)
        val px = Px(CaptureSurface())

        // 1. CV Expander audit: VCF·1 (SVF) exposes RES + ENV + DRV; VCF·2 exposes ENV + DRV; PLL·1 & CLNG·1 match real dials!
        val svfSlots = CvExpanderRegistry.slotsFor(ModuleKind.VCF_SVF).map { it.paramIdx to it.label }
        assertTrue("VCF·1 must expose RES", svfSlots.contains(1 to "RES"))
        assertTrue("VCF·1 must expose ENV", svfSlots.contains(2 to "ENV"))
        assertTrue("VCF·1 must expose DRV", svfSlots.contains(4 to "DRV"))
        assertTrue("VCF·2 must expose ENV", CvExpanderRegistry.slotsFor(ModuleKind.VCF_LADDER).any { it.paramIdx == 2 && it.label == "ENV" })
        assertTrue("DLY·1 must expose FDBK", CvExpanderRegistry.slotsFor(ModuleKind.DLY_BBD).any { it.paramIdx == 1 && it.label == "FDBK" })
        assertTrue("PLL·1 must expose LAG/MULT/RNG", CvExpanderRegistry.slotsFor(ModuleKind.PLL_SYNC).map { it.paramIdx } == listOf(0, 1, 2))
        assertTrue("CLNG·1 must expose DEC(3)/GRIT(4)/SNAP(5)", CvExpanderRegistry.slotsFor(ModuleKind.DRM_CLNG).map { it.paramIdx } == listOf(3, 4, 5))

        // 2. 16 Musical Scales across QNT·2 & Wave 6 scale modules (preserving 0..4!)
        assertEquals(16, ParamFormat.WAVE6_SCALES.size)
        assertEquals(16, ParamFormat.SCALE_FULL_NAMES.size)
        assertEquals(16, ParamFormat.SCALE_MASKS.size)
        assertEquals("CHROM", ParamFormat.WAVE6_SCALES[0])
        assertEquals("DORIAN", ParamFormat.WAVE6_SCALES[4])
        assertEquals("HIRAJ", ParamFormat.WAVE6_SCALES[13])
        assertEquals("DIMIN", ParamFormat.WAVE6_SCALES[15])
        val qnt = session.doc.addModuleToRow(ModuleKind.A156_QUANT, 0, 0)
        assertTrue(session.openValuePickerForButton(qnt.id, 0, 10L))
        assertEquals(16, session.pickerOptions.size)
        session.executeMenuItem(13, 12L) // HIRAJOSHI
        assertEquals(13f, session.doc.param(qnt.id, 0), 0.01f)
        assertEquals("SCALE HIRAJ", ParamFormat.formatParam(ModuleKind.A156_QUANT, 0, 13f))

        // 3. Title-bar Drag-to-Reorder modules (intra-row & cross-row + Undo/Redo!)
        val row0Before = session.doc.cases[0].rows[0].moduleIds.toList()
        assertTrue("Starter row 0 has >= 3 modules", row0Before.size >= 3)
        val draggedId = row0Before[0]
        px.begin(1920, 1080, zoomOutSteps = 2, full = true, nowMs = 20L)
        painter.draw(px, displayIndex = 0, nowMs = 20L)
        px.end()

        val titleTid = TargetId.pack(TargetId.KIND_HEADER, draggedId, TargetId.HDR_MOD_TITLE)
        val tx = session.viewports[0].hits.cxOf(titleTid)
        val ty = session.viewports[0].hits.cyOf(titleTid)
        val lastRect = session.viewports[0].moduleRects.filter { it.rowIdx == 0 }.maxBy { it.x }
        session.onTouchDown(0, tx, ty, tx.toFloat(), ty.toFloat(), 22L, isTouch = false)
        assertEquals(draggedId, session.dragModPendingId)
        session.onTouchMove(0, lastRect.x + lastRect.w + 10, ty, (lastRect.x + lastRect.w + 10).toFloat(), ty.toFloat(), 24L)
        assertEquals(draggedId, session.dragModId)
        session.onTouchUp(0, lastRect.x + lastRect.w + 10, ty, 26L)
        assertEquals(-1, session.dragModId)
        assertEquals(draggedId, session.doc.cases[0].rows[0].moduleIds.last())
        session.undo(28L)
        assertEquals(draggedId, session.doc.cases[0].rows[0].moduleIds.first())

        // Cross-row move directly via moveModuleToSlot
        assertTrue(session.doc.moveModuleToSlot(draggedId, 0, 1, 0))
        assertEquals(draggedId, session.doc.cases[0].rows[1].moduleIds.first())

        // 4. Touch-First UX: Bottom Touch Bar (AUTO/ON/OFF persisted in CONF) & Tap-vs-Swipe Menu Scrolling + Category Swipe!
        session.isTouchDevice = true
        session.gamepadConnected = false
        assertTrue("AUTO Touch Bar shows on touch-only device", session.showTouchBar())
        session.gamepadConnected = true
        assertTrue("AUTO Touch Bar auto-hides when gamepad connected", !session.showTouchBar())
        session.openMenu(MenuKind.INFO, 30L)
        session.executeMenuItem(2, 32L) // Touch Bar AUTO -> ON
        assertEquals(TouchBarMode.ON, session.touchBarMode)
        assertTrue("ON Touch Bar shows even with gamepad", session.showTouchBar())
        assertEquals("ON", MemoryPatchStorage.loadStringPref("touch_bar", "AUTO"))
        session.executeMenuItem(2, 34L) // ON -> OFF
        assertTrue(!session.showTouchBar())
        session.executeMenuItem(2, 36L) // OFF -> AUTO
        session.gamepadConnected = false
        session.menuKind = MenuKind.NONE

        // Render portrait phone screen with Touch Bar & open PATCHES to test swipe-scroll vs tap!
        px.begin(1080, 1920, zoomOutSteps = 0, full = true, nowMs = 40L)
        painter.draw(px, displayIndex = 0, nowMs = 40L)
        px.end()

        for (i in 1..6) MemoryPatchStorage.saveNamedPatch("SWIPE_TEST_$i", session.toJson())
        session.openMenu(MenuKind.PATCHES, 42L)
        session.patchMenuTab = 2 // MY SAVES tab with 15 rows overflows portrait modal so swipe-scroll advances cleanly
        px.begin(1080, 1920, zoomOutSteps = 0, full = true, nowMs = 44L)
        painter.draw(px, displayIndex = 0, nowMs = 44L)
        px.end()
        val item0Tid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_ITEM, 0)
        val ix = session.viewports[0].hits.cxOf(item0Tid)
        val iy = session.viewports[0].hits.cyOf(item0Tid)
        // Swipe UP by 64px on row 0: MUST scroll list WITHOUT executing row 0!
        val nameBeforeSwipe = session.doc.name
        session.onTouchDown(0, ix, iy, ix.toFloat(), iy.toFloat(), 46L, isTouch = true)
        session.onTouchMove(0, ix, iy - 64, ix.toFloat(), (iy - 64).toFloat(), 48L)
        session.onTouchUp(0, ix, iy - 64, 50L)
        for (i in 1..6) MemoryPatchStorage.deleteNamedPatch("SWIPE_TEST_$i")
        assertEquals("Swipe scroll must NOT fire row 0", MenuKind.PATCHES, session.menuKind)
        assertEquals(nameBeforeSwipe, session.doc.name)
        assertTrue("Swipe scroll must advance menuScrollOffset > 0", session.menuScrollOffset > 0)

        // Horizontal swipe in +MOD switches category cleanly without inserting!
        session.openMenu(MenuKind.ADD_MODULE, 52L)
        val cat0 = session.menuCategory
        px.begin(1080, 1920, zoomOutSteps = 0, full = true, nowMs = 54L)
        painter.draw(px, displayIndex = 0, nowMs = 54L)
        px.end()
        session.onTouchDown(0, 160, 160, 160f, 160f, 56L, isTouch = true)
        session.onTouchMove(0, 110, 162, 110f, 162f, 58L)
        session.onTouchUp(0, 110, 162, 60L)
        assertEquals("Left swipe in +MOD advances category", (cat0 + 1) % ModuleCategory.entries.size, session.menuCategory)
        assertEquals("Category swipe keeps +MOD open", MenuKind.ADD_MODULE, session.menuKind)
    }

    @Test
    fun v018Hardening100ModulePixelBoundsIntegrityLoupeHapticsAndTwoFingerEdit() {
        // 1. Metadata, DefaultParams, CvExpanderRegistry, ModuleGuides & ParamFormat integrity across ALL 100 modules!
        val docProto = PatchDocument.blankPatch()
        for (k in ModuleKind.entries) {
            val defs = docProto.defaultParamsFor(k)
            assertTrue("${k.title} defaultParamsFor(${defs.size}) < numParams(${k.numParams})", defs.size >= k.numParams)
            val slots = CvExpanderRegistry.slotsFor(k)
            val seenP = HashSet<Int>()
            for (sl in slots) {
                assertTrue("${k.title} CV slot ${sl.label} paramIdx=${sl.paramIdx} out of range 0..${k.numParams - 1}", sl.paramIdx in 0 until k.numParams)
                assertTrue("${k.title} CV slot duplicate paramIdx=${sl.paramIdx}", seenP.add(sl.paramIdx))
                assertTrue("${k.title} CV slot label '${sl.label}' blank or too wide (>5 chars)", sl.label.isNotBlank() && sl.label.length <= 5)
            }
            val g = ModuleGuides.guideFor(k)
            assertTrue("${k.title} guide summary blank", g.summary.isNotBlank())
            assertTrue("${k.title} guide howToUse blank", g.howToUse.isNotBlank())
            assertTrue("${k.title} guide patchTip blank", g.patchTip.isNotBlank())
            for (p in 0 until k.numParams) {
                for (v in floatArrayOf(0f, 0.5f, 1f)) {
                    assertTrue(ParamFormat.formatParam(k, p, v).isNotBlank())
                }
                val (pName, pDesc) = ParamFormat.paramMeta(k, p)
                assertTrue("${k.title} param $p meta blank", pName.isNotBlank() && pDesc.isNotBlank())
            }
            for (i in 0 until k.numInputs) {
                val (jn, jd) = ParamFormat.jackMeta(k, i, isOut = false)
                assertTrue("${k.title} IN $i meta blank", jn.isNotBlank() && jd.isNotBlank())
            }
            for (o in 0 until k.numOutputs) {
                val (jn, jd) = ParamFormat.jackMeta(k, o, isOut = true)
                assertTrue("${k.title} OUT $o meta blank", jn.isNotBlank() && jd.isNotBlank())
            }
        }

        // 2. Pixel-Exact Horizontal Bleed Audit across ALL 100 modules (normal, folded, AND CV-expanded)!
        //    Renders each module alone in a centered blank skiff and verifies ZERO pixels bleed outside [x, x+w)!
        val surf = CaptureSurface()
        val px = Px(surf)
        val bleeds = mutableListOf<String>()
        for (k in ModuleKind.entries) {
            val singleDoc = PatchDocument(name = "AUDIT").apply {
                cases += RackCase(0, "AUDIT", mutableListOf(RackRow()))
            }
            val inst = singleDoc.addModuleToRow(k, 0, 0)
            val s = RackSession(NullDspBridge, MemoryPatchStorage, singleDoc)
            s.rackAlign = RackAlign.CENTER
            s.isTouchDevice = false
            s.gamepadConnected = true
            val p = RackPainter(s)

            // Normal render check
            px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 0L)
            p.draw(px, displayIndex = 0, nowMs = 0L)
            px.end()
            val mr = s.viewports[0].moduleRects.firstOrNull { it.modId == inst.id }
            assertTrue("${k.title} must render a ModuleRect", mr != null)
            if (mr != null) {
                val w = surf.lastWidth
                val pixels = surf.lastPixels
                val bg = Cart.NIGHT
                var bleedCount = 0
                var minBleedX = Int.MAX_VALUE
                var maxBleedX = Int.MIN_VALUE
                // Scan interior row band (skip 2px top/bottom Eurorack mounting rails and header/footer)
                val y0 = (mr.y + 3).coerceAtLeast(Cart.HEADER + 2)
                val y1 = (mr.y + mr.h - 4).coerceAtMost(surf.lastHeight - Cart.FOOTER - 2)
                for (yy in y0..y1) {
                    val rowOff = yy * w
                    for (xx in 2 until (w - 2)) {
                        if (xx in (mr.x - 1)..(mr.x + mr.w)) continue // allow 1px focus/frame border
                        if (pixels[rowOff + xx] != bg) {
                            bleedCount++
                            if (xx < minBleedX) minBleedX = xx
                            if (xx > maxBleedX) maxBleedX = xx
                        }
                    }
                }
                if (bleedCount > 0) {
                    bleeds += "${k.title}(w=${k.widthPx}, rect=${mr.x}..${mr.x + mr.w}): $bleedCount px outside (${minBleedX}..${maxBleedX})"
                }
            }

            // Also verify folded & CV-expanded render cleanly with zero exceptions
            if (CvExpanderRegistry.supportsExpander(k)) {
                inst.expanded = true
                px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 10L)
                p.draw(px, displayIndex = 0, nowMs = 10L)
                px.end()
                inst.expanded = false
            }
            inst.folded = true
            px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 20L)
            p.draw(px, displayIndex = 0, nowMs = 20L)
            px.end()
        }
        assertTrue("Module horizontal pixel bleeds detected:\n${bleeds.joinToString("\n")}", bleeds.isEmpty())

        // 3. v0.18.0 Features: 1-finger title long-press does NOT open EDIT; 2-finger hold DOES open EDIT;
        //    Touch Bar has Skiff Switcher; Magnified Knob Loupe docks opposite finger; HapticStrength & KnobLoupe persist!
        val session = RackSession(NullDspBridge, MemoryPatchStorage)
        session.isTouchDevice = true
        session.gamepadConnected = false
        val painter = RackPainter(session)
        px.begin(1080, 1920, zoomOutSteps = 0, full = true, nowMs = 30L)
        painter.draw(px, displayIndex = 0, nowMs = 30L)
        px.end()

        val vco = session.doc.modules.first { it.kind == ModuleKind.VCO_COMPLEX }
        val titleTid = TargetId.pack(TargetId.KIND_HEADER, vco.id, TargetId.HDR_MOD_TITLE)
        val tx = session.viewports[0].hits.cxOf(titleTid)
        val ty = session.viewports[0].hits.cyOf(titleTid)

        // Single-finger long-press with allowModuleEdit = false must NOT open MODULE_EDIT (keeps title drag clean!)
        assertTrue(!session.onTouchLongPress(0, tx, ty, 35L, allowModuleEdit = false))
        assertEquals(MenuKind.NONE, session.menuKind)

        // Two-finger stationary hold over VCO body DOES open MODULE_EDIT for VCO!
        val vcoRect = session.viewports[0].moduleRects.first { it.modId == vco.id }
        assertTrue(session.onTwoFingerHold(0, vcoRect.x + vcoRect.w / 2, vcoRect.y + vcoRect.h / 2, 40L))
        assertEquals(MenuKind.MODULE_EDIT, session.menuKind)
        assertEquals(vco.id, session.menuTargetModId)
        session.menuKind = MenuKind.NONE

        // Touch Bar Skiff Switcher switches Skiff 1 -> Skiff 2 cleanly!
        val skfTid = TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_NEXT_SKIFF)
        assertTrue("Touch Bar must include Skiff Switcher target", session.viewports[0].hits.cxOf(skfTid) > 0)
        val caseBefore = session.viewports[0].caseIndex
        session.onTouchDown(0, session.viewports[0].hits.cxOf(skfTid), session.viewports[0].hits.cyOf(skfTid), 0f, 0f, 45L, isTouch = true)
        assertEquals((caseBefore + 1) % session.doc.cases.size, session.viewports[0].caseIndex)
        // Switch back to Skiff 1
        session.switchDisplayOrCase(46L)

        // Magnified Knob Loupe renders cleanly on left & right dial drag + CONF persistence for KnobLoupe & HapticStrength!
        px.begin(1080, 1920, zoomOutSteps = 0, full = true, nowMs = 50L)
        painter.draw(px, displayIndex = 0, nowMs = 50L)
        px.end()
        val dialTid = TargetId.pack(TargetId.KIND_DIAL, vco.id, 0)
        val dx = session.viewports[0].hits.cxOf(dialTid)
        val dy = session.viewports[0].hits.cyOf(dialTid)
        session.onTouchDown(0, dx, dy, dx.toFloat(), dy.toFloat(), 52L, isTouch = true)
        session.onTouchMove(0, dx, dy - 18, (dx + 72).toFloat(), (dy - 18).toFloat(), 54L)
        assertTrue("Sliding sideways >64px engages FINE", session.dialFineActive)
        px.begin(1080, 1920, zoomOutSteps = 0, full = true, nowMs = 56L)
        painter.draw(px, displayIndex = 0, nowMs = 56L)
        px.end()
        session.onTouchUp(0, dx, dy - 18, 58L)
        assertTrue(!session.dialFineActive)

        session.openMenu(MenuKind.INFO, 60L)
        assertEquals(19, session.menuItemCount())
        session.executeMenuItem(4, 62L) // KNOB LOUPE ON -> TOUCH
        assertEquals(KnobLoupeMode.TOUCH, session.knobLoupeMode)
        assertEquals("TOUCH", MemoryPatchStorage.loadStringPref("knob_loupe", "ON"))
        session.executeMenuItem(5, 64L) // HAPTICS CRISP -> STRONG
        assertEquals(HapticStrength.STRONG, session.hapticStrength)
        assertEquals("STRONG", MemoryPatchStorage.loadStringPref("haptic_strength", "CRISP"))
        session.executeMenuItem(5, 66L) // STRONG -> OFF
        assertEquals(HapticStrength.OFF, session.hapticStrength)
        assertTrue(!session.hapticsEnabled)
        session.executeMenuItem(5, 68L) // OFF -> SOFT
        session.executeMenuItem(5, 70L) // SOFT -> CRISP
        assertEquals(HapticStrength.CRISP, session.hapticStrength)
        assertTrue(session.hapticsEnabled)
        session.executeMenuItem(4, 72L) // TOUCH -> OFF
        session.executeMenuItem(4, 74L) // OFF -> ON
        assertEquals(KnobLoupeMode.ON, session.knobLoupeMode)

        // 4. Corrupted JSON recovery & deleting a module bound to Macro + CV Expander cables leaves zero stale refs!
        val beforeName = session.doc.name
        session.loadJson("{not valid json!!!", 80L)
        assertEquals("Invalid JSON must not clobber active patch", beforeName, session.doc.name)
        session.bindMacroToDial(0, vco.id, 0, 82L)
        assertTrue(session.doc.macros[0].bindings.any { it.modId == vco.id })
        assertTrue(session.doc.removeModuleById(vco.id))
        assertTrue("Macro bindings to deleted module must be cleaned", session.doc.macros[0].bindings.none { it.modId == vco.id })
        assertTrue("Cables to deleted module must be cleaned", session.doc.cables.none { it.fromModule == vco.id || it.toModule == vco.id })
    }

    @Test
    fun v019Grid8Wide16AutosaveTextPromptsAndShareExportWorkEndToEnd() {
        // 1. GRID·8 optional ALL 16 wide faceplate mode (200px -> 348px) with pixel-exact zero-bleed verification!
        val gDoc = PatchDocument(name = "GRID16").apply {
            cases += RackCase(0, "GRID16", mutableListOf(RackRow()))
        }
        val grid = gDoc.addModuleToRow(ModuleKind.SEQ_GRID8, 0, 0)
        val session = RackSession(NullDspBridge, MemoryPatchStorage, gDoc)
        session.rackAlign = RackAlign.CENTER
        session.gamepadConnected = true
        val painter = RackPainter(session)
        val surf = CaptureSurface()
        val px = Px(surf)

        assertEquals(ModuleKind.SEQ_GRID8.widthPx, grid.baseWidthPx())
        // Tap page button twice: 1-8 (0) -> 9-16 (1) -> ALL 16 WIDE (2)
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 10L)
        painter.draw(px, displayIndex = 0, nowMs = 10L)
        px.end()
        val pgBtnTid = TargetId.pack(TargetId.KIND_BTN, grid.id, 1)
        val pbx = session.viewports[0].hits.cxOf(pgBtnTid)
        val pby = session.viewports[0].hits.cyOf(pgBtnTid)
        session.onTouchDown(0, pbx, pby, 0f, 0f, 12L, isTouch = false)
        session.onTouchUp(0, pbx, pby, 13L)
        assertEquals(1f, session.doc.param(grid.id, 19), 0.01f)
        session.onTouchDown(0, pbx, pby, 0f, 0f, 14L, isTouch = false)
        session.onTouchUp(0, pbx, pby, 15L)
        assertEquals(2f, session.doc.param(grid.id, 19), 0.01f)
        assertEquals(348, grid.baseWidthPx())

        // Render wide 16-step GRID·8 alone & verify ZERO horizontal pixel bleed outside its 348px frame!
        px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 20L)
        painter.draw(px, displayIndex = 0, nowMs = 20L)
        px.end()
        val mr = session.viewports[0].moduleRects.first { it.modId == grid.id }
        assertEquals(348, mr.w)
        var bleedPx = 0
        for (yy in (mr.y + 3)..(mr.y + mr.h - 4)) {
            val rowOff = yy * surf.lastWidth
            for (xx in 2 until (surf.lastWidth - 2)) {
                if (xx in (mr.x - 1)..(mr.x + mr.w)) continue
                if (surf.lastPixels[rowOff + xx] != Cart.NIGHT) bleedPx++
            }
        }
        assertEquals("GRID·8 WIDE 16 must have 0 horizontal bleed pixels", 0, bleedPx)

        // Toggle step 12 (0-based bit 11) on channel 3 (ch=2) directly in WIDE 16 mode!
        val padTid = TargetId.pack(TargetId.KIND_BTN, grid.id, 100 + 2 * 16 + 11)
        val padX = session.viewports[0].hits.cxOf(padTid)
        val padY = session.viewports[0].hits.cyOf(padTid)
        assertTrue("Wide 16 step 12 pad must exist in HitMap", padX > 0)
        val beforeCh2 = session.doc.param(grid.id, 2).toInt()
        session.onTouchDown(0, padX, padY, 0f, 0f, 22L, isTouch = false)
        session.onTouchUp(0, padX, padY, 23L)
        val afterCh2 = session.doc.param(grid.id, 2).toInt()
        assertEquals("Bit 11 on CH3 must flip", beforeCh2 xor (1 shl 11), afterCh2)

        // 2. Session Autosave & Restore round-trip
        session.doc.name = "MY AUTOSAVE JAM"
        assertTrue(session.saveAutosaveNow())
        val fresh = RackSession(NullDspBridge, MemoryPatchStorage)
        assertTrue(fresh.restoreAutosaveIfPresent(30L))
        assertEquals("MY AUTOSAVE JAM", fresh.doc.name)
        assertEquals(1, fresh.doc.modules.size)
        assertEquals(348, fresh.doc.modules[0].baseWidthPx())

        // 3. Phone Text Input Prompts (+MOD search box & Named Patch save) + Share / Import / WAV Export callbacks
        var promptedTitle = ""
        var sharedName = ""
        var sharedJson = ""
        var importRequested = false
        var sharedWav = ""
        var exportedWav = ""
        fresh.gamepadConnected = false
        fresh.isTouchDevice = true
        fresh.onRequestTextInput = { title, _, _, onRes ->
            promptedTitle = title
            onRes(if (title.contains("FIND")) "BRK" else "MIDNIGHT BREAK")
        }
        fresh.onSharePatch = { nm, js -> sharedName = nm; sharedJson = js }
        fresh.onImportPatchRequested = { importRequested = true }
        fresh.onShareWavTake = { fn -> sharedWav = fn }
        fresh.onExportWavTake = { fn -> exportedWav = fn }
        fresh.diagnostics.wavTakes = listOf("patchcart_take_001.wav")

        val p2 = RackPainter(fresh)
        fresh.openMenu(MenuKind.ADD_MODULE, 40L)
        px.begin(1080, 1920, zoomOutSteps = 0, full = true, nowMs = 42L)
        p2.draw(px, displayIndex = 0, nowMs = 42L)
        px.end()
        val searchBoxTid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_SEARCH_BOX, 0)
        val sbx = fresh.viewports[0].hits.cxOf(searchBoxTid)
        val sby = fresh.viewports[0].hits.cyOf(searchBoxTid)
        fresh.onTouchDown(0, sbx, sby, sbx.toFloat(), sby.toFloat(), 44L, isTouch = true)
        fresh.onTouchUp(0, sbx, sby, 45L)
        assertEquals("FIND MODULE", promptedTitle)
        assertEquals("BRK", fresh.menuSearchQuery)

        // PATCHES (MY SAVES tab): Share Current, Import JSON, and Save Named Patch via prompt
        fresh.openMenu(MenuKind.PATCHES, 50L)
        fresh.patchMenuTab = 2
        px.begin(1080, 1920, zoomOutSteps = 0, full = true, nowMs = 52L)
        p2.draw(px, displayIndex = 0, nowMs = 52L)
        px.end()
        val shareTid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_PATCH_SHARE, 0)
        val impTid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_PATCH_IMPORT, 0)
        fresh.onTouchDown(0, fresh.viewports[0].hits.cxOf(shareTid), fresh.viewports[0].hits.cyOf(shareTid), 0f, 0f, 54L, isTouch = true)
        fresh.onTouchUp(0, fresh.viewports[0].hits.cxOf(shareTid), fresh.viewports[0].hits.cyOf(shareTid), 55L)
        assertEquals("MY AUTOSAVE JAM", sharedName)
        assertTrue(sharedJson.contains("SEQ_GRID8"))
        fresh.onTouchDown(0, fresh.viewports[0].hits.cxOf(impTid), fresh.viewports[0].hits.cyOf(impTid), 0f, 0f, 56L, isTouch = true)
        fresh.onTouchUp(0, fresh.viewports[0].hits.cxOf(impTid), fresh.viewports[0].hits.cyOf(impTid), 57L)
        assertTrue(importRequested)
        fresh.saveNamedPatchQuick(58L)
        assertEquals("MIDNIGHT BREAK", fresh.doc.name)
        assertTrue(MemoryPatchStorage.listNamedPatches().contains("MIDNIGHT BREAK"))

        // CONF: WAV Take Share & Music Export buttons
        fresh.openMenu(MenuKind.INFO, 60L)
        px.begin(1080, 1920, zoomOutSteps = 0, full = true, nowMs = 62L)
        p2.draw(px, displayIndex = 0, nowMs = 62L)
        px.end()
        val wavShareTid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_WAV_SHARE, 0)
        val wavExpTid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_WAV_EXPORT, 0)
        fresh.onTouchDown(0, fresh.viewports[0].hits.cxOf(wavShareTid), fresh.viewports[0].hits.cyOf(wavShareTid), 0f, 0f, 64L, isTouch = true)
        fresh.onTouchUp(0, fresh.viewports[0].hits.cxOf(wavShareTid), fresh.viewports[0].hits.cyOf(wavShareTid), 65L)
        fresh.onTouchDown(0, fresh.viewports[0].hits.cxOf(wavExpTid), fresh.viewports[0].hits.cyOf(wavExpTid), 0f, 0f, 66L, isTouch = true)
        fresh.onTouchUp(0, fresh.viewports[0].hits.cxOf(wavExpTid), fresh.viewports[0].hits.cyOf(wavExpTid), 67L)
        assertEquals("patchcart_take_001.wav", sharedWav)
        assertEquals("patchcart_take_001.wav", exportedWav)
    }

    @Test
    fun v020WelcomeCardFirstPatchSpotlightCuratedTabsAndJackClickWorkEndToEnd() {
        // 1. Curated Featured Live Presets (all 6 macros pre-bound + cables) & 5 Prebuilt Unpatched Systems (0 cables)
        assertEquals(8, PatchDocument.FEATURED_PRESETS.size)
        assertEquals(5, PatchDocument.PREBUILT_SYSTEMS.size)
        for (entry in PatchDocument.FEATURED_PRESETS) {
            assertTrue("${entry.name} must have subtitle", entry.subtitle.isNotBlank())
            val d = entry.build()
            assertTrue("${entry.name} must be live-patched", d.cables.isNotEmpty())
            assertTrue("${entry.name} must pre-bind at least 5 macros", d.macros.count { it.bindings.isNotEmpty() } >= 5)
        }
        for (entry in PatchDocument.PREBUILT_SYSTEMS) {
            assertTrue("${entry.name} must have subtitle", entry.subtitle.isNotBlank())
            val d = entry.build()
            assertEquals("${entry.name} must be completely unpatched (silent)", 0, d.cables.size)
            assertTrue("${entry.name} must include modules", d.modules.size >= 8)
        }
        val polySys = PatchDocument.PREBUILT_SYSTEMS.first { it.name == "POLYRHYTHM STUDIO" }.build()
        val polyGrid = polySys.modules.first { it.kind == ModuleKind.SEQ_GRID8 }
        assertEquals("POLYRHYTHM STUDIO opens GRID·8 in wide 16-step mode", 348, polyGrid.baseWidthPx())

        // 2. First-run Welcome Card + isolated storage + 4-step interactive "60s First Patch" spotlight + Jack Click SFX
        val freshStorage = object : PatchStorage {
            private val bools = HashMap<String, Boolean>()
            private val strs = HashMap<String, String>()
            private var auto: String? = null
            override fun saveSlot(slot: Int, json: String) = true
            override fun loadSlot(slot: Int): String? = null
            override fun slotExists(slot: Int) = false
            override fun saveTheme(name: String) {}
            override fun loadTheme(): String? = null
            override fun saveBoolPref(key: String, value: Boolean) { bools[key] = value }
            override fun loadBoolPref(key: String, default: Boolean): Boolean = bools[key] ?: default
            override fun saveStringPref(key: String, value: String) { strs[key] = value }
            override fun loadStringPref(key: String, default: String): String = strs[key] ?: default
            override fun saveAutosave(json: String): Boolean { auto = json; return true }
            override fun loadAutosave(): String? = auto
        }
        val clicks = mutableListOf<Boolean>()
        val spyDsp = object : DspBridge {
            override fun syncFullPatch(doc: PatchDocument) {}
            override fun setParam(modId: Int, paramIndex: Int, value: Float) {}
            override fun addCable(cable: PatchCable) {}
            override fun removeCable(cableId: Int) {}
            override fun readTelemetry(out: TelemetryFrame) {}
            override fun triggerJackClick(plugIn: Boolean) { clicks += plugIn }
        }
        val session = RackSession(spyDsp, freshStorage)
        val painter = RackPainter(session)
        val px = Px(CaptureSurface())

        assertTrue("First boot with no autosave shows WELCOME card", session.maybeShowWelcome(10L))
        assertEquals(MenuKind.WELCOME, session.menuKind)
        assertEquals(3, session.menuItemCount())
        px.begin(1080, 1920, zoomOutSteps = 0, full = true, nowMs = 12L)
        painter.draw(px, displayIndex = 0, nowMs = 12L)
        px.end()

        // Choose item 1: "⚡ 60s FIRST PATCH (4 STEPS)"
        session.executeMenuItem(1, 14L)
        assertTrue(session.welcomeSeen)
        assertEquals(MenuKind.NONE, session.menuKind)
        assertEquals(0, session.tutorialStep)
        assertTrue("Welcome must not re-open once seen", !session.maybeShowWelcome(15L))

        val vcoId = session.doc.modules.first { it.kind == ModuleKind.VCO_COMPLEX }.id
        val vcfId = session.doc.modules.first { it.kind == ModuleKind.VCF_SVF }.id
        val outId = session.doc.modules.first { it.kind == ModuleKind.OUT_MASTER }.id
        val lfoId = session.doc.modules.first { it.kind == ModuleKind.LFO_NOISE }.id

        fun drawAndPatch(outMod: Int, outPort: Int, inMod: Int, inPort: Int, ts: Long) {
            px.begin(1920, 1080, zoomOutSteps = 2, full = true, nowMs = ts)
            painter.draw(px, displayIndex = 0, nowMs = ts)
            px.end()
            val outTid = TargetId.pack(TargetId.KIND_JACK_OUT, outMod, outPort)
            val inTid = TargetId.pack(TargetId.KIND_JACK_IN, inMod, inPort)
            val ox = session.viewports[0].jackX[outTid]!!
            val oy = session.viewports[0].jackY[outTid]!!
            val ix = session.viewports[0].jackX[inTid]!!
            val iy = session.viewports[0].jackY[inTid]!!
            session.onTouchDown(0, ox, oy, 0f, 0f, ts + 1, isTouch = false)
            session.onTouchUp(0, ox, oy, ts + 2)
            session.onTouchDown(0, ix, iy, 0f, 0f, ts + 3, isTouch = false)
            session.onTouchUp(0, ix, iy, ts + 4)
        }

        // Step 0 -> 1: VCO·1 [SAW] -> VCF·1 [IN]
        drawAndPatch(vcoId, 0, vcfId, 0, 20L)
        assertEquals(1, session.tutorialStep)
        assertEquals(listOf(true), clicks)

        // Step 1 -> 2: VCF·1 [LP] -> OUT·M [L]
        drawAndPatch(vcfId, 0, outId, 0, 30L)
        assertEquals(2, session.tutorialStep)

        // Step 2 -> 3: Turn VCF·1 [CUTOFF] knob
        session.updateParam(vcfId, 0, 0.72f, 35L)
        assertEquals(3, session.tutorialStep)

        // Step 3 -> Step 4 (Lock Rack): LFO·1 [SIN] -> VCF·1 [FM]
        drawAndPatch(lfoId, 0, vcfId, 2, 40L)
        assertEquals(4, session.tutorialStep)
        assertEquals(3, clicks.size)

        // Step 4 -> complete (-1): Tap [LCK] chip in top bar to lock module positions!
        px.begin(1920, 1080, zoomOutSteps = 2, full = true, nowMs = 45L)
        painter.draw(px, displayIndex = 0, nowMs = 45L)
        px.end()
        val lckTid = TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_LOCK)
        val lckX = session.viewports[0].hits.cxOf(lckTid)
        val lckY = session.viewports[0].hits.cyOf(lckTid)
        assertTrue("LCK header chip must be tappable", lckX > 0)
        session.onTouchDown(0, lckX, lckY, lckX.toFloat(), lckY.toFloat(), 46L, isTouch = true)
        session.onTouchUp(0, lckX, lckY, 47L)
        assertTrue("Tapping LCK locks module positions", session.rackLocked)
        assertTrue("rack_locked pref persists", freshStorage.loadBoolPref("rack_locked", false))
        assertEquals("Step 5 completes 60s First Patch guide!", -1, session.tutorialStep)

        // While locked, dragging a module title bar must NOT reorder — it safely pans instead!
        val beforeRow0 = session.doc.cases[0].rows[0].moduleIds.toList()
        val titleTid = TargetId.pack(TargetId.KIND_HEADER, vcoId, TargetId.HDR_MOD_TITLE)
        val tx = session.viewports[0].hits.cxOf(titleTid)
        val ty = session.viewports[0].hits.cyOf(titleTid)
        session.onTouchDown(0, tx, ty, tx.toFloat(), ty.toFloat(), 48L, isTouch = true)
        session.onTouchMove(0, tx + 140, ty, (tx + 140).toFloat(), ty.toFloat(), 49L)
        assertEquals("Locked rack must never start dragModId", -1, session.dragModId)
        session.onTouchUp(0, tx + 140, ty, 50L)
        assertEquals("Locked rack keeps exact module order", beforeRow0, session.doc.cases[0].rows[0].moduleIds)
        // Unlock cleanly for rest of test
        session.toggleRackLock(50L)
        assertTrue(!session.rackLocked)

        // 3. SPLIT VIEW + JACK CLICK toggles in CONF & 3-tab PATCHES navigation!
        var splitCallbacks = 0
        session.onSplitViewChanged = { splitCallbacks++ }
        session.openMenu(MenuKind.INFO, 50L)
        session.executeMenuItem(3, 52L) // SPLIT VIEW AUTO -> ON
        assertEquals(SplitViewMode.ON, session.splitViewMode)
        assertEquals(1, splitCallbacks)
        session.executeMenuItem(6, 54L) // JACK CLICK ON -> OFF
        assertTrue(!session.jackClickEnabled)
        val clicksBefore = clicks.size
        // Unplugging a cable when JACK CLICK is OFF must NOT emit a click!
        drawAndPatch(lfoId, 0, vcfId, 2, 60L) // toggles existing cable off
        assertEquals(clicksBefore, clicks.size)

        // 3-tab PATCHES modal: PRESETS (7) -> SYSTEMS (6) -> MY SAVES
        session.openMenu(MenuKind.PATCHES, 70L)
        assertEquals(0, session.patchMenuTab)
        assertEquals(PatchDocument.FEATURED_PRESETS.size, session.menuItemCount())
        px.begin(1080, 1920, zoomOutSteps = 0, full = true, nowMs = 72L)
        painter.draw(px, displayIndex = 0, nowMs = 72L)
        px.end()
        session.onDpad(+1, 0, false, 74L) // tab 0 -> 1 (SYSTEMS)
        assertEquals(1, session.patchMenuTab)
        assertEquals(6, session.menuItemCount())
        session.executeMenuItem(4, 76L) // Load POLYRHYTHM STUDIO
        assertEquals("POLYRHYTHM STUDIO", session.doc.name)
        assertEquals(0, session.doc.cables.size)
    }

    @Test
    fun v100rc2PhoneCrossScreenCableDragAutoPanAndTapPanTapWorkEndToEnd() {
        val session = RackSession(NullDspBridge, MemoryPatchStorage)
        session.isTouchDevice = true
        session.gamepadConnected = false
        session.startFirstPatchTutorial(10L)
        val painter = RackPainter(session)
        val px = Px(CaptureSurface())

        val vcoId = session.doc.modules.first { it.kind == ModuleKind.VCO_COMPLEX }.id
        val vcfId = session.doc.modules.first { it.kind == ModuleKind.VCF_SVF }.id
        val outId = session.doc.modules.first { it.kind == ModuleKind.OUT_MASTER }.id
        val vcoSaw = TargetId.pack(TargetId.KIND_JACK_OUT, vcoId, 0)
        val vcfIn = TargetId.pack(TargetId.KIND_JACK_IN, vcfId, 0)
        val vcfLp = TargetId.pack(TargetId.KIND_JACK_OUT, vcfId, 0)
        val outL = TargetId.pack(TargetId.KIND_JACK_IN, outId, 0)

        fun drawPhone(ts: Long) {
            px.begin(1080, 1920, zoomOutSteps = 0, full = true, nowMs = ts)
            painter.draw(px, displayIndex = 0, nowMs = ts)
            px.end()
        }

        // Portrait phone (px.w = 270): OUT·M is off-screen to the right (maxScrollX > 250)!
        drawPhone(20L)
        assertTrue("STUDIO STARTER must overflow horizontally on portrait phone", session.viewports[0].maxScrollX > 250)
        assertTrue("OUT·M [L] starts off-screen right", session.viewports[0].jackX[outL]!! > session.viewports[0].viewW)

        // Method C: Start dragging cable from VCO·1 [SAW] -> 2-finger pan promotes to pendingJackId (never breaks!) -> tap VCF·1 [IN]!
        val sX = session.viewports[0].jackX[vcoSaw]!!
        val sY = session.viewports[0].jackY[vcoSaw]!!
        session.onTouchDown(0, sX, sY, sX.toFloat(), sY.toFloat(), 22L, isTouch = true)
        session.onTouchMove(0, sX + 12, sY, (sX + 12).toFloat(), sY.toFloat(), 24L)
        assertEquals(vcoSaw, session.dragCableFromTarget)
        session.onTwoFingerPan(0, -10, 0)
        assertEquals("2-finger pan must promote active cable drag to pendingJackId", vcoSaw, session.viewports[0].pendingJackId)
        drawPhone(26L)
        val viX = session.viewports[0].jackX[vcfIn]!!
        val viY = session.viewports[0].jackY[vcfIn]!!
        session.onTouchDown(0, viX, viY, viX.toFloat(), viY.toFloat(), 28L, isTouch = true)
        session.onTouchUp(0, viX, viY, 29L)
        assertEquals("Step 1 completes after 2-finger pan + tap", 1, session.tutorialStep)

        // Method A: Tap VCF·1 [LP] -> 1-finger pan across screen to OUT·M -> tap OUT·M [L]!
        drawPhone(30L)
        val lpX = session.viewports[0].jackX[vcfLp]!!
        val lpY = session.viewports[0].jackY[vcfLp]!!
        session.onTouchDown(0, lpX, lpY, lpX.toFloat(), lpY.toFloat(), 32L, isTouch = true)
        session.onTouchUp(0, lpX, lpY, 33L)
        assertEquals("Tap picks VCF·1 [LP] as pendingJackId", vcfLp, session.viewports[0].pendingJackId)
        // Pan right in 2 safe skiff-rail 1-finger drags (above Row 0 at y = Cart.HEADER + 2)
        val railY = org.cartridgeui.Cart.HEADER + 2
        repeat(3) { step ->
            val t = 40L + step * 10L
            session.onTouchDown(0, 220, railY, 220f, railY.toFloat(), t, isTouch = true)
            session.onTouchMove(0, 40, railY, 40f, railY.toFloat(), t + 2)
            session.onTouchUp(0, 40, railY, t + 4)
            drawPhone(t + 6)
        }
        assertEquals("1-finger panning MUST preserve pendingJackId!", vcfLp, session.viewports[0].pendingJackId)
        val olX = session.viewports[0].jackX[outL]!!
        val olY = session.viewports[0].jackY[outL]!!
        assertTrue("OUT·M [L] is now on-screen after panning", olX in 10 until (session.viewports[0].viewW - 10))
        session.onTouchDown(0, olX, olY, olX.toFloat(), olY.toFloat(), 80L, isTouch = true)
        session.onTouchUp(0, olX, olY, 81L)
        assertEquals("Step 2 completes via tap -> 1-finger pan -> tap!", 2, session.tutorialStep)
        assertEquals(-1, session.viewports[0].pendingJackId)

        // Method B: Drag cable to right screen edge -> edge auto-pan glides scrollX right automatically!
        session.viewports[0].scrollX = 0
        drawPhone(90L)
        val lpX2 = session.viewports[0].jackX[vcfLp]!!
        val lpY2 = session.viewports[0].jackY[vcfLp]!!
        session.onTouchDown(0, lpX2, lpY2, lpX2.toFloat(), lpY2.toFloat(), 92L, isTouch = true)
        // Drag finger near right edge (x = viewW - 8)
        val edgeX = session.viewports[0].viewW - 8
        session.onTouchMove(0, edgeX, lpY2, edgeX.toFloat(), lpY2.toFloat(), 94L)
        for (f in 1..25) {
            drawPhone(94L + f * 16L)
        }
        assertTrue("Holding dragged cable at right edge must auto-pan scrollX > 80 (got ${session.viewports[0].scrollX})", session.viewports[0].scrollX > 80)
        assertEquals(+1, session.edgeAutoPanDirX)
        session.onTouchUp(0, edgeX, lpY2, 600L)
        assertEquals(0, session.edgeAutoPanDirX)

        // Stationary tap on empty rail DOES cancel pendingJackId cleanly!
        session.viewports[0].scrollX = 0
        drawPhone(620L)
        session.viewports[0].pendingJackId = vcfLp
        session.onTouchDown(0, 200, railY, 200f, railY.toFloat(), 622L, isTouch = true)
        session.onTouchUp(0, 200, railY, 624L)
        assertEquals("Stationary tap on empty space cancels pendingJackId", -1, session.viewports[0].pendingJackId)

        // Header stability: CPU% jumping from 1-digit to 2-digit must NEVER shift header chips!
        val helpTid = TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_HELP)
        val muteTid = TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_MUTE)
        session.telemetry.cpuLoadPct = 4f
        drawPhone(640L)
        val helpX1 = session.viewports[0].hits.cxOf(helpTid)
        val muteX1 = session.viewports[0].hits.cxOf(muteTid)
        session.telemetry.cpuLoadPct = 42f
        drawPhone(650L)
        assertEquals("Header ? chip must not shift when CPU% changes digits", helpX1, session.viewports[0].hits.cxOf(helpTid))
        assertEquals("Header MUTE chip must not shift when CPU% changes digits", muteX1, session.viewports[0].hits.cxOf(muteTid))

        // Touch-Bar PAN mode toggle: blocks accidental knob/jack edits and pans cleanly anywhere over modules!
        val panTid = TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_PAN_MODE)
        val panX = session.viewports[0].hits.cxOf(panTid)
        val panY = session.viewports[0].hits.cyOf(panTid)
        assertTrue("PAN toggle must be present in bottom Touch Bar", panX > 0)
        session.onTouchDown(0, panX, panY, panX.toFloat(), panY.toFloat(), 660L, isTouch = true)
        session.onTouchUp(0, panX, panY, 661L)
        assertTrue("Tapping PAN engages touchPanMode", session.touchPanMode)

        // Dragging directly over VCF·1 CUTOFF dial in PAN mode must pan scrollX and NOT change CUTOFF!
        drawPhone(665L)
        val cutTid = TargetId.pack(TargetId.KIND_DIAL, vcfId, 0)
        val cutX = session.viewports[0].hits.cxOf(cutTid)
        val cutY = session.viewports[0].hits.cyOf(cutTid)
        val cutBefore = session.doc.param(vcfId, 0)
        val scrollBefore = session.viewports[0].scrollX
        session.onTouchDown(0, cutX, cutY, cutX.toFloat(), cutY.toFloat(), 670L, isTouch = true)
        session.onTouchMove(0, cutX - 60, cutY - 40, (cutX - 60).toFloat(), (cutY - 40).toFloat(), 672L)
        session.onTouchUp(0, cutX - 60, cutY - 40, 674L)
        assertEquals("PAN mode must NOT change knob values", cutBefore, session.doc.param(vcfId, 0), 0.0001f)
        assertTrue("PAN mode must pan rack right when dragging over a knob", session.viewports[0].scrollX > scrollBefore + 30)
        // Tapping PAN again returns to normal EDIT mode
        drawPhone(680L)
        session.onTouchDown(0, panX, panY, panX.toFloat(), panY.toFloat(), 682L, isTouch = true)
        session.onTouchUp(0, panX, panY, 683L)
        assertTrue("Second tap exits touchPanMode", !session.touchPanMode)
    }

    @Test
    fun v100rc6StudioWideModeZeroBleedAndInteractiveControlsWorkAcrossAll8FlagshipModules() {
        val wideKinds = listOf(
            ModuleKind.SEQ_DUAL8,
            ModuleKind.SEQ_GRID8,
            ModuleKind.FX_RAIN8,
            ModuleKind.JOY_AXIS,
            ModuleKind.DRM_BRK8,
            ModuleKind.OSC_HARM8,
            ModuleKind.FX_VOC8,
            ModuleKind.MOD_CURV8,
            ModuleKind.SCOP_CRT,
            ModuleKind.SEQ_STAG8,
            ModuleKind.SEQ_DICE1,
            ModuleKind.FX_LOOP4,
            ModuleKind.CV_MRPH4,
            ModuleKind.SEQ_PROB4,
        )
        assertEquals(14, ModuleKind.entries.count { it.supportsWideMode() })

        // 1. Pixel-exact 0 horizontal bleed audit across ALL 8 Studio Wide Mode modules!
        val surf = CaptureSurface()
        val px = Px(surf)
        for (kind in wideKinds) {
            val d = PatchDocument(name = "WIDE_${kind.name}").apply {
                cases += RackCase(0, "WIDE", mutableListOf(RackRow()))
            }
            val inst = d.addModuleToRow(kind, 0, 0)
            val s = RackSession(NullDspBridge, MemoryPatchStorage, d)
            s.rackAlign = RackAlign.CENTER
            s.gamepadConnected = true
            // Toggle Wide Mode via MODULE_EDIT action index 8 (right after FOLD!)
            s.menuTargetModId = inst.id
            s.menuKind = MenuKind.MODULE_EDIT
            s.executeMenuItem(8, 10L)
            assertTrue("${kind.title} must enter Studio Wide Mode via EDIT", inst.isWideActive())
            assertEquals(kind.wideWidthPx(), inst.baseWidthPx())

            val p = RackPainter(s)
            px.begin(1920, 1080, zoomOutSteps = 0, full = true, nowMs = 20L)
            p.draw(px, displayIndex = 0, nowMs = 20L)
            px.end()

            val mr = s.viewports[0].moduleRects.first { it.modId == inst.id }
            assertEquals("${kind.title} drawn width must match wideWidthPx()", kind.wideWidthPx(), mr.w)
            var bleedPx = 0
            for (yy in (mr.y + 3)..(mr.y + mr.h - 4)) {
                val rowOff = yy * surf.lastWidth
                for (xx in 2 until (surf.lastWidth - 2)) {
                    if (xx in (mr.x - 1)..(mr.x + mr.w)) continue
                    if (surf.lastPixels[rowOff + xx] != Cart.NIGHT) bleedPx++
                }
            }
            assertEquals("${kind.title} Studio Wide Mode must have 0 horizontal bleed pixels", 0, bleedPx)
        }

        // 2. Verify RAIN·8 Wide direct pattern/mode/tap pills, BRK·8 Wide direct kit pills, JOY·1 Wide 140×140 pad, & JSON round-trip!
        val doc = PatchDocument(name = "WIDE_INTERACT").apply {
            cases += RackCase(0, "WIDE", mutableListOf(RackRow()))
        }
        val rain = doc.addModuleToRow(ModuleKind.FX_RAIN8, 0, 0)
        val brk = doc.addModuleToRow(ModuleKind.DRM_BRK8, 0, 0)
        val joy = doc.addModuleToRow(ModuleKind.JOY_AXIS, 0, 0)
        val session = RackSession(NullDspBridge, MemoryPatchStorage, doc)
        session.gamepadConnected = true
        session.toggleWideModule(rain.id, 10L)
        session.toggleWideModule(brk.id, 12L)
        session.toggleWideModule(joy.id, 14L)
        // Wide Mode + CV Expander Wing compose cleanly!
        session.toggleExpandCvModule(rain.id, 16L)
        assertTrue(rain.displayWidthPx() > rain.baseWidthPx())

        val painter = RackPainter(session)
        px.begin(1920, 1080, zoomOutSteps = 2, full = true, nowMs = 20L)
        painter.draw(px, displayIndex = 0, nowMs = 20L)
        px.end()

        // Tap RAIN·8 direct pattern pill #3 (ACCL -> sub 13), mode pill FRZ (sub 22), & taps=7 (sub 35)
        for ((modId, sub) in listOf(rain.id to 13, rain.id to 22, rain.id to 35, brk.id to 12)) {
            val tid = TargetId.pack(TargetId.KIND_BTN, modId, sub)
            val tx = session.viewports[0].hits.cxOf(tid)
            val ty = session.viewports[0].hits.cyOf(tid)
            assertTrue("Wide direct button ($modId, $sub) must exist in HitMap", tx > 0)
            session.onTouchDown(0, tx, ty, tx.toFloat(), ty.toFloat(), 30L, isTouch = false)
            session.onTouchUp(0, tx, ty, 31L)
        }
        assertEquals(3f, session.doc.param(rain.id, 5), 0.01f)
        assertEquals(2f, session.doc.param(rain.id, 7), 0.01f)
        assertEquals(5f, session.doc.param(rain.id, 6), 0.01f) // 2 + 5 = 7 taps
        assertEquals(2f, session.doc.param(brk.id, 5), 0.01f)  // APACH kit #2

        // JSON persistence round-trip preserves `wide = true`
        val raw = session.toJson()
        val restored = RackSession(NullDspBridge, MemoryPatchStorage)
        assertTrue(restored.loadJson(raw, 40L))
        assertTrue("Restored RAIN·8 stays Wide", restored.doc.modules.first { it.kind == ModuleKind.FX_RAIN8 }.isWideActive())
        assertTrue("Restored JOY·1 stays Wide", restored.doc.modules.first { it.kind == ModuleKind.JOY_AXIS }.isWideActive())
    }

    @Test
    fun v110Wave10R3BlueprintLegacyToggleAndWideControlsWorkEndToEnd() {
        val storage = MemoryPatchStorage
        storage.saveBoolPref("show_legacy_modules", false)
        val session = RackSession(NullDspBridge, storage)
        session.gamepadConnected = true

        // 1. Legacy modules (SLOP·2, POL·2, VCA·2, CHRD·3) are hidden in +MOD by default, shown when CONF toggled ON!
        assertTrue(!session.showLegacyModules)
        session.openMenu(MenuKind.ADD_MODULE, 10L)
        val hiddenAll = ModuleCategory.entries.indices.flatMap { ci ->
            session.menuCategory = ci
            session.modulesInMenuCategory()
        }
        assertEquals(118, hiddenAll.size)
        assertTrue(ModuleKind.SLOP_2 !in hiddenAll)
        assertTrue(ModuleKind.POL_SCALE !in hiddenAll)
        assertTrue(ModuleKind.VCA_MIX !in hiddenAll)
        assertTrue(ModuleKind.CV_CHRD3 !in hiddenAll)
        assertTrue(ModuleKind.SEQ_STAG8 in hiddenAll)
        assertTrue(ModuleKind.FX_LOOP4 in hiddenAll)
        assertTrue(ModuleKind.CV_MRPH4 in hiddenAll)
        assertTrue(ModuleKind.SEQ_PROB4 in hiddenAll)
        assertTrue(ModuleKind.VCF_OTA2 in hiddenAll)
        assertTrue(ModuleKind.MOD_CP3 in hiddenAll)
        assertTrue(ModuleKind.OSC_RING2 in hiddenAll)

        // Toggle via CONF item 8 -> SHOW (ALL 113) and persist!
        session.openMenu(MenuKind.INFO, 15L)
        session.executeMenuItem(8, 16L)
        assertTrue(session.showLegacyModules)
        assertTrue(storage.loadBoolPref("show_legacy_modules", false))
        session.openMenu(MenuKind.ADD_MODULE, 18L)
        val shownAll = ModuleCategory.entries.indices.flatMap { ci ->
            session.menuCategory = ci
            session.modulesInMenuCategory()
        }
        assertEquals(122, shownAll.size)
        assertTrue(ModuleKind.VCA_MIX in shownAll)
        // Reset back to hidden default
        session.toggleShowLegacyModules(20L)
        assertTrue(!session.showLegacyModules)

        // 2. R3 (switchDisplayOrCase) inside +MOD opens MODULE_GUIDE for the highlighted module,
        //    and pressing R3 or B returns cleanly to +MOD preserving menuCursor!
        assertEquals(MenuKind.ADD_MODULE, session.menuKind)
        session.menuCategory = ModuleCategory.SEQ.ordinal
        val seqMods = session.modulesInMenuCategory()
        val stagIdx = seqMods.indexOf(ModuleKind.SEQ_STAG8)
        assertTrue("STAG·8 must be in SEQ category", stagIdx >= 0)
        session.menuCursor = stagIdx
        session.switchDisplayOrCase(30L) // R3 press!
        assertEquals(MenuKind.MODULE_GUIDE, session.menuKind)
        assertEquals(ModuleKind.SEQ_STAG8, session.guideKind)
        assertEquals(MenuKind.ADD_MODULE, session.guideReturnMenu)

        // Pressing R3 again toggles back to ADD_MODULE on the exact same cursor!
        session.switchDisplayOrCase(32L)
        assertEquals(MenuKind.ADD_MODULE, session.menuKind)
        assertEquals(stagIdx, session.menuCursor)

        // Pressing R3 then B also returns to ADD_MODULE preserving cursor!
        session.switchDisplayOrCase(34L)
        assertEquals(MenuKind.MODULE_GUIDE, session.menuKind)
        session.onButtonB(36L)
        assertEquals(MenuKind.ADD_MODULE, session.menuKind)
        assertEquals(stagIdx, session.menuCursor)
        session.onButtonB(38L)
        assertEquals(MenuKind.NONE, session.menuKind)

        // 3. Wave 10 Wide Mode interactive controls (STAG·8 direct pulse/mode pills, DICE·1 locks, LOOP·4 track/rev)!
        val doc = PatchDocument(name = "WAVE10_STUDIO").apply {
            cases += RackCase(0, "W10", mutableListOf(RackRow()))
        }
        val stag = doc.addModuleToRow(ModuleKind.SEQ_STAG8, 0, 0)
        val dice = doc.addModuleToRow(ModuleKind.SEQ_DICE1, 0, 0)
        val loop = doc.addModuleToRow(ModuleKind.FX_LOOP4, 0, 0)
        // Also verify legacy module VCA_MIX still loads cleanly while showLegacyModules == false!
        doc.addModuleToRow(ModuleKind.VCA_MIX, 0, 0)
        val s2 = RackSession(NullDspBridge, storage, doc)
        s2.toggleWideModule(stag.id, 40L)
        s2.toggleWideModule(dice.id, 42L)
        s2.toggleWideModule(loop.id, 44L)
        val surf = CaptureSurface()
        val px = Px(surf)
        val painter = RackPainter(s2)
        px.begin(1920, 1080, zoomOutSteps = 2, full = true, nowMs = 50L)
        painter.draw(px, displayIndex = 0, nowMs = 50L)
        px.end()

        // Tap STAG·8 stage 2 pulse pill (sub 21), DICE·1 RHY lock (sub 1), LOOP·4 track 3 (sub 12) + rev 3 (sub 22)
        for ((modId, sub) in listOf(stag.id to 21, dice.id to 1, loop.id to 12, loop.id to 22)) {
            val tid = TargetId.pack(TargetId.KIND_BTN, modId, sub)
            val tx = s2.viewports[0].hits.cxOf(tid)
            val ty = s2.viewports[0].hits.cyOf(tid)
            assertTrue("Wave 10 Wide button ($modId, $sub) must exist in HitMap", tx > 0)
            s2.onTouchDown(0, tx, ty, tx.toFloat(), ty.toFloat(), 60L, isTouch = false)
            s2.onTouchUp(0, tx, ty, 61L)
        }
        assertEquals(2f, s2.doc.param(stag.id, 9), 0.01f)   // Stage 2 pulses 1 -> 2
        assertEquals(1f, s2.doc.param(dice.id, 2), 0.01f)   // RHY LOCK ON
        assertEquals(2f, s2.doc.param(loop.id, 0), 0.01f)   // TRK 3 selected
        assertEquals(1f, s2.doc.param(loop.id, 18), 0.01f)  // TRK 3 REV ON
    }

    @Test
    fun v111All108ModulesBlueprintControlsAndJacksAuditZeroMisalignedOrMislabeledPins() {
        val session = RackSession(NullDspBridge, MemoryPatchStorage)
        val painter = RackPainter(session)
        val surf = CaptureSurface()
        val px = Px(surf)
        px.begin(1280, 720, zoomOutSteps = 0, full = true, nowMs = 10L)

        // 1. Audit EVERY SINGLE ONE of the 113 Compact Blueprints AND all 14 Studio Wide Blueprints!
        for (kind in ModuleKind.entries) {
            val modes = if (kind.supportsWideMode()) listOf(false, true) else listOf(false)
            for (wide in modes) {
                val tag = if (wide) "${kind.title}[WIDE]" else kind.title
                val faceMinX = 20
                val faceMaxX = 20 + if (wide) kind.wideWidthPx() else kind.widthPx
                val faceMinY = 20
                val faceMaxY = 20 + RackPainter.ROW_HEIGHT_3U

                // 2.CONTROLS audit
                val ctrl = painter.auditGuideCalloutsForTest(px, kind, tab = 1, wide = wide)
                val seenCtrlPins = HashSet<Long>()
                for ((idx, c) in ctrl.withIndex()) {
                    assertTrue(
                        "$tag CONTROLS #${idx + 1} (${c.title}) pin (${c.pinX},${c.pinY}) out of faceplate [$faceMinX..$faceMaxX, $faceMinY..$faceMaxY]",
                        c.pinX in faceMinX..faceMaxX && c.pinY in faceMinY..faceMaxY,
                    )
                    assertTrue(
                        "$tag CONTROLS #${idx + 1} fell back to generic title '${c.title}'",
                        c.title != "Param" && c.title != "${kind.title} Mode" && c.title != kind.title,
                    )
                    assertTrue(
                        "$tag CONTROLS #${idx + 1} (${c.title}) has blank description",
                        c.desc.isNotBlank(),
                    )
                    val key = (c.pinX.toLong() shl 16) or c.pinY.toLong()
                    assertTrue(
                        "$tag CONTROLS #${idx + 1} (${c.title}) collides on exact pin (${c.pinX},${c.pinY})",
                        seenCtrlPins.add(key),
                    )
                }
                if (kind != ModuleKind.SHFT_4 && kind != ModuleKind.BOOL_4) {
                    assertTrue("$tag must have at least 1 Blueprint control callout", ctrl.isNotEmpty())
                }

                // 3.JACKS audit
                val jacks = painter.auditGuideCalloutsForTest(px, kind, tab = 2, wide = wide)
                assertTrue("$tag must have at least 1 Blueprint jack callout", jacks.isNotEmpty())
                val seenJackPins = HashSet<Long>()
                for ((idx, j) in jacks.withIndex()) {
                    assertTrue(
                        "$tag JACKS #${idx + 1} (${j.title}) pin (${j.pinX},${j.pinY}) out of faceplate [$faceMinX..$faceMaxX, $faceMinY..$faceMaxY]",
                        j.pinX in faceMinX..faceMaxX && j.pinY in faceMinY..faceMaxY,
                    )
                    val key = (j.pinX.toLong() shl 16) or j.pinY.toLong()
                    assertTrue(
                        "$tag JACKS #${idx + 1} (${j.title}) collides on exact pin (${j.pinX},${j.pinY})",
                        seenJackPins.add(key),
                    )
                }
            }
        }

        // 2. Exact regression check on TURG·1 (the exact playtest report!):
        //    Must have 5 exact controls in visual top-to-bottom order with ZERO phantom 6th RESERVED param
        //    and Loop Length / Scale Quantizer pinned cleanly to buttons sub=0 and sub=1!
        val turgCtrl = painter.auditGuideCalloutsForTest(px, ModuleKind.SEQ_TURG1, tab = 1)
        assertEquals(5, turgCtrl.size)
        assertEquals("Loop Length", turgCtrl[0].title)
        assertEquals(TargetId.KIND_BTN, turgCtrl[0].targetKind)
        assertEquals(0, turgCtrl[0].subIdx)
        assertEquals("Scale Quantizer", turgCtrl[1].title)
        assertEquals(TargetId.KIND_BTN, turgCtrl[1].targetKind)
        assertEquals(1, turgCtrl[1].subIdx)
        assertTrue("Loop Length pin must be left of Scale Quantizer pin", turgCtrl[0].pinX < turgCtrl[1].pinX)
        assertEquals("Loop Lock", turgCtrl[2].title)
        assertEquals(TargetId.KIND_DIAL, turgCtrl[2].targetKind)
        assertEquals(0, turgCtrl[2].subIdx)
        assertEquals("Octave Range", turgCtrl[3].title)
        assertEquals(TargetId.KIND_DIAL, turgCtrl[3].targetKind)
        assertEquals(2, turgCtrl[3].subIdx)
        assertEquals("Gate Density", turgCtrl[4].title)
        assertEquals(TargetId.KIND_DIAL, turgCtrl[4].targetKind)
        assertEquals(4, turgCtrl[4].subIdx)

        // 3. LANE·8 (consolidated SEQ_DUAL8) Studio Wide Mode (352 px):
        //    16 rotary knobs (A1..A8, B1..B8) + Row A & independent Row B strips + Studio Wide Blueprint toggle!
        val laneDoc = PatchDocument(name = "LANE8_TEST").apply {
            cases += RackCase(0, "L8", mutableListOf(RackRow()))
        }
        val lane = laneDoc.addModuleToRow(ModuleKind.SEQ_DUAL8, 0, 0)
        val mrph = laneDoc.addModuleToRow(ModuleKind.CV_MRPH4, 0, 0)
        val prob = laneDoc.addModuleToRow(ModuleKind.SEQ_PROB4, 0, 0)
        assertEquals("LANE·8", lane.kind.title)
        val laneSess = RackSession(NullDspBridge, MemoryPatchStorage, laneDoc)
        laneSess.toggleWideModule(lane.id, 10L)
        laneSess.toggleWideModule(mrph.id, 11L)
        laneSess.toggleWideModule(prob.id, 12L)
        assertTrue(lane.isWideActive())
        assertEquals(352, lane.baseWidthPx())

        // Opening Blueprint from a Wide module defaults to Wide Blueprint; X (cycleCables) toggles back to Compact!
        laneSess.openModuleGuide(ModuleKind.SEQ_DUAL8, MenuKind.NONE, 15L, wide = lane.isWideActive())
        assertTrue("Wide module opens Wide Blueprint", laneSess.guideWide)
        laneSess.cycleCables(16L)
        assertTrue("Gamepad X toggles Blueprint back to Compact", !laneSess.guideWide)
        laneSess.cycleCables(17L)
        assertTrue("Gamepad X toggles Blueprint back to Wide", laneSess.guideWide)
        laneSess.onButtonB(18L)

        val lanePainter = RackPainter(laneSess)
        px.end()
        px.begin(1920, 1080, zoomOutSteps = 2, full = true, nowMs = 20L)
        lanePainter.draw(px, displayIndex = 0, nowMs = 20L)
        // All 16 physical rotary knobs (A1..A8 = params 5..12, B1..B8 = params 13..20) + Row A & B buttons exist in HitMap!
        for (p in 5..20) {
            val tid = TargetId.pack(TargetId.KIND_DIAL, lane.id, p)
            assertTrue("LANE·8 Wide rotary dial param $p must exist", laneSess.viewports[0].hits.cxOf(tid) > 0)
        }
        for (sub in listOf(0, 1, 2, 3, 4, 5, 6, 7, 10, 17, 20, 21, 22, 23, 24, 25, 26, 27)) {
            val tid = TargetId.pack(TargetId.KIND_BTN, lane.id, sub)
            assertTrue("LANE·8 Wide button sub=$sub must exist", laneSess.viewports[0].hits.cxOf(tid) > 0)
        }
        // Tap Row A FIRST (sub=3 -> 2), RANGE A (sub=4 -> 2=4V), SKIP (sub=5 -> 1) + Row B INDEP (sub=20 -> 1), FIRST B (sub=24 -> 2), DIR B (sub=26 -> 1)
        for (sub in listOf(3, 4, 5, 20, 24, 26)) {
            val tid = TargetId.pack(TargetId.KIND_BTN, lane.id, sub)
            val tx = laneSess.viewports[0].hits.cxOf(tid)
            val ty = laneSess.viewports[0].hits.cyOf(tid)
            laneSess.onTouchDown(0, tx, ty, tx.toFloat(), ty.toFloat(), 30L, isTouch = false)
            laneSess.onTouchUp(0, tx, ty, 31L)
        }
        assertEquals(2f, laneSess.doc.param(lane.id, 29), 0.01f) // FIRST A = 2
        assertEquals(2f, laneSess.doc.param(lane.id, 30), 0.01f) // RANGE A = 4V
        assertEquals(1f, laneSess.doc.param(lane.id, 32), 0.01f) // SKIP OFF = ON
        assertEquals(1f, laneSess.doc.param(lane.id, 35), 0.01f) // ROW B INDEP = ON
        assertEquals(2f, laneSess.doc.param(lane.id, 37), 0.01f) // FIRST B = 2
        assertEquals(1f, laneSess.doc.param(lane.id, 39), 0.01f) // DIR B = REV

        // MRPH·4 Wide corner pill SE (sub=13) + 2D Morph Pad touch (KIND_KEY sub=98)
        val mrphSeTid = TargetId.pack(TargetId.KIND_BTN, mrph.id, 13)
        val msx = laneSess.viewports[0].hits.cxOf(mrphSeTid)
        val msy = laneSess.viewports[0].hits.cyOf(mrphSeTid)
        assertTrue("MRPH·4 Wide SE pill must exist", msx > 0)
        laneSess.onTouchDown(0, msx, msy, msx.toFloat(), msy.toFloat(), 34L, isTouch = false)
        laneSess.onTouchUp(0, msx, msy, 35L)
        assertEquals(3f, laneSess.doc.param(mrph.id, 4), 0.01f) // SE corner selected

        val mrphPadTid = TargetId.pack(TargetId.KIND_KEY, mrph.id, 98)
        val mpx = laneSess.viewports[0].hits.cxOf(mrphPadTid)
        val mpy = laneSess.viewports[0].hits.cyOf(mrphPadTid)
        assertTrue("MRPH·4 Wide 2D pad must exist", mpx > 0)
        laneSess.onTouchDown(0, mpx + 40, mpy + 40, (mpx + 40).toFloat(), (mpy + 40).toFloat(), 36L, isTouch = false)
        laneSess.onTouchUp(0, mpx + 40, mpy + 40, 37L)
        assertTrue("MRPH·4 X moved right of center", laneSess.doc.param(mrph.id, 0) > 0.7f)
        assertTrue("MRPH·4 Y moved south of center", laneSess.doc.param(mrph.id, 1) > 0.7f)

        // PROB·4 Wide direct scene S3 (sub=12) + Lane 2 mute (sub=21)
        for ((sub, expectedParam, expectedVal) in listOf(Triple(12, 2, 2f), Triple(21, 14, 2f))) {
            val tid = TargetId.pack(TargetId.KIND_BTN, prob.id, sub)
            val pxb = laneSess.viewports[0].hits.cxOf(tid)
            val pyb = laneSess.viewports[0].hits.cyOf(tid)
            assertTrue("PROB·4 Wide button sub=$sub must exist", pxb > 0)
            laneSess.onTouchDown(0, pxb, pyb, pxb.toFloat(), pyb.toFloat(), 40L, isTouch = false)
            laneSess.onTouchUp(0, pxb, pyb, 41L)
            assertEquals(expectedVal, laneSess.doc.param(prob.id, expectedParam), 0.01f)
        }
        px.end()
    }

    @Test
    fun topBarScrolledClickThroughClipboardRoundTripAndOrgnCableOptimizer() {
        // 1. Regression test: Top bar clicks MUST win over scrolled-under modules when zoomed in & scrolled down!
        val doc = PatchDocument(name = "SCROLL_HEADER_TEST").apply {
            cases += RackCase(0, "MAIN", mutableListOf(RackRow(), RackRow()))
        }
        val m0 = doc.addModuleToRow(ModuleKind.VCO_COMPLEX, 0, 0)
        val m1 = doc.addModuleToRow(ModuleKind.VCF_SVF, 0, 0)
        val m2 = doc.addModuleToRow(ModuleKind.ENV_ADSR, 0, 0)
        val m3 = doc.addModuleToRow(ModuleKind.DLY_BBD, 0, 0)
        val m4 = doc.addModuleToRow(ModuleKind.SEQ_8, 0, 0)
        val m5 = doc.addModuleToRow(ModuleKind.OUT_MASTER, 0, 0)
        doc.addModuleToRow(ModuleKind.VCO_TZFM, 0, 1)
        doc.addModuleToRow(ModuleKind.VCF_LADDER, 0, 1)
        doc.addModuleToRow(ModuleKind.REV_SPRING, 0, 1)

        val session = RackSession(NullDspBridge, MemoryPatchStorage, doc)
        session.touchBarMode = TouchBarMode.OFF // Desktop / PC mode
        val painter = RackPainter(session)
        val px = Px(CaptureSurface())

        // Render once at zoomed-in 1280x800 (logical 640x400), then scroll DOWN so row 0 sits behind y < Cart.HEADER!
        px.begin(1280, 800, zoomOutSteps = 0, full = true, nowMs = 10L)
        painter.draw(px, displayIndex = 0, nowMs = 10L)
        px.end()
        assertTrue("2-row rack must be vertically scrollable", session.viewports[0].maxScrollY > 40)
        session.viewports[0].scrollY = session.viewports[0].maxScrollY.coerceAtLeast(100)

        px.begin(1280, 800, zoomOutSteps = 0, full = true, nowMs = 20L)
        painter.draw(px, displayIndex = 0, nowMs = 20L)
        px.end()

        // Click MACR in top bar: MUST switch to PERFORM mode, NOT hit any scrolled-up module underneath!
        val macrTid = TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_PERF)
        val macrX = session.viewports[0].hits.cxOf(macrTid)
        val macrY = session.viewports[0].hits.cyOf(macrTid)
        assertTrue("MACR chip must exist in top bar", macrX > 0 && macrY in 0 until Cart.HEADER)
        val hitAtMacr = session.viewports[0].hits.at(macrX, macrY)
        assertEquals("HitMap.at(MACR) must return MACR header target, not scrolled-under module", macrTid, hitAtMacr)
        session.onTouchDown(0, macrX, macrY, macrX.toFloat(), macrY.toFloat(), 30L, isTouch = false)
        session.onTouchUp(0, macrX, macrY, 31L)
        assertEquals(ViewportMode.PERFORM, session.viewports[0].mode)
        // Return to RACK mode & verify right-click in top bar never opens MODULE_EDIT for a scrolled-under module
        session.togglePerformMode(0, 32L)
        assertEquals(ViewportMode.RACK, session.viewports[0].mode)
        assertTrue("Right-click in top bar must be ignored", !session.onTouchLongPress(0, 20, 6, 35L, allowModuleEdit = true))
        assertEquals(MenuKind.NONE, session.menuKind)

        // 2. Patch Clipboard Copy & Paste round-trip + PATCHES tab switch regression (MOD_MENU_PATCH_TAB != MOD_MENU_GUIDE_WIDE)
        var clipboard = ""
        session.onCopyToClipboard = { _, text -> clipboard = text; true }
        session.onReadFromClipboard = { clipboard }

        session.openMenu(MenuKind.PATCHES, 40L)
        px.begin(1280, 800, zoomOutSteps = 0, full = true, nowMs = 45L)
        painter.draw(px, displayIndex = 0, nowMs = 45L)
        px.end()

        // Click MY SAVES tab (sub=2) and verify patchMenuTab switches cleanly!
        val tab2Tid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_PATCH_TAB, 2)
        val t2x = session.viewports[0].hits.cxOf(tab2Tid)
        val t2y = session.viewports[0].hits.cyOf(tab2Tid)
        assertTrue("MY SAVES tab must exist", t2x > 0)
        session.onTouchDown(0, t2x, t2y, t2x.toFloat(), t2y.toFloat(), 46L, isTouch = false)
        session.onTouchUp(0, t2x, t2y, 47L)
        assertEquals(2, session.patchMenuTab)

        // Click COPY CODE button in PATCHES toolbar -> compact PC1: share code!
        val copyTid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_PATCH_COPY, 0)
        val cpx = session.viewports[0].hits.cxOf(copyTid)
        val cpy = session.viewports[0].hits.cyOf(copyTid)
        assertTrue("COPY CODE button must exist", cpx > 0)
        session.onTouchDown(0, cpx, cpy, cpx.toFloat(), cpy.toFloat(), 50L, isTouch = false)
        session.onTouchUp(0, cpx, cpy, 51L)
        assertTrue("COPY CODE must emit PC1: share code", clipboard.startsWith(PatchShareCodec.PREFIX))
        val rawJsonLen = session.toJson().length
        assertTrue("PC1 share code (${clipboard.length}) must be dramatically shorter than JSON ($rawJsonLen)", clipboard.length * 4 < rawJsonLen)

        // Click COPY JSON button -> full readable JSON!
        val copyJsonTid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_PATCH_COPY_JSON, 0)
        val cjx = session.viewports[0].hits.cxOf(copyJsonTid)
        val cjy = session.viewports[0].hits.cyOf(copyJsonTid)
        assertTrue("COPY JSON button must exist", cjx > 0)
        var savedCode = clipboard
        session.onTouchDown(0, cjx, cjy, cjx.toFloat(), cjy.toFloat(), 52L, isTouch = false)
        session.onTouchUp(0, cjx, cjy, 53L)
        assertTrue("COPY JSON must hold readable PatchCart JSON", clipboard.contains("SCROLL_HEADER_TEST") && clipboard.contains("VCO_COMPLEX"))

        // Switch to a blank skiff, then PASTE compact PC1 code (even with chat line-wrapping!) to restore exact patch!
        clipboard = savedCode.chunked(40).joinToString("\n")
        session.newBlankPatch(55L)
        assertEquals("BLANK SKIFF", session.doc.name)
        session.openMenu(MenuKind.PATCHES, 56L)
        px.begin(1280, 800, zoomOutSteps = 0, full = true, nowMs = 57L)
        painter.draw(px, displayIndex = 0, nowMs = 57L)
        px.end()
        val pasteTid = TargetId.pack(TargetId.KIND_BTN, TargetId.MOD_MENU_PATCH_PASTE, 0)
        val psx = session.viewports[0].hits.cxOf(pasteTid)
        val psy = session.viewports[0].hits.cyOf(pasteTid)
        assertTrue("PASTE button must exist", psx > 0)
        session.onTouchDown(0, psx, psy, psx.toFloat(), psy.toFloat(), 60L, isTouch = false)
        session.onTouchUp(0, psx, psy, 61L)
        assertEquals("SCROLL_HEADER_TEST", session.doc.name)
        assertEquals(MenuKind.NONE, session.menuKind)
        assertEquals(9, session.doc.modules.size)

        // 3. ORGN Cable-Optimizing Rack Organizer (shortens messy cables, keeps every module/cable intact, undoable!)
        val messyDoc = PatchDocument(name = "MESSY_PATCH").apply {
            cases += RackCase(0, "MAIN", mutableListOf(RackRow(), RackRow()))
        }
        // Deliberately scrambled layout: OUT_M at far left of row 0, SEQ_8 at far right of row 1, crisscrossing everything!
        val outM = messyDoc.addModuleToRow(ModuleKind.OUT_MASTER, 0, 0)
        val vcf1 = messyDoc.addModuleToRow(ModuleKind.VCF_SVF, 0, 0)
        val env1 = messyDoc.addModuleToRow(ModuleKind.ENV_ADSR, 0, 0)
        val dly1 = messyDoc.addModuleToRow(ModuleKind.DLY_BBD, 0, 0)
        val vco1 = messyDoc.addModuleToRow(ModuleKind.VCO_COMPLEX, 0, 1)
        val rev1 = messyDoc.addModuleToRow(ModuleKind.REV_SPRING, 0, 1)
        val lfo1 = messyDoc.addModuleToRow(ModuleKind.LFO_NOISE, 0, 1)
        val seq1 = messyDoc.addModuleToRow(ModuleKind.SEQ_8, 0, 1)
        // Patch a clean signal chain: SEQ -> VCO -> VCF -> DLY -> REV -> OUT, plus SEQ->ENV->VCF & LFO->VCF
        fun wire(fm: Int, fp: Int, tm: Int, tp: Int) {
            messyDoc.cables += PatchCable(messyDoc.nextCableId++, fm, fp, tm, tp, 0)
        }
        wire(seq1.id, 0, vco1.id, 0)
        wire(seq1.id, 1, env1.id, 0)
        wire(vco1.id, 0, vcf1.id, 0)
        wire(env1.id, 0, vcf1.id, 1)
        wire(lfo1.id, 0, vcf1.id, 2)
        wire(vcf1.id, 0, dly1.id, 0)
        wire(dly1.id, 0, rev1.id, 0)
        wire(rev1.id, 0, outM.id, 0)
        wire(rev1.id, 1, outM.id, 1)

        val origRow0 = messyDoc.cases[0].rows[0].moduleIds.toList()
        val origRow1 = messyDoc.cases[0].rows[1].moduleIds.toList()
        val orgnSess = RackSession(NullDspBridge, MemoryPatchStorage, messyDoc)
        orgnSess.touchBarMode = TouchBarMode.OFF
        val orgnPainter = RackPainter(orgnSess)
        px.begin(1280, 800, zoomOutSteps = 0, full = true, nowMs = 70L)
        orgnPainter.draw(px, displayIndex = 0, nowMs = 70L)
        px.end()

        // Verify ORGN button is rendered in top bar and clicking it improves cable length!
        val orgnTid = TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_ORGANIZE)
        assertTrue("ORGN header button must exist", orgnSess.viewports[0].hits.cxOf(orgnTid) > 0)
        val res = orgnSess.organizeActiveCase(80L)
        assertTrue("ORGN must rearrange scrambled rack", res.changed)
        assertTrue(
            "ORGN must reduce total cable length (${res.beforeWirePx} -> ${res.afterWirePx})",
            res.afterWirePx < res.beforeWirePx,
        )
        assertEquals(8, orgnSess.doc.cases[0].rows.sumOf { it.moduleIds.size })
        assertEquals(9, orgnSess.doc.cables.size)

        // Undo reverts exact pre-ORGN module positions!
        orgnSess.undo(90L)
        assertEquals(origRow0, orgnSess.doc.cases[0].rows[0].moduleIds)
        assertEquals(origRow1, orgnSess.doc.cases[0].rows[1].moduleIds)

        // 4. Universal Yellow CV Modulation Rim Dots (built-in native CV jacks + CV Expander jacks across all 113 modules)
        for (k in ModuleKind.entries) {
            for (lnk in NativeCvMap.linksFor(k)) {
                assertTrue("${k.title} native CV inPort ${lnk.inPort} out of bounds (${k.numInputs})", lnk.inPort in 0 until k.numInputs)
                assertTrue("${k.title} native CV paramIdx ${lnk.paramIdx} out of bounds (${k.numParams})", lnk.paramIdx in 0 until k.numParams)
                if (lnk.attenParamIdx >= 0) {
                    assertTrue("${k.title} native CV attenParamIdx ${lnk.attenParamIdx} out of bounds", lnk.attenParamIdx in 0 until k.numParams)
                }
            }
        }
        val cvDoc = PatchDocument(name = "CV_DOT_TEST").apply {
            cases += RackCase(0, "MAIN", mutableListOf(RackRow()))
        }
        val lfo = cvDoc.addModuleToRow(ModuleKind.LFO_NOISE, 0, 0)
        val vco = cvDoc.addModuleToRow(ModuleKind.VCO_COMPLEX, 0, 0)
        val vcf = cvDoc.addModuleToRow(ModuleKind.VCF_SVF, 0, 0)
        cvDoc.setParam(vcf.id, 2, 0.8f) // ENV AMT = 80%
        // Native CV: LFO OUT A -> VCF CV (inPort 1 -> modulates Cutoff param 0!)
        cvDoc.cables += PatchCable(cvDoc.nextCableId++, lfo.id, 0, vcf.id, 1, 0)
        // Native Pitch CV: LFO OUT A -> VCO V/OCT (inPort 0 -> modulates Pitch param 0!)
        cvDoc.cables += PatchCable(cvDoc.nextCableId++, lfo.id, 0, vco.id, 0, 1)
        // CV Expander: LFO OUT A -> VCF RES expander (64 + 1)
        cvDoc.cables += PatchCable(cvDoc.nextCableId++, lfo.id, 0, vcf.id, CvExpanderRegistry.CV_PORT_BASE + 1, 2)
        val cvSess = RackSession(NullDspBridge, MemoryPatchStorage, cvDoc)
        cvSess.telemetry.outPeaks[lfo.id][0] = 4.0f
        cvSess.telemetry.inPeaks[vcf.id][1] = 4.0f
        cvSess.telemetry.inPeaks[vco.id][0] = 2.0f

        val vcfCutDelta = cvSess.liveKnobModDelta(vcf.id, 0)
        assertTrue("Native VCF CV jack must drive Cutoff modulation dot", vcfCutDelta != null && vcfCutDelta > 0.30f && vcfCutDelta < 0.34f)
        val vcoPitchDelta = cvSess.liveKnobModDelta(vco.id, 0)
        assertTrue("Native VCO V/OCT jack must drive Pitch modulation dot", vcoPitchDelta != null && vcoPitchDelta > 0.48f && vcoPitchDelta < 0.52f)
        val vcfResDelta = cvSess.liveKnobModDelta(vcf.id, 1)
        assertTrue("CV Expander jack must still drive Resonance modulation dot", vcfResDelta != null && vcfResDelta > 0.25f)
        assertEquals(null, cvSess.liveKnobModDelta(vcf.id, 4)) // unpatched Drive knob has no dot!

        // 5. Compact PC1: Share Code lossless round-trip across all Featured Presets + CRC corruption detection!
        for ((idx, entry) in PatchDocument.FEATURED_PRESETS.withIndex()) {
            val s = RackSession(NullDspBridge, MemoryPatchStorage)
            s.loadFeaturedPreset(idx, 100L)
            val fullJson = s.toJson()
            val code = s.toShareCode()
            assertTrue("${entry.name} PC1 code must start with PC1:", code.startsWith(PatchShareCodec.PREFIX))
            assertTrue(
                "${entry.name} PC1 (${code.length} ch) must be at least 4x smaller than JSON (${fullJson.length} ch)",
                code.length * 4 < fullJson.length,
            )
            val decoded = PatchShareCodec.decode(code)
            assertTrue("${entry.name} PC1 decode must succeed", decoded != null)
            assertEquals(s.doc.name, decoded!!.name)
            assertEquals(s.doc.modules.size, decoded.modules.size)
            assertEquals(s.doc.cables.size, decoded.cables.size)
            assertEquals(s.doc.desk.visibleChannels, decoded.desk.visibleChannels)
            assertEquals(s.doc.desk.masterGain, decoded.desk.masterGain, 0.001f)
            // Corrupting a single character must be rejected by CRC-16!
            val badChar = if (code.last() == 'A') 'B' else 'A'
            assertEquals(null, PatchShareCodec.decode(code.dropLast(1) + badChar))
        }
    }

    @Test fun sparseTelemetryAndLiveScenes() {
        val t = TelemetryFrame()
        t.register(128, 0)
        t.register(384, 1)
        t.outPeaks[1][0] = 4f
        assertEquals(4f, t.outPeak(384, 0), 0f)
        assertEquals(0f, t.outPeak(128, 0), 0f)
        t.beginFrame()
        assertEquals(0f, t.outPeak(384, 0), 0f)

        val session = RackSession(NullDspBridge)
        val d = session.doc
        d.macros[0].value = 1f
        d.desk.channels[3].mute = true
        session.sceneAction(5, 0)
        d.macros[0].value = 0f
        d.desk.channels[3].mute = false
        d.barBpm = 120
        d.fadeMs = 500
        session.sceneAction(1, 1000)
        session.advanceLive(1999)
        assertTrue(!d.desk.channels[3].mute)
        session.advanceLive(2250)
        assertTrue(d.desk.channels[3].mute)
        assertEquals(0.5f, d.macros[0].value, 0.001f)
        session.advanceLive(2500)
        assertEquals(1f, d.macros[0].value, 0.001f)
        d.desk.recArm = true
        val decoded = PatchShareCodec.decode(session.toShareCode())!!
        assertEquals(120, decoded.barBpm)
        assertEquals(8, decoded.scenes[0]!!.mutes)
        assertTrue(session.loadJson(session.toJson(), 2600))
        assertTrue(!session.doc.desk.recArm)
    }

    @Test fun preserveExecutionIdsAndLargeMacros() {
        val d = PatchDocument.blankPatch()
        val a = d.addModuleToRow(ModuleKind.SEQ_PROB4, 0, 0)
        val b = d.addModuleToRow(ModuleKind.ADD_PREC, 0, 0)
        d.cases[0].rows[0].moduleIds.reverse()
        for (i in 0..39) d.macros.first().bindings += MacroBinding(a.id, i)
        val restored = PatchShareCodec.decode(PatchShareCodec.encode(d))!!
        assertEquals(b.id, restored.cases.first().rows.first().moduleIds.first())
        assertEquals(40, restored.macros.first().bindings.size)
        assertEquals(a.id, restored.macros.first().bindings.last().modId)
    }

    private class LiveBridge : DspBridge by NullDspBridge {
        val cc = ArrayDeque<Int>()
        var requested = 0
        var takeOp = 0
        var takeState = 0
        var deskArm = 0f
        override fun liveEvent(scene: Boolean): Int {
            if (!scene) return cc.removeFirstOrNull() ?: 0
            return requested.also { requested = 0 }
        }
        override fun readDiagnostics(out: AudioDiagnostics) {
            out.wavTakes = listOf("patchcart_take_123.wav")
        }
        override fun takeCommand(name: String, op: Int, first: Int, last: Int) { takeOp = op }
        override fun takeInfo(data: FloatArray) { data[0] = takeState.toFloat() }
        override fun setDeskMasterParam(paramIdx: Int, value: Float) {
            if (paramIdx == 4) deskArm = value
        }
    }

    private class LiveStorage : PatchStorage by MemoryPatchStorage {
        val keys = mutableMapOf<String,String>()
        override fun saveStringPref(key: String, value: String) { keys[key] = value }
        override fun loadStringPref(key: String, default: String) = keys[key] ?: default
    }

    private fun press(session: RackSession, mod: Int, param: Int, time: Long) {
        session.viewports[0].focusTargetId = TargetId.pack(TargetId.KIND_BTN, mod, param)
        session.onButtonADown(time)
        session.onButtonAUp(time + 10)
    }

    @Test fun learnControllersAndRecallSecondBank() {
        val bridge = LiveBridge()
        val store = LiveStorage()
        val d = PatchDocument.sixSendsPatch()
        val session = RackSession(bridge, store, d)
        fun cc(num: Int, value: Int) = 0xb2 or (num shl 8) or (value shl 16)
        bridge.cc += cc(100,12)
        press(session, TargetId.MOD_MACRO_BIND, 30, 10)
        bridge.cc += cc(5,127)
        session.advanceLive(22)
        assertEquals(1f, d.macros[0].value, .001f)
        assertEquals("CC5", session.midiBinding(0))
        press(session, TargetId.MOD_MACRO_BIND, 31, 30)
        bridge.cc += cc(9,20)
        bridge.cc += cc(5,64)
        bridge.cc += cc(9,40)
        session.advanceLive(50)
        assertEquals(64/127f, d.macros[0].value, .001f)
        assertEquals(40/127f, d.macros[1].value, .001f)
        assertEquals("CC9", RackSession(bridge, store).midiBinding(1))
        d.fadeMs = 0
        d.sceneMask = 126
        bridge.requested = 8
        session.advanceLive(60)
        assertEquals(1, session.sceneBank)
        assertEquals(7, session.activeScene)
        assertEquals(64/127f, d.macros[0].value, .001f)
        assertEquals(.5f, d.macros[1].value, .001f)
        val moves = d.modules.filter { it.kind == ModuleKind.MOD_MOVE }
        assertEquals(.5f, moves[1].params[6], .001f)
        press(session, moves.first().id, 0, 80)
        assertEquals(1f, moves.first().params[0], 0f)
        assertEquals(0f, PatchShareCodec.decode(session.toShareCode())!!
            .modules.first { it.kind == ModuleKind.MOD_MOVE }.params[0], 0f)
    }

    @Test fun saveDisarmsAndLibraryRestoresThePatchAtArm() {
        val bridge = LiveBridge()
        val store = LiveStorage()
        val d = PatchDocument.rackPilotPatch()
        val rec = d.addModuleToRow(ModuleKind.REC_WAV, 0, 0)
        val session = RackSession(bridge, store, d)
        press(session, TargetId.MOD_DESK_BTN, 16*16+4, 10)
        assertTrue(d.desk.recArm && bridge.deskArm == 1f)
        press(session, rec.id, 0, 30)
        assertEquals(0f, rec.params[0], 0f)
        assertTrue(!PatchShareCodec.decode(session.toShareCode())!!.desk.recArm)
        press(session, TargetId.MOD_DESK_BTN, 16*16+5, 50)
        assertTrue(!d.desk.recArm && bridge.deskArm == 0f)
        d.name = "AFTER RECORDING"
        session.telemetry.takeStatus = 123
        session.advanceLive(70)
        session.openMenu(MenuKind.INFO, 80)
        session.executeMenuItem(14, 81)
        assertTrue(session.library)
        assertEquals(1, bridge.takeOp)
        session.takeAction(5, 90)
        assertEquals(3, bridge.takeOp)
        session.takeAction(9, 110)
        session.takeAction(10, 120)
        session.takeAction(12, 130)
        session.takeAction(9, 140)
        assertEquals(1, session.trimIn)
        assertEquals(99, session.trimOut)
        bridge.takeState = 3
        session.advanceLive(150)
        assertTrue(store.keys.containsKey("source_patchcart_take_123_1-99.wav"))
        session.takeAction(7, 160)
        assertTrue(!session.library)
        assertEquals("RACK PILOT", session.doc.name)
        assertTrue(!session.doc.desk.recArm)
        press(session, rec.id, 0, 180)
        assertEquals(1f, session.doc.param(rec.id, 0), 0f)
        session.disarmRecording()
        assertEquals(0f, session.doc.param(rec.id, 0), 0f)
    }

    @Test fun adaptiveRefreshAndLiveControls() {
        val session = RackSession(LiveBridge(), LiveStorage(), PatchDocument.rackPilotPatch())
        assertTrue(!session.fullRefresh(100))
        session.userActivity(250)
        assertTrue(session.fullRefresh(300))
        assertTrue(!session.fullRefresh(1100))
        session.midiLabel = "IN + OUT"
        assertTrue(session.fullRefresh(1200))
        val sync = session.doc.modules.first { it.kind == ModuleKind.MIDI_SYNC }
        press(session, sync.id, 3, 1220)
        assertEquals(0f, sync.params[3], 0f)
        var ir = false
        session.onSample = { _, impulse -> ir = impulse }
        press(session, session.doc.modules.first { it.kind == ModuleKind.FX_IR }.id, LOAD_WAV, 1250)
        assertTrue(ir)
        press(session, session.doc.modules.first { it.kind == ModuleKind.FX_SAMPLE }.id, LOAD_WAV, 1270)
        assertTrue(!ir)
    }

    @Test fun portraitFadersPickUpWithoutJumping() {
        val d = PatchDocument.sixSendsPatch()
        val session = RackSession(LiveBridge(), LiveStorage(), d)
        val vp = session.viewports[0]
        vp.mode = ViewportMode.PERFORM
        session.sceneDeck = true
        val px = Px(CaptureSurface())
        px.begin(720, 1280, zoomOutSteps = 0, full = true, nowMs = 2L)
        RackPainter(session).draw(px, displayIndex = 0, nowMs = 2L)
        px.end()
        assertTrue(vp.macroTrackHeight > 100)
        val x = vp.hits.cxOf(TargetId.pack(TargetId.KIND_DIAL, TargetId.MOD_MACRO_DIAL, 0))
        val y = vp.macroTrackTop + vp.macroTrackHeight * 3 / 4
        session.onTouchDown(0, x, y, 2f*x, 2f*y, 10)
        assertEquals(0f, d.macros[0].value, 0f)
        val half = y - vp.macroTrackHeight / 2
        session.onTouchMove(0, x, half, 2f*x, 2f*half, 110)
        session.onTouchUp(0, x, half, 150)
        assertEquals(.5f, d.macros[0].value, .01f)
    }

    @Test fun midiBarSceneRecallKeepsManualOverrides() {
        val d = PatchDocument.sixSendsPatch()
        val session = RackSession(LiveBridge(), LiveStorage(), d)
        session.sceneAction(10, 20)
        assertTrue(d.midiQuantize)
        assertTrue(PatchShareCodec.decode(session.toShareCode())!!.midiQuantize)
        session.sceneAction(2, 30)
        session.advanceLive(3000)
        assertEquals(0f, d.macros[0].value, 0f)
        session.telemetry.midiBar = 1
        session.advanceLive(4010)
        assertEquals("S2 LIVE", session.statusMessage)
        session.advanceLive(4510)
        assertEquals(.375f, d.macros[0].value, .001f)
        session.setMacroValue(1, .81f, 4520)
        session.advanceLive(5010)
        assertEquals(.75f, d.macros[0].value, .001f)
        assertEquals(.81f, d.macros[1].value, .001f)
    }
}
