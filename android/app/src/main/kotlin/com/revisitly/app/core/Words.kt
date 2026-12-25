package com.revisitly.app.core

import java.io.Reader
import java.net.IDN
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Words: reading what was shared, tidy addresses, key words, a guess for the topic, a question from a note, forgiving search.
 * No model is needed for any of this. The same as web/core/text.js; shared proofs in tests/vectors/text.json.
 */
object Words {
    private val JUNK = Regex("^(utm_[A-Za-z0-9_]+|fbclid|gclid|dclid|msclkid|igshid|igsh|si|mc_cid|mc_eid|_hs[A-Za-z0-9_]+|vero_[A-Za-z0-9_]+|ref_src|ref_url|spm|s_cid|yclid|share_id|feature)$", RegexOption.IGNORE_CASE)
    private val STOP = ("a about above after again all also am an and any are as at be because been before being below between both but by can could did do does doing down during each few for from further get gets got had has have having he her here hers him his how however i if in into is it its itself just let like made make many may me more most much must my new no nor not now of off on once one only or other our out over own per s same she should so some such t than that the their them then there these they this those through to too under until up us use used using very via was way we were what when where which while who whom why will with without would you your yours com www http https html php").split(' ').toSet()
    private val WORD = Regex("[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N}]*"); private val DIGITS = Regex("^[0-9]+$"); private val GAPS = WHITE
    fun fold(s: String): String { if (s.all { it.code < 128 }) return s.lowercase(Locale.ROOT); val n = Normalizer.normalize(s, Normalizer.Form.NFD); return buildString(n.length) { for (c in n) if (c !in '\u0300'..'\u036f') append(c) }.lowercase(Locale.ROOT) }
    // Letters and numbers, and the marks that belong to them. By hand: on Android a pattern copies the whole text into memory that nobody counts.
    private const val LETTERS = (1 shl 1) or (1 shl 2) or (1 shl 3) or (1 shl 4) or (1 shl 5) or (1 shl 9) or (1 shl 10) or (1 shl 11); private const val MARKED = LETTERS or (1 shl 6) or (1 shl 7) or (1 shl 8)
    private inline fun split(t: String, put: (Int, Int) -> Unit) { var i = 0; while (i < t.length) { var c = t.codePointAt(i); if ((1 shl Character.getType(c)) and LETTERS == 0) { i += Character.charCount(c); continue }; val a = i; while (i < t.length) { c = t.codePointAt(i); if ((1 shl Character.getType(c)) and MARKED == 0) break; i += Character.charCount(c) }; put(a, i) } }
    fun words(s: String): List<String> { val t = fold(s); val out = ArrayList<String>(); split(t) { a, b -> out += t.substring(a, b) }; return out }
    /** A text in pieces of some thousand letters, cut between two words: a long one never lies in memory as a whole. */
    private inline fun parts(from: Reader, put: (String) -> Unit) { val b = CharArray(8192); var n = 0; while (true) { val got = from.read(b, n, b.size - n); if (got > 0) n += got; if (got >= 0 && n < b.size) continue; var cut = n; if (got >= 0) { while (cut > 4096 && !b[cut - 1].isWhitespace()) cut--; if (cut == 4096) cut = n }; if (cut > 0) put(String(b, 0, cut)); b.copyInto(b, 0, cut, n); n -= cut; if (got < 0) return } }
    /** Every word of a long text once, one on each line: what [search] looks through instead of the text. */
    fun bag(from: Reader): String { val all = LinkedHashSet<String>(); parts(from) { all += words(it) }; return all.joinToString("\n") }
    fun bag(text: String): String = bag(text.reader())
    /** What was written beside a link goes to the reason why it is kept, unless it stands there already. */
    fun withWords(note: String, more: String): String = if (more.isEmpty() || more in note) note else if (note.isEmpty()) more else more + "\n" + note
    private fun strong(s: String) = words(s).filter { it.length > 2 && it !in STOP && !DIGITS.matches(it) }

