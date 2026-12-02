package org.cartridgeui.android

import android.content.Context
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice

/**
 * Reusable Android physical gamepad/controller detector (mirrors Thor Tracker's InputManager pattern).
 * Cleanly isolated in `org.cartridgeui.android` for future shared Android Cartridge host extraction.
 */
class ControllerDetector(
    context: Context,
    private val onChanged: (connected: Boolean) -> Unit,
) : InputManager.InputDeviceListener {

    private val inputManager = context.getSystemService(InputManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    var hasGamepad: Boolean = false
        private set

    fun start() {
        refresh()
        inputManager.registerInputDeviceListener(this, handler)
    }

    fun stop() {
        inputManager.unregisterInputDeviceListener(this)
    }

    fun refresh(): Boolean {
        val detected = inputManager.inputDeviceIds.any { id ->
            val dev = inputManager.getInputDevice(id) ?: return@any false
            if (dev.isVirtual) return@any false
            val src = dev.sources
            val isPad = (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            isPad
        }
        val changed = detected != hasGamepad
        hasGamepad = detected
        if (changed) onChanged(detected)
        return detected
    }

    override fun onInputDeviceAdded(deviceId: Int) { refresh() }
    override fun onInputDeviceRemoved(deviceId: Int) { refresh() }
    override fun onInputDeviceChanged(deviceId: Int) { refresh() }
}
