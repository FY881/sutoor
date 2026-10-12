package app.sutoor.reader.sync.ui

import app.sutoor.reader.library.FolderTree
import app.sutoor.reader.ui.glass.GlassTextAction
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R
import app.sutoor.reader.app
import app.sutoor.reader.library.TrackA
import app.sutoor.reader.library.ui.*
import app.sutoor.reader.privacy.NetGuard
import app.sutoor.reader.sync.*
import app.sutoor.reader.ui.glass.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// ================================================================================================ #115 / #116 backup

@Composable
fun BackupRoute(back: () -> Unit) {
    val ctx = LocalContext.current
    val st by TrackA.prefs.s.collectAsState()
    val scope = rememberCoroutineScope()
    var askPass by remember { mutableStateOf<((String?) -> Unit)?>(null) }
    var pendingRestore by remember { mutableStateOf<ByteArray?>(null) }
    var restored by remember { mutableStateOf<Backup.Manifest?>(null) }
    var busy by remember { mutableStateOf(false) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        askPass = { pass ->
            busy = true
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { Backup.writeTo(ctx, uri, pass) } }
                busy = false
                Toast.makeText(ctx, if (r.isSuccess) R.string.a_backup_done else R.string.a_backup_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch { pendingRestore = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }.getOrNull() } }
    }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        TrackA.prefs.set { it.copy(backupTree = uri.toString(), autoBackup = if (it.autoBackup == "off") "weekly" else it.autoBackup) }
        AutoBackup.schedule(ctx, TrackA.prefs.s.value)
    }
    LaunchedEffect(pendingRestore) {
        val bytes = pendingRestore ?: return@LaunchedEffect
        fun stage(pass: String?) = scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Backup.stage(ctx, bytes, pass) } }
            r.onSuccess { restored = it }.onFailure { e ->
                val reason = (e as? Backup.BackupException)?.reason
                Toast.makeText(ctx, when (reason) { "bad_passphrase" -> R.string.a_bad_pass; "newer" -> R.string.a_backup_newer; else -> R.string.a_backup_invalid }, Toast.LENGTH_LONG).show()
            }
            pendingRestore = null
        }
        if (Backup.needsPassphrase(bytes)) askPass = { p -> stage(p) } else stage(null)
    }
    BackupScreen(st.autoBackup, st.backupTree.isNotBlank(), st.backupTree.let { Uri.decode(it).substringAfterLast(':').substringAfterLast('/') }, st.backupKeep, st.lastBackupAt, busy, back,
        onBackupNow = { create.launch(Backup.fileName()) }, onRestore = { open.launch(arrayOf("*/*")) },
        onAuto = { v -> TrackA.prefs.set { it.copy(autoBackup = v) }; if (v != "off" && TrackA.prefs.s.value.backupTree.isBlank()) tree.launch(null) else AutoBackup.schedule(ctx, TrackA.prefs.s.value) },
        onFolder = { tree.launch(null) }, onKeep = { k -> TrackA.prefs.set { it.copy(backupKeep = k) } },
        onRunAuto = { scope.launch { val r = runCatching { AutoBackup.runOnce(ctx) }; Toast.makeText(ctx, if (r.isSuccess) R.string.a_backup_done else R.string.a_backup_failed, Toast.LENGTH_LONG).show() } })
    askPass?.let { cb -> PassphraseDialog(optional = pendingRestore == null, onDismiss = { askPass = null; pendingRestore = null }) { p -> askPass = null; cb(p) } }
    restored?.let { m ->
        GlassDialog({}, stringResource(R.string.a_restore_ready), emoji = E3.CheckMark, confirm = { GlassTextAction(stringResource(R.string.a_restart_now), { Backup.restartApp(ctx) }) }) {
            Text(stringResource(R.string.a_restore_ready_sub, m.books, m.annotations, DateUtils.formatDateTime(ctx, m.createdAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)))
        }
    }
}

