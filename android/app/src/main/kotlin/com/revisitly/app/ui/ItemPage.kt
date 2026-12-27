package com.revisitly.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import com.revisitly.app.core.*
import com.revisitly.app.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/** A text that is written to the library a moment after the last letter; what comes from another device in the meantime is not overwritten. */
@Composable fun rememberDraft(key: String, now: String, save: (String) -> Unit): MutableState<String> { val s = remember(key) { mutableStateOf(now) }; var mine by remember(key) { mutableStateOf(now) }; if (now != mine && s.value == mine) { s.value = now; mine = now }; val put by rememberUpdatedState(save); fun out() { if (s.value != mine) { mine = s.value; put(s.value) } }; LaunchedEffect(s.value) { kotlinx.coroutines.delay(500); out() }; DisposableEffect(key) { onDispose { out() } }; return s }

@Composable fun ItemPage(nav: Nav, id: String) {
    val i = nav.store.item(id); val here = COMING.current.here; if (i == null) { if (here) LaunchedEffect(Unit) { nav.back() }; return }
    val t = nav.store.topic(i.topic); val kind = Kinds.sort(i); val known = nav.looks.known[id]; val plays = kind == "video" || kind == "audio"; val player = if (plays) rememberPlayer(nav, i) else null; val m = stateOf(i, nav.store.lib.untilOf(i)); val u = LocalLook.current; val thought = i.kind == "note"
    if (here) LaunchedEffect(id) { nav.world.focus(listOf(id)) }
    val title = rememberDraft("$id title", i.title) { v -> if (v.isNotBlank()) nav.store.edit(id) { copy(title = v.trim()) } }; val note = rememberDraft("$id note", i.note) { v -> nav.store.edit(id) { copy(note = v) } }; val gist = rememberDraft("$id gist", i.gist) { v -> nav.store.edit(id) { copy(gist = v) } }; val ask = rememberDraft("$id ask", i.ask) { v -> nav.store.edit(id) { copy(ask = v) } }; val answer = rememberDraft("$id answer", i.answer) { v -> nav.store.edit(id) { copy(answer = v) } }; val tags = rememberDraft("$id tags", i.tags.joinToString(", ")) { v -> nav.store.edit(id) { copy(tags = v.split(',').map { it.trim().trimStart('#') }.filter { it.isNotEmpty() }.distinct().take(20)) } }
    var thinking by remember { mutableStateOf(false) }; var behind by rememberSaveable { mutableStateOf(false) }; val flip = remember { Animatable(0f) }; val list = rememberLazyListState(); val scope = rememberCoroutineScope(); val paper = t?.paper ?: 7
    // One thing is a sheet: in front what it is, on its back why it was kept.
    val turn: () -> Unit = { if (!flip.isRunning) { player?.pause(); nav.play("crease"); nav.feel(); scope.launch { val to = if (behind) 90f else -90f; if (!nav.still) flip.animateTo(to, tween(220, easing = FastOutLinearInEasing)); behind = !behind; list.scrollToItem(0); if (!nav.still) { flip.snapTo(-to); flip.animateTo(0f, spring(.74f, 210f)) } } } }
    val low = ROOM.current.low; val high = screenHeight(); val wide = ROOM.current.column
    // A page without a picture: its own title is the picture. A real picture may be so high that the button below it is still seen.
    val titled = kind in setOf("page", "post") && known?.picture != true && (known?.pages ?: 0) == 0; val tiny = !low && high < 620.dp; val most = minOf(wide, high * .5f, maxOf(if (tiny) 74.dp else 170.dp, high - 466.dp - with(LocalDensity.current) { 34.sp.toDp() })) // on the smallest phones the picture gives way to the words
    val ground by produceState<ImageBitmap?>(null, id, i.title, i.url, paper, i.log.size, titled) { value = if (!titled) null else withContext(Dispatchers.Default) { Bitmap.createBitmap(720, 720, Bitmap.Config.ARGB_8888).also { Cover.paint(android.graphics.Canvas(it), 720.0, i, null, null, paper, stage = true) }.asImageBitmap() } }
    BackHandler(behind && here && nav.sheets.isEmpty() && nav.reading == null && nav.visiting == null) { turn() }
    Dyed(paper) { PaperPage(nav, if (tiny) 48.dp else 74.dp, if (behind) Edge(seed = 31, tone = paper) else Edge(if (kind == "audio") 60.dp else 8.dp, 31), { }, list, words = false, flip = { flip.value }, tools = { Tools(nav, "library", "More", leave = if (behind) turn else null) { nav.scope.launch { more(nav, i) } } }) {
        if (behind) {
            piece("of", 0.dp, 14.dp) { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(nameOf(i), Modifier.weight(1f), weight = 640, lines = 3, height = 1.3f, own = true); Btn("Turn it back", sign = "undo", onClick = turn) } }
            piece("words", bottom = 40.dp) { val large = type(20.5f, 540, own = true)
                if (!thought) Field(note.value, { note.value = it }, "Why you keep it", "What is worth keeping, in your own words?", style = large)
                Field(ask.value, { ask.value = it }, "Question for next time", "Ask yourself something", style = large); if (ask.value.isBlank()) Link(if (thinking) "Thinking …" else "Suggest a question", enabled = !thinking) { thinking = true; nav.scope.launch { val free = { ask.value.isBlank() && nav.store.item(id) != null }; val s = nav.app.mind.question(nav.store.item(id) ?: i) { free() && nav.activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }; thinking = false; if (!free()) return@launch /* somebody wrote a question of their own meanwhile */; if (s == null) nav.say("Write a sentence or two about it first. The question comes from your own words.") else { val was = nav.store.item(id); nav.store.edit(id) { copy(ask = s.ask, answer = s.answer) }; nav.say("A suggestion. Change it as you like.") { was?.let { w -> nav.store.edit(id) { copy(ask = w.ask, answer = w.answer) } } } } } }
                if (ask.value.isNotBlank() || answer.value.isNotBlank()) Field(answer.value, { answer.value = it }, "Answer", "The answer", style = large)
                if (i.gist.isNotEmpty()) Field(gist.value, { gist.value = it }, "In short", ""); Field(tags.value, { tags.value = it }, "Tags", "Separate them with commas")
                if (i.older.isNotEmpty()) { var open by remember { mutableStateOf(false) }; Link(if (open) "Hide earlier words" else "Earlier words from another device") { open = !open }; if (open) i.older.sortedByDescending { it.at }.forEach { o -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Small("${mapOf("title" to "Title", "note" to "Note", "ask" to "Question")[o.f] ?: "Answer"}, ${dateOf(o.at)}"); T(o.v, own = true); Link("Use this again") { nav.store.edit(id) { when (o.f) { "title" -> copy(title = o.v); "note" -> copy(note = o.v); "ask" -> copy(ask = o.v); else -> copy(answer = o.v) } } } } } }
            }
            return@PaperPage
        }
        val stage: @Composable () -> Unit = {
            if (thought) Box(Modifier.fillMaxWidth().offset(y = (-12).dp).background(Color(0xFFFCFCFA)).drawBehind { corner(SHEETS[paper and 7], 62.dp.toPx()) }.padding(24.dp, 40.dp, 24.dp, 46.dp)) { CompositionLocalProvider(LocalLook provides lookAt(0f)) { Field(title.value, { title.value = it }, "Title", "", show = false, bare = true, style = type(38f, 660, height = 1.12f, own = true)) } }
            else if (titled) { val on = Color(Cover.ON[paper and 7]); val cut = Modifier.drawWithCache { val p = Rim.cut(size, density, 31); onDrawWithContent { drawContext.canvas.save(); drawContext.canvas.clipPath(p); drawContent(); drawContext.canvas.restore() } }
                Box(Modifier.fillMaxWidth().offset(y = (-12).dp).then(cut).background(SHEETS[paper and 7]).heightIn(min = if (tiny) 120.dp else maxOf(170.dp, high * .3f))) { ground?.let { Image(it, null, Modifier.matchParentSize(), Alignment.BottomCenter, ContentScale.Crop) }
                    CompositionLocalProvider(LocalLook provides lookAt(0f).copy(ink = on, ink2 = on, ink3 = on), DYE provides on) { Box(Modifier.padding(24.dp, 44.dp, 24.dp, if (tiny) 24.dp else 38.dp)) { Field(title.value, { title.value = it }, "Title", "Title", show = false, bare = true, style = type(if (low) 28f else if (tiny) 30f else 38f, 660, height = 1.08f, own = true)) } } } }
            else if (player != null) Player(nav, i, player) else Box(Modifier.fillMaxWidth().offset(y = (-12).dp).drawWithCache { val p = Rim.cut(size, density, 31); onDrawWithContent { drawContext.canvas.save(); drawContext.canvas.clipPath(p); drawContent(); drawContext.canvas.restore() } }.tap(openLabel(i), sink = 0.dp) { nav.open(i) }) { Cover(nav, i, 412.dp, Modifier.fillMaxWidth().then(if (low) Modifier.aspectRatio(1f, true) else Modifier.height(most)), align = if (tiny && known?.picture == true && known.pages == 0) BiasAlignment(0f, -.1f) else Alignment.TopCenter, bare = true) }
        }
        val what: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Row(Modifier.weight(1f, false).tap("Change the topic") { nav.scope.launch { moveIt(nav, i) } }.heightIn(min = 48.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { BirdSign(paper, if (i.still) Pose.FLAT else Pose.FLY, 26.dp); T(t?.name ?: "No topic", weight = 640, color = DYE.current, lines = 1) }
                Small("saved " + ago(i.at), Modifier.padding(start = 12.dp)) }
            if (!thought && !titled) Field(title.value, { title.value = it }, "Title", "Title", show = false, bare = true, style = type(if (low) 24f else if (tiny) 26f else 32f, 660, height = 1.12f, own = true))
            val facts = listOfNotNull(if (thought) null else if (i.url.isNotEmpty()) Kinds.placeOf(i.url).ifEmpty { Words.site(i.url) } else Kinds.NAMES[kind]!!.first.replaceFirstChar { it.uppercase() }, i.by.ifEmpty { null }, known?.pages?.takeIf { it > 0 }?.let { count(it, "page") }, known?.secs?.takeIf { it > 0 }?.let { Kinds.clockOf(it) }, known?.rows?.takeIf { it > 0 }?.let { count(it, "row") }, if ((known?.secs ?: 0.0) == 0.0 && (known?.pages ?: 0) == 0 && i.mins > 1) "about ${i.mins} minutes" else null).joinToString(" · "); if (facts.isNotEmpty()) Quiet(facts)
            if (thought) Field(note.value, { note.value = it }, "The rest of it", "Write on …")
            val place = Kinds.placeOf(i.url); if (player != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { if (player.timed) Btn("Mark this moment", Modifier.weight(1f), sign = "mark") { nav.mark(id, "t" + player.now().toInt()) }; if (i.url.isNotEmpty()) Btn(if (place.isNotEmpty()) "Open on $place" else "Open the web page", Modifier.weight(1f), sign = "out") { nav.outside(i) } } else if (!thought) Btn(openLabel(i), Modifier.fillMaxWidth(), Kind.MAIN) { nav.open(i) }
            Marks(nav, i) { w -> if (player != null) player.seek(w.drop(1).toDoubleOrNull() ?: 0.0) else nav.open(i, w) }
        }
        if (low && !thought) item("stage") { Row(Modifier.fillMaxWidth().padding(bottom = 18.dp)) { Box(Modifier.weight(if (player != null) 1.1f else .8f)) { stage() }; Column(Modifier.weight(1f).padding(start = 20.dp, end = 24.dp, top = 4.dp), Arrangement.spacedBy(8.dp)) { what() } } } else { item("stage") { stage() }; piece("what", 6.dp) { what() } }
        piece("over", 4.dp, 26.dp) { Over(paper, listOfNotNull(i.note.takeIf { !thought && it.isNotBlank() }, i.ask.ifBlank { null }), if (thought) "A question for next time?" else "Why do you keep it? What should it ask you next time?", turn) }
        piece("flight", 0.dp, 26.dp) { Flight(nav, i, m); FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { if (i.still) Btn("Let it return again", Modifier.weight(1f), sign = "today") { nav.store.edit(id) { copy(still = false, returnAt = System.currentTimeMillis() + Schedule.DAY) } } else { Btn("Revisit now", Modifier.weight(1f), sign = "eye") { nav.visit(listOf(id), true) }; Btn("Another day", Modifier.weight(1f), sign = "clock") { changeDay(nav, i) } } } }
        val near = nav.store.lib.kin(i, 3) { x -> (x.tags.map { "#" + it.lowercase() } + Words.keywords(x.title + " " + x.note + " " + x.gist, 9)).toSet() }
        if (near.isNotEmpty()) { piece("near", 6.dp, 10.dp) { Section("Goes well with") }; items(near.size, { "n" + near[it].id }) { k -> ThingRow(nav, near[k], k, nav.state(near[k])) { nav.go("item", near[k].id) } } }
    } }
}
/** What stands on the back, seen at the turned corner of the sheet. */
@Composable private fun Over(paper: Int, says: List<String>, empty: String, turn: () -> Unit) { val l = look; val sheet = SHEETS[paper and 7]; val back = Color(Rim.leaf(l.lamp, paper)); val dye = DYE.current
    Column(Modifier.fillMaxWidth().wide().tap("Turn it over", sink = 1.dp, onClick = turn).drawBehind { val s = 58.dp.toPx(); val w = size.width; val h = size.height; val p = Path().apply { moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h - s); lineTo(w - s, h); lineTo(0f, h); close() }; drawPath(p, back); drawPath(p, Brush.verticalGradient(listOf(Color(0xFF143438).copy(alpha = .06f), Color.Transparent), 0f, h * .6f))
        fun flap(d: Float, b: Brush) { drawPath(Path().apply { moveTo(w, h - s); lineTo(w - s, h); lineTo(w - s - d, h - s - d); close() }, b) }; flap(3.dp.toPx(), SolidColor(Color(0xFF081818).copy(alpha = .16f))); flap(0f, Brush.linearGradient(listOf(lerp(sheet, Color(0xFF10211F), .14f), sheet), Offset(w - s, h - s), Offset(w - s / 2, h - s / 2))) }
        .heightIn(min = 92.dp).padding(start = 24.dp, end = 84.dp, top = 18.dp, bottom = 20.dp), Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) { Small("On the back"); if (says.isEmpty()) T(empty, weight = 440, color = l.ink2) else says.forEachIndexed { k, w -> T(if (w.length > 150) w.take(150).substringBeforeLast(' ') + " …" else w, size = 19f, weight = if (k > 0) 620 else 540, color = if (k > 0) dye else l.ink, height = 1.36f) } } }
