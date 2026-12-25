package com.revisitly.app.ui

import android.annotation.SuppressLint
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.revisitly.app.core.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.max

/** Plays what is saved: a file with the player of the phone, a video from the net in the frame its site offers. */
class Play(private val desk: Desk, val i: Item) {
    val embed: String? = embedOf(i.url, 0.0); var on by mutableStateOf(false); var secs by mutableDoubleStateOf(0.0); var at by mutableDoubleStateOf(0.0); var wide by mutableFloatStateOf(16 / 9f); /** Why it cannot be played here. [away]: the file itself is not on this phone. */ var bad by mutableStateOf(""); var away = false; var web: WebView? = null; var webFrom by mutableStateOf<Double?>(null)
    private var p: MediaPlayer? = null; private var ready = false; private var want: Double? = null; private var surface: Surface? = null; val timed get() = embed == null || Words.videoId(i.url).isNotEmpty() || "vimeo" in i.url
    fun now(): Double = if (embed != null) at else p?.takeIf { ready }?.currentPosition?.div(1000.0) ?: at
    private fun make() { if (p != null) return; val f = desk.store.thing(i.id); if (!f.exists()) { away = true; bad = "This file is on the device you saved it with."; return }; p = MediaPlayer().apply { setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(if (Kinds.sort(i) == "video") AudioAttributes.CONTENT_TYPE_MOVIE else AudioAttributes.CONTENT_TYPE_SPEECH).build()); surface?.let { setSurface(it) }
        setOnPreparedListener { ready = true; secs = it.duration / 1000.0; want?.let { t -> it.seekTo((t * 1000).toLong(), MediaPlayer.SEEK_CLOSEST) }; it.start(); on = true }; setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) wide = w.toFloat() / h }; setOnCompletionListener { on = false; at = 0.0 }; setOnErrorListener { _, _, _ -> cannot(); true }; setOnInfoListener { _, what, _ -> if (what == MediaPlayer.MEDIA_INFO_VIDEO_NOT_PLAYING) cannot(); false }; runCatching { setDataSource(f.path); prepareAsync() }.onFailure { cannot() } } }
    private fun cannot() { stop(); bad = "This phone cannot play this kind of ${if (Kinds.sort(i) == "video") "video" else "recording"}. It is kept, and another app can." }
    fun toggle() { if (embed != null) { webFrom = webFrom ?: 0.0; return }; val m = p; if (m == null) make() else if (!ready) Unit else if (m.isPlaying) { m.pause(); on = false } else { m.start(); on = true } }
    fun seek(t: Double) { at = t; if (embed != null) { val w = web; if (w != null && webFrom != null) w.evaluateJavascript("go(${t.toInt()})", null) else webFrom = t; return }; val m = p; if (m != null && ready) { m.seekTo((t * 1000).toLong(), MediaPlayer.SEEK_CLOSEST); if (!m.isPlaying) { m.start(); on = true } } else { want = t; make() } }
    fun tick() { val m = p; if (m != null && ready) at = m.currentPosition / 1000.0 }
    /** On a new surface a film that rests shows where it is. */
    fun show(s: Surface?) { surface = s; val m = p ?: return; m.setSurface(s); if (s != null && ready && !m.isPlaying) m.seekTo((at * 1000).toLong(), MediaPlayer.SEEK_CLOSEST) }
    fun pause() { p?.let { if (ready && it.isPlaying) it.pause() }; on = false; web?.onPause() }
    fun stop() { p?.release(); p = null; ready = false; on = false }
    companion object {
        fun embedOf(url: String, from: Double): String? { val yt = Words.videoId(url); val s = from.toInt(); if (yt.isNotEmpty()) return "https://www.youtube-nocookie.com/embed/$yt?autoplay=1&playsinline=1&rel=0&enablejsapi=1&start=$s"
            Regex("vimeo\\.com/(?:video/)?(\\d+)").find(url)?.let { return "https://player.vimeo.com/video/${it.groupValues[1]}?autoplay=1&dnt=1#t=${s}s" }; Regex("open\\.spotify\\.com/(?:intl-\\w+/)?(track|album|episode|show|playlist)/(\\w+)").find(url)?.let { return "https://open.spotify.com/embed/${it.groupValues[1]}/${it.groupValues[2]}" }
            if (Regex("^https?://(www\\.|m\\.)?soundcloud\\.com/").containsMatchIn(url)) return "https://w.soundcloud.com/player/?url=" + Words.encode(url) + "&auto_play=true"; return null }
    }
}
@Composable fun rememberPlayer(desk: Desk, i: Item, from: Double? = null): Play { val p = remember(i.id) { Play(desk, i) }; DisposableEffect(p) { if (from != null) p.seek(from); val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) p.pause() }; desk.activity.lifecycle.addObserver(o); onDispose { desk.activity.lifecycle.removeObserver(o); p.stop() } }; LaunchedEffect(p.on) { while (p.on && isActive) { p.tick(); delay(if (desk.still) 500 else 120) } }; return p }

