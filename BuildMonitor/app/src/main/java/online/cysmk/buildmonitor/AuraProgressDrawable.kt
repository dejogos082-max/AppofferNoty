package online.cysmk.buildmonitor

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.BlurMaskFilter
import android.graphics.drawable.Drawable

/** Horizontal progress track with a soft cyan-violet aura around the active edge. */
class AuraProgressDrawable : Drawable() {
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF222944.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        maskFilter = BlurMaskFilter(18f, BlurMaskFilter.Blur.NORMAL)
    }
    private val rect = RectF()
    override fun draw(canvas: Canvas) {
        val b = bounds
        val h = b.height().toFloat()
        if (h <= 0f || b.width() <= 0) return
        rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        val radius = h / 2f
        canvas.drawRoundRect(rect, radius, radius, track)
        val fraction = level / 10000f
        if (fraction <= 0f) return
        val end = b.left + b.width() * fraction
        rect.right = end
        glow.shader = LinearGradient(b.left.toFloat(), 0f, end, 0f,
            intArrayOf(0xFF7A32FF.toInt(), 0xFFB34DFF.toInt(), 0xFF32E6FF.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, radius, radius, glow)
        fill.shader = LinearGradient(b.left.toFloat(), 0f, end, 0f,
            intArrayOf(0xFF7A32FF.toInt(), 0xFFB34DFF.toInt(), 0xFF32E6FF.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, radius, radius, fill)
        fill.shader = null
        glow.shader = null
    }
    override fun onLevelChange(level: Int): Boolean { invalidateSelf(); return true }
    override fun setAlpha(alpha: Int) { track.alpha = alpha; fill.alpha = alpha; glow.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { track.colorFilter = colorFilter; fill.colorFilter = colorFilter; glow.colorFilter = colorFilter; invalidateSelf() }
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
}