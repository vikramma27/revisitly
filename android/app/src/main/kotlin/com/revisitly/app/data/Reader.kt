package com.revisitly.app.data

import com.revisitly.app.core.Block
import com.revisitly.app.core.Kinds
import com.revisitly.app.core.Words
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** Fetches what a saved address leads to, once, on this phone: its title, its picture, and its words without the clutter, so that it can be read without a connection. */
class Reader {
    /** [picture]: addresses of its picture, the best first. [file]: the address leads to a file, this is it. */
    class Page(val title: String, val about: String, val text: String, val by: String = "", val picture: List<String> = emptyList(), val secs: Double = 0.0, val file: ByteArray? = null, val type: String = "")

    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun json(url: String): JsonObject? = runCatching { Json.parseToJsonElement(get(url, 1 shl 20)?.body?.decodeToString() ?: return null).jsonObject }.getOrNull()
    fun bytes(url: String, most: Int): ByteArray? = get(url.replaceFirst(Regex("^http:", RegexOption.IGNORE_CASE), "https:"), most)?.takeIf { it.type.startsWith("image/") }?.body
    /** What a saved address leads to: title, words, picture, length. null: not reachable now. */
    suspend fun fetch(url: String): Page? = withContext(Dispatchers.IO) {
        val yt = Words.videoId(url); val place = Kinds.placeOf(url)
        if (yt.isNotEmpty()) { val o = json("https://www.youtube.com/oembed?format=json&url=" + Words.encode("https://www.youtube.com/watch?v=$yt")) ?: return@withContext null; val secs = runCatching { get("https://www.youtube.com/watch?v=$yt", 2 shl 20)?.body?.decodeToString()?.let { Regex("\"lengthSeconds\":\"(\\d+)\"").find(it)?.groupValues?.get(1)?.toDouble() } }.getOrNull() ?: 0.0
            return@withContext Page(o.s("title"), "", "", o.s("author_name"), listOf("https://i.ytimg.com/vi/$yt/maxresdefault.jpg", "https://i.ytimg.com/vi/$yt/hqdefault.jpg"), secs) }
        val told = mapOf("Vimeo" to "https://vimeo.com/api/oembed.json?width=960&url=", "Spotify" to "https://open.spotify.com/oembed?url=", "SoundCloud" to "https://soundcloud.com/oembed?format=json&url=", "TikTok" to "https://www.tiktok.com/oembed?url=")[place]
        if (told != null) json(told + Words.encode(url))?.let { o -> return@withContext Page(o.s("title"), Jsoup.parse(o.s("description")).text().take(400), "", o.s("author_name").ifEmpty { place }, listOf(o.s("thumbnail_url")).filter { it.isNotEmpty() }, o.s("duration").toDoubleOrNull() ?: 0.0) }
        val r = get(url.replaceFirst(Regex("^http:", RegexOption.IGNORE_CASE), "https:").replace("//arxiv.org/abs/", "//arxiv.org/pdf/"), 24 shl 20) ?: return@withContext null
        if (r.type.contains("pdf") || r.type.startsWith("image/")) return@withContext Page("", "", "", file = r.body, type = r.type); if (!r.type.contains("html")) return@withContext Page("", "", "")
        read(Jsoup.parse(ByteArrayInputStream(r.body), Regex("charset=([^; \\t]+)").find(r.type)?.groupValues?.get(1)?.trim('"')?.takeIf { runCatching { java.nio.charset.Charset.isSupported(it) }.getOrDefault(false) }, url))
    }
    private class Got(val body: ByteArray, val type: String)
    private fun get(url: String, most: Int): Got? {
        var at = URL(url)
        repeat(6) {
            if (at.protocol != "https") return null; val c = at.openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false; c.connectTimeout = 12_000; c.readTimeout = 20_000; c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Mobile Safari/537.36"); c.setRequestProperty("Accept", "text/html,application/xhtml+xml,image/*,*/*;q=0.5")
                when (c.responseCode) {
                    in 300..399 -> { val to = URL(at, c.getHeaderField("Location") ?: return null); at = if (to.protocol == "http") URL("https" + to.toString().drop(4)) else to }
                    200 -> { val o = java.io.ByteArrayOutputStream(); val b = ByteArray(1 shl 15); c.inputStream.use { while (true) { val n = it.read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > most) return null } }; return Got(o.toByteArray(), (c.contentType ?: "text/html").lowercase(Locale.ROOT)) }
                    else -> { tell("${c.responseCode} from ${at.host}, try again after ${c.getHeaderField("Retry-After")}"); return null }
                }
            } finally { c.disconnect() }
        }
        return null
    }

    companion object {
        /** Why a page did not come. Written down only for the tests, never in the app that is given away. */
        fun tell(why: String) { if (com.revisitly.app.BuildConfig.APPLICATION_ID.endsWith(".bench")) android.util.Log.i("Reader", why) }
        /** A kept copy as blocks, the way documents are shown. */
        fun blocks(text: String): List<Block> = text.lines().mapNotNull { l -> if (l.isBlank()) null else if (l.startsWith("# ")) Block("h2", l.drop(2)) else if (l.startsWith("- ")) Block("li", l.drop(2)) else if (l.startsWith("> ")) Block("quote", l.drop(2)) else if (l.startsWith("` ")) Block("code", l.drop(2)) else Block("p", l) }
        private const val CLUTTER = "script,style,noscript,template,svg,iframe,form,button,input,select,nav,footer,aside,dialog,[hidden],[aria-hidden=true],[role=navigation],[role=complementary],[role=dialog],[class*=cookie],[class*=newsletter],[class*=related],[class*=share],[class*=comment],[class*=promo],[id*=comment],[class*=sidebar],[class*=breadcrumb]"
        private fun Document.meta(vararg k: String) = k.firstNotNullOfOrNull { n -> selectFirst("meta[property=$n],meta[name=$n]")?.attr("content")?.trim()?.takeIf { it.isNotEmpty() } } ?: ""
        fun read(d: Document): Page {
            val house = d.meta("og:site_name"); var title = d.meta("og:title", "twitter:title").ifEmpty { d.title().trim() }; if (house.isNotEmpty()) for (s in listOf(" - ", " | ", " – ", " — ", " · ")) title = title.removeSuffix(s + house)
            val about = d.meta("og:description", "description", "twitter:description"); val by = d.meta("author", "article:author").takeIf { !it.startsWith("http") && it.length < 80 } ?: house; val picture = listOf(d.meta("og:image", "og:image:url", "twitter:image"), d.selectFirst("link[rel=image_src]")?.attr("href").orEmpty()).filter { it.isNotEmpty() }.map { runCatching { URL(URL(d.baseUri()), it).toString() }.getOrDefault(it) }; d.select(CLUTTER).remove()
            val best = d.select("article,[role=main],main,[itemprop=articleBody]").maxByOrNull { words(it) }?.takeIf { words(it) > 400 } ?: run {
                val score = HashMap<Element, Int>(); for (p in d.select("p")) { val n = p.text().length; if (n < 50) continue; p.parent()?.let { score[it] = (score[it] ?: 0) + n; it.parent()?.let { g -> score[g] = (score[g] ?: 0) + n / 2 } } }; score.maxByOrNull { it.value }?.key }
            val out = StringBuilder(); if (best != null) walk(best, out); val text = body(out.toString().trim()); return Page(title, about, if (text.length < 300) "" else text.take(400_000), by, picture)
        }
        /** Without the few words of a menu that some places put before their first line, such as "Article" and "Talk". */
        private fun body(s: String): String { val l = s.lines(); val n = l.indexOfFirst { !it.startsWith("- ") || it.length > 32 }; return if (n in 1..8) l.drop(n).joinToString("\n") else s }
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
