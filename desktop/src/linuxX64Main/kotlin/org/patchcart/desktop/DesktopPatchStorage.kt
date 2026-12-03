@file:OptIn(ExperimentalForeignApi::class)

package org.patchcart.desktop

import kotlinx.cinterop.*
import org.patchcart.core.PatchStorage
import platform.posix.*

/**
 * POSIX filesystem [PatchStorage] storing slots, prefs, and WAV takes under
 * `$XDG_DATA_HOME/PatchCart` (default `~/.local/share/PatchCart`).
 */
class DesktopPatchStorage : PatchStorage {
    val baseDir: String
    val patchesDir: String
    val takesDir: String
    private val prefsDir: String

    init {
        val xdg = getenv("XDG_DATA_HOME")?.toKString()?.takeIf { it.isNotBlank() }
        val home = getenv("HOME")?.toKString()?.takeIf { it.isNotBlank() } ?: "/tmp"
        val dataRoot = xdg ?: "$home/.local/share"
        baseDir = "$dataRoot/PatchCart"
        patchesDir = "$baseDir/patches"
        takesDir = "$baseDir/takes"
        prefsDir = "$baseDir/prefs"
        ensureDir(dataRoot)
        ensureDir(baseDir)
        ensureDir(patchesDir)
        ensureDir(takesDir)
        ensureDir(prefsDir)
    }

    override fun saveSlot(slot: Int, json: String): Boolean =
        writeText("$patchesDir/slot_${slot.coerceIn(0, 15)}.json", json)

    override fun loadSlot(slot: Int): String? =
        readText("$patchesDir/slot_${slot.coerceIn(0, 15)}.json")

    override fun slotExists(slot: Int): Boolean =
        access("$patchesDir/slot_${slot.coerceIn(0, 15)}.json", F_OK) == 0

    private fun sanitizeName(name: String): String =
        name.trim().uppercase().replace(Regex("[^A-Z0-9_-]+"), "_").trim('_').ifEmpty { "USER_PATCH" }.take(32)

    override fun listNamedPatches(): List<String> {
        val dir = opendir(patchesDir) ?: return emptyList()
        val out = mutableListOf<String>()
        try {
            while (true) {
                val ent = readdir(dir) ?: break
                val fname = ent.pointed.d_name.toKString()
                if (fname.startsWith("named_") && fname.endsWith(".json")) {
                    out += fname.removePrefix("named_").removeSuffix(".json").replace('_', ' ')
                }
            }
        } finally {
            closedir(dir)
        }
        return out.sorted()
    }

    override fun saveNamedPatch(name: String, json: String): Boolean =
        writeText("$patchesDir/named_${sanitizeName(name)}.json", json)

    override fun loadNamedPatch(name: String): String? =
        readText("$patchesDir/named_${sanitizeName(name)}.json")

    override fun deleteNamedPatch(name: String): Boolean =
        unlink("$patchesDir/named_${sanitizeName(name)}.json") == 0

    override fun saveTheme(name: String) {
        writeText("$prefsDir/theme.txt", name)
    }

    override fun loadTheme(): String? = readText("$prefsDir/theme.txt")?.trim()

    override fun saveBoolPref(key: String, value: Boolean) {
        writeText("$prefsDir/$key.txt", if (value) "1" else "0")
    }

    override fun loadBoolPref(key: String, default: Boolean): Boolean {
        val raw = readText("$prefsDir/$key.txt")?.trim() ?: return default
        return raw == "1" || raw.equals("true", ignoreCase = true)
    }

    override fun saveStringPref(key: String, value: String) {
        writeText("$prefsDir/$key.txt", value)
    }

    override fun loadStringPref(key: String, default: String): String =
        readText("$prefsDir/$key.txt")?.trim()?.ifEmpty { default } ?: default

    override fun saveAutosave(json: String): Boolean {
        val tmp = "$patchesDir/autosave.json.tmp"
        val dst = "$patchesDir/autosave.json"
        if (!writeText(tmp, json)) return false
        return rename(tmp, dst) == 0 || writeText(dst, json)
    }

    override fun loadAutosave(): String? = readText("$patchesDir/autosave.json")

    private fun ensureDir(path: String) {
        mkdir(path, 0x1EDu) // 0755
    }

    private fun writeText(path: String, text: String): Boolean {
        val f = fopen(path, "wb") ?: return false
        try {
            val bytes = text.encodeToByteArray()
            if (bytes.isEmpty()) return true
            return bytes.usePinned { pinned ->
                fwrite(pinned.addressOf(0), 1uL, bytes.size.toULong(), f) == bytes.size.toULong()
            }
        } finally {
            fclose(f)
        }
    }

    private fun readText(path: String): String? {
        val f = fopen(path, "rb") ?: return null
        try {
            if (fseek(f, 0L, SEEK_END) != 0) return null
            val sz = ftell(f)
            if (sz <= 0 || sz > 4 * 1024 * 1024) return null
            rewind(f)
            val buf = ByteArray(sz.toInt())
            val read = buf.usePinned { pinned ->
                fread(pinned.addressOf(0), 1uL, sz.toULong(), f)
            }
            if (read != sz.toULong()) return null
            return buf.decodeToString()
        } finally {
            fclose(f)
        }
    }
}
