package app.sutoor.reader.tts

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import app.sutoor.reader.stats.TrackD
import java.io.FileInputStream
import java.nio.ByteBuffer

/**
 * #98 Audiobook player (MP3/M4B/M4A/OGG/OPUS/FLAC by chapter) on Media3 ExoPlayer (Apache-2.0).
 * The player lives in [AudiobookService] (a MediaSessionService: lock screen, headset, notification). Free users play
 * while the screen is open (the screen pauses on stop); it keeps playing in the background for everyone (fully free).
 */
class AudiobookService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(30_000).setSeekForwardIncrementMs(30_000)
            .build()
        session = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}

/** One audiobook: its files in natural order (a folder or picked files) or a single M4B with embedded chapters. */
data class Audiobook(val key: String, val title: String, val files: List<Uri>, val names: List<String>) {
    companion object {
        fun keyOf(files: List<Uri>) = files.joinToString("|") { it.toString() }
        fun fromKey(key: String, title: String): Audiobook { val f = key.split('|').filter { it.isNotBlank() }.map(Uri::parse); return Audiobook(key, title, f, f.map { it.lastPathSegment.orEmpty().substringAfterLast('/') }) }
    }
}

object AudiobookFiles {
    val audioExt = setOf("mp3", "m4a", "m4b", "aac", "ogg", "opus", "flac", "wav")

    fun fromFolder(c: Context, tree: Uri): Audiobook? {
        val dir = DocumentFile.fromTreeUri(c, tree) ?: return null
        val files = dir.listFiles().filter { it.isFile && (it.name?.substringAfterLast('.')?.lowercase() in audioExt) }.sortedWith { a, b -> NaturalOrder.compare(a.name.orEmpty(), b.name.orEmpty()) }
        if (files.isEmpty()) return null
        val uris = files.map { it.uri }
        return Audiobook(Audiobook.keyOf(uris), dir.name ?: "Audiobook", uris, files.map { it.name.orEmpty() })
    }

    fun fromFiles(c: Context, picked: List<Uri>): Audiobook? {
        if (picked.isEmpty()) return null
        val named = picked.map { it to displayName(c, it) }.sortedWith { a, b -> NaturalOrder.compare(a.second, b.second) }
        val title = if (named.size == 1) named[0].second.substringBeforeLast('.') else commonPrefix(named.map { it.second }).trim(' ', '-', '_', '.').ifBlank { named[0].second.substringBeforeLast('.') }
        return Audiobook(Audiobook.keyOf(named.map { it.first }), title, named.map { it.first }, named.map { it.second })
    }

    fun displayName(c: Context, uri: Uri): String = runCatching {
        c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')

    fun commonPrefix(names: List<String>): String {
        if (names.isEmpty()) return ""
        var p = names[0]
        for (n in names.drop(1)) { var i = 0; while (i < p.length && i < n.length && p[i] == n[i]) i++; p = p.substring(0, i) }
        return p
    }

    /**
     * Chapters of an M4B/M4A: walks the top-level boxes with the file channel (no full read), loads only `moov`
     * (usually < 2 MB) and hands it to [M4bChapters]. Empty list for other formats.
     */
    fun chapters(c: Context, uri: Uri): List<AudioChapter> = runCatching {
        c.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            FileInputStream(pfd.fileDescriptor).channel.use { ch ->
                val size = ch.size(); var pos = 0L
                val head = ByteBuffer.allocate(16)
                while (pos + 8 <= size) {
                    head.clear(); ch.read(head, pos); head.flip()
                    if (head.remaining() < 8) break
                    var boxSize = head.getInt(0).toLong() and 0xFFFFFFFFL
                    val type = String(ByteArray(4) { head.get(4 + it) }, Charsets.ISO_8859_1)
                    if (boxSize == 1L && head.remaining() >= 16) boxSize = head.getLong(8)
                    if (boxSize == 0L) boxSize = size - pos
                    if (boxSize < 8) break
                    if (type == "moov") {
                        if (boxSize > 32L * 1024 * 1024) return@runCatching emptyList()
                        val buf = ByteBuffer.allocate(boxSize.toInt()); ch.read(buf, pos)
                        return@runCatching M4bChapters.parse(buf.array())
                    }
                    pos += boxSize
                }
                emptyList()
            }
        } ?: emptyList()
    }.getOrDefault(emptyList())
}

/** Thin MediaController holder used by the audiobook screen. */
class AudiobookController(private val context: Context, private val onReady: (MediaController) -> Unit) {
    var controller: MediaController? = null; private set
    private val future = MediaController.Builder(context, SessionToken(context, ComponentName(context, AudiobookService::class.java))).buildAsync()

    init { future.addListener({ runCatching { future.get() }.getOrNull()?.let { controller = it; onReady(it) } }, ContextCompat.getMainExecutor(context)) }

    /** Loads [book] and seeks to the remembered position. */
    fun load(book: Audiobook, chapters: List<AudioChapter>) {
        val c = controller ?: return
        val prefs = TrackD.prefs(context)
        val items = book.files.mapIndexed { i, u ->
            MediaItem.Builder().setUri(u).setMediaId("${book.key}#$i")
                .setMediaMetadata(MediaMetadata.Builder().setTitle(book.names.getOrNull(i)?.substringBeforeLast('.') ?: book.title).setAlbumTitle(book.title).build()).build()
        }
        val (idx, ms) = prefs.audioPos(book.key)
        c.setMediaItems(items, idx.coerceIn(0, items.lastIndex), ms)
        c.setPlaybackSpeed(prefs.audioSpeed)
        c.prepare()
        prefs.audioRecent = listOf(book.key) + prefs.audioRecent
        prefs.setAudioTitle(book.key, book.title)
    }

    fun save(book: Audiobook) { val c = controller ?: return; TrackD.prefs(context).setAudioPos(book.key, c.currentMediaItemIndex, c.currentPosition) }

    fun release() { MediaController.releaseFuture(future) }

    companion object {
        /** Sync timeline: file index × 1 day + ms, so anchors of a multi-file book stay ordered (#96). */
        const val FILE_SPAN = 86_400_000L
        fun globalMs(p: Player): Long = p.currentMediaItemIndex * FILE_SPAN + p.currentPosition
        fun split(global: Long): Pair<Int, Long> = (global / FILE_SPAN).toInt() to (global % FILE_SPAN)
    }
}
