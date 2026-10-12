package app.sutoor.reader.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R
import app.sutoor.reader.tts.PlusBadge
import app.sutoor.reader.tts.SectionTitle
import app.sutoor.reader.ui.glass.*
import java.time.LocalDate
import java.time.format.TextStyle as JTextStyle

data class SessionRow(val title: String, val day: Long, val minutes: Int, val pages: Int)

/** Everything the stats page shows (built from [StatsSnapshot] by [StatsModels.build]; fixed in screenshot tests). */
data class StatsModel(
    val today: Long,
    val todayMinutes: Int,
    val todayPages: Int,
    val goal: Goal,
    val goalProgress: Float,
    val goalMet: Boolean,
    val streak: Streaks.Result,
    val week: List<Pair<Long, Int>>,
    val heat: List<Pair<Long, Int>>,
    val year: YearSummary,
    val hijriYear: YearSummary?,
    val plans: List<Pair<Plan, PlanStatus>>,
    val sessions: List<SessionRow>,
    val wpm: Int?,
    val plus: Boolean,
    val hijriToday: String?,
    val ramadanDays: Int?,       // days until Ramadan (0 = in Ramadan), null = unknown / far
)

object StatsModels {
    fun build(s: StatsSnapshot, plus: Boolean, titleOf: (Long) -> String, arabic: Boolean, plans: List<Plan>, planDone: (Plan) -> Int): StatsModel {
        val t = s.todayTotal
        val yearOf = { d: Long -> LocalDate.ofEpochDay(d).year }
        val year = YearMath.summary(LocalDate.ofEpochDay(s.today).year, s.sessions, s.finished, yearOf, s.streak.best)
        val h = IslamicCalendar.of(s.today)
        val hYear = h?.let { hd -> YearMath.summary(hd.year, s.sessions, s.finished, { d -> IslamicCalendar.of(d)?.year ?: 0 }, s.streak.best) }
        val ram = IslamicCalendar.nextRamadan(s.today)?.let { IslamicCalendar.daysUntil(s.today, it) }?.takeIf { it <= 60 }
        return StatsModel(
            s.today, (t?.seconds ?: 0) / 60, t?.pages ?: 0, s.goal, s.goal.progress(t), s.goal.met(t), s.streak,
            weekMinutes(s.totals, s.today), Heatmap.levels(s.totals, s.today - 7 * 26 + 1, s.today), year, hYear,
            plans.map { it to Plans.status(it, planDone(it), s.today) },
            s.sessions.sortedByDescending { it.start }.take(15).map { SessionRow(titleOf(it.bookId), it.day, it.seconds / 60, it.pages) },
            SessionMath.wpm(s.sessions, null), plus, h?.let { IslamicCalendar.format(it, arabic) }, ram,
        )
    }
}

interface StatsActions {
    fun editGoal() {}
    fun addPlan(type: String) {}
    fun deletePlan(p: Plan) {}
    fun shareYear(hijri: Boolean) {}
    fun plusInfo() {}
    fun deleteAll() {}
}

