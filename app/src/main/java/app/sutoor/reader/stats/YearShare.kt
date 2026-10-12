package app.sutoor.reader.stats

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import app.sutoor.reader.R
import java.io.File

/** #111 "My year in books" share image (1080×1350), drawn with the framework canvas, shared through FileProvider. */
object YearShare {
    fun share(a: Activity, y: YearSummary, hijri: Boolean) = runCatching {
        val bmp = render(a, y, hijri)
        val dir = File(a.filesDir, "share").apply { mkdirs() }
        val f = File(dir, "sutoor-year-${y.year}.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(a, a.packageName + ".files", f)
        a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), a.getString(R.string.d_share)))
    }

    fun render(a: Activity, y: YearSummary, hijri: Boolean): Bitmap {
        val w = 1080; val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val bg = Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), 0xFF0E3B40.toInt(), 0xFF071F22.toInt(), Shader.TileMode.CLAMP) }
        cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        val glow = Paint().apply { color = 0x2600E5C8; isAntiAlias = true }
        cv.drawCircle(w * 0.85f, h * 0.12f, 360f, glow); cv.drawCircle(w * 0.1f, h * 0.9f, 300f, glow)
        val rtl = a.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
        val align = if (rtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
        fun text(s: String, size: Float, color: Int, bold: Boolean, top: Float, alignment: Layout.Alignment = align): Float {
            val p = TextPaint().apply { isAntiAlias = true; textSize = size; this.color = color; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
            val l = StaticLayout.Builder.obtain(s, 0, s.length, p, w - 220).setTextDirection(android.text.TextDirectionHeuristics.LTR).setAlignment(alignment).build()
            cv.save(); cv.translate(110f, top); l.draw(cv); cv.restore(); return top + l.height
        }
        var top = text(a.getString(R.string.d_year_card), 54f, 0xCCFFFFFF.toInt(), false, 110f)
        top = text(if (hijri) "${y.year} هـ" else "${y.year}", 150f, 0xFFFFFFFF.toInt(), true, top + 10f)
        val items = listOf(
            "${y.minutes}" to a.getString(R.string.d_year_minutes), "${y.pages}" to a.getString(R.string.d_year_pages),
            "${y.booksFinished}" to a.getString(R.string.d_year_books), "${y.activeDays}" to a.getString(R.string.d_year_days),
            "${y.bestStreak}" to a.getString(R.string.d_year_streak),
        )
        var t = top + 70f
        val card = Paint().apply { color = 0x1FFFFFFF; isAntiAlias = true }
        items.forEach { (v, l) ->
            cv.drawRoundRect(RectF(60f, t, w - 60f, t + 150f), 40f, 40f, card)
            text(v, 74f, 0xFF5EEAD4.toInt(), true, t + 30f)
            text(l, 40f, 0xCCFFFFFF.toInt(), false, t + 50f, if (rtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE)
            t += 175f
        }
        text("سطور · Sutoor", 38f, 0x99FFFFFF.toInt(), false, h - 110f, Layout.Alignment.ALIGN_CENTER)
        return bmp
    }
}
