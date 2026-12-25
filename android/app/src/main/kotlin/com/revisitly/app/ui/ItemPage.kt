package com.revisitly.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.revisitly.app.core.*
import kotlinx.coroutines.launch
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/** A text that is written to the library a moment after the last letter; what comes from another device in the meantime is not overwritten. */
@Composable fun rememberDraft(key: String, now: String, save: (String) -> Unit): MutableState<String> { val s = remember(key) { mutableStateOf(now) }; var mine by remember(key) { mutableStateOf(now) }; if (now != mine && s.value == mine) { s.value = now; mine = now }; val put by rememberUpdatedState(save); fun out() { if (s.value != mine) { mine = s.value; put(s.value) } }; LaunchedEffect(s.value) { kotlinx.coroutines.delay(500); out() }; DisposableEffect(key) { onDispose { out() } }; return s }

@Composable fun ItemPage(nav: Nav, id: String) {
    val i = nav.store.item(id); val here = COMING.current.here; if (i == null) { if (here) LaunchedEffect(Unit) { nav.back() }; return }
    val t = nav.store.topic(i.topic); val kind = Kinds.sort(i); val known = nav.looks.known[id]; val plays = kind == "video" || kind == "audio"; val player = if (plays) rememberPlayer(nav, i) else null; val m = stateOf(i, nav.store.lib.untilOf(i)); val u = LocalLook.current; val thought = i.kind == "note"
    if (here) LaunchedEffect(id) { nav.world.focus(listOf(id)) }
    val title = rememberDraft("$id title", i.title) { v -> if (v.isNotBlank()) nav.store.edit(id) { copy(title = v.trim()) } }; val note = rememberDraft("$id note", i.note) { v -> nav.store.edit(id) { copy(note = v) } }; val gist = rememberDraft("$id gist", i.gist) { v -> nav.store.edit(id) { copy(gist = v) } }; val ask = rememberDraft("$id ask", i.ask) { v -> nav.store.edit(id) { copy(ask = v) } }; val answer = rememberDraft("$id answer", i.answer) { v -> nav.store.edit(id) { copy(answer = v) } }; val tags = rememberDraft("$id tags", i.tags.joinToString(", ")) { v -> nav.store.edit(id) { copy(tags = v.split(',').map { it.trim().trimStart('#') }.filter { it.isNotEmpty() }.distinct().take(20)) } }
    var thinking by remember { mutableStateOf(false) }
    Dyed(t?.paper ?: 7) { PaperPage(nav, 74.dp, Edge(if (kind == "audio") 60.dp else 8.dp, 31), { Tools(nav, "library", "More") { nav.scope.launch { more(nav, i) } } }) {
        item("stage") {
            if (thought) Box(Modifier.fillMaxWidth().offset(y = (-12).dp).background(Color(0xFFFCFCFA)).drawBehind { val s = 62.dp.toPx(); val c = SHEETS[(t?.paper ?: 7) and 7]; drawPath(Path().apply { moveTo(size.width, size.height - s); lineTo(size.width, size.height); lineTo(size.width - s, size.height); close() }, c); drawPath(Path().apply { moveTo(size.width, size.height - s); lineTo(size.width - s, size.height); lineTo(size.width - s * .9f, size.height - s * .92f); close() }, lerp(c, Color.White, .36f)) }.padding(24.dp, 40.dp, 24.dp, 46.dp)) { CompositionLocalProvider(LocalLook provides lookAt(0f)) { Field(title.value, { title.value = it }, "Title", "", show = false, bare = true, style = type(38f, 620, cut = true, height = 1.1f)) } }
            else if (player != null) Player(nav, i, player) else Box(Modifier.fillMaxWidth().offset(y = (-12).dp).drawWithCache { val p = Rim.cut(size, density, 31); onDrawWithContent { drawContext.canvas.save(); drawContext.canvas.clipPath(p); drawContent(); drawContext.canvas.restore() } }.tap(openLabel(i), sink = 0.dp) { nav.open(i) }) { Cover(nav, i, 412.dp, Modifier.fillMaxWidth().heightIn(max = screenHeight() * .5f).aspectRatio(1f, true)) }
        }
        piece("what", 6.dp) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Row(Modifier.weight(1f, false).tap("Change the topic") { nav.scope.launch { moveIt(nav, i) } }.heightIn(min = 48.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { BirdSign(t?.paper ?: 7, if (i.still) Pose.FLAT else Pose.FLY, 26.dp); T(t?.name ?: "No topic", weight = 640, color = DYE.current, lines = 1) }
                Small((if (i.url.isNotEmpty()) Kinds.placeOf(i.url).ifEmpty { Words.site(i.url) } else if (thought) "a thought" else Kinds.NAMES[kind]!!.first) + " · saved " + ago(i.at), Modifier.padding(start = 12.dp)) }
            if (!thought) Field(title.value, { title.value = it }, "Title", "Title", show = false, bare = true, style = type(32f, 620, cut = true, height = 1.12f))
            val facts = listOfNotNull(i.by.ifEmpty { null }, known?.pages?.takeIf { it > 0 }?.let { count(it, "page") }, known?.secs?.takeIf { it > 0 }?.let { Kinds.clockOf(it) }, known?.rows?.takeIf { it > 0 }?.let { count(it, "row") }, if ((known?.secs ?: 0.0) == 0.0 && (known?.pages ?: 0) == 0 && i.mins > 1) "about ${i.mins} minutes" else null).joinToString(" · "); if (facts.isNotEmpty()) Quiet(facts)
            if (player != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { if (player.timed) Btn("Mark this moment", Modifier.weight(1f), sign = "mark") { nav.mark(id, "t" + player.now().toInt()) }; if (i.url.isNotEmpty()) Btn("The original", Modifier.weight(.8f), sign = "out") { nav.outside(i) } } else if (!thought) Btn(openLabel(i), Modifier.fillMaxWidth(), Kind.MAIN) { nav.open(i) }
            Marks(nav, i) { w -> if (player != null) player.seek(w.drop(1).toDoubleOrNull() ?: 0.0) else nav.open(i, w) }
        }
        piece("words") {
            Field(note.value, { note.value = it }, "Why you keep it", "What is worth keeping, in your own words?"); if (i.gist.isNotEmpty()) Field(gist.value, { gist.value = it }, "In short", "")
            Field(ask.value, { ask.value = it }, "Question for next time", "Ask yourself something"); if (ask.value.isBlank()) Link(if (thinking) "Thinking …" else "Suggest a question", enabled = !thinking) { thinking = true; nav.scope.launch { val s = nav.app.mind.question(nav.store.item(id) ?: i); thinking = false; if (s == null) nav.say("Write a line about it first, then there is something to ask.") else { val was = nav.store.item(id); nav.store.edit(id) { copy(ask = s.ask, answer = s.answer) }; nav.say("A suggestion. Change it as you like.") { was?.let { w -> nav.store.edit(id) { copy(ask = w.ask, answer = w.answer) } } } } } }
            if (ask.value.isNotBlank() || answer.value.isNotBlank()) Field(answer.value, { answer.value = it }, "Answer", "The answer")
        }
        piece("flight", 6.dp) { Flight(nav, i, m); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { if (i.still) Btn("Let it return again", Modifier.weight(1f), sign = "today") { nav.store.edit(id) { copy(still = false, returnAt = System.currentTimeMillis() + Schedule.DAY) } } else { Btn("Look at it now", Modifier.weight(1f), sign = "eye") { nav.visit(listOf(id), true) }; Btn("Change the day", Modifier.weight(1f), sign = "clock") { nav.scope.launch { changeDay(nav, i) } } } } }
        val near = nav.store.lib.kin(i, 3) { x -> (x.tags.map { it.lowercase() } + Words.keywords(x.title + " " + x.note + " " + x.gist, 9)).toSet() }
        if (near.isNotEmpty()) { piece("near", 10.dp, 10.dp) { Section("Speaks about the same") }; items(near.size, { "n" + near[it].id }) { k -> ThingRow(nav, near[k], k, nav.state(near[k])) { nav.go("item", near[k].id) } } }
        piece("tags", 20.dp) { Field(tags.value, { tags.value = it }, "Tags", "Separated by commas"); if (i.older.isNotEmpty()) { var open by remember { mutableStateOf(false) }; Link(if (open) "Hide earlier versions" else count(i.older.size, "earlier version")) { open = !open }; if (open) i.older.sortedByDescending { it.at }.forEach { o -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Small("${o.f}, ${dateOf(o.at)}"); T(o.v); Link("Use this again") { nav.store.edit(id) { when (o.f) { "title" -> copy(title = o.v); "note" -> copy(note = o.v); "ask" -> copy(ask = o.v); else -> copy(answer = o.v) } } } } } } }
    } }
}
/** How clearly it is remembered: it falls after every visit, more slowly each time. */
@Composable private fun Flight(nav: Desk, i: Item, m: Schedule.Memory) {
    val now = System.currentTimeMillis(); val l = look; val dye = DYE.current; val sheet = SHEETS[nav.paperOf(i) and 7]; val n = nav.daysTo(i)
    val words = if (i.still) "It is kept and does not return." else if (m.visits == 0) "Not looked at yet. " + (if (n <= 0) "It is back today." else "It returns " + inDays(n, now + n * Schedule.DAY) + ".") else "Looked at ${if (m.visits == 1) "once" else "${m.visits} times"}. " + if (n <= 0) "It is back today." else "It returns " + inDays(n, now + n * Schedule.DAY) + "."
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { if (m.visits > 0) { val log = i.log.filter { it.answer > 0 }.sortedBy { it.at }; val from = log.first().at; val to = max(now + 3 * Schedule.DAY, if (i.still) now else m.due + (m.due - from) / 8)
        Canvas(Modifier.fillMaxWidth().height(116.dp).semantics { contentDescription = words }) { val h = size.height - 14.dp.toPx(); fun x(t: Long) = ((t - from).toDouble() / (to - from) * size.width).toFloat()
            fun y(r: Double) = (6.dp.toPx() + (1 - r) * h * 1.6).toFloat().coerceAtMost(h)
            drawRect(l.crease, Offset(0f, h), Size(size.width, 1.5.dp.toPx()))
            fun curve(k: Int, a: Long, b: Long): Path { val s = Schedule.memory(i.id, i.at, log.take(k + 1)).s; return Path().apply { for (q in 0..24) { val t = a + (b - a) * q / 24; val yy = y(Schedule.recall((t - log[k].at).toDouble() / Schedule.DAY, s)); if (q == 0) moveTo(x(t), yy) else lineTo(x(t), yy) } } }
            log.indices.forEach { k -> val end = log.getOrNull(k + 1)?.at ?: now; drawPath(curve(k, log[k].at, end), dye, style = Stroke(3.dp.toPx(), join = StrokeJoin.Bevel)) }; if (!i.still && m.due > now) drawPath(curve(log.lastIndex, now, m.due), dye.copy(alpha = .75f), style = Stroke(3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 7.dp.toPx()))))
            log.forEach { drawCircle(l.paper, 7.dp.toPx(), Offset(x(it.at), 6.dp.toPx())); drawCircle(sheet, 5.dp.toPx(), Offset(x(it.at), 6.dp.toPx())) } } }; Quiet(words) }
}
private suspend fun moveIt(nav: Desk, i: Item) { val to = nav.choose("Topic", nav.store.lib.shownTopics.map { Option(it.name, it.id, bird = it.paper, on = it.id == i.topic) } + Option("New topic", "", "plus")) ?: return; if (to.isEmpty()) nav.sheet("New topic") { close -> var n by remember { mutableStateOf("") }; Field(n, { n = it.take(80) }, "Name", "What it is about", single = true); Btn("Make it", Modifier.fillMaxWidth(), Kind.MAIN, enabled = n.isNotBlank()) { val t = nav.store.addTopic(n); nav.store.edit(i.id) { copy(topic = t.id) }; close() } } else nav.store.edit(i.id) { copy(topic = to) } }
private suspend fun changeDay(nav: Desk, i: Item) { val now = System.currentTimeMillis(); val d = nav.choose("When shall it return?", listOf(Option("Tomorrow", 1, "today"), Option("In 3 days", 3, "clock"), Option("In a week", 7, "clock"), Option("In a month", 30, "clock"), Option("On a day …", -1, "edit"), Option("Only keep it", 0, "still", "It stays in the library and never returns by itself."))) ?: return; if (d < 0) nav.pickDay(0) { t -> nav.store.edit(i.id) { copy(still = false, returnAt = t) } } else nav.store.edit(i.id) { if (d == 0) copy(still = true) else copy(still = false, returnAt = now + d * Schedule.DAY) } }
private suspend fun more(nav: Nav, i: Item) {
    when (nav.choose("This thing", listOfNotNull(Option("Share it", "share", "out"), if (i.url.isNotEmpty()) Option("Copy the address", "copy", "link") else null, Option("Move to another topic", "move", "move"), if (i.kind == "link") Option("Fetch it again", "again", "sync", "Title, picture and text of the page.") else null, Option("Delete", "drop", "trash", "It stays in Recently deleted for 30 days.", bad = true)))) {
        "share" -> nav.share(i); "copy" -> { nav.copy(i.url); nav.say("Copied.") }; "move" -> moveIt(nav, i); "again" -> { nav.looks.forget(i.id); nav.looks.gather(i); nav.say("Done.") }
        "drop" -> { nav.store.edit(i.id) { copy(del = System.currentTimeMillis()) }; nav.back(); nav.say("Deleted.") { nav.store.edit(i.id) { copy(del = 0) } } } else -> Unit }
}
