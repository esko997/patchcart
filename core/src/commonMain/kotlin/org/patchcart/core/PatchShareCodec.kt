package org.patchcart.core

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ultra-compact, self-verifying PatchCart share code encoder/decoder (`PC1:<base64url>`).
 *
 * Pure KMP `commonMain` (zero platform dependencies — identical on Android, Linux x86_64, and JVM):
 * - Sparse delta binary packing against module/macro/desk defaults (omits unchanged knobs)
 * - Compact varint + 16-bit knob quantization (exact for integers/bitmasks, 1/65535 for 0..1 knobs)
 * - Byte-aligned LZSS compression (automatically falls back to raw if payload is tiny)
 * - 16-bit CRC-CCITT integrity check + unpadded Base64URL (`A-Za-z0-9-_`)
 *
 * Typically shrinks a 3–6 KB PatchCart JSON patch down to ~180–450 characters!
 */
object PatchShareCodec {
    const val PREFIX = "PC1:"

    private const val MAGIC_0: Byte = 0x50 // 'P'
    private const val MAGIC_1: Byte = 0x43 // 'C'
    private const val MAGIC_VER: Byte = 0x01

    private const val B64_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun isShareCode(raw: String): Boolean = raw.trimStart().startsWith(PREFIX, ignoreCase = true)

    fun encode(doc: PatchDocument): String {
        val raw = packBinary(doc.forStorage())
        val lz = compressLzss(raw)
        val body = if (lz.size + 4 < raw.size) {
            val out = ByteWriter(lz.size + 6)
            out.u8(1) // LZSS compressed
            out.varint(raw.size)
            out.bytes(lz)
            out.toByteArray()
        } else {
            val out = ByteWriter(raw.size + 1)
            out.u8(0) // Raw binary
            out.bytes(raw)
            out.toByteArray()
        }
        val crc = crc16(body)
        val framed = ByteArray(body.size + 2)
        body.copyInto(framed, 0)
        framed[body.size] = ((crc ushr 8) and 0xFF).toByte()
        framed[body.size + 1] = (crc and 0xFF).toByte()
        return PREFIX + base64UrlEncode(framed)
    }

    fun decode(text: String): PatchDocument? {
        return try {
            val trimmed = text.trim()
            if (!trimmed.startsWith(PREFIX, ignoreCase = true)) return null
            // Strip any whitespace/newlines introduced by chat/forum line wrapping
            val clean = buildString(trimmed.length) {
                for (i in PREFIX.length until trimmed.length) {
                    val ch = trimmed[i]
                    if (!ch.isWhitespace()) append(ch)
                }
            }
            val framed = base64UrlDecode(clean) ?: return null
            if (framed.size < 6) return null
            val bodyLen = framed.size - 2
            val expectCrc = ((framed[bodyLen].toInt() and 0xFF) shl 8) or (framed[bodyLen + 1].toInt() and 0xFF)
            if (crc16(framed, 0, bodyLen) != expectCrc) return null

            val mode = framed[0].toInt() and 0xFF
            val raw = when (mode) {
                0 -> framed.copyOfRange(1, bodyLen)
                1 -> {
                    val r = ByteReader(framed, 1, bodyLen)
                    val origLen = r.varint()
                    if (origLen <= 0 || origLen > 512 * 1024) return null
                    decompressLzss(framed, r.pos, bodyLen, origLen) ?: return null
                }
                else -> return null
            }
            unpackBinary(raw)
        } catch (_: Exception) {
            null
        }
    }

    // ---- Binary Packing (Sparse Delta over Defaults) -----------------------

