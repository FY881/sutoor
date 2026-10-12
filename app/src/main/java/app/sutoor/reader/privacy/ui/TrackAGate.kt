package app.sutoor.reader.privacy.ui

import app.sutoor.reader.library.ReadingList
import app.sutoor.reader.library.ui.TrackAActivity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import app.sutoor.reader.R
import app.sutoor.reader.app
import app.sutoor.reader.data.Book
import app.sutoor.reader.data.BookFormat
import app.sutoor.reader.library.TrackA
import app.sutoor.reader.privacy.AppLock
import app.sutoor.reader.privacy.NetGuard
import app.sutoor.reader.privacy.Vault
import app.sutoor.reader.reader.ReaderActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * [track-a] Small hooks MainActivity calls (all no-ops unless the user turned the feature on):
 *  - [onResume]: app lock (#128) — content is hidden until the biometric / screen-lock prompt succeeds;
 *  - [handleIntent]: kids mode blocks files from other apps (#130); "Share to Sutoor" for several files and for
 *    links (#122); reading-list files (#13);
 *  - [openSpecial]: DjVu through the optional separate plug-in app (#55), vault books need an unlock (#129).
 */
object TrackAGate {
    const val DJVU_PLUGIN = "app.sutoor.djvu"
    private var prompting = false

    fun onCreate(a: AppCompatActivity) { if (TrackA.ready) Vault.purgeWorkingCopies(a) }

    fun onResume(a: AppCompatActivity) {
        if (!TrackA.ready || prompting) return
        val s = TrackA.prefs.s.value
        if (!AppLock.needsUnlock(s)) { a.window.decorView.alpha = 1f; return }
        a.window.decorView.alpha = 0f
        prompting = true
        AppLock.prompt(a, a.getString(R.string.a_unlock_title), a.getString(R.string.a_unlock_sub)) { ok ->
            prompting = false
            if (ok) a.window.decorView.alpha = 1f else a.finish()
        }
    }

    fun onStop() { if (TrackA.ready && TrackA.prefs.s.value.lockAfterSec == 0) AppLock.unlockedAt = 0 }

    /** Returns true when the intent was fully handled here. */
    fun handleIntent(a: AppCompatActivity, i: Intent?): Boolean {
        if (i == null || !TrackA.ready) return false
        val external = i.action == Intent.ACTION_VIEW || i.action == Intent.ACTION_SEND || i.action == Intent.ACTION_SEND_MULTIPLE
        if (external && TrackA.prefs.s.value.kidsMode) {
            Toast.makeText(a, R.string.a_kids_blocked, Toast.LENGTH_LONG).show(); i.action = null; return true
        }
        when (i.action) {
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris: List<Uri> = (if (Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) else @Suppress("DEPRECATION") i.getParcelableArrayListExtra(Intent.EXTRA_STREAM)).orEmpty()
                i.action = null
                a.lifecycleScope.launch {
                    val n = uris.count { a.app.library.import(it) != null }
                    Toast.makeText(a, a.getString(R.string.a_shared_added, n), Toast.LENGTH_LONG).show()
                }
                return true
            }
            Intent.ACTION_SEND -> {
                if (i.hasExtra(Intent.EXTRA_STREAM)) return false
                val text = i.getStringExtra(Intent.EXTRA_TEXT)?.trim() ?: return false
                i.action = null
                val link = Regex("https?://\\S+").find(text)?.value
                when {
                    text.startsWith(ReadingList.QR_PREFIX) -> {
                        val f = File(a.cacheDir, "share/incoming.${ReadingList.EXT}").apply { parentFile?.mkdirs(); writeText(text) }
                        pendingList = f.readText()
                        a.startActivity(TrackAActivity.intent(a, "readinglist"))
                    }
                    link != null -> downloadAndOpen(a, link)
                    else -> Toast.makeText(a, R.string.unsupported_file, Toast.LENGTH_LONG).show()
                }
                return true
            }
        }
        return false
    }

    /** Reading-list text shared into the app, picked up by the reading-list screen. */
    @Volatile var pendingList: String? = null

    private fun downloadAndOpen(a: AppCompatActivity, url: String) {
        Toast.makeText(a, R.string.a_downloading, Toast.LENGTH_SHORT).show()
        a.lifecycleScope.launch {
            val id = withContext(Dispatchers.IO) {
                runCatching {
                    val c = NetGuard.open(url, "share:link")
                    try {
                        if (c.responseCode !in 200..299) return@runCatching null
                        val cd = c.getHeaderField("Content-Disposition")
                        var name = Regex("filename\\*?=(?:UTF-8'')?\"?([^\";]+)").find(cd ?: "")?.groupValues?.get(1)?.let { Uri.decode(it) }
                            ?: Uri.parse(c.url.toString()).lastPathSegment ?: "book"
                        if (BookFormat.of(name) == null) name += "." + when { c.contentType?.contains("pdf") == true -> "pdf"; c.contentType?.contains("epub") == true -> "epub"; else -> "html" }
                        name = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(150)
                        val dir = File(a.getExternalFilesDir(null) ?: a.filesDir, "Downloads").apply { mkdirs() }
                        val f = File(dir, name)
                        val n = c.inputStream.use { s -> f.outputStream().use { o -> s.copyTo(o) } }
                        NetGuard.log(c.url.host, "share:link", n)
                        a.app.library.import(Uri.fromFile(f))
                    } finally { c.disconnect() }
                }.getOrNull()
            }
            val b = id?.let { a.app.repo.book(it) }
            if (b == null) Toast.makeText(a, if (NetGuard.offline) R.string.a_offline_blocked else R.string.a_download_failed, Toast.LENGTH_LONG).show()
            else a.startActivity(ReaderActivity.intent(a, b.id))
        }
    }

    /** Returns true when the book was handled here (DjVu plug-in). */
    fun openSpecial(a: AppCompatActivity, b: Book): Boolean {
        if (b.format != BookFormat.DJVU) return false
        val uri = runCatching { a.app.library.shareUri(b) }.getOrNull() ?: return false
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/vnd.djvu").setPackage(DJVU_PLUGIN).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { a.startActivity(i) } catch (e: ActivityNotFoundException) { Toast.makeText(a, R.string.a_djvu_plugin, Toast.LENGTH_LONG).show() }
        return true
    }
}
