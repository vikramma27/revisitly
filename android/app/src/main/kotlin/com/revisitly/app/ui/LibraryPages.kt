package com.revisitly.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import com.revisitly.app.core.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.sqrt
import kotlin.math.tan

fun unread(i: Item) = i.kind != "note" && i.opened == 0L
/** A topic as a strip of folded paper: every pleat is one thing. The pleat under the finger opens. */
@Composable private fun Strip(nav: Nav, items: List<Item>, paper: Int) {
    var open by remember { mutableIntStateOf(-1) }; val state = rememberLazyListState()
    LazyRow(Modifier.fillMaxWidth().wide().height(168.dp).pointerInput(items.size) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); val p = e.changes.first(); open = if (p.pressed) state.layoutInfo.visibleItemsInfo.find { p.position.x.toInt() - 24.dp.roundToPx() in it.offset..it.offset + it.size }?.index ?: -1 else -1 } } }, state, PaddingValues(horizontal = 24.dp)) {
        items(minOf(items.size, 14), { items[it].id }) { k -> val i = items[k]; val on = open == k; val w by animateDpAsState(if (on) 132.dp else 104.dp, tween(if (nav.still) 1 else 260, easing = OUT), label = "pleat"); val flat by animateFloatAsState(if (on) 1f else 0f, tween(if (nav.still) 1 else 260), label = "flat"); val even = k % 2 == 1
            // Leaning up and down in turn, one side in the light and one in the shade: that is all a leporello is.
            Box(Modifier.width(w).height(168.dp).padding(top = 14.dp, bottom = 22.dp).drawWithContent { val lean = (if (even) -1 else 1) * (1 - flat) * tan(7 * Math.PI / 180).toFloat(); drawContext.canvas.save(); val m = Matrix(); m.translate(0f, -lean * size.width / 2); m.values[Matrix.SkewY] = lean; drawContext.canvas.concat(m); drawRect(Brush.verticalGradient(listOf(Color(0xFF081818).copy(alpha = .20f), Color.Transparent), size.height, size.height + 11.dp.toPx()), Offset(0f, size.height), Size(size.width, 11.dp.toPx())); drawContent()
                val dark = Color(0xFF081818); drawRect(Brush.horizontalGradient(if (even) listOf(dark.copy(alpha = .24f * (1 - flat)), Color.White.copy(alpha = .14f * (1 - flat))) else listOf(Color.White.copy(alpha = .12f * (1 - flat)), dark.copy(alpha = .30f * (1 - flat))))); drawContext.canvas.restore() }.tap(nameOf(i), sink = 0.dp) { nav.go("item", i.id) }.semantics { contentDescription = nameOf(i) }) { Cover(nav, i, 132.dp, Modifier.fillMaxSize(), ContentScale.FillBounds, least = .1) } }
    }
}

@Composable fun LibraryPage(nav: Nav) {
    val lib = nav.store.lib; val topics = lib.shownTopics; val all = lib.shown; val fresh = all.count(::unread); val kept = all.count { it.still }; val loose = all.count { nav.store.topic(it.topic) == null }
    PaperPage(nav, 206.dp, Edge(seed = 11), { H("Library", size = big(48f)); Spacer(Modifier.height(8.dp)); Lead(if (all.isEmpty()) "Topics hold what belongs together." else "${count(all.size, "thing")} in ${count(topics.size, "topic")}.") }) {
        items(topics.size, { topics[it].id }) { k -> val t = topics[k]; val its = lib.inTopic(t.id); val due = its.count { !it.still && nav.daysTo(it) <= 0 }
            Dyed(t.paper) { Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 12.dp)) { val large = LocalDensity.current.fontScale > 1.15f; val head = Modifier.fillMaxWidth().tap(sink = 1.dp) { nav.go("topic", t.id) }.heightIn(min = 48.dp); val says = (if (its.isEmpty()) "empty" else count(its.size, "thing") + if (due > 0) ", ${if (due == 1) "one is" else "$due are"} back today" else "") + if (t.until > System.currentTimeMillis()) " · ready by " + dateOf(t.until) else ""
                if (large) Column(head, Arrangement.Center) { H(t.name, size = 27f, own = true); Small(says) } else Row(head, Arrangement.SpaceBetween, Alignment.CenterVertically) { H(t.name, Modifier.weight(1f, false), 27f, own = true); Small(says, Modifier.padding(start = 14.dp)) }
                if (its.isEmpty()) Link("Save the first thing here") { nav.save(topic = t.id) } else Strip(nav, its, t.paper) } } }
        piece("new", 4.dp, 28.dp) { Btn("New topic", Modifier.fillMaxWidth(), sign = "plus") { nav.scope.launch { editTopic(nav, null) } } }
        if (all.isNotEmpty()) { piece("across", bottom = 10.dp) { Section("Across all topics") }; item("lines") { Column { val rows = listOfNotNull(Triple("all", "library" to "Everything", all.size), Triple("unread", "eye" to "Not opened yet", fresh).takeIf { fresh > 0 }, Triple("still", "still" to "Only kept, does not return", kept).takeIf { kept > 0 }, Triple("loose", "move" to "Without a topic", loose).takeIf { loose > 0 }); rows.forEachIndexed { k, (to, w, n) -> Line(w.second, null, k, lead = { Sign(w.first, color = look.ink2) }, tail = { T("$n", color = look.ink2) }, weight = 560) { nav.go("topic", to) } } } } }
    }
}

