package com.revisitly.app.world

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.*

/** Where the camera stands on each page. [horizon]: how far down the picture the horizon lies (0 top, 1 bottom). */
class Place(val eye: DoubleArray, val yaw: Double, val horizon: Double, val zoom: Double = 1.0)
private fun place(x: Double, y: Double, z: Double, yaw: Double, horizon: Double) = Place(doubleArrayOf(x, y, z), yaw, horizon)
val PLACES = mapOf("dawn" to place(0.0, 3.6, 5.0, 0.0, .66), "today" to place(0.0, 3.9, -1.0, 0.0, .24), "library" to place(4.5, 4.4, -2.0, -.10, .25), "topic" to place(-4.0, 5.0, -4.0, .10, .24), "item" to place(-6.0, 6.0, -6.0, .15, .22), "search" to place(1.0, 5.4, -3.0, .02, .27), "you" to place(-3.0, 6.6, 1.0, .06, .30), "above" to place(0.0, 9.8, 2.0, 0.0, .33), "visit" to place(1.2, 3.5, 0.0, -.03, .37), "start" to place(0.0, 3.5, 0.0, 0.0, .47))
/** Beside a wide page the sky needs room: the mountains stand lower there. */
val LOW = PLACES.mapValues { (k, p) -> Place(if (k == "library") doubleArrayOf(1.0, 4.4, -2.0) else if (k == "above") doubleArrayOf(0.0, 8.8, 6.0) else p.eye, if (k == "library") .02 else p.yaw, min(.6, p.horizon + if (k == "start") 0.0 else if (k == "above") .02 else if (k == "today") .18 else .17), p.zoom) }

/** One bird for each saved thing. [presence]: how clearly it is remembered (0 to 1); [group]: over which ridge it flies (0 tomorrow to 4 later). */
data class BirdOf(val id: String, val paper: Int, val presence: Double = 1.0, val group: Int = 0)
/** Where a bird that has come back sits: a point of the screen and how large it is there. All places are pixels of the world's own view. */
data class Seat(val id: String, val x: Double, val y: Double, val size: Double = 0.0)
/** A place on the crest of a ridge. [at]: 0 left to 1 right across the picture. */
class Crest(val ridge: Int, val at: Double)
/** Where everybody sits when they are looked at from above, and how large (px) they are on each ridge. */
class Seats(val at: Map<String, Crest>, val px: DoubleArray)
/** Something known well: it colours one fold of the mountains. [deep]: 0 to 1. */
data class Root(val paper: Int, val deep: Double)
/** The hand of somebody who folds the page: [to] how far (0 flat, 1 a bird) and pulled how many px; [go] lets it fly; [back] smooths it out again. */
class Grip(val to: (Double, Double, Double) -> Unit, val go: (How) -> Unit, val back: () -> Unit)
/** A page on the screen, in pixels of the world's own view. */
data class Card(val x: Double, val y: Double, val w: Double, val h: Double)
/** How a bird flies away: it was gone, it was hazy, it was clear, or none of these. */
enum class How { DROP, WAVER, SOAR, OFF }
class At(val x: Double, val y: Double)

/** Everything the painter needs for one picture, copied out in one go: so nobody waits while it is being drawn. */
class Shot {
    class Page { val data = FloatArray(STRIDE); val flap = FloatArray(4); var shade = 0f; var bird: Bird? = null; var long = 0.0; var front = false; var begun = true }
    val view = FloatArray(16); val unview = FloatArray(16); val eye = FloatArray(3); val sun = FloatArray(3); val back = FloatArray(3); val colours = FloatArray(24); var glow = 0f; var moon = 0f; var time = 0f; val lit = FloatArray(5)
    var count = 0; val data = FloatArray(World.MOST * STRIDE); val birds = arrayOfNulls<Bird>(World.MOST); val wants = BooleanArray(World.MOST)
    /** What is folded only halfway, or in front of the pages: each is drawn by itself. */
    var pageCount = 0; val pages = Array(24) { Page() }; var frontCount = 0; var linger = false
    companion object { const val STRIDE = 18 }
}

/**
 * The world behind Revisitly: one landscape, one camera that never cuts, one bird for each saved thing. The same as web/world/world.js.
 * Here is only what happens, not how it is drawn ([Painter]) nor when ([WorldView]). May be called from any thread.
 */
class World(private val sky: SkyFile, seed: Int = 7, places: Map<String, Place> = PLACES) {
    private val rnd = Seeded(seed); val flock = Flock(Seeded(seed + 1)); internal val papers = sky.papers.map { c -> FloatArray(3) { c[it].toFloat() } }
    @get:Synchronized var time = 0.0; private set
    var w = 1.0; private set; var h = 2.0; private set; private var unit = 1.0
    private var place = places["today"] ?: places.values.first(); private val cx = Follow(place.eye[0], 2.3); private val cy = Follow(place.eye[1], 2.3); private val cz = Follow(place.eye[2], 2.3); private val cYaw = Follow(place.yaw, 2.3); private val cHorizon = Follow(place.horizon, 2.6); private val cZoom = Follow(1.0, 2.3)
    private val tiltX = Follow(0.0, 4.0); private val tiltY = Follow(0.0, 4.0); private val slide = Follow(0.0, 9.0); private val hourNow = Follow(12.0, 1.6); private val sunk = Follow(0.0, 5.0); private val all = arrayOf(cx, cy, cz, cYaw, cHorizon, cZoom, tiltX, tiltY, slide, hourNow, sunk)
    private val light = Light(); private var lightFor = 12.0; private val sun = DoubleArray(3)
    /** The camera: where it stands and what is right, up and behind for it. */
    val eye = DoubleArray(3); val right = DoubleArray(3); val up = DoubleArray(3); val back = DoubleArray(3); private val m = DoubleArray(16); private val un = DoubleArray(16)
    private val heroes = ArrayList<Hero>(); private var awake = 3.0; private var lastTouch = 0.0; private var roosting = false; private var settled = false; private var linger = 0.0; private var lookNow = false

