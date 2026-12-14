package app.sutoor.reader.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R
import app.sutoor.reader.data.AnnKind
import app.sutoor.reader.data.Annotation
import app.sutoor.reader.ui.QuoteCard
import app.sutoor.reader.ui.TextInputDialog
import app.sutoor.reader.ui.glass.*
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator

/** ReadEra's Contents · Bookmarks · Quotes screen (one full-screen view with three tabs, amber underline). */
@Composable
fun NavScreen(h: ReaderHost, tab: Int, onTab: (Int) -> Unit, close: () -> Unit) {
    val ui = h.ui
    val c = Glass.colors
    var menu by remember { mutableStateOf(false) }
    val toc = ui.toc.value
    var expanded by remember(toc) { mutableStateOf(toc.indices.toSet()) }
    var rename by remember { mutableStateOf<Annotation?>(null) }
    BackHandler(onBack = close)
    val ctx = LocalContext.current
    val anns = ui.annotations.value
    val bookmarks = remember(anns) { anns.filter { it.kind == AnnKind.BOOKMARK } }
    val quotes = remember(anns) { anns.filter { it.kind != AnnKind.BOOKMARK } }

    GlassBackdrop {
        Column(Modifier.fillMaxSize()) {
            GlassToolbar(blur = false) { // opaque bar: nothing scrolls under it, a live blur here only re-blurred the static mesh
                GlassToolbarRow(
                    navigation = { GlassBarIcon(onClick = close, contentDescription = stringResource(R.string.back)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = c.text) } },
                    title = { Text(ui.title.value, maxLines = 1, overflow = TextOverflow.Ellipsis, color = c.text) },
                    actions = {
                        Box {
                            GlassBarIcon(onClick = { menu = true }, contentDescription = stringResource(R.string.more)) { Icon(Icons.Default.MoreVert, null, tint = c.text) }
                            GlassMenu(menu, { menu = false }) {
                                when (tab) {
                                    0 -> {
                                        GlassMenuItem(stringResource(R.string.expand_all), { menu = false; expanded = toc.indices.toSet() })
                                        GlassMenuItem(stringResource(R.string.collapse_all), { menu = false; expanded = emptySet() })
                                    }
                                    1 -> {
                                        GlassMenuItem(stringResource(R.string.add_bookmark), { menu = false; h.addBookmark() })
                                        if (bookmarks.isNotEmpty()) GlassMenuItem(stringResource(R.string.delete_all), { menu = false; h.deleteAll(true) })
                                    }
                                    else -> {
                                        if (quotes.isNotEmpty()) GlassMenuItem(stringResource(R.string.share), { menu = false; h.exportNotes() })
                                        if (quotes.isNotEmpty()) GlassMenuItem(stringResource(R.string.delete_all), { menu = false; h.deleteAll(false) })
                                    }
                                }
                            }
                        }
                    },
                )
                GlassTabs(listOf(stringResource(R.string.contents), stringResource(R.string.bookmarks), stringResource(R.string.quotes)), tab, onTab)
            }
            when (tab) {
                0 -> ContentsList(h, toc, expanded, { i -> expanded = if (i in expanded) expanded - i else expanded + i }, close)
                1 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (bookmarks.isEmpty()) item { Empty(stringResource(R.string.no_bookmarks)) }
                    itemsIndexed(bookmarks, key = { _, a -> a.id }) { i, a ->
                        var m by remember { mutableStateOf(false) }
                        GlassCard(Modifier.fillMaxWidth(), onClick = { locatorOf(a)?.let { h.go(it) }; close() }, elevation = 2.dp, shape = RoundedCornerShape(12.dp), padding = PaddingValues(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Bookmark, null, tint = ReadEra.Link)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(a.note ?: stringResource(R.string.bookmark_n, i + 1), style = Glass.type.headline, color = c.text)
                                    Text(listOfNotNull(a.chapter?.takeIf { it.isNotBlank() }, "${(a.progression * 100).toInt()}%").joinToString(" · "), style = Glass.type.caption, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    a.text?.takeIf { it.isNotBlank() }?.let { Text(it.trim(), style = Glass.type.footnote, color = c.textTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                                }
                                Box {
                                    GlassBarIcon(onClick = { m = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more), tint = c.text.copy(alpha = 0.7f)) }
                                    GlassMenu(m, { m = false }) {
                                        GlassMenuItem(stringResource(R.string.rename), { m = false; rename = a })
                                        GlassMenuItem(stringResource(R.string.delete), { m = false; h.deleteAnnotation(a) })
                                    }
                                }
                            }
                        }
                    }
                }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (quotes.isEmpty()) item { Empty(stringResource(R.string.no_notes)) }
                    items(quotes, key = { it.id }) { a ->
                        QuoteCard(a, a.chapter?.takeIf { it.isNotBlank() }, onClick = { locatorOf(a)?.let { h.go(it) }; close() },
                            onShare = { h.shareText(TextActions.quoteText(a.text.orEmpty(), ui.title.value, ui.author.value, a.note)) },
                            onCopy = { h.copyText(a.text.orEmpty()) }, onDelete = { h.deleteAnnotation(a) }, onEdit = { ui.editing.value = a })
                    }
                }
            }
        }
    }
    rename?.let { a -> TextInputDialog(stringResource(R.string.rename), a.note.orEmpty(), { rename = null }) { h.renameBookmark(a, it) } }
}

