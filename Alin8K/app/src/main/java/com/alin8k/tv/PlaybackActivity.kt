package com.alin8k.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class PlaybackActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val streamUrl = intent.getStringExtra("stream_url")
        val title = intent.getStringExtra("stream_title") ?: "ALIN8K Player"
        if (streamUrl.isNullOrBlank()) { finish(); return }
        player = ExoPlayer.Builder(this).build().also { exo ->
            exo.setMediaItem(MediaItem.fromUri(streamUrl)); exo.prepare(); exo.playWhenReady = true
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Column(Modifier.fillMaxSize().background(Color.Black)) {
                    Text(title, color = Color.White, modifier = Modifier.padding(12.dp))
                    AndroidView(factory = { context -> PlayerView(context).apply { player = this@PlaybackActivity.player; useController = true } }, modifier = Modifier.fillMaxWidth().weight(1f))
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.Center) {
                        Button(onClick = { finish() }) { Text("رجوع") }
                    }
                }
            }
        }
    }
    override fun onStop() { super.onStop(); player?.pause() }
    override fun onDestroy() { player?.release(); player = null; super.onDestroy() }
}
