package com.alin8k.tv

import java.net.URLDecoder
import java.util.Locale

/**
 * Universal subscription link parser.
 *
 * Reads any provider text a user may copy from a seller, a panel or another app:
 * Xtream links (get.php, player_api.php, panel_api.php, live/movie/series stream
 * URLs, xtream://user:pass@host), M3U / M3U8 playlists, Stalker/MAG portals with
 * an optional MAC address, JSON payloads, deep links (lili8k://subscribe?payload=...)
 * and free text with labelled credentials (Host / Username / Password / MAC).
 */
data class ParsedSubscription(
    val type: String,
    val name: String,
    val server: String,
    val username: String,
    val password: String,
    val mac: String,
    val playlistUrl: String,
)

object UniversalSubscriptionParser {
    private const val XTREAM = "xtream"
    private const val M3U = "m3u"
    private const val M3U8 = "m3u8"
    private const val STALKER = "stalker"

    private val XTREAM_SCHEMES = setOf("xtream", "xc", "xciptv", "xtreamcodes", "xtreamcode", "xcode")
    private val STALKER_SCHEMES = setOf("stb", "stalker", "mag", "portal")
    private val PLAYLIST_SCHEMES = setOf("m3u", "m3u8", "playlist")
    private val XTREAM_FILES = setOf("get.php", "player_api.php", "panel_api.php")

