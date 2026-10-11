package app.sutoor.reader.convert

import java.io.File
import java.io.OutputStream
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A chapter of converted content: [bodyHtml] is XHTML fragment that goes inside <body>. */
data class Chapter(val title: String, val bodyHtml: String)

data class Resource(val path: String, val mediaType: String, val bytes: ByteArray)

data class BookContent(
    val title: String,
    val author: String?,
    val language: String,
    val chapters: List<Chapter>,
    val resources: List<Resource> = emptyList(),
    /** [track-a] path of the resource that is the cover image (MOBI/AZW3 EXTH 201, FB3), marked cover-image in the OPF. */
    val cover: String? = null,
)

/** Writes a minimal, valid EPUB 3 so every text format goes through one reader engine. */
object EpubWriter {

    fun write(book: BookContent, out: File) {
        out.parentFile?.mkdirs()
        val tmp = File(out.path + ".part")
        tmp.outputStream().use { write(book, it) }
        if (out.exists()) out.delete()
        tmp.renameTo(out)
    }

    fun write(book: BookContent, os: OutputStream) {
        val chapters = book.chapters.ifEmpty { listOf(Chapter(book.title, "<p></p>")) }
        val rtl = Text.isRtlLanguage(book.language)
        val dir = if (rtl) "rtl" else "ltr"
        ZipOutputStream(os).use { zip ->
            // mimetype must be first and STORED
            val mime = "application/epub+zip".toByteArray()
            val e = ZipEntry("mimetype").apply {
                method = ZipEntry.STORED; size = mime.size.toLong(); compressedSize = mime.size.toLong()
                crc = CRC32().apply { update(mime) }.value
            }
            zip.putNextEntry(e); zip.write(mime); zip.closeEntry()

            fun put(name: String, text: String) { zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry() }

            put("META-INF/container.xml", """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""")

            put("OEBPS/style.css", css(rtl))

            chapters.forEachIndexed { i, ch ->
                put("OEBPS/ch$i.xhtml", """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" lang="${book.language}" xml:lang="${book.language}" dir="$dir"><head><meta charset="utf-8"/><title>${Text.esc(ch.title)}</title><link rel="stylesheet" type="text/css" href="style.css"/></head>
<body dir="$dir">${ch.bodyHtml}</body></html>""")
            }
            book.resources.forEach { r -> zip.putNextEntry(ZipEntry("OEBPS/${r.path}")); zip.write(r.bytes); zip.closeEntry() }

            val nav = StringBuilder()
            chapters.forEachIndexed { i, ch -> nav.append("<li><a href=\"ch$i.xhtml\">${Text.esc(ch.title.ifBlank { "${i + 1}" })}</a></li>") }
            put("OEBPS/nav.xhtml", """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" lang="${book.language}" dir="$dir"><head><meta charset="utf-8"/><title>${Text.esc(book.title)}</title></head>
<body><nav epub:type="toc" id="toc"><ol>$nav</ol></nav></body></html>""")

            val manifest = StringBuilder()
            manifest.append("<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>")
            manifest.append("<item id=\"css\" href=\"style.css\" media-type=\"text/css\"/>")
            chapters.indices.forEach { manifest.append("<item id=\"ch$it\" href=\"ch$it.xhtml\" media-type=\"application/xhtml+xml\"/>") }
            book.resources.forEachIndexed { i, r ->
                val coverProp = if (r.path == book.cover) " properties=\"cover-image\"" else "" // [track-a]
                manifest.append("<item id=\"r$i\" href=\"${Text.esc(r.path)}\" media-type=\"${r.mediaType}\"$coverProp/>")
            }
            val spine = chapters.indices.joinToString("") { "<itemref idref=\"ch$it\"/>" }
            val author = book.author?.takeIf { it.isNotBlank() }?.let { "<dc:creator>${Text.esc(it)}</dc:creator>" } ?: ""
            put("OEBPS/content.opf", """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid" xml:lang="${book.language}" dir="$dir">
<metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="uid">urn:uuid:${UUID.randomUUID()}</dc:identifier><dc:title>${Text.esc(book.title)}</dc:title>$author<dc:language>${book.language}</dc:language><meta property="dcterms:modified">2026-01-01T00:00:00Z</meta></metadata>
<manifest>$manifest</manifest>
<spine page-progression-direction="$dir">$spine</spine>
</package>""")
        }
    }

    private fun css(rtl: Boolean) = """
body { margin: 0; padding: 0; line-height: 1.6; }
p { margin: 0 0 0.6em 0; text-indent: 0; }
h1, h2, h3, h4 { line-height: 1.3; margin: 1em 0 0.6em 0; }
h1 { font-size: 1.5em; } h2 { font-size: 1.3em; } h3 { font-size: 1.15em; }
img { max-width: 100%; height: auto; }
blockquote { margin: 0.6em 1.2em; opacity: 0.9; }
pre, code { font-family: monospace; white-space: pre-wrap; direction: ltr; text-align: left; }
table { border-collapse: collapse; } td, th { border: 1px solid rgba(128,128,128,.5); padding: 0.2em 0.4em; }
.poem { margin: 0.8em 2em; } .v { margin: 0; }
.subtitle { text-align: center; font-weight: bold; }
.epigraph { font-style: italic; margin: 0.6em 2em; }
.note { font-size: 0.9em; }
${if (rtl) "body { direction: rtl; text-align: right; }" else ""}
"""
}