    // ---- set by whoever shows it
    private var here = "today"; private var clear = 0.0; private var floor = 0.0; private val lit = DoubleArray(5)
    /** The paper that lies under a page being folded: only there it throws a shadow. null: nowhere. */
    @Volatile var under: Card? = null
    /** Where the camera stands on each page; may change when the window does. */
    @get:Synchronized @set:Synchronized var places = places; set(x) { if (field === x) return; field = x; go(here, true, clear = clear, floor = floor) }
    /** Without movement: everything is simply in its place. */
    @get:Synchronized @set:Synchronized var still = false; set(x) { if (field == x) return; field = x; settled = false; if (x) finishAll(); changed() }
    /** A page lies over all of it: nothing is drawn. */
    @get:Synchronized @set:Synchronized var covered = false; set(x) { if (field == x) return; field = x; last = 0; if (!x) { stir(); changed() } }
    /** Somebody has the sun in the hand, on the dial of the hour: the one in the sky is down behind the ridges meanwhile. */
    @get:Synchronized @set:Synchronized var sunDown = false; set(x) { if (field == x) return; field = x; sunk.to = if (x) 1.0 else 0.0; wake(2.0) }
    /** The ridge that is spoken of (0 to 4), -1 none. */
    @get:Synchronized @set:Synchronized var call = -1; set(x) { if (field == x) return; field = x; wake(.6); changed() }
    /** What is known well, in the order it got there. */
    @Volatile var roots: List<Root> = emptyList(); set(x) { if (field == x) return; field = x; touch() }
    /** Where everybody comes down when nobody has touched anything for a while. null: anywhere on their ridge. */
    @get:Synchronized @set:Synchronized var order: Map<String, Crest>? = null
    private var sitting: Seats? = null; private var pointed: Bird? = null; private var pointedSize = 0.0; private var level = 0.0
    /** Moves the flocks to the side, in widths of the picture. */
    @get:Synchronized @set:Synchronized var offset = 0.0; set(x) { if (field == x) return; field = x; gather(); changed() }
    /** Seconds without a touch until the flock sits down. */
    var patience = 14.0
    /** For pictures of one moment: the clock stands, [run] moves it on. */
    @get:Synchronized @set:Synchronized var frozen = false; set(x) { field = x; changed() }
    /** Moves birds by itself, once for every step, after everything else: for a scene that needs more than flying and folding. Put them in [Mode.HELD] first. */
    @get:Synchronized @set:Synchronized var actor: ((Double) -> Unit)? = null; set(x) { field = x; wake(); changed() }
    /** Is there a layer in front of the pages? It tells when it can be drawn on ([frontUp]). */
    @Volatile var hasFront = false; @Volatile var frontUp = false
    /** How sharp the picture is: goes down when a phone is too slow. The view follows when nobody can see it: a surface that changes its size stands in a corner for a moment. */
    @Volatile var sharp = 1.0; var adaptive = true; private var slow = 0.0; private var tired = false; private var often = 0
    /** Called when there is something new to draw while nobody was drawing. Any thread. */
    var onWake: () -> Unit = {}
    /** Runs a piece of work on the screen's thread. */
    var post: (() -> Unit) -> Unit = { it() }

    // ---- when the next picture is due
    private var asked = 0L; private var last = 0L; private var napAt = 0L; private var looks = 0; private var idle = false; private var dirty = true
    @get:Synchronized var asleep = false; private set
    @get:Synchronized val busy: Boolean get() = heroes.isNotEmpty() || time < awake || !cx.resting || !cHorizon.resting || !slide.resting
    @get:Synchronized val wantsFront: Boolean get() = heroes.isNotEmpty() || time < linger

    init { gather(); sky.at(12.0, light); look() }
    private fun changed() { dirty = true; if (asleep) lookNow = true; if (idle) { idle = false; onWake() } }
    /** How many ms until the next picture is wanted: 0 now, [NEVER] only when something changes. Sixty pictures a second while something happens (thirty on a phone that cannot keep up), thirty while they only fly, none while everybody sits. */
    @Synchronized fun due(now: Long): Long {
        val d = if (covered && !wantsFront) NEVER else if (still) (if (dirty) 0 else NEVER) else if (frozen) (if (dirty || waiting()) 0 else NEVER)
            else if (asleep) { if (lookNow) { lookNow = false; napAt = now - NAP; looks = min(looks, 4) }; val n = now - napAt; if (looks > 4) NEVER else if (n > NAP + 1500) { napAt = now; if (++looks > 4) NEVER else NAP } else if (n < NAP) NAP - n else max(0, 48 - (now - asked)) } // everybody sits: a still picture. Five times somebody looks about, then nothing is drawn any more.
            else max(0, (if (busy && !tired) 10 else 30) - (now - asked))
        if (d == 0L) asked = now; idle = d > 60; return d
    }
    /** The front layer is not there yet, or nobody has seen its first picture: the word that it is on the screen may come before the drawing thread has noted it, then the next picture brings it. */
    private fun waiting(): Boolean { for (i in heroes.indices) { val h = heroes[i]; if (!h.begun || h.front && !h.told) return true }; return false }
    /** One step on, and what is to be drawn. The painter calls it once for every picture. */
    @Synchronized fun frame(s: Shot) {
        if (still) { if (dirty || !settled) settle() } else if (frozen) { for (i in heroes.indices.reversed()) { val x = heroes[i]; if (!x.begun && (x.ready || !hasFront)) { begin(x); heroStep(x, 0.0) } }; look(); spots() } else {
            val ms = if (last == 0L) 34 else asked - last; last = asked
            if (ms <= 0) { look(); spots() } else {
                if (ms < 200 && adaptive) { slow = mix(slow, if (ms > (if (tired) 45 else 26) && busy) 1.0 else 0.0, .03); if (slow > .7) { slow = .2; if (often++ > 0 && sharp > .5) sharp = max(.5, sharp - .17); tired = true } }
                step(min(ms / 1000.0, .05))
                if (!busy && time - lastTouch > (if (sitting != null) 2.0 else patience)) { if (!roosting || sitting == null && anyFree()) roost() else if (!asleep && allSit()) { asleep = true; tired = false; napAt = asked; looks = 0 } }
            }
        }
        dirty = false; fill(s)
    }
    private fun anyFree(): Boolean { val b = flock.birds; for (i in b.indices) if (b[i].mode == Mode.FLY && b[i].near <= .05 && !b[i].hidden) return true; return false }
    private fun allSit(): Boolean { val b = flock.birds; for (i in b.indices) if (!b[i].hidden && b[i].mode != Mode.REST) return false; return true }
    /** Moves everything on by so many seconds at once: for pictures and tests. */
    @Synchronized fun run(seconds: Double, dt: Double = 1 / 60.0) { var k = 0; while (k < seconds / dt) { step(dt); k++ }; changed() }

