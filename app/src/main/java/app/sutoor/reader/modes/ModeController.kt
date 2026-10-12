package app.sutoor.reader.modes

import android.content.Context
import android.content.SharedPreferences
import app.sutoor.reader.app
import app.sutoor.reader.ui.design.DesignModeBridge
import app.sutoor.reader.ui.design.PlusAccess
import app.sutoor.reader.ui.design.Tier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * §4 — turns modes on and off. On the first mode it snapshots the reader fields modes may change
 * ([ModeRules.restore]) into its own prefs file "sutoor_modes"; when the last mode ends everything is put back
 * exactly as it was (also after a process restart, because the snapshot is persisted).
 * Other tracks read [flags] (AI off, no celebrations in Quran mode, kids restrictions, warm light, …).
 */
object ModeController {
    private const val FILE = "sutoor_modes"
    private val _active = MutableStateFlow<Set<ReadingMode>>(emptySet())
    val active: StateFlow<Set<ReadingMode>> = _active
    private val _flags = MutableStateFlow(ModeFlags())
    val flags: StateFlow<ModeFlags> = _flags
    /** Focus session end (epoch ms), 0 = none. */
    private val _focusEndsAt = MutableStateFlow(0L)
    val focusEndsAt: StateFlow<Long> = _focusEndsAt

    @Volatile private var loaded = false

    private fun sp(c: Context): SharedPreferences = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun init(context: Context) {
        if (loaded) return
        loaded = true
        val p = sp(context)
        val set = p.getStringSet("active", emptySet()).orEmpty().mapNotNull { ReadingMode.of(it) }.toSet()
        _focusEndsAt.value = p.getLong("focus_end", 0L)
        publish(set)
    }

    fun isOn(mode: ReadingMode) = mode in _active.value

    /** Returns false when the mode is Plus-only and the user has no Plus. Kids exit is gated by the UI (PIN/question). */
    fun enter(context: Context, mode: ReadingMode, focusMinutes: Int = 25): Boolean {
        init(context)
        if (mode.tier == Tier.PLUS && !PlusAccess.isPlus()) return false
        val before = _active.value
        val after = ModeRules.enter(before, mode)
        val prefs = context.app.prefs
        val p = sp(context)
        if (before.isEmpty() || !p.contains("snap_themeId")) {
            val e = p.edit()
            ModeRules.encode(prefs.reader.value).forEach { (k, v) -> e.putString("snap_$k", v) }
            e.apply()
        }
        if (ReadingMode.FOCUS in after && ReadingMode.FOCUS !in before) {
            _focusEndsAt.value = FocusTimer.endsAt(System.currentTimeMillis(), focusMinutes)
        }
        applyReader(context, after)
        persist(context, after)
        return true
    }

    fun exit(context: Context, mode: ReadingMode) {
        init(context)
        val after = _active.value - mode
        if (mode == ReadingMode.FOCUS || ReadingMode.FOCUS !in after) _focusEndsAt.value = 0L
        applyReader(context, after)
        persist(context, after)
    }

    fun toggle(context: Context, mode: ReadingMode): Boolean = if (isOn(mode)) { exit(context, mode); false } else enter(context, mode)

    fun exitAll(context: Context) {
        init(context)
        _focusEndsAt.value = 0L
        applyReader(context, emptySet())
        persist(context, emptySet())
    }

    /** Called by a timer tick (UI) — ends focus when its session is over. */
    fun tick(context: Context, now: Long = System.currentTimeMillis()) {
        if (FocusTimer.finished(now, _focusEndsAt.value) && isOn(ReadingMode.FOCUS)) exit(context, ReadingMode.FOCUS)
    }

    private fun snapshot(context: Context) = sp(context).all.filterKeys { it.startsWith("snap_") }
        .mapKeys { it.key.removePrefix("snap_") }.mapValues { it.value.toString() }

    private fun applyReader(context: Context, set: Set<ReadingMode>) {
        val prefs = context.app.prefs
        val snap = snapshot(context)
        val base = if (snap.isEmpty()) prefs.reader.value else ModeRules.restore(prefs.reader.value, ModeRules.decode(snap, prefs.reader.value))
        prefs.setReader(if (set.isEmpty()) base else ModeRules.readerOverrides(set, base))
        if (set.isEmpty()) sp(context).edit().apply { snap.keys.forEach { remove("snap_$it") } }.apply()
    }

    private fun persist(context: Context, set: Set<ReadingMode>) {
        sp(context).edit().putStringSet("active", set.map { it.id }.toSet()).putLong("focus_end", _focusEndsAt.value).apply()
        publish(set)
    }

    private fun publish(set: Set<ReadingMode>) {
        _active.value = set
        val f = ModeRules.flags(set)
        _flags.value = f
        DesignModeBridge.themeOverride.value = f.theme
    }

    // ---- small per-mode settings (own file) ----
    fun kidsDailyLimit(c: Context) = sp(c).getInt("kids_limit", 0)
    fun setKidsDailyLimit(c: Context, minutes: Int) = sp(c).edit().putInt("kids_limit", minutes).apply()
    fun nightAuto(c: Context) = sp(c).getBoolean("night_auto", false)
    fun setNightAuto(c: Context, on: Boolean) = sp(c).edit().putBoolean("night_auto", on).apply()
    fun quranAuto(c: Context) = sp(c).getBoolean("quran_auto", true)
    fun setQuranAuto(c: Context, on: Boolean) = sp(c).edit().putBoolean("quran_auto", on).apply()
    fun ramadanSuggested(c: Context, hijriYear: Int) = sp(c).getBoolean("ramadan_sug_$hijriYear", false)
    fun setRamadanSuggested(c: Context, hijriYear: Int) = sp(c).edit().putBoolean("ramadan_sug_$hijriYear", true).apply()

    /** Tests only. */
    fun resetForTests() { loaded = false; _focusEndsAt.value = 0L; publish(emptySet()) }
}
