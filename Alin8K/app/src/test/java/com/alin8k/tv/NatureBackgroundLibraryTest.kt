package com.alin8k.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NatureBackgroundLibraryTest {
    @Test
    fun libraryContainsFiveGroupsOfTenUniqueNatureBackgrounds() {
        assertEquals(50, NatureBackgroundLibrary.all.size)
        assertEquals(50, NatureBackgroundLibrary.all.map { it.url }.distinct().size)
        assertEquals(5, NatureBackgroundLibrary.groups.size)
        NatureBackgroundLibrary.groups.values.forEach { assertEquals(10, it.size) }
    }

    @Test
    fun everyBackgroundUsesAnHttpsImageUrl() {
        assertTrue(NatureBackgroundLibrary.all.all { it.url.startsWith("https://") })
    }
}
