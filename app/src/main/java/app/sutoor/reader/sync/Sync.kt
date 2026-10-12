package app.sutoor.reader.sync

import app.sutoor.reader.integration.Gates
import app.sutoor.reader.remote.Flags

import android.content.ContentValues
import app.sutoor.reader.data.AnnKind
import app.sutoor.reader.data.Repo
import app.sutoor.reader.library.MiniJson
import app.sutoor.reader.library.bool
import app.sutoor.reader.library.dbl
import app.sutoor.reader.library.list
import app.sutoor.reader.library.long
import app.sutoor.reader.library.maps
import app.sutoor.reader.library.str
import app.sutoor.reader.privacy.E2E
import app.sutoor.reader.privacy.NetGuard
import java.net.HttpURLConnection
import java.security.MessageDigest
import java.util.Base64

/**
 * [track-a] #117/#118 End-to-end encrypted sync of reading state (not accounts: the user brings their own storage).
 * The state is a small JSON document keyed by book content keys, merged on both sides and stored encrypted
 * ([E2E], passphrase never leaves the device). Backends only see one opaque file.
 */
data class SyncBook(val key: String, val progression: Double, val locator: String?, val lastReadAt: Long, val favorite: Boolean, val toRead: Boolean, val haveRead: Boolean, val updatedAt: Long)
data class SyncNote(val id: String, val bookKey: String, val kind: String, val locator: String, val text: String?, val note: String?, val color: Int, val createdAt: Long, val chapter: String?, val progression: Double, val deleted: Boolean = false)
data class SyncState(val books: Map<String, SyncBook>, val notes: Map<String, SyncNote>, val collections: Map<String, Set<String>>, val device: String = "", val at: Long = 0) {

    fun toJson(): String = MiniJson.write(mapOf(
        "v" to 1, "device" to device, "at" to at,
        "books" to books.values.map { mapOf("k" to it.key, "p" to it.progression, "l" to it.locator, "r" to it.lastReadAt, "f" to it.favorite, "t" to it.toRead, "h" to it.haveRead, "u" to it.updatedAt) },
        "notes" to notes.values.map { mapOf("id" to it.id, "b" to it.bookKey, "k" to it.kind, "l" to it.locator, "x" to it.text, "n" to it.note, "c" to it.color, "at" to it.createdAt, "ch" to it.chapter, "p" to it.progression, "d" to it.deleted) },
        "collections" to collections.map { (n, keys) -> mapOf("n" to n, "b" to keys.sorted()) },
    ))

    companion object {
        val EMPTY = SyncState(emptyMap(), emptyMap(), emptyMap())

        fun parse(s: String): SyncState {
            val m = MiniJson.obj(s)
            val books = m.maps("books").mapNotNull { b ->
                val k = b.str("k") ?: return@mapNotNull null
                SyncBook(k, b.dbl("p") ?: 0.0, b.str("l"), b.long("r") ?: 0, b.bool("f") ?: false, b.bool("t") ?: false, b.bool("h") ?: false, b.long("u") ?: 0)
            }.associateBy { it.key }
            val notes = m.maps("notes").mapNotNull { n ->
                val id = n.str("id") ?: return@mapNotNull null
                SyncNote(id, n.str("b") ?: return@mapNotNull null, n.str("k") ?: "HIGHLIGHT", n.str("l") ?: "", n.str("x"), n.str("n"), (n.long("c") ?: 0).toInt(),
                    n.long("at") ?: 0, n.str("ch"), n.dbl("p") ?: 0.0, n.bool("d") ?: false)
            }.associateBy { it.id }
            val cols = m.maps("collections").mapNotNull { c -> (c.str("n") ?: return@mapNotNull null) to c.list("b").filterIsInstance<String>().toSet() }.toMap()
            return SyncState(books, notes, cols, m.str("device") ?: "", m.long("at") ?: 0)
        }

        /** Stable id of an annotation across devices. */
        fun noteId(bookKey: String, kind: String, locator: String, createdAt: Long): String =
            MessageDigest.getInstance("SHA-1").digest("$bookKey|$kind|$locator|$createdAt".toByteArray()).joinToString("") { "%02x".format(it) }.take(20)

        /**
         * Merge: per book the most recently updated state wins (reading position never jumps back because a stale
         * device synced later); notes are a union, a deletion tombstone wins; collections are a union.
         */
        fun merge(a: SyncState, b: SyncState): SyncState {
            val books = (a.books.keys + b.books.keys).associateWith { k ->
                val x = a.books[k]; val y = b.books[k]
                when { x == null -> y!!; y == null -> x; y.updatedAt > x.updatedAt -> y; else -> x }
            }
            val notes = (a.notes.keys + b.notes.keys).associateWith { k ->
                val x = a.notes[k]; val y = b.notes[k]
                when { x == null -> y!!; y == null -> x; x.deleted || y.deleted -> x.copy(deleted = true); else -> if ((y.note?.length ?: 0) > (x.note?.length ?: 0)) y else x }
            }
            val cols = (a.collections.keys + b.collections.keys).associateWith { a.collections[it].orEmpty() + b.collections[it].orEmpty() }
            return SyncState(books, notes, cols, a.device, maxOf(a.at, b.at))
        }
    }
}

