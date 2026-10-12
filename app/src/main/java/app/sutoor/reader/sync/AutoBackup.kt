package app.sutoor.reader.sync

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.sutoor.reader.library.TrackA
import app.sutoor.reader.privacy.SettingsA
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * [track-a] #116 Scheduled automatic backup (daily / weekly) into a folder the user picked (SAF tree), keeping the
 * newest N files. Runs with WorkManager only when the battery is not low; no network involved.
 */
object AutoBackup {
    private const val WORK = "sutoor_auto_backup"

    fun schedule(context: Context, s: SettingsA) {
        val wm = WorkManager.getInstance(context)
        if (s.autoBackup == "off" || s.backupTree.isBlank()) { wm.cancelUniqueWork(WORK); return }
        val days = if (s.autoBackup == "weekly") 7L else 1L
        val req = PeriodicWorkRequestBuilder<Worker>(days, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    /** Files to delete so only the newest [keep] backups remain (names sort by their timestamp). */
    fun toPrune(names: List<String>, keep: Int): List<String> =
        names.filter { it.startsWith("sutoor-backup-") && it.endsWith("." + Backup.EXT) }.sortedDescending().drop(keep.coerceAtLeast(1))

    /** Runs one backup now into the chosen folder. Returns the file name, or throws. */
    suspend fun runOnce(context: Context): String = withContext(Dispatchers.IO) {
        val s = TrackA.prefs.s.value
        val dir = DocumentFile.fromTreeUri(context, Uri.parse(s.backupTree)) ?: throw Backup.BackupException("no_folder")
        val name = Backup.fileName()
        val f = dir.createFile("application/octet-stream", name) ?: throw Backup.BackupException("no_folder")
        Backup.writeTo(context, f.uri, TrackA.prefs.secret("backup_pass"))
        toPrune(dir.listFiles().mapNotNull { it.name }, s.backupKeep).forEach { n -> dir.findFile(n)?.delete() }
        TrackA.prefs.set { it.copy(lastBackupAt = System.currentTimeMillis()) }
        f.name ?: name
    }

    class Worker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
        override suspend fun doWork(): Result = try { runOnce(applicationContext); Result.success() } catch (e: Exception) { Result.retry() }
    }
}
