package org.patchcart.core

/**
 * Reusable zero-allocation telemetry container populated from the C++20 DSP engine at 60 fps.
 */
class TelemetryFrame {
    var frameCounter: Long = 0L
    var masterPeakL: Float = 0f
    var masterPeakR: Float = 0f
    var cpuLoadPct: Float = 0f
    val scope = FloatArray(64)
    val crtA = FloatArray(64)
    val crtB = FloatArray(64)
    val busPeak = FloatArray(6)
    val deskPeak = FloatArray(16)
    var deskMasterPeakL: Float = 0f
    var deskMasterPeakR: Float = 0f

    var midiBar = 0
    var takeStatus = 0
    private val ids = IntArray(256)
    private val slots = IntArray(256)
    init { for (i in 1..127) register(i, i) } // Allow synthetic frames before the first bridge update.
    fun beginFrame() { ids.fill(0) }
    fun register(id: Int, slot: Int) {
        var i = id and 255
        while (ids[i] != 0 && ids[i] != id) i = (i + 1) and 255
        ids[i] = id
        slots[i] = slot
    }
    private fun read(data: Array<FloatArray>, id: Int, port: Int): Float {
        if (id <= 0 || port !in data[0].indices) return 0f
        var i = id and 255
        while (ids[i] != 0 && ids[i] != id) i = (i + 1) and 255
        return if (ids[i] == id) data[slots[i]][port] else 0f
    }
    val inPeaks = Array(128) { FloatArray(16) }
    val outPeaks = Array(128) { FloatArray(16) }
    val aux = Array(128) { FloatArray(4) }

    fun inPeak(modId: Int, port: Int): Float =
        read(inPeaks, modId, port)

    fun outPeak(modId: Int, port: Int): Float =
        read(outPeaks, modId, port)

    fun auxVal(modId: Int, idx: Int): Float =
        read(aux, modId, idx)
}

class AudioDiagnostics {
    var sampleRate: Int = 48000
    var framesPerBurst: Int = 128
    var exclusive: Boolean = false
    var xRunCount: Int = 0
    var recordDir: String = ""
    var wavTakes: List<String> = emptyList()

    val latencyMs: Float get() = if (sampleRate > 0) (framesPerBurst * 2f * 1000f) / sampleRate else 0f
}

/**
 * Platform-independent bridge to the native C++20 DSP engine.
 */
interface DspBridge {
    fun liveEvent(scene: Boolean): Int = 0
    fun loadSample(path: String, impulse: Boolean): Boolean = false
    fun takeCommand(name: String, op: Int, first: Int, last: Int) {}
    fun takeInfo(data: FloatArray) {}
    fun syncFullPatch(doc: PatchDocument)
    fun setParam(modId: Int, paramIndex: Int, value: Float)
    fun setCvAtten(modId: Int, paramIndex: Int, value: Float) {}
    fun addCable(cable: PatchCable)
    fun removeCable(cableId: Int)
    fun readTelemetry(out: TelemetryFrame)
    fun readDiagnostics(out: AudioDiagnostics) {}
    fun setMicEnabled(enabled: Boolean) {}
    fun setMasterMute(muted: Boolean) {}
    fun setDeskChannelParam(ch: Int, paramIdx: Int, value: Float) {}
    fun setDeskMasterParam(paramIdx: Int, value: Float) {}
    /** Optional tactile mechanical jack plug-in (`true`) / unplug (`false`) micro-click (excluded from WAV tape!). */
    fun triggerJackClick(plugIn: Boolean) {}
}

/** No-op bridge for headless UI/layout tests on JVM. */
object NullDspBridge : DspBridge {
    override fun syncFullPatch(doc: PatchDocument) {}
    override fun setParam(modId: Int, paramIndex: Int, value: Float) {}
    override fun addCable(cable: PatchCable) {}
    override fun removeCable(cableId: Int) {}
    override fun readTelemetry(out: TelemetryFrame) {}
}
