package com.revisitly.app

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import com.revisitly.app.core.*
import com.revisitly.app.data.Reader
import com.revisitly.app.world.*
import kotlinx.coroutines.*
import java.time.LocalTime

/**
 * Only the world, with sixty sample birds and one sample page, for tools/device/pictures.py. This class is in the build "bench" alone, never in the app people get.
 * Extras: hour (0 to 24), do (fold, unfold, roost, stir, check), at (seconds: that moment stands still), how (drop, waver, soar).
 */
class Bench : ComponentActivity() {
    private lateinit var world: World; private lateinit var view: WorldView; private lateinit var page: View; private var job: Job? = null; private val app get() = application as Revisitly

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge()
        val files = loadWorld(this); world = World(files.sky); world.frozen = true; val front = FrontView(this); view = WorldView(this, world, files, front); page = Sample(this).apply { visibility = View.INVISIBLE }
        setContentView(FrameLayout(this).apply { addView(view); addView(page, FrameLayout.LayoutParams(0, 0)); addView(front) }); view.printer = Printer { id, size, long, ready -> app.scope.launch { ready(withContext(Dispatchers.Default) { sample(id, size, long) }) } }
        play(intent)
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); play(intent) }
    override fun onResume() { super.onResume(); view.onResume() }
    override fun onPause() { view.onPause(); super.onPause() }
    override fun onDestroy() { job?.cancel(); super.onDestroy() }

    private fun play(i: Intent) {
        val hour = i.getFloatExtra("hour", LocalTime.now().let { it.hour + it.minute / 60f }).toDouble(); val what = i.getStringExtra("do") ?: ""; val at = i.getFloatExtra("at", -1f).toDouble(); val how = How.entries.find { it.name.equals(i.getStringExtra("how"), true) } ?: How.SOAR
        job?.cancel(); job = app.scope.launch {
            while (view.width == 0) delay(16); val u = resources.displayMetrics.density.toDouble(); world.adaptive = !i.hasExtra("hour"); world.frozen = true
            world.setHour(hour, true); world.go("today", true); world.setBirds(List(60) { k -> BirdOf("b$k", k % 8, 1 - (k % 5) * .15, if (k < 3) 0 else if (k < 9) 1 else if (k < 20) 2 else if (k < 38) 3 else 4) }); world.run(10.0, .05)
            val card = Card(18 * u, 150 * u, view.width - 36 * u, 600 * u); page.layoutParams = FrameLayout.LayoutParams(card.w.toInt(), card.h.toInt()).apply { leftMargin = card.x.toInt(); topMargin = card.y.toInt() }; page.visibility = if (what == "fold") View.VISIBLE else View.INVISIBLE; if (what == "fold") delay(300)
            if (at < 0 && what != "roost") world.frozen = false; if (i.hasExtra("hour")) launch { tell() }
            when (what) {
                "fold" -> world.fold(card, "b1", how) { k -> if (k == -1) { page.visibility = View.INVISIBLE; moment(at) } }
                "unfold" -> { world.unfold("b1", card) { k -> if (k == -1) moment(at) }; page.visibility = View.VISIBLE }
                "roost", "stir" -> { world.patience = 0.0; world.frozen = false; while (!world.asleep) { delay(200); world.run(1.0, .05) }; if (what == "stir") { world.frozen = true; world.patience = 14.0; world.stir(); moment(at) } else moment(-1.0) }
                "check" -> check()
                "count" -> { app.count.name = "test"; startActivity(Intent(this@Bench, MainActivity::class.java)) }
                "mind" -> { app.mind.pretend(); moment(-1.0) }
                "many" -> startActivity(Intent(this@Bench, ShareActivity::class.java).setAction(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(listOf("manual.pdf", "hills.jpg").map { android.net.Uri.fromFile(java.io.File(cacheDir, it)) })))
                "pin" -> android.appwidget.AppWidgetManager.getInstance(this@Bench).requestPinAppWidget(android.content.ComponentName(this@Bench, Widget::class.java), null, null)
                else -> moment(-1.0)
            }
        }
    }
    /** Moves on to a moment that then stands still, and says so when it is on the screen. */
    private fun moment(at: Double) { if (at > 0) world.run(at); app.scope.launch { repeat(3) { val n = view.drawn; world.forget(""); var k = 0; while (view.drawn == n && k++ < 60) delay(50) }; delay(300); Log.i(TAG, "set: drawn ${view.drawn}, asleep ${world.asleep}") } }
    private suspend fun tell() { Log.i(TAG, "size ${view.width}x${view.height}"); while (true) { val n = view.drawn; delay(5000); Log.i(TAG, "in 5 s drawn ${view.drawn - n}, sharp ${world.sharp}, asleep ${world.asleep}, chip ${view.chip}") } }
    /** Does everything still work after it was made small? Empties the library of this build, which has its own. */
    private suspend fun check() {
        fun say(what: String, ok: Any?) { Log.i(TAG, "check $what: $ok") }; val s = app.store; s.awaitReady(); val t = s.addTopic("Checks"); val now = System.currentTimeMillis(); val i = s.addItem(Item(newId(now), now, t.id, title = "Thermal expansion loops", note = "A loop gives the pipe room to expand without tearing its anchors.")); s.edit(i.id) { copy(mins = 3) }; s.answer(i.id, 3); s.flush()
        val back = withContext(Dispatchers.IO) { readLibrary(kotlinx.serialization.json.Json.parseToJsonElement(java.io.File(filesDir, "library.json").readText())) }; say("library", back == s.lib && back?.items?.get(i.id)?.mins == 3)
        say("search", Words.search("termal expanson", s.lib.shown, { "" }).size == 1); say("sound", runCatching { withContext(Dispatchers.IO) { app.sound.load() }; app.sound.play("fold") }.exceptionOrNull()); say("mind", runCatching { app.mind.wake() }); say("question", app.mind.question(i)); say("sync", runCatching { app.sync.on })
        say("page", runCatching { Reader.read(org.jsoup.Jsoup.parse("<title>T</title><article><p>${"word ".repeat(120)}</p></article>")).let { it.title to it.text.length } }); say("table", runCatching { (Unpack.open("a;b\n1;2".toByteArray(), "a.csv") as Opened.Sheets).sheet(0).rows }); s.wipe(); say("end", true)
    }
    private companion object { const val TAG = "World" }
}

