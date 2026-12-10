package com.alin8k.tv

import java.net.URL
import java.util.Locale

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
            val key = decodeQueryKey(pair.substringBefore('='))
            key.lowercase(Locale.ROOT) in credentialKeys
        }
    }

    // Decode ASCII percent-escapes without URLDecoder, whose Android API overload
    // is newer than the app's minSdk (23). Credential parameter names are ASCII.
    private fun decodeQueryKey(value: String): String = buildString {
        var index = 0
        while (index < value.length) {
            val current = value[index]
            if (current == '%' && index + 2 < value.length) {
                val decoded = value.substring(index + 1, index + 3).toIntOrNull(16)
                if (decoded != null) {
                    append(decoded.toChar())
                    index += 3
                    continue
                }
            }
            append(if (current == '+') ' ' else current)
            index++
        }
    }
}
