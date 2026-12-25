package com.revisitly.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.revisitly.app.R

/** Paper, ink and three voices. The same values as web/base.css. */
@Immutable data class Look(val paper: Color, val well: Color, val press: Color, val ink: Color, val ink2: Color, val ink3: Color, val line: Color, val onInk: Color, val good: Color, val bad: Color, val over: Color, val onOver: Color, val night: Float) { val crease get() = lerp(Color(0xFFBFCBC6), Color(0xFF37585F), night); val lit get() = lerp(Color.White, Color(0xFF17343A), night); val lamp get() = night > .5f }
private val DAY = Look(Color(0xFFFCFCFA), Color(0xFFEFF2EE), Color(0xFFE4E9E4), Color(0xFF10211F), Color(0xFF475855), Color(0xFF61706C), Color(0xFFDCE3DE), Color(0xFFFCFCFA), Color(0xFF1E6B4A), Color(0xFFB3301A), Color(0xFF10211F), Color(0xFFFCFCFA), 0f)
private val NIGHT = Look(Color(0xFF0F252A), Color(0xFF18343A), Color(0xFF214249), Color(0xFFEDF5F2), Color(0xFFB7C8C4), Color(0xFF93A8A3), Color(0xFF27454C), Color(0xFF0B1D21), Color(0xFF7FD3A8), Color(0xFFFF9481), Color(0xFFF1F7F4), Color(0xFF10211F), 1f)
/** Where a video or a recording plays, the room is dark. */
val CINEMA = NIGHT.copy(paper = Color(0xFF071317), well = Color(0xFF10262B))
fun inTheDark(i: com.revisitly.app.core.Item?) = i != null && com.revisitly.app.core.Kinds.sort(i).let { it == "video" || it == "audio" }
fun lookAt(k: Float): Look { if (k <= 0f) return DAY; if (k >= 1f) return NIGHT; val a = DAY; val b = NIGHT; fun m(x: Color, y: Color) = lerp(x, y, k)
    return Look(m(a.paper, b.paper), m(a.well, b.well), m(a.press, b.press), m(a.ink, b.ink), m(a.ink2, b.ink2), m(a.ink3, b.ink3), m(a.line, b.line), m(a.onInk, b.onInk), m(a.good, b.good), m(a.bad, b.bad), m(a.over, b.over), m(a.onOver, b.onOver), k) }
val LocalLook = compositionLocalOf { DAY }
val look: Look @Composable get() = LocalLook.current

val VERMILION = Color(0xFFEE5434)
val PAPERS = listOf("Vermilion", "Marigold", "Moss", "Lagoon", "Cobalt", "Mulberry", "Blossom", "Slate")
val SHEETS = listOf(VERMILION, Color(0xFFF6AE22), Color(0xFF86AD3E), Color(0xFF17A39D), Color(0xFF3F78EA), Color(0xFFC9487F), Color(0xFFFFA9B4), Color(0xFF7F97A3))
private val DYE_DAY = listOf(Color(0xFFC5341A), Color(0xFF8A5A00), Color(0xFF4A7016), Color(0xFF00706D), Color(0xFF1F55C4), Color(0xFF98305F), Color(0xFFA8475A), Color(0xFF475A64))
private val DYE_NIGHT = listOf(Color(0xFFFF8468), Color(0xFFF5B53D), Color(0xFFA5CC68), Color(0xFF4CC4BC), Color(0xFF92B6FF), Color(0xFFF290B7), Color(0xFFFFB6C0), Color(0xFFA6BBC5))
fun Look.dye(paper: Int) = lerp(DYE_DAY[paper and 7], DYE_NIGHT[paper and 7], night)

