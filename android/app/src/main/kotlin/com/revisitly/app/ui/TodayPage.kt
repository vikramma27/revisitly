package com.revisitly.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.*
import com.revisitly.app.core.*
import com.revisitly.app.data.Store
import com.revisitly.app.world.At
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val NUM = listOf("Nothing", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Eleven", "Twelve")
val RIDGE = listOf("tomorrow", "this week", "this month", "this season", "later")
fun nameOf(i: Item) = i.title.ifBlank { i.note.take(90).ifBlank { Words.site(i.url).ifBlank { i.file } } }
/** The same for a thing that is due: its question, or its words with one of them folded away. Nothing may tell the answer before the page is open. */
fun foreOf(i: Item) = Words.fore(i).ifBlank { nameOf(i) }
fun Desk.paperOf(i: Item) = store.lib.topics[i.topic]?.paper ?: 7
fun Desk.daysTo(i: Item): Int = (Schedule.dayOf(stateOf(i, store.lib.untilOf(i)).due, Store.zone) - Schedule.dayOf(System.currentTimeMillis(), Store.zone)).toInt()
fun Desk.why(i: Item): String { val m = stateOf(i, store.lib.untilOf(i)); return if (i.returnAt > 0 && m.visits == 0 && (i.t["returnAt"] ?: 0) > 0) (if (i.opened > 0 || i.kind == "note") "you asked for it today" else "not opened yet") else if (m.visits == 0) (if (i.kind != "note" && i.opened == 0L) "not opened yet" else "saved " + ago(i.at)) else "last seen " + ago(m.last) }
fun Desk.state(i: Item): String { val n = daysTo(i); return (if (i.kind != "note" && i.opened == 0L) "not opened yet · " else "") + if (i.still) "kept, does not return" else if (n <= 0) "back today" else "returns " + inDays(n, System.currentTimeMillis() + n * Schedule.DAY) }
/** How long it takes to look at it again: what was seen before needs a moment, what is new its whole length. */
private fun minsOf(i: Item) = if (i.kind == "note" || i.opened > 0 || stateOf(i).visits > 0) 1 else if (i.mins > 0) i.mins else 3
private fun fits(l: List<Item>, minutes: Int): List<Item> { val ids = fitting(l.map { it.copy(mins = minsOf(it)) }, minutes).map { it.id }.toSet(); return l.filter { it.id in ids } }
/** One thing in a list: a pleat of paper with its cover. [due]: it has come back and is still to be asked about. */
@Composable fun ThingRow(desk: Desk, i: Item, k: Int, text: String, alone: Boolean = false, due: Boolean = false, go: () -> Unit) = Line(if (due) foreOf(i) else nameOf(i), listOfNotNull(if (alone) null else desk.store.topic(i.topic)?.name, text).joinToString(" · "), k, Modifier.opening(desk, k), lead = { Cover(desk, i, 68.dp, Modifier.shadow(3.dp).size(68.dp), bare = true) }, own = true, flap = SHEETS[desk.paperOf(i) and 7], onClick = go)

private val PLACE = listOf(.70f, .10f, .60f, .12f, .56f)
private val FLAG = GenericShape { s, _ -> val c = s.width * .06f; moveTo(0f, 0f); lineTo(s.width, 0f); lineTo(s.width - c, s.height / 2); lineTo(s.width, s.height); lineTo(0f, s.height); close() }
/** What stands on the ridges: how many are on their way, and until when. It lies over the whole window, or when [page] is set over the sky of the page; beside a page its signs keep to the free side. [floor]: where the birds on the paper begin, in px. [only]: the ridges whose signs are up already (null: all). [places]: where across the free width each sign stands. [roof]: the end of the words above, in px; no sign lies under them. */
@Composable fun Ridges(nav: Nav, floor: Float, only: Set<Int>? = null, page: Boolean = false, places: List<Float>? = null, roof: Float = 0f) {
    val lib = nav.store.lib; val groups = remember(lib) { List(5) { ArrayList<Item>() }.also { g -> for (i in lib.shown) { if (i.still) continue; val r = ridgeOf(nav.daysTo(i).toDouble()); if (r >= 0) g[r] += i } } }; /* seen from above, what is back today sits on the nearest ridge too */ val back = remember(lib, places != null) { if (places == null) emptyList() else lib.shown.filter { !it.still && ridgeOf(nav.daysTo(it).toDouble()) < 0 } }; val there = groups.indices.filter { groups[it].isNotEmpty() || it == 0 && back.isNotEmpty() }.let { if (places == null && page && screenHeight() < 700.dp) it.take(2) else it }; if (there.isEmpty()) return
    val room = ROOM.current; val u = LocalDensity.current.density; val sides = WindowInsets.displayCutout.union(WindowInsets.navigationBars); val left = if (page || places != null && room.wide) room.left.value * u else if (room.free) (room.left + room.column).value * u else sides.getLeft(LocalDensity.current, LayoutDirection.Ltr).toFloat(); val margin = sides.getRight(LocalDensity.current, LayoutDirection.Ltr); val top = WindowInsets.statusBars.getTop(LocalDensity.current)
    val right = { if (page) left + room.column.value * u else nav.world.w.toFloat() - margin }; var spots by remember { mutableStateOf<List<At?>>(emptyList()) }
    // The labels follow the camera while it glides, then nothing is asked any more.
    LaunchedEffect(there, floor, nav.clear, room) { val until = System.nanoTime() + 2_600_000_000; while (System.nanoTime() < until) withFrameNanos { spots = there.map { nav.world.sign(it, (left + (places ?: PLACE)[it] * (right() - left)) / nav.world.w) } } }
    Layout({ there.forEach { k -> val n = groups[k].size; val here = if (k == 0) back.size else 0; val says = if (here > 0) "$here today" + (if (n > 0) ", $n tomorrow" else "") else "$n ${RIDGE[k]}"; val l = look; val up by animateFloatAsState(if (only == null || k in only) 1f else 0f, tween(260), label = "sign")
        T(says, Modifier.graphicsLayer { alpha = up }.tap(enabled = only == null, label = if (here > 0) "Back: $says" else "$n on their way: ${RIDGE[k]}") { nav.sheet((if (here > 0) "today" else RIDGE[k]).replaceFirstChar { it.uppercase() }) { close -> Column(Modifier.wide()) { (if (here > 0) back + groups[k] else groups[k]).sortedBy { stateOf(it, lib.untilOf(it)).due }.take(60).forEachIndexed { q, i -> val d = nav.daysTo(i); ThingRow(nav, i, q, if (d <= 0) "back today" else "returns " + inDays(d, System.currentTimeMillis() + d * Schedule.DAY)) { close(); nav.go("item", i.id) } } } } }.padding(vertical = 8.dp).clip(FLAG).background(l.paper).padding(start = 9.dp, end = 15.dp, top = 5.dp, bottom = 6.dp), 14f, 600, lines = 1, height = 1.15f) } }) { ms, c ->
        val ps = ms.map { it.measure(Constraints()) }; layout(c.maxWidth, c.maxHeight) { val set = ArrayList<IntArray>()
            ps.forEachIndexed { k, p -> val s = spots.getOrNull(k) ?: return@forEachIndexed; val x = s.x.roundToInt().coerceIn((left + 8 * u).toInt(), maxOf((left + 8 * u).toInt(), (right() - p.width - 8 * u).toInt())); var y = minOf(s.y.toFloat() + 7 * u, floor - 40 * u).roundToInt(); for (o in set) if (x < o[0] + o[2] + 6 * u && x + p.width + 6 * u > o[0] && y > o[1] - 33 * u) y = (o[1] - 33 * u).roundToInt(); /* between the date and the birds there may be room for some only */ if (!page) y = maxOf(y, (maxOf(top.toFloat(), roof) + (ps.size - 1 - k) * 33 * u).roundToInt()) else if (y < roof) return@forEachIndexed; set += intArrayOf(x, y, p.width); p.place(x - if (page) left.roundToInt() else 0, y) } } }
}

/** What somebody wrote about a thing, or the thought itself. */
private fun ownWords(i: Item) = (if (i.kind == "note") i.title + (if (i.note.isNotBlank() && !i.note.startsWith(i.title.take(20))) "\n" + i.note else "") else i.note).trim()
/** On a quiet day somebody comes who was not called: something the person once wrote, without a question and without an answer to give. The same one the whole day. */
private fun Desk.guest(all: List<Item>): Item? { val now = System.currentTimeMillis(); val day = LocalDate.now().toString(); return all.filter { now - it.at > 14 * Schedule.DAY && ownWords(it).length > 11 && (it.still || daysTo(it) > 1) }.minByOrNull { Schedule.hash(day + it.id) } }
private fun wrote(i: Item): String { if ((System.currentTimeMillis() - i.at) / Schedule.DAY < 45) return "You wrote this ${ago(i.at)}."; val d = Instant.ofEpochMilli(i.at).atZone(ZoneId.systemDefault()); return "You wrote this in " + d.format(DateTimeFormatter.ofPattern(if (d.year != LocalDate.now().year) "MMMM yyyy" else "MMMM", Locale.ENGLISH)) + "." }
@Composable private fun Guest(nav: Nav, i: Item) { val paper = nav.paperOf(i); val l = look; val sheet = SHEETS[paper and 7]; val words = ownWords(i); fun tone(k: Float) = lerp(l.paper, sheet, k)
    Dyed(paper) { Column(Modifier.fillMaxWidth().padding(bottom = 22.dp).tap("Open it", sink = 1.dp) { nav.go("item", i.id) }.drawBehind { val w = size.width; val h = size.height; val a = w * .64f; val b = w * .59f; drawPath(Path().apply { lineTo(a, 0f); lineTo(b, h); lineTo(0f, h); close() }, Brush.horizontalGradient(listOf(tone(.20f), tone(.09f)), 0f, a)); drawPath(Path().apply { moveTo(a, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(b, h); close() }, Brush.horizontalGradient(listOf(tone(.24f), tone(.14f)), b, w)) }.padding(24.dp, 20.dp, 24.dp, 22.dp), Arrangement.spacedBy(10.dp)) {
        T("Look who dropped by", size = 15f, weight = 640, color = DYE.current, height = 1.35f); T(if (words.length > 190) words.take(190).substringBeforeLast(' ') + " …" else words, size = 25f, weight = 640, height = 1.2f, own = true); Small((if (i.kind == "note") "" else nameOf(i) + ". ") + wrote(i)) } } }
/** The date on one line. Where the long words have no room it says them shorter. */
@Composable private fun Date(m: Modifier) = BoxWithConstraints(m) { val ruler = rememberTextMeasurer(); val style = type(18f, 620, height = 1.25f); val ways = todayWords(); val most = constraints.maxWidth; val says = remember(ways, most, style) { ways.firstOrNull { ruler.measure(it, style, softWrap = false).size.width <= most } ?: ways.last() }; T(says, if (says == ways[0]) Modifier else Modifier.semantics { contentDescription = ways[0] }, 18f, 620, height = 1.25f) }
/** A corner of paper in the sky that leads somewhere. */
@Composable fun Corner(text: String, says: String, m: Modifier, go: () -> Unit) = Row(m.tap(says, onClick = go).shadow(4.dp, CutShape(9.dp)).background(look.paper, CutShape(9.dp)).heightIn(min = 48.dp).padding(start = 12.dp, end = 15.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Sign("peak", 21.dp); T(text, size = 16f, weight = 600, lines = 1) }

@Composable fun TodayPage(nav: Nav) {
    var more by remember(LocalDate.now()) { mutableIntStateOf(0) }; var time by remember(LocalDate.now()) { mutableIntStateOf(0) }; val lib = nav.store.lib; val limit = nav.store.prefs.limit
    val due = remember(lib, limit, more, nav.app.minute) { lib.today(System.currentTimeMillis(), Store.zone, if (limit > 0) limit + more else 0) }; val items = due.items; val all = lib.shown; val next = remember(lib, nav.app.minute) { lib.coming(System.currentTimeMillis(), Store.zone, 400) }; val first = next.indexOfFirst { it.isNotEmpty() }
    val whole = items.sumOf { minsOf(it) }; val list = if (time > 0) fits(items, time) else items; val now = System.currentTimeMillis(); val n = list.size; val rest = items.size - n
    val says = if (all.isEmpty()) "Save something. It will come back." else if (n > 0) (if (time > 0) (if (n == 1) "thing fits." else "things fit.") else if (n == 1) "thing came back." else "things came back.") else if (due.done > 0) "All seen for today." else if (first < 0) "Nobody is due." else "All quiet today."
    val below = if (all.isEmpty()) "A video, a PDF, a photo, a thought: it folds into a bird, flies off, and returns just before you would forget it." else if (n > 0) "" else if (first < 0) "Everything here is kept, nothing is set to return." else "The next ${if (next[first].size == 1) "one returns" else "${next[first].size} return"} ${inDays(first + 1, now + (first + 1) * Schedule.DAY)}."
    val friend = remember(lib, n == 0, nav.app.minute) { if (n > 0) null else nav.guest(all) }; var came by remember { mutableStateOf("") }; LaunchedEffect(friend?.id) { nav.friend = friend?.id; if (friend != null) nav.birds(); came = friend?.id.orEmpty() }
    val times = listOf(5, 15).filter { it < whole && fits(items, it).size < items.size }; val u = LocalDensity.current; val room = ROOM.current; val high = screenHeight(); val across = room.column.value; val tall = if (n > 0) (if (room.low) 118.dp else (high * .29f).coerceIn(172.dp, 262.dp)) else 92.dp
    Dyed(list.firstOrNull()?.let { nav.paperOf(it) } ?: 0) {
        PaperPage(nav, if (room.low) 118.dp else maxOf(if (high < 640.dp) 206.dp else 230.dp, high * .36f), Edge(tall, 5 + LocalDate.now().dayOfMonth % 7, if (n > 0) "$n" else ""), { Date(Modifier.padding(end = if (all.isEmpty()) 0.dp else 64.dp + with(u) { 72.sp.toDp() })) }, perch = if (n > 0) list.map { it.id } else listOfNotNull(friend?.id?.takeIf { it == came }), pull = if (all.isEmpty()) null else ({ nav.go("above") }),
            beside = if (n > 0) ({ end -> Column(Modifier.align(Alignment.BottomStart).offset(x = minOf(end + 18.dp, (across - 150).dp)).padding(bottom = tall * .06f, end = 12.dp), Arrangement.spacedBy(8.dp)) { H(says, Modifier.widthIn(max = if (room.low) 320.dp else 180.dp).semantics { contentDescription = "${NUM.getOrNull(n) ?: n} $says" }, if (room.low) 26f else (across * .08f).coerceIn(29f, 38f)); T(if (time > 0) (if (rest > 0) "The other ${if (rest == 1) "one waits" else "$rest wait"}." else "All of them.") else "About ${count(whole, "minute")}.", size = 16f, weight = 540, color = look.ink2) } }) else null,
            over = { h, words -> if (!room.free) Ridges(nav, with(u) { (h - if (list.isEmpty()) 0.dp else 62.dp).toPx() }, page = true, roof = with(u) { (words + 2.dp).toPx() }) }, corner = if (all.isEmpty()) null else ({ Corner("Climb up", "See when everything returns", Modifier) { nav.play("wings"); nav.go("above") } })) {
            if (n > 0) {
                piece("do", 10.dp) { Btn(if (n == 1) "Unfold it" else "Unfold the first", Modifier.fillMaxWidth(), Kind.MAIN) { nav.visit(list.map { it.id }) }; if (times.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { (times + 0).forEach { t -> Chip(if (t > 0) "$t minutes" else "All of them", time == t) { time = t; nav.play("crease") } } } }
                items(list.size, { list[it].id }) { k -> ThingRow(nav, list[k], k, nav.why(list[k]), due = true) { nav.go("item", list[k].id) } }
                if (due.waiting > 0) piece("wait", 20.dp) { Quiet("${count(due.waiting, "more is", "more are")} waiting and will come over the next days."); Link("Let them in now") { more += minOf(due.waiting, 5) } }
            } else {
                piece("quiet") { if (all.isEmpty()) H(says.replace(". ", ".\n"), size = big(38f)) else H(says, size = big(42f)); if (below.isNotEmpty()) T(below, Modifier.widthIn(max = 340.dp), 18f, 460, look.ink2) }; if (friend != null) item("guest") { Guest(nav, friend) }
                piece("more") { Btn(if (all.isEmpty()) "Save the first thing" else "Save something new", Modifier.fillMaxWidth(), Kind.MAIN, "plus") { nav.save() }; if (all.isEmpty()) Quiet("You can also share to Revisitly from any other app.") }
                if (first >= 0) { val soon = ArrayList<Pair<Int, Item>>(); for (k in next.indices) for (i in next[k]) if (soon.size < 5) soon += k + 1 to i; piece("soon", 10.dp, 10.dp) { Section("On their way") }; items(soon.size, { "s" + soon[it].second.id }) { k -> val (d, i) = soon[k]; ThingRow(nav, i, k, "returns " + inDays(d, now + d * Schedule.DAY)) { nav.go("item", i.id) } } }
            }
        }
    }
}
