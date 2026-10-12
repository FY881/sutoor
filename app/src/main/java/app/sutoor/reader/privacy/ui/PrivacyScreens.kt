package app.sutoor.reader.privacy.ui

import app.sutoor.reader.remote.Remote

import app.sutoor.reader.library.ArabicText
import android.app.ActivityManager
import android.content.Context
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import app.sutoor.reader.R
import app.sutoor.reader.app
import app.sutoor.reader.data.Book
import app.sutoor.reader.library.NetEvent
import app.sutoor.reader.library.TrackA
import app.sutoor.reader.library.ui.*
import app.sutoor.reader.privacy.*
import app.sutoor.reader.reader.ReaderActivity
import app.sutoor.reader.ui.glass.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ================================================================================================ #128 / #132 / #133 privacy hub

@Composable
fun PrivacyRoute(go: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val st by TrackA.prefs.s.collectAsState()
    val books by app.repo.books.collectAsState()
    var unlocked by remember { mutableStateOf(PrivacyGate.hiddenUnlocked) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickHidden by remember { mutableStateOf(false) }
    val lockAvailable = remember { AppLock.available(ctx) }
    fun auth(then: () -> Unit) {
        val a = ctx as? FragmentActivity ?: return then()
        AppLock.prompt(a, ctx.getString(R.string.a_unlock_title), null) { ok -> if (ok) then() }
    }
    PrivacyScreen(st, lockAvailable, PrivacyGate.hidden.size, unlocked, Vault.books(app.repo).size, back,
        onAppLock = { v -> auth { TrackA.prefs.set { it.copy(appLock = v) } } },
        onLockAfter = { s -> TrackA.prefs.set { it.copy(lockAfterSec = s) } },
        onHiddenShelf = { if (unlocked) { PrivacyGate.hiddenUnlocked = false; unlocked = false; app.repo.refresh() } else auth { PrivacyGate.hiddenUnlocked = true; unlocked = true; app.repo.refresh() } },
        onManageHidden = { auth { pickHidden = true } },
        onVault = { auth { go("vault") } }, onKids = { go("kids") },
        onOffline = { v -> TrackA.prefs.set { it.copy(offline = v) } },
        onMyData = { go("mydata") }, onDeleteAll = { confirmDelete = true })
    if (pickHidden) BookPickerSheet(stringResource(R.string.a_private_shelf), books.filter { !it.inTrash && !Vault.isVault(it) }, PrivacyGate.hidden, { pickHidden = false }) { id, on ->
        TrackA.store.setFlag("hidden", listOf(id), on)
    }
    if (confirmDelete) DeleteAllDialog({ confirmDelete = false }) {
        // [integrator] #133 server side first (Track F: install counters + Plus account when signed in), then the local wipe.
        // Fail-open: offline mode or no backend never blocks deleting local data.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
            kotlinx.coroutines.withTimeoutOrNull(8_000) { runCatching { Remote.forgetMe(ctx) } }
            (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).clearApplicationUserData()
        }
    }
}

