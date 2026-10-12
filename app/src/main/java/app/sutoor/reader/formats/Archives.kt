package app.sutoor.reader.formats

import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * [track-a] Archive helpers (#51 CBR/CB7, #53 browse ZIP/7Z archives, #54 image folder = comic).
 * ZIP via java.util.zip, 7z via Apache Commons Compress (Apache-2.0) + XZ for Java (public domain).
 * RAR is detected but not unpacked: the only JVM RAR decoders carry the non-OSI UnRAR licence, which the app avoids;
 * a .cbr that is really a ZIP or 7z (very common) opens normally.
 */
object Archives {

    data class Entry(val name: String, val size: Long, val isDir: Boolean)

    class ArchiveException(val reason: String) : Exception(reason)

    private const val MAX_ENTRY = 512L * 1024 * 1024

    fun isZip(b: ByteArray) = b.size >= 4 && b[0] == 0x50.toByte() && b[1] == 0x4B.toByte() && b[2] == 0x03.toByte() && b[3] == 0x04.toByte()
    fun isRar(b: ByteArray) = b.size >= 7 && String(b, 0, 4, Charsets.ISO_8859_1) == "Rar!" && b[4] == 0x1A.toByte()
    fun is7z(b: ByteArray) = b.size >= 6 && b[0] == '7'.code.toByte() && b[1] == 'z'.code.toByte() &&
        b[2] == 0xBC.toByte() && b[3] == 0xAF.toByte() && b[4] == 0x27.toByte() && b[5] == 0x1C.toByte()

    fun isArchive(b: ByteArray) = isZip(b) || is7z(b) || isRar(b)

    /** Lists files (directories omitted). Names use '/' separators, unsafe paths (`..`) are dropped. */
    fun list(b: ByteArray): List<Entry> = when {
        isZip(b) -> ZipInputStream(ByteArrayInputStream(b)).use { z ->
            generateSequence { z.nextEntry }.filter { !it.isDirectory && safe(it.name) }
                .map { e -> Entry(e.name, if (e.size >= 0) e.size else countBytes(z), false) }.toList()
        }
        is7z(b) -> sevenZ(b).use { f -> f.entries.filter { !it.isDirectory && safe(it.name) }.map { Entry(it.name.replace('\\', '/'), it.size, false) } }
        isRar(b) -> throw ArchiveException("rar")
        else -> throw ArchiveException("not_archive")
    }

    /** Extracts every file accepted by [accept]: name → bytes, in archive order. */
    fun extract(b: ByteArray, accept: (String) -> Boolean): LinkedHashMap<String, ByteArray> {
        val out = LinkedHashMap<String, ByteArray>()
        when {
            isZip(b) -> ZipInputStream(ByteArrayInputStream(b)).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (!e.isDirectory && safe(e.name) && accept(e.name)) out[e.name] = readLimited(z)
                }
            }
            is7z(b) -> sevenZ(b).use { f ->
                while (true) {
                    val e = f.nextEntry ?: break
                    val n = e.name.replace('\\', '/')
                    if (e.isDirectory || !safe(n) || !accept(n)) continue
                    if (e.size > MAX_ENTRY) throw ArchiveException("too_big")
                    val buf = ByteArray(e.size.toInt()); var off = 0
                    while (off < buf.size) { val r = f.read(buf, off, buf.size - off); if (r < 0) break; off += r }
                    out[n] = buf
                }
            }
            isRar(b) -> throw ArchiveException("rar")
            else -> throw ArchiveException("not_archive")
        }
        return out
    }

    fun extractOne(b: ByteArray, name: String): ByteArray? = extract(b) { it == name }[name]

    private fun sevenZ(b: ByteArray): SevenZFile = SevenZFile.builder().setSeekableByteChannel(SeekableInMemoryByteChannel(b)).get()

    private fun safe(n: String) = n.isNotBlank() && !n.split('/', '\\').any { it == ".." } && !n.startsWith("/") && !n.startsWith("__MACOSX/")

    private fun countBytes(z: ZipInputStream): Long { var n = 0L; val buf = ByteArray(16384); while (true) { val r = z.read(buf); if (r < 0) break; n += r }; return n }

    private fun readLimited(z: ZipInputStream): ByteArray {
        val bo = ByteArrayOutputStream(); val buf = ByteArray(32768)
        while (true) { val r = z.read(buf); if (r < 0) break; bo.write(buf, 0, r); if (bo.size() > MAX_ENTRY) throw ArchiveException("too_big") }
        return bo.toByteArray()
    }

    // ---------------------------------------------------------------------------------------- comics
    val imageExt = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif")
    fun isImageName(n: String) = n.substringAfterLast('.', "").lowercase() in imageExt

    /** Natural order: "page2" < "page10", case-insensitive, digits compared by value (also Arabic-Indic digits). */
    val naturalOrder: Comparator<String> = Comparator { a, b -> naturalCompare(a, b) }

    fun naturalCompare(a: String, b: String): Int {
        val x = normDigits(a.lowercase()); val y = normDigits(b.lowercase())
        var i = 0; var j = 0
        while (i < x.length && j < y.length) {
            val cx = x[i]; val cy = y[j]
            if (cx.isDigit() && cy.isDigit()) {
                var ie = i; while (ie < x.length && x[ie].isDigit()) ie++
                var je = j; while (je < y.length && y[je].isDigit()) je++
                val nx = x.substring(i, ie).trimStart('0'); val ny = y.substring(j, je).trimStart('0')
                if (nx.length != ny.length) return nx.length - ny.length
                val c = nx.compareTo(ny); if (c != 0) return c
                i = ie; j = je
            } else {
                if (cx != cy) return cx - cy
                i++; j++
            }
        }
        return (x.length - i) - (y.length - j)
    }

    private fun normDigits(s: String): String = buildString(s.length) {
        for (c in s) append(when (c) { in '\u0660'..'\u0669' -> '0' + (c - '\u0660'); in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0'); else -> c })
    }

    /** Pages (name → bytes) to a stored (uncompressed) CBZ in natural page order. Images are already compressed. */
    fun toCbz(pages: Map<String, ByteArray>): ByteArray {
        val names = pages.keys.filter { isImageName(it) }.sortedWith(naturalOrder)
        if (names.isEmpty()) throw ArchiveException("no_images")
        val bo = ByteArrayOutputStream()
        ZipOutputStream(bo).use { z ->
            val width = names.size.toString().length.coerceAtLeast(3)
            names.forEachIndexed { k, n ->
                val data = pages.getValue(n)
                val ext = n.substringAfterLast('.').lowercase()
                val e = ZipEntry("${(k + 1).toString().padStart(width, '0')}.$ext")
                e.method = ZipEntry.STORED; e.size = data.size.toLong(); e.compressedSize = data.size.toLong()
                e.crc = CRC32().apply { update(data) }.value
                z.putNextEntry(e); z.write(data); z.closeEntry()
            }
        }
        return bo.toByteArray()
    }

    /** CBR/CB7/CBZ bytes → CBZ bytes (a ZIP comic is returned as is). */
    fun comicToCbz(b: ByteArray): ByteArray = when {
        isZip(b) -> b
        else -> toCbz(extract(b) { isImageName(it) })
    }
}
