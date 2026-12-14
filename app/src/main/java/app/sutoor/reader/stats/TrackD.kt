package app.sutoor.reader.stats

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.sutoor.reader.plus.Entitlements
import app.sutoor.reader.plus.Plus
import app.sutoor.reader.tts.LexEntry
import app.sutoor.reader.tts.Lexicon
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import java.time.ZoneId

/**
 * Track D hub (TTS · AI · stats). Own SharedPreferences file `sutoor_d` and own SQLite file `sutoor_stats.db`,
 * so nothing here touches the shared Db.kt / Prefs.kt (docs/TRACKS.md rule 2).
 */
object TrackD {
    @Volatile private var prefs: PrefsD? = null
    @Volatile private var db: StatsDb? = null
    fun prefs(c: Context): PrefsD = prefs ?: synchronized(this) { prefs ?: PrefsD(c.applicationContext).also { prefs = it } }
    fun db(c: Context): StatsDb = db ?: synchronized(this) { db ?: StatsDb(c.applicationContext).also { db = it } }
    fun plus(c: Context): Entitlements = Plus.of(c)
    fun today(): Long = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
    fun dayOf(ms: Long): Long = java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
}

/** Settings for listening, AI and goals. Every key is prefixed so the integrator can back the file up whole. */
class PrefsD(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("sutoor_d", Context.MODE_PRIVATE)
    private val _tick = MutableStateFlow(0)
    /** Bumps on every write so Compose screens can recompose. */
    val tick: StateFlow<Int> = _tick
    private fun edit(f: SharedPreferences.Editor.() -> Unit) { sp.edit().apply(f).apply(); _tick.value++ }

    // ---------------------------------------------------------------- AI (#99–#107)
    /** Master AI switch (#106): off hides every AI element and blocks every request. */
    var aiEnabled: Boolean get() = sp.getBoolean("ai_on", true); set(v) = edit { putBoolean("ai_on", v) }
    /** proxy (Sutoor gateway, key stays on the server) | key (user's own key) | offline (on-device only). */
    var aiProvider: String get() = sp.getString("ai_provider", "proxy") ?: "proxy"; set(v) = edit { putString("ai_provider", v) }
    var aiPreset: String get() = sp.getString("ai_preset", "openrouter") ?: "openrouter"; set(v) = edit { putString("ai_preset", v) }
    var aiBaseUrl: String get() = sp.getString("ai_base", "") ?: ""; set(v) = edit { putString("ai_base", v.trim()) }
    var aiModel: String get() = sp.getString("ai_model", "") ?: ""; set(v) = edit { putString("ai_model", v.trim()) }
    /** Sutoor AI gateway endpoint (backend #192). Empty until the backend is deployed — then the app shows an honest note. */
    var aiProxyUrl: String get() = sp.getString("ai_proxy", "") ?: ""; set(v) = edit { putString("ai_proxy", v.trim()) }
    var aiDialect: String get() = sp.getString("ai_dialect", "msa") ?: "msa"; set(v) = edit { putString("ai_dialect", v) }
    var previouslyDays: Int get() = sp.getInt("ai_prev_days", 3); set(v) = edit { putInt("ai_prev_days", v) }
    var quotaDay: Long get() = sp.getLong("ai_q_day", 0); set(v) = edit { putLong("ai_q_day", v) }
    var quotaUsed: Int get() = sp.getInt("ai_q_used", 0); set(v) = edit { putInt("ai_q_used", v) }
    var installId: String
        get() = sp.getString("install_id", null) ?: java.util.UUID.randomUUID().toString().also { id -> sp.edit().putString("install_id", id).apply() }
        set(v) = edit { putString("install_id", v) }

    // ---------------------------------------------------------------- TTS (#90–#98)
    var langSwitch: Boolean get() = sp.getBoolean("tts_lang_switch", true); set(v) = edit { putBoolean("tts_lang_switch", v) }
    var skipFootnotes: Boolean get() = sp.getBoolean("tts_skip_notes", true); set(v) = edit { putBoolean("tts_skip_notes", v) }
    var skipHeadings: Boolean get() = sp.getBoolean("tts_skip_heads", false); set(v) = edit { putBoolean("tts_skip_heads", v) }
    var sleepFade: Boolean get() = sp.getBoolean("tts_sleep_fade", true); set(v) = edit { putBoolean("tts_sleep_fade", v) }
    var aiTargetLang: String get() = sp.getString("ai_target", "") ?: ""; set(v) = edit { putString("ai_target", v) }
    var ramadanSuggestedYear: Int get() = sp.getInt("ramadan_year", 0); set(v) = edit { putInt("ramadan_year", v) }
    var lastOpened: Long get() = sp.getLong("last_opened_ms", 0); set(v) { sp.edit().putLong("last_opened_ms", v).apply() }
    fun lastOpenedBook(bookId: Long): Long = sp.getLong("opened_$bookId", 0)
    fun setLastOpenedBook(bookId: Long, ms: Long) { sp.edit().putLong("opened_$bookId", ms).apply() }
    fun totalPositions(bookId: Long): Int = sp.getInt("positions_$bookId", 0)
    fun setTotalPositions(bookId: Long, n: Int) { if (n > 0 && n != totalPositions(bookId)) sp.edit().putInt("positions_$bookId", n).apply() }
    var sentenceHighlight: Boolean get() = sp.getBoolean("tts_sentence", true); set(v) = edit { putBoolean("tts_sentence", v) }
    /** Keep reading when the app goes to the background / screen locks (#94), free for everyone. */
    var backgroundTts: Boolean get() = sp.getBoolean("tts_background", true); set(v) = edit { putBoolean("tts_background", v) }
    var defaultArabicVoice: String get() = sp.getString("tts_voice_ar", "") ?: ""; set(v) = edit { putString("tts_voice_ar", v) }
    fun bookVoice(bookId: Long): String = sp.getString("tts_voice_$bookId", "") ?: ""
    fun setBookVoice(bookId: Long, name: String) = edit { putString("tts_voice_$bookId", name) }
    fun bookRate(bookId: Long): Float = sp.getFloat("tts_rate_$bookId", -1f)
    fun setBookRate(bookId: Long, rate: Float) = edit { putFloat("tts_rate_$bookId", rate) }
    var lexiconText: String get() = sp.getString("tts_lexicon", "") ?: ""; set(v) = edit { putString("tts_lexicon", v) }
    val lexicon: List<LexEntry> get() = Lexicon.parse(lexiconText)
    fun setLexicon(entries: List<LexEntry>) { lexiconText = Lexicon.format(entries) }

    // ---------------------------------------------------------------- goals, streaks, plans (#109, #112)
    var goal: Goal
        get() = Goal(sp.getString("goal_type", "minutes") ?: "minutes", sp.getInt("goal_target", 15))
        set(v) = edit { putString("goal_type", v.type); putInt("goal_target", v.target) }
    var frozenDays: Set<Long>
        get() = sp.getStringSet("frozen_days", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
        set(v) = edit { putStringSet("frozen_days", v.map { it.toString() }.toSet()) }
    var plans: List<Plan>
        get() = sp.getStringSet("plans", emptySet())!!.mapNotNull { Plans.decode(it) }.sortedBy { it.startDay }
        set(v) = edit { putStringSet("plans", v.map { Plans.encode(it) }.toSet()) }
    var ramadanSuggested: Int get() = sp.getInt("ramadan_suggested", 0); set(v) = edit { putInt("ramadan_suggested", v) }
    var celebratedStreak: Int get() = sp.getInt("streak_celebrated", 0); set(v) = edit { putInt("streak_celebrated", v) }

    // ---------------------------------------------------------------- audiobooks (#96, #98)
    var audioRecent: List<String>
        get() = (sp.getString("ab_recent", "") ?: "").split('\n').filter { it.isNotBlank() }
        set(v) = edit { putString("ab_recent", v.distinct().take(12).joinToString("\n")) }
    fun audioPos(uri: String): Pair<Int, Long> = sp.getInt("ab_i_${uri.hashCode()}", 0) to sp.getLong("ab_ms_${uri.hashCode()}", 0)
    fun setAudioPos(uri: String, index: Int, ms: Long) { sp.edit().putInt("ab_i_${uri.hashCode()}", index).putLong("ab_ms_${uri.hashCode()}", ms).apply() }
    fun audioTitle(uri: String): String = sp.getString("ab_t_${uri.hashCode()}", "") ?: ""
    fun setAudioTitle(uri: String, t: String) = edit { putString("ab_t_${uri.hashCode()}", t) }
    var audioSpeed: Float get() = sp.getFloat("ab_speed", 1f); set(v) = edit { putFloat("ab_speed", v) }
    fun audioLink(uri: String): Long = sp.getLong("ab_book_${uri.hashCode()}", 0)
    fun setAudioLink(uri: String, bookId: Long) = edit { putLong("ab_book_${uri.hashCode()}", bookId) }
    fun audioAnchors(uri: String): String = sp.getString("ab_sync_${uri.hashCode()}", "") ?: ""
    fun setAudioAnchors(uri: String, s: String) = edit { putString("ab_sync_${uri.hashCode()}", s) }
}

/**
 * Reading sessions and finished books (#108, #111, #112, #114). Own DB file `sutoor_stats.db` (NOT the shared Db.kt):
 * v1 sessions + finished; v2 adds `profile` (Track A family profiles — every query is scoped to the active profile).
 */
class StatsDb(context: Context) : SQLiteOpenHelper(context, "sutoor_stats.db", null, 2) {
    private val _changes = MutableStateFlow(0L)
    val changes: StateFlow<Long> = _changes

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE sessions(id INTEGER PRIMARY KEY AUTOINCREMENT, book_id INTEGER NOT NULL, start INTEGER NOT NULL, end INTEGER NOT NULL,
            seconds INTEGER NOT NULL, pages INTEGER NOT NULL, words INTEGER NOT NULL, lang TEXT, day INTEGER NOT NULL, profile INTEGER NOT NULL DEFAULT 0)""",
        )
        db.execSQL("CREATE INDEX sessions_day ON sessions(day)")
        db.execSQL("CREATE INDEX sessions_book ON sessions(book_id)")
        db.execSQL("CREATE TABLE finished(book_id INTEGER NOT NULL, day INTEGER NOT NULL, profile INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(book_id, profile))")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE sessions ADD COLUMN profile INTEGER NOT NULL DEFAULT 0")
            db.execSQL("CREATE TABLE finished2(book_id INTEGER NOT NULL, day INTEGER NOT NULL, profile INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(book_id, profile))")
            db.execSQL("INSERT INTO finished2(book_id, day) SELECT book_id, day FROM finished")
            db.execSQL("DROP TABLE finished"); db.execSQL("ALTER TABLE finished2 RENAME TO finished")
        }
    }

    private fun profile() = app.sutoor.reader.plus.TrackDProfile.current()

    fun add(s: Session): Long {
        val id = writableDatabase.insert("sessions", null, ContentValues().apply {
            put("book_id", s.bookId); put("start", s.start); put("end", s.end); put("seconds", s.seconds); put("pages", s.pages)
            put("words", s.words); put("lang", s.lang); put("day", s.day); put("profile", profile())
        })
        _changes.value = System.nanoTime(); return id
    }

    fun sessions(fromDay: Long = Long.MIN_VALUE, bookId: Long? = null): List<Session> {
        val where = StringBuilder("day>=? AND profile=?"); val args = mutableListOf(fromDay.toString(), profile().toString())
        if (bookId != null) { where.append(" AND book_id=?"); args += bookId.toString() }
        return readableDatabase.rawQuery("SELECT id, book_id, start, end, seconds, pages, words, lang, day FROM sessions WHERE $where ORDER BY start", args.toTypedArray()).use { c ->
            val out = ArrayList<Session>(c.count)
            while (c.moveToNext()) out += Session(c.getLong(0), c.getLong(1), c.getLong(2), c.getLong(3), c.getInt(4), c.getInt(5), c.getInt(6), if (c.isNull(7)) null else c.getString(7), c.getLong(8))
            out
        }
    }

    fun markFinished(bookId: Long, day: Long) {
        writableDatabase.execSQL("INSERT OR IGNORE INTO finished(book_id, day, profile) VALUES(?, ?, ?)", arrayOf<Any>(bookId, day, profile())); _changes.value = System.nanoTime()
    }

    fun finished(): List<Pair<Long, Long>> = readableDatabase.rawQuery("SELECT book_id, day FROM finished WHERE profile=? ORDER BY day", arrayOf(profile().toString())).use { c ->
        val out = ArrayList<Pair<Long, Long>>(); while (c.moveToNext()) out += c.getLong(0) to c.getLong(1); out
    }

    /** Wipe (used by "delete all my data" when the integrator wires it). */
    fun clear() { writableDatabase.execSQL("DELETE FROM sessions"); writableDatabase.execSQL("DELETE FROM finished"); _changes.value = System.nanoTime() }
}