    private val INVISIBLE_RE = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u206F\\uFEFF\\u00A0]")
    private val URL_RE = Regex(
        "(?:https?|xtream|xc|xciptv|xtreamcodes|xtreamcode|xcode|stb|stalker|mag|portal|m3u8|m3u|playlist)://[^\\s<>\"'`]+",
        RegexOption.IGNORE_CASE,
    )
    private val BARE_HOST_RE = Regex(
        "^(?:(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,}|(?:\\d{1,3}\\.){3}\\d{1,3})(?::\\d{1,5})?(?:[/?#]\\S*)?$",
        RegexOption.IGNORE_CASE,
    )
    private val HTTP_RE = Regex("^(https?)://([^/?#]*)([^?#]*)(\\?[^#]*)?(#.*)?$", RegexOption.IGNORE_CASE)
    private val MAC_RE = Regex(
        "(?:^|[^0-9a-f])([0-9a-f]{2})[:-]?([0-9a-f]{2})[:-]?([0-9a-f]{2})[:-]?([0-9a-f]{2})[:-]?([0-9a-f]{2})[:-]?([0-9a-f]{2})(?=$|[^0-9a-f])",
        RegexOption.IGNORE_CASE,
    )
    private val MAC_LABEL_RE = Regex("(?:mac(?:\\s*address)?|mac_address|adresse\\s*mac)\\s*[:=]\\s*([0-9a-f:\\- ]{12,23})", RegexOption.IGNORE_CASE)
    private val TRAILING_PUNCT = Regex("[\\)\"'>,.;!?]+$")
    private val LEADING_PUNCT = Regex("^[(\"'<\\[]+")
    private val MAC_VALID = Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$")

    fun cleanText(raw: String): String =
        raw.replace(INVISIBLE_RE, " ").replace("\r\n", "\n").replace('\r', '\n').trim()

    fun cleanCredential(raw: String): String =
        raw.replace(INVISIBLE_RE, "").replace(Regex("[\\r\\n\\t]+"), " ").trim()

    /** Reduces any Stalker portal link (host, /c/, /stalker_portal/c/, portal.php, server/load.php) to the portal root. */
    @JvmStatic
    fun stalkerPortalBase(raw: String): String {
        var value = cleanCredential(raw).substringBefore('?').substringBefore('#').trimEnd('/')
        if (value.isEmpty()) return value
        if (!Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE).containsMatchIn(value)) value = "http://$value"
        val lower = value.lowercase(Locale.ROOT)
        return when {
            lower.endsWith("/server/load.php") -> value.dropLast("/server/load.php".length).trimEnd('/')
            lower.endsWith("/portal.php") -> value.dropLast("/portal.php".length).trimEnd('/')
            lower.endsWith("/stalker_portal/c") -> value.dropLast("/c".length).trimEnd('/')
            lower.endsWith("/c") -> value.dropLast("/c".length).trimEnd('/')
            else -> value
        }
    }

    fun normalizeMac(raw: String): String {
        val value = cleanCredential(raw)
        val hex = value.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }.uppercase(Locale.ROOT)
        if (hex.length == 12) return hex.chunked(2).joinToString(":")
        return value.replace('-', ':').uppercase(Locale.ROOT)
    }

    private data class UrlParts(
        val scheme: String,
        val userInfo: String,
        val hostPort: String,
        val path: String,
        val query: String,
        val hint: String,
    ) {
        val full: String get() = "$scheme://$hostPort$path$query"
    }

    private fun safeDecode(value: String): String {
        val plusSafe = value.replace("+", "%2B")
        return runCatching { URLDecoder.decode(plusSafe, "UTF-8") }.getOrElse {
            runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
        }
    }

    private fun splitUrl(rawUrl: String): UrlParts? {
        var value = cleanCredential(rawUrl).replace(Regex("&amp;", RegexOption.IGNORE_CASE), "&")
        value = value.replace(LEADING_PUNCT, "").replace(TRAILING_PUNCT, "")
        if (value.isEmpty()) return null
        var hint = ""
        val schemeMatch = Regex("^([a-z][a-z0-9+.-]*)://(.*)$", RegexOption.IGNORE_CASE).matchEntire(value)
        if (schemeMatch != null) {
            val scheme = schemeMatch.groupValues[1].lowercase(Locale.ROOT)
            val rest = schemeMatch.groupValues[2]
            value = when {
                XTREAM_SCHEMES.contains(scheme) -> { hint = XTREAM; "http://$rest" }
                STALKER_SCHEMES.contains(scheme) -> { hint = STALKER; "http://$rest" }
                PLAYLIST_SCHEMES.contains(scheme) -> { hint = if (scheme == "m3u8") M3U8 else M3U; "http://$rest" }
                scheme == "http" || scheme == "https" -> value
                else -> return null
            }
        } else {
            value = value.removePrefix("//")
            if (Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE).containsMatchIn(value)) return null
            if (!BARE_HOST_RE.matches(value)) return null
            value = "http://$value"
        }
        val m = HTTP_RE.matchEntire(value) ?: return null
        val scheme = m.groupValues[1].lowercase(Locale.ROOT)
        var authority = m.groupValues[2]
        var userInfo = ""
        val at = authority.lastIndexOf('@')
        if (at >= 0) {
            userInfo = authority.substring(0, at)
            authority = authority.substring(at + 1)
        }
        if (authority.isBlank()) return null
        val path = m.groupValues[3]
        val query = m.groupValues[4]
        if (path.contains(" ") || authority.contains(" ")) return null
        return UrlParts(scheme, userInfo, authority, path, query, hint)
    }

    private fun queryMap(query: String): Map<String, String> {
        val raw = query.removePrefix("?")
        if (raw.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        raw.split('&').forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val key = part.substring(0, idx).trim().lowercase(Locale.ROOT)
                if (!out.containsKey(key)) out[key] = cleanCredential(safeDecode(part.substring(idx + 1)))
            }
        }
        return out
    }

    private fun q(map: Map<String, String>, vararg keys: String): String {
        keys.forEach { key -> val v = map[key]; if (!v.isNullOrBlank()) return v }
        return ""
    }

    private fun buildBase(parts: UrlParts, baseSegments: List<String>): String {
        val suffix = if (baseSegments.isEmpty()) "" else "/" + baseSegments.joinToString("/") { it.replace(" ", "%20") }
        return "${parts.scheme}://${parts.hostPort}$suffix"
    }

    private fun parseParts(parts: UrlParts, text: String): ParsedSubscription? {
        val params = queryMap(parts.query)
        val segs = parts.path.split('/').filter { it.isNotEmpty() }.map { safeDecode(it) }
        val rawSegs = parts.path.split('/').filter { it.isNotEmpty() }
        val fileLower = (segs.lastOrNull() ?: "").lowercase(Locale.ROOT)
        val decodedPath = "/" + segs.joinToString("/")

        val qUser = q(params, "username", "user", "login")
        val qPass = q(params, "password", "pass", "pwd")
        var uiUser = ""
        var uiPass = ""
        if (parts.userInfo.isNotEmpty()) {
            val idx = parts.userInfo.indexOf(':')
            uiUser = cleanCredential(safeDecode(if (idx >= 0) parts.userInfo.substring(0, idx) else parts.userInfo))
            uiPass = if (idx >= 0) cleanCredential(safeDecode(parts.userInfo.substring(idx + 1))) else ""
        }
        var markerIdx = -1
        for (i in segs.indices) {
            val s = segs[i].lowercase(Locale.ROOT)
            if (s == "live" || s == "movie" || s == "series") {
                if (rawSegs.size > i + 2 && segs[i + 1].isNotEmpty() && segs[i + 2].isNotEmpty()) markerIdx = i
                break
            }
        }
        val markerUser = if (markerIdx >= 0) cleanCredential(segs[markerIdx + 1]) else ""
        val markerPass = if (markerIdx >= 0) cleanCredential(segs[markerIdx + 2]) else ""

        val isXtreamFile = XTREAM_FILES.contains(fileLower)
        val looksStalker = parts.hint == STALKER ||
            Regex("/stalker_portal(/|$)", RegexOption.IGNORE_CASE).containsMatchIn(decodedPath) ||
            Regex("/portal\\.php$", RegexOption.IGNORE_CASE).containsMatchIn(decodedPath) ||
            Regex("/server/load\\.php$", RegexOption.IGNORE_CASE).containsMatchIn(decodedPath) ||
            (Regex("^/c/?$", RegexOption.IGNORE_CASE).matches(parts.path) && qUser.isEmpty() && qPass.isEmpty() && uiUser.isEmpty())

        if (!looksStalker && (uiUser.isNotEmpty() || (qUser.isNotEmpty() && qPass.isNotEmpty()) ||
                (qUser.isNotEmpty() && fileLower == "get.php") || (qPass.isNotEmpty() && fileLower == "get.php") || markerUser.isNotEmpty())) {
            val labelled = extractLabelledCredentials(text)
            var baseSegs: List<String>
            var username: String
            var password: String
            when {
                uiUser.isNotEmpty() -> {
                    username = uiUser
                    password = uiPass.ifEmpty { labelled.second }
                    baseSegs = if (fileLower.endsWith(".php")) rawSegs.dropLast(1) else rawSegs
                }
                qUser.isNotEmpty() || qPass.isNotEmpty() -> {
                    username = qUser.ifEmpty { labelled.first }
                    password = qPass.ifEmpty { labelled.second }
                    baseSegs = if (fileLower.endsWith(".php")) rawSegs.dropLast(1) else rawSegs
                }
                else -> {
                    username = markerUser
                    password = markerPass
                    baseSegs = rawSegs.take(markerIdx)
                }
            }
            return make(XTREAM, buildBase(parts, baseSegs), username, password, "", "", text)
        }

        if (looksStalker) {
            val portal = parts.full.substringBefore('#').substringBefore('?').trimEnd('/')
            return make(STALKER, portal, "", "", extractMac(text), "", text)
        }

        if (parts.hint == XTREAM || isXtreamFile) {
            val baseSegs = if (isXtreamFile) rawSegs.dropLast(1) else rawSegs
            val labelled = extractLabelledCredentials(text)
            return make(XTREAM, buildBase(parts, baseSegs), labelled.first, labelled.second, "", "", text)
        }

        val playlistType = when {
            parts.hint == M3U8 || fileLower.endsWith(".m3u8") -> M3U8
            fileLower.endsWith(".m3u") || parts.hint == M3U -> M3U
            else -> ""
        }
        if (playlistType.isNotEmpty()) return make(playlistType, parts.full, "", "", "", parts.full, text)

        val qType = q(params, "type", "output", "format").lowercase(Locale.ROOT)
        val hasPlaylistTokens = Regex("(^|_)(m3u8?|m3u_plus)($|_)").containsMatchIn(qType)
        if (hasPlaylistTokens) return make(M3U, parts.full, "", "", "", parts.full, text)

        val labelled = extractLabelledCredentials(text)
        if (labelled.first.isNotEmpty() && labelled.second.isNotEmpty()) {
            val baseSegs = if (fileLower.endsWith(".php")) rawSegs.dropLast(1) else rawSegs
            return make(XTREAM, buildBase(parts, baseSegs), labelled.first, labelled.second, "", "", text)
        }

        val fileIsOtherPhp = fileLower.endsWith(".php") && !XTREAM_FILES.contains(fileLower)
        val playlistPath = Regex("/(getlist|playlist|playlists|list|lists|download|x)(/|$)", RegexOption.IGNORE_CASE).containsMatchIn(decodedPath)
        val tokenQuery = listOf("token", "api_key", "apikey", "key", "code", "hash", "auth").any { params.containsKey(it) }
        if (fileLower == "getlist" || fileIsOtherPhp || playlistPath ||
            (tokenQuery && (parts.path.length > 1 || parts.query.length > 1) && fileLower != "index.php")) {
            return make(M3U, parts.full, "", "", "", parts.full, text)
        }

        return make("unknown", parts.full, "", "", "", "", text)
    }

    private fun extractMac(text: String): String {
        val labelled = MAC_LABEL_RE.find(text)?.groupValues?.get(1)
        if (labelled != null) {
            val mac = normalizeMac(labelled)
            if (MAC_VALID.matches(mac)) return mac
        }
        val m = MAC_RE.find(text)
        if (m != null) {
            val mac = normalizeMac(m.value.dropWhile { !(it.isDigit() || it.lowercaseChar() in 'a'..'f') })
            if (MAC_VALID.matches(mac)) return mac
        }
        return ""
    }

    private fun extractLabelled(text: String): Map<String, String> {
        val out = HashMap<String, String>()
        text.split('\n').forEach { line ->
            val idx = line.indexOfFirst { it == ':' || it == '=' }
            if (idx <= 0) return@forEach
            val rawKey = line.substring(0, idx).trim().lowercase(Locale.ROOT).replace("_", " ").replace(Regex("\\s+"), " ")
            val rawValue = line.substring(idx + 1).trim()
            if (rawValue.isEmpty()) return@forEach
            when (rawKey) {
                "host", "hote", "hôte", "server", "serveur", "url", "link", "lien", "address", "adresse",
                "السيرفر", "السرفر", "الرابط", "الخادم", "العنوان" -> putIfMissing(out, "host", rawValue.substringBefore(' '))
                "username", "user name", "user", "login", "identifiant", "utilisateur",
                "المستخدم", "اسم المستخدم", "اليوزر", "اليوزرنيم", "المستعمل" -> putIfMissing(out, "username", rawValue.substringBefore(' '))
                "password", "pass", "pwd", "mot de passe", "mot de pass",
                "كلمة المرور", "كلمة السر", "الباسورد", "باسورد", "كلمة السر" -> putIfMissing(out, "password", rawValue.substringBefore(' '))
                "name", "nom", "label", "title", "titre", "الاسم", "اسم" -> putIfMissing(out, "name", rawValue)
            }
        }
        return out
    }

    private fun putIfMissing(out: HashMap<String, String>, key: String, value: String) {
        if (!out.containsKey(key)) out[key] = value
    }

    private fun extractLabelledCredentials(text: String): Pair<String, String> {
        val labelled = extractLabelled(text)
        return cleanCredential(labelled["username"].orEmpty()) to cleanCredential(labelled["password"].orEmpty())
    }

    private fun make(
        type: String,
        server: String,
        username: String,
        password: String,
        mac: String,
        playlistUrl: String,
        text: String,
    ): ParsedSubscription {
        val labelled = extractLabelled(text)
        return ParsedSubscription(
            type = type,
            name = cleanCredential(labelled["name"].orEmpty()),
            server = server,
            username = cleanCredential(username),
            password = cleanCredential(password),
            mac = mac,
            playlistUrl = playlistUrl,
        )
    }

    private fun xtreamBaseFromInput(raw: String): String {
        val value = cleanCredential(raw).replace(Regex("&amp;", RegexOption.IGNORE_CASE), "&")
        val withScheme = if (Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE).containsMatchIn(value)) value else "http://$value"
        val m = HTTP_RE.matchEntire(withScheme) ?: return withScheme.trimEnd('/')
        val segs = m.groupValues[3].split('/').filter { it.isNotEmpty() }.toMutableList()
        if (segs.isNotEmpty() && XTREAM_FILES.contains(segs.last().lowercase(Locale.ROOT))) segs.removeAt(segs.size - 1)
        val suffix = if (segs.isEmpty()) "" else "/" + segs.joinToString("/")
        return "${m.groupValues[1].lowercase(Locale.ROOT)}://${m.groupValues[2]}$suffix"
    }

    /** Minimal JSON reader so parsing works on pure JVM tests without org.json stubs. */
    private class JsonReader(private val src: String) {
        private var pos = 0

        fun parse(): Any? {
            skipWs()
            if (pos >= src.length) return null
            return when (val c = src[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> if (c == '-' || c == '+' || c.isDigit()) readNumber() else null
            }
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun expect(word: String) {
            if (src.startsWith(word, pos)) pos += word.length
        }

        private fun readString(): String {
            val sb = StringBuilder()
            pos++
            while (pos < src.length) {
                val c = src[pos++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' && pos < src.length -> {
                        when (val e = src[pos++]) {
                            'n' -> sb.append('\n')
                            't' -> sb.append('\t')
                            'r' -> sb.append('\r')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                val hex = if (pos + 4 <= src.length) src.substring(pos, pos + 4) else ""
                                val code = hex.toIntOrNull(16)
                                if (code != null) { sb.append(code.toChar()); pos += 4 } else sb.append('u')
                            }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun readNumber(): Number {
            val start = pos
            while (pos < src.length && (src[pos].isDigit() || src[pos] in "+-.eE")) pos++
            val token = src.substring(start, pos)
            return token.toLongOrNull() ?: token.toDoubleOrNull() ?: 0L
        }

        private fun readArray(): List<Any?> {
            val list = ArrayList<Any?>()
            pos++
            skipWs()
            if (pos < src.length && src[pos] == ']') { pos++; return list }
            while (pos < src.length) {
                skipWs()
                val value = parse()
                list.add(value)
                skipWs()
                if (pos < src.length && src[pos] == ',') { pos++; continue }
                if (pos < src.length && src[pos] == ']') { pos++; return list }
                break
            }
            return list
        }

        private fun readObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++
            skipWs()
            if (pos < src.length && src[pos] == '}') { pos++; return map }
            while (pos < src.length) {
                skipWs()
                if (pos >= src.length || src[pos] != '"') break
                val key = readString()
                skipWs()
                if (pos < src.length && src[pos] == ':') pos++
                skipWs()
                map[key] = parse()
                skipWs()
                if (pos < src.length && src[pos] == ',') { pos++; continue }
                if (pos < src.length && src[pos] == '}') { pos++; break }
                break
            }
            return map
        }
    }

    private fun parseJsonObject(obj: Map<*, *>, depth: Int = 0): ParsedSubscription? {
        if (depth > 2) return null
        val map = HashMap<String, Any?>()
        for ((rawKey, value) in obj) {
            val key = rawKey as? String ?: continue
            val normalized = key.lowercase(Locale.ROOT).replace("_", "").replace("-", "").replace(" ", "")
            map[normalized] = value
        }
        fun str(vararg keys: String): String {
            for (key in keys) {
                val v = map[key.lowercase(Locale.ROOT)]
                if (v is String && v.isNotBlank()) return cleanCredential(v)
                if (v is Number) return v.toString()
            }
            return ""
        }
        for (container in listOf("subscription", "data", "payload", "abonnement")) {
            val nested = map[container]
            if (nested is Map<*, *>) {
                val inner = parseJsonObject(nested, depth + 1)
                if (inner != null) return inner
            }
        }
        val typeHint = str("type", "protocol", "kind", "format", "sourcetype").lowercase(Locale.ROOT)
        val firstUrl = str("url", "link", "m3uurl", "playlisturl", "playlist", "m3u", "m3u8")
        val serverValue = str("serverurl", "server", "host", "address", "portal", "portalurl", "baseurl", "dns", "url")
        val username = str("username", "user", "login")
        val password = str("password", "pass", "pwd")
        val mac = str("mac", "macaddress", "macaddr", "sn")
        val name = str("name", "label", "title", "nom")

        var result: ParsedSubscription? = null
        val candidateUrl = firstUrl.ifEmpty { serverValue }
        if (typeHint == STALKER || typeHint == "mag" || typeHint == "portal" || typeHint == "stb" || (typeHint.isEmpty() && mac.isNotEmpty() && username.isEmpty())) {
            var portal = serverValue.ifEmpty { firstUrl }
            if (portal.isNotEmpty() && !Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE).containsMatchIn(portal)) portal = "http://$portal"
            portal = portal.replace(Regex("&amp;", RegexOption.IGNORE_CASE), "&").substringBefore('#').substringBefore('?').trimEnd('/')
            result = make(STALKER, portal, "", "", if (mac.isNotEmpty()) normalizeMac(mac) else "", "", "")
        } else if (candidateUrl.isNotEmpty()) {
            val parsed = parse(candidateUrl, false)
            if (parsed != null) {
                when (typeHint) {
                    XTREAM, "xc", "xciptv", "xtreamcodes" -> result = parsed.copy(type = XTREAM, server = xtreamBaseFromInput(serverValue.ifEmpty { parsed.server }))
                    M3U8 -> result = parsed.copy(type = M3U8, server = firstUrl.ifEmpty { parsed.server }, playlistUrl = firstUrl.ifEmpty { parsed.server })
                    M3U -> result = parsed.copy(type = M3U, server = firstUrl.ifEmpty { parsed.server }, playlistUrl = firstUrl.ifEmpty { parsed.server })
                    else -> result = if (username.isNotEmpty() && password.isNotEmpty() && parsed.type != XTREAM && parsed.type != STALKER) {
                        val base = xtreamBaseFromInput(serverValue.ifEmpty { parsed.server })
                        parsed.copy(type = XTREAM, server = base, playlistUrl = "")
                    } else parsed
                }
            } else if (serverValue.isNotEmpty()) {
                val withScheme = if (Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE).containsMatchIn(serverValue)) serverValue else "http://$serverValue"
                result = when {
                    username.isNotEmpty() && password.isNotEmpty() -> make(XTREAM, xtreamBaseFromInput(withScheme), username, password, "", "", "")
                    mac.isNotEmpty() -> make(STALKER, withScheme.trimEnd('/'), "", "", normalizeMac(mac), "", "")
                    else -> null
                }
            }
        } else if (serverValue.isNotEmpty() && username.isNotEmpty() && password.isNotEmpty()) {
            val withScheme = if (Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE).containsMatchIn(serverValue)) serverValue else "http://$serverValue"
            result = make(XTREAM, xtreamBaseFromInput(withScheme), username, password, "", "", "")
        } else if (serverValue.isNotEmpty() && mac.isNotEmpty()) {
            val withScheme = if (Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE).containsMatchIn(serverValue)) serverValue else "http://$serverValue"
            result = make(STALKER, withScheme.trimEnd('/'), "", "", normalizeMac(mac), "", "")
        }

        var out = result ?: return null
        if (username.isNotEmpty() && out.type == XTREAM) out = out.copy(username = username)
        if (password.isNotEmpty() && out.type == XTREAM) out = out.copy(password = password)
        if (mac.isNotEmpty() && out.type == STALKER) {
            val normalized = normalizeMac(mac)
            if (MAC_VALID.matches(normalized)) out = out.copy(mac = normalized)
        }
        if (name.isNotEmpty()) out = out.copy(name = name)
        return out
    }

    private fun tryJson(text: String): ParsedSubscription? {
        val trimmed = text.trim()
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return null
        return runCatching {
            when (val root = JsonReader(trimmed).parse()) {
                is Map<*, *> -> parseJsonObject(root)
                is List<*> -> {
                    var found: ParsedSubscription? = null
                    for (item in root) {
                        if (item is Map<*, *>) {
                            found = parseJsonObject(item)
                            if (found != null) break
                        }
                    }
                    found
                }
                else -> null
            }
        }.getOrNull()
    }

    private fun tryDeepLink(text: String): ParsedSubscription? {
        val m = Regex("^([a-z][a-z0-9+.-]*)://[^?#]*\\?([^#]+)$", RegexOption.IGNORE_CASE).matchEntire(text.trim()) ?: return null
        val scheme = m.groupValues[1].lowercase(Locale.ROOT)
        if (scheme == "http" || scheme == "https") return null
        val params = queryMap(m.groupValues[2])
        for (key in listOf("payload", "data", "subscription", "sub", "json")) {
            val payload = params[key] ?: continue
            val parsed = tryJson(safeDecode(payload))
            if (parsed != null) return parsed
        }
        return null
    }

    /** Parses any subscription text. Returns null when nothing usable is found. */
    @JvmStatic
    @JvmOverloads
    fun parse(rawInput: String, allowFreeText: Boolean = true): ParsedSubscription? {
        val raw = cleanText(rawInput)
        if (raw.isEmpty()) return null
        // Raw playlist file content (#EXTM3U...) is not a link; it is handled by raw-playlist fields.
        if (raw.startsWith("#EXTM3U", ignoreCase = true)) return null

        tryJson(raw)?.let { return it }
        tryDeepLink(raw)?.let { return it }

        val cleanedForUrls = raw.replace(Regex("&amp;", RegexOption.IGNORE_CASE), "&")
        URL_RE.find(cleanedForUrls)?.let { match ->
            val token = match.value.replace(TRAILING_PUNCT, "")
            splitUrl(token)?.let { parts ->
                val parsed = parseParts(parts, raw) ?: return@let
                if (parsed.type == "unknown") {
                    val mac = extractMac(raw)
                    if (mac.isNotEmpty()) return parsed.copy(type = STALKER, mac = mac, server = parsed.server.trimEnd('/'))
                    val labelledCreds = extractLabelledCredentials(raw)
                    if (labelledCreds.first.isNotEmpty() && labelledCreds.second.isNotEmpty()) {
                        return parsed.copy(type = XTREAM, server = xtreamBaseFromInput(parsed.server), username = labelledCreds.first, password = labelledCreds.second)
                    }
                }
                return parsed
            }
        }

        for (tokenRaw in cleanedForUrls.split(Regex("\\s+"))) {
            val token = tokenRaw.replace(LEADING_PUNCT, "").replace(TRAILING_PUNCT, "")
            if (token.contains("://")) continue
            if ((token.contains('/') || token.contains('.')) && BARE_HOST_RE.matches(token)) {
                splitUrl(token)?.let { return parseParts(it, raw) }
            }
        }

        if (!allowFreeText) return null

        val labelled = extractLabelled(raw)
        val username = labelled["username"].orEmpty()
        val password = labelled["password"].orEmpty()
        val mac = extractMac(raw)
        if (username.isNotEmpty() && password.isNotEmpty()) {
            var server = ""
            if (!labelled["host"].isNullOrBlank()) {
                val hostToken = labelled["host"].orEmpty().replace(TRAILING_PUNCT, "")
                val withScheme = if (Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE).containsMatchIn(hostToken)) hostToken else "http://$hostToken"
                if (splitUrl(withScheme) != null) server = xtreamBaseFromInput(withScheme)
            }
            return make(XTREAM, server, username, password, "", "", raw)
        }
        if (mac.isNotEmpty()) {
            var portal = ""
            if (!labelled["host"].isNullOrBlank()) {
                val hostToken = labelled["host"].orEmpty().replace(TRAILING_PUNCT, "")
                portal = (if (Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE).containsMatchIn(hostToken)) hostToken else "http://$hostToken").trimEnd('/')
            }
            return make(STALKER, portal, "", "", mac, "", raw)
        }
        return null
    }
}
