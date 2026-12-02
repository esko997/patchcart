package org.patchcart.core

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.patchcart.cartridge.HitMap
import kotlin.math.roundToInt

enum class CableVisibility { FULL, DIM, HIDE }
enum class ViewportMode { RACK, OVERVIEW }

/**
 * Target ID bit-packing so HitMap handles dials, buttons, seq steps, and jacks with zero allocations:
 * - kind bits [28..30]: 1=DIAL, 2=BUTTON, 3=JACK_IN, 4=JACK_OUT, 5=SEQ_STEP, 6=TAB
 * - modId bits [12..27]
 * - subIdx bits [0..11]
 */
object TargetId {
    const val KIND_DIAL = 1
    const val KIND_BTN = 2
    const val KIND_JACK_IN = 3
    const val KIND_JACK_OUT = 4
    const val KIND_SEQ_STEP = 5
    const val KIND_TAB = 6

    fun pack(kind: Int, modId: Int, subIdx: Int): Int =
        ((kind and 0x7) shl 28) or ((modId and 0xFFFF) shl 12) or (subIdx and 0xFFF)

    fun kind(id: Int): Int = (id ushr 28) and 0x7
    fun modId(id: Int): Int = (id ushr 12) and 0xFFFF
    fun subIdx(id: Int): Int = id and 0xFFF
    fun isJack(id: Int): Boolean {
        val k = kind(id)
        return k == KIND_JACK_IN || k == KIND_JACK_OUT
    }
}

/**
 * Decoupled display viewport looking into any [RackCase] at integer [zoomOutSteps] and pixel-snapped scroll.
 */
class RackViewport(
    val displayIndex: Int,
    var caseIndex: Int = displayIndex,
    var mode: ViewportMode = ViewportMode.RACK,
) {
    var scrollX: Int = 0
    var scrollY: Int = 0
    var zoomOutSteps: Int = 0
    var focusTargetId: Int = -1
    var pendingJackId: Int = -1
    val hits = HitMap()

    // Cached jack coordinates for current frame (for cable rendering & magnetic touch snapping)
    val jackX = HashMap<Int, Int>(64)
    val jackY = HashMap<Int, Int>(64)
    val jackColor = HashMap<Int, Int>(64)
}

/**
 * Owns the live [PatchDocument], viewports for 1..2 displays, DSP synchronization, and both
 * touch and spatial snap-cursor controller interactions.
 */