@Composable
fun PrivacyScreen(st: SettingsA, lockAvailable: Boolean, hiddenCount: Int, hiddenUnlocked: Boolean, vaultCount: Int, back: () -> Unit,
                  onAppLock: (Boolean) -> Unit, onLockAfter: (Int) -> Unit, onHiddenShelf: () -> Unit, onManageHidden: () -> Unit, onVault: () -> Unit,
                  onKids: () -> Unit, onOffline: (Boolean) -> Unit, onMyData: () -> Unit, onDeleteAll: () -> Unit) {
    AScreen(stringResource(R.string.a_privacy), back) {
        AGroup(stringResource(R.string.a_lock)) {
            GlassSwitchRow(stringResource(R.string.a_app_lock), st.appLock, onAppLock, subtitle = stringResource(if (lockAvailable) R.string.a_app_lock_sub else R.string.a_no_screen_lock), enabled = lockAvailable)
            if (st.appLock) GlassSegmented(listOf(stringResource(R.string.a_lock_now), stringResource(R.string.a_lock_1m), stringResource(R.string.a_lock_5m)), listOf(0, 60, 300).indexOf(st.lockAfterSec).coerceAtLeast(0), { onLockAfter(listOf(0, 60, 300)[it]) })
        }
        AGroup(stringResource(R.string.a_private_shelf)) {
            ARow(stringResource(if (hiddenUnlocked) R.string.a_hide_private else R.string.a_show_private), stringResource(R.string.a_private_count, hiddenCount), E3.Eye, onClick = onHiddenShelf)
            ARow(stringResource(R.string.a_manage_private), stringResource(R.string.a_manage_private_sub), E3.Locked, onClick = onManageHidden)
            ARow(stringResource(R.string.a_vault), stringResource(R.string.a_vault_sub, vaultCount), E3.Key, onClick = onVault)
        }
        AGroup(stringResource(R.string.a_family)) {
            ARow(stringResource(R.string.a_kids_mode), stringResource(if (st.kidsMode) R.string.a_kids_on else R.string.a_kids_sub), E3.Seedling, value = if (st.kidsMode) "✓" else null, onClick = onKids)
        }
        AGroup(stringResource(R.string.a_network)) {
            GlassSwitchRow(stringResource(R.string.a_offline), st.offline, onOffline, subtitle = stringResource(R.string.a_offline_sub))
            ARow(stringResource(R.string.a_mydata), stringResource(R.string.a_mydata_sub), E3.Eye, onClick = onMyData)
        }
        AGroup { ARow(stringResource(R.string.a_delete_all), stringResource(R.string.a_delete_all_sub), E3.Wastebasket, danger = true, onClick = onDeleteAll) }
    }
}

@Composable
fun DeleteAllDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    val word = stringResource(R.string.a_delete_word)
    GlassDialog(onDismiss, stringResource(R.string.a_delete_all), emoji = E3.Warning,
        confirm = { GlassTextAction(stringResource(R.string.a_delete_everything), { if (typed.trim() == word) onConfirm() }, if (typed.trim() == word) Color(0xFFE5484D) else Glass.colors.textTertiary) },
        dismiss = { GlassTextAction(stringResource(R.string.a_cancel), onDismiss) }) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.a_delete_all_body), style = Glass.type.body)
            Text(stringResource(R.string.a_delete_type, word), style = Glass.type.footnote)
            AField(typed, { typed = it }, word)
        }
    }
}

/** Multi-select list of books with on/off toggles (private shelf, kids shelf). */
@Composable
fun BookPickerSheet(title: String, books: List<Book>, selected: Set<Long>, onDismiss: () -> Unit, onToggle: (Long, Boolean) -> Unit) {
    var sel by remember { mutableStateOf(selected) }
    var q by remember { mutableStateOf("") }
    GlassSheet(onDismiss, skipPartiallyExpanded = true) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = Glass.type.title3, color = Glass.colors.text)
            GlassSearchField(q, { q = it }, stringResource(R.string.a_search_hint))
            androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 520.dp)) {
                val list = books.filter { q.isBlank() || ArabicText.matches(q, it.title, it.author) }.sortedWith(ArabicText.comparatorBy { it.title })
                items(list.size) { i ->
                    val b = list[i]
                    GlassSwitchRow(b.title, b.id in sel, { on -> sel = if (on) sel + b.id else sel - b.id; onToggle(b.id, on) }, subtitle = b.author)
                }
            }
        }
    }
}

// ================================================================================================ #129 vault

@Composable
fun VaultRoute(back: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val books by app.repo.books.collectAsState()
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var exportFor by remember { mutableStateOf<Book?>(null) }
    var deleteOriginal by remember { mutableStateOf(true) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val b = exportFor ?: return@rememberLauncherForActivityResult; exportFor = null
        uri ?: return@rememberLauncherForActivityResult
        scope.launch { val ok = withContext(Dispatchers.IO) { Vault.export(ctx, app.repo, b, uri) }; Toast.makeText(ctx, if (ok) R.string.a_done else R.string.a_failed, Toast.LENGTH_SHORT).show() }
    }
    DisposableEffect(Unit) { PrivacyGate.hiddenUnlocked = true; app.repo.refresh(); onDispose { PrivacyGate.hiddenUnlocked = false; Vault.purgeWorkingCopies(ctx); app.repo.refresh() } }
    VaultScreen(books.filter { Vault.isVault(it) }, back, onOpen = { ctx.startActivity(ReaderActivity.intent(ctx, it.id)) }, onExport = { exportFor = it; export.launch(it.fileName) }, onAdd = { adding = true })
    if (adding) {
        Column {
            BookPickerSheet(stringResource(R.string.a_vault_add), books.filter { !it.inTrash && !Vault.isVault(it) && !it.missing }, emptySet(), { adding = false }) { id, on ->
                if (!on) return@BookPickerSheet
                val b = books.firstOrNull { it.id == id } ?: return@BookPickerSheet
                scope.launch { val ok = withContext(Dispatchers.IO) { Vault.add(ctx, app.repo, b, deleteOriginal) }; Toast.makeText(ctx, if (ok) R.string.a_vault_added else R.string.a_failed, Toast.LENGTH_SHORT).show() }
            }
        }
    }
}

