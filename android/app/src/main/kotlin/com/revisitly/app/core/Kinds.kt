package com.revisitly.app.core

import java.util.Locale
import kotlin.math.floor
import kotlin.math.max

/** What a thing is: a page, a video, a PDF, a table, a picture ... The same as web/core/kinds.js. */
object Kinds {
    private val ENDS = mapOf(
        "picture" to "jpg jpeg png gif webp avif bmp svg heic heif jfif", "video" to "mp4 m4v webm mov mkv 3gp ogv avi", "audio" to "mp3 m4a aac wav ogg oga opus flac weba amr", "pdf" to "pdf",
        "table" to "xlsx xlsm xltx ods csv tsv tab xls", "words" to "docx docm dotx odt doc rtf", "slides" to "pptx pptm ppsx odp ppt", "book" to "epub", "text" to "txt md markdown log json xml yaml yml ini srt vtt html htm tex js ts py java kt c cpp h cs go rs rb php sql sh css",
    ).flatMap { (k, l) -> l.split(' ').map { it to k } }.toMap()
    /** Old or foreign formats that are kept and handed on, but not opened here. */
    private val CLOSED = "xls doc ppt rtf heic heif avi mkv tif tiff".split(' ').toSet()
    private val END = Regex("\\.([a-z0-9]{1,8})\\z", RegexOption.IGNORE_CASE)
    fun endOf(name: String): String = END.find(name)?.groupValues?.get(1)?.lowercase(Locale.ROOT) ?: ""
    fun canOpen(name: String): Boolean { val e = endOf(name); return e in ENDS && e !in CLOSED }
    fun kindOfFile(name: String, mime: String = ""): String = ENDS[endOf(name)] ?: when {
        mime.startsWith("image/") -> "picture"; mime.startsWith("video/") -> "video"; mime.startsWith("audio/") -> "audio"; mime == "application/pdf" -> "pdf"
        "spreadsheet" in mime || "ms-excel" in mime || "csv" in mime -> "table"; "wordprocessing" in mime || "msword" in mime || "opendocument.text" in mime -> "words"
        "presentation" in mime || "powerpoint" in mime -> "slides"; "epub" in mime -> "book"; mime.startsWith("text/") -> "text"; else -> "file"
    }

    /** A place on the web that has a face of its own. */
    private class Place(val who: String, val kind: String, like: String) { val like = Regex("^https?://$like") }
    private val PLACES = listOf(
        Place("YouTube", "video", "((www|m|music)\\.)?(youtube\\.com|youtu\\.be)/"), Place("Vimeo", "video", "(www\\.|player\\.)?vimeo\\.com/(video/)?[0-9]+"), Place("TED", "video", "(www\\.)?ted\\.com/talks/"), Place("Instagram", "post", "(www\\.)?instagram\\.com/"), Place("TikTok", "video", "((www|vm|m)\\.)?tiktok\\.com/"),
        Place("X", "post", "((www|mobile)\\.)?(x|twitter)\\.com/"), Place("Facebook", "post", "((www|m)\\.)?(facebook\\.com|fb\\.watch)/"), Place("Reddit", "post", "((www|old|new)\\.)?(reddit\\.com|redd\\.it)/"), Place("LinkedIn", "post", "([a-z]+\\.)?linkedin\\.com/"), Place("Spotify", "audio", "open\\.spotify\\.com/"),
        Place("SoundCloud", "audio", "(www\\.|m\\.)?soundcloud\\.com/"), Place("Apple Podcasts", "audio", "podcasts\\.apple\\.com/"), Place("Wikipedia", "page", "[a-z\\-]+\\.(m\\.)?wikipedia\\.org/wiki/"), Place("GitHub", "page", "github\\.com/[^/]+/[^/]+"), Place("arXiv", "page", "arxiv\\.org/abs/"),
    )
    private fun place(url: String) = PLACES.find { it.like.containsMatchIn(url) }
    fun placeOf(url: String): String = place(url)?.who ?: ""
    private val ASK = Regex("[?#].*$"); private val HOUSE = Regex("^https?://[^/]*/?")
    /** The kind of any saved thing: page video audio picture pdf table words slides book text post thought file. */
    fun sort(item: Item): String = sort(item.kind, item.url, item.file)
    fun sort(kind: String, url: String, file: String = ""): String {
        if (kind == "note") return "thought"; if (kind == "file") return kindOfFile(file); if (Words.videoId(url).isNotEmpty()) return "video"
        place(url)?.let { return if (it.who == "YouTube") "page" else it.kind }; if ("arxiv.org/pdf/" in url) return "pdf"
        return ENDS[endOf(url.replace(ASK, "").replace(HOUSE, "/"))]?.takeIf { it != "text" && it != "book" } ?: "page"
    }
    /** One of them, many of them. */
    val NAMES = mapOf("page" to ("page" to "pages"), "video" to ("video" to "videos"), "audio" to ("recording" to "recordings"), "picture" to ("picture" to "pictures"), "pdf" to ("PDF" to "PDFs"), "table" to ("spreadsheet" to "spreadsheets"), "words" to ("document" to "documents"), "slides" to ("presentation" to "presentations"), "book" to ("book" to "books"), "text" to ("text file" to "text files"), "post" to ("post" to "posts"), "thought" to ("thought" to "thoughts"), "file" to ("file" to "files"))
    fun sizeOf(n: Long): String = if (n < 1000) "$n bytes" else if (n < 1_000_000) "${Math.round(n / 1000.0)} KB" else if (n < 1_000_000_000) fixed(n / 1e6, if (n < 10_000_000) 1 else 0) + " MB" else fixed(n / 1e9, 1) + " GB"
    fun clockOf(seconds: Double): String { val s = floor(max(0.0, seconds)).toLong(); val h = s / 3600; val m = s / 60 % 60; return (if (h > 0) "$h:" + two(m) else "$m") + ":" + two(s % 60) }
}
