package app.sutoor.reader.plus

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Sutoor is fully free (decision 2026-12-14, docs/MEMBERSHIP.md): there are no memberships and every feature is
 * available to everyone. This file used to be the Free-vs-Plus gate; it is kept as the single "may the user use this?"
 * seam so call sites stay unchanged, but the answer is now always yes.
 * [PlusFeature] remains as a catalogue of the features that were once planned as paid — all of them are free.
 */
enum class PlusFeature {
    BACKGROUND_TTS,        // #94 read aloud with the screen locked / app in background
    AUDIO_EXPORT,          // #95 chapter → audio file
    AUDIOBOOK_SYNC,        // #96 audiobook ⇄ text anchors
    AUDIOBOOK_BACKGROUND,  // audiobook mode: background/lock screen (mode table §4)
    AI_SUMMARY,            // #100
    AI_ASK_BOOK,           // #101
    AI_WHO_IS,             // #102
    AI_QUIZ,               // #103
    AI_PREVIOUSLY,         // #104
    AI_OUTLINE,            // #105 AI chapter lines
    AI_PLUS_QUOTA,         // the generous fair-use daily AI quota (everyone)
    STATS_HEATMAP,         // #111 heatmap + year card
    LIGHT_DIACRITICS,      // #59 light diacritics
    VOCAB_SRS,             // #72 vocabulary review with spaced repetition
}

interface Entitlements {
    val isPlus: StateFlow<Boolean>
    fun has(feature: PlusFeature): Boolean = isPlus.value
}

/** Everything is free for everyone: [isPlus] is a constant true and [has] answers true for every feature. */
object FreeEntitlements : Entitlements {
    override val isPlus: StateFlow<Boolean> = MutableStateFlow(true)
    override fun has(feature: PlusFeature): Boolean = true
}

object Plus {
    @Suppress("UNUSED_PARAMETER")
    fun of(context: Context): Entitlements = FreeEntitlements
    /** True: every feature is available to everyone. */
    const val ALL_FREE: Boolean = true
}
