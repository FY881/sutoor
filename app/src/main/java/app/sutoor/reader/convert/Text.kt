package app.sutoor.reader.convert

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

object Text {
    fun esc(s: String): String {
        val sb = StringBuilder(s.length + 16)
        for (c in s) when (c) {
            '&' -> sb.append("&amp;"); '<' -> sb.append("&lt;"); '>' -> sb.append("&gt;"); '"' -> sb.append("&quot;")
            else -> if (c.code < 0x20 && c != '\n' && c != '\t' && c != '\r') Unit else sb.append(c)
        }
        return sb.toString()
    }

    fun isRtlLanguage(lang: String) = lang.substringBefore('-').lowercase() in setOf("ar", "fa", "ur", "he", "ps", "ckb", "yi", "sd", "ug")

    /** Guess the language from script: Arabic letters dominate → "ar". */
    fun guessLanguage(sample: String, fallback: String = "en"): String {
        var arabic = 0; var latin = 0; var hebrew = 0; var cjk = 0; var cyr = 0
        for (c in sample.take(20000)) {
            when {
                c in '\u0600'..'\u06FF' || c in '\u0750'..'\u077F' || c in '\uFB50'..'\uFDFF' || c in '\uFE70'..'\uFEFF' -> arabic++
                c in '\u0590'..'\u05FF' -> hebrew++
                c in '\u0400'..'\u04FF' -> cyr++
                c in '\u4E00'..'\u9FFF' || c in '\u3040'..'\u30FF' -> cjk++
                c.isLetter() && c.code < 0x250 -> latin++
            }
        }
        val max = maxOf(arabic, latin, hebrew, cjk, cyr)
        return when {
            max == 0 -> fallback
            max == arabic -> "ar"
            max == hebrew -> "he"
            max == cyr -> "ru"
            max == cjk -> "zh"
            else -> "en"
        }
    }

    /** Decode text bytes: BOMs, strict UTF-8, then Windows-1256 (common for Arabic .txt), then 1252. */
    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte())
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        // UTF-16 without BOM: many zero bytes
        val probe = bytes.take(4000)
        val zerosOdd = probe.filterIndexed { i, b -> i % 2 == 1 && b == 0.toByte() }.size
        val zerosEven = probe.filterIndexed { i, b -> i % 2 == 0 && b == 0.toByte() }.size
        if (probe.size > 20 && zerosOdd > probe.size / 4) return String(bytes, Charsets.UTF_16LE)
        if (probe.size > 20 && zerosEven > probe.size / 4) return String(bytes, Charsets.UTF_16BE)
        try {
            return Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) { }
        // High bytes in 0xC1..0xFE dominate in Windows-1256 Arabic text
        val high = bytes.count { (it.toInt() and 0xFF) >= 0xC1 }
        val cs = if (high > bytes.size / 20) "windows-1256" else "windows-1252"
        return String(bytes, Charset.forName(cs))
    }

    fun paragraphsToHtml(paragraphs: List<String>): String =
        paragraphs.joinToString("\n") { "<p>${esc(it.trim())}</p>" }
}