@Composable
fun StatsContent(m: StatsModel, a: StatsActions, modifier: Modifier = Modifier) {
    val c = Glass.colors
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        // Today + goal ring
        GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp), onClick = { a.editGoal() }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GoalRing(m.goalProgress, Modifier.size(84.dp))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.d_today), style = Glass.type.footnote, color = c.textSecondary)
                    Text(stringResource(R.string.d_minutes_n, m.todayMinutes) + " · " + stringResource(R.string.d_pages_n, m.todayPages), style = Glass.type.title3, color = c.text)
                    val goalTxt = if (m.goal.type == "pages") stringResource(R.string.d_goal_pages, m.goal.target) else stringResource(R.string.d_goal_minutes, m.goal.target)
                    Text(goalTxt, style = Glass.type.callout, color = c.textSecondary)
                    val left = if (m.goal.type == "pages") m.goal.target - m.todayPages else m.goal.target - m.todayMinutes
                    Text(if (m.goalMet) stringResource(R.string.d_goal_done) else stringResource(R.string.d_goal_left, left.coerceAtLeast(0)), style = Glass.type.footnote, color = c.accent)
                }
            }
        }
        // Streak
        GlassCard(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🔥", style = Glass.type.title1)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.d_streak_days, m.streak.current), style = Glass.type.title3, color = c.text)
                    Text(stringResource(R.string.d_streak_best, m.streak.best) + " · " + stringResource(R.string.d_freeze_bank, m.streak.bank), style = Glass.type.footnote, color = c.textSecondary)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.d_freeze_note), style = Glass.type.caption, color = c.textTertiary)
        }
        // Week bars
        SectionTitle(stringResource(R.string.d_week))
        GlassCard(Modifier.fillMaxWidth()) { WeekBars(m.week, m.today) }
        m.wpm?.let { Text(stringResource(R.string.d_wpm, it), style = Glass.type.footnote, color = c.textSecondary, modifier = Modifier.padding(top = 6.dp)) }

        // Plans + Hijri
        SectionTitle(stringResource(R.string.d_plans))
        m.hijriToday?.let { Text(stringResource(R.string.d_hijri_today, it), style = Glass.type.footnote, color = c.textSecondary) }
        m.ramadanDays?.let { d -> Text(if (d == 0) stringResource(R.string.d_ramadan_now) else stringResource(R.string.d_ramadan_in, d), style = Glass.type.footnote, color = c.accent, modifier = Modifier.padding(bottom = 6.dp)) }
        m.plans.forEach { (p, st) -> PlanCard(p, st, a) }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassChip(selected = false, onClick = { a.addPlan("yearly_books") }, label = "+ " + stringResource(R.string.d_plan_add_yearly))
            GlassChip(selected = false, onClick = { a.addPlan("ramadan") }, label = "+ " + stringResource(R.string.d_plan_add_ramadan))
        }
        GlassChip(selected = false, onClick = { a.addPlan("book_by_date") }, label = "+ " + stringResource(R.string.d_plan_add_book), modifier = Modifier.padding(top = 8.dp))

        // Heatmap + year (Plus)
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(R.string.d_heatmap)); if (!m.plus) PlusBadge(Modifier.padding(start = 8.dp, top = 10.dp))
        }
        GlassCard(Modifier.fillMaxWidth(), onClick = if (m.plus) null else ({ a.plusInfo() })) { HeatGrid(m.heat, locked = !m.plus) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(R.string.d_year_card)); if (!m.plus) PlusBadge(Modifier.padding(start = 8.dp, top = 10.dp))
        }
        YearCard(m.year, false, locked = !m.plus, onShare = { if (m.plus) a.shareYear(false) else a.plusInfo() })
        m.hijriYear?.let { Spacer(Modifier.height(10.dp)); YearCard(it, true, locked = !m.plus, onShare = { if (m.plus) a.shareYear(true) else a.plusInfo() }) }

        // Sessions
        SectionTitle(stringResource(R.string.d_sessions))
        if (m.sessions.isEmpty()) Text(stringResource(R.string.d_no_sessions), style = Glass.type.body, color = c.textSecondary)
        else GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 6.dp)) {
            m.sessions.forEach { s ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(s.title, style = Glass.type.callout, color = c.text, maxLines = 1)
                    Text(stringResource(R.string.d_session_line, dayLabel(s.day, m.today), stringResource(R.string.d_minutes_n, s.minutes), s.pages), style = Glass.type.caption, color = c.textSecondary)
                }
            }
        }
        Text(stringResource(R.string.d_privacy_note), style = Glass.type.caption, color = c.textTertiary, modifier = Modifier.padding(top = 14.dp))
        GlassTextAction(stringResource(R.string.d_delete_stats), { a.deleteAll() })
        Spacer(Modifier.height(28.dp))
    }
}