    // ---- what the app tells the world
    internal val aspect get() = w / h
    internal val fov get() = (if (aspect < 1) .86 else .66) / cZoom.x
    /** The size of the view in pixels, and how many of them make one dp. */
    @Synchronized fun size(w: Double, h: Double, unit: Double = 1.0) { if (w < 1 || h < 1 || this.w == w && this.h == h && this.unit == unit) return; this.w = w; this.h = h; this.unit = unit; if (clear > 0 || floor > 0) go(here, true, clear = clear, floor = floor) else gather(); look(); changed() }
    /** The day runs forward to that hour, not back through the night; only a small step may go back. */
    /** One whole day passes, from this hour to the same hour. */
    @Synchronized fun wholeDay() { if (still) return; hourNow.to += 24; hourNow.speed = 1.3; changed() }
    @Synchronized fun setHour(h: Double, now: Boolean = false) { if (now || still) hourNow.jump(h) else { val d = ((h - hourNow.to) % 24 + 24) % 24; hourNow.to += if (d > 20) d - 24 else d; hourNow.speed = if (hourToGo > 3) 2.6 else 1.6 }; changed() }
    /** The hour that is shown at this moment, and how much of the day still has to pass until the one that was asked for. */
    val hourShown: Double @Synchronized get() = hourNow.x
    val hourToGo: Double @Synchronized get() = abs(hourNow.to - hourNow.x)
    /** [clear]: down to there (px) words stand in the sky; the mountains begin below them and no bird flies through them. [floor]: where a bar begins (px); the nearest ridge stands free above it. */
    @Synchronized fun go(name: String, now: Boolean = false, speed: Double = 2.3, clear: Double = 0.0, floor: Double = 0.0) {
        var p = places[name] ?: place; here = name; this.clear = clear; this.floor = floor; fun to(f: Follow, v: Double) { f.speed = speed; if (now || still) f.jump(v) else f.to = v }
        val half = h / 2 / tan((if (aspect < 1) .86 else .66) / p.zoom / 2); val far = p.eye[2]; val line = p.horizon; val near = RIDGES[0]
        fun at(y: Double) = if (clear > 0) max(line, min(.66, (clear + RIDGES.maxOf { (EYE + it.z * (it.line + it.rise) - y) / (it.z + far) } * half) / h)) else line
        var y = p.eye[1]; if (floor > 0) while (y > 6.4 && at(y) * h + (y - EYE - near.z * (near.line + .6 * near.rise)) / (near.z + far) * half > floor - h * .15) y -= .1 // the eye sinks until the nearest ridge stands free above the bar
        val horizon = at(y); if (y != p.eye[1]) p = Place(doubleArrayOf(p.eye[0], y, far), p.yaw, p.horizon, p.zoom); place = p; set(flock.eye, p.eye); flock.roof = if (clear > 0) max(.12, (horizon * h - clear) / half) else 9.0
        to(cx, p.eye[0]); to(cy, p.eye[1]); to(cz, p.eye[2]); to(cYaw, p.yaw); to(cHorizon, horizon); to(cZoom, p.zoom); level = horizon; gather(); stir(); if (sitting != null) roost(); if (!now) wake(); changed()
    }
    /** On the way from here to another place: [u] from 0 (here) to 1 (there). */
    @Synchronized fun lean(name: String, u: Double) {
        val b = places[name] ?: return; if (still) return; val a = place; fun to(f: Follow, v: Double) { f.speed = 9.0; f.to = v }
        to(cx, mix(a.eye[0], b.eye[0], u)); to(cy, mix(a.eye[1], b.eye[1], u)); to(cz, mix(a.eye[2], b.eye[2], u)); to(cHorizon, mix(level, b.horizon, u)); stir(); wake(.6)
    }
    /** Every ridge has its own flock above it: the near ones are large and few, the far ones a mist of small wings. */
    private fun gather() {
        val half = tan((if (aspect < 1) .86 else .66) / 2) * aspect
        flock.centres = Array(RIDGES.size) { k -> val r = RIDGES[k]; doubleArrayOf(SIDE[k] * half * r.z + offset * half * 2 * r.z, EYE + r.z * (r.line + r.rise * ABOVE[k]), -r.z + 1.5) }; flock.spreads = DoubleArray(RIDGES.size) { max(1.5, half * RIDGES[it].z * .42) }
    }
    /** Where a ridge can be spoken of: a place on its slope, in pixels. [at]: 0 left, 1 right. */
    @Synchronized fun sign(k: Int, at: Double): At? { val r = RIDGES[k]; val tan = tan(fov / 2); val d = r.z + eye[2]; val x = eye[0] + ((at * 2 - 1) * tan * aspect) * d - sin(cYaw.x) * d; val p = DoubleArray(3); val y = crest(k, x, p)[0]; return if (project(x, y, -r.z, p)) At(p[0], p[1]) else null }
    /** New ones join from far away, missing ones leave. */
    @Synchronized fun setBirds(list: List<BirdOf>, from: Double = .5) {
        val old = HashMap<String, Bird>(); for (b in flock.birds) old[b.id] = b; flock.birds.clear()
        for (it in list.take(MOST)) {
            val b = old[it.id] ?: Bird(it.id, it.paper, rnd).also { b -> val g = it.group % flock.centres.size; val c = flock.centres[g]; val s = flock.spreads[g]; set(b.p, c[0] + (rnd.next() - .5) * s * 3 * from, c[1] + (rnd.next() - .3) * s * from, c[2] + (rnd.next() - .5) * s * 3 * from); set(b.v, (rnd.next() - .5) * 6, 0.0, (rnd.next() - .5) * 6); asleep = false }
            b.paper = it.paper; b.presence = it.presence; b.group = it.group; flock.birds += b
        }
        for (h in heroes) if (h.bird !in flock.birds) flock.birds += h.bird; changed()
    }
    /** It flies over another ridge from now on. */
    @Synchronized fun group(id: String, k: Int) { find(id)?.group = k }
    /** Birds that have come back sit down at these places of the screen. All others fly. */
    @Synchronized fun perch(list: List<Seat>) {
        val want = HashMap<String, Int>(); list.forEachIndexed { i, s -> want[s.id] = i }; var any = false
        for (b in flock.birds) {
            if (b.mode == Mode.HELD) continue; val i = want[b.id]; val old = b.spot
            if (i != null) { val s = list[i]; val px = if (s.size > 0) s.size else 62 * unit; if (old != null && old.x == s.x && old.y == s.y && old.px == px) continue; any = true
                val p = old ?: Perch().also { b.roost = null; b.mode = Mode.LAND; b.wait = if (still) 0.0 else i * .28; asleep = false }; p.x = s.x; p.y = s.y; p.px = px; p.turn = (if (i % 2 == 1) 1 else -1) * (1.05 + (i * .37 % .5)); b.spot = p
            } else if (old != null) { any = true; asleep = false; b.spot = null; b.mode = Mode.FLY; set(b.v, (rnd.next() - .5) * 5, 5.5, -5.0) }
        }
        if (any) changed()
    }
    /** Everybody sits down on the ridge of their return. null: they are free again. */
    @Synchronized fun sitDown(seats: Seats?) {
        if (seats != null) { sitting = seats; asleep = false; roost(); wake(.5); return }; if (sitting == null) return; point(null); sitting = null; roosting = true; stir()
        if (still) for (b in flock.birds) if (b.roost != null) { b.roost = null; b.mode = Mode.FLY; b.scale = b.size; b.rest = 0.0 }
    }
    /** This one is spoken of: it grows a little, and its ridge is lit. */
    @Synchronized fun point(id: String?) {
        val was = pointed; was?.roost?.let { it.size = pointedSize; if (still) was.scale = pointedSize }; val b = id?.let { find(it) }; pointed = b; b?.roost?.let { pointedSize = it.size; it.size *= 1.55; if (still) b.scale = it.size }; call = if (b == null) -1 else b.group % 5; if (asleep) { asleep = false; last = 0 }; wake(.7)
    }
    /** Where it is on the screen and how large, in px. */
    @Synchronized fun where(id: String): Seat? { val b = find(id) ?: return null; return if (project(b.p[0], b.p[1], b.p[2], scratch)) Seat(id, scratch[0], scratch[1], b.scale / scratch[2] / tan(fov / 2) * h / 2) else null }
    /** A place on the crest of ridge [k] that no nearer mountain hides, as near to [at] as there is one: writes x, y, z. */
    private fun seat(k: Int, at: Double, out: DoubleArray) {
        val t = tan((if (aspect < 1) .86 else .66) / place.zoom / 2) * aspect; val e = place.eye; val d = RIDGES[k].z + e[2]; val c = DoubleArray(2)
        for (n in ASIDE.indices) { val x = e[0] + ((at + ASIDE[n]) * 2 - 1) * t * d - sin(place.yaw) * d; crest(k, x, c); val y = c[0]; val z = c[1]; if (n == 0) set(out, x, y, z); var free = true; var j = 0; while (j < k && free) { val u = (RIDGES[j].z + e[2]) / d; crest(j, e[0] + (x - e[0]) * u, c); free = c[0] < e[1] + (y - e[1]) * u; j++ }; if (free) { set(out, x, y, z); return } }
    }
    /** Search: the ones that match come close, the others drift back. null: nothing is searched. */
    @Synchronized fun focus(ids: Collection<String>?) { stir(); val s = ids?.toHashSet(); for (b in flock.birds) b.nearTo = if (s == null) 0.0 else if (b.id in s) 1.0 else -1.0; changed() }
    @Synchronized fun startle(x: Double, y: Double, r: Double = 7.0) { stir(); flock.scare(at(x, y, 27.0), r); changed() }
    /** The phone is tilted: -1 to 1 to the side and up. */
    @Synchronized fun tilt(x: Double, y: Double) { tiltX.to = clamp(x, -1.0, 1.0); tiltY.to = clamp(y, -1.0, 1.0) }
    /** How far the page has been scrolled, in pixels. */
    @Synchronized fun scroll(px: Double) { if (slide.to == px) return; slide.to = px; stir(); changed() }
    /** Which bird is under the finger. */
    @Synchronized fun pick(x: Double, y: Double, reach: Double = 34 * unit): String? { var best: String? = null; var d = reach; for (b in flock.birds) { if (b.hidden || !project(b.p[0], b.p[1], b.p[2], scratch)) continue; val r = hypot(scratch[0] - x, scratch[1] - y) - (if (b.spot != null) 14 * unit else 0.0); if (r < d) { d = r; best = b.id } }; return best }
    /** A thing looks different now: its print is made anew. */
    @Synchronized fun forget(id: String) { find(id)?.let { b -> b.print++; if (heroes.none { it.bird === b }) b.sheet++ }; changed() } // what is being folded keeps its face
    /** Something of the painter has come: one more picture. */
    @Synchronized internal fun touch() = changed()
    private fun find(id: String): Bird? { val b = flock.birds; for (i in b.indices) if (b[i].id == id) return b[i]; return null }

