package app.sutoor.reader.i18n

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.InputStream

/** One spaced-repetition card (#72). Times in epoch days so tests are deterministic. */
data class SrsCard(val word: String, val context: String? = null, val ease: Double = 2.5, val intervalDays: Int = 0, val reps: Int = 0, val lapses: Int = 0, val dueDay: Long = 0)

/** SM-2 (Wozniak 1990) with the usual Anki-style 4 buttons: Again=1, Hard=3, Good=4, Easy=5. */
object Sm2 {
    enum class Grade(val q: Int) { AGAIN(1), HARD(3), GOOD(4), EASY(5) }

    fun review(c: SrsCard, g: Grade, today: Long): SrsCard {
        val q = g.q
        val ease = (c.ease + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02))).coerceAtLeast(1.3)
        if (q < 3) return c.copy(ease = ease, intervalDays = 1, reps = 0, lapses = c.lapses + 1, dueDay = today + 1)
        val reps = c.reps + 1
        var iv = when (reps) { 1 -> 1; 2 -> 6; else -> Math.round(c.intervalDays * ease).toInt() }
        if (g == Grade.HARD) iv = maxOf(1, Math.round(iv * 0.8).toInt())
        if (g == Grade.EASY) iv = Math.round(iv * 1.3).toInt().coerceAtLeast(iv + 1)
        return c.copy(ease = ease, intervalDays = iv, reps = reps, dueDay = today + iv)
    }

    /** Anki import file: tab-separated, one card per line, with the #separator/#html headers Anki ≥2.1.55 understands. */
    fun ankiTsv(cards: List<SrsCard>, definition: (String) -> String?): String = buildString {
        append("#separator:tab\n#html:false\n#columns:Front\tBack\tContext\n")
        cards.forEach { c ->
            fun clean(s: String?) = s.orEmpty().replace('\t', ' ').replace('\n', ' ').trim()
            append(clean(c.word)).append('\t').append(clean(definition(c.word))).append('\t').append(clean(c.context)).append('\n')
        }
    }
}

/** One offline dictionary entry (#69 Arabic monolingual, #70 Arabic⇄English, #81 other languages). */
data class DictEntry(val dict: String, val headword: String, val body: String)

/** A downloadable dictionary pack (catalog only: data packs are published separately with attribution). */
data class DictPack(val id: String, val name: String, val from: String, val to: String, val license: String, val source: String)

object DictCatalog {
    val packs = listOf(
        DictPack("ar-ar", "معجم عربي أحادي (ويكاموس)", "ar", "ar", "CC BY-SA 4.0", "ar.wiktionary.org"),
        DictPack("ar-en", "Arabic ⇄ English (Wiktionary)", "ar", "en", "CC BY-SA 4.0", "en.wiktionary.org (kaikki.org extract)"),
        DictPack("en-ar", "English → Arabic (FreeDict)", "en", "ar", "GPL-2.0+ data, separate download", "freedict.org"),
        DictPack("fr-en", "Français → English (FreeDict)", "fr", "en", "GPL data, separate download", "freedict.org"),
        DictPack("es-en", "Español → English (FreeDict)", "es", "en", "GPL data, separate download", "freedict.org"),
        DictPack("de-en", "Deutsch → English (FreeDict)", "de", "en", "GPL data, separate download", "freedict.org"),
        DictPack("tr-en", "Türkçe → English (Wiktionary)", "tr", "en", "CC BY-SA 4.0", "en.wiktionary.org"),
        DictPack("fa-en", "فارسی → English (Wiktionary)", "fa", "en", "CC BY-SA 4.0", "en.wiktionary.org"),
        DictPack("ur-en", "اردو → English (Wiktionary)", "ur", "en", "CC BY-SA 4.0", "en.wiktionary.org"),
        DictPack("ru-en", "Русский → English (Wiktionary)", "ru", "en", "CC BY-SA 4.0", "en.wiktionary.org"),
    )

    /** Parses a pack/TSV line «headword<TAB>definition» (also accepts StarDict-style tab dumps). */
    fun parseTsvLine(line: String): Pair<String, String>? {
        if (line.isBlank() || line.startsWith("#")) return null
        val i = line.indexOf('\t'); if (i <= 0 || i == line.length - 1) return null
        return line.substring(0, i).trim() to line.substring(i + 1).replace("\\n", "\n").trim()
    }

