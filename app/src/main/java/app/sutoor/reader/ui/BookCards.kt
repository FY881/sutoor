package app.sutoor.reader.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sutoor.reader.R
import app.sutoor.reader.data.Book
import app.sutoor.reader.data.BookFormat
import app.sutoor.reader.data.LibraryModel
import app.sutoor.reader.ui.glass.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Callbacks a book card needs (ReadEra card: open, ⋮ menu, long-press select, 4 inline toggles). */
data class CardActions(
    val open: (Book) -> Unit,
    val menu: (Book) -> Unit,
    val select: (Book) -> Unit,
    val favorite: (Book) -> Unit,
    val toRead: (Book) -> Unit,
    val haveRead: (Book) -> Unit,
    val collections: (Book) -> Unit,
)

// ---------------------------------------------------------------------------- covers
private val coverCache = LruCache<String, ImageBitmap>(80)

/** Book cover with physical depth: soft drop shadow, spine shade and a glossy sheen (reads like a real book on glass). */
@Composable
fun Cover(b: Book, modifier: Modifier = Modifier, showBadges: Boolean = true) {
    val img by produceState(coverCache.get(b.coverPath ?: ""), b.coverPath) {
        val p = b.coverPath ?: return@produceState
        if (value == null) value = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(p)?.asImageBitmap() }.getOrNull() }?.also { coverCache.put(p, it) }
    }
    val shape = RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 6.dp, bottomEnd = 6.dp)
    Box(modifier.shadow(6.dp, shape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f)).clip(shape)) {
        val i = img
        if (i != null) Image(i, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else {
            val c = Color(b.format.color)
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(c, c.copy(red = c.red * 0.6f, green = c.green * 0.6f, blue = c.blue * 0.6f)))).padding(8.dp)) {
                Text(b.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 5, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center))
                b.author?.let { Text(it, color = Color.White.copy(alpha = 0.8f), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.TopCenter)) }
                Text(b.format.label, color = Color.White.copy(alpha = 0.85f), fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomCenter))
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.28f), 0.035f to Color.White.copy(alpha = 0.14f), 0.07f to Color.Transparent)))
        if (!Glass.colors.flat) Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.14f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.12f)), start = Offset.Zero, end = Offset.Infinite)))
        if (showBadges && b.format !in BookFormat.readable) Box(Modifier.align(Alignment.TopStart).padding(4.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 6.dp, vertical = 1.dp)) {
            Text(stringResource(R.string.soon), color = Color.White, fontSize = 9.sp)
        }
    }
}

/** ReadEra progress line: thin track with a dot at the reading position (amber fill up to the dot). RTL-mirrored. */
@Composable
fun ProgressDotLine(progress: Float, modifier: Modifier = Modifier, dot: Dp = 7.dp) {
    val c = Glass.colors
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.fillMaxWidth().height(dot)) {
        val y = size.height / 2
        val r = dot.toPx() / 2
        val p = progress.coerceIn(0f, 1f)
        val x0 = r; val x1 = size.width - r
        val px = if (rtl) x1 - (x1 - x0) * p else x0 + (x1 - x0) * p
        drawLine(c.text.copy(alpha = 0.22f), Offset(x0, y), Offset(x1, y), strokeWidth = 1.2.dp.toPx())
        if (p > 0f) {
            drawLine(c.accent.copy(alpha = 0.85f), Offset(if (rtl) x1 else x0, y), Offset(px, y), strokeWidth = 2.dp.toPx())
            drawCircle(c.accent, r, Offset(px, y))
        }
    }
}

@Composable
private fun ToggleIcon(icon: ImageVector, on: Boolean, desc: String, onClick: () -> Unit) {
    val c = Glass.colors
    GlassBarIcon(onClick = onClick, contentDescription = desc) { Icon(icon, desc, tint = if (on) c.accent else c.text.copy(alpha = 0.62f), modifier = Modifier.size(22.dp)) }
}

/** Selection overlay (multi-select action mode). */
private fun Modifier.selectedRing(selected: Boolean, color: Color, shape: RoundedCornerShape) = if (selected) this.border(2.dp, color, shape) else this

