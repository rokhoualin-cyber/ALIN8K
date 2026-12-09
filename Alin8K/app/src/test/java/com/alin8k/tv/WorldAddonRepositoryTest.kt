package com.alin8k.tv

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldAddonRepositoryTest {
    @Test fun normalizesManifestEndpoint() {
        assertEquals("https://addons.example/manifest.json", WorldAddonRepository.manifestUrl("https://addons.example/"))
        assertEquals("https://addons.example/manifest.json", WorldAddonRepository.manifestUrl("https://addons.example/manifest.json"))
    }

    @Test fun parsesManifestCatalogDefinitions() {
        val manifest = WorldAddonRepository.parseManifest("https://addons.example/manifest.json",
            JSONObject("""{"id":"org.example.catalog","name":"Example","version":"1.0.0","resources":["catalog",{"name":"stream"}],"types":["movie","series"],"catalogs":[{"type":"movie","id":"popular","name":"Popular"}]}"""))
        assertEquals("Example", manifest.name)
        assertEquals(1, manifest.catalogs.size)
        assertEquals("movie", manifest.catalogs.single().type)
        assertEquals("popular", manifest.catalogs.single().id)
        assertEquals(listOf("catalog", "stream"), manifest.resources)
        assertEquals(listOf("movie", "series"), manifest.types)
    }

    @Test fun rejectsNonHttpAndEmbeddedCredentials() {
        assertTrue(runCatching { WorldAddonRepository.manifestUrl("file:///tmp/addon") }.isFailure)
        assertTrue(runCatching { WorldAddonRepository.manifestUrl("https://user:pass@addons.example") }.isFailure)
    }
}
