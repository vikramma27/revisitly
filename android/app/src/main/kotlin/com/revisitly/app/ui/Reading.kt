package com.revisitly.app.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color as Ink
import android.graphics.Canvas as Board
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.revisitly.app.core.*
import com.revisitly.app.data.Looks
import com.revisitly.app.data.Reader as Fetch
import com.revisitly.app.data.noRoom
import com.revisitly.app.data.writeWhole
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A thing opened on the whole screen, perhaps at a marked place. */
class Reading(val id: String, val where: String = "") { var web by mutableStateOf(false); /** A film without anything around it. [straight]: opened like this, so Back leads out of it. */ var full by mutableStateOf(false); var straight = false }

fun openLabel(i: Item): String = when (Kinds.sort(i)) { "video" -> "Watch it"; "audio" -> "Listen to it"; "picture" -> "See it large"; "table" -> "Open the table"; "pdf" -> "Read the PDF"; "slides" -> "See the slides"; "book" -> "Read the book"; "file" -> "Open the file"; else -> "Read it" }
fun whereName(w: String): String = when (w.firstOrNull()) { 't' -> Kinds.clockOf(w.drop(1).toDoubleOrNull() ?: 0.0); 'p' -> "Page " + w.drop(1); 'c' -> w.drop(1).split(':').let { "Cell " + Unpack.colName(it.getOrNull(2)?.toIntOrNull() ?: 0) + ((it.getOrNull(1)?.toIntOrNull() ?: 0) + 1) }; else -> "Place" }
/** Outside of the app: the page in the browser, a file in the app that belongs to it. */
fun Desk.outside(i: Item) { val a = activity; if (i.kind == "link" && i.opened == 0L) store.edit(i.id) { copy(opened = System.currentTimeMillis()) }
    runCatching { if (i.url.isNotEmpty()) a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(i.url)).putExtras(android.os.Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null); putInt("android.support.customtabs.extra.TITLE_VISIBILITY", 1) })) else scope.launch { val u = lend(i) ?: return@launch; runCatching { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(u, a.contentResolver.getType(u)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), i.title)) }.onFailure { say("There is no app that can open this file.") } } }.onFailure { say("There is no app that can open this address.") } }
fun Desk.mark(id: String, where: String, words: String = "") { store.edit(id) { copy(marks = marks + Mark(System.currentTimeMillis(), where, words.take(200))) }; feel(); play("tap"); val named = words.trim(); say("Marked: " + (if (where.startsWith("b") && named.isNotEmpty()) "“" + (if (named.length > 40) named.take(38).trimEnd() + "…" else named) + "”" else whereName(where)) + ".") }

/** The marks somebody made in a thing: a tap leads back to the place. */
@Composable fun Marks(desk: Desk, i: Item, go: (String) -> Unit) { val list = marksOf(i); if (list.isEmpty()) return; Column { list.sortedBy { it.at }.forEach { m -> Row(verticalAlignment = Alignment.CenterVertically) { Row(Modifier.weight(1f).tap(sink = 1.dp) { go(m.where) }.heightIn(min = 48.dp).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(whereName(m.where), weight = 680, color = DYE.current); if (m.words.isNotEmpty()) T(m.words, lines = 2, height = 1.3f, own = true) }
    Round("close", "Remove this mark", color = look.ink2) { desk.store.edit(i.id) { copy(marks = marks.map { if (it.at == m.at) it.copy(gone = true) else it }) }; desk.say("The mark is gone.") { desk.store.edit(i.id) { copy(marks = marks.filter { it.at != m.at } + m.copy(at = System.currentTimeMillis())) } } } } } } }

