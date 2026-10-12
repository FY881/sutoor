package app.sutoor.reader.formats

import app.sutoor.reader.convert.BookContent
import app.sutoor.reader.convert.Text
import org.jsoup.Jsoup
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * [track-a] CHM (#50): own ITSF/ITSP/PMGL reader + LZX decompressor (written from the published format description;
 * replaces LGPL chmlib). Pages are taken in table-of-contents order (.hhc sitemap), cleaned to XHTML with images.
 */
object Chm {
    class ChmException(msg: String) : Exception(msg)

    data class Entry(val name: String, val section: Int, val offset: Long, val length: Long)

    class Archive(private val b: ByteArray) {
        val entries: Map<String, Entry>
        private val contentOffset: Long
        val langId: Int
        private var section1: ByteArray? = null

        init {
            if (b.size < 0x60 || String(b, 0, 4, Charsets.ISO_8859_1) != "ITSF") throw ChmException("not ITSF")
            val version = le32(b, 4)
            langId = le32(b, 0x14)
            val dirOff = le64(b, 0x48); val dirLen = le64(b, 0x50)
            contentOffset = if (version >= 3 && le32(b, 8) >= 0x60) le64(b, 0x58) else dirOff + dirLen
            val d = dirOff.toInt()
            if (d < 0 || d + 0x54 > b.size || String(b, d, 4, Charsets.ISO_8859_1) != "ITSP") throw ChmException("no ITSP")
            val hdrLen = le32(b, d + 8); val chunkSize = le32(b, d + 0x10); val nChunks = le32(b, d + 0x2C)
            if (chunkSize < 0x20 || chunkSize > 0x10000) throw ChmException("bad chunk size")
            val map = LinkedHashMap<String, Entry>()
            for (c in 0 until nChunks) {
                val base = d + hdrLen + c * chunkSize
                if (base + chunkSize > b.size) break
                if (String(b, base, 4, Charsets.ISO_8859_1) != "PMGL") continue
                val end = base + chunkSize - le32(b, base + 4)
                var p = base + 0x14
                while (p < end) {
                    val (nl, p1) = encint(b, p); if (nl <= 0 || p1 + nl > end) break
                    val name = String(b, p1, nl.toInt(), Charsets.UTF_8)
                    val (sec, p2) = encint(b, p1 + nl.toInt()); val (off, p3) = encint(b, p2); val (len, p4) = encint(b, p3)
                    map[name] = Entry(name, sec.toInt(), off, len); p = p4
                }
            }
            entries = map
        }

        fun find(name: String): Entry? = entries[name] ?: entries.entries.firstOrNull { it.key.equals(name, true) }?.value

        fun read(name: String): ByteArray? = find(name)?.let { read(it) }

        fun read(e: Entry): ByteArray? {
            if (e.length == 0L) return ByteArray(0)
            return when (e.section) {
                0 -> { val s = (contentOffset + e.offset).toInt(); if (s < 0 || s + e.length > b.size) null else b.copyOfRange(s, s + e.length.toInt()) }
                1 -> { val all = section1 ?: decompress().also { section1 = it }; if (e.offset + e.length > all.size) null else all.copyOfRange(e.offset.toInt(), (e.offset + e.length).toInt()) }
                else -> null
            }
        }

        private fun decompress(): ByteArray {
            val content = read("::DataSpace/Storage/MSCompressed/Content") ?: throw ChmException("no content")
            val ctl = read("::DataSpace/Storage/MSCompressed/ControlData") ?: throw ChmException("no control data")
            val reset = read("::DataSpace/Storage/MSCompressed/Transform/{7FC28940-9D31-11D0-9B27-00A0C91E9C7C}/InstanceData/ResetTable")
            if (ctl.size < 24 || String(ctl, 4, 4, Charsets.ISO_8859_1) != "LZXC") throw ChmException("not LZX")
            val ver = le32(ctl, 8)
            var resetInterval = le32(ctl, 12).toLong(); var window = le32(ctl, 16).toLong()
            if (ver == 2) { resetInterval *= 0x8000; window *= 0x8000 }
            val bits = (15..21).firstOrNull { (1L shl it) == window } ?: throw ChmException("window $window")
            val outLen = if (reset != null && reset.size >= 40) le64(reset, 16) else throw ChmException("no reset table")
            if (outLen <= 0 || outLen > 512L * 1024 * 1024) throw ChmException("size")
            val frames = if (resetInterval >= 0x8000) (resetInterval / 0x8000).toInt() else Int.MAX_VALUE
            return Lzx(bits, frames).decode(content, outLen.toInt())
        }

