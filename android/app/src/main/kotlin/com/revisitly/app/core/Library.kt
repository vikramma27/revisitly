package com.revisitly.app.core

import com.revisitly.app.core.Schedule.DAY
import com.revisitly.app.core.Schedule.dayOf
import com.revisitly.app.core.Schedule.memory
import com.revisitly.app.core.Schedule.recall
import kotlinx.serialization.json.*
import java.security.SecureRandom
import java.time.Instant
import java.util.Locale

/** One look at a thing: when, and how well it was remembered (0 not now, 1 gone, 2 hazy, 3 clear). */
data class Visit(val at: Long, val answer: Int)
data class Older(val f: String, val v: String, val at: Long)
data class Topic(val id: String, val at: Long, val name: String, val paper: Int = 0, val del: Long = 0, val t: Map<String, Long> = emptyMap())
data class Item(
    val id: String, val at: Long, val topic: String = "", val kind: String = "link", val title: String = "", val url: String = "", val note: String = "",
    val ask: String = "", val answer: String = "", val gist: String = "", val tags: List<String> = emptyList(), val returnAt: Long = 0, val still: Boolean = false,
    val opened: Long = 0, val del: Long = 0, val file: String = "", val log: List<Visit> = emptyList(), val older: List<Older> = emptyList(), val t: Map<String, Long> = emptyMap(),
)
/** Everything a person has saved. Never changed in place: every change makes a new one. The same rules as web/core/library.js. */
data class Library(val topics: Map<String, Topic> = emptyMap(), val items: Map<String, Item> = emptyMap())

private val random = SecureRandom()
fun newId(now: Long = System.currentTimeMillis()) = now.toString(36) + "-" + (1..6).joinToString("") { random.nextInt(36).toString(36) }

// ---------- changing: every field knows when it was changed

private fun marks(t: Map<String, Long>, at: Long, now: Long, changed: List<String>) = if (changed.isEmpty()) t else t + changed.associateWith { maxOf(now, (t[it] ?: at) + 1) }
fun Item.change(now: Long = System.currentTimeMillis(), f: Item.() -> Item): Item {
    val n = f(); val c = buildList {
        if (n.topic != topic) add("topic"); if (n.kind != kind) add("kind"); if (n.title != title) add("title"); if (n.url != url) add("url"); if (n.note != note) add("note"); if (n.ask != ask) add("ask"); if (n.answer != answer) add("answer")
        if (n.gist != gist) add("gist"); if (n.tags != tags) add("tags"); if (n.returnAt != returnAt) add("returnAt"); if (n.still != still) add("still"); if (n.opened != opened) add("opened"); if (n.del != del) add("del"); if (n.file != file) add("file")
    }
    return n.copy(t = marks(t, at, now, c))
}
fun Topic.change(now: Long = System.currentTimeMillis(), f: Topic.() -> Topic): Topic { val n = f(); return n.copy(t = marks(t, at, now, buildList { if (n.name != name) add("name"); if (n.paper != paper) add("paper"); if (n.del != del) add("del") })) }

// ---------- joining two copies: field by field, the later change wins; the person's own words that lose are kept

