package com.revisitly.app.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.PixelCopy
import android.view.Window
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.revisitly.app.core.*
import com.revisitly.app.data.Looks.Leaf
import com.revisitly.app.world.Card
import com.revisitly.app.world.Grip
import com.revisitly.app.world.How
import com.revisitly.app.world.Seat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private const val STILL = -1; private const val DROP = -2; private const val BACK = -3
/** What was answered last, and how it is taken back. */
private class Last(val k: Int, val id: String, val undo: () -> Unit)
fun Rect.card() = Card(left.toDouble(), top.toDouble(), width.toDouble(), height.toDouble())
/** The sounds and the ticks of folding, crease by crease. */
fun Desk.creasing(k: Int) { if (k in 0..4) { play("crease"); feel(HapticFeedbackConstants.CLOCK_TICK) } else if (k == 6) play("wings") }

/** The side of the picture of a page that is folded: as large as the world's own layer for it. */
private const val PRINT = 1024
/** Pictures of a page as it stands there, or would stand there, squeezed into a square: so exactly this is folded, and exactly this unfolds. */
private class Photo(val layer: GraphicsLayer) { var asked by mutableStateOf<CompletableDeferred<Unit>?>(null); /** Called once, when the page has really been drawn. */ var stands: (() -> Unit)? = null
    suspend fun take(): Bitmap? { val d = CompletableDeferred<Unit>(); asked = d; val there = withTimeoutOrNull(500) { d.await() } != null; asked = null; if (!there) return null; val hard = runCatching { layer.toImageBitmap().asAndroidBitmap() }.getOrNull() ?: return null; return withContext(Dispatchers.Default) { hard.copy(Bitmap.Config.ARGB_8888, false).also { hard.recycle() } } }
    fun clear(d: Density) = layer.record(d, LayoutDirection.Ltr, IntSize(1, 1)) { } }
/** [shown]: the page is really there; before that it is only photographed. */
private fun Modifier.photo(p: Photo, shown: Boolean) = drawWithContent { val d = p.asked; if (d != null && !d.isCompleted && size.width > 0 && size.height > 0) { val x = PRINT / size.width; val y = PRINT / size.height; p.layer.record(IntSize(PRINT, PRINT)) { scale(x, y, Offset.Zero) { this@drawWithContent.drawContent() } }; d.complete(Unit) }; if (shown) { drawContent(); p.stands?.let { p.stands = null; it() } } }
/** The same straight from the screen, for a page in which a film is playing. */
private suspend fun fromScreen(w: Window, r: Rect): Bitmap? = withTimeoutOrNull(300) { suspendCancellableCoroutine { go -> val b = Bitmap.createBitmap(PRINT, PRINT, Bitmap.Config.ARGB_8888); try { PixelCopy.request(w, android.graphics.Rect(r.left.roundToInt(), r.top.roundToInt(), r.right.roundToInt(), r.bottom.roundToInt()), b, { ok -> if (go.isActive) go.resume(if (ok == PixelCopy.SUCCESS) b else null) }, Handler(Looper.getMainLooper())) } catch (e: IllegalArgumentException) { go.resume(null) } } }
/** The page that is there now. [held]: how the thing was when it was answered; the page does not change any more while it is folded. */
private class Now(val k: Int, val id: String, val days: List<Int>) { var held by mutableStateOf<Item?>(null)
    /** The sheet of a thought keeps its height when it is turned; its words are painted as large as that height allows. */
    var leaf by mutableStateOf<Leaf?>(null); var tall = 0; var room = 0
    /** An answer that needs more room makes the question draw back so far (px), and its words are painted anew for that. */
    var less by mutableIntStateOf(0); var wide = 0; var second: Leaf? = null
    /** It is turned, so it can be answered; where its words are and whether there are more of them than can be seen; what belongs to a player. */
    var open = false; var words: Rect? = null; var more = { false }; var keep: Rect? = null }
