package com.kartrush.game

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*
import kotlin.random.Random

class GameSurface(ctx: Context) : GLSurfaceView(ctx) {
    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(SafeChooser())
        preserveEGLContextOnPause = true
        setRenderer(GameRenderer())
    }
}


// Pilih konfigurasi layar terbaik yang didukung HP (depth 24 -> 16, MSAA bila ada)
private class SafeChooser : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val tries = listOf(intArrayOf(24, 4), intArrayOf(24, 0), intArrayOf(16, 0))
        for (t in tries) {
            val spec = intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, 4,
                EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, t[0],
                EGL10.EGL_SAMPLE_BUFFERS, if (t[1] > 0) 1 else 0,
                EGL10.EGL_SAMPLES, t[1],
                EGL10.EGL_NONE
            )
            val n = IntArray(1); val cfg = arrayOfNulls<EGLConfig>(1)
            if (egl.eglChooseConfig(display, spec, cfg, 1, n) && n[0] > 0 && cfg[0] != null) return cfg[0]!!
        }
        val spec = intArrayOf(EGL10.EGL_RENDERABLE_TYPE, 4, EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_NONE)
        val n = IntArray(1); val cfg = arrayOfNulls<EGLConfig>(1)
        egl.eglChooseConfig(display, spec, cfg, 1, n)
        return cfg[0]!!
    }
}

private class Mesh(val vao: Int, val count: Int, val indexed: Boolean)

private const val VS = """#version 300 es
layout(location=0) in vec3 aPos;
layout(location=1) in vec3 aNor;
layout(location=2) in vec3 aCol;
uniform mat4 uVP;
uniform mat4 uModel;
out vec3 vNor; out vec3 vCol; out float vDist;
void main(){
  vec4 w = uModel * vec4(aPos,1.0);
  vNor = mat3(uModel) * aNor;
  vCol = aCol;
  gl_Position = uVP * w;
  vDist = gl_Position.w;
}"""

private const val FS = """#version 300 es
precision mediump float;
in vec3 vNor; in vec3 vCol; in float vDist;
uniform vec3 uSun; uniform vec3 uFog;
out vec4 o;
void main(){
  vec3 n = normalize(vNor);
  float d = max(dot(n,uSun),0.0);
  float hemi = 0.5 + 0.5*n.y;
  vec3 c = vCol * (0.30*hemi + 0.85*d);
  float f = clamp((vDist-90.0)/280.0, 0.0, 1.0);
  c = mix(c, uFog, f*f);
  c = pow(c, vec3(0.92));
  o = vec4(c,1.0);
}"""

class GameRenderer : GLSurfaceView.Renderer {
    private var prog = 0
    private var uVP = 0; private var uModel = 0; private var uSun = 0; private var uFog = 0
    private lateinit var cube: Mesh
    private lateinit var terrain: Mesh
    private val proj = FloatArray(16); private val view = FloatArray(16); private val vp = FloatArray(16)
    private var aspect = 2f
    private var last = 0L
    private var camH = 0f
    private val fog = floatArrayOf(0.62f, 0.78f, 0.95f)
    private class Tree(val x: Float, val y: Float, val z: Float, val s: Float)
    private val trees = ArrayList<Tree>()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(fog[0], fog[1], fog[2], 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        prog = program(VS, FS)
        uVP = GLES30.glGetUniformLocation(prog, "uVP")
        uModel = GLES30.glGetUniformLocation(prog, "uModel")
        uSun = GLES30.glGetUniformLocation(prog, "uSun")
        uFog = GLES30.glGetUniformLocation(prog, "uFog")
        cube = buildCube()
        terrain = buildTerrain()
        val rnd = Random(7)
        repeat(400) {
            val x = rnd.nextFloat() * 400f - 200f; val z = rnd.nextFloat() * 400f - 200f
            val y = Track.height(x, z)
            if (Track.offset(x, z) > Track.ROAD + 7f && y < 20f && trees.size < 220)
                trees.add(Tree(x, y, z, 0.8f + rnd.nextFloat() * 0.9f))
        }
        last = System.nanoTime()
        camH = Game.h
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        GLES30.glViewport(0, 0, w, h)
        aspect = w.toFloat() / max(1, h)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = min((now - last) / 1e9f, 0.05f); last = now
        Game.update(dt)

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        var dh = Game.h - camH
        while (dh > PI) dh -= TWO_PI
        while (dh < -PI) dh += TWO_PI
        camH += dh * min(1f, 5f * dt)
        val fx = sin(camH); val fz = cos(camH)
        val ex = Game.x - fx * 9f; val ez = Game.z - fz * 9f
        val ey = max(Game.y + 4.2f, Track.height(ex, ez) + 1.8f)
        Matrix.perspectiveM(proj, 0, 58f + abs(Game.speed) * 0.35f, aspect, 0.5f, 600f)
        Matrix.setLookAtM(view, 0, ex, ey, ez, Game.x + fx * 5f, Game.y + 1.2f, Game.z + fz * 5f, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)

        GLES30.glUseProgram(prog)
        GLES30.glUniformMatrix4fv(uVP, 1, false, vp, 0)
        GLES30.glUniform3f(uSun, 0.42f, 0.80f, 0.30f)
        GLES30.glUniform3f(uFog, fog[0], fog[1], fog[2])

        val id = FloatArray(16); Matrix.setIdentityM(id, 0)
        GLES30.glUniformMatrix4fv(uModel, 1, false, id, 0)
        GLES30.glBindVertexArray(terrain.vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, terrain.count, GLES30.GL_UNSIGNED_SHORT, 0)

        GLES30.glBindVertexArray(cube.vao)
        for (t in trees) {
            val m = FloatArray(16)
            box(m, id, t.x, t.y + 1f * t.s, t.z, 0.5f * t.s, 2f * t.s, 0.5f * t.s, 0.35f, 0.22f, 0.10f)
            box(m, id, t.x, t.y + 3.2f * t.s, t.z, 2.4f * t.s, 2.6f * t.s, 2.4f * t.s, 0.12f, 0.38f, 0.14f)
            box(m, id, t.x, t.y + 4.6f * t.s, t.z, 1.4f * t.s, 1.8f * t.s, 1.4f * t.s, 0.16f, 0.46f, 0.18f)
        }
        drawKart(Game.x, Game.y, Game.z, Game.h, KART_COLORS[(max(Net.myId, 0)) % KART_COLORS.size], Game.speed)
        for (r in Net.remotes.values) {
            if (!r.ready) continue
            drawKart(r.x, Track.height(r.x, r.z), r.z, r.h, KART_COLORS[r.id % KART_COLORS.size], 0f)
        }
    }

