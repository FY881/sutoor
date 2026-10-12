@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.sutoor.reader.library.ui

import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.sutoor.reader.R
import app.sutoor.reader.app
import app.sutoor.reader.data.Book
import app.sutoor.reader.data.LibraryModel
import app.sutoor.reader.formats.Archives
import app.sutoor.reader.formats.BookSource
import app.sutoor.reader.library.*
import app.sutoor.reader.reader.ReaderActivity
import app.sutoor.reader.ui.TextInputDialog
import app.sutoor.reader.ui.glass.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// ================================================================================================ #10 tags & colours

@Composable
fun TagsRoute(back: () -> Unit) {
    val ctx = LocalContext.current
    val store = TrackA.store
    val books by ctx.app.repo.books.collectAsState()
    var tags by remember { mutableStateOf(store.tags()) }
    var edit by remember { mutableStateOf<Tag?>(null) }
    var filter by remember { mutableStateOf<Tag?>(null) }
    filter?.let { t ->
        val ids = remember(t, books) { store.bookTags().filterValues { t.id in it }.keys }
        BookListScreen("🏷 ${t.name}", books.filter { it.id in ids && RepoHooksVisible(it) }, { filter = null }) { ctx.startActivity(ReaderActivity.intent(ctx, it.id)) }
        return
    }
    TagsScreen(tags, back, onOpen = { filter = it }, onEdit = { edit = it }, onNew = { edit = Tag(-1, "", 7) })
    edit?.let { t ->
        TagEditor(t, { edit = null }, onDelete = { store.deleteTag(t.id); tags = store.tags(); edit = null }) { name, color ->
            if (t.id > 0) store.updateTag(t.id, name, color) else store.createTag(name, color)
            tags = store.tags(); edit = null
        }
    }
}

@Composable
fun TagsScreen(tags: List<Tag>, back: () -> Unit, onOpen: (Tag) -> Unit, onEdit: (Tag) -> Unit, onNew: () -> Unit) {
    AScreen(stringResource(R.string.a_tags), back, actions = { GlassBarIcon(onNew, contentDescription = stringResource(R.string.a_new_tag)) { Icon(Icons.Filled.Add, null) } }) {
        if (tags.isEmpty()) AEmpty(E3.Label, stringResource(R.string.a_tags_empty), stringResource(R.string.a_tags_empty_sub)) { APrimary(stringResource(R.string.a_new_tag), onNew) }
        else AGroup {
            tags.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ADot(Color(TagColors.of(t.color) ?: 0xFF888888), 16.dp); Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) { ARow(t.name, null, null, value = "${t.count}") { onOpen(t) } }
                    GlassTextAction(stringResource(R.string.a_edit), { onEdit(t) })
                }
            }
        }
        ANote(stringResource(R.string.a_tags_note))
    }
}

@Composable
fun TagEditor(t: Tag, onDismiss: () -> Unit, onDelete: () -> Unit, onSave: (String, Int) -> Unit) {
    var name by remember { mutableStateOf(t.name) }
    var color by remember { mutableStateOf(t.color.coerceIn(1, 12)) }
    GlassDialog(onDismiss, stringResource(if (t.id > 0) R.string.a_edit_tag else R.string.a_new_tag),
        confirm = { GlassTextAction(stringResource(R.string.a_save), { if (name.isNotBlank()) onSave(name, color) }) },
        dismiss = { if (t.id > 0) GlassTextAction(stringResource(R.string.a_delete), onDelete, Color(0xFFE5484D)) else GlassTextAction(stringResource(R.string.a_cancel), onDismiss) }) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassSearchField(name, { name = it }, stringResource(R.string.a_name))
            TagColors.palette.chunked(6).forEachIndexed { row, cols ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { cols.forEachIndexed { i, c -> val idx = row * 6 + i + 1; ColorDot(Color(c), color == idx, { color = idx }, 30.dp) } }
            }
        }
    }
}

