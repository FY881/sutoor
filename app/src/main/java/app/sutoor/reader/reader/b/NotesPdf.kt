package app.sutoor.reader.reader.b

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import app.sutoor.reader.data.AnnKind
import java.io.File

/** #88 Notes as a paginated A4 PDF (free), right-to-left for Arabic, rendered with Android's own PdfDocument. */
object NotesPdf {
    private const val W = 595; private const val H = 842; private const val M = 48

    fun write(c: Context, d: NotesExport.Doc, ar: Boolean, out: File) = write(c, d, NotesExport.Labels.of(ar), out)

    fun write(c: Context, d: NotesExport.Doc, l: NotesExport.Labels, out: File) {
        val ar = l.rtl
        val naskh = runCatching { Typeface.createFromAsset(c.assets, "fonts/NotoNaskhArabic.ttf") }.getOrDefault(Typeface.SERIF)
        val cairo = runCatching { Typeface.createFromAsset(c.assets, "fonts/Cairo.ttf") }.getOrDefault(Typeface.SANS_SERIF)
        val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 22f; typeface = Typeface.create(cairo, Typeface.BOLD); color = 0xFF111111.toInt() }
        val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12.5f; typeface = naskh; color = 0xFF1A1A1A.toInt() }
        val ref = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9.5f; typeface = cairo; color = 0xFF777777.toInt() }
        val note = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; typeface = naskh; color = 0xFF33475B.toInt() }
        val bar = Paint()
        val dir = if (ar) TextDirectionHeuristics.FIRSTSTRONG_RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR
        fun lay(t: CharSequence, p: TextPaint, w: Int) = StaticLayout.Builder.obtain(t, 0, t.length, p, w).setAlignment(Layout.Alignment.ALIGN_NORMAL).setTextDirection(dir).setLineSpacing(2f, 1.15f).build()

        val pdf = PdfDocument()
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        fun newPage() {
            page?.let { pdf.finishPage(it) }
            pageNo++
            val pg = pdf.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            page = pg
            y = M.toFloat()
            val f = lay("${d.title} · $pageNo", ref, W - 2 * M)
            pg.canvas.save(); pg.canvas.translate(M.toFloat(), (H - M / 2 - 10).toFloat()); f.draw(pg.canvas); pg.canvas.restore()
        }
        fun block(l: StaticLayout, indent: Float = 0f, barColor: Int? = null, gapAfter: Float = 6f) {
            if (y + l.height > H - M - 16) newPage()
            val cv = page!!.canvas
            barColor?.let { bar.color = it; val x = if (ar) (W - M - 3).toFloat() else M.toFloat(); cv.drawRect(x, y, x + 3f, y + l.height, bar) }
            cv.save(); cv.translate(M + (if (ar) 0f else indent), y); l.draw(cv); cv.restore()
            y += l.height + gapAfter
        }
        newPage()
        block(lay(d.title, title, W - 2 * M), gapAfter = 4f)
        d.author?.let { block(lay(it, ref, W - 2 * M), gapAfter = 18f) }
        d.notes.filter { it.kind != AnnKind.BOOKMARK }.sortedBy { it.progression }.forEach { a ->
            val w = W - 2 * M - 12
            block(lay("«${a.text.orEmpty().trim()}»", body, w), indent = 12f, barColor = a.color, gapAfter = 2f)
            block(lay(NotesExport.ref(a, l) + (a.chapter?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""), ref, w), indent = 12f, gapAfter = 4f)
            a.note?.takeIf { it.isNotBlank() }?.let { block(lay(it.trim(), note, w), indent = 12f, gapAfter = 4f) }
            y += 10f
        }
        page?.let { pdf.finishPage(it) }
        out.parentFile?.mkdirs()
        out.outputStream().use { pdf.writeTo(it) }
        pdf.close()
    }
}
