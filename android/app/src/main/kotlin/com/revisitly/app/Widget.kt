package com.revisitly.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Bundle
import android.util.TypedValue
import android.widget.RemoteViews
import com.revisitly.app.core.Words
import com.revisitly.app.core.today
import com.revisitly.app.data.Store
import com.revisitly.app.ui.Rim
import com.revisitly.app.ui.foreOf
import com.revisitly.app.world.hex
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.min
import kotlin.math.roundToInt

/** A piece of the world on the home screen: the number of what came back, cut through the paper. A still picture, painted when something changes and once each morning. */
class Widget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = go(c)
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = go(c)
    override fun onReceive(c: Context, i: Intent) { if (i.action == MORNING) go(c) else super.onReceive(c, i) }
    private fun go(c: Context) { val app = c.applicationContext as Revisitly; val done = goAsync(); app.scope.launch { try { draw(app) } finally { done?.finish() } } }
    companion object {
        private const val MORNING = "com.revisitly.app.MORNING"; private var later: Job? = null
        fun soon(app: Revisitly) { later?.cancel(); later = app.scope.launch { delay(1500); draw(app) } }
        suspend fun draw(app: Revisitly) { val m = AppWidgetManager.getInstance(app) ?: return; val ids = m.getAppWidgetIds(ComponentName(app, Widget::class.java)); if (ids.isEmpty()) return; app.store.awaitReady()
            val l = app.store.lib.today(System.currentTimeMillis(), Store.zone, app.store.prefs.limit).items; for (id in ids) m.updateAppWidget(id, withContext(Dispatchers.Default) { one(app, m.getAppWidgetOptions(id), l.size, l.firstOrNull()?.let { Words.gapped(foreOf(it)) }) })
            // The next morning it is painted again, whenever the phone wakes up by itself.
            val at = LocalDate.now().plusDays(1).atTime(4, 5).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); app.getSystemService(AlarmManager::class.java).setWindow(AlarmManager.RTC, at, 3_600_000, PendingIntent.getBroadcast(app, 7, Intent(app, Widget::class.java).setAction(MORNING), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)) }
        private fun one(app: Revisitly, o: Bundle, n: Int, first: String?): RemoteViews {
            val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 170).coerceIn(110, 420).toDouble(); val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 180).coerceIn(110, 420).toDouble(); val u = min(2.0, app.resources.displayMetrics.density.toDouble()); val hour = 9.0; val s = app.files.sky.at(hour); fun c(k: String) = Color.parseColor(hex(s[k]))
            val b = Bitmap.createBitmap((w * u).roundToInt(), (h * u).roundToInt(), Bitmap.Config.ARGB_8888); val x = Canvas(b); x.scale(u.toFloat(), u.toFloat()); val p = Paint(Paint.ANTI_ALIAS_FLAG); p.shader = LinearGradient(0f, 0f, 0f, (h * .62).toFloat(), intArrayOf(c("mid"), c("horizon"), c("haze")), null, Shader.TileMode.CLAMP); x.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
            val sky = h * .26; for ((k, q) in listOf("haze" to .087, "far" to .165, "near" to .234).withIndex()) { p.color = c(q.first); val path = Path(); Rim.crest(w, 41 + k, 26.0 - k * 3).forEachIndexed { j, a -> val y = (h * q.second + a[1]).toFloat(); if (j == 0) path.moveTo(-4f, y); path.lineTo(a[0].toFloat(), y) }; path.lineTo(w.toFloat() + 4, h.toFloat()); path.lineTo(-4f, h.toFloat()); path.close(); x.drawPath(path, p) }
            // The words stand below the number and beside the button. In a narrow piece they are fewer, at last none: the number says it.
            val dm = app.resources.displayMetrics; fun sp(v: Float) = (TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, dm) / dm.density).toDouble()
            val bold = Paint().apply { typeface = Typeface.DEFAULT_BOLD; textSize = sp(16f).toFloat() }; val came = if (n == 1) "thing came back" else "things came back"
            val says = (if (n == 0) listOf("All quiet today", "All quiet", "Quiet") else listOf(came, "came back", "back")).firstOrNull { bold.measureText(it) <= w - 82 }.orEmpty(); val more = first != null && h >= 150 && w >= 170; val foot = 14 + (if (says.isEmpty()) 0.0 else sp(16f) * 1.34 + 6) + if (more) sp(14f) * 1.34 else 0.0
            val rim = Rim(w, h - sky, 283, if (n > 0) "$n" else "", 0, false, u, foot = foot); x.drawBitmap(rim.picture, null, RectF(0f, (sky - Rim.ABOVE).toFloat(), w.toFloat(), h.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
            fun open(go: String, k: Int) = PendingIntent.getActivity(app, k, Intent(app, MainActivity::class.java).putExtra("go", go).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            return RemoteViews(app.packageName, R.layout.widget).apply { setImageViewBitmap(R.id.scene, b); setTextViewText(R.id.says, says); setTextViewText(R.id.first, first.orEmpty()); setViewVisibility(R.id.says, if (says.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE); setViewVisibility(R.id.first, if (more) android.view.View.VISIBLE else android.view.View.GONE); setContentDescription(R.id.scene, if (n == 0) "All quiet today" else "$n $came"); setOnClickPendingIntent(R.id.all, open(if (n > 0) "visit" else "today", 11)); setOnClickPendingIntent(R.id.save, open("save", 12)) }
        }
    }
}
