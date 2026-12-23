package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.Px
import kotlin.math.roundToInt
import kotlin.math.pow

internal data class LivePanel(val inputs: List<String>, val outputs: List<String>, val controls: List<String>)

internal val livePanels = mapOf(
    ModuleKind.MIDI_IN to LivePanel(emptyList(), listOf("V/O", "GATE", "VEL", "BEND", "CCA", "CCB", "PRES"), listOf("CHAN", "CCA", "CCB", "BEND")),
    ModuleKind.MIDI_SYNC to LivePanel(listOf("RUN", "RST"), listOf("CLK", "RUN", "RST", "RAW"), listOf("RATE", "DIV", "SEND", "RUN")),
    ModuleKind.MIDI_SEND to LivePanel(listOf("PIT", "GATE", "VEL", "A", "B", "C", "D"), emptyList(), listOf("CHAN", "CCA", "CCB", "CCC", "CCD", "RATE")),
    ModuleKind.FX_SAMPLE to LivePanel(listOf("TRIG", "PITCH", "POS", "END"), listOf("LEFT", "RIGHT", "EOC"), listOf("START", "END", "TUNE", "LOOP", "REV", "SLICE")),
    ModuleKind.MOD_MOVE to LivePanel(listOf("A", "B", "C", "D", "REC", "RST"), listOf("A", "B", "C", "D"), listOf("REC", "TIME", "SPEED", "REV", "A", "B", "C", "D")),
    ModuleKind.FX_GRAIN to LivePanel(listOf("PITCH", "POS", "SIZE"), listOf("LEFT", "RIGHT"), listOf("POS", "SIZE", "RATE", "SPRAY", "TUNE", "WIDTH")),
    ModuleKind.CV_SCENE to LivePanel(listOf("NEXT", "RST", "SEL", "TRIG"), listOf("INDEX", "STEP"), listOf("SLOT", "GO")),
    ModuleKind.FX_IR to LivePanel(listOf("IN", "MIX"), listOf("OUT"), listOf("MIX", "LENGTH", "GAIN")),
    ModuleKind.CV_CALC to LivePanel(listOf("A", "B", "C", "D"), listOf("OUT", "INV"), listOf("AB", "CD", "JOIN", "GAIN", "BIAS")),
)

internal const val LOAD_WAV = 40
internal fun liveButton(kind: ModuleKind, i: Int): Boolean = when (kind) {
    ModuleKind.MIDI_SYNC -> i == 2 || i == 3
    ModuleKind.FX_SAMPLE, ModuleKind.MOD_MOVE -> if (kind == ModuleKind.MOD_MOVE) i == 0 || i == 3 else i == 3 || i == 4
    ModuleKind.CV_SCENE -> i == 1
    else -> false
}

internal fun liveValue(kind: ModuleKind, i: Int, v: Float): String {
    val key = livePanels[kind]?.controls?.getOrNull(i)
    return when {
        key == "CHAN" -> "CH ${1+(v*15).roundToInt()}"
        key?.startsWith("CC") == true && kind == ModuleKind.MIDI_SEND && (127*v).roundToInt() >= 120 -> "OFF"
        key?.startsWith("CC") == true -> "CC ${(127*v).roundToInt()}"
        key == "BEND" -> "${(24*v).roundToInt()} ST"
        key in listOf("REC","REV","GO","SEND","LOOP","RUN") -> if (v>=0.5f) "ON" else "OFF"
        key == "SLICE" -> if (v < 1f/32f) "ALL" else "${(v*16).roundToInt()} / 16"
        key == "TUNE" -> "${(v*48-24).roundToInt()} ST"
        key == "SLOT" -> "S${1+(7*v).roundToInt()}"
        key == "TIME" -> "${1+(15*v).roundToInt()} S"
        key == "LENGTH" -> "${1+(511*v).roundToInt()} TAPS"
        key == "DIV" -> "/"+listOf(1,3,6,12,24,96)[(5*v).roundToInt().coerceIn(0,5)]
        key == "RATE" && kind == ModuleKind.MIDI_SEND -> "${(5+95*v).roundToInt()} HZ"
        key == "RATE" && kind == ModuleKind.FX_GRAIN -> "${(4+76*v).roundToInt()} HZ"
        key == "SIZE" && kind == ModuleKind.FX_GRAIN -> "${(10+240*v).roundToInt()} MS"
        key == "SPEED" -> "${(2.0.pow(4.0*v-2.0)*100).roundToInt()}%"
        key == "BIAS" -> "${(v*100-50).roundToInt()/10f} V"
        key == "GAIN" -> "${(200*v).roundToInt()}%"
        kind == ModuleKind.MIDI_SYNC -> "${(40+160*v).roundToInt()} BPM"
        kind == ModuleKind.CV_CALC && i<3 -> listOf("ADD","SUB","MUL","DIV","MIN","MAX","DIFF")[(v*6).roundToInt().coerceIn(0,6)]
        else -> "${(v*100).roundToInt()}%"
    }
}

internal fun drawLivePanel(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, now: Long) {
    val panel = livePanels[m.kind] ?: return
    val color = m.kind.accentColor()
    for ((i,key) in panel.controls.withIndex()) {
        val n = if (panel.controls.size <= 4) panel.controls.size else 4
        val cx = x + (i%n*2+1)*w/(2*n)
        val cy = y + 36 + (i/n)*43
        if (liveButton(m.kind, i)) {
            rp.drawBtn(px, vp, m.id, i, cx-19, cy-9, 38, 20, key, m.params[i]>=.5f, color)
        } else {
            val label = if (key.startsWith("CC")) {
                val value = liveValue(m.kind, i, m.params[i]).removePrefix("CC ")
                "${key.last()} $value"
            } else key
            rp.drawDial(px, vp, m.id, i, label, cx, cy, 11, color, now)
        }
    }
    if (m.kind == ModuleKind.FX_SAMPLE || m.kind == ModuleKind.FX_GRAIN || m.kind == ModuleKind.FX_IR) {
        val ir = m.kind == ModuleKind.FX_IR
        val loaded = if (ir) rp.session.irLoaded else rp.session.sampleLoaded
        val label = if (ir) "LOAD IR" else "LOAD WAV"
        rp.drawBtn(px, vp, m.id, LOAD_WAV, x+w-81, y+70, 72, 20, label, loaded, color)
    }
    val index = if (TargetId.modId(vp.focusTargetId) == m.id && TargetId.kind(vp.focusTargetId) == TargetId.KIND_DIAL)
        TargetId.subIdx(vp.focusTargetId).coerceIn(0,panel.controls.lastIndex) else 0
    px.frame(x+7,y+107,w-14,22,Cart.INK,Cart.SLATE)
    val caption = panel.controls[index]
    val value = liveValue(m.kind,index,m.params[index])
    val text = if (caption == "CHAN") "MIDI  $value  ·  ${rp.session.midiLabel}" else "$caption  $value"
    px.textCenter(text.take(26), x+w/2, y+114, color)
    for (out in listOf(false,true)) {
        val labels = if (out) panel.outputs else panel.inputs
        for ((i,label) in labels.withIndex()) {
            rp.drawJack(px,vp,m.id,i,out,label,x+(i*2+1)*w/(labels.size*2),y+if (out) 190 else 149,if (out) color else Cart.FOG)
        }
    }
}
