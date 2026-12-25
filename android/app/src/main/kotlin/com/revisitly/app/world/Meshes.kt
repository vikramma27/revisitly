package com.revisitly.app.world

import kotlinx.serialization.json.*
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow

/** The land is the time that lies ahead: five ridges of folded paper. [line]: where the ridge begins as seen from the eye, [rise]: how high its peaks go (both for each metre of distance). */
class Ridge(val z: Double, val line: Double, val rise: Double, val name: String)
val RIDGES = listOf(Ridge(15.0, -.085, .075, "tomorrow"), Ridge(25.0, -.052, .088, "this week"), Ridge(41.0, -.012, .094, "this month"), Ridge(66.0, .03, .102, "this season"), Ridge(104.0, .07, .118, "later"))
internal const val EYE = 3.4

class BirdFile(text: String) {
    private val o = Json.parseToJsonElement(text).jsonObject; private fun nums(e: JsonElement?) = e!!.jsonArray.map { it.jsonPrimitive.double }
    val hinge = nums(o["hinge"]).map { it.toFloat() }.toFloatArray(); val tip = nums(o["tip"]).map { it.toFloat() }.toFloatArray()
    /** Corner by corner: place on the square (2), wing, place on the bird (3), distance to the three edges. */
    val mesh: FloatArray = ArrayList<Float>().also { out ->
        val points = o.getValue("points").jsonObject
        for (side in intArrayOf(1, -1)) for (f in o.getValue("facets").jsonArray) {
            var c = f.jsonPrimitive.content.map { points.getValue(it.toString()).jsonObject }; val s = c.map { nums(it["sheet"]) }
            if (((s[1][0] - s[0][0]) * (s[2][1] - s[0][1]) - (s[2][0] - s[0][0]) * (s[1][1] - s[0][1])) * side > 0) c = listOf(c[0], c[2], c[1]) // seen from the coloured side, always the same way round
            c.forEachIndexed { i, p -> val a = nums(p["sheet"]); val b = nums(p["bird"])
                for (x in doubleArrayOf(a[0] * side, a[1], p.getValue("wing").jsonPrimitive.double, if (b[0] == 0.0) side * 1e-6 else b[0] * side, b[1], b[2], if (i == 0) 1.0 else 0.0, if (i == 1) 1.0 else 0.0, if (i == 2) 1.0 else 0.0)) out += x.toFloat() }
        }
        for ((at, x) in listOf(0f to -1f, 1f to -1f, 1f to 1f, 0f to -1f, 1f to 1f, 0f to 1f)) out += listOf(at, 0f, 9f, x, 0f, 0f, 1f, 1f, 1f) // the flap of a long page
    }.toFloatArray()
}

