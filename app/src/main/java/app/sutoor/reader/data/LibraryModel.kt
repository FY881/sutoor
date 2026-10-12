package app.sutoor.reader.data

import app.sutoor.reader.library.ArabicText as AR // [track-a]

/**
 * Pure library logic (no Android): ReadEra's 15 drawer sections, 10 sort keys, 4 views, filters and groupings.
 * Kept free of Android types so it is unit-tested on the JVM (LibraryModelTest).
 */
enum class Section(val grouped: Boolean = false, val defaultSort: SortKey = SortKey.NAME, val defaultAsc: Boolean = true) {
    READING_NOW(defaultSort = SortKey.DATE_READ, defaultAsc = false),
    BOOKS,
    FAVORITES,
    TO_READ,
    HAVE_READ,
    AUTHORS(grouped = true, defaultSort = SortKey.LASTNAME),
    SERIES(grouped = true),
    COLLECTIONS(grouped = true),
    QUOTES,
    DICTIONARY,
    FORMATS(grouped = true),
    LANGUAGES(grouped = true),
    FOLDERS(grouped = true),
    DOWNLOADS(defaultSort = SortKey.ADDED, defaultAsc = false),
    TRASH(defaultSort = SortKey.DELETED, defaultAsc = false);

    companion object {
        fun of(name: String?): Section = entries.firstOrNull { it.name == name } ?: BOOKS
    }
}

enum class SortKey { FIRSTNAME, LASTNAME, NAME, FILE_NAME, FORMAT, SIZE, MODIFIED, ADDED, DATE_READ, DELETED }

enum class ViewMode { FULL, BRIEF, THUMBNAILS, GRID;
    companion object { fun of(n: String?) = entries.firstOrNull { it.name == n } ?: FULL }
}

enum class LibFilter { NO_AUTHOR, NO_SERIES, NO_COLLECTION, UNREAD }

data class SortSpec(val key: SortKey, val ascending: Boolean) {
    fun encode() = "${key.name}:${if (ascending) "asc" else "desc"}"
    companion object {
        fun decode(s: String?, section: Section): SortSpec {
            val parts = s?.split(':') ?: emptyList()
            val k = SortKey.entries.firstOrNull { it.name == parts.getOrNull(0) } ?: section.defaultSort
            val asc = when (parts.getOrNull(1)) { "asc" -> true; "desc" -> false; else -> section.defaultAsc }
            return SortSpec(k, asc)
        }
        fun default(section: Section) = SortSpec(section.defaultSort, section.defaultAsc)
    }
}

object LibraryModel {

    /** Sort keys offered per section (ReadEra hides keys that make no sense, e.g. Deleted time outside Trash). */
    fun sortKeysFor(section: Section): List<SortKey> = when (section) {
        Section.AUTHORS -> listOf(SortKey.FIRSTNAME, SortKey.LASTNAME)
        Section.SERIES, Section.COLLECTIONS, Section.FORMATS, Section.LANGUAGES, Section.FOLDERS -> listOf(SortKey.NAME)
        Section.TRASH -> SortKey.entries.toList()
        else -> SortKey.entries.filter { it != SortKey.DELETED }
    }

    fun inSection(b: Book, s: Section): Boolean {
        if (!RepoHooks.visible(b)) return false // [track-a] #128 private shelf / #130 kids mode
        if (s == Section.TRASH) return b.inTrash
        if (b.inTrash) return false
        return when (s) {
            Section.READING_NOW -> b.lastReadAt > 0
            Section.FAVORITES -> b.favorite
            Section.TO_READ -> b.toRead
            Section.HAVE_READ -> b.haveRead
            Section.DOWNLOADS -> isDownload(b)
            else -> !b.missing || b.lastReadAt > 0
        }
    }

    fun isDownload(b: Book): Boolean {
        val p = b.path.lowercase()
        return "/download/" in p || "/downloads/" in p || p.contains("download%2f") || b.folder.equals("Download", true) || b.folder.equals("Downloads", true)
    }

    fun search(list: List<Book>, q: String): List<Book> {
        val t = q.trim()
        if (t.isEmpty()) return list
        // [track-a] #12 + [track-c] #57 (integrator: A's matcher is a superset of i18n.ArabicText.contains) Arabic-aware matching (hamza/ya/ta-marbuta/tashkeel/«ال» insensitive)
        return list.filter { AR.matches(t, it.title, it.author, it.fileName, it.series) }
    }

    fun applyFilters(list: List<Book>, filters: Set<LibFilter>, collections: Map<Long, Set<Long>>): List<Book> = list.filter { b ->
        filters.all { f ->
            when (f) {
                LibFilter.NO_AUTHOR -> b.author.isNullOrBlank()
                LibFilter.NO_SERIES -> b.series.isNullOrBlank()
                LibFilter.NO_COLLECTION -> collections[b.id].isNullOrEmpty()
                LibFilter.UNREAD -> b.progression <= 0.0 && !b.haveRead
            }
        }
    }

