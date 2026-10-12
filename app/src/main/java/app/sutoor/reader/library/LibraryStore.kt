package app.sutoor.reader.library

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import app.sutoor.reader.data.Book
import app.sutoor.reader.data.Repo
import app.sutoor.reader.formats.BookSource
import app.sutoor.reader.privacy.PrivacyGate
import app.sutoor.reader.privacy.PrivacyGate
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest

data class Tag(val id: Long, val name: String, val color: Int, val count: Int = 0)
data class SmartCollection(val id: Long, val name: String, val rules: SmartRules)
data class Profile(val id: Long, val name: String, val emoji: String, val color: Int, val kids: Boolean)
data class SearchHit(val kind: String, val refId: Long, val bookId: Long, val snippet: String)
data class NetEvent(val at: Long, val host: String, val purpose: String, val bytes: Long)

/**
 * [track-a] Data access for the v3 tables (tags, smart collections, profiles, duplicates, private/kids flags,
 * global search index, network log). Shares Repo's SQLite connection.
 */
class LibraryStore(private val context: Context, private val repo: Repo) {
    private val db: SQLiteDatabase get() = repo.sql

    // -------------------------------------------------------------------------------------------- tags (#10)
    fun tags(): List<Tag> = db.rawQuery(
        "SELECT t.id, t.name, t.color, (SELECT COUNT(*) FROM book_tags b WHERE b.tag_id=t.id) + (SELECT COUNT(*) FROM ann_tags a WHERE a.tag_id=t.id) FROM tags t ORDER BY t.name", null,
    ).use { c -> buildList { while (c.moveToNext()) add(Tag(c.getLong(0), c.getString(1), c.getInt(2), c.getInt(3))) } }.sortedWith(ArabicText.comparatorBy { it.name })

    fun createTag(name: String, color: Int): Long {
        val n = name.trim().take(40); if (n.isEmpty()) return -1
        db.insertWithOnConflict("tags", null, ContentValues().apply { put("name", n); put("color", color) }, SQLiteDatabase.CONFLICT_IGNORE)
        repo.touch()
        return db.rawQuery("SELECT id FROM tags WHERE name=?", arrayOf(n)).use { if (it.moveToFirst()) it.getLong(0) else -1 }
    }
    fun updateTag(id: Long, name: String, color: Int) { db.update("tags", ContentValues().apply { put("name", name.trim().take(40)); put("color", color) }, "id=?", arrayOf(id.toString())); repo.touch() }
    fun deleteTag(id: Long) { db.delete("tags", "id=?", arrayOf("$id")); db.delete("book_tags", "tag_id=?", arrayOf("$id")); db.delete("ann_tags", "tag_id=?", arrayOf("$id")); repo.touch() }
    fun bookTags(): Map<Long, Set<Long>> = pairs("SELECT book_id, tag_id FROM book_tags")
    fun annTags(): Map<Long, Set<Long>> = pairs("SELECT ann_id, tag_id FROM ann_tags")
    fun setBookTag(bookId: Long, tagId: Long, on: Boolean) = setPair("book_tags", "book_id", bookId, tagId, on)
    fun setAnnTag(annId: Long, tagId: Long, on: Boolean) = setPair("ann_tags", "ann_id", annId, tagId, on)
    fun setBookColor(bookId: Long, color: Int) { db.execSQL("UPDATE books SET color=? WHERE id=?", arrayOf<Any>(color, bookId)); repo.touch() }
    fun bookColors(): Map<Long, Int> = db.rawQuery("SELECT id, color FROM books WHERE color>0", null).use { c -> buildMap { while (c.moveToNext()) put(c.getLong(0), c.getInt(1)) } }

    /** Tag names per book, for smart-collection rules. */
    fun tagNamesByBook(): Map<Long, Set<String>> {
        val names = tags().associate { it.id to it.name }
        return bookTags().mapValues { (_, ids) -> ids.mapNotNull { names[it] }.toSet() }
    }