/** Tag picker sheet for one book (hooked from About document / long-press). */
@Composable
fun BookTagsSheet(book: Book, onDismiss: () -> Unit) {
    val store = TrackA.store
    var tags by remember { mutableStateOf(store.tags()) }
    var mine by remember { mutableStateOf(store.bookTags()[book.id].orEmpty()) }
    var color by remember { mutableStateOf(store.bookColors()[book.id] ?: 0) }
    var add by remember { mutableStateOf(false) }
    GlassSheet(onDismiss) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(book.title, style = Glass.type.title3, color = Glass.colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            GlassSectionTitle(stringResource(R.string.a_color_label))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ColorDot(Glass.colors.tintThin, color == 0, { color = 0; store.setBookColor(book.id, 0) }, 26.dp)
                TagColors.palette.forEachIndexed { i, c -> ColorDot(Color(c), color == i + 1, { color = i + 1; store.setBookColor(book.id, i + 1) }, 26.dp) }
            }
            GlassSectionTitle(stringResource(R.string.a_tags))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tags.forEach { t ->
                    GlassChip(t.id in mine, { val on = t.id !in mine; store.setBookTag(book.id, t.id, on); mine = if (on) mine + t.id else mine - t.id }, t.name,
                        leading = { ADot(Color(TagColors.of(t.color) ?: 0xFF888888)) })
                }
                GlassChip(false, { add = true }, "+ " + stringResource(R.string.a_new_tag))
            }
        }
    }
    if (add) TextInputDialog(stringResource(R.string.a_new_tag), "", { add = false }) { n ->
        val id = store.createTag(n, (tags.size % 12) + 1); if (id > 0) { store.setBookTag(book.id, id, true); tags = store.tags(); mine = mine + id }
    }
}

// ================================================================================================ #16 global search

@Composable
fun SearchRoute(back: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val store = TrackA.store
    var q by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var indexing by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { store.reindex() }; indexing = false }
    LaunchedEffect(q, indexing) { if (!indexing) { kotlinx.coroutines.delay(180); hits = withContext(Dispatchers.IO) { store.search(q) } } }
    val books = app.repo.books.value.associateBy { it.id }
    SearchScreen(q, { q = it }, hits.filter { h -> books[h.bookId]?.let { RepoHooksVisible(it) } ?: (h.kind == "word") }, books, indexing, back) { h ->
        val loc = if (h.kind == "highlight" || h.kind == "note" || h.kind == "bookmark") app.repo.allAnnotations().firstOrNull { it.id == h.refId }?.locator?.takeIf { it.length > 2 } else null
        if (books[h.bookId] != null) ctx.startActivity(ReaderActivity.intent(ctx, h.bookId, loc))
    }
}

@Composable
fun SearchScreen(q: String, onQ: (String) -> Unit, hits: List<SearchHit>, books: Map<Long, Book>, indexing: Boolean, back: () -> Unit, onHit: (SearchHit) -> Unit) {
    val c = Glass.colors
    AScreen(stringResource(R.string.a_search_all), back, bottom = {
        GlassSearchField(q, onQ, stringResource(R.string.a_search_hint), Modifier.padding(horizontal = 12.dp), autoFocus = true)
    }) {
        when {
            indexing -> AEmpty(E3.Hourglass, stringResource(R.string.a_indexing))
            q.isBlank() -> AEmpty(E3.Magnifier, stringResource(R.string.a_search_empty), stringResource(R.string.a_search_empty_sub))
            hits.isEmpty() -> AEmpty(E3.ThinkingFace, stringResource(R.string.a_search_none))
            else -> hits.groupBy { it.kind == "book" }.toSortedMap(compareByDescending { it }).forEach { (isBook, list) ->
                AGroup(stringResource(if (isBook) R.string.a_res_books else R.string.a_res_notes) + " (${list.size})") {
                    list.forEach { h ->
                        val b = books[h.bookId]
                        val emoji = when (h.kind) { "book" -> E3.ClosedBook; "note" -> E3.Memo; "bookmark" -> E3.Bookmark; "word" -> E3.SpeechBalloon; else -> E3.Pencil }
                        ARow(if (h.kind == "book") b?.title ?: "" else highlight(h.snippet), if (h.kind == "book") listOfNotNull(b?.author, b?.format?.label).joinToString(" · ") else b?.title, emoji) { onHit(h) }
                    }
                }
            }
        }
    }
}

/** FTS snippet markers [ ] → «…» (kept as plain text, no HTML). */
fun highlight(s: String) = s.replace("[", "«").replace("]", "»")

// ================================================================================================ #15 family profiles

