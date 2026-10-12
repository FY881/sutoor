package app.sutoor.reader.i18n

/**
 * Arabic-script text tools (#57 search/highlight insensitive to diacritics and hamza forms, #58 show/hide diacritics,
 * #59 light diacritics). Also covers Persian/Urdu/Sorani letters (ک ی ە ڵ ڕ ۆ ێ) and Hebrew niqqud so the same
 * search and "hide marks" work for every right-to-left UI language.
 */
object ArabicText {
    const val TATWEEL = '\u0640'
    const val SHADDA = '\u0651'
    const val DAMMA = '\u064F'

    /** Harakat, tanwin, shadda, sukun, superscript alef, Quranic annotation marks, Hebrew niqqud/cantillation. */
    fun isMark(c: Char): Boolean = c in '\u064B'..'\u065F' || c == '\u0670' || c in '\u06D6'..'\u06DC' || c in '\u06DF'..'\u06E4' ||
        c in '\u06E7'..'\u06E8' || c in '\u06EA'..'\u06ED' || c in '\u08D3'..'\u08FF' || c in '\u0591'..'\u05BD' || c == '\u05BF' ||
        c in '\u05C1'..'\u05C2' || c in '\u05C4'..'\u05C5' || c == '\u05C7'

    fun isArabicLetter(c: Char): Boolean = c in '\u0620'..'\u064A' || c in '\u0671'..'\u06D3' || c == '\u06D5' || c in '\u0750'..'\u077F'

    fun hasArabic(s: CharSequence): Boolean = s.any { isArabicLetter(it) }

    /** One letter → its search-folded form ('' when it is ignored). */
    fun foldChar(c: Char): String = when {
        isMark(c) || c == TATWEEL || c == '\u200C' || c == '\u200D' || c == '\u200F' || c == '\u200E' -> ""
        else -> when (c) {
            'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ', 'ٵ' -> "ا"
            'ى', 'ی', 'ې', 'ۍ', 'ێ', 'ئ' -> "ي"
            'ة', 'ە', 'ۀ', 'ہ', 'ھ', 'ۃ' -> "ه"
            'ؤ', 'ۆ', 'ۇ', 'ۉ', 'ۊ', 'ۋ', 'ۏ' -> "و"
            'ک', 'ڪ' -> "ك"
            'ڵ' -> "ل"; 'ڕ' -> "ر"; 'ء' -> ""
            '٠', '۰' -> "0"; '١', '۱' -> "1"; '٢', '۲' -> "2"; '٣', '۳' -> "3"; '٤', '۴' -> "4"
            '٥', '۵' -> "5"; '٦', '۶' -> "6"; '٧', '۷' -> "7"; '٨', '۸' -> "8"; '٩', '۹' -> "9"
            else -> c.lowercaseChar().toString()
        }
    }

    /** Search-normalised text: no diacritics/tatweel, hamza seats and alef forms unified, ى=ي, ة=ه, digits Latin, lowercase. */
    fun normalize(s: CharSequence): String { val sb = StringBuilder(s.length); for (c in s) sb.append(foldChar(c)); return sb.toString() }

    /** Normalised text plus, for each normalised char, the index of the source char it came from (for highlighting the original). */
    fun normalizeWithMap(s: CharSequence): Pair<String, IntArray> {
        val sb = StringBuilder(s.length); val map = IntArray(s.length + 1); var n = 0
        for (i in s.indices) { val f = foldChar(s[i]); for (ch in f) { sb.append(ch); if (n < map.size) map[n] = i; n++ } }
        return sb.toString() to map.copyOf(n)
    }

    /**
     * Finds [query] in [text] ignoring diacritics, tatweel and hamza/alef/ya/ta-marbuta differences.
     * Returns ranges in the ORIGINAL text (start inclusive, end exclusive, marks after the last letter included) so the
     * highlight sits on the text exactly as printed.
     */
    fun find(text: CharSequence, query: String): List<IntRange> {
        val q = normalize(query).trim(); if (q.isEmpty()) return emptyList()
        val (norm, map) = normalizeWithMap(text)
        val out = ArrayList<IntRange>(); var from = 0
        while (true) {
            val i = norm.indexOf(q, from); if (i < 0) break
            val start = map[i]; var end = map[i + q.length - 1] + 1
            while (end < text.length && (isMark(text[end]) || text[end] == TATWEEL)) end++
            out += start until end; from = i + q.length
        }
        return out
    }

    /** #57 — substring test that ignores diacritics, tatweel, hamza/alef/ya/ta-marbuta forms, digit system and case. */
    fun contains(haystack: CharSequence?, needle: String): Boolean {
        if (haystack == null) return false
        val n = normalize(needle).trim(); return n.isEmpty() || normalize(haystack).contains(n)
    }

    /** #58 — text with every diacritic removed (display only; the file is never modified). */
    fun stripDiacritics(s: String): String = buildString(s.length) { for (c in s) if (!isMark(c)) append(c) }

    /**
     * #59 — light diacritics: keeps shadda, tanwin and the damma on a word's first letter (the passive-voice marker,
     * «كُتِب» → «كُتب»), which together remove most real ambiguity; drops the rest.
     */
    fun lightDiacritics(s: String): String {
        val sb = StringBuilder(s.length); var lettersInWord = 0
        for (c in s) {
            when {
                isArabicLetter(c) -> { lettersInWord++; sb.append(c) }
                isMark(c) -> if (c == SHADDA || c in '\u064B'..'\u064D' || (c == DAMMA && lettersInWord == 1)) sb.append(c)
                else -> { if (c != TATWEEL) lettersInWord = 0; sb.append(c) }
            }
        }
        return sb.toString()
    }

    fun applyDiacritics(s: String, mode: DiacriticsMode): String = when (mode) { DiacriticsMode.SHOW -> s; DiacriticsMode.HIDE -> stripDiacritics(s); DiacriticsMode.LIGHT -> lightDiacritics(s) }

    /** Share of Arabic letters carrying a mark — a fully vocalised text (Quran, poetry, children's books) scores > 0.5. */
    fun diacriticDensity(s: CharSequence): Double {
        var letters = 0; var marked = 0; var prevLetter = false
        for (c in s) { if (isArabicLetter(c)) { letters++; prevLetter = true } else if (isMark(c) && prevLetter) { marked++; prevLetter = false } else if (!isMark(c)) prevLetter = false }
        return if (letters == 0) 0.0 else marked.toDouble() / letters
    }
}
