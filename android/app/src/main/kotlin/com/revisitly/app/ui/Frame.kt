package com.revisitly.app.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.revisitly.app.Revisitly
import com.revisitly.app.core.*
import com.revisitly.app.world.*
import com.revisitly.app.world.World
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs

data class Route(val name: String, val arg: String = "") { val tab get() = when (name) { "topic", "item" -> "library"; "above" -> "today"; else -> name } }
class Visiting(val ids: List<String>, val extra: Boolean)
enum class Turn { ON, OFF, UP, DOWN, CLIMB, LAND }

/** Where the person is, and how they get on and back. */
class Nav(app: Revisitly, activity: ComponentActivity, val world: World) : Desk(app, activity) {
    val stack = mutableStateListOf(Route("today")); val route get() = stack.last(); var visiting by mutableStateOf<Visiting?>(null); var order by mutableStateOf("new"); var top by mutableIntStateOf(0); var turn = Turn.UP; private set
    /** Down to there (px) words stand in the sky of the page. */
    var clear by mutableIntStateOf(0)
    private var byReader = false; private var byPage = false
    override fun covered(on: Boolean) { byReader = on; world.covered = byReader || byPage }
    /** The page has been moved up so far that no sky is left. */
    fun hide(on: Boolean) { byPage = on; world.covered = byReader || byPage }
    private val seen = HashMap<String, Int>()
    /** One bird for each thing that returns, above the ridge of its day. */
    /** How far down (px) the words reach that stand in the sky of the page above the ridges: the mountains begin below them. */
    var roof by mutableIntStateOf(0)
    /** While the day runs on for hours, the paper and the words go with the hour it has reached. */
    suspend fun dayRuns() { try { if (!still && world.hourToGo > 1.5) { val until = System.nanoTime() + 6_000_000_000; while (world.hourToGo > .1 && System.nanoTime() < until) { app.passing = world.hourShown; delay(90) } } } finally { app.passing = null } }
    fun birds() { val now = System.currentTimeMillis(); val lib = store.lib; world.setBirds(lib.shown.filter { !it.still || it.id == friend }.map { i -> val p = paperOf(i); val stamp = listOf(i.title, p, i.log.size).hashCode(); if (seen.put(i.id, stamp).let { it != null && it != stamp }) world.forget(i.id); BirdOf(i.id, p, i.clarity(now), maxOf(0, ridgeOf(daysTo(i).toDouble()))) }); world.order = seats(.3, .95).at; scope.launch(Dispatchers.Default) { world.roots = lib.rooted().map { (p, deep) -> Root(p, deep) } } }
    /** Somebody who came by today without being called. */
    var friend: String? = null
    /** Where everybody sits: on the ridge of the day it returns, the earliest on the left. [from], [to]: across the window, 0 to 1. */
    fun seats(from: Double, to: Double): Seats {
        val lib = store.lib; val u = activity.resources.displayMetrics.density.toDouble(); val rows = List(5) { ArrayList<Pair<Long, String>>() }; for (i in lib.shown) if (!i.still) rows[maxOf(0, ridgeOf(daysTo(i).toDouble()))] += stateOf(i, lib.untilOf(i)).due to i.id
        val at = HashMap<String, Crest>(); val px = DoubleArray(5); rows.forEachIndexed { k, r -> r.sortBy { it.first }; val gap = (to - from) / maxOf(r.size, 3); r.forEachIndexed { n, x -> at[x.second] = Crest(k, from + gap * (n + .5)) }; px[k] = (gap * world.w / u * 1.7).coerceIn(13.0, LARGE[k]) * u }; return Seats(at, px)
    }
    override fun fly(s: Sheet, id: String, away: Boolean, after: () -> Unit) {
        if (!away || still) return super.fly(s, id, away, after); birds(); val c = s.card; val h = minOf(c.h, c.w * 1.42)
        scope.launch { launch { world.fold(Card(c.x, c.y + c.h - h, c.w, h), id, How.OFF) { k -> if (k == -1) { s.folding = true; s.going = true }; creasing(k) } }; delay(1300); after() }
    }
    private fun moved(from: Route) { if (from.name == "above") world.sitDown(null); val a = TABS.indexOfFirst { it.first == from.name }; val b = TABS.indexOfFirst { it.first == route.name }; turn = if (a >= 0 && b >= 0) (if (b > a) Turn.ON else Turn.OFF) else if (route.name == "above") Turn.CLIMB else if (from.name == "above" && b == 0) Turn.LAND else if (b >= 0) Turn.DOWN else Turn.UP; hush() }
    fun go(name: String, arg: String = "") {
        val r = Route(name, arg); val tab = TABS.any { it.first == name }; if (r == route) { if (tab) top++; return }; val was = route
        if (tab) { stack.clear(); if (name != "today") stack += Route("today"); stack += r } else stack += r; moved(was)
    }
    fun back(to: String = "library") { val was = route; if (stack.size > 1) stack.removeAt(stack.lastIndex) else if (route.name != to) { stack.clear(); stack += Route("today"); if (to != "today") stack += Route(to) }; moved(was) }
    fun visit(ids: List<String>, extra: Boolean = false) { if (visiting == null && ids.isNotEmpty()) { hush(); hide(false); world.sitDown(null); visiting = Visiting(ids, extra) } }
    companion object { private val LARGE = doubleArrayOf(54.0, 44.0, 36.0, 29.0, 24.0); val TABS = listOf("today" to "Today", "library" to "Library", "" to "Save", "search" to "Search", "you" to "You") }
}
/** How the window is divided. [wide]: the menu stands at its left side and takes [left]. [low]: a phone held sideways, which has little height. [column]: how wide a page is. [free]: beside the page the world is seen. */
@Immutable data class Room(val wide: Boolean = false, val low: Boolean = false, val left: Dp = 0.dp, val column: Dp = 0.dp, val free: Boolean = false)
val ROOM = compositionLocalOf { Room() }
/** Large words are smaller where there is little height. */
@Composable fun big(size: Float) = if (ROOM.current.low) size * .7f else size
/** Nothing at the sides lies under a camera or the buttons of the system. */
@Composable fun Modifier.sides() = windowInsetsPadding(WindowInsets.displayCutout.union(WindowInsets.navigationBars).only(WindowInsetsSides.Horizontal))