/** A page to try with: a picture of hills for odd numbers, words for even ones. Drawn as 900 x 1200, whatever its size. */
private class Sample(c: Context) : View(c) { override fun onDraw(canvas: Canvas) { canvas.scale(width / 900f, height / 1200f); hills(canvas) } }
private fun sample(id: String, size: Int, long: Double): Bitmap {
    val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); val c = Canvas(b); if (id.drop(1).toInt() % 2 == 1) { c.scale(size / 900f, size / 1200f); hills(c); return b }
    c.drawColor(Color.WHITE); val s = size.toFloat(); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF10211F.toInt(); textSize = s / 9; typeface = Typeface.DEFAULT_BOLD }; listOf("Why pipes", "need room", "to breathe").forEachIndexed { k, t -> c.drawText(t, s * .08f, s * (.2f + k * .12f), p) }
    p.textSize = s / 24; p.typeface = Typeface.DEFAULT; for (k in 0..8) c.drawText("A long pipe grows when it gets hot and nothing gives", s * .08f, s * (.55f + k * .045f), p); return b
}
private fun hills(c: Canvas) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, 0f, 0f, 620f, 0xFFFCAB77.toInt(), 0xFFBB8595.toInt(), Shader.TileMode.CLAMP) }; c.drawRect(0f, 0f, 900f, 1200f, p); p.shader = null; p.color = 0xFFFFEBC8.toInt(); c.drawCircle(660f, 340f, 100f, p)
    for ((k, v) in listOf(Triple(570f, 34f, 0xFFC36D74), Triple(725f, 34f, 0xFF8E4D67), Triple(880f, 42f, 0xFF523552), Triple(1020f, 46f, 0xFF261E37)).withIndex()) { val path = Path().apply { moveTo(0f, 1200f); var x = 0f; while (x <= 900f) { lineTo(x, v.first + kotlin.math.sin(x / 92.0 + k * 1.7).toFloat() * v.second + kotlin.math.sin(x / 170.0 + k).toFloat() * v.second * .5f); x += 10f }; lineTo(900f, 1200f); close() }; p.color = v.third.toInt(); c.drawPath(path, p) }
}
