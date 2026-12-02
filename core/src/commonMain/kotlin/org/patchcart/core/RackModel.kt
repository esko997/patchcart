package org.patchcart.core

import kotlinx.serialization.Serializable
import org.patchcart.cartridge.Cart

/** Module types matching C++20 `patchcart::ModuleType` ordinals 1:1. */
@Serializable
enum class ModuleKind(
    val nativeId: Int,
    val title: String,
    val widthPx: Int,
    val accentLane: Int,
    val numInputs: Int,
    val numOutputs: Int,
    val numParams: Int,
) {
    VCO_COMPLEX(0, "VCO·1", 92, 0, 4, 3, 6),
    VCF_SVF(1, "VCF·1", 88, 1, 4, 3, 5),
    ENV_FUNC(2, "ENV·1", 78, 2, 3, 2, 4),
    LFO_NOISE(3, "LFO·1", 82, 4, 2, 4, 3),
    SEQ_8(4, "SEQ·8", 148, 3, 2, 3, 18),
    BUS_6(5, "BUS·6", 58, 6, 6, 6, 0),
    OUT_MASTER(6, "OUT·M", 72, 7, 2, 0, 1);

    fun accentColor(): Int = if (this == OUT_MASTER) Cart.GOLD else Cart.lane(accentLane)
}

@Serializable
data class ModuleInstance(
    val id: Int,
    val kind: ModuleKind,
    val params: MutableList<Float>,
    val label: String = kind.title,
)

@Serializable
data class RackRow(
    val moduleIds: MutableList<Int> = mutableListOf(),
)

/**
 * A logical Rack Case containing 1..N 3U rows. Each row can hold arbitrarily many modules left-to-right.
 * Physical displays are decoupled [RackViewport]s looking into any case/region at any integer zoom step.
 */
@Serializable
data class RackCase(
    val id: Int,
    val name: String,
    val rows: MutableList<RackRow> = mutableListOf(RackRow()),
)

@Serializable
data class PatchCable(
    val id: Int,
    val fromModule: Int,
    val fromPort: Int,
    val toModule: Int,
    val toPort: Int,
    val colorLane: Int = 0,
)

@Serializable
data class PatchDocument(
    val name: String = "FENIX ACID DRIFT",
    val cases: MutableList<RackCase> = mutableListOf(),
    val modules: MutableList<ModuleInstance> = mutableListOf(),
    val cables: MutableList<PatchCable> = mutableListOf(),
    var nextModuleId: Int = 1,
    var nextCableId: Int = 1,
) {
    fun moduleById(id: Int): ModuleInstance? = modules.firstOrNull { it.id == id }

    fun param(modId: Int, idx: Int): Float {
        val m = moduleById(modId) ?: return 0f
        return if (idx in m.params.indices) m.params[idx] else 0f
    }

    fun setParam(modId: Int, idx: Int, value: Float) {
        val m = moduleById(modId) ?: return
        if (idx in m.params.indices) m.params[idx] = value
    }

    fun isJackPlugged(modId: Int, portIdx: Int, isOutput: Boolean): Boolean =
        cables.any {
            if (isOutput) it.fromModule == modId && it.fromPort == portIdx
            else it.toModule == modId && it.toPort == portIdx
        }

    fun defaultParamsFor(kind: ModuleKind): MutableList<Float> = when (kind) {
        ModuleKind.VCO_COMPLEX -> mutableListOf(0.42f, 0.50f, 0.0f, 0.35f, 0.25f, 0.50f)
        ModuleKind.VCF_SVF     -> mutableListOf(0.56f, 0.48f, 0.62f, 0.0f, 0.25f)
        ModuleKind.ENV_FUNC    -> mutableListOf(0.08f, 0.44f, 0.0f, 0.55f)
        ModuleKind.LFO_NOISE   -> mutableListOf(0.34f, 0.55f, 0.0f)
        ModuleKind.SEQ_8       -> mutableListOf(
            0.45f, 1.0f,
            0f, 3f, 7f, 10f, 12f, 7f, 5f, 3f,
            1f, 1f, 0f, 1f, 1f, 0f, 1f, 1f,
        )
        ModuleKind.BUS_6       -> mutableListOf()
        ModuleKind.OUT_MASTER  -> mutableListOf(0.76f)
    }

    companion object {
        /** Builds the default Fenix Acid Drift dual-case starter patch matching our mockup. */
        fun defaultFenixPatch(): PatchDocument {
            val doc = PatchDocument(name = "FENIX ACID DRIFT")
            fun addMod(id: Int, kind: ModuleKind, label: String = kind.title): ModuleInstance {
                val m = ModuleInstance(id, kind, doc.defaultParamsFor(kind), label)
                doc.modules += m
                if (id >= doc.nextModuleId) doc.nextModuleId = id + 1
                return m
            }

            // Case 0 (Top Display): Voice + Filter + Env + Bus A + Out
            addMod(1, ModuleKind.VCO_COMPLEX, "VCO·1")
            addMod(2, ModuleKind.VCF_SVF, "VCF·1")
            addMod(3, ModuleKind.ENV_FUNC, "ENV·1")
            addMod(4, ModuleKind.BUS_6, "BUS↔B")
            addMod(5, ModuleKind.OUT_MASTER, "OUT·M")

            // Case 1 (Bottom Display): Sequencer + LFO + Bus B
            addMod(6, ModuleKind.SEQ_8, "SEQ·8")
            addMod(7, ModuleKind.LFO_NOISE, "LFO·1")
            addMod(8, ModuleKind.BUS_6, "BUS↔A")

            doc.cases += RackCase(
                id = 0, name = "SKIFF A · VOICE",
                rows = mutableListOf(RackRow(mutableListOf(1, 2, 3, 4, 5))),
            )
            doc.cases += RackCase(
                id = 1, name = "SKIFF B · MOD+SEQ",
                rows = mutableListOf(RackRow(mutableListOf(6, 7, 8))),
            )

            fun wire(fm: Int, fp: Int, tm: Int, tp: Int, lane: Int) {
                doc.cables += PatchCable(doc.nextCableId++, fm, fp, tm, tp, lane)
            }
            // Skiff B -> Bus B
            wire(6, 0, 8, 0, 1) // SEQ PITCH -> BUS B1
            wire(6, 1, 8, 1, 2) // SEQ GATE  -> BUS B2
            wire(7, 0, 8, 2, 4) // LFO A     -> BUS B3

            // Bus A -> Voice -> Out
            wire(4, 0, 1, 0, 1) // BUS B1 -> VCO V/OCT
            wire(4, 1, 3, 0, 2) // BUS B2 -> ENV TRIG
            wire(4, 2, 2, 2, 4) // BUS B3 -> VCF FM
            wire(1, 0, 2, 0, 0) // VCO MAIN -> VCF IN
            wire(3, 0, 2, 1, 2) // ENV OUT  -> VCF CV
            wire(2, 0, 5, 0, 1) // VCF OUT  -> OUT L (R normalled)

            return doc
        }
    }
}
