package app.sutoor.reader.tts

/*
 * Pure TTS logic (no Android types) — JVM unit-tested in TrackDTtsTest.
 * #90 speeds/skips · #91 voice ranking · #92 sentence ranges · #93 pronunciation lexicon · #95 WAV merge ·
 * #96 audiobook⇄text anchors · #97 language by paragraph · #98 M4B (Nero chpl) chapters.
 */

/** Read-aloud speed steps for the player chip (up to 3×, #90). */
object TtsSpeeds {
    val steps = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)
    fun next(current: Float): Float = steps.firstOrNull { it > current + 0.01f } ?: steps.first()
    fun label(rate: Float): String = if (rate == rate.toInt().toFloat()) "${rate.toInt()}×" else "${"%.2f".format(java.util.Locale.US, rate).trimEnd('0').trimEnd('.')}×"
}

/** Arabic text normalisation shared by the lexicon, search and retrieval. */
object ArabicText {
    private val harakat = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    fun stripDiacritics(s: String): String = harakat.replace(s, "")
    /** أ/إ/آ/ٱ→ا, ى→ي, ة→ه, ؤ→و, ئ→ي, tatweel and harakat removed, Persian ک/ی unified, lower-cased Latin. */
    fun normalize(s: String): String {
        val b = StringBuilder(s.length)
        for (ch in stripDiacritics(s)) b.append(
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ى', 'ی', 'ئ' -> 'ي'
                'ة' -> 'ه'
                'ؤ' -> 'و'
                'ک' -> 'ك'
                else -> ch.lowercaseChar()
            }
        )
        return b.toString()
    }
    fun isArabicLetter(c: Char) = c in '\u0620'..'\u064A' || c in '\u066E'..'\u06D3' || c in '\u06FA'..'\u06FF' || c in '\u0750'..'\u077F'
}

/** A user pronunciation fix (#93): [word] as written in books → [say] (may carry tashkeel hints, e.g. «عُمَر»). */
data class LexEntry(val word: String, val say: String)

/**
 * Pronunciation lexicon. Matching ignores tashkeel/hamza variants, works on whole words, and keeps Arabic clitic
 * prefixes (و ف ب ك ل ال وال فال بال كال لل) so «وعمر» → «وعُمَر».
 */
class Lexicon(entries: List<LexEntry>) {
    private val map: Map<String, String> = entries.filter { it.word.isNotBlank() && it.say.isNotBlank() }
        .associate { ArabicText.normalize(it.word.trim()) to it.say.trim() }
    private val prefixes = listOf("وال", "فال", "بال", "كال", "لل", "ال", "و", "ف", "ب", "ك", "ل")
    private val word = Regex("[\\p{L}\\p{M}\\p{N}]+")

    val size get() = map.size

    fun apply(text: String): String {
        if (map.isEmpty()) return text
        return word.replace(text) { m -> lookup(m.value) ?: m.value }
    }

    private fun lookup(token: String): String? {
        val n = ArabicText.normalize(token)
        map[n]?.let { return it }
        for (p in prefixes) {
            if (n.length > p.length + 1 && n.startsWith(p)) {
                map[n.substring(p.length)]?.let { say ->
                    // keep the original prefix letters (with their tashkeel) from the token
                    val raw = rawPrefix(token, p.length)
                    return raw + say
                }
            }
        }
        return null
    }

    /** First [letters] base letters of [token] including any marks attached to them. */
    private fun rawPrefix(token: String, letters: Int): String {
        var count = 0; var i = 0
        while (i < token.length) {
            val c = token[i]
            val isMark = ArabicText.stripDiacritics(c.toString()).isEmpty()
            if (!isMark) { if (count == letters) break; count++ }
            i++
        }
        return token.substring(0, i)
    }

    companion object {
        /** Simple line format for import/export: `word = say` per line. */
        fun parse(text: String): List<LexEntry> = text.lines().mapNotNull { l ->
            val i = l.indexOf('=')
            if (i <= 0) null else LexEntry(l.substring(0, i).trim(), l.substring(i + 1).trim()).takeIf { it.word.isNotEmpty() && it.say.isNotEmpty() }
        }
        fun format(entries: List<LexEntry>): String = entries.joinToString("\n") { "${it.word} = ${it.say}" }
    }
}

