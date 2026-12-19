package tv.fuga.launcher

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable

/** Fond d'une tuile : anthracite au repos, contour blanc et halo quand elle est sélectionnée. */
class TileDrawable(private val k: Float) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val focusFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE }
    private var focused = false

    override fun isStateful() = true

    override fun onStateChange(state: IntArray): Boolean {
        val now = state.contains(android.R.attr.state_focused)
        if (now == focused) return false
        focused = now
        invalidateSelf()
        return true
    }

    override fun onBoundsChange(b: Rect) {
        if (b.isEmpty) return
        val l = b.left.toFloat(); val t = b.top.toFloat()
        val w = b.width().toFloat(); val h = b.height().toFloat()
        fill.shader = LinearGradient(
            l + w * .3f, t, l + w * .7f, t + h,
            Color.argb(237, 19, 20, 22), Color.argb(230, 7, 8, 10), Shader.TileMode.CLAMP
        )
        focusFill.shader = RadialGradient(
            l + w / 2, t + h / 2, w * .62f,
            intArrayOf(0xFF24262B.toInt(), 0xFF24262B.toInt(), 0xFF45474D.toInt()),
            floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP
        )
        border.shader = LinearGradient(
            0f, t, 0f, t + h, 0xFF47484B.toInt(), 0xFF1F2023.toInt(), Shader.TileMode.CLAMP
        )
    }

    private fun ring(c: Canvas, p: Paint, inset: Float, width: Float) {
        val b = bounds
        val r = (9f * k - inset).coerceAtLeast(2f * k)
        p.strokeWidth = width
        c.drawRoundRect(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset, r, r, p)
    }

    override fun draw(c: Canvas) {
        val b = bounds
        val r = 9f * k
        c.drawRoundRect(
            b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(),
            r, r, if (focused) focusFill else fill
        )
        if (!focused) {
            ring(c, border, k, 2f * k)
            return
        }
        for (i in 0 until 12) {
            val f = 1f - i / 12f
            glow.alpha = (70 * f * f).toInt()
            ring(c, glow, (5f + i * 2f) * k, 2.2f * k)
        }
        glow.alpha = 255
        ring(c, glow, 2f * k, 4f * k)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