@Composable fun Shell(nav: Nav) {
    val p = nav.store.prefs; val night by animateFloatAsState(if (nav.app.night) 1f else 0f, tween(if (nav.still) 1 else 700), label = "night")
    CompositionLocalProvider(LocalLook provides lookAt(night)) { BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture { awaitFirstDown(false, PointerEventPass.Initial); nav.world.hurry() } }) {
        val density = LocalDensity.current; val safe = WindowInsets.displayCutout.union(WindowInsets.navigationBars); val away = with(density) { safe.getLeft(density, LayoutDirection.Ltr).toDp() to safe.getRight(density, LayoutDirection.Ltr).toDp() }; val across = maxWidth; val along = maxHeight
        val room = remember(across, along, away) { val low = across > along && along < 480.dp; val wide = low || across >= 600.dp; val left = if (wide) 96.dp + away.first else 0.dp; val rest = across - left - away.second; val column = if (!wide) across else if (low) min(rest, (rest * .74f).coerceIn(340.dp, 560.dp)) else min(rest, 560.dp); Room(wide, low, left, column, wide && across > along && rest - column >= 130.dp) }; val wide = room.wide
        SideEffect { nav.world.offset = if (room.free) .2 else 0.0; nav.world.places = if (room.free) LOW else PLACES; nav.world.still = nav.still }
        LaunchedEffect(nav.app.hour) { val w = nav.world; w.setHour(nav.app.hour); nav.dayRuns() }; LaunchedEffect(nav.store.lib, nav.app.minute, p.started) { if (nav.store.ready && p.started) nav.birds() }; LaunchedEffect(nav.store.trouble) { nav.store.trouble?.let { nav.say(it); nav.store.trouble = null } }
        CompositionLocalProvider(ROOM provides room) {
            if (!nav.store.ready) return@CompositionLocalProvider
            if (!p.started) Start(nav) else {
                val aside by animateFloatAsState(if (nav.visiting != null) 1f else 0f, tween(if (nav.still) 1 else 300), label = "aside")
                if (aside < 1f) { Pages(nav, { aside }, room); Bar(nav, { aside }, room, along) }; nav.visiting?.let { v -> key(v) { Visit(nav, v) } }
            }
            nav.reading?.let { r -> key(r) { Reader(nav, r) } }; Sheets(nav); Saying(nav, p.started && nav.visiting == null && nav.reading == null && !wide)
        }
    } }
}

