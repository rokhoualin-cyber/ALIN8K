package com.alin8k.tv

import fi.iki.elonen.NanoHTTPD
import java.net.NetworkInterface
import java.security.SecureRandom
import android.util.Base64

data class PhoneSubscription(
    val name: String,
    val type: String,
    val address: String,
    val username: String,
    val password: String
)

/** Short-lived, token-protected pairing session for local Wi-Fi subscription transfer. */
class PhoneSubscriptionServer : NanoHTTPD("0.0.0.0", 8765) {
    private val pending = ArrayDeque<PhoneSubscription>()
    private val lock = Any()
    private val random = SecureRandom()
    private var activeToken: String? = null
    private var expiresAt: Long = 0L

    fun newPairingUrl(): String? {
        val ip = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { !it.isLoopbackAddress && it is java.net.Inet4Address && it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull() ?: return null
        val token = synchronized(lock) {
            val bytes = ByteArray(32).also(random::nextBytes)
            Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
                .also {
                    activeToken = it
                    expiresAt = System.currentTimeMillis() + 10 * 60 * 1000L
                }
        }
        return "http://$ip:8765/?token=$token"
    }

    fun takePending(): PhoneSubscription? = synchronized(lock) {
        if (pending.isEmpty()) null else pending.removeFirst()
    }

    private fun tokenIsValid(candidate: String?): Boolean = synchronized(lock) {
        candidate != null && candidate == activeToken && System.currentTimeMillis() < expiresAt
    }


    override fun serve(session: IHTTPSession): Response {
        val token = session.parameters["token"]?.firstOrNull()
        if (!tokenIsValid(token)) {
            return newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain", "Pairing code expired or invalid")
        }

        if (session.method == Method.GET && session.uri == "/") {
            val page = """
                <!doctype html><html lang="fr"><meta name="viewport" content="width=device-width,initial-scale=1">
                <meta charset="utf-8"><title>ROKHOU • Ajouter un abonnement</title>
                <style>
                *{box-sizing:border-box}body{margin:0;background:#080d20;color:#fff;font:16px Arial;padding:22px}
                main{max-width:520px;margin:24px auto;background:#141b35;padding:24px;border-radius:20px}
                h2{color:#e7c66a}label{display:block;margin:14px 0 6px;color:#c5cce0}
                input,select{width:100%;padding:14px;border-radius:10px;border:1px solid #455276;background:#0b1228;color:white;font-size:16px}
                button{margin-top:22px;width:100%;padding:15px;border:0;border-radius:10px;background:#e7c66a;color:#17130a;font-weight:bold;font-size:16px}
                small{color:#aab4d0;line-height:1.5}
                </style><main><h2>ROKHOU — Ajouter un abonnement</h2>
                <small>Ajoutez un abonnement depuis un téléphone connecté au même réseau Wi-Fi que le téléviseur. Le code reste valable 10 minutes et peut recevoir plusieurs abonnements. Cette page permet uniquement l'ajout.</small>
                <form method="post" action="/submit?token=$token">
                <label>Nom de l’abonnement</label><input name="name" required maxlength="80" placeholder="Mon abonnement">
                <label>Format</label><select name="type"><option value="Xtream">Xtream Codes</option><option value="Stalker">Stalker Portal</option><option value="M3U">M3U</option><option value="M3U8">M3U8</option></select>
                <label>Adresse du serveur / URL M3U / portail</label><input name="address" required maxlength="2048" placeholder="http://serveur:port">
                <label>Nom d’utilisateur / MAC (si nécessaire)</label><input name="username" maxlength="256">
                <label>Mot de passe</label><input name="password" type="password" maxlength="256">
                <button type="submit">Envoyer vers le téléviseur</button></form></main></html>
            """.trimIndent()
            return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", page)
        }

        if (session.method == Method.POST && session.uri == "/submit") {
            return try {
                val contentLength = session.headers["content-length"]?.toLongOrNull() ?: 0L
                if (contentLength > 16_384L) {
                    return newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "Request too large")
                }
                val files = HashMap<String, String>()
                session.parseBody(files)
                val post = session.parameters
                fun value(key: String, max: Int) = post[key]?.firstOrNull()?.trim().orEmpty().take(max)
                val name = value("name", 80)
                val type = value("type", 16)
                val address = value("address", 2048)
                val username = value("username", 256)
                val password = value("password", 256)
                if (name.isBlank() || address.isBlank()) {
                    newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "Name and address are required")
                } else if (type !in setOf("Xtream", "M3U", "M3U8", "Stalker")) {
                    newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "Unsupported subscription type")
                } else if (type == "Xtream" && (username.isBlank() || password.isBlank())) {
                    newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "Xtream username and password are required")
                } else if (type == "Stalker" && username.isBlank()) {
                    newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "Stalker MAC is required")
                } else if (!tokenIsValid(token)) {
                    newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain", "Pairing code expired")
                } else {
                    val storedType = if (type == "M3U8") "M3U" else type
                    val accepted = synchronized(lock) {
                        if (pending.size >= 20) false
                        else { pending.addLast(PhoneSubscription(name, storedType, address, username, password)); true }
                    }
                    if (!accepted) return newFixedLengthResponse(Response.Status.SERVICE_UNAVAILABLE, "text/plain", "TV queue is full. Please try again shortly.")
                    newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8",
                        "<meta name='viewport' content='width=device-width'><body style='background:#080d20;color:white;font:20px Arial;text-align:center;padding:50px'><h2>تم الإرسال بنجاح ✓</h2><p>ارجع إلى تلفازك، سيظهر الاشتراك في ROKHOU.</p></body>")
                }
            } catch (_: Exception) {
                newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", "Could not receive subscription")
            }
        } else {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Not found")
        }
    }
}
