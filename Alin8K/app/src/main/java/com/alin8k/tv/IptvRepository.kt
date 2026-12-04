package com.alin8k.tv

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Network access for user-provided IPTV sources the user is authorized to access. */
object IptvRepository {
    suspend fun load(subscription: Subscription): List<TvChannel> = withContext(Dispatchers.IO) {
        val sourceUrl = when (subscription.type) {
            "Xtream" -> buildString {
                append(subscription.address.trimEnd('/'))
                append("/get.php?username=").append(subscription.username.encodeURL())
                append("&password=").append(subscription.password.encodeURL())
                append("&type=m3u_plus&output=ts")
            }
            "M3U" -> subscription.address
            else -> throw IllegalArgumentException("مصادر Stalker Portal غير مدعومة بعد؛ استخدم M3U أو Xtream.")
        }
        val connection = (URL(sourceUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000; readTimeout = 25000; requestMethod = "GET"
            setRequestProperty("User-Agent", "ALIN8K IPTV/1.0")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("فشل الاتصال بالمصدر (HTTP $code)")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseM3u(body)
        } finally { connection.disconnect() }
    }

    suspend fun loadAll(subscription: Subscription): List<TvChannel> = withContext(Dispatchers.IO) {
        val live = load(subscription)
        if (subscription.type != "Xtream") return@withContext live
        val base = subscription.address.trimEnd('/')
        val auth = "username=${subscription.username.encodeURL()}&password=${subscription.password.encodeURL()}"
        val movies = runCatching {
            val json = getText("$base/player_api.php?$auth&action=get_vod_streams")
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val id = item.optString("stream_id")
                    if (id.isBlank() || id == "null") continue
                    val ext = item.optString("container_extension").ifBlank { "mp4" }
                    val name = item.optString("name").ifBlank { "فيلم" }
                    val logo = item.optString("stream_icon").takeIf { it.startsWith("http") }
                    val group = item.optString("category_name").ifBlank { "أفلام" }
                    add(TvChannel(name, "$base/movie/${subscription.username}/${subscription.password}/$id.$ext", "أفلام • $group", logo))
                }
            }
        }.getOrDefault(emptyList())
        val seriesEpisodes = runCatching {
            val seriesJson = JSONArray(getText("$base/player_api.php?$auth&action=get_series"))
            buildList {
                for (i in 0 until minOf(seriesJson.length(), 100)) {
                    val series = seriesJson.optJSONObject(i) ?: continue
                    val seriesId = series.optString("series_id")
                    if (seriesId.isBlank() || seriesId == "null") continue
                    val seriesName = series.optString("name").ifBlank { "مسلسل" }
                    val cover = series.optString("cover").takeIf { it.startsWith("http") }
                    val category = series.optString("category_name").ifBlank { "مسلسلات" }
                    val info = runCatching { JSONObject(getText("$base/player_api.php?$auth&action=get_series_info&series_id=$seriesId")) }.getOrNull() ?: continue
                    val episodes = info.optJSONObject("episodes") ?: continue
                    val seasonKeys = episodes.keys()
                    while (seasonKeys.hasNext()) {
                        val seasonKey = seasonKeys.next()
                        val season = episodes.optJSONArray(seasonKey) ?: continue
                        for (episodeIndex in 0 until season.length()) {
                            val episode = season.optJSONObject(episodeIndex) ?: continue
                            val episodeId = episode.optString("id").ifBlank { episode.optString("stream_id") }
                            if (episodeId.isBlank() || episodeId == "null") continue
                            val ext = episode.optString("container_extension").ifBlank { "mp4" }
                            val episodeTitle = episode.optString("title").ifBlank { "الحلقة " + (episodeIndex + 1) }
                            add(TvChannel(seriesName + " • " + episodeTitle, "$base/series/${subscription.username}/${subscription.password}/$episodeId.$ext", "مسلسلات • $category • موسم $seasonKey", cover))
                        }
                    }
                }
            }
        }.getOrDefault(emptyList())
        live + movies + seriesEpisodes
    }

    private fun getText(address: String): String {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 30000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "ALIN8K IPTV/1.0")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    fun parseM3u(text: String): List<TvChannel> {
        val result = mutableListOf<TvChannel>()
        var title = "قناة"; var logo: String? = null; var group = "عام"
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("#EXTINF", true) -> {
                    title = line.substringAfterLast(',').trim().ifBlank { "قناة" }
                    logo = Regex("tvg-logo=\"([^\"]*)\"", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
                    group = Regex("group-title=\"([^\"]*)\"", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1)?.takeIf { it.isNotBlank() } ?: "عام"
                }
                line.isNotBlank() && !line.startsWith("#") -> {
                    result += TvChannel(title, line, group, logo)
                    title = "قناة"; logo = null; group = "عام"
                }
            }
        }
        return result
    }
    private fun String.encodeURL() = java.net.URLEncoder.encode(this, "UTF-8")
}
data class TvChannel(val name: String, val url: String, val category: String = "عام", val logo: String? = null)