/** What the app says loudly. Not one curve: every letter is folded from straight cuts, like the birds and the mountains. It has only the letters of our own words. */
private val Cut = FontFamily(Font(R.font.cut, FontWeight(700)), Font(R.font.cut_black, FontWeight(800)))
/** What a person has saved or written, and everything there is to read. Large letters are drawn finer than small ones. */
@OptIn(ExperimentalTextApi::class) private fun own(eye: Float) = FontFamily(listOf(430, 560, 660).map { w -> Font(R.font.own, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w), FontVariation.Setting("opsz", eye))) })
private val Own = own(15f); private val OwnLarge = own(28f)
/** Buttons, facts and hints. */
private val Plain = FontFamily(Font(R.font.plain, FontWeight(440)), Font(R.font.plain_medium, FontWeight(540)), Font(R.font.plain_bold, FontWeight(680)))
@Composable fun type(size: Float = 17f, weight: Int = 440, color: Color = look.ink, cut: Boolean = false, height: Float = if (cut) 1.03f else 1.42f, align: TextAlign = TextAlign.Unspecified, under: Boolean = false, own: Boolean = false) = TextStyle(color, size.sp, FontWeight(if (cut) (if (weight >= 620) 800 else 700) else weight), fontFamily = if (cut) Cut else if (own) (if (size >= 23f) OwnLarge else Own) else Plain, letterSpacing = if (cut) (-.012).em else if (own) (-.006).em else TextUnit.Unspecified, lineHeight = height.em, textAlign = align, textDecoration = if (under) TextDecoration.Underline else null, platformStyle = PlatformTextStyle(includeFontPadding = false))
@Composable fun T(text: String, modifier: Modifier = Modifier, size: Float = 17f, weight: Int = 440, color: Color = look.ink, cut: Boolean = false, lines: Int = Int.MAX_VALUE, align: TextAlign = TextAlign.Unspecified, height: Float = if (cut) 1.03f else 1.42f, under: Boolean = false, own: Boolean = false) = BasicText(text, modifier, type(size, weight, color, cut, height, align, under, own), overflow = TextOverflow.Ellipsis, maxLines = lines)
@Composable fun H(text: String, modifier: Modifier = Modifier, size: Float = 44f, align: TextAlign = TextAlign.Unspecified, own: Boolean = false) = BasicText(text, modifier.semantics { heading() }, type(size, 660, cut = !own, align = align, own = own, height = if (own) 1.12f else 1.03f))
@Composable fun Small(text: String, modifier: Modifier = Modifier, color: Color = look.ink2, lines: Int = Int.MAX_VALUE) = T(text, modifier, 15f, color = color, lines = lines, height = 1.35f)
@Composable fun Quiet(text: String, modifier: Modifier = Modifier) = T(text, modifier, 16f, color = look.ink2)
@Composable fun Lead(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Unspecified) = T(text, modifier.widthIn(max = 330.dp), 18f, 460, align = align, height = 1.4f)
@Composable fun Section(text: String, modifier: Modifier = Modifier) = T(text, modifier.semantics { heading() }, 16f, 620, look.ink2)

/** Words of which one may be folded away (between [com.revisitly.app.core.Words.HIDE] and SHOW): a small flap of the topic's paper lies on it, as high as the word. */
@Composable fun Covered(text: String, flap: Color, modifier: Modifier = Modifier, size: Float = 17f, weight: Int = 440, color: Color = look.ink, lines: Int = Int.MAX_VALUE, height: Float = 1.42f, own: Boolean = false) {
    val a = text.indexOf(com.revisitly.app.core.Words.HIDE); val b = text.indexOf(com.revisitly.app.core.Words.SHOW) - 1; if (a < 0 || b <= a) return T(text, modifier, size, weight, color, lines = lines, height = height, own = own)
    val whole = remember(text) { buildAnnotatedString { append(text, 0, a); withStyle(SpanStyle(Color.Transparent)) { append(text, a + 1, b + 1) }; append(text, b + 2, text.length) } }; var laid by remember { mutableStateOf<TextLayoutResult?>(null) }; val z = with(androidx.compose.ui.platform.LocalDensity.current) { size.sp.toPx() }
    BasicText(whole, modifier.clearAndSetSemantics { contentDescription = text.take(a) + "(one word is covered)" + text.drop(b + 2) }.drawWithContent { drawContent(); laid?.let { l -> val end = minOf(b, l.getLineEnd(l.lineCount - 1, true)); if (a < end) for (n in l.getLineForOffset(a)..l.getLineForOffset(end - 1)) { val from = maxOf(a, l.getLineStart(n)); val to = minOf(end, l.getLineEnd(n, true)); if (from >= to) continue; val p = l.getBoundingBox(from); val q = l.getBoundingBox(to - 1); lid(minOf(p.left, q.left) - z * .06f, l.getLineBaseline(n) - z * .84f, maxOf(p.right, q.right) - minOf(p.left, q.left) + z * .12f, z * 1.12f, flap) } } }, type(size, weight, color, height = height, own = own), onTextLayout = { laid = it }, overflow = TextOverflow.Ellipsis, maxLines = lines)
}
/** A small piece of paper folded down over a word, its corner cut. The same as Cover.Pen.lid. */
fun DrawScope.lid(x: Float, y: Float, w: Float, h: Float, dye: Color) { val k = h * .28f; val r = x + w; val b = y + h; fun shape(vararg p: Float) = Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close() }
    translate(0f, h * .07f) { drawPath(shape(x, y, r, y, r, b - k, r - k, b, x, b), Color(0x33081818)) }; drawPath(shape(x, y, r, y, r, b - k, r - k, b, x, b), dye); drawPath(shape(x, y, x + w * .56f, y, x + w * .4f, b, x, b), Color(0x21FFFFFF)); drawPath(shape(r, b - k, r - k, b, r - k, b - k), lerp(dye, Color.White, .45f)) }