@Composable
fun VaultScreen(books: List<Book>, back: () -> Unit, onOpen: (Book) -> Unit, onExport: (Book) -> Unit, onAdd: () -> Unit) {
    AScreen(stringResource(R.string.a_vault), back) {
        if (books.isEmpty()) AEmpty(E3.Key, stringResource(R.string.a_vault_empty), stringResource(R.string.a_vault_empty_sub))
        else AGroup(stringResource(R.string.a_books_count, books.size)) {
            books.forEach { b ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { ARow(b.title, b.author, E3.Locked) { onOpen(b) } }
                    GlassTextAction(stringResource(R.string.a_vault_export), { onExport(b) })
                }
            }
        }
        APrimary(stringResource(R.string.a_vault_add), onAdd)
        ANote(stringResource(R.string.a_vault_note))
    }
}

// ================================================================================================ #130 kids mode

@Composable
fun KidsRoute(back: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val st by TrackA.prefs.s.collectAsState()
    val books by app.repo.books.collectAsState()
    var pinFor by remember { mutableStateOf<String?>(null) } // "set" | "exit"
    var pick by remember { mutableStateOf(false) }
    KidsScreen(st.kidsMode, PrivacyGate.kids.size, st.kidsPinHash.isNotEmpty(), back,
        onToggle = { if (st.kidsMode) pinFor = "exit" else if (st.kidsPinHash.isEmpty()) pinFor = "set" else { TrackA.prefs.set { it.copy(kidsMode = true) }; PrivacyGate.kidsMode = true; app.repo.refresh() } },
        onShelf = { if (!st.kidsMode) pick = true }, onChangePin = { if (!st.kidsMode) pinFor = "set" })
    if (pick) BookPickerSheet(stringResource(R.string.a_kids_shelf), books.filter { !it.inTrash && !Vault.isVault(it) }, PrivacyGate.kids, { pick = false }) { id, on -> TrackA.store.setFlag("kids", listOf(id), on) }
    pinFor?.let { mode ->
        PinDialog(stringResource(if (mode == "set") R.string.a_pin_set else R.string.a_pin_enter), { pinFor = null }) { pin ->
            if (mode == "set") {
                if (!Pin.valid(pin)) { Toast.makeText(ctx, R.string.a_pin_rules, Toast.LENGTH_SHORT).show(); return@PinDialog }
                TrackA.prefs.set { it.copy(kidsPinHash = Pin.hash(pin)) }; pinFor = null
                if (!st.kidsMode && PrivacyGate.kids.isNotEmpty()) { TrackA.prefs.set { it.copy(kidsMode = true) }; PrivacyGate.kidsMode = true; app.repo.refresh() }
            } else if (Pin.verify(pin, st.kidsPinHash)) {
                TrackA.prefs.set { it.copy(kidsMode = false) }; PrivacyGate.kidsMode = false; app.repo.refresh(); pinFor = null
            } else Toast.makeText(ctx, R.string.a_pin_wrong, Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
fun KidsScreen(on: Boolean, shelfCount: Int, hasPin: Boolean, back: () -> Unit, onToggle: () -> Unit, onShelf: () -> Unit, onChangePin: () -> Unit) {
    AScreen(stringResource(R.string.a_kids_mode), back) {
        AEmpty(E3.Seedling, stringResource(if (on) R.string.a_kids_active else R.string.a_kids_hero), stringResource(R.string.a_kids_hero_sub))
        APrimary(stringResource(if (on) R.string.a_kids_exit else R.string.a_kids_start), onToggle, enabled = on || shelfCount > 0)
        AGroup {
            ARow(stringResource(R.string.a_kids_shelf), stringResource(R.string.a_books_count, shelfCount), E3.Books, onClick = if (on) null else onShelf)
            ARow(stringResource(R.string.a_pin), stringResource(if (hasPin) R.string.a_pin_change else R.string.a_pin_set), E3.Key, onClick = if (on) null else onChangePin)
        }
        ANote(stringResource(R.string.a_kids_note))
    }
}

@Composable
fun PinDialog(title: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    GlassDialog(onDismiss, title, emoji = E3.Key, confirm = { GlassTextAction(stringResource(R.string.a_ok), { onDone(pin) }) }, dismiss = { GlassTextAction(stringResource(R.string.a_cancel), onDismiss) }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("•".repeat(pin.length).padEnd(4, '○'), style = Glass.type.title1, color = Glass.colors.text)
            listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "")).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { k ->
                        if (k.isEmpty()) Spacer(Modifier.size(56.dp))
                        else GlassButton({ pin = if (k == "⌫") pin.dropLast(1) else (pin + k).take(8) }, Modifier.size(56.dp), contentPadding = PaddingValues(0.dp), height = 56.dp) { Text(k, style = Glass.type.title3) }
                    }
                }
            }
        }
    }
}