    // ---- the page that becomes a bird, and the bird that becomes a page
    private class Hero(var fold: Boolean, val card: Card, val bird: Bird, var how: How, val presence: Double?, val long: Double, val onStep: (Int) -> Unit, var rate: Double, val onDone: () -> Unit) { var t = 0.0; var crease = -1; var waited = 0.0; var ready = false; var begun = false; var told = false; var front = false; var shown = false; var alone = 0; val p = DoubleArray(3); val q = DoubleArray(4); var s = 0.0; var rest = 0.0; /* in somebody's hand: how far it is folded and where it is pulled */ var hand = false; var held = 0.0; var home = false; var x = 0.0; var y = 0.0; var toX = 0.0; var toY = 0.0 }
    /**
     * Folds the page that lies at [card] into the bird [id] and lets it go. Returns when the bird is free.
     * [onStep] -1: the sheet lies exactly over the page and is seen, so the page itself can be hidden now; 0 to 5: a crease is being made; 6: the first beat of the wings. [rate]: how much faster than usual.
     */
    suspend fun fold(card: Card, id: String, how: How = How.OFF, presence: Double? = null, rate: Double = 1.0, onStep: (Int) -> Unit = {}): Unit = suspendCancellableCoroutine { go -> act(true, card, id, how, presence, onStep, rate) { if (go.isActive) go.resume(Unit) } }
    /** The bird [id] comes and unfolds into a page exactly at [card]. Returns when the page lies flat: show the real one now, the sheet lies over it for one more moment. [onStep] 0 to 4: a crease opens. */
    suspend fun unfold(id: String, card: Card, rate: Double = 1.0, onStep: (Int) -> Unit = {}): Unit = suspendCancellableCoroutine { go -> act(false, card, id, How.OFF, null, onStep, rate) { if (go.isActive) go.resume(Unit) } }
    @Synchronized internal fun act(fold: Boolean, card: Card, id: String, how: How, presence: Double?, onStep: (Int) -> Unit, rate: Double = 1.0, onDone: () -> Unit) {
        val b = find(id); heroes.firstOrNull { it.bird === b }?.let { finish(it) }
        if (b == null || still) { if (b != null && fold) { b.mode = Mode.FLY; b.spot = null; b.hidden = false; b.fold = 1.0 }; post { onStep(-1); onDone() }; changed(); return }
        b.sheet++; val a = min(card.w, card.h); val x = (card.w - a) / a * 2; val y = (card.h - a) / a * 2; heroes += Hero(fold, card, b, how, presence, if (y != 0.0) y else -x, onStep, rate, onDone); if (!hasFront) begin(heroes.last()); stir(); wake(); changed()
    }
    /** A finger folds the page at [card]. [onDone]: it has flown away, or it lies flat again. null: there is no movement now. */
    @Synchronized fun grab(card: Card, id: String, onStep: (Int) -> Unit = {}, onDone: () -> Unit = {}): Grip? {
        if (still || find(id) == null) return null; act(true, card, id, How.OFF, null, onStep, onDone = onDone); val h = heroes.last(); h.hand = true
        return Grip({ k, x, y -> synchronized(this) { h.held = clamp(k); h.toX = x; h.toY = y; wake() } }, { how -> synchronized(this) { h.how = how; h.hand = false; h.rate = 1.3; wake() } }, { synchronized(this) { h.held = 0.0; h.toX = 0.0; h.toY = 0.0; h.home = true; wake() } })
    }
    /** The front layer holds the print of this bird, or knows that there is none. */
    @Synchronized internal fun ready(b: Bird) { for (i in heroes.indices) if (heroes[i].bird === b) heroes[i].ready = true }
    /** What is in front has been drawn. */
    @Synchronized internal fun shown() { for (i in heroes.indices) if (heroes[i].begun && heroes[i].front) heroes[i].shown = true }
    /** What was drawn in front is on the screen now. */
    @Synchronized internal fun seen() { for (i in heroes.indices) { val h = heroes[i]; if (h.shown && !h.told) { h.told = true; post { h.onStep(-1) } } } }
    private fun begin(h: Hero) { val b = h.bird; set(h.p, b.p); set(h.q, b.q); h.s = b.scale; h.rest = b.rest; b.mode = Mode.HELD; b.spot = null; b.roost = null; b.hidden = false; h.begun = true; h.front = h.ready && frontUp; b.long = if (h.front) h.long else 0.0; if (!h.front && !h.told) { h.told = true; post { h.onStep(-1) } } }
    private fun finish(h: Hero) {
        if (!heroes.remove(h)) return; val b = h.bird; b.shade = 0.0; b.flap4.fill(0.0); b.long = 0.0; b.spot = null; b.roost = null
        if (h.fold) { b.fold = 1.0; b.mode = Mode.FLY; b.hidden = false; b.presence = h.presence ?: b.presence } else { b.mode = Mode.HELD; b.fold = 0.0; cardPose(h.card); b.scale = poseS; b.hidden = true; if (h.front) linger = time + .8 }
        val told = h.told; h.told = true; post { if (!told) h.onStep(-1); h.onDone() }
    }
    /** What is under way is over at once: nobody is looking any more. */
    @Synchronized fun finishAll() { while (heroes.isNotEmpty()) finish(heroes.last()) }
    /** How large a bird may be that is folded before the eyes: it never outgrows the window. */
    private fun inHand() = .35 * min(w, h * .62) / h * 2 * tan(fov / 2) * (REACH - 1.6)
    private class Marcher(val b: Bird, var t: Double, val from: DoubleArray, val size: Double, val ax: Double, val ay: Double, val zx: Double, val zy: Double, val to: DoubleArray) { var done = false; val a = DoubleArray(3); val z = DoubleArray(3); val p = DoubleArray(3); val n = DoubleArray(3); val low = DoubleArray(3); val end = DoubleArray(3) }
    /** The end of a visit: these birds rise, cross the sky side by side, and come down on the ridges of their days. [x], [y]: where they cross (px). [onLand]: the first one is there, on this ridge. */
    @Synchronized fun parade(ids: List<String>, x: Double, y: Double, onLand: (Int) -> Unit = {}) {
        val list = ids.mapNotNull { find(it) }.take(12); val seen = HashSet<Int>(); if (still || list.isEmpty()) { for (b in list) if (seen.add(b.group)) { val g = b.group; post { onLand(g) } }; return }
        val u = w * .13; val all = list.mapIndexed { k, b -> val row = (k + 1) / 2; val side = if (k % 2 == 1) 1 else -1; val dx = -row * min(74 * unit, w * .13); val dy = side * row * min(22 * unit, h * .024) + row * 3 * unit; val c = flock.centres[b.group % flock.centres.size]
            b.mode = Mode.HELD; b.hidden = false; b.fold = 1.0; b.spot = null; b.roost = null; b.rest = 0.0; Marcher(b, -row * .05, b.p.copyOf(), b.scale, x - 2 * u + dx, y + 26 * unit + dy, x + 2 * u + dx, y - 10 * unit + dy, c.copyOf()) }; var left = all.size
        fun curve(p: DoubleArray, q: DoubleArray, r: DoubleArray, s: DoubleArray, t: Double, out: DoubleArray) { for (i in 0..2) out[i] = .5 * (2 * q[i] + (r[i] - p[i]) * t + (2 * p[i] - 5 * q[i] + 4 * r[i] - s[i]) * t * t + (3 * q[i] - p[i] - 3 * r[i] + s[i]) * t * t * t) }
        fun way(o: Marcher, t: Double, out: DoubleArray) { if (t < 1) curve(o.low, o.from, o.a, o.z, t, out) else if (t < 2) curve(o.from, o.a, o.z, o.to, t - 1, out) else curve(o.a, o.z, o.to, o.end, t - 2, out) }
        actor = { dt -> for (o in all) { if (o.done) continue; o.t += dt; val t = clamp(o.t / 1.15, 0.0, 3.0); val b = o.b; at(o.ax, o.ay, 14.0, o.a); at(o.zx, o.zy, 14.0, o.z); for (i in 0..2) { o.low[i] = 2 * o.from[i] - o.a[i]; o.end[i] = 2 * o.to[i] - o.z[i] }; way(o, t, o.p); way(o, min(t + .03, 3.0), o.n)
                val s = mix(o.size, .36, smooth(0.0, 1.0, t)); set(b.p, o.p); if (t < 2.97) qMix(b.q, qFly(o.n[0] - o.p[0], o.n[1] - o.p[1], o.n[2] - o.p[2], sin(t * 2 + o.ay / unit) * .22, away), 1 - exp(-dt * 7), b.q); b.scale = mix(s, b.size, smooth(2.0, 3.0, t)); flock.wings(b, dt, if (t < .9) .85 else if (t < 2.1) .5 else .3)
                if (t >= 2.72 && seen.add(b.group)) { flash(b.group % 5); val g = b.group; post { onLand(g) } }; if (t >= 3) { o.done = true; b.mode = Mode.FLY; set(b.v, 0.0, -.5, -2.0); if (--left == 0) actor = null } }; wake(1.0) }; wake(4.0)
    }
    /** Ridge [k] lights up and slowly goes out again. */
    @Synchronized fun flash(k: Int) { lit[k] = 1.0; wake(1.6) }
    /** Somebody touched the screen: what is under way ends quickly. */
    @Synchronized fun hurry() { stir(); for (h in heroes) if (h.fold || h.t > .25) h.rate = max(h.rate, 3.4) }
    /** The bird of a page that is not shown any more goes back to its flock. */
    /** The page itself stands there now: the sheet that unfolded into it may go. It waits for that, .8 seconds at most, so that there is never a moment with neither of them. */
    @Synchronized fun pageStands() { if (linger > time + .05) linger = time + .05 }
    @Synchronized fun release(id: String) {
        linger = 0.0
        val b = find(id) ?: return; heroes.firstOrNull { it.bird === b }?.let { if (it.fold) return; finish(it) }
        if (b.mode == Mode.HELD || b.hidden) { b.fold = 1.0; b.scale = b.size; b.mode = Mode.FLY; b.hidden = false; b.shade = 0.0; b.flap4.fill(0.0); b.long = 0.0; set(b.p, flock.centre(b)); set(b.v, 0.0, 1.0, -1.0); asleep = false; changed() }
    }

