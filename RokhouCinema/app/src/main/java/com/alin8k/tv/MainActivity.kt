package com.alin8k.tv

import android.os.Bundle
import android.os.Build
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import android.app.Activity
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import androidx.compose.foundation.Image
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import fi.iki.elonen.NanoHTTPD
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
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

internal fun normalizeCountryText(value: String): String =
    java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

internal fun isAdultContent(channel: TvChannel): Boolean {
    val raw = "${channel.name} ${channel.category} ${channel.groupName.orEmpty()}".lowercase(Locale.ROOT)
    val searchable = normalizeCountryText(raw)
    val latin = Regex("""(^|\s)(xxx|porn|porno|pornographic|adult|adulte|erotic|erotique|hentai|nsfw|sex|18)(\s|$)""", RegexOption.IGNORE_CASE)
    val arabicTerms = listOf("اباحي", "إباحي", "للكبار", "جنس", "محتوى للكبار")
    return latin.containsMatchIn(searchable) || arabicTerms.any { raw.contains(it) }
}

internal fun filterAdultChannels(channels: List<TvChannel>, hideAdultChannels: Boolean): List<TvChannel> =
    if (hideAdultChannels) channels.filterNot(::isAdultContent) else channels

internal fun channelCountry(channel: TvChannel): String {
    // Xtream providers usually put the country in category_name; M3U providers
    // often put it in group-title. Include the group name as a further clue.
    val value = " ${normalizeCountryText(
        "${channel.category} ${channel.groupName.orEmpty()} ${channel.name}"
    )} "
    val countries = listOf(
        "🇩🇿 Algérie" to listOf("algerie", "algeria", "algerian", "dza", "alg", "dz", "الجزائر", "جزائر", "جزائري", "جزائرية"),
        "🇫🇷 France" to listOf("france", "french", "francais", "fra", "fr", "فرنسا", "فرنسي", "فرنسية"),
        "🇹🇳 Tunisie" to listOf("tunisie", "tunisia", "tunisian", "tun", "تونس", "تونسي", "تونسية"),
        "🇲🇦 Maroc" to listOf("maroc", "morocco", "moroccan", "mar", "المغرب", "مغربي", "مغربية"),
        "🇪🇬 Égypte" to listOf("egypte", "egypt", "egyptian", "egy", "مصر", "مصري", "مصرية"),
        "🇸🇦 Arabie saoudite" to listOf("arabie saoudite", "saudi arabia", "saudi", "ksa", "sau", "السعودية", "سعودي", "سعودية"),
        "🇦🇪 Émirats" to listOf("emirats", "emirates", "uae", "are", "الإمارات", "الامارات", "إماراتي", "اماراتي"),
        "🇬🇧 Royaume-Uni" to listOf("royaume uni", "united kingdom", "british", "uk", "gbr", "بريطانيا", "المملكة المتحدة", "بريطاني"),
        "🇺🇸 États-Unis" to listOf("etats unis", "united states", "usa", "american", "us", "الولايات المتحدة", "أمريكا", "امريكا"),
        "🇩🇪 Allemagne" to listOf("allemagne", "germany", "german", "deu", "ger"),
        "🇮🇹 Italie" to listOf("italie", "italy", "italian", "ita"),
        "🇪🇸 Espagne" to listOf("espagne", "spain", "spanish", "esp"),
        "🇵🇹 Portugal" to listOf("portugal", "portuguese", "prt"),
        "🇨🇦 Canada" to listOf("canada", "canadian", "can"),
        "🇧🇪 Belgique" to listOf("belgique", "belgium", "belgian", "bel"),
        "🇳🇱 Pays-Bas" to listOf("pays bas", "netherlands", "dutch", "nld", "holland"),
        "🇨🇭 Suisse" to listOf("suisse", "switzerland", "swiss", "che"),
        "🇹🇷 Turquie" to listOf("turquie", "turkey", "turkish", "tur"),
        "🇶🇦 Qatar" to listOf("qatar", "qatari", "qat"),
        "🇰🇼 Koweït" to listOf("koweit", "kuwait", "kwt"),
        "🇮🇶 Irak" to listOf("irak", "iraq", "iraqi", "irq"),
        "🇯🇴 Jordanie" to listOf("jordanie", "jordan", "jor"),
        "🇱🇧 Liban" to listOf("liban", "lebanon", "lebanese", "lbn"),
        "🇱🇾 Libye" to listOf("libye", "libya", "libyan", "lby"),
        "🇸🇩 Soudan" to listOf("soudan", "sudan", "sudanese", "sdn"),
        "🇸🇾 Syrie" to listOf("syrie", "syria", "syrian", "syr"),
        "🇵🇸 Palestine" to listOf("palestine", "palestinian", "pse"),
        "🇸🇳 Sénégal" to listOf("senegal", "senegalese", "sen"),
        "🇳🇬 Nigeria" to listOf("nigeria", "nigerian", "nga"),
        "🇿🇦 Afrique du Sud" to listOf("afrique du sud", "south africa", "zaf"),
        "🇮🇳 Inde" to listOf("inde", "india", "indian", "ind"),
        "🇵🇰 Pakistan" to listOf("pakistan", "pakistani", "pak"),
        "🇧🇩 Bangladesh" to listOf("bangladesh", "bgd"),
        "🇨🇳 Chine" to listOf("chine", "china", "chinese", "chn"),
        "🇯🇵 Japon" to listOf("japon", "japan", "japanese", "jpn"),
        "🇷🇺 Russie" to listOf("russie", "russia", "russian", "rus"),
        "🇧🇷 Brésil" to listOf("bresil", "brazil", "brazilian", "bra"),
        "🇦🇷 Argentine" to listOf("argentine", "argentina", "argentinian", "arg"),
        "🇲🇽 Mexique" to listOf("mexique", "mexico", "mexican", "mex")
    )
    return countries.firstOrNull { (_, aliases) ->
        aliases.any { alias -> value.contains(" ${normalizeCountryText(alias)} ") }
    }?.first ?: run {
        // M3U playlists often use group-title as the bouquet name rather than
        // a country code. Keep that bouquet visible instead of collapsing every
        // unrecognized group into one empty-looking "Autres" country.
        val group = channel.category.trim()
            .substringBefore(" •").substringBefore(" |").substringBefore(" - ")
            .trim()
        if (group.isNotBlank() && group.length <= 42 &&
            !group.equals("general", true) && !group.equals("عام", true) &&
            !group.equals("tv en direct", true)) "📺 $group" else "🌍 Autres"
    }
}

private data class CinemaBackground(val name: String, val url: String)
// 20 curated cinematic backgrounds. Moderate image dimensions reduce bandwidth and memory pressure.
private val cinemaBackgrounds = listOf(
    CinemaBackground("CINEMA CLASSIC", "https://images.unsplash.com/photo-1489599849927-2ee91cede3ba?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("GOLDEN SCREEN", "https://images.unsplash.com/photo-1517604931442-7e0c8ed2963c?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("MIDNIGHT PREMIERE", "https://images.unsplash.com/photo-1478720568477-152d9b164e27?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("SERIES NIGHT", "https://images.unsplash.com/photo-1522869635100-9c5a1b8f7b0a?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("RED CARPET", "https://images.unsplash.com/photo-1492684223066-81342ee5ff30?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("BIG SCREEN", "https://images.unsplash.com/photo-1485846234645-a62644f84728?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("STADIUM LIGHTS", "https://images.unsplash.com/photo-1461896836934-ffe607ba8211?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("FAMILY WORLD", "https://images.unsplash.com/photo-1503454537195-1dcabb73ffb9?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("SPIRITUAL CALM", "https://images.unsplash.com/photo-1609599006353-e629aaabfeae?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("ROYAL ARCH", "https://images.unsplash.com/photo-1519817650390-64a93db51149?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("DESERT DUSK", "https://images.unsplash.com/photo-1500530855697-b586d89ba3ee?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("STARLIGHT", "https://images.unsplash.com/photo-1519608487953-e999c86e7455?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("DARK ELEGANCE", "https://images.unsplash.com/photo-1519682337058-a94d519337bc?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("OCEAN HORIZON", "https://images.unsplash.com/photo-1500534623283-312aade485b7?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("MOUNTAIN CINEMA", "https://images.unsplash.com/photo-1500534314209-a25ddb2bd429?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("CITY AFTER DARK", "https://images.unsplash.com/photo-1518837695005-2083093ee35b?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("GALAXY JOURNEY", "https://images.unsplash.com/photo-1462331940025-496dfbfc7564?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("DEEP SPACE", "https://images.unsplash.com/photo-1534796636912-3b95b3ab5986?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("COSMIC NEBULA", "https://images.unsplash.com/photo-1534447677768-be436bb09401?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp"),
    CinemaBackground("FANTASY CASTLE", "https://images.unsplash.com/photo-1518709268805-4e9042af9f23?auto=format&fit=crop&w=1920&h=1080&q=80&fm=webp")
)
// Dedicated visual collections: each major destination has its own imagery and never
// borrows the Home hero images. These are rotated independently every 60 seconds.
private val filmBackgrounds = listOf(
    CinemaBackground("FILM PREMIERE", "https://images.unsplash.com/photo-1478720568477-152d9b164e27?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("MOVIE REEL", "https://images.unsplash.com/photo-1485846234645-a62644f84728?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("CINEMA HALL", "https://images.unsplash.com/photo-1517604931442-7e0c8ed2963c?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("SCREENING ROOM", "https://images.unsplash.com/photo-1489599849927-2ee91cede3ba?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp")
)
private val liveTvBackgrounds = listOf(
    CinemaBackground("LIVE BROADCAST", "https://images.unsplash.com/photo-1492684223066-81342ee5ff30?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("STADIUM NIGHT", "https://images.unsplash.com/photo-1461896836934-ffe607ba8211?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("LIVE ARENA", "https://images.unsplash.com/photo-1506157786151-b8491531f063?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("BROADCAST LIGHTS", "https://images.unsplash.com/photo-1522778119026-d647f0596c20?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp")
)
// Dedicated collections for the visual identity of each section.
private val seriesBackgrounds = listOf(
    CinemaBackground("SERIES • DRAMA", "https://images.unsplash.com/photo-1522869635100-9c5a1b8f7b0a?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("SERIES • PREMIERE", "https://images.unsplash.com/photo-1478720568477-152d9b164e27?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("SERIES • SCREEN", "https://images.unsplash.com/photo-1485846234645-a62644f84728?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("SERIES • NIGHT", "https://images.unsplash.com/photo-1517604931442-7e0c8ed2963c?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp")
)
private val sportBackgrounds = listOf(
    CinemaBackground("SPORT • STADIUM", "https://images.unsplash.com/photo-1461896836934-ffe607ba8211?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("SPORT • ARENA", "https://images.unsplash.com/photo-1506157786151-b8491531f063?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("SPORT • FOOTBALL", "https://images.unsplash.com/photo-1522778119026-d647f0596c20?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("SPORT • LIVE", "https://images.unsplash.com/photo-1492684223066-81342ee5ff30?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp")
)
private val quranBackgrounds = listOf(
    CinemaBackground("CORAN • SPIRITUAL", "https://images.unsplash.com/photo-1609599006353-e629aaabfeae?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("CORAN • MOSQUE", "https://images.unsplash.com/photo-1519817650390-64a93db51149?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("CORAN • PEACE", "https://images.unsplash.com/photo-1500530855697-b586d89ba3ee?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("CORAN • NIGHT", "https://images.unsplash.com/photo-1519608487953-e999c86e7455?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp")
)
private val technologyBackgrounds = listOf(
    CinemaBackground("TECH • DIGITAL", "https://images.unsplash.com/photo-1518770660439-4636190af475?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("TECH • NETWORK", "https://images.unsplash.com/photo-1451187580459-43490279c0fa?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("TECH • DATA", "https://images.unsplash.com/photo-1519389950473-47ba0277781c?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("TECH • FUTURE", "https://images.unsplash.com/photo-1535223289827-42f1e9919769?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp")
)
// Keep the original five Home images first so saved background indices remain stable.
private val homeBackgrounds = (listOf(
    CinemaBackground("HOME • COSMIC HORIZON", "https://images.unsplash.com/photo-1462331940025-496dfbfc7564?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("HOME • DEEP UNIVERSE", "https://images.unsplash.com/photo-1534796636912-3b95b3ab5986?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("HOME • NEBULA", "https://images.unsplash.com/photo-1534447677768-be436bb09401?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("HOME • STARLIGHT", "https://images.unsplash.com/photo-1519608487953-e999c86e7455?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp"),
    CinemaBackground("HOME • DESERT LIGHT", "https://images.unsplash.com/photo-1500530855697-b586d89ba3ee?auto=format&fit=crop&w=1920&h=1080&q=85&fm=webp")
) + cinemaBackgrounds + liveTvBackgrounds).distinctBy { it.url }
private val themeNames = listOf("GOLDEN CINEMA", "OCEAN BLUE", "ROYAL PURPLE", "EMERALD", "RUBY RED")
private fun themeAccent(theme: String) = when (theme) {
    "GOLDEN CINEMA" -> Color(0xFFE9BE68)
    "OCEAN BLUE" -> Color(0xFF35C8F2)
    "ROYAL PURPLE" -> Color(0xFFC19AFF)
    "EMERALD" -> Color(0xFF55D6A0)
    "RUBY RED" -> Color(0xFFFF7185)
    "PLATINUM" -> Color(0xFFD7E0EA)
    else -> Color(0xFFE9BE68)
}
private fun themeSecondary(theme: String) = when (theme) {
    "GOLDEN CINEMA" -> Color(0xFFB87936)
    "OCEAN BLUE" -> Color(0xFF176D9A)
    "ROYAL PURPLE" -> Color(0xFF7044B5)
    "EMERALD" -> Color(0xFF176D59)
    "RUBY RED" -> Color(0xFF9C294B)
    "PLATINUM" -> Color(0xFF68788C)
    else -> Color(0xFFB87936)
}
private fun themeBackground(theme: String) = when (theme) {
    "GOLDEN CINEMA" -> listOf(Color(0xFF100D0A), Color(0xFF352316), Color(0xFF17121B), Color(0xFF07080D))
    "OCEAN BLUE" -> listOf(Color(0xFF041522), Color(0xFF07506A), Color(0xFF102E4D), Color(0xFF030B15))
    "ROYAL PURPLE" -> listOf(Color(0xFF10091F), Color(0xFF39205F), Color(0xFF21143C), Color(0xFF080711))
    "EMERALD" -> listOf(Color(0xFF061711), Color(0xFF124B3C), Color(0xFF102B27), Color(0xFF050D0B))
    "RUBY RED" -> listOf(Color(0xFF1A080D), Color(0xFF5A1C2B), Color(0xFF2B111E), Color(0xFF0B070C))
    "PLATINUM" -> listOf(Color(0xFF0D131B), Color(0xFF354354), Color(0xFF202B39), Color(0xFF080B10))
    else -> listOf(Color(0xFF100D0A), Color(0xFF352316), Color(0xFF17121B), Color(0xFF07080D))
}
private fun themeSurface(theme: String) = when (theme) {
    "GOLDEN CINEMA" -> Color(0xFF211A15)
    "OCEAN BLUE" -> Color(0xFF0B2635)
    "ROYAL PURPLE" -> Color(0xFF211735)
    "EMERALD" -> Color(0xFF102A23)
    "RUBY RED" -> Color(0xFF30141E)
    "PLATINUM" -> Color(0xFF1B2531)
    else -> Color(0xFF211A15)
}

private data class HomeCatalog(
    val live: List<TvChannel>,
    val sport: List<TvChannel>,
    val movies: List<TvChannel>,
    val series: List<TvChannel>
)

private data class ChannelCatalog(
    val categories: List<String>,
    val countryGroups: Map<String, List<TvChannel>>,
    val countryOptions: List<String>,
    val countryChannelCounts: Map<String, Int>,
    val bouquetOptions: List<String>,
    val bouquetChannelCounts: Map<String, Int>
)

@Composable
private fun <T> rememberOffMain(key: Any?, fallback: T, calculation: () -> T): T {
    val result = remember(key) { mutableStateOf(fallback) }
    LaunchedEffect(key) {
        result.value = withContext(Dispatchers.Default) { calculation() }
    }
    return result.value
}

@Composable
private fun ROKHOUSplash(content: @Composable () -> Unit) {
    var visible by rememberSaveable { mutableStateOf(true) }
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "rokhouLogo")
    val orbit by transition.animateFloat(
        initialValue = -3f, targetValue = 3f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(2600, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ), label = "logoOrbit"
    )
    val shimmer by transition.animateFloat(
        initialValue = 0.72f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(1800, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ), label = "logoShimmer"
    )
    var entered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        entered = true
        delay(7_500)
        visible = false
    }
    Box(Modifier.fillMaxSize()) {
        content()
        if (visible) {
            Box(Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0xFF07121E), Color(0xFF101B28), Color(0xFF070D16)))
            ), contentAlignment = Alignment.Center) {
                // A refined private-theatre atmosphere behind the animated identity.
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Box(Modifier.fillMaxHeight().width(34.dp).background(
                        Brush.horizontalGradient(listOf(Color(0xFF5A4328), Color(0xFF17202A), Color.Transparent))
                    ))
                    Box(Modifier.fillMaxHeight().width(34.dp).background(
                        Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF17202A), Color(0xFF5A4328)))
                    ))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.graphicsLayer {
                        alpha = if (entered) 1f else 0f
                        scaleX = if (entered) 1f else 0.82f
                        scaleY = if (entered) 1f else 0.82f
                    }) {
                    Image(
                        painter = androidx.compose.ui.res.painterResource(id = R.drawable.ic_launcher_foreground),
                        contentDescription = "Emblème ROKHOU CINEMA",
                        modifier = Modifier.size(142.dp).graphicsLayer {
                            rotationZ = orbit
                            alpha = shimmer
                            shadowElevation = 18.dp.toPx()
                        },
                        contentScale = ContentScale.Fit
                    )
                    Text("ROKHOU", color = Color(0xFFE7D2A6),
                        fontSize = 30.sp, fontWeight = FontWeight.Light,
                        letterSpacing = 5.sp,
                        modifier = Modifier.graphicsLayer { alpha = shimmer })
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(34.dp).height(1.dp).background(Color(0xFFB99A68)))
                        Text("C I N E M A", color = Color(0xFFC5B18E),
                            fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 2.sp)
                        Box(Modifier.width(34.dp).height(1.dp).background(Color(0xFFB99A68)))
                    }
                }
            }
        }
    }
}

private data class RemoteAppUpdate(val versionCode: Long, val versionName: String, val downloadUrl: String)

private suspend fun checkForRemoteAppUpdate(context: android.content.Context): RemoteAppUpdate? =
    withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val installedInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val installedCode = if (Build.VERSION.SDK_INT >= 28) installedInfo.longVersionCode else installedInfo.versionCode.toLong()
            connection = (URL("https://api.github.com/repos/rokhoualin-cyber/ALIN8K/releases/latest").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ROKHOU-CINEMA-Android")
            }
            if (connection.responseCode !in 200..299) return@withContext null
            val payload = connection.inputStream.bufferedReader().use { it.readText() }
            val release = JSONObject(payload)
            val body = release.optString("body", "")
            val remoteCode = Regex("ROKHOU_VERSION_CODE\\s*=\\s*(\\d+)").find(body)?.groupValues?.getOrNull(1)?.toLongOrNull()
                ?: return@withContext null
            if (remoteCode <= installedCode) return@withContext null
            val assets = release.optJSONArray("assets") ?: return@withContext null
            val apk = (0 until assets.length()).map { assets.optJSONObject(it) }
                .firstOrNull { it?.optString("name") == "app-release.apk" }
                ?: return@withContext null
            val downloadUrl = apk.optString("browser_download_url").takeIf { it.startsWith("https://") }
                ?: return@withContext null
            val remoteName = Regex("ROKHOU_VERSION_NAME\\s*=\\s*([^\\r\\n]+)").find(body)?.groupValues?.getOrNull(1)?.trim()
                ?: release.optString("name", "نسخة جديدة")
            RemoteAppUpdate(remoteCode, remoteName, downloadUrl)
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }


private fun applySavedAppLocale(context: android.content.Context) {
    val code = context.getSharedPreferences("alin8k_ui", android.content.Context.MODE_PRIVATE)
        .getString("app_language", "fr")?.takeIf { it in setOf("fr", "ar", "en") } ?: "fr"
    val locale = Locale.forLanguageTag(code)
    Locale.setDefault(locale)
    val configuration = android.content.res.Configuration(context.resources.configuration)
    configuration.setLocale(locale)
    @Suppress("DEPRECATION")
    context.resources.updateConfiguration(configuration, context.resources.displayMetrics)
}

