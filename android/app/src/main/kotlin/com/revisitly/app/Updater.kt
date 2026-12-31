package com.revisitly.app

import android.app.*
import android.app.job.*
import android.content.*
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import com.revisitly.app.core.Release
import com.revisitly.app.data.noRoom
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * New versions, straight from the project's releases on GitHub. The app reads one small file there; if it names a newer version, that is fetched, checked byte for byte, and handed to Android.
 * Android puts the new version over the old one: same name, same signature, so the library, the files and the settings stay where they are. A file that is not signed with our key is refused twice, here and by Android.
 */
class Updater(private val app: Revisitly) {
    enum class State { REST, LOOKING, COMING, CHECKING, INSTALLING }
    enum class Word { HERE, READY, DONE }
    private val sp = app.getSharedPreferences("updates", Context.MODE_PRIVATE); private val one = Mutex(); private var work: Job? = null
    var state by mutableStateOf(State.REST); private set
    /** How much has arrived, 0 to 1. */ var share by mutableFloatStateOf(0f); private set
    /** What went wrong, in words for the person. */ var why by mutableStateOf(""); private set
    /** The newest version there is, as far as this phone knows; it may be the one that runs. */ var latest by mutableStateOf(sp.getString("latest", null)?.let(Release::read)); private set
    var looked by mutableLongStateOf(sp.getLong("looked", 0)); private set
    /** It looks for new versions without being asked. */ var look by mutableStateOf(sp.getBoolean("look", true)); private set
    /** It also puts them in place without being asked. */ var self by mutableStateOf(sp.getBoolean("self", false)); private set
    /** Also over a connection that may cost money. */ var mobile by mutableStateOf(sp.getBoolean("mobile", false)); private set
    /** Something worth saying when the app is open. */ var word by mutableStateOf<Word?>(null); private set
    val newer get() = latest?.takeIf { it.code > MINE && it.sdk <= Build.VERSION.SDK_INT }
    /** A new version that this phone is too old for. */ val tooOld get() = latest?.let { it.code > MINE && it.sdk > Build.VERSION.SDK_INT } == true
    private val dir get() = File(app.noBackupFilesDir, "update").apply { mkdirs() }
    private fun file(r: Release) = File(dir, "${r.code}.apk"); private fun part(r: Release) = File(dir, "${r.code}-${r.sum.take(12)}.part")
    private val base get() = if (BuildConfig.APPLICATION_ID.endsWith(".bench")) sp.getString("base", AT)!! else AT // the build for trying things out may be shown another place
    /** The person allowed the app to install (Android asks for that once, in its settings). */ fun may() = app.packageManager.canRequestPackageInstalls()
    /** Android 12 and newer let an app replace itself without a question. */ val silent get() = Build.VERSION.SDK_INT >= 31 && may() && sp.getLong("asks", 0) != latest?.code
    val metered get() = app.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
    val busy get() = state != State.REST

    // ---------- what the person chooses
    fun lookBySelf(on: Boolean) { look = on; if (!on) self = false; keep(); plan(); think() }
    fun installBySelf(on: Boolean) { self = on; if (on) look = true; keep(); plan(); think(); if (on && newer != null) soon() }
    fun overMobile(on: Boolean) { mobile = on; keep() }
    private fun keep() = sp.edit { putBoolean("look", look); putBoolean("self", self); putBoolean("mobile", mobile) }

