package org.patchcart.core

import org.cartridgeui.CartSurface
import org.cartridgeui.Px
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.sin

/**
 * Optional deterministic pixel-crisp PNG screenshot exporter for `README.md`.
 * No-op during normal test runs; activates when `-Dpatchcart.screenshots.dir=<path>` is passed.
 */
class ScreenshotCaptureTest {

    private class PngSurface : CartSurface {
        var lastImg: BufferedImage? = null
        override fun blitPixels(argb: IntArray, width: Int, height: Int, left: Float, top: Float, scale: Int) {
            val s = scale.coerceAtLeast(1)
            val outW = width * s
            val outH = height * s
            val img = BufferedImage(outW, outH, BufferedImage.TYPE_INT_ARGB)
            val dst = IntArray(outW * outH)
            for (y in 0 until height) {
                val srcRow = y * width
                for (sy in 0 until s) {
                    val dstRow = (y * s + sy) * outW
                    for (x in 0 until width) {
                        val pxVal = argb[srcRow + x] or (0xFF shl 24)
                        val dx = dstRow + x * s
                        for (sx in 0 until s) dst[dx + sx] = pxVal
                    }
                }
            }
            img.setRGB(0, 0, outW, outH, dst, 0, outW)
            lastImg = img
        }
    }

    @Test
    fun exportReadmeScreenshotsIfRequested() {
        val dirPath = System.getProperty("patchcart.screenshots.dir") ?: System.getenv("PATCHCART_SCREENSHOTS_DIR") ?: return
        val outDir = File(dirPath).apply { mkdirs() }
        val surf = PngSurface()
        val px = Px(surf)

        fun renderTo(session: RackSession, fileName: String, displayIndex: Int = 0, w: Int = 1280, h: Int = 720, zoomOut: Int = 0, nowMs: Long = 1200L) {
            val painter = RackPainter(session)
            px.begin(w, h, zoomOutSteps = zoomOut, full = true, nowMs = nowMs)
            painter.draw(px, displayIndex = displayIndex, nowMs = nowMs, batteryPct = 96)
            px.end()
            val img = surf.lastImg ?: error("No pixels blitted for $fileName")
            ImageIO.write(img, "png", File(outDir, fileName))
        }

        run {
            val bloom = RackSession(NullDspBridge, MemoryPatchStorage, PatchDocument.takeBloomPatch())
            File(outDir, "take-bloom.patchcart.json").writeText(bloom.toJson())
            renderTo(bloom, "take-bloom.png", w=1280, h=1000, zoomOut=1)
            val controller = RackSession(NullDspBridge, MemoryPatchStorage, PatchDocument.sixSendsPatch())
            File(outDir, "six-sends.patchcart.json").writeText(controller.toJson())
            renderTo(controller, "six-sends.png", w=1280, h=1000, zoomOut=1)
            val live = RackSession(NullDspBridge, MemoryPatchStorage, PatchDocument.rackPilotPatch())
            File(outDir, "rack-pilot.patchcart.json").writeText(live.toJson())
            renderTo(live,"pilot.png",w=1280,h=1000,zoomOut=1)
            live.viewports[0].mode = ViewportMode.PERFORM
            live.sceneAction(0,0)
            live.sceneAction(2,1)
            renderTo(live,"scenes.png",w=960,h=720)
            live.openMenu(MenuKind.INFO, 1000L)
            live.executeMenuItem(14,1001L)
            live.diagnostics.wavTakes = listOf("patchcart_take_001.wav")
            live.takeTitle = "PILOT JAM"
            live.takeInfo[1] = 24f
            for (i in 0..79) live.takeInfo[2+i] = kotlin.math.abs(sin(i*0.54)).toFloat() * (1f-(i%12)/15f)
            renderTo(live,"takes.png",w=960,h=720)
        }

        // 1. STUDIO DESK JAM Rack + Bolted-on CV Expander Wing on ACID·3 + Live Modulation Rim Dot!
        run {
            val session = RackSession(NullDspBridge, MemoryPatchStorage)
            val idx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == "STUDIO DESK JAM" }
            session.loadFactoryPreset(idx, 10L)
            val acid = session.doc.modules.first { it.kind == ModuleKind.VOX_ACID }
            val func = session.doc.modules.first { it.kind == ModuleKind.ENV_FUNC4 }
            val dyn  = session.doc.modules.first { it.kind == ModuleKind.FX_DYN2 }
            session.toggleExpandCvModule(acid.id, 20L)
            // Patch FUNC·4 OUT 1 -> ACID·3 CUT CV Expander jack, and FUNC·4 INV -> ACID·3 RES CV!
            session.doc.cables += PatchCable(session.doc.nextCableId++, func.id, 0, acid.id, CvExpanderRegistry.CV_PORT_BASE + 1, 2)
            session.doc.cables += PatchCable(session.doc.nextCableId++, func.id, 5, acid.id, CvExpanderRegistry.CV_PORT_BASE + 2, 6)
            session.updateCvAtten(acid.id, 2, 0.18f, 22L) // inverted resonance sweep!
            // Populate lively telemetry for glowing jacks, GR meter & scope
            session.telemetry.cpuLoadPct = 7f
            session.telemetry.masterPeakL = 0.72f
            session.telemetry.masterPeakR = 0.68f
            session.telemetry.outPeaks[func.id][0] = 3.8f
            session.telemetry.outPeaks[func.id][5] = -2.6f
            session.telemetry.aux[func.id][0] = 7.4f
            session.telemetry.aux[func.id][1] = 4.2f
            session.telemetry.aux[dyn.id][0] = 0.45f
            for (i in 0 until 64) session.telemetry.scope[i] = (sin(i * 0.25) * 0.65 + sin(i * 0.72) * 0.25).toFloat()
            session.viewports[0].focusTargetId = TargetId.pack(TargetId.KIND_JACK_IN, acid.id, CvExpanderRegistry.CV_PORT_BASE + 1)
            session.setStatus("ACID·3 CUT CV ← FUNC·4 OUT 1 [+3.8V]", 1200L, "ACID·3 CUT CV ← FUNC·4 OUT 1 · Expander CV (+75%) [+3.8V]")
            renderTo(session, "01-rack-cv-expander.png", w = 1440, h = 810, zoomOut = 1)
        }

