package com.revisitly.app.ui

import com.revisitly.app.data.Brain
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.revisitly.app.Reminder
import com.revisitly.app.core.*
import com.revisitly.app.data.Looks
import com.revisitly.app.data.Sync
import com.revisitly.app.data.noRoom
import com.revisitly.app.data.writeWhole
import com.revisitly.app.world.hex
import kotlinx.coroutines.*
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.time.Instant
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val SKY = listOf("clock" to "Follows your clock", "system" to "Follows your phone", "day" to "Always day", "night" to "Always night")
@Composable private fun Set(sign: String, name: String, text: String?, k: Int, on: Boolean? = null, bad: Boolean = false, act: () -> Unit) = Line(name, text, k, if (on != null) Modifier.semantics { toggleableState = if (on) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off } else Modifier, lead = { Sign(sign, color = if (bad) look.bad else look.ink2) }, tail = if (on != null) ({ Flip(on) }) else null, weight = 580, ink = if (bad) look.bad else look.ink, onClick = act)

@Composable fun YouPage(nav: Nav) {
    val p = nav.store.prefs; val sync = nav.app.sync; val lib = nav.store.lib; val scope = nav.scope; val all = lib.shown; val again = all.filter { i -> i.log.any { it.answer > 0 } }; val seen = again.size; val clear = again.count { it.clarity(System.currentTimeMillis()) >= .9 }
    val out = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u -> if (u != null) scope.launch { nav.pack(u) } }; val bring = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) scope.launch { nav.bring(u) } }; val allow = rememberCall(nav)
    LaunchedEffect(Unit) { sync.look() }; val own by produceState(0, lib) { value = withContext(Dispatchers.Default) { lib.rooted().size } }
    PaperPage(nav, 206.dp, Edge(seed = 29), { H(p.name.ifEmpty { "You" }, size = big(48f), own = p.name.isNotEmpty()); Spacer(Modifier.height(8.dp)); T(if (all.isEmpty()) "Your library lives on this phone." else if (seen == 0) "${count(all.size, "thing")} saved. The first ones are on their way back." else if (seen == 1) (if (clear == 1) "The one you looked at again is still with you." else "One thing looked at again.") else if (clear == seen) "All $clear things you looked at again are still with you." else if (clear > 0) "$clear of the $seen things you looked at again are still with you." else "$seen things looked at again.", Modifier.widthIn(max = 440.dp), big(27f), 600, cut = true, height = 1.14f)
        if (own > 0) { Spacer(Modifier.height(10.dp)); T("What you still know after a week colours a fold of these mountains, for good.", Modifier.widthIn(max = 330.dp), weight = 540) } }) {
        if (sync.possible) piece("account", 4.dp) { if (!sync.on) { T("Have the same library here and in your browser. It is kept in a hidden folder of your own Google Drive, and nowhere else."); Btn("Continue with Google", Modifier.fillMaxWidth(), Kind.MAIN) { scope.launch { sync.signIn(nav.activity) } }; if (sync.error.isNotEmpty()) T(sync.error, color = look.bad) }
            else { T(p.email, weight = 640); Quiet(when (sync.state) { Sync.State.WORKING -> "Joining your devices …"; Sync.State.WAITING -> "Google wants a tap from you."; Sync.State.ERROR -> sync.error; else -> if (p.synced > 0) "Up to date, " + java.time.format.DateTimeFormatter.ofPattern("H:mm").format(Instant.ofEpochMilli(p.synced).atZone(java.time.ZoneId.systemDefault())) else "Ready" }); Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Btn("Sync now", sign = "sync", enabled = sync.state != Sync.State.WORKING) { scope.launch { sync.now(nav.activity) } }; Btn("Sign out", kind = Kind.TEXT) { sync.signOut(); nav.say("Signed out. Your library stays on this phone.") } } } }
        piece("feel", 8.dp, 8.dp) { Section("How it feels") }
        item("feels") { Column {
            Set("bell", "When it calls", if (p.call < 0) "Never" else "At ${clock(p.call)}, if something came back", 0) { nav.sheet("When may it call?") { close -> var at by remember { mutableIntStateOf(if (p.call < 0) 480 else p.call) }; Quiet("Once a day, and only when something came back."); Box(Modifier.wide().fillMaxWidth().height(230.dp).background(skyOf(nav, at / 60.0)).clipToBounds()) { Dial(nav, at, Modifier.fillMaxSize()) { at = it } }; Btn("Call at ${clock(at)}", Modifier.fillMaxWidth(), Kind.MAIN) { allow(at); close() }; if (p.call >= 0) Btn("Never call", kind = Kind.TEXT) { nav.store.pref { copy(call = -1) }; Reminder.set(nav.app, -1); close() } } }
            Set("sun", "Sky", SKY.find { it.first == p.sky }?.second, 1) { scope.launch { nav.choose("Sky", SKY.map { (v, l) -> Option(l, v, if (v == "night") "star" else if (v == "clock") "clock" else "sun", on = p.sky == v) })?.let { g -> nav.store.pref { copy(sky = g) } } } }
            Set("today", "How many a day", if (p.limit > 0) "At most ${p.limit}" else "All of them", 2) { scope.launch { nav.choose("How many may come back in a day?", listOf(3, 7, 12, 20, 0).map { n -> Option(if (n > 0) "At most $n" else "All of them", n, "today", on = p.limit == n) })?.let { g -> nav.store.pref { copy(limit = g) } } } }
            Set("sound", "Sounds", "Paper, wings and a few soft notes", 3, p.sound) { nav.store.pref { copy(sound = !sound) }; nav.play("clear") }
            Set("spark", "Less movement", "Pages change at once, birds hold still", 4, p.still) { nav.store.pref { copy(still = !still) } }
            Set("page", "Keep the text of pages", "So they can be read without a connection, or when they are gone", 5, p.copies) { nav.store.pref { copy(copies = !copies) } }
            // Only where the phone has such a model. It is looked for when this page opens.
            val mind by produceState(nav.app.mind.there) { value = nav.app.mind.wake() }
            if (mind) Set("note", "Ask the phone's own AI for questions", "A small model from Google. It runs on this phone and sends none of your words.", 6, p.helper) { if (p.helper) nav.store.pref { copy(helper = false) } else nav.sheet("AI on this phone") { close -> T("It writes a suggestion for a question from your own words. It may be wrong, and you can change it."); T("Google allows it only from the age of 18."); Btn("I am 18 or older, switch it on", Modifier.fillMaxWidth(), Kind.MAIN) { nav.store.pref { copy(helper = true) }; nav.feel(); close() }; Btn("Leave it off", kind = Kind.TEXT) { close() } } }
            else if (nav.app.mind.brain.fits.isNotEmpty()) Helper(nav, nav.app.mind.brain) } }
        piece("lib", 22.dp, 8.dp) { Section("Your library") }
        item("libs") { Column { val gone = lib.trash.size
            Set("down", "Bring things along", "Bookmarks, Pocket, Raindrop, a list of links or a Revisitly file", 0) { runCatching { bring.launch(arrayOf("*/*")) } }
            Set("up", "Take everything with you", "One archive with everything: your files, your notes, and a page any browser opens", 1) { runCatching { out.launch("revisitly-${LocalDate.now()}.zip") } }
            Set("trash", "Recently deleted", if (gone > 0) count(gone, "thing") + ", kept for 30 days" else "Empty", 2) { nav.sheet("Recently deleted") { close -> Bin(nav, close) } } } }
        piece("about", 22.dp, 8.dp) { Section("About") }
        item("abouts") { Column { fun web(u: String) = nav.activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)))
            Set("star", "What Revisitly is", "And the same library in a browser", 0) { web(HOME) }; Set("eye", "Privacy", "No ads, no tracking, and what you save stays yours", 1) { web(HOME + "privacy.html") }
            Set("chart", "Count this phone", "So we know how many use Revisitly. Not who, and nothing you save.", 2, p.count) { val on = !p.count; nav.store.pref { copy(count = on) }; nav.say(if (on) "Thank you. This phone is counted." else "This phone is not counted.") }
            Set("close", "Remove everything", "From this phone" + if (sync.on) " and from your Drive" else "", 3, bad = true) { scope.launch { if (nav.choose("Remove everything?", listOf(Option("Yes, remove it all", 1, "trash", "This cannot be undone. Take everything with you first if you may want it.", bad = true))) == null) return@launch; if (sync.on && !sync.forget(nav.activity)) { nav.say("Google was not reached, so nothing was removed. Try again."); return@launch }; nav.store.wipe(); nav.app.mind.brain.drop(); nav.go("today") } } } }
    }
}
/** The model somebody can fetch where the phone has none: not there, on its way, here and on, here and off. */
@Composable private fun Helper(nav: Nav, b: Brain) {
    LaunchedEffect(b.busy) { b.look(); while (b.busy) { delay(1000); b.look() } }; val name = "Ask an AI on this phone for questions"; val m = b.model; val far = "${(b.share * 100).toInt()} %"
    when (b.state) {
        Brain.State.HERE -> Set("note", name, "It works without internet and sends nothing. ${m?.name}", 6, b.on) { if (!b.on) b.turn(true) else nav.scope.launch { when (nav.choose("AI on this phone", listOf(Option("Switch it off", 1, "eye", "It stays on the phone."), Option("Delete it", 2, "trash", "${m?.large} are free again.", bad = true)))) { 1 -> b.turn(false); 2 -> { b.drop(); nav.say("The AI is gone from this phone.") } } } }
        Brain.State.COMING, Brain.State.WAITING, Brain.State.AGAIN, Brain.State.CHECKING -> Set("note", name, if (b.state == Brain.State.CHECKING) "Checking every byte …" else if (b.state == Brain.State.WAITING) "Waits for Wi-Fi, $far of ${m?.large} are here" else if (b.state == Brain.State.AGAIN) "The connection broke off. It soon tries again by itself." else "On its way, $far of ${m?.large}. It goes on when you leave.", 6) { if (m != null && b.state != Brain.State.CHECKING) nav.scope.launch { when (nav.choose("The AI is on its way", listOfNotNull(if (b.state == Brain.State.WAITING) Option("Use mobile data", 1, "down", "It begins again, and ${m.large} may cost you money with your phone company.") else if (b.state == Brain.State.AGAIN) Option("Try again now", 3, "sync") else null, Option("Stop", 2, "close", "What has arrived is deleted.")))) { 1 -> b.fetch(m, true); 2 -> b.drop(); 3 -> b.fetch(m) } } }
        else -> Set("note", name, b.why.ifEmpty { "Free. It is fetched once and then needs no internet." }, 6) { nav.sheet("AI on this phone") { close ->
            T("It reads what you kept and writes a question for you, with its answer. It may be wrong, and you can change it."); T("It is free and needs no account. It is fetched once from huggingface.co, over Wi-Fi. After that nothing leaves this phone.")
            b.fits.forEachIndexed { k, x -> Btn((if (b.fits.size == 1) "Fetch it, " else if (k == 0) "Fetch the better one, " else "Fetch the smaller one, ") + x.large, Modifier.fillMaxWidth(), if (k == 0) Kind.MAIN else Kind.PLAIN) { b.fetch(x); nav.feel(); close() } }
            if (b.fits.any { !it.every }) Quiet(if (b.fits.size == 1) "It writes English. For other languages the question comes from your words, as before." else "The smaller one writes only English."); Btn("Not now", kind = Kind.TEXT) { close() } } }
    }
}
const val HOME = "https://vikramma27.github.io/revisitly/"
@Composable private fun Bin(nav: Desk, close: () -> Unit) { val all = nav.store.lib.trash; if (all.isEmpty()) return Quiet("Nothing here. Deleted things stay for 30 days."); Quiet("Kept for 30 days after deleting.")
    Column(Modifier.wide()) { all.take(200).forEachIndexed { k, i -> Row(Modifier.fillMaxWidth().fold(k, look.night).padding(horizontal = 24.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(nameOf(i), weight = 600, lines = 2, height = 1.28f, own = true); Small("deleted " + ago(i.del)) }; Btn("Bring back") { val t = nav.store.topic(i.topic)?.id ?: nav.store.lib.shownTopics.firstOrNull()?.id ?: nav.store.addTopic("Brought back").id; nav.store.edit(i.id) { copy(del = 0, topic = t) }; nav.say("It is back.") } } } }
    Btn("Empty it now", kind = Kind.TEXT) { nav.scope.launch { if (nav.choose("Remove these for good?", listOf(Option("Yes, remove ${count(all.size, "thing")}", 1, "trash", "Their files go too. This cannot be undone.", bad = true))) == null) return@launch; close(); nav.store.empty().forEach { nav.looks.forget(it) }; nav.say("Removed for good.") } } }

