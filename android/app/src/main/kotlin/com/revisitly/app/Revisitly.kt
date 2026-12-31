package com.revisitly.app

import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import com.revisitly.app.core.shown
import com.revisitly.app.data.*
import com.revisitly.app.ui.Cover
import com.revisitly.app.ui.Look
import com.revisitly.app.world.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.pow

private val LIGHT = doubleArrayOf(.2126, .7152, .0722); private val DUSK = doubleArrayOf(.03, .11, .14); private val MIST = doubleArrayOf(.99, .97, .94)

/** What lives as long as the app does. Nothing starts before it is asked for. */
class Revisitly : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store by lazy { Store(this, scope).also { s -> s.onChange = { if (sync.on) sync.soon(); Widget.soon(this) } } }
    val sound by lazy { Sound(this, store) }
    val mind by lazy { Mind(this, store, scope) }
    val reader by lazy { Reader() }
    val looks by lazy { Looks(this, store, reader) }
    val sync: Sync by lazy { Sync(this, store) }
    val count by lazy { Count(this, store) }
    val updates by lazy { Updater(this) }
    val files by lazy { loadWorld(this) }

    override fun onCreate() { super.onCreate(); Cover.ready(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks { override fun onActivityStarted(a: Activity) { open++ }; override fun onActivityStopped(a: Activity) { open-- }; override fun onActivityCreated(a: Activity, b: Bundle?) {}; override fun onActivityResumed(a: Activity) {}; override fun onActivityPaused(a: Activity) {}; override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}; override fun onActivityDestroyed(a: Activity) {} }) }
    /** How many windows of the app are open, the one of the share menu too. At none of them nobody is disturbed when a new version takes over. */
    var open = 0; private set
    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) looks.trim() }

    /** Somebody looks at the app right now. */
    var seen by mutableStateOf(false)
    // ---------- the time and its light
    /** Another number every ten minutes while somebody looks, and when the clock or the time zone was changed: what depends on the clock is asked again then. A new day begins at four. */
    var minute by mutableLongStateOf(now()); private set
    /** An hour that is shown whatever the clock says: in the opening scene. */
    var held by mutableStateOf<Double?>(null)
    /** Is the phone itself dark? */
    var dark by mutableStateOf(false)
    /** The person has turned animations off for the whole phone. */
    var calm by mutableStateOf(false); private set
    private fun now() = System.currentTimeMillis() / 600_000 * 10_000 + Store.zone
    fun tick() { minute = now(); dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES; calm = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    /** The phone saves its battery: birds sit down sooner. */
    val saving get() = getSystemService(PowerManager::class.java).isPowerSaveMode
    val hour: Double by derivedStateOf { minute; held ?: when (store.prefs.sky) { "day" -> 10.0; "night" -> 22.0; "system" -> if (dark) 22.0 else 10.0; else -> LocalTime.now().let { it.hour + it.minute / 60.0 } } }
    /** While the day runs on for hours: the hour it has reached. The paper goes with it and turns dark when the sun is down, not before. */
    var passing by mutableStateOf<Double?>(null)
    val night by derivedStateOf { isNight(passing ?: hour) }
    /** The colours of words that stand in the sky: ink or white, whichever reads better at this hour. */
    fun above(l: Look): Look { val ink = if (onDark) Color(0xFFF7FBF9) else Color(0xFF10211F); return l.copy(ink = ink, ink2 = ink.copy(alpha = .92f)) }
    private class Air(val white: Boolean, val veil: Color)
    /** From the date down to the last line. At dusk neither reads well: then a breath of mist or of night lies behind the words. The same as in web/app/scene.js. */
    private val air by derivedStateOf { val s = files.sky.at(passing ?: hour); val a = s["mid"]; val b = s["zenith"]; fun lin(v: Double) = if (v <= .04) v / 12.92 else ((v + .055) / 1.055).pow(2.4)
        val behind = listOf(.62, .2).map { h -> val k = smooth(.12, .78, h); DoubleArray(3) { a[it] + (b[it] - a[it]) * k } }; fun reads(ink: Boolean, veil: DoubleArray, much: Double) = behind.minOf { c -> val l = (0..2).sumOf { lin(c[it] + (veil[it] - c[it]) * much) * LIGHT[it] }; if (ink) (l + .05) / .0635 else 1.05 / (l + .05) }
        val ink = reads(true, MIST, 0.0) > reads(false, DUSK, 0.0); val veil = if (ink) MIST else DUSK; var much = 0.0; while (much < .7 && reads(ink, veil, much) < 4.6) much += .04; Air(!ink, Color(veil[0].toFloat(), veil[1].toFloat(), veil[2].toFloat(), much.toFloat())) }
    val onDark get() = air.white
    val veil get() = air.veil

    /** Once after the start, when the first picture stands: what can wait. */
    fun settle() { scope.launch { store.awaitReady(); launch(Dispatchers.IO) { sound.load() }; store.sweep(); sync.look(); if (sync.on) sync.soon(); mind.brain.goOn(); Reminder.opened(this@Revisitly); Reminder.wake(this@Revisitly, here = true); store.lib.shown.filter { it.kind == "link" }.take(60).forEach { looks.ask(it.id) }; updates.begin() } }
}
