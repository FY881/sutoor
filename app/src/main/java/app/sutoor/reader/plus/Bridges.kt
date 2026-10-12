package app.sutoor.reader.plus

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * [track-d] Integration seams with other tracks. Track D is built on origin/main, where Track A's NetGuard / profiles
 * and Track E's ModeController / PlusAccess do not exist yet, so every dependency goes through a tiny settable hook.
 * The integrator wires them in SutoorApp.onCreate (one line each, see docs/tracks/d.md):
 *
 *   TrackDNet.guard = { purpose, host -> NetGuard.check(purpose, host) }          // Track A #132 full offline mode
 *   TrackDProfile.active = { TrackA.prefs.s.value.activeProfile }                  // Track A #15 per-profile stats
 *   TrackDModes.aiAllowed = { ModeController.flags.value.aiAllowed }              // Track E modes (Quran / kids)
 *   TrackDModes.onTtsStarted = { Ambience.onTtsStarted() }                        // Track E #147
 *   TrackDModes.backgroundAudio = { on -> SutoorHaptics.backgroundAudio = on }    // Track E
 *   PlusAccess.source = PlusSource { Plus.of(app).isPlus.value }                  // Track E themes gate ← Entitlements
 *   ReaderB.isPlus = { Plus.of(app).isPlus.value }                                // Track B (when it becomes a lambda)
 */
object TrackDNet {
    /** Returns false when the request must not leave the phone (offline mode). Default: allowed. */
    @Volatile var guard: (purpose: String, host: String) -> Boolean = { _, _ -> true }
    /** Optional log sink (Track A's net_log: host, purpose, bytes). */
    @Volatile var log: (purpose: String, host: String, bytes: Long) -> Unit = { _, _, _ -> }

    class Blocked(host: String) : IOException("offline mode: $host")

    fun allowed(purpose: String, url: String): Boolean = runCatching { guard(purpose, URL(url).host.orEmpty()) }.getOrDefault(false)

    /** Every Track D network call goes through here (AI provider, AI proxy). Throws [Blocked] in offline mode. */
    fun open(purpose: String, url: String): HttpURLConnection {
        val u = URL(url)
        if (!guard(purpose, u.host.orEmpty())) throw Blocked(u.host.orEmpty())
        return u.openConnection() as HttpURLConnection
    }
}

/** Active reading profile (Track A family profiles). 0 = the default/owner profile. */
object TrackDProfile {
    @Volatile var active: () -> Long = { 0L }
    fun current(): Long = runCatching { active() }.getOrDefault(0L)
}

/** Track E reading modes. */
object TrackDModes {
    @Volatile var aiAllowed: () -> Boolean = { true }
    @Volatile var onTtsStarted: () -> Unit = {}
    @Volatile var backgroundAudio: (Boolean) -> Unit = {}
}
