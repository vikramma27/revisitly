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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.*
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.revisitly.app.core.*
import com.revisitly.app.data.Aside
import com.revisitly.app.data.Looks
import com.revisitly.app.data.Pick
import com.revisitly.app.data.noRoom
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** A file on its way into the library: a copy of its own, so that it cannot vanish while somebody writes. */
class Draft(val file: File, val name: String) { val bare = name.replace(Regex("\\.\\w{1,5}$"), "") }
/** Copies what somebody has chosen. null: it cannot be read, or there is no room for it, which is told to [full]. */
suspend fun Desk.draft(u: Uri, full: () -> Unit = {}): Draft? = withContext(Dispatchers.IO) { val f = File(store.coming, newId()); try { activity.contentResolver.openInputStream(u)!!.use { i -> f.outputStream().use { i.copyTo(it) } }; var n = store.nameOf(u); if (Kinds.endOf(n).isEmpty()) android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(activity.contentResolver.getType(u))?.let { n = "$n.$it" }; if (n.substringBeforeLast('.').all { it.isDigit() }) dated(u, n)?.let { n = it }; Draft(f, n) } catch (e: Exception) { f.delete(); if (e is CancellationException) throw e; if (noRoom(e)) full(); null } }
/** The phone's own photo chooser hands over nothing but a number for a name. The day the picture was taken says more. */
private fun Desk.dated(u: Uri, name: String): String? { val what = when (Kinds.kindOfFile(name)) { "picture" -> "Photo"; "video" -> "Video"; else -> return null }; val at = runCatching { activity.contentResolver.query(u, arrayOf(android.provider.MediaStore.MediaColumns.DATE_TAKEN), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else 0L } }.getOrNull() ?: 0L; return "$what ${stamp(at)}.${Kinds.endOf(name)}" }
private val NAMELESS = Regex("^(image|img|dsc|pxl|screenshot|vid|recording)?[-_ \\d]*$", RegexOption.IGNORE_CASE); private val NUMBERED = Regex("^[a-z]{0,8}[-_ ]?\\d[-_.\\d ()a-f]{4,}$", RegexOption.IGNORE_CASE)

/** Makes the thing and keeps its file. [l]: what was already found out about it. */
suspend fun Desk.keep(raw: String, d: Draft?, title: String, note: String, topic: String, due: Long = 0, still: Boolean = false, l: Looks.Found? = null): Item {
    val now = System.currentTimeMillis(); val id = newId(now); val s = Words.shared(raw.trim())
    val i = if (d != null) { withContext(Dispatchers.IO) { val to = store.thing(id); if (!d.file.renameTo(to)) { try { d.file.copyTo(to, true) } catch (e: IOException) { to.delete(); throw e }; d.file.delete() } }; Item(id, now, topic, kind = "file", title = title.trim().ifBlank { d.bare }, file = d.name, note = note.trim(), returnAt = due, still = still) }
        else if (s.url.isNotEmpty()) { val t = title.trim().ifBlank { l?.known?.title.orEmpty() }.ifBlank { if (s.rest.length <= 120) s.rest else "" }.ifBlank { Words.titleFrom(s.url) }; Item(id, now, topic, kind = "link", url = s.url, title = t, note = Words.withWords(note.trim(), if (s.rest in t) "" else s.rest), returnAt = due, still = still) } // what somebody wrote beside a link is never dropped
        else { val t = raw.trim(); val first = t.lineSequence().first(); val long = first.length > 90; val more = long || t.length > first.length; Item(id, now, topic, kind = "note", title = if (long) first.take(84).substringBeforeLast(' ', first.take(84)) + " …" else first, note = if (more) t + (if (note.isNotBlank()) "\n\n" + note.trim() else "") else note.trim(), returnAt = due, still = still) }
    store.addItem(i); if (l != null) looks.adopt(id, l) else if (i.kind != "note") app.scope.launch { looks.gather(i) }; return i
}

/** Saving in seconds: paste, write, choose, photograph or record it. The topic is guessed, the cover forms while you look, the page folds and flies. What was begun and not saved is there again when the sheet opens the next time. */
fun Desk.save(text: String = "", title: String = "", note: String = "", topic: String = "", uris: List<Uri> = emptyList(), onClose: () -> Unit = {}) { if (sheets.any { it.title == "Save" }) return; val h = Hand(this, Aside("", text, title, note, topic), if (text.isEmpty() && uris.isEmpty()) store.begun.last else null); lateinit var s: Sheet; s = sheet("Save", onClose, true) { Catch(this@save, s, h, uris) } }