/** Where the encrypted sync file lives. */
interface SyncBackend {
    val id: String
    /** The current remote file, or null when there is none yet. */
    fun get(): ByteArray?
    fun put(data: ByteArray)
}

/** #118 WebDAV / Nextcloud on the user's own server (Basic auth over HTTPS). */
class WebDavBackend(private val baseUrl: String, private val user: String, private val password: String) : SyncBackend {
    override val id = "webdav"
    private val folder = baseUrl.trimEnd('/') + "/Sutoor"
    private val file = "$folder/sutoor-sync.bin"
    private fun auth(c: HttpURLConnection) { if (user.isNotEmpty()) c.setRequestProperty("Authorization", "Basic " + Base64.getEncoder().encodeToString("$user:$password".toByteArray())) }

    init { require(baseUrl.startsWith("https://") || baseUrl.startsWith("http://")) { "url" } }

    override fun get(): ByteArray? {
        val c = NetGuard.open(file, "sync:webdav"); auth(c)
        try {
            return when (val code = c.responseCode) {
                404 -> null
                in 200..299 -> c.inputStream.use { it.readBytes() }.also { NetGuard.log(c.url.host, "sync:webdav", it.size.toLong()) }
                401, 403 -> throw SyncException("auth")
                else -> throw SyncException("http_$code")
            }
        } finally { c.disconnect() }
    }

    override fun put(data: ByteArray) {
        runCatching { val m = NetGuard.open(folder, "sync:webdav", "MKCOL"); auth(m); m.responseCode; m.disconnect() }
        val c = NetGuard.open(file, "sync:webdav", "PUT"); auth(c)
        c.doOutput = true; c.setRequestProperty("Content-Type", "application/octet-stream"); c.setFixedLengthStreamingMode(data.size)
        try {
            c.outputStream.use { it.write(data) }
            val code = c.responseCode
            if (code == 401 || code == 403) throw SyncException("auth")
            if (code !in 200..299) throw SyncException("http_$code")
            NetGuard.log(c.url.host, "sync:webdav", data.size.toLong())
        } finally { c.disconnect() }
    }

    /** Checks the server answers and the credentials work (PROPFIND depth 0 on the base url). */
    fun test(): Boolean {
        val c = NetGuard.open(baseUrl, "sync:webdav", "PROPFIND"); auth(c); c.setRequestProperty("Depth", "0")
        return try { c.responseCode in 200..299 } finally { c.disconnect() }
    }
}

/**
 * #117 Google Drive appDataFolder backend (REST v3). It only needs an OAuth access token with the
 * `drive.appdata` scope; obtaining that token requires an OAuth client registered for the app, which is
 * outside this build (no accounts are created). [tokenProvider] is the integration point.
 */
class DriveBackend(private val tokenProvider: () -> String?) : SyncBackend {
    override val id = "drive"
    private fun token() = tokenProvider() ?: throw SyncException("drive_not_connected")
    private fun fileId(): String? {
        val q = java.net.URLEncoder.encode("name='sutoor-sync.bin'", "UTF-8")
        val body = String(NetGuard.fetch("https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q=$q&fields=files(id)", "sync:drive", headers = mapOf("Authorization" to "Bearer ${token()}")))
        return Regex("\"id\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)
    }
    override fun get(): ByteArray? {
        val id = fileId() ?: return null
        return NetGuard.fetch("https://www.googleapis.com/drive/v3/files/$id?alt=media", "sync:drive", headers = mapOf("Authorization" to "Bearer ${token()}"))
    }
    override fun put(data: ByteArray) {
        val id = fileId()
        val boundary = "sutoor" + System.nanoTime()
        val meta = if (id == null) "{\"name\":\"sutoor-sync.bin\",\"parents\":[\"appDataFolder\"]}" else "{}"
        val url = if (id == null) "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart" else "https://www.googleapis.com/upload/drive/v3/files/$id?uploadType=multipart"
        val c = NetGuard.open(url, "sync:drive", if (id == null) "POST" else "PATCH")
        c.setRequestProperty("Authorization", "Bearer ${token()}"); c.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary"); c.doOutput = true
        val head = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n--$boundary\r\nContent-Type: application/octet-stream\r\n\r\n"
        try {
            c.outputStream.use { o -> o.write(head.toByteArray()); o.write(data); o.write("\r\n--$boundary--\r\n".toByteArray()) }
            if (c.responseCode !in 200..299) throw SyncException("http_${c.responseCode}")
            NetGuard.log("www.googleapis.com", "sync:drive", data.size.toLong())
        } finally { c.disconnect() }
    }
}

class SyncException(val reason: String) : Exception(reason)

/** Reads/writes the local [SyncState] from the Repo and runs one sync round against a backend. */
class SyncEngine(private val repo: Repo, private val device: String) {