    data class Shared(val url: String, val rest: String)
    private val LINK = Regex("https?://[^$WS<>\"]+", RegexOption.IGNORE_CASE)
    private val BARE = Regex("^(?:www\\.)?[a-z0-9\\-]+(?:\\.[a-z0-9\\-]+)*\\.[a-z]{2,}(?:/[^$WS<>\"]*)?$", RegexOption.IGNORE_CASE)
    private val TAIL = Regex("[).,;:!?'\\]]+$"); private val EDGES = Regex("^[$WS\\-–|:\"“”]+|[$WS\\-–|:\"“”]+$"); private val HTTP = Regex("^https?:", RegexOption.IGNORE_CASE)
    private val FILE = Regex("^(?!www\\.|.*\\.com\\.)[^/]+\\.(js|ts|jsx|tsx|css|html?|json|xml|csv|tsv|txt|md|pdf|docx?|xlsx?|pptx?|odt|ods|odp|epub|zip|rar|png|jpe?g|gif|webp|svg|heic|mp3|m4a|wav|ogg|mp4|mov|mkv|webm|exe|apk|py|java|kt|cpp|php|rb|sql|log|ini|yml|yaml)$", RegexOption.IGNORE_CASE) // a name of a file, not an address
    /** Any shared text: takes out the first address and what else was said. */
    fun shared(text: String): Shared {
        val m = LINK.find(text)?.value ?: text.strip().let { b -> if (FILE.matches(b)) null else BARE.find(b)?.value } ?: return Shared("", text.strip())
        var raw = m; val tail = TAIL.find(raw)?.value; if (tail != null && !(raw.contains('(') && tail.startsWith(")"))) raw = raw.dropLast(tail.length)
        return Shared(cleanUrl(if (HTTP.containsMatchIn(raw)) raw else "https://$raw"), text.replaceFirst(m, " ").replace(GAPS, " ").replace(EDGES, ""))
    }