/** The page rises over everything and unfolds. The world behind it stops. */
@Composable fun Reader(desk: Desk, r: Reading) { if (inTheDark(desk.store.item(r.id))) CompositionLocalProvider(LocalLook provides CINEMA) { Opened(desk, r) } else Opened(desk, r) }
@Composable private fun Opened(desk: Desk, r: Reading) {
    val i = desk.store.item(r.id); if (i == null) { LaunchedEffect(Unit) { desk.reading = null }; return }
    val up = remember { Animatable(if (desk.still) 1f else 0f) }; val scope = rememberCoroutineScope(); val l = look; val kind = Kinds.sort(i); var going by remember { mutableStateOf(false) }; val tools = remember { Tooling(if (r.where.isNotEmpty() || i.kind == "note") 0 else desk.store.place(i.id)) }
    // Where somebody stops is kept, whichever way the page is left.
    val stay = { tools.reached?.invoke()?.let { desk.store.keepPlace(r.id, it) } }; DisposableEffect(Unit) { val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) stay() }; desk.activity.lifecycle.addObserver(o); onDispose { desk.activity.lifecycle.removeObserver(o); if (!going) stay() } }
    val leave = { if (!going) { stay(); going = true; desk.hush(); desk.covered(false); scope.launch { up.animateTo(0f, tween(if (desk.still) 1 else 240, easing = FastOutLinearInEasing)); desk.reading = null } } }
    LaunchedEffect(Unit) { up.animateTo(1f, tween(if (desk.still) 1 else 420, easing = OUT)); desk.covered(true) }; BackHandler { if (r.full && !r.straight) r.full = false else leave() }
    val film = inTheDark(i); val paper = desk.paperOf(i); val density = LocalDensity.current.density; val band = if (film) l.paper else if (l.lamp) lerp(l.paper, SHEETS[paper and 7], .36f) else lerp(SHEETS[paper and 7], Color.White, .22f); val ink = if (film || l.lamp) l.ink else Color(0xFF10211F)
    Dyed(desk.paperOf(i)) { if (r.full) Alone(desk, i); Column(Modifier.fillMaxSize().graphicsLayer { val k = 1 - up.value; if (k > 0) { translationY = k * size.height * .46f; rotationX = -34 * k; far(); transformOrigin = TransformOrigin(.5f, 0f); alpha = min(1f, up.value * 3) } }.background(l.paper).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = nameOf(i) }) {
        if (!r.full) BoxWithConstraints(Modifier.fillMaxWidth().background(band).statusBarsPadding().sides().padding(horizontal = 6.dp)) {
            // A title that is too long for its line gets two, and the buttons move closer together. Where that is still little, the bird makes way.
            val u = LocalDensity.current; val ruler = rememberTextMeasurer(); val name = nameOf(i); val line = type(weight = 620, own = true); val small = type(15f, 600); val end = tools.count.substringAfter("/ ", "")
            val long = remember(name, line, u) { with(u) { ruler.measure(name, line, softWrap = false, maxLines = 1).size.width.toDp() } }; val pages = remember(end, small, u) { if (end.isEmpty()) 0.dp else with(u) { ruler.measure("$end / $end", small, softWrap = false).size.width.toDp() } + 13.dp }
            val n = 1 + listOf(tools.contents != null, tools.aloud != null, tools.mark != null, i.kind != "note").count { it }; val close = maxWidth - 48.dp * n - pages - 48.dp < long; val button = Modifier.width(if (close) 42.dp else 48.dp); val bird = !close || maxWidth - 42.dp * n - pages - 48.dp >= 96.dp * u.fontScale
            Row(Modifier.fillMaxWidth().heightIn(min = if (ROOM.current.low) 50.dp else 56.dp), verticalAlignment = Alignment.CenterVertically) { Round("back", "Back", button, ink) { leave() }
            // The bird of this thing sits on the paper of its topic; it is its sign everywhere.
            if (bird) Box(Modifier.size(32.dp).then(if (film) Modifier else Modifier.shadow(3.dp, CutShape(8.dp)).background(l.paper, CutShape(8.dp))), Alignment.Center) { BirdSign(paper, if (i.still) Pose.FLAT else Pose.SIT, 24.dp) }; T(name, Modifier.weight(1f).padding(start = if (bird) 10.dp else 4.dp, end = 4.dp), if (close) 15.5f else 17f, 620, ink, lines = if (close) 2 else 1, height = 1.16f, own = true); if (tools.count.isNotEmpty()) T(tools.count, Modifier.widthIn(min = pages).padding(horizontal = 6.dp), 15f, 600, ink, lines = 1, align = TextAlign.End)
            tools.contents?.let { Round("list", "Contents", button, ink, onClick = it) }; tools.aloud?.let { Round(if (tools.speaking) "stop" else "sound", if (tools.speaking) "Stop reading aloud" else "Read aloud", button, ink, onClick = it) }; tools.mark?.let { Round("mark", "Mark this place", button, ink, onClick = it) }; if (i.kind != "note") Round("out", if (i.url.isNotEmpty()) "Open in the browser" else "Open in another app", button, ink) { desk.outside(i) } } }
        // What the pages lie on reaches to both edges of the window, also beside a camera.
        val tray = if (kind == "picture" && i.kind == "file") Color(0xFF0A1A1E) else if (!film && (kind == "pdf" || kind == "slides" || ROOM.current.wide && kind != "table" && kind != "thought")) Color(Rim.leaf(l.lamp, paper)) else l.paper
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(tray)) { Box(Modifier.fillMaxSize().sides()) { when {
            kind == "thought" -> Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 26.dp, vertical = 56.dp)) { H(i.title + if (i.note.isNotEmpty() && i.note != i.title) "\n\n" + i.note else "", size = 40f, own = true) }
            kind == "video" || kind == "audio" -> { val glow = SHEETS[desk.paperOf(i) and 7]; val p = rememberPlayer(desk, i, r.where.removePrefix("t").toDoubleOrNull()); SideEffect { tools.mark = if (p.timed) ({ desk.mark(i.id, "t" + p.now().toInt()) }) else null }
                if (r.full) Player(desk, i, p, Modifier.fillMaxSize(), full = true) else Column(Modifier.fillMaxSize().drawBehind { drawRect(Brush.radialGradient(listOf(glow.copy(alpha = .34f), Color.Transparent), Offset(size.width / 2, size.height * .42f), size.height * .5f)) }.verticalScroll(rememberScrollState()), Arrangement.Center) { Player(desk, i, p); Column(Modifier.padding(24.dp)) { Marks(desk, i) { p.seek(it.drop(1).toDoubleOrNull() ?: 0.0) } } } }
            kind == "picture" && i.kind == "file" -> Zoom(desk, i)
            kind == "pdf" && i.kind == "file" -> Pages(desk, i, r.where, tools)
            i.kind == "file" -> FileView(desk, i, r.where, tools)
            else -> PageView(desk, i, r, tools)
        } }
            if (!film) { val edge = remember(maxWidth, band) { Rim.above(maxWidth.value.toDouble(), EDGE.value.toDouble(), (Schedule.hash(i.id) % 97).toInt(), band.toArgb(), l.lamp, density.toDouble()).asImageBitmap() }; Image(edge, null, Modifier.fillMaxWidth().height(EDGE), contentScale = ContentScale.FillBounds) }
        }
    } }
}
/** How far the paper of the topic reaches down over a page that is read, to the edge of the sheet. */
private val EDGE = 24.dp
/** [last]: the page or passage where somebody stopped the last time, 0: none. [reached]: the one at the top now, 0 at the beginning and at the end; null: not known yet. */
class Tooling(val last: Int = 0) { var reached: (() -> Int?)? = null; var count by mutableStateOf(""); var contents by mutableStateOf<(() -> Unit)?>(null); var aloud by mutableStateOf<(() -> Unit)?>(null); var speaking by mutableStateOf(false); var mark by mutableStateOf<(() -> Unit)?>(null) }
/** Only the film: the bars of the system go away, and a wide picture is turned to the long side of the phone. */
@Composable private fun Alone(desk: Desk, i: Item) { val k = desk.looks.known[i.id]; val wide = k == null || k.pw == 0 || k.pw > k.ph * 1.2; DisposableEffect(Unit) { val a = desk.activity; val bars = WindowCompat.getInsetsController(a.window, a.window.decorView); bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; bars.hide(WindowInsetsCompat.Type.systemBars()); if (wide) a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    onDispose { bars.show(WindowInsetsCompat.Type.systemBars()); a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED } } }
private const val AWAY = "This file is on the device you saved it with. Its name and your notes travel, the file itself does not yet."
/** Tells that somebody is where they stopped the last time. */
@Composable private fun Again(desk: Desk, tools: Tooling, toBegin: suspend () -> Unit) = LaunchedEffect(Unit) { if (tools.last > 0) desk.say("Here you stopped last time.", "To the beginning") { desk.scope.launch { toBegin() } } }
@Composable private fun Nothing(desk: Desk, i: Item, words: String, label: String, act: () -> Unit) = Column(Modifier.fillMaxSize().padding(28.dp), Arrangement.spacedBy(22.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Cover(desk, i, 200.dp, Modifier.size(200.dp)); T(words, Modifier.widthIn(max = 380.dp), 18f, align = TextAlign.Center); if (words != AWAY) Btn(label, kind = Kind.MAIN, onClick = act) }

// ---- a picture, as large as one likes
@Composable private fun Zoom(desk: Desk, i: Item) { var why by remember { mutableStateOf("") }; val b by produceState<ImageBitmap?>(null) { value = withContext(Dispatchers.IO) { Looks.decode(desk.store.thing(i.id), 3000)?.asImageBitmap() }; if (value == null) why = if (desk.store.thing(i.id).exists()) "This phone cannot show this kind of picture. It is kept, and another app can." else AWAY }; if (why.isNotEmpty()) return CompositionLocalProvider(LocalLook provides CINEMA) { Nothing(desk, i, why, "Open in another app") { desk.outside(i) } }; var k by remember { mutableFloatStateOf(1f) }; var at by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().background(Color(0xFF0A1A1E)).clipToBounds().pointerInput(Unit) { detectTransformGestures { c, pan, zoom, _ -> val n = (k * zoom).coerceIn(1f, 9f); val mid = Offset(size.width / 2f, size.height / 2f); val f = n / k; at = (at + pan + (c - mid - at) * (1 - f)).let { val x = size.width * (n - 1) / 2; val y = size.height * (n - 1) / 2; Offset(it.x.coerceIn(-x, x), it.y.coerceIn(-y, y)) }; k = n } }.pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (k > 1.2f) { k = 1f; at = Offset.Zero } else k = 2.6f }) }) { b?.let { Image(it, nameOf(i), Modifier.fillMaxSize().graphicsLayer { scaleX = k; scaleY = k; translationX = at.x; translationY = at.y }, contentScale = ContentScale.Fit) } } }