/** What the sheet holds: what was typed, picked and recorded. Nothing of it gets lost when the sheet or the whole app goes. [left]: begun earlier. */
@Stable private class Hand(val desk: Desk, given: Aside, private val left: Aside?) {
    val store = desk.store; private val from = left ?: given; private val id = left?.id ?: newId(); private var first = given.copy(id = id); private var gone = false; private var done = false; private var put = ""
    var text by mutableStateOf(from.text); var title by mutableStateOf(from.title); var note by mutableStateOf(from.note); var topic by mutableStateOf(from.topic.ifEmpty { given.topic }); var byHand by mutableStateOf(topic.isNotEmpty())
    var back by mutableIntStateOf(if (from.back < 0 && from.on < System.currentTimeMillis()) 1 else from.back); var on by mutableLongStateOf(from.on); var files by mutableStateOf(from.files.map { Draft(File(store.coming, it.file), it.name) })
    /** The title was written by hand; it says something and stays. */
    var typed by mutableStateOf(title.isNotBlank()); var mine by mutableStateOf(typed); var found by mutableStateOf<Looks.Found?>(null); var busy by mutableStateOf(false); var afresh by mutableStateOf(left == null); var secs by mutableIntStateOf(-1); /** There are words that somebody wrote and that stand nowhere else: their field comes right below what is saved. */ var above by mutableStateOf(note.isNotBlank()); var coming by mutableStateOf(""); var shot: File? = null
    private val mic = Mic(desk) { if (secs >= 0) record() }
    /** Every address in the library: gone through once, not for every letter. */
    private val known: Map<String, Item> by derivedStateOf { val m = HashMap<String, Item>(); for (i in store.lib.shown) if (i.url.isNotEmpty()) m.putIfAbsent(Words.pageKey(i.url), i); m }
    val doubled: Item? by derivedStateOf { val u = Words.shared(text).url; if (u.isEmpty() || files.isNotEmpty()) null else known[Words.pageKey(u)] }
    init { if (files.isNotEmpty() && !typed) name() }

    private fun name() { title = files.firstOrNull()?.bare.orEmpty(); mine = title.isNotEmpty() && !NAMELESS.matches(title) }
    /** Words that have no place above any more go down to the reason. */
    fun beside(words: String) { if (words.isEmpty() || words in note) return; note = if (note == put) words else listOf(words, note.trim()).filter { it.isNotEmpty() }.joinToString("\n"); put = words }
    fun take(l: List<Draft>): Boolean { if (l.isEmpty()) return false; beside(text.trim()); text = ""; above = above || note.isNotBlank(); files = files + l; if (!typed) name(); if (gone) return aside(); desk.play("tap"); desk.feel(); return true }
    /** One of the files is taken out again, or all of them. */
    fun out(d: Draft? = null) { val l = if (d == null) files else listOf(d); files = files.filter { it !in l }; if (files.isEmpty()) typed = false; if (!typed) name(); l.forEach { it.file.delete() } }
    fun startAfresh() { afresh = true; text = ""; note = ""; above = false; put = ""; typed = false; out(); store.begun.drop(id) }
    /** Copies what was chosen. It goes on when the sheet is closed meanwhile. */
    fun uris(l: List<Uri>, given: Boolean = false) { if (l.isEmpty()) return; desk.app.scope.launch { var full = false; val got = ArrayList<Draft>(); for ((k, u) in l.withIndex()) { coming = if (l.size > 1) "Taking them in, ${k + 1} of ${l.size} …" else "Taking it in …"; desk.draft(u) { full = true }?.let { got += it }; if (full) break }; coming = ""; val rest = l.size - got.size; if (given) first = first.copy(files = got.map { Pick(it.file.name, it.name) }); val waits = take(got)
        if (rest > 0) desk.say(if (full) (if (l.size == 1) "The phone has no room for this file." else "The phone has no room for $rest of the ${l.size} files.") else if (l.size == 1) "This file could not be read." else "$rest of the ${l.size} files could not be read.") else if (gone && waits) offer("Not saved. It waits here for you.") } }
    fun paste(t: String) { val old = if (files.isNotEmpty()) note else text; val all = listOf(old.trim(), t).filter { it.isNotEmpty() }.joinToString("\n"); if (files.isNotEmpty()) { note = all; above = true } else text = all }
    fun listen() { if (mic.start()) { secs = 0; desk.feel() } else desk.say("The microphone is busy.") }
    /** The end of a recording. */
    fun record() { secs = -1; val f = mic.stop(); if (f == null) desk.say("Nothing was recorded.") else take(listOf(Draft(f, "Voice note ${stamp()}.m4a"))) }

