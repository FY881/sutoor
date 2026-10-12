package app.sutoor.reader.privacy

import app.sutoor.reader.library.LibraryStore
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import app.sutoor.reader.data.Book
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * [track-a] #132 Offline mode + #131 network log. Every request Track A makes goes through [NetGuard.open];
 * when offline is on it throws before any socket is opened. Other tracks should call [NetGuard.check] before
 * their own requests (integrator hook) so the switch really cuts everything.
 */
object NetGuard {
    @Volatile var offline: Boolean = false
    /** Called after every request with (host, purpose, bytes) — wired to the net_log table. */
    @Volatile var logger: ((String, String, Long) -> Unit)? = null

    class OfflineException : java.io.IOException("offline mode")

    fun check() { if (offline) throw OfflineException() }

    fun open(url: String, purpose: String, method: String = "GET", timeoutMs: Int = 20_000): HttpURLConnection {
        check()
        val u = URL(url)
        require(u.protocol == "https" || u.protocol == "http") { "unsupported scheme" }
        val c = u.openConnection() as HttpURLConnection
        c.requestMethod = method; c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs * 2
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "Sutoor/1.0 (Android; +offline-first)")
        lastPurpose.set(purpose)
        return c
    }

    private val lastPurpose = ThreadLocal<String>()

    /** Reads a whole response (max [limit] bytes) and logs it. */
    fun fetch(url: String, purpose: String, limit: Int = 64 * 1024 * 1024, headers: Map<String, String> = emptyMap()): ByteArray {
        val c = open(url, purpose)
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        try {
            val code = c.responseCode
            if (code !in 200..299) throw java.io.IOException("HTTP $code")
            val bo = ByteArrayOutputStream()
            c.inputStream.use { s -> val buf = ByteArray(32768); while (true) { val r = s.read(buf); if (r < 0) break; bo.write(buf, 0, r); if (bo.size() > limit) throw java.io.IOException("too large") } }
            log(c.url.host, purpose, bo.size().toLong())
            return bo.toByteArray()
        } finally { c.disconnect() }
    }

    fun log(host: String, purpose: String, bytes: Long) { runCatching { logger?.invoke(host, purpose, bytes) } }
}

/** [track-a] What the library may show right now: private shelf (#128) and kids shelf (#130). */
object PrivacyGate {
    @Volatile var hidden: Set<Long> = emptySet()
    @Volatile var kids: Set<Long> = emptySet()
    /** Private shelf visible (unlocked this session). */
    @Volatile var hiddenUnlocked: Boolean = false
    @Volatile var kidsMode: Boolean = false

    fun visible(b: Book): Boolean = when {
        kidsMode -> b.id in kids
        b.id in hidden -> hiddenUnlocked
        else -> true
    }

    fun reload(store: LibraryStore) { hidden = store.flagged("hidden"); kids = store.flagged("kids") }
}

/** [track-a] PIN hashing for kids mode (#130): PBKDF2-SHA256, random salt, constant-time compare. */
object Pin {
    private const val ITER = 60_000
    fun valid(pin: String) = pin.length in 4..8 && pin.all { it.isDigit() }
    fun hash(pin: String, salt: ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }): String {
        val k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, ITER, 256)).encoded
        return "pbkdf2$" + ITER + "$" + b64(salt) + "$" + b64(k)
    }
    fun verify(pin: String, stored: String): Boolean {
        val p = stored.split('$'); if (p.size != 4 || p[0] != "pbkdf2") return false
        val salt = unb64(p[2]); val iter = p[1].toIntOrNull() ?: return false
        val k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, iter, 256)).encoded
        return MessageDigest.isEqual(k, unb64(p[3]))
    }
}

internal fun b64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
internal fun unb64(s: String): ByteArray = Base64.getDecoder().decode(s)

/**
 * [track-a] End-to-end encryption for backups and sync (#117/#118): AES-256-GCM with a key derived from the user's
 * passphrase (PBKDF2-SHA256, 200k iterations, random salt). Format: "STR1" | salt(16) | iv(12) | ciphertext+tag.
 * Only the user knows the passphrase; the server (Drive/WebDAV) sees opaque bytes.
 */
object E2E {
    private val MAGIC = "STR1".toByteArray()
    private const val ITER = 200_000

    fun key(passphrase: String, salt: ByteArray, iter: Int = ITER): SecretKey =
        SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(passphrase.toCharArray(), salt, iter, 256)).encoded, "AES")

    fun encrypt(plain: ByteArray, passphrase: String, iter: Int = ITER): ByteArray {
        val rnd = SecureRandom(); val salt = ByteArray(16).also { rnd.nextBytes(it) }; val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key(passphrase, salt, iter), GCMParameterSpec(128, iv))
        c.updateAAD(MAGIC)
        return MAGIC + salt + iv + c.doFinal(plain)
    }

    class BadPassphrase : Exception("bad passphrase or corrupted data")

    fun decrypt(data: ByteArray, passphrase: String, iter: Int = ITER): ByteArray {
        if (data.size < 4 + 16 + 12 + 16 || !data.copyOfRange(0, 4).contentEquals(MAGIC)) throw BadPassphrase()
        val salt = data.copyOfRange(4, 20); val iv = data.copyOfRange(20, 32)
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(passphrase, salt, iter), GCMParameterSpec(128, iv))
            c.updateAAD(MAGIC); c.doFinal(data, 32, data.size - 32)
        } catch (e: javax.crypto.AEADBadTagException) { throw BadPassphrase() }
    }

    fun isEncrypted(data: ByteArray) = data.size > 4 && data.copyOfRange(0, 4).contentEquals(MAGIC)
}

/** [track-a] Device-bound AES-GCM key in the Android Keystore (vault files #129, stored secrets). */
object KeyCrypto {
    private const val ALIAS = "sutoor_a_vault"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        return g.generateKey()
    }

    fun encrypt(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key())
        val iv = c.iv
        return byteArrayOf(iv.size.toByte()) + iv + c.doFinal(plain)
    }
    fun decrypt(data: ByteArray): ByteArray {
        val n = data[0].toInt(); val iv = data.copyOfRange(1, 1 + n)
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return c.doFinal(data, 1 + n, data.size - 1 - n)
    }
    fun encryptString(s: String) = b64(encrypt(s.toByteArray()))
    fun decryptString(s: String) = String(decrypt(unb64(s)))
}
