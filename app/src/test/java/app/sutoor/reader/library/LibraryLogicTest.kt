package app.sutoor.reader.library

import app.sutoor.reader.book
import app.sutoor.reader.data.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [track-a] #7 #8 #9 #10 #13 #14 #16 and MiniJson. */
class LibraryLogicTest {

    // ---------------------------------------------------------------- MiniJson
    @Test fun miniJsonRoundTripsArabicEscapesNumbersAndNesting() {
        val v = mapOf("t" to "مرحبا \"x\"\n\t\\", "n" to 3L, "d" to 0.25, "b" to true, "z" to null, "l" to listOf(1L, "a", mapOf("k" to false)))
        val s = MiniJson.write(v)
        assertEquals(v, MiniJson.parse(s))
        assertEquals(mapOf("u" to "é"), MiniJson.parse("{\"u\":\"\\u00e9\"}"))
    }

    @Test(expected = MiniJson.ParseException::class) fun miniJsonRejectsGarbage() { MiniJson.parse("{\"a\":1,}") }

    // ---------------------------------------------------------------- #8 duplicates
    @Test fun duplicatesGroupByHashAndMergeKeepsFurthestAndUnionFlags() {
        val a = book(1, "Book", size = 500, read = 10, progression = 0.2, fav = true)
        val b = book(2, "Book copy", size = 500, read = 50, progression = 0.7)
        val c = book(3, "Other", size = 500)
        val d = book(4, "Same title", size = 900, format = BookFormat.PDF)
        val e = book(5, "same  TITLE", size = 900, format = BookFormat.PDF)
        val groups = Duplicates.groups(listOf(a, b, c, d, e), mapOf(1L to "aa", 2L to "aa", 3L to "bb"))
        assertEquals(2, groups.size)
        val g = groups.first { it.any { x -> x.id == 1L } }
        assertEquals(2L, g.first().id) // read last → kept
        val m = Duplicates.plan(g)
        assertEquals(2L, m.keep.id); assertEquals(0.7, m.progression, 1e-9); assertTrue(m.favorite); assertEquals(listOf(1L), m.drop.map { it.id })
        assertTrue(groups.any { gg -> gg.map { it.id }.toSet() == setOf(4L, 5L) })
    }

    @Test fun trashIsNeverADuplicate() {
        assertTrue(Duplicates.groups(listOf(book(1, "x", size = 5), book(2, "x", size = 5, deleted = 9)), emptyMap()).isEmpty())
    }

    // ---------------------------------------------------------------- #9 smart collections
    @Test fun smartRulesEvaluateAndRoundTrip() {
        val now = 100L * 86_400_000L
        val r = SmartRules(true, listOf(Rule(RuleField.FORMAT, RuleOp.IS, "PDF,CBZ"), Rule(RuleField.PROGRESS, RuleOp.LESS, "50")))
        assertEquals(r, SmartRules.decode(r.encode()))
        assertTrue(r.matches(book(1, "a", format = BookFormat.PDF, progression = 0.3), emptySet(), now))
        assertFalse(r.matches(book(2, "b", format = BookFormat.EPUB, progression = 0.3), emptySet(), now))
        val any = SmartRules(false, listOf(Rule(RuleField.TAG, RuleOp.IS, "فلسفة"), Rule(RuleField.AUTHOR, RuleOp.CONTAINS, "محفوظ")))
        assertTrue(any.matches(book(3, "c", author = "نجيب محفوظ"), emptySet(), now))
        assertTrue(any.matches(book(4, "d"), setOf("فلسفه"), now)) // ta marbuta insensitive
        val recent = SmartRules(true, listOf(Rule(RuleField.ADDED_DAYS, RuleOp.LESS, "30")))
        assertTrue(recent.matches(book(5, "e", added = now - 3 * 86_400_000L), emptySet(), now))
        assertFalse(recent.matches(book(6, "f", added = now - 40 * 86_400_000L), emptySet(), now))
        assertFalse(recent.matches(book(7, "g", added = now, deleted = 1), emptySet(), now))
        assertNull(SmartRules.decode("nope"))
        assertEquals(6, SmartRules.presets.size)
    }

