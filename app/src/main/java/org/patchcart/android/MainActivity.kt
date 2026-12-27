package org.patchcart.android

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.Presentation
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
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
import android.provider.MediaStore
import android.text.InputType
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import org.cartridgeui.android.ControllerDetector
import org.patchcart.core.MenuKind
import org.patchcart.core.RackPainter
import org.patchcart.core.RackSession
import org.patchcart.core.SplitViewMode
import java.io.File
import kotlin.math.abs

/**
 * PatchCart Android dual-display host (AYN Thor / Retroid Pocket Duo / single-screen Android).
 */
class MainActivity : Activity(), DisplayManager.DisplayListener {

    private lateinit var midi: MidiHost
    private lateinit var dsp: NativeDsp
    private lateinit var session: RackSession
    private lateinit var painter: RackPainter
    private lateinit var displayManager: DisplayManager
    private lateinit var audioManager: AudioManager
    private lateinit var primaryView: RackView
    private lateinit var rootLayout: LinearLayout
    private lateinit var splitDivider: View
    private lateinit var splitSecondaryView: RackView
    private lateinit var controllerDetector: ControllerDetector
    private var audioFocusRequest: AudioFocusRequest? = null
    private var audioPausedByFocus = false
    private var isResumedActivity = false

    private var secondaryPresentation: Presentation? = null
    private var secondaryView: RackView? = null
    private var batteryPct: Int = 84
    private var l2Held: Boolean = false
    private var r2Held: Boolean = false
    private var l2AxisHeld: Boolean = false
    private var r2AxisHeld: Boolean = false
    private var bHeld: Boolean = false
    private var bUsedAsNav: Boolean = false
    private var pendingATarget = -1
    private var pendingADisplay = -1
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
    private fun pendingAStillFocused(): Boolean = pendingATarget > 0 &&
        session.menuKind == MenuKind.NONE && session.activeDisplay == pendingADisplay &&
        session.activeViewport().focusTargetId == pendingATarget

