package com.revisitly.app.data

import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.security.MessageDigest

/** A language model in one file. [memory]: how much the phone must have, in bytes. [every]: it writes more than English well enough. */
class Model(val id: String, val name: String, val size: Long, val sum: String, val memory: Long, val every: Boolean, val url: String) { val large get() = "%.1f GB".format(java.util.Locale.ENGLISH, size / 1e9) }

/**
 * A language model for phones that bring none of their own ([Mind]). It is fetched once and only when somebody asks for it, free and without an account; from then on it works without a connection and sends nothing.
 * Android itself fetches the file, so it goes on while the app is closed and picks up where it stopped. The model calculates on the processor, not on the graphics chip: that works on every phone in the same way. It is in memory only while it writes and for a short time after.
 */
class Brain(private val c: Context, private val scope: CoroutineScope) {
    enum class State { NONE, COMING, WAITING, AGAIN, CHECKING, HERE, FAILED }
    private val sp = c.getSharedPreferences("brain", Context.MODE_PRIVATE); private val dm by lazy { c.getSystemService(DownloadManager::class.java) }
    private val dir: File? by lazy { c.getExternalFilesDir("brain") }
    var state by mutableStateOf(State.NONE); private set
    /** How much has arrived, 0 to 1. */ var share by mutableFloatStateOf(0f); private set
    var why by mutableStateOf(""); private set
    var model by mutableStateOf(MODELS.find { it.id == sp.getString("model", "") }); private set
    var on by mutableStateOf(sp.getBoolean("on", false)); private set
    fun turn(to: Boolean) { on = to; sp.edit { putBoolean("on", to) } }

    /** The models this phone can hold, the best one first. None on a phone with little memory or an old processor. */
    val fits: List<Model> by lazy {
        val m = ActivityManager.MemoryInfo().also { c.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }.totalMem
        if (Build.VERSION.SDK_INT < 31 || !File(c.applicationInfo.nativeLibraryDir, "liblitertlm_jni.so").exists() || dir == null) emptyList() else MODELS.filter { it.memory <= m }
    }
    private fun file(m: Model) = File(dir, m.id + ".litertlm"); private fun part(m: Model) = File(dir, m.id + ".part")
    val busy get() = state == State.COMING || state == State.WAITING || state == State.AGAIN || state == State.CHECKING
    private val looking = Mutex(); private var eye: Job? = null

