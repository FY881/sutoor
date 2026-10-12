package app.sutoor.reader.library

import app.sutoor.reader.data.Book
import app.sutoor.reader.data.BookFormat
import app.sutoor.reader.data.LibraryModel

/** [track-a] Pure library logic for #7, #8, #9, #10 and #14 (JVM unit-tested in LibraryLogicTest). */

// ------------------------------------------------------------------------------------------------ #8 duplicates
object Duplicates {
    /** Identity of a file's content: full SHA-1 when known, else the scan key (size + head/tail hash). */
    fun identity(b: Book, sha1: String?): String = if (!sha1.isNullOrBlank()) "${b.size}:$sha1" else "key:${b.key}"

    /**
     * Groups of 2+ cards that are the same book: same full SHA-1 + size, or (no hash yet) same size, same format
     * and same normalised title. Trash is ignored.
     */
    fun groups(books: List<Book>, sha1: Map<Long, String?>): List<List<Book>> {
        val live = books.filter { !it.inTrash }
        val byHash = live.filter { !sha1[it.id].isNullOrBlank() }.groupBy { identity(it, sha1[it.id]) }.values.filter { it.size > 1 }
        val hashed = byHash.flatten().map { it.id }.toSet()
        val byTitle = live.filter { it.id !in hashed && sha1[it.id].isNullOrBlank() }
            .groupBy { Triple(it.size, it.format, ArabicText.normalize(it.title)) }.values.filter { it.size > 1 }
        return (byHash + byTitle).map { g -> g.sortedWith(keepOrder) }
    }

    /** Which card to keep: the one read last, then most progress, then most recently added, then not missing. */
    val keepOrder: Comparator<Book> = compareByDescending<Book> { if (it.missing) 0 else 1 }
        .thenByDescending { it.lastReadAt }.thenByDescending { it.progression }.thenBy { it.addedAt }

    data class Merge(val keep: Book, val drop: List<Book>, val progression: Double, val locator: String?, val lastReadAt: Long,
                     val favorite: Boolean, val toRead: Boolean, val haveRead: Boolean, val rating: Int)

    /** Merged card: furthest reading position, union of flags, best rating; annotations are moved by the store. */
    fun plan(group: List<Book>): Merge {
        val sorted = group.sortedWith(keepOrder)
        val keep = sorted.first()
        val furthest = group.maxByOrNull { it.progression } ?: keep
        val pick = if (keep.lastReadAt >= furthest.lastReadAt || keep.progression >= furthest.progression) keep else furthest
        return Merge(
            keep, sorted.drop(1), pick.progression, pick.locator, group.maxOf { it.lastReadAt },
            group.any { it.favorite }, group.any { it.toRead } && !group.any { it.haveRead }, group.any { it.haveRead }, group.maxOf { it.rating },
        )
    }
}

// ------------------------------------------------------------------------------------------------ #9 smart collections
enum class RuleField { FORMAT, AUTHOR, TITLE, SERIES, LANGUAGE, TAG, PROGRESS, ADDED_DAYS, READ_DAYS, FAVORITE, FINISHED, UNREAD, SIZE_MB }
enum class RuleOp { IS, IS_NOT, CONTAINS, LESS, MORE }

data class Rule(val field: RuleField, val op: RuleOp, val value: String)

data class SmartRules(val all: Boolean, val rules: List<Rule>) {
    fun encode(): String = MiniJson.write(mapOf("all" to all, "rules" to rules.map { mapOf("f" to it.field.name, "o" to it.op.name, "v" to it.value) }))

    fun matches(b: Book, tags: Set<String>, now: Long): Boolean {
        if (b.inTrash || rules.isEmpty()) return false
        val r = rules.map { evaluate(it, b, tags, now) }
        return if (all) r.all { it } else r.any { it }
    }

