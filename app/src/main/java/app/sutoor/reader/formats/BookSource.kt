package app.sutoor.reader.formats

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * [track-a] Where a book's bytes come from. Besides plain file:// and content:// uris Sutoor has two virtual ones:
 *  - `sutoor-archive:<url-encoded archive uri>!/<entry path>` — a book inside a ZIP/7z archive (#53);
 *  - `sutoor-images:<url-encoded folder uri>` — a folder of images read as one comic (#54).
 */
object BookSource {
    const val ARCHIVE = "sutoor-archive:"
    const val IMAGES = "sutoor-images:"

    fun archiveUri(archive: String, entry: String) = ARCHIVE + URLEncoder.encode(archive, "UTF-8") + "!/" + entry
    fun imagesUri(folder: String) = IMAGES + URLEncoder.encode(folder, "UTF-8")

    /** (archive uri, entry) for an archive uri, else null. */
    fun parseArchive(uri: String): Pair<String, String>? {
        if (!uri.startsWith(ARCHIVE)) return null
        val rest = uri.removePrefix(ARCHIVE); val k = rest.indexOf("!/")
        if (k < 0) return null
        return URLDecoder.decode(rest.substring(0, k), "UTF-8") to rest.substring(k + 2)
    }

    fun parseImages(uri: String): String? = if (uri.startsWith(IMAGES)) URLDecoder.decode(uri.removePrefix(IMAGES), "UTF-8") else null

    fun readPlain(context: Context, uri: String): ByteArray? {
        val u = Uri.parse(uri)
        return if (u.scheme == "file") File(u.path!!).takeIf { it.exists() }?.readBytes()
        else context.contentResolver.openInputStream(u)?.use { it.readBytes() }
    }

    fun read(context: Context, uri: String): ByteArray? {
        if (uri.startsWith(app.sutoor.reader.privacy.Vault.SCHEME)) return app.sutoor.reader.privacy.Vault.read(context, uri) // #129
        parseArchive(uri)?.let { (arc, entry) -> return readPlain(context, arc)?.let { Archives.extractOne(it, entry) } }
        parseImages(uri)?.let { folder -> return Archives.toCbz(imagesIn(context, folder)) }
        return readPlain(context, uri)
    }

    /** Image files directly inside a folder (file path, file:// or SAF tree uri): name → bytes. */
    fun imagesIn(context: Context, folder: String): Map<String, ByteArray> {
        val u = Uri.parse(folder)
        if (u.scheme == null || u.scheme == "file") {
            val dir = File(if (u.scheme == "file") u.path!! else folder)
            return dir.listFiles().orEmpty().filter { it.isFile && Archives.isImageName(it.name) }.associate { it.name to it.readBytes() }
        }
        val doc = DocumentFile.fromTreeUri(context, u) ?: DocumentFile.fromSingleUri(context, u) ?: return emptyMap()
        return doc.listFiles().filter { it.isFile && Archives.isImageName(it.name ?: "") }
            .mapNotNull { f -> context.contentResolver.openInputStream(f.uri)?.use { s -> (f.name ?: "x.jpg") to s.readBytes() } }.toMap()
    }

    /** Minimum number of images for a folder to count as a comic (#54). */
    const val MIN_COMIC_PAGES = 4
}