    private fun drawKart(x: Float, y: Float, z: Float, h: Float, c: FloatArray, speed: Float) {
        val ahead = 1.6f
        val hf = Track.height(x + sin(h) * ahead, z + cos(h) * ahead)
        val hb = Track.height(x - sin(h) * ahead, z - cos(h) * ahead)
        val pitch = Math.toDegrees(atan2(hf - hb, ahead * 2f).toDouble()).toFloat()
        val base = FloatArray(16)
        Matrix.setIdentityM(base, 0)
        Matrix.translateM(base, 0, x, y + 0.45f, z)
        Matrix.rotateM(base, 0, Math.toDegrees(h.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(base, 0, -pitch, 1f, 0f, 0f)
        val m = FloatArray(16)
        box(m, base, 0f, 0.25f, 0f, 1.7f, 0.5f, 3.2f, c[0], c[1], c[2])
        box(m, base, 0f, 0.7f, -0.4f, 1.0f, 0.5f, 1.2f, c[0] * 0.7f, c[1] * 0.7f, c[2] * 0.7f)
        box(m, base, 0f, 0.55f, 1.1f, 1.2f, 0.2f, 0.9f, 0.95f, 0.95f, 0.95f)
        box(m, base, 0f, 0.75f, -1.7f, 1.9f, 0.18f, 0.5f, 0.12f, 0.12f, 0.14f)
        for (sx in floatArrayOf(-1f, 1f)) for (sz in floatArrayOf(-1.1f, 1.2f)) {
            box(m, base, sx * 1.0f, 0.0f, sz, 0.45f, 0.9f, 0.9f, 0.08f, 0.08f, 0.09f)
        }
        box(m, base, 0f, 0.95f, -0.4f, 0.55f, 0.35f, 0.5f, 0.98f, 0.8f, 0.65f)
    }

    private fun box(m: FloatArray, base: FloatArray, tx: Float, ty: Float, tz: Float,
                    sx: Float, sy: Float, sz: Float, r: Float, g: Float, b: Float) {
        System.arraycopy(base, 0, m, 0, 16)
        Matrix.translateM(m, 0, tx, ty, tz)
        Matrix.scaleM(m, 0, sx, sy, sz)
        GLES30.glUniformMatrix4fv(uModel, 1, false, m, 0)
        GLES30.glVertexAttrib3f(2, r, g, b)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, cube.count)
    }

    // ---------- mesh builders ----------
    private fun fbuf(a: FloatArray) = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder())
        .asFloatBuffer().apply { put(a); position(0) }

