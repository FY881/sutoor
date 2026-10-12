package app.sutoor.reader.i18n

/**
 * #79 — on-device book language detection without ML Kit (whose terms are not an OSI licence): Unicode script
 * counts first, then letter signatures inside the Arabic script (Persian پ چ ژ گ ی, Urdu ٹ ڈ ڑ ں ے, Sorani ە ڵ ڕ ۆ ێ)
 * and stop-word profiles for Latin/Cyrillic languages. Returns a BCP-47 code or null when unsure.
 * The result picks direction, fonts, hyphenation, TTS voice and dictionary.
 */
object LanguageDetect {
    data class Result(val lang: String, val confidence: Double)

    private val stop = mapOf(
        "en" to setOf("the", "and", "of", "to", "in", "is", "that", "it", "was", "he", "for", "with", "as", "his", "on", "you", "at", "be", "this", "had"),
        "fr" to setOf("le", "la", "les", "de", "des", "et", "est", "un", "une", "que", "qui", "dans", "pour", "pas", "il", "elle", "au", "sur", "ne", "du"),
        "es" to setOf("el", "la", "los", "las", "de", "y", "que", "en", "un", "una", "es", "por", "con", "para", "no", "se", "del", "su", "al", "lo"),
        "de" to setOf("der", "die", "das", "und", "ist", "nicht", "ein", "eine", "zu", "den", "von", "mit", "sich", "auf", "ich", "es", "dem", "auch", "wie", "sie"),
        "pt" to setOf("o", "a", "os", "as", "de", "e", "que", "do", "da", "em", "um", "uma", "para", "com", "não", "se", "na", "no", "por", "mais"),
        "tr" to setOf("ve", "bir", "bu", "da", "de", "için", "ile", "ne", "o", "çok", "gibi", "daha", "ama", "olarak", "kadar", "değil", "ben", "sen", "mi", "var"),
        "id" to setOf("dan", "yang", "di", "ini", "itu", "dengan", "untuk", "tidak", "dari", "dalam", "akan", "pada", "juga", "saya", "ke", "karena", "ada", "bisa", "mereka", "sudah"),
        "ms" to setOf("dan", "yang", "di", "ini", "itu", "dengan", "untuk", "tidak", "dari", "dalam", "akan", "pada", "juga", "saya", "ke", "kerana", "ada", "boleh", "mereka", "sudah"),
        "ru" to setOf("и", "в", "не", "на", "что", "он", "с", "как", "а", "то", "все", "она", "так", "его", "но", "да", "ты", "к", "у", "же"),
    )

    fun detect(text: String): Result? {
        val s = if (text.length > 6000) text.substring(0, 6000) else text
        var arab = 0; var hebr = 0; var deva = 0; var han = 0; var kana = 0; var cyr = 0; var latin = 0
        var fa = 0; var ur = 0; var ckb = 0; var ar = 0
        for (c in s) {
            when (c) {
                in '\u0600'..'\u06FF', in '\u0750'..'\u077F', in '\uFB50'..'\uFDFF', in '\uFE70'..'\uFEFF' -> {
                    if (ArabicText.isArabicLetter(c) || c in '\uFB50'..'\uFEFF') arab++
                    when (c) {
                        'پ', 'چ', 'ژ', 'گ', 'ک', 'ی' -> { fa++ }
                        'ٹ', 'ڈ', 'ڑ', 'ں', 'ے', 'ھ', 'ۓ' -> ur++
                        'ە', 'ڵ', 'ڕ', 'ۆ', 'ێ', 'ڤ' -> ckb++
                        'ة', 'ى', 'ي', 'ك', 'ث', 'ذ', 'ض', 'ظ' -> ar++
                    }
                }
                in '\u0590'..'\u05FF' -> hebr++
                in '\u0900'..'\u097F' -> deva++
                in '\u3040'..'\u30FF' -> kana++
                in '\u4E00'..'\u9FFF', in '\u3400'..'\u4DBF' -> han++
                in '\u0400'..'\u04FF' -> cyr++
                else -> if (c.isLetter() && c.code < 0x250) latin++
            }
        }
        val total = arab + hebr + deva + han + kana + cyr + latin
        if (total < 20) return null
        fun r(l: String, n: Int) = Result(l, n.toDouble() / total)
        val top = listOf("arab" to arab, "hebr" to hebr, "deva" to deva, "cjk" to han + kana, "cyr" to cyr, "latin" to latin).maxBy { it.second }
        return when (top.first) {
            "arab" -> when {
                ckb > 0 && ckb * 3 >= fa && ckb >= ur -> r("ckb", arab)
                ur > 0 && ur * 2 >= fa -> r("ur", arab)
                fa > ar -> r("fa", arab)
                else -> r("ar", arab)
            }
            "hebr" -> r("he", hebr)
            "deva" -> r("hi", deva)
            "cjk" -> if (kana * 10 > han) r("ja", han + kana) else r("zh", han)
            "cyr" -> r("ru", cyr)
            else -> latinLang(s)?.let { (l, score) -> Result(l, score) }
        }
    }

    private fun latinLang(s: String): Pair<String, Double>? {
        val words = Regex("[\\p{L}']+").findAll(s.lowercase()).map { it.value }.take(1500).toList()
        if (words.size < 5) return null
        val scores = stop.filterKeys { it != "ru" }.mapValues { (_, sw) -> words.count { it in sw } }
        var best = scores.maxBy { it.value }
        if (best.value == 0) return null
        // Indonesian vs Malay share most stop words: tie-break on distinctive words.
        if (best.key == "id" || best.key == "ms") {
            val ms = words.count { it in setOf("kerana", "boleh", "awak", "sahaja", "daripada", "baharu") }
            val id = words.count { it in setOf("karena", "bisa", "kamu", "saja", "tidak", "baru", "sangat") }
            best = java.util.AbstractMap.SimpleEntry(if (ms > id) "ms" else "id", best.value)
        }
        return best.key to best.value.toDouble() / words.size
    }

    /** Direction for a language code (feature #76 "auto"). */
    fun isRtl(lang: String?) = lang != null && UiLanguages.isRtlLanguage(lang)

    /** #78 — hyphenation makes sense only for scripts that hyphenate (not Arabic-script, Hebrew, CJK, Thai). */
    fun hyphenates(lang: String?): Boolean = when (lang?.substringBefore('-')?.lowercase()) {
        null, "", "ar", "fa", "ur", "ckb", "ku", "ps", "he", "iw", "yi", "zh", "ja", "ko", "th" -> false
        else -> true
    }
}
