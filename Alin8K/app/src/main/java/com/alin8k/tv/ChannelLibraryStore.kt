package com.alin8k.tv

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/** Stores favorites and viewing history in a separate local namespace for each user profile. */
class ChannelLibraryStore(context: Context, profileName: String = "Principal") {
    private val profileToken = Base64.encodeToString(profileName.toByteArray(Charsets.UTF_8),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    private val prefs = context.getSharedPreferences(
        if (profileName == "Principal") "alin8k_channel_library" else "alin8k_channel_library_$profileToken",
        Context.MODE_PRIVATE
    )

    fun loadFavorites(): List<TvChannel> = read("favorites")
    fun loadRecent(): List<TvChannel> = read("recent")

    fun saveFavorites(channels: List<TvChannel>) = write("favorites", channels)
    fun saveRecent(channels: List<TvChannel>) = write("recent", channels.take(50))

    private fun read(key: String): List<TvChannel> {
        return try {
            val array = JSONArray(prefs.getString(key, "[]") ?: "[]")
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    add(
                        TvChannel(
                            name = item.optString("name", "قناة"),
                            url = item.optString("url"),
                            category = item.optString("category", "عام"),
                            logo = item.optString("logo").takeIf { it.isNotBlank() && it != "null" },
                            sourceId = item.optInt("sourceId", 0),
                            mediaKind = item.optString("mediaKind", "live"),
                            contentId = item.optString("contentId").takeIf { it.isNotBlank() && it != "null" },
                            groupId = item.optString("groupId").takeIf { it.isNotBlank() && it != "null" },
                            groupName = item.optString("groupName").takeIf { it.isNotBlank() && it != "null" },
                            synopsis = item.optString("synopsis"),
                            rating = item.optString("rating").takeIf { it.isNotBlank() && it != "null" },
                            releaseYear = item.optString("releaseYear").takeIf { it.isNotBlank() && it != "null" },
                            seasonNumber = item.optString("seasonNumber").takeIf { it.isNotBlank() && it != "null" },
                            episodeTitle = item.optString("episodeTitle").takeIf { it.isNotBlank() && it != "null" }
                        )
                    )
                }
            }.filter { it.url.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun write(key: String, channels: List<TvChannel>) {
        val array = JSONArray()
        channels.distinctBy { it.url }.forEach { channel ->
            array.put(
                JSONObject().apply {
                    put("name", channel.name)
                    put("url", channel.url)
                    put("category", channel.category)
                    put("logo", channel.logo)
                    put("sourceId", channel.sourceId)
                    put("mediaKind", channel.mediaKind)
                    put("contentId", channel.contentId)
                    put("groupId", channel.groupId)
                    put("groupName", channel.groupName)
                    put("synopsis", channel.synopsis)
                    put("rating", channel.rating)
                    put("releaseYear", channel.releaseYear)
                    put("seasonNumber", channel.seasonNumber)
                    put("episodeTitle", channel.episodeTitle)
                }
            )
        }
        prefs.edit().putString(key, array.toString()).apply()
    }
}