// ---- pages: a PDF or a presentation, laid on the table one after the other
/** Only the pages near the screen are drawn; the others are let go. */
@Composable private fun Leaves(desk: Desk, i: Item, n: Int, ratio: Float, where: String, tools: Tooling, label: String, draw: suspend (Int, Int) -> Bitmap?) {
    val state = rememberLazyListState((where.removePrefix("p").toIntOrNull() ?: max(1, tools.last)).coerceIn(1, max(1, n)) - 1); /* Which page is being read: at the beginning the first, at the end the last, and in between the line that counts moves down the screen with the reading. */
    val here by remember { derivedStateOf { val v = state.layoutInfo; val f = v.visibleItemsInfo.firstOrNull(); if (f == null) 0 else { val step = f.size + v.mainAxisItemSpacing; val seen = f.index * step - f.offset; val high = v.viewportSize.height; val far = n * step - v.mainAxisItemSpacing + v.beforeContentPadding + v.afterContentPadding - high; val line = if (far <= 0) 0f else (seen.toFloat() / far).coerceIn(0f, 1f) * (high - v.beforeContentPadding - v.afterContentPadding); (v.visibleItemsInfo.find { it.offset + it.size > line } ?: v.visibleItemsInfo.last()).index } } }; val scope = rememberCoroutineScope()
    val page = here; SideEffect { tools.count = "${page + 1} / $n"; tools.mark = { desk.mark(i.id, "p${here + 1}") }; tools.reached = { val v = state.layoutInfo; val all = v.visibleItemsInfo; /* the first page of which at least half is still to be seen, so that it lies at the top again the next time */ val k = all.firstOrNull { it.offset + it.size / 2 > 0 }?.index ?: 0; val end = all.lastOrNull()?.let { it.index >= n - 1 && it.offset + it.size <= v.viewportEndOffset } == true; if (all.isEmpty()) null else if (end || k < 1) 0 else minOf(k, n - 1) + 1 } }; Again(desk, tools) { state.scrollToItem(0) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(Rim.leaf(look.lamp, desk.paperOf(i))))) { val across = maxWidth; val px = with(LocalDensity.current) { min(across.toPx(), 1440f).roundToInt() }; var k by remember { mutableFloatStateOf(1f) }; val side = rememberScrollState()
        Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture { awaitFirstDown(false); do { val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial); if (e.changes.count { it.pressed } > 1) { k = (k * e.calculateZoom()).coerceIn(1f, 4f); scope.launch { side.scrollBy(-e.calculatePan().x) }; e.changes.forEach { it.consume() } } } while (e.changes.any { it.pressed }) } }.horizontalScroll(side, enabled = k > 1f)) {
            LazyColumn(Modifier.width(across * k).fillMaxHeight(), state, PaddingValues(16.dp, EDGE + 14.dp, 16.dp, 120.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) { items(n) { p -> var r by remember { mutableFloatStateOf(ratio) }; val b by produceState<ImageBitmap?>(null, p, px, k > 1.8f) { value = draw(p, if (k > 1.8f) px * 2 else px)?.also { r = it.width.toFloat() / it.height }?.asImageBitmap() }
                Box(Modifier.fan(desk, p).fillMaxWidth().aspectRatio(r).shadow(10.dp).background(Color.White).semantics { contentDescription = "$label ${p + 1}" }) { b?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) } } } } } } }
