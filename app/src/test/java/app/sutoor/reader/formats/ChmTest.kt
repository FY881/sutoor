package app.sutoor.reader.formats

import app.sutoor.reader.data.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/** [track-a] #50 CHM: LZX stored + verbatim blocks (hand-assembled bitstreams) and a synthetic ITSF archive. */
class ChmTest {

    /** Writes bits MSB-first into 16-bit little-endian words, like an LZX encoder. */
    private class Bits {
        private val words = ArrayList<Int>(); private var cur = 0; private var n = 0
        fun put(v: Int, count: Int) { for (i in count - 1 downTo 0) { cur = (cur shl 1) or ((v ushr i) and 1); n++; if (n == 16) { words += cur; cur = 0; n = 0 } } }
        fun code(s: String) = s.forEach { put(if (it == '1') 1 else 0, 1) }
        fun align() { if (n > 0) put(0, 16 - n) }
        val aligned get() = n == 0
        fun bytes(): ByteArray { val o = ByteArrayOutputStream(); words.forEach { o.write(it and 0xFF); o.write(it ushr 8) }; return o.toByteArray() }
    }

    private fun storedLzx(data: ByteArray): ByteArray {
        val b = Bits()
        b.put(0, 1)              // no Intel E8 translation
        b.put(3, 3)              // block type: uncompressed
        b.put(data.size ushr 8, 16); b.put(data.size and 0xFF, 8)
        if (b.aligned) b.put(0, 16) else b.align()
        val o = ByteArrayOutputStream(); o.write(b.bytes())
        repeat(3) { o.write(byteArrayOf(1, 0, 0, 0)) } // R0 R1 R2
        o.write(data); if (data.size % 2 == 1) o.write(0)
        return o.toByteArray()
    }

    @Test fun lzxStoredBlock() {
        val text = "Stored LZX block — مرحبا".toByteArray()
        assertEquals(String(text), String(Lzx(16, 2).decode(storedLzx(text), text.size)))
    }

    @Test fun lzxVerbatimBlockLiteralsAndRepeatedOffsetMatch() {
        val b = Bits()
        b.put(0, 1); b.put(1, 3); b.put(0, 16); b.put(6, 8) // verbatim block, 6 bytes
        // pre-tree: symbols 0, 15, 17, 18 with length 2 → codes 00, 01, 10, 11
        fun pretree() { for (s in 0 until 20) b.put(if (s == 0 || s == 15 || s == 17 || s == 18) 2 else 0, 4) }
        fun zeros51() { b.code("11"); b.put(31, 5) }
        // main tree 0..255: 65 zeros, 'A'=2, 'B'=2, 189 zeros
        pretree(); zeros51(); b.code("10"); b.put(10, 4); b.code("01"); b.code("01"); repeat(3) { zeros51() }; b.code("11"); b.put(16, 5)
        // main tree 256..511: 256, 257 = 0, 258 (match R0, length 4) = 2, rest zero
        pretree(); b.code("00"); b.code("00"); b.code("01"); repeat(5) { zeros51() }
        // length tree: all zero
        pretree(); repeat(5) { zeros51() }
        // data: A=00, B=01, match=10
        b.code("00"); b.code("01"); b.code("10")
        b.align()
        assertEquals("ABBBBB", String(Lzx(16, 2).decode(b.bytes(), 6)))
    }

    @Test fun lzxTablesFollowSpec() {
        assertEquals(listOf(0, 0, 0, 0, 1, 1, 2, 2, 3, 3), Lzx.EXTRA.take(10).toList())
        assertEquals(listOf(0, 1, 2, 3, 4, 6, 8, 12, 16, 24), Lzx.BASE.take(10).toList())
        assertEquals(17, Lzx.EXTRA[50])
    }

    // ------------------------------------------------------------------ synthetic CHM archive
    private fun encint(v: Int): ByteArray {
        val groups = ArrayList<Int>(); var x = v
        do { groups += x and 0x7F; x = x ushr 7 } while (x > 0)
        return groups.reversed().mapIndexed { i, g -> (if (i < groups.size - 1) g or 0x80 else g).toByte() }.toByteArray()
    }
    private fun le32(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())
    private fun le64(v: Long) = le32(v.toInt()) + le32((v shr 32).toInt())

