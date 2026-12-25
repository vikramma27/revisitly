package com.revisitly.app.data

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.revisitly.app.BuildConfig
import com.revisitly.app.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The same library on every device, through a hidden file in the person's own Google Drive that only Revisitly can open. No server of ours. */
class Sync(private val c: Context, private val store: Store) {
    enum class State { OFF, IDLE, WORKING, WAITING, ERROR }
    var state by mutableStateOf(if (store.prefs.email.isEmpty()) State.OFF else State.IDLE); private set
    var error by mutableStateOf(""); private set
    /** Has Google sign-in been switched on for this app? One small public file says so, and which version is the newest. */
    var possible by mutableStateOf(store.prefs.email.isNotEmpty()); private set
    var newer by mutableStateOf<String?>(null); private set
    private val one = Mutex(); private var later: Job? = null; private var looked = 0L
    val on get() = store.prefs.email.isNotEmpty()

    suspend fun look() { if (System.currentTimeMillis() - looked < 3_600_000) return
        withContext(Dispatchers.IO) { runCatching { Json.parseToJsonElement(web("GET", HOME + "config.json", null).decodeToString()).jsonObject } }.onSuccess { o -> looked = System.currentTimeMillis(); if (o["googleAndroid"]?.jsonPrimitive?.booleanOrNull == true) possible = true; val a = o["android"] as? JsonObject; newer = a?.get("version")?.jsonPrimitive?.content?.takeIf { (a["code"]?.jsonPrimitive?.intOrNull ?: 0) > BuildConfig.VERSION_CODE } } }

    /** Shows Google's own sheet, then joins the libraries. */
    suspend fun signIn(a: ComponentActivity): Boolean = work { val key = token(a) ?: return@work false
        val me = Json.parseToJsonElement(web("GET", API + "drive/v3/about?fields=user(emailAddress,displayName)", key).decodeToString()).jsonObject.getValue("user").jsonObject; val mail = me["emailAddress"]?.jsonPrimitive?.content ?: throw IOException()
        withContext(Dispatchers.Main) { store.pref { copy(email = mail, name = me["displayName"]?.jsonPrimitive?.content?.substringBefore(' ') ?: "", synced = if (email == mail) synced else 0) } }; round(key); true }
    suspend fun now(a: ComponentActivity? = null): Boolean { if (!on) return false; return work { round(token(a) ?: return@work false); true } }
    /** A few seconds after the last change. */
    fun soon() { if (!on) return; later?.cancel(); later = store.scope.launch { delay(4000); now() } }
    fun signOut() { later?.cancel(); store.pref { copy(email = "", name = "", synced = 0) }; state = State.OFF; error = "" }
    /** Takes the copy out of Drive. */
    suspend fun forget(a: ComponentActivity): Boolean = work { val key = token(a) ?: return@work false; for (f in find(key)) web("DELETE", API + "drive/v3/files/$f", key); true }.also { if (it) signOut() }

