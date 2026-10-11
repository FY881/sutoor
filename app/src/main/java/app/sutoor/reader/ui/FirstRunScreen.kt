package app.sutoor.reader.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R
import app.sutoor.reader.app
import app.sutoor.reader.ui.glass.*

/**
 * ReadEra-style first run (docs/READERA_TEARDOWN.md §2.1): welcome + privacy accept → "Find all books on the device"
 * vs "Open books from a specific folder" → all-files permission explainer → scan with live counters → library lands
 * on Books & documents. Sutoor has no account and no usage statistics, so there is no stats switch.
 */
@Composable
fun FirstRunScreen(hasAccess: Boolean, onRequestAccess: () -> Unit, onPermissionSettings: () -> Unit, onPickFolder: () -> Unit, onPickFile: () -> Unit, onClose: () -> Unit, onDone: () -> Unit, initialStep: Int = 0) {
    val app = LocalContext.current.app
    var step by rememberSaveable { mutableIntStateOf(if (initialStep == 0 && app.prefs.termsAccepted) 1 else initialStep) }
    val scanning by app.library.scanning.collectAsState()
    val folders by app.library.foldersScanned.collectAsState()
    val files by app.library.filesFound.collectAsState()
    var started by remember { mutableStateOf(false) }
    val c = Glass.colors

    LaunchedEffect(step, hasAccess) {
        if (step == 2 && hasAccess) step = 3
        if (step == 3 && !started) { started = true; app.prefs.setApp(app.prefs.app.value.copy(scanScope = "everywhere")); app.rescan() }
    }
    var seen by remember { mutableStateOf(false) }
    LaunchedEffect(scanning) { if (scanning) seen = true }
    LaunchedEffect(scanning, seen) { if (seen && !scanning && step == 3) { kotlinx.coroutines.delay(600); onDone() } }

    GlassBackdrop {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Spacer(Modifier.height(24.dp))
            Emoji3D(when (step) { 0 -> E3.Books; 1 -> E3.OpenBook; 2 -> E3.Key; else -> E3.Magnifier }, 96.dp)
            Spacer(Modifier.height(20.dp))
            when (step) {
                0 -> {
                    Text(stringResource(R.string.fr_welcome), style = Glass.type.title1, color = c.text, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    GlassCard(Modifier.fillMaxWidth(), elevation = 6.dp, padding = PaddingValues(18.dp)) {
                        Text(stringResource(R.string.fr_terms), style = Glass.type.callout, color = c.textSecondary)
                    }
                    Spacer(Modifier.height(20.dp))
                    GlassButton(onClick = { app.prefs.termsAccepted = true; step = 1 }, modifier = Modifier.fillMaxWidth(), prominent = true) { Text(stringResource(R.string.fr_accept)) }
                    Spacer(Modifier.height(6.dp))
                    GlassTextAction(stringResource(R.string.fr_close_app), onClose, c.textSecondary)
                }
                1 -> {
                    Text(stringResource(R.string.fr_choose), style = Glass.type.title2, color = c.text, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    ChoiceCard(Icons.Outlined.PhoneAndroid, stringResource(R.string.fr_find_all), stringResource(R.string.fr_find_all_sub)) { step = if (hasAccess) 3 else 2 }
                    Spacer(Modifier.height(10.dp))
                    ChoiceCard(Icons.Outlined.Folder, stringResource(R.string.fr_from_folder), stringResource(R.string.fr_from_folder_sub)) {
                        app.prefs.setApp(app.prefs.app.value.copy(scanScope = "folders")); onPickFolder(); onDone()
                    }
                    Spacer(Modifier.height(8.dp))
                    GlassTextAction(stringResource(R.string.open_file), { onPickFile(); onDone() })
                }
                2 -> {
                    Text(stringResource(R.string.fr_perm_title), style = Glass.type.title2, color = c.text, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    GlassCard(Modifier.fillMaxWidth(), elevation = 6.dp, padding = PaddingValues(18.dp)) {
                        Text(stringResource(R.string.fr_perm_body), style = Glass.type.callout, color = c.textSecondary)
                    }
                    Spacer(Modifier.height(20.dp))
                    GlassButton(onClick = onRequestAccess, modifier = Modifier.fillMaxWidth(), prominent = true) { Text(stringResource(R.string.fr_allow)) }
                    Spacer(Modifier.height(8.dp))
                    GlassButton(onClick = onPermissionSettings, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.fr_perm_settings)) }
                    Spacer(Modifier.height(6.dp))
                    GlassTextAction(stringResource(R.string.fr_from_folder), { app.prefs.setApp(app.prefs.app.value.copy(scanScope = "folders")); onPickFolder(); onDone() }, c.textSecondary)
                }
                else -> {
                    Text(stringResource(R.string.fr_scanning), style = Glass.type.title2, color = c.text)
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(4.dp), color = c.accent, trackColor = Color.White.copy(alpha = 0.1f))
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.fr_folders_scanned, folders), style = Glass.type.body, color = c.textSecondary)
                    Text(stringResource(R.string.fr_books_found, files), style = Glass.type.body, color = c.textSecondary)
                    Spacer(Modifier.height(16.dp))
                    GlassTextAction(stringResource(R.string.fr_skip), onDone, c.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun ChoiceCard(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    val c = Glass.colors
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, elevation = 6.dp, padding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = c.accent, modifier = Modifier.size(34.dp))
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = Glass.type.headline, color = c.text)
                Text(sub, style = Glass.type.footnote, color = c.textSecondary)
            }
        }
    }
}
