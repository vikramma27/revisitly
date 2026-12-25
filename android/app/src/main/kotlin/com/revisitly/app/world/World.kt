package com.revisitly.app.world

import kotlinx.coroutines.CompletableDeferred
import kotlin.math.*

/** Where the camera stands on each page. [horizon]: how far down the picture the horizon lies (0 top, 1 bottom). */
class Place(val eye: DoubleArray, val yaw: Double, val horizon: Double, val centre: DoubleArray, val spread: Double, val shift: Double = 0.0)
private fun at(x: Double, y: Double, z: Double) = doubleArrayOf(x, y, z)
val PLACES = mapOf(
    "dawn" to Place(at(0.0, 3.2, 6.0), 0.0, .62, at(0.0, 10.5, -26.0), 1.0), "today" to Place(at(0.0, 3.4, 0.0), 0.0, .37, at(0.0, 9.2, -30.0), .95),
    "library" to Place(at(5.0, 6.4, -3.0), -.14, .25, at(9.0, 11.0, -34.0), 1.15, .22), "topic" to Place(at(-6.0, 8.6, -9.0), .16, .31, at(-10.6, 12.0, -36.0), .7, .2),
    "item" to Place(at(-7.5, 9.0, -11.0), .2, .2, at(-14.0, 13.5, -40.0), .9), "search" to Place(at(1.0, 9.5, -6.0), .02, .44, at(1.0, 13.0, -34.0), 1.1, .16),
    "you" to Place(at(-3.0, 4.6, 3.0), .1, .28, at(-7.0, 10.5, -30.0), 1.0, .22), "visit" to Place(at(0.0, 5.4, -4.0), .04, .8, at(0.0, 15.0, -36.0), 1.1),
)
/** A page on the screen, in pixels. */
data class Card(val x: Float, val y: Float, val w: Float, val h: Float)
/** Which saved thing a bird is, its paper, and how clearly it is remembered. */
data class BirdOf(val id: String, val paper: Int, val presence: Double)
data class Seat(val id: String, val x: Float, val y: Float, val size: Float)

private const val FAR = 400.0
private const val REACH = 9.0 // how far from the eye birds sit and pages unfold

/**
 * The world behind Revisitly: one landscape, one camera that never cuts, one bird for each saved thing. No drawing here ([Painter] draws).
 * The screen speaks from its own thread, the picture is made on another one: both hold this object while they work with it.
 */
class World(val sky: SkyFile, private val density: Float) {
    private class Hero(val folding: Boolean, val card: Card, val bird: Bird, val away: Double, val time: Double, val done: CompletableDeferred<Unit>) { var t = 0.0; val p = bird.p.copyOf(); val q = bird.q.copyOf(); val s = bird.scale; val rest = bird.rest }

    var still = false; var offset = 0.0; var sheetInk = doubleArrayOf(.988, .988, .98); var broken = false
    private val rnd = Seeded(7); internal val flock = Flock(Seeded(8)); internal var time = 0.0
    internal var w = 1; internal var h = 1; private var place = PLACES.getValue("today")
    private val cx = Follow(place.eye[0], 2.3); private val cy = Follow(place.eye[1], 2.3); private val cz = Follow(place.eye[2], 2.3); private val yaw = Follow(place.yaw, 2.3); private val horizon = Follow(place.horizon, 2.6)
    private val tiltX = Follow(0.0, 4.0); private val tiltY = Follow(0.0, 4.0); private val slide = Follow(0.0, 9.0); private val hour = Follow(12.0, 1.6); private val all = listOf(cx, cy, cz, yaw, horizon, tiltX, tiltY, slide, hour)
    internal var light = sky.at(12.0); private var lightFor = -1.0; private var heroes = listOf<Hero>(); private var awake = 3.0; private var settled = false; var dirty = true
    internal val eye = DoubleArray(3); internal val right = DoubleArray(3); internal val up = DoubleArray(3); internal val back = DoubleArray(3); internal val sun = DoubleArray(3); internal val view = FloatArray(16); internal val unview = FloatArray(16)

