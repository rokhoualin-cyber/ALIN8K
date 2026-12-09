package com.alin8k.tv

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val WORLD_DEFAULT_ADDON = "https://v3-cinemeta.strem.io/manifest.json"
private data class WorldAddon(val url: String, val name: String, val types: Set<String>, val resources: Set<String>, val catalogs: List<JSONObject>)
private data class WorldItem(val id: String, val type: String, val name: String, val poster: String, val year: String, val addonUrl: String)
private data class WorldStream(val title: String, val url: String, val addonName: String)

private fun worldHttpJson(address: String): JSONObject {
    require(address.startsWith("https://") || address.startsWith("http://")) { "URL invalide." }
    val connection = (URL(address).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10000
        readTimeout = 15000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "ROKHOU-CINEMA/1.2")
        setRequestProperty("Accept", "application/json")
    }
    try {
        val code = connection.responseCode
        if (code !in 200..299) error("Serveur indisponible (HTTP $code).")
        return JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
    } finally { connection.disconnect() }
}

private suspend fun worldLoadAddon(address: String): WorldAddon = withContext(Dispatchers.IO) {
    val normalized = address.trim().removeSuffix("/")
    require(normalized.startsWith("https://")) { "Pour votre sécurité, utilisez une adresse HTTPS." }
    val manifest = worldHttpJson(normalized)
    val typesJson = manifest.optJSONArray("types")
    val types = buildSet { if (typesJson != null) for (i in 0 until typesJson.length()) add(typesJson.optString(i)) }
    val resourcesJson = manifest.optJSONArray("resources")
    val resources = buildSet {
        if (resourcesJson != null) for (i in 0 until resourcesJson.length()) {
            val value = resourcesJson.opt(i)
            add(if (value is JSONObject) value.optString("name") else value.toString())
        }
    }
    val catalogsJson = manifest.optJSONArray("catalogs")
    val catalogs = buildList { if (catalogsJson != null) for (i in 0 until catalogsJson.length()) add(catalogsJson.getJSONObject(i)) }
    WorldAddon(normalized, manifest.optString("name", "Source externe"), types, resources, catalogs)
}

private suspend fun worldLoadCatalog(addons: List<WorldAddon>, type: String, query: String): Pair<List<WorldItem>, String?> =
    withContext(Dispatchers.IO) {
        val result = mutableListOf<WorldItem>()
        var firstError: String? = null
        addons.filter { it.types.contains(type) && it.resources.contains("catalog") }.forEach { addon ->
            val catalog = addon.catalogs.firstOrNull { it.optString("type") == type } ?: return@forEach
            val catalogId = catalog.optString("id")
            if (catalogId.isBlank()) return@forEach
            val searchPart = if (query.isBlank()) "" else "/search=" + URLEncoder.encode(query, "UTF-8")
            val endpoint = "${addon.url}/catalog/$type/$catalogId$searchPart.json"
            runCatching {
                val response = worldHttpJson(endpoint)
                val metas = response.optJSONArray("metas") ?: response.optJSONArray("items")
                if (metas != null) for (i in 0 until metas.length()) {
                    val item = metas.optJSONObject(i) ?: continue
                    val id = item.optString("id")
                    if (id.isNotBlank()) result += WorldItem(id, type, item.optString("name", "Sans titre"),
                        item.optString("poster"), item.optString("releaseInfo"), addon.url)
                }
            }.onFailure { if (firstError == null) firstError = it.message ?: "Erreur de catalogue." }
        }
        result.distinctBy { "${it.type}:${it.id}" } to firstError
    }

private suspend fun worldLoadStreams(addons: List<WorldAddon>, item: WorldItem): List<WorldStream> =
    withContext(Dispatchers.IO) {
        buildList {
            addons.filter { it.resources.contains("stream") && (it.types.contains(item.type) || (item.type == "tv" && it.types.contains("channel"))) }
                .forEach { addon ->
                    runCatching {
                        val response = worldHttpJson("${addon.url}/stream/${item.type}/${URLEncoder.encode(item.id, "UTF-8")}.json")
                        val streams = response.optJSONArray("streams") ?: return@runCatching
                        for (i in 0 until streams.length()) {
                            val stream = streams.optJSONObject(i) ?: continue
                            val streamUrl = stream.optString("url")
                            if (streamUrl.startsWith("https://") || streamUrl.startsWith("http://")) {
                                add(WorldStream(stream.optString("title").ifBlank { stream.optString("name", "Lecture disponible") },
                                    streamUrl, addon.name))
                            }
                        }
                    }
                }
        }
    }