@Composable
fun ProfilesRoute(back: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val store = TrackA.store
    var list by remember { mutableStateOf(store.profiles()) }
    val st by TrackA.prefs.s.collectAsState()
    var add by remember { mutableStateOf(false) }
    ProfilesScreen(list, st.activeProfile, back, onSwitch = { id ->
        if (st.kidsMode && id != st.activeProfile) { Toast.makeText(ctx, R.string.a_kids_locked, Toast.LENGTH_SHORT).show(); return@ProfilesScreen }
        TrackA.switchProfile(id, app.repo); Toast.makeText(ctx, R.string.a_profile_switched, Toast.LENGTH_SHORT).show()
    }, onAdd = { add = true }, onDelete = { p -> if (p.id != st.activeProfile) { store.deleteProfile(p.id); list = store.profiles() } })
    if (add) ProfileEditor({ add = false }) { name, emoji, kids -> store.addProfile(name, emoji, (list.size % 12) + 1, kids); list = store.profiles(); add = false }
}

val profileEmojis = listOf("🙂", "😎", "🦁", "🐱", "🦊", "🐼", "🌙", "⭐", "🌻", "🚀", "📚", "🎨")

@Composable
fun ProfilesScreen(list: List<Profile>, active: Long, back: () -> Unit, onSwitch: (Long) -> Unit, onAdd: () -> Unit, onDelete: (Profile) -> Unit) {
    AScreen(stringResource(R.string.a_profiles), back, actions = { GlassBarIcon(onAdd, contentDescription = stringResource(R.string.a_add_profile)) { Icon(Icons.Filled.Add, null) } }) {
        AGroup {
            ProfileRow("👤", stringResource(R.string.a_owner_profile), stringResource(R.string.a_owner_profile_sub), active == 0L, null) { onSwitch(0) }
            list.forEach { p -> ProfileRow(p.emoji, p.name, if (p.kids) stringResource(R.string.a_kids_profile) else null, active == p.id, { onDelete(p) }) { onSwitch(p.id) } }
        }
        ANote(stringResource(R.string.a_profiles_note))
        APrimary(stringResource(R.string.a_add_profile), onAdd, prominent = false)
    }
}

@Composable
private fun ProfileRow(emoji: String, name: String, sub: String?, active: Boolean, onDelete: (() -> Unit)?, onClick: () -> Unit) {
    val c = Glass.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(50)).background(if (active) c.accent.copy(alpha = 0.3f) else c.tintThin), contentAlignment = Alignment.Center) { Text(emoji, style = Glass.type.title3) }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) { ARow(name, sub, null, value = if (active) "✓" else null, onClick = onClick) }
        if (onDelete != null && !active) GlassTextAction("✕", onDelete, c.textSecondary)
    }
}

@Composable
fun ProfileEditor(onDismiss: () -> Unit, onSave: (String, String, Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf(profileEmojis.first()) }
    var kids by remember { mutableStateOf(false) }
    GlassDialog(onDismiss, stringResource(R.string.a_add_profile), confirm = { GlassTextAction(stringResource(R.string.a_save), { if (name.isNotBlank()) onSave(name, emoji, kids) }) },
        dismiss = { GlassTextAction(stringResource(R.string.a_cancel), onDismiss) }) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassSearchField(name, { name = it }, stringResource(R.string.a_name))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) { profileEmojis.forEach { e -> GlassChip(e == emoji, { emoji = e }, e) } }
            GlassSwitchRow(stringResource(R.string.a_kids_profile), kids, { kids = it })
        }
    }
}

// ================================================================================================ #13 reading list (file / QR)