    private fun packBinary(doc: PatchDocument): ByteArray {
        val w = ByteWriter(512)
        val ids = doc.cases.flatMap { it.rows }.flatMap { it.moduleIds }
        val extended = ids.zipWithNext().any { it.first >= it.second } ||
            doc.macros.any { it.bindings.size > 31 } || doc.scenes.isNotEmpty() ||
            doc.fadeMs != 250 || doc.sceneMask != 127 || doc.barBpm != 0 || doc.midiQuantize
        w.u8(MAGIC_0.toInt()); w.u8(MAGIC_1.toInt()); w.u8(if (extended) 2 else MAGIC_VER.toInt())
        w.str(doc.name)

        // Assign compact 0..N-1 indices to modules in case/row traversal order
        val idToCompact = HashMap<Int, Int>(doc.modules.size * 2)
        val orderedMods = ArrayList<ModuleInstance>(doc.modules.size)
        for (c in doc.cases) {
            for (row in c.rows) {
                for (mid in row.moduleIds) {
                    val m = doc.moduleById(mid) ?: continue
                    if (mid !in idToCompact) {
                        idToCompact[mid] = orderedMods.size
                        orderedMods += m
                    }
                }
            }
        }

        // Cases + rows + inline module descriptors
        w.varint(doc.cases.size)
        for (c in doc.cases) {
            w.str(c.name)
            w.varint(c.rows.size)
            for (row in c.rows) {
                val modsInRow = row.moduleIds.mapNotNull { doc.moduleById(it) }
                w.varint(modsInRow.size)
                for (m in modsInRow) {
                    if (extended) w.varint(m.id)
                    w.varint(m.kind.nativeId)
                    val defs = doc.defaultParamsFor(m.kind)
                    val diffs = ArrayList<Pair<Int, Float>>()
                    for (p in m.params.indices) {
                        val def = defs.getOrElse(p) { 0f }
                        val v = m.params[p]
                        if (abs(v - def) > 1e-5f) diffs += p to v
                    }
                    val attens = m.cvAtten.entries.filter { abs(it.value - CvExpanderRegistry.DEFAULT_ATTEN) > 1e-4f }
                    val customLabel = m.label != m.kind.title

                    var flags = 0
                    if (m.folded) flags = flags or 1
                    if (m.expanded) flags = flags or 2
                    if (m.wide) flags = flags or 4
                    if (customLabel) flags = flags or 8
                    if (diffs.isNotEmpty()) flags = flags or 16
                    if (attens.isNotEmpty()) flags = flags or 32
                    w.u8(flags)

                    if (customLabel) w.str(m.label)
                    if (diffs.isNotEmpty()) {
                        w.varint(diffs.size)
                        for ((pIdx, v) in diffs) {
                            val rInt = v.roundToInt()
                            val isInt = abs(v - rInt.toFloat()) < 1e-5f
                            when {
                                isInt && rInt in 0..255 -> {
                                    w.varint((pIdx shl 2) or 0)
                                    w.u8(rInt)
                                }
                                v in 0f..1f -> {
                                    w.varint((pIdx shl 2) or 1)
                                    w.u16((v * 65535f).roundToInt().coerceIn(0, 65535))
                                }
                                isInt && rInt in 0..65535 -> {
                                    w.varint((pIdx shl 2) or 2)
                                    w.varint(rInt)
                                }
                                else -> {
                                    w.varint((pIdx shl 2) or 3)
                                    w.u32(v.toRawBits())
                                }
                            }
                        }
                    }
                    if (attens.isNotEmpty()) {
                        w.varint(attens.size)
                        for ((pIdx, av) in attens) {
                            w.varint(pIdx)
                            w.u16((av.coerceIn(0f, 1f) * 65535f).roundToInt())
                        }
                    }
                }
            }
        }

        // Cables (compact 0..N-1 indices!)
        val validCables = doc.cables.filter { it.fromModule in idToCompact && it.toModule in idToCompact }
        w.varint(validCables.size)
        for (cb in validCables) {
            w.varint(idToCompact[cb.fromModule]!!)
            w.varint(cb.fromPort)
            w.varint(idToCompact[cb.toModule]!!)
            w.varint(cb.toPort)
            w.u8(cb.colorLane and 0xFF)
        }

        // Macros (sparse bitmask over up to 6 macros)
        var macroMask = 0
        for (i in 0 until minOf(6, doc.macros.size)) {
            val mk = doc.macros[i]
            val isDefault = mk.name == "M${i + 1}" && abs(mk.value - 0.5f) < 1e-4f && mk.bindings.isEmpty()
            if (!isDefault) macroMask = macroMask or (1 shl i)
        }
        w.u8(macroMask)
        for (i in 0 until minOf(6, doc.macros.size)) {
            if ((macroMask and (1 shl i)) == 0) continue
            val mk = doc.macros[i]
            val validB = mk.bindings.filter { it.modId in idToCompact }
            val customName = mk.name != "M${i + 1}"
            val nonMidVal = abs(mk.value - 0.5f) >= 1e-4f
            var mf = if (extended) 0 else validB.size shl 2
            if (customName) mf = mf or 1
            if (nonMidVal) mf = mf or 2
            w.u8(mf)
            if (extended) w.varint(validB.size)
            if (customName) w.str(mk.name)
            if (nonMidVal) w.u16((mk.value.coerceIn(0f, 1f) * 65535f).roundToInt())
            for (b in validB) {
                val rangeCode = when {
                    abs(b.min - 0f) < 1e-4f && abs(b.max - 1f) < 1e-4f -> 0
                    abs(b.min - 1f) < 1e-4f && abs(b.max - 0f) < 1e-4f -> 1
                    else -> 2
                }
                w.varint((idToCompact[b.modId]!! shl 2) or rangeCode)
                w.varint(b.paramIdx)
                if (rangeCode == 2) {
                    w.u16((b.min.coerceIn(0f, 1f) * 65535f).roundToInt())
                    w.u16((b.max.coerceIn(0f, 1f) * 65535f).roundToInt())
                }
            }
        }

        // Desk state (sparse — 1 byte if all default!)
        doc.desk.ensureSize()
        val visDiff = doc.desk.visibleChannels != 8
        val masterDiff = abs(doc.desk.masterGain - 0.78f) > 1e-4f ||
            abs(doc.desk.masterComp - 0.18f) > 1e-4f ||
            abs(doc.desk.auxRetA - 0.75f) > 1e-4f ||
            abs(doc.desk.auxRetB - 0.75f) > 1e-4f
        var chMask = 0
        for (ch in 0 until 16) {
            val c = doc.desk.channels[ch]
            for (p in 0..10) {
                if (abs(c.paramValue(p) - DeskChannel.defaultParamValue(p)) > 1e-4f) {
                    chMask = chMask or (1 shl ch)
                    break
                }
            }
        }
        var deskFlags = 0
        if (visDiff) deskFlags = deskFlags or 1
        if (masterDiff) deskFlags = deskFlags or 2
        if (chMask != 0) deskFlags = deskFlags or 4
        w.u8(deskFlags)
        if (visDiff) w.u8(doc.desk.visibleChannels)
        if (masterDiff) {
            w.u16((doc.desk.masterGain.coerceIn(0f, 1f) * 65535f).roundToInt())
            w.u16((doc.desk.masterComp.coerceIn(0f, 1f) * 65535f).roundToInt())
            w.u16((doc.desk.auxRetA.coerceIn(0f, 1f) * 65535f).roundToInt())
            w.u16((doc.desk.auxRetB.coerceIn(0f, 1f) * 65535f).roundToInt())
        }
        if (chMask != 0) {
            w.u16(chMask)
            for (ch in 0 until 16) {
                if ((chMask and (1 shl ch)) == 0) continue
                val c = doc.desk.channels[ch]
                var pMask = 0
                for (p in 0..10) {
                    if (abs(c.paramValue(p) - DeskChannel.defaultParamValue(p)) > 1e-4f) {
                        pMask = pMask or (1 shl p)
                    }
                }
                w.u16(pMask)
                for (p in 0..10) {
                    if ((pMask and (1 shl p)) == 0) continue
                    // Boolean params (2=mute, 3=solo, 10=stereoLink) default to false, so set bit == true (0 bytes!)
                    if (p != 2 && p != 3 && p != 10) {
                        w.u16((c.paramValue(p).coerceIn(0f, 1f) * 65535f).roundToInt())
                    }
                }
            }
        }

        if (extended) {
            w.varint(doc.fadeMs)
            w.u8((doc.sceneMask and 127) or (if (doc.midiQuantize) 128 else 0))
            w.varint(doc.barBpm)
            w.u8(doc.scenes.size)
            for ((slot, scene) in doc.scenes) {
                w.u8(slot)
                w.u16(scene.mutes)
                for (i in 0..5) w.u16((scene.macros[i] * 65535f).roundToInt())
            }
        }
        return w.toByteArray()
    }

