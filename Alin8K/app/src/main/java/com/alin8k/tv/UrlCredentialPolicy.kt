package com.alin8k.tv

import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** Rejects authentication material embedded in user-supplied public source URLs. */
object UrlCredentialPolicy {
    private val credentialKeys = setOf(
        "username", "user", "password", "pass", "pwd", "token",
        "access_token", "auth", "authorization", "api_key", "apikey", "mac"
    )

    fun hasEmbeddedCredentials(address: String): Boolean {
        val parsed = runCatching { URL(address.trim()) }.getOrNull() ?: return false
        if (!parsed.userInfo.isNullOrBlank()) return true
        return parsed.query.orEmpty().split('&').any { pair ->
            val key = pair.substringBefore('=')
            URLDecoder.decode(key, StandardCharsets.UTF_8).lowercase() in credentialKeys
        }
    }
}
