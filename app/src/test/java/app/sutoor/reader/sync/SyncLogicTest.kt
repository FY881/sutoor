package app.sutoor.reader.sync

import app.sutoor.reader.book
import app.sutoor.reader.privacy.E2E
import app.sutoor.reader.privacy.Pin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** [track-a] #115 #116 #117/#118 #119 #120 #121 #129/#130 crypto. */
class SyncLogicTest {

    private val fakeDb = "SQLite format 3\u0000".toByteArray() + ByteArray(200) { it.toByte() }

    // ---------------------------------------------------------------- #115 backup
    @Test fun backupRoundTripPlainAndEncryptedStripsSecrets() {
        val prefs = mapOf(
            "sutoor.xml" to "<map><string name=\"theme\">teal</string></map>".toByteArray(),
            "sutoor_a.xml" to "<map><boolean name=\"offline\" value=\"true\" />\n    <string name=\"sec_webdav_pass\">AAAA</string></map>".toByteArray(),
        )
        val c = Backup.Contents(Backup.Manifest(1, "sutoor 1.0", 3, 1234L, 10, 20, "Pixel"), fakeDb, prefs)
        val plain = Backup.pack(c)
        val back = Backup.unpack(plain)
        assertEquals(c.manifest, back.manifest); assertArrayEquals(fakeDb, back.db)
        assertFalse(String(back.prefs.getValue("sutoor_a.xml")).contains("sec_"))
        assertTrue(String(back.prefs.getValue("sutoor_a.xml")).contains("offline"))

        val enc = Backup.pack(c, "correct horse", iter = 1000)
        assertTrue(Backup.needsPassphrase(enc))
        assertArrayEquals(fakeDb, Backup.unpack(enc, "correct horse", iter = 1000).db)
        try { Backup.unpack(enc, "wrong", iter = 1000); fail() } catch (e: Backup.BackupException) { assertEquals("bad_passphrase", e.reason) }
        try { Backup.unpack(enc); fail() } catch (e: Backup.BackupException) { assertEquals("passphrase", e.reason) }
    }

    @Test fun backupRejectsNewerAndForeignFiles() {
        val c = Backup.Contents(Backup.Manifest(1, "x", 9, 1L, 0, 0, ""), fakeDb, emptyMap())
        try { Backup.unpack(Backup.pack(c), maxDbVersion = 3); fail() } catch (e: Backup.BackupException) { assertEquals("newer", e.reason) }
        val bo = ByteArrayOutputStream(); ZipOutputStream(bo).use { z -> z.putNextEntry(ZipEntry("x.txt")); z.write(1); z.closeEntry() }
        try { Backup.unpack(bo.toByteArray()); fail() } catch (e: Backup.BackupException) { assertEquals("not_backup", e.reason) }
        assertTrue(Backup.fileName(0).matches(Regex("sutoor-backup-\\d{8}-\\d{4}\\.sutoor")))
    }

    // ---------------------------------------------------------------- #116 pruning
    @Test fun autoBackupKeepsNewestN() {
        val names = listOf("sutoor-backup-20261001-0300.sutoor", "sutoor-backup-20261003-0300.sutoor", "notes.txt", "sutoor-backup-20261002-0300.sutoor")
        assertEquals(listOf("sutoor-backup-20261001-0300.sutoor"), AutoBackup.toPrune(names, 2))
        assertTrue(AutoBackup.toPrune(names, 5).isEmpty())
    }

    // ---------------------------------------------------------------- #117/#118 E2E + merge
    @Test fun e2eEncryptDecryptAndWrongPassphrase() {
        val data = "سطور".toByteArray()
        val enc = E2E.encrypt(data, "passphrase!", 1000)
        assertFalse(String(enc).contains("سطور"))
        assertArrayEquals(data, E2E.decrypt(enc, "passphrase!", 1000))
        try { E2E.decrypt(enc, "nope", 1000); fail() } catch (_: E2E.BadPassphrase) {}
        val bad = enc.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        try { E2E.decrypt(bad, "passphrase!", 1000); fail() } catch (_: E2E.BadPassphrase) {}
        assertEquals("https://h/a/c.xml", Opds.resolve("https://h/a/b.xml", "c.xml"))
        assertEquals("https://h/a/c.xml", Opds.resolve("https://h/a/b/x.xml", "../c.xml"))
        assertEquals("https://cdn.x/y", Opds.resolve("https://h/a", "//cdn.x/y"))
    }