private val SPECIAL = mapOf<String, Pair<String, Nav.(Item) -> Boolean>>("all" to ("Everything" to { true }), "unread" to ("Not opened yet" to { unread(it) }), "still" to ("Only kept" to { it.still }), "loose" to ("Without a topic" to { store.topic(it.topic) == null }))
@Composable fun TopicPage(nav: Nav, id: String) {
    val lib = nav.store.lib; val t = nav.store.topic(id); val sp = SPECIAL[id]; val here = COMING.current.here; if (t == null && sp == null) { if (here) LaunchedEffect(Unit) { nav.back() }; return }
    val list = remember(lib, nav.order, id) { val l = lib.shown.filter { i -> if (sp != null) sp.second(nav, i) else i.topic == id }; when (nav.order) { "due" -> l.sortedWith(compareBy({ it.still }, { stateOf(it, lib.untilOf(it)).due })); "az" -> l.sortedBy { nameOf(it).lowercase() }; else -> l } }; val go = list.filter { !it.still }
    if (here) LaunchedEffect(list.size) { nav.world.focus(if (sp == null) list.map { it.id } else null) }
    Dyed(t?.paper ?: 7) { PaperPage(nav, 232.dp, Edge(seed = 17 + (t?.paper ?: 7), back = t?.paper ?: -1), { H(sp?.first ?: t!!.name, size = big(if (sp == null) 44f else 48f), own = sp == null); Spacer(Modifier.height(8.dp)); Lead((if (list.isEmpty()) "Nothing here yet." else count(list.size, "thing") + ".") + if (t != null && t.until > System.currentTimeMillis()) " Ready by ${dateOf(t.until)}." else "") }, tools = { Tools(nav, "library", if (t != null) "Change this topic" else null, "edit") { nav.scope.launch { editTopic(nav, t) } } }) {
        piece("do") { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { if (go.isNotEmpty()) Btn("Revisit all", Modifier.weight(1f), Kind.MAIN) { nav.visit(go.take(40).map { it.id }, true) }; if (t != null) Btn(if (list.isEmpty()) "Save the first thing" else "Add", Modifier.weight(if (list.isEmpty()) 1f else .7f), if (list.isEmpty()) Kind.MAIN else Kind.PLAIN, "plus") { nav.save(topic = id) } }
            if (list.size > 1) Row(Modifier.wide().horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) { listOf("new" to "Newest first", "due" to "Next to return", "az" to "By name").forEach { (k, n) -> Chip(n, nav.order == k) { nav.order = k } } } }
        items(list.size, { list[it].id }) { k -> ThingRow(nav, list[k], k, nav.state(list[k]), sp == null) { nav.go("item", list[k].id) } }
    } }
}
suspend fun editTopic(nav: Desk, t: Topic?) {
    nav.sheet(if (t == null) "New topic" else "Topic") { close -> var name by remember { mutableStateOf(t?.name ?: "") }; var paper by remember { mutableIntStateOf(t?.paper ?: nav.store.freePaper()) }; var until by remember { mutableLongStateOf(t?.until ?: 0) }
        Dyed(paper) { Field(name, { name = it.take(80) }, "Name", "What it is about", single = true, keys = KeyboardOptions(imeAction = ImeAction.Done))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Section("Paper"); Column(Modifier.wide()) { for (r in 0..1) Row(Modifier.fillMaxWidth()) { for (q in 0..3) { val p = r * 4 + q; val l = look; val on = p == paper; val d = l.dye(p); Box(Modifier.weight(1f).height(72.dp).fold(p, l.night).tap(PAPERS[p], Role.RadioButton) { paper = p; nav.feel() }.semantics { selected = on; contentDescription = PAPERS[p] }.drawWithContent { drawContent(); if (on) drawRect(d, Offset(0f, size.height - 4.dp.toPx())) }, Alignment.Center) { BirdSign(p, Pose.FLY, 40.dp) } } } } }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Section("Ready by (an exam, a trip, a talk)"); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(if (until > System.currentTimeMillis()) dateOf(until) else "Choose a day", until > 0, false) { nav.pickDay(until) { until = it } }; if (until > 0) Chip("No day", false, false) { until = 0 } }; Small("Until then everything in it returns more often.") }
            Btn(if (t == null) "Make it" else "Done", Modifier.fillMaxWidth(), Kind.MAIN, enabled = name.isNotBlank()) { if (t == null) { val n = nav.store.addTopic(name, paper); if (until > 0) nav.store.editTopic(n.id) { copy(until = until) }; close(); (nav as? Nav)?.go("topic", n.id) } else { nav.store.editTopic(t.id) { copy(name = name.trim(), paper = paper, until = until) }; close() } }
            if (t != null) Btn("Delete this topic", kind = Kind.TEXT, bad = true) { close(); nav.scope.launch { dropTopic(nav, t) } } }
    }
}
private suspend fun dropTopic(nav: Desk, t: Topic) {
    val mine = nav.store.lib.inTopic(t.id).size; val others = nav.store.lib.shownTopics.filter { it.id != t.id }; val to = if (mine == 0) "drop" else nav.choose("Delete ${t.name}", others.map { Option("Move everything to ${it.name}", it.id, bird = it.paper) } + Option("Delete it with ${count(mine, "thing")}", "drop", "trash", "They stay in Recently deleted for 30 days.", bad = true)) ?: return
    val back = nav.store.dropTopic(t.id, to.takeIf { it != "drop" }); (nav as? Nav)?.go("library"); nav.say("Deleted.", undo = back)
}