@Composable
fun BackupScreen(auto: String, hasFolder: Boolean, folderName: String, keep: Int, last: Long, busy: Boolean, back: () -> Unit,
                 onBackupNow: () -> Unit, onRestore: () -> Unit, onAuto: (String) -> Unit, onFolder: () -> Unit, onKeep: (Int) -> Unit, onRunAuto: () -> Unit) {
    val ctx = LocalContext.current
    AScreen(stringResource(R.string.a_backup), back) {
        AEmpty(E3.InboxTray, stringResource(R.string.a_backup_hero), stringResource(R.string.a_backup_hero_sub))
        APrimary(stringResource(if (busy) R.string.a_working else R.string.a_backup_now), onBackupNow, enabled = !busy)
        APrimary(stringResource(R.string.a_restore), onRestore, prominent = false)
        AGroup(stringResource(R.string.a_auto_backup)) {
            GlassSegmented(listOf(stringResource(R.string.a_off), stringResource(R.string.a_daily), stringResource(R.string.a_weekly)), listOf("off", "daily", "weekly").indexOf(auto).coerceAtLeast(0), { onAuto(listOf("off", "daily", "weekly")[it]) })
            ARow(stringResource(R.string.a_backup_folder), if (hasFolder) folderName else stringResource(R.string.a_choose_folder), E3.Folder, onClick = onFolder)
            GlassStepperBox(stringResource(R.string.a_keep_last), "$keep", { onKeep((keep - 1).coerceAtLeast(1)) }, { onKeep((keep + 1).coerceAtMost(30)) })
            if (last > 0) ANote(stringResource(R.string.a_last_backup, DateUtils.getRelativeTimeSpanString(last).toString()))
            if (auto != "off" && hasFolder) GlassTextAction(stringResource(R.string.a_backup_run_now), onRunAuto)
        }
        ANote(stringResource(R.string.a_backup_note))
    }
}

@Composable
fun PassphraseDialog(optional: Boolean, onDismiss: () -> Unit, onDone: (String?) -> Unit) {
    var p by remember { mutableStateOf("") }
    GlassDialog(onDismiss, stringResource(R.string.a_passphrase), emoji = E3.Key,
        confirm = { GlassTextAction(stringResource(R.string.a_ok), { onDone(p.ifEmpty { null }) }) },
        dismiss = { GlassTextAction(stringResource(if (optional) R.string.a_no_encryption else R.string.a_cancel), { if (optional) onDone(null) else onDismiss() }) }) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(if (optional) R.string.a_passphrase_sub else R.string.a_passphrase_enter), style = Glass.type.footnote)
            AField(p, { p = it }, stringResource(R.string.a_passphrase), password = true)
        }
    }
}

// ================================================================================================ #117 / #118 sync

@Composable
fun SyncRoute(back: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val st by TrackA.prefs.s.collectAsState()
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(st.webdavUrl) }
    var user by remember { mutableStateOf(st.webdavUser) }
    var pass by remember { mutableStateOf(TrackA.prefs.secret("webdav_pass") ?: "") }
    var phrase by remember { mutableStateOf(TrackA.prefs.secret("sync_phrase") ?: "") }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    SyncScreen(url, { url = it }, user, { user = it }, pass, { pass = it }, phrase, { phrase = it }, st.syncLastAt, status, busy, st.offline, back) {
        TrackA.prefs.set { it.copy(webdavUrl = url.trim(), webdavUser = user.trim()) }
        TrackA.prefs.setSecret("webdav_pass", pass); TrackA.prefs.setSecret("sync_phrase", phrase)
        busy = true; status = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { SyncEngine(app.repo, android.os.Build.MODEL ?: "android").sync(WebDavBackend(url.trim(), user.trim(), pass), phrase) } }
            busy = false
            r.onSuccess { m -> TrackA.prefs.set { it.copy(syncLastAt = System.currentTimeMillis()) }; status = ctx.getString(R.string.a_sync_ok, m.books.size, m.notes.count { !it.value.deleted }) }
            r.onFailure { e -> status = ctx.getString(when ((e as? SyncException)?.reason) {
                "auth" -> R.string.a_sync_auth; "bad_passphrase" -> R.string.a_bad_pass; "weak_passphrase" -> R.string.a_weak_pass; "paused" -> R.string.g_feature_paused // [integrator]
                else -> if (e is NetGuard.OfflineException) R.string.a_offline_blocked else R.string.a_sync_failed
            }) }
        }
    }
}