/** The first pages come out from under each other like a hand of cards. */
@Composable private fun Modifier.fan(desk: Desk, k: Int): Modifier { if (k > 3 || desk.still) return this; val a = remember { Animatable(0f) }; LaunchedEffect(Unit) { a.animateTo(1f, tween(620, 80 * k, OUT)) }; return graphicsLayer { val v = 1 - a.value; if (v > 0) { translationY = -v * (60.dp.toPx() + size.height * .9f * k); rotationX = -46 * v; far(); transformOrigin = TransformOrigin(.5f, 0f) } } }
@Composable private fun Pages(desk: Desk, i: Item, where: String, tools: Tooling) {
    class Pdf(val fd: ParcelFileDescriptor, val r: PdfRenderer) { val one = Mutex(); var open = true }
    var bad by remember { mutableStateOf(false) }; val pdf by produceState<Pdf?>(null) { value = withContext(Dispatchers.IO) { runCatching { val fd = ParcelFileDescriptor.open(desk.store.thing(i.id), ParcelFileDescriptor.MODE_READ_ONLY); Pdf(fd, PdfRenderer(fd)) }.getOrNull() }; bad = value == null }
    DisposableEffect(pdf) { val mine = pdf; onDispose { mine?.let { p -> desk.scope.launch(Dispatchers.IO) { p.one.withLock { p.open = false; runCatching { p.r.close(); p.fd.close() } } } } } }
    if (bad) Nothing(desk, i, if (desk.store.thing(i.id).exists()) "This PDF is damaged or protected by a password." else AWAY, "Open in another app") { desk.outside(i) }
    pdf?.let { d -> Leaves(desk, i, d.r.pageCount, .72f, where, tools, "Page") { k, w -> withContext(Dispatchers.IO) { d.one.withLock { if (!d.open) null else runCatching { d.r.openPage(k).use { p -> Bitmap.createBitmap(w, max(1, w * p.height / max(1, p.width)), Bitmap.Config.ARGB_8888).also { it.eraseColor(Ink.WHITE); p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) } } }.getOrNull() } } } }
}

