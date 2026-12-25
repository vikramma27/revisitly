package com.revisitly.app.world

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.*
import android.opengl.GLES30.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig as Egl10Config
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * What is printed on the paper of a thing. Called on the screen's thread; [ready] may be called at once or later, from any thread, with a square picture of [size] pixels (null: it has none).
 * [long]: how much longer the page is than its square, in halves of the square: above 0 downwards, below 0 to the right. The whole page is squeezed into the picture. The world takes the picture and frees it.
 */
fun interface Printer { fun print(id: String, size: Int, long: Double, ready: (Bitmap?) -> Unit) }
class WorldFiles(val bird: BirdFile, val sky: SkyFile, val glsl: String)

/** Draws the world with OpenGL ES 3. One thread and one context draw both layers: the land with its birds, and in front of the pages what is being folded. */
class Painter(private val world: World, private val files: WorldFiles, private val queue: (Runnable) -> Unit) : GLSurfaceView.Renderer {
    @Volatile var printer: Printer? = null; set(x) { field = x; anew = true; world.touch() }
    @Volatile private var anew = false
    /** Pictures drawn since the start, and what the graphics chip says it is. */
    @Volatile var drawn = 0; private set; @Volatile var chip = ""; private set
    private class Prog(val id: Int) { private val at = HashMap<String, Int>(); init { val n = IntArray(1); glGetProgramiv(id, GL_ACTIVE_UNIFORMS, n, 0); val a = IntArray(1); val b = IntArray(1); for (i in 0 until n[0]) { val name = glGetActiveUniform(id, i, a, 0, b, 0); at[name.removeSuffix("[0]")] = glGetUniformLocation(id, name) } }; operator fun get(n: String): Int = at[n] ?: -1 }
    private val shot = Shot(); private lateinit var sky: Prog; private lateinit var ridge: Prog; private lateinit var bird: Prog; private var empty = 0; private var land = 0; private var landCount = 0; private var birds = 0; private var birdCount = 0; private var buffer = 0; private var own = 0; private var pleats = IntArray(0); private var laid: List<Root>? = null
    private val numbers: FloatBuffer = ByteBuffer.allocateDirect((World.MOST + 48) * Shot.STRIDE * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); private val depth = intArrayOf(GL_DEPTH); private var w = 1; private var h = 1; private var frame = 0; private var asks = 0; private var lost = true
    private var prints: Prints? = null; private var sheets: Prints? = null; private val old = ArrayList<Prints>()

