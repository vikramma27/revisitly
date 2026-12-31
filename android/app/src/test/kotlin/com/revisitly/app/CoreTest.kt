package com.revisitly.app

import com.revisitly.app.core.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.*
import kotlin.math.abs
import kotlin.math.max

/** The proofs that the browser and the phone work the same way: tests/vectors, written by tests/make-vectors.mjs from the browser's rules. */
internal val REPO = File(System.getProperty("repo") ?: "../..")
internal fun vector(name: String): JsonElement = Json.parseToJsonElement(File(REPO, "tests/vectors/$name.json").readText())
internal val JsonElement.s get() = jsonPrimitive.content
internal val JsonElement.l get() = jsonPrimitive.double.toLong()
internal val JsonElement.i get() = l.toInt()
internal val JsonElement.d get() = jsonPrimitive.double
internal operator fun JsonElement.get(k: Int) = jsonArray[k]
internal operator fun JsonElement.get(k: String): JsonElement = jsonObject.getValue(k)
internal fun JsonElement.opt(k: String): JsonElement? = jsonObject[k]?.takeIf { it !is JsonNull }
internal fun JsonElement.str(k: String) = opt(k)?.s ?: ""
internal fun JsonElement.num(k: String) = opt(k)?.d ?: 0.0
internal fun JsonElement.yes(k: String) = opt(k)?.jsonPrimitive?.booleanOrNull ?: false
internal val JsonElement.strings get() = jsonArray.map { it.s }
internal fun near(what: String, want: Double, got: Double, by: Double = 1e-9) = assertTrue("$what: $want, not $got", abs(want - got) <= by * max(1.0, abs(want)))