@androidx.media3.common.util.UnstableApi
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySavedAppLocale(this)
        installCrashDiagnostics()
        setContent { Alin8KApp() }
        showPreviousCrashIfAvailable()
    }

    private fun installCrashDiagnostics() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val report = buildString {
                    append("Thread: ").append(thread.name).append('\n')
                    append("Error: ").append(error.javaClass.name).append('\n')
                    append(android.util.Log.getStackTraceString(error))
                }.take(12000)
                getSharedPreferences("rokhou_crash_diagnostics", MODE_PRIVATE)
                    .edit().putString("last_crash_report", report).commit()
            }
            previousHandler?.uncaughtException(thread, error)
                ?: android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    private fun showPreviousCrashIfAvailable() {
        val prefs = getSharedPreferences("rokhou_crash_diagnostics", MODE_PRIVATE)
        val report = prefs.getString("last_crash_report", null) ?: return
        val details = android.widget.TextView(this).apply {
            text = report
            textSize = 12f
            setTextIsSelectable(true)
            setPadding(24, 16, 24, 16)
        }
        val scroll = android.widget.ScrollView(this).apply { addView(details) }
        android.app.AlertDialog.Builder(this)
            .setTitle("تقرير إغلاق التطبيق السابق")
            .setMessage("تم حفظ سبب الإغلاق. انسخ التقرير وأرسله هنا حتى نحدد الخطأ.")
            .setView(scroll)
            .setPositiveButton("نسخ التقرير") { _, _ ->
                val clipboard = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Crash report", report))
                android.widget.Toast.makeText(this, "تم نسخ التقرير. الصقه هنا في المحادثة.", android.widget.Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("إغلاق", null)
            .setNeutralButton("مسح التقرير") { _, _ ->
                prefs.edit().remove("last_crash_report").apply()
            }
            .show()
    }
}

data class Subscription(
    val id: Int, val name: String, val type: String, val address: String,
    val username: String = "", val password: String = "",
    val status: String = "Non vérifié",
    val isOfficial: Boolean = false,
    val isWorking: Boolean? = null,
    val channelCount: Int = 0,
    val lastTestAt: Long? = null,
    val xmltvUrl: String = "",
    val expiresAt: Long? = null,
    val loadLive: Boolean = true,
    val loadMovies: Boolean = true,
    val loadSeries: Boolean = true
)

private fun localizedSectionName(name: String, language: String): String {
    if (language == "fr") return name
    val labels = mapOf(
        "Accueil" to ("الرئيسية" to "Home"),
        "TV en direct" to ("البث المباشر" to "Live TV"),
        "Films" to ("الأفلام" to "Movies"),
        "Séries" to ("المسلسلات" to "Series"),
        "Sport" to ("الرياضة" to "Sports"),
        "Musique" to ("الموسيقى" to "Music"),
        "Documentaires" to ("وثائقيات" to "Documentaries"),
        "Jeunesse" to ("الأطفال" to "Kids"),
        "Ramadan" to ("رمضان" to "Ramadan"),
        "Coran" to ("القرآن الكريم" to "Quran"),
        "Explorer" to ("استكشف" to "Explore"),
        "ROKHOU WORLD" to ("روخو وورلد" to "ROKHOU WORLD"),
        "AI CINEMA" to ("سينما الذكاء الاصطناعي" to "AI CINEMA"),
        "Jeux & Divertissement" to ("الألعاب والترفيه" to "Games & Fun"),
        "Ma Bibliothèque" to ("مكتبتي" to "My Library"),
        "Recherche" to ("بحث" to "Search"),
        "Alertes sportives" to ("تنبيهات رياضية" to "Sports Alerts"),
        "Watch Party" to ("مشاهدة جماعية" to "Watch Party"),
        "Paramètres" to ("الإعدادات" to "Settings")
    )
    val pair = labels[name] ?: return name
    return if (language == "ar") pair.first else pair.second
}

private val sections = listOf(
     "Accueil" to Icons.Default.Home, "TV en direct" to Icons.Default.LiveTv,
    "Films" to Icons.Default.Movie, "Séries" to Icons.Default.Theaters,
    "Sport" to Icons.Default.SportsSoccer, "Musique" to Icons.Default.Headphones, "Documentaires" to Icons.Default.Article,
    "Jeunesse" to Icons.Default.ChildCare,
    "Ramadan" to Icons.Default.Mosque, "Coran" to Icons.Default.MenuBook,
    "Explorer" to Icons.Default.Explore, "ROKHOU WORLD" to Icons.Default.Public, "AI CINEMA" to Icons.Default.AutoAwesome, "Jeux & Divertissement" to Icons.Default.SportsEsports,
    "Ma Bibliothèque" to Icons.Default.VideoLibrary, "Recherche" to Icons.Default.Search,
    "Alertes sportives" to Icons.Default.Notifications, "Watch Party" to Icons.Default.Groups, "Paramètres" to Icons.Default.Settings
)

@androidx.media3.common.util.UnstableApi
@Composable
fun Alin8KApp() {
    val activity = LocalActivity.current
    var showExitConfirmation by rememberSaveable { mutableStateOf(false) }
    var showSectionDirectory by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf("Accueil") }
    val appContext = LocalContext.current.applicationContext
    var availableUpdate by remember { mutableStateOf<RemoteAppUpdate?>(null) }
    var updatePromptDismissed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(appContext) {
        delay(1200)
        availableUpdate = checkForRemoteAppUpdate(appContext)
    }
    var selectedTheme by rememberSaveable { mutableStateOf(appContext.getSharedPreferences("alin8k_ui", android.content.Context.MODE_PRIVATE).getString("theme", "GOLDEN CINEMA")?.takeIf { it in themeNames } ?: "GOLDEN CINEMA") }
    val uiPreferences = remember(appContext) { appContext.getSharedPreferences("alin8k_ui", android.content.Context.MODE_PRIVATE) }
    var selectedLanguage by rememberSaveable { mutableStateOf(uiPreferences.getString("app_language", "fr")?.takeIf { it in setOf("fr", "ar", "en") } ?: "fr") }
    var selectedBackgroundIndex by rememberSaveable {
        mutableIntStateOf(uiPreferences.getInt("cinema_background_index", 0).coerceIn(0, homeBackgrounds.lastIndex))
    }
    var backgroundAutoRotate by rememberSaveable {
        mutableStateOf(uiPreferences.getBoolean("cinema_background_auto_rotate", true))
    }
    var backgroundRotationSeconds by rememberSaveable {
        mutableIntStateOf(60)
    }
    var screensaverEnabled by rememberSaveable {
        mutableStateOf(uiPreferences.getBoolean("screensaver_enabled", true))
    }
    val isTelevisionDevice = remember(appContext) {
        val uiMode = appContext.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_TYPE_MASK
        uiMode == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION ||
            appContext.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
    }
    var screensaverTimeoutMinutes by rememberSaveable {
        mutableIntStateOf(uiPreferences.getInt("screensaver_timeout_minutes", 5).coerceIn(1, 30))
    }
    var notificationsEnabled by rememberSaveable {
        mutableStateOf(uiPreferences.getBoolean("notifications_enabled", true))
    }
    var showScreensaver by rememberSaveable { mutableStateOf(false) }
    var lastUserInteractionAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var screensaverNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var screensaverBackgroundIndex by rememberSaveable { mutableIntStateOf(selectedBackgroundIndex) }
    val screensaverFocusRequester = remember { FocusRequester() }
    val lifecycleOwner = activity as? LifecycleOwner
    var appInForeground by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true)
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    appInForeground = true
                    lastUserInteractionAt = System.currentTimeMillis()
                    showScreensaver = false
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> appInForeground = false
                else -> Unit
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }
    val sectionBackgroundPositions = remember { mutableStateMapOf<String, Int>() }
    val activeSectionBackgrounds = when {
        selected == "Films" -> filmBackgrounds
        selected == "Séries" -> seriesBackgrounds
        selected == "Sport" -> sportBackgrounds
        selected == "TV en direct" -> liveTvBackgrounds
        selected == "Coran" || selected == "Ramadan" ||
            selected in setOf("قارئ القرآن الكريم", "المصحف الشريف", "مواقيت الصلاة", "الأذكار") -> quranBackgrounds
        selected == "Paramètres" -> technologyBackgrounds
        else -> cinemaBackgrounds
    }
    LaunchedEffect(selected, appInForeground, backgroundAutoRotate) {
        if (backgroundAutoRotate && appInForeground) {
            while (true) {
                delay(60_000L)
                if (selected == "Accueil") {
                    selectedBackgroundIndex = (selectedBackgroundIndex + 1) % homeBackgrounds.size
                    uiPreferences.edit()
                        .putInt("cinema_background_index", selectedBackgroundIndex)
                        .putBoolean("cinema_background_auto_rotate", backgroundAutoRotate)
                        .putInt("cinema_background_rotation_seconds", backgroundRotationSeconds)
                        .apply()
                } else {
                    val current = sectionBackgroundPositions[selected] ?: 0
                    sectionBackgroundPositions[selected] = (current + 1) % activeSectionBackgrounds.size
                }
            }
        }
    }
    val selectedBackgroundUrl = homeBackgrounds[selectedBackgroundIndex].url
    // Every section rotates through its own image group; the Home layout stays unchanged.
    val sectionPosition = (sectionBackgroundPositions[selected] ?: 0) % activeSectionBackgrounds.size
    val sectionBackgroundUrl = if (selected == "Accueil") selectedBackgroundUrl else activeSectionBackgrounds[sectionPosition].url
    LaunchedEffect(screensaverEnabled, screensaverTimeoutMinutes, lastUserInteractionAt, appInForeground, selected, isTelevisionDevice) {
        if (screensaverEnabled && isTelevisionDevice && appInForeground && selected != "Paramètres") {
            delay(screensaverTimeoutMinutes * 60_000L)
            showScreensaver = true
        } else {
            showScreensaver = false
        }
    }
    LaunchedEffect(showScreensaver) {
        if (showScreensaver) {
            delay(120L)
            runCatching { screensaverFocusRequester.requestFocus() }
        }
    }
    LaunchedEffect(showScreensaver) {
        while (showScreensaver) {
            screensaverNow = System.currentTimeMillis()
            delay(1000L)
        }
    }
    LaunchedEffect(showScreensaver) {
        if (showScreensaver) {
            screensaverBackgroundIndex = selectedBackgroundIndex
            while (showScreensaver) {
                delay(30_000L)
                screensaverBackgroundIndex = (screensaverBackgroundIndex + 1) % homeBackgrounds.size
            }
        }
    }
    var showThemePicker by rememberSaveable { mutableStateOf(!appContext.getSharedPreferences("alin8k_ui", android.content.Context.MODE_PRIVATE).getBoolean("theme_selected", false)) }
    val parentalPrefs = remember(appContext) { appContext.getSharedPreferences("alin8k_parental", android.content.Context.MODE_PRIVATE) }
    var parentalPinHash by rememberSaveable { mutableStateOf(parentalPrefs.getString("pin_hash", null)) }
    // Migrate legacy whole-section locks away: parental protection is adult-channel-only.
    var protectedSections by remember {
        mutableStateOf(parentalPrefs.getStringSet("locked_sections", emptySet()).orEmpty()
            .filter { it == "ADULT_CHANNELS" }.toSet())
    }
    var pendingProtectedSection by rememberSaveable { mutableStateOf<String?>(null) }
    var pinInput by rememberSaveable { mutableStateOf("") }
    var pinError by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingProfileSwitch by rememberSaveable { mutableStateOf<String?>(null) }
    var profileSwitchPin by rememberSaveable { mutableStateOf("") }
    var profileSwitchError by rememberSaveable { mutableStateOf<String?>(null) }
    val profileAccessStore = remember(appContext) { ProfileAccessStore(appContext) }
    var quranSection by rememberSaveable { mutableStateOf<String?>(null) }
    var sectionHistory by rememberSaveable { mutableStateOf(listOf<String>()) }
    val openSection: (String) -> Unit = { destination ->
        if (destination != selected) {
            sectionHistory = (sectionHistory.filterNot { it == destination } + selected).takeLast(20)
            selected = destination
        }
    }
    val returnToPreviousSection: () -> Unit = {
        if (sectionHistory.isNotEmpty()) {
            selected = sectionHistory.last()
            sectionHistory = sectionHistory.dropLast(1)
        } else if (selected != "Accueil") {
            selected = "Accueil"
        } else {
            showExitConfirmation = true
        }
    }
    BackHandler {
        when {
            quranSection != null -> quranSection = null
            else -> returnToPreviousSection()
        }
    }
    val profilePrefs = remember(appContext) { appContext.getSharedPreferences("alin8k_profiles", android.content.Context.MODE_PRIVATE) }
    var profiles by remember {
        mutableStateOf(profilePrefs.getStringSet("profiles", setOf("Principal")).orEmpty().toList().ifEmpty { listOf("Principal") }.sorted())
    }
    var activeProfile by rememberSaveable {
        mutableStateOf(profilePrefs.getString("active_profile", "Principal") ?: "Principal")
    }
    // Each family profile owns a separate encrypted subscription store.
    val subscriptionStore = remember(appContext, activeProfile) { SubscriptionStore(appContext, activeProfile) }
    // Whole-section profile locks are retired: parental protection is adult-channel-only.
    var profileLockedSections by remember(activeProfile) {
        mutableStateOf(emptySet<String>())
    }
    var kidsModeEnabled by remember(activeProfile) {
        mutableStateOf(profilePrefs.getBoolean("kids_mode:$activeProfile", false))
    }
    val usageDayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var kidsDailyLimitMinutes by remember(activeProfile) {
        mutableIntStateOf(profilePrefs.getInt("kids_daily_limit_minutes:$activeProfile", 0).coerceIn(0, 240))
    }
    var kidsUsageMinutes by remember(activeProfile, usageDayKey) {
        mutableIntStateOf(profilePrefs.getInt("kids_usage:$activeProfile:$usageDayKey", 0).coerceAtLeast(0))
    }
    var kidsLimitReached by rememberSaveable(activeProfile, usageDayKey) { mutableStateOf(false) }
    var kidsLimitPin by rememberSaveable { mutableStateOf("") }
    var kidsLimitPinError by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(activeProfile, kidsModeEnabled, kidsDailyLimitMinutes, appInForeground) {
        if (kidsModeEnabled && kidsDailyLimitMinutes > 0 &&
            kidsUsageMinutes >= kidsDailyLimitMinutes) {
            kidsLimitReached = true
        }
        while (kidsModeEnabled && appInForeground && kidsDailyLimitMinutes > 0 &&
            kidsUsageMinutes < kidsDailyLimitMinutes) {
            delay(60_000L)
            kidsUsageMinutes = (kidsUsageMinutes + 1).coerceAtMost(kidsDailyLimitMinutes)
            profilePrefs.edit().putInt("kids_usage:$activeProfile:$usageDayKey", kidsUsageMinutes).apply()
            if (kidsUsageMinutes >= kidsDailyLimitMinutes) kidsLimitReached = true
        }
    }
    val navigateToSection: (String) -> Unit = { destination ->
        val isLocked = destination in protectedSections || destination in profileLockedSections
        if (isLocked) {
            if (parentalPinHash.isNullOrBlank()) {
                openSection("Paramètres")
                android.widget.Toast.makeText(appContext, "يجب إعداد رمز PIN للوالدين أولاً", android.widget.Toast.LENGTH_LONG).show()
            } else {
                pendingProtectedSection = destination
                pinInput = ""
                pinError = null
            }
        } else openSection(destination)
    }
    val channelLibraryStore = remember(appContext, activeProfile) { ChannelLibraryStore(appContext, activeProfile) }
    // Migrate older entries that stored Xtream get.php credentials as an M3U URL.
    var subscriptions by remember(activeProfile) {
        mutableStateOf(subscriptionStore.load().map { IptvRepository.normalizeSubscription(it) })
    }
    var favoriteChannels by remember(activeProfile) { mutableStateOf(channelLibraryStore.loadFavorites()) }
    var recentChannels by remember(activeProfile) { mutableStateOf(channelLibraryStore.loadRecent()) }
    var customChannelLists by remember(activeProfile) { mutableStateOf(channelLibraryStore.loadCustomLists()) }
    var selectedSubscriptionId by rememberSaveable(activeProfile) {
        mutableIntStateOf(
            profilePrefs.getInt("active_subscription_id:$activeProfile",
                if (activeProfile == "Principal") appContext.getSharedPreferences("alin8k_ui", android.content.Context.MODE_PRIVATE).getInt("active_subscription_id", 0) else 0)
                .takeIf { id -> id != 0 && subscriptions.any { it.id == id } }
                ?: (subscriptions.firstOrNull()?.id ?: 0)
        )
    }
    LaunchedEffect(subscriptions, activeProfile) { subscriptionStore.save(subscriptions) }
    LaunchedEffect(favoriteChannels, recentChannels, activeProfile) {
        channelLibraryStore.saveFavorites(favoriteChannels)
        channelLibraryStore.saveRecent(recentChannels)
    }
    LaunchedEffect(customChannelLists, activeProfile) {
        channelLibraryStore.saveCustomLists(customChannelLists)
    }
    var showAdd by remember { mutableStateOf(false) }
    var showPhonePairing by remember { mutableStateOf(false) }
    var phonePairingUrl by remember { mutableStateOf<String?>(null) }
    var remotePairingSession by remember { mutableStateOf<RemotePairingSession?>(null) }
    LaunchedEffect(showPhonePairing, remotePairingSession, activeProfile) {
        val pairing = remotePairingSession
        if (showPhonePairing && pairing != null) {
            var receivedSubscription: Subscription? = null
            var saveWarningShown = false
            while (showPhonePairing && System.currentTimeMillis() < pairing.expiresAt) {
                try {
                    if (receivedSubscription == null) {
                        receivedSubscription = RemotePairingClient.poll(pairing)
                    }
                    val received = receivedSubscription
                    if (received != null) {
                        val nextId = (subscriptions.maxOfOrNull { it.id } ?: 0) + 1
                        val updated = subscriptions + received.copy(id = nextId)
                        if (subscriptionStore.save(updated)) {
                            subscriptions = updated
                            showPhonePairing = false
                            remotePairingSession = null
                            phonePairingUrl = null
                            openSection("Paramètres")
                            android.widget.Toast.makeText(appContext, "تم استقبال الاشتراك وحفظه بنجاح.", android.widget.Toast.LENGTH_LONG).show()
                            break
                        } else {
                            if (!saveWarningShown) {
                                saveWarningShown = true
                                android.widget.Toast.makeText(appContext, "تعذر حفظ الاشتراك في التخزين المشفّر. سيُعاد الحفظ تلقائياً.", android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Retry transient network errors until this short-lived QR session expires.
                }
                delay(2_000)
            }
            if (showPhonePairing && System.currentTimeMillis() >= pairing.expiresAt) {
                showPhonePairing = false
                remotePairingSession = null
                phonePairingUrl = null
                android.widget.Toast.makeText(appContext, "انتهت صلاحية رمز QR. أنشئ رمزاً جديداً.", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
    var editing by remember { mutableStateOf<Subscription?>(null) }
    var channels by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    val adultChannelsLocked = "ADULT_CHANNELS" in protectedSections
    val hideAdultChannels = kidsModeEnabled || adultChannelsLocked
    val activeChannels = rememberOffMain(listOf(channels, selectedSubscriptionId, hideAdultChannels), emptyList()) {
        val selectedSource = if (selectedSubscriptionId == 0) channels
            else channels.filter { it.sourceId == selectedSubscriptionId }
        filterAdultChannels(selectedSource, hideAdultChannels)
    }
    var loadingChannels by remember { mutableStateOf(false) }
    var channelError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var channelLoadJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var channelLoadGeneration by remember { mutableIntStateOf(0) }
    var extrasLoadJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var pendingSportsReminder by remember { mutableStateOf<TvChannel?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val pending = pendingSportsReminder
        pendingSportsReminder = null
        if (granted && pending != null && notificationsEnabled) {
            scheduleSportsReminder(activity ?: appContext, pending)
        } else if (!granted) {
            android.widget.Toast.makeText(appContext, "يجب السماح بالإشعارات لاستقبال التذكير الرياضي.", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val requestSportsReminder: (TvChannel) -> Unit = { channel ->
        if (!notificationsEnabled) {
            android.widget.Toast.makeText(appContext, "التنبيهات متوقفة من الإعدادات.", android.widget.Toast.LENGTH_SHORT).show()
        } else if (android.os.Build.VERSION.SDK_INT >= 33 &&
            appContext.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            pendingSportsReminder = channel
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            scheduleSportsReminder(activity ?: appContext, channel)
        }
    }
    val loadChannels: () -> Unit = {
        channelLoadJob?.cancel()
        channelLoadJob = null
        channelLoadGeneration++
        val generation = channelLoadGeneration
        if (subscriptions.isEmpty()) {
            extrasLoadJob?.cancel()
            loadingChannels = false
            channels = emptyList()
            channelError = "Ajoutez une source IPTV dans les paramètres, puis choisissez celle à activer."
        } else {
            extrasLoadJob?.cancel()
            loadingChannels = true
            channelLoadJob = scope.launch {
            channelError = null
            channels = emptyList()
            val loaded = mutableListOf<TvChannel>()
            val failures = mutableListOf<String>()
            val extraSources = mutableListOf<Subscription>()
            try {
                // Load only the provider explicitly selected by the user.
                val source = subscriptions.firstOrNull { it.id == selectedSubscriptionId }
                if (source == null) {
                    channels = emptyList()
                    channelError = "Choisissez un abonnement à utiliser."
                } else {
                    try {
                        subscriptions = subscriptions.map {
                            if (it.id == source.id) it.copy(
                                status = if (source.type == "M3U") "جاري قراءة قائمة M3U..." else "جاري الاتصال...",
                                isWorking = null
                            ) else it
                        }
                        val loadedSourceContent = when (source.type) {
                            "M3U" -> if (source.loadLive || source.loadMovies || source.loadSeries) {
                                IptvRepository.load(source).filter { item ->
                                    when (item.mediaKind) {
                                        "movie" -> source.loadMovies
                                        "series_episode" -> source.loadSeries
                                        else -> source.loadLive
                                    }
                                }
                            } else emptyList()
                            else -> if (source.loadLive) IptvRepository.load(source) else emptyList()
                        }
                        val liveChannels = loadedSourceContent
                        val expiryTimestamp = if (source.type == "Xtream") {
                            try {
                                IptvRepository.getExpiryTimestamp(source)
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                null
                            }
                        } else null
                        loaded.addAll(liveChannels.map { it.copy(sourceId = source.id) })
                        channels = loaded.distinctBy { "${it.sourceId}:${it.url}" }

                        // Queue VOD and series work; one background worker processes sources sequentially.
                        if ((source.type == "Xtream" || source.type == "Stalker") &&
                            (source.loadMovies || source.loadSeries)) extraSources.add(source)
                        if (source.loadLive && liveChannels.none { it.mediaKind == "live" } &&
                            source.type != "Xtream" && source.type != "M3U") {
                            throw IllegalStateException("Le fournisseur n'a retourné aucun contenu.")
                        }
                        subscriptions = subscriptions.map {
                            if (it.id == source.id) it.copy(
                                status = "Connexion réussie • ${liveChannels.size} chaînes",
                                isWorking = true,
                                channelCount = liveChannels.size,
                                lastTestAt = System.currentTimeMillis(),
                                expiresAt = expiryTimestamp ?: it.expiresAt
                            ) else it
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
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
                if (extraSources.isNotEmpty()) {
                    extrasLoadJob = scope.launch {
                        for (source in extraSources) {
                            if (channelLoadGeneration != generation || selectedSubscriptionId != source.id) break
                            val extraContent = try {
                                IptvRepository.loadExtras(source)
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                emptyList()
                            }
                            val sourceStillActive = subscriptions.any {
                                it.id == source.id && it.address == source.address &&
                                    it.username == source.username && it.password == source.password
                            }
                            if (extraContent.isNotEmpty() && sourceStillActive &&
                                channelLoadGeneration == generation && selectedSubscriptionId == source.id) {
                                val existingUrls = channels.map { "${it.sourceId}:${it.url}" }.toSet()
                                val additions = extraContent.map { it.copy(sourceId = source.id) }
                                    .filterNot { "${it.sourceId}:${it.url}" in existingUrls }
                                if (additions.isNotEmpty()) channels = channels + additions
                            }
                        }
                    }
                }
                channelError = when {
                    failures.isNotEmpty() && channels.isNotEmpty() -> "تم تحميل " + channels.size + " عنصراً، وتعذر تحميل بعض المصادر: " + failures.joinToString(" • ")
                    failures.isNotEmpty() -> failures.joinToString(" • ")
                    channels.isEmpty() && selectedSubscriptionId == 0 -> "Choisissez un abonnement à utiliser."
                    channels.isEmpty() -> "Aucun contenu trouvé dans la source sélectionnée."
                    else -> null
                }
            } finally {
                if (channelLoadGeneration == generation) {
                    loadingChannels = false
                    channelLoadJob = null
                }
            }
            }
        }
    }

    // Only the selected subscription is loaded. Adding another saved subscription does not
    // interrupt the current one; changing the selection cancels its pending work and loads the new one.
    val activeSourceSignature = subscriptions.firstOrNull { it.id == selectedSubscriptionId }?.let {
        "${it.id}:${it.type}:${it.address}:${it.username}:${it.password}:live=${it.loadLive}:movies=${it.loadMovies}:series=${it.loadSeries}"
    }.orEmpty()
    val sourceSignature = "$activeProfile|active=$selectedSubscriptionId|$activeSourceSignature"
    LaunchedEffect(sourceSignature) {
        loadChannels()
    }
    LaunchedEffect(subscriptions.map { it.id }, activeProfile) {
        if (subscriptions.isEmpty()) {
            selectedSubscriptionId = 0
            profilePrefs.edit().putInt("active_subscription_id:$activeProfile", 0).apply()
        } else if (subscriptions.none { it.id == selectedSubscriptionId }) {
            val nextId = subscriptions.first().id
            selectedSubscriptionId = nextId
            profilePrefs.edit().putInt("active_subscription_id:$activeProfile", nextId).apply()
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides
            if (selectedLanguage == "ar") androidx.compose.ui.unit.LayoutDirection.Rtl
            else androidx.compose.ui.unit.LayoutDirection.Ltr
    ) {
    MaterialTheme(colorScheme = darkColorScheme(
        background = themeBackground(selectedTheme).last(), surface = themeSurface(selectedTheme),
        primary = themeAccent(selectedTheme), secondary = themeSecondary(selectedTheme),
        onBackground = Color.White, onSurface = Color.White
    )) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(themeBackground(selectedTheme)))) {
            // The selected cinematic image is the full-screen backdrop on Home and every section.
            SectionBackdrop(
                if (selected == "Coran" && quranSection != null) quranSection!! else selected,
                sectionBackgroundUrl
            )
            Column(
                Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val pointerEvent = awaitPointerEvent()
                            if (pointerEvent.changes.any { it.pressed }) {
                                lastUserInteractionAt = System.currentTimeMillis()
                                if (showScreensaver) showScreensaver = false
                            }
                        }
                    }
                }
                .onPreviewKeyEvent { event ->
                    if (event.key == androidx.compose.ui.input.key.Key.Unknown) false
                    else {
                        lastUserInteractionAt = System.currentTimeMillis()
                        if (showScreensaver) {
                            showScreensaver = false
                            true
                        } else {
                            when (event.key) {
                                androidx.compose.ui.input.key.Key.Menu -> { showSectionDirectory = true; true }
                                androidx.compose.ui.input.key.Key.Search -> { navigateToSection("Recherche"); true }
                                androidx.compose.ui.input.key.Key.F1 -> { navigateToSection("TV en direct"); true }
                                androidx.compose.ui.input.key.Key.F2 -> { navigateToSection("Films"); true }
                                androidx.compose.ui.input.key.Key.F3 -> { navigateToSection("Séries"); true }
                                androidx.compose.ui.input.key.Key.F4 -> { navigateToSection("Sport"); true }
                                else -> false
                            }
                        }
                    }
                }
        ) {
            if (selected != "Accueil" && selected != "TV en direct") {
            Row(
                Modifier.fillMaxWidth()
                    .background(Color.Transparent)
                    .padding(horizontal = 22.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selected != "Accueil") {
                    Column(Modifier.width(175.dp)) {
                        Text("ROKHOU", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Text("IPTV  •  PREMIUM 4K", color = themeAccent(selectedTheme), fontSize = 9.sp, letterSpacing = 2.sp)
                    }
                }
                OutlinedButton(
                    onClick = { showSectionDirectory = true },
                    border = null,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = themeAccent(selectedTheme)),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.Menu, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("SECTIONS", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = { openSection("Paramètres"); showAdd = true },
                    colors = ButtonDefaults.buttonColors(containerColor = themeAccent(selectedTheme), contentColor = Color(0xFF111111)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Abonnement", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val visualSection = if (selected == "Coran" && quranSection != null) quranSection!! else selected
                Column(Modifier.fillMaxSize().then(if (selected == "Accueil") Modifier else Modifier.background(
                    Brush.verticalGradient(listOf(Color(0x55050A16), Color(0x22050A16), Color(0x66050A16)))
                )).then(when (selected) {
                    "Accueil" -> Modifier
                    // Preserve the existing Quran and Games screens exactly as requested.
                    "Coran", "Jeux & Divertissement" -> Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    // Keep redesigned inner-page content separate from the independent right navigation rail.
                    else -> Modifier.padding(start = 18.dp, end = 110.dp, top = 9.dp, bottom = 9.dp)
                })) {
                if (selected != "Accueil" && selected != "TV en direct" &&
                    selected != "Films" && selected != "Séries") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ROKHOU  •  ${sectionEyebrow(visualSection)}", color = sectionAccent(visualSection), fontSize = 10.sp, letterSpacing = 1.7.sp)
                        Text(visualSection, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    }
                    Text(sectionTagline(visualSection), color = sectionAccent(visualSection), fontSize = 10.sp, letterSpacing = 1.2.sp)
                }
                Spacer(Modifier.height(18.dp))
                }
                when (selected) {
                    "ROKHOU WORLD" -> RokhouWorldPage()
                    "Paramètres" -> SettingsPage(subscriptions, selectedTheme = selectedTheme, backgroundIndex = selectedBackgroundIndex,
                        selectedLanguage = selectedLanguage,
                        onLanguageChange = { language ->
                            if (language != selectedLanguage) {
                                selectedLanguage = language
                                uiPreferences.edit().putString("app_language", language).apply()
                                activity?.recreate()
                            }
                        },
                        screensaverEnabled = screensaverEnabled,
                        screensaverTimeoutMinutes = screensaverTimeoutMinutes,
                        onScreensaverEnabledChange = { enabled -> screensaverEnabled = enabled; uiPreferences.edit().putBoolean("screensaver_enabled", enabled).apply() },
                        onScreensaverTimeoutChange = { minutes -> screensaverTimeoutMinutes = minutes; uiPreferences.edit().putInt("screensaver_timeout_minutes", minutes).apply() },
                        notificationsEnabled = notificationsEnabled,
                        onNotificationsEnabledChange = { enabled -> notificationsEnabled = enabled; uiPreferences.edit().putBoolean("notifications_enabled", enabled).apply() },
                        backupData = RokhouBackupData(
                            subscriptions, favoriteChannels, recentChannels, customChannelLists, selectedTheme,
                            selectedBackgroundIndex, backgroundAutoRotate, backgroundRotationSeconds,
                            screensaverEnabled, screensaverTimeoutMinutes, notificationsEnabled
                        ),
                        onRestoreBackup = { backup ->
                            val protectedOfficial = subscriptions.firstOrNull { it.isOfficial }
                            subscriptions = backup.subscriptions.filterNot { it.isOfficial || it.id == protectedOfficial?.id } +
                                listOfNotNull(protectedOfficial)
                            favoriteChannels = backup.favorites
                            recentChannels = backup.recent
                            customChannelLists = backup.customLists
                            selectedTheme = backup.selectedTheme.takeIf { it in themeNames } ?: "GOLDEN CINEMA"
                            selectedBackgroundIndex = backup.backgroundIndex.coerceIn(homeBackgrounds.indices)
                            backgroundAutoRotate = backup.backgroundAutoRotate
                            backgroundRotationSeconds = 60
                            screensaverEnabled = backup.screensaverEnabled
                            screensaverTimeoutMinutes = backup.screensaverTimeoutMinutes.coerceIn(1, 30)
                            notificationsEnabled = backup.notificationsEnabled
                            uiPreferences.edit()
                                .putString("theme", selectedTheme).putBoolean("theme_selected", true)
                                .putInt("cinema_background_index", selectedBackgroundIndex)
                                .putBoolean("cinema_background_auto_rotate", backgroundAutoRotate)
                                .putInt("cinema_background_rotation_seconds", backgroundRotationSeconds)
                                .putBoolean("screensaver_enabled", screensaverEnabled)
                                .putInt("screensaver_timeout_minutes", screensaverTimeoutMinutes)
                                .putBoolean("notifications_enabled", notificationsEnabled).apply()
                        },
                        onBackgroundChange = { index -> selectedBackgroundIndex = index; uiPreferences.edit().putInt("cinema_background_index", index).apply() },
                        backgroundAutoRotate = backgroundAutoRotate,
                        onBackgroundAutoRotateChange = { enabled -> backgroundAutoRotate = enabled; uiPreferences.edit().putBoolean("cinema_background_auto_rotate", enabled).apply() },
                        backgroundRotationSeconds = backgroundRotationSeconds,
                        onBackgroundRotationSecondsChange = { backgroundRotationSeconds = 60; uiPreferences.edit().putInt("cinema_background_rotation_seconds", 60).apply() },
                        defaultSubscriptionId = selectedSubscriptionId,
                        profiles = profiles, activeProfile = activeProfile,
                        onSwitchProfile = { name ->
                            channelLibraryStore.saveFavorites(favoriteChannels)
                            channelLibraryStore.saveRecent(recentChannels)
                            activeProfile = name
                            profilePrefs.edit().putString("active_profile", name).apply()
                            selected = "Accueil"
                            pendingProfileSwitch = null
                            profileSwitchPin = ""
                        },
                        onAddProfile = { name ->
                            if (profiles.size < 5 && profiles.none { it.equals(name, true) }) {
                                profiles = (profiles + name).distinct().sorted()
                                profilePrefs.edit().putStringSet("profiles", profiles.toSet()).apply()
                            } else if (profiles.size >= 5) {
                                android.widget.Toast.makeText(appContext, "الحد الأقصى هو 5 ملفات عائلية", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        onSetDefault = { item ->
                            selectedSubscriptionId = item.id
                            profilePrefs.edit().putInt("active_subscription_id:$activeProfile", item.id).apply()
                        },
                        onThemeChange = { theme -> selectedTheme = theme; appContext.getSharedPreferences("alin8k_ui", android.content.Context.MODE_PRIVATE).edit().putString("theme", theme).putBoolean("theme_selected", true).apply() },
                        onAdd = { showAdd = true }, onAddFromPhone = {
                            scope.launch {
                                try {
                                    val pairing = RemotePairingClient.createSession()
                                    remotePairingSession = pairing
                                    phonePairingUrl = pairing.phoneUrl
                                    showPhonePairing = true
                                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    val reason = error.message?.takeIf { it.isNotBlank() }
                                        ?: error.javaClass.simpleName
                                    android.widget.Toast.makeText(appContext,
                                        "Échec du jumelage QR : $reason",
                                        android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onEdit = { item -> if (!item.isOfficial) editing = item },
                        onDelete = { item -> if (!item.isOfficial) subscriptions = subscriptions.filterNot { it.id == item.id } },
                        onCheck = { item ->
                            scope.launch {
                                subscriptions = subscriptions.map { if (it.id == item.id) it.copy(status = "Vérification…") else it }
                                try {
                                    IptvRepository.checkConnection(item)
                                    val expiryTimestamp = IptvRepository.getExpiryTimestamp(item)
                                    subscriptions = subscriptions.map {
                                        if (it.id == item.id) it.copy(
                                            status = "Connexion réussie",
                                            isWorking = true,
                                            lastTestAt = System.currentTimeMillis(),
                                            expiresAt = expiryTimestamp ?: it.expiresAt
                                        ) else it
                                    }
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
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
                        },
                        pinConfigured = !parentalPinHash.isNullOrBlank(),
                        kidsModeEnabled = kidsModeEnabled,
                        kidsDailyLimitMinutes = kidsDailyLimitMinutes,
                        onKidsDailyLimitChange = { minutes ->
                            kidsDailyLimitMinutes = minutes.coerceIn(0, 240)
                            profilePrefs.edit().putInt("kids_daily_limit_minutes:$activeProfile", kidsDailyLimitMinutes).apply()
                        },
                        lockedSections = protectedSections,
                        profileLockedSections = profileLockedSections,
                        onToggleProfileProtection = { section, locked ->
                            if (section == "KIDS_MODE") {
                                kidsModeEnabled = locked
                                profilePrefs.edit().putBoolean("kids_mode:$activeProfile", locked).apply()
                                selected = if (locked) "Jeunesse" else "Accueil"
                            } else {
                                val updated = if (locked) profileLockedSections + section else profileLockedSections - section
                                profileLockedSections = updated
                                profileAccessStore.saveLockedSections(activeProfile, updated)
                            }
                        },
                        onVerifyPin = { candidate ->
                            parentalPinHash?.let { PinSecurity.verify(candidate, it) } == true
                        },
                        onSetPin = { hash ->
                            parentalPinHash = hash.takeIf { it.isNotBlank() }
                            parentalPrefs.edit().putString("pin_hash", hash).apply()
                        },
                        onToggleProtection = { section, locked ->
                            val updated = if (locked) protectedSections + section else protectedSections - section
                            protectedSections = updated
                            parentalPrefs.edit().putStringSet("locked_sections", updated).apply()
                        })
                    "Alertes sportives", "Alerte" -> SportsAlertsPage(channels = activeChannels.filter { channel -> (channel.category + " " + channel.name + " " + channel.groupName.orEmpty()).contains(Regex("sport|football|soccer|match|رياضة|كرة", RegexOption.IGNORE_CASE)) }, onSchedule = requestSportsReminder)
                    "Watch Party" -> WatchPartyPage(channels = activeChannels.filter { it.mediaKind == "live" || it.mediaKind == "movie" || it.mediaKind == "series_episode" })
                    "Watch Player" -> WatchPlayerPage(
                        channels = activeChannels.filter { it.mediaKind == "live" || it.mediaKind == "movie" || it.mediaKind == "series_episode" },
                        onPlay = { channel ->
                            recentChannels = listOf(channel) + recentChannels.filterNot { it.url == channel.url }.take(49)
                            playChannel(appContext, channel, activeChannels, activeProfile)
                        }
                    )
                    "Coran" -> { if (quranSection == null) QuranHubPage(openSection = { quranSection = it }) else QuranDetailPage(quranSection!!, onBack = { quranSection = null }, onPlayAudio = { surah -> playChannel(appContext, TvChannel("Récitation : " + surah.name, QuranRepository.audioUrl(surah.number), "Coran")) }) }
                    "Accueil" -> HomePage(onSelect = navigateToSection, theme = selectedTheme, backgroundUrl = selectedBackgroundUrl, channels = activeChannels, recentChannels = filterAdultChannels(recentChannels, hideAdultChannels).take(5), loading = loadingChannels, onLoad = loadChannels, onExitRequest = { showExitConfirmation = true }, onPlay = { channel ->
                        recentChannels = listOf(channel) + recentChannels.filterNot { it.url == channel.url }.take(49)
                        val queue = when (channel.mediaKind) {
                            "live" -> activeChannels.filter { it.mediaKind == "live" }
                            "movie" -> activeChannels.filter { it.mediaKind == "movie" }
                            "series_episode" -> seriesEpisodesFor(activeChannels, channel)
                            else -> listOf(channel)
                        }.ifEmpty { listOf(channel) }
                        playChannel(appContext, channel, queue, activeProfile)
                    })
                    "Explorer" -> BrowsePage(onSelect = navigateToSection)
                    "AI CINEMA" -> AiCinemaPage(
                        channels = activeChannels.filter { it.mediaKind == "movie" || it.mediaKind == "series_episode" },
                        recentChannels = filterAdultChannels(recentChannels, hideAdultChannels),
                        favoriteChannels = filterAdultChannels(favoriteChannels, hideAdultChannels),
                        onPlay = { channel ->
                            recentChannels = listOf(channel) + recentChannels.filterNot { it.url == channel.url }.take(49)
                            playChannel(appContext, channel, activeChannels, activeProfile)
                        },
                        onOpenSearch = { openSection("Recherche") }
                    )
                    "Ma Bibliothèque", "My Bibliothèque" -> LibraryHubPage(
                        favoritesCount = filterAdultChannels(favoriteChannels, hideAdultChannels).size,
                        recentCount = filterAdultChannels(recentChannels, hideAdultChannels).size,
                        onOpenFavorites = { openSection("Favoris") },
                        onOpenRecent = { openSection("Récemment vus") },
                        onOpenSettings = { openSection("Paramètres") }
                    )
                    "Jeux & Divertissement" -> GamesCenterPage()
                    "Recherche" -> GlobalSearchPage(
                        channels = activeChannels,
                        favorites = filterAdultChannels(favoriteChannels, hideAdultChannels).map { it.url }.toSet(),
                        onToggleFavorite = { channel ->
                            favoriteChannels = if (favoriteChannels.any { it.url == channel.url }) favoriteChannels.filterNot { it.url == channel.url }
                                else listOf(channel) + favoriteChannels
                        },
                        onPlay = { channel ->
                            recentChannels = listOf(channel) + recentChannels.filterNot { it.url == channel.url }.take(49)
                            playChannel(appContext, channel, activeChannels, activeProfile)
                        }
                    )
                    "Favoris" -> ChannelLibraryPage("Favoris", filterAdultChannels(favoriteChannels, hideAdultChannels), Icons.Default.Favorite,
                        onPlay = { channel ->
                            recentChannels = listOf(channel) + recentChannels.filterNot { it.url == channel.url }.take(49)
                            playChannel(appContext, channel, profileName = activeProfile)
                        },
                        onRemove = { channel -> favoriteChannels = favoriteChannels.filterNot { it.url == channel.url } },
                        onBrowse = { openSection("TV en direct") })
                    "Récemment vus" -> ChannelLibraryPage("Récemment vus", filterAdultChannels(recentChannels, hideAdultChannels), Icons.Default.History,
                        onPlay = { channel ->
                            recentChannels = listOf(channel) + recentChannels.filterNot { it.url == channel.url }.take(49)
                            playChannel(appContext, channel, profileName = activeProfile)
                        },
                        onRemove = { channel -> recentChannels = recentChannels.filterNot { it.url == channel.url } },
                        onBrowse = { openSection("TV en direct") },
                        activeProfile = activeProfile)
                    "TV en direct" -> ChannelsPage(activeChannels.filter { it.mediaKind == "live" }, subscriptions, loadingChannels, channelError,
                        favorites = favoriteChannels.map { it.url }.toSet(),
                        customLists = customChannelLists,
                        onCustomListsChange = { customChannelLists = it },
                        notificationsEnabled = notificationsEnabled,
                        selectedSubscriptionId = selectedSubscriptionId,
                        onSelectSubscription = { id ->
                            selectedSubscriptionId = id
                            profilePrefs.edit().putInt("active_subscription_id:$activeProfile", id).apply()
                        },
                        onToggleFavorite = { channel ->
                            favoriteChannels = if (favoriteChannels.any { it.url == channel.url }) favoriteChannels.filterNot { it.url == channel.url }
                                else listOf(channel) + favoriteChannels
                        },
                        onLoad = loadChannels,
                        onPlayQuad = { selectedChannels -> playQuadChannels(appContext, selectedChannels) },
                        onPlay = { channel ->
                            recentChannels = listOf(channel) + recentChannels.filterNot { it.url == channel.url }.take(49)
                            playChannel(appContext, channel, activeChannels.filter { it.mediaKind == "live" }, activeProfile)
                        })
                    "Musique", "Documentaires" -> MediaCategoryPage(
                        title = selected, channels = activeChannels, loading = loadingChannels, error = channelError,
                        favorites = favoriteChannels.map { it.url }.toSet(),
                        onToggleFavorite = { channel ->
                            favoriteChannels = if (favoriteChannels.any { it.url == channel.url }) favoriteChannels.filterNot { it.url == channel.url }
                                else listOf(channel) + favoriteChannels
                        },
                        onLoad = loadChannels,
                        onPlay = { channel, queue ->
                            recentChannels = listOf(channel) + recentChannels.filterNot { it.url == channel.url }.take(49)
                            playChannel(appContext, channel, queue, activeProfile)
                        }
                    )
                    "Sport", "Sportif" -> SportsPage(channels = activeChannels, onRefreshChannels = loadChannels, onPlay = { channel ->
                        recentChannels = listOf(channel) + recentChannels.filterNot { it.url == channel.url }.take(49)
                        val sportQueue = activeChannels.filter { candidate ->
                            (candidate.name + " " + candidate.category + " " + candidate.groupName.orEmpty())
                                .contains(Regex("sport|football|soccer|bein|ssc|espn|eurosport|رياضة|كرة", RegexOption.IGNORE_CASE))
                        }
                        playChannel(appContext, channel, sportQueue.ifEmpty { listOf(channel) }, activeProfile)
                    })
                    "Films", "Cinéma", "Séries", "Jeunesse", "Ramadan" -> MediaCategoryPage(
                        title = if (selected == "Cinéma") "Films" else selected,
                        channels = activeChannels,
                        loading = loadingChannels,
                        error = channelError,
                        favorites = favoriteChannels.map { it.url }.toSet(),
                        onToggleFavorite = { channel ->
                            favoriteChannels = if (favoriteChannels.any { it.url == channel.url }) favoriteChannels.filterNot { it.url == channel.url }
                                else listOf(channel) + favoriteChannels
                        },
                        onLoad = loadChannels,
                        onPlay = { channel, queue ->
                            recentChannels = listOf(channel) + recentChannels.filterNot { it.url == channel.url }.take(49)
                            playChannel(appContext, channel, queue, activeProfile)
                        },
                        subscriptions = subscriptions
                    )
                    else -> if (selected.startsWith("Plateforme: ")) PlatformPage(
                        platform = selected.removePrefix("Plateforme: "), channels = activeChannels, loading = loadingChannels,
                        error = channelError, onLoad = loadChannels, onPlay = { channel ->
                            recentChannels = listOf(channel) + recentChannels.filterNot { it.url == channel.url }.take(49)
                            val platformTermsForQueue = platformTerms(selected.removePrefix("Plateforme: "))
                            val platformQueue = activeChannels.filter { candidate ->
                                val searchable = (candidate.name + " " + candidate.category).lowercase(Locale.ROOT)
                                platformTermsForQueue.any { searchable.contains(it.lowercase(Locale.ROOT)) }
                            }
                            playChannel(appContext, channel, platformQueue.ifEmpty { listOf(channel) }, activeProfile)
                        }
                    ) else FeaturePage(selected, listOf("Explorer", "Favoris", "Récemment vus"), "Cette rubrique sera alimentée par le catalogue de votre fournisseur.")
                }
                }
            }
        }
            if (selected != "Accueil") {
                Column(
                    Modifier.align(Alignment.CenterEnd).width(78.dp).fillMaxHeight()
                        .verticalScroll(rememberScrollState()).padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    sections.forEach { (name, _) ->
                        val active = selected == name
                        var focused by remember(name) { mutableStateOf(false) }
                        Column(
                            Modifier.wrapContentWidth().clip(RoundedCornerShape(7.dp))
                                .background(if (active || focused) Color(0x2238BDF8) else Color.Transparent)
                                .onFocusChanged { focused = it.isFocused }
                                .clickable { navigateToSection(name) }.focusable()
                                .padding(horizontal = 6.dp, vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(localizedSectionName(name, selectedLanguage),
                                color = if (active || focused) Color(0xFF55CCFF) else Color.White.copy(alpha = .82f),
                                fontSize = 8.sp, fontWeight = if (active || focused) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1)
                            if (active || focused) {
                                Box(Modifier.width(20.dp).height(2.dp)
                                    .background(Color(0xFF38BDF8), RoundedCornerShape(2.dp)))
                            }
                        }
                    }
                }
            }
        }
    }
    } // End Arabic/LTR layout direction provider
    if (showScreensaver) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showScreensaver = false; lastUserInteractionAt = System.currentTimeMillis() },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                Modifier.fillMaxSize().background(Color.Black)
                    .focusRequester(screensaverFocusRequester).focusable().onPreviewKeyEvent { event ->
                    if (event.key != androidx.compose.ui.input.key.Key.Unknown) {
                        showScreensaver = false
                        lastUserInteractionAt = System.currentTimeMillis()
                        true
                    } else false
                }.clickable { showScreensaver = false; lastUserInteractionAt = System.currentTimeMillis() }
            ) {
                AsyncImage(model = homeBackgrounds[screensaverBackgroundIndex.coerceIn(homeBackgrounds.indices)].url, contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                    listOf(Color(0xAA020611), Color(0x33020611), Color(0xCC020611))
                )))
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("ROKHOU CINEMA", color = Color(0xFFE9BE68), fontSize = 15.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                    Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(screensaverNow)),
                        color = Color.White, fontSize = 104.sp, fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp)
                    Text(SimpleDateFormat("EEEE  •  dd MMMM yyyy", Locale.getDefault()).format(Date(screensaverNow)),
                        color = Color.White.copy(alpha = .85f), fontSize = 17.sp)
                    Text("اضغط أي زر للعودة", color = Color(0xFFE9BE68), fontSize = 12.sp)
                }
            }
        }
    }
    if (showSectionDirectory) {
        val navigationGroups = listOf(
            "1 • TV & CINÉMA" to listOf("TV en direct", "Films", "Séries", "Documentaires"),
            "2 • SPORT" to listOf("Sport", "Alertes sportives"),
            "3 • EXPLORER & RECHERCHE" to listOf("Explorer", "Recherche", "AI CINEMA"),
            "4 • DIVERTISSEMENT" to listOf("Jeux & Divertissement", "Watch Party"),
            "5 • MON ESPACE" to listOf("Ma Bibliothèque", "Favoris", "Récemment vus"),
            "6 • FAMILLE & CULTURE" to listOf("Jeunesse", "Documentaires", "Ramadan", "Coran"),
            "7 • AUDIO" to listOf("Musique"),
            "8 • PARAMÈTRES & PROTECTION" to listOf("Paramètres")
        )
        AlertDialog(
            onDismissRequest = { showSectionDirectory = false },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("ROKHOU CINEMA", color = Color.White, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                    Text("NAVIGATION • CHOISISSEZ UNE RUBRIQUE", color = themeAccent(selectedTheme), fontSize = 9.sp, letterSpacing = 1.2.sp)
                }
            },
            text = {
                Column(
                    Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    navigationGroups.forEach { (groupTitle, names) ->
                        val visibleNames = names
                        if (visibleNames.isNotEmpty()) {
                            Column(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Brush.linearGradient(listOf(Color(0x88485B70), Color(0x66404B60), Color(0x55404B60))))
                                    .border(1.dp, themeAccent(selectedTheme).copy(alpha = .22f), RoundedCornerShape(14.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(groupTitle, color = themeAccent(selectedTheme), fontSize = 9.sp,
                                    fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                                // One destination per full-width row: keep icon and label separated.
                                visibleNames.forEach { name ->
                                    val icon = sections.firstOrNull { it.first == name }?.second ?: Icons.Default.Category
                                    TextButton(
                                        onClick = {
                                            showSectionDirectory = false
                                            navigateToSection(name)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                icon,
                                                contentDescription = null,
                                                tint = if (selected == name) themeAccent(selectedTheme) else Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Text(
                                                name,
                                                color = if (selected == name) themeAccent(selectedTheme) else Color.White,
                                                fontSize = 11.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSectionDirectory = false }) { Text("FERMER", color = themeAccent(selectedTheme)) }
            },
            containerColor = Color(0xFF090E18),
            titleContentColor = Color.White,
            textContentColor = Color.White
        )
    }
    if (kidsLimitReached) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("انتهى وقت المشاهدة اليوم") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("بلغ ملف الأطفال الحد اليومي المحدد. أدخل رمز الوالدين للمتابعة أو إيقاف وضع الأطفال.")
                    OutlinedTextField(
                        value = kidsLimitPin,
                        onValueChange = { kidsLimitPin = it; kidsLimitPinError = null },
                        label = { Text("رمز الوالدين") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    kidsLimitPinError?.let { Text(it, color = Pink) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val stored = parentalPinHash
                    if (!stored.isNullOrBlank() && PinSecurity.verify(kidsLimitPin, stored)) {
                        kidsModeEnabled = false
                        profilePrefs.edit().putBoolean("kids_mode:$activeProfile", false).apply()
                        kidsLimitReached = false
                        kidsLimitPin = ""
                    } else {
                        kidsLimitPinError = "رمز الوالدين غير صحيح."
                    }
                }) { Text("فتح بواسطة الوالدين") }
            },
            containerColor = Color(0xFF111A27)
        )
    }

    if (showExitConfirmation) AlertDialog(
        onDismissRequest = { showExitConfirmation = false },
        title = { Text("Quitter ROKHOU ?") },
        text = { Text("هل أنت متأكد أنك تريد الخروج من التطبيق؟") },
        confirmButton = {
            TextButton(onClick = { showExitConfirmation = false; activity?.finish() }) {
                Text("موافق", color = Color(0xFFE9BE68))
            }
        },
        dismissButton = {
            TextButton(onClick = { showExitConfirmation = false }) { Text("غير موافق") }
        }
    )
    pendingProtectedSection?.let { destination ->
        AlertDialog(
            onDismissRequest = { pendingProtectedSection = null },
            title = { Text("Contenu protégé") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Entrez le code PIN pour ouvrir $destination.")
                    OutlinedTextField(value = pinInput, onValueChange = { pinInput = it.filter(Char::isDigit).take(4); pinError = null },
                        label = { Text("Code PIN à 4 chiffres") }, singleLine = true)
                    pinError?.let { Text(it, color = Pink, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (parentalPinHash?.let { PinSecurity.verify(pinInput, it) } == true) {
                        val storedPin = parentalPinHash
                        if (storedPin != null && PinSecurity.needsUpgrade(storedPin)) {
                            val upgradedPin = PinSecurity.hash(pinInput)
                            parentalPinHash = upgradedPin
                            parentalPrefs.edit().putString("pin_hash", upgradedPin).apply()
                        }
                        openSection(destination)
                        pendingProtectedSection = null
                        pinInput = ""
                    } else pinError = "Code PIN incorrect."
                }) { Text("Déverrouiller") }
            },
            dismissButton = { TextButton(onClick = { pendingProtectedSection = null; pinInput = "" }) { Text("Annuler") } }
        )
    }
    pendingProfileSwitch?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingProfileSwitch = null; profileSwitchPin = "" },
            title = { Text("Accès parent requis") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Entrez le code PIN du parent pour revenir au profil principal.")
                    OutlinedTextField(
                        value = profileSwitchPin,
                        onValueChange = { profileSwitchPin = it.filter(Char::isDigit).take(4); profileSwitchError = null },
                        label = { Text("Code PIN parent") }, singleLine = true
                    )
                    profileSwitchError?.let { Text(it, color = Pink, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val stored = parentalPinHash
                    if (!stored.isNullOrBlank() && PinSecurity.verify(profileSwitchPin, stored)) {
                        if (PinSecurity.needsUpgrade(stored)) {
                            val upgraded = PinSecurity.hash(profileSwitchPin)
                            parentalPinHash = upgraded
                            parentalPrefs.edit().putString("pin_hash", upgraded).apply()
                        }
                        channelLibraryStore.saveFavorites(favoriteChannels)
                        channelLibraryStore.saveRecent(recentChannels)
                        activeProfile = target
                        profilePrefs.edit().putString("active_profile", target).apply()
                        selected = "Accueil"
                        sectionHistory = emptyList()
                        pendingProfileSwitch = null
                        profileSwitchPin = ""
                    } else profileSwitchError = "رمز PIN غير صحيح."
                }) { Text("تأكيد") }
            },
            dismissButton = { TextButton(onClick = { pendingProfileSwitch = null; profileSwitchPin = "" }) { Text("إلغاء") } }
        )
    }
    availableUpdate?.takeIf { !updatePromptDismissed }?.let { update ->
        AlertDialog(
            onDismissRequest = { updatePromptDismissed = true },
            title = { Text("تحديث جديد متوفر", color = Color(0xFFE9BE68), fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ROKHOU CINEMA ${update.versionName}", color = Color.White, fontWeight = FontWeight.Bold)
                    Text("كاينة نسخة أحدث من التطبيق. حدّث الآن باش تستفيد من آخر التحسينات.", color = Muted)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    updatePromptDismissed = true
                    runCatching {
                        appContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }) { Text("تحديث الآن", color = Color(0xFFE9BE68), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { updatePromptDismissed = true }) { Text("لاحقاً", color = Color.White) }
            },
            containerColor = Color(0xFF111A27),
            titleContentColor = Color.White,
            textContentColor = Color.White
        )
    }
    if (showPhonePairing) PhonePairingDialog(phonePairingUrl, onDismiss = {
        showPhonePairing = false
        remotePairingSession = null
        phonePairingUrl = null
    })
    if (showThemePicker) ThemeSelectionDialog(selectedTheme = selectedTheme, onSelect = { theme -> selectedTheme = theme; appContext.getSharedPreferences("alin8k_ui", android.content.Context.MODE_PRIVATE).edit().putString("theme", theme).putBoolean("theme_selected", true).apply(); showThemePicker = false })
    if (showAdd) SubscriptionDialog(null, onDismiss = { showAdd = false }) { item ->
        val updated = subscriptions + item.copy(id = (subscriptions.maxOfOrNull { it.id } ?: 0) + 1)
        if (subscriptionStore.save(updated)) {
            subscriptions = updated
            showAdd = false
            android.widget.Toast.makeText(appContext, "تم حفظ الاشتراك بنجاح.", android.widget.Toast.LENGTH_SHORT).show()
        } else {
            val reason = subscriptionStore.lastError?.let { " • " + it }.orEmpty()
            android.widget.Toast.makeText(appContext, "تعذر حفظ الاشتراك." + reason, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    editing?.let { current ->
        SubscriptionDialog(current, onDismiss = { editing = null }) { changed ->
            val updated = subscriptions.map { if (it.id == current.id) changed.copy(id = current.id) else it }
            if (subscriptionStore.save(updated)) {
                subscriptions = updated
                editing = null
                android.widget.Toast.makeText(appContext, "تم حفظ التعديلات بنجاح.", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                val reason = subscriptionStore.lastError?.let { " • " + it }.orEmpty()
                android.widget.Toast.makeText(appContext, "تعذر حفظ التعديلات." + reason, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
}

@Composable
fun PhonePairingDialog(url: String?, onDismiss: () -> Unit) {
    val qrBitmap = remember(url) {
        url?.let { runCatching {
            val matrix = QRCodeWriter().encode(it, BarcodeFormat.QR_CODE, 560, 560)
            Bitmap.createBitmap(560, 560, Bitmap.Config.ARGB_8888).also { bitmap ->
                for (x in 0 until 560) for (y in 0 until 560) {
                    bitmap.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                }
            }
        }.getOrNull() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إرسال اشتراك إلى التلفاز • ROKHOU CINEMA") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("1. امسح الرمز بالهاتف من أي شبكة إنترنت؛ لا يلزم نفس Wi-Fi.", color = Muted)
                Text("2. صوّر هذا الرمز بكاميرا الهاتف.", color = Color.White)
                if (qrBitmap != null) {
                    Image(bitmap = qrBitmap.asImageBitmap(), contentDescription = "QR لربط الهاتف بالتلفاز",
                        modifier = Modifier.size(230.dp))
                } else {
                    Text("تعذر إنشاء صورة QR. أغلق النافذة وأنشئ رمزاً جديداً.", color = Pink)
                }
                Text("3. افتح الصفحة وابعث بيانات اشتراكك؛ ستصل تلقائياً إلى التلفاز.", color = Muted)
                Text("لا تشارك رمز QR مع أشخاص آخرين.", color = Color(0xFFE7C66A), fontSize = 11.sp)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}

@Composable
fun HomePage(
    onSelect: (String) -> Unit, channels: List<TvChannel>, recentChannels: List<TvChannel>, loading: Boolean,
    onLoad: () -> Unit, onExitRequest: () -> Unit, onPlay: (TvChannel) -> Unit,
    theme: String, backgroundUrl: String
) {
    val context = LocalContext.current
    val compact = context.resources.configuration.screenWidthDp < 600
    val accent = themeAccent(theme)
    var digitalTime by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
    var wifiConnected by remember { mutableStateOf(false) }
    var activeTab by rememberSaveable { mutableStateOf("For You") }
    val live = rememberOffMain(channels, emptyList()) { channels.filter { it.mediaKind == "live" }.distinctBy { "${it.sourceId}:${it.url}" } }
    val movies = rememberOffMain(channels, emptyList()) { channels.filter { it.mediaKind == "movie" }.distinctBy { "${it.sourceId}:${it.url}" } }
    val episodes = rememberOffMain(channels, emptyList()) { channels.filter { it.mediaKind == "series_episode" } }
    val series = rememberOffMain(episodes, emptyList()) {
        episodes.groupBy { it.groupId ?: it.groupName ?: it.name.substringBefore(" • ") }.values.mapNotNull { it.firstOrNull() }
    }
    val sports = rememberOffMain(channels, emptyList()) {
        channels.filter { (it.name + " " + it.category + " " + it.groupName.orEmpty()).contains(
            Regex("sport|football|soccer|bein|ssc|espn|eurosport|رياضة|كرة", RegexOption.IGNORE_CASE)
        ) }.distinctBy { it.url }
    }
    LaunchedEffect(Unit) {
        while (true) {
            digitalTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            val manager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val capabilities = manager.activeNetwork?.let { manager.getNetworkCapabilities(it) }
            wifiConnected = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            delay(1000)
        }
    }
    // Full feature directory from the reference screen.
    // Each destination is a separate focusable row in a scrollable rail.
    val navigation = listOf(
        "Live TV" to "TV en direct",
        "Films" to "Films",
        "Series" to "Séries",
        "Sport" to "Sport",
        "Musique" to "Musique",
        "Documentaires" to "Documentaires",
        "Jeunesse" to "Jeunesse",
        "Ramadan" to "Ramadan",
        "Coran" to "Coran",
        "Explorer" to "Explorer",
        "ROKHOU WORLD" to "ROKHOU WORLD",
        "AI CINEMA" to "AI CINEMA",
        "Jeux & Divertissement" to "Jeux & Divertissement",
        "Ma Bibliothèque" to "Ma Bibliothèque",
        "Recherche" to "Recherche",
        "Alertes sportives" to "Alertes sportives",
        "Watch Party" to "Watch Party"
    )
    Box(Modifier.fillMaxSize().background(Color(0xFF050608))) {
        AsyncImage(model = backgroundUrl, contentDescription = null,
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xA6050608), Color(0x44050608), Color(0xE8050608)))
        ))
        Row(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.weight(1f).fillMaxHeight(),
                contentPadding = PaddingValues(
                    start = if (compact) 14.dp else 28.dp,
                    end = if (compact) 12.dp else 22.dp,
                    top = 14.dp, bottom = 34.dp
                ),
                verticalArrangement = Arrangement.spacedBy(if (compact) 18.dp else 25.dp)
            ) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = androidx.compose.ui.res.painterResource(id = R.drawable.ic_launcher_foreground),
                            contentDescription = "ROKHOU CINEMA",
                            modifier = Modifier.size(if (compact) 32.dp else 42.dp),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("ROKHOU CINEMA", color = Color.White,
                            fontSize = if (compact) 14.sp else 18.sp,
                            fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Spacer(Modifier.weight(1f))
                        Icon(if (wifiConnected) Icons.Default.Wifi else Icons.Default.WifiOff, null,
                            tint = if (wifiConnected) Color(0xFF70E2A5) else Color.White.copy(alpha = .65f),
                            modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(digitalTime, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                // Keep the cinematic hero area visually clean: the background remains unobstructed,
                // with branding confined to the top bar as requested.
                item {
                    Spacer(Modifier.fillMaxWidth().height(if (compact) 205.dp else 285.dp))
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("TRENDING NOW", color = Color.White, fontSize = if (compact) 13.sp else 17.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                        if (movies.isEmpty()) Text(if (loading) "Chargement des films…" else "Ajoutez un abonnement pour découvrir vos films.",
                            color = Color.White.copy(alpha = .72f), fontSize = 11.sp)
                        else HomePosterRail("FILMS À DÉCOUVRIR", movies, compact, onPlay, onOpen = { onSelect("Films") })
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("VOS PLATEFORMES", color = Color.White,
                            fontSize = if (compact) 12.sp else 15.sp, fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("Netflix", "Prime Video", "Disney+", "Max", "Apple TV",
                                "Paramount+", "Hulu", "Peacock", "Crunchyroll", "YouTube"), key = { it }) { platform ->
                                PlatformBrandCard(platform) { onSelect("Plateforme: $platform") }
                            }
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("APPS + VOS CHAÎNES", color = Color.White, fontSize = if (compact) 13.sp else 16.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp)
                        if (live.isEmpty()) Text("Vos services et chaînes apparaîtront ici après le chargement.",
                            color = Color.White.copy(alpha = .7f), fontSize = 11.sp)
                        else LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(live.take(18), key = { "home-live:${it.sourceId}:${it.url}" }) { channel ->
                                var homeLiveFocused by remember(channel.url) { mutableStateOf(false) }
                                Column(Modifier.width(if (compact) 78.dp else 104.dp).height(if (compact) 72.dp else 86.dp)
                                    .onFocusChanged { homeLiveFocused = it.isFocused }
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (homeLiveFocused) Color(0x663A91B8) else Color(0xCC101216))
                                    .border(if (homeLiveFocused) 2.dp else 1.dp,
                                        if (homeLiveFocused) Color(0xFF65D2FF) else Color.White.copy(alpha = .08f),
                                        RoundedCornerShape(10.dp))
                                    .clickable { onPlay(channel) }.focusable().padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    if (!channel.logo.isNullOrBlank()) AsyncImage(model = channel.logo, contentDescription = channel.name,
                                        modifier = Modifier.size(if (compact) 34.dp else 42.dp), contentScale = ContentScale.Fit)
                                    else Icon(Icons.Default.LiveTv, null, tint = accent, modifier = Modifier.size(32.dp))
                                    Text(channel.name, color = Color.White, fontSize = 9.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                item { HomePosterRail("NOUVEAUX FILMS", movies, compact, onPlay, onOpen = { onSelect("Films") }) }
                item { HomePosterRail("NOUVELLES SÉRIES", series, compact, onPlay, onOpen = { onSelect("Séries") }) }
                if (sports.isNotEmpty()) item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("SPORT EN DIRECT", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(sports.take(24), key = { "sport:${it.sourceId}:${it.url}" }) { channel ->
                                var homeSportFocused by remember(channel.url) { mutableStateOf(false) }
                                Row(Modifier.width(190.dp).onFocusChanged { homeSportFocused = it.isFocused }
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (homeSportFocused) Color(0x663A91B8) else Color(0xAA101216))
                                    .border(if (homeSportFocused) 2.dp else 1.dp,
                                        if (homeSportFocused) Color(0xFF65D2FF) else Color.White.copy(alpha = .08f),
                                        RoundedCornerShape(10.dp))
                                    .clickable { onPlay(channel) }.focusable().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (!channel.logo.isNullOrBlank()) AsyncImage(model = channel.logo, contentDescription = channel.name,
                                        modifier = Modifier.size(38.dp), contentScale = ContentScale.Fit)
                                    Text(channel.name, color = Color.White, fontSize = 11.sp, maxLines = 2)
                                }
                            }
                        }
                    }
                }
                if (recentChannels.isNotEmpty()) item {
                    HomePosterRail("REPRENDRE LA LECTURE", recentChannels, compact, onPlay, onOpen = { onSelect("Ma Bibliothèque") })
                }
            }
            Column(
                Modifier.width(if (compact) 92.dp else 148.dp).fillMaxHeight()
                    .background(Color(0x77050608)).padding(top = 58.dp, bottom = 12.dp, start = 5.dp, end = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    navigation.forEach { (label, destination) ->
                        var focused by remember(label) { mutableStateOf(false) }
                        Box(
                            Modifier.widthIn(max = if (compact) 86.dp else 132.dp)
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = if (compact) 34.dp else 38.dp)
                                .align(Alignment.CenterHorizontally)
                                .onFocusChanged { focused = it.isFocused }
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (focused) Color(0x332FC4FF) else Color.Transparent)
                                .border(if (focused) 1.dp else 0.dp,
                                    if (focused) Color(0xFF42C8FF) else Color.Transparent,
                                    RoundedCornerShape(10.dp))
                                .clickable { onSelect(destination) }.focusable()
                                .padding(horizontal = 4.dp, vertical = 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, color = if (focused) Color(0xFF55CCFF) else Color.White.copy(alpha = .9f),
                                fontSize = if (compact) 8.sp else 10.sp,
                                lineHeight = if (compact) 10.sp else 12.sp,
                                fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
                var settingsFocused by remember { mutableStateOf(false) }
                Box(
                    Modifier.padding(top = 5.dp)
                        .size(if (compact) 34.dp else 40.dp)
                        .onFocusChanged { settingsFocused = it.isFocused }
                        .clip(CircleShape)
                        .background(if (settingsFocused) Color(0x332FC4FF) else Color(0x44101218))
                        .border(1.dp, if (settingsFocused) Color(0xFF42C8FF) else Color.White.copy(alpha = .42f), CircleShape)
                        .clickable { onSelect("Paramètres") }
                        .focusable(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Settings, contentDescription = "Paramètres",
                        tint = if (settingsFocused) Color(0xFF55CCFF) else Color.White,
                        modifier = Modifier.size(if (compact) 17.dp else 20.dp))
                }
            }
        }
    }
}

@Composable
private fun HomePosterRail(
    title: String, items: List<TvChannel>, compact: Boolean, onPlay: (TvChannel) -> Unit, onOpen: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onOpen) { Text("TOUT VOIR", color = Color.White.copy(alpha = .75f), fontSize = 9.sp) }
        }
        if (items.isEmpty()) {
            Text("Le catalogue apparaîtra ici après le chargement de votre abonnement.", color = Color.White.copy(alpha = .65f), fontSize = 11.sp)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp)) {
                items(items.take(30), key = { "${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { item ->
                    var posterFocused by remember(item.url) { mutableStateOf(false) }
                    Column(Modifier.width(if (compact) 94.dp else 122.dp)
                        .onFocusChanged { posterFocused = it.isFocused }
                        .clip(RoundedCornerShape(10.dp))
                        .border(if (posterFocused) 2.dp else 1.dp,
                            if (posterFocused) Color(0xFF65D2FF) else Color.White.copy(alpha = .08f),
                            RoundedCornerShape(10.dp))
                        .clickable { onPlay(item) }.focusable().padding(3.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.fillMaxWidth().height(if (compact) 126.dp else 166.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF292044), Color(0xFF101827)))),
                            contentAlignment = Alignment.Center) {
                            if (!item.logo.isNullOrBlank()) {
                                AsyncImage(model = item.logo, contentDescription = item.name,
                                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            } else {
                                Icon(if (item.mediaKind == "series_episode") Icons.Default.Theaters else Icons.Default.Movie,
                                    contentDescription = null, tint = Color(0xFFE9BE68), modifier = Modifier.size(30.dp))
                            }
                        }
                        Text(item.groupName ?: item.name.substringBefore(" • "),
                            color = if (posterFocused) Color(0xFF65D2FF) else Color.White,
                            fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 2)
                    }
                }
            }
        }
    }
}

@Composable
fun PlatformBrandCard(name: String, onClick: () -> Unit) {
    val tint = platformAccent(name)
    val logoUrl = platformLogoUrl(name)
    var focused by remember(name) { mutableStateOf(false) }
    Column(Modifier.width(112.dp).height(66.dp)
        .onFocusChanged { focused = it.isFocused }
        .clip(RoundedCornerShape(8.dp))
        .background(if (focused) Color(0x443A91B8) else Color.Transparent)
        .border(if (focused) 2.dp else 0.dp,
            if (focused) Color(0xFF65D2FF) else Color.Transparent, RoundedCornerShape(8.dp))
        .clickable { onClick() }.focusable().padding(5.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        AsyncImage(model = logoUrl, contentDescription = "$name logo", modifier = Modifier.size(width = 92.dp, height = 37.dp), contentScale = ContentScale.Fit)
        Text(name, color = tint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

private fun platformTerms(platform: String): List<String> = when (platform) {
    "Netflix" -> listOf("netflix", "نتفلكس", "نتفليكس")
    "Prime Video" -> listOf("prime video", "prime", "amazon", "برايم")
    "Disney+" -> listOf("disney", "disney+", "ديزني")
    "Max" -> listOf("max", "hbo", "hbo max")
    "Apple TV" -> listOf("apple tv", "appletv", "apple original", "ابل tv", "آبل")
    "Paramount+" -> listOf("paramount", "paramount+", "باراماونت")
    "Hulu" -> listOf("hulu", "هولو")
    "Peacock" -> listOf("peacock", "بيكوك")
    "Crunchyroll" -> listOf("crunchyroll", "كرانشيرول", "كرانشي رول")
    "YouTube" -> listOf("youtube", "يوتيوب")
    else -> emptyList()
}

@Composable
fun PlatformPage(platform: String, channels: List<TvChannel>, loading: Boolean, error: String?,
    onLoad: () -> Unit, onPlay: (TvChannel) -> Unit) {
    var query by rememberSaveable(platform) { mutableStateOf("") }
    val terms = remember(platform) { platformTerms(platform) }
    val matching = rememberOffMain(listOf(channels, platform), emptyList()) {
        channels.filter { ch ->
            val value = (ch.name + " " + ch.category).lowercase(Locale.ROOT)
            terms.any { value.contains(it.lowercase(Locale.ROOT)) }
        }
    }
    val visible = rememberOffMain(listOf(matching, query), emptyList()) {
        if (query.isBlank()) matching else matching.filter { it.name.contains(query, true) || it.category.contains(query, true) }
    }
    val accent = platformAccent(platform)
    val logoUrl = platformLogoUrl(platform)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(56.dp),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(model = logoUrl, contentDescription = "$platform logo",
                    modifier = Modifier.size(48.dp), contentScale = ContentScale.Fit)
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ROKHOU • STREAMING COLLECTION", color = accent, fontSize = 9.sp,
                    letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                Text(platform, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                Text("${matching.size} programmes identifiés dans votre catalogue", color = Muted, fontSize = 10.sp)
            }
            TextButton(onClick = onLoad, enabled = !loading) {
                if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Refresh, contentDescription = null, tint = accent)
                Text("Actualiser", color = accent)
            }
        }
        OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, label = { Text("Rechercher dans $platform") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) })
        error?.let { Text(it, color = Pink, fontSize = 12.sp) }
        when {
            channels.isEmpty() && !loading -> Text("Ajoutez un abonnement puis actualisez le catalogue.", color = Muted)
            matching.isEmpty() -> Text("Aucun contenu de cette plateforme n’a été identifié dans les noms ou catégories du fournisseur.",
                color = Muted, fontSize = 12.sp)
            visible.isEmpty() -> Text("Aucun résultat correspondant.", color = Muted)
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                items(visible, key = { "${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { channel ->
                    Row(Modifier.fillMaxWidth().clickable { onPlay(channel) }.focusable().padding(vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (!channel.logo.isNullOrBlank()) AsyncImage(model = channel.logo, contentDescription = channel.name,
                            modifier = Modifier.size(width = 92.dp, height = 62.dp), contentScale = ContentScale.Fit)
                        else Icon(Icons.Default.PlayCircle, contentDescription = null, tint = accent, modifier = Modifier.size(35.dp))
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(channel.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(channel.category, color = Muted, fontSize = 10.sp)
                        }
                        Icon(Icons.Default.PlayArrow, contentDescription = "Lire", tint = accent)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = .20f)))
                }
            }
        }
    }
}

private fun sectionAccent(section: String): Color = when (section) {
    "TV en direct" -> Color(0xFF55D9F2)
    "Films" -> Color(0xFFFFC66D)
    "Séries" -> Color(0xFFC7A2FF)
    "Sport" -> Color(0xFF63C9E8)
    "AI CINEMA" -> Color(0xFFE9BE68)
    "Ma Bibliothèque" -> Color(0xFFB8C6FF)
    "Jeux & Divertissement" -> Color(0xFF7ED9C3)
    "Musique" -> Color(0xFF7ED9C3)
    "Documentaires" -> Color(0xFFB8C6FF)
    "Jeunesse" -> Color(0xFFFF91C8)
    "Paramètres" -> Color(0xFF9DBBFF)
    "Favoris" -> Color(0xFFFF7E9D)
    "Récemment vus" -> Color(0xFFE9BE68)
    "Coran", "قارئ القرآن الكريم", "المصحف الشريف", "مواقيت الصلاة", "الأذكار" -> Color(0xFFE9BE68)
    "Explorer" -> Color(0xFFB5C7FF)
    "Ramadan" -> Color(0xFFE7C66A)
    else -> if (section.startsWith("Plateforme:")) platformAccent(section.removePrefix("Plateforme:").trim()) else Color(0xFFE7C66A)
}

private fun platformAccent(platform: String): Color = when (platform) {
    "Netflix" -> Color(0xFFE50914)
    "Prime Video" -> Color(0xFF00A8E0)
    "Disney+" -> Color(0xFF78A7FF)
    "Max" -> Color(0xFF6C3BFF)
    "Apple TV" -> Color(0xFFE8EDF5)
    "Paramount+" -> Color(0xFF1F6FFF)
    "Hulu" -> Color(0xFF1CE783)
    "Peacock" -> Color(0xFFFFC72C)
    "Crunchyroll" -> Color(0xFFF47521)
    "YouTube" -> Color(0xFFFF3333)
    else -> Color(0xFFE7BE68)
}

private fun platformLogoUrl(platform: String): String = when (platform) {
    "Netflix" -> "https://cdn.simpleicons.org/netflix/E50914"
    "Prime Video" -> "https://cdn.simpleicons.org/primevideo/00A8E0"
    "Disney+" -> "https://cdn.simpleicons.org/disneyplus/78A7FF"
    "Max" -> "https://cdn.simpleicons.org/max/FFFFFF"
    "Apple TV" -> "https://cdn.simpleicons.org/appletv/FFFFFF"
    "Paramount+" -> "https://cdn.simpleicons.org/paramountplus/1F6FFF"
    "Hulu" -> "https://cdn.simpleicons.org/hulu/1CE783"
    "Peacock" -> "https://cdn.simpleicons.org/peacock/FFFFFF"
    "Crunchyroll" -> "https://cdn.simpleicons.org/crunchyroll/F47521"
    "YouTube" -> "https://cdn.simpleicons.org/youtube/FF3333"
    else -> ""
}

private fun sectionEyebrow(section: String): String = when (section) {
    "TV en direct" -> "LIVE BROADCAST • TV"
    "Films" -> "CINEMA • MOVIE LIBRARY"
    "Séries" -> "SERIES • EPISODES"
    "Sport" -> "SPORT • LIVE ACTION"
    "Musique" -> "MUSIC • RADIO & AUDIO"
    "Documentaires" -> "DOCUMENTAIRES • CULTURE & SAVOIR"
    "Jeunesse" -> "KIDS • FAMILY CHANNELS"
    "Ramadan" -> "RAMADAN • SPIRITUAL PROGRAMMES"
    "Paramètres" -> "CONTROL CENTER • SETTINGS"
    "Favoris" -> "YOUR PERSONAL COLLECTION"
    "Récemment vus" -> "CONTINUE WATCHING"
    "Coran" -> "QURAN • SPIRITUAL"
    "Explorer" -> "DISCOVER • ALL YOUR UNIVERSES"
    else -> if (section.startsWith("Plateforme:")) "STREAMING • COLLECTION" else section
}
private fun sectionTagline(section: String): String = when (section) {
    "TV en direct" -> "EN DIRECT • VOS CHAÎNES"
    "Films" -> "LE GRAND ÉCRAN CHEZ VOUS"
    "Séries" -> "VOS HISTOIRES, À VOTRE RYTHME"
    "Sport" -> "VIVEZ CHAQUE MOMENT"
    "AI CINEMA" -> "DÉCOUVERTE INTELLIGENTE"
    "Ma Bibliothèque" -> "VOTRE ESPACE PERSONNEL"
    "Jeux & Divertissement" -> "JOUEZ ET DÉFIEZ VOS PROCHES"
    "Musique" -> "ÉCOUTEZ VOTRE UNIVERS"
    "Documentaires" -> "EXPLOREZ LE MONDE EN IMAGES"
    "Jeunesse" -> "UN MONDE DE DÉCOUVERTES"
    "Ramadan" -> "UN MOMENT DE PAIX ET DE PARTAGE"
    "Paramètres" -> "PERSONNALISEZ VOTRE EXPÉRIENCE"
    "Favoris" -> "VOS CONTENUS PRÉFÉRÉS"
    "Récemment vus" -> "REPRENEZ LÀ OÙ VOUS EN ÉTIEZ"
    "Coran" -> "LECTURE • RÉCITATION • SPIRITUALITÉ"
    "Explorer" -> "VOTRE CONTENU, VOTRE UNIVERS"
    else -> if (section.startsWith("Plateforme:")) "VOS PROGRAMMES À LA UNE" else "DÉCOUVREZ VOTRE UNIVERS"
}

@Composable
private fun SectionBackdrop(section: String, backgroundUrl: String) {
    val image = backgroundUrl
    val accent = sectionAccent(section)
    Box(Modifier.fillMaxSize()) {
        Crossfade(targetState = image, animationSpec = tween(900), label = "section-background") { imageUrl ->
            AsyncImage(model = imageUrl, contentDescription = "Arrière-plan cinématographique $section",
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0x88050914), Color(0x22050914), Color(0x99050914)))
        ))
        Box(Modifier.fillMaxSize().background(
            Brush.horizontalGradient(listOf(accent.copy(alpha = .12f), Color.Transparent, Color(0x33050914)))
        ))
        if (section == "Ramadan" || section == "Coran" ||
            section in setOf("قارئ القرآن الكريم", "المصحف الشريف", "مواقيت الصلاة", "الأذكار")) {
            Box(Modifier.fillMaxSize().padding(12.dp).border(
                1.dp, Color(0x66D9B86C), RoundedCornerShape(22.dp)
            ))
            Column(Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("۞   ❈   ۞   ❈   ۞", color = Color(0x88E7C66A),
                    fontSize = 18.sp, letterSpacing = 5.sp)
            }
        }
    }
}

private fun categoryIcon(name: String) = when (name) {
    "TV en direct" -> Icons.Default.LiveTv
    "Films" -> Icons.Default.Movie
    "Séries" -> Icons.Default.Theaters
    "Sport" -> Icons.Default.SportsSoccer
    "Musique" -> Icons.Default.Headphones
    "Documentaires" -> Icons.Default.Article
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
    val destinations = listOf(
        Triple("TV en direct", "CHAÎNES • DIRECT ET BOUQUETS", Icons.Default.LiveTv),
        Triple("Films", "CINÉMA • AFFICHES ET COLLECTIONS", Icons.Default.Movie),
        Triple("Séries", "SÉRIES • SAISONS ET ÉPISODES", Icons.Default.Theaters),
        Triple("Sport", "SPORT • CHAÎNES ET RENCONTRES", Icons.Default.SportsSoccer),
        Triple("Musique", "RADIO • MUSIQUE ET AUDIO", Icons.Default.Headphones),
        Triple("Documentaires", "DOCUMENTAIRES • CULTURE ET SAVOIR", Icons.Default.Article),
        Triple("AI CINEMA", "DÉCOUVERTE • RECHERCHE ET SUGGESTIONS", Icons.Default.AutoAwesome),
        Triple("Ma Bibliothèque", "FAVORIS • HISTORIQUE PERSONNEL", Icons.Default.VideoLibrary),
        Triple("Jeux & Divertissement", "QUIZ • JEUX POUR LA TÉLÉCOMMANDE", Icons.Default.SportsEsports),
        Triple("Jeunesse", "JEUNESSE • DESSINS ANIMÉS", Icons.Default.ChildCare),
        Triple("Ramadan", "RAMADAN • PROGRAMMES SPÉCIAUX", Icons.Default.Mosque),
        Triple("Coran", "CORAN • LECTURE ET RÉCITATION", Icons.Default.MenuBook)
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text("ROKHOU / EXPLORER", color = sectionAccent("Explorer"), fontSize = 10.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Spacer(Modifier.height(8.dp))
        Text("Choisissez votre univers", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Black)
        Text("Chaque rubrique possède son propre univers visuel et sa navigation.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(18.dp))
        destinations.forEachIndexed { index, destination ->
            val (name, subtitle, icon) = destination
            Row(Modifier.fillMaxWidth().clickable { onSelect(name) }.focusable().padding(vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text((index + 1).toString().padStart(2, '0'), color = sectionAccent(name),
                    fontSize = 17.sp, fontWeight = FontWeight.Light, modifier = Modifier.width(42.dp))
                Icon(icon, contentDescription = null, tint = sectionAccent(name), modifier = Modifier.size(25.dp))
                Spacer(Modifier.width(15.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(name, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(subtitle, color = Muted, fontSize = 9.sp, letterSpacing = 1.1.sp)
                }
                Icon(Icons.Default.ArrowForward, contentDescription = "Ouvrir $name",
                    tint = sectionAccent(name), modifier = Modifier.size(19.dp))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .12f)))
        }
    }
}

internal fun savePlaybackPayload(context: android.content.Context, payload: JSONObject): String? {
    return runCatching {
        val id = java.util.UUID.randomUUID().toString()
        val file = java.io.File(context.cacheDir, "playback_payload_$id.json")
        file.writeText(payload.toString(), Charsets.UTF_8)
        id
    }.getOrNull()
}

@androidx.media3.common.util.UnstableApi
private fun playQuadChannels(context: android.content.Context, channels: List<TvChannel>) {
    val selected = channels.distinctBy { "${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }.take(4)
    if (selected.size != 4) return
    runCatching {
        PlaybackActivity.stopExistingPlayback()
        val payload = JSONObject()
            .put("quad_urls", org.json.JSONArray(selected.map { it.url }))
            .put("quad_titles", org.json.JSONArray(selected.map { it.name }))
        val payloadId = savePlaybackPayload(context, payload)
            ?: error("تعذر تجهيز الشاشات المتعددة.")
        context.startActivity(Intent(context, PlaybackActivity::class.java).apply {
            putExtra("playback_payload_id", payloadId)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }.onFailure { failure ->
        android.widget.Toast.makeText(
            context,
            failure.message?.takeIf { it.isNotBlank() } ?: "تعذر فتح مشغل الشاشات المتعددة.",
            android.widget.Toast.LENGTH_LONG
        ).show()
    }
}

// Keep large channel queues in the app cache; Android Intents carry only a short token.
@androidx.media3.common.util.UnstableApi
fun playChannel(context: android.content.Context, channel: TvChannel, playlist: List<TvChannel> = listOf(channel), profileName: String = "Principal") {
    runCatching {
        PlaybackActivity.stopExistingPlayback()
        val queue = playlist.ifEmpty { listOf(channel) }
        val startIndex = queue.indexOfFirst { it.url == channel.url }.coerceAtLeast(0)
        val payload = JSONObject()
            .put("stream_url", channel.url)
            .put("stream_title", channel.name)
            .put("media_kind", channel.mediaKind)
            .put("request_headers", JSONObject(channel.requestHeaders))
            .put("queue_urls", org.json.JSONArray(queue.map { it.url }))
            .put("queue_titles", org.json.JSONArray(queue.map { it.name }))
            .put("queue_headers", org.json.JSONArray().apply {
                queue.forEach { item -> put(JSONObject(item.requestHeaders)) }
            })
            .put("queue_index", startIndex)
        val payloadId = savePlaybackPayload(context, payload)
            ?: error("تعذر تجهيز القناة للتشغيل.")
        context.startActivity(Intent(context, PlaybackActivity::class.java).apply {
            putExtra("playback_payload_id", payloadId)
            putExtra("active_profile", profileName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }.onFailure { failure ->
        android.widget.Toast.makeText(
            context,
            failure.message?.takeIf { it.isNotBlank() } ?: "تعذر فتح مشغل القناة. تحقق من تثبيت مكوّن التشغيل.",
            android.widget.Toast.LENGTH_LONG
        ).show()
    }
}

@androidx.media3.common.util.UnstableApi
@Composable
fun ChannelLibraryPage(title: String, channels: List<TvChannel>,
    icon: androidx.compose.ui.graphics.vector.ImageVector, onPlay: (TvChannel) -> Unit,
    onRemove: (TvChannel) -> Unit, onBrowse: () -> Unit, activeProfile: String = "Principal") {
    var quadSelection by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    var query by rememberSaveable(title) { mutableStateOf("") }
    var progressRefreshTick by remember(title) { mutableIntStateOf(0) }
    LaunchedEffect(title) {
        if (title == "Récemment vus") {
            while (true) {
                delay(5_000)
                progressRefreshTick++
            }
        }
    }
    val accent = if (title == "Favoris") Color(0xFFFF7E9D) else Color(0xFF80D8D0)
    val context = LocalContext.current
    val visible = rememberOffMain(listOf(channels, query), emptyList()) {
        if (query.isBlank()) channels else channels.filter { it.name.contains(query, true) || it.category.contains(query, true) }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (title == "Favoris") "VOTRE COLLECTION PERSONNELLE" else "REPRENDRE LA LECTURE",
                    color = accent, fontSize = 9.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold)
                Text(if (title == "Favoris") "Mes favoris" else "Récemment regardés",
                    color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                Text("${channels.size} éléments enregistrés", color = Muted, fontSize = 11.sp)
            }
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
            if (quadSelection.size == 4) TextButton(onClick = { playQuadChannels(context, quadSelection) }) {
                Icon(Icons.Default.GridView, contentDescription = null, tint = accent); Text("Quad View", color = accent)
            }
        }
        if (channels.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 35.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(48.dp))
                Text(if (title == "Favoris") "Votre collection est encore vide." else "Aucun contenu regardé récemment.",
                    color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Ajoutez des chaînes ou lancez un programme pour le retrouver ici.", color = Muted, fontSize = 11.sp)
                TextButton(onClick = onBrowse) { Text("Explorer le contenu", color = accent) }
            }
        } else {
            OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, label = { Text("Rechercher dans $title") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) })
            if (visible.isEmpty()) Text("Aucun résultat correspondant.", color = Muted)
            else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                items(visible, key = { "${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { channel ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!channel.logo.isNullOrBlank()) AsyncImage(model = channel.logo, contentDescription = channel.name,
                            modifier = Modifier.size(width = 82.dp, height = 58.dp), contentScale = ContentScale.Crop)
                        else Icon(when (channel.mediaKind) {
                            "movie" -> Icons.Default.Movie
                            "series_episode" -> Icons.Default.Theaters
                            else -> Icons.Default.LiveTv
                        }, contentDescription = null, tint = accent, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.width(13.dp))
                        val savedProgress = remember(channel.url, activeProfile, title, progressRefreshTick) {
                            if (title == "Récemment vus" && channel.mediaKind != "live" && channel.mediaKind != "tv") {
                                VODProgressStore.get(context, VODProgressStore.key(channel.url, activeProfile))
                            } else VODProgress("", 0L, 0L)
                        }
                        val progressFraction = if (savedProgress.durationMs > 0L && savedProgress.positionMs > 0L &&
                            savedProgress.positionMs < savedProgress.durationMs - 30_000L) {
                            (savedProgress.positionMs.toFloat() / savedProgress.durationMs.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(channel.groupName ?: channel.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2)
                            Text(channel.category, color = Muted, fontSize = 10.sp, maxLines = 1)
                            if (progressFraction > 0f) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.weight(1f).height(3.dp).background(Panel, RoundedCornerShape(3.dp))) {
                                        Box(Modifier.fillMaxWidth(progressFraction).fillMaxHeight()
                                            .background(accent, RoundedCornerShape(3.dp)))
                                    }
                                    Text("${(progressFraction * 100).toInt()}%", color = accent, fontSize = 9.sp)
                                }
                                Text("Continuer la lecture", color = accent, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        val chosen = quadSelection.any { it.url == channel.url }
                        IconButton(onClick = {
                            quadSelection = if (chosen) quadSelection.filterNot { it.url == channel.url }
                                else if (quadSelection.size < 4) quadSelection + channel else quadSelection.drop(1) + channel
                        }) { Icon(if (chosen) Icons.Default.CheckCircle else Icons.Default.AddBox,
                            contentDescription = "Sélection Quad View", tint = if (chosen) accent else Muted) }
                        IconButton(onClick = { onPlay(channel) }) { Icon(Icons.Default.PlayCircle, contentDescription = "Lire", tint = accent) }
                        IconButton(onClick = { onRemove(channel) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Retirer", tint = Pink) }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = .18f)))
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
            Row(Modifier.fillMaxWidth().padding(vertical = 13.dp),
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
        true -> Color(0xFFE9BE68)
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
fun ThemeSelectionDialog(selectedTheme: String, onSelect: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Bienvenue dans ROKHOU", fontSize = 22.sp, fontWeight = FontWeight.Black)
                Text("Choisissez le design de votre application", color = Muted, fontSize = 12.sp)
            }
        },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                themeNames.forEach { theme ->
                    val accent = themeAccent(theme)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
                        .background(Brush.horizontalGradient(listOf(themeSurface(theme), themeBackground(theme)[1], themeBackground(theme)[3])))
                        .border(1.dp, accent.copy(.55f), RoundedCornerShape(15.dp))
                        .clickable { onSelect(theme) }.padding(13.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(theme, color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
                            Text(when(theme) {
                                "GOLDEN CINEMA" -> "Cinéma de luxe • Or et noir"
                                "OCEAN BLUE" -> "Futuriste • Bleu et cyan"
                                "ROYAL PURPLE" -> "Élégant • Violet profond"
                                "EMERALD" -> "Nature premium • Vert émeraude"
                                "RUBY RED" -> "Cinéma intense • Rouge rubis"
                                else -> "Minimaliste • Platine et graphite"
                            }, color = Muted, fontSize = 10.sp)
                        }
                        Box(Modifier.size(34.dp).background(accent, RoundedCornerShape(11.dp)))
                        Spacer(Modifier.width(9.dp))
                        Icon(Icons.Default.ArrowForwardIos, contentDescription = "Choisir", tint = accent, modifier = Modifier.size(14.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {}
    )
}

@Composable
private fun SettingsSectionHeader(title: String, subtitle: String, expanded: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = Muted, fontSize = 11.sp)
            }
            Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Réduire" else "Développer", tint = Color(0xFFE9BE68))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x44E9BE68)))
    }
}

@Composable
fun SettingsPage(subscriptions: List<Subscription>, selectedTheme: String, backgroundIndex: Int,
    onBackgroundChange: (Int) -> Unit, backgroundAutoRotate: Boolean, onBackgroundAutoRotateChange: (Boolean) -> Unit,
    backgroundRotationSeconds: Int, onBackgroundRotationSecondsChange: (Int) -> Unit, defaultSubscriptionId: Int,
    profiles: List<String>, activeProfile: String, onSwitchProfile: (String) -> Unit,
    profileLockedSections: Set<String>, onToggleProfileProtection: (String, Boolean) -> Unit,
    kidsModeEnabled: Boolean,
    kidsDailyLimitMinutes: Int,
    onKidsDailyLimitChange: (Int) -> Unit,
    onVerifyPin: (String) -> Boolean,
    onAddProfile: (String) -> Unit, onSetDefault: (Subscription) -> Unit, onThemeChange: (String) -> Unit,
    onAdd: () -> Unit, onAddFromPhone: () -> Unit, onEdit: (Subscription) -> Unit,
    onDelete: (Subscription) -> Unit, onCheck: (Subscription) -> Unit,
    pinConfigured: Boolean, lockedSections: Set<String>, onSetPin: (String) -> Unit,
    onToggleProtection: (String, Boolean) -> Unit,
    screensaverEnabled: Boolean, screensaverTimeoutMinutes: Int,
    onScreensaverEnabledChange: (Boolean) -> Unit, onScreensaverTimeoutChange: (Int) -> Unit,
    notificationsEnabled: Boolean, onNotificationsEnabledChange: (Boolean) -> Unit,
    selectedLanguage: String, onLanguageChange: (String) -> Unit,
    backupData: RokhouBackupData, onRestoreBackup: (RokhouBackupData) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val profileAppearancePrefs = remember(context) {
        context.getSharedPreferences("rokhou_profile_appearance", android.content.Context.MODE_PRIVATE)
    }
    val profileAvatars = listOf("🎬", "👨", "👩", "🧒", "👧", "🦸", "🐯", "🐼")
    val profileColors = listOf(0xFFE9BE68.toInt(), 0xFF35C8F2.toInt(), 0xFFC19AFF.toInt(),
        0xFF55D6A0.toInt(), 0xFFFF7185.toInt(), 0xFFD7E0EA.toInt())
    var profileAvatar by remember(activeProfile) {
        mutableStateOf(profileAppearancePrefs.getString("avatar:$activeProfile", "🎬") ?: "🎬")
    }
    var profileColor by remember(activeProfile) {
        mutableIntStateOf(profileAppearancePrefs.getInt("color:$activeProfile", profileColors.first()))
    }
    val diagnosticScope = rememberCoroutineScope()
    val backupScope = rememberCoroutineScope()
    var backupDialogOpen by remember { mutableStateOf(false) }
    var backupMode by remember { mutableStateOf("export") }
    var backupPassword by rememberSaveable { mutableStateOf("") }
    var backupError by remember { mutableStateOf<String?>(null) }
    var backupBusy by remember { mutableStateOf(false) }
    val notificationSettingsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        android.widget.Toast.makeText(context,
            if (granted) "تم السماح بالإشعارات." else "لم يتم السماح بالإشعارات.",
            android.widget.Toast.LENGTH_SHORT).show()
    }
    val createBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) backupScope.launch {
            backupBusy = true
            try {
                BackupRestoreRepository.export(context, uri, backupPassword, backupData)
                android.widget.Toast.makeText(context, "تم إنشاء نسخة احتياطية مشفّرة.", android.widget.Toast.LENGTH_LONG).show()
            } catch (failure: Exception) {
                android.widget.Toast.makeText(context, failure.message ?: "تعذر إنشاء النسخة الاحتياطية.", android.widget.Toast.LENGTH_LONG).show()
            } finally { backupBusy = false; backupPassword = "" }
        }
    }
    val openBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) backupScope.launch {
            backupBusy = true
            try {
                val restored = BackupRestoreRepository.restore(context, uri, backupPassword)
                onRestoreBackup(restored)
                android.widget.Toast.makeText(context, "تم استرجاع البيانات والإعدادات لهذا الملف الشخصي.", android.widget.Toast.LENGTH_LONG).show()
            } catch (failure: Exception) {
                android.widget.Toast.makeText(context, failure.message ?: "تعذر استرجاع النسخة الاحتياطية.", android.widget.Toast.LENGTH_LONG).show()
            } finally { backupBusy = false; backupPassword = "" }
        }
    }
    var diagnosticsRunning by remember { mutableStateOf(false) }
    var diagnosticReport by remember { mutableStateOf("لم يتم تشغيل الفحص بعد.") }
    var pinDialogOpen by remember { mutableStateOf(false) }
    var pinDraft by rememberSaveable { mutableStateOf("") }
    var pinConfirm by rememberSaveable { mutableStateOf("") }
    var pinCurrent by rememberSaveable { mutableStateOf("") }
    var pinSetupError by remember { mutableStateOf<String?>(null) }
    var profileDialogOpen by remember { mutableStateOf(false) }
    var profileDraft by rememberSaveable { mutableStateOf("") }
    var profilePinTarget by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var profilePinInput by rememberSaveable { mutableStateOf("") }
    var profilePinError by remember { mutableStateOf<String?>(null) }
    val installedVersion = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "غير معروف" }
            .getOrDefault("غير معروف")
    }
    val settingsScrollState = rememberScrollState()
    val settingsScope = rememberCoroutineScope()
    val settingsTitles = mapOf(
        "language" to "Langue", "profiles" to "Profils", "security" to "Contrôle parental",
        "themes" to "Thèmes & fonds", "playback" to "Lecteur vidéo", "weather" to "Heure & affichage",
        "screensaver" to "Écran de veille", "subscriptions" to "Abonnements", "network" to "Réseau",
        "backup" to "Sauvegarde", "notifications" to "Notifications", "remote" to "Télécommande",
        "system" to "À propos"
    )
    val settingsBackdrop = when (expanded) {
        "language" -> listOf(Color(0xFF30485E), Color(0xFF3B536A), Color(0xFF1B2D40))
        "profiles" -> listOf(Color(0xFF46516A), Color(0xFF514766), Color(0xFF202B40))
        "security" -> listOf(Color(0xFF58404C), Color(0xFF614653), Color(0xFF252B3B))
        "themes" -> listOf(Color(0xFF46516A), Color(0xFF38536B), Color(0xFF1C3044))
        "playback" -> listOf(Color(0xFF31565A), Color(0xFF3B6870), Color(0xFF1A3541))
        "weather" -> listOf(Color(0xFF3B526B), Color(0xFF47617C), Color(0xFF1B3045))
        "screensaver" -> listOf(Color(0xFF51436C), Color(0xFF5B4B7A), Color(0xFF252D45))
        "subscriptions" -> listOf(Color(0xFF3B6258), Color(0xFF456E63), Color(0xFF1D3D3C))
        "network" -> listOf(Color(0xFF3C5A6B), Color(0xFF486A7D), Color(0xFF1C3548))
        "backup" -> listOf(Color(0xFF65573B), Color(0xFF756343), Color(0xFF302B24))
        "notifications" -> listOf(Color(0xFF61465B), Color(0xFF704F68), Color(0xFF30263A))
        "remote" -> listOf(Color(0xFF465B76), Color(0xFF536B87), Color(0xFF202F46))
        "system" -> listOf(Color(0xFF4A5662), Color(0xFF5A6875), Color(0xFF252F3D))
        else -> listOf(Color(0xFF243447), Color(0xFF34465A), Color(0xFF172435))
    }
    Column(Modifier.fillMaxSize()
        .background(Brush.linearGradient(settingsBackdrop))
        .verticalScroll(settingsScrollState), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (expanded.isEmpty()) {
            Text("VOTRE ESPACE", color = Color(0xFFE9BE68), fontSize = 10.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text("Paramètres", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
            Text("Choisissez une rubrique pour gérer votre application.", color = Muted, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
                .background(Color(0x55303F55))
                .border(1.dp, Color(0x44E9BE68), RoundedCornerShape(13.dp))
                .padding(horizontal = 13.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("PROFIL ACTIF", color = Color(0xFFE9BE68), fontSize = 9.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text(activeProfile, color = Color.White, fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                Box(Modifier.width(1.dp).height(30.dp).background(Color(0x55E9BE68)))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("ABONNEMENTS", color = Color(0xFFE9BE68), fontSize = 9.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("${subscriptions.size}", color = Color.White, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold)
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(onClick = { expanded = ""; settingsScope.launch { settingsScrollState.animateScrollTo(0) } }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Retour")
                    Spacer(Modifier.width(5.dp))
                    Text("Retour")
                }
                Text(settingsTitles[expanded] ?: "Paramètres", color = Color.White,
                    fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x55E9BE68)))
        }

        val settingsGroups = listOf(
            "LANGUE & RÉGION" to listOf(Triple("language", "LANGUE", "Français • العربية • English")),
            "PROFILS & PROTECTION" to listOf(
                Triple("profiles", "PROFILS", "Utilisateurs"),
                Triple("security", "SÉCURITÉ", "Code PIN")
            ),
            "PERSONNALISATION & LECTURE" to listOf(
                Triple("themes", "THÈMES & FONDS", "Arrière-plans"),
                Triple("playback", "LECTEUR", "Vidéo & audio"),
                Triple("weather", "HEURE", "Affichage"),
                Triple("screensaver", "ÉCRAN DE VEILLE", "Économiseur d’écran")
            ),
            "CONNEXIONS & ABONNEMENTS" to listOf(
                Triple("subscriptions", "ABONNEMENTS", "Sources IPTV"),
                Triple("network", "RÉSEAU", "Diagnostic")
            ),
            "OUTILS & SYSTÈME" to listOf(
                Triple("backup", "SAUVEGARDE", "Exporter & restaurer"),
                Triple("notifications", "NOTIFICATIONS", "Préférences"),
                Triple("remote", "TÉLÉCOMMANDE", "Raccourcis"),
                Triple("system", "À PROPOS", "Informations de l’application")
            )
        )
        if (expanded.isEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                settingsGroups.forEach { (groupTitle, settingsTiles) ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(groupTitle, color = Color(0xFFE9BE68), fontSize = 11.sp,
                            fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                        settingsTiles.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                pair.forEach { (key, title, subtitle) ->
                                    val tileIcon = when (key) {
                                        "language" -> Icons.Default.Language
                                        "profiles" -> Icons.Default.People
                                        "themes" -> Icons.Default.Palette
                                        "playback" -> Icons.Default.PlayCircle
                                        "weather" -> Icons.Default.AccessTime
                                        "network" -> Icons.Default.NetworkCheck
                                        "security" -> Icons.Default.Security
                                        "subscriptions" -> Icons.Default.PlaylistPlay
                                        "screensaver" -> Icons.Default.AutoAwesome
                                        "backup" -> Icons.Default.Backup
                                        "notifications" -> Icons.Default.NotificationsActive
                                        "remote" -> Icons.Default.Keyboard
                                        else -> Icons.Default.Info
                                    }
                                    var tileFocused by remember(key) { mutableStateOf(false) }
                                    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                        .onFocusChanged { tileFocused = it.isFocused }.focusable()
                                        .background(if (tileFocused) Brush.linearGradient(listOf(Color(0xFF17618A), Color(0xFF153D5A))) else Brush.linearGradient(listOf(Color(0x99576A80), Color(0x77414F63), Color(0x66505A70))))
                                        .border(if (tileFocused) 2.dp else 1.dp, if (tileFocused) Color(0xFF65D2FF) else Color(0x66E9BE68), RoundedCornerShape(14.dp))
                                        .clickable { expanded = key; settingsScope.launch { settingsScrollState.animateScrollTo(0) } }
                                        .padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(tileIcon, contentDescription = null, tint = Color(0xFFE9BE68),
                                                modifier = Modifier.size(22.dp))
                                            Spacer(Modifier.weight(1f))
                                            Icon(Icons.Default.ChevronRight, contentDescription = null,
                                                tint = Muted, modifier = Modifier.size(17.dp))
                                        }
                                        Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                            maxLines = 1)
                                        Text(subtitle, color = Muted, fontSize = 10.sp, maxLines = 1)
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        if (expanded == "profiles") {
            Column(Modifier.fillMaxWidth().background(Color.Transparent).padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(50)).background(Color(profileColor)),
                        contentAlignment = Alignment.Center) {
                        Text(profileAvatar, fontSize = 22.sp)
                    }
                    Column {
                        Text("Profil actif : $activeProfile", color = Color(profileColor), fontWeight = FontWeight.Bold)
                        Text("Profils famille : ${profiles.size} / 5", color = Color(0xFFE9BE68), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text("صورة ورمز لون الملف الشخصي", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("وضع الأطفال • Kids Mode", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(if (kidsModeEnabled) "مفعّل: تُخفى القنوات والمواد المصنّفة للكبار فقط" else "عند التفعيل تُخفى المواد المصنّفة للكبار فقط، وتبقى بقية الأقسام متاحة",
                            color = Muted, fontSize = 10.sp)
                    }
                    Switch(checked = kidsModeEnabled, onCheckedChange = { enabled ->
                        if (pinConfigured) {
                            profilePinTarget = "PROFILE:KIDS_MODE" to enabled
                            profilePinInput = ""
                            profilePinError = null
                        } else pinSetupError = "قم بإعداد رمز PIN للوالدين أولاً."
                    })
                }
                pinSetupError?.let { Text(it, color = Pink, fontSize = 11.sp) }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("الحد اليومي للمشاهدة للأطفال", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(if (kidsDailyLimitMinutes == 0) "بدون حد زمني" else "$kidsDailyLimitMinutes دقيقة يومياً",
                        color = Color(0xFFE9BE68), fontSize = 12.sp)
                    Slider(
                        value = kidsDailyLimitMinutes.toFloat(),
                        onValueChange = { onKidsDailyLimitChange(it.toInt()) },
                        valueRange = 0f..240f,
                        steps = 15
                    )
                    Text("0 = بدون حد • حتى 4 ساعات. يبدأ العدّ عند استخدام التطبيق في وضع الأطفال ويُعاد يومياً.",
                        color = Muted, fontSize = 10.sp)
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(profileAvatars) { avatar ->
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(50))
                            .background(if (profileAvatar == avatar) Color(profileColor) else Color(0xFF25283B))
                            .clickable {
                                profileAvatar = avatar
                                profileAppearancePrefs.edit().putString("avatar:$activeProfile", avatar).apply()
                            }, contentAlignment = Alignment.Center) {
                            Text(avatar, fontSize = 21.sp)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    profileColors.forEach { colorValue ->
                        Box(Modifier.size(27.dp).clip(RoundedCornerShape(50))
                            .background(Color(colorValue))
                            .border(if (profileColor == colorValue) 3.dp else 0.dp, Color.White, RoundedCornerShape(50))
                            .clickable {
                                profileColor = colorValue
                                profileAppearancePrefs.edit().putInt("color:$activeProfile", colorValue).apply()
                            })
                    }
                }
                Text("أنشئوا حتى 5 ملفات مستقلة. لكل فرد صورته ولونه ومفضلاته وسجله وتقدّم المشاهدة الخاص به. حماية قنوات البالغين تبقى مستقلة عن الملفات.",
                    color = Muted, fontSize = 11.sp)
                Text("الحماية الأبوية مستقلة عن الملف الشخصي وتقتصر على قنوات البالغين فقط.",
                    color = Muted, fontSize = 11.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(profiles) { profile ->
                        FilterChip(selected = activeProfile == profile, onClick = { onSwitchProfile(profile) },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(profileAppearancePrefs.getString("avatar:$profile", "🎬") ?: "🎬")
                                    Text(profile, maxLines = 1)
                                }
                            })
                    }
                }
                OutlinedButton(
                    onClick = { profileDraft = ""; profileDialogOpen = true },
                    enabled = profiles.size < 5
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null)
                    Spacer(Modifier.width(7.dp))
                    Text(if (profiles.size < 5) "Ajouter un profil (${5 - profiles.size} restant(s))" else "Limite de 5 profils atteinte")
                }
            }
        }


        if (expanded == "themes") {
            Text("THÈMES & ARRIÈRE-PLANS • Choisissez un style et une image pour tout l’écran.", color = Muted, fontSize = 12.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                items(themeNames) { theme ->
                    val accent = themeAccent(theme)
                    Column(Modifier.width(190.dp).clickable { onThemeChange(theme) }.padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(28.dp).background(Brush.linearGradient(themeBackground(theme))))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(theme, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = .3.sp)
                                Text(if (selectedTheme == theme) "ACTIF" else "APERÇU", color = accent,
                                    fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            }
                            if (selectedTheme == theme) Icon(Icons.Default.CheckCircle, contentDescription = "Sélectionné", tint = accent)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            repeat(4) { index ->
                                Box(Modifier.weight(1f).height(5.dp)
                                    .background(if (index % 2 == 0) accent else themeSecondary(theme)))
                            }
                        }
                    }
                }
            }
            Text("5 FONDS D’ÉCRAN • ACCUEIL", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                items(homeBackgrounds.indices.toList()) { index ->
                    val background = homeBackgrounds[index]
                    Column(Modifier.width(150.dp).clickable { onBackgroundChange(index) }) {
                        Box(Modifier.fillMaxWidth().height(82.dp)
                            .background(Brush.linearGradient(themeBackground(selectedTheme)))) {
                            // Keep a cinematic thumbnail visible even when the remote wallpaper
                            // cannot be reached; the selected wallpaper remains applied on Home.
                            AsyncImage(model = background.url, contentDescription = background.name,
                                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            Box(Modifier.fillMaxSize().background(
                                Brush.verticalGradient(listOf(Color.Transparent, Color(0x66000000)))))
                            if (backgroundIndex == index) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "الخلفية المختارة",
                                    tint = Color(0xFFE9BE68), modifier = Modifier.align(Alignment.TopEnd).padding(6.dp))
                            }
                        }
                        Text(background.name, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(8.dp), maxLines = 1)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("تغيير الخلفية تلقائياً", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("يتوقف التدوير عند مغادرة الشاشة الرئيسية أو انتقال التطبيق للخلفية.", color = Muted, fontSize = 10.sp)
                }
                Switch(checked = backgroundAutoRotate, onCheckedChange = onBackgroundAutoRotateChange)
            }
            Text("تتغير الخلفية تلقائياً كل 60 ثانية، داخل الشاشة الرئيسية فقط.",
                color = Muted, fontSize = 10.sp)
        }


        if (expanded == "language") {
            Text("LANGUE DE L’APPLICATION", color = Color(0xFFE9BE68), fontSize = 11.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text("Choisissez la langue. Votre choix est enregistré automatiquement.",
                color = Muted, fontSize = 11.sp)
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                listOf(
                    Triple("fr", "Français", "FR"),
                    Triple("ar", "العربية", "AR"),
                    Triple("en", "English", "EN")
                ).forEach { (code, name, shortCode) ->
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (selectedLanguage == code) Color(0x332F2618) else Color.Transparent)
                            .clickable { onLanguageChange(code) }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(shortCode, color = Color(0xFFE9BE68), fontWeight = FontWeight.Black,
                            fontSize = 12.sp, modifier = Modifier.width(28.dp))
                        Text(name, color = Color.White, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        if (selectedLanguage == code) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Selected",
                                tint = Color(0xFFE9BE68))
                        }
                    }
                }
            }
            Text("La sélection est sauvegardée sur cet appareil. L’application sera localisée progressivement dans les trois langues.",
                color = Muted, fontSize = 10.sp)
        }

        if (expanded == "playback") {
            val context = LocalContext.current
            val prefs = remember(context) { context.getSharedPreferences("alin8k_ui", android.content.Context.MODE_PRIVATE) }
            var autoStart by rememberSaveable { mutableStateOf(prefs.getBoolean("player_auto_start", true)) }
            var aspectMode by rememberSaveable { mutableStateOf(prefs.getString("player_aspect_mode", "fit") ?: "fit") }
            Column(Modifier.fillMaxWidth().background(Color.Transparent).padding(15.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Lecteur vidéo ROKHOU", color = Color.White, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Démarrage automatique", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("Lancer le flux dès son ouverture", color = Muted, fontSize = 11.sp)
                    }
                    Switch(checked = autoStart, onCheckedChange = {
                        autoStart = it
                        prefs.edit().putBoolean("player_auto_start", it).apply()
                    })
                }
                Text("Format d’image", color = Color.White, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("fit" to "Adapter", "fill" to "Étendre", "zoom" to "Zoom").forEach { (value, label) ->
                        FilterChip(selected = aspectMode == value, onClick = {
                            aspectMode = value
                            prefs.edit().putString("player_aspect_mode", value).apply()
                        }, label = { Text(label, fontSize = 11.sp) })
                    }
                }
                Text("Ces réglages sont enregistrés sur cet appareil et appliqués au prochain lancement du lecteur.", color = Muted, fontSize = 11.sp)
            }
        }


        if (expanded == "weather") {
            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            val capabilities = connectivity?.getNetworkCapabilities(connectivity.activeNetwork)
            val networkLabel = when {
                capabilities == null -> "Hors ligne"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi connecté"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Réseau mobile connecté"
                else -> "Réseau connecté"
            }
            Column(Modifier.fillMaxWidth().background(Color.Transparent).padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Horloge numérique et état de connexion", color = Color.White, fontWeight = FontWeight.Bold)
                Text("État réseau actuel : $networkLabel", color = if (capabilities == null) Pink else Color(0xFFE9BE68), fontSize = 12.sp)
                Text("L’horloge de l’accueil utilise l’heure locale de votre appareil.", color = Muted, fontSize = 11.sp)
            }
        }


        if (expanded == "network") {
            Column(Modifier.fillMaxWidth().background(Color.Transparent).padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Diagnostic de connexion", color = Color.White, fontWeight = FontWeight.Bold)
                Button(onClick = {
                    diagnosticScope.launch {
                        diagnosticsRunning = true
                        try {
                            val manager = context.getSystemService(ConnectivityManager::class.java)
                            val caps = manager?.getNetworkCapabilities(manager.activeNetwork)
                            val network = when {
                                caps == null -> "Aucune connexion réseau détectée"
                                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi actif"
                                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Données mobiles actives"
                                else -> "Réseau actif"
                            }
                            val lines = mutableListOf("Réseau : $network")
                            if (subscriptions.isEmpty()) lines.add("Aucun abonnement à tester.")
                            subscriptions.forEach { source ->
                                val started = System.currentTimeMillis()
                                try {
                                    val result = IptvRepository.checkConnection(source)
                                    lines.add("✓ ${source.name} : $result • ${System.currentTimeMillis() - started} ms")
                                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                    throw cancelled
                                } catch (failure: Exception) {
                                    lines.add("✕ ${source.name} : ${(failure.message ?: "Erreur inconnue").take(110)}")
                                }
                            }
                            diagnosticReport = lines.joinToString("\n")
                        } finally {
                            diagnosticsRunning = false
                        }
                    }
                }, enabled = !diagnosticsRunning && subscriptions.isNotEmpty()) {
                    if (diagnosticsRunning) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Default.NetworkCheck, contentDescription = null)
                    Spacer(Modifier.width(8.dp)); Text(if (diagnosticsRunning) "Test en cours…" else "Lancer le diagnostic")
                }
                Text(diagnosticReport, color = Muted, fontSize = 11.sp)
                Text("Le test vérifie l’accès réseau et la réponse de chaque source sans modifier les identifiants enregistrés.", color = Muted, fontSize = 10.sp)
            }
        }


        if (expanded == "security") {
            Column(Modifier.fillMaxWidth().background(Color.Transparent).padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Protection du contenu", color = Color.White, fontWeight = FontWeight.Bold)
                Text(if (pinConfigured) "Code PIN configuré • verrouillage local actif" else "Configurez un code PIN à quatre chiffres pour protéger les chaînes adultes.", color = Muted, fontSize = 11.sp)
                Button(onClick = { pinCurrent = ""; pinDraft = ""; pinConfirm = ""; pinSetupError = null; pinDialogOpen = true }) {
                    Icon(Icons.Default.Lock, contentDescription = null); Spacer(Modifier.width(7.dp))
                    Text(if (pinConfigured) "Changer le code PIN" else "Configurer le code PIN")
                }
                Text("Rubriques à protéger", color = Color.White, fontWeight = FontWeight.SemiBold)
                listOf("ADULT_CHANNELS" to "Bloquer les chaînes adultes uniquement").forEach { (section, label) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = Color.White, modifier = Modifier.weight(1f))
                        Switch(
                            checked = section in lockedSections,
                            onCheckedChange = { enabled ->
                                if (pinConfigured) {
                                    profilePinTarget = ("GLOBAL:" + section) to enabled
                                    profilePinInput = ""
                                    profilePinError = null
                                } else pinSetupError = "Configurez le code PIN avant d’activer un verrou."
                            }
                        )
                    }
                }
                pinSetupError?.let { Text(it, color = Pink, fontSize = 11.sp) }
            }
        }


        if (expanded == "subscriptions") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAdd, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Ajouter une source")
                }
                OutlinedButton(onClick = onAddFromPhone, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.QrCode2, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("Via téléphone")
                }
            }
            if (subscriptions.isEmpty()) {
                Box(Modifier.fillMaxWidth().background(Color.Transparent).padding(28.dp), contentAlignment = Alignment.Center) {
                    Text("Aucune source. Ajoutez votre abonnement pour commencer.", color = Muted)
                }
            } else {
                val workingCount = subscriptions.count { it.isWorking == true }
                val failedCount = subscriptions.count { it.isWorking == false }
                val pendingCount = subscriptions.size - workingCount - failedCount
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ACTIFS" to workingCount, "ERREURS" to failedCount, "À TESTER" to pendingCount).forEach { (label, count) ->
                        Column(Modifier.weight(1f).background(Color(0xFF171B30), RoundedCornerShape(12.dp)).padding(12.dp)) {
                            Text(count.toString(), color = if (label == "ERREURS") Pink else Color(0xFFE9BE68), fontSize = 21.sp, fontWeight = FontWeight.Black)
                            Text(label, color = Muted, fontSize = 9.sp, letterSpacing = .8.sp)
                        }
                    }
                }
                val activeSource = subscriptions.firstOrNull { it.id == defaultSubscriptionId }
                Text(
                    activeSource?.let { "الاشتراك المشغّل حالياً: ${it.name}" } ?: "اختر اشتراكاً لتشغيله",
                    color = Color(0xFFE9BE68), fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    subscriptions.forEach { sub ->
                        Column(Modifier.fillMaxWidth().background(Color.Transparent)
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
                                    sub.expiresAt?.let { expiry ->
                                        val remaining = expiry - System.currentTimeMillis() / 1000L
                                        val days = (remaining.coerceAtLeast(0L)) / 86400L
                                        val hours = (remaining.coerceAtLeast(0L) % 86400L) / 3600L
                                        val expiryText = if (remaining <= 0L) "منتهي الصلاحية • Expiré"
                                            else "متبقي: ${days} يوم و${hours} ساعة • ينتهي " + java.text.DateFormat.getDateInstance().format(java.util.Date(expiry * 1000L))
                                        val expiryColor = when {
                                            remaining <= 0L -> Pink
                                            remaining <= 3L * 86400L -> Pink
                                            remaining <= 7L * 86400L -> Color(0xFFFFC66D)
                                            else -> Color(0xFFE9BE68)
                                        }
                                        Text(expiryText, color = expiryColor, fontSize = 10.sp)
                                    } ?: Text("مدة الصلاحية: غير معروفة • Date inconnue", color = Muted, fontSize = 10.sp)
                                    if (sub.isWorking == false) Text(sub.status, color = Pink, fontSize = 10.sp, maxLines = 2)
                                    if (sub.isOfficial) Text("Abonnement officiel • protégé", color = Color(0xFFFFC66D), fontSize = 10.sp)
                                }
                                TextButton(onClick = { onCheck(sub) }) { Text("Tester") }
                                if (defaultSubscriptionId == sub.id) {
                                    Text("قيد التشغيل", color = Color(0xFFE9BE68), fontSize = 10.sp, fontWeight = FontWeight.Black)
                                } else {
                                    TextButton(onClick = { onSetDefault(sub) }) { Text("تشغيل") }
                                }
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


        if (expanded == "screensaver") {
            Column(Modifier.fillMaxWidth().background(Color.Transparent).padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("شاشة توقف سينمائية", color = Color.White, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("تفعيل شاشة التوقف", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("تعمل على أجهزة التلفاز فقط بعد مدة الخمول المختارة.", color = Muted, fontSize = 11.sp)
                    }
                    Switch(checked = screensaverEnabled, onCheckedChange = onScreensaverEnabledChange)
                }
                Text("مدة الخمول قبل التشغيل", color = Muted, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf(1, 3, 5, 10, 15).forEach { minutes ->
                        FilterChip(selected = screensaverTimeoutMinutes == minutes,
                            onClick = { onScreensaverTimeoutChange(minutes) }, label = { Text("${minutes} د") })
                    }
                }
                Text("تستخدم الخلفية السينمائية المختارة وتعرض الساعة والتاريخ. اضغط أي زر في الريموت للعودة.",
                    color = Muted, fontSize = 10.sp)
            }
        }

        if (expanded == "backup") {
            Column(Modifier.fillMaxWidth().background(Color.Transparent).padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("نسخة احتياطية مشفّرة", color = Color.White, fontWeight = FontWeight.Bold)
                Text("تحفظ الاشتراكات وبيانات الدخول والمفضلة وسجل المشاهدة والقوائم المخصصة والثيم والخلفية وإعدادات التطبيق للملف الشخصي الحالي.",
                    color = Muted, fontSize = 11.sp)
                Text("الحماية بكلمة مرور تختارها أنت؛ لا يتم حفظ بيانات الدخول كنص مكشوف.", color = Color(0xFFE9BE68), fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { backupMode = "export"; backupPassword = ""; backupError = null; backupDialogOpen = true },
                        modifier = Modifier.weight(1f), enabled = !backupBusy) {
                        Icon(Icons.Default.Backup, null); Spacer(Modifier.width(5.dp)); Text("إنشاء نسخة")
                    }
                    OutlinedButton(onClick = { backupMode = "import"; backupPassword = ""; backupError = null; backupDialogOpen = true },
                        modifier = Modifier.weight(1f), enabled = !backupBusy) {
                        Icon(Icons.Default.Restore, null); Spacer(Modifier.width(5.dp)); Text("استرجاع")
                    }
                }
                if (backupBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }

        if (expanded == "notifications") {
            Column(Modifier.fillMaxWidth().background(Color.Transparent).padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("إدارة التنبيهات", color = Color.White, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("السماح بتنبيهات التطبيق", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("تذكير البرامج القادمة والتنبيهات الرياضية.", color = Muted, fontSize = 11.sp)
                    }
                    Switch(checked = notificationsEnabled, onCheckedChange = onNotificationsEnabledChange)
                }
                if (android.os.Build.VERSION.SDK_INT >= 33) OutlinedButton(onClick = {
                    notificationSettingsPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }) { Text("طلب إذن إشعارات Android") }
                Text("يمكن أيضاً إيقاف التنبيهات من إعدادات إشعارات Android.", color = Muted, fontSize = 10.sp)
            }
        }

        if (expanded == "remote") {
            Column(Modifier.fillMaxWidth().background(Color.Transparent).padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("اختصارات جهاز التحكم", color = Color.White, fontWeight = FontWeight.Bold)
                listOf(
                    "MENU" to "فتح دليل الأقسام",
                    "SEARCH" to "فتح البحث",
                    "F1" to "التلفزيون المباشر",
                    "F2" to "الأفلام",
                    "F3" to "المسلسلات",
                    "F4" to "الرياضة"
                ).forEach { (key, description) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(76.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFF263247)).padding(8.dp),
                            contentAlignment = Alignment.Center) { Text(key, color = Color(0xFFE9BE68), fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(12.dp))
                        Text(description, color = Color.White, fontSize = 12.sp)
                    }
                }
                Text("قد تختلف مفاتيح F1–F4 حسب نوع الريموت أو لوحة المفاتيح المتصلة.", color = Muted, fontSize = 10.sp)
            }
        }

        if (expanded == "system") {
            Column(Modifier.fillMaxWidth().background(Color.Transparent).padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Launcher Android TV", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Définissez ROKHOU CINEMA comme écran d’accueil depuis les paramètres Android de votre téléviseur.", color = Muted, fontSize = 11.sp)
                Button(onClick = {
                    runCatching {
                        context.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS))
                    }.onFailure {
                        android.widget.Toast.makeText(context, "Ouvrez les paramètres Android puis Applications par défaut > Application d’accueil.", android.widget.Toast.LENGTH_LONG).show()
                    }
                }) {
                    Icon(Icons.Default.Home, contentDescription = null)
                    Spacer(Modifier.width(7.dp)); Text("Choisir comme écran d’accueil")
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .10f)))
                Text("ROKHOU IPTV PREMIUM", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Version installée : $installedVersion", color = Muted, fontSize = 12.sp)
                Text("Les versions et notes de publication officielles sont disponibles dans le dépôt du projet.", color = Muted, fontSize = 11.sp)
                Button(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/rokhoualin-cyber/ALIN8K/releases"))) }
                }) {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null)
                    Spacer(Modifier.width(7.dp)); Text("Vérifier les versions")
                }
            }
        }
    }
    if (backupDialogOpen) AlertDialog(
        onDismissRequest = { if (!backupBusy) { backupDialogOpen = false; backupPassword = "" } },
        title = { Text(if (backupMode == "export") "إنشاء نسخة احتياطية" else "استرجاع نسخة احتياطية") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("أدخل كلمة مرور لا تقل عن 8 أحرف. احتفظ بها؛ لن نستطيع استرجاع الملف دونها.", color = Muted, fontSize = 11.sp)
                OutlinedTextField(value = backupPassword, onValueChange = { backupPassword = it; backupError = null },
                    singleLine = true, label = { Text("كلمة مرور النسخة") },
                    visualTransformation = PasswordVisualTransformation())
                backupError?.let { Text(it, color = Pink, fontSize = 11.sp) }
            }
        },
        confirmButton = { TextButton(enabled = !backupBusy, onClick = {
            if (backupPassword.length < 8) backupError = "كلمة المرور يجب أن تكون 8 أحرف على الأقل."
            else {
                backupDialogOpen = false
                if (backupMode == "export") createBackupLauncher.launch("ROKHOU-CINEMA-backup.roku")
                else openBackupLauncher.launch(arrayOf("application/octet-stream", "application/json", "*/*"))
            }
        }) { Text(if (backupMode == "export") "اختيار مكان الحفظ" else "اختيار ملف النسخة") } },
        dismissButton = { TextButton(onClick = { backupDialogOpen = false; backupPassword = "" }) { Text("إلغاء") } }
    )
    if (profilePinTarget != null) AlertDialog(
        onDismissRequest = { profilePinTarget = null; profilePinInput = ""; profilePinError = null },
        title = { Text("تأكيد صلاحيات الوالدين") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("أدخل رمز الوالدين لتغيير قفل المحتوى.")
                OutlinedTextField(
                    value = profilePinInput,
                    onValueChange = { profilePinInput = it.filter(Char::isDigit).take(4); profilePinError = null },
                    label = { Text("رمز PIN") }, singleLine = true
                )
                profilePinError?.let { Text(it, color = Pink, fontSize = 11.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val target = profilePinTarget
                if (target != null && onVerifyPin(profilePinInput)) {
                    if (target.first.startsWith("GLOBAL:")) {
                        onToggleProtection(target.first.removePrefix("GLOBAL:"), target.second)
                    } else {
                        onToggleProfileProtection(target.first.removePrefix("PROFILE:"), target.second)
                    }
                    profilePinTarget = null
                    profilePinInput = ""
                    profilePinError = null
                } else profilePinError = if (pinConfigured) "رمز PIN غير صحيح." else "قم بإعداد رمز PIN في قسم الأمان أولاً."
            }, enabled = profilePinInput.length == 4 && pinConfigured) { Text("تأكيد") }
        },
        dismissButton = { TextButton(onClick = { profilePinTarget = null; profilePinInput = ""; profilePinError = null }) { Text("إلغاء") } }
    )
    if (profileDialogOpen) AlertDialog(
        onDismissRequest = { profileDialogOpen = false },
        title = { Text("Créer un profil") },
        text = {
            OutlinedTextField(value = profileDraft, onValueChange = { profileDraft = it.take(24) },
                singleLine = true, label = { Text("Nom du profil") }, placeholder = { Text("Ex. Famille") })
        },
        confirmButton = {
            TextButton(onClick = {
                val clean = profileDraft.trim()
                if (clean.isNotBlank() && profiles.none { it.equals(clean, true) }) {
                    onAddProfile(clean)
                    onSwitchProfile(clean)
                    profileDialogOpen = false
                }
            }, enabled = profileDraft.trim().isNotBlank() && profiles.size < 5 && profiles.none { it.equals(profileDraft.trim(), true) }) {
                Text("Créer")
            }
        },
        dismissButton = { TextButton(onClick = { profileDialogOpen = false }) { Text("Annuler") } }
    )
    if (pinDialogOpen) AlertDialog(
        onDismissRequest = { pinDialogOpen = false },
        title = { Text("Configurer le code PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pinConfigured) {
                    OutlinedTextField(value = pinCurrent, onValueChange = { pinCurrent = it.filter(Char::isDigit).take(4) },
                        label = { Text("Code PIN actuel") }, singleLine = true)
                }
                OutlinedTextField(value = pinDraft, onValueChange = { pinDraft = it.filter(Char::isDigit).take(4) },
                    label = { Text("Nouveau PIN (4 chiffres)") }, singleLine = true)
                OutlinedTextField(value = pinConfirm, onValueChange = { pinConfirm = it.filter(Char::isDigit).take(4) },
                    label = { Text("Confirmer le PIN") }, singleLine = true)
                pinSetupError?.let { Text(it, color = Pink, fontSize = 11.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    pinConfigured && (pinCurrent.length != 4 || !onVerifyPin(pinCurrent)) -> pinSetupError = "Le code PIN actuel est incorrect."
                    pinDraft.length != 4 -> pinSetupError = "Le code doit contenir exactement quatre chiffres."
                    pinDraft != pinConfirm -> pinSetupError = "Les deux codes ne correspondent pas."
                    else -> { onSetPin(PinSecurity.hash(pinDraft)); pinDialogOpen = false; pinCurrent = "" }
                }
            }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = { pinDialogOpen = false }) { Text("Annuler") } }
    )
}

@Composable
fun SubscriptionDialog(existing: Subscription?, onDismiss: () -> Unit, onSave: (Subscription) -> Unit) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var type by rememberSaveable { mutableStateOf(existing?.type ?: "Xtream") }
    var address by rememberSaveable { mutableStateOf(existing?.address ?: "") }
    var username by rememberSaveable { mutableStateOf(existing?.username ?: "") }
    var password by rememberSaveable { mutableStateOf(existing?.password ?: "") }
    var xmltvUrl by rememberSaveable { mutableStateOf(existing?.xmltvUrl ?: "") }
    var expiresAt by rememberSaveable { mutableStateOf(existing?.expiresAt) }
    val context = LocalContext.current
    var loadLive by rememberSaveable { mutableStateOf(existing?.loadLive ?: true) }
    var loadMovies by rememberSaveable { mutableStateOf(existing?.loadMovies ?: true) }
    var loadSeries by rememberSaveable { mutableStateOf(existing?.loadSeries ?: true) }
    var validationError by remember { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current
    // Parse a complete provider URL when it is pasted or scanned, instead of
    // leaving Xtream credentials hidden in the address field.
    val applyProviderLink: (String) -> Unit = { rawValue ->
        val scanned = rawValue.trim().removeSurrounding("\"")
        val uri = runCatching { Uri.parse(scanned) }.getOrNull()
        val path = uri?.lastPathSegment.orEmpty().lowercase(Locale.ROOT)
        val queryUser = runCatching { uri?.getQueryParameter("username") }.getOrNull().orEmpty()
        val queryPassword = runCatching { uri?.getQueryParameter("password") }.getOrNull().orEmpty()
        val queryMac = runCatching { uri?.getQueryParameter("mac") }.getOrNull().orEmpty()
        val endpointHasXtreamCredentials = path in setOf("get.php", "player_api.php") &&
            queryUser.isNotBlank() && queryPassword.isNotBlank()
        when {
            scanned.contains("|") && scanned.substringBefore("|").startsWith("http", true) -> {
                address = scanned.substringBefore("|").trim()
                username = scanned.substringAfter("|").trim()
                type = "Stalker"
                validationError = null
            }
            queryMac.isNotBlank() -> {
                address = scanned.substringBefore("?")
                username = queryMac
                type = "Stalker"
                validationError = null
            }
            endpointHasXtreamCredentials -> {
                address = "${uri?.scheme}://${uri?.authority}"
                username = queryUser
                password = queryPassword
                type = "Xtream"
                validationError = null
            }
            scanned.startsWith("http", true) &&
                (path.endsWith(".m3u") || path.endsWith(".m3u8") ||
                    scanned.contains("type=m3u", true)) -> {
                address = scanned
                type = "M3U"
                validationError = null
            }
            scanned.startsWith("http", true) -> {
                address = scanned
                validationError = "رابط السيرفر وحده لا يحتوي بيانات Xtream. الصق رابط get.php الكامل أو أدخل اسم المستخدم وكلمة المرور."
            }
            else -> validationError = "الرابط غير معروف. الصق رابط Xtream أو M3U/M3U8 صالحاً."
        }
    }
    val qrLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val scanned = result.contents?.trim().orEmpty()
        if (scanned.isNotBlank()) applyProviderLink(scanned)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Ajouter une source" else "Modifier la source") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 430.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                validationError?.let { Text(it, color = Pink, fontSize = 12.sp) }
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
                    label = { Text(when (type) {
                        "M3U" -> "URL M3U / M3U8"
                        "Stalker" -> "URL du portail Stalker"
                        else -> "Serveur Xtream (URL)"
                    }) },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = {
                    val pasted = clipboard.getText()?.text?.trim().orEmpty()
                    if (pasted.isNotEmpty()) applyProviderLink(pasted)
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
                if (type == "M3U") {
                    OutlinedTextField(
                        value = xmltvUrl, onValueChange = { xmltvUrl = it; validationError = null },
                        label = { Text("URL du guide TV XMLTV (optionnel)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
                Text("VALIDITÉ DE L’ABONNEMENT", color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("Xtream récupère la date depuis le serveur si elle est disponible. Pour M3U et Stalker, vous pouvez la définir manuellement.",
                    color = Muted, fontSize = 10.sp)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val initial = java.util.Calendar.getInstance()
                        expiresAt?.let { initial.timeInMillis = it * 1000L }
                        android.app.DatePickerDialog(context, { _, year, month, day ->
                            val selectedDate = java.util.Calendar.getInstance().apply {
                                set(java.util.Calendar.YEAR, year)
                                set(java.util.Calendar.MONTH, month)
                                set(java.util.Calendar.DAY_OF_MONTH, day)
                                set(java.util.Calendar.HOUR_OF_DAY, 23)
                                set(java.util.Calendar.MINUTE, 59)
                                set(java.util.Calendar.SECOND, 59)
                                set(java.util.Calendar.MILLISECOND, 0)
                            }
                            expiresAt = selectedDate.timeInMillis / 1000L
                        }, initial.get(java.util.Calendar.YEAR), initial.get(java.util.Calendar.MONTH),
                            initial.get(java.util.Calendar.DAY_OF_MONTH)).show()
                    }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (expiresAt == null) "Définir la date" else "Modifier la date")
                    }
                    if (expiresAt != null) TextButton(onClick = { expiresAt = null }) { Text("Effacer") }
                }
                Text(expiresAt?.let { "Expiration : " + java.text.DateFormat.getDateInstance().format(java.util.Date(it * 1000L)) }
                    ?: "Date d’expiration inconnue", color = if (expiresAt == null) Muted else Color(0xFFE9BE68), fontSize = 11.sp)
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
                Text("Contenu à charger", color = Color.White, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = loadLive, onCheckedChange = { loadLive = it })
                    Text("TV en direct", color = Color.White, modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = loadMovies, onCheckedChange = { loadMovies = it })
                    Text("Films", color = Color.White, modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = loadSeries, onCheckedChange = { loadSeries = it })
                    Text("Séries", color = Color.White, modifier = Modifier.weight(1f))
                }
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
                        finalUser, finalPassword, "Enregistré • à vérifier",
                        xmltvUrl = if (finalType == "M3U") xmltvUrl.trim() else existing?.xmltvUrl.orEmpty(),
                        isOfficial = existing?.isOfficial ?: false,
                        isWorking = existing?.isWorking,
                        channelCount = existing?.channelCount ?: 0,
                        lastTestAt = existing?.lastTestAt,
                        expiresAt = expiresAt,
                        loadLive = loadLive,
                        loadMovies = loadMovies,
                        loadSeries = loadSeries
                    ))
                }
            }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
private fun LiveMiniPlayerPanel(
    channel: TvChannel?, player: ExoPlayer?, channels: List<TvChannel>,
    previewIndex: Int, compact: Boolean, modifier: Modifier,
    onSelect: (TvChannel) -> Unit, onFullscreen: () -> Unit, onClose: () -> Unit
) {
    val index = previewIndex.coerceAtLeast(0)
    val cyan = Color(0xFF56C8F5)
    Column(
        modifier.clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF172B3B), Color(0xFF0A111A))))
            .border(1.dp, Color(0xFF31536A), RoundedCornerShape(24.dp))
            .padding(if (compact) 10.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("ROKHOU CINEMA  /  LIVE", color = cyan, fontSize = 9.sp,
                    fontWeight = FontWeight.Black, letterSpacing = 1.8.sp)
                Text(channel?.name ?: "Sélectionnez une chaîne",
                    color = Color.White, fontSize = if (compact) 14.sp else 19.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Row(
                Modifier.clip(RoundedCornerShape(30.dp)).background(Color(0x33F04454))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(Modifier.size(7.dp).background(Color(0xFFFF5968), CircleShape))
                Text("EN DIRECT", color = Color(0xFFFF8790), fontSize = 9.sp,
                    fontWeight = FontWeight.Black, letterSpacing = 1.sp)
            }
        }
        Box(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(18.dp))
                .background(Color.Black).border(1.dp, Color(0xFF29465A), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (player != null) AndroidView(
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        this.player = player
                        useController = false
                        resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                update = { it.player = player },
                modifier = Modifier.fillMaxSize()
            ) else {
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(Modifier.size(62.dp).clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Color(0xFF245A78), Color(0xFF101E2B)))),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.LiveTv, contentDescription = null,
                            tint = cyan, modifier = Modifier.size(31.dp))
                    }
                    Text("APERÇU EN DIRECT", color = Color(0xFF9EB8C9),
                        fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Text("Choisissez une chaîne pour lancer l’aperçu",
                        color = Color(0xFF6F899A), fontSize = 9.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("LECTURE EN COURS", color = Color(0xFF7896AA), fontSize = 8.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Text(if (channel == null) "Aucune chaîne sélectionnée" else "Chaîne ${index + 1} / ${channels.size}",
                    color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
            IconButton(onClick = { if (index > 0) onSelect(channels[index - 1]) },
                enabled = channel != null && index > 0,
                modifier = Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF1C3548))) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "Chaîne précédente",
                    tint = if (channel != null && index > 0) Color.White else Color(0xFF536575))
            }
            IconButton(onClick = onFullscreen, enabled = channel != null,
                modifier = Modifier.size(44.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFF168CC7), Color(0xFF175B91))))) {
                Icon(Icons.Default.Fullscreen, contentDescription = "Plein écran",
                    tint = Color.White, modifier = Modifier.size(24.dp))
            }
            IconButton(onClick = { if (index < channels.lastIndex) onSelect(channels[index + 1]) },
                enabled = channel != null && index < channels.lastIndex,
                modifier = Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF1C3548))) {
                Icon(Icons.Default.SkipNext, contentDescription = "Chaîne suivante",
                    tint = if (channel != null && index < channels.lastIndex) Color.White else Color(0xFF536575))
            }
            IconButton(onClick = onClose, enabled = channel != null, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Fermer l'aperçu",
                    tint = Color(0xFF8FA9BA), modifier = Modifier.size(18.dp))
            }
        }
    }
}