    private fun picks() = files.map { Pick(it.file.name, it.name) }
    private fun now(shot: File? = null) = Aside(id, text, if (typed) title else "", note, if (byHand) topic else "", back, on, picks() + listOfNotNull(shot?.let { Pick(it.name, "Photo ${stamp()}.jpg") }))
    /** Puts it aside, unless there is nothing, or only what another app gave. */
    private fun aside(shot: File? = null): Boolean { if (done) return false; val a = now(shot); if (a.blank) { store.begun.drop(id); return false }; if (left == null && a.copy(topic = first.topic, back = first.back, on = first.on) == first) return false; store.begun.put(a); return true }
    private fun offer(words: String) = desk.say(words, "Go on") { desk.save() }
    /** The app goes to the back, and perhaps never comes to the front again. A photo that is being taken belongs to it. */
    fun stop() { if (secs >= 0) record(); if (!busy) aside(shot) }
    /** The sheet is gone. */
    fun leave() { gone = true; if (done || busy) return; val live = secs >= 0; if (live) record(); if (aside()) offer(if (live) "The recording is kept, but not saved yet." else "Not saved. It waits here for you.") else if (left == null) files.forEach { it.file.delete() } }

    fun keep(sheet: Sheet) {
        if (busy || coming.isNotEmpty() || text.isBlank() && files.isEmpty()) return; if (secs >= 0) return record(); val s = if (files.isEmpty()) Words.shared(text) else Words.Shared("", ""); if (s.url.isNotEmpty() && s.rest !in title) beside(s.rest); busy = true; val kept = now(); val away = back != 0; val now = System.currentTimeMillis()
        desk.app.scope.launch { val to = store.topic(topic)?.id ?: store.addTopic(if (store.lib.shownTopics.isEmpty()) "My first topic" else "Unsorted").id; store.pref { copy(lastTopic = to) }; val due = if (back < 0) on else if (back > 0) now + back * Schedule.DAY else 0L; val at = if (back == 1) 0L else due; val was = doubled; val all = files; val ids = ArrayList<String>()
            try { if (was != null) { val more = Words.withWords(note.trim(), if (s.rest in was.title) "" else s.rest); val called = title.trim(); store.edit(was.id) { copy(returnAt = if (due > 0) due else now + Schedule.DAY, still = !away, title = if (typed && called.isNotEmpty()) called else this.title, note = if (more in this.note) this.note else listOf(this.note, more).filter { it.isNotEmpty() }.joinToString("\n")) }; ids += was.id }
                else for ((k, d) in (if (all.isEmpty()) listOf(null) else all).withIndex()) ids += desk.keep(text, d, if (d == null || all.size == 1 || k == 0 && typed) title else "", note, to, at, !away, found.takeIf { k == 0 }).id }
            catch (e: IOException) { files = all.drop(ids.size); if (!typed || ids.isNotEmpty()) { typed = false; name() }; busy = false; if (gone) aside(); desk.say(if (ids.isEmpty()) "The phone has no room for this file." else "${count(ids.size, "file")} saved. There is no room on the phone for the next one."); return@launch }
            done = true; store.begun.over += id; launch { store.flush(); if (store.broken) store.begun.put(kept); while (store.broken) delay(3000); store.begun.drop(id) }; val days = ((due - now + Schedule.DAY / 2) / Schedule.DAY).toInt(); val many = ids.size > 1; val words = (if (many) count(ids.size, "thing") + " " else "") + if (away) (if (many) "come back " else "Comes back ") + inDays(days, due) + "." else (if (many) "kept in " else "Kept in ") + store.topic(to)?.name + "."
            val tell = { desk.say(if (store.broken) "It is here, but not kept yet: the phone has no room." else words) { if (was != null) store.edit(was.id) { copy(returnAt = dayBefore(was), still = was.still, note = was.note, title = was.title) } else ids.forEach { store.edit(it) { copy(del = System.currentTimeMillis()) } } } }
            if (gone) tell() else desk.fly(sheet, ids[0], away, tell) }
    }
}

