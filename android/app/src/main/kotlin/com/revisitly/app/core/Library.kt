package com.revisitly.app.core

import com.revisitly.app.core.Schedule.DAY
import com.revisitly.app.core.Schedule.dayOf
import com.revisitly.app.core.Schedule.memory
import com.revisitly.app.core.Schedule.recall
import kotlinx.serialization.json.*
import java.security.SecureRandom
import java.time.Instant
import java.util.Locale
import kotlin.math.ln
import kotlin.math.sqrt

/** One look at a thing: when, and how well it was remembered (0 not now, 1 gone, 2 hazy, 3 clear). */
data class Visit(val at: Long, val answer: Int)
data class Older(val f: String, val v: String, val at: Long)
/** Something marked in a thing. [where]: t83 a second, p4 a page, b12 a paragraph, c2:7:3 a cell (sheet, row, column). [gone]: taken away again. */
data class Mark(val at: Long, val where: String, val words: String, val gone: Boolean = false)
/** [until]: the day by which it has to be known, 0 when there is none. */
data class Topic(val id: String, val at: Long, val name: String, val paper: Int = 0, val del: Long = 0, val until: Long = 0, val t: Map<String, Long> = emptyMap())
data class Item(
    val id: String, val at: Long, val topic: String = "", val kind: String = "link", val title: String = "", val url: String = "", val note: String = "",
    val ask: String = "", val answer: String = "", val gist: String = "", val tags: List<String> = emptyList(), val returnAt: Long = 0, val still: Boolean = false,
    val opened: Long = 0, val del: Long = 0, val file: String = "", val by: String = "", val mins: Int = 0, val text: String = "", val marks: List<Mark> = emptyList(), val log: List<Visit> = emptyList(), val older: List<Older> = emptyList(), val t: Map<String, Long> = emptyMap(),
    /** Answers that were taken back, by their time: no other copy may bring them again. */
    val undone: List<Long> = emptyList(),
)
/** Everything a person has saved. Never changed in place: every change makes a new one. The same rules as web/core/library.js. */
data class Library(val topics: Map<String, Topic> = emptyMap(), val items: Map<String, Item> = emptyMap())

private val random = SecureRandom()
fun newId(now: Long = System.currentTimeMillis()) = now.toString(36) + "-" + (1..6).joinToString("") { random.nextInt(36).toString(36) }

// ---------- changing: every field knows when it was changed