    // ---- addresses, read the way a browser reads them
    private class Url(val scheme: String, val host: String, val port: String, val path: String, val query: String, val hash: String) { val origin get() = "$scheme://$host$port" }
    private val PARTS = Regex("^(https?):[/\\\\]*([^/?#\\\\]*)([^?#]*)(?:\\?([^#]*))?(?:#(.*))?$", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private fun escape(s: String, set: String) = buildString { for (b in s.toByteArray()) { val c = b.toInt() and 255; if (c <= 32 || c >= 127 || c.toChar() in set) append('%').append("%02X".format(Locale.ROOT, c)) else append(c.toChar()) } }
    private fun parse(raw: String): Url? {
        val (s, auth, p, q, h) = PARTS.find(raw.strip().replace(Regex("[\\t\\n\\r]"), ""))?.destructured ?: return null; val at = auth.substringAfterLast('@'); val m = Regex("^(\\[[0-9a-fA-F:.]+\\]|[^:]*)(?::([0-9]*))?$").find(at) ?: return null
        val scheme = s.lowercase(Locale.ROOT); val host = runCatching { IDN.toASCII(unescape(m.groupValues[1]) ?: return null, IDN.ALLOW_UNASSIGNED).lowercase(Locale.ROOT) }.getOrNull() ?: return null
        if (host.isEmpty() || host.any { it <= ' ' || it in "#%/:<>?@\\^|" && !host.startsWith("[") }) return null; val port = m.groupValues[2].trimStart('0'); if ((port.toIntOrNull() ?: 0) > 65535) return null
        val out = ArrayList<String>(); val seg = p.replace('\\', '/').split('/').drop(1); seg.forEachIndexed { i, x -> val dot = x.replace("%2e", ".", true); when (dot) { "." -> if (i == seg.lastIndex) out += ""; ".." -> { out.removeLastOrNull(); if (i == seg.lastIndex) out += "" }; else -> out += x } }
        return Url(scheme, host, if (port.isEmpty() || port == (if (scheme == "http") "80" else "443")) "" else ":$port", "/" + escape(out.joinToString("/"), "\"<>`{}^"), q, if (h.isEmpty()) "" else "#" + escape(h, "\"<>`"))
    }
    private fun unescape(s: String, plus: Boolean = false, loose: Boolean = false): String? {
        val out = java.io.ByteArrayOutputStream(); var i = 0
        while (i < s.length) { val c = s[i]; if (c == '%') { val v = if (i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16)?.takeIf { s[i + 1] != '+' && s[i + 1] != '-' } else null; if (v != null) { out.write(v); i += 3; continue }; if (!loose) return null }; if (c == '+' && plus) out.write(32) else { val n = if (c.isHighSurrogate() && i + 1 < s.length) 2 else 1; out.write(s.substring(i, i + n).toByteArray()); i += n - 1 }; i++ }
        return if (loose) String(out.toByteArray()) else runCatching { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(out.toByteArray())).toString() }.getOrNull()
    }
    private const val FREE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_.!~*'()"
    fun encode(s: String) = buildString { for (b in s.toByteArray()) { val c = (b.toInt() and 255).toChar(); if (c in FREE) append(c) else append('%').append("%02X".format(Locale.ROOT, c.code)) } }
    private val ODD = Regex("^#(:~:|xtor|utm)")
    fun cleanUrl(url: String): String {
        val u = parse(url) ?: return ""
        val q = u.query.split('&').filter { it.isNotEmpty() }.map { val k = it.indexOf('='); (unescape(if (k < 0) it else it.take(k), true, true) ?: "") to (if (k < 0) "" else unescape(it.drop(k + 1), true, true) ?: "") }.filter { !JUNK.matches(it.first) }.joinToString("&") { (k, v) -> encode(k) + if (v.isNotEmpty()) "=" + encode(v) else "" }
        return u.origin + u.path + (if (q.isNotEmpty()) "?$q" else "") + if (u.hash.length > 1 && !ODD.containsMatchIn(u.hash)) u.hash else ""
    }
    /** Two addresses of the same page have the same key. */
    fun pageKey(url: String): String { val v = videoId(url); return if (v.isNotEmpty()) "yt:$v" else cleanUrl(url).replace(Regex("^https?://(www\\.|m\\.|mobile\\.)?"), "").replace(Regex("#(?![!/]).*$"), "").replace(Regex("/$"), "") }
    fun site(url: String): String = parse(url)?.host?.replace(Regex("^(www|m|mobile)\\."), "") ?: ""
    private val VIDEO = Regex("^https?://(?:www\\.|m\\.|music\\.)?(?:youtube\\.com/(?:watch\\?(?:[^#]*&)?v=|shorts/|live/|embed/)|youtu\\.be/)([A-Za-z0-9_\\-]{11})")
    fun videoId(url: String): String = VIDEO.find(url)?.groupValues?.get(1) ?: ""
    fun titleFrom(url: String): String {
        val u = parse(url) ?: return ""; val last = (unescape(u.path.split('/').lastOrNull { it.isNotEmpty() } ?: "") ?: return "").replace(Regex("\\.[A-Za-z0-9_]{2,5}$"), "").replace(Regex("[_+\\-]+"), " ").strip()
        if (last.length < 4 || !Regex("\\p{L}{3}").containsMatchIn(last) || (last.any { it in '0'..'9' } && ' ' !in last)) return site(url); return last.take(1).uppercase(Locale.ROOT) + last.drop(1)
    }

