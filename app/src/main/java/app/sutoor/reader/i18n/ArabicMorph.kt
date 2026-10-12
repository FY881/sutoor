package app.sutoor.reader.i18n

/**
 * #56 morphological search and #64 root & pattern: a light ISRI stemmer (Taghva, Elkhoury & Coombs 2005 — the
 * algorithm, re-implemented here; no external code or data) that reduces «الكتاب، يكتبون، كتابه» to «كتب», plus a
 * pattern finder that maps a word onto the ف-ع-ل template («مكتوب» → «مفعول»).
 */
object ArabicMorph {
    private val p3 = listOf("كال", "بال", "ولل", "وال")
    private val p2 = listOf("ال", "لل")
    private val p1 = listOf('ل', 'ب', 'ف', 'س', 'و', 'ي', 'ت', 'ن', 'ا')
    private val s3 = listOf("تمل", "همل", "تان", "تين", "كمل")
    private val s2 = listOf("ون", "ات", "ان", "ين", "تن", "كم", "هن", "نا", "يا", "ها", "تم", "كن", "ني", "وا", "ما", "هم")
    private val s1 = listOf('ة', 'ه', 'ي', 'ك', 'ت', 'ا', 'ن')
    private val pr53 = listOf(setOf('ا', 'ت'), setOf('ا', 'ي', 'و'), setOf('ا', 'ت', 'م'), setOf('م', 'ي', 'ت'), setOf('م', 'ت'), setOf('ا', 'و'), setOf('ا', 'م'))
    private val stop = setOf("من", "في", "على", "الى", "إلى", "عن", "ان", "أن", "إن", "ما", "لا", "هو", "هي", "هذا", "هذه", "ذلك", "التي", "الذي", "كان", "قد", "ثم", "او", "أو", "مع").map { it.replace('ى', 'ي') }.toSet()

    /** Removes marks and tatweel, unifies initial hamza-alef forms; keeps ة/ى (they matter to the stemmer). */
    private fun prep(w: String): String {
        val b = StringBuilder(); for (c in w) if (!ArabicText.isMark(c) && c != ArabicText.TATWEEL && ArabicText.isArabicLetter(c)) b.append(c)
        if (b.isNotEmpty() && b[0] in "أإآ") b.setCharAt(0, 'ا')
        return b.toString().replace('ى', 'ي')
    }

    fun stem(word: String): String {
        var t = prep(word)
        if (t.length < 3 || t in stop) return t
        t = pre32(t); t = suf32(t)
        if (t.length >= 4 && t.startsWith("وو")) t = t.substring(1)
        t = when (t.length) {
            4 -> w4(t)
            5 -> end5(w53(t))
            6 -> end6(w6(t))
            7 -> { var x = suf1(t); if (x.length == 7) x = pre1(x); if (x.length == 6) end6(w6(x)) else x }
            else -> t
        }
        return t
    }

    private fun pre32(t: String): String {
        if (t.length >= 6) p3.firstOrNull { t.startsWith(it) }?.let { return t.substring(3) }
        if (t.length >= 5) p2.firstOrNull { t.startsWith(it) }?.let { return t.substring(2) }
        return t
    }
    private fun suf32(t: String): String {
        if (t.length >= 6) s3.firstOrNull { t.endsWith(it) }?.let { return t.dropLast(3) }
        if (t.length >= 5) s2.firstOrNull { t.endsWith(it) }?.let { return t.dropLast(2) }
        return t
    }
    private fun suf1(t: String) = if (t.isNotEmpty() && t.last() in s1) t.dropLast(1) else t
    private fun pre1(t: String) = if (t.isNotEmpty() && t.first() in p1) t.substring(1) else t

    private fun w4(t: String): String = when {
        t[0] == 'م' -> t.substring(1)
        t[1] == 'ا' -> "" + t[0] + t.substring(2)
        t[2] in "اوي" -> t.substring(0, 2) + t[3]
        t[3] == 'ة' -> t.dropLast(1)
        else -> { val x = suf1(t); if (x.length == 4) pre1(x) else x }
    }

