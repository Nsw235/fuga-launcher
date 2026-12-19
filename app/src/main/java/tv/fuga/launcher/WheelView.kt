package tv.fuga.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.View

/** Disque de la roulette, dessiné une fois puis tourné par la vue. Repère de 620 x 620. */
class WheelView(context: Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
        textSize = 24f
    }

    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    override fun onDraw(c: Canvas) {
        c.scale(width / 620f, height / 620f)
        c.translate(310f, 310f)
        fun disc(r: Float, color: Int) { p.style = Paint.Style.FILL; p.color = color; c.drawCircle(0f, 0f, r, p) }
        disc(306f, 0xFF2B2D31.toInt())
        disc(296f, 0xFF0C0D0F.toInt())
        val step = 360f / 37
        Roulette.WHEEL.forEachIndexed { i, n ->
            val start = i * step - step / 2 - 90
            p.style = Paint.Style.FILL
            p.color = cellColor(n)
            c.drawArc(-280f, -280f, 280f, 280f, start, step, true, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2f
            p.color = 0xFF5B5E64.toInt()
            c.drawArc(-280f, -280f, 280f, 280f, start, step, true, p)
            c.save()
            c.rotate(i * step)
            p.style = Paint.Style.FILL
            p.color = Color.WHITE
            c.drawText(n.toString(), 0f, -244f, p)
            c.restore()
        }
        disc(190f, 0xFF1C1E22.toInt())
        disc(184f, 0xFF101114.toInt())
        p.color = 0xFF3D4046.toInt()
        repeat(8) { c.rotate(45f); c.drawRect(-5f, -150f, 5f, -40f, p) }
        disc(52f, 0xFF8F939B.toInt())
        disc(40f, 0xFFE9EAEC.toInt())
    }

    companion object {
        fun cellColor(n: Int) = when {
            n == 0 -> 0xFF16703C.toInt()
            Roulette.isRed(n) -> 0xFFA3202A.toInt()
            else -> 0xFF17191C.toInt()
        }
    }
}

/** Repère fixe et bille, au-dessus du disque. */
class WheelMarker(context: Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val tip = Path().apply { moveTo(296f, 1f); lineTo(324f, 1f); lineTo(310f, 26f); close() }

    override fun onDraw(c: Canvas) {
        c.scale(width / 620f, height / 620f)
        c.drawPath(tip, p)
        c.drawCircle(310f, 98f, 11f, p)
    }
}
