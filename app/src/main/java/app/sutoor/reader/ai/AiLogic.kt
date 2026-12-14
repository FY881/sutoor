package app.sutoor.reader.ai

import app.sutoor.reader.tts.ArabicText
import kotlin.math.ln
import kotlin.math.max

/*
 * Pure AI-side logic (no Android types) — JVM unit-tested in TrackDAiTest.
 * On-device chunking + BM25 retrieval (#101/#102), TextRank extractive summary (#100/#104/#107 offline),
 * Quran/religious guardrails (#99–#105, E19), honest daily quota (#99), prompts, cloze cards (#103), outline (#105).
 */

/** A piece of the book's text with where it is (progression 0..1, position = page, href = resource/chapter). */
data class TextUnit(val text: String, val progression: Double, val position: Int, val href: String, val chapter: String? = null)

data class Chunk(val id: Int, val text: String, val progression: Double, val position: Int, val href: String, val chapter: String?)

object Chunker {
    /** Groups units into ~[size]-char chunks without crossing chapters (href). */
    fun chunk(units: List<TextUnit>, size: Int = 700): List<Chunk> {
        val out = mutableListOf<Chunk>()
        val sb = StringBuilder()
        var first: TextUnit? = null
        fun flush() {
            val f = first ?: return
            val t = sb.toString().trim()
            if (t.isNotEmpty()) out += Chunk(out.size, t, f.progression, f.position, f.href, f.chapter)
            sb.setLength(0); first = null
        }
        for (u in units) {
            if (u.text.isBlank()) continue
            if (first != null && (first!!.href != u.href || sb.length + u.text.length > size * 1.4)) flush()
            if (first == null) first = u
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(u.text.trim())
            if (sb.length >= size) flush()
        }
        flush()
        return out
    }
}

object Tokens {
    private val word = Regex("[\\p{L}\\p{N}]+")
    private val prefixes = listOf("وال", "فال", "بال", "كال", "لل", "ال")
    private val stop = setOf(
        "في", "من", "على", "الى", "إلى", "عن", "ان", "أن", "إن", "او", "أو", "ما", "لا", "لم", "لن", "هو", "هي", "هم", "ذلك", "هذا", "هذه",
        "التي", "الذي", "الذين", "كان", "كانت", "قد", "ثم", "كل", "بين", "مع", "عند", "حتى", "اذا", "إذا", "به", "بها", "له", "لها", "وقد", "و",
        "the", "a", "an", "of", "to", "in", "and", "or", "is", "are", "was", "were", "it", "that", "this", "for", "on", "with", "as", "by", "be", "at", "from",
    ).map { ArabicText.normalize(it) }.toSet()

    /** Normalised content tokens: tashkeel-insensitive, «ال» and clitic «و/ف/ب/ك/ل+ال» removed, stop words dropped. */
    fun of(text: String): List<String> = word.findAll(ArabicText.normalize(text)).map { light(it.value) }.filter { it.length > 1 && it !in stop }.toList()

    fun light(w: String): String {
        for (p in prefixes) if (w.length > p.length + 2 && w.startsWith(p)) return w.substring(p.length)
        if (w.length > 4 && (w.startsWith("و") || w.startsWith("ف")) && ArabicText.isArabicLetter(w[1])) return light(w.substring(1))
        return w
    }
}

/** BM25 over chunks (k1 1.4, b 0.75) — the on-device "ask the book" index; only the top chunks ever leave the phone. */
class Bm25(private val chunks: List<Chunk>) {
    private val docs = chunks.map { Tokens.of(it.text) }
    private val avg = if (docs.isEmpty()) 1.0 else docs.sumOf { it.size }.toDouble() / docs.size
    private val df = HashMap<String, Int>().also { m -> docs.forEach { d -> d.toSet().forEach { t -> m[t] = (m[t] ?: 0) + 1 } } }
    private val tf = docs.map { d -> d.groupingBy { it }.eachCount() }

