package app.sutoor.reader.formats

import app.sutoor.reader.convert.BookContent
import app.sutoor.reader.convert.Converters
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Microsoft Compound File Binary (OLE2) reader — enough to read named streams of .doc / .chm-less legacy files.
 * Own code (MS-CFB public spec), no POI: keeps the APK small.
 */
class Cfb(private val data: ByteArray) {
    class CfbException(msg: String) : Exception(msg)

    data class Entry(val name: String, val type: Int, val start: Int, val size: Long)

    private val bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
    private val sectorSize: Int
    private val miniSectorSize: Int
    private val miniCutoff: Long
    private val fat: IntArray
    private val miniFat: IntArray
    val entries: List<Entry>
    private val miniStream: ByteArray

    init {
        if (data.size < 512 || bb.getLong(0) != SIGNATURE) throw CfbException("not a compound file")
        sectorSize = 1 shl (bb.getShort(0x1E).toInt() and 0xFFFF)
        miniSectorSize = 1 shl (bb.getShort(0x20).toInt() and 0xFFFF)
        if (sectorSize !in setOf(512, 4096) || miniSectorSize > sectorSize) throw CfbException("bad sector size")
        val firstDir = bb.getInt(0x30)
        miniCutoff = bb.getInt(0x38).toLong() and 0xFFFFFFFFL
        val firstMiniFat = bb.getInt(0x3C)
        val firstDifat = bb.getInt(0x44)
        val numDifat = bb.getInt(0x48)
        // FAT sector list from the header DIFAT (109) + DIFAT chain
        val fatSectors = ArrayList<Int>()
        for (k in 0 until 109) { val s = bb.getInt(0x4C + k * 4); if (s >= 0) fatSectors += s }
        var d = firstDifat; var guard = 0
        while (d >= 0 && guard++ < maxOf(numDifat, 0) + 1 && d < sectorCount()) {
            val per = sectorSize / 4 - 1
            for (k in 0 until per) { val s = bb.getInt(off(d) + k * 4); if (s >= 0) fatSectors += s }
            d = bb.getInt(off(d) + per * 4)
        }
        val perSector = sectorSize / 4
        fat = IntArray(fatSectors.size * perSector)
        fatSectors.forEachIndexed { idx, s -> if (s < sectorCount()) for (k in 0 until perSector) fat[idx * perSector + k] = bb.getInt(off(s) + k * 4) }
        // directory
        val dir = chain(firstDir)
        val list = ArrayList<Entry>()
        var p = 0
        while (p + 128 <= dir.size) {
            val nameLen = (dir[p + 64].toInt() and 0xFF) or ((dir[p + 65].toInt() and 0xFF) shl 8)
            val name = if (nameLen >= 2) String(dir, p, minOf(nameLen - 2, 62), Charsets.UTF_16LE) else ""
            val type = dir[p + 66].toInt()
            val start = ByteBuffer.wrap(dir, p + 116, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val size = ByteBuffer.wrap(dir, p + 120, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
            list += Entry(name, type, start, size)
            p += 128
        }
        entries = list
        miniFat = if (firstMiniFat >= 0) chain(firstMiniFat).let { b -> IntArray(b.size / 4) { ByteBuffer.wrap(b, it * 4, 4).order(ByteOrder.LITTLE_ENDIAN).int } } else IntArray(0)
        val root = list.firstOrNull { it.type == 5 }
        miniStream = if (root != null && root.start >= 0) chain(root.start).let { it.copyOf(minOf(it.size.toLong(), root.size).toInt()) } else ByteArray(0)
    }

    private fun sectorCount() = (data.size - sectorSize) / sectorSize + 1
    private fun off(s: Int) = (s + 1) * sectorSize

    private fun chain(start: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var s = start; var guard = 0
        while (s >= 0 && guard++ < fat.size + 1) {
            val o = off(s); if (o + sectorSize > data.size) { if (o < data.size) out.write(data, o, data.size - o); break }
            out.write(data, o, sectorSize)
            s = if (s < fat.size) fat[s] else -2
        }
        return out.toByteArray()
    }

    private fun miniChain(start: Int, size: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var s = start; var guard = 0
        while (s >= 0 && guard++ < miniFat.size + 1 && out.size() < size) {
            val o = s * miniSectorSize
            if (o + miniSectorSize > miniStream.size) break
            out.write(miniStream, o, miniSectorSize)
            s = if (s < miniFat.size) miniFat[s] else -2
        }
        return out.toByteArray()
    }

    fun stream(name: String): ByteArray? {
        val e = entries.firstOrNull { it.type == 2 && it.name.equals(name, true) } ?: return null
        val raw = if (e.size < miniCutoff) miniChain(e.start, e.size) else chain(e.start)
        return raw.copyOf(minOf(raw.size.toLong(), e.size).toInt())
    }

    companion object {
        const val SIGNATURE = -0x1ee54e5e1fee3030L // D0 CF 11 E0 A1 B1 1A E1 read little-endian
        fun isCfb(b: ByteArray) = b.size >= 8 && ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).getLong(0) == SIGNATURE
    }
}

/**
 * Word 97-2003 (.doc) text extractor (#49): FIB → CLX piece table → text (UTF-16 or compressed cp1252 pieces),
 * field codes hidden (only field results kept), tables flattened, then paragraphs/chapters via the TXT converter.
 * Word 6/95 files fall back to the contiguous text range. Encrypted documents are refused.
 */
object WordDoc {
    class DocException(msg: String) : Exception(msg)