    fun keywords(text: String, n: Int = 4): List<String> {
        val all = strong(text); val count = LinkedHashMap<String, Int>(); val first = HashMap<String, Int>(); all.forEachIndexed { i, w -> count[w] = (count[w] ?: 0) + 1; first.putIfAbsent(w, i) }
        return count.map { (w, c) -> w to c * (1 + min(w.length, 12) / 12.0) - first.getValue(w).toDouble() / (all.size.takeIf { it > 0 } ?: 1) * .5 }.sortedWith(compareByDescending<Pair<String, Double>> { it.second }.thenBy { it.first }).take(n).map { it.first }
    }
    /** The topic whose things use the same words. "" when none fits well. */
    fun guessTopic(text: String, topics: List<Topic>, items: Collection<Item>): String {
        val mine = LinkedHashSet(strong(text)); if (mine.isEmpty()) return ""
        val bags = topics.map { t -> HashMap<String, Int>().also { b -> fun add(s: String, k: Int) { for (w in strong(s).toSet()) b[w] = (b[w] ?: 0) + k }; add(t.name, 4); for (i in items) if (i.topic == t.id) add(listOf(i.title, i.tags.joinToString(" "), i.gist, site(i.url)).joinToString(" "), 1) } }
        var best = ""; var top = 0.0
        topics.forEachIndexed { k, t -> var s = 0.0; for (w in mine) { val c = bags[k][w] ?: continue; s += min(c, 4) * ln(1 + topics.size.toDouble() / bags.count { w in it }) }; s /= sqrt(mine.size.toDouble()); if (s > top + 1e-9) { top = s; best = t.id } }
        return if (top >= .55) best else ""
    }
    data class Question(val ask: String, val answer: String)
    private val STROKE = Regex("([?？][\"”]?)\\s*[/|]\\s+"); private val ASKS = Regex("(^|\\s)(Q|q|Question)\\s?[:：]\\s*"); private val SAYS = Regex("(^|[\\s?.!…।？。])(A|a|Answer)\\s?[:：]\\s*")
    /** Reads what a small language model wrote. It was asked for two lines, "Q: …" and "A: …", but it also writes both in one line, with a stroke between them, leaves one or both signs out, or adds stars and quotes. */
    fun answered(said: String): Question? {
        val t = said.replace("*", "").replace(STROKE, "$1\n").trim().take(1500); val q = ASKS.find(t); val from = if (q == null) 0 else q.range.last + 1; val a = SAYS.find(t, from) ?: return plain(t.substring(from))
        val end = a.range.first + if (a.groupValues[1].isBlank()) 0 else 1; val asked = t.substring(from, end).trim(); val ask = (if (q == null) asked.lines().last() else asked).replace(Regex("\\s+"), " ").trim('"', '“', '”', ' ')
        val rest = t.substring(a.range.last + 1); val told = rest.substring(0, ASKS.find(rest)?.range?.first ?: rest.length).trim().lines().first().trim('"', '“', '”', ' ')
        return if (ask.length !in 5..399 || told.isEmpty() || told.length > 399 || q == null && ask.last() !in "?？") null else Question(ask, told)
    }
    /** Two lines without any sign: a question, and below it what is to be said. */
    private fun plain(said: String): Question? {
        val all = said.lines().map { it.replace(Regex("\\s+"), " ").trim('"', '“', '”', ' ') }.filter { it.isNotEmpty() }; val k = all.indexOfFirst { it.last() in "?？" }; val told = all.getOrNull(k + 1)
        return if (k < 0 || told == null || all[k].length !in 5..399 || told.length > 399 || told.last() in "?？") null else Question(all[k], told)
    }
    /** What is no good about a question that a small language model wrote for something called [title], in words for the model. "": nothing. */
    fun amiss(q: Question?, title: String): String {
        if (q == null) return "Write exactly two lines: the question after Q: and below it the answer after A:"
        val ask = strong(q.ask).filter { it !in DULL }; val told = strong(q.answer).filter { it !in DULL }; val old = told.count { a -> ask.any { b -> a == b || minOf(a.length, b.length) > 3 && (a.startsWith(b) || b.startsWith(a)) } }
        return if (words(q.ask) == words(title) || told.size > 3 && old * 2 > told.size) "Not the title again, and do not give the answer away in the question." else "" // a short answer may well repeat the question: "A steel bridge or a stone one?"
    }
    /** Has a small language model write a question. [say] gives it the task, with one more line at its end, and returns what it wrote. What is no good is asked for once more and only once, and only if [again] allows it. null: the person's own words have to do. */
    suspend fun asked(title: String, again: () -> Boolean, say: suspend (String) -> String?): Question? {
        val one = answered(say("") ?: return null); val bad = amiss(one, title); if (bad.isEmpty()) return one; if (!again()) return null
        val two = answered(say("\n$bad") ?: return null); return if (amiss(two, title).isEmpty()) two else null
    }
    /** A question from the person's own words: the key word of the best sentence is left out. null when there is too little. */
    fun questionFrom(note: String, title: String = ""): Question? {
        val parts = Regex("[^.!?。]+[.!?。]?").findAll(note.replace(GAPS, " ")).map { it.value.strip() }.filter { it.split(' ').size in 5..40 }.toList(); if (parts.isEmpty()) return null
        val key = keywords("$note $title", 24).filter { it !in DULL }.take(12); val inTitle = strong(title).toSet(); var bs: String? = null; var bw = ""; var top = 0.0
        for (s in parts) { val ws = strong(s); val w = key.find { it in ws && it !in inTitle } ?: key.find { it in ws } ?: continue; val score = ws.count { it in key } / sqrt(ws.size.toDouble()); if (bs == null || score > top + 1e-9) { bs = s; bw = w; top = score } }
        val s = bs ?: return null; val found = WORD.findAll(s).map { it.value }.firstOrNull { fold(it) == bw } ?: return null; return Question(WORD.replace(s) { if (fold(it.value) == bw) "_____" else it.value }, found)
    }

