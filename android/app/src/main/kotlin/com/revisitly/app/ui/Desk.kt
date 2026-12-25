package com.revisitly.app.ui

import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.revisitly.app.Revisitly
import com.revisitly.app.core.Item
import com.revisitly.app.core.Kinds
import com.revisitly.app.core.Words
import com.revisitly.app.world.Card
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

/** [whole]: the body scrolls by itself, so that something can stay at its foot. */
class Sheet(val title: String, val onClose: () -> Unit, val whole: Boolean = false, val body: @Composable ColumnScope.(close: () -> Unit) -> Unit) { /** Holds the focus as long as no field of the sheet has it, so that no letter reaches what lies behind. */ val rest = FocusRequester(); var going by mutableStateOf(false); var folding by mutableStateOf(false); var card = Card(0.0, 0.0, 1.0, 1.0) }
class Said(val text: String, val way: String?, val undo: (() -> Unit)?) { /** [asked]: when it was to be said; [at]: when it was shown, after the one before it. */ val asked = System.currentTimeMillis(); var at = 0L; val held get() = at + (if (undo != null) 2600 else 900) - System.currentTimeMillis() }
class Option<T>(val label: String, val value: T, val sign: String = "next", val text: String = "", val bird: Int? = null, val on: Boolean = false, val bad: Boolean = false)

/** What every window of the app can do: show a sheet of paper, ask, say something, make a sound, let a bird fly. */
open class Desk(val app: Revisitly, val activity: ComponentActivity) {
    val store get() = app.store; val scope get() = app.scope; val looks get() = app.looks
    val sheets = mutableStateListOf<Sheet>(); var said by mutableStateOf<Said?>(null); var reading by mutableStateOf<Reading?>(null)
    val still get() = store.prefs.still || app.calm
    fun sheet(title: String, onClose: () -> Unit = {}, whole: Boolean = false, body: @Composable ColumnScope.(close: () -> Unit) -> Unit) = Sheet(title, onClose, whole, body).also { sheets += it }
    private val next = ArrayDeque<Said>(); private var turn: Job? = null
    /** Says something for a few seconds. What can still be undone or taken up again is not pushed away by the next message: that one waits until the first could be read. */
    fun say(text: String, way: String = "Undo", undo: (() -> Unit)? = null) { next += Said(text, way.takeIf { undo != null }, undo); if (next.size == 1) said?.held.let { if (it == null || it <= 0) follow() else later(it) } }
    private fun follow() { val m = next.removeFirstOrNull() ?: return; m.at = System.currentTimeMillis(); said = m; if (next.isNotEmpty()) later(maxOf(400, m.held)) }
    private fun later(ms: Long) { turn?.cancel(); turn = scope.launch { delay(ms); follow() } }
    /** The way back was taken: what comes after it need not wait. */
    fun took(m: Said) { if (said === m) said = null; feel(); m.undo?.invoke(); if (said == null) { turn?.cancel(); follow() } }
    /** A message goes when the page changes, unless it was said just now; one that waits its turn since a moment ago comes then. */
    fun hush() { val now = System.currentTimeMillis(); if (now - (said ?: return).at < 700) return; said = null; turn?.cancel(); next.removeAll { now - it.asked >= 700 }; follow() }
    fun play(name: String) = app.sound.play(name)
    fun feel(kind: Int = HapticFeedbackConstants.CLOCK_TICK) { activity.window.decorView.performHapticFeedback(kind) }
    fun open(i: Item, where: String = "") { hush(); if (i.kind == "link" && i.opened == 0L) store.edit(i.id) { copy(opened = System.currentTimeMillis()) }; reading = Reading(i.id, where) }
    /** Something lies over the whole window: nothing behind it needs to be drawn. */
    open fun covered(on: Boolean) {}
    /** The sheet folds into the bird of what was just saved, and flies off. [after]: when it is on its way. */
    open fun fly(s: Sheet, id: String, away: Boolean, after: () -> Unit) { play("fold"); s.going = true; after() }
    /** Asks for one of several things. null: closed without an answer. */
    suspend fun <T> choose(title: String, options: List<Option<T>>, text: String = ""): T? {
        val got = CompletableDeferred<T?>()
        sheet(title, { got.complete(null) }) { close -> if (text.isNotEmpty()) Quiet(text); Column(Modifier.wide()) { options.forEachIndexed { k, o -> Line(o.label, o.text, k, lead = { if (o.bird != null) BirdSign(o.bird, Pose.SIT, 30.dp) else Sign(o.sign, color = if (o.bad) look.bad else look.ink2) }, tail = if (o.on) ({ Sign("check") }) else null, weight = 600, ink = if (o.bad) look.bad else look.ink) { got.complete(o.value); close() } } } }
        return got.await()
    }
}
/** Reaches out to both edges of the paper, over the margin of 24 dp. */
fun Modifier.wide(side: Dp = 24.dp) = layout { m, c -> val s = side.roundToPx(); val p = m.measure(c.copy(minWidth = if (c.hasFixedWidth) c.maxWidth + 2 * s else 0, maxWidth = if (c.hasBoundedWidth) c.maxWidth + 2 * s else c.maxWidth)); layout(p.width - 2 * s, p.height) { p.place(-s, 0) } }