@Composable fun SearchPage(nav: Nav) {
    var q by rememberSaveableText(); var only by remember { mutableStateOf("") }; val lib = nav.store.lib; var inside by remember { mutableStateOf<Map<String, String>?>(null) }; var done by remember { mutableStateOf("") }; var hits by remember { mutableStateOf<List<Item>>(emptyList()) }; val here = COMING.current.here
    // What is written inside files and kept pages is searched as well. It is read once, when somebody searches, and let go with the page.
    LaunchedEffect(q.isNotBlank()) { if (q.isNotBlank() && inside == null) inside = withContext(Dispatchers.IO) { val all = HashMap<String, String>(); var sum = 0; for (i in lib.shown) { ensureActive(); nav.looks.bag(i.id)?.let { sum += it.length; all[i.id] = if (sum < 20_000_000) it else "" } }; all } }
    val wish = remember(q) { if (q.isBlank()) null else Words.wish(q) }; val text = wish?.q ?: q.trim()
    LaunchedEffect(q, only, lib, inside) { if (q.isNotBlank()) delay(120); hits = withContext(Dispatchers.Default) { val kind = only.ifEmpty { wish?.kind.orEmpty() }; val keep = { i: Item -> val s = Kinds.sort(i); (kind.isEmpty() || s == kind || kind == "page" && s == "text") && (wish == null || wish.to == 0L || i.at >= wish.from && i.at < wish.to) }; val name = { id: String -> lib.topics[id]?.name.orEmpty() }
        if (q.isBlank() && only.isEmpty()) emptyList() else if (text.isNotEmpty()) { val bag = { id: String -> inside?.get(id)?.ifEmpty { nav.looks.bag(id) } }; /* a very large library is not held in memory: the rest is read again each time */ val a = Words.search(text, lib.shown, name, null, keep, bag); if (wish == null || only.isNotEmpty()) a else (a + Words.search(q, lib.shown, name, bag = bag)).distinctBy { it.id } } else lib.shown.filter(keep) }; if (inside != null || q.isBlank()) done = "$only $q"; if (here) nav.world.focus(if (q.isBlank() && only.isEmpty()) null else hits.map { it.id }) }
    val kinds = remember(lib) { lib.shown.map { Kinds.sort(it) }.distinct().sorted() }
    // Held sideways there is room for the field above the keyboard, but not for a heading as well.
    val low = ROOM.current.low; val wide = ROOM.current.wide; val state = rememberLazyListState(); val keys = WindowInsets.ime; val bar = WindowInsets.statusBars; val u = LocalDensity.current; var rolled by remember { mutableStateOf(false) }
    // The keyboard takes half of the screen. So the heading goes as soon as something is written, and what was found has room. The ridge stays: the birds that match sit on it.
    val high = screenHeight(); val tight = low || !wide && high < 620.dp
    LaunchedEffect(q.isBlank(), low, wide, tight) { if (wide && !low) return@LaunchedEffect; if (q.isBlank()) { if (rolled) { rolled = false; if (nav.still) state.scrollToItem(0) else state.animateScrollToItem(0) }; return@LaunchedEffect }
        val seen = { key: String -> state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } }; val usual = { seen("sky")?.let { it.offset + it.size - bar.getTop(u) - with(u) { 58.dp.toPx() } } ?: 0f }
        suspend fun roll(by: Float, ms: Int): Float = if (nav.still) state.scrollBy(by) else state.animateScrollBy(by, tween(ms, easing = OUT))
        if (!tight) { snapshotFlow { keys.getBottom(u) > 0 }.first { it }; val by = usual(); if (by > 0) { rolled = true; roll(by, 520) }; return@LaunchedEffect }
        // On the smallest phones, and held sideways, the ridge goes too: the field stands right below the clock, and a result fits above the keyboard. With the keyboard gone the ridge is back, unless somebody has moved the page meanwhile.
        val spot = { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }; var back = 0f; var left = spot()
        snapshotFlow { keys.getBottom(u) > 0 }.distinctUntilChanged().collectLatest { up ->
            if (up) { val keep = if (low) 0f else maxOf(0f, usual()); var gone = 0f; repeat(2) { val by = (seen("ask")?.offset ?: 0) - bar.getTop(u).toFloat(); if (by > 1) { rolled = true; gone += roll(by, 240) } }; back = keep - gone; left = spot() }
            else if (back < 0 && spot() == left) { val by = back; back = 0f; roll(by, 240) } } }
    PaperPage(nav, if (low) 62.dp else 176.dp, Edge(if (low) 40.dp else 100.dp, 23), { if (!low) H("Search", size = 48f) }, state, words = !low, perch = if (q.isBlank() && only.isEmpty()) emptyList() else hits.take(5).map { it.id }, places = 5, seat = 54.dp) { // what matches comes and sits down on the paper
        piece("ask", bottom = 2.dp) { Column { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Sign("search"); Field(q, { q = it }, "Search", "Try “PDF from May”", Modifier.weight(1f), show = false, single = true, style = type(21f), keys = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search)); if (q.isNotEmpty()) Round("close", "Clear") { q = "" } }
            // While somebody writes, the kinds step aside for what was found, unless one of them is chosen. They come back with the keyboard gone.
            val writing by remember { derivedStateOf { keys.getBottom(u) > 0 } }; val air by animateFloatAsState(if (tight && writing && q.isNotBlank()) 0f else 1f, tween(if (nav.still) 0 else 240), label = "air"); Spacer(Modifier.height((4 + 12 * air).dp))
            AnimatedVisibility(kinds.size > 1 && (!writing || q.isBlank() || only.isNotEmpty() || wide && !low), Modifier.wide(), enter = expandVertically(tween(if (nav.still) 0 else 240)) + fadeIn(tween(240)), exit = shrinkVertically(tween(if (nav.still) 0 else 240)) + fadeOut(tween(160))) { Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp)) { kinds.forEach { k -> Chip(Kinds.NAMES[k]!!.second.replaceFirstChar { it.uppercase() }, only == k) { only = if (only == k) "" else k } } } }
            val odd = wish != null && (wish.kind.isNotEmpty() || wish.to > 0); val told = if (q.isBlank() && only.isEmpty()) "Everything is searched: titles, your notes, and what is written inside PDFs, documents, tables, pictures and kept pages." else (if (hits.isNotEmpty()) count(hits.size, "match", "matches") + "." else if (done != "$only $q") "Looking …" else if (odd) "Nothing found:" else "No match. Try fewer or other words.") + if (odd && wish != null) " " + listOfNotNull(Kinds.NAMES[wish.kind]?.second, if (wish.to > 0) "saved ${dateOf(wish.from)} to ${dateOf(wish.to - 1)}" else null).joinToString(", ").replaceFirstChar { it.uppercase() } + (if (wish.q.isNotEmpty()) ", about “${wish.q}”" else "") + "." else ""
            Quiet(told, Modifier.semantics { liveRegion = LiveRegionMode.Polite }); Spacer(Modifier.height((18 * air).dp)) } }
        if (q.isBlank() && only.isEmpty() && lib.shown.isNotEmpty()) { piece("when", 6.dp, 26.dp) { Months(lib) { q = it } }; piece("last", 0.dp, 10.dp) { Section("Saved last"); Strip(nav, lib.shown, 7) } }
        items(minOf(hits.size, 80), { hits[it].id }) { k -> val i = hits[k]; val place by produceState<String?>(null, i.id, text, inside != null) { value = if (inside?.containsKey(i.id) != true) null else { delay(150); withContext(Dispatchers.IO) { val w = text.lowercase().split(Regex("\\s+")).firstOrNull().orEmpty(); if (w.isEmpty() || w in (i.title + i.note).lowercase()) null else nav.looks.around(i.id, w)?.let { "… " + it.replace(Regex("\\s+"), " ").trim() + " …" } } } }; ThingRow(nav, i, k, place ?: nav.state(i)) { nav.go("item", i.id) } }
        if (q.isNotBlank() && !low && !wide && hits.size < 9) item("room") { Spacer(Modifier.height(88.dp * (9 - hits.size))) } // also a short list can be pushed up, and does not jump when a letter more leaves fewer
    }
}
/** People remember roughly when it was: the months they saved in, as a mountain range. A touch asks for that month. */
@Composable private fun Months(lib: Library, ask: (String) -> Unit) {
    class M(val k: Int, val n: Int, val paper: Int); val l = look
    val all = remember(lib) { val zone = ZoneId.systemDefault(); val by = lib.shown.groupBy { i -> Instant.ofEpochMilli(i.at).atZone(zone).let { it.year * 12 + it.monthValue - 1 } }; val last = LocalDate.now().let { it.year * 12 + it.monthValue - 1 }; val first = maxOf(last - 11, by.keys.min()); (first..last).map { k -> val its = by[k].orEmpty(); M(k, its.size, its.groupingBy { lib.topics[it.topic]?.paper ?: 7 }.eachCount().maxByOrNull { it.value }?.key ?: 7) } }; if (all.size < 2) return
    val most = all.maxOf { it.n }; val many = all.size > 7; val year = LocalDate.now().year; Section("When was it, roughly?")
    Box(Modifier.fillMaxWidth().height(138.dp)) {
        Canvas(Modifier.fillMaxWidth().height(104.dp)) { val step = size.width / all.size; val over = step * if (many) .44f else .07f
            for (odd in 0..1) all.forEachIndexed { n, m -> if (n % 2 != odd) return@forEachIndexed; val h = (if (m.n > 0) 26 + 74 * sqrt(m.n / most.toFloat()) else 9f).dp.toPx(); val x = (step * n - over).coerceAtLeast(0f); val w = (step * (n + 1) + over).coerceAtMost(size.width) - x; val y = size.height - h; val b = size.height; val sheet = SHEETS[m.paper and 7]
                fun part(c: Color, vararg p: Float) = drawPath(Path().apply { for (i in p.indices step 2) if (i == 0) moveTo(p[0], p[1]) else lineTo(p[i], p[i + 1]); close() }, c)
                part(if (m.n > 0) lerp(sheet, Color.White, .2f) else l.press, x, y + h * .64f, x + w * .46f, y, x + w * .46f, b, x, b); part(if (m.n > 0) lerp(sheet, Color(0xFF10211F), .16f) else l.line, x + w * .46f, y, x + w, y + h * .72f, x + w, b, x + w * .46f, b) } }
        Row(Modifier.fillMaxSize()) { all.forEach { m -> val name = Month.of(m.k % 12 + 1).getDisplayName(TextStyle.FULL, Locale.ENGLISH); val y = m.k / 12; Box(Modifier.weight(1f).fillMaxHeight().tap("Show them", enabled = m.n > 0, sink = 0.dp) { ask("from $name" + if (y != year) " $y" else "") }.semantics(mergeDescendants = true) { contentDescription = "$name, ${count(m.n, "thing")}" }, Alignment.BottomCenter) { T(name.take(if (many) 1 else 3), Modifier.clearAndSetSemantics { }, 15f, 560, l.ink2, lines = 1) } } }
    }
}
@Composable private fun rememberSaveableText() = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