    companion object {
        fun decode(s: String): SmartRules? = runCatching {
            val m = MiniJson.obj(s)
            SmartRules(m.bool("all") ?: true, m.maps("rules").mapNotNull { r ->
                val f = RuleField.entries.firstOrNull { it.name == r.str("f") } ?: return@mapNotNull null
                val o = RuleOp.entries.firstOrNull { it.name == r.str("o") } ?: return@mapNotNull null
                Rule(f, o, r.str("v") ?: "")
            })
        }.getOrNull()

        private const val DAY = 86_400_000L

        fun evaluate(r: Rule, b: Book, tags: Set<String>, now: Long): Boolean {
            fun text(v: String?): Boolean {
                val t = ArabicText.normalize(v ?: ""); val q = ArabicText.normalize(r.value)
                return when (r.op) {
                    RuleOp.IS -> t == q; RuleOp.IS_NOT -> t != q
                    RuleOp.CONTAINS -> q.isNotEmpty() && t.contains(q)
                    else -> false
                }
            }
            fun num(v: Double): Boolean {
                val q = r.value.toDoubleOrNull() ?: return false
                return when (r.op) { RuleOp.LESS -> v < q; RuleOp.MORE -> v > q; RuleOp.IS -> v == q; RuleOp.IS_NOT -> v != q; else -> false }
            }
            return when (r.field) {
                RuleField.FORMAT -> {
                    val set = r.value.split(',').map { it.trim().uppercase() }.toSet()
                    val f = b.format.name in set || b.format.label in set
                    if (r.op == RuleOp.IS_NOT) !f else f
                }
                RuleField.AUTHOR -> if (r.op == RuleOp.IS || r.op == RuleOp.IS_NOT) {
                    val hit = LibraryModel.authorsOf(b).any { ArabicText.normalize(it) == ArabicText.normalize(r.value) }
                    if (r.op == RuleOp.IS) hit else !hit
                } else text(b.author)
                RuleField.TITLE -> text(b.title)
                RuleField.SERIES -> text(b.series)
                RuleField.LANGUAGE -> text(b.language ?: LibraryModel.guessLanguage(b.title))
                RuleField.TAG -> {
                    val hit = tags.any { ArabicText.normalize(it) == ArabicText.normalize(r.value) }
                    if (r.op == RuleOp.IS_NOT) !hit else hit
                }
                RuleField.PROGRESS -> num(b.progression * 100)
                RuleField.ADDED_DAYS -> num(((now - b.addedAt).coerceAtLeast(0) / DAY).toDouble())
                RuleField.READ_DAYS -> b.lastReadAt > 0 && num(((now - b.lastReadAt).coerceAtLeast(0) / DAY).toDouble())
                RuleField.SIZE_MB -> num(b.size / 1_048_576.0)
                RuleField.FAVORITE -> b.favorite == (r.op != RuleOp.IS_NOT)
                RuleField.FINISHED -> (b.haveRead || b.progression >= 0.98) == (r.op != RuleOp.IS_NOT)
                RuleField.UNREAD -> (b.progression <= 0.0 && !b.haveRead) == (r.op != RuleOp.IS_NOT)
            }
        }

        /** Ready-made shelves offered when creating a smart collection. */
        val presets: List<Pair<String, SmartRules>> = listOf(
            "unfinished" to SmartRules(true, listOf(Rule(RuleField.PROGRESS, RuleOp.MORE, "0"), Rule(RuleField.FINISHED, RuleOp.IS_NOT, ""))),
            "new" to SmartRules(true, listOf(Rule(RuleField.ADDED_DAYS, RuleOp.LESS, "30"))),
            "comics" to SmartRules(true, listOf(Rule(RuleField.FORMAT, RuleOp.IS, "CBZ,CBR,CB7"))),
            "arabic" to SmartRules(true, listOf(Rule(RuleField.LANGUAGE, RuleOp.IS, "ar"))),
            "pdf" to SmartRules(true, listOf(Rule(RuleField.FORMAT, RuleOp.IS, "PDF"))),
            "finished" to SmartRules(true, listOf(Rule(RuleField.FINISHED, RuleOp.IS, ""))),
        )
    }
}

// ------------------------------------------------------------------------------------------------ #10 tag colours
object TagColors {
    /** 12 label colours (index 1..12; 0 = none). Chosen to stay legible as chips on light and dark glass. */
    val palette: List<Long> = listOf(
        0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF7CB342, 0xFF00897B, 0xFF00ACC1,
        0xFF1E88E5, 0xFF3949AB, 0xFF8E24AA, 0xFFD81B60, 0xFF6D4C41, 0xFF757575,
    )
    fun of(index: Int): Long? = palette.getOrNull(index - 1)
    /** Black or white text on a colour (WCAG relative luminance). */
    fun onColor(argb: Long): Long {
        fun ch(v: Long): Double { val c = (v and 0xFF) / 255.0; return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4) }
        val l = 0.2126 * ch(argb shr 16) + 0.7152 * ch(argb shr 8) + 0.0722 * ch(argb)
        return if (l > 0.40) 0xFF1A1A1A else 0xFFFFFFFF
    }
}

// ------------------------------------------------------------------------------------------------ #7 folder tree
data class FolderNode(val path: String, val name: String, val books: List<Book>, val children: List<FolderNode>) {
    /** Books in this folder and everything below it. */
    val total: Int get() = books.size + children.sumOf { it.total }
}

