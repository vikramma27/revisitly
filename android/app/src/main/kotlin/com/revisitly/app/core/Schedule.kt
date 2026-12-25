package com.revisitly.app.core

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * When does a saved thing come back? The open FSRS-5 memory model, worked out again from the list of visits every time,
 * so two devices that were both offline always agree after a sync. The same as web/core/schedule.js; shared proofs in tests/vectors.
 */
object Schedule {
    const val DAY = 86_400_000L
    const val LATER = 0
    const val GONE = 1
    const val HAZY = 2
    const val CLEAR = 3
    private val W = doubleArrayOf(0.40255, 1.18385, 3.173, 15.69105, 7.1949, 0.5345, 1.4604, 0.0046, 1.54575, 0.1192, 1.01925, 1.9395, 0.11, 0.29605, 2.2698, 0.2315, 2.9898, 0.51655, 0.6621)
    private val WAITS = longArrayOf(1, 3, 7, 14, 30) // "not now", again and again: each time a longer rest
    private fun firstHard(g: Int) = W[4] - exp(W[5] * (g - 1)) + 1

    data class Memory(val visits: Int, val slips: Int, val s: Double, val d: Double, val last: Long, val due: Long, val laters: Int)

    /** How likely it is still remembered after [days], when its memory is [s] days strong. */
    fun recall(days: Double, s: Double) = (1 + 19.0 / 81 * max(0.0, days) / s).pow(-0.5)

    /** The same small number for the same text, on every device. */
    fun hash(text: String): Long { var h = 0x811C9DC5.toInt(); for (c in text) { h = h xor c.code; h *= 16777619 }; return h.toLong() and 0xFFFFFFFFL }

    /** How strong and how hard the memory is after one more answer. */
    private fun after(s: Double, d: Double, visits: Int, days: Double, g: Int): Pair<Double, Double> {
        if (visits == 0) return W[g - 1] to firstHard(g).coerceIn(1.0, 10.0)
        val r = recall(days, s)
        val n = if (days < .5) s * exp(W[17] * (g - 3 + W[18]))
            else if (g == GONE) min(s, W[11] * d.pow(-W[12]) * ((s + 1).pow(W[13]) - 1) * exp(W[14] * (1 - r)))
            else s * (1 + exp(W[8]) * (11 - d) * s.pow(-W[9]) * (exp(W[10] * (1 - r)) - 1) * (if (g == HAZY) W[15] else 1.0))
        return n.coerceIn(.1, 3650.0) to (W[7] * firstHard(4) + (1 - W[7]) * (d - W[6] * (g - 3) * (10 - d) / 9)).coerceIn(1.0, 10.0)
    }
    /** Whole days for a memory of that strength; not everything on the same day. */
    private fun rest(id: String, visits: Int, s: Double): Long { val n = Math.round(s).coerceIn(1, 365); return if (n > 3) n + Math.round(n * .08 * ((hash(id + visits) % 201) / 100.0 - 1)) else n }

    fun memory(id: String, saved: Long, log: List<Visit>): Memory {
        var s = 0.0; var d = 0.0; var last = 0L; var visits = 0; var slips = 0; var laters = 0; var due = saved + DAY
        for ((t, g) in log.sortedWith(ORDER)) {
            if (g == LATER) { due = t + WAITS[min(laters++, WAITS.size - 1)] * DAY; continue }
            // A better answer always flies at least a day farther than the one below it.
            val gap = (t - last).toDouble() / DAY; var days = 0L; var now = s to d
            for (k in GONE..g) { now = after(s, d, visits, gap, k); days = max(rest(id, visits + 1, now.first), days + 1) }
            if (visits > 0 && g == GONE) slips++
            s = now.first; d = now.second; visits++; laters = 0; last = t; due = t + days * DAY
        }
        return Memory(visits, slips, s, d, last, due, laters)
    }

    /** What each of the three answers would lead to, in days from [now]. */
    fun ahead(id: String, saved: Long, log: List<Visit>, now: Long): List<Int> = listOf(GONE, HAZY, CLEAR).map { g -> Math.round((memory(id, saved, log + Visit(now, g)).due - now).toDouble() / DAY).toInt() }

    /** A day starts at four in the morning on the person's own clock. [zone]: minutes behind UTC, as browsers count it. */
    fun dayOf(t: Long, zone: Int): Long = Math.floorDiv(t - zone * 60_000L - 4 * 3_600_000L, DAY)
}
val ORDER = compareBy<Visit>({ it.at }, { it.answer })