private val PRECIOUS = setOf("title", "note", "ask", "answer")
private class Join(val ax: Long, val at: Map<String, Long>, val bx: Long, val bt: Map<String, Long>, val base: Long) {
    val first = minOf(ax, bx); val t = LinkedHashMap<String, Long>(); val older = ArrayList<Older>()
    fun <T> pick(f: String, a: T, b: T): T {
        val ta = at[f] ?: ax; val tb = bt[f] ?: bx; val sa = text(a); val sb = text(b); val mine = ta > tb || (ta == tb && sa >= sb)
        val tw = maxOf(ta, tb); val tl = minOf(ta, tb); if (tw != first) t[f] = tw
        if (sa != sb && f in PRECIOUS && base > 0 && tl > base) { val lost = (if (mine) b else a) as String; if (lost.isNotEmpty()) older += Older(f, lost, tl) }
        return if (mine) a else b
    }
}
/** As the browser writes it down: only so that both choose the same winner when two changes carry the same time. */
private fun text(x: Any?): String = when (x) {
    is String -> buildString { append('"'); for (c in x) when { c == '"' -> append("\\\""); c == '\\' -> append("\\\\"); c == '\n' -> append("\\n"); c == '\r' -> append("\\r"); c == '\t' -> append("\\t"); c == '\b' -> append("\\b"); c.code == 12 -> append("\\f"); c < ' ' -> append("\\u%04x".format(Locale.ROOT, c.code)); else -> append(c) }; append('"') }
    is List<*> -> x.joinToString(",", "[", "]") { text(it) }
    else -> x.toString()
}
private fun join(a: Item, b: Item, base: Long): Item {
    val j = Join(a.at, a.t, b.at, b.t, base)
    val n = Item(a.id, j.first, j.pick("topic", a.topic, b.topic), j.pick("kind", a.kind, b.kind), j.pick("title", a.title, b.title), j.pick("url", a.url, b.url), j.pick("note", a.note, b.note), j.pick("ask", a.ask, b.ask), j.pick("answer", a.answer, b.answer),
        j.pick("gist", a.gist, b.gist), j.pick("tags", a.tags, b.tags), j.pick("returnAt", a.returnAt, b.returnAt), j.pick("still", a.still, b.still), j.pick("opened", a.opened, b.opened), j.pick("del", a.del, b.del), j.pick("file", a.file, b.file))
    val older = LinkedHashMap<String, Older>(); for (o in a.older + b.older + j.older) older[o.f + o.at + o.v] = o
    return n.copy(log = (a.log + b.log).distinct().sortedWith(ORDER), older = older.values.sortedBy { it.at }.takeLast(12), t = j.t)
}
private fun join(a: Topic, b: Topic, base: Long): Topic { val j = Join(a.at, a.t, b.at, b.t, base); return Topic(a.id, j.first, j.pick("name", a.name, b.name), j.pick("paper", a.paper, b.paper), j.pick("del", a.del, b.del), j.t) }

/** Joins two copies. Who asks first makes no difference, and joining again changes nothing. [base]: when both were last the same. */
fun merge(a: Library, b: Library, base: Long = 0) = Library(
    LinkedHashMap(a.topics).also { m -> for ((id, y) in b.topics) m[id] = m[id]?.let { join(it, y, base) } ?: y },
    LinkedHashMap(a.items).also { m -> for ((id, y) in b.items) m[id] = m[id]?.let { join(it, y, base) } ?: y },
)

/** What was deleted a month ago loses its words; for a year the bare fact is kept, so that no old device brings it back. */
fun Library.tidy(now: Long = System.currentTimeMillis()): Library = Library(
    topics.filterValues { it.del == 0L || now - it.del <= 400 * DAY }.mapValues { (_, x) -> if (x.del > 0 && now - x.del > 30 * DAY && x.name.isNotEmpty()) x.copy(name = "") else x },
    items.filterValues { it.del == 0L || now - it.del <= 400 * DAY }.mapValues { (_, x) -> if (x.del > 0 && now - x.del > 30 * DAY && (x.title.isNotEmpty() || x.note.isNotEmpty())) Item(x.id, x.at, x.topic, del = x.del, t = x.t) else x },
)

// ---------- looking

val Library.shownTopics: List<Topic> get() = topics.values.filter { it.del == 0L }.sortedWith(compareBy({ it.at }, { it.id }))
val Library.shown: List<Item> get() = items.values.filter { it.del == 0L }.sortedWith(compareByDescending<Item> { it.at }.thenBy { it.id })
fun Library.inTopic(id: String) = shown.filter { it.topic == id }
val Library.trash: List<Item> get() = items.values.filter { it.del > 0 && (it.title.isNotEmpty() || it.note.isNotEmpty()) }.sortedByDescending { it.del }

val Item.memory: Schedule.Memory get() { val m = memory(id, at, log); return if (returnAt > 0 && (t["returnAt"] ?: at) > (log.maxOfOrNull { it.at } ?: 0)) m.copy(due = returnAt) else m }
/** 0 to 1: how clearly it is probably still remembered. */
fun Item.clarity(now: Long): Double { val m = memory; return if (m.visits > 0) recall((now - m.last).toDouble() / DAY, m.s) else 1.0 }

