package app.sutoor.admin.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.google.crypto.tink.subtle.Ed25519Sign
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Owner device identity (device binding). An Ed25519 key pair is generated on first run; the 32-byte private seed
 * is stored only encrypted with a non-exportable AES-256-GCM key in the Android Keystore, so it never leaves this
 * phone (backups are disabled too). The backend registers the public key once at pairing and then accepts only
 * requests signed by it.
 */
class DeviceKey(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("device_key", Context.MODE_PRIVATE)

    val deviceId: String
    val publicKeyB64: String
    private val seed: ByteArray

    init {
        val stored = prefs.getString("seed", null)
        val id = prefs.getString("id", null)
        if (stored != null && id != null) {
            seed = unwrap(stored)
            deviceId = id
        } else {
            val kp = Ed25519Sign.KeyPair.newKeyPair()
            seed = kp.privateKey
            deviceId = "dev_" + b64url(ByteArray(12).also { SecureRandom().nextBytes(it) })
            prefs.edit().putString("seed", wrap(seed)).putString("id", deviceId).apply()
        }
        publicKeyB64 = Base64.encodeToString(Ed25519Sign.KeyPair.newKeyPairFromSeed(seed).publicKey, Base64.NO_WRAP)
    }

    fun sign(message: String): String = Base64.encodeToString(Ed25519Sign(seed).sign(message.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)

    /** Short human-checkable fingerprint of the public key (compare with what the backend shows). */
    val fingerprint: String get() = sha256Hex(publicKeyB64).take(16).chunked(4).joinToString("-").uppercase()

    // -------------------------------------------------------------- keystore wrapping
    private fun wrapKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return g.generateKey()
    }

    private fun wrap(plain: ByteArray): String {
        testWrap?.let { return Base64.encodeToString(it.wrap(plain), Base64.NO_WRAP) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, wrapKey())
        val out = c.iv + c.doFinal(plain)
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun unwrap(s: String): ByteArray {
        val all = Base64.decode(s, Base64.NO_WRAP)
        testWrap?.let { return it.unwrap(all) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, wrapKey(), GCMParameterSpec(128, all, 0, 12))
        return c.doFinal(all, 12, all.size - 12)
    }

    /** Replaces the AndroidKeyStore wrapping in JVM/Robolectric tests only (Robolectric has no AndroidKeyStore). */
    interface Wrapper { fun wrap(b: ByteArray): ByteArray; fun unwrap(b: ByteArray): ByteArray }

    companion object {
        @Volatile var testWrap: Wrapper? = null
        private const val ALIAS = "sutoor_admin_device_wrap"
        fun b64url(b: ByteArray): String = Base64.encodeToString(b, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
        fun sha256Hex(s: String): String = sha256Hex(s.toByteArray(Charsets.UTF_8))
        fun sha256Hex(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    }
}