class CoreTest {
    /** What a release says about itself, and what is not believed. */
    @Test fun newVersions() {
        fun j(vararg other: Pair<String, String>) = (mapOf("version" to "\"2.4.0\"", "code" to "25", "tag" to "\"v2.4.0\"", "file" to "\"update-package.bin\"", "size" to "17000000", "sha256" to "\"${"aB".repeat(32)}\"", "sdk" to "29", "news" to "[\" One \",\"\",\"Two\"]") + other).entries.joinToString(",", "{", "}") { "\"${it.key}\":${it.value}" }
        val r = Release.read(j())!!; assertEquals(25L, r.code); assertEquals("ab".repeat(32), r.sum); assertEquals(listOf("One", "Two"), r.news); assertEquals("17 MB", r.large)
        for (bad in listOf("tag" to "\"../x\"", "file" to "\"a/b.apk\"", "file" to "\"a..b\"", "sha256" to "\"12\"", "size" to "0", "size" to "9999999999", "code" to "-1", "code" to "\"x\"", "version" to "\"\"")) assertNull("$bad", Release.read(j(bad)))
        assertNull(Release.read("")); assertNull(Release.read("<html>")); assertNull(Release.read("[]")); assertNull(Release.read("{}")); assertNotNull("more than is known today does no harm", Release.read(j("later" to "[1]")))
    }
    @Test fun lookingAgain() { val h = 3_600_000L; val now = 1_800_000_000_000L; assertTrue(Release.due(0, now)); assertFalse(Release.due(now - 11 * h, now)); assertTrue(Release.due(now - 12 * h, now)); assertTrue("a clock that was set back", Release.due(now + 900 * h, now)) }
    @Test fun goingOn() { assertEquals(0L, Release.goesOn(200, null, 500)); assertEquals(500L, Release.goesOn(206, "bytes 500-999/1000", 500)); assertNull("another piece than asked for", Release.goesOn(206, "bytes 0-999/1000", 500)); assertNull(Release.goesOn(416, "bytes */400", 500)); assertNull(Release.goesOn(404, null, 0)) }
    /** When it calls. 28 December 2026 is a Monday. */
    @Test fun calls() {
        fun t(s: String) = LocalDateTime.parse(s)
        fun d(s: String) = LocalDate.parse(s)
        val c = Calls(480); val first = Calls.Why.FIRST; val again = Calls.Why.AGAIN; val mon = d("2026-12-28")
        assertNull("not before the hour", c.due(t("2026-12-28T07:59"), null, null)); assertEquals(first, c.due(t("2026-12-28T08:00"), null, null)); assertNull("not twice", c.due(t("2026-12-28T08:01"), mon, null)); assertEquals("the next day again", first, c.due(t("2026-12-29T08:00"), mon, null))
        assertEquals("a phone that was off", first, c.due(t("2026-12-28T18:30"), mon.minusDays(1), null)); assertNull("but not at night", c.due(t("2026-12-28T22:30"), null, null)); assertEquals("unless the hour is late", first, Calls(1380).due(t("2026-12-28T23:40"), null, null)); assertNull(Calls().due(t("2026-12-28T12:00"), null, null)); assertNull("no day chosen", c.copy(days = 0).due(t("2026-12-28T12:00"), null, null))
        assertEquals("a clock that was set back calls again", first, c.due(t("2026-12-27T09:00"), mon, null))
        val w = c.copy(days = 31); assertNull("free on Saturday", w.due(t("2027-01-02T09:00"), null, null)); assertEquals(first, w.due(t("2027-01-04T08:00"), null, null)); val late = c.copy(weekend = 600); assertNull(late.due(t("2027-01-02T09:59"), null, null)); assertEquals(first, late.due(t("2027-01-02T10:00"), null, null)); assertEquals("a Monday keeps its hour", first, late.due(t("2027-01-04T08:00"), null, null))
        val e = c.copy(again = true); assertEquals(again, e.due(t("2026-12-28T19:30"), mon, null)); assertNull(e.due(t("2026-12-28T19:31"), mon, mon)); assertNull("not much later", e.due(t("2026-12-28T21:30"), mon, null)); assertEquals("a late hour: two hours after it", 20 * 60, e.copy(at = 18 * 60).evening(mon)); assertEquals("never in the night", -1, e.copy(at = 21 * 60).evening(mon)) }
    @Test fun nextCall() {
        fun z(s: String, p: String = "Europe/Berlin") = LocalDateTime.parse(s).atZone(ZoneId.of(p))
        val c = Calls(480)
        fun next(c: Calls, s: String, told: String? = null, again: String? = null, p: String = "Europe/Berlin") = c.next(z(s, p), told?.let(LocalDate::parse), again?.let(LocalDate::parse))
        assertEquals(z("2026-12-28T08:00"), next(c, "2026-12-28T07:00")); assertEquals(z("2026-12-29T08:00"), next(c, "2026-12-28T08:00")); assertEquals("said already, although the clock was set back", z("2026-12-29T08:00"), next(c, "2026-12-28T07:00", "2026-12-28")); assertEquals("over the weekend", z("2027-01-04T08:00"), next(c.copy(days = 31), "2027-01-01T09:00")); assertEquals("one day a week", z("2027-01-03T10:00"), next(c.copy(days = 64, weekend = 600), "2026-12-27T10:00")); assertNull(next(Calls(), "2026-12-28T07:00")); assertNull(next(c.copy(days = 0), "2026-12-28T07:00"))
        assertEquals(z("2026-12-28T19:30"), next(c.copy(again = true), "2026-12-28T09:00", "2026-12-28")); assertEquals(z("2026-12-29T08:00"), next(c.copy(again = true), "2026-12-28T09:00", "2026-12-28", "2026-12-28"))
        // The clocks change: the hour stays the hour, and one that does not exist that day comes a little later.
        assertEquals(23, Duration.between(z("2027-03-27T08:00"), next(c, "2027-03-27T08:00")).toHours()); assertEquals(25, Duration.between(z("2027-10-30T08:00"), next(c, "2027-10-30T08:00")).toHours()); assertEquals("2027-09-05T01:00", next(Calls(0), "2027-09-04T12:00", p = "America/Santiago")!!.toLocalDateTime().toString()); assertEquals(z("2028-02-29T08:00"), next(c, "2028-02-28T08:00"))
        assertEquals(z("2026-12-28T08:00"), c.last(z("2026-12-28T12:00"))); assertEquals(z("2027-01-01T08:00"), c.copy(days = 31).last(z("2027-01-03T12:00"))) }
    @Test fun callWords() { val c = Calls(480); assertEquals("At 8:00, every day", c.words()); assertEquals("At 8:00, Monday to Friday", c.copy(days = 31).words()); assertEquals("At 8:00, at weekends at 10:00", c.copy(weekend = 600).words()); assertEquals("At 10:00, at weekends", c.copy(days = 96, weekend = 600).words()); assertEquals("At 8:00, Mon, Wed", c.copy(days = 5, weekend = 600).words()); assertEquals("Never", Calls().words()) }
    /** On a quiet day: nothing that returns tomorrow, was seen lately, was put to rest or deleted; and not the same every day. */
    @Test fun quietDay() { val now = Instant.parse("2026-12-28T08:00:00Z").toEpochMilli(); val d = 86_400_000L; fun i(id: String, f: Item.() -> Item = { this }) = Item(id, now - 40 * d, "t", title = id, returnAt = now + 90 * d, log = listOf(Visit(now - 30 * d, 3)), t = mapOf("returnAt" to now - 20 * d)).f()
        val good = (1..6).map { i("g$it") }; val all = good + i("deleted") { copy(del = now) } + i("rests") { copy(still = true) } + i("lately") { copy(log = listOf(Visit(now - d, 3))) } + i("tomorrow") { copy(returnAt = now + d) } + i("new") { copy(at = now - 3_600_000, log = emptyList()) }; val lib = Library(items = all.associateBy { it.id })
        val got = (0..29).map { n -> lib.copy(items = lib.items.filterKeys { it.startsWith("g") || n == 0 }).forQuiet(now + n * d, 0)?.id }; assertTrue("$got", got.all { it in good.map { g -> g.id } }); assertTrue("not always the same: $got", got.toSet().size >= 4); assertEquals(got[0], lib.forQuiet(now + 3_600_000, 0)?.id); assertNull(Library().forQuiet(now, 0))
        fun one(f: Item.() -> Item) = Library(items = mapOf("o" to i("o", f))).forQuiet(now, 0)?.id
        assertEquals("a small library: what returns tomorrow", "o", one { copy(returnAt = now + d) }); assertEquals("or rested yesterday", "o", one { copy(log = listOf(Visit(now - 2 * d, 3))) }); assertNull("but not what was seen yesterday", one { copy(log = listOf(Visit(now - d, 3))) }); assertNull(one { copy(still = true) }) }
    /** Counted once for each day, week and month, and once as new; the same spans as in the browser. */
    @Test fun counting() { val at = { s: String -> Instant.parse(s).toEpochMilli() }; fun due(kept: Map<String, String>, signed: Boolean, now: String) = com.revisitly.app.data.due(kept::get, signed, at(now)).map { it.first }
        assertEquals(mapOf("day" to "2027-01-03", "week" to "2026-12-28", "month" to "2027-01"), com.revisitly.app.data.spans(at("2027-01-03T23:00:00Z")))
        assertEquals(listOf("new", "signin", "day", "week", "month"), due(emptyMap(), true, "2026-12-29T10:00:00Z")); val kept = com.revisitly.app.data.spans(at("2026-12-29T00:00:00Z")) + ("new" to "yes")
        assertEquals(emptyList<String>(), due(kept, false, "2026-12-29T23:59:00Z")); assertEquals(listOf("day"), due(kept, false, "2026-12-30T00:01:00Z")); assertEquals(listOf("signin"), due(kept, true, "2026-12-29T12:00:00Z")) }
    /** What a page has before its first line, "Article" and "Talk", does not belong to its text. A list further down does. */
    @Test fun menuWords() { val p = com.revisitly.app.data.Reader.read(org.jsoup.Jsoup.parse("<title>Papyrus</title><main><ul><li>Article</li><li>Talk</li></ul><p>${"Paper was made from reeds. ".repeat(20)}</p><ul><li>One sheet</li></ul></main>")); assertTrue(p.text, p.text.startsWith("Paper was made")); assertTrue(p.text, p.text.contains("- One sheet")) }
    private fun log(e: JsonElement) = e.jsonArray.map { Visit(it[0].l, it[1].i) }
    private fun lib(e: JsonElement) = readLibrary(e)!!
    private fun same(what: String, want: Library, got: Library) { assertEquals("$what: topics", want.topics.toSortedMap(), got.topics.toSortedMap()); assertEquals("$what: things", want.items.keys, got.items.keys); for ((id, i) in want.items) assertEquals("$what: $id", i, got.items[id]) }