@Composable
private fun LiveCountryPanel(
    countryOptions: List<String>, bouquetOptions: List<String>, categories: List<String>,
    countryCounts: Map<String, Int>, bouquetCounts: Map<String, Int>, allChannelCount: Int,
    selectedCountry: String, selectedBouquet: String, selectedCategory: String,
    browseMode: String, compact: Boolean, modifier: Modifier,
    onModeChange: (String) -> Unit, onCountry: (String) -> Unit,
    onBouquet: (String) -> Unit, onCategory: (String) -> Unit
) {
    val entries = when (browseMode) {
        "BOUQUETS" -> bouquetOptions
        "SPÉCIALITÉS" -> categories
        else -> countryOptions
    }
    val activeEntry = when (browseMode) {
        "BOUQUETS" -> selectedBouquet
        "SPÉCIALITÉS" -> selectedCategory
        else -> selectedCountry
    }
    val countFor: (String) -> Int = { entry ->
        when (browseMode) {
            "BOUQUETS" -> if (entry == "Toutes les bouquets") allChannelCount else bouquetCounts[entry] ?: 0
            "SPÉCIALITÉS" -> if (entry == "Tout") allChannelCount else 0
            else -> if (entry == "Tous les pays") allChannelCount else countryCounts[entry] ?: 0
        }
    }
    val choose: (String) -> Unit = { entry ->
        when (browseMode) {
            "BOUQUETS" -> onBouquet(entry)
            "SPÉCIALITÉS" -> onCategory(entry)
            else -> onCountry(entry)
        }
    }
    Column(
        // Keep the country selector light and unobtrusive: no large boxed panel.
        modifier.padding(if (compact) 0.dp else 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!compact) {
            Text("EXPLORER", color = Color(0xFF6BC8F1), fontSize = 9.sp,
                fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
            Text("Bibliothèque TV", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("PAYS", "BOUQUETS", "SPÉCIALITÉS").forEach { mode ->
                val selected = browseMode == mode
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Color(0xFF174A69) else Color(0xFF192A38))
                        .clickable { onModeChange(mode) }
                        .padding(vertical = if (compact) 6.dp else 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (compact && mode == "SPÉCIALITÉS") "GENRES" else mode,
                        color = if (selected) Color(0xFF8BD8FF) else Color(0xFF9AAEBC),
                        fontSize = if (compact) 8.sp else 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        if (!compact) {
            Text(when (browseMode) {
                "BOUQUETS" -> "BOUQUETS DISPONIBLES"
                "SPÉCIALITÉS" -> "CATÉGORIES"
                else -> "PAYS ET RÉGIONS"
            }, color = Color(0xFF718DA1), fontSize = 8.sp, fontWeight = FontWeight.Bold)
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(entries, key = { "$browseMode:$it" }) { entry ->
                    val selected = activeEntry == entry
                    var focused by remember(browseMode, entry) { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp))
                            .onFocusChanged { focused = it.isFocused }.focusable()
                            .background(if (selected || focused) Color(0xFF19445F) else Color.Transparent)
                            .then(if (selected || focused) Modifier.border(1.dp, Color(0xFF4BA9D7), RoundedCornerShape(9.dp)) else Modifier)
                            .clickable { choose(entry) }.padding(horizontal = 8.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (browseMode == "PAYS") {
                            if (entry == "Tous les pays") "🌍" else entry.substringBefore(" ")
                        } else if (browseMode == "BOUQUETS") "▤" else "•",
                            color = Color(0xFF86CFF2), fontSize = 13.sp)
                        Spacer(Modifier.width(7.dp))
                        Text(entry.substringBefore(" •"), color = if (selected || focused) Color.White else Color(0xFFC1CFD9),
                            fontSize = 10.sp, fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1, modifier = Modifier.weight(1f))
                        if (browseMode != "SPÉCIALITÉS") Text(countFor(entry).toString(), color = Color(0xFF7897AA), fontSize = 8.sp)
                    }
                }
            }
        } else {
            LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(entries, key = { "$browseMode:mobile:$it" }) { entry ->
                    FilterChip(selected = activeEntry == entry, onClick = { choose(entry) },
                        label = { Text(entry.substringBefore(" •"), fontSize = 9.sp, maxLines = 1) })
                }
            }
        }
    }
}