    private val aHoldTask = Runnable {
        if (pendingAStillFocused() && session.onButtonAHold(SystemClock.uptimeMillis())) refreshAll()
        pendingATarget = -1
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (level >= 0 && scale > 0) batteryPct = (level * 100) / scale
        }
    }

    private val noisyAudioReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && !session.masterMuted) {
                session.toggleMasterMute(SystemClock.uptimeMillis())
                session.setStatus("HEADPHONES UNPLUGGED · MUTED", SystemClock.uptimeMillis())
                refreshAll()
            }
        }
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                audioPausedByFocus = true
                midi.disconnect()
                session.disarmRecording()
                if (session.library) session.closeLibrary()
                dsp.stopAudio()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (audioPausedByFocus && isResumedActivity) {
                    audioPausedByFocus = false
                    dsp.startAudio()
                    session.syncMicFromDoc()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        dsp = NativeDsp()
        val recDir = PatchCartFileProvider.recDir(this)
        dsp.setRecordingDir(recDir.absolutePath)

        session = RackSession(dsp, AndroidPatchStorage(this))
        midi = MidiHost(this, dsp, session)
        session.onMidi = { midi.choose() }
        session.onPanic = { midi.disconnect(panic = true) }
        session.onSample = { name, impulse ->
            if (name == null) {
                @Suppress("DEPRECATION")
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "audio/*"
                }, if (impulse) REQ_IR else REQ_SAMPLE)
            } else loadSample(File(recDir,name), null, impulse)
        }
        session.isTouchDevice = true
        val startMs = SystemClock.uptimeMillis()
        if (!session.restoreAutosaveIfPresent(startMs)) {
            session.maybeShowWelcome(startMs)
        }
        session.onMicRequested = { wantLive ->
            if (!wantLive) {
                dsp.setMicEnabled(false)
            } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                dsp.setMicEnabled(true)
            } else {
                showMicRationaleAndRequest()
            }
        }
        session.onHapticTick = { strong -> triggerHapticTick(strong) }
        session.onRequestTextInput = { title, initial, hint, onResult ->
            showNativeTextPrompt(title, initial, hint, onResult)
        }
        session.onSharePatch = { name, json -> sharePatchJson(name, json) }
        session.onImportPatchRequested = { launchPatchImportPicker() }
        session.onCopyToClipboard = { label, text ->
            try {
                val cm = getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("PatchCart Patch: $label", text))
                cm != null
            } catch (_: Exception) {
                false
            }
        }
        session.onReadFromClipboard = {
            try {
                val cm = getSystemService(ClipboardManager::class.java)
                cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
            } catch (_: Exception) {
                null
            }
        }
        session.onShareWavTake = { fn -> shareWavTake(fn) }
        session.onExportWavTake = { fn -> exportWavTakeToMusic(fn) }
        session.onSplitViewChanged = { runOnUiThread { applySplitLayout() } }

        painter = RackPainter(session)
        displayManager = getSystemService(DisplayManager::class.java)
        audioManager = getSystemService(AudioManager::class.java)

        primaryView = RackView(this, session, painter, displayIndex = 0, batteryProvider = { batteryPct }) { down ->
            onTouchActiveChanged(down)
        }
        splitDivider = View(this).apply {
            setBackgroundColor(0xFF4B5192.toInt())
            visibility = View.GONE
        }
        splitSecondaryView = RackView(this, session, painter, displayIndex = 1, batteryProvider = { batteryPct }) { down ->
            onTouchActiveChanged(down)
        }.apply {
            visibility = View.GONE
        }
        val divPx = (resources.displayMetrics.density * 2f).toInt().coerceAtLeast(2)
        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(primaryView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT))
            addView(splitDivider, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, divPx))
            addView(splitSecondaryView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 42f))
        }
        setContentView(rootLayout)
        applySplitLayout()

        controllerDetector = ControllerDetector(this) { connected ->
            session.gamepadConnected = connected
            if (!connected) releaseController()
            refreshAll()
        }
        session.gamepadConnected = controllerDetector.refresh()
        controllerDetector.start()

        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        registerReceiver(noisyAudioReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        displayManager.registerDisplayListener(this, mainHandler)
    }

    override fun onResume() {
        super.onResume()
        isResumedActivity = true
        hideSystemBars()
        requestAudioFocusForSynth()
        if (!audioPausedByFocus) {
            dsp.startAudio()
            session.syncMicFromDoc()
        }
        updateSecondaryDisplay()
    }

    private fun requestAudioFocusForSynth() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(audioFocusListener, mainHandler)
            .build()
        audioFocusRequest = req
        val granted = audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (granted) audioPausedByFocus = false
    }

    private fun abandonAudioFocusForSynth() {
        audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        audioFocusRequest = null
    }

    private fun showNativeTextPrompt(title: String, initial: String, hint: String, onResult: (String) -> Unit) {
        runOnUiThread {
            val input = EditText(this).apply {
                setText(initial)
                setHint(hint)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                setSingleLine(true)
                setSelection(text.length)
            }
            val dlg = AlertDialog.Builder(this)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("OK") { _, _ ->
                    onResult(input.text.toString())
                    hideSystemBars()
                    refreshAll()
                }
                .setNegativeButton("CANCEL") { _, _ -> hideSystemBars() }
                .setOnCancelListener { hideSystemBars() }
                .create()
            dlg.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
            dlg.show()
            input.requestFocus()
        }
    }

    private fun sharePatchJson(name: String, json: String) {
        try {
            val slug = name.trim().uppercase().replace(Regex("[^A-Z0-9_-]+"), "_").trim('_').ifEmpty { "PATCHCART" }.take(28)
            val outFile = File(PatchCartFileProvider.shareCacheDir(this), "$slug.patchcart.json")
            outFile.writeText(json)
            val uri = PatchCartFileProvider.uriForSharedPatch(this, outFile.name)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "PatchCart Patch: $name")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share PatchCart Patch"))
        } catch (_: Exception) {
            session.setStatus("SHARE FAILED", SystemClock.uptimeMillis())
            refreshAll()
        }
    }

    private fun launchPatchImportPicker() {
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream"))
            }
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_IMPORT_PATCH)
        } catch (_: Exception) {
            session.setStatus("FILE PICKER UNAVAILABLE", SystemClock.uptimeMillis())
            refreshAll()
        }
    }

    private fun shareWavTake(fileName: String) {
        try {
            val f = File(PatchCartFileProvider.recDir(this), fileName)
            if (!f.exists()) {
                session.setStatus("WAV FILE NOT FOUND", SystemClock.uptimeMillis())
                refreshAll()
                return
            }
            val uri = PatchCartFileProvider.uriForWav(this, f.name)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/wav"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "PatchCart Recording: $fileName")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share WAV Recording"))
        } catch (_: Exception) {
            session.setStatus("WAV SHARE FAILED", SystemClock.uptimeMillis())
            refreshAll()
        }
    }

    private fun exportWavTakeToMusic(fileName: String) {
        val now = SystemClock.uptimeMillis()
        try {
            val src = File(PatchCartFileProvider.recDir(this), fileName)
            if (!src.exists()) {
                session.setStatus("WAV FILE NOT FOUND", now)
                refreshAll()
                return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/PatchCart")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val resolver = contentResolver
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        src.inputStream().use { inp -> inp.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    session.setStatus("EXPORTED → MUSIC/PATCHCART", now)
                } else {
                    session.setStatus("MUSIC EXPORT FAILED", now)
                }
            } else {
                session.setStatus("USE SHARE TO EXPORT ON API 28", now)
            }
        } catch (_: Exception) {
            session.setStatus("MUSIC EXPORT FAILED", now)
        }
        refreshAll()
    }

    private fun loadSample(file: File?, uri: android.net.Uri?, impulse: Boolean) {
        Thread {
            val ok = runCatching {
                val f = file ?: File.createTempFile("sample",".wav",cacheDir)
                try {
                    if (uri != null) contentResolver.openInputStream(uri)!!.use { input ->
                        f.outputStream().use { out ->
                            val buf = ByteArray(16384)
                            var total = 0
                            while (total < 24*1024*1024) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf,0,n)
                                total += n
                            }
                        }
                    }
                    dsp.loadSample(f.absolutePath, impulse)
                } finally { if (file == null) f.delete() }
            }.getOrDefault(false)
            runOnUiThread {
                if (ok) {
                    if (impulse) session.irLoaded = true else session.sampleLoaded = true
                }
                val result = if (!ok) "NEED 16/24 BIT PCM WAV" else if (impulse) "IR LOADED" else "SAMPLE LOADED"
                session.setStatus(result, SystemClock.uptimeMillis())
            }
        }.start()
    }

    @Deprecated("Using Activity.onActivityResult to keep APK zero-AndroidX")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if ((requestCode == REQ_SAMPLE || requestCode == REQ_IR) && resultCode == RESULT_OK) {
            loadSample(null, data?.data ?: return, requestCode == REQ_IR)
            return
        }
        if (requestCode == REQ_IMPORT_PATCH && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val now = SystemClock.uptimeMillis()
            try {
                val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (text != null && session.loadJson(text, now)) {
                    session.menuKind = MenuKind.NONE
                    session.saveAutosaveNow()
                    session.setStatus("IMPORTED: ${session.doc.name}", now)
                } else {
                    session.setStatus("INVALID PATCH FILE", now)
                }
            } catch (_: Exception) {
                session.setStatus("IMPORT FAILED", now)
            }
            refreshAll()
        }
    }

    private fun showMicRationaleAndRequest() {
        runOnUiThread {
            if (shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
                AlertDialog.Builder(this)
                    .setTitle("Microphone for MIC·1")
                    .setMessage("PatchCart uses your microphone strictly for live local audio processing inside the MIC·1 module. Audio never leaves your device.")
                    .setPositiveButton("CONTINUE") { _, _ ->
                        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC_PERM)
                    }
                    .setNegativeButton("KEEP MUTED") { _, _ ->
                        muteAllMicModules()
                        hideSystemBars()
                    }
                    .setOnCancelListener {
                        muteAllMicModules()
                        hideSystemBars()
                    }
                    .show()
            } else {
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC_PERM)
            }
        }
    }

    private fun muteAllMicModules() {
        for (m in session.doc.modules) {
            if (m.kind == org.patchcart.core.ModuleKind.MIC_ENV) {
                session.updateParam(m.id, 4, 0f, SystemClock.uptimeMillis())
            }
        }
        refreshAll()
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
                muteAllMicModules()
                session.setStatus("MIC PERMISSION DENIED", SystemClock.uptimeMillis())
            }
            refreshAll()
        }
    }

    companion object {
        private const val REQ_MIC_PERM = 1042
        private const val REQ_SAMPLE = 1044
        private const val REQ_IR = 1045
        private const val REQ_IMPORT_PATCH = 1043
    }

    override fun onPause() {
        midi.disconnect()
        session.disarmRecording()
        if (session.library) session.closeLibrary()
        isResumedActivity = false
        releaseController()
        session.saveAutosaveNow()
        detachSecondaryDisplay()
        abandonAudioFocusForSynth()
        dsp.stopAudio()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!::session.isInitialized) return
        if (hasFocus) resetAnalogSticksOnFocusOrTouch(armGuard = true) else releaseController()
    }

    // Android can deliver the release to a dialog, the system UI or the other window.
    // Never leave B jumping modules, L2 firing shortcuts, or a held gate active on return.
    private fun releaseController() {
        mainHandler.removeCallbacks(aHoldTask)
        pendingATarget = -1
        bHeld = false
        bUsedAsNav = false
        l2Held = false
        r2Held = false
        resetAnalogSticksOnFocusOrTouch(armGuard = true)
        val now = SystemClock.uptimeMillis()
        session.setHelpHold(false, now)
        session.onButtonAUp(now)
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
        midi.destroy()
        controllerDetector.stop()
        displayManager.unregisterDisplayListener(this)
        try { unregisterReceiver(batteryReceiver) } catch (_: Exception) {}
        try { unregisterReceiver(noisyAudioReceiver) } catch (_: Exception) {}
        abandonAudioFocusForSynth()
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

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        session.cancelActiveTouchDrags()
        resetAnalogSticksOnFocusOrTouch(armGuard = true)
        hideSystemBars()
        updateSecondaryDisplay()
        applySplitLayout()
        primaryView.requestApplyInsets()
        splitSecondaryView.requestApplyInsets()
    }

    private fun shouldUseSingleScreenSplit(): Boolean {
        if (secondaryPresentation?.isShowing == true) return false
        return when (session.splitViewMode) {
            SplitViewMode.ON -> true
            SplitViewMode.OFF -> false
            SplitViewMode.AUTO -> resources.configuration.smallestScreenWidthDp >= 560
        }
    }

    private fun applySplitLayout() {
        val physDual = secondaryPresentation?.isShowing == true
        val splitOn = shouldUseSingleScreenSplit()
        if (splitOn) {
            primaryView.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 58f)
            splitDivider.visibility = View.VISIBLE
            splitSecondaryView.visibility = View.VISIBLE
        } else {
            primaryView.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
            splitDivider.visibility = View.GONE
            splitSecondaryView.visibility = View.GONE
        }
        session.dualDisplayActive = physDual || splitOn
        if (!session.dualDisplayActive) {
            session.activeDisplay = 0
        }
        rootLayout.requestLayout()
        refreshAll()
    }

    // ---- Dual-display Presentation management ------------------------------

    private fun updateSecondaryDisplay() {
        val currentDisplayId = display?.displayId ?: 0
        val candidate = displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .firstOrNull { it.displayId != currentDisplayId }
        if (candidate == null) {
            detachSecondaryDisplay()
            applySplitLayout()
            return
        }
        if (secondaryPresentation?.display?.displayId == candidate.displayId && secondaryPresentation?.isShowing == true) {
            applySplitLayout()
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
        } catch (_: Exception) {
            detachSecondaryDisplay()
        }
        applySplitLayout()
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
        session.userActivity(now)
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
                    mainHandler.removeCallbacks(aHoldTask)
                    if (isMultiChoiceBtn) {
                        pendingATarget = foc
                        pendingADisplay = session.activeDisplay
                        mainHandler.postDelayed(aHoldTask, 300L)
                    } else {
                        pendingATarget = -1
                        session.onButtonADown(now)
                    }
                } else if (up) {
                    mainHandler.removeCallbacks(aHoldTask)
                    if (!event.isCanceled && pendingAStillFocused()) session.onButtonADown(now)
                    pendingATarget = -1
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
                    if (bHeld && !bUsedAsNav && !event.isCanceled) {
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

    private fun routeHat(x: Float, y: Float, now: Long): Boolean {
        val dx = if (x > 0.5f) 1 else if (x < -0.5f) -1 else 0
        val dy = if (y > 0.5f) 1 else if (y < -0.5f) -1 else 0
        if (dx == 0 && dy == 0 && lastHatX == 0 && lastHatY == 0) return false
        // Right → down-right → down means one Right and one Down. Releasing Right must
        // not send Down again. Consume held samples too, including unrelated stick jitter.
        val stepX = if (dx != lastHatX) dx else 0
        val stepY = if (dy != lastHatY) dy else 0
        lastHatX = dx
        lastHatY = dy
        if (stepX != 0 || stepY != 0) routeDpad(stepX, stepY, now)
        return true
    }

    private fun handleMotion(event: MotionEvent): Boolean {
        val isJoystick = (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            (event.source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
        if (!isJoystick || event.actionMasked != MotionEvent.ACTION_MOVE) return false

        val now = SystemClock.uptimeMillis()
        session.userActivity(now)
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

        // 2. A quick tap can be batched with its release in a single MotionEvent.
        for (i in 0 until event.historySize) {
            if (routeHat(event.getHistoricalAxisValue(MotionEvent.AXIS_HAT_X, i),
                    event.getHistoricalAxisValue(MotionEvent.AXIS_HAT_Y, i), now)) handled = true
        }
        if (routeHat(event.getAxisValue(MotionEvent.AXIS_HAT_X), event.getAxisValue(MotionEvent.AXIS_HAT_Y), now))
            handled = true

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
        if (splitSecondaryView.visibility == View.VISIBLE) {
            splitSecondaryView.invalidate()
        }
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
