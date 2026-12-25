package com.revisitly.app.world

import kotlin.math.*

enum class Mode { FLY, LAND, REST, HELD }

/** Where a bird sits: a place on the screen ([x], [y], [px] its size there) or on a ridge. [leave]: seconds until it takes off again, below 0: it stays. */
class Perch(var x: Double = 0.0, var y: Double = 0.0, var px: Double = 0.0, var turn: Double = 0.0) { val p = DoubleArray(3); val q = doubleArrayOf(0.0, 0.0, 0.0, 1.0); var size = .5; var leave = -1.0 }

/** Every bird is one saved thing. */
class Bird(val id: String, var paper: Int, rnd: Seeded) {
    var group = 0; var presence = 1.0                                         // presence: how clearly it is remembered
    val p = DoubleArray(3); val v = DoubleArray(3); val q = doubleArrayOf(0.0, 0.0, 0.0, 1.0)
    val size = .36 * (.86 + rnd.next() * .3); var scale = size; var fold = 1.0; var rest = 0.0
    var phase = rnd.next() * TAU; val beat = 9.5 + rnd.next() * 3; var amp = .5; var lean = 0.0; val mood = rnd.next() * 100
    var mode = Mode.FLY; var spot: Perch? = null; var roost: Perch? = null; var wait = 0.0; var near = 0.0; var nearTo = 0.0; var flap = 0.0; var tip = 0.0
    var hidden = false; var shade = 0.0
    /** A long page: how much longer than its square (down, or minus: across); [flap4]: across, down, how far its lower part is folded behind, 1 when there is one. */
    var long = 0.0; val flap4 = DoubleArray(4)
    /** Counts up when it has to be printed anew: in the world, in front of the pages. */
    internal var print = 0; internal var sheet = 0; internal var next = -1; internal var cell = 0L
}

/** How the birds move: neighbours keep apart and look where the others look, slow air turns them, and some come down to sit. The same rules as web/world/flock.js. Nothing is made anew while they fly. */
class Flock(private val rnd: Seeded) {
    val birds = ArrayList<Bird>(); var time = 0.0; var centres: Array<DoubleArray> = arrayOf(doubleArrayOf(0.0, 9.0, -30.0)); var spreads = doubleArrayOf(5.0); val pace = 5.0
    /** Where words stand no bird flies: [roof] is the steepest look up from the [eye]. */
    val eye = doubleArrayOf(0.0, 3.9, 0.0); var roof = 9.0
    private val scareP = DoubleArray(3); private var scareR = 0.0; private var scareLeft = 0.0; private val heads = IntArray(1024); private val q = DoubleArray(4); private val q2 = DoubleArray(4)
    fun scare(p: DoubleArray, r: Double) { set(scareP, p); scareR = r; scareLeft = .8 }
    fun centre(b: Bird) = centres[b.group % centres.size]
    private fun cell(x: Double) = floor(x / CELL).toLong() + 512
    private fun key(x: Long, y: Long, z: Long) = x * 1048576 + y * 1024 + z
    private fun slot(k: Long) = ((k * -7046029254386353131L) ushr 54).toInt()

    fun step(dt: Double) {
        time += dt; heads.fill(-1); val n = birds.size
        for (i in n - 1 downTo 0) { val b = birds[i]; if (b.mode == Mode.FLY) { b.cell = key(cell(b.p[0]), cell(b.p[1]), cell(b.p[2])); val c = slot(b.cell); b.next = heads[c]; heads[c] = i } }
        val calm = 1 - exp(-dt * 2.2); for (i in 0 until n) { val b = birds[i]; if (b.mode == Mode.HELD) continue; b.near += (b.nearTo - b.near) * calm; if (b.mode == Mode.FLY) fly(b, dt) else land(b, dt) }
        if (scareLeft > 0) scareLeft -= dt
    }