    fun local(): SyncState {
        val db = repo.sql
        val books = repo.books.value.filter { !it.inTrash }
        val byId = books.associateBy { it.id }
        val sb = books.filter { it.lastReadAt > 0 || it.favorite || it.toRead || it.haveRead || it.progression > 0 }
            .map { SyncBook(it.key, it.progression, it.locator, it.lastReadAt, it.favorite, it.toRead, it.haveRead, maxOf(it.lastReadAt, it.addedAt)) }.associateBy { it.key }
        val notes = repo.allAnnotations().mapNotNull { a ->
            val b = byId[a.bookId] ?: return@mapNotNull null
            val id = SyncState.noteId(b.key, a.kind.name, a.locator, a.createdAt)
            SyncNote(id, b.key, a.kind.name, a.locator, a.text, a.note, a.color, a.createdAt, a.chapter, a.progression)
        }.associateBy { it.id }
        val cols = repo.collections.value.associate { c -> c.name to repo.booksIn(c.id).mapNotNull { byId[it]?.key }.toSet() }
        val tomb = db.rawQuery("SELECT name FROM sqlite_master WHERE name='sync_tombstones'", null).use { it.count > 0 }
        val dead = if (tomb) db.rawQuery("SELECT id FROM sync_tombstones", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } } else emptySet()
        return SyncState(sb, notes + dead.associateWith { SyncNote(it, "", "HIGHLIGHT", "", null, null, 0, 0, null, 0.0, deleted = true) }, cols, device, System.currentTimeMillis())
    }

    /** Applies a merged state locally: newer positions/flags, missing notes added, deleted notes removed, collections filled. */
    fun apply(merged: SyncState) {
        val db = repo.sql
        val byKey = repo.books.value.associateBy { it.key }
        db.beginTransaction()
        try {
            merged.books.values.forEach { s ->
                val b = byKey[s.key] ?: return@forEach
                if (s.updatedAt > maxOf(b.lastReadAt, b.addedAt) || (s.progression > b.progression && s.lastReadAt >= b.lastReadAt)) {
                    db.update("books", ContentValues().apply {
                        put("progression", s.progression); put("locator", s.locator); put("last_read_at", s.lastReadAt)
                        put("favorite", if (s.favorite) 1 else 0); put("to_read", if (s.toRead) 1 else 0); put("have_read", if (s.haveRead) 1 else 0)
                    }, "id=?", arrayOf("${b.id}"))
                }
            }
            val existing = repo.allAnnotations().mapNotNull { a -> repo.book(a.bookId)?.let { b -> SyncState.noteId(b.key, a.kind.name, a.locator, a.createdAt) to a.id } }.toMap()
            merged.notes.values.forEach { n ->
                val localId = existing[n.id]
                if (n.deleted) { localId?.let { db.delete("annotations", "id=?", arrayOf("$it")) }; return@forEach }
                if (localId != null) return@forEach
                val b = byKey[n.bookKey] ?: return@forEach
                val kind = runCatching { AnnKind.valueOf(n.kind) }.getOrDefault(AnnKind.HIGHLIGHT)
                db.insert("annotations", null, ContentValues().apply {
                    put("book_id", b.id); put("kind", kind.name); put("locator", n.locator); put("text", n.text); put("note", n.note); put("color", n.color)
                    put("created_at", n.createdAt); put("chapter", n.chapter); put("progression", n.progression)
                })
            }
            merged.collections.forEach { (name, keys) ->
                db.execSQL("INSERT OR IGNORE INTO collections(name) VALUES(?)", arrayOf(name))
                val cid = db.rawQuery("SELECT id FROM collections WHERE name=?", arrayOf(name)).use { if (it.moveToFirst()) it.getLong(0) else return@forEach }
                keys.mapNotNull { byKey[it]?.id }.forEach { db.execSQL("INSERT OR IGNORE INTO book_collections(book_id, collection_id) VALUES(?,?)", arrayOf<Any>(it, cid)) }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        repo.refresh()
    }

    /** One round: download → decrypt → merge → apply locally → encrypt → upload. */
    fun sync(backend: SyncBackend, passphrase: String): SyncState {
        if (!Gates.on(Flags.SYNC)) throw SyncException("paused") // [integrator] Track F kill switch
        if (passphrase.length < 8) throw SyncException("weak_passphrase")
        val remote = backend.get()?.let { enc ->
            val plain = try { E2E.decrypt(enc, passphrase) } catch (e: E2E.BadPassphrase) { throw SyncException("bad_passphrase") }
            SyncState.parse(String(plain))
        } ?: SyncState.EMPTY
        val merged = SyncState.merge(local(), remote)
        apply(merged)
        backend.put(E2E.encrypt(merged.copy(device = device, at = System.currentTimeMillis()).toJson().toByteArray(), passphrase))
        return merged
    }
}
