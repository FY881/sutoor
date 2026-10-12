package app.sutoor.reader.privacy

import app.sutoor.reader.formats.BookSource
import android.content.Context
import android.net.Uri
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import app.sutoor.reader.data.Book
import app.sutoor.reader.data.Repo
import java.io.File

/**
 * [track-a] #129 Encrypted book vault. A book moved into the vault is encrypted with AES-256-GCM using a key that
 * never leaves the Android Keystore, stored in the app's private storage (invisible to galleries and file managers),
 * hidden from every library list and opened only after unlocking. The original file can be deleted.
 */
object Vault {
    const val SCHEME = "sutoor-vault:"
    private fun dir(c: Context) = File(c.filesDir, "vault").apply { mkdirs() }
    fun file(c: Context, key: String) = File(dir(c), "$key.enc")

    fun isVault(b: Book) = b.uri.startsWith(SCHEME)

    fun read(c: Context, uri: String): ByteArray? {
        val key = uri.removePrefix(SCHEME)
        val f = file(c, key); if (!f.exists()) return null
        return KeyCrypto.decrypt(f.readBytes())
    }

    /** Encrypts a book into the vault and re-links its card; returns false when the file cannot be read. */
    fun add(c: Context, repo: Repo, b: Book, deleteOriginal: Boolean): Boolean = runCatching {
        if (isVault(b)) return true
        val bytes = BookSource.read(c, b.uri) ?: return false
        val f = file(c, b.key); val tmp = File(f.path + ".part")
        tmp.writeBytes(KeyCrypto.encrypt(bytes)); tmp.renameTo(f)
        val original = b.uri
        repo.sql.execSQL("UPDATE books SET uri=?, vault=?, hidden=1 WHERE id=?", arrayOf<Any>(SCHEME + b.key, original, b.id))
        if (deleteOriginal) runCatching {
            val u = Uri.parse(original)
            if (u.scheme == "file") File(u.path!!).delete() else android.provider.DocumentsContract.deleteDocument(c.contentResolver, u)
        }
        purgeWorkingCopies(c)
        repo.refresh(); true
    }.getOrDefault(false)

    /** Decrypts a vault book back to a location the user picked, and makes it a normal book again. */
    fun export(c: Context, repo: Repo, b: Book, target: Uri): Boolean = runCatching {
        val plain = read(c, b.uri) ?: return false
        c.contentResolver.openOutputStream(target, "wt")!!.use { it.write(plain) }
        repo.sql.execSQL("UPDATE books SET uri=?, vault=NULL, hidden=0 WHERE id=?", arrayOf<Any>(target.toString(), b.id))
        file(c, b.key).delete(); repo.refresh(); true
    }.getOrDefault(false)

    fun books(repo: Repo): List<Book> = repo.books.value.filter { isVault(it) }

    /** Reading needs a decrypted working copy (Readium opens files); those copies are wiped on every start. */
    fun purgeWorkingCopies(c: Context) {
        File(c.cacheDir, "virtual").deleteRecursively()
    }
}

/** [track-a] #128 Biometric / device-credential prompt for the app lock and the private shelf. */
object AppLock {
    @Volatile var unlockedAt: Long = 0

    fun available(c: Context): Boolean = BiometricManager.from(c).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS

    fun needsUnlock(s: SettingsA, now: Long = System.currentTimeMillis()): Boolean =
        s.appLock && (unlockedAt == 0L || now - unlockedAt > s.lockAfterSec * 1000L)

    fun prompt(activity: FragmentActivity, title: String, subtitle: String?, onResult: (Boolean) -> Unit) {
        if (!available(activity)) { onResult(true); return } // no screen lock set: nothing to verify against
        val p = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { unlockedAt = System.currentTimeMillis(); onResult(true) }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { onResult(false) }
        })
        p.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(title).apply { subtitle?.let { setSubtitle(it) } }
            .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL).build())
    }
}