    private val DULL = "behind under over without within stay stays stayed keep keeps kept goes come comes take takes took put puts use used uses using need needs want wants very really always never often sometimes every different same thing things way ways until while also into onto upon there their they them these those which where whose right better well something anything nothing everything someone anyone everyone somebody anybody everybody nobody none somewhere anywhere everywhere nowhere somehow anyway another others else instead maybe perhaps almost quite rather enough even ever yet still though although actually already usually simply mostly together around away back little lot lots several various bit ones cannot getting give gives given going gone done seem seems become becomes became happen happens said says tell tells know knows known think thinks look looks means try tries myself yourself himself herself ourselves themselves don doesn didn isn aren wasn weren won wouldn couldn shouldn hasn haven hadn".split(' ').toSet()
    /** The word of a thought that is folded away when it comes back, another one each time: from, to. null: there is too little to ask about. */
    fun gap(text: String, turn: Int = 0): Pair<Int, Int>? {
        class One(val a: Int, val b: Int, val w: String, val k: Int) { var v = 0.0 }
        val all = WORD.findAll(text).mapIndexed { k, m -> One(m.range.first, m.range.last + 1, fold(m.value), k) }.toList(); if (all.size < 3) return null; val count = all.groupingBy { it.w }.eachCount()
        for (x in all) x.v = (if (DIGITS.matches(x.w)) 1.6 else if (x.w.length > 2 && x.w !in STOP && x.w !in DULL) min(x.w.length, 12) / 12.0 + .25 * x.k / all.size else 0.0) * (if (count.getValue(x.w) > 1) 0.0 else 1.0) * (if (x.a > 140) .2 else 1.0) // a word that is there twice would give itself away; on a small sheet the end of a long thought may not be seen
        val good = all.filter { it.v > 0 }.sortedWith(compareByDescending<One> { it.v }.thenBy { it.k }); if (good.isEmpty()) return null; val g = good[turn % min(3, good.size)]; return g.a to g.b
    }
    /** A thought does not come back whole. Its question stands there, or one word of it is folded away. [title]: what the sheet says, the folded word between two signs. */
    class Veil(val title: String, val cue: String)
    fun veil(i: Item): Veil? { if (i.kind != "note") return null; if (i.ask.isNotEmpty()) return Veil(i.ask, "Say it to yourself first."); val (a, b) = gap(i.title, i.log.size) ?: return null; return Veil(i.title.substring(0, a) + HIDE + i.title.substring(a, b) + SHOW + i.title.substring(b), "One word is folded away.") }
    const val HIDE = '\u0001'; const val SHOW = '\u0002'
    /** What may be said of a thing before it has been looked at: its question, else its title with the folded word between the two signs, else its title. */
    fun fore(i: Item): String = i.ask.ifBlank { veil(i)?.title ?: i.title }
    /** The same for places where no flap can be drawn, such as a message: a gap instead of the word. */
    fun gapped(s: String): String { val a = s.indexOf(HIDE); val b = s.indexOf(SHOW); return if (a < 0 || b < a) s else s.substring(0, a) + "_____" + s.substring(b + 1) }
    private val ARTICLE = Regex("^(a|an|the|der|die|das|el|la|los|las|le|les|un|una)[$WS]+(?=[^$WS])", RegexOption.IGNORE_CASE); private val SIGN = Regex("[\\p{L}\\p{N}]")
    /** The first letter of a title that says something: "The Mill" is an M. "" when it has none. */
    fun initial(title: String): String = SIGN.find(title.trim().replace(ARTICLE, ""))?.value.orEmpty().uppercase(Locale.ROOT)

