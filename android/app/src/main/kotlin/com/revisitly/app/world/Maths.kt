package com.revisitly.app.world

import kotlinx.serialization.json.*
import kotlin.math.*

/** Small helpers for the world. The browser has the same ones (web/world/math.js). */
internal const val TAU = PI * 2
internal fun clamp(x: Double, a: Double = 0.0, b: Double = 1.0) = if (x < a) a else if (x > b) b else x
internal fun mix(a: Double, b: Double, t: Double) = a + (b - a) * t
internal fun smooth(a: Double, b: Double, x: Double): Double { val t = clamp((x - a) / (b - a)); return t * t * (3 - 2 * t) }
internal fun easeInOut(t: Double) = if (t < .5) 4 * t * t * t else 1 - (-2 * t + 2).pow(3) / 2
internal fun len(x: Double, y: Double, z: Double) = sqrt(x * x + y * y + z * z)
private fun some(x: Double) = if (x == 0.0) 1.0 else x

/** The same numbers for the same seed, on the phone and in the browser. */
class Seeded(seed: Int) { private var s = seed; fun next(): Double { s += 0x6D2B79F5; var t = s; t = (t xor (t ushr 15)) * (t or 1); t = t xor (t + (t xor (t ushr 7)) * (t or 61)); return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL) / 4294967296.0 } }

/** A number that follows its goal like a weight on a spring: critically damped, may be given a new goal at any time. */
class Follow(var x: Double = 0.0, var speed: Double = 3.0) {
    var to = x; private var v = 0.0
    fun step(dt: Double): Double { val w = speed; val e = exp(-w * dt); val d = x - to; val k = (v + w * d) * dt; x = to + (d + k) * e; v = (v - w * k) * e; return x }
    fun jump(y: Double) { x = y; to = y; v = 0.0 }
    val resting get() = abs(x - to) < 1e-3 && abs(v) < 1e-3
}

// ---- turning in space: quaternions as x, y, z, w. Everything writes into [out], so that nothing is made anew for every picture.
internal fun set(out: DoubleArray, x: Double, y: Double, z: Double): DoubleArray { out[0] = x; out[1] = y; out[2] = z; return out }
internal fun set(out: DoubleArray, x: Double, y: Double, z: Double, w: Double): DoubleArray { out[0] = x; out[1] = y; out[2] = z; out[3] = w; return out }
internal fun set(out: DoubleArray, from: DoubleArray): DoubleArray { for (i in out.indices) out[i] = from[i]; return out }
internal fun qMul(a: DoubleArray, b: DoubleArray, out: DoubleArray) = set(out, a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1], a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0], a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3], a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2])
internal fun qAxis(x: Double, y: Double, z: Double, a: Double, out: DoubleArray): DoubleArray { val s = sin(a / 2); return set(out, x * s, y * s, z * s, cos(a / 2)) }
/** The short way round, made whole again. Writes into [out], which may be [a]. */
fun qMix(a: DoubleArray, b: DoubleArray, t: Double, out: DoubleArray = DoubleArray(4)): DoubleArray {
    val s = if (a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3] < 0) -1 else 1
    val x = mix(a[0], b[0] * s, t); val y = mix(a[1], b[1] * s, t); val z = mix(a[2], b[2] * s, t); val w = mix(a[3], b[3] * s, t); val l = some(sqrt(x * x + y * y + z * z + w * w)); return set(out, x / l, y / l, z / l, w / l)
}
private fun basis(m0: Double, m1: Double, m2: Double, m3: Double, m4: Double, m5: Double, m6: Double, m7: Double, m8: Double, q: DoubleArray): DoubleArray {
    val t = m0 + m4 + m8
    if (t > 0) { val s = sqrt(t + 1) * 2; q[0] = (m5 - m7) / s; q[1] = (m6 - m2) / s; q[2] = (m1 - m3) / s; q[3] = s / 4 }
    else if (m0 > m4 && m0 > m8) { val s = sqrt(1 + m0 - m4 - m8) * 2; q[0] = s / 4; q[1] = (m3 + m1) / s; q[2] = (m6 + m2) / s; q[3] = (m5 - m7) / s }
    else if (m4 > m8) { val s = sqrt(1 + m4 - m0 - m8) * 2; q[0] = (m3 + m1) / s; q[1] = s / 4; q[2] = (m7 + m5) / s; q[3] = (m6 - m2) / s }
    else { val s = sqrt(1 + m8 - m0 - m4) * 2; q[0] = (m6 + m2) / s; q[1] = (m7 + m5) / s; q[2] = s / 4; q[3] = (m1 - m3) / s }
    return q
}
internal fun qBasis(x: DoubleArray, y: DoubleArray, z: DoubleArray, out: DoubleArray) = basis(x[0], x[1], x[2], y[0], y[1], y[2], z[0], z[1], z[2], out)
/** Looking along z, with its back towards u. */
internal fun facing(zx: Double, zy: Double, zz: Double, ux: Double, uy: Double, uz: Double, out: DoubleArray): DoubleArray {
    val l = some(len(zx, zy, zz)); val x = zx / l; val y = zy / l; val z = zz / l; val ax = uy * z - uz * y; val ay = uz * x - ux * z; val az = ux * y - uy * x; val k = some(len(ax, ay, az)); val rx = ax / k; val ry = ay / k; val rz = az / k
    return basis(rx, ry, rz, y * rz - z * ry, z * rx - x * rz, x * ry - y * rx, x, y, z, out)
}
/** Flying along (x, y, z), leaning by [roll] into the curve. */
fun qFly(x: Double, y: Double, z: Double, roll: Double, out: DoubleArray = DoubleArray(4)): DoubleArray {
    val l = some(len(x, y, z)); val fx = x / l; val fy = y / l; val fz = z / l
    val rl = some(sqrt(fz * fz + fx * fx)); val rx = fz / rl; val rz = -fx / rl
    val ux = fy * rz; val uy = fz * rx - fx * rz; val uz = -fy * rx; val c = cos(roll); val s = sin(roll)
    return basis(rx * c + ux * s, uy * s, rz * c + uz * s, ux * c - rx * s, uy * c, uz * c - rz * s, fx, fy, fz, out)
}

