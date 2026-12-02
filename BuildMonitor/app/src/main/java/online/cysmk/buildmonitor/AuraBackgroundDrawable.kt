package online.cysmk.buildmonitor

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable

/** Soft multi-color aurora background inspired by modern Gemini-style gradients. */
class AuraBackgroundDrawable : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(canvas: Canvas) {
        val b = bounds
        canvas.drawColor(Color.rgb(7, 10, 23))
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        glow(canvas, w * .18f, h * .08f, w * .78f, intArrayOf(0x553F19A8, 0x22321C9B, Color.TRANSPARENT))
        glow(canvas, w * .92f, h * .36f, w * .64f, intArrayOf(0x333B66FF, 0x223D24A8, Color.TRANSPARENT))
        glow(canvas, w * .42f, h * .96f, w * .72f, intArrayOf(0x443E20A6, 0x22341A91, Color.TRANSPARENT))
        glow(canvas, w * .82f, h * .84f, w * .42f, intArrayOf(0x2232D9FF, Color.TRANSPARENT))
    }
    private fun glow(canvas: Canvas, x: Float, y: Float, radius: Float, colors: IntArray) {
        paint.shader = RadialGradient(x, y, radius, colors, null, Shader.TileMode.CLAMP)
        canvas.drawRect(bounds, paint)
        paint.shader = null
    }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
    override fun getOpacity(): Int = android.graphics.PixelFormat.OPAQUE
}