package app.sutoor.reader.library.ui

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R
import app.sutoor.reader.app
import app.sutoor.reader.data.Book
import app.sutoor.reader.data.BookFormat
import app.sutoor.reader.library.OpenLibrary
import app.sutoor.reader.library.TrackA
import app.sutoor.reader.privacy.NetGuard
import app.sutoor.reader.ui.glass.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// ================================================================================================ #11 Open Library covers

@Composable
fun CoversRoute(back: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val st by TrackA.prefs.s.collectAsState()
    val books by app.repo.books.collectAsState()
    val scope = rememberCoroutineScope()
    var hits by remember { mutableStateOf<Pair<Book, List<OpenLibrary.Hit>>?>(null) }
    var busy by remember { mutableStateOf<Long?>(null) }
    val missing = books.filter { it.coverPath == null && !it.inTrash && RepoHooksVisible(it) && it.format != BookFormat.CBZ }
    CoversScreen(st.openLibrary, missing, busy, back, onEnable = { TrackA.prefs.set { s -> s.copy(openLibrary = true) } }) { b ->
        busy = b.id
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { OpenLibrary.search(b.title, b.author) } }
            busy = null
            r.onSuccess { if (it.isEmpty()) Toast.makeText(ctx, R.string.a_ol_none, Toast.LENGTH_SHORT).show() else hits = b to it }
                .onFailure { Toast.makeText(ctx, if (it is NetGuard.OfflineException) R.string.a_offline_blocked else R.string.a_download_failed, Toast.LENGTH_SHORT).show() }
        }
    }
    hits?.let { (b, list) ->
        GlassDialog({ hits = null }, b.title, emoji = E3.Magnifier, confirm = { GlassTextAction(stringResource(R.string.a_cancel), { hits = null }) }) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                list.forEach { h ->
                    ARow(h.title, listOfNotNull(h.author, h.year?.toString(), if (h.coverId == null) ctx.getString(R.string.a_ol_no_cover) else null).joinToString(" · "), E3.ClosedBook) {
                        hits = null; busy = b.id
                        scope.launch {
                            val path = withContext(Dispatchers.IO) {
                                runCatching {
                                    val bytes = OpenLibrary.cover(h)
                                    bytes?.let { File(ctx.filesDir, "covers/${b.id}.jpg").apply { parentFile?.mkdirs(); writeBytes(it) }.absolutePath }
                                }.getOrNull()
                            }
                            app.repo.updateMeta(b.id, null, if (b.author.isNullOrBlank()) h.author else null, path)
                            busy = null
                            Toast.makeText(ctx, if (path != null) R.string.a_ol_applied else R.string.a_ol_meta_only, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CoversScreen(enabled: Boolean, missing: List<Book>, busy: Long?, back: () -> Unit, onEnable: () -> Unit, onBook: (Book) -> Unit) {
    AScreen(stringResource(R.string.a_ol), back) {
        if (!enabled) {
            AEmpty(E3.Globe, stringResource(R.string.a_ol_off), stringResource(R.string.a_md_openlibrary_sub)) { APrimary(stringResource(R.string.a_ol_enable), onEnable) }
            return@AScreen
        }
        if (missing.isEmpty()) AEmpty(E3.CheckMark, stringResource(R.string.a_ol_all_have))
        else AGroup(stringResource(R.string.a_ol_missing, missing.size)) {
            missing.take(200).forEach { b ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    GeneratedCover(b.title, b.author, b.language, Modifier.size(40.dp, 58.dp), compact = true)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) { ARow(b.title, b.author, null, value = if (busy == b.id) "…" else stringResource(R.string.a_ol_find)) { if (busy == null) onBook(b) } }
                }
            }
        }
        ANote(stringResource(R.string.a_ol_note))
    }
}