    private val poseP = DoubleArray(3); private val poseQ = DoubleArray(4); private var poseS = 0.0; private var poseX = 0.0; private var poseY = 0.0; private val scratch = DoubleArray(3); private val held = DoubleArray(3); private val start = DoubleArray(3); private val nose = DoubleArray(3); private val side = DoubleArray(4); private val away = DoubleArray(4); private val a1 = DoubleArray(3); private val a2 = DoubleArray(3)
    /** The page as a sheet in the world: the square part of it, and how much longer it is than that. */
    private fun cardPose(c: Card) {
        val a = min(c.w, c.h); at(c.x + a / 2, c.y + a / 2, REACH, poseP); val s = a / h * tan(fov / 2) * REACH; val k = sqrt(.5); poseS = s / k; poseX = (c.w - a) / a * 2; poseY = (c.h - a) / a * 2
        for (i in 0..2) { a1[i] = (up[i] - right[i]) * k; a2[i] = (right[i] + up[i]) * k }; qBasis(a1, back, a2, poseQ)
    }
    /** Lays a bird down as a flat page exactly at this card: for an [actor]. */
    fun lay(b: Bird, c: Card) { cardPose(c); set(b.p, poseP); set(b.q, poseQ); b.scale = poseS; b.long = if (poseY != 0.0) poseY else -poseX; if (b.long != 0.0) set(b.flap4, poseX, poseY, 0.0, 1.0) else b.flap4.fill(0.0) }
    private fun crease(h: Hero, k: Int) { if (k == h.crease) return; h.crease = k; if (k >= 0) post { h.onStep(k) } }
    /** While it is folded it turns to show its profile. */
    private fun profile() = facing(right[0] * .86 - back[0] * .5 + up[0] * .12, right[1] * .86 - back[1] * .5 + up[1] * .12, right[2] * .86 - back[2] * .5 + up[2] * .12, up[0] * .84 + back[0] * .54, up[1] * .84 + back[1] * .54, up[2] * .84 + back[2] * .54, side)
    private fun heroStep(h: Hero, passed: Double) {
        var dt = passed; if (!h.begun) { h.waited += dt; if (hasFront && !h.ready && h.waited < .5) return; begin(h); dt = 0.0 } // the front layer needs a moment to get ready
        if (h.fold && h.front && h.alone < 2 && h.waited < .5) { if (h.told) h.alone++; h.waited += dt; dt = 0.0 } // it lies still over the page until that is really gone: else one picture shows both
        val b = h.bird; cardPose(h.card); val long = poseX + poseY > .02; b.hidden = false
        if (!h.hand) h.t += dt * h.rate else { val k = 1 - exp(-dt * (if (h.home) 13 else 24)); h.t += (h.held * ((if (long) .24 else .06) + .66) - h.t) * k; h.x += (h.toX - h.x) * k; h.y += (h.toY - h.y) * k; if (h.home && h.t < .012) { h.fold = false; finish(h); return } }
        if (h.fold) { // seconds: 0 the page lifts, .13 its lower part turns behind, .18-.72 six creases, stillness, .84 one deep wing beat, then away
            val t = h.t; val t0 = if (long) .24 else .06; val f = clamp((t - t0) / .58); val beat = t0 + .70; val fly = beat + .06; val u = clamp((t - fly) / when (h.how) { How.DROP -> 1.0; How.WAVER -> 1.25; How.SOAR -> 1.05; How.OFF -> 1.1 }); val go = if (u < .5) 2 * u * u * .9 + u * .1 else 1 - (2 - 2 * u) * (2 - 2 * u) / 2
            crease(h, if (t < .02) -1 else if (t < t0) 0 else if (f < .3) 1 else if (f < .5) 2 else if (f < .72) 3 else if (f < 1) 4 else if (t < beat) 5 else 6)
            val end = flock.centre(b); at(h.card.x + h.card.w / 2, min(h.card.y + h.card.h * .42, this.h * .62), REACH - 1.6, held); val lift = easeInOut(clamp(t / (fly * .9))); val px = 2 * tan(fov / 2) * (REACH - 1.6) / this.h; for (i in 0..2) start[i] = mix(poseP[i], held[i], lift) + (right[i] * h.x - up[i] * h.y) * px * lift
            val wave = if (h.how == How.WAVER) sin(u * 13) * .8 * sin(u * PI) else 0.0; val high = when (h.how) { How.DROP -> -1.3 * sin(clamp(u / .55) * PI); How.SOAR -> 1.7 * sin(u * PI); else -> sin(u * PI) }
            for (i in 0..2) { b.p[i] = mix(start[i], end[i], go) + up[i] * (high * min(1.0, 1.4 - go * .8)) + right[i] * (wave * 1.6 + sin(u * 3.1) * .9 * (1 - go)); nose[i] = end[i] - start[i] + up[i] * (if (h.how == How.DROP) -3 else 2) * cos(u * 2.6) }
            val l = len(nose[0], nose[1], nose[2]).let { if (it == 0.0) 1.0 else it }; for (i in 0..2) nose[i] /= l
            // First its profile, then it looks where it flies.
            qMix(poseQ, profile(), smooth(.16, .92, f), b.q); qMix(b.q, qFly(nose[0], nose[1], nose[2], sin(u * 5 + 1) * .4 + wave * .5, away), smooth(0.0, .3, u), b.q)
            b.fold = f * .999 + (if (f >= 1) .001 else 0.0); b.scale = mix(mix(poseS, min(poseS * .62, inHand()), smooth(.2, 1.0, f)), b.size, easeInOut(clamp(u / .8))); b.rest = 0.0
            if (long) set(b.flap4, poseX, poseY, turned(clamp(t / .25)), 1.0) else b.flap4.fill(0.0); b.shade = if (t < fly + .5) smooth(0.0, .12, t) * (1 - smooth(.1, .5, u)) else 0.0
            val first = clamp((t - beat) / .2); if (t < beat) { b.flap = .16; b.tip = -.05 } else if (first < 1) { b.flap = .16 - sin(first * TAU); b.tip = sin(first * TAU - .9) * .5; b.phase = 0.0; b.amp = .8 } else flock.wings(b, dt, if (h.how == How.DROP) .95 else .72)
            for (i in 0..2) b.v[i] = nose[i] * 6; if (u >= 1) finish(h)
        } else {
            val t = clamp(h.t / 1.02); val g = easeInOut(clamp(t / .58)); val f = 1 - clamp((t - .30) / .50); crease(h, if (f >= 1) -1 else if (f > .74) 0 else if (f > .5) 1 else if (f > .3) 2 else if (f > 0) 3 else 4)
            val arc = sin(g * PI); for (i in 0..2) b.p[i] = mix(h.p[i], poseP[i], g) + up[i] * arc * .7 + back[i] * arc * .5
            qMix(h.q, profile(), smooth(.05, .4, t), b.q); qMix(b.q, poseQ, smooth(.36, .9, t), b.q)
            b.scale = mix(h.s, poseS, easeInOut(clamp((t - .06) / .8))); b.fold = min(f, .9999); b.rest = h.rest * (1 - smooth(0.0, .2, t)); b.shade = smooth(.1, .4, t) * (1 - smooth(.9, 1.0, t))
            if (long) set(b.flap4, poseX, poseY, 1 - turned(clamp((t - .80) / .20)), 1.0) else b.flap4.fill(0.0); flock.wings(b, dt, .9); val k = 1 - smooth(.2, .4, t); b.flap = mix(.16, b.flap, k); b.tip = mix(-.05, b.tip, k)
            if (t >= 1) finish(h)
        }
    }
    private fun turned(t: Double) = t * t * (3 - 2 * t)

