package com.revisitly.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.revisitly.app.core.*
import com.revisitly.app.data.Store
import com.revisitly.app.world.At
import java.time.LocalDate
import kotlin.math.roundToInt

private val NUM = listOf("Nothing", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Eleven", "Twelve")
val RIDGE = listOf("tomorrow", "this week", "this month", "this season", "later")
fun nameOf(i: Item) = i.title.ifBlank { i.note.take(90).ifBlank { Words.site(i.url).ifBlank { i.file } } }
fun Desk.paperOf(i: Item) = store.lib.topics[i.topic]?.paper ?: 7
fun Desk.daysTo(i: Item): Int = (Schedule.dayOf(stateOf(i, store.lib.untilOf(i)).due, Store.zone) - Schedule.dayOf(System.currentTimeMillis(), Store.zone)).toInt()
fun Desk.why(i: Item): String { val m = stateOf(i, store.lib.untilOf(i)); return if (i.returnAt > 0 && m.visits == 0 && (i.t["returnAt"] ?: 0) > 0) (if (i.opened > 0 || i.kind == "note") "you asked for it today" else "not opened yet") else if (m.visits == 0) "saved " + ago(i.at) + if (i.kind != "note" && i.opened == 0L) ", not opened yet" else "" else "last seen " + ago(m.last) }
fun Desk.state(i: Item): String { val n = daysTo(i); return (if (i.kind != "note" && i.opened == 0L) "not opened yet · " else "") + if (i.still) "only kept" else if (n <= 0) "back today" else "returns " + inDays(n, System.currentTimeMillis() + n * Schedule.DAY) }
/** One thing in a list: a pleat of paper with its cover. */
@Composable fun ThingRow(desk: Desk, i: Item, k: Int, text: String, alone: Boolean = false, go: () -> Unit) = Line(nameOf(i), listOfNotNull(if (alone) null else desk.store.topic(i.topic)?.name, text).joinToString(" · "), k, Modifier.opening(desk, k), lead = { Cover(desk, i, 68.dp, Modifier.shadow(3.dp).size(68.dp)) }, onClick = go)

private val FLAG = GenericShape { s, _ -> val c = s.width * .06f; moveTo(0f, 0f); lineTo(s.width, 0f); lineTo(s.width - c, s.height / 2); lineTo(s.width, s.height); lineTo(0f, s.height); close() }
/** What stands on the ridges: how many are on their way, and until when. [floor]: where the birds on the paper begin, in px. */
@Composable fun Ridges(nav: Nav, floor: Float) {
    val lib = nav.store.lib; val groups = remember(lib) { List(5) { ArrayList<Item>() }.also { g -> for (i in lib.shown) { if (i.still) continue; val r = ridgeOf(nav.daysTo(i).toDouble()); if (r >= 0) g[r] += i } } }; val there = groups.indices.filter { groups[it].isNotEmpty() }; if (there.isEmpty()) return
    val at = listOf(.70, .10, .60, .12, .56); var spots by remember { mutableStateOf<List<At?>>(emptyList()) }; val u = LocalDensity.current.density
    // The labels follow the camera while it glides, then nothing is asked any more.
    LaunchedEffect(there, floor) { val until = System.nanoTime() + if (spots.isEmpty()) 2_200_000_000 else 400_000_000; while (System.nanoTime() < until) withFrameNanos { spots = there.map { nav.world.sign(it, at[it]) } } }
    Layout({ there.forEach { k -> val n = groups[k].size; val l = look
        T("$n ${RIDGE[k]}", Modifier.tap("$n on their way: ${RIDGE[k]}") { nav.sheet(RIDGE[k].replaceFirstChar { it.uppercase() }) { close -> Column(Modifier.wide()) { groups[k].sortedBy { stateOf(it, lib.untilOf(it)).due }.take(60).forEachIndexed { q, i -> val d = nav.daysTo(i); ThingRow(nav, i, q, "returns " + inDays(d, System.currentTimeMillis() + d * Schedule.DAY)) { close(); nav.go("item", i.id) } } } } }.padding(vertical = 8.dp).clip(FLAG).background(l.paper).padding(start = 9.dp, end = 15.dp, top = 5.dp, bottom = 6.dp), 14f, 600, lines = 1, height = 1.15f) } }) { ms, c ->
        val ps = ms.map { it.measure(Constraints()) }; layout(c.maxWidth, c.maxHeight) { val set = ArrayList<IntArray>()
            ps.forEachIndexed { k, p -> val s = spots.getOrNull(k) ?: return@forEachIndexed; val x = s.x.roundToInt().coerceIn((8 * u).toInt(), maxOf((8 * u).toInt(), c.maxWidth - p.width - (8 * u).toInt())); var y = minOf(s.y.toFloat(), floor - 46 * u).roundToInt(); for (o in set) if (x < o[0] + o[2] + 6 * u && x + p.width + 6 * u > o[0] && y > o[1] - 33 * u) y = (o[1] - 33 * u).roundToInt(); set += intArrayOf(x, y, p.width); p.place(x, y) } } }
}

@Composable fun TodayPage(nav: Nav) {
    var more by remember(LocalDate.now()) { mutableIntStateOf(0) }; var time by remember(LocalDate.now()) { mutableIntStateOf(0) }; val lib = nav.store.lib; val limit = nav.store.prefs.limit
    val due = remember(lib, limit, more, nav.app.minute) { lib.today(System.currentTimeMillis(), Store.zone, if (limit > 0) limit + more else 0) }; val items = due.items; val all = lib.shown; val next = remember(lib, nav.app.minute) { lib.coming(System.currentTimeMillis(), Store.zone, 400) }; val first = next.indexOfFirst { it.isNotEmpty() }
    val list = if (time > 0) fitting(items, time) else items; fun mins(l: List<Item>) = l.sumOf { if (it.mins > 0) it.mins else 3 }
    val now = System.currentTimeMillis(); val n = items.size
    val says = if (all.isEmpty()) "Save something. It will come back." else if (n > 0) (if (n == 1) "thing came back." else "things came back.") else if (due.done > 0) "All seen for today." else if (first < 0) "Nobody is due." else "All quiet today."
    val below = if (all.isEmpty()) "A video, a PDF, a photo, a thought: it folds into a bird, flies off, and returns just before you would forget it." else if (n > 0) "" else if (first < 0) "Everything here is kept, nothing is set to return." else "The next ${if (next[first].size == 1) "one returns" else "${next[first].size} return"} ${inDays(first + 1, now + (first + 1) * Schedule.DAY)}."
    val times = listOf(5, 15).filter { it < mins(items) && fitting(items, it).size < n }; val u = LocalDensity.current
    Dyed(list.firstOrNull()?.let { nav.paperOf(it) } ?: 0) {
        PaperPage(nav, maxOf(300.dp, screenHeight() * .44f), Edge(if (n > 0) 262.dp else 92.dp, 5 + LocalDate.now().dayOfMonth % 7, if (n > 0) "$n" else ""), { T(todayWords(), size = 18f, weight = 620) }, perch = list.map { it.id },
            beside = if (n > 0) ({ end -> Column(Modifier.align(Alignment.BottomStart).offset(x = minOf(end + 18.dp, 236.dp)).padding(bottom = 14.dp, end = 12.dp), Arrangement.spacedBy(8.dp)) { H(says, Modifier.widthIn(max = 170.dp).semantics { contentDescription = "${NUM.getOrNull(n) ?: n} $says" }, 32f); T("About ${count(mins(list), "minute")}.", size = 16f, weight = 540, color = look.ink2) } }) else null,
            over = { h -> Ridges(nav, with(u) { (h - if (list.isEmpty()) 0.dp else 62.dp).toPx() }) }) {
            if (n > 0) {
                piece("do", 10.dp) { if (times.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { (times + 0).forEach { t -> Chip(if (t > 0) "$t minutes" else "All of them", time == t) { time = t } } }; Btn(if (list.size == 1) "Unfold it" else "Unfold the first", Modifier.fillMaxWidth(), Kind.MAIN) { nav.visit(list.map { it.id }) } }
                items(list.size, { list[it].id }) { k -> ThingRow(nav, list[k], k, nav.why(list[k])) { nav.go("item", list[k].id) } }
                if (due.waiting > 0) piece("wait", 20.dp) { Quiet("${count(due.waiting, "more is", "more are")} waiting and will come over the next days."); Link("Let them in now") { more += minOf(due.waiting, 5) } }
            } else {
                piece("quiet") { H(says, size = 42f); if (below.isNotEmpty()) T(below, Modifier.widthIn(max = 340.dp), 18f, 460, look.ink2); Btn(if (all.isEmpty()) "Save the first thing" else "Save something new", Modifier.fillMaxWidth(), Kind.MAIN, "plus") { nav.save() }; if (all.isEmpty()) Quiet("You can also share to Revisitly from any other app.") }
                if (first >= 0) { val soon = ArrayList<Pair<Int, Item>>(); for (k in next.indices) for (i in next[k]) if (soon.size < 5) soon += k + 1 to i; piece("soon", 10.dp, 10.dp) { Section("On their way") }; items(soon.size, { "s" + soon[it].second.id }) { k -> val (d, i) = soon[k]; ThingRow(nav, i, k, "returns " + inDays(d, now + d * Schedule.DAY)) { nav.go("item", i.id) } } }
            }
        }
    }
}