object FolderTree {
    /** Builds the folder tree of the library from book paths; single-child chains above the books are collapsed. */
    fun build(books: List<Book>): FolderNode {
        val byFolder = books.filter { !it.inTrash && !it.uri.startsWith("sutoor-vault:") }.groupBy { LibraryModel.folderOf(it).trimEnd('/').ifEmpty { "/" } }
        val all = HashSet<String>()
        byFolder.keys.forEach { p -> var cur = p; while (true) { all += cur; val parent = parentOf(cur) ?: break; cur = parent } }
        fun node(path: String): FolderNode {
            val kids = all.filter { parentOf(it) == path }.sortedWith(ArabicText.comparatorBy { nameOf(it) }).map { node(it) }
            return FolderNode(path, nameOf(path), byFolder[path].orEmpty().sortedWith(ArabicText.comparatorBy { it.title }), kids)
        }
        var root = node(if ("/" in all) "/" else all.minByOrNull { it.length } ?: "/")
        while (root.books.isEmpty() && root.children.size == 1) root = root.children[0]
        return root
    }

    fun find(root: FolderNode, path: String): FolderNode? = if (root.path == path) root else root.children.firstNotNullOfOrNull { find(it, path) }

    fun parentOf(p: String): String? {
        if (p == "/" || p.isEmpty()) return null
        val i = p.trimEnd('/').lastIndexOf('/')
        return when { i > 0 -> p.substring(0, i); i == 0 -> "/"; else -> null }
    }
    fun nameOf(p: String) = if (p == "/") "/" else p.trimEnd('/').substringAfterLast('/')

    /** Breadcrumb from the root to [path]. */
    fun crumbs(root: FolderNode, path: String): List<FolderNode> {
        val out = mutableListOf<FolderNode>()
        fun walk(n: FolderNode): Boolean { out += n; if (n.path == path) return true; for (c in n.children) if (walk(c)) return true; out.removeAt(out.size - 1); return false }
        walk(root); return out
    }

    /** A folder name the file system accepts (no separators / reserved chars), or null. */
    fun cleanName(n: String): String? = n.trim().replace(Regex("[\\\\/:*?\"<>|\\u0000]"), "").trim('.', ' ').takeIf { it.isNotEmpty() && it.length <= 120 }
}

// ------------------------------------------------------------------------------------------------ #14 generated covers
object CoverGen {
    data class Style(val background: Long, val accent: Long, val ink: Long, val pattern: Int, val rtl: Boolean)

    /** Hand-picked deep backgrounds (all keep white ink above 4.5:1 contrast). */
    private val backgrounds = listOf(
        0xFF1B4D3E, 0xFF5B2333, 0xFF243B55, 0xFF4A3B2A, 0xFF2D3047, 0xFF3D2C5E, 0xFF0F4C5C, 0xFF6B2D1F,
        0xFF2F4858, 0xFF4E3D42, 0xFF1D3557, 0xFF3A5A40,
    )
    private val accents = listOf(0xFFE9C46A, 0xFFF4A261, 0xFFE76F51, 0xFF2A9D8F, 0xFFA8DADC, 0xFFFFD6A5, 0xFFCDB4DB, 0xFFB5E48C)

    fun hash(s: String): Int { var h = 0x811C9DC5.toInt(); for (c in s) { h = h xor c.code; h *= 0x01000193 }; return h and 0x7FFFFFFF }

    fun style(title: String, author: String?, language: String?): Style {
        val h = hash(ArabicText.normalize(title) + "|" + (author ?: ""))
        val rtl = (language?.substringBefore('-') ?: LibraryModel.guessLanguage(title)) in setOf("ar", "fa", "ur", "he")
        return Style(backgrounds[h % backgrounds.size], accents[(h / backgrounds.size) % accents.size], 0xFFFFFFFF, (h / 97) % 4, rtl)
    }

    /** Greedy line breaking by character budget (long words are kept whole), max [maxLines] with an ellipsis. */
    fun lines(text: String, perLine: Int, maxLines: Int): List<String> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val out = mutableListOf<String>(); var cur = ""
        for (w in words) {
            if (cur.isEmpty()) cur = w
            else if (cur.length + 1 + w.length <= perLine) cur += " $w"
            else { out += cur; cur = w }
        }
        if (cur.isNotEmpty()) out += cur
        if (out.size <= maxLines) return out
        return out.take(maxLines - 1) + (out[maxLines - 1].take(perLine - 1).trimEnd() + "…")
    }

    /** Font size steps down for long titles so they fit the cover. */
    fun titleScale(title: String): Float = when { title.length <= 14 -> 1f; title.length <= 28 -> 0.86f; title.length <= 48 -> 0.74f; else -> 0.64f }

    /** Formats whose books usually lack an embedded cover (generated cover shown instead of a grey box). */
    fun needsCover(f: BookFormat) = f != BookFormat.CBZ && f != BookFormat.CBR && f != BookFormat.CB7
}
