package com.revisitly.app.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import com.revisitly.app.core.shownTopics
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.revisitly.app.Reminder
import com.revisitly.app.core.Item
import com.revisitly.app.core.newId
import com.revisitly.app.data.Aside
import com.revisitly.app.data.Known
import com.revisitly.app.data.Pick
import com.revisitly.app.world.*
import kotlinx.coroutines.*
import java.io.IOException
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Nine things as anybody saves them. Only their covers exist, and only during the first minute. */
object Demo {
    private class One(val item: Item, val known: Known, val paper: Int); private fun one(k: Int, kind: String, title: String, paper: Int, known: Known = Known(), url: String = "", file: String = "") = One(Item("demo$k", 0, "", kind = kind, title = title, url = url, file = file), known, paper)
    private val all by lazy { listOf(one(0, "link", "How to fold a crane", 0, Known(secs = 754.0), url = "https://youtu.be/xxxxxxxxxxx"), one(1, "file", "Budget", 3, Known(grid = listOf(listOf("Month", "Rent", "Food"), listOf("January", "840", "312"), listOf("February", "840", "298"), listOf("March", "855", "340"), listOf("April", "855", "305"), listOf("May", "855", "321"), listOf("June", "855", "290"), listOf("July", "870", "333"))), file = "budget.xlsx"),
        one(2, "note", "Water the lemon tree less in winter", 1), one(3, "file", "The manual", 4, Known(pages = 24, lines = listOf("Before you begin, read all of it once.", "Keep it near the machine, not in a drawer.", "Most trouble starts with a dry bearing.", "Listen: a good machine has one voice.")), file = "manual.pdf"),
        one(4, "file", "Grandmother explains the dough", 5, Known(secs = 212.0, wave = List(48) { (60 + 150 * abs(sin(it * .5) * cos(it * .17))).toInt() }), file = "voice.m4a"), one(5, "file", "Hills", 2, file = "hills.jpg"), one(6, "link", "Why we forget, and what to do about it", 6, url = "https://example.org"), one(7, "file", "Ten minutes on tides", 7, Known(ratio = 1.5), file = "talk.pptx"), one(8, "note", "Ser is what it is. Estar is how it is now.", 0)) }
    val papers get() = all.map { it.item.id to it.paper }
    suspend fun print(id: String, size: Int, long: Double): Bitmap? = if (!id.startsWith("demo")) null else withContext(Dispatchers.Default) { all.find { it.item.id == id }?.let { d -> Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { Cover.paint(android.graphics.Canvas(it), size.toDouble(), d.item, d.known, null, d.paper, long == 0.0) } } }
}
private enum class Act { DARK, KEEP, LOST, RISE, BACK, FIRST, FLYING, TOMORROW, HOUR, ACCOUNT }

