package app.sutoor.reader.tts

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

/**
 * #95 Export a chapter to an audio file (free): TextToSpeech.synthesizeToFile() per sentence chunk → PCM WAV parts in
 * the cache → streamed through the platform AAC encoder (MediaCodec) into an M4A (MediaMuxer). Saved to
 * Music/Sutoor via MediaStore (Android 10+) or the app's music folder on Android 8–9. Framework only, no dependency.
 */
class AudioExport(private val context: Context) {
    data class Result(val uri: Uri?, val name: String)

    suspend fun export(
        title: String,
        sentences: List<String>,
        language: String?,
        voiceName: String?,
        rate: Float,
        lexicon: Lexicon,
        onProgress: (Float) -> Unit,
    ): Result? = withContext(Dispatchers.Default) {
        val dir = File(context.cacheDir, "tts-export").apply { deleteRecursively(); mkdirs() }
        val tts = initTts() ?: return@withContext null
        try {
            language?.let { runCatching { tts.language = Locale.forLanguageTag(it) } }
            voiceName?.takeIf { it.isNotBlank() }?.let { n -> tts.voices?.firstOrNull { it.name == n }?.let { tts.voice = it } }
            tts.setSpeechRate(rate)
            val chunks = Chunks.group(sentences.map { lexicon.apply(it) }, TextToSpeech.getMaxSpeechInputLength().coerceAtMost(3900))
            if (chunks.isEmpty()) return@withContext null
            val parts = ArrayList<File>()
            chunks.forEachIndexed { i, text ->
                coroutineContext.ensureActive()
                val f = File(dir, "p%05d.wav".format(i))
                if (synth(tts, text, f)) parts += f
                onProgress(0.85f * (i + 1) / chunks.size)
            }
            if (parts.isEmpty()) return@withContext null
            val out = File(dir, "out.m4a")
            if (!encode(parts, out)) return@withContext null
            onProgress(0.95f)
            val name = Chunks.fileName(title) + ".m4a"
            val uri = save(out, name)
            onProgress(1f)
            Result(uri, name)
        } finally {
            runCatching { tts.shutdown() }
            dir.listFiles()?.filter { it.name.startsWith("p") }?.forEach { it.delete() }
        }
    }

