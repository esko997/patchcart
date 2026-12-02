package org.patchcart.core

/**
 * Platform-independent patch slot persistence (implemented on Android via app filesDir/patches/).
 */
interface PatchStorage {
    fun saveSlot(slot: Int, json: String): Boolean
    fun loadSlot(slot: Int): String?
    fun slotExists(slot: Int): Boolean
}

object MemoryPatchStorage : PatchStorage {
    private val map = HashMap<Int, String>()
    override fun saveSlot(slot: Int, json: String): Boolean { map[slot] = json; return true }
    override fun loadSlot(slot: Int): String? = map[slot]
    override fun slotExists(slot: Int): Boolean = map.containsKey(slot)
}