    fun extractText(bytes: ByteArray): String {
        val cfb = Cfb(bytes)
        val wd = cfb.stream("WordDocument") ?: throw DocException("no WordDocument stream")
        val b = ByteBuffer.wrap(wd).order(ByteOrder.LITTLE_ENDIAN)
        if ((b.getShort(0).toInt() and 0xFFFF) != 0xA5EC) throw DocException("bad FIB")
        val nFib = b.getShort(2).toInt() and 0xFFFF
        val flags = b.getShort(0x0A).toInt() and 0xFFFF
        if (flags and 0x0100 != 0) throw DocException("encrypted")
        if (nFib < 101) {
            // Word 6/95: contiguous 8-bit text between fcMin and fcMac
            val fcMin = b.getInt(0x18); val fcMac = b.getInt(0x1C)
            if (fcMin < 0 || fcMac > wd.size || fcMac <= fcMin) throw DocException("bad text range")
            return clean(String(wd, fcMin, fcMac - fcMin, charset("windows-1252")))
        }
        val table = cfb.stream(if (flags and 0x0200 != 0) "1Table" else "0Table") ?: throw DocException("no table stream")
        val csw = b.getShort(32).toInt() and 0xFFFF
        val lwStart = 32 + 2 + csw * 2 + 2
        val cslw = b.getShort(32 + 2 + csw * 2).toInt() and 0xFFFF
        val ccpText = b.getInt(lwStart + 12)
        val fcLcb = lwStart + cslw * 4 + 2
        val fcClx = b.getInt(fcLcb + 33 * 8); val lcbClx = b.getInt(fcLcb + 33 * 8 + 4)
        if (fcClx < 0 || lcbClx <= 0 || fcClx + lcbClx > table.size) throw DocException("bad CLX")
        val t = ByteBuffer.wrap(table).order(ByteOrder.LITTLE_ENDIAN)
        var p = fcClx
        val end = fcClx + lcbClx
        while (p < end && table[p].toInt() == 0x01) { val cb = t.getShort(p + 1).toInt() and 0xFFFF; p += 3 + cb }
        if (p >= end || table[p].toInt() != 0x02) throw DocException("no piece table")
        val lcb = t.getInt(p + 1); p += 5
        val n = (lcb - 4) / 12
        val cps = IntArray(n + 1) { t.getInt(p + it * 4) }
        val pcdBase = p + (n + 1) * 4
        val sb = StringBuilder()
        for (k in 0 until n) {
            val cpStart = cps[k]; var cpEnd = cps[k + 1]
            if (cpStart >= ccpText) break
            cpEnd = minOf(cpEnd, ccpText)
            val fcRaw = t.getInt(pcdBase + k * 8 + 2)
            val compressed = fcRaw and 0x40000000 != 0
            val count = cpEnd - cpStart
            if (count <= 0) continue
            if (compressed) {
                val fc = (fcRaw and 0x3FFFFFFF) / 2
                if (fc + count > wd.size) continue
                sb.append(String(wd, fc, count, charset("windows-1252")))
            } else {
                val fc = fcRaw and 0x3FFFFFFF
                if (fc + count * 2 > wd.size) continue
                sb.append(String(wd, fc, count * 2, Charsets.UTF_16LE))
            }
        }
        return clean(sb.toString())
    }

    /** Word control characters → plain paragraphs; drops field instructions (0x13 … 0x14) and keeps results. */
    fun clean(raw: String): String {
        val sb = StringBuilder(raw.length)
        var fieldDepth = 0
        val inInstr = ArrayList<Boolean>()
        for (ch in raw) {
            when (ch.code) {
                0x13 -> { fieldDepth++; inInstr += true }
                0x14 -> if (inInstr.isNotEmpty()) inInstr[inInstr.size - 1] = false
                0x15 -> { if (fieldDepth > 0) fieldDepth--; if (inInstr.isNotEmpty()) inInstr.removeAt(inInstr.size - 1) }
                else -> {
                    if (inInstr.any { it }) continue
                    when (ch.code) {
                        0x0D, 0x0C -> sb.append('\n')
                        0x0B -> sb.append('\n')
                        0x07 -> sb.append('\t')
                        0x1E -> sb.append('\u2011')
                        0x1F, 0x01, 0x08, 0x02, 0x05 -> Unit
                        0x09 -> sb.append(' ')
                        else -> if (ch.code >= 0x20 || ch == '\n') sb.append(ch)
                    }
                }
            }
        }
        return sb.toString().replace(Regex("\t+\n"), "\n").replace('\t', ' ').replace(Regex("[ \u00A0]{2,}"), " ")
    }

    fun convert(bytes: ByteArray, title: String): BookContent {
        val text = extractText(bytes)
        val cfbTitle = runCatching { summaryTitle(Cfb(bytes)) }.getOrNull()
        // Word paragraphs end with \r: make each one its own paragraph (blank-line separated) so the TXT
        // converter never merges a document into one block.
        val paras = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")
        val c = Converters.txt(paras, cfbTitle ?: title)
        return c
    }

    /** Title from the \u0005SummaryInformation property set (PIDSI_TITLE = 2), best effort. */
    private fun summaryTitle(cfb: Cfb): String? {
        val s = cfb.stream("\u0005SummaryInformation") ?: return null
        val b = ByteBuffer.wrap(s).order(ByteOrder.LITTLE_ENDIAN)
        if (s.size < 48) return null
        val setOffset = b.getInt(44)
        if (setOffset <= 0 || setOffset + 8 > s.size) return null
        val count = b.getInt(setOffset + 4)
        for (k in 0 until count.coerceAtMost(64)) {
            val id = b.getInt(setOffset + 8 + k * 8); val o = setOffset + b.getInt(setOffset + 12 + k * 8)
            if (id == 2 && o + 8 <= s.size) {
                val type = b.getInt(o); val len = b.getInt(o + 4)
                if (len <= 0 || o + 8 + len > s.size) return null
                return when (type) {
                    0x1E -> String(s, o + 8, len, charset("windows-1252")).trimEnd('\u0000').trim()
                    0x1F -> String(s, o + 8, len * 2, Charsets.UTF_16LE).trimEnd('\u0000').trim()
                    else -> null
                }?.takeIf { it.isNotBlank() }
            }
        }
        return null
    }
}
