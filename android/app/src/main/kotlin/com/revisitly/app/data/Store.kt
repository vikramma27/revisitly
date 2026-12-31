package com.revisitly.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.OsConstants
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.revisitly.app.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.TimeZone

data class Prefs(
    val started: Boolean = false, val sky: String = "clock", val limit: Int = 7, val sound: Boolean = true, val still: Boolean = false,
    /** When it may call, in minutes after midnight; -1: never. */ val call: Int = -1,
    val name: String = "", val email: String = "", val synced: Long = 0, val lastTopic: String = "", val copies: Boolean = true,
    /** The phone's own AI may write suggestions. Only a person who says that they are 18 or older can switch it on. */ val helper: Boolean = false,
    /** Has folded a page with the finger: it need not be told any more. */ val flicked: Boolean = false,
    /** This phone may be counted (Count.kt). */ val count: Boolean = true,
    /** On which days it calls (one bit each, Monday first), at which hour at weekends (-1: the same), and once more in the evening if something still waits. */ val days: Int = 127, val weekend: Int = -1, val again: Boolean = false,
    /** On a day on which nothing came back it calls with one saved thing. */ val quiet: Boolean = true,
) { val calls get() = Calls(call, days, weekend, again) }

/** There is no room left on the phone. */
fun noRoom(e: Throwable): Boolean = generateSequence(e) { it.cause }.take(9).any { it is ErrnoException && (it.errno == OsConstants.ENOSPC || it.errno == OsConstants.EDQUOT) }
/** Writes a file so that it is there as a whole or not at all: a full phone leaves neither half a file nor an old one that is spoiled. */
fun writeWhole(f: File, write: (OutputStream) -> Unit) { val n = File(f.path + ".new"); try { n.outputStream().use(write); if (!n.renameTo(f)) throw IOException("Not renamed") } catch (e: Throwable) { n.delete(); throw e } }

/** The library on this phone. Everything is kept here; the screen sees each change at once, the file follows a moment later. */
class Store(private val c: Context, val scope: CoroutineScope) {
    var lib by mutableStateOf(Library()); private set
    var prefs by mutableStateOf(Prefs()); private set
    var ready by mutableStateOf(false); private set
    /** Something to tell the person when the screen opens. */
    var trouble by mutableStateOf<String?>(null)
    private val sp = c.getSharedPreferences("revisitly", Context.MODE_PRIVATE); private val main = File(c.filesDir, "library.json"); private val one = Mutex(); private var later: Job? = null; private var again: Job? = null; private var dirty = false
    /** What was changed last could not be written down, most likely because the phone is full. It is tried again until it works. */
    var broken by mutableStateOf(false); private set
    private val before = File(c.filesDir, "library-before.json")
    private val places = c.getSharedPreferences("places", Context.MODE_PRIVATE)
    /** Told after every change made by the person (not after a sync). */
    var onChange: () -> Unit = {}

    init {
        prefs = Prefs(sp.getBoolean("started", false), sp.getString("sky", "clock")!!, sp.getInt("limit", 7), sp.getBoolean("sound", true), sp.getBoolean("still", false), sp.getInt("call", -1), sp.getString("name", "")!!, sp.getString("email", "")!!, sp.getLong("synced", 0), sp.getString("lastTopic", "")!!, sp.getBoolean("copies", true), sp.getBoolean("helper", false), sp.getBoolean("flicked", false), sp.getBoolean("count", true), sp.getInt("days", 127), sp.getInt("weekend", -1), sp.getBoolean("again", false), /* who chose an hour before there were calls on quiet days agreed to fewer */ sp.getBoolean("quiet", sp.getInt("call", -1) < 0))
        scope.launch {
            val got = withContext(Dispatchers.IO) { runCatching { if (!main.exists() && !File(main.path + ".bak").exists()) Library() else readLibrary(Json.parseToJsonElement(AtomicFile(main).readFully().decodeToString())) }.getOrNull() }
            if (got == null) { withContext(Dispatchers.IO) { runCatching { main.copyTo(File(c.filesDir, "library-unreadable-${System.currentTimeMillis()}.json"), true) } }; trouble = "Your library file could not be read. It was put aside, not deleted." }
            // Better the library as it was before the last update than an empty one.
            val old = if (got != null) null else withContext(Dispatchers.IO) { runCatching { readLibrary(Json.parseToJsonElement(before.readText())) }.getOrNull() }; if (old != null) { trouble = "Your library file could not be read. It was put aside, and you see the library as it was before the last update."; dirty = true }
            lib = merge((got ?: old)?.tidy() ?: Library(), lib); ready = true; if (dirty) flush()
        }
    }
    /** A second copy of the library, made just before a new version takes over. */
    fun before() { if (main.length() > 0) writeWhole(before) { o -> main.inputStream().use { it.copyTo(o) } } }
    suspend fun awaitReady() { while (!ready) delay(15) }