    private fun w53(t: String): String = when {
        t[2] in pr53[0] && t[0] == 'ا' -> "" + t[1] + t.substring(3)
        t[3] in pr53[1] && t[0] == 'م' -> t.substring(1, 3) + t[4]
        t[0] in pr53[2] && t[4] == 'ة' -> t.substring(1, 4)
        t[0] in pr53[3] && t[2] == 'ت' -> "" + t[1] + t.substring(3)
        t[0] in pr53[4] && t[2] == 'ا' -> "" + t[1] + t.substring(3)
        t[2] in pr53[5] && t[4] == 'ة' -> t.substring(0, 2) + t[3]
        t[0] in pr53[6] && t[1] == 'ن' -> t.substring(2)
        t[3] == 'ا' && t[0] == 'ا' -> t.substring(1, 3) + t[4]
        t[4] == 'ن' && t[3] == 'ا' -> t.substring(0, 3)
        t[3] == 'ي' && t[0] == 'ت' -> t.substring(1, 3) + t[4]
        t[3] == 'و' && t[1] == 'ا' -> "" + t[0] + t[2] + t[4]
        t[2] == 'ا' && t[1] == 'و' -> "" + t[0] + t.substring(3)
        t[3] == 'ئ' && t[2] == 'ا' -> t.substring(0, 2) + t[4]
        t[4] == 'ة' && t[1] == 'ا' -> "" + t[0] + t.substring(2, 4)
        t[4] == 'ي' && t[2] == 'ا' -> t.substring(0, 2) + t[3]
        else -> { val x = suf1(t); if (x.length == 5) pre1(x) else x }
    }
    private fun w54(t: String): String = when {
        t[0] in pr53[2] -> t.substring(1)
        t[4] == 'ة' -> t.substring(0, 4)
        t[2] == 'ا' -> t.substring(0, 2) + t.substring(3)
        else -> t
    }
    private fun end5(t: String) = when (t.length) { 4 -> w4(t); 5 -> w54(t); else -> t }

    private fun w6(t: String): String = when {
        t.startsWith("است") || t.startsWith("مست") -> t.substring(3)
        t[0] == 'م' && t[3] == 'ا' && t[5] == 'ة' -> t.substring(1, 3) + t[4]
        t[0] == 'ا' && t[2] == 'ت' && t[4] == 'ا' -> "" + t[1] + t[3] + t[5]
        t[0] == 'ا' && t[3] == 'و' && t[2] == t[4] -> "" + t[1] + t.substring(4)
        t[0] == 'ت' && t[2] == 'ا' && t[4] == 'ي' -> "" + t[1] + t[3] + t[5]
        else -> { val x = suf1(t); if (x.length == 6) pre1(x) else x }
    }
    private fun w64(t: String): String = when {
        t[0] == 'ا' && t[4] == 'ا' -> t.substring(1, 4) + t[5]
        t.startsWith("مت") -> t.substring(2)
        else -> t
    }
    private fun end6(t: String) = when (t.length) { 5 -> end5(w53(t)); 6 -> w64(t); else -> t }

    private val wordRx = Regex("[\\p{L}\\p{M}\u0640]+")

    /** #56 — ranges of every word in [text] whose stem equals the stem of [query] (falls back to normalised equality). */
    fun findByRoot(text: String, query: String): List<IntRange> {
        val q = query.trim(); if (q.isEmpty() || !ArabicText.hasArabic(q)) return ArabicText.find(text, q)
        val qs = ArabicText.normalize(stem(q))
        return wordRx.findAll(text).filter { ArabicText.hasArabic(it.value) && ArabicText.normalize(stem(it.value)) == qs }.map { it.range }.toList()
    }

    /** #64 — tri-literal root (null when the stem is not 3 letters). */
    fun root(word: String): String? = stem(word).takeIf { it.length == 3 }

    /** #64 — pattern (wazn) of [word] given its root: root letters become ف ع ل in order, the rest is kept. */
    fun pattern(word: String, root: String? = root(word)): String? {
        root ?: return null
        val w = prep(word).let { if (it.startsWith("ال") && it.length > 4) it.substring(2) else it }
        val out = StringBuilder(); var r = 0; val tpl = "فعل"
        for (c in w) { if (r < 3 && ArabicText.foldChar(c) == ArabicText.foldChar(root[r])) { out.append(tpl[r]); r++ } else out.append(c) }
        return if (r == 3) out.toString() else null
    }

    /** #64 — distinct words in [text] sharing [word]'s root (the «sibling words» list), most frequent first. */
    fun siblings(text: String, word: String, limit: Int = 12): List<String> {
        val r = root(word) ?: return emptyList()
        val self = prep(word)
        return wordRx.findAll(text).map { it.value }.filter { ArabicText.hasArabic(it) && prep(it) != self && root(it) == r }
            .groupingBy { ArabicText.stripDiacritics(it) }.eachCount().entries.sortedByDescending { it.value }.take(limit).map { it.key }
    }
}
