package com.alin8k.tv

import android.os.Bundle
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

private val Background = Color(0xFF070817)
private val Panel = Color(0xFF11132A)
private val Blue = Color(0xFF16C8FF)
private val Purple = Color(0xFF9A4DFF)
private val Pink = Color(0xFFFF3D9A)
private val Muted = Color(0xFF9DA6C8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Alin8KApp() }
    }
}

data class Subscription(
    val id: Int, val name: String, val type: String, val address: String,
    val username: String = "", val password: String = "",
    val status: String = "Non vérifié",
    val isOfficial: Boolean = false,
    val isWorking: Boolean? = null,
    val channelCount: Int = 0,
    val lastTestAt: Long? = null
)

private val sections = listOf(
     "Accueil" to Icons.Default.Home, "TV en direct" to Icons.Default.LiveTv,
    "Films" to Icons.Default.Movie, "Séries" to Icons.Default.Theaters,
    "Sport" to Icons.Default.SportsSoccer, "Jeunesse" to Icons.Default.ChildCare,
    "Ramadan" to Icons.Default.Mosque, "Coran" to Icons.Default.MenuBook,
    "Explorer" to Icons.Default.Explore, "Favoris" to Icons.Default.Favorite,
    "Récemment vus" to Icons.Default.History, "Paramètres" to Icons.Default.Settings
)

