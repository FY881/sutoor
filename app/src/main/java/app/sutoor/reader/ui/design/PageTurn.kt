package app.sutoor.reader.ui.design

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.BitmapShader
import android.graphics.Shader
import android.os.Build
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import androidx.core.view.drawToBitmap

/** §3.4 / #30 page-turn styles. */
enum class PageTurnStyle(val id: String) {
    SLIDE("slide"), FADE("fade"), CURL("curl"), NONE("none");
    companion object { fun of(id: String) = entries.firstOrNull { it.id == id } ?: SLIDE }
}

object PageTurnRules {
    /**
     * Effective style (pure → unit-tested):
     *  - continuous scroll never animates page turns;
     *  - Quran-respect mode and reduce-motion → none / fade (reduce motion = 90 ms fade, §3.2);
     *  - curl needs Android 13+ (AGSL), the experimental flag and Plus — otherwise falls back to slide.
     */
    fun effective(chosen: PageTurnStyle, sdk: Int, scrolling: Boolean, reducedMotion: Boolean, quranMode: Boolean,
                  curlFlag: Boolean, plus: Boolean): PageTurnStyle = when {
        scrolling -> PageTurnStyle.NONE
        quranMode -> PageTurnStyle.NONE
        chosen == PageTurnStyle.NONE -> PageTurnStyle.NONE
        reducedMotion -> PageTurnStyle.FADE
        chosen == PageTurnStyle.CURL && (sdk < 33 || !curlFlag || !plus) -> PageTurnStyle.SLIDE
        else -> chosen
    }

    /** Arabic/Hebrew/Persian books curl from the LEFT edge (a real Arabic book), Latin ones from the right. */
    fun curlFromLeft(bookRtl: Boolean) = bookRtl

    /** Readium's own slide animation is only on when the style is SLIDE. */
    fun readiumAnimated(effective: PageTurnStyle) = effective == PageTurnStyle.SLIDE

    fun fadeMillis(reduced: Boolean) = if (reduced) Motion.REDUCED_FADE else Motion.PAGE_FADE
}

/**
 * Fade & curl transitions for the reader: snapshot the page before a tap/key turn, lay it over the navigator,
 * then fade it out (180 ms) — or, for curl, peel it away with an AGSL shader — once the new page is in place.
 * Readium keeps doing the actual navigation; this is only a visual layer, so it can never lose the reading position.
 */
class PageTurnOverlay(context: Context) : View(context) {
    private var snapshot: Bitmap? = null
    private var progress = 0f
    private var curl = false
    private var fromLeft = false
    private var animator: ValueAnimator? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var shaderPaint: Paint? = null

    init { isClickable = false; isFocusable = false; visibility = GONE }

    /** Call right before the navigator turns the page. */
    fun capture(page: View, style: PageTurnStyle, bookRtl: Boolean) {
        if (style != PageTurnStyle.FADE && style != PageTurnStyle.CURL) return
        if (page.width <= 0 || page.height <= 0) return
        animator?.cancel()
        snapshot = runCatching { page.drawToBitmap(Bitmap.Config.ARGB_8888) }.getOrNull() ?: return
        curl = style == PageTurnStyle.CURL && Build.VERSION.SDK_INT >= 33
        fromLeft = PageTurnRules.curlFromLeft(bookRtl)
        shaderPaint = null
        progress = 0f
        alpha = 1f
        visibility = VISIBLE
        invalidate()
    }