@Composable fun Player(desk: Desk, i: Item, p: Play, modifier: Modifier = Modifier, low: Boolean = false, full: Boolean = false) {
    val known = desk.looks.known[i.id]; val video = Kinds.sort(i) == "video"; val l = look; val dye = DYE.current; val on = if (l.lamp) Color(0xFF0B1D21) else Color.White
    @Composable fun Big(m: Modifier = Modifier) = Box(m.size(if (low) 58.dp else 72.dp).tap(if (p.on) "Pause" else "Play") { p.toggle() }.semantics { contentDescription = if (p.on) "Pause" else "Play" }.background(dye, CutShape(17.dp)), Alignment.Center) { if (p.on) Sign("pause", 32.dp, on, 3f) else Canvas(Modifier.size(28.dp)) { drawPath(Path().apply { moveTo(size.width * .2f, size.height * .08f); lineTo(size.width * .92f, size.height / 2); lineTo(size.width * .2f, size.height * .92f); close() }, on) } }
    if (p.bad.isNotEmpty()) { CompositionLocalProvider(LocalLook provides CINEMA) { Column(modifier.fillMaxWidth().background(Color(0xFF0A1A1E))) { Cover(desk, i, 412.dp, Modifier.fillMaxWidth().aspectRatio(if (low) 2.6f else 1.8f)); Column(Modifier.padding(20.dp, 16.dp), Arrangement.spacedBy(14.dp)) { T(p.bad, height = 1.35f); if (!p.away) Btn("Open in another app", sign = "out") { desk.outside(i) } } } }; return }
    if (p.embed != null) { val from = p.webFrom; if (from == null) Box(modifier.fillMaxWidth(), Alignment.Center) { Cover(desk, i, 412.dp, Modifier.fillMaxWidth().aspectRatio(1.6f), align = Alignment.Center); Big() } else Embed(p, from, modifier.fillMaxWidth().then(if (video) Modifier.aspectRatio(16 / 9f) else Modifier.height(232.dp))); return }
    if (video) Column(modifier.fillMaxWidth().background(Color(0xFF0A1A1E))) {
        val shown = p.on || p.at > 0; val ratio = if (shown) p.wide else if ((known?.pw ?: 0) > 0) known!!.pw.toFloat() / known.ph else 16 / 9f
        Box(if (full) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().aspectRatio(ratio.coerceIn(.72f, 2.4f)), Alignment.Center) { AndroidView({ c -> TextureView(c).apply { surfaceTextureListener = object : TextureView.SurfaceTextureListener { override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) = p.show(Surface(t)); override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) = Unit; override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean { p.show(null); return true }; override fun onSurfaceTextureUpdated(t: SurfaceTexture) = Unit } } }, Modifier.aspectRatio(ratio).clipToBounds().tap("Play or pause", sink = 0.dp) { p.toggle() }, update = { it.keepScreenOn = p.on }); if (!shown) Cover(desk, i, 412.dp, Modifier.fillMaxSize(), align = Alignment.Center); if (!p.on) Big() }
        Row(Modifier.fillMaxWidth().then(if (full) Modifier.sides() else Modifier).padding(start = 16.dp, end = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Time(desk, p, emptyList(), Modifier.weight(1f).height(56.dp), true); T(Kinds.clockOf(p.at) + " / " + Kinds.clockOf(max(p.secs, known?.secs ?: 0.0)), size = 15f, weight = 600, color = Color(0xFFEDF5F2), lines = 1); Round("whole", if (full) "Leave the full screen" else "Fill the screen", color = Color(0xFFEDF5F2)) { desk.fill(p) } }
    } else Column(modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = if (low) 18.dp else 30.dp), Arrangement.spacedBy(12.dp)) { Time(desk, p, known?.wave.orEmpty(), Modifier.fillMaxWidth().height(if (low) 88.dp else 164.dp), false); Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) { Big(); T(Kinds.clockOf(p.at) + " / " + Kinds.clockOf(max(p.secs, known?.secs ?: 0.0)), weight = 600) } }
}
/** A film over the whole screen, and back again. */
private fun Desk.fill(p: Play) { val r = reading; if (r?.id == p.i.id) { if (r.full && r.straight) activity.onBackPressedDispatcher.onBackPressed() else r.full = !r.full; return }; val at = p.now(); p.pause(); open(p.i, "t$at"); reading?.let { it.full = true; it.straight = true } }
/** Where in the recording: folded paper, coloured as far as it has been heard. A finger may go anywhere. */
@Composable private fun Time(desk: Desk, p: Play, wave: List<Int>, m: Modifier, film: Boolean) { val dye = SHEETS[desk.paperOf(p.i) and 7]; val night = look.lamp || film; val whole = max(p.secs, desk.looks.known[p.i.id]?.secs ?: 0.0)
    Canvas(m.pointerInput(whole) { awaitEachGesture { val d = awaitFirstDown(); fun go(x: Float) { if (whole > 0) p.seek((x / size.width).coerceIn(0f, 1f) * whole) }; go(d.position.x); drag(d.id) { go(it.position.x); it.consume() } } }.semantics { contentDescription = "Where in the recording"; progressBarRangeInfo = ProgressBarRangeInfo((p.at / max(whole, .1)).toFloat().coerceIn(0f, 1f), 0f..1f); setProgress { v -> p.seek(v * whole); true } }) {
        val at = if (whole > 0) p.at / whole else 0.0; val pen = Cover.Pen(drawContext.canvas.nativeCanvas); if (wave.isNotEmpty()) Cover.pleats(pen, size.width.toDouble(), size.height.toDouble(), wave, dye.toArgb(), at, night) else Cover.pleats(pen, size.width.toDouble(), size.height.toDouble(), FLAT, dye.toArgb(), at, night) } }
