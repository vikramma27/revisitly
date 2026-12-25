package com.revisitly.app.core

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CharacterCodingException
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import java.util.zip.DataFormatException
import java.util.zip.Inflater
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** A file that cannot be opened. The message is written for the person. */
class Closed(message: String) : Exception(message)

/** One piece of a text to read. [k]: h1 h2 h3 p li quote code row img; [d] depth and [n] number of a point in a list. Bold and slanted words in [t] stand between the signs [Unpack.B] [Unpack.b], [Unpack.I] [Unpack.i]. */
data class Block(val k: String, val t: String = "", val d: Int = 0, val n: Int = 0, val cells: List<String>? = null, val head: Boolean = false, val src: String = "")
/** A block as the reader lays it out, or a piece of a very long one. [at]: the number of its block; [more]: it goes on from the piece above; [goes]: it goes on below. */
class Slip(val at: Int, val b: Block, val more: Boolean = false, val goes: Boolean = false)
data class Chapter(val t: String, val at: Int)
/** How a cell looks. Colours as #RRGGBB, "" when the file says nothing. */
data class CellLook(val code: String = "", val bold: Boolean = false, val ink: String = "", val fill: String = "", val right: Boolean = false, val centre: Boolean = false)
/** One sheet. [look]: for each cell which of the [styles]; [wide]: widths in letters, null the usual one, 0 hidden; [freeze]: rows and columns that stay; [merge]: from row, column to row, column. */
class Table(val rows: List<List<String>>, val look: List<List<Int>>, val styles: List<CellLook>, val wide: List<Double?>, val freeze: List<Int>, val merge: List<List<Int>>) { val cols = rows.maxOfOrNull { it.size } ?: 0 }
/** A paragraph on a slide. [z]: size of the letters as a part of the slide's height; [al]: "", c or r. */
data class Para(val t: String, val z: Double, val b: Boolean = false, val d: Int = 0, val al: String = "", val ink: String = "", val bu: Boolean = false)
/** Something on a slide, where it belongs (all from 0 to 1): a picture ([src]), a table ([cells]) or words ([ps]). [v]: "" top, c middle, b bottom. */
data class Piece(val x: Double, val y: Double, val w: Double, val h: Double, val src: String = "", val cells: List<List<String>>? = null, val ps: List<Para>? = null, val fill: String = "", val v: String = "")
data class Slide(val title: String, val bg: String, val items: List<Piece>)

/** What a file turned out to be. Its pictures are in the [box], under their src. */
sealed class Opened(val title: String, val by: String) {
    var box: Zip? = null; internal set
    class Text(val blocks: List<Block>, title: String = "", by: String = "", val chapters: List<Chapter> = emptyList(), val cover: String = "") : Opened(title, by)
    class Sheets(val names: List<String>, private val make: (Int) -> Table) : Opened("", "") { fun sheet(k: Int) = guarded { make(k) } }
    class Slides(val slides: List<Slide>, val ratio: Double, val ink: String, title: String, by: String) : Opened(title, by)
}

private const val BIG = "This file is too large to open here."
private const val BROKEN = "This file is damaged or protected."
private val MOST = min(300_000_000L, Runtime.getRuntime().maxMemory() / 4) // a file that unpacks to more than this is not opened (it could be made to fill the memory)
private fun <T> guarded(f: () -> T): T = try { f() } catch (e: DataFormatException) { throw Closed(BROKEN) } catch (e: IndexOutOfBoundsException) { throw Closed(BROKEN) } catch (e: OutOfMemoryError) { throw Closed(BIG) }

// ---- what JavaScript calls white, on every engine the same
internal val Char.white get() = this in '\t'..'\r' || this == ' ' || this == '\u00a0' || this == '\u1680' || this in '\u2000'..'\u200a' || this == '\u2028' || this == '\u2029' || this == '\u202f' || this == '\u205f' || this == '\u3000' || this == '\ufeff'
internal const val WS = "\\t\\n\\u000B\\f\\r \\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000\\ufeff"
internal val WHITE = Regex("[$WS]+")
internal fun String.strip() = trim { it.white }
internal fun two(n: Number) = n.toString().padStart(2, '0')
/** As toFixed in the browser: the exact value, halves away from zero. */
internal fun fixed(x: Double, n: Int): String = (if (x < 0) "-" else "") + BigDecimal(abs(x)).setScale(n, RoundingMode.HALF_UP).toPlainString()
/** As toExponential in the browser: 1.5000e+20. */
private fun power(x: Double, n: Int): String { if (x == 0.0) return fixed(0.0, n) + "e+0"; val d = BigDecimal(abs(x)).round(MathContext(n + 1, RoundingMode.HALF_UP)); val e = d.precision() - d.scale() - 1; val s = d.unscaledValue().toString().padEnd(n + 1, '0').take(n + 1); return (if (x < 0) "-" else "") + s[0] + (if (n > 0) "." + s.drop(1) else "") + "e" + (if (e < 0) "-" else "+") + abs(e) }
private fun num(s: String): Double = s.strip().toDoubleOrNull() ?: 0.0
private fun int(s: String): Int = num(s).toInt()

/** The box around the parts of a document: a zip archive. Give it a file that is mapped, not read, and it stays out of the memory. */
class Zip(bytes: ByteBuffer) {
    private class Part(val how: Int, val packed: Long, val size: Long, val at: Long)
    private val b = bytes.slice().order(ByteOrder.LITTLE_ENDIAN); private val parts = LinkedHashMap<String, Part>()
    private fun u16(at: Int) = b.getShort(at).toInt() and 0xffff
    private fun u32(at: Int) = b.getInt(at).toLong() and 0xffffffffL
    private fun bit(from: Int, n: Int) = ByteArray(n).also { val d = b.duplicate(); d.position(from); d.get(it) }
    init {
        val all = b.limit(); var e = all - 22; while (e >= 0 && b.getInt(e) != 0x06054b50) { if (all - e > 66000) e = -1 else e-- }; if (e < 0) throw Closed(BROKEN)
        var n = u16(e + 10); var at = u32(e + 16)
        while (n-- > 0 && at + 46 <= all && b.getInt(at.toInt()) == 0x02014b50) { val p = at.toInt(); val long = u16(p + 28); parts[String(bit(p + 46, long)).replace('\\', '/')] = Part(u16(p + 10), u32(p + 20), u32(p + 24), u32(p + 42)); at += 46 + long + u16(p + 30) + u16(p + 32) }
    }
    val names: Set<String> get() = parts.keys
    fun has(name: String) = name in parts
    fun bytes(name: String): ByteArray? = guarded { val f = parts[name] ?: return@guarded null
        if (f.size > MOST) throw Closed(BIG); val from = f.at.toInt() + 30 + u16(f.at.toInt() + 26) + u16(f.at.toInt() + 28); val raw = b.duplicate(); raw.position(from); raw.limit(min(from + f.packed, b.limit().toLong()).toInt())
        if (f.how == 0) return@guarded ByteArray(raw.remaining()).also { raw.get(it) }; if (f.how != 8) throw Closed("This file is packed in a way that cannot be opened here.")
        val z = Inflater(true); val feed = ByteArray(16384); var all = ByteArray(min(f.size, f.packed * 1040).toInt() + 1); var n = 0; var last = false
        try {
            while (!z.finished()) {
                if (z.needsInput()) { val k = min(feed.size, raw.remaining()); if (k > 0) { raw.get(feed, 0, k); z.setInput(feed, 0, k) } else { if (last) throw Closed(BROKEN); last = true; feed[0] = 0; z.setInput(feed, 0, 1) } }
                if (n == all.size) { if (n > MOST) throw Closed(BIG); all = all.copyOf(n * 2 + 1024) }; n += z.inflate(all, n, all.size - n); if (z.needsDictionary()) throw Closed(BROKEN)
            }
        } finally { z.end() }
        if (n == all.size) all else all.copyOf(n)
    }
    fun text(name: String): String = bytes(name)?.decodeToString()?.removePrefix("\ufeff") ?: ""
    class Link(val to: String, val type: String)
    /** What the parts of a document point to: id -> path. */
    fun links(name: String): Map<String, Link> { val dir = name.take(name.lastIndexOf('/') + 1); val out = LinkedHashMap<String, Link>(); Unpack.walk(text(dir + "_rels/" + name.drop(dir.length) + ".rels"), { n, a, _ -> if (n == "Relationship" && Unpack.attr(a, "TargetMode") != "External") out[Unpack.attr(a, "Id")] = Link(Unpack.path(dir, Unpack.attr(a, "Target")), Unpack.attr(a, "Type").substringAfterLast('/')) }); return out }
}

/**
 * Opens office files, e-books and tables without any help: Excel, Word, PowerPoint, LibreOffice, EPUB, CSV, Markdown.
 * Everything happens here, on the phone; nothing is sent anywhere. The same as web/core/unpack.js; shared proofs in tests/vectors. No libraries. Slow for large files: not on the screen's thread.
 */