    private val aspect get() = w.toDouble() / h
    private val slope get() = tan((if (aspect < 1) .86 else .66) / 2)

    // ---- what the app tells the world
    @Synchronized fun size(w: Int, h: Int) { if (w == this.w && h == this.h || w < 1 || h < 1) return; this.w = w; this.h = h; gather(); look(); dirty = true }
    @Synchronized fun setHour(x: Double, now: Boolean = false) { if (now || still) hour.jump(x) else { val d = x - hour.x; hour.to = hour.x + d - (d / 24).roundToInt() * 24 }; dirty = true }
    @Synchronized fun go(name: String, speed: Double = 2.3, now: Boolean = false) {
        val p = PLACES[name] ?: return; place = p; listOf(cx to p.eye[0], cy to p.eye[1], cz to p.eye[2], yaw to p.yaw, horizon to p.horizon).forEach { (f, v) -> f.speed = speed; if (now || still) f.jump(v) else f.to = v }; gather(); dirty = true
    }
    /** The flock keeps to the open sky: between the top of the picture and the horizon of this place. */
    private fun gather() {
        val p = place; val far = p.eye[2] - p.centre[2]; val half = slope * aspect * far; val open = p.horizon * 2 * slope * far
        flock.spread = clamp(half * .62, 3.2, max(3.6, open * .85)) * p.spread; flock.centres = listOf(at(p.centre[0] + (offset + if (aspect < 1) p.shift else 0.0) * half * 2, p.eye[1] + open * .46, p.centre[2]))
    }
    /** One bird for each. New ones join from far away, missing ones leave. */
    @Synchronized fun setBirds(list: List<BirdOf>) {
        val old = flock.birds.associateBy { it.id }; val c = flock.centres[0]; val s = flock.spread
        val next = list.take(MOST).mapTo(ArrayList()) { n -> (old[n.id] ?: Bird(n.id, n.paper, rnd).also { b -> b.p[0] = c[0] + (rnd.next() - .5) * s * 3; b.p[1] = c[1] + (rnd.next() - .3) * s; b.p[2] = c[2] + (rnd.next() - .5) * s * 3; b.v[0] = (rnd.next() - .5) * 6; b.v[2] = (rnd.next() - .5) * 6 }).also { it.paper = n.paper; it.presence = n.presence } }
        for (o in heroes) if (o.bird !in next) next += o.bird; flock.birds = next; dirty = true
    }
    /** Birds that have come back sit down at these places of the screen. All others fly. */
    @Synchronized fun perch(list: List<Seat>) {
        for (b in flock.birds) { if (b.mode == Mode.HELD) continue; val i = list.indexOfFirst { it.id == b.id }; val s = b.spot
            if (i >= 0) { val n = list[i]; if (s == null) { b.mode = Mode.LAND; b.wait = if (still) 0.0 else i * .28; b.spot = Spot(n.x.toDouble(), n.y.toDouble(), n.size.toDouble(), (if (i % 2 == 1) 1 else -1) * (1.05 + i * .37 % .5)); dirty = true } else if (s.x != n.x.toDouble() || s.y != n.y.toDouble()) { s.x = n.x.toDouble(); s.y = n.y.toDouble(); s.px = n.size.toDouble(); dirty = true } }
            else if (s != null) { b.spot = null; b.mode = Mode.FLY; b.v[0] = (rnd.next() - .5) * 5; b.v[1] = 5.5; b.v[2] = -5.0; dirty = true } }
    }
    /** Search: the ones that match come close, the others drift back. null: nothing is searched. */
    @Synchronized fun focus(ids: Set<String>?) { for (b in flock.birds) b.nearTo = if (ids == null) 0.0 else if (b.id in ids) 1.0 else -1.0; dirty = true }
    @Synchronized fun startle(x: Float, y: Float) = flock.scare(point(x.toDouble(), y.toDouble(), 27.0), 7.0)
    @Synchronized fun tilt(x: Double, y: Double) { tiltX.to = clamp(x, -1.0, 1.0); tiltY.to = clamp(y, -1.0, 1.0) }
    @Synchronized fun scroll(px: Float) { slide.to = px.toDouble(); dirty = true }
    /** Which bird is under the finger. */
    @Synchronized fun pick(x: Float, y: Float): String? { var best: String? = null; var d = 34f * density; for (b in flock.birds) { val s = project(b.p) ?: continue; val r = hypot(s[0] - x, s[1] - y) - if (b.spot != null) 14 * density else 0f; if (r < d) { d = r; best = b.id } }; return best }

