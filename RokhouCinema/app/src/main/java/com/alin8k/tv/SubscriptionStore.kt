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

/**
 * Stores user IPTV source details encrypted with an AES-256 key held by Android Keystore.
 * Existing plaintext preferences are migrated to encrypted storage on first successful read.
 */
class SubscriptionStore(context: Context, profileName: String = "Principal") {
    // Never overwrite an unreadable encrypted payload with an empty list.
    private var readFailed = false
    var lastError: String? = null
        private set
    private val isPrincipal = profileName == "Principal"
    private val profileToken = java.security.MessageDigest.getInstance("SHA-256")
        .digest(profileName.toByteArray(Charsets.UTF_8))
        .take(8).joinToString("") { "%02x".format(it) }
    private val prefs = context.getSharedPreferences(
        if (isPrincipal) "alin8k_sources" else "alin8k_sources_$profileToken",
        Context.MODE_PRIVATE
    )
    private val alias = if (isPrincipal) "alin8k_subscription_v1" else "alin8k_subscription_v1_$profileToken"

    fun load(): List<Subscription> {
        val raw = prefs.getString("items", "[]") ?: "[]"
        return try {
            if (raw.startsWith("enc:")) {
                parse(JSONArray(decrypt(raw.removePrefix("enc:"))))
            } else {
                // Only the owner profile inherits the existing shared list; other profiles start empty.
                val legacyItems = parse(JSONArray(raw))
                if (isPrincipal) runCatching { save(legacyItems) }.onFailure { readFailed = true }
                legacyItems
            }
        } catch (_: Exception) {
            // Keep the original encrypted value intact if the key is unavailable or data is damaged.
            readFailed = true
            emptyList()
        }
    }

    fun save(items: List<Subscription>): Boolean {
        lastError = null
        if (readFailed) {
            lastError = "تعذر قراءة الاشتراكات المحفوظة سابقاً؛ تم إيقاف الكتابة لحماية بياناتك."
            return false
        }
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id)
                put("name", item.name)
                put("type", item.type)
                put("address", item.address)
                put("xmltvUrl", item.xmltvUrl)
                put("username", item.username)
                put("password", item.password)
                put("status", item.status)
                put("isOfficial", item.isOfficial)
                if (item.isWorking == null) put("isWorking", JSONObject.NULL) else put("isWorking", item.isWorking)
                put("channelCount", item.channelCount)
                if (item.lastTestAt == null) put("lastTestAt", JSONObject.NULL) else put("lastTestAt", item.lastTestAt)
                if (item.expiresAt == null) put("expiresAt", JSONObject.NULL) else put("expiresAt", item.expiresAt)
                put("loadLive", item.loadLive)
                put("loadMovies", item.loadMovies)
                put("loadSeries", item.loadSeries)
            })
        }
        val encryptedResult = runCatching { encrypt(array.toString()) }
        if (encryptedResult.isFailure) {
            lastError = encryptedResult.exceptionOrNull()?.let {
                "${it.javaClass.simpleName}: ${it.message.orEmpty()}".take(220)
            } ?: "تعذر تشفير بيانات الاشتراك."
            // A temporary Keystore failure must not permanently disable later save attempts.
            return false
        }
        val persisted = runCatching {
            prefs.edit().putString("items", "enc:${encryptedResult.getOrThrow()}").commit()
        }.getOrElse {
            lastError = "${it.javaClass.simpleName}: ${it.message.orEmpty()}".take(220)
            false
        }
        if (!persisted && lastError == null) lastError = "تعذر تأكيد الكتابة في ذاكرة الجهاز."
        return persisted
    }

    private fun parse(array: JSONArray): List<Subscription> = buildList {
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            add(Subscription(
                id = o.optInt("id"),
                name = o.optString("name"),
                type = o.optString("type", "M3U"),
                address = o.optString("address"),
                xmltvUrl = o.optString("xmltvUrl"),
                username = o.optString("username"),
                password = o.optString("password"),
                status = o.optString("status", "Non vérifié"),
                isOfficial = o.optBoolean("isOfficial", false),
                isWorking = if (o.isNull("isWorking")) null else o.optBoolean("isWorking"),
                channelCount = o.optInt("channelCount", 0),
                lastTestAt = if (o.isNull("lastTestAt")) null else o.optLong("lastTestAt"),
                expiresAt = if (o.isNull("expiresAt")) null else o.optLong("expiresAt"),
                loadLive = o.optBoolean("loadLive", true),
                loadMovies = o.optBoolean("loadMovies", true),
                loadSeries = o.optBoolean("loadSeries", true)
            ))
        }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build())
        return generator.generateKey()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val payload = cipher.iv + encrypted
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val payload = Base64.decode(value, Base64.NO_WRAP)
        require(payload.size > 12) { "Encrypted subscription data is invalid." }
        val iv = payload.copyOfRange(0, 12)
        val encrypted = payload.copyOfRange(12, payload.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }
}