/** Number in the UI locale's digits (Arabic-Indic for Arabic), matching the %d strings. */
@Composable
fun Int.loc(): String = String.format(LocalConfiguration.current.locales[0], "%d", this)

@Composable
fun dateLabel(day: Long): String = LocalDate.ofEpochDay(day).format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(LocalConfiguration.current.locales[0]))

@Composable
fun dayLabel(day: Long, today: Long): String {
    if (day == today) return stringResource(R.string.d_today)
    val loc = LocalConfiguration.current.locales[0]
    val d = LocalDate.ofEpochDay(day)
    return d.dayOfWeek.getDisplayName(JTextStyle.SHORT, loc) + " " + d.dayOfMonth.loc()
}

@Composable
fun GoalRing(progress: Float, modifier: Modifier = Modifier) {
    val c = Glass.colors
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.minDimension * 0.12f
            val s = Size(size.minDimension - w, size.minDimension - w)
            val o = Offset((size.width - s.width) / 2, (size.height - s.height) / 2)
            drawArc(c.text.copy(alpha = 0.10f), 0f, 360f, false, o, s, style = Stroke(w))
            drawArc(Brush.sweepGradient(listOf(c.accent, c.accent.copy(alpha = 0.7f), c.accent)), -90f, 360f * progress.coerceIn(0f, 1f), false, o, s, style = Stroke(w, cap = StrokeCap.Round))
        }
        Text(String.format(LocalConfiguration.current.locales[0], "%d%%", (progress * 100).toInt()), style = Glass.type.headline, color = c.text)
    }
}

@Composable
private fun WeekBars(week: List<Pair<Long, Int>>, today: Long) {
    val c = Glass.colors
    val max = (week.maxOfOrNull { it.second } ?: 0).coerceAtLeast(10)
    val loc = LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        week.forEach { (d, mins) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (mins > 0) mins.loc() else "", style = Glass.type.caption, color = c.textSecondary)
                Box(Modifier.padding(vertical = 4.dp).width(18.dp).height((86f * mins / max).coerceAtLeast(3f).dp).clip(RoundedCornerShape(6.dp))
                    .background(if (d == today) c.accent else c.accent.copy(alpha = 0.45f)))
                Text(LocalDate.ofEpochDay(d).dayOfWeek.getDisplayName(JTextStyle.NARROW, loc), style = Glass.type.caption, color = if (d == today) c.accent else c.textSecondary, textAlign = TextAlign.Center)
            }
        }
    }
}

/** 26 weeks × 7 days, newest column at the reading-direction end (mirrored for RTL). */
@Composable
fun HeatGrid(heat: List<Pair<Long, Int>>, locked: Boolean) {
    val c = Glass.colors
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box {
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val cols = (heat.size + 6) / 7
            val gap = 3.dp.toPx()
            val cell = minOf((size.width - gap * (cols - 1)) / cols, (size.height - gap * 6) / 7)
            heat.forEachIndexed { i, (_, lvl) ->
                val col = i / 7; val row = i % 7
                val x = if (rtl) size.width - (col + 1) * (cell + gap) + gap else col * (cell + gap)
                val alpha = if (locked) 0.08f + 0.04f * (i % 3) else when (lvl) { 0 -> 0.08f; 1 -> 0.3f; 2 -> 0.5f; 3 -> 0.72f; else -> 1f }
                drawRoundRect(if (lvl == 0 || locked) c.text.copy(alpha = alpha) else c.accent.copy(alpha = alpha), Offset(x, row * (cell + gap)), Size(cell, cell), CornerRadius(cell * 0.25f))
            }
        }
        if (locked) Text(stringResource(R.string.d_plus_only), style = Glass.type.callout, color = c.text, modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(50)).background(c.tintStrong).padding(horizontal = 14.dp, vertical = 6.dp))
    }
}