/** Asks whether it may call, once, and sets the hour. */
@Composable fun rememberCall(desk: Desk, done: () -> Unit = {}): (Int) -> Unit { var at by remember { mutableIntStateOf(-1) }; fun set(ok: Boolean) { if (ok) { desk.store.pref { copy(call = at) }; Reminder.set(desk.app, at) } else desk.say("Revisitly may not call. You can allow it in the settings of the phone."); done() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { set(it) }; return { n -> at = n; if (Reminder.allowed(desk.app)) set(true) else ask.launch(android.Manifest.permission.POST_NOTIFICATIONS) } }
/** The sky of an hour, as a gradient. */
@Composable private fun skyOf(nav: Desk, hour: Double): Brush = remember((hour * 4).roundToInt()) { val s = nav.app.files.sky.at(hour); Brush.verticalGradient(listOf("zenith", "mid", "horizon", "haze").map { Color(android.graphics.Color.parseColor(hex(s[it]))) }) }
/** The hour is chosen by moving the sun along its arc, from five in the morning to eleven at night, by quarters. */
@Composable fun Dial(desk: Desk, at: Int, modifier: Modifier = Modifier, set: (Int) -> Unit) { val now by rememberUpdatedState(set); val was by rememberUpdatedState(at); val dark = isDark(desk, at / 60.0); val ink = if (dark) Color(0xFFF7FBF9) else Color(0xFF10211F)
    Box(modifier.semantics(mergeDescendants = true) { contentDescription = "Hour of the call"; stateDescription = clock(at); progressBarRangeInfo = ProgressBarRangeInfo(at.toFloat(), 300f..1380f, 71); setProgress { v -> now((v / 15).roundToInt() * 15); true } }.pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(); fun go(x: Float) { val m = ((300 + ((x / size.width - .08f) / .84f).coerceIn(0f, 1f) * 1080) / 15).roundToInt() * 15; if (m != was) { now(m); desk.feel() } }; go(d.position.x); drag(d.id) { go(it.position.x); it.consume() } } }) {
        Canvas(Modifier.fillMaxSize()) { fun spot(m: Float): Offset { val u = (m - 300) / 1080; return Offset(size.width * (.08f + .84f * u), size.height * (.86f - .62f * sin(PI * u).toFloat())) }; val path = Path(); for (k in 0..48) spot(300 + k * 22.5f).let { if (k == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) }; drawPath(path, ink.copy(alpha = .55f), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 6.dp.toPx()))))
            val c = spot(at.toFloat()); val r = 25.dp.toPx(); fun star(k: Float) = Path().apply { for (n in 0..8) { val a = PI * 2 * n / 9 + at / 240.0; val x = c.x + (cos(a) * r * k).toFloat(); val y = c.y + (sin(a) * r * k).toFloat(); if (n == 0) moveTo(x, y) else lineTo(x, y) }; close() }
            val lit = if (at >= 1200 || at < 330) Color(0xFFF7F3E4) else Color(0xFFFFD98A); drawPath(star(1f), lit); drawPath(star(.62f), Color.White.copy(alpha = .5f)) }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).drawBehind { val s = 14.dp.toPx(); drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height - s); lineTo(size.width - s, size.height); lineTo(0f, size.height); close() }, Color(0xFFFCFCFA)) }.padding(horizontal = 20.dp, vertical = 5.dp)) { T(clock(at), size = 46f, weight = 620, color = Color(0xFF10211F), cut = true) } } }