// ================================================================================================ #131 my data

@Composable
fun MyDataRoute(back: () -> Unit) {
    val st by TrackA.prefs.s.collectAsState()
    var log by remember { mutableStateOf(TrackA.store.netLog()) }
    val counts = remember { TrackA.store.counts() }
    MyDataScreen(st, counts, log, back, onStats = { v -> TrackA.prefs.set { it.copy(anonymousStats = v) } }, onOpenLibrary = { v -> TrackA.prefs.set { it.copy(openLibrary = v) } },
        onClear = { TrackA.store.clearNetLog(); log = emptyList() })
}

@Composable
fun MyDataScreen(st: SettingsA, counts: Map<String, Int>, log: List<NetEvent>, back: () -> Unit, onStats: (Boolean) -> Unit, onOpenLibrary: (Boolean) -> Unit, onClear: () -> Unit) {
    val ctx = LocalContext.current
    AScreen(stringResource(R.string.a_mydata), back) {
        AEmpty(E3.Eye, stringResource(R.string.a_mydata_hero), stringResource(R.string.a_mydata_hero_sub))
        AGroup(stringResource(R.string.a_on_device)) {
            ARow(stringResource(R.string.a_md_books), null, E3.Books, value = "${counts["books"] ?: 0}")
            ARow(stringResource(R.string.a_md_notes), null, E3.Pencil, value = "${counts["annotations"] ?: 0}")
            ARow(stringResource(R.string.a_md_collections), null, E3.CardIndexDividers, value = "${(counts["collections"] ?: 0) + (counts["smart_collections"] ?: 0)}")
            ARow(stringResource(R.string.a_md_profiles), null, E3.SmilingFace, value = "${counts["profiles"] ?: 0}")
        }
        AGroup(stringResource(R.string.a_what_leaves)) {
            ARow(stringResource(R.string.a_md_nothing_default), stringResource(R.string.a_md_nothing_default_sub), E3.CheckMark)
            GlassSwitchRow(stringResource(R.string.a_md_openlibrary), st.openLibrary, onOpenLibrary, subtitle = stringResource(R.string.a_md_openlibrary_sub))
            GlassSwitchRow(stringResource(R.string.a_md_stats), st.anonymousStats, onStats, subtitle = stringResource(R.string.a_md_stats_sub))
        }
        AGroup(stringResource(R.string.a_net_log, log.size)) {
            if (log.isEmpty()) ANote(stringResource(R.string.a_net_log_empty))
            log.take(60).forEach { e ->
                ARow(e.host, "${purposeLabel(e.purpose)} · ${android.text.format.Formatter.formatShortFileSize(ctx, e.bytes)}", null, value = DateUtils.getRelativeTimeSpanString(e.at).toString())
            }
            if (log.isNotEmpty()) GlassTextAction(stringResource(R.string.a_clear_log), onClear)
        }
    }
}

@Composable
private fun purposeLabel(p: String) = when {
    p.startsWith("opds") -> stringResource(R.string.a_opds)
    p.startsWith("sync") -> stringResource(R.string.a_sync)
    p.startsWith("openlibrary") -> stringResource(R.string.a_md_openlibrary)
    p.startsWith("share") -> stringResource(R.string.a_md_shared_link)
    else -> p
}