/** The page in somebody's hand. */
private class Hold { var job: Job? = null; var grip: Grip? = null; var far = 0f; var pull = Offset.Zero; val done = CompletableDeferred<Unit>(); fun move() { grip?.to?.invoke(far.toDouble(), pull.x * .5, pull.y * .5) } }
private val WAY = mapOf(Schedule.GONE to "Forgotten", Schedule.HAZY to "Hazy", Schedule.CLEAR to "Clear")
/** The finger folds the page: up is clear, sideways hazy, down forgotten. Half way there it goes by itself; before that it smooths out again ([end] with null). Words that go on below are still read by moving them up and down. */
private suspend fun PointerInputScope.folding(p: Now, may: () -> Boolean, corner: () -> Offset, start: () -> Unit, move: (Int, Float, Offset) -> Unit, end: (Int?) -> Unit) = awaitEachGesture {
    val d = awaitFirstDown(false, PointerEventPass.Initial); if (!may()) return@awaitEachGesture; val from = d.position + corner(); if (p.keep?.contains(from) == true) return@awaitEachGesture
    val reads = p.words?.contains(from) == true && p.more(); val speed = VelocityTracker(); val slop = viewConfiguration.touchSlop; val whole = min(230.dp.toPx(), size.height * .34f); var on = false; var far = 0f; var way = 0
    while (true) { val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == d.id }; if (c == null) { if (on) end(null); break }; speed.addPosition(c.uptimeMillis, c.position)
        if (!c.pressed) { if (on) { c.consume(); val v = speed.calculateVelocity(); end(if (far > .5f || far > .12f && hypot(v.x, v.y) > 700.dp.toPx()) way else null) }; break }
        val m = c.position - d.position; val l = m.getDistance(); if (!on) { if (l < slop) continue; if (reads && abs(m.y) > abs(m.x) || !may()) break; on = true; start() }
        c.consume(); way = if (abs(m.x) > abs(m.y)) Schedule.HAZY else if (m.y < 0) Schedule.CLEAR else Schedule.GONE; far = ((l - slop) / whole).coerceIn(0f, 1f); move(way, far, m) }
}