    // ---- the camera
    private fun look() {
        val tan = tan(fov / 2); val sl = slide.x / h; set(eye, cx.x + (if (still) 0.0 else sin(time * .11) * .12) + tiltX.x * .55, cy.x + sl * 5 + (if (still) 0.0 else sin(time * .17) * .06) - tiltY.x * .25, cz.x)
        val hor = cHorizon.x - sl * .55; val yaw = cYaw.x + tiltX.x * .025; val pitch = -atan((1 - 2 * hor) * tan); val cosY = cos(yaw); val sinY = sin(yaw); val cosP = cos(pitch); val sinP = sin(pitch)
        val f0 = -sinY * cosP; val f1 = sinP; val f2 = -cosY * cosP; val r = right; val u = up; val b = back; set(r, cosY, 0.0, -sinY); set(u, r[1] * f2 - r[2] * f1, r[2] * f0 - r[0] * f2, r[0] * f1 - r[1] * f0); set(b, -f0, -f1, -f2)
        val a = 1 / (tan * aspect); val y = 1 / tan; val n = .5; val c = -(FAR + n) / (FAR - n); val d = -2 * FAR * n / (FAR - n)
        for (i in 0..2) { m[i * 4] = a * r[i]; m[i * 4 + 1] = y * u[i]; m[i * 4 + 2] = c * b[i]; m[i * 4 + 3] = -b[i] }
        val t2 = -(b[0] * eye[0] + b[1] * eye[1] + b[2] * eye[2]); m[12] = -a * (r[0] * eye[0] + r[1] * eye[1] + r[2] * eye[2]); m[13] = -y * (u[0] * eye[0] + u[1] * eye[1] + u[2] * eye[2]); m[14] = c * t2 + d; m[15] = -t2
        // Back from the picture into the world, for the sky (a point on the far side is enough).
        val w = 1 / FAR; for (i in 0..2) { un[i] = r[i] / a; un[4 + i] = u[i] / y; un[12 + i] = -b[i] + eye[i] * w }; un[15] = w
        val az = light.sun[0] * (if (aspect < 1) .62 else 1.5); val el = mix(light.sun[1], -.2, sunk.x); val ce = cos(el); set(sun, sin(az) * ce, sin(el), -cos(az) * ce)
    }
    /** The point of the world that lies [d] metres behind this point of the screen. */
    fun at(x: Double, y: Double, d: Double, out: DoubleArray = DoubleArray(3)): DoubleArray { val tan = tan(fov / 2); val nx = (x / w * 2 - 1) * tan * aspect * d; val ny = (1 - y / h * 2) * tan * d; for (i in 0..2) out[i] = eye[i] + right[i] * nx + up[i] * ny - back[i] * d; return out }
    /** Where a point of the world is on the screen: writes x, y and how far away. false: it is behind the eye. */
    fun project(x: Double, y: Double, z: Double, out: DoubleArray): Boolean { val d = m[3] * x + m[7] * y + m[11] * z + m[15]; if (d < .1) return false; out[0] = ((m[0] * x + m[4] * y + m[8] * z + m[12]) / d * .5 + .5) * w; out[1] = (.5 - (m[1] * x + m[5] * y + m[9] * z + m[13]) / d * .5) * h; out[2] = d; return true }

