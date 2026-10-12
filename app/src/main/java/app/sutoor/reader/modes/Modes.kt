package app.sutoor.reader.modes

import app.sutoor.reader.data.ReaderSettings
import app.sutoor.reader.ui.design.Tier
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.max

/**
 * FINAL_PLAN §4 — the 11 modes. Each mode is a temporary "settings bundle": entering snapshots what it changes,
 * leaving restores it exactly. No mode touches the book file or sends anything. Pure Kotlin (unit-tested).
 */
enum class ReadingMode(val id: String, val emoji: String, val tier: Tier) {
    FOCUS("focus", "🎯", Tier.FREE),
    NIGHT("night", "🌙", Tier.FREE),
    KIDS("kids", "🧒", Tier.FREE),
    STUDY("study", "📚", Tier.FREE),
    QURAN("quran", "📖", Tier.FREE),
    COMMUTE("commute", "🚇", Tier.FREE),
    RAMADAN("ramadan", "🌙✨", Tier.FREE),
    EXAM("exam", "📝", Tier.FREE),
    AUDIOBOOK("audiobook", "🎧", Tier.FREE),
    BEDTIME("bedtime", "🛏️", Tier.FREE),
    LEARNER("learner", "🌐", Tier.PLUS);

    companion object { fun of(id: String?) = entries.firstOrNull { it.id == id } }
}

/**
 * What the active modes ask of the rest of the app. Other tracks read these through [ModeController.flags]:
 * reader (B) for bars/taps/page turns/warm light, AI (D) for [aiAllowed], TTS (D) for [ttsAutoAllowed],
 * library (A) for [deleteAllowed]/[externalLinksAllowed], surprises (E) for [celebrationsAllowed]/[ambienceAllowed].
 */
data class ModeFlags(
    val hideBars: Boolean = false,
    val focusLine: Boolean = false,
    val aiAllowed: Boolean = true,
    val autoDiacriticsAllowed: Boolean = true,
    val ttsAutoAllowed: Boolean = true,
    val ambienceAllowed: Boolean = true,
    val pageTurnAnimations: Boolean = true,
    val celebrationsAllowed: Boolean = true,
    val decoratedShareOverVerses: Boolean = true,
    val externalLinksAllowed: Boolean = true,
    val deleteAllowed: Boolean = true,
    val storeAllowed: Boolean = true,
    val libraryLocked: Boolean = false,
    val bottomHalfTapOnly: Boolean = false,
    val largeThumbButtons: Boolean = false,
    val compactBottomBar: Boolean = false,
    /** 0 = off … 1 = strongest warm-light overlay. */
    val warmLight: Float = 0f,
    val dndSuggested: Boolean = false,
    val quoteFirstSelection: Boolean = false,
    val notesSidePanel: Boolean = false,
    val bigPlayer: Boolean = false,
    val interlinear: Boolean = false,
    val oneTapDictionary: Boolean = false,
    val markNewWords: Boolean = false,
    val showAllWaqfMarks: Boolean = false,
    val kidsSafeEmojiOnly: Boolean = false,
    /** App theme forced while active (kids/ramadan/night); null = user's theme. */
    val theme: String? = null,
    /** Quiet ambience the mode starts on entry (bedtime → rain). */
    val ambience: String? = null,
    val ambienceVolume: Float = 0f,
)

object ModeRules {
    /** Higher wins when two active modes disagree on a forced theme. Kids is the strictest, then Quran respect. */
    private val themePriority = listOf(ReadingMode.KIDS, ReadingMode.RAMADAN, ReadingMode.NIGHT)

    /** Modes that can't be on together: entering the key turns the listed ones off. */
    val exclusive: Map<ReadingMode, Set<ReadingMode>> = mapOf(
        ReadingMode.KIDS to setOf(ReadingMode.STUDY, ReadingMode.EXAM, ReadingMode.LEARNER, ReadingMode.FOCUS),
        ReadingMode.FOCUS to setOf(ReadingMode.AUDIOBOOK, ReadingMode.KIDS),
        ReadingMode.AUDIOBOOK to setOf(ReadingMode.FOCUS),
        ReadingMode.BEDTIME to setOf(ReadingMode.EXAM),
        ReadingMode.EXAM to setOf(ReadingMode.BEDTIME, ReadingMode.KIDS),
        ReadingMode.STUDY to setOf(ReadingMode.KIDS),
        ReadingMode.LEARNER to setOf(ReadingMode.KIDS),
    )

