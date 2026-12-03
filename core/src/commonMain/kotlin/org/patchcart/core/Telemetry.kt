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

    // Indexed by moduleId up to 127 for O(1) zero-allocation lookups during painting
    val inPeaks = Array(128) { FloatArray(16) }
    val outPeaks = Array(128) { FloatArray(16) }
    val aux = Array(128) { FloatArray(4) }

    fun inPeak(modId: Int, port: Int): Float =
        if (modId in inPeaks.indices && port in 0 until 16) inPeaks[modId][port] else 0f

    fun outPeak(modId: Int, port: Int): Float =
        if (modId in outPeaks.indices && port in 0 until 16) outPeaks[modId][port] else 0f

    fun auxVal(modId: Int, idx: Int): Float =
        if (modId in aux.indices && idx in 0 until 4) aux[modId][idx] else 0f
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