@Composable private fun ColumnScope.Catch(desk: Desk, sheet: Sheet, h: Hand, uris: List<Uri>) {
    val store = desk.store; val scope = rememberCoroutineScope(); val ctx = desk.activity; var naming by remember { mutableStateOf<String?>(null) }; var each by remember { mutableStateOf(false) }; val focus = remember { FocusRequester() }
    val s = remember(h.text) { Words.shared(h.text) }; val files = h.files; val one = files.firstOrNull(); val lib = store.lib; val found = h.found; val doubled = h.doubled; val topic = h.topic
    val given = remember { uris.isNotEmpty() || h.text.isNotEmpty() && h.afresh } // shared from another app: what it is, is settled
    // A field behind the sheet, the search for example, must not go on taking the letters.
    LaunchedEffect(Unit) { if (uris.isEmpty() && h.text.isEmpty() && files.isEmpty()) { delay(if (desk.still) 50 else 420); runCatching { focus.requestFocus() } } else { runCatching { sheet.rest.requestFocus() }; if (uris.isNotEmpty()) h.uris(uris, true) } }
    val view = LocalView.current; DisposableEffect(h.secs >= 0) { view.keepScreenOn = h.secs >= 0; onDispose { view.keepScreenOn = false } }
    DisposableEffect(h) { val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) h.stop() }; ctx.lifecycle.addObserver(o); onDispose { ctx.lifecycle.removeObserver(o); h.leave() } }

    // What is it? Found out while the person is still writing.
    val draft = Item("draft", 0, topic, kind = if (one != null) "file" else if (s.url.isNotEmpty()) "link" else "note", url = if (one != null) "" else s.url, file = one?.name.orEmpty(), title = if (one != null) h.title.ifBlank { one.name } else if (s.url.isNotEmpty()) h.title.ifBlank { Words.titleFrom(s.url) } else h.text.trim().ifBlank { "A thought, a link, a file …" })
    LaunchedEffect(one?.file, s.url) { h.found = null; if (one == null && s.url.isEmpty()) return@LaunchedEffect; if (one == null) delay(350); val f = desk.looks.find(draft, one?.file ?: File("/"), true); h.found = f; val t = f.known.title; if (one != null && t.isNotBlank() && t.length < 160 && (!h.mine || !h.typed && (Kinds.sort(draft) == "book" || NUMBERED.matches(h.title)))) h.title = t }
    // The title of a page takes the place of the words beside its address; those go down to the reason.
    LaunchedEffect(s, one == null, found) { if (one != null || s.url.isEmpty()) return@LaunchedEffect; if (!h.mine) h.title = found?.known?.title.orEmpty().let { if (it.length < 160) it else "" }.ifBlank { if (s.rest.length <= 120) s.rest else "" }.ifBlank { Words.titleFrom(s.url) }; if (found == null) return@LaunchedEffect; delay(600); if (s.rest !in h.title) h.beside(s.rest) }
    LaunchedEffect(h.title, h.text, h.note, found, lib.topics) { if (h.byHand) return@LaunchedEffect; if (h.topic.isNotEmpty()) delay(160); val g = withContext(Dispatchers.Default) { Words.guessTopic(listOf(h.title, s.rest, s.url, h.note, found?.words.orEmpty().take(600)).joinToString(" "), lib.shownTopics, lib.shown) }.ifEmpty { store.prefs.lastTopic }; h.topic = if (store.topic(g) != null) g else lib.shownTopics.firstOrNull()?.id.orEmpty() }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { h.uris(it) }; val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { h.uris(it) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> h.shot?.let { if (ok) h.take(listOf(Draft(it, "Photo ${stamp()}.jpg"))) else it.delete() }; h.shot = null }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) h.listen() else desk.say("Revisitly may not use the microphone. You can allow it in the settings of the phone.") }
    LaunchedEffect(h.secs >= 0) { while (h.secs >= 0) { delay(1000); if (h.secs >= 0) h.secs++ } }
    val paper = store.topic(topic)?.paper ?: 0; val thing = one != null || s.url.isNotEmpty(); val shade = look.paper
    // Where the choice of topic and day begins, and the way there: only a tap leads to it.
    val low = ROOM.current.low; val typing = tight(); val little = low || LocalConfiguration.current.screenHeightDp < 600; val scroll = rememberScrollState(); var choice by remember { mutableIntStateOf(0) }; val density = LocalDensity.current; val keyboard = WindowInsets.ime
    fun show() { desk.play("tap"); desk.feel(); runCatching { sheet.rest.requestFocus() }; scope.launch { withTimeoutOrNull(700) { snapshotFlow { keyboard.getBottom(density) }.first { it == 0 } }; withFrameNanos { }; if (desk.still) scroll.scrollTo(choice) else scroll.animateScrollTo(choice, tween(380, easing = OUT)) } }
    val what: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { // a thought is written on a white card; a link or a file shows its face
            val face by produceState<ImageBitmap?>(null, draft.title, draft.kind, draft.url, draft.file, paper, found) { if (!thing) { value = null; return@produceState }; if (value != null && found == null) delay(140) /* not for every letter of an address */; value = withContext(Dispatchers.Default) { Bitmap.createBitmap(280, 280, Bitmap.Config.ARGB_8888).also { Cover.paint(Drawing(it), 280.0, draft, found?.known, found?.picture, paper) }.asImageBitmap() } }; val turn = remember { Animatable(1f) }; LaunchedEffect(found) { if (found != null && !desk.still) { turn.snapTo(0f); turn.animateTo(1f, tween(480, easing = OUT)) } }
            if (thing) Box(Modifier.size(if (low) 104.dp else 124.dp).graphicsLayer { rotationZ = -1.6f; rotationY = -80 * (1 - turn.value); far(700.dp); transformOrigin = TransformOrigin(0f, .5f); }.shadow(5.dp)) { face?.let { Image(it, null, Modifier.fillMaxSize()) } }
            CompositionLocalProvider(LocalLook provides if (thing) look else lookAt(0f)) { Column(Modifier.weight(1f).then(if (thing) Modifier else Modifier.graphicsLayer { rotationZ = -.5f }.shadow(9.dp).background(Color(0xFFFCFCFA)).drawBehind { corner(SHEETS[paper and 7], 40.dp.toPx()) }.heightIn(min = if (typing) 80.dp else if (low) 118.dp else 138.dp).padding(22.dp, if (typing) 10.dp else 14.dp, 22.dp, if (little) 16.dp else 30.dp)), Arrangement.spacedBy(8.dp)) {
                if (one == null) Field(h.text, { if (s.url.isNotEmpty() && it == h.text + "\n") h.keep(sheet) else h.text = it }, "Link or thought", "Paste a link or write a thought", show = false, style = if (thing) type() else type(if (little) 21f else 27f, 600, own = true, height = 1.2f), bare = !thing, most = 8, focus = focus) // the same keyboard for a thought and a link: changing it while somebody types swallows a letter
                if (thing && files.size < 2) Field(h.title, { h.title = it; h.mine = true; h.typed = true }, "Title", "Title", show = false, most = 3, style = type(18f, 620, own = true, height = 1.3f))
                if (h.coming.isNotEmpty()) Hint(h.coming) else if (doubled != null) Hint("You already have “${doubled.title}”. Saving again brings it back sooner.") else if (files.size > 1) Hint("${files.size} files, each becomes a bird of its own.", "Take them out") { h.out() } else if (one != null) Hint(Kinds.NAMES[Kinds.sort(draft)]!!.first.replaceFirstChar { it.uppercase() } + ", " + Kinds.sizeOf(one.file.length()) + ". It stays on this phone.", "Take it out") { h.out() } else if (!h.afresh) Hint("Where you left off.", "Start afresh") { h.startAfresh(); runCatching { focus.requestFocus() } }
            } }
        }
    }
    // Several files: each can be taken out again.
    val list: @Composable () -> Unit = { if (files.size > 1) Column(Modifier.wide()) { (if (each) files else files.take(5)).forEachIndexed { k, d -> key(d.file) { Row(Modifier.fillMaxWidth().fold(k, look.night).padding(start = 24.dp, end = 24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(d.name, Modifier.weight(1f), 16f, 560, lines = 1, own = true); Act("Take it out") { h.out(d) } } } }; if (files.size > 5 && !each) Row(Modifier.fillMaxWidth().fold(5, look.night).padding(horizontal = 24.dp)) { Act("and ${files.size - 5} more") { each = true } } } }
    val ruler = rememberTextMeasurer(); val names = type(14f, 580, height = 1.2f)
    val sources: @Composable () -> Unit = {
        BoxWithConstraints(Modifier.fillMaxWidth().wide()) { val room = maxWidth; val letters = remember(room, density) { with(density) { 14f * minOf(1f, (room / 5 - 10.dp).toPx() / ruler.measure("Camera", names).size.width) } } // also large letters leave some air between two names
        Row(Modifier.fillMaxWidth()) { val live = h.secs >= 0
            @Composable fun Source(k: Int, sign: String, label: String, live: Boolean = false, act: () -> Unit) = Column(Modifier.weight(1f).height(if (low) 56.dp else 66.dp).side(k, look.night).tap(sink = 1.dp, onClick = act), Arrangement.spacedBy(5.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Sign(sign, color = if (live) look.bad else look.ink); T(label, size = letters, weight = 580, color = if (live) look.bad else look.ink, lines = 1, height = 1.2f) }
            Source(0, "photo", "Camera") { val f = File(store.coming, newId() + ".jpg"); h.shot = f; runCatching { camera.launch(FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)) }.onFailure { h.shot = null; desk.say("There is no camera app.") } }
            Source(1, "eye", "Photos") { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
            Source(2, "file", "File") { runCatching { pick.launch(arrayOf("*/*")) }.onFailure { desk.say("There is no app to choose files with.") } }
            Source(3, if (live) "stop" else "mic", if (live) Kinds.clockOf(h.secs.toDouble()) else "Voice", live) { if (live) h.record() else if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) h.listen() else allow.launch(Manifest.permission.RECORD_AUDIO) }
            Source(4, "paste", "Paste") { val c = ctx.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0); val u = c?.uri; if (u != null && c.text == null) h.uris(listOf(u)) else { val t = c?.coerceToText(ctx)?.toString()?.trim().orEmpty(); if (t.isEmpty()) desk.say("There is no text to paste.") else h.paste(t) } }
        } }
    }
    val topics: @Composable () -> Unit = {
        Column(Modifier.onGloballyPositioned { choice = it.positionInParent().y.roundToInt() }, Arrangement.spacedBy(9.dp)) { if (!low) Section("Topic"); val n = naming
            if (n != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { fun add() { if (n.isNotBlank()) { h.topic = store.addTopic(n).id; h.byHand = true }; naming = null }; Field(n, { naming = it.take(80) }, "Name of the topic", "Name of the topic", Modifier.weight(1f), show = false, single = true, style = type(own = true), keys = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), done = KeyboardActions(onDone = { add() })); Btn("Add") { add() } }
            else Row(Modifier.wide().horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) { lib.shownTopics.let { l -> l.filter { it.id == topic } + l.filter { it.id != topic } }.forEach { t -> Chip(t.name, t.id == topic, lead = { BirdSign(t.paper, Pose.SIT, 20.dp) }) { h.topic = t.id; h.byHand = true } }; Chip("New topic", false, false, { c -> Sign("plus", 18.dp, c) }) { naming = "" } } }
    }
    val days: @Composable () -> Unit = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { if (!low) Section("Comes back"); Days(h.back, h.on, paper, desk.still, if (low) 106.dp else 150.dp) { n -> if (n < 0) desk.pickDay(h.on) { h.on = it; h.back = -1 } else { h.back = n; desk.play("tap"); desk.feel() } } } }
    val why: @Composable () -> Unit = { Field(h.note, { h.note = it }, "Why keep it?", "One line helps you later", style = type(own = true)) }
    // Above the button it always says where it goes and when it comes back.
    val foot: @Composable () -> Unit = { Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = if (typing) 4.dp else if (low) 10.dp else 16.dp).navigationBarsPadding()) {
        val name = store.topic(topic)?.name ?: "My first topic"; val time = if (h.back < 0) "back on " + dateOf(h.on) else when (h.back) { 0 -> "just kept"; 1 -> "back tomorrow"; 7 -> "back in a week"; else -> "back in ${h.back} days" }
        Row(Modifier.fillMaxWidth().tap("Choose the topic and the day", sink = 1.dp) { show() }.heightIn(min = if (typing && low) 40.dp else 48.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { BirdSign(paper, if (h.back == 0) Pose.FLAT else Pose.FLY, 24.dp); T("$name, $time", Modifier.weight(1f), weight = 600, lines = if (typing && low) 1 else 2, height = 1.2f); Sign("edit", 20.dp, look.ink2) }
        Btn("Fold it and let it fly", Modifier.fillMaxWidth(), Kind.MAIN, enabled = !h.busy && h.coming.isEmpty() && (h.text.isNotBlank() || one != null)) { h.keep(sheet) } } }
    Dyed(paper) {
        if (low) Row(Modifier.weight(1f, false).clipToBounds()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 14.dp), Arrangement.spacedBy(12.dp)) { what(); if (h.above) why(); list(); if (!given) sources(); if (!h.above) why(); if (given) sources() }
            Column(Modifier.weight(1f).clipToBounds()) { Column(Modifier.weight(1f, false).verticalScroll(scroll).padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) { topics(); days() }; foot() }
        } else { Column(Modifier.weight(1f, false).drawWithContent { drawContent(); if (scroll.canScrollForward) { val s = 18.dp.toPx(); drawRect(Brush.verticalGradient(listOf(shade.copy(alpha = 0f), shade), size.height - s, size.height), Offset(0f, size.height - s), Size(size.width, s)) } }.verticalScroll(scroll).padding(horizontal = 24.dp).padding(top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(16.dp)) { what(); if (h.above) why(); list(); if (!given) sources(); topics(); days(); if (!h.above) why(); if (given) sources() }; foot() }
    }
}
/** Something one can do about the words beside it. */
@Composable private fun Act(text: String, onClick: () -> Unit) = Box(Modifier.tap(onClick = onClick).heightIn(min = 44.dp), Alignment.CenterStart) { T(text, size = 15f, weight = 600, under = true, lines = 1) }
@Composable private fun Hint(text: String, act: String = "", onClick: () -> Unit = {}) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Small(text, Modifier.weight(1f, false).semantics { liveRegion = LiveRegionMode.Polite }); if (act.isNotEmpty()) Act(act, onClick) }

