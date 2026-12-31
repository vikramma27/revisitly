package com.revisitly.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import android.os.Build
import com.revisitly.app.BuildConfig
import com.revisitly.app.Updater
import com.revisitly.app.Updater.State
import kotlinx.coroutines.launch
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun whenLooked(at: Long): String { val t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()); val h = DateTimeFormatter.ofPattern("H:mm").format(t); return if (t.toLocalDate() == LocalDate.now()) "today at $h" else "on " + DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH).format(t) }
/** What stands under "Updates" on the page You. */
fun Updater.line(): String = when (state) { State.LOOKING -> "Looking …"; State.COMING -> "On its way, ${(share * 100).toInt()} %"; State.CHECKING -> "Checking every byte …"; State.INSTALLING -> "Installing …"; State.REST -> newer?.let { "${it.version} is " + if (here) "ready to install" else "here" } ?: "You have ${BuildConfig.VERSION_NAME}" + if (self) ". New ones install themselves." else "" }

/** One thing about versions that is worth knowing now. */
fun Nav.aboutUpdate() { val u = app.updates; val w = u.word ?: return; val v = u.newer?.version; u.said(); when (w) {
    Updater.Word.HERE -> say("Revisitly $v is here.", "Look") { updates() }
    Updater.Word.READY -> say("Revisitly $v is ready to install.", "Install") { updates(); u.now() }
    Updater.Word.DONE -> if (u.latest?.code == Updater.MINE && u.latest?.news?.isNotEmpty() == true) say("Revisitly is now ${BuildConfig.VERSION_NAME}.", "What is new") { news() } else say("Revisitly is now ${BuildConfig.VERSION_NAME}. Everything you saved is still here.")
} }
private fun Nav.news() { val r = app.updates.latest ?: return; sheet("New in ${r.version}") { News(r.news) } }
@Composable private fun News(l: List<String>) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { l.forEach { n -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Sign("next", color = DYE.current, size = 18.dp); T(n, Modifier.weight(1f)) } } }

/** Which version runs here, whether there is a newer one, and how much of it happens without a question. */
fun Nav.updates() { if (sheets.any { it.title == "Updates" }) return; val nav = this; val u = app.updates; sheet("Updates") { close ->
    val seen = app.seen; val may = remember(seen) { u.may() }; val r = u.newer; val metered = remember(seen, r) { u.metered }; var self by remember { mutableStateOf(false) }
    // Back from Android's settings, and it was allowed there: what was wanted goes on.
    LaunchedEffect(seen) { if (seen) { u.back(); if (u.wanted()) { u.forgo(); if (u.newer != null && !u.self) u.now() } } }
    if (r != null) { T("Revisitly ${r.version} is here.", size = 25f, weight = 620, cut = true, height = 1.15f) } else T("You have ${BuildConfig.VERSION_NAME}.", weight = 640)
    if (u.why.isNotEmpty() && !u.busy) T(u.why, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = look.bad)
    when (u.state) {
        State.COMING, State.CHECKING -> { Coming(u); if (u.state == State.COMING) Btn("Stop", kind = Kind.TEXT) { u.stop() } }
        State.INSTALLING -> T("The new version unfolds. Revisitly closes for a moment; then open it again. Everything you saved stays.", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, weight = 560)
        State.LOOKING -> Quiet("Looking …")
        State.REST -> if (r != null) {
            if (!may) { T("Android asks once whether Revisitly may install its own new versions. Switch that on, then come back."); Btn("Allow it", Modifier.fillMaxWidth(), Kind.MAIN) { u.ask(activity) } }
            else Btn(if (u.here) "Install it" else if (metered) "Update now, ${r.large} of mobile data" else "Update now", Modifier.fillMaxWidth(), Kind.MAIN) { feel(); u.now() }
            Quiet((if (u.here) "It is on this phone and checked." else "${r.large}, from our page on GitHub.") + " Your library, your files and your settings stay as they are.")
        } else {
            Quiet(if (u.tooOld) "There is a newer version, but this phone's Android is too old for it. Yours goes on working." else if (u.looked > 0) "This is the newest version. Looked ${whenLooked(u.looked)}." else "It was not looked for a newer one yet.")
            Btn("Look now", Modifier.fillMaxWidth(), sign = "sync") { scope.launch { u.look(true) } }
        }
    }
    if (r != null && r.news.isNotEmpty()) { Section("What is new"); News(r.news) }
    Column(Modifier.wide()) {
        Set("eye", "Look for updates by itself", "Once a day", 0, u.look) { u.lookBySelf(!u.look) }
        Set("down", "Install them by itself", if (Build.VERSION.SDK_INT >= 31) "While you are not using the app" else "It fetches them. Your Android then asks you each time.", 1, u.self) { val on = !u.self; u.installBySelf(on); self = on && !may }
        if (u.self) Set("link", "Over mobile data too", "About 20 MB each time. Otherwise only over Wi-Fi", 2, u.mobile) { u.overMobile(!u.mobile) }
        if (r == null && u.latest?.code == Updater.MINE) { if (u.latest?.news?.isNotEmpty() == true) Set("star", "What is new in ${BuildConfig.VERSION_NAME}", null, 3) { news() }
            Set("sync", "Install this version again", "If something seems broken. Your library stays.", 4) { if (!may) self = true else u.now(again = true) } }
    }
    if (self && !may) { T("For that Android has to allow it once.", weight = 560); Btn("Allow it", Modifier.fillMaxWidth(), Kind.MAIN) { u.ask(activity) } }
    Quiet("If you ever remove Revisitly, Android offers to keep its data. Say yes, and everything is there when you install it again. To be sure, take everything with you first."); Btn("Take everything with you", kind = Kind.TEXT, sign = "up") { close(); nav.go("you"); say("It is on this page, under “Your library”.") }
} }
/** A strip of paper that folds up from the left as the new version arrives. */
@Composable private fun Coming(u: Updater) { val l = look; val dye = DYE.current; val share = if (u.state == State.CHECKING) 1f else u.share
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(Modifier.fillMaxWidth().height(26.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo(share, 0f..1f); contentDescription = "The new version arrives" }) { val n = 16; val w = size.width / n; val h = size.height
            for (k in 0 until n) { val x = k * w; val up = k % 2 == 0; val a = if (up) h * .28f else 0f; val b = if (up) 0f else h * .28f; val path = Path().apply { moveTo(x, a); lineTo(x + w, b); lineTo(x + w, b + h * .72f); lineTo(x, a + h * .72f); close() }; val full = (share * n - k).coerceIn(0f, 1f); drawPath(path, l.ink.copy(alpha = if (up) .10f else .16f)); if (full > 0) drawPath(path, dye.copy(alpha = full * if (up) .82f else 1f)) } }
        T(if (u.state == State.CHECKING) "Checking every byte …" else "On its way, ${(share * 100).toInt()} %", weight = 560) } }