data class Today(val items: List<Item>, val waiting: Int, val done: Int)
/** Who has come back. At most [limit] a day, the ones about to be forgotten first; what was looked at today counts. */
fun Library.today(now: Long, zone: Int, limit: Int = 7): Today {
    class Due(val i: Item, val due: Long, val r: Double)
    val day = dayOf(now, zone); val due = ArrayList<Due>(); var done = 0
    for (i in items.values) {
        if (i.del > 0) continue; if (i.log.any { dayOf(it.at, zone) == day }) done++
        if (i.still) continue; val m = i.memory; if (dayOf(m.due, zone) <= day) due += Due(i, m.due, if (m.visits > 0) recall((now - m.last).toDouble() / DAY, m.s) else 2.0)
    }
    due.sortWith(compareBy<Due>({ it.r }, { it.due }, { it.i.id }))
    val room = if (limit > 0) maxOf(0, limit - done) else due.size
    return Today(due.take(room).map { it.i }, maxOf(0, due.size - room), done)
}
/** The coming days: who returns on each. The first is tomorrow. */
fun Library.coming(now: Long, zone: Int, n: Int = 30): List<List<Item>> { val day = dayOf(now, zone); val out = List(n) { ArrayList<Item>() }; for (i in items.values) { if (i.del > 0 || i.still) continue; val k = dayOf(i.memory.due, zone) - day - 1; if (k in 0 until n) out[k.toInt()] += i }; return out }

// ---------- reading and writing: our own files, and those of the first Revisitly