/** A sheet with its top right corner cut. */
class CutShape(private val corner: Dp) : Shape { override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = Outline.Generic(cutPath(size, with(density) { corner.toPx() })) }
fun cutPath(size: Size, c: Float, top: Float = 0f) = Path().apply { moveTo(0f, top); lineTo(size.width - c, top); lineTo(size.width, top + c); lineTo(size.width, size.height); lineTo(0f, size.height); close() }

/** The corner of a white card is folded over; its back is the paper of the topic. */
fun DrawScope.corner(sheet: Color, s: Float) { val w = size.width; val h = size.height; drawPath(Path().apply { moveTo(w, h - s); lineTo(w, h); lineTo(w - s, h); close() }, sheet); drawPath(Path().apply { moveTo(w, h - s); lineTo(w - s, h); lineTo(w - s * .9f, h - s * .92f); close() }, lerp(sheet, Color.White, .36f)) }

/** Something that can be pressed: it sinks a little, like a stack of paper. */
@Composable fun Modifier.tap(label: String? = null, role: Role = Role.Button, enabled: Boolean = true, sink: Dp = 2.dp, onClick: () -> Unit): Modifier {
    val s = remember { MutableInteractionSource() }; val down by s.collectIsPressedAsState(); val focus by s.collectIsFocusedAsState(); val y by animateFloatAsState(if (down) 1f else 0f, tween(90), label = "press"); val ring = look.ink
    return this.graphicsLayer { if (sink > 0.dp) { translationY = y * sink.toPx(); alpha = 1f - y * .14f } }.drawBehind { if (focus) drawRect(ring, style = Stroke(3.dp.toPx())) }.clickable(s, null, enabled, label, role, onClick)
}

private val lines = HashMap<String, Path>()
/** A sign drawn with straight cuts, like everything here. */
@Composable fun Sign(name: String, size: Dp = 24.dp, color: Color = look.ink, thick: Float = 1.75f, modifier: Modifier = Modifier) { val p = remember(name) { lines.getOrPut(name) { PathParser().parsePathString(LINES.getValue(name)).toPath() } }; Canvas(modifier.size(size)) { scale(this.size.width / 24f, Offset.Zero) { drawPath(p, color, style = Stroke(thick, 4f, StrokeCap.Square, StrokeJoin.Miter)) } } }

enum class Pose { SIT, FLY, FLAT }
private val poses by lazy { mapOf(Pose.SIT to SIT, Pose.FLY to FLYING, Pose.FLAT to listOf(1 to "M5 4h14v16H5z", 2 to "M5 4h14L5 20z")).mapValues { (_, l) -> l.map { (t, d) -> t to PathParser().parsePathString(d).toPath() } } }
internal val BIRD_FLY get() = poses.getValue(Pose.FLY)
/** The sign of a thing: a bird that flies, one that sits (it is here today), or a flat page (kept, does not return). */
@Composable fun BirdSign(paper: Int, pose: Pose = Pose.SIT, size: Dp = 28.dp, modifier: Modifier = Modifier) { val c = SHEETS[paper and 7]; val tones = remember(paper) { listOf(lerp(c, Color(0xFF10211F), .34f), c, lerp(c, Color.White, .42f)) }; Canvas(modifier.size(size)) { scale(this.size.width / 24f, Offset.Zero) { for ((t, p) in poses.getValue(pose)) { drawPath(p, tones[t]); drawPath(p, tones[t], style = Stroke(.25f, join = StrokeJoin.Round)) } } } }

