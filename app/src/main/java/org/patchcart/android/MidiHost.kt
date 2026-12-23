package org.patchcart.android

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.patchcart.core.RackSession
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** A device's input is PatchCart's output. Serialize all writes and closes off the audio thread. */
class MidiHost(private val activity: Activity, private val dsp: NativeDsp, private val session: RackSession) {
    private val manager = activity.getSystemService(Context.MIDI_SERVICE) as? MidiManager
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadScheduledExecutor()
    private val devices = mutableMapOf<Int, MidiDevice>()
    private var tx: MidiInputPort? = null
    private var rx: MidiOutputPort? = null
    private var receiver: MidiReceiver? = null
    private val inputLock = Any()
    @Volatile private var epoch = 0
    private val bytes = ByteArray(3)
    private var task: ScheduledFuture<*>? = null
    private val callback = object : MidiManager.DeviceCallback() {
        override fun onDeviceRemoved(info: MidiDeviceInfo) {
            if (info.id in devices) {
                disconnect()
                status("MIDI UNPLUGGED")
            }
        }
    }

    init {
        @Suppress("DEPRECATION") // API 28 byte-stream MIDI transport
        manager?.registerDeviceCallback(callback, main)
    }

    private data class Port(val device: MidiDeviceInfo, val index: Int) {
        val label get() = (device.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI " + device.id) +
            " · " + (index + 1)
    }

    private fun status(text: String) = session.setStatus(text, SystemClock.uptimeMillis())

    @Suppress("DEPRECATION")
    fun choose() {
        val midi = manager ?: return status("MIDI UNAVAILABLE")
        val all = midi.devices
        val inputs = all.flatMap { info -> List(info.outputPortCount) { Port(info, it) } }
        val outputs = all.flatMap { info -> List(info.inputPortCount) { Port(info, it) } }
        fun pick(title: String, choices: List<Port>, action: (Port?) -> Unit) {
            val labels = listOf("Off") + choices.map { it.label }
            AlertDialog.Builder(activity).setTitle(title).setItems(labels.toTypedArray()) { _, i ->
                action(choices.getOrNull(i - 1))
            }.setNeutralButton("Disconnect") { _, _ -> disconnect() }.show()
        }
        pick("MIDI IN · play PatchCart", inputs) { source ->
            pick("MIDI OUT · control hardware", outputs) { destination ->
                connect(midi, source, destination)
            }
        }
    }

    private fun connect(manager: MidiManager, source: Port?, destination: Port?) {
        disconnect()
        val targets = listOfNotNull(source?.device, destination?.device).distinctBy { it.id }
        if (targets.isEmpty()) return
        val ticket = epoch
        fun fail() {
            disconnect()
            status("MIDI OPEN FAILED · CHECK PORT")
        }
        fun open(index: Int) {
            if (ticket != epoch) return
            try {
                if (index < targets.size) {
                    manager.openDevice(targets[index], { device ->
                        when {
                            ticket != epoch -> try { device?.close() } catch (_: IOException) {}
                            device == null -> fail()
                            else -> {
                                devices[device.info.id] = device
                                open(index + 1)
                            }
                        }
                    }, main)
                    return
                }
                rx = source?.let { devices[it.device.id]?.openOutputPort(it.index) }
                tx = destination?.let { devices[it.device.id]?.openInputPort(it.index) }
                if ((source != null && rx == null) || (destination != null && tx == null)) return fail()
                val port = tx
                io.execute {
                    synchronized(inputLock) { dsp.midiOpen(port != null) }
                    main.post {
                        if (ticket != epoch) return@post
                        receiver = object : MidiReceiver() {
                            override fun onSend(data: ByteArray, offset: Int, count: Int, timestamp: Long) {
                                synchronized(inputLock) {
                                    if (ticket == epoch) dsp.midiReceive(data, offset, count, timestamp)
                                }
                            }
                        }.also { rx?.connect(it) }
                        session.midiLabel = listOfNotNull(source?.let { "IN" }, destination?.let { "OUT" })
                            .joinToString(" + ")
                        status("MIDI " + session.midiLabel)
                        if (port != null) task = io.scheduleWithFixedDelay({
                            try {
                                if (ticket == epoch) pump(port, 128)
                            } catch (_: IOException) {
                                main.post { if (ticket == epoch) fail() }
                            }
                        }, 0, 1, TimeUnit.MILLISECONDS)
                    }
                }
            } catch (_: RuntimeException) {
                fail()
            }
        }
        // Wait for a previously selected device to close before opening the same port again.
        io.execute { main.post { open(0) } }
    }

    private fun pump(port: MidiInputPort, budget: Int) {
        repeat(budget) {
            val msg = dsp.midiNext()
            if (msg == 0) return
            for (k in 0..2) bytes[k] = (msg ushr (8*k)).toByte()
            port.send(bytes, 0, if ((msg and 255) >= 0xf8) 1 else 3, dsp.midiTime())
        }
    }

    fun disconnect(panic: Boolean = false) {
        ++epoch
        task?.cancel(false)
        task = null
        val port = tx
        val input = rx
        val connected = devices.values.toList()
        devices.clear()
        receiver?.let { input?.disconnect(it) }
        receiver = null
        rx = null
        tx = null
        session.midiLabel = "OFF"
        session.learnCC = -1
        if (connected.isEmpty()) return
        io.execute {
            synchronized(inputLock) { dsp.midiClose(panic) }
            if (port != null) try {
                if (panic) try { port.flush() } catch (_: IOException) {}
                pump(port, 2048 + 17)
            } catch (_: IOException) { /* Device was unplugged. */ }
            for (item in listOfNotNull(input, port) + connected) {
                try { item.close() } catch (_: IOException) {}
            }
        }
    }

    fun destroy() {
        manager?.unregisterDeviceCallback(callback)
        disconnect()
        io.shutdown()
    }
}
