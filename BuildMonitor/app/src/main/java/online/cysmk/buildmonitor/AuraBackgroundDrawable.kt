package online.cysmk.buildmonitor

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.SystemClock
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated blue/cyan/violet atmospheric orb background.
 * Slow drifting gradients create a soft, voice-orb-like aura behind the UI.
 */
class AuraBackgroundDrawable : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var startTime = SystemClock.uptimeMillis()
    private var running = false
    private val frame = object : Runnable {
        override fun run() {
            if (!running) return
            invalidateSelf()
            scheduleSelf(this, SystemClock.uptimeMillis() + 40L)
        }
    }

    override fun draw(canvas: Canvas) {
        if (!running) startAnimation()
        val b = bounds
        canvas.drawColor(Color.rgb(5, 9, 22))
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return

        val t = (SystemClock.uptimeMillis() - startTime) / 1000f
        val cx = w * (.50f + .17f * sin(t * .32f))
        val cy = h * (.25f + .12f * cos(t * .27f))
        val radius = w * (.72f + .035f * sin(t * .45f))

        // Broad ambient glow, then layered drifting color lobes.
        glow(canvas, cx, cy, radius, intArrayOf(0x553A70FF, 0x332D48D8, Color.TRANSPARENT))
        glow(canvas, cx + w * .22f * cos(t * .38f), cy + h * .10f * sin(t * .31f),
            w * .52f, intArrayOf(0x5535C9FF, 0x223C8CFF, Color.TRANSPARENT))
        glow(canvas, cx - w * .20f * sin(t * .29f), cy + h * .13f * cos(t * .35f),
            w * .50f, intArrayOf(0x554C38FF, 0x223E2BCE, Color.TRANSPARENT))
        glow(canvas, w * (.82f + .05f * sin(t * .22f)), h * (.78f + .04f * cos(t * .26f)),
            w * .42f, intArrayOf(0x2234DFFF, Color.TRANSPARENT))
    }

    private fun glow(canvas: Canvas, x: Float, y: Float, radius: Float, colors: IntArray) {
        paint.shader = RadialGradient(x, y, radius, colors, null, Shader.TileMode.CLAMP)
        canvas.drawRect(bounds, paint)
        paint.shader = null
    }

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        super.onBoundsChange(bounds)
        invalidateSelf()
    }

    override fun setVisible(visible: Boolean, restart: Boolean): Boolean {
        val changed = super.setVisible(visible, restart)
        if (visible) startAnimation() else stopAnimation()
        return changed
    }

    private fun startAnimation() {
        if (running) return
        running = true
        if (startTime == 0L) startTime = SystemClock.uptimeMillis()
        scheduleSelf(frame, SystemClock.uptimeMillis() + 40L)
    }

    private fun stopAnimation() {
        running = false
        unscheduleSelf(frame)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
    override fun getOpacity(): Int = android.graphics.PixelFormat.OPAQUE
}