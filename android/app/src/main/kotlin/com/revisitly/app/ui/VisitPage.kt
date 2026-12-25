package com.revisitly.app.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.revisitly.app.core.*
import com.revisitly.app.world.Card
import com.revisitly.app.world.How
import com.revisitly.app.world.Seat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

private const val STILL = -1; private const val DROP = -2
fun Rect.card() = Card(left.toDouble(), top.toDouble(), width.toDouble(), height.toDouble())
/** The sounds and the ticks of folding, crease by crease. */
fun Desk.creasing(k: Int) { if (k in 0..4) { play("crease"); feel(HapticFeedbackConstants.CLOCK_TICK) } else if (k == 6) play("wings") }

/** One page after the other comes back, asks what is left of it, is folded and flies as far as it is remembered. */
@Composable fun Visit(nav: Nav, v: Visiting) {
    val queue = remember { v.ids.filter { nav.store.item(it) != null } }; var at by remember { mutableIntStateOf(0) }; var rect by remember { mutableStateOf<Rect?>(null) }; var shown by remember { mutableStateOf(false) }; var said by remember { mutableStateOf("") }; var over by remember { mutableStateOf(false) }; val results = remember { IntArray(4) }; var got by remember { mutableStateOf(CompletableDeferred<Int>()) }
    val here = remember { Animatable(0f) }; val scope = rememberCoroutineScope(); val u = LocalDensity.current.density; val sky = nav.app.above(look); val leave = { if (!over || at < queue.size) queue.getOrNull(at)?.let { nav.world.release(it) }; nav.world.perch(emptyList()); nav.visiting = null }; BackHandler(nav.reading == null && nav.sheets.isEmpty()) { leave() }
    LaunchedEffect(Unit) { nav.world.focus(null); nav.world.go("visit"); launch { here.animateTo(1f, tween(if (nav.still) 1 else 220)) }; if (queue.isEmpty()) { nav.visiting = null; return@LaunchedEffect }
        while (at < queue.size) { val id = queue[at]; got = CompletableDeferred(); shown = false; snapshotFlow { rect }.first { it != null }; val r = rect!!; delay(30)
            nav.world.unfold(id, r.card()) { k -> if (k == 0) nav.play("open") }; shown = true; val g = got.await(); val now = System.currentTimeMillis(); val was = nav.store.item(id); var ridge = 1
            when (g) { STILL -> { nav.store.edit(id) { copy(still = true) }; said = "Kept, and quiet from now on" }; DROP -> { nav.store.edit(id) { copy(del = now) }; said = "Let go" }; else -> { if (!v.extra || g != Schedule.LATER) nav.store.answer(id, g, now); results[g.coerceIn(0, 3)]++; val i = nav.store.item(id); if (i != null) { val n = maxOf(1, nav.daysTo(i)); ridge = maxOf(0, ridgeOf(n.toDouble())); said = "Back " + inDays(n, now + n * Schedule.DAY) } } }
            nav.play(when (g) { Schedule.GONE -> "gone"; Schedule.HAZY -> "hazy"; Schedule.CLEAR -> "clear"; else -> "tap" }); nav.feel(HapticFeedbackConstants.CONFIRM); val from = rect ?: r; shown = false; rect = null; nav.world.group(id, ridge); at++
            val fly = scope.launch { nav.world.fold(from.card(), id, when (g) { Schedule.GONE -> How.DROP; Schedule.HAZY -> How.WAVER; Schedule.CLEAR -> How.SOAR; else -> How.OFF }) { nav.creasing(it) } }; withTimeoutOrNull(if (at < queue.size) 1750 else 2300) { fly.join() }; if (nav.still) delay(900); if (was == null) continue }
        said = ""; over = true; nav.world.perch(emptyList()); nav.play("end"); nav.world.go("today", speed = 1.4) }
    // The ones that wait sit on the page that is open. When it folds away they fly up, and come down on the next one.
    LaunchedEffect(rect, at, shown) { val r = rect; if (over || r == null) return@LaunchedEffect; nav.world.perch(if (!shown) emptyList() else queue.drop(at + 1).take(4).mapIndexed { k, id -> Seat(id, (r.right - (40 + k * 54) * u).toDouble(), (r.top + 2 * u).toDouble(), (54 * u).toDouble()) }) }
    Column(Modifier.fillMaxSize().graphicsLayer { alpha = here.value }.statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().height(54.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { val left = queue.size - at; T(if (over || left <= 0) "" else if (left == 1) "The last one" else "$left to go", weight = 640, color = sky.ink); Round("close", "Stop here", color = sky.ink) { leave() } }
        Box(Modifier.weight(1f).widthIn(max = 540.dp).fillMaxWidth().padding(top = 40.dp)) {
            val id = queue.getOrNull(at); val i = id?.let { nav.store.item(it) ?: nav.store.lib.items[it] }; if (!over && i != null) key(at) { Box(Modifier.fillMaxSize().onGloballyPositioned { if (!got.isCompleted) rect = it.boundsInRoot() }) { if (shown) Page(nav, i) { g -> if (!got.isCompleted) got.complete(g) } } }
            if (said.isNotEmpty() && !shown) Flown(nav, said, sky)
            if (over) Finish(nav, results, sky) { leave() }
        }
    }
}
@Composable private fun BoxScope.Flown(nav: Desk, text: String, sky: Look) { val a = remember(text) { Animatable(0f) }; LaunchedEffect(text) { delay(if (nav.still) 0 else 800); a.animateTo(1f, tween(320)); delay(900); a.animateTo(0f, tween(300)) }; H2(text, Modifier.align(Alignment.TopCenter).padding(top = 90.dp).graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 14.dp.toPx() }.semantics { liveRegion = LiveRegionMode.Polite }, sky.ink) }
@Composable private fun H2(t: String, m: Modifier, c: Color, size: Float = 34f) = T(t, m, size, 620, c, cut = true, align = TextAlign.Center)
@Composable private fun Finish(nav: Desk, r: IntArray, sky: Look, done: () -> Unit) = Column(Modifier.fillMaxWidth().padding(top = 40.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) { H2("All on their way.", Modifier.semantics { heading() }, sky.ink, 46f); val l = listOfNotNull(if (r[1] > 0) count(r[1], "comes", "come") + " back tomorrow" else null, if (r[2] > 0) count(r[2], "comes", "come") + " back in a few days" else null, if (r[3] > 0) count(r[3], "may", "may") + " stay away longer" else null)
    if (l.isNotEmpty()) T(l.joinToString(", ").replaceFirstChar { it.uppercase() } + ".", Modifier.widthIn(max = 320.dp), 18f, 460, sky.ink, align = TextAlign.Center); Spacer(Modifier.height(4.dp)); Btn("Back to today", kind = Kind.SOFT, onClick = done) }

/** One page. First what it is and why it was kept, and the question; then the thing itself, and how well it was remembered. */
@Composable private fun Page(nav: Nav, i: Item, end: (Int) -> Unit) {
    val l = look; val kind = Kinds.sort(i); val known = nav.looks.known[i.id]; val m = stateOf(i, nav.store.lib.untilOf(i)); val fresh = i.kind != "note" && i.opened == 0L && m.visits == 0; val tired = skips(i) >= 3; var turned by remember { mutableStateOf(false) }; val plays = kind == "video" || kind == "audio"; val drawn = i.kind == "note" || kind in setOf("page", "text", "post") && known?.picture != true
    val days = remember(i.id) { val d = Schedule.ahead(i.id, i.at, i.log, System.currentTimeMillis()).toMutableList(); if (d[1] <= d[0]) d[1] = d[0] + 1; if (d[2] <= d[1]) d[2] = d[1] + 1; d }; val note = rememberDraft("${i.id} keep", i.note) { v -> nav.store.edit(i.id) { copy(note = v) } }
    val art by animateDpAsState(if (!turned) screenHeight() * .40f else 200.dp, tween(if (nav.still) 1 else 360, easing = OUT), label = "art"); val turn = { if (!turned) { turned = true; nav.play("open"); nav.feel() } }; val openIt = { nav.open(i); turn() }
    Dyed(nav.paperOf(i)) { Column(Modifier.fillMaxSize().shadow(18.dp).background(l.paper)) {
        if (turned && plays) { val p = rememberPlayer(nav, i); Player(nav, i, p, low = true) } else Box(Modifier.fillMaxWidth().height(art).then(if (turned && i.kind != "note") Modifier.tap(openLabel(i), sink = 0.dp) { nav.open(i) } else Modifier)) { Cover(nav, i, 412.dp, Modifier.fillMaxSize()); if (turned && i.kind != "note") Box(Modifier.align(Alignment.BottomEnd).padding(14.dp).size(48.dp).background(DYE.current, CutShape(12.dp)), Alignment.Center) { Sign("out", color = if (l.lamp) Color(0xFF0B1D21) else Color.White) } }
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 10.dp).heightIn(min = 50.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(nav.store.topic(i.topic)?.name ?: "No topic", size = 15f, weight = 660, color = DYE.current, lines = 1); Small(nav.why(i), Modifier.weight(1f), lines = 1); Round("more", "More") { nav.scope.launch { nav.choose("This page", listOf(Option("Not now", 0, "clock", "It comes back another day."), Option("Keep it, but do not send it back", STILL, "still", "It stays in the library and never returns by itself."), Option("Let it go", DROP, "trash", "It moves to Recently deleted.", bad = true)))?.let(end) } } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 12.dp), Arrangement.spacedBy(14.dp)) { if (!turned) {
            if (!drawn) H(nameOf(i), size = 32f); if (i.note.isNotEmpty() && i.kind != "note" && !fresh) T(i.note.let { if (it.length > 180) it.take(180).substringBeforeLast(' ') + " …" else it }, color = l.ink2)
            T(if (tired) "You have sent this away three times. It is fine to let it rest or go." else if (fresh) (if (i.note.isNotEmpty()) "“${i.note.take(160)}”" else "You saved this and have not opened it yet.") else i.ask.ifEmpty { "What do you still remember about it?" }, size = 18.5f)
        } else { if (i.ask.isNotEmpty()) T(i.ask, weight = 560) else if (!(drawn && i.kind == "note")) H(nameOf(i), size = 24f); if (i.answer.isNotEmpty()) T(i.answer, size = 25f, weight = 600, height = 1.26f); if (i.gist.isNotEmpty()) T(i.gist.let { if (it.length > 230) it.take(230).substringBeforeLast(' ') + " …" else it }, color = l.ink2); if (i.kind == "note") { if (i.note.isNotEmpty()) T(i.note) } else Field(note.value, { note.value = it }, "Why you keep it", "What is worth keeping? One line is enough.", show = false); Marks(nav, i) { w -> nav.open(i, w) } } }
        if (!turned) Column(Modifier.padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 22.dp), Arrangement.spacedBy(10.dp)) {
            if (tired) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Btn("Just keep it", Modifier.weight(1f)) { end(STILL) }; Btn("Let it go", Modifier.weight(1f)) { end(DROP) } }; Btn("Show me once more", Modifier.fillMaxWidth(), Kind.MAIN, onClick = turn) }
            else if (fresh) { Btn(openLabel(i), Modifier.fillMaxWidth(), Kind.MAIN) { if (plays) turn() else openIt() }; Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Btn("Not now", Modifier.weight(1f)) { end(Schedule.LATER) }; Btn("I know it already", Modifier.weight(1f), onClick = turn) } }
            else Btn(if (i.ask.isNotEmpty()) "Show the answer" else "Show it", Modifier.fillMaxWidth(), Kind.MAIN, onClick = turn)
        } else Column { Quiet(if (fresh) "How well do you know it now?" else "How well did you remember it?", Modifier.padding(horizontal = 24.dp, vertical = 8.dp)); Row(Modifier.fillMaxWidth()) { listOf("Gone" to "gone", "Hazy" to "hazy", "Clear" to "clear").forEachIndexed { k, (n, s) -> val dark = if (l.lamp) Color(0xFF96CDCD) else Color(0xFF143438)
            Column(Modifier.weight(1f).height(98.dp).background(Brush.horizontalGradient(if (k == 1) listOf(dark.copy(alpha = .09f), dark.copy(alpha = .015f)) else listOf(dark.copy(alpha = .03f), dark.copy(alpha = .13f)))).tap("$n, back in ${span(days[k])}") { end(k + 1) }, Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Sign(s, 26.dp, DYE.current); T(n, size = 19f, weight = 660, height = 1.2f); Small(span(days[k])) } } } }
    } }
}