    /** Lookup keys for a word: exact, search-normalised, and (Arabic) its root, so «يكتبون» finds the «كتب» entry. */
    fun keys(word: String): List<String> {
        val n = ArabicText.normalize(word.trim())
        val out = linkedSetOf(n)
        if (ArabicText.hasArabic(word)) { out += ArabicText.normalize(ArabicMorph.stem(word)); n.removePrefix("ال").let { if (it.length >= 2) out += it } }
        else out += n.trimEnd('s').takeIf { it.length > 2 } ?: n
        return out.filter { it.isNotEmpty() }
    }
}

/**
 * Track C's own database (sutoor_i18n.db — Db.kt is untouched): vocabulary cards (#72) and offline dictionaries in an
 * FTS4 table (#69/#70/#81). Every looked-up word (Db.dict_words, the Dictionary section) becomes a card via [syncCards].
 */
class I18nDb private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "sutoor_i18n.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE srs(word TEXT PRIMARY KEY, context TEXT, ease REAL NOT NULL, interval INTEGER NOT NULL, reps INTEGER NOT NULL, lapses INTEGER NOT NULL, due INTEGER NOT NULL)")
        db.execSQL("CREATE VIRTUAL TABLE dict USING fts4(dict, headword, k, body, tokenize=unicode61)")
        db.execSQL("CREATE TABLE dict_installed(id TEXT PRIMARY KEY, entries INTEGER NOT NULL, installed_at INTEGER NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {}

    // ---- SRS ----
    fun syncCards(words: List<Pair<String, String?>>, today: Long) {
        val db = writableDatabase
        words.forEach { (w, c) -> db.insertWithOnConflict("srs", null, ContentValues().apply { put("word", w); put("context", c); put("ease", 2.5); put("interval", 0); put("reps", 0); put("lapses", 0); put("due", today) }, SQLiteDatabase.CONFLICT_IGNORE) }
    }
    fun due(today: Long, limit: Int = 50): List<SrsCard> = readableDatabase.rawQuery("SELECT word, context, ease, interval, reps, lapses, due FROM srs WHERE due<=? ORDER BY due LIMIT ?", arrayOf(today.toString(), limit.toString())).use { c ->
        buildList { while (c.moveToNext()) add(SrsCard(c.getString(0), c.getString(1), c.getDouble(2), c.getInt(3), c.getInt(4), c.getInt(5), c.getLong(6))) }
    }
    fun all(): List<SrsCard> = due(Long.MAX_VALUE / 2, 100_000)
    fun save(c: SrsCard) { writableDatabase.update("srs", ContentValues().apply { put("ease", c.ease); put("interval", c.intervalDays); put("reps", c.reps); put("lapses", c.lapses); put("due", c.dueDay) }, "word=?", arrayOf(c.word)) }

    // ---- dictionaries ----
    fun importPack(id: String, input: InputStream): Int {
        if (!app.sutoor.reader.integration.Gates.on(app.sutoor.reader.remote.Flags.DICTIONARY)) return 0 // [integrator] Track F kill switch
        val db = writableDatabase; var n = 0
        db.beginTransaction()
        try {
            db.delete("dict", "dict=?", arrayOf(id))
            input.bufferedReader().useLines { lines -> lines.forEach { l -> DictCatalog.parseTsvLine(l)?.let { (h, b) ->
                db.insert("dict", null, ContentValues().apply { put("dict", id); put("headword", h); put("k", DictCatalog.keys(h).joinToString(" ")); put("body", b) }); n++ } } }
            db.insertWithOnConflict("dict_installed", null, ContentValues().apply { put("id", id); put("entries", n); put("installed_at", System.currentTimeMillis()) }, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return n
    }
    fun installed(): Set<String> = readableDatabase.rawQuery("SELECT id FROM dict_installed", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
    fun lookup(word: String, limit: Int = 8): List<DictEntry> {
        if (!app.sutoor.reader.integration.Gates.on(app.sutoor.reader.remote.Flags.DICTIONARY)) return emptyList() // [integrator] Track F kill switch
        val keys = DictCatalog.keys(word).map { it.replace("\"", "") }.filter { it.isNotBlank() }
        if (keys.isEmpty()) return emptyList()
        val q = keys.joinToString(" OR ") { "k:\"$it\"" }
        return readableDatabase.rawQuery("SELECT dict, headword, body FROM dict WHERE dict MATCH ? LIMIT ?", arrayOf(q, limit.toString())).use { c ->
            buildList { while (c.moveToNext()) add(DictEntry(c.getString(0), c.getString(1), c.getString(2))) }
        }
    }

    companion object {
        @Volatile private var inst: I18nDb? = null
        fun of(ctx: Context) = inst ?: synchronized(this) { inst ?: I18nDb(ctx.applicationContext).also { inst = it } }
        fun today(): Long = System.currentTimeMillis() / 86_400_000L
    }
}

/**
 * #74 bilingual parallel reading: aligns two books' chapters (original ↔ translation) by relative position of their
 * cumulative text length — robust to a translation that merges or splits chapters. Returns for each chapter of A
 * the index of the matching chapter of B.
 */
object ParallelAlign {
    fun align(lengthsA: List<Int>, lengthsB: List<Int>): List<Int> {
        if (lengthsA.isEmpty() || lengthsB.isEmpty()) return lengthsA.map { 0 }
        val ta = lengthsA.sum().toDouble().coerceAtLeast(1.0); val tb = lengthsB.sum().toDouble().coerceAtLeast(1.0)
        val midB = ArrayList<Double>(); var acc = 0.0
        lengthsB.forEach { midB += (acc + it / 2.0) / tb; acc += it }
        acc = 0.0
        return lengthsA.map { l -> val mid = (acc + l / 2.0) / ta; acc += l; midB.indices.minBy { kotlin.math.abs(midB[it] - mid) } }
    }
}

/** #73 interlinear glosses: wraps known words in <ruby> so the meaning sits above the line (learners' mode). */
object Interlinear {
    private val wordRx = Regex("[\\p{L}\\p{M}\u0640']+")
    fun ruby(text: String, gloss: (String) -> String?): String = buildString {
        var last = 0
        wordRx.findAll(text).forEach { m ->
            append(esc(text.substring(last, m.range.first)))
            val g = gloss(m.value)?.take(40)
            if (g.isNullOrBlank()) append(esc(m.value)) else append("<ruby>").append(esc(m.value)).append("<rt>").append(esc(g)).append("</rt></ruby>")
            last = m.range.last + 1
        }
        append(esc(text.substring(last)))
    }
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}

/**
 * #71 contextual translation of a selection: the prompt track D's AI client sends (within the plan quota), the
 * religious guard applied, and the on-device fallback (offline dictionary per word, then the system translate
 * intent handled by TextActions).
 */
object ContextTranslate {
    fun prompt(selection: String, paragraph: String?, targetLang: String, bookSubjects: String? = null): String {
        val g = ReligiousGuard.check(selection + " " + paragraph.orEmpty(), bookSubjects)
        return buildString {
            if (g.religious) append(ReligiousGuard.SYSTEM_RULES).append('\n')
            append("Translate the selected text into ").append(java.util.Locale.forLanguageTag(targetLang).getDisplayLanguage(java.util.Locale.ENGLISH))
            append(". Use the surrounding paragraph only to resolve meaning; return only the translation.\n")
            paragraph?.takeIf { it.isNotBlank() }?.let { append("Paragraph: ").append(it.take(1200)).append('\n') }
            append("Selected: ").append(selection.take(800))
        }
    }
}

/** #77 fonts per script: what ships in the APK and what is fetched as an OFL pack on first need (catalog #194). */
object ScriptFonts {
    data class Entry(val script: String, val langs: Set<String>, val ui: String, val reading: List<String>, val lineHeight: Double, val bundled: Boolean)
    val all = listOf(
        Entry("Arab", setOf("ar"), "Cairo", listOf("Noto Naskh Arabic", "Amiri", "Scheherazade New"), 1.8, true),
        Entry("Arab-fa", setOf("fa", "ckb"), "Vazirmatn", listOf("Noto Naskh Arabic", "Vazirmatn"), 1.8, false),
        Entry("Aran", setOf("ur"), "Noto Nastaliq Urdu", listOf("Noto Nastaliq Urdu"), 2.2, false),
        Entry("Hebr", setOf("he", "iw"), "Noto Sans Hebrew", listOf("Frank Ruhl Libre", "Noto Serif Hebrew"), 1.6, false),
        Entry("Deva", setOf("hi"), "Noto Sans Devanagari", listOf("Noto Serif Devanagari"), 1.7, false),
        Entry("Latn", setOf("en", "fr", "es", "de", "pt", "tr", "id", "ms"), "Cairo", listOf("Literata", "Merriweather"), 1.5, true),
        Entry("Cyrl", setOf("ru"), "Noto Sans", listOf("Literata", "Merriweather"), 1.5, true),
        Entry("Hani", setOf("zh", "ja"), "system", listOf("system"), 1.7, true),
    )
    fun forLanguage(lang: String?): Entry = lang?.substringBefore('-')?.lowercase()?.let { l -> all.firstOrNull { l in it.langs } } ?: all.first { it.script == "Latn" }
}