    fun search(query: String, k: Int = 5, maxProgression: Double = 1.0): List<Pair<Chunk, Double>> {
        val q = Tokens.of(query).distinct()
        if (q.isEmpty()) return emptyList()
        val n = chunks.size.toDouble()
        return chunks.indices.asSequence()
            .filter { chunks[it].progression <= maxProgression + 1e-9 }
            .map { i ->
                val len = docs[i].size.toDouble()
                var s = 0.0
                for (t in q) {
                    val f = tf[i][t] ?: continue
                    val idf = ln(1 + (n - (df[t] ?: 0) + 0.5) / ((df[t] ?: 0) + 0.5))
                    s += idf * (f * 2.4) / (f + 1.4 * (1 - 0.75 + 0.75 * len / avg))
                }
                chunks[i] to s
            }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(k).toList()
    }
}

/** A sentence with its page, used by extractive summaries so each line can cite its page (#100). */
data class Sentence(val text: String, val position: Int, val progression: Double)

object TextRankSummarizer {
    private val splitter = Regex("(?<=[.!?؟۔…])\\s+|\\n+")

    fun sentences(units: List<TextUnit>): List<Sentence> = units.flatMap { u ->
        u.text.split(splitter).map { it.trim() }.filter { it.length in 25..400 }.map { Sentence(it, u.position, u.progression) }
    }

    /** Top [n] sentences by TextRank (cosine over normalised tokens), returned in reading order. */
    fun summarize(sentences: List<Sentence>, n: Int = 5): List<Sentence> {
        if (sentences.size <= n) return sentences
        val cap = sentences.take(400)
        val toks = cap.map { Tokens.of(it.text).groupingBy { t -> t }.eachCount() }
        val norms = toks.map { m -> kotlin.math.sqrt(m.values.sumOf { (it * it).toDouble() }) }
        val size = cap.size
        val w = Array(size) { DoubleArray(size) }
        for (i in 0 until size) for (j in i + 1 until size) {
            if (norms[i] == 0.0 || norms[j] == 0.0) continue
            var dot = 0.0
            val (a, b) = if (toks[i].size < toks[j].size) toks[i] to toks[j] else toks[j] to toks[i]
            for ((t, c) in a) b[t]?.let { dot += c * it }
            val sim = dot / (norms[i] * norms[j])
            w[i][j] = sim; w[j][i] = sim
        }
        val out = DoubleArray(size) { w[it].sum() }
        var score = DoubleArray(size) { 1.0 }
        repeat(30) {
            val next = DoubleArray(size)
            for (i in 0 until size) {
                var s = 0.0
                for (j in 0 until size) if (w[j][i] > 0 && out[j] > 0) s += w[j][i] / out[j] * score[j]
                next[i] = 0.15 + 0.85 * s
            }
            score = next
        }
        // slight lead bias so the opening of a chapter is preferred on ties
        val ranked = (0 until size).sortedByDescending { score[it] + (if (it < 3) 0.05 else 0.0) }.take(n).sorted()
        return ranked.map { cap[it] }
    }
}

/** Guardrails for sacred text (FINAL_PLAN E17–E19): never explain/rewrite Quranic text with the model. */
object QuranGuard {
    private val phrases = listOf(
        "بسم الله الرحمن الرحيم", "الحمد لله رب العالمين", "قل هو الله احد", "يا ايها الذين امنوا", "ان الله على كل شيء قدير",
        "اياك نعبد واياك نستعين", "اهدنا الصراط المستقيم", "الله لا اله الا هو الحي القيوم", "قال الله تعالى", "قوله تعالى", "صدق الله العظيم",
    ).map { ArabicText.normalize(it).replace(" ", "") }

    enum class Verdict { OK, QURAN }

    fun check(text: String): Verdict {
        if (text.contains('﴿') || text.contains('﴾')) return Verdict.QURAN
        val marks = text.count { it in '\u06D6'..'\u06ED' }
        if (marks >= 2) return Verdict.QURAN
        val n = ArabicText.normalize(text).replace(Regex("\\s+"), "")
        if (phrases.any { n.contains(it) }) return Verdict.QURAN
        return Verdict.OK
    }

    /** Rules added to every system prompt for religious material (no tafsir, no fatwa, quote the book itself). */
    const val RELIGIOUS_RULES = "If the material is religious (Quran, hadith, fiqh): do not give tafsir, rulings or fatwas; " +
        "only restate what the provided book text itself says, quote it, and say that you are quoting the book. Never paraphrase or vocalise Quranic verses."
}

/**
 * Honest daily fair-use limit (#99): one generous limit for everyone — Sutoor is fully free (2026-12-14) —
 * of [FAIR_USE_PER_DAY] AI actions per local day on the shared provider; own-key users are counted but not limited.
 * Offline fallbacks never consume quota.
 */