private val FLAT = List(48) { 34 + it * 53 % 40 }
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility") @Composable private fun Embed(p: Play, from: Double, m: Modifier) {
    AndroidView({ c -> WebView(c).apply { layoutParams = ViewGroup.LayoutParams(-1, -1); setBackgroundColor(0xFF0A1A1E.toInt()); settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.mediaPlaybackRequiresUserGesture = false; settings.allowFileAccess = false; webChromeClient = WebChromeClient(); addJavascriptInterface(Clock(p), "clock")
        loadDataWithBaseURL("https://vikramma27.github.io/revisitly/app/", """<!doctype html><meta name="viewport" content="width=device-width"><meta name="referrer" content="strict-origin-when-cross-origin"><style>html,body{margin:0;height:100%;background:#0A1A1E}iframe{border:0;width:100%;height:100%}</style><iframe id="f" src="${Play.embedOf(p.i.url, from)}" allow="autoplay;encrypted-media;fullscreen" allowfullscreen></iframe><script>
const f=document.getElementById('f'),say=m=>f.contentWindow.postMessage(JSON.stringify(m),'*'),yt=/youtube/.test(f.src);f.onload=()=>{if(yt)say({event:'listening',id:1});else say({method:'addEventListener',value:'timeupdate'})};
addEventListener('message',e=>{if(e.source!==f.contentWindow)return;let d=e.data;try{if(typeof d==='string')d=JSON.parse(d)}catch(x){return}const t=yt?d?.info?.currentTime:d?.data?.seconds;if(typeof t==='number')clock.at(t)});
function go(t){if(yt){say({event:'command',func:'seekTo',args:[t,true]});say({event:'command',func:'playVideo',args:[]})}else{say({method:'setCurrentTime',value:t});say({method:'play'})}}</script>""", "text/html", "utf-8", null); p.web = this } }, m.clipToBounds(), onRelease = { p.web = null; it.loadUrl("about:blank"); it.destroy() })
}
private class Clock(private val p: Play) { private val hand = android.os.Handler(android.os.Looper.getMainLooper()); @android.webkit.JavascriptInterface fun at(t: Double) { hand.post { p.at = t } } }
