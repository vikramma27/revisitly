package com.revisitly.app.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.revisitly.app.core.*
import com.revisitly.app.data.Looks.Leaf
import com.revisitly.app.world.Card
import com.revisitly.app.world.How
import com.revisitly.app.world.Seat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlin.math.min
import kotlin.math.roundToInt

private const val STILL = -1; private const val DROP = -2
fun Rect.card() = Card(left.toDouble(), top.toDouble(), width.toDouble(), height.toDouble())
/** The sounds and the ticks of folding, crease by crease. */
fun Desk.creasing(k: Int) { if (k in 0..4) { play("crease"); feel(HapticFeedbackConstants.CLOCK_TICK) } else if (k == 6) play("wings") }

/** One page after the other comes back, asks what is left of it, is folded and flies as far as it is remembered. At the end all of them cross the sky side by side and come down on the ridges of their days. */
@Composable fun Visit(nav: Nav, v: Visiting) {
    val queue = remember { v.ids.filter { nav.store.item(it) != null } }; var at by remember { mutableIntStateOf(0) }; var rect by remember { mutableStateOf<Rect?>(null) }; var shown by remember { mutableStateOf(false) }; var said by remember { mutableStateOf("") }; var over by remember { mutableStateOf(false) }; val flown = remember { mutableStateListOf<Pair<String, Int>>() }; var got by remember { mutableStateOf(CompletableDeferred<Int>()) }; var there by remember { mutableFloatStateOf(0f) }; var landed by remember { mutableStateOf(emptySet<Int>()) }; var foot by remember { mutableFloatStateOf(0f) }
    val here = remember { Animatable(0f) }; val scope = rememberCoroutineScope(); val u = LocalDensity.current.density; val sky = nav.app.above(look); var leaf by remember { mutableStateOf<Leaf?>(null) }; val side = with(LocalDensity.current) { min((LocalConfiguration.current.screenWidthDp - 36).dp.toPx(), 900f).roundToInt() }; val leave = { nav.looks.veil.clear(); if (!over) queue.getOrNull(at)?.let { nav.world.release(it) }; nav.world.perch(emptyList()); nav.visiting = null }; BackHandler(nav.reading == null && nav.sheets.isEmpty()) { leave() }
    LaunchedEffect(Unit) { nav.world.focus(null); nav.world.go("visit"); launch { here.animateTo(1f, tween(if (nav.still) 1 else 220)) }; if (queue.isEmpty()) { nav.visiting = null; return@LaunchedEffect }
        while (at < queue.size) { val id = queue[at]; got = CompletableDeferred(); shown = false; snapshotFlow { rect }.first { it != null }; val r = rect!!; val one = nav.store.item(id); val hidden = one?.let(Words::veil); nav.looks.veil.clear(); if (hidden != null) nav.looks.veil[id] = hidden; leaf = if (one?.kind == "note") nav.looks.leaf(one, hidden, side) else null; delay(30)
            nav.world.unfold(id, r.card()) { k -> if (k == 0) nav.play("open") }; shown = true; val g = got.await(); val now = System.currentTimeMillis(); val was = nav.store.item(id); var ridge = 1
            when (g) { STILL -> { nav.store.edit(id) { copy(still = true) }; said = "Kept. It stays here now." }; DROP -> { nav.store.edit(id) { copy(del = now) }; said = ""; nav.say("Let go.") { nav.store.edit(id) { copy(del = 0) } } }
                else -> { if (!v.extra || g != Schedule.LATER) nav.store.answer(id, g, now); val i = nav.store.item(id); if (i != null) { val n = maxOf(1, nav.daysTo(i)); ridge = maxOf(0, ridgeOf(n.toDouble())); said = "Back " + inDays(n, now + n * Schedule.DAY); flown += id to n } } }
            nav.play(when (g) { Schedule.GONE -> "gone"; Schedule.HAZY -> "hazy"; Schedule.CLEAR -> "clear"; else -> "tap" }); nav.feel(HapticFeedbackConstants.CONFIRM); val from = rect ?: r; there = maxOf(90 * u, ((nav.world.sign(ridge, .5)?.y ?: 0.0) - 86 * u).toFloat()); shown = false; rect = null; nav.world.group(id, ridge); at++
            val fly = scope.launch { nav.world.fold(from.card(), id, when (g) { Schedule.GONE -> How.DROP; Schedule.HAZY -> How.WAVER; Schedule.CLEAR -> How.SOAR; else -> How.OFF }) { nav.creasing(it) } }; withTimeoutOrNull(if (at < queue.size) 1750 else 2300) { fly.join() }; if (nav.still) delay(900); if (was == null) continue }
        said = ""; over = true; nav.looks.veil.clear(); nav.world.perch(emptyList()); nav.play("end"); nav.birds(); val end = snapshotFlow { foot }.first { it > 0 }; nav.world.finishAll()
        val clear = end + 128 * u; nav.clear = clear.toInt(); nav.world.go("today", speed = 1.4, clear = clear.toDouble()); nav.world.parade(flown.map { it.first }, nav.world.w / 2, (clear - 62 * u).toDouble()) { k -> landed = landed + k; nav.play("tap") } }
    // The ones that wait sit on the page that is open. When it folds away they fly up, and come down on the next one.
    LaunchedEffect(rect, at, shown) { val r = rect; if (over || r == null) return@LaunchedEffect; nav.world.perch(if (!shown) emptyList() else queue.drop(at + 1).take(4).mapIndexed { k, id -> Seat(id, (r.right - (40 + k * 54) * u).toDouble(), (r.top + 2 * u).toDouble(), (54 * u).toDouble()) }) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = here.value }) {
        if (over) BoxWithConstraints(Modifier.fillMaxSize()) { Ridges(nav, constraints.maxHeight - 20 * u, landed) }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(54.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { val left = queue.size - at; T(if (over || left <= 0) "" else if (left == 1) "The last one" else "$left to go", weight = 640, color = sky.ink); Round("close", "Stop here", color = sky.ink) { leave() } }
            Box(Modifier.weight(1f).widthIn(max = 540.dp).fillMaxWidth().padding(top = if (over) 8.dp else 40.dp)) {
                val id = queue.getOrNull(at); val i = id?.let { nav.store.item(it) ?: nav.store.lib.items[it] }; if (!over && i != null) key(at) { Box(Modifier.fillMaxSize().onGloballyPositioned { rect = it.boundsInRoot() }) { if (shown) Page(nav, i, leaf) { g -> if (!got.isCompleted) got.complete(g) } } }
                if (over) Finish(flown.map { it.second }, sky, Modifier.onGloballyPositioned { foot = it.boundsInRoot().bottom }) { leave() }
            }
        }
        if (said.isNotEmpty() && !shown && !over) Flown(nav, said, there, sky)
    }
}
@Composable private fun Flown(nav: Desk, text: String, y: Float, sky: Look) { val a = remember(text) { Animatable(0f) }; LaunchedEffect(text) { delay(if (nav.still) 0 else 900); a.animateTo(1f, tween(320)); delay(900); a.animateTo(0f, tween(300)) }; H2(text, Modifier.fillMaxWidth().padding(horizontal = 24.dp).graphicsLayer { alpha = a.value; translationY = y + (1 - a.value) * 14.dp.toPx() }.semantics { liveRegion = LiveRegionMode.Polite }, sky.ink) }
@Composable private fun H2(t: String, m: Modifier, c: Color, size: Float = 34f) = T(t, m, size, 620, c, cut = true, align = TextAlign.Center)
private val NUM = listOf("no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve")
/** [days]: when each of today's birds comes back. */
@Composable private fun Finish(days: List<Int>, sky: Look, modifier: Modifier, done: () -> Unit) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) { H2(if (days.isEmpty()) "Done." else "All on their way.", Modifier.semantics { heading() }, sky.ink, 46f)
    val parts = listOf(days.count { it == 1 } to "tomorrow", days.count { it in 2..6 } to "this week", days.count { it in 7..30 } to "this month", days.count { it > 30 } to "later").filter { it.first > 0 }
    if (parts.isNotEmpty()) T(parts.mapIndexed { k, (n, t) -> val w = NUM.getOrNull(n) ?: "$n"; (if (k > 0) w else w.replaceFirstChar { it.uppercase() } + if (n == 1) " comes back" else " come back") + " " + t }.joinToString(", ") + ".", Modifier.widthIn(max = 330.dp), 18f, 460, sky.ink, align = TextAlign.Center); Spacer(Modifier.height(4.dp)); Btn("Back to today", kind = Kind.MAIN, onClick = done) }