    @Test fun returning() { for (x in vector("schedule").jsonArray) {
        val m = Schedule.memory(x["id"].s, x["saved"].l, log(x["log"])); val w = x["is"]; val id = x["id"].s
        assertEquals(id, listOf(w["visits"].l, w["slips"].l, w["last"].l, w["due"].l, w["laters"].l), listOf(m.visits.toLong(), m.slips.toLong(), m.last, m.due, m.laters.toLong())); near("$id s", w["s"].d, m.s); near("$id d", w["d"].d, m.d)
        assertEquals("$id ahead", x["ahead"].jsonArray.map { it.i }, Schedule.ahead(id, x["saved"].l, log(x["log"]), 1798189200000 + 201 * Schedule.DAY)) } }
    @Test fun small() { val v = vector("small"); for (x in v["hash"].jsonArray) assertEquals(x[1].l, Schedule.hash(x[0].s)); for (x in v["recall"].jsonArray) near("recall", x[2].d, Schedule.recall(x[0].d, x[1].d)); for (x in v["day"].jsonArray) assertEquals(x[2].l, Schedule.dayOf(x[0].l, x[1].i)) }
    @Test fun takingBackIn() { vector("restore").jsonArray.forEachIndexed { k, x -> val a = lib(x["a"]); val r = a.restore(lib(x["b"]), x["now"].l); same("restored $k", lib(x["is"]), r.library); assertEquals("added $k", x["added"].i, r.added); assertEquals("revived $k", x["revived"].i, r.revived)
        same("undone $k", lib(x["back"]), lib(x["then"]).takeBack(a, lib(x["is"]), x["now"].l + 1000)) } }
    @Test fun joining() { vector("merge").jsonArray.forEachIndexed { k, x -> val a = lib(x["a"]); val b = lib(x["b"]); val base = x["base"].l; val want = lib(x["is"])
        same("join $k", want, merge(a, b, base)); same("join $k, the other asks", want, merge(b, a, base)); same("join $k twice", want, merge(want, b, base)); same("written $k", want, readLibrary(want.write())!!)
        // Written down, it is the same file as the browser's.
        for ((id, i) in x["is"]["items"].jsonObject) assertEquals("file $k $id", i.jsonObject.toMap(), want.write()["items"]!![id].jsonObject.toMap()); for ((id, t) in x["is"]["topics"].jsonObject) assertEquals("file $k $id", t.jsonObject.toMap(), want.write()["topics"]!![id].jsonObject.toMap()) } }
    @Test fun changing() {
        val i = Item("a", 1000, title = "one"); val n = i.change(5000) { copy(title = "two", mins = 4, by = "x", text = "y") }; assertEquals(mapOf("title" to 5000L, "mins" to 5000L, "by" to 5000L, "text" to 5000L), n.t); assertEquals(5001L, n.change(100) { copy(title = "three") }.t["title"]); assertEquals(n, n.change { this })
        assertEquals(mapOf("until" to 9000L), Topic("t", 1, "x").change(9000) { copy(until = 5) }.t)
    }
    @Test fun today() { vector("today").jsonArray.forEachIndexed { k, x -> val l = lib(x["lib"]); val t = l.today(x["now"].l, x["zone"].i, x["limit"].i); assertEquals("today $k", x["ids"].strings, t.items.map { it.id }); assertEquals(x["waiting"].i, t.waiting); assertEquals(x["done"].i, t.done); assertEquals("coming $k", x["coming"].jsonArray.map { it.i }, l.coming(x["now"].l, x["zone"].i).map { it.size }) } }
    @Test fun tidying() {
        val now = 1000 * Schedule.DAY; val l = Library(mapOf("a" to Topic("a", 1, "x", del = now - 31 * Schedule.DAY), "b" to Topic("b", 1, "y", del = now - 401 * Schedule.DAY)), mapOf("i" to Item("i", 1, "a", title = "words", marks = listOf(Mark(1, "p1", "w")), del = now - 31 * Schedule.DAY, t = mapOf("del" to 5L)), "k" to Item("k", 1, title = "new", del = now - Schedule.DAY))).tidy(now)
        assertEquals("", l.topics.getValue("a").name); assertNull(l.topics["b"]); assertEquals(Item("i", 1, "a", del = now - 31 * Schedule.DAY, t = mapOf("del" to 5L)), l.items["i"]); assertEquals("new", l.items.getValue("k").title)
    }
    @Test fun oldLibraries() { for (x in vector("old").jsonArray) same("old", lib(x["is"]), readLibrary(x["old"])!!); assertNull(readLibrary(JsonPrimitive(3))); assertNull(readLibrary(buildJsonObject { put("nope", 1) })) }