        /** Title from the #SYSTEM file (code 3), when present. */
        fun title(): String? {
            val s = read("/#SYSTEM") ?: return null
            var p = 4
            while (p + 4 <= s.size) {
                val code = le16(s, p); val len = le16(s, p + 2); p += 4
                if (p + len > s.size) break
                if (code == 3) return String(s, p, len, charset()).trimEnd('\u0000').trim().takeIf { it.isNotEmpty() }
                p += len
            }
            return null
        }

        /** Code page from the CHM language id (Arabic, Persian, Urdu → 1256, Cyrillic → 1251, …). */
        fun charset(): Charset = runCatching {
            Charset.forName(when (langId and 0x3FF) { 0x01, 0x29, 0x20 -> "windows-1256"; 0x19, 0x22, 0x23, 0x02 -> "windows-1251"; 0x0D -> "windows-1255"; 0x08 -> "windows-1253"; 0x1F -> "windows-1254"; 0x1E -> "windows-874"; else -> "windows-1252" })
        }.getOrDefault(Charsets.ISO_8859_1)
    }

    // -------------------------------------------------------------------------------------------- book
    fun convert(bytes: ByteArray, title: String): BookContent {
        val a = Archive(bytes)
        val cs = a.charset()
        fun decode(raw: ByteArray): String {
            val head = String(raw, 0, minOf(raw.size, 2048), Charsets.ISO_8859_1)
            val declared = Regex("charset\\s*=\\s*[\"']?([A-Za-z0-9_\\-]+)", RegexOption.IGNORE_CASE).find(head)?.groupValues?.get(1)
            declared?.let { n -> runCatching { return String(raw, Charset.forName(n)) } }
            return runCatching { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(raw)).toString() }.getOrElse { String(raw, cs) }
        }
        val pages = order(a, ::decode)
        if (pages.isEmpty()) throw FormatRouter.Unsupported("corrupt")
        val imgs = HtmlBook.Images()
        val bodies = pages.mapNotNull { path ->
            val raw = a.read(path) ?: return@mapNotNull null
            val dir = path.substringBeforeLast('/', "")
            HtmlBook.clean(decode(raw)) { img ->
                val src = img.attr("src").substringBefore('#').substringBefore('?')
                if (src.isBlank() || src.contains("://")) null else {
                    val target = resolve(dir, src.replace("%20", " "))
                    imgs.add(target, a.read(target))
                }
            }
        }
        val name = a.title() ?: title
        val chapters = HtmlBook.chapters(bodies, name)
        val sample = chapters.take(3).joinToString(" ") { HtmlBook.plain(it.bodyHtml).take(4000) }
        return BookContent(name, null, Text.guessLanguage(sample), chapters, imgs.resources)
    }

    /** Pages in reading order: the .hhc table of contents, then any remaining HTML files by name. */
    fun order(a: Archive, decode: (ByteArray) -> String): List<String> {
        val html = a.entries.keys.filter { it.startsWith("/") && !it.startsWith("/#") && !it.startsWith("/$") && (it.endsWith(".htm", true) || it.endsWith(".html", true)) }
        val hhc = a.entries.keys.firstOrNull { it.endsWith(".hhc", true) }?.let { a.read(it) }
        val fromToc = hhc?.let { tocOrder(decode(it)) }.orEmpty().map { resolve("", it) }.filter { a.find(it) != null }
        val rest = html.filter { h -> fromToc.none { it.equals(h, true) } }.sortedWith(Archives.naturalOrder)
        return (fromToc + rest).distinctBy { it.lowercase() }
    }

    /** "Local" values of sitemap objects in an .hhc file, in order, without anchors. */
    fun tocOrder(hhc: String): List<String> = Jsoup.parse(hhc).select("param")
        .filter { it.attr("name").equals("local", true) && it.parents().any { p -> p.tagName() == "object" } }
        .map { it.attr("value").substringBefore('#').trim() }.filter { it.isNotEmpty() && !it.contains("://") }.distinct()

    fun resolve(dir: String, href: String): String {
        val parts = if (href.startsWith("/")) mutableListOf() else dir.trim('/').split('/').filter { it.isNotEmpty() }.toMutableList()
        href.trimStart('/').split('/').forEach { s -> when (s) { "", "." -> Unit; ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1); else -> parts += s } }
        return "/" + parts.joinToString("/")
    }

    // -------------------------------------------------------------------------------------------- helpers
    fun encint(b: ByteArray, start: Int): Pair<Long, Int> {
        var v = 0L; var p = start
        while (p < b.size) { val x = b[p++].toInt() and 0xFF; v = (v shl 7) or (x and 0x7F).toLong(); if (x and 0x80 == 0) return v to p; if (p - start > 9) break }
        return -1L to p
    }
    fun le16(b: ByteArray, o: Int) = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
    fun le32(b: ByteArray, o: Int) = le16(b, o) or (le16(b, o + 2) shl 16)
    fun le64(b: ByteArray, o: Int) = (le32(b, o).toLong() and 0xFFFFFFFFL) or (le32(b, o + 4).toLong() shl 32)
}

