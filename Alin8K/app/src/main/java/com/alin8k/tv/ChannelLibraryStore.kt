package com.alin8k.tv

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class CustomChannelList(
    val id: String,
    val name: String,
    val channelUrls: List<String>
)

/** Stores profile-specific favourites and history with provider URLs encrypted at rest. */
class ChannelLibraryStore(context: Context, profileName: String = "Principal") {
    private val profileToken = java.security.MessageDigest.getInstance("SHA-256")
        .digest(profileName.toByteArray(Charsets.UTF_8))
        .take(8).joinToString("") { "%02x".format(it) }
    private val prefs = context.getSharedPreferences(
        if (profileName == "Principal") "alin8k_channel_library" else "alin8k_channel_library_$profileToken",
        Context.MODE_PRIVATE
    )
    private val alias = "rokhou_channel_library_v1_$profileToken"
    private val unreadableKeys = mutableSetOf<String>()

    fun loadFavorites(): List<TvChannel> = read("favorites")
    fun loadRecent(): List<TvChannel> = read("recent")

    fun saveFavorites(channels: List<TvChannel>) = write("favorites", channels)
    fun saveRecent(channels: List<TvChannel>) = write("recent", channels.take(50))

    fun loadCustomLists(): List<CustomChannelList> {
        val raw = prefs.getString("custom_lists", "[]") ?: "[]"
        return try {
            val json = if (raw.startsWith("enc:")) decrypt(raw.removePrefix("enc:")) else raw
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val urls = item.optJSONArray("urls") ?: JSONArray()
                    add(CustomChannelList(
                        id = item.optString("id"),
                        name = item.optString("name").trim(),
                        channelUrls = buildList {
                            for (j in 0 until urls.length()) {
                                urls.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                            }
                        }
                    ))
                }
            }.filter { it.id.isNotBlank() && it.name.isNotBlank() }
        } catch (_: Exception) {
            unreadableKeys.add("custom_lists")
            emptyList()
        }
    }

    fun saveCustomLists(lists: List<CustomChannelList>) {
        if ("custom_lists" in unreadableKeys) return
        val array = JSONArray()
        lists.distinctBy { it.id }.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id)
                put("name", item.name)
                put("urls", JSONArray(item.channelUrls.distinct()))
            })
        }
        val encrypted = runCatching { encrypt(array.toString()) }.getOrElse {
            unreadableKeys.add("custom_lists")
            return
        }
        prefs.edit().putString("custom_lists", "enc:$encrypted").apply()
    }

    private fun read(key: String): List<TvChannel> {
        val raw = prefs.getString(key, "[]") ?: "[]"
        return try {
            val json = if (raw.startsWith("enc:")) decrypt(raw.removePrefix("enc:")) else raw
            val result = parse(JSONArray(json))
            // Migrate older plaintext entries immediately after a successful read.
            if (!raw.startsWith("enc:")) write(key, result)
            result
        } catch (_: Exception) {
            // Never replace unreadable encrypted data with an empty list.
            unreadableKeys.add(key)
            emptyList()
        }
    }

    private fun parse(array: JSONArray): List<TvChannel> = buildList {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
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

    private fun write(key: String, channels: List<TvChannel>) {
        if (key in unreadableKeys) return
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
        val encrypted = runCatching { encrypt(array.toString()) }.getOrElse {
            unreadableKeys.add(key)
            return
        }
        prefs.edit().putString(key, "enc:$encrypted").apply()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val payload = Base64.decode(value, Base64.NO_WRAP)
        require(payload.size > 12) { "Encrypted library data is invalid." }
        val iv = payload.copyOfRange(0, 12)
        val encrypted = payload.copyOfRange(12, payload.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }
}