/** How a page comes and goes: 0 on its way in, 1 there, 2 gone. Read while drawing only, so that nothing is laid out again. */
class Coming(val at: State<Float>, val turn: Turn, val here: Boolean)
val COMING = compositionLocalOf { Coming(mutableFloatStateOf(1f), Turn.UP, true) }

@Composable private fun Pages(nav: Nav, aside: () -> Float, room: Room) {
    val holder = rememberSaveableStateHolder(); var away by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(nav.stack.size > 1 && nav.sheets.isEmpty() && nav.visiting == null && nav.reading == null) { flow -> try { flow.collect { away = it.progress }; nav.back(); away = 0f } catch (e: CancellationException) { animate(away, 0f) { v, _ -> away = v } } }
    LaunchedEffect(nav.route, nav.visiting) { if (nav.visiting == null && nav.route.name !in setOf("topic", "item", "search")) nav.world.focus(null) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1 - aside(); translationY = aside() * 40.dp.toPx() }) {
        if (room.free && nav.route.name == "today") Ridges(nav, Float.MAX_VALUE)
        // Above the ridges there is no page: the whole window is the land, and everybody sits.
        val bar = with(LocalDensity.current) { 70.dp.toPx() } + WindowInsets.navigationBars.getBottom(LocalDensity.current); val high = nav.route.name == "above" && nav.visiting == null; LaunchedEffect(high, nav.store.lib, nav.app.minute, room, nav.roof) { if (high) { nav.clear = 0; nav.hide(false); nav.world.under = null; nav.world.scroll(0.0); nav.world.perch(emptyList()); nav.world.go("above", clear = nav.roof.toDouble(), floor = nav.world.h - if (room.wide || room.low) 0f else bar); nav.world.sitDown(nav.seats(if (room.wide) room.left.value * nav.activity.resources.displayMetrics.density / nav.world.w + .04 else .3, .95)) } }
        AnimatedContent(nav.route, Modifier.padding(start = room.left).then(if (room.wide) Modifier.width(room.column) else Modifier.fillMaxWidth()).fillMaxHeight(), { (EnterTransition.None togetherWith ExitTransition.None).using(SizeTransform(false)) }, label = "page", contentKey = { it }) { r ->
            val turn = remember { nav.turn }; val out = if (r == nav.route) turn else nav.turn
            val at = transition.animateFloat({ tween(if (nav.still) 1 else 430, easing = if (out == Turn.ON || out == Turn.OFF) FastOutSlowInEasing else OUT) }, "come") { when (it) { EnterExitState.PreEnter -> 0f; EnterExitState.Visible -> 1f; EnterExitState.PostExit -> 2f } }
            holder.SaveableStateProvider(r.toString()) { Box(Modifier.graphicsLayer { translationY = away * 90.dp.toPx(); alpha = 1 - away * .35f }) { CompositionLocalProvider(COMING provides Coming(at, out, r == nav.route)) { when (r.name) { "today" -> TodayPage(nav); "above" -> Box(Modifier.fillMaxSize()); "library" -> LibraryPage(nav); "topic" -> TopicPage(nav, r.arg); "item" -> ItemPage(nav, r.arg); "search" -> SearchPage(nav); "you" -> YouPage(nav) } } } }
        }
        val up = animateFloatAsState(if (nav.route.name == "above") 1f else 0f, tween(if (nav.still) 1 else 420), label = "up"); val there by remember { derivedStateOf { up.value > 0f } }; if (there) Above(nav) { up.value * (1 - away * .5f) }
    }
}
/** The tabs are neighbours on one strip of folded paper: one panel folds away while the next opens. Deeper pages rise from below. */
private fun Modifier.turning(c: Coming, crest: () -> Float) = graphicsLayer { val v = c.at.value; val coming = v < 1; val k = if (coming) 1 - v else v - 1; far(); if (k == 0f) return@graphicsLayer
    if (c.turn == Turn.ON || c.turn == Turn.OFF) { val s = if (c.turn == Turn.ON) 1 else -1; val d = if (coming) s else -s; translationX = d * k * size.width; rotationY = d * k * 72; transformOrigin = TransformOrigin(if (d > 0) 0f else 1f, .45f) }
    else if (coming && c.turn == Turn.LAND) { translationY = k * size.height * .72f } else if (coming) { translationY = k * size.height * .30f; rotationX = -26 * k; alpha = minOf(1f, v * 3); transformOrigin = TransformOrigin(.5f, (crest() / size.height).coerceIn(0f, 1f)) } else if (c.turn == Turn.CLIMB) { translationY = k * size.height } else { translationY = if (c.turn == Turn.DOWN) k * size.height * .3f else 0f; alpha = 1 - k } }
    .drawWithContent { drawContent(); val v = c.at.value; val k = abs(1 - v); if (k > 0 && (c.turn == Turn.ON || c.turn == Turn.OFF)) drawRect(Color(0xFF04181C).copy(alpha = k * .34f), Offset(0f, crest().coerceAtLeast(0f) + 40.dp.toPx())) }