// ---- documents, tables, slides, books
@Composable private fun FileView(desk: Desk, i: Item, where: String, tools: Tooling) {
    var why by remember { mutableStateOf("") }; val d by produceState<Opened?>(null) { value = withContext(Dispatchers.IO) { val f = desk.store.thing(i.id); if (!f.exists()) { why = AWAY; null } else if (!Kinds.canOpen(i.file)) { why = "Revisitly keeps this file (${Kinds.sizeOf(f.length())}) and brings it back, but cannot show what is inside. Another app can."; null } else try { Looks.openThing(f, i.file) } catch (e: Throwable) { why = e.message ?: "This file could not be opened."; null } } }
    if (why.isNotEmpty()) return Nothing(desk, i, why, "Open in another app") { desk.outside(i) }
    when (val o = d) { null -> Unit; is Opened.Text -> Writing(desk, i, o.title.ifBlank { nameOf(i) }, o.by, o.blocks, o.chapters, o.box, where, tools); is Opened.Sheets -> Tables(desk, i, o, where, tools); is Opened.Slides -> Leaves(desk, i, o.slides.size, o.ratio.toFloat(), where, tools, "Slide") { k, w -> withContext(Dispatchers.Default) { val s = o.slides[k]; Bitmap.createBitmap(w, (w / o.ratio).roundToInt(), Bitmap.Config.ARGB_8888).also { Cover.slide(Board(it), s, w.toDouble(), it.height.toDouble(), o.ink, Looks.slidePictures(o, s)) } } } }
}
/** Bold and slanted words are marked inside the text by single signs. */
@Composable private fun rich(t: String): AnnotatedString = remember(t) { buildAnnotatedString { var b = false; var i = false; val s = StringBuilder(); fun put() { if (s.isEmpty()) return; withStyle(SpanStyle(fontWeight = if (b) FontWeight(680) else null, fontStyle = if (i) FontStyle.Italic else null)) { append(s.toString()) }; s.setLength(0) }; for (c in t) when (c) { Unpack.B -> { put(); b = true }; Unpack.b -> { put(); b = false }; Unpack.I -> { put(); i = true }; Unpack.i -> { put(); i = false }; else -> s.append(c) }; put() } }
@Composable fun Writing(desk: Desk, i: Item, title: String, by: String, blocks: List<Block>, chapters: List<Chapter>, box: Zip?, where: String, tools: Tooling) {
    val rows = remember(blocks) { Unpack.pieces(blocks) }; fun row(block: Int) = rows.binarySearchBy(block) { it.at }.let { var k = maxOf(0, it); while (k > 0 && rows[k].more) k--; k } // from here on everything counts rows; only the marks and the contents count blocks
    val from = where.removePrefix("b").toIntOrNull()?.let { row(it) }; val state = rememberLazyListState(if (from != null) from + 1 else if (tools.last in 1 until rows.size) tools.last + 1 else 0); val scope = rememberCoroutineScope(); var chosen by remember { mutableIntStateOf(from ?: -1) }; var said by remember { mutableIntStateOf(-1) }; val l = look; val dye = DYE.current; val lib = desk.store.lib
    var jump by remember { mutableStateOf(Triple(-1, 0, 0)) }; fun begin(): Int = if (chosen >= 0) chosen else if (jump.first >= 0 && state.firstVisibleItemIndex == jump.second && state.firstVisibleItemScrollOffset == jump.third) jump.first else (state.firstVisibleItemIndex - 1).coerceAtLeast(0) // a short last chapter cannot come up to the top: until somebody scrolls on, the chapter that was chosen counts
    val voice = remember { Voice(desk) }; DisposableEffect(Unit) { onDispose { voice.stop() } }; Again(desk, tools) { state.scrollToItem(0) }
    SideEffect { tools.reached = { val v = state.layoutInfo; val all = v.visibleItemsInfo; val end = all.lastOrNull()?.let { it.index >= rows.size && it.offset + it.size <= v.viewportEndOffset } == true; if (all.isEmpty()) null else if (end || state.firstVisibleItemIndex * all.sumOf { it.size } / all.size + state.firstVisibleItemScrollOffset < v.viewportSize.height * .6f) 0 else (all.firstOrNull { it.offset + it.size > 8 } ?: all[0]).index - 1 }
        tools.contents = if (chapters.size > 1) ({ scope.launch { desk.choose("Contents", chapters.map { Option(it.t, it.at, "next") })?.let { val k = row(it); state.scrollToItem(k + 1); chosen = -1; jump = Triple(k, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) } } }) else null; tools.mark = { rows.getOrNull(begin())?.let { desk.mark(i.id, "b${it.at}", Unpack.bare(it.b.t)) } }
        tools.aloud = { if (tools.speaking) { voice.stop(); tools.speaking = false; said = -1 } else { tools.speaking = true; val start = begin(); voice.read(rows.map { it.b }, start, { k -> scope.launch { said = k; if (k < 0) { tools.speaking = false; voice.stop() } else if (state.layoutInfo.visibleItemsInfo.none { it.index == k + 1 }) state.animateScrollToItem(k + 1) } }) } } }
    val broad = ROOM.current.wide; Box(Modifier.fillMaxSize().then(if (broad) Modifier.background(Color(Rim.leaf(l.lamp, desk.paperOf(i)))) else Modifier), Alignment.TopCenter) { if (broad) Box(Modifier.widthIn(max = 740.dp).fillMaxSize().shadow(10.dp).background(l.paper))
    LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(top = EDGE, bottom = 260.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        item { Column(Modifier.widthIn(max = 700.dp).fillMaxWidth().padding(horizontal = 24.dp).padding(top = 22.dp, bottom = 22.dp), Arrangement.spacedBy(10.dp)) { H(title, size = 38f, own = true); if (by.isNotEmpty()) Quiet(by) } }
        items(rows.size) { k -> val p = rows[k]; val b = p.b; val on = k == chosen || k == said; val marked = marksOf(lib.items[i.id] ?: i).any { it.where == "b${p.at}" }
            Row(Modifier.widthIn(max = 700.dp).fillMaxWidth().padding(horizontal = 10.dp).drawBehind { if (on) drawRect(dye.copy(alpha = .16f)); if (marked) drawRect(dye, size = Size(3.dp.toPx(), size.height)) }.pointerInput(k) { detectTapGestures { chosen = if (chosen == k) -1 else k } }.padding(start = 14.dp, end = 14.dp, top = if (p.more) 0.dp else 7.dp, bottom = if (p.goes) 0.dp else 7.dp)) { when (b.k) {
                "h1", "h2", "h3", "h4" -> BasicText(rich(b.t), Modifier.padding(top = 18.dp).semantics { heading() }, type(when (b.k) { "h1" -> 30f; "h2" -> 26f; else -> 21f }, 660, height = 1.18f, own = true))
                "li" -> { T(if (b.n > 0) "${b.n}." else "", Modifier.padding(start = (22 * b.d).dp).width(26.dp).drawBehind { if (b.n == 0) drawRect(dye, Offset(0f, 12.dp.toPx()), Size(7.dp.toPx(), 7.dp.toPx())) }, 19f, 680, dye, height = 1.55f); BasicText(rich(b.t), style = type(19f, height = 1.55f, own = true)) }
                "quote" -> BasicText(rich(b.t), Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp), type(23f, 340, height = 1.4f, own = true)); "code" -> BasicText(b.t, Modifier.fillMaxWidth().background(l.press.copy(alpha = .5f)).horizontalScroll(rememberScrollState()).padding(8.dp), type(15f, height = 1.5f).copy(fontFamily = FontFamily.Monospace))
                "row" -> Row(Modifier.horizontalScroll(rememberScrollState()).fold(k, l.night).padding(vertical = 3.dp)) { b.cells.orEmpty().forEach { T(it, Modifier.width(132.dp).padding(end = 12.dp), 16f, if (b.head) 660 else 440) } }
                "img" -> { val p by produceState<ImageBitmap?>(null) { value = withContext(Dispatchers.IO) { box?.bytes(b.src)?.let { Looks.decode(it, 1200) }?.asImageBitmap() } }; p?.let { Image(it, b.t.ifEmpty { null }, Modifier.fillMaxWidth().padding(vertical = 8.dp), contentScale = ContentScale.FillWidth) } }
                else -> BasicText(rich(b.t), style = type(19f, height = 1.6f, own = true)) } } }
    } }
}
/** Reads aloud, paragraph after paragraph, with the voice of the phone. */
class Voice(private val desk: Desk) { private var tts: TextToSpeech? = null; private var run = 0
    fun read(blocks: List<Block>, from: Int, at: (Int) -> Unit) { stop(); val mine = ++run; fun end() { if (mine == run) at(-1) } /* what was stopped has no say any more */; var t: TextToSpeech? = null; t = TextToSpeech(desk.activity.applicationContext) { ok -> val v = t; if (ok != TextToSpeech.SUCCESS || v == null || mine != run) { end(); return@TextToSpeech }
        fun next(k: Int) { var n = k; while (n < blocks.size && Unpack.bare(blocks[n].t).isBlank() && blocks[n].cells == null) n++; if (n >= blocks.size || mine != run) { end(); return }; at(n); v.speak((blocks[n].cells?.joinToString(", ") ?: Unpack.bare(blocks[n].t)).take(TextToSpeech.getMaxSpeechInputLength() - 1), TextToSpeech.QUEUE_FLUSH, null, "$n") }
        v.setOnUtteranceProgressListener(object : UtteranceProgressListener() { override fun onStart(id: String?) {}; override fun onDone(id: String?) { id?.toIntOrNull()?.let { next(it + 1) } }; @Deprecated("") override fun onError(id: String?) { end() } }); next(from) }; tts = t }
    fun stop() { run++; tts?.let { it.stop(); it.shutdown() }; tts = null } }

