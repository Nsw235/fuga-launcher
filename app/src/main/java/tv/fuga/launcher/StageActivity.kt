package tv.fuga.launcher

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/** Base des écrans FUGA : plein écran, langue choisie, et cotes de maquette 1920 x 1080 mises à l'échelle. */
abstract class StageActivity : Activity() {
    protected var k = 1f
    protected lateinit var root: FrameLayout
    protected val prefs by lazy { Prefs(this) }

    protected val regular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    protected val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    /** Appelée quand la taille de l'écran est connue, ou change. */
    protected abstract fun build()

    override fun attachBaseContext(base: Context) {
        val config = Configuration(base.resources.configuration)
        config.setLocale(Locale.forLanguageTag(Prefs(base).language))
        super.attachBaseContext(base.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        setContentView(root)
        root.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, oR, ob ->
            val w = r - l
            val h = b - t
            if (w > 0 && h > 0 && (w != oR - ol || h != ob - ot)) {
                root.post { k = min(w / 1920f, h / 1080f); build() }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        @Suppress("DEPRECATION")
        if (hasFocus) window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }

    protected fun px(v: Float) = (v * k).roundToInt()

    protected fun ViewGroup.place(v: View, x: Float, y: Float, w: Float, h: Float) {
        addView(v, FrameLayout.LayoutParams(px(w), px(h)).apply { leftMargin = px(x); topMargin = px(y) })
    }

    protected fun image(res: Int) = ImageView(this).apply {
        setImageResource(res)
        scaleType = ImageView.ScaleType.FIT_XY
    }

    protected fun <T : TextView> T.styled(size: Float, face: Typeface, align: Int = Gravity.START): T = apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * k)
        typeface = face
        setTextColor(Color.WHITE)
        gravity = align or Gravity.CENTER_VERTICAL
        includeFontPadding = false
        maxLines = 2
    }

    /** Vue sélectionnable aux flèches et au survol de la souris. */
    protected fun <T : View> focusable(v: T, bg: Drawable = TileDrawable(k)): T = v.apply {
        id = View.generateViewId()
        background = bg
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true
        defaultFocusHighlightEnabled = false
        setOnHoverListener { view, e ->
            if (e.actionMasked == MotionEvent.ACTION_HOVER_ENTER) view.requestFocus()
            false
        }
    }
}
