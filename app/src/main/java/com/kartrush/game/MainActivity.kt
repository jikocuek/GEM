package com.kartrush.game

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val c = WindowInsetsControllerCompat(window, window.decorView)
        c.hide(WindowInsetsCompat.Type.systemBars())
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) { App() }
        }
    }

    override fun onDestroy() {
        Net.close()
        super.onDestroy()
    }
}

@Composable
fun App() {
    var inRace by remember { mutableStateOf(false) }
    if (!inRace) {
        MenuScreen { online, name, url, room ->
            Game.reset()
            if (online) Net.connect(url, room, name.ifBlank { "Pemain" }) else Net.close()
            inRace = true
        }
    } else {
        BackHandler { Net.close(); inRace = false }
        RaceScreen(onExit = { Net.close(); inRace = false })
    }
}
