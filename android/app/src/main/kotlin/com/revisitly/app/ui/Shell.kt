package com.revisitly.app.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.revisitly.app.MainActivity
import com.revisitly.app.Revisitly
import com.revisitly.app.core.*
import com.revisitly.app.world.Seat
import com.revisitly.app.world.World
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged

data class Route(val name: String, val arg: String = "") { val tab get() = when (name) { "topic", "item", "read" -> "library"; else -> name } }
class Visiting(val ids: List<String>, val extra: Boolean)

/** Where the person is, and how they get on and back. */
class Nav(app: Revisitly, val main: MainActivity, world: World) : Host(app, main, world) {
    val stack = mutableStateListOf(Route("today")); val route get() = stack.last(); var visiting by mutableStateOf<Visiting?>(null); var kept by mutableStateOf(""); var order by mutableStateOf("new"); var top by mutableIntStateOf(0)
    fun go(name: String, arg: String = "") {
        val r = Route(name, arg); if (r == route) { if (name in TABS.map { it.first }) top++; return }
        if (name in TABS.map { it.first }) { stack.clear(); if (name != "today") stack += Route("today"); stack += r } else stack += r
    }
    fun back(to: String = "library") { if (stack.size > 1) stack.removeAt(stack.lastIndex) else if (route.name != to) { stack.clear(); stack += Route("today"); if (to != "today") stack += Route(to) } }
    fun visit(ids: List<String>, extra: Boolean = false) { if (visiting == null && ids.isNotEmpty()) visiting = Visiting(ids, extra) }
    companion object { val TABS = listOf("today" to "Today", "library" to "Library", "" to "Save", "search" to "Search", "you" to "You") }
}
val WIDE = compositionLocalOf { false }

@Composable fun Shell(nav: Nav) {
    val p = nav.store.prefs; val night by animateFloatAsState(if (nav.app.night) 1f else 0f, tween(if (nav.still) 1 else 700), label = "night")
    CompositionLocalProvider(LocalLook provides lookAt(night)) { BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp; SideEffect { nav.world.offset = if (wide) .2 else 0.0 }
        CompositionLocalProvider(WIDE provides wide) {
            if (!nav.store.ready) return@CompositionLocalProvider
            if (!p.started) Start(nav) else {
                val aside by animateFloatAsState(if (nav.visiting != null) 1f else 0f, tween(if (nav.still) 1 else 300), label = "aside")
                if (aside < 1f) Pages(nav, aside, wide); if (aside < 1f) Bar(nav, aside, wide); nav.visiting?.let { v -> key(v) { Visit(nav, v) } }
            }
            Sheets(nav); Saying(nav, p.started && nav.visiting == null && !wide)
        }
    } }
}

@Composable private fun Pages(nav: Nav, aside: Float, wide: Boolean) {
    val holder = rememberSaveableStateHolder(); var away by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(nav.stack.size > 1 && nav.sheets.isEmpty() && nav.visiting == null) { flow -> try { flow.collect { away = it.progress }; nav.back(); away = 0f } catch (e: CancellationException) { animate(away, 0f) { v, _ -> away = v } } }
    LaunchedEffect(nav.route, nav.visiting) { if (nav.visiting == null) { nav.world.go(nav.route.name.let { if (it == "read") "item" else it }); if (nav.route.name !in setOf("topic", "item", "search")) nav.world.focus(null) } }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1 - aside; translationY = aside * 40.dp.toPx() }) {
        AnimatedContent(nav.route, Modifier.padding(start = if (wide) 96.dp else 0.dp).then(if (wide) Modifier.width(560.dp) else Modifier.fillMaxWidth()).fillMaxHeight(), { (EnterTransition.None togetherWith if (nav.still) ExitTransition.None else fadeOut(tween(150))).using(SizeTransform(false)) }, label = "page", contentKey = { it }) { r ->
            val come by transition.animateFloat({ tween(if (nav.still) 1 else 460, easing = CubicBezierEasing(.2f, .8f, .2f, 1f)) }, "come") { if (it == EnterExitState.PreEnter) 0f else 1f }
            holder.SaveableStateProvider(r.toString()) { Box(Modifier.graphicsLayer { translationY = away * 90.dp.toPx(); alpha = 1 - away * .35f }) { CompositionLocalProvider(COME provides come, HERE provides (r == nav.route)) { when (r.name) { "today" -> TodayPage(nav); "library" -> LibraryPage(nav); "topic" -> TopicPage(nav, r.arg); "item" -> ItemPage(nav, r.arg); "read" -> ReadPage(nav, r.arg); "search" -> SearchPage(nav); "you" -> YouPage(nav) } } } }
        }
    }
}
/** How far the page has come (0 to 1), and whether it is the one that stays. */
val COME = compositionLocalOf { 1f }
val HERE = compositionLocalOf { true }

