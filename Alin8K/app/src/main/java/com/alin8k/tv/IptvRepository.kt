package com.alin8k.tv

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Network access for IPTV sources the user is authorized to access. */
object IptvRepository {

    /**
     * Converts legacy Xtream get.php links saved as M3U back to a normal Xtream source.
     * This also keeps credentials out of the displayed server address after migration.
     */
    /**
     * Reduces any Stalker portal link (host, /c/, /stalker_portal/c/, portal.php,
     * server/load.php) to the portal root so "$root/server/load.php" always resolves.
     */
    fun stalkerPortalRoot(raw: String): String {
        var value = raw.trim().trimEnd('/')
        if (value.isEmpty()) return value
        if (!value.startsWith("http://", true) && !value.startsWith("https://", true)) value = "http://$value"
        value = value.substringBefore('?').substringBefore('#').trimEnd('/')
        val lower = value.lowercase()
        return when {
            lower.endsWith("/server/load.php") -> value.dropLast("/server/load.php".length).trimEnd('/')
            lower.endsWith("/portal.php") -> {
                val parent = value.dropLast("/portal.php".length).trimEnd('/')
                if (parent.lowercase().endsWith("/stalker_portal")) parent else parent
            }
            lower.endsWith("/stalker_portal/c") -> value.dropLast("/c".length).trimEnd('/')
            lower.endsWith("/c") -> value.dropLast("/c".length).trimEnd('/')
            else -> value
        }
    }

    fun normalizeSubscription(subscription: Subscription): Subscription {
        val address = subscription.address.trim()
        val uri = runCatching { android.net.Uri.parse(address) }.getOrNull() ?: return subscription
        val queryUser = uri.getQueryParameter("username").orEmpty()
        val queryPassword = uri.getQueryParameter("password").orEmpty()
        val isXtreamPlaylistEndpoint = uri.path.orEmpty().substringAfterLast('/').equals("get.php", true) ||
            uri.path.orEmpty().substringAfterLast('/').equals("player_api.php", true)

        if (subscription.type.equals("Stalker", true)) return subscription

        // Port 80 is plain HTTP, not HTTPS. Providers using https://host:80 commonly
        // fail during TLS negotiation with "Handshake failed". Correct the scheme.
        val correctedScheme = when {
            uri.scheme.equals("https", ignoreCase = true) && uri.port == 80 -> "http"
            uri.scheme.equals("http", ignoreCase = true) && uri.port == 443 -> "https"
            else -> uri.scheme
        }
        val correctedUri = if (correctedScheme != uri.scheme) {
            uri.buildUpon().scheme(correctedScheme).build()
        } else {
            uri
        }

        if (queryUser.isNotBlank() && queryPassword.isNotBlank() && isXtreamPlaylistEndpoint) {
            val server = buildString {
                append(correctedUri.scheme ?: "http")
                append("://")
                append(correctedUri.encodedAuthority.orEmpty())
            }.trimEnd('/')
            return subscription.copy(
                type = "Xtream",
                address = server,
                username = queryUser,
                password = queryPassword
            )
        }

        val correctedAddress = correctedUri.toString()
        return if (correctedAddress != address) subscription.copy(address = correctedAddress) else subscription
    }

    /**
     * Loads live TV channels. Xtream sources are read from the provider API first;
     * the M3U endpoint is a compatibility fallback for providers with a limited API.
     */
    suspend fun load(subscription: Subscription): List<TvChannel> = withContext(Dispatchers.IO) {
        val source = normalizeSubscription(subscription)
        when (source.type) {
            "Xtream" -> loadXtreamLive(source)
            "M3U" -> loadM3uUrl(source.address)
            "Stalker" -> loadStalker(source)
            else -> throw IllegalArgumentException("نوع المصدر غير معروف.")
        }
    }