    private fun pairs(sql: String): Map<Long, Set<Long>> = db.rawQuery(sql, null).use { c ->
        val m = HashMap<Long, MutableSet<Long>>(); while (c.moveToNext()) m.getOrPut(c.getLong(0)) { HashSet() } += c.getLong(1); m
    }
    private fun setPair(table: String, col: String, a: Long, tag: Long, on: Boolean) {
        if (on) db.execSQL("INSERT OR IGNORE INTO $table($col, tag_id) VALUES(?,?)", arrayOf(a, tag))
        else db.delete(table, "$col=? AND tag_id=?", arrayOf("$a", "$tag"))
        repo.touch()
    }

    // -------------------------------------------------------------------------------------------- smart collections (#9)
    fun smartCollections(): List<SmartCollection> = db.rawQuery("SELECT id, name, rules FROM smart_collections ORDER BY created_at", null).use { c ->
        buildList { while (c.moveToNext()) SmartRules.decode(c.getString(2))?.let { add(SmartCollection(c.getLong(0), c.getString(1), it)) } }
    }
    fun saveSmart(id: Long?, name: String, rules: SmartRules): Long {
        val cv = ContentValues().apply { put("name", name.trim().take(60)); put("rules", rules.encode()) }
        val r = if (id == null) db.insert("smart_collections", null, cv.apply { put("created_at", System.currentTimeMillis()) })
        else { db.update("smart_collections", cv, "id=?", arrayOf("$id")); id }
        repo.touch(); return r
    }
    fun deleteSmart(id: Long) { db.delete("smart_collections", "id=?", arrayOf("$id")); repo.touch() }
    fun booksIn(sc: SmartCollection, books: List<Book> = repo.books.value): List<Book> {
        val tags = tagNamesByBook(); val now = System.currentTimeMillis()
        return books.filter { sc.rules.matches(it, tags[it.id].orEmpty(), now) && PrivacyGate.visible(it) }
    }

    // -------------------------------------------------------------------------------------------- duplicates (#8)
    fun sha1Map(): Map<Long, String?> = db.rawQuery("SELECT id, sha1 FROM books", null).use { c -> buildMap { while (c.moveToNext()) put(c.getLong(0), c.getString(1)) } }

    /** Computes the full-file SHA-1 for candidates (same size as another card). Returns how many were hashed. */
    fun hashCandidates(progress: (Int, Int) -> Unit = { _, _ -> }): Int {
        val books = repo.books.value.filter { !it.inTrash && !it.missing }
        val known = sha1Map()
        val todo = books.groupBy { it.size }.values.filter { it.size > 1 }.flatten().filter { known[it.id].isNullOrBlank() }
        var n = 0
        todo.forEachIndexed { i, b ->
            progress(i, todo.size)
            fullSha1(b)?.let { db.execSQL("UPDATE books SET sha1=? WHERE id=?", arrayOf<Any>(it, b.id)); n++ }
        }
        return n
    }

    private fun fullSha1(b: Book): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-1")
        open(b)?.use { s -> val buf = ByteArray(64 * 1024); while (true) { val r = s.read(buf); if (r < 0) break; md.update(buf, 0, r) } } ?: return null
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun open(b: Book): InputStream? {
        if (b.uri.startsWith("sutoor-")) return BookSource.read(context, b.uri)?.inputStream()
        val u = Uri.parse(b.uri)
        return if (u.scheme == "file") FileInputStream(u.path!!) else context.contentResolver.openInputStream(u)
    }

    fun duplicates(): List<List<Book>> = Duplicates.groups(repo.books.value, sha1Map())