@Composable
private fun LiveChannelBrowserPanel(
    channels: List<TvChannel>, country: String, selectedPreview: TvChannel?,
    quadSelection: List<TvChannel>, favorites: Set<String>, modifier: Modifier,
    onSelect: (TvChannel) -> Unit, onQuad: (TvChannel) -> Unit,
    onFavorite: (TvChannel) -> Unit, onOrganize: (TvChannel) -> Unit,
    onEpg: (TvChannel) -> Unit, onPlayQuad: () -> Unit, onClearQuad: () -> Unit
) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xFF101D29))
            .border(1.dp, Color(0xFF263D50), RoundedCornerShape(18.dp)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("CHAÎNES DISPONIBLES", color = Color(0xFF6BC8F1), fontSize = 9.sp,
                    fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                Text(if (country == "Tous les pays") "Toutes les chaînes" else country.substringBefore(" •"),
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("${channels.size} résultats", color = Color(0xFF829AAA), fontSize = 9.sp)
            }
            if (quadSelection.isNotEmpty()) TextButton(onClick = onClearQuad) {
                Text("Effacer", color = Color(0xFF9BB0BE), fontSize = 9.sp)
            }
            if (quadSelection.size == 4) TextButton(onClick = onPlayQuad) {
                Text("MULTI-VUE", color = Color(0xFF72D0F5), fontSize = 9.sp)
            } else if (quadSelection.isNotEmpty()) Text("${quadSelection.size}/4",
                color = Color(0xFF72D0F5), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("CHAÎNE", color = Color(0xFF6F8B9D), fontSize = 8.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f))
            Text("ACTIONS", color = Color(0xFF6F8B9D), fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            items(channels.size, key = { index ->
                "live-channel-row-$index:${channels[index].sourceId}:${channels[index].url}"
            }) { index ->
                val channel = channels[index]
                val selected = selectedPreview?.url == channel.url
                val quad = quadSelection.any { it.url == channel.url }
                var focused by remember(channel.url) { mutableStateOf(false) }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(11.dp))
                        .onFocusChanged { focused = it.isFocused }.focusable()
                        .background(if (selected || focused) Color(0xFF19445F) else Color(0xFF172735))
                        .then(if (selected || focused) Modifier.border(2.dp, Color(0xFF62C9F5), RoundedCornerShape(11.dp)) else Modifier)
                        .clickable { onSelect(channel) }.padding(horizontal = 7.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF263C4D)),
                        contentAlignment = Alignment.Center) {
                        if (!channel.logo.isNullOrBlank()) AsyncImage(model = channel.logo,
                            contentDescription = channel.name, modifier = Modifier.fillMaxSize().padding(4.dp),
                            contentScale = ContentScale.Fit)
                        else Icon(Icons.Default.LiveTv, contentDescription = null,
                            tint = Color(0xFF78CFF3), modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(channel.name, color = if (selected || focused) Color(0xFF8EDBFF) else Color.White, fontSize = 10.sp,
                            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                        Text(if (selected) "APERÇU SÉLECTIONNÉ" else channel.category,
                            color = if (selected || focused) Color(0xFF76D0F5) else Color(0xFF849AAA),
                            fontSize = 8.sp, maxLines = 1)
                    }
                    IconButton(onClick = { onFavorite(channel) }, modifier = Modifier.size(29.dp)) {
                        Icon(if (channel.url in favorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favoris",
                            tint = if (channel.url in favorites) Color(0xFFFF7185) else Color(0xFF8DA5B5),
                            modifier = Modifier.size(15.dp))
                    }
                    IconButton(onClick = { onQuad(channel) }, enabled = quad || quadSelection.size < 4,
                        modifier = Modifier.size(29.dp)) {
                        Icon(if (quad) Icons.Default.CheckCircle else Icons.Default.GridView,
                            contentDescription = "Ajouter à la mosaïque",
                            tint = if (quad) Color(0xFF69CDF5) else Color(0xFF8DA5B5),
                            modifier = Modifier.size(15.dp))
                    }
                    TextButton(onClick = { onEpg(channel) },
                        contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)) {
                        Text("EPG", color = Color(0xFF8EB8D0), fontSize = 8.sp)
                    }
                    TextButton(onClick = { onOrganize(channel) },
                        contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)) {
                        Text("⋯", color = Color(0xFF8EB8D0), fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun ChannelsPage(channels: List<TvChannel>, subscriptions: List<Subscription>, loading: Boolean,
    error: String?, favorites: Set<String>, customLists: List<CustomChannelList>,
    onCustomListsChange: (List<CustomChannelList>) -> Unit,
    notificationsEnabled: Boolean,
    selectedSubscriptionId: Int, onSelectSubscription: (Int) -> Unit,
    onToggleFavorite: (TvChannel) -> Unit, onLoad: () -> Unit,
    onPlayQuad: (List<TvChannel>) -> Unit, onPlay: (TvChannel) -> Unit) {
    var selectedCategory by rememberSaveable { mutableStateOf("Tout") }
    var selectedCountry by rememberSaveable { mutableStateOf("Tous les pays") }
    var selectedBrowseMode by rememberSaveable { mutableStateOf("PAYS") }
    var selectedBouquet by rememberSaveable { mutableStateOf("Toutes les bouquets") }
    var channelSearch by rememberSaveable { mutableStateOf("") }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var selectedCustomListId by rememberSaveable { mutableStateOf("") }
    var showCreateCustomList by remember { mutableStateOf(false) }
    var newCustomListName by remember { mutableStateOf("") }
    var channelToOrganize by remember { mutableStateOf<TvChannel?>(null) }
    var pendingProgramReminder by remember { mutableStateOf<Pair<TvChannel, EpgProgram>?>(null) }
    var quadSelection by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    var selectedPreview by remember { mutableStateOf<TvChannel?>(null) }
    var epgChannel by remember { mutableStateOf<TvChannel?>(null) }
    var epgPrograms by remember { mutableStateOf<List<EpgProgram>>(emptyList()) }
    var epgLoading by remember { mutableStateOf(false) }
    var epgError by remember { mutableStateOf<String?>(null) }
    val epgScope = rememberCoroutineScope()
    val context = LocalContext.current
    val reminderPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val pending = pendingProgramReminder
        pendingProgramReminder = null
        if (granted && pending != null && notificationsEnabled) {
            if (!scheduleEpgProgramReminder(context, pending.first, pending.second)) {
                android.widget.Toast.makeText(context, "تعذر ضبط التذكير لهذا البرنامج.", android.widget.Toast.LENGTH_SHORT).show()
            }
        } else if (!granted) {
            android.widget.Toast.makeText(context, "اسمح بالإشعارات لاستقبال تذكير البرامج.", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val requestProgramReminder: (TvChannel, EpgProgram) -> Unit = { channel, program ->
        if (!notificationsEnabled) {
            android.widget.Toast.makeText(context, "التنبيهات متوقفة من الإعدادات.", android.widget.Toast.LENGTH_SHORT).show()
        } else if (android.os.Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            pendingProgramReminder = channel to program
            reminderPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else if (!scheduleEpgProgramReminder(context, channel, program)) {
            android.widget.Toast.makeText(context, "وقت بداية البرنامج غير متاح أو أن البرنامج بدأ بالفعل.", android.widget.Toast.LENGTH_SHORT).show()
        } else {
            android.widget.Toast.makeText(context, "تم ضبط تذكير البرنامج.", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    // Large provider playlists can contain thousands of channels. Build the category
    // and country indexes away from the UI thread so opening Live stays responsive.
    val channelCatalog = rememberOffMain(
        channels,
        ChannelCatalog(listOf("Tout"), emptyMap(), listOf("Tous les pays"), emptyMap(), listOf("Toutes les bouquets"), emptyMap())
    ) {
        val grouped = channels.groupBy(::channelCountry).filterValues { it.isNotEmpty() }
        val bouquets = channels.groupBy { it.groupName?.takeIf(String::isNotBlank) ?: it.category }
            .filterValues { it.isNotEmpty() }
        ChannelCatalog(
            categories = listOf("Tout") + channels.map { it.category }.filter(String::isNotBlank).distinct().sorted(),
            countryGroups = grouped,
            countryOptions = listOf("Tous les pays") + grouped.keys.sorted(),
            countryChannelCounts = grouped.mapValues { (_, values) -> values.size },
            bouquetOptions = listOf("Toutes les bouquets") + bouquets.keys.sorted(),
            bouquetChannelCounts = bouquets.mapValues { (_, values) -> values.size }
        )
    }
    val categories = channelCatalog.categories
    val countryGroups = channelCatalog.countryGroups
    val countryOptions = channelCatalog.countryOptions
    val countryChannelCounts = channelCatalog.countryChannelCounts
    val bouquetOptions = channelCatalog.bouquetOptions
    val bouquetChannelCounts = channelCatalog.bouquetChannelCounts
    LaunchedEffect(bouquetOptions) {
        if (selectedBouquet !in bouquetOptions) selectedBouquet = "Toutes les bouquets"
    }
    LaunchedEffect(categories) {
        if (selectedCategory !in categories) selectedCategory = "Tout"
    }
    LaunchedEffect(countryOptions) {
        if (selectedCountry !in countryOptions) {
            selectedCountry = "Tous les pays"
        }
    }
    val normalizedSearch = remember(channelSearch) { channelSearch.trim().lowercase(Locale.ROOT) }
    val visibleChannels = rememberOffMain(
        listOf(channels, selectedCountry, selectedCategory, selectedBrowseMode, selectedBouquet, normalizedSearch, favoritesOnly, favorites, customLists, selectedCustomListId),
        emptyList()
    ) {
        val countryChannels = if (selectedCountry == "Tous les pays") channels
            else countryGroups[selectedCountry].orEmpty()
        val categoryChannels = if (selectedBrowseMode != "SPÉCIALITÉS" || selectedCategory !in categories || selectedCategory == "Tout") countryChannels
            else countryChannels.filter { it.category == selectedCategory }
        val bouquetChannels = if (selectedBrowseMode != "BOUQUETS" || selectedBouquet == "Toutes les bouquets") categoryChannels
            else categoryChannels.filter { (it.groupName?.takeIf(String::isNotBlank) ?: it.category) == selectedBouquet }
        val selectedListUrls = customLists.firstOrNull { it.id == selectedCustomListId }?.channelUrls?.toSet()
        val listChannels = if (selectedListUrls == null) bouquetChannels
            else bouquetChannels.filter { it.url in selectedListUrls }
        listChannels.filter { channel ->
            val matchesSearch = normalizedSearch.isBlank() ||
                channel.name.lowercase(Locale.ROOT).contains(normalizedSearch) ||
                channel.category.lowercase(Locale.ROOT).contains(normalizedSearch)
            val matchesFavorite = !favoritesOnly || channel.url in favorites
            val matchesCountry = selectedCountry == "Tous les pays" || channelCountry(channel) == selectedCountry
            matchesSearch && matchesFavorite && matchesCountry
        }
    }

    LaunchedEffect(visibleChannels) {
        if (selectedPreview != null && visibleChannels.none { it.url == selectedPreview?.url }) {
            selectedPreview = null
        }
    }

    var previewPlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    LaunchedEffect(selectedPreview?.url) {
        previewPlayer = null
        val url = selectedPreview?.url
        if (!url.isNullOrBlank()) {
            previewPlayer = runCatching {
                ExoPlayer.Builder(context).build().also { player ->
                    player.setMediaItem(MediaItem.fromUri(url))
                    player.prepare()
                    player.playWhenReady = true
                }
            }.getOrNull()
        }
    }
    DisposableEffect(previewPlayer) {
        val playerToRelease = previewPlayer
        onDispose { playerToRelease?.release() }
    }

    val previewIndex = remember(visibleChannels, selectedPreview?.url) { visibleChannels.indexOfFirst { it.url == selectedPreview?.url } }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {

        // ROKHOU Live TV: dedicated browse, channel and preview areas.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF17364D), Color(0xFF0C1924))))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF205477)),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Default.LiveTv, contentDescription = null, tint = Color(0xFF9ADFFF),
                    modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("ROKHOU CINEMA  /  LIVE TV", color = Color(0xFF8DD8FF),
                    fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                Text("Guide des chaînes", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (loading) "CHARGEMENT" else "EN DIRECT", color = Color(0xFF67DDA8),
                    fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                Text("${channels.size} chaînes", color = Color(0xFFB3C5D1), fontSize = 9.sp)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedTextField(value = channelSearch, onValueChange = { channelSearch = it },
                modifier = Modifier.weight(1f).height(48.dp), singleLine = true,
                placeholder = { Text("Rechercher une chaîne…", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (channelSearch.isNotEmpty()) IconButton(onClick = { channelSearch = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Effacer")
                    }
                })
            FilterChip(selected = favoritesOnly, onClick = { favoritesOnly = !favoritesOnly },
                label = { Text("Favoris", fontSize = 9.sp) },
                leadingIcon = { Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(14.dp)) })
            if (!loading && subscriptions.isNotEmpty()) {
                IconButton(onClick = onLoad, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = "Actualiser", tint = Color(0xFF82C8F5))
                }
            }
        }
        if (error != null) Text(error, color = Pink, fontSize = 11.sp, maxLines = 2)
        if (loading) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Chargement des chaînes…", color = Muted, fontSize = 10.sp)
            }
        }

        val toggleQuad: (TvChannel) -> Unit = { channel ->
            val chosen = quadSelection.any { it.url == channel.url }
            quadSelection = if (chosen) quadSelection.filterNot { it.url == channel.url }
                else if (quadSelection.size < 4) quadSelection + channel else quadSelection
        }
        val showEpg: (TvChannel) -> Unit = { channel ->
            epgChannel = channel
            epgPrograms = emptyList()
            epgError = null
            epgLoading = true
            epgScope.launch {
                try {
                    val source = subscriptions.firstOrNull { it.id == channel.sourceId }
                        ?: throw IllegalStateException("لم يتم العثور على اشتراك هذه القناة.")
                    epgPrograms = EpgRepository.shortPrograms(source, channel)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    epgError = failure.message ?: "تعذر تحميل دليل البرامج."
                } finally { epgLoading = false }
            }
        }

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val wideLayout = maxWidth >= 760.dp
            if (channels.isEmpty() && !loading) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Icon(Icons.Default.LiveTv, contentDescription = null,
                            tint = Color(0xFF82C8F5), modifier = Modifier.size(42.dp))
                        Text("Votre espace TV est prêt", color = Color.White,
                            fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("Ajoutez une source puis chargez vos chaînes.", color = Muted, fontSize = 12.sp)
                    }
                }
            } else if (visibleChannels.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Aucune chaîne dans cette sélection.", color = Muted)
                }
            } else if (wideLayout) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    LiveCountryPanel(
                        countryOptions, bouquetOptions, categories, countryChannelCounts, bouquetChannelCounts,
                        channels.size, selectedCountry, selectedBouquet, selectedCategory, selectedBrowseMode,
                        true, Modifier.weight(0.48f).fillMaxHeight(),
                        onModeChange = { mode ->
                            selectedBrowseMode = mode; selectedCountry = "Tous les pays"
                            selectedCategory = "Tout"; selectedBouquet = "Toutes les bouquets"; channelSearch = ""
                        },
                        onCountry = {
                            selectedCountry = it; selectedCategory = "Tout"
                            selectedBouquet = "Toutes les bouquets"; channelSearch = ""
                            favoritesOnly = false; quadSelection = emptyList()
                        },
                        onBouquet = { selectedBouquet = it }, onCategory = { selectedCategory = it }
                    )
                    LiveChannelBrowserPanel(
                        visibleChannels, selectedCountry, selectedPreview, quadSelection, favorites,
                        Modifier.weight(1.02f).fillMaxHeight(),
                        onSelect = { selectedPreview = it }, onQuad = toggleQuad,
                        onFavorite = onToggleFavorite, onOrganize = { channelToOrganize = it },
                        onEpg = showEpg, onPlayQuad = { previewPlayer = null; onPlayQuad(quadSelection.take(4)) },
                        onClearQuad = { quadSelection = emptyList() }
                    )
                    LiveMiniPlayerPanel(
                        selectedPreview, previewPlayer, visibleChannels, previewIndex, false,
                        Modifier.weight(1.55f).fillMaxHeight(),
                        onSelect = { selectedPreview = it },
                        onFullscreen = { selectedPreview?.let { previewPlayer = null; onPlay(it) } },
                        onClose = { selectedPreview = null; previewPlayer = null }
                    )
                }
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    LiveCountryPanel(
                        countryOptions, bouquetOptions, categories, countryChannelCounts, bouquetChannelCounts,
                        channels.size, selectedCountry, selectedBouquet, selectedCategory, selectedBrowseMode,
                        true, Modifier.fillMaxWidth(),
                        onModeChange = { mode ->
                            selectedBrowseMode = mode; selectedCountry = "Tous les pays"
                            selectedCategory = "Tout"; selectedBouquet = "Toutes les bouquets"; channelSearch = ""
                        },
                        onCountry = {
                            selectedCountry = it; selectedCategory = "Tout"
                            selectedBouquet = "Toutes les bouquets"; channelSearch = ""
                            favoritesOnly = false; quadSelection = emptyList()
                        },
                        onBouquet = { selectedBouquet = it }, onCategory = { selectedCategory = it }
                    )
                    LiveMiniPlayerPanel(
                        selectedPreview, previewPlayer, visibleChannels, previewIndex, true,
                        Modifier.fillMaxWidth().heightIn(min = 170.dp, max = 220.dp),
                        onSelect = { selectedPreview = it },
                        onFullscreen = { selectedPreview?.let { previewPlayer = null; onPlay(it) } },
                        onClose = { selectedPreview = null; previewPlayer = null }
                    )
                    LiveChannelBrowserPanel(
                        visibleChannels, selectedCountry, selectedPreview, quadSelection, favorites,
                        Modifier.fillMaxWidth().weight(1f),
                        onSelect = { selectedPreview = it }, onQuad = toggleQuad,
                        onFavorite = onToggleFavorite, onOrganize = { channelToOrganize = it },
                        onEpg = showEpg, onPlayQuad = { previewPlayer = null; onPlayQuad(quadSelection.take(4)) },
                        onClearQuad = { quadSelection = emptyList() }
                    )
                }
            }
        }

    if (showCreateCustomList) {
        AlertDialog(
            onDismissRequest = { showCreateCustomList = false },
            title = { Text("إنشاء قائمة قنوات") },
            text = {
                OutlinedTextField(value = newCustomListName, onValueChange = { newCustomListName = it },
                    singleLine = true, label = { Text("اسم القائمة") }, placeholder = { Text("مثلاً: قنوات العائلة") })
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = newCustomListName.trim()
                    if (name.isNotBlank() && customLists.none { it.name.equals(name, true) }) {
                        val created = CustomChannelList(java.util.UUID.randomUUID().toString(), name, emptyList())
                        onCustomListsChange(customLists + created)
                        selectedCustomListId = created.id
                        showCreateCustomList = false
                    } else {
                        android.widget.Toast.makeText(context, "اكتب اسماً جديداً للقائمة.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }) { Text("إنشاء") }
            },
            dismissButton = { TextButton(onClick = { showCreateCustomList = false }) { Text("إلغاء") } }
        )
    }

    channelToOrganize?.let { channel ->
        AlertDialog(
            onDismissRequest = { channelToOrganize = null },
            title = { Text("تنظيم ${channel.name}") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (customLists.isEmpty()) Text("أنشئ قائمة أولاً حتى تضيف إليها القنوات.", color = Muted)
                    customLists.forEach { list ->
                        val contains = channel.url in list.channelUrls
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(list.name, color = Color.White, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                onCustomListsChange(customLists.map { item ->
                                    if (item.id == list.id) item.copy(channelUrls =
                                        if (contains) item.channelUrls.filterNot { it == channel.url }
                                        else item.channelUrls + channel.url)
                                    else item
                                })
                            }) { Text(if (contains) "إزالة" else "إضافة") }
                            if (selectedCustomListId == list.id) {
                                TextButton(onClick = {
                                    onCustomListsChange(customLists.filterNot { it.id == list.id })
                                    selectedCustomListId = ""
                                }) { Text("حذف القائمة") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { channelToOrganize = null }) { Text("تم") } }
        )
    }

    epgChannel?.let { channel ->
        AlertDialog(
            onDismissRequest = { epgChannel = null },
            title = { Text("دليل البرامج • ${channel.name}") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("البرامج الحالية والقادمة", color = Color(0xFFE7C66A), fontSize = 12.sp)
                    if (epgLoading) CircularProgressIndicator()
                    if (epgError != null) Text(epgError!!, color = Pink, fontSize = 12.sp)
                    if (!epgLoading && epgError == null && epgPrograms.isEmpty()) Text("لا توجد برامج متاحة حالياً من المزوّد.", color = Muted)
                    epgPrograms.forEach { program ->
                        val now = System.currentTimeMillis()
                        val start = program.startTimeMillis
                        val end = program.endTimeMillis
                        val isCurrent = start != null && end != null && now in start until end
                        val isUpcoming = start != null && start > now
                        val progress = if (isCurrent && end != null && start != null && end > start)
                            ((now - start).toFloat() / (end - start)).coerceIn(0f, 1f) else 0f
                        Column(Modifier.fillMaxWidth().background(Color.Transparent).padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(program.title, color = Color.White, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f))
                                if (isCurrent) Text("الآن", color = Color(0xFF55D6A0), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                else if (isUpcoming) Text("قادم", color = Color(0xFFE7C66A), fontSize = 10.sp)
                            }
                            Text("${program.startLabel}  —  ${program.endLabel}", color = Color(0xFFE7C66A), fontSize = 11.sp)
                            if (isCurrent) {
                                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(),
                                    color = Color(0xFF55D6A0), trackColor = Color.White.copy(alpha = .12f))
                            }
                            if (program.description.isNotBlank()) Text(program.description, color = Muted, fontSize = 11.sp)
                            if (isUpcoming) TextButton(onClick = { requestProgramReminder(channel, program) }) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp)); Text("ذكّرني عند بداية البرنامج")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { epgChannel = null }) { Text("إغلاق") } }
        )
    }
    }
}


internal fun channelMatchesSection(channel: TvChannel, section: String): Boolean {
    when (section) {
        "Films" -> if (channel.mediaKind == "movie") return true
        "Séries" -> if (channel.mediaKind == "series_episode") return true
    }
    val value = listOf(channel.category, channel.name, channel.groupName.orEmpty(), channel.episodeTitle.orEmpty()).joinToString(" ").lowercase(Locale.ROOT)
    val terms = when (section) {
        "Films" -> listOf("movie", "movies", "film", "films", "vod", "cinema", "cinéma", "فيلم", "أفلام", "سينما")
        "Séries" -> listOf("series", "serial", "season", "episode", "مسلسل", "مسلسلات", "séries", "دراما")
        "Musique" -> if (channel.mediaKind == "audio") return true else listOf("radio", "music", "musique", "audio", "fm", "راديو", "إذاعة", "اغاني", "أغاني", "موسيقى")
        "Documentaires" -> listOf("documentary", "documentaries", "documentaire", "documentaires", "docu", "discovery", "national geographic", "history", "science", "nature", "وثائقي", "وثائقيات")
        "Sport" -> listOf("sport", "sports", "bein", "ssc", "football", "soccer", "espn", "eurosport", "sport tv", "f1", "formula 1", "رياضة", "رياضى", "كرة")
        "Jeunesse" -> listOf("kids", "children", "cartoon", "animation", "junior", "jeunesse", "family", "nickelodeon", "boomerang", "tiji", "أطفال", "طفل", "كرتون")
        "Ramadan" -> listOf("ramadan", "رمضان", "قرآن", "quran", "islam", "اسلام", "islamic")
        else -> emptyList()
    }
    return terms.any { value.contains(it) }
}


internal fun seriesEpisodesFor(channels: List<TvChannel>, series: TvChannel): List<TvChannel> {
    val seriesKeys = listOfNotNull(series.groupId, series.groupName,
        series.name.substringBefore(" • ").takeIf { it != series.name })
        .map(::normalizeCountryText).filter(String::isNotBlank).toSet()
    return channels.filter { episode ->
        if (episode.mediaKind != "series_episode" || episode.sourceId != series.sourceId) false
        else {
            val episodeKeys = listOfNotNull(episode.groupId, episode.groupName,
                episode.name.substringBefore(" • ").takeIf { it != episode.name })
                .map(::normalizeCountryText).filter(String::isNotBlank).toSet()
            seriesKeys.any { it in episodeKeys } ||
                (seriesKeys.isEmpty() && normalizeCountryText(episode.name.substringBefore(" • ")) ==
                    normalizeCountryText(series.name.substringBefore(" • ")))
        }
    }.distinctBy { it.url }.sortedWith(
        compareBy<TvChannel>({ it.seasonNumber?.toIntOrNull() ?: 9999 }, { it.name }))
}

internal fun rokhSearchTerms(query: String): List<String> {
    val q = normalizeCountryText(query)
    val groups = listOf(
        listOf("action", "action movie", "combat", "fight", "اكشن", "أكشن", "قتال", "حرب", "مغامرة", "aventure"),
        listOf("comedy", "comedie", "humour", "ضحك", "كوميديا", "مضحك", "drôle"),
        listOf("horror", "horreur", "peur", "رعب", "مخيف", "terreur"),
        listOf("romance", "romantique", "amour", "رومانسي", "حب"),
        listOf("drama", "drame", "دراما", "حزين"),
        listOf("children", "kids", "jeunesse", "enfant", "اطفال", "أطفال", "كرتون", "رسوم"),
        listOf("sport", "football", "match", "soccer", "كرة", "مباراة", "ماتش"),
        listOf("news", "information", "actualite", "اخبار", "أخبار", "نشرة")
    )
    val mapped = groups.firstOrNull { group -> group.any { normalizeCountryText(it) == q } }
        ?.map { term -> normalizeCountryText(term) }.orEmpty()
    return (listOf(q) + mapped).filter { it.isNotBlank() }.distinct()
}

@Composable
fun AiCinemaPage(channels: List<TvChannel>, recentChannels: List<TvChannel>,
    favoriteChannels: List<TvChannel> = emptyList(),
    onPlay: (TvChannel) -> Unit, onOpenSearch: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val suggestions = remember(channels, recentChannels, favoriteChannels) {
        val taste = (recentChannels + favoriteChannels).distinctBy { it.url }.take(30)
        val preferredCategories = taste.map { it.category.substringBefore(" • ").trim() }
            .filter { it.isNotBlank() }.groupingBy { it.lowercase(Locale.ROOT) }.eachCount()
        val preferredWords = taste.flatMap { item ->
            normalizeCountryText("${item.name} ${item.category} ${item.synopsis}")
                .split(" ").filter { it.length >= 4 }
        }.groupingBy { it }.eachCount()
        val alreadyWatched = recentChannels.map { it.url }.toSet()
        channels.filterNot { it.url in alreadyWatched }.map { candidate ->
            val category = candidate.category.substringBefore(" • ").trim().lowercase(Locale.ROOT)
            val categoryScore = (preferredCategories[category] ?: 0) * 5
            val words = normalizeCountryText("${candidate.name} ${candidate.category} ${candidate.synopsis}")
                .split(" ").filter { it.length >= 4 }.toSet()
            val contentScore = words.sumOf { preferredWords[it] ?: 0 }
            val ratingScore = candidate.rating?.toFloatOrNull()?.coerceAtMost(10f)?.div(10f) ?: 0f
            candidate to (categoryScore + contentScore + ratingScore)
        }.sortedByDescending { it.second }.map { it.first }.take(12)
            .ifEmpty { channels.take(12) }
    }
    val results = remember(query, channels) {
        val terms = normalizeCountryText(query).split(" ").filter { it.length > 1 }
        if (terms.isEmpty()) emptyList() else channels.filter { item ->
            val text = normalizeCountryText("${item.name} ${item.groupName.orEmpty()} ${item.category} ${item.synopsis}")
            terms.any { text.contains(it) }
        }.take(30)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("AI CINEMA", color = Color(0xFFE9BE68), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Text("اكتشف ما يستحق المشاهدة", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
        Text("ابحث باسم الفيلم أو بوصف القصة أو النوع داخل مكتبتك.", color = Muted, fontSize = 12.sp)
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("مثلاً: مغامرة في الفضاء، كوميديا…") }, leadingIcon = { Icon(Icons.Default.Search, null) })
        if (query.isNotBlank()) {
            Text("النتائج: ${results.size}", color = Color(0xFFE9BE68), fontWeight = FontWeight.Bold)
            results.forEach { item ->
                Row(Modifier.fillMaxWidth().clickable { onPlay(item) }.focusable().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!item.logo.isNullOrBlank()) AsyncImage(model = item.logo, contentDescription = item.name, modifier = Modifier.size(56.dp, 72.dp).clip(RoundedCornerShape(7.dp)), contentScale = ContentScale.Crop)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) { Text(item.groupName ?: item.name, color = Color.White, fontWeight = FontWeight.Bold); Text(item.category, color = Muted, fontSize = 10.sp) }
                    Icon(Icons.Default.PlayCircle, null, tint = Color(0xFFE9BE68))
                }
            }
            if (results.isEmpty()) Text("لا توجد نتائج مطابقة في بيانات اشتراكك.", color = Muted)
        } else {
            Row(Modifier.fillMaxWidth().clickable(onClick = onOpenSearch).focusable().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.ManageSearch, null, tint = Color(0xFFE9BE68)); Spacer(Modifier.width(10.dp)); Text("البحث في كامل المكتبة", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Text("اقتراحات تناسب ذوقك", color = Color(0xFFE9BE68), fontWeight = FontWeight.Bold)
        Text("نرتّبها حسب الأنواع والأعمال التي شاهدتها أو أضفتها للمفضلة.", color = Muted, fontSize = 10.sp)
            suggestions.forEach { item ->
                Row(Modifier.fillMaxWidth().clickable { onPlay(item) }.focusable().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!item.logo.isNullOrBlank()) AsyncImage(model = item.logo, contentDescription = item.name, modifier = Modifier.size(56.dp, 72.dp).clip(RoundedCornerShape(7.dp)), contentScale = ContentScale.Crop)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.groupName ?: item.name, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(item.category, color = Muted, fontSize = 10.sp)
                        Text("مقترح حسب سجلّك", color = Color(0xFFE9BE68), fontSize = 9.sp)
                    }
                    Icon(Icons.Default.PlayArrow, null, tint = Color(0xFFE9BE68))
                }
            }
        }
        Text("البحث والاقتراحات هنا محليان ويعتمدان على بيانات المزوّد. الترجمة الحية والمساعد التوليدي يحتاجان خدمة خارجية آمنة ومصرّحاً بها.", color = Muted, fontSize = 10.sp)
    }
}