    private fun chm(files0: List<Pair<String, ByteArray>>, files1: List<Pair<String, ByteArray>>): ByteArray {
        val sec1 = files1.fold(ByteArray(0)) { a, (_, b) -> a + b }
        val content = storedLzx(sec1)
        val control = le32(6) + "LZXC".toByteArray() + le32(2) + le32(2) + le32(2) + le32(0) + le32(0)
        val reset = le32(2) + le32(1) + le32(8) + le32(0x28) + le64(sec1.size.toLong()) + le64(content.size.toLong()) + le64(0x8000) + le64(0)
        val all0 = files0 + listOf(
            "::DataSpace/Storage/MSCompressed/Content" to content,
            "::DataSpace/Storage/MSCompressed/ControlData" to control,
            "::DataSpace/Storage/MSCompressed/Transform/{7FC28940-9D31-11D0-9B27-00A0C91E9C7C}/InstanceData/ResetTable" to reset,
        )
        val entries = ByteArrayOutputStream(); val data0 = ByteArrayOutputStream()
        all0.forEach { (n, b) -> val nb = n.toByteArray(); entries.write(encint(nb.size)); entries.write(nb); entries.write(encint(0)); entries.write(encint(data0.size())); entries.write(encint(b.size)); data0.write(b) }
        var off1 = 0
        files1.forEach { (n, b) -> val nb = n.toByteArray(); entries.write(encint(nb.size)); entries.write(nb); entries.write(encint(1)); entries.write(encint(off1)); entries.write(encint(b.size)); off1 += b.size }
        val chunkSize = 0x1000
        val chunk = ByteArray(chunkSize)
        "PMGL".toByteArray().copyInto(chunk); le32(chunkSize - 0x14 - entries.size()).copyInto(chunk, 4); le32(-1).copyInto(chunk, 12); le32(-1).copyInto(chunk, 16)
        entries.toByteArray().copyInto(chunk, 0x14)
        val itsp = ByteArray(0x54)
        "ITSP".toByteArray().copyInto(itsp); le32(1).copyInto(itsp, 4); le32(0x54).copyInto(itsp, 8); le32(chunkSize).copyInto(itsp, 0x10)
        le32(1).copyInto(itsp, 0x18); le32(-1).copyInto(itsp, 0x1C); le32(0).copyInto(itsp, 0x20); le32(0).copyInto(itsp, 0x24); le32(1).copyInto(itsp, 0x2C)
        val dirOff = 0x60L; val dirLen = (0x54 + chunkSize).toLong()
        val head = ByteArray(0x60)
        "ITSF".toByteArray().copyInto(head); le32(3).copyInto(head, 4); le32(0x60).copyInto(head, 8); le32(0x0401).copyInto(head, 0x14)
        le64(dirOff).copyInto(head, 0x48); le64(dirLen).copyInto(head, 0x50); le64(dirOff + dirLen).copyInto(head, 0x58)
        return head + itsp + chunk + data0.toByteArray()
    }

    @Test fun chmArchiveTocOrderTitleImagesAndCompressedPages() {
        val sys = ByteArrayOutputStream().apply { write(le32(3)); write(byteArrayOf(3, 0)); val t = "كتاب CHM".toByteArray(charset("windows-1256")) + 0; write(byteArrayOf(t.size.toByte(), 0)); write(t) }.toByteArray()
        val hhc = """<html><body><ul><li><object type="text/sitemap"><param name="Name" value="One"><param name="Local" value="html/one.htm"></object>
            <li><object type="text/sitemap"><param name="Name" value="Two"><param name="Local" value="html/two.htm#x"></object></ul></body></html>""".toByteArray()
        val para = "<p>" + "نص عربي في ملف مساعدة مضغوط. ".repeat(10) + "</p>"
        val one = "<html><head><meta charset=\"utf-8\"></head><body><h1>الأول</h1>$para<img src=\"../img/p.png\"></body></html>".toByteArray()
        val two = "<html><head><meta charset=\"utf-8\"></head><body><h1>الثاني</h1>$para</body></html>".toByteArray()
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(40)
        val bytes = chm(listOf("/#SYSTEM" to sys, "/toc.hhc" to hhc, "/img/p.png" to png), listOf("/html/two.htm" to two, "/html/one.htm" to one))
        assertEquals(BookFormat.CHM, FormatRouter.sniff(bytes))
        val a = Chm.Archive(bytes)
        assertEquals(listOf("/html/one.htm", "/html/two.htm"), Chm.order(a) { String(it) })
        assertEquals(String(one), String(a.read("/html/one.htm")!!))
        val book = FormatRouter.convert(BookFormat.CHM, bytes, "help.chm")
        assertEquals("كتاب CHM", book.title)
        assertEquals(listOf("الأول", "الثاني"), book.chapters.map { it.title })
        assertEquals(1, book.resources.size)
        assertTrue(book.chapters[0].bodyHtml.contains("img/"))
        assertEquals("ar", book.language)
    }

    @Test fun resolveAndEncint() {
        assertEquals("/img/p.png", Chm.resolve("/html", "../img/p.png"))
        assertEquals("/a/b.htm", Chm.resolve("/a", "b.htm"))
        assertEquals(300L to 2, Chm.encint(encint(300), 0))
    }
}