    fun set(l: Library, quietly: Boolean = false) { if (l == lib) return; lib = l; dirty = true; later?.cancel(); later = scope.launch { delay(250); flush() }; if (!quietly) onChange() }
    suspend fun flush() { one.withLock {
        if (!dirty || !ready) return@withLock; val l = lib; dirty = false
        val kept = withContext(Dispatchers.IO + NonCancellable) { val f = AtomicFile(main); var o: FileOutputStream? = null; try { val b = l.write().toString().encodeToByteArray(); o = f.startWrite(); o.write(b); f.finishWrite(o); main.length() == b.size.toLong() } catch (e: Exception) { o?.let { f.failWrite(it) }; false } }
        if (kept) { broken = false; return@withLock }; dirty = true; broken = true; if (again?.isActive != true) again = scope.launch { while (dirty) { delay(20_000); flush() } }
    } }
    fun pref(f: Prefs.() -> Prefs) { val p = prefs.f(); prefs = p; sp.edit { putBoolean("started", p.started); putString("sky", p.sky); putInt("limit", p.limit); putBoolean("sound", p.sound); putBoolean("still", p.still); putInt("call", p.call); putString("name", p.name); putString("email", p.email); putLong("synced", p.synced); putString("lastTopic", p.lastTopic); putBoolean("copies", p.copies); putBoolean("helper", p.helper); putBoolean("flicked", p.flicked); putBoolean("count", p.count); putInt("days", p.days); putInt("weekend", p.weekend); putBoolean("again", p.again); putBoolean("quiet", p.quiet) } }

    // ---------- what a person does
    fun item(id: String) = lib.items[id]?.takeIf { it.del == 0L }
    fun topic(id: String) = lib.topics[id]?.takeIf { it.del == 0L }
    fun freePaper(): Int { val used = lib.shownTopics.map { it.paper }.toSet(); return listOf(0, 3, 1, 4, 2, 5, 6, 7).find { it !in used } ?: (lib.shownTopics.size % 8) }
    fun addTopic(name: String, paper: Int = freePaper()): Topic { val now = System.currentTimeMillis(); val t = Topic(newId(now), now, name.trim().take(80), paper); set(lib.copy(topics = lib.topics + (t.id to t))); return t }
    fun addItem(i: Item): Item { set(lib.copy(items = lib.items + (i.id to i))); return i }
    fun edit(id: String, f: Item.() -> Item) { val i = lib.items[id] ?: return; set(lib.copy(items = lib.items + (id to i.change(f = f)))) }
    fun editTopic(id: String, f: Topic.() -> Topic) { val t = lib.topics[id] ?: return; set(lib.copy(topics = lib.topics + (id to t.change(f = f)))) }
    /** The last answer does not count. */
    fun unanswer(id: String, at: Long) { val i = lib.items[id] ?: return; set(lib.copy(items = lib.items + (id to i.copy(log = i.log.filter { it.at != at }, undone = (i.undone + at).takeLast(40))))) }
    fun answer(id: String, g: Int, now: Long = System.currentTimeMillis()) { val i = lib.items[id] ?: return; val n = if (g > 0 && i.opened == 0L) i.change(now) { copy(opened = now) } else i; set(lib.copy(items = lib.items + (id to n.copy(log = n.log + Visit(now, g))))) }
    /** The topic goes; its things move to another one, or go with it. Gives the way back. */
    fun dropTopic(id: String, moveTo: String?): () -> Unit {
        val now = System.currentTimeMillis(); val mine = lib.inTopic(id).map { it.id }; val t = lib.topics[id] ?: return {}
        set(Library(lib.topics + (id to t.change(now) { copy(del = now) }), lib.items.mapValues { (k, i) -> if (k in mine) i.change(now) { if (moveTo != null) copy(topic = moveTo) else copy(del = now) } else i }))
        return { val l = lib; set(Library(l.topics.mapValues { (k, x) -> if (k == id) x.change { copy(del = 0) } else x }, l.items.mapValues { (k, i) -> if (k in mine) i.change { copy(topic = id, del = 0) } else i })) }
    }
    suspend fun wipe() { later?.cancel(); again?.cancel(); lib = Library(); dirty = false; one.withLock { withContext(Dispatchers.IO) { c.filesDir.listFiles()?.filter { it.name.startsWith("library") || it.name == "things" || it.name == "pages" || it.name == "looks" || it.name == "coming" }?.forEach { it.deleteRecursively() }; c.cacheDir.resolve("share").deleteRecursively() } }; broken = false; begun.clear(); val counted = prefs.count; sp.edit { clear(); putBoolean("count", counted) }; places.edit { clear() }; prefs = Prefs(count = counted); onChange() }

