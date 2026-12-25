package com.revisitly.app.data

import com.revisitly.app.core.Words
import com.revisitly.app.core.change
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** Fetches a saved page once, on this phone: its real title, and its words without the clutter, so that it can be read without a connection. */
class Reader(private val store: Store) {
    class Page(val title: String, val about: String, val text: String)
    private val one = Mutex(); private val tried = HashSet<String>()

    /** Everything saved that has no copy yet, the newest first. Quietly does nothing without a connection. */
    fun catchUp() { store.scope.launch { one.withLock { store.awaitReady(); for (i in store.lib.items.values.filter { it.del == 0L && it.kind == "link" && it.id !in tried }.sortedByDescending { it.at }.take(12)) { if (store.page(i.id).exists() || !store.prefs.copies && "title" in i.t) continue; tried += i.id; fetchFor(i.id) } } } }

    suspend fun fetchFor(id: String): Boolean {
        val i = store.item(id) ?: return false; val p = runCatching { fetch(i.url) }.getOrNull() ?: return false; val guess = Words.titleFrom(i.url)
        withContext(Dispatchers.IO) { store.page(id).writeText(if (store.prefs.copies) p.text else "") }
        // The person's own words always stay; only a title that was guessed from the address gives way to the real one.
        store.item(id)?.let { n -> if (p.title.isNotEmpty() && (n.title.isBlank() || n.title == guess)) store.edit(id) { copy(title = p.title.take(300)) }; if (n.gist.isEmpty() && p.about.length in 40..400 && !p.about.startsWith(p.title)) store.edit(id) { copy(gist = p.about) } }
        return true
    }
    suspend fun fetch(url: String): Page? = withContext(Dispatchers.IO) {
        if (Words.videoId(url).isNotEmpty()) { val o = Json.parseToJsonElement(get("https://www.youtube.com/oembed?format=json&url=" + Words.encode(url), 1 shl 18)?.body?.decodeToString() ?: return@withContext null).jsonObject; return@withContext Page(o["title"]?.jsonPrimitive?.content ?: "", "", "") }
        val r = get(url.replaceFirst(Regex("^http:", RegexOption.IGNORE_CASE), "https:"), 4 shl 20) ?: return@withContext null; if (!r.type.contains("html")) return@withContext Page("", "", ""); read(Jsoup.parse(ByteArrayInputStream(r.body), Regex("charset=([^; \\t]+)").find(r.type)?.groupValues?.get(1)?.trim('"')?.takeIf { runCatching { java.nio.charset.Charset.isSupported(it) }.getOrDefault(false) }, url))
    }
    private class Got(val body: ByteArray, val type: String)
    private fun get(url: String, most: Int): Got? {
        var at = URL(url)
        repeat(6) {
            if (at.protocol != "https") return null; val c = at.openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false; c.connectTimeout = 12_000; c.readTimeout = 20_000; c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Mobile Safari/537.36"); c.setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*;q=0.5")
                when (c.responseCode) {
                    in 300..399 -> { val to = URL(at, c.getHeaderField("Location") ?: return null); at = if (to.protocol == "http") URL("https" + to.toString().drop(4)) else to }
                    200 -> { val o = java.io.ByteArrayOutputStream(); val b = ByteArray(1 shl 15); c.inputStream.use { while (true) { val n = it.read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > most) break } }; return Got(o.toByteArray(), (c.contentType ?: "text/html").lowercase(Locale.ROOT)) }
                    else -> return null
                }
            } finally { c.disconnect() }
        }
        return null
    }

    companion object {
        private const val CLUTTER = "script,style,noscript,template,svg,iframe,form,button,input,select,nav,footer,aside,dialog,[hidden],[aria-hidden=true],[role=navigation],[role=complementary],[role=dialog],[class*=cookie],[class*=newsletter],[class*=related],[class*=share],[class*=comment],[class*=promo],[id*=comment],[class*=sidebar],[class*=breadcrumb]"
        private fun Document.meta(vararg k: String) = k.firstNotNullOfOrNull { n -> selectFirst("meta[property=$n],meta[name=$n]")?.attr("content")?.trim()?.takeIf { it.isNotEmpty() } } ?: ""
        fun read(d: Document): Page {
            val house = d.meta("og:site_name"); var title = d.meta("og:title", "twitter:title").ifEmpty { d.title().trim() }; if (house.isNotEmpty()) for (s in listOf(" - ", " | ", " – ", " — ", " · ")) title = title.removeSuffix(s + house)
            val about = d.meta("og:description", "description", "twitter:description"); d.select(CLUTTER).remove()
            val best = d.select("article,[role=main],main,[itemprop=articleBody]").maxByOrNull { words(it) }?.takeIf { words(it) > 400 } ?: run {
                val score = HashMap<Element, Int>(); for (p in d.select("p")) { val n = p.text().length; if (n < 50) continue; p.parent()?.let { score[it] = (score[it] ?: 0) + n; it.parent()?.let { g -> score[g] = (score[g] ?: 0) + n / 2 } } }; score.maxByOrNull { it.value }?.key }
            val out = StringBuilder(); if (best != null) walk(best, out); val text = out.toString().trim(); return Page(title, about, if (text.length < 300) "" else text.take(400_000))
        }
        private fun words(e: Element) = e.select("p").sumOf { it.text().length }
        /** One block a line: "# " a heading, "- " a point of a list, "> " a quotation, "` " code, otherwise a paragraph. */
        private fun walk(e: Element, out: StringBuilder) {
            fun line(sign: String, s: String) { val t = s.trim(); if (t.isNotEmpty()) out.append(sign).append(t).append('\n') }
            for (k in e.children()) when (k.normalName()) {
                "h1", "h2", "h3", "h4" -> line("# ", k.text()); "p" -> line("", k.text()); "blockquote" -> line("> ", k.text()); "pre" -> k.wholeText().trimEnd().lines().take(200).forEach { line("` ", it.ifBlank { " " }) }
                "ul", "ol" -> k.children().filter { it.normalName() == "li" }.forEach { line("- ", it.text()) }; "header", "figure", "table", "picture", "img", "video", "audio" -> Unit
                else -> if (k.select("p,h2,h3,ul,ol,blockquote,pre").isNotEmpty()) walk(k, out) else if (k.text().length > 80) line("", k.text())
            }
        }
    }
}