    // ---------- prints: a few layers, the one used longest ago gives way
    private inner class Prints(val size: Int, layers: Int) {
        inner class Slot(val k: Int) { var bird: Bird? = null; var version = -1; var used = -9; var ready = false; var none = false }
        private val slots = Array(layers) { Slot(it) }; val tex = one { glGenTextures(1, it, 0) }; private var bytes: ByteBuffer? = null; private var dead = false
        init {
            glBindTexture(GL_TEXTURE_2D_ARRAY, tex); glTexStorage3D(GL_TEXTURE_2D_ARRAY, 32 - Integer.numberOfLeadingZeros(size), GL_RGBA8, size, size, layers); glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR); glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
            glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE); if (glGetString(GL_EXTENSIONS)?.contains("texture_filter_anisotropic") == true) glTexParameterf(GL_TEXTURE_2D_ARRAY, 0x84FE, 4f)
        }
        /** Which layer holds the print of this bird. Asks for it when it is not there; -1 while there is none. */
        fun layer(b: Bird, version: Int, long: Double, keep: Boolean): Int {
            var s: Slot? = null; var old: Slot? = null; for (i in slots.indices) { val x = slots[i]; if (x.bird === b) s = x; if (old == null || x.used < old.used) old = x }
            if (s == null) { val o = old!!; if (frame - o.used < 2 || asks >= 2) return -1; o.bird = b; o.version = -1; o.ready = false; o.none = false; s = o }
            s.used = frame; if (s.version != version && asks < 2) { asks++; s.version = version; s.none = false; if (!keep) s.ready = false; ask(s, b, version, long) }; return if (s.ready) s.k else -1
        }
        fun anew() { for (x in slots) x.version = -1 }
        fun none(b: Bird): Boolean { for (i in slots.indices) if (slots[i].bird === b) return slots[i].none; return false }
        private fun ask(s: Slot, b: Bird, version: Int, long: Double) {
            val p = printer; if (p == null) { s.none = true; return }
            world.post { p.print(b.id, size, long) { got -> queue(Runnable { if (!dead && s.bird === b && s.version == version) { if (got == null) s.none = true else { lay(s.k, got); s.ready = true }; world.touch() }; got?.recycle() }) } }
        }
        private fun lay(k: Int, got: Bitmap) {
            val b = if (got.width == size && got.height == size && got.config == Bitmap.Config.ARGB_8888) got else Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { val soft = if (got.config == Bitmap.Config.HARDWARE) got.copy(Bitmap.Config.ARGB_8888, false) else got; android.graphics.Canvas(it).drawBitmap(soft, null, android.graphics.Rect(0, 0, size, size), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)) }
            val m = bytes ?: ByteBuffer.allocateDirect(size * size * 4).order(ByteOrder.nativeOrder()).also { bytes = it }; m.clear(); b.copyPixelsToBuffer(m); m.clear(); if (b !== got) b.recycle()
            glBindTexture(GL_TEXTURE_2D_ARRAY, tex); glTexSubImage3D(GL_TEXTURE_2D_ARRAY, 0, 0, 0, k, size, size, 1, GL_RGBA, GL_UNSIGNED_BYTE, m); glGenerateMipmap(GL_TEXTURE_2D_ARRAY)
        }
        fun free() { dead = true; bytes = null; glDeleteTextures(1, intArrayOf(tex), 0) }
    }

    // ---------- what never changes
    private inline fun one(f: (IntArray) -> Unit): Int { val a = IntArray(1); f(a); return a[0] }
    private fun program(parts: Map<String, String>, name: String): Prog {
        val p = glCreateProgram()
        for ((kind, end) in listOf(GL_VERTEX_SHADER to "vert", GL_FRAGMENT_SHADER to "frag")) { val s = glCreateShader(kind); glShaderSource(s, parts.getValue("common") + parts.getValue("$name.$end")); glCompileShader(s); if (one { glGetShaderiv(s, GL_COMPILE_STATUS, it, 0) } == 0) error("$name.$end: ${glGetShaderInfoLog(s)}"); glAttachShader(p, s); glDeleteShader(s) }
        glLinkProgram(p); if (one { glGetProgramiv(p, GL_LINK_STATUS, it, 0) } == 0) error("$name: ${glGetProgramInfoLog(p)}"); return Prog(p)
    }
    private fun mesh(data: FloatArray) { glBindBuffer(GL_ARRAY_BUFFER, one { glGenBuffers(1, it, 0) }); val b = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(data); b.position(0); glBufferData(GL_ARRAY_BUFFER, data.size * 4, b, GL_STATIC_DRAW) }
    private fun part(at: Int, n: Int, stride: Int, from: Int) { glEnableVertexAttribArray(at); glVertexAttribPointer(at, n, GL_FLOAT, false, stride, from) }
    /** Which of the written birds is the first one to be drawn. */
    private fun from(k: Int) { val o = k * Shot.STRIDE * 4; val s = Shot.STRIDE * 4; for (i in 0..3) glVertexAttribPointer(3 + i, 4, GL_FLOAT, false, s, o + i * 16); glVertexAttribPointer(7, 2, GL_FLOAT, false, s, o + 64) }

    override fun onSurfaceCreated(gl: GL10?, config: Egl10Config?) {
        front?.let { EGL14.eglDestroySurface(display, it) }; frontLost(); sheets = null; old.clear(); val parts = files.glsl.split(Regex("(?m)^//@ ")).drop(1).associate { it.substringBefore('\n').trim() to it.substringAfter('\n') }; sky = program(parts, "sky"); ridge = program(parts, "ridge"); bird = program(parts, "bird"); chip = glGetString(GL_RENDERER) + ", " + glGetString(GL_VERSION)
        empty = one { glGenVertexArrays(1, it, 0) }; land = one { glGenVertexArrays(1, it, 0) }; birds = one { glGenVertexArrays(1, it, 0) }
        // The near sheets are drawn first, so that nothing is painted that they hide.
        val far = ridgeMesh(); val near = FloatArray(far.size); var o = far.size - 30; for (i in far.indices step 30) { far.copyInto(near, i, o, o + 30); o -= 30 }; landCount = far.size / 10
        glBindVertexArray(land); mesh(near); part(0, 3, 40, 0); part(1, 4, 40, 12); part(2, 3, 40, 28)
        // What is known well colours one fold each. The corners were turned round above, so each fold is found from the end.
        own = one { glGenBuffers(1, it, 0) }; glBindBuffer(GL_ARRAY_BUFFER, own); glBufferData(GL_ARRAY_BUFFER, landCount * 4, null, GL_DYNAMIC_DRAW); glEnableVertexAttribArray(3); glVertexAttribPointer(3, 4, GL_UNSIGNED_BYTE, true, 4, 0); val p = pleatOrder(far); pleats = IntArray(p.size) { landCount - 6 - p[it] }; laid = null
        glBindVertexArray(birds); mesh(files.bird.mesh); birdCount = files.bird.mesh.size / 9; part(0, 3, 36, 0); part(1, 3, 36, 12); part(2, 3, 36, 24)
        buffer = one { glGenBuffers(1, it, 0) }; glBindBuffer(GL_ARRAY_BUFFER, buffer); glBufferData(GL_ARRAY_BUFFER, numbers.capacity() * 4, null, GL_DYNAMIC_DRAW); for (i in 3..7) { glEnableVertexAttribArray(i); glVertexAttribDivisor(i, 1) }; from(0); glBindVertexArray(0)
        prints = Prints(256, 20); glDepthFunc(GL_LEQUAL); glDisable(GL_CULL_FACE); lost = false
    }
    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) { w = width; h = height }

    // ---------- one picture
    private fun use(p: Prog) {
        val s = shot; glUseProgram(p.id); glUniformMatrix4fv(p["uView"], 1, false, s.view, 0); glUniform3fv(p["uEye"], 1, s.eye, 0); glUniform3fv(p["uSunDir"], 1, s.sun, 0); for (i in 0..7) { val u = p[COLOURS[i]]; if (u >= 0) glUniform3fv(u, 1, s.colours, i * 3) }
        glUniform1f(p["uGlow"], s.glow); glUniform1f(p["uMoon"], s.moon); glUniform1f(p["uTime"], s.time); glUniform1f(p["uGrain"], .022f)
    }
    private fun colour(list: List<Root>) {
        laid = list; val out = ByteBuffer.allocateDirect(landCount * 4); while (out.hasRemaining()) out.put(-1); val from = max(0, list.size - pleats.size)
        for (k in from until list.size) { val r = list[k]; val c = world.papers[r.paper and 7]; for (v in 0..5) { val at = (pleats[k - from] + v) * 4; for (i in 0..2) out.put(at + i, (c[i] * 255).toInt().toByte()); out.put(at + 3, (255 - r.deep * 255).toInt().toByte()) } }
        out.position(0); glBindBuffer(GL_ARRAY_BUFFER, own); glBufferSubData(GL_ARRAY_BUFFER, 0, landCount * 4, out)
    }
    override fun onDrawFrame(gl: GL10?) {
        if (lost) return; frame++; asks = 0; val s = shot; world.frame(s); val p = prints ?: return; if (anew) { anew = false; p.anew(); sheets?.anew() }; while (old.isNotEmpty()) old.removeAt(old.lastIndex).free(); world.roots.let { if (it !== laid) colour(it) }
        // Which print belongs to which bird; then all birds are written down once, for both layers.
        for (i in 0 until s.count) if (s.wants[i]) { val b = s.birds[i]!!; s.data[i * Shot.STRIDE + 16] = p.layer(b, b.print, b.long, true).toFloat() }
        if (s.pageCount > 0) for (i in 0 until s.pageCount) { val x = s.pages[i]; val b = x.bird!!
            if (!x.front) { x.data[16] = p.layer(b, b.print, x.long, true).toFloat(); continue }; val f = sheets ?: Prints(1024, 2).also { sheets = it }; val k = f.layer(b, b.sheet, x.long, false); x.data[16] = k.toFloat(); if (!x.begun && frontOn && (k >= 0 || f.none(b))) { world.ready(b); world.touch() } }
        numbers.clear(); numbers.put(s.data, 0, s.count * Shot.STRIDE); for (i in 0 until s.pageCount) { val d = s.pages[i].data; numbers.put(d); val k = d[16]; val a = d[15]; d[16] = -1f; d[15] = s.pages[i].shade; numbers.put(d); d[16] = k; d[15] = a }
        val n = numbers.position(); numbers.flip(); glBindVertexArray(birds); glBindBuffer(GL_ARRAY_BUFFER, buffer); if (n > 0) glBufferSubData(GL_ARRAY_BUFFER, 0, n * 4, numbers)
        glActiveTexture(GL_TEXTURE0); drawFront()

        glViewport(0, 0, w, h); glClearColor(s.colours[9], s.colours[10], s.colours[11], 1f); glDepthMask(true); glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT); glEnable(GL_DEPTH_TEST); glDisable(GL_BLEND)
        use(ridge); glUniform1fv(ridge["uLit"], 5, s.lit, 0); glBindVertexArray(land); glDrawArrays(GL_TRIANGLES, 0, landCount)
        useBird(); glBindTexture(GL_TEXTURE_2D_ARRAY, p.tex); glBindVertexArray(birds); if (s.count > 0) { from(0); glUniform4f(bird["uFlap"], 0f, 0f, 0f, 0f); glDrawArraysInstanced(GL_TRIANGLES, 0, birdCount, s.count) }
        for (i in 0 until s.pageCount) { val x = s.pages[i]; if (!x.front) page(x, s.count + i * 2) }
        use(sky); glUniformMatrix4fv(sky["uUnview"], 1, false, s.unview, 0); glBindVertexArray(empty); glDepthMask(false); glDrawArrays(GL_TRIANGLES, 0, 3); glDepthMask(true) // last: only where nothing hides it
        glInvalidateFramebuffer(GL_FRAMEBUFFER, 1, depth, 0); drawn++
    }
    private fun useBird() { val u = bird; val s = shot; use(u); glUniform1i(u["uPrints"], 0); glUniform1f(u["uFace"], 1f); glUniform2fv(u["uHinge"], 1, files.bird.hinge, 0); glUniform2fv(u["uTip"], 1, files.bird.tip, 0); glUniform3f(u["uSheetInk"], .99f, .99f, .98f); glUniform4f(u["uPlane"], 0f, 0f, 0f, 0f); glUniform3fv(u["uBack"], 1, s.back, 0) }
    private fun page(x: Shot.Page, at: Int) { from(at); glUniform4fv(bird["uFlap"], 1, x.flap, 0); glDrawArraysInstanced(GL_TRIANGLES, 0, birdCount, 1) }

    // ---------- the layer in front of the pages: there only while something folds
    private var display: EGLDisplay? = null; private var front: EGLSurface? = null; private var frontW = 0; private var frontH = 0; private var frontOn = false; private var frontFull = false
    /** The clear layer has a surface now. Only on the painter's thread. */
    fun openFront(to: SurfaceTexture, w: Int, h: Int) {
        shutFront(); if (lost) return; val d = EGL14.eglGetCurrentDisplay(); val c = EGL14.eglGetCurrentContext(); if (c == EGL14.EGL_NO_CONTEXT) return; display = d
        val id = IntArray(1); EGL14.eglQueryContext(d, c, EGL14.EGL_CONFIG_ID, id, 0); val got = arrayOfNulls<EGLConfig>(1); val n = IntArray(1); EGL14.eglChooseConfig(d, intArrayOf(EGL14.EGL_CONFIG_ID, id[0], EGL14.EGL_NONE), 0, got, 0, 1, n, 0); val config = got[0] ?: return
        val s = runCatching { EGL14.eglCreateWindowSurface(d, config, to, intArrayOf(EGL14.EGL_NONE), 0) }.getOrNull(); if (s == null || s == EGL14.EGL_NO_SURFACE) return; front = s; frontW = w; frontH = h; frontOn = true; frontFull = false; world.frontUp = true; world.touch()
    }
    private fun shutFront() { val s = front; frontLost(); if (s != null) EGL14.eglDestroySurface(display, s) }
    fun closeFront() { shutFront(); sheets?.let { if (EGL14.eglGetCurrentContext() == EGL14.EGL_NO_CONTEXT) old += it else it.free() }; sheets = null }
    private fun frontLost() { world.frontUp = false; frontOn = false; frontFull = false; front = null }
    private fun drawFront() {
        val f = front ?: return; val s = shot; if (s.frontCount == 0 && (!frontFull || s.linger)) return
        val c = EGL14.eglGetCurrentContext(); val draw = EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW); val read = EGL14.eglGetCurrentSurface(EGL14.EGL_READ); if (!EGL14.eglMakeCurrent(display, f, f, c)) { shutFront(); return }
        EGL14.eglSwapInterval(display, 0); glViewport(0, 0, frontW, frontH); glClearColor(0f, 0f, 0f, 0f); glDepthMask(true); glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT); frontFull = s.frontCount > 0
        if (frontFull) { val on = world.under
            useBird(); val t = sheets; if (t != null) glBindTexture(GL_TEXTURE_2D_ARRAY, t.tex)
            // The shadow a page and its bird throw on the page behind them.
            if (on != null) { val k = frontW / world.w; glEnable(GL_SCISSOR_TEST); glScissor((on.x * k).roundToInt(), ((world.h - on.y - on.h) * k).roundToInt(), max(0, (on.w * k).roundToInt()), max(0, (on.h * k).roundToInt()))
            glDisable(GL_DEPTH_TEST); glEnable(GL_BLEND); glBlendFuncSeparate(GL_ZERO, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
            for (i in 0 until s.pageCount) { val x = s.pages[i]; if (!x.front || !x.begun || x.shade <= .01f) continue; for (k in 0..6) { glUniform4f(bird["uPlane"], 9f * 1.012f, .05f + k * .03f + (k % 2) * .02f, -.24f - k * .035f + (k % 3) * .02f, .028f); page(x, s.count + i * 2 + 1) } }
            glDisable(GL_SCISSOR_TEST) }; glDisable(GL_BLEND); glEnable(GL_DEPTH_TEST); glUniform4f(bird["uPlane"], 0f, 0f, 0f, 0f); for (i in 0 until s.pageCount) { val x = s.pages[i]; if (x.front && x.begun) page(x, s.count + i * 2) }
        }
        glInvalidateFramebuffer(GL_FRAMEBUFFER, 1, depth, 0); val seen = EGL14.eglSwapBuffers(display, f); EGL14.eglMakeCurrent(display, draw, read, c); if (seen) world.shown() else shutFront() // what cannot be shown any more is given back, not only forgotten
    }
    private companion object { val COLOURS = SKY_NAMES.map { "u" + it.replaceFirstChar(Char::uppercaseChar) }.toTypedArray() }
}