    @Test fun syncMergeNewestPositionWinsNotesUnionTombstonesWin() {
        val a = SyncState(
            mapOf("k1" to SyncBook("k1", 0.5, "L5", 50, true, false, false, 50), "k2" to SyncBook("k2", 0.9, null, 90, false, false, true, 90)),
            mapOf("n1" to SyncNote("n1", "k1", "HIGHLIGHT", "{}", "text", null, 1, 5, null, 0.1), "n3" to SyncNote("n3", "k1", "NOTE", "{}", "x", "y", 0, 6, null, 0.2)),
            mapOf("Arabic" to setOf("k1")), "phone", 100,
        )
        val b = SyncState(
            mapOf("k1" to SyncBook("k1", 0.8, "L8", 80, false, false, false, 80)),
            mapOf("n2" to SyncNote("n2", "k1", "BOOKMARK", "{}", null, null, 0, 7, null, 0.3), "n3" to SyncNote("n3", "k1", "NOTE", "", null, null, 0, 0, null, 0.0, deleted = true)),
            mapOf("Arabic" to setOf("k3"), "Sci" to setOf("k2")), "tablet", 200,
        )
        val m = SyncState.merge(a, b)
        assertEquals(0.8, m.books.getValue("k1").progression, 1e-9)
        assertEquals(0.9, m.books.getValue("k2").progression, 1e-9)
        assertEquals(setOf("n1", "n2", "n3"), m.notes.keys); assertTrue(m.notes.getValue("n3").deleted)
        assertEquals(setOf("k1", "k3"), m.collections.getValue("Arabic"))
        val again = SyncState.parse(m.toJson())
        assertEquals(m.books, again.books); assertEquals(m.notes, again.notes); assertEquals(m.collections, again.collections)
        assertEquals(SyncState.noteId("k", "NOTE", "{}", 1), SyncState.noteId("k", "NOTE", "{}", 1))
    }

    // ---------------------------------------------------------------- #119 Wi-Fi transfer HTTP
    @Test fun httpRequestParsingAndSafeNames() {
        val raw = "POST /upload?k=abc123&name=%D8%A7%D9%84%D8%A3%D9%8A%D8%A7%D9%85.epub HTTP/1.1\r\nHost: x\r\nContent-Length: 5\r\n\r\nhello"
        val inp = ByteArrayInputStream(raw.toByteArray())
        val r = Http.readRequest(inp)!!
        assertEquals("POST", r.method); assertEquals("/upload", r.path); assertEquals("abc123", r.query["k"]); assertEquals("الأيام.epub", r.query["name"])
        assertEquals("5", r.headers["content-length"])
        val bo = ByteArrayOutputStream(); Http.copyN(inp, bo, 5); assertEquals("hello", bo.toString())
        assertEquals("book.pdf", Http.safeFileName("../../etc/book.pdf"))
        assertEquals("كتاب.mobi", Http.safeFileName("C:\\x\\كتاب.mobi"))
        assertNull(Http.safeFileName("virus.apk")); assertNull(Http.safeFileName(".."))
        assertEquals(6, Http.randomKey().length)
        assertTrue(Http.page("k1").contains("\"k1\""))
    }