object AiQuota {
    const val FAIR_USE_PER_DAY = 60
    data class State(val day: Long, val used: Int)

    fun limit(ownKey: Boolean): Int? = if (ownKey) null else FAIR_USE_PER_DAY
    fun normalize(s: State, today: Long): State = if (s.day == today) s else State(today, 0)
    fun remaining(s: State, today: Long, limit: Int?): Int? = limit?.let { max(0, it - normalize(s, today).used) }
    fun canUse(s: State, today: Long, limit: Int?): Boolean = limit == null || normalize(s, today).used < limit
    fun consume(s: State, today: Long): State = normalize(s, today).let { it.copy(used = it.used + 1) }
}

enum class AiTask { EXPLAIN, SIMPLIFY, TRANSLATE, SUMMARY, ASK, WHO, QUIZ, PREVIOUSLY, OUTLINE }

object Prompts {
    fun system(arabicUi: Boolean, dialect: String): String = buildString {
        append("You are Sutoor's reading assistant inside an ebook reader. Be accurate, brief and kind. ")
        append(if (arabicUi) (if (dialect == "egy") "Answer in Egyptian Arabic (العامية المصرية) unless asked otherwise. " else "Answer in Modern Standard Arabic (الفصحى). ")
        else "Answer in English unless the user writes in another language. ")
        append("Use only the text you are given; if it does not contain the answer, say so. ")
        append(QuranGuard.RELIGIOUS_RULES)
    }

    fun explain(selection: String, context: String?, simplify: Boolean) = buildString {
        append(if (simplify) "Simplify this passage for a general reader in 2–4 short sentences:\n" else "Explain this passage: meaning, hard words, and the idea in context (max 120 words):\n")
        append("«").append(selection.take(1500)).append("»")
        context?.takeIf { it.isNotBlank() }?.let { append("\n\nSurrounding text:\n").append(it.take(1200)) }
    }

    fun translate(selection: String, target: String) = "Translate into $target. Keep names; return only the translation:\n«${selection.take(2000)}»"

    /** Numbered sentences so the model can cite [n]; the app maps [n] back to pages. */
    fun summary(numbered: List<Sentence>) = buildString {
        append("Summarise this chapter in 4–7 bullet points. End every bullet with the number(s) of the source sentences in square brackets, e.g. [3].\n\n")
        numbered.forEachIndexed { i, s -> append('[').append(i + 1).append("] ").append(s.text).append('\n') }
    }

    fun ask(question: String, chunks: List<Chunk>) = buildString {
        append("Answer the question using only these excerpts from the book. Cite excerpts as [E1], [E2]. If the excerpts do not answer it, say so.\n\n")
        chunks.forEachIndexed { i, c -> append("[E").append(i + 1).append("] (p.").append(c.position).append(") ").append(c.text).append("\n\n") }
        append("Question: ").append(question.take(500))
    }

    fun who(term: String, chunks: List<Chunk>) = buildString {
        append("Who or what is «").append(term.take(80)).append("» in this book? Use ONLY these excerpts, which come from the part the reader has already read. ")
        append("Do not reveal anything beyond them (no spoilers). 2–4 sentences.\n\n")
        chunks.forEachIndexed { i, c -> append("[E").append(i + 1).append("] ").append(c.text).append("\n\n") }
    }

    fun quiz(quotes: List<String>) = buildString {
        append("Write up to 6 study flashcards from these highlights. Format each as:\nQ: question\nA: answer\n\n")
        quotes.take(25).forEach { append("- ").append(it.take(400)).append('\n') }
    }

    fun previously(sentences: List<Sentence>) = buildString {
        append("The reader paused this book for a while. In 3–5 sentences, recap what happened just before where they stopped, based only on this text. No spoilers beyond it.\n\n")
        sentences.forEach { append(it.text).append('\n') }
    }

    fun outlineLine(chapterTitle: String, sample: String) = "One line (max 20 words) describing chapter «$chapterTitle»:\n${sample.take(1500)}"
}