    // ---- the page that becomes a bird, and the bird that becomes a page
    /** Folds the page at [card] into the bird and lets it go. Returns when the bird is free. */
    suspend fun fold(card: Card, id: String, away: Double = 1.0, time: Double = 1.25) = act(true, card, id, away, time)
    /** The bird comes and unfolds into a page exactly at [card]. Returns when the page lies flat. */
    suspend fun unfold(id: String, card: Card, time: Double = 1.05) = act(false, card, id, 1.0, time)
    private suspend fun act(folding: Boolean, card: Card, id: String, away: Double, time: Double) {
        val done = synchronized(this) {
            val b = flock.birds.find { it.id == id }; if (b == null || broken) return
            if (still) { if (folding) { b.mode = Mode.FLY; b.spot = null; b.fold = 1.0; b.hidden = false }; dirty = true; return }
            heroes.filter { it.bird === b }.forEach { finish(it) }; b.mode = Mode.HELD; b.spot = null; CompletableDeferred<Unit>().also { heroes = heroes + Hero(folding, card, b, away, time, it); awake = this.time + 2.5 }
        }
        done.await()
    }
    private fun finish(o: Hero) { if (o.folding) { o.bird.fold = 1.0; o.bird.mode = Mode.FLY } else o.bird.fold = 0.0; heroes = heroes - o; o.done.complete(Unit) }
    /** The real page lies there now: the paper one behind it is not drawn. */
    @Synchronized fun hide(id: String, on: Boolean, card: Card? = null) { flock.birds.find { it.id == id }?.let { b -> b.hidden = on; if (card != null) { b.cardW = card.w / 2; b.cardH = card.h / 2 } } }
    /** Nobody needs the flat page any more: its bird is simply back in the air. */
    @Synchronized fun release(id: String) { val b = flock.birds.find { it.id == id } ?: return; if (b.mode != Mode.HELD || heroes.any { it.bird === b }) return; b.fold = 1.0; b.scale = b.size; b.mode = Mode.FLY; b.hidden = false; val c = flock.centres[0]; b.p[0] = c[0]; b.p[1] = c[1] + 2; b.p[2] = c[2] - 6 }
    /** The picture is gone (the app was left): nobody may wait for a bird that no longer moves. */
    @Synchronized fun finishAll() { heroes.forEach { finish(it) } }

