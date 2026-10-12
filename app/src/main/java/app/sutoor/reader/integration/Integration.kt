package app.sutoor.reader.integration

import app.sutoor.reader.SutoorApp
import app.sutoor.reader.library.TrackA
import app.sutoor.reader.modes.ModeController
import app.sutoor.reader.modes.ReadingMode
import app.sutoor.reader.plus.Plus
import app.sutoor.reader.plus.TrackDModes
import app.sutoor.reader.plus.TrackDNet
import app.sutoor.reader.plus.TrackDProfile
import app.sutoor.reader.privacy.NetGuard
import app.sutoor.reader.remote.Flags
import app.sutoor.reader.remote.Remote
import app.sutoor.reader.remote.RemoteNet
import app.sutoor.reader.surprises.Ambience
import app.sutoor.reader.ui.design.PlusAccess
import app.sutoor.reader.ui.design.PlusSource
import app.sutoor.reader.ui.design.SutoorHaptics
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * [integrator] Sutoor 1.0 — the one place where the tracks are connected to each other.
 * Every seam the track reports asked for is wired here (called once from SutoorApp.onCreate), so the tracks' own
 * code stays independent and each line can be traced back to docs/tracks/<x>.md.
 */
object Integration {
    @Volatile private var wired = false

    fun wire(app: SutoorApp) {
        if (wired) return
        wired = true
        val plus: () -> Boolean = { runCatching { Plus.of(app).isPlus.value }.getOrDefault(false) }

        // Plus: Track D's Entitlements is the single source (Track E themes/modes, Track B reader, Track F tier).
        PlusAccess.source = PlusSource { plus() }
        PlusGate.isPlus = plus
        Remote.tierProvider = { if (plus()) "plus" else "free" }

        // Track A #132 full offline mode + #131 network log for every other track's requests.
        TrackDNet.guard = { _, _ -> !NetGuard.offline }
        TrackDNet.log = { purpose, host, bytes -> NetGuard.log(host, purpose, bytes) }
        RemoteNet.opener = { url, purpose, method -> NetGuard.open(url, purpose, method) }

        // Track A #15 family profiles → Track D per-profile stats.
        TrackDProfile.active = { if (TrackA.ready) TrackA.prefs.s.value.activeProfile else 0L }

        // Track E modes + Track F kill switches → Track D AI/TTS.
        TrackDModes.aiAllowed = { ModeController.flags.value.aiAllowed && Remote.enabled(app, Flags.AI) }
        TrackDModes.onTtsStarted = { Ambience.onTtsStarted() }
        TrackDModes.backgroundAudio = { on -> SutoorHaptics.backgroundAudio = on }

        // Track F kill switches for code that has no Context at hand.
        Gates.allowed = { flag -> Remote.enabled(app, flag) }

        KidsBridge.start(app)
    }
}

/** Plus status for code that cannot reach a Context (Track B reader). */
object PlusGate {
    @Volatile var isPlus: () -> Boolean = { false }
    fun plus(): Boolean = runCatching { isPlus() }.getOrDefault(false)
}

/** Track F remote kill switches (fail-open: true until a backend says otherwise). */
object Gates {
    @Volatile var allowed: (String) -> Boolean = { true }
    fun on(flag: String): Boolean = runCatching { allowed(flag) }.getOrDefault(true)
}

/**
 * Track A #130 kids mode (PIN-protected) ⇄ Track E KIDS reading mode (friendly theme, kid-safe flags).
 * While Track A's kids mode is on, the KIDS mode stays on (it can only be left through Track A's PIN).
 */
object KidsBridge {
    fun start(app: SutoorApp) {
        if (!TrackA.ready) return
        app.scope.launch {
            var prevKids: Boolean? = null
            combine(TrackA.prefs.s, ModeController.active) { s, active -> s.kidsMode to (ReadingMode.KIDS in active) }
                .distinctUntilChanged()
                .collect { (kids, modeOn) -> decide(prevKids, kids, modeOn)?.let { on -> if (on) ModeController.enter(app, ReadingMode.KIDS) else ModeController.exit(app, ReadingMode.KIDS) }; prevKids = kids }
        }
    }

    /** true = enter KIDS, false = exit KIDS, null = leave as is (Track E's own kids mode works without Track A's PIN). */
    fun decide(prevKids: Boolean?, kids: Boolean, modeOn: Boolean): Boolean? = when {
        kids && !modeOn -> true                       // A switched kids on, or someone left KIDS without the PIN
        !kids && prevKids == true && modeOn -> false  // A's PIN exit ends the KIDS mode too
        else -> null
    }
}