// ---- light
internal fun rgb(hex: String) = DoubleArray(3) { hex.substring(1 + it * 2, 3 + it * 2).toInt(16) / 255.0 }
private fun lin(c: Double) = c.pow(2.2)
private fun vis(c: Double) = max(c, 0.0).pow(1 / 2.2)
fun hex(c: DoubleArray) = "#" + c.joinToString("") { Math.round(clamp(it) * 255).toString(16).padStart(2, '0') }

val SKY_NAMES = listOf("zenith", "mid", "horizon", "haze", "far", "near", "light", "ambient")
class SkyKey(o: JsonObject) {
    val hour = o.getValue("hour").jsonPrimitive.double; val sun = DoubleArray(2) { o.getValue("sun").jsonArray[it].jsonPrimitive.double }; val glow = o.getValue("glow").jsonPrimitive.double; val moon = o.getValue("moon").jsonPrimitive.double
    internal val linear = Array(8) { k -> rgb(o.getValue(SKY_NAMES[k]).jsonPrimitive.content).let { c -> DoubleArray(3) { lin(c[it]) } } }
}
/** The light at one moment: eight colours, where sun or moon stands (to the side, up), whether it is the moon, how strong it glows. */
class Light { val colours = Array(8) { DoubleArray(3) }; val sun = DoubleArray(2); var moon = 0.0; var glow = 0.0; operator fun get(n: String) = colours[SKY_NAMES.indexOf(n)] }
class SkyFile(text: String) {
    private val o = Json.parseToJsonElement(text).jsonObject; val keys = o.getValue("keys").jsonArray.map { SkyKey(it.jsonObject) }
    val papers = o.getValue("papers").jsonArray.map { rgb(it.jsonObject.getValue("sheet").jsonPrimitive.content) }
    /** The light at an hour of the day (0 to 24), between the two nearest keys. */
    fun at(hour: Double, out: Light = Light()): Light {
        val h = ((hour % 24) + 24) % 24; var i = keys.lastIndex; for (j in keys.indices) if (keys[j].hour <= h) i = j
        val a = keys[i]; val b = keys[(i + 1) % keys.size]; val span = ((b.hour - a.hour + 24) % 24).let { if (it == 0.0) 24.0 else it }; val t = smooth(0.0, 1.0, ((h - a.hour + 24) % 24) / span)
        for (k in 0..7) for (n in 0..2) out.colours[k][n] = vis(mix(a.linear[k][n], b.linear[k][n], t))
        if (a.moon != b.moon) { val s = if (t < .5) a else b; val u = if (t < .5) t * 2 else (1 - t) * 2; out.sun[0] = s.sun[0]; out.sun[1] = mix(s.sun[1], -.16, u); out.moon = s.moon; out.glow = mix(s.glow, .3, u) } // one sets, the other rises
        else { out.sun[0] = mix(a.sun[0], b.sun[0], t); out.sun[1] = mix(a.sun[1], b.sun[1], t); out.moon = a.moon; out.glow = mix(a.glow, b.glow, t) }
        return out
    }
}
/** Is the page dark at this hour? The words follow the sky. */
fun isNight(hour: Double): Boolean { val h = ((hour % 24) + 24) % 24; return h < 5.6 || h >= 18.6 }