/** In one line what kind of thing it is, from whom, and how long. */
fun Desk.factsOf(i: Item): String { val known = looks.known[i.id]; return listOfNotNull(if (i.kind == "note") null else if (i.url.isNotEmpty()) Kinds.placeOf(i.url).ifEmpty { Words.site(i.url) } else Kinds.NAMES[Kinds.sort(i)]!!.first.replaceFirstChar { it.uppercase() }, i.by.ifEmpty { null }, known?.pages?.takeIf { it > 0 }?.let { count(it, "page") }, known?.secs?.takeIf { it > 0 }?.let { Kinds.clockOf(it) }, known?.rows?.takeIf { it > 0 }?.let { count(it, "row") }, if ((known?.secs ?: 0.0) == 0.0 && (known?.pages ?: 0) == 0 && i.mins > 1) "about ${i.mins} minutes" else null).joinToString(" · ") }

/** How many pixels a cover of this size is drawn with. */
@Composable fun coverSize(size: Dp) = with(LocalDensity.current) { min(size.toPx(), size.value * 2.2f).roundToInt() }
/** The cover of a thing. It is drawn beside the screen and again when more is known. [bare]: its title stands beside it. */
@Composable fun Cover(desk: Desk, i: Item, size: Dp, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop, align: Alignment = Alignment.TopCenter, bare: Boolean = false, least: Double = 0.0) {
    val px = coverSize(size); val known = desk.looks.known[i.id]; val paper = desk.store.lib.topics[i.topic]?.paper ?: 7
    val b by produceState(desk.looks.ready(i, px, bare, least)?.asImageBitmap(), i.id, i.title, i.log.size, known, paper, px, bare, least) { value = desk.looks.cover(i, px, bare, least).asImageBitmap() }
    val sheet = SHEETS[paper and 7]; val got = b; if (got != null) Image(got, null, modifier.clearAndSetSemantics { }, align, scale) else Box(modifier.background(sheet))
}

/** The folded upper edge of a sheet that comes up. */
val PEAK = GenericShape { s, _ -> val h = minOf(s.width / 412f, s.height / 340f); moveTo(0f, 18 * h); for ((x, y) in listOf(.16f to 6f, .27f to 15f, .44f to 9f, .66f to 0f, .81f to 12f, 1f to 5f)) lineTo(s.width * x, y * h); lineTo(s.width, s.height); lineTo(0f, s.height); close() }
/** The keyboard leaves so little of the window that there is room only for what is written, where it goes and the button. */
@Composable fun tight(): Boolean { val d = LocalDensity.current; val keys = WindowInsets.ime; val high = LocalWindowInfo.current.containerSize.height; return remember(d, high) { derivedStateOf { val k = keys.getBottom(d); k > 0 && with(d) { (high - k).toDp() } < 340.dp } }.value }
/** The sheets that come up over the page. */
@Composable fun Sheets(desk: Desk) { desk.sheets.forEach { s -> key(s) { OneSheet(desk, s) } } }
@OptIn(ExperimentalLayoutApi::class) @Composable private fun OneSheet(desk: Desk, s: Sheet) {
    val up = remember { Animatable(if (desk.still) 1f else 0f) }; var drag by remember { mutableFloatStateOf(0f) }; val l = look; val scope = rememberCoroutineScope()
    val close = { if (!s.going) s.going = true }
    LaunchedEffect(s.going) { if (!s.going) up.animateTo(1f, tween(if (desk.still) 1 else 400, easing = OUT)) else { if (!s.folding) up.animateTo(0f, tween(if (desk.still) 1 else 220, easing = FastOutLinearInEasing)); desk.sheets -= s; s.onClose() } }
    BackHandler(enabled = desk.sheets.lastOrNull() === s) { close() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val low = maxWidth > maxHeight && maxHeight < 480.dp; val wide = maxWidth >= 840.dp && !low; val typing = tight()
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (s.folding) 0f else up.value }.background(Color(0xFF10211F).copy(alpha = .46f)).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close", onClick = close).clearAndSetSemantics { })
        if (s.folding) return@BoxWithConstraints
        Column(Modifier.align(if (wide) Alignment.Center else Alignment.BottomCenter).statusBarsPadding().sides().padding(top = if (typing) 0.dp else if (low) 6.dp else 20.dp).imePadding().widthIn(max = if (low && s.whole) 780.dp else 620.dp).fillMaxWidth()
            .onGloballyPositioned { val b = it.boundsInRoot(); s.card = Card(b.left.toDouble(), b.top.toDouble(), b.width.toDouble(), b.height.toDouble()) }
            .graphicsLayer { translationY = (1 - up.value) * size.height * .7f + drag; rotationX = (1 - up.value) * -24f; far(); transformOrigin = TransformOrigin(.5f, 1f) }
            .focusRequester(s.rest).focusTarget().clip(PEAK).background(l.paper).drawBehind { drawRect(Brush.verticalGradient(listOf((if (l.lamp) Color(0xFF96CDCD) else Color(0xFF143438)).copy(alpha = .08f), Color.Transparent), 0f, 90.dp.toPx())) }.clickable(remember { MutableInteractionSource() }, null, enabled = false) { }
            .pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = { if (drag > 90.dp.toPx()) close() else scope.launch { animate(drag, 0f) { v, _ -> drag = v } } }, onDragCancel = { drag = 0f }) { _, d -> drag = maxOf(0f, drag + d) } }.semantics { paneTitle = s.title }) {
            if (!typing || !s.whole) Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 14.dp, top = if (low) 12.dp else 22.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { H(s.title, Modifier.weight(1f), if (low) 24f else 31f); Round("close", "Close", onClick = close) } else Spacer(Modifier.height(if (low) 10.dp else 16.dp))
            if (s.whole) CompositionLocalProvider(ROOM provides ROOM.current.copy(low = low)) { s.body(this, close) } else Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 22.dp).navigationBarsPadding(), Arrangement.spacedBy(20.dp)) { s.body(this, close) }
        }
    }
}
val OUT = CubicBezierEasing(.2f, .8f, .2f, 1f)

