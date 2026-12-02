package org.patchcart.android

import org.patchcart.core.DspBridge
import org.patchcart.core.PatchCable
import org.patchcart.core.PatchDocument
import org.patchcart.core.TelemetryFrame
import kotlin.math.roundToInt

class NativeDsp : DspBridge {
    private val rawTelemetry = FloatArray(74 + 128 * 37)

    fun startAudio(): Boolean = nativeStart()
    fun stopAudio() = nativeStop()
    fun setRecordingDir(path: String) = nativeSetRecordDir(path)

    override fun syncFullPatch(doc: PatchDocument) {
        nativeClearPatch()
        for (m in doc.modules) {
            nativeAddModule(m.kind.nativeId, m.id)
            for (i in m.params.indices) {
                nativeSetParam(m.id, i, m.params[i])
            }
        }
        for (c in doc.cables) {
            nativeAddCable(c.fromModule, c.fromPort, c.toModule, c.toPort, c.id)
        }
        nativeCommit()
    }

    override fun setParam(modId: Int, paramIndex: Int, value: Float) {
        nativeSetParam(modId, paramIndex, value)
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
        for (i in 0 until 6) out.busPeak[i] = rawTelemetry[68 + i]

        var off = 74
        for (m in 0 until mCount) {
            val id = rawTelemetry[off].roundToInt()
            if (id in out.inPeaks.indices) {
                for (p in 0 until 16) out.inPeaks[id][p] = rawTelemetry[off + 1 + p]
                for (p in 0 until 16) out.outPeaks[id][p] = rawTelemetry[off + 17 + p]
                for (a in 0 until 4) out.aux[id][a] = rawTelemetry[off + 33 + a]
            }
            off += 37
        }
    }

    private external fun nativeStart(): Boolean
    private external fun nativeStop()
    private external fun nativeClearPatch()
    private external fun nativeAddModule(typeOrd: Int, reqId: Int): Int
    private external fun nativeSetParam(modId: Int, paramIdx: Int, value: Float)
    private external fun nativeAddCable(fm: Int, fp: Int, tm: Int, tp: Int, reqId: Int): Int
    private external fun nativeRemoveCable(cableId: Int)
    private external fun nativeCommit()
    private external fun nativeSetRecordDir(dir: String)
    private external fun nativeReadTelemetry(outArr: FloatArray)

    companion object {
        init {
            System.loadLibrary("patchcart_jni")
        }
    }
}