enum class Kind { MAIN, PLAIN, TEXT, SOFT }
/** How far away the eye is from a sheet that turns, the same on every screen: without this a tall page comes so near on a sharp screen that it is torn apart. */
fun GraphicsLayerScope.far(d: Dp = 1300.dp) { cameraDistance = d.toPx() / 72 }
/** One fold down the middle: one half in the light, the other in the shade. */
fun DrawScope.pleat(night: Float, strong: Float = 1f) { val w = size.width; val h = size.height; val a = Path().apply { moveTo(0f, 0f); lineTo(w * .53f, 0f); lineTo(w * .47f, h); lineTo(0f, h); close() }; val b = Path().apply { moveTo(w * .53f, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(w * .47f, h); close() }
    val dark = if (night > .5f) Color.White else Color(0xFF143438); drawPath(a, Brush.horizontalGradient(listOf(dark.copy(alpha = .10f * strong), dark.copy(alpha = .035f * strong)), 0f, w / 2)); drawPath(b, Brush.horizontalGradient(listOf(dark.copy(alpha = .12f * strong), dark.copy(alpha = .06f * strong)), w / 2, w)) }
@Composable fun Btn(text: String, modifier: Modifier = Modifier, kind: Kind = Kind.PLAIN, sign: String? = null, enabled: Boolean = true, bad: Boolean = false, dye: Color = DYE.current, onClick: () -> Unit) {
    val l = look; val sun = kind == Kind.MAIN && l.night <= .5f && dye == l.dye(1); val dye = if (sun) SHEETS[1] else dye /* marigold is a light paper: ink on it, not white on brown */; val ink = if (bad) l.bad else if (kind == Kind.MAIN) (if (l.night > .5f || sun) Color(0xFF0B1D21) else Color.White) else l.ink
    Row(modifier.tap(enabled = enabled, onClick = onClick).graphicsLayer { alpha = if (enabled) 1f else .45f }.then(if (kind == Kind.TEXT) Modifier else Modifier.clip(CutShape(13.dp)).background(if (kind == Kind.MAIN) dye else if (kind == Kind.SOFT) l.paper else Color.Transparent).drawBehind { pleat(l.night, if (kind == Kind.MAIN) .8f else 1f) }).heightIn(min = if (kind == Kind.TEXT) 48.dp else 54.dp).padding(horizontal = if (kind == Kind.TEXT) 4.dp else 16.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { if (sign != null) Sign(sign, 22.dp, ink); T(text, weight = 620, color = ink, height = 1.2f, align = TextAlign.Center, under = kind == Kind.TEXT) }
}
/** One line that grows smaller until it has room, instead of being cut. */
@Composable fun Fitted(text: String, modifier: Modifier = Modifier, size: Float = 17f, weight: Int = 440, color: Color = look.ink, least: Float = 9f) = BasicText(text, modifier, type(size, weight, color, height = 1.2f, align = TextAlign.Center), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(least.sp, size.sp, .4.sp))
/** The colour of the topic a page is about: its buttons and marks carry it. */
val DYE = compositionLocalOf { Color(0xFFC5341A) }
@Composable fun Dyed(paper: Int, body: @Composable () -> Unit) = CompositionLocalProvider(DYE provides look.dye(paper), content = body)
@Composable fun Link(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) = Box(modifier.tap(enabled = enabled, onClick = onClick).heightIn(min = 44.dp), Alignment.CenterStart) { T(text, weight = 600, under = true) }
@Composable fun Round(sign: String, label: String, modifier: Modifier = Modifier, color: Color = look.ink, paper: Boolean = false, onClick: () -> Unit) { val l = look; Box(modifier.size(48.dp).tap(label, onClick = onClick).semantics { contentDescription = label }.then(if (paper) Modifier.shadow(4.dp, CutShape(11.dp)).background(l.paper, CutShape(11.dp)) else Modifier), Alignment.Center) { Sign(sign, color = color) } }
@Composable fun Chip(text: String, on: Boolean = false, choice: Boolean = true, lead: (@Composable (Color) -> Unit)? = null, onClick: () -> Unit) {
    val l = look; val back by animateColorAsState(if (on) l.ink else lerp(Color(0xFFEDEFEC), Color(0xFF1D3A40), l.night), tween(180), label = "chip"); val ink = if (on) l.onInk else l.ink
    Row(Modifier.tap(role = if (choice) Role.RadioButton else Role.Button, onClick = onClick).then(if (choice) Modifier.semantics { selected = on } else Modifier).background(back, CutShape(9.dp)).heightIn(min = 44.dp).padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { lead?.invoke(ink); T(text, size = 16f, weight = 540, color = ink, lines = 1) }
}

/** Where a person writes. */
@Composable fun Field(value: String, onChange: (String) -> Unit, label: String, hint: String, modifier: Modifier = Modifier, show: Boolean = true, single: Boolean = false, style: TextStyle = type(), bare: Boolean = false, least: Int = 1, most: Int = Int.MAX_VALUE, dye: Color = DYE.current, focus: FocusRequester? = null, keys: KeyboardOptions = KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences), done: KeyboardActions = KeyboardActions.Default, after: (@Composable () -> Unit)? = null) {
    val s = remember { MutableInteractionSource() }; val on by s.collectIsFocusedAsState(); val l = look; val line by animateColorAsState(if (on) dye else Color.Transparent, tween(180), label = "field")
    Column(modifier, Arrangement.spacedBy(7.dp)) {
        if (show) Section(label)
        BasicTextField(value, onChange, Modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier).semantics { contentDescription = label }, textStyle = style, singleLine = single, minLines = least, maxLines = if (single) 1 else most, interactionSource = s, cursorBrush = SolidColor(l.ink), keyboardOptions = keys, keyboardActions = done) { inner ->
            Box((if (bare) Modifier.padding(vertical = 4.dp) else Modifier.drawBehind { val y = size.height - 1.5.dp.toPx(); drawRect(l.crease, Offset(0f, y), Size(size.width, 1.5.dp.toPx())); drawRect(l.lit, Offset(0f, y + 1.5.dp.toPx()), Size(size.width, 1.dp.toPx())); drawRect(line, Offset(0f, y - 1.dp.toPx()), Size(size.width, 2.5.dp.toPx())) }.heightIn(min = 50.dp).padding(vertical = 11.dp)).fillMaxWidth(), Alignment.CenterStart) { if (value.isEmpty()) BasicText(hint, style = style.copy(color = l.ink3)); inner() }
        }
        after?.invoke()
    }
}
/** One line of a list is one side of an accordion fold: every other one lies in the light. */
fun Modifier.fold(k: Int, night: Float) = drawBehind { val even = k % 2 == 1; val top: Color; val low: Color; if (night > .5f) { top = if (even) Color.Black.copy(alpha = .16f) else Color(0xFF96CDCD).copy(alpha = .07f); low = if (even) Color(0xFF96CDCD).copy(alpha = .06f) else Color.Black.copy(alpha = .22f) } else { top = Color(0xFF143438).copy(alpha = .015f); low = Color(0xFF143438).copy(alpha = if (even) .025f else .085f) }; drawRect(Brush.verticalGradient(listOf(top, low))) }
@Composable fun Line(title: String, small: String?, k: Int = 0, modifier: Modifier = Modifier, lead: @Composable () -> Unit, tail: (@Composable () -> Unit)? = null, weight: Int = 620, ink: Color = look.ink, flap: Color = VERMILION, own: Boolean = false, onClick: () -> Unit) {
    val n = look.night
    Row(modifier.fillMaxWidth().fold(k, n).tap(sink = 1.dp, onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 24.dp, vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        lead(); Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) { Covered(title, flap, weight = weight, color = ink, lines = 2, height = 1.28f, own = own); if (!small.isNullOrEmpty()) Small(small, color = if (ink == look.ink) look.ink2 else ink, lines = 3) }; tail?.invoke()
    }
}
@Composable fun Flip(on: Boolean) { val x by animateFloatAsState(if (on) 1f else 0f, tween(220), label = "flip"); val l = look; Canvas(Modifier.size(46.dp, 26.dp)) { drawPath(cutPath(size, 7.dp.toPx()), lerp(l.ink3, l.good, x)); val s = 18.dp.toPx(); drawRect(l.paper, Offset(4.dp.toPx() + x * 20.dp.toPx(), 4.dp.toPx()), Size(s, s)) } }
