package com.alin8k.tv

import android.net.Uri

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class WorldAddonCatalog(val type: String, val id: String, val name: String)
data class WorldAddonManifest(
    val id: String, val name: String, val version: String, val description: String,
    val baseUrl: String, val catalogs: List<WorldAddonCatalog>,
    val resources: List<String> = emptyList(), val types: List<String> = emptyList()
) {
    /** Older manifests may omit resources; keep their legacy endpoints usable. */
    fun supportsResource(resource: String): Boolean =
        resources.isEmpty() || resources.any { it.equals(resource, ignoreCase = true) }
}
data class WorldAddonMeta(val id: String, val type: String, val name: String, val poster: String?, val background: String?, val description: String?, val sourceBaseUrl: String? = null)
data class WorldAddonStream(val name: String, val title: String, val url: String, val subtitles: List<WorldAddonSubtitle> = emptyList())
data class WorldAddonSubtitle(val id: String, val url: String, val language: String)
data class WorldAddonEpisode(
    val id: String, val title: String, val season: Int, val episode: Int,
    val released: String?, val overview: String?
)
data class WorldAddonDetail(
    val id: String, val type: String, val name: String, val poster: String?,
    val background: String?, val description: String?, val releaseInfo: String?,
    val imdbRating: String?, val genres: List<String>, val runtime: String?,
    val episodes: List<WorldAddonEpisode> = emptyList()
)

/** Minimal Stremio-compatible client for add-on URLs explicitly supplied by the user. */
object WorldAddonRepository {
    fun manifestUrl(input: String): String {
        val clean = input.trim().trimEnd('/')
        val parsed = runCatching { URL(clean) }.getOrElse {
            throw IllegalArgumentException("L'adresse de l'add-on est invalide.", it)
        }
        require(parsed.protocol.equals("https", true) || parsed.protocol.equals("http", true)) {
            "L'adresse de l'add-on doit commencer par http:// ou https://."
        }
        val authority = clean.substringAfter("://", "").substringBefore('/').substringBefore('?').substringBefore('#')
        require(parsed.host.isNotBlank() && '@' !in authority &&
            !UrlCredentialPolicy.hasEmbeddedCredentials(clean)) {
            "Les identifiants intégrés dans l'URL ne sont pas acceptés."
        }
        return if (clean.endsWith("/manifest.json", true)) clean else "$clean/manifest.json"
    }

