package app.sutoor.reader.surprises

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.sutoor.reader.R
import app.sutoor.reader.app
import app.sutoor.reader.data.AnnKind
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * #148 / §7 #5 — optional morning "quote of the day" notification from the user's OWN quotes (nothing from the internet).
 * Off until the user enables it and picks a time; an inexact daily alarm (no exact-alarm permission needed).
 */
object QuoteOfDayNotifier {
    private const val CHANNEL = "sutoor_quote_day"
    private const val KEY_ON = "qod_notify"
    private const val KEY_HOUR = "qod_hour"

    fun enabled(c: Context) = SurprisePrefs.get(c).int(KEY_ON, 0) == 1
    fun hour(c: Context) = SurprisePrefs.get(c).int(KEY_HOUR, 8)

    fun todaysQuote(c: Context, date: LocalDate = LocalDate.now()): String? {
        val quotes = runCatching { c.app.repo.allAnnotations() }.getOrDefault(emptyList())
            .filter { it.kind != AnnKind.BOOKMARK && !it.text.isNullOrBlank() }.sortedBy { it.id }.mapNotNull { it.text?.trim() }
        return QuoteOfDay.pick(quotes, date)
    }

    fun setEnabled(c: Context, on: Boolean, hour: Int = hour(c)) {
        SurprisePrefs.get(c).putInt(KEY_ON, if (on) 1 else 0)
        SurprisePrefs.get(c).putInt(KEY_HOUR, hour.coerceIn(0, 23))
        schedule(c)
    }

    private fun pending(c: Context) = PendingIntent.getBroadcast(c, 4801, Intent(c, QuoteOfDayReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun schedule(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(pending(c))
        if (!enabled(c) || !SurprisePrefs.get(c).isOn(Surprise.QUOTE_OF_DAY)) return
        val now = LocalDateTime.now()
        var at = now.toLocalDate().atTime(hour(c), 0)
        if (!at.isAfter(now)) at = at.plusDays(1)
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setInexactRepeating(AlarmManager.RTC, millis, AlarmManager.INTERVAL_DAY, pending(c))
    }

    fun notifyNow(c: Context) {
        if (!SurprisePrefs.get(c).isOn(Surprise.QUOTE_OF_DAY)) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val q = todaysQuote(c) ?: return
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, c.getString(R.string.e_qod_channel), NotificationManager.IMPORTANCE_LOW))
        val open = c.packageManager.getLaunchIntentForPackage(c.packageName)?.let {
            PendingIntent.getActivity(c, 4802, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val n = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_e_mono_glyph)
            .setContentTitle(c.getString(R.string.e_qod_channel)).setContentText(q)
            .setStyle(NotificationCompat.BigTextStyle().bigText("«$q»")).setAutoCancel(true).setContentIntent(open)
            .setPriority(NotificationCompat.PRIORITY_LOW).build()
        runCatching { nm.notify(4803, n) }
    }
}

class QuoteOfDayReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) QuoteOfDayNotifier.schedule(context) else QuoteOfDayNotifier.notifyNow(context)
    }
}
