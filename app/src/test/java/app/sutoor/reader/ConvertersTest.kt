package app.sutoor.reader

import app.sutoor.reader.convert.Converters
import app.sutoor.reader.convert.EpubWriter
import app.sutoor.reader.convert.SourceFormat
import app.sutoor.reader.convert.Text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

class ConvertersTest {

    private fun zip(vararg files: Pair<String, String>): ByteArray {
        val bo = ByteArrayOutputStream()
        ZipOutputStream(bo).use { z -> files.forEach { (n, c) -> z.putNextEntry(ZipEntry(n)); z.write(c.toByteArray()); z.closeEntry() } }
        return bo.toByteArray()
    }

    /** Every generated chapter must be well-formed XML, and the zip must start with an uncompressed mimetype. */
    private fun assertValidEpub(book: app.sutoor.reader.convert.BookContent) {
        val bo = ByteArrayOutputStream(); EpubWriter.write(book, bo)
        val bytes = bo.toByteArray()
        assertEquals("mimetype", String(bytes, 30, 8))
        val f = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            var n = 0
            while (true) {
                val e = z.nextEntry ?: break
                val data = z.readBytes()
                if (e.name.endsWith(".xhtml") || e.name.endsWith(".opf") || e.name.endsWith(".xml")) {
                    f.newDocumentBuilder().parse(ByteArrayInputStream(data)); n++
                }
            }
            assertTrue(n >= 4)
        }
    }

    @Test fun arabicTxtWindows1256() {
        val text = "الفصل الأول\n\nكان يا ما كان في قديم الزمان.\n\nالفصل الثاني\n\nوهذه قصة أخرى & <رموز>."
        val bytes = text.toByteArray(charset("windows-1256"))
        assertEquals(text, Text.decode(bytes))
        val b = Converters.convert(SourceFormat.TXT, bytes, "قصة.txt")
        assertEquals("ar", b.language)
        assertEquals(2, b.chapters.size)
        assertEquals("الفصل الأول", b.chapters[0].title)
        assertValidEpub(b)
    }

    @Test fun utf8TxtLinesAsParagraphs() {
        val b = Converters.convert(SourceFormat.TXT, "Line one\nLine two\nChapter 2\nMore".toByteArray(), "x.txt")
        assertEquals("en", b.language)
        assertEquals(2, b.chapters.size)
        assertValidEpub(b)
    }

    @Test fun markdown() {
        val md = "# عنوان\n\nفقرة **عريضة** و *مائلة* و `كود`.\n\n- بند\n- بند 2\n\n## قسم ثاني\n\n```\ncode <x>\n```\n"
        val b = Converters.convert(SourceFormat.MARKDOWN, md.toByteArray(), "n.md")
        assertEquals(2, b.chapters.size)
        assertTrue(b.chapters[0].bodyHtml.contains("<strong>عريضة</strong>"))
        assertValidEpub(b)
    }

    @Test fun fb2() {
        val fb2 = """<?xml version="1.0" encoding="UTF-8"?>
<FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
<description><title-info><author><first-name>نجيب</first-name><last-name>محفوظ</last-name></author><book-title>رواية</book-title><lang>ar</lang></title-info></description>
<body><section><title><p>الفصل ١</p></title><p>نص <emphasis>مائل</emphasis> <a l:href="#n1" type="note">1</a></p><empty-line/><poem><stanza><v>بيت</v></stanza></poem></section>
<section><title><p>الفصل ٢</p></title><p>نص آخر</p><image l:href="#img1"/></section></body>
<body name="notes"><section id="n1"><title><p>1</p></title><p>حاشية</p></section></body>
<binary id="img1" content-type="image/png">iVBORw0KGgo=</binary>
</FictionBook>"""
        val b = Converters.convert(SourceFormat.FB2, fb2.toByteArray(), "r.fb2")
        assertEquals("رواية", b.title); assertEquals("نجيب محفوظ", b.author); assertEquals("ar", b.language)
        assertEquals(3, b.chapters.size); assertEquals(1, b.resources.size)
        assertValidEpub(b)
        val zipped = zip("r.fb2" to fb2)
        assertEquals("رواية", Converters.convert(SourceFormat.FB2ZIP, zipped, "r.fb2.zip").title)
    }

    @Test fun docx() {
        val doc = """<?xml version="1.0" encoding="UTF-8"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>
<w:p><w:pPr><w:pStyle w:val="Heading1"/><w:bidi/></w:pPr><w:r><w:t>مقدمة</w:t></w:r></w:p>
<w:p><w:pPr><w:bidi/></w:pPr><w:r><w:rPr><w:b/></w:rPr><w:t>نص عريض</w:t></w:r><w:r><w:t xml:space="preserve"> وعادي &amp; رمز</w:t></w:r></w:p>
<w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>الفصل الثاني</w:t></w:r></w:p>
<w:tbl><w:tr><w:tc><w:p><w:r><w:t>خلية</w:t></w:r></w:p></w:tc></w:tr></w:tbl>
</w:body></w:document>"""
        val styles = """<?xml version="1.0"?><w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/></w:style></w:styles>"""
        val core = """<?xml version="1.0"?><cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>مستند</dc:title><dc:creator>عمر</dc:creator></cp:coreProperties>"""
        val b = Converters.convert(SourceFormat.DOCX, zip("word/document.xml" to doc, "word/styles.xml" to styles, "docProps/core.xml" to core), "d.docx")
        assertEquals("مستند", b.title); assertEquals("عمر", b.author)
        assertEquals(2, b.chapters.size)
        assertTrue(b.chapters[0].bodyHtml.contains("<strong>نص عريض</strong>"))
        assertTrue(b.chapters[1].bodyHtml.contains("<table>"))
        assertValidEpub(b)
    }

    @Test fun odt() {
        val content = """<?xml version="1.0"?><office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"><office:body><office:text>
<text:h text:outline-level="1">أول</text:h><text:p>فقرة <text:span>ممتدة</text:span><text:s text:c="2"/>هنا</text:p>
<text:h text:outline-level="1">ثاني</text:h><text:list><text:list-item><text:p>بند</text:p></text:list-item></text:list>
</office:text></office:body></office:document-content>"""
        val b = Converters.convert(SourceFormat.ODT, zip("content.xml" to content), "o.odt")
        assertEquals(2, b.chapters.size)
        assertValidEpub(b)
    }

    @Test fun formatDetection() {
        assertEquals(SourceFormat.FB2ZIP, SourceFormat.of("Book.FB2.ZIP"))
        assertEquals(SourceFormat.MARKDOWN, SourceFormat.of("readme.md"))
    }
}
