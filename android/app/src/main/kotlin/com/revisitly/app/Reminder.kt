package com.revisitly.app

import android.Manifest
import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.revisitly.app.core.Words
import com.revisitly.app.core.shown
import com.revisitly.app.core.today
import com.revisitly.app.data.Store
import com.revisitly.app.ui.foreOf
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Once a day, at the hour the person chose, and only when something came back. The alarm is not exact: the phone may wait until it is awake anyway, which costs next to nothing. */
class Reminder : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { val app = c.applicationContext as Revisitly; val done = goAsync()
        app.scope.launch { try { app.store.awaitReady(); val p = app.store.prefs; set(app, p.call); if (i.action == CALL && p.call >= 0) tell(app); Widget.draw(app) } finally { done.finish() } } }
    companion object {
        private const val CALL = "com.revisitly.app.CALL"; private const val ROOM = "back"
        /** [call]: minutes after midnight, below 0: never. */
        fun set(c: Context, call: Int) { val a = c.getSystemService(AlarmManager::class.java); val p = PendingIntent.getBroadcast(c, 1, Intent(c, Reminder::class.java).setAction(CALL), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT); if (call < 0) { a.cancel(p); return }
            val now = LocalDateTime.now(); var at = LocalDate.now().atTime(LocalTime.of(call / 60 % 24, call % 60)); if (at <= now) at = at.plusDays(1); a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), p) }
        fun allowed(c: Context) = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        private fun tell(app: Revisitly) { if (!allowed(app)) return; val l = app.store.lib.today(System.currentTimeMillis(), Store.zone, app.store.prefs.limit).items; if (l.isEmpty()) return; val m = app.getSystemService(NotificationManager::class.java)
            m.createNotificationChannel(NotificationChannel(ROOM, "What came back", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Once a day, at the hour you chose"; setShowBadge(false) })
            fun open(go: String, n: Int) = PendingIntent.getActivity(app, n, Intent(app, MainActivity::class.java).putExtra("go", go).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val asks = l.take(3).map { Words.gapped(foreOf(it)) }; val names = asks.joinToString("\n") + if (l.size > 3) "\nand ${l.size - 3} more" else ""
            m.notify(1, Notification.Builder(app, ROOM).setSmallIcon(R.drawable.ic_bird).setColor(0xFFC5341A.toInt()).setContentTitle(if (l.size == 1) "One thing came back" else "${l.size} things came back").setContentText(asks[0]).setStyle(Notification.BigTextStyle().bigText(names)).setContentIntent(open("today", 2)).addAction(Notification.Action.Builder(null, "Unfold them", open("visit", 3)).build()).setAutoCancel(true).setCategory(Notification.CATEGORY_REMINDER).build()) }
    }
}