private fun JsonElement?.str(n: Int): String = ((this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content ?: "").take(n)
private fun JsonElement?.num(): Long = (this as? JsonPrimitive)?.let { if (it is JsonNull) 0 else it.longOrNull ?: it.doubleOrNull?.takeIf { d -> d.isFinite() }?.toLong() ?: if (it.booleanOrNull == true) 1 else 0 } ?: 0
private fun JsonElement?.flag(): Boolean = (this as? JsonPrimitive)?.let { if (it is JsonNull) false else if (it.isString) it.content.isNotEmpty() else it.booleanOrNull ?: ((it.doubleOrNull ?: 0.0) != 0.0) } ?: (this != null && this !is JsonNull)
private fun JsonElement?.isNum() = (this as? JsonPrimitive)?.let { !it.isString && it.doubleOrNull != null } ?: false
private val FIELDS = setOf("topic", "kind", "title", "url", "note", "ask", "answer", "gist", "tags", "returnAt", "still", "opened", "del", "file")
private fun times(e: JsonElement?, only: Set<String>) = (e as? JsonObject)?.filter { (k, v) -> k in only && v.isNum() }?.mapValues { it.value.num() } ?: emptyMap()
private val WEB = Regex("^https?:", RegexOption.IGNORE_CASE)
private fun ms(e: JsonElement?): Long = runCatching { Instant.parse(e.str(60)).toEpochMilli() }.getOrDefault(0)

/** null: this is no library. Takes only what we know, in the right shape: a file may come from anywhere. */
fun readLibrary(json: JsonElement): Library? {
    val o = ((json as? JsonObject)?.get("library") ?: json) as? JsonObject ?: return null
    val ts = o["topics"]; val its = o["items"]
    if (o["v"].num() == 2L && ts is JsonObject && its is JsonObject) {
        val topics = LinkedHashMap<String, Topic>(); val items = LinkedHashMap<String, Item>()
        for (e in ts.values) { val x = e as? JsonObject ?: continue; val id = x["id"].str(200); if (id.isEmpty() || !x["at"].isNum()) continue; topics[id] = Topic(id, x["at"].num(), x["name"].str(200), x["paper"].num().toInt() and 7, x["del"].num(), times(x["t"], setOf("name", "paper", "del"))) }
        for (e in its.values) { val x = e as? JsonObject ?: continue; val id = x["id"].str(200); if (id.isEmpty() || !x["at"].isNum()) continue
            items[id] = Item(id, x["at"].num(), x["topic"].str(200), x["kind"].str(20).takeIf { it in setOf("link", "note", "file") } ?: "link", x["title"].str(1000), x["url"].str(4000).takeIf { WEB.containsMatchIn(it) } ?: "", x["note"].str(100_000), x["ask"].str(4000), x["answer"].str(8000), x["gist"].str(4000),
                (x["tags"] as? JsonArray)?.map { it.str(60) }?.filter { it.isNotEmpty() }?.take(20) ?: emptyList(), x["returnAt"].num(), x["still"].flag(), x["opened"].num(), x["del"].num(), x["file"].str(400),
                (x["log"] as? JsonArray)?.mapNotNull { v -> (v as? JsonArray)?.takeIf { it.size >= 2 && it[0].num() > 0 && it[1].isNum() && it[1].num() in 0..3 }?.let { Visit(it[0].num(), it[1].num().toInt()) } } ?: emptyList(),
                (x["older"] as? JsonArray)?.mapNotNull { v -> (v as? JsonObject)?.takeIf { it["f"].str(20) in PRECIOUS && it["at"].num() > 0 }?.let { Older(it["f"].str(20), it["v"].str(100_000), it["at"].num()) } }?.takeLast(12) ?: emptyList(), times(x["t"], FIELDS)) }
        return Library(topics, items)
    }
    if (ts is JsonArray) {
        val colours = listOf("#2F6B52", "#B8752A", "#6C5B8F", "#3B7187"); val papers = listOf(2, 1, 5, 3); val whole = ms(o["updatedAt"]); val topics = LinkedHashMap<String, Topic>(); val items = LinkedHashMap<String, Item>()
        fun time(e: JsonElement?) = ms(e).takeIf { it != 0L } ?: whole
        for (e in ts) { val x = e as? JsonObject ?: continue; val id = x["id"].str(200); if (id.isEmpty() || x["deleted"].flag()) continue; topics[id] = Topic(id, time(x["createdAt"]), x["title"].str(200), papers[maxOf(0, colours.indexOf(x["color"].str(20)))])
            for (q in x["resources"] as? JsonArray ?: JsonArray(emptyList())) { val r = q as? JsonObject ?: continue; val rid = r["id"].str(200); if (rid.isEmpty()) continue; val made = time(r["createdAt"]); val was = time(r["updatedAt"]); val url = r["url"].str(4000); val next = r["nextReviewAt"].str(60)
                items[rid] = Item(rid, made, id, if (url.isNotEmpty()) "link" else if (r["kind"].str(20) in setOf("file", "pdf")) "file" else "note", r["title"].str(1000), if (WEB.containsMatchIn(url)) url else "", r["note"].str(100_000), tags = (r["tags"] as? JsonArray)?.map { it.str(200) } ?: emptyList(),
                    opened = if (r["status"].str(20).let { it.isNotEmpty() && it != "unread" }) was else 0, returnAt = if (next.isNotEmpty()) time(r["nextReviewAt"]) else 0, t = if (next.isNotEmpty()) mapOf("returnAt" to maxOf(was, made + 1)) else emptyMap()) } }
        return Library(topics, items)
    }
    return null
}
fun Library.write(): JsonObject = buildJsonObject {
    put("v", 2)
    putJsonObject("topics") { for (x in topics.values) putJsonObject(x.id) { put("id", x.id); put("at", x.at); put("name", x.name); put("paper", x.paper); put("del", x.del); putJsonObject("t") { x.t.forEach { (k, v) -> put(k, v) } } } }
    putJsonObject("items") { for (x in items.values) putJsonObject(x.id) {
        put("id", x.id); put("at", x.at); put("topic", x.topic); put("kind", x.kind); put("title", x.title); put("url", x.url); put("note", x.note); put("ask", x.ask); put("answer", x.answer); put("gist", x.gist); putJsonArray("tags") { x.tags.forEach { add(it) } }
        put("returnAt", x.returnAt); put("still", x.still); put("opened", x.opened); put("del", x.del); put("file", x.file); putJsonArray("log") { x.log.forEach { v -> addJsonArray { add(v.at); add(v.answer) } } }
        putJsonArray("older") { x.older.forEach { v -> addJsonObject { put("f", v.f); put("v", v.v); put("at", v.at) } } }; putJsonObject("t") { x.t.forEach { (k, v) -> put(k, v) } } } }
}
