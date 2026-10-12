package app.sutoor.reader.ai

import android.content.Context
import app.sutoor.reader.plus.PlusFeature
import app.sutoor.reader.stats.TrackD

/** What the AI sheet shows: text (Markdown-ish), cited pages, whether it came from the on-device fallback, and why. */
data class AiOutcome(
    val text: String,
    val pages: List<Int> = emptyList(),
    val offline: Boolean = false,
    val refused: AiResult.Reason? = null,
    val error: String? = null,
    val cards: List<Card> = emptyList(),
) {
    val ok get() = refused == null && error == null
}

/**
 * The AI pack (#99–#107) on top of [AiClient] and [BookText]. Every task:
 *  1. pre-flight gate (AI master switch #106, reading mode, Quran guard, Plus feature);
 *  2. on-device retrieval so ONLY the cited snippets leave the phone (#101);
 *  3. network call through the proxy stub or the user's own key (quota counted only on success);
 *  4. offline fallback (#107) when offline / quota spent / no provider: TextRank summary, BM25 passages,
 *     key-word-in-context mentions, cloze cards — always labelled as on-device.
 */
class AiEngine(private val context: Context, private val text: BookText?, private val arabicUi: Boolean) {
    val client = AiClient(context)
    private val prefs = TrackD.prefs(context)
    private fun sys() = Prompts.system(arabicUi, prefs.aiDialect)
    private fun pg(n: Int) = if (arabicUi) "[ص $n]" else "[p.$n]"

    private fun fallbackable(r: AiResult): Boolean = r is AiResult.Failed ||
        (r is AiResult.Refused && r.reason in setOf(AiResult.Reason.OFFLINE, AiResult.Reason.QUOTA, AiResult.Reason.NO_PROVIDER, AiResult.Reason.PROXY_NOT_DEPLOYED))

    private fun refusedOutcome(r: AiResult.Refused) = AiOutcome("", refused = r.reason)

    /** #99 explain / simplify the selection (free: 3/day, honest counter). No offline equivalent → hand-off text. */
    suspend fun explain(selection: String, progression: Double, simplify: Boolean): AiOutcome {
        val task = if (simplify) AiTask.SIMPLIFY else AiTask.EXPLAIN
        client.gate(task, selection)?.let { return refusedOutcome(it) }
        val ctx = runCatching { text?.around(progression) }.getOrNull()
        return when (val r = client.complete(task, sys(), Prompts.explain(selection, ctx, simplify), 400)) {
            is AiResult.Ok -> AiOutcome(r.text)
            is AiResult.Refused -> AiOutcome("", refused = r.reason)
            is AiResult.Failed -> AiOutcome("", error = r.message)
        }
    }

    /** Translation of the selection; offline → the caller hands the text to an installed translator app. */
    suspend fun translate(selection: String, target: String): AiOutcome {
        client.gate(AiTask.TRANSLATE, selection)?.let { return refusedOutcome(it) }
        return when (val r = client.complete(AiTask.TRANSLATE, sys(), Prompts.translate(selection, target), 600)) {
            is AiResult.Ok -> AiOutcome(r.text)
            is AiResult.Refused -> AiOutcome("", refused = r.reason)
            is AiResult.Failed -> AiOutcome("", error = r.message)
        }
    }

    /** #100 chapter summary; every bullet cites its sentences → pages. Offline: TextRank (#107). */
    suspend fun summary(chapterHref: String): AiOutcome {
        val units = text?.chapter(chapterHref).orEmpty()
        val sentences = TextRankSummarizer.sentences(units)
        val joined = sentences.joinToString(" ") { it.text }
        client.gate(AiTask.SUMMARY, joined, PlusFeature.AI_SUMMARY)?.let { if (it.reason != AiResult.Reason.PLUS_ONLY) return refusedOutcome(it) else return offlineSummary(sentences, it.reason) }
        if (sentences.isEmpty()) return AiOutcome("", error = "empty")
        val picked = if (sentences.size > 60) TextRankSummarizer.summarize(sentences, 60) else sentences
        val r = client.complete(AiTask.SUMMARY, sys(), Prompts.summary(picked), 700)
        return when {
            r is AiResult.Ok -> AiOutcome(r.text, Citations.pages(r.text, picked.map { it.position }, emptyList()))
            fallbackable(r) -> offlineSummary(sentences, (r as? AiResult.Refused)?.reason)
            else -> AiOutcome("", refused = (r as AiResult.Refused).reason)
        }
    }

    private fun offlineSummary(sentences: List<Sentence>, why: AiResult.Reason?): AiOutcome {
        val top = TextRankSummarizer.summarize(sentences, 6)
        if (top.isEmpty()) return AiOutcome("", refused = why ?: AiResult.Reason.OFFLINE)
        return AiOutcome(top.joinToString("\n") { "• ${it.text} ${pg(it.position)}" }, top.map { it.position }.distinct(), offline = true, refused = null)
    }

    /** #101 ask the book: BM25 on the device, only the top excerpts are sent. Spoiler-free by default. */
    suspend fun ask(question: String, readUpTo: Double, spoilerFree: Boolean): AiOutcome {
        val idx = text?.index() ?: return AiOutcome("", error = "empty")
        val hits = idx.search(question, 5, if (spoilerFree) readUpTo else 1.0).map { it.first }
        client.gate(AiTask.ASK, question, PlusFeature.AI_ASK_BOOK)?.let { if (it.reason != AiResult.Reason.PLUS_ONLY) return refusedOutcome(it) else return passages(hits, it.reason) }
        if (hits.isEmpty()) return AiOutcome("", error = "nohits")
        val r = client.complete(AiTask.ASK, sys(), Prompts.ask(question, hits), 600)
        return when {
            r is AiResult.Ok -> AiOutcome(r.text, Citations.pages(r.text, emptyList(), hits.map { it.position }).ifEmpty { hits.map { it.position } })
            fallbackable(r) -> passages(hits, (r as? AiResult.Refused)?.reason)
            else -> AiOutcome("", refused = (r as AiResult.Refused).reason)
        }
    }

