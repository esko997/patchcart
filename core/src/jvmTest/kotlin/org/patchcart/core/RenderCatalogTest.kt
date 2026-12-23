package org.patchcart.core

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Test

/** Export exactly the patches the app shares. The native job checks their actual audio. */
class RenderCatalogTest {
    @Test fun allCatalogEntriesRoundTrip() {
        val entries = buildJsonArray {
            fun entry(group: String, name: String, patch: PatchDocument) {
                val session = RackSession(NullDspBridge, MemoryPatchStorage, patch)
                val json = session.toJson()
                val decoded = Json.decodeFromString<PatchDocument>(json)
                assertEquals(name, patch.name, decoded.name)
                assertEquals(name, patch.cables, decoded.cables)
                assertEquals(name, patch.modules, decoded.modules)
                add(buildJsonObject {
                    put("group", group)
                    put("name", name)
                    put("patch", Json.parseToJsonElement(json))
                })
            }
            for ((name, build) in PatchDocument.FACTORY_PRESETS) entry("factory", name, build())
            for (preset in PatchDocument.FEATURED_PRESETS) entry("featured", preset.name, preset.build())
            for (system in PatchDocument.PREBUILT_SYSTEMS) entry("system", system.name, system.build())
        }
        System.getProperty("patchcart.catalog")?.let { File(it).writeText(entries.toString()) }
    }
}