@Composable
fun SyncScreen(url: String, onUrl: (String) -> Unit, user: String, onUser: (String) -> Unit, pass: String, onPass: (String) -> Unit, phrase: String, onPhrase: (String) -> Unit,
               last: Long, status: String?, busy: Boolean, offline: Boolean, back: () -> Unit, onSync: () -> Unit) {
    AScreen(stringResource(R.string.a_sync), back) {
        AEmpty(E3.Cloud, stringResource(R.string.a_sync_hero), stringResource(R.string.a_sync_hero_sub))
        AGroup(stringResource(R.string.a_webdav)) {
            AField(url, onUrl, stringResource(R.string.a_server_url), ltr = true, keyboard = androidx.compose.ui.text.input.KeyboardType.Uri)
            AField(user, onUser, stringResource(R.string.a_username), ltr = true)
            AField(pass, onPass, stringResource(R.string.a_password), password = true)
            AField(phrase, onPhrase, stringResource(R.string.a_sync_phrase), password = true)
            ANote(stringResource(R.string.a_sync_phrase_note))
        }
        if (offline) ANote(stringResource(R.string.a_offline_blocked))
        APrimary(stringResource(if (busy) R.string.a_working else R.string.a_sync_now), onSync, enabled = !busy && !offline && url.startsWith("http") && phrase.length >= 8)
        status?.let { Text(it, style = Glass.type.subhead, color = Glass.colors.text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
        if (last > 0) ANote(stringResource(R.string.a_last_sync, DateUtils.getRelativeTimeSpanString(last).toString()))
        AGroup(stringResource(R.string.a_drive)) { ARow(stringResource(R.string.a_drive), stringResource(R.string.a_drive_sub), E3.Cloud) }
    }
}

// ================================================================================================ #119 Wi-Fi transfer

@Composable
fun WifiRoute(back: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val st by TrackA.prefs.s.collectAsState()
    var server by remember { mutableStateOf<WifiTransfer?>(null) }
    var received by remember { mutableStateOf(listOf<String>()) }
    val ip = remember { WifiTransfer.lanAddress() }
    DisposableEffect(Unit) { onDispose { server?.stop() } }
    val url = server?.let { s -> ip?.let { "http://$it:${s.port}/?k=${s.key}" } }
    WifiScreen(url, ip != null, received, st.offline, back, onStart = {
        val s = WifiTransfer(File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "Inbox")) { f -> app.scope.launch { app.library.import(Uri.fromFile(f)) } }
        s.onChange = { received = s.received }
        s.start(); server = s
    }, onStop = { server?.stop(); server = null })
}

@Composable
fun WifiScreen(url: String?, onLan: Boolean, received: List<String>, offline: Boolean, back: () -> Unit, onStart: () -> Unit, onStop: () -> Unit) {
    val c = Glass.colors
    AScreen(stringResource(R.string.a_wifi), back) {
        AEmpty(E3.Laptop, stringResource(R.string.a_wifi_hero), stringResource(R.string.a_wifi_hero_sub))
        when {
            !onLan -> ANote(stringResource(R.string.a_wifi_no_lan))
            offline -> ANote(stringResource(R.string.a_offline_blocked))
            url == null -> APrimary(stringResource(R.string.a_wifi_start), onStart)
            else -> {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.a_wifi_open), style = Glass.type.footnote, color = c.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(url, style = Glass.type.title3, color = c.text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                }
                APrimary(stringResource(R.string.a_wifi_stop), onStop, prominent = false)
            }
        }
        if (received.isNotEmpty()) AGroup(stringResource(R.string.a_received, received.size)) { received.reversed().forEach { ARow(it, null, E3.CheckMark) } }
        ANote(stringResource(R.string.a_wifi_note))
    }
}

