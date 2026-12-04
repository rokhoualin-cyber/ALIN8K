package com.alin8k.tv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Stores channel favorites and recently played channels locally on this device. */
class ChannelLibraryStore(context: Context) {
    private val prefs = context.getSharedPreferences("alin8k_channel_library", Context.MODE_PRIVATE)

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
                            sourceId = item.optInt("sourceId", 0)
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
                }
            )
        }
        prefs.edit().putString(key, array.toString()).apply()
    }
}
