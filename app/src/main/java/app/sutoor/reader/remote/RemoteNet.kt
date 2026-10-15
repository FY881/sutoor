package app.sutoor.reader.remote

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/**
 * Every backend request of the reader goes through here, and here through Track A's NetGuard (privacy/Privacy.kt)
 * so the "full offline mode" switch (#132) cuts the backend too. Called directly (it used to be looked up by reflection
 * while the tracks lived on separate branches; that lookup silently fell back to a raw connection once R8 renamed
 * NetGuard in the minified release, bypassing offline mode).
 */
object RemoteNet {
    /** Tests / integrator can replace the opener (e.g. `{ url, purpose, method -> NetGuard.open(url, purpose, method) }`). */
    @Volatile var opener: ((url: String, purpose: String, method: String) -> HttpURLConnection)? = null

    class Offline : IOException("offline mode")

    fun open(url: String, purpose: String, method: String): HttpURLConnection {
        opener?.let { return it(url, purpose, method) }
        if (app.sutoor.reader.privacy.NetGuard.offline) throw Offline()
        if (URL(url).protocol != "https") throw IOException("https only")
        return app.sutoor.reader.privacy.NetGuard.open(url, purpose, method, 15_000)
    }

    /** Returns (status, body). Never throws for HTTP errors; throws IOException for network/offline. */
    fun request(url: String, purpose: String, method: String = "GET", json: String? = null, headers: Map<String, String> = emptyMap(), limit: Int = 512 * 1024): Pair<Int, String> {
        val c = open(url, purpose, method)
        try {
            c.requestMethod = method
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (json != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val stream = (if (code < 400) c.inputStream else c.errorStream) ?: return code to ""
            val out = ByteArrayOutputStream()
            stream.use { s -> val buf = ByteArray(8192); var total = 0; while (true) { val n = s.read(buf); if (n < 0) break; total += n; if (total > limit) throw IOException("too large"); out.write(buf, 0, n) } }
            return code to out.toString("UTF-8")
        } finally { c.disconnect() }
    }

    fun sha256Hex(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    /**
     * Ed25519 verification with the platform provider (Android 13+ / JDK 15+). Returns null when the platform has no
     * Ed25519 (older Android): the caller then relies on the per-file sha256 that is always checked.
     */
    fun verifyEd25519(publicKeyRaw: ByteArray, message: ByteArray, sig: ByteArray): Boolean? {
        if (publicKeyRaw.size != 32 || sig.size != 64) return false
        return try {
            val spki = byteArrayOf(0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00) + publicKeyRaw
            val key = KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(spki))
            Signature.getInstance("Ed25519").run { initVerify(key); update(message); verify(sig) }
        } catch (e: java.security.NoSuchAlgorithmException) { null } catch (e: Exception) { false }
    }
}
