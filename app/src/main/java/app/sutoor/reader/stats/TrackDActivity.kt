package app.sutoor.reader.stats

import app.sutoor.reader.BuildConfig
import app.sutoor.reader.ai.AiSettingsModel
import app.sutoor.reader.ai.AiSettingsContent
import app.sutoor.reader.ai.AiSettingsActions
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import app.sutoor.reader.R
import app.sutoor.reader.ai.AiClient
import app.sutoor.reader.ai.AiPresets
import app.sutoor.reader.ai.KeyVault
import app.sutoor.reader.app
import app.sutoor.reader.plus.DebugEntitlements
import app.sutoor.reader.plus.Plus
import app.sutoor.reader.plus.PlusFeature
import app.sutoor.reader.reader.ReaderActivity
import app.sutoor.reader.tts.*
import app.sutoor.reader.ui.SutoorTheme
import app.sutoor.reader.ui.glass.*
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * [track-d] Hub "Listening, AI & stats": Stats (#108–#112), Listening (#91, #93, #97, #94), AI settings (#106, provider,
 * own key, dialect, quota) and Audiobooks (#96, #98). Opened from Settings and the library (integrator hook) with
 * `TrackDActivity.intent(ctx, "stats" | "listen" | "ai" | "audiobooks")`.
 */
class TrackDActivity : AppCompatActivity() {
    companion object {
        fun intent(c: Context, page: String = "stats") = Intent(c, TrackDActivity::class.java).putExtra("page", page)
        val pages = listOf("stats", "listen", "ai", "audiobooks")
    }

    private var audio: AudiobookController? = null
    private val controller = mutableStateOf<MediaController?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val start = pages.indexOf(intent.getStringExtra("page") ?: "stats").coerceAtLeast(0)
        setContent {
            val s by app.prefs.app.collectAsState()
            SutoorTheme(appTheme = s.appTheme, dynamic = s.dynamicColor, accent = s.accent) { Hub(start) }
        }
    }

    private fun ensureAudio() { if (audio == null) audio = AudiobookController(this) { controller.value = it } }

    override fun onStop() {
        super.onStop()
        val c = controller.value
        // Free: audiobooks play while the screen is open; Plus keeps playing in the background (lock screen, headset).
        if (c != null && c.isPlaying && !Plus.of(this).has(PlusFeature.AUDIOBOOK_BACKGROUND)) c.pause()
    }

    override fun onDestroy() { audio?.release(); super.onDestroy() }

    @Composable
    private fun Hub(start: Int) {
        var tab by rememberSaveable { mutableIntStateOf(start) }
        GlassBackdrop {
            Column(Modifier.fillMaxSize()) {
                GlassTopBar(
                    title = { Text(stringResource(R.string.d_hub_title), maxLines = 1) },
                    navigation = { GlassBarIcon(onClick = { finish() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } },
                    bottom = {
                        GlassSegmented(
                            listOf(stringResource(R.string.d_tab_stats), stringResource(R.string.d_tab_listen), stringResource(R.string.d_tab_ai), stringResource(R.string.d_tab_audiobooks)),
                            tab, { tab = it }, Modifier.padding(horizontal = 10.dp),
                        )
                    },
                )
                Box(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
                    when (tab) {
                        0 -> StatsPage()
                        1 -> ListenPage()
                        2 -> AiPage()
                        else -> { LaunchedEffect(Unit) { ensureAudio() }; AudiobookPage() }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ stats
    @Composable
    private fun StatsPage() {
        val ctx = LocalContext.current
        val db = TrackD.db(ctx); val prefs = TrackD.prefs(ctx)
        val changes by db.changes.collectAsState()
        val tick by prefs.tick.collectAsState()
        val plus by Plus.of(ctx).isPlus.collectAsState()
        var goalDialog by remember { mutableStateOf(false) }
        var planDialog by remember { mutableStateOf<String?>(null) }
        val books = remember(changes) { app.repo.books.value }
        val model = remember(changes, tick, plus) {
            val snap = TrackDStats.snapshot(ctx)
            StatsModels.build(snap, plus, { id -> books.firstOrNull { it.id == id }?.title ?: "—" }, resources.configuration.locales[0].language == "ar", prefs.plans) { p ->
                when (p.type) {
                    "yearly_books" -> snap.finished.count { it.second in p.startDay..p.endDay }
                    else -> books.firstOrNull { it.id == p.bookId }?.let { (it.progression * p.target).toInt() } ?: 0
                }
            }
        }
        StatsContent(model, object : StatsActions {
            override fun editGoal() { goalDialog = true }
            override fun addPlan(type: String) { planDialog = type }
            override fun deletePlan(p: Plan) { prefs.plans = prefs.plans.filter { it.id != p.id } }
            override fun shareYear(hijri: Boolean) { YearShare.share(this@TrackDActivity, if (hijri) model.hijriYear ?: model.year else model.year, hijri) }
            override fun plusInfo() { Toast.makeText(ctx, R.string.d_plus_only, Toast.LENGTH_SHORT).show() }
            override fun deleteAll() { db.clear(); prefs.frozenDays = emptySet() }
        })
        if (goalDialog) GoalDialog(prefs.goal, { prefs.goal = it; goalDialog = false }, { goalDialog = false })
        planDialog?.let { type -> PlanDialog(type, books.filter { !it.inTrash }.map { it.id to it.title }, { p -> prefs.plans = prefs.plans.filter { it.id != p.id } + p; planDialog = null }, { planDialog = null }) }
    }

    // ------------------------------------------------------------------------------------------------ listening
    @Composable
    private fun ListenPage() {
        val ctx = LocalContext.current
        val prefs = TrackD.prefs(ctx)
        val tick by prefs.tick.collectAsState()
        val plus by Plus.of(ctx).isPlus.collectAsState()
        var voices by remember { mutableStateOf<List<VoiceInfo>>(emptyList()) }
        DisposableEffect(Unit) {
            var t: TextToSpeech? = null
            t = TextToSpeech(ctx.applicationContext) { st ->
                if (st == TextToSpeech.SUCCESS) voices = VoiceRanker.rank(t?.voices.orEmpty().filter { v -> v.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true }
                    .map { VoiceInfo(it.name, it.locale.toLanguageTag(), it.quality, it.isNetworkConnectionRequired, true) }, "ar")
            }
            probe = t
            onDispose { runCatching { t.shutdown() }; probe = null }
        }
        val m = remember(tick, plus, voices) {
            ListenModel("ar", voices, prefs.defaultArabicVoice, null, null, prefs.langSwitch, prefs.skipFootnotes, prefs.skipHeadings, prefs.sentenceHighlight, prefs.backgroundTts, plus, lexicon = prefs.lexicon)
        }
        ListenContent(m, listenActions, inBook = false)
    }

    private var probe: TextToSpeech? = null
    private val listenActions = object : ListenActions {
        private val p get() = TrackD.prefs(this@TrackDActivity)
        override fun setVoice(name: String, forBook: Boolean) { p.defaultArabicVoice = name }
        override fun testVoice(name: String) { probe?.let { e -> e.voices?.firstOrNull { it.name == name }?.let { e.voice = it }; e.speak(getString(R.string.d_voice_sample), TextToSpeech.QUEUE_FLUSH, null, "t") } }
        override fun installVoices() { runCatching { startActivity(Intent("com.android.settings.TTS_SETTINGS")) }.onFailure { runCatching { startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) } } }
        override fun setLangSwitch(v: Boolean) { p.langSwitch = v }
        override fun setSkipNotes(v: Boolean) { p.skipFootnotes = v }
        override fun setSkipHeadings(v: Boolean) { p.skipHeadings = v }
        override fun setSentenceHl(v: Boolean) { p.sentenceHighlight = v }
        override fun setBackground(v: Boolean) { p.backgroundTts = v; TrackDPermissions.askNotifications(this@TrackDActivity) }
        override fun addLex(word: String, say: String) { p.setLexicon(p.lexicon.filter { it.word != word } + LexEntry(word, say)) }
        override fun removeLex(word: String) { p.setLexicon(p.lexicon.filter { it.word != word }) }
        override fun plusInfo() { Toast.makeText(this@TrackDActivity, R.string.d_plus_only, Toast.LENGTH_SHORT).show() }
    }

    // ------------------------------------------------------------------------------------------------ AI settings
    @Composable
    private fun AiPage() {
        val ctx = LocalContext.current
        val prefs = TrackD.prefs(ctx)
        val tick by prefs.tick.collectAsState()
        val plus by Plus.of(ctx).isPlus.collectAsState()
        var keyTick by remember { mutableIntStateOf(0) }
        val client = remember(tick, plus, keyTick) { AiClient(ctx) }
        val m = AiSettingsModel(
            enabled = prefs.aiEnabled, provider = prefs.aiProvider, proxyUrl = prefs.aiProxyUrl, preset = prefs.aiPreset, model = client.model(),
            keyPreview = KeyVault.preview(ctx), dialect = prefs.aiDialect, previouslyDays = prefs.previouslyDays, used = client.usedToday(), limit = client.limit(),
            plus = plus, debugBuild = BuildConfig.DEBUG,
        )
        AiSettingsContent(m, object : AiSettingsActions {
            override fun setEnabled(v: Boolean) { prefs.aiEnabled = v }
            override fun setProvider(v: String) { prefs.aiProvider = v }
            override fun setProxyUrl(v: String) { prefs.aiProxyUrl = v }
            override fun setPreset(v: String) { prefs.aiPreset = v; prefs.aiModel = "" }
            override fun setModel(v: String) { prefs.aiModel = v }
            override fun saveKey(v: String) { if (KeyVault.put(ctx, v.trim())) keyTick++ }
            override fun removeKey() { KeyVault.clear(ctx); keyTick++ }
            override fun getKey() { AiPresets.byId(prefs.aiPreset).keyUrl.takeIf { it.isNotBlank() }?.let { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } } }
            override fun setDialect(v: String) { prefs.aiDialect = v }
            override fun setPreviouslyDays(v: Int) { prefs.previouslyDays = v }
            override fun setDebugPlus(v: Boolean) { (Plus.of(ctx) as? DebugEntitlements)?.setDebugPlus(v) }
        })
    }

    // ------------------------------------------------------------------------------------------------ audiobooks
    @Composable
    private fun AudiobookPage() {
        val ctx = LocalContext.current
        val prefs = TrackD.prefs(ctx)
        val tick by prefs.tick.collectAsState()
        val plus by Plus.of(ctx).isPlus.collectAsState()
        val c = controller.value
        var book by remember { mutableStateOf<Audiobook?>(null) }
        var chapters by remember { mutableStateOf<List<AudioChapter>>(emptyList()) }
        var pos by remember { mutableLongStateOf(0L) }
        var dur by remember { mutableLongStateOf(0L) }
        var playing by remember { mutableStateOf(false) }
        var index by remember { mutableIntStateOf(0) }
        var linkDialog by remember { mutableStateOf(false) }
        fun open(b: Audiobook?) {
            if (b == null) return
            book = b
            chapters = if (b.files.size == 1) AudiobookFiles.chapters(ctx, b.files[0]) else emptyList()
            audio?.load(b, chapters)
        }
        val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            uris.forEach { runCatching { contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
            open(AudiobookFiles.fromFiles(ctx, uris))
        }
        val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) { runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }; open(AudiobookFiles.fromFolder(ctx, uri)) }
        }
        LaunchedEffect(c, book) {
            while (c != null) {
                pos = c.currentPosition; dur = c.duration.coerceAtLeast(0); playing = c.isPlaying; index = c.currentMediaItemIndex
                book?.let { audio?.save(it) }
                delay(500)
            }
        }
        val b = book
        val linked = b?.let { prefs.audioLink(it.key) }?.takeIf { it > 0 }?.let { id -> app.repo.book(id) }
        val anchors = remember(b, tick) { b?.let { AudioSyncMap.decode(prefs.audioAnchors(it.key)) } ?: AudioSyncMap(emptyList()) }
        val m = AudiobookModel(
            title = b?.title, fileNames = b?.names.orEmpty(), chapters = chapters, index = index, positionMs = pos, durationMs = dur, playing = playing,
            speed = prefs.audioSpeed, recent = prefs.audioRecent.map { it to prefs.audioTitle(it).ifBlank { "…" } }, linkedTitle = linked?.title, anchors = anchors.anchors.size, plus = plus,
        )
        AudiobookContent(m, object : AudiobookActions {
            override fun pickFiles() = pickFiles.launch(arrayOf("audio/*"))
            override fun pickFolder() = pickFolder.launch(null)
            override fun openRecent(key: String) = open(Audiobook.fromKey(key, prefs.audioTitle(key)))
            override fun toggle() { c?.let { if (it.isPlaying) it.pause() else it.play() } }
            override fun seekBy(ms: Long) { c?.let { it.seekTo((it.currentPosition + ms).coerceAtLeast(0)) } }
            override fun seekTo(ms: Long) { c?.seekTo(ms) }
            override fun chapter(i: Int) { if (chapters.isNotEmpty()) c?.seekTo(chapters[i].startMs) else c?.seekTo(i, 0) }
            override fun speed(v: Float) { prefs.audioSpeed = v; c?.setPlaybackSpeed(v) }
            override fun sleep(min: Int) { AudioSleep.set(c, min) }
            override fun link() { if (plus) linkDialog = true else plusInfo() }
            override fun addAnchor() {
                val bk = b ?: return; val lk = linked ?: return; val p = c ?: return
                prefs.setAudioAnchors(bk.key, AudioSyncMap(anchors.anchors + (AudiobookController.globalMs(p) to lk.progression)).encode())
            }
            override fun openText() {
                val bk = b ?: return; val lk = linked ?: return; val p = c ?: return
                val prog = anchors.progressionAt(AudiobookController.globalMs(p)) ?: return
                p.pause(); audio?.save(bk)
                startActivity(ReaderActivity.intent(ctx, lk.id).putExtra(TrackDReaderExtras.PROGRESSION, prog))
            }
            override fun jumpToText() {
                val lk = linked ?: return; val p = c ?: return
                anchors.msAt(lk.progression)?.let { g -> val (i, ms) = AudiobookController.split(g); p.seekTo(i, ms) }
            }
            override fun plusInfo() { Toast.makeText(ctx, R.string.d_ab_bg_plus, Toast.LENGTH_SHORT).show() }
        })
        if (linkDialog && b != null) {
            val books = app.repo.books.value.filter { !it.inTrash }
            GlassDialog(onDismiss = { linkDialog = false }, title = stringResource(R.string.d_ab_link), confirm = { GlassTextAction(stringResource(R.string.d_close), { linkDialog = false }) }) {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    books.take(200).forEach { bk -> GlassListRow(bk.title, subtitle = bk.author, onClick = { prefs.setAudioLink(b.key, bk.id); linkDialog = false }) }
                }
            }
        }
    }
}

/** Intent extra read by [TrackDReader] to jump after opening from the audiobook (#96). */
object TrackDReaderExtras { const val PROGRESSION = "d_progression" }

/** Sleep timer for audiobooks: pauses the controller after N minutes (0 = off). */
object AudioSleep {
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var r: Runnable? = null
    var endAt = 0L; private set
    fun set(c: Player?, minutes: Int) {
        r?.let { handler.removeCallbacks(it) }; r = null; endAt = 0
        if (c == null || minutes <= 0) return
        endAt = System.currentTimeMillis() + minutes * 60_000L
        r = Runnable { c.pause(); endAt = 0 }.also { handler.postDelayed(it, minutes * 60_000L) }
    }
}

@Composable
fun GoalDialog(g: Goal, onSave: (Goal) -> Unit, onDismiss: () -> Unit) {
    var type by remember { mutableStateOf(g.type) }
    var target by remember { mutableFloatStateOf(g.target.toFloat()) }
    GlassDialog(onDismiss = onDismiss, title = stringResource(R.string.d_goal),
        confirm = { GlassTextAction(stringResource(R.string.d_save), { onSave(Goal(type, target.toInt().coerceAtLeast(1))) }) },
        dismiss = { GlassTextAction(stringResource(R.string.d_cancel), onDismiss) }) {
        Column {
            GlassSegmented(listOf(stringResource(R.string.d_goal_type_minutes), stringResource(R.string.d_goal_type_pages)), if (type == "pages") 1 else 0, { type = if (it == 1) "pages" else "minutes" })
            Spacer(Modifier.height(12.dp))
            Text(if (type == "pages") stringResource(R.string.d_goal_pages, target.toInt()) else stringResource(R.string.d_goal_minutes, target.toInt()), style = Glass.type.headline)
            GlassSlider((target - 5f) / 115f, { target = 5f + it * 115f })
        }
    }
}

@Composable
fun PlanDialog(type: String, books: List<Pair<Long, String>>, onSave: (Plan) -> Unit, onDismiss: () -> Unit) {
    val today = TrackD.today()
    var count by remember { mutableFloatStateOf(12f) }
    var bookId by remember { mutableLongStateOf(books.firstOrNull()?.first ?: 0L) }
    var days by remember { mutableFloatStateOf(30f) }
    val title = stringResource(when (type) { "ramadan" -> R.string.d_plan_add_ramadan; "book_by_date" -> R.string.d_plan_add_book; else -> R.string.d_plan_add_yearly })
    GlassDialog(onDismiss = onDismiss, title = title,
        confirm = {
            GlassTextAction(stringResource(R.string.d_save), {
                val bTitle = books.firstOrNull { it.first == bookId }?.second ?: ""
                val year = LocalDate.ofEpochDay(today).year
                val p = when (type) {
                    "yearly_books" -> Plans.yearly(year, count.toInt(), LocalDate.of(year, 1, 1).toEpochDay(), LocalDate.of(year, 12, 31).toEpochDay())
                    "ramadan" -> IslamicCalendar.nextRamadan(today)?.let { r -> Plans.ramadan(bookId, bTitle, 100, r.first, r.last) }
                    else -> Plan("book-$bookId-$today", "book_by_date", bTitle, 100, bookId, today, today + days.toLong())
                }
                if (p != null && (type == "yearly_books" || bookId > 0)) onSave(p) else onDismiss()
            })
        },
        dismiss = { GlassTextAction(stringResource(R.string.d_cancel), onDismiss) }) {
        Column {
            if (type == "yearly_books") {
                Text(stringResource(R.string.d_books_count) + ": ${count.toInt()}", style = Glass.type.headline)
                GlassSlider((count - 1f) / 99f, { count = 1f + it * 99f })
            } else {
                Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                    books.take(100).forEach { (id, t) -> GlassMenuItem(t, { bookId = id }, checked = id == bookId) }
                }
                if (type == "book_by_date") {
                    Text(LocalDate.ofEpochDay(today + days.toLong()).toString(), style = Glass.type.headline)
                    GlassSlider((days - 3f) / 362f, { days = 3f + it * 362f })
                } else IslamicCalendar.nextRamadan(today)?.let { r ->
                    Text(IslamicCalendar.format(IslamicCalendar.of(r.first)!!, true) + " → " + IslamicCalendar.format(IslamicCalendar.of(r.last)!!, true), style = Glass.type.footnote)
                }
            }
        }
    }
}