    @Test fun words() {
        val v = vector("text"); for (x in v["shares"].jsonArray) { val s = Words.shared(x[0].s); assertEquals(x[0].s, x[1].str("url") to x[1].str("rest"), s.url to s.rest) }
        for (x in v["urls"].jsonArray) { val u = x[0].s; val w = x[1]; assertEquals(u, listOf(w.str("clean"), w.str("key"), w.str("site"), w.str("video"), w.str("sort"), w.str("title")), listOf(Words.cleanUrl(u), Words.pageKey(u), Words.site(u), Words.videoId(u), Kinds.sort("link", u), Words.titleFrom(u))) }
        for (x in v["words"].jsonArray) assertEquals(x[1].strings, Words.words(x[0].s)); for (x in v["keys"].jsonArray) assertEquals(x[1].strings, Words.keywords(x[0].s))
        for (x in v["gaps"].jsonArray) x[1].jsonArray.forEachIndexed { k, g -> assertEquals(x[0].s, if (g is JsonNull) null else g.jsonArray.map { it.jsonPrimitive.int }, Words.gap(x[0].s, k)?.toList()) }
        for (x in v["questions"].jsonArray) { val q = Words.questionFrom(x[0].s, x[1].s); assertEquals(x[0].s, if (x[2] is JsonNull) null else x[2].str("ask") to x[2].str("answer"), q?.let { it.ask to it.answer }) }
        val lib = Library(v["topics"].jsonArray.associate { it["id"].s to Topic(it["id"].s, it["at"].l, it["name"].s, it["paper"].i) }, readLibrary(buildJsonObject { put("v", 2); putJsonObject("topics") {}; put("items", buildJsonObject { for (i in v["items"].jsonArray) put(i["id"].s, i) }) })!!.items); val topics = lib.topics.values.toList(); val items = lib.items.values.toList()
        for (x in v["guess"].jsonArray) assertEquals(x[0].s, x[1].s, Words.guessTopic(x[0].s, topics, items)); for (x in v["search"].jsonArray) assertEquals(x[0].s, x[1].strings, Words.search(x[0].s, items, { lib.topics[it]?.name ?: "" }).map { it.id })
        assertEquals(listOf("w1"), Words.search("rye", items, { "" }, { if (it == "w1") "a rye loaf" else null }).map { it.id }); assertEquals(emptyList<Item>(), Words.search("rye", items, { "" }, { "a rye loaf" }, { false }))
        val long = "Pipes grow, and bellows give way. The bellows of Señora Muñoz 2026".repeat(400) + " a sourdough loaf"; for (q in listOf("bellow", "belows", "munoz", "sourdogh", "ellow", "zzz", "pipes 2026", "loaf")) assertEquals(q, Words.search(q, items, { "" }, { long }).map { it.id }, Words.search(q, items, { "" }, bag = { Words.bag(long) }).map { it.id })
        assertEquals(1, Words.bag(long).split("\n").count { it == "bellows" })
        assertEquals(listOf("m"), Words.search("bellows", listOf(Item("m", 1, title = "x", marks = listOf(Mark(1, "p1", "the bellows"), Mark(2, "p2", "", true)))), { "" }).map { it.id })
    }
    /** What stands inside a table is found under every way of writing it: the same steps as when a thing is saved and looked for. */
    @Test fun insideTables() {
        val d = Unpack.open(File(REPO, "tests/things/loads.xlsx").readBytes(), "loads.xlsx") as Opened.Sheets; val bag = Words.bag(Unpack.wordsIn(List(d.names.size) { d.sheet(it) })); assertTrue("ps" in bag.lines() && "007" in bag.lines())
        val items = listOf(Item("f5", 1, kind = "file", file = "loads.xlsx", title = "Loads on the supports"), Item("f14", 2, kind = "file", file = "stream.xlsx", title = "Many rows"), Item("n", 3, kind = "note", title = "Ser is what something is")); val inside = mapOf("f5" to bag, "f14" to Words.bag("row 1007 2007 lamps")); fun hits(q: String, b: Map<String, String> = inside) = Words.search(q, items, { "" }, bag = { b[it] }).map { it.id }
        for (q in listOf("PS-007", "ps-007", "ps 007")) { assertEquals(q, "f5", hits(q).firstOrNull()); assertNull(q, Words.wish(q)); assertEquals("a page with $q", listOf("n"), hits(q, mapOf("n" to Words.bag("The support PS-007 carries\nthe hot leg.")))) }
        assertEquals(emptyList<String>(), hits("PS-999"))
    }
    /** A text without empty lines is one block of a million letters; the reader gets it in pieces, and not a word is missing. */
    @Test fun longBlocksComeInPieces() {
        val lines = (1..24_000).joinToString("\n") { "Line $it of a long text about paper and wind." }; val some = listOf(Block("h1", "Paper"), Block("p", lines), Block("li", Unpack.B + "word ".repeat(2000) + Unpack.b + "end", n = 3), Block("p", "It stays whole. ".repeat(200)), Block("p", "It is cut behind a sentence. ".repeat(200))); val l = Unpack.pieces(some)
        assertEquals(listOf(0, 1, 2, 3, 4), l.map { it.at }.distinct()); assertEquals(1, l.count { it.at == 3 }); assertTrue(l.filter { it.at != 3 }.all { it.b.t.length <= 1802 }); assertTrue(l.count { it.at == 4 } > 3 && l.filter { it.at == 4 }.all { it.b.t.startsWith("It is cut") }); assertEquals(lines, l.filter { it.at == 1 }.joinToString("\n") { it.b.t }); assertTrue(l.filter { it.at == 1 }.all { it.b.t.startsWith("Line ") }); assertTrue(l.filter { it.at == 1 && it.goes }.all { it.b.t.length <= 602 })
        val li = l.filter { it.at == 2 }; assertEquals("word ".repeat(2000) + "end", li.joinToString("") { Unpack.bare(it.b.t) }); assertEquals(3, li[0].b.n); assertTrue(li.drop(1).all { it.b.n == -1 && it.more && it.b.t[0] == Unpack.B }); assertFalse(li[0].more); assertFalse(li.last().goes); assertTrue(li.dropLast(1).all { it.goes })
        val run = "\ud83d\ude00".repeat(5000); val r = Unpack.pieces(listOf(Block("p", "a$run"))); assertEquals("a$run", r.joinToString("") { it.b.t }); assertTrue(r.none { it.b.t.last().isHighSurrogate() })
    }
    /** What was written beside a link, deep inside a long text or in a kept page of an archive is still there afterwards. */
    @Test fun nothingGetsLost() {
        assertEquals("why", Words.withWords("why", "")); assertEquals("beside", Words.withWords("", "beside")); assertEquals("beside\nwhy", Words.withWords("why", "beside")); assertEquals("why, and beside it", Words.withWords("why, and beside it", "beside"))
        val long = (1..9000).joinToString(" ") { "word$it, and" }; assertEquals(Words.words(long).toSet(), Words.bag(long).lines().toSet()); assertEquals(18_000, Words.count(long)); val run = "a".repeat(20_000); assertTrue(Words.bag(run).lines().all { it.all { c -> c == 'a' } })
        val f = File.createTempFile("pour", ".txt"); val p = com.revisitly.app.data.Pour(f, 5000); p.use { for (k in 1..2000) it.add("line $k\n") }; assertEquals(5000, p.letters); assertEquals(5000, f.readText().length); assertTrue(p.full && f.readText().startsWith(p.first.toString()) && p.first.length == 900); f.delete()
        val i = Item("a", 1, title = "x"); assertEquals(0L, dayBefore(i)); assertEquals(500L, dayBefore(i.copy(returnAt = 500, t = mapOf("returnAt" to 9L)))); assertEquals(0L, dayBefore(i.copy(returnAt = 500, t = mapOf("returnAt" to 9L), log = listOf(Visit(10, 3)))))
        assertEquals("one\ntwo", Importer.page("Title\nhttps://example.com\n\none\ntwo", false)); assertEquals("# Head\nplain words\n- point\n> said\n` a\n` b", Importer.page("""{"title":"T","by":"","blocks":[{"k":"h2","t":"Head"},{"k":"p","t":"plain\n words"},{"k":"li","t":"point"},{"k":"quote","t":"said"},{"k":"img","t":""},{"k":"code","t":"a\nb"}]}""", true))
    }
    /** Nothing in a list, a message or on the home screen tells the word before the page is open. */
    @Test fun nothingIsGivenAway() {
        for (t in listOf("Por or para: para looks ahead, por looks back", "Quisiera is a polite quiero", "A swift sleeps in the air", "Ser is what something is, estar is how it is right now")) for (n in 0..4) { val i = Item("a", 1, kind = "note", title = t, log = List(n) { Visit(it + 1L, 3) }); val (a, b) = Words.gap(t, n)!!; val f = Words.fore(i)
            assertEquals(t, f.filter { it != Words.HIDE && it != Words.SHOW }); assertEquals(t.substring(0, a) + "_____" + t.substring(b), Words.gapped(f)); assertEquals(t.substring(a, b), f.substringAfter(Words.HIDE).substringBefore(Words.SHOW)) }
        val q = Item("b", 1, kind = "note", title = "Call it a loop only when it can move", ask = "When is a detour not a loop?", answer = "When it cannot move."); assertEquals(q.ask, Words.gapped(Words.fore(q))); val l = Item("c", 1, kind = "link", url = "https://example.com", title = "How pipe supports work"); assertEquals(l.title, Words.fore(l)); assertEquals("Too short", Words.gapped(Words.fore(Item("d", 1, kind = "note", title = "Too short"))))
    }
    @Test fun lettersOfCovers() { for ((t, w) in listOf("The Mill on the Floss" to "M", "Über den Wolken" to "Ü", "Die Verwandlung" to "V", "  la casa" to "C", "“An apple a day”" to "A", "The" to "T", "A 3-day bread" to "3", "Anna" to "A", "unter uns" to "U", "¿…?" to "", "los   años" to "A")) assertEquals(t, w, Words.initial(t)) }
    @Test fun wishes() { val zone = ZoneId.of("Asia/Kolkata"); fun day(e: JsonElement): Long = if (e is JsonArray) LocalDate.of(e[0].i, e[1].i, e[2].i).atStartOfDay(zone).toInstant().toEpochMilli() else 0
        for (x in vector("wish").jsonArray) { val w = Words.wish(x["q"].s, day(x["now"]) + 9 * 3_600_000, zone); val e = x["is"]; assertEquals("${x["q"]} ${x["now"]}", if (e is JsonNull) null else Words.Wish(e["q"].s, e["kind"].s, day(e["from"]), day(e["to"])), w) } }
    @Test fun kinds() { val v = vector("kinds")
        for (x in v["files"].jsonArray) assertEquals(x[0].s, x[1].s to x[2].jsonPrimitive.boolean, Kinds.kindOfFile(x[0].s) to Kinds.canOpen(x[0].s)); for (x in v["mimes"].jsonArray) assertEquals(x[1].s, Kinds.kindOfFile("noname", x[0].s)); for (x in v["places"].jsonArray) assertEquals(x[0].s, x[1].s to x[2].s, Kinds.placeOf(x[0].s) to Kinds.sort("link", x[0].s))
        for (x in v["sizes"].jsonArray) assertEquals(x[1].s, Kinds.sizeOf(x[0].l)); for (x in v["clocks"].jsonArray) assertEquals(x[1].s, Kinds.clockOf(x[0].d)); for (x in v["ridges"].jsonArray) assertEquals(x[0].s, x[1].i, ridgeOf(x[0].d)) }
    @Test fun more() { val v = vector("more")
        for (x in v["fit"].jsonArray) assertEquals(x[2].strings, fitting(x[1].jsonArray.mapIndexed { k, m -> Item("f$k", 1, mins = m.i) }, x[0].i).map { it.id }); for (x in v["skips"].jsonArray) assertEquals(x[1].i, skips(Item("a", 1, log = log(x[0]))))
        val lib = readLibrary(buildJsonObject { put("v", 2); putJsonObject("topics") {}; put("items", buildJsonObject { for (i in vector("text")["items"].jsonArray) put(i["id"].s, i) }) })!!
        for (x in v["kin"].jsonArray) assertEquals(x[0].s, x[1].strings, lib.kin(lib.items.getValue(x[0].s)) { Words.keywords(listOf(it.title, it.note, it.tags.joinToString(" ")).joinToString(" "), 30) }.map { it.id }); for (x in v["minutes"].jsonArray) assertEquals(x[1].i, Words.minutes(x[0].s)) }