/** Maps "[3]" / "[E2]" citations in a model answer to pages. */
object Citations {
    private val ref = Regex("\\[(E?)(\\d+(?:\\s*[,،]\\s*E?\\d+)*)]")
    fun pages(answer: String, sentencePages: List<Int>, chunkPages: List<Int>): List<Int> = ref.findAll(answer).flatMap { m ->
        val isChunk = m.groupValues[1] == "E"
        m.groupValues[2].split(',', '،').mapNotNull { it.trim().removePrefix("E").toIntOrNull() }.mapNotNull { n ->
            (if (isChunk) chunkPages else sentencePages).getOrNull(n - 1)
        }
    }.distinct().toList()
}

/** Q/A card. */
data class Card(val q: String, val a: String)

object Cards {
    /** Parses "Q: … / A: …" blocks from a model answer. */
    fun parse(text: String): List<Card> {
        val out = mutableListOf<Card>()
        var q: String? = null
        text.lines().forEach { raw ->
            val l = raw.trim().removePrefix("-").trim()
            when {
                l.startsWith("Q:", true) || l.startsWith("س:") -> q = l.substringAfter(':').trim()
                (l.startsWith("A:", true) || l.startsWith("ج:")) && q != null -> { out += Card(q!!, l.substringAfter(':').trim()); q = null }
            }
        }
        return out
    }

    /** Offline cloze cards: blank the longest content word of each quote (#103 fallback). */
    fun cloze(quotes: List<String>, max: Int = 10): List<Card> = quotes.mapNotNull { qt ->
        val words = Regex("[\\p{L}\\p{M}]+").findAll(qt).map { it.value }.filter { Tokens.of(it).isNotEmpty() }.toList()
        val target = words.maxByOrNull { ArabicText.stripDiacritics(it).length } ?: return@mapNotNull null
        if (ArabicText.stripDiacritics(target).length < 4) return@mapNotNull null
        Card(qt.replaceFirst(target, "_____"), target)
    }.take(max)
}

/** Study outline Markdown (#105): chapters in order with the user's quotes/notes and optional one-line AI summaries. */
object Outline {
    data class Quote(val chapter: String?, val text: String, val note: String?, val page: Int, val progression: Double)

    fun markdown(title: String, author: String?, chapters: List<String>, quotes: List<Quote>, chapterLines: Map<String, String> = emptyMap(), pageWord: String = "p."): String = buildString {
        append("# ").append(title).append('\n')
        author?.takeIf { it.isNotBlank() }?.let { append("*").append(it).append("*\n") }
        append('\n')
        val byChapter = quotes.sortedBy { it.progression }.groupBy { it.chapter ?: "" }
        val order = (chapters + byChapter.keys.filter { it.isNotEmpty() && it !in chapters }).distinct()
        order.forEach { ch ->
            append("## ").append(ch).append('\n')
            chapterLines[ch]?.let { append("> ").append(it).append('\n') }
            byChapter[ch]?.forEach { q ->
                append("- ").append(q.text.trim().replace('\n', ' '))
                if (q.page > 0) append(" (").append(pageWord).append(' ').append(q.page).append(')')
                append('\n')
                q.note?.takeIf { it.isNotBlank() }?.let { append("  - ").append(it.trim()).append('\n') }
            }
            append('\n')
        }
        byChapter[""]?.takeIf { it.isNotEmpty() }?.let { list ->
            append("## …\n"); list.forEach { append("- ").append(it.text.trim()).append('\n') }
        }
    }
}

/** Mentions of a term in the read part only (#102 offline: key-word-in-context, earliest first). */
object Mentions {
    fun find(term: String, units: List<TextUnit>, maxProgression: Double, limit: Int = 5): List<Pair<String, Int>> {
        val t = ArabicText.normalize(term.trim())
        if (t.length < 2) return emptyList()
        return units.asSequence().filter { it.progression <= maxProgression + 1e-9 }.mapNotNull { u ->
            val n = ArabicText.normalize(u.text)
            val i = n.indexOf(t)
            if (i < 0) null else {
                // normalisation only removes characters, so map the hit back approximately by ratio
                val ratio = if (n.isEmpty()) 0.0 else u.text.length.toDouble() / n.length
                val at = (i * ratio).toInt().coerceIn(0, u.text.length)
                val s = (at - 80).coerceAtLeast(0); val e = (at + term.length + 80).coerceAtMost(u.text.length)
                ((if (s > 0) "…" else "") + u.text.substring(s, e).trim() + (if (e < u.text.length) "…" else "")) to u.position
            }
        }.take(limit).toList()
    }
}
