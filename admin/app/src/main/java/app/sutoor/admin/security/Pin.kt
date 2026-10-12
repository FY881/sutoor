package app.sutoor.admin.security

import android.content.Context
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** PIN fallback for the app lock: PBKDF2-SHA256 (120k rounds, random salt), with growing lockout after 5 misses. */
class Pin(ctx: Context) {
    private val p = ctx.getSharedPreferences("pin", Context.MODE_PRIVATE)

    val isSet: Boolean get() = p.contains("hash")

    fun set(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        p.edit().putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP)).putString("hash", hash(pin, salt)).putInt("fails", 0).putLong("until", 0).apply()
    }

    /** Milliseconds the keypad stays locked after too many wrong PINs (0 = usable now). */
    fun lockedFor(now: Long = System.currentTimeMillis()): Long = (p.getLong("until", 0) - now).coerceAtLeast(0)

    fun check(pin: String, now: Long = System.currentTimeMillis()): Boolean {
        if (lockedFor(now) > 0 || !isSet) return false
        val salt = Base64.decode(p.getString("salt", "")!!, Base64.NO_WRAP)
        val ok = constantEq(hash(pin, salt), p.getString("hash", "")!!)
        if (ok) { p.edit().putInt("fails", 0).apply(); return true }
        val fails = p.getInt("fails", 0) + 1
        val e = p.edit().putInt("fails", fails)
        if (fails >= 5) e.putLong("until", now + 30_000L * (1L shl (fails - 5).coerceAtMost(6)))
        e.apply()
        return false
    }

    private fun hash(pin: String, salt: ByteArray): String {
        val f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val k = f.generateSecret(PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)).encoded
        return Base64.encodeToString(k, Base64.NO_WRAP)
    }

    private fun constantEq(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var r = 0
        for (i in a.indices) r = r or (a[i].code xor b[i].code)
        return r == 0
    }
}