private fun stamps(t: Map<String, Long>, at: Long, now: Long, changed: List<String>) = if (changed.isEmpty()) t else t + changed.associateWith { maxOf(now, (t[it] ?: at) + 1) }
fun Item.change(now: Long = System.currentTimeMillis(), f: Item.() -> Item): Item {
    val n = f(); val c = buildList {
        if (n.topic != topic) add("topic"); if (n.kind != kind) add("kind"); if (n.title != title) add("title"); if (n.url != url) add("url"); if (n.note != note) add("note"); if (n.ask != ask) add("ask"); if (n.answer != answer) add("answer")
        if (n.gist != gist) add("gist"); if (n.tags != tags) add("tags"); if (n.returnAt != returnAt) add("returnAt"); if (n.still != still) add("still"); if (n.opened != opened) add("opened"); if (n.del != del) add("del"); if (n.file != file) add("file"); if (n.by != by) add("by"); if (n.mins != mins) add("mins"); if (n.text != text) add("text")
    }
    return n.copy(t = stamps(t, at, now, c))
}
fun Topic.change(now: Long = System.currentTimeMillis(), f: Topic.() -> Topic): Topic { val n = f(); return n.copy(t = stamps(t, at, now, buildList { if (n.name != name) add("name"); if (n.paper != paper) add("paper"); if (n.del != del) add("del"); if (n.until != until) add("until") })) }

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
    is String -> buildString { append('"'); x.forEachIndexed { i, c -> when { c == '"' -> append("\\\""); c == '\\' -> append("\\\\"); c == '\n' -> append("\\n"); c == '\r' -> append("\\r"); c == '\t' -> append("\\t"); c == '\b' -> append("\\b"); c.code == 12 -> append("\\f"); c < ' ' -> append("\\u%04x".format(Locale.ROOT, c.code)); c.isHighSurrogate() && x.getOrNull(i + 1)?.isLowSurrogate() != true || c.isLowSurrogate() && x.getOrNull(i - 1)?.isHighSurrogate() != true -> append("\\u%04x".format(Locale.ROOT, c.code)); else -> append(c) } }; append('"') }
    is Mark -> if (x.gone) "[${x.at},${text(x.where)},\"\",1]" else "[${x.at},${text(x.where)},${text(x.words)}]"
    is List<*> -> x.joinToString(",", "[", "]") { text(it) }
    else -> x.toString()
}
private fun join(a: Item, b: Item, base: Long): Item {
    val j = Join(a.at, a.t, b.at, b.t, base)
    val n = Item(a.id, j.first, j.pick("topic", a.topic, b.topic), j.pick("kind", a.kind, b.kind), j.pick("title", a.title, b.title), j.pick("url", a.url, b.url), j.pick("note", a.note, b.note), j.pick("ask", a.ask, b.ask), j.pick("answer", a.answer, b.answer),
        j.pick("gist", a.gist, b.gist), j.pick("tags", a.tags, b.tags), j.pick("returnAt", a.returnAt, b.returnAt), j.pick("still", a.still, b.still), j.pick("opened", a.opened, b.opened), j.pick("del", a.del, b.del), j.pick("file", a.file, b.file), j.pick("by", a.by, b.by), j.pick("mins", a.mins, b.mins), j.pick("text", a.text, b.text))
    val older = LinkedHashMap<String, Older>(); for (o in a.older + b.older + j.older) older[o.f + o.at + o.v] = o
    // One that was taken away on either side stays away.
    val marks = LinkedHashMap<Long, Mark>(); for (m in a.marks + b.marks) { val h = marks[m.at]; if (h == null || m.gone && !h.gone || m.gone == h.gone && text(m) > text(h)) marks[m.at] = m }
    val undone = (a.undone + b.undone).distinct().sorted(); val off = undone.toSet()
    return n.copy(undone = undone.takeLast(40), marks = marks.values.sortedBy { it.at }, log = (a.log + b.log).distinct().filter { it.at !in off }.sortedWith(ORDER), older = older.values.sortedBy { it.at }.takeLast(12), t = j.t)
}
private fun join(a: Topic, b: Topic, base: Long): Topic { val j = Join(a.at, a.t, b.at, b.t, base); return Topic(a.id, j.first, j.pick("name", a.name, b.name), j.pick("paper", a.paper, b.paper), j.pick("del", a.del, b.del), j.pick("until", a.until, b.until), j.t) }

/** Joins two copies. Who asks first makes no difference, and joining again changes nothing. [base]: when both were last the same. */
fun merge(a: Library, b: Library, base: Long = 0) = Library(
    LinkedHashMap(a.topics).also { m -> for ((id, y) in b.topics) m[id] = m[id]?.let { join(it, y, base) } ?: y },
    LinkedHashMap(a.items).also { m -> for ((id, y) in b.items) m[id] = m[id]?.let { join(it, y, base) } ?: y },
)

