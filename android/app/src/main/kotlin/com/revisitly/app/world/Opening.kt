package com.revisitly.app.world

import kotlin.math.*

/**
 * The first minute. By night, sheets of paper fall and sink behind the nearest ridge; at dawn they rise again, fold in the air and fly to their ridges.
 * The same movement as web/app/start.js. When the last one is on its way, nothing moves them any more.
 */
class Opening(private val world: World, private val papers: List<Pair<String, Int>>) {
    private class Part(val b: Bird, val k: Int) { val d = 16.6 + (k * 37 % 50) / 12.0; val x = ((k * 5 % 9) / 8.0 - .5) * 1.5; val r = (k * 53 % 100) / 100.0; val from = DoubleArray(3); var away = false }
    private var parts = emptyList<Part>(); private var t = 0.0; private var dawn = false
    private val p = DoubleArray(3); private val face = DoubleArray(4); private val a = DoubleArray(4); private val b = DoubleArray(4); private val c = DoubleArray(4); private val laid = Bird("", 0, Seeded(1))

    fun night() = synchronized(world) { world.setBirds(papers.mapIndexed { k, (id, paper) -> BirdOf(id, paper, 1.0, k % 5) }); parts = papers.mapIndexedNotNull { k, (id, _) -> world.flock.birds.find { it.id == id }?.let { b -> b.mode = Mode.HELD; b.fold = 0.0; b.hidden = true; Part(b, k) } }; t = 0.0; dawn = false; world.actor = ::move }
    fun dawn() = synchronized(world) { dawn = true; t = 0.0; world.wake() }
    fun end() { world.actor = null }

    /** A place at [d] in front of the eye, [side] and [up] away from the middle. */
    private fun spot(d: Double, side: Double, up: Double) { world.at(world.w / 2, world.h / 2, d, p); for (n in 0..2) p[n] += world.right[n] * side + world.up[n] * up }
    private fun move(dt: Double) {
        t += dt; val half = tan(world.fov / 2); val wide = half * min(world.aspect, 1.1); world.lay(laid, Card(0.0, 0.0, 100.0, 100.0)); set(face, laid.q); var busy = false
        for (o in parts) { val bird = o.b; if (o.away) continue; busy = true; val d = o.d; val k = o.k
            if (!dawn) {
                val s = t - k * .5; val fall = s / 3.7; bird.hidden = s < 0 || fall > 1.1; if (bird.hidden) continue
                val q = s * 1.7 + o.r * 9; val sway = sin(q); spot(d, o.x * wide * d * .82 + sway * 1.3, mix(1.25, -.42, fall) * half * d + abs(cos(q)) * .5); set(bird.p, p)
                qAxis(world.right[0], world.right[1], world.right[2], -.35 + cos(q) * .42, a); qMul(a, face, b); qAxis(world.back[0], world.back[1], world.back[2], sway * .34 + (o.r - .5) * .5, a); qMul(a, b, c); set(bird.q, c); bird.scale = .62 * (d / 8); bird.fold = 0.0; bird.shade = 0.0
            } else {
                val s = t - k * .20; val rise = easeInOut(clamp(s / 2.1)); val fold = smooth(.15, .95, s / 1.6); val go = clamp((s - 1.7) / 1.8); val to = world.flock.centre(bird); bird.hidden = s < 0; if (bird.hidden) continue
                spot(d, o.x * wide * d * mix(.6, .84, rise), mix(-.42, .42 + (o.r - .5) * .62, rise) * half * d); set(o.from, p); val e = go * go * (3 - 2 * go); for (n in 0..2) bird.p[n] = mix(p[n], to[n], e); bird.fold = min(1.0, fold)
                if (go > 0) qFly(to[0] - o.from[0] + world.up[0] * 4 * (1 - go), to[1] - o.from[1] + world.up[1] * 4 * (1 - go), to[2] - o.from[2] + world.up[2] * 4 * (1 - go), sin(s * 2 + k) * .3, a) else qFly(world.right[0] * (if (o.x > 0) -1 else 1), .6, -.6, sin(s * 2 + k) * .3, a)
                qMix(face, a, smooth(.2, .85, s / 1.6), b); set(bird.q, b); bird.scale = mix(.62 * (d / 8), bird.size, smooth(.3, 1.0, go)); if (fold > .9) world.flock.wings(bird, dt, .8) else { bird.flap = .16; bird.tip = 0.0 }
                if (go >= 1) { o.away = true; bird.mode = Mode.FLY; bird.fold = 1.0; bird.scale = bird.size; set(bird.v, 0.0, 1.0, -2.0) }
            }
        }
        if (busy) world.wake(1.0) else if (dawn) world.actor = null
    }
}
