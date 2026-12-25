package com.revisitly.app.world

import kotlin.math.*

enum class Mode { FLY, LAND, REST, HELD }

/** A place on the screen where a bird may sit. */
class Spot(var x: Double, var y: Double, var px: Double, val turn: Double) { val p = DoubleArray(3); val q = doubleArrayOf(0.0, 0.0, 0.0, 1.0); var size = .5 }

/** Every bird is one saved thing. */
class Bird(val id: String, var paper: Int, rnd: Seeded) {
    var group = 0; var presence = 1.0                                         // presence: how clearly it is remembered
    val p = DoubleArray(3); val v = DoubleArray(3); val q = doubleArrayOf(0.0, 0.0, 0.0, 1.0)
    val size = .36 * (.86 + rnd.next() * .3); var scale = size; var fold = 1.0; var rest = 0.0
    var phase = rnd.next() * TAU; val beat = 9.5 + rnd.next() * 3; var amp = .5; var lean = 0.0; val mood = rnd.next() * 100
    var mode = Mode.FLY; var spot: Spot? = null; var wait = 0.0; var near = 0.0; var nearTo = 0.0; var flap = 0.0; var tip = 0.0
    var hidden = false; var cardW = 0f; var cardH = 0f; internal var next = -1
}

/** How the birds move: neighbours keep apart and look where the others look, slow air turns them, and some come down to sit. The same rules as web/world/flock.js. */
class Flock(private val rnd: Seeded) {
    var birds: List<Bird> = emptyList(); var time = 0.0; var centres: List<DoubleArray> = listOf(doubleArrayOf(0.0, 9.0, -30.0)); var spread = 5.0; val pace = 5.0; private val floor = 1.5
    private var scareP: DoubleArray? = null; private var scareR = 0.0; private var scareLeft = 0.0
    private val heads = IntArray(1024); private val q = DoubleArray(4)
    fun scare(p: DoubleArray, r: Double) { scareP = p; scareR = r; scareLeft = .8 }
    private fun cell(x: Int, y: Int, z: Int) = (x * 73856093 xor y * 19349663 xor z * 83492791) and 1023

    fun step(dt: Double) {
        time += dt; heads.fill(-1)
        for (i in birds.indices) { val b = birds[i]; if (b.mode == Mode.FLY) { val c = cell(floor(b.p[0] / CELL).toInt(), floor(b.p[1] / CELL).toInt(), floor(b.p[2] / CELL).toInt()); b.next = heads[c]; heads[c] = i } }
        for (b in birds) { if (b.mode == Mode.HELD) continue; b.near += (b.nearTo - b.near) * (1 - exp(-dt * 2.2)); if (b.mode == Mode.FLY) fly(b, dt) else land(b, dt) }
        if (scareP != null) { scareLeft -= dt; if (scareLeft <= 0) scareP = null }
    }

