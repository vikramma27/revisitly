package com.revisitly.app.ui

import android.content.Context
import android.graphics.*
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import com.revisitly.app.R
import com.revisitly.app.core.*
import com.revisitly.app.data.Known
import kotlin.math.*

/**
 * The face of every saved thing: a square of paper that shows what it is. The same picture is used in lists, on the page, and printed on the bird that is folded from it.
 * The same as web/app/cover.js.
 */
object Cover {
    val SHEET = intArrayOf(0xFFEE5434.toInt(), 0xFFF6AE22.toInt(), 0xFF86AD3E.toInt(), 0xFF17A39D.toInt(), 0xFF3F78EA.toInt(), 0xFFC9487F.toInt(), 0xFFFFA9B4.toInt(), 0xFF7F97A3.toInt())
    const val INK = 0xFF10211F.toInt(); const val PAPER = 0xFFFCFCFA.toInt(); private const val WHITE = -1
    /** What is written on each of these papers: dark, but light on cobalt and mulberry. */
    val ON = intArrayOf(INK, INK, INK, INK, PAPER, PAPER, INK, INK)
    private lateinit var app: Context; private val faces = HashMap<Int, Typeface>()
    /** The three voices, as in Paper.kt. */
    const val CUT = 1; const val OWN = 0; const val PLAIN = 2
    fun ready(c: Context) { app = c.applicationContext }
    /** A typeface in one weight. Made once. */
    fun face(weight: Int, voice: Int = OWN): Typeface = synchronized(faces) { faces.getOrPut(weight * 4 + voice) { runCatching { val f = when (voice) { CUT -> Font.Builder(app.resources, R.font.cut_black); PLAIN -> Font.Builder(app.resources, if (weight >= 600) R.font.plain_bold else if (weight >= 500) R.font.plain_medium else R.font.plain); else -> Font.Builder(app.resources, R.font.own).setFontVariationSettings("'wght' $weight, 'opsz' ${if (weight >= 560) 28 else 15}") }
        Typeface.CustomFallbackBuilder(FontFamily.Builder(f.setWeight(weight.coerceIn(1, 1000)).build()).build()).apply { if (voice == CUT) addCustomFallback(FontFamily.Builder(Font.Builder(app.resources, R.font.own).setFontVariationSettings("'wght' 800, 'opsz' 30").build()).build()) }.setSystemFallback("sans-serif").build() }.getOrDefault(Typeface.DEFAULT) } }
    fun tint(a: Int, b: Int, t: Double): Int { fun m(s: Int): Int { val x = a shr s and 255; val y = b shr s and 255; return (x + (y - x) * t).roundToInt() }; return Color.rgb(m(16), m(8), m(0)) }
    fun colour(s: String, or: Int): Int = if (s.isEmpty()) or else runCatching { Color.parseColor(s) }.getOrDefault(or)

