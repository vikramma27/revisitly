package com.revisitly.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.revisitly.app.core.*
import kotlinx.coroutines.launch

@Composable fun LibraryPage(nav: Nav) {
    val lib = nav.store.lib; val topics = remember(lib) { lib.shownTopics }; val all = remember(lib) { lib.shown }; val by = remember(lib) { all.groupBy { it.topic } }; val due = remember(lib) { all.filter { !it.still && daysTo(it) <= 0 }.groupingBy { it.topic }.eachCount() }
    val fresh = all.count(::unread); val kept = all.count { it.still }; val loose = all.count { nav.store.topic(it.topic) == null }
    PaperPage(nav, VERMILION, 214.dp, { H("Library"); Spacer(Modifier.height(10.dp)); Lead(if (all.isNotEmpty()) "${count(all.size, "thing")} in ${count(topics.size, "topic")}." else "Topics hold what belongs together.") }) {
        items(topics.size, { topics[it].id }) { k -> val t = topics[k]; val n = by[t.id]?.size ?: 0; val d = due[t.id] ?: 0
            Row(Modifier.padding(horizontal = 14.dp).animateItem().fillMaxWidth().tap(sink = 1.dp) { nav.go("topic", t.id) }.padding(horizontal = 10.dp, vertical = 11.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                BirdSign(t.paper, if (d > 0) Pose.SIT else Pose.FLY, 52.dp); Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { T(t.name, size = 25f, weight = 620, cut = true, lines = 2, height = 1.12f); Small(if (n == 0) "empty" else count(n, "thing") + if (d > 0) " · $d back" else "") }; Sign("next", 20.dp, look.ink3) } }
        piece("new", 10.dp) { Btn("New topic", Modifier.fillMaxWidth(), sign = "plus") { nav.editTopic(null) } }
        if (all.isNotEmpty()) piece("across", 14.dp, 14.dp) { Section("Across all topics", Modifier.padding(start = 10.dp))
            Column { @Composable fun row(id: String, sign: String, name: String, n: Int) = Row(Modifier.fillMaxWidth().tap(sink = 1.dp) { nav.go("topic", id) }.heightIn(min = 54.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Sign(sign, color = look.ink2); T(name, Modifier.weight(1f), weight = 560); T("$n", color = look.ink2); Sign("next", 20.dp, look.ink3) }
                row("all", "library", "Everything", all.size); if (fresh > 0) row("unread", "eye", "Not opened yet", fresh); if (kept > 0) row("still", "still", "Only kept", kept); if (loose > 0) row("loose", "file", "Without a topic", loose) } }
    }
}

private val ORDERS = listOf("new" to "Newest first", "due" to "Next to return", "az" to "By name")
@Composable fun TopicPage(nav: Nav, id: String) {
    val special = mapOf("all" to "Everything", "unread" to "Not opened yet", "still" to "Only kept", "loose" to "Without a topic")[id]; val lib = nav.store.lib; val t = nav.store.topic(id)
    if (special == null && t == null) { if (HERE.current) LaunchedEffect(Unit) { nav.back() }; return }
    val its = remember(lib, nav.order) { lib.shown.filter { when (id) { "all" -> true; "unread" -> unread(it); "still" -> it.still; "loose" -> nav.store.topic(it.topic) == null; else -> it.topic == id } }.let { l -> when (nav.order) { "due" -> l.sortedWith(compareBy({ it.still }, { it.memory.due })); "az" -> l.sortedBy { nameOf(it).lowercase() }; else -> l } } }
    if (HERE.current) LaunchedEffect(its) { nav.world.focus(if (special != null) null else its.map { it.id }.toSet()) }
    PaperPage(nav, SHEETS[t?.paper ?: 7], 214.dp, { Tools(nav, "library", t?.let { "Change this topic" }, "edit") { nav.editTopic(t) }; Spacer(Modifier.height(4.dp)); H(special ?: t!!.name, size = 40f); Spacer(Modifier.height(8.dp)); Lead(if (its.isEmpty()) "Nothing here yet." else count(its.size, "thing") + ".") }) {
        piece("do") {
            val go = its.filter { !it.still }.take(40).map { it.id }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { if (go.isNotEmpty()) Btn("Revisit all now", Modifier.weight(1.5f), Kind.MAIN, "eye") { nav.visit(go, true) }; if (t != null) Btn(if (its.isEmpty()) "Save the first thing" else "Add", Modifier.weight(1f), if (its.isEmpty()) Kind.MAIN else Kind.PLAIN, "plus") { nav.catchIt(topic = id) } }
            if (its.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { ORDERS.forEach { (k, n) -> Chip(n, nav.order == k) { nav.order = k } } }
        }
        items(its.size, { its[it].id }) { k -> Box(Modifier.padding(horizontal = 14.dp).animateItem()) { ItemLine(nav, its[k], stateOf(its[k]), alone = special == null, first = k == 0) } }
    }
}

/** A new topic, or an old one's name and paper. */
fun Nav.editTopic(t: Topic?, then: (Topic) -> Unit = { go("topic", it.id) }) = sheet(if (t != null) "This topic" else "New topic") { close ->
    var name by remember { mutableStateOf(t?.name ?: "") }; var paper by remember { mutableIntStateOf(t?.paper ?: store.freePaper()) }; val focus = remember { FocusRequester() }
    val save = { val n = name.trim(); if (n.isEmpty()) focus.requestFocus() else { close(); if (t != null) store.editTopic(t.id) { copy(name = n.take(80), paper = paper) } else then(store.addTopic(n, paper)) } }
    if (t == null) LaunchedEffect(Unit) { focus.requestFocus() }
    Field(name, { name = it.take(80) }, "Name", "For example: Piping stress", single = true, focus = focus, dye = look.dye(paper), keys = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), done = KeyboardActions { save() })
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Section("Paper"); for (r in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (k in r * 4 until r * 4 + 4) Box(Modifier.weight(1f).tap(role = Role.RadioButton) { paper = k; feel() }.semantics { contentDescription = PAPERS[k]; selected = paper == k }.background(look.well).then(if (paper == k) Modifier.border(2.5.dp, look.ink) else Modifier).height(72.dp), Alignment.Center) { BirdSign(k, if (paper == k) Pose.FLY else Pose.SIT, 40.dp) } } }
    Btn(if (t != null) "Done" else "Make it", Modifier.fillMaxWidth(), Kind.MAIN, onClick = save)
    if (t != null) Btn("Delete this topic", kind = Kind.TEXT, sign = "trash", bad = true) { close(); scope.launch { dropTopic(t) } }
}
private suspend fun Nav.dropTopic(t: Topic) {
    val n = store.lib.inTopic(t.id).size; var to: String? = null
    if (n > 0) { to = choose("Delete “${t.name}”?", store.lib.shownTopics.filter { it.id != t.id }.take(8).map { Option("Move everything to ${it.name}", it.id, bird = it.paper) } + Option("Delete it with ${count(n, "thing")}", "", "trash", "You can bring them back for 30 days.", bad = true)) ?: return }
    val undo = store.dropTopic(t.id, to?.ifEmpty { null }); if (route.name == "topic" && route.arg == t.id) back(); say("“${t.name}” is gone.", undo = undo)
}
