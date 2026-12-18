package com.kartrush.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.min

private val Green = Color(0xFF22C55E)
private val Orange = Color(0xFFF59E0B)
private val Red = Color(0xFFEF4444)
private val Blue = Color(0xFF3B82F6)
private val Panel = Color(0xFF0B1220).copy(alpha = 0.55f)

private fun kartColor(i: Int): Color {
    if (i < 0) return Color.White
    val c = KART_COLORS[i % KART_COLORS.size]
    return Color(c[0], c[1], c[2])
}

@Composable
fun BigButton(text: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(color, color.copy(alpha = 0.7f))))
            .border(2.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp) }
}

@Composable
fun MenuScreen(onStart: (Boolean, String, String, String) -> Unit) {
    var name by remember { mutableStateOf("Pemain") }
    var url by remember { mutableStateOf("ws://10.0.2.2:8080") }
    var room by remember { mutableStateOf("main") }
    Row(
        Modifier.fillMaxSize()
            .background(Brush.linearGradient(listOf(Color(0xFF0B1F3A), Color(0xFF1B6CA8), Color(0xFFF59E0B))))
            .padding(horizontal = 40.dp, vertical = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("KART RUSH", color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Black)
            Text("Balapan kart online sampai 8 pemain", color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp)
            Spacer(Modifier.height(24.dp))
            BigButton("MAIN SENDIRI", Green) { onStart(false, name, url, room) }
        }
        Spacer(Modifier.width(32.dp))
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(Color.Black.copy(alpha = 0.35f)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Nama") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(url, { url = it }, singleLine = true, label = { Text("Alamat server") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(room, { room = it }, singleLine = true, label = { Text("Kode room") }, modifier = Modifier.fillMaxWidth())
            BigButton("MAIN ONLINE", Orange) { onStart(true, name, url, room) }
        }
    }
}

@Composable
fun RaceScreen(onExit: () -> Unit) {
    var view by remember { mutableStateOf<GameSurface?>(null) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val ob = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_PAUSE -> view?.onPause()
                Lifecycle.Event.ON_RESUME -> view?.onResume()
                else -> {}
            }
        }
        owner.lifecycle.addObserver(ob)
        onDispose { owner.lifecycle.removeObserver(ob) }
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { GameSurface(it).also { v -> view = v } }, modifier = Modifier.fillMaxSize())
        RaceHud(onExit)
    }
}

@Composable
fun HoldButton(label: String, size: Dp, color: Color, onHold: (Boolean) -> Unit) {
    var down by remember { mutableStateOf(false) }
    Box(
        Modifier.scale(if (down) 0.93f else 1f).size(size).clip(CircleShape)
            .background(Brush.verticalGradient(listOf(color.copy(alpha = if (down) 1f else 0.88f), color.copy(alpha = 0.55f))))
            .border(2.5.dp, Color.White.copy(alpha = if (down) 0.9f else 0.5f), CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    down = true; onHold(true)
                    tryAwaitRelease()
                    down = false; onHold(false)
                })
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontWeight = FontWeight.Black, fontSize = (size.value * 0.24f).sp)
    }
}

@Composable
private fun Chip(title: String, value: String) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).background(Panel).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Text(value, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun Minimap(modifier: Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(16.dp)).background(Panel)) {
        val s = min(size.width / (2f * (Track.A + 22f)), size.height / (2f * (Track.B + 22f)))
        val c = Offset(size.width / 2f, size.height / 2f)
        drawOval(
            Color.White.copy(alpha = 0.35f),
            topLeft = Offset(c.x - Track.A * s, c.y - Track.B * s),
            size = Size(2f * Track.A * s, 2f * Track.B * s),
            style = Stroke(width = 9f)
        )
        for (d in Hud.dots) {
            val p = Offset(c.x + d.x * s, c.y - d.z * s)
            drawCircle(Color.Black, 7f, p)
            drawCircle(kartColor(d.c), if (d.c < 0) 5.5f else 4.5f, p)
        }
    }
}

@Composable
fun RaceHud(onExit: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 16.dp)) {
        Minimap(Modifier.align(Alignment.TopStart).size(width = 140.dp, height = 96.dp))

        Column(Modifier.align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Chip("LAP", "${Hud.lap}/${Game.LAPS}")
                Chip("POSISI", "${Hud.rank}/${Hud.total}")
            }
            if (Hud.status.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(Hud.status, color = Color.White, fontSize = 11.sp,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Panel).padding(horizontal = 10.dp, vertical = 3.dp))
            }
        }

        Column(Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.clip(RoundedCornerShape(16.dp)).background(Panel).padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text("${Hud.speed}", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.width(4.dp))
                    Text("km/j", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
                }
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(Panel).clickable { onExit() },
                    contentAlignment = Alignment.Center
                ) { Text("✕", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.width(150.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Panel)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(Hud.boost.coerceIn(0f, 1f))
                    .background(Brush.horizontalGradient(listOf(Orange, Red))))
            }
        }

        if (Hud.count.isNotEmpty()) {
            Text(Hud.count, Modifier.align(Alignment.Center), color = Color.White, fontSize = 96.sp, fontWeight = FontWeight.Black)
        }
        if (Hud.finished) {
            Column(
                Modifier.align(Alignment.Center).clip(RoundedCornerShape(24.dp)).background(Panel).padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("SELESAI!", color = Orange, fontSize = 40.sp, fontWeight = FontWeight.Black)
                Text("Posisi ${Hud.rank} dari ${Hud.total}", color = Color.White, fontSize = 20.sp)
                Spacer(Modifier.height(12.dp))
                Box(Modifier.width(200.dp)) { BigButton("MENU", Blue) { onExit() } }
            }
        }

        Row(Modifier.align(Alignment.BottomStart), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            HoldButton("◀", 94.dp, Blue) { Input.left = it }
            HoldButton("▶", 94.dp, Blue) { Input.right = it }
        }
        Row(
            Modifier.align(Alignment.BottomEnd),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HoldButton("NOS", 74.dp, Orange) { Input.boost = it }
                HoldButton("REM", 74.dp, Red) { Input.brake = it }
            }
            HoldButton("GAS", 122.dp, Green) { Input.gas = it }
        }
    }
}
