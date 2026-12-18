package com.kartrush.game

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.min

class Remote(val id: Int) {
    var name = ""
    var x = 0f; var z = 0f; var h = 0f
    var tx = 0f; var tz = 0f; var th = 0f
    var p = 0f
    var ready = false
}

object Net {
    private val client = OkHttpClient.Builder().pingInterval(15, TimeUnit.SECONDS).build()
    private var ws: WebSocket? = null
    @Volatile var myId = -1
    @Volatile var online = false
    val remotes = ConcurrentHashMap<Int, Remote>()

    fun connect(url: String, room: String, name: String) {
        close()
        online = true
        Hud.status = "Menghubungkan..."
        val req = try { Request.Builder().url(url.trim()).build() } catch (e: Exception) {
            Hud.status = "URL server salah"; return
        }
        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val j = JSONObject().put("t", "join").put("room", room).put("name", name)
                webSocket.send(j.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val o = JSONObject(text)
                    when (o.optString("t")) {
                        "welcome" -> {
                            myId = o.getInt("id")
                            Game.pendingSlot = o.getInt("slot")
                            Hud.status = "Online - room $room"
                        }
                        "full" -> Hud.status = "Room penuh (maks 8)"
                        "players" -> {
                            val a = o.getJSONArray("list")
                            val seen = HashSet<Int>()
                            for (i in 0 until a.length()) {
                                val q = a.getJSONObject(i)
                                val id = q.getInt("id")
                                if (id == myId) continue
                                seen.add(id)
                                val r = remotes.getOrPut(id) { Remote(id) }
                                r.name = q.optString("n")
                                r.tx = q.optDouble("x").toFloat(); r.tz = q.optDouble("z").toFloat()
                                r.th = q.optDouble("h").toFloat(); r.p = q.optDouble("p").toFloat()
                                if (!r.ready) { r.x = r.tx; r.z = r.tz; r.h = r.th; r.ready = true }
                            }
                            remotes.keys.retainAll(seen)
                        }
                    }
                } catch (_: Exception) {}
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Hud.status = "Koneksi gagal: ${t.message ?: "error"}"
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Hud.status = "Terputus"
            }
        })
    }

    fun sendState(x: Float, z: Float, h: Float, p: Float, s: Float) {
        val w = ws ?: return
        if (myId < 0) return
        w.send("{\"t\":\"state\",\"x\":$x,\"z\":$z,\"h\":$h,\"p\":$p,\"s\":$s}")
    }

    fun tick(dt: Float) {
        val k = min(1f, 12f * dt)
        for (r in remotes.values) {
            r.x += (r.tx - r.x) * k
            r.z += (r.tz - r.z) * k
            var d = r.th - r.h
            while (d > PI) d -= TWO_PI
            while (d < -PI) d += TWO_PI
            r.h += d * k
        }
    }

    fun close() {
        ws?.close(1000, null); ws = null
        myId = -1; online = false
        remotes.clear()
        Hud.status = ""
    }
}