/** The first minute. Night: things that were saved fall and are lost. Dawn: they fold, rise and come back. Then the first bird, the hour of the call, and that is all. */
@Composable fun Start(nav: Nav) {
    val world = nav.world; val app = nav.app; var act by rememberSaveable { mutableStateOf(Act.DARK) }; val scope = rememberCoroutineScope(); val opening = remember { Opening(world, Demo.papers) }; var next by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }; val sky = lookAt(1f)
    val end: () -> Unit = { opening.end(); app.held = null; nav.store.pref { copy(started = true) } }
    /** Whoever skips the story is still asked for the hour: without it nothing would ever call. */
    var skipped by remember { mutableStateOf(false) }; val toHour: () -> Unit = { skipped = true; opening.end(); world.go("start", speed = 1.2); act = Act.HOUR }
    suspend fun beat(ms: Long) { val d = CompletableDeferred<Unit>(); next = d; withTimeoutOrNull(if (nav.still) ms * 2 / 3 else ms) { d.await() }; next = null }
    LaunchedEffect(skipped) { if (skipped) return@LaunchedEffect; if (act > Act.LOST) { world.go(if (act == Act.FIRST) "today" else "start", true); return@LaunchedEffect }; act = Act.DARK; app.held = 3.4; world.setHour(3.4, true); world.go("start", true); if (!nav.still) opening.night(); delay(500); act = Act.KEEP; beat(3200); act = Act.LOST; beat(3300); act = Act.RISE; app.held = 6.7; nav.play("open"); if (!nav.still) { opening.dawn(); launch { delay(1300); nav.play("wings") } }; delay(if (nav.still) 100 else 1000); act = Act.BACK }
    DisposableEffect(Unit) { onDispose { opening.end(); app.held = null } }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { next?.complete(Unit) } }) {
        AnimatedContent(act, transitionSpec = { fadeIn(tween(if (nav.still) 1 else 420, 120)) togetherWith fadeOut(tween(if (nav.still) 1 else 260)) }, label = "act") { a -> CompositionLocalProvider(LocalLook provides if (a == Act.FIRST) lookAt(0f) else sky) {
            when (a) { Act.DARK, Act.RISE, Act.FLYING -> Spacer(Modifier.fillMaxSize())
                Act.KEEP -> Told { Say("You save things to keep them."); Btn("Skip", kind = Kind.TEXT, onClick = toHour) }
                Act.LOST -> Told { Say("And never see them again."); Btn("Skip", kind = Kind.TEXT, onClick = toHour) }
                Act.BACK -> Told { Say("Here, everything ", "comes back."); Lead("Whatever you save folds into a paper bird, flies off, and returns just before you would forget it."); Spacer(Modifier.height(4.dp)); Btn("Let one fly", Modifier.widthIn(min = 220.dp), Kind.MAIN, dye = VERMILION) { nav.play("tap"); world.go("today", speed = 1.5); act = Act.FIRST }; Btn("I know my way around", kind = Kind.TEXT, onClick = toHour) }
                Act.FIRST -> First(nav, { world.go("start", speed = 1.2); act = Act.HOUR }) { text, d, card -> act = Act.FLYING; scope.launch { val t = nav.store.lib.shownTopics.firstOrNull() ?: nav.store.addTopic("My first topic", 0); val i = try { nav.keep(text, d, "", if (d != null) text else "", t.id) } catch (e: IOException) { nav.say("The phone has no room for this file."); act = Act.FIRST; return@launch }; world.setBirds(world.flock.birds.map { BirdOf(it.id, it.paper, 1.0, it.group) } + BirdOf(i.id, t.paper, 1.0, 0)); val fly = launch { world.fold(card, i.id, How.SOAR) { nav.creasing(it) } }; withTimeoutOrNull(2700) { fly.join() }; delay(250); nav.play("clear"); world.go("start", speed = 1.2); act = Act.TOMORROW } }
                Act.TOMORROW -> Told { Say("It will be back ", "tomorrow."); Lead("Then you say how well you remembered. The better you did, the farther it may fly: over the next ridge, to next week, next month, next season."); Spacer(Modifier.height(4.dp)); Btn("Good", Modifier.widthIn(min = 220.dp), Kind.MAIN, dye = VERMILION) { act = Act.HOUR } }
                Act.HOUR -> Hour(nav) { scope.launch { app.held = null; app.sync.look(); if (app.sync.possible) act = Act.ACCOUNT else end() } }
                Act.ACCOUNT -> Told { Say("One library on ", "all your devices?"); Lead("It is kept in a hidden folder of your own Google Drive. Nobody else can see it, we neither."); Spacer(Modifier.height(4.dp)); Btn("Continue with Google", Modifier.widthIn(min = 220.dp), Kind.MAIN, dye = VERMILION) { scope.launch { if (app.sync.signIn(nav.activity)) end() } }; Btn("Only on this phone", kind = Kind.TEXT, onClick = end) }
            } } }
    }
}
/** Held sideways the words stand in the sky. The dusk comes to them from one side and leaves the clock and the other half of the picture alone. */
private fun Modifier.dusk(x: Float, y: Float, across: Float, along: Float) = drawBehind { val c = Offset(size.width * x, size.height * y); val r = size.height * along; val ink = Color(0xFF08191D); scale(size.width * across / r, 1f, c) { drawCircle(Brush.radialGradient(0f to ink.copy(alpha = .88f), .55f to ink.copy(alpha = .76f), .8f to ink.copy(alpha = .34f), 1f to Color.Transparent, center = c, radius = r), r, c) } }
/** Words at the foot of the picture, on the dark of the nearest ridge. */
@Composable private fun Told(body: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().then(if (ROOM.current.low) Modifier.dusk(.2f, .62f, .66f, .66f) else Modifier.background(Brush.verticalGradient(.45f to Color.Transparent, .78f to Color(0x9908191D), 1f to Color(0xD908191D)))).navigationBarsPadding().statusBarsPadding().sides().verticalScroll(rememberScrollState(), reverseScrolling = true).padding(horizontal = 26.dp).padding(top = if (ROOM.current.low) 16.dp else 60.dp, bottom = if (ROOM.current.low) 14.dp else 26.dp).widthIn(max = 620.dp), Arrangement.spacedBy(12.dp, Alignment.Bottom), content = body)
@Composable private fun Say(light: String, strong: String = "") = BasicText(buildAnnotatedString { if (strong.isEmpty()) append(light) else { withStyle(SpanStyle(fontWeight = FontWeight(300))) { append(light) }; append(strong) } }, Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite }, type(big(46f), 620, cut = true).copy(shadow = Shadow(Color(0x66041418), Offset(0f, 2f), 18f)))

