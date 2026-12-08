package com.alin8k.tv

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

internal data class CloudflarePairingSession(
    val session: String,
    val receiver: String,
    val phoneUrl: String
)

internal class PairingSessionExpiredException : IOException("Pairing session expired")

/**
 * Internet-based phone-to-TV subscription transfer.
 * The phone receives only the single-use phone URL; the receiver token stays in TV memory.
 */
internal object CloudflarePairingClient {
    private const val BASE_URL = "https://rokhou-cinema-pairing.rokhoualin.workers.dev"

    fun createSession(): CloudflarePairingSession {
        val connection = (URL("$BASE_URL/api/session").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 12_000
            doOutput = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Cache-Control", "no-store")
        }
        try {
            connection.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("Pairing session HTTP $code")
            val payload = JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            val session = payload.optString("session")
            val receiver = payload.optString("receiver")
            val phoneUrl = payload.optString("phoneUrl")
            require(session.isNotBlank() && receiver.isNotBlank()) { "Invalid pairing response" }
            val parsedPhoneUrl = URL(phoneUrl)
            require(parsedPhoneUrl.protocol == "https" && parsedPhoneUrl.host == URL(BASE_URL).host) {
                "Untrusted pairing URL"
            }
            return CloudflarePairingSession(session, receiver, phoneUrl)
        } finally {
            connection.disconnect()
        }
    }

    /** Returns null while the phone has not submitted; returns the subscription once. */
    fun poll(session: String, receiver: String): PhoneSubscription? {
        val encodedSession = URLEncoder.encode(session, "UTF-8")
        val connection = (URL("$BASE_URL/api/poll?session=$encodedSession").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $receiver")
            setRequestProperty("Cache-Control", "no-store")
        }
        try {
            val code = connection.responseCode
            if (code == 410) throw PairingSessionExpiredException()
            if (code !in 200..299) throw IOException("Pairing poll HTTP $code")
            val payload = JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            if (payload.optBoolean("pending", false)) return null
            val item = payload.optJSONObject("subscription") ?: throw IOException("Missing subscription")
            val name = item.optString("name").trim()
            val type = item.optString("type").trim()
            val address = item.optString("address").trim()
            val username = item.optString("username")
            val password = item.optString("password")
            require(name.isNotBlank() && address.isNotBlank()) { "Invalid subscription payload" }
            require(type in setOf("Xtream", "Stalker", "M3U", "M3U8")) { "Unsupported subscription type" }
            return PhoneSubscription(name, if (type == "M3U8") "M3U" else type, address, username, password)
        } finally {
            connection.disconnect()
        }
    }
}