/** The sheet of a thought. When it is turned, the flap opens upwards and the word stands there. */
@Composable private fun Thought(nav: Nav, leaf: Leaf, paper: Int, open: Boolean) = BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
    val lid = remember { Animatable(0f) }; LaunchedEffect(open) { if (open && leaf.flap != null) lid.animateTo(1f, tween(if (nav.still) 1 else 520, 120, FastOutSlowInEasing)) }
    Image(remember(leaf, open) { (if (open) leaf.open ?: leaf.shut else leaf.shut).asImageBitmap() }, null, Modifier.fillMaxSize(), Alignment.TopCenter, ContentScale.Crop); val f = leaf.flap
    if (open && f != null && lid.value < 1f) { val k = maxOf(maxWidth, maxHeight); val dye = SHEETS[paper and 7]
        Box(Modifier.offset(k * f[0].toFloat() - (k - maxWidth) / 2, k * f[1].toFloat()).size(k * f[2].toFloat(), k * f[3].toFloat()).graphicsLayer { transformOrigin = TransformOrigin(.5f, 0f); rotationX = 118 * lid.value; cameraDistance = 9f; alpha = ((1 - lid.value) / .3f).coerceIn(0f, 1f) }.background(dye, GenericShape { s, _ -> val c = s.height * .28f; lineTo(s.width, 0f); lineTo(s.width, s.height - c); lineTo(s.width - c, s.height); lineTo(0f, s.height); close() })) }
}
/** One page. First what it is and why it was kept, and the question; then the thing itself, and how well it was remembered. */
@Composable private fun Page(nav: Nav, i: Item, leaf: Leaf?, end: (Int) -> Unit) {
    val thought = i.kind == "note"; val veil = remember(i.id) { Words.veil(i) }
    val l = look; val kind = Kinds.sort(i); val known = nav.looks.known[i.id]; val m = stateOf(i, nav.store.lib.untilOf(i)); val fresh = i.kind != "note" && i.opened == 0L && m.visits == 0; val tired = skips(i) >= 3; var turned by remember { mutableStateOf(thought && veil == null && i.note.isEmpty() && !tired) }; val plays = kind == "video" || kind == "audio"; val drawn = i.kind == "note" || kind in setOf("page", "text", "post") && known?.picture != true
    val days = remember(i.id) { val d = Schedule.ahead(i.id, i.at, i.log, System.currentTimeMillis()).toMutableList(); if (d[1] <= d[0]) d[1] = d[0] + 1; if (d[2] <= d[1]) d[2] = d[1] + 1; d }; val note = rememberDraft("${i.id} keep", i.note) { v -> nav.store.edit(i.id) { copy(note = v) } }
    val tall = screenHeight(); val art by animateDpAsState(if (thought) minOf(tall * .56f, (LocalConfiguration.current.screenWidthDp - 36).dp) else if (turned) (if (drawn) 0.dp else 200.dp) else if (tall < 660.dp) tall * .30f else minOf(tall * .46f, (LocalConfiguration.current.screenWidthDp - 36).dp), tween(if (nav.still) 1 else 360, easing = OUT), label = "art"); val turn = { if (!turned) { turned = true; nav.play("open"); nav.feel() } }; val openIt = { nav.open(i); turn() }
    Dyed(nav.paperOf(i)) { Column(Modifier.fillMaxSize().shadow(18.dp).background(l.paper)) {
        if (turned && plays) { val p = rememberPlayer(nav, i); Player(nav, i, p, low = true) } else Box(Modifier.fillMaxWidth().height(art).then(if (turned && i.kind != "note") Modifier.tap(openLabel(i), sink = 0.dp) { nav.open(i) } else Modifier)) { if (leaf != null) Thought(nav, leaf, nav.paperOf(i), turned && i.ask.isEmpty()) else Cover(nav, i, 412.dp, Modifier.fillMaxSize()); if (turned && i.kind != "note") Box(Modifier.align(Alignment.BottomEnd).padding(14.dp).size(48.dp).background(DYE.current, CutShape(12.dp)), Alignment.Center) { Sign("out", color = if (l.lamp) Color(0xFF0B1D21) else Color.White) } }
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 10.dp).heightIn(min = 50.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(nav.store.topic(i.topic)?.name ?: "No topic", Modifier.padding(top = if (turned && drawn) 6.dp else 0.dp), size = 15f, weight = 660, color = DYE.current, lines = 1); Small(nav.why(i), Modifier.weight(1f), lines = 1); Round("more", "More") { nav.scope.launch { nav.choose("This page", listOf(Option("Not now", 0, "clock", "It comes back another day."), Option("Keep it, but do not send it back", STILL, "still", "It stays in the library and never returns by itself."), Option("Let it go", DROP, "trash", "It moves to Recently deleted.", bad = true)))?.let(end) } } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 12.dp), Arrangement.spacedBy(14.dp)) { if (!turned) {
            if (!drawn) H(nameOf(i), size = 32f) // the drawn cover already says it
            T(if (tired) "You have sent this away three times. It is fine to let it rest or go." else if (fresh) (if (i.note.isNotEmpty()) "“${i.note.take(160)}”" else "You saved this and have not opened it yet.") else veil?.cue ?: i.ask.ifEmpty { "What do you still remember about it?" }, size = 18.5f)
        } else { if (thought) { if (i.ask.isNotEmpty()) { T(i.answer.ifEmpty { nameOf(i) }, size = 25f, weight = 600, height = 1.26f); if (i.answer.isNotEmpty()) T(nameOf(i)) } } else { if (i.ask.isNotEmpty()) T(i.ask, weight = 560) else H(nameOf(i), size = 24f); if (i.answer.isNotEmpty()) T(i.answer, size = 25f, weight = 600, height = 1.26f) }; if (i.gist.isNotEmpty()) T(i.gist.let { if (it.length > 230) it.take(230).substringBeforeLast(' ') + " …" else it }, color = l.ink2); if (i.kind == "note" && i.note.isNotEmpty()) T(i.note); if (drawn && i.kind != "note") Btn(openLabel(i), Modifier.fillMaxWidth()) { nav.open(i) }; Marks(nav, i) { w -> nav.open(i, w) }; if (i.kind != "note") Field(note.value, { note.value = it }, "Why you keep it", "What is worth keeping? One line is enough.", show = false) } }
        if (!turned) Column(Modifier.padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 22.dp), Arrangement.spacedBy(10.dp)) {
            if (tired) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Btn("Just keep it", Modifier.weight(1f)) { end(STILL) }; Btn("Let it go", Modifier.weight(1f)) { end(DROP) } }; Btn("Show me once more", Modifier.fillMaxWidth(), Kind.MAIN, onClick = turn) }
            else if (fresh) { Btn(openLabel(i), Modifier.fillMaxWidth(), Kind.MAIN) { if (plays) turn() else openIt() }; Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Btn("Not now", Modifier.weight(1f)) { end(Schedule.LATER) }; Btn("I know it already", Modifier.weight(1f), onClick = turn) } }
            else Btn(if (i.ask.isNotEmpty()) "Show the answer" else if (veil != null) "Unfold it" else "Show it", Modifier.fillMaxWidth(), Kind.MAIN, onClick = turn)
        } else Column { Quiet(if (fresh) "How well do you know it now?" else "How well did you remember it?", Modifier.padding(horizontal = 24.dp, vertical = 8.dp)); Row(Modifier.fillMaxWidth()) { listOf("Forgotten" to "gone", "Hazy" to "hazy", "Clear" to "clear").forEachIndexed { k, (n, s) -> val dark = if (l.lamp) Color(0xFF96CDCD) else Color(0xFF143438)
            Column(Modifier.weight(1f).height(98.dp).background(Brush.horizontalGradient(if (k == 1) listOf(dark.copy(alpha = .09f), dark.copy(alpha = .015f)) else listOf(dark.copy(alpha = .03f), dark.copy(alpha = .13f)))).tap("$n, back in ${span(days[k])}") { end(k + 1) }, Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Sign(s, 26.dp, DYE.current); T(n, size = 19f, weight = 660, height = 1.2f); Small(span(days[k])) } } } }
    } }
}