private data class FreeWorldChannel(val name: String, val group: String, val url: String)
private val freeWorldPlaylists = listOf(
    "Algérie" to "https://iptv-org.github.io/iptv/countries/dz.m3u",
    "France" to "https://iptv-org.github.io/iptv/countries/fr.m3u",
    "États-Unis" to "https://iptv-org.github.io/iptv/countries/us.m3u",
    "Langue arabe" to "https://iptv-org.github.io/iptv/languages/ara.m3u"
)
private suspend fun worldLoadFreePlaylist(address: String): List<FreeWorldChannel> = withContext(Dispatchers.IO) {
    require(address.startsWith("https://")) { "Source HTTPS obligatoire." }
    val connection = (URL(address).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10000
        readTimeout = 20000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "ROKHOU-CINEMA/1.2")
    }
    try {
        val code = connection.responseCode
        if (code !in 200..299) error("Playlist indisponible (HTTP $code).")
        val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        require(text.length <= 8_000_000) { "Playlist trop volumineuse." }
        val result = mutableListOf<FreeWorldChannel>()
        var name = ""
        var group = ""
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("#EXTINF", true) -> {
                    val comma = line.lastIndexOf(',')
                    name = if (comma >= 0) line.substring(comma + 1).trim() else "Chaîne gratuite"
                    group = Regex("group-title=\"([^\"]*)\"", RegexOption.IGNORE_CASE)
                        .find(line)?.groupValues?.getOrNull(1).orEmpty()
                }
                line.startsWith("https://") || line.startsWith("http://") -> {
                    if (name.isNotBlank()) result += FreeWorldChannel(name, group, line)
                    name = ""
                    group = ""
                }
            }
        }
        result.distinctBy { it.url }.take(5000)
    } finally { connection.disconnect() }
}
@Composable
private fun WorldFreeIptvPage() {
    val context = LocalContext.current
    var selectedCountry by remember { mutableStateOf(freeWorldPlaylists.first().first) }
    var channels by remember { mutableStateOf<List<FreeWorldChannel>>(emptyList()) }
    var loadingFree by remember { mutableStateOf(false) }
    var freeError by remember { mutableStateOf("Choisissez une liste gratuite pour charger les chaînes.") }
    var queryFree by remember { mutableStateOf("") }
    LaunchedEffect(selectedCountry) {
        val source = freeWorldPlaylists.first { it.first == selectedCountry }.second
        loadingFree = true
        runCatching { worldLoadFreePlaylist(source) }
            .onSuccess {
                channels = it
                freeError = if (it.isEmpty()) "Aucune chaîne trouvée dans cette liste." else "${it.size} chaînes publiques chargées. Disponibilité variable selon le pays."
            }
            .onFailure {
                channels = emptyList()
                freeError = it.message ?: "Impossible de charger la liste."
            }
        loadingFree = false
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("FREE IPTV", color = Color(0xFFE9BE68), fontSize = 20.sp, fontWeight = FontWeight.Black)
        Text("Chaînes gratuites publiquement référencées • sources HTTPS", color = Color(0xFFB8C0D4), fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            freeWorldPlaylists.forEach { (country, _) ->
                FilterChip(selected = selectedCountry == country, onClick = { selectedCountry = country },
                    label = { Text(country, fontSize = 10.sp) })
            }
        }
        OutlinedTextField(value = queryFree, onValueChange = { queryFree = it },
            modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Rechercher une chaîne") })
        Text(freeError, color = Color(0xFFB8C0D4), fontSize = 11.sp)
        if (loadingFree) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(channels.filter { queryFree.isBlank() || it.name.contains(queryFree, true) || it.group.contains(queryFree, true) },
                key = { it.url }) { channel ->
                Card(modifier = Modifier.fillMaxWidth().clickable {
                    val item = WorldItem(channel.url, "channel", channel.name, "", channel.group, "IPTV-org")
                    val stream = WorldStream(channel.name, channel.url, "IPTV-org • liste publique")
                    runCatching { worldStartPlayback(context, stream, item) }
                        .onFailure { freeError = it.message ?: "Lecture impossible." }
                }, colors = CardDefaults.cardColors(containerColor = Color(0xFF171B29))) {
                    Row(Modifier.fillMaxWidth().padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(channel.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            if (channel.group.isNotBlank()) Text(channel.group, color = Color(0xFF9DA6C8), fontSize = 10.sp)
                        }
                        Text("▶  REGARDER", color = Color(0xFFE9BE68), fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

private fun worldStartPlayback(context: Context, stream: WorldStream, item: WorldItem) {
    val payload = JSONObject().put("stream_url", stream.url).put("stream_title", item.name)
        .put("media_kind", item.type).put("request_headers", JSONObject())
        .put("queue_urls", org.json.JSONArray(listOf(stream.url)))
        .put("queue_titles", org.json.JSONArray(listOf(item.name)))
        .put("queue_headers", org.json.JSONArray().put(JSONObject())).put("queue_index", 0)
    val id = savePlaybackPayload(context, payload) ?: error("Impossible de préparer la lecture.")
    PlaybackActivity.stopExistingPlayback()
    context.startActivity(Intent(context, PlaybackActivity::class.java).apply {
        putExtra("playback_payload_id", id)
        putExtra("active_profile", "Principal")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    })
}

@Composable
fun RokhouWorldPage() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("rokhou_world_sources", Context.MODE_PRIVATE) }
    var addonUrls by remember { mutableStateOf(prefs.getStringSet("addons", setOf(WORLD_DEFAULT_ADDON))?.toList() ?: listOf(WORLD_DEFAULT_ADDON)) }
    var addons by remember { mutableStateOf<List<WorldAddon>>(emptyList()) }
    var activeTab by remember { mutableStateOf("movie") }
    var search by remember { mutableStateOf("") }
    var addUrl by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<WorldItem>>(emptyList()) }
    var selectedItem by remember { mutableStateOf<WorldItem?>(null) }
    var streams by remember { mutableStateOf<List<WorldStream>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Connectez une source pour découvrir son catalogue.") }
    val scope = rememberCoroutineScope()
    val tabs = listOf("movie" to "Films", "series" to "Séries", "channel" to "TV en direct", "free" to "FREE IPTV")

    LaunchedEffect(Unit) {
        loading = true
        val loaded = addonUrls.mapNotNull { runCatching { worldLoadAddon(it) }.getOrNull() }
        addons = loaded
        message = if (loaded.isEmpty()) "Aucune source active. Ajoutez une adresse de manifeste HTTPS." else "Sources connectées : ${loaded.size}"
        loading = false
    }
    LaunchedEffect(activeTab, search, addons) {
        if (addons.isNotEmpty()) {
            loading = true
            val (found, error) = worldLoadCatalog(addons, activeTab, search.trim())
            items = found
            message = if (found.isEmpty()) error ?: "Aucun contenu dans ce catalogue. Essayez une autre source." else "${found.size} résultats"
            loading = false
        } else items = emptyList()
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF090B13)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ROKHOU WORLD", color = Color(0xFFE9BE68), fontSize = 23.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                Text("Portail mondial de découverte et de lecture", color = Color(0xFFB8C0D4), fontSize = 11.sp)
            }
            Text("${addons.size} source(s)", color = Color(0xFF70DDB0), fontSize = 11.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEach { (key, label) ->
                FilterChip(selected = activeTab == key, onClick = { activeTab = key; selectedItem = null; streams = emptyList() },
                    label = { Text(label) })
            }
        }
        if (activeTab == "free") {
            WorldFreeIptvPage()
        } else {
        OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Rechercher un film, une série ou une chaîne") }, singleLine = true)
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF171B29)), shape = RoundedCornerShape(14.dp)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("SOURCES & ADD-ONS", color = Color(0xFFE9BE68), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = addUrl, onValueChange = { addUrl = it }, modifier = Modifier.weight(1f),
                        label = { Text("Adresse du manifeste HTTPS") }, singleLine = true)
                    Button(onClick = {
                        val candidate = addUrl.trim()
                        if (candidate.isNotBlank()) {
                            loading = true
                            // Validation and manifest loading happen before a source is saved.
                            scope.launch {
                                runCatching { worldLoadAddon(candidate) }.onSuccess { addon ->
                                    addonUrls = (addonUrls + addon.url).distinct()
                                    prefs.edit().putStringSet("addons", addonUrls.toSet()).apply()
                                    addons = (addons + addon).distinctBy { it.url }
                                    addUrl = ""
                                    message = "Source ajoutée : ${addon.name}"
                                }.onFailure { message = it.message ?: "Impossible d'ajouter cette source." }
                                loading = false
                            }
                        }
                    }) { Text("Ajouter") }
                }
                Text("Catalogue officiel de métadonnées intégré : Cinemeta. Les sources de lecture doivent fournir leurs propres flux autorisés.",
                    color = Color(0xFF9DA6C8), fontSize = 10.sp)
            }
        }
        selectedItem?.let { item ->
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2030))) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Sources de lecture disponibles", color = Color(0xFFE9BE68), fontSize = 12.sp)
                    if (streams.isEmpty()) Text("Aucun flux direct compatible fourni par les sources connectées.", color = Color(0xFFB8C0D4), fontSize = 11.sp)
                    streams.forEach { stream ->
                        Button(onClick = { worldStartPlayback(context, stream, item) }, modifier = Modifier.fillMaxWidth()) {
                            Text("▶  ${stream.title}  •  ${stream.addonName}")
                        }
                    }
                }
            }
        }
        Text(message, color = Color(0xFFB8C0D4), fontSize = 11.sp)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(items, key = { "${it.type}:${it.id}" }) { item ->
                Card(modifier = Modifier.fillMaxWidth().clickable {
                    selectedItem = item
                    streams = emptyList()
                    loading = true
                    scope.launch {
                        streams = worldLoadStreams(addons, item)
                        loading = false
                    }
                }, colors = CardDefaults.cardColors(containerColor = Color(0xFF151A27))) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                            if (item.year.isNotBlank()) Text(item.year, color = Color(0xFF9DA6C8), fontSize = 11.sp)
                        }
                        Text("DÉTAILS  ›", color = Color(0xFFE9BE68), fontSize = 10.sp)
                    }
                }
            }
        }
        }
    }
}