object Unpack {
    fun path(dir: String, to: String): String { if (to.startsWith("/")) return to.drop(1); val p = dir.split('/').dropLast(1).toMutableList(); for (s in to.split('/')) if (s == "..") p.removeLastOrNull() else if (s != ".") p += s; return p.joinToString("/") }
    /** %20 and its like become signs again, except those that mean something in an address. */
    private fun decode(s: String): String { if ('%' !in s) return s; val out = java.io.ByteArrayOutputStream(); var i = 0
        while (i < s.length) { val v = if (s[i] == '%' && i + 2 < s.length) s.substring(i + 1, i + 3).takeIf { h -> h.all { it.isLetterOrDigit() } }?.toIntOrNull(16) else null; if (v != null && (v > 127 || v.toChar() !in ";/?:@&=+$,#")) { out.write(v); i += 3 } else { val n = if (s[i].isHighSurrogate() && i + 1 < s.length) 2 else 1; out.write(s.substring(i, i + n).toByteArray()); i += n } }
        return out.toByteArray().decodeToString() }

    // ---------- the smallest XML reader that is enough: tells of every tag and every text
    private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to "\u00a0", "mdash" to "—", "ndash" to "–", "hellip" to "…", "rsquo" to "’", "lsquo" to "‘", "rdquo" to "”", "ldquo" to "“", "copy" to "©", "reg" to "®", "deg" to "°", "times" to "×", "shy" to "", "eacute" to "é", "egrave" to "è", "agrave" to "à", "ccedil" to "ç", "ouml" to "ö", "uuml" to "ü", "auml" to "ä", "szlig" to "ß", "euro" to "€", "pound" to "£", "middot" to "·", "bull" to "•", "laquo" to "«", "raquo" to "»")
    private val SIGN = Regex("&(#x[0-9a-f]+|#[0-9]+|[a-z]+);", RegexOption.IGNORE_CASE)
    fun plain(s: String): String = if ('&' !in s) s else SIGN.replace(s) { m -> val e = m.groupValues[1]; if (e[0] != '#') NAMED[e] ?: m.value else { val n = (if (e[1] == 'x' || e[1] == 'X') e.drop(2).toIntOrNull(16) else e.drop(1).toIntOrNull()) ?: 0; if (n in 1..0x10ffff) String(Character.toChars(n)) else "" } }
    /** One attribute of a tag, "" when it is not there. A prefix before its name is left out, unless [name] has one itself. */
    fun attr(a: String, name: String): String {
        var i = 0; val all = a.length; val whole = ':' in name
        while (i < all) {
            while (i < all && a[i].white) i++; val from = i; while (i < all && a[i] != '=' && !a[i].white) i++; val to = i; while (i < all && a[i].white) i++; if (i >= all) return ""; if (a[i] != '=') continue
            i++; while (i < all && a[i].white) i++; if (i >= all) return ""; val q = a[i]; if (q != '"' && q != '\'') { while (i < all && !a[i].white) i++; continue }
            val e = a.indexOf(q, i + 1); if (e < 0) return ""; val at = to - name.length
            if (at >= from && a.startsWith(name, at) && (at == from || !whole && a[at - 1] == ':')) return plain(a.substring(i + 1, e)); i = e + 1
        }
        return ""
    }
    /** [open] (name, attributes, closed at once), [close] (name), [text]. Prefixes of names are left out. */
    fun walk(s: String, open: ((String, String, Boolean) -> Unit)? = null, close: ((String) -> Unit)? = null, text: ((String) -> Unit)? = null) {
        var i = 0
        while (true) {
            val a = s.indexOf('<', i); if (a < 0) { if (text != null && i < s.length) text(plain(s.substring(i))); return }; if (text != null && a > i) text(plain(s.substring(i, a)))
            if (s.startsWith("<!--", a)) { val e = s.indexOf("-->", a + 4); if (e < 0) return; i = e + 3; continue }; if (s.startsWith("<![CDATA[", a)) { val e = s.indexOf("]]>", a + 9); if (e < 0) return; text?.invoke(s.substring(a + 9, e)); i = e + 3; continue }
            var b = s.indexOf('>', a); if (b < 0) return; val c = s[a + 1]; if (c == '!' || c == '?') { i = b + 1; continue }
            if (c != '/') { var q = '\u0000'; var k = a; while (k < b) { val h = s[k]; if (q != '\u0000') { if (h == q) q = '\u0000' } else if (h == '"' || h == '\'') q = h; k++; if (k == b && q != '\u0000') { val e = s.indexOf(q, b); if (e < 0) break; b = s.indexOf('>', e); if (b < 0) return } } } // a > inside quotes ends nothing
            val end = c == '/'; val self = s[b - 1] == '/'; val from = a + if (end) 2 else 1; var k = from; while (k < b && s[k] > ' ' && s[k] != '/') k++; var colon = from; while (colon < k && s[colon] != ':') colon++; val name = s.substring(if (colon < k) colon + 1 else from, k)
            if (end) close?.invoke(name) else { open?.invoke(name, s.substring(k, max(k, if (self) b - 1 else b)), self); if (self) close?.invoke(name) }; i = b + 1
        }
    }

    // ---------- blocks: how every text to read is kept
    const val B = '\u0001'; const val b = '\u0002'; const val I = '\u0003'; const val i = '\u0004'
    fun bare(s: String): String = if (s.none { it in B..i }) s else s.filter { it !in B..i }
    private val SPACES = Regex("[ \\t\\r\\f\\u000B\\u00a0]+"); private val BREAKS = Regex(" ?\\n ?")
    private class Pen { // collects words into blocks
        val out = ArrayList<Block>(); val s = StringBuilder(); var bold = false; var slant = false; private var onBold = false; private var onSlant = false
        fun write(t: String) { if (t.isEmpty()) return; if (t.any { !it.white }) { if (bold != onBold) { s.append(if (bold) B else b); onBold = bold }; if (slant != onSlant) { s.append(if (slant) I else i); onSlant = slant } }; s.append(t) }
        fun take(): String { if (onBold) s.append(b); if (onSlant) s.append(i); val t = s.toString(); s.setLength(0); onBold = false; onSlant = false; return t.replace(SPACES, " ").replace(BREAKS, "\n").strip() }
        fun end(k: String, d: Int = 0, n: Int = 0) { val t = take(); if (bare(t).strip().isNotEmpty()) out += Block(k, t, d, n) }
        val blank get() = s.all { it.white }
    }
    /** What is written in the cells of these tables: one row on each line. */
    fun wordsIn(all: List<Table>): String = all.joinToString("\n") { t -> t.rows.take(4000).joinToString("\n") { r -> r.filter { it.isNotEmpty() }.joinToString(" ") } }

    private val SKIP = "script style noscript template svg math head nav footer aside form button select iframe object".split(' ').toSet(); private val BLOCK = "p div section article main header figure figcaption ul ol dl dt dd table tbody thead tr address center".split(' ').toSet()
    private val HEAD = Regex("h[1-6]"); private val AWAY = Regex("^(https?:|data:)")
    /** A web page or a chapter of a book. [dir]: where its pictures are looked for. */
    fun fromHtml(html: String, dir: String = ""): Opened.Text {
        class Points(val num: Boolean) { var n = 0; var open = false }
        val pen = Pen(); val lists = ArrayList<Points>(); var skip = ""; var deep = 0; var kind = ""; var cells: ArrayList<String>? = null; var head = false; val title = StringBuilder(); var inTitle = false; var code = false
        fun flush() { if (cells != null) return; val l = lists.lastOrNull(); val k = kind.ifEmpty { if (l != null && l.open) "li" else "p" }; if (l != null && !kind.startsWith("h")) pen.end(k, lists.size - 1, if (l.open) l.n else 0) else pen.end(k); l?.open = false }
        walk(html, { name, a, self -> val n = name.lowercase(Locale.ROOT); if (n == "title" && title.isEmpty()) inTitle = true; if (skip.isNotEmpty()) { if (n == skip && !self) deep++; return@walk }; if (n in SKIP && !self) { skip = n; deep = 1; return@walk }
            when {
                HEAD.matches(n) -> { flush(); kind = if (n < "h4") n else "h3" }
                n == "li" -> { flush(); val l = lists.lastOrNull() ?: Points(false).also { lists += it }; if (l.num) l.n++; l.open = true }
                n == "ul" || n == "ol" -> { flush(); lists += Points(n == "ol") }
                n == "blockquote" -> { flush(); kind = "quote" }; n == "pre" -> { flush(); kind = "code"; code = true }; n == "tr" -> { flush(); cells = ArrayList(); head = false }
                (n == "td" || n == "th") && cells != null -> { pen.take(); if (n == "th") head = true }; n == "br" -> pen.s.append('\n')
                n == "b" || n == "strong" -> pen.bold = true; n == "i" || n == "em" || n == "cite" -> pen.slant = true
                n == "img" || n == "image" -> { val src = attr(a, "src").ifEmpty { attr(a, "href") }; if (src.isNotEmpty() && cells == null) { flush(); pen.out += Block("img", attr(a, "alt"), src = if (AWAY.containsMatchIn(src)) src else path(dir, decode(src))) } }
                n == "hr" -> flush(); n in BLOCK && cells == null -> if (lists.lastOrNull()?.open != true || !pen.blank) flush()
            }
        }, { name -> val n = name.lowercase(Locale.ROOT); if (n == "title") inTitle = false; if (skip.isNotEmpty()) { if (n == skip && --deep == 0) skip = ""; return@walk }; val row = cells
            when {
                HEAD.matches(n) || n == "blockquote" -> { flush(); kind = "" }
                n == "pre" -> { val t = pen.s.toString().trimStart('\n').trimEnd { it.white }; pen.s.setLength(0); if (t.isNotEmpty()) pen.out += Block("code", bare(t)); kind = ""; code = false }
                n == "li" -> flush(); n == "ul" || n == "ol" -> { flush(); lists.removeLastOrNull() }
                (n == "td" || n == "th") && row != null -> row += bare(pen.take()); n == "tr" && row != null -> { if (row.any { it.isNotEmpty() }) pen.out += Block("row", cells = row, head = head); cells = null }
                n == "b" || n == "strong" -> pen.bold = false; n == "i" || n == "em" || n == "cite" -> pen.slant = false; n in BLOCK && row == null -> flush()
            }
        }, { t -> if (inTitle) title.append(t); if (skip.isEmpty()) pen.write(if (code) t else t.replace(WHITE, " ")) }); flush(); return Opened.Text(pen.out, title.toString().replace(WHITE, " ").strip())
    }

    private val PICTURE = Regex("!\\[([^\\]]*)\\]\\([^)]*\\)"); private val LINK = Regex("\\[([^\\]]+)\\]\\([^)]*\\)"); private val BOLD = Regex("(\\*\\*|__)([^$WS](?:.*?[^$WS])?)\\1"); private val SLANT = Regex("(^|[^A-Za-z0-9_*])[*_]([^$WS](?:[^*_]*[^$WS])?)[*_](?![A-Za-z0-9_*])"); private val TICKS = Regex("`([^`]+)`")
    private val FENCE = Regex("^[$WS]*(```|~~~)"); private val TITLE = Regex("^(#{1,6})[$WS]+(.*?)[$WS]*#*$"); private val POINT = Regex("^([$WS]*)(?:[\\-*+]|([0-9]+)[.)])[$WS]+(.*)$"); private val QUOTE = Regex("^>[$WS]?(.*)$"); private val RULE = Regex("^[$WS]*([\\-*_])([$WS]*\\1){2,}[$WS]*$"); private val ROW = Regex("^[$WS]*\\|.*\\|[$WS]*$"); private val UNDER = Regex("^[$WS|:\\-]+$"); private val LINES = Regex("\\r\\n?"); private val GAPS = Regex("\\n{2,}")
    private fun ink(t: String) = t.replace(PICTURE) { it.groupValues[1] }.replace(LINK) { it.groupValues[1] }.replace(BOLD) { "$B${it.groupValues[2]}$b" }.replace(SLANT) { "${it.groupValues[1]}$I${it.groupValues[2]}$i" }.replace(TICKS) { it.groupValues[1] }
    fun fromMarkdown(s: String): List<Block> {
        val out = ArrayList<Block>(); val para = ArrayList<String>(); var code: ArrayList<String>? = null; fun flush() { if (para.isNotEmpty()) out += Block("p", ink(para.joinToString(" "))); para.clear() }
        for (line in s.replace(LINES, "\n").split('\n')) {
            val c = code; if (FENCE.containsMatchIn(line)) { if (c != null) { out += Block("code", c.joinToString("\n")); code = null } else { flush(); code = ArrayList() }; continue }; if (c != null) { c += line; continue }; if (line.strip().isEmpty()) { flush(); continue }
            val h = TITLE.find(line)?.groupValues; if (h != null) { flush(); out += Block("h" + min(3, h[1].length), ink(h[2])); continue }
            val p = POINT.find(line)?.groupValues; if (p != null) { flush(); out += Block("li", ink(p[3]), min(4, p[1].replace("\t", "  ").length shr 1), p[2].toIntOrNull() ?: 0); continue }
            val q = QUOTE.find(line)?.groupValues; if (q != null) { flush(); if (q[1].strip().isNotEmpty()) out += Block("quote", ink(q[1])); continue }
            if (RULE.containsMatchIn(line)) flush() else if (ROW.containsMatchIn(line)) { flush(); if (!UNDER.containsMatchIn(line)) out += Block("row", cells = line.strip().drop(1).dropLast(1).split('|').map { bare(ink(it.strip())) }, head = out.lastOrNull()?.k != "row") } else para += line.strip()
        }
        code?.let { if (it.isNotEmpty()) out += Block("code", it.joinToString("\n")) }; flush(); return out
    }
    private const val WHOLE = 3900; private const val LONG = 1800; private const val SHORT = 600
    /** What the reader lays out: a very long block (a text without empty lines is one) comes in pieces, because a phone stands still while it measures a million letters at once. Where lines end the pieces are short: the reader opens again at the piece where somebody stopped. A long paragraph of a book stays whole, as much as the voice of the phone reads in one go; what is longer is cut behind a sentence, if there is one. The blocks keep their numbers, for the marks count them. */
    fun pieces(all: List<Block>): List<Slip> { val out = ArrayList<Slip>(all.size); all.forEachIndexed { k, one -> val t = one.t; if (t.length <= WHOLE || one.k == "row" || one.k == "img") { out += Slip(k, one); return@forEachIndexed }
        var a = 0; var bold = false; var slant = false; while (a < t.length) { var z = min(t.length, a + LONG); if (z < t.length) { val back = z - 1 downTo a + LONG / 2; z = ((a + SHORT downTo a + SHORT / 3).firstOrNull { t[it] == '\n' } ?: back.firstOrNull { t[it] == '\n' } ?: back.firstOrNull { t[it].white && t[it - 1] in ".!?" } ?: back.firstOrNull { t[it].white })?.plus(1) ?: if (t[z - 1].isHighSurrogate()) z - 1 else z }
            val s = StringBuilder(z - a + 4); if (bold) s.append(B); if (slant) s.append(I); for (j in a until z) { when (t[j]) { B -> bold = true; Unpack.b -> bold = false; I -> slant = true; Unpack.i -> slant = false }; if (j < z - 1 || z == t.length || t[j] != '\n') s.append(t[j]) }
            out += Slip(k, one.copy(t = s.toString(), n = if (a > 0 && one.k == "li") -1 else one.n), a > 0, z < t.length); a = z } }; return out }
    private val TIMES = Regex("^[0-9]+$|-->|^WEBVTT"); private val TAGS = Regex("<[^>]+>")
    fun fromText(text: String, end: String): List<Block> {
        val s = text.replace(LINES, "\n"); if (end == "md" || end == "markdown") return fromMarkdown(s); if (end == "html" || end == "htm") return fromHtml(s).blocks; val parts = s.split(GAPS)
        if (end !in setOf("txt", "srt", "vtt", "")) return parts.map { Block("code", it.trimStart('\n').trimEnd { c -> c.white }) }.filter { it.t.isNotEmpty() }
        if (end == "srt" || end == "vtt") return parts.map { p -> p.split('\n').filter { l -> l.strip().let { it.isNotEmpty() && !TIMES.containsMatchIn(it) } }.joinToString(" ").replace(TAGS, "") }.filter { it.isNotEmpty() }.map { Block("p", it) }
        return parts.map { it.strip() }.filter { it.isNotEmpty() }.map { Block("p", it) }
    }

    // ---------- tables
    private val QUOTED = Regex("\"[^\"]*\""); private val NUMBER = Regex("^[$WS]*[\\-+(]?[^A-Za-z0-9_$WS]?[$WS]?[0-9][0-9,.$WS]*[%)]?[$WS]*$"); private val LINE = Regex("\\r?\\n")
    fun fromCsv(text: String, end: String): Opened.Sheets {
        val s = text.removePrefix("\ufeff"); val first = s.take(4000).replace(QUOTED, "").split(LINE).take(5).joinToString("\n"); val cut = if (end == "tsv" || end == "tab") '\t' else listOf(',', ';', '\t', '|').maxBy { c -> first.count { it == c } }
        val rows = ArrayList<List<String>>(); var row = ArrayList<String>(); val cell = StringBuilder(); var q = false; var k = 0; fun put() { row.add(cell.toString()); cell.setLength(0) }; fun line() { if (cell.endsWith('\r')) cell.setLength(cell.length - 1); put(); rows += row; row = ArrayList() }
        while (k < s.length) { val c = s[k]; if (q) { if (c == '"') { if (k + 1 < s.length && s[k + 1] == '"') { cell.append('"'); k++ } else q = false } else cell.append(c) } else if (c == '"' && cell.isEmpty()) q = true else if (c == cut) put() else if (c == '\n') { line(); if (rows.size >= 100_000) break } else cell.append(c); k++ }; if (cell.isNotEmpty() || row.isNotEmpty()) line()
        while (rows.isNotEmpty() && rows.last().all { it.isEmpty() }) rows.removeAt(rows.lastIndex)
        return Opened.Sheets(listOf("Table")) { Table(rows, rows.map { r -> r.map { if (NUMBER.containsMatchIn(it)) 1 else 0 } }, listOf(CellLook(), CellLook(right = true)), emptyList(), listOf(1, 0), emptyList()) }
    }
    private fun colOf(ref: String): Int { var n = 0; for (h in ref) { val c = h.code and 95; if (c < 65 || c > 90) break; n = n * 26 + c - 64 }; return n - 1 }
    private fun rowOf(ref: String) = (ref.filter { it in '0'..'9' }.toIntOrNull() ?: 0) - 1
    fun colName(column: Int): String { var n = column + 1; var s = ""; while (n > 0) { s = ('A' + (n - 1) % 26) + s; n = (n - 1) / 26 }; return s }

    private val BUILTIN = mapOf(1 to "0", 2 to "0.00", 3 to "#,##0", 4 to "#,##0.00", 9 to "0%", 10 to "0.00%", 11 to "0.00E+00", 12 to "# ?/?", 13 to "# ??/??", 14 to "d/m/yyyy", 15 to "d-mmm-yy", 16 to "d-mmm", 17 to "mmm-yy", 18 to "h:mm AM/PM", 19 to "h:mm:ss AM/PM", 20 to "h:mm", 21 to "h:mm:ss", 22 to "d/m/yyyy h:mm", 37 to "#,##0;(#,##0)", 38 to "#,##0;(#,##0)", 39 to "#,##0.00;(#,##0.00)", 40 to "#,##0.00;(#,##0.00)", 45 to "mm:ss", 46 to "[h]:mm:ss", 47 to "mm:ss.0", 48 to "##0.0E+0", 49 to "@")
    private val MONTHS = "January February March April May June July August September October November December".split(' '); private val DAYS = "Monday Tuesday Wednesday Thursday Friday Saturday Sunday".split(' ')
    fun general(v: Double): String { if (v.isNaN() || v.isInfinite()) return ""; val a = abs(v); if (a != 0.0 && (a >= 1e15 || a < 1e-9)) { val (m, e) = power(v, 4).split('e'); return m.trimEnd('0').trimEnd('.') + "E" + e }
        var s = fixed(v, if (a >= 1e11) 0 else (10 - floor(log10(if (a == 0.0) 1.0 else a)).toInt()).coerceIn(0, 10)); if ('.' in s) s = s.trimEnd('0').trimEnd('.'); return if (s == "-0") "0" else s }
    private val MONEY = Regex("\\[\\$([^\\]\\-]*)[^\\]]*\\]"); private val HOURS = Regex("\\[h+\\]", RegexOption.IGNORE_CASE); private val BRACKET = Regex("\\[(?!h+\\])[^\\]]*\\]", RegexOption.IGNORE_CASE); private val WIDTH = Regex("_."); private val FILLER = Regex("\\*."); private val SAID = Regex("\"[^\"]*\"|\\\\.")
    private val CLOCK = Regex("\"([^\"]*)\"|\\\\(.)|\\[(h+)\\]|(am/pm|a/p)|(y+|m+|d+|h+|s+)(?:\\.0+)?", RegexOption.IGNORE_CASE); private val WORD = Regex("\"([^\"]*)\"|\\\\(.)"); private val WORDS = Regex("\"([^\"]*)\"|\\\\(.)|[#0?]"); private val DIGITS = Regex("[#0?][#0?,]*(?:\\.([#0?]+))?"); private val COMMAS = Regex(",+(?=\\.)")
    private fun say(m: MatchResult) = (m.groups[1]?.value ?: "") + (m.groups[2]?.value ?: "")
    /** Shows a number the way its cell asks for. A small part of what Excel can do, the part that is used. */
    fun shown(value: Double, code: String, base1904: Boolean = false): String {
        var v = value; if (code.isEmpty() || code.equals("general", true) || code == "@") return general(v); val parts = code.split(';'); var f = if (v < 0 && parts.size > 1) parts[1] else if (v == 0.0 && parts.size > 2) parts[2] else parts[0]; if (v < 0 && parts.size > 1) v = -v
        f = f.replace(MONEY) { "\"${it.groupValues[1]}\"" }.replace(BRACKET, "").replace(WIDTH, " ").replace(FILLER, ""); val pure = f.replace(SAID, ""); if (pure.strip().equals("general", true)) return general(v)
        if (pure.any { it.lowercaseChar() in "ymdhs" }) {
            if (v < 0 || v > 2958466) return general(v); val d = LocalDateTime.ofEpochSecond(Math.round((v + (if (base1904) 1462 else 0) - (if (v < 60 && !base1904) 25568 else 25569)) * 86400), 0, ZoneOffset.UTC); val am = f.contains("am/pm", true) || f.contains("a/p", true); var time = false
            return CLOCK.replace(f) { m -> val g = m.groups; val x = g[5]?.value
                if (g[1] != null) g[1]!!.value else if (g[2] != null) g[2]!!.value else if (g[3] != null) { time = true; floor(v * 24 + 1e-9).toLong().toString() } else if (g[4] != null) (if (d.hour < 12) "AM" else "PM") else { val n = x!!.length
                    when (x[0].lowercaseChar()) { 'y' -> if (n > 2) d.year.toString() else two(d.year % 100); 'd' -> when (n) { 1 -> d.dayOfMonth.toString(); 2 -> two(d.dayOfMonth); 3 -> DAYS[d.dayOfWeek.value - 1].take(3); else -> DAYS[d.dayOfWeek.value - 1] }
                        'h' -> { time = true; val h = if (am) (d.hour % 12).let { if (it == 0) 12 else it } else d.hour; if (n > 1) two(h) else h.toString() }; 's' -> if (n > 1) two(d.second) else d.second.toString()
                        else -> { val minutes = time || f.drop(m.range.last + 1).firstOrNull { it.lowercaseChar() in 'a'..'z' }?.lowercaseChar() == 's'; val k = d.monthValue; if (minutes && n < 3) (if (n > 1) two(d.minute) else d.minute.toString()) else when (n) { 1 -> k.toString(); 2 -> two(k); 3 -> MONTHS[k - 1].take(3); 5 -> MONTHS[k - 1].take(1); else -> MONTHS[k - 1] } } } } }.strip()
        }
        val m = DIGITS.find(pure) ?: return f.replace(WORD) { say(it) }.strip(); if ('/' in pure && '?' in pure) return general(v); if ('%' in pure) v *= 100; val tail = m.groups[1]?.value ?: ""; val least = tail.count { it == '0' }; val most = tail.length
        val part = pure.substring(m.range.first).takeWhile { it in "#0?,." }; val thousands = part.takeLastWhile { it == ',' }.length.let { if (it > 0) it else COMMAS.find(part)?.value?.length ?: 0 }; if (thousands > 0) v /= 1000.0.pow(thousands)
        if (pure.contains("e+", true) || pure.contains("e-", true)) { val (a, e) = power(v, most).split('e'); return a + "E" + e[0] + two(e.drop(1).toInt()) }
        var s = fixed(abs(v), most); if (most > least) { var k = most - least; while (k-- > 0 && s.endsWith('0')) s = s.dropLast(1); s = s.removeSuffix(".") }
        if (m.value.indices.any { it > 0 && it < m.value.lastIndex && m.value[it] == ',' && m.value[it - 1] != ',' && m.value[it + 1].let { c -> c != ',' && c != '.' } }) { val whole = s.substringBefore('.'); s = whole.reversed().chunked(3).joinToString(",").reversed() + s.drop(whole.length) }
        val front = m.value.substringBefore('.').count { it == '0' }; val whole = s.substringBefore('.').length; if (front == 0 && (s == "0" || s.startsWith("0."))) s = s.drop(1) else if (front > 1 && whole < front) s = "0".repeat(front - whole) + s
        if (v < 0 && s.any { it in '1'..'9' }) s = "-$s"; val at = f.indexOfFirst { it in "#0?" }; var k = at; while (k < f.length && f[k] in "#0?,.") k++; return (f.take(at).replace(WORDS) { say(it) } + s + f.drop(k).replace(WORDS) { say(it) }).strip()
    }

    private val OFF = setOf("0", "false", "off"); private fun yes(s: String) = s == "1" || s == "true"
    private val CODED = Regex("_x([0-9A-F]{4})_"); private val FULL = Regex("FF[0-9A-F]{6}", RegexOption.IGNORE_CASE); private val HEX8 = Regex("[0-9A-F]{8}", RegexOption.IGNORE_CASE); private val PARTS = setOf("numFmts", "fonts", "fills", "cellXfs", "cellStyleXfs", "dxfs", "borders", "cellStyles")
    private fun xlsx(box: Zip): Opened {
        val links = box.links("xl/workbook.xml"); val sheets = ArrayList<Pair<String, String>>(); var old = false
        walk(box.text("xl/workbook.xml").ifEmpty { box.text(box.names.find { it.endsWith("workbook.xml") } ?: "") }, { n, a, _ -> if (n == "sheet" && attr(a, "state").let { it != "veryHidden" && it != "hidden" }) { val l = links[attr(a, "r:id")]; if (l?.type == "worksheet") sheets += attr(a, "name") to l.to } else if (n == "workbookPr" && yes(attr(a, "date1904"))) old = true })
        if (sheets.isEmpty()) throw Closed("There is no sheet in this file."); fun part(type: String, name: String) = links.values.find { it.type == type }?.to ?: name
        val shared by lazy { val out = ArrayList<String>(); val s = StringBuilder(); var inT = false; var ph = false; walk(box.text(part("sharedStrings", "xl/sharedStrings.xml")), { n, _, _ -> when (n) { "si" -> s.setLength(0); "t" -> inT = true; "rPh" -> ph = true } },
            { n -> when (n) { "si" -> out += s.toString().let { t -> if ("_x" !in t) t else CODED.replace(t) { m -> m.groupValues[1].let { h -> if (h == "000D") "" else h.toInt(16).toChar().toString() } } }; "t" -> inT = false; "rPh" -> ph = false } }, { t -> if (inT && !ph) s.append(t) }); out }
        val styles by lazy {
            class Fill { var on = false; var c = "" }; val codes = HashMap(BUILTIN); val fonts = ArrayList<CellLook>(); val fills = ArrayList<Fill>(); val out = ArrayList<CellLook>(); var where = ""
            walk(box.text(part("styles", "xl/styles.xml")), { n, a, _ -> when {
                n in PARTS -> where = n; n == "numFmt" && where == "numFmts" -> codes[int(attr(a, "numFmtId"))] = attr(a, "formatCode"); n == "font" && where == "fonts" -> fonts += CellLook()
                where == "fonts" && fonts.isNotEmpty() -> if (n == "b" && attr(a, "val") !in OFF) fonts[fonts.lastIndex] = fonts.last().copy(bold = true) else if (n == "color" && FULL.matches(attr(a, "rgb"))) fonts[fonts.lastIndex] = fonts.last().copy(ink = "#" + attr(a, "rgb").drop(2).uppercase(Locale.ROOT))
                n == "fill" && where == "fills" -> fills += Fill(); where == "fills" && n == "patternFill" -> fills.lastOrNull()?.on = attr(a, "patternType") == "solid"; where == "fills" && n == "fgColor" -> fills.lastOrNull()?.let { if (it.on && HEX8.matches(attr(a, "rgb"))) it.c = "#" + attr(a, "rgb").drop(2).uppercase(Locale.ROOT) }
                n == "xf" && where == "cellXfs" -> { val f = fonts.getOrNull(int(attr(a, "fontId"))) ?: CellLook(); out += CellLook(codes[int(attr(a, "numFmtId"))] ?: "", f.bold, f.ink.takeIf { it != "#000000" } ?: "", fills.getOrNull(int(attr(a, "fillId")))?.c?.takeIf { it != "#FFFFFF" } ?: "") }
                n == "alignment" && where == "cellXfs" && out.isNotEmpty() -> { val h = attr(a, "horizontal"); if (h == "right") out[out.lastIndex] = out.last().copy(right = true) else if (h == "center") out[out.lastIndex] = out.last().copy(centre = true) }
            } }); if (out.isEmpty()) out += CellLook(); out }
        return Opened.Sheets(sheets.map { it.first }) { k ->
            val rows = ArrayList<ArrayList<String>>(); val look = ArrayList<ArrayList<Int>>(); val wide = ArrayList<Double?>(); val merge = ArrayList<List<Int>>(); val freeze = mutableListOf(0, 0); val made = styles.mapTo(ArrayList()) { it.copy(code = "") }; val kinds = HashMap<Int, Int>()
            fun style(s: Int, num: Boolean): Int { val m = made.getOrNull(s); if (!num || m?.right == true || m?.centre == true) return s; return kinds.getOrPut(s) { made += (m ?: CellLook()).copy(right = true); made.lastIndex } }
            var r = -1; var c = -1; var row: ArrayList<String>? = null; var lk = ArrayList<Int>(); var type = ""; var s = 0; val v = StringBuilder(); var on = false; var full = false
            walk(box.text(sheets[k].second), { n, a, _ -> if (!full) when (n) {
                "c" -> { val ref = attr(a, "r"); c = if (ref.isNotEmpty()) colOf(ref) else c + 1; type = attr(a, "t"); s = int(attr(a, "s")); v.setLength(0) }; "v", "t" -> on = true
                "row" -> { val q = int(attr(a, "r")); r = if (q > 0) q - 1 else r + 1; c = -1; if (r >= 100_000) full = true else { while (rows.size <= r) { rows.add(ArrayList()); look.add(ArrayList()) }; row = rows[r]; lk = look[r] } }
                "col" -> { val w = num(attr(a, "width")); val hide = yes(attr(a, "hidden")); for (q in max(0, int(attr(a, "min")) - 1) until min(int(attr(a, "max")), 400)) { while (wide.size <= q) wide += null; wide[q] = if (hide) 0.0 else Math.round(w * 10) / 10.0 } }
                "mergeCell" -> { val p = attr(a, "ref").split(':'); if (p.size > 1 && p[1].isNotEmpty()) merge += listOf(rowOf(p[0]), colOf(p[0]), rowOf(p[1]), colOf(p[1])) }; "pane" -> if (attr(a, "state").startsWith("frozen")) { freeze[0] = int(attr(a, "ySplit")); freeze[1] = int(attr(a, "xSplit")) }
            } }, { n -> if (!full) { val to = row; if (n == "v" || n == "t") on = false else if (n == "c" && c in 0..999 && to != null) { val x = v.toString(); var num = false
                val t = when (type) { "s" -> shared.getOrNull(int(x)) ?: ""; "b" -> if (x == "1") "TRUE" else if (x.isNotEmpty()) "FALSE" else ""; "str", "inlineStr", "e", "d" -> x; else -> if (x.isEmpty()) "" else { num = true; shown(x.strip().toDoubleOrNull() ?: Double.NaN, styles.getOrNull(s)?.code ?: "", old) } }
                val q = style(s, num); if (t.isNotEmpty() || made.getOrNull(q)?.fill?.isNotEmpty() == true) { while (to.size <= c) { to += ""; lk += 0 }; to[c] = t; lk[c] = q } } } }, { t -> if (on && !full) v.append(t) })
            while (rows.isNotEmpty() && rows.last().all { it.isEmpty() }) { rows.removeAt(rows.lastIndex); look.removeAt(look.lastIndex) }; Table(rows, look, made, wide, freeze, merge)
        }
    }
    private val NUMERIC = setOf("float", "percentage", "currency", "date", "time")
    private fun ods(box: Zip): Opened {
        class Sheet(val name: String) { val rows = ArrayList<List<String>>(); val look = ArrayList<List<Int>>() }; class Cell(val n: Int, val num: Boolean) { val t = StringBuilder() }
        val all = ArrayList<Sheet>(); var sheet: Sheet? = null; var row = ArrayList<String>(); var lk = ArrayList<Int>(); var times = 1; var cell: Cell? = null; var deep = 0; var paras = 0; var note = 0; fun many(a: String, n: String) = min(max(1, int(attr(a, n))), 1000)
        walk(box.text("content.xml"), { n, a, _ -> val c = cell; if (n == "table") { if (deep++ == 0) sheet = Sheet(attr(a, "name")).also { all += it } } else if (sheet != null) when (n) {
            "table-row" -> { row = ArrayList(); lk = ArrayList(); times = many(a, "number-rows-repeated") }; "table-cell", "covered-table-cell" -> { cell = Cell(many(a, "number-columns-repeated"), attr(a, "value-type") in NUMERIC); paras = 0 }; "annotation" -> note++
            "p" -> if (c != null && note == 0) { if (paras++ > 0) c.t.append('\n') }; "s" -> if (c != null && note == 0) c.t.append(" ".repeat(many(a, "c"))) }
        }, { n -> val s = sheet; val c = cell; if (n == "table") { if (--deep == 0) { s?.let { while (it.rows.isNotEmpty() && it.rows.last().all { x -> x.isEmpty() }) { it.rows.removeAt(it.rows.lastIndex); it.look.removeAt(it.look.lastIndex) } }; sheet = null } } else if (s != null) when (n) {
            "annotation" -> note--; "table-cell", "covered-table-cell" -> if (c != null) { val t = c.t.toString(); var q = 0; while (q++ < c.n && row.size < 1000) { row += t; lk += if (c.num && t.isNotEmpty()) 1 else 0 }; cell = null }
            "table-row" -> { while (row.isNotEmpty() && row.last().isEmpty()) { row.removeAt(row.lastIndex); lk.removeAt(lk.lastIndex) }; var q = 0; val k = if (row.isNotEmpty()) times else min(times, 200); while (q++ < k && s.rows.size < 100_000) { s.rows += row; s.look += lk } } }
        }, { t -> val c = cell; if (c != null && note == 0 && paras > 0) c.t.append(t) })
        if (all.isEmpty()) throw Closed("There is no sheet in this file."); return Opened.Sheets(all.map { it.name }) { k -> Table(all[k].rows, all[k].look, listOf(CellLook(), CellLook(right = true)), emptyList(), listOf(0, 0), emptyList()) }
    }

    // ---------- documents
    private class Facts(val title: String, val by: String)
    private fun facts(box: Zip): Facts { val title = StringBuilder(); var by = ""; var on = ""; walk(box.text("docProps/core.xml").ifEmpty { box.text("meta.xml") }, { n, _, _ -> on = n }, { on = "" }, { t -> if (on == "title") title.append(t) else if ((on == "creator" || on == "initial-creator") && by.isEmpty()) by = t }); return Facts(title.toString().strip(), by.strip()) }
    private val HEADING = Regex("^heading ([0-9])$", RegexOption.IGNORE_CASE); private val CITED = Regex("^(intense )?quote$", RegexOption.IGNORE_CASE)
    private fun docx(box: Zip): Opened {
        val name = "word/document.xml"; if (!box.has(name)) throw Closed(BROKEN); val links = box.links(name); val heads = HashMap<String, String>(); val lists = HashMap<String, Map<Int, String>>(); val abs = HashMap<String, HashMap<Int, String>>(); val byStyle = HashMap<String, Pair<Int, String>>(); var id = ""; var cur = ""; var lvl = 0
        walk(box.text("word/styles.xml"), { n, a, _ -> if (n == "style") id = attr(a, "styleId") else if (id.isNotEmpty()) { val v = attr(a, "val"); when (n) {
            "name" -> { val m = HEADING.find(v); if (m != null) heads[id] = "h" + min(3, m.groupValues[1].toInt()) else if (v.equals("title", true)) heads[id] = "h1" else if (CITED.matches(v)) heads[id] = "quote" }
            "numId" -> byStyle[id] = (byStyle[id]?.first ?: 0) to v; "ilvl" -> byStyle[id] = int(v) to (byStyle[id]?.second ?: ""); "outlineLvl" -> if (id !in heads && int(v) < 9) heads[id] = "h" + min(3, int(v) + 1) } } })
        walk(box.text("word/numbering.xml"), { n, a, _ -> when (n) { "abstractNum" -> { cur = attr(a, "abstractNumId"); abs[cur] = HashMap() }; "lvl" -> lvl = int(attr(a, "ilvl")); "numFmt" -> if (cur.isNotEmpty()) abs[cur]?.put(lvl, attr(a, "val")); "num" -> { id = attr(a, "numId"); cur = "" }; "abstractNumId" -> lists[id] = abs[attr(a, "val")] ?: emptyMap() } })
        val pen = Pen(); val counts = HashMap<String, Int>(); var style = ""; var num = ""; var depth = 0; var inT = false; var skip = 0; var props = false; var rows = 0; var row: ArrayList<String>? = null; var cell: ArrayList<String>? = null; var tables = 0; var level = -1
        walk(box.text(name), { n, a, self -> if (skip > 0) { if (n == "Fallback" && !self) skip++ } else when (n) {
            "Fallback" -> if (!self) skip = 1; "p" -> { style = ""; num = ""; depth = 0; level = -1; if (cell == null && pen.blank) pen.s.setLength(0) }; "pStyle" -> style = attr(a, "val"); "numId" -> num = attr(a, "val"); "ilvl" -> depth = int(attr(a, "val")); "outlineLvl" -> level = int(attr(a, "val")); "r" -> { pen.bold = false; pen.slant = false }; "rPr" -> props = true
            "b" -> if (props) pen.bold = attr(a, "val") !in OFF; "i" -> if (props) pen.slant = attr(a, "val") !in OFF; "t" -> inT = !self; "tab" -> if (!props) pen.s.append(' '); "br", "cr" -> pen.s.append('\n'); "noBreakHyphen" -> pen.s.append('-'); "blip" -> { val l = links[attr(a, "embed")]; if (l != null && cell == null) { pen.end("p"); pen.out += Block("img", src = l.to) } }
            "tbl" -> if (++tables == 1) rows = 0; "tr" -> if (tables == 1) row = ArrayList(); "tc" -> if (tables == 1) cell = ArrayList()
        } }, { n -> if (skip > 0) { if (n == "Fallback") skip-- } else when (n) {
            "t" -> inT = false; "rPr" -> props = false; "r" -> { pen.bold = false; pen.slant = false }
            "p" -> { val c = cell; val h = heads[style] ?: if (level in 0..8) "h" + min(3, level + 1) else ""
                if (c != null) { val t = bare(pen.take()); if (t.isNotEmpty()) c += t } else if (h.startsWith("h")) { val t = bare(pen.take()); if (t.isNotEmpty()) pen.out += Block(h, t) } else {
                    if (num.isEmpty()) byStyle[style]?.let { if (it.second.isNotEmpty()) { depth = it.first; num = it.second } }
                    if (num.isNotEmpty() && num != "0") { val how = lists[num]?.get(depth) ?: "bullet"; var k = 0; if (how != "bullet" && how != "none") { k = (counts["$num:$depth"] ?: 0) + 1; counts["$num:$depth"] = k; for (q in depth + 1..8) counts.remove("$num:$q") }; pen.end("li", depth, k) } else pen.end(h.ifEmpty { "p" }) } }
            "tc" -> if (tables == 1) { row?.add(cell?.joinToString("\n") ?: ""); cell = null }; "tr" -> if (tables == 1) { row?.let { if (it.any { x -> x.isNotEmpty() }) pen.out += Block("row", cells = it, head = rows == 0) }; rows++ }; "tbl" -> tables--
        } }, { t -> if (inT && skip == 0) pen.write(t) }); pen.end("p"); val f = facts(box); return Opened.Text(pen.out, f.title, f.by)
    }
    private fun odt(box: Zip): Opened {
        val xml = box.text("content.xml"); if (xml.isEmpty()) throw Closed(BROKEN); val pen = Pen(); var lists = 0; var kind = ""; var row: ArrayList<String>? = null; var cell: ArrayList<String>? = null; var first = false; var note = 0; val fat = HashMap<String, BooleanArray>(); var sty = ""; val spans = ArrayList<Pair<Boolean, Boolean>>()
        walk(xml, { n, a, _ -> if (n == "style") { sty = attr(a, "name"); fat[sty] = BooleanArray(2) } else if (n == "text-properties" && sty.isNotEmpty()) { if (attr(a, "font-weight") == "bold") fat[sty]!![0] = true; if (attr(a, "font-style") == "italic") fat[sty]!![1] = true; sty = "" } else if (n == "note" || n == "annotation") note++ else if (note == 0) when (n) {
            "h" -> kind = "h" + min(3, int(attr(a, "outline-level")).let { if (it == 0) 1 else it }); "p" -> kind = if (attr(a, "style-name").startsWith("Title")) "h1" else if (lists > 0) "li" else "p"; "list" -> lists++
            "span" -> { val f = fat[attr(a, "style-name")]; spans += pen.bold to pen.slant; if (f?.get(0) == true) pen.bold = true; if (f?.get(1) == true) pen.slant = true }; "s" -> pen.s.append(" ".repeat(max(1, int(attr(a, "c"))))); "tab" -> pen.s.append(' '); "line-break" -> pen.s.append('\n')
            "image" -> { val h = attr(a, "href"); if (h.isNotEmpty() && box.has(h) && cell == null) pen.out += Block("img", src = h) }; "table" -> first = true; "table-row" -> row = ArrayList(); "table-cell" -> cell = ArrayList() }
        }, { n -> if (n == "note" || n == "annotation") note-- else if (note == 0) { val c = cell; val r = row; when (n) {
            "h", "p" -> if (c != null) { val t = bare(pen.take()); if (t.isNotEmpty()) c += t } else if (kind.startsWith("h")) { val t = bare(pen.take()); if (t.isNotEmpty()) pen.out += Block(kind, t) } else if (kind == "li") pen.end(kind, max(0, lists - 1)) else pen.end(kind)
            "list" -> lists--; "span" -> spans.removeLastOrNull()?.let { pen.bold = it.first; pen.slant = it.second }; "table-cell" -> if (r != null) { r += c?.joinToString("\n") ?: ""; cell = null }; "table-row" -> if (r != null) { if (r.any { it.isNotEmpty() }) pen.out += Block("row", cells = r, head = first); first = false; row = null } } }
        }, { t -> if (note == 0 && kind.isNotEmpty()) pen.write(t.replace(WHITE, " ")) }); val f = facts(box); return Opened.Text(pen.out, f.title, f.by)
    }
    private fun epub(box: Zip): Opened {
        class Part(val to: String, val type: String); var opf = ""; walk(box.text("META-INF/container.xml"), { n, a, _ -> if (n == "rootfile" && opf.isEmpty()) opf = attr(a, "full-path") }); val dir = opf.take(opf.lastIndexOf('/') + 1); val man = HashMap<String, Part>(); val order = ArrayList<String>(); var title = ""; var by = ""; var on = ""; var cover = ""
        if (!box.has(opf)) throw Closed(BROKEN); if (box.has("META-INF/encryption.xml") && "EncryptedData" in box.text("META-INF/encryption.xml") && box.has("META-INF/rights.xml")) throw Closed("This book is locked by its shop. Only its own app can open it.")
        walk(box.text(opf), { n, a, _ -> on = n; if (n == "item") { val id = attr(a, "id"); man[id] = Part(path(dir, decode(attr(a, "href"))), attr(a, "media-type")); if ("cover-image" in attr(a, "properties")) cover = id } else if (n == "itemref" && attr(a, "linear") != "no") order += attr(a, "idref") else if (n == "meta" && attr(a, "name") == "cover" && cover.isEmpty()) cover = attr(a, "content") },
            { on = "" }, { t -> if (on == "title" && title.isEmpty()) title = t.strip() else if (on == "creator" && by.isEmpty()) by = t.strip() })
        val blocks = ArrayList<Block>(); val chapters = ArrayList<Chapter>(); for (id in order) { val m = man[id] ?: continue; if ("html" !in m.type) continue; val got = fromHtml(box.text(m.to), m.to.take(m.to.lastIndexOf('/') + 1)).blocks; if (got.isEmpty()) continue; got.find { it.k.startsWith("h") }?.let { chapters += Chapter(bare(it.t), blocks.size) }; blocks += got }
        return Opened.Text(blocks, title, by, chapters, man[cover]?.to ?: "")
    }

    // ---------- presentations: every slide with its things where they belong (all measures from 0 to 1)
    private fun at(x: Double) = Math.round(x * 1e4) / 1e4
    private class Level { var ink: String? = null; var z = 0.0; var b = false; var bu: Boolean? = null; var al: String? = null
        fun over(o: Level?): Level { if (o != null) { o.ink?.let { ink = it }; if (o.z != 0.0) z = o.z; if (o.b) b = true; o.bu?.let { bu = it }; o.al?.let { al = it } }; return this } }
    private class Words0 { val t = StringBuilder(); var d = 0; var al: String? = null; var bu: Boolean? = null; var z = 0.0; var b = false; var ink = "" }
    private class Group { var off: DoubleArray? = null; var ext: DoubleArray? = null; var co: DoubleArray? = null; var ce: DoubleArray? = null }
    private class Thing { val ps = ArrayList<Words0>(); var ph = ""; var idx = ""; var o: DoubleArray? = null; var e: DoubleArray? = null; var v = ""; var fill: String? = null; var src = ""; var cells: List<List<String>>? = null; var lst: Array<Level?>? = null }
    private class Layer(val bg: String, val items: List<Thing>, val styles: MutableMap<String, Array<Level?>>)
    private val TONES = Regex("dk1|lt1|dk2|lt2|accent[1-6]"); private val LEVEL = Regex("lvl([1-9])pPr"); private val BIG_ONES = setOf("title", "ctrTitle"); private val SMALL_ONES = setOf("sldNum", "dt", "ftr")
    private fun pptx(box: Zip): Opened {
        val name = "ppt/presentation.xml"; val links = box.links(name); val order = ArrayList<String>(); var wide = 9144000.0; var high = 6858000.0; fun pair(a: String, x: String, y: String) = doubleArrayOf(num(attr(a, x)), num(attr(a, y)))
        walk(box.text(name), { n, a, _ -> if (n == "sldId") order += links[attr(a, "r:id")]?.to ?: "" else if (n == "sldSz") { num(attr(a, "cx")).let { if (it != 0.0) wide = it }; num(attr(a, "cy")).let { if (it != 0.0) high = it } } }); if (order.isEmpty()) throw Closed("There is no slide in this file.")
        val scheme = HashMap<String, String>(); var tone = ""; walk(box.text(links.values.find { it.type == "theme" }?.to ?: "ppt/theme/theme1.xml"), { n, a, _ -> if (TONES.matches(n)) tone = n else if (tone.isNotEmpty() && (n == "srgbClr" || n == "sysClr") && tone !in scheme) scheme[tone] = "#" + attr(a, "lastClr").ifEmpty { attr(a, "val") }.uppercase(Locale.ROOT) }, { n -> if (n == tone) tone = "" })
        for ((k, v) in listOf("bg1" to "lt1", "tx1" to "dk1", "bg2" to "lt2", "tx2" to "dk2")) scheme[v]?.let { scheme[k] = it }
        val kept = HashMap<String, Layer>()
        fun read(file: String, under: Layer?): Layer = kept.getOrPut(file) { // under: what the layout says about the same place
            val near = box.links(file); val items = ArrayList<Thing>(); val groups = ArrayList<Group>(); var bg = under?.bg ?: ""; var it: Thing? = null; var p: Words0? = null; var run = false; var runInk: String? = null; var inPr = false; var inT = false; var line = 0; var inBg = false; var cells: ArrayList<ArrayList<String>>? = null; var cell: ArrayList<String>? = null; var text = false; var skip = 0; var lst: Array<Level?>? = null; var lv = 0; var def = false; val styles: MutableMap<String, Array<Level?>> = under?.styles ?: HashMap()
            fun colour(c: String) { val l = lst; val o = it; if (line > 0) return; if (l != null) { val x = l[lv]; if (def && x != null && c.isNotEmpty() && x.ink == null) x.ink = c; return }; if (run && inPr) { if (runInk == null) runInk = c } else if (inBg) bg = c else if (o != null && !text && o.fill == null) o.fill = c }
            walk(box.text(file), { n, a, self -> if (skip > 0) { if (n == "Fallback" && !self) skip++ } else { val o = it; val q = p; val g = groups.lastOrNull(); val l = lst?.get(lv); when (n) {
                "titleStyle", "bodyStyle", "otherStyle" -> lst = arrayOfNulls<Level>(9).also { styles[n] = it }; "lstStyle" -> if (o != null && !self) lst = arrayOfNulls<Level>(9).also { o.lst = it }; "defRPr" -> if (l != null) { def = !self; val z = num(attr(a, "sz")) / 100; if (z != 0.0) l.z = z; if (attr(a, "b") == "1") l.b = true }
                "Fallback" -> if (!self) skip = 1; "bg" -> inBg = true; "grpSp" -> groups += Group(); "sp", "pic", "graphicFrame", "cxnSp" -> { it = Thing(); text = false }; "ph" -> if (o != null) { o.ph = attr(a, "type").ifEmpty { "body" }; o.idx = attr(a, "idx") }
                "off" -> if (o != null) { if (!text) o.o = pair(a, "x", "y") } else g?.off = pair(a, "x", "y"); "ext" -> if (attr(a, "cx").isNotEmpty()) { if (o != null) { if (!text && o.e == null) o.e = pair(a, "cx", "cy") } else g?.ext = pair(a, "cx", "cy") }; "chOff" -> g?.co = pair(a, "x", "y"); "chExt" -> g?.ce = pair(a, "cx", "cy")
                "ln" -> if (!self) line++; "srgbClr" -> colour("#" + attr(a, "val").uppercase(Locale.ROOT)); "schemeClr" -> colour(scheme[attr(a, "val")] ?: ""); "blip" -> { val to = near[attr(a, "embed")]; if (to != null && o != null) o.src = to.to else if (to != null && inBg) bg = "img:" + to.to }; "txBody" -> text = true; "bodyPr" -> if (o != null && cell == null) o.v = attr(a, "anchor")
                "tbl" -> cells = ArrayList(); "tr" -> cells?.add(ArrayList()); "tc" -> if (cells != null) cell = ArrayList(); "p" -> p = Words0(); "pPr" -> if (q != null) { q.d = int(attr(a, "lvl")); when (attr(a, "algn")) { "ctr" -> q.al = "c"; "r" -> q.al = "r" } }
                "buNone" -> if (q != null) q.bu = false else l?.bu = false; "buChar", "buAutoNum" -> if (q != null) q.bu = true else l?.bu = true; "r", "fld" -> { run = true; runInk = null; inPr = false }; "rPr" -> if (run) { inPr = true; if (q != null) { val z = num(attr(a, "sz")) / 100; if (z != 0.0 && q.z == 0.0) q.z = z; if (attr(a, "b") == "1") q.b = true } }
                "t" -> inT = !self; "br" -> q?.t?.append('\n'); else -> lst?.let { x -> LEVEL.matchEntire(n)?.let { m -> lv = m.groupValues[1].toInt() - 1; x[lv] = Level().apply { val al = attr(a, "algn"); if (al.isNotEmpty()) this.al = if (al == "ctr") "c" else if (al == "r") "r" else "" } } }
            } } }, { n -> if (skip > 0) { if (n == "Fallback") skip-- } else { val o = it; val q = p; when (n) {
                "titleStyle", "bodyStyle", "otherStyle", "lstStyle" -> lst = null; "defRPr" -> def = false; "bg" -> inBg = false; "ln" -> line--; "t" -> inT = false; "rPr" -> if (run) { inPr = false; if (q != null && q.ink.isEmpty()) q.ink = runInk ?: "" }; "r", "fld" -> run = false; "txBody" -> text = false
                "p" -> if (q != null) { val c = cell; if (c != null) c += q.t.toString() else o?.ps?.add(q); p = null }; "tc" -> { val c = cell; if (c != null) { cells?.lastOrNull()?.add(c.joinToString("\n").strip()); cell = null } }; "tbl" -> { o?.cells = cells; cells = null }; "grpSp" -> groups.removeLastOrNull()
                "sp", "pic", "graphicFrame", "cxnSp" -> if (o != null) {
                    val all = if (o.ph.isNotEmpty()) under?.items?.filter { u -> u.ph.isNotEmpty() } ?: emptyList() else emptyList(); val same = all.find { u -> o.idx.isNotEmpty() && u.idx == o.idx } ?: all.find { u -> u.ph == o.ph } ?: all.find { u -> u.ph in BIG_ONES && o.ph in BIG_ONES } ?: if (o.ph == "subTitle") all.find { u -> u.ph == "body" } else null
                    if (same != null) { if (o.o == null) o.o = same.o; if (o.e == null) o.e = same.e; if (o.v.isEmpty()) o.v = same.v; if (o.fill == null) o.fill = same.fill }
                    if (o.ph.isNotEmpty()) { val base = under?.styles?.get(if (o.ph in BIG_ONES) "titleStyle" else "bodyStyle"); val own = o.lst; o.lst = Array(9) { k -> Level().over(base?.get(k)).over(same?.lst?.get(k)).over(own?.get(k)) } }
                    for (g in groups.asReversed()) { val x = o.o ?: break; val e = o.e ?: break; val ce = g.ce ?: continue; val ext = g.ext ?: continue; val off = g.off ?: continue; val co = g.co ?: continue; if (ce[0] == 0.0 || ce[1] == 0.0) continue; val sx = ext[0] / ce[0]; val sy = ext[1] / ce[1]; o.o = doubleArrayOf(off[0] + (x[0] - co[0]) * sx, off[1] + (x[1] - co[1]) * sy); o.e = doubleArrayOf(e[0] * sx, e[1] * sy) }
                    items += o; it = null }
            } } }, { t -> if (inT) p?.t?.append(t) }); Layer(bg, items, styles)
        }
        val slides = ArrayList<Slide>()
        for (file in order) {
            if (!box.has(file)) continue; val lay = box.links(file).values.find { it.type == "slideLayout" }?.to; var under: Layer? = null; if (lay != null) { val m = box.links(lay).values.find { it.type == "slideMaster" }?.to; under = read(lay, m?.let { read(it, null) }) }; val s = read(file, under); val out = ArrayList<Piece>(); var title = ""
            for (x in (under?.items ?: emptyList()).filter { it.src.isNotEmpty() && it.ph.isEmpty() } + s.items) {
                val o = x.o ?: continue; val e = x.e ?: continue; if (x.ph in SMALL_ONES) continue; val place = Piece(at(o[0] / wide), at(o[1] / high), at(e[0] / wide), at(e[1] / high)); val fill = x.fill ?: ""
                if (x.src.isNotEmpty()) out += place.copy(src = x.src) else if (x.cells != null) out += place.copy(cells = x.cells) else {
                    val ps = x.ps.filterIndexed { k, p -> p.t.any { !it.white } || k > 0 && k < x.ps.lastIndex }.map { p -> val l = x.lst?.getOrNull(p.d) ?: Level(); val ink = p.ink.ifEmpty { l.ink ?: "" }; Para(p.t.toString().replace('\u000B', '\n'), at((if (p.z != 0.0) p.z else if (l.z != 0.0) l.z else 18.0) * 12700 / high), p.b || l.b, p.d, p.al ?: l.al ?: "", if (ink != scheme["dk1"]) ink else "", p.bu ?: l.bu ?: false) }
                    if (x.ph.contains("title", true) && title.isEmpty() && !x.ph.startsWith("sub")) title = ps.joinToString(" ") { it.t }.replace(WHITE, " ").strip(); if (ps.isEmpty() && fill.isEmpty()) continue; out += place.copy(ps = ps, fill = fill, v = when (x.v) { "b" -> "b"; "ctr" -> "c"; else -> "" }) } }
            slides += Slide(title.ifEmpty { out.find { !it.ps.isNullOrEmpty() }?.ps?.get(0)?.t?.strip()?.take(90) ?: "" }, s.bg.ifEmpty { scheme["lt1"] ?: "#FFFFFF" }, out)
        }
        val f = facts(box); return Opened.Slides(slides, at(wide / high), scheme["dk1"] ?: "#000000", f.title, f.by)
    }
    private val MEASURE = Regex("^(-?[0-9.]+)(cm|mm|in|pt)?")
    private fun cm(v: String): Double { val m = MEASURE.find(v)?.groupValues ?: return 0.0; return num(m[1]) * when (m[2]) { "mm" -> .1; "in" -> 2.54; "pt" -> .03528; else -> 1.0 } }
    private fun odp(box: Zip): Opened {
        class Frame(val place: Piece, val role: String) { val ps = ArrayList<Pair<StringBuilder, Para>>(); var src = "" }; class Page { var title = ""; val items = ArrayList<Piece>() }
        val pages = ArrayList<Page>(); var s: Page? = null; var it: Frame? = null; var wide = 28.0; var high = 21.0; var on = false; var lists = 0; var note = 0; walk(box.text("styles.xml"), { n, a, _ -> if (n == "page-layout-properties" && attr(a, "page-width").isNotEmpty()) { wide = cm(attr(a, "page-width")); high = cm(attr(a, "page-height")) } })
        walk(box.text("content.xml"), { n, a, _ -> val f = it; if (n == "page") s = Page().also { p -> pages += p } else if (n == "notes") note++ else if (s != null && note == 0) when (n) {
            "frame", "custom-shape" -> it = Frame(Piece(at(cm(attr(a, "x")) / wide), at(cm(attr(a, "y")) / high), at(cm(attr(a, "width")) / wide), at(cm(attr(a, "height")) / high)), attr(a, "class")); "image" -> if (f != null && f.ps.isEmpty()) { val h = attr(a, "href"); if (box.has(h)) f.src = h }; "list" -> lists++
            "p" -> if (f != null) { on = true; f.ps += StringBuilder() to Para("", at((if (f.role == "title") 40 else if (f.role == "subtitle") 26 else 22) * .03528 / high), d = max(0, lists - 1), al = if (f.role == "title") "c" else "", bu = lists > 0) }; "line-break" -> if (on) f?.ps?.lastOrNull()?.first?.append('\n'); "s" -> if (on) f?.ps?.lastOrNull()?.first?.append(' ') }
        }, { n -> val f = it; val p = s; if (n == "notes") note-- else if (note == 0) when (n) {
            "p" -> on = false; "list" -> lists--; "frame", "custom-shape" -> if (f != null) { val k = f.ps.filter { x -> x.first.any { c -> !c.white } }.map { x -> x.second.copy(t = x.first.toString()) }; if (f.src.isNotEmpty()) p?.items?.add(f.place.copy(src = f.src)) else if (k.isNotEmpty()) p?.items?.add(f.place.copy(ps = k)); if (f.role == "title" && k.isNotEmpty()) p?.title = k.joinToString(" ") { x -> x.t }; it = null }
            "page" -> { if (p != null && p.title.isEmpty()) p.title = p.items.find { x -> x.ps != null }?.ps?.get(0)?.t?.take(90) ?: ""; s = null } }
        }, { t -> if (on && note == 0) it?.ps?.lastOrNull()?.first?.append(t) }); if (pages.isEmpty()) throw Closed("There is no slide in this file."); val f = facts(box); return Opened.Slides(pages.map { Slide(it.title, "#FFFFFF", it.items) }, at(wide / high), "#000000", f.title, f.by)
    }

    private val HOW = mapOf<String, (Zip) -> Opened>("xlsx" to ::xlsx, "xlsm" to ::xlsx, "xltx" to ::xlsx, "ods" to ::ods, "docx" to ::docx, "docm" to ::docx, "dotx" to ::docx, "odt" to ::odt, "pptx" to ::pptx, "pptm" to ::pptx, "ppsx" to ::pptx, "odp" to ::odp, "epub" to ::epub)
    /** Opens a file by its [name] and what is in it. Throws [Closed] with words for the person. Pictures: Opened.box.bytes(src). */
    fun open(bytes: ByteBuffer, name: String): Opened = guarded {
        val b = bytes.slice(); val end = Kinds.endOf(name); fun at(k: Int) = if (k < b.limit()) b.get(k).toInt() and 255 else -1
        if (end in setOf("csv", "tsv", "tab")) return@guarded fromCsv(readText(b), end)
        if (at(0) == 0x50 && at(1) == 0x4b) { val box = Zip(b); val how: (Zip) -> Opened = HOW[end] ?: if (box.has("word/document.xml")) ::docx else if (box.has("xl/workbook.xml")) ::xlsx else if (box.has("ppt/presentation.xml")) ::pptx else throw Closed("This file cannot be opened here."); return@guarded how(box).also { it.box = box } }
        if (end in setOf("xlsx", "xlsm", "docx", "pptx", "ods", "odt", "odp", "epub")) throw Closed(if (at(0) == 0xd0 && at(1) == 0xcf) "This file is protected with a password." else "This file is damaged."); Opened.Text(fromText(readText(b), end))
    }
    fun open(bytes: ByteArray, name: String): Opened = open(ByteBuffer.wrap(bytes), name)
    /** Bytes to words: UTF-8, UTF-16 with its sign, otherwise the old Western alphabet. */
    fun readText(bytes: ByteBuffer): String { val b = bytes.slice(); val one = if (b.limit() > 0) b.get(0).toInt() and 255 else 0; val two = if (b.limit() > 1) b.get(1).toInt() and 255 else 0
        val s = if (one == 0xff && two == 0xfe) Charsets.UTF_16LE.decode(b) else if (one == 0xfe && two == 0xff) Charsets.UTF_16BE.decode(b) else try { Charsets.UTF_8.newDecoder().decode(b.duplicate()) } catch (e: CharacterCodingException) { charset("windows-1252").decode(b) }
        return s.toString().removePrefix("\ufeff") }
}