/** Sentence ranges inside a TTS segment (#92), on Latin and Arabic punctuation, never longer than [max] chars. */
object Sentences {
    private val ends = setOf('.', '!', '?', '؟', '۔', '…', '\n', ';', '؛')
    fun ranges(text: String, max: Int = 260): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var start = 0
        var i = 0
        fun emit(endExclusive: Int) {
            var s = start; var e = endExclusive
            while (s < e && text[s].isWhitespace()) s++
            while (e > s && text[e - 1].isWhitespace()) e--
            if (e > s) out += s until e
            start = endExclusive
        }
        while (i < text.length) {
            val c = text[i]
            if (c in ends) {
                // swallow closing quotes/brackets after the stop
                var j = i + 1
                while (j < text.length && text[j] in "»\"')]”’") j++
                emit(j); i = j; continue
            }
            if (i - start + 1 >= max) {
                var cut = i
                while (cut > start + max / 2 && text[cut] != ' ' && text[cut] != '،' && text[cut] != ',') cut--
                if (cut <= start + max / 2) cut = i
                emit(cut + 1); i = cut + 1; continue
            }
            i++
        }
        if (start < text.length) emit(text.length)
        return out
    }
}

/** Script → language for "switch voice by paragraph language" (#97). */
object LangSwitch {
    enum class Script { ARABIC, LATIN, HEBREW, CYRILLIC, DEVANAGARI, CJK, OTHER }

    fun dominant(text: String): Script {
        val counts = IntArray(Script.values().size)
        for (c in text) {
            val s = when {
                ArabicText.isArabicLetter(c) -> Script.ARABIC
                c in 'a'..'z' || c in 'A'..'Z' || c in '\u00C0'..'\u024F' -> Script.LATIN
                c in '\u0590'..'\u05FF' -> Script.HEBREW
                c in '\u0400'..'\u04FF' -> Script.CYRILLIC
                c in '\u0900'..'\u097F' -> Script.DEVANAGARI
                c in '\u3040'..'\u30FF' || c in '\u4E00'..'\u9FFF' || c in '\uAC00'..'\uD7AF' -> Script.CJK
                else -> null
            }
            if (s != null) counts[s.ordinal]++
        }
        val best = counts.indices.maxByOrNull { counts[it] } ?: return Script.OTHER
        return if (counts[best] == 0) Script.OTHER else Script.values()[best]
    }

    private val arabicScriptLangs = setOf("ar", "fa", "ur", "ckb", "ku", "ps")
    private val latinLangs = setOf("en", "fr", "es", "de", "it", "pt", "tr", "id", "ms", "nl", "pl", "sv")

    /** Language tag to speak [text] with, given the book's language. Returns [bookLang] when nothing better is known. */
    fun languageFor(text: String, bookLang: String?): String? {
        val base = bookLang?.substringBefore('-')?.lowercase()
        return when (dominant(text)) {
            Script.ARABIC -> if (base in arabicScriptLangs) bookLang else "ar"
            Script.LATIN -> if (base in latinLangs) bookLang else "en"
            Script.HEBREW -> "he"
            Script.CYRILLIC -> if (base == "uk" || base == "bg" || base == "sr") bookLang else "ru"
            Script.DEVANAGARI -> "hi"
            Script.CJK -> if (base == "ja" || base == "ko" || base == "zh") bookLang else "zh"
            Script.OTHER -> bookLang
        }
    }
}

/** A system voice as seen by the voice manager (#91). */
data class VoiceInfo(
    val name: String,
    val locale: String,        // BCP-47, e.g. ar-EG
    val quality: Int,          // TextToSpeech Voice.QUALITY_* (100…500)
    val networkRequired: Boolean,
    val installed: Boolean,
)

object VoiceRanker {
    /** Best first: matching language, installed, offline, higher quality, preferred region. */
    fun rank(voices: List<VoiceInfo>, lang: String, preferredRegion: String? = null): List<VoiceInfo> {
        val l = lang.substringBefore('-').lowercase()
        return voices.filter { it.locale.substringBefore('-').substringBefore('_').lowercase() == l }
            .sortedByDescending { score(it, preferredRegion) }
    }
    fun score(v: VoiceInfo, preferredRegion: String?): Int {
        var s = 0
        if (v.installed) s += 1000
        if (!v.networkRequired) s += 300
        s += v.quality
        val region = v.locale.substringAfter('-', "").substringAfter('_', "").uppercase()
        if (preferredRegion != null && region == preferredRegion.uppercase()) s += 150
        return s
    }
    fun qualityLabelKey(q: Int): Int = when { q >= 400 -> 3; q >= 300 -> 2; q >= 200 -> 1; else -> 0 } // 0 very low … 3 high
}

/** Audiobook ⇄ text anchors with linear interpolation (#96, experimental). */
class AudioSyncMap(anchors: List<Pair<Long, Double>>) {
    val anchors: List<Pair<Long, Double>> = anchors.sortedBy { it.first }.distinctBy { it.first }