private class Day(val n: Int, val label: String, val short: String, val y: Float)
private val DAYS = listOf(Day(1, "Tomorrow", "Tomorrow", 66f), Day(3, "In 3 days", "3 days", 50f), Day(7, "In a week", "A week", 35f), Day(-1, "Pick a day", "Pick a day", 20f), Day(0, "Just keep it", "Just\nkeep it", 92f)); private val BRIEF = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH); private val WORDS = 44.dp
/** When it comes back: four folded mountains, each farther away than the one before it, and flat ground. The bird is set down on the ridge of that day. */
@Composable fun Days(back: Int, on: Long, paper: Int, still: Boolean, tall: Dp, choose: (Int) -> Unit) { val l = look; val part = (tall - WORDS) / 128.dp; val dye = DYE.current; val hill = lerp(Color(0xFF1B5A5F), Color(0xFF6FB4B8), l.night); val at = if (back < 0) 3 else maxOf(0, DAYS.indexOfFirst { it.n == back })
    val x = animateFloatAsState(at.toFloat(), tween(if (still) 1 else 460, easing = FastOutSlowInEasing), label = "to the side"); val y = animateFloatAsState(DAYS[at].y, tween(if (still) 1 else 460, easing = CubicBezierEasing(.3f, -1.1f, .6f, 1f)), label = "up and down")
    val ruler = rememberTextMeasurer(); val word = type(14.7f, 680, height = 1.15f); val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().height(tall)) { val w = maxWidth; val letters = remember(w, density) { with(density) { 14.7f * minOf(1f, (w / 5 - 4.dp).toPx() / ruler.measure("Tomorrow", word).size.width) } } // all five the same size, as large as the longest word allows; what has more words takes two lines
        Canvas(Modifier.fillMaxWidth().height(tall - WORDS)) { fun part(tone: Float, vararg p: Float) = drawPath(Path().apply { for (k in p.indices step 2) { val a = p[k] * size.width / 500; val b = p[k + 1] * size.height / 128; if (k == 0) moveTo(a, b) else lineTo(a, b) }; close() }, lerp(l.paper, hill, tone))
            listOf(listOf(34f, .16f, .26f), listOf(49f, .32f, .44f), listOf(64f, .50f, .64f), listOf(80f, .70f, .86f)).forEachIndexed { q, (top, light, dark) -> val k = 3 - q; val m = 50f + 100 * k; val r = 104f - 6 * k; val a = maxOf(0f, m - r); part(light, a, 128f, maxOf(0f, m - r * .45f), top + 22, m, top, m - 14, 128f); part(dark, m - 14, 128f, m, top, m + r * .5f, top + 26, m + r, 128f) } }
        BirdSign(paper, if (at == 4) Pose.FLAT else Pose.FLY, 38.dp, Modifier.graphicsLayer { translationX = (x.value + .5f) * w.toPx() / 5 - 19.dp.toPx(); translationY = (y.value * part - 25).dp.toPx() })
        Row(Modifier.fillMaxSize()) { DAYS.forEachIndexed { k, d -> val mine = k == at; val says = if (k == 3 && back < 0) BRIEF.format(day(on)) else d.short; Column(Modifier.weight(1f).fillMaxHeight().tap(role = Role.RadioButton, sink = 0.dp) { choose(d.n) }.semantics(mergeDescendants = true) { selected = mine; contentDescription = if (k == 3 && back < 0) "On " + dateOf(on) else d.label }, Arrangement.Bottom, Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(WORDS).drawBehind { if (mine) drawRect(dye, Offset(2.dp.toPx(), size.height - 3.dp.toPx()), Size(size.width - 4.dp.toPx(), 3.dp.toPx())) }, Alignment.Center) { T(says, Modifier.clearAndSetSemantics { }, letters, if (mine) 680 else 560, if (mine) l.ink else l.ink2, lines = 2, align = androidx.compose.ui.text.style.TextAlign.Center, height = 1.15f) } } } }
    }
}
/** One panel of a strip that lies across. */
fun Modifier.side(k: Int, night: Float) = drawBehind { val even = k % 2 == 1; val dark = Color(0xFF143438); val pale = Color(0xFF96CDCD); drawRect(Brush.horizontalGradient(if (night > .5f) (if (even) listOf(Color.Black.copy(alpha = .2f), pale.copy(alpha = .06f)) else listOf(pale.copy(alpha = .07f), Color.Black.copy(alpha = .2f))) else if (even) listOf(dark.copy(alpha = .07f), dark.copy(alpha = .01f)) else listOf(dark.copy(alpha = .015f), dark.copy(alpha = .085f)))) }
private fun stamp(ms: Long = 0): String { val now = LocalDateTime.now(); val at = if (ms > 0) LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(ms), java.time.ZoneId.systemDefault()) else now; return at.format(DateTimeFormatter.ofPattern(if (at.year == now.year) "d MMM h.mm a" else "d MMM yyyy h.mm a", Locale.ENGLISH)).replace("AM", "am").replace("PM", "pm") }

