package app.sutoor.reader.reader.b

import app.sutoor.reader.integration.Gates
import app.sutoor.reader.remote.Flags

import android.content.Context
import android.graphics.Bitmap
import app.sutoor.reader.reader.pdf.TextAssembly
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/**
 * #42 #86 On-device OCR for Arabic + English with Tesseract (Tesseract4Android, Apache-2.0; tessdata_fast models,
 * Apache-2.0, bundled in assets/tessdata so nothing leaves the phone). Produces a positioned text layer.
 */
object Ocr {
    private const val LANGS = "ara+eng"

    /** Copies the bundled models to filesDir/tess/tessdata once and returns the data path (parent of tessdata). */
    private fun dataPath(c: Context): String? {
        val root = File(c.filesDir, "tess"); val dir = File(root, "tessdata")
        for (lang in listOf("ara", "eng")) {
            val f = File(dir, "$lang.traineddata")
            if (f.exists() && f.length() > 0) continue
            dir.mkdirs()
            runCatching { c.assets.open("tessdata/$lang.traineddata").use { i -> f.outputStream().use { o -> i.copyTo(o) } } }.onFailure { f.delete(); return null }
        }
        return root.absolutePath
    }

    fun available(c: Context): Boolean = Gates.on(Flags.OCR) /* [integrator] Track F kill switch */ && runCatching { c.assets.list("tessdata")?.contains("ara.traineddata") == true }.getOrDefault(false)

    /** Recognises [bitmap] and returns a text layer for page [page] (boxes in fractions of the bitmap). */
    fun recognise(c: Context, bitmap: Bitmap, page: Int): PageText? {
        val path = dataPath(c) ?: return null
        val api = TessBaseAPI()
        try {
            if (!api.init(path, LANGS)) return null
            api.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
            api.setImage(bitmap)
            api.getUTF8Text() // runs recognition
            val w = bitmap.width.toFloat(); val h = bitmap.height.toFloat()
            val glyphs = ArrayList<TextAssembly.Glyph>()
            val it = api.resultIterator ?: return null
            it.begin()
            do {
                val word = it.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD)?.trim().orEmpty()
                if (word.isNotEmpty()) {
                    val r = it.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                    glyphs += TextAssembly.Glyph(word, r.left / w, r.top / h, r.right / w, r.bottom / h)
                }
            } while (it.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
            it.delete()
            return TextAssembly.assemble(page, glyphs, "ocr")
        } catch (t: Throwable) {
            return null
        } finally {
            runCatching { api.recycle() }
        }
    }

    /** Plain text (camera quote, #86). */
    fun text(c: Context, bitmap: Bitmap): String? = recognise(c, bitmap, 0)?.text?.trim()?.takeIf { it.isNotEmpty() }
}