// ---------------------------------------------------------------------------- FULL (ReadEra default)
@Composable
fun BookCardFull(b: Book, a: CardActions, selected: Boolean = false, selecting: Boolean = false, inCollection: Boolean = false) {
    val c = Glass.colors
    val shape = RoundedCornerShape(GlassTokens.radiusS)
    GlassCard(
        Modifier.fillMaxWidth().selectedRing(selected, c.accent, shape), shape = shape, elevation = 3.dp, padding = PaddingValues(10.dp),
        onClick = { if (selecting) a.select(b) else a.open(b) }, onLongClick = { a.select(b) },
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Cover(b, Modifier.width(88.dp).height(126.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(b.title, style = Glass.type.headline, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                b.author?.takeIf { it.isNotBlank() }?.let { Text(it, style = Glass.type.subhead, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Text("${b.format.label}, ${LibraryModel.humanSize(b.size)}", style = Glass.type.footnote, color = c.textSecondary)
                if (b.missing) Text(stringResource(R.string.file_missing_short), style = Glass.type.caption, color = Color(0xFFFF8A80))
                Spacer(Modifier.weight(1f))
                ProgressDotLine(b.progression.toFloat(), Modifier.padding(vertical = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    if (b.inTrash) {
                        Text(stringResource(R.string.in_trash), style = Glass.type.caption, color = c.textSecondary, modifier = Modifier.weight(1f))
                    } else {
                        ToggleIcon(if (b.favorite) Icons.Filled.Star else Icons.Outlined.StarBorder, b.favorite, stringResource(R.string.sec_favorites)) { a.favorite(b) }
                        ToggleIcon(Icons.Outlined.Schedule, b.toRead, stringResource(R.string.sec_to_read)) { a.toRead(b) }
                        ToggleIcon(Icons.Filled.DoneAll, b.haveRead, stringResource(R.string.sec_have_read)) { a.haveRead(b) }
                        ToggleIcon(Icons.Outlined.CollectionsBookmark, inCollection, stringResource(R.string.sec_collections)) { a.collections(b) }
                    }
                    GlassBarIcon(onClick = { a.menu(b) }, contentDescription = stringResource(R.string.more)) { Icon(Icons.Default.MoreVert, null, tint = c.text.copy(alpha = 0.7f)) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- BRIEF (text rows)
@Composable
fun BookCardBrief(b: Book, a: CardActions, selected: Boolean = false, selecting: Boolean = false) {
    val c = Glass.colors
    val shape = RoundedCornerShape(12.dp)
    GlassCard(Modifier.fillMaxWidth().selectedRing(selected, c.accent, shape), shape = shape, elevation = 1.dp, padding = PaddingValues(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        onClick = { if (selecting) a.select(b) else a.open(b) }, onLongClick = { a.select(b) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(b.title, style = Glass.type.subhead, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(b.author?.takeIf { it.isNotBlank() }, "${b.format.label}, ${LibraryModel.humanSize(b.size)}").joinToString(" · "), style = Glass.type.caption, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (b.progression > 0) Text("${(b.progression * 100).toInt()}%", style = Glass.type.caption, color = c.accent)
            if (b.favorite) Icon(Icons.Filled.Star, null, tint = c.accent, modifier = Modifier.padding(start = 6.dp).size(16.dp))
            GlassBarIcon(onClick = { a.menu(b) }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more), tint = c.text.copy(alpha = 0.7f)) }
        }
    }
}

// ---------------------------------------------------------------------------- THUMBNAILS (small cover rows)
@Composable
fun BookCardThumb(b: Book, a: CardActions, selected: Boolean = false, selecting: Boolean = false) {
    val c = Glass.colors
    val shape = RoundedCornerShape(12.dp)
    GlassCard(Modifier.fillMaxWidth().selectedRing(selected, c.accent, shape), shape = shape, elevation = 2.dp, padding = PaddingValues(8.dp),
        onClick = { if (selecting) a.select(b) else a.open(b) }, onLongClick = { a.select(b) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(b, Modifier.width(46.dp).height(66.dp), showBadges = false)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(b.title, style = Glass.type.subhead, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                b.author?.takeIf { it.isNotBlank() }?.let { Text(it, style = Glass.type.caption, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                ProgressDotLine(b.progression.toFloat(), Modifier.padding(top = 6.dp), dot = 5.dp)
            }
            GlassBarIcon(onClick = { a.menu(b) }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more), tint = c.text.copy(alpha = 0.7f)) }
        }
    }
}

// ---------------------------------------------------------------------------- GRID (bare covers, ⋮ in the corner)
@Composable
fun BookCardGrid(b: Book, a: CardActions, selected: Boolean = false, selecting: Boolean = false) {
    val c = Glass.colors
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.springPress(src, 0.96f).combinedClickableNoRipple(src, { if (selecting) a.select(b) else a.open(b) }, { a.select(b) }).selectedRing(selected, c.accent, shape)) {
        Cover(b, Modifier.fillMaxWidth().aspectRatio(0.68f))
        if (b.progression > 0) ProgressDotLine(b.progression.toFloat(), Modifier.align(Alignment.BottomCenter).padding(horizontal = 6.dp, vertical = 6.dp), dot = 5.dp)
        Box(Modifier.align(Alignment.TopEnd).padding(2.dp).size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))) {
            GlassBarIcon(onClick = { a.menu(b) }, modifier = Modifier.fillMaxSize()) { Icon(Icons.Default.MoreVert, stringResource(R.string.more), tint = Color.White, modifier = Modifier.size(18.dp)) }
        }
        if (b.favorite) Icon(Icons.Filled.Star, null, tint = c.accent, modifier = Modifier.align(Alignment.TopStart).padding(4.dp).size(18.dp))
    }
}