/** What stands on the upper edge of a page. [back]: the paper of a topic that lies behind it. [tone]: it is the back of a sheet of this topic. */
class Edge(val tall: Dp = 118.dp, val seed: Int = 5, val number: String = "", val back: Int = -1, val tone: Int = -1)
/**
 * A page: some sky with words in it, then the nearest ridge, which is the page itself.
 * [words]: something is written in the sky, so the mountains begin below it. [perch]: birds that sit on that ridge, each [seat] large; [places]: how many there is room for (0: as many as sit there). [flip]: how far the sheet is turned over, in degrees.
 * [pull]: the sky is pulled down with a finger, like a blind: far enough, and this is called.
 * [beside]: words beside the number that is cut through the paper; they are told where it ends. [tools]: the round buttons above the words. [corner]: one thing at the right side of the sky that leads somewhere. Both stay where they are as long as there is sky.
 */
@Composable fun PaperPage(nav: Nav, skyMin: Dp, edge: Edge, sky: @Composable ColumnScope.() -> Unit, state: LazyListState = rememberLazyListState(), perch: List<String> = emptyList(), places: Int = 0, seat: Dp = 62.dp, words: Boolean = true, flip: (() -> Float)? = null, beside: (@Composable BoxScope.(Dp) -> Unit)? = null, over: (@Composable BoxScope.(skyHeight: Dp, words: Dp) -> Unit)? = null, corner: (@Composable () -> Unit)? = null, tools: (@Composable () -> Unit)? = null, pull: (() -> Unit)? = null, content: LazyListScope.() -> Unit) {
    val room = ROOM.current; val low = room.low; val edge = if (low && edge.number.isEmpty() && edge.tall > 56.dp) Edge(56.dp, edge.seed, "", edge.back, edge.tone) else edge; val seat = if (low) min(seat, 44.dp) else seat
    val l = look; val leaf = laidOver(Color(Rim.leaf(false, edge.tone)), Color(Rim.leaf(true, edge.tone)), l.night); val density = LocalDensity.current; val c = COMING.current; val wide = room.wide; var skyH by remember { mutableIntStateOf(with(density) { skyMin.roundToPx() }) }; val left = with(density) { room.left.toPx() }
    val crest = { if (state.firstVisibleItemIndex == 0) (skyH - state.firstVisibleItemScrollOffset).toFloat() else -1e5f }
    var drawn by remember { mutableFloatStateOf(0f) }; val scope = rememberCoroutineScope(); val far by rememberUpdatedState(pull)
    // Held sideways the words stand between the round buttons, else below them.
    val pad = if (low) 8.dp else if (wide) 34.dp else 14.dp; val under = if (tools == null || low) 0.dp else if (words) 56.dp else 48.dp; val between = if (tools != null && low) 58.dp else 0.dp
    var told by remember { mutableIntStateOf(-1) }; val bar = WindowInsets.statusBars.getTop(density); val head = bar + with(density) { (pad + under).roundToPx() }
    // How far the page goes until the words in the sky have faded: before they reach the round buttons, or the clock.
    val until = with(density) { if (under > 0.dp) 22.dp.toPx() else pad.toPx() + maxOf(0f, bar / 2f - 10.dp.toPx()) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val skyMin = if (low) min(skyMin, maxHeight * .32f) else skyMin; val w = maxWidth; val tall = constraints.maxHeight; fun ridge(night: Boolean) = Rim(w.value.toDouble(), edge.tall.value.toDouble(), edge.seed, edge.number, edge.back, night, density.density.toDouble(), edge.tone)
        // Between day and night the picture of the night lies over that of the day, as clear as the paper below them is dark. Before and after there is one picture only.
        val light = l.night < 1f; val dark = l.night > 0f; val byDay = remember(w, edge.tall, edge.seed, edge.number, edge.back, edge.tone, light) { if (light) ridge(false) else null }; val byNight = remember(w, edge.tall, edge.seed, edge.number, edge.back, edge.tone, dark) { if (dark) ridge(true) else null }; val rim = byDay ?: byNight!!; val pictures = remember(byDay, byNight) { listOfNotNull(byDay, byNight).map { it.picture.asImageBitmap() } }
        if (c.here) {
            LaunchedEffect(nav.visiting == null, told, words, head) { if (nav.visiting != null || told < 0) return@LaunchedEffect; nav.clear = if (words) head + told + with(density) { 22.dp.roundToPx() } else 0; nav.world.go(nav.route.name, clear = nav.clear.toDouble()) }
            // Only on this paper does a sheet that folds throw a shadow.
            LaunchedEffect(nav.visiting == null, w, tall) { if (nav.visiting != null) nav.world.under = null else snapshotFlow { crest() + drawn }.distinctUntilChanged().collect { y -> val top = maxOf(0f, y + 34 * density.density); nav.world.under = Card(left.toDouble(), top.toDouble(), (w.value * density.density).toDouble(), (tall - top).toDouble()) } }
            LaunchedEffect(Unit) { snapshotFlow { if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat() else skyH.toFloat() }.distinctUntilChanged().collect { nav.world.scroll(it.toDouble()); nav.hide(it >= skyH) } }
            LaunchedEffect(perch, rim, wide, skyH, places, seat) { if (perch.isEmpty()) { nav.world.perch(emptyList()); return@LaunchedEffect }
                snapshotFlow { crest() + drawn }.distinctUntilChanged().collect { y -> val n = minOf(perch.size, 5); val s = seat.value + if (wide && !low) 12.0 else 0.0; val room = w.value - 56.0; val u = density.density; nav.world.perch(perch.take(n).mapIndexed { k, id -> val x = 28 + s * .4 + if (places > 1) k * (room - s * .8) / (places - 1) else if (n > 1) k * (room - s * .8) / (n - 1) else room * .3; Seat(id, left + x * u, y + (rim.at(x) + 2) * u, s * u) }) } }
            LaunchedEffect(nav.top) { if (nav.top > 0) state.animateScrollToItem(0) }
        }
        val pulling = if (pull == null) Modifier else Modifier.pointerInput(Unit) { var back: Job? = null; awaitEachGesture {
            val d = awaitFirstDown(false, PointerEventPass.Initial); if (d.position.y > crest() || state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0) return@awaitEachGesture; val slop = viewConfiguration.touchSlop; var on = false; var k = 0f
            while (true) { val p = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == d.id }
                if (p == null || !p.pressed) { if (on) { p?.consume(); if (p != null && k > .42f) far?.invoke() else { nav.world.lean("above", 0.0); back = scope.launch { animate(drawn, 0f, animationSpec = tween(320, easing = OUT)) { v, _ -> drawn = v } } } }; break }
                val m = p.position - d.position; if (!on) { if (m.y < -slop || abs(m.x) > slop && abs(m.x) > m.y) break; if (m.y < slop) continue; on = true; back?.cancel(); nav.play("crease"); nav.feel() }
                p.consume(); k = (m.y / (size.height * .34f)).coerceIn(0f, 1f); drawn = maxOf(0f, m.y * .8f); nav.world.lean("above", k * .8) } } }.graphicsLayer { translationY = drawn }
        LazyColumn(Modifier.fillMaxSize().then(pulling).pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(); if (d.position.y > crest()) return@awaitEachGesture; val u = waitForUpOrCancellation() ?: return@awaitEachGesture; val x = (u.position.x + left).toDouble(); val y = u.position.y.toDouble(); val id = nav.world.pick(x, y); if (id != null && nav.store.item(id) != null) nav.go("item", id) else { nav.world.startle(x, y); nav.play("wings") } } }
            .turning(c, crest).then(if (flip == null) Modifier else Modifier.graphicsLayer { rotationY = flip(); far() }.drawWithContent { drawContent(); val k = abs(flip()) / 90; if (k > 0) drawRect(Color(0xFF04181C).copy(alpha = k * .26f), Offset(0f, crest().coerceAtLeast(0f) + edge.tall.toPx())) }).drawBehind { val y = if (state.firstVisibleItemIndex == 0) crest() + edge.tall.toPx() - 1 else if (state.firstVisibleItemIndex == 1) edge.tall.toPx() - state.firstVisibleItemScrollOffset - 1 else 0f; drawRect(leaf, Offset(0f, y.coerceAtLeast(0f))) }.imePadding(),
            state, PaddingValues(bottom = if (wide) 40.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 110.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
            item("sky") { Spacer(Modifier.height(with(density) { skyH.toDp() })) }
            item("rim") { Box(Modifier.fillMaxWidth().height(edge.tall)) { pictures.forEachIndexed { k, p -> Image(p, null, Modifier.fillMaxWidth().requiredHeight(edge.tall + Rim.ABOVE.dp).offset(y = (-Rim.ABOVE / 2).dp), contentScale = ContentScale.FillBounds, alpha = if (k > 0) l.night else 1f) }; beside?.invoke(this, rim.wide.dp) } }
            content()
        }
        Column(Modifier.fillMaxWidth().onSizeChanged { skyH = it.height }.graphicsLayer { val v = c.at.value; val k = abs(1 - v); val gone = skyH - crest(); translationY = -gone.coerceAtMost(skyH * 1.5f) + (if (v < 1) k * 14.dp.toPx() else 0f); alpha = ((1 - k * (if (v > 1) 2.4f else 1f)) * (1 - gone / until)).coerceIn(0f, 1f) }.veiled(nav.app).heightIn(min = skyMin).statusBarsPadding().heightIn(min = if (between > 0.dp) 70.dp else 0.dp).padding(start = 24.dp + between, end = 24.dp + between, top = pad + under, bottom = if (low) 14.dp else 22.dp)) { CompositionLocalProvider(LocalLook provides nav.app.above(l)) { Column(Modifier.fillMaxWidth().onSizeChanged { told = it.height }) { sky() } } }
        // The round buttons and the corner stay in the sky while there is any and go when the ridge comes up to them: nothing lies on the clock, nothing floats over what is read, nothing unseen can be tapped. Back works everywhere with the finger.
        @Composable fun Stays(top: Dp, body: @Composable () -> Unit) { Box(Modifier.fillMaxWidth().statusBarsPadding().graphicsLayer { val v = c.at.value; val k = abs(1 - v); val room = ((crest() - bar - top.toPx() - 30.dp.toPx()) / 24.dp.toPx()).coerceIn(0f, 1f); translationY = if (room == 0f) -size.height - top.toPx() else top.toPx() + (if (v < 1) k * 14.dp.toPx() else 0f); alpha = (room * (1 - k * (if (v > 1) 2.4f else 1f)) * (1 - drawn / 90.dp.toPx())).coerceIn(0f, 1f) }.padding(horizontal = 14.dp), Alignment.TopEnd) { body() } }
        tools?.let { Stays(pad, it) }; corner?.let { Stays(if (low) 4.dp else if (wide) 22.dp else 6.dp, it) }
        // What has been scrolled away does not run through the clock.
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).drawBehind { val k = ((-crest() - 40.dp.toPx()) / 30.dp.toPx()).coerceIn(0f, 1f); if (k > 0) drawRect(leaf.copy(alpha = k)) })
        over?.let { Box(Modifier.fillMaxWidth().height(with(density) { skyH.toDp() }).graphicsLayer { val v = c.at.value; val gone = skyH - crest(); val room = ((head + told - bar - gone) / 24.dp.toPx()).coerceIn(0f, 1f); /* also what stands here has faded before it reaches the clock */ translationY = if (room == 0f) -2f * skyH else -gone; alpha = (room * (1 - abs(1 - v) * 2) * (1 - drawn / 90.dp.toPx())).coerceIn(0f, 1f) }) { it(with(density) { skyH.toDp() }, with(density) { (head + told).toDp() }) } }
    }
}
/** As one picture laid over the other mixes them. */
private fun laidOver(a: Color, b: Color, k: Float) = Color(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k)
/** What lies between the sky and the words in it, so that they can be read at every hour; [end]: where it has faded, in px. */
fun Modifier.veiled(app: Revisitly, end: Float = 0f) = drawBehind { val v = app.veil; if (v.alpha > 0f) { val h = if (end > 0) end else size.height; drawRect(Brush.verticalGradient(.4f to v, .96f to v.copy(alpha = 0f), endY = h), size = Size(size.width, h)) } }
/** A piece of the paper, with the margins every piece has. */
fun LazyListScope.piece(key: String, top: Dp = 0.dp, bottom: Dp = 20.dp, body: @Composable ColumnScope.() -> Unit) = item(key) { Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = top, bottom = bottom), Arrangement.spacedBy(16.dp), content = body) }
/** Pleats open one after the other when a list comes. */
@Composable fun Modifier.opening(nav: Desk, k: Int): Modifier { if (k > 7 || nav.still) return this; val a = remember { Animatable(0f) }; LaunchedEffect(Unit) { a.animateTo(1f, tween(460, 90 + 38 * k, OUT)) }; return graphicsLayer { if (a.value < 1) { rotationX = -78 * (1 - a.value); alpha = minOf(1f, a.value * 2); far(700.dp); transformOrigin = TransformOrigin(.5f, 0f) } } }
@Composable fun screenHeight() = LocalConfiguration.current.screenHeightDp.dp
@Composable fun Tools(nav: Nav, to: String, label: String? = null, sign: String = "more", leave: (() -> Unit)? = null, act: () -> Unit = {}) { val paper = lookAt(if (nav.app.night) 1f else 0f); CompositionLocalProvider(LocalLook provides paper) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Round("back", "Back", paper = true) { if (leave != null) leave() else nav.back(to) }; if (label != null) Round(sign, label, paper = true, onClick = act) } } }

