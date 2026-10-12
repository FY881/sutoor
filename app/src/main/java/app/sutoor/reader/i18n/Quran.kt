package app.sutoor.reader.i18n

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.View
import app.sutoor.reader.R
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** A verse reference: surah 1..114, verses [from]..[to]. */
data class VerseRef(val surah: Int, val from: Int, val to: Int = from) {
    val surahMeta get() = QuranMeta.surahs[surah - 1]
}

/**
 * #66 Quran detection, #67 verse-reference resolver and verbatim Tanzil text, #68 the religious-text guard.
 * The Tanzil Uthmani text (CC BY 3.0, "verbatim copies only") ships unchanged — copyright block included — as
 * assets/quran/tanzil-uthmani.txt.gz (286 KB) and is shown character for character with its attribution.
 */
object Quran {
    // ---------------- #67 references ----------------
    private val nameIndex: Map<String, Int> by lazy {
        val m = HashMap<String, Int>()
        QuranMeta.surahs.forEach { s ->
            val n = ArabicText.normalize(s.name); m[n] = s.index; m[n.removePrefix("ال")] = s.index
            m[s.tname.lowercase().replace(Regex("[^a-z]"), "")] = s.index
        }
        m
    }
    private val refRx = Regex(
        "[(\\[\uFD3F]\\s*(?:(سورة\\s+)?([\u0621-\u064A\u0671\u064B-\u0652 ]{2,24}?)\\s*[:،,]?\\s*(?:الآية\\s*|آية\\s*|الآيات\\s*)?|([A-Za-z\\-' ]{3,24}?)\\s*|)" +
            "(?:(\\d{1,3})\\s*:\\s*)?([0-9\u0660-\u0669\u06F0-\u06F9]{1,3})(?:\\s*[-–]\\s*([0-9\u0660-\u0669\u06F0-\u06F9]{1,3}))?\\s*[)\\]\uFD3E]"
    )

    fun surahByName(name: String): Int? {
        val k = ArabicText.normalize(name.trim().removePrefix("سورة").trim())
        return nameIndex[k] ?: nameIndex[k.removePrefix("ال")] ?: nameIndex[name.lowercase().replace(Regex("[^a-z]"), "")]
    }

    /** All verse references in [text] with their ranges, e.g. «(البقرة: 255)», «[آل عمران، الآية ١٩]», «(2:255)». */
    fun findRefs(text: String): List<Pair<IntRange, VerseRef>> = refRx.findAll(text).mapNotNull { m ->
        val g = m.groupValues
        val su = when {
            g[4].isNotEmpty() -> g[4].toInt()
            g[2].isNotBlank() -> { val k = ArabicText.normalize(g[2].trim()); if (k.length < 3 && g[1].isEmpty()) null else surahByName(g[2]) }
            g[3].isNotBlank() -> surahByName(g[3])
            else -> null
        } ?: return@mapNotNull null
        if (su !in 1..114) return@mapNotNull null
        val ayas = QuranMeta.surahs[su - 1].ayas
        val from = Numerals.parseInt(g[5]) ?: return@mapNotNull null
        if (from !in 1..ayas) return@mapNotNull null
        val to = g[6].takeIf { it.isNotEmpty() }?.let { Numerals.parseInt(it) }?.coerceIn(from, ayas) ?: from
        m.range to VerseRef(su, from, to)
    }.toList()

    fun parseLink(url: String): VerseRef? {
        if (!url.contains(I18nJs.VERSE_HOST)) return null
        val p = url.substringAfter(I18nJs.VERSE_HOST + "/").split('/', '-')
        val s = p.getOrNull(0)?.toIntOrNull() ?: return null; val a = p.getOrNull(1)?.toIntOrNull() ?: return null
        val b = p.getOrNull(2)?.toIntOrNull() ?: a
        return VerseRef(s, a, maxOf(a, b)).takeIf { s in 1..114 && a in 1..QuranMeta.surahs[s - 1].ayas }
    }

    // ---------------- verbatim text ----------------
    @Volatile private var verses: Map<Long, String>? = null
    @Volatile var copyright: String = ""; private set

