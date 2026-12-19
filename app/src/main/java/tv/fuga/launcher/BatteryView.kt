package tv.fuga.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/** Jauge de batterie, dessinée dans un repère de 140 x 48. */
class BatteryView(context: Context) : View(context) {
    var level = 0
        set(value) { field = value; invalidate() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tip = Path().apply { moveTo(133f, 16f); lineTo(139f, 24f); lineTo(133f, 32f); close() }

    override fun onDraw(c: Canvas) {
        c.scale(width / 140f, height / 48f)
        p.style = Paint.Style.FILL
        p.color = 0xFF3C3D40.toInt()
        c.drawRoundRect(1.5f, 1.5f, 131.5f, 46.5f, 6f, 6f, p)
        p.color = Color.WHITE
        c.drawRect(5f, 5f, 5f + 123f * level / 100f, 43f, p)
        p.color = 0xFF77787B.toInt()
        c.drawPath(tip, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        c.drawRoundRect(1.5f, 1.5f, 131.5f, 46.5f, 6f, 6f, p)
    }
}