@Composable private fun BoxScope.Bar(nav: Nav, aside: () -> Float, room: Room, high: Dp) {
    val l = look; val wide = room.wide; val inset = WindowInsets.systemBars.asPaddingValues(); val step = min(94.dp, (high - inset.calculateTopPadding() - inset.calculateBottomPadding() - 6.dp) / 5); fun DrawScope.panel(k: Int) { val even = k % 2 == 1; val a: Color; val b: Color; if (l.lamp) { a = if (even) Color.Black.copy(alpha = .16f) else Color(0xFF96CDCD).copy(alpha = .05f); b = if (even) Color(0xFF96CDCD).copy(alpha = .05f) else Color.Black.copy(alpha = .20f) } else { a = Color(0xFF143438).copy(alpha = if (even) .055f else .01f); b = Color(0xFF143438).copy(alpha = if (even) 0f else .075f) }; drawRect(if (wide) Brush.verticalGradient(listOf(a, b)) else Brush.horizontalGradient(listOf(a, b))) }
    val tabs: @Composable (Modifier) -> Unit = { m -> Nav.TABS.forEachIndexed { k, (id, name) -> val on = id.isNotEmpty() && nav.route.tab == id
        Column(m.drawBehind { panel(k) }.tap(role = if (id.isEmpty()) Role.Button else Role.Tab, sink = 1.dp) { if (id.isEmpty()) nav.save() else { nav.play("tap"); nav.feel(); nav.go(id) } }.semantics(mergeDescendants = true) { if (id.isNotEmpty()) selected = on }, Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            if (id.isEmpty()) Box(Modifier.size(54.dp, if (room.low) 32.dp else 38.dp).background(VERMILION, CutShape(12.dp)), Alignment.Center) { Sign("plus", 26.dp, Color(0xFF10211F), 2.4f) } else Sign(id, color = if (on) l.ink else l.ink2, thick = if (on) 2.3f else 1.75f)
            T(name, size = 14f, weight = if (on || id.isEmpty()) 680 else 540, color = if (on || id.isEmpty()) l.ink else l.ink2, lines = 1, height = 1.2f) } } }
    if (wide) Box(Modifier.align(Alignment.CenterStart).graphicsLayer { translationX = -aside() * size.width }.width(room.left).fillMaxHeight().background(l.paper).padding(start = room.left - 96.dp).windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical))) { Column(Modifier.align(Alignment.Center)) { tabs(Modifier.size(96.dp, step)) } }
    else Row(Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = aside() * size.height * 1.1f; shadowElevation = 10.dp.toPx() }.fillMaxWidth().background(l.paper).navigationBarsPadding().height(70.dp)) { tabs(Modifier.weight(1f).fillMaxHeight()) }
}
private typealias DrawScope = androidx.compose.ui.graphics.drawscope.DrawScope