    /** Call when the navigator reports the new location. */
    fun release(reduced: Boolean) {
        if (snapshot == null) return
        animator?.cancel()
        val dur = if (curl && !reduced) Motion.LONG.toLong() else PageTurnRules.fadeMillis(reduced).toLong()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = dur
            interpolator = DecelerateInterpolator()
            addUpdateListener { progress = it.animatedValue as Float; if (!curl || reduced) alpha = 1f - progress; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) { clear() }
                override fun onAnimationCancel(animation: Animator) { clear() }
            })
            start()
        }
    }

    private fun clear() { visibility = GONE; snapshot?.recycle(); snapshot = null; shaderPaint = null }

    override fun onDraw(canvas: Canvas) {
        val bmp = snapshot ?: return
        if (curl && Build.VERSION.SDK_INT >= 33) drawCurl(canvas, bmp) else canvas.drawBitmap(bmp, 0f, 0f, paint)
    }

    @RequiresApi(33)
    private fun drawCurl(canvas: Canvas, bmp: Bitmap) {
        val p = shaderPaint ?: Paint().also { sp ->
            val sh = RuntimeShader(PageCurlShader.AGSL)
            sh.setInputShader("page", BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP))
            sp.shader = sh
            shaderPaint = sp
        }
        val sh = p.shader as RuntimeShader
        sh.setFloatUniform("size", width.toFloat(), height.toFloat())
        sh.setFloatUniform("progress", progress)
        sh.setFloatUniform("fromLeft", if (fromLeft) 1f else 0f)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
    }

    companion object {
        /** Adds the overlay above [container] inside [root] (a FrameLayout), returns it. */
        fun install(root: FrameLayout, aboveIndex: Int): PageTurnOverlay {
            val o = PageTurnOverlay(root.context)
            root.addView(o, aboveIndex, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            return o
        }
    }
}

/**
 * Page curl (experimental, Android 13+). A cylinder of radius r rolls across the page from the turning edge:
 * pixels past the fold are hidden, pixels on the cylinder are remapped (the page bends), the back of the sheet is drawn
 * slightly translucent and paper-tinted, and a soft shadow falls on the page underneath (transparent here, so the
 * real new page shows through). Original shader written for Sutoor.
 */
object PageCurlShader {
    const val AGSL = """
uniform shader page;
uniform float2 size;
uniform float progress;
uniform float fromLeft;

half4 main(float2 xy) {
    float w = size.x;
    // work in "distance from the spine" space (the spine is the edge opposite the one that lifts)
    float x = fromLeft > 0.5 ? (w - xy.x) : xy.x;
    float r = w * 0.08;
    float fold = mix(w * 1.05, -r * 2.0, progress);   // fold line travels from the edge across the page
    float d = x - fold;                                // > 0: beyond the fold (curled part), < 0: flat part still visible
    if (d < 0.0) {
        // flat part of the old page; darken slightly near the fold (shadow of the lifted sheet)
        float shade = clamp(1.0 + d / (r * 3.0), 0.0, 1.0);
        half4 c = page.eval(xy);
        return half4(c.rgb * (1.0 - 0.18 * shade), c.a);
    }
    if (d < r) {
        // on the cylinder: map back to the page coordinate that wraps here
        float theta = asin(clamp(d / r, 0.0, 1.0));
        float arc = fold + theta * r;
        float srcX = fromLeft > 0.5 ? (w - arc) : arc;
        half4 c = page.eval(float2(srcX, xy.y));
        float light = 0.75 + 0.25 * cos(theta);
        return half4(c.rgb * light, c.a);
    }
    if (d < r * 3.14159) {
        // the back of the sheet, folded over: mirrored, paper-tinted and a little translucent
        float back = fold + 3.14159 * r - (d - r);
        float srcX = fromLeft > 0.5 ? (w - back) : back;
        if (srcX < 0.0 || srcX > w) return half4(0.0);
        half4 c = page.eval(float2(srcX, xy.y));
        half3 paper = half3(0.96, 0.94, 0.90);
        return half4(mix(c.rgb, paper, 0.78) * 0.92, 0.94);
    }
    // uncovered: transparent — the new page (already underneath) shows, with a soft shadow next to the curl
    float sh = clamp(1.0 - (d - r * 3.14159) / (r * 1.5), 0.0, 1.0);
    return half4(0.0, 0.0, 0.0, 0.22 * sh);
}
"""
}