@Composable
fun LibraryHubPage(favoritesCount: Int, recentCount: Int, onOpenFavorites: () -> Unit, onOpenRecent: () -> Unit, onOpenSettings: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("VOTRE ESPACE PERSONNEL", color = Color(0xFFE9BE68), fontSize = 10.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
        Text("Ma Bibliothèque", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
        Text("Retrouvez vos favoris et reprenez votre lecture.",
            color = Muted, fontSize = 12.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            var favoritesFocused by remember { mutableStateOf(false) }
            Card(Modifier.weight(1f).heightIn(min = 142.dp)
                .onFocusChanged { favoritesFocused = it.isFocused }
                .border(if (favoritesFocused) 2.dp else 1.dp,
                    if (favoritesFocused) Color(0xFF65D2FF) else Color.White.copy(alpha = .08f),
                    RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenFavorites).focusable(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = if (favoritesFocused) Color(0xFF202D42) else Panel)) {
                Column(Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Icon(Icons.Default.Favorite, null, tint = Pink, modifier = Modifier.size(25.dp))
                    Text(favoritesCount.toString(), color = Color.White, fontSize = 27.sp,
                        fontWeight = FontWeight.Black)
                    Text("Favoris", color = Muted, fontSize = 12.sp)
                }
            }
            var recentFocused by remember { mutableStateOf(false) }
            Card(Modifier.weight(1f).heightIn(min = 142.dp)
                .onFocusChanged { recentFocused = it.isFocused }
                .border(if (recentFocused) 2.dp else 1.dp,
                    if (recentFocused) Color(0xFF65D2FF) else Color.White.copy(alpha = .08f),
                    RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenRecent).focusable(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = if (recentFocused) Color(0xFF202D42) else Panel)) {
                Column(Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Icon(Icons.Default.History, null, tint = Color(0xFFE9BE68), modifier = Modifier.size(25.dp))
                    Text(recentCount.toString(), color = Color.White, fontSize = 27.sp,
                        fontWeight = FontWeight.Black)
                    Text("Récemment regardés", color = Muted, fontSize = 12.sp)
                }
            }
        }
        var settingsFocused by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp)
            .onFocusChanged { settingsFocused = it.isFocused }
            .clip(RoundedCornerShape(12.dp))
            .background(if (settingsFocused) Color(0x442B7594) else Panel)
            .border(if (settingsFocused) 2.dp else 1.dp,
                if (settingsFocused) Color(0xFF65D2FF) else Color.White.copy(alpha = .08f),
                RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenSettings).focusable()
            .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ManageAccounts, null, tint = Color(0xFFE9BE68))
            Spacer(Modifier.width(11.dp))
            Text("Gérer les profils", color = Color.White, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f))
            Icon(Icons.Default.ChevronRight, null, tint = Muted)
        }
    }
}