private fun locatorOf(a: Annotation): Locator? = runCatching { Locator.fromJSON(JSONObject(a.locator)) }.getOrNull()

@Composable
private fun Empty(t: String) = Text(t, Modifier.fillMaxWidth().padding(32.dp), style = Glass.type.callout, color = Glass.colors.textSecondary)

@Composable
private fun ContentsList(h: ReaderHost, toc: List<Pair<Int, org.readium.r2.shared.publication.Link>>, expanded: Set<Int>, toggle: (Int) -> Unit, close: () -> Unit) {
    val ui = h.ui
    val c = Glass.colors
    val current = ui.locator.value?.href?.toString()?.substringBefore('#')
    val hrefs = ui.positionHrefs.value
    // visible rows: an entry is hidden when any ancestor is collapsed
    val visible = remember(toc, expanded) {
        val out = mutableListOf<Int>(); val stack = ArrayDeque<Pair<Int, Boolean>>() // (depth, open)
        toc.forEachIndexed { i, (d, _) ->
            while (stack.isNotEmpty() && stack.last().first >= d) stack.removeLast()
            if (stack.all { it.second }) out += i
            stack.addLast(d to (i in expanded))
        }
        out
    }
    if (toc.isEmpty()) { Empty(stringResource(R.string.no_toc)); return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
        items(visible, key = { it }) { i ->
            val (depth, link) = toc[i]
            val href = link.url().toString().substringBefore('#')
            val isCur = href == current
            val hasChildren = i + 1 < toc.size && toc[i + 1].first > depth
            val page = hrefs.indexOf(href).takeIf { it >= 0 }?.plus(1)
            Row(
                Modifier.fillMaxWidth().clickable { h.go(link); close() }.background(if (isCur) c.accent.copy(alpha = 0.14f) else Color.Transparent)
                    .padding(start = (8 + depth * 18).dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasChildren) GlassBarIcon(onClick = { toggle(i) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.textSecondary, modifier = Modifier.rotate(if (i in expanded) 90f else 0f))
                } else Spacer(Modifier.width(42.dp))
                Text(link.title ?: href.substringAfterLast('/'), Modifier.weight(1f).padding(vertical = 8.dp), style = Glass.type.body,
                    fontWeight = if (depth == 0) FontWeight.SemiBold else FontWeight.Normal, color = if (isCur) c.accent else c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                page?.let { Text("$it", style = Glass.type.caption, color = c.textSecondary) }
            }
            HorizontalDivider(color = c.separator)
        }
    }
}