// ---- a table that opens pleat by pleat
@Composable private fun Tables(desk: Desk, i: Item, d: Opened.Sheets, where: String, tools: Tooling) {
    val jump = if (where.startsWith("c")) where.drop(1).split(':').map { it.toIntOrNull() ?: 0 } else null; var at by remember { mutableIntStateOf((jump?.getOrNull(0) ?: 0).coerceIn(0, max(0, d.names.size - 1))) }; val t by produceState<Table?>(null, at) { value = null; value = withContext(Dispatchers.Default) { runCatching { d.sheet(at) }.getOrNull() } }; val l = look; val dye = DYE.current; val sheet = SHEETS[desk.paperOf(i) and 7]
    var hit by remember { mutableStateOf(if (jump != null && jump.size > 2) jump[1] to jump[2] else null) }; val side = rememberScrollState(); val list = rememberLazyListState((jump?.getOrNull(1) ?: 0)); val u = LocalDensity.current
    SideEffect { tools.mark = hit?.let { (r, c) -> { desk.mark(i.id, "c$at:$r:$c", t?.rows?.getOrNull(r)?.getOrNull(c).orEmpty()) } } }
    LaunchedEffect(t, hit) { val g = t; if (jump != null && g != null && hit == jump[1] to jump[2]) side.scrollTo(with(u) { (0 until jump[2]).sumOf { w(g, it).value.toDouble() * u.fontScale }.dp.roundToPx() } - 60) }
    Column(Modifier.fillMaxSize().padding(top = EDGE)) { val g = t; Box(Modifier.weight(1f).fillMaxWidth()) { if (g != null) { val head = lerp(l.paper, l.ink, .07f); val wide = remember(g, u.fontScale) { List(min(g.cols, 60)) { w(g, it) * u.fontScale } }
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 60.dp)) {
            stickyHeader { Row(Modifier.background(head).height(34.dp), verticalAlignment = Alignment.CenterVertically) { Spacer(Modifier.width(46.dp)); Row(Modifier.horizontalScroll(side)) { for (c in 0 until min(g.cols, 60)) T(Unpack.colName(c), Modifier.width(wide[c]), 13.5f, 560, l.ink2, align = TextAlign.Center, lines = 1) } } }
            items(g.rows.size) { r -> val row = g.rows[r]; val first = r == 0 && row.any { it.isNotEmpty() && it.toDoubleOrNull() == null }
                Row(Modifier.opening(desk, r).fillMaxWidth().fold(r, l.night).height(42.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.width(46.dp).fillMaxHeight().background(head), Alignment.Center) { T("${r + 1}", size = 13.5f, weight = 560, color = l.ink2) }
                    Row(Modifier.horizontalScroll(side).fillMaxHeight()) { for (c in 0 until min(g.cols, 60)) { val s = g.styles.getOrNull(g.look.getOrNull(r)?.getOrNull(c) ?: -1); val v = row.getOrNull(c).orEmpty(); val on = hit?.first == r && hit?.second == c; val fill = if (s != null && s.fill.isNotEmpty()) Color(Cover.colour(s.fill, 0)) else if (first) sheet else Color.Transparent
                        Box(Modifier.width(wide[c]).fillMaxHeight().background(fill).drawBehind { drawRect(l.ink.copy(alpha = .06f), Offset(size.width - 1, 0f), Size(1f, size.height)); if (on) drawRect(dye, style = androidx.compose.ui.graphics.drawscope.Stroke(5.dp.toPx())) }.pointerInput(r, c) { detectTapGestures { hit = if (hit == r to c) null else r to c } }.padding(horizontal = 12.dp), if (s?.right == true) Alignment.CenterEnd else if (s?.centre == true) Alignment.Center else Alignment.CenterStart) { if (v.isNotEmpty()) T(v, size = 15.5f, weight = if (first || s?.bold == true) 660 else 440, color = if (s != null && s.ink.isNotEmpty()) Color(Cover.colour(s.ink, Ink.BLACK)) else if (fill != Color.Transparent) Color(0xFF10211F) else l.ink, lines = 1) } } } } }
        }
        hit?.let { (r, c) -> val v = g.rows.getOrNull(r)?.getOrNull(c).orEmpty(); if (v.length > 14) T(v, Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(l.over).padding(20.dp, 14.dp), color = l.onOver, lines = 6) }
    } }
        if (d.names.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).navigationBarsPadding()) { d.names.forEachIndexed { k, n -> val on = k == at; Box(Modifier.background(if (on) sheet else Color.Transparent).fold(k, l.night).tap(role = Role.Tab, sink = 1.dp) { at = k; hit = null }.semantics { selected = on }.heightIn(min = 52.dp).padding(horizontal = 22.dp), Alignment.Center) { T(n, weight = if (on) 680 else 560, color = if (on) Color(0xFF10211F) else l.ink, lines = 1) } } } else Spacer(Modifier.navigationBarsPadding()) }
}
/** As wide as the file says, but never so narrow that short words are cut. */
private fun w(t: Table, c: Int): Dp { val said = (t.wide.getOrNull(c) ?: 0.0).let { if (it > 0) it * 7.4 + 24 else 0.0 }; val need = 28 + 9.0 * (0 until min(t.rows.size, 200)).maxOf { r -> t.rows[r].getOrNull(c)?.length ?: 0 }; return (if (said > 0) maxOf(said, min(need, 170.0)) else need).coerceIn(64.0, 280.0).dp }