/**
 * A page: some sky with words in it, then paper. The paper unfolds from below, the words rise, the camera glides on behind.
 * [perch]: birds that sit on the upper edge of the paper.
 */
@Composable fun PaperPage(nav: Nav, sheet: Color, skyMin: Dp, sky: @Composable ColumnScope.() -> Unit, state: LazyListState = rememberLazyListState(), perch: List<String> = emptyList(), content: LazyListScope.() -> Unit) {
    val l = look; val density = LocalDensity.current; val come = COME.current; val here = HERE.current; val wide = WIDE.current; var skyH by remember { mutableIntStateOf(with(density) { skyMin.roundToPx() }) }; val left = with(density) { if (wide) 96.dp.toPx() else 0f }
    val edge = { if (state.firstVisibleItemIndex == 0) (skyH - state.firstVisibleItemScrollOffset).toFloat() else -1e5f }
    if (here) {
        LaunchedEffect(Unit) { snapshotFlow { if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat() else skyH.toFloat() }.distinctUntilChanged().collect { nav.world.scroll(it); nav.main.covered(it >= skyH) } }
        var width by remember { mutableIntStateOf(0) }; Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width })
        LaunchedEffect(perch, width, wide) { if (width == 0) return@LaunchedEffect; if (perch.isEmpty()) { nav.world.perch(emptyList()); return@LaunchedEffect }
            snapshotFlow { edge() }.distinctUntilChanged().collect { y -> with(density) { val n = minOf(perch.size, 6); val s = (if (wide) 66.dp else 52.dp).toPx(); val w = minOf(width - 70.dp.toPx(), (n - 1) * s * 1.2f + s); nav.world.perch(perch.take(n).mapIndexed { k, id -> Seat(id, left + 24.dp.toPx() + s / 2 + if (n > 1) k * (w - s) / (n - 1) else w * .12f, y + 2.dp.toPx(), s) }) } } }
        LaunchedEffect(nav.top) { if (nav.top > 0) state.animateScrollToItem(0) }
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(); if (d.position.y > edge()) return@awaitEachGesture; val u = waitForUpOrCancellation() ?: return@awaitEachGesture; val id = nav.world.pick(u.position.x + left, u.position.y); if (id != null && nav.store.item(id) != null) nav.go("item", id) else { nav.world.startle(u.position.x + left, u.position.y); nav.play("wings") } } }
            .graphicsLayer { translationY = (1 - come) * size.height * .26f; rotationX = (1 - come) * -30f; cameraDistance = 16f; alpha = minOf(1f, come * 2.6f); transformOrigin = TransformOrigin(.5f, (skyH / size.height).coerceIn(0f, 1f)) }
            .drawBehind { val y = edge(); val c = 38.dp.toPx(); if (y > -c) { drawPath(cutPath(Size(size.width, size.height + 2), c, y), l.paper); drawPath(Path().apply { moveTo(size.width - c, y); lineTo(size.width, y + c); lineTo(size.width - c, y + c); close() }, Brush.linearGradient(listOf(lerp(sheet, Color(0xFF10211F), .28f), lerp(sheet, l.paper, .3f)), Offset(size.width - c, y + c), Offset(size.width - c * .62f, y + c * .62f))) } else drawRect(l.paper) },
            state, PaddingValues(bottom = if (wide) 40.dp else 110.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
            item("sky") { Spacer(Modifier.height(with(density) { skyH.toDp() } + 42.dp)) }; content()
        }
        Column(Modifier.fillMaxWidth().onSizeChanged { skyH = it.height }.graphicsLayer { translationY = -(skyH - edge()).coerceAtMost(skyH * 1.5f) + (1 - come) * 14.dp.toPx(); alpha = come }.heightIn(min = skyMin).statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = if (wide) 34.dp else 14.dp, bottom = 22.dp), content = sky)
    }
}
/** A piece of the paper, with the margins every piece has. */
fun LazyListScope.piece(key: String, top: Dp = 0.dp, side: Dp = 24.dp, body: @Composable ColumnScope.() -> Unit) = item(key) { Column(Modifier.fillMaxWidth().padding(horizontal = side).padding(top = top, bottom = 18.dp), Arrangement.spacedBy(14.dp), content = body) }
@Composable fun screenHeight() = LocalConfiguration.current.screenHeightDp.dp
@Composable fun Tools(nav: Nav, to: String, label: String? = null, sign: String = "more", act: () -> Unit = {}) = Row(Modifier.fillMaxWidth().offset(x = (-12).dp).requiredHeight(48.dp), Arrangement.SpaceBetween) { Round("back", "Back") { nav.back(to) }; if (label != null) Round(sign, label, Modifier.offset(x = 24.dp), onClick = act) }