    fun progressionAt(ms: Long): Double? {
        val a = anchors
        if (a.isEmpty()) return null
        if (a.size == 1) return a[0].second
        if (ms <= a.first().first) return extrapolate(a[0], a[1], ms)
        if (ms >= a.last().first) return extrapolate(a[a.size - 2], a[a.size - 1], ms)
        val i = a.indexOfLast { it.first <= ms }
        return lerp(a[i], a[i + 1], ms)
    }

    fun msAt(progression: Double): Long? {
        val a = anchors.sortedBy { it.second }
        if (a.isEmpty()) return null
        if (a.size == 1) return a[0].first
        val i = a.indexOfLast { it.second <= progression }.coerceIn(0, a.size - 2)
        val (m0, p0) = a[i]; val (m1, p1) = a[i + 1]
        if (p1 == p0) return m0
        return (m0 + (m1 - m0) * ((progression - p0) / (p1 - p0))).toLong().coerceAtLeast(0)
    }

    private fun lerp(x: Pair<Long, Double>, y: Pair<Long, Double>, ms: Long): Double {
        val span = (y.first - x.first).toDouble()
        if (span <= 0) return x.second
        return x.second + (y.second - x.second) * ((ms - x.first) / span)
    }
    private fun extrapolate(x: Pair<Long, Double>, y: Pair<Long, Double>, ms: Long) = lerp(x, y, ms).coerceIn(0.0, 1.0)

    fun encode(): String = anchors.joinToString(";") { "${it.first}:${it.second}" }
    companion object {
        fun decode(s: String?): AudioSyncMap = AudioSyncMap(
            s.orEmpty().split(';').mapNotNull { p -> val i = p.indexOf(':'); if (i <= 0) null else p.substring(0, i).toLongOrNull()?.let { ms -> p.substring(i + 1).toDoubleOrNull()?.let { ms to it } } },
        )
    }
}

/** A chapter inside an audiobook file: start in ms + title. */
data class AudioChapter(val startMs: Long, val title: String)

/**
 * M4B/MP4 chapter reader for the Nero `chpl` box (moov/udta/chpl) — the format most M4B tools write (#98).
 * QuickTime text-track chapters are not parsed (the player then falls back to one chapter per file).
 */
object M4bChapters {
    fun parse(bytes: ByteArray): List<AudioChapter> {
        val moov = findBox(bytes, 0, bytes.size, "moov") ?: return emptyList()
        val udta = findBox(bytes, moov.first, moov.second, "udta") ?: return emptyList()
        val chpl = findBox(bytes, udta.first, udta.second, "chpl") ?: return emptyList()
        var p = chpl.first
        val end = chpl.second
        if (p + 4 > end) return emptyList()
        val version = bytes[p].toInt() and 0xFF
        p += 4
        if (version >= 1) p += 4
        if (p >= end) return emptyList()
        val count = bytes[p].toInt() and 0xFF; p += 1
        val out = mutableListOf<AudioChapter>()
        repeat(count) {
            if (p + 9 > end) return out
            val start100ns = readLong(bytes, p); p += 8
            val len = bytes[p].toInt() and 0xFF; p += 1
            if (p + len > end) return out
            val title = String(bytes, p, len, Charsets.UTF_8); p += len
            out += AudioChapter(start100ns / 10_000, title)
        }
        return out
    }

    /** Content range (start, end) of the first child box named [type] inside [from, to). */
    fun findBox(b: ByteArray, from: Int, to: Int, type: String): Pair<Int, Int>? {
        var p = from
        while (p + 8 <= to) {
            var size = readInt(b, p).toLong() and 0xFFFFFFFFL
            val t = String(b, p + 4, 4, Charsets.ISO_8859_1)
            var header = 8
            if (size == 1L && p + 16 <= to) { size = readLong(b, p + 8); header = 16 }
            else if (size == 0L) size = (to - p).toLong()
            if (size < header || p + size > to) return null
            if (t == type) return (p + header) to (p + size).toInt()
            p += size.toInt()
        }
        return null
    }

    private fun readInt(b: ByteArray, p: Int) = ((b[p].toInt() and 0xFF) shl 24) or ((b[p + 1].toInt() and 0xFF) shl 16) or ((b[p + 2].toInt() and 0xFF) shl 8) or (b[p + 3].toInt() and 0xFF)
    private fun readLong(b: ByteArray, p: Int): Long = ((readInt(b, p).toLong() and 0xFFFFFFFFL) shl 32) or (readInt(b, p + 4).toLong() and 0xFFFFFFFFL)
}

