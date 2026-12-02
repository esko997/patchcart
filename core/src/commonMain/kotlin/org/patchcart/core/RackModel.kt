package org.patchcart.core

import kotlinx.serialization.Serializable
import org.patchcart.cartridge.Cart

@Serializable
enum class ModuleCategory(val label: String) {
    OSC("OSC"),
    FILTER("FILT"),
    ENV("ENV"),
    MOD("MOD"),
    FX("FX"),
    SEQ("SEQ"),
    PLAY("PLAY"),
    A100("A-100"),
}

/** All 21 v1 modules matching C++20 `patchcart::ModuleType` ordinals 1:1. */
@Serializable
enum class ModuleKind(
    val nativeId: Int,
    val title: String,
    val fullName: String,
    val category: ModuleCategory,
    val widthPx: Int,
    val accentLane: Int,
    val numInputs: Int,
    val numOutputs: Int,
    val numParams: Int,
) {
    VCO_COMPLEX(0,  "VCO·1",  "Complex Analog VCO",      ModuleCategory.OSC,    92,  0, 4, 3, 6),
    VCF_SVF(1,      "VCF·1",  "ZDF State-Var Filter",    ModuleCategory.FILTER, 88,  1, 4, 3, 5),
    ENV_FUNC(2,     "ENV·1",  "Dual Function / Slew",    ModuleCategory.ENV,    78,  2, 3, 2, 4),
    LFO_NOISE(3,    "LFO·1",  "Dual LFO + Noise / S&H",  ModuleCategory.MOD,    82,  4, 2, 4, 3),
    SEQ_8(4,        "SEQ·8",  "8-Step Sequencer",        ModuleCategory.SEQ,    148, 3, 2, 3, 18),
    BUS_6(5,        "BUS·6",  "6-Ch Inter-Display Bus",  ModuleCategory.MOD,    58,  6, 6, 6, 0),
    OUT_MASTER(6,   "OUT·M",  "Master Stereo Out",       ModuleCategory.PLAY,   72,  7, 2, 0, 1),
    VCA_MIX(7,      "VCA·2",  "Dual VCA + 4-Ch Mixer",   ModuleCategory.MOD,    90,  0, 6, 3, 5),
    DLY_BBD(8,      "DLY·1",  "Stereo BBD / Tape Delay", ModuleCategory.FX,     88,  5, 4, 2, 5),
    KEYS_PAD(9,     "KEYS·1", "Touch Plate + XY Pad",    ModuleCategory.PLAY,   206, 0, 0, 4, 6),
    REC_WAV(10,     "REC·1",  "Stereo 24-Bit WAV Tape",  ModuleCategory.PLAY,   124, 2, 3, 2, 2),
    VCO_TZFM(11,    "VCO·2",  "Thru-Zero FM / Sync VCO", ModuleCategory.OSC,    92,  0, 3, 3, 4),
    VCF_LADDER(12,  "VCF·2",  "24dB Ladder + Phaser",    ModuleCategory.FILTER, 88,  1, 3, 1, 5),
    ENV_ADSR(13,    "ENV·2",  "Classic ADSR Envelope",   ModuleCategory.ENV,    84,  2, 2, 2, 4),
    FOLD_RING(14,   "FOLD·1", "Wavefolder + Ring Mod",   ModuleCategory.FX,     84,  7, 3, 2, 3),
    REV_SPRING(15,  "REV·1",  "Spring / Space Reverb",   ModuleCategory.FX,     86,  5, 3, 2, 4),
    CLK_LOGIC(16,   "CLK·D",  "Clock Div + Logic/Prob",  ModuleCategory.SEQ,    88,  3, 3, 6, 3),
    UTIL_ATTEN(17,  "UTIL·1", "Attenuverter + Mult",     ModuleCategory.MOD,    82,  7, 3, 5, 4),
    A151_SWITCH(18, "A-151",  "Doepfer Seq Switch 1-4",  ModuleCategory.A100,   80,  3, 7, 5, 1),
    A156_QUANT(19,  "A-156",  "Doepfer Dual Quantizer",  ModuleCategory.A100,   86,  1, 3, 3, 3),
    A170_SLEW(20,   "A-170",  "Doepfer Dual Slew",       ModuleCategory.A100,   78,  4, 2, 2, 3);

    fun accentColor(): Int = when (this) {
        OUT_MASTER -> Cart.GOLD
        REC_WAV -> Cart.ERROR
        A151_SWITCH, A156_QUANT, A170_SLEW -> Cart.BONE
        else -> Cart.lane(accentLane)
    }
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
    var name: String = "FENIX ACID DRIFT",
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

    fun addModuleToRow(kind: ModuleKind, caseIndex: Int, rowIndex: Int, customLabel: String? = null): ModuleInstance {
        val id = nextModuleId++
        val inst = ModuleInstance(id, kind, defaultParamsFor(kind), customLabel ?: kind.title)
        modules += inst
        val c = cases.getOrNull(caseIndex) ?: RackCase(cases.size, "SKIFF ${cases.size + 1}").also { cases += it }
        while (c.rows.size <= rowIndex) c.rows += RackRow()
        c.rows[rowIndex].moduleIds += id
        return inst
    }

    fun removeModuleById(modId: Int): Boolean {
        val removed = modules.removeAll { it.id == modId }
        if (!removed) return false
        cables.removeAll { it.fromModule == modId || it.toModule == modId }
        for (c in cases) for (r in c.rows) r.moduleIds.removeAll { it == modId }
        return true
    }

    fun moveModuleInRow(modId: Int, delta: Int): Boolean {
        for (c in cases) {
            for (r in c.rows) {
                val idx = r.moduleIds.indexOf(modId)
                if (idx >= 0) {
                    val dst = (idx + delta).coerceIn(0, r.moduleIds.lastIndex)
                    if (dst == idx) return false
                    r.moduleIds.removeAt(idx)
                    r.moduleIds.add(dst, modId)
                    return true
                }
            }
        }
        return false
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
        ModuleKind.VCA_MIX     -> mutableListOf(0.85f, 0.80f, 0.65f, 0.65f, 1.0f)
        ModuleKind.DLY_BBD     -> mutableListOf(0.36f, 0.45f, 0.34f, 0.65f, 0.35f)
        ModuleKind.KEYS_PAD    -> mutableListOf(0.0f, 0.0f, 0.0f, 0.10f, 0.50f, 0.50f)
        ModuleKind.REC_WAV     -> mutableListOf(0.0f, 0.0f)
        ModuleKind.VCO_TZFM    -> mutableListOf(0.50f, 0.45f, 0.0f, 0.50f)
        ModuleKind.VCF_LADDER  -> mutableListOf(0.52f, 0.55f, 0.60f, 0.0f, 0.40f)
        ModuleKind.ENV_ADSR    -> mutableListOf(0.05f, 0.35f, 0.55f, 0.42f)
        ModuleKind.FOLD_RING   -> mutableListOf(0.55f, 0.50f, 0.45f)
        ModuleKind.REV_SPRING  -> mutableListOf(0.58f, 0.45f, 0.35f, 0.0f)
        ModuleKind.CLK_LOGIC   -> mutableListOf(0.45f, 0.55f, 0.0f)
        ModuleKind.UTIL_ATTEN  -> mutableListOf(0.75f, 0.50f, 0.25f, 0.50f)
        ModuleKind.A151_SWITCH -> mutableListOf(2.0f)
        ModuleKind.A156_QUANT  -> mutableListOf(3.0f, 0.0f, 0.5f)
        ModuleKind.A170_SLEW   -> mutableListOf(0.30f, 0.25f, 0.55f)
    }

    companion object {
        val FACTORY_PRESETS: List<Pair<String, () -> PatchDocument>> = listOf(
            "FENIX ACID DRIFT" to ::defaultFenixPatch,
            "WEST COAST BUCHLA" to ::westCoastBuchlaPatch,
            "DOEPFER A-100 LAB" to ::doepferA100Patch,
            "CHAOS TAPE DRONE" to ::chaosTapeDronePatch,
        )

        private fun wire(doc: PatchDocument, fm: Int, fp: Int, tm: Int, tp: Int, lane: Int) {
            doc.cables += PatchCable(doc.nextCableId++, fm, fp, tm, tp, lane)
        }

        /** Preset 1: Fenix Acid Drift (dual-screen flagship showcase with VCA, BBD Delay, Tape WAV, Keys). */
        fun defaultFenixPatch(): PatchDocument {
            val doc = PatchDocument(name = "FENIX ACID DRIFT")
            doc.cases += RackCase(0, "SKIFF A · VOICE+FX", mutableListOf(RackRow()))
            doc.cases += RackCase(1, "SKIFF B · MOD+TAPE", mutableListOf(RackRow(), RackRow()))

            // Top Display (Row 0 of Case 0)
            val vco  = doc.addModuleToRow(ModuleKind.VCO_COMPLEX, 0, 0, "VCO·1").id
            val vcf  = doc.addModuleToRow(ModuleKind.VCF_SVF,     0, 0, "VCF·1").id
            val env  = doc.addModuleToRow(ModuleKind.ENV_FUNC,    0, 0, "ENV·1").id
            val vca  = doc.addModuleToRow(ModuleKind.VCA_MIX,     0, 0, "VCA·2").id
            val dly  = doc.addModuleToRow(ModuleKind.DLY_BBD,     0, 0, "DLY·1").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,       0, 0, "BUS↔B").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER,  0, 0, "OUT·M").id

            // Bottom Display Row 0: Seq + LFO + Tape WAV + Bus B
            val seq  = doc.addModuleToRow(ModuleKind.SEQ_8,       1, 0, "SEQ·8").id
            val lfo  = doc.addModuleToRow(ModuleKind.LFO_NOISE,   1, 0, "LFO·1").id
            val rec  = doc.addModuleToRow(ModuleKind.REC_WAV,     1, 0, "REC·1").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,       1, 0, "BUS↔A").id

            // Bottom Display Row 1: Keys + Fold + Util
            doc.addModuleToRow(ModuleKind.KEYS_PAD,   1, 1, "KEYS·1")
            doc.addModuleToRow(ModuleKind.FOLD_RING,  1, 1, "FOLD·1")
            doc.addModuleToRow(ModuleKind.UTIL_ATTEN, 1, 1, "UTIL·1")

            // Patch B -> Bus -> A -> Delay -> Out + Bus back to Tape WAV!
            wire(doc, seq, 0, busB, 0, 1) // Pitch -> B1
            wire(doc, seq, 1, busB, 1, 2) // Gate  -> B2
            wire(doc, lfo, 0, busB, 2, 4) // LFO   -> B3

            wire(doc, busA, 0, vco, 0, 1)
            wire(doc, busA, 1, env, 0, 2)
            wire(doc, busA, 2, vcf, 2, 4)
            wire(doc, vco,  0, vcf, 0, 0)
            wire(doc, env,  0, vcf, 1, 2)
            wire(doc, vcf,  0, vca, 0, 1)
            wire(doc, env,  0, vca, 1, 2)
            wire(doc, vca,  2, dly, 0, 0)
            wire(doc, dly,  0, outM, 0, 5)
            wire(doc, dly,  1, outM, 1, 5)
            wire(doc, dly,  0, busA, 4, 6) // Send stereo mix back to Bottom Tape REC!
            wire(doc, dly,  1, busA, 5, 6)
            wire(doc, busB, 4, rec,  0, 6)
            wire(doc, busB, 5, rec,  1, 6)
            return doc
        }

        /** Preset 2: West Coast Buchla-style Thru-Zero FM + Wavefolder + Bernoulli + Spring Reverb. */
        fun westCoastBuchlaPatch(): PatchDocument {
            val doc = PatchDocument(name = "WEST COAST BUCHLA")
            doc.cases += RackCase(0, "SKIFF A · BUCHLA", mutableListOf(RackRow()))
            doc.cases += RackCase(1, "SKIFF B · CHANCE", mutableListOf(RackRow()))

            val vco1 = doc.addModuleToRow(ModuleKind.VCO_COMPLEX, 0, 0, "MOD·V").id
            val vco2 = doc.addModuleToRow(ModuleKind.VCO_TZFM,    0, 0, "TZFM").id
            val fold = doc.addModuleToRow(ModuleKind.FOLD_RING,   0, 0, "FOLD·1").id
            val env  = doc.addModuleToRow(ModuleKind.ENV_FUNC,    0, 0, "LPG·E").id
            val vca  = doc.addModuleToRow(ModuleKind.VCA_MIX,     0, 0, "VCA·2").id
            val rev  = doc.addModuleToRow(ModuleKind.REV_SPRING,  0, 0, "REV·1").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,       0, 0, "BUS↔B").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER,  0, 0, "OUT·M").id

            val clk  = doc.addModuleToRow(ModuleKind.CLK_LOGIC,   1, 0, "CLK·D").id
            val lfo  = doc.addModuleToRow(ModuleKind.LFO_NOISE,   1, 0, "LFO·1").id
            val qnt  = doc.addModuleToRow(ModuleKind.A156_QUANT,  1, 0, "A-156").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,       1, 0, "BUS↔A").id

            doc.setParam(vco1, 0, 0.62f)
            doc.setParam(vco2, 1, 0.68f)
            doc.setParam(env,  1, 0.32f)
            doc.setParam(rev,  2, 0.45f)

            wire(doc, lfo, 3, qnt, 0, 4) // S&H -> A-156 Pentatonic Quantizer
            wire(doc, clk, 4, qnt, 1, 3) // Bernoulli trig -> Quantizer sample
            wire(doc, qnt, 0, busB, 0, 1)
            wire(doc, clk, 4, busB, 1, 2)

            wire(doc, busA, 0, vco2, 0, 1)
            wire(doc, busA, 1, env,  0, 2)
            wire(doc, vco1, 2, vco2, 1, 0) // Sine -> TZFM
            wire(doc, vco2, 0, fold, 0, 0)
            wire(doc, env,  0, fold, 2, 2) // Envelope sweeps wavefolder!
            wire(doc, fold, 0, vca,  0, 7)
            wire(doc, env,  0, vca,  1, 2)
            wire(doc, vca,  2, rev,  0, 5)
            wire(doc, rev,  0, outM, 0, 5)
            wire(doc, rev,  1, outM, 1, 5)
            return doc
        }

        /** Preset 3: Classic Doepfer A-100 Lab with A-151 Sequential Switch, A-156 Quantizer, A-170 Slew & 24dB Ladder. */
        fun doepferA100Patch(): PatchDocument {
            val doc = PatchDocument(name = "DOEPFER A-100 LAB")
            doc.cases += RackCase(0, "A-100 UPPER", mutableListOf(RackRow()))
            doc.cases += RackCase(1, "A-100 LOWER", mutableListOf(RackRow()))

            val vco  = doc.addModuleToRow(ModuleKind.VCO_COMPLEX, 0, 0, "VCO·1").id
            val lad  = doc.addModuleToRow(ModuleKind.VCF_LADDER,  0, 0, "VCF·2").id
            val adsr = doc.addModuleToRow(ModuleKind.ENV_ADSR,    0, 0, "ENV·2").id
            val vca  = doc.addModuleToRow(ModuleKind.VCA_MIX,     0, 0, "VCA·2").id
            val dly  = doc.addModuleToRow(ModuleKind.DLY_BBD,     0, 0, "DLY·1").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,       0, 0, "BUS↔B").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER,  0, 0, "OUT·M").id

            val clk  = doc.addModuleToRow(ModuleKind.CLK_LOGIC,   1, 0, "CLK·D").id
            val seq  = doc.addModuleToRow(ModuleKind.SEQ_8,       1, 0, "SEQ·8").id
            val sw   = doc.addModuleToRow(ModuleKind.A151_SWITCH, 1, 0, "A-151").id
            val qnt  = doc.addModuleToRow(ModuleKind.A156_QUANT,  1, 0, "A-156").id
            val slew = doc.addModuleToRow(ModuleKind.A170_SLEW,   1, 0, "A-170").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,       1, 0, "BUS↔A").id

            doc.setParam(qnt, 0, 4.0f) // Dorian scale
            doc.setParam(slew, 0, 0.22f)

            wire(doc, clk,  1, sw,   0, 3) // DIV4 -> A-151 clock
            wire(doc, seq,  0, sw,   3, 1) // SEQ -> CH1
            wire(doc, seq,  0, sw,   4, 1) // SEQ -> CH2
            wire(doc, sw,   0, qnt,  0, 1) // COM -> A-156
            wire(doc, qnt,  0, slew, 0, 1) // Quant -> A-170 Slew
            wire(doc, slew, 0, busB, 0, 1)
            wire(doc, seq,  1, busB, 1, 2)

            wire(doc, busA, 0, vco,  0, 1)
            wire(doc, busA, 1, adsr, 0, 2)
            wire(doc, vco,  0, lad,  0, 0)
            wire(doc, adsr, 0, lad,  1, 2)
            wire(doc, lad,  0, vca,  0, 1)
            wire(doc, adsr, 0, vca,  1, 2)
            wire(doc, vca,  2, dly,  0, 5)
            wire(doc, dly,  0, outM, 0, 5)
            wire(doc, dly,  1, outM, 1, 5)
            return doc
        }

        /** Preset 4: Evolving Chaos Tape Drone (Cross-FM + Phaser + Space Reverb + Tape Recorder). */
        fun chaosTapeDronePatch(): PatchDocument {
            val doc = PatchDocument(name = "CHAOS TAPE DRONE")
            doc.cases += RackCase(0, "SKIFF A · DRONE", mutableListOf(RackRow()))
            doc.cases += RackCase(1, "SKIFF B · TAPE",  mutableListOf(RackRow()))

            val vco1 = doc.addModuleToRow(ModuleKind.VCO_COMPLEX, 0, 0, "VCO·1").id
            val vco2 = doc.addModuleToRow(ModuleKind.VCO_TZFM,    0, 0, "VCO·2").id
            val phs  = doc.addModuleToRow(ModuleKind.VCF_LADDER,  0, 0, "PHASE").id
            val rev  = doc.addModuleToRow(ModuleKind.REV_SPRING,  0, 0, "SPACE").id
            val busA = doc.addModuleToRow(ModuleKind.BUS_6,       0, 0, "BUS↔B").id
            val outM = doc.addModuleToRow(ModuleKind.OUT_MASTER,  0, 0, "OUT·M").id

            val lfo  = doc.addModuleToRow(ModuleKind.LFO_NOISE,   1, 0, "LFO·1").id
            val util = doc.addModuleToRow(ModuleKind.UTIL_ATTEN,  1, 0, "UTIL·1").id
            val rec  = doc.addModuleToRow(ModuleKind.REC_WAV,     1, 0, "REC·1").id
            val busB = doc.addModuleToRow(ModuleKind.BUS_6,       1, 0, "BUS↔A").id

            doc.setParam(vco1, 0, 0.25f)
            doc.setParam(vco2, 0, 0.37f)
            doc.setParam(vco2, 1, 0.55f)
            doc.setParam(phs,  3, 1.0f) // Phaser mode!
            doc.setParam(phs,  1, 0.72f)
            doc.setParam(rev,  3, 1.0f) // Space mode!
            doc.setParam(rev,  0, 0.82f)
            doc.setParam(rev,  2, 0.65f)
            doc.setParam(lfo,  0, 0.16f)

            wire(doc, lfo,  0, util, 0, 4)
            wire(doc, util, 0, busB, 2, 4)
            wire(doc, busA, 2, phs,  1, 4)
            wire(doc, vco1, 2, vco2, 1, 0)
            wire(doc, vco2, 0, phs,  0, 0)
            wire(doc, phs,  0, rev,  0, 1)
            wire(doc, rev,  0, outM, 0, 5)
            wire(doc, rev,  1, outM, 1, 5)
            wire(doc, rev,  0, busA, 4, 6)
            wire(doc, rev,  1, busA, 5, 6)
            wire(doc, busB, 4, rec,  0, 6)
            wire(doc, busB, 5, rec,  1, 6)
            return doc
        }
    }
}