    private fun passages(hits: List<Chunk>, why: AiResult.Reason?): AiOutcome =
        if (hits.isEmpty()) AiOutcome("", refused = why ?: AiResult.Reason.OFFLINE)
        else AiOutcome(hits.take(3).joinToString("\n\n") { "«${it.text.take(320)}…» ${pg(it.position)}" }, hits.map { it.position }, offline = true)

    /** #102 "who is this?" from the pages already read only. Offline: mentions in context. */
    suspend fun who(term: String, readUpTo: Double): AiOutcome {
        val read = text?.upTo(readUpTo).orEmpty()
        val mentions = Mentions.find(term, read, readUpTo, 5)
        val chunks = Bm25(Chunker.chunk(read)).search(term, 4, readUpTo).map { it.first }
        client.gate(AiTask.WHO, term, PlusFeature.AI_WHO_IS)?.let { if (it.reason != AiResult.Reason.PLUS_ONLY) return refusedOutcome(it) else return mentionsOutcome(mentions, it.reason) }
        if (chunks.isEmpty()) return mentionsOutcome(mentions, null)
        val r = client.complete(AiTask.WHO, sys(), Prompts.who(term, chunks), 300)
        return when {
            r is AiResult.Ok -> AiOutcome(r.text, chunks.map { it.position })
            fallbackable(r) -> mentionsOutcome(mentions, (r as? AiResult.Refused)?.reason)
            else -> AiOutcome("", refused = (r as AiResult.Refused).reason)
        }
    }

    private fun mentionsOutcome(m: List<Pair<String, Int>>, why: AiResult.Reason?) =
        if (m.isEmpty()) AiOutcome("", refused = why ?: AiResult.Reason.OFFLINE, error = if (why == null) "nohits" else null)
        else AiOutcome(m.joinToString("\n\n") { "${it.first} ${pg(it.second)}" }, m.map { it.second }, offline = true)

    /** #103 quiz / flashcards from the user's quotes. Offline: cloze cards. */
    suspend fun quiz(quotes: List<String>): AiOutcome {
        if (quotes.isEmpty()) return AiOutcome("", error = "noquotes")
        client.gate(AiTask.QUIZ, quotes.joinToString(" "), PlusFeature.AI_QUIZ)?.let { if (it.reason != AiResult.Reason.PLUS_ONLY) return refusedOutcome(it) else return clozeOutcome(quotes, it.reason) }
        val r = client.complete(AiTask.QUIZ, sys(), Prompts.quiz(quotes), 700)
        return when {
            r is AiResult.Ok -> Cards.parse(r.text).let { c -> if (c.isEmpty()) AiOutcome(r.text) else AiOutcome("", cards = c) }
            fallbackable(r) -> clozeOutcome(quotes, (r as? AiResult.Refused)?.reason)
            else -> AiOutcome("", refused = (r as AiResult.Refused).reason)
        }
    }

    private fun clozeOutcome(q: List<String>, why: AiResult.Reason?) = Cards.cloze(q).let { c ->
        if (c.isEmpty()) AiOutcome("", refused = why ?: AiResult.Reason.OFFLINE) else AiOutcome("", offline = true, cards = c)
    }

    /** #104 "previously in the book…" — recap of the last pages before [progression]. */
    suspend fun previously(progression: Double): AiOutcome {
        val units = text?.upTo(progression).orEmpty().takeLast(40)
        val sentences = TextRankSummarizer.sentences(units)
        client.gate(AiTask.PREVIOUSLY, sentences.joinToString(" ") { it.text }, PlusFeature.AI_PREVIOUSLY)?.let { if (it.reason != AiResult.Reason.PLUS_ONLY) return refusedOutcome(it) else return offlineSummary(sentences, it.reason) }
        if (sentences.isEmpty()) return AiOutcome("", error = "empty")
        val r = client.complete(AiTask.PREVIOUSLY, sys(), Prompts.previously(sentences.takeLast(30)), 350)
        return when {
            r is AiResult.Ok -> AiOutcome(r.text)
            fallbackable(r) -> offlineSummary(sentences, (r as? AiResult.Refused)?.reason)
            else -> AiOutcome("", refused = (r as AiResult.Refused).reason)
        }
    }

    /** #105 study outline: chapters + quotes as Markdown (free); one AI line per chapter for Plus when online. */
    suspend fun outline(title: String, author: String?, chapters: List<Pair<String, String>>, quotes: List<Outline.Quote>, pageWord: String): String {
        val lines = HashMap<String, String>()
        if (client.gate(AiTask.OUTLINE, title, PlusFeature.AI_OUTLINE) == null && client.configured()) {
            for ((t, href) in chapters.take(30)) {
                val sample = text?.chapter(href).orEmpty().joinToString(" ") { it.text }.take(1500)
                if (sample.isBlank()) continue
                val r = client.complete(AiTask.OUTLINE, sys(), Prompts.outlineLine(t, sample), 60)
                if (r is AiResult.Ok) lines[t] = r.text.lines().first().trim() else break
            }
        }
        return Outline.markdown(title, author, chapters.map { it.first }, quotes, lines, pageWord)
    }
}
