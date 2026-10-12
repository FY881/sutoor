package app.sutoor.reader.reader.b

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Track B's own small database (file "sutoor_b.db", version 1) so the shared Db.kt schema is untouched:
 *  - ann_style: highlight style per annotation (#87)
 *  - page_text: PDF text layers per page, from the PDF itself or from OCR (#39 #40 #42 #43 #45)
 *  - ink: pen strokes on PDF pages before they are written into the file (#41)
 * Annotation rows themselves stay in the shared `annotations` table (PDF highlights carry their rectangles in the locator).
 */
class BDb private constructor(context: Context) : SQLiteOpenHelper(context.applicationContext, "sutoor_b.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE ann_style(ann_id INTEGER PRIMARY KEY, style TEXT NOT NULL)")
        db.execSQL("CREATE TABLE page_text(book_key TEXT NOT NULL, page INTEGER NOT NULL, source TEXT NOT NULL, text TEXT NOT NULL, boxes BLOB, PRIMARY KEY(book_key, page))")
        db.execSQL("CREATE TABLE ink(id INTEGER PRIMARY KEY AUTOINCREMENT, book_id INTEGER NOT NULL, page INTEGER NOT NULL, color INTEGER NOT NULL, width REAL NOT NULL, points TEXT NOT NULL, created_at INTEGER NOT NULL, saved INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE INDEX ink_book ON ink(book_id, page)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    // ---------------------------------------------------------------- highlight styles
    fun styleOf(annId: Long): String? = readableDatabase.rawQuery("SELECT style FROM ann_style WHERE ann_id=?", arrayOf(annId.toString())).use { if (it.moveToFirst()) it.getString(0) else null }
    fun styles(): Map<Long, String> = readableDatabase.rawQuery("SELECT ann_id, style FROM ann_style", null).use { c ->
        val m = HashMap<Long, String>(); while (c.moveToNext()) m[c.getLong(0)] = c.getString(1); m
    }
    fun setStyle(annId: Long, style: String) {
        writableDatabase.insertWithOnConflict("ann_style", null, ContentValues().apply { put("ann_id", annId); put("style", style) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ---------------------------------------------------------------- text layers
    fun pageText(bookKey: String, page: Int): PageText? = readableDatabase.rawQuery(
        "SELECT source, text, boxes FROM page_text WHERE book_key=? AND page=?", arrayOf(bookKey, page.toString()),
    ).use { c -> if (c.moveToFirst()) PageText(page, c.getString(1), c.getBlob(2)?.let(::unpack) ?: FloatArray(0), c.getString(0)) else null }

    fun hasText(bookKey: String): Set<Int> = readableDatabase.rawQuery("SELECT page FROM page_text WHERE book_key=?", arrayOf(bookKey)).use { c ->
        val s = HashSet<Int>(); while (c.moveToNext()) s += c.getInt(0); s
    }

    fun savePageText(bookKey: String, t: PageText) {
        writableDatabase.insertWithOnConflict("page_text", null, ContentValues().apply {
            put("book_key", bookKey); put("page", t.page); put("source", t.source); put("text", t.text); put("boxes", pack(t.boxes))
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ---------------------------------------------------------------- ink
    data class InkRow(val id: Long, val page: Int, val color: Int, val width: Float, val points: FloatArray, val saved: Boolean)

    fun ink(bookId: Long): List<InkRow> = readableDatabase.rawQuery("SELECT id, page, color, width, points, saved FROM ink WHERE book_id=? ORDER BY id", arrayOf(bookId.toString())).use { c ->
        val l = ArrayList<InkRow>()
        while (c.moveToNext()) l += InkRow(c.getLong(0), c.getInt(1), c.getInt(2), c.getFloat(3), decodePoints(c.getString(4)), c.getInt(5) == 1)
        l
    }
    fun addInk(bookId: Long, page: Int, color: Int, width: Float, points: FloatArray): Long = writableDatabase.insert("ink", null, ContentValues().apply {
        put("book_id", bookId); put("page", page); put("color", color); put("width", width); put("points", encodePoints(points)); put("created_at", System.currentTimeMillis())
    })
    fun deleteInk(id: Long) { writableDatabase.delete("ink", "id=?", arrayOf(id.toString())) }
    fun markInkSaved(bookId: Long) { writableDatabase.execSQL("UPDATE ink SET saved=1 WHERE book_id=?", arrayOf<Any>(bookId)) }

    companion object {
        @Volatile private var inst: BDb? = null
        fun get(c: Context): BDb = inst ?: synchronized(this) { inst ?: BDb(c).also { inst = it } }

        fun pack(f: FloatArray): ByteArray { val b = ByteBuffer.allocate(f.size * 4).order(ByteOrder.LITTLE_ENDIAN); f.forEach { b.putFloat(it) }; return b.array() }
        fun unpack(b: ByteArray): FloatArray { val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN); return FloatArray(b.size / 4) { bb.float } }
        fun encodePoints(p: FloatArray): String = p.joinToString(",") { "%.5f".format(java.util.Locale.ROOT, it) }
        fun decodePoints(s: String): FloatArray = if (s.isBlank()) FloatArray(0) else s.split(',').map { it.toFloat() }.toFloatArray()
    }
}

/**
 * Text of one PDF page with a box per character (4 floats: left, top, right, bottom in page fractions, origin top-left).
 * [source] = "pdf" (embedded text layer) or "ocr".
 */
class PageText(val page: Int, val text: String, val boxes: FloatArray, val source: String = "pdf") {
    fun box(i: Int): app.sutoor.reader.reader.pdf.FRect? =
        if (i < 0 || i * 4 + 3 >= boxes.size) null else app.sutoor.reader.reader.pdf.FRect(boxes[i * 4], boxes[i * 4 + 1], boxes[i * 4 + 2], boxes[i * 4 + 3])
}
