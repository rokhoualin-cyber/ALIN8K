package com.alin8k.tv

import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.View
import android.view.WindowManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionDialogBuilder
import androidx.media3.ui.AspectRatioFrameLayout
import java.lang.ref.WeakReference

@Composable
private fun PlaybackSpeedControl(
    player: ExoPlayer,
    playbackSpeed: Float,
    onSpeedChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        TextButton(
            onClick = { expanded = true },
            colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFE9BE68))
        ) {
            Text("سرعة التشغيل: ${playbackSpeed}×")
            Spacer(Modifier.width(5.dp))
            Text("▾")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                DropdownMenuItem(
                    text = { Text(if (speed == 1f) "1× • عادي" else "${speed}×",
                        color = if (playbackSpeed == speed) Color(0xFFE9BE68) else Color.White) },
                    onClick = {
                        player.setPlaybackSpeed(speed)
                        onSpeedChange(speed)
                        expanded = false
                    }
                )
            }
        }
    }
}
@androidx.media3.common.util.UnstableApi
class PlaybackActivity : ComponentActivity() {
    companion object {
        @Volatile private var currentPlayback = WeakReference<PlaybackActivity>(null)

        /** Stop an older player (including one kept alive in Picture-in-Picture) before opening another. */
        fun stopExistingPlayback() {
            currentPlayback.get()?.stopAndFinish()
        }
    }

    private val players = mutableListOf<ExoPlayer>()
    private var playbackPayloadFile: java.io.File? = null
    private var movieMode = false
    private val retryHandler = Handler(Looper.getMainLooper())
    private val retryAttempts = mutableMapOf<ExoPlayer, Int>()
    private var playbackError by mutableStateOf<String?>(null)
    private var progressKey: String? = null
    private var progressTitle: String = ""
    private var restoredProgress = false
    private val sleepTimerHandler = Handler(Looper.getMainLooper())
    private var sleepTimerRunnable: Runnable? = null
    private var showSleepTimerDialog by mutableStateOf(false)
    private var sleepTimerMinutes by mutableStateOf<Int?>(null)
    private var sleepTimerStatus by mutableStateOf<String?>(null)

