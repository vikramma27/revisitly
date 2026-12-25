package com.revisitly.app

import com.revisitly.app.world.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** Is the world the same as the browser's? tests/vectors/world.json: its parts; steps.json (tools/world-steps.mjs): what happens in it. */
class WorldTest {
    private val v = vector("world"); private val steps = Json.parseToJsonElement(javaClass.getResource("/steps.json")!!.readText()); private val sky = SkyFile(File(REPO, "web/world/sky.json").readText())
    private fun same(what: String, want: JsonElement, got: DoubleArray, by: Double) { assertEquals(what, want.jsonArray.size, got.size); got.forEachIndexed { i, x -> assertTrue("$what [$i]: ${want[i]}, not $x", abs(want[i].d - x) <= by) } }
    private fun same(what: String, want: JsonElement, got: FloatArray, by: Double) = same(what, want, DoubleArray(got.size) { got[it].toDouble() }, by)
    private fun fresh(w: World = World(sky)): World { w.size(412.0, 892.0); w.setHour(9.0, true); w.go("today", true); w.setBirds(List(60) { k -> BirdOf("b$k", k % 8, 1 - (k % 5) * .15, if (k < 3) 0 else if (k < 9) 1 else if (k < 20) 2 else if (k < 38) 3 else 4) }); return w }
    private fun World.go(n: Int, dt: Double = .05) = run(n * dt - dt / 2, dt)
    private fun bird(what: String, want: JsonElement, b: Bird, by: Double = 1e-6) { same("$what p", want["p"], b.p, by); same("$what q", want["q"], b.q, by); same("$what flap4", want["flap4"], b.flap4, by); for ((n, x) in listOf("fold" to b.fold, "scale" to b.scale, "flap" to b.flap, "tip" to b.tip, "rest" to b.rest, "shade" to b.shade)) assertTrue("$what $n: ${want[n]}, not $x", abs(want[n].d - x) <= by); assertEquals("$what mode", want["mode"].i, b.mode.ordinal); assertEquals("$what hidden", want.yes("hidden"), b.hidden) }