private fun isDark(desk: Desk, h: Double): Boolean { val c = desk.app.files.sky.at(h)["mid"]; return .2126 * c[0] + .7152 * c[1] + .0722 * c[2] < .55 }

// ---------- everything in one archive, and back
private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
/** The library, the files as they were, and a plain page that any browser shows. Written straight into the file: nothing is held in memory. */
suspend fun Desk.pack(to: Uri) { say("Packing …"); val lib = store.lib; val ok = withContext(Dispatchers.IO) { runCatching { ZipOutputStream(activity.contentResolver.openOutputStream(to, "w")!!.buffered(1 shl 16)).use { z -> val names = HashMap<String, String>(); fun put(n: String, f: () -> InputStream) { z.putNextEntry(ZipEntry(n)); f().use { it.copyTo(z) }; z.closeEntry() }
        put("library.json") { "{\"app\":\"revisitly\",\"made\":\"${Instant.now()}\",\"library\":${lib.write()}}".byteInputStream() }
        for (i in lib.shown) if (i.kind == "file") { val f = store.thing(i.id); if (f.exists()) { val n = "files/${i.id}/${i.file.replace(Regex("[\\\\/:*?\"<>|]"), "_")}"; names[i.id] = n; put(n) { f.inputStream() } } } else if (i.kind == "link") { val f = store.page(i.id); if (f.exists() && f.length() > 0) { val n = "pages/${i.id}.txt"; names[i.id] = n; put(n) { (i.title + "\n" + i.url + "\n\n" + f.readText()).byteInputStream() } } }
        val page = StringBuilder("<!doctype html><meta charset=\"utf-8\"><title>My library</title><style>body{font:17px/1.5 system-ui;max-width:44rem;margin:3rem auto;padding:0 1rem;color:#10211F}h2{margin-top:2.4rem}li{margin:.7rem 0}small{color:#475855}</style><h1>My library</h1><p>Taken from Revisitly on ${esc(dateOf(System.currentTimeMillis()))}.</p>")
        for (t in lib.shownTopics + null) { val its = lib.shown.filter { if (t != null) it.topic == t.id else store.topic(it.topic) == null }; if (its.isEmpty()) continue; page.append("<h2>${esc(t?.name ?: "Without a topic")}</h2><ul>"); for (i in its) { val n = names[i.id]; page.append("<li>").append(if (i.url.isNotEmpty()) "<a href=\"${esc(i.url)}\">${esc(i.title)}</a>" else if (n != null) "<a href=\"${esc(n)}\">${esc(i.title)}</a>" else "<b>${esc(i.title)}</b>"); if (i.kind == "link" && n != null) page.append(" <a href=\"${esc(n)}\">(kept text)</a>"); if (i.note.isNotEmpty()) page.append("<br>${esc(i.note)}"); if (i.ask.isNotEmpty()) page.append("<br><small>${esc(i.ask)} ${esc(i.answer)}</small>"); page.append("</li>") }; page.append("</ul>") }
        put("library.html") { page.toString().byteInputStream() } } }.isSuccess }; say(if (ok) "Everything is in that file now." else "The file could not be written.") }

