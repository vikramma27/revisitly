package com.revisitly.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.core.content.FileProvider
import com.revisitly.app.Revisitly
import com.revisitly.app.core.*
import com.revisitly.app.world.Card
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.min

/** Over another app there is no world: the sheet folds into a flat paper bird, flies off, and the other app is back. */
class ShareDesk(app: Revisitly, activity: ComponentActivity) : Desk(app, activity) {
    var saved = false; var flight by mutableStateOf<Pair<Card, Int>?>(null)
    override fun fly(s: Sheet, id: String, away: Boolean, after: () -> Unit) { saved = true; if (!still) { s.folding = true; flight = s.card to (store.item(id)?.let { paperOf(it) } ?: 0) }; s.going = true; play("fold"); app.scope.launch { delay(if (still) 0 else 900); if (!still) play("wings"); after(); delay(1900); activity.finish() } }
}
/** A sheet becomes a square, the square a triangle, the triangle a bird. */
@Composable fun PaperFlight(desk: ShareDesk) { val f = desk.flight ?: return; val t = remember(f) { Animatable(0f) }; LaunchedEffect(f) { t.animateTo(1f, tween(1500, easing = LinearEasing)) }; val paper = look.paper; val dye = SHEETS[f.second and 7]; val tones = listOf(lerp(dye, Color(0xFF10211F), .34f), dye, lerp(dye, Color.White, .42f))
    Canvas(Modifier.fillMaxSize()) { val c = f.first; fun part(a: Float, b: Float) = FastOutSlowInEasing.transform(((t.value - a) / (b - a)).coerceIn(0f, 1f))
        val a = part(0f, .28f); val b = part(.24f, .5f); val g = part(.5f, 1f); val s = min(size.width * .42f, 190f * density); val mid = Offset(size.width / 2, size.height * .5f)
        if (b < 1f) { val w = c.w.toFloat() + (s - c.w.toFloat()) * a; val h = c.h.toFloat() + (s - c.h.toFloat()) * a; val x = c.x.toFloat() + (mid.x - s / 2 - c.x.toFloat()) * a; val y = c.y.toFloat() + (mid.y - s / 2 - c.y.toFloat()) * a
            drawPath(Path().apply { moveTo(x, y + h * b); lineTo(x + w * (1 - b), y + 0f); lineTo(x + w, y); lineTo(x + w, y + h); lineTo(x, y + h); close() }, lerp(paper, tones[1], a)); if (b > 0) drawPath(Path().apply { moveTo(x, y + h * b); lineTo(x + w * (1 - b), y); lineTo(x + w * (1 - b) + w * b * .5f, y + h * b * .5f + h * .0f); close() }, tones[2]) }
        else { val k = s / 24f * (1 - g * .72f); val x = mid.x + g * size.width * .42f - 12 * k; val y = mid.y - g * size.height * .62f - 12 * k; translate(x, y) { scale(k, Offset.Zero) { BIRD_FLY.forEach { (tone, p) -> drawPath(p, tones[tone], alpha = (1 - (g - .8f).coerceAtLeast(0f) * 5).coerceIn(0f, 1f)) } } } } } }

// ---------- things that leave the app
fun Desk.copy(text: String) = activity.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Revisitly", text))
/** A copy with its own name, for another app. It is made beside the screen, for a film is large. null: there is none, and it was said why. */
suspend fun Desk.lend(i: Item): Uri? { val from = store.thing(i.id); if (!from.exists()) { say("This file is on the device you saved it with."); return null }
    val f = withContext(Dispatchers.IO) { val d = File(File(activity.cacheDir, "share"), from.name); val f = File(d, i.file.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifEmpty { "file" }); try { d.mkdirs(); if (f.length() != from.length()) from.copyTo(f, true); d.setLastModified(System.currentTimeMillis()); f } catch (e: IOException) { d.deleteRecursively(); null } }
    if (f == null) say("The phone has no room to hand this file over."); return f?.let { FileProvider.getUriForFile(activity, activity.packageName + ".files", it) } }
fun Desk.share(i: Item) { scope.launch { val send = Intent(Intent.ACTION_SEND)
    if (i.kind == "file") { val u = lend(i) ?: return@launch; send.setType(activity.contentResolver.getType(u) ?: "*/*").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); send.clipData = ClipData.newRawUri(null, u) }
    else send.setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, i.title).putExtra(Intent.EXTRA_TEXT, i.url.ifEmpty { listOf(i.title, i.note).filter { it.isNotEmpty() }.distinct().joinToString("\n\n") })
    activity.startActivity(Intent.createChooser(send, null)) } }