    // ---------- files and kept copies of pages: only on this phone
    private fun safe(id: String) = id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(80).ifEmpty { "x" }
    fun thing(id: String) = File(File(c.filesDir, "things").apply { mkdirs() }, safe(id))
    fun page(id: String) = File(File(c.filesDir, "pages").apply { mkdirs() }, safe(id) + ".txt")
    fun nameOf(u: Uri): String = runCatching { c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull() ?: u.lastPathSegment?.substringAfterLast('/') ?: "File"
    /** What belongs to nothing any more is removed. What nobody knows goes only after a day, for it may have been saved this moment, and never while there is a library that could not be read: it may belong to that one. */
    suspend fun sweep() { val l = lib; val mine = begun.files(); withContext(Dispatchers.IO) { val now = System.currentTimeMillis(); val all = l.items.values.associateBy { safe(it.id) }; val lost = c.filesDir.listFiles().orEmpty().any { it.name.startsWith("library-unreadable") }
        for (d in listOf("things", "pages", "looks")) File(c.filesDir, d).listFiles()?.forEach { f -> val i = all[f.name.substringBefore('.')]; if (if (i == null) !lost && now - f.lastModified() > Schedule.DAY else i.del > 0 && now - i.del > 31 * Schedule.DAY) f.delete() }
        coming.listFiles()?.forEach { f -> if (f.name !in mine && now - f.lastModified() > Schedule.DAY) f.delete() }; File(c.cacheDir, "share").listFiles()?.forEach { if (now - it.lastModified() > Schedule.DAY) it.deleteRecursively() } } }
    /** Everything that was deleted goes for good, with its files. The bare fact stays, so that no other device brings it back. */
    suspend fun empty(): Set<String> { val gone = lib.trash.map { it.id }.toSet(); set(lib.copy(items = lib.items.mapValues { (k, i) -> if (k in gone) i.change { copy(title = "", url = "", note = "", ask = "", answer = "", gist = "", tags = emptyList(), file = "", by = "", text = "") }.copy(marks = emptyList(), older = emptyList()) else i })); flush()
        withContext(Dispatchers.IO) { val all = gone.map { safe(it) }.toSet(); for (d in listOf("things", "pages", "looks")) File(c.filesDir, d).listFiles()?.forEach { if (it.name.substringBefore('.') in all) it.delete() } }; places.edit { gone.forEach { remove(it) } }; return gone }

    // ---------- where somebody stopped, only on this phone
    /** A page of a PDF, a passage of a text. 0: at the beginning. */
    fun place(id: String): Int = places.getString(id, null)?.substringBefore(' ')?.toIntOrNull() ?: 0
    /** The newest three hundred stay. */
    fun keepPlace(id: String, at: Int) { places.edit { if (at > 0) putString(id, "$at ${System.currentTimeMillis()}") else remove(id) }; val all = places.all; if (all.size > 300) places.edit { all.entries.sortedBy { (it.value as? String)?.substringAfter(' ')?.toLongOrNull() ?: 0 }.take(all.size - 300).forEach { remove(it.key) } } }

    // ---------- what is on its way into the library
    /** Files that were chosen, taken or recorded and are not saved yet. */
    val coming get() = File(c.filesDir, "coming").apply { mkdirs() }
    val begun by lazy { Begun(coming, scope) }
    companion object { val zone: Int get() = -TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000 }
}

/** Something that was begun and not saved: what was typed, picked or recorded, and where it was to go. */
@Serializable data class Aside(val id: String, val text: String = "", val title: String = "", val note: String = "", val topic: String = "", val back: Int = 1, val on: Long = 0, val files: List<Pick> = emptyList()) { val blank get() = text.isBlank() && title.isBlank() && note.isBlank() && files.isEmpty() }
/** A file in the folder of what is coming, and the name it had. */
@Serializable data class Pick(val file: String, val name: String)
/** All that waits to be saved, the newest last. It is written down, so that it is still there when the app was ended in between. */
class Begun(private val dir: File, private val scope: CoroutineScope) {
    private val file = File(dir, "begun.json"); private val json = Json { ignoreUnknownKeys = true }; private val one = Mutex()
    private var all: List<Aside> = runCatching { json.decodeFromString<List<Aside>>(file.readText()) }.getOrDefault(emptyList()).map { a -> a.copy(files = a.files.filter { File(dir, it.file).length() > 0 }) }.filter { !it.blank }
    /** Saved in this run of the app, though the library with it could not be written down yet. If the app ends before that, it is offered once more. */
    val over = HashSet<String>()
    val last get() = all.lastOrNull { it.id !in over }
    fun files(): Set<String> = all.flatMap { a -> a.files.map { it.file } }.toSet() + file.name
    fun put(a: Aside) { if (a.blank) return drop(a.id); if (all.find { it.id == a.id } == a) return; all = all.filter { it.id != a.id } + a; write() }
    fun drop(id: String) { if (all.none { it.id == id }) return; all = all.filter { it.id != id }; write() }
    fun clear() { all = emptyList() }
    private fun write() { scope.launch { one.withLock { val now = all; withContext(Dispatchers.IO + NonCancellable) { runCatching { dir.mkdirs(); writeWhole(file) { it.write(json.encodeToString(now).encodeToByteArray()) } } } } } }
}
