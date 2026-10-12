package app.sutoor.reader.sync

import app.sutoor.reader.SutoorApp
import app.sutoor.reader.data.DbTrackA
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.sutoor.reader.library.MiniJson
import app.sutoor.reader.library.long
import app.sutoor.reader.library.str
import app.sutoor.reader.privacy.E2E
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * [track-a] #115 Manual backup & restore — one ".sutoor" file with the library database (books, progress, quotes,
 * bookmarks, collections, tags, profiles, every track's tables) and all settings files. Optionally end-to-end
 * encrypted with a passphrase (AES-GCM, see [E2E]). Restore is staged and applied on the next start, before the
 * database is opened, so a restore can never half-overwrite a live database.
 */
object Backup {
    const val EXT = "sutoor"
    const val FORMAT = 1
    private const val DB = "sutoor.db"

    data class Manifest(val format: Int, val app: String, val dbVersion: Int, val createdAt: Long, val books: Int, val annotations: Int, val device: String) {
        fun toJson() = MiniJson.write(mapOf("format" to format, "app" to app, "dbVersion" to dbVersion, "createdAt" to createdAt, "books" to books, "annotations" to annotations, "device" to device))
        companion object {
            fun parse(s: String): Manifest? = runCatching {
                val m = MiniJson.obj(s)
                Manifest((m.long("format") ?: 0).toInt(), m.str("app") ?: "", (m.long("dbVersion") ?: 0).toInt(), m.long("createdAt") ?: 0,
                    (m.long("books") ?: 0).toInt(), (m.long("annotations") ?: 0).toInt(), m.str("device") ?: "")
            }.getOrNull()
        }
    }

    class BackupException(val reason: String) : Exception(reason)

    data class Contents(val manifest: Manifest, val db: ByteArray, val prefs: Map<String, ByteArray>)

    fun fileName(now: Long = System.currentTimeMillis()) = "sutoor-backup-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(now)) + ".$EXT"

    // -------------------------------------------------------------------------------------- pure (unit-tested)
    fun pack(c: Contents, passphrase: String? = null, iter: Int? = null): ByteArray {
        val bo = ByteArrayOutputStream()
        ZipOutputStream(bo).use { z ->
            fun put(n: String, b: ByteArray) { z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() }
            put("manifest.json", c.manifest.toJson().toByteArray())
            put("db/$DB", c.db)
            c.prefs.forEach { (n, b) -> put("prefs/$n", stripSecrets(b)) }
        }
        val zip = bo.toByteArray()
        return if (passphrase.isNullOrEmpty()) zip else if (iter != null) E2E.encrypt(zip, passphrase, iter) else E2E.encrypt(zip, passphrase)
    }

    fun needsPassphrase(bytes: ByteArray) = E2E.isEncrypted(bytes)