    private class Pose(val p: DoubleArray, val q: DoubleArray, val s: Double)
    private fun poseOf(c: Card): Pose {
        val k = sqrt(.5); val s = c.w / h * slope * REACH / k
        return Pose(point(c.x + c.w / 2.0, c.y + c.h / 2.0, REACH), qBasis(DoubleArray(3) { (right[it] - up[it]) * k }, DoubleArray(3) { -back[it] }, DoubleArray(3) { (right[it] + up[it]) * k }), s)
    }
    private fun heroStep(o: Hero, dt: Double) {
        val b = o.bird; val c = poseOf(o.card); o.t += dt / o.time; b.cardW = o.card.w / 2; b.cardH = o.card.h / 2; b.hidden = false
        if (o.folding) {
            val t = o.t; val u = clamp((t - .16) / .84); val go = easeIn(u); val lift = sin(clamp(t / .8) * PI) * .5; val end = flock.centres[0]
            val to = at(mix(c.p[0], end[0], .42 * o.away), mix(c.p[1], end[1], .62), mix(c.p[2], end[2], .5 * o.away)); for (i in 0..2) b.p[i] = mix(c.p[i], to[i], go) + up[i] * lift + right[i] * sin(u * 3.1) * .7 * (1 - go)
            val dx = to[0] - c.p[0]; val dy = to[1] - c.p[1] + .6; val dz = to[2] - c.p[2]; val l = len(dx, dy, dz); val f = at(dx / l, dy / l, dz / l)
            val away = qBasis(right, at(f[1] * right[2] - f[2] * right[1], f[2] * right[0] - f[0] * right[2], f[0] * right[1] - f[1] * right[0]), f); qMix(c.q, qMul(away, qAxis(0.0, 0.0, 1.0, sin(u * 5) * .35)), smooth(.12, .74, t), b.q)
            b.fold = easeInOut(clamp(t / .66)); b.scale = mix(c.s, mix(1.25, b.size, go), smooth(.1, .75, t)); b.rest = 0.0; flock.wings(b, dt, .62); val wings = smooth(.55, .8, t); b.flap *= wings; b.tip *= wings; for (i in 0..2) b.v[i] = f[i] * 9; if (t >= 1) finish(o)
        } else {
            val t = clamp(o.t); val g = easeInOut(clamp(t / .72)); val arc = sin(g * PI); for (i in 0..2) b.p[i] = mix(o.p[i], c.p[i], g) + up[i] * arc * .9 + back[i] * arc * .6
            qMix(o.q, c.q, smooth(.18, .86, t), b.q); b.scale = mix(o.s, c.s, easeInOut(clamp((t - .08) / .84))); b.fold = 1 - easeInOut(clamp((t - .3) / .7)); b.rest = o.rest * (1 - smooth(0.0, .2, t))
            flock.wings(b, dt, .9); val wings = 1 - smooth(.3, .6, t); b.flap *= wings; b.tip *= wings; if (t >= 1) finish(o)
        }
    }

    // ---- the camera
    private fun look() {
        val tan = slope; val sl = slide.x / h; val calm = still; eye[0] = cx.x + (if (calm) 0.0 else sin(time * .11) * .12) + tiltX.x * .55; eye[1] = cy.x + sl * 5 + (if (calm) 0.0 else sin(time * .17) * .06) - tiltY.x * .25; eye[2] = cz.x
        val yw = yaw.x + tiltX.x * .025; val pitch = -atan((1 - 2 * (horizon.x - sl * .55)) * tan); val c = cos(yw); val s = sin(yw); val cp = cos(pitch); val sp = sin(pitch); val fx = -s * cp; val fz = -c * cp
        right[0] = c; right[1] = 0.0; right[2] = -s; up[0] = right[1] * fz - right[2] * sp; up[1] = right[2] * fx - right[0] * fz; up[2] = right[0] * sp - right[1] * fx; back[0] = -fx; back[1] = -sp; back[2] = -fz
        val a = 1 / (tan * aspect); val y = 1 / tan; val n = .5; val cc = -(FAR + n) / (FAR - n); val d = -2 * FAR * n / (FAR - n); fun dot(v: DoubleArray) = -(v[0] * eye[0] + v[1] * eye[1] + v[2] * eye[2]); val tz = dot(back)
        for (i in 0..2) { view[i * 4] = (a * right[i]).toFloat(); view[i * 4 + 1] = (y * up[i]).toFloat(); view[i * 4 + 2] = (cc * back[i]).toFloat(); view[i * 4 + 3] = (-back[i]).toFloat() }
        view[12] = (a * dot(right)).toFloat(); view[13] = (y * dot(up)).toFloat(); view[14] = (cc * tz + d).toFloat(); view[15] = (-tz).toFloat()
        unview.fill(0f); for (i in 0..2) { unview[i] = (right[i] / a).toFloat(); unview[4 + i] = (up[i] / y).toFloat(); unview[12 + i] = (-back[i] + eye[i] / FAR).toFloat() }; unview[15] = (1 / FAR).toFloat()
        val az = light.sun[0] * (if (aspect < 1) .62 else 1.5); val el = light.sun[1]; sun[0] = sin(az) * cos(el); sun[1] = sin(el); sun[2] = -cos(az) * cos(el)
    }
    private fun point(x: Double, y: Double, d: Double): DoubleArray { val nx = (x / w * 2 - 1) * slope * aspect * d; val ny = (1 - y / h * 2) * slope * d; return DoubleArray(3) { eye[it] + right[it] * nx + up[it] * ny - back[it] * d } }
    private fun project(p: DoubleArray): FloatArray? { val m = view; val x = p[0].toFloat(); val y = p[1].toFloat(); val z = p[2].toFloat(); val d = m[3] * x + m[7] * y + m[11] * z + m[15]; if (d < .1f) return null; return floatArrayOf(((m[0] * x + m[4] * y + m[8] * z + m[12]) / d * .5f + .5f) * w, (.5f - (m[1] * x + m[5] * y + m[9] * z + m[13]) / d * .5f) * h) }