    private fun fly(b: Bird, dt: Double) {
        val t = time; val c = centres[b.group % centres.size]; val k = b.group * 2.1; val s = spread; val p = b.p; val v = b.v
        val dx = c[0] + sin(t * .23 + k) * s * .9 - p[0]; val dy = c[1] + sin(t * .31 + k * 1.7) * s * .28 - p[1]; val dz = c[2] + cos(t * .19 + k) * s * .8 - p[2]
        val d = len(dx, dy, dz).let { if (it == 0.0) 1.0 else it }; val pull = smooth(s * .25, s * 1.3, d) * 3.4 + smooth(s * 2, s * 6, d) * 9
        var ax = dx / d * pull; var ay = dy / d * pull * 1.2; var az = dz / d * pull
        val cx = floor(p[0] / CELL).toInt(); val cy = floor(p[1] / CELL).toInt(); val cz = floor(p[2] / CELL).toInt(); var n = 0; var vx = 0.0; var vy = 0.0; var vz = 0.0
        for (i in -1..1) for (j in -1..1) for (m in -1..1) { var o = heads[cell(cx + i, cy + j, cz + m)]
            while (o >= 0) { val w = birds[o]; o = w.next; if (w === b || n > 14) continue; if (floor(w.p[0] / CELL).toInt() != cx + i || floor(w.p[1] / CELL).toInt() != cy + j || floor(w.p[2] / CELL).toInt() != cz + m) continue
                val x = p[0] - w.p[0]; val y = p[1] - w.p[1]; val z = p[2] - w.p[2]; val r = x * x + y * y + z * z; if (r > 9) continue; val f = if (r < 2.4) 3.6 / (r + .25) else 0.0; ax += x * f; ay += y * f; az += z * f; if (w.group == b.group) { vx += w.v[0]; vy += w.v[1]; vz += w.v[2]; n++ } } }
        if (n > 0) { ax += (vx / n - v[0]) * 1.1; ay += (vy / n - v[1]) * 1.1; az += (vz / n - v[2]) * 1.1 }
        // Slow turning air: the same everywhere for everyone, so that neighbours drift together.
        ax += (sin(p[1] * .31 + t * .37) + cos(p[2] * .23 - t * .29) * .8) * 1.5; ay += (sin(p[2] * .27 + t * .33) + cos(p[0] * .35 + t * .41)) * .55 * 1.3; az += (sin(p[0] * .29 - t * .31) + cos(p[1] * .25 + t * .23) * .8) * 1.5
        if (p[1] < floor + 2) ay += (floor + 2 - p[1]) * 5
        scareP?.let { e -> val x = p[0] - e[0]; val y = p[1] - e[1]; val z = (p[2] - e[2]) * .4; val r = len(x, y, z).let { if (it == 0.0) 1.0 else it }; if (r < scareR) { val f = (1 - r / scareR) * 46 * scareLeft; ax += x / r * f; ay += y / r * f; az += z / r * f } }
        v[0] += ax * dt; v[1] += ay * dt; v[2] += az * dt
        val sp = len(v[0], v[1], v[2]).let { if (it == 0.0) 1.0 else it }; val want = pace * (1 + .18 * sin(b.mood)); val f = mix(1.0, clamp(sp, want * .7, want * (if (scareP != null) 2.1 else 1.35)) / sp, 1 - exp(-dt * 5))
        for (i in 0..2) { v[i] *= f; p[i] += v[i] * dt }
        // Lean into the curve; beat when climbing, glide when sinking.
        b.lean += (clamp((ax * v[2] - az * v[0]) / sp * .16, -1.0, 1.0) - b.lean) * (1 - exp(-dt * 4)); qMix(b.q, qFly(v[0], v[1] * .8, v[2], -b.lean, q), 1 - exp(-dt * 8), b.q)
        wings(b, dt, clamp(.34 + v[1] * .13 + sin(t * .7 + b.mood) * .3, .07, .72)); b.rest = max(0.0, b.rest - dt * 3); b.scale += (b.size - b.scale) * (1 - exp(-dt * 1.6))
    }
    fun wings(b: Bird, dt: Double, work: Double) { b.amp += (work - b.amp) * (1 - exp(-dt * 3.5)); b.phase += dt * b.beat * (.55 + b.amp * .75); b.flap = sin(b.phase) * b.amp * 1.25 + .16; b.tip = sin(b.phase - 1.1) * b.amp * 1.1 - .05 }

    /** Coming down to a spot: fast at first, then slower, wings spread wide just before the feet touch. */
    private fun land(b: Bird, dt: Double) {
        val s = b.spot; if (s == null) { b.mode = Mode.FLY; return }; val p = b.p; val v = b.v; val t = time
        if (b.wait > 0) { b.wait -= dt; for (i in 0..2) p[i] += v[i] * dt; wings(b, dt, .5); return }
        val dx = s.p[0] - p[0]; val dy = s.p[1] - p[1]; val dz = s.p[2] - p[2]; val d = len(dx, dy, dz); b.scale += (s.size - b.scale) * (1 - exp(-dt * 2.6))
        if (b.mode == Mode.LAND) {
            val high = smooth(0.0, 6.0, d) * 1.6; val want = min(15.0, d * 2.6 + .5); val k = 1 - exp(-dt * 5.5); val l = if (d == 0.0) 1.0 else d
            v[0] += (dx / l * want - v[0]) * k; v[1] += ((dy + high) / l * want - v[1]) * k; v[2] += (dz / l * want - v[2]) * k; for (i in 0..2) p[i] += v[i] * dt
            qMix(b.q, if (d > 1.6) qFly(v[0], v[1] * .5, v[2], 0.0, q) else s.q, 1 - exp(-dt * 5), b.q); wings(b, dt, if (d < 3) .95 else .5); b.rest = max(b.rest - dt, smooth(.7, 0.0, d)); if (d < .05) { b.mode = Mode.REST; v.fill(0.0) }; return
        }
        // Sitting: it follows its spot (the page may move), and now and then it looks about or settles its wings.
        val k = 1 - exp(-dt * 16); p[0] += dx * k; p[1] += dy * k; p[2] += dz * k; b.rest += (1 - b.rest) * (1 - exp(-dt * 6))
        val u = (t * .22 + b.mood) % 1; val look = sin(floor(t * .22 + b.mood) * 12.9) * .5; val hop = if (u < .07) sin(u / .07 * PI) else 0.0
        qMix(b.q, qMul(qAxis(0.0, 1.0, 0.0, look * smooth(0.0, .1, u)), s.q), 1 - exp(-dt * 7), b.q); b.flap = 0.0; b.rest = min(b.rest, 1 - hop * .3); p[1] += hop * .05 * s.size
    }
    private companion object { const val CELL = 3.2 }
}