    /** Loads VOD and series content separately so live channels can appear immediately. */
    suspend fun loadExtras(subscription: Subscription): List<TvChannel> = withContext(Dispatchers.IO) {
        val source = normalizeSubscription(subscription)
        if (!source.loadMovies && !source.loadSeries) return@withContext emptyList()
        if (source.type == "Stalker") return@withContext loadStalkerExtras(
            source, loadMovies = source.loadMovies, loadSeries = source.loadSeries
        )
        if (source.type != "Xtream") return@withContext emptyList()

        val base = xtreamBase(source.address);
        val auth = xtreamAuth(source)
        val movies = if (source.loadMovies) try {
            // Stream the provider's VOD array one movie at a time. Do not keep the
            // full response String and a second JSONArray copy in memory.
            val result = mutableListOf<TvChannel>()
            forEachJsonArrayObject("$base/player_api.php?$auth&action=get_vod_streams") { item ->
                try {
                    val id = item.optString("stream_id").takeUnless { it.isBlank() || it == "null" }
                    if (id != null) {
                        val ext = safeExtension(item.optString("container_extension"), "mp4")
                        val name = item.optString("name").ifBlank { "فيلم" }
                        val logo = item.optString("stream_icon").takeIf { it.startsWith("http", true) }
                        val group = item.optString("category_name").ifBlank { "أفلام" }
                        result.add(TvChannel(
                            name = name,
                            url = "$base/movie/${pathSegment(source.username)}/${pathSegment(source.password)}/$id.$ext",
                            category = "أفلام • $group",
                            logo = logo,
                            mediaKind = "movie",
                            contentId = id,
                            groupName = name,
                            synopsis = item.optString("plot").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                            rating = item.optString("rating").takeIf { it.isNotBlank() && it != "null" },
                            releaseYear = item.optString("releasedate").takeIf { it != "null" && it.length >= 4 }?.take(4)
                        ))
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Skip a malformed movie but continue loading the remaining catalogue.
                }
            }
            result
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        } else emptyList()

        val seriesEpisodes = if (source.loadSeries) try {
            // Stream the provider's top-level JSON array one series at a time. This avoids
            // retaining a potentially enormous get_series response and a second JSONArray
            // copy in memory. Every returned series is still processed; no catalogue cap.
            val result = mutableListOf<TvChannel>()
            forEachJsonArrayObject("$base/player_api.php?$auth&action=get_series") { series ->
                try {
                    result.addAll(loadSeriesEpisodes(base, auth, source, series))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Keep processing the remaining series if one detail endpoint is malformed.
                }
            }
            result
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        } else emptyList()

        movies + seriesEpisodes
    }

    suspend fun loadAll(subscription: Subscription): List<TvChannel> =
        load(subscription) + loadExtras(subscription)

    /**
     * Lightweight connection check for Settings and subscription management.
     * It validates credentials or the first part of a playlist without downloading
     * the provider's complete live/VOD/series catalogue.
     */
    suspend fun checkConnection(subscription: Subscription): String = withContext(Dispatchers.IO) {
        val source = normalizeSubscription(subscription)
        when (source.type) {
            "Xtream" -> {
                validateXtreamAccount(source)
                "API Xtream accessible • compte actif"
            }
            "M3U" -> checkM3uConnection(source.address)
            "Stalker" -> checkStalkerConnection(source)
            else -> throw IllegalArgumentException("نوع المصدر غير معروف.")
        }
    }

    private fun checkM3uConnection(address: String): String {
        if (address.isBlank()) throw IllegalArgumentException("رابط M3U فارغ.")
        val connection = (URL(address.trim()).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "ROKHOU CINEMA/1.0")
            setRequestProperty("Accept", "application/x-mpegURL, audio/x-mpegurl, */*")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("M3U HTTP $code")
            var headerFound = false
            var streamFound = false
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                repeat(100) {
                    val line = reader.readLine() ?: return@repeat
                    val value = line.removePrefix("\uFEFF").trim()
                    if (value.startsWith("#EXTM3U", true)) headerFound = true
                    else if (headerFound && value.isNotBlank() && !value.startsWith("#")) {
                        streamFound = true
                        return@use
                    }
                }
            }
            if (!headerFound) throw IllegalStateException("Le serveur n'a pas retourné un en-tête #EXTM3U valide.")
            if (!streamFound) throw IllegalStateException("La liste M3U ne contient pas de lien de flux dans son début.")
            return "Liste M3U accessible • premier flux détecté"
        } finally {
            connection.disconnect()
        }
    }

    private fun checkStalkerConnection(subscription: Subscription): String {
        val base = stalkerPortalRoot(subscription.address)
        val mac = subscription.username.trim().uppercase()
        require(mac.matches(Regex("[0-9A-F]{2}(:[0-9A-F]{2}){5}"))) {
            "Adresse MAC Stalker invalide."
        }
        val connection = (URL("$base/server/load.php?type=stb&action=handshake&token=&JsHttpRequest=1-xml")
            .openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (QtEmbedded; U; Linux; C)")
            setRequestProperty("Cookie", "mac=$mac; stb_lang=en; timezone=UTC")
            setRequestProperty("Accept", "*/*")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("Stalker HTTP $code")
            val response = JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            val token = response.optJSONObject("js")?.optString("token").orEmpty()
            if (token.isBlank()) {
                throw IllegalStateException("Le portail Stalker n'a pas accepté cette adresse MAC.")
            }
            return "Portail Stalker accessible • MAC acceptée"
        } finally {
            connection.disconnect()
        }
    }

    private fun loadSeriesEpisodes(
        base: String,
        auth: String,
        source: Subscription,
        series: JSONObject
    ): List<TvChannel> {
        val seriesId = series.optString("series_id")
            .takeUnless { it.isBlank() || it == "null" } ?: return emptyList()
        val seriesName = series.optString("name").ifBlank { "مسلسل" }
        val cover = series.optString("cover").takeIf { it.startsWith("http", true) }
        val category = series.optString("category_name").ifBlank { "مسلسلات" }
        val info = JSONObject(
            getText("$base/player_api.php?$auth&action=get_series_info&series_id=${seriesId.encodeURL()}")
        )
        val episodes = info.optJSONObject("episodes") ?: return emptyList()
        val seriesInfo = info.optJSONObject("info")
        val result = mutableListOf<TvChannel>()
        val seasonKeys = episodes.keys()
        while (seasonKeys.hasNext()) {
            val seasonKey = seasonKeys.next()
            val season = episodes.optJSONArray(seasonKey) ?: continue
            for (episodeIndex in 0 until season.length()) {
                val episode = season.optJSONObject(episodeIndex) ?: continue
                val episodeId = episode.optString("id").ifBlank { episode.optString("stream_id") }
                if (episodeId.isBlank() || episodeId == "null") continue
                val ext = safeExtension(episode.optString("container_extension"), "mp4")
                val episodeTitle = episode.optString("title").ifBlank { "الحلقة ${episodeIndex + 1}" }
                val url = "$base/series/${pathSegment(source.username)}/${pathSegment(source.password)}/$episodeId.$ext"
                result.add(TvChannel(
                    name = "$seriesName • $episodeTitle",
                    url = url,
                    category = "مسلسلات • $category • موسم $seasonKey",
                    logo = cover,
                    mediaKind = "series_episode",
                    contentId = episodeId,
                    groupId = seriesId,
                    groupName = seriesName,
                    synopsis = seriesInfo?.optString("plot").orEmpty().takeIf { it != "null" }.orEmpty(),
                    rating = series.optString("rating").takeIf { it.isNotBlank() && it != "null" }
                        ?: seriesInfo?.optString("rating")?.takeIf { it.isNotBlank() && it != "null" },
                    releaseYear = seriesInfo?.optString("releaseDate")
                        ?.takeIf { it.isNotBlank() && it != "null" && it.length >= 4 }?.take(4),
                    seasonNumber = seasonKey,
                    episodeTitle = episodeTitle
                ))
            }
        }
        return result
    }


    suspend fun getExpiryTimestamp(subscription: Subscription): Long? = withContext(Dispatchers.IO) {
        val source = normalizeSubscription(subscription)
        if (source.type != "Xtream") return@withContext null
        validateXtreamAccount(source)
    }

    private suspend fun validateXtreamAccount(subscription: Subscription): Long? {
        val response = JSONObject(
            getText("${xtreamBase(subscription.address)}/player_api.php?${xtreamAuth(subscription)}")
        )
        val userInfo = response.optJSONObject("user_info")
            ?: throw IllegalStateException("Réponse Xtream invalide : user_info absent.")
        val auth = userInfo.opt("auth")?.toString()?.lowercase().orEmpty()
        if (auth == "0" || auth == "false") {
            throw IllegalStateException("Identifiants Xtream refusés par le serveur.")
        }
        val status = userInfo.optString("status").trim().lowercase()
        if (status in setOf("expired", "disabled", "banned", "inactive", "off")) {
            throw IllegalStateException("Abonnement Xtream expiré ou désactivé.")
        }
        val expiration = userInfo.optString("exp_date").toLongOrNull()
            ?: userInfo.optLong("exp_date", 0L)
        if (expiration > 0L && expiration <= System.currentTimeMillis() / 1000L) {
            throw IllegalStateException("Abonnement Xtream expiré.")
        }
        return expiration.takeIf { it > 0L }
    }

    private suspend fun loadXtreamLive(subscription: Subscription): List<TvChannel> = coroutineScope {
        validateXtreamAccount(subscription)
        val base = xtreamBase(subscription.address)
        val auth = xtreamAuth(subscription)

        // Category names are helpful but optional. Fetch them alongside the channel
        // request and do not let a slow category endpoint hold up live TV.
        val categoriesDeferred = async(Dispatchers.IO) {
            runCatching {
                val array = JSONArray(getText("$base/player_api.php?$auth&action=get_live_categories"))
                buildMap {
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        val id = item.optString("category_id").takeUnless { it.isBlank() || it == "null" } ?: continue
                        val name = item.optString("category_name").ifBlank { item.optString("name") }
                        if (name.isNotBlank()) put(id, name)
                    }
                }
            }.getOrDefault(emptyMap())
        }

        val apiFailure = runCatching {
            val array = JSONArray(getText("$base/player_api.php?$auth&action=get_live_streams"))
            val result = mutableListOf<TvChannel>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val id = item.optString("stream_id").takeUnless { it.isBlank() || it == "null" }
                    ?: item.optString("id").takeUnless { it.isBlank() || it == "null" }
                    ?: continue
                val name = item.optString("name").ifBlank { item.optString("title") }.ifBlank { "قناة $id" }
                val extension = safeExtension(item.optString("container_extension"), "ts")
                val category = item.optString("category_name").takeIf { it.isNotBlank() && it != "null" }
                    ?: item.optString("category_id").takeIf { it.isNotBlank() && it != "null" }
                    ?: "TV en direct"
                val logo = item.optString("stream_icon").takeIf { it.startsWith("http", true) }
                val streamUrl = "$base/live/${pathSegment(subscription.username)}/${pathSegment(subscription.password)}/$id.$extension"
                result.add(TvChannel(name, streamUrl, category, logo))
            }
            result
        }

        // Never wait more than 3.5 seconds for optional category metadata.
        val categories = withTimeoutOrNull(3500) { categoriesDeferred.await() } ?: emptyMap()
        if (categories.isEmpty()) categoriesDeferred.cancel()

        val apiChannels = apiFailure.getOrNull().orEmpty().map { channel ->
            val categoryId = channel.category
            channel.copy(category = categories[categoryId] ?: categoryId.takeIf { it != "TV en direct" } ?: "TV en direct")
        }

        if (apiChannels.isNotEmpty()) return@coroutineScope apiChannels

        // Compatibility fallback for providers whose Xtream API omits live streams.
        val playlistUrl = "$base/get.php?$auth&type=m3u_plus&output=ts"
        val playlistChannels = runCatching { loadM3uUrl(playlistUrl) }.getOrDefault(emptyList())
        if (playlistChannels.isNotEmpty()) return@coroutineScope playlistChannels

        val apiMessage = apiFailure.exceptionOrNull()?.message
        throw IllegalStateException(
            "تعذر قراءة قنوات Xtream من الخادم. تحقق من عنوان السيرفر واسم المستخدم وكلمة المرور، ومن تفعيل الإنترنت." +
                (apiMessage?.let { " (API: $it)" } ?: "")
        )
    }

    private fun loadM3uUrl(address: String): List<TvChannel> {
        if (address.isBlank()) throw IllegalArgumentException("رابط M3U فارغ.")
        val uri = runCatching { android.net.Uri.parse(address.trim()) }.getOrNull()
            ?: throw IllegalArgumentException("رابط M3U غير صالح.")
        if (uri.scheme !in setOf("http", "https")) {
            throw IllegalArgumentException("رابط M3U يجب أن يبدأ بـ http أو https.")
        }
        if (uri.path.isNullOrBlank() && uri.getQueryParameter("username").isNullOrBlank()) {
            throw IllegalArgumentException(
                "هذا عنوان السيرفر فقط وليس رابط قائمة M3U. الصق رابط القائمة الكامل."
            )
        }

        val connection = (URL(address.trim()).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 30000
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "ROKHOU CINEMA/1.0")
            setRequestProperty("Accept", "application/x-mpegURL, audio/x-mpegurl, */*")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("M3U HTTP $code")
            val channels = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                parseM3uLines(reader.lineSequence(), address.trim())
            }
            if (channels.isEmpty()) throw IllegalStateException("وصل الرابط، لكن لم يتم العثور على قنوات M3U قابلة للقراءة.")
            return channels
        } finally {
            connection.disconnect()
        }
    }

    /** Loads an authorized Stalker/MAG portal and resolves each channel through create_link. */
    private fun loadStalker(subscription: Subscription): List<TvChannel> {
        val base = stalkerPortalRoot(subscription.address)
        val mac = subscription.username.trim().uppercase()
        require(mac.matches(Regex("[0-9A-F]{2}(:[0-9A-F]{2}){5}"))) { "Adresse MAC Stalker invalide." }
        val cookie = "mac=$mac; stb_lang=en; timezone=UTC"
        var portalToken = ""

        fun portalGet(params: String): JSONObject {
            val connection = (URL("$base/server/load.php?$params").openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 60000
                requestMethod = "GET"
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (QtEmbedded; U; Linux; C)")
                setRequestProperty("Cookie", cookie)
                setRequestProperty("Accept", "*/*")
                if (portalToken.isNotBlank()) setRequestProperty("Authorization", "Bearer $portalToken")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw IllegalStateException("Stalker HTTP $code")
                return JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            } finally {
                connection.disconnect()
            }
        }

        val handshake = portalGet("type=stb&action=handshake&token=&JsHttpRequest=1-xml")
        portalToken = handshake.optJSONObject("js")?.optString("token").orEmpty()
        if (portalToken.isBlank()) throw IllegalStateException("Le portail Stalker n’a pas accepté cette adresse MAC.")

        val response = portalGet("type=itv&action=get_all_channels&JsHttpRequest=1-xml")
        val data = response.optJSONObject("js")?.optJSONArray("data")
            ?: throw IllegalStateException("Le portail Stalker n’a retourné aucune liste de chaînes.")

        fun resolveLiveLink(item: JSONObject): String {
            val raw = item.optString("cmd").removePrefix("ffmpeg ").removePrefix("ffrt ").trim()
            if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) return raw
            val id = item.optString("id").takeIf { it.isNotBlank() && it != "null" } ?: return ""
            val command = raw.ifBlank { "/ch/$id" }
            val linkResponse = portalGet(
                "type=itv&action=create_link&cmd=${pathSegment(command)}&JsHttpRequest=1-xml"
            )
            return linkResponse.optJSONObject("js")?.optString("cmd").orEmpty()
                .removePrefix("ffmpeg ").removePrefix("ffrt ").trim()
                .takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }.orEmpty()
        }

        val channels = mutableListOf<TvChannel>()
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val name = item.optString("name").trim()
            if (name.isBlank()) continue
            val streamUrl = resolveLiveLink(item)
            if (streamUrl.isBlank()) continue
            val logo = item.optString("logo").takeIf { it.startsWith("http", true) }
            val category = item.optString("tv_genre_name").ifBlank { "Stalker • TV" }
            channels.add(TvChannel(name, streamUrl, category, logo))
        }
        if (channels.isEmpty()) {
            throw IllegalStateException("تم الاتصال ببوابة Stalker لكن لم يتم استخراج روابط بث صالحة للقنوات.")
        }
        return channels
    }

    /** Loads every Stalker VOD movie and every available series episode across all pages. */
    private fun loadStalkerExtras(
        subscription: Subscription, loadMovies: Boolean, loadSeries: Boolean
    ): List<TvChannel> {
        val base = stalkerPortalRoot(subscription.address)
        val mac = subscription.username.trim().uppercase()
        require(mac.matches(Regex("[0-9A-F]{2}(:[0-9A-F]{2}){5}"))) { "Adresse MAC Stalker invalide." }
        val cookie = "mac=$mac; stb_lang=en; timezone=UTC"
        var portalToken = ""

        fun portalGet(params: String): JSONObject {
            val connection = (URL("$base/server/load.php?$params").openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 60000
                requestMethod = "GET"
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (QtEmbedded; U; Linux; C)")
                setRequestProperty("Cookie", cookie)
                setRequestProperty("Accept", "*/*")
                if (portalToken.isNotBlank()) setRequestProperty("Authorization", "Bearer $portalToken")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw IllegalStateException("Stalker HTTP $code")
                return JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            } finally { connection.disconnect() }
        }

        val handshake = portalGet("type=stb&action=handshake&token=&JsHttpRequest=1-xml")
        portalToken = handshake.optJSONObject("js")?.optString("token").orEmpty()
        if (portalToken.isBlank()) throw IllegalStateException("Le portail Stalker n’a pas accepté cette adresse MAC.")

        fun page(type: String, page: Int, seriesId: String? = null): JSONObject {
            val params = buildString {
                append("type=").append(type).append("&action=get_ordered_list&p=").append(page)
                if (!seriesId.isNullOrBlank()) append("&movie_id=").append(pathSegment(seriesId))
                append("&JsHttpRequest=1-xml")
            }
            return portalGet(params).optJSONObject("js") ?: JSONObject()
        }

        fun allPages(type: String, seriesId: String? = null): List<JSONObject> {
            val all = mutableListOf<JSONObject>()
            var pageNumber = 1
            var totalPages = 1
            do {
                val payload = page(type, pageNumber, seriesId)
                val data = payload.optJSONArray("data") ?: JSONArray()
                for (i in 0 until data.length()) data.optJSONObject(i)?.let(all::add)
                val total = payload.optInt("total_items", 0)
                val perPage = payload.optInt("max_page_items", data.length()).coerceAtLeast(1)
                totalPages = if (total > 0) ((total + perPage - 1) / perPage).coerceAtLeast(pageNumber)
                    else if (data.length() == perPage && data.length() > 0) pageNumber + 1 else pageNumber
                pageNumber++
            } while (pageNumber <= totalPages)
            return all
        }

        fun resolveLink(type: String, item: JSONObject): String {
            val raw = item.optString("cmd").removePrefix("ffmpeg ").removePrefix("ffrt ").trim()
            if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) return raw
            val id = item.optString("id").takeIf { it.isNotBlank() && it != "null" } ?: return ""
            val command = raw.ifBlank { "/media/file_$id.mpg" }
            val createType = if (type == "series") "vod" else type
            val seriesFlag = if (type == "series") "&series=1" else ""
            val response = portalGet("type=$createType&action=create_link&cmd=${pathSegment(command)}$seriesFlag&JsHttpRequest=1-xml")
            return response.optJSONObject("js")?.optString("cmd").orEmpty()
                .removePrefix("ffmpeg ").removePrefix("ffrt ").trim()
                .takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }.orEmpty()
        }

        val result = mutableListOf<TvChannel>()
        if (loadMovies) for (movie in allPages("vod")) {
            if (movie.optString("is_series") == "1" || movie.optBoolean("is_series")) continue
            val name = movie.optString("name")
            if (name.isBlank()) continue
            val url = resolveLink("vod", movie)
            if (url.isBlank()) continue
            val id = movie.optString("id")
            val logo = movie.optString("screenshot_uri").takeIf { it.startsWith("http", true) }
                ?: movie.optString("logo").takeIf { it.startsWith("http", true) }
            val category = movie.optString("category_name").ifBlank { "أفلام" }
            result.add(TvChannel(name = name, url = url, category = "أفلام • $category", logo = logo,
                mediaKind = "movie", contentId = id, groupName = name,
                synopsis = movie.optString("description").takeIf { it.isNotBlank() && it != "null" }.orEmpty()))
        }

        if (loadSeries) for (series in allPages("series")) {
            val seriesId = series.optString("id").takeIf { it.isNotBlank() && it != "null" } ?: continue
            val seriesName = series.optString("name").ifBlank { "مسلسل $seriesId" }
            val cover = series.optString("screenshot_uri").takeIf { it.startsWith("http", true) }
                ?: series.optString("logo").takeIf { it.startsWith("http", true) }
            val category = series.optString("category_name").ifBlank { "مسلسلات" }
            for (episode in allPages("series", seriesId)) {
                val episodeName = episode.optString("name").ifBlank { episode.optString("title") }
                if (episodeName.isBlank()) continue
                val url = resolveLink("series", episode)
                if (url.isBlank()) continue
                val episodeId = episode.optString("id").ifBlank { episode.optString("video_id") }
                val season = episode.optString("season_number").ifBlank { episode.optString("season_id") }
                result.add(TvChannel(name = "$seriesName • $episodeName", url = url,
                    category = "مسلسلات • $category" + season.takeIf { it.isNotBlank() && it != "null" }?.let { " • موسم $it" }.orEmpty(),
                    logo = cover, mediaKind = "series_episode", contentId = episodeId, groupId = seriesId,
                    groupName = seriesName, synopsis = series.optString("description").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                    seasonNumber = season.takeIf { it.isNotBlank() && it != "null" }, episodeTitle = episodeName))
            }
        }
        return result
    }

    /**
     * Reads a top-level JSON array incrementally and releases each object after its callback.
     * Nested objects/arrays are materialized only for the current item.
     */
    private fun forEachJsonArrayObject(address: String, action: (JSONObject) -> Unit) {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 20000
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "ROKHOU CINEMA/1.0")
            setRequestProperty("Accept", "application/json, */*")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            android.util.JsonReader(connection.inputStream.bufferedReader(Charsets.UTF_8)).use { reader ->
                reader.isLenient = true
                reader.beginArray()
                while (reader.hasNext()) {
                    val value = readJsonValue(reader)
                    if (value is JSONObject) action(value)
                }
                reader.endArray()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun readJsonValue(reader: android.util.JsonReader): Any? {
        return when (reader.peek()) {
            android.util.JsonToken.BEGIN_OBJECT -> {
                val obj = JSONObject()
                reader.beginObject()
                while (reader.hasNext()) {
                    val name = reader.nextName()
                    val value = readJsonValue(reader)
                    obj.put(name, value ?: JSONObject.NULL)
                }
                reader.endObject()
                obj
            }
            android.util.JsonToken.BEGIN_ARRAY -> {
                val array = JSONArray()
                reader.beginArray()
                while (reader.hasNext()) array.put(readJsonValue(reader) ?: JSONObject.NULL)
                reader.endArray()
                array
            }
            android.util.JsonToken.STRING -> reader.nextString()
            android.util.JsonToken.NUMBER -> reader.nextString()
            android.util.JsonToken.BOOLEAN -> reader.nextBoolean()
            android.util.JsonToken.NULL -> { reader.nextNull(); JSONObject.NULL }
            else -> throw IllegalStateException("Unexpected JSON token: ${reader.peek()}")
        }
    }

    private fun getText(address: String): String {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 20000
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "ROKHOU CINEMA/1.0")
            setRequestProperty("Accept", "application/json, application/x-mpegURL, audio/x-mpegurl, */*")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                val message = runCatching { connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } }.getOrNull()
                throw IllegalStateException("HTTP $code" + (message?.take(180)?.let { ": $it" } ?: ""))
            }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val output = StringBuilder()
                val buffer = CharArray(8192)
                var totalBytes = 0L
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    totalBytes += String(buffer, 0, count).toByteArray(Charsets.UTF_8).size
                    output.append(buffer, 0, count)
                }
                output.toString()
            }
        } finally {
            connection.disconnect()
        }
    }

    fun parseM3u(text: String): List<TvChannel> = parseM3uLines(text.lineSequence())

    private fun parseM3uLines(lines: Sequence<String>, playlistUrl: String? = null): List<TvChannel> {
        val result = mutableListOf<TvChannel>()
        var totalBytes = 0L
        var headerFound = false
        var title = "قناة"
        var logo: String? = null
        var group = "عام"
        var tvgId: String? = null
        val streamHeaders = linkedMapOf<String, String>()
        val tvgIdRegex = Regex("""tvg-id\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
        val logoRegex = Regex("""tvg-logo\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
        val nameRegex = Regex("""tvg-name\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
        val groupRegex = Regex("""group-title\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)

        for (raw in lines) {
            totalBytes += raw.toByteArray(Charsets.UTF_8).size + 1L
            val line = raw.removePrefix("\uFEFF").trim()
            if (!headerFound) {
                if (line.isBlank()) continue
                if (!line.startsWith("#EXTM3U", ignoreCase = true)) {
                    throw IllegalStateException("المصدر لم يُرجع قائمة M3U صالحة. تحقق من الرابط أو بيانات الاشتراك.")
                }
                headerFound = true
                continue
            }
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val comma = firstUnquotedComma(line)
                    val displayTitle = if (comma >= 0) line.substring(comma + 1).trim() else ""
                    val tvgName = nameRegex.find(line)?.groupValues?.getOrNull(1).orEmpty().trim()
                    title = displayTitle.ifBlank { tvgName }.ifBlank { "قناة ${result.size + 1}" }
                    tvgId = tvgIdRegex.find(line)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
                    logo = logoRegex.find(line)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                    group = groupRegex.find(line)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "عام"
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    group = line.substringAfter(':').trim().ifBlank { group }
                }
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val option = line.substringAfter(':').trim()
                    val key = option.substringBefore('=').trim().lowercase()
                    val value = option.substringAfter('=', "").trim().trim('"')
                    val headerName = when (key) {
                        "http-user-agent" -> "User-Agent"
                        "http-referrer", "http-referer" -> "Referer"
                        "http-cookie" -> "Cookie"
                        else -> null
                    }
                    if (headerName != null && value.isNotBlank()) streamHeaders[headerName] = value
                }
                line.startsWith("#EXTHTTP:", ignoreCase = true) -> {
                    val rawHeaders = line.substringAfter(':').trim()
                    runCatching {
                        val json = JSONObject(rawHeaders)
                        val keys = json.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            val value = json.optString(key).takeIf { it.isNotBlank() && it != "null" }
                            if (value != null) streamHeaders[key] = value
                        }
                    }
                }
                line.isNotBlank() && !line.startsWith("#") -> {
                    val rawStreamUrl = line.removeSurrounding("\"")
                    val streamUrl = if (playlistUrl != null &&
                        !rawStreamUrl.startsWith("http://", true) &&
                        !rawStreamUrl.startsWith("https://", true)) {
                        runCatching { URL(URL(playlistUrl), rawStreamUrl).toString() }.getOrDefault(rawStreamUrl)
                    } else rawStreamUrl
                    if (streamUrl.isNotBlank()) {
                        val classification = "$group $title".lowercase()
                        val mediaKind = when {
                            listOf("radio", "music", "musique", "audio", "fm radio", "راديو", "إذاعة", "اغاني", "أغاني", "موسيقى")
                                .any { classification.contains(it) } -> "audio"
                            listOf("series", "serial", "season", "episode", "مسلسل", "مسلسلات", "séries", "دراما")
                                .any { classification.contains(it) } -> "series_episode"
                            listOf("movie", "movies", "film", "films", "vod", "cinema", "cinéma", "فيلم", "أفلام", "سينما")
                                .any { classification.contains(it) } -> "movie"
                            else -> "live"
                        }
                        result.add(TvChannel(
                            name = title,
                            url = streamUrl,
                            category = group,
                            logo = logo,
                            mediaKind = mediaKind,
                            groupName = if (mediaKind == "series_episode") title.substringBefore(" • ") else title,
                            episodeTitle = if (mediaKind == "series_episode") title.substringAfter(" • ", title) else null,
                            tvgId = tvgId,
                            requestHeaders = streamHeaders.toMap()
                        ))
                    }
                    title = "قناة"
                    logo = null
                    group = "عام"
                    tvgId = null
                    streamHeaders.clear()
                }
            }
        }
        if (!headerFound) throw IllegalStateException("رابط M3U لا يحتوي على ترويسة #EXTM3U.")
        return result
    }

    private fun firstUnquotedComma(value: String): Int {
        var quote: Char? = null
        value.forEachIndexed { index, char ->
            if (quote == null && (char == '"' || char == '\'')) quote = char
            else if (quote == char) quote = null
            else if (char == ',' && quote == null) return index
        }
        return -1
    }

    private fun xtreamBase(address: String): String =
        address.trim().substringBefore('?').substringBefore("/get.php").substringBefore("/player_api.php").trimEnd('/')

    private fun xtreamAuth(subscription: Subscription): String =
        "username=${subscription.username.encodeURL()}&password=${subscription.password.encodeURL()}"

    private fun pathSegment(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun safeExtension(value: String, fallback: String): String {
        val normalized = value.trim().removePrefix(".")
        return if (normalized.matches(Regex("[A-Za-z0-9]{1,8}"))) normalized else fallback
    }

    private fun String.encodeURL() = java.net.URLEncoder.encode(this, "UTF-8")
}

data class TvChannel(
    val name: String,
    val url: String,
    val category: String = "عام",
    val logo: String? = null,
    val sourceId: Int = 0,
    val mediaKind: String = "live",
    val contentId: String? = null,
    val groupId: String? = null,
    val groupName: String? = null,
    val synopsis: String = "",
    val rating: String? = null,
    val releaseYear: String? = null,
    val seasonNumber: String? = null,
    val episodeTitle: String? = null,
    val tvgId: String? = null,
    val requestHeaders: Map<String, String> = emptyMap()
)
