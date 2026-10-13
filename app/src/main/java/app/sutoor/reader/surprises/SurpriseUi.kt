package app.sutoor.reader.surprises

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R
import app.sutoor.reader.modes.ModeController
import app.sutoor.reader.ui.design.DesignGroup
import app.sutoor.reader.ui.design.DesignStrings
import app.sutoor.reader.ui.design.HapticEvent
import app.sutoor.reader.ui.design.Motion
import app.sutoor.reader.ui.design.PlusAccess
import app.sutoor.reader.ui.design.PlusBadge
import app.sutoor.reader.ui.design.SutoorHaptics
import app.sutoor.reader.ui.design.rememberReducedMotion
import app.sutoor.reader.ui.glass.*
import kotlin.math.cos
import kotlin.math.sin

/** §7 — the one place where every surprise can be switched off, plus ambience controls and previews. */
@Composable
fun SurprisesPage() {
    val ctx = LocalContext.current
    val sp = remember { SurprisePrefs.get(ctx) }
    val tick by sp.tick.collectAsState()
    var preview by remember { mutableStateOf<Surprise?>(null) }
    key(tick) {
        DesignGroup {
            GlassSwitchRow(stringResource(R.string.e_sp_master), sp.master(), { sp.setMaster(it) }, subtitle = stringResource(R.string.e_sp_master_sub))
        }
        QuoteOfDayPanel()
        AmbiencePanel()
        GlassSectionTitle(stringResource(R.string.e_page_surprises))
        Surprise.entries.forEach { s ->
            GlassCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), elevation = 2.dp, shape = RoundedCornerShape(18.dp), padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.emoji, style = Glass.type.title3)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(DesignStrings.surprise(s.id)), style = Glass.type.headline, color = Glass.colors.text)
                        Text(stringResource(DesignStrings.surpriseDesc(s.id)), style = Glass.type.footnote, color = Glass.colors.textSecondary)
                    }
                    if (s in previewable) GlassTextAction(stringResource(R.string.e_sp_preview), { preview = s })
                    GlassToggle(sp.rawOn(s), { sp.set(s, it) }, enabled = sp.master())
                }
            }
        }
    }
    preview?.let { p -> SurprisePreview(p) { preview = null } }
}

private val previewable = setOf(Surprise.FINISH, Surprise.STREAK, Surprise.THOUSAND, Surprise.YEAR_RECAP, Surprise.FROM_PAST, Surprise.EASTER_EGGS, Surprise.DAYS, Surprise.GREETING)

@Composable
private fun SurprisePreview(s: Surprise, onClose: () -> Unit) {
    GlassDialog(onDismiss = onClose, title = stringResource(DesignStrings.surprise(s.id)), confirm = { GlassTextAction(stringResource(R.string.e_dismiss), onClose) }) {
        when (s) {
            Surprise.FINISH -> FinishCard(FinishCelebration.summary(312, 14, listOf(stringResource(R.string.e_sample_quote)), ModeController.flags.value.celebrationsAllowed.not()), onRate = {})
            Surprise.STREAK -> BadgeCard(30)
            Surprise.THOUSAND -> ThousandCard()
            Surprise.YEAR_RECAP -> RecapCards(YearRecap.build(emptyList(), 0, 0, emptyList()), "2026")
            Surprise.FROM_PAST -> FromPastCard(stringResource(R.string.e_sample_quote), onClose)
            Surprise.EASTER_EGGS -> KufiEasterEgg()
            Surprise.DAYS -> DayCard("day_arabic")
            Surprise.GREETING -> GreetingLine(null)
            else -> {}
        }
    }
}

// ------------------------------------------------------------------------------------------------ ambience

@Composable
fun AmbiencePanel() {
    val playing by Ambience.playing.collectAsState()
    val flags by ModeController.flags.collectAsState()
    var vol by remember { mutableFloatStateOf(Ambience.volume) }
    DesignGroup(stringResource(R.string.e_amb_title)) {
        if (!flags.ambienceAllowed) Text(stringResource(R.string.e_amb_blocked), style = Glass.type.footnote, color = Glass.colors.accent)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AmbientSound.entries.forEach { s ->
                val on = playing == s
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) Glass.colors.accent.copy(alpha = 0.25f) else Glass.colors.tintThin)
                    .clickable(enabled = flags.ambienceAllowed) { if (on) Ambience.stop() else Ambience.play(s, vol) }.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(s.emoji, style = Glass.type.title3)
                    Text(stringResource(DesignStrings.ambient(s.id)), style = Glass.type.caption, color = Glass.colors.text, maxLines = 1)
                    if (s.plus) PlusBadge()
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.e_amb_volume), style = Glass.type.footnote, color = Glass.colors.textSecondary)
        GlassSlider(vol, { vol = it; Ambience.volume = it })
    }
}

