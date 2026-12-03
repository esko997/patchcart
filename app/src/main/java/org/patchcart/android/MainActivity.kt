package org.patchcart.android

import android.Manifest
import android.app.Activity
import android.app.Presentation
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import org.cartridgeui.android.ControllerDetector
import org.patchcart.core.MenuKind
import org.patchcart.core.RackPainter
import org.patchcart.core.RackSession
import java.io.File
import kotlin.math.abs

/**
 * PatchCart Android dual-display host (AYN Thor / Retroid Pocket Duo / single-screen Android).
 */
class MainActivity : Activity(), DisplayManager.DisplayListener {

    private lateinit var dsp: NativeDsp
    private lateinit var session: RackSession
    private lateinit var painter: RackPainter
    private lateinit var displayManager: DisplayManager
    private lateinit var primaryView: RackView
    private lateinit var controllerDetector: ControllerDetector

    private var secondaryPresentation: Presentation? = null
    private var secondaryView: RackView? = null
    private var batteryPct: Int = 84
    private var l2Held: Boolean = false
    private var r2Held: Boolean = false
    private var l2AxisHeld: Boolean = false
    private var r2AxisHeld: Boolean = false
    private var bHeld: Boolean = false
    private var bUsedAsNav: Boolean = false
    private var aBtnPendingCycle: Boolean = false
    private var aHoldFired: Boolean = false
    private var lastHatX: Int = 0
    private var lastHatY: Int = 0
    private var touchActive: Boolean = false
    private var lastRx: Float = 0f
    private var lastRy: Float = 0f
    private var rightStickGuard: Boolean = false
    private var guardRx: Float = 0f
    private var guardRy: Float = 0f

    private val fineHeld: Boolean get() = l2Held || l2AxisHeld
    private val r2Active: Boolean get() = r2Held || r2AxisHeld

    private val mainHandler = Handler(Looper.getMainLooper())
    private val aHoldTask = Runnable {
        if (aBtnPendingCycle) {
            aBtnPendingCycle = false
            aHoldFired = session.onButtonAHold(SystemClock.uptimeMillis())
            if (aHoldFired) refreshAll()
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (level >= 0 && scale > 0) batteryPct = (level * 100) / scale
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        dsp = NativeDsp()
        val recDir = File(getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: filesDir, "PatchCart").apply { mkdirs() }
        dsp.setRecordingDir(recDir.absolutePath)

        session = RackSession(dsp, AndroidPatchStorage(this))
        session.isTouchDevice = true
        session.onMicRequested = { wantLive ->
            if (!wantLive) {
                dsp.setMicEnabled(false)
            } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                dsp.setMicEnabled(true)
            } else {
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC_PERM)
            }
        }
        session.onHapticTick = { strong -> triggerHapticTick(strong) }
        painter = RackPainter(session)
        displayManager = getSystemService(DisplayManager::class.java)

        primaryView = RackView(this, session, painter, displayIndex = 0, batteryProvider = { batteryPct }) { down ->
            onTouchActiveChanged(down)
        }
        setContentView(primaryView)

