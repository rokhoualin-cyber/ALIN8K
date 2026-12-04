package com.alin8k.tv

import fi.iki.elonen.NanoHTTPD
import java.net.NetworkInterface
import java.util.UUID

data class PhoneSubscription(
    val name: String,
    val type: String,
    val address: String,
    val username: String,
    val password: String
)

class PhoneSubscriptionServer : NanoHTTPD("0.0.0.0", 8765) {
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val pending = ArrayDeque<PhoneSubscription>()
    private val lock = Any()

    fun pairingUrl(): String? {
        val ip = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { !it.isLoopbackAddress && it is java.net.Inet4Address && it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull() ?: return null
        return "http://$ip:8765/?token=$token"
    }

    fun takePending(): PhoneSubscription? = synchronized(lock) {
        if (pending.isEmpty()) null else pending.removeFirst()
    }

    override fun serve(session: IHTTPSession): Response {
        val params = session.parameters
        if (params["token"]?.firstOrNull() != token) {
            return newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain", "Invalid pairing code")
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
                <small>Entrez les informations de votre fournisseur IPTV. Elles seront envoyées directement à votre téléviseur sur le réseau Wi-Fi local.</small>
                <form method="post" action="/submit?token=$token">
                <label>Nom de l’abonnement</label><input name="name" required placeholder="Mon abonnement">
                <label>Format</label><select name="type"><option>Xtream</option><option>M3U</option><option>Stalker</option></select>
                <label>Adresse du serveur / URL M3U / portail</label><input name="address" required placeholder="http://serveur:port">
                <label>Nom d’utilisateur / MAC (si nécessaire)</label><input name="username">
                <label>Mot de passe</label><input name="password" type="password">
                <button type="submit">Envoyer vers le téléviseur</button></form></main></html>
            """.trimIndent()
            return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", page)
        }
        if (session.method == Method.POST && session.uri == "/submit") {
            return try {
                val files = HashMap<String, String>()
                session.parseBody(files)
                val post = session.parameters
                fun value(key: String) = post[key]?.firstOrNull()?.trim().orEmpty()
                val name = value("name")
                val type = value("type")
                val address = value("address")
                val username = value("username")
                val password = value("password")
                if (name.isBlank() || address.isBlank()) {
                    newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "Name and address are required")
                } else if (type == "Xtream" && (username.isBlank() || password.isBlank())) {
                    newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "Xtream username and password are required")
                } else if (type == "Stalker" && username.isBlank()) {
                    newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "Stalker MAC is required")
                } else {
                    synchronized(lock) { pending.addLast(PhoneSubscription(name, type, address, username, password)) }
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