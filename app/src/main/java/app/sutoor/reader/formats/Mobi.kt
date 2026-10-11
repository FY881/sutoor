package app.sutoor.reader.formats

import app.sutoor.reader.convert.BookContent
import app.sutoor.reader.convert.Text
import java.io.ByteArrayOutputStream

/**
 * Own MOBI / AZW3 (KF8) reader (#47) — replaces libmobi (LGPL). PalmDB container, PalmDOC LZ77 and HUFF/CDIC
 * decompression, trailing-entry stripping, EXTH metadata (author, title, language, cover), MOBI6 markup
 * (filepos links, recindex images, mbp:pagebreak) and KF8 flows (skeleton files, kindle:embed images).
 * DRM-protected files are refused (encryption != 0) — we never break DRM.
 */
object Mobi {

    class MobiException(msg: String) : Exception(msg)

    // ------------------------------------------------------------------------------------------ PalmDB
    class PalmDb(val data: ByteArray) {
        val name: String = String(data, 0, 32, Charsets.ISO_8859_1).substringBefore('\u0000')
        val type: String = String(data, 60, 4, Charsets.ISO_8859_1)
        val creator: String = String(data, 64, 4, Charsets.ISO_8859_1)
        val offsets: IntArray

        init {
            if (data.size < 86) throw MobiException("too small")
            val n = u16(data, 76)
            offsets = IntArray(n) { u32(data, 78 + it * 8).toInt() }
        }

        val count get() = offsets.size
        fun record(i: Int): ByteArray {
            if (i < 0 || i >= offsets.size) return ByteArray(0)
            val start = offsets[i]; val end = if (i + 1 < offsets.size) offsets[i + 1] else data.size
            if (start < 0 || end > data.size || end < start) return ByteArray(0)
            return data.copyOfRange(start, end)
        }
    }

    fun isMobi(b: ByteArray): Boolean = b.size > 68 && String(b, 60, 8, Charsets.ISO_8859_1).let { it == "BOOKMOBI" || it == "TEXtREAd" }

    // ------------------------------------------------------------------------------------------ header
    data class Header(
        val compression: Int, val textLength: Int, val textRecords: Int, val encryption: Int,
        val mobiType: Int, val encoding: Int, val version: Int, val fullName: String?,
        val firstImage: Int, val huffOffset: Int, val huffCount: Int, val extraFlags: Int,
        val fdst: Int, val exth: Map<Int, List<ByteArray>>,
    ) {
        val utf8 get() = encoding == 65001
        fun exthString(type: Int, utf8: Boolean = this.utf8): String? = exth[type]?.firstOrNull()?.let { String(it, if (utf8) Charsets.UTF_8 else charset("windows-1252")).trim() }?.takeIf { it.isNotEmpty() }
        fun exthInt(type: Int): Int? = exth[type]?.firstOrNull()?.takeIf { it.size >= 4 }?.let { u32(it, 0).toInt() }
    }

    fun header(r0: ByteArray): Header {
        val compression = u16(r0, 0)
        val textLength = u32(r0, 4).toInt()
        val textRecords = u16(r0, 8)
        val encryption = u16(r0, 12)
        val isMobi = r0.size >= 24 && String(r0, 16, 4, Charsets.ISO_8859_1) == "MOBI"
        if (!isMobi) return Header(compression, textLength, textRecords, encryption, 0, 1252, 0, null, -1, 0, 0, 0, -1, emptyMap())
        val hl = u32(r0, 20).toInt()
        val mobiType = u32(r0, 24).toInt()
        val encoding = u32(r0, 28).toInt()
        val version = if (r0.size >= 40) u32(r0, 36).toInt() else 0
        val nameOff = if (r0.size >= 92) u32(r0, 84).toInt() else 0
        val nameLen = if (r0.size >= 92) u32(r0, 88).toInt() else 0
        val firstImage = if (r0.size >= 112) u32(r0, 108).toInt() else -1
        val huffOff = if (r0.size >= 120) u32(r0, 112).toInt() else 0
        val huffCnt = if (r0.size >= 120) u32(r0, 116).toInt() else 0
        val exthFlags = if (r0.size >= 132) u32(r0, 128).toInt() else 0
        val extra = if (hl >= 0xE4 && r0.size >= 244) u16(r0, 242) else 0
        val fdst = if (version >= 8 && r0.size >= 196) u32(r0, 192).toInt() else -1
        val exth = HashMap<Int, MutableList<ByteArray>>()
        if (exthFlags and 0x40 != 0) {
            var p = 16 + hl
            if (p + 12 <= r0.size && String(r0, p, 4, Charsets.ISO_8859_1) == "EXTH") {
                val count = u32(r0, p + 8).toInt(); p += 12
                repeat(count) {
                    if (p + 8 > r0.size) return@repeat
                    val t = u32(r0, p).toInt(); val l = u32(r0, p + 4).toInt()
                    if (l < 8 || p + l > r0.size) return@repeat
                    exth.getOrPut(t) { mutableListOf() } += r0.copyOfRange(p + 8, p + l)
                    p += l
                }
            }
        }
        val name = if (nameOff > 0 && nameLen > 0 && nameOff + nameLen <= r0.size)
            String(r0, nameOff, nameLen, if (encoding == 65001) Charsets.UTF_8 else charset("windows-1252")).trim() else null
        return Header(compression, textLength, textRecords, encryption, mobiType, encoding, version, name, firstImage, huffOff, huffCnt, extra, fdst, exth)
    }

    // ------------------------------------------------------------------------------------------ decompression
    /** PalmDOC LZ77 (compression type 2). */
    fun palmDoc(src: ByteArray, len: Int = src.size): ByteArray {
        val out = ByteArrayOutputStream(len * 2)
        val buf = ByteArray(maxOf(4096, len * 9))
        var o = 0
        var i = 0
        fun put(v: Int) { if (o < buf.size) buf[o++] = v.toByte() }
        while (i < len) {
            val c = src[i++].toInt() and 0xFF
            when {
                c == 0 || c in 0x09..0x7F -> put(c)
                c in 0x01..0x08 -> { var n = c; while (n-- > 0 && i < len) put(src[i++].toInt() and 0xFF) }
                c in 0x80..0xBF -> {
                    if (i >= len) break
                    val n = src[i++].toInt() and 0xFF
                    val pair = (c shl 8) or n
                    val dist = (pair shr 3) and 0x7FF
                    val l = (pair and 7) + 3
                    if (dist == 0 || dist > o) continue
                    repeat(l) { put(buf[o - dist].toInt() and 0xFF) }
                }
                else -> { put(' '.code); put(c xor 0x80) }
            }
        }
        out.write(buf, 0, o)
        return out.toByteArray()
    }

    /** Size of trailing entries (multibyte + indexing data) appended to each text record. */
    fun trailingSize(data: ByteArray, flags: Int): Int {
        var num = 0
        var f = flags shr 1
        while (f != 0) {
            if (f and 1 != 0) num += trailingEntry(data, data.size - num)
            f = f shr 1
        }
        if (flags and 1 != 0 && data.size - num - 1 >= 0) num += (data[data.size - num - 1].toInt() and 0x3) + 1
        return num.coerceIn(0, data.size)
    }

    private fun trailingEntry(data: ByteArray, size0: Int): Int {
        var size = size0; var bitpos = 0; var result = 0
        while (size > 0) {
            val v = data[size - 1].toInt() and 0xFF
            result = result or ((v and 0x7F) shl bitpos)
            bitpos += 7; size--
            if (v and 0x80 != 0 || bitpos >= 28) break
        }
        return result
    }

    /** HUFF/CDIC decompressor (compression 17480), after the public MobiPocket format description. */
    class Huff(huff: ByteArray, cdics: List<ByteArray>) {
        private val dict1 = Array(256) { LongArray(3) }
        private val minCode = LongArray(33)
        private val maxCode = LongArray(33)
        private val dictionary = ArrayList<Pair<ByteArray, Boolean>?>()

        init {
            if (huff.size < 16 || String(huff, 0, 4, Charsets.ISO_8859_1) != "HUFF") throw MobiException("bad HUFF")
            val off1 = u32(huff, 8).toInt(); val off2 = u32(huff, 12).toInt()
            for (k in 0 until 256) {
                val v = u32(huff, off1 + k * 4)
                val codelen = v and 0x1F; val term = v and 0x80; var max = v ushr 8
                max = ((max + 1) shl (32 - codelen.toInt())) - 1
                dict1[k][0] = codelen; dict1[k][1] = term; dict1[k][2] = max
            }
            for (codelen in 1..32) {
                val mn = u32(huff, off2 + (codelen - 1) * 8); val mx = u32(huff, off2 + (codelen - 1) * 8 + 4)
                minCode[codelen] = (mn shl (32 - codelen)) and 0xFFFFFFFFL
                maxCode[codelen] = (((mx + 1) shl (32 - codelen)) - 1) and 0xFFFFFFFFL
            }
            for (cdic in cdics) {
                if (cdic.size < 16 || String(cdic, 0, 4, Charsets.ISO_8859_1) != "CDIC") continue
                val phrases = u32(cdic, 8).toInt(); val bits = u32(cdic, 12).toInt()
                val n = minOf(1 shl bits, phrases - dictionary.size)
                for (j in 0 until n) {
                    val off = u16(cdic, 16 + j * 2)
                    val blen = u16(cdic, 16 + off)
                    val start = 18 + off; val end = minOf(cdic.size, start + (blen and 0x7FFF))
                    dictionary += (cdic.copyOfRange(start, end) to (blen and 0x8000 != 0))
                }
            }
        }

        fun unpack(data: ByteArray, depth: Int = 0): ByteArray {
            if (depth > 32) return ByteArray(0)
            var bitsLeft = data.size.toLong() * 8
            val d = data.copyOf(data.size + 8)
            var pos = 0
            var x = u64(d, pos)
            var n = 32
            val out = ByteArrayOutputStream()
            while (true) {
                if (n <= 0) { pos += 4; x = u64(d, pos); n += 32 }
                val code = (x ushr n) and 0xFFFFFFFFL
                val e = dict1[(code ushr 24).toInt()]
                var codelen = e[0].toInt(); var max = e[2]
                if (e[1] == 0L) {
                    while (codelen < 32 && code < minCode[codelen]) codelen++
                    max = maxCode[codelen]
                }
                n -= codelen
                bitsLeft -= codelen
                if (bitsLeft < 0 || codelen == 0) break
                val r = ((max - code) ushr (32 - codelen)).toInt()
                if (r < 0 || r >= dictionary.size) break
                val entry = dictionary[r] ?: break
                var slice = entry.first
                if (!entry.second) {
                    dictionary[r] = null
                    slice = unpack(slice, depth + 1)
                    dictionary[r] = slice to true
                }
                out.write(slice)
                if (pos + 8 > d.size) break
            }
            return out.toByteArray()
        }
    }

    // ------------------------------------------------------------------------------------------ book
    data class Parsed(val header: Header, val text: ByteArray, val images: List<ByteArray?>, val kf8: Boolean, val firstImageAbs: Int, val start: Int = 0)

    fun parse(bytes: ByteArray): Parsed {
        val db = PalmDb(bytes)
        val r0 = db.record(0)
        var h = header(r0)
        var start = 0
        // Combo MOBI6+KF8: prefer the KF8 section when it exists (EXTH 121 = KF8 boundary record).
        val boundary = h.exthInt(121)
        if (h.version < 8 && boundary != null && boundary > 0 && boundary < db.count) {
            val k = runCatching { header(db.record(boundary)) }.getOrNull()
            if (k != null && k.version >= 8 && k.encryption == 0) { h = k.copy(exth = if (k.exth.isEmpty()) h.exth else k.exth); start = boundary }
        }
        if (h.encryption != 0) throw MobiException("DRM")
        val huff = if (h.compression == 17480) {
            val hs = start + h.huffOffset
            Huff(db.record(hs), (1 until h.huffCount).map { db.record(hs + it) })
        } else null
        val out = ByteArrayOutputStream(maxOf(h.textLength, 1024))
        for (k in 1..h.textRecords) {
            val rec = db.record(start + k)
            if (rec.isEmpty()) continue
            val size = rec.size - trailingSize(rec, h.extraFlags)
            val body = rec.copyOf(size.coerceAtLeast(0))
            out.write(when (h.compression) { 1 -> body; 2 -> palmDoc(body); 17480 -> huff!!.unpack(body); else -> throw MobiException("compression ${h.compression}") })
        }
        var text = out.toByteArray()
        if (h.textLength in 1 until text.size) text = text.copyOf(h.textLength)
        val firstAbs = if (h.firstImage in 1 until 0x7FFFFFFF) (if (start > 0 && start + h.firstImage < db.count) start + h.firstImage else h.firstImage) else -1
        val images = if (firstAbs > 0) (firstAbs until db.count).map { i -> db.record(i).takeIf { HtmlBook.imageType(it) != null } } else emptyList()
        return Parsed(h, text, images, h.version >= 8, firstAbs, start)
    }

    fun convert(bytes: ByteArray, fallbackTitle: String): BookContent {
        val p = parse(bytes)
        val h = p.header
        val cs = if (h.utf8) Charsets.UTF_8 else charset("windows-1252")
        val imgs = HtmlBook.Images()
        // Cover first so Readium sees it as the first image (EXTH 201 = cover offset from the first image record).
        var coverPath: String? = null
        h.exthInt(201)?.let { off -> p.images.getOrNull(off)?.let { coverPath = imgs.add("rec${off + 1}", it) } }
        fun image(index1: Int): String? = p.images.getOrNull(index1 - 1)?.let { imgs.add("rec$index1", it) }
        val bodies: List<String> = if (p.kf8) {
            var flow0 = p.text
            // FDST: flow 0 is the XHTML text; others are CSS/SVG.
            if (h.fdst in 1 until 0x7FFFFFFF) runCatching {
                val db = PalmDb(bytes)
                val f = db.record(p.start + h.fdst)
                if (String(f, 0, 4, Charsets.ISO_8859_1) == "FDST") {
                    val cnt = u32(f, 8).toInt()
                    if (cnt > 0) { val s = u32(f, 12).toInt(); val e = u32(f, 16).toInt(); if (e in (s + 1)..p.text.size) flow0 = p.text.copyOfRange(s, e) }
                }
            }
            val markup = String(flow0, cs)
            // Each skeleton (one source XHTML file) begins with an XML declaration or <html>.
            val parts = markup.split(Regex("(?=<\\?xml)|(?=<html[\\s>])", RegexOption.IGNORE_CASE)).filter { it.isNotBlank() }
            parts.map { part ->
                HtmlBook.clean(part) { img ->
                    val src = img.attr("src")
                    val m = Regex("kindle:embed:([0-9A-Va-v]{4})").find(src)
                    m?.let { image(base32(it.groupValues[1])) }
                }
            }
        } else {
            val markup = String(p.text, cs)
            markup.split(Regex("<mbp:pagebreak\\s*/?>", RegexOption.IGNORE_CASE)).filter { it.isNotBlank() }.map { part ->
                HtmlBook.clean(part) { img -> img.attr("recindex").trim().toIntOrNull()?.let { image(it) } ?: img.attr("hirecindex").toIntOrNull()?.let { image(it) } }
            }
        }
        val title = h.exthString(503) ?: h.fullName?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val author = h.exth[100]?.mapNotNull { runCatching { String(it, cs).trim() }.getOrNull() }?.filter { it.isNotEmpty() }?.joinToString("، ")?.takeIf { it.isNotBlank() }
        val chapters = HtmlBook.chapters(bodies, title)
        val sample = chapters.take(3).joinToString(" ") { HtmlBook.plain(it.bodyHtml).take(4000) }
        val lang = h.exthString(524)?.substringBefore('-')?.lowercase()?.takeIf { it.length in 2..3 } ?: Text.guessLanguage(sample)
        return BookContent(title, author, lang, chapters, imgs.resources, cover = coverPath)
    }

    /** "0001".."VVVV" kindle base-32 → int. */
    fun base32(s: String): Int = s.uppercase().fold(0) { acc, ch -> acc * 32 + (if (ch.isDigit()) ch - '0' else ch - 'A' + 10) }

    // ------------------------------------------------------------------------------------------ bytes
    fun u16(b: ByteArray, o: Int): Int = if (o + 2 > b.size || o < 0) 0 else ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
    fun u32(b: ByteArray, o: Int): Long = if (o + 4 > b.size || o < 0) 0 else
        ((b[o].toLong() and 0xFF) shl 24) or ((b[o + 1].toLong() and 0xFF) shl 16) or ((b[o + 2].toLong() and 0xFF) shl 8) or (b[o + 3].toLong() and 0xFF)
    fun u64(b: ByteArray, o: Int): Long = (u32(b, o) shl 32) or u32(b, o + 4)
}