// ================================================================================================ #120 OPDS

@Composable
fun OpdsRoute(back: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val st by TrackA.prefs.s.collectAsState()
    val scope = rememberCoroutineScope()
    val catalogs = (Opds.decodeCatalogs(st.opds).ifEmpty { Opds.defaults })
    var stack by remember { mutableStateOf(listOf<Pair<String, Opds.Feed?>>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var add by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    fun load(url: String) {
        loading = true; error = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Opds.parse(NetGuard.fetch(url, "opds", 8 * 1024 * 1024), url) } }
            loading = false
            r.onSuccess { stack = stack + (url to it) }.onFailure { e -> error = ctx.getString(if (e is NetGuard.OfflineException) R.string.a_offline_blocked else R.string.a_opds_failed) }
        }
    }
    fun download(e: Opds.Entry) {
        val l = e.bestDownload ?: return
        Toast.makeText(ctx, R.string.a_downloading, Toast.LENGTH_SHORT).show()
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = NetGuard.fetch(l.href, "opds:download", 512 * 1024 * 1024)
                    val name = (FolderTree.cleanName(e.title.take(80)) ?: "book") + "." + Opds.extension(l)
                    val dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "Downloads").apply { mkdirs() }
                    val f = File(dir, name); f.writeBytes(bytes)
                    app.library.import(Uri.fromFile(f))
                }
            }
            Toast.makeText(ctx, if (r.getOrNull() != null) R.string.a_downloaded else R.string.a_download_failed, Toast.LENGTH_SHORT).show()
        }
    }
    val top = stack.lastOrNull()
    OpdsScreen(catalogs, top?.second, loading, error, q, { q = it }, st.offline,
        back = { if (stack.isNotEmpty()) stack = stack.dropLast(1) else back() },
        onCatalog = { load(it) }, onEntry = { e -> e.navigation?.let { load(it.href) } ?: download(e) }, onNext = { top?.second?.next?.let { load(it) } },
        onSearch = {
            val f = top?.second ?: return@OpdsScreen
            scope.launch {
                val t = f.searchTemplate ?: f.openSearchUrl?.let { u -> withContext(Dispatchers.IO) { runCatching { Opds.parseOpenSearch(NetGuard.fetch(u, "opds"), u) }.getOrNull() } }
                if (t != null && q.isNotBlank()) load(Opds.searchUrl(t, q))
            }
        },
        onAdd = { add = true }, onRemove = { c -> TrackA.prefs.set { it.copy(opds = Opds.encodeCatalogs(catalogs - c)) } })
    if (add) OpdsAddDialog({ add = false }) { n, u -> TrackA.prefs.set { it.copy(opds = Opds.encodeCatalogs(catalogs + (n to u))) }; add = false }
}

