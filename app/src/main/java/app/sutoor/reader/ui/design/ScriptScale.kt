package app.sutoor.reader.ui.design

/**
 * #143 / §3.7 — per-script type ladder: UI font, default reading fonts, line height and base-size delta.
 * Reading fonts other than the bundled Arabic/Latin ones arrive as signed packs (#194, Track F), so the ids
 * below are preferences; the reader falls back to the system font when a pack isn't installed.
 */
data class ScriptType(val script: String, val uiFont: String, val readingFonts: List<String>, val lineHeight: Float, val sizeDeltaSp: Int, val note: String = "")

object ScriptScale {
    val arabic = ScriptType("arab", "Cairo", listOf("naskh", "amiri", "scheherazade"), 1.8f, 1, "Quran text: Amiri Quran")
    val persian = ScriptType("arab-fa", "Vazirmatn", listOf("naskh", "vazirmatn"), 1.8f, 0)
    val urdu = ScriptType("arab-ur", "Noto Nastaliq Urdu", listOf("nastaliq"), 2.2f, 2)
    val kurdish = ScriptType("arab-ckb", "Vazirmatn", listOf("naskh"), 1.8f, 0)
    val hebrew = ScriptType("hebr", "Noto Sans Hebrew", listOf("frank_ruhl", "noto_serif_hebrew"), 1.6f, 0)
    val latin = ScriptType("latn", "Cairo", listOf("literata", "merriweather"), 1.5f, 0)
    val cyrillic = ScriptType("cyrl", "Noto Sans", listOf("literata", "merriweather"), 1.5f, 0)
    val devanagari = ScriptType("deva", "Noto Sans Devanagari", listOf("noto_serif_devanagari"), 1.7f, 1)
    val cjk = ScriptType("cjk", "system", listOf("system"), 1.7f, 0, "vertical writing supported")

    fun forLanguage(lang: String?): ScriptType = when (lang?.lowercase()?.substringBefore('-')?.substringBefore('_')) {
        "ar" -> arabic
        "fa" -> persian
        "ur" -> urdu
        "ckb", "ku" -> kurdish
        "he", "iw", "yi" -> hebrew
        "ru", "uk", "bg", "sr", "kk" -> cyrillic
        "hi", "mr", "ne" -> devanagari
        "zh", "ja", "ko" -> cjk
        else -> latin
    }

    /** Script of a text sample by majority of letters (for books without a language tag). */
    fun forText(sample: String): ScriptType {
        var ar = 0; var he = 0; var cy = 0; var de = 0; var cj = 0; var la = 0; var ur = 0; var fa = 0
        for (ch in sample) {
            when (ch) {
                'ٹ', 'ڈ', 'ڑ', 'ے', 'ں', 'ھ' -> ur++
                'پ', 'چ', 'ژ', 'گ', 'ک', 'ی' -> fa++
            }
            when (Character.UnicodeBlock.of(ch)) {
                Character.UnicodeBlock.ARABIC, Character.UnicodeBlock.ARABIC_PRESENTATION_FORMS_A, Character.UnicodeBlock.ARABIC_PRESENTATION_FORMS_B -> ar++
                Character.UnicodeBlock.HEBREW -> he++
                Character.UnicodeBlock.CYRILLIC -> cy++
                Character.UnicodeBlock.DEVANAGARI -> de++
                Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS, Character.UnicodeBlock.HIRAGANA, Character.UnicodeBlock.KATAKANA, Character.UnicodeBlock.HANGUL_SYLLABLES -> cj++
                else -> if (ch.isLetter()) la++
            }
        }
        val max = maxOf(ar, he, cy, de, cj, la)
        return when {
            max == 0 -> latin
            max == ar -> if (ur * 20 > ar) urdu else if (fa * 20 > ar) persian else arabic
            max == he -> hebrew
            max == cy -> cyrillic
            max == de -> devanagari
            max == cj -> cjk
            else -> latin
        }
    }
}