@Composable
fun GamesCenterPage() {
    val questions = listOf(
        Triple("ما هو الكوكب الأحمر؟", listOf("الزهرة", "المريخ", "المشتري"), 1),
        Triple("كم عدد ألوان قوس قزح؟", listOf("خمسة", "ستة", "سبعة"), 2),
        Triple("ما عاصمة الجزائر؟", listOf("وهران", "قسنطينة", "الجزائر"), 2),
        Triple("ما الحيوان المعروف بسفينة الصحراء؟", listOf("الحصان", "الجمل", "الغزال"), 1),
        Triple("كم دقيقة في الساعة؟", listOf("30", "60", "90"), 1)
    )
    var index by rememberSaveable { mutableIntStateOf(0) }
    var score by rememberSaveable { mutableIntStateOf(0) }
    var answer by rememberSaveable { mutableIntStateOf(-1) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Text("JEUX & DIVERTISSEMENT", color = Color(0xFFE9BE68), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Text("تحدّي المعلومات", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
        Text("مسابقة ثقافية خفيفة تعمل محلياً ويمكن لعبها بالريموت.", color = Muted, fontSize = 12.sp)
        if (index >= questions.size) {
            Icon(Icons.Default.EmojiEvents, null, tint = Color(0xFFE9BE68), modifier = Modifier.size(48.dp))
            Text("نتيجتك: $score من ${questions.size}", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Button(onClick = { index = 0; score = 0; answer = -1 }) { Text("إعادة اللعب") }
        } else {
            Text("السؤال ${index + 1} من ${questions.size} • النقاط: $score", color = Color(0xFFE9BE68), fontWeight = FontWeight.Bold)
            Text(questions[index].first, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            questions[index].second.forEachIndexed { i, option ->
                val correct = questions[index].third == i
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (answer >= 0 && correct) Color(0xFF174B3A) else if (answer == i) Color(0xFF4B2631) else Panel).clickable(enabled = answer < 0) { answer = i; if (correct) score++ }.focusable().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(option, color = Color.White, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    if (answer >= 0 && correct) Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF7EE0B0))
                }
            }
            if (answer >= 0) {
                Text(if (answer == questions[index].third) "إجابة صحيحة!" else "الإجابة الصحيحة: ${questions[index].second[questions[index].third]}", color = Color(0xFFE9BE68), fontWeight = FontWeight.Bold)
                Button(onClick = { index++; answer = -1 }) { Text(if (index == questions.lastIndex) "عرض النتيجة" else "السؤال التالي") }
            }
        }
    }
}

@Composable
fun SportsAlertsPage(channels: List<TvChannel>, onSchedule: (TvChannel) -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Text("ALERTES SPORTIVES", color = Color(0xFFE9BE68), fontSize = 10.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Text("Programmez un rappel pour retrouver rapidement votre chaîne sportive.",
            color = Muted, fontSize = 12.sp)
        if (channels.isEmpty()) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(Panel).padding(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.SportsSoccer, null, tint = Color(0xFFE9BE68),
                        modifier = Modifier.size(30.dp))
                    Text("Aucune chaîne sportive disponible", color = Color.White,
                        fontWeight = FontWeight.Bold)
                    Text("Chargez votre liste de chaînes ou vérifiez votre abonnement.",
                        color = Muted, fontSize = 11.sp)
                }
            }
        } else {
            Text("${channels.distinctBy { "${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }.size} CHAÎNES DISPONIBLES",
                color = Color(0xFFE9BE68), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 10.dp)) {
                items(channels.distinctBy { "${it.sourceId}:${it.url}:${it.contentId ?: it.name}" },
                    key = { "alert:${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { channel ->
                    var alertFocused by remember(channel.url) { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp)
                        .onFocusChanged { alertFocused = it.isFocused }
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (alertFocused) Color(0x442B7594) else Panel)
                        .border(if (alertFocused) 2.dp else 1.dp,
                            if (alertFocused) Color(0xFF65D2FF) else Color.White.copy(alpha = .08f),
                            RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(9.dp))
                            .background(Color(0xFF20243A)), contentAlignment = Alignment.Center) {
                            if (!channel.logo.isNullOrBlank()) {
                                AsyncImage(model = channel.logo, contentDescription = channel.name,
                                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                            } else Icon(Icons.Default.SportsSoccer, null,
                                tint = Color(0xFFE9BE68), modifier = Modifier.size(27.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(channel.name, color = Color.White, fontSize = 12.sp,
                                fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(channel.category, color = Muted, fontSize = 10.sp, maxLines = 1)
                        }
                        Button(onClick = { onSchedule(channel) },
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 7.dp)) {
                            Icon(Icons.Default.NotificationsActive, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Rappel 15 min", fontSize = 9.sp)
                        }
                    }
                }
            }
        }
        Text("Rappel local sur cet appareil • délai de 15 minutes.",
            color = Muted, fontSize = 9.sp)
    }
}