        controllerDetector = ControllerDetector(this) { connected ->
            session.gamepadConnected = connected
            refreshAll()
        }
        session.gamepadConnected = controllerDetector.refresh()
        controllerDetector.start()

        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        displayManager.registerDisplayListener(this, mainHandler)
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        dsp.startAudio()
        session.syncMicFromDoc()
        updateSecondaryDisplay()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_MIC_PERM) {
            val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            if (granted) {
                dsp.setMicEnabled(true)
                session.setStatus("MIC LIVE INPUT READY", SystemClock.uptimeMillis())
            } else {
                // Mute any MIC·1 modules gracefully if user declined mic permission
                for (m in session.doc.modules) {
                    if (m.kind == org.patchcart.core.ModuleKind.MIC_ENV) {
                        session.updateParam(m.id, 4, 0f, SystemClock.uptimeMillis())
                    }
                }
                session.setStatus("MIC PERMISSION DENIED", SystemClock.uptimeMillis())
            }
            refreshAll()
        }
    }

    companion object {
        private const val REQ_MIC_PERM = 1042
    }

    override fun onPause() {
        mainHandler.removeCallbacks(aHoldTask)
        resetAnalogSticksOnFocusOrTouch(armGuard = true)
        detachSecondaryDisplay()
        dsp.stopAudio()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        resetAnalogSticksOnFocusOrTouch(armGuard = true)
    }

    private fun onTouchActiveChanged(down: Boolean) {
        touchActive = down
        if (down && (abs(lastRx) > 0.18f || abs(lastRy) > 0.18f)) {
            // Guard against Retroid/Android touch+right-stick latch bug: ignore stale/stuck stick readings until centered or moved!
            rightStickGuard = true
            guardRx = lastRx
            guardRy = lastRy
        }
    }

    private fun resetAnalogSticksOnFocusOrTouch(armGuard: Boolean) {
        l2AxisHeld = false
        r2AxisHeld = false
        session.l2ModifierHeld = fineHeld
        lastHatX = 0
        lastHatY = 0
        if (armGuard && (abs(lastRx) > 0.18f || abs(lastRy) > 0.18f)) {
            rightStickGuard = true
            guardRx = lastRx
            guardRy = lastRy
        }
    }

    override fun onDestroy() {
        controllerDetector.stop()
        displayManager.unregisterDisplayListener(this)
        try { unregisterReceiver(batteryReceiver) } catch (_: Exception) {}
        detachSecondaryDisplay()
        dsp.stopAudio()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
    }

    // ---- Dual-display Presentation management ------------------------------

    private fun updateSecondaryDisplay() {
        val currentDisplayId = display?.displayId ?: 0
        val candidate = displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .firstOrNull { it.displayId != currentDisplayId }
        if (candidate == null) {
            detachSecondaryDisplay()
            session.dualDisplayActive = false
            session.activeDisplay = 0
            return
        }
        if (secondaryPresentation?.display?.displayId == candidate.displayId && secondaryPresentation?.isShowing == true) {
            session.dualDisplayActive = true
            return
        }
        detachSecondaryDisplay()
        try {
            val pres = object : Presentation(this, candidate) {
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    val v = RackView(context, session, painter, displayIndex = 1, batteryProvider = { batteryPct }) { down ->
                        onTouchActiveChanged(down)
                    }
                    secondaryView = v
                    setContentView(v)
                }

                override fun dispatchKeyEvent(event: KeyEvent): Boolean =
                    handleKey(event) || super.dispatchKeyEvent(event)

                override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
                    handleMotion(event) || super.dispatchGenericMotionEvent(event)
            }
            pres.show()
            secondaryPresentation = pres
            session.dualDisplayActive = true
        } catch (_: Exception) {
            session.dualDisplayActive = false
        }
    }

    private fun detachSecondaryDisplay() {
        try { secondaryPresentation?.dismiss() } catch (_: Exception) {}
        secondaryPresentation = null
        secondaryView = null
    }

    override fun onDisplayAdded(displayId: Int) = updateSecondaryDisplay()
    override fun onDisplayRemoved(displayId: Int) = updateSecondaryDisplay()
    override fun onDisplayChanged(displayId: Int) = updateSecondaryDisplay()

    // ---- Gamepad / Hardware Key & Analog Stick Routing ---------------------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        handleKey(event) || super.dispatchKeyEvent(event)

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        handleMotion(event) || super.dispatchGenericMotionEvent(event)

    private fun handleKey(event: KeyEvent): Boolean {
        val now = SystemClock.uptimeMillis()
        val down = event.action == KeyEvent.ACTION_DOWN
        val up = event.action == KeyEvent.ACTION_UP

        when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_SHIFT_LEFT -> {
                l2Held = down
                session.l2ModifierHeld = fineHeld
                session.setHelpHold(fineHeld && r2Active, now)
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_R2 -> {
                r2Held = down
                if (fineHeld && r2Active) {
                    session.setHelpHold(true, now)
                } else if (!r2Active && session.helpOverlayHeld) {
                    session.setHelpHold(false, now)
                } else if (down && event.repeatCount == 0 && !fineHeld) {
                    session.openMenu(MenuKind.ADD_MODULE, now)
                }
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> {
                if (down && event.repeatCount == 0) {
                    // If focused on a multi-choice button, defer quick-cycle until release so holding A (~300ms) opens Value Picker!
                    val foc = session.activeViewport().focusTargetId
                    val isMultiChoiceBtn = session.menuKind == MenuKind.NONE &&
                        foc > 0 &&
                        org.patchcart.core.TargetId.kind(foc) == org.patchcart.core.TargetId.KIND_BTN &&
                        session.doc.moduleById(org.patchcart.core.TargetId.modId(foc))?.let {
                            session.buttonChoicesFor(it.kind, org.patchcart.core.TargetId.subIdx(foc)) != null
                        } == true
                    if (isMultiChoiceBtn) {
                        aBtnPendingCycle = true
                        aHoldFired = false
                        mainHandler.removeCallbacks(aHoldTask)
                        mainHandler.postDelayed(aHoldTask, 300L)
                    } else {
                        aBtnPendingCycle = false
                        aHoldFired = false
                        session.onButtonADown(now)
                    }
                } else if (up) {
                    mainHandler.removeCallbacks(aHoldTask)
                    if (aBtnPendingCycle && !aHoldFired) {
                        aBtnPendingCycle = false
                        session.onButtonADown(now)
                    }
                    aBtnPendingCycle = false
                    aHoldFired = false
                    session.onButtonAUp(now)
                }
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_ESCAPE -> {
                if (down && event.repeatCount == 0) {
                    if (fineHeld && session.menuKind == MenuKind.NONE) {
                        bHeld = false
                        session.openMenu(MenuKind.MODULE_EDIT, now)
                    } else if (session.menuKind != MenuKind.NONE) {
                        bHeld = false
                        session.onButtonB(now)
                    } else {
                        // Hold B + D-pad jumps module-to-module; quick tap B fires normal cancel/unplug/gate on release!
                        bHeld = true
                        bUsedAsNav = false
                    }
                } else if (up) {
                    if (bHeld && !bUsedAsNav) {
                        session.onButtonB(now)
                    }
                    bHeld = false
                    bUsedAsNav = false
                }
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_X -> {
                if (down && event.repeatCount == 0) {
                    if (session.menuKind == MenuKind.ADD_MODULE && !fineHeld) {
                        session.cycleAddTargetCase(+1, now)
                    } else if (fineHeld) {
                        session.undo(now)
                    } else {
                        session.cycleCables(now)
                    }
                }
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_Y -> {
                if (down && event.repeatCount == 0) {
                    if (session.menuKind == MenuKind.ADD_MODULE && !fineHeld) {
                        session.cycleAddTargetRow(+1, now)
                    } else if (fineHeld) {
                        session.redo(now)
                    } else {
                        session.cycleZoom(session.activeDisplay, now)
                    }
                }
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_THUMBR, KeyEvent.KEYCODE_TAB -> {
                if (down && event.repeatCount == 0) session.switchDisplayOrCase(now)
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_THUMBL -> {
                if (down && event.repeatCount == 0) session.toggleMasterMute(now)
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_L1 -> {
                if (down) session.panRackHorizontal(-110, now)
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_R1 -> {
                if (down) session.panRackHorizontal(+110, now)
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_SELECT -> {
                if (down && event.repeatCount == 0) {
                    session.toggleOverviewOnSecondary(now)
                }
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_MENU -> {
                if (down && event.repeatCount == 0) {
                    session.openMenu(if (fineHeld) MenuKind.INFO else MenuKind.PATCHES, now)
                }
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (down) routeDpad(-1, 0, now)
                refreshAll(); return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (down) routeDpad(1, 0, now)
                refreshAll(); return true
            }
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (down) routeDpad(0, -1, now)
                refreshAll(); return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (down) routeDpad(0, 1, now)
                refreshAll(); return true
            }
        }
        return false
    }

    private fun routeDpad(dx: Int, dy: Int, now: Long) {
        if (bHeld && session.menuKind == MenuKind.NONE && !session.heldAdjust) {
            bUsedAsNav = true
            session.jumpModuleSpatial(dx, dy, now)
            return
        }
        if (fineHeld && session.menuKind == MenuKind.NONE && !session.heldAdjust) {
            if (session.onL2ShortcutDpad(dx, dy, now)) return
        }
        session.onDpad(dx, dy, fineHeld, now)
    }

    private fun handleMotion(event: MotionEvent): Boolean {
        val isJoystick = (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            (event.source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
        if (!isJoystick || event.actionMasked != MotionEvent.ACTION_MOVE) return false

        val now = SystemClock.uptimeMillis()
        var handled = false

        // 0. Analog L2 / R2 triggers (supports hold L2+R2 keybinds overlay on analog-trigger handhelds!)
        val lt = maxOf(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE))
        val rt = maxOf(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS))
        val newL2 = lt > 0.55f
        val newR2 = rt > 0.55f
        if (newL2 != l2AxisHeld || newR2 != r2AxisHeld) {
            l2AxisHeld = newL2
            r2AxisHeld = newR2
            session.l2ModifierHeld = fineHeld
            session.setHelpHold(fineHeld && r2Active, now)
            handled = true
        }

        // 1. Hold A + rotate Left Stick clockwise / counter-clockwise to turn the focused knob!
        val lx = event.getAxisValue(MotionEvent.AXIS_X)
        val ly = event.getAxisValue(MotionEvent.AXIS_Y)
        if (session.onLeftStick(lx, ly, fineHeld, now)) {
            handled = true
        }

        // 2. Hat D-pad on Android controllers
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val dx = if (hatX > 0.5f) 1 else if (hatX < -0.5f) -1 else 0
        val dy = if (hatY > 0.5f) 1 else if (hatY < -0.5f) -1 else 0
        if (dx != lastHatX || dy != lastHatY) {
            if (dx != 0 || dy != 0) routeDpad(dx, dy, now)
            lastHatX = dx
            lastHatY = dy
            handled = true
        }

        // 3. Right stick pans wide / multi-row 3U racks both horizontally and vertically!
        // Respects hardware flat deadzone, clamps to maxScroll, and guards against Retroid touch+stick latch!
        val rx = event.getAxisValue(MotionEvent.AXIS_Z)
        val ry = event.getAxisValue(MotionEvent.AXIS_RZ)
        lastRx = rx
        lastRy = ry
        val flatX = event.device?.getMotionRange(MotionEvent.AXIS_Z, event.source)?.flat ?: 0f
        val flatY = event.device?.getMotionRange(MotionEvent.AXIS_RZ, event.source)?.flat ?: 0f
        val dzX = maxOf(0.28f, flatX + 0.08f)
        val dzY = maxOf(0.28f, flatY + 0.08f)

        if (rightStickGuard) {
            val centered = abs(rx) < 0.20f && abs(ry) < 0.20f
            val movedDeliberately = !touchActive && (abs(rx - guardRx) > 0.22f || abs(ry - guardRy) > 0.22f)
            if (centered || movedDeliberately) {
                rightStickGuard = false
            }
        }
        if (!rightStickGuard && !touchActive && session.menuKind == MenuKind.NONE && (abs(rx) > dzX || abs(ry) > dzY)) {
            val vp = session.activeViewport()
            if (abs(rx) > dzX) vp.scrollX = (vp.scrollX + (rx * 14f).toInt()).coerceIn(0, vp.maxScrollX)
            if (abs(ry) > dzY) vp.scrollY = (vp.scrollY + (ry * 14f).toInt()).coerceIn(0, vp.maxScrollY)
            handled = true
        }

        if (handled) refreshAll()
        return handled
    }

    private fun refreshAll() {
        primaryView.invalidate()
        secondaryView?.invalidate()
    }

    /** Crisp haptic/rumble detent tick on phone linear actuator and/or gamepad rumble motor. */
    @Suppress("DEPRECATION")
    private fun triggerHapticTick(strong: Boolean) {
        val strength = session.hapticStrength
        if (!session.hapticsEnabled || strength == org.patchcart.core.HapticStrength.OFF) return

        val (padDur, padAmp) = when (strength) {
            org.patchcart.core.HapticStrength.OFF -> return
            org.patchcart.core.HapticStrength.SOFT -> if (strong) 14L to 165 else 9L to 105
            org.patchcart.core.HapticStrength.CRISP -> if (strong) 22L to 235 else 14L to 165
            org.patchcart.core.HapticStrength.STRONG -> if (strong) 32L to 255 else 20L to 220
        }

        // 1. If a gamepad with rumble is attached (Android 12+), tick its motor!
        var rumbledGamepad = false
        if (session.gamepadConnected && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val im = getSystemService(InputManager::class.java)
                for (id in im?.inputDeviceIds ?: IntArray(0)) {
                    val dev = im?.getInputDevice(id) ?: continue
                    val sources = dev.sources
                    val isPad = (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                        (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                    if (isPad && !dev.isVirtual) {
                        val vm = dev.vibratorManager
                        if (vm.vibratorIds.isNotEmpty()) {
                            vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(padDur, padAmp))
                            rumbledGamepad = true
                            break
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        // 2. Crisp mechanical phone/tablet haptic pulse (uses API 30+ PRIMITIVE_CLICK / PRIMITIVE_THUD when supported!)
        if (!rumbledGamepad) {
            try {
                val vib: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    getSystemService(VibratorManager::class.java)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vib?.hasVibrator() == true) {
                    val effect = buildMechanicalHaptic(vib, strength, strong)
                    vib.vibrate(effect)
                }
            } catch (_: Exception) {}
        }
    }

    private fun buildMechanicalHaptic(
        vib: Vibrator,
        strength: org.patchcart.core.HapticStrength,
        strong: Boolean,
    ): VibrationEffect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val clickSupported = vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
            val thudSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_THUD)
            if (clickSupported) {
                val comp = VibrationEffect.startComposition()
                when (strength) {
                    org.patchcart.core.HapticStrength.SOFT -> {
                        comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, if (strong) 0.72f else 0.45f)
                    }
                    org.patchcart.core.HapticStrength.CRISP -> {
                        comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, if (strong) 1.0f else 0.80f)
                        if (strong && thudSupported) {
                            comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.55f, 12)
                        }
                    }
                    org.patchcart.core.HapticStrength.STRONG -> {
                        comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f)
                        if (thudSupported) {
                            comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, if (strong) 1.0f else 0.75f, 10)
                        } else {
                            comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, if (strong) 1.0f else 0.85f, 14)
                        }
                    }
                    org.patchcart.core.HapticStrength.OFF -> {}
                }
                return comp.compose()
            }
        }
        val (dur, amp) = when (strength) {
            org.patchcart.core.HapticStrength.SOFT -> if (strong) 14L to 170 else 10L to 125
            org.patchcart.core.HapticStrength.CRISP -> if (strong) 22L to 240 else 15L to 200
            org.patchcart.core.HapticStrength.STRONG -> if (strong) 34L to 255 else 22L to 240
            org.patchcart.core.HapticStrength.OFF -> 1L to 1
        }
        return VibrationEffect.createOneShot(dur, amp)
    }
}