    /** Active set after entering [mode]. Exam turns focus on automatically (§4). */
    fun enter(active: Set<ReadingMode>, mode: ReadingMode): Set<ReadingMode> {
        val off = exclusive[mode].orEmpty()
        var next = (active - off) + mode
        if (mode == ReadingMode.EXAM) next = next + ReadingMode.FOCUS - ReadingMode.AUDIOBOOK
        return next
    }

    /** Merges the flags of every active mode: restrictions accumulate (AND), aids accumulate (OR). */
    fun flags(active: Set<ReadingMode>): ModeFlags {
        var f = ModeFlags()
        for (m in active) f = merge(f, single(m))
        val theme = themePriority.firstOrNull { it in active }?.let { single(it).theme }
        return f.copy(theme = theme)
    }

    private fun merge(a: ModeFlags, b: ModeFlags) = ModeFlags(
        hideBars = a.hideBars || b.hideBars, focusLine = a.focusLine || b.focusLine,
        aiAllowed = a.aiAllowed && b.aiAllowed, autoDiacriticsAllowed = a.autoDiacriticsAllowed && b.autoDiacriticsAllowed,
        ttsAutoAllowed = a.ttsAutoAllowed && b.ttsAutoAllowed, ambienceAllowed = a.ambienceAllowed && b.ambienceAllowed,
        pageTurnAnimations = a.pageTurnAnimations && b.pageTurnAnimations, celebrationsAllowed = a.celebrationsAllowed && b.celebrationsAllowed,
        decoratedShareOverVerses = a.decoratedShareOverVerses && b.decoratedShareOverVerses,
        externalLinksAllowed = a.externalLinksAllowed && b.externalLinksAllowed, deleteAllowed = a.deleteAllowed && b.deleteAllowed,
        storeAllowed = a.storeAllowed && b.storeAllowed, libraryLocked = a.libraryLocked || b.libraryLocked,
        bottomHalfTapOnly = a.bottomHalfTapOnly || b.bottomHalfTapOnly, largeThumbButtons = a.largeThumbButtons || b.largeThumbButtons,
        compactBottomBar = a.compactBottomBar || b.compactBottomBar, warmLight = max(a.warmLight, b.warmLight),
        dndSuggested = a.dndSuggested || b.dndSuggested, quoteFirstSelection = a.quoteFirstSelection || b.quoteFirstSelection,
        notesSidePanel = a.notesSidePanel || b.notesSidePanel, bigPlayer = a.bigPlayer || b.bigPlayer,
        interlinear = a.interlinear || b.interlinear, oneTapDictionary = a.oneTapDictionary || b.oneTapDictionary,
        markNewWords = a.markNewWords || b.markNewWords, showAllWaqfMarks = a.showAllWaqfMarks || b.showAllWaqfMarks,
        kidsSafeEmojiOnly = a.kidsSafeEmojiOnly || b.kidsSafeEmojiOnly,
        theme = a.theme ?: b.theme,
        ambience = if (!(a.ambienceAllowed && b.ambienceAllowed)) null else a.ambience ?: b.ambience,
        ambienceVolume = max(a.ambienceVolume, b.ambienceVolume),
    )

    fun single(m: ReadingMode): ModeFlags = when (m) {
        ReadingMode.FOCUS -> ModeFlags(hideBars = true, focusLine = true, libraryLocked = true, dndSuggested = true)
        ReadingMode.NIGHT -> ModeFlags(warmLight = 0.35f, theme = "amoled")
        ReadingMode.KIDS -> ModeFlags(aiAllowed = false, externalLinksAllowed = false, deleteAllowed = false, storeAllowed = false,
            kidsSafeEmojiOnly = true, theme = "kids")
        ReadingMode.STUDY -> ModeFlags(quoteFirstSelection = true, notesSidePanel = true)
        ReadingMode.QURAN -> ModeFlags(aiAllowed = false, autoDiacriticsAllowed = false, ttsAutoAllowed = false, ambienceAllowed = false,
            pageTurnAnimations = false, celebrationsAllowed = false, decoratedShareOverVerses = false, showAllWaqfMarks = true)
        ReadingMode.COMMUTE -> ModeFlags(bottomHalfTapOnly = true, largeThumbButtons = true, compactBottomBar = true)
        ReadingMode.RAMADAN -> ModeFlags(theme = "season_ramadan")
        ReadingMode.EXAM -> ModeFlags(libraryLocked = true)
        ReadingMode.AUDIOBOOK -> ModeFlags(bigPlayer = true, hideBars = true)
        ReadingMode.BEDTIME -> ModeFlags(warmLight = 0.7f, dndSuggested = true, ambience = "rain", ambienceVolume = 0.25f)
        ReadingMode.LEARNER -> ModeFlags(interlinear = true, oneTapDictionary = true, markNewWords = true)
    }

