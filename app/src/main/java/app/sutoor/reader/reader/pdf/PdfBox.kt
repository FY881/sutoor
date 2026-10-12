package app.sutoor.reader.reader.pdf

import android.content.Context
import android.net.Uri
import app.sutoor.reader.reader.b.BDb
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSFloat
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationMarkup
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.io.InputStream

/**
 * PDFBox (Apache-2.0) side of the PDF engine: the embedded text layer with per-glyph boxes (#39 #40 #45), and writing
 * pen strokes back into the file as standard /Ink annotations other PDF apps can read (#41).
 */
object PdfBox {
    @Volatile private var ready = false
    private fun init(c: Context) { if (!ready) synchronized(this) { if (!ready) { PDFBoxResourceLoader.init(c.applicationContext); ready = true } } }

    private fun stream(c: Context, uri: Uri): InputStream? =
        if (uri.scheme == "file" || uri.scheme == null) File(uri.path!!).inputStream() else c.contentResolver.openInputStream(uri)

    /** Glyph collector: one [TextAssembly.Glyph] per text position, in page fractions. */
    private class Collector(val pageW: Float, val pageH: Float) : PDFTextStripper() {
        val glyphs = ArrayList<TextAssembly.Glyph>()
        override fun processTextPosition(text: TextPosition) {
            val u = text.unicode ?: return
            if (u.isBlank()) return
            val x = text.xDirAdj; val yBase = text.yDirAdj
            val w = text.widthDirAdj.coerceAtLeast(0.5f); val h = text.heightDir.coerceAtLeast(text.fontSizeInPt * 0.7f).coerceAtLeast(1f)
            glyphs += TextAssembly.Glyph(u, x / pageW, (yBase - h) / pageH, (x + w) / pageW, (yBase + h * 0.25f) / pageH)
        }
    }

    /**
     * Extracts text layers for [pages] (0-based) and stores them in [BDb] under [bookKey]. Calls [onPage] after each page.
     * Returns the number of pages that had any text.
     */
    fun extract(c: Context, uri: Uri, password: String?, bookKey: String, pages: IntRange, onPage: (Int) -> Unit = {}): Int {
        init(c)
        val db = BDb.get(c)
        var withText = 0
        stream(c, uri)?.use { input ->
            PDDocument.load(input, password ?: "").use { doc ->
                val last = minOf(pages.last, doc.numberOfPages - 1)
                for (p in pages.first..last) {
                    val page = doc.getPage(p)
                    val box = page.cropBox ?: page.mediaBox
                    val rot = page.rotation % 180 != 0
                    val pw = if (rot) box.height else box.width; val ph = if (rot) box.width else box.height
                    val col = Collector(pw, ph).apply { startPage = p + 1; endPage = p + 1 }
                    runCatching { col.getText(doc) }
                    val t = TextAssembly.assemble(p, col.glyphs)
                    if (t.text.isNotBlank()) withText++
                    db.savePageText(bookKey, t)
                    onPage(p)
                }
            }
        }
        return withText
    }

    /** Quick check whether the first pages carry a text layer (digital PDF) or not (scan → offer OCR). */
    fun hasTextLayer(c: Context, uri: Uri, password: String?, samplePages: Int = 3): Boolean = runCatching {
        init(c)
        stream(c, uri)?.use { input ->
            PDDocument.load(input, password ?: "").use { doc ->
                val s = PDFTextStripper().apply { startPage = 1; endPage = minOf(samplePages, doc.numberOfPages) }
                s.getText(doc).count { it.isLetter() } > 20
            }
        } ?: false
    }.getOrDefault(false)

    /**
     * Writes [strokes] (page → list of strokes; stroke points are page fractions x,y,x,y…) into a copy of the file as
     * /Ink annotations with appearance streams, then returns the new file. The caller replaces the original.
     */
    fun writeInk(c: Context, uri: Uri, password: String?, strokes: Map<Int, List<BDb.InkRow>>, out: File): Boolean {
        init(c)
        stream(c, uri)?.use { input ->
            PDDocument.load(input, password ?: "").use { doc ->
                if (doc.isEncrypted) return false // never silently drop a file's protection
                for ((p, list) in strokes) {
                    if (p !in 0 until doc.numberOfPages) continue
                    val page = doc.getPage(p)
                    val box = page.cropBox ?: page.mediaBox
                    for (s in list) {
                        if (s.points.size < 4) continue
                        val xs = FloatArray(s.points.size / 2) { box.lowerLeftX + s.points[it * 2] * box.width }
                        val ys = FloatArray(s.points.size / 2) { box.upperRightY - s.points[it * 2 + 1] * box.height }
                        val pad = s.width
                        val rect = PDRectangle(xs.min() - pad, ys.min() - pad, (xs.max() - xs.min()) + 2 * pad, (ys.max() - ys.min()) + 2 * pad)
                        val ann = PDAnnotationMarkup()
                        ann.cosObject.setName(COSName.SUBTYPE, "Ink")
                        ann.rectangle = rect
                        val r = ((s.color shr 16) and 0xFF) / 255f; val g = ((s.color shr 8) and 0xFF) / 255f; val b = (s.color and 0xFF) / 255f
                        ann.color = PDColor(floatArrayOf(r, g, b), PDDeviceRGB.INSTANCE)
                        ann.contents = "Sutoor"
                        val path = COSArray(); xs.indices.forEach { i -> path.add(COSFloat(xs[i])); path.add(COSFloat(ys[i])) }
                        val ink = COSArray(); ink.add(path)
                        ann.cosObject.setItem(COSName.getPDFName("InkList"), ink)
                        val bs = COSDictionary(); bs.setFloat(COSName.W, s.width); bs.setName(COSName.S, "S")
                        ann.cosObject.setItem(COSName.BS, bs)
                        // appearance stream so every viewer draws the stroke the same way
                        val ap = PDAppearanceStream(doc)
                        ap.bBox = rect
                        ap.resources = PDResources()
                        PDPageContentStream(doc, ap).use { cs ->
                            cs.setStrokingColor(r, g, b)
                            cs.setLineWidth(s.width)
                            cs.setLineCapStyle(1); cs.setLineJoinStyle(1)
                            cs.moveTo(xs[0], ys[0])
                            for (i in 1 until xs.size) cs.lineTo(xs[i], ys[i])
                            cs.stroke()
                        }
                        val apd = PDAppearanceDictionary(); apd.setNormalAppearance(ap)
                        ann.appearance = apd
                        ann.isPrinted = true
                        page.annotations.add(ann)
                    }
                }
                out.parentFile?.mkdirs()
                doc.save(out)
            }
        } ?: return false
        // verify the written file opens before anyone replaces the original
        return runCatching { PDDocument.load(out).use { it.numberOfPages > 0 } }.getOrDefault(false)
    }
}