    /** Merges a duplicate group into its best card: progress, flags, quotes, bookmarks, collections and tags move over. */
    fun merge(group: List<Book>) {
        val m = Duplicates.plan(group)
        db.beginTransaction()
        try {
            db.update("books", ContentValues().apply {
                put("progression", m.progression); put("locator", m.locator); put("last_read_at", m.lastReadAt)
                put("favorite", if (m.favorite) 1 else 0); put("to_read", if (m.toRead) 1 else 0); put("have_read", if (m.haveRead) 1 else 0); put("rating", m.rating)
            }, "id=?", arrayOf("${m.keep.id}"))
            for (d in m.drop) {
                val a = arrayOf<Any>(m.keep.id, d.id)
                db.execSQL("UPDATE annotations SET book_id=? WHERE book_id=?", a)
                db.execSQL("INSERT OR IGNORE INTO book_collections(book_id, collection_id) SELECT ?, collection_id FROM book_collections WHERE book_id=?", a)
                db.execSQL("INSERT OR IGNORE INTO book_tags(book_id, tag_id) SELECT ?, tag_id FROM book_tags WHERE book_id=?", a)
                db.execSQL("UPDATE profile_state SET book_id=? WHERE book_id=? AND profile_id NOT IN (SELECT profile_id FROM profile_state WHERE book_id=?)", arrayOf<Any>(m.keep.id, d.id, m.keep.id))
                listOf("book_collections", "book_tags", "profile_state").forEach { t -> db.delete(t, "book_id=?", arrayOf("${d.id}")) }
                // the duplicate card goes to Trash (its file is untouched; Empty Trash can delete it)
                db.execSQL("UPDATE books SET deleted_at=? WHERE id=?", arrayOf<Any>(System.currentTimeMillis(), d.id))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        repo.refresh()
    }

    // -------------------------------------------------------------------------------------------- private & kids shelves (#128, #130)
    fun flagged(column: String): Set<Long> {
        require(column in setOf("hidden", "kids"))
        return db.rawQuery("SELECT id FROM books WHERE $column=1", null).use { c -> buildSet { while (c.moveToNext()) add(c.getLong(0)) } }
    }
    fun setFlag(column: String, ids: Iterable<Long>, on: Boolean) {
        require(column in setOf("hidden", "kids"))
        ids.forEach { db.execSQL("UPDATE books SET $column=? WHERE id=?", arrayOf<Any>(if (on) 1 else 0, it)) }
        PrivacyGate.reload(this); repo.refresh()
    }

    // -------------------------------------------------------------------------------------------- profiles (#15)
    fun profiles(): List<Profile> = db.rawQuery("SELECT id, name, emoji, color, kids FROM profiles ORDER BY created_at", null).use { c ->
        buildList { while (c.moveToNext()) add(Profile(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3), c.getInt(4) == 1)) }
    }
    fun addProfile(name: String, emoji: String, color: Int, kids: Boolean): Long =
        db.insert("profiles", null, ContentValues().apply { put("name", name.trim().take(30)); put("emoji", emoji); put("color", color); put("kids", if (kids) 1 else 0); put("created_at", System.currentTimeMillis()) })
    fun updateProfile(p: Profile) { db.update("profiles", ContentValues().apply { put("name", p.name.trim().take(30)); put("emoji", p.emoji); put("color", p.color); put("kids", if (p.kids) 1 else 0) }, "id=?", arrayOf("${p.id}")) }
    fun deleteProfile(id: Long) {
        db.delete("profiles", "id=?", arrayOf("$id")); db.delete("profile_state", "profile_id=?", arrayOf("$id"))
        db.delete("annotations", "profile_id=?", arrayOf("$id"))
    }

    /** Reading state of a non-owner profile: book id → (locator, progression, lastRead, fav, toRead, haveRead). */
    fun profileState(profileId: Long): Map<Long, ProfileBookState> = db.rawQuery(
        "SELECT book_id, locator, progression, last_read_at, favorite, to_read, have_read FROM profile_state WHERE profile_id=?", arrayOf("$profileId"),
    ).use { c -> buildMap { while (c.moveToNext()) put(c.getLong(0), ProfileBookState(c.getString(1), c.getDouble(2), c.getLong(3), c.getInt(4) == 1, c.getInt(5) == 1, c.getInt(6) == 1)) } }

    fun saveProfileProgress(profileId: Long, bookId: Long, locator: String, progression: Double) {
        db.execSQL("INSERT OR IGNORE INTO profile_state(profile_id, book_id) VALUES(?,?)", arrayOf(profileId, bookId))
        db.execSQL("UPDATE profile_state SET locator=?, progression=?, last_read_at=? WHERE profile_id=? AND book_id=?", arrayOf<Any>(locator, progression, System.currentTimeMillis(), profileId, bookId))
    }
    fun setProfileFlag(profileId: Long, bookId: Long, column: String, value: Boolean) {
        require(column in setOf("favorite", "to_read", "have_read"))
        db.execSQL("INSERT OR IGNORE INTO profile_state(profile_id, book_id) VALUES(?,?)", arrayOf(profileId, bookId))
        db.execSQL("UPDATE profile_state SET $column=? WHERE profile_id=? AND book_id=?", arrayOf<Any>(if (value) 1 else 0, profileId, bookId))
    }

    // -------------------------------------------------------------------------------------------- global search (#16)
    /** Rebuilds the FTS index from books, quotes/notes/bookmark names and dictionary words (normalised Arabic). */
    fun reindex() {
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM search_fts")
            val ins = db.compileStatement("INSERT INTO search_fts(kind, ref_id, book_id, body) VALUES(?,?,?,?)")
            fun add(kind: String, ref: Long, book: Long, vararg parts: String?) {
                val body = parts.filterNotNull().filter { it.isNotBlank() }.joinToString(" ") { SearchText.indexForm(it) }
                if (body.isBlank()) return
                ins.clearBindings(); ins.bindString(1, kind); ins.bindLong(2, ref); ins.bindLong(3, book); ins.bindString(4, body); ins.executeInsert()
            }
            repo.books.value.filter { !it.inTrash }.forEach { b -> add("book", b.id, b.id, b.title, b.author, b.series, b.annotation, b.fileName.substringBeforeLast('.'), b.genre, b.review) }
            repo.allAnnotations().forEach { a -> add(a.kind.name.lowercase(), a.id, a.bookId, a.text, a.note, a.chapter) }
            repo.words().forEach { w -> add("word", w.id, w.bookId, w.word, w.context) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun search(query: String, limit: Int = 200): List<SearchHit> {
        val match = SearchText.matchQuery(query) ?: return emptyList()
        return runCatching {
            db.rawQuery("SELECT kind, ref_id, book_id, snippet(search_fts, '[', ']', '…', 3, 12) FROM search_fts WHERE body MATCH ? LIMIT $limit", arrayOf(match)).use { c ->
                buildList { while (c.moveToNext()) add(SearchHit(c.getString(0), c.getLong(1), c.getLong(2), c.getString(3))) }
            }
        }.getOrDefault(emptyList())
    }

    // -------------------------------------------------------------------------------------------- network log (#131)
    fun logNet(host: String, purpose: String, bytes: Long) {
        db.insert("net_log", null, ContentValues().apply { put("at", System.currentTimeMillis()); put("host", host); put("purpose", purpose); put("bytes", bytes) })
        db.execSQL("DELETE FROM net_log WHERE id NOT IN (SELECT id FROM net_log ORDER BY id DESC LIMIT 500)")
    }
    fun netLog(): List<NetEvent> = db.rawQuery("SELECT at, host, purpose, bytes FROM net_log ORDER BY id DESC", null).use { c ->
        buildList { while (c.moveToNext()) add(NetEvent(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3))) }
    }
    fun clearNetLog() { db.delete("net_log", null, null) }

    /** Counts for the "My data" screen. */
    fun counts(): Map<String, Int> = listOf("books", "annotations", "collections", "tags", "smart_collections", "profiles", "dict_words").associateWith { t ->
        runCatching { db.rawQuery("SELECT COUNT(*) FROM $t", null).use { if (it.moveToFirst()) it.getInt(0) else 0 } }.getOrDefault(0)
    }
}

data class ProfileBookState(val locator: String?, val progression: Double, val lastReadAt: Long, val favorite: Boolean, val toRead: Boolean, val haveRead: Boolean)

/** [track-a] FTS text forms: the index and the query are normalised the same way (#16, with #12 rules). */
object SearchText {
    fun indexForm(s: String): String = ArabicText.words(s).joinToString(" ") { w -> val b = ArabicText.stripArticle(w); if (b != w) "$w $b" else w }

    /** FTS MATCH expression: every word as a prefix query; null when nothing searchable is left. */
    fun matchQuery(q: String): String? {
        val words = ArabicText.words(q).map { ArabicText.stripArticle(it) }.map { it.filter { c -> c.isLetterOrDigit() } }.filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        return words.joinToString(" ") { "$it*" }
    }
}
