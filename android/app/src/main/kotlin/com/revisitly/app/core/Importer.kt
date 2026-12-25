package com.revisitly.app.core

import kotlinx.serialization.json.*
import java.time.*
import java.util.Locale

/** Bringing a library along: bookmarks of any browser (HTML), lists of Pocket, Raindrop or Instapaper (CSV), plain lists of links, our own files. */
object Importer {
    data class Link(val url: String, val title: String = "", val note: String = "", val tags: List<String> = emptyList(), val at: Long = 0, val topic: String = "")
    class Found(val library: Library? = null, val links: List<Link> = emptyList())
    data class Added(val library: Library, val added: Int, val skipped: Int)

    private val SIGNS = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")
    private fun un(s: String) = s.replace(Regex("<[^>]*>"), "").replace(Regex("&(#x?[0-9a-fA-F]+|[A-Za-z0-9]+);")) { m -> val e = m.groupValues[1]; if (e[0] == '#') runCatching { String(Character.toChars(if (e[1] in "xX") e.drop(2).toInt(16) else e.drop(1).toInt())) }.getOrDefault(m.value) else SIGNS[e] ?: m.value }.strip()
    fun csv(text: String): List<List<String>> { val rows = ArrayList<List<String>>(); var row = ArrayList<String>(); val cell = StringBuilder(); var q = false; var i = 0
        fun end() { row.add(cell.toString()); cell.clear(); if (row.any { it.isNotEmpty() }) rows.add(row); row = ArrayList() }
        while (i < text.length) { val c = text[i]; if (q) { if (c == '"') { if (text.getOrNull(i + 1) == '"') { cell.append('"'); i++ } else q = false } else cell.append(c) } else when (c) { '"' -> q = true; ',' -> { row.add(cell.toString()); cell.clear() }; '\n', '\r' -> { if (c == '\r' && text.getOrNull(i + 1) == '\n') i++; end() }; else -> cell.append(c) }; i++ }
        end(); return rows }
    private val HOUSE = Regex("^(bookmarks?( bar| toolbar| menu)?|other bookmarks|favou?rites( bar)?|mobile bookmarks|unread|read archive)$", RegexOption.IGNORE_CASE)
    private val HTML = Regex("<h3[^>]*>([\\s\\S]*?)</h3>|<a[$WS]([^>]*)>([\\s\\S]*?)</a>|</dl>", RegexOption.IGNORE_CASE)
    private fun time(s: String): Long { val x = s.strip(); if (Regex("^[0-9]{9,10}$").matches(x)) return x.toLong() * 1000
        return runCatching { Instant.parse(x).toEpochMilli() }.recoverCatching { OffsetDateTime.parse(x).toInstant().toEpochMilli() }.recoverCatching { LocalDate.parse(x.take(10)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrDefault(0) }

    fun parse(text: String): Found {
        val t = text.removePrefix("\uFEFF").strip()
        if (t.startsWith("{")) return Found(runCatching { readLibrary(Json.parseToJsonElement(t)) }.getOrNull())
        if (Regex("<a[$WS]", RegexOption.IGNORE_CASE).containsMatchIn(t)) {
            val links = ArrayList<Link>(); val path = ArrayList<String>()
            for (m in HTML.findAll(t)) { val h = m.groups[1]; val attrs = m.groups[2]
                if (h != null) path += un(h.value) else if (attrs == null) path.removeLastOrNull() else {
                    fun a(k: String) = un(Regex("$k[$WS]*=[$WS]*\"([^\"]*)\"", RegexOption.IGNORE_CASE).find(attrs.value)?.groupValues?.get(1) ?: "")
                    val url = Words.cleanUrl(a("href")); if (url.isNotEmpty()) links += Link(url, un(m.groupValues[3]), "", a("tags").split(',').map { it.strip() }.filter { it.isNotEmpty() }, (a("add_date").ifEmpty { a("time_added") }.toLongOrNull() ?: 0) * 1000, path.lastOrNull { !HOUSE.matches(it) } ?: "") } }
            return Found(links = links)
        }
        val rows = csv(t); val head = rows.firstOrNull()?.map { it.strip().lowercase(Locale.ROOT) } ?: emptyList(); fun col(vararg n: String) = head.indexOfFirst { it in n }
        val u = col("url", "link", "href")
        if (rows.size > 1 && u >= 0) { val ti = col("title", "name"); val g = col("tags"); val f = col("folder", "collection", "list"); val n = col("note", "notes", "excerpt", "selection", "description"); val d = col("time_added", "created", "timestamp", "date")
            return Found(links = rows.drop(1).map { r -> fun c(k: Int) = r.getOrNull(k) ?: ""
                Link(Words.cleanUrl(c(u)), c(ti).strip(), c(n).strip(), c(g).split('|', ',').map { it.strip() }.filter { it.isNotEmpty() }, time(c(d)), c(f).replace(Regex("^(unread|archive|unsorted)$", RegexOption.IGNORE_CASE), "").split('/').last().strip()) }.filter { it.url.isNotEmpty() }) }
        return Found(links = Regex("https?://[^$WS<>\"]+", RegexOption.IGNORE_CASE).findAll(t).map { Link(Words.cleanUrl(it.value.replace(Regex("[).,;]+$"), ""))) }.filter { it.url.isNotEmpty() }.toList())
    }

    /** A kept page out of an archive, the way this phone keeps pages: one piece on each line, a sign in front says what it is. As words (three lines above them say which page it is) or, from a browser, in blocks. */
    fun page(text: String, blocks: Boolean): String { if (!blocks) return text.split('\n').drop(3).joinToString("\n"); val list = (Json.parseToJsonElement(text) as? JsonObject)?.get("blocks") as? JsonArray ?: return ""
        return list.mapNotNull { e -> val o = e as? JsonObject ?: return@mapNotNull null; val s = { k: String -> (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty() }; val t = Unpack.bare(s("t")); val line = t.replace(WHITE, " ").trim(); when (s("k")) { "h1", "h2", "h3", "h4" -> "# $line"; "li" -> "- $line"; "quote" -> "> $line"; "code" -> t.lines().joinToString("\n") { "` $it" }; "img" -> null; "row" -> (o["cells"] as? JsonArray).orEmpty().joinToString(" · ") { (it as? JsonPrimitive)?.contentOrNull.orEmpty() }; else -> line } }.joinToString("\n") }

    /** Known pages are skipped; the new ones return spread over the coming weeks, not all tomorrow. */
    fun add(lib: Library, links: List<Link>, now: Long = System.currentTimeMillis(), fallback: String = "Brought along"): Added {
        val have = lib.items.values.filter { it.del == 0L && it.url.isNotEmpty() }.mapTo(HashSet()) { Words.pageKey(it.url) }; val names = HashMap<String, String>(); lib.shownTopics.forEach { names[Words.fold(it.name)] = it.id }
        val topics = LinkedHashMap(lib.topics); val items = LinkedHashMap(lib.items); var added = 0; var skipped = 0
        for (l in links) {
            val k = Words.pageKey(l.url); if (k.isEmpty() || !have.add(k)) { skipped++; continue }
            val name = l.topic.ifEmpty { fallback }.take(60); val id = names.getOrPut(Words.fold(name)) { val n = names.size; val t = Topic(newId(now + n), now + n, name, n % 8); topics[t.id] = t; t.id }
            val i = Item(newId(now + added), if (l.at in 1 until now) l.at else now, id, "link", l.title.ifEmpty { Words.titleFrom(l.url) }, l.url, l.note, tags = l.tags.take(20), returnAt = now + (1 + added / 3) * Schedule.DAY, t = mapOf("returnAt" to now)); items[i.id] = i; added++
        }
        return Added(Library(topics, items), added, skipped)
    }
}