    private fun setSleepTimer(minutes: Int?) {
        sleepTimerRunnable?.let(sleepTimerHandler::removeCallbacks)
        sleepTimerRunnable = null
        sleepTimerMinutes = minutes
        if (minutes == null) {
            sleepTimerStatus = null
            return
        }
        sleepTimerStatus = "مؤقت النوم: $minutes دقيقة"
        val task = Runnable {
            players.forEach { it.pause() }
            sleepTimerMinutes = null
            sleepTimerStatus = "انتهى مؤقت النوم • تم إيقاف التشغيل"
            sleepTimerRunnable = null
        }
        sleepTimerRunnable = task
        sleepTimerHandler.postDelayed(task, minutes * 60_000L)
    }
    private val progressRunnable = object : Runnable {
        override fun run() {
            saveVodProgress()
            if (!isFinishing && !isDestroyed) retryHandler.postDelayed(this, 10_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentPlayback = WeakReference(this)
        val payloadId = intent.getStringExtra("playback_payload_id")
        val payloadFile = payloadId?.let { java.io.File(cacheDir, "playback_payload_$it.json") }
            ?.takeIf { it.isFile }
        playbackPayloadFile = payloadFile
        val playbackPayload = payloadFile?.let {
            runCatching { org.json.JSONObject(it.readText(Charsets.UTF_8)) }.getOrNull()
        }
        fun payloadString(key: String, fallback: String? = null): String? =
            playbackPayload?.optString(key)?.takeIf { it.isNotBlank() } ?: fallback
        fun payloadStrings(key: String, fallback: ArrayList<String>?): List<String> {
            val array = playbackPayload?.optJSONArray(key) ?: return fallback.orEmpty()
            return (0 until array.length()).map { array.optString(it) }
        }
        val mediaKind = payloadString("media_kind", intent.getStringExtra("media_kind")).orEmpty()
        val subtitleUrl = payloadString("subtitle_url")?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
        val subtitleLanguage = payloadString("subtitle_language", "und") ?: "und"
        fun buildMediaItem(url: String, includeSubtitle: Boolean = false): MediaItem {
            val builder = MediaItem.Builder().setUri(url)
            if (includeSubtitle && subtitleUrl != null) {
                val mimeType = when {
                    subtitleUrl.substringBefore('?').endsWith(".vtt", true) -> MimeTypes.TEXT_VTT
                    subtitleUrl.substringBefore('?').endsWith(".ttml", true) -> MimeTypes.APPLICATION_TTML
                    else -> MimeTypes.APPLICATION_SUBRIP
                }
                val subtitle = MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(subtitleUrl))
                    .setMimeType(mimeType)
                    .setLanguage(subtitleLanguage)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
                builder.setSubtitleConfigurations(listOf(subtitle))
            }
            return builder.build()
        }
        fun readHeaders(headerJson: org.json.JSONObject?): Map<String, String> = buildMap {
            if (headerJson != null) {
                val keys = headerJson.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = headerJson.optString(key).takeIf { it.isNotBlank() && it != "null" }
                    if (value != null) put(key, value)
                }
            }
        }
        val requestHeaders = readHeaders(playbackPayload?.optJSONObject("request_headers"))
        movieMode = mediaKind == "movie"
        if (mediaKind.isNotBlank() && mediaKind != "live" && mediaKind != "tv") {
            progressTitle = payloadString("stream_title", "ROKHOU Player") ?: "ROKHOU Player"
            progressKey = VODProgressStore.key(
                payloadString("stream_url", intent.getStringExtra("stream_url")).orEmpty(),
                intent.getStringExtra("active_profile") ?: "Principal"
            )
        }
        if (movieMode) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            hideMovieSystemBars()
        }
        val urls = payloadStrings("quad_urls", intent.getStringArrayListExtra("quad_urls")).filter { it.isNotBlank() }
        val titles = payloadStrings("quad_titles", intent.getStringArrayListExtra("quad_titles"))
        val queueUrls = payloadStrings("queue_urls", intent.getStringArrayListExtra("queue_urls")).filter { it.isNotBlank() }
        val queueTitles = payloadStrings("queue_titles", intent.getStringArrayListExtra("queue_titles"))
        val queueHeadersJson = playbackPayload?.optJSONArray("queue_headers")
        val queueHeaders = (0 until (queueHeadersJson?.length() ?: 0)).map { index ->
            readHeaders(queueHeadersJson?.optJSONObject(index))
        }
        val httpFactories = mutableListOf<DefaultHttpDataSource.Factory>()
        var queueIndex = (playbackPayload?.optInt("queue_index", intent.getIntExtra("queue_index", 0))
            ?: intent.getIntExtra("queue_index", 0)).coerceIn(0, (queueUrls.size - 1).coerceAtLeast(0))
        val streams = if (urls.isNotEmpty()) urls.take(4)
            else listOfNotNull(payloadString("stream_url", intent.getStringExtra("stream_url")))
        if (streams.isEmpty()) { finish(); return }
        val playbackPrefs = getSharedPreferences("alin8k_ui", MODE_PRIVATE)
        val autoStart = playbackPrefs.getBoolean("player_auto_start", true)
        val resizeMode = when (playbackPrefs.getString("player_aspect_mode", "fit")) {
            "fill" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            "zoom" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        // Apply the selected aspect mode consistently to live TV, films, series and quad view.
        val effectiveResizeMode = resizeMode
        val initialPlaybackSpeed = playbackPrefs.getFloat("player_speed", 1.0f).coerceIn(0.5f, 2.0f)
        streams.forEach { url ->
            val httpDataSourceFactory = DefaultHttpDataSource.Factory()
                .setUserAgent("ROKHOU CINEMA/1.0")
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15000)
                .setReadTimeoutMs(30000)
                .setDefaultRequestProperties(
                    mapOf(
                        "Accept" to "*/*",
                        "Icy-MetaData" to "1"
                    ) + requestHeaders
                )
            httpFactories.add(httpDataSourceFactory)
            val mediaSourceFactory = DefaultMediaSourceFactory(this)
                .setDataSourceFactory(httpDataSourceFactory)
            players.add(ExoPlayer.Builder(this)
                .setMediaSourceFactory(mediaSourceFactory)
                .build().also { player ->
                player.setPlaybackSpeed(initialPlaybackSpeed)
                player.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        val attempt = (retryAttempts[player] ?: 0) + 1
                        retryAttempts[player] = attempt
                        playbackError = if (attempt <= 2) {
                            "تعذّر الاتصال بالبث، جارٍ إعادة المحاولة ($attempt/2)…"
                        } else {
                            "تعذّر تشغيل البث. تحقق من الرابط أو اتصال الإنترنت."
                        }
                        if (attempt <= 2) {
                            retryHandler.postDelayed({
                                if (!isFinishing && !isDestroyed && players.contains(player)) {
                                    player.prepare()
                                    player.playWhenReady = true
                                }
                            }, 1200L * attempt)
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            retryAttempts[player] = 0
                            playbackError = null
                            if (player === players.firstOrNull() && !restoredProgress) {
                                restoredProgress = true
                                progressKey?.let { key ->
                                    val saved = VODProgressStore.get(this@PlaybackActivity, key)
                                    if (saved.positionMs > 15_000L && saved.durationMs > 0L && saved.positionMs < saved.durationMs - 30_000L) {
                                        player.seekTo(saved.positionMs)
                                        android.widget.Toast.makeText(this@PlaybackActivity, "تم استئناف المشاهدة من آخر نقطة", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                    }
                })
                player.setMediaItem(buildMediaItem(url, includeSubtitle = true))
                player.prepare()
                player.playWhenReady = autoStart
            })
        }
        val title = payloadString("stream_title", intent.getStringExtra("stream_title")) ?: "ROKHOU Player"
        if (progressKey != null) retryHandler.postDelayed(progressRunnable, 10_000L)
        setContent {
            if (streams.size == 1) {
                BackHandler(enabled = true) { finish() }
            }
            var playingTitle by remember { mutableStateOf(if (queueTitles.isNotEmpty()) queueTitles[queueIndex] else title) }
            var expandedTile by remember { mutableIntStateOf(-1) }
            var quadOrder by remember { mutableStateOf(listOf(0, 1, 2, 3)) }
            var playbackSpeed by remember { mutableFloatStateOf(initialPlaybackSpeed) }
            MaterialTheme(colorScheme = darkColorScheme()) {
                if (streams.size == 1) {
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        AndroidView(
                            factory = { context ->
                                PlayerView(context).apply {
                                    player = players.first()
                                    useController = true
                                    this.resizeMode = effectiveResizeMode
                                    setControllerShowTimeoutMs(4500)
                                    setKeepContentOnPlayerReset(true)
                                    if (movieMode) {
                                        findViewById<View>(androidx.media3.ui.R.id.exo_prev)?.visibility = View.GONE
                                        findViewById<View>(androidx.media3.ui.R.id.exo_next)?.visibility = View.GONE
                                    }
                                }
                            },
                            update = { it.player = players.first() },
                            modifier = Modifier.fillMaxSize()
                        )
                        TextButton(
                            onClick = { finish() },
                            modifier = Modifier.align(androidx.compose.ui.Alignment.TopStart)
                                .padding(12.dp)
                                .background(Color(0x99000000), RoundedCornerShape(22.dp))
                        ) {
                            Text("رجوع", color = Color.White)
                        }
                        TextButton(
                            onClick = { showSleepTimerDialog = true },
                            modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd)
                                .padding(12.dp)
                                .background(Color(0x99000000), RoundedCornerShape(22.dp))
                        ) {
                            Text(sleepTimerStatus ?: "مؤقت النوم", color = Color.White)
                        }
                        Row(
                            modifier = Modifier.align(androidx.compose.ui.Alignment.TopCenter)
                                .padding(top = 12.dp)
                                .background(Color(0x99000000), RoundedCornerShape(22.dp)),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            TextButton(onClick = { showTrackSelection(C.TRACK_TYPE_AUDIO, "اختيار الصوت") }) {
                                Text("الصوت", color = Color.White)
                            }
                            TextButton(onClick = { showTrackSelection(C.TRACK_TYPE_TEXT, "الترجمة") }) {
                                Text("الترجمة", color = Color.White)
                            }
                        }
                        TextButton(
                            onClick = { enterPip() },
                            modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd)
                                .padding(top = 62.dp, end = 10.dp)
                                .background(Color(0x99000000), RoundedCornerShape(22.dp))
                        ) { Text("Mini Player", color = Color.White) }
                        if (queueUrls.isNotEmpty()) {
                            Row(
                                modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                                    .padding(14.dp)
                                    .background(Color(0xCC10131D), RoundedCornerShape(24.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextButton(onClick = {
                                    if (queueIndex > 0) {
                                        queueIndex--
                                        retryAttempts[players.first()] = 0
                                        playbackError = null
                                        httpFactories.firstOrNull()?.setDefaultRequestProperties(
                                            mapOf("Accept" to "*/*", "Icy-MetaData" to "1") +
                                                queueHeaders.getOrNull(queueIndex).orEmpty()
                                        )
                                        players.first().setMediaItem(buildMediaItem(queueUrls[queueIndex], includeSubtitle = true))
                                        players.first().prepare()
                                        players.first().playWhenReady = true
                                        playingTitle = queueTitles.getOrNull(queueIndex) ?: "Contenu précédent"
                                    }
                                }, enabled = queueIndex > 0) { Text("⏮ Précédent", color = Color.White) }
                                Text(playingTitle, color = Color(0xFFE9BE68), fontSize = 10.sp, maxLines = 1)
                                TextButton(onClick = {
                                    if (queueIndex < queueUrls.lastIndex) {
                                        queueIndex++
                                        retryAttempts[players.first()] = 0
                                        playbackError = null
                                        httpFactories.firstOrNull()?.setDefaultRequestProperties(
                                            mapOf("Accept" to "*/*", "Icy-MetaData" to "1") +
                                                queueHeaders.getOrNull(queueIndex).orEmpty()
                                        )
                                        players.first().setMediaItem(buildMediaItem(queueUrls[queueIndex], includeSubtitle = true))
                                        players.first().prepare()
                                        players.first().playWhenReady = true
                                        playingTitle = queueTitles.getOrNull(queueIndex) ?: "Contenu suivant"
                                    }
                                }, enabled = queueIndex < queueUrls.lastIndex) { Text("Suivant ⏭", color = Color.White) }
                            }
                        }
                        PlaybackSpeedControl(
                            player = players.first(),
                            playbackSpeed = playbackSpeed,
                            onSpeedChange = {
                                playbackSpeed = it
                                playbackPrefs.edit().putFloat("player_speed", it).apply()
                            },
                            modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd)
                                .padding(top = 58.dp, end = 8.dp)
                                .background(Color(0x99000000), RoundedCornerShape(22.dp))
                        )
                        playbackError?.let { message ->
                            Row(
                                Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                                    .fillMaxWidth().padding(16.dp)
                                    .background(Color(0xCC171717), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(message, color = Color(0xFFFFB4AB), modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    retryAttempts[players.first()] = 0
                                    playbackError = null
                                    players.first().prepare()
                                    players.first().playWhenReady = true
                                }) { Text("إعادة المحاولة") }
                            }
                        }
                    }
                } else Column(Modifier.fillMaxSize().background(Color.Black)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (streams.size == 4) "ROKHOU • QUAD VIEW" else playingTitle, color = Color.White)
                        if (streams.size == 1) {
                            TextButton(onClick = { showSleepTimerDialog = true }) {
                                Text(sleepTimerStatus ?: "مؤقت النوم", color = Color(0xFFE9BE68))
                            }
                        }
                        if (streams.size == 1) {
                            TextButton(onClick = { showTrackSelection(C.TRACK_TYPE_AUDIO, "اختيار الصوت") }) { Text("الصوت") }
                            TextButton(onClick = { showTrackSelection(C.TRACK_TYPE_TEXT, "الترجمة") }) { Text("الترجمة") }
                            TextButton(onClick = { enterPip() }) { Text("Mini Player") }
                        }
                        if (streams.size == 4 && expandedTile >= 0) {
                            TextButton(onClick = { expandedTile = -1 }) { Text("Retour aux 4 écrans") }
                        }
                    }
                    if (streams.size == 1) {
                        AndroidView(factory = { context -> PlayerView(context).apply { player = players.first(); useController = true; this.resizeMode = effectiveResizeMode } },
                            modifier = Modifier.fillMaxWidth().weight(1f))
                        PlaybackSpeedControl(
                            player = players.first(),
                            playbackSpeed = playbackSpeed,
                            onSpeedChange = {
                                playbackSpeed = it
                                playbackPrefs.edit().putFloat("player_speed", it).apply()
                            },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                        playbackError?.let { message ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(message, color = Color(0xFFFFB4AB), modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    retryAttempts[players.first()] = 0
                                    playbackError = null
                                    players.first().prepare()
                                    players.first().playWhenReady = true
                                }) { Text("إعادة المحاولة") }
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = androidx.compose.ui.Alignment.Center) {
                            Column(Modifier.fillMaxWidth(.94f).heightIn(max = 720.dp).fillMaxHeight(.92f)) {
                                if (expandedTile >= 0) {
                                    Box(Modifier.fillMaxSize().background(Color(0xFF111827), RoundedCornerShape(10.dp))
                                        .clickable { expandedTile = -1 }.focusable()) {
                                        val sourceIndex = quadOrder[expandedTile]
                                        AndroidView(factory = { context -> PlayerView(context).apply {
                                            player = players[sourceIndex]
                                            useController = true
                                            this.resizeMode = effectiveResizeMode
                                        } }, modifier = Modifier.fillMaxSize())
                                        Text(titles.getOrNull(sourceIndex) ?: "Chaîne ${sourceIndex + 1}",
                                            color = Color.White, modifier = Modifier.align(androidx.compose.ui.Alignment.TopStart)
                                                .padding(10.dp).background(Color(0x99000000), RoundedCornerShape(6.dp)).padding(7.dp))
                                        Row(
                                            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                                                .fillMaxWidth().background(Color(0xCC101522))
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceEvenly
                                        ) {
                                            (0..3).filter { it != expandedTile }.forEach { target ->
                                                TextButton(onClick = {
                                                    val updated = quadOrder.toMutableList()
                                                    val currentSource = updated[expandedTile]
                                                    updated[expandedTile] = updated[target]
                                                    updated[target] = currentSource
                                                    quadOrder = updated
                                                    expandedTile = target
                                                }) {
                                                    Text("بدّل مع ${target + 1}", color = Color(0xFFE9BE68))
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        for (row in 0..1) {
                                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                for (col in 0..1) {
                                                    val index = row * 2 + col
                                                    val sourceIndex = quadOrder[index]
                                                    Box(Modifier.weight(1f).fillMaxHeight()
                                                        .background(Color(0xFF111827), RoundedCornerShape(10.dp))
                                                        .clickable { expandedTile = index }.focusable()) {
                                                        AndroidView(factory = { context -> PlayerView(context).apply {
                                                            player = players[sourceIndex]
                                                            useController = false
                                                            this.resizeMode = effectiveResizeMode
                                                        } }, modifier = Modifier.fillMaxSize())
                                                        Text(titles.getOrNull(sourceIndex) ?: "Chaîne ${sourceIndex + 1}",
                                                            color = Color.White, modifier = Modifier.align(androidx.compose.ui.Alignment.TopStart)
                                                                .padding(8.dp).background(Color(0x99000000), RoundedCornerShape(6.dp)).padding(6.dp))
                                                        TextButton(onClick = { expandedTile = index },
                                                            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(4.dp)) {
                                                            Text("Agrandir", color = Color.White)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (streams.size == 1 && queueUrls.size > 1) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly) {
                            OutlinedButton(onClick = {
                                if (queueUrls.isNotEmpty() && queueIndex > 0) {
                                    queueIndex--
                                    retryAttempts[players.first()] = 0
                                    playbackError = null
                                    httpFactories.firstOrNull()?.setDefaultRequestProperties(
                                        mapOf("Accept" to "*/*", "Icy-MetaData" to "1") +
                                            queueHeaders.getOrNull(queueIndex).orEmpty()
                                    )
                                    players.first().setMediaItem(buildMediaItem(queueUrls[queueIndex], includeSubtitle = true))
                                    players.first().prepare()
                                    players.first().playWhenReady = true
                                    playingTitle = queueTitles.getOrNull(queueIndex) ?: "Chaîne précédente"
                                }
                            }, enabled = queueUrls.isNotEmpty() && queueIndex > 0) { Text("⏮ السابقة") }
                            OutlinedButton(onClick = {
                                if (queueUrls.isNotEmpty() && queueIndex < queueUrls.lastIndex) {
                                    queueIndex++
                                    retryAttempts[players.first()] = 0
                                    playbackError = null
                                    httpFactories.firstOrNull()?.setDefaultRequestProperties(
                                        mapOf("Accept" to "*/*", "Icy-MetaData" to "1") +
                                            queueHeaders.getOrNull(queueIndex).orEmpty()
                                    )
                                    players.first().setMediaItem(buildMediaItem(queueUrls[queueIndex], includeSubtitle = true))
                                    players.first().prepare()
                                    players.first().playWhenReady = true
                                    playingTitle = queueTitles.getOrNull(queueIndex) ?: "Chaîne suivante"
                                }
                            }, enabled = queueUrls.isNotEmpty() && queueIndex < queueUrls.lastIndex) { Text("التالية ⏭") }
                        }
                    }
                    if (!movieMode) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.Center) {
                            Button(onClick = { finish() }) { Text("رجوع للقائمة") }
                        }
                    }
                }
            }
    if (showSleepTimerDialog) {
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            title = { Text("مؤقت النوم", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("أوقف تشغيل الفيديو تلقائياً بعد المدة التي تختارها.", color = Color.LightGray)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(15, 30).forEach { minutes ->
                            OutlinedButton(onClick = {
                                setSleepTimer(minutes)
                                showSleepTimerDialog = false
                            }) { Text("$minutes دقيقة") }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(60, 90).forEach { minutes ->
                            OutlinedButton(onClick = {
                                setSleepTimer(minutes)
                                showSleepTimerDialog = false
                            }) { Text("$minutes دقيقة") }
                        }
                    }
                    if (sleepTimerMinutes != null) {
                        Text("المؤقت الحالي: $sleepTimerMinutes دقيقة", color = Color(0xFFE9BE68))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepTimerDialog = false }) { Text("إغلاق") }
            },
            dismissButton = {
                if (sleepTimerMinutes != null) {
                    TextButton(onClick = {
                        setSleepTimer(null)
                        showSleepTimerDialog = false
                    }) { Text("إلغاء المؤقت") }
                }
            },
            containerColor = Color(0xFF111A27)
        )
    }
        }
    }

    @Suppress("DEPRECATION")
    private fun hideMovieSystemBars() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
    }

    private fun saveVodProgress() {
        val key = progressKey ?: return
        val player = players.firstOrNull() ?: return
        val position = player.currentPosition.coerceAtLeast(0L)
        val duration = player.duration.takeIf { it > 0L } ?: 0L
        if (duration > 0L && position >= duration - 30_000L) {
            VODProgressStore.clear(this, key)
        } else if (position > 5_000L) {
            VODProgressStore.save(this, key, progressTitle, position, duration)
        }
    }

    private fun stopAndFinish() {
        saveVodProgress()
        players.forEach { player ->
            runCatching { player.playWhenReady = false }
            runCatching { player.stop() }
            runCatching { player.release() }
        }
        players.clear()
        finish()
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && players.size == 1) {
            val params = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
            enterPictureInPictureMode(params)
        }
    }

    private fun showTrackSelection(trackType: Int, dialogTitle: String) {
        val player = players.firstOrNull() ?: return
        TrackSelectionDialogBuilder(this, dialogTitle, player, trackType).build().show()
    }

    // PiP is user-controlled only. Do not create a floating mini-window merely
    // because the user presses Home or switches apps; this avoids unexpected overlays.
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
    }

    override fun onStop() {
        saveVodProgress()
        super.onStop()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || !isInPictureInPictureMode) {
            players.forEach { it.pause() }
        }
    }
    override fun onDestroy() {
        playbackPayloadFile?.let { runCatching { it.delete() } }
        playbackPayloadFile = null
        sleepTimerRunnable?.let(sleepTimerHandler::removeCallbacks)
        sleepTimerRunnable = null
        saveVodProgress()
        retryHandler.removeCallbacksAndMessages(null)
        players.forEach { runCatching { it.release() } }
        players.clear()
        retryAttempts.clear()
        if (currentPlayback.get() === this) currentPlayback.clear()
        super.onDestroy()
    }
}
