package com.alin8k.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SportsLeague(val name: String, val country: String, val code: String, val logo: String, val hero: String, val sportPath: String = "soccer")
data class SportsMatch(
    val id: String, val home: String, val away: String, val homeLogo: String?, val awayLogo: String?,
    val homeScore: String?, val awayScore: String?, val kickoff: String, val status: String, val state: String
)
data class SportsStanding(val position: String, val team: String, val logo: String?, val played: String, val points: String)

object SportsRepository {
    suspend fun matches(league: SportsLeague): List<SportsMatch> = withContext(Dispatchers.IO) {
        val root = request("https://site.api.espn.com/apis/site/v2/sports/${league.sportPath}/${league.code}/scoreboard")
        val events = root.optJSONArray("events") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until events.length()) {
                val event = events.optJSONObject(i) ?: continue
                val competition = event.optJSONArray("competitions")?.optJSONObject(0) ?: continue
                val competitors = competition.optJSONArray("competitors") ?: continue
                var home: JSONObject? = null
                var away: JSONObject? = null
                for (j in 0 until competitors.length()) {
                    val team = competitors.optJSONObject(j) ?: continue
                    if (team.optString("homeAway") == "home") home = team else away = team
                }
                val ht = home?.optJSONObject("team") ?: JSONObject()
                val at = away?.optJSONObject("team") ?: JSONObject()
                val status = event.optJSONObject("status")?.optJSONObject("type") ?: JSONObject()
                add(SportsMatch(
                    event.optString("id", i.toString()),
                    ht.optString("displayName").ifBlank { ht.optString("name", "Home") },
                    at.optString("displayName").ifBlank { at.optString("name", "Away") },
                    ht.optString("logo").takeIf { it.startsWith("http") },
                    at.optString("logo").takeIf { it.startsWith("http") },
                    home?.optString("score")?.takeIf { it.isNotBlank() && it != "null" },
                    away?.optString("score")?.takeIf { it.isNotBlank() && it != "null" },
                    formatKickoff(event.optString("date")),
                    status.optString("shortDetail").ifBlank { status.optString("detail", "Programmé") },
                    status.optString("state", "pre")
                ))
            }
        }
    }

    suspend fun standings(league: SportsLeague): List<SportsStanding> = withContext(Dispatchers.IO) {
        val root = request("https://site.api.espn.com/apis/v2/sports/${league.sportPath}/${league.code}/standings")
        val result = mutableListOf<SportsStanding>()
        fun collect(node: JSONObject) {
            val entries = node.optJSONObject("standings")?.optJSONArray("entries")
            if (entries != null) for (i in 0 until entries.length()) {
                val entry = entries.optJSONObject(i) ?: continue
                val team = entry.optJSONObject("team") ?: JSONObject()
                var played = "—"; var points = "—"
                val stats = entry.optJSONArray("stats")
                if (stats != null) for (j in 0 until stats.length()) {
                    val stat = stats.optJSONObject(j) ?: continue
                    when (stat.optString("name")) {
                        "gamesPlayed" -> played = stat.optString("displayValue", stat.optString("value", "—"))
                        "points" -> points = stat.optString("displayValue", stat.optString("value", "—"))
                    }
                }
                val logo = team.optJSONArray("logos")?.optJSONObject(0)?.optString("href")
                    ?: team.optString("logo").takeIf { it.startsWith("http") }
                result.add(SportsStanding(entry.optString("rank", (result.size + 1).toString()),
                    team.optString("displayName", "—"), logo, played, points))
            }
            node.optJSONArray("children")?.let { children ->
                for (i in 0 until children.length()) children.optJSONObject(i)?.let(::collect)
            }
        }
        collect(root)
        result
    }

    private fun request(endpoint: String): JSONObject {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000; readTimeout = 15000; requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "ROKHOU-CINEMA-Android")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("Sports data HTTP $code")
            return JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        } finally { connection.disconnect() }
    }

    private fun formatKickoff(value: String): String = runCatching {
        DateTimeFormatter.ofPattern("EEE dd MMM • HH:mm", Locale.FRANCE)
            .withZone(ZoneId.systemDefault()).format(Instant.parse(value))
    }.getOrElse { value.take(16).replace("T", " • ") }
}