@Composable
fun ReadingListRoute(back: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val books by app.repo.books.collectAsState()
    val cols by app.repo.collections.collectAsState()
    val scope = rememberCoroutineScope()
    var qr by remember { mutableStateOf<Pair<String, Bitmap>?>(null) }
    var imported by remember { mutableStateOf<Pair<ReadingList.Verified, Pair<List<Book>, List<ReadingList.Item>>>?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { ReadingList.parse(String(ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() })) }.getOrNull() }
            if (r == null) Toast.makeText(ctx, R.string.a_list_bad, Toast.LENGTH_SHORT).show() else imported = r to ReadingList.match(r.doc, books)
        }
    }
    fun listBooks(source: String): Pair<String, List<Book>> = when {
        source.startsWith("col:") -> { val id = source.removePrefix("col:").toLong(); (cols.firstOrNull { it.id == id }?.name ?: "") to books.filter { it.id in app.repo.booksIn(id) } }
        source == "toread" -> ctx.getString(R.string.a_src_toread) to books.filter { it.toRead && !it.inTrash }
        else -> ctx.getString(R.string.a_src_fav) to books.filter { it.favorite && !it.inTrash }
    }
    fun share(source: String) = scope.launch {
        val (name, list) = listBooks(source)
        if (list.isEmpty()) { Toast.makeText(ctx, R.string.a_no_books, Toast.LENGTH_SHORT).show(); return@launch }
        val f = withContext(Dispatchers.IO) {
            val text = ReadingList.export(name, list.filter { RepoHooksVisible(it) }, ReadingList.deviceKeys())
            File(ctx.cacheDir, "share/${FolderTree.cleanName(name) ?: "list"}.${ReadingList.EXT}").apply { parentFile?.mkdirs(); writeText(text) }
        }
        val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }
    fun showQr(source: String) = scope.launch {
        val (name, list) = listBooks(source)
        val text = withContext(Dispatchers.IO) { ReadingList.forQr(name, list.filter { RepoHooksVisible(it) }, ReadingList.deviceKeys()) }
        if (text == null) { Toast.makeText(ctx, R.string.a_qr_too_big, Toast.LENGTH_SHORT).show(); return@launch }
        qr = name to qrBitmap(text, 720)
    }
    LaunchedEffect(Unit) {
        app.sutoor.reader.privacy.ui.TrackAGate.pendingList?.let { t ->
            app.sutoor.reader.privacy.ui.TrackAGate.pendingList = null
            runCatching { ReadingList.parse(t) }.getOrNull()?.let { r -> imported = r to ReadingList.match(r.doc, books) }
        }
    }
    val sources = listOf("fav" to stringResource(R.string.a_src_fav), "toread" to stringResource(R.string.a_src_toread)) + cols.map { "col:${it.id}" to it.name }
    ReadingListScreen(sources, back, onShare = { share(it) }, onQr = { showQr(it) }, onImport = { pick.launch(arrayOf("*/*")) })
    qr?.let { (name, bmp) ->
        GlassDialog({ qr = null }, name, confirm = { GlassTextAction(stringResource(R.string.a_close), { qr = null }) }) {
            Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Color.White).padding(8.dp))
        }
    }
    imported?.let { (v, m) ->
        GlassDialog({ imported = null }, v.doc.name, emoji = if (v.valid) E3.CheckMark else E3.Warning,
            confirm = { GlassTextAction(stringResource(R.string.a_list_make_collection), {
                val id = app.repo.createCollection(v.doc.name.ifBlank { ctx.getString(R.string.a_list_default) })
                val cid = if (id > 0) id else app.repo.collections.value.firstOrNull { it.name == v.doc.name }?.id ?: -1
                if (cid > 0) m.first.forEach { app.repo.setInCollection(it.id, cid, true) }
                Toast.makeText(ctx, R.string.a_done, Toast.LENGTH_SHORT).show(); imported = null
            }) }, dismiss = { GlassTextAction(stringResource(R.string.a_cancel), { imported = null }) }) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(if (v.valid) R.string.a_list_valid else R.string.a_list_invalid), style = Glass.type.footnote)
                Text(stringResource(R.string.a_list_have, m.first.size, v.doc.items.size), style = Glass.type.body)
                if (m.second.isNotEmpty()) Text(stringResource(R.string.a_list_missing) + "\n" + m.second.take(12).joinToString("\n") { "• " + it.title + (it.author?.let { a -> " — $a" } ?: "") }, style = Glass.type.footnote)
            }
        }
    }
}

@Composable
fun ReadingListScreen(sources: List<Pair<String, String>>, back: () -> Unit, onShare: (String) -> Unit, onQr: (String) -> Unit, onImport: () -> Unit) {
    AScreen(stringResource(R.string.a_readinglist), back) {
        ANote(stringResource(R.string.a_readinglist_note))
        AGroup(stringResource(R.string.a_share_from)) {
            sources.forEach { (k, name) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { ARow(name, null, E3.Scroll) }
                    GlassTextAction(stringResource(R.string.a_file), { onShare(k) })
                    GlassTextAction("QR", { onQr(k) })
                }
            }
        }
        APrimary(stringResource(R.string.a_list_import), onImport, prominent = false)
    }
}

fun qrBitmap(text: String, size: Int): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 1))
    val px = IntArray(m.width * m.height) { i -> if (m.get(i % m.width, i / m.width)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888)
}

