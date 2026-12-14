package app.sutoor.reader.tts

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import app.sutoor.reader.R
import app.sutoor.reader.plus.TrackDModes

/**
 * #94 Read aloud in the background and on the lock screen (free for everyone). A foreground service of type mediaPlayback with a
 * framework [MediaSession] (lock-screen controls, Bluetooth/headset buttons, Android Auto-style media controls) and a
 * MediaStyle notification. The speech itself stays in [app.sutoor.reader.reader.ReaderTts]; this service only keeps the
 * process alive and forwards transport controls through [TtsBridge.controls]. No extra dependency (framework APIs only).
 */
class ReadAloudService : Service() {
    private var session: MediaSession? = null
    private var wake: PowerManager.WakeLock? = null
    private var focus: AudioFocusRequest? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        session = MediaSession(this, "sutoor-tts").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { TtsBridge.controls?.let { if (!it.playing) it.toggle() }; refresh() }
                override fun onPause() { TtsBridge.controls?.let { if (it.playing) it.toggle() }; refresh() }
                override fun onSkipToNext() { TtsBridge.controls?.next(); refresh() }
                override fun onSkipToPrevious() { TtsBridge.controls?.prev(); refresh() }
                override fun onStop() { TtsBridge.controls?.stop(); stopSelf() }
            })
            isActive = true
        }
        wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sutoor:tts").apply { setReferenceCounted(false) }
        requestFocus()
        TrackDModes.backgroundAudio(true)
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACT_TOGGLE -> TtsBridge.controls?.toggle()
            ACT_NEXT -> TtsBridge.controls?.next()
            ACT_PREV -> TtsBridge.controls?.prev()
            ACT_STOP -> { TtsBridge.controls?.stop(); stopSelf(); return START_NOT_STICKY }
        }
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(NOTIF_ID, n)
        refresh()
        return START_NOT_STICKY
    }

    /** Re-reads the bridge (title, playing) into the session + notification. */
    fun refresh() {
        val c = TtsBridge.controls ?: return
        val s = session ?: return
        s.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, c.title).putString(MediaMetadata.METADATA_KEY_ARTIST, c.subtitle).build())
        s.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP)
                .setState(if (c.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build(),
        )
        if (c.playing) wake?.acquire(60 * 60_000L) else runCatching { wake?.release() }
        runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, buildNotification()) }
    }

    private fun pi(action: String, code: Int) = PendingIntent.getService(this, code, Intent(this, ReadAloudService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun buildNotification(): Notification {
        ensureChannel(this)
        val c = TtsBridge.controls
        val playing = c?.playing == true
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this, 9, it, PendingIntent.FLAG_IMMUTABLE) }
        fun action(icon: Int, title: String, act: String, code: Int) = Notification.Action.Builder(Icon.createWithResource(this, icon), title, pi(act, code)).build()
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle(c?.title ?: getString(R.string.d_notif_reading))
            .setContentText(c?.subtitle.orEmpty())
            .setContentIntent(open)
            .setOngoing(playing)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(action(android.R.drawable.ic_media_previous, "prev", ACT_PREV, 1))
            .addAction(action(if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play, "play", ACT_TOGGLE, 2))
            .addAction(action(android.R.drawable.ic_media_next, "next", ACT_NEXT, 3))
            .addAction(action(android.R.drawable.ic_menu_close_clear_cancel, "stop", ACT_STOP, 4))
            .setStyle(Notification.MediaStyle().setMediaSession(session?.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    private fun requestFocus() {
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs).setOnAudioFocusChangeListener { ch ->
            if (ch == AudioManager.AUDIOFOCUS_LOSS || ch == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) TtsBridge.controls?.let { if (it.playing) it.toggle() }
            refresh()
        }.build().also { am.requestAudioFocus(it) }
    }

    override fun onDestroy() {
        instance = null
        TrackDModes.backgroundAudio(false)
        runCatching { focus?.let { (getSystemService(AUDIO_SERVICE) as AudioManager).abandonAudioFocusRequest(it) } }
        runCatching { wake?.release() }
        session?.release(); session = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "sutoor_read_aloud"
        const val NOTIF_ID = 4711
        const val ACT_TOGGLE = "app.sutoor.reader.tts.TOGGLE"
        const val ACT_NEXT = "app.sutoor.reader.tts.NEXT"
        const val ACT_PREV = "app.sutoor.reader.tts.PREV"
        const val ACT_STOP = "app.sutoor.reader.tts.STOP"
        @Volatile var instance: ReadAloudService? = null

        fun ensureChannel(c: Context) {
            val nm = c.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(NotificationChannel(CHANNEL, c.getString(R.string.d_notif_channel), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        }

        fun start(c: Context) = runCatching { c.startForegroundService(Intent(c, ReadAloudService::class.java)) }
        fun stop(c: Context) = runCatching { c.stopService(Intent(c, ReadAloudService::class.java)) }
        fun update() { instance?.refresh() }
    }
}