    // ---------- looking
    /** After the start of the app: what was put in place, and whether there is something newer. */
    suspend fun begin() {
        val knew = sp.getLong("knew", 0); val fresh = if (knew > 0) knew < MINE else app.packageManager.getPackageInfo(app.packageName, 0).let { it.lastUpdateTime > it.firstInstallTime }
        if (knew != MINE) sp.edit { putLong("knew", MINE); if (fresh && app.store.prefs.started) putBoolean("done", true) }
        tidy(); plan(); think(); work()
    }
    /** Looks now. [asked]: by the person, who also wants to hear when it did not work. */
    suspend fun look(asked: Boolean): Boolean {
        if (!asked && (!look || !Release.due(looked, System.currentTimeMillis()))) return true; if (busy) return true; state = State.LOOKING; if (asked) why = ""
        try {
            val t = withContext(Dispatchers.IO) { val h = open("$base/latest/download/update.json"); try { when (h.responseCode) { 200 -> h.inputStream.use { i -> val b = i.readNBytesUpTo(100_000); b.decodeToString() }; 404 -> ""; else -> throw IOException("${h.responseCode}") } } finally { h.disconnect() } }
            val r = Release.read(t); if (t.isNotEmpty() && r == null) throw IOException("not understood") // 404: a release without this file; there is nothing to fetch
            looked = System.currentTimeMillis(); if (r != null) latest = r; sp.edit { putLong("looked", looked); if (r != null) putString("latest", t) }; return true
        } catch (e: IOException) { android.util.Log.w(TAG, "looking: $e"); if (asked) why = "GitHub could not be reached. Try again when you have a connection."; return false } finally { state = State.REST; think() }
    }
    private fun java.io.InputStream.readNBytesUpTo(most: Int): ByteArray { val o = java.io.ByteArrayOutputStream(); val b = ByteArray(8192); while (o.size() < most) { val n = read(b); if (n < 0) break; o.write(b, 0, n) }; return o.toByteArray() }
    private fun open(url: String, from: Long = 0) = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 20_000; readTimeout = 30_000; useCaches = false; setRequestProperty("User-Agent", "Revisitly"); setRequestProperty("Accept-Encoding", "identity"); if (from > 0) setRequestProperty("Range", "bytes=$from-") }

    // ---------- fetching
    private var ready by mutableStateOf(0L)
    /** The new version lies on this phone, checked. */ val here get() = latest.let { it != null && ready == it.code }
    /** Fetches it, going on where it stopped, and checks it. false: it is not here; [why] says the reason. */
    private suspend fun fetch(r: Release): Boolean = one.withLock {
        if (here && withContext(Dispatchers.IO) { file(r).length() == r.size }) return@withLock true; ready = 0; why = ""; state = State.COMING
        try {
            withContext(Dispatchers.IO) {
                dir.listFiles()?.forEach { if (it != part(r) && it != file(r)) it.delete() }; val p = part(r)
                if (file(r).length() != r.size) {
                    if (dir.usableSpace < 2 * r.size - p.length() + 50_000_000) throw Trouble("The phone has no room for it. It needs about ${(2 * r.size + 50_000_000) / 1_000_000} MB for a moment.")
                    var turn = 0
                    while (p.length() < r.size) try { bring(r, p) } catch (e: IOException) { if (noRoom(e)) throw e; android.util.Log.w(TAG, "broke off at ${p.length()}: $e"); if (turn >= PAUSES.size) throw e; delay(PAUSES[turn++] * 1000L) }
                    withContext(Dispatchers.Main) { state = State.CHECKING }
                    if (p.length() != r.size || sum(p) != r.sum) { p.delete(); throw Trouble("The file arrived damaged and was thrown away. Try again.") }
                    if (!p.renameTo(file(r))) throw IOException("not renamed")
                }
                strange(file(r), r)?.let { file(r).delete(); android.util.Log.w(TAG, "refused: $it"); throw Trouble("This file is not a version of Revisitly made by us, so it was thrown away.") }
            }
            ready = r.code; true
        } catch (e: Trouble) { why = e.message!!; false } catch (e: IOException) { android.util.Log.w(TAG, "fetching: $e"); why = if (noRoom(e)) "The phone has no room for it." else "The connection broke off. What has arrived is kept; try again."; false } finally { state = State.REST; share = 0f; think() }
    }
    private class Trouble(text: String) : Exception(text)
    private suspend fun bring(r: Release, p: File) {
        val have = p.length(); val h = open("$base/download/${r.tag}/${r.file}", have)
        try {
            val at = Release.goesOn(h.responseCode, h.getHeaderField("Content-Range"), have) ?: run { if (have > 0) p.delete(); throw IOException("answer ${h.responseCode}") }
            java.io.FileOutputStream(p, at > 0).use { o -> h.inputStream.use { i -> val b = ByteArray(1 shl 16); var all = at; var said = 0L
                while (true) { currentCoroutineContext().ensureActive(); val n = i.read(b); if (n < 0) break; all += n; if (all > r.size) { o.close(); p.delete(); throw IOException("too long") }; o.write(b, 0, n); if (all - said > r.size / 200) { said = all; withContext(Dispatchers.Main) { share = all.toFloat() / r.size } } } } }
            if (p.length() < r.size) throw IOException("too short")
        } finally { h.disconnect() }
    }
    private fun sum(f: File): String { val d = MessageDigest.getInstance("SHA-256"); f.inputStream().use { s -> val b = ByteArray(1 shl 16); while (true) { val n = s.read(b); if (n < 0) break; d.update(b, 0, n) } }; return d.digest().joinToString("") { "%02x".format(it) } }
    /** Is it really this app, the version it claims to be, and signed with the same key as the one that runs? null: yes. */
    private fun strange(f: File, r: Release): String? { val m = app.packageManager; val got = m.getPackageArchiveInfo(f.path, FLAGS) ?: return "not an app"
        if (got.packageName != app.packageName) return "another app, ${got.packageName}"; if (got.longVersionCode != r.code || r.code < MINE) return "version ${got.longVersionCode}"
        val theirs = keys(got); return if (theirs.isEmpty() || theirs == keys(m.getPackageInfo(app.packageName, FLAGS))) null else "another key" } // where Android does not tell the key of a file, Android itself still compares it
    @Suppress("DEPRECATION") private fun keys(p: PackageInfo): Set<String> = (p.signingInfo?.apkContentsSigners ?: p.signatures).orEmpty().map { it.toCharsString() }.toSet()

    // ---------- putting it in place
    /** The person wants it now: fetch, then install. */
    fun now(again: Boolean = false) { val r = (if (again) latest?.takeIf { it.code == MINE } else newer) ?: return; if (work?.isActive == true) return; sp.edit { remove("want") }; work = app.scope.launch { if (fetch(r)) install(r, false) } }
    fun stop() { work?.cancel(); work = null }
    /** The way to the switch in Android's settings. Some phones end the app when it is used: it is noted that the person wants to go on. */
    fun ask(from: Context) { sp.edit(commit = true) { putLong("want", System.currentTimeMillis()) }; val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + app.packageName)); runCatching { from.startActivity(i) }.onFailure { runCatching { from.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) } } }
    /** Comes back from there a moment ago, and has allowed it. */
    fun wanted() = may() && sp.getLong("want", 0).let { it > 0 && System.currentTimeMillis() - it in 0..600_000 }
    fun forgo() = sp.edit { remove("want") }

    /** [quiet]: nobody is there. Then it must not begin while somebody uses the app, and must not ask. */
    private suspend fun install(r: Release, quiet: Boolean) {
        if (!may() || quiet && app.open > 0) return; state = State.INSTALLING; why = ""; asking = false; app.store.awaitReady(); app.store.flush()
        if (app.store.broken) { state = State.REST; why = "Your newest changes are not kept yet, because the phone has no room. Make room first."; return }
        sp.edit(commit = true) { putLong("by", r.code); putBoolean("quiet", quiet) } // this process may end at any moment from here on
        val e = withContext(Dispatchers.IO) { runCatching {
            app.store.before(); val i = app.packageManager.packageInstaller; i.mySessions.forEach { runCatching { i.abandonSession(it.sessionId) } }
            val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(app.packageName); setSize(r.size); if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED) }
            val id = i.createSession(p); try { i.openSession(id).use { s -> s.openWrite("revisitly.apk", 0, r.size).use { o -> file(r).inputStream().use { it.copyTo(o, 1 shl 16) }; s.fsync(o) }
                if (quiet && app.open > 0) { s.abandon(); return@runCatching false }
                s.commit(PendingIntent.getBroadcast(app, id, Intent(app, Updated::class.java).setAction(Updated.STATUS), PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)).intentSender) } } catch (e: Exception) { runCatching { i.abandonSession(id) }; throw e }; true } }
        if (e.getOrNull() != true) { state = State.REST; e.exceptionOrNull()?.let { android.util.Log.w(TAG, "installing: $it"); if (!quiet) why = if (noRoom(it)) "The phone has no room to install it." else "Android could not install it. Try again." } }
    }
    private var asking = false
    /** What Android says about it. When it worked, this process is gone and [replaced] is called instead. */
    fun status(i: Intent) {
        val s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE); val quiet = sp.getBoolean("quiet", false); android.util.Log.i(TAG, "Android says $s ${i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
        if (s == PackageInstaller.STATUS_SUCCESS) return
        if (s == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val ask = IntentCompat.getParcelableExtra(i, Intent.EXTRA_INTENT, Intent::class.java)
            if (ask != null && !quiet && app.open > 0) { asking = true; runCatching { app.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { state = State.REST; why = "Android could not ask you. Try again." }; return }
            // This phone wants to ask, and nobody is there: it is said once, and the next touch goes on.
            sp.edit { putLong("asks", latest?.code ?: 0) }; val id = i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1); runCatching { app.packageManager.packageInstaller.abandonSession(id) }; state = State.REST; think(); tell(); return
        }
        state = State.REST; think(); if (quiet) return
        why = when (s) { PackageInstaller.STATUS_FAILURE_ABORTED -> ""; PackageInstaller.STATUS_FAILURE_STORAGE -> "The phone has no room to install it."; PackageInstaller.STATUS_FAILURE_BLOCKED -> "This phone does not let apps be installed. Somebody who manages it may have switched that off."; PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "Android says that this version does not fit this phone."; else -> "Android could not install it. Try again." }
    }
    /** The app is in front again although Android had asked: the question was left without an answer. */
    fun back() { if (asking && state == State.INSTALLING) app.scope.launch { delay(2_500); if (asking && app.seen && state == State.INSTALLING) { asking = false; state = State.REST } } }

    /** The new version has taken the place of the old one, and runs for the first time. */
    fun replaced() { val by = sp.getLong("by", 0) == MINE; sp.edit(commit = true) { if (sp.getLong("knew", 0) != MINE) { putLong("knew", MINE); putBoolean("done", true) }; remove("by"); remove("asks"); remove("want") }; tidy(); plan(); think()
        if (by) show("Revisitly is now ${BuildConfig.VERSION_NAME}", "Everything you saved is still here.", "today") }
    private fun tidy() { app.scope.launch(Dispatchers.IO) { one.withLock { dir.listFiles()?.forEach { f -> if ((f.name.takeWhile { it.isDigit() }.toLongOrNull() ?: 0) <= MINE) f.delete() } }; val r = newer; if (r != null && file(r).length() == r.size) withContext(Dispatchers.Main) { ready = r.code; think() } } }

    // ---------- by itself
    /** Looks, fetches and installs, as far as the person wants that without being asked. */
    suspend fun work() {
        look(false); val r = newer ?: return; if (!self) { if (look && app.open == 0) tell(); return }
        if (!here && metered && !mobile) return soon(true); if (busy || !fetch(r)) return; if (!silent) { think(); if (app.open == 0) tell(); return }; if (app.open > 0) soon() else install(r, true)
    }
    /** Once a day, whenever it suits the phone. It costs a second. */
    private fun plan() { val j = app.getSystemService(JobScheduler::class.java); if (!look) { j.cancel(DAILY); j.cancel(SOON); return }
        if (j.getPendingJob(DAILY) == null) runCatching { j.schedule(JobInfo.Builder(DAILY, ComponentName(app, UpdateJob::class.java)).setPeriodic(86_400_000).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build()) } }
    /** Later, when the app is likely to be left, or when there is Wi-Fi. */
    private fun soon(wifi: Boolean = false) { val j = app.getSystemService(JobScheduler::class.java); runCatching { j.schedule(JobInfo.Builder(SOON, ComponentName(app, UpdateJob::class.java)).setRequiredNetworkType(if (wifi) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(if (wifi) 0 else 20 * 60_000L).setPersisted(true).build()) } }

    // ---------- saying it
    private fun think() { val r = newer; word = if (sp.getBoolean("done", false)) Word.DONE else if (r == null || sp.getLong("said", 0) == r.code || !look) null else if (!self) Word.HERE else if (here && !silent) Word.READY else null }
    /** It was said; not a second time. */
    fun said() { sp.edit { if (word == Word.DONE) remove("done") else putLong("said", newer?.code ?: 0) }; app.getSystemService(NotificationManager::class.java).cancel(NOTE); word = null; think() }
    private fun tell() { val r = newer ?: return; if (sp.getLong("told", 0) == r.code) return; if (show(if (here) "Revisitly ${r.version} is ready" else "Revisitly ${r.version} is here", if (here) "Touch to install it. Everything you saved stays." else "Touch to see what is new.", "update")) sp.edit { putLong("told", r.code) } }
    private fun show(title: String, text: String, go: String): Boolean { val m = app.getSystemService(NotificationManager::class.java); if (Reminder.mustAsk(app) || !m.areNotificationsEnabled()) return false
        m.createNotificationChannel(NotificationChannel(ROOM, "New versions", NotificationManager.IMPORTANCE_LOW).apply { description = "When there is a new version of Revisitly, and when it was installed"; setShowBadge(false) })
        m.notify(NOTE, Notification.Builder(app, ROOM).setSmallIcon(R.drawable.ic_bird).setColor(0xFFC5341A.toInt()).setContentTitle(title).setContentText(text).setAutoCancel(true).setTimeoutAfter(3 * 86_400_000L)
            .setContentIntent(PendingIntent.getActivity(app, 70, Intent(app, MainActivity::class.java).putExtra("go", go).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()); return true }

    companion object {
        const val AT = "https://github.com/vikramma27/revisitly/releases"; val MINE = BuildConfig.VERSION_CODE.toLong(); const val DAILY = 77; const val SOON = 78
        private const val TAG = "Updater"; private const val ROOM = "versions"; private const val NOTE = 7; private val PAUSES = intArrayOf(2, 5, 15, 40)
        @Suppress("DEPRECATION") private const val FLAGS = PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
    }
}

/** Android tells how an installation goes, and that this version has replaced the one before. */
class Updated : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { val app = c.applicationContext as Revisitly; if (i.action == STATUS) app.updates.status(i) else if (i.action == Intent.ACTION_MY_PACKAGE_REPLACED) app.updates.replaced() }
    companion object { const val STATUS = "com.revisitly.app.INSTALL" }
}
/** Once a day, without anybody watching. */
class UpdateJob : JobService() {
    private var job: Job? = null
    override fun onStartJob(p: JobParameters): Boolean { val app = application as Revisitly; job = app.scope.launch { delay(50); app.store.awaitReady(); app.updates.work(); jobFinished(p, false) }; return true }
    override fun onStopJob(p: JobParameters): Boolean { job?.cancel(); return true }
}