    private fun unpackBinary(raw: ByteArray): PatchDocument? {
        val r = ByteReader(raw, 0, raw.size)
        if (r.u8() != (MAGIC_0.toInt() and 0xFF) || r.u8() != (MAGIC_1.toInt() and 0xFF)) {
            return null
        }
        val version = r.u8()
        if (version !in 1..2) return null
        val extended = version == 2
        val name = r.str()
        val doc = PatchDocument(name = name)
        val kindByDspId = ModuleKind.entries.associateBy { it.nativeId }
        val compactToId = ArrayList<Int>(32)

        val caseCount = r.varint().coerceIn(0, 16)
        for (ci in 0 until caseCount) {
            val cName = r.str()
            val rowCount = r.varint().coerceIn(0, 16)
            val rows = MutableList(rowCount.coerceAtLeast(1)) { RackRow() }
            val rc = RackCase(ci, cName, rows)
            doc.cases += rc
            for (ri in 0 until rowCount) {
                val modCount = r.varint().coerceIn(0, 128)
                for (mi in 0 until modCount) {
                    val id = if (extended) r.varint() else doc.nextModuleId
                    if (id !in 1..0xfdff || id in compactToId) return null
                    doc.nextModuleId = maxOf(doc.nextModuleId, id + 1)
                    val dspId = r.varint()
                    val kind = kindByDspId[dspId] ?: return null
                    val flags = r.u8()
                    val label = if ((flags and 8) != 0) r.str() else kind.title
                    val params = doc.defaultParamsFor(kind).toMutableList()
                    if ((flags and 16) != 0) {
                        val diffCount = r.varint().coerceIn(0, 128)
                        for (di in 0 until diffCount) {
                            val tag = r.varint()
                            val pIdx = tag ushr 2
                            val encType = tag and 3
                            val v = when (encType) {
                                0 -> r.u8().toFloat()
                                1 -> r.u16().toFloat() / 65535f
                                2 -> r.varint().toFloat()
                                else -> Float.fromBits(r.u32())
                            }
                            if (pIdx in params.indices) params[pIdx] = v
                        }
                    }
                    val attens = mutableMapOf<Int, Float>()
                    if ((flags and 32) != 0) {
                        val aCount = r.varint().coerceIn(0, 64)
                        for (ai in 0 until aCount) {
                            val pIdx = r.varint()
                            val av = r.u16().toFloat() / 65535f
                            attens[pIdx] = av
                        }
                    }
                    val inst = ModuleInstance(
                        id = id,
                        kind = kind,
                        params = params,
                        label = label,
                        folded = (flags and 1) != 0,
                        expanded = (flags and 2) != 0,
                        wide = (flags and 4) != 0,
                        cvAtten = attens,
                    )
                    doc.modules += inst
                    rc.rows[ri].moduleIds += id
                    compactToId += id
                }
            }
        }

        val cableCount = r.varint().coerceIn(0, 512)
        for (i in 0 until cableCount) {
            val fi = r.varint(); val fp = r.varint()
            val ti = r.varint(); val tp = r.varint()
            val col = r.u8()
            val fm = compactToId.getOrNull(fi) ?: continue
            val tm = compactToId.getOrNull(ti) ?: continue
            doc.cables += PatchCable(doc.nextCableId++, fm, fp, tm, tp, col)
        }

        val macroMask = r.u8()
        for (i in 0 until 6) {
            if ((macroMask and (1 shl i)) == 0) continue
            val mf = r.u8()
            val bCount = if (extended) r.varint() else mf ushr 2
            val mk = doc.macros[i]
            if ((mf and 1) != 0) mk.name = r.str()
            if ((mf and 2) != 0) mk.value = r.u16().toFloat() / 65535f
            if (bCount !in 0..6144) return null
            for (bi in 0 until bCount) {
                val tag = r.varint()
                val modIdx = tag ushr 2
                val rangeCode = tag and 3
                val pIdx = r.varint()
                val (mn, mx) = when (rangeCode) {
                    0 -> 0f to 1f
                    1 -> 1f to 0f
                    else -> (r.u16().toFloat() / 65535f) to (r.u16().toFloat() / 65535f)
                }
                val mid = compactToId.getOrNull(modIdx) ?: continue
                mk.bindings += MacroBinding(mid, pIdx, mn, mx)
            }
        }

        doc.desk.ensureSize()
        val deskFlags = r.u8()
        if ((deskFlags and 1) != 0) doc.desk.visibleChannels = r.u8().coerceIn(4, 16)
        if ((deskFlags and 2) != 0) {
            doc.desk.masterGain = r.u16().toFloat() / 65535f
            doc.desk.masterComp = r.u16().toFloat() / 65535f
            doc.desk.auxRetA = r.u16().toFloat() / 65535f
            doc.desk.auxRetB = r.u16().toFloat() / 65535f
        }
        if ((deskFlags and 4) != 0) {
            val chMask = r.u16()
            for (ch in 0 until 16) {
                if ((chMask and (1 shl ch)) == 0) continue
                val c = doc.desk.channels[ch]
                val pMask = r.u16()
                for (p in 0..10) {
                    if ((pMask and (1 shl p)) == 0) continue
                    if (p == 2 || p == 3 || p == 10) {
                        c.setParamValue(p, 1f)
                    } else {
                        c.setParamValue(p, r.u16().toFloat() / 65535f)
                    }
                }
            }
        }

        if (extended) {
            doc.fadeMs = r.varint().coerceIn(0, 8000)
            val flags = r.u8()
            doc.sceneMask = flags and 127
            doc.midiQuantize = (flags and 128) != 0
            doc.barBpm = r.varint().coerceIn(0, 300)
            repeat(r.u8()) {
                val slot = r.u8()
                if (slot !in 0..7) return null
                val mask = r.u16()
                doc.scenes[slot] = LiveScene(List(6) { r.u16() / 65535f }, mask)
            }
        }
        return doc
    }

