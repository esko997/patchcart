@file:OptIn(ExperimentalForeignApi::class)

package org.patchcart.desktop

import cnames.structs.SDL_Gamepad
import cnames.structs.SDL_Renderer
import cnames.structs.SDL_Window
import kotlinx.cinterop.*
import org.cartridgeui.Cart
import org.cartridgeui.Px
import org.patchcart.core.MenuKind
import org.patchcart.core.RackPainter
import org.patchcart.core.RackSession
import org.patchcart.core.TargetId
import org.patchcart.core.ViewportMode
import pcnative.pc_save_bmp
import pcnative.pc_toggle_midi
import pcnative.pc_panic
import sdl3.*
import kotlin.math.abs

/**
 * PatchCart Desktop Linux (Bazzite / Steam Deck / x86_64) SDL3 host.
 *
 * Full mouse + keyboard + SDL3 gamepad support over the exact same shared `:core` RackSession,
 * RackPainter, Cartridge pixel-art UI, and portable C++ DSP engine as Android:
 * - Left drag: turn knobs (hold Shift for fine-tune), drag cables jack-to-jack, double-click dial to reset, drag background to pan
 * - Right click: instant unplug jack / open Value Picker on multi-choice buttons / edit module on title
 * - Middle drag (or Space+drag): pan rack anywhere
 * - Mouse wheel: vertical scroll · Shift+wheel: horizontal scroll · Ctrl+wheel: integer zoom (all the way down to 1×)
 * - Keyboard: Arrows/WASD cursor, Enter=A, Esc=B, M=Mute, A=Add Mod, O=Patches, I=Info, C=Cables, Z=Zoom,
 *   Tab=Switch Skiff/Pane, F=Module Finder, F1=Help, F2=Toggle MACR, F3=Toggle Split-Screen (Rack + MACR), Ctrl+Z/Y=Undo/Redo
 * - Gamepad: full Thor/Duo parity (D-pad, Hold-A+LS rotary, Hold-B+D-pad jump, L2 chords, R3 switch, L3 Mute, Right-stick pan)
 *
 * Headless CI smoke args: `seconds=3` `screenshot=patchcart-smoke.bmp` `size=1280x800`
 */
