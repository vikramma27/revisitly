package com.revisitly.app.data

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import kotlin.random.Random

/** Sounds made on the spot from noise and a few tones: a page being folded, wings, a soft note. No recordings. The same as web/app/sound.js. */
class Sound(private val c: Context, private val store: Store) {
    private val pool = SoundPool.Builder().setMaxStreams(5).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build(); private val ids = HashMap<String, Int>()
    fun load() { val dir = File(c.cacheDir, "sound3").apply { mkdirs() }; for ((n, make) in MADE) { val f = File(dir, "$n.wav"); if (!f.exists()) { val t = File(dir, "$n.new"); t.writeBytes(wav(Take().apply(make).data)); t.renameTo(f) }; synchronized(ids) { ids[n] = pool.load(f.path, 1) } } }
    fun play(name: String) { if (store.prefs.sound) synchronized(ids) { ids[name] }?.let { pool.play(it, 1f, 1f, 1, 0, 1f) } }

    private class Take { // half a second to two seconds of sound, 32000 numbers each second
        val data = FloatArray((RATE * 2.2).toInt()); private val r = Random(5)
        fun hiss(at: Double, long: Double, from: Double, to: Double, loud: Double, q: Double = 1.2) { var l = 0.0; var x1 = 0.0; var x2 = 0.0; var y1 = 0.0; var y2 = 0.0; val n = (long * RATE).toInt(); val o = (at * RATE).toInt()
            for (i in 0 until n) { if (o + i >= data.size) break; val u = i.toDouble() / n; val f = from * (to / from).pow(u); val w = 2 * PI * f / RATE; val a = sin(w) / (2 * q); l = l * .55 + (r.nextDouble() * 2 - 1) * .45; val y = (a * l - a * x2 + 2 * cos(w) * y1 - (1 - a) * y2) / (1 + a); x2 = x1; x1 = l; y2 = y1; y1 = y; data[o + i] += (y * loud * if (u < .2) u / .2 else (.0001 / loud).pow((u - .2) / .8)).toFloat() } }
        fun tone(at: Double, f: Double, long: Double, loud: Double) { for ((k, v) in listOf(1.0 to 1.0, 2.76 to .22, 5.4 to .07)) { val o = (at * RATE).toInt(); val n = (long / sqrt(k) * RATE).toInt(); for (i in 0 until n) { if (o + i >= data.size) break; val t = i / RATE; data[o + i] += (sin(2 * PI * f * k * t) * loud * v * if (t < .006) t / .006 else (.0001).pow((t - .006) / (long / sqrt(k)))).toFloat() } } }
    }
    private fun wav(d: FloatArray): ByteArray { var end = d.size; while (end > 1 && abs(d[end - 1]) < .0004f) end--; val b = ByteBuffer.allocate(44 + end * 2).order(ByteOrder.LITTLE_ENDIAN); b.put("RIFF".toByteArray()).putInt(36 + end * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(RATE.toInt()).putInt(RATE.toInt() * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(end * 2); for (i in 0 until end) b.putShort((d[i].coerceIn(-1f, 1f) * 32000).toInt().toShort()); return b.array() }
    private companion object {
        const val RATE = 32000.0; val N = doubleArrayOf(392.0, 440.0, 523.25, 587.33, 659.25, 783.99) // a five-tone scale: any two of them sound well together
        val MADE: Map<String, Take.() -> Unit> = mapOf(
            "crease" to { hiss(0.0, .07, 3650.0, 5600.0, .34, .8); hiss(.012, .03, 1500.0, 900.0, .12, 1.4) }, "fold" to { for (i in 0..4) hiss(i * .1 + i % 2 * .02, .09 + i % 3 * .02, 2600.0 + i * 500, 5200.0 + i * 300, .5 - i * .05, .8) }, "open" to { for (i in 0..3) hiss(.12 + i * .12, .12, 5200.0 - i * 600, 2400.0, .38, .8) }, "wings" to { for (i in 0..5) hiss(i * .13, .11, 420.0, 190.0, .9 * exp(-i * .34), .9) },
            "clear" to { tone(0.0, N[2], 1.3, .2); tone(.09, N[4], 1.5, .17) }, "hazy" to { tone(0.0, N[1], 1.1, .17) }, "gone" to { tone(0.0, N[0] / 2, 1.0, .2) }, "end" to { intArrayOf(0, 2, 3, 5).forEachIndexed { i, n -> tone(i * .12, N[n], 1.6, .14) } }, "tap" to { hiss(0.0, .035, 3800.0, 2600.0, .2, .7) }, "bud0" to { tone(0.0, N[0], .9, .1) }, "bud1" to { tone(0.0, N[2], .9, .1) }, "bud2" to { tone(0.0, N[4], .9, .1) }, "bud3" to { tone(0.0, N[5], .9, .1) })
    }
}