        // 2. Dedicated 16-Channel Mixing Desk (DESK) with Auto-Labeled Strips, Live VU Meters & Master Bus!
        run {
            val session = RackSession(NullDspBridge, MemoryPatchStorage)
            val idx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == "STUDIO DESK JAM" }
            session.loadFactoryPreset(idx, 10L)
            session.toggleDeskMode(0, 20L)
            session.telemetry.cpuLoadPct = 7f
            session.telemetry.deskPeak[0] = 0.78f
            session.telemetry.deskPeak[1] = 0.64f
            session.telemetry.deskPeak[2] = 0.86f
            session.telemetry.deskPeak[3] = 0.52f
            session.telemetry.deskMasterPeakL = 0.76f
            session.telemetry.deskMasterPeakR = 0.72f
            session.telemetry.masterPeakL = 0.76f
            session.telemetry.masterPeakR = 0.72f
            session.setStatus("MIXING DESK (8CH) · DSK·4 AUTO-LABELED STRIPS · +4 EXPANDS TO 16CH", 1200L)
            renderTo(session, "02-mixing-desk.png", w = 1280, h = 720, zoomOut = 0)
        }

        // 3. HARMONIC VOCODER LAB (HARM·8 8 Drawbars + VOC·8 Live 8-Band Spectrum + FLNG·1 + MSEG·1 Bounce!)
        run {
            val session = RackSession(NullDspBridge, MemoryPatchStorage)
            val idx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == "HARMONIC VOCODER LAB" }
            session.loadFactoryPreset(idx, 10L)
            val voc = session.doc.modules.first { it.kind == ModuleKind.FX_VOC8 }
            val mseg = session.doc.modules.first { it.kind == ModuleKind.ENV_MSEG1 }
            // Pack lively 8-band vocoder spectrum into aux[0] / aux[1] nibbles!
            session.telemetry.aux[voc.id][0] = ((12) or (14 shl 4) or (9 shl 8) or (11 shl 12)).toFloat()
            session.telemetry.aux[voc.id][1] = ((13) or (8 shl 4) or (6 shl 8) or (10 shl 12)).toFloat()
            session.telemetry.aux[mseg.id][1] = 0.68f
            session.telemetry.cpuLoadPct = 8f
            session.telemetry.masterPeakL = 0.70f
            session.telemetry.masterPeakR = 0.74f
            for (i in 0 until 64) session.telemetry.scope[i] = (sin(i * 0.19) * 0.5 + sin(i * 0.57) * 0.35).toFloat()
            renderTo(session, "03-harmonic-vocoder.png", w = 1440, h = 810, zoomOut = 1)
        }

        // 4. Annotated Blueprint Module Guide (RAIN·8 CONTROLS tab with live gold callout leader lines!)
        run {
            val session = RackSession(NullDspBridge, MemoryPatchStorage)
            val idx = PatchDocument.FACTORY_PRESETS.indexOfFirst { it.first == "SHIMMER RAIN LAB" }
            session.loadFactoryPreset(idx, 10L)
            session.openModuleGuide(ModuleKind.FX_RAIN8, MenuKind.NONE, 20L)
            session.guideTab = 1 // CONTROLS tab with gold orthogonal leader lines!
            session.menuCursor = 2 // Highlight PTCH SHFT
            renderTo(session, "04-blueprint-guide.png", w = 1280, h = 720, zoomOut = 0)
        }
    }
}