fun main(args: Array<String>) {
    val quitAfterMs = args.firstOrNull { it.startsWith("seconds=") }?.substringAfter('=')?.toLongOrNull()?.times(1000L)
    val screenshotPath = args.firstOrNull { it.startsWith("screenshot=") }?.substringAfter('=')
        ?: if (quitAfterMs != null) "patchcart-smoke.bmp" else null
    val sizeArg = args.firstOrNull { it.startsWith("size=") }?.substringAfter('=')
    val (initW, initH) = sizeArg?.split('x')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 }
        ?: listOf(1280, 800)

    check(SDL_Init(SDL_INIT_VIDEO or SDL_INIT_AUDIO or SDL_INIT_GAMEPAD)) {
        "SDL_Init failed: ${SDL_GetError()?.toKString()}"
    }

    val windowFlags = SDL_WINDOW_RESIZABLE
    val window = SDL_CreateWindow("PatchCart — Modular Synthesizer", initW, initH, windowFlags)
        ?: error("SDL_CreateWindow failed: ${SDL_GetError()?.toKString()}")
    val renderer = SDL_CreateRenderer(window, null)
        ?: error("SDL_CreateRenderer failed: ${SDL_GetError()?.toKString()}")
    SDL_SetRenderVSync(renderer, 1)

    println("PatchCart Desktop · SDL ${SDL_GetVersion()} (${SDL_GetCurrentVideoDriver()?.toKString()}/${SDL_GetCurrentAudioDriver()?.toKString()})")

    val storage = DesktopPatchStorage()
    val dsp = DesktopDsp(storage.takesDir)
    val audioOk = dsp.initAndStart()
    println("Audio started=$audioOk · DataDir=${storage.baseDir}")

    val session = RackSession(dsp, storage)
    session.onMidi = {
        session.midiLabel = when (pc_toggle_midi()) {
            0 -> "OFF"
            1 -> "ALSA IN"
            2 -> "ALSA OUT"
            3 -> "ALSA IN + OUT"
            else -> "NO ALSA PORT"
        }
    }
    session.onPanic = { pc_panic(); session.midiLabel = "OFF" }
    session.onSample = { name, impulse ->
        val path = if (name == null) session.onReadFromClipboard?.invoke()?.trim().orEmpty() else storage.takesDir + "/" + name
        val ok = path.startsWith("/") && path.endsWith(".wav", true) && dsp.loadSample(path, impulse)
        if (ok) {
            if (impulse) session.irLoaded = true else session.sampleLoaded = true
        }
        val result = if (!ok) "COPY PCM WAV PATH FIRST" else if (impulse) "IR LOADED" else "SAMPLE LOADED"
        session.setStatus(result, SDL_GetTicks().toLong())
    }
    // Start in single-viewport mode unless user chose SPLIT VIEW: ON; press F3 anytime for Split-Screen!
    session.dualDisplayActive = session.splitViewMode == org.patchcart.core.SplitViewMode.ON
    session.gamepadConnected = false
    session.onSplitViewChanged = {
        session.dualDisplayActive = session.splitViewMode == org.patchcart.core.SplitViewMode.ON
        if (!session.dualDisplayActive) session.activeDisplay = 0
    }
    session.onCopyToClipboard = { _, text -> SDL_SetClipboardText(text) }
    session.onReadFromClipboard = {
        val ptr = SDL_GetClipboardText()
        if (ptr != null) {
            val s = ptr.toKString()
            SDL_free(ptr)
            s
        } else null
    }
    if (quitAfterMs == null) {
        if (!session.restoreAutosaveIfPresent(0L)) {
            session.maybeShowWelcome(0L)
        }
    }
    val painter = RackPainter(session)

    val app = PatchCartDesktopApp(window, renderer, session, painter, dsp)
    try {
        app.run(quitAfterMs, screenshotPath)
    } finally {
        if (quitAfterMs == null) {
            session.disarmRecording()
            session.saveAutosaveNow()
        }
        app.close()
        dsp.shutdown()
        SDL_DestroyRenderer(renderer)
        SDL_DestroyWindow(window)
        SDL_Quit()
    }
}

