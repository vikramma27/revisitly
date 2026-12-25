package com.revisitly.app.world

import android.app.ActivityManager
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceHolder
import android.view.TextureView
import android.widget.FrameLayout
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

fun loadWorld(c: Context): WorldFiles { fun read(n: String) = c.assets.open(n).use { it.readBytes().decodeToString() }
    return WorldFiles(BirdFile(read("bird.json")), SkyFile(read("sky.json")), read("world.glsl")) }

/**
 * Shows the world behind the pages. Draws only when there is something to see: sixty pictures a second while something happens, thirty while birds fly, none while all of them sit, while a page covers everything or while nobody is looking.
 * [front]: a clear layer of the same size and place above the pages; without it, what is folded is drawn behind them. Whoever shows it calls [onResume] and [onPause] with its screen.
 */
class WorldView(c: Context, val world: World, files: WorldFiles, private val front: FrontView? = null) : GLSurfaceView(c) {
    private val painter = Painter(world, files) { queueEvent(it) }; private val clock = Choreographer.getInstance(); private var awake = false; private var sharp = 0.0; private val memo = c.getSharedPreferences("screen", Context.MODE_PRIVATE); private val beat = Choreographer.FrameCallback { ns -> pulse(ns / 1_000_000) }; private val hand = Handler(Looper.getMainLooper())
    /** At most so many pixels for each dp; the screen makes up the rest, which costs nothing. */
    var density = 2.0; set(x) { field = x; sharp = 0.0; fit() }
    var printer: Printer? by painter::printer
    val drawn get() = painter.drawn; val chip get() = painter.chip

    init {
        // What this phone could do the last time. After two weeks it may try once more with a sharper picture.
        val had = memo.getFloat("sharp", if ((c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice) .66f else 1f); val since = System.currentTimeMillis() - memo.getLong("since", 0); world.sharp = if (had < 1 && since > 14 * 86_400_000L && memo.contains("since")) 1.0 else had.toDouble()
        setEGLContextClientVersion(3); setEGLConfigChooser(Chooser); preserveEGLContextOnPause = true; setRenderer(painter); renderMode = RENDERMODE_WHEN_DIRTY; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        world.post = { f -> hand.post { f() } }; world.onWake = { hand.post { kick() } }; if (front != null) { world.hasFront = true; front.join(this) }
    }
    internal fun paint(f: (Painter) -> Unit) = queueEvent { f(painter) }
    private fun kick() { if (!awake) return; clock.removeFrameCallback(beat); clock.postFrameCallback(beat) }
    private fun pulse(now: Long) {
        if (!awake) return; if (world.due(now) == 0L) requestRender(); val wait = world.due(now).let { if (it == 0L) 1 else it }
        if (sharp != world.sharp) { if (told != world.sharp) { told = world.sharp; memo.edit().putFloat("sharp", told.toFloat()).putLong("since", System.currentTimeMillis()).apply() }; if (world.covered) fit() }; val pane = front?.keep(world.wantsFront, now) == true
        val next = if (pane) min(wait, 1300) else wait; if (next == World.NEVER) return; if (next > 16) clock.postFrameCallbackDelayed(beat, next - 12) else clock.postFrameCallback(beat)
    }
    internal val scale get() = min(resources.displayMetrics.density.toDouble(), density) * world.sharp / resources.displayMetrics.density
    private fun fit() { if (width == 0 || height == 0) return; sharp = world.sharp; holder.setFixedSize((width * scale).roundToInt(), (height * scale).roundToInt()) }
    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) { super.onSizeChanged(w, h, oldW, oldH); world.size(w.toDouble(), h.toDouble(), resources.displayMetrics.density.toDouble()); fit() }
    private var told = -1.0
    override fun surfaceDestroyed(holder: SurfaceHolder) { super.surfaceDestroyed(holder); if (sharp != world.sharp) fit() }
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) { super.surfaceChanged(holder, format, w, h); if (Build.VERSION.SDK_INT >= 30) runCatching { holder.surface.setFrameRate(60f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT) } }
    override fun onResume() { super.onResume(); if (!awake) { awake = true; world.stir(); kick() } }
    override fun onPause() { awake = false; clock.removeFrameCallback(beat); world.finishAll(); front?.keep(false, Long.MAX_VALUE); super.onPause() }
    override fun onDetachedFromWindow() { awake = false; clock.removeFrameCallback(beat); super.onDetachedFromWindow() }

    /** Smooth edges where the phone can do them: four looks at each pixel, else two, else one. */
    private object Chooser : GLSurfaceView.EGLConfigChooser {
        override fun chooseConfig(egl: EGL10, d: EGLDisplay): EGLConfig {
            for (looks in intArrayOf(4, 2, 0)) {
                val want = intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8, EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_RENDERABLE_TYPE, 0x40, EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT, EGL10.EGL_SAMPLE_BUFFERS, if (looks > 0) 1 else 0, EGL10.EGL_SAMPLES, looks, EGL10.EGL_NONE)
                val n = IntArray(1); val got = arrayOfNulls<EGLConfig>(32); if (!egl.eglChooseConfig(d, want, got, got.size, n) || n[0] == 0) continue; val v = IntArray(1); fun of(c: EGLConfig, k: Int): Int { egl.eglGetConfigAttrib(d, c, k, v); return v[0] }
                got.take(n[0]).filterNotNull().filter { of(it, EGL10.EGL_RED_SIZE) == 8 && of(it, EGL10.EGL_ALPHA_SIZE) == 8 }.minByOrNull { abs(of(it, EGL10.EGL_SAMPLES) - looks) * 100 + max(0, of(it, EGL10.EGL_DEPTH_SIZE) - 16) + of(it, EGL10.EGL_STENCIL_SIZE) }?.let { return it }
            }
            throw IllegalArgumentException("no way to draw")
        }
    }
}

/** The clear layer above the pages. It costs nothing until something folds: only then does it hold a surface, and a moment after the last fold it is gone again. Touches go through it. */
class FrontView(c: Context) : FrameLayout(c), TextureView.SurfaceTextureListener {
    private var world: WorldView? = null; private var pane: TextureView? = null; private var until = 0L
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
    internal fun join(w: WorldView) { world = w }
    /** Is the layer there? */
    internal fun keep(on: Boolean, now: Long): Boolean {
        if (on) { until = now + 1200; if (pane == null) pane = TextureView(context).also { it.isOpaque = false; it.surfaceTextureListener = this; addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) } }
        else if (pane != null && now > until) { removeView(pane); pane = null }
        return pane != null
    }
    override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) { val v = world ?: return; val k = v.scale; val a = (w * k).roundToInt(); val b = (h * k).roundToInt(); t.setDefaultBufferSize(a, b); v.paint { it.openFront(t, a, b) } }
    override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) = onSurfaceTextureAvailable(t, w, h)
    override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean { val v = world ?: return true; v.world.frontUp = false; v.paint { it.closeFront(); t.release() }; return false }
    override fun onSurfaceTextureUpdated(t: SurfaceTexture) { world?.world?.seen() }
}
