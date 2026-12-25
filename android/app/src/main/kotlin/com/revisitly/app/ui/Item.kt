package com.revisitly.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.revisitly.app.core.*
import com.revisitly.app.core.Schedule.DAY
import kotlinx.coroutines.launch

fun kindName(i: Item) = when (Words.sort(i)) { "video" -> "the video"; "pdf" -> "the PDF"; "audio" -> "the recording"; "file" -> "the file"; else -> "the page" }

@Composable fun ItemPage(nav: Nav, id: String) {
    val s = nav.store; val i = s.item(id); if (i == null) { if (HERE.current) LaunchedEffect(Unit) { nav.back() }; return }
    val t = s.topic(i.topic); val paper = s.paperOf(i); val l = look; val dye = l.dye(paper); val focus = LocalFocusManager.current; var thinking by remember { mutableStateOf("") }
    if (HERE.current) LaunchedEffect(id) { nav.world.focus(setOf(id)) }
    PaperPage(nav, SHEETS[paper], 150.dp, { Tools(nav, "library", "More", "more") { nav.scope.launch { nav.itemMenu(id) } } }) {
        piece("top") {
            Row(Modifier.fillMaxWidth().padding(end = 22.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Row(Modifier.weight(1f, false).tap("Change the topic") { nav.scope.launch { nav.move(id) } }.heightIn(min = 48.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { BirdSign(paper, if (i.still) Pose.FLAT else Pose.FLY, 26.dp); T(t?.name ?: "No topic", weight = 600, color = dye, lines = 1) }
                Small(listOf(if (i.url.isNotEmpty()) Words.site(i.url) else if (i.kind == "note") "a thought" else i.file, "saved " + ago(i.at)).joinToString(" · "), lines = 2) }
            Field(i.title, { v -> s.edit(id) { copy(title = v.replace('\n', ' ').take(1000)) } }, "Title", "Title", show = false, bare = true, style = type(32f, 620, cut = true, height = 1.12f), dye = dye, keys = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), done = KeyboardActions { focus.clearFocus() })
            if (i.url.isNotEmpty() || i.file.isNotEmpty()) { val copy = remember(id, i.title) { s.page(id).let { it.exists() && it.length() > 300 } }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { if (copy) Btn("Read it here", Modifier.weight(1f), Kind.MAIN, "page") { nav.go("read", id) }; Btn(if (copy) "Open it" else "Open ${kindName(i)}", Modifier.weight(1f), if (copy) Kind.PLAIN else Kind.MAIN, "out") { nav.app.open(nav, i) } } }
            Flight(i)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                if (i.still) Btn("Let it return again", Modifier.weight(1f), sign = "today") { s.edit(id) { copy(still = false, returnAt = System.currentTimeMillis() + DAY) } }
                else { Btn("Look now", Modifier.weight(1f), sign = "eye") { nav.visit(listOf(id), true) }; Btn("Other day", Modifier.weight(1f), sign = "clock") { nav.scope.launch { nav.chooseDay(id) } } } }
        }
        piece("words") {
            if (i.gist.isNotEmpty() || thinking == "gist") Field(i.gist, { v -> s.edit(id) { copy(gist = v) } }, "In short", "", dye = dye)
            Field(i.note, { v -> s.edit(id) { copy(note = v) } }, "Your note", "What is worth keeping, in your own words?", dye = dye)
            Field(i.ask, { v -> s.edit(id) { copy(ask = v) } }, "Question for next time", "Ask yourself something", dye = dye)
            Link(if (thinking == "ask") "Thinking …" else "Suggest a question", enabled = thinking.isEmpty()) { nav.scope.launch { thinking = "ask"; val q = nav.app.mind.question(s.item(id) ?: i); thinking = ""; if (q == null) nav.say("Write a sentence or two in your note first. The question comes from your own words.") else { val was = i.ask to i.answer; s.edit(id) { copy(ask = q.ask, answer = q.answer) }; nav.say("A suggestion. Change it as you like.") { s.edit(id) { copy(ask = was.first, answer = was.second) } } } } }
            if (i.ask.isNotEmpty() || i.answer.isNotEmpty()) Field(i.answer, { v -> s.edit(id) { copy(answer = v) } }, "Answer", "The answer", dye = dye)
            if (nav.app.mind.there && i.kind == "link") Link(if (thinking == "gist") "Reading …" else "Say it in two sentences", enabled = thinking.isEmpty()) { nav.scope.launch { thinking = "gist"; val g = nav.app.mind.gist(s.item(id) ?: i); thinking = ""; if (g == null) nav.say("There is too little text here for that.") else { val was = i.gist; s.edit(id) { copy(gist = g) }; nav.say("Written by the model on your phone.") { s.edit(id) { copy(gist = was) } } } } }
            var tags by remember(id) { mutableStateOf(i.tags.joinToString(", ")) }
            Field(tags, { v -> tags = v; s.edit(id) { copy(tags = v.split(',').map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }.distinct().take(20)) } }, "Tags", "loops, supports, week 3", single = true, dye = dye, keys = KeyboardOptions(imeAction = ImeAction.Done), done = KeyboardActions { focus.clearFocus() })
            if (i.older.isNotEmpty()) { var open by remember { mutableStateOf(false) }; Link(if (open) "Hide earlier words" else "Earlier words from another device") { open = !open }
                if (open) for (o in i.older.reversed()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Small("${mapOf("title" to "Title", "note" to "Note", "ask" to "Question", "answer" to "Answer")[o.f]}, ${dateOf(o.at)}"); T(o.v); Btn("Use this again") { s.edit(id) { when (o.f) { "title" -> copy(title = o.v); "note" -> copy(note = o.v); "ask" -> copy(ask = o.v); else -> copy(answer = o.v) } } } } }
        }
    }
    LaunchedEffect(Unit) { nav.app.mind.wake() }
}
suspend fun Nav.move(id: String) { val i = store.item(id) ?: return; val g = choose("Move to", store.lib.shownTopics.map { Option(it.name, it.id, bird = it.paper, on = it.id == i.topic) } + Option("New topic", "", "plus")) ?: return; if (g.isEmpty()) editTopic(null) { t -> store.edit(id) { copy(topic = t.id) } } else store.edit(id) { copy(topic = g) } }
suspend fun Nav.chooseDay(id: String) {
    val n = System.currentTimeMillis(); val g = choose("When should it come back?", listOf(0 to "Today", 1 to "Tomorrow", 3 to "In 3 days", 7 to "In a week", 30 to "In a month").map { (d, l) -> Option(l, d, "clock", if (d > 1) inDays(d, n + d * DAY).removePrefix("on ") else "") } + listOf(Option("On a day …", -2, "today"), Option("Not any more, just keep it", -1, "still"))) ?: return
    if (g == -2) pickDay { at -> store.edit(id) { copy(returnAt = at, still = false) } } else if (g < 0) store.edit(id) { copy(still = true) } else store.edit(id) { copy(returnAt = n + g * DAY, still = false) }
}
suspend fun Nav.itemMenu(id: String) {
    val i = store.item(id) ?: return
    when (choose("This page", listOfNotNull(if (i.url.isNotEmpty()) Option("Share", "share", "share") else null, if (i.url.isNotEmpty()) Option("Copy the link", "copy", "link") else null, if (i.still) null else Option("Just keep it", "still", "still", "It never returns by itself."), Option("Delete", "del", "trash", "You can bring it back for 30 days.", bad = true)))) {
        "share" -> app.share(activity, i); "copy" -> { app.copy(i.url); say("Copied.") }; "still" -> store.edit(id) { copy(still = true) }
        "del" -> { back(); store.edit(id) { copy(del = System.currentTimeMillis()) }; say("Deleted.") { store.edit(id) { copy(del = 0) } } } }
}

