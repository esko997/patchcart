package org.patchcart.core

/**
 * Platform-independent patch slot persistence (implemented on Android via app filesDir/patches/).
 */
interface PatchStorage {
    fun saveSlot(slot: Int, json: String): Boolean
    fun loadSlot(slot: Int): String?
    fun slotExists(slot: Int): Boolean
    fun saveTheme(name: String) {}
    fun loadTheme(): String? = null
    fun saveBoolPref(key: String, value: Boolean) {}
    fun loadBoolPref(key: String, default: Boolean): Boolean = default
}

object MemoryPatchStorage : PatchStorage {
    private val map = HashMap<Int, String>()
    private val bools = HashMap<String, Boolean>()
    private var savedTheme: String? = null
    override fun saveSlot(slot: Int, json: String): Boolean { map[slot] = json; return true }
    override fun loadSlot(slot: Int): String? = map[slot]
    override fun slotExists(slot: Int): Boolean = map.containsKey(slot)
    override fun saveTheme(name: String) { savedTheme = name }
    override fun loadTheme(): String? = savedTheme
    override fun saveBoolPref(key: String, value: Boolean) { bools[key] = value }
    override fun loadBoolPref(key: String, default: Boolean): Boolean = bools[key] ?: default
}