    fun parseManifest(inputUrl: String, json: JSONObject): WorldAddonManifest {
        val baseUrl = manifestUrl(inputUrl).removeSuffix("/manifest.json")
        val array = json.optJSONArray("catalogs") ?: JSONArray()
        val catalogs = buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val type = item.optString("type").trim()
                val id = item.optString("id").trim()
                if (type.isNotBlank() && id.isNotBlank()) add(WorldAddonCatalog(type, id, item.optString("name").ifBlank { id }))
            }
        }
        val resourcesJson = json.optJSONArray("resources") ?: JSONArray()
        val resources = buildList {
            for (i in 0 until resourcesJson.length()) {
                val value = resourcesJson.opt(i)
                val resource = when (value) {
                    is String -> value
                    is JSONObject -> value.optString("name")
                    else -> ""
                }.trim()
                if (resource.isNotBlank()) add(resource)
            }
        }.distinct()
        val typesJson = json.optJSONArray("types") ?: JSONArray()
        val types = buildList {
            for (i in 0 until typesJson.length()) {
                typesJson.optString(i).trim().takeIf { it.isNotBlank() }?.let(::add)
            }
        }.distinct()
        val id = json.optString("id").trim()
        val name = json.optString("name").trim()
        require(id.isNotBlank() && name.isNotBlank()) { "Le manifeste ne contient pas un identifiant et un nom valides." }
        return WorldAddonManifest(id, name, json.optString("version"), json.optString("description"), baseUrl, catalogs, resources, types)
    }

    suspend fun loadManifest(inputUrl: String): WorldAddonManifest = withContext(Dispatchers.IO) {
        val endpoint = manifestUrl(inputUrl)
        parseManifest(endpoint, getJson(endpoint))
    }

    suspend fun loadCatalog(addon: WorldAddonManifest, catalog: WorldAddonCatalog): List<WorldAddonMeta> = withContext(Dispatchers.IO) {
        val endpoint = addon.baseUrl + "/catalog/" + Uri.encode(catalog.type) + "/" + Uri.encode(catalog.id) + ".json"
        val array = getJson(endpoint).optJSONArray("metas") ?: JSONArray()
        buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val id = item.optString("id").trim()
                val name = item.optString("name").trim()
                if (id.isNotBlank() && name.isNotBlank()) add(WorldAddonMeta(
                    id, item.optString("type", catalog.type), name,
                    item.optString("poster").takeIf { it.startsWith("http", true) },
                    item.optString("background").takeIf { it.startsWith("http", true) },
                    item.optString("description").takeIf { it.isNotBlank() },
                    addon.baseUrl
                ))
            }
        }
    }

    suspend fun loadMeta(addon: WorldAddonManifest, meta: WorldAddonMeta): WorldAddonDetail = withContext(Dispatchers.IO) {
        val endpoint = addon.baseUrl + "/meta/" + Uri.encode(meta.type) + "/" + Uri.encode(meta.id) + ".json"
        parseMetaDetail(meta, getJson(endpoint))
    }

    fun parseMetaDetail(meta: WorldAddonMeta, response: JSONObject): WorldAddonDetail {
        val item = response.optJSONObject("meta")
            ?: throw IllegalStateException("La fiche détaillée est absente de la réponse de l'add-on.")
        val genresJson = item.optJSONArray("genres") ?: JSONArray()
        val genres = buildList {
            for (i in 0 until genresJson.length()) genresJson.optString(i).takeIf { it.isNotBlank() }?.let(::add)
        }
        val videos = item.optJSONArray("videos") ?: JSONArray()
        val episodes = buildList {
            for (index in 0 until videos.length()) {
                val video = videos.optJSONObject(index) ?: continue
                val episodeId = video.optString("id").trim()
                if (episodeId.isBlank()) continue
                add(WorldAddonEpisode(
                    id = episodeId,
                    title = video.optString("title").ifBlank { "Épisode ${video.optInt("episode", index + 1)}" },
                    season = video.optInt("season", 1).coerceAtLeast(1),
                    episode = video.optInt("episode", index + 1).coerceAtLeast(1),
                    released = video.optString("released").takeIf { it.isNotBlank() },
                    overview = video.optString("overview").takeIf { it.isNotBlank() }
                ))
            }
        }.sortedWith(compareBy<WorldAddonEpisode> { it.season }.thenBy { it.episode })
        return WorldAddonDetail(
            id = item.optString("id").ifBlank { meta.id },
            type = item.optString("type").ifBlank { meta.type },
            name = item.optString("name").ifBlank { meta.name },
            poster = item.optString("poster").takeIf { it.startsWith("http", true) } ?: meta.poster,
            background = item.optString("background").takeIf { it.startsWith("http", true) } ?: meta.background,
            description = item.optString("description").takeIf { it.isNotBlank() },
            releaseInfo = item.optString("releaseInfo").takeIf { it.isNotBlank() },
            imdbRating = item.optString("imdbRating").takeIf { it.isNotBlank() },
            genres = genres,
            runtime = item.optString("runtime").takeIf { it.isNotBlank() },
            episodes = episodes
        )
    }

    private fun isSupportedSubtitleUrl(value: String): Boolean {
        if (!value.startsWith("http://", true) && !value.startsWith("https://", true)) return false
        val extension = value.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase()
        return extension in setOf("vtt", "srt", "ttml")
    }

    suspend fun loadSubtitles(addon: WorldAddonManifest, meta: WorldAddonMeta): List<WorldAddonSubtitle> = withContext(Dispatchers.IO) {
        val endpoint = addon.baseUrl + "/subtitles/" + Uri.encode(meta.type) + "/" + Uri.encode(meta.id) + ".json"
        val array = getJson(endpoint).optJSONArray("subtitles") ?: JSONArray()
        buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val url = item.optString("url").takeIf(::isSupportedSubtitleUrl) ?: continue
                add(WorldAddonSubtitle(item.optString("id"), url, item.optString("lang").ifBlank { "und" }))
            }
        }
    }

    suspend fun loadStreams(addon: WorldAddonManifest, meta: WorldAddonMeta): List<WorldAddonStream> = withContext(Dispatchers.IO) {
        val endpoint = addon.baseUrl + "/stream/" + Uri.encode(meta.type) + "/" + Uri.encode(meta.id) + ".json"
        val array = getJson(endpoint).optJSONArray("streams") ?: JSONArray()
        buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val url = item.optString("url").takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) } ?: continue
                val subtitleArray = item.optJSONArray("subtitles") ?: JSONArray()
                val subtitles = buildList {
                    for (index in 0 until subtitleArray.length()) {
                        val subtitle = subtitleArray.optJSONObject(index) ?: continue
                        val subtitleUrl = subtitle.optString("url").takeIf(::isSupportedSubtitleUrl) ?: continue
                        add(WorldAddonSubtitle(subtitle.optString("id"), subtitleUrl,
                            subtitle.optString("lang").ifBlank { "und" }))
                    }
                }
                add(WorldAddonStream(item.optString("name").ifBlank { addon.name },
                    item.optString("title").ifBlank { meta.name }, url, subtitles))
            }
        }
    }

    private fun getJson(endpoint: String): JSONObject {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 18_000
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "ROKHOU-CINEMA/1.0")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("Add-on HTTP $code")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return JSONObject(body)
        } finally { connection.disconnect() }
    }
}