/** What a kept copy brought along: [added] things, [revived] ones. */
class Restored(val library: Library, val added: Int, val revived: Int)
/** Takes a kept copy back in. What is in it lives again, also when it was deleted here since. */
fun Library.restore(copy: Library, now: Long = System.currentTimeMillis()): Restored {
    val all = merge(this, copy); val ts = LinkedHashMap(all.topics); val its = LinkedHashMap(all.items); var added = 0; var revived = 0
    for ((id, x) in copy.topics) { val had = topics[id] ?: continue; val y = ts.getValue(id); if (x.del == 0L && y.del > 0) ts[id] = y.change(now) { if (had.name.isEmpty()) copy(name = x.name, paper = x.paper, until = x.until, del = 0) else copy(del = 0) } }
    for ((id, x) in copy.items) { if (x.del > 0) continue; val had = items[id]; if (had == null) { added++; continue }; val y = its.getValue(id); if (had.del > 0) revived++; if (y.del == 0L) continue
        its[id] = if (had.title.isEmpty() && had.note.isEmpty()) y.change(now) { x.copy(at = y.at, marks = y.marks, log = y.log, older = y.older, t = y.t, undone = y.undone) } else y.change(now) { copy(del = 0) } }
    return Restored(Library(ts, its), added, revived)
}
/** Undoes what was brought along and nothing else: [was] and [then] are the library before and after it, this is the one of now. */
fun Library.takeBack(was: Library, then: Library, now: Long = System.currentTimeMillis()): Library {
    val its = LinkedHashMap(items); val ts = LinkedHashMap(topics); fun <T> old(a: T, b: T, x: T) = if (a != b && x == b) a else x
    for ((id, b) in then.items) { val a = was.items[id]; val x = its[id] ?: continue; if (a === b) continue; its[id] = if (a == null) { if (x.del > 0) x else x.change(now) { copy(del = now) } } else x.change(now) { copy(topic = old(a.topic, b.topic, x.topic), kind = old(a.kind, b.kind, x.kind), title = old(a.title, b.title, x.title), url = old(a.url, b.url, x.url), note = old(a.note, b.note, x.note), ask = old(a.ask, b.ask, x.ask), answer = old(a.answer, b.answer, x.answer), gist = old(a.gist, b.gist, x.gist), tags = old(a.tags, b.tags, x.tags), returnAt = old(a.returnAt, b.returnAt, x.returnAt), still = old(a.still, b.still, x.still), opened = old(a.opened, b.opened, x.opened), del = old(a.del, b.del, x.del), file = old(a.file, b.file, x.file), by = old(a.by, b.by, x.by), mins = old(a.mins, b.mins, x.mins), text = old(a.text, b.text, x.text)) } }
    for ((id, b) in then.topics) { val a = was.topics[id]; val x = ts[id] ?: continue; if (a === b) continue; ts[id] = if (a == null) { if (x.del > 0 || its.values.any { it.del == 0L && it.topic == id }) x else x.change(now) { copy(del = now) } } else x.change(now) { copy(name = old(a.name, b.name, x.name), paper = old(a.paper, b.paper, x.paper), del = if (a.del > 0 && its.values.any { it.del == 0L && it.topic == id }) x.del else old(a.del, b.del, x.del), until = old(a.until, b.until, x.until)) } }
    return Library(ts, its)
}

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

/** When it returns. [until]: the day by which the topic has to be known; until then nothing stays away for more than half of the time that is left. */
fun stateOf(item: Item, until: Long = 0, now: Long = System.currentTimeMillis()): Schedule.Memory {
    val log = if (item.log.any { it.at > now + DAY }) item.log.filter { it.at <= now + DAY } else item.log // a clock that was wrong once must not send a thing away for years
    val m = memory(item.id, item.at, log); if (item.returnAt > 0 && (item.t["returnAt"] ?: item.at) > (log.maxOfOrNull { it.at } ?: 0)) return m.copy(due = item.returnAt)
    return if (until > 0 && m.visits > 0 && m.last < until) m.copy(due = minOf(m.due, m.last + maxOf(DAY, (until - m.last) / 2))) else m
}
/** The day that was chosen for it earlier, so that it can be put back. One that was over by the last look does not count any more: 0. */
fun dayBefore(i: Item): Long = if (i.returnAt > 0 && (i.t["returnAt"] ?: i.at) > (i.log.maxOfOrNull { it.at } ?: 0)) i.returnAt else 0
fun Library.untilOf(i: Item): Long = topics[i.topic]?.takeIf { it.del == 0L }?.until ?: 0
/** What was marked in it and not taken away again. */
fun marksOf(i: Item): List<Mark> = i.marks.filter { !it.gone }
/** How often in a row it was sent away unseen. */
fun skips(i: Item): Int = i.log.sortedByDescending { it.at }.takeWhile { it.answer == Schedule.LATER }.size
/** Things that speak about the same: the nearest first. [bag]: the strong words of a thing. */
fun Library.kin(item: Item, n: Int = 4, bag: (Item) -> Collection<String>): List<Item> {
    val all = items.values.filter { it.del == 0L }; val bags = all.associate { it.id to LinkedHashSet(bag(it)) }; val known = HashMap<String, Int>(); for (b in bags.values) for (w in b) known[w] = (known[w] ?: 0) + 1; val mine: Set<String> = bags[item.id] ?: emptySet()
    return all.filter { it.id != item.id }.map { i -> val b = bags.getValue(i.id); var s = 0.0; var k = 0; for (w in b) if (w in mine) { k += if (w.startsWith("#")) 2 else 1; s += ln(1 + all.size.toDouble() / known.getValue(w)) }; Triple(i, s / sqrt(maxOf(1, b.size).toDouble() * maxOf(1, mine.size)), k) }
        .filter { it.second >= if (it.third > 1) .3 else 1.2 }.sortedWith(compareByDescending<Triple<Item, Double, Int>> { it.second }.thenBy { it.first.id }).take(n).map { it.first }
}
/** 0 to 1: how clearly it is probably still remembered. */
fun Item.clarity(now: Long): Double { val m = stateOf(this, 0, now); return if (m.visits > 0) recall((now - m.last).toDouble() / DAY, m.s) else 1.0 }

