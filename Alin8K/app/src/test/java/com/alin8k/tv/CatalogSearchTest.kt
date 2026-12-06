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
        val film = TvChannel(name = "رحلة إلى الفضاء", category = "أفلام عربية", mediaKind = "live")
        assertTrue(channelMatchesSection(film, "Films"))
    }

    @Test
    fun arabicCountryBouquetsAreRecognized() {
        val algerian = TvChannel(name = "القناة الأولى", category = "الجزائر", mediaKind = "live")
        assertEquals("🇩🇿 Algérie", channelCountry(algerian))
    }

    @Test
    fun kidsModeRecognizesArabicAdultLabels() {
        val adult = TvChannel(name = "قناة خاصة", category = "محتوى للكبار", mediaKind = "live")
        val family = TvChannel(name = "قناة العائلة", category = "عام", mediaKind = "live")
        assertTrue(isAdultContent(adult))
        assertFalse(isAdultContent(family))
    }
}
