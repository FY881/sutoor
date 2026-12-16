package app.sutoor.reader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.1 (Omar recording 2026-12-14): junk embedded PDF metadata («a8» by «9ofe») never replaces the file name. */
class BookTitlesTest {
    @Test fun junkTitlesAreRejected() {
        listOf(null, "", "  ", "a8", "9ofe", "a8x", "Untitled", "untitled document", "Microsoft Word - novel.doc", "Adobe Acrobat",
            "novel.pdf", "3f2a9c1b77e0", "IMG_2034", "123456", "--", "بدون عنوان", "PDFCreator").forEach {
            assertFalse("should reject «$it»", BookTitles.meaningfulTitle(it))
        }
    }

    @Test fun realTitlesAreKept() {
        listOf("الأيام", "Moby Dick", "1984 by night", "Harry Potter 3", "رواية ساق البامبو", "War and Peace", "SQL").forEach {
            assertTrue("should keep «$it»", BookTitles.meaningfulTitle(it))
        }
    }

    @Test fun authors() {
        assertFalse(BookTitles.meaningfulAuthor("9ofe"))
        assertFalse(BookTitles.meaningfulAuthor("admin"))
        assertFalse(BookTitles.meaningfulAuthor("Microsoft Word"))
        assertFalse(BookTitles.meaningfulAuthor(" "))
        assertTrue(BookTitles.meaningfulAuthor("طه حسين"))
        assertTrue(BookTitles.meaningfulAuthor("Ed"))
        assertTrue(BookTitles.meaningfulAuthor("Herman Melville"))
    }

    @Test fun fileNameIsCleaned() {
        assertEquals("ساق البامبو", BookTitles.fromFileName("ساق_البامبو.pdf"))
        assertEquals("my great book", BookTitles.fromFileName("/storage/emulated/0/Download/my-great.book.pdf"))
        assertEquals("tale", BookTitles.fromFileName("tale.fb2.zip"))
        assertEquals("a b", BookTitles.fromFileName("  a__b .epub"))
        assertTrue(BookTitles.fromFileName("").isNotBlank())
    }

    @Test fun pickPrefersMeaningfulMetadataElseFileName() {
        assertEquals("ساق البامبو", BookTitles.pickTitle("a8", "ساق_البامبو.pdf"))
        assertEquals("Moby Dick", BookTitles.pickTitle("  Moby   Dick ", "md.pdf"))
        assertNull(BookTitles.pickAuthor("9ofe"))
        assertEquals("طه حسين", BookTitles.pickAuthor(" طه  حسين "))
    }

    @Test fun displayNeverBlank() {
        assertEquals("x y", BookTitles.display("  ", "x_y.pdf"))
        assertEquals("Title", BookTitles.display("Title", "x_y.pdf"))
    }
}