class Grown(val at: Long, val id: String, val paper: Int, val deep: Double)
/** What has taken root: when, the paper and how deep (0 to 1) of each thing that was once remembered for a week or longer, in the order they got there. It stays when the thing is forgotten later: paper remembers. */
fun Library.grown(): List<Grown> {
    val out = ArrayList<Grown>()
    for (i in items.values) { if (i.del > 0 || i.log.size < 2) continue; val known = ROOTS[i.id]?.takeIf { it.log === i.log && it.saved == i.at } ?: root(i).also { ROOTS[i.id] = it }; if (known.at > 0) out += Grown(known.at, i.id, topics[i.topic]?.paper ?: 7, Math.round(minOf(1.0, .4 + known.most / 50) * 100) / 100.0) }
    out.sortWith(compareBy<Grown>({ it.at }, { it.id })); return out
}
fun Library.rooted(): List<Pair<Int, Double>> = grown().map { it.paper to it.deep }
private class RootOf(val log: List<Visit>, val saved: Long, val at: Long, val most: Double)
private val ROOTS = java.util.concurrent.ConcurrentHashMap<String, RootOf>() // a log never changes, it is replaced: so each is looked through once
private fun root(i: Item): RootOf { val log = i.log.sortedWith(ORDER); var at = 0L; var most = 0.0; for (k in log.indices) { if (log[k].answer < Schedule.HAZY) continue; val s = memory(i.id, i.at, log.subList(0, k + 1)).s; if (s >= 7 && at == 0L) at = log[k].at; most = maxOf(most, s) }; return RootOf(i.log, i.at, at, most) }

data class Today(val items: List<Item>, val waiting: Int, val done: Int)
/** Who has come back. At most [limit] a day, the ones about to be forgotten first; what was looked at today counts. */
fun Library.today(now: Long, zone: Int, limit: Int = 7): Today {
    class Due(val i: Item, val due: Long, val r: Double)
    val day = dayOf(now, zone); val due = ArrayList<Due>(); var done = 0
    for (i in items.values) {
        if (i.del > 0) continue; if (i.log.any { dayOf(it.at, zone) == day }) done++
        if (i.still) continue; val m = stateOf(i, untilOf(i), now); if (dayOf(m.due, zone) <= day) due += Due(i, m.due, if (m.visits > 0) recall((now - m.last).toDouble() / DAY, m.s) else 2.0)
    }
    due.sortWith(compareBy<Due>({ it.r }, { it.due }, { it.i.id }))
    val room = if (limit > 0) maxOf(0, limit - done) else due.size
    return Today(due.take(room).map { it.i }, maxOf(0, due.size - room), done)
}
/** The coming days: who returns on each. The first is tomorrow. */
fun Library.coming(now: Long, zone: Int, n: Int = 30): List<List<Item>> { val day = dayOf(now, zone); val out = List(n) { ArrayList<Item>() }; for (i in items.values) { if (i.del > 0 || i.still) continue; val k = dayOf(stateOf(i, untilOf(i), now).due, zone) - day - 1; if (k in 0 until n) out[k.toInt()] += i }; return out }
/** How far away a thing is, as one of five ridges: tomorrow, this week, this month, this season, later. -1: it is here. */
fun ridgeOf(days: Double): Int = if (days <= 0) -1 else if (days <= 1) 0 else if (days <= 7) 1 else if (days <= 31) 2 else if (days <= 92) 3 else 4
/** What fits into the time somebody has. Always at least one. mins 0: not known, counted as [usual]. */
fun fitting(items: List<Item>, minutes: Int, usual: Int = 3): List<Item> { val out = ArrayList<Item>(); var sum = 0; for (i in items) { val m = if (i.mins > 0) i.mins else usual; if (out.isNotEmpty() && sum + m > minutes) continue; out += i; sum += m }; return out }

