package app.sutoor.reader.library

import app.sutoor.reader.data.Book
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * [track-a] #13 Share a reading list as a file or QR code — no accounts, no servers. A small JSON document with the
 * books' content keys (so the receiver's copies are recognised whatever their file names) plus title/author for the
 * books they do not have, signed with ECDSA P-256 so any change in transit is detected.
 */
object ReadingList {
    const val EXT = "sutoorlist"
    const val QR_PREFIX = "SUTOORLIST:"

    data class Item(val key: String, val title: String, val author: String?)
    data class ListDoc(val name: String, val createdAt: Long, val items: List<Item>, val publicKey: String?, val signature: String?)
    data class Verified(val doc: ListDoc, val valid: Boolean)

    fun canonical(name: String, createdAt: Long, items: List<Item>): String =
        MiniJson.write(mapOf("v" to 1, "name" to name, "at" to createdAt, "books" to items.map { mapOf("k" to it.key, "t" to it.title, "a" to it.author) }))

    fun export(name: String, books: List<Book>, keys: KeyPair, now: Long = System.currentTimeMillis(), maxTitle: Int = 120): String {
        val items = books.map { Item(it.key, it.title.take(maxTitle), it.author?.take(80)) }
        val body = canonical(name.take(80), now, items)
        val sig = Signature.getInstance("SHA256withECDSA").apply { initSign(keys.private); update(body.toByteArray()) }.sign()
        return MiniJson.write(mapOf("list" to body, "pub" to Base64.getEncoder().encodeToString(keys.public.encoded), "sig" to Base64.getEncoder().encodeToString(sig)))
    }

    /** Parses and verifies a list (file content or QR text). */
    fun parse(text: String): Verified {
        val t = text.trim().removePrefix(QR_PREFIX)
        val outer = MiniJson.obj(t)
        val body = outer.str("list") ?: throw IllegalArgumentException("not a reading list")
        val m = MiniJson.obj(body)
        val items = m.maps("books").mapNotNull { b -> Item(b.str("k") ?: return@mapNotNull null, b.str("t") ?: "", b.str("a")) }
        val doc = ListDoc(m.str("name") ?: "", m.long("at") ?: 0, items, outer.str("pub"), outer.str("sig"))
        val valid = runCatching {
            val pub: PublicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(doc.publicKey)))
            Signature.getInstance("SHA256withECDSA").apply { initVerify(pub); update(body.toByteArray()) }.verify(Base64.getDecoder().decode(doc.signature))
        }.getOrDefault(false)
        return Verified(doc, valid)
    }

    /** Library books matching list items (by content key), and the items missing from this library. */
    fun match(doc: ListDoc, books: List<Book>): Pair<List<Book>, List<Item>> {
        val byKey = books.filter { !it.inTrash }.associateBy { it.key }
        val found = doc.items.mapNotNull { byKey[it.key] }
        val missing = doc.items.filter { it.key !in byKey }
        return found to missing
    }

    /** Fits a list into one QR code (~2.3 KB of text), dropping authors then shortening titles if needed. */
    fun forQr(name: String, books: List<Book>, keys: KeyPair): String? {
        for ((n, title) in listOf(books.size to 120, books.size to 40, minOf(books.size, 40) to 24, minOf(books.size, 25) to 16)) {
            val s = QR_PREFIX + export(name, books.take(n), keys, maxTitle = title)
            if (s.toByteArray().size <= 2300) return s
        }
        return null
    }

    fun newKeyPair(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    /** Device signing key kept in the Android Keystore (generated once). */
    fun deviceKeys(): KeyPair {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "sutoor_a_lists"
        if (!ks.containsAlias(alias)) {
            val g = KeyPairGenerator.getInstance("EC", "AndroidKeyStore")
            g.initialize(android.security.keystore.KeyGenParameterSpec.Builder(alias, android.security.keystore.KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1")).setDigests(android.security.keystore.KeyProperties.DIGEST_SHA256).build())
            g.generateKeyPair()
        }
        val e = ks.getEntry(alias, null) as KeyStore.PrivateKeyEntry
        return KeyPair(e.certificate.publicKey, e.privateKey as PrivateKey)
    }
}