    private suspend fun work(f: suspend () -> Boolean): Boolean = one.withLock {
        state = State.WORKING; error = ""
        try { val ok = withContext(Dispatchers.IO) { var n = 0; var r: Boolean? = null; while (r == null) { try { r = f() } catch (e: IOException) { if (e is Refused && e.code in 400..499 || ++n > 2) throw e; delay(1500L * n * n) } }; r }; state = if (on) State.IDLE else State.OFF; ok }
        catch (e: CancellationException) { state = if (on) State.IDLE else State.OFF; throw e }
        catch (e: Exception) {
            state = if (e is NeedsYou && on) State.WAITING else if (e is ApiException && e.statusCode == CommonStatusCodes.CANCELED) (if (on) State.IDLE else State.OFF) else State.ERROR
            error = when { state != State.ERROR -> ""; e is ApiException && e.statusCode == CommonStatusCodes.DEVELOPER_ERROR -> "Google sign-in is not switched on for this version yet."; e is IOException && e !is Refused || e is ApiException && e.statusCode == CommonStatusCodes.NETWORK_ERROR -> "No connection to Google right now. Your library is safe here."; else -> "Google did not answer as expected. Your library is safe here." }; false }
    }
    /** Fetch, join, write back what is new. Joining loses nothing, so two devices at the same moment are harmless: the next round settles it. */
    private suspend fun round(key: String) {
        store.awaitReady(); val found = find(key); val base = store.prefs.synced; var there: Library? = null
        for (f in found) runCatching { readLibrary(Json.parseToJsonElement(web("GET", API + "drive/v3/files/$f?alt=media", key).decodeToString())) }.getOrElse { if (it is IOException) throw it else null }?.let { l -> there = there?.let { merge(it, l) } ?: l }
        val all = withContext(Dispatchers.Main) { val l = there?.let { merge(store.lib, it, base) } ?: store.lib; val t = l.tidy(); store.set(t, quietly = true); t }
        if (there != all) { val text = all.write().toString().encodeToByteArray()
            if (found.isNotEmpty()) web("PATCH", UP + "/${found[0]}?uploadType=media", key, text, "application/json")
            else { val b = "revisitly" + System.nanoTime(); val head = "--$b\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n{\"name\":\"$NAME\",\"parents\":[\"appDataFolder\"]}\r\n--$b\r\nContent-Type: application/json\r\n\r\n"; web("POST", "$UP?uploadType=multipart", key, head.encodeToByteArray() + text + "\r\n--$b--".encodeToByteArray(), "multipart/related; boundary=$b") } }
        withContext(Dispatchers.Main) { store.pref { copy(synced = System.currentTimeMillis()) } }
    }
    private fun find(key: String) = Json.parseToJsonElement(web("GET", API + "drive/v3/files?spaces=appDataFolder&q=name%3D%27$NAME%27%20and%20trashed%3Dfalse&fields=files(id)&orderBy=createdTime", key).decodeToString()).jsonObject["files"]?.jsonArray?.map { it.jsonObject.getValue("id").jsonPrimitive.content } ?: emptyList()

    private class NeedsYou : Exception()
    private class Refused(val code: Int) : IOException("Google answered $code")
    /** A short-lived pass for the hidden folder and nothing else. Without a screen it only works when the person already said yes. */
    private suspend fun token(a: ComponentActivity?): String? {
        val r = Identity.getAuthorizationClient(a ?: c).authorize(AuthorizationRequest.builder().setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.appdata"))).build()).get()
        if (!r.hasResolution()) return r.accessToken ?: throw NeedsYou(); if (a == null) throw NeedsYou(); return ask(a, r).accessToken ?: throw NeedsYou()
    }
    private suspend fun ask(a: ComponentActivity, r: AuthorizationResult): AuthorizationResult = withContext(Dispatchers.Main) { suspendCancellableCoroutine { go ->
        var l: ActivityResultLauncher<IntentSenderRequest>? = null
        l = a.activityResultRegistry.register("revisitly-google", ActivityResultContracts.StartIntentSenderForResult()) { back -> l?.unregister(); runCatching { Identity.getAuthorizationClient(a).getAuthorizationResultFromIntent(back.data) }.fold({ if (go.isActive) go.resume(it) }, { if (go.isActive) go.resumeWithException(it) }) }
        go.invokeOnCancellation { a.runOnUiThread { l.unregister() } }; l.launch(IntentSenderRequest.Builder(r.pendingIntent!!.intentSender).build()) } }
    private suspend fun <T> Task<T>.get(): T = suspendCancellableCoroutine { go -> addOnSuccessListener { if (go.isActive) go.resume(it) }; addOnFailureListener { if (go.isActive) go.resumeWithException(it) }; addOnCanceledListener { go.cancel() } }

    private fun web(method: String, url: String, key: String?, body: ByteArray? = null, type: String? = null): ByteArray {
        val h = URL(url).openConnection() as HttpURLConnection
        try {
            h.connectTimeout = 15_000; h.readTimeout = 30_000; if (method == "PATCH") { h.requestMethod = "POST"; h.setRequestProperty("X-HTTP-Method-Override", "PATCH") } else h.requestMethod = method // this class has no PATCH of its own
            if (key != null) h.setRequestProperty("Authorization", "Bearer $key"); if (body != null) { h.doOutput = true; h.setRequestProperty("Content-Type", type); h.setFixedLengthStreamingMode(body.size); h.outputStream.use { it.write(body) } }
            if (h.responseCode !in 200..299) throw if (h.responseCode == 401) NeedsYou() else Refused(h.responseCode); return h.inputStream?.use { it.readBytes() } ?: ByteArray(0)
        } finally { h.disconnect() }
    }
    companion object { const val HOME = "https://vikramma27.github.io/revisitly/"; private const val API = "https://www.googleapis.com/"; private const val UP = API + "upload/drive/v3/files"; private const val NAME = "revisitly-library.json" }
}