private val LIBRARY = Regex("(^|/)library\\.json$"); private val LISTS = Regex("\\.(html?|csv|json|txt)$", RegexOption.IGNORE_CASE); private val OWN = Regex("(?:^|/)(files|pages)/([^/]+?)(?:/([^/]+)|\\.(txt|json))$")
/** Bookmarks, lists of links, or an archive of our own. What is in the archive lives again, also when it was deleted here since: words, files and kept pages. The way back takes away only what came with it. */
suspend fun Desk.bring(from: Uri) { val f = File(store.coming, "bring"); try {
    val name = store.nameOf(from); var got = Importer.Found(); var zip = false
    val ok = withContext(Dispatchers.IO) { runCatching { activity.contentResolver.openInputStream(from)!!.use { i -> f.outputStream().use { i.copyTo(it) } }; zip = f.inputStream().use { it.read() == 0x50 && it.read() == 0x4b }
        if (zip) ZipFile(f).use { z -> val text = { n: String -> z.getInputStream(z.getEntry(n)).use { Unpack.readText(ByteBuffer.wrap(it.readBytes())) } }; val names = z.entries().asSequence().map { it.name }.toList(); val j = names.find { LIBRARY.containsMatchIn(it) }; got = if (j != null) Importer.parse(text(j)) else Importer.Found(links = names.filter { LISTS.containsMatchIn(it) && !it.endsWith("library.html") }.flatMap { Importer.parse(text(it)).links }) }
        else { if (f.length() > 60_000_000) throw Closed("That file is too large."); got = Importer.parse(f.readText()) } }.onFailure { e -> withContext(Dispatchers.Main) { say(if (noRoom(e)) "The phone has no room to open this archive." else if (e is Closed) e.message!! else "“$name” could not be opened.") } }.isSuccess }; if (!ok) return
    val l = got.library; val was = store.lib
    if (l != null) { val r = was.restore(l); val then = r.library.tidy(); store.set(then); var full = 0; var pages = 0; val files = ArrayList<String>()
        if (zip) withContext(Dispatchers.IO) { ZipFile(f).use { z -> for (e in z.entries().asSequence().sortedByDescending { it.name.endsWith(".json") }) { val (box, id, file, end) = (OWN.find(e.name) ?: continue).destructured; if (then.items[id]?.del != 0L) continue; val to = if (box == "files" && file.isNotEmpty()) store.thing(id) else if (box == "pages" && end.isNotEmpty()) store.page(id) else continue; if (to.exists() && to.length() > 0) continue
            runCatching { z.getInputStream(e).use { i -> if (file.isNotEmpty()) { writeWhole(to) { i.copyTo(it) }; files += id } else { val t = Importer.page(i.readBytes().decodeToString(), end == "json"); if (t.isNotBlank()) { writeWhole(to) { it.write(t.encodeToByteArray()) }; pages++ } } } }.onFailure { full++ } } } }
        files.forEach { looks.drop(it) }; files.forEach { looks.ask(it) }; val n = r.added + r.revived; val undo = { store.set(store.lib.takeBack(was, then)) }
        if (full > 0) say("${count(full, "file")} could not be taken over, most likely because the phone has no room. Everything else is here.", undo = undo.takeIf { n > 0 }) else if (n > 0) say("${count(n, "thing")} brought back" + (if (r.revived > 0) ", ${r.revived} of them from what you had deleted" else "") + ".", undo = undo) else say(if (files.size + pages > 0) "${count(files.size + pages, "file")} brought back." else "You already have all of this.") }
    else if (got.links.isEmpty()) say("No links were found in that file.") else { val r = Importer.add(was, got.links); if (r.added == 0) { say("You already have all of these."); return }; val then = r.library; store.set(then); say("${count(r.added, "link")} brought along" + (if (r.skipped > 0) ", ${r.skipped} you already had" else "") + ". They return a few a day.") { store.set(store.lib.takeBack(was, then)) } }
} finally { withContext(Dispatchers.IO + NonCancellable) { f.delete() } } }
