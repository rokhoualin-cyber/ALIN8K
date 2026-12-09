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

    @Test fun parsesSeriesEpisodesAndOrdersThemBySeasonAndEpisode() {
        val meta = WorldAddonMeta("series-1", "series", "Example Series", null, null, null)
        val detail = WorldAddonRepository.parseMetaDetail(meta, JSONObject("""{
            "meta": {
                "id": "series-1",
                "type": "series",
                "name": "Example Series",
                "videos": [
                    {"id":"s2e1","title":"Second season opener","season":2,"episode":1},
                    {"id":"s1e2","title":"Episode two","season":1,"episode":2},
                    {"id":"s1e1","title":"Episode one","season":1,"episode":1}
                ]
            }
        }"""))
        assertEquals(3, detail.episodes.size)
        assertEquals(listOf(1, 1, 2), detail.episodes.map { it.season })
        assertEquals(listOf(1, 2, 1), detail.episodes.map { it.episode })
        assertEquals("s1e1", detail.episodes.first().id)
    }

    @Test fun rejectsNonHttpAndEmbeddedCredentials() {
        assertTrue(runCatching { WorldAddonRepository.manifestUrl("file:///tmp/addon") }.isFailure)
        assertTrue(runCatching { WorldAddonRepository.manifestUrl("https://user:pass@addons.example") }.isFailure)
    }
    @Test fun detailKeepsCatalogArtworkWhenProviderOmitsIt() {
        val meta = WorldAddonMeta(
            "movie-1", "movie", "Example Movie",
            "https://images.example/poster.jpg",
            "https://images.example/background.jpg",
            "Catalog description"
        )
        val detail = WorldAddonRepository.parseMetaDetail(
            meta,
            JSONObject("""{"meta":{"id":"","name":"","type":"","description":"Full description"}}""")
        )
        assertEquals("movie-1", detail.id)
        assertEquals("Example Movie", detail.name)
        assertEquals("movie", detail.type)
        assertEquals("https://images.example/poster.jpg", detail.poster)
        assertEquals("https://images.example/background.jpg", detail.background)
    }

    @Test fun seriesCanStartAtSeasonTwoWithoutLosingItsEpisodes() {
        val meta = WorldAddonMeta("series-2", "series", "Later Series", null, null, null)
        val detail = WorldAddonRepository.parseMetaDetail(meta, JSONObject("""{
            "meta": {
                "videos": [
                    {"id":"s2e2","title":"Episode 2","season":2,"episode":2},
                    {"id":"s2e1","title":"Episode 1","season":2,"episode":1}
                ]
            }
        }"""))
        assertEquals(listOf(2), detail.episodes.map { it.season }.distinct())
        assertEquals("s2e1", detail.episodes.first().id)
    }

    @Test fun rejectsCredentialsInQueryStrings() {
        assertTrue(UrlCredentialPolicy.hasEmbeddedCredentials("https://addons.example/manifest.json?username=user"))
        assertTrue(UrlCredentialPolicy.hasEmbeddedCredentials("https://addons.example/manifest.json?pass=secret"))
        assertTrue(UrlCredentialPolicy.hasEmbeddedCredentials("https://addons.example/manifest.json?access_token=secret"))
        assertTrue(UrlCredentialPolicy.hasEmbeddedCredentials("https://addons.example/manifest.json?user%6Eame=user"))
        assertTrue(!UrlCredentialPolicy.hasEmbeddedCredentials("https://addons.example/manifest.json?category=movies"))
        assertTrue(!UrlCredentialPolicy.hasEmbeddedCredentials("https://addons.example/manifest.json"))
    }

    @Test fun exposesDeclaredCapabilitiesAndKeepsLegacyManifestCompatibility() {
        val declared = WorldAddonRepository.parseManifest(
            "https://addons.example/manifest.json",
            JSONObject("""{"id":"org.example","name":"Example","resources":["catalog","meta"]}""")
        )
        assertTrue(declared.supportsResource("catalog"))
        assertTrue(declared.supportsResource("meta"))
        assertTrue(!declared.supportsResource("stream"))
        val legacy = WorldAddonRepository.parseManifest(
            "https://legacy.example/manifest.json",
            JSONObject("""{"id":"org.legacy","name":"Legacy"}""")
        )
        assertTrue(legacy.supportsResource("stream"))
    }

}
