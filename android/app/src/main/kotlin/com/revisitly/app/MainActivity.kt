package com.revisitly.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.revisitly.app.core.*
import com.revisitly.app.data.Store
import com.revisitly.app.ui.*
import com.revisitly.app.world.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest

/** Three layers: the world, the paper with its words, and a clear one in front that exists only while something folds. */
class MainActivity : ComponentActivity() {
    private val app get() = application as Revisitly; private lateinit var world: World; private lateinit var view: WorldView; private lateinit var nav: Nav; private var clock: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen(); super.onCreate(savedInstanceState); bars(); app.tick(); splash.setKeepOnScreenCondition { !app.store.ready }
        world = World(app.files.sky); val front = FrontView(this); view = WorldView(this, world, app.files, front); nav = Nav(app, this, world)
        view.printer = Printer { id, size, long, ready -> app.scope.launch { ready(Demo.print(id, size, long) ?: app.looks.print(id, size, long, app.night)) } }; app.looks.onLook = { world.forget(it) }
        setContentView(FrameLayout(this).apply { addView(view); addView(ComposeView(context).apply { setContent { Shell(nav) } }); addView(front) })
        lifecycleScope.launch { snapshotFlow { !onDark() }.collect { WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = it } }
        lifecycleScope.launch { snapshotFlow { app.night }.collect { WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = !it } }
        // Counted when the day, the settings or the sign-in changed, never while nobody looks.
        lifecycleScope.launch { app.store.awaitReady(); snapshotFlow { listOf(app.minute, app.store.prefs.started, app.store.prefs.count, app.store.prefs.email.isEmpty()) }.collect { launch { app.count.look { nav.say("Revisitly counts how many devices use it. Not who you are, and nothing you save.", "Leave me out") { app.store.pref { copy(count = false) }; nav.say("This phone is not counted.") } } } } }
        lifecycleScope.launch { snapshotFlow { app.store.ready && app.store.prefs.started && app.seen && nav.free && app.updates.word != null }.collectLatest { if (it) { delay(4_000); nav.aboutUpdate() } } }
        // Some phones end the app while its owner allows it to install; then it goes on from here.
        if (savedInstanceState == null) lifecycleScope.launch { app.store.awaitReady(); if (app.store.prefs.started && app.updates.wanted()) nav.updates() }
        if (savedInstanceState == null) lifecycleScope.launch { app.store.awaitReady(); if (!app.store.prefs.started) return@launch; delay(9_000); if (app.seen && nav.free) nav.aboutCalls() }
        world.setHour(app.hour, true); world.go("today", true); if (savedInstanceState == null) handle(intent); app.settle()
    }
    /** Dark signs in the system's bars on a bright picture, bright ones on a dark one. The system asks again whenever the window changes. */
    private fun bars() = enableEdgeToEdge(SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { onDark() }, SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { app.night })
    private fun onDark() = if (::nav.isInitialized && (world.covered || nav.reading != null)) app.night || inTheDark(nav.reading?.let { app.store.item(it.id) }) else app.onDark
    override fun onConfigurationChanged(newConfig: Configuration) { super.onConfigurationChanged(newConfig); window.decorView.post { bars() } }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }
    /** From the reminder, the widget and the shortcuts. */
    private fun handle(i: Intent) { val to = i.getStringExtra("go") ?: return; i.removeExtra("go"); lifecycleScope.launch { app.store.awaitReady(); if (!app.store.prefs.started) return@launch; when (to) { "visit" -> { nav.go("today"); nav.visit(app.store.lib.today(System.currentTimeMillis(), Store.zone, app.store.prefs.limit).items.map { it.id }) }; "one" -> { nav.go("today"); app.store.item(i.getStringExtra("id").orEmpty())?.let { nav.visit(listOf(it.id), true) } }; "save" -> nav.save(); "update" -> { nav.go("you"); nav.updates() }; "item" -> { val id = i.getStringExtra("id").orEmpty(); if (app.store.item(id) != null) nav.go("item", id) }; "read" -> app.store.item(i.getStringExtra("id").orEmpty())?.let { nav.open(it) }; "topic" -> nav.go("topic", i.getStringExtra("id").orEmpty()); in setOf("today", "library", "search", "you") -> nav.go(to) } } }
    override fun onStart() { super.onStart(); Reminder.answered(this); app.tick(); world.patience = if (app.saving) 2.0 else 14.0; run(); ContextCompat.registerReceiver(this, set, IntentFilter(Intent.ACTION_TIME_CHANGED).apply { addAction(Intent.ACTION_TIMEZONE_CHANGED) }, ContextCompat.RECEIVER_NOT_EXPORTED) }
    private fun run() { clock?.cancel(); clock = lifecycleScope.launch { while (true) { delay(600_000 - System.currentTimeMillis() % 600_000 + 50); app.tick() } } }
    /** Somebody has set the clock, or has travelled. */
    private val set = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { app.tick(); run() } }
    override fun onStop() { clock?.cancel(); unregisterReceiver(set); app.scope.launch { app.store.flush() }; super.onStop() }
    override fun onResume() { super.onResume(); app.seen = true; view.onResume() }
    /** Whoever leaves is gone at once. Android says onStop only seconds later on a slow phone, and a call in between would be taken for seen. */
    override fun onPause() { app.seen = false; view.onPause(); super.onPause() }
    override fun onDestroy() { if (app.looks.onLook != null) app.looks.onLook = null; super.onDestroy() }
}
