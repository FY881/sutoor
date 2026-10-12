package app.sutoor.reader.formats

import app.sutoor.reader.convert.BookContent
import app.sutoor.reader.convert.EpubWriter
import app.sutoor.reader.data.BookFormat
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

/** [track-a] #47-#54 with tiny synthetic fixtures built in code (no binary test files in the repo). */
class FormatsTest {

    // ------------------------------------------------------------------ helpers
    private fun allText(b: BookContent) = b.chapters.joinToString("\n") { it.bodyHtml }

    private fun assertValidEpub(book: BookContent) {
        val bo = ByteArrayOutputStream(); EpubWriter.write(book, bo)
        val bytes = bo.toByteArray()
        assertEquals("mimetype", String(bytes, 30, 8))
        val f = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val data = z.readBytes()
                if (e.name.endsWith(".xhtml") || e.name.endsWith(".opf")) f.newDocumentBuilder().parse(ByteArrayInputStream(data))
            }
        }
    }

    private fun zip(vararg files: Pair<String, ByteArray>): ByteArray {
        val bo = ByteArrayOutputStream()
        ZipOutputStream(bo).use { z -> files.forEach { (n, c) -> z.putNextEntry(ZipEntry(n)); z.write(c); z.closeEntry() } }
        return bo.toByteArray()
    }

    private val png1x1: ByteArray = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D, 0x49, 0x48, 0x44, 0x52, 0, 0, 0, 1, 0, 0, 0, 1, 8, 6, 0, 0, 0,
        0x1F, 0x15, 0xC4.toByte(), 0x89.toByte(), 0, 0, 0, 0x0A, 0x49, 0x44, 0x41, 0x54, 0x78, 0x9C.toByte(), 0x63, 0, 1, 0, 0, 5, 0, 1,
        0x0D, 0x0A, 0x2D, 0xB4.toByte(), 0, 0, 0, 0, 0x49, 0x45, 0x4E, 0x44, 0xAE.toByte(), 0x42, 0x60, 0x82.toByte(),
    )

    // ------------------------------------------------------------------ RTF (#48)
    @Test fun rtfArabicUnicodeBoldAndParagraphs() {
        val rtf = "{\\rtf1\\ansi\\ansicpg1256\\deff0{\\fonttbl{\\f0\\fnil\\fcharset178 Arial;}}" +
            "{\\info{\\title Kitab}{\\author Omar}}" +
            "\\pard\\rtlpar\\f0 \\u1605?\\u1585?\\u1581?\\u1576?\\u1575? {\\b bold} \\par " +
            "Second \\'e3\\par}"
        val b = FormatRouter.convert(BookFormat.RTF, rtf.toByteArray(Charsets.ISO_8859_1), "x.rtf")
        val t = allText(b)
        assertTrue(t, t.contains("مرحبا"))
        assertTrue(t, t.contains("<b>bold</b>") || t.contains("<strong>bold</strong>"))
        assertTrue(t, t.contains("Second"))
        assertEquals("Kitab", b.title)
        assertValidEpub(b)
    }

    // ------------------------------------------------------------------ MOBI (#47)
    private fun be16(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())
    private fun be32(v: Int) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())

    private fun mobi(text: ByteArray, compression: Int, title: String, author: String, encryption: Int = 0): ByteArray {
        val hl = 0xE8
        val r0 = ByteArray(16 + hl)
        be16(compression).copyInto(r0, 0); be32(text.size).copyInto(r0, 4); be16(1).copyInto(r0, 8); be16(4096).copyInto(r0, 10)
        be16(encryption).copyInto(r0, 12)
        "MOBI".toByteArray().copyInto(r0, 16); be32(hl).copyInto(r0, 20); be32(2).copyInto(r0, 24); be32(65001).copyInto(r0, 28)
        be32(6).copyInto(r0, 36)
        be32(-1).copyInto(r0, 108) // no images
        be32(0x40).copyInto(r0, 128)
        val exth = ByteArrayOutputStream()
        val recs = listOf(100 to author.toByteArray(), 503 to title.toByteArray())
        val body = ByteArrayOutputStream(); recs.forEach { (t, d) -> body.write(be32(t)); body.write(be32(d.size + 8)); body.write(d) }
        exth.write("EXTH".toByteArray()); exth.write(be32(12 + body.size())); exth.write(be32(recs.size)); exth.write(body.toByteArray())
        val rec0 = r0 + exth.toByteArray() + ByteArray(4)
        val records = listOf(rec0, text)
        val headerLen = 78 + records.size * 8 + 2
        val out = ByteArrayOutputStream()
        val name = ByteArray(32); "test".toByteArray().copyInto(name)
        out.write(name); out.write(ByteArray(28)); out.write("BOOKMOBI".toByteArray()); out.write(ByteArray(8)); out.write(be16(records.size))
        var off = headerLen
        records.forEachIndexed { i, r -> out.write(be32(off)); out.write(be32(i)); off += r.size }
        out.write(ByteArray(2)); records.forEach { out.write(it) }
        return out.toByteArray()
    }

    @Test fun palmDocDecompressesLiteralsBackrefsAndSpacePairs() {
        // "abc" + back-reference (distance 3, length 3) + 0xE8 = space + 'h'
        val src = byteArrayOf('a'.code.toByte(), 'b'.code.toByte(), 'c'.code.toByte(), 0x80.toByte(), 0x18, 0xE8.toByte())
        assertEquals("abcabc h", String(Mobi.palmDoc(src)))
    }

    @Test fun mobiUncompressedArabicWithPagebreaksAndExth() {
        val para = "<p>" + "مرحبا بالعالم من كتاب عربي قصير. ".repeat(12) + "</p>"
        val html = "<html><body><h1>الفصل الأول</h1>$para<mbp:pagebreak/><h1>الفصل الثاني</h1>$para</body></html>"
        val bytes = mobi(html.toByteArray(), 1, "كتاب تجريبي", "عمر")
        assertTrue(Mobi.isMobi(bytes))
        assertEquals(BookFormat.MOBI, FormatRouter.sniff(bytes))
        val b = FormatRouter.convert(BookFormat.MOBI, bytes, "t.mobi")
        assertEquals("كتاب تجريبي", b.title)
        assertEquals("عمر", b.author)
        assertEquals(2, b.chapters.size)
        assertTrue(allText(b).contains("مرحبا بالعالم"))
        assertEquals("ar", b.language)
        assertValidEpub(b)
    }

    @Test fun mobiWithDrmIsRefusedWithReason() {
        val bytes = mobi("<p>x</p>".toByteArray(), 1, "t", "a", encryption = 2)
        try { FormatRouter.convert(BookFormat.AZW3, bytes, "t.azw3"); fail("DRM must be refused") }
        catch (e: FormatRouter.Unsupported) { assertEquals("drm", e.reason) }
    }

    // ------------------------------------------------------------------ DOC (#49)
    private fun le16(b: ByteBuffer, o: Int, v: Int) { b.putShort(o, v.toShort()) }

    /** Minimal OLE2 compound file with a Word 97 FIB + one-piece CLX (UTF-16 text). */
    private fun word97(text: String): ByteArray {
        val ss = 512
        val wd = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN)
        le16(wd, 0, 0xA5EC); le16(wd, 2, 0x00C1); le16(wd, 0x0A, 0x0200)
        le16(wd, 32, 14); le16(wd, 62, 22); wd.putInt(76, text.length); le16(wd, 152, 0x5D)
        val clxLen = 1 + 4 + 16
        wd.putInt(418, 0); wd.putInt(422, clxLen)
        text.toByteArray(Charsets.UTF_16LE).copyInto(wd.array(), 1024)
        val tb = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN)
        tb.put(0, 0x02); tb.putInt(1, 16); tb.putInt(5, 0); tb.putInt(9, text.length); tb.putInt(15, 1024)
        val file = ByteBuffer.allocate(ss * 19).order(ByteOrder.LITTLE_ENDIAN)
        file.putLong(0, Cfb.SIGNATURE); le16(file, 0x18, 0x3E); le16(file, 0x1A, 3); le16(file, 0x1C, 0xFFFE)
        le16(file, 0x1E, 9); le16(file, 0x20, 6); file.putInt(0x2C, 1); file.putInt(0x30, 1); file.putInt(0x38, 4096)
        file.putInt(0x3C, -2); file.putInt(0x44, -2); file.putInt(0x48, 0)
        for (k in 0 until 109) file.putInt(0x4C + k * 4, -1)
        file.putInt(0x4C, 0)
        val fat = ss * 1
        for (k in 0 until 128) file.putInt(fat + k * 4, -1)
        file.putInt(fat, -3); file.putInt(fat + 4, -2)
        for (s in 2..9) file.putInt(fat + s * 4, if (s == 9) -2 else s + 1)
        for (s in 10..17) file.putInt(fat + s * 4, if (s == 17) -2 else s + 1)
        val dir = ss * 2
        fun entry(i: Int, name: String, type: Int, start: Int, size: Int) {
            val o = dir + i * 128
            name.toByteArray(Charsets.UTF_16LE).copyInto(file.array(), o)
            le16(file, o + 64, (name.length + 1) * 2); file.put(o + 66, type.toByte())
            file.putInt(o + 68, -1); file.putInt(o + 72, -1); file.putInt(o + 76, -1)
            file.putInt(o + 116, start); file.putInt(o + 120, size)
        }
        entry(0, "Root Entry", 5, -2, 0); entry(1, "WordDocument", 2, 2, 4096); entry(2, "1Table", 2, 10, 4096)
        wd.array().copyInto(file.array(), ss * 3)
        tb.array().copyInto(file.array(), ss * 11)
        return file.array()
    }

    @Test fun word97PieceTableArabicText() {
        val bytes = word97("مقدمة\rمرحبا بالعالم من وورد\rSecond paragraph\r")
        assertTrue(Cfb.isCfb(bytes))
        val raw = WordDoc.extractText(bytes)
        assertTrue(raw, raw.contains("مرحبا بالعالم من وورد"))
        val b = FormatRouter.convert(BookFormat.DOC, bytes, "w.doc")
        assertTrue(raw + " || " + allText(b), allText(b).contains("Second paragraph"))
        assertValidEpub(b)
    }

    @Test fun txtWithTrailingNewlineKeepsOneParagraphPerLine() {
        val b = app.sutoor.reader.convert.Converters.txt("one line\ntwo line\nthree line\n", "t")
        assertEquals(3, Regex("<p>").findAll(allText(b)).count())
    }

    @Test fun wordFieldInstructionsHidden() {
        assertEquals("see Result here", WordDoc.clean("see \u0013 HYPERLINK \"x\" \u0014Result\u0015 here"))
    }

    @Test fun rtfRenamedAsDocIsSniffed() {
        val b = FormatRouter.convert(BookFormat.DOC, "{\\rtf1\\ansi Hello rtf\\par}".toByteArray(), "really-rtf.doc")
        assertTrue(allText(b).contains("Hello rtf"))
    }

    // ------------------------------------------------------------------ FB3 (#52)
    @Test fun fb3SectionsTitlesAndMeta() {
        val desc = """<?xml version="1.0" encoding="UTF-8"?><fb3-description xmlns="http://www.fictionbook.org/FictionBook3/description" id="1" version="1.0">
            <title><main>رواية</main></title><fb3-relations><subject link="author"><title><main>نجيب محفوظ</main></title></subject></fb3-relations><lang>ar</lang></fb3-description>"""
        val body = """<?xml version="1.0" encoding="UTF-8"?><fb3-body xmlns="http://www.fictionbook.org/FictionBook3/body" id="1">
            <section id="s1"><title><p>الفصل ١</p></title><p>نص <strong>عريض</strong> هنا</p></section>
            <section id="s2"><title><p>الفصل ٢</p></title><p>المزيد</p></section></fb3-body>"""
        val bytes = zip("fb3/description.xml" to desc.toByteArray(), "fb3/body.xml" to body.toByteArray())
        val b = FormatRouter.convert(BookFormat.FB3, bytes, "r.fb3")
        assertEquals("رواية", b.title); assertEquals("نجيب محفوظ", b.author); assertEquals("ar", b.language)
        assertEquals(listOf("الفصل ١", "الفصل ٢"), b.chapters.map { it.title })
        assertTrue(allText(b).contains("<strong>عريض</strong>"))
        assertValidEpub(b)
    }

    @Test fun fb2ZipStillWorks() {
        val fb2 = """<?xml version="1.0" encoding="UTF-8"?><FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0"><description><title-info><book-title>T</book-title><lang>en</lang></title-info></description><body><section><title><p>One</p></title><p>Hello</p></section></body></FictionBook>"""
        val b = FormatRouter.convert(BookFormat.FB2, zip("book.fb2" to fb2.toByteArray()), "book.fb2.zip")
        assertTrue(allText(b).contains("Hello"))
    }

    // ------------------------------------------------------------------ archives / comics (#51, #53, #54)
    @Test fun naturalOrderSortsPagesLikeHumans() {
        val names = listOf("p10.jpg", "p2.jpg", "P1.jpg", "p١١.jpg", "cover.png")
        assertEquals(listOf("cover.png", "P1.jpg", "p2.jpg", "p10.jpg", "p١١.jpg"), names.sortedWith(Archives.naturalOrder))
    }

    @Test fun zipListAndExtractSkipsUnsafePaths() {
        val z = zip("a/book.epub" to byteArrayOf(1, 2), "../evil.txt" to byteArrayOf(3), "__MACOSX/x" to byteArrayOf(4))
        assertEquals(listOf("a/book.epub"), Archives.list(z).map { it.name })
        assertEquals(2, Archives.extractOne(z, "a/book.epub")!!.size)
    }

    @Test fun sevenZipComicRepackedToCbzInNaturalOrder() {
        val f = File.createTempFile("comic", ".cb7")
        SevenZOutputFile(f).use { o ->
            listOf("page10.png", "page2.png", "page1.png", "notes.txt").forEach { n ->
                val e = o.createArchiveEntry(File(n), n); o.putArchiveEntry(e); o.write(png1x1); o.closeArchiveEntry()
            }
        }
        val bytes = f.readBytes(); f.delete()
        assertTrue(Archives.is7z(bytes))
        assertEquals(4, Archives.list(bytes).size)
        val cbz = Archives.comicToCbz(bytes)
        val names = ZipInputStream(ByteArrayInputStream(cbz)).use { z -> generateSequence { z.nextEntry }.map { it.name }.toList() }
        assertEquals(listOf("001.png", "002.png", "003.png"), names)
    }

    @Test fun rarIsDetectedWithClearReason() {
        val rar = "Rar!".toByteArray() + byteArrayOf(0x1A, 0x07, 0x00) + ByteArray(20)
        assertTrue(Archives.isRar(rar))
        try { Archives.comicToCbz(rar); fail() } catch (e: Archives.ArchiveException) { assertEquals("rar", e.reason) }
    }

    @Test fun cbrThatIsReallyZipPassesThrough() {
        val z = zip("1.png" to png1x1)
        assertTrue(Archives.comicToCbz(z).contentEquals(z))
    }

    @Test fun virtualUrisRoundTrip() {
        val u = BookSource.archiveUri("content://x/y%20z.zip", "dir/كتاب.epub")
        assertEquals("content://x/y%20z.zip" to "dir/كتاب.epub", BookSource.parseArchive(u))
        assertNull(BookSource.parseArchive("file:///a.epub"))
        assertEquals("/sdcard/Comics/One", BookSource.parseImages(BookSource.imagesUri("/sdcard/Comics/One")))
    }

    @Test fun newFormatsAreReadable() {
        listOf("a.mobi", "a.azw3", "a.rtf", "a.doc", "a.chm", "a.cbr", "a.cb7", "a.fb3", "a.fb2.zip").forEach {
            val f = BookFormat.of(it); assertNotNull(it, f); assertTrue(it, f in BookFormat.readable)
        }
    }
}
