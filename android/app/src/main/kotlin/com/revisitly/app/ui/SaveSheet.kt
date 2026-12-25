package com.revisitly.app.ui

import android.Manifest
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as Drawing
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.*
import androidx.core.content.FileProvider
import com.revisitly.app.core.*
import com.revisitly.app.data.Looks
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** A file on its way into the library: a copy of its own, so that it cannot vanish while somebody writes. */
class Draft(val file: File, val name: String) { val bare = name.replace(Regex("\\.\\w{1,5}$"), "") }
fun Desk.drafts() = File(activity.cacheDir, "coming").apply { mkdirs() }
suspend fun Desk.draft(u: Uri): Draft? = withContext(Dispatchers.IO) { runCatching { val f = File(drafts(), newId()); activity.contentResolver.openInputStream(u)!!.use { i -> f.outputStream().use { i.copyTo(it) } }; var n = store.nameOf(u); if (Kinds.endOf(n).isEmpty()) android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(activity.contentResolver.getType(u))?.let { n = "$n.$it" }; Draft(f, n) }.getOrNull() }
private val NAMELESS = Regex("^(image|img|dsc|pxl|screenshot|vid|recording)?[-_ \\d]*$", RegexOption.IGNORE_CASE)

/** Makes the thing and keeps its file. [l]: what was already found out about it. */
suspend fun Desk.keep(raw: String, d: Draft?, title: String, note: String, topic: String, due: Long = 0, still: Boolean = false, l: Looks.Found? = null): Item {
    val now = System.currentTimeMillis(); val id = newId(now); val s = Words.shared(raw.trim())
    val i = if (d != null) { withContext(Dispatchers.IO) { val to = store.thing(id); if (!d.file.renameTo(to)) { d.file.copyTo(to, true); d.file.delete() } }; Item(id, now, topic, kind = "file", title = title.trim().ifBlank { d.bare }, file = d.name, note = note.trim(), returnAt = due, still = still) }
        else if (s.url.isNotEmpty()) Item(id, now, topic, kind = "link", url = s.url, title = title.trim().ifBlank { l?.known?.title.orEmpty().ifBlank { Words.titleFrom(s.url) } }, note = note.trim(), returnAt = due, still = still)
        else { val t = raw.trim(); val first = t.lineSequence().first(); val long = first.length > 90; val more = long || t.length > first.length; Item(id, now, topic, kind = "note", title = if (long) first.take(84).substringBeforeLast(' ', first.take(84)) + " …" else first, note = if (more) t + (if (note.isNotBlank()) "\n\n" + note.trim() else "") else note.trim(), returnAt = due, still = still) }
    store.addItem(i); if (l != null) looks.adopt(id, l) else if (i.kind != "note") app.scope.launch { looks.gather(i) }; return i
}

/** Saving in seconds: paste, write, choose, photograph or record it. The topic is guessed, the cover forms while you look, the page folds and flies. */
fun Desk.save(text: String = "", title: String = "", note: String = "", topic: String = "", uris: List<Uri> = emptyList(), onClose: () -> Unit = {}) { if (sheets.any { it.title == "Save" }) return; lateinit var s: Sheet; s = sheet("Save", onClose, true) { Catch(this@save, s, text, title, note, topic, uris) } }