    fun load(input: InputStream): Map<Long, String> {
        val m = HashMap<Long, String>(6300); val c = StringBuilder()
        GZIPInputStream(input).bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.forEach { l ->
                if (l.startsWith("#")) c.append(l).append('\n')
                else { val a = l.split('|', limit = 3); if (a.size == 3) a[0].toIntOrNull()?.let { s -> a[1].toIntOrNull()?.let { v -> m[s * 1000L + v] = a[2] } } }
            }
        }
        copyright = c.toString(); return m
    }

    fun verses(ctx: Context): Map<Long, String> = verses ?: synchronized(this) { verses ?: load(ctx.assets.open("quran/tanzil-uthmani.txt.gz")).also { verses = it } }

    fun text(ctx: Context, ref: VerseRef): List<Pair<Int, String>> = (ref.from..ref.to).mapNotNull { v -> verses(ctx)[ref.surah * 1000L + v]?.let { v to it } }

    // ---------------- #66 detection ----------------
    /** Heuristic used on any text (TTS/AI guards): ornate brackets, end-of-ayah sign, or Uthmani orthography with dense marks. */
    fun looksQuranic(text: String): Boolean {
        if (text.any { it == '\u06DD' || it == '\uFD3E' || it == '\uFD3F' }) return true
        val letters = text.count { ArabicText.isArabicLetter(it) }
        if (letters < 16) return false
        return text.count { it == '\u0671' } >= 2 && ArabicText.diacriticDensity(text) > 0.55
    }

    /** Stronger check against the verified text: true when [text] (≥ 4 words) occurs verbatim (normalised) in the Quran. */
    fun isVerbatimQuran(ctx: Context, text: String): Boolean {
        val q = ArabicText.normalize(text).replace(Regex("\\s+"), " ").trim()
        if (q.split(' ').size < 4) return false
        return verses(ctx).values.any { ArabicText.normalize(it).replace(Regex("\\s+"), " ").contains(q) }
    }

    // ---------------- #67 in-app verse sheet ----------------
    fun showVerse(ctx: Context, ref: VerseRef) {
        val lang = ctx.resources.configuration.locales[0].language
        val m = ref.surahMeta
        val title = (if (lang == "ar" || lang == "fa" || lang == "ur" || lang == "ckb") m.name else "${m.tname} (${m.name})") +
            " · " + Numerals.format(ref.from, NumeralStyle.AUTO, ctx.resources.configuration.locales[0]) +
            (if (ref.to > ref.from) "–" + Numerals.format(ref.to, NumeralStyle.AUTO, ctx.resources.configuration.locales[0]) else "")
        val body = SpannableStringBuilder()
        text(ctx, ref).forEach { (v, t) -> body.append(t).append(" \u06DD").append(Numerals.apply(v.toString(), NumeralStyle.ARABIC_INDIC)).append(' ') }
        val start = body.length
        body.append("\n\n").append(ctx.getString(R.string.c_verse_source))
        body.setSpan(RelativeSizeSpan(0.7f), start, body.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val dlg = AlertDialog.Builder(ctx).setTitle(title).setMessage(body)
            .setPositiveButton(android.R.string.ok, null)
            .setNeutralButton("tanzil.net") { _, _ -> runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://tanzil.net/#${ref.surah}:${ref.from}"))) } }
            .create()
        dlg.setOnShowListener { dlg.findViewById<android.widget.TextView>(android.R.id.message)?.apply { textSize = 22f; textDirection = View.TEXT_DIRECTION_RTL; setLineSpacing(0f, 1.4f) } }
        dlg.show()
    }

    /** Reader hook: true when [url] was a verse link and has been handled in-app. */
    fun handleLink(ctx: Context, url: String): Boolean { val r = parseLink(url) ?: return false; runCatching { showVerse(ctx, r) }; return true }
}

/**
 * #68 — guardrails for AI on religious text (and #60: auto-diacritics never run on Quran). Track D's AI calls
 * [check] before any request on a selection or chapter and, when [Verdict.religious], prepends [SYSTEM_RULES] and
 * shows R.string.c_religious_notice; [allowAutoDiacritics] is false for Quranic text.
 */
object ReligiousGuard {
    data class Verdict(val religious: Boolean, val quran: Boolean, val reason: String)

    const val SYSTEM_RULES = "The text is religious. Do not interpret, explain rulings, issue fatwas or paraphrase scripture. " +
        "Only quote passages from the provided book text verbatim, cite where they appear, and say explicitly that you are quoting the book. " +
        "Never rewrite, vocalise or translate Quran verses yourself."

    private val markers = listOf("صلى الله عليه وسلم", "ﷺ", "رضي الله عنه", "حدثنا", "أخبرنا", "قال رسول الله", "عليه السلام", "رحمه الله", "تعالى", "سبحانه")
    private val subjects = listOf("فقه", "تفسير", "حديث", "عقيدة", "سيرة", "قرآن", "شريعة", "islam", "quran", "qur'an", "hadith", "tafsir", "fiqh", "bible", "torah", "talmud", "religion")

    fun check(text: String, bookSubjects: String? = null): Verdict {
        if (Quran.looksQuranic(text) || Quran.findRefs(text).isNotEmpty() && text.length < 400) return Verdict(true, Quran.looksQuranic(text), "quran")
        val hits = markers.count { text.contains(it) }
        if (hits >= 2) return Verdict(true, false, "markers")
        val subj = bookSubjects?.lowercase().orEmpty()
        if (subjects.any { subj.contains(it) }) return Verdict(true, false, "subject")
        return Verdict(false, false, "")
    }

    fun allowAutoDiacritics(text: String): Boolean = !Quran.looksQuranic(text)
}
