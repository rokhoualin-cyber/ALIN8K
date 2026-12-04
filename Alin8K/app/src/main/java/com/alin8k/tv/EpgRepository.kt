package com.alin8k.tv

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class EpgProgram(
    val title: String,
    val description: String,
    val startLabel: String,
    val endLabel: String
)

/** Reads the short EPG supplied by an authorized Xtream provider. */
object EpgRepository {
    suspend fun shortPrograms(source: Subscription, channel: TvChannel): List<EpgProgram> =
        withContext(Dispatchers.IO) {
            require(source.type.equals("Xtream", true)) {
                "دليل البرامج متاح حالياً لمصادر Xtream."
            }
            val streamId = Regex("/(\\d+)(?:\\.[A-Za-z0-9]+)?(?:$|[?])")
                .find(Uri.parse(channel.url).encodedPath.orEmpty())?.groupValues?.get(1)
                ?: throw IllegalStateException("لم يتم العثور على رقم القناة لدى المزوّد.")
            val baseUri = Uri.parse(source.address.trim().trimEnd('/'))
            val base = "${baseUri.scheme ?: "http"}://${baseUri.encodedAuthority}"
            val user = URLEncoder.encode(source.username, "UTF-8")
            val password = URLEncoder.encode(source.password, "UTF-8")
            val endpoint = "$base/player_api.php?username=$user&password=$password&action=get_short_epg&stream_id=$streamId&limit=10"
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 20000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "ROKHOU-Android")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw IllegalStateException("EPG HTTP $code")
                val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val root = org.json.JSONObject(body)
                val entries = root.optJSONArray("epg_list")
                    ?: root.optJSONObject("js")?.optJSONArray("epg_list")
                    ?: root.optJSONArray("data")
                    ?: JSONArray()
                val clock = SimpleDateFormat("HH:mm", Locale.getDefault())
                buildList {
                    for (index in 0 until entries.length()) {
                        val item = entries.optJSONObject(index) ?: continue
                        val title = item.optString("title").ifBlank { item.optString("name") }
                        if (title.isBlank()) continue
                        val start = item.optString("start_timestamp").toLongOrNull()
                            ?: item.optString("start").toLongOrNull()
                        val end = item.optString("stop_timestamp").toLongOrNull()
                            ?: item.optString("end_timestamp").toLongOrNull()
                            ?: item.optString("stop").toLongOrNull()
                        add(EpgProgram(
                            title = title,
                            description = item.optString("description").takeIf { it != "null" }.orEmpty(),
                            startLabel = start?.let { clock.format(Date(if (it > 100000000000L) it else it * 1000)) }
                                ?: item.optString("start").take(16),
                            endLabel = end?.let { clock.format(Date(if (it > 100000000000L) it else it * 1000)) }
                                ?: item.optString("end").take(16)
                        ))
                    }
                }
            } finally {
                connection.disconnect()
            }
        }
}
