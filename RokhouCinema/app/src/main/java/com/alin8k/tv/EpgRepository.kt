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
import org.xmlpull.v1.XmlPullParserFactory

data class EpgProgram(
    val title: String,
    val description: String,
    val startLabel: String,
    val endLabel: String,
    val startTimeMillis: Long? = null,
    val endTimeMillis: Long? = null
)

/** Reads provider EPG data from Xtream or an optional XMLTV feed. */
object EpgRepository {
    suspend fun shortPrograms(source: Subscription, channel: TvChannel): List<EpgProgram> =
        withContext(Dispatchers.IO) {
            if (source.xmltvUrl.isNotBlank()) return@withContext xmltvPrograms(source.xmltvUrl, channel)
            require(source.type.equals("Xtream", true)) {
                "أضف رابط XMLTV لهذا الاشتراك أو استخدم مصدر Xtream."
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
                        val startMillis = start?.let { if (it > 100000000000L) it else it * 1000L }
                        val endMillis = end?.let { if (it > 100000000000L) it else it * 1000L }
                        add(EpgProgram(
                            title = title,
                            description = item.optString("description").takeIf { it != "null" }.orEmpty(),
                            startLabel = startMillis?.let { clock.format(Date(it)) }
                                ?: item.optString("start").take(16),
                            endLabel = endMillis?.let { clock.format(Date(it)) }
                                ?: item.optString("end").take(16),
                            startTimeMillis = startMillis,
                            endTimeMillis = endMillis
                        ))
                    }
                } .sortedBy { it.startTimeMillis ?: Long.MAX_VALUE }
            } finally {
                connection.disconnect()
            }
        }

    private fun xmltvPrograms(feedUrl: String, channel: TvChannel): List<EpgProgram> {
        val channelId = channel.tvgId?.trim().orEmpty()
        require(channelId.isNotBlank()) { "هذه القناة لا تحتوي على tvg-id في قائمة M3U." }
        val connection = (URL(feedUrl.trim()).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 30000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/xml, text/xml, */*")
            setRequestProperty("User-Agent", "ROKHOU-Android")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("XMLTV HTTP $code")
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
            connection.inputStream.use { parser.setInput(it, null) }
            var event = parser.eventType
            var programmeChannel = ""
            var startValue = ""
            var stopValue = ""
            var title = ""
            var description = ""
            val results = mutableListOf<EpgProgram>()
            while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT && results.size < 30) {
                when (event) {
                    org.xmlpull.v1.XmlPullParser.START_TAG -> when (parser.name.lowercase(Locale.ROOT)) {
                        "programme" -> {
                            programmeChannel = parser.getAttributeValue(null, "channel").orEmpty()
                            startValue = parser.getAttributeValue(null, "start").orEmpty()
                            stopValue = parser.getAttributeValue(null, "stop").orEmpty()
                            title = ""
                            description = ""
                        }
                        "title" -> if (programmeChannel == channelId) title = parser.nextText().trim()
                        "desc" -> if (programmeChannel == channelId) description = parser.nextText().trim()
                    }
                    org.xmlpull.v1.XmlPullParser.END_TAG -> if (parser.name.equals("programme", true) &&
                        programmeChannel == channelId && title.isNotBlank()) {
                        results.add(EpgProgram(
                            title, description, xmltvClock(startValue), xmltvClock(stopValue),
                            xmltvMillis(startValue), xmltvMillis(stopValue)
                        ))
                    }
                }
                event = parser.next()
            }
            return results.sortedBy { it.startTimeMillis ?: Long.MAX_VALUE }
        } finally {
            connection.disconnect()
        }
    }

    private fun xmltvMillis(value: String): Long? {
        val trimmed = value.trim()
        if (trimmed.isBlank()) return null
        val normalized = if (Regex("[+-]\\d{4}$").containsMatchIn(trimmed)) trimmed else "$trimmed +0000"
        return runCatching { SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).parse(normalized)?.time }.getOrNull()
    }

    private fun xmltvClock(value: String): String {
        val parsed = xmltvMillis(value) ?: return "--:--"
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(parsed))
    }
}
