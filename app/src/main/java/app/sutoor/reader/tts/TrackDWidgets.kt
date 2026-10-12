package app.sutoor.reader.tts

import app.sutoor.reader.stats.TrackD
import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import app.sutoor.reader.R
import app.sutoor.reader.SutoorApp
import app.sutoor.reader.data.AnnKind
import app.sutoor.reader.reader.ReaderActivity
import app.sutoor.reader.stats.TrackDStats

/**
 * #113 Home-screen widgets: continue reading, streak + today's goal, quote of the day.
 * Plain RemoteViews AppWidgetProviders (framework only) rather than Glance: no new dependency, works on every launcher,
 * refreshed after every reading session ([updateAll]) and every 3 h by the system.
 */
object TrackDWidgets {
    fun updateAll(c: Context) = runCatching {
        val m = AppWidgetManager.getInstance(c) ?: return@runCatching
        listOf(ContinueWidget::class.java, StreakWidget::class.java, QuoteWidget::class.java).forEach { cls ->
            val ids = m.getAppWidgetIds(ComponentName(c, cls))
            if (ids.isNotEmpty()) c.sendBroadcast(Intent(c, cls).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
        }
    }

    private fun openApp(c: Context, bookId: Long?): PendingIntent {
        val i = if (bookId != null && bookId > 0) ReaderActivity.intent(c, bookId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        else c.packageManager.getLaunchIntentForPackage(c.packageName) ?: Intent()
        return PendingIntent.getActivity(c, (bookId ?: 0L).toInt(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun continueViews(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.d_widget_continue)
        val app = c.applicationContext as? SutoorApp
        val book = runCatching { app?.let { a -> a.repo.book(a.prefs.lastBookId) } }.getOrNull()
        if (book == null || book.inTrash) {
            v.setTextViewText(R.id.d_w_title, c.getString(R.string.d_widget_no_book)); v.setViewVisibility(R.id.d_w_progress, View.GONE); v.setTextViewText(R.id.d_w_sub, "")
        } else {
            v.setTextViewText(R.id.d_w_title, book.title)
            v.setViewVisibility(R.id.d_w_progress, View.VISIBLE)
            v.setProgressBar(R.id.d_w_progress, 1000, (book.progression * 1000).toInt(), false)
            v.setTextViewText(R.id.d_w_sub, "${(book.progression * 100).toInt()}% · ${book.author.orEmpty()}")
        }
        v.setOnClickPendingIntent(R.id.d_w_root, openApp(c, book?.id))
        return v
    }

    fun streakViews(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.d_widget_streak)
        val s = runCatching { TrackDStats.snapshot(c) }.getOrNull()
        val today = (s?.todayTotal?.seconds ?: 0) / 60
        v.setTextViewText(R.id.d_w_title, c.getString(R.string.d_widget_streak_line, s?.streak?.current ?: 0, today))
        v.setProgressBar(R.id.d_w_progress, 1000, ((s?.goal?.progress(s.todayTotal) ?: 0f) * 1000).toInt(), false)
        v.setOnClickPendingIntent(R.id.d_w_root, openApp(c, null))
        return v
    }

    fun quoteViews(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.d_widget_quote)
        val app = c.applicationContext as? SutoorApp
        val quotes = runCatching { app?.repo?.allAnnotations().orEmpty().filter { it.kind != AnnKind.BOOKMARK && !it.text.isNullOrBlank() } }.getOrDefault(emptyList())
        if (quotes.isEmpty()) {
            v.setTextViewText(R.id.d_w_title, c.getString(R.string.d_widget_no_quote)); v.setTextViewText(R.id.d_w_sub, "")
            v.setOnClickPendingIntent(R.id.d_w_root, openApp(c, null))
        } else {
            val q = quotes[QuoteOfDay.index(quotes.size, TrackD.today())]
            v.setTextViewText(R.id.d_w_title, "«${q.text!!.trim().take(280)}»")
            v.setTextViewText(R.id.d_w_sub, runCatching { app?.repo?.book(q.bookId)?.title }.getOrNull().orEmpty())
            v.setOnClickPendingIntent(R.id.d_w_root, openApp(c, q.bookId))
        }
        return v
    }
}

/** Deterministic "quote of the day": stable for a day, cycles through all quotes (pure, tested). */
object QuoteOfDay {
    fun index(count: Int, day: Long): Int = if (count <= 0) 0 else (((day * 2654435761L) ushr 8) % count).toInt().let { if (it < 0) it + count else it }
}

abstract class TrackDWidget : AppWidgetProvider() {
    abstract fun views(c: Context): RemoteViews
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { val v = views(c); ids.forEach { runCatching { m.updateAppWidget(it, v) } } }
}
class ContinueWidget : TrackDWidget() { override fun views(c: Context) = TrackDWidgets.continueViews(c) }
class StreakWidget : TrackDWidget() { override fun views(c: Context) = TrackDWidgets.streakViews(c) }
class QuoteWidget : TrackDWidget() { override fun views(c: Context) = TrackDWidgets.quoteViews(c) }

object TrackDPermissions {
    /** Android 13+: the media notification for background read-aloud needs POST_NOTIFICATIONS (asked once, when enabled). */
    fun askNotifications(a: Activity) {
        if (Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            runCatching { a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4712) }
        }
    }
}