    private val waiting = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    private suspend fun initTts(): TextToSpeech? {
        val ready = CompletableDeferred<Boolean>()
        var t: TextToSpeech? = null
        withContext(Dispatchers.Main) { t = TextToSpeech(context.applicationContext) { ready.complete(it == TextToSpeech.SUCCESS) } }
        val ok = withTimeoutOrNull(10_000) { ready.await() } ?: false
        val tts = t ?: return null
        if (!ok) { tts.shutdown(); return null }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { id?.let { waiting.remove(it)?.complete(true) } }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { id?.let { waiting.remove(it)?.complete(false) } }
            override fun onError(id: String?, code: Int) { id?.let { waiting.remove(it)?.complete(false) } }
        })
        return tts
    }

    private suspend fun synth(tts: TextToSpeech, text: String, f: File): Boolean {
        val id = f.name
        val d = CompletableDeferred<Boolean>(); waiting[id] = d
        val r = tts.synthesizeToFile(text, Bundle(), f, id)
        if (r != TextToSpeech.SUCCESS) { waiting.remove(id); return false }
        return (withTimeoutOrNull(120_000) { d.await() } ?: false) && f.length() > 44
    }

    /** Streams all same-format WAV parts through an AAC-LC encoder into [out]. */
    private fun encode(parts: List<File>, out: File): Boolean {
        val first = parts.firstNotNullOfOrNull { f -> f.inputStream().use { s -> Wav.parse(s.readNBytesCompat(256)) } } ?: return false
        val rate = first.sampleRate; val ch = first.channels.coerceAtLeast(1)
        if (first.bitsPerSample != 16) return false
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, ch).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 64_000 * ch)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1; var muxing = false
        try {
            codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); codec.start()
            val info = MediaCodec.BufferInfo()
            var samplesIn = 0L
            val bytesPerFrame = 2 * ch
            fun drain(eos: Boolean) {
                while (true) {
                    val o = codec.dequeueOutputBuffer(info, if (eos) 10_000 else 0)
                    when {
                        o == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!eos) return
                        o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { track = muxer.addTrack(codec.outputFormat); muxer.start(); muxing = true }
                        o >= 0 -> {
                            val buf = codec.getOutputBuffer(o)!!
                            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                            if (info.size > 0 && muxing) { buf.position(info.offset); buf.limit(info.offset + info.size); muxer.writeSampleData(track, buf, info) }
                            codec.releaseOutputBuffer(o, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                        }
                    }
                }
            }
            for (p in parts) {
                val bytes = p.readBytes()
                val wi = Wav.parse(bytes) ?: continue
                if (wi.sampleRate != rate || wi.channels != ch || wi.bitsPerSample != 16) continue
                var off = wi.dataOffset; val end = wi.dataOffset + wi.dataSize
                while (off < end) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i < 0) { drain(false); continue }
                    val buf = codec.getInputBuffer(i)!!; buf.clear()
                    val n = minOf(buf.remaining(), end - off).let { it - it % bytesPerFrame }.coerceAtLeast(bytesPerFrame).coerceAtMost(end - off)
                    buf.put(bytes, off, n)
                    codec.queueInputBuffer(i, 0, n, samplesIn * 1_000_000L / rate, 0)
                    samplesIn += n / bytesPerFrame; off += n
                    drain(false)
                }
            }
            var i: Int
            do { i = codec.dequeueInputBuffer(10_000); if (i < 0) drain(false) } while (i < 0)
            codec.queueInputBuffer(i, 0, 0, samplesIn * 1_000_000L / rate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            drain(true)
            return muxing
        } catch (e: Exception) {
            return false
        } finally {
            runCatching { codec.stop() }; runCatching { codec.release() }
            runCatching { if (muxing) muxer.stop() }; runCatching { muxer.release() }
        }
    }

    private fun save(f: File, name: String): Uri? = if (Build.VERSION.SDK_INT >= 29) {
        val cv = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, name); put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Sutoor"); put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val r = context.contentResolver
        r.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cv)?.also { uri ->
            r.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o) } }
            r.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
        }
    } else {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Sutoor").apply { mkdirs() }
        val dst = File(dir, name); f.copyTo(dst, overwrite = true); Uri.fromFile(dst)
    }
}

private fun java.io.InputStream.readNBytesCompat(n: Int): ByteArray { val b = ByteArray(n); var r = 0; while (r < n) { val k = read(b, r, n - r); if (k < 0) break; r += k }; return b.copyOf(r) }

/** Pure helpers for the export (JVM-tested). */
object Chunks {
    /** Packs sentences into chunks of at most [max] chars (a sentence longer than [max] is split on spaces). */
    fun group(sentences: List<String>, max: Int): List<String> {
        val out = ArrayList<String>(); val sb = StringBuilder()
        fun flush() { if (sb.isNotBlank()) out += sb.toString().trim(); sb.setLength(0) }
        for (raw in sentences) {
            val s = raw.trim(); if (s.isEmpty()) continue
            if (s.length > max) { flush(); var rest = s; while (rest.length > max) { val cut = rest.lastIndexOf(' ', max).takeIf { it > max / 2 } ?: max; out += rest.substring(0, cut).trim(); rest = rest.substring(cut) }; if (rest.isNotBlank()) sb.append(rest.trim()); continue }
            if (sb.length + s.length + 1 > max) flush()
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(s)
        }
        flush(); return out
    }

    /** Safe file name, keeps Arabic letters. */
    fun fileName(title: String): String = title.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), " ").replace(Regex("\\s+"), " ").trim().take(80).ifBlank { "Sutoor" }
}
