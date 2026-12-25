package com.revisitly.app

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.res.Configuration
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
import kotlin.math.max
import kotlin.math.pow

/** What lives as long as the app does. Nothing starts before it is asked for. */
class Revisitly : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store by lazy { Store(this, scope).also { s -> s.onChange = { if (sync.on) sync.soon(); Widget.soon(this) } } }
    val sound by lazy { Sound(this, store) }
    val mind by lazy { Mind(this, store) }
    val reader by lazy { Reader() }
    val looks by lazy { Looks(this, store, reader) }
    val sync: Sync by lazy { Sync(this, store) }
    val files by lazy { loadWorld(this) }

    override fun onCreate() { super.onCreate(); Cover.ready(this) }
    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) looks.trim() }

    // ---------- the time and its light
    /** Counts every ten minutes while somebody looks: what depends on the clock is asked again then. */
    var minute by mutableLongStateOf(now()); private set
    /** An hour that is shown whatever the clock says: in the opening scene. */
    var held by mutableStateOf<Double?>(null)
    /** Is the phone itself dark? */
    var dark by mutableStateOf(false)
    /** The person has turned animations off for the whole phone. */
    var calm by mutableStateOf(false); private set
    private fun now() = System.currentTimeMillis() / 600_000
    fun tick() { minute = now(); dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES; calm = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    /** The phone saves its battery: birds sit down sooner. */
    val saving get() = getSystemService(PowerManager::class.java).isPowerSaveMode
    val hour: Double by derivedStateOf { minute; held ?: when (store.prefs.sky) { "day" -> 10.0; "night" -> 22.0; "system" -> if (dark) 22.0 else 10.0; else -> LocalTime.now().let { it.hour + it.minute / 60.0 } } }
    val night by derivedStateOf { isNight(hour) }
    /** The colours of words that stand in the sky: ink or white, whichever reads better at this hour. */
    fun above(l: Look): Look { val ink = if (onDark) Color(0xFFF7FBF9) else Color(0xFF10211F); return l.copy(ink = ink, ink2 = ink.copy(alpha = .92f)) }
    val onDark by derivedStateOf { val s = files.sky.at(hour); val a = s["mid"]; val b = s["zenith"]; fun lin(v: Double) = if (v <= .04) v / 12.92 else ((v + .055) / 1.055).pow(2.4)
    val g = (0..2).sumOf { k -> lin(a[k] + (b[k] - a[k]) * .35) * doubleArrayOf(.2126, .7152, .0722)[k] }; 1.05 / (g + .05) * .8 >= max(0.0, (g + .05) / .0635) }

    /** Once after the start, when the first picture stands: what can wait. */
    fun settle() { scope.launch { store.awaitReady(); launch(Dispatchers.IO) { sound.load() }; store.sweep(); sync.look(); if (sync.on) sync.soon(); Reminder.set(this@Revisitly, store.prefs.call); store.lib.shown.filter { it.kind == "link" }.take(60).forEach { looks.ask(it.id) } } }
}