    // ---------------------------------------------------------------- #120 OPDS
    @Test fun opdsNavigationAcquisitionCoverNextAndSearch() {
        val xml = """<?xml version="1.0"?><feed xmlns="http://www.w3.org/2005/Atom" xmlns:opds="http://opds-spec.org/2010/catalog">
            <title>Calibre</title>
            <link rel="next" href="?page=2" type="application/atom+xml;profile=opds-catalog"/>
            <link rel="search" href="/opds/search/{searchTerms}" type="application/atom+xml"/>
            <entry><title>By author</title><id>nav1</id><link rel="subsection" href="/opds/authors" type="application/atom+xml;profile=opds-catalog;kind=navigation"/></entry>
            <entry><title>الأيام</title><id>b1</id><author><name>طه حسين</name></author><summary>سيرة</summary>
              <link rel="http://opds-spec.org/acquisition" href="/get/pdf/1" type="application/pdf"/>
              <link rel="http://opds-spec.org/acquisition" href="/get/epub/1" type="application/epub+zip"/>
              <link rel="http://opds-spec.org/image/thumbnail" href="/thumb/1" type="image/jpeg"/></entry>
        </feed>"""
        val f = Opds.parse(xml.toByteArray(), "https://lib.example/opds")
        assertEquals("Calibre", f.title); assertEquals(2, f.entries.size)
        assertEquals("https://lib.example/opds?page=2", f.next)
        assertEquals("https://lib.example/opds/search/{searchTerms}", f.searchTemplate)
        assertEquals("https://lib.example/opds/authors", f.entries[0].navigation?.href); assertFalse(f.entries[0].isBook)
        val b = f.entries[1]
        assertEquals("طه حسين", b.author); assertEquals("https://lib.example/get/epub/1", b.bestDownload?.href); assertEquals("epub", Opds.extension(b.bestDownload!!))
        assertEquals("https://lib.example/thumb/1", b.cover)
        assertEquals("https://x/s?q=%D8%B7%D9%87%20%D8%AD%D8%B3%D9%8A%D9%86", Opds.searchUrl("https://x/s?q={searchTerms}", "طه حسين"))
        val osd = """<OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/"><Url type="application/atom+xml" template="/s?q={searchTerms}&amp;p={startPage?}"/></OpenSearchDescription>"""
        assertEquals("https://lib.example/s?q={searchTerms}&p={startPage?}", Opds.parseOpenSearch(osd.toByteArray(), "https://lib.example/osd.xml"))
        assertEquals(Opds.defaults, Opds.decodeCatalogs(Opds.encodeCatalogs(Opds.defaults)))
    }

    // ---------------------------------------------------------------- #121 import from other readers
    @Test fun importMoonPositionsAndJsonProgressAndQuotes() {
        assertEquals(0.456, ImportOther.parseMoonPo("/sdcard/Books/Dune.epub.po", "1703012345678*12@0#3456:45.6%")!!.percent, 1e-9)
        val json = """{"docs":[{"file_name":"الأيام.epub","percent":72.5,"quotes":[{"text":"نص مقتبس طويل","note":"مهم"}]},{"title":"Dune","progress":0.3}]}"""
        val bo = ByteArrayOutputStream()
        ZipOutputStream(bo).use { z ->
            z.putNextEntry(ZipEntry("library.json")); z.write(json.toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("positions/Snow.fb2.po")); z.write("1*1@0#1:10%".toByteArray()); z.closeEntry()
        }
        val f = ImportOther.scan(bo.toByteArray())
        assertEquals(setOf("الأيام.epub", "Dune", "Snow.fb2"), f.progress.map { it.name }.toSet())
        assertEquals(0.725, f.progress.first { it.name == "الأيام.epub" }.percent, 1e-9)
        assertEquals("الأيام.epub", f.quotes.single().bookName); assertEquals("مهم", f.quotes.single().note)
        val lib = listOf(book(1, "الايام"), book(2, "Dune Messiah"), book(3, "Dune"))
        assertEquals(1L, ImportOther.match("الأيام.epub", lib)?.id)
        assertEquals(3L, ImportOther.match("Dune", lib)?.id)
        assertNull(ImportOther.match("Nothing.pdf", lib))
    }

    // ---------------------------------------------------------------- #130 PIN
    @Test fun pinHashVerifiesAndRejects() {
        assertTrue(Pin.valid("1234")); assertFalse(Pin.valid("12a4")); assertFalse(Pin.valid("123"))
        val h = Pin.hash("2468")
        assertTrue(Pin.verify("2468", h)); assertFalse(Pin.verify("2469", h)); assertFalse(Pin.verify("2468", "garbage"))
        assertFalse(h.contains("2468"))
        assertNotNull(h)
    }
}
