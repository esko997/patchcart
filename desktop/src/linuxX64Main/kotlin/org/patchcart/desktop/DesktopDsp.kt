@file:OptIn(ExperimentalForeignApi::class)

package org.patchcart.desktop

import kotlinx.cinterop.*
import org.patchcart.core.AudioDiagnostics
import org.patchcart.core.DspBridge
import org.patchcart.core.PatchCable
import org.patchcart.core.PatchDocument
import org.patchcart.core.TelemetryFrame
import pcnative.*
import kotlin.math.roundToInt

/**
 * Kotlin/Native Linux desktop [DspBridge] calling libpatchcart_dsp + SDL3 audio via `pcnative` cinterop.
 */
class DesktopDsp(private val recordDirPath: String) : DspBridge {
    private val rawTelemetry = FloatArray(222 + 128 * 37)
    private val rawDiag = IntArray(4)

    override fun liveEvent(scene: Boolean): Int = pc_live_event(if (scene) 1 else 0)
    override fun loadSample(path: String, impulse: Boolean): Boolean = pc_load_sample(path, if (impulse) 1 else 0) != 0
    override fun takeCommand(name: String, op: Int, first: Int, last: Int) = pc_take_command(name,op,first,last)
    override fun takeInfo(data: FloatArray) = data.usePinned { pc_take_info(it.addressOf(0)) }

    fun initAndStart(): Boolean {
        pc_init(recordDirPath)
        return pc_start_audio() != 0
    }

    fun shutdown() {
        pc_shutdown()
    }

    fun renderSmokeRms(frames: Int): Float = pc_render_smoke_rms(frames)

    override fun setMicEnabled(enabled: Boolean) {
        pc_set_mic_enabled(if (enabled) 1 else 0)
    }

    override fun setMasterMute(muted: Boolean) {
        pc_set_master_mute(if (muted) 1 else 0)
    }

    override fun triggerJackClick(plugIn: Boolean) {
        pc_trigger_jack_click(if (plugIn) 1 else 0)
    }

    override fun syncFullPatch(doc: PatchDocument) {
        pc_clear_patch()
        for (m in doc.modules) {
            pc_add_module(m.kind.nativeId, m.id)
            for (i in m.params.indices) {
                pc_set_param(m.id, i, m.params[i])
            }
            for ((pIdx, att) in m.cvAtten) {
                pc_set_cv_atten(m.id, pIdx, att)
            }
        }
        for (c in doc.cables) {
            pc_add_cable(c.fromModule, c.fromPort, c.toModule, c.toPort, c.id)
        }
        // Sync 16-channel Mixing Desk + Master Strip state
        for (ch in 0 until doc.desk.channels.size.coerceAtMost(16)) {
            val strip = doc.desk.channels[ch]
            for (p in 0..10) pc_set_desk_channel_param(ch, p, strip.paramValue(p))
        }
        for (p in 0..4) pc_set_desk_master_param(p, doc.desk.masterParamValue(p))
        pc_commit()
    }

    override fun setParam(modId: Int, paramIndex: Int, value: Float) {
        pc_set_param(modId, paramIndex, value)
    }

    override fun setCvAtten(modId: Int, paramIndex: Int, value: Float) {
        pc_set_cv_atten(modId, paramIndex, value)
    }

    override fun setDeskChannelParam(ch: Int, paramIdx: Int, value: Float) {
        pc_set_desk_channel_param(ch, paramIdx, value)
    }

    override fun setDeskMasterParam(paramIdx: Int, value: Float) {
        pc_set_desk_master_param(paramIdx, value)
    }

    override fun addCable(cable: PatchCable) {
        pc_add_cable(cable.fromModule, cable.fromPort, cable.toModule, cable.toPort, cable.id)
        pc_commit()
    }

    override fun removeCable(cableId: Int) {
        pc_remove_cable(cableId)
        pc_commit()
    }

    override fun readTelemetry(out: TelemetryFrame) {
        rawTelemetry.usePinned { pinned ->
            pc_read_telemetry(pinned.addressOf(0), rawTelemetry.size)
        }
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

    override fun readDiagnostics(out: AudioDiagnostics) {
        rawDiag.usePinned { pinned ->
            pc_read_diagnostics(pinned.addressOf(0))
        }
        out.sampleRate = rawDiag[0]
        out.framesPerBurst = rawDiag[1]
        out.exclusive = rawDiag[2] != 0
        out.xRunCount = rawDiag[3]
        out.recordDir = recordDirPath
        out.wavTakes = memScoped {
            var buf = allocArray<ByteVar>(4096)
            var n = pc_list_wav_takes(recordDirPath, buf, 4096)
            if (n < 0) {
                buf = allocArray<ByteVar>(-n)
                n = pc_list_wav_takes(recordDirPath, buf, -n)
            }
            if (n <= 0) emptyList()
            else buf.toKString().lines().filter { it.isNotBlank() }.sortedDescending()
        }
    }
}
