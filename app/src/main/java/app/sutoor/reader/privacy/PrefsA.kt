package app.sutoor.reader.privacy

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** [track-a] Track A settings, own SharedPreferences file ("sutoor_a"). */
data class SettingsA(
    // #128 lock
    val appLock: Boolean = false,
    val lockHiddenShelf: Boolean = true,
    val lockAfterSec: Int = 0,
    // #130 kids mode
    val kidsMode: Boolean = false,
    val kidsPinHash: String = "",
    // #131/#132
    val offline: Boolean = false,
    val anonymousStats: Boolean = false,
    // #11
    val openLibrary: Boolean = false,
    // #15
    val activeProfile: Long = 0,
    // #116 auto backup
    val autoBackup: String = "off", // off | daily | weekly
    val backupTree: String = "",
    val backupKeep: Int = 5,
    val lastBackupAt: Long = 0,
    // #117/#118 sync
    val webdavUrl: String = "",
    val webdavUser: String = "",
    val syncLastAt: Long = 0,
    // #120 OPDS catalogues ("name|url" lines)
    val opds: String = "",
)

class PrefsA(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("sutoor_a", Context.MODE_PRIVATE)
    private val _s = MutableStateFlow(load())
    val s: StateFlow<SettingsA> = _s

    private fun load() = SettingsA(
        appLock = sp.getBoolean("appLock", false), lockHiddenShelf = sp.getBoolean("lockHiddenShelf", true), lockAfterSec = sp.getInt("lockAfterSec", 0),
        kidsMode = sp.getBoolean("kidsMode", false), kidsPinHash = sp.getString("kidsPinHash", "") ?: "",
        offline = sp.getBoolean("offline", false), anonymousStats = sp.getBoolean("anonymousStats", false), openLibrary = sp.getBoolean("openLibrary", false),
        activeProfile = sp.getLong("activeProfile", 0), autoBackup = sp.getString("autoBackup", "off") ?: "off", backupTree = sp.getString("backupTree", "") ?: "",
        backupKeep = sp.getInt("backupKeep", 5), lastBackupAt = sp.getLong("lastBackupAt", 0), webdavUrl = sp.getString("webdavUrl", "") ?: "",
        webdavUser = sp.getString("webdavUser", "") ?: "", syncLastAt = sp.getLong("syncLastAt", 0), opds = sp.getString("opds", "") ?: "",
    )

    fun set(f: (SettingsA) -> SettingsA) {
        val n = f(_s.value)
        sp.edit().putBoolean("appLock", n.appLock).putBoolean("lockHiddenShelf", n.lockHiddenShelf).putInt("lockAfterSec", n.lockAfterSec)
            .putBoolean("kidsMode", n.kidsMode).putString("kidsPinHash", n.kidsPinHash).putBoolean("offline", n.offline)
            .putBoolean("anonymousStats", n.anonymousStats).putBoolean("openLibrary", n.openLibrary).putLong("activeProfile", n.activeProfile)
            .putString("autoBackup", n.autoBackup).putString("backupTree", n.backupTree).putInt("backupKeep", n.backupKeep).putLong("lastBackupAt", n.lastBackupAt)
            .putString("webdavUrl", n.webdavUrl).putString("webdavUser", n.webdavUser).putLong("syncLastAt", n.syncLastAt).putString("opds", n.opds).apply()
        _s.value = n
        NetGuard.offline = n.offline
    }

    /** Secrets (WebDAV password, sync passphrase) are kept encrypted with a Keystore key, never in plain prefs. */
    fun secret(name: String): String? = sp.getString("sec_$name", null)?.let { runCatching { KeyCrypto.decryptString(it) }.getOrNull() }
    fun setSecret(name: String, value: String?) {
        if (value.isNullOrEmpty()) sp.edit().remove("sec_$name").apply() else sp.edit().putString("sec_$name", KeyCrypto.encryptString(value)).apply()
    }

    init { NetGuard.offline = _s.value.offline }
}
