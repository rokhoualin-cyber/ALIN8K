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

private val worldTabs = listOf("Découvrir", "Films", "Séries", "TV en direct", "FREE IPTV", "Sources & Add-ons", "Ma bibliothèque")

@Composable
fun RokhouWorldPage(
    channels: List<TvChannel>,
    subscriptions: List<Subscription>,
    onPlay: (TvChannel, List<TvChannel>) -> Unit,
    onOpenSettings: () -> Unit
) {
    var tab by rememberSaveable { mutableStateOf("Découvrir") }
    var query by rememberSaveable { mutableStateOf("") }
    val accent = Color(0xFF55C9F4)
    val filtered = remember(channels, tab, query, subscriptions) {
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
            "Ma bibliothèque" -> channels.filter { it.mediaKind != "live" }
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
        OutlinedTextField(value = query, onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), singleLine = true,
            placeholder = { Text("Rechercher dans ROKHOU WORLD…", fontSize = 11.sp) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = accent) })
        when (tab) {
            "Sources & Add-ons" -> {
                Text("SOURCES CONNECTÉES", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("Les sources affichées sont celles que vous avez ajoutées dans ROKHOU CINEMA. Les catalogues et liens de lecture dépendent des capacités de chaque fournisseur.",
                    color = Color(0xFFB9C1D3), fontSize = 11.sp)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(subscriptions, key = { it.id }) { source ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .background(Color(0x6613192A)).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Storage, null, tint = accent)
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(source.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text("\${source.type} • \${source.status} • \${source.channelCount} éléments",
                                    color = Color(0xFF9DA6C8), fontSize = 9.sp)
                            }
                            if (source.isWorking == true) Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF55D6A0))
                        }
                    }
                }
                OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Gérer mes sources")
                }
            }
            "FREE IPTV" -> {
                Text("FREE IPTV • SOURCES M3U IDENTIFIÉES COMME GRATUITES",
                    color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("Cette liste ne présente que les chaînes issues de sources M3U dont le nom ou les métadonnées indiquent explicitement Free / Gratuit / Libre / Public. Aucun abonnement payant n'est contourné.",
                    color = Color(0xFFB9C1D3), fontSize = 10.sp)
                if (filtered.isEmpty()) {
                    Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        Icon(Icons.Default.LiveTv, null, tint = accent, modifier = Modifier.size(36.dp))
                        Text("Aucune source IPTV gratuite identifiée", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("Ajoutez une liste M3U/M3U8 publique et autorisée dans les paramètres. Elle apparaîtra ici si ses métadonnées l'identifient comme gratuite.",
                            color = Color(0xFF9DA6C8), fontSize = 10.sp)
                        OutlinedButton(onClick = onOpenSettings) { Text("Ajouter une source") }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered, key = { it.url }) { channel -> WorldChannelRow(channel, accent) { onPlay(channel, filtered) } }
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
                            WorldChannelRow(channel, accent) { onPlay(channel, filtered) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorldChannelRow(channel: TvChannel, accent: Color, onPlay: () -> Unit) {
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
        IconButton(onClick = onPlay) { Icon(Icons.Default.PlayCircle, "Lire", tint = accent) }
    }
}
