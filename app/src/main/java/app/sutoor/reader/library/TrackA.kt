package app.sutoor.reader.library

import android.app.Application
import app.sutoor.reader.data.Book
import app.sutoor.reader.data.Repo
import app.sutoor.reader.data.RepoHooks
import app.sutoor.reader.privacy.NetGuard
import app.sutoor.reader.privacy.PrefsA
import app.sutoor.reader.privacy.PrivacyGate
import app.sutoor.reader.sync.AutoBackup
import app.sutoor.reader.StartupRules
import kotlinx.coroutines.launch

/**
 * [track-a] Entry point of Track A (library, formats, sync/backup, privacy). Initialised from SutoorApp.onCreate
 * right after the Repo; installs the RepoHooks (profiles, private/kids shelves) and the network logger.
 */
object TrackA {
    lateinit var prefs: PrefsA; private set
    lateinit var store: LibraryStore; private set
    lateinit var app: Application; private set
    val ready get() = ::store.isInitialized

    fun init(app: Application, repo: Repo) {
        this.app = app
        prefs = PrefsA(app)
        store = LibraryStore(app, repo)
        NetGuard.logger = { host, purpose, bytes -> runCatching { store.logNet(host, purpose, bytes) } }
        PrivacyGate.reload(store)
        PrivacyGate.kidsMode = prefs.s.value.kidsMode
        PrivacyGate.hiddenUnlocked = false
        RepoHooks.visible = { PrivacyGate.visible(it) }
        RepoHooks.annotationProfile = { prefs.s.value.activeProfile }
        RepoHooks.overlay = { list -> overlay(list) }
        RepoHooks.saveProgress = { id, loc, p -> val pr = prefs.s.value.activeProfile; if (pr != 0L) { store.saveProfileProgress(pr, id, loc, p); true } else false }
        RepoHooks.setFlag = { id, col, v -> val pr = prefs.s.value.activeProfile; if (pr != 0L) { store.setProfileFlag(pr, id, col, v); true } else false }
        repo.refresh()
        // v1.1 startup: WorkManager init + scheduling is deferred off the launch path (it ran on the main thread before the first frame).
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
            kotlinx.coroutines.delay(StartupRules.BACKUP_DELAY_MS)
            runCatching { AutoBackup.schedule(app, prefs.s.value) }
        }
    }

    /** Non-owner profiles see their own progress / shelves; the library files themselves are shared. */
    private fun overlay(list: List<Book>): List<Book> {
        val pr = prefs.s.value.activeProfile
        if (pr == 0L) return list
        val st = store.profileState(pr)
        return list.map { b ->
            val s = st[b.id]
            b.copy(locator = s?.locator, progression = s?.progression ?: 0.0, lastReadAt = s?.lastReadAt ?: 0, favorite = s?.favorite ?: false,
                toRead = s?.toRead ?: false, haveRead = s?.haveRead ?: false)
        }
    }

    fun switchProfile(id: Long, repo: Repo) {
        prefs.set { it.copy(activeProfile = id) }
        val kids = store.profiles().firstOrNull { it.id == id }?.kids == true
        if (kids) { prefs.set { it.copy(kidsMode = true) }; PrivacyGate.kidsMode = true }
        repo.refresh()
    }
}