// ================================================================================================ #53 archive browser

@Composable
fun ArchiveRoute(back: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val scope = rememberCoroutineScope()
    var arc by remember { mutableStateOf<Pair<String, List<Archives.Entry>>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Archives.list(BookSource.readPlain(ctx, uri.toString())!!) } }
            r.onSuccess { arc = uri.toString() to it; error = null }.onFailure { error = (it as? Archives.ArchiveException)?.reason ?: "corrupt" }
        }
    }
    val folderPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        scope.launch {
            val id = withContext(Dispatchers.IO) { ImageFolders.add(app, uri.toString()) }
            Toast.makeText(ctx, if (id != null) R.string.a_comic_added else R.string.a_comic_too_few, Toast.LENGTH_SHORT).show()
        }
    }
    ArchiveScreen(arc, error, back, onPick = { pick.launch(arrayOf("application/zip", "application/x-7z-compressed", "application/vnd.rar", "application/x-rar-compressed", "application/octet-stream", "*/*")) },
        onPickFolder = { folderPick.launch(null) }) { e ->
        val a = arc ?: return@ArchiveScreen
        scope.launch {
            val id = withContext(Dispatchers.IO) { ImageFolders.addArchiveEntry(app, a.first, e) }
            if (id != null) ctx.startActivity(ReaderActivity.intent(ctx, id)) else Toast.makeText(ctx, R.string.a_unsupported_entry, Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
fun ArchiveScreen(arc: Pair<String, List<Archives.Entry>>?, error: String?, back: () -> Unit, onPick: () -> Unit, onPickFolder: () -> Unit, onEntry: (Archives.Entry) -> Unit) {
    AScreen(stringResource(R.string.a_archive), back) {
        AGroup {
            ARow(stringResource(R.string.a_open_archive), stringResource(R.string.a_open_archive_sub), E3.Package, onClick = onPick)
            ARow(stringResource(R.string.a_image_folder), stringResource(R.string.a_image_folder_sub), E3.ArtistPalette, onClick = onPickFolder)
        }
        error?.let { ANote(stringResource(if (it == "rar") R.string.a_err_rar else R.string.a_err_archive)) }
        arc?.let { (_, entries) ->
            val books = entries.filter { app.sutoor.reader.data.BookFormat.of(it.name) != null }
            AGroup(stringResource(R.string.a_archive_books, books.size, entries.size)) {
                if (books.isEmpty()) ANote(stringResource(R.string.a_archive_no_books))
                books.sortedWith(Archives.naturalOrder.let { o -> Comparator { x, y -> o.compare(x.name, y.name) } }).forEach { e ->
                    ARow(e.name.substringAfterLast('/'), listOf(e.name.substringBeforeLast('/', ""), LibraryModel.humanSize(e.size)).filter { it.isNotEmpty() }.joinToString(" · "), E3.ClosedBook) { onEntry(e) }
                }
            }
        }
    }
}

/** #53/#54 cards for books inside archives and for image folders. */
object ImageFolders {
    fun add(app: app.sutoor.reader.SutoorApp, folder: String): Long? {
        val images = BookSource.imagesIn(app, folder)
        if (images.size < BookSource.MIN_COMIC_PAGES) return null
        val uri = BookSource.imagesUri(folder)
        val key = "img-" + CoverGen.hash(folder).toString(16) + "-" + images.size
        val name = android.net.Uri.decode(folder.trimEnd('/').substringAfterLast('/').substringAfterLast(':')).ifBlank { "Comic" } + ".cbz"
        val id = app.repo.upsert(key, uri, name, app.sutoor.reader.data.BookFormat.CBZ, images.values.sumOf { it.size.toLong() }, null)
        app.repo.refresh(); return id
    }

    fun addArchiveEntry(app: app.sutoor.reader.SutoorApp, archive: String, e: Archives.Entry): Long? {
        val fmt = app.sutoor.reader.data.BookFormat.of(e.name) ?: return null
        val uri = BookSource.archiveUri(archive, e.name)
        val key = "arc-" + CoverGen.hash(archive + "!" + e.name).toString(16) + "-" + e.size.toString(16)
        val id = app.repo.upsert(key, uri, e.name.substringAfterLast('/'), fmt, e.size, archive.substringAfterLast('/').substringAfterLast("%2F"))
        app.repo.refresh(); return id
    }
}