    // ---- Lightweight Pure-Kotlin LZSS Compressor (12-bit dist, 4-bit len) --

    private fun compressLzss(src: ByteArray): ByteArray {
        val out = ByteWriter(src.size)
        var i = 0
        while (i < src.size) {
            val flagPos = out.size
            out.u8(0)
            var flags = 0
            for (bit in 0 until 8) {
                if (i >= src.size) break
                val winStart = (i - 4095).coerceAtLeast(0)
                val maxLen = minOf(18, src.size - i)
                var bestLen = 0
                var bestDist = 0
                if (maxLen >= 3) {
                    var p = i - 1
                    while (p >= winStart) {
                        if (src[p] == src[i] && src[p + 1] == src[i + 1] && src[p + 2] == src[i + 2]) {
                            var len = 3
                            while (len < maxLen && src[p + len] == src[i + len]) len++
                            if (len > bestLen) {
                                bestLen = len
                                bestDist = i - p
                                if (len == maxLen) break
                            }
                        }
                        p--
                    }
                }
                if (bestLen >= 3) {
                    flags = flags or (1 shl bit)
                    val packed = ((bestDist - 1) shl 4) or (bestLen - 3)
                    out.u16(packed)
                    i += bestLen
                } else {
                    out.u8(src[i].toInt() and 0xFF)
                    i++
                }
            }
            out.patchU8(flagPos, flags)
        }
        return out.toByteArray()
    }

