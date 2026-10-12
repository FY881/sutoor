package app.sutoor.reader.plus

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Free vs Sutoor Plus — the ONE place the app asks "may the user use this?" (docs/MEMBERSHIP.md).
 * There is no billing in 1.0-dev: the only source of Plus is a debug toggle (Settings ▸ Listening, AI & stats ▸ Plus),
 * so every gate can be exercised and screenshot. When Play Billing is approved, a BillingEntitlements implementation
 * replaces [DebugEntitlements] behind the same interface — callers never change.
 * Rule: nothing that is free today is ever moved behind Plus; gates only cover features born as Plus.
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
    AI_OUTLINE,            // #105 (AI chapter lines; the plain Markdown outline stays free)
    AI_PLUS_QUOTA,         // fair-use quota instead of 3/day
    STATS_HEATMAP,         // #111 heatmap + year card
    LIGHT_DIACRITICS,      // [integrator] #59 Track C light diacritics (FINAL_PLAN: Plus)
    VOCAB_SRS,             // [integrator] #72 Track C vocabulary review with spaced repetition (FINAL_PLAN: Plus)
}

interface Entitlements {
    val isPlus: StateFlow<Boolean>
    fun has(feature: PlusFeature): Boolean = isPlus.value
}

/** Debug-only source of truth: a persisted toggle. Never ships a purchase path. */
class DebugEntitlements(context: Context) : Entitlements {
    private val sp = context.applicationContext.getSharedPreferences("sutoor_plus", Context.MODE_PRIVATE)
    private val _plus = MutableStateFlow(sp.getBoolean("debug_plus", false))
    override val isPlus: StateFlow<Boolean> = _plus
    fun setDebugPlus(on: Boolean) { sp.edit().putBoolean("debug_plus", on).apply(); _plus.value = on }
}

/** Fixed entitlement for tests and screenshots. */
class FixedEntitlements(plus: Boolean) : Entitlements {
    override val isPlus: StateFlow<Boolean> = MutableStateFlow(plus)
}

object Plus {
    @Volatile private var instance: Entitlements? = null
    fun of(context: Context): Entitlements = instance ?: synchronized(this) { instance ?: DebugEntitlements(context).also { instance = it } }
    /** Tests / screenshots only. */
    fun override(e: Entitlements?) { instance = e }
}
