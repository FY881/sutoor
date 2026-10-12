package app.sutoor.reader.i18n

import app.sutoor.reader.plus.Plus
import app.sutoor.reader.plus.PlusFeature

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R
import app.sutoor.reader.app
import app.sutoor.reader.ui.glass.Glass
import app.sutoor.reader.ui.glass.GlassCard
import app.sutoor.reader.ui.glass.GlassSectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Vocabulary bank (#72: review with SM-2, export to Anki) and offline dictionaries (#69/#70/#81: catalog + import). */
@Composable
fun LearningSection() {
    val ctx = LocalContext.current
    val c = Glass.colors
    val scope = rememberCoroutineScope()
    var due by remember { mutableStateOf<List<SrsCard>>(emptyList()) }
    var installed by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showAnswer by remember { mutableStateOf(false) }
    var definition by remember { mutableStateOf<String?>(null) }
    var importFor by remember { mutableStateOf<String?>(null) }
    suspend fun reload() = withContext(Dispatchers.IO) {
        val db = I18nDb.of(ctx)
        runCatching { db.syncCards(ctx.app.repo.words().map { it.word to it.context }, I18nDb.today()) }
        due = db.due(I18nDb.today()); installed = db.installed()
    }
    LaunchedEffect(Unit) { runCatching { reload() } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val id = importFor ?: return@rememberLauncherForActivityResult
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)?.use { I18nDb.of(ctx).importPack(id, it) } } }; reload() }
    }
    val card = due.firstOrNull()
    LaunchedEffect(card?.word) { showAnswer = false; definition = card?.let { w -> withContext(Dispatchers.IO) { runCatching { I18nDb.of(ctx).lookup(w.word).firstOrNull()?.body }.getOrNull() } } }

    GlassSectionTitle(stringResource(R.string.c_vocab_bank))
    GlassCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), elevation = 2.dp, shape = RoundedCornerShape(16.dp), padding = PaddingValues(14.dp)) {
        Text(pluralStringResource(R.plurals.c_words_due, due.size, due.size), style = Glass.type.footnote, color = c.textSecondary)
        val srsPlus = remember { Plus.of(ctx).has(PlusFeature.VOCAB_SRS) } // [integrator] #72 Plus
        if (card != null && !srsPlus) Text(stringResource(R.string.d_plus_only), style = Glass.type.subhead, color = c.textSecondary, modifier = Modifier.padding(top = 8.dp))
        else if (card != null) {
            Text(card.word, style = Glass.type.title2, color = c.text, modifier = Modifier.padding(top = 8.dp))
            if (showAnswer) {
                (definition ?: card.context)?.let { Text(it, style = Glass.type.body, color = c.textSecondary, maxLines = 4) }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(Sm2.Grade.AGAIN to R.string.c_again, Sm2.Grade.HARD to R.string.c_hard, Sm2.Grade.GOOD to R.string.c_good, Sm2.Grade.EASY to R.string.c_easy).forEach { (g, l) ->
                        TextButton(onClick = { scope.launch { withContext(Dispatchers.IO) { I18nDb.of(ctx).save(Sm2.review(card, g, I18nDb.today())) }; reload() } }) { Text(stringResource(l), color = c.accent) }
                    }
                }
            } else TextButton(onClick = { showAnswer = true }) { Text(stringResource(R.string.c_show_answer), color = c.accent) }
        }
        TextButton(onClick = {
            scope.launch {
                val tsv = withContext(Dispatchers.IO) { val db = I18nDb.of(ctx); Sm2.ankiTsv(db.all()) { w -> db.lookup(w).firstOrNull()?.body } }
                runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/tab-separated-values").putExtra(Intent.EXTRA_TEXT, tsv).putExtra(Intent.EXTRA_SUBJECT, "sutoor-vocabulary.txt"), null)) }
            }
        }) { Text(stringResource(R.string.c_vocab_export), color = c.accent) }
    }

    GlassSectionTitle(stringResource(R.string.c_dictionaries))
    GlassCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), elevation = 2.dp, shape = RoundedCornerShape(16.dp), padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
        DictCatalog.packs.forEach { p ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = Glass.type.body, color = c.text)
                    Text(p.license + " · " + p.source, style = Glass.type.caption, color = c.textSecondary)
                }
                TextButton(onClick = { importFor = p.id; picker.launch("text/*") }) {
                    Text(stringResource(if (p.id in installed) R.string.c_dict_installed else R.string.c_dict_not_installed), color = if (p.id in installed) c.accent else c.textSecondary)
                }
            }
        }
    }
}