@Composable
fun WatchPartyPage(channels: List<TvChannel>) {
    val context = LocalContext.current
    var selected by remember(channels) { mutableStateOf(channels.firstOrNull()) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("ROKHOU WATCH PARTY", color = Color(0xFFE9BE68), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Text("اختَر المحتوى وابعث دعوة لأصدقائك باش تشاهدوا نفس البرنامج.", color = Muted, fontSize = 12.sp)
        if (channels.isEmpty()) {
            Text("حمّل اشتراكاً يحتوي على قنوات أو أفلام أو مسلسلات أولاً.", color = Muted)
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                items(channels.distinctBy { "${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }, key = { "${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { channel ->
                    Row(Modifier.fillMaxWidth().background(if (selected?.url == channel.url) Color(0xFF26314A) else Panel, RoundedCornerShape(10.dp))
                        .clickable { selected = channel }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (channel.mediaKind == "live") Icons.Default.LiveTv else Icons.Default.Movie,
                            null, tint = Color(0xFFE9BE68))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(channel.groupName ?: channel.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(channel.category, color = Muted, fontSize = 10.sp)
                        }
                        if (selected?.url == channel.url) Icon(Icons.Default.CheckCircle, null, tint = Color(0xFFE9BE68))
                    }
                }
            }
            Button(onClick = {
                val channel = selected ?: return@Button
                val invite = "دعوة مشاهدة من ROKHOU CINEMA\nالمحتوى: ${channel.groupName ?: channel.name}\nافتح التطبيق واختر نفس المحتوى. استعمل اشتراكك وبيانات الدخول الخاصة بك؛ لم تتم مشاركة رابط الاشتراك."
                val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, invite) }
                context.startActivity(Intent.createChooser(send, "إرسال دعوة Watch Party"))
            }, enabled = selected != null, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.GroupAdd, null)
                Spacer(Modifier.width(7.dp))
                Text("إرسال دعوة")
            }
        }
        Text("هذه دعوة مشاركة فقط؛ مزامنة التشغيل والدردشة المباشرة بين الأجهزة تتطلب خادماً مشتركاً غير مفعّل حالياً.", color = Muted, fontSize = 10.sp)
    }
}

@Composable
fun WatchPlayerPage(channels: List<TvChannel>, onPlay: (TvChannel) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val available = channels.distinctBy { "${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }
        .filter { query.isBlank() || (it.name + " " + it.category + " " + it.groupName.orEmpty()).contains(query, ignoreCase = true) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("WATCH PLAYER", color = Color(0xFFE9BE68), fontSize = 10.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Text("Retrouvez un contenu et lancez la lecture.", color = Muted, fontSize = 12.sp)
        OutlinedTextField(value = query, onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("Rechercher un contenu…", color = Muted, fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) })
        if (available.isEmpty()) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(Panel).padding(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(Icons.Default.PlayCircle, null, tint = Color(0xFFE9BE68),
                        modifier = Modifier.size(30.dp))
                    Text(if (channels.isEmpty()) "Aucun contenu disponible" else "Aucun résultat",
                        color = Color.White, fontWeight = FontWeight.Bold)
                    Text(if (channels.isEmpty()) "Chargez votre abonnement pour afficher les chaînes et les médias."
                        else "Essayez un autre titre ou une autre catégorie.",
                        color = Muted, fontSize = 11.sp)
                }
            }
        } else {
            Text("${available.size} CONTENUS", color = Color(0xFFE9BE68),
                fontSize = 10.sp, fontWeight = FontWeight.Bold)
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp)) {
                items(available, key = { "watch:${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { channel ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(Panel).clickable { onPlay(channel) }
                        .padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(54.dp).clip(RoundedCornerShape(9.dp))
                            .background(Color(0xFF20243A)), contentAlignment = Alignment.Center) {
                            if (!channel.logo.isNullOrBlank()) {
                                AsyncImage(model = channel.logo, contentDescription = channel.name,
                                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                            } else Icon(if (channel.mediaKind == "live") Icons.Default.LiveTv else Icons.Default.Movie,
                                null, tint = Color(0xFFE9BE68), modifier = Modifier.size(27.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(channel.groupName ?: channel.name, color = Color.White,
                                fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(channel.category, color = Muted, fontSize = 10.sp, maxLines = 1)
                        }
                        Icon(Icons.Default.PlayCircle, null, tint = Color(0xFFE9BE68),
                            modifier = Modifier.size(25.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun GlobalSearchPage(
    channels: List<TvChannel>,
    favorites: Set<String>,
    onToggleFavorite: (TvChannel) -> Unit,
    onPlay: (TvChannel) -> Unit
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            query = result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
        }
    }
    val normalized = query.trim()
    val terms = remember(normalized) { rokhSearchTerms(normalized) }
    val results = rememberOffMain(listOf(channels, terms), emptyList()) {
        if (terms.isEmpty()) emptyList() else channels.filter { channel ->
            val searchable = normalizeCountryText(listOf(
                channel.name, channel.category, channel.groupName.orEmpty(),
                channel.synopsis, channel.releaseYear.orEmpty(), channel.episodeTitle.orEmpty()
            ).joinToString(" "))
            terms.any { searchable.contains(it) }
        }.distinctBy { it.url }.take(250)
    }
    val suggestions = listOf("Action", "Comédie", "Horreur", "Sport", "Jeunesse")
    val highlights = rememberOffMain(channels, emptyList()) {
        channels.filter { it.mediaKind == "movie" || it.mediaKind == "series_episode" }
            .sortedByDescending { it.rating?.toFloatOrNull() ?: 0f }
            .distinctBy { it.groupName ?: it.name }
            .take(8)
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("RECHERCHE • VOTRE CATALOGUE", color = Color(0xFFE9BE68),
                    fontSize = 10.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                Text("Que souhaitez-vous regarder ?", color = Color.White,
                    fontSize = 23.sp, fontWeight = FontWeight.Black)
            }
            Box(Modifier.size(46.dp),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Default.AutoAwesome, contentDescription = "ROKHOU AI",
                    tint = Color(0xFFE9BE68), modifier = Modifier.size(25.dp))
            }
        }
        Text("Recherchez films, séries et chaînes dans vos abonnements.",
            color = Muted, fontSize = 11.sp)
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, placeholder = { Text("Film, série, sport, acteur…") },
            leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFFE9BE68)) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        val speechIntent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ar-DZ")
                            putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "قل ماذا تريد أن تشاهد")
                        }
                        runCatching { speechLauncher.launch(speechIntent) }
                            .onFailure { android.widget.Toast.makeText(context, "التعرّف الصوتي غير متاح على هذا الجهاز", android.widget.Toast.LENGTH_SHORT).show() }
                    }) { Icon(Icons.Default.Mic, contentDescription = "البحث الصوتي", tint = Color(0xFFE9BE68)) }
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Effacer")
                    }
                }
            }
        )
        if (normalized.isBlank()) {
            Text("EXPLORER PAR GENRE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                suggestions.take(3).forEach { suggestion ->
                    AssistChip(onClick = { query = suggestion }, label = { Text(suggestion, fontSize = 10.sp) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                suggestions.drop(3).forEach { suggestion ->
                    AssistChip(onClick = { query = suggestion }, label = { Text(suggestion, fontSize = 10.sp) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("SÉLECTION DE VOTRE BIBLIOTHÈQUE", color = Color.White, fontWeight = FontWeight.Bold,
                    fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("${highlights.size} programmes", color = Muted, fontSize = 10.sp)
            }
            if (highlights.isEmpty()) {
                Text("Ajoutez un abonnement pour afficher des suggestions de votre catalogue.",
                    color = Muted, fontSize = 12.sp)
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(highlights, key = { "${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { channel ->
                        var highlightFocused by remember(channel.url) { mutableStateOf(false) }
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 70.dp)
                                .onFocusChanged { highlightFocused = it.isFocused }
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (highlightFocused) Color(0x442B7594) else Color(0x77101827))
                                .border(if (highlightFocused) 2.dp else 1.dp,
                                    if (highlightFocused) Color(0xFF65D2FF) else Color.White.copy(alpha = .08f),
                                    RoundedCornerShape(11.dp))
                                .clickable { onPlay(channel) }.focusable()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!channel.logo.isNullOrBlank()) AsyncImage(
                                model = channel.logo, contentDescription = channel.name,
                                modifier = Modifier.size(52.dp),
                                contentScale = ContentScale.Crop
                            ) else Icon(Icons.Default.Movie, contentDescription = null,
                                tint = Color(0xFFE9BE68), modifier = Modifier.size(42.dp))
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(channel.groupName ?: channel.name, color = Color.White,
                                    fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(channel.category, color = Muted, fontSize = 10.sp, maxLines = 1)
                                channel.rating?.let { Text("★ $it", color = Color(0xFFE9BE68), fontSize = 10.sp) }
                            }
                            Icon(Icons.Default.PlayCircle, contentDescription = "Lire",
                                tint = Color(0xFFE9BE68))
                        }
                    }
                }
            }
        } else {
            Text(when {
                results.isEmpty() -> "Aucun résultat. Essayez un autre terme ou un autre genre."
                else -> "${results.size} نتيجة من مكتبتك"
            }, color = Muted, fontSize = 12.sp)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                items(results, key = { "${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { channel ->
                    var resultFocused by remember(channel.url) { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 68.dp)
                            .onFocusChanged { resultFocused = it.isFocused }
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (resultFocused) Color(0x442B7594) else Color(0x77101827))
                            .border(if (resultFocused) 2.dp else 1.dp,
                                if (resultFocused) Color(0xFF65D2FF) else Color.White.copy(alpha = .08f),
                                RoundedCornerShape(11.dp))
                            .clickable { onPlay(channel) }.focusable()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!channel.logo.isNullOrBlank()) AsyncImage(
                            model = channel.logo, contentDescription = channel.name,
                            modifier = Modifier.size(48.dp),
                            contentScale = ContentScale.Crop
                        ) else Icon(
                            when (channel.mediaKind) {
                                "movie" -> Icons.Default.Movie
                                "series_episode" -> Icons.Default.Theaters
                                else -> Icons.Default.LiveTv
                            }, contentDescription = null, tint = Color(0xFFE9BE68),
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(channel.groupName ?: channel.name, color = Color.White,
                                fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(channel.category, color = Muted, fontSize = 10.sp, maxLines = 1)
                            if (channel.releaseYear != null || channel.rating != null)
                                Text(listOfNotNull(channel.releaseYear, channel.rating?.let { "★ $it" }).joinToString(" • "),
                                    color = Color(0xFFE9BE68), fontSize = 10.sp)
                        }
                        IconButton(onClick = { onToggleFavorite(channel) }) {
                            Icon(if (channel.url in favorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "المفضلة",
                                tint = if (channel.url in favorites) Pink else Muted)
                        }
                        IconButton(onClick = { onPlay(channel) }) {
                            Icon(Icons.Default.PlayCircle, contentDescription = "تشغيل", tint = Color(0xFFE9BE68))
                        }
                    }
                }
            }
        }
        Text("Résultats basés sur les contenus disponibles dans vos abonnements.",
            color = Muted, fontSize = 9.sp)
    }
}

@Composable
fun MediaCategoryPage(title: String, channels: List<TvChannel>, loading: Boolean, error: String?,
    favorites: Set<String>, onToggleFavorite: (TvChannel) -> Unit,
    onLoad: () -> Unit, onPlay: (TvChannel, List<TvChannel>) -> Unit,
    subscriptions: List<Subscription> = emptyList()) {
    var query by rememberSaveable(title) { mutableStateOf("") }
    var favoritesOnly by rememberSaveable(title) { mutableStateOf(false) }
    var genreFilter by rememberSaveable(title) { mutableStateOf("Tout") }
    var selectedItem by remember { mutableStateOf<TvChannel?>(null) }
    var seriesDetailsItem by remember { mutableStateOf<TvChannel?>(null) }
    var detailsChannel by remember { mutableStateOf<TvChannel?>(null) }
    var details by remember { mutableStateOf<MediaMetadata?>(null) }
    var detailsLoading by remember { mutableStateOf(false) }
    var detailsError by remember { mutableStateOf<String?>(null) }
    val detailsScope = rememberCoroutineScope()
    val context = LocalContext.current
    val isSeries = title == "Séries"
    val matching = rememberOffMain(listOf(channels, title), emptyList()) {
        channels.filter { channelMatchesSection(it, title) }
    }
    val displayItems = rememberOffMain(listOf(matching, isSeries), emptyList()) {
        if (isSeries) matching.groupBy { "${it.sourceId}:${it.groupId ?: it.groupName ?: it.name.substringBefore(" • ")}" }
            .values.mapNotNull { it.firstOrNull() } else matching
    }
    val genres = remember(matching) {
        matching.map { it.category.substringBefore(" • ").trim() }
            .filter { it.isNotBlank() }.distinct().take(10)
    }
    val visible = rememberOffMain(listOf(displayItems, query, favoritesOnly, favorites, genreFilter), emptyList()) {
        displayItems.filter { item ->
            (query.isBlank() || item.name.contains(query, true) ||
                (item.groupName ?: "").contains(query, true) || item.category.contains(query, true)) &&
                (genreFilter == "Tout" || item.category.substringBefore(" • ").trim() == genreFilter) &&
                (!favoritesOnly || item.url in favorites)
        }
    }
    val accent = sectionAccent(title)
    Column(Modifier.fillMaxSize()
        .padding(end = if (title == "Films" || title == "Séries") 78.dp else 0.dp),
        verticalArrangement = Arrangement.spacedBy(
            if (title == "Films" || title == "Séries") 4.dp else 12.dp
        )
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedTextField(value = query, onValueChange = { query = it },
                modifier = Modifier.weight(1f).height(44.dp),
                singleLine = true, shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent, unfocusedBorderColor = Color.White.copy(alpha = .16f),
                    focusedContainerColor = Color(0x55101827), unfocusedContainerColor = Color(0x33101827),
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    cursorColor = accent, focusedLabelColor = accent, unfocusedLabelColor = Muted
                ),
                placeholder = { Text(when (title) {
                    "Films" -> "Rechercher un film…"
                    "Séries" -> "Rechercher une série…"
                    "Sport" -> "Rechercher une chaîne ou un sport…"
                    "Jeunesse" -> "Rechercher un programme jeunesse…"
                    "Ramadan" -> "Rechercher dans les programmes…"
                    else -> "Rechercher…"
                }, color = Muted, fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp)) })
            IconButton(onClick = onLoad, enabled = !loading, modifier = Modifier.size(40.dp)
                .clip(RoundedCornerShape(10.dp)).background(Color(0x44101827))) {
                if (loading) CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp, color = accent)
                else Icon(Icons.Default.Refresh, contentDescription = "Actualiser", tint = accent, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = { favoritesOnly = !favoritesOnly }, modifier = Modifier.size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (favoritesOnly) accent.copy(alpha = .22f) else Color(0x44101827))) {
                Icon(if (favoritesOnly) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Afficher les favoris",
                    tint = if (favoritesOnly) Pink else accent, modifier = Modifier.size(18.dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                if (title == "Films" || title == "Séries") {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(title.uppercase(Locale.ROOT), color = accent, fontSize = 9.sp,
                            letterSpacing = 1.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                } else {
                    Text(when (title) {
                        "Sport" -> "SPORT • ACTION EN DIRECT"
                        "Jeunesse" -> "FAMILLE • UNIVERS JEUNESSE"
                        "Ramadan" -> "RAMADAN • PROGRAMMES CHOISIS"
                        else -> "ROKHOU • MÉDIATHÈQUE"
                    }, color = accent, fontSize = 9.sp,
                        letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(when (title) {
                        "Sport" -> "Toute l’action"
                        "Jeunesse" -> "Place à l’imagination"
                        "Ramadan" -> "Le rendez-vous du mois"
                        else -> title
                    }, color = Color.White, fontSize = 21.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("${matching.size} programmes disponibles", color = Muted,
                        fontSize = 10.sp, maxLines = 1)
                }
            }
            if (title != "Films" && title != "Séries") {
                TextButton(onClick = onLoad, enabled = !loading,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)) {
                    if (loading) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Default.Refresh, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Text(if (loading) "Chargement" else "Actualiser", color = accent, fontSize = 9.sp)
                }
            }
        }
        if ((title == "Films" || title == "Séries") && genres.isNotEmpty()) {
            LazyRow(
                Modifier.fillMaxWidth().height(34.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(listOf("Tout") + genres, key = { "genre:$it" }) { genre ->
                    val selectedGenre = genreFilter == genre
                    Box(
                        Modifier.clip(RoundedCornerShape(18.dp))
                            .background(if (selectedGenre) accent.copy(alpha = .24f) else Color(0x66101827))
                            .border(1.dp, if (selectedGenre) accent else Color.White.copy(alpha = .12f), RoundedCornerShape(18.dp))
                            .clickable { genreFilter = genre }.focusable()
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(genre, color = if (selectedGenre) Color.White else Muted,
                            fontSize = 9.sp, fontWeight = if (selectedGenre) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
        error?.let { Text(it, color = Pink, fontSize = 12.sp) }
        if (title != "Films" && title != "Séries" && channels.isEmpty() && !loading) {
            Text("Ajoutez une source puis actualisez le catalogue.", color = Muted)
        } else if (title != "Films" && title != "Séries" && visible.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(categoryIcon(title), contentDescription = null, tint = accent, modifier = Modifier.size(32.dp))
                Text(if (query.isBlank()) "Aucun contenu disponible dans cette rubrique." else "Aucun résultat pour cette recherche.",
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("Le contenu dépend des groupes et des données de votre fournisseur.", color = Muted, fontSize = 11.sp)
            }
        } else when (title) {
            "Films" -> {
                LaunchedEffect(visible) {
                    if (selectedItem == null || visible.none { it.url == selectedItem?.url }) {
                        selectedItem = visible.firstOrNull()
                    }
                }
                val film = selectedItem?.takeIf { chosen -> visible.any { it.url == chosen.url } }
                    ?: visible.firstOrNull()
                Column(Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    // New cinematic film detail stage: selected title and artwork stay visible
                    // beside the catalogue, while the Home screen remains untouched.
                    Row(Modifier.fillMaxWidth().height(164.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.horizontalGradient(
                            listOf(Color(0xFF17172B), Color(0xFF101827), Color(0xFF241B2C))
                        ))
                        .border(1.dp, accent.copy(alpha = .42f), RoundedCornerShape(16.dp))
                        .padding(9.dp),
                        horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        Box(Modifier.weight(.88f).fillMaxHeight()
                            .clip(RoundedCornerShape(11.dp)).background(Color.Black),
                            contentAlignment = Alignment.Center) {
                            if (!film?.logo.isNullOrBlank()) {
                                AsyncImage(model = film?.logo, contentDescription = film?.name,
                                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            } else {
                                Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                                    listOf(Color(0xFF34234B), Color(0xFF101827), Color(0xFF172B3C))
                                )), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Movie, null, tint = accent, modifier = Modifier.size(38.dp))
                                }
                            }
                            Box(Modifier.fillMaxSize().background(
                                Brush.verticalGradient(listOf(Color.Transparent, Color(0x88000000)))
                            ))
                            Text("APERÇU DU FILM", color = Color.White, fontSize = 8.sp,
                                fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp,
                                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp))
                        }
                        Column(Modifier.weight(1.12f).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalAlignment = Alignment.Start) {
                            Text("ROKHOU CINEMA  /  FILMS", color = accent, fontSize = 8.sp,
                                fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                            Text(film?.name ?: "Choisissez un film", color = Color.White,
                                fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2)
                            Text(listOfNotNull(film?.releaseYear, film?.rating?.let { "★ $it" })
                                .joinToString("  •  ").ifBlank { "Votre sélection cinéma" },
                                color = Color(0xFFD4D7E0), fontSize = 9.sp, maxLines = 1)
                            Spacer(Modifier.weight(1f))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Button(onClick = { film?.let { onPlay(it, matching) } },
                                    enabled = film != null,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 3.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accent, contentColor = Color(0xFF111522)
                                    )) {
                                    Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(14.dp))
                                    Text("Lire", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                                IconButton(onClick = { film?.let { onToggleFavorite(it) } },
                                    enabled = film != null, modifier = Modifier.size(34.dp)) {
                                    Icon(if (film != null && film.url in favorites)
                                        Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = "Ma liste",
                                        tint = if (film != null && film.url in favorites) Pink else Color.White,
                                        modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { film?.let { detailsChannel = it } },
                                    enabled = film != null, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.Info, contentDescription = "Détails du film",
                                        tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("TOUS LES FILMS", color = Color.White, fontSize = 11.sp,
                            letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text("${visible.size} titres", color = Muted, fontSize = 9.sp)
                    }
                    LazyRow(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 2.dp, end = 8.dp, top = 4.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(visible, key = { "film-carousel:${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { item ->
                            val activeFilm = film?.url == item.url
                            var posterFocused by remember(item.url) { mutableStateOf(false) }
                            Column(Modifier.width(126.dp).height(194.dp)
                                .onFocusChanged { focused ->
                                    posterFocused = focused.isFocused
                                    if (focused.isFocused) selectedItem = item
                                }
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xAA111827))
                                .border(if (activeFilm || posterFocused) 2.dp else 1.dp,
                                    if (posterFocused) Color(0xFF65D2FF) else if (activeFilm) accent
                                    else Color.White.copy(alpha = .10f), RoundedCornerShape(12.dp))
                                .clickable { selectedItem = item; detailsChannel = item }.focusable(),
                                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(Modifier.weight(1f).fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                                    if (!item.logo.isNullOrBlank()) {
                                        AsyncImage(model = item.logo, contentDescription = item.name,
                                            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    } else {
                                        Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                                            listOf(Color(0xFF292044), Color(0xFF101827))
                                        )), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Movie, null, tint = accent, modifier = Modifier.size(26.dp))
                                        }
                                    }
                                    Box(Modifier.align(Alignment.BottomEnd).padding(6.dp)
                                        .clip(CircleShape).background(Color(0xCC080D18)).padding(5.dp)) {
                                        Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    }
                                    if (item.releaseYear != null || item.rating != null) {
                                        Row(Modifier.align(Alignment.BottomStart).padding(5.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            item.releaseYear?.let { Text(it, color = Color.White, fontSize = 8.sp,
                                                modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xBB101827))
                                                    .padding(horizontal = 5.dp, vertical = 2.dp)) }
                                            item.rating?.let { Text("★ $it", color = Color(0xFFFFD36B), fontSize = 8.sp,
                                                modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xBB101827))
                                                    .padding(horizontal = 5.dp, vertical = 2.dp)) }
                                        }
                                    }
                                }
                                Text(item.name,
                                    color = if (activeFilm || posterFocused) Color(0xFF65D2FF) else Color.White,
                                    fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 29.dp).padding(horizontal = 5.dp))
                            }
                        }
                    }
                }
            }
            "Séries" -> {
                LaunchedEffect(visible) {
                    if (selectedItem == null || visible.none { it.url == selectedItem?.url }) {
                        selectedItem = visible.firstOrNull()
                    }
                }
                val activeSeries = selectedItem?.takeIf { chosen -> visible.any { it.url == chosen.url } }
                    ?: visible.firstOrNull()
                // Provider series and episode records may expose different grouping fields.
                // Compare every available identifier after normalizing accents and punctuation.
                val episodes = activeSeries?.let { seriesEpisodesFor(matching, it) }.orEmpty()
                val seasonEpisodes = episodes.groupBy { it.seasonNumber?.toString() ?: "1" }
                    .toSortedMap(compareBy { it.toIntOrNull() ?: 9999 })
                val seasonKeys = seasonEpisodes.keys.toList()
                var selectedSeason by remember(activeSeries?.url, seasonKeys) {
                    mutableStateOf(seasonKeys.firstOrNull() ?: "1")
                }
                val visibleSeasonEpisodes = seasonEpisodes[selectedSeason].orEmpty()
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (!activeSeries?.logo.isNullOrBlank()) {
                        AsyncImage(model = activeSeries?.logo, contentDescription = null,
                            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
                        Color(0xD9070B16), Color(0xA8070B16), Color(0xF5070B16)
                    ))))
                    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("SÉRIES  •  ${visible.size}", color = accent, fontSize = 10.sp,
                            letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                        if (activeSeries != null) {
                            Box(Modifier.fillMaxWidth().height(128.dp).clip(RoundedCornerShape(15.dp))) {
                                if (!activeSeries.logo.isNullOrBlank()) {
                                    AsyncImage(model = activeSeries.logo, contentDescription = activeSeries.name,
                                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                } else {
                                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                                        listOf(Color(0xFF34234B), Color(0xFF101827), Color(0xFF172B3C)))))
                                }
                                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(
                                    Color(0xF5070B16), Color(0xA8070B16), Color(0x25070B16)))))
                                Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.82f)
                                    .padding(start = 14.dp, top = 10.dp, bottom = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text("SÉRIE", color = accent,
                                        fontSize = 9.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                                    Text(activeSeries.groupName ?: activeSeries.name.substringBefore(" • "),
                                        color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                                    Text("${episodes.size} épisodes",
                                        color = Color(0xFFD4D7E0), fontSize = 10.sp, maxLines = 1)
                                    Button(onClick = { episodes.firstOrNull()?.let { onPlay(it, episodes) } },
                                        enabled = episodes.isNotEmpty(),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 3.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF111522))) {
                                        Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Épisodes", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("CHOISIR UNE SÉRIE", color = Color.White, fontSize = 10.sp,
                                    letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                Text("${visible.size} titres", color = Muted, fontSize = 9.sp)
                            }
                            LazyRow(
                                modifier = Modifier.fillMaxWidth().height(132.dp),
                                contentPadding = PaddingValues(start = 2.dp, end = 8.dp, top = 3.dp, bottom = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                items(visible, key = { "series-carousel:${it.sourceId}:${it.groupId ?: it.groupName ?: it.name}" }) { serie ->
                                    val selected = activeSeries.url == serie.url
                                    var posterFocused by remember(serie.url) { mutableStateOf(false) }
                                    Column(Modifier.width(94.dp).fillMaxHeight()
                                        .onFocusChanged { focused ->
                                            posterFocused = focused.isFocused
                                            if (focused.isFocused) selectedItem = serie
                                        }
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(Color(0xAA0D1220))
                                        .border(if (selected || posterFocused) 2.dp else 1.dp,
                                            if (posterFocused) Color(0xFF65D2FF) else if (selected) accent
                                            else Color.White.copy(alpha = .10f), RoundedCornerShape(9.dp))
                                        .clickable { selectedItem = serie; seriesDetailsItem = serie }.focusable(),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Box(Modifier.weight(1f).fillMaxWidth()
                                            .clip(RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
                                            if (!serie.logo.isNullOrBlank()) {
                                                AsyncImage(model = serie.logo, contentDescription = serie.groupName ?: serie.name,
                                                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                            } else {
                                                Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                                                    listOf(Color(0xFF292044), Color(0xFF101827)))),
                                                    contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Default.Theaters, null, tint = accent, modifier = Modifier.size(22.dp))
                                                }
                                            }
                                        }
                                        Text(serie.groupName ?: serie.name.substringBefore(" • "),
                                            color = if (selected || posterFocused) Color(0xFF65D2FF) else Color.White,
                                            fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 25.dp).padding(horizontal = 3.dp))
                                    }
                                }
                            }
                            if (seasonKeys.isNotEmpty()) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("SAISONS", color = accent, fontSize = 10.sp,
                                        letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.weight(1f))
                                    Text("${visibleSeasonEpisodes.size} épisodes", color = Muted, fontSize = 9.sp)
                                }
                                LazyRow(Modifier.fillMaxWidth().height(36.dp),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    items(seasonKeys, key = { "season:$it" }) { season ->
                                        var seasonFocused by remember(season, activeSeries?.url) {
                                            mutableStateOf(false)
                                        }
                                        Box(Modifier.clip(RoundedCornerShape(18.dp))
                                            .background(if (selectedSeason == season) accent.copy(alpha = .24f)
                                                else Color(0x66101827))
                                            .border(if (selectedSeason == season || seasonFocused) 1.5.dp else 1.dp,
                                                if (seasonFocused) Color(0xFF65D2FF)
                                                else if (selectedSeason == season) accent
                                                else Color(0x553A91B8), RoundedCornerShape(18.dp))
                                            .onFocusChanged { seasonFocused = it.isFocused }
                                            .clickable { selectedSeason = season }.focusable()
                                            .padding(horizontal = 13.dp, vertical = 7.dp)) {
                                            Text("SAISON $season", color = if (selectedSeason == season)
                                                Color.White else Color(0xFFD4D7E0), fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("ÉPISODES • ${visibleSeasonEpisodes.size}", color = accent, fontSize = 10.sp,
                                    letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                Text("Lire", color = Muted, fontSize = 10.sp)
                            }
                            LazyRow(Modifier.fillMaxWidth().height(62.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(visibleSeasonEpisodes, key = { "episode:${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { episode ->
                                    var episodeFocused by remember(episode.url) { mutableStateOf(false) }
                                    Row(Modifier.width(220.dp).fillMaxHeight()
                                        .onFocusChanged { episodeFocused = it.isFocused }
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (episodeFocused) Color(0x663A91B8) else Color(0x66101827))
                                        .border(if (episodeFocused) 2.dp else 1.dp,
                                            if (episodeFocused) Color(0xFF65D2FF) else Color(0x553A91B8),
                                            RoundedCornerShape(9.dp))
                                        .clickable { onPlay(episode, episodes) }.focusable()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.PlayCircle, null,
                                            tint = if (episodeFocused) Color(0xFF65D2FF) else accent,
                                            modifier = Modifier.size(24.dp))
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(episode.episodeTitle ?: episode.name.substringAfter(" • ", episode.name),
                                                color = Color.White, fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold, maxLines = 2)
                                            Text("S${episode.seasonNumber ?: "1"} • ${episode.category}", color = Muted, fontSize = 9.sp, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            "Sport" -> {
                LaunchedEffect(visible) {
                    if (selectedItem == null || visible.none { it.url == selectedItem?.url }) selectedItem = visible.firstOrNull()
                }
                val sportChannel = selectedItem?.takeIf { chosen -> visible.any { it.url == chosen.url } } ?: visible.firstOrNull()
                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SPORT • CHAÎNES DISPONIBLES", color = accent, fontSize = 10.sp,
                        letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                    Box(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(13.dp))) {
                        Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                            listOf(Color(0xFF192C40), Color(0xFF101827), Color(0xFF30203E)))))
                        if (!sportChannel?.logo.isNullOrBlank()) {
                            AsyncImage(model = sportChannel?.logo, contentDescription = sportChannel?.name,
                                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.38f),
                                contentScale = ContentScale.Fit)
                        }
                        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(
                            Color(0xEE0B1220), Color(0xAA0B1220), Color(0x220B1220)))))
                        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.75f).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("SÉLECTION SPORTIVE • LIVE", color = accent, fontSize = 9.sp,
                                letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
                            Text(sportChannel?.name ?: "Choisissez une chaîne",
                                color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(sportChannel?.category ?: "${visible.size} chaînes disponibles",
                                color = Color(0xFFD4D7E0), fontSize = 10.sp, maxLines = 1)
                            Button(onClick = { sportChannel?.let { onPlay(it, visible) } }, enabled = sportChannel != null,
                                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 2.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF111522))) {
                                Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Regarder", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Text("CHAÎNES • ${visible.size}", color = Color.White, fontSize = 10.sp,
                        letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        contentPadding = PaddingValues(bottom = 10.dp)) {
                        items(visible, key = { "sport:${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { channel ->
                            val active = sportChannel?.url == channel.url
                            var sportFocused by remember(channel.url) { mutableStateOf(false) }
                            Row(Modifier.fillMaxWidth().heightIn(min = 62.dp)
                                .onFocusChanged {
                                    sportFocused = it.isFocused
                                    if (it.isFocused) selectedItem = channel
                                }
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active || sportFocused) Color(0x442B7594) else Color(0x77101827))
                                .border(if (sportFocused) 2.dp else if (active) 1.dp else 0.dp,
                                    if (sportFocused) Color(0xFF65D2FF) else accent.copy(alpha = .55f),
                                    RoundedCornerShape(10.dp))
                                .clickable { selectedItem = channel }.focusable()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF20243A)), contentAlignment = Alignment.Center) {
                                    if (!channel.logo.isNullOrBlank()) AsyncImage(model = channel.logo,
                                        contentDescription = channel.name, modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Fit)
                                    else Icon(Icons.Default.SportsSoccer, null, tint = accent, modifier = Modifier.size(25.dp))
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(channel.name, color = Color.White, fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold, maxLines = 1)
                                    Text(channel.category, color = Muted, fontSize = 9.sp, maxLines = 1)
                                }
                                Text("LIVE", color = Color(0xFFFF6578), fontSize = 9.sp, fontWeight = FontWeight.Black)
                                Icon(Icons.Default.ChevronRight, null, tint = accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            "Jeunesse", "Documentaires" -> {
                Text(if (title == "Jeunesse") "DÉCOUVRIR • APPRENDRE • S’AMUSER"
                    else "DOCUMENTAIRES • EXPLORER LE MONDE", color = accent, fontSize = 10.sp,
                    letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 116.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 2.dp, end = 4.dp, top = 5.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visible, key = { "${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { channel ->
                        var posterFocused by remember(channel.url) { mutableStateOf(false) }
                        Column(Modifier.fillMaxWidth().height(194.dp)
                            .onFocusChanged { state ->
                                posterFocused = state.isFocused
                            }
                            .clip(RoundedCornerShape(9.dp)).background(Color(0xAA0D1220))
                            .clickable { onPlay(channel, visible) }.focusable(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center) {
                                if (!channel.logo.isNullOrBlank()) {
                                    AsyncImage(model = channel.logo, contentDescription = channel.name,
                                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                } else {
                                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                                        listOf(Color(0xFF292044), Color(0xFF101827)))),
                                        contentAlignment = Alignment.Center) {
                                        Icon(if (title == "Jeunesse") Icons.Default.ChildCare else Icons.Default.Public,
                                            contentDescription = null, tint = accent, modifier = Modifier.size(34.dp))
                                    }
                                }
                                if (posterFocused) Box(Modifier.fillMaxSize().border(3.dp,
                                    Color(0xFF65D2FF), RoundedCornerShape(8.dp)))
                                Box(Modifier.align(Alignment.BottomEnd).padding(5.dp)
                                    .clip(RoundedCornerShape(5.dp)).background(Color(0xCC080D18))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)) {
                                    Text("▶", color = accent, fontSize = 9.sp)
                                }
                            }
                            Text(channel.name, color = if (posterFocused) Color(0xFF65D2FF) else Color.White,
                                fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp).padding(horizontal = 3.dp))
                        }
                    }
                }
            }
            "Ramadan" -> {
                IslamicOrnamentBanner(
                    title = "رمضان كريم",
                    subtitle = "أجواء إيمانية • تلاوات • محاضرات • برامج هادفة",
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Mosque, contentDescription = null, tint = accent, modifier = Modifier.size(23.dp))
                    Spacer(Modifier.width(9.dp))
                    Text("PROGRAMMES DU RAMADAN", color = accent, fontSize = 10.sp,
                        letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text("☾  ۞  ✦", color = Color(0xFFE7C66A), fontSize = 16.sp)
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 10.dp)) {
                    items(visible, key = { "ramadan:${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { channel ->
                        var ramadanFocused by remember(channel.url) { mutableStateOf(false) }
                        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp)
                            .onFocusChanged { ramadanFocused = it.isFocused }
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (ramadanFocused) Color(0x663D674D) else Color(0x77112320))
                            .border(if (ramadanFocused) 2.dp else 1.dp,
                                if (ramadanFocused) Color(0xFFE7C66A) else Color(0x55D9B86C),
                                RoundedCornerShape(12.dp))
                            .clickable { onPlay(channel, visible) }.focusable()
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            Box(Modifier.size(50.dp).clip(RoundedCornerShape(9.dp))
                                .background(Color(0x442D493B)), contentAlignment = Alignment.Center) {
                                if (!channel.logo.isNullOrBlank()) {
                                    AsyncImage(model = channel.logo, contentDescription = channel.name,
                                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                } else Text("۞", color = Color(0xFFE7C66A), fontSize = 25.sp)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(channel.name, color = Color.White, fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text(channel.category, color = Color(0xFFB9D0C1), fontSize = 10.sp, maxLines = 1)
                            }
                            Icon(Icons.Default.PlayCircle, contentDescription = "Lire",
                                tint = Color(0xFFE7C66A), modifier = Modifier.size(23.dp))
                        }
                    }
                }
            }
            "Explorer" -> {
                val featuredExplore = visible.firstOrNull()
                Box(Modifier.fillMaxWidth().height(126.dp).clip(RoundedCornerShape(13.dp))) {
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                        listOf(Color(0xFF1A3850), Color(0xFF17172D), Color(0xFF34203F)))))
                    if (!featuredExplore?.logo.isNullOrBlank()) {
                        AsyncImage(model = featuredExplore?.logo, contentDescription = featuredExplore?.name,
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.48f),
                            contentScale = ContentScale.Crop)
                    }
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(
                        Color(0xF5070B16), Color(0xB8070B16), Color(0x18070B16)))))
                    Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.78f).padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("ROKHOU • EXPLORER", color = accent, fontSize = 9.sp,
                            letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                        Text("De nouvelles découvertes", color = Color.White, fontSize = 17.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1)
                        Text("${visible.size} contenus à découvrir", color = Color(0xFFD4D7E0),
                            fontSize = 10.sp, maxLines = 1)
                    }
                }
                Text("À DÉCOUVRIR", color = accent, fontSize = 10.sp,
                    letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 116.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 2.dp, end = 4.dp, top = 6.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visible, key = { "explore:${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { item ->
                        var exploreFocused by remember(item.url) { mutableStateOf(false) }
                        Column(Modifier.fillMaxWidth().height(194.dp)
                            .onFocusChanged { exploreFocused = it.isFocused }
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (exploreFocused) Color(0x442B7594) else Color(0xAA0D1220))
                            .border(if (exploreFocused) 2.dp else 1.dp,
                                if (exploreFocused) Color(0xFF65D2FF) else Color.White.copy(alpha = .08f),
                                RoundedCornerShape(10.dp))
                            .clickable { onPlay(item, visible) }.focusable()
                            .padding(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(Modifier.weight(1f).fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(Brush.linearGradient(listOf(Color(0xFF292044), Color(0xFF101827)))),
                                contentAlignment = Alignment.Center) {
                                if (!item.logo.isNullOrBlank()) {
                                    AsyncImage(model = item.logo, contentDescription = item.name,
                                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                } else Icon(Icons.Default.Explore, contentDescription = null,
                                    tint = accent, modifier = Modifier.size(34.dp))
                                Icon(Icons.Default.PlayCircle, contentDescription = null,
                                    tint = Color.White, modifier = Modifier.align(Alignment.BottomEnd)
                                        .padding(6.dp).size(20.dp))
                            }
                            Text(item.name, color = if (exploreFocused) Color(0xFF65D2FF) else Color.White,
                                fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp).padding(horizontal = 3.dp))
                            Text(item.category, color = Muted, fontSize = 9.sp, maxLines = 1,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 3.dp))
                        }
                    }
                }
            }
            "Musique" -> {
                val featuredAudio = visible.firstOrNull()
                Box(Modifier.fillMaxWidth().height(118.dp).clip(RoundedCornerShape(13.dp))) {
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                        listOf(Color(0xFF30234B), Color(0xFF15182D), Color(0xFF102C38)))))
                    if (!featuredAudio?.logo.isNullOrBlank()) {
                        AsyncImage(model = featuredAudio?.logo, contentDescription = featuredAudio?.name,
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.38f),
                            contentScale = ContentScale.Fit)
                    } else {
                        Icon(Icons.Default.Headphones, null, tint = accent,
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 24.dp).size(58.dp))
                    }
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(
                        Color(0xF5070B16), Color(0xA8070B16), Color(0x18070B16)))))
                    Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.78f).padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("ROKHOU • AUDIO", color = accent, fontSize = 9.sp,
                            letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                        Text("Votre univers musical", color = Color.White, fontSize = 17.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1)
                        Text("${visible.size} radios et contenus audio", color = Color(0xFFD4D7E0),
                            fontSize = 10.sp, maxLines = 1)
                    }
                }
                Text("RADIO • MUSIQUE • AUDIO", color = accent, fontSize = 10.sp,
                    letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                LazyColumn(Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    contentPadding = PaddingValues(bottom = 10.dp)) {
                    items(visible, key = { "audio:${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { channel ->
                        var audioFocused by remember(channel.url) { mutableStateOf(false) }
                        Row(Modifier.fillMaxWidth().heightIn(min = 66.dp)
                            .onFocusChanged { audioFocused = it.isFocused }
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (audioFocused) Color(0x442B7594) else Color(0x66101827))
                            .border(if (audioFocused) 2.dp else 1.dp,
                                if (audioFocused) Color(0xFF65D2FF) else Color.White.copy(alpha = .08f),
                                RoundedCornerShape(11.dp))
                            .clickable { onPlay(channel, visible) }.focusable()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(9.dp))
                                .background(Color(0xFF20243A)), contentAlignment = Alignment.Center) {
                                if (!channel.logo.isNullOrBlank()) {
                                    AsyncImage(model = channel.logo, contentDescription = channel.name,
                                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                } else {
                                    Icon(Icons.Default.Headphones, contentDescription = null,
                                        tint = accent, modifier = Modifier.size(25.dp))
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(channel.name, color = Color.White, fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text(channel.category, color = Muted, fontSize = 10.sp, maxLines = 1)
                            }
                            IconButton(onClick = { onToggleFavorite(channel) }, modifier = Modifier.size(36.dp)) {
                                Icon(if (channel.url in favorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Ajouter aux favoris",
                                    tint = if (channel.url in favorites) Pink else Muted,
                                    modifier = Modifier.size(18.dp))
                            }
                            Icon(Icons.Default.PlayCircle, contentDescription = "Écouter",
                                tint = accent, modifier = Modifier.size(25.dp))
                        }
                    }
                }
            }
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(visible, key = { "${it.sourceId}:${it.url}:${it.contentId ?: it.name}" }) { channel ->
                    Row(Modifier.fillMaxWidth().clickable { onPlay(channel, visible) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (!channel.logo.isNullOrBlank()) {
                            AsyncImage(model = channel.logo, contentDescription = channel.name,
                                modifier = Modifier.size(width = 76.dp, height = 54.dp),
                                contentScale = ContentScale.Crop)
                        } else {
                            Icon(if (title == "Musique") Icons.Default.Headphones else Icons.Default.Article,
                                contentDescription = null, tint = accent, modifier = Modifier.size(34.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(channel.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2)
                            Text(channel.category, color = Muted, fontSize = 10.sp, maxLines = 1)
                        }
                        IconButton(onClick = { onToggleFavorite(channel) }) {
                            Icon(if (channel.url in favorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Ajouter aux favoris",
                                tint = if (channel.url in favorites) Pink else Muted)
                        }
                        IconButton(onClick = { onPlay(channel, visible) }) {
                            Icon(Icons.Default.PlayCircle, contentDescription = "Lire", tint = accent)
                        }
                    }
                }
            }
        }
        detailsChannel?.let { film ->
            AlertDialog(
                onDismissRequest = { detailsChannel = null },
                title = { Text(details?.title ?: film.name) },
                text = {
                    Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        val poster = details?.backdropUrl ?: film.logo
                        if (!poster.isNullOrBlank()) AsyncImage(model = poster, contentDescription = film.name,
                            modifier = Modifier.fillMaxWidth().height(150.dp),
                            contentScale = ContentScale.Crop)
                        if (detailsLoading) CircularProgressIndicator()
                        detailsError?.let { Text(it, color = Muted, fontSize = 10.sp) }
                        details?.let { info ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                info.year?.let { Text(it, color = Muted, fontSize = 11.sp) }
                                info.rating?.let { Text("★ $it", color = accent, fontSize = 11.sp) }
                                if (info.duration.isNotBlank()) Text(info.duration, color = Muted, fontSize = 11.sp)
                            }
                            if (info.genre.isNotBlank()) Text("النوع: ${info.genre}", color = Color.White, fontSize = 11.sp)
                            if (info.country.isNotBlank()) Text("البلد: ${info.country}", color = Muted, fontSize = 11.sp)
                            if (info.director.isNotBlank()) Text("المخرج: ${info.director}", color = Color.White, fontSize = 12.sp)
                            if (info.synopsis.isNotBlank()) Text(info.synopsis, color = Color(0xFFD4D9E5), fontSize = 12.sp)
                            if (info.cast.isNotEmpty()) {
                                Text("الممثلون", color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(info.cast.joinToString(" • "), color = Color.White, fontSize = 11.sp)
                            }
                            if (!info.trailerUrl.isNullOrBlank()) TextButton(onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(
                                    if (info.trailerUrl.startsWith("http", true)) info.trailerUrl
                                    else "https://www.youtube.com/watch?v=${info.trailerUrl}"
                                ))) }
                            }) { Text("مشاهدة الإعلان الترويجي") }
                        }
                    }
                },
                confirmButton = { Button(onClick = { detailsChannel?.let { onPlay(it, matching) }; detailsChannel = null }) { Text("مشاهدة الفيلم") } },
                dismissButton = { TextButton(onClick = { detailsChannel = null }) { Text("إغلاق") } }
            )
        }

        seriesDetailsItem?.let { item ->
            val seriesKeys = listOfNotNull(item.groupId, item.groupName,
                item.name.substringBefore(" • ").takeIf { it != item.name })
                .map(::normalizeCountryText).filter(String::isNotBlank).toSet()
            val episodes = if (isSeries) matching.filter { episode ->
                if (episode.sourceId != item.sourceId) false else {
                    val episodeKeys = listOfNotNull(episode.groupId, episode.groupName,
                        episode.name.substringBefore(" • ").takeIf { it != episode.name })
                        .map(::normalizeCountryText).filter(String::isNotBlank).toSet()
                    seriesKeys.any { it in episodeKeys } ||
                        (seriesKeys.isEmpty() && normalizeCountryText(episode.name.substringBefore(" • ")) ==
                            normalizeCountryText(item.name.substringBefore(" • ")))
                }
            }.distinctBy { it.url }.sortedWith(
                compareBy<TvChannel>({ it.seasonNumber?.toIntOrNull() ?: 9999 }, { it.name }))
            else listOf(item)
            AlertDialog(
                onDismissRequest = { seriesDetailsItem = null },
                title = { Text(if (isSeries) item.groupName ?: item.name.substringBefore(" • ") else item.name) },
                text = {
                    Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        if (!item.logo.isNullOrBlank()) AsyncImage(model = item.logo, contentDescription = item.groupName ?: item.name,
                            modifier = Modifier.fillMaxWidth().height(160.dp), contentScale = ContentScale.Crop)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            item.releaseYear?.let { Text(it, color = Muted, fontSize = 11.sp) }
                            item.rating?.let { Text("★ $it", color = accent, fontSize = 11.sp) }
                        }
                        if (item.synopsis.isNotBlank()) Text(item.synopsis, color = Color.White, fontSize = 12.sp)
                        if (isSeries) {
                            Text("${episodes.size} épisodes disponibles", color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            episodes.groupBy { it.seasonNumber ?: "1" }.toList().sortedBy { it.first.toIntOrNull() ?: 9999 }
                                .forEach { (season, seasonItems) ->
                                    Text("SAISON $season", color = accent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    seasonItems.forEachIndexed { index, episode ->
                                        Row(Modifier.fillMaxWidth().clickable { seriesDetailsItem = null; onPlay(episode, episodes) }
                                            .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text((index + 1).toString().padStart(2, '0'), color = accent, modifier = Modifier.width(34.dp))
                                            Text(episode.episodeTitle ?: episode.name.substringAfter(" • ", episode.name),
                                                color = Color.White, modifier = Modifier.weight(1f), fontSize = 12.sp)
                                            Icon(Icons.Default.PlayArrow, contentDescription = "Lire l’épisode", tint = accent)
                                        }
                                    }
                                }
                        }
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { onToggleFavorite(item) }) {
                            Icon(if (item.url in favorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = null, tint = if (item.url in favorites) Pink else accent)
                            Text(if (item.url in favorites) "إزالة من المفضلة" else "إضافة للمفضلة")
                        }
                        if (!isSeries) Button(onClick = { selectedItem = null; onPlay(item, matching) }) { Text("Lire maintenant") }
                        else TextButton(onClick = { seriesDetailsItem = null }) { Text("Fermer") }
                    }
                },
                dismissButton = { if (!isSeries) TextButton(onClick = { selectedItem = null }) { Text("Fermer") } }
            )
        }
    }
}

