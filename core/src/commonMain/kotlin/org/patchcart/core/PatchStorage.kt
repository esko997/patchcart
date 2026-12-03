package org.patchcart.core

/**
 * Platform-independent patch slot persistence (implemented on Android via app filesDir/patches/).
 */
interface PatchStorage {
    fun saveSlot(slot: Int, json: String): Boolean
    fun loadSlot(slot: Int): String?
    fun slotExists(slot: Int): Boolean
    fun listNamedPatches(): List<String> = emptyList()
    fun saveNamedPatch(name: String, json: String): Boolean = false
    fun loadNamedPatch(name: String): String? = null
    fun deleteNamedPatch(name: String): Boolean = false
    fun saveTheme(name: String) {}
    fun loadTheme(): String? = null
    fun saveBoolPref(key: String, value: Boolean) {}
    fun loadBoolPref(key: String, default: Boolean): Boolean = default
    fun saveStringPref(key: String, value: String) {}
    fun loadStringPref(key: String, default: String): String = default
    fun saveAutosave(json: String): Boolean = false
    fun loadAutosave(): String? = null
}

object MemoryPatchStorage : PatchStorage {
    private val map = HashMap<Int, String>()
    private val named = LinkedHashMap<String, String>()
    private val bools = HashMap<String, Boolean>()
    private val strings = HashMap<String, String>()
    private var savedTheme: String? = null
    private var autosaveJson: String? = null
    override fun saveSlot(slot: Int, json: String): Boolean { map[slot] = json; return true }
    override fun loadSlot(slot: Int): String? = map[slot]
    override fun slotExists(slot: Int): Boolean = map.containsKey(slot)
    override fun listNamedPatches(): List<String> = named.keys.toList()
    override fun saveNamedPatch(name: String, json: String): Boolean { named[name] = json; return true }
    override fun loadNamedPatch(name: String): String? = named[name]
    override fun deleteNamedPatch(name: String): Boolean = named.remove(name) != null
    override fun saveTheme(name: String) { savedTheme = name }
    override fun loadTheme(): String? = savedTheme
    override fun saveBoolPref(key: String, value: Boolean) { bools[key] = value }
    override fun loadBoolPref(key: String, default: Boolean): Boolean = bools[key] ?: default
    override fun saveStringPref(key: String, value: String) { strings[key] = value }
    override fun loadStringPref(key: String, default: String): String = strings[key] ?: default
    override fun saveAutosave(json: String): Boolean { autosaveJson = json; return true }
    override fun loadAutosave(): String? = autosaveJson
}