/** The first page: one thing somebody would like to remember. */
@Composable private fun First(nav: Nav, later: () -> Unit, fold: (String, Draft?, Card) -> Unit) { var text by rememberSaveable { mutableStateOf("") }; var file by remember { mutableStateOf<Draft?>(null) }; var card by remember { mutableStateOf(Card(0.0, 0.0, 1.0, 1.0)) }; val scope = rememberCoroutineScope(); val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) scope.launch { var full = false; val got = nav.draft(u) { full = true }; if (got != null) { file?.file?.delete(); file = got } else nav.say(if (full) "The phone has no room for this file." else "This file could not be read.") } }; val l = look
    val low = ROOM.current.low; val typing = tight(); val f = file
    val ask: @Composable () -> Unit = { if (!typing) H("What is one thing you would like to remember?", size = if (low) 25f else 30f); if (f != null) Column { T(f.name, weight = 600, own = true); Link("Take it out") { file = null; f.file.delete() } }; Field(text, { text = it }, if (f != null) "Why keep it?" else "One thing you would like to remember", if (f != null) "One line helps you later" else "A link, or a thought in your own words", show = f != null, least = if (low || f != null) 1 else 2, most = 7, style = type(own = true)) }
    val acts: @Composable () -> Unit = { Btn("Fold it", Modifier.fillMaxWidth(), Kind.MAIN, enabled = text.isNotBlank() || f != null) { fold(text, f, card) }; if (!typing || !low) Btn("A photo or a file", Modifier.fillMaxWidth(), sign = "file") { runCatching { pick.launch(arrayOf("*/*")) } } }
    Column(Modifier.fillMaxSize().statusBarsPadding().sides().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(top = if (typing) 4.dp else if (low) 10.dp else 70.dp), Arrangement.spacedBy(14.dp)) {
        Dyed(0) { Column(Modifier.widthIn(max = if (low) 760.dp else 560.dp).fillMaxWidth().onGloballyPositioned { val r = it.boundsInRoot(); card = Card(r.left.toDouble(), r.top.toDouble(), r.width.toDouble(), maxOf(r.height, if (low) 0f else r.width * 1.2f).toDouble()) }.clip(PEAK).background(Brush.verticalGradient(listOf(lerp(l.paper, Color(0xFF143438), .07f), l.paper), 0f, 260f)).background(l.paper.copy(alpha = .2f)).padding(24.dp, if (low) 28.dp else 38.dp, 24.dp, if (low) 18.dp else 24.dp), Arrangement.spacedBy(20.dp)) {
            if (low) Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) { Column(Modifier.weight(1.25f), Arrangement.spacedBy(8.dp)) { ask() }; Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) { acts() } } else { ask(); acts() } } }
        CompositionLocalProvider(LocalLook provides lookAt(1f)) { Btn("Later", kind = Kind.TEXT) { nav.store.begun.put(Aside(newId(), if (f == null) text else "", note = if (f != null) text else "", files = listOfNotNull(f?.let { Pick(it.file.name, it.name) }))); later() } }
    } }
/** The hour of the call: the sun is moved, and the light over the mountains goes with it. */
@Composable private fun Hour(nav: Nav, done: () -> Unit) { var at by rememberSaveable { mutableIntStateOf(480) }; val ask = rememberAsk(nav); val call = { n: Int -> ask { ok -> if (ok) { nav.store.pref { copy(call = n) }; Reminder.changed(nav.app) } else nav.say("Then it does not call. You can allow it later under “You”."); done() } }; LaunchedEffect(at) { nav.app.held = at / 60.0 }; DisposableEffect(Unit) { nav.world.sunDown = true; onDispose { nav.world.sunDown = false } }
    val words: @Composable () -> Unit = { Say("When may they ", "knock?"); Lead("Move the sun. Once a day: with what came back, or with one thing you saved."); Spacer(Modifier.height(2.dp)); Btn("At ${clock(at)}", Modifier.widthIn(min = 220.dp), Kind.MAIN, dye = VERMILION) { call(at) }; Btn("I will look by myself", kind = Kind.TEXT, onClick = done) }
    if (ROOM.current.low) Row(Modifier.fillMaxSize().dusk(.8f, .56f, .5f, .64f).systemBarsPadding().sides(), verticalAlignment = Alignment.CenterVertically) { Dial(nav, at, Modifier.weight(1f).fillMaxHeight(.92f)) { at = it }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 26.dp), Arrangement.spacedBy(10.dp)) { words() } }
    else Column(Modifier.fillMaxSize()) { Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding()) { Dial(nav, at, Modifier.fillMaxWidth().fillMaxHeight(.8f)) { at = it } }
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Color.Transparent, .3f to Color(0xB308191D), 1f to Color(0xE608191D))).navigationBarsPadding().padding(26.dp, 60.dp, 26.dp, 26.dp).widthIn(max = 620.dp), Arrangement.spacedBy(12.dp)) { words() } } }