    // ---- the clock
    /** Something is on its way: sixty pictures a second. Otherwise thirty are enough. */
    val busy get() = heroes.isNotEmpty() || time < awake || !cx.resting || !horizon.resting || !slide.resting
    @Synchronized fun wake() { awake = time + 1.5 }
    /** The next moment. Returns false when nothing has changed and nothing has to be drawn. */
    @Synchronized internal fun step(dt: Double): Boolean {
        if (still) { if (!dirty) return false; settle(); dirty = false; return true }
        time += dt; for (f in all) f.step(dt); lit(); look(); spots(); flock.step(dt); for (o in heroes) heroStep(o, dt); dirty = false; return true
    }
    private fun lit() { if (abs(lightFor - hour.x) > .002) { lightFor = hour.x; light = sky.at(hour.x) } }
    /** Without movement: everything is simply in its place. */
    private fun settle() {
        for (f in all) f.jump(f.to); tiltX.jump(0.0); tiltY.jump(0.0); lit(); look(); if (!settled) { settled = true; repeat(160) { flock.step(.05) } }; spots()
        for (b in flock.birds) { b.near = b.nearTo; val s = b.spot ?: continue; b.mode = Mode.REST; b.wait = 0.0; s.p.copyInto(b.p); s.q.copyInto(b.q); b.scale = s.size; b.rest = 1.0; b.flap = 0.0 }
    }
    private fun spots() { for (b in flock.birds) { val s = b.spot ?: continue; s.size = s.px / h * slope * 2 * REACH * .62; point(s.x, s.y - s.px * .02, REACH).copyInto(s.p); val c = cos(s.turn); val n = sin(s.turn); qBasis(DoubleArray(3) { right[it] * c + back[it] * n }, up, DoubleArray(3) { -right[it] * n + back[it] * c }, s.q) } }

    /** Writes one bird down for the drawing: 16 numbers. */
    internal fun put(d: FloatArray, n: Int, b: Bird) {
        val o = n * 16; val k = if (b.near > 0) b.near * .45 else 0.0 // the searched ones come towards the eye
        for (i in 0..2) d[o + i] = mix(b.p[i], eye[i] - back[i] * 13 + if (i == 1) 1.6 else 0.0, k).toFloat(); d[o + 3] = b.scale.toFloat(); for (i in 0..3) d[o + 4 + i] = b.q[i].toFloat()
        d[o + 8] = b.fold.toFloat(); d[o + 9] = b.flap.toFloat(); d[o + 10] = b.tip.toFloat(); d[o + 11] = b.rest.toFloat(); val c = sky.papers[b.paper and 7]; for (i in 0..2) d[o + 12 + i] = c[i].toFloat()
        d[o + 15] = clamp(if (b.spot != null || b.mode == Mode.HELD) 1.0 else mix(.42, 1.0, b.presence) + min(b.near, 0.0) * .75).toFloat()
    }
    companion object { const val MOST = 320 }
}
