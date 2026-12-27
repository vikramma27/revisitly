package com.revisitly.app

import android.Manifest
import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import androidx.core.content.edit
import com.revisitly.app.core.*
import com.revisitly.app.data.Store
import com.revisitly.app.ui.foreOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.*

/**
 * The daily call. Whatever wakes this (an alarm, the start of the phone, another clock, an update, the app itself), the same question is asked: is something due now that was not said yet today?
 * So it does not matter whether an alarm comes late, twice or not at all: nothing is said twice, and what was missed while the phone was off is said when it is on again.
 */
class Reminder : BroadcastReceiver() {
    enum class Word { BLOCKED, HELD, DAILY, NONE }
    override fun onReceive(c: Context, i: Intent) { val app = c.applicationContext as Revisitly; val done = goAsync()
        app.scope.launch { try { app.store.awaitReady(); if (i.action == LATER) { state(app).edit { putLong("snooze", System.currentTimeMillis() + HOUR) }; app.getSystemService(NotificationManager::class.java).cancel(NOTE) }; wake(app); Widget.draw(app) } finally { done.finish() } } }
    companion object {
        private const val CALL = "com.revisitly.app.CALL"; private const val LATER = "com.revisitly.app.LATER"; private const val ROOM = "back"; private const val NOTE = 1; private const val HOUR = 3_600_000L
        /** What belongs to this phone alone and does not travel with a backup: when it was last said. */
        private fun state(c: Context) = c.getSharedPreferences("calls", Context.MODE_PRIVATE)
        private fun day(c: Context, k: String): LocalDate? = state(c).getLong(k, -1).takeIf { it >= 0 }?.let(LocalDate::ofEpochDay)

        /** [here]: somebody is in the app and sees for themselves what came back. */
        suspend fun wake(app: Revisitly, here: Boolean = false) {
            val s = state(app); val now = System.currentTimeMillis(); val at = LocalDateTime.now(); val today = at.toLocalDate(); val calls = app.store.prefs.calls; val slept = s.getLong("snooze", 0); val why = calls.due(at, day(app, "told"), day(app, "again"))
            // Written down first: a second alarm that comes while this one is still busy finds nothing to do.
            s.edit { putLong("ran", now); if (slept in 1..now) remove("snooze"); if (why == Calls.Why.FIRST) { putLong("told", today.toEpochDay()); if (at.hour * 60 + at.minute > calls.evening(today) - 120) putLong("again", today.toEpochDay()) }; if (why == Calls.Why.AGAIN) putLong("again", today.toEpochDay()) }
            arm(app); if (here || !calls.on) return; val waited = slept in 1..now && now - slept < 3 * HOUR; if (why == null && !waited) return
            // Somebody seems to be in the app. Whoever is just leaving is still counted for a moment, so it looks again before it stays silent for the day.
            if (app.seen) { delay(3_000); if (app.seen) return } else if (app.sync.on) withTimeoutOrNull(6_000) { app.sync.now() } // what was looked at in the browser meanwhile is not called for
            if (!app.seen) tell(app, why ?: Calls.Why.FIRST)
        }
        /** The hour, the days or the clock are others now. An hour that has already passed today counts from tomorrow on, one that is still to come counts today, even if it was called before. */
        fun changed(app: Revisitly) { val c = app.store.prefs.calls; val at = LocalDateTime.now(); val t = at.toLocalDate(); val m = at.hour * 60 + at.minute; val h = c.hour(t); val e = c.evening(t)
            state(app).edit { if (h in 0..m) putLong("told", t.toEpochDay()) else remove("told"); if (e in 0..m) putLong("again", t.toEpochDay()) else remove("again"); remove("snooze"); putLong("since", System.currentTimeMillis()) }; arm(app); if (!c.on) app.getSystemService(NotificationManager::class.java).cancel(NOTE) }

        /** To the minute where the phone allows it. Elsewhere two alarms: one within ten minutes while the phone is awake, and one that also comes, somewhat later, while it sleeps deeply. */
        private fun arm(app: Revisitly) {
            val a = app.getSystemService(AlarmManager::class.java); fun p(n: Int) = PendingIntent.getBroadcast(app, n, Intent(app, Reminder::class.java).setAction(CALL), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val c = app.store.prefs.calls
            val next = if (!c.on) null else listOfNotNull(c.next(ZonedDateTime.now(), day(app, "told"), day(app, "again"))?.toInstant()?.toEpochMilli(), state(app).getLong("snooze", 0).takeIf { it > 0 }).minOrNull(); a.cancel(p(1)); a.cancel(p(4)); if (next == null) return
            if (exact(app)) try { a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, p(1)); return } catch (_: SecurityException) { /* taken away in this very moment */ }
            a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, p(1)); a.setWindow(AlarmManager.RTC_WAKEUP, next, 600_000, p(4))
        }
        fun exact(c: Context) = Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        /** The person was not asked yet, or said no. */
        fun mustAsk(c: Context) = Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        fun allowed(c: Context): Boolean { val m = c.getSystemService(NotificationManager::class.java); return !mustAsk(c) && m.areNotificationsEnabled() && m.getNotificationChannel(ROOM)?.importance != NotificationManager.IMPORTANCE_NONE }
        /** Somebody has opened the app: the call has done its work. */
        fun answered(c: Context) = c.getSystemService(NotificationManager::class.java).cancel(NOTE)

