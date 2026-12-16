package app.sutoor.reader.library.ui

import app.sutoor.reader.SutoorApp
import app.sutoor.reader.data.RepoHooks
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sutoor.reader.R
import app.sutoor.reader.app
import app.sutoor.reader.data.Book
import app.sutoor.reader.data.LibraryModel
import app.sutoor.reader.library.*
import app.sutoor.reader.reader.ReaderActivity
import app.sutoor.reader.ui.TextInputDialog
import app.sutoor.reader.ui.glass.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// ================================================================================================ #14 generated cover

/** Typographic cover for books without one: title + author on a colour derived from the book, script-aware. */
@Composable
fun GeneratedCover(title: String, author: String?, language: String?, modifier: Modifier = Modifier, compact: Boolean = false) {
    val st = remember(title, author, language) { CoverGen.style(title, author, language) }
    val bg = Color(st.background); val accent = Color(st.accent)
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.clip(RoundedCornerShape(6.dp)).background(bg)) {
        val w = maxWidth
        val base = (w.value / 7.5f).coerceIn(9f, 26f) * CoverGen.titleScale(title)
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val a = accent.copy(alpha = 0.9f)
            when (st.pattern) {
                0 -> { drawRect(a, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height * 0.08f), size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.015f)); drawRect(a, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height * 0.9f), size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.015f)) }
                1 -> drawCircle(a.copy(alpha = 0.22f), radius = size.width * 0.55f, center = androidx.compose.ui.geometry.Offset(size.width * 0.85f, size.height * 0.12f))
                2 -> { val s = size.width * 0.06f; drawRect(a, size = androidx.compose.ui.geometry.Size(s, size.height)) }
                else -> drawRoundRect(a, topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.08f, size.height * 0.06f), size = androidx.compose.ui.geometry.Size(size.width * 0.84f, size.height * 0.88f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.width * 0.012f))
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = w * 0.12f, vertical = w * 0.14f), verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(CoverGen.lines(title, if (compact) 12 else 16, if (compact) 3 else 5).joinToString("\n"), color = Color(st.ink), fontWeight = FontWeight.Bold,
                fontSize = base.sp, lineHeight = (base * 1.25f).sp, textAlign = TextAlign.Center, maxLines = 5, overflow = TextOverflow.Ellipsis)
            if (!author.isNullOrBlank() && !compact) Text(author, color = accent, fontSize = (base * 0.62f).sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ================================================================================================ #7 folder browser

@Composable
fun FoldersRoute(back: () -> Unit, startPath: String) {
    val ctx = LocalContext.current
    val app = ctx.app
    val books by app.repo.books.collectAsState()
    val root = remember(books) { FolderTree.build(books.filter { RepoHooksVisible(it) }) }
    var path by remember { mutableStateOf(startPath.ifEmpty { root.path }) }
    val node = FolderTree.find(root, path) ?: root
    var clip by remember { mutableStateOf<Pair<Book, Boolean>?>(null) } // book, move?
    var newFolder by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    FoldersScreen(root, node, clip?.first?.title, clip?.second == true, onBack = { FolderTree.parentOf(node.path)?.takeIf { node.path != root.path }?.let { path = it } ?: back() },
        onOpenFolder = { path = it.path }, onCrumb = { path = it },
        onBook = { ctx.startActivity(ReaderActivity.intent(ctx, it.id)) },
        onCut = { clip = it to true }, onCopy = { clip = it to false },
        onPaste = {
            val (b, move) = clip ?: return@FoldersScreen
            scope.launch {
                val ok = withContext(Dispatchers.IO) { FileOps.copyInto(app, b, File(node.path), move) }
                Toast.makeText(ctx, if (ok) R.string.a_done else R.string.a_paste_failed, Toast.LENGTH_SHORT).show()
                if (ok) clip = null
            }
        },
        onNewFolder = { newFolder = true })
    if (newFolder) TextInputDialog(stringResource(R.string.a_new_folder), "", { newFolder = false }) { n ->
        val name = FolderTree.cleanName(n)
        val ok = name != null && runCatching { File(node.path, name).mkdirs() }.getOrDefault(false)
        Toast.makeText(ctx, if (ok) R.string.a_folder_created else R.string.a_folder_failed, Toast.LENGTH_SHORT).show()
    }
}

/** Hidden/kids gate used by every Track A list. */
fun RepoHooksVisible(b: Book) = RepoHooks.visible(b)

@Composable
fun FoldersScreen(
    root: FolderNode, node: FolderNode, clipTitle: String?, clipMove: Boolean, onBack: () -> Unit, onOpenFolder: (FolderNode) -> Unit,
    onCrumb: (String) -> Unit, onBook: (Book) -> Unit, onCut: (Book) -> Unit, onCopy: (Book) -> Unit, onPaste: () -> Unit, onNewFolder: () -> Unit,
) {
    val c = Glass.colors
    var menuFor by remember { mutableStateOf<Book?>(null) }
    val rootLabel = stringResource(R.string.a_internal_storage)
    fun label(n: FolderNode) = if (n.path.endsWith("/emulated/0") || n.path == "/sdcard") rootLabel else n.name.ifEmpty { "/" }
    AScreen(label(node), onBack, actions = {
        GlassBarIcon(onNewFolder, contentDescription = stringResource(R.string.a_new_folder)) { Icon(Icons.Filled.CreateNewFolder, null) }
    }, bottom = {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            FolderTree.crumbs(root, node.path).forEachIndexed { i, n ->
                if (i > 0) Text(" ‹ ", color = c.textSecondary, style = Glass.type.footnote)
                GlassChip(n.path == node.path, { onCrumb(n.path) }, label(n))
            }
        }
    }) {
        if (clipTitle != null) GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Emoji3D(E3.Paperclip, 26.dp); Spacer(Modifier.width(10.dp))
                Text(stringResource(if (clipMove) R.string.a_clip_move else R.string.a_clip_copy, clipTitle), Modifier.weight(1f), style = Glass.type.subhead, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                GlassButton(onPaste, prominent = true, height = 38.dp) { Text(stringResource(R.string.a_paste_here)) }
            }
        }
        if (node.children.isEmpty() && node.books.isEmpty()) AEmpty(E3.OpenFolder, stringResource(R.string.a_folder_empty))
        if (node.children.isNotEmpty()) AGroup(stringResource(R.string.a_subfolders)) {
            node.children.forEach { f -> ARow(f.name, stringResource(R.string.a_books_count, f.total), E3.Folder, value = null) { onOpenFolder(f) } }
        }
        if (node.books.isNotEmpty()) AGroup(stringResource(R.string.a_books_here, node.books.size)) {
            node.books.forEach { b ->
                Box {
                    ARow(b.title, listOfNotNull(b.author, b.format.label, LibraryModel.humanSize(b.size)).joinToString(" · "), null) { menuFor = b }
                    GlassMenu(menuFor == b, { menuFor = null }) {
                        GlassMenuItem(stringResource(R.string.a_open), { menuFor = null; onBook(b) }, E3.OpenBook)
                        GlassMenuItem(stringResource(R.string.a_cut), { menuFor = null; onCut(b) }, E3.Paperclip)
                        GlassMenuItem(stringResource(R.string.a_copy), { menuFor = null; onCopy(b) }, E3.PageFacingUp)
                    }
                }
            }
        }
    }
}

