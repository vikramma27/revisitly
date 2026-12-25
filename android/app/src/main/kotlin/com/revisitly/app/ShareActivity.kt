package com.revisitly.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import com.revisitly.app.core.Words
import com.revisitly.app.ui.*
import kotlinx.coroutines.launch

/** What another app shares: only the sheet comes up, over that app. Nothing of the world is loaded for it. */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge(); val app = application as Revisitly; app.tick(); val desk = ShareDesk(app, this)
        setContent { CompositionLocalProvider(LocalLook provides lookAt(if (app.night) 1f else 0f)) { Box(Modifier.fillMaxSize()) { Sheets(desk); PaperFlight(desk); Saying(desk, false) } } }
        val i = intent; lifecycleScope.launch { app.store.awaitReady(); app.sound.load(); val uris = IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java) ?: listOfNotNull(IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java))
            val text = (i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT) ?: i.getCharSequenceExtra(Intent.EXTRA_TEXT))?.toString()?.trim().orEmpty(); val subject = i.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty(); val s = Words.shared(text)
            if (text.isEmpty() && uris.isEmpty()) { finish(); return@launch }; app.store.prefs.let { if (!it.started && app.store.lib.topics.isEmpty()) app.store.addTopic("My first topic", 0) }
            desk.save(if (uris.isNotEmpty()) "" else s.url.ifEmpty { text }, if (uris.isEmpty() && s.url.isNotEmpty()) subject.ifEmpty { s.rest.takeIf { it.length < 160 }.orEmpty() } else "", if (uris.isNotEmpty()) text else if (s.url.isNotEmpty() && (subject.isNotEmpty() || s.rest.length >= 160)) s.rest.takeIf { it != subject }.orEmpty() else "", uris = uris, onClose = { if (!desk.saved) finish() }) }
    }
    override fun onStop() { super.onStop(); (application as Revisitly).let { a -> a.scope.launch { a.store.flush() } } }
}