/** What stands at the foot of the window: a message with a way back, and below it, as long as it lasts, that the phone has no room. */
@Composable fun BoxScope.Saying(desk: Desk, above: Boolean) = Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(horizontal = 16.dp).padding(bottom = if (above) 84.dp else 24.dp).widthIn(max = 560.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) { desk.said?.let { Message(desk, it) }; Unkept(desk) }
@Composable private fun Message(desk: Desk, m: Said) { val l = look; val a = remember(m) { Animatable(0f) }; val slow = LocalAccessibilityManager.current
    LaunchedEffect(m) { a.animateTo(1f, tween(if (desk.still) 1 else 260, easing = LinearOutSlowInEasing)); val ms = if (m.undo != null) 8500L else if (m.text.length > 80) 9000L else 3600L; delay(slow?.calculateRecommendedTimeoutMillis(ms, containsText = true, containsControls = m.undo != null) ?: ms); a.animateTo(0f, tween(220)); if (desk.said === m) desk.said = null }
    Row(Modifier.graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 20.dp.toPx() }.clip(CutShape(12.dp)).background(l.over).heightIn(min = 52.dp).padding(start = 18.dp, end = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        T(m.text, Modifier.weight(1f, false).padding(vertical = 14.dp), weight = 540, color = l.onOver, height = 1.3f)
        if (m.undo != null && m.way != null) Box(Modifier.tap { desk.took(m) }.heightIn(min = 48.dp).padding(horizontal = 8.dp), Alignment.Center) { T(m.way, weight = 680, color = l.onOver, under = true) } else Spacer(Modifier.width(8.dp))
    }
}
/** Stays until everything is written down again. Not over a sheet, a visit or a page that is read: there it would lie on buttons. */
@Composable private fun Unkept(desk: Desk) { val on = desk.store.broken; var was by remember { mutableStateOf(false) }; LaunchedEffect(on) { if (was && !on) desk.say("There is room again. Everything is kept."); was = on }
    if (!on || desk.sheets.isNotEmpty() || desk.reading != null || (desk as? Nav)?.visiting != null) return
    val a = remember { Animatable(if (desk.still) 1f else 0f) }; val ink = Color(0xFF10211F); LaunchedEffect(Unit) { a.animateTo(1f, tween(300, easing = OUT)) }
    Column(Modifier.fillMaxWidth().graphicsLayer { scaleY = a.value; transformOrigin = TransformOrigin(.5f, 1f) }.clip(CutShape(12.dp)).background(VERMILION).tap(sink = 1.dp) { desk.makeRoom() }.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive }.padding(18.dp, 11.dp)) { T("Not kept yet", weight = 700, color = ink, height = 1.25f); T("The phone has no room left. What to do?", size = 15.5f, weight = 520, color = ink, height = 1.3f) }
}
private fun Desk.makeRoom() { hush(); sheet("What to do") { close -> T("Your newest changes are here as long as the app is open, but the phone has no room to keep them. Take everything with you as one archive, or make room.")
    Btn("Take everything with you", Modifier.fillMaxWidth(), Kind.MAIN) { close(); (this@makeRoom as? Nav)?.go("you") }; Btn("Try again", Modifier.fillMaxWidth()) { close(); scope.launch { store.flush(); if (store.broken) say("There is still no room.") } }
    Quiet("Large videos and recordings take the most room. Deleted things leave it after 30 days, or at once with “Empty it now” under You, Recently deleted.") } } // no message lies over its buttons
