package app.sutoor.reader.modes

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R
import app.sutoor.reader.ui.design.DesignGroup
import app.sutoor.reader.ui.design.DesignStrings
import app.sutoor.reader.ui.design.HapticEvent
import app.sutoor.reader.ui.design.PlusAccess
import app.sutoor.reader.ui.design.PlusBadge
import app.sutoor.reader.ui.design.SeasonalCalendar
import app.sutoor.reader.ui.design.SutoorHaptics
import app.sutoor.reader.ui.design.Tier
import app.sutoor.reader.ui.glass.*
import kotlinx.coroutines.delay
import java.time.LocalDate

/** §4 modes page: one glass card per mode with its emoji, what it changes, and a switch. */
@Composable
fun ModesPage() {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { ModeController.init(ctx) }
    val active by ModeController.active.collectAsState()
    val focusEnd by ModeController.focusEndsAt.collectAsState()
    var kidsExit by remember { mutableStateOf(false) }
    var plusMsg by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(focusEnd) { while (focusEnd > 0) { now = System.currentTimeMillis(); ModeController.tick(ctx, now); delay(1000) } }

    Text(stringResource(R.string.e_mode_restore_note), style = Glass.type.footnote, color = Glass.colors.textSecondary, modifier = Modifier.padding(vertical = 6.dp))
    ReadingMode.entries.forEach { m ->
        ModeCard(m, m in active, extra = { ModeExtra(m, m in active, focusEnd, now) }) { on ->
            when {
                !on && m == ReadingMode.KIDS -> kidsExit = true
                on -> if (!ModeController.enter(ctx, m)) plusMsg = true else SutoorHaptics.perform(ctx, HapticEvent.TOGGLE)
                else -> ModeController.exit(ctx, m)
            }
        }
    }
    if (plusMsg) Text(stringResource(R.string.e_plus_locked), style = Glass.type.footnote, color = Glass.colors.accent)
    if (active.isNotEmpty() && ReadingMode.KIDS !in active) {
        Spacer(Modifier.height(8.dp))
        GlassButton(onClick = { ModeController.exitAll(ctx) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.e_mode_exit_all), style = Glass.type.headline) }
    }
    if (kidsExit) KidsExitDialog(onDone = { ok -> kidsExit = false; if (ok) ModeController.exit(ctx, ReadingMode.KIDS) })
}

@Composable
fun ModeCard(m: ReadingMode, on: Boolean, extra: @Composable () -> Unit = {}, onToggle: (Boolean) -> Unit) {
    val c = Glass.colors
    val tint by animateColorAsState(if (on) c.accent.copy(alpha = if (c.dark) 0.20f else 0.16f) else c.tint, label = "mode")
    GlassCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), tint = tint, elevation = if (on) 8.dp else 3.dp, shape = RoundedCornerShape(20.dp),
        padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), onClick = { onToggle(!on) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(c.tintThin).border(0.6.dp, c.rimLight.copy(alpha = 0.5f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                Text(m.emoji, style = Glass.type.title3)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(DesignStrings.mode(m.id)), style = Glass.type.headline, color = c.text)
                    if (m.tier == Tier.PLUS) { Spacer(Modifier.width(6.dp)); PlusBadge() }
                }
                Text(stringResource(DesignStrings.modeDesc(m.id)), style = Glass.type.footnote, color = c.textSecondary)
            }
            Spacer(Modifier.width(8.dp))
            GlassToggle(on, onToggle)
        }
        extra()
    }
}

@Composable
private fun ModeExtra(m: ReadingMode, on: Boolean, focusEnd: Long, now: Long) {
    val ctx = LocalContext.current
    val c = Glass.colors
    when (m) {
        ReadingMode.FOCUS -> if (on && focusEnd > 0) {
            val left = FocusTimer.remainingMillis(now, focusEnd) / 1000
            Text(stringResource(R.string.e_focus_left, "%d:%02d".format(left / 60, left % 60)), style = Glass.type.subhead, color = c.accent, modifier = Modifier.padding(top = 6.dp))
        } else if (!on) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FocusTimer.presets.forEach { min -> GlassChip(false, { ModeController.enter(ctx, ReadingMode.FOCUS, min) }, stringResource(R.string.e_focus_minutes, min)) }
        }
        ReadingMode.NIGHT -> {
            var auto by remember { mutableStateOf(ModeController.nightAuto(ctx)) }
            GlassSwitchRow(stringResource(R.string.e_night_auto), auto, { auto = it; ModeController.setNightAuto(ctx, it) })
        }
        ReadingMode.QURAN -> {
            var auto by remember { mutableStateOf(ModeController.quranAuto(ctx)) }
            GlassSwitchRow(stringResource(R.string.e_quran_auto), auto, { auto = it; ModeController.setQuranAuto(ctx, it) })
        }
        ReadingMode.RAMADAN -> {
            val h = remember { SeasonalCalendar.hijri(LocalDate.now()) }
            if (h != null && h.month == 9) Text(stringResource(R.string.e_ramadan_plan, RamadanPlan.pagesPerDay(h.day, 0, doubleLastTen = false)), style = Glass.type.footnote, color = c.accent, modifier = Modifier.padding(top = 6.dp))
        }
        ReadingMode.KIDS -> if (!on) {
            var limit by remember { mutableIntStateOf(ModeController.kidsDailyLimit(ctx)) }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.e_kids_limit), style = Glass.type.footnote, color = c.textSecondary)
                listOf(0, 30, 60).forEach { v -> GlassChip(limit == v, { limit = v; ModeController.setKidsDailyLimit(ctx, v) }, if (v == 0) "∞" else "$v") }
            }
        }
        else -> {}
    }
}

/** Kids exit: a multiplication question (Track A's parent PIN screen can replace this through [KidsGate]). */
@Composable
fun KidsExitDialog(onDone: (Boolean) -> Unit) {
    val q = remember { KidsGate.question(System.nanoTime()) }
    var input by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    GlassDialog(onDismiss = { onDone(false) }, title = stringResource(R.string.e_kids_exit_title), emoji = E3.Key,
        confirm = { GlassTextAction(stringResource(R.string.e_ok), { if (KidsGate.check(q, input)) onDone(true) else wrong = true }) },
        dismiss = { GlassTextAction(stringResource(R.string.e_cancel), { onDone(false) }) }) {
        Column {
            Text(stringResource(R.string.e_kids_exit_q, q.text), style = Glass.type.headline, color = Glass.colors.text)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(input, { input = it.filter { ch -> ch.isDigit() }.take(4); wrong = false }, singleLine = true, isError = wrong,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        }
    }
}
