package com.alin8k.tv

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class RokhouBackupData(
    val subscriptions: List<Subscription>,
    val favorites: List<TvChannel>,
    val recent: List<TvChannel>,
    val customLists: List<CustomChannelList>,
    val selectedTheme: String,
    val backgroundIndex: Int,
    val backgroundAutoRotate: Boolean,
    val backgroundRotationSeconds: Int,
    val screensaverEnabled: Boolean,
    val screensaverTimeoutMinutes: Int,
    val notificationsEnabled: Boolean
)

/** Password-protected, portable backup. IPTV credentials are never written as plaintext. */
object BackupRestoreRepository {
    private val magic = "ROKHOU-CINEMA-BACKUP-1".toByteArray(Charsets.UTF_8)
    private const val SALT_SIZE = 16
    private const val IV_SIZE = 12
    private const val ITERATIONS = 120_000

    suspend fun export(context: Context, uri: Uri, password: String, data: RokhouBackupData) =
        withContext(Dispatchers.IO) {
            require(password.length >= 8) { "كلمة مرور النسخة الاحتياطية يجب أن تكون 8 أحرف على الأقل." }
            val encrypted = encrypt(toJson(data).toString().toByteArray(Charsets.UTF_8), password)
            val output = context.contentResolver.openOutputStream(uri, "w")
                ?: throw IllegalStateException("تعذر فتح ملف النسخة الاحتياطية للكتابة.")
            output.use { it.write(encrypted) }
        }

    suspend fun restore(context: Context, uri: Uri, password: String): RokhouBackupData =
        withContext(Dispatchers.IO) {
            require(password.length >= 8) { "أدخل كلمة مرور النسخة الاحتياطية." }
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("تعذر فتح ملف النسخة الاحتياطية.")
            val bytes = input.use { it.readBytes() }
            val json = decrypt(bytes, password).toString(Charsets.UTF_8)
            fromJson(JSONObject(json))
        }