/** File copy/move for the folder browser (file:// books into a real directory). */
object FileOps {
    fun copyInto(app: SutoorApp, b: Book, dir: File, move: Boolean): Boolean = runCatching {
        if (!dir.isDirectory) return false
        val u = Uri.parse(b.uri)
        var target = File(dir, b.fileName); var n = 1
        while (target.exists()) { target = File(dir, b.fileName.substringBeforeLast('.') + " ($n)." + b.fileName.substringAfterLast('.')); n++ }
        if (u.scheme == "file") {
            val src = File(u.path!!)
            if (src.parentFile?.absolutePath == dir.absolutePath) return false
            if (move && src.renameTo(target)) { app.repo.relocate(b.id, Uri.fromFile(target).toString(), target.name, dir.name); return true }
            src.inputStream().use { i -> target.outputStream().use { o -> i.copyTo(o) } }
            if (move) { src.delete(); app.repo.relocate(b.id, Uri.fromFile(target).toString(), target.name, dir.name) }
        } else {
            app.contentResolver.openInputStream(u)!!.use { i -> target.outputStream().use { o -> i.copyTo(o) } }
            if (move) { runCatching { android.provider.DocumentsContract.deleteDocument(app.contentResolver, u) }; app.repo.relocate(b.id, Uri.fromFile(target).toString(), target.name, dir.name) }
        }
        true
    }.getOrDefault(false)
}

