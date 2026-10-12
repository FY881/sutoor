package app.sutoor.reader.library

import java.text.Collator
import java.util.Locale

/**
 * [track-a] #12 Correct Arabic sorting and search.
 *  - [normalize]: drops tashkeel/tatweel, unifies hamza forms (أ إ آ ٱ → ا, ؤ → و, ئ → ي), ى → ي, ة → ه,
 *    Persian/Urdu letter variants (ک → ك, ی → ي), Arabic-Indic digits → 0-9, lower-cases Latin, collapses spaces.
 *  - [sortKey]: normalised title without the definite article «ال» (and English "the"/"a"/"an"), leading punctuation removed.
 *  - [comparator]: Arabic-alphabet collation (java.text.Collator for "ar", which follows the Unicode/CLDR Arabic order),
 *    Arabic titles before Latin ones, numbers compared by value.
 *  - [matches]: every query word must appear in the text, with or without «ال» / «و» / «ب» / «ل» prefixes.
 */
object ArabicText {

    fun normalize(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when (ch) {
                in '\u064B'..'\u065F', '\u0670', '\u0640', '\u06D6', '\u06D7', '\u06D8', '\u06D9', '\u06DA', '\u06DB', '\u06DC',
                '\u06DF', '\u06E0', '\u06E1', '\u06E2', '\u06E3', '\u06E4', '\u06E7', '\u06E8', '\u06EA', '\u06EB', '\u06EC', '\u06ED',
                '\u200C', '\u200D', '\u200E', '\u200F' -> Unit
                'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ' -> sb.append('ا')
                'ؤ' -> sb.append('و')
                'ئ', 'ى', 'ی', 'ې', 'ي' -> sb.append('ي')
                'ة', 'ۀ', 'ہ', 'ە' -> sb.append('ه')
                'ک', 'ڪ' -> sb.append('ك')
                in '\u0660'..'\u0669' -> sb.append('0' + (ch - '\u0660'))
                in '\u06F0'..'\u06F9' -> sb.append('0' + (ch - '\u06F0'))
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    private val leadingJunk = Regex("^[\\p{P}\\p{S}\\s]+")
    private val latinArticle = Regex("^(the|an|a)\\s+", RegexOption.IGNORE_CASE)

    /** Strips «ال» from the start of a word when what remains is still a word (≥2 letters). */
    fun stripArticle(word: String): String = when {
        word.length > 3 && (word.startsWith("وال") || word.startsWith("بال") || word.startsWith("فال") || word.startsWith("كال")) -> word.substring(3)
        word.length > 3 && word.startsWith("لل") -> word.substring(2)
        word.length > 2 && word.startsWith("ال") && word.length - 2 >= 2 -> word.substring(2)
        else -> word
    }

    fun sortKey(title: String): String {
        val n = normalize(title).replace(leadingJunk, "")
        val noLatin = n.replace(latinArticle, "")
        val first = noLatin.substringBefore(' ')
        return stripArticle(first) + noLatin.substring(first.length)
    }

    private fun isArabicStart(s: String) = s.firstOrNull()?.let { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' } == true

    private val collator: Collator = Collator.getInstance(Locale("ar")).apply { strength = Collator.SECONDARY }

    /** Arabic-script titles before Latin ones when the UI is in an RTL language (default: device locale). */
    @Volatile var arabicFirst: Boolean = Locale.getDefault().language in setOf("ar", "fa", "ur")

    /** Arabic first (or last, see [arabicFirst]), then other scripts; inside a script, collation order with numbers by value. */
    val comparator: Comparator<String> = Comparator { a, b ->
        val ka = sortKey(a); val kb = sortKey(b)
        val ea = ka.isEmpty() || ka[0] == '\uFFFF'; val eb = kb.isEmpty() || kb[0] == '\uFFFF'
        if (ea || eb) return@Comparator if (ea && eb) 0 else if (ea) 1 else -1
        val sa = isArabicStart(ka); val sb = isArabicStart(kb)
        if (sa != sb) return@Comparator if (sa == arabicFirst) -1 else 1
        val da = ka.takeWhile { it.isDigit() }; val db = kb.takeWhile { it.isDigit() }
        if (da.isNotEmpty() && db.isNotEmpty() && da != db) {
            val c = da.trimStart('0').length.compareTo(db.trimStart('0').length).takeIf { it != 0 } ?: da.trimStart('0').compareTo(db.trimStart('0'))
            if (c != 0) return@Comparator c
        }
        synchronized(collator) { collator.compare(ka, kb) }.takeIf { it != 0 } ?: ka.compareTo(kb)
    }

    fun <T> comparatorBy(f: (T) -> String): Comparator<T> = Comparator { x, y -> comparator.compare(f(x), f(y)) }

    /** Words of a normalised string, each also in its «ال»-less form. */
    fun words(s: String): List<String> = normalize(s).split(' ', '-', '_', '.', '،', ',', ':', '؛', ';', '/', '(', ')', '«', '»', '"', '\'')
        .filter { it.isNotEmpty() }

    fun matches(query: String, vararg fields: String?): Boolean {
        val q = words(query); if (q.isEmpty()) return true
        val hay = fields.filterNotNull().joinToString(" ") { normalize(it) }
        val hayWords = words(hay).flatMap { listOf(it, stripArticle(it)) }
        return q.all { w -> val sw = stripArticle(w); hay.contains(w) || hayWords.any { it.startsWith(sw) } }
    }
}
