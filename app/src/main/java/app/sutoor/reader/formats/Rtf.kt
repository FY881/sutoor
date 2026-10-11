package app.sutoor.reader.formats

import app.sutoor.reader.convert.BookContent
import app.sutoor.reader.convert.Chapter
import app.sutoor.reader.convert.Text
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * Own RTF → EPUB content converter (#48). Keeps paragraphs, bold/italic/underline, alignment, RTL paragraphs and
 * Unicode Arabic (\uN with \ucN fallback skipping, \'hh bytes decoded by the font charset / \ansicpg, e.g. 1256).
 * Skips non-text destinations (font/colour tables, pictures, headers/footers, field instructions, {\*\...}).
 */
object Rtf {

    private val skipDestinations = setOf(
        "fonttbl", "colortbl", "stylesheet", "info", "pict", "object", "header", "headerl", "headerr", "headerf",
        "footer", "footerl", "footerr", "footerf", "fldinst", "themedata", "colorschememapping", "latentstyles",
        "datastore", "xmlnstbl", "listtable", "listoverridetable", "rsidtbl", "generator", "filetbl", "revtbl",
        "pgdsctbl", "bkmkstart", "bkmkend", "nonshppict", "shpinst", "sp", "sn", "sv", "xe", "tc", "template",
    )

    /** fcharset → Java charset name. */
    fun charsetOf(fcharset: Int, ansiCpg: Int): String = when (fcharset) {
        0, 1 -> codePage(ansiCpg)
        77 -> "x-MacRoman"
        128 -> "windows-31j"; 129 -> "x-windows-949"; 134 -> "GBK"; 136 -> "Big5"
        161 -> "windows-1253"; 162 -> "windows-1254"; 163 -> "windows-1258"; 177 -> "windows-1255"; 178, 180, 181 -> "windows-1256"
        186 -> "windows-1257"; 204 -> "windows-1251"; 222 -> "x-windows-874"; 238 -> "windows-1250"
        else -> codePage(ansiCpg)
    }

    fun codePage(cp: Int): String = when (cp) {
        65001 -> "UTF-8"; 932 -> "windows-31j"; 936 -> "GBK"; 949 -> "x-windows-949"; 950 -> "Big5"; 874 -> "x-windows-874"
        in 1250..1258 -> "windows-$cp"
        10000 -> "x-MacRoman"
        else -> "windows-1252"
    }

    private data class St(
        var bold: Boolean = false, var italic: Boolean = false, var underline: Boolean = false,
        var skip: Boolean = false, var uc: Int = 1, var font: Int = -1, var fontTable: Boolean = false,
    ) { fun copy2() = copy() }

    private data class Para(val html: String, val plain: String, val heading: Boolean)

    fun convert(bytes: ByteArray, title: String): BookContent {
        val p = Parser(bytes)
        p.run()
        val paras = p.paragraphs
        val plain = paras.joinToString(" ") { it.plain }
        val chapters = mutableListOf<Chapter>()
        var cur = StringBuilder(); var curTitle = title; var size = 0
        fun flush() { if (cur.isNotBlank()) chapters += Chapter(curTitle, cur.toString()); cur = StringBuilder(); size = 0 }
        for (pa in paras) {
            if (pa.heading && pa.plain.length in 1..120) {
                flush(); curTitle = pa.plain.trim()
                cur.append("<h2>").append(pa.html).append("</h2>\n")
                continue
            }
            cur.append(pa.html.let { if (it.startsWith("<p")) it else "<p>$it</p>" }).append('\n')
            size += pa.plain.length
            if (size > 40_000) { val t = curTitle; flush(); curTitle = "$t (${chapters.size + 1})" }
        }
        flush()
        return BookContent(p.title?.takeIf { it.isNotBlank() } ?: title, p.author, Text.guessLanguage(plain), chapters)
    }

    /** Plain text only (used by tests and search). */
    fun plainText(bytes: ByteArray): String = Parser(bytes).also { it.run() }.paragraphs.joinToString("\n") { it.plain }

    private class Parser(private val b: ByteArray) {
        var ansiCpg = 1252
        val fontCharset = HashMap<Int, Int>()
        val paragraphs = mutableListOf<Para>()
        var title: String? = null
        var author: String? = null

        private var st = St()
        private val stack = ArrayList<St>()
        private var i = 0
        private var ucSkipPending = 0
        private val bytesBuf = ByteArrayOutputStream()

        // paragraph builder
        private val html = StringBuilder()
        private val plain = StringBuilder()
        private var open = Triple(false, false, false)
        private var align = ""
        private var rtl = false
        private var outline = -1
        private var infoField: String? = null
        private val infoBuf = StringBuilder()

        fun run() {
            while (i < b.size) {
                val c = b[i].toInt() and 0xFF
                when (c) {
                    '{'.code -> { flushBytes(); stack += st.copy2(); i++; destinationStart = true }
                    '}'.code -> {
                        flushBytes()
                        if (infoField != null && stack.size <= infoDepth) endInfo()
                        st = if (stack.isNotEmpty()) stack.removeAt(stack.size - 1) else St(); i++; destinationStart = false
                    }
                    '\\'.code -> control()
                    '\r'.code, '\n'.code -> i++
                    else -> { flushBytesIfNeeded(); text(c.toChar().toString()); i++; destinationStart = false }
                }
            }
            flushBytes(); endPara()
        }

        private var destinationStart = false
        private var infoDepth = 0

        private fun control() {
            i++
            if (i >= b.size) return
            val c = b[i].toInt() and 0xFF
            if (!isLetter(c)) {
                i++
                when (c.toChar()) {
                    '\'' -> {
                        val hex = String(b, i, minOf(2, b.size - i), Charsets.ISO_8859_1); i += 2
                        val v = hex.toIntOrNull(16) ?: return
                        if (ucSkipPending > 0) { ucSkipPending--; return }
                        if (!st.skip) bytesBuf.write(v)
                    }
                    '*' -> { st.skip = st.skip || destinationStart; if (destinationStart) st.skip = true }
                    '~' -> { flushBytes(); text("\u00A0") }
                    '_' -> { flushBytes(); text("\u2011") }
                    '-' -> Unit
                    '\\', '{', '}' -> { flushBytes(); text(c.toChar().toString()) }
                    '\n', '\r' -> { flushBytes(); endPara() }
                    else -> Unit
                }
                destinationStart = false
                return
            }
            val start = i
            while (i < b.size && isLetter(b[i].toInt() and 0xFF)) i++
            val word = String(b, start, i - start, Charsets.ISO_8859_1)
            var param: Int? = null
            if (i < b.size && (b[i] == '-'.code.toByte() || (b[i] in '0'.code.toByte()..'9'.code.toByte()))) {
                val ps = i; i++
                while (i < b.size && b[i] in '0'.code.toByte()..'9'.code.toByte()) i++
                param = String(b, ps, i - ps, Charsets.ISO_8859_1).toIntOrNull()
            }
            if (i < b.size && b[i] == ' '.code.toByte()) i++
            val wasDest = destinationStart
            destinationStart = false
            if (word != "u" && word != "'" ) flushBytes()
            handle(word, param, wasDest)
        }

        private fun isLetter(c: Int) = (c in 'a'.code..'z'.code) || (c in 'A'.code..'Z'.code)

        private fun handle(w: String, p: Int?, wasDest: Boolean) {
            if (wasDest && w in skipDestinations) {
                if (w == "fonttbl") { st.fontTable = true; st.skip = true; return }
                st.skip = true; return
            }
            if (st.fontTable) {
                when (w) { "f" -> st.font = p ?: -1; "fcharset" -> if (st.font >= 0 && p != null) fontCharset[st.font] = p }
                return
            }
            when (w) {
                "ansicpg" -> ansiCpg = p ?: 1252
                "title", "author" -> if (wasDest) { infoField = w; infoDepth = stack.size; infoBuf.clear(); st.skip = false }
                "u" -> {
                    if (st.skip) { ucSkipPending = st.uc; return }
                    flushBytes()
                    var v = p ?: return
                    if (v < 0) v += 65536
                    text(v.toChar().toString())
                    ucSkipPending = st.uc
                }
                "uc" -> st.uc = p ?: 1
                "par", "sect", "page" -> endPara()
                "line" -> lineBreak()
                "tab" -> text("\u2003")
                "cell" -> text(" \u2003 ")
                "row" -> endPara()
                "emdash" -> text("\u2014"); "endash" -> text("\u2013"); "bullet" -> text("\u2022")
                "lquote" -> text("\u2018"); "rquote" -> text("\u2019"); "ldblquote" -> text("\u201C"); "rdblquote" -> text("\u201D")
                "b" -> st.bold = p != 0
                "i" -> st.italic = p != 0
                "ul" -> st.underline = p != 0
                "ulnone" -> st.underline = false
                "plain" -> { st.bold = false; st.italic = false; st.underline = false }
                "f" -> st.font = p ?: -1
                "pard" -> { align = ""; rtl = false; outline = -1 }
                "qc" -> align = "center"; "qr" -> align = "right"; "qj" -> align = "justify"; "ql" -> align = "left"
                "rtlpar" -> rtl = true; "ltrpar" -> rtl = false
                "outlinelevel" -> outline = p ?: -1
                "bin" -> { i += (p ?: 0).coerceAtLeast(0) }
                else -> Unit
            }
        }

        private fun flushBytesIfNeeded() { if (bytesBuf.size() > 0) flushBytes() }

        private fun flushBytes() {
            if (bytesBuf.size() == 0) return
            val cs = charsetOf(fontCharset[st.font] ?: 0, ansiCpg)
            val s = runCatching { String(bytesBuf.toByteArray(), Charset.forName(cs)) }.getOrElse { String(bytesBuf.toByteArray(), Charsets.ISO_8859_1) }
            bytesBuf.reset()
            text(s, fromBytes = true)
        }

        private fun text(s: String, fromBytes: Boolean = false) {
            if (!fromBytes && ucSkipPending > 0) {
                // a plain char counts as one skipped fallback char
                val drop = minOf(ucSkipPending, s.length); ucSkipPending -= drop
                val rest = s.substring(drop); if (rest.isEmpty()) return
                return text(rest, fromBytes)
            }
            if (infoField != null) { infoBuf.append(s); return }
            if (st.skip) return
            val want = Triple(st.bold, st.italic, st.underline)
            if (want != open) { closeTags(); openTags(want) }
            html.append(Text.esc(s)); plain.append(s)
        }

        private fun endInfo() {
            val v = infoBuf.toString().trim()
            if (v.isNotEmpty()) { if (infoField == "title") title = v else author = v }
            infoField = null; infoBuf.clear()
        }

        private fun openTags(t: Triple<Boolean, Boolean, Boolean>) {
            if (t.first) html.append("<strong>"); if (t.second) html.append("<em>"); if (t.third) html.append("<u>")
            open = t
        }

        private fun closeTags() {
            if (open.third) html.append("</u>"); if (open.second) html.append("</em>"); if (open.first) html.append("</strong>")
            open = Triple(false, false, false)
        }

        private fun lineBreak() { if (!st.skip && infoField == null) { closeTags(); html.append("<br/>") } }

        private fun endPara() {
            closeTags()
            val p = plain.toString()
            if (p.isNotBlank()) {
                val attrs = StringBuilder()
                if (rtl) attrs.append(" dir=\"rtl\"")
                if (align.isNotEmpty() && !(rtl && align == "right")) attrs.append(" style=\"text-align:$align\"")
                val heading = outline in 0..1
                paragraphs += Para(if (heading) html.toString() else "<p$attrs>$html</p>", p.trim(), heading)
            }
            html.clear(); plain.clear()
        }
    }
}
