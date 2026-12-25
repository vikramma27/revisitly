package com.revisitly.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.revisitly.app.core.*
import com.revisitly.app.world.Root
import com.revisitly.app.world.Seat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Above the ridges: the sky was pulled down, the camera stands higher, and every bird sits on the ridge of its return, the earliest on the left. The same as web/app/above.js. */
@Composable fun Above(nav: Nav, up: () -> Float) {
    val here = nav.route.name == "above" && nav.visiting == null; val room = ROOM.current; val lib = nav.store.lib; val n = remember(lib) { lib.shown.count { !it.still } }; val paper = look; val sky = nav.app.above(look); var of by remember { mutableStateOf<String?>(null) }; var spot by remember { mutableStateOf<Seat?>(null) }
    val grew by produceState(emptyList<Grown>(), lib) { value = withContext(Dispatchers.Default) { lib.grown() } }; var run by remember { mutableIntStateOf(0) }; var busy by remember { mutableStateOf(false) }; var word by remember { mutableStateOf<Pair<String, String>?>(null) }
    // The land as it was at the beginning, and then every fold in the order in which it was learned, while one day passes.
    LaunchedEffect(run, here) { if (!here) { run = 0; word = null }; if (run == 0 || !here) return@LaunchedEffect; val l = grew; val long = (l.size * 170L).coerceIn(2600, 5600); val from = System.nanoTime(); var last = -1; var note = 0L; busy = true; of = null; nav.world.point(null)
        try { launch { nav.world.wholeDay(); nav.dayRuns() }; while (true) { val now = (System.nanoTime() - from) / 1_000_000; val t = minOf(1.0, now.toDouble() / long); val f = t * (l.size + 3); val k = minOf(l.size, f.toInt()); nav.world.roots = l.take(minOf(l.size, ceil(f).toInt())).mapIndexed { q, x -> Root(x.paper, x.deep * minOf(1.0, (f - q) / 3)) }
            if (k != last) { last = k; val day = Instant.ofEpochMilli(l[maxOf(0, k - 1)].at).atZone(ZoneId.systemDefault()); word = MONTH.format(day) to (if (k > 0) "${day.year}: ${count(k, "fold")} coloured." else "Everything was still bare."); if (k > 0 && now - note > 150) { note = now; nav.play("bud" + (0..3).random()) } }
            if (t >= 1) break; delay(50) }; word = "Your land" to "${count(l.size, "fold")}, coloured by what you still know."; nav.play("end") } finally { busy = false; nav.world.roots = l.map { Root(it.paper, it.deep) } } }
    fun show(id: String?) { if (!busy) word = null; if (id == of) return; of = id; nav.world.point(id); if (id != null) { nav.play("tap"); nav.feel() } }
    LaunchedEffect(here) { if (!here) of = null }
    // The flag follows its bird until the bird has come to rest, then nothing is asked any more.
    LaunchedEffect(of, room) { val id = of; if (id == null) { spot = null; return@LaunchedEffect }; val until = System.nanoTime() + 1_800_000_000; while (System.nanoTime() < until) withFrameNanos { spot = nav.world.where(id) } }
    var roof by remember { mutableFloatStateOf(0f) }; val far = with(LocalDensity.current) { 150.dp.toPx() }; BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = up() }.veiled(nav.app, maxOf(roof * 1.15f, far)).then(if (!here) Modifier else Modifier.pointerInput(Unit) { val reach = 54.dp.toPx().toDouble(); awaitEachGesture {
        val d = awaitFirstDown(); val first = nav.world.pick(d.position.x.toDouble(), d.position.y.toDouble(), reach); val again = first != null && first == of; var far = false; show(first)
        while (true) { val p = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if (!p.pressed) { if (again && !far && first != null) nav.go("item", first); break }; if ((p.position - d.position).getDistance() > viewConfiguration.touchSlop) far = true; if (far) nav.world.pick(p.position.x.toDouble(), p.position.y.toDouble(), reach)?.let { show(it) }; p.consume() } } }).semantics { paneTitle = "On their way" }) {
        if (!busy) Ridges(nav, with(LocalDensity.current) { (maxHeight - if (room.low) 40.dp else 130.dp).toPx() }, places = LEFT, roof = roof)
        val says = if (n == 0) "Nobody is on the way yet." else "${count(n, "thing")}. Touch a bird."; val head: @Composable () -> Unit = { CompositionLocalProvider(LocalLook provides sky) { H(word?.first ?: "On their way", size = big(44f)); Lead(word?.second ?: says) } }; val back: @Composable () -> Unit = { Round("back", "Back down", paper = true) { nav.back("today") } }
        val m = Modifier.padding(start = room.left).statusBarsPadding(); if (room.low) Row(m.padding(start = 14.dp, top = 8.dp), Arrangement.spacedBy(14.dp)) { back(); Column { head() } } else Column(m.padding(top = if (room.wide) 34.dp else 14.dp)) { Box(Modifier.padding(start = 14.dp, bottom = 8.dp)) { back() }; val air = with(LocalDensity.current) { 6.dp.toPx() }; Column(Modifier.padding(horizontal = 24.dp).onGloballyPositioned { if (!room.wide) { roof = it.boundsInRoot().bottom; if (here && word == null) nav.roof = (roof + air).roundToInt() } }, Arrangement.spacedBy(8.dp)) { head() } }
        if (grew.size > 2) Corner("Watch it grow", "Watch how your land grew", Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = if (room.low) 8.dp else if (room.wide) 34.dp else 14.dp, end = 14.dp)) { run++ }
        val i = of?.let { nav.store.item(it) }; val at = spot; if (i != null && at != null && at.id == i.id && here) CompositionLocalProvider(LocalLook provides paper) { Flag(nav, i, at, with(LocalDensity.current) { room.left.toPx() }) }
    }
}
private val LEFT = List(5) { .02f }; private val MONTH = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)
/** The name of the bird under the finger, on a flag beside it. A thing that is back today does not give its answer away. */
@Composable private fun Flag(nav: Nav, i: Item, at: Seat, left: Float) {
    val l = look; val sheet = SHEETS[nav.paperOf(i) and 7]; val days = nav.daysTo(i); val top = WindowInsets.statusBars.getTop(LocalDensity.current); fun place(w: Float, wide: Float, u: Float) = (at.x.toFloat() - w * .3f).coerceIn(left + 10 * u, maxOf(left + 10 * u, wide - w - 10 * u))
    val wide = nav.world.w.toFloat()
    Layout({ Column(Modifier.drawBehind { val x = place(size.width, wide, density); drawRect(sheet, Offset((at.x.toFloat() - x).coerceIn(8 * density, size.width - 10 * density), size.height), Size(2.dp.toPx(), 14.dp.toPx())) }.shadow(8.dp).background(l.paper).drawBehind { val w = size.width; val h = size.height; drawPath(Path().apply { moveTo(w * .64f, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(w * .6f, h); close() }, lerp(l.paper, sheet, .13f)); drawRect(sheet, Offset.Zero, Size(w, 4.dp.toPx())) }.tap("Open it", sink = 0.dp) { nav.go("item", i.id) }.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 10.dp), Arrangement.spacedBy(1.dp)) {
        Covered(if (days <= 0) foreOf(i) else nameOf(i), sheet, weight = 620, lines = 3, height = 1.22f, own = true); Small(if (days <= 0) "back today" else "returns " + inDays(days, System.currentTimeMillis() + days * Schedule.DAY)) } }) { ms, c ->
        val p = ms.first().measure(Constraints(maxWidth = minOf(300.dp.roundToPx(), (c.maxWidth - left).toInt() - 20.dp.roundToPx()).coerceAtLeast(0))); layout(c.maxWidth, c.maxHeight) { p.place(place(p.width.toFloat(), wide, density).roundToInt(), maxOf(top + 8 * density, (at.y - at.size).toFloat() - p.height - 14 * density).roundToInt()) } }
}