        /** Did the phone keep the app from calling, although it was on? Then it is said, once a week at most. */
        private fun held(app: Revisitly): Boolean { val s = state(app); val now = System.currentTimeMillis(); val last = app.store.prefs.calls.last(ZonedDateTime.now().minusHours(3))?.toInstant()?.toEpochMilli() ?: return false; return last > s.getLong("since", now) && s.getLong("ranBefore", now) < last && now - SystemClock.elapsedRealtime() < last && now - s.getLong("saidHeld", 0) > 7 * 24 * HOUR }
        /** One thing that is worth saying about the calls when the app is opened, each only once. */
        fun word(app: Revisitly): Word? { val s = state(app); val p = app.store.prefs; fun once(k: String) = !s.getBoolean(k, false).also { s.edit { putBoolean(k, true) } }
            return if (p.calls.on && !allowed(app)) Word.BLOCKED.takeIf { once("saidBlocked") } else if (held(app)) Word.HELD.also { s.edit { putLong("saidHeld", System.currentTimeMillis()) } } else if (p.calls.on && !p.quiet) Word.DAILY.takeIf { once("saidDaily") } else if (!p.calls.on && app.store.lib.shown.isNotEmpty()) Word.NONE.takeIf { once("saidNone") } else null }
        /** Before the app writes down that it is awake: when did it last wake up by itself? */
        fun opened(app: Revisitly) { val s = state(app); s.edit { putLong("ranBefore", s.getLong("ran", System.currentTimeMillis())); if (!s.contains("since")) putLong("since", System.currentTimeMillis()) } }

        /** Everything was removed: nothing that stood in a reminder stays on the screen, and no alarm goes off for it. */
        fun forget(app: Revisitly) { answered(app); state(app).edit { clear() }; changed(app) }
        /** Shows one at once, so that the person sees whether it works. */
        suspend fun sample(app: Revisitly) = tell(app, Calls.Why.FIRST, true)
        private suspend fun tell(app: Revisitly, why: Calls.Why, sample: Boolean = false) {
            if (!allowed(app)) return; val now = System.currentTimeMillis(); val t = app.store.lib.today(now, Store.zone, app.store.prefs.limit); val l = t.items; val m = app.getSystemService(NotificationManager::class.java)
            val quiet = if (l.isEmpty() && (sample || why == Calls.Why.FIRST && t.done == 0 && app.store.prefs.quiet)) app.store.lib.forQuiet(now, Store.zone) else null; if (l.isEmpty() && quiet == null && !sample) return m.cancel(NOTE)
            m.createNotificationChannel(NotificationChannel(ROOM, "Daily reminders", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "At the hours and on the days you chose"; setShowBadge(false) })
            fun open(go: String, n: Int, id: String = "") = PendingIntent.getActivity(app, n, Intent(app, MainActivity::class.java).putExtra("go", go).putExtra("id", id).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val one = l.size == 1; val title = if (quiet != null) "Do you still know this one?" else if (l.isEmpty()) "This is how it calls" else if (why == Calls.Why.AGAIN) (if (one) "One thing is still waiting" else "${l.size} things are still waiting") else if (one) "One thing came back" else "${l.size} things came back"
            val asks = (if (quiet != null) listOf(quiet) else l.take(3)).map { Words.gapped(foreOf(it)) }.ifEmpty { listOf("As soon as you have saved something, it stands here.") }; val first = quiet ?: l.firstOrNull(); val picture: Bitmap? = first?.let { withTimeoutOrNull(2_500) { runCatching { app.looks.cover(it, 192, bare = true).copy(Bitmap.Config.ARGB_8888, false) /* without its words: they would give the answer away */ }.getOrNull() } }
            fun note() = Notification.Builder(app, ROOM).setSmallIcon(R.drawable.ic_bird).setColor(0xFFC5341A.toInt()).setContentTitle(title)
            val b = note().setContentText(asks[0]).setStyle(Notification.BigTextStyle().bigText(asks.joinToString("\n") + if (l.size > 3) "\nand ${l.size - 3} more" else "")).setContentIntent(if (quiet != null) open("one", 5, quiet.id) else open("today", 2)).setAutoCancel(true).setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(note().build()) // a locked phone that hides what is private says how many, not what
            if (picture != null) b.setLargeIcon(picture); val at = LocalDateTime.now()
            if (first != null) b.addAction(Notification.Action.Builder(null, if (quiet != null || one) "Unfold it" else "Unfold them", if (quiet != null) open("one", 6, quiet.id) else open("visit", 3)).build())
            if (first != null && !sample && at.hour in 4..20) b.addAction(Notification.Action.Builder(null, "In an hour", PendingIntent.getBroadcast(app, 8, Intent(app, Reminder::class.java).setAction(LATER), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build())
            // At four the next day begins: what it says is no longer true then.
            val end = (if (at.hour < 4) at.toLocalDate() else at.toLocalDate().plusDays(1)).atTime(4, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); m.notify(NOTE, b.setTimeoutAfter(end - now).build())
        }
    }
}