/** One page after the other comes back, asks what is left of it, is folded and flies as far as it is remembered. At the end all of them cross the sky side by side and come down on the ridges of their days. */
@OptIn(ExperimentalLayoutApi::class) @Composable fun Visit(nav: Nav, v: Visiting) {
    val queue = remember { v.ids.filter { nav.store.item(it) != null } }; var at by remember { mutableIntStateOf(0) }; var page by remember { mutableStateOf<Now?>(null) }; var rect by remember { mutableStateOf<Rect?>(null) }; var shown by remember { mutableStateOf(false) }; var said by remember { mutableStateOf("") }; var brief by remember { mutableStateOf("") }; var over by remember { mutableStateOf(false) }; val flown = remember { mutableStateListOf<Pair<String, Int>>() }; var got by remember { mutableStateOf(CompletableDeferred<Int>()) }; var there by remember { mutableFloatStateOf(0f) }; var landed by remember { mutableStateOf(emptySet<Int>()) }; var foot by remember { mutableFloatStateOf(0f) }; var last by remember { mutableStateOf<Last?>(null) }
    val room = ROOM.current; val low = room.low; val density = LocalDensity.current; val here = remember { Animatable(0f) }; val scope = rememberCoroutineScope(); val u = density.density; val sky = nav.app.above(look); val layer = rememberGraphicsLayer(); val photo = remember(layer) { Photo(layer) }; val side = with(density) { min((if (low) screenHeight() - 48.dp else min(LocalConfiguration.current.screenWidthDp.dp - 36.dp, 540.dp)).toPx(), 900f).roundToInt() }; val face = coverSize(412.dp)
    var hold by remember { mutableStateOf<Hold?>(null) }; var push by remember { mutableStateOf<Pair<Int, Float>?>(null) }; val typing by rememberUpdatedState(WindowInsets.isImeVisible)
    val leave = { nav.looks.veil.clear(); nav.looks.putAway(); if (!over) queue.getOrNull(at)?.let { id -> val h = hold; val g = h?.grip; h?.job?.cancel(); if (g == null) nav.world.release(id) else { g.back(); nav.scope.launch { withTimeoutOrNull(1500) { h.done.await() }; nav.world.release(id) } } }; nav.world.perch(emptyList()); nav.visiting = null }; BackHandler(nav.reading == null && nav.sheets.isEmpty()) { leave() }
    // Its picture is taken when the finger starts, then the sheet lies in the hand instead of the page.
    suspend fun picture(i: Item?, from: Rect) = (if (i != null && inTheDark(i) && nav.sheets.isEmpty()) fromScreen(nav.activity.window, from) else null) ?: photo.take()
    fun grab(p: Now) { val h = Hold(); hold = h; nav.feel(); if (!nav.still) h.job = scope.launch { val r = rect ?: return@launch; picture(nav.store.item(p.id), r)?.let { nav.looks.face(p.id, it) }; h.grip = nav.world.grab(r.card(), p.id, { k -> if (k == -1) shown = false else nav.creasing(k) }) { h.done.complete(Unit) }; h.move() } }
    fun lay() { val h = hold; val g = h?.grip; if (g == null) { h?.job?.cancel(); hold = null } else { g.back(); scope.launch { withTimeoutOrNull(1500) { h.done.await() }; shown = true; hold = null } } }
    LaunchedEffect(Unit) { nav.world.focus(null); nav.world.go("visit"); launch { here.animateTo(1f, tween(if (nav.still) 1 else 220)) }; if (queue.isEmpty()) { nav.visiting = null; return@LaunchedEffect }
        var go = 0L // from the third thing on the next page comes while the last bird is still leaving; this is when
        while (at < queue.size) { val id = queue[at]; val one = nav.store.item(id); if (one == null) { at++; continue }; got = CompletableDeferred(); shown = false; val hidden = Words.veil(one); nav.looks.veil.clear(); if (hidden != null) nav.looks.veil[id] = hidden; val quick = go > 0
            // Everything that stands on the page is there before it is laid out, and its picture is taken before the bird unfolds into it.
            if (one.kind != "note") { nav.looks.ask(id); withTimeoutOrNull(260) { snapshotFlow { nav.looks.known[id] }.first { it != null } }; nav.looks.cover(one, face) }
            rect = null; val fresh = Now(at, id, Schedule.ahead(id, one.at, one.log, System.currentTimeMillis())); page = fresh; val laid = snapshotFlow { rect }.first { it != null }!!; val leaf = if (one.kind == "note") nav.looks.leaf(one, hidden, side, if (low || fresh.tall <= 0) 1.0 else (fresh.tall / laid.width).toDouble().coerceIn(.2, 1.0)) else null; fresh.leaf = leaf; if (!nav.still) { withFrameNanos { }; photo.take()?.let { nav.looks.face(id, it) } }; if (quick) delay((go - now()).coerceAtLeast(0))
            nav.world.unfold(id, rect!!.card(), if (quick) 1.55 else 1.0) { k -> if (k == 0) nav.play("open") }; photo.stands = { nav.world.pageStands() }; shown = true; val g = got.await()
            if (g == BACK) { val l = last; last = null; if (l != null) { l.undo(); shown = false; page = null; hold = null; push = null; nav.world.release(id); leaf?.let { x -> withFrameNanos { }; withFrameNanos { }; x.free() }; at = l.k; go = 0 }; continue }
            val hand = hold; val own = hand?.grip; if (own == null) hand?.job?.cancel(); val from = rect!!; val mine = page!!; val now = System.currentTimeMillis(); val was = nav.store.item(id); mine.held = was; var ridge = 1
            nav.play(when (g) { Schedule.GONE -> "gone"; Schedule.HAZY -> "hazy"; Schedule.CLEAR -> "clear"; else -> "tap" }); nav.feel(HapticFeedbackConstants.CONFIRM); if (!nav.still && own == null) picture(was, from)?.let { nav.looks.face(id, it) }
            when (g) { STILL -> { nav.store.edit(id) { copy(still = true) }; last = Last(at, id) { nav.store.edit(id) { copy(still = false) } }; said = "Kept. It stays here now." }; DROP -> { nav.store.edit(id) { copy(del = now) }; last = Last(at, id) { nav.store.edit(id) { copy(del = 0) } }; said = ""; nav.say("Let go.") { nav.store.edit(id) { copy(del = 0) } } }
                else -> { val counts = !v.extra || g != Schedule.LATER; if (counts) nav.store.answer(id, g, now); last = Last(at, id) { if (counts) nav.store.unanswer(id, now); flown.removeAll { it.first == id } }; val i = nav.store.item(id); if (i != null) { val n = maxOf(1, nav.daysTo(i)); ridge = maxOf(0, ridgeOf(n.toDouble())); said = "Back " + inDays(n, now + n * Schedule.DAY); flown += id to n } } }
            there = maxOf(90 * u, ((nav.world.sign(ridge, .5)?.y ?: 0.0) - 86 * u).toFloat()); nav.world.group(id, ridge); val swift = at >= 2 && at + 1 < queue.size; if (swift) { brief = said; said = "" } else brief = ""
            // The page stays until the sheet lies exactly over it.
            val seen = CompletableDeferred<Unit>(); val begun = now(); val how = when (g) { Schedule.GONE -> How.DROP; Schedule.HAZY -> How.WAVER; Schedule.CLEAR -> How.SOAR; else -> How.OFF }; if (own != null) { own.go(how); scope.launch { snapshotFlow { shown }.first { !it }; seen.complete(Unit) } }; val fly = scope.launch { if (own != null) { hand?.done?.await(); return@launch }; nav.world.fold(from.card(), id, how, rate = if (swift) 1.6 else 1.0) { k -> if (k == -1) { shown = false; seen.complete(Unit) } else nav.creasing(k) } }; withTimeoutOrNull(1500) { seen.await() }; shown = false; page = null; hold = null; push = null; at++
            leaf?.let { l -> withFrameNanos { }; withFrameNanos { }; l.free(); mine.second?.free() }; if (swift && !nav.still) go = now().coerceAtMost(begun + 90) + 330 else { go = 0; withTimeoutOrNull(if (at < queue.size) 1750 else 2300) { fly.join() }; if (nav.still) delay(if (swift) 300 else 900) } }
        said = ""; brief = ""; over = true; nav.looks.veil.clear(); nav.looks.putAway(); photo.clear(density); nav.world.perch(emptyList()); nav.play("end"); nav.birds(); val end = snapshotFlow { foot }.first { it > 0 }; nav.world.finishAll()
        if (low) { nav.clear = 0; nav.world.go("today", speed = 1.4); nav.world.parade(flown.map { it.first }, nav.world.w * .72, nav.world.h * .34) { k -> landed = landed + k; nav.play("tap") } }
        else { val clear = end + 128 * u; nav.clear = clear.toInt(); nav.world.go("today", speed = 1.4, clear = clear.toDouble()); nav.world.parade(flown.map { it.first }, nav.world.w / 2, (clear - 62 * u).toDouble()) { k -> landed = landed + k; nav.play("tap") } } }
    // The ones that wait sit on the page that is open. When it folds away they fly up, and come down on the next one.
    LaunchedEffect(rect, at, shown) { val r = rect; if (over || r == null) return@LaunchedEffect; nav.world.perch(if (!shown || low) emptyList() else queue.drop(at + 1).take(4).mapIndexed { k, id -> Seat(id, (r.right - (40 + k * 54) * u).toDouble(), (r.top + 2 * u).toDouble(), (54 * u).toDouble()) }) }
    // An answer that slipped out is taken back: from the next page, or from the end.
    val undo: @Composable () -> Unit = { if (last != null && !over && shown && hold == null) Round("undo", "Take the last answer back", paper = true) { if (!got.isCompleted) got.complete(BACK) } }
    val again: (() -> Unit)? = last?.let { l -> { l.undo(); leave(); nav.scope.launch { delay(320); nav.visit(listOf(l.id), true) } } }
    val left = queue.size - at; val count = if (over || left <= 0) "" else if (left == 1) "The last one" else "$left to go"
    val sheet: @Composable () -> Unit = { page?.let { p -> val i = p.held ?: nav.store.item(p.id) ?: nav.store.lib.items[p.id]; if (i != null) key(p.k) { Box(Modifier.fillMaxSize().onGloballyPositioned { rect = it.boundsInRoot() }.pointerInput(p.k) { folding(p, { p.open && p.held == null && hold == null && shown && !typing && nav.sheets.isEmpty() && nav.reading == null }, { rect?.topLeft ?: Offset.Zero }, { grab(p) }, { way, far, m -> if (push?.first != way || ((push?.second ?: 0f) > .5f) != (far > .5f)) nav.feel(); push = way to far; hold?.let { it.far = far; it.pull = m; it.move() } }) { g -> if (g == null) { push = null; lay() } else { if (!nav.store.prefs.flicked) nav.store.pref { copy(flicked = true) }; if (!got.isCompleted) got.complete(g) } } }.photo(photo, shown).then(if (shown && p.held == null) Modifier else Modifier.clearAndSetSemantics { }.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } })) { Page(nav, i, p) { g -> if (!got.isCompleted) got.complete(g) } } } } }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = here.value }.veiled(nav.app, 150 * u)) {
        if (over) BoxWithConstraints(Modifier.fillMaxSize()) { Ridges(nav, constraints.maxHeight - 20 * u, landed) }
        // Held sideways the page has the whole height, and what belongs to the round stands beside it.
        if (low) Row(Modifier.fillMaxSize().systemBarsPadding().sides().padding(start = 18.dp, end = 8.dp, top = 4.dp, bottom = 6.dp)) {
            if (over) Finish(flown.map { it.second }, sky, Modifier.width(room.left + room.column - 40.dp).align(Alignment.CenterVertically).onGloballyPositioned { foot = it.boundsInRoot().bottom }, again) { leave() } else { Column(Modifier.width(92.dp).padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { T(count, weight = 640, color = sky.ink); if (brief.isNotEmpty()) Brief(brief, sky) }; Box(Modifier.weight(1f), Alignment.Center) { Box(Modifier.widthIn(max = 700.dp).fillMaxSize()) { sheet() } } }
            if (over) Spacer(Modifier.weight(1f)); Column(Modifier.padding(start = 6.dp)) { Round("close", "Stop here", paper = true) { leave() }; undo() }
        } else Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 18.dp).padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(54.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(count, weight = 640, color = sky.ink, lines = 1); Box(Modifier.weight(1f), Alignment.Center) { if (brief.isNotEmpty()) Brief(brief, sky) }; undo(); Round("close", "Stop here", paper = true) { leave() } }
            Box(Modifier.weight(1f).widthIn(max = 540.dp).fillMaxWidth().padding(top = if (over) 8.dp else 40.dp), if (over) Alignment.TopCenter else Alignment.Center) { if (!over) Box(Modifier.heightIn(max = 780.dp).fillMaxSize()) { sheet() } else Finish(flown.map { it.second }, sky, Modifier.onGloballyPositioned { foot = it.boundsInRoot().bottom }, again) { leave() } }
        }
        push?.let { (way, far) -> page?.let { p -> val d = p.days[way - 1]; val line = "${WAY[way]}, back ${if (d == 1) "tomorrow" else "in " + span(d)}"; /* on one line, or its end lies behind the page */ val fits = (min(LocalConfiguration.current.screenWidthDp.toFloat(), 700f) - 48) / LocalDensity.current.fontScale / (line.length * .6f); H2(line, Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 24.dp).padding(top = if (low) 6.dp else 56.dp).graphicsLayer { alpha = .35f + .65f * min(1f, far * 1.6f) }, sky.ink, min(if (low) 24f else 29f, fits)) } }
        if (said.isNotEmpty() && !shown && !over) Flown(nav, said, there, sky)
    }
}
private fun now() = System.nanoTime() / 1_000_000
/** From the third thing on nobody waits for the words: they stand beside the count for a moment. */
@Composable private fun Brief(text: String, sky: Look) { val a = remember(text) { Animatable(0f) }; LaunchedEffect(text) { delay(180); a.animateTo(1f, tween(220)); delay(1500); a.animateTo(0f, tween(300)) }; T(text, Modifier.graphicsLayer { alpha = a.value }.semantics { liveRegion = LiveRegionMode.Polite }, weight = 560, color = sky.ink, lines = 2, height = 1.2f, align = TextAlign.Center) }
@Composable private fun Flown(nav: Desk, text: String, y: Float, sky: Look) { val a = remember(text) { Animatable(0f) }; LaunchedEffect(text) { delay(if (nav.still) 0 else 900); a.animateTo(1f, tween(320)); delay(900); a.animateTo(0f, tween(300)) }; H2(text, Modifier.fillMaxWidth().padding(horizontal = 24.dp).graphicsLayer { alpha = a.value; translationY = y + (1 - a.value) * 14.dp.toPx() }.semantics { liveRegion = LiveRegionMode.Polite }, sky.ink) }
@Composable private fun H2(t: String, m: Modifier, c: Color, size: Float = 34f) = T(t, m, size, 620, c, cut = true, align = TextAlign.Center)
private val NUM = listOf("no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve")
/** [days]: when each of today's birds comes back. */
@Composable private fun Finish(days: List<Int>, sky: Look, modifier: Modifier, again: (() -> Unit)?, done: () -> Unit) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) { H2(if (days.isEmpty()) "Done." else "All on their way.", Modifier.semantics { heading() }, sky.ink, 46f)
    val parts = listOf(days.count { it == 1 } to "tomorrow", days.count { it in 2..6 } to "this week", days.count { it in 7..30 } to "this month", days.count { it > 30 } to "later").filter { it.first > 0 }
    if (parts.isNotEmpty()) T(parts.mapIndexed { k, (n, t) -> val w = NUM.getOrNull(n) ?: "$n"; (if (k > 0) w else w.replaceFirstChar { it.uppercase() } + if (n == 1) " comes back" else " come back") + " " + t }.joinToString(", ") + ".", Modifier.widthIn(max = 330.dp), 18f, 460, sky.ink, align = TextAlign.Center); Spacer(Modifier.height(4.dp)); Btn("Back to today", kind = Kind.MAIN, onClick = done); if (again != null) CompositionLocalProvider(LocalLook provides sky, DYE provides sky.ink) { Link("Take the last answer back", onClick = again) } }