// ------------------------------------------------------------------------------------------------ celebration pieces

/** #1 light glass confetti, 1.2 s, nothing in Quran mode or with reduced motion. */
@Composable
fun GlassConfetti(modifier: Modifier = Modifier, seed: Long = 1L) {
    if (!ModeController.flags.collectAsState().value.celebrationsAllowed) return
    val reduced = rememberReducedMotion()
    if (reduced) return
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(Motion.CELEBRATION, easing = LinearEasing)) }
    val pieces = remember(seed) {
        val r = java.util.Random(seed)
        List(36) { Triple(r.nextFloat(), r.nextFloat() * 0.4f + 0.6f, r.nextFloat() * 360f) to listOf(0xFFFFC107, 0xFF26A69A, 0xFFEC407A, 0xFF42A5F5, 0xFFFFFFFF)[r.nextInt(5)] }
    }
    Canvas(modifier.fillMaxSize()) {
        val p = t.value
        pieces.forEachIndexed { i, (geo, col) ->
            val (x, speed, rot) = geo
            val y = -0.1f + p * speed * 1.2f
            val cx = size.width * (x + 0.04f * sin((p * 6f + i).toDouble()).toFloat())
            val cy = size.height * y
            val alpha = (1f - p).coerceIn(0f, 1f) * 0.85f
            rotate(rot + p * 540f, Offset(cx, cy)) {
                drawRoundRect(Color(col.toInt()).copy(alpha = alpha * 0.55f), Offset(cx - 6f, cy - 3f), Size(12f, 6f), androidx.compose.ui.geometry.CornerRadius(3f))
                drawRoundRect(Color.White.copy(alpha = alpha * 0.5f), Offset(cx - 6f, cy - 3f), Size(12f, 2f), androidx.compose.ui.geometry.CornerRadius(1f))
            }
        }
    }
}

@Composable
fun FinishCard(s: FinishSummary, onRate: (Int) -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { SutoorHaptics.perform(ctx, HapticEvent.SUCCESS) }
    var rating by remember { mutableIntStateOf(0) }
    Box {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Emoji3D(if (s.showDua) E3.OpenBook else E3.PartyPopper, 96.dp)
            Text(stringResource(R.string.e_finish_title), style = Glass.type.title2, color = Glass.colors.text, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatPill(stringResource(R.string.e_finish_minutes, s.minutes))
                StatPill(stringResource(R.string.e_finish_sessions, s.sessions))
            }
            s.bestQuote?.let { q -> Spacer(Modifier.height(10.dp)); Text("«$q»", style = Glass.type.callout, color = Glass.colors.text, textAlign = TextAlign.Center) }
            if (s.showDua) { Spacer(Modifier.height(10.dp)); Text(stringResource(R.string.e_finish_dua), style = Glass.type.subhead, color = Glass.colors.textSecondary, textAlign = TextAlign.Center) }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.e_finish_rate), style = Glass.type.footnote, color = Glass.colors.textSecondary)
            Row { (1..5).forEach { i -> Text(if (i <= rating) "★" else "☆", style = Glass.type.title2, color = Glass.colors.accent, modifier = Modifier.clickable { rating = i; onRate(i) }.padding(4.dp)) } }
        }
        if (s.confetti) GlassConfetti(Modifier.matchParentSize())
    }
}

@Composable
private fun StatPill(text: String) {
    Text(text, Modifier.clip(RoundedCornerShape(50)).background(Glass.colors.tintThin).padding(horizontal = 12.dp, vertical = 5.dp), style = Glass.type.subhead, color = Glass.colors.text)
}

/** #2 streak badge: 3D emoji in a glass medal + a kind line. */
@Composable
fun BadgeCard(days: Int) {
    val emoji = when (days) { 7 -> E3.Seedling; 30 -> E3.SportsMedal; 100 -> E3.Hundred; else -> E3.Crown }
    val line = when (days) { 7 -> R.string.e_badge_7; 30 -> R.string.e_badge_30; 100 -> R.string.e_badge_100; else -> R.string.e_badge_365 }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.size(132.dp).shadow(14.dp, CircleShape).clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFFFFF3C4), Color(0xFFE8C26A), Color(0xFFB8862E)))), contentAlignment = Alignment.Center) {
            Emoji3D(emoji, 84.dp)
        }
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.e_badge_title, days), style = Glass.type.title2, color = Glass.colors.text)
        Text(stringResource(line), style = Glass.type.subhead, color = Glass.colors.textSecondary, textAlign = TextAlign.Center)
    }
}

@Composable
fun ThousandCard() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Emoji3D(E3.Books, 96.dp)
        Text(stringResource(R.string.e_thousand), style = Glass.type.title2, color = Glass.colors.text)
        Text(stringResource(R.string.e_thousand_sub), style = Glass.type.subhead, color = Glass.colors.textSecondary, textAlign = TextAlign.Center)
    }
}

