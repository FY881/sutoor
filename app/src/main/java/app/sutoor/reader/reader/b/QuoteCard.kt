package app.sutoor.reader.reader.b

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint

/**
 * #85 Quote card maker: renders a shareable square image of a quote with beautiful Arabic type (Amiri / Scheherazade /
 * Noto Naskh, all OFL). Three templates are free, the rest are Sutoor Plus.
 */
object QuoteCard {

    data class Template(val id: String, val nameAr: String, val nameEn: String, val plus: Boolean, val bg: IntArray, val fg: Int, val accent: Int, val font: String, val frame: Boolean = false)

    val templates = listOf(
        Template("paper", "ورق", "Paper", false, intArrayOf(0xFFFAF6EE.toInt(), 0xFFF1E7D3.toInt()), 0xFF2B2622.toInt(), 0xFFB08D57.toInt(), "fonts/Amiri-Regular.ttf"),
        Template("night", "ليل", "Night", false, intArrayOf(0xFF101820.toInt(), 0xFF1E2A36.toInt()), 0xFFF2EBDD.toInt(), 0xFFFFC107.toInt(), "fonts/NotoNaskhArabic.ttf"),
        Template("teal", "سطور", "Sutoor", false, intArrayOf(0xFF0E6B6B.toInt(), 0xFF0A4A55.toInt()), 0xFFFFFFFF.toInt(), 0xFFFFD54F.toInt(), "fonts/ScheherazadeNew-Regular.ttf"),
        Template("sunset", "غروب", "Sunset", true, intArrayOf(0xFFFF8A65.toInt(), 0xFF8E24AA.toInt()), 0xFFFFFFFF.toInt(), 0xFFFFF59D.toInt(), "fonts/Amiri-Bold.ttf"),
        Template("frame", "إطار مخطوط", "Manuscript", true, intArrayOf(0xFFF3E5C8.toInt(), 0xFFE6D2A8.toInt()), 0xFF3E2A14.toInt(), 0xFF8D6E3F.toInt(), "fonts/Amiri-Regular.ttf", frame = true),
        Template("mono", "بسيط", "Minimal", true, intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt()), 0xFF111111.toInt(), 0xFF111111.toInt(), "fonts/Cairo.ttf"),
        Template("rose", "ورد", "Rose", true, intArrayOf(0xFFF8E1E7.toInt(), 0xFFF3C6D3.toInt()), 0xFF4A2730.toInt(), 0xFFC2185B.toInt(), "fonts/ScheherazadeNew-Regular.ttf"),
        Template("ocean", "محيط", "Ocean", true, intArrayOf(0xFF0D47A1.toInt(), 0xFF00838F.toInt()), 0xFFFFFFFF.toInt(), 0xFF80DEEA.toInt(), "fonts/NotoNaskhArabic.ttf"),
    )

    private val faces = HashMap<String, Typeface>()
    private fun face(c: Context, path: String): Typeface = faces.getOrPut(path) { runCatching { Typeface.createFromAsset(c.assets, path) }.getOrDefault(Typeface.SERIF) }

    private fun layout(text: CharSequence, p: TextPaint, w: Int, rtl: Boolean, align: Layout.Alignment = Layout.Alignment.ALIGN_CENTER, spacing: Float = 1.25f): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, p, w).setAlignment(align)
            .setTextDirection(if (rtl) TextDirectionHeuristics.FIRSTSTRONG_RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setLineSpacing(0f, spacing).setIncludePad(false).build()

    /** Renders the card (square, [size] px). Text is shrunk until it fits. */
    fun render(c: Context, t: Template, quote: String, title: String, author: String?, size: Int = 1080): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val bg = Paint().apply { shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), t.bg[0], t.bg[1], Shader.TileMode.CLAMP) }
        cv.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bg)
        val m = size * 0.09f
        if (t.frame) {
            val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = t.accent; strokeWidth = size * 0.006f }
            cv.drawRoundRect(RectF(m * 0.45f, m * 0.45f, size - m * 0.45f, size - m * 0.45f), size * 0.02f, size * 0.02f, fp)
            fp.strokeWidth = size * 0.002f
            cv.drawRoundRect(RectF(m * 0.6f, m * 0.6f, size - m * 0.6f, size - m * 0.6f), size * 0.015f, size * 0.015f, fp)
        }
        val rtl = quote.any { Character.getDirectionality(it) == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC }
        // decorative quotation mark
        val qp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = t.accent; textSize = size * 0.16f; typeface = face(c, "fonts/Amiri-Bold.ttf"); textAlign = Paint.Align.CENTER }
        cv.drawText(if (rtl) "”" else "“", size / 2f, m + size * 0.1f, qp)
        val w = (size - 2 * m).toInt()
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = t.fg; typeface = face(c, t.font) }
        val body = quote.trim().replace(Regex("\\s+"), " ")
        var ts = size * 0.062f
        var lay: StaticLayout
        val maxH = size * 0.56f
        do { tp.textSize = ts; lay = layout(body, tp, w, rtl, spacing = 1.35f); ts *= 0.92f } while (lay.height > maxH && ts > size * 0.022f)
        val top = size * 0.25f + (maxH - lay.height).coerceAtLeast(0f) / 2f
        cv.save(); cv.translate(m, top); lay.draw(cv); cv.restore()
        // separator + source
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.accent; strokeWidth = size * 0.004f }
        val sy = size * 0.84f
        cv.drawLine(size / 2f - size * 0.06f, sy, size / 2f + size * 0.06f, sy, sp)
        val src = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = t.fg; alpha = 210; textSize = size * 0.032f; typeface = face(c, "fonts/Cairo.ttf") }
        val source = listOfNotNull(title.takeIf { it.isNotBlank() }, author?.takeIf { it.isNotBlank() }).joinToString(" — ")
        val sl = layout(source, src, w, rtl, spacing = 1.1f)
        cv.save(); cv.translate(m, sy + size * 0.025f); sl.draw(cv); cv.restore()
        // brand
        val brand = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = t.fg; alpha = 120; textSize = size * 0.024f; typeface = face(c, "fonts/Cairo.ttf"); textAlign = Paint.Align.CENTER }
        cv.drawText("سطور · Sutoor", size / 2f, size - m * (if (t.frame) 0.8f else 0.35f), brand)
        return bmp
    }
}
