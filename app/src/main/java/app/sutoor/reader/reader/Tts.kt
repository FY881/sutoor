package app.sutoor.reader.reader

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.content.Content
import org.readium.r2.shared.publication.services.content.content
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Read aloud (ReadEra TTS, free tier = foreground): system TextToSpeech voices over Readium's content iterator.
 * Each text segment is highlighted and followed in the page; prev/next jump by segment; sleep timer stops playback.
 */
class ReaderTts(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onSegment: (Locator) -> Unit,
    private val onState: (active: Boolean, playing: Boolean) -> Unit,
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private val ready = CompletableDeferred<Boolean>()
    private val waiting = ConcurrentHashMap<String, (Unit) -> Unit>()
    private var iterator: Content.Iterator? = null
    private val segments = mutableListOf<Pair<Locator, String>>()
    private var index = 0
    private var job: Job? = null
    private var timerJob: Job? = null
    var active = false; private set
    var playing = false; private set
    var rate = 1f
    var pitch = 1f
    var endAt = 0L; private set

    override fun onInit(status: Int) {
        val t = tts
        if (status == TextToSpeech.SUCCESS && t != null) {
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { utteranceId?.let { waiting.remove(it)?.invoke(Unit) } }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { utteranceId?.let { waiting.remove(it)?.invoke(Unit) } }
                override fun onError(utteranceId: String?, errorCode: Int) { utteranceId?.let { waiting.remove(it)?.invoke(Unit) } }
            })
            ready.complete(true)
        } else ready.complete(false)
    }

    /** Start reading [pub] from [from] (null = start of the book). Returns false when content cannot be voiced (e.g. PDF). */
    fun start(pub: Publication, from: Locator?, language: String?): Boolean {
        val content = runCatching { pub.content(from) }.getOrNull() ?: return false
        if (tts == null) tts = TextToSpeech(context.applicationContext, this)
        stopSpeech()
        iterator = content.iterator()
        segments.clear(); index = 0
        active = true
        scope.launch {
            if (ready.await()) runCatching { language?.let { tts?.language = Locale.forLanguageTag(it) } }
        }
        play()
        return true
    }

    fun play() {
        if (!active) return
        playing = true; publish()
        job?.cancel()
        job = scope.launch {
            if (!ready.await()) { stop(); return@launch }
            while (isActive && playing) {
                if (endAt > 0 && System.currentTimeMillis() >= endAt) { stop(); break }
                if (index >= segments.size && !fetchMore()) { stop(); break }
                val (loc, text) = segments[index]
                onSegment(loc)
                tts?.setSpeechRate(rate); tts?.setPitch(pitch)
                for (chunk in TtsText.split(text)) { if (!isActive || !playing) break; speak(chunk) }
                if (isActive && playing) index++
            }
        }
    }

    fun pause() { playing = false; stopSpeech(); job?.cancel(); publish() }
    fun toggle() { if (playing) pause() else play() }
    fun next() { if (!active) return; stopSpeech(); index++; if (playing) play() }
    fun prev() { if (!active) return; stopSpeech(); index = (index - 1).coerceAtLeast(0); if (playing) play() }

    fun stop() {
        playing = false; active = false
        job?.cancel(); timerJob?.cancel(); endAt = 0
        stopSpeech(); iterator = null; segments.clear(); index = 0
        publish()
    }

    fun setTimer(minutes: Int) {
        timerJob?.cancel()
        endAt = if (minutes <= 0) 0 else System.currentTimeMillis() + minutes * 60_000L
        if (endAt > 0) timerJob = scope.launch { delay(minutes * 60_000L); stop() }
    }

    fun shutdown() { stop(); runCatching { tts?.shutdown() }; tts = null }

    private fun publish() = onState(active, playing)

    private fun stopSpeech() { runCatching { tts?.stop() }; waiting.values.toList().forEach { it(Unit) }; waiting.clear() }

    private suspend fun fetchMore(): Boolean {
        val iter = iterator ?: return false
        repeat(50) {
            val el = runCatching { iter.nextOrNull() }.getOrNull() ?: return false
            if (el is Content.TextElement) {
                el.segments.forEach { s -> if (s.text.isNotBlank()) segments += s.locator to s.text }
                if (index < segments.size) return true
            }
        }
        return index < segments.size
    }

    private suspend fun speak(text: String) = suspendCancellableCoroutine { cont ->
        val id = UUID.randomUUID().toString()
        waiting[id] = { if (cont.isActive) cont.resume(Unit) }
        cont.invokeOnCancellation { waiting.remove(id); runCatching { tts?.stop() } }
        val r = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) ?: TextToSpeech.ERROR
        if (r != TextToSpeech.SUCCESS) waiting.remove(id)?.invoke(Unit)
    }
}
