package com.revisitly.app.data

import android.app.ActivityManager
import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.ext.SdkExtensions
import android.util.LruCache
import androidx.compose.runtime.mutableStateMapOf
import com.revisitly.app.core.*
import com.revisitly.app.ui.Cover
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.Reader as Lines
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import kotlin.math.*

/** What is known about a thing apart from what the person wrote. Worked out once on this phone, and can be made again at any time. */
@Serializable data class Known(val v: Int = 1, val picture: Boolean = false, val pw: Int = 0, val ph: Int = 0, val secs: Double = 0.0, val pages: Int = 0, val rows: Int = 0, val ratio: Double = 0.0, val wave: List<Int> = emptyList(), val grid: List<List<String>> = emptyList(), val lines: List<String> = emptyList(), val title: String = "", val by: String = "", val about: String = "", val away: Boolean = false, val again: Long = 0) { companion object { val NONE = Known() } }

/** Takes a text piece by piece and writes it straight into a file, so that it never lies in memory as a whole. Without a file only the beginning is wanted. */
class Pour(file: File?, private val most: Int) : Closeable {
    private val to = file?.bufferedWriter(); val first = StringBuilder(); var letters = 0; private set; var words = 0; private set; val full get() = letters >= most
    fun add(s: String) { if (full || s.isEmpty()) return; val t = if (letters + s.length > most) s.take(most - letters) else s; to?.write(t); letters += t.length; words += Words.count(t); if (first.length < BEGIN) first.append(t, 0, min(t.length, BEGIN - first.length)) }
    override fun close() { to?.close() }
    companion object { const val BEGIN = 900 }
}

private val SOON = intArrayOf(20, 60, 300, 1200)

/** Finds out what saved things look like and what is written in them, two at a time, and keeps small pictures of them. The same job as web/app/looks.js. */
class Looks(private val c: Context, private val store: Store, private val reader: Reader) {
    private val dir = File(c.filesDir, "looks").apply { mkdirs() }; private val json = Json { ignoreUnknownKeys = true }; private val two = Semaphore(2); private val asked = HashSet<String>()
    /** A thick book fills a good part of the memory while its words are taken out: one at a time. */
    private val once = Mutex()
    /** Seen by the pages: they are drawn again when something becomes known. */
    val known = mutableStateMapOf<String, Known>()
    /** Told on the screen's thread when a thing looks different now. */
    var onLook: ((String) -> Unit)? = null
    private val small = object : LruCache<String, Bitmap>(max(6, (c.getSystemService(ActivityManager::class.java).memoryClass / 14)) * 1_000_000) { override fun sizeOf(k: String, b: Bitmap) = b.allocationByteCount }
    private fun safe(id: String) = id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(80).ifEmpty { "x" }
    private fun picture(id: String) = File(dir, safe(id) + ".webp"); private fun facts(id: String) = File(dir, safe(id) + ".json"); fun words(id: String) = File(dir, safe(id) + ".txt")
    /** The whole text kept for a thing: from its file, or the copy of its page. */
    fun text(id: String): File? = listOf(words(id), store.page(id)).filter { it.length() > 0 }.maxByOrNull { it.lastModified() }
    /** The different words of that text. Made once, so that a search need not read everything again. */
    fun bag(id: String): String? = runCatching { val from = text(id) ?: return null; val f = File(dir, safe(id) + ".bag"); if (f.exists() && f.lastModified() >= from.lastModified()) f.readText() else from.bufferedReader().use { Words.bag(it) }.also { b -> runCatching { writeWhole(f) { it.write(b.encodeToByteArray()) } } } }.getOrNull()
    /** Where in that text a word stands, with what is written around it. Looked for piece by piece. */
    fun around(id: String, w: String): String? = runCatching { text(id)?.bufferedReader()?.use { seek(it, w) } }.getOrNull()
    private fun seek(r: Lines, w: String): String? { val b = CharArray(1 shl 15); var had = ""; while (true) { val n = r.read(b); val t = if (n > 0) had + String(b, 0, n) else had; val k = t.indexOf(w, ignoreCase = true); if (k >= 0 && (n < 0 || k + 74 <= t.length)) { var a = max(0, k - 34); while (a in 1 until k && !t[a - 1].isWhitespace()) a++; var z = min(t.length, k + 74); while (z < t.length && z > k + w.length && !t[z].isWhitespace()) z--; return t.substring(a, z) }; if (n < 0) return null; had = t.takeLast(160) } }
    /** Memory is needed elsewhere: the small pictures go, they are drawn again when somebody looks. */
    fun trim() = small.evictAll()

