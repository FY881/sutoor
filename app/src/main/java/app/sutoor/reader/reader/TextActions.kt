package app.sutoor.reader.reader

import app.sutoor.reader.modes.ModeController

import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import app.sutoor.reader.R
import app.sutoor.reader.app

/**
 * Selection / quote actions shared by the reader and the library (ReadEra: Copy · Quote · Translate · Dictionary ·
 * More → Note · Web Search · Share · Read aloud). Translator / dictionary / web search go to apps the user already
 * has (ACTION_PROCESS_TEXT, ColorDict protocol, ACTION_WEB_SEARCH) with web fallbacks — nothing is sent anywhere by us.
 */
object TextActions {

    fun copy(c: Context, text: String) {
        val cm = c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Sutoor", text))
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(c, R.string.copied, Toast.LENGTH_SHORT).show()
    }

    fun share(c: Context, text: String, subject: String? = null) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        subject?.let { i.putExtra(Intent.EXTRA_SUBJECT, it) }
        start(c, Intent.createChooser(i, c.getString(R.string.share)))
    }

    /** Quote text formatted for sharing: «text» — Title, Author. */
    fun quoteText(text: String, title: String, author: String?, note: String?): String = buildString {
        append('«').append(text.trim()).append('»')
        append("\n— ").append(title); author?.takeIf { it.isNotBlank() }?.let { append("، ").append(it) }
        note?.takeIf { it.isNotBlank() }?.let { append("\n\n").append(it.trim()) }
    }

    fun translate(c: Context, text: String) {
        val pkg = c.app.prefs.app.value.translatorPkg
        val pt = processText(text, pkg.ifBlank { null })
        if (pkg.isNotBlank() && start(c, pt)) return
        // Google Translate app understands ACTION_PROCESS_TEXT; otherwise let the user choose a translator
        val translateApp = processText(text, "com.google.android.apps.translate")
        if (start(c, translateApp)) return
        if (hasHandler(c, processText(text, null)) && start(c, Intent.createChooser(processText(text, null), c.getString(R.string.translate)))) return
        start(c, Intent(Intent.ACTION_VIEW, Uri.parse("https://translate.google.com/?sl=auto&op=translate&text=" + Uri.encode(text))))
    }

    fun dictionary(c: Context, text: String, bookId: Long = 0, context: String? = null) {
        val word = text.trim()
        c.app.repo.addWord(word, context, bookId)
        val pkg = c.app.prefs.app.value.dictionaryPkg
        if (pkg.isNotBlank() && start(c, processText(word, pkg))) return
        // ColorDict / GoldenDict / many offline dictionaries
        val colorDict = Intent("colordict.intent.action.SEARCH").putExtra("EXTRA_QUERY", word).putExtra("EXTRA_FULLSCREEN", false)
        if (start(c, colorDict)) return
        if (hasHandler(c, processText(word, null)) && start(c, Intent.createChooser(processText(word, null), c.getString(R.string.dictionary)))) return
        webSearch(c, "define $word")
    }

    fun webSearch(c: Context, text: String) {
        if (!ModeController.flags.value.externalLinksAllowed) { android.widget.Toast.makeText(c, app.sutoor.reader.R.string.g_not_in_kids, android.widget.Toast.LENGTH_SHORT).show(); return } // [integrator] Track E kids flags
        val engine = c.app.prefs.app.value.webEngine
        if (engine == "google" && start(c, Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, text))) return
        val url = when (engine) {
            "duckduckgo" -> "https://duckduckgo.com/?q="
            "wikipedia" -> "https://ar.wikipedia.org/w/index.php?search="
            "bing" -> "https://www.bing.com/search?q="
            else -> "https://www.google.com/search?q="
        } + Uri.encode(text)
        start(c, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun processText(text: String, pkg: String?): Intent =
        Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain").putExtra(Intent.EXTRA_PROCESS_TEXT, text).putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
            .also { if (pkg != null) it.setPackage(pkg) }

    /** Process-text apps installed (for Settings ▸ Translator, Dictionary, Web search). */
    fun processTextApps(c: Context): List<Pair<String, String>> {
        val pm = c.packageManager
        val list = runCatching { pm.queryIntentActivities(processText("x", null), 0) }.getOrDefault(emptyList())
        return list.map { it.activityInfo.packageName to it.loadLabel(pm).toString() }.distinctBy { it.first }.sortedBy { it.second }
    }

    private fun hasHandler(c: Context, i: Intent) = runCatching { c.packageManager.queryIntentActivities(i, 0).isNotEmpty() }.getOrDefault(false)

    fun start(c: Context, i: Intent): Boolean = runCatching {
        if (c !is android.app.Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i); true
    }.getOrDefault(false)
}
