package com.alin8k.tv

import android.content.Context
import java.security.MessageDigest

data class VODProgress(
    val title: String,
    val positionMs: Long,
    val durationMs: Long
)

object VODProgressStore {
    private const val PREFS = "rokhou_cinema_vod_progress"

    fun key(mediaUrl: String, profileName: String = "Principal"): String {
        // Keep the legacy key for the owner profile so existing resume points remain available.
        val identity = if (profileName == "Principal") mediaUrl else "$profileName|$mediaUrl"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(identity.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun get(context: Context, key: String): VODProgress {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return VODProgress(
            title = prefs.getString("${key}_title", "").orEmpty(),
            positionMs = prefs.getLong("${key}_position", 0L),
            durationMs = prefs.getLong("${key}_duration", 0L)
        )
    }

    fun save(context: Context, key: String, title: String, positionMs: Long, durationMs: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("${key}_title", title)
            .putLong("${key}_position", positionMs)
            .putLong("${key}_duration", durationMs)
            .apply()
    }

    fun clear(context: Context, key: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("${key}_title")
            .remove("${key}_position")
            .remove("${key}_duration")
            .apply()
    }
}
