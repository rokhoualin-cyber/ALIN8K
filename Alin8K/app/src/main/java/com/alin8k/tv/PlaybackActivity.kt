package com.alin8k.tv

import android.app.PictureInPictureParams
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.lang.ref.WeakReference

class PlaybackActivity : ComponentActivity() {
    companion object {
        @Volatile private var currentPlayback = WeakReference<PlaybackActivity>(null)

        /** Stop an older player (including one kept alive in Picture-in-Picture) before opening another. */
        fun stopExistingPlayback() {
            currentPlayback.get()?.stopAndFinish()
        }
    }

    private val players = mutableListOf<ExoPlayer>()
    private var pipRequested = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentPlayback = WeakReference(this)
        val urls = intent.getStringArrayListExtra("quad_urls")?.filter { it.isNotBlank() }.orEmpty()
        val titles = intent.getStringArrayListExtra("quad_titles").orEmpty()
        val queueUrls = intent.getStringArrayListExtra("queue_urls")?.filter { it.isNotBlank() }.orEmpty()
        val queueTitles = intent.getStringArrayListExtra("queue_titles").orEmpty()
        var queueIndex = intent.getIntExtra("queue_index", 0).coerceIn(0, (queueUrls.size - 1).coerceAtLeast(0))
        val streams = if (urls.isNotEmpty()) urls.take(4) else listOfNotNull(intent.getStringExtra("stream_url"))
        if (streams.isEmpty()) { finish(); return }
        streams.forEach { url ->
            players.add(ExoPlayer.Builder(this).build().also { player ->
                player.setMediaItem(MediaItem.fromUri(url))
                player.prepare()
                player.playWhenReady = true
            })
        }
        val title = intent.getStringExtra("stream_title") ?: "ROKHOU Player"
        setContent {
            var playingTitle by remember { mutableStateOf(if (queueTitles.isNotEmpty()) queueTitles[queueIndex] else title) }
            MaterialTheme(colorScheme = darkColorScheme()) {
                Column(Modifier.fillMaxSize().background(Color.Black)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (streams.size > 1) "ROKHOU • QUAD VIEW" else playingTitle, color = Color.White)
                        if (streams.size == 1) TextButton(onClick = { enterPip() }) { Text("Mini lecteur") }
                    }
                    if (streams.size == 1) {
                        AndroidView(factory = { context -> PlayerView(context).apply { player = players.first(); useController = true } },
                            modifier = Modifier.fillMaxWidth().weight(1f))
                    } else {
                        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (row in 0..1) {
                                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    for (col in 0..1) {
                                        val index = row * 2 + col
                                        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF111827), RoundedCornerShape(4.dp))) {
                                            if (index < players.size) {
                                                AndroidView(factory = { context -> PlayerView(context).apply {
                                                    player = players[index]
                                                    useController = true
                                                } }, modifier = Modifier.fillMaxSize())
                                                if (index < titles.size) Text(titles[index], color = Color.White, modifier = Modifier.padding(6.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (streams.size == 1) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly) {
                            OutlinedButton(onClick = {
                                if (queueUrls.isNotEmpty() && queueIndex > 0) {
                                    queueIndex--
                                    players.first().setMediaItem(MediaItem.fromUri(queueUrls[queueIndex]))
                                    players.first().prepare()
                                    players.first().playWhenReady = true
                                    playingTitle = queueTitles.getOrNull(queueIndex) ?: "Chaîne précédente"
                                }
                            }, enabled = queueUrls.isNotEmpty() && queueIndex > 0) { Text("⏮ السابقة") }
                            OutlinedButton(onClick = {
                                if (queueUrls.isNotEmpty() && queueIndex < queueUrls.lastIndex) {
                                    queueIndex++
                                    players.first().setMediaItem(MediaItem.fromUri(queueUrls[queueIndex]))
                                    players.first().prepare()
                                    players.first().playWhenReady = true
                                    playingTitle = queueTitles.getOrNull(queueIndex) ?: "Chaîne suivante"
                                }
                            }, enabled = queueUrls.isNotEmpty() && queueIndex < queueUrls.lastIndex) { Text("التالية ⏭") }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.Center) {
                        Button(onClick = { finish() }) { Text("رجوع للقائمة") }
                    }
                }
            }
        }
    }

    private fun stopAndFinish() {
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

    override fun onUserLeaveHint() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && players.size == 1) enterPip()
        super.onUserLeaveHint()
    }

    override fun onStop() { super.onStop(); if (!isInPictureInPictureMode) players.forEach { it.pause() } }
    override fun onDestroy() {
        players.forEach { runCatching { it.release() } }
        players.clear()
        if (currentPlayback.get() === this) currentPlayback.clear()
        super.onDestroy()
    }
}