/**
 * LZX decompressor (Microsoft LZX as used in CHM): verbatim, aligned-offset and uncompressed blocks, repeated
 * offsets R0-R2, delta-coded tree lengths through the pre-tree, 32 KiB frames with 16-bit re-alignment, state reset
 * every [framesPerReset] frames and Intel E8 call translation.
 */
class Lzx(private val windowBits: Int, private val framesPerReset: Int) {
    class LzxException(msg: String) : Exception(msg)

    private val windowSize = 1 shl windowBits
    private val window = ByteArray(windowSize)
    private val posnSlots = when (windowBits) { 15 -> 30; 16 -> 32; 17 -> 34; 18 -> 36; 19 -> 38; 20 -> 42; else -> 50 }
    private val mainSize = 256 + posnSlots * 8
    private val mainLens = IntArray(mainSize); private val lenLens = IntArray(249)
    private var r0 = 1L; private var r1 = 1L; private var r2 = 1L
    private var headerRead = false; private var intelSize = 0
    private var blockType = 0; private var blockRemaining = 0; private var blockLength = 0
    private var mainTree: Huff? = null; private var lenTree: Huff? = null; private var alignedTree: Huff? = null

    // bit reader: 16-bit little-endian words, bits taken MSB first
    private lateinit var src: ByteArray
    private var bitPos = 0L
    private fun bit(): Int {
        val w = (bitPos ushr 4).toInt() * 2
        val word = if (w + 1 < src.size) (src[w].toInt() and 0xFF) or ((src[w + 1].toInt() and 0xFF) shl 8) else 0
        val r = (word ushr (15 - (bitPos and 15).toInt())) and 1
        bitPos++; return r
    }
    private fun bits(n: Int): Int { var v = 0; repeat(n) { v = (v shl 1) or bit() }; return v }
    private fun alignWord() { if (bitPos and 15 != 0L) bitPos = (bitPos or 15) + 1 }

    /** Canonical Huffman decoder (codes read MSB first). */
    private inner class Huff(lens: IntArray, n: Int) {
        private val count = IntArray(17); private val symbols = IntArray(n)
        init {
            for (i in 0 until n) count[lens[i]]++
            count[0] = 0
            var k = 0; val off = IntArray(17)
            for (l in 1..16) { off[l] = k; k += count[l] }
            for (i in 0 until n) if (lens[i] > 0) symbols[off[lens[i]]++] = i
        }
        fun decode(): Int {
            var code = 0; var first = 0; var index = 0
            for (l in 1..16) {
                code = code or bit()
                val c = count[l]
                if (code - first < c) return symbols[index + code - first]
                index += c; first += c; first = first shl 1; code = code shl 1
            }
            throw LzxException("bad huffman code")
        }
    }

    private fun readLengths(lens: IntArray, first: Int, last: Int) {
        val pl = IntArray(20) { bits(4) }
        val pre = Huff(pl, 20)
        var x = first
        while (x < last) {
            var z = pre.decode()
            when (z) {
                17 -> { var y = bits(4) + 4; while (y-- > 0 && x < last) lens[x++] = 0 }
                18 -> { var y = bits(5) + 20; while (y-- > 0 && x < last) lens[x++] = 0 }
                19 -> { var y = bits(1) + 4; z = pre.decode(); z = lens[x] - z; if (z < 0) z += 17; while (y-- > 0 && x < last) lens[x++] = z }
                else -> { z = lens[x] - z; if (z < 0) z += 17; lens[x++] = z }
            }
        }
    }

    private fun resetState() {
        r0 = 1; r1 = 1; r2 = 1; headerRead = false; blockRemaining = 0; blockType = 0
        mainLens.fill(0); lenLens.fill(0)
    }

    private fun readBlockHeader() {
        blockType = bits(3)
        blockLength = (bits(16) shl 8) or bits(8)
        blockRemaining = blockLength
        when (blockType) {
            2 -> { val al = IntArray(8) { bits(3) }; alignedTree = Huff(al, 8); readTrees() }
            1 -> readTrees()
            3 -> {
                if (bitPos and 15 == 0L) bitPos += 16 else alignWord()
                var p = (bitPos / 8).toInt()
                fun le(o: Int) = Chm.le32(src, o).toLong() and 0xFFFFFFFFL
                if (p + 12 > src.size) throw LzxException("eof")
                r0 = le(p); r1 = le(p + 4); r2 = le(p + 8); p += 12
                bitPos = p * 8L
            }
            else -> throw LzxException("block type $blockType")
        }
    }