    @Test fun parts() {
        val r = Seeded(7); for (x in v["seeded"].jsonArray) assertEquals(x.d, r.next(), 0.0)
        for (x in v["sky"].jsonArray) { val l = sky.at(x["h"].d); assertEquals("${x["h"]}", listOf(x["zenith"].s, x["haze"].s, x["light"].s), listOf(hex(l["zenith"]), hex(l["haze"]), hex(l["light"]))); same("sun", x["sun"], l.sun, 1e-9); near("moon", x["moon"].d, l.moon); near("glow", x["glow"].d, l.glow) }
        for (x in v["fly"].jsonArray) same("fly", x[1], qFly(x[0][0].d, x[0][1].d, x[0][2].d, x[0][3].d), 1e-9); same("mix", v["mix"], qMix(qFly(1.0, 0.0, 0.0, 0.0), qFly(0.0, 0.0, 1.0, .5), .3), 1e-9)
    }
    @Test fun meshes() {
        val b = BirdFile(File(REPO, "web/world/bird.json").readText()).mesh; val l = ridgeMesh(); assertEquals(v["bird"]["length"].i, b.size); assertEquals(v["land"]["length"].i, l.size)
        for (x in v["bird"]["some"].jsonArray) assertEquals(x[1].d, b[x[0].i].toDouble(), 1e-6); for (x in v["land"]["some"].jsonArray) assertEquals("land ${x[0]}", x[1].d, l[x[0].i].toDouble(), 1e-4)
        assertEquals(v["bird"]["sum"].d, b.sumOf { it.toDouble() }, 1e-4); assertEquals(v["land"]["sum"].d, l.sumOf { abs(it.toDouble()) }, .5)
    }
    @Test fun flying() {
        val w = fresh(); for ((k, n) in listOf(1, 19, 40).withIndex()) { w.go(n); val at = w.flock.birds.filterIndexed { i, _ -> i % 7 == 0 }; steps["flying"][k].jsonArray.forEachIndexed { i, x -> bird("flying $k bird $i", x, at[i], if (k < 2) 1e-7 else 1e-5) } }
        val s = Shot(); w.frozen = true; w.frame(s); same("view", steps["view"], s.view, 1e-4); same("unview", steps["unview"], s.unview, 1e-5); same("eye", steps["eye"], w.eye, 1e-9); same("sun", steps["sun"], s.sun, 1e-6); same("put", steps["put"], s.data.copyOfRange(13 * 18, 14 * 18), 1e-4)
        for (k in 0..4) { val p = w.sign(k, .3)!!; assertEquals(steps["signs"][k][0].d, p.x, 1e-4); assertEquals(steps["signs"][k][1].d, p.y, 1e-4) }; val p = steps["pick"]; assertEquals(p[2].s, w.pick(p[0].d, p[1].d)); assertNull(w.pick(-500.0, -500.0))
    }
    /** Below -.15 the sky draws no round any more (web/world/world.glsl). */
    @Test fun oneSunOnly() { val w = fresh(); val s = Shot(); w.frozen = true; fun height(): Float { w.go(60); w.frame(s); return s.sun[1] }; val before = height(); assertTrue("$before", before > .1f); w.sunDown = true; val down = height(); assertTrue("$down", down < -.15f); w.sunDown = false; assertEquals(before, height(), .01f)
        w.still = true; w.sunDown = true; w.frame(s); assertTrue("without movement at once: ${s.sun[1]}", s.sun[1] < -.15f) }
    private val cards = Card(18.0, 150.0, 376.0, 600.0)
    @Test fun folding() { for (f in steps["folds"].jsonArray) { val w = fresh(); w.go(30); val said = ArrayList<Int>(); var done = false; w.act(true, cards, "b1", How.valueOf(f["how"].s.uppercase()), .9, { said += it }) { done = true }; val b = w.flock.birds[1]
        f["at"].jsonArray.forEachIndexed { k, x -> w.go(10, 1 / 60.0); bird("${f["how"]} $k", x, b) }; assertEquals(listOf(-1) + f["steps"].jsonArray.map { it.i }, said); w.go(30, 1 / 60.0); assertTrue("${f["how"]} ends", done); assertEquals(Mode.FLY, b.mode); assertEquals(.9, b.presence, 0.0) } }
    @Test fun unfolding() { val u = steps["unfold"]; val w = fresh(); w.go(30); val said = ArrayList<Int>(); var done = false; w.act(false, cards, "b2", How.OFF, null, { said += it }) { done = true }; val b = w.flock.birds[2]
        u["at"].jsonArray.forEachIndexed { k, x -> w.go(10, 1 / 60.0); bird("unfold $k", x, b) }; assertEquals(listOf(-1) + u["steps"].jsonArray.map { it.i }, said); assertTrue(done); w.release("b2"); bird("released", steps["released"], b) }
    /** From the third thing of a round on: little more than a second from the answer to the next page, while the last bird is still leaving. */
    @Test fun quickRound() { val w = fresh(); w.go(60, 1 / 60.0); var gone = false; var open = false; val b = w.flock.birds[1]; w.act(true, cards, "b1", How.SOAR, .9, { }, 1.6) { gone = true }; w.go(25, 1 / 60.0); val face = b.sheet; w.forget("b1"); assertEquals("what is being folded keeps its face", face, b.sheet)
        w.act(false, cards, "b2", How.OFF, null, { }, 1.55) { open = true }; w.go(40, 1 / 60.0); assertTrue("open after 1.1 s", open); assertFalse(gone); w.go(20, 1 / 60.0); assertTrue(gone); w.forget("b1"); assertEquals(face + 1, b.sheet) }
    @Test fun sitting() {
        val w = fresh(); w.perch(listOf(Seat("b5", 100.0, 300.0), Seat("b9", 300.0, 320.0, 40.0))); w.go(60); bird("5", steps["perched"][0], w.flock.birds[5]); bird("9", steps["perched"][1], w.flock.birds[9])
        w.go("library"); w.setHour(20.0); w.go(40); same("eye", steps["gone"]["eye"], w.eye, 1e-9); bird("moved", steps["gone"]["bird"], w.flock.birds[5]); val s = Shot(); w.frozen = true; w.frame(s); same("zenith", steps["gone"]["zenith"], s.colours.copyOfRange(0, 3), 1e-6); w.frozen = false; w.perch(emptyList()); w.go(2); bird("away", steps["away"], w.flock.birds[5])
    }
    @Test fun theNearestRidgeStandsFree() { val f = steps["floor"]; val w = fresh(); w.go("above", true, clear = 230.0, floor = 760.0); w.go(2); for ((n, k) in listOf(0, 4).withIndex()) { val p = w.sign(k, .3)!!; assertEquals(f["signs"][n][0].d, p.x, 1e-4); assertEquals(f["signs"][n][1].d, p.y, 1e-4) }; assertTrue(w.sign(0, .3)!!.y < 760 - 892 * .1) }
    @Test fun wordsInTheSky() { val c = steps["clear"]; val w = fresh(); w.go("today", true, clear = 330.0); w.go(40); assertEquals(c["roof"].d, w.flock.roof, 1e-9); for ((k, n) in listOf(1, 5, 30).withIndex()) bird("below the words $n", c["birds"][k], w.flock.birds[n], 1e-5)
        w.call = 2; w.go(4); val s = Shot(); w.frozen = true; w.frame(s); same("lit", c["lit"], s.lit, 1e-6) }
    @Test fun lastFlight() { val p = steps["parade"]; val w = fresh(); w.go(30); val land = ArrayList<Int>(); w.parade(listOf("b1", "b4", "b12", "b2"), 206.0, 360.0) { land += it }; p["at"].jsonArray.forEachIndexed { k, x -> w.go(10); listOf(1, 4, 12, 2).forEachIndexed { i, n -> bird("parade $k bird $n", x[i], w.flock.birds[n], 1e-5) } }; assertEquals(p["land"].jsonArray.map { it.i }, land); assertNull(w.actor) }
    @Test fun searching() { val w = fresh(); w.go(1); w.focus(listOf("b3", "b30")); w.startle(200.0, 200.0); w.go(30); val s = Shot(); w.frozen = true; w.frame(s); for ((k, n) in listOf(3, 30, 31).withIndex()) same("bird $n", steps["focus"][k], s.data.copyOfRange(n * 18, n * 18 + 18), 1e-4) }

