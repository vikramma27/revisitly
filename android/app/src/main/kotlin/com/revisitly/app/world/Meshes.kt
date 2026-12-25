package com.revisitly.app.world

import kotlinx.serialization.json.*
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

/** Near to far: distance, lowest and highest crest, width of a facet, depth. */
private class Ridge(val z: Double, val low: Double, val high: Double, val step: Double, val deep: Double)
private val RIDGES = listOf(Ridge(15.0, -1.2, 1.5, 2.3, 5.0), Ridge(25.0, .4, 3.4, 3.1, 7.0), Ridge(41.0, 1.8, 6.6, 4.2, 9.0), Ridge(66.0, 4.2, 11.5, 5.6, 12.0), Ridge(104.0, 7.5, 21.0, 7.4, 17.0))

class BirdFile(text: String) {
    private val o = Json.parseToJsonElement(text).jsonObject; private fun nums(e: JsonElement?) = e!!.jsonArray.map { it.jsonPrimitive.double }
    val hinge = nums(o["hinge"]); val tip = nums(o["tip"])
    /** Corner by corner: place on the square (2), wing, place on the bird (3), distance to the three edges. */
    val mesh: FloatArray = ArrayList<Float>().also { out ->
        val points = o.getValue("points").jsonObject
        for (side in intArrayOf(1, -1)) for (f in o.getValue("facets").jsonArray) {
            var c = f.jsonPrimitive.content.map { points.getValue(it.toString()).jsonObject }; val s = c.map { nums(it["sheet"]) }
            if (((s[1][0] - s[0][0]) * (s[2][1] - s[0][1]) - (s[2][0] - s[0][0]) * (s[1][1] - s[0][1])) * side > 0) c = listOf(c[0], c[2], c[1]) // seen from the coloured side, always the same way round
            c.forEachIndexed { i, p -> val a = nums(p["sheet"]); val b = nums(p["bird"])
                for (x in doubleArrayOf(a[0] * side, a[1], p.getValue("wing").jsonPrimitive.double, if (b[0] == 0.0) side * 1e-6 else b[0] * side, b[1], b[2], if (i == 0) 1.0 else 0.0, if (i == 1) 1.0 else 0.0, if (i == 2) 1.0 else 0.0)) out += x.toFloat() }
        }
    }.toFloatArray()
}

/** Mountains of folded paper: a crest line and three rows of creases below it. Far ones first. */
fun ridgeMesh(): FloatArray {
    val tris = ArrayList<FloatArray>()
    RIDGES.forEachIndexed { k, r ->
        val rnd = Seeded(90 + k * 17); val half = r.z * 1.25 + 26; val n = ceil(half * 2 / r.step).toInt(); val back = k.toDouble() / (RIDGES.size - 1); val rows = 4
        fun crest(x: Double): Double { val a = x / r.z * 6.2 + k * 2.4; return mix(r.low, r.high, clamp(.5 + .28 * sin(a) + .2 * sin(a * 2.3 + 1.3 + k) + .1 * sin(a * 4.9 + k * 3), -.05, 1.1)) }
        val p = Array(rows) { w -> Array(n + 1) { i ->
            val x = -half + (i + (w % 2) * .5 + (rnd.next() - .5) * .62) * r.step; val top = crest(x) + (rnd.next() - .35) * (r.high - r.low) * .2 * (if (w == 0) 1 else 0); val d = w.toDouble() / (rows - 1)
            val y = top - r.deep * d * (.75 + rnd.next() * .5) - if (w == rows - 1) 30 else 0; doubleArrayOf(x, y, -r.z + d * r.step * 1.1 + (rnd.next() - .5) * r.step * .9 * (if (w > 0) 1 else 0), d) } }
        fun tri(a: DoubleArray, b: DoubleArray, c: DoubleArray) {
            val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]; val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]; var x = uy * vz - uz * vy; var y = uz * vx - ux * vz; var z = ux * vy - uy * vx
            val l = len(x, y, z).let { if (it == 0.0) 1.0 else it } * (if (z < 0) -1 else 1); x /= l; y /= l; z /= l; val s = rnd.next() - .5; val out = FloatArray(30)
            listOf(a, b, c).forEachIndexed { i, q -> doubleArrayOf(q[0], q[1], q[2], x, y, z, s, back, q[3], 0.0).forEachIndexed { j, f -> out[i * 10 + j] = f.toFloat() } }; tris += out
        }
        for (w in 0 until rows - 1) for (i in 0 until n) { val a = p[w][i]; val b = p[w][i + 1]; val c = p[w + 1][i]; val d = p[w + 1][i + 1]; if (w % 2 == 1) { tri(a, b, d); tri(a, d, c) } else { tri(a, b, c); tri(b, d, c) } }
    }
    tris.sortBy { it[2] }; return FloatArray(tris.size * 30).also { o -> tris.forEachIndexed { i, t -> t.copyInto(o, i * 30) } }
}
