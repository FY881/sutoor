package app.sutoor.reader.integration

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R
import app.sutoor.reader.app
import app.sutoor.reader.data.Book
import app.sutoor.reader.library.TagColors
import app.sutoor.reader.library.TrackA
import app.sutoor.reader.stats.TrackDStats
import app.sutoor.reader.surprises.BadgeCard
import app.sutoor.reader.surprises.Comeback
import app.sutoor.reader.surprises.ComebackChip
import app.sutoor.reader.surprises.DayCard
import app.sutoor.reader.surprises.Days
import app.sutoor.reader.surprises.GreetingLine
import app.sutoor.reader.surprises.Milestones
import app.sutoor.reader.surprises.SeasonalSuggest
import app.sutoor.reader.surprises.SeasonalSuggestCard
import app.sutoor.reader.surprises.Streak
import app.sutoor.reader.surprises.Surprise
import app.sutoor.reader.surprises.SurprisePrefs
import app.sutoor.reader.surprises.ThousandCard
import app.sutoor.reader.ui.TextInputDialog
import app.sutoor.reader.ui.design.DesignPrefs
import app.sutoor.reader.ui.design.DesignStrings
import app.sutoor.reader.ui.design.SeasonalCalendar
import app.sutoor.reader.ui.glass.Glass
import app.sutoor.reader.ui.glass.GlassCard
import app.sutoor.reader.ui.glass.GlassChip
import app.sutoor.reader.ui.glass.GlassTextAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** One card the library shows above its list (at most one at a time, each shown once). */
sealed class Highlight {
    data class Seasonal(val key: String, val themeId: String) : Highlight()
    data class Day(val id: String, val onceKey: String) : Highlight()
    data class Badge(val days: Int) : Highlight()
    data object Thousand : Highlight()
    data class ComebackBook(val bookId: Long) : Highlight()
}

/**
 * [integrator] Library-side surprises (Track E §7) fed by Track D stats and Track A's library:
 * seasonal suggestion (#149), book/Arabic day (#17), streak badge (#146), first 1000 pages (#3), comeback (#12),
 * greeting (#11). Pure choice in [pick] (unit-tested); every card honours its own switch in Surprises settings.
 */
object LibraryHighlights {
    data class Inputs(
        val today: LocalDate,
        val seasonalEnabled: Boolean, val seasonAnswered: (String) -> Boolean,
        val dayOn: Boolean, val dayShown: (String) -> Boolean,
        val streakOn: Boolean, val streak: Int, val lastBadge: Int,
        val thousandOn: Boolean, val totalPages: Int, val thousandShown: Boolean,
        val comebackOn: Boolean, val books: List<Book>, val comebackShown: Set<Long>, val now: Long,
    )

    fun pick(i: Inputs): Highlight? {
        SeasonalSuggest.shouldSuggest(i.today, i.seasonalEnabled, i.seasonAnswered)?.let { key ->
            SeasonalCalendar.seasonalThemeId(i.today)?.let { return Highlight.Seasonal(key, it) }
        }
        if (i.dayOn) Days.key(i.today)?.let { k -> if (!i.dayShown(k)) return Highlight.Day(Days.today(i.today)!!, k) }
        if (i.streakOn) Streak.newBadge(i.lastBadge, i.streak)?.let { return Highlight.Badge(it) }
        if (i.thousandOn && Milestones.thousandPages(i.totalPages, i.thousandShown)) return Highlight.Thousand
        if (i.comebackOn) Comeback.pick(i.books.filter { !it.inTrash && !it.missing }.map { Comeback.Candidate(it.id, it.lastReadAt, it.progression) }, i.now, i.comebackShown)
            ?.let { return Highlight.ComebackBook(it.bookId) }
        return null
    }

    private fun shownSet(sp: SurprisePrefs) = sp.string("comeback_shown").split(',').mapNotNull { it.toLongOrNull() }.toSet()

    fun inputs(c: Context, books: List<Book>): Inputs {
        val sp = SurprisePrefs.get(c); val dp = DesignPrefs.get(c)
        val snap = runCatching { TrackDStats.snapshot(c) }.getOrNull()
        return Inputs(
            today = LocalDate.now(),
            seasonalEnabled = dp.value.seasonal && sp.isOn(Surprise.SEASONAL),
            seasonAnswered = { k -> dp.flag("season_ok_$k") || dp.flag("season_no_$k") },
            dayOn = sp.isOn(Surprise.DAYS), dayShown = { k -> sp.once(k) },
            streakOn = sp.isOn(Surprise.STREAK), streak = snap?.streak?.current ?: 0, lastBadge = sp.int("badge_last", 0),
            thousandOn = sp.isOn(Surprise.THOUSAND), totalPages = snap?.totalPages ?: 0, thousandShown = sp.once("thousand"),
            comebackOn = sp.isOn(Surprise.COMEBACK), books = books, comebackShown = shownSet(sp), now = System.currentTimeMillis(),
        )
    }

