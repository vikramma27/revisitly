package com.revisitly.app.world

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.util.Log
import android.view.Choreographer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The files of the world, the same ones the browser uses. */
class WorldFiles(c: Context) {
    private fun text(c: Context, n: String) = c.assets.open(n).bufferedReader().use { it.readText() }
    val sky = SkyFile(text(c, "sky.json")); val bird = BirdFile(text(c, "bird.json"))
    val shaders = text(c, "world.glsl").replace("\r", "").split(Regex("(?m)^//@ ")).drop(1).associate { it.substringBefore('\n').trim() to it.substringAfter('\n') }
    val land by lazy { ridgeMesh() }
}

/** Draws the world with OpenGL ES 3: sky, five sheets of land, all birds in one go. [bare]: only birds, over whatever lies behind. */
private class Painter(private val world: World, private val files: WorldFiles, private val bare: Boolean) : GLSurfaceView.Renderer {
    private class Program(val id: Int) { val at = HashMap<String, Int>(); operator fun get(n: String) = at.getOrPut(n) { glGetUniformLocation(id, n) } }
    private lateinit var sky: Program; private lateinit var ridge: Program; private lateinit var bird: Program
    private val vao = IntArray(3); private var buffer = 0; private var landCount = 0; private var birdCount = 0; private var last = 0L; private var surfaceW = 1; private var surfaceH = 1
    private val data = FloatArray(World.MOST * 16 + 160); private val bytes = floats(data.size); private val v3 = FloatArray(3)

    private fun floats(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private fun program(name: String): Program {
        val p = glCreateProgram()
        for ((kind, ext) in listOf(GL_VERTEX_SHADER to "vert", GL_FRAGMENT_SHADER to "frag")) { val s = glCreateShader(kind); glShaderSource(s, files.shaders.getValue("common") + files.shaders.getValue("$name.$ext")); glCompileShader(s); val ok = IntArray(1); glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0); check(ok[0] != 0) { "$name.$ext: " + glGetShaderInfoLog(s) }; glAttachShader(p, s) }
        glLinkProgram(p); val ok = IntArray(1); glGetProgramiv(p, GL_LINK_STATUS, ok, 0); check(ok[0] != 0) { name + ": " + glGetProgramInfoLog(p) }; return Program(p)
    }
    private fun mesh(v: Int, f: FloatArray, parts: List<IntArray>, stride: Int) { val b = IntArray(1); glGenBuffers(1, b, 0); glBindVertexArray(vao[v]); glBindBuffer(GL_ARRAY_BUFFER, b[0]); glBufferData(GL_ARRAY_BUFFER, f.size * 4, floats(f.size).put(f).also { it.position(0) }, GL_STATIC_DRAW); for ((i, n, o) in parts) { glEnableVertexAttribArray(i); glVertexAttribPointer(i, n, GL_FLOAT, false, stride, o) } }

    override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) { try {
        world.broken = false; if (!bare) { sky = program("sky"); ridge = program("ridge") }; bird = program("bird"); glGenVertexArrays(3, vao, 0)
        if (!bare) { mesh(1, files.land, listOf(intArrayOf(0, 3, 0), intArrayOf(1, 4, 12), intArrayOf(2, 3, 28)), 40); landCount = files.land.size / 10 }
        mesh(2, files.bird.mesh, listOf(intArrayOf(0, 3, 0), intArrayOf(1, 3, 12), intArrayOf(2, 3, 24)), 36); birdCount = files.bird.mesh.size / 9
        val b = IntArray(1); glGenBuffers(1, b, 0); buffer = b[0]; glBindBuffer(GL_ARRAY_BUFFER, buffer); glBufferData(GL_ARRAY_BUFFER, data.size * 4, null, GL_DYNAMIC_DRAW); for (k in 0..3) { glEnableVertexAttribArray(3 + k); glVertexAttribPointer(3 + k, 4, GL_FLOAT, false, 64, k * 16); glVertexAttribDivisor(3 + k, 1) }
        glBindVertexArray(0); glEnable(GL_DEPTH_TEST); glDepthFunc(GL_LEQUAL); glDisable(GL_CULL_FACE); world.dirty = true; last = 0
    } catch (e: Exception) { Log.w("Revisitly", "Without the moving world: ${e.message}"); world.broken = true; world.finishAll() } }
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { surfaceW = w; surfaceH = h; world.dirty = true }

    private fun use(p: Program) {
        glUseProgram(p.id); glUniformMatrix4fv(p["uView"], 1, false, world.view, 0); glUniform3f(p["uEye"], world.eye[0].toFloat(), world.eye[1].toFloat(), world.eye[2].toFloat()); glUniform3f(p["uSunDir"], world.sun[0].toFloat(), world.sun[1].toFloat(), world.sun[2].toFloat())
        world.light.colours.forEachIndexed { i, c -> glUniform3f(p[NAMES[i]], c[0].toFloat(), c[1].toFloat(), c[2].toFloat()) }
        glUniform1f(p["uGlow"], world.light.glow.toFloat()); glUniform1f(p["uMoon"], world.light.moon.toFloat()); glUniform1f(p["uTime"], (world.time % 3600).toFloat()); glUniform1f(p["uGrain"], .022f)
    }
    override fun onDrawFrame(gl: GL10?) {
        if (world.broken) { glClearColor(0f, 0f, 0f, 0f); glClear(GL_COLOR_BUFFER_BIT); return }
        val now = System.nanoTime(); val dt = if (last == 0L) .034 else min((now - last) / 1e9, .05); last = now
        synchronized(world) {
            world.step(dt); glViewport(0, 0, surfaceW, surfaceH); if (bare) glClearColor(0f, 0f, 0f, 0f); glClear(GL_DEPTH_BUFFER_BIT or GL_COLOR_BUFFER_BIT)
            if (!bare) { glDisable(GL_DEPTH_TEST); glBindVertexArray(vao[0]); use(sky); glUniformMatrix4fv(sky["uUnview"], 1, false, world.unview, 0); glDrawArrays(GL_TRIANGLES, 0, 3); glEnable(GL_DEPTH_TEST); glBindVertexArray(vao[1]); use(ridge); glDrawArrays(GL_TRIANGLES, 0, landCount) }
            var n = 0; var pages: ArrayList<Bird>? = null
            for (b in world.flock.birds) { if (b.hidden || (bare && b.mode != Mode.HELD)) continue; if (b.fold < 1) { (pages ?: ArrayList<Bird>().also { pages = it }) += b; continue }; if (n < World.MOST) world.put(data, n++, b) }
            glBindVertexArray(vao[2]); glBindBuffer(GL_ARRAY_BUFFER, buffer); use(bird); glUniform2f(bird["uHinge"], files.bird.hinge[0].toFloat(), files.bird.hinge[1].toFloat()); glUniform2f(bird["uTip"], files.bird.tip[0].toFloat(), files.bird.tip[1].toFloat()); val s = world.sheetInk; glUniform3f(bird["uSheetInk"], s[0].toFloat(), s[1].toFloat(), s[2].toFloat()); glUniform2f(bird["uCard"], 0f, 0f)
            if (n > 0) draw(n); pages?.forEach { b -> world.put(data, 0, b); glUniform2f(bird["uCard"], b.cardW, b.cardH); draw(1) }; glBindVertexArray(0)
        }
    }
    private fun draw(n: Int) { bytes.position(0); bytes.put(data, 0, n * 16); bytes.position(0); glBufferSubData(GL_ARRAY_BUFFER, 0, n * 64, bytes); glDrawArraysInstanced(GL_TRIANGLES, 0, birdCount, n) }
    private companion object { val NAMES = SKY_NAMES.map { "u" + it.replaceFirstChar(Char::uppercaseChar) } }
}

