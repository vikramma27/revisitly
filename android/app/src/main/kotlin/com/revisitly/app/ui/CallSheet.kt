package com.revisitly.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.revisitly.app.Reminder
import com.revisitly.app.core.Calls
import kotlinx.coroutines.launch

/** Asks Android whether the app may show notifications, where that is not settled yet. The answer comes at once if it is. */
@Composable fun rememberAsk(desk: Desk): ((Boolean) -> Unit) -> Unit { var then by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }; val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { then?.invoke(Reminder.allowed(desk.app)) }
    return { f -> if (Reminder.mustAsk(desk.app)) { then = f; ask.launch(Manifest.permission.POST_NOTIFICATIONS) } else f(Reminder.allowed(desk.app)) } }
private fun Desk.phone(action: String, own: Boolean = false) { val i = Intent(action); if (own) i.data = Uri.fromParts("package", app.packageName, null) else i.putExtra(Settings.EXTRA_APP_PACKAGE, app.packageName); runCatching { activity.startActivity(i) }.onFailure { runCatching { activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.packageName, null))) } } }

/** Nothing lies over the page, so something may be said. */
val Nav.free get() = route.name == "today" && sheets.isEmpty() && visiting == null && reading == null
/** One thing about the calls that is worth knowing when the app is opened. */
fun Nav.aboutCalls() { when (Reminder.word(app)) {
    Reminder.Word.BLOCKED -> say("Your reminders are set, but this phone does not allow them yet.", "Look") { calls() }
    Reminder.Word.HELD -> say("This phone held back a reminder.", "What helps") { calls(held = true) }
    Reminder.Word.DAILY -> say("Reminders can come every day now, also when nothing came back.", "Yes, please") { store.pref { copy(quiet = true) }; say("On quiet days it calls with one thing you saved.") }
    Reminder.Word.NONE -> say("Shall Revisitly remind you once a day?", "Choose a time") { calls() }
    null -> {}
} }

/** When, on which days, and with what it calls. What is chosen counts at once, so that nothing has to be saved; only the first time there is a button. */
fun Nav.calls(held: Boolean = false) { val nav = this; sheet("Daily reminders") { close ->
    val p = store.prefs; val c = p.calls; val scope = rememberCoroutineScope(); val ask = rememberAsk(nav); var first by remember { mutableIntStateOf(if (p.call < 0) 480 else p.call) }; var free by remember { mutableStateOf(false) }; var weekend by remember { mutableStateOf(false) }
    val seen = app.seen; val may = remember(seen, free) { Reminder.allowed(app) }; val exact = remember(seen) { Reminder.exact(app) }
    fun keep(f: com.revisitly.app.data.Prefs.() -> com.revisitly.app.data.Prefs) { store.pref(f); if (store.prefs.call >= 0) Reminder.changed(app) }
    val two = p.weekend >= 0 && p.days and 96 != 0; if (weekend && !two) weekend = false; val at = if (weekend) p.weekend else if (c.on) p.call else first
    if (c.on && !may) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { T("This phone does not let Revisitly show anything yet.", weight = 620, color = look.bad); Btn("Allow it", Modifier.fillMaxWidth(), Kind.MAIN) { if (Reminder.mustAsk(app)) ask { ok -> free = !free; if (!ok) phone(Settings.ACTION_APP_NOTIFICATION_SETTINGS) } else phone(Settings.ACTION_APP_NOTIFICATION_SETTINGS) } }
    if (held) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { T("Some phones put apps to sleep to save the battery, and a sleeping app cannot call. Open the settings of the app, then Battery, and choose “Unrestricted”."); Btn("Open the settings", Modifier.fillMaxWidth(), Kind.MAIN) { phone(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, own = true) } }
    if (two && c.on) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("On weekdays", !weekend) { weekend = false }; Chip("At weekends", weekend) { weekend = true } }
    Box(Modifier.wide().fillMaxWidth().height(230.dp).background(skyOf(nav, at / 60.0)).clipToBounds()) { Dial(nav, at, Modifier.fillMaxSize()) { n -> first = n; if (c.on) keep { if (weekend) copy(weekend = n) else copy(call = n) } } }
    if (!c.on) { Quiet("Once a day, with what came back or with one thing you saved."); Btn("Remind me at ${clock(first)}", Modifier.fillMaxWidth(), Kind.MAIN) { ask { ok -> free = !free; keep { copy(call = first, days = if (days and 127 == 0) 127 else days) }; feel(); if (ok) say("It calls every day at ${clock(first)}.") } } }
    else {
        T(c.words() + ".", weight = 640)
        // All seven in one row, on the narrowest phone too; with large letters they become shorter, not more rows.
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) { val l = look; val brief = LocalDensity.current.fontScale > 1.15f; Calls.NAMES.forEachIndexed { n, name -> val on = c.has(n)
            Box(Modifier.weight(1f).heightIn(min = 48.dp).tap(role = Role.Checkbox) { day(n) { keep(it) } }.semantics { contentDescription = name; toggleableState = if (on) ToggleableState.On else ToggleableState.Off }.background(if (on) l.ink else l.ink.copy(alpha = .08f), CutShape(9.dp)), Alignment.Center) { T(name.take(if (brief) 1 else 3), Modifier.clearAndSetSemantics {}, 16f, 580, if (on) l.onInk else l.ink) } } }
        Column(Modifier.wide()) {
            Set("sun", "Another hour at weekends", if (p.weekend >= 0) "At ${clock(p.weekend)}" else "Saturday and Sunday", 0, p.weekend >= 0) { val on = p.weekend < 0; keep { if (on) copy(weekend = minOf(call + 120, 1380).coerceAtLeast(600), days = days or 96) else copy(weekend = -1) }; weekend = on }
            Set("note", "On quiet days too", "One thing you saved, when nothing came back", 1, p.quiet) { keep { copy(quiet = !quiet) } }
            Set("star", "Once more in the evening", "Only if something is still waiting", 2, p.again) { keep { copy(again = !again) } }
            if (!exact) Set("clock", "To the minute", "Now it comes within ten minutes, or within the hour while the phone sleeps", 3) { phone(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, own = true) }
            Set("sound", "Sound and look", "In the settings of the phone", 4) { phone(Settings.ACTION_APP_NOTIFICATION_SETTINGS) }
        }
        Btn("Show me one now", Modifier.fillMaxWidth(), sign = "bell") { ask { ok -> free = !free; if (ok) scope.launch { Reminder.sample(app) } else phone(Settings.ACTION_APP_NOTIFICATION_SETTINGS) } }
        Btn("No reminders", kind = Kind.TEXT) { store.pref { copy(call = -1) }; Reminder.changed(app); close(); say("It does not call any more.") }
    }
} }
/** A day is switched on or off. The last one stays: for none at all there is a button of its own. */
private fun Nav.day(n: Int, keep: (com.revisitly.app.data.Prefs.() -> com.revisitly.app.data.Prefs) -> Unit) { val left = store.prefs.days xor (1 shl n); if (left and 127 == 0) say("One day has to stay. “No reminders” switches all of them off.") else { feel(); keep { copy(days = left) } } }