/** #4 recap: 5 small glass cards. */
@Composable
fun RecapCards(cards: List<YearRecap.Card>, year: String) {
    Column {
        Text(stringResource(R.string.e_recap_title, year), style = Glass.type.title3, color = Glass.colors.text)
        cards.forEach { c ->
            val label = when (c.kind) { "books" -> R.string.e_recap_books; "hours" -> R.string.e_recap_hours; "streak" -> R.string.e_recap_streak; "author" -> R.string.e_recap_author; else -> R.string.e_recap_quote }
            GlassCard(Modifier.fillMaxWidth().padding(vertical = 3.dp), elevation = 2.dp, padding = PaddingValues(12.dp)) {
                Text(stringResource(label), style = Glass.type.footnote, color = Glass.colors.textSecondary)
                Text(c.value, style = if (c.kind == "quote") Glass.type.subhead else Glass.type.title2, color = Glass.colors.text)
            }
        }
    }
}

/** #6 a letter from the past. */
@Composable
fun FromPastCard(quote: String, onDismiss: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), onClick = onDismiss, elevation = 6.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Emoji3D(E3.Scroll, 48.dp); Spacer(Modifier.width(10.dp))
            Column {
                Text(stringResource(R.string.e_past_title), style = Glass.type.headline, color = Glass.colors.text)
                Text(stringResource(R.string.e_past_sub), style = Glass.type.footnote, color = Glass.colors.textSecondary)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("«$quote»", style = Glass.type.callout, color = Glass.colors.text)
    }
}

/** #11 greeting line. */
@Composable
fun GreetingLine(name: String?) {
    // [integrator] localized in all 17 app languages (was Arabic/English only).
    val hour = remember { java.time.LocalTime.now().hour }
    val base = stringResource(when (Greeting.part(hour)) {
        Greeting.Part.MORNING -> R.string.g_greet_morning
        Greeting.Part.AFTERNOON -> R.string.g_greet_afternoon
        Greeting.Part.EVENING -> R.string.g_greet_evening
        Greeting.Part.NIGHT -> R.string.g_greet_night
    })
    val n = name?.trim().orEmpty()
    Text(if (n.isEmpty()) base else stringResource(R.string.g_greet_named, base, n), style = Glass.type.title3, color = Glass.colors.text)
}

/** #9 seasonal suggestion card (once per season). */
@Composable
fun SeasonalSuggestCard(themeName: String, onTry: () -> Unit, onLater: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), elevation = 6.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Emoji3D(E3.CrescentMoon, 48.dp); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.e_seasonal_suggest_title, themeName), style = Glass.type.headline, color = Glass.colors.text)
                Text(stringResource(R.string.e_seasonal_suggest_body), style = Glass.type.footnote, color = Glass.colors.textSecondary)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            GlassTextAction(stringResource(R.string.e_not_now), onLater); GlassTextAction(stringResource(R.string.e_try), onTry)
        }
    }
}

/** #17 one-day card. */
@Composable
fun DayCard(id: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Emoji3D(if (id == "day_book") E3.OpenBook else E3.FountainPen, 96.dp)
        Text(stringResource(if (id == "day_book") R.string.e_day_book else R.string.e_day_arabic), style = Glass.type.title2, color = Glass.colors.text, textAlign = TextAlign.Center)
    }
}

/** #12 comeback chip. */
@Composable
fun ComebackChip(title: String, onOpen: () -> Unit) {
    GlassListRow(stringResource(R.string.e_comeback), subtitle = title, emoji = E3.Books, onClick = onOpen)
}

/**
 * #15 easter egg: the word «سطور» drawn stroke by stroke in a square-Kufic style (original geometry), then a gentle glow.
 * Shown when the user searches «سطور»/"Sutoor".
 */