/** Minimal PCM WAV header parsing/writing to merge synthesizeToFile() parts (#95). */
object Wav {
    data class Info(val sampleRate: Int, val channels: Int, val bitsPerSample: Int, val dataOffset: Int, val dataSize: Int)

    fun parse(b: ByteArray): Info? {
        if (b.size < 44 || String(b, 0, 4, Charsets.ISO_8859_1) != "RIFF" || String(b, 8, 4, Charsets.ISO_8859_1) != "WAVE") return null
        var p = 12
        var rate = 0; var ch = 0; var bits = 0
        while (p + 8 <= b.size) {
            val id = String(b, p, 4, Charsets.ISO_8859_1)
            val size = le32(b, p + 4)
            val body = p + 8
            if (id == "fmt " && body + 16 <= b.size) { ch = le16(b, body + 2); rate = le32(b, body + 4); bits = le16(b, body + 14) }
            if (id == "data") {
                val remaining = (b.size - body).toLong()
                val declared = size.toLong() and 0xFFFFFFFFL
                return Info(rate, ch, bits, body, (if (declared == 0L) remaining else minOf(declared, remaining)).toInt())
            }
            p = body + size + (size and 1)
            if (size < 0) return null
        }
        return null
    }

    fun header(sampleRate: Int, channels: Int, bits: Int, dataSize: Int): ByteArray {
        val h = ByteArray(44)
        fun str(o: Int, s: String) = s.toByteArray(Charsets.ISO_8859_1).copyInto(h, o)
        fun i32(o: Int, v: Int) { h[o] = v.toByte(); h[o + 1] = (v shr 8).toByte(); h[o + 2] = (v shr 16).toByte(); h[o + 3] = (v shr 24).toByte() }
        fun i16(o: Int, v: Int) { h[o] = v.toByte(); h[o + 1] = (v shr 8).toByte() }
        str(0, "RIFF"); i32(4, 36 + dataSize); str(8, "WAVE"); str(12, "fmt "); i32(16, 16); i16(20, 1); i16(22, channels)
        i32(24, sampleRate); i32(28, sampleRate * channels * bits / 8); i16(32, channels * bits / 8); i16(34, bits); str(36, "data"); i32(40, dataSize)
        return h
    }

    /** Concatenate WAV parts with the same format; parts with another format or no data are skipped. */
    fun merge(parts: List<ByteArray>): ByteArray? {
        val infos = parts.map { it to parse(it) }.filter { it.second != null && it.second!!.dataSize > 0 }
        if (infos.isEmpty()) return null
        val f = infos.first().second!!
        val same = infos.filter { it.second!!.sampleRate == f.sampleRate && it.second!!.channels == f.channels && it.second!!.bitsPerSample == f.bitsPerSample }
        val total = same.sumOf { it.second!!.dataSize }
        val out = java.io.ByteArrayOutputStream(44 + total)
        out.write(header(f.sampleRate, f.channels, f.bitsPerSample, total))
        same.forEach { (b, i) -> out.write(b, i!!.dataOffset, i.dataSize) }
        return out.toByteArray()
    }

    private fun le32(b: ByteArray, p: Int) = (b[p].toInt() and 0xFF) or ((b[p + 1].toInt() and 0xFF) shl 8) or ((b[p + 2].toInt() and 0xFF) shl 16) or ((b[p + 3].toInt() and 0xFF) shl 24)
    private fun le16(b: ByteArray, p: Int) = (b[p].toInt() and 0xFF) or ((b[p + 1].toInt() and 0xFF) shl 8)
}

/** Natural sort for audiobook file names ("2.mp3" before "10.mp3"). */
object NaturalOrder : Comparator<String> {
    private val chunk = Regex("\\d+|\\D+")
    override fun compare(a: String, b: String): Int {
        val x = chunk.findAll(a.lowercase()).map { it.value }.toList()
        val y = chunk.findAll(b.lowercase()).map { it.value }.toList()
        for (i in 0 until minOf(x.size, y.size)) {
            val p = x[i]; val q = y[i]
            val c = if (p[0].isDigit() && q[0].isDigit()) (p.toBigInteger().compareTo(q.toBigInteger())) else p.compareTo(q)
            if (c != 0) return c
        }
        return x.size - y.size
    }
}

/** "1:02:05" / "4:07" label for durations. */
fun formatDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(java.util.Locale.US, h, m, sec) else "%d:%02d".format(java.util.Locale.US, m, sec)
}
