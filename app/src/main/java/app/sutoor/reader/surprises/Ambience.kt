package app.sutoor.reader.surprises

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import app.sutoor.reader.modes.ModeController
import app.sutoor.reader.ui.design.PlusAccess
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.sin

/** Surprise switches (one place, §7 principles) — own prefs file "sutoor_surprises". */
class SurprisePrefs private constructor(context: Context) {
    private val sp: SharedPreferences = context.applicationContext.getSharedPreferences("sutoor_surprises", Context.MODE_PRIVATE)
    private val _tick = MutableStateFlow(0)
    val tick: StateFlow<Int> = _tick

    fun master() = sp.getBoolean("master", true)
    fun setMaster(on: Boolean) { sp.edit().putBoolean("master", on).apply(); _tick.value++ }
    fun isOn(s: Surprise) = master() && sp.getBoolean("on_${s.id}", s.defaultOn)
    fun rawOn(s: Surprise) = sp.getBoolean("on_${s.id}", s.defaultOn)
    fun set(s: Surprise, on: Boolean) { sp.edit().putBoolean("on_${s.id}", on).apply(); _tick.value++ }
    fun once(key: String): Boolean = sp.getBoolean("once_$key", false)
    fun markOnce(key: String) { sp.edit().putBoolean("once_$key", true).apply() }
    fun string(key: String, def: String = "") = sp.getString(key, def) ?: def
    fun putString(key: String, v: String) { sp.edit().putString(key, v).apply(); _tick.value++ }
    fun int(key: String, def: Int) = sp.getInt(key, def)
    fun putInt(key: String, v: Int) { sp.edit().putInt(key, v).apply(); _tick.value++ }

    companion object {
        @Volatile private var instance: SurprisePrefs? = null
        fun get(c: Context) = instance ?: synchronized(this) { instance ?: SurprisePrefs(c).also { instance = it } }
    }
}

/** #8 / #147 ambient sounds: rain, quiet library, fireplace, waves — all free. ([plus] marks the sound once planned as paid.) */
enum class AmbientSound(val id: String, val emoji: String, val plus: Boolean) {
    RAIN("rain", "🌧️", false), LIBRARY("library", "📚", false), FIREPLACE("fireplace", "🔥", false), WAVES("waves", "🌊", true);
    companion object { fun of(id: String?) = entries.firstOrNull { it.id == id } }
}

/**
 * Procedural ambience synthesiser: every sound is generated in code from filtered noise (no recordings, so no
 * licence questions and ~0 KB in the APK). Pure sample generation lives in [Synth] (unit-tested), playback here.
 * Stops while TTS reads aloud and is refused in Quran-respect mode.
 */
object Ambience {
    private val _playing = MutableStateFlow<AmbientSound?>(null)
    val playing: StateFlow<AmbientSound?> = _playing
    @Volatile var volume: Float = 0.4f
    @Volatile private var thread: Thread? = null
    @Volatile private var track: AudioTrack? = null

    fun allowed(sound: AmbientSound): Boolean = ModeController.flags.value.ambienceAllowed

    fun play(sound: AmbientSound, vol: Float = volume): Boolean {
        if (!allowed(sound)) return false
        stop()
        volume = vol
        val rate = Synth.RATE
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
        val t = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(minBuf * 2).setTransferMode(AudioTrack.MODE_STREAM).build()
        }.getOrNull() ?: return false
        track = t
        _playing.value = sound
        val synth = Synth(sound, seed = System.nanoTime())
        thread = Thread {
            val buf = ShortArray(2048)
            runCatching {
                t.play()
                while (_playing.value == sound && track === t) {
                    synth.fill(buf, volume)
                    t.write(buf, 0, buf.size)
                }
            }
            runCatching { t.stop(); t.release() }
        }.apply { isDaemon = true; name = "sutoor-ambience"; start() }
        return true
    }

    fun stop() { _playing.value = null; track = null; thread = null }

    /** Track D's TTS calls this when it starts speaking (§7 #8: ambience stops with read-aloud). */
    fun onTtsStarted() = stop()
}