    /** Remembers that a card was seen so it never comes back. */
    fun dismiss(c: Context, h: Highlight, accepted: Boolean = false) {
        val sp = SurprisePrefs.get(c); val dp = DesignPrefs.get(c)
        when (h) {
            is Highlight.Seasonal -> { dp.setFlag(if (accepted) "season_ok_${h.key}" else "season_no_${h.key}"); if (accepted) dp.bump() }
            is Highlight.Day -> sp.markOnce(h.onceKey)
            is Highlight.Badge -> sp.putInt("badge_last", h.days)
            Highlight.Thousand -> sp.markOnce("thousand")
            is Highlight.ComebackBook -> sp.putString("comeback_shown", (shownSet(sp) + h.bookId).joinToString(","))
        }
    }
}

@Composable
fun LibraryHighlightsHeader(books: List<Book>, onOpen: (Book) -> Unit) {
    val ctx = LocalContext.current
    var h by remember { mutableStateOf<Highlight?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick, books.size) { h = withContext(Dispatchers.IO) { runCatching { LibraryHighlights.pick(LibraryHighlights.inputs(ctx, books)) }.getOrNull() } }
    val greet = remember { SurprisePrefs.get(ctx).isOn(Surprise.GREETING) }
    if (!greet && h == null) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
        if (greet) GreetingLine(null)
        val cur = h ?: return@Column
        Spacer(Modifier.height(8.dp))
        fun done(accepted: Boolean = false) { LibraryHighlights.dismiss(ctx, cur, accepted); h = null; tick++ }
        when (cur) {
            is Highlight.Seasonal -> SeasonalSuggestCard(stringResource(DesignStrings.theme(cur.themeId)), onTry = { done(true) }, onLater = { done(false) })
            is Highlight.ComebackBook -> books.firstOrNull { it.id == cur.bookId }?.let { b -> ComebackChip(b.title) { done(); onOpen(b) } }
            else -> GlassCard(Modifier.fillMaxWidth(), elevation = 6.dp) {
                when (cur) {
                    is Highlight.Day -> DayCard(cur.id)
                    is Highlight.Badge -> BadgeCard(cur.days)
                    else -> ThousandCard()
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { GlassTextAction(stringResource(R.string.e_dismiss), { done() }) }
            }
        }
    }
}

/** [integrator] Track A #10: tag chips under a quote (create a tag in place). */
@Composable
fun QuoteTagsRow(annId: Long) {
    if (!TrackA.ready) return
    var tick by remember { mutableIntStateOf(0) }
    val tags = remember(tick) { runCatching { TrackA.store.tags() }.getOrDefault(emptyList()) }
    val mine = remember(tick, annId) { runCatching { TrackA.store.annTags()[annId].orEmpty() }.getOrDefault(emptySet()) }
    var adding by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.g_tags), style = Glass.type.footnote, color = Glass.colors.textSecondary)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tags.forEach { t ->
                GlassChip(t.id in mine, { TrackA.store.setAnnTag(annId, t.id, t.id !in mine); tick++ }, t.name,
                    leading = { Box(Modifier.size(10.dp).clip(CircleShape).background(Color(t.color))); Spacer(Modifier.width(6.dp)) })
            }
            GlassChip(false, { adding = true }, "+ " + stringResource(R.string.g_new_tag))
        }
    }
    if (adding) TextInputDialog(stringResource(R.string.g_new_tag), "", { adding = false }) { n ->
        if (n.isNotBlank()) {
            val color = TagColors.palette[(tags.size) % TagColors.palette.size].toInt()
            val id = TrackA.store.createTag(n.trim(), color)
            TrackA.store.setAnnTag(annId, id, true); tick++
        }
    }
}

/**
 * [integrator] #144 adaptive library: on wide windows the section drawer becomes a permanent start pane (mirrors in
 * RTL through Row); on phones it stays the familiar modal drawer.
 */
@Composable
fun LibraryFrame(wide: Boolean, drawerState: androidx.compose.material3.DrawerState, drawerContent: @Composable () -> Unit, content: @Composable () -> Unit) {
    if (wide) {
        Row(Modifier.fillMaxSize()) {
            drawerContent()
            Box(Modifier.weight(1f).fillMaxHeight()) { content() }
        }
    } else {
        androidx.compose.material3.ModalNavigationDrawer(drawerState = drawerState, scrimColor = Color.Black.copy(alpha = 0.45f), drawerContent = drawerContent, content = content)
    }
}
