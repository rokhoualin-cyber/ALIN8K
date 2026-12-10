package com.alin8k.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val worldTabs = listOf("Découvrir", "Films", "Séries", "TV en direct", "FREE IPTV", "Sources & Add-ons", "Ma bibliothèque")

@Composable
fun RokhouWorldPage(
    channels: List<TvChannel>,
    subscriptions: List<Subscription>,
    favorites: List<TvChannel>,
    recent: List<TvChannel>,
    onToggleFavorite: (TvChannel) -> Unit,
    onRemoveRecent: (TvChannel) -> Unit,
    onPlay: (TvChannel, List<TvChannel>) -> Unit,
    onPlayWithSubtitle: (TvChannel, List<TvChannel>, WorldAddonSubtitle?) -> Unit,
    onOpenSettings: () -> Unit
) {
    var tab by rememberSaveable { mutableStateOf("Découvrir") }
    var query by rememberSaveable { mutableStateOf("") }
    var libraryView by rememberSaveable { mutableStateOf("Favoris") }
    var freePlaylistUrl by rememberSaveable { mutableStateOf("") }
    var freeRightsAccepted by rememberSaveable { mutableStateOf(false) }
    var freePlaylistChannels by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    var freePlaylistLoading by remember { mutableStateOf(false) }
    var freePlaylistError by remember { mutableStateOf<String?>(null) }
    val freePlaylistScope = rememberCoroutineScope()
    val accent = Color(0xFF55C9F4)
    val filtered = remember(channels, tab, query, subscriptions, favorites, recent, libraryView) {
        val section = when (tab) {
            "Films" -> channels.filter { it.mediaKind == "movie" }
            "Séries" -> channels.filter { it.mediaKind == "series_episode" }
            "TV en direct" -> channels.filter { it.mediaKind == "live" }
            "FREE IPTV" -> channels.filter { channel ->
                val source = subscriptions.firstOrNull { it.id == channel.sourceId }
                source?.type.equals("M3U", true) &&
                    (source?.name.orEmpty() + " " + source?.address.orEmpty() + " " +
                        channel.category + " " + channel.groupName.orEmpty())
                        .contains(Regex("free|gratuit|libre|public", RegexOption.IGNORE_CASE))
            }
            "Ma bibliothèque" -> if (libraryView == "Historique") recent else favorites
            else -> channels
        }
        if (query.isBlank()) section else section.filter {
            it.name.contains(query, true) || it.category.contains(query, true) ||
                it.groupName.orEmpty().contains(query, true)
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("ROKHOU CINEMA • UNIVERS CONNECTÉ", color = accent,
                    fontSize = 9.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                Text("ROKHOU WORLD", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black)
                Text("Découvrez les contenus réellement présents dans vos sources.", color = Color(0xFF9DA6C8), fontSize = 10.sp)
            }
            Text("\${filtered.size} éléments", color = accent, fontSize = 10.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            worldTabs.take(4).forEach { name ->
                FilterChip(selected = tab == name, onClick = { tab = name; query = "" },
                    label = { Text(name, fontSize = 9.sp) })
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            worldTabs.drop(4).forEach { name ->
                FilterChip(selected = tab == name, onClick = { tab = name; query = "" },
                    label = { Text(name, fontSize = 9.sp) })
            }
        }
        if (tab == "Ma bibliothèque") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Favoris", "Historique").forEach { section ->
                    FilterChip(selected = libraryView == section, onClick = { libraryView = section },
                        label = { Text(section, fontSize = 9.sp) })
                }
            }
        }
        OutlinedTextField(value = query, onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), singleLine = true,
            placeholder = { Text("Rechercher dans ROKHOU WORLD…", fontSize = 11.sp) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = accent) })
        when (tab) {
            "Sources & Add-ons" -> WorldAddonManager(subscriptions, query, onPlay, onPlayWithSubtitle, onOpenSettings)
            "FREE IPTV" -> {
                Text("FREE IPTV • SOURCES PUBLIQUES AUTORISÉES",
                    color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("Collez un lien M3U/M3U8 public dont vous avez le droit d'utilisation. La vérification confirme seulement que le lien répond et contient une playlist lisible; elle ne certifie pas les droits du fournisseur.",
                    color = Color(0xFFB9C1D3), fontSize = 9.sp)
                OutlinedTextField(
                    value = freePlaylistUrl,
                    onValueChange = { freePlaylistUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("https://exemple.org/playlist.m3u", fontSize = 10.sp) }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = freeRightsAccepted, onCheckedChange = { freeRightsAccepted = it })
                    Text("Je confirme que cette source est publique et autorisée.",
                        color = Color.White, fontSize = 9.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            freePlaylistScope.launch {
                                freePlaylistLoading = true
                                freePlaylistError = null
                                try {
                                    freePlaylistChannels = IptvRepository.loadAuthorizedPublicPlaylist(freePlaylistUrl)
                                } catch (failure: Exception) {
                                    freePlaylistError = failure.message ?: "Impossible de charger cette playlist."
                                    freePlaylistChannels = emptyList()
                                } finally {
                                    freePlaylistLoading = false
                                }
                            }
                        },
                        enabled = freeRightsAccepted && freePlaylistUrl.isNotBlank() && !freePlaylistLoading
                    ) {
                        if (freePlaylistLoading) CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp)
                        else Text("Vérifier et charger")
                    }
                    OutlinedButton(onClick = onOpenSettings) { Text("Mes sources") }
                }
                freePlaylistError?.let { Text(it, color = Color(0xFFFF9A9A), fontSize = 9.sp) }
                val visibleFreeChannels = (freePlaylistChannels + filtered).distinctBy { it.url }
                Text("${visibleFreeChannels.size} chaînes disponibles", color = accent, fontSize = 10.sp)
                if (visibleFreeChannels.isEmpty()) {
                    Text("Aucune chaîne gratuite chargée. Ajoutez une playlist publique M3U/M3U8 autorisée.",
                        color = Color(0xFF9DA6C8), fontSize = 10.sp)
                } else {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(visibleFreeChannels, key = { it.url }) { channel ->
                            WorldChannelRow(channel, accent) { onPlay(channel, visibleFreeChannels) }
                        }
                    }
                }
            }
            else -> {
                if (filtered.isEmpty()) {
                    Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        Icon(Icons.Default.MovieFilter, null, tint = accent, modifier = Modifier.size(38.dp))
                        Text("Aucun contenu dans cette rubrique", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("Ajoutez une source compatible puis actualisez votre catalogue.", color = Color(0xFF9DA6C8), fontSize = 10.sp)
                        OutlinedButton(onClick = onOpenSettings) { Text("Gérer les sources") }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered, key = { "\${it.sourceId}:\${it.url}" }) { channel ->
                            WorldChannelRow(channel, accent, favorites.any { it.url == channel.url }, { onToggleFavorite(channel) },
                                if (tab == "Ma bibliothèque" && libraryView == "Historique") ({ onRemoveRecent(channel) }) else null) { onPlay(channel, filtered) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorldChannelRow(channel: TvChannel, accent: Color, isFavorite: Boolean = false, onFavorite: () -> Unit = {}, onRemoveRecent: (() -> Unit)? = null, onPlay: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
        .background(Color(0x6613192A)).clickable(onClick = onPlay).focusable()
        .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(when (channel.mediaKind) {
            "movie" -> Icons.Default.Movie
            "series_episode" -> Icons.Default.Theaters
            else -> Icons.Default.LiveTv
        }, null, tint = accent, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(channel.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
            Text(channel.category.ifBlank { channel.groupName.orEmpty() }, color = Color(0xFF9DA6C8), fontSize = 9.sp, maxLines = 1)
        }
        IconButton(onClick = onFavorite) { Icon(if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favori", tint = if (isFavorite) Color(0xFFFF7E9D) else accent) }
        onRemoveRecent?.let { remove -> IconButton(onClick = remove) { Icon(Icons.Default.DeleteOutline, "Retirer de l'historique", tint = Color(0xFFFF9A9A)) } }
        IconButton(onClick = onPlay) { Icon(Icons.Default.PlayCircle, "Lire", tint = accent) }
    }
}
