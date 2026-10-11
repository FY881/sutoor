package app.sutoor.reader

import app.sutoor.reader.data.*
import org.junit.Assert.*
import org.junit.Test

fun book(
    id: Long, title: String, author: String? = null, format: BookFormat = BookFormat.EPUB, size: Long = 1000,
    uri: String = "file:///storage/emulated/0/Books/$title.epub", added: Long = id, read: Long = 0, progression: Double = 0.0,
    fav: Boolean = false, toRead: Boolean = false, haveRead: Boolean = false, deleted: Long = 0, series: String? = null,
    language: String? = null, modified: Long = 0, missing: Boolean = false,
) = Book(
    id = id, key = "k$id", uri = uri, fileName = "$title.${format.name.lowercase()}", title = title, author = author, format = format, size = size,
    folder = null, addedAt = added, lastReadAt = read, progression = progression, locator = null, favorite = fav, toRead = toRead, haveRead = haveRead,
    coverPath = null, missing = missing, series = series, language = language, deletedAt = deleted, modifiedAt = modified,
)

class LibraryModelTest {
    private val books = listOf(
        book(1, "Anna Karenina", "Leo Tolstoy", BookFormat.PDF, size = 1_500_000, read = 50, progression = 0.3, fav = true),
        book(2, "The Call of the Wild", "Jack London", size = 196_000, added = 10, haveRead = true, modified = 5),
        book(3, "مقدمة ابن خلدون", "ابن خلدون", size = 3_000, read = 90, toRead = true, series = "كلاسيكيات", uri = "file:///storage/emulated/0/Download/x.epub"),
        book(4, "Deleted one", "Someone", deleted = 77),
        book(5, "Relativity", "Albert Einstein, Robert Lawson", BookFormat.PDF, size = 10, series = "Science"),
    )

    @Test fun drawerHasFifteenSectionsInReadEraOrder() {
        assertEquals(15, Section.entries.size)
        assertEquals(listOf("READING_NOW", "BOOKS", "FAVORITES", "TO_READ", "HAVE_READ", "AUTHORS", "SERIES", "COLLECTIONS", "QUOTES", "DICTIONARY", "FORMATS", "LANGUAGES", "FOLDERS", "DOWNLOADS", "TRASH"), Section.entries.map { it.name })
    }

    @Test fun sectionsFilterBooks() {
        fun ids(s: Section) = books.filter { LibraryModel.inSection(it, s) }.map { it.id }
        assertEquals(listOf(1L, 3L), ids(Section.READING_NOW))
        assertEquals(listOf(1L, 2L, 3L, 5L), ids(Section.BOOKS))
        assertEquals(listOf(1L), ids(Section.FAVORITES))
        assertEquals(listOf(3L), ids(Section.TO_READ))
        assertEquals(listOf(2L), ids(Section.HAVE_READ))
        assertEquals(listOf(3L), ids(Section.DOWNLOADS))
        assertEquals(listOf(4L), ids(Section.TRASH))
    }

    @Test fun tenSortKeysWithDirection() {
        assertEquals(10, SortKey.entries.size)
        val l = books.filter { !it.inTrash }
        assertEquals(listOf(1L, 2L, 3L, 5L), LibraryModel.sort(l, SortSpec(SortKey.SIZE, false)).map { it.id })
        assertEquals(listOf(5L, 3L, 2L, 1L), LibraryModel.sort(l, SortSpec(SortKey.SIZE, true)).map { it.id })
        assertEquals(3L, LibraryModel.sort(l, SortSpec(SortKey.DATE_READ, false)).first().id)
        assertEquals("Albert Einstein, Robert Lawson", LibraryModel.sort(l, SortSpec(SortKey.FIRSTNAME, true)).first().author)
        assertEquals("Jack London", LibraryModel.sort(l.take(2), SortSpec(SortKey.LASTNAME, true)).first().author)
        assertEquals(2L, LibraryModel.sort(l, SortSpec(SortKey.MODIFIED, false)).first().id)
        assertEquals(BookFormat.EPUB, LibraryModel.sort(l, SortSpec(SortKey.FORMAT, true)).first().format)
    }