// ================================================================================================ #8 duplicates

@Composable
fun DuplicatesRoute(back: () -> Unit) {
    val ctx = LocalContext.current
    val store = TrackA.store
    var groups by remember { mutableStateOf<List<List<Book>>?>(null) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val scope = rememberCoroutineScope()
    fun load() = scope.launch {
        withContext(Dispatchers.IO) { store.hashCandidates { i, n -> progress = i to n } }
        progress = null
        groups = withContext(Dispatchers.IO) { store.duplicates() }
    }
    LaunchedEffect(Unit) { load() }
    DuplicatesScreen(groups, progress, back) { g ->
        scope.launch { withContext(Dispatchers.IO) { store.merge(g) }; Toast.makeText(ctx, R.string.a_merged, Toast.LENGTH_SHORT).show(); load() }
    }
}

@Composable
fun DuplicatesScreen(groups: List<List<Book>>?, progress: Pair<Int, Int>?, back: () -> Unit, onMerge: (List<Book>) -> Unit) {
    val c = Glass.colors
    AScreen(stringResource(R.string.a_duplicates), back) {
        when {
            groups == null -> AEmpty(E3.Hourglass, stringResource(R.string.a_dup_checking), progress?.let { stringResource(R.string.a_dup_progress, it.first + 1, it.second) })
            groups.isEmpty() -> AEmpty(E3.CheckMark, stringResource(R.string.a_dup_none), stringResource(R.string.a_dup_none_sub))
            else -> {
                ANote(stringResource(R.string.a_dup_explain))
                groups.forEach { g ->
                    AGroup {
                        g.forEachIndexed { i, b ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (i == 0) ABadge(stringResource(R.string.a_keep)) else ABadge(stringResource(R.string.a_to_trash))
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                    Text(b.title, style = Glass.type.headline, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(listOf(b.format.label, LibraryModel.humanSize(b.size), "${(b.progression * 100).toInt()}%", b.path).joinToString(" · "),
                                        style = Glass.type.footnote, color = c.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        APrimary(stringResource(R.string.a_merge), { onMerge(g) })
                    }
                }
            }
        }
    }
}

// ================================================================================================ #9 smart collections

@Composable
fun SmartRoute(back: () -> Unit) {
    val ctx = LocalContext.current
    val store = TrackA.store
    val books by ctx.app.repo.books.collectAsState()
    var list by remember { mutableStateOf(store.smartCollections()) }
    var open by remember { mutableStateOf<SmartCollection?>(null) }
    var edit by remember { mutableStateOf<SmartCollection?>(null) }
    val counts = remember(books, list) { list.associate { it.id to store.booksIn(it, books).size } }
    val o = open
    if (o != null) {
        val inside = remember(books, o) { store.booksIn(o, books).sortedWith(ArabicText.comparatorBy { it.title }) }
        BookListScreen(o.name, inside, { open = null }) { ctx.startActivity(ReaderActivity.intent(ctx, it.id)) }
        return
    }
    SmartScreen(list, counts, back, onOpen = { open = it }, onEdit = { edit = it }, onNew = { edit = SmartCollection(-1, "", SmartRules(true, emptyList())) })
    edit?.let { sc ->
        SmartEditor(sc, onDismiss = { edit = null }, onDelete = { store.deleteSmart(sc.id); list = store.smartCollections(); edit = null }) { name, rules ->
            store.saveSmart(sc.id.takeIf { it > 0 }, name, rules); list = store.smartCollections(); edit = null
        }
    }
}

@Composable
fun SmartScreen(list: List<SmartCollection>, counts: Map<Long, Int>, back: () -> Unit, onOpen: (SmartCollection) -> Unit, onEdit: (SmartCollection) -> Unit, onNew: () -> Unit) {
    AScreen(stringResource(R.string.a_smart), back, actions = { GlassBarIcon(onNew, contentDescription = stringResource(R.string.a_new_smart)) { Icon(Icons.Filled.Add, null) } }) {
        if (list.isEmpty()) AEmpty(E3.Sparkles, stringResource(R.string.a_smart_empty), stringResource(R.string.a_smart_empty_sub)) { APrimary(stringResource(R.string.a_new_smart), onNew) }
        else AGroup {
            list.forEach { sc ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { ARow(sc.name, ruleSummary(sc.rules), E3.Sparkles, value = "${counts[sc.id] ?: 0}") { onOpen(sc) } }
                    GlassTextAction(stringResource(R.string.a_edit), { onEdit(sc) })
                }
            }
        }
        ANote(stringResource(R.string.a_smart_note))
    }
}

@Composable
fun ruleSummary(r: SmartRules): String {
    val parts = r.rules.map {
        if (!needsValue(it.field)) (if (it.op == RuleOp.IS_NOT) opLabel(RuleOp.IS_NOT) + " " else "") + fieldLabel(it.field)
        else "${fieldLabel(it.field)} ${opLabel(it.op)} ${it.value}".trim()
    }
    return parts.joinToString(if (r.all) " ${stringResource(R.string.a_and)} " else " ${stringResource(R.string.a_or)} ")
}

@Composable fun fieldLabel(f: RuleField) = stringResource(when (f) {
    RuleField.FORMAT -> R.string.a_f_format; RuleField.AUTHOR -> R.string.a_f_author; RuleField.TITLE -> R.string.a_f_title
    RuleField.SERIES -> R.string.a_f_series; RuleField.LANGUAGE -> R.string.a_f_language; RuleField.TAG -> R.string.a_f_tag
    RuleField.PROGRESS -> R.string.a_f_progress; RuleField.ADDED_DAYS -> R.string.a_f_added; RuleField.READ_DAYS -> R.string.a_f_read
    RuleField.FAVORITE -> R.string.a_f_favorite; RuleField.FINISHED -> R.string.a_f_finished; RuleField.UNREAD -> R.string.a_f_unread
    RuleField.SIZE_MB -> R.string.a_f_size
})
@Composable fun opLabel(o: RuleOp) = stringResource(when (o) { RuleOp.IS -> R.string.a_o_is; RuleOp.IS_NOT -> R.string.a_o_not; RuleOp.CONTAINS -> R.string.a_o_contains; RuleOp.LESS -> R.string.a_o_less; RuleOp.MORE -> R.string.a_o_more })

private fun opsFor(f: RuleField): List<RuleOp> = when (f) {
    RuleField.FORMAT, RuleField.TAG -> listOf(RuleOp.IS, RuleOp.IS_NOT)
    RuleField.AUTHOR, RuleField.TITLE, RuleField.SERIES, RuleField.LANGUAGE -> listOf(RuleOp.CONTAINS, RuleOp.IS, RuleOp.IS_NOT)
    RuleField.PROGRESS, RuleField.ADDED_DAYS, RuleField.READ_DAYS, RuleField.SIZE_MB -> listOf(RuleOp.LESS, RuleOp.MORE)
    RuleField.FAVORITE, RuleField.FINISHED, RuleField.UNREAD -> listOf(RuleOp.IS, RuleOp.IS_NOT)
}
private fun needsValue(f: RuleField) = f !in setOf(RuleField.FAVORITE, RuleField.FINISHED, RuleField.UNREAD)

@Composable
fun SmartEditor(sc: SmartCollection, onDismiss: () -> Unit, onDelete: () -> Unit, onSave: (String, SmartRules) -> Unit) {
    var name by remember { mutableStateOf(sc.name) }
    var all by remember { mutableStateOf(sc.rules.all) }
    var rules by remember { mutableStateOf(sc.rules.rules.ifEmpty { listOf(Rule(RuleField.FORMAT, RuleOp.IS, "EPUB")) }) }
    val presetNames = mapOf("unfinished" to R.string.a_p_unfinished, "new" to R.string.a_p_new, "comics" to R.string.a_p_comics, "arabic" to R.string.a_p_arabic, "pdf" to R.string.a_p_pdf, "finished" to R.string.a_p_finished)
    GlassSheet(onDismiss, skipPartiallyExpanded = true) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(if (sc.id > 0) R.string.a_edit_smart else R.string.a_new_smart), style = Glass.type.title3, color = Glass.colors.text)
            if (sc.id <= 0) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmartRules.presets.forEach { (k, r) -> val label = stringResource(presetNames.getValue(k)); GlassChip(false, { name = label; all = r.all; rules = r.rules }, label) }
            }
            AField(name, { name = it }, stringResource(R.string.a_name))
            GlassSegmented(listOf(stringResource(R.string.a_match_all), stringResource(R.string.a_match_any)), if (all) 0 else 1, { all = it == 0 })
            rules.forEachIndexed { i, r ->
                GlassBox(null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.weight(1.2f)) { GlassDropdown(stringResource(R.string.a_field), r.field, RuleField.entries, { fieldLabel(it) }, { f -> rules = rules.toMutableList().also { l -> l[i] = Rule(f, opsFor(f).first(), if (needsValue(f)) r.value else "") } }) }
                        Box(Modifier.weight(1f)) { GlassDropdown(stringResource(R.string.a_op), r.op, opsFor(r.field), { opLabel(it) }, { o -> rules = rules.toMutableList().also { l -> l[i] = r.copy(op = o) } }) }
                        GlassTextAction("✕", { rules = rules.filterIndexed { j, _ -> j != i } })
                    }
                    if (needsValue(r.field)) AField(r.value, { v -> rules = rules.toMutableList().also { l -> l[i] = r.copy(value = v) } }, valueHint(r.field))
                }
            }
            GlassTextAction(stringResource(R.string.a_add_rule), { rules = rules + Rule(RuleField.AUTHOR, RuleOp.CONTAINS, "") })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (sc.id > 0) GlassButton(onDelete, Modifier.weight(1f)) { Text(stringResource(R.string.a_delete), color = Color(0xFFE5484D)) }
                GlassButton({ if (name.isNotBlank() && rules.isNotEmpty()) onSave(name, SmartRules(all, rules)) }, Modifier.weight(1f), prominent = true, enabled = name.isNotBlank() && rules.isNotEmpty()) { Text(stringResource(R.string.a_save)) }
            }
        }
    }
}