// ---- a page from the net: the kept copy, or the page itself
@SuppressLint("SetJavaScriptEnabled") @Composable private fun PageView(desk: Desk, i: Item, r: Reading, tools: Tooling) {
    var text by remember { mutableStateOf<String?>(null) }; var looking by remember { mutableStateOf(true) }
    LaunchedEffect(i.id) { withContext(Dispatchers.IO) { val f = desk.store.page(i.id); if (f.exists() && f.length() > 0) text = f.readText() }; if (text == null) { desk.looks.gather(i); withContext(Dispatchers.IO) { val f = desk.store.page(i.id); if (f.exists() && f.length() > 0) text = f.readText() } }; if (text.isNullOrBlank()) r.web = true; looking = false }
    val kept = text; if (!r.web && !kept.isNullOrBlank()) { val blocks = remember(kept) { Fetch.blocks(kept) }; Writing(desk, i, nameOf(i), i.by.ifEmpty { Words.site(i.url) }, blocks, emptyList(), null, r.where, tools); return }
    if (looking && !r.web) { Box(Modifier.fillMaxSize(), Alignment.Center) { Quiet("Fetching the page …") }; return }
    // The page itself, inside the app. Somebody who is signed in there can keep what they see.
    var web by remember { mutableStateOf<WebView?>(null) }; BackHandler(web?.canGoBack() == true) { web?.goBack() }; val scope = rememberCoroutineScope(); LaunchedEffect(Unit) { tools.aloud = null; tools.mark = null; tools.contents = null; tools.reached = null }
    Column(Modifier.fillMaxSize().padding(top = EDGE)) { AndroidView({ c -> WebView(c).apply { settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.allowFileAccess = false; settings.setSupportMultipleWindows(false); webViewClient = object : WebViewClient() { override fun shouldOverrideUrlLoading(v: WebView, q: WebResourceRequest): Boolean = q.url.scheme !in setOf("https", "http") }; loadUrl(i.url.replaceFirst(Regex("^http:"), "https:")); web = this } }, Modifier.weight(1f).fillMaxWidth().clipToBounds(), onRelease = { it.stopLoading(); it.destroy() })
        Row(Modifier.fillMaxWidth().background(look.paper).navigationBarsPadding().padding(16.dp, 10.dp), Arrangement.spacedBy(10.dp)) { Btn("Keep what I see", Modifier.weight(1f), Kind.MAIN) { web?.evaluateJavascript("document.documentElement.outerHTML") { js -> scope.launch { val n = withContext(Dispatchers.Default) { runCatching { val html = kotlinx.serialization.json.Json.parseToJsonElement(js).let { (it as kotlinx.serialization.json.JsonPrimitive).content }; Fetch.read(org.jsoup.Jsoup.parse(html, i.url)) }.getOrNull() }; if (n == null || n.text.isBlank()) desk.say("There is not enough text on this page to keep.") else if (withContext(Dispatchers.IO) { runCatching { writeWhole(desk.store.page(i.id)) { it.write(n.text.encodeToByteArray()) } }.isFailure }) desk.say("The phone has no room to keep this page.") else { text = n.text; r.web = false; desk.play("fold"); desk.say("The text of this page is kept on this phone.") } } } } } }
}
