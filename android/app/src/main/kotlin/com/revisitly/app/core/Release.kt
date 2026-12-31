package com.revisitly.app.core

import kotlinx.serialization.json.*

/** A version of the app as the release on GitHub describes it (update.json, made by tools/update.mjs). [news]: what is new, a line each. [sdk]: the oldest Android it runs on. */
data class Release(val version: String, val code: Long, val tag: String, val file: String, val size: Long, val sum: String, val sdk: Int, val news: List<String>) {
    val large get() = "%.0f MB".format(java.util.Locale.ENGLISH, maxOf(1.0, size / 1e6))
    companion object {
        /** Everything of it is checked: a name with a slash in it, for example, would lead somewhere else. null: not to be used. */
        fun read(text: String): Release? = runCatching {
            val o = Json.parseToJsonElement(text).jsonObject; fun s(k: String) = o.getValue(k).jsonPrimitive.content
            Release(s("version"), s("code").toLong(), s("tag"), s("file"), s("size").toLong(), s("sha256").lowercase(), s("sdk").toInt(), (o["news"] as? JsonArray).orEmpty().map { it.jsonPrimitive.content.trim().take(300) }.filter { it.isNotEmpty() }.take(12))
        }.getOrNull()?.takeIf { r -> NAME.matches(r.version) && NAME.matches(r.tag) && NAME.matches(r.file) && ".." !in r.tag + r.file && r.code > 0 && r.size in 1..400_000_000 && r.sum.length == 64 && r.sum.all { it in "0123456789abcdef" } }
        private val NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,60}")
        /** Is it time to look again? A clock that was set back is no reason to wait for months. */
        fun due(last: Long, now: Long, every: Long = 12 * 3_600_000L) = last <= 0 || now < last || now - last >= every
        /** Where to go on with a file of which [have] bytes are here: the server's answer decides. null: it does not make sense, begin again. */
        fun goesOn(code: Int, range: String?, have: Long): Long? = when (code) { 200 -> 0L; 206 -> have.takeIf { range?.startsWith("bytes $have-") == true }; else -> null }
    }
}