@Composable private fun valueHint(f: RuleField) = stringResource(when (f) {
    RuleField.FORMAT -> R.string.a_hint_format; RuleField.PROGRESS -> R.string.a_hint_percent
    RuleField.ADDED_DAYS, RuleField.READ_DAYS -> R.string.a_hint_days; RuleField.SIZE_MB -> R.string.a_hint_mb
    RuleField.LANGUAGE -> R.string.a_hint_lang; else -> R.string.a_hint_text
})

/** Plain list of books (used by smart collections, tag filter, search). */
@Composable
fun BookListScreen(title: String, books: List<Book>, back: () -> Unit, onBook: (Book) -> Unit) {
    AScreen(title, back) {
        if (books.isEmpty()) AEmpty(E3.Books, stringResource(R.string.a_no_books))
        else AGroup(stringResource(R.string.a_books_count, books.size)) {
            books.forEach { b ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    if (b.coverPath == null) GeneratedCover(b.title, b.author, b.language, Modifier.size(40.dp, 58.dp), compact = true)
                    else coil(b.coverPath, Modifier.size(40.dp, 58.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) { ARow(b.title, listOfNotNull(b.author, "${(b.progression * 100).toInt()}%").joinToString(" · ")) { onBook(b) } }
                }
            }
        }
    }
}

/** Cover from a local file (decoded once, small). */
@Composable
fun coil(path: String, modifier: Modifier) {
    // v1.1: decoded off the main thread at thumbnail size via the shared cover cache (was a main-thread decode in remember).
    val wantPx = with(androidx.compose.ui.platform.LocalDensity.current) { app.sutoor.reader.ui.CoverImages.bucket(64.dp.roundToPx()) }
    val bmp = androidx.compose.runtime.produceState(app.sutoor.reader.ui.CoverImages.any(path), path) { app.sutoor.reader.ui.CoverImages.load(path, wantPx)?.let { value = it } }.value
    if (bmp != null) androidx.compose.foundation.Image(bmp, null, modifier.clip(RoundedCornerShape(6.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
    else Box(modifier.clip(RoundedCornerShape(6.dp)).background(Glass.colors.tintThin))
}
