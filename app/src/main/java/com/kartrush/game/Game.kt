package com.kartrush.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.*

val TWO_PI = (2.0 * PI).toFloat()
val KART_COLORS = listOf(
    floatArrayOf(0.90f, 0.12f, 0.12f), floatArrayOf(0.15f, 0.45f, 0.95f),
    floatArrayOf(0.95f, 0.75f, 0.10f), floatArrayOf(0.15f, 0.75f, 0.30f),
    floatArrayOf(0.70f, 0.25f, 0.90f), floatArrayOf(0.95f, 0.45f, 0.10f)
)

object Input {
    @Volatile var left = false
    @Volatile var right = false
    @Volatile var gas = false
    @Volatile var brake = false
    @Volatile var boost = false
}

data class Dot(val x: Float, val z: Float, val c: Int)

object Hud {
    var speed by mutableIntStateOf(0)
    var lap by mutableIntStateOf(1)
    var rank by mutableIntStateOf(1)
    var total by mutableIntStateOf(1)
    var boost by mutableFloatStateOf(1f)
    var count by mutableStateOf("")
    var finished by mutableStateOf(false)
    var status by mutableStateOf("")
    var dots by mutableStateOf(listOf<Dot>())
}

object Track {
    const val A = 130f
    const val B = 85f
    const val ROAD = 7f

    fun offset(x: Float, z: Float): Float {
        val r = sqrt((x / A) * (x / A) + (z / B) * (z / B))
        return abs(r - 1f) * 95f
    }

    fun height(x: Float, z: Float): Float {
        val d = offset(x, z)
        val hills = 14f * sin(x * 0.035f) * cos(z * 0.03f) +
            22f * sin(x * 0.012f + z * 0.017f) + 6f * sin(x * 0.09f) * sin(z * 0.08f) + 12f
        val t = ((d - ROAD - 1f) / 24f).coerceIn(0f, 1f)
        val s = t * t * (3f - 2f * t)
        return max(hills, -3f) * s
    }
}

object Game {
    const val LAPS = 3
    var x = 0f; var z = 0f; var h = 0f; var y = 0f
    var speed = 0f; var steer = 0f
    var p = 0f; private var prevTheta = 0f
    var boostE = 1f
    var countdown = 3.5f
    var finished = false
    @Volatile var pendingSlot = -1
    private var hudT = 0f
    private var netT = 0f

    fun reset() {
        finished = false; boostE = 1f; countdown = 3.5f; steer = 0f
        placeAt(0)
    }

    fun placeAt(slot: Int) {
        val row = slot / 2
        val side = if (slot % 2 == 0) -1f else 1f
        val th = -0.04f - 0.035f * row
        val cx = Track.A * cos(th); val cz = Track.B * sin(th)
        var tx = -Track.A * sin(th); var tz = Track.B * cos(th)
        val l = sqrt(tx * tx + tz * tz); tx /= l; tz /= l
        x = cx + tz * side * 2.5f; z = cz - tx * side * 2.5f
        h = atan2(tx, tz); speed = 0f
        y = Track.height(x, z)
        prevTheta = th; p = th
    }

    fun update(dt: Float) {
        if (pendingSlot >= 0) { placeAt(pendingSlot); countdown = max(countdown, 3f); pendingSlot = -1 }
        if (countdown > 0f) countdown -= dt
        val go = countdown <= 0f && !finished

        val tgt = (if (Input.right) 1f else 0f) - (if (Input.left) 1f else 0f)
        steer += (tgt - steer) * min(1f, 9f * dt)

        val off = Track.offset(x, z) > Track.ROAD + 1.5f
        val boosting = go && Input.boost && boostE > 0.02f
        boostE = if (boosting) max(0f, boostE - 0.45f * dt) else min(1f, boostE + 0.12f * dt)
        var maxS = if (off) 15f else 38f
        if (boosting) maxS *= 1.5f

        if (go && Input.gas) speed += (if (boosting) 45f else 22f) * dt
        else if (go && Input.brake) speed -= 45f * dt
        else speed -= speed * 0.6f * dt
        if (finished) speed -= speed * 1.5f * dt
        if (speed > maxS) speed -= (speed - maxS) * min(1f, 3f * dt)
        speed = max(speed, -8f)

        h -= steer * 1.9f * (speed / 14f).coerceIn(-1f, 1f) * dt
        x = (x + sin(h) * speed * dt).coerceIn(-205f, 205f)
        z = (z + cos(h) * speed * dt).coerceIn(-205f, 205f)
        y += (Track.height(x, z) - y) * min(1f, 12f * dt)

        val th = atan2(z / Track.B, x / Track.A)
        var d = th - prevTheta
        if (d > PI) d -= TWO_PI
        if (d < -PI) d += TWO_PI
        p += d; prevTheta = th
        if (!finished && p >= LAPS * TWO_PI) finished = true

        Net.tick(dt)
        netT += dt
        if (netT >= 0.066f) { netT = 0f; Net.sendState(x, z, h, p, speed) }

        hudT += dt
        if (hudT >= 0.08f) { hudT = 0f; updateHud() }
    }

    private fun updateHud() {
        Hud.speed = (abs(speed) * 3.6f).toInt()
        Hud.lap = (floor(p / TWO_PI).toInt() + 1).coerceIn(1, LAPS)
        val remotes = Net.remotes.values.toList()
        Hud.rank = 1 + remotes.count { it.p > p + 0.01f }
        Hud.total = 1 + remotes.size
        Hud.boost = boostE
        Hud.finished = finished
        Hud.count = when {
            countdown > 2.5f -> "3"
            countdown > 1.5f -> "2"
            countdown > 0.5f -> "1"
            countdown > -0.7f -> "GO!"
            else -> ""
        }
        Hud.dots = listOf(Dot(x, z, -1)) + remotes.map { Dot(it.x, it.z, it.id % KART_COLORS.size) }
    }
}