    private fun makeMesh(v: FloatArray, idx: ShortArray?, fpv: Int): Mesh {
        val vao = IntArray(1); GLES30.glGenVertexArrays(1, vao, 0); GLES30.glBindVertexArray(vao[0])
        val vb = IntArray(1); GLES30.glGenBuffers(1, vb, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vb[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, v.size * 4, fbuf(v), GLES30.GL_STATIC_DRAW)
        val stride = fpv * 4
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0); GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 12); GLES30.glEnableVertexAttribArray(1)
        if (fpv == 9) {
            GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 24); GLES30.glEnableVertexAttribArray(2)
        } else GLES30.glDisableVertexAttribArray(2)
        if (idx != null) {
            val ib = IntArray(1); GLES30.glGenBuffers(1, ib, 0)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ib[0])
            val bb = ByteBuffer.allocateDirect(idx.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
            bb.put(idx); bb.position(0)
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, idx.size * 2, bb, GLES30.GL_STATIC_DRAW)
        }
        GLES30.glBindVertexArray(0)
        return Mesh(vao[0], if (idx != null) idx.size else v.size / fpv, idx != null)
    }

    private fun buildCube(): Mesh {
        val out = ArrayList<Float>()
        for (a in 0..2) for (s in floatArrayOf(-1f, 1f)) {
            val u = (a + 1) % 3; val w = (a + 2) % 3
            fun vert(su: Float, sw: Float) {
                val p = FloatArray(3); p[a] = 0.5f * s; p[u] = 0.5f * su; p[w] = 0.5f * sw
                val n = FloatArray(3); n[a] = s
                out.add(p[0]); out.add(p[1]); out.add(p[2]); out.add(n[0]); out.add(n[1]); out.add(n[2])
            }
            vert(-1f, -1f); vert(1f, -1f); vert(1f, 1f)
            vert(-1f, -1f); vert(1f, 1f); vert(-1f, 1f)
        }
        return makeMesh(out.toFloatArray(), null, 6)
    }

    private fun mix(a: FloatArray, b: FloatArray, t: Float) =
        floatArrayOf(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t)

    private fun buildTerrain(): Mesh {
        val n = 220; val size = 440f; val half = size / 2f; val step = size / n
        val v = FloatArray((n + 1) * (n + 1) * 9)
        var k = 0
        val e = 1.2f
        for (i in 0..n) for (j in 0..n) {
            val x = -half + i * step; val z = -half + j * step
            val y = Track.height(x, z)
            var nx = -(Track.height(x + e, z) - Track.height(x - e, z))
            var nz = -(Track.height(x, z + e) - Track.height(x, z - e))
            var ny = 2f * e
            val l = sqrt(nx * nx + ny * ny + nz * nz); nx /= l; ny /= l; nz /= l
            val d = Track.offset(x, z)
            val noise = 0.5f + 0.5f * sin(x * 0.7f) * sin(z * 0.9f + x * 0.2f)
            val col: FloatArray = when {
                d < Track.ROAD -> floatArrayOf(0.20f + noise * 0.03f, 0.20f + noise * 0.03f, 0.22f + noise * 0.03f)
                d < Track.ROAD + 1.6f -> {
                    val th = atan2(z / Track.B, x / Track.A)
                    if ((floor(th * 45f).toInt() and 1) == 0) floatArrayOf(0.85f, 0.1f, 0.1f) else floatArrayOf(0.92f, 0.92f, 0.92f)
                }
                else -> {
                    val grass = mix(floatArrayOf(0.16f, 0.42f, 0.12f), floatArrayOf(0.30f, 0.52f, 0.16f), noise)
                    val rock = floatArrayOf(0.48f, 0.43f, 0.38f)
                    val snow = floatArrayOf(0.92f, 0.94f, 0.97f)
                    val c1 = mix(grass, rock, ((y - 8f) / 14f).coerceIn(0f, 1f))
                    mix(c1, snow, ((y - 26f) / 8f).coerceIn(0f, 1f))
                }
            }
            v[k++] = x; v[k++] = y; v[k++] = z
            v[k++] = nx; v[k++] = ny; v[k++] = nz
            v[k++] = col[0]; v[k++] = col[1]; v[k++] = col[2]
        }
        val idx = ShortArray(n * n * 6)
        var q = 0
        for (i in 0 until n) for (j in 0 until n) {
            val a = i * (n + 1) + j; val b = a + 1; val c = a + n + 1; val d2 = c + 1
            idx[q++] = a.toShort(); idx[q++] = b.toShort(); idx[q++] = c.toShort()
            idx[q++] = b.toShort(); idx[q++] = d2.toShort(); idx[q++] = c.toShort()
        }
        return makeMesh(v, idx, 9)
    }

    private fun program(vs: String, fs: String): Int {
        fun sh(t: Int, s: String): Int {
            val i = GLES30.glCreateShader(t); GLES30.glShaderSource(i, s); GLES30.glCompileShader(i)
            val ok = IntArray(1); GLES30.glGetShaderiv(i, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) Log.e("KartRush", GLES30.glGetShaderInfoLog(i))
            return i
        }
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, sh(GLES30.GL_VERTEX_SHADER, vs))
        GLES30.glAttachShader(p, sh(GLES30.GL_FRAGMENT_SHADER, fs))
        GLES30.glLinkProgram(p)
        return p
    }
}
