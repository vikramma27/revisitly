package com.revisitly.app.data

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import com.revisitly.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

/** The day, the Monday of its week and the month, everywhere in the world by the same clock. The same as in web/app/count.js. */
fun spans(now: Long): Map<String, String> { val d: LocalDate = Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).toLocalDate(); return mapOf("day" to "$d", "week" to "${d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))}", "month" to "$d".take(7)) }
/** What has not been counted yet on this phone. */
fun due(kept: (String) -> String?, signed: Boolean, now: Long): List<Pair<String, String>> = (mapOf("new" to "yes") + (if (signed) mapOf("signin" to "yes") else emptyMap()) + spans(now)).toList().filter { (k, v) -> kept(k) != v }

/**
 * How many phones use Revisitly, and nothing more. The app fetches one tiny file from the project's page on GitHub, and GitHub keeps the sum of how often each file was fetched.
 * A file stands for one thing: used today, this week, this month, for the first time ever, signed in for the first time. Nothing is sent: no name, no number for this phone, nothing about what was saved.
 * What was counted already is written down only here, and does not travel to another phone.
 */
class Count(c: Context, private val store: Store) {
    private val sp = c.getSharedPreferences("counted", Context.MODE_PRIVATE); private val one = Mutex()
    /** Phones that only exist inside a computer, and builds for trying things out, are not counted. A test may name itself; it then has files of its own. */
    var name: String? = "android".takeIf { !BuildConfig.DEBUG && !BuildConfig.APPLICATION_ID.endsWith(".bench") && Build.HARDWARE !in listOf("ranchu", "goldfish", "cutf_cvm") }

    /** Before the first time everybody is told, with a way out, and only then is anything fetched. */
    suspend fun look(tell: () -> Unit) {
        val who = name ?: return; if (!may() || !one.tryLock()) return
        try {
            if (!sp.getBoolean("told", false)) { delay(4_000); if (!may()) return; tell(); sp.edit { putBoolean("told", true) }; delay(20_000) }
            for ((k, v) in due({ sp.getString(it, null) }, store.prefs.email.isNotEmpty(), System.currentTimeMillis())) { if (!may()) return; withContext(Dispatchers.IO) { fetch("$AT$who-$k.json") }; sp.edit { putString(k, v) } }
        } catch (_: IOException) { /* no connection: another time */ } finally { one.unlock() }
    }
    private fun may() = store.prefs.count && store.prefs.started
    private fun fetch(url: String) { val h = URL(url).openConnection() as HttpURLConnection; try { h.connectTimeout = 15_000; h.readTimeout = 15_000; h.useCaches = false; h.setRequestProperty("User-Agent", "Revisitly"); if (h.responseCode !in 200..299) throw IOException("${h.responseCode}"); h.inputStream.use { it.readBytes() } } finally { h.disconnect() } }
    private companion object { const val AT = "https://github.com/vikramma27/revisitly/releases/download/count/" }
}
