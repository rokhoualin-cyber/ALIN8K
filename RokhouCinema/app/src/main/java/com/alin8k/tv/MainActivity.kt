package com.alin8k.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { RokhouCinemaApp() }
    }
}

private val Gold = Color(0xFFE7C66A)
private val Muted = Color(0xFFB8C1D8)
private val NavItems = listOf("Live TV", "Films", "Series", "Kids", "Sport")

@Composable
private fun RokhouCinemaApp() {
    var selected by remember { mutableStateOf("Live TV") }
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF070A12)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            0.0f to Color(0xFF182642),
                            0.48f to Color(0xFF10182A),
                            1.0f to Color(0xFF05070D)
                        )
                    )
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(start = 42.dp, top = 24.dp, end = 38.dp, bottom = 22.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("ROKHOU", color = Gold, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 4.sp)
                            Text("C I N E M A", color = Color.White, fontSize = 10.sp, letterSpacing = 4.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                            Text("Wi-Fi  •  ●", color = Color(0xFFB7DCC7), fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                            Text("LE CINÉMA, À LA MAISON", color = Gold, fontSize = 11.sp, letterSpacing = 3.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                when (selected) {
                                    "Live TV" -> "En direct"
                                    "Films" -> "À l’affiche"
                                    "Series" -> "Vos séries"
                                    "Kids" -> "Espace jeunesse"
                                    else -> "Le sport en direct"
                                },
                                color = Color.White,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(24.dp))
                            ContentRow("Direct", listOf("LIVE", "Actualités", "Sports", "Découverte"))
                            ContentRow("Vos plateformes", listOf("NETFLIX", "prime video", "Disney+", "MAX", "Apple TV", "Paramount+", "YouTube"))
                            ContentRow("Nouveaux films", listOf("Nouveautés", "À découvrir", "Tendances"))
                            ContentRow("Nouvelles séries", listOf("Épisodes récents", "Populaires", "Continuer"))
                        }
                        Column(
                            modifier = Modifier.width(118.dp).fillMaxHeight(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.End
                        ) {
                            NavItems.forEach { item ->
                                val active = selected == item
                                var focused by remember(item) { mutableStateOf(false) }
                                Box(
                                    modifier = Modifier
                                        .padding(vertical = 5.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(if (active || focused) Color(0x553D75B9) else Color.Transparent)
                                        .onFocusChanged { focused = it.isFocused }
                                        .clickable { selected = item }
                                        .focusable()
                                        .padding(horizontal = 13.dp, vertical = 9.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Text(item, color = if (active || focused) Color.White else Muted, fontSize = 14.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContentRow(title: String, entries: List<String>) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 15.dp)) {
        Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(7.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            entries.forEach { entry ->
                Text(entry, color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
