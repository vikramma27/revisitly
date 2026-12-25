package com.revisitly.app.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

private val DAY = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH); private val DATE = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH); private val FULL = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH); private val LONG = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
fun day(t: Long): LocalDate = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalDate()
private val BRIEFER = listOf(LONG, DateTimeFormatter.ofPattern("EEE, d MMMM", Locale.ENGLISH), DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH))
/** The date of today, from the long to the short way of saying it. */
fun todayWords(): List<String> = LocalDate.now().let { d -> BRIEFER.map { it.format(d) } }
fun dateOf(t: Long): String = day(t).let { if (it.year == LocalDate.now().year) DATE.format(it) else FULL.format(it) }
fun inDays(n: Int, t: Long) = if (n <= 0) "today" else if (n == 1) "tomorrow" else if (n < 7) "on " + DAY.format(day(t)) else "on " + if (n < 330) DATE.format(day(t)) else dateOf(t)
fun ago(t: Long): String { val n = ChronoUnit.DAYS.between(day(t), LocalDate.now()); return if (n <= 0) "today" else if (n == 1L) "yesterday" else if (n < 14) "$n days ago" else "on " + dateOf(t) }
fun span(n: Int) = if (n <= 1) "tomorrow" else if (n < 14) "$n days" else if (n < 60) "${(n / 7.0).roundToInt()} weeks" else if (n < 360) "${(n / 30.4).roundToInt()} months" else "a year"
fun count(n: Int, one: String, many: String = one + "s") = "$n " + if (n == 1) one else many
fun clock(minutes: Int) = "%d:%02d".format(Locale.ROOT, minutes / 60, minutes % 60)