@Composable
fun Alin8KApp() {
    val appContext = LocalContext.current.applicationContext
    var selectedTheme by rememberSaveable { mutableStateOf(appContext.getSharedPreferences("alin8k_ui", android.content.Context.MODE_PRIVATE).getString("theme", "Neon") ?: "Neon") }
    var selected by rememberSaveable { mutableStateOf("Accueil") }
    var quranSection by rememberSaveable { mutableStateOf<String?>(null) }
    val subscriptionStore = remember(appContext) { SubscriptionStore(appContext) }
    val channelLibraryStore = remember(appContext) { ChannelLibraryStore(appContext) }
    // Migrate older entries that stored Xtream get.php credentials as an M3U URL.
    var subscriptions by remember {
        mutableStateOf(subscriptionStore.load().map { IptvRepository.normalizeSubscription(it) })
    }
    var favoriteChannels by remember { mutableStateOf(channelLibraryStore.loadFavorites()) }
    var recentChannels by remember { mutableStateOf(channelLibraryStore.loadRecent()) }
    var selectedSubscriptionId by rememberSaveable {
        mutableIntStateOf(appContext.getSharedPreferences("alin8k_ui", android.content.Context.MODE_PRIVATE)
            .getInt("active_subscription_id", 0))
    }
    LaunchedEffect(subscriptions) { subscriptionStore.save(subscriptions) }
    LaunchedEffect(favoriteChannels, recentChannels) {
        channelLibraryStore.saveFavorites(favoriteChannels)
        channelLibraryStore.saveRecent(recentChannels)
    }
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Subscription?>(null) }
    var channels by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    val activeChannels = remember(channels, selectedSubscriptionId) {
        if (selectedSubscriptionId == 0) channels
        else channels.filter { it.sourceId == selectedSubscriptionId }
    }
    var loadingChannels by remember { mutableStateOf(false) }
    var channelError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val loadChannels: () -> Unit = {
        if (subscriptions.isEmpty()) channelError = "Ajoutez d’abord une source Xtream ou M3U dans les paramètres."
        else scope.launch {
            loadingChannels = true
            channelError = null
            channels = emptyList()
            val loaded = mutableListOf<TvChannel>()
            val failures = mutableListOf<String>()
            subscriptions.forEach { source ->
                try {
                    // Publish live TV as soon as it is fetched; VOD/series catalogue may take longer.
                    val liveChannels = IptvRepository.load(source)
                    if (liveChannels.isEmpty()) {
                        throw IllegalStateException("Le fournisseur n'a retourné aucune chaîne TV.")
                    }
                    loaded.addAll(liveChannels.map { it.copy(sourceId = source.id) })
                    channels = loaded.distinctBy { "${it.sourceId}:${it.url}" }
                    subscriptions = subscriptions.map {
                        if (it.id == source.id) it.copy(
                            status = "Connexion réussie",
                            isWorking = true,
                            channelCount = liveChannels.size,
                            lastTestAt = System.currentTimeMillis()
                        ) else it
                    }

                    val extraContent = IptvRepository.loadExtras(source)
                    loaded.addAll(extraContent.map { it.copy(sourceId = source.id) })
                    channels = loaded.distinctBy { "${it.sourceId}:${it.url}" }
                } catch (e: Exception) {
                    val reason = (e.message ?: "تعذر الاتصال").take(160)
                    failures.add(source.name + ": " + reason)
                    subscriptions = subscriptions.map {
                        if (it.id == source.id) it.copy(
                            status = "Échec de connexion : $reason",
                            isWorking = false,
                            channelCount = 0,
                                            lastTestAt = System.currentTimeMillis()
                        ) else it
                    }
                    channels = loaded.distinctBy { "${it.sourceId}:${it.url}" }
                }
            }
            channelError = when {
                failures.isNotEmpty() && channels.isNotEmpty() -> "تم تحميل " + channels.size + " عنصراً، وتعذر تحميل بعض المصادر: " + failures.joinToString(" • ")
                failures.isNotEmpty() -> failures.joinToString(" • ")
                channels.isEmpty() -> "Aucun contenu trouvé dans les sources."
                else -> null
            }
            loadingChannels = false
        }
    }

    // Credentials are part of the source identity: changing only a password must reload the playlist.
    val sourceSignature = subscriptions.joinToString("|") {
        "${it.id}:${it.type}:${it.address}:${it.username}:${it.password}"
    }
    LaunchedEffect(sourceSignature) {
        if (subscriptions.isNotEmpty()) {
            // Rebuild the complete channel catalogue whenever a source is added, edited, or removed.
            loadChannels()
        } else {
            channels = emptyList()
            channelError = null
        }
    }
    LaunchedEffect(subscriptions.map { it.id }) {
        if (selectedSubscriptionId != 0 && subscriptions.none { it.id == selectedSubscriptionId }) {
            selectedSubscriptionId = 0
            appContext.getSharedPreferences("alin8k_ui", android.content.Context.MODE_PRIVATE)
                .edit().putInt("active_subscription_id", 0).apply()
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Background, surface = Panel,
        primary = when (selectedTheme) { "Cinéma" -> Color(0xFFFFB547); "Océan" -> Color(0xFF26D7D0); "Améthyste" -> Color(0xFFB58CFF); "Or" -> Color(0xFFE7C66A); else -> Blue },
        secondary = when (selectedTheme) { "Cinéma" -> Color(0xFFCF5A38); "Océan" -> Color(0xFF2877A8); "Améthyste" -> Color(0xFF7542C8); "Or" -> Color(0xFF99732E); else -> Purple }, onBackground = Color.White, onSurface = Color.White
    )) {
        Column(Modifier.fillMaxSize().background(Brush.linearGradient(when (selectedTheme) {
            "Cinéma" -> listOf(Color(0xFF160D0B), Color(0xFF432015), Color(0xFF20131C), Color(0xFF08090F))
            "Océan" -> listOf(Color(0xFF031A28), Color(0xFF07506A), Color(0xFF102C50), Color(0xFF030D1B))
            "Améthyste" -> listOf(Color(0xFF170D2B), Color(0xFF45236B), Color(0xFF21153D), Color(0xFF090817))
            "Or" -> listOf(Color(0xFF1B1609), Color(0xFF51401A), Color(0xFF292015), Color(0xFF090A10))
            else -> listOf(Color(0xFF030817), Color(0xFF102B50), Color(0xFF241344), Color(0xFF030817))
        }))) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Color(0xF2081020))
                    .border(1.dp, Color(0x44D8B45A))
                    .padding(horizontal = 22.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.width(175.dp)) {
                    Text("ROKHOU", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                    Text("IPTV  •  PREMIUM 4K", color = Color(0xFFE7C66A), fontSize = 9.sp, letterSpacing = 2.sp)
                }
                LazyRow(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(sections) { (name, icon) ->
                        val active = selected == name
                        Row(
                            Modifier
                                .background(if (active) Color(0xFFB88D3C).copy(alpha = .22f) else Color.Transparent, RoundedCornerShape(22.dp))
                                .border(if (active) 1.dp else 0.dp, if (active) Color(0xFFE7C66A) else Color.Transparent, RoundedCornerShape(22.dp))
                                .clickable { selected = name }
                                .focusable()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, contentDescription = name, tint = if (active) Color(0xFFE7C66A) else Color(0xFFB7C2D8), modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(name, color = if (active) Color.White else Color(0xFFB7C2D8), fontSize = 12.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = { selected = "Paramètres"; showAdd = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE7C66A), contentColor = Color(0xFF17130A)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Abonnement", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Column(Modifier.weight(1f).fillMaxWidth().background(Brush.linearGradient(colorStops = arrayOf(0.0f to Color(0xFF08162D), 0.35f to Color(0xFF111D3D), 0.7f to Color(0xFF1C1235), 1.0f to Color(0xFF070D20)))).padding(horizontal = 28.dp, vertical = 22.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ROKHOU  •  IPTV PREMIUM  /  ${selected.uppercase()}", color = Color(0xFFE7C66A), fontSize = 10.sp, letterSpacing = 1.5.sp)
                        Text(selected, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("CINEMA EXPERIENCE", color = Color(0xFFE7C66A), fontSize = 10.sp, letterSpacing = 1.5.sp)
                }
                Spacer(Modifier.height(18.dp))
                when (selected) {
                    "Paramètres" -> SettingsPage(subscriptions, selectedTheme = selectedTheme, onThemeChange = { theme -> selectedTheme = theme; appContext.getSharedPreferences("alin8k_ui", android.content.Context.MODE_PRIVATE).edit().putString("theme", theme).apply() },
                        onAdd = { showAdd = true }, onEdit = { item -> if (!item.isOfficial) editing = item },
                        onDelete = { item -> if (!item.isOfficial) subscriptions = subscriptions.filterNot { it.id == item.id } },
                        onCheck = { item ->
                            scope.launch {
                                subscriptions = subscriptions.map { if (it.id == item.id) it.copy(status = "Vérification…") else it }
                                try {
                                    val found = IptvRepository.load(item)
                                    if (found.isEmpty()) throw IllegalStateException("Le fournisseur n'a retourné aucune chaîne TV.")
                                    subscriptions = subscriptions.map {
                                        if (it.id == item.id) it.copy(
                                            status = "Connexion réussie",
                                            isWorking = true,
                                            channelCount = found.size,
                                            lastTestAt = System.currentTimeMillis()
                                        ) else it
                                    }
                                } catch (e: Exception) {
                                    val reason = e.message ?: "خطأ غير معروف"
                                    subscriptions = subscriptions.map {
                                        if (it.id == item.id) it.copy(
                                            status = "Échec de connexion : $reason",
                                            isWorking = false,
                                            channelCount = 0
                                        ) else it
                                    }
                                }
                            }
                        })
                    "Coran" -> { if (quranSection == null) QuranHubPage(openSection = { quranSection = it }) else QuranDetailPage(quranSection!!, onBack = { quranSection = null }, onPlayAudio = { surah -> playChannel(appContext, TvChannel("Récitation : " + surah.name, QuranRepository.audioUrl(surah.number), "Coran")) }) }
                    "Accueil" -> HomePage(onSelect = { selected = it }, channels = activeChannels, loading = loadingChannels, onLoad = loadChannels, onPlay = { channel ->
                        recentChannels = listOf(channel) + recentChannels.filterNot { it.url == channel.url }.take(49)
                        playChannel(appContext, channel)
                    })
                    "Explorer" -> BrowsePage(onSelect = { selected = it })
                    "Favoris" -> ChannelLibraryPage("Favoris", favoriteChannels, Icons.Default.Favorite,
                        onPlay = { channel -> playChannel(appContext, channel) },
                        onRemove = { channel -> favoriteChannels = favoriteChannels.filterNot { it.url == channel.url } },
                        onBrowse = { selected = "TV en direct" })
                    "Récemment vus" -> ChannelLibraryPage("Récemment vus", recentChannels, Icons.Default.History,
                        onPlay = { channel -> playChannel(appContext, channel) },
                        onRemove = { channel -> recentChannels = recentChannels.filterNot { it.url == channel.url } },
                        onBrowse = { selected = "TV en direct" })
                    "TV en direct" -> ChannelsPage(activeChannels, subscriptions, loadingChannels, channelError,
                        favorites = favoriteChannels.map { it.url }.toSet(),
                        selectedSubscriptionId = selectedSubscriptionId,
                        onSelectSubscription = { id ->
                            selectedSubscriptionId = id
                            appContext.getSharedPreferences("alin8k_ui", android.content.Context.MODE_PRIVATE)
                                .edit().putInt("active_subscription_id", id).apply()
                        },
                        onToggleFavorite = { channel ->
                            favoriteChannels = if (favoriteChannels.any { it.url == channel.url }) favoriteChannels.filterNot { it.url == channel.url }
                                else listOf(channel) + favoriteChannels
                        },
                        onLoad = loadChannels,
                        onPlayQuad = { selectedChannels -> playQuadChannels(appContext, selectedChannels) },
                        onPlay = { channel ->
                            recentChannels = listOf(channel) + recentChannels.filterNot { it.url == channel.url }.take(49)
                            playChannel(appContext, channel, activeChannels)
                        })
                    "Films", "Séries", "Sport", "Jeunesse", "Ramadan" -> MediaCategoryPage(
                        title = selected,
                        channels = activeChannels,
                        loading = loadingChannels,
                        error = channelError,
                        onLoad = loadChannels,
                        onPlay = { channel, queue ->
                            recentChannels = listOf(channel) + recentChannels.filterNot { it.url == channel.url }.take(49)
                            playChannel(appContext, channel, queue)
                        }
                    )
                    else -> if (selected.startsWith("Plateforme: ")) PlatformPage(
                        platform = selected.removePrefix("Plateforme: "), channels = activeChannels, loading = loadingChannels,
                        error = channelError, onLoad = loadChannels, onPlay = { channel ->
                            recentChannels = listOf(channel) + recentChannels.filterNot { it.url == channel.url }.take(49)
                            playChannel(appContext, channel)
                        }
                    ) else FeaturePage(selected, listOf("Explorer", "Favoris", "Récemment vus"), "Cette rubrique sera alimentée par le catalogue de votre fournisseur.")
                }
            }
        }
    }
    if (showAdd) SubscriptionDialog(null, onDismiss = { showAdd = false }) { item ->
        val updated = subscriptions + item.copy(id = (subscriptions.maxOfOrNull { it.id } ?: 0) + 1)
        subscriptionStore.save(updated)
        subscriptions = updated
        showAdd = false
    }
    editing?.let { current ->
        SubscriptionDialog(current, onDismiss = { editing = null }) { changed ->
            val updated = subscriptions.map { if (it.id == current.id) changed.copy(id = current.id) else it }
            subscriptionStore.save(updated)
            subscriptions = updated
            editing = null
        }
    }
}

