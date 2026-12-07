package com.alin8k.tv

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class CloudPairingSession(
    val session: String,
    val receiver: String,
    val expires: Long,
    val phoneUrl: String
)

object CloudPairingClient {
    private fun base(value: String): String = value.trim().trimEnd('/').also {
        require(it.startsWith("https://", ignoreCase = true)) { "L’URL Cloudflare doit commencer par https://" }
    }

    fun createSession(workerUrl: String): CloudPairingSession {
        val connection = (URL(base(workerUrl) + "/api/session").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12_000
            readTimeout = 12_000
            doOutput = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            val code = connection.responseCode
            val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            check(code in 200..299) { "Création du QR impossible (HTTP $code)" }
            val json = JSONObject(body)
            return CloudPairingSession(
                session = json.getString("session"),
                receiver = json.getString("receiver"),
                expires = json.getLong("expires"),
                phoneUrl = json.getString("phoneUrl")
            )
        } finally {
            connection.disconnect()
        }
    }

    /** Returns null while waiting, and the one-time subscription when the phone submits it. */
    fun poll(workerUrl: String, session: CloudPairingSession): PhoneSubscription? {
        val endpoint = base(workerUrl) + "/api/poll?session=" +
            java.net.URLEncoder.encode(session.session, "UTF-8")
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer ${session.receiver}")
        }
        try {
            val code = connection.responseCode
            val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            check(code in 200..299) {
                if (code == 410) "Le code QR a expiré. Créez-en un nouveau."
                else "Réception impossible (HTTP $code)"
            }
            val json = JSONObject(body)
            if (json.optBoolean("pending", false)) return null
            check(json.optBoolean("pending", true).not()) { "Réponse de transfert invalide" }
            val item = json.getJSONObject("subscription")
            return PhoneSubscription(
                name = item.getString("name"),
                type = item.getString("type"),
                address = item.getString("address"),
                username = item.optString("username"),
                password = item.optString("password")
            )
        } finally {
            connection.disconnect()
        }
    }
}
