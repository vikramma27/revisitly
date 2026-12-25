package com.revisitly.app.ui

import android.graphics.*
import com.revisitly.app.world.Seeded
import kotlin.math.*

/** The upper edge of a page is the nearest ridge: the same folded paper as the mountains behind it. [tone]: the back of a sheet, tinted by the paper of its topic. [foot]: so much room stays free for words below the number, which then stands wholly under the crest. Painted once into a picture, so that it costs nothing while it is shown. The same as web/app/rim.js. */
class Rim(val w: Double, val tall: Double, seed: Int, number: String, back: Int, night: Boolean, unit: Double, tone: Int = -1, private val foot: Double = 0.0) {
    /** The points of the crest, x and y in dp; y 0 lies at [ABOVE] of the picture. */
    val line: List<DoubleArray> = crest(w, seed, 40.0); var wide = 0.0; private set; val picture: Bitmap
    fun at(x: Double): Double { var k = 1; while (k < line.size - 1 && line[k][0] < x) k++; val a = line[k - 1]; val b = line[k]; return a[1] + (b[1] - a[1]) * ((x - a[0]) / (b[0] - a[0]).let { if (it == 0.0) 1.0 else it }).coerceIn(0.0, 1.0) }
    init {
        val k = min(unit, 2.0); val paper = leaf(night, tone); picture = Bitmap.createBitmap(max(1, (w * k).roundToInt()), ((tall + ABOVE) * k).roundToInt(), Bitmap.Config.ARGB_8888); val c = Canvas(picture); c.scale(k.toFloat(), k.toFloat()); c.translate(0f, ABOVE.toFloat()); val p = Cover.Pen(c); val a = p.area
        fun shape(l: List<DoubleArray>, dy: Double, ink: Int, blur: Float) { val q = Path(); q.moveTo(-9f, tall.toFloat() + 9); l.forEachIndexed { n, (x, y) -> q.lineTo((if (n == 0) -9.0 else if (n == l.lastIndex) w + 9 else x).toFloat(), (y + dy).toFloat()) }; q.lineTo(w.toFloat() + 9, tall.toFloat() + 9); q.close(); a.color = ink; a.setShadowLayer(blur, 0f, 4f, 0x6B041418); c.drawPath(q, a); a.clearShadowLayer() }
        if (back >= 0) shape(crest(w, seed + 3, 34.0), -13.0, Cover.SHEET[back and 7], 11f); shape(line, 0.0, paper, if (back >= 0) 5f else 11f)
        val deep = min(150.0, tall - 8); fun lean(x: Double) = x + (x / w - .5) * deep * .3
        for (n in 1 until line.size) { val s = line[n - 1]; val e = line[n]; val dark = n % 2 == 1; val ink = if (night) if (dark) 0x4D000000 else 0x1696CDCD else if (dark) 0x22143438 else 0x80FFFFFF.toInt()
            a.shader = LinearGradient(0f, min(s[1], e[1]).toFloat(), 0f, deep.toFloat(), ink, ink and 0xFFFFFF, Shader.TileMode.CLAMP); val q = Path(); q.moveTo(s[0].toFloat(), s[1].toFloat()); q.lineTo(e[0].toFloat(), e[1].toFloat()); q.lineTo(lean(e[0]).toFloat(), deep.toFloat()); q.lineTo(lean(s[0]).toFloat(), deep.toFloat()); q.close(); a.color = Color.BLACK; c.drawPath(q, a)
            if (n > 1) { val fold = if (night) 0x66000000 else 0x3D143438; a.shader = LinearGradient(0f, s[1].toFloat(), 0f, (deep * .9).toFloat(), fold, fold and 0xFFFFFF, Shader.TileMode.CLAMP); a.strokeWidth = .8f; c.drawLine(s[0].toFloat(), s[1].toFloat(), lean(s[0]).toFloat(), (deep * .9).toFloat(), a) } }
        a.shader = null; val top = Path(); line.forEachIndexed { n, (x, y) -> if (n == 0) top.moveTo(x.toFloat(), y.toFloat() + .5f) else top.lineTo(x.toFloat(), y.toFloat() + .5f) }; a.style = Paint.Style.STROKE; a.strokeWidth = 1.4f; a.color = if (night) 0x6BB2E2E2 else 0xF2FFFFFF.toInt(); c.drawPath(top, a); a.style = Paint.Style.FILL
        if (number.isNotEmpty()) cut(p, number, night, k)
    }
    /** A number cut out with a knife: the world behind it shows through; at night a lamp stands there. */
    private fun cut(p: Cover.Pen, number: String, night: Boolean, k: Double) {
        val c = p.c; var z = tall * 1.02; p.font(900, z, Color.BLACK, -.045, Cover.CUT); val most = w * if (number.length > 1) .62 else .5; if (p.wide(number) > most) { z *= most / p.wide(number); p.font(900, z, Color.BLACK, -.045, Cover.CUT) }
        val x = if (foot > 0) 16.0 else 20.0; val y = tall - if (foot > 0) foot else 14.0; if (foot > 0) { val big = z; repeat(2) { val q = Path(); p.word.getTextPath(number, 0, number.length, 0f, 0f, q); val b = RectF(); q.computeBounds(b, true); var top = 0.0; var d = 0.0; while (d <= b.right) { top = max(top, at(x + d)); d += 4 }; if (b.top < 0) z = min(big, z * max(14.0, y - top - 5) / -b.top); p.font(900, z, Color.BLACK, -.045, Cover.CUT) } }
        wide = x + p.wide(number); val shape = Path(); p.word.getTextPath(number, 0, number.length, x.toFloat(), y.toFloat(), shape); val one = Path().also { it.op(shape, shape, Path.Op.UNION) }
        val a = p.area; a.style = Paint.Style.STROKE; a.strokeWidth = 2.6f; a.color = if (night) 0x8CFFDCAA.toInt() else Color.WHITE; c.save(); c.translate(0f, .8f); c.drawPath(one, a); c.restore(); a.style = Paint.Style.FILL; a.color = Color.BLACK; a.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR); c.drawPath(one, a); a.xfermode = null
        c.save(); c.clipPath(one); if (night) { a.shader = LinearGradient(0f, (y - z * .75).toFloat(), 0f, y.toFloat(), 0xFFFFE3AE.toInt(), 0xFFF39A56.toInt(), Shader.TileMode.CLAMP); c.drawPath(one, a); a.shader = null }
        val around = Path(one).apply { fillType = Path.FillType.INVERSE_WINDING }; a.color = if (night) 0x8C5A1E00.toInt() else 0x9E021014.toInt(); a.maskFilter = BlurMaskFilter((8 * k).toFloat(), BlurMaskFilter.Blur.NORMAL); c.translate(2f, 9f); c.drawPath(around, a); a.maskFilter = null; c.restore()
    }
    companion object {
        const val ABOVE = 24.0
        fun leaf(night: Boolean, tone: Int): Int { val plain = if (night) 0xFF0F252A.toInt() else 0xFFFCFCFA.toInt(); return if (tone < 0) plain else Cover.tint(plain, Cover.SHEET[tone and 7], .16) }
        fun crest(w: Double, seed: Int, high: Double): List<DoubleArray> { val rnd = Seeded(seed * 977 + 13); val n = max(2, (w / 190).roundToInt()); class Top(val c: Double, val a: Double, val r: Double); val tops = List(n) { k -> Top((k + .25 + rnd.next() * .5) / n * w, .55 + rnd.next() * .45, w / n * (.62 + rnd.next() * .3)) }
            fun h(x: Double) = tops.maxOf { it.a * max(0.0, 1 - abs(x - it.c) / it.r).pow(1.25) }
            val xs = arrayListOf(0.0, w); for (t in tops) for (q in -4..4) xs += t.c + t.r * q / 4.6 + if (q != 0) (rnd.next() - .5) * t.r * .06 else 0.0
            val s = xs.filter { it in 0.0..w }.sorted(); return s.filterIndexed { k, x -> k == 0 || x - s[k - 1] > 7 || x == w }.map { doubleArrayOf(it, 4 + high * (1 - h(it))) } }
        /** What is seen above a page that is read: the paper of its topic, down to the edge of the sheet that lies on it and throws its shadow there. Below the edge it is clear. Painted once. */
        fun above(w: Double, tall: Double, seed: Int, ink: Int, night: Boolean, unit: Double): Bitmap { val k = min(unit, 2.0); val b = Bitmap.createBitmap(max(1, ceil(w * k).toInt()), max(1, ceil(tall * k).toInt()), Bitmap.Config.ARGB_8888); val c = Canvas(b); c.scale(k.toFloat(), k.toFloat()); val a = Paint(Paint.ANTI_ALIAS_FLAG); val line = crest(w, seed, tall - 9); val top = Path(); line.forEachIndexed { n, (x, y) -> if (n == 0) top.moveTo(x.toFloat(), y.toFloat()) else top.lineTo(x.toFloat(), y.toFloat()) }
            val sheet = Path(top).apply { lineTo(w.toFloat() + 9, line.last()[1].toFloat()); lineTo(w.toFloat() + 9, tall.toFloat() + 9); lineTo(-9f, tall.toFloat() + 9); lineTo(-9f, line.first()[1].toFloat()); close() }; c.drawColor(ink); a.color = ink; a.setShadowLayer(8f, 0f, 0f, 0x73041418); c.drawPath(sheet, a); a.clearShadowLayer(); a.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR); c.drawPath(sheet, a); a.xfermode = null
            a.style = Paint.Style.STROKE; a.strokeWidth = 1.6f; a.color = if (night) 0x6BB2E2E2 else 0xF2FFFFFF.toInt(); c.drawPath(top, a); return b }
        /** The same crest as a cut for something else, a picture that reaches to the edge. */
        fun cut(size: androidx.compose.ui.geometry.Size, unit: Float, seed: Int, high: Double = 34.0) = androidx.compose.ui.graphics.Path().apply { crest((size.width / unit).toDouble(), seed, high).forEachIndexed { k, (x, y) -> val px = (x * unit).toFloat(); val py = ((y - 4) * unit).toFloat(); if (k == 0) moveTo(px, py) else lineTo(px, py) }; lineTo(size.width, size.height); lineTo(0f, size.height); close() }
    }
}