    @Test fun numbers() { val v = vector("numbers"); for (x in v["cols"].jsonArray) assertEquals(x[1].s, Unpack.colName(x[0].i)); for (x in v["general"].jsonArray) assertEquals("general ${x[0]}", x[1].s, Unpack.general(x[0].d)); for (x in v["shown"].jsonArray) assertEquals("${x[0]} as ${x[1]}", x[2].s, Unpack.shown(x[0].d, x[1].s)) }
    private fun cells(e: JsonElement) = e.jsonArray.map { it.strings }
    private fun blocks(what: String, want: JsonElement, got: List<Block>) { want.jsonArray.forEachIndexed { k, x -> assertEquals("$what $k", Block(x["k"].s, x.str("t"), x.num("d").toInt(), x.num("n").toInt(), x.opt("cells")?.strings, x.yes("head"), x.str("src")), got.getOrNull(k)) }; assertEquals(what, want.jsonArray.size, got.size) }
    @Test fun files() { for ((name, w) in vector("files").jsonObject) { val got = Unpack.open(File(REPO, "tests/things/$name").readBytes(), name)
        when (got) {
            is Opened.Text -> { blocks(name, w["blocks"], got.blocks); assertEquals(w.str("title"), got.title); assertEquals(w.str("by"), got.by); assertEquals(w.str("cover"), got.cover); assertEquals(name, w.opt("chapters")?.jsonArray?.map { Chapter(it["t"].s, it["at"].i) } ?: emptyList<Chapter>(), got.chapters); for (b in got.blocks) if (b.k == "img") assertTrue(got.box!!.bytes(b.src)!!.size > 100) }
            is Opened.Sheets -> { assertEquals(name, w["sheets"].strings, got.names); w["all"].jsonArray.forEachIndexed { k, x -> val t = got.sheet(k); val at = "$name ${got.names[k]}"; assertEquals(at, cells(x["rows"]), t.rows); assertEquals(at, x["look"].jsonArray.map { r -> r.jsonArray.map { it.i } }, t.look); assertEquals(at, x["cols"].i, t.cols); assertEquals(at, x["freeze"].jsonArray.map { it.i }, t.freeze); assertEquals(at, x["merge"].jsonArray.map { m -> m.jsonArray.map { it.i } }, t.merge)
                assertEquals(at, x["wide"].jsonArray.map { if (it is JsonNull) null else it.d }, t.wide); assertEquals(at, x["styles"].jsonArray.map { CellLook("", it.yes("bold"), it.str("ink"), it.str("fill"), it.yes("right"), it.yes("centre")) }, t.styles) } }
            is Opened.Slides -> { near(name, w["ratio"].d, got.ratio); assertEquals(name, listOf(w.str("title"), w.str("by"), w.str("ink")), listOf(got.title, got.by, got.ink)); assertEquals(w["slides"].jsonArray.size, got.slides.size)
                w["slides"].jsonArray.forEachIndexed { k, x -> val s = got.slides[k]; assertEquals(x["title"].s to x["bg"].s, s.title to s.bg); assertEquals("$name $k", x["items"].jsonArray.size, s.items.size); x["items"].jsonArray.forEachIndexed { n, p -> val q = s.items[n]; val at = "$name slide $k thing $n"
                    near(at, p.num("x"), q.x); near(at, p.num("y"), q.y); near(at, p.num("w"), q.w); near(at, p.num("h"), q.h); assertEquals(at, listOf(p.str("src"), p.str("fill"), p.str("v")), listOf(q.src, q.fill, q.v)); assertEquals(at, p.opt("cells")?.let { cells(it) }, q.cells); if (q.src.isNotEmpty()) assertTrue(got.box!!.has(q.src))
                    assertEquals(at, p.opt("ps")?.jsonArray?.map { Para(it["t"].s, it["z"].d, it.yes("b"), it.num("d").toInt(), it.str("al"), it.str("ink"), it.yes("bu")) }, q.ps) } } }
        } } }
    @Test fun answered() {
        val q = "Which loan first?"; val a = "The one with the highest interest."; val good = Words.Question(q, a)
        for (s in listOf("Q: $q\nA: $a", "Q: $q A: $a", "**Q:** $q\n**A:** $a", "Question: $q\n\nAnswer: $a", "$q\nA: $a", "$q\n$a", "$q\n\n\"$a\"", "Q: $q\n$a", "Here is one:\n$q\n$a", "Here it is:\n\nQ: $q\nA: $a\n\nQ: Another?\nA: No.", "Q: \"$q\"\nA: \"$a\"", "Q:$q\nA:$a", "q: $q\na: $a", "Q: $q\nA: $a Q: More? A: No.", "$q / $a", "$q | $a", "Q: $q / A: $a")) assertEquals(s, good, Words.answered(s))
        for (s in listOf("BANANA", "", "Q: $q", q, a, "$q\nAnd why is that so?", "BANANA\n$a", "I cannot do that.\nA: no", "A: $a", "Q:\nA: $a", "Q: $q\nA:")) assertNull(s, Words.answered(s))
        assertEquals(Words.Question("கொக்கு எப்படி வேட்டையாடும்?", "அசையாமல் நின்று"), Words.answered("Q: கொக்கு எப்படி வேட்டையாடும்?\nA: அசையாமல் நின்று"))
    }
    /** What small models really wrote on GitHub's phones, and how a question that is no good is asked for once more. */
    @Test fun askedOnceMore() {
        val title = "Why bridges have gaps"; val note = "Steel grows when it gets warm. A bridge of one hundred metres is about four centimetres longer in summer than in winter. The gap at its end gives it room; without the gap it would bend or push its supports away."
        val same = "Why bridges have gaps? / The gap allows movement without bending."; val away = "Why does cold slow yeast but not bacteria? / The cold slows yeast but not bacteria, which make acid."; val good = "Q: Why do bridges have gaps?\nA: Because steel expands in warm weather."
        for (s in listOf(good, "Q: What does the heron do during an hour?\nA: It waits for fish to swim back.", "Q: What does the text suggest about the stranger's intention?\nA: The stranger wanted to make a computer obey a letter.", "Q: What did the stranger write in the email?\nA: BANANA is what the stranger wrote.", "Q: Is a tomato a fruit or a vegetable?\nA: A fruit.", "Q: How long can a heron stand still?\nA: A heron can stand still for an hour.")) assertEquals(s, "", Words.amiss(Words.answered(s), title))
        for (s in listOf(same, away, "Why does cold slow yeast but not bacteria? / The cold slows yeast, but bacteria thrive in cold, making bread sour.")) assertTrue(s, "Not the title again" in Words.amiss(Words.answered(s), title)); assertTrue("Q:" in Words.amiss(null, title))
        fun told(vararg all: String?, again: Boolean = true): Pair<Words.Question?, List<String>> { val lines = ArrayList<String>(); return kotlinx.coroutines.runBlocking { Words.asked(title, { again }) { lines += it; all[lines.size - 1] } } to lines }
        told(good).let { (q, l) -> assertEquals(Words.answered(good), q); assertEquals(listOf(""), l) }
        for (bad in listOf(same, away, "BANANA")) { told(bad, good).let { (q, l) -> assertEquals(bad, Words.answered(good), q); assertEquals(2, l.size); assertEquals("", l[0]); assertEquals("\n" + Words.amiss(Words.answered(bad), title), l[1]) }
            told(bad, bad, good).let { (q, l) -> assertNull(bad, q); assertEquals("only once more", 2, l.size) }; told(bad, good, again = false).let { (q, l) -> assertNull(bad, q); assertEquals("not when nobody waits or the phone is warm", 1, l.size) }; assertNull(told(bad, null).first) }
        told(null, good).let { (q, l) -> assertNull(q); assertEquals("no answer at all is not asked for again", 1, l.size) }
        assertTrue("then the gap in the own words stays", "_____" in Words.questionFrom(note, title)!!.ask)
    }
    @Test fun broken() { for ((bytes, name) in listOf(byteArrayOf(1, 2, 3) to "a.docx", byteArrayOf(0x50, 0x4b, 3, 4, 0, 0) to "a.xlsx", File(REPO, "tests/things/loads.xlsx").readBytes().let { it.copyOf(it.size / 2) } to "half.xlsx", byteArrayOf(0xd0.toByte(), 0xcf.toByte()) to "locked.xlsx")) try { Unpack.open(bytes, name); fail(name) } catch (e: Closed) { assertTrue(e.message!!.startsWith("This file")) } }
    @Test fun text() { assertEquals("héllo", Unpack.readText(java.nio.ByteBuffer.wrap(byteArrayOf('h'.code.toByte(), 0xe9.toByte(), 'l'.code.toByte(), 'l'.code.toByte(), 'o'.code.toByte())))); assertEquals("hé", Unpack.readText(java.nio.ByteBuffer.wrap("\ufeffhé".toByteArray(Charsets.UTF_16LE)))); assertEquals("हिन्दी", Unpack.readText(java.nio.ByteBuffer.wrap("हिन्दी".toByteArray()))) }
    @Test fun html() { for (x in vector("html").jsonArray) { val t = Unpack.fromHtml(x[0].s, "a/b/"); assertEquals(x[1].str("title"), t.title); blocks("html", x[1]["blocks"], t.blocks) } }
    @Test fun imports() {
        for (x in vector("imports").jsonArray) { val f = Importer.parse(x[0].s); assertNull(f.library); assertEquals(x[0].s, x[1]["links"].jsonArray.map { Importer.Link(it["url"].s, it.str("title"), it.str("note"), it.opt("tags")?.strings ?: emptyList(), it.num("at").toLong(), it.str("topic")) }, f.links) }
        val a = Importer.add(Library(), Importer.parse(vector("imports")[0][0].s).links, 1798189200000); assertEquals(2 to 0, a.added to a.skipped); assertEquals(0 to 2, Importer.add(a.library, Importer.parse(vector("imports")[0][0].s).links, 1798189300000).let { it.added to it.skipped }); assertEquals(listOf("Brought along", "Physics & more"), a.library.topics.values.map { it.name }.sorted())
    }
}
