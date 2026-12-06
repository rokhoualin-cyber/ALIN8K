package com.alin8k.tv

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class MediaMetadata(
    val title: String,
    val synopsis: String,
    val director: String,
    val cast: List<String>,
    val genre: String,
    val country: String,
    val duration: String,
    val rating: String?,
    val year: String?,
    val trailerUrl: String?,
    val backdropUrl: String?
)

/** Reads richer film and series credits from the user's own Xtream provider. */
object MediaMetadataRepository {
    fun fromChannel(channel: TvChannel) = MediaMetadata(
        title = channel.groupName ?: channel.name,
        synopsis = channel.synopsis,
        director = "",
        cast = emptyList(),
        genre = channel.category,
        country = "",
        duration = "",
        rating = channel.rating,
        year = channel.releaseYear,
        trailerUrl = null,
        backdropUrl = channel.logo
    )

    suspend fun load(source: Subscription?, channel: TvChannel): MediaMetadata = withContext(Dispatchers.IO) {
        val fallback = fromChannel(channel)
        if (source == null || !source.type.equals("Xtream", true)) return@withContext fallback
        val id = if (channel.mediaKind == "series_episode") channel.groupId else channel.contentId
        if (id.isNullOrBlank()) return@withContext fallback
        val server = Uri.parse(source.address.trim().trimEnd('/'))
        val base = "${server.scheme ?: "http"}://${server.encodedAuthority}"
        val user = URLEncoder.encode(source.username, "UTF-8")
        val password = URLEncoder.encode(source.password, "UTF-8")
        val action = if (channel.mediaKind == "series_episode") "get_series_info" else "get_vod_info"
        val idKey = if (channel.mediaKind == "series_episode") "series_id" else "vod_id"
        val endpoint = "$base/player_api.php?username=$user&password=$password&action=$action&$idKey=${URLEncoder.encode(id, "UTF-8")}"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 18000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "ROKHOU-Android")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("Media info HTTP $code")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(body)
            val info = root.optJSONObject("info") ?: root.optJSONObject("movie_data") ?: root
            val castValue = info.opt("cast") ?: info.opt("actors")
            val cast = when (castValue) {
                is JSONArray -> buildList {
                    for (i in 0 until castValue.length()) castValue.optString(i).trim()
                        .takeIf { it.isNotBlank() && it != "null" }?.let(::add)
                }
                is String -> castValue.split(',', ';', '|').map { it.trim() }.filter { it.isNotBlank() && it != "null" }
                else -> emptyList()
            }.distinct().take(30)
            val backdropValue = info.opt("backdrop_path")
            val backdrop = when (backdropValue) {
                is JSONArray -> backdropValue.optString(0)
                is String -> backdropValue
                else -> ""
            }.takeIf { it.startsWith("http", true) }
                ?: info.optString("movie_image").takeIf { it.startsWith("http", true) }
                ?: info.optString("cover_big").takeIf { it.startsWith("http", true) }
                ?: fallback.backdropUrl
            MediaMetadata(
                title = info.optString("name").takeIf { it.isNotBlank() && it != "null" } ?: fallback.title,
                synopsis = info.optString("plot").takeIf { it.isNotBlank() && it != "null" } ?: fallback.synopsis,
                director = info.optString("director").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                cast = cast,
                genre = info.optString("genre").takeIf { it.isNotBlank() && it != "null" } ?: fallback.genre,
                country = info.optString("country").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                duration = info.optString("duration").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                rating = info.optString("rating").takeIf { it.isNotBlank() && it != "null" } ?: fallback.rating,
                year = info.optString("releasedate").takeIf { it.isNotBlank() && it != "null" }?.take(4) ?: fallback.year,
                trailerUrl = info.optString("youtube_trailer").takeIf { it.isNotBlank() && it != "null" },
                backdropUrl = backdrop
            )
        } finally {
            connection.disconnect()
        }
    }
}