    // ---- the clock
    @Synchronized fun wake(s: Double = 2.5) { awake = max(awake, time + s); changed() }
    /** Somebody is here: touches, scrolls, types. The flock takes off again. */
    @Synchronized fun stir() {
        lastTouch = time; if (asleep) { asleep = false; last = 0; lookNow = false }
        if (roosting && sitting == null) { roosting = false; for (b in flock.birds) b.roost?.let { it.leave = rnd.next() * 1.6 } }; if (idle) changed()
    }
    /** Nobody has touched anything for a while: they come down on the ridges, one after the other. */
    @Synchronized fun roost() {
        roosting = true; val tan = tan(fov / 2) * aspect; val c = DoubleArray(2); val at = DoubleArray(3); val sit = sitting; val m = sit?.at ?: order
        for (b in flock.birds) {
            if (b.hidden || (if (sit != null) b.mode == Mode.HELD || b.spot != null else b.mode != Mode.FLY || b.near > .05)) continue; val own = m?.get(b.id); if (sit != null && own == null) continue
            val k = own?.ridge ?: (b.group % RIDGES.size); val d = RIDGES[k].z + eye[2]; if (own != null) seat(k, own.at, at) else { val x = clamp(b.p[0] + (rnd.next() - .5) * d * tan * .5, eye[0] - d * tan * .92, eye[0] + d * tan * .92); crest(k, x, c); set(at, x, c[0], c[1]) }
            val a = (if (rnd.next() < .5) 1 else -1) * (1.2 + rnd.next() * .7); val p = Perch(); p.size = if (sit != null) sit.px[k] / h * 2 * tan((if (aspect < 1) .86 else .66) / 2) * (RIDGES[k].z + place.eye[2]) * .5 else b.size * (1 + k * .12); set(p.p, at[0], at[1] + p.size * .1, at[2]); qAxis(0.0, 1.0, 0.0, a, p.q); b.roost = p
            if (still) { set(b.p, p.p); set(b.q, p.q); b.scale = p.size; b.rest = 1.0; b.flap = 0.0; b.mode = Mode.REST; b.wait = 0.0; continue }; if (sit != null && b.mode == Mode.REST) continue; b.wait = rnd.next() * (if (sit != null) .5 else 3.2); b.mode = Mode.LAND
        }
    }
    /** Without movement: everything is simply in its place. */
    private fun settle() {
        for (f in all) f.jump(f.to); tiltX.jump(0.0); tiltY.jump(0.0); sky.at(hourNow.x, light); lightFor = hourNow.x; look(); if (!settled) { settled = true; for (i in 0 until 160) flock.step(.05) }
        for (k in 0..4) lit[k] = if (k == call) .85 else 0.0; spots(); for (b in flock.birds) { b.spot?.let { b.mode = Mode.REST; b.wait = 0.0; set(b.p, it.p); set(b.q, it.q); b.scale = it.size; b.rest = 1.0; b.flap = 0.0 }; b.near = b.nearTo }
    }
    private fun step(dt: Double) {
        time += dt; for (k in 0..4) { val to = if (k == call) .85 else 0.0; lit[k] += (to - lit[k]) * (1 - exp(-dt * (if (to > lit[k]) 9.0 else 2.4))) }; for (i in all.indices) all[i].step(dt); if (abs(lightFor - hourNow.x) > .002) { lightFor = hourNow.x; sky.at(lightFor, light) }
        look(); spots(); flock.step(dt); for (i in heroes.indices.reversed()) heroStep(heroes[i], dt); actor?.invoke(dt)
    }
    private fun spots() {
        val list = flock.birds; var k = 0.0
        for (n in list.indices) { val s = list[n].spot ?: continue; if (k == 0.0) k = tan(fov / 2) * 2 * REACH; s.size = s.px / h * k * .62; at(s.x, s.y - s.px * .11, REACH, s.p); val c = cos(s.turn); val e = sin(s.turn); for (i in 0..2) { a1[i] = right[i] * c + back[i] * e; a2[i] = -right[i] * e + back[i] * c }; qBasis(a1, up, a2, s.q) }
    }