@Composable private fun BoxScope.Bar(nav: Nav, aside: Float, wide: Boolean) {
    val l = look; val at = Nav.TABS.indexOfFirst { it.first == nav.route.tab }; val mark by animateFloatAsState(maxOf(0, at).toFloat(), if (nav.still) snap() else tween(420, easing = CubicBezierEasing(.2f, .8f, .2f, 1f)), label = "mark")
    val tabs: @Composable (Modifier) -> Unit = { m -> Nav.TABS.forEach { (id, name) -> val on = id.isNotEmpty() && nav.route.tab == id
        Column(m.tap(role = if (id.isEmpty()) Role.Button else Role.Tab, sink = 1.dp) { if (id.isEmpty()) nav.catchIt() else { nav.play("tap"); nav.feel(); nav.go(id) } }.semantics(mergeDescendants = true) { if (id.isNotEmpty()) selected = on }, Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            if (id.isEmpty()) Box(Modifier.size(52.dp, 36.dp).background(l.ink, CutShape(12.dp)), Alignment.Center) { Sign("plus", 26.dp, l.onInk, 2.2f) } else Sign(id, color = if (on) l.ink else l.ink2, thick = if (on) 2.1f else 1.75f)
            T(name, size = 14f, weight = if (on) 680 else 540, color = if (on) l.ink else l.ink2, lines = 1, height = 1.2f) } } }
    if (wide) Box(Modifier.align(Alignment.CenterStart).graphicsLayer { translationX = -aside * size.width }.width(96.dp).fillMaxHeight().background(l.paper).drawBehind { drawRect(l.line, Offset(size.width - 1.dp.toPx(), 0f), Size(1.dp.toPx(), size.height)); val h = 92.dp.toPx(); val y = size.height / 2 - 2.5f * h + (mark + .5f) * h; drawPath(Path().apply { moveTo(0f, y - 11.dp.toPx()); lineTo(9.dp.toPx(), y); lineTo(0f, y + 11.dp.toPx()); close() }, VERMILION) }) { Column(Modifier.align(Alignment.Center)) { tabs(Modifier.size(96.dp, 92.dp)) } }
    else Row(Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = aside * size.height * 1.1f }.fillMaxWidth().background(l.paper).drawBehind { drawRect(l.line, Offset.Zero, Size(size.width, 1.dp.toPx())); val x = size.width / 5 * (mark + .5f); drawPath(Path().apply { moveTo(x - 11.dp.toPx(), 0f); lineTo(x + 11.dp.toPx(), 0f); lineTo(x, 9.dp.toPx()); close() }, VERMILION) }.navigationBarsPadding().height(68.dp)) { tabs(Modifier.weight(1f).fillMaxHeight()) }
}