    @Test fun sortSpecRoundTripsAndDefaultsPerSection() {
        val s = SortSpec(SortKey.FILE_NAME, false)
        assertEquals(s, SortSpec.decode(s.encode(), Section.BOOKS))
        assertEquals(SortSpec(SortKey.DATE_READ, false), SortSpec.decode(null, Section.READING_NOW))
        assertEquals(SortSpec(SortKey.DELETED, false), SortSpec.decode("garbage", Section.TRASH))
        assertFalse(SortKey.DELETED in LibraryModel.sortKeysFor(Section.BOOKS))
        assertEquals(listOf(SortKey.FIRSTNAME, SortKey.LASTNAME), LibraryModel.sortKeysFor(Section.AUTHORS))
    }

    @Test fun groupingAuthorsSeriesFormatsLanguages() {
        val l = books.filter { !it.inTrash }
        val authors = LibraryModel.groups(l, Section.AUTHORS, "?")
        assertTrue("Albert Einstein" in authors && "Robert Lawson" in authors)
        assertEquals(setOf("كلاسيكيات", "Science"), LibraryModel.groups(l, Section.SERIES, "?").keys)
        assertEquals(2, LibraryModel.groups(l, Section.FORMATS, "?")["PDF"]!!.size)
        assertEquals(setOf("en", "ar"), LibraryModel.groups(l, Section.LANGUAGES, "?").keys)
        val cols = LibraryModel.groups(l, Section.COLLECTIONS, "?", mapOf(1L to setOf(9L)), mapOf(9L to "Russian"))
        assertEquals(listOf(1L), cols["Russian"]!!.map { it.id })
    }

    @Test fun authorSplittingAndNames() {
        assertEquals(listOf("أحمد", "محمود"), LibraryModel.splitAuthors("أحمد، محمود"))
        assertEquals(listOf("A", "B", "C"), LibraryModel.splitAuthors("A, B & C"))
        assertEquals("Leo" to "Tolstoy", LibraryModel.firstLast("Leo Tolstoy"))
        assertEquals("Plato" to "Plato", LibraryModel.firstLast("Plato"))
    }

    @Test fun filtersAndSearch() {
        val l = books.filter { !it.inTrash }
        assertEquals(listOf(2L), LibraryModel.applyFilters(l, setOf(LibFilter.NO_SERIES, LibFilter.NO_COLLECTION), mapOf(1L to setOf(1L))).filter { it.haveRead }.map { it.id })
        assertEquals(listOf(5L), LibraryModel.applyFilters(l, setOf(LibFilter.UNREAD, LibFilter.NO_COLLECTION), emptyMap()).filter { it.series == "Science" }.map { it.id })
        assertEquals(listOf(3L), LibraryModel.search(l, "خلدون").map { it.id })
        assertEquals(listOf(1L), LibraryModel.search(l, "tolstoy").map { it.id })
    }

    @Test fun pathsAndLanguageGuess() {
        assertEquals("/storage/emulated/0/Download/كتاب.pdf", LibraryModel.pathOf("file:///storage/emulated/0/Download/%D9%83%D8%AA%D8%A7%D8%A8.pdf"))
        assertEquals("/storage/emulated/0/Books/a b.epub", LibraryModel.pathOf("content://com.android.externalstorage.documents/tree/primary%3ABooks/document/primary%3ABooks%2Fa%20b.epub"))
        assertEquals("ar", LibraryModel.guessLanguage("الأيام"))
        assertEquals("en", LibraryModel.guessLanguage("Dune"))
        assertEquals("ru", LibraryModel.guessLanguage("Война и мир"))
        assertEquals("1.4 MB", LibraryModel.humanSize(1_500_000))
        assertEquals("/storage/emulated/0/Books", LibraryModel.folderOf(books[1]))
    }

    @Test fun excludedFolders() {
        val ex = setOf("/storage/emulated/0/Junk")
        assertTrue(Library.isExcluded("/storage/emulated/0/Junk/a.pdf", ex))
        assertTrue(Library.isExcluded("/storage/emulated/0/Junk", ex))
        assertFalse(Library.isExcluded("/storage/emulated/0/Junkyard/a.pdf", ex))
    }

    @Test fun viewModesAreFour() {
        assertEquals(listOf("FULL", "BRIEF", "THUMBNAILS", "GRID"), ViewMode.entries.map { it.name })
        assertEquals(ViewMode.FULL, ViewMode.of("nope"))
    }
}