/** Deterministic noise synthesiser (16-bit mono). */
class Synth(private val sound: AmbientSound, seed: Long) {
    companion object { const val RATE = 22050 }
    private val rnd = java.util.Random(seed)
    private var brown = 0.0
    private var pinkB0 = 0.0; private var pinkB1 = 0.0; private var pinkB2 = 0.0
    private var lp = 0.0
    private var n = 0L
    private var crackle = 0.0
    private var drop = 0.0

    private fun white() = rnd.nextDouble() * 2 - 1
    private fun pink(): Double {
        val w = white()
        pinkB0 = 0.99765 * pinkB0 + w * 0.0990460
        pinkB1 = 0.96300 * pinkB1 + w * 0.2965164
        pinkB2 = 0.57000 * pinkB2 + w * 1.0526913
        return (pinkB0 + pinkB1 + pinkB2 + w * 0.1848) * 0.11
    }
    private fun brownStep(): Double { brown = (brown + white() * 0.02).coerceIn(-1.0, 1.0); brown *= 0.998; return brown * 3.0 }

    fun sample(): Double {
        n++
        val t = n.toDouble() / RATE
        return when (sound) {
            AmbientSound.RAIN -> {
                if (rnd.nextDouble() < 0.0016) drop = 0.6 + rnd.nextDouble() * 0.4
                drop *= 0.985
                lp += (pink() - lp) * 0.35
                lp * 0.8 + white() * drop * 0.25
            }
            AmbientSound.LIBRARY -> {
                // very soft room tone + rare distant page rustle
                lp += (brownStep() - lp) * 0.05
                if (rnd.nextDouble() < 0.00004) drop = 0.5
                drop *= 0.9993
                lp * 0.35 + pink() * drop * 0.5
            }
            AmbientSound.FIREPLACE -> {
                lp += (brownStep() - lp) * 0.08
                if (rnd.nextDouble() < 0.0009) crackle = 0.5 + rnd.nextDouble() * 0.5
                crackle *= 0.93
                lp * 0.6 + white() * crackle * 0.6
            }
            AmbientSound.WAVES -> {
                val swell = 0.55 + 0.45 * sin(2 * PI * t / 8.5)
                lp += (pink() - lp) * (0.08 + 0.25 * swell)
                lp * swell * 1.1
            }
        }
    }

    fun fill(buf: ShortArray, volume: Float) {
        val v = volume.coerceIn(0f, 1f) * 0.6
        for (i in buf.indices) buf[i] = (sample().coerceIn(-1.0, 1.0) * v * Short.MAX_VALUE).toInt().toShort()
    }
}

/** #16 page-turn paper sound (off by default): a 90 ms filtered-noise swish, synthesised once. */
object PageSound {
    fun samples(rate: Int = Synth.RATE, seed: Long = 7L): ShortArray {
        val len = rate * 90 / 1000
        val r = java.util.Random(seed)
        var lp = 0.0
        return ShortArray(len) { i ->
            val env = sin(PI * i / len) * (1.0 - i.toDouble() / len)
            lp += ((r.nextDouble() * 2 - 1) - lp) * 0.45
            (lp * env * 0.35 * Short.MAX_VALUE).toInt().toShort()
        }
    }

    fun play(context: Context) {
        if (!SurprisePrefs.get(context).isOn(Surprise.PAGE_SOUND)) return
        if (!ModeController.flags.value.ambienceAllowed) return
        val s = samples()
        runCatching {
            val t = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(Synth.RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(s.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
            t.write(s, 0, s.size)
            t.setNotificationMarkerPosition(s.size)
            t.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(track: AudioTrack) { runCatching { track.release() } }
                override fun onPeriodicNotification(track: AudioTrack) {}
            })
            t.play()
        }
    }
}
