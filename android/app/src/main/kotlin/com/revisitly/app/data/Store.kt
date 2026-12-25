package com.revisitly.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.revisitly.app.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.File
import java.util.TimeZone

data class Prefs(
    val started: Boolean = false, val sky: String = "clock", val limit: Int = 7, val sound: Boolean = true, val still: Boolean = false,
    /** When it may call, in minutes after midnight; -1: never. */ val call: Int = -1,
    val name: String = "", val email: String = "", val synced: Long = 0, val lastTopic: String = "", val copies: Boolean = true,
    /** The phone's own AI may write suggestions. Only a person who says that they are 18 or older can switch it on. */ val helper: Boolean = false,
    /** Has folded a page with the finger: it need not be told any more. */ val flicked: Boolean = false,
)

/** The library on this phone. Everything is kept here; the screen sees each change at once, the file follows a moment later. */
class Store(private val c: Context, val scope: CoroutineScope) {
    var lib by mutableStateOf(Library()); private set
    var prefs by mutableStateOf(Prefs()); private set
    var ready by mutableStateOf(false); private set
    /** Something to tell the person when the screen opens. */
    var trouble by mutableStateOf<String?>(null)
    private val sp = c.getSharedPreferences("revisitly", Context.MODE_PRIVATE); private val main = File(c.filesDir, "library.json"); private val one = Mutex(); private var later: Job? = null; private var dirty = false
    /** Told after every change made by the person (not after a sync). */
    var onChange: () -> Unit = {}

    init {
        prefs = Prefs(sp.getBoolean("started", false), sp.getString("sky", "clock")!!, sp.getInt("limit", 7), sp.getBoolean("sound", true), sp.getBoolean("still", false), sp.getInt("call", -1), sp.getString("name", "")!!, sp.getString("email", "")!!, sp.getLong("synced", 0), sp.getString("lastTopic", "")!!, sp.getBoolean("copies", true), sp.getBoolean("helper", false), sp.getBoolean("flicked", false))
        scope.launch {
            val got = withContext(Dispatchers.IO) { runCatching { if (!main.exists() && !File(main.path + ".bak").exists()) Library() else readLibrary(Json.parseToJsonElement(AtomicFile(main).readFully().decodeToString())) }.getOrNull() }
            if (got == null) { withContext(Dispatchers.IO) { runCatching { main.copyTo(File(c.filesDir, "library-unreadable-${System.currentTimeMillis()}.json"), true) } }; trouble = "Your library file could not be read. It was put aside, not deleted." }
            lib = merge(got?.tidy() ?: Library(), lib); ready = true
        }
    }
    suspend fun awaitReady() { while (!ready) delay(15) }

    fun set(l: Library, quietly: Boolean = false) { if (l == lib) return; lib = l; dirty = true; later?.cancel(); later = scope.launch { delay(250); flush() }; if (!quietly) onChange() }
    suspend fun flush() = one.withLock {
        if (!dirty || !ready) return@withLock; val l = lib; dirty = false
        withContext(Dispatchers.IO + NonCancellable) { val f = AtomicFile(main); val o = f.startWrite(); try { o.write(l.write().toString().encodeToByteArray()); f.finishWrite(o) } catch (e: Exception) { f.failWrite(o); dirty = true; trouble = "The phone has no room left for your library. Free some space, please." } }
    }
    fun pref(f: Prefs.() -> Prefs) { val p = prefs.f(); prefs = p; sp.edit { putBoolean("started", p.started); putString("sky", p.sky); putInt("limit", p.limit); putBoolean("sound", p.sound); putBoolean("still", p.still); putInt("call", p.call); putString("name", p.name); putString("email", p.email); putLong("synced", p.synced); putString("lastTopic", p.lastTopic); putBoolean("copies", p.copies); putBoolean("helper", p.helper); putBoolean("flicked", p.flicked) } }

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
    suspend fun wipe() { later?.cancel(); lib = Library(); dirty = false; one.withLock { withContext(Dispatchers.IO) { c.filesDir.listFiles()?.filter { it.name.startsWith("library") || it.name == "things" || it.name == "pages" || it.name == "looks" }?.forEach { it.deleteRecursively() }; c.cacheDir.resolve("share").deleteRecursively() } }; sp.edit { clear() }; prefs = Prefs(); onChange() }

    // ---------- files and kept copies of pages: only on this phone
    private fun safe(id: String) = id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(80).ifEmpty { "x" }
    fun thing(id: String) = File(File(c.filesDir, "things").apply { mkdirs() }, safe(id))
    fun page(id: String) = File(File(c.filesDir, "pages").apply { mkdirs() }, safe(id) + ".txt")
    fun nameOf(u: Uri): String = runCatching { c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull() ?: u.lastPathSegment?.substringAfterLast('/') ?: "File"
    suspend fun take(u: Uri, id: String): Boolean = withContext(Dispatchers.IO) { runCatching { val f = thing(id); val o = File(f.path + ".new"); c.contentResolver.openInputStream(u)!!.use { i -> o.outputStream().use { i.copyTo(it) } }; o.renameTo(f) }.getOrDefault(false) }
    /** What belongs to nothing any more is removed. */
    suspend fun sweep() = withContext(Dispatchers.IO) { val l = lib; for (d in listOf("things", "pages", "looks")) File(c.filesDir, d).listFiles()?.forEach { f -> val id = f.name.substringBeforeLast('.'); val i = l.items.values.find { safe(it.id) == id }; if (i == null || (i.del > 0 && System.currentTimeMillis() - i.del > 31 * Schedule.DAY)) f.delete() } }
    companion object { val zone get() = -TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000 }
}