private class PatchCartDesktopApp(
    private val window: CPointer<SDL_Window>,
    private val renderer: CPointer<SDL_Renderer>,
    private val session: RackSession,
    private val painter: RackPainter,
    private val dsp: DesktopDsp,
) {
    private val surfaces = arrayOf(SdlCartSurface(renderer, 0), SdlCartSurface(renderer, 1))
    private val pxList = arrayOf(Px(surfaces[0]), Px(surfaces[1]))
    private var winW = 1280
    private var winH = 800
    private var splitTopH = 800
    private var running = true

    // Mouse interaction state
    private var leftDown = false
    private var middleDown = false
    private var spacePanHeld = false
    private var panDisplay = 0
    private var panLastX = 0f
    private var panLastY = 0f
    private var activeMouseDisplay = 0
    private var mouseDownPhysX = 0f
    private var mouseDownPhysY = 0f
    private var shiftHeld = false
    private var ctrlHeld = false

    // Gamepad state (mirrors Android MainActivity parity!)
    private val gamepads = HashMap<UInt, CPointer<SDL_Gamepad>>()
    private var l2Held = false
    private var r2Held = false
    private var bHeld = false
    private var bUsedAsNav = false
    private var aBtnPendingCycle = false
    private var aHoldStartMs = 0L
    private var aHoldFired = false
    private var lsX = 0f
    private var lsY = 0f
    private var rsX = 0f
    private var rsY = 0f
    private var lastPanTickMs = 0L

    fun run(quitAfterMs: Long?, screenshotPath: String?) = memScoped {
        val event = alloc<SDL_Event>()
        val startMs = SDL_GetTicks().toLong()
        var frames = 0L
        var lastFrame = 0L
        var smokeStepDone = 0

        // Open any already-connected gamepads
        val countPtr = alloc<IntVar>()
        val ids = SDL_GetGamepads(countPtr.ptr)
        if (ids != null) {
            for (i in 0 until countPtr.value) {
                openGamepad(ids[i])
            }
            SDL_free(ids)
        }

        while (running) {
            val now = SDL_GetTicks().toLong()

            while (SDL_PollEvent(event.ptr)) {
                session.userActivity(now)
                handleEvent(event, now)
            }

            // Hold-A (~300ms) timer on multi-choice button opens VALUE_PICKER
            if (aBtnPendingCycle && !aHoldFired && (now - aHoldStartMs) >= 300L) {
                aBtnPendingCycle = false
                aHoldFired = session.onButtonAHold(now)
            }

            // Continuous gamepad stick handling (60Hz frame-paced)
            if (session.gamepadConnected) {
                if (session.heldAdjust) {
                    session.onLeftStick(lsX, lsY, l2Held, now)
                }
                if (!leftDown && !middleDown && session.menuKind == MenuKind.NONE && (now - lastPanTickMs) >= 16L) {
                    if (abs(rsX) > 0.25f || abs(rsY) > 0.25f) {
                        val vp = session.activeViewport()
                        if (abs(rsX) > 0.25f) vp.scrollX = (vp.scrollX + (rsX * 12f).toInt()).coerceIn(0, vp.maxScrollX)
                        if (abs(rsY) > 0.25f) vp.scrollY = (vp.scrollY + (rsY * 12f).toInt()).coerceIn(0, vp.maxScrollY)
                    }
                    lastPanTickMs = now
                }
            }

            // Headless CI smoke scenario: load ACID DRIFT preset, exercise DSP audio + split view!
            if (quitAfterMs != null) {
                val elapsed = now - startMs
                if (smokeStepDone == 0 && elapsed >= 350L) {
                    session.loadFactoryPreset(1, now) // ACID DRIFT (audible patched synth!)
                    smokeStepDone = 1
                } else if (smokeStepDone == 1 && elapsed >= 900L) {
                    session.dualDisplayActive = true
                    session.viewports[1].mode = ViewportMode.PERFORM
                    smokeStepDone = 2
                }
            }

            if (quitAfterMs == null && frames > 0 && now - lastFrame < 33 && !session.fullRefresh(now)) {
                SDL_Delay(3u)
                continue
            }
            lastFrame = now
            session.refreshTelemetry()
            renderFrame(now)
            frames++

            if (quitAfterMs != null && (now - startMs) >= quitAfterMs) {
                val rms = dsp.renderSmokeRms(2048)
                val shotOk = if (screenshotPath != null) pc_save_bmp(renderer, screenshotPath) != 0 else false
                println("smoke: frames=$frames dsp_rms=$rms patch=${session.doc.name} screenshot=$shotOk")
                running = false
            }

            SDL_RenderPresent(renderer)
            // Keep idle CPU modest when VSync isn't pacing (e.g. offscreen driver)
            if (quitAfterMs != null) SDL_Delay(8u)
        }
    }

    private fun renderFrame(nowMs: Long) = memScoped {
        val wPtr = alloc<IntVar>()
        val hPtr = alloc<IntVar>()
        SDL_GetRenderOutputSize(renderer, wPtr.ptr, hPtr.ptr)
        winW = wPtr.value.coerceAtLeast(320)
        winH = hPtr.value.coerceAtLeast(240)

        SDL_SetRenderDrawColor(renderer, 15u, 15u, 27u, 255u)
        SDL_RenderClear(renderer)

        if (!session.dualDisplayActive) {
            splitTopH = winH
            drawDisplay(0, 0, winW, winH, nowMs)
        } else {
            // Split-Screen Dual Viewport (F3): Top 62% = Skiff A Rack, Bottom 38% = MACR / Skiff B!
            val topH = ((winH * 62) / 100).coerceAtLeast(240)
            val botH = (winH - topH - 2).coerceAtLeast(180)
            splitTopH = topH
            drawDisplay(0, 0, winW, topH, nowMs)
            // Crisp 2px Cart.SLATE divider between split panes
            SDL_SetRenderDrawColor(renderer, 75u, 81u, 146u, 255u)
            val div = alloc<SDL_FRect>()
            div.x = 0f; div.y = topH.toFloat(); div.w = winW.toFloat(); div.h = 2f
            SDL_RenderFillRect(renderer, div.ptr)
            drawDisplay(1, topH + 2, winW, botH, nowMs)
        }
    }

    private fun drawDisplay(displayIndex: Int, yOffset: Int, availW: Int, availH: Int, nowMs: Long) {
        val vp = session.viewports[displayIndex]
        var baseScale = 1
        while (availW / (baseScale + 1) >= Cart.MIN_WIDTH && availH / (baseScale + 1) >= Cart.MIN_HEIGHT) baseScale++
        vp.maxZoomOutSteps = (baseScale - 1).coerceAtLeast(0)
        vp.zoomOutSteps = vp.zoomOutSteps.coerceIn(0, vp.maxZoomOutSteps)

        surfaces[displayIndex].offsetY = yOffset.toFloat()
        val px = pxList[displayIndex]
        px.begin(availW, availH, zoomOutSteps = vp.zoomOutSteps, full = session.fullJuice, nowMs = nowMs)
        painter.draw(px, displayIndex, nowMs, batteryPct = 100)
        px.end()
    }

    private fun displayAtY(physY: Float): Int =
        if (session.dualDisplayActive && physY >= splitTopH + 2) 1 else 0

    private fun localY(displayIndex: Int, physY: Float): Float =
        if (displayIndex == 1 && session.dualDisplayActive) physY - (splitTopH + 2) else physY

    private fun handleEvent(e: SDL_Event, now: Long) {
        when (e.type) {
            SDL_EVENT_QUIT -> running = false

            SDL_EVENT_GAMEPAD_ADDED -> openGamepad(e.gdevice.which)
            SDL_EVENT_GAMEPAD_REMOVED -> closeGamepad(e.gdevice.which)

            SDL_EVENT_GAMEPAD_BUTTON_DOWN, SDL_EVENT_GAMEPAD_BUTTON_UP -> {
                session.gamepadConnected = true
                handleGamepadButton(e.gbutton.button.toInt(), e.type == SDL_EVENT_GAMEPAD_BUTTON_DOWN, now)
            }

            SDL_EVENT_GAMEPAD_AXIS_MOTION -> {
                session.gamepadConnected = true
                handleGamepadAxis(e.gaxis.axis.toInt(), e.gaxis.value / 32767f, now)
            }

            SDL_EVENT_MOUSE_BUTTON_DOWN -> {
                val btn = e.button.button.toInt()
                val mx = e.button.x
                val my = e.button.y
                val d = displayAtY(my)
                val lyPhys = localY(d, my)
                val px = pxList[d]
                val lx = px.lx(mx)
                val ly = px.ly(lyPhys)
                activeMouseDisplay = d

                when (btn) {
                    SDL_BUTTON_LEFT -> {
                        if (spacePanHeld) {
                            middleDown = true
                            panDisplay = d
                            panLastX = mx; panLastY = my
                        } else {
                            leftDown = true
                            mouseDownPhysX = mx; mouseDownPhysY = lyPhys
                            session.onTouchDown(d, lx, ly, mx, lyPhys, now, isTouch = false)
                        }
                    }
                    SDL_BUTTON_RIGHT -> {
                        // Instant desktop right-click: unplug jack / Value Picker / Edit module (zero 320ms wait!)
                        session.activeDisplay = d
                        if (!session.onTouchLongPress(d, lx, ly, now)) {
                            // Right-click empty space closes menu or cancels pending cable
                            if (session.menuKind != MenuKind.NONE) session.onButtonB(now)
                            else session.viewports[d].pendingJackId = -1
                        }
                    }
                    SDL_BUTTON_MIDDLE -> {
                        middleDown = true
                        panDisplay = d
                        panLastX = mx; panLastY = my
                    }
                }
            }

            SDL_EVENT_MOUSE_MOTION -> {
                val mx = e.motion.x
                val my = e.motion.y
                if (middleDown) {
                    val k = pxList[panDisplay].k.coerceAtLeast(1)
                    val dxLog = ((mx - panLastX) / k).toInt()
                    val dyLog = ((my - panLastY) / k).toInt()
                    if (dxLog != 0 || dyLog != 0) {
                        session.onTwoFingerPan(panDisplay, dxLog, dyLog)
                        panLastX = mx; panLastY = my
                    }
                } else if (leftDown) {
                    val d = activeMouseDisplay
                    val lyPhys = localY(d, my)
                    val px = pxList[d]
                    val lx = px.lx(mx)
                    val ly = px.ly(lyPhys)
                    // Hold Shift while dragging a dial engages sideways fine-tune smoothly!
                    val effPhysX = if (shiftHeld && session.dragDialTarget > 0) mouseDownPhysX + 120f else mx
                    session.onTouchMove(d, lx, ly, effPhysX, lyPhys, now)
                }
            }

            SDL_EVENT_MOUSE_BUTTON_UP -> {
                val btn = e.button.button.toInt()
                val mx = e.button.x
                val my = e.button.y
                if (btn == SDL_BUTTON_MIDDLE || (btn == SDL_BUTTON_LEFT && middleDown)) {
                    middleDown = false
                }
                if (btn == SDL_BUTTON_LEFT && leftDown) {
                    leftDown = false
                    val d = activeMouseDisplay
                    val px = pxList[d]
                    session.onTouchUp(d, px.lx(mx), px.ly(localY(d, my)), now)
                }
            }

            SDL_EVENT_MOUSE_WHEEL -> {
                val d = session.activeDisplay
                val wy = e.wheel.y
                val wx = e.wheel.x
                if (ctrlHeld) {
                    if (wy > 0f) session.onPinchZoom(d, -1, now)
                    else if (wy < 0f) session.onPinchZoom(d, +1, now)
                } else if (shiftHeld) {
                    session.onTwoFingerPan(d, (wy * 42f).toInt(), 0)
                } else {
                    session.onTwoFingerPan(d, (-wx * 42f).toInt(), (wy * 42f).toInt())
                }
            }

            SDL_EVENT_KEY_DOWN, SDL_EVENT_KEY_UP -> {
                val down = e.type == SDL_EVENT_KEY_DOWN
                val mod = e.key.mod.toInt()
                shiftHeld = (mod and SDL_KMOD_SHIFT.toInt()) != 0
                ctrlHeld = (mod and SDL_KMOD_CTRL.toInt()) != 0
                handleKey(e.key.key, down, e.key.repeat, now)
            }
        }
    }

    private fun handleKey(key: SDL_Keycode, down: Boolean, repeat: Boolean, now: Long) {
        if (key == SDLK_SPACE) {
            if (down && (session.menuKind == MenuKind.ADD_MODULE || session.menuKind == MenuKind.PATCHES)) {
                session.onMenuTextChar(' ', now)
                return
            }
            spacePanHeld = down
            return
        }
        if (key == SDLK_LSHIFT || key == SDLK_RSHIFT) {
            session.l2ModifierHeld = down
            return
        }
        if (key == SDLK_RETURN || key == SDLK_KP_ENTER) {
            if (down && !repeat) pressA(now)
            else if (!down) releaseA(now)
            return
        }
        if (!down) return

        // Ctrl shortcuts
        if (ctrlHeld) {
            when (key) {
                SDLK_Z -> if (shiftHeld) session.redo(now) else session.undo(now)
                SDLK_Y -> session.redo(now)
                SDLK_O -> session.openMenu(MenuKind.PATCHES, now)
                SDLK_EQUALS, SDLK_KP_PLUS -> session.onPinchZoom(session.activeDisplay, -1, now)
                SDLK_MINUS, SDLK_KP_MINUS -> session.onPinchZoom(session.activeDisplay, +1, now)
            }
            return
        }

        // Live text typing inside +MOD search or PATCHES named save!
        if (session.menuKind == MenuKind.ADD_MODULE || session.menuKind == MenuKind.PATCHES) {
            if (key == SDLK_BACKSPACE) {
                if (session.onMenuBackspace(now)) return
            } else if (key in SDLK_A..SDLK_Z) {
                session.onMenuTextChar(('A'.code + (key - SDLK_A).toInt()).toChar(), now)
                return
            } else if (key in SDLK_0..SDLK_9) {
                session.onMenuTextChar(('0'.code + (key - SDLK_0).toInt()).toChar(), now)
                return
            } else if (key == SDLK_MINUS) {
                session.onMenuTextChar('-', now)
                return
            }
        }

        when (key) {
            SDLK_ESCAPE, SDLK_BACKSPACE -> session.onButtonB(now)
            SDLK_LEFT -> routeDpad(-1, 0, now)
            SDLK_RIGHT -> routeDpad(+1, 0, now)
            SDLK_UP -> routeDpad(0, -1, now)
            SDLK_DOWN -> routeDpad(0, +1, now)
            SDLK_TAB -> if (!repeat) session.switchDisplayOrCase(now)
            SDLK_M -> if (!repeat) session.toggleMasterMute(now)
            SDLK_C -> if (!repeat) session.cycleCables(now)
            SDLK_Z -> if (!repeat) session.cycleZoom(session.activeDisplay, now)
            SDLK_A, SDLK_PLUS, SDLK_EQUALS -> if (!repeat) session.openMenu(MenuKind.ADD_MODULE, now)
            SDLK_O -> if (!repeat) session.openMenu(MenuKind.PATCHES, now)
            SDLK_I -> if (!repeat) session.openMenu(MenuKind.INFO, now)
            SDLK_E -> if (!repeat) session.openMenu(MenuKind.MODULE_EDIT, now)
            SDLK_F -> if (!repeat) session.openMenu(MenuKind.MODULE_JUMP, now)
            SDLK_G -> if (!repeat && session.menuKind == MenuKind.NONE) {
                val mid = session.focusedModIdForViewport(session.activeViewport())
                val m = session.doc.moduleById(mid)
                if (m != null) session.openModuleGuide(m.kind, MenuKind.NONE, now)
            }
            SDLK_F1, SDLK_SLASH -> if (!repeat) session.openMenu(MenuKind.HELP, now)
            SDLK_F2 -> if (!repeat) session.togglePerformMode(session.activeDisplay, now)
            SDLK_F4 -> if (!repeat) session.toggleDeskMode(session.activeDisplay, now)
            SDLK_F3 -> if (!repeat) {
                session.dualDisplayActive = !session.dualDisplayActive
                if (session.dualDisplayActive) {
                    session.viewports[1].mode = ViewportMode.PERFORM
                    session.setStatus("SPLIT SCREEN ON (F3)", now, "SPLIT VIEW: Top=Rack · Bottom=MACR (Tab switches)")
                } else {
                    session.activeDisplay = 0
                    session.setStatus("SINGLE SCREEN (F3)", now)
                }
            }
        }
    }

    private fun routeDpad(dx: Int, dy: Int, now: Long) {
        if ((bHeld || shiftHeld) && session.menuKind == MenuKind.NONE && !session.heldAdjust) {
            if (bHeld) bUsedAsNav = true
            session.jumpModuleSpatial(dx, dy, now)
            return
        }
        if (l2Held && session.menuKind == MenuKind.NONE && !session.heldAdjust) {
            if (session.onL2ShortcutDpad(dx, dy, now)) return
        }
        session.onDpad(dx, dy, l2Held || shiftHeld, now)
    }

    private fun pressA(now: Long) {
        val foc = session.activeViewport().focusTargetId
        val isMultiChoiceBtn = session.menuKind == MenuKind.NONE &&
            foc > 0 &&
            TargetId.kind(foc) == TargetId.KIND_BTN &&
            session.doc.moduleById(TargetId.modId(foc))?.let {
                session.buttonChoicesFor(it.kind, TargetId.subIdx(foc)) != null
            } == true
        if (isMultiChoiceBtn) {
            aBtnPendingCycle = true
            aHoldStartMs = now
            aHoldFired = false
        } else {
            aBtnPendingCycle = false
            aHoldFired = false
            session.onButtonADown(now)
        }
    }

    private fun releaseA(now: Long) {
        if (aBtnPendingCycle && !aHoldFired) {
            aBtnPendingCycle = false
            session.onButtonADown(now)
        }
        aBtnPendingCycle = false
        aHoldFired = false
        session.onButtonAUp(now)
    }

    private fun handleGamepadButton(btn: Int, down: Boolean, now: Long) {
        when (btn) {
            SDL_GAMEPAD_BUTTON_SOUTH.toInt() -> if (down) pressA(now) else releaseA(now)
            SDL_GAMEPAD_BUTTON_EAST.toInt() -> {
                if (down) {
                    if (l2Held && session.menuKind == MenuKind.NONE) {
                        bHeld = false
                        session.openMenu(MenuKind.MODULE_EDIT, now)
                    } else if (session.menuKind != MenuKind.NONE) {
                        bHeld = false
                        session.onButtonB(now)
                    } else {
                        bHeld = true
                        bUsedAsNav = false
                    }
                } else {
                    if (bHeld && !bUsedAsNav) session.onButtonB(now)
                    bHeld = false; bUsedAsNav = false
                }
            }
            SDL_GAMEPAD_BUTTON_WEST.toInt() -> if (down) {
                if (session.menuKind == MenuKind.ADD_MODULE && !l2Held) session.cycleAddTargetCase(+1, now)
                else if (l2Held) session.undo(now)
                else session.cycleCables(now)
            }
            SDL_GAMEPAD_BUTTON_NORTH.toInt() -> if (down) {
                if (session.menuKind == MenuKind.ADD_MODULE && !l2Held) session.cycleAddTargetRow(+1, now)
                else if (l2Held) session.redo(now)
                else session.cycleZoom(session.activeDisplay, now)
            }
            SDL_GAMEPAD_BUTTON_LEFT_SHOULDER.toInt() -> if (down) session.panRackHorizontal(-110, now)
            SDL_GAMEPAD_BUTTON_RIGHT_SHOULDER.toInt() -> if (down) session.panRackHorizontal(+110, now)
            SDL_GAMEPAD_BUTTON_LEFT_STICK.toInt() -> if (down) session.toggleMasterMute(now)
            SDL_GAMEPAD_BUTTON_RIGHT_STICK.toInt() -> if (down) session.switchDisplayOrCase(now)
            SDL_GAMEPAD_BUTTON_BACK.toInt() -> if (down) session.toggleOverviewOnSecondary(now)
            SDL_GAMEPAD_BUTTON_START.toInt() -> if (down) session.openMenu(if (l2Held) MenuKind.INFO else MenuKind.PATCHES, now)
            SDL_GAMEPAD_BUTTON_DPAD_LEFT.toInt() -> if (down) routeDpad(-1, 0, now)
            SDL_GAMEPAD_BUTTON_DPAD_RIGHT.toInt() -> if (down) routeDpad(+1, 0, now)
            SDL_GAMEPAD_BUTTON_DPAD_UP.toInt() -> if (down) routeDpad(0, -1, now)
            SDL_GAMEPAD_BUTTON_DPAD_DOWN.toInt() -> if (down) routeDpad(0, +1, now)
        }
    }

    private fun handleGamepadAxis(axis: Int, v: Float, now: Long) {
        when (axis) {
            SDL_GAMEPAD_AXIS_LEFTX.toInt() -> lsX = v
            SDL_GAMEPAD_AXIS_LEFTY.toInt() -> lsY = v
            SDL_GAMEPAD_AXIS_RIGHTX.toInt() -> rsX = v
            SDL_GAMEPAD_AXIS_RIGHTY.toInt() -> rsY = v
            SDL_GAMEPAD_AXIS_LEFT_TRIGGER.toInt() -> {
                val next = v > 0.55f
                if (next != l2Held) {
                    l2Held = next
                    session.l2ModifierHeld = l2Held
                    session.setHelpHold(l2Held && r2Held, now)
                }
            }
            SDL_GAMEPAD_AXIS_RIGHT_TRIGGER.toInt() -> {
                val next = v > 0.55f
                if (next != r2Held) {
                    r2Held = next
                    if (l2Held && r2Held) session.setHelpHold(true, now)
                    else if (!r2Held && session.helpOverlayHeld) session.setHelpHold(false, now)
                    else if (next && !l2Held) session.openMenu(MenuKind.ADD_MODULE, now)
                }
            }
        }
    }

    private fun openGamepad(id: SDL_JoystickID) {
        if (gamepads.containsKey(id)) return
        SDL_OpenGamepad(id)?.let { pad ->
            gamepads[id] = pad
            session.gamepadConnected = true
            println("Gamepad connected: ${SDL_GetGamepadName(pad)?.toKString()}")
        }
    }

    private fun closeGamepad(id: SDL_JoystickID) {
        gamepads.remove(id)?.let { SDL_CloseGamepad(it) }
        session.gamepadConnected = gamepads.isNotEmpty()
    }

    fun close() {
        for (pad in gamepads.values) SDL_CloseGamepad(pad)
        gamepads.clear()
    }
}
