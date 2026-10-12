package app.sutoor.reader.data

import android.database.sqlite.SQLiteDatabase

/**
 * [track-a] Database migration v3 — library, sync and privacy tables (#7-#16, #115-#122, #128-#133).
 * Integrator note: Track B uses v4 and Track D v5; this block only ADDs columns/tables and is idempotent
 * (IF NOT EXISTS / guarded ALTERs), so it can be renumbered freely.
 */
object DbTrackA {
    const val VERSION = 3

    fun migrate(db: SQLiteDatabase) {
        val cols = db.rawQuery("PRAGMA table_info(books)", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(1)) } }
        listOf(
            "sha1 TEXT",                                   // #8 duplicates (full-content SHA-1, computed lazily)
            "hidden INTEGER NOT NULL DEFAULT 0",           // #128 private shelf
            "kids INTEGER NOT NULL DEFAULT 0",             // #130 kids shelf
            "vault TEXT",                                  // #129 path of the encrypted copy inside the vault
            "color INTEGER NOT NULL DEFAULT 0",            // #10 book colour label (0 = none, 1..12)
            "profile_id INTEGER NOT NULL DEFAULT 0",       // #15 owner profile of an imported book (0 = shared)
        ).forEach { def -> if (def.substringBefore(' ') !in cols) db.execSQL("ALTER TABLE books ADD COLUMN $def") }
        val annCols = db.rawQuery("PRAGMA table_info(annotations)", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(1)) } }
        if ("profile_id" !in annCols) db.execSQL("ALTER TABLE annotations ADD COLUMN profile_id INTEGER NOT NULL DEFAULT 0")

        // #10 tags (books and quotes) with one of 12 colours
        db.execSQL("CREATE TABLE IF NOT EXISTS tags(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE, color INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE IF NOT EXISTS book_tags(book_id INTEGER NOT NULL, tag_id INTEGER NOT NULL, PRIMARY KEY(book_id, tag_id))")
        db.execSQL("CREATE TABLE IF NOT EXISTS ann_tags(ann_id INTEGER NOT NULL, tag_id INTEGER NOT NULL, PRIMARY KEY(ann_id, tag_id))")
        // #9 smart collections: rules serialised by library.SmartRules
        db.execSQL("CREATE TABLE IF NOT EXISTS smart_collections(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, rules TEXT NOT NULL, created_at INTEGER NOT NULL)")
        // #15 family profiles; per-profile reading state overlays the owner's columns in books
        db.execSQL("CREATE TABLE IF NOT EXISTS profiles(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, emoji TEXT NOT NULL DEFAULT '🙂', color INTEGER NOT NULL DEFAULT 0, kids INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL)")
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS profile_state(profile_id INTEGER NOT NULL, book_id INTEGER NOT NULL, locator TEXT,
            progression REAL NOT NULL DEFAULT 0, last_read_at INTEGER NOT NULL DEFAULT 0, favorite INTEGER NOT NULL DEFAULT 0,
            to_read INTEGER NOT NULL DEFAULT 0, have_read INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(profile_id, book_id))""",
        )
        // #16 global search: one FTS4 table, text already Arabic-normalised by library.ArabicText
        db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS search_fts USING fts4(kind, ref_id, book_id, body)")
        // #131 "My data": every network request the app makes is logged here (host, purpose, bytes) and nothing else
        db.execSQL("CREATE TABLE IF NOT EXISTS net_log(id INTEGER PRIMARY KEY AUTOINCREMENT, at INTEGER NOT NULL, host TEXT NOT NULL, purpose TEXT NOT NULL, bytes INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE INDEX IF NOT EXISTS books_sha1 ON books(sha1)")
    }
}

/**
 * [track-a] Hooks Track A installs into the shared Repo/LibraryModel (all default to "do nothing"):
 *  - [overlay]: per-profile reading state on top of the owner's columns (#15);
 *  - [saveProgress]/[setFlag]: route writes to the active profile; return true when handled;
 *  - [annotationProfile]: profile id stamped on new annotations, and the only one listed;
 *  - [visible]: private shelf / kids shelf gate (#128, #130).
 */
object RepoHooks {
    @Volatile var overlay: ((List<Book>) -> List<Book>)? = null
    @Volatile var saveProgress: ((Long, String, Double) -> Boolean)? = null
    @Volatile var setFlag: ((Long, String, Boolean) -> Boolean)? = null
    @Volatile var annotationProfile: () -> Long = { 0L }
    @Volatile var visible: (Book) -> Boolean = { true }
}