    // ---------------------------------------------------------------- #10 colours
    @Test fun twelveTagColoursWithReadableText() {
        assertEquals(12, TagColors.palette.size)
        assertEquals(0xFF1A1A1A, TagColors.onColor(0xFFFDD835)) // yellow → dark text
        assertEquals(0xFFFFFFFF, TagColors.onColor(0xFF3949AB)) // indigo → white text
        assertNull(TagColors.of(0)); assertNotNull(TagColors.of(12))
    }

    // ---------------------------------------------------------------- #7 folder tree
    @Test fun folderTreeCountsAndCollapses() {
        val l = listOf(
            book(1, "a", uri = "file:///storage/emulated/0/Books/Arabic/a.epub"),
            book(2, "b", uri = "file:///storage/emulated/0/Books/Arabic/b.epub"),
            book(3, "c", uri = "file:///storage/emulated/0/Books/c.epub"),
            book(4, "d", uri = "file:///storage/emulated/0/Download/d.pdf"),
        )
        val root = FolderTree.build(l)
        assertEquals("/storage/emulated/0", root.path)
        assertEquals(4, root.total)
        val books = FolderTree.find(root, "/storage/emulated/0/Books")!!
        assertEquals(3, books.total); assertEquals(1, books.books.size); assertEquals(listOf("Arabic"), books.children.map { it.name })
        assertEquals(listOf("0", "Books", "Arabic"), FolderTree.crumbs(root, "/storage/emulated/0/Books/Arabic").map { it.name })
        assertEquals("كتب جديدة", FolderTree.cleanName(" كتب/جديدة: ".replace("/", " ").replace(":", "")))
        assertNull(FolderTree.cleanName("..."))
        assertEquals("ab", FolderTree.cleanName("a/b"))
    }

    // ---------------------------------------------------------------- #14 generated covers
    @Test fun coverStyleIsStableScriptAwareAndLinesFit() {
        val s1 = CoverGen.style("الأيام", "طه حسين", null); val s2 = CoverGen.style("الأيام", "طه حسين", null)
        assertEquals(s1, s2); assertTrue(s1.rtl)
        assertFalse(CoverGen.style("Dune", "Frank Herbert", "en").rtl)
        val lines = CoverGen.lines("one two three four five six seven eight nine ten eleven twelve", 10, 3)
        assertEquals(3, lines.size); assertTrue(lines.last().endsWith("…"))
        assertEquals(listOf("حديث", "الأربعاء"), CoverGen.lines("حديث الأربعاء", 8, 4))
        assertTrue(CoverGen.titleScale("x".repeat(60)) < CoverGen.titleScale("short"))
    }

    // ---------------------------------------------------------------- #16 search text
    @Test fun ftsQueryNormalisedLikeTheIndex() {
        assertEquals("ايام* طه*", SearchText.matchQuery("الأيّام  طه"))
        assertTrue(SearchText.indexForm("الأيام").split(' ').containsAll(listOf("الايام", "ايام")))
        assertNull(SearchText.matchQuery("  ،؛ "))
    }

    // ---------------------------------------------------------------- #13 reading list
    @Test fun readingListSignsVerifiesDetectsTamperAndMatchesByKey() {
        val keys = ReadingList.newKeyPair()
        val books = listOf(book(1, "الأيام", "طه حسين"), book(2, "Dune", "Frank Herbert"))
        val text = ReadingList.export("قائمتي", books, keys)
        val v = ReadingList.parse(text)
        assertTrue(v.valid); assertEquals("قائمتي", v.doc.name); assertEquals(listOf("k1", "k2"), v.doc.items.map { it.key })
        val (found, missing) = ReadingList.match(v.doc, listOf(book(2, "Dune renamed"), book(9, "x")))
        assertEquals(listOf(2L), found.map { it.id }); assertEquals(listOf("الأيام"), missing.map { it.title })
        val tampered = text.replace("Dune", "Dunk")
        assertFalse(ReadingList.parse(tampered).valid)
        val qr = ReadingList.forQr("q", books, keys)!!
        assertTrue(qr.startsWith(ReadingList.QR_PREFIX)); assertTrue(ReadingList.parse(qr).valid)
    }
}