private val sportLeagues = listOf(
    SportsLeague("Premier League", "England", "eng.1", "https://a.espncdn.com/i/leaguelogos/soccer/500/23.png", "https://images.unsplash.com/photo-1522778119026-d647f0596c20?auto=format&fit=crop&w=1800&q=85"),
    SportsLeague("La Liga", "Spain", "esp.1", "https://a.espncdn.com/i/leaguelogos/soccer/500/15.png", "https://images.unsplash.com/photo-1522778119026-d647f0596c20?auto=format&fit=crop&w=1800&q=85"),
    SportsLeague("Serie A", "Italy", "ita.1", "https://a.espncdn.com/i/leaguelogos/soccer/500/12.png", "https://images.unsplash.com/photo-1522778119026-d647f0596c20?auto=format&fit=crop&w=1800&q=85"),
    SportsLeague("Bundesliga", "Germany", "ger.1", "https://a.espncdn.com/i/leaguelogos/soccer/500/10.png", "https://images.unsplash.com/photo-1522778119026-d647f0596c20?auto=format&fit=crop&w=1800&q=85"),
    SportsLeague("Ligue 1", "France", "fra.1", "https://a.espncdn.com/i/leaguelogos/soccer/500/9.png", "https://images.unsplash.com/photo-1522778119026-d647f0596c20?auto=format&fit=crop&w=1800&q=85"),
    SportsLeague("UEFA Champions League", "Europe", "uefa.champions", "https://a.espncdn.com/i/leaguelogos/soccer/500/2.png", "https://images.unsplash.com/photo-1522778119026-d647f0596c20?auto=format&fit=crop&w=1800&q=85"),
    SportsLeague("Saudi Pro League", "Saudi Arabia", "ksa.1", "https://a.espncdn.com/i/leaguelogos/soccer/500/4505.png", "https://images.unsplash.com/photo-1522778119026-d647f0596c20?auto=format&fit=crop&w=1800&q=85"),
    SportsLeague("NBA", "United States", "nba", "", "https://images.unsplash.com/photo-1504450758481-7338eba7524a?auto=format&fit=crop&w=1800&q=85", "basketball"),
    SportsLeague("WNBA", "United States", "wnba", "", "https://images.unsplash.com/photo-1504450758481-7338eba7524a?auto=format&fit=crop&w=1800&q=85", "basketball"),
    SportsLeague("MLB", "United States", "mlb", "", "https://images.unsplash.com/photo-1508344928928-7165b0d6f5f2?auto=format&fit=crop&w=1800&q=85", "baseball"),
    SportsLeague("NFL", "United States", "nfl", "", "https://images.unsplash.com/photo-1504016798967-59a258e9386d?auto=format&fit=crop&w=1800&q=85", "football"),
    SportsLeague("NHL", "North America", "nhl", "", "https://images.unsplash.com/photo-1580748141549-71748dbe0c58?auto=format&fit=crop&w=1800&q=85", "hockey")
)

