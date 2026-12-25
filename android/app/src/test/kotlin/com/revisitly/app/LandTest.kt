package com.revisitly.app

import com.revisitly.app.core.*
import com.revisitly.app.world.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** The land that belongs to somebody, the view from above and the page in the hand: the same as in the browser. */
class LandTest {
    private val v = vector("land"); private val steps = Json.parseToJsonElement(javaClass.getResource("/steps.json")!!.readText()); private val sky = SkyFile(File(REPO, "web/world/sky.json").readText())
    private fun fresh() = World(sky).also { w -> w.size(412.0, 892.0); w.setHour(9.0, true); w.go("today", true); w.setBirds(List(60) { k -> BirdOf("b$k", k % 8, 1 - (k % 5) * .15, if (k < 3) 0 else if (k < 9) 1 else if (k < 20) 2 else if (k < 38) 3 else 4) }) }
    private fun World.go(n: Int, dt: Double = .05) = run(n * dt - dt / 2, dt)
    private fun near(what: String, want: Double, got: Double, by: Double) = assertTrue("$what: $want, not $got", abs(want - got) <= by)
    private fun bird(what: String, want: JsonElement, b: Bird, by: Double = 1e-5) { for (i in 0..2) near("$what p$i", want["p"][i].d, b.p[i], by); for (i in 0..3) near("$what q$i", want["q"][i].d, b.q[i], by); near("$what fold", want["fold"].d, b.fold, by); near("$what scale", want["scale"].d, b.scale, by); near("$what rest", want["rest"].d, b.rest, by); assertEquals("$what mode", want["mode"].i, b.mode.ordinal); assertEquals("$what hidden", want["hidden"].jsonPrimitive.boolean, b.hidden) }

    @Test fun rooted() { v["rooted"].jsonArray.forEachIndexed { n, x -> val l = readLibrary(x["lib"])!!; repeat(2) { assertEquals("library $n", x["is"].jsonArray.map { it[0].i to it[1].d }, l.rooted()) } } }
    @Test fun folds() { val f = pleatOrder(ridgeMesh()); assertEquals(v["folds"][0].i, f.size); assertEquals(v["folds"][1].jsonArray.map { it.i }, f.take(80)) }
    @Test fun fromAbove() {
        val a = steps["above"]; val w = fresh(); val seats = Seats(w.flock.birds.mapIndexed { k, b -> b.id to Crest(b.group, .3 + (k % 11) * .06) }.toMap(), doubleArrayOf(54.0, 44.0, 36.0, 29.0, 24.0)); val some = listOf(0, 4, 12, 25, 50)
        w.go(20); w.lean("above", .5); w.go(6); for (i in 0..2) near("half way up $i", a["lean"][i].d, w.eye[i], 1e-9); w.go("above"); w.sitDown(seats); w.go(260); some.forEachIndexed { i, n -> assertEquals(Mode.REST, w.flock.birds[n].mode); bird("sits $n", a["sat"][i], w.flock.birds[n]) }
        w.point("b12"); w.go(30); bird("pointed", a["pointed"], w.flock.birds[12]); val at = w.where("b12")!!; near("x", a["where"][0].d, at.x, 1e-4); near("y", a["where"][1].d, at.y, 1e-4); near("size", a["where"][2].d, at.size, 1e-4); val s = Shot(); w.frozen = true; w.frame(s); for (k in 0..4) near("lit $k", a["lit"][k].d, s.lit[k].toDouble(), 1e-6); w.frozen = false
        w.point(null); w.go("today"); w.sitDown(null); w.go(60); some.forEachIndexed { i, n -> bird("free $n", a["free"][i], w.flock.birds[n], 1e-3) }
    }
    @Test fun inTheHand() {
        val at = steps["hand"]; val card = Card(18.0, 150.0, 376.0, 600.0); val w = fresh(); w.go(30); var done = 0
        val h = w.grab(card, "b1") { done++ }!!; h.to(.5, 40.0, -60.0); w.go(20, 1 / 60.0); bird("half folded", at[0], w.flock.birds[1]); assertEquals(0, done); h.back(); w.go(40, 1 / 60.0); bird("flat again", at[1], w.flock.birds[1]); assertEquals(1, done); w.release("b1")
        val g = w.grab(card, "b2") { done++ }!!; g.to(.8, 0.0, -120.0); w.go(20, 1 / 60.0); bird("nearly a bird", at[2], w.flock.birds[2]); g.go(How.SOAR); w.go(30, 1 / 60.0); bird("lets go", at[3], w.flock.birds[2]); w.go(60, 1 / 60.0); bird("gone", at[4], w.flock.birds[2], 1e-3); assertEquals(2, done)
        w.still = true; assertNull("no movement, no folding by hand", w.grab(card, "b1"))
    }
    @Test fun sleepsAbove() { val w = fresh(); w.go("above"); w.sitDown(Seats(w.flock.birds.associate { it.id to Crest(it.group, .5) }, DoubleArray(5) { 30.0 })); val s = Shot(); var t = 16L; while (t < 16000) { if (w.due(t) == 0L) w.frame(s); t += 16 }; assertTrue("everybody sits and nothing is drawn", w.asleep); w.point("b3"); assertFalse(w.asleep); while (t < 24000) { if (w.due(t) == 0L) w.frame(s); t += 16 }; assertTrue("and sleeps again", w.asleep) }
    @Test fun sitsWithoutMovement() { val w = fresh(); w.still = true; w.go("above", true); w.sitDown(Seats(w.flock.birds.associate { it.id to Crest(it.group, .5) }, DoubleArray(5) { 30.0 })); assertTrue(w.flock.birds.all { it.mode == Mode.REST && it.rest == 1.0 }); w.sitDown(null); assertTrue(w.flock.birds.all { it.mode == Mode.FLY }) }
}