/** The sheet of a thought. When it is turned, the flap opens upwards and the word stands there. */
@Composable private fun Thought(nav: Nav, leaf: Leaf, paper: Int, open: Boolean) = BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
    val lid = remember { Animatable(0f) }; LaunchedEffect(open) { if (open && leaf.flap != null) lid.animateTo(1f, tween(if (nav.still) 1 else 520, 120, FastOutSlowInEasing)) }
    Image(remember(leaf, open) { (if (open) leaf.open ?: leaf.shut else leaf.shut).asImageBitmap() }, null, Modifier.fillMaxSize(), Alignment.TopCenter, ContentScale.Crop); val f = leaf.flap
    if (open && f != null && lid.value < 1f) { val k = maxOf(maxWidth, maxHeight); val dye = SHEETS[paper and 7]
        Box(Modifier.offset(k * f[0].toFloat() - (k - maxWidth) / 2, k * f[1].toFloat()).size(k * f[2].toFloat(), k * f[3].toFloat()).graphicsLayer { transformOrigin = TransformOrigin(.5f, 0f); rotationX = 118 * lid.value; far(700.dp); alpha = ((1 - lid.value) / .3f).coerceIn(0f, 1f) }.background(dye, GenericShape { s, _ -> val c = s.height * .28f; lineTo(s.width, 0f); lineTo(s.width, s.height - c); lineTo(s.width - c, s.height); lineTo(0f, s.height); close() })) }
}
/** The picture, the line below it, the words, and what can be tapped. First the picture has a height of its own ([art]); when the page is turned it takes what the words leave over, so that no page stands half empty. [own]: it knows by itself how high it is. */
@Composable private fun Stack(turn: State<Float>, art: Dp, own: Boolean, keep: Now?, under: @Composable () -> Unit, face: @Composable () -> Unit, top: @Composable () -> Unit, words: @Composable () -> Unit, foot: @Composable () -> Unit) = Layout({ Box { face() }; Box { top() }; Box { words() }; Box { foot() }; if (keep != null) Box(Modifier.clearAndSetSemantics { }) { under() } }) { ms, c ->
    val w = c.maxWidth; val h = c.maxHeight; fun loose(most: Int): Constraints { return Constraints(w, w, 0, most.coerceAtLeast(0)) }; val d = ms[3].measure(loose(h)); val b = ms[1].measure(loose(h - d.height)); val rest = (h - d.height - b.height).coerceAtLeast(0); val need = ms[2].maxIntrinsicHeight(w)
    val before = min(art.roundToPx(), maxOf(rest - need, rest * 2 / 5)); val after = maxOf(rest - need, if (rest < 220.dp.roundToPx()) rest / 5 else if (rest < 320.dp.roundToPx()) rest * 3 / 10 else min(104.dp.roundToPx(), rest / 2)).coerceAtMost(w)
    // For a thought there is room for the answers from the beginning, so that nothing moves when it is turned.
    if (keep != null && keep.room != h) { val f = ms[4].measure(loose(h)).height; val r = (h - maxOf(d.height, f) - b.height).coerceAtLeast(0); keep.tall = min(min(art.roundToPx(), w), maxOf(r - need, r * 2 / 5)); keep.room = h }
    val whole = keep?.tall ?: before; val small = if (keep == null) after else min(whole, maxOf(rest - need, min(132.dp.roundToPx(), rest * 9 / 25)))
    if (keep != null) { keep.wide = w; if (turn.value > 0f && small < whole && keep.less != small) keep.less = small }
    val a = if (own) ms[0].measure(loose(rest)) else ms[0].measure(Constraints.fixed(w, (whole + (small - whole) * turn.value).roundToInt().coerceIn(0, rest))); val e = ms[2].measure(Constraints.fixed(w, (rest - a.height).coerceAtLeast(0)))
    layout(w, h) { a.place(0, 0); b.place(0, a.height); e.place(0, a.height + b.height); d.place(0, h - d.height) } }