/** The flight of one memory: it sinks as time passes, every look lifts it, and each time it sinks more slowly. */
@Composable private fun Flight(nav: Desk, i: Item, m: Schedule.Memory) {
    val now = System.currentTimeMillis(); val l = look; val dye = DYE.current; val sheet = SHEETS[nav.paperOf(i) and 7]; val n = nav.daysTo(i)
    val words = if (i.still) "It stays here and does not return." else (if (m.visits > 0) "Seen ${count(m.visits, "time")}. " else "Not looked at yet. ") + if (n <= 0) "It is back today." else "It returns ${inDays(n, now + n * Schedule.DAY)}."
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { if (m.visits > 0) { val log = i.log.filter { it.answer > 0 }.sortedBy { it.at }; val end = max(m.due, now + Schedule.DAY / 2); val from = log[0].at
        Quiet("How clearly you probably know it")
        Canvas(Modifier.fillMaxWidth().height(104.dp).semantics { contentDescription = words }) { val side = 8.dp.toPx(); val base = size.height - 12.dp.toPx(); fun x(t: Long) = side * 2 + (sqrt((t - from).coerceAtLeast(0).toDouble() / (end - from)) * (size.width - 3 * side)).toFloat() // early looks lie days apart, later ones months: the root of time gives both room
            fun y(r: Double) = (10.dp.toPx() + (1 - max(.45, r)) / .55 * (base - 14.dp.toPx())).toFloat()
            drawRect(l.crease, Offset(side, base), Size(size.width - 2 * side, 1.5.dp.toPx()))
            fun curve(k: Int, a: Long, b: Long): Path { val s = Schedule.memory(i.id, i.at, log.take(k + 1)).s; return Path().apply { for (q in 0..30) { val t = a + (b - a) * q / 30; val yy = y(Schedule.recall((t - log[k].at).toDouble() / Schedule.DAY, s)); if (q == 0) moveTo(x(t), yy) else lineTo(x(t), yy) } } }
            log.indices.forEach { k -> drawPath(curve(k, log[k].at, log.getOrNull(k + 1)?.at ?: now), dye, style = Stroke(3.dp.toPx(), join = StrokeJoin.Bevel)) }
            if (!i.still && end > now) { drawPath(curve(log.lastIndex, now, end), dye.copy(alpha = .75f), style = Stroke(3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 7.dp.toPx())))); drawRect(l.crease, Offset(x(end) - .75.dp.toPx(), 6.dp.toPx()), Size(1.5.dp.toPx(), base - 6.dp.toPx())) }
            val s = 6.5.dp.toPx(); log.forEach { v -> val a = x(v.at); val b = 10.dp.toPx(); drawPath(Path().apply { moveTo(a - s, b); lineTo(a, b - s); lineTo(a + s, b); lineTo(a, b + s); close() }, sheet) } }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Small("first look " + dateOf(log[0].at)); if (!i.still) Small(if (n <= 0) "back today" else "back " + dateOf(now + n * Schedule.DAY)) } }; Quiet(words) }
}
private suspend fun moveIt(nav: Desk, i: Item) { val to = nav.choose("Topic", nav.store.lib.shownTopics.map { Option(it.name, it.id, bird = it.paper, on = it.id == i.topic) } + Option("New topic", "", "plus")) ?: return; if (to.isEmpty()) nav.sheet("New topic") { close -> var n by remember { mutableStateOf("") }; Field(n, { n = it.take(80) }, "Name", "What it is about", single = true); Btn("Make it", Modifier.fillMaxWidth(), Kind.MAIN, enabled = n.isNotBlank()) { val t = nav.store.addTopic(n); nav.store.edit(i.id) { copy(topic = t.id) }; close() } } else nav.store.edit(i.id) { copy(topic = to) } }
/** The bird is set down on the ridge of the day on which it shall return. */
private fun changeDay(nav: Nav, i: Item) = nav.sheet("When should it come back?") { close -> var back by remember { mutableIntStateOf(1) }; var on by remember { mutableLongStateOf(0L) }; val paper = nav.paperOf(i)
    Dyed(paper) { Days(back, on, paper, nav.still, if (ROOM.current.low) 112.dp else 142.dp) { n -> if (n < 0) nav.pickDay(on) { on = it; back = -1 } else { back = n; nav.play("tap"); nav.feel() } }
        Btn("Let it fly", Modifier.fillMaxWidth(), Kind.MAIN) { close(); if (back == 0) nav.store.edit(i.id) { copy(still = true) } else { val now = System.currentTimeMillis(); val at = if (back < 0) on else now + back * Schedule.DAY; val n = (Schedule.dayOf(at, Store.zone) - Schedule.dayOf(now, Store.zone)).toInt(); nav.store.edit(i.id) { copy(still = false, returnAt = at) }; nav.play("hazy"); nav.feel(); nav.say("Comes back ${inDays(n, at)}.") { nav.store.edit(i.id) { copy(still = i.still, returnAt = i.returnAt) } } } }
        if (nav.daysTo(i) > 0) Btn("Already today", kind = Kind.TEXT) { close(); nav.store.edit(i.id) { copy(still = false, returnAt = System.currentTimeMillis()) } } } }
private suspend fun more(nav: Nav, i: Item) {
    when (nav.choose("This thing", listOfNotNull(Option("Share it", "share", "out"), if (i.url.isNotEmpty()) Option("Copy the address", "copy", "link") else null, Option("Move to another topic", "move", "move"), if (i.kind == "link") Option("Fetch it again", "again", "sync", "Title, picture and text of the page.") else null, Option("Delete", "drop", "trash", "It stays in Recently deleted for 30 days.", bad = true)))) {
        "share" -> nav.share(i); "copy" -> { nav.copy(i.url); nav.say("Copied.") }; "move" -> moveIt(nav, i); "again" -> { nav.looks.forget(i.id); nav.looks.gather(i); nav.say("Done.") }
        "drop" -> { nav.store.edit(i.id) { copy(del = System.currentTimeMillis()) }; nav.back(); nav.say("Deleted.") { nav.store.edit(i.id) { copy(del = 0) } } } else -> Unit }
}