    private fun decompressLzss(src: ByteArray, start: Int, end: Int, origLen: Int): ByteArray? {
        val out = ByteArray(origLen)
        var s = start
        var d = 0
        while (s < end && d < origLen) {
            val flags = src[s++].toInt() and 0xFF
            for (bit in 0 until 8) {
                if (d >= origLen || s >= end) break
                if ((flags and (1 shl bit)) != 0) {
                    if (s + 1 >= end) return null
                    val packed = ((src[s].toInt() and 0xFF) shl 8) or (src[s + 1].toInt() and 0xFF)
                    s += 2
                    val dist = (packed ushr 4) + 1
                    val len = (packed and 0x0F) + 3
                    if (dist > d) return null
                    for (k in 0 until len) {
                        if (d >= origLen) return null
                        out[d] = out[d - dist]
                        d++
                    }
                } else {
                    out[d++] = src[s++]
                }
            }
        }
        return if (d == origLen) out else null
    }

    // ---- CRC-16-CCITT & Unpadded Base64URL ---------------------------------

    private fun crc16(data: ByteArray, start: Int = 0, end: Int = data.size): Int {
        var crc = 0xFFFF
        for (i in start until end) {
            crc = crc xor ((data[i].toInt() and 0xFF) shl 8)
            for (b in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) ((crc shl 1) xor 0x1021) and 0xFFFF else (crc shl 1) and 0xFFFF
            }
        }
        return crc
    }

    private fun base64UrlEncode(data: ByteArray): String {
        val sb = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i++].toInt() and 0xFF
            val has1 = i < data.size
            val b1 = if (has1) data[i++].toInt() and 0xFF else 0
            val has2 = i < data.size
            val b2 = if (has2) data[i++].toInt() and 0xFF else 0
            sb.append(B64_CHARS[b0 ushr 2])
            sb.append(B64_CHARS[((b0 and 3) shl 4) or (b1 ushr 4)])
            if (has1) sb.append(B64_CHARS[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
            if (has2) sb.append(B64_CHARS[b2 and 0x3F])
        }
        return sb.toString()
    }

    private fun b64Val(ch: Char): Int = when (ch) {
        in 'A'..'Z' -> ch.code - 'A'.code
        in 'a'..'z' -> ch.code - 'a'.code + 26
        in '0'..'9' -> ch.code - '0'.code + 52
        '-', '+' -> 62
        '_', '/' -> 63
        else -> -1
    }

    private fun base64UrlDecode(s: String): ByteArray? {
        val len = s.trimEnd('=').length
        if (len % 4 == 1) return null
        val outLen = (len * 3) / 4
        val out = ByteArray(outLen)
        var oi = 0
        var i = 0
        while (i < len) {
            val c0 = b64Val(s[i++]); if (c0 < 0) return null
            val c1 = b64Val(s[i++]); if (c1 < 0) return null
            out[oi++] = ((c0 shl 2) or (c1 ushr 4)).toByte()
            if (i < len) {
                val c2 = b64Val(s[i++]); if (c2 < 0) return null
                if (oi < outLen) out[oi++] = (((c1 and 0x0F) shl 4) or (c2 ushr 2)).toByte()
                if (i < len) {
                    val c3 = b64Val(s[i++]); if (c3 < 0) return null
                    if (oi < outLen) out[oi++] = (((c2 and 3) shl 6) or c3).toByte()
                }
            }
        }
        return out
    }

    // ---- Compact ByteWriter / ByteReader -----------------------------------

    private class ByteWriter(initialCap: Int) {
        private var buf = ByteArray(initialCap.coerceAtLeast(32))
        var size: Int = 0
            private set

        private fun ensure(extra: Int) {
            if (size + extra <= buf.size) return
            var n = buf.size * 2
            while (n < size + extra) n *= 2
            buf = buf.copyOf(n)
        }

        fun u8(v: Int) { ensure(1); buf[size++] = (v and 0xFF).toByte() }
        fun patchU8(pos: Int, v: Int) { buf[pos] = (v and 0xFF).toByte() }
        fun u16(v: Int) { ensure(2); buf[size++] = ((v ushr 8) and 0xFF).toByte(); buf[size++] = (v and 0xFF).toByte() }
        fun u32(v: Int) {
            ensure(4)
            buf[size++] = ((v ushr 24) and 0xFF).toByte()
            buf[size++] = ((v ushr 16) and 0xFF).toByte()
            buf[size++] = ((v ushr 8) and 0xFF).toByte()
            buf[size++] = (v and 0xFF).toByte()
        }
        fun varint(value: Int) {
            var v = value.coerceAtLeast(0)
            while (v >= 0x80) {
                u8((v and 0x7F) or 0x80)
                v = v ushr 7
            }
            u8(v)
        }
        fun bytes(arr: ByteArray) { ensure(arr.size); arr.copyInto(buf, size); size += arr.size }
        fun str(s: String) {
            val b = s.encodeToByteArray()
            varint(b.size)
            bytes(b)
        }
        fun toByteArray(): ByteArray = buf.copyOf(size)
    }

    private class ByteReader(private val buf: ByteArray, start: Int, private val end: Int) {
        var pos: Int = start
            private set

        fun u8(): Int {
            if (pos >= end) throw IllegalStateException("EOF")
            return buf[pos++].toInt() and 0xFF
        }
        fun u16(): Int = (u8() shl 8) or u8()
        fun u32(): Int = (u8() shl 24) or (u8() shl 16) or (u8() shl 8) or u8()
        fun varint(): Int {
            var res = 0
            var shift = 0
            while (true) {
                val b = u8()
                res = res or ((b and 0x7F) shl shift)
                if ((b and 0x80) == 0) return res
                shift += 7
                if (shift > 28) throw IllegalStateException("Bad varint")
            }
        }
        fun str(): String {
            val len = varint()
            if (len < 0 || pos + len > end) throw IllegalStateException("Bad str")
            val s = buf.decodeToString(pos, pos + len)
            pos += len
            return s
        }
    }
}