@Composable
fun OpdsScreen(catalogs: List<Pair<String, String>>, feed: Opds.Feed?, loading: Boolean, error: String?, q: String, onQ: (String) -> Unit, offline: Boolean, back: () -> Unit,
               onCatalog: (String) -> Unit, onEntry: (Opds.Entry) -> Unit, onNext: () -> Unit, onSearch: () -> Unit, onAdd: () -> Unit, onRemove: (Pair<String, String>) -> Unit) {
    val searchBar: (@Composable ColumnScope.() -> Unit)? = if (feed != null && (feed.searchTemplate != null || feed.openSearchUrl != null)) {
        { GlassSearchField(q, onQ, stringResource(R.string.a_opds_search), Modifier.padding(horizontal = 12.dp), onSearch = onSearch) }
    } else null
    AScreen(feed?.title?.ifBlank { null } ?: stringResource(R.string.a_opds), back, bottom = searchBar) {
        if (offline) ANote(stringResource(R.string.a_offline_blocked))
        error?.let { ANote(it) }
        if (loading) AEmpty(E3.Hourglass, stringResource(R.string.a_loading))
        if (feed == null) {
            AGroup(stringResource(R.string.a_catalogs)) {
                catalogs.forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { ARow(c.first, c.second, E3.Globe) { onCatalog(c.second) } }
                        GlassTextAction("✕", { onRemove(c) }, Glass.colors.textSecondary)
                    }
                }
            }
            APrimary(stringResource(R.string.a_add_catalog), onAdd, prominent = false)
            ANote(stringResource(R.string.a_opds_note))
        } else {
            if (feed.entries.isEmpty() && !loading) AEmpty(E3.Books, stringResource(R.string.a_opds_empty))
            AGroup {
                feed.entries.forEach { e ->
                    ARow(e.title, listOfNotNull(e.author, e.bestDownload?.let { Opds.extension(it).uppercase() }, e.summary?.take(90)).joinToString(" · "),
                        if (e.isBook) E3.ClosedBook else E3.OpenFolder, value = if (e.isBook) stringResource(R.string.a_get) else null) { onEntry(e) }
                }
            }
            if (feed.next != null) APrimary(stringResource(R.string.a_more), onNext, prominent = false)
        }
    }
}

@Composable
fun OpdsAddDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var n by remember { mutableStateOf("") }; var u by remember { mutableStateOf("https://") }
    GlassDialog(onDismiss, stringResource(R.string.a_add_catalog), confirm = { GlassTextAction(stringResource(R.string.a_save), { if (u.startsWith("http")) onAdd(n.ifBlank { Uri.parse(u).host ?: u }, u.trim()) }) },
        dismiss = { GlassTextAction(stringResource(R.string.a_cancel), onDismiss) }) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { AField(n, { n = it }, stringResource(R.string.a_name)); AField(u, { u = it }, stringResource(R.string.a_server_url), ltr = true, keyboard = androidx.compose.ui.text.input.KeyboardType.Uri) }
    }
}

// ================================================================================================ #121 import from other readers

@Composable
fun ImportOtherRoute(back: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<Pair<ImportOther.Found, ImportOther.Result>?>(null) }
    var busy by remember { mutableStateOf(false) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { val f = ImportOther.scan(ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }); f to ImportOther.apply(f, app.repo) } }
            busy = false
            r.onSuccess { result = it }.onFailure { Toast.makeText(ctx, R.string.a_import_failed, Toast.LENGTH_LONG).show() }
        }
    }
    ImportOtherScreen(result, busy, back) { open.launch(arrayOf("*/*")) }
}

@Composable
fun ImportOtherScreen(result: Pair<ImportOther.Found, ImportOther.Result>?, busy: Boolean, back: () -> Unit, onPick: () -> Unit) {
    AScreen(stringResource(R.string.a_import), back) {
        AEmpty(E3.Link, stringResource(R.string.a_import_hero), stringResource(R.string.a_import_hero_sub))
        APrimary(stringResource(if (busy) R.string.a_working else R.string.a_import_pick), onPick, enabled = !busy)
        result?.let { (f, r) ->
            AGroup(stringResource(R.string.a_import_result)) {
                ARow(stringResource(R.string.a_import_progress, r.matched, f.progress.size), null, E3.ChartIncreasing)
                ARow(stringResource(R.string.a_import_quotes, r.quotes), null, E3.Pencil)
                if (r.unmatched.isNotEmpty()) ANote(stringResource(R.string.a_import_unmatched) + " " + r.unmatched.take(8).joinToString("، "))
            }
        }
        ANote(stringResource(R.string.a_import_note))
    }
}