@Composable
private fun IslamicOrnamentBanner(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(20.dp))
        .background(Brush.verticalGradient(listOf(Color(0xDD174638), Color(0xBB10291F), Color(0xAA3A2A19))))
        .border(1.dp, Color(0x88D9B86C), RoundedCornerShape(20.dp))
        .padding(horizontal = 18.dp, vertical = 14.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("۞  ❈  ☾  ❈  ۞", color = Color(0xFFE7C66A), fontSize = 18.sp, letterSpacing = 4.sp)
            Text(title, color = Color(0xFFFFE8B0), fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFFD5E4D8), fontSize = 10.sp)
            Text("✦  ━━━━━━━━━  ۞  ━━━━━━━━━  ✦", color = Color(0x99E7C66A), fontSize = 10.sp)
        }
    }
}

@Composable
fun QuranHubPage(openSection: (String) -> Unit) {
    val items = listOf(
        Triple("قارئ القرآن الكريم", "استمع إلى التلاوات القرآنية", Icons.Default.Headphones),
        Triple("المصحف الشريف", "تصفح سور وآيات القرآن الكريم", Icons.Default.MenuBook),
        Triple("مواقيت الصلاة", "تابع أوقات الصلاة حسب مدينتك", Icons.Default.Schedule),
        Triple("الأذكار", "أذكار الصباح والمساء والتسبيح", Icons.Default.Favorite),
        Triple("التفسير والترجمة", "تدبّر الآيات مع تفسير ميسّر وترجمة فرنسية", Icons.Default.MenuBook),
        Triple("ختمة وورد يومي", "حدّد وردك اليومي وتابع تقدّم الختمة", Icons.Default.MenuBook)
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        IslamicOrnamentBanner(
            title = "القرآن الكريم",
            subtitle = "نورٌ وهداية • تلاوة • تدبّر • أذكار",
            modifier = Modifier.fillMaxWidth()
        )
        Text("وَاذْكُر رَبَّكَ كَثِيرًا", color = Color(0xFFE7C66A), fontSize = 12.sp)
        Text("القرآن الكريم والأذكار", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black)
        Text("التلاوة والمصحف ومواقيت الصلاة", color = Color(0xFFC5D8CB), fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        items.forEachIndexed { index, item ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xBB123B31), Color(0x77503A20))))
                .border(1.dp, Color(0x55D9B86C), RoundedCornerShape(15.dp))
                .clickable { openSection(item.first) }.focusable().padding(horizontal = 15.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("۞", color = Color(0xFFE7C66A), fontSize = 23.sp, modifier = Modifier.width(38.dp))
                Icon(item.third, contentDescription = item.first, tint = Color(0xFFE7C66A), modifier = Modifier.size(25.dp))
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.first, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(item.second, color = Color(0xFFC5D8CB), fontSize = 10.sp)
                }
                Icon(Icons.Default.ArrowForward, contentDescription = "فتح", tint = Color(0xFFE7C66A))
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
    val context = LocalContext.current
    val quranPrefs = remember(context) {
        context.getSharedPreferences("rokhou_quran", android.content.Context.MODE_PRIVATE)
    }
    var surahs by remember { mutableStateOf<List<QuranSurah>>(emptyList()) }
    var selectedSurah by remember { mutableStateOf<QuranSurah?>(null) }
    var ayahs by remember { mutableStateOf<List<QuranAyah>>(emptyList()) }
    var prayerTimes by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var studyAyahs by remember { mutableStateOf<List<QuranStudyAyah>>(emptyList()) }
    var dailyGoal by rememberSaveable { mutableIntStateOf(quranPrefs.getInt("daily_goal_pages", 10).coerceIn(1, 100)) }
    var dailyDone by rememberSaveable { mutableIntStateOf(quranPrefs.getInt("daily_done_pages", 0)) }
    var khatmaPages by rememberSaveable { mutableIntStateOf(quranPrefs.getInt("khatma_pages", 0).coerceIn(0, 604)) }
    var city by rememberSaveable { mutableStateOf(quranPrefs.getString("prayer_city", "الخروب") ?: "الخروب") }
    var azkarCount by rememberSaveable { mutableIntStateOf(quranPrefs.getInt("tasbih_count", 0)) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var fontSize by rememberSaveable { mutableIntStateOf(quranPrefs.getInt("mushaf_font_size", 22).coerceIn(18, 34)) }
    var bookmarkedAyahs by remember {
        mutableStateOf(quranPrefs.getStringSet("bookmarked_ayahs", emptySet())?.toSet() ?: emptySet())
    }
    var favoriteSurahs by remember {
        mutableStateOf(quranPrefs.getStringSet("favorite_surahs", emptySet())?.toSet() ?: emptySet())
    }
    val todayKey = remember { SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) }
    val savedDay = quranPrefs.getString("daily_day_key", "") ?: ""
    LaunchedEffect(todayKey, savedDay) { if (savedDay != todayKey) dailyDone = 0 }
    val lastSurahNumber = quranPrefs.getInt("last_surah_number", 0)
    val lastAyahNumber = quranPrefs.getInt("last_ayah_number", 1)
    val scope = rememberCoroutineScope()
    val accentGold = Color(0xFFE7C66A)
    val emerald = Color(0xFF9ED6A5)

    fun toggleBookmark(surah: QuranSurah, ayah: QuranAyah) {
        val key = "${surah.number}:${ayah.number}"
        val updated = if (key in bookmarkedAyahs) bookmarkedAyahs - key else bookmarkedAyahs + key
        bookmarkedAyahs = updated
        quranPrefs.edit().putStringSet("bookmarked_ayahs", updated).apply()
    }

    fun openSurah(surah: QuranSurah) {
        scope.launch {
            selectedSurah = surah
            loading = true
            error = null
            searchQuery = ""
            quranPrefs.edit().putInt("last_surah_number", surah.number).putInt("last_ayah_number", 1).apply()
            runCatching { QuranRepository.ayahs(surah.number) }
                .onSuccess { ayahs = it }
                .onFailure { error = it.message ?: "تعذر تحميل الآيات" }
            loading = false
        }
    }

    LaunchedEffect(section) {
        if (section == "قارئ القرآن الكريم" || section == "المصحف الشريف" || section == "التفسير والترجمة") {
            loading = true
            error = null
            runCatching { QuranRepository.surahs() }
                .onSuccess { surahs = it }
                .onFailure { error = it.message ?: "تعذر تحميل السور" }
            loading = false
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(section, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f))
            TextButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = null); Text("رجوع") }
        }
        error?.let { Text(it, color = Pink, fontSize = 12.sp) }
        when (section) {
            "قارئ القرآن الكريم", "المصحف الشريف", "التفسير والترجمة" -> {
                if (selectedSurah == null) {
                    Text(
                        when (section) {
                            "قارئ القرآن الكريم" -> "اختر سورة للاستماع بالتلاوة"
                            "التفسير والترجمة" -> "اختر سورة لعرض التفسير الميسّر والترجمة الفرنسية"
                            else -> "المصحف الشريف • ابحث واحفظ موضع قراءتك"
                        },
                        color = Color(0xFFD5E4D8), fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = searchQuery, onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("ابحث عن سورة") },
                        placeholder = { Text("اسم السورة…") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = accentGold) }
                    )
                    if (section == "المصحف الشريف" && lastSurahNumber > 0) {
                        val lastSurah = surahs.firstOrNull { it.number == lastSurahNumber }
                        if (lastSurah != null) {
                            TextButton(onClick = { openSurah(lastSurah) }) {
                                Icon(Icons.Default.Bookmark, contentDescription = null, tint = accentGold)
                                Text("متابعة القراءة • ${lastSurah.name} • الآية $lastAyahNumber")
                            }
                        }
                    }
                    if (section == "المصحف الشريف" && favoriteSurahs.isNotEmpty()) {
                        Text("السور المفضلة: ${favoriteSurahs.size}", color = accentGold, fontSize = 11.sp)
                    }
                    if (loading) CircularProgressIndicator(color = accentGold)
                    val filteredSurahs = surahs.filter {
                        it.name.contains(searchQuery.trim(), true) ||
                            it.englishName.contains(searchQuery.trim(), true) ||
                            it.number.toString() == searchQuery.trim()
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(filteredSurahs, key = { it.number }) { surah ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                    .background(Brush.horizontalGradient(listOf(Color(0xAA123B31), Color(0x66503C20))))
                                    .border(1.dp, Color(0x55D9B86C), RoundedCornerShape(14.dp))
                                    .clickable {
                                        if (section == "قارئ القرآن الكريم") onPlayAudio(surah)
                                        else if (section == "المصحف الشريف") openSurah(surah)
                                        else scope.launch {
                                            selectedSurah = surah
                                            loading = true
                                            error = null
                                            runCatching { QuranRepository.tafsirAndTranslation(surah.number) }
                                                .onSuccess { studyAyahs = it }
                                                .onFailure { error = it.message ?: "تعذر تحميل التفسير والترجمة" }
                                            loading = false
                                        }
                                    }.padding(horizontal = 13.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(surah.number.toString(), color = accentGold, modifier = Modifier.width(34.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(surah.name, color = Color.White, fontWeight = FontWeight.Bold)
                                    Text(surah.englishName + " • " + surah.ayahCount + " آية",
                                        color = Color(0xFFC5D8CB), fontSize = 11.sp)
                                }
                                if (section == "المصحف الشريف") {
                                    IconButton(onClick = {
                                        val key = surah.number.toString()
                                        favoriteSurahs = if (key in favoriteSurahs) favoriteSurahs - key else favoriteSurahs + key
                                        quranPrefs.edit().putStringSet("favorite_surahs", favoriteSurahs).apply()
                                    }) {
                                        Icon(if (surah.number.toString() in favoriteSurahs) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                            contentDescription = "المفضلة", tint = accentGold)
                                    }
                                }
                                Icon(if (section == "قارئ القرآن الكريم") Icons.Default.PlayCircle else Icons.Default.ChevronRight,
                                    contentDescription = null, tint = accentGold)
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { selectedSurah = null; ayahs = emptyList(); searchQuery = "" }) {
                            Text("كل السور")
                        }
                        Text(selectedSurah!!.name, color = accentGold, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { fontSize = (fontSize - 2).coerceAtLeast(18); quranPrefs.edit().putInt("mushaf_font_size", fontSize).apply() }) {
                            Icon(Icons.Default.TextDecrease, contentDescription = "تصغير الخط", tint = accentGold)
                        }
                        Text("${fontSize}sp", color = Color(0xFFC5D8CB), fontSize = 10.sp)
                        IconButton(onClick = { fontSize = (fontSize + 2).coerceAtMost(34); quranPrefs.edit().putInt("mushaf_font_size", fontSize).apply() }) {
                            Icon(Icons.Default.TextIncrease, contentDescription = "تكبير الخط", tint = accentGold)
                        }
                    }
                    Text("اضغط على الآية لحفظها في العلامات المرجعية", color = Color(0xFFC5D8CB), fontSize = 10.sp)
                    if (section == "التفسير والترجمة") {
                        if (loading) CircularProgressIndicator(color = accentGold)
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(studyAyahs, key = { it.number }) { item ->
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                    .background(Color(0x66133B30))
                                    .border(1.dp, Color(0x55D9B86C), RoundedCornerShape(14.dp))
                                    .padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("الآية ${item.number}", color = accentGold, fontWeight = FontWeight.Bold)
                                    Text(item.arabic, color = Color.White, fontSize = 21.sp, lineHeight = 34.sp)
                                    Text("التفسير الميسّر", color = accentGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(item.tafsir, color = Color(0xFFE6E9DD), fontSize = 14.sp, lineHeight = 23.sp)
                                    Text("Traduction française", color = emerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(item.translation, color = Color(0xFFD5E4D8), fontSize = 13.sp, lineHeight = 21.sp)
                                }
                            }
                        }
                    } else {
                    if (bookmarkedAyahs.isNotEmpty()) {
                        Text("الآيات المحفوظة: ${bookmarkedAyahs.size}", color = accentGold, fontSize = 11.sp)
                    }
                    if (loading) CircularProgressIndicator(color = accentGold)
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ayahs, key = { it.number }) { ayah ->
                            val key = "${selectedSurah!!.number}:${ayah.number}"
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(Color(0x66133B30))
                                .border(1.dp, if (key in bookmarkedAyahs) accentGold.copy(alpha = .8f) else Color(0x447DBA91),
                                    RoundedCornerShape(14.dp))
                                .clickable {
                                    toggleBookmark(selectedSurah!!, ayah)
                                    quranPrefs.edit().putInt("last_surah_number", selectedSurah!!.number)
                                        .putInt("last_ayah_number", ayah.number).apply()
                                }.padding(15.dp)) {
                                Text(ayah.text + "  ۞ " + ayah.number,
                                    color = Color.White, fontSize = fontSize.sp, lineHeight = (fontSize + 16).sp)
                                Text(if (key in bookmarkedAyahs) "★ محفوظة في العلامات" else "اضغط للحفظ • الآية ${ayah.number}",
                                    color = if (key in bookmarkedAyahs) accentGold else emerald, fontSize = 10.sp)
                            }
                        }
                    }
                    }
                }
            }
            "ختمة وورد يومي" -> {
                val progress = khatmaPages / 604f
                Text("خطة ختم القرآن الكريم", color = accentGold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("تقدّم الختمة: $khatmaPages من 604 صفحة", color = Color.White)
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = accentGold)
                Text("الورد اليومي", color = emerald, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("أنجزت $dailyDone من $dailyGoal صفحة اليوم", color = Color.White)
                LinearProgressIndicator(progress = { (dailyDone.toFloat() / dailyGoal).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = emerald)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { dailyGoal = (dailyGoal - 1).coerceAtLeast(1); quranPrefs.edit().putInt("daily_goal_pages", dailyGoal).apply() }) { Text("−") }
                    Text("$dailyGoal صفحة / يوم", color = Color.White)
                    OutlinedButton(onClick = { dailyGoal = (dailyGoal + 1).coerceAtMost(100); quranPrefs.edit().putInt("daily_goal_pages", dailyGoal).apply() }) { Text("+") }
                }
                Button(onClick = {
                    if (savedDay != todayKey) dailyDone = 0
                    dailyDone = (dailyDone + 1).coerceAtMost(dailyGoal)
                    khatmaPages = (khatmaPages + 1).coerceAtMost(604)
                    quranPrefs.edit().putString("daily_day_key", todayKey).putInt("daily_done_pages", dailyDone).putInt("khatma_pages", khatmaPages).apply()
                }, modifier = Modifier.fillMaxWidth()) { Text("سجّل إتمام صفحة") }
                OutlinedButton(onClick = {
                    dailyDone = 0
                    quranPrefs.edit().putString("daily_day_key", todayKey).putInt("daily_done_pages", 0).apply()
                }, modifier = Modifier.fillMaxWidth()) { Text("إعادة ضبط الورد اليومي") }
                Text("يُسجّل التقدّم عند الضغط على زر إتمام صفحة، ولا يُحتسب تلقائياً أثناء القراءة.", color = Color(0xFFC5D8CB), fontSize = 11.sp)
            }
            "مواقيت الصلاة" -> {
                Text("مواقيت الصلاة حسب المدينة (الجزائر)", color = Color(0xFFD5E4D8), fontSize = 13.sp)
                OutlinedTextField(value = city, onValueChange = {
                    city = it
                    quranPrefs.edit().putString("prayer_city", it).apply()
                }, label = { Text("المدينة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    scope.launch {
                        loading = true
                        error = null
                        runCatching { QuranRepository.prayerTimes(city.trim()) }
                            .onSuccess { prayerTimes = it }
                            .onFailure { error = it.message ?: "تعذر جلب المواقيت" }
                        loading = false
                    }
                }, enabled = !loading && city.isNotBlank()) {
                    Text(if (loading) "جارٍ التحميل..." else "عرض مواقيت الصلاة")
                }
                if (loading) CircularProgressIndicator(color = accentGold)
                prayerTimes.forEach { (name, time) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, color = Color.White, modifier = Modifier.weight(1f))
                        Text(time, color = accentGold, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                }
                Text("المواقيت عبر خدمة خارجية وقد تختلف حسب طريقة الحساب المحلية.", color = Color(0xFFC5D8CB), fontSize = 10.sp)
            }
            else -> {
                Text("عداد التسبيح", color = Color(0xFFD5E4D8), fontSize = 14.sp)
                Text("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(azkarCount.toString(), color = accentGold, fontSize = 42.sp, fontWeight = FontWeight.Black)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = {
                        azkarCount++
                        quranPrefs.edit().putInt("tasbih_count", azkarCount).apply()
                    }) { Text("تسبيح +1") }
                    OutlinedButton(onClick = {
                        azkarCount = 0
                        quranPrefs.edit().putInt("tasbih_count", 0).apply()
                    }) { Text("تصفير") }
                }
                Text("اللهم صل وسلم على نبينا محمد", color = Color(0xFFC5D8CB), fontSize = 16.sp)
            }
        }
    }
}