    private fun near(a: String, b: String, max: Int): Boolean { // letters wrong, missing, too many or swapped
        if (kotlin.math.abs(a.length - b.length) > max) return false; var p2 = IntArray(0); var p = IntArray(b.length + 1) { it }
        for (i in 1..a.length) { val c = IntArray(b.length + 1); c[0] = i; var low = i; for (j in 1..b.length) { c[j] = minOf(p[j] + 1, c[j - 1] + 1, p[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1); if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) c[j] = min(c[j], p2[j - 2] + 1); if (c[j] < low) low = c[j] }; if (low > max) return false; p2 = p; p = c }
        return p[b.length] <= max
    }
    /** Chinese, Japanese and Korean writing: there one or two signs are a word, and no gaps stand between words. [fold] takes Korean ones apart. */
    private fun dense(w: String) = w.any { it in '\u1100'..'\u11ff' || it in '\u3040'..'\u30ff' || it in '\u3400'..'\u9fff' || it in '\uac00'..'\ud7af' || it in '\uf900'..'\ufaff' }
    private fun letters(s: String, a: Int, b: Int): Int { var m = 0; for (i in a until b) m = m or (1 shl (s[i].code and 31)); return m }
    /** How well a word is met by the words of a [bag]. Slips of the finger are looked for only when nothing better is known. */
    private fun within(w: String, b: String?, known: Double): Double {
        if (b.isNullOrEmpty()) return 0.0; var top = 0.0; var k = b.indexOf(w); val inside = w.length > 2 || dense(w)
        while (k >= 0) { val e = k + w.length; if (k == 0 || b[k - 1] == '\n') { if (e == b.length || b[e] == '\n') return 1.0; top = .85 } else if (inside && top < .55) top = .55; k = b.indexOf(w, k + 1) }
        if (top > 0 || known >= .35 || w.length <= 3) return top; val most = if (w.length > 7) 2 else 1; val mine = letters(w, 0, w.length); var a = 0
        while (a < b.length) { var e = b.indexOf('\n', a); if (e < 0) e = b.length; val z = if (e - a > w.length + 1) a + w.length else e; if (z - a >= w.length - most && Integer.bitCount(mine xor letters(b, a, z)) <= 2 * most && near(w, b.substring(a, z), most)) return .35; a = e + 1 }
        return 0.0
    }
    /** Every word has to be found somewhere; small slips of the finger are forgiven. [extra]: more text of the thing with this id (a kept copy of the page). [bag]: the same as [bag] makes it, which is quicker. [keep]: which things count at all. */
    fun search(query: String, items: Collection<Item>, topicName: (String) -> String, extra: ((String) -> String?)? = null, keep: ((Item) -> Boolean)? = null, bag: ((String) -> String?)? = null): List<Item> {
        val q = words(query); if (q.isEmpty()) return emptyList(); val inside = q.associateWith { it.length > 2 || dense(it) }
        return items.mapNotNull { i -> if (keep != null && !keep(i)) return@mapNotNull null
            val fields = listOf(i.title to 5, i.tags.joinToString(" ") to 4, topicName(i.topic) to 3, i.note + " " + i.ask + " " + i.answer to 2, i.gist to 2, site(i.url) + " " + i.file + " " + i.by to 2, marksOf(i).joinToString(" ") { it.words } to 2, i.text + " " + (extra?.invoke(i.id) ?: "") to 1).map { words(it.first) to it.second }; var sum = 0.0
            for (w in q) { var best = 0.0; for ((ws, k) in fields) for (x in ws) { val m = if (x == w) 1.0 else if (x.startsWith(w)) .85 else if (inside.getValue(w) && x.contains(w)) .55 else if (w.length > 3 && near(w, if (x.length > w.length + 1) x.take(w.length) else x, if (w.length > 7) 2 else 1)) .35 else 0.0; if (m * k > best) best = m * k }; if (best < 1 && bag != null) best = max(best, within(w, bag.invoke(i.id), best)); if (best == 0.0) return@mapNotNull null; sum += best }
            i to sum / q.size
        }.sortedWith(compareByDescending<Pair<Item, Double>> { it.second }.thenByDescending { it.first.at }).map { it.first }
    }

