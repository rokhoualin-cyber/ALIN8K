package com.alin8k.tv

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

internal data class RemotePairingSession(
    val sessionId: String,
    val receiverToken: String,
    val phoneUrl: String,
    val expiresAt: Long
)

internal object RemotePairingClient {
    private const val BASE_URL = "https://rokhou-cinema-pairing.rokhoualin.workers.dev"
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 20_000

    suspend fun createSession(): RemotePairingSession = withContext(Dispatchers.IO) {
        val response = request("/api/session", "POST")
        val session = response.optString("session")
        val receiver = response.optString("receiver")
        val phoneUrl = response.optString("phoneUrl")
        val expires = response.optLong("expires")
        val parsed = runCatching { URL(phoneUrl) }.getOrNull()
        if (session.isBlank() || receiver.isBlank() || expires <= System.currentTimeMillis() ||
            parsed?.protocol != "https" || parsed.host != URL(BASE_URL).host) {
            throw IOException("Réponse de jumelage invalide.")
        }
        RemotePairingSession(session, receiver, phoneUrl, expires)
    }

    suspend fun poll(session: RemotePairingSession): Subscription? = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() >= session.expiresAt) {
            throw IOException("Le code QR a expiré. Créez un nouveau code.")
        }
        val encodedId = java.net.URLEncoder.encode(session.sessionId, Charsets.UTF_8.name())
        val result = request("/api/poll?session=$encodedId", "GET", session.receiverToken)
        if (result.optBoolean("pending", false)) return@withContext null
        val item = result.optJSONObject("subscription")
            ?: throw IOException("Réponse d'abonnement invalide.")
        val name = item.optString("name").trim()
        val type = item.optString("type").trim()
        val address = item.optString("address").trim()
        val username = item.optString("username")
        val password = item.optString("password")
        if (name.isBlank() || address.isBlank() || type !in setOf("Xtream", "Stalker", "M3U")) {
            throw IOException("Les données de l'abonnement sont incomplètes.")
        }
        Subscription(
            id = 0,
            name = name,
            type = type,
            address = address,
            username = username,
            password = password,
            status = "Reçu depuis le téléphone • en attente de vérification"
        )
    }

    private fun request(path: String, method: String, bearer: String? = null): JSONObject {
        val connection = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
            if (bearer != null) setRequestProperty("Authorization", "Bearer $bearer")
            if (method == "POST") {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
            }
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching { JSONObject(body).optString("error") }.getOrNull()
                val detail = message?.takeIf { it.isNotBlank() }
                throw IOException(if (detail != null) "Service indisponible (HTTP $status) : $detail" else "Service indisponible (HTTP $status).")
            }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }
}