@Composable
fun KufiEasterEgg(modifier: Modifier = Modifier) {
    val t = remember { Animatable(0f) }
    val reduced = rememberReducedMotion()
    LaunchedEffect(Unit) { if (reduced) t.snapTo(1f) else t.animateTo(1f, tween(2200, easing = LinearEasing)) }
    val gold = Color(0xFFE8C26A)
    val c = Glass.colors
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val u = size.minDimension / 9f
            val ox = (size.width - u * 15f) / 2f; val oy = (size.height - u * 6f) / 2f
            // square-Kufic «سطور», read right-to-left: س (three teeth) · ط (loop + mast) · و (square loop + tail) · ر (drop)
            val segs = listOf(
                // ر
                listOf(0f to 3f, 0f to 5f, 1.6f to 5f, 1.6f to 6f),
                // و
                listOf(3f to 5f, 3f to 2.5f, 5f to 2.5f, 5f to 5f, 2.4f to 6f),
                // ط
                listOf(6.4f to 5f, 10f to 5f, 10f to 3.2f, 7.2f to 3.2f, 7.2f to 0f),
                // س
                listOf(10f to 5f, 15f to 5f, 15f to 3.2f), listOf(11.6f to 5f, 11.6f to 3.2f), listOf(13.3f to 5f, 13.3f to 3.2f),
            )
            val total = segs.size
            segs.forEachIndexed { i, pts ->
                val local = ((t.value * total) - i).coerceIn(0f, 1f)
                if (local <= 0f) return@forEachIndexed
                val path = Path()
                val mirrored = pts.map { (x, y) -> Offset(ox + (15f - x) * u, oy + y * u) }
                path.moveTo(mirrored[0].x, mirrored[0].y)
                val n = ((mirrored.size - 1) * local)
                for (k in 1 until mirrored.size) {
                    val f = (n - (k - 1)).coerceIn(0f, 1f)
                    if (f <= 0f) break
                    val a = mirrored[k - 1]; val b = mirrored[k]
                    path.lineTo(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
                }
                drawPath(path, gold.copy(alpha = 0.25f), style = Stroke(u * 1.1f, cap = StrokeCap.Square))
                drawPath(path, gold, style = Stroke(u * 0.62f, cap = StrokeCap.Square))
            }
        }
        Text(stringResource(R.string.e_about_tagline), style = Glass.type.footnote, color = c.textSecondary)
    }
}

/** #15 the thanks list behind 7 taps on the logo. */
@Composable
fun OpenSourceThanks() {
    Column {
        Text(stringResource(R.string.e_egg_thanks_title), style = Glass.type.headline, color = Glass.colors.text)
        EasterEggs.thanks.forEach { Text("• $it", style = Glass.type.footnote, color = Glass.colors.textSecondary) }
    }
}

/** #15 logo with the 7-tap counter (use in About). */
@Composable
fun TappableLogo(content: @Composable () -> Unit) {
    var count by remember { mutableIntStateOf(0) }
    var last by remember { mutableLongStateOf(0L) }
    var open by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    Box(Modifier.clickable {
        val now = System.currentTimeMillis(); count = EasterEggs.tap(count, last, now); last = now
        if (EasterEggs.unlocked(count) && SurprisePrefs.get(ctx).isOn(Surprise.EASTER_EGGS)) { open = true; count = 0; SutoorHaptics.perform(ctx, HapticEvent.SUCCESS) }
    }) { content() }
    if (open) GlassDialog(onDismiss = { open = false }, title = "سطور", emoji = E3.Sparkles, confirm = { GlassTextAction(stringResource(R.string.e_dismiss), { open = false }) }) { OpenSourceThanks() }
}

@Suppress("unused") private fun polar(r: Float, a: Float) = Offset(r * cos(a), r * sin(a))
@Suppress("unused") private fun plusOk() = PlusAccess.isPlus()

/** #15 shown in the library when the search box holds «سطور» / "Sutoor" (only if easter eggs are on). */
@Composable
fun SearchEasterEgg(pad: PaddingValues) {
    val ctx = LocalContext.current
    if (!SurprisePrefs.get(ctx).isOn(Surprise.EASTER_EGGS)) return
    Box(Modifier.fillMaxSize().padding(pad).padding(24.dp), contentAlignment = Alignment.TopCenter) {
        GlassCard(Modifier.fillMaxWidth(), elevation = 10.dp) { KufiEasterEgg() }
    }
}

/** #148 quote of the day: today's pick from the user's own quotes + the optional morning notification. */
@Composable
fun QuoteOfDayPanel() {
    val ctx = LocalContext.current
    val quote = remember { QuoteOfDayNotifier.todaysQuote(ctx) }
    var on by remember { mutableStateOf(QuoteOfDayNotifier.enabled(ctx)) }
    var hour by remember { mutableIntStateOf(QuoteOfDayNotifier.hour(ctx)) }
    val perm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
        on = granted; QuoteOfDayNotifier.setEnabled(ctx, granted, hour)
    }
    DesignGroup(stringResource(R.string.e_sp_quote_day)) {
        Text(quote?.let { "«$it»" } ?: stringResource(R.string.e_qod_empty), style = Glass.type.callout, color = if (quote != null) Glass.colors.text else Glass.colors.textSecondary)
        GlassSwitchRow(stringResource(R.string.e_qod_notify), on, { v ->
            if (v && android.os.Build.VERSION.SDK_INT >= 33) perm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            else { on = v; QuoteOfDayNotifier.setEnabled(ctx, v, hour) }
        })
        if (on) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7, 8, 9, 21).forEach { h -> GlassChip(hour == h, { hour = h; QuoteOfDayNotifier.setEnabled(ctx, true, h) }, "%02d:00".format(h)) }
        }
    }
}