@Composable
fun YearCard(y: YearSummary, hijri: Boolean, locked: Boolean, onShare: () -> Unit) {
    val c = Glass.colors
    GlassCard(Modifier.fillMaxWidth(), tint = c.accent.copy(alpha = if (c.dark) 0.30f else 0.16f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.d_year_card), style = Glass.type.footnote, color = c.textSecondary)
                Text(if (hijri) "${y.year.loc()} هـ" else y.year.loc(), style = Glass.type.title2, color = c.text)
                Text(stringResource(if (hijri) R.string.d_year_hijri else R.string.d_year_greg), style = Glass.type.caption, color = c.textSecondary)
            }
            GlassTextAction(stringResource(R.string.d_share), onShare)
        }
        Spacer(Modifier.height(10.dp))
        val items = listOf(
            y.minutes to R.string.d_year_minutes, y.pages to R.string.d_year_pages, y.booksFinished to R.string.d_year_books,
            y.activeDays to R.string.d_year_days, y.bestStreak to R.string.d_year_streak,
        )
        items.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                row.forEach { (v, l) ->
                    Column(Modifier.weight(1f)) {
                        Text(if (locked) "—" else v.loc(), style = Glass.type.title3, color = c.accent)
                        Text(stringResource(l), style = Glass.type.caption, color = c.textSecondary)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun PlanCard(p: Plan, st: PlanStatus, a: StatsActions) {
    val c = Glass.colors
    GlassCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), onLongClick = { a.deletePlan(p) }, onClick = {}) {
        val title = when (p.type) {
            "yearly_books" -> stringResource(R.string.d_plan_yearly, p.target, p.title)
            "ramadan" -> stringResource(R.string.d_plan_ramadan, p.title)
            else -> stringResource(R.string.d_plan_book_by, p.title, dateLabel(p.endDay))
        }
        Text(title, style = Glass.type.headline, color = c.text)
        Spacer(Modifier.height(6.dp))
        GlassProgress(st.fraction, Modifier.fillMaxWidth(), height = 6.dp)
        Spacer(Modifier.height(6.dp))
        Row {
            Text(stringResource(R.string.d_plan_status, st.done, st.target, st.daysLeft), style = Glass.type.caption, color = c.textSecondary, modifier = Modifier.weight(1f))
            if (!st.finished) Text(stringResource(R.string.d_plan_daily, st.dailyTarget), style = Glass.type.caption, color = c.accent)
        }
        Text(stringResource(if (st.onTrack) R.string.d_plan_on_track else R.string.d_plan_behind), style = Glass.type.caption, color = if (st.onTrack) c.accent else c.textSecondary)
    }
}

/** #114 per-book stats for "About document" (and the reader menu). */
@Composable
fun BookStatsCard(s: BookStats, modifier: Modifier = Modifier) {
    val c = Glass.colors
    GlassCard(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.d_book_stats), style = Glass.type.headline, color = c.text)
        Spacer(Modifier.height(8.dp))
        if (s.sessions == 0) { Text(stringResource(R.string.d_book_none), style = Glass.type.footnote, color = c.textSecondary); return@GlassCard }
        val rows = listOfNotNull(
            stringResource(R.string.d_book_total) to stringResource(R.string.d_minutes_n, s.seconds / 60),
            stringResource(R.string.d_book_sessions) to s.sessions.loc(),
            s.wpm?.let { stringResource(R.string.d_book_speed) to stringResource(R.string.d_wpm, it) },
            s.etaDays?.let { stringResource(R.string.d_book_eta) to stringResource(R.string.d_book_eta_days, it) },
            s.firstDay?.let { stringResource(R.string.d_book_first) to dateLabel(it) },
        )
        rows.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(k, style = Glass.type.callout, color = c.textSecondary, modifier = Modifier.weight(1f))
                Text(v, style = Glass.type.callout, color = c.text)
            }
        }
    }
}