    // ---- one picture, written down
    private fun fill(s: Shot) {
        for (i in 0..15) { s.view[i] = m[i].toFloat(); s.unview[i] = un[i].toFloat() }; for (i in 0..2) { s.eye[i] = eye[i].toFloat(); s.sun[i] = sun[i].toFloat(); s.back[i] = back[i].toFloat() }; for (i in 0..23) s.colours[i] = light.colours[i / 3][i % 3].toFloat()
        s.glow = light.glow.toFloat(); s.moon = light.moon.toFloat(); s.time = time.toFloat(); for (k in 0..4) s.lit[k] = lit[k].toFloat(); s.count = 0; s.pageCount = 0; s.frontCount = 0; s.linger = time < linger; val list = flock.birds
        for (i in heroes.indices) { val h = heroes[i]; if (h.begun || s.pageCount == s.pages.size) continue; val p = s.pages[s.pageCount++]; p.bird = h.bird; p.long = h.long; p.front = true; p.begun = false }
        for (i in list.indices) {
            val b = list[i]; if (b.hidden) continue; var front = false; if (b.mode == Mode.HELD) for (k in heroes.indices) if (heroes[k].bird === b && heroes[k].begun && heroes[k].front && frontUp) front = true
            if (!front && b.fold >= 1) { if (s.count < MOST) { s.birds[s.count] = b; s.wants[s.count] = b.spot != null || b.mode == Mode.HELD || b.near > .3 || b.p[2] - eye[2] > -22; put(s.data, s.count++ * Shot.STRIDE, b) }; continue }
            if (s.pageCount == s.pages.size) continue; val p = s.pages[s.pageCount++]; p.bird = b; p.long = b.long; p.front = front; p.begun = true; p.shade = b.shade.toFloat(); put(p.data, 0, b); for (k in 0..3) p.flap[k] = if (b.fold < 1) b.flap4[k].toFloat() else 0f; if (front) s.frontCount++
        }
    }
    private fun put(d: FloatArray, o: Int, b: Bird) {
        val near = b.near; val k = if (near > 0 && b.spot == null) near * .45 else 0.0 // the searched ones come towards the eye
        for (i in 0..2) d[o + i] = mix(b.p[i], eye[i] - back[i] * 13 + (if (i == 1) 1.6 else 0.0), k).toFloat(); d[o + 3] = b.scale.toFloat(); for (i in 0..3) d[o + 4 + i] = b.q[i].toFloat()
        d[o + 8] = b.fold.toFloat(); d[o + 9] = b.flap.toFloat(); d[o + 10] = b.tip.toFloat(); d[o + 11] = b.rest.toFloat(); val c = papers[b.paper and 7]; for (i in 0..2) d[o + 12 + i] = c[i]
        d[o + 15] = clamp(if (b.spot != null || b.mode == Mode.HELD) 1.0 else mix(.42, 1.0, b.presence) + min(near, 0.0) * .75).toFloat(); d[o + 16] = -1f; d[o + 17] = b.long.toFloat()
    }
    companion object {
        const val NEVER = Long.MAX_VALUE; const val MOST = 420
        private const val FAR = 400.0; private const val REACH = 9.0; private const val NAP = 6500L // REACH: how far from the eye birds sit and pages unfold
        private val ASIDE = doubleArrayOf(0.0, .012, -.012, .026, -.026, .044, -.044, .066, -.066)
        private val SIDE = doubleArrayOf(.42, -.36, .34, -.3, .2); private val ABOVE = doubleArrayOf(1.25, 1.3, 1.25, 1.2, 1.15)
    }
}
