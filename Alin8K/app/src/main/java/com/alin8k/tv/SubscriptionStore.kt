package com.alin8k.tv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local persistence for user-managed IPTV sources.
 * Credentials are stored in app-private preferences; production builds should
 * replace this with encrypted storage before release.
 */
class SubscriptionStore(context: Context) {
    private val prefs = context.getSharedPreferences("alin8k_sources", Context.MODE_PRIVATE)

    fun load(): List<Subscription> {
        val raw = prefs.getString("items", "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    add(Subscription(
                        id = o.optInt("id"),
                        name = o.optString("name"),
                        type = o.optString("type", "M3U"),
                        address = o.optString("address"),
                        username = o.optString("username"),
                        password = o.optString("password"),
                        status = o.optString("status", "لم يتم الفحص")
                    ))
                }
            }
        } catch (_: Exception) { emptyList() }
    }

    fun save(items: List<Subscription>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id); put("name", item.name); put("type", item.type)
                put("address", item.address); put("username", item.username)
                put("password", item.password); put("status", item.status)
            })
        }
        prefs.edit().putString("items", array.toString()).apply()
    }
}