/** A mountain: [w] half its width, [a] where its top is, [h] how high, [n] its pleats, [r] their small irregularities. */
private class Hill(val x: Double, val z: Double, val w: Double, val a: Double, val h: Double, val n: Int, val r: DoubleArray) {
    fun height(s: Double): Double { val d = if (s < a) (a - s) / (1 + a) else (s - a) / (1 - a); return h * (1 - d).pow(1.34) }
}
private val HILLS: List<List<Hill>> = RIDGES.mapIndexed { k, r ->
    val rnd = Seeded(41 + k * 29); val out = ArrayList<Hill>(); val reach = r.z * 1.9 + 20; var x = -reach
    while (x < reach) { val w = r.z * (.105 + rnd.next() * .075); val n = 8 + floor(rnd.next() * 4).toInt() * 2; val z = -r.z + (out.size % 3 - 1) * r.z * .05 + rnd.next() * r.z * .015; val a = (rnd.next() - .5) * .44; val h = .45 + rnd.next() * .55; out += Hill(x, z, w, a, h, n, DoubleArray(n + 1) { rnd.next() }); x += w * (.82 + rnd.next() * .42) }
    out
}
/** The highest paper of ridge [k] at [x]: writes its height and how deep it stands. */
internal fun crest(k: Int, x: Double, out: DoubleArray): DoubleArray {
    val r = RIDGES[k]; var top = 0.0; var z = -r.z; val hills = HILLS[k]
    for (i in hills.indices) { val m = hills[i]; val s = (x - m.x) / m.w; if (s > -1 && s < 1) { val h = m.height(s); if (h > top) { top = h; z = m.z } } }
    out[0] = EYE + r.z * (r.line + r.rise * top); out[1] = z; return out
}
/** The folds that can be seen, from the middle of the nearest mountains outwards and into the distance: the first corner of each in [land], as [ridgeMesh] made it. */
fun pleatOrder(land: FloatArray): IntArray {
    class Fold(val far: Double, val at: Int); val out = ArrayList<Fold>(); val c = DoubleArray(2)
    for (v in 0 until land.size / 10 step 6) { val o = v * 10; val k = Math.round(land[o + 7] * (RIDGES.size - 1)); val z = RIDGES[k].z; val x = (land[o].toDouble() + land[o + 10]) / 2; val y = max(land[o + 1], land[o + 11]).toDouble(); crest(k, x, c); if (y < c[0] - z * .006 || abs(land[o + 10].toDouble() - land[o]) < z * .012) continue; out += Fold(k * .14 + abs(x / z - .06), v) }
    out.sortBy { it.far }; return IntArray(out.size) { out[it].at }
}
/** Mountains of paper folded like fans: every pleat runs from the crest down to the foot. Far ones first. Corner by corner: place (3), normal (3), shade, how far back, below the crest, across the pleat. */
fun ridgeMesh(): FloatArray {
    class Fan(val z: Double, val out: FloatArray); val all = ArrayList<Fan>()
    RIDGES.forEachIndexed { k, r -> val back = k.toDouble() / (RIDGES.size - 1)
        for (m in HILLS[k]) {
            val n = m.n; val top0 = Math.round((m.a + 1) / 2 * n).toInt(); val deep = r.z * (if (k > 0) .3 else 1.3); val low = if (k > 0) 1.55 else 2.6
            val p = Array(n + 1) { i -> val q = m.r[i]; val s = if (i == top0) m.a else if (i < top0) mix(-1.0, m.a, (i + (if (i > 0) (q - .5) * .3 else 0.0)) / top0) else mix(m.a, 1.0, (i - top0 + (if (i < n) (q - .5) * .3 else 0.0)) / (n - top0)); val zig = if (i % 2 == 1) 1 else -1
                val top = EYE + r.z * (r.line + r.rise * (m.height(s) + (if (i % 2 == 1) .012 else -.012) * (if (i > 0 && i < n && i != top0) 1 else 0))); doubleArrayOf(m.x + s * m.w, top, m.z + zig * m.w * .05, m.x + (m.a + (s - m.a) * low) * m.w, EYE + r.z * r.line - deep, m.z + zig * m.w * .17 + deep * .1) }
            val out = FloatArray(n * 60); var o = 0
            for (i in 0 until n) { val a = p[i]; val c = p[i + 1]; val ux = c[0] - a[0]; val uy = c[1] - a[1]; val uz = c[2] - a[2]; val vx = a[3] - a[0]; val vy = a[4] - a[1]; val vz = a[5] - a[2]
                var x = vy * uz - vz * uy; var y = vz * ux - vx * uz; var z = vx * uy - vy * ux; val l = len(x, y, z).let { if (it == 0.0) 1.0 else it } * (if (z < 0) -1 else 1); x /= l; y /= l; z /= l; val shade = m.r[i] - .5
                fun corner(q: DoubleArray, at: Int, down: Float, side: Float) { for (j in 0..2) out[o++] = q[at + j].toFloat(); out[o++] = x.toFloat(); out[o++] = y.toFloat(); out[o++] = z.toFloat(); out[o++] = shade.toFloat(); out[o++] = back.toFloat(); out[o++] = down; out[o++] = side }
                corner(a, 0, 0f, 0f); corner(c, 0, 0f, 1f); corner(a, 3, 1f, 0f); corner(c, 0, 0f, 1f); corner(c, 3, 1f, 1f); corner(a, 3, 1f, 0f) }
            all += Fan(m.z, out)
        }
    }
    all.sortBy { it.z }; val out = FloatArray(all.sumOf { it.out.size }); var o = 0; for (f in all) { f.out.copyInto(out, o); o += f.out.size }; return out
}
