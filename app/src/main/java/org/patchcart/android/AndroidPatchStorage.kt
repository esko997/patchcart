package org.patchcart.android

import android.content.Context
import org.patchcart.core.PatchStorage
import java.io.File

class AndroidPatchStorage(context: Context) : PatchStorage {
    private val dir = File(context.filesDir, "patches").apply { mkdirs() }

    private fun slotFile(slot: Int) = File(dir, "slot_${slot + 1}.json")

    override fun saveSlot(slot: Int, json: String): Boolean = try {
        slotFile(slot).writeText(json)
        true
    } catch (_: Exception) {
        false
    }

    override fun loadSlot(slot: Int): String? = try {
        val f = slotFile(slot)
        if (f.exists()) f.readText() else null
    } catch (_: Exception) {
        null
    }

    override fun slotExists(slot: Int): Boolean = slotFile(slot).exists()

    private fun namedFile(name: String): File {
        val slug = name.trim().uppercase().replace(Regex("[^A-Z0-9_-]+"), "_").trim('_').ifEmpty { "USER_PATCH" }.take(32)
        return File(dir, "named_$slug.json")
    }

    override fun listNamedPatches(): List<String> = try {
        dir.listFiles()
            ?.mapNotNull { f ->
                val n = f.name
                if (n.startsWith("named_") && n.endsWith(".json")) n.removePrefix("named_").removeSuffix(".json").replace('_', ' ') else null
            }
            ?.sorted()
            ?: emptyList()
    } catch (_: Exception) {
        emptyList()
    }

    override fun saveNamedPatch(name: String, json: String): Boolean = try {
        namedFile(name).writeText(json)
        true
    } catch (_: Exception) {
        false
    }

    override fun loadNamedPatch(name: String): String? = try {
        val f = namedFile(name)
        if (f.exists()) f.readText() else null
    } catch (_: Exception) {
        null
    }

    override fun deleteNamedPatch(name: String): Boolean = try {
        namedFile(name).delete()
    } catch (_: Exception) {
        false
    }

    override fun saveTheme(name: String) {
        try { File(dir, "theme.txt").writeText(name) } catch (_: Exception) {}
    }

    override fun loadTheme(): String? = try {
        val f = File(dir, "theme.txt")
        if (f.exists()) f.readText().trim() else null
    } catch (_: Exception) {
        null
    }

    override fun saveBoolPref(key: String, value: Boolean) {
        try { File(dir, "pref_$key.txt").writeText(if (value) "1" else "0") } catch (_: Exception) {}
    }

    override fun loadBoolPref(key: String, default: Boolean): Boolean = try {
        val f = File(dir, "pref_$key.txt")
        if (f.exists()) f.readText().trim() == "1" else default
    } catch (_: Exception) {
        default
    }

    override fun saveStringPref(key: String, value: String) {
        try { File(dir, "pref_$key.txt").writeText(value) } catch (_: Exception) {}
    }

    override fun loadStringPref(key: String, default: String): String = try {
        val f = File(dir, "pref_$key.txt")
        if (f.exists()) f.readText().trim().ifEmpty { default } else default
    } catch (_: Exception) {
        default
    }

    override fun saveAutosave(json: String): Boolean = try {
        val tmp = File(dir, "autosave.json.tmp")
        val dst = File(dir, "autosave.json")
        tmp.writeText(json)
        if (!tmp.renameTo(dst)) dst.writeText(json)
        true
    } catch (_: Exception) {
        false
    }

    override fun loadAutosave(): String? = try {
        val f = File(dir, "autosave.json")
        if (f.exists()) f.readText() else null
    } catch (_: Exception) {
        null
    }
}