    private fun encrypt(plain: ByteArray, password: String): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encrypted = cipher.doFinal(plain)
        return ByteArrayOutputStream().use { out ->
            out.write(magic)
            out.write(salt)
            out.write(cipher.iv)
            out.write(encrypted)
            out.toByteArray()
        }
    }

    private fun decrypt(payload: ByteArray, password: String): ByteArray {
        val headerSize = magic.size + SALT_SIZE + IV_SIZE
        require(payload.size > headerSize && payload.copyOfRange(0, magic.size).contentEquals(magic)) {
            "هذا الملف ليس نسخة احتياطية صالحة من ROKHOU CINEMA."
        }
        var offset = magic.size
        val salt = payload.copyOfRange(offset, offset + SALT_SIZE)
        offset += SALT_SIZE
        val iv = payload.copyOfRange(offset, offset + IV_SIZE)
        offset += IV_SIZE
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return try { cipher.doFinal(payload.copyOfRange(offset, payload.size)) }
        catch (_: Exception) { throw IllegalArgumentException("كلمة المرور غير صحيحة أو ملف النسخة تالف.") }
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(bytes, "AES")
    }

    private fun toJson(data: RokhouBackupData) = JSONObject().apply {
        put("format", 1)
        put("subscriptions", JSONArray().apply { data.subscriptions.forEach { sub -> put(JSONObject().apply {
            put("id", sub.id); put("name", sub.name); put("type", sub.type); put("address", sub.address)
            put("username", sub.username); put("password", sub.password); put("status", sub.status)
            put("isOfficial", sub.isOfficial); put("isWorking", sub.isWorking); put("channelCount", sub.channelCount)
            put("lastTestAt", sub.lastTestAt); put("xmltvUrl", sub.xmltvUrl)
            put("expiresAt", sub.expiresAt)
            put("loadLive", sub.loadLive)
            put("loadMovies", sub.loadMovies)
            put("loadSeries", sub.loadSeries)
        }) } })
        put("favorites", channelsJson(data.favorites))
        put("recent", channelsJson(data.recent))
        put("customLists", JSONArray().apply { data.customLists.forEach { list -> put(JSONObject().apply {
            put("id", list.id); put("name", list.name); put("urls", JSONArray(list.channelUrls))
        }) } })
        put("selectedTheme", data.selectedTheme)
        put("backgroundIndex", data.backgroundIndex)
        put("backgroundAutoRotate", data.backgroundAutoRotate)
        put("backgroundRotationSeconds", data.backgroundRotationSeconds)
        put("screensaverEnabled", data.screensaverEnabled)
        put("screensaverTimeoutMinutes", data.screensaverTimeoutMinutes)
        put("notificationsEnabled", data.notificationsEnabled)
    }

    private fun channelsJson(channels: List<TvChannel>) = JSONArray().apply { channels.forEach { channel -> put(JSONObject().apply {
        put("name", channel.name); put("url", channel.url); put("category", channel.category); put("logo", channel.logo)
        put("sourceId", channel.sourceId); put("mediaKind", channel.mediaKind); put("contentId", channel.contentId)
        put("groupId", channel.groupId); put("groupName", channel.groupName); put("synopsis", channel.synopsis)
        put("rating", channel.rating); put("releaseYear", channel.releaseYear); put("seasonNumber", channel.seasonNumber)
        put("episodeTitle", channel.episodeTitle); put("tvgId", channel.tvgId)
    }) } }

    private fun fromJson(root: JSONObject): RokhouBackupData {
        require(root.optInt("format") == 1) { "إصدار النسخة الاحتياطية غير مدعوم." }
        val subscriptions = buildList {
            val array = root.optJSONArray("subscriptions") ?: JSONArray()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                add(Subscription(
                    id = item.optInt("id"), name = item.optString("name"), type = item.optString("type", "M3U"),
                    address = item.optString("address"), username = item.optString("username"), password = item.optString("password"),
                    status = item.optString("status", "Non vérifié"), isOfficial = item.optBoolean("isOfficial"),
                    isWorking = if (item.isNull("isWorking")) null else item.optBoolean("isWorking"),
                    channelCount = item.optInt("channelCount"),
                    lastTestAt = if (item.isNull("lastTestAt")) null else item.optLong("lastTestAt"),
                    xmltvUrl = item.optString("xmltvUrl"),
                    expiresAt = if (item.isNull("expiresAt")) null else item.optLong("expiresAt"),
                    loadLive = item.optBoolean("loadLive", true),
                    loadMovies = item.optBoolean("loadMovies", true),
                    loadSeries = item.optBoolean("loadSeries", true)
                ))
            }
        }
        val lists = buildList {
            val array = root.optJSONArray("customLists") ?: JSONArray()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val urls = item.optJSONArray("urls") ?: JSONArray()
                add(CustomChannelList(item.optString("id"), item.optString("name"),
                    buildList { for (j in 0 until urls.length()) urls.optString(j).takeIf { it.isNotBlank() }?.let(::add) }))
            }
        }
        return RokhouBackupData(
            subscriptions = subscriptions, favorites = parseChannels(root.optJSONArray("favorites")),
            recent = parseChannels(root.optJSONArray("recent")), customLists = lists,
            selectedTheme = root.optString("selectedTheme", "GOLDEN CINEMA"),
            backgroundIndex = root.optInt("backgroundIndex", 0),
            backgroundAutoRotate = root.optBoolean("backgroundAutoRotate", false),
            backgroundRotationSeconds = root.optInt("backgroundRotationSeconds", 60),
            screensaverEnabled = root.optBoolean("screensaverEnabled", true),
            screensaverTimeoutMinutes = root.optInt("screensaverTimeoutMinutes", 5),
            notificationsEnabled = root.optBoolean("notificationsEnabled", true)
        )
    }

    private fun parseChannels(array: JSONArray?): List<TvChannel> = buildList {
        val items = array ?: JSONArray()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val url = item.optString("url")
            if (url.isBlank()) continue
            add(TvChannel(
                name = item.optString("name", "قناة"), url = url, category = item.optString("category", "عام"),
                logo = item.optString("logo").takeIf { it.isNotBlank() && it != "null" },
                sourceId = item.optInt("sourceId"), mediaKind = item.optString("mediaKind", "live"),
                contentId = item.optString("contentId").takeIf { it.isNotBlank() && it != "null" },
                groupId = item.optString("groupId").takeIf { it.isNotBlank() && it != "null" },
                groupName = item.optString("groupName").takeIf { it.isNotBlank() && it != "null" },
                synopsis = item.optString("synopsis"), rating = item.optString("rating").takeIf { it.isNotBlank() && it != "null" },
                releaseYear = item.optString("releaseYear").takeIf { it.isNotBlank() && it != "null" },
                seasonNumber = item.optString("seasonNumber").takeIf { it.isNotBlank() && it != "null" },
                episodeTitle = item.optString("episodeTitle").takeIf { it.isNotBlank() && it != "null" },
                tvgId = item.optString("tvgId").takeIf { it.isNotBlank() && it != "null" }
            ))
        }
    }
}