class RackSession(
    val dsp: DspBridge,
    var doc: PatchDocument = PatchDocument.defaultFenixPatch(),
) {
    val viewports = arrayOf(
        RackViewport(displayIndex = 0, caseIndex = 0),
        RackViewport(displayIndex = 1, caseIndex = 1),
    )
    var activeDisplay: Int = 0
    var dualDisplayActive: Boolean = false
    var fullJuice: Boolean = true
    var cableVisibility: CableVisibility = CableVisibility.FULL
    var heldAdjust: Boolean = false

    var statusMessage: String = "PATCH READY"
        private set
    var statusTimeMs: Long = 0L
        private set

    val telemetry = TelemetryFrame()
    private val paramFlashMs = HashMap<Int, Long>(64)

    // Active touch drag state
    var dragDisplay: Int = -1
    var dragDialTarget: Int = -1
    var dragStartY: Float = 0f
    var dragStartVal: Float = 0f
    var dragCableFromTarget: Int = -1
    var dragCableStartX: Int = 0
    var dragCableStartY: Int = 0
    var dragPointerX: Int = 0
    var dragPointerY: Int = 0
    var dragPanActive: Boolean = false
    var dragPanStartX: Int = 0
    var dragPanStartScroll: Int = 0

    init {
        dsp.syncFullPatch(doc)
    }

    fun setStatus(msg: String, nowMs: Long) {
        statusMessage = msg.uppercase()
        statusTimeMs = nowMs
    }

    fun markFlash(modId: Int, paramIdx: Int, nowMs: Long) {
        paramFlashMs[(modId shl 8) or paramIdx] = nowMs
    }

    fun flashAmount(modId: Int, paramIdx: Int, nowMs: Long): Float {
        val t = paramFlashMs[(modId shl 8) or paramIdx] ?: return 0f
        return (1f - (nowMs - t) / 280f).coerceIn(0f, 1f)
    }

    fun activeViewport(): RackViewport = viewports[activeDisplay.coerceIn(0, 1)]

    fun refreshTelemetry() {
        dsp.readTelemetry(telemetry)
    }

    fun cycleCables(nowMs: Long) {
        cableVisibility = when (cableVisibility) {
            CableVisibility.FULL -> CableVisibility.DIM
            CableVisibility.DIM -> CableVisibility.HIDE
            CableVisibility.HIDE -> CableVisibility.FULL
        }
        setStatus("CABLES: ${cableVisibility.name}", nowMs)
    }

    fun cycleZoom(displayIndex: Int, nowMs: Long) {
        val vp = viewports[displayIndex.coerceIn(0, 1)]
        vp.zoomOutSteps = (vp.zoomOutSteps + 1) % 3
        vp.scrollX = 0
        setStatus("ZOOM STEP -${vp.zoomOutSteps}", nowMs)
    }

    fun switchDisplayOrCase(nowMs: Long) {
        if (dualDisplayActive) {
            activeDisplay = 1 - activeDisplay
            val vp = activeViewport()
            if (vp.focusTargetId < 0) vp.focusTargetId = vp.hits.firstId()
            setStatus("FOCUS: DISPLAY ${activeDisplay + 1}", nowMs)
        } else {
            val vp = viewports[0]
            vp.caseIndex = (vp.caseIndex + 1) % doc.cases.size.coerceAtLeast(1)
            vp.scrollX = 0
            vp.focusTargetId = -1
            vp.pendingJackId = -1
            val name = doc.cases.getOrNull(vp.caseIndex)?.name ?: "CASE"
            setStatus("VIEW: $name", nowMs)
        }
    }

    fun toggleOverviewOnSecondary(nowMs: Long) {
        val vp = viewports[1]
        vp.mode = if (vp.mode == ViewportMode.RACK) ViewportMode.OVERVIEW else ViewportMode.RACK
        setStatus("BOTTOM: ${vp.mode.name}", nowMs)
    }

    fun resetPatch(nowMs: Long) {
        doc = PatchDocument.defaultFenixPatch()
        for (vp in viewports) {
            vp.pendingJackId = -1
            vp.focusTargetId = -1
            vp.scrollX = 0
        }
        dsp.syncFullPatch(doc)
        setStatus("PATCH RESET", nowMs)
    }

    // ---- Controller Spatial Snap Input -------------------------------------

    fun onDpad(dx: Int, dy: Int, fine: Boolean, nowMs: Long) {
        val vp = activeViewport()
        if (heldAdjust && vp.focusTargetId > 0) {
            val kind = TargetId.kind(vp.focusTargetId)
            val modId = TargetId.modId(vp.focusTargetId)
            val sub = TargetId.subIdx(vp.focusTargetId)
            val delta = dx - dy
            if (kind == TargetId.KIND_DIAL) {
                val step = if (fine) 0.01f else 0.04f
                val nv = (doc.param(modId, sub) + delta * step).coerceIn(0f, 1f)
                updateParam(modId, sub, nv, nowMs)
            } else if (kind == TargetId.KIND_SEQ_STEP) {
                val nv = (doc.param(modId, 2 + sub) + delta).coerceIn(-12f, 24f)
                updateParam(modId, 2 + sub, nv, nowMs)
                setStatus("STEP ${sub + 1}: ${if (nv >= 0) "+" else ""}${nv.roundToInt()} ST", nowMs)
            }
            return
        }
        val next = vp.hits.moveSpatial(vp.focusTargetId, dx, dy)
        if (next > 0) {
            vp.focusTargetId = next
            describeTarget(next, nowMs)
        }
    }

    fun onButtonADown(nowMs: Long) {
        val vp = activeViewport()
        val id = vp.focusTargetId
        if (id <= 0) {
            vp.focusTargetId = vp.hits.firstId()
            return
        }
        val kind = TargetId.kind(id)
        val modId = TargetId.modId(id)
        val sub = TargetId.subIdx(id)
        when (kind) {
            TargetId.KIND_DIAL, TargetId.KIND_SEQ_STEP -> heldAdjust = true
            TargetId.KIND_BTN -> invokeButton(modId, sub, nowMs)
            TargetId.KIND_JACK_IN, TargetId.KIND_JACK_OUT -> handleJackAction(vp, id, nowMs)
        }
    }

    fun onButtonAUp() {
        heldAdjust = false
    }

    fun onButtonB(nowMs: Long) {
        val vp = activeViewport()
        if (vp.pendingJackId > 0) {
            vp.pendingJackId = -1
            setStatus("PATCH CANCELLED", nowMs)
            return
        }
        val id = vp.focusTargetId
        if (id > 0 && TargetId.isJack(id)) {
            unplugJack(TargetId.modId(id), TargetId.subIdx(id), TargetId.kind(id) == TargetId.KIND_JACK_OUT, nowMs)
        } else if (id > 0 && TargetId.kind(id) == TargetId.KIND_SEQ_STEP) {
            val modId = TargetId.modId(id)
            val step = TargetId.subIdx(id)
            val nextGate = if (doc.param(modId, 10 + step) >= 0.5f) 0f else 1f
            updateParam(modId, 10 + step, nextGate, nowMs)
            setStatus("STEP ${step + 1} GATE ${if (nextGate > 0.5f) "ON" else "OFF"}", nowMs)
        }
    }

    // ---- Touch Input -------------------------------------------------------

    fun onTouchDown(displayIndex: Int, lx: Int, ly: Int, physY: Float, nowMs: Long) {
        activeDisplay = displayIndex.coerceIn(0, 1)
        val vp = viewports[activeDisplay]
        dragDisplay = activeDisplay
        dragPointerX = lx
        dragPointerY = ly

        // Overview mode click jumps primary display camera!
        if (vp.mode == ViewportMode.OVERVIEW) {
            viewports[0].scrollX = ((lx - 80) * 2).coerceAtLeast(0)
            setStatus("JUMPED TOP VIEWPORT", nowMs)
            return
        }

        val hit = vp.hits.at(lx, ly)
        if (hit <= 0) {
            vp.pendingJackId = -1
            dragPanActive = true
            dragPanStartX = lx
            dragPanStartScroll = vp.scrollX
            return
        }

        val kind = TargetId.kind(hit)
        val modId = TargetId.modId(hit)
        val sub = TargetId.subIdx(hit)

        if (kind == TargetId.KIND_TAB) {
            vp.caseIndex = sub.coerceIn(0, doc.cases.lastIndex)
            vp.scrollX = 0
            vp.focusTargetId = -1
            vp.pendingJackId = -1
            setStatus("VIEW: ${doc.cases[vp.caseIndex].name}", nowMs)
            return
        }

        vp.focusTargetId = hit
        when (kind) {
            TargetId.KIND_DIAL -> {
                heldAdjust = true
                dragDialTarget = hit
                dragStartY = physY
                dragStartVal = doc.param(modId, sub)
            }
            TargetId.KIND_BTN -> invokeButton(modId, sub, nowMs)
            TargetId.KIND_SEQ_STEP -> {
                // Bottom 12px toggles gate; upper bar sets pitch semitone!
                val cy = vp.hits.cyOf(hit)
                if (ly > cy + 20) {
                    val ng = if (doc.param(modId, 10 + sub) >= 0.5f) 0f else 1f
                    updateParam(modId, 10 + sub, ng, nowMs)
                    setStatus("STEP ${sub + 1} GATE ${if (ng > 0.5f) "ON" else "OFF"}", nowMs)
                } else {
                    val norm = (1f - (ly - (cy - 26)).toFloat() / 46f).coerceIn(0f, 1f)
                    val semi = (norm * 12f).roundToInt().toFloat()
                    updateParam(modId, 2 + sub, semi, nowMs)
                    setStatus("STEP ${sub + 1}: +${semi.roundToInt()} ST", nowMs)
                }
            }
            TargetId.KIND_JACK_IN, TargetId.KIND_JACK_OUT -> {
                if (vp.pendingJackId > 0) {
                    handleJackAction(vp, hit, nowMs)
                } else {
                    dragCableFromTarget = hit
                    dragCableStartX = lx
                    dragCableStartY = ly
                }
            }
        }
    }

    fun onTouchMove(displayIndex: Int, lx: Int, ly: Int, physY: Float, nowMs: Long) {
        if (displayIndex != dragDisplay) return
        dragPointerX = lx
        dragPointerY = ly
        if (dragDialTarget > 0) {
            val modId = TargetId.modId(dragDialTarget)
            val sub = TargetId.subIdx(dragDialTarget)
            val dy = dragStartY - physY
            val nv = (dragStartVal + dy * 0.0032f).coerceIn(0f, 1f)
            updateParam(modId, sub, nv, nowMs)
        } else if (dragPanActive) {
            val vp = viewports[displayIndex]
            vp.scrollX = (dragPanStartScroll - (lx - dragPanStartX)).coerceAtLeast(0)
        }
    }

    fun onTouchUp(displayIndex: Int, lx: Int, ly: Int, nowMs: Long) {
        if (displayIndex != dragDisplay) return
        val vp = viewports[displayIndex]
        if (dragDialTarget > 0) {
            dragDialTarget = -1
            heldAdjust = false
        }
        if (dragPanActive) {
            dragPanActive = false
        }
        if (dragCableFromTarget > 0) {
            val fromId = dragCableFromTarget
            dragCableFromTarget = -1
            val dist = kotlin.math.hypot((lx - dragCableStartX).toDouble(), (ly - dragCableStartY).toDouble())
            if (dist < 6.0) {
                // Short tap -> tap-to-patch mode (thumb-friendly!)
                vp.pendingJackId = fromId
                setStatus("PICKED JACK · TAP TARGET", nowMs)
            } else {
                // Magnetic snap to nearest jack within 16 canvas px
                val targetIn = vp.hits.nearest(lx, ly, 16, TargetId.KIND_JACK_IN, fromId)
                val targetOut = vp.hits.nearest(lx, ly, 16, TargetId.KIND_JACK_OUT, fromId)
                val target = if (TargetId.kind(fromId) == TargetId.KIND_JACK_OUT) {
                    if (targetIn > 0) targetIn else targetOut
                } else {
                    if (targetOut > 0) targetOut else targetIn
                }
                if (target > 0) {
                    connectJacks(fromId, target, nowMs)
                } else {
                    setStatus("CABLE DROPPED", nowMs)
                }
            }
        }
        dragDisplay = -1
    }

    // ---- Internal patch mutations ------------------------------------------

    fun updateParam(modId: Int, paramIdx: Int, value: Float, nowMs: Long) {
        doc.setParam(modId, paramIdx, value)
        dsp.setParam(modId, paramIdx, value)
        markFlash(modId, paramIdx, nowMs)
        val m = doc.moduleById(modId)
        if (m != null && m.kind != ModuleKind.SEQ_8) {
            setStatus("${m.label} P${paramIdx + 1}: ${(value * 100f).roundToInt()}%", nowMs)
        }
    }

    private fun invokeButton(modId: Int, sub: Int, nowMs: Long) {
        val m = doc.moduleById(modId) ?: return
        when (m.kind) {
            ModuleKind.VCO_COMPLEX -> {
                updateParam(modId, 2, sub.toFloat(), nowMs)
                val names = arrayOf("SAW", "TRI", "PLS")
                setStatus("${m.label} WAVE: ${names[sub.coerceIn(0, 2)]}", nowMs)
            }
            ModuleKind.VCF_SVF -> {
                updateParam(modId, 3, sub.toFloat(), nowMs)
                val names = arrayOf("LP", "BP", "HP")
                setStatus("${m.label} MODE: ${names[sub.coerceIn(0, 2)]}", nowMs)
            }
            ModuleKind.ENV_FUNC -> {
                val nv = if (doc.param(modId, 2) >= 0.5f) 0f else 1f
                updateParam(modId, 2, nv, nowMs)
                setStatus("${m.label} LOOP ${if (nv > 0.5f) "ON" else "OFF"}", nowMs)
            }
            ModuleKind.LFO_NOISE -> {
                val next = ((doc.param(modId, 2).roundToInt() + 1) % 5).toFloat()
                updateParam(modId, 2, next, nowMs)
                val names = arrayOf("SINE", "TRI", "SAW", "SQR", "S&H")
                setStatus("${m.label} SHAPE: ${names[next.toInt()]}", nowMs)
            }
            ModuleKind.SEQ_8 -> {
                val nv = if (doc.param(modId, 1) >= 0.5f) 0f else 1f
                updateParam(modId, 1, nv, nowMs)
                setStatus("${m.label} ${if (nv > 0.5f) "RUNNING" else "STOPPED"}", nowMs)
            }
            else -> {}
        }
    }

    private fun handleJackAction(vp: RackViewport, targetId: Int, nowMs: Long) {
        val pending = vp.pendingJackId
        if (pending <= 0) {
            vp.pendingJackId = targetId
            setStatus("PICKED JACK · SELECT TARGET", nowMs)
            return
        }
        vp.pendingJackId = -1
        if (pending == targetId) {
            unplugJack(TargetId.modId(targetId), TargetId.subIdx(targetId), TargetId.kind(targetId) == TargetId.KIND_JACK_OUT, nowMs)
        } else {
            connectJacks(pending, targetId, nowMs)
        }
    }

    private fun connectJacks(a: Int, b: Int, nowMs: Long) {
        val aOut = TargetId.kind(a) == TargetId.KIND_JACK_OUT
        val bOut = TargetId.kind(b) == TargetId.KIND_JACK_OUT
        if (aOut == bOut) {
            setStatus("CONNECT AN OUT TO AN IN", nowMs)
            return
        }
        val outId = if (aOut) a else b
        val inId = if (aOut) b else a
        val fm = TargetId.modId(outId); val fp = TargetId.subIdx(outId)
        val tm = TargetId.modId(inId);  val tp = TargetId.subIdx(inId)

        val existing = doc.cables.indexOfFirst { it.fromModule == fm && it.fromPort == fp && it.toModule == tm && it.toPort == tp }
        if (existing >= 0) {
            val removed = doc.cables.removeAt(existing)
            dsp.removeCable(removed.id)
            setStatus("UNPLUGGED CABLE", nowMs)
            return
        }
        val lane = doc.moduleById(fm)?.kind?.accentLane ?: 0
        val cable = PatchCable(doc.nextCableId++, fm, fp, tm, tp, lane)
        doc.cables += cable
        dsp.addCable(cable)
        setStatus("PATCHED ${doc.moduleById(fm)?.label ?: fm} → ${doc.moduleById(tm)?.label ?: tm}", nowMs)
    }

    private fun unplugJack(modId: Int, portIdx: Int, isOutput: Boolean, nowMs: Long) {
        val idx = doc.cables.indexOfLast {
            if (isOutput) it.fromModule == modId && it.fromPort == portIdx
            else it.toModule == modId && it.toPort == portIdx
        }
        if (idx >= 0) {
            val removed = doc.cables.removeAt(idx)
            dsp.removeCable(removed.id)
            setStatus("UNPLUGGED ${doc.moduleById(modId)?.label ?: modId}", nowMs)
        }
    }

    private fun describeTarget(id: Int, nowMs: Long) {
        val m = doc.moduleById(TargetId.modId(id)) ?: return
        val k = TargetId.kind(id)
        val kindStr = when (k) {
            TargetId.KIND_DIAL -> "DIAL"
            TargetId.KIND_BTN -> "BTN"
            TargetId.KIND_JACK_IN -> "IN"
            TargetId.KIND_JACK_OUT -> "OUT"
            TargetId.KIND_SEQ_STEP -> "STEP ${TargetId.subIdx(id) + 1}"
            else -> ""
        }
        setStatus("${m.label} $kindStr", nowMs)
    }

    fun toJson(): String = json.encodeToString(doc)

    fun loadJson(raw: String, nowMs: Long) {
        doc = json.decodeFromString(raw)
        dsp.syncFullPatch(doc)
        setStatus("LOADED ${doc.name}", nowMs)
    }

    companion object {
        private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    }
}