    private fun fly(b: Bird, dt: Double) {
        val t = time; val g1 = b.group % centres.size; val c = centres[g1]; val k = b.group * 2.1 + (b.mood % 7) * .12; val s = spreads[g1]; val p = b.p; val v = b.v
        val wing = b.size * 1.7; val gz = c[2] + cos(t * .19 + k) * s * .8 // no bird flies higher than the roof, its raised wings counted
        val dx = c[0] + sin(t * .23 + k) * s * .9 - p[0]; val dy = min(c[1] + sin(t * .31 + k * 1.7) * s * .28, eye[1] + roof * (eye[2] - gz) - wing - .5) - p[1]; val dz = gz - p[2]
        val d = len(dx, dy, dz).let { if (it == 0.0) 1.0 else it }; val pull = smooth(s * .25, s * 1.3, d) * 3.4 + smooth(s * 2, s * 6, d) * 9
        var ax = dx / d * pull; var ay = dy / d * pull * 1.2; var az = dz / d * pull
        // Neighbours: keep apart, look where they look.
        val cx = cell(p[0]); val cy = cell(p[1]); val cz = cell(p[2]); var n = 0; var vx = 0.0; var vy = 0.0; var vz = 0.0
        for (i in -1..1) for (j in -1..1) for (m in -1..1) {
            val key = key(cx + i, cy + j, cz + m); var e = heads[slot(key)]
            while (e >= 0) { val o = birds[e]; e = o.next; if (o === b || o.cell != key || n > 14) continue
                val x = p[0] - o.p[0]; val y = p[1] - o.p[1]; val z = p[2] - o.p[2]; val r = x * x + y * y + z * z; if (r > 9) continue; val f = if (r < 2.4) 3.6 / (r + .25) else 0.0; ax += x * f; ay += y * f; az += z * f; if (o.group == b.group) { vx += o.v[0]; vy += o.v[1]; vz += o.v[2]; n++ } }
        }
        if (n > 0) { ax += (vx / n - v[0]) * 1.1; ay += (vy / n - v[1]) * 1.1; az += (vz / n - v[2]) * 1.1 }
        // Slow turning air, the same for everyone near.
        ax += (sin(p[1] * .31 + t * .37) + cos(p[2] * .23 - t * .29) * .8) * 1.5; ay += (sin(p[2] * .27 + t * .33) + cos(p[0] * .35 + t * .41)) * .55 * 1.3; az += (sin(p[0] * .29 - t * .31) + cos(p[1] * .25 + t * .23) * .8) * 1.5
        val top = eye[1] + roof * (eye[2] - p[2]) - wing; val low = min(c[1] - s * .3 - .5, top - 1); if (p[1] < low) ay += (low - p[1]) * 5; if (p[1] > top) ay -= (p[1] - top) * 9; val scared = scareLeft > 0
        if (scared) { val x = p[0] - scareP[0]; val y = p[1] - scareP[1]; val z = (p[2] - scareP[2]) * .4; val r = len(x, y, z).let { if (it == 0.0) 1.0 else it }; if (r < scareR) { val f = (1 - r / scareR) * 46 * scareLeft; ax += x / r * f; ay += y / r * f; az += z / r * f } }
        v[0] += ax * dt; v[1] += ay * dt; v[2] += az * dt
        val sp = len(v[0], v[1], v[2]).let { if (it == 0.0) 1.0 else it }; val want = pace * (1 + .18 * sin(b.mood)); val f = mix(1.0, clamp(sp, want * .7, want * (if (scared) 2.1 else 1.35)) / sp, 1 - exp(-dt * 5))
        for (i in 0..2) v[i] *= f; if (p[1] > top && !scared) v[1] = min(v[1], (top - p[1]) * 3); for (i in 0..2) p[i] += v[i] * dt
        // Lean into the curve; beat when climbing, glide when sinking.
        b.lean += (clamp((ax * v[2] - az * v[0]) / sp * .16, -1.0, 1.0) - b.lean) * (1 - exp(-dt * 4))
        qMix(b.q, qFly(v[0], v[1] * .8, v[2], -b.lean, q), 1 - exp(-dt * 8), b.q)
        wings(b, dt, clamp(.34 + v[1] * .13 + sin(t * .7 + b.mood) * .3, .07, .72)); b.rest = max(0.0, b.rest - dt * 3)
        b.scale += (b.size - b.scale) * (1 - exp(-dt * 1.6))
    }

    fun wings(b: Bird, dt: Double, work: Double) {
        b.amp += (work - b.amp) * (1 - exp(-dt * 3.5)); b.phase += dt * b.beat * (.55 + b.amp * .75)
        b.flap = sin(b.phase) * b.amp * 1.25 + .16; b.tip = sin(b.phase - 1.1) * b.amp * 1.1 - .05
    }

    /** Coming down to a spot: fast at first, then slower, wings spread wide just before the feet touch. */
    private fun land(b: Bird, dt: Double) {
        val s = b.spot ?: b.roost; if (s == null) { b.mode = Mode.FLY; return }; val t = time; val p = b.p; val v = b.v
        if (s.leave >= 0) { s.leave -= dt; if (s.leave <= 0) { b.roost = null; b.mode = Mode.FLY; set(v, (rnd.next() - .5) * 4, 4.5, (rnd.next() - .5) * 3); return } }
        if (b.wait > 0) { b.wait -= dt; for (i in 0..2) p[i] += v[i] * dt; wings(b, dt, .5); return }
        val dx = s.p[0] - p[0]; val dy = s.p[1] - p[1]; val dz = s.p[2] - p[2]; val d = len(dx, dy, dz); val e = if (d == 0.0) 1.0 else d
        b.scale += (s.size - b.scale) * (1 - exp(-dt * 2.6))
        if (b.mode == Mode.LAND) {
            val high = smooth(0.0, 6.0, d) * 1.6; val want = min(15.0, d * 2.6 + .5); val k = 1 - exp(-dt * 5.5)
            v[0] += (dx / e * want - v[0]) * k; v[1] += ((dy + high) / e * want - v[1]) * k; v[2] += (dz / e * want - v[2]) * k
            for (i in 0..2) p[i] += v[i] * dt
            qMix(b.q, if (d > 1.6) qFly(v[0], v[1] * .5, v[2], 0.0, q) else s.q, 1 - exp(-dt * 5), b.q); wings(b, dt, if (d < 3) .95 else .5)
            b.rest = max(b.rest - dt, smooth(.7, 0.0, d)); if (d < .05) { b.mode = Mode.REST; set(v, 0.0, 0.0, 0.0) }; return
        }
        // Sitting: it follows its spot (the page may move), and now and then it looks about or settles its wings.
        val k = 1 - exp(-dt * 16); p[0] += dx * k; p[1] += dy * k; p[2] += dz * k; b.rest += (1 - b.rest) * (1 - exp(-dt * 6))
        val u = (t * .22 + b.mood) % 1; val look = sin(floor(t * .22 + b.mood) * 12.9) * .5; val hop = if (u < .07) sin(u / .07 * PI) else 0.0
        qMix(b.q, qMul(qAxis(0.0, 1.0, 0.0, look * smooth(0.0, .1, u), q), s.q, q2), 1 - exp(-dt * 7), b.q)
        b.flap = 0.0; b.rest = min(b.rest, 1 - hop * .3); p[1] += hop * .05 * s.size
    }
    private companion object { const val CELL = 3.2 }
}