/** Records a voice note, an hour at most: then it tells [full], and what was said until then is kept. */
private class Mic(private val desk: Desk, private val full: () -> Unit) { private var r: MediaRecorder? = null; private var f: File? = null; private var over = false
    fun start(): Boolean = runCatching { over = false; val file = File(desk.store.coming, newId() + ".m4a"); val m = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(desk.activity) else @Suppress("DEPRECATION") MediaRecorder(); m.setAudioSource(MediaRecorder.AudioSource.MIC); m.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); m.setAudioEncoder(MediaRecorder.AudioEncoder.AAC); m.setAudioChannels(1); m.setAudioSamplingRate(44100); m.setAudioEncodingBitRate(64_000); m.setMaxDuration(3_600_000); m.setOutputFile(file.path); m.setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED || what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED) { over = true; full() } }; m.setOnErrorListener { _, _, _ -> over = true; full() }; m.prepare(); m.start(); r = m; f = file }.isSuccess
    fun stop(): File? { val m = r ?: return null; r = null; val ok = runCatching { m.stop() }.isSuccess || over; m.release(); return f?.takeIf { (ok && it.length() > 0).also { good -> if (!good) it.delete() } } } }

/** One month of days on folded paper. */
fun Desk.pickDay(from: Long, f: (Long) -> Unit) { sheet("Choose a day") { close -> val today = LocalDate.now(); val was = if (from > System.currentTimeMillis()) day(from) else null; var m by remember { mutableStateOf(YearMonth.from(was ?: today.plusDays(1))) }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Round("back", "Month before", color = if (m > YearMonth.from(today)) look.ink else look.ink3) { if (m > YearMonth.from(today)) m = m.minusMonths(1) }; H(m.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)), size = 25f); Round("next", "Month after") { m = m.plusMonths(1) } }
    Column(Modifier.wide()) { val first = m.atDay(1).dayOfWeek.value - 1; Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) { listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach { Box(Modifier.weight(1f), Alignment.Center) { Small(it) } } }
        for (r in 0..5) Row(Modifier.fillMaxWidth().fold(r, look.night)) { for (c in 0..6) { val n = r * 7 + c - first + 1; val d = if (n in 1..m.lengthOfMonth()) m.atDay(n) else null; Box(Modifier.weight(1f).height(50.dp).then(if (d != null && d > today) Modifier.tap(dateOf(d.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())) { feel(); f(d.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()); close() } else Modifier), Alignment.Center) { if (d != null) T("$n", weight = if (d == was) 680 else 520, color = if (d <= today) look.ink3 else if (d == was) DYE.current else look.ink) } } } } } }