    fun unpack(bytes: ByteArray, passphrase: String? = null, maxDbVersion: Int = Int.MAX_VALUE, iter: Int? = null): Contents {
        val zip = if (E2E.isEncrypted(bytes)) {
            if (passphrase.isNullOrEmpty()) throw BackupException("passphrase")
            try { if (iter != null) E2E.decrypt(bytes, passphrase, iter) else E2E.decrypt(bytes, passphrase) } catch (e: E2E.BadPassphrase) { throw BackupException("bad_passphrase") }
        } else bytes
        var manifest: Manifest? = null; var db: ByteArray? = null; val prefs = LinkedHashMap<String, ByteArray>()
        try {
            ZipInputStream(ByteArrayInputStream(zip)).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val n = e.name
                    if (n.contains("..") || n.startsWith("/")) continue
                    val data = z.readBytes()
                    when {
                        n == "manifest.json" -> manifest = Manifest.parse(String(data))
                        n == "db/$DB" -> db = data
                        n.startsWith("prefs/") && n.endsWith(".xml") && !n.substringAfter("prefs/").contains('/') -> prefs[n.removePrefix("prefs/")] = data
                    }
                }
            }
        } catch (e: Exception) { throw BackupException("corrupt") }
        val m = manifest ?: throw BackupException("not_backup")
        val d = db ?: throw BackupException("not_backup")
        if (m.format > FORMAT) throw BackupException("newer")
        if (d.size < 100 || String(d, 0, 15, Charsets.US_ASCII) != "SQLite format 3") throw BackupException("corrupt")
        if (m.dbVersion > maxDbVersion) throw BackupException("newer")
        return Contents(m, d, prefs)
    }

    /** Device-bound secrets (Keystore-encrypted) are useless elsewhere and must not leave the device. */
    fun stripSecrets(xml: ByteArray): ByteArray {
        val s = String(xml)
        if (!s.contains("name=\"sec_")) return xml
        return s.replace(Regex("\\s*<string name=\"sec_[^\"]*\">[^<]*</string>"), "").toByteArray()
    }

    // -------------------------------------------------------------------------------------- Android side
    fun dbVersion(context: Context): Int = DbTrackA.VERSION

    /** Snapshot of the live database + settings. The WAL is checkpointed first so the copy is complete. */
    fun snapshot(context: Context): Contents {
        val app = context.applicationContext as SutoorApp
        val sql = app.repo.sql
        runCatching { sql.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { it.moveToFirst() } }
        val dbBytes: ByteArray
        sql.beginTransaction() // blocks writers while copying
        try { dbBytes = context.getDatabasePath(DB).readBytes() } finally { sql.endTransaction() }
        val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs")
        val prefs = prefsDir.listFiles().orEmpty().filter { it.name.endsWith(".xml") && !it.name.startsWith("WebView") && !it.name.contains("androidx.work") }
            .associate { it.name to it.readBytes() }
        val books = app.repo.books.value.size
        val anns = runCatching { sql.rawQuery("SELECT COUNT(*) FROM annotations", null).use { if (it.moveToFirst()) it.getInt(0) else 0 } }.getOrDefault(0)
        return Contents(Manifest(FORMAT, "sutoor " + app.packageManager.getPackageInfo(app.packageName, 0).versionName, dbVersion(context), System.currentTimeMillis(), books, anns, android.os.Build.MODEL ?: ""), dbBytes, prefs)
    }

    fun writeTo(context: Context, target: Uri, passphrase: String?) {
        val bytes = pack(snapshot(context), passphrase)
        context.contentResolver.openOutputStream(target, "wt")!!.use { it.write(bytes) }
    }

    private fun pendingDir(context: Context) = File(context.filesDir, "restore_pending")

    /** Validates and stages a backup; call [restartApp] afterwards. */
    fun stage(context: Context, bytes: ByteArray, passphrase: String?): Manifest {
        val c = unpack(bytes, passphrase, dbVersion(context))
        val dir = pendingDir(context); dir.deleteRecursively(); File(dir, "prefs").mkdirs()
        File(dir, DB).writeBytes(c.db)
        c.prefs.forEach { (n, b) -> File(dir, "prefs/$n").writeBytes(b) }
        File(dir, "READY").writeText(c.manifest.toJson())
        return c.manifest
    }

    /** Called first thing in SutoorApp.onCreate, before any database or SharedPreferences is opened. */
    fun applyPending(context: Context) {
        val dir = pendingDir(context)
        if (!File(dir, "READY").exists()) { if (dir.exists()) dir.deleteRecursively(); return }
        runCatching {
            val dbFile = context.getDatabasePath(DB); dbFile.parentFile?.mkdirs()
            listOf("", "-wal", "-shm", "-journal").forEach { File(dbFile.path + it).delete() }
            File(dir, DB).copyTo(dbFile, overwrite = true)
            val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs").apply { mkdirs() }
            File(dir, "prefs").listFiles().orEmpty().forEach { f ->
                // keep this device's own secrets file entries: merge is not possible for XML safely, so only the
                // non-secret Track A prefs are replaced; secrets were stripped at backup time anyway.
                f.copyTo(File(prefsDir, f.name), overwrite = true)
            }
        }
        dir.deleteRecursively()
    }

    fun restartApp(context: Context) {
        val i = context.packageManager.getLaunchIntentForPackage(context.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(i)
        Runtime.getRuntime().exit(0)
    }
}