@Composable
fun SportsPage(channels: List<TvChannel>, onRefreshChannels: () -> Unit, onPlay: (TvChannel) -> Unit) {
    val accent = Color(0xFF35C9F4)
    var selectedLeague by remember { mutableStateOf(sportLeagues.first()) }
    var selectedTab by remember { mutableStateOf("Matchs") }
    var matches by remember(selectedLeague) { mutableStateOf<List<SportsMatch>>(emptyList()) }
    var standings by remember(selectedLeague) { mutableStateOf<List<SportsStanding>>(emptyList()) }
    var loading by remember(selectedLeague) { mutableStateOf(true) }
    var error by remember(selectedLeague) { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    val sportChannels = remember(channels) { channels.filter {
        (it.name + " " + it.category + " " + it.groupName.orEmpty())
            .contains(Regex("sport|football|soccer|bein|ssc|espn|eurosport|رياضة|كرة", RegexOption.IGNORE_CASE))
    } }
    val visibleMatches = when (selectedTab) {
        "En direct" -> matches.filter { it.state == "in" }
        "À venir" -> matches.filter { it.state == "pre" }
        else -> matches
    }
    LaunchedEffect(selectedLeague, refreshKey, selectedTab) {
        var firstLoad = true
        while (true) {
            if (firstLoad) {
                loading = true
                error = null
            }
            try {
                matches = SportsRepository.matches(selectedLeague)
                error = null
            } catch (e: Exception) {
                error = e.message ?: "Impossible de charger les données sportives"
            }
            if (selectedTab == "Classement") {
                try {
                    standings = SportsRepository.standings(selectedLeague)
                } catch (e: Exception) {
                    if (error == null) error = e.message ?: "Impossible de charger le classement"
                }
            }
            loading = false
            firstLoad = false
            delay(if (selectedTab == "Classement") 300_000L else 60_000L)
        }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF061525))) {
        AsyncImage(model = selectedLeague.hero, contentDescription = null,
            modifier = Modifier.fillMaxWidth().height(310.dp), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color(0xAA061525), .35f to Color(0xDD061525), 1f to Color(0xFF061525))))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 26.dp, end = 26.dp, top = 12.dp, bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(19.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("SPORTS", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Text(selectedLeague.name, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Black)
                        Text("${selectedLeague.country} • Saison en cours", color = Color.White.copy(alpha = .86f), fontSize = 14.sp)
                        Text("النتائج تتحدّث تلقائياً كل دقيقة • المباريات • المباشر • الترتيب",
                            color = Color.White.copy(alpha = .82f), fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(112.dp).clip(RoundedCornerShape(18.dp))
                            .background(Color(0xAA0C2940)).padding(13.dp)) {
                        AsyncImage(model = selectedLeague.logo, contentDescription = selectedLeague.name,
                            modifier = Modifier.size(64.dp), contentScale = ContentScale.Fit)
                        Text("LEAGUE", color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    OutlinedButton(onClick = { refreshKey++; onRefreshChannels() }) {
                        Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp)); Text("Actualiser")
                    }
                }
            }
            item {
                Text("Sports • ${sportLeagues.size} compétitions", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(sportLeagues, key = { it.code }) { league ->
                        var focused by remember(league.code) { mutableStateOf(false) }
                        Row(Modifier.width(224.dp).height(88.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (selectedLeague.code == league.code) Color(0xCC16476A) else Color(0xAA102B42))
                            .border(if (focused || selectedLeague.code == league.code) 2.dp else 1.dp,
                                if (focused || selectedLeague.code == league.code) accent else Color.White.copy(alpha = .22f),
                                RoundedCornerShape(14.dp))
                            .clickable { selectedLeague = league }.onFocusChanged { focused = it.isFocused }.focusable()
                            .padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AsyncImage(model = league.logo, contentDescription = null, modifier = Modifier.size(42.dp), contentScale = ContentScale.Fit)
                            Column {
                                Text(league.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(league.country, color = accent, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    listOf("Matchs", "En direct", "À venir", "Classement").forEach { tab ->
                        FilterChip(selected = selectedTab == tab, onClick = {
                            selectedTab = tab
                            if (tab == "Classement" && standings.isEmpty()) refreshKey++
                        }, label = { Text(tab) })
                    }
                }
            }
            if (selectedTab != "Classement") {
                if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = accent) }
                error?.let { message -> item { Text("Données indisponibles : $message", color = Color(0xFFFFB4AB), fontSize = 12.sp) } }
                if (!loading && error == null && visibleMatches.isEmpty()) item {
                    val emptyMessage = when (selectedTab) {
                        "En direct" -> "لا توجد مباريات مباشرة في هذه اللحظة لهذه المنافسة."
                        "À venir" -> "لا توجد مباريات قادمة ظاهرة حالياً."
                        else -> "Aucun match programmé pour cette compétition aujourd’hui. Actualisez ou consultez les prochaines journées."
                    }
                    Text(emptyMessage, color = Color.White.copy(alpha = .75f), fontSize = 13.sp)
                }
                items(visibleMatches, key = { it.id }) { match ->
                    val live = match.state == "in"
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
                        .background(Color(0xCC10283D)).border(1.dp,
                            if (live) Color(0xFFFF626C) else Color.White.copy(alpha = .16f), RoundedCornerShape(15.dp))
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            AsyncImage(model = match.homeLogo, contentDescription = null, modifier = Modifier.size(36.dp), contentScale = ContentScale.Fit)
                            Text(match.home, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                        Column(Modifier.width(112.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (match.homeScore != null && match.awayScore != null)
                                Text("${match.homeScore}  -  ${match.awayScore}", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black)
                            else Text(match.kickoff, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(if (live) "● EN DIRECT  ${match.status}" else match.status,
                                color = if (live) Color(0xFFFF737B) else Color.White.copy(alpha = .65f),
                                fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            AsyncImage(model = match.awayLogo, contentDescription = null, modifier = Modifier.size(36.dp), contentScale = ContentScale.Fit)
                            Text(match.away, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
            } else {
                if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = accent) }
                if (!loading && standings.isEmpty()) item {
                    Text("Le classement n’est pas disponible pour cette compétition actuellement.", color = Color.White.copy(alpha = .7f), fontSize = 12.sp)
                }
                items(standings, key = { it.position + it.team }) { row ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xCC10283D))
                        .padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(row.position, color = accent, modifier = Modifier.width(28.dp), fontWeight = FontWeight.Bold)
                        AsyncImage(model = row.logo, contentDescription = null, modifier = Modifier.size(25.dp))
                        Text(row.team, color = Color.White, modifier = Modifier.weight(1f), fontSize = 12.sp)
                        Text(row.played, color = Color.White.copy(alpha = .7f), modifier = Modifier.width(42.dp))
                        Text(row.points, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (sportChannels.isNotEmpty()) item {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("Chaînes sportives de votre abonnement", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(sportChannels, key = { it.url }) { channel ->
                            Column(Modifier.width(125.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xCC10283D))
                                .clickable { onPlay(channel) }.focusable().padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                AsyncImage(model = channel.logo, contentDescription = null, modifier = Modifier.size(44.dp))
                                Text(channel.name, color = Color.White, fontSize = 10.sp, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }
}