package com.revisitly.app.ui

import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.revisitly.app.Revisitly
import com.revisitly.app.world.Card
import com.revisitly.app.world.World
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class Sheet(val title: String, val onClose: () -> Unit, val body: @Composable ColumnScope.(close: () -> Unit) -> Unit) { var going by mutableStateOf(false); var folding by mutableStateOf(false); var card = Card(0f, 0f, 1f, 1f) }
class Said(val text: String, val way: String?, val undo: (() -> Unit)?)
class Option<T>(val label: String, val value: T, val sign: String = "next", val text: String = "", val bird: Int? = null, val on: Boolean = false, val bad: Boolean = false)

/** What every window of the app can do: show a sheet of paper, ask, say something, make a sound, let a bird fly. */
open class Host(val app: Revisitly, val activity: ComponentActivity, val world: World) {
    val store get() = app.store; val scope get() = app.scope
    val sheets = mutableStateListOf<Sheet>(); var said by mutableStateOf<Said?>(null)
    val still get() = store.prefs.still || app.calm
    fun sheet(title: String, onClose: () -> Unit = {}, body: @Composable ColumnScope.(close: () -> Unit) -> Unit) = Sheet(title, onClose, body).also { sheets += it }
    fun say(text: String, way: String = "Undo", undo: (() -> Unit)? = null) { said = Said(text, way.takeIf { undo != null }, undo) }
    fun play(name: String) = app.sound.play(name)
    fun feel(kind: Int = HapticFeedbackConstants.CLOCK_TICK) { activity.window.decorView.performHapticFeedback(kind) }
    /** Asks for one of several things. null: closed without an answer. */
    suspend fun <T> choose(title: String, options: List<Option<T>>, text: String = ""): T? {
        val got = CompletableDeferred<T?>()
        sheet(title, { got.complete(null) }) { close -> if (text.isNotEmpty()) Quiet(text); Column { options.forEachIndexed { k, o -> Line(o.label, o.text, lead = { if (o.bird != null) BirdSign(o.bird, Pose.SIT, 30.dp) else Sign(o.sign, color = if (o.bad) look.bad else look.ink2) }, tail = if (o.on) ({ Sign("check") }) else null, weight = 580, ink = if (o.bad) look.bad else look.ink, first = k == 0) { got.complete(o.value); close() } } } }
        return got.await()
    }
}

/** The sheets that come up over the page. */
@Composable fun Sheets(host: Host) { host.sheets.forEach { s -> key(s) { OneSheet(host, s) } } }
@Composable private fun OneSheet(host: Host, s: Sheet) {
    val up = remember { Animatable(if (host.still) 1f else 0f) }; var drag by remember { mutableFloatStateOf(0f) }; val l = look; val scope = rememberCoroutineScope()
    val close = { if (!s.going) s.going = true }
    LaunchedEffect(s.going) { if (!s.going) up.animateTo(1f, tween(if (host.still) 1 else 380, easing = CubicBezierEasing(.2f, .8f, .2f, 1f))) else { if (!s.folding) up.animateTo(0f, tween(if (host.still) 1 else 200, easing = FastOutLinearInEasing)); host.sheets -= s; s.onClose() } }
    val words by animateFloatAsState(if (s.folding) 0f else 1f, tween(100), label = "words")
    BackHandler(enabled = host.sheets.lastOrNull() === s) { close() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = up.value * words }.background(Color(0xFF10211F).copy(alpha = .5f)).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close", onClick = close).clearAndSetSemantics { })
        if (s.folding && words == 0f) return@BoxWithConstraints
        Column(Modifier.align(if (wide) Alignment.Center else Alignment.BottomCenter).statusBarsPadding().padding(top = 26.dp).imePadding().widthIn(max = 620.dp).fillMaxWidth()
            .onGloballyPositioned { val b = it.boundsInRoot(); s.card = Card(b.left, b.top, b.width, b.height) }
            .graphicsLayer { translationY = (1 - up.value) * size.height * .8f + drag; rotationX = (1 - up.value) * -22f; cameraDistance = 14f; transformOrigin = TransformOrigin(.5f, 1f) }
            .background(l.paper, CutShape(34.dp)).clickable(remember { MutableInteractionSource() }, null, enabled = false) { }.pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = { if (drag > 90.dp.toPx()) close() else scope.launch { animate(drag, 0f) { v, _ -> drag = v } } }, onDragCancel = { drag = 0f }) { _, d -> drag = maxOf(0f, drag + d) } }
            .semantics { paneTitle = s.title }.graphicsLayer { alpha = words }) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 30.dp, top = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { H(s.title, Modifier.weight(1f), 30f); Round("close", "Close", onClick = close) }
            Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 22.dp).navigationBarsPadding(), Arrangement.spacedBy(18.dp)) { s.body(this, close) }
        }
    }
}

/** A message at the bottom, with a way back. */
@Composable fun BoxScope.Saying(host: Host, above: Boolean) {
    val m = host.said ?: return; val l = look; val a = remember(m) { Animatable(0f) }
    LaunchedEffect(m) { a.animateTo(1f, tween(if (host.still) 1 else 260, easing = LinearOutSlowInEasing)); delay(if (m.undo != null) 6500 else 3600); a.animateTo(0f, tween(220)); if (host.said === m) host.said = null }
    Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(horizontal = 16.dp).padding(bottom = if (above) 84.dp else 24.dp).graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 20.dp.toPx() }.widthIn(max = 560.dp).clip(CutShape(12.dp)).background(l.over).heightIn(min = 52.dp).padding(start = 18.dp, end = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        T(m.text, Modifier.weight(1f, false).padding(vertical = 14.dp), weight = 540, color = l.onOver, height = 1.3f)
        if (m.undo != null && m.way != null) Box(Modifier.tap { m.undo.invoke(); host.feel(); if (host.said === m) host.said = null }.heightIn(min = 48.dp).padding(horizontal = 8.dp), Alignment.Center) { T(m.way, weight = 680, color = l.onOver, under = true) } else Spacer(Modifier.width(8.dp))
    }
}
