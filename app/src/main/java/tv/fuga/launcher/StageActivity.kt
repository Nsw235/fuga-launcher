package tv.fuga.launcher

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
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

    /** Réduit un texte trop long pour sa case : certaines langues sont plus bavardes que le français. */
    protected fun TextView.fit(lines: Int = 1) {
        val size = textSize.roundToInt()
        maxLines = lines
        setAutoSizeTextTypeUniformWithConfiguration((size * .6f).roundToInt().coerceAtLeast(1), size.coerceAtLeast(2), 1, TypedValue.COMPLEX_UNIT_PX)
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

    protected fun buttonBackground() = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFF2B2D36.toInt(), 0xFF3A3C45.toInt())
        ).apply { cornerRadius = 12 * k; setStroke(px(3f).coerceAtLeast(1), Color.WHITE) })
        addState(intArrayOf(), GradientDrawable().apply {
            setColor(0xFF0F1214.toInt()); cornerRadius = 12 * k; setStroke(px(2f).coerceAtLeast(1), 0xFF15181B.toInt())
        })
    }

    protected fun button(str: String, centerY: Float, w: Float, h: Float, onClick: () -> Unit): TextView =
        buttonAt(str, 960f - w / 2, centerY - h / 2, w, h, 42f, onClick)

    protected fun buttonAt(
        str: String, x: Float, y: Float, w: Float, h: Float, size: Float = 36f, onClick: () -> Unit
    ): TextView {
        val b = focusable(TextView(this).styled(size, regular, Gravity.CENTER_HORIZONTAL), buttonBackground())
        b.text = str
        b.fit()
        b.setTextColor(SOFT)
        b.setOnClickListener { onClick() }
        stage.place(b, x, y, w, h)
        return b
    }

    /** Fond noir uni avec le logo en haut à gauche, pour les écrans intérieurs. */
    protected fun plainStage(logoTop: Float) {
        overlay = null
        root.removeAllViews()
        root.setBackgroundColor(0xFF060708.toInt())
        stage = FrameLayout(this).apply { clipChildren = false }
        root.addView(stage, FrameLayout.LayoutParams(px(1920f), px(1080f), Gravity.CENTER))
        stage.place(image(R.drawable.logo_word), 84f, logoTop, 176f, 50f)
        stage.place(image(R.drawable.logo_crown), 268f, logoTop - 16f, 82f, 68f)
    }

    protected companion object {
        const val SOFT = 0xFFDCDDDF.toInt()
        private const val LOADING_STEPS = 20
        const val MUTED = 0xFFB3B5B8.toInt()
    }

    // --- Menu FUGA ---

    /** Le service d'accessibilité capte la touche partout ; s'il est éteint, on propose de l'activer. */
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode in MenuService.KEYS && !MenuService.running && prefs.setupDone && ::stage.isInitialized) {
            if (e.action == KeyEvent.ACTION_UP && overlay == null) offerMenu()
            return true
        }
        return super.dispatchKeyEvent(e)
    }

    protected fun offerMenu() = dialog(getString(R.string.m_title), getString(R.string.m_text),
        getString(if (MenuService.running) R.string.set_android else R.string.m_enable) to { openAndroid(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
        getString(R.string.m_refused) to {
            dialog(getString(R.string.m_refused), getString(R.string.m_refused_text),
                getString(R.string.app_open) to { openAndroid(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) },
                getString(R.string.close) to {})
        },
        getString(R.string.close) to {})

    /** Essaie chaque page d'Android dans l'ordre, puis les réglages généraux. */
    fun openAndroid(vararg pages: Intent) {
        for (i in pages.toList() + Intent(Settings.ACTION_SETTINGS)) {
            try { startActivity(i); return } catch (_: Exception) { }
        }
        message(getString(R.string.open_failed, "Android"), "")
    }

    // --- Écran de chargement ---

    private val loadingTimer = Handler(Looper.getMainLooper())
    private var loadingView: View? = null

    /** Couvre l'écran une petite seconde, puis lance [open]. Retour annule. */
    protected fun loading(title: String? = null, art: Int? = null, open: () -> Unit) {
        closeOverlay()
        loadingTimer.removeCallbacksAndMessages(null)
        stage.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        val full = FrameLayout(this).apply { setBackgroundColor(0xFF060708.toInt()); isClickable = true; isFocusable = true; isFocusableInTouchMode = true; defaultFocusHighlightEnabled = false }
        val box = FrameLayout(this)
        if (art != null) {
            full.addView(ImageView(this).apply { setImageResource(art); scaleType = ImageView.ScaleType.CENTER_CROP }, FrameLayout.LayoutParams(-1, -1))
            full.addView(View(this).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x33000000, 0x55000000, 0xE6000000.toInt()))
            }, FrameLayout.LayoutParams(-1, -1))
            box.place(TextView(this).styled(110f, medium, Gravity.CENTER_HORIZONTAL).apply { text = title; fit() }, 160f, 580f, 1600f, 150f)
        } else {
            box.place(image(R.drawable.logo_crown), 810f, 250f, 300f, 250f)
            box.place(image(R.drawable.logo_word).apply { setColorFilter(0xFFC3C4C7.toInt()) }, 788f, 545f, 345f, 98f)
        }
        val y = if (art != null) 800f else 770f
        val w = if (art != null) 1200f else 800f
        val h = if (art != null) 34f else 24f
        fun bar(color: Int) = View(this).apply { background = GradientDrawable().apply { setColor(color); cornerRadius = h / 2 * k } }
        box.place(bar(0xFF45464A.toInt()), 960f - w / 2, y, w, h)
        val fill = bar(0xFFF4F4F5.toInt())
        box.place(fill, 960f - w / 2, y, h, h)
        box.place(TextView(this).styled(if (art != null) 44f else 40f, regular, Gravity.CENTER_HORIZONTAL).apply {
            setText(if (art != null) R.string.preparing else R.string.loading)
            setTextColor(if (art != null) 0xFFF0B27A.toInt() else 0xFFD0D1D3.toInt())
            fit()
        }, 260f, y + 65f, 1400f, 64f)
        full.addView(box, FrameLayout.LayoutParams(px(1920f), px(1080f), Gravity.CENTER))
        root.addView(full, FrameLayout.LayoutParams(-1, -1))
        overlay = full
        loadingView = full
        full.requestFocus()
        var step = 0
        loadingTimer.post(object : Runnable {
            override fun run() {
                if (overlay !== full) return
                step++
                fill.layoutParams = fill.layoutParams.apply { width = px(h + (w - h) * step / LOADING_STEPS) }
                if (step < LOADING_STEPS) { loadingTimer.postDelayed(this, 45); return }
                open()
                // L'appli n'a pas pris l'écran : on rend la main.
                loadingTimer.postDelayed({ if (overlay === full) closeOverlay() }, 6000)
            }
        })
    }

    override fun onStop() {
        super.onStop()
        loadingTimer.removeCallbacksAndMessages(null)
        if (loadingView != null && overlay === loadingView) closeOverlay()
        loadingView = null
    }

    // --- Panneaux ---

    protected lateinit var stage: FrameLayout
    protected var overlay: View? = null

    /** Rend la sélection à l'écran quand un panneau se ferme. */
    protected open fun restoreFocus() = Unit

    protected fun panel(height: Float, width: Float = 900f, logo: Boolean = true): FrameLayout {
        closeOverlay()
        stage.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        val shade = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(200, 0, 0, 0))
            isClickable = true
            setOnClickListener { closeOverlay() }
        }
        val box = FrameLayout(this).apply {
            isClickable = true
            background = GradientDrawable().apply {
                setColor(0xFF0B0C0E.toInt())
                cornerRadius = 16 * k
                setStroke(px(2f), 0xFF38393C.toInt())
            }
        }
        if (logo) {
            box.place(image(R.drawable.logo_word), 50f, 55f, 149f, 42f)
            box.place(image(R.drawable.logo_crown), 212f, 43f, 66f, 54.6f)
        }
        shade.addView(box, FrameLayout.LayoutParams(px(width), px(height), Gravity.CENTER))
        root.addView(shade, FrameLayout.LayoutParams(-1, -1))
        overlay = shade
        return box
    }

    protected fun closeOverlay() {
        val o = overlay ?: return
        overlay = null
        root.removeView(o)
        stage.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        restoreFocus()
    }

    protected fun message(title: String, text: String) {
        val box = panel(450f)
        box.place(TextView(this).styled(46f, medium).apply { this.text = title; fit() }, 50f, 130f, 800f, 70f)
        box.place(TextView(this).styled(34f, regular).apply {
            this.text = text
            fit(2)
            setTextColor(0xFFB3B3B3.toInt())
        }, 50f, 205f, 800f, 90f)
        val ok = focusable(TextView(this).styled(38f, medium, Gravity.CENTER_HORIZONTAL)).apply {
            setText(R.string.ok)
            setOnClickListener { closeOverlay() }
        }
        box.place(ok, 50f, 320f, 260f, 84f)
        listOf<(Int) -> Unit>(
            ok::setNextFocusLeftId, ok::setNextFocusRightId, ok::setNextFocusUpId, ok::setNextFocusDownId
        ).forEach { it(ok.id) }
        ok.requestFocus()
    }

    /** Panneau avec un texte et une rangée de boutons ; chaque bouton ferme le panneau, puis agit. */
    protected fun dialog(title: String, text: String, vararg buttons: Pair<String, () -> Unit>) {
        val box = panel(480f)
        box.place(TextView(this).styled(46f, medium).apply { this.text = title; fit() }, 50f, 130f, 800f, 70f)
        box.place(TextView(this).styled(30f, regular).apply {
            this.text = text
            setLineSpacing(0f, 1.2f)
            fit(3)
            setTextColor(MUTED)
        }, 50f, 200f, 800f, 130f)
        val views = buttons.mapIndexed { i, (label, run) ->
            focusable(TextView(this).styled(34f, regular, Gravity.CENTER_HORIZONTAL), buttonBackground()).apply {
                this.text = label
                setPadding(px(16f), 0, px(16f), 0)
                fit()
                setOnClickListener { closeOverlay(); run() }
                box.place(this, 50f + i * 270, 350f, 250f, 92f)
            }
        }
        views.forEachIndexed { i, v ->
            v.nextFocusUpId = v.id
            v.nextFocusDownId = v.id
            v.nextFocusLeftId = views[(i - 1).coerceAtLeast(0)].id
            v.nextFocusRightId = views[(i + 1).coerceAtMost(views.lastIndex)].id
        }
        views.first().requestFocus()
    }
}
