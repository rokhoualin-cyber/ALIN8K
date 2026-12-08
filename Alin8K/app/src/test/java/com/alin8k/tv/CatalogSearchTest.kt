package com.alin8k.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSearchTest {
    @Test
    fun normalizationPreservesArabicAndLatinWords() {
        assertEquals("فيلم مغامرة action", normalizeCountryText("فيلم مغامرة • ACTION"))
    }

    @Test
    fun arabicGenreSearchExpandsSynonyms() {
        val terms = rokhSearchTerms("أكشن")
        assertTrue(terms.contains("اكشن"))
        assertTrue(terms.contains("action"))
        assertTrue(terms.contains("قتال"))
    }

    @Test
    fun arabicMovieCategoriesAreRecognized() {
        val film = TvChannel(name = "رحلة إلى الفضاء", url = "https://example.test/film", category = "أفلام عربية", mediaKind = "live")
        assertTrue(channelMatchesSection(film, "Films"))
    }

    @Test
    fun arabicCountryBouquetsAreRecognized() {
        val algerian = TvChannel(name = "القناة الأولى", url = "https://example.test/dz", category = "الجزائر", mediaKind = "live")
        assertEquals("🇩🇿 Algérie", channelCountry(algerian))
    }

    @Test
    fun kidsModeRecognizesArabicAdultLabels() {
        val adult = TvChannel(name = "قناة خاصة", url = "https://example.test/adult", category = "محتوى للكبار", mediaKind = "live")
        val family = TvChannel(name = "قناة العائلة", url = "https://example.test/family", category = "عام", mediaKind = "live")
        assertTrue(isAdultContent(adult))
        assertFalse(isAdultContent(family))
    }

    @Test
    fun adultChannelDetectionCoversEnglishAndFrenchLabels() {
        val adultLabels = listOf("Adult TV", "Canal Erotique", "Hentai Zone", "NSFW")
        adultLabels.forEach { label ->
            assertTrue(label, isAdultContent(TvChannel(name = label, url = "https://example.test/$label")))
        }
    }

    @Test
    fun adultChannelDetectionDoesNotBlockOrdinaryNamesContaining18() {
        val ordinary = TvChannel(name = "Canal 18e édition", url = "https://example.test/ordinary", category = "Famille")
        assertFalse(isAdultContent(ordinary))
    }


    @Test
    fun adultChannelProtectionFiltersFavoritesAndHistoryWhenKidsModeIsOff() {
        val adult = TvChannel(name = "Adult TV", url = "https://example.test/adult")
        val family = TvChannel(name = "Family News", url = "https://example.test/family")
        val savedItems = listOf(adult, family)

        assertEquals(listOf(family), filterAdultChannels(savedItems, hideAdultChannels = true))
        assertEquals(savedItems, filterAdultChannels(savedItems, hideAdultChannels = false))
    }

    @Test
    fun m3uParserKeepsQuotedMetadataAndCommasInChannelNames() {
        val playlist = """
            #EXTM3U
            #EXTINF:-1 tvg-id="dz.one" tvg-name="Canal 1" tvg-logo="https://example.test/logo.png" group-title="Algérie, HD",Canal 1, HD
            https://example.test/live/1
        """.trimIndent()

        val channel = IptvRepository.parseM3u(playlist).single()
        assertEquals("Canal 1, HD", channel.name)
        assertEquals("Algérie, HD", channel.category)
        assertEquals("dz.one", channel.tvgId)
        assertEquals("https://example.test/logo.png", channel.logo)
        assertEquals("live", channel.mediaKind)
    }

    @Test
    fun m3uParserClassifiesMoviesAndSeriesEpisodes() {
        val playlist = """
            #EXTM3U
            #EXTINF:-1 group-title="Movies",A Great Film
            https://example.test/movie/1
            #EXTINF:-1 group-title="Series",Show Name • S01E01
            https://example.test/series/1
        """.trimIndent()

        val channels = IptvRepository.parseM3u(playlist)
        assertEquals(listOf("movie", "series_episode"), channels.map { it.mediaKind })
        assertEquals("Show Name", channels[1].groupName)
        assertEquals("S01E01", channels[1].episodeTitle)
    }

    @Test
    fun m3uParserRejectsNonPlaylistResponses() {
        val failure = runCatching { IptvRepository.parseM3u("Not an IPTV playlist") }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
    }

}
