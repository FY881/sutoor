package app.sutoor.reader.reader.b

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import kotlin.math.max

/**
 * #30 Paper-curl page turn (Sutoor Plus): a snapshot of the old page is folded away from the outer edge, showing the
 * page behind it, with the turned flap mirrored on top and soft shadows along the fold. Pure Canvas (works on every
 * Android version; no AGSL needed), placed over the reader for the ~380 ms the animation lasts.
 */
@SuppressLint("ViewConstructor")
class CurlOverlay private constructor(context: Context, private val page: Bitmap, private val fromRight: Boolean) : View(context) {
    private var t = 0f
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val flip = Matrix()
    private val dst = android.graphics.RectF()

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        dst.set(0f, 0f, w, h)
        // fold line: a slanted line moving from the outer edge across the page
        val x = if (fromRight) w * (1f - t * 1.15f) else w * t * 1.15f
        val slant = h * 0.18f * (1f - t)
        // 1) the part of the old page not yet turned
        clip.reset()
        if (fromRight) { clip.moveTo(0f, 0f); clip.lineTo(x + slant, 0f); clip.lineTo(x - slant, h); clip.lineTo(0f, h) }
        else { clip.moveTo(w, 0f); clip.lineTo(x - slant, 0f); clip.lineTo(x + slant, h); clip.lineTo(w, h) }
        clip.close()
        c.save(); c.clipPath(clip); c.drawBitmap(page, null, dst, paint); c.restore()
        // 2) the flap: mirrored strip of the page on the other side of the fold, lighter like the back of paper
        val flapW = max(0f, if (fromRight) (w - x) * 0.5f else x * 0.5f)
        if (flapW > 1f) {
            clip.reset()
            if (fromRight) { clip.moveTo(x + slant, 0f); clip.lineTo(x + slant - flapW, 0f); clip.lineTo(x - slant - flapW, h); clip.lineTo(x - slant, h) }
            else { clip.moveTo(x - slant, 0f); clip.lineTo(x - slant + flapW, 0f); clip.lineTo(x + slant + flapW, h); clip.lineTo(x + slant, h) }
            clip.close()
            c.save(); c.clipPath(clip)
            flip.reset(); flip.setScale(-1f, 1f); flip.postTranslate(2 * x, 0f)
            c.concat(flip)
            paint.alpha = 90; c.drawBitmap(page, null, dst, paint); paint.alpha = 255
            c.restore()
            c.save(); c.clipPath(clip)
            shade.shader = LinearGradient(x, 0f, if (fromRight) x - flapW else x + flapW, 0f, 0x55FFFFFF, 0x22000000, Shader.TileMode.CLAMP)
            c.drawPaint(shade); c.restore()
        }
        // 3) shadow cast on the revealed page
        val sw = w * 0.06f * (1f - t * 0.5f)
        shade.shader = LinearGradient(x, 0f, if (fromRight) x + sw else x - sw, 0f, 0x44000000, 0x00000000, Shader.TileMode.CLAMP)
        c.save()
        clip.reset()
        if (fromRight) { clip.moveTo(x + slant, 0f); clip.lineTo(w, 0f); clip.lineTo(w, h); clip.lineTo(x - slant, h) }
        else { clip.moveTo(0f, 0f); clip.lineTo(x - slant, 0f); clip.lineTo(x + slant, h); clip.lineTo(0f, h) }
        clip.close(); c.clipPath(clip); c.drawPaint(shade); c.restore()
    }

    companion object {
        /** Plays the curl over [target]; [forward] = the page turns away from the right edge (LTR next / RTL previous). */
        fun play(activity: Activity, target: View, snapshot: Bitmap, forward: Boolean) {
            // perf-reading-2026-12: a full-screen ARGB snapshot + per-frame path clipping drops frames on low-tier
            // devices (3 GB tablets); there the page simply turns without the curl. The snapshot itself is taken at
            // the view's full pixel size and drawn 1:1 with bitmap filtering, so the curl is never a blurry copy.
            if (!app.sutoor.reader.ui.glass.GlassEffects.of(activity).curl) { snapshot.recycle(); return }
            val root = activity.window.decorView as? ViewGroup ?: run { snapshot.recycle(); return }
            val loc = IntArray(2); target.getLocationInWindow(loc)
            val v = CurlOverlay(activity, snapshot, fromRight = forward)
            root.addView(v, ViewGroup.LayoutParams(target.width, target.height))
            v.translationX = loc[0].toFloat(); v.translationY = loc[1].toFloat()
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 380; interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener { v.t = it.animatedValue as Float; v.invalidate() }
                addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) { root.removeView(v); snapshot.recycle() } })
                start()
            }
        }
    }
}
