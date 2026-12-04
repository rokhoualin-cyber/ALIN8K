package com.alin8k.tv

import android.content.Context
import android.util.Base64

/**
 * Per-profile parental restrictions. A newly created non-owner profile starts
 * with sensitive entertainment sections locked; the owner profile stays open.
 */
class ProfileAccessStore(context: Context) {
    private val prefs = context.getSharedPreferences("alin8k_profile_access", Context.MODE_PRIVATE)

    fun loadLockedSections(profile: String): Set<String> {
        val key = key(profile)
        if (!prefs.contains(key)) {
            return if (profile == "Principal") emptySet() else DEFAULT_LOCKED
        }
        return prefs.getStringSet(key, emptySet()).orEmpty().toSet()
    }

    fun saveLockedSections(profile: String, sections: Set<String>) {
        prefs.edit().putStringSet(key(profile), sections.toSet()).apply()
    }

    private fun key(profile: String): String =
        "locked_" + Base64.encodeToString(profile.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    companion object {
        val DEFAULT_LOCKED = setOf("Films", "Séries", "Sport", "Jeunesse", "Ramadan")
    }
}