@Composable
fun HomePage(onSelect: (String) -> Unit, channels: List<TvChannel>, loading: Boolean, onLoad: () -> Unit, onPlay: (TvChannel) -> Unit) {
    val gold = Color(0xFFE7C66A)
    val muted = Color(0xFFB9C4D8)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().height(300.dp)
                .shadow(24.dp, RoundedCornerShape(24.dp))
                .border(1.dp, gold.copy(alpha = .7f), RoundedCornerShape(24.dp))
                .background(Color(0xFF080D18), RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
        ) {
            AsyncImage(
                model = "https://images.unsplash.com/photo-1489599849927-2ee91cede3ba?auto=format&fit=crop&w=1800&q=90",
                contentDescription = "Ambiance cinéma",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xF2080D18), Color(0xC9080D18), Color(0x25080D18)))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xAA070B13)))))
            Column(
                Modifier.align(Alignment.CenterStart).padding(start = 34.dp, end = 24.dp).widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.background(gold, RoundedCornerShape(4.dp)).padding(horizontal = 9.dp, vertical = 5.dp)) {
                        Text("ROKHOU ORIGINALS", color = Color(0xFF17130A), fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("EXPÉRIENCE 4K", color = gold, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                }
                Text("VOTRE CINÉMA,\nSANS LIMITES.", color = Color.White, fontSize = 37.sp, lineHeight = 42.sp, fontWeight = FontWeight.Black, letterSpacing = .5.sp)
                Text("La télévision en direct, les films et les séries dans une expérience premium.", color = muted, fontSize = 13.sp, lineHeight = 19.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onSelect("TV en direct") },
                        colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = Color(0xFF17130A)),
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(5.dp))
                        Text("REGARDER", fontWeight = FontWeight.Black, letterSpacing = .5.sp)
                    }
                    OutlinedButton(
                        onClick = { onSelect("Films") },
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(.75f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        shape = RoundedCornerShape(9.dp)
                    ) { Icon(Icons.Default.Explore, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("EXPLORER") }
                }
            }
            Column(Modifier.align(Alignment.TopEnd).padding(22.dp), horizontalAlignment = Alignment.End) {
                Text("ROKHOU", color = Color.White.copy(.9f), fontSize = 16.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                Text("4K  •  UHD  •  IPTV", color = gold, fontSize = 9.sp, letterSpacing = 1.5.sp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("EXPLOREZ VOS UNIVERS", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                Text("Tout votre divertissement, au même endroit", color = muted, fontSize = 12.sp)
            }
            TextButton(onClick = onLoad, enabled = !loading) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = gold)
                Spacer(Modifier.width(5.dp))
                Text(if (loading) "Chargement…" else "Actualiser", color = gold)
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            items(listOf(
                Triple("TV en direct", "LIVE • CHAÎNES", Icons.Default.LiveTv),
                Triple("Films", "CINÉMA • VOD", Icons.Default.Movie),
                Triple("Séries", "SAISONS • ÉPISODES", Icons.Default.Theaters),
                Triple("Sport", "SPORT • LIVE", Icons.Default.SportsSoccer),
                Triple("Jeunesse", "KIDS • FAMILLE", Icons.Default.ChildCare),
                Triple("Coran", "RÉCITATION", Icons.Default.MenuBook),
                Triple("Favoris", "VOTRE SÉLECTION", Icons.Default.Favorite),
                Triple("Paramètres", "PERSONNALISER", Icons.Default.Settings)
            )) { (name, subtitle, icon) ->
                Column(
                    Modifier.width(158.dp).height(116.dp)
                        .background(Brush.linearGradient(listOf(Color(0xFF1B2A43), Color(0xFF0C1424))), RoundedCornerShape(15.dp))
                        .border(1.dp, gold.copy(.35f), RoundedCornerShape(15.dp))
                        .clickable { onSelect(name) }.focusable().padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(icon, contentDescription = name, tint = gold, modifier = Modifier.size(27.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(subtitle, color = muted, fontSize = 8.sp, letterSpacing = 1.sp)
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("VOTRE BIBLIOTHÈQUE", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                Text(if (channels.isEmpty()) "Connectez votre abonnement pour afficher les chaînes et les contenus." else "${channels.size} contenus disponibles depuis vos abonnements", color = muted, fontSize = 12.sp)
            }
            TextButton(onClick = { onSelect("TV en direct") }) { Text("TOUT VOIR  ›", color = gold, fontWeight = FontWeight.Bold) }
        }
        if (channels.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().height(110.dp).background(Color(0xFF101A2B), RoundedCornerShape(16.dp))
                    .border(1.dp, gold.copy(.22f), RoundedCornerShape(16.dp)).padding(18.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LiveTv, contentDescription = null, tint = gold, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("VOTRE CONTENU VOUS ATTEND", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Ajoutez une source IPTV puis actualisez pour charger votre catalogue.", color = muted, fontSize = 11.sp)
                    }
                }
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                items(channels.take(16), key = { it.url }) { channel ->
                    Column(
                        Modifier.width(184.dp).background(Color(0xFF101A2B), RoundedCornerShape(14.dp))
                            .border(1.dp, gold.copy(.2f), RoundedCornerShape(14.dp))
                            .clickable { onPlay(channel) }.focusable().padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(Modifier.fillMaxWidth().height(88.dp).background(Color(0xFF1B2940), RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                            if (!channel.logo.isNullOrBlank()) AsyncImage(model = channel.logo, contentDescription = channel.name, modifier = Modifier.fillMaxSize().padding(8.dp), contentScale = ContentScale.Fit)
                            else Icon(Icons.Default.PlayCircle, contentDescription = null, tint = gold, modifier = Modifier.size(38.dp))
                        }
                        Text(channel.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(channel.category.uppercase(), color = gold, fontSize = 9.sp, maxLines = 1, letterSpacing = .7.sp)
                    }
                }
            }
        }
    }
}
@Composable
fun PlatformBrandCard(name: String, onClick: () -> Unit) {
    val tint = when (name) { "Netflix" -> Color(0xFFE50914); "Prime Video" -> Color(0xFF00A8E0); "Shahid" -> Color(0xFFFFC400); "Disney+" -> Color(0xFF78A7FF); else -> Color.White }
    val logoUrl = when (name) {
        "Netflix" -> "https://cdn.simpleicons.org/netflix/E50914"
        "Prime Video" -> "https://cdn.simpleicons.org/primevideo/00A8E0"
        "Shahid" -> "https://cdn.simpleicons.org/shahid/FFC400"
        "Disney+" -> "https://cdn.simpleicons.org/disneyplus/78A7FF"
        else -> "https://cdn.simpleicons.org/appletv/FFFFFF"
    }
    Column(Modifier.width(156.dp).height(86.dp)
        .background(Brush.linearGradient(listOf(Color(0xFF202846), Color(0xFF11162D))), RoundedCornerShape(18.dp))
        .border(1.dp, tint.copy(alpha = .75f), RoundedCornerShape(18.dp)).clickable { onClick() }.focusable().padding(12.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        AsyncImage(model = logoUrl, contentDescription = "$name logo", modifier = Modifier.size(width = 92.dp, height = 40.dp), contentScale = ContentScale.Fit)
        Spacer(Modifier.height(7.dp))
        Text(name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun platformTerms(platform: String): List<String> = when (platform) {
    "Netflix" -> listOf("netflix", "نتفلكس", "نتفليكس")
    "Prime Video" -> listOf("prime video", "prime", "amazon", "برايم")
    "Shahid" -> listOf("shahid", "شاهد", "mbc")
    "Disney+" -> listOf("disney", "disney+", "ديزني")
    "Apple TV" -> listOf("apple tv", "appletv", "apple original", "ابل tv", "آبل")
    else -> emptyList()
}

@Composable
fun PlatformPage(platform: String, channels: List<TvChannel>, loading: Boolean, error: String?, onLoad: () -> Unit, onPlay: (TvChannel) -> Unit) {
    var query by rememberSaveable(platform) { mutableStateOf("") }
    val terms = remember(platform) { platformTerms(platform) }
    val matching = remember(channels, platform) {
        channels.filter { ch -> val value = (ch.name + " " + ch.category).lowercase(); terms.any { value.contains(it.lowercase()) } }
    }
    val visible = remember(matching, query) { if (query.isBlank()) matching else matching.filter { it.name.contains(query, true) || it.category.contains(query, true) } }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(platform, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("${matching.size} عنصر متاح في اشتراكك", color = Muted, fontSize = 12.sp)
            }
            Button(onClick = onLoad, enabled = !loading) { Icon(Icons.Default.Refresh, contentDescription = null); Spacer(Modifier.width(5.dp)); Text(if (loading) "Chargement…" else "Actualiser") }
        }
        OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Rechercher dans $platform") }, leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) })
        error?.let { Text(it, color = Pink, fontSize = 12.sp) }
        when {
            channels.isEmpty() && !loading -> Text("أضف اشتراكاً ثم حدّث المحتوى لعرض العناصر المتاحة.", color = Muted)
            matching.isEmpty() -> Text("لا توجد قنوات أو مجموعات باسم $platform في اشتراكك حالياً.", color = Muted)
            visible.isEmpty() -> Text("لا توجد نتائج مطابقة.", color = Muted)
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visible, key = { it.url }) { ch ->
                    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(13.dp)).clickable { onPlay(ch) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!ch.logo.isNullOrBlank()) AsyncImage(model = ch.logo, contentDescription = ch.name, modifier = Modifier.size(48.dp), contentScale = ContentScale.Fit)
                        else Icon(Icons.Default.PlayCircle, contentDescription = null, tint = Blue, modifier = Modifier.size(42.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { Text(ch.name, color = Color.White, fontWeight = FontWeight.SemiBold); Text(ch.category, color = Muted, fontSize = 11.sp) }
                        Icon(Icons.Default.PlayCircle, contentDescription = "Lire", tint = Blue)
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryCard(name: String, onClick: () -> Unit) {
    val color = when (name) {
        "TV en direct" -> Blue; "Films" -> Purple; "Séries" -> Pink
        "Sport" -> Color(0xFF36D6A0); else -> Blue.copy(.8f)
    }
    Column(
        Modifier.width(145.dp).height(112.dp)
            .background(Brush.linearGradient(listOf(color.copy(.52f), Color(0xFF17264A), Color(0xFF0A1026))), RoundedCornerShape(18.dp))
            .border(1.dp, color.copy(.65f), RoundedCornerShape(18.dp))
            .clickable { onClick() }.focusable().padding(14.dp),
        verticalArrangement = Arrangement.Bottom
    ) {
        Box(Modifier.size(44.dp).background(Brush.radialGradient(listOf(color.copy(.48f), color.copy(.08f))), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            Icon(categoryIcon(name), contentDescription = name, tint = Color.White, modifier = Modifier.size(29.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text("OPEN SECTION  ›", color = color, fontSize = 9.sp, letterSpacing = 1.sp)
    }
}


private fun categoryIcon(name: String) = when (name) {
    "TV en direct" -> Icons.Default.LiveTv
    "Films" -> Icons.Default.Movie
    "Séries" -> Icons.Default.Theaters
    "Sport" -> Icons.Default.SportsSoccer
    "Jeunesse" -> Icons.Default.ChildCare
    "Ramadan" -> Icons.Default.Mosque
    "Coran" -> Icons.Default.MenuBook
    "Favoris" -> Icons.Default.Favorite
    "Récemment vus" -> Icons.Default.History
    "Paramètres" -> Icons.Default.Settings
    else -> Icons.Default.Explore
}


@Composable
fun BrowsePage(onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Explorez les catégories", color = Muted, fontSize = 13.sp)
        listOf(
            Triple("TV en direct", "Télévision en direct", Icons.Default.LiveTv),
            Triple("Films", "Bibliothèque de films", Icons.Default.Movie),
            Triple("Séries", "Séries et épisodes", Icons.Default.Theaters),
            Triple("Sport", "Chaînes et programmes sportifs", Icons.Default.SportsSoccer),
            Triple("Jeunesse", "Programmes jeunesse", Icons.Default.ChildCare)
        ).forEach { (name, description, icon) ->
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp))
                .border(1.dp, Blue.copy(.25f), RoundedCornerShape(15.dp))
                .clickable { onSelect(name) }.focusable().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = Blue, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(description, color = Muted, fontSize = 12.sp)
                }
                Icon(Icons.Default.ChevronRight, contentDescription = "فتح", tint = Blue)
            }
        }
    }
}

private fun playQuadChannels(context: android.content.Context, channels: List<TvChannel>) {
    PlaybackActivity.stopExistingPlayback()
    val selected = channels.take(4)
    if (selected.size < 2) return
    context.startActivity(Intent(context, PlaybackActivity::class.java).apply {
        putStringArrayListExtra("quad_urls", ArrayList(selected.map { it.url }))
        putStringArrayListExtra("quad_titles", ArrayList(selected.map { it.name }))
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    })
}

fun playChannel(context: android.content.Context, channel: TvChannel, playlist: List<TvChannel> = listOf(channel)) {
    PlaybackActivity.stopExistingPlayback()
    val queue = playlist.ifEmpty { listOf(channel) }
    val startIndex = queue.indexOfFirst { it.url == channel.url }.coerceAtLeast(0)
    context.startActivity(Intent(context, PlaybackActivity::class.java).apply {
        putExtra("stream_url", channel.url)
        putExtra("stream_title", channel.name)
        putStringArrayListExtra("queue_urls", ArrayList(queue.map { it.url }))
        putStringArrayListExtra("queue_titles", ArrayList(queue.map { it.name }))
        putExtra("queue_index", startIndex)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    })
}

@Composable
fun ChannelLibraryPage(
    title: String,
    channels: List<TvChannel>,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onPlay: (TvChannel) -> Unit,
    onRemove: (TvChannel) -> Unit,
    onBrowse: () -> Unit
) {
    var quadSelection by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    val context = LocalContext.current
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Blue, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(10.dp))
            Text("$title • ${channels.size}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (quadSelection.size >= 2) {
                Button(onClick = { playQuadChannels(context, quadSelection) }) {
                    Text("Lancer Quad View")
                }
            }
        }
        if (channels.isEmpty()) {
            Box(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(26.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (title == "Favoris") "Aucune chaîne dans vos favoris." else "Aucun contenu récemment regardé.", color = Muted)
                    Button(onClick = onBrowse) { Text("Explorer les chaînes") }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(channels, key = { it.url }) { channel ->
                    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(13.dp)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LiveTv, contentDescription = null, tint = Blue, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(channel.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(channel.category, color = Muted, fontSize = 11.sp)
                        }
                        val isQuadSelected = quadSelection.any { it.url == channel.url }
                        IconButton(onClick = {
                            quadSelection = if (isQuadSelected) quadSelection.filterNot { it.url == channel.url }
                                else if (quadSelection.size < 4) quadSelection + channel else quadSelection.drop(1) + channel
                        }) { Icon(if (isQuadSelected) Icons.Default.CheckCircle else Icons.Default.AddBox,
                            contentDescription = "Sélection Quad View", tint = if (isQuadSelected) Blue else Muted) }
                        IconButton(onClick = { onPlay(channel) }) { Icon(Icons.Default.PlayCircle, contentDescription = "Lire", tint = Blue) }
                        IconButton(onClick = { onRemove(channel) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Supprimer", tint = Pink) }
                    }
                }
            }
        }
    }
}

@Composable
fun SimpleLibraryPage(title: String, message: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onBrowse: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, contentDescription = null, tint = Blue, modifier = Modifier.size(52.dp))
        Text(title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Text(message, color = Muted, fontSize = 13.sp)
        Button(onClick = onBrowse) {
            Icon(Icons.Default.Explore, contentDescription = null)
            Spacer(Modifier.width(7.dp))
            Text("Explorer")
        }
    }
}

@Composable
fun FeaturePage(title: String, items: List<String>, note: String) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(note, color = Muted, fontSize = 13.sp)
        items.forEachIndexed { index, item ->
            Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color(0xFF151A37), Color(0xFF101329), Color(0xFF111027))), RoundedCornerShape(15.dp))
                .border(1.dp, Blue.copy(.30f), RoundedCornerShape(15.dp)).padding(18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(categoryIcon(item), contentDescription = item, tint = Blue, modifier = Modifier.size(23.dp))
                Spacer(Modifier.width(14.dp))
                Text("0${index + 1}", color = Blue, fontSize = 12.sp)
                Spacer(Modifier.width(12.dp))
                Text(item, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SubscriptionHealthPill(isWorking: Boolean?) {
    val color = when (isWorking) {
        true -> Color(0xFF35D07F)
        false -> Color(0xFFFF5470)
        null -> Color(0xFF9DA6C8)
    }
    val label = when (isWorking) {
        true -> "شغال"
        false -> "غير شغال"
        null -> "لم يُختبر"
    }
    Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(30.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(Modifier.size(7.dp).background(color, RoundedCornerShape(50)))
            Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun SettingsPage(subscriptions: List<Subscription>, selectedTheme: String, onThemeChange: (String) -> Unit, onAdd: () -> Unit, onEdit: (Subscription) -> Unit,
    onDelete: (Subscription) -> Unit, onCheck: (Subscription) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("THÈMES & ARRIÈRE-PLANS", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("Choisissez l’ambiance de votre interface. Votre choix est conservé.", color = Muted, fontSize = 12.sp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("Neon", "Cinéma", "Océan", "Améthyste", "Or")) { theme ->
                FilterChip(selected = selectedTheme == theme, onClick = {
                    onThemeChange(theme)
                }, label = { Text(theme) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Gestion des abonnements", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Formats : Xtream, M3U/M3U8 et Stalker Portal", color = Muted, fontSize = 12.sp)
            }
            Button(onClick = onAdd) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Ajouter une source") }
        }
        if (subscriptions.isEmpty()) {
            Box(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(28.dp), contentAlignment = Alignment.Center) {
                Text("Aucune source. Ajoutez votre abonnement pour commencer.", color = Muted)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(subscriptions, key = { it.id }) { sub ->
                    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp))
                        .border(1.dp, Purple.copy(.3f), RoundedCornerShape(16.dp)).padding(15.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(sub.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("${sub.type} • ${sub.channelCount} chaînes TV", color = Muted, fontSize = 11.sp)
                                    SubscriptionHealthPill(sub.isWorking)
                                }
                                sub.lastTestAt?.let { testedAt ->
                                    Text("Dernier test : " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(testedAt)), color = Muted, fontSize = 10.sp)
                                }
                                if (sub.isWorking == false) {
                                    Text(sub.status, color = Pink, fontSize = 10.sp, maxLines = 2)
                                }
                                if (sub.isOfficial) Text("Abonnement officiel • protégé", color = Color(0xFFFFC66D), fontSize = 10.sp)
                            }
                            TextButton(onClick = { onCheck(sub) }) { Text("Tester") }
                            if (!sub.isOfficial) {
                                TextButton(onClick = { onEdit(sub) }) { Text("Modifier") }
                                TextButton(onClick = { onDelete(sub) }, colors = ButtonDefaults.textButtonColors(contentColor = Pink)) { Text("Supprimer") }
                            }
                        }
                        Text(sub.address, color = Muted, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun SubscriptionDialog(existing: Subscription?, onDismiss: () -> Unit, onSave: (Subscription) -> Unit) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var type by rememberSaveable { mutableStateOf(existing?.type ?: "Xtream") }
    var address by rememberSaveable { mutableStateOf(existing?.address ?: "") }
    var username by rememberSaveable { mutableStateOf(existing?.username ?: "") }
    var password by rememberSaveable { mutableStateOf(existing?.password ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current
    val qrLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val scanned = result.contents?.trim().orEmpty()
        if (scanned.isNotBlank()) {
            val uri = runCatching { Uri.parse(scanned) }.getOrNull()
            val scannedUser = uri?.getQueryParameter("username")
            val scannedPassword = uri?.getQueryParameter("password")
            val scannedMac = uri?.getQueryParameter("mac")
            when {
                scanned.contains("|") && scanned.substringBefore("|").startsWith("http", true) -> {
                    address = scanned.substringBefore("|").trim(); username = scanned.substringAfter("|").trim(); type = "Stalker"
                }
                !scannedMac.isNullOrBlank() -> { address = uri.toString().substringBefore("?"); username = scannedMac; type = "Stalker" }
                !scannedUser.isNullOrBlank() && !scannedPassword.isNullOrBlank() -> {
                    address = "${uri?.scheme}://${uri?.authority}"; username = scannedUser; password = scannedPassword; type = "Xtream"
                }
                scanned.startsWith("http", true) -> {
                    address = scanned
                    if (scanned.contains(".m3u", true) || scanned.contains(".m3u8", true)) type = "M3U"
                }
                else -> validationError = "QR code non reconnu. Utilisez un QR Xtream, M3U ou Stalker."
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Ajouter une source" else "Modifier la source") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 430.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it; validationError = null },
                    label = { Text("Nom de la source") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("Xtream", "M3U", "Stalker").forEach { option ->
                        FilterChip(selected = type == option, onClick = { type = option }, label = { Text(option) })
                    }
                }
                OutlinedTextField(
                    value = address, onValueChange = { address = it; validationError = null },
                    label = { Text(if (type == "M3U") "URL M3U / M3U8" else "URL du portail Stalker") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = {
                    val pasted = clipboard.getText()?.text?.trim().orEmpty()
                    if (pasted.isNotEmpty()) { address = pasted; validationError = null }
                    else validationError = "Le presse-papiers est vide."
                }) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Coller le lien")
                }
                OutlinedButton(onClick = {
                    qrLauncher.launch(ScanOptions().setPrompt("Scannez le QR de votre abonnement").setBeepEnabled(false).setOrientationLocked(false))
                }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                    Spacer(Modifier.width(7.dp))
                    Text("Scanner un QR code")
                }
                if (type == "Xtream" || type == "Stalker") {
                    OutlinedTextField(
                        value = username, onValueChange = { username = it; validationError = null },
                        label = { Text(if (type == "Stalker") "Adresse MAC (ex. 00:1A:79:00:00:00)" else "Nom d’utilisateur") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = {
                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                        if (pasted.isNotEmpty()) { username = pasted; validationError = null }
                        else validationError = "Le presse-papiers est vide."
                    }) { Text("Coller le nom d’utilisateur") }
                    if (type == "Xtream") OutlinedTextField(
                        value = password, onValueChange = { password = it; validationError = null },
                        label = { Text("Mot de passe") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth()
                    )
                    if (type == "Xtream") TextButton(onClick = {
                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                        if (pasted.isNotEmpty()) { password = pasted; validationError = null }
                        else validationError = "Le presse-papiers est vide."
                    }) { Text("Coller le mot de passe") }
                }
                validationError?.let { Text(it, color = Pink, fontSize = 12.sp) }
                Text(
                    when (type) { "M3U" -> "Collez l’URL complète de votre playlist M3U/M3U8."; "Stalker" -> "Saisissez l’URL du portail et l’adresse MAC de votre appareil."; else -> "Saisissez le serveur et vos identifiants Xtream." },
                    color = Muted, fontSize = 11.sp
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val cleanName = name.trim()
                val cleanAddress = address.trim()
                val pastedUri = runCatching { Uri.parse(cleanAddress) }.getOrNull()
                val queryUser = pastedUri?.getQueryParameter("username").orEmpty()
                val queryPassword = pastedUri?.getQueryParameter("password").orEmpty()
                val detectedM3u = cleanAddress.contains(".m3u", true) ||
                    cleanAddress.contains(".m3u8", true) || cleanAddress.contains("type=m3u", true)
                val hasEmbeddedXtreamCredentials = queryUser.isNotBlank() && queryPassword.isNotBlank()
                val pathName = pastedUri?.lastPathSegment.orEmpty()
                val isXtreamCredentialEndpoint = pathName.equals("get.php", true) ||
                    pathName.equals("player_api.php", true)
                val detectedXtream = hasEmbeddedXtreamCredentials && isXtreamCredentialEndpoint

                // Xtream get.php links often carry type=m3u in the query string.
                // The presence of both account credentials and the Xtream endpoint takes priority.
                val finalType = when {
                    type == "Stalker" -> "Stalker"
                    detectedXtream -> "Xtream"
                    type == "M3U" || detectedM3u -> "M3U"
                    else -> "Xtream"
                }
                val finalAddress = when {
                    detectedXtream -> "${pastedUri?.scheme}://${pastedUri?.authority}"
                    finalType == "Xtream" -> cleanAddress.substringBefore("/get.php", cleanAddress)
                        .substringBefore("/player_api.php").substringBefore('?').trimEnd('/')
                    else -> cleanAddress
                }
                val finalUser = if (detectedXtream) queryUser else username.trim()
                val finalPassword = if (detectedXtream) queryPassword else password
                when {
                    cleanName.isEmpty() -> validationError = "Saisissez un nom pour cette source."
                    cleanAddress.isEmpty() -> validationError = "Saisissez ou collez l’URL de la source."
                    finalType == "Xtream" && finalUser.isBlank() -> validationError = "Saisissez le nom d’utilisateur Xtream."
                    finalType == "Xtream" && finalPassword.isBlank() -> validationError = "Saisissez le mot de passe Xtream."
                    finalType == "Stalker" && !finalUser.matches(Regex("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")) -> validationError = "Saisissez une adresse MAC valide."
                    else -> onSave(Subscription(
                        existing?.id ?: 0, cleanName, finalType, finalAddress,
                        finalUser, finalPassword, "Enregistré • à vérifier"
                    ))
                }
            }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
@Composable
fun ChannelsPage(channels: List<TvChannel>, subscriptions: List<Subscription>, loading: Boolean,
    error: String?, favorites: Set<String>, selectedSubscriptionId: Int, onSelectSubscription: (Int) -> Unit,
    onToggleFavorite: (TvChannel) -> Unit, onLoad: () -> Unit,
    onPlayQuad: (List<TvChannel>) -> Unit, onPlay: (TvChannel) -> Unit) {
    var selectedCategory by remember { mutableStateOf("Tout") }
    var quadSelection by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    var selectedPreview by remember { mutableStateOf<TvChannel?>(null) }
    val context = LocalContext.current
    val categories = remember(channels) { listOf("Tout") + channels.map { it.category }.distinct().sorted() }
    LaunchedEffect(categories) {
        if (selectedCategory !in categories) selectedCategory = "Tout"
    }
    val visibleChannels = if (selectedCategory !in categories || selectedCategory == "Tout") channels
        else channels.filter { it.category == selectedCategory }

    LaunchedEffect(visibleChannels) {
        if (selectedPreview == null || visibleChannels.none { it.url == selectedPreview?.url }) {
            selectedPreview = visibleChannels.firstOrNull()
        }
    }

    var previewPlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    LaunchedEffect(selectedPreview?.url) {
        previewPlayer?.release()
        previewPlayer = null
        val url = selectedPreview?.url
        if (!url.isNullOrBlank()) {
            previewPlayer = ExoPlayer.Builder(context).build().also { player ->
                player.setMediaItem(MediaItem.fromUri(url))
                player.prepare()
                player.playWhenReady = true
            }
        }
    }
    DisposableEffect(previewPlayer) {
        onDispose { previewPlayer?.release() }
    }

    val previewIndex = visibleChannels.indexOfFirst { it.url == selectedPreview?.url }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Télévision en direct", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(if (channels.isEmpty()) "Connectez une source pour charger les chaînes" else "${channels.size} chaînes chargées", color = Muted, fontSize = 12.sp)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = onLoad, enabled = !loading && subscriptions.isNotEmpty()) {
                    if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(6.dp)); Text(if (loading) "Chargement…" else "Charger les chaînes")
                }
                if (quadSelection.isNotEmpty()) {
                    TextButton(onClick = { previewPlayer?.release(); previewPlayer = null; onPlayQuad(quadSelection.take(4)) }, enabled = quadSelection.size >= 2) {
                        Icon(Icons.Default.GridView, contentDescription = null)
                        Text("Quad View (${quadSelection.size}/4)")
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("التنقل بين الاشتراكات", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(selected = selectedSubscriptionId == 0, onClick = { onSelectSubscription(0) }, label = { Text("كل الاشتراكات") })
                }
                items(subscriptions, key = { it.id }) { sub ->
                    FilterChip(selected = selectedSubscriptionId == sub.id, onClick = { onSelectSubscription(sub.id) },
                        label = { Text("${sub.name} • ${sub.channelCount}", maxLines = 1) })
                }
            }
        }
        if (selectedSubscriptionId != 0) {
            val selectedSource = subscriptions.firstOrNull { it.id == selectedSubscriptionId }
            if (selectedSource != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("الاشتراك المختار: ${selectedSource.name}", color = Color.White, fontSize = 12.sp)
                SubscriptionHealthPill(selectedSource.isWorking)
            }
        }
        if (error != null) Text(error, color = Pink, fontSize = 13.sp)
        if (channels.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categories) { category ->
                    FilterChip(selected = selectedCategory == category, onClick = { selectedCategory = category }, label = { Text(category) })
                }
            }
        }
        // Compact live preview stays inside the channel browser; the list remains the primary focus.
        if (selectedPreview != null) {
            Row(Modifier.fillMaxWidth().height(164.dp).background(Color(0xE90A1020), RoundedCornerShape(16.dp))
                .border(1.dp, Color(0x55E7C66A), RoundedCornerShape(16.dp)).padding(9.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1.15f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(Color.Black)) {
                    val player = previewPlayer
                    if (player != null) AndroidView(factory = { viewContext ->
                        PlayerView(viewContext).apply { this.player = player; useController = false }
                    }, update = { it.player = player }, modifier = Modifier.fillMaxSize())
                    else CircularProgressIndicator(Modifier.align(Alignment.Center).size(24.dp), strokeWidth = 2.dp)
                    Text("LIVE", Modifier.align(Alignment.TopStart).padding(7.dp)
                        .background(Pink, RoundedCornerShape(5.dp)).padding(horizontal = 7.dp, vertical = 3.dp),
                        color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(selectedPreview!!.name, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2)
                    Text(selectedPreview!!.category, color = Muted, fontSize = 10.sp, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        IconButton(onClick = { if (previewIndex > 0) selectedPreview = visibleChannels[previewIndex - 1] },
                            enabled = previewIndex > 0, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "القناة السابقة", tint = Color(0xFFE7C66A))
                        }
                        IconButton(onClick = { if (previewIndex >= 0 && previewIndex < visibleChannels.lastIndex) selectedPreview = visibleChannels[previewIndex + 1] },
                            enabled = previewIndex >= 0 && previewIndex < visibleChannels.lastIndex, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.SkipNext, contentDescription = "القناة التالية", tint = Color(0xFFE7C66A))
                        }
                        Spacer(Modifier.weight(1f))
                        Button(onClick = { val channel = selectedPreview!!; previewPlayer?.release(); previewPlayer = null; onPlay(channel) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                            Icon(Icons.Default.Fullscreen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp)); Text("تكبير", fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        if (channels.isEmpty() && !loading) {
            Box(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(28.dp), contentAlignment = Alignment.Center) {
                Text("Aucune chaîne. Ajoutez une source puis chargez la liste.", color = Muted)
            }
        } else if (visibleChannels.isEmpty()) {
            Text("لا توجد قنوات في هذا التصنيف.", color = Muted)
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                items(visibleChannels, key = { it.url }) { channel ->
                    val isQuadSelected = quadSelection.any { it.url == channel.url }
                    val isPreview = selectedPreview?.url == channel.url
                    Row(Modifier.fillMaxWidth()
                        .background(if (isPreview) Color(0xFF26314A) else Color(0xFF18294B), RoundedCornerShape(12.dp))
                        .border(if (isPreview) 1.5.dp else if (isQuadSelected) 2.dp else 1.dp,
                            if (isPreview) Color(0xFFE7C66A) else if (isQuadSelected) Blue else Blue.copy(.18f), RoundedCornerShape(12.dp))
                        .clickable { selectedPreview = channel }.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (!channel.logo.isNullOrBlank()) AsyncImage(model = channel.logo, contentDescription = channel.name,
                            modifier = Modifier.size(40.dp).background(Color(0xFF202842), RoundedCornerShape(8.dp)), contentScale = ContentScale.Fit)
                        else Box(Modifier.size(40.dp).background(Color(0xFF202842), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.LiveTv, contentDescription = null, tint = Blue, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(channel.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(channel.category, color = Muted, fontSize = 10.sp, maxLines = 1)
                        }
                        if (isPreview) Text("معاينة", color = Color(0xFFE7C66A), fontSize = 10.sp)
                        IconButton(onClick = { onToggleFavorite(channel) }, modifier = Modifier.size(36.dp)) {
                            Icon(if (channel.url in favorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Ajouter aux favoris", tint = if (channel.url in favorites) Pink else Muted)
                        }
                        IconButton(onClick = { selectedPreview = channel }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.PlayCircle, contentDescription = "معاينة القناة", tint = if (isPreview) Color(0xFFE7C66A) else Blue)
                        }
                    }
                }
            }
        }
    }
}


private fun channelMatchesSection(channel: TvChannel, section: String): Boolean {
    val value = "${channel.category} ${channel.name}".lowercase()
    val terms = when (section) {
        "Films" -> listOf("movie", "movies", "film", "films", "vod", "Films", "فيلم", "سينما")
        "Séries" -> listOf("series", "serial", "season", "مسلسل", "Séries", "دراما")
        "Sport" -> listOf("sport", "sports", "bein", "ssc", "football", "soccer", "رياضة", "رياضى", "كرة")
        "Jeunesse" -> listOf("kids", "children", "cartoon", "animation", "أطفال", "طفل", "كرتون")
        "Ramadan" -> listOf("ramadan", "Ramadan", "قرآن", "quran", "islam", "اسلام")
        else -> emptyList()
    }
    return terms.any { value.contains(it) }
}

@Composable
fun MediaCategoryPage(
    title: String,
    channels: List<TvChannel>,
    loading: Boolean,
    error: String?,
    onLoad: () -> Unit,
    onPlay: (TvChannel, List<TvChannel>) -> Unit
) {
    var query by rememberSaveable(title) { mutableStateOf("") }
    val matching = remember(channels, title) { channels.filter { channelMatchesSection(it, title) } }
    val visible = remember(matching, query) {
        if (query.isBlank()) matching else matching.filter {
            it.name.contains(query, ignoreCase = true) || it.category.contains(query, ignoreCase = true)
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("${matching.size} éléments dans votre abonnement", color = Muted, fontSize = 12.sp)
            }
            Button(onClick = onLoad, enabled = !loading) {
                if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (loading) "Chargement…" else "Actualiser le contenu")
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Rechercher dans $title") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
        )
        error?.let { Text(it, color = Pink, fontSize = 12.sp) }
        if (channels.isEmpty() && !loading) {
            Text("Chargez votre abonnement pour afficher le contenu de cette rubrique.", color = Muted)
        } else if (matching.isEmpty()) {
            Text("Aucun élément classé ici. Les groupes dépendent de votre fournisseur.", color = Muted)
        } else if (visible.isEmpty()) {
            Text("Aucun résultat correspondant.", color = Muted)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visible, key = { it.url }) { channel ->
                    Row(
                        Modifier.fillMaxWidth()
                            .background(Panel, RoundedCornerShape(12.dp))
                            .border(1.dp, Blue.copy(.2f), RoundedCornerShape(12.dp))
                            .clickable { onPlay(channel, visible) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!channel.logo.isNullOrBlank()) {
                            AsyncImage(
                                model = channel.logo,
                                contentDescription = channel.name,
                                modifier = Modifier.size(48.dp).background(Color(0xFF202842), RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Icon(categoryIcon(title), contentDescription = null, tint = Blue, modifier = Modifier.size(42.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(channel.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(channel.category, color = Muted, fontSize = 11.sp)
                        }
                        Icon(Icons.Default.PlayCircle, contentDescription = "Lire", tint = Blue)
                    }
                }
            }
        }
    }
}

@Composable
fun QuranHubPage(openSection: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("القرآن الكريم والأذكار", color = Muted, fontSize = 14.sp)
        listOf(
            Triple("قارئ القرآن الكريم", "استمع إلى التلاوات القرآنية", Icons.Default.Headphones),
            Triple("المصحف الشريف", "تصفح سور وآيات القرآن الكريم", Icons.Default.MenuBook),
            Triple("مواقيت الصلاة", "تابع أوقات الصلاة حسب مدينتك", Icons.Default.Schedule),
            Triple("الأذكار", "أذكار الصباح والمساء والتسبيح", Icons.Default.Favorite)
        ).forEach { (name, description, icon) ->
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(Color(0xFF123B61), Color(0xFF28204F), Color(0xFF17152F))), RoundedCornerShape(16.dp))
                    .border(1.dp, Blue.copy(.3f), RoundedCornerShape(16.dp))
                    .clickable { openSection(name) }.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = name, tint = Blue, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(description, color = Muted, fontSize = 12.sp)
                }
                Icon(Icons.Default.ChevronRight, contentDescription = "فتح", tint = Blue)
            }
        }
    }
}

@Composable
fun QuranDetailPage(
    section: String,
    onBack: () -> Unit,
    onPlayAudio: (QuranSurah) -> Unit
) {
    var surahs by remember { mutableStateOf<List<QuranSurah>>(emptyList()) }
    var selectedSurah by remember { mutableStateOf<QuranSurah?>(null) }
    var ayahs by remember { mutableStateOf<List<QuranAyah>>(emptyList()) }
    var prayerTimes by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var city by rememberSaveable { mutableStateOf("الخروب") }
    var azkarCount by rememberSaveable { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(section) {
        if (section == "قارئ القرآن الكريم" || section == "المصحف الشريف") {
            loading = true
            error = null
            runCatching { QuranRepository.surahs() }
                .onSuccess { surahs = it }
                .onFailure { error = it.message ?: "تعذر تحميل السور" }
            loading = false
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(section, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = null); Text("رجوع") }
        }
        error?.let { Text(it, color = Pink, fontSize = 12.sp) }
        when (section) {
            "قارئ القرآن الكريم", "المصحف الشريف" -> {
                if (selectedSurah == null) {
                    Text(if (section == "قارئ القرآن الكريم") "اختر سورة للاستماع بصوت الشيخ مشاري العفاسي" else "اختر سورة لعرض آيات المصحف بالرسم العثماني", color = Muted, fontSize = 13.sp)
                    if (loading) CircularProgressIndicator()
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(surahs, key = { it.number }) { surah ->
                            Row(
                                Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (section == "قارئ القرآن الكريم") onPlayAudio(surah)
                                        else scope.launch {
                                            selectedSurah = surah
                                            loading = true
                                            error = null
                                            runCatching { QuranRepository.ayahs(surah.number) }
                                                .onSuccess { ayahs = it }
                                                .onFailure { error = it.message ?: "تعذر تحميل الآيات" }
                                            loading = false
                                        }
                                    }.padding(13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(surah.number.toString(), color = Blue, modifier = Modifier.width(34.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(surah.name, color = Color.White, fontWeight = FontWeight.Bold)
                                    Text(surah.englishName + " • " + surah.ayahCount + " آية", color = Muted, fontSize = 11.sp)
                                }
                                if (section == "قارئ القرآن الكريم") Icon(Icons.Default.PlayCircle, contentDescription = "استماع", tint = Blue)
                                else Icon(Icons.Default.ChevronRight, contentDescription = "فتح", tint = Blue)
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { selectedSurah = null; ayahs = emptyList() }) { Text("كل السور") }
                        Text(selectedSurah!!.name, color = Blue, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    }
                    if (loading) CircularProgressIndicator()
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ayahs, key = { it.number }) { ayah ->
                            Text(
                                ayah.text + "  ۞ " + ayah.number,
                                Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(15.dp),
                                color = Color.White, fontSize = 20.sp, lineHeight = 36.sp
                            )
                        }
                    }
                }
            }
            "مواقيت الصلاة" -> {
                Text("مواقيت الصلاة حسب المدينة (الجزائر)", color = Muted, fontSize = 13.sp)
                OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("المدينة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    scope.launch {
                        loading = true
                        error = null
                        runCatching { QuranRepository.prayerTimes(city.trim()) }
                            .onSuccess { prayerTimes = it }
                            .onFailure { error = it.message ?: "تعذر جلب المواقيت" }
                        loading = false
                    }
                }, enabled = !loading && city.isNotBlank()) { Text(if (loading) "جارٍ التحميل..." else "عرض مواقيت الصلاة") }
                if (loading) CircularProgressIndicator()
                prayerTimes.forEach { (name, time) ->
                    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, color = Color.White, modifier = Modifier.weight(1f))
                        Text(time, color = Blue, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                }
                Text("المواقيت محسوبة عبر خدمة خارجية، وقد تختلف دقائقها حسب طريقة الحساب المعتمدة محلياً.", color = Muted, fontSize = 10.sp)
            }
            else -> {
                Text("عداد التسبيح", color = Muted, fontSize = 14.sp)
                Text("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(azkarCount.toString(), color = Blue, fontSize = 42.sp, fontWeight = FontWeight.Black)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { azkarCount++ }) { Text("تسبيح +1") }
                    OutlinedButton(onClick = { azkarCount = 0 }) { Text("تصفير") }
                }
                Text("اللهم صل وسلم على نبينا محمد", color = Muted, fontSize = 16.sp)
            }
        }
    }
}