@Composable private fun ColumnScope.Catch(desk: Desk, sheet: Sheet, text0: String, title0: String, note0: String, topic0: String, uris: List<Uri>) {
    val store = desk.store; val scope = rememberCoroutineScope(); val ctx = desk.activity
    var text by remember { mutableStateOf(text0) }; var title by remember { mutableStateOf(title0) }; var mine by remember { mutableStateOf(title0.isNotBlank()) }; var note by remember { mutableStateOf(note0) }; var topic by remember { mutableStateOf(topic0) }; var byHand by remember { mutableStateOf(topic0.isNotEmpty()) }
    var back by remember { mutableIntStateOf(1) }; var on by remember { mutableLongStateOf(0L) }; var files by remember { mutableStateOf<List<Draft>>(emptyList()) }; var found by remember { mutableStateOf<Looks.Found?>(null) }; var busy by remember { mutableStateOf(false) }; var naming by remember { mutableStateOf<String?>(null) }; var secs by remember { mutableIntStateOf(-1) }; val focus = remember { FocusRequester() }
    val s = remember(text) { Words.shared(text) }; val one = files.firstOrNull(); val lib = store.lib; val doubled = remember(s.url, lib) { if (s.url.isEmpty()) null else lib.shown.find { it.url.isNotEmpty() && Words.pageKey(it.url) == Words.pageKey(s.url) } }
    fun take(l: List<Draft>) { if (l.isEmpty()) return; files = l; text = ""; found = null; title = l[0].bare; mine = !NAMELESS.matches(l[0].bare); desk.play("tap"); desk.feel() }
    fun uris(l: List<Uri>) { if (l.isNotEmpty()) scope.launch { val d = l.take(40).mapNotNull { desk.draft(it) }; if (d.isEmpty()) desk.say("This file could not be read.") else take(d) } }
    LaunchedEffect(Unit) { if (uris.isNotEmpty()) uris(uris) else if (text0.isEmpty()) { delay(if (desk.still) 50 else 420); runCatching { focus.requestFocus() } } }

    // What is it? Found out while the person is still writing.
    val draft = Item("draft", 0, topic, kind = if (one != null) "file" else if (s.url.isNotEmpty()) "link" else "note", url = if (one != null) "" else s.url, file = one?.name.orEmpty(), title = if (one != null) title.ifBlank { one.name } else if (s.url.isNotEmpty()) title.ifBlank { Words.titleFrom(s.url) } else text.trim().ifBlank { "A thought, a link, a file …" })
    LaunchedEffect(one?.file, s.url) { found = null; if (one == null && s.url.isEmpty()) return@LaunchedEffect; if (one == null) { if (!mine) title = s.rest.ifBlank { Words.titleFrom(s.url) }; delay(350) }; val f = desk.looks.find(draft, one?.file ?: File("/")); found = f; val t = f.known.title; if (t.isNotBlank() && t.length < 160 && (!mine || Kinds.sort(draft) == "book")) title = t.take(300) }
    LaunchedEffect(title, text, note, found, lib.topics) { if (byHand) return@LaunchedEffect; val g = withContext(Dispatchers.Default) { Words.guessTopic(listOf(title, s.rest, s.url, note, found?.words.orEmpty().take(600)).joinToString(" "), lib.shownTopics, lib.shown) }.ifEmpty { store.prefs.lastTopic }; topic = if (store.topic(g) != null) g else lib.shownTopics.firstOrNull()?.id.orEmpty() }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris(it) }; val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris(it) }
    var shot by remember { mutableStateOf<File?>(null) }; val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> shot?.let { if (ok) take(listOf(Draft(it, "Photo ${stamp()}.jpg"))) else it.delete() } }
    val mic = remember { Mic(desk) }; DisposableEffect(Unit) { onDispose { mic.stop()?.delete() } }; fun listen() { if (mic.start()) { secs = 0; desk.feel() } else desk.say("The microphone is busy.") }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) listen() else desk.say("Revisitly may not use the microphone. You can allow it in the settings of the phone.") }
    LaunchedEffect(secs >= 0) { while (secs >= 0) { delay(1000); if (secs >= 0) secs++ } }
    fun record() { if (secs >= 0) { secs = -1; mic.stop()?.let { take(listOf(Draft(it, "Voice note ${stamp()}.m4a"))) } } else if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen() else allow.launch(Manifest.permission.RECORD_AUDIO) }
    fun keep() {
        if (busy || text.isBlank() && one == null) return; if (secs >= 0) { record(); return }; busy = true; val away = back != 0; val now = System.currentTimeMillis()
        desk.app.scope.launch { val to = store.topic(topic)?.id ?: store.addTopic(if (lib.shownTopics.isEmpty()) "My first topic" else "Unsorted").id; store.pref { copy(lastTopic = to) }; val due = if (back < 0) on else if (back > 0) now + back * Schedule.DAY else 0L; val at = if (back == 1) 0L else due; val was = doubled; val ids = ArrayList<String>()
            try { if (was != null) { store.edit(was.id) { copy(returnAt = if (due > 0) due else now + Schedule.DAY, still = !away, note = listOf(this.note, note.trim()).filter { it.isNotEmpty() }.joinToString("\n")) }; ids += was.id } else for ((k, d) in (if (files.isEmpty()) listOf(null) else files).withIndex()) ids += desk.keep(text, d, if (d != null && files.size > 1) "" else title, note, to, at, !away, found.takeIf { k == 0 }).id }
            catch (e: java.io.IOException) { busy = false; desk.say("The phone has no room for this file."); return@launch }
            val days = ((due - now + Schedule.DAY / 2) / Schedule.DAY).toInt(); val many = ids.size > 1; val words = (if (many) count(ids.size, "thing") + " " else "") + if (away) (if (many) "come back " else "Comes back ") + inDays(days, due) + "." else (if (many) "kept in " else "Kept in ") + store.topic(to)?.name + "."
            desk.fly(sheet, ids[0], away) { desk.say(words) { if (was != null) store.edit(was.id) { copy(returnAt = was.returnAt, still = was.still, note = was.note) } else ids.forEach { store.edit(it) { copy(del = System.currentTimeMillis()) } } } } }
    }
    val paper = store.topic(topic)?.paper ?: 0
    val thing = one != null || s.url.isNotEmpty(); val shade = look.paper; val given = remember { text0.isNotEmpty() || uris.isNotEmpty() } // shared from another app: what it is, is settled
    // Where the choice of topic and day begins, and the way there: only a tap leads to it.
    val low = ROOM.current.low; val typing = tight(); val little = low || LocalConfiguration.current.screenHeightDp < 600; val scroll = rememberScrollState(); var choice by remember { mutableIntStateOf(0) }; val hands = LocalFocusManager.current; val density = LocalDensity.current; val keyboard = WindowInsets.ime
    fun show() { desk.play("tap"); desk.feel(); hands.clearFocus(); scope.launch { withTimeoutOrNull(700) { snapshotFlow { keyboard.getBottom(density) }.first { it == 0 } }; withFrameNanos { }; if (desk.still) scroll.scrollTo(choice) else scroll.animateScrollTo(choice, tween(380, easing = OUT)) } }
    val what: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { // a thought is written on a white card; a link or a file shows its face
            val face by produceState<ImageBitmap?>(null, draft.title, draft.kind, draft.url, draft.file, paper, found) { value = withContext(Dispatchers.Default) { Bitmap.createBitmap(280, 280, Bitmap.Config.ARGB_8888).also { Cover.paint(Drawing(it), 280.0, draft, found?.known, found?.picture, paper) }.asImageBitmap() } }; val turn = remember { Animatable(1f) }; LaunchedEffect(found) { if (found != null && !desk.still) { turn.snapTo(0f); turn.animateTo(1f, tween(480, easing = OUT)) } }
            if (thing) Box(Modifier.size(if (low) 104.dp else 124.dp).graphicsLayer { rotationZ = -1.6f; rotationY = -80 * (1 - turn.value); far(700.dp); transformOrigin = TransformOrigin(0f, .5f); }.shadow(5.dp)) { face?.let { Image(it, null, Modifier.fillMaxSize()) } }
            Column(Modifier.weight(1f).then(if (thing) Modifier else Modifier.graphicsLayer { rotationZ = -.5f }.shadow(9.dp).background(Color(0xFFFCFCFA)).drawBehind { corner(SHEETS[paper and 7], 40.dp.toPx()) }.heightIn(min = if (typing) 80.dp else if (low) 118.dp else 138.dp).padding(22.dp, if (typing) 10.dp else 14.dp, 22.dp, if (little) 16.dp else 30.dp)), Arrangement.spacedBy(8.dp)) {
                if (one == null) CompositionLocalProvider(LocalLook provides if (thing) look else lookAt(0f)) { Field(text, { text = it }, "Link or thought", "Paste a link or write a thought", show = false, style = if (thing) type() else type(if (little) 21f else 27f, 600, cut = true, height = 1.16f), bare = !thing, most = 8, focus = focus, keys = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = if (s.url.isNotEmpty()) ImeAction.Done else ImeAction.Default), done = KeyboardActions(onDone = { keep() })) }
                if ((one != null || s.url.isNotEmpty()) && files.size < 2) Field(title, { title = it; mine = true }, "Title", "Title", show = false, most = 3, style = type(18f, 620))
                val hint = if (doubled != null) "You already have “${doubled.title}”. Saving again brings it back sooner." else if (files.size > 1) "${files.size} files, each becomes a bird of its own." else if (one != null) Kinds.NAMES[Kinds.sort(draft)]!!.first.replaceFirstChar { it.uppercase() } + ", " + Kinds.sizeOf(one.file.length()) + ". It stays on this phone." else ""; if (hint.isNotEmpty()) Small(hint, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
    }
    val sources: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().wide()) {
            @Composable fun Source(k: Int, sign: String, label: String, live: Boolean = false, act: () -> Unit) = Column(Modifier.weight(1f).height(if (low) 56.dp else 66.dp).side(k, look.night).tap(sink = 1.dp, onClick = act), Arrangement.spacedBy(5.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Sign(sign, color = if (live) look.bad else look.ink); T(label, size = 14f, weight = 580, color = if (live) look.bad else look.ink, lines = 1, height = 1.2f) }
            Source(0, "photo", "Camera") { val f = File(desk.drafts(), newId() + ".jpg"); shot = f; runCatching { camera.launch(FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)) }.onFailure { desk.say("There is no camera app.") } }
            Source(1, "eye", "Photos") { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
            Source(2, "file", "File") { runCatching { pick.launch(arrayOf("*/*")) }.onFailure { desk.say("There is no app to choose files with.") } }
            Source(3, if (secs >= 0) "stop" else "mic", if (secs >= 0) Kinds.clockOf(secs.toDouble()) else "Voice", secs >= 0) { record() }
            Source(4, "paste", "Paste") { val t = ctx.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim().orEmpty(); if (t.isEmpty()) desk.say("There is no text to paste.") else { files = emptyList(); found = null; mine = false; title = ""; text = t.take(20_000) } }
        }
    }
    val topics: @Composable () -> Unit = {
        Column(Modifier.onGloballyPositioned { choice = it.positionInParent().y.roundToInt() }, Arrangement.spacedBy(9.dp)) { if (!low) Section("Topic"); val n = naming
            if (n != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { fun add() { if (n.isNotBlank()) { topic = store.addTopic(n).id; byHand = true }; naming = null }; Field(n, { naming = it.take(80) }, "Name of the topic", "Name of the topic", Modifier.weight(1f), show = false, single = true, keys = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), done = KeyboardActions(onDone = { add() })); Btn("Add") { add() } }
            else Row(Modifier.wide().horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) { lib.shownTopics.let { l -> l.filter { it.id == topic } + l.filter { it.id != topic } }.forEach { t -> Chip(t.name, t.id == topic, lead = { BirdSign(t.paper, Pose.SIT, 20.dp) }) { topic = t.id; byHand = true } }; Chip("New topic", false, false, { c -> Sign("plus", 18.dp, c) }) { naming = "" } } }
    }
    val days: @Composable () -> Unit = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { if (!low) Section("Comes back"); Days(back, on, paper, desk.still, if (low) 98.dp else 142.dp) { n -> if (n < 0) desk.pickDay(on) { on = it; back = -1 } else { back = n; desk.play("tap"); desk.feel() } } } }
    val why: @Composable () -> Unit = { Field(note, { note = it }, "Why keep it?", "One line helps you later") }
    // Above the button it always says where it goes and when it comes back.
    val foot: @Composable () -> Unit = { Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = if (typing) 4.dp else if (low) 10.dp else 16.dp).navigationBarsPadding()) {
        val name = store.topic(topic)?.name ?: "My first topic"; val time = if (back < 0) "back on " + dateOf(on) else when (back) { 0 -> "just kept"; 1 -> "back tomorrow"; 7 -> "back in a week"; else -> "back in $back days" }
        Row(Modifier.fillMaxWidth().tap("Choose the topic and the day", sink = 1.dp) { show() }.heightIn(min = if (typing && low) 40.dp else 48.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { BirdSign(paper, if (back == 0) Pose.FLAT else Pose.FLY, 24.dp); T("$name, $time", Modifier.weight(1f), weight = 600, lines = if (typing && low) 1 else 2, height = 1.2f); Sign("edit", 20.dp, look.ink2) }
        Btn("Fold it and let it fly", Modifier.fillMaxWidth(), Kind.MAIN, enabled = !busy && (text.isNotBlank() || one != null)) { keep() } } }
    Dyed(paper) {
        if (low) Row(Modifier.weight(1f, false).clipToBounds()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 14.dp), Arrangement.spacedBy(12.dp)) { what(); if (!given) sources(); why(); if (given) sources() }
            Column(Modifier.weight(1f).clipToBounds()) { Column(Modifier.weight(1f, false).verticalScroll(scroll).padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) { topics(); days() }; foot() }
        } else { Column(Modifier.weight(1f, false).drawWithContent { drawContent(); if (scroll.canScrollForward) { val s = 18.dp.toPx(); drawRect(Brush.verticalGradient(listOf(shade.copy(alpha = 0f), shade), size.height - s, size.height), Offset(0f, size.height - s), Size(size.width, s)) } }.verticalScroll(scroll).padding(horizontal = 24.dp).padding(top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(16.dp)) { what(); if (!given) sources(); topics(); days(); why(); if (given) sources() }; foot() }
    }
}
private class Day(val n: Int, val label: String, val short: String, val y: Float)
private val DAYS = listOf(Day(1, "Tomorrow", "Tomorrow", 66f), Day(3, "In 3 days", "3 days", 50f), Day(7, "In a week", "A week", 35f), Day(-1, "On a day …", "A day …", 20f), Day(0, "Just keep it", "Stays", 92f))
/** When it comes back: four folded mountains, each farther away than the one before it, and flat ground. The bird is set down on the ridge of that day. */
@Composable fun Days(back: Int, on: Long, paper: Int, still: Boolean, tall: Dp, choose: (Int) -> Unit) { val l = look; val part = (tall - 34.dp) / 128.dp; val dye = DYE.current; val hill = lerp(Color(0xFF1B5A5F), Color(0xFF6FB4B8), l.night); val at = if (back < 0) 3 else maxOf(0, DAYS.indexOfFirst { it.n == back })
    val x = animateFloatAsState(at.toFloat(), tween(if (still) 1 else 460, easing = FastOutSlowInEasing), label = "to the side"); val y = animateFloatAsState(DAYS[at].y, tween(if (still) 1 else 460, easing = CubicBezierEasing(.3f, -1.1f, .6f, 1f)), label = "up and down")
    val ruler = rememberTextMeasurer(); val word = type(14.7f, 680, height = 1.2f); val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().wide().height(tall)) { val w = maxWidth; val letters = remember(w, density) { with(density) { 14.7f * minOf(1f, (w / 5 - 6.dp).toPx() / ruler.measure("Tomorrow", word).size.width) } } // all five the same size, as large as the longest allows
        Canvas(Modifier.fillMaxWidth().height(tall - 34.dp)) { fun part(tone: Float, vararg p: Float) = drawPath(Path().apply { for (k in p.indices step 2) { val a = p[k] * size.width / 500; val b = p[k + 1] * size.height / 128; if (k == 0) moveTo(a, b) else lineTo(a, b) }; close() }, lerp(l.paper, hill, tone))
            listOf(listOf(34f, .16f, .26f), listOf(49f, .32f, .44f), listOf(64f, .50f, .64f), listOf(80f, .70f, .86f)).forEachIndexed { q, (top, light, dark) -> val k = 3 - q; val m = 50f + 100 * k; val r = 104f - 6 * k; part(light, m - r, 128f, m - r * .45f, top + 22, m, top, m - 14, 128f); part(dark, m - 14, 128f, m, top, m + r * .5f, top + 26, m + r, 128f) } }
        BirdSign(paper, if (at == 4) Pose.FLAT else Pose.FLY, 38.dp, Modifier.graphicsLayer { translationX = (x.value + .5f) * w.toPx() / 5 - 19.dp.toPx(); translationY = (y.value * part - 25).dp.toPx() })
        Row(Modifier.fillMaxSize()) { DAYS.forEachIndexed { k, d -> val mine = k == at; Column(Modifier.weight(1f).fillMaxHeight().tap(role = Role.RadioButton, sink = 0.dp) { choose(d.n) }.semantics(mergeDescendants = true) { selected = mine; contentDescription = if (k == 3 && back < 0) "On " + dateOf(on) else d.label }, Arrangement.Bottom, Alignment.CenterHorizontally) {
            Box(Modifier.height(34.dp).drawBehind { if (mine) drawRect(dye, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx())) }, Alignment.Center) { Fitted(if (k == 3 && back < 0) dateOf(on) else d.short, Modifier.padding(horizontal = 2.dp).clearAndSetSemantics { }, letters, if (mine) 680 else 560, if (mine) l.ink else l.ink2) } } } }
    }
}
/** One panel of a strip that lies across. */
fun Modifier.side(k: Int, night: Float) = drawBehind { val even = k % 2 == 1; val dark = Color(0xFF143438); val pale = Color(0xFF96CDCD); drawRect(Brush.horizontalGradient(if (night > .5f) (if (even) listOf(Color.Black.copy(alpha = .2f), pale.copy(alpha = .06f)) else listOf(pale.copy(alpha = .07f), Color.Black.copy(alpha = .2f))) else if (even) listOf(dark.copy(alpha = .07f), dark.copy(alpha = .01f)) else listOf(dark.copy(alpha = .015f), dark.copy(alpha = .085f)))) }
private fun stamp() = LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM HHmm", Locale.ENGLISH))

