package com.revisitly.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.revisitly.app.core.*
import com.revisitly.app.core.Schedule.DAY
import com.revisitly.app.data.Store
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private val NUM = listOf("Nothing", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Eleven", "Twelve")
fun cameBack(n: Int) = (NUM.getOrNull(n) ?: "$n") + " came back."
fun Store.paperOf(i: Item) = lib.topics[i.topic]?.takeIf { it.del == 0L }?.paper ?: 7
fun nameOf(i: Item) = i.title.ifBlank { i.note.take(90) }.ifBlank { i.url.ifBlank { i.file } }
fun unread(i: Item) = i.kind != "note" && i.opened == 0L
fun why(i: Item): String { val m = i.memory; return if (i.returnAt > 0 && m.visits == 0 && (i.t["returnAt"] ?: 0) > 0) (if (i.opened > 0 || i.kind == "note") "you asked for it today" else "not opened yet") else if (m.visits == 0) "saved " + ago(i.at) + (if (i.kind == "link" && i.opened == 0L) ", not opened yet" else "") else "last seen " + ago(m.last) }
/** Days until it returns; 0 or less: it is here. */
fun daysTo(i: Item): Int { val z = Store.zone; return (Schedule.dayOf(i.memory.due, z) - Schedule.dayOf(System.currentTimeMillis(), z)).toInt() }
fun stateOf(i: Item): String { if (i.still) return "kept, does not return"; val n = daysTo(i); return (if (unread(i)) "not opened yet · " else "") + if (n <= 0) "back today" else "returns " + inDays(n, System.currentTimeMillis() + n * DAY) }

/** One thing in a list. */
@Composable fun ItemLine(nav: Nav, i: Item, text: String, here: Boolean = false, alone: Boolean = false, first: Boolean = false) = Line(nameOf(i), listOfNotNull(if (alone) null else nav.store.topic(i.topic)?.name, text).joinToString(" · "), lead = { BirdSign(nav.store.paperOf(i), if (i.still) Pose.FLAT else if (here) Pose.SIT else Pose.FLY, 34.dp) }, tail = { Sign("next", 20.dp, look.ink3) }, first = first) { nav.go("item", i.id) }

/** The time, looked at again every minute while the page is open: birds arrive by themselves. */
@Composable fun rememberNow(nav: Nav): Long { val now by produceState(System.currentTimeMillis(), nav.app.shown) { while (true) { value = System.currentTimeMillis(); kotlinx.coroutines.delay(60_000 - value % 60_000 + 50) } }; return now }

@Composable fun TodayPage(nav: Nav) {
    val s = nav.store; val lib = s.lib; val now = rememberNow(nav); val limit = s.prefs.limit.let { if (it > 0) it + nav.app.moreToday() else 0 }
    val t = remember(lib, now, limit) { lib.today(now, Store.zone, limit) }; val next = remember(lib, now) { lib.coming(now, Store.zone, 60) }; val first = next.indexOfFirst { it.isNotEmpty() }; val any = remember(lib) { lib.items.values.any { it.del == 0L } }
    val says = if (!any) "Save something. It will come back." else if (t.items.isNotEmpty()) cameBack(t.items.size) else if (t.done > 0) "All seen for today." else if (first < 0) "Nobody is due." else "All quiet today."
    val below = if (!any) "A page, a video, a thought: it folds into a bird, flies off, and returns just before you would forget it." else if (t.items.isNotEmpty()) "" else if (first < 0) "Everything here is kept, nothing is set to return." else "The next ${if (next[first].size == 1) "one returns" else "${next[first].size} return"} ${inDays(first + 1, now + (first + 1) * DAY)}."
    PaperPage(nav, VERMILION, maxOf(300.dp, screenHeight() * .45f), {
        T(todayWords(), weight = 560); Spacer(Modifier.height(8.dp)); H(says, size = if (any) 45f else 42f); if (below.isNotEmpty()) { Spacer(Modifier.height(10.dp)); Lead(below) }
    }, perch = t.items.map { it.id }) {
        piece("go") {
            if (t.items.isNotEmpty()) Btn(if (t.items.size == 1) "Unfold it" else "Unfold the first", Modifier.fillMaxWidth(), Kind.MAIN, "eye") { nav.visit(t.items.map { it.id }) }
            else Btn(if (any) "Save something new" else "Save the first thing", Modifier.fillMaxWidth(), Kind.MAIN, "plus") { nav.catchIt() }
            if (!any) Quiet("From any other app: tap Share, then Revisitly.")
        }
        items(t.items.size, { t.items[it].id }) { k -> Box(Modifier.padding(horizontal = 14.dp).animateItem()) { ItemLine(nav, t.items[k], why(t.items[k]), here = true, first = k == 0) } }
        if (t.waiting > 0) piece("more", 10.dp) { Quiet("${count(t.waiting, "more is", "more are")} waiting and will come over the next days."); Link("Let them in now") { nav.app.letIn(minOf(t.waiting, 5)) } }
        if (any) piece("way", 20.dp) { Horizon(nav, next, now) }
    }
}

/** The next two weeks as a horizon with the birds that are on their way. */
@Composable private fun Horizon(nav: Nav, days: List<List<Item>>, now: Long) {
    val two = days.take(14); val top = maxOf(1, two.maxOf { it.size }); var chosen by remember { mutableIntStateOf(-1) }; val l = look; val later = days.drop(14).sumOf { it.size }
    Section("On their way")
    Row(Modifier.fillMaxWidth().height(122.dp).drawBehind { drawRect(l.line, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx())) }) {
        two.forEachIndexed { k, d -> val on = chosen == k && d.isNotEmpty(); val at = now + (k + 1) * DAY
            Box(Modifier.weight(1f).fillMaxHeight().then(if (d.isNotEmpty()) Modifier.tap(sink = 0.dp) { nav.feel(); chosen = if (on) -1 else k }.semantics(mergeDescendants = true) { contentDescription = "${inDays(k + 1, at)}: ${d.size}" } else Modifier).drawBehind { if (on) drawRect(l.ink, Offset(size.width * .1f, size.height - 4.dp.toPx()), Size(size.width * .8f, 4.dp.toPx())) }, Alignment.BottomCenter) {
                if (d.isNotEmpty()) Column(Modifier.padding(bottom = (d.size.toFloat() / top * 58).dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) { if (d.size > 1) T("${d.size}", size = 14f, weight = 640, height = 1.1f); BirdSign(nav.store.paperOf(d[0]), Pose.FLY, 22.dp) } } }
    }
    Row(Modifier.fillMaxWidth().offset(y = (-6).dp)) { repeat(14) { k -> Small(LocalDate.now().plusDays(k + 1L).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.ENGLISH), Modifier.weight(1f).wrapContentWidth().clearAndSetSemantics { }, l.ink3) } }
    AnimatedVisibility(chosen >= 0 && two.getOrNull(chosen)?.isNotEmpty() == true) { Column(Modifier.offset(x = (-10).dp)) { two.getOrNull(chosen)?.forEachIndexed { n, i -> ItemLine(nav, i, "returns " + inDays(chosen + 1, now + (chosen + 1) * DAY), first = n == 0) } } }
    Quiet(if (two.all { it.isEmpty() }) (if (later > 0) count(later, "thing returns", "things return") + " after that." else "Nobody returns in the next two weeks.") else if (later > 0) count(later, "more returns", "more return") + " in the weeks after." else "Two weeks, starting tomorrow. Tap a day to see who comes.")
}