    /** [mobile]: also over mobile data. */
    fun fetch(m: Model, mobile: Boolean = false) {
        drop(); if ((dir?.usableSpace ?: 0) < m.size + 500_000_000) { why = "The phone has no room for it. It needs ${m.large}."; state = State.FAILED; return }
        if (begin(m, mobile)) { turn(true); watch() }
    }
    private fun begin(m: Model, mobile: Boolean): Boolean {
        val r = DownloadManager.Request(Uri.parse(m.url)).setTitle("Revisitly: an AI for this phone").setDescription(m.name).setAllowedOverMetered(mobile).setAllowedOverRoaming(false).setDestinationInExternalFilesDir(c, "brain", part(m).name)
        val id = runCatching { dm.enqueue(r) }.getOrElse { why = "Android could not begin to fetch it."; state = State.FAILED; return false }
        model = m; share = 0f; state = State.COMING; sp.edit { putString("model", m.id); putLong("get", id); putBoolean("mobile", mobile); remove("again") }; return true
    }
    /** A connection that broke off is no reason to bother somebody: after a while it begins again by itself, each time a little later. */
    private fun broke(text: String) {
        val n = sp.getInt("tries", 0); if (n >= PAUSES.size) return fail(text)
        sp.edit { remove("get"); putInt("tries", n + 1); putLong("again", System.currentTimeMillis() + PAUSES[n] * 1000L) }; share = 0f; state = State.AGAIN
    }
    /** Looks after it for as long as the app lives, whatever page is open. */
    private fun watch() { if (eye?.isActive != true) eye = scope.launch { while (true) { look(); if (!busy) break; delay(8000) } } }
    /** After the start of the app: something may still be on its way. */
    fun goOn() { if (sp.contains("get") || sp.contains("again")) watch() }
    /** Asks Android how far it is. When everything has arrived, every byte is checked. */
    suspend fun look() { if (state != State.CHECKING) looking.withLock { see() } }
    private suspend fun see() {
        val m = model ?: return; if (state == State.HERE) return; if (withContext(Dispatchers.IO) { file(m).length() == m.size }) { state = State.HERE; return }
        val id = sp.getLong("get", -1); if (id < 0) { val at = sp.getLong("again", 0); if (at == 0L) return; val left = at - System.currentTimeMillis(); if (left in 1..PAUSES.last() * 1000L) state = State.AGAIN else begin(m, sp.getBoolean("mobile", false)); return }
        val now = withContext(Dispatchers.IO) { runCatching { dm.query(DownloadManager.Query().setFilterById(id))?.use { q -> if (!q.moveToFirst()) null else { val n = { k: String -> q.getLong(q.getColumnIndexOrThrow(k)) }; Triple(n(DownloadManager.COLUMN_STATUS).toInt(), n(DownloadManager.COLUMN_REASON).toInt(), n(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR) to q.getString(q.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))) } } }.getOrNull() }
        if (sp.getLong("get", -1) != id) return; if (now == null) { drop(); return } // stopped in the list of downloads
        val (s, reason, more) = now; val (bytes, where) = more; share = (bytes.toFloat() / m.size).coerceIn(0f, 1f)
        when (s) {
            DownloadManager.STATUS_PAUSED -> state = if (reason == DownloadManager.PAUSED_QUEUED_FOR_WIFI || reason == DownloadManager.PAUSED_WAITING_FOR_NETWORK) State.WAITING else State.COMING
            DownloadManager.STATUS_PENDING, DownloadManager.STATUS_RUNNING -> state = State.COMING
            DownloadManager.STATUS_SUCCESSFUL -> { state = State.CHECKING; val whole = withContext(Dispatchers.IO) { runCatching { val f = Uri.parse(where).path?.let { File(it) } ?: part(m); f.length() == m.size && sum(f) == m.sum && f.renameTo(file(m)) }.getOrDefault(false) }; sp.edit { remove("get") }; runCatching { dm.remove(id) }; if (whole) { sp.edit { remove("tries") }; state = State.HERE } else { android.util.Log.w("Brain", "arrived damaged, $bytes bytes"); broke("It arrived damaged. Try again.") } }
            else -> { android.util.Log.w("Brain", "broke off: reason $reason after $bytes bytes, try ${sp.getInt("tries", 0) + 1}"); runCatching { dm.remove(id) }; if (reason == DownloadManager.ERROR_INSUFFICIENT_SPACE) fail("The phone has no room for it. It needs ${m.large}.") else broke("It did not arrive. Try again.") }
        }
    }
    private fun fail(text: String) { drop(); why = text; state = State.FAILED }
    private fun sum(f: File): String { val d = MessageDigest.getInstance("SHA-256"); f.inputStream().use { s -> val b = ByteArray(1 shl 20); while (true) { val n = s.read(b); if (n < 0) break; d.update(b, 0, n) } }; return d.digest().joinToString("") { "%02x".format(it) } }
    /** Everything of it goes from the phone. */
    fun drop() {
        val id = sp.getLong("get", -1); if (id >= 0) runCatching { dm.remove(id) }; sp.edit { clear() }; model = null; on = false; share = 0f; why = ""; state = State.NONE
        scope.launch(Dispatchers.IO) { one.withLock { free(); val keep = model?.id; dir?.listFiles()?.filter { keep == null || !it.name.startsWith(keep) }?.forEach { it.delete() }; c.cacheDir.resolve("brain").deleteRecursively() } }
    }

    // ---------- writing
    private val one = Mutex(); private var engine: Engine? = null; private var rest: Job? = null
    private fun free() { runCatching { engine?.close() }; engine = null }
    private fun start(m: Model) = engine ?: Engine(EngineConfig(file(m).path, Backend.CPU(), maxNumTokens = 2048, cacheDir = c.cacheDir.resolve("brain").apply { mkdirs() }.path)).also { try { it.initialize() } catch (x: Throwable) { it.close(); throw x }; engine = it }
    /** Can it be asked about this text? The smaller model writes only English well enough. */
    fun reads(text: String) = on && state == State.HERE && (model?.every == true || text.count { it.isLetter() && it > '\u024F' } * 10 < text.length)
    /** null: it gave no answer in five minutes, or could not. A phone needs seconds; GitHub's, without a graphics chip, writes one word in three. */
    suspend fun ask(rules: String, text: String): String? = withContext(Dispatchers.Default) { one.withLock {
        rest?.cancel(); val m = model ?: return@withLock null; val end = if (m.id.startsWith("qwen")) " /no_think" else "" // told twice, or it thinks aloud first
        withTimeoutOrNull(300_000) { runCatching { var all = ""
            start(m).createConversation(ConversationConfig(Contents.of(rules + end), samplerConfig = SamplerConfig(20, .9, .3, 7))).use { t -> t.sendMessageStream(text + end).collect { r -> all += r.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text } } }
            all.replace(THOUGHTS, "").trim() }.onFailure { android.util.Log.w("Brain", it.toString()); free() }.getOrNull() }.also { rest = scope.launch(Dispatchers.Default) { delay(30_000); one.withLock { free() } } }
    } }

    companion object {
        /** Seconds until it is tried again. */ private val PAUSES = intArrayOf(20, 60, 180, 480, 900)
        private val THOUGHTS = Regex("<think>.*?(</think>|$)", RegexOption.DOT_MATCHES_ALL); private const val FROM = "https://huggingface.co/litert-community/"
        val MODELS = listOf(
            Model("gemma-4-e2b", "Gemma 4 E2B", 2_481_831_936, "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415", 7_000_000_000, true, FROM + "gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"),
            Model("qwen3-1.7b", "Qwen3 1.7B", 977_184_032, "2a72330b504a6596d53a2c00923c57173b10f1b83e6a541213ffec08d1fc5de8", 5_200_000_000, false, FROM + "Qwen3-1.7B/resolve/main/Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm"))
    }
}
