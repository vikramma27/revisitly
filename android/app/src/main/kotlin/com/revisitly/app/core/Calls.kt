package com.revisitly.app.core

import com.revisitly.app.core.Schedule.dayOf
import com.revisitly.app.core.Schedule.hash
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime

/**
 * When may it call? [at] and [weekend] are minutes after midnight, below 0: never, and at weekends as on other days. [days]: one bit for each day, Monday first.
 * Nothing here knows about alarms: whoever wakes the app asks [due], and gets the same answer however late or often that happens.
 */
data class Calls(val at: Int = -1, val days: Int = 127, val weekend: Int = -1, val again: Boolean = false) {
    enum class Why { FIRST, AGAIN }
    val on get() = at >= 0 && (days and 127) != 0
    fun has(day: Int) = (days shr day and 1) == 1
    /** The hour of that day, below 0: none. */
    fun hour(d: LocalDate): Int { val n = d.dayOfWeek.value - 1; return if (!on || !has(n)) -1 else if (n >= 5 && weekend >= 0) weekend else at }
    /** The second time: in the evening, or two hours after a late first one. Never in the night. */
    fun evening(d: LocalDate): Int { val h = hour(d); if (h < 0 || !again) return -1; val e = if (h <= 16 * 60) EVENING else h + 120; return if (e <= 22 * 60 + 30) e else -1 }
    /** What is to be said now. A phone that was off at the hour still says it, but not in the late evening. [told] and [toldAgain]: the last days on which it was said. */
    fun due(now: LocalDateTime, told: LocalDate?, toldAgain: LocalDate?): Why? {
        val d = now.toLocalDate(); val m = now.hour * 60 + now.minute; val h = hour(d); if (h < 0 || m < h) return null
        if (told != d) return if (m <= maxOf(h + 60, NIGHT)) Why.FIRST else null
        val e = evening(d); return if (e >= 0 && m in e..e + 90 && toldAgain != d) Why.AGAIN else null
    }
    /** The next moment at which something may be due, by the clock of that place: also over a change of the clocks. */
    fun next(now: ZonedDateTime, told: LocalDate?, toldAgain: LocalDate?): ZonedDateTime? = (0L..8L).asSequence().map { now.toLocalDate().plusDays(it) }.flatMap { d -> listOf(if (told == d) -1 else hour(d), if (toldAgain == d) -1 else evening(d)).filter { it >= 0 }.map { d.atTime(it / 60, it % 60).atZone(now.zone) } }.filter { it > now }.minOrNull()
    /** The last hour that has passed by then: did the phone keep it? */
    fun last(now: ZonedDateTime): ZonedDateTime? = (0L..7L).asSequence().map { now.toLocalDate().minusDays(it) }.mapNotNull { d -> hour(d).takeIf { it >= 0 }?.let { d.atTime(it / 60, it % 60).atZone(now.zone) } }.firstOrNull { it <= now }
    fun words(): String = if (!on) "Never" else { val two = weekend >= 0 && weekend != at && (days and 96) != 0 && (days and 31) != 0; val a = if ((days and 31) == 0 && weekend >= 0) weekend else at
        "At ${clock(a)}, " + when (days and 127) { 127 -> if (two) "at weekends at ${clock(weekend)}" else "every day"; 31 -> "Monday to Friday"; 96 -> "at weekends"; else -> NAMES.filterIndexed { n, _ -> has(n) }.joinToString(", ") { it.take(3) } + if (two) ", at weekends at ${clock(weekend)}" else "" } }
    companion object { const val EVENING = 19 * 60 + 30; const val NIGHT = 22 * 60; val NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"); private fun clock(m: Int) = "%d:%02d".format(java.util.Locale.ROOT, m / 60, m % 60) }
}

/** On a day on which nothing came back: one saved thing, another one each day. First of all one that was not looked at for some days and does not return tomorrow anyway; in a small library also one that rested only yesterday. The same in web/core/library.js. */
fun Library.forQuiet(now: Long, zone: Int): Item? { val day = dayOf(now, zone); val rested = items.values.filter { i -> i.del == 0L && !i.still && dayOf(i.at, zone) < day && i.log.none { dayOf(it.at, zone) > day - 2 } }
    return rested.filter { i -> i.log.none { dayOf(it.at, zone) > day - 3 } && dayOf(stateOf(i, untilOf(i), now).due, zone) > day + 1 }.ifEmpty { rested }.minWithOrNull(compareBy<Item>({ hash(it.id + day) }, { it.id })) }