    private fun readTrees() {
        readLengths(mainLens, 0, 256); readLengths(mainLens, 256, mainSize)
        mainTree = Huff(mainLens, mainSize)
        readLengths(lenLens, 0, 249)
        lenTree = Huff(lenLens, 249)
    }

    fun decode(input: ByteArray, outLen: Int): ByteArray {
        src = input; bitPos = 0
        val out = ByteArrayOutputStream(outLen)
        val mask = (windowSize - 1).toLong()
        var produced = 0L   // bytes decoded into the window (a match may run past the frame end)
        var emitted = 0L    // bytes written out
        var frame = 0; var intelPos = 0
        resetState()
        while (emitted < outLen) {
            if (frame > 0 && framesPerReset != Int.MAX_VALUE && frame % framesPerReset == 0) {
                if (blockRemaining != 0) throw LzxException("block crosses reset")
                resetState()
            }
            if (!headerRead) { intelSize = if (bits(1) == 1) (bits(16) shl 16) or bits(16) else 0; headerRead = true }
            val frameEnd = minOf(emitted + 0x8000, outLen.toLong())
            while (produced < frameEnd) {
                if (blockRemaining == 0) readBlockHeader()
                if (blockType == 3) {
                    val n = minOf(blockRemaining.toLong(), frameEnd - produced).toInt()
                    var p = (bitPos / 8).toInt()
                    if (p + n > src.size) throw LzxException("eof")
                    for (i in 0 until n) window[((produced + i) and mask).toInt()] = src[p + i]
                    p += n; produced += n; blockRemaining -= n
                    if (blockRemaining == 0 && blockLength and 1 == 1) p++ // pad byte after an odd-sized stored block
                    bitPos = p * 8L
                    continue
                }
                while (produced < frameEnd && blockRemaining > 0) {
                    val main = mainTree!!.decode()
                    if (main < 256) { window[(produced and mask).toInt()] = main.toByte(); produced++; blockRemaining--; continue }
                    val m = main - 256
                    var len = m and 7
                    if (len == 7) len += lenTree!!.decode()
                    len += 2
                    val slot = m ushr 3
                    var offset: Long
                    if (slot > 2) {
                        val extra = EXTRA[slot]
                        offset = (BASE[slot] - 2).toLong()
                        if (blockType == 2) {
                            when {
                                extra > 3 -> { offset += bits(extra - 3).toLong() shl 3; offset += alignedTree!!.decode() }
                                extra == 3 -> offset += alignedTree!!.decode()
                                extra > 0 -> offset += bits(extra)
                                else -> offset = 1
                            }
                        } else if (slot != 3) offset += bits(extra) else offset = 1
                        r2 = r1; r1 = r0; r0 = offset
                    } else if (slot == 0) offset = r0
                    else if (slot == 1) { offset = r1; r1 = r0; r0 = offset }
                    else { offset = r2; r2 = r0; r0 = offset }
                    if (offset <= 0 || offset > windowSize) throw LzxException("bad offset")
                    for (i in 0 until len) { val dst = produced + i; window[(dst and mask).toInt()] = window[((dst - offset) and mask).toInt()] }
                    produced += len; blockRemaining -= len
                }
                if (blockRemaining < 0) throw LzxException("overrun")
            }
            val size = (frameEnd - emitted).toInt()
            val f = ByteArray(size) { window[((emitted + it) and mask).toInt()] }
            if (intelSize != 0 && size > 10 && frame < 32768) {
                var i = 0
                while (i < size - 10) {
                    if (f[i] == 0xE8.toByte()) {
                        val abs = Chm.le32(f, i + 1); val cur = intelPos + i
                        if (abs >= -cur && abs < intelSize) {
                            val rel = if (abs >= 0) abs - cur else abs + intelSize
                            f[i + 1] = rel.toByte(); f[i + 2] = (rel shr 8).toByte(); f[i + 3] = (rel shr 16).toByte(); f[i + 4] = (rel shr 24).toByte()
                        }
                        i += 5
                    } else i++
                }
            }
            intelPos += size
            out.write(f)
            emitted = frameEnd
            if (!(blockType == 3 && blockRemaining > 0)) alignWord()
            frame++
        }
        return out.toByteArray()
    }

    companion object {
        val EXTRA = IntArray(51); val BASE = IntArray(51)
        init {
            var j = 0
            var i = 0
            while (i < 51) { EXTRA[i] = j; if (i + 1 < 51) EXTRA[i + 1] = j; if (i != 0 && j < 17) j++; i += 2 }
            var b = 0
            for (k in 0 until 51) { BASE[k] = b; b += 1 shl EXTRA[k] }
        }
    }
}