    /** Reader settings a mode changes on entry (the controller snapshots the originals first). */
    fun readerOverrides(active: Set<ReadingMode>, s: ReaderSettings): ReaderSettings {
        var r = s
        if (ReadingMode.NIGHT in active) r = r.copy(themeId = "amoled", pdfThemeId = "night", pdfInvertImages = true, brightness = 0.2f)
        if (ReadingMode.BEDTIME in active) r = r.copy(brightness = 0.12f, themeId = if (ReadingMode.NIGHT in active) r.themeId else "sepia_contrast")
        if (ReadingMode.KIDS in active) r = r.copy(fontSize = max(r.fontSize, 1.35), lineHeight = max(r.lineHeight, 1.8))
        if (ReadingMode.QURAN in active) r = r.copy(fontId = "amiri", flipAnimation = false, lineHeight = max(r.lineHeight, 1.9))
        if (ReadingMode.COMMUTE in active) r = r.copy(volumeKeys = true, orientation = "portrait", fontSize = r.fontSize * 1.1, flipByTouchHor = true)
        if (ReadingMode.FOCUS in active) r = r.copy(keepScreenOn = true)
        return r
    }

    /** The fields modes may change — exactly these are snapshotted and restored. */
    fun restore(current: ReaderSettings, snapshot: ReaderSettings): ReaderSettings = current.copy(
        themeId = snapshot.themeId, pdfThemeId = snapshot.pdfThemeId, pdfInvertImages = snapshot.pdfInvertImages, brightness = snapshot.brightness,
        fontSize = snapshot.fontSize, lineHeight = snapshot.lineHeight, fontId = snapshot.fontId, flipAnimation = snapshot.flipAnimation,
        volumeKeys = snapshot.volumeKeys, orientation = snapshot.orientation, flipByTouchHor = snapshot.flipByTouchHor, keepScreenOn = snapshot.keepScreenOn,
    )

    /** Snapshot ↔ flat string map (own prefs file; no JSON dependency). */
    fun encode(s: ReaderSettings): Map<String, String> = mapOf(
        "themeId" to s.themeId, "pdfThemeId" to s.pdfThemeId, "pdfInvert" to s.pdfInvertImages.toString(), "brightness" to s.brightness.toString(),
        "fontSize" to s.fontSize.toString(), "lineHeight" to s.lineHeight.toString(), "fontId" to s.fontId, "flip" to s.flipAnimation.toString(),
        "volumeKeys" to s.volumeKeys.toString(), "orientation" to s.orientation, "flipTouch" to s.flipByTouchHor.toString(), "keepOn" to s.keepScreenOn.toString(),
    )

    fun decode(m: Map<String, String>, base: ReaderSettings = ReaderSettings()): ReaderSettings = base.copy(
        themeId = m["themeId"] ?: base.themeId, pdfThemeId = m["pdfThemeId"] ?: base.pdfThemeId,
        pdfInvertImages = m["pdfInvert"]?.toBooleanStrictOrNull() ?: base.pdfInvertImages,
        brightness = m["brightness"]?.toFloatOrNull() ?: base.brightness, fontSize = m["fontSize"]?.toDoubleOrNull() ?: base.fontSize,
        lineHeight = m["lineHeight"]?.toDoubleOrNull() ?: base.lineHeight, fontId = m["fontId"] ?: base.fontId,
        flipAnimation = m["flip"]?.toBooleanStrictOrNull() ?: base.flipAnimation, volumeKeys = m["volumeKeys"]?.toBooleanStrictOrNull() ?: base.volumeKeys,
        orientation = m["orientation"] ?: base.orientation, flipByTouchHor = m["flipTouch"]?.toBooleanStrictOrNull() ?: base.flipByTouchHor,
        keepScreenOn = m["keepOn"]?.toBooleanStrictOrNull() ?: base.keepScreenOn,
    )
}

/** 🌙 automatic night window (user hours, default 19:00 → 06:00; works across midnight). No location permission needed. */
object NightWindow {
    fun isNight(now: LocalTime, start: LocalTime = LocalTime.of(19, 0), end: LocalTime = LocalTime.of(6, 0)): Boolean =
        if (start <= end) now >= start && now < end else now >= start || now < end
}

/** 🎯 focus session timer (25/45 min). Long-press escape is the UI's job. */
object FocusTimer {
    val presets = listOf(25, 45)
    fun endsAt(startMillis: Long, minutes: Int) = startMillis + minutes * 60_000L
    fun remainingMillis(nowMillis: Long, endsAt: Long) = max(0L, endsAt - nowMillis)
    fun finished(nowMillis: Long, endsAt: Long) = endsAt in 1..nowMillis
}

