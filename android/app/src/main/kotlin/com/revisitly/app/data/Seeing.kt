package com.revisitly.app.data

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Reads the words in pictures and scanned pages, on the phone itself. Free, and nothing leaves the phone. Without Google's helper on the phone it finds nothing, and all else works. */
object Seeing {
    suspend fun read(b: Bitmap): String = withContext(Dispatchers.IO) { runCatching { val r = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS); try { Tasks.await(r.process(InputImage.fromBitmap(b, 0)), 12, TimeUnit.SECONDS).text } finally { r.close() } }.getOrDefault("") }
}