/** One page. First what it is and why it was kept, and the question; then the thing itself, and how well it was remembered. */
@OptIn(ExperimentalLayoutApi::class) @Composable private fun Page(nav: Nav, i: Item, now: Now, end: (Int) -> Unit) { val leaf = now.leaf
    val low = ROOM.current.low; val thought = i.kind == "note"; val veil = remember(i.id) { Words.veil(i) }
    val l = look; val kind = Kinds.sort(i); val known = nav.looks.known[i.id]; val m = stateOf(i, nav.store.lib.untilOf(i)); val fresh = i.kind != "note" && i.opened == 0L && m.visits == 0; val tired = skips(i) >= 3; var turned by remember { mutableStateOf(thought && veil == null && i.note.isEmpty() && !tired) }; val plays = kind == "video" || kind == "audio"; val drawn = i.kind == "note" || kind in setOf("page", "text", "post") && known?.picture != true
    val days = now.days; LaunchedEffect(turned) { now.open = turned }; val note = rememberDraft("${i.id} keep", i.note) { v -> nav.store.edit(i.id) { copy(note = v) } }; val empty = remember { i.note.isBlank() }
    val tall = screenHeight(); val across = min(LocalConfiguration.current.screenWidthDp.dp - 36.dp, 540.dp); val art = if (thought) min(tall * .56f, across) else if (tall < 660.dp) tall * .30f else min(tall * .46f, across); val lift = animateFloatAsState(if (turned && (!thought || i.ask.isNotEmpty())) 1f else 0f, tween(if (nav.still) 1 else 360, easing = OUT), label = "art"); val turn = { if (!turned) { turned = true; nav.play("open"); nav.feel() } }; val openIt = { nav.open(i); turn() }
    LaunchedEffect(now.less) { val old = now.leaf; if (now.less > 0 && old != null && now.wide > 0) { val n = nav.looks.leaf(i, veil, old.shut.width, (now.less.toDouble() / now.wide).coerceIn(.2, 1.0)); now.leaf = n; now.second = n } }
    // When the page is turned its paper stays, but the title stands in the words then, not on it.
    val bare = turned && drawn && !thought; val scroll = rememberScrollState(); now.more = { scroll.maxValue > 0 }
    val face: @Composable () -> Unit = { if (turned && plays) Box(Modifier.onGloballyPositioned { now.keep = it.boundsInRoot() }) { Player(nav, i, rememberPlayer(nav, i), low = true) } else Box(Modifier.fillMaxSize().then(if (turned && !thought) Modifier.tap(openLabel(i), sink = 0.dp) { nav.open(i) } else Modifier)) { if (thought) { if (leaf != null) Thought(nav, leaf, nav.paperOf(i), turned && i.ask.isEmpty()) } else Cover(nav, i, 412.dp, Modifier.fillMaxSize(), align = if (bare) Alignment.Center else Alignment.TopCenter, bare = bare) } }
    val top: @Composable () -> Unit = { Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 10.dp).heightIn(min = 50.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { FlowRow(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) { T(nav.store.topic(i.topic)?.name ?: "No topic", size = 15f, weight = 660, color = DYE.current, lines = 1); Small(nav.why(i), lines = 1) }; Round("more", "More") { nav.scope.launch { nav.choose("This page", listOf(Option("Not now", 0, "clock", "It comes back another day."), Option("Keep it, but do not send it back", STILL, "still", "It stays in the library and never returns by itself."), Option("Let it go", DROP, "trash", "It moves to Recently deleted.", bad = true)))?.let(end) } } } }
    val words: @Composable () -> Unit = { Column(Modifier.fillMaxSize().onGloballyPositioned { now.words = it.boundsInRoot() }.drawWithContent { drawContent(); if (scroll.canScrollForward) { val s = 26.dp.toPx(); drawRect(Brush.verticalGradient(listOf(l.paper.copy(alpha = 0f), l.paper), size.height - s, size.height), Offset(0f, size.height - s), Size(size.width, s)) } }.verticalScroll(scroll).padding(horizontal = 24.dp).padding(bottom = 12.dp), Arrangement.spacedBy(14.dp)) { if (!turned) {
            if (!drawn) H(nameOf(i), size = big(32f), own = true) // the drawn cover already says it
            T(if (tired) "You have sent this away three times. It is fine to let it rest or go." else if (fresh) (if (i.note.isNotEmpty()) "“${i.note.take(160)}”" else "You saved this and have not opened it yet.") else veil?.cue ?: i.ask.ifEmpty { "What do you still remember about it?" }, size = 18.5f, own = true)
        } else if (thought) { if (i.ask.isNotEmpty()) { T(i.answer.ifEmpty { nameOf(i) }, size = 25f, weight = 600, height = 1.26f, own = true); if (i.answer.isNotEmpty()) T(nameOf(i), own = true) }; if (i.gist.isNotEmpty()) T(short(i.gist), color = l.ink2, own = true); if (i.note.isNotEmpty()) T(i.note, own = true); Marks(nav, i) { w -> nav.open(i, w) } }
        else { // richer than before: what it is, the person's own line in large letters, what it says, and the way into it
            if (i.ask.isNotEmpty()) T(i.ask, weight = 560, own = true) else H(nameOf(i), size = 24f, own = true); if (i.answer.isNotEmpty()) T(i.answer, size = 25f, weight = 600, height = 1.26f, own = true); if (i.ask.isNotEmpty()) T(nameOf(i), weight = 560, color = l.ink2, own = true)
            @Composable fun Own(style: TextStyle) = Field(note.value, { note.value = it }, "Why you keep it", "What is worth keeping? One line is enough.", show = false, style = style, bare = !empty)
            if (!empty) Own(if (i.answer.isEmpty()) type(25f, 560, height = 1.26f, own = true) else type(20f, 560, height = 1.3f, own = true)); val says = remember(i.gist, known) { short(i.gist.ifBlank { known?.lines.orEmpty().filter { it.isNotBlank() && it.trim() != i.title }.take(3).joinToString(" ") }) }; if (says.isNotEmpty()) T(says, color = l.ink2, lines = 3, own = true); val facts = nav.factsOf(i); if (facts.isNotEmpty()) Small(facts)
            if (!plays) Btn(openLabel(i), Modifier.fillMaxWidth()) { nav.open(i) }; Marks(nav, i) { w -> nav.open(i, w) }; if (empty) Own(type()) } } }
    val answers: @Composable () -> Unit = { Column { Quiet((if (fresh) "How well do you know it now?" else "How well did you remember it?") + if (low || nav.still || nav.store.prefs.flicked || tall < 672.dp * LocalDensity.current.fontScale) "" else " Or push the page: up if clear, sideways if hazy, down if forgotten.", Modifier.padding(horizontal = 24.dp, vertical = if (low) 4.dp else 8.dp)); BoxWithConstraints(Modifier.fillMaxWidth()) { val u = LocalDensity.current; val ruler = rememberTextMeasurer(); val word = type(if (low) 17f else 19f, 660, height = 1.2f); val later = type(15f, height = 1.2f); val most = with(u) { (maxWidth / 3 - 20.dp).toPx() }
        // All three in the same size, as large as the longest word allows with some air at both sides.
        val part = remember(most, word) { minOf(1f, most / WAY.values.maxOf { ruler.measure(it, word).size.width }) }; val less = remember(most, later, days) { minOf(1f, most / days.maxOf { ruler.measure(span(it), later).size.width }) }
        Row(Modifier.fillMaxWidth()) { listOf("Forgotten" to "gone", "Hazy" to "hazy", "Clear" to "clear").forEachIndexed { k, (n, s) -> val dark = if (l.lamp) Color(0xFF96CDCD) else Color(0xFF143438)
            Column(Modifier.weight(1f).height(if (low) 72.dp else 98.dp).background(Brush.horizontalGradient(if (k == 1) listOf(dark.copy(alpha = .09f), dark.copy(alpha = .015f)) else listOf(dark.copy(alpha = .03f), dark.copy(alpha = .13f)))).tap("$n, back in ${span(days[k])}") { end(k + 1) }, Arrangement.spacedBy(if (low) 0.dp else 2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Sign(s, if (low) 20.dp else 26.dp, DYE.current); T(n, size = (if (low) 17f else 19f) * part, weight = 660, lines = 1, height = 1.2f); T(span(days[k]), size = 15f * less, color = l.ink2, lines = 1, height = 1.2f) } } } } } }
    val foot: @Composable () -> Unit = { if (!turned) Column(Modifier.padding(horizontal = 24.dp).padding(top = 8.dp, bottom = if (low) 14.dp else 22.dp), Arrangement.spacedBy(10.dp)) {
            if (tired) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Btn("Just keep it", Modifier.weight(1f)) { end(STILL) }; Btn("Let it go", Modifier.weight(1f)) { end(DROP) } }; Btn("Show me once more", Modifier.fillMaxWidth(), Kind.MAIN, onClick = turn) }
            else if (fresh) { Btn(openLabel(i), Modifier.fillMaxWidth(), Kind.MAIN) { if (plays) turn() else openIt() }; Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Btn("Not now", Modifier.weight(1f)) { end(Schedule.LATER) }; Btn("I know it", Modifier.weight(1f), onClick = turn) } }
            else Btn(if (i.ask.isNotEmpty()) "Show the answer" else if (veil != null) "Unfold it" else "Show it", Modifier.fillMaxWidth(), Kind.MAIN, onClick = turn)
        } else answers() }
    Dyed(nav.paperOf(i)) { val paper = Modifier.fillMaxSize().shadow(18.dp).background(l.paper).semantics { paneTitle = "What came back" }
        if (low) Row(paper) { Box(if (turned && plays) Modifier.weight(.9f).fillMaxHeight().verticalScroll(rememberScrollState()) else Modifier.fillMaxHeight().aspectRatio(1f, true)) { face() }; Column(Modifier.weight(1f).fillMaxHeight()) { top(); Box(Modifier.weight(1f)) { words() }; foot() } }
        else Box(paper) { Stack(lift, art, turned && plays, if (thought) now else null, answers, face, top, words, foot) } }
}
private fun short(t: String) = if (t.length > 190) t.take(190).substringBeforeLast(' ') + " …" else t
