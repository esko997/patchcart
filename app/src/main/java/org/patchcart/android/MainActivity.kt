package org.patchcart.android

import android.app.Activity
import android.app.Presentation
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import org.patchcart.core.RackPainter
import org.patchcart.core.RackSession
import kotlin.math.abs

/**
 * PatchCart Android dual-display host (AYN Thor / Retroid Pocket Duo / single-screen Android).
 * Display 0 (Primary) renders Viewport 0; Display 1 (Presentation) renders Viewport 1 over the same DSP graph.
 */
class MainActivity : Activity(), DisplayManager.DisplayListener {

    private lateinit var dsp: NativeDsp
    private lateinit var session: RackSession
    private lateinit var painter: RackPainter
    private lateinit var displayManager: DisplayManager
    private lateinit var primaryView: RackView

    private var secondaryPresentation: Presentation? = null
    private var secondaryView: RackView? = null
    private var batteryPct: Int = 84
    private var fineHeld: Boolean = false
    private var lastStickDirX: Int = 0
    private var lastStickDirY: Int = 0

    private val mainHandler = Handler(Looper.getMainLooper())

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
        session = RackSession(dsp)
        painter = RackPainter(session)
        displayManager = getSystemService(DisplayManager::class.java)

        primaryView = RackView(this, session, painter, displayIndex = 0) { batteryPct }
        setContentView(primaryView)

        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        displayManager.registerDisplayListener(this, mainHandler)
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        dsp.startAudio()
        updateSecondaryDisplay()
    }

    override fun onPause() {
        detachSecondaryDisplay()
        dsp.stopAudio()
        super.onPause()
    }

    override fun onDestroy() {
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
                    val v = RackView(context, session, painter, displayIndex = 1) { batteryPct }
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

    // ---- Gamepad / Hardware Key Routing ------------------------------------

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
                fineHeld = down
                return true
            }
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> {
                if (down && event.repeatCount == 0) session.onButtonADown(now)
                else if (up) session.onButtonAUp()
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_ESCAPE -> {
                if (down && event.repeatCount == 0) session.onButtonB(now)
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_X -> {
                if (down && event.repeatCount == 0) session.cycleCables(now)
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_Y -> {
                if (down && event.repeatCount == 0) session.cycleZoom(session.activeDisplay, now)
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_TAB -> {
                if (down && event.repeatCount == 0) session.switchDisplayOrCase(now)
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_SELECT -> {
                if (down && event.repeatCount == 0 && session.dualDisplayActive) {
                    session.toggleOverviewOnSecondary(now)
                }
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_START -> {
                if (down && event.repeatCount == 0) session.resetPatch(now)
                refreshAll()
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (down) session.onDpad(-1, 0, fineHeld, now)
                refreshAll(); return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (down) session.onDpad(1, 0, fineHeld, now)
                refreshAll(); return true
            }
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (down) session.onDpad(0, -1, fineHeld, now)
                refreshAll(); return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (down) session.onDpad(0, 1, fineHeld, now)
                refreshAll(); return true
            }
        }
        return false
    }

    private fun handleMotion(event: MotionEvent): Boolean {
        val now = SystemClock.uptimeMillis()
        // Handle hat D-pad on Android controllers
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val dx = if (hatX > 0.5f) 1 else if (hatX < -0.5f) -1 else 0
        val dy = if (hatY > 0.5f) 1 else if (hatY < -0.5f) -1 else 0
        if (dx != lastStickDirX || dy != lastStickDirY) {
            if (dx != 0 || dy != 0) {
                session.onDpad(dx, dy, fineHeld, now)
                refreshAll()
            }
            lastStickDirX = dx
            lastStickDirY = dy
            return true
        }
        // Right stick pans wide racks horizontally!
        val rz = event.getAxisValue(MotionEvent.AXIS_Z)
        if (abs(rz) > 0.25f) {
            val vp = session.activeViewport()
            vp.scrollX = (vp.scrollX + (rz * 12f).toInt()).coerceAtLeast(0)
            refreshAll()
            return true
        }
        return false
    }

    private fun refreshAll() {
        primaryView.invalidate()
        secondaryView?.invalidate()
    }
}
