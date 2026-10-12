package app.sutoor.admin.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.sutoor.admin.AdminApp
import app.sutoor.admin.MainActivity
import app.sutoor.admin.R
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * #186 Local alerts on the owner's phone: every 15 minutes (WorkManager's minimum) a GET /admin/alerts signed with the
 * device key; new alerts, new agent drafts or new feedback raise ONE local notification. No FCM, no Google services.
 * The notification is VISIBILITY_PRIVATE (no details on the lock screen) and opening it goes through the app lock.
 */
class AlertsWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? AdminApp ?: return Result.success()
        val st = app.state
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putLong("lastRun", System.currentTimeMillis()).apply()
        val remote = st.remote ?: return Result.success()
        if (!st.paired) return Result.success()
        return try {
            val since = prefs.getLong("since", 0)
            val r = remote.call("GET", "/admin/alerts?since=$since")
            val alerts = r.optJSONArray("alerts")
            val n = alerts?.length() ?: 0
            val drafts = r.optInt("pendingDrafts"); val fb = r.optInt("newFeedback")
            val lastDrafts = prefs.getInt("drafts", 0); val lastFb = prefs.getInt("feedback", 0)
            val newest = (0 until n).maxOfOrNull { alerts!!.getJSONObject(it).optLong("ts") } ?: since
            prefs.edit().putLong("since", maxOf(since, newest)).putInt("drafts", drafts).putInt("feedback", fb).apply()
            if (n > 0 || drafts > lastDrafts || fb > lastFb) notify(applicationContext, n, maxOf(0, drafts - lastDrafts), maxOf(0, fb - lastFb))
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val PREFS = "alerts"
        private const val WORK = "sutoor-admin-alerts"
        private const val CHANNEL = "alerts"

        fun isEnabled(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("on", false)
        fun lastRun(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("lastRun", 0)

        fun enable(ctx: Context, on: Boolean) {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
            val wm = runCatching { WorkManager.getInstance(ctx) }.getOrNull() ?: return
            if (on) {
                val req = PeriodicWorkRequestBuilder<AlertsWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
                wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
            } else wm.cancelUniqueWork(WORK)
        }

        /** Text in the phone's language (the app setting lives behind the lock; the notice is deliberately generic). */
        fun notify(ctx: Context, alerts: Int, drafts: Int, feedback: Int) {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val ar = Locale.getDefault().language != "en"
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, if (ar) "تنبيهات لوحة سطور" else "Sutoor Admin alerts", NotificationManager.IMPORTANCE_DEFAULT))
            val parts = buildList {
                if (alerts > 0) add(if (ar) "$alerts تنبيه" else "$alerts alert(s)")
                if (drafts > 0) add(if (ar) "$drafts مسودة وكيل" else "$drafts agent draft(s)")
                if (feedback > 0) add(if (ar) "$feedback ملاحظة" else "$feedback feedback")
            }
            val pi = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(if (ar) "لوحة سطور" else "Sutoor Admin")
                .setContentText(parts.joinToString(" · "))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.mipmap.ic_launcher).setContentTitle(if (ar) "لوحة سطور" else "Sutoor Admin").setContentText(if (ar) "يوجد جديد" else "Something needs you").build())
                .setContentIntent(pi).setAutoCancel(true).build()
            runCatching { NotificationManagerCompat.from(ctx).notify(186, n) }
        }
    }
}
