package com.alin8k.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException

private suspend fun loadOptionalWorldSubtitles(
    addon: WorldAddonManifest,
    meta: WorldAddonMeta
): List<WorldAddonSubtitle> = if (!addon.supportsResource("subtitles")) emptyList() else try {
    WorldAddonRepository.loadSubtitles(addon, meta)
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    emptyList()
}

@Composable
fun WorldAddonManager(
    subscriptions: List<Subscription>,
    searchQuery: String,
    onPlay: (TvChannel, List<TvChannel>) -> Unit,
    onPlayWithSubtitle: (TvChannel, List<TvChannel>, WorldAddonSubtitle?) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { context.getSharedPreferences("rokhou_world_addons", android.content.Context.MODE_PRIVATE) }
    val savedUrls = remember { mutableStateListOf<String>().apply { addAll(prefs.getStringSet("urls", emptySet()).orEmpty().sorted()) } }
    var inputUrl by remember { mutableStateOf("") }
    var manifest by remember { mutableStateOf<WorldAddonManifest?>(null) }
    var selectedContentAddon by remember { mutableStateOf<WorldAddonManifest?>(null) }
    var selectedCatalog by remember { mutableStateOf<WorldAddonCatalog?>(null) }
    var metas by remember { mutableStateOf<List<WorldAddonMeta>>(emptyList()) }
    var catalogMetas by remember { mutableStateOf<List<WorldAddonMeta>>(emptyList()) }
    var selectedMeta by remember { mutableStateOf<WorldAddonMeta?>(null) }
    var streams by remember { mutableStateOf<List<WorldAddonStream>>(emptyList()) }
    var detail by remember { mutableStateOf<WorldAddonDetail?>(null) }
    var availableSubtitles by remember { mutableStateOf<List<WorldAddonSubtitle>>(emptyList()) }
    var selectedSubtitle by remember { mutableStateOf<WorldAddonSubtitle?>(null) }
    var selectedSeason by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val accent = Color(0xFF55C9F4)
    val visibleMetas = remember(metas, searchQuery) {
        if (searchQuery.isBlank()) metas else metas.filter { meta ->
            meta.name.contains(searchQuery, true) || meta.description.orEmpty().contains(searchQuery, true) ||
                meta.type.contains(searchQuery, true)
        }
    }

    fun loadAddon(url: String) {
        scope.launch {
            loading = true
            error = null
            try {
                manifest = WorldAddonRepository.loadManifest(url)
                inputUrl = url
                selectedContentAddon = manifest
                selectedCatalog = null
                metas = emptyList()
                catalogMetas = emptyList()
                selectedMeta = null
                streams = emptyList()
                detail = null
                availableSubtitles = emptyList()
                selectedSubtitle = null
                if (url !in savedUrls) savedUrls.add(url)
                prefs.edit().putStringSet("urls", savedUrls.toSet()).apply()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.message ?: "Impossible de charger le manifeste."
            } finally { loading = false }
        }
    }

    LaunchedEffect(savedUrls.toList()) {
        if (manifest == null && savedUrls.isNotEmpty() && !loading) {
            loadAddon(savedUrls.first())
        }
    }

    LaunchedEffect(searchQuery, manifest, savedUrls.toList()) {
        if (searchQuery.isBlank()) {
            // Restore the selected catalog after a cross-add-on search is cleared.
            metas = catalogMetas
            return@LaunchedEffect
        }
        val activeAddon = manifest
        val sourceUrls = (savedUrls.toList() + listOfNotNull(activeAddon?.baseUrl)).distinct()
        if (sourceUrls.isEmpty()) {
            metas = emptyList()
            return@LaunchedEffect
        }
        delay(350)
        loading = true
        error = null
        try {
            val matches = mutableListOf<WorldAddonMeta>()
            var sourceFailures = 0
            sourceUrls.forEach { sourceUrl ->
                val normalizedBase = runCatching {
                    WorldAddonRepository.manifestUrl(sourceUrl).removeSuffix("/manifest.json")
                }.getOrNull()
                val sourceAddon = activeAddon?.takeIf { it.baseUrl == normalizedBase } ?: try {
                    WorldAddonRepository.loadManifest(sourceUrl)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    sourceFailures++
                    return@forEach
                }
                if (!sourceAddon.supportsResource("catalog")) {
                    sourceFailures++
                    return@forEach
                }
                sourceAddon.catalogs.forEach { catalog ->
                    val catalogItems = try {
                        WorldAddonRepository.loadCatalog(sourceAddon, catalog)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        sourceFailures++
                        emptyList()
                    }
                    matches += catalogItems
                }
            }
            metas = matches.distinctBy { (it.sourceBaseUrl.orEmpty()) + ":" + it.type + ":" + it.id }
                .filter { meta -> meta.name.contains(searchQuery, true) ||
                    meta.description.orEmpty().contains(searchQuery, true) ||
                    meta.type.contains(searchQuery, true) }
            selectedCatalog = null
            selectedMeta = null
            streams = emptyList()
            detail = null
            availableSubtitles = emptyList()
            if (metas.isEmpty() && sourceFailures > 0) {
                error = "Aucun résultat chargé : $sourceFailures source(s) ou catalogue(s) indisponible(s)."
            } else if (metas.isEmpty()) {
                error = "Aucun résultat pour cette recherche dans les sources enregistrées."
            }
        } finally { loading = false }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("SOURCES IPTV", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        LazyColumn(Modifier.heightIn(max = 150.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            items(subscriptions, key = { it.id }) { source ->
                Row(Modifier.fillMaxWidth().background(Color(0x6613192A), RoundedCornerShape(7.dp)).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(source.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text(source.type + " • " + source.status + " • " + source.channelCount,
                            color = Color(0xFF9DA6C8), fontSize = 9.sp)
                    }
                    TextButton(onClick = onOpenSettings) { Text("Gérer", fontSize = 9.sp) }
                }
            }
        }
        Divider(color = Color.White.copy(alpha = .12f))
        Text("ADD-ONS STREMIO COMPATIBLES", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("Ajoutez un manifeste d'add-on que vous êtes autorisé à utiliser. ROKHOU lit son catalogue et ses flux déclarés, sans contourner DRM ou abonnement.",
            color = Color(0xFFB9C1D3), fontSize = 9.sp)
        OutlinedTextField(value = inputUrl, onValueChange = { inputUrl = it },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("https://serveur-addon/manifest.json", fontSize = 10.sp) })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { loadAddon(inputUrl) }, enabled = inputUrl.isNotBlank() && !loading) {
                if (loading) CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp)
                else Text("Vérifier / Ajouter")
            }
            OutlinedButton(onClick = onOpenSettings) { Text("Ajouter IPTV") }
        }
        error?.let { Text(it, color = Color(0xFFFF9A9A), fontSize = 9.sp) }
        manifest?.let { addon ->
            Text(addon.name + " • v" + addon.version, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            if (addon.description.isNotBlank()) Text(addon.description, color = Color(0xFF9DA6C8), fontSize = 9.sp, maxLines = 2)
            Text("Capacités : " + addon.resources.ifEmpty { listOf("catalogue") }.joinToString(" • "),
                color = Color(0xFF9DA6C8), fontSize = 8.sp)
            if (addon.types.isNotEmpty()) Text("Types : " + addon.types.joinToString(" • "),
                color = Color(0xFF9DA6C8), fontSize = 8.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                addon.catalogs.forEach { catalog ->
                    FilterChip(selected = selectedCatalog == catalog, onClick = {
                        selectedCatalog = catalog
                        selectedContentAddon = addon
                        selectedMeta = null
                        catalogMetas = emptyList()
                        streams = emptyList()
                        detail = null
                        availableSubtitles = emptyList()
                        selectedSubtitle = null
                        scope.launch {
                            loading = true
                            error = null
                            try {
                                val loadedCatalog = WorldAddonRepository.loadCatalog(addon, catalog)
                                catalogMetas = loadedCatalog
                                metas = loadedCatalog
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                error = failure.message ?: "Catalogue indisponible."
                            } finally { loading = false }
                        }
                    }, label = { Text(catalog.name, fontSize = 9.sp) })
                }
            }
            detail?.let { info ->
                Text(info.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                info.releaseInfo?.let { Text(it, color = accent, fontSize = 10.sp) }
                info.imdbRating?.let { Text("IMDb $it", color = Color(0xFFE9BE68), fontSize = 10.sp) }
                info.genres.takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(" • "), color = Color(0xFF9DA6C8), fontSize = 9.sp) }
                info.runtime?.let { Text(it, color = Color(0xFF9DA6C8), fontSize = 9.sp) }
                info.description?.let { Text(it, color = Color.White, fontSize = 10.sp) }
                if (info.episodes.isNotEmpty()) {
                    val seasons = info.episodes.map { it.season }.distinct().sorted()
                    Text("SAISONS • ${info.episodes.size} ÉPISODES", color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        seasons.forEach { season ->
                            FilterChip(selected = selectedSeason == season, onClick = { selectedSeason = season },
                                label = { Text("Saison $season", fontSize = 9.sp) })
                        }
                    }
                    info.episodes.filter { it.season == selectedSeason }.forEach { episode ->
                        Row(Modifier.fillMaxWidth().clickable {
                            val episodeMeta = WorldAddonMeta(episode.id, selectedMeta?.type ?: info.type,
                                episode.title, info.poster, info.background, episode.overview)
                            selectedMeta = episodeMeta
                            scope.launch {
                                loading = true
                                error = null
                                try {
                                    val episodeAddon = selectedContentAddon ?: addon
                                    if (!episodeAddon.supportsResource("stream")) {
                                        error = "Cette source ne déclare pas de flux vidéo pour les épisodes."
                                        streams = emptyList()
                                    } else {
                                        streams = WorldAddonRepository.loadStreams(episodeAddon, episodeMeta)
                                    }
                                    val declaredSubtitles = loadOptionalWorldSubtitles(episodeAddon, episodeMeta)
                                    availableSubtitles = (declaredSubtitles + streams.flatMap { it.subtitles }).distinctBy { it.url }
                                    selectedSubtitle = null
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (failure: Exception) {
                                    error = failure.message ?: "Flux de l'épisode indisponibles."
                                } finally { loading = false }
                            }
                        }.focusable().padding(vertical = 7.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("S${episode.season} • E${episode.episode}", color = accent, fontSize = 9.sp)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(episode.title, color = Color.White, fontSize = 10.sp)
                                episode.released?.let { Text(it, color = Color(0xFF9DA6C8), fontSize = 8.sp) }
                            }
                            Text("▶", color = accent, fontSize = 12.sp)
                        }
                    }
                }
            }
            if (availableSubtitles.isNotEmpty()) {
                Text("SOUS-TITRES", color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    FilterChip(selected = selectedSubtitle == null, onClick = { selectedSubtitle = null },
                        label = { Text("Sans", fontSize = 9.sp) })
                    availableSubtitles.forEach { subtitle ->
                        FilterChip(selected = selectedSubtitle == subtitle, onClick = { selectedSubtitle = subtitle },
                            label = { Text(subtitle.language, fontSize = 9.sp) })
                    }
                }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(visibleMetas, key = { (it.sourceBaseUrl.orEmpty()) + ":" + it.type + ":" + it.id }) { meta ->
                    Row(Modifier.fillMaxWidth().clickable {
                        selectedMeta = meta
                        selectedSeason = 1
                        scope.launch {
                            loading = true
                            error = null
                            try {
                                val contentAddon = meta.sourceBaseUrl?.let { sourceUrl ->
                                    if (sourceUrl == addon.baseUrl) addon else WorldAddonRepository.loadManifest(sourceUrl)
                                } ?: addon
                                selectedContentAddon = contentAddon
                                detail = if (!contentAddon.supportsResource("meta")) {
                                    error = "Cette source ne déclare pas de fiches détaillées; tentative de lecture directe."
                                    null
                                } else try {
                                    WorldAddonRepository.loadMeta(contentAddon, meta)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (metadataFailure: Exception) {
                                    error = metadataFailure.message ?: "Fiche détaillée indisponible; tentative de chargement des flux."
                                    null
                                }
                                selectedSeason = detail?.episodes?.firstOrNull()?.season ?: 1
                                if (detail?.episodes.isNullOrEmpty()) {
                                    streams = if (contentAddon.supportsResource("stream")) {
                                        WorldAddonRepository.loadStreams(contentAddon, meta)
                                    } else {
                                        error = "Cette source ne déclare pas de capacité de lecture vidéo."
                                        emptyList()
                                    }
                                    val declaredSubtitles = loadOptionalWorldSubtitles(contentAddon, meta)
                                    availableSubtitles = (declaredSubtitles + streams.flatMap { it.subtitles }).distinctBy { it.url }
                                } else {
                                    streams = emptyList()
                                    availableSubtitles = emptyList()
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                error = failure.message ?: "Détails indisponibles."
                            } finally { loading = false }
                        }
                    }.focusable().padding(7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(meta.name, color = Color.White, fontSize = 10.sp, modifier = Modifier.weight(1f))
                        Text("Voir les flux", color = accent, fontSize = 9.sp)
                    }
                }
                items(streams, key = { it.url }) { stream ->
                    TextButton(onClick = {
                        val meta = selectedMeta ?: return@TextButton
                        val contentAddon = selectedContentAddon ?: addon
                        val mediaKind = if (meta.type.equals("series", true)) "series_episode" else "movie"
                        val queue = streams.map { item ->
                            TvChannel(
                                name = item.title,
                                url = item.url,
                                category = "ROKHOU WORLD • " + contentAddon.name,
                                mediaKind = mediaKind
                            )
                        }
                        val channel = queue.firstOrNull { it.url == stream.url } ?: TvChannel(
                            name = stream.title, url = stream.url,
                            category = "ROKHOU WORLD • " + contentAddon.name, mediaKind = mediaKind
                        )
                        onPlayWithSubtitle(channel, queue.ifEmpty { listOf(channel) }, selectedSubtitle)
                    }) { Text("▶ " + stream.title + " • " + stream.name, color = accent, fontSize = 9.sp) }
                }
            }
        }
        if (savedUrls.isNotEmpty()) {
            Text("ADD-ONS ENREGISTRÉS", color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            savedUrls.forEach { saved ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(saved, color = Color(0xFF9DA6C8), fontSize = 8.sp, modifier = Modifier.weight(1f), maxLines = 1)
                    TextButton(onClick = { loadAddon(saved) }) { Text("Ouvrir", fontSize = 9.sp) }
                    TextButton(onClick = {
                        savedUrls.remove(saved)
                        prefs.edit().putStringSet("urls", savedUrls.toSet()).apply()
                    }) { Text("Retirer", color = Color(0xFFFF9A9A), fontSize = 9.sp) }
                }
            }
        }
    }
}