// ---------- reading and writing: our own files, and those of the first Revisitly

private fun JsonElement?.str(n: Int): String = ((this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content ?: "").take(n)
private fun JsonElement?.num(): Long = (this as? JsonPrimitive)?.let { if (it is JsonNull) 0 else it.longOrNull ?: it.doubleOrNull?.takeIf { d -> d.isFinite() }?.toLong() ?: if (it.booleanOrNull == true) 1 else 0 } ?: 0
private fun JsonElement?.flag(): Boolean = (this as? JsonPrimitive)?.let { if (it is JsonNull) false else if (it.isString) it.content.isNotEmpty() else it.booleanOrNull ?: ((it.doubleOrNull ?: 0.0) != 0.0) } ?: (this != null && this !is JsonNull)
private fun JsonElement?.isNum() = (this as? JsonPrimitive)?.let { !it.isString && it.doubleOrNull != null } ?: false
private val FIELDS = setOf("topic", "kind", "title", "url", "note", "ask", "answer", "gist", "tags", "returnAt", "still", "opened", "del", "file", "by", "mins", "text")
private fun times(e: JsonElement?, only: Set<String>) = (e as? JsonObject)?.filter { (k, v) -> k in only && v.isNum() }?.mapValues { it.value.num() } ?: emptyMap()
private val WHERE = Regex("^(?:[tpb][0-9]+|c[0-9]+:[0-9]+:[0-9]+)\\z"); private const val ANY = Int.MAX_VALUE
private const val LONG = 4_000_000 // words of a person are never cut: a limit is only there against a broken file
private val WEB = Regex("^https?:", RegexOption.IGNORE_CASE)
private fun ms(e: JsonElement?): Long = runCatching { Instant.parse(e.str(60)).toEpochMilli() }.getOrDefault(0)

/** null: this is no library. Takes only what we know, in the right shape: a file may come from anywhere. */
fun readLibrary(json: JsonElement): Library? {
    val o = ((json as? JsonObject)?.get("library") ?: json) as? JsonObject ?: return null
    val ts = o["topics"]; val its = o["items"]
    if (o["v"].num() == 2L && ts is JsonObject && its is JsonObject) {
        val topics = LinkedHashMap<String, Topic>(); val items = LinkedHashMap<String, Item>()
        for (e in ts.values) { val x = e as? JsonObject ?: continue; val id = x["id"].str(ANY); if (id.isEmpty() || !x["at"].isNum()) continue; topics[id] = Topic(id, x["at"].num(), x["name"].str(200), x["paper"].num().toInt() and 7, x["del"].num(), x["until"].num(), times(x["t"], setOf("name", "paper", "del", "until"))) }
        for (e in its.values) { val x = e as? JsonObject ?: continue; val id = x["id"].str(ANY); if (id.isEmpty() || !x["at"].isNum()) continue
            items[id] = Item(id, x["at"].num(), x["topic"].str(ANY), x["kind"].str(20).takeIf { it in setOf("link", "note", "file") } ?: "link", x["title"].str(LONG), x["url"].str(20_000).takeIf { WEB.containsMatchIn(it) } ?: "", x["note"].str(LONG), x["ask"].str(LONG), x["answer"].str(LONG), x["gist"].str(LONG),
                (x["tags"] as? JsonArray)?.map { it.str(60) }?.filter { it.isNotEmpty() }?.take(20) ?: emptyList(), x["returnAt"].num(), x["still"].flag(), x["opened"].num(), x["del"].num(), x["file"].str(400), x["by"].str(200), x["mins"].num().coerceIn(0, 6000).toInt(), x["text"].str(2000),
                (x["marks"] as? JsonArray)?.mapNotNull { v -> (v as? JsonArray)?.takeIf { it.size >= 2 && it[0].num() > 0 && WHERE.containsMatchIn(it[1].str(200)) }?.let { m -> val gone = m.getOrNull(3).flag(); Mark(m[0].num(), m[1].str(200), if (gone) "" else m.getOrNull(2).str(LONG), gone) } }?.takeLast(500) ?: emptyList(),
                (x["log"] as? JsonArray)?.mapNotNull { v -> (v as? JsonArray)?.takeIf { it.size >= 2 && it[0].num() > 0 && it[1].isNum() && it[1].num() in 0..3 }?.let { Visit(it[0].num(), it[1].num().toInt()) } } ?: emptyList(),
                (x["older"] as? JsonArray)?.mapNotNull { v -> (v as? JsonObject)?.takeIf { it["f"].str(20) in PRECIOUS && it["at"].num() > 0 }?.let { Older(it["f"].str(20), it["v"].str(LONG), it["at"].num()) } }?.takeLast(12) ?: emptyList(), times(x["t"], FIELDS), (x["undone"] as? JsonArray)?.map { it.num() }?.filter { it > 0 }?.takeLast(40) ?: emptyList()) }
        return Library(topics, items)
    }
    if (ts is JsonArray) {
        val colours = listOf("#2F6B52", "#B8752A", "#6C5B8F", "#3B7187"); val papers = listOf(2, 1, 5, 3); val whole = ms(o["updatedAt"]); val topics = LinkedHashMap<String, Topic>(); val items = LinkedHashMap<String, Item>()
        fun time(e: JsonElement?) = ms(e).takeIf { it != 0L } ?: whole
        for (e in ts) { val x = e as? JsonObject ?: continue; val id = x["id"].str(ANY); if (id.isEmpty() || x["deleted"].flag()) continue; topics[id] = Topic(id, time(x["createdAt"]), x["title"].str(200), papers[maxOf(0, colours.indexOf(x["color"].str(20)))])
            for (q in x["resources"] as? JsonArray ?: JsonArray(emptyList())) { val r = q as? JsonObject ?: continue; val rid = r["id"].str(ANY); if (rid.isEmpty()) continue; val made = time(r["createdAt"]); val was = time(r["updatedAt"]); val url = r["url"].str(ANY); val next = r["nextReviewAt"].str(60)
                items[rid] = Item(rid, made, id, if (url.isNotEmpty()) "link" else if (r["kind"].str(20) in setOf("file", "pdf")) "file" else "note", r["title"].str(1000), if (WEB.containsMatchIn(url)) url else "", r["note"].str(100_000), tags = (r["tags"] as? JsonArray)?.map { it.str(ANY) } ?: emptyList(),
                    opened = if (r["status"].str(20).let { it.isNotEmpty() && it != "unread" }) was else 0, returnAt = if (next.isNotEmpty()) time(r["nextReviewAt"]) else 0, t = if (next.isNotEmpty()) mapOf("returnAt" to maxOf(was, made + 1)) else emptyMap()) } }
        return Library(topics, items)
    }
    return null
}
fun Library.write(): JsonObject = buildJsonObject {
    put("v", 2)
    putJsonObject("topics") { for (x in topics.values) putJsonObject(x.id) { put("id", x.id); put("at", x.at); put("name", x.name); put("paper", x.paper); put("del", x.del); put("until", x.until); putJsonObject("t") { x.t.forEach { (k, v) -> put(k, v) } } } }
    putJsonObject("items") { for (x in items.values) putJsonObject(x.id) {
        put("id", x.id); put("at", x.at); put("topic", x.topic); put("kind", x.kind); put("title", x.title); put("url", x.url); put("note", x.note); put("ask", x.ask); put("answer", x.answer); put("gist", x.gist); putJsonArray("tags") { x.tags.forEach { add(it) } }
        put("returnAt", x.returnAt); put("still", x.still); put("opened", x.opened); put("del", x.del); put("file", x.file); put("by", x.by); put("mins", x.mins); put("text", x.text); putJsonArray("marks") { x.marks.forEach { m -> addJsonArray { add(m.at); add(m.where); add(m.words); if (m.gone) add(1) } } }; putJsonArray("log") { x.log.forEach { v -> addJsonArray { add(v.at); add(v.answer) } } }
        putJsonArray("older") { x.older.forEach { v -> addJsonObject { put("f", v.f); put("v", v.v); put("at", v.at) } } }; if (x.undone.isNotEmpty()) putJsonArray("undone") { x.undone.forEach { add(it) } }; putJsonObject("t") { x.t.forEach { (k, v) -> put(k, v) } } } }
}