    fun ask(id: String) { if (!asked.add(id)) return; store.scope.launch { two.withPermit { val i = store.lib.items[id] ?: return@withPermit; val old = withContext(Dispatchers.IO) { runCatching { json.decodeFromString<Known>(facts(id).readText()) }.getOrNull() }; if (old != null && (old.again == 0L || old.again > System.currentTimeMillis()) && !short(i, old)) known[id] = old else gather(i); onLook?.invoke(id) } } }
    /** Read by an older version, which stopped early in long files. */
    private fun short(i: Item, k: Known) = i.kind == "file" && k.v < 2 && (k.grid.isNotEmpty() || k.pages > 12 || words(i.id).length() > 390_000)
    fun forget(id: String) { asked -= id; known -= id; small.snapshot().keys.filter { it.startsWith("$id ") }.forEach { small.remove(it) } }
    fun drop(id: String) { forget(id); picture(id).delete(); facts(id).delete(); words(id).delete(); File(dir, safe(id) + ".bag").delete() }

    // ---------- small pictures
    private fun open(id: String, most: Int): Bitmap? { val f = picture(id); if (!f.exists()) return null; val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o); var n = 1; while (max(o.outWidth, o.outHeight) / (n * 2) >= most) n *= 2; return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = n }) }
    private fun stamp(i: Item, k: Known?) = "${i.id} ${i.title.hashCode()} ${store.lib.topics[i.topic]?.paper ?: 7} ${i.log.size} ${k?.hashCode() ?: 0}"
    private fun size(px: Int, bare: Boolean, least: Double) = " $px" + (if (bare) "b" else "") + if (least > 0) "l$least" else ""
    fun ready(i: Item, px: Int, bare: Boolean = false, least: Double = 0.0): Bitmap? = small.get(stamp(i, known[i.id]) + size(px, bare, least))
    /** The cover of a thing as a square of px. Drawn beside the screen, never on it. [bare], [least]: as in [Cover.paint]. */
    suspend fun cover(i: Item, px: Int, bare: Boolean = false, least: Double = 0.0): Bitmap { ask(i.id); val k = known[i.id]; val key = stamp(i, k) + size(px, bare, least); small.get(key)?.let { return it }; return withContext(Dispatchers.Default) { val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val img = if (k?.picture == true) open(i.id, px) else null; Cover.paint(Canvas(b), px.toDouble(), i, k, img, store.lib.topics[i.topic]?.paper ?: 7, bare = bare, least = least); img?.recycle(); small.put(key, b); b } }
    /** What a thought says while it is asked about, by id. Only during a revisit. */
    val veil = HashMap<String, Words.Veil>()
    /** A thought as a sheet: with its flap closed, with the word in colour, and where the flap lies (parts of the width). */
    class Leaf(val shut: Bitmap, val open: Bitmap?, val flap: DoubleArray?) { fun free() { shut.recycle(); open?.recycle() } }
    /** Pages as they stand on the screen, by id, for the world to fold and unfold. It takes and frees them; what it did not take is put away at the end. */
    private val faces = HashMap<String, Bitmap>()
    fun face(id: String, b: Bitmap) { faces.put(id, b)?.recycle() }
    fun putAway() { faces.values.forEach { it.recycle() }; faces.clear() }
    suspend fun leaf(i: Item, v: Words.Veil?, px: Int, tall: Double = 1.0): Leaf = withContext(Dispatchers.Default) { val it = if (v == null) i else i.copy(title = v.title); val paper = store.lib.topics[i.topic]?.paper ?: 7; val a = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val f = Cover.paint(Canvas(a), px.toDouble(), it, null, null, paper, tall = tall); val b = if (f == null) null else Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { b -> Cover.paint(Canvas(b), px.toDouble(), it, null, null, paper, open = true, tall = tall) }; Leaf(a, b, f?.map { it / px }?.toDoubleArray()) }
    /** What is printed on the bird: the cover, and below it the rest of the page when it is unfolded. */
    suspend fun print(id: String, size: Int, long: Double, night: Boolean): Bitmap? { if (size > 300) faces.remove(id)?.let { return it }; val own = store.lib.items[id] ?: return null; val v = if (size > 300) veil[id] else null; val i = if (v == null) own else own.copy(title = v.title); ask(id); return withContext(Dispatchers.Default) { val k = known[id]; val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); val x = Canvas(b); val s = size.toDouble(); val down = 1 + max(long, 0.0) / 2; val over = 1 + max(-long, 0.0) / 2; val img = if (k?.picture == true) open(id, size) else null
        x.scale((1 / over).toFloat(), (1 / down).toFloat()); Cover.paint(x, s, i, k, img, store.lib.topics[i.topic]?.paper ?: 7, long == 0.0); img?.recycle(); val cue = v?.cue.orEmpty(); if (long > 0) Cover.under(x, s, s, s * down, i, night, cue); if (long < 0) { x.translate(size.toFloat(), 0f); Cover.under(x, s * (over - 1), 0.0, s, i, night, cue) }; b } }

    // ---------- finding out
    /** What a thing is, before it is saved: from its file or its address. Nothing is kept yet. */
    /** [words]: how its text begins, [count]: how many words there are, [text]: the file with all of them, [page]: the text of a page from the net. [part]: only the beginning has been read so far. */
    class Found(val known: Known, val picture: Bitmap?, val words: String = "", val count: Int = 0, val text: File? = null, val page: String = "", val part: Boolean = false)
    /** Gives what was found to a thing. A phone without room keeps it in memory only, and it is looked for again later. */
    suspend fun adopt(id: String, f: Found) { val kept = withContext(Dispatchers.IO) { runCatching { f.picture?.let { b -> writeWhole(picture(id)) { b.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP, 84, it) } }; f.text?.let { if (!it.renameTo(words(id))) throw IOException("Not renamed") }; if (f.page.isNotEmpty() && f.page.length * 3L > store.page(id).length()) writeWhole(if (store.prefs.copies) store.page(id) else words(id)) { /* a page that was kept is not given up for a notice that it is gone */ it.write(f.page.encodeToByteArray()) }
            writeWhole(facts(id)) { it.write(json.encodeToString(f.known.copy(v = 2, again = if (f.part || f.known.again > 0 && (late[id] ?: 0) < SOON.size && store.item(id)?.kind == "link") 1 else f.known.again)).encodeToByteArray()) } }.isSuccess.also { if (!it) { f.text?.delete(); facts(id).delete() } } }
        asked += id; known[id] = if (kept || f.picture == null || picture(id).exists()) f.known else f.known.copy(picture = false); onLook?.invoke(id); fill(id, f)
        if (f.part) store.scope.launch { delay(5000); two.withPermit { store.item(id)?.let { gather(it) } } }; if (f.known.again > 0) soon(id) }
    /** How often a page was asked for in vain since the app was started, and after how many seconds it is asked again. */
    private val late = java.util.concurrent.ConcurrentHashMap<String, Int>()
    /** A page did not come. Perhaps the net was away for a moment only, in a tunnel or a lift: nobody should have to think of it. After the last time it waits until tomorrow. */
    private fun soon(id: String) { val n = late[id] ?: 0; if (n >= SOON.size || store.item(id)?.kind != "link") return; late[id] = n + 1
        store.scope.launch { delay(SOON[n] * 1000L); two.withPermit { if ((known[id]?.again ?: 0) > 0) store.item(id)?.let { gather(it) } } } }
    private fun fill(id: String, f: Found) { val i = store.item(id) ?: return; val k = f.known; val mins = if (k.secs > 0) max(1, (k.secs / 60).roundToInt()) else if (f.part) 0 else if (f.count > 0) Words.minutes(f.count) else if (k.pages > 0) k.pages * 2 else 0; val guess = Words.titleFrom(i.url)
        store.edit(id) { copy(mins = if (this.mins == 0) min(mins, 600) else this.mins, by = this.by.ifEmpty { k.by.take(120) }, gist = this.gist.ifEmpty { k.about.take(600) }, title = if (kind == "link" && k.title.isNotBlank() && (title.isBlank() || title == guess)) k.title.take(300) else title) } }
    suspend fun gather(i: Item, file: File? = null) { val f = find(i, file ?: store.thing(i.id)); adopt(i.id, f); f.picture?.recycle() }
    /** [brief]: while somebody still writes, the beginning of a file is enough. */
    suspend fun find(i: Item, file: File, brief: Boolean = false): Found = withContext(Dispatchers.IO) {
        try { when (i.kind) { "file" -> if (!file.exists()) Found(Known(away = true), null) else ofFile(i, file, brief); "link" -> ofLink(i); else -> Found(Known(), null) } }
        catch (e: CancellationException) { throw e } catch (e: Throwable) { if (i.kind == "link") Reader.tell("$e"); Found(Known(again = if (i.kind == "link" || noRoom(e)) System.currentTimeMillis() + Schedule.DAY else 0), null) }
    }
    /** So many letters of one file are searched: about 700 closely written pages. */
    private val most = 2_000_000
    /** Lets somebody write the text of a thing into its file, and makes of it what was found. */
    private suspend fun pour(id: String, brief: Boolean, write: suspend (Pour) -> Pair<Known, Bitmap?>): Found { val f = if (brief) null else File(dir, safe(id) + ".text"); val p = Pour(f, if (brief) Pour.BEGIN else most)
        val (k, b) = try { p.use { write(it) } } catch (e: Throwable) { f?.delete(); throw e }; if (p.letters == 0) f?.delete(); return Found(k, b, p.first.toString(), p.words, f?.takeIf { p.letters > 0 }, part = brief) }
    private fun shrink(b: Bitmap, most: Int = 960): Bitmap { val k = min(1.0, most.toDouble() / max(b.width, b.height)); return if (k >= 1) b else Bitmap.createScaledBitmap(b, max(1, (b.width * k).roundToInt()), max(1, (b.height * k).roundToInt()), true) }
    private fun Known.with(b: Bitmap?) = if (b == null) this else copy(picture = true, pw = b.width, ph = b.height)

    private suspend fun ofFile(i: Item, f: File, brief: Boolean): Found = when (val kind = Kinds.sort(i)) {
        "picture" -> { val b = decode(f, 1200); val seen = b?.let { Seeing.read(it) }.orEmpty(); val s = b?.let { shrink(it) }; if (s !== b) b?.recycle(); pour(i.id, false) { it.add(seen); Known().with(s) to s } }
        "video", "audio" -> { val m = MediaMetadataRetriever(); try { m.setDataSource(f.path); val secs = (m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0) / 1000.0; val by = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
            val b = if (kind == "video") m.getScaledFrameAtTime((min(secs * .12, 8.0) * 1e6).toLong(), MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 960, 960) else m.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.let { shrink(it) }; Found(Known(secs = secs, by = by, wave = if (kind == "audio") wave(f, secs) else emptyList()).with(b), b) } finally { m.release() } }
        "pdf" -> pdf(i.id, f, brief)
        else -> if (!Kinds.canOpen(i.file) || f.length() > 80_000_000) Found(Known(), null) else if (brief) document(i, f, true) else once.withLock { document(i, f, false) }
    }
    private suspend fun document(i: Item, f: File, brief: Boolean): Found = pour(i.id, brief) { p -> val cut = f.length() > 8_000_000 && !zipped(f); when (val d = openThing(f, i.file, if (cut) 8_000_000 else Long.MAX_VALUE)) { // all that is searched of a plain text lies in its first eight million bytes
            is Opened.Sheets -> { var known = Known(); for (k in d.names.indices) { if (p.full) break; val s = d.sheet(k); if (k == 0) known = Known(grid = s.rows.take(9).map { it.take(4) }, rows = if (cut) 0 else s.rows.size, title = d.title, by = d.by); for (r in s.rows) { if (p.full) break; val l = r.filter { it.isNotEmpty() }.joinToString(" "); if (l.isNotEmpty()) p.add(l + "\n") } }; known to null }
            is Opened.Slides -> { val b = Bitmap.createBitmap(960, (960 / d.ratio).roundToInt(), Bitmap.Config.ARGB_8888); d.slides.firstOrNull()?.let { Cover.slide(Canvas(b), it, 960.0, b.height.toDouble(), d.ink, slidePictures(d, it)) }; for (s in d.slides) { s.items.forEach { o -> (o.ps?.map { it.t } ?: o.cells?.flatten())?.forEach { p.add(it + "\n") } }; p.add("\n") }; Known(pages = d.slides.size, ratio = d.ratio, title = d.title, by = d.by).with(b) to b }
            is Opened.Text -> { val b = if (d.cover.isNotEmpty()) d.box?.bytes(d.cover)?.let { decode(it, 960) } else null; for (x in d.blocks) { if (p.full) break; val t = x.cells?.joinToString(" ") ?: Unpack.bare(x.t); if (t.isNotEmpty()) p.add(t + "\n") }; Known(lines = d.blocks.filter { it.t.isNotEmpty() }.take(14).map { Unpack.bare(it.t).take(260) }, title = d.title, by = d.by).with(b) to b }
        } }
    /** The text of all pages, one after the other. Only a scan, and a phone that cannot take words out of a PDF, need somebody to look at the pages: that takes long, so it is done for the first thirty. */
    private suspend fun pdf(id: String, f: File, brief: Boolean): Found = if (brief) pdfOnce(id, f, true) else once.withLock { pdfOnce(id, f, false) }
    private suspend fun pdfOnce(id: String, f: File, brief: Boolean): Found = pour(id, brief) { out -> ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use { r -> val b = r.openPage(0).use { p -> val w = 760; Bitmap.createBitmap(w, max(1, w * p.height / max(1, p.width)), Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.WHITE); p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) } }
        if (Build.VERSION.SDK_INT >= 35) for (k in 0 until r.pageCount) { if (out.full) break; currentCoroutineContext().ensureActive(); r.openPage(k).use { p -> p.textContents.forEach { if (it.text.isNotBlank()) out.add(it.text + "\n") } } } else if (Build.VERSION.SDK_INT >= 31 && SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13) runCatching { told(f, out) }
        if (out.letters == 0) for (k in 0 until min(r.pageCount, if (brief) 1 else 30)) { currentCoroutineContext().ensureActive(); r.openPage(k).use { p -> val x = Bitmap.createBitmap(1100, max(1, 1100 * p.height / max(1, p.width)), Bitmap.Config.ARGB_8888); x.eraseColor(Color.WHITE); p.render(x, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); out.add(Seeing.read(x).let { if (it.isEmpty()) "" else it + "\n" }); x.recycle() } }
        Known(pages = r.pageCount).with(b) to b } } }
    /** From Android 12 on the system can be taught this by its updates. */
    @android.annotation.SuppressLint("NewApi") private fun told(f: File, out: Pour) { ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> android.graphics.pdf.PdfRendererPreV(fd).use { r -> for (k in 0 until r.pageCount) { if (out.full) break; r.openPage(k).use { p -> p.textContents.forEach { if (it.text.isNotBlank()) out.add(it.text + "\n") } } } } } }
    private suspend fun ofLink(i: Item): Found {
        val p = reader.fetch(i.url) ?: return Found(Known(again = System.currentTimeMillis() + Schedule.DAY), null); val b = p.picture.firstNotNullOfOrNull { u -> runCatching { reader.bytes(u, 8 shl 20)?.let { decode(it, 960) } }.getOrNull()?.takeIf { it.width > 130 } }
        if (p.file != null) { val f = File(c.cacheDir, "look-" + safe(i.id)); f.writeBytes(p.file); try { return if (p.type.contains("pdf")) pdf(i.id, f, false) else { val s = decode(f, 960); Found(Known().with(s), s) } } finally { f.delete() } }
        return Found(Known(secs = p.secs, title = p.title, by = p.by, about = if (p.about.length in 30..900 && !p.about.startsWith(p.title)) p.about else "", lines = p.text.lines().filter { it.isNotBlank() }.take(12).map { it.trimStart('#', '-', '>', '`', ' ').take(260) }.ifEmpty { listOf(p.about).filter { it.isNotEmpty() } }).with(b), b, p.text.take(Pour.BEGIN), Words.count(p.text), page = p.text)
    }

    /** How loud each of 48 parts is. Listens to short pieces only: an hour of speech takes about a second. */
    private fun wave(f: File, secs: Double): List<Int> { if (secs <= 0) return emptyList(); val x = MediaExtractor(); var codec: MediaCodec? = null
        try { x.setDataSource(f.path); val k = (0 until x.trackCount).firstOrNull { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return emptyList(); x.selectTrack(k); val form = x.getTrackFormat(k); val m = MediaCodec.createDecoderByType(form.getString(MediaFormat.KEY_MIME)!!); codec = m; m.configure(form, null, null, 0); m.start(); val out = DoubleArray(48); val info = MediaCodec.BufferInfo()
            val whole = secs < 90; val stop = System.nanoTime() + 6_000_000_000; fun listen(part: Int?, most: Int) { var fed = false; var got = 0; while (System.nanoTime() < stop) { if (!fed) { val a = m.dequeueInputBuffer(4000); if (a >= 0) { val n = x.readSampleData(m.getInputBuffer(a)!!, 0); if (n < 0) { m.queueInputBuffer(a, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true } else { m.queueInputBuffer(a, 0, n, x.sampleTime, 0); x.advance() } } }
                val b = m.dequeueOutputBuffer(info, 4000); if (b >= 0) { val s = m.getOutputBuffer(b)!!.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer(); var sum = 0.0; val n = s.remaining(); var q = 0; while (q < n) { val v = s.get(q) / 32768.0; sum += v * v; q += 11 }; val at = part ?: (info.presentationTimeUs / 1e6 / secs * 48).toInt().coerceIn(0, 47); if (n > 0) out[at] = max(out[at], sqrt(sum / (n / 11 + 1))); got++; m.releaseOutputBuffer(b, false); if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || part != null && got >= most) return } } }
            if (whole) listen(null, 0) else for (part in 0 until 48) { x.seekTo(((part + .5) / 48 * secs * 1e6).toLong(), MediaExtractor.SEEK_TO_CLOSEST_SYNC); m.flush(); listen(part, 5) }
            val top = out.max().coerceAtLeast(1e-6); return out.map { (sqrt(it / top) * 255).roundToInt() } } catch (e: Exception) { return emptyList() } finally { runCatching { codec?.stop() }; codec?.release(); x.release() } }

    companion object {
        /** [most]: no more than so many bytes of it, cut between two signs. Only for plain texts. */
        fun openThing(f: File, name: String, most: Long = Long.MAX_VALUE): Opened = RandomAccessFile(f, "r").use { r -> var n = min(most, r.length()); if (n < r.length()) { var k = 0; while (k++ < 4 && n > 0) { r.seek(n); if (r.read() and 0xC0 != 0x80) break; n-- } }; Unpack.open(r.channel.map(FileChannel.MapMode.READ_ONLY, 0, n), name) }
        private fun zipped(f: File) = f.inputStream().use { it.read() == 0x50 && it.read() == 0x4b }
        /** A picture, not larger than needed and the right way up. */
        fun decode(f: File, most: Int): Bitmap? = runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, info, _ -> small(d, info, most) } }.getOrNull()
        fun decode(b: ByteArray, most: Int): Bitmap? = runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(b))) { d, info, _ -> small(d, info, most) } }.getOrNull()
        private fun small(d: ImageDecoder, info: ImageDecoder.ImageInfo, most: Int) { val k = min(1.0, most.toDouble() / max(info.size.width, info.size.height)); if (k < 1) d.setTargetSize(max(1, (info.size.width * k).roundToInt()), max(1, (info.size.height * k).roundToInt())); d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE }
        fun slidePictures(d: Opened.Slides, s: Slide): Map<String, Bitmap> = s.items.mapNotNull { it.src.ifEmpty { null } }.distinct().mapNotNull { n -> d.box?.bytes(n)?.let { decode(it, 1000) }?.let { n to it } }.toMap()
    }
}
