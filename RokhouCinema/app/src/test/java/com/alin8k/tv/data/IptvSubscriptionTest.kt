package com.alin8k.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IptvSubscriptionTest {
    @Test
    fun validXtreamCredentialsAreAccepted() {
        val item = IptvSubscription(
            name = "Maison",
            protocol = IptvProtocol.XTREAM,
            serverUrl = "https://provider.example:8080",
            username = "client",
            password = "secret"
        )
        assertEquals(ValidationResult.Valid, item.validate())
    }

    @Test
    fun xtreamRequiresUsernameAndPassword() {
        val item = IptvSubscription(
            name = "Maison",
            protocol = IptvProtocol.XTREAM,
            serverUrl = "https://provider.example"
        )
        assertTrue(item.validate() is ValidationResult.Invalid)
    }

    @Test
    fun stalkerRequiresValidMacAddress() {
        val valid = IptvSubscription(
            name = "Portail",
            protocol = IptvProtocol.STALKER,
            serverUrl = "http://portal.example/c",
            macAddress = "00:1A:79:12:34:56"
        )
        val invalid = valid.copy(macAddress = "not-a-mac")
        assertEquals(ValidationResult.Valid, valid.validate())
        assertTrue(invalid.validate() is ValidationResult.Invalid)
    }

    @Test
    fun m3uAndM3u8RequireHttpPlaylistUrl() {
        val valid = IptvSubscription(
            name = "Playlist",
            protocol = IptvProtocol.M3U,
            playlistUrl = "https://cdn.example/list.m3u"
        )
        val invalid = valid.copy(playlistUrl = "file:///storage/list.m3u")
        assertEquals(ValidationResult.Valid, valid.validate())
        assertTrue(invalid.validate() is ValidationResult.Invalid)
        assertEquals(
            ValidationResult.Valid,
            valid.copy(protocol = IptvProtocol.M3U8).validate()
        )
    }

    @Test
    fun serverUrlCannotEmbedCredentials() {
        val item = IptvSubscription(
            name = "Compte",
            protocol = IptvProtocol.XTREAM,
            serverUrl = "https://user:pass@provider.example",
            username = "client",
            password = "secret"
        )
        assertTrue(item.validate() is ValidationResult.Invalid)
    }
}
