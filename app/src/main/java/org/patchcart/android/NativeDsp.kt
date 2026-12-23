package org.patchcart.android

import org.patchcart.core.AudioDiagnostics
import org.patchcart.core.DspBridge
import org.patchcart.core.PatchCable
import org.patchcart.core.PatchDocument
import org.patchcart.core.TelemetryFrame
import java.io.File
import kotlin.math.roundToInt

class NativeDsp : DspBridge {
    private val rawTelemetry = FloatArray(222 + 128 * 37)
    private val rawDiag = IntArray(4)
    private var recordDirPath: String = ""

    external fun midiReceive(bytes: ByteArray, offset: Int, count: Int, time: Long)
    external fun midiNext(): Int
    external fun midiTime(): Long
    external fun midiOpen(output: Boolean)
    external fun midiClose(panic: Boolean)
    override external fun liveEvent(scene: Boolean): Int
    override external fun loadSample(path: String, impulse: Boolean): Boolean
    override external fun takeCommand(name: String, op: Int, first: Int, last: Int)
    override external fun takeInfo(data: FloatArray)

    fun startAudio(): Boolean = nativeStart()
    fun stopAudio() = nativeStop()
    override fun setMicEnabled(enabled: Boolean) {
        if (enabled) nativeStartMic() else nativeStopMic()
    }
    override fun setMasterMute(muted: Boolean) {
        nativeSetMasterMute(muted)
    }
    override fun triggerJackClick(plugIn: Boolean) {
        nativeTriggerJackClick(plugIn)
    }
    fun setRecordingDir(path: String) {
        recordDirPath = path
        nativeSetRecordDir(path)
    }

    override fun readDiagnostics(out: AudioDiagnostics) {
        nativeReadDiagnostics(rawDiag)
        out.sampleRate = rawDiag[0]
        out.framesPerBurst = rawDiag[1]
        out.exclusive = rawDiag[2] != 0
        out.xRunCount = rawDiag[3]
        out.recordDir = recordDirPath
        out.wavTakes = try {
            File(recordDirPath).listFiles { f -> f.isFile && f.name.endsWith(".wav", ignoreCase = true) && f.length() > 44L }
                ?.sortedByDescending { it.lastModified() }
                ?.map { it.name }
                ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    override fun syncFullPatch(doc: PatchDocument) {
        nativeClearPatch()
        for (m in doc.modules) {
            nativeAddModule(m.kind.nativeId, m.id)
            for (i in m.params.indices) {
                nativeSetParam(m.id, i, m.params[i])
            }
            for ((pIdx, att) in m.cvAtten) {
                nativeSetCvAtten(m.id, pIdx, att)
            }
        }
        for (c in doc.cables) {
            nativeAddCable(c.fromModule, c.fromPort, c.toModule, c.toPort, c.id)
        }
        // Sync 16-channel Mixing Desk + Master Strip state
        for (ch in 0 until doc.desk.channels.size.coerceAtMost(16)) {
            val strip = doc.desk.channels[ch]
            for (p in 0..10) nativeSetDeskChannelParam(ch, p, strip.paramValue(p))
        }
        for (p in 0..4) nativeSetDeskMasterParam(p, doc.desk.masterParamValue(p))
        nativeCommit()
    }

    override fun setParam(modId: Int, paramIndex: Int, value: Float) {
        nativeSetParam(modId, paramIndex, value)
    }

    override fun setCvAtten(modId: Int, paramIndex: Int, value: Float) {
        nativeSetCvAtten(modId, paramIndex, value)
    }

    override fun setDeskChannelParam(ch: Int, paramIdx: Int, value: Float) {
        nativeSetDeskChannelParam(ch, paramIdx, value)
    }

    override fun setDeskMasterParam(paramIdx: Int, value: Float) {
        nativeSetDeskMasterParam(paramIdx, value)
    }

    override fun addCable(cable: PatchCable) {
        nativeAddCable(cable.fromModule, cable.fromPort, cable.toModule, cable.toPort, cable.id)
        nativeCommit()
    }

    override fun removeCable(cableId: Int) {
        nativeRemoveCable(cableId)
        nativeCommit()
    }

    override fun readTelemetry(out: TelemetryFrame) {
        nativeReadTelemetry(rawTelemetry)
        out.masterPeakL = rawTelemetry[0]
        out.masterPeakR = rawTelemetry[1]
        out.cpuLoadPct = rawTelemetry[2]
        val mCount = rawTelemetry[3].roundToInt().coerceIn(0, 128)
        for (i in 0 until 64) out.scope[i] = rawTelemetry[4 + i]
        for (i in 0 until 64) out.crtA[i] = rawTelemetry[68 + i]
        for (i in 0 until 64) out.crtB[i] = rawTelemetry[132 + i]
        for (i in 0 until 6) out.busPeak[i] = rawTelemetry[196 + i]
        for (i in 0 until 16) out.deskPeak[i] = rawTelemetry[202 + i]
        out.deskMasterPeakL = rawTelemetry[218]
        out.deskMasterPeakR = rawTelemetry[219]

        out.beginFrame()
        out.takeStatus = rawTelemetry[220 + 37 * mCount].toInt()
        out.midiBar = rawTelemetry[221 + 37 * mCount].toInt()
        var off = 220
        for (m in 0 until mCount) {
            val id = rawTelemetry[off].roundToInt()
            if (id > 0) {
                out.register(id, m)
                for (p in 0 until 16) out.inPeaks[m][p] = rawTelemetry[off + 1 + p]
                for (p in 0 until 16) out.outPeaks[m][p] = rawTelemetry[off + 17 + p]
                for (a in 0 until 4) out.aux[m][a] = rawTelemetry[off + 33 + a]
            }
            off += 37
        }
    }

    private external fun nativeStart(): Boolean
    private external fun nativeStop()
    private external fun nativeStartMic(): Boolean
    private external fun nativeStopMic()
    private external fun nativeSetMasterMute(muted: Boolean)
    private external fun nativeTriggerJackClick(plugIn: Boolean)
    private external fun nativeClearPatch()
    private external fun nativeAddModule(typeOrd: Int, reqId: Int): Int
    private external fun nativeSetParam(modId: Int, paramIdx: Int, value: Float)
    private external fun nativeSetCvAtten(modId: Int, paramIdx: Int, value: Float)
    private external fun nativeSetDeskChannelParam(ch: Int, paramIdx: Int, value: Float)
    private external fun nativeSetDeskMasterParam(paramIdx: Int, value: Float)
    private external fun nativeAddCable(fm: Int, fp: Int, tm: Int, tp: Int, reqId: Int): Int
    private external fun nativeRemoveCable(cableId: Int)
    private external fun nativeCommit()
    private external fun nativeSetRecordDir(dir: String)
    private external fun nativeReadDiagnostics(out4: IntArray)
    private external fun nativeReadTelemetry(outArr: FloatArray)

    companion object {
        init {
            System.loadLibrary("patchcart_jni")
        }
    }
}