/** The flight of one memory: it sinks as time passes, every look lifts it, and each time it sinks more slowly. */
@Composable private fun Flight(i: Item) {
    val now = System.currentTimeMillis(); val m = i.memory; val n = daysTo(i); val log = i.log.filter { it.answer != Schedule.LATER }.sortedBy { it.at }; val l = look; val c = l.dye(LocalPaper.current); val sheet = SHEETS[LocalPaper.current and 7]
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (log.isNotEmpty()) Canvas(Modifier.fillMaxWidth().height(86.dp)) {
            val end = maxOf(m.due, now + DAY / 2); val from = log[0].at - maxOf(DAY / 2, ((end - log[0].at) * .06).toLong()); val w = size.width - 12.dp.toPx(); fun x(t: Long) = 6.dp.toPx() + (t - from).toFloat() / (end - from) * w; val low = size.height - 6.dp.toPx(); fun y(r: Double) = 8.dp.toPx() + ((1 - r) / .55 * (low - 16.dp.toPx())).toFloat()
            drawLine(l.line, Offset(0f, low), Offset(size.width, low), 2.dp.toPx()); val past = Path(); val next = Path()
            log.forEachIndexed { k, e -> val st = i.copy(log = log.take(k + 1)).memory.s; val till = log.getOrNull(k + 1)?.at ?: end; for (q in 0..40) { val t = e.at + (till - e.at) * q / 40; val px = x(t); val py = y(maxOf(.45, Schedule.recall((t - e.at).toDouble() / DAY, st))); if (t <= now) { if (past.isEmpty) past.moveTo(px, py) else past.lineTo(px, py) }; if (t >= now - (till - e.at) / 40) { if (next.isEmpty) next.moveTo(px, py) else next.lineTo(px, py) } } }
            drawPath(next, c.copy(alpha = .75f), style = Stroke(3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 6.dp.toPx())))); drawPath(past, c, style = Stroke(3.dp.toPx(), join = StrokeJoin.Bevel))
            for (e in log) { val o = Offset(x(e.at), y(1.0)); val d = 9.dp.toPx(); rotate(45f, o) { drawRect(l.paper, Offset(o.x - d / 2 - 2.dp.toPx(), o.y - d / 2 - 2.dp.toPx()), Size(d + 4.dp.toPx(), d + 4.dp.toPx())); drawRect(sheet, Offset(o.x - d / 2, o.y - d / 2), Size(d, d)) } }
            if (!i.still) drawLine(l.ink, Offset(x(end), y(1.0) - 4.dp.toPx()), Offset(x(end), low), 2.dp.toPx())
        }
        T(if (i.still) "It stays here and does not return." else (if (m.visits > 0) "Seen ${count(m.visits, "time")}. " else "Not looked at yet. ") + if (n <= 0) "It is back today." else "It returns ${inDays(n, now + n * DAY)}.", size = 16f, color = l.ink2)
    }
}
val LocalPaper = compositionLocalOf { 0 }
