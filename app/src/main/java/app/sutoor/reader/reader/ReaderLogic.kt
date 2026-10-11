package app.sutoor.reader.reader

import kotlin.math.roundToInt

/** Pure reader logic (JVM unit-tested in ReaderLogicTest). */

enum class TapZone { TOP_LEFT, TOP_RIGHT, LEFT, RIGHT, TOP, BOTTOM, CENTER }

object TapZones {
    /**
     * ReadEra layout (physical, not mirrored for RTL): upper-left corner = Day⇄Night, upper-right corner = bookmark,
     * left/right thirds = page flip (horizontal), top/bottom bands = page flip (vertical), centre = menu.
     */
    fun classify(x: Float, y: Float, w: Float, h: Float, vertical: Boolean = false): TapZone {
        if (w <= 0f || h <= 0f) return TapZone.CENTER
        val corner = maxOf(56f, minOf(w, h) * 0.16f)
        if (y < corner && x < corner) return TapZone.TOP_LEFT
        if (y < corner && x > w - corner) return TapZone.TOP_RIGHT
        return if (!vertical) when {
            x < w * 0.3f -> TapZone.LEFT
            x > w * 0.7f -> TapZone.RIGHT
            else -> TapZone.CENTER
        } else when {
            y < h * 0.25f -> TapZone.TOP
            y > h * 0.75f -> TapZone.BOTTOM
            else -> TapZone.CENTER
        }
    }

    /** Left-edge strip used by "Brightness by swipe". */
    fun isBrightnessEdge(x: Float, w: Float) = x < w * 0.12f
}

object PageIndicator {
    /** "15 of 19" style label (positions), falling back to percent. */
    fun pages(position: Int, total: Int, ofWord: String): String = if (total > 0 && position > 0) "$position $ofWord $total" else ""
    fun percent(progression: Double): String = "${(progression.coerceIn(0.0, 1.0) * 100).roundToInt()}%"
    fun label(style: String, position: Int, total: Int, progression: Double, ofWord: String): String = when (style) {
        "page", "dot_line" -> pages(position, total, ofWord).ifEmpty { percent(progression) }
        "percent" -> percent(progression)
        else -> ""
    }
}

/** Chapter facts for the reader header: "Section: n - page x/y". */
data class ChapterInfo(val index: Int, val page: Int, val pages: Int)

object Chapters {
    /**
     * [hrefs] = href of every position (positions list order), [position] 1-based current position.
     * Chapter index = order of the href's first appearance.
     */
    fun info(hrefs: List<String>, position: Int): ChapterInfo? {
        if (position < 1 || position > hrefs.size) return null
        val href = hrefs[position - 1]
        val first = hrefs.indexOf(href)
        val last = hrefs.lastIndexOf(href)
        val chapter = hrefs.subList(0, first + 1).distinct().size
        return ChapterInfo(chapter, position - first, last - first + 1)
    }

    /** Progressions (0..1) where each top-level chapter starts: tick marks on the bottom slider. */
    fun ticks(hrefs: List<String>, chapterHrefs: List<String>): List<Float> {
        if (hrefs.isEmpty()) return emptyList()
        val n = hrefs.size.toFloat()
        return chapterHrefs.mapNotNull { h -> hrefs.indexOf(h).takeIf { it > 0 }?.let { it / n } }.distinct().sorted()
    }
}

/** ReadEra page history: jumps push the page you leave; "< to page n" goes back, "to page n >" forward; 📌 pins. */
class PageHistory<T> {
    private val back = ArrayDeque<T>()
    private val forward = ArrayDeque<T>()
    val canBack get() = back.isNotEmpty()
    val canForward get() = forward.isNotEmpty()
    val backTop: T? get() = back.lastOrNull()
    val forwardTop: T? get() = forward.lastOrNull()

    fun jump(from: T) { back.addLast(from); forward.clear(); trim() }
    fun pin(at: T) { if (back.lastOrNull() != at) back.addLast(at); trim() }
    fun goBack(current: T): T? { val t = back.removeLastOrNull() ?: return null; forward.addLast(current); return t }
    fun goForward(current: T): T? { val t = forward.removeLastOrNull() ?: return null; back.addLast(current); return t }
    private fun trim() { while (back.size > 50) back.removeFirst() }
}

/** Splits text into TTS-sized chunks at sentence ends (Latin and Arabic punctuation), never longer than [max]. */
object TtsText {
    private val ends = setOf('.', '!', '?', '؟', '۔', '…', '\n', ';', '؛')
    fun split(text: String, max: Int = 300): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        fun flush() { val t = sb.toString().trim(); if (t.isNotEmpty()) out += t; sb.setLength(0) }
        for (ch in text) {
            sb.append(ch)
            if (ch in ends) flush()
            else if (sb.length >= max) {
                val cut = sb.lastIndexOfAny(charArrayOf(' ', '،', ',')).takeIf { it > max / 2 } ?: sb.length
                val rest = sb.substring(cut)
                sb.setLength(cut); flush(); sb.append(rest)
            }
        }
        flush()
        return out
    }
}

/** TTS sleep timer: options in minutes (0 = off) and remaining-time label. */
object SleepTimer {
    val options = listOf(0, 5, 10, 15, 30, 45, 60, 90)
    fun remainingLabel(endAtMs: Long, nowMs: Long): String {
        if (endAtMs <= 0) return ""
        val s = ((endAtMs - nowMs) / 1000).coerceAtLeast(0)
        return "%d:%02d".format(s / 60, s % 60)
    }
}

/** Brightness: own value 0..1; below 0.15 we additionally dim with a black veil (ReadEra: below the system minimum). */
object Brightness {
    fun window(v: Float): Float = if (v < 0f) -1f else maxOf(0.01f, v)
    fun veilAlpha(v: Float): Float = if (v < 0f || v >= 0.15f) 0f else ((0.15f - v) / 0.15f) * 0.6f
}
