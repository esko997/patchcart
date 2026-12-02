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
}