    /** Sixty pictures a second of a pretended screen for so many ms; gives how many were drawn. */
    private fun watch(w: World, s: Shot, from: Long, to: Long, each: (Long) -> Unit = {}): Int { var n = 0; var t = from; while (t <= to) { if (w.due(t) == 0L) { w.frame(s); n++ }; each(t); t += 16 }; return n }
    @Test fun quiet() {
        val w = fresh(); val s = Shot(); var asleep = 0L; val drawn = ArrayList<Int>(); var last = 0; for (k in 1..15) { last += watch(w, s, (k - 1) * 4000L + 16, k * 4000L) { if (asleep == 0L && w.asleep) asleep = it }; drawn += last }; val want = steps["quiet"]["drawn"].jsonArray.map { it.i }
        assertEquals("falls asleep", steps["quiet"]["asleep"].d, asleep.toDouble(), 700.0); for (k in want.indices) assertTrue("drawn $drawn, not $want", abs(want[k] - drawn[k]) <= 30)
        var t = 60016L; while (w.due(t) <= 60 && t < 64000) { if (w.due(t) == 0L) w.frame(s); t += 16 } // past a look about
        assertTrue("sleeps", w.asleep && w.due(t) > 60); while (t < 72000) { if (w.due(t) == 0L) w.frame(s); t += 16 }; assertEquals("then nothing at all", World.NEVER, w.due(t)); var called = 0; w.onWake = { called++ }; w.due(t); w.stir(); assertEquals("a touch wakes it", 1, called); assertEquals(0L, w.due(t + 84)); w.frame(s); assertFalse(w.asleep)
        w.covered = true; assertEquals("covered", World.NEVER, w.due(t + 200)); w.covered = false; assertEquals(0L, w.due(t + 300))
    }
    @Test fun newBirdsSitDownToo() { val w = fresh(); val s = Shot(); w.patience = 1.0; watch(w, s, 16, 16000); assertTrue(w.asleep); w.setBirds(w.flock.birds.map { BirdOf(it.id, it.paper, it.presence, it.group) } + BirdOf("new", 1)); assertFalse(w.asleep); watch(w, s, 16016, 32000); assertTrue("asleep again", w.asleep) }
    @Test fun still() { val w = fresh(); w.still = true; val s = Shot(); w.perch(listOf(Seat("b5", 100.0, 300.0))); assertEquals(0L, w.due(16)); w.frame(s); assertEquals(World.NEVER, w.due(32)); assertEquals(Mode.REST, w.flock.birds[5].mode); w.perch(listOf(Seat("b5", 100.0, 300.0))); assertEquals("nothing new", World.NEVER, w.due(48)); var done = false; w.act(true, cards, "b5", How.SOAR, null, {}) { done = true }; assertTrue(done); assertEquals(0L, w.due(64)) }
    @Test fun waitsForTheFront() {
        val w = fresh(); w.go(30); w.hasFront = true; val s = Shot(); val said = ArrayList<Int>(); var done = false; val b = w.flock.birds[2]; w.act(false, cards, "b2", How.OFF, null, { said += it }) { done = true }; assertTrue(w.wantsFront); w.go(2, .016); assertEquals("flies on until the layer is there", Mode.FLY, b.mode); w.frozen = true; w.frame(s); assertEquals(1, s.pageCount); assertFalse(s.pages[0].begun); assertEquals(0, s.frontCount); assertEquals(60, s.count)
        w.frontUp = true; w.ready(b); w.frame(s); assertEquals(1, s.frontCount); assertEquals(59, s.count); assertEquals(Mode.HELD, b.mode); assertEquals(emptyList<Int>(), said); w.seen(); assertEquals("not drawn yet", emptyList<Int>(), said); w.shown(); w.frame(s); assertEquals("asks again until it was seen", 0L, w.due(1000)); w.seen(); w.seen(); assertEquals(listOf(-1), said); w.frame(s); assertEquals("then stands still", World.NEVER, w.due(1016)); assertTrue(s.pages[0].data[17] > 1)
        w.go(70, 1 / 60.0); assertTrue(done); assertTrue("the sheet stays a moment", w.wantsFront); w.frame(s); assertTrue(s.linger); assertEquals(0, s.frontCount); w.go(12, 1 / 60.0); assertTrue("until the page stands", w.wantsFront); w.pageStands(); w.go(12, 1 / 60.0); assertFalse(w.wantsFront)
        // A page that folds lies still until the real one is gone: never both in one picture.
        said.clear(); done = false; w.release("b2"); w.act(true, cards, "b2", How.OFF, null, { said += it }) { done = true }; w.ready(b); w.go(8, 1 / 60.0); assertEquals(emptyList<Int>(), said); assertEquals(0.0, b.fold, 0.0); w.shown(); w.seen(); w.go(2, 1 / 60.0); assertEquals(listOf(-1), said); w.go(12, 1 / 60.0); assertTrue(0 in said); w.go(140, 1 / 60.0); assertTrue(done)
        // Without the layer it goes on behind the pages after a moment.
        w.frontUp = false; said.clear(); done = false; w.act(true, cards, "b2", How.OFF, null, { said += it }) { done = true }; w.go(20); assertEquals(-1, said.first()); w.go(40); assertTrue(done); assertEquals(Mode.FLY, b.mode); w.finishAll()
    }
}