    /** A pen with one paint for words and one for areas; it belongs to one drawing. */
    class Pen(val c: Canvas) {
        val word = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG); val area = Paint(Paint.ANTI_ALIAS_FLAG); val photo = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        fun font(weight: Int, z: Double, ink: Int, spread: Double = 0.0, voice: Int = OWN) { word.typeface = face(weight, voice); word.textSize = z.toFloat(); word.color = ink; word.letterSpacing = spread.toFloat(); word.textAlign = Paint.Align.LEFT }
        fun wide(s: String) = word.measureText(plain(s)).toDouble()
        /** A word between two signs is folded away: a flap of the topic's paper lies on it. [flap]: where. [open]: the word is shown instead, in that colour. */
        var flap: DoubleArray? = null; var open = false; var dye = INK; private fun plain(s: String) = if (Words.HIDE in s || Words.SHOW in s) s.filter { it != Words.HIDE && it != Words.SHOW } else s
        private fun part(l: String, x: Double, y: Double, z: Double, ink: Int) { val a = l.indexOf(Words.HIDE); val b = l.indexOf(Words.SHOW); if (a < 0 || b < a) return say(plain(l), x, y); val at = x + wide(l.take(a)); val it = l.substring(a + 1, b); val w = wide(it); say(l.take(a), x, y); say(l.drop(b + 1), at + w, y); val f = doubleArrayOf(at - z * .06, y - z * .84, w + z * .12, z * 1.12); flap = f; if (open) { word.color = tint(dye, INK, .3); say(it, at, y); word.color = ink } else lid(f[0], f[1], f[2], f[3]) }
        /** A small piece of paper folded down over a word, its corner cut. */
        fun lid(x: Double, y: Double, w: Double, h: Double) { val k = h * .28; val r = x + w; val b = y + h; area.setShadowLayer((h * .08).toFloat(), 0f, (h * .05).toFloat(), 0x66081818); poly(dye, x, y, r, y, r, b - k, r - k, b, x, b); area.clearShadowLayer(); poly(0x21FFFFFF, x, y, x + w * .56, y, x + w * .4, b, x, b); poly(tint(dye, WHITE, .45), r, b - k, r - k, b, r - k, b - k); box(x, y, w, max(1.0, h * .025), 0x80FFFFFF.toInt()) }
        fun say(s: String, x: Double, y: Double, most: Double = 0.0) { val t = if (most > 0 && wide(s) > most) s.take(word.breakText(s, true, most.toFloat(), null)) else s; c.drawText(t, x.toFloat(), y.toFloat(), word) }
        fun box(x: Double, y: Double, w: Double, h: Double, ink: Int) { area.color = ink; c.drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), area) }
        fun poly(ink: Int, vararg p: Double) { area.color = ink; val q = Path(); for (k in p.indices step 2) if (k == 0) q.moveTo(p[0].toFloat(), p[1].toFloat()) else q.lineTo(p[k].toFloat(), p[k + 1].toFloat()); q.close(); c.drawPath(q, area) }
        fun put(b: Bitmap, x: Double, y: Double, w: Double, h: Double) = c.drawBitmap(b, null, RectF(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat()), photo)
        /** A picture that fills its place; faces are more often above the middle. */
        fun fill(b: Bitmap, x: Double, y: Double, w: Double, h: Double, high: Double = if (b.height > b.width * 1.7) .06 else .42) { val k = max(w / b.width, h / b.height); val sw = w / k; val sh = h / k; val l = (b.width - sw) / 2; val t = (b.height - sh) * high; c.drawBitmap(b, Rect(l.roundToInt(), t.roundToInt(), (l + sw).roundToInt(), (t + sh).roundToInt()), RectF(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat()), photo) }
        inline fun within(f: () -> Unit) { val n = c.save(); try { f() } finally { c.restoreToCount(n) } }
        fun shadow(x: Double, y: Double, w: Double, h: Double, blur: Double, dx: Double, dy: Double, ink: Int, under: Int) { area.color = ink; area.setShadowLayer(blur.toFloat() / 2, dx.toFloat(), dy.toFloat(), under); c.drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), area); area.clearShadowLayer() }

        /** Breaks a text between its words into lines of at most w. Only a word that is wider than that by itself is cut. */
        fun wrap(text: String, w: Double, most: Int = 99): List<String> {
            val out = ArrayList<String>()
            for (para in text.split('\n')) { var line = ""
                for (one in para.split(SPACE)) { if (one.isEmpty()) continue; var word = one; if (line.isNotEmpty() && wide("$line $word") > w) { out += line; line = "" }
                    while (word.length > 1 && wide(word) > w && Words.HIDE !in word) { val n = max(1, word.word(w)); out += word.take(n); word = word.drop(n); if (out.size > most) return out }
                    line = if (line.isEmpty()) word else "$line $word"; if (out.size > most) return out }
                if (line.isNotEmpty()) out += line }
            return out
        }
        private fun String.word(w: Double) = word.breakText(this, true, w.toFloat(), null)
        /** The largest letters with which the text fits its place. Gives where it ends. */
        fun fit(text: String, left: Double, top: Double, w: Double, h: Double, big: Double, small: Double, weight: Int = 640, lead: Double = 1.04, ink: Int = INK): Double {
            var z = big; var lines: List<String>; val words = text.split(SPACE)
            while (true) { font(weight, z, ink, if (weight > 560) -.01 else -.002); lines = wrap(text, w); if (z <= small || lines.size * z * lead <= h && !(z > small * 1.2 && lines.withIndex().any { (k, l) -> k > 0 && l.length < 4 && " $l" !in text && "\n$l" !in text }) && words.all { wide(it) <= w }) break; z = max(small, z * .93) }
            // Rather smaller letters than a word in two pieces.
            if (words.any { wide(it) > w }) { z = max(small * .62, z * w / words.maxOf { wide(it) } * .99); font(weight, z, ink, if (weight > 560) -.01 else -.002); lines = wrap(text, w) }
            val room = max(1, floor(h / (z * lead)).toInt()); if (lines.size > room) lines = lines.take(room).mapIndexed { k, l -> if (k == room - 1) l.trimEnd(' ', ',', '.', ';', ':') + " …" else l }
            lines.forEachIndexed { k, l -> part(l, left, top + z * (.8 + k * lead), z, ink) }; return top + lines.size * z * lead
        }
    }
    private val SPACE = Regex("\\s+")

    /** Sheets lying on top of each other, the uppermost drawn by [f]. */
    private fun Pen.pile(s: Double, left: Double, top: Double, w: Double, h: Double, f: (Double, Double) -> Unit) {
        box(left + s * .045, top + s * .025, w, h, tint(PAPER, INK, .30)); box(left + s * .022, top + s * .012, w, h, tint(PAPER, INK, .16)); shadow(left, top, w, h, s * .05, 0.0, s * .02, PAPER, 0x57081818)
        within { c.clipRect(left.toFloat(), top.toFloat(), (left + w).toFloat(), (top + h).toFloat()); c.translate(left.toFloat(), top.toFloat()); f(w, h) }
    }
    private fun Pen.page(w: Double, h: Double, lines: List<String>, title: String) {
        var y = h * .07; val m = w * .09; if (title.isNotEmpty()) y = fit(title, m, y, w - 2 * m, h * .3, w * .1, w * .05) + h * .03; font(430, w * .042, tint(INK, PAPER, .22))
        for (t in lines) { for (l in wrap(t, w - 2 * m, 30)) { if (y > h) return; say(l, m, y + w * .04); y += w * .06 }; y += w * .025 }
    }
    /** One slide of a presentation. */
    fun slide(c: Canvas, s: Slide, w: Double, h: Double, base: String, pictures: Map<String, Bitmap>) {
        val p = Pen(c); val ink = colour(base, Color.BLACK); p.box(0.0, 0.0, w, h, colour(s.bg, WHITE))
        for (o in s.items) { val x = o.x * w; val y = o.y * h; val wide = o.w * w; val high = o.h * h; if (o.fill.isNotEmpty()) p.box(x, y, wide, high, colour(o.fill, WHITE))
            if (o.src.isNotEmpty()) { pictures[o.src]?.let { p.put(it, x, y, wide, high) }; continue }
            val cells = o.cells; if (cells != null) { val n = max(1, cells.maxOfOrNull { it.size } ?: 1); val rh = high / max(1, cells.size); cells.forEachIndexed { k, r -> p.box(x, y + k * rh, wide, rh, if (k == 0) 0xD110211F.toInt() else if (k % 2 == 1) 0x0D10211F else 0x1A10211F); r.forEachIndexed { q, t -> p.font(if (k > 0) 430 else 640, min(rh * .5, h * .045), if (k > 0) ink else PAPER); p.say(t, x + wide / n * q + w * .012, y + (k + .66) * rh, wide / n - w * .02) } }; continue }
            class L(val l: String, val y: Double, val z: Double, val p: Para, val dent: Double, val first: Boolean)
            var k = 1.0; var lines = ArrayList<L>(); fun lay(): Double { var d = 0.0; lines = ArrayList(); for (q in o.ps.orEmpty()) { val z = q.z * h * k; val dent = q.d * h * .05 + if (q.bu) z * .9 else 0.0; p.font(if (q.b) 700 else 430, z, ink); p.wrap(q.t, wide - dent - w * .02).forEachIndexed { n, l -> lines += L(l, d + z * .92, z, q, dent, n == 0); d += z * 1.18 }; d += z * .16 }; return d }
            var tall = lay(); if (tall > high && high > h * .05) { k = max(.45, high / tall); tall = lay(); k = max(.4, k * min(1.0, high / tall)); tall = lay() }
            val top = y + when (o.v) { "c" -> max(0.0, (high - tall) / 2); "b" -> max(0.0, high - tall); else -> 0.0 }
            for (l in lines) { p.font(if (l.p.b) 700 else 430, l.z, colour(l.p.ink, ink)); val ww = p.wide(l.l); p.say(l.l, when (l.p.al) { "c" -> x + (wide - ww) / 2; "r" -> x + wide - w * .01 - ww; else -> x + l.dent + w * .01 }, top + l.y); if (l.p.bu && l.first && l.p.al.isEmpty()) p.box(x + l.dent - l.z * .62 + w * .01, top + l.y - l.z * .4, l.z * .2, l.z * .2, colour(l.p.ink, ink)) }
        }
    }
    private val NUMBER = Regex("^[^a-zA-Z]*\\d[^a-zA-Z]*$")
    /** The first corner of a table, with the letters and numbers around it. */
    private fun Pen.grid(w: Double, h: Double, rows: List<List<String>>, dye: Int) {
        val rh = h / 9.4; val first = w * .11; val cw = w * .30; box(0.0, 0.0, w, h, PAPER); box(0.0, 0.0, w, rh, tint(PAPER, INK, .07)); box(0.0, 0.0, first, h, tint(PAPER, INK, .07)); box(first, rh, w, rh, dye)
        for (r in 0 until 9) for (q in 0 until 4) { val t = rows.getOrNull(r)?.getOrNull(q); if (t.isNullOrEmpty()) continue; font(if (r > 0) 440 else 660, rh * .43, INK, voice = PLAIN); val x = first + q * cw; within { c.clipRect(x.toFloat(), 0f, (x + cw - 3).toFloat(), h.toFloat()); say(t, if (r > 0 && NUMBER.matches(t)) x + cw * .92 - wide(t) else x + cw * .07, rh * (r + 1.66)) } }
        font(520, rh * .36, tint(INK, PAPER, .38), voice = PLAIN); for (q in 0 until 4) { val t = Unpack.colName(q); say(t, first + (q + .5) * cw - wide(t) / 2, rh * .64) }; for (r in 0 until 9) { val t = "${r + 1}"; say(t, first / 2 - wide(t) / 2, rh * (r + 1.63)) }
        val thin = max(1.0, w / 500); for (r in 1 until 10) box(0.0, r * rh, w, thin, 0x2110211F); for (q in 0 until 4) box(first + q * cw, 0.0, thin, h, 0x2110211F)
    }
    /** A recording: paper folded as deep as the sound. at: how much has been heard (0 to 1). */
    fun pleats(p: Pen, w: Double, h: Double, wave: List<Int>, dye: Int, at: Double = -1.0, night: Boolean = false) {
        val n = wave.size.takeIf { it > 0 } ?: 48; val s = w / n; val mid = h / 2
        for (k in 0 until n) { val a = max(.05, if (wave.isNotEmpty()) wave[k] / 255.0 else .18 + .62 * abs(sin(k * .55) * cos(k * .23))) * h * .48; val x = k * s; val on = at < 0 || (k + .5) / n <= at
            val light = if (on) tint(dye, WHITE, .22) else if (night) 0xFF35565E.toInt() else 0xFFD9E1DC.toInt(); val dark = if (on) tint(dye, INK, .26) else if (night) 0xFF27454C.toInt() else 0xFFC3CFC9.toInt()
            p.poly(light, x, mid - a * .62, x + s / 2, mid - a, x + s / 2, mid + a, x, mid + a * .62); p.poly(dark, x + s / 2, mid - a, x + s, mid - a * .62, x + s, mid + a * .62, x + s / 2, mid + a) }
    }
    /** How the bare paper was folded once: pleats, slanted pleats, a fan, or nested roofs. So the things of one place are siblings, not copies. */
    private fun Pen.pleated(s: Double, n: Int, dye: Int, light: Boolean) { val lit = tint(dye, WHITE, if (light) .03 else .13); val dark = tint(dye, INK, if (light) .15 else .07); fun ink(k: Int): Int { return if (k and 1 == 1) lit else dark }; within { c.clipRect(0f, 0f, s.toFloat(), s.toFloat())
        if (n < 2) { c.translate((s / 2).toFloat(), (s / 2).toFloat()); c.rotate(n * 20f); for (k in -6 until 6) box(k * s / 7, -s, s / 7 + .5, 2 * s, ink(k)) }
        else if (n == 2) for (k in 0 until 10) { val a = -k * PI / 20; val b = -(k + 1) * PI / 20; poly(ink(k), 0.0, s, cos(a) * 2 * s, s + sin(a) * 2 * s, cos(b) * 2 * s, s + sin(b) * 2 * s) }
        else for (k in 9 downTo 0) { val y = (k - 2) * s / 6; for (q in 0..1) poly(ink(k + q), s / 2, y, q * s, y + s * .3, q * s, y + s * .3 + s / 6, s / 2, y + s / 6) } } }
    private val HOLE = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    /** Holes along both edges, as in a film. through: the light of the sky falls in. */
    private fun Pen.holes(s: Double, through: Boolean, ink: Int) { if (through) area.xfermode = HOLE; for (k in 0 until 8) for (x in doubleArrayOf(s * .022, s * .918)) box(x, s * (.034 + k * .125), s * .06, s * .058, ink); area.xfermode = null }

    /** Writing seen from afar: strokes as long as the words. */
    private fun Pen.strokes(left: Double, top: Double, w: Double, h: Double, text: String, ink: Int, most: Int = 5) { val z = h / most; font(600, z * .8, ink); val l = wrap(text.ifBlank { "nothing yet" }.replace('\n', ' '), w, most).take(most); val long = l.map { wide(it) }; for (k in l.indices) box(left, top + k * z, max(z, min(w, long[k])), z * .42, ink) }

    /** Paints the cover of thing [i] into a square of [s]. [known]: what is known about it, [img]: its picture, [paper]: 0 to 7, [through]: real holes. [bare]: its title stands beside it, so the cover does not say it again. [least]: how small letters may get (part of the size). [stage]: only the paper and the letter, the title is written on it by the page itself. */
    fun paint(c: Canvas, s: Double, i: Item, known: Known?, img: Bitmap?, paper: Int, through: Boolean = false, bare: Boolean = false, least: Double = 0.0, open: Boolean = false, tall: Double = 1.0, stage: Boolean = false): DoubleArray? = with(Pen(c)) { within { val mute = bare || stage; val on = ON[paper and 7]; this.open = open; this.dye = SHEET[paper and 7]
        val L = known ?: Known.NONE; val kind = Kinds.sort(i).let { if (L.pages > 0 && it == "page") "pdf" else it }; val dye = SHEET[paper and 7]; val deep = tint(dye, INK, .16); val pale = tint(dye, WHITE, .24); val title = i.title.ifBlank { i.note.ifBlank { L.title.ifBlank { Words.site(i.url).ifBlank { i.file } } } }.trim(); val m = s * .085
        c.clipRect(0f, 0f, s.toFloat(), s.toFloat()); box(0.0, 0.0, s, s, dye); fun low(z: Double): Double { return max(z, least) * s }; val plain = img == null && kind !in SHOWN; if (plain) pleated(s, (Schedule.hash(i.id) % 4).toInt(), dye, on == PAPER); if (img == null && kind != "thought") creases(s, i)
        fun giant(t: String, z: Double) { if (bare && !stage) { font(900, s * (if (t == "“") 1.5 else .86), deep, voice = CUT); say(t, (s - wide(t)) / 2, s * (if (t == "“") 1.24 else .8)) } else { font(900, s * z, deep, voice = CUT); say(t, s * 1.04 - wide(t), s * 1.03) } }
        fun foot(t: String) { if (stage || bare && s < 300) return; font(600, s * .052, on, voice = PLAIN); say(t, m, s - m, s - 2 * m) }
        when {
            kind == "thought" -> { box(0.0, 0.0, s, s, PAPER); creases(s, i); if (bare) strokes(m * 1.3, m * 1.7, s * .72, s * .62, title, tint(dye, INK, .45)) else fit(title, m, m, s - 2 * m, if (tall > .75) s * tall * .8 - s * .04 else s * tall - m * 1.6, s * .19, low(if (tall > .75) .062 else .046)); /* so much of the sheet is seen: words and corner stay inside it */ val t = s * tall; val q = if (tall > .75) t * .2 else m; poly(dye, s, t - q, s, t, s - q, t); poly(pale, s, t - q, s - q, t, s - q * .95, t - q * .95) }
            kind == "video" -> { if (img != null) { box(0.0, 0.0, s, s, INK); within { c.clipRect((s * .1).toFloat(), 0f, (s * .9).toFloat(), s.toFloat()); fill(img, s * .1, 0.0, s * .8, s) } } else { box(0.0, 0.0, s * .1, s, deep); box(s * .9, 0.0, s * .1, s, deep); if (bare) poly(deep, s * .32, s * .2, s * .8, s * .5, s * .32, s * .8) else { poly(deep, s * .56, s * .56, s * .86, s * .74, s * .56, s * .92); fit(title, s * .15, m, s * .7, s * .52, s * .13, low(.055), ink = on) } }
                holes(s, through, if (img != null) PAPER else pale); if (L.secs > 0) { val t = Kinds.clockOf(L.secs); font(640, s * .06, PAPER, voice = PLAIN); val w = wide(t); box(s * .9 - w - s * .06, s * .9, w + s * .06, s * .1, INK); say(t, s * .87 - w, s * .97) } }
            kind == "audio" -> { val alone = bare && img == null; if (img != null) { fill(img, 0.0, 0.0, s, s); box(0.0, 0.0, s, s, 0x5910211F) } else if (!bare) fit(title, m, m, s - 2 * m, s * .34, s * .11, low(.055), ink = on); within { c.translate(0f, (s * (if (alone) .14 else .5)).toFloat()); pleats(this, s, s * (if (alone) .7 else .46), L.wave, if (img != null) PAPER else tint(dye, INK, .24)) }; if (L.secs > 0) { val t = Kinds.clockOf(L.secs); font(640, s * .055, if (img != null) PAPER else on, voice = PLAIN); say(t, s - m - wide(t), s * (if (alone) .94 else .5)) } }
            kind == "table" -> if (L.grid.isNotEmpty()) grid(s, s, L.grid, dye) else { grid(s, s, emptyList(), dye); if (!bare) fit(title, s * .15, s * .28, s * .76, s * .5, s * .12, low(.06)) }
            kind == "pdf" || kind == "words" || kind == "text" -> { val w = s * .74; val h = if (img != null) w * min(1.5, img.height.toDouble() / img.width) else w * 1.3; pile(s, s * .12, s * .1, w, h) { a, b -> if (img != null) put(img, 0.0, 0.0, a, b) else if (bare && L.lines.isEmpty()) strokes(a * .1, b * .12, a * .8, b * .5, "$title $title", tint(INK, PAPER, .55), 6) else page(a, b, L.lines.ifEmpty { listOf(". . .") }, if (bare || L.lines.firstOrNull()?.startsWith(title.take(12)) == true) "" else title) } }
            kind == "slides" -> { val w = s * .8; val h = w / (if (L.ratio > 0) L.ratio else 4 / 3.0); pile(s, s * .08, (s - h) * .42, w, h) { a, b -> if (img != null) put(img, 0.0, 0.0, a, b) else if (bare) strokes(a * .1, b * .2, a * .7, b * .6, title, tint(INK, PAPER, .55), 4) else fit(title, a * .08, b * .2, a * .84, b * .6, a * .1, low(.05)) } }
            kind == "book" -> { box(0.0, 0.0, s, s, deep); val h = s * .86; val w = if (img != null) min(s * .8, h * img.width / img.height) else h * .66; val x = (s - w) / 2; val y = s * .07; shadow(x, y, w, h, s * .06, s * .02, 0.0, dye, 0x73081818)
                if (img != null) put(img, x, y, w, h) else if (bare) { val t = (title.firstOrNull { it.isLetterOrDigit() } ?: 'B').uppercase(); font(900, w * .8, deep, voice = CUT); say(t, x + w * .54 - wide(t) / 2, y + h * .66) } else { fit(title, x + w * .16, y + h * .08, w * .74, h * .6, w * .17, low(.055), ink = on); val by = i.by.ifEmpty { L.by }; if (by.isNotEmpty()) fit(by, x + w * .16, y + h * .78, w * .74, h * .14, w * .075, w * .05, 480, ink = on) }; box(x, y, w * .07, h, 0x2910211F) }
            img != null -> fill(img, 0.0, 0.0, s, s, if (kind == "picture") .5 else .3)
            kind == "picture" -> { poly(deep, 0.0, s * .82, s * .3, s * .5, s * .52, s * .74, s * .7, s * .58, s, s * .84, s, s, 0.0, s); area.color = pale; c.drawCircle((s * .72).toFloat(), (s * .3).toFloat(), (s * .1).toFloat(), area); foot(title) }
            kind == "file" -> { fit("." + Kinds.endOf(i.file).ifEmpty { "file" }, m, s * .3, s - 2 * m, s * .4, s * .36, s * .1, ink = on); if (!bare) foot(title) }
            else -> { val who = Kinds.placeOf(i.url).ifEmpty { Words.site(i.url) }; if (kind == "post") giant("“", 1.9) else giant(Words.initial(title).ifEmpty { Words.initial(who).ifEmpty { "R" } }, 1.14); if (!mute) fit(title, m, m, s - 2 * m, s * .62, s * .135, low(.055), ink = on); foot(who) }
        }
    }; flap }
    /** Kinds that show something of their own even without a picture. */
    private val SHOWN = setOf("thought", "video", "audio", "table", "pdf", "words", "text", "slides", "book", "picture", "file")
    /** Every visit leaves a crease that stays: paper remembers. It lies in the bare paper, under the words, never across a picture. */
    private fun Pen.creases(s: Double, i: Item) { i.log.filter { it.answer > 0 }.takeLast(14).forEachIndexed { k, _ -> val h = Schedule.hash(i.id + k); val a = (h % 628) / 100.0; val d = ((h ushr 10) % 100 / 100.0 - .5) * s * .7; val co = cos(a); val si = sin(a); val x = s / 2 + co * d; val y = s / 2 + si * d
        for ((o, ink) in listOf(0.0 to 0x1A081818, s * .006 to 0x33FFFFFF)) { area.color = ink; area.strokeWidth = max(1.0, s * .006).toFloat(); c.drawLine((x + co * o - si * s * 2).toFloat(), (y + si * o + co * s * 2).toFloat(), (x + co * o + si * s * 2).toFloat(), (y + si * o - co * s * 2).toFloat(), area) } } }
    /** What stands under the cover on a page that is longer than wide. */
    fun under(c: Canvas, w: Double, top: Double, h: Double, i: Item, night: Boolean, cue: String = "") = with(Pen(c)) { box(0.0, top, w, h - top, if (night) 0xFF0F252A.toInt() else PAPER); val ink = if (night) 0xFFEDF5F2.toInt() else INK; val m = w * .064; if (cue.isNotEmpty()) { fit(cue, m, top + w * .145, w - 2 * m, h - top - w * .2, w * .049, w * .044, 430, 1.4, ink); return@with }; val y = if (i.kind == "note") top + w * .06 /* a thought already stands on its cover */ else fit(i.title.ifEmpty { i.note }, m, top + w * .06, w - 2 * m, w * .3, w * .082, w * .05, ink = ink); val t = i.ask.ifEmpty { if (i.kind == "note" || i.log.any { it.answer > 0 }) "" else i.note }; if (t.isNotEmpty() && t != i.title) fit(Unpack.bare(t), m, y + w * .03, w - 2 * m, h - y - w * .1, w * .046, w * .044, 430, 1.4, ink) }
}