/** The surface behind (or, [bare], in front of) the page. Draws only while it is seen, and slowly when nothing happens. */
@SuppressLint("ViewConstructor")
class WorldView(c: Context, private val world: World, files: WorldFiles, private val bare: Boolean = false) : GLSurfaceView(c), Choreographer.FrameCallback {
    private var on = false; private var drawn = 0L; private var sharp = 1f; private var slow = 0f; private val density = resources.displayMetrics.density; private var tick = 0L
    init {
        setEGLContextClientVersion(3); setEGLConfigChooser(Chooser(if (bare) 8 else 0)); preserveEGLContextOnPause = true; if (bare) { setZOrderOnTop(true); holder.setFormat(PixelFormat.TRANSLUCENT) }
        setRenderer(Painter(world, files, bare)); renderMode = RENDERMODE_WHEN_DIRTY; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; isFocusable = false
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { super.onLayout(changed, l, t, r, b); if (r > l && b > t) { world.size(r - l, b - t); fit() } }
    /** Two and a half points for each unit of the design are sharp enough for paper; on a slow phone fewer. */
    private fun fit() { val k = min(1f, 2.5f / density) * sharp; holder.setFixedSize(max(1, (width * k).roundToInt()), max(1, (height * k).roundToInt())) }
    override fun onResume() { super.onResume(); on = true; drawn = 0; world.dirty = true; world.wake(); Choreographer.getInstance().postFrameCallback(this) }
    override fun onPause() { on = false; Choreographer.getInstance().removeFrameCallback(this); world.finishAll(); super.onPause() }
    override fun doFrame(t: Long) {
        if (!on) return; Choreographer.getInstance().postFrameCallback(this); val step = if (tick == 0L) 0f else (t - tick) / 1e6f; tick = t; val since = (t - drawn) / 1e6f
        if (world.still) { if (world.dirty) requestRender(); return }
        if (since < (if (world.busy) 14f else 31f)) return; drawn = t; requestRender()
        if (step in 1f..200f && world.busy) { slow += ((if (step > 26f) 1f else 0f) - slow) * .03f; if (slow > .7f && sharp > .55f) { sharp -= .15f; slow = .2f; fit() } }
    }
    private class Chooser(private val alpha: Int) : EGLConfigChooser {
        override fun chooseConfig(egl: EGL10, d: EGLDisplay): EGLConfig {
            for (samples in intArrayOf(4, 2, 0)) for (depth in intArrayOf(24, 16)) { val want = intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, alpha, EGL10.EGL_DEPTH_SIZE, depth, EGL10.EGL_RENDERABLE_TYPE, 0x40, EGL10.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL10.EGL_SAMPLES, samples, EGL10.EGL_NONE)
                val n = IntArray(1); val got = arrayOfNulls<EGLConfig>(1); if (egl.eglChooseConfig(d, want, got, 1, n) && n[0] > 0) got[0]?.let { return it } }
            error("no surface for the world")
        }
    }
}