/** Records a voice note. */
private class Mic(private val desk: Desk) { private var r: MediaRecorder? = null; private var f: File? = null
    fun start(): Boolean = runCatching { val file = File(desk.drafts(), newId() + ".m4a"); val m = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(desk.activity) else @Suppress("DEPRECATION") MediaRecorder(); m.setAudioSource(MediaRecorder.AudioSource.MIC); m.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); m.setAudioEncoder(MediaRecorder.AudioEncoder.AAC); m.setAudioChannels(1); m.setAudioSamplingRate(44100); m.setAudioEncodingBitRate(64_000); m.setMaxDuration(3_600_000); m.setOutputFile(file.path); m.prepare(); m.start(); r = m; f = file }.isSuccess
    fun stop(): File? { val m = r ?: return null; r = null; val ok = runCatching { m.stop() }.isSuccess; m.release(); return f?.takeIf { ok && it.length() > 0 } } }

/** One month of days on folded paper. */
fun Desk.pickDay(from: Long, f: (Long) -> Unit) { sheet("Choose a day") { close -> val today = LocalDate.now(); val was = if (from > System.currentTimeMillis()) day(from) else null; var m by remember { mutableStateOf(YearMonth.from(was ?: today.plusDays(1))) }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Round("back", "Month before", color = if (m > YearMonth.from(today)) look.ink else look.ink3) { if (m > YearMonth.from(today)) m = m.minusMonths(1) }; H(m.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)), size = 25f); Round("next", "Month after") { m = m.plusMonths(1) } }
    Column(Modifier.wide()) { val first = m.atDay(1).dayOfWeek.value - 1; Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) { listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach { Box(Modifier.weight(1f), Alignment.Center) { Small(it) } } }
        for (r in 0..5) Row(Modifier.fillMaxWidth().fold(r, look.night)) { for (c in 0..6) { val n = r * 7 + c - first + 1; val d = if (n in 1..m.lengthOfMonth()) m.atDay(n) else null; Box(Modifier.weight(1f).height(50.dp).then(if (d != null && d > today) Modifier.tap(dateOf(d.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())) { feel(); f(d.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()); close() } else Modifier), Alignment.Center) { if (d != null) T("$n", weight = if (d == was) 680 else 520, color = if (d <= today) look.ink3 else if (d == was) DYE.current else look.ink) } } } } } }
