package app.sutoor.reader

import app.sutoor.reader.modes.ModeController // [track-e]
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import app.sutoor.reader.convert.Converters
import app.sutoor.reader.convert.EpubWriter
import app.sutoor.reader.convert.SourceFormat
import app.sutoor.reader.data.Book
import app.sutoor.reader.data.BookFormat
import app.sutoor.reader.data.Library
import app.sutoor.reader.data.Prefs
import app.sutoor.reader.data.Repo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.readium.adapter.pdfium.document.PdfiumDocumentFactory
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.cover
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.toAbsoluteUrl
import org.readium.r2.shared.util.toUrl
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import java.io.File

class SutoorApp : Application() {
    lateinit var prefs: Prefs; private set
    lateinit var repo: Repo; private set
    lateinit var library: Library; private set
    /** Lazy: Readium/PDFium natives load only when a book is opened (keeps JVM/Robolectric tests light). */
    val opener: BookOpener by lazy { BookOpener(this) }
    /** App-wide scope for work that must outlive a screen (library scans). */
    val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main)
    fun rescan() = scope.launch { library.scan() }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        repo = Repo(this)
        library = Library(this, repo, prefs)
        ModeController.init(this) // [track-e] restores active modes + their theme
    }
}

val Context.app: SutoorApp get() = applicationContext as SutoorApp

/** Opens any supported book as a Readium [Publication], converting text formats to EPUB first. */
class BookOpener(private val context: Context) {
    private val http = DefaultHttpClient()
    private val assets = AssetRetriever(context.contentResolver, http)
    private val opener = PublicationOpener(
        publicationParser = DefaultPublicationParser(context, assetRetriever = assets, httpClient = http, pdfFactory = PdfiumDocumentFactory(context)),
    )

    class OpenError(msg: String) : Exception(msg)

    suspend fun open(book: Book): Publication = withContext(Dispatchers.IO) {
        if (book.format !in BookFormat.readable) throw OpenError("unsupported")
        val url: AbsoluteUrl = when (book.format) {
            BookFormat.EPUB, BookFormat.PDF, BookFormat.CBZ -> Uri.parse(book.uri).let { u ->
                if (u.scheme == "file") File(u.path!!).toUrl(isDirectory = false) else u.toAbsoluteUrl() ?: throw OpenError("bad uri")
            }
            else -> converted(book).toUrl(isDirectory = false)
        }
        val asset = assets.retrieve(url).getOrElse { throw OpenError(it.message) }
        val pub = opener.open(asset, allowUserInteraction = false).getOrElse { throw OpenError(it.message) }
        pub
    }

    /** Converted EPUB cache: filesDir/converted/<content key>.epub, rebuilt when converter version changes. */
    private fun converted(book: Book): File {
        val out = File(context.filesDir, "converted/${book.key}-v$CONVERTER_VERSION.epub")
        if (out.exists() && out.length() > 0) return out
        val bytes = context.contentResolver.openInputStream(Uri.parse(book.uri))?.use { it.readBytes() } ?: throw OpenError("cannot read")
        val fmt = SourceFormat.of(book.fileName) ?: when (book.format) {
            BookFormat.TXT -> SourceFormat.TXT; BookFormat.MD -> SourceFormat.MARKDOWN; BookFormat.HTML -> SourceFormat.HTML
            BookFormat.FB2 -> SourceFormat.FB2; BookFormat.DOCX -> SourceFormat.DOCX; BookFormat.ODT -> SourceFormat.ODT
            else -> throw OpenError("unsupported")
        }
        val content = Converters.convert(fmt, bytes, book.fileName)
        EpubWriter.write(content, out)
        return out
    }

    suspend fun saveCover(pub: Publication, bookId: Long): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = pub.cover() ?: return@runCatching null
            val scale = 600f / maxOf(bmp.width, bmp.height)
            val small = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
            val f = File(context.filesDir, "covers/$bookId.jpg"); f.parentFile?.mkdirs()
            f.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            f.absolutePath
        }.getOrNull()
    }

    companion object { const val CONVERTER_VERSION = 1 }
}