/** 📖 Quran-respect auto detection: dense Quranic annotation marks or the Basmala in a sample of text. */
object QuranDetector {
    private val marks = setOf('\u06D6', '\u06D7', '\u06D8', '\u06D9', '\u06DA', '\u06DB', '\u06DC', '\u06DD', '\u06DE', '\u06E9', '\uFD3E', '\uFD3F')
    private val basmala = Regex("بِ?سْ?مِ?\\s*[ٱا]?للَّ?هِ?\\s*[ٱا]?لرَّ?حْ?مَ?[ٰا]?نِ?\\s*[ٱا]?لرَّ?حِ?يمِ?")

    /** Marks per 1000 letters. */
    fun density(text: String): Double {
        val letters = text.count { it.isLetter() }.coerceAtLeast(1)
        return text.count { it in marks } * 1000.0 / letters
    }

    fun looksQuranic(text: String): Boolean {
        if (text.length < 40) return false
        val d = density(text)
        return d >= 6.0 || (d >= 2.0 && basmala.containsMatchIn(text))
    }
}

/** 📝 exam plan: pages per day to finish the chosen books by the exam, keeping [reviewDays] before it for review. */
object ExamPlanner {
    data class Plan(val daysLeft: Int, val readingDays: Int, val pagesPerDay: Int, val overdue: Boolean)

    fun plan(pagesRemaining: Int, today: LocalDate, examDate: LocalDate, reviewDays: Int = 1): Plan {
        val days = ChronoUnit.DAYS.between(today, examDate).toInt()
        if (days <= 0) return Plan(max(days, 0), 0, pagesRemaining.coerceAtLeast(0), true)
        val reading = (days - reviewDays).coerceAtLeast(1)
        val ppd = if (pagesRemaining <= 0) 0 else ceil(pagesRemaining / reading.toDouble()).toInt()
        return Plan(days, reading, ppd, false)
    }
}

/** 🌙✨ Ramadan khatma plan by Hijri date; optional doubling in the last ten nights (§7 #14). */
object RamadanPlan {
    const val MUSHAF_PAGES = 604

    /** Pages per day for the rest of Ramadan. [day] is the Hijri day (1…30), [pagesRead] so far. */
    fun pagesPerDay(day: Int, pagesRead: Int, monthLength: Int = 30, doubleLastTen: Boolean = false, totalPages: Int = MUSHAF_PAGES): Int {
        val left = (totalPages - pagesRead).coerceAtLeast(0)
        if (left == 0) return 0
        val d = day.coerceIn(1, monthLength)
        if (!doubleLastTen) return ceil(left / (monthLength - d + 1).toDouble()).toInt()
        // weight: normal days 1, last-ten days 2
        var weight = 0
        for (x in d..monthLength) weight += if (x >= 21) 2 else 1
        val unit = left / weight.toDouble()
        return ceil(unit * if (d >= 21) 2 else 1).toInt()
    }
}

/** 🧒 kids exit gate: a simple arithmetic question (Track A's PIN is the other option). */
object KidsGate {
    data class Question(val a: Int, val b: Int) { val answer get() = a * b; val text get() = "$a × $b" }
    fun question(seed: Long): Question {
        val r = java.util.Random(seed)
        return Question(6 + r.nextInt(7), 6 + r.nextInt(7))
    }
    fun check(q: Question, input: String) = input.trim().toIntOrNull() == q.answer

    /** Daily time limit in minutes; 0 = no limit. */
    fun limitReached(usedMinutesToday: Int, limit: Int) = limit > 0 && usedMinutesToday >= limit
}

/** 🛏️ bedtime: the timer ends at the end of the current chapter, never mid-sentence, capped by [maxMinutes]. */
object Bedtime {
    fun minutesToChapterEnd(pagesLeftInChapter: Int, secondsPerPage: Int) = ceil(pagesLeftInChapter * secondsPerPage / 60.0).toInt()
    fun timerMinutes(pagesLeftInChapter: Int, secondsPerPage: Int, maxMinutes: Int = 45) =
        minutesToChapterEnd(pagesLeftInChapter, secondsPerPage).coerceIn(1, maxMinutes)
}

/** 📚 study review cards from the user's own quotes (cloze: hide the longest word). */
object StudyCards {
    data class Card(val front: String, val back: String)
    fun fromQuotes(quotes: List<String>): List<Card> = quotes.mapNotNull { q ->
        val words = q.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.size < 4) return@mapNotNull null
        val target = words.maxByOrNull { w -> w.count { it.isLetter() } } ?: return@mapNotNull null
        Card(q.replaceFirst(target, "＿".repeat(target.length.coerceIn(3, 8))), target)
    }
}