    fun sort(list: List<Book>, spec: SortSpec): List<Book> {
        val c: Comparator<Book> = when (spec.key) {
            // [track-a] #12 Arabic collation, «ال» ignored
            SortKey.FIRSTNAME -> AR.comparatorBy<Book> { firstLast(authorsOf(it).firstOrNull() ?: "\uFFFF").first }
            SortKey.LASTNAME -> AR.comparatorBy<Book> { firstLast(authorsOf(it).firstOrNull() ?: "\uFFFF").second }
            SortKey.NAME -> AR.comparatorBy<Book> { it.title }
            SortKey.FILE_NAME -> AR.comparatorBy<Book> { it.fileName }
            SortKey.FORMAT -> compareBy { it.format.ordinal }
            SortKey.SIZE -> compareBy { it.size }
            SortKey.MODIFIED -> compareBy { it.modifiedAt }
            SortKey.ADDED -> compareBy { it.addedAt }
            SortKey.DATE_READ -> compareBy { it.lastReadAt }
            SortKey.DELETED -> compareBy { it.deletedAt }
        }
        val tie = AR.comparatorBy<Book> { it.title } // [track-a]
        return list.sortedWith((if (spec.ascending) c else c.reversed()).then(tie))
    }

    /** Splits "A, B & C" / "أ، ب و ج" into authors. */
    fun authorsOf(b: Book): List<String> = splitAuthors(b.author)

    fun splitAuthors(s: String?): List<String> =
        s?.split(Regex("\\s*(,|،|;|&|\\band\\b|\\s+و\\s+)\\s*"))?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

    /** ("Leo Tolstoy") → ("Leo", "Tolstoy"); single word → (word, word). */
    fun firstLast(name: String): Pair<String, String> {
        val p = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return if (p.size <= 1) (p.firstOrNull() ?: "") to (p.firstOrNull() ?: "") else p.first() to p.last()
    }

    /** Group key(s) of a book for a grouped section; a book can sit in several groups (several authors). */
    fun groupKeys(b: Book, s: Section, unknown: String, collections: Map<Long, Set<Long>> = emptyMap(), collectionNames: Map<Long, String> = emptyMap()): List<String> = when (s) {
        Section.AUTHORS -> authorsOf(b).ifEmpty { listOf(unknown) }
        Section.SERIES -> listOfNotNull(b.series?.takeIf { it.isNotBlank() })
        Section.COLLECTIONS -> collections[b.id].orEmpty().mapNotNull { collectionNames[it] }
        Section.FORMATS -> listOf(b.format.label)
        Section.LANGUAGES -> listOf(b.language?.takeIf { it.isNotBlank() }?.lowercase()?.substringBefore('-') ?: guessLanguage(b.title))
        Section.FOLDERS -> listOf(folderOf(b))
        else -> emptyList()
    }

    fun groups(list: List<Book>, s: Section, unknown: String, collections: Map<Long, Set<Long>> = emptyMap(), collectionNames: Map<Long, String> = emptyMap()): Map<String, List<Book>> {
        val m = LinkedHashMap<String, MutableList<Book>>()
        list.forEach { b -> groupKeys(b, s, unknown, collections, collectionNames).forEach { k -> m.getOrPut(k) { mutableListOf() } += b } }
        return m
    }

    fun sortGroups(keys: Iterable<String>, s: Section, byLast: Boolean): List<String> =
        if (s == Section.AUTHORS && byLast) keys.sortedWith(AR.comparatorBy { firstLast(it).second }) // [track-a] #12
        else keys.sortedWith(AR.comparator)

    fun folderOf(b: Book): String {
        val p = b.path
        val i = p.lastIndexOf('/')
        return if (i > 0) p.substring(0, i) else (b.folder ?: "/")
    }

    /** Very small script-based language guess for books without metadata (Arabic script → ar, Cyrillic → ru, else en). */
    fun guessLanguage(text: String): String {
        var ar = 0; var cy = 0; var la = 0
        for (ch in text) when {
            ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' || ch in '\uFB50'..'\uFEFF' -> ar++
            ch in '\u0400'..'\u04FF' -> cy++
            ch.isLetter() -> la++
        }
        return when { ar > 0 && ar >= la -> "ar"; cy > la -> "ru"; else -> "en" }
    }

    /** file:///storage/.. → /storage/..; SAF document uri → decoded document path (primary: → /storage/emulated/0/). */
    fun pathOf(uri: String): String {
        if (uri.startsWith("file://")) return decodePercent(uri.removePrefix("file://"))
        val doc = decodePercent(uri.substringAfterLast("/document/", uri))
        return if (doc.startsWith("primary:")) "/storage/emulated/0/" + doc.removePrefix("primary:") else doc
    }

    fun decodePercent(s: String): String {
        if ('%' !in s) return s
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '%' && i + 2 < s.length) {
                val h = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (h != null) { out.write(h); i += 3; continue }
            }
            out.write(c.toString().toByteArray(Charsets.UTF_8)); i++
        }
        return out.toString("UTF-8")
    }

    fun humanSize(s: Long): String = when {
        s >= 1 shl 20 -> String.format(java.util.Locale.US, "%.1f MB", s / 1048576.0)
        s >= 1 shl 10 -> "${s / 1024} KB"
        else -> "$s B"
    }
}