    private val KIND = mapOf("video" to "video videos film films clip clips", "pdf" to "pdf pdfs", "picture" to "picture pictures photo photos image images screenshot screenshots", "audio" to "audio recording recordings podcast podcasts song songs voice", "table" to "spreadsheet spreadsheets excel table tables xlsx csv", "words" to "document documents docx", "slides" to "presentation presentations slides powerpoint pptx", "book" to "book books epub", "thought" to "thought thoughts note notes", "page" to "page pages article articles link links website", "post" to "post posts")
        .flatMap { (k, l) -> l.split(' ').map { it to k } }.toMap()
    private val MONTH = "january february march april may june july august september october november december".split(' '); private val FILL = "from in about the a an i saved that my with of on by some something kept which was were is".split(' ').toSet(); private val YEAR = Regex("20[0-9][0-9]")
    data class Wish(val q: String, val kind: String, val from: Long, val to: Long)
    /** Understands "the video from last week about loops": a kind, a time from..to and what is left to look for. null: plain words. */
    fun wish(query: String, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Wish? {
        val w = words(query); val used = HashSet<Int>(); var kind = ""; var from = 0L; var to = 0L; val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate(); val week = day.minusDays(day.dayOfWeek.value - 1L); val month = day.withDayOfMonth(1); val year = day.withDayOfYear(1)
        fun span(a: LocalDate, b: LocalDate, vararg at: Int) { if (to != 0L) return; from = a.atStartOfDay(zone).toInstant().toEpochMilli(); to = b.atStartOfDay(zone).toInstant().toEpochMilli(); at.forEach { used += it } }
        w.forEachIndexed { i, x -> val next = w.getOrNull(i + 1) ?: ""; val before = w.getOrNull(i - 1) ?: ""; val k = KIND[x]; val y = YEAR.matches(next)
            if (i in used) return@forEachIndexed
            if (kind.isEmpty() && k != null) { kind = k; used += i } else if (x == "today") span(day, day.plusDays(1), i) else if (x == "yesterday") span(day.minusDays(1), day, i)
            else if ((x == "this" || x == "last") && (next == "week" || next == "month" || next == "year")) { val o = if (x == "last") 1L else 0L; when (next) { "week" -> span(week.minusWeeks(o), week.minusWeeks(o - 1), i, i + 1); "month" -> span(month.minusMonths(o), month.minusMonths(o - 1), i, i + 1); else -> span(year.minusYears(o), year.minusYears(o - 1), i, i + 1) } }
            else if (x in MONTH && (x != "may" && x != "march" || i == w.lastIndex || before in setOf("in", "from", "last", "since") || y)) { val n = MONTH.indexOf(x) + 1; val a = LocalDate.of(if (y) next.toInt() else if (n > day.monthValue) day.year - 1 else day.year, n, 1); span(a, a.plusMonths(1), i, if (y) i + 1 else i, if (before == "last") i - 1 else i) }
            else if (YEAR.matches(x) && (before == "in" || before == "from")) { val a = LocalDate.of(x.toInt(), 1, 1); span(a, a.plusYears(1), i) } }
        return if (used.isEmpty()) null else Wish(w.filterIndexed { i, x -> i !in used && x !in FILL }.joinToString(" "), kind, from, to)
    }
    fun count(text: String): Int { var n = 0; parts(text.reader()) { val t = fold(it); split(t) { _, _ -> n++ } }; return n }
    /** Minutes it takes to read so many words. */
    fun minutes(count: Int): Int = max(1, Math.round(count / 230.0).toInt())
    fun minutes(text: String): Int = minutes(count(text))
}
