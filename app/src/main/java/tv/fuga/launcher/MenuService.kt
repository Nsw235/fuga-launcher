package tv.fuga.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Menu FUGA, par-dessus n'importe quelle appli, avec la touche Menu ou F12.
 * Ne lit pas l'écran ; les autres touches passent sans être retenues.
 */
class MenuService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private val windows get() = getSystemService(WindowManager::class.java)
    private var menu: View? = null

    override fun onServiceConnected() { running = true; android.util.Log.i("FUGA", "Menu prêt") }
    override fun onUnbind(intent: Intent?): Boolean { running = false; hide(); return super.onUnbind(intent) }
    override fun onDestroy() { running = false; hide(); super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode in KEYS) {
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) { if (menu == null) show() else hide() }
            return true
        }
        if (e.keyCode == KeyEvent.KEYCODE_HOME) hide()
        return false
    }

    private fun hide() {
        val m = menu ?: return
        menu = null
        try { windows.removeViewImmediate(m) } catch (_: Exception) { }
    }

    private fun show() {
        val config = Configuration(resources.configuration).apply { setLocale(Locale.forLanguageTag(Prefs(this@MenuService).language)) }
        val texts = createConfigurationContext(config)
        val size = Point().also { @Suppress("DEPRECATION") windows.defaultDisplay.getRealSize(it) }
        val k = min(size.x / 1920f, size.y / 1080f)
        fun px(v: Float) = (v * k).roundToInt()
        fun FrameLayout.place(v: View, x: Float, y: Float, w: Float, h: Float) =
            addView(v, FrameLayout.LayoutParams(px(w), px(h)).apply { leftMargin = px(x); topMargin = px(y) })
        fun shape(fill: Int, stroke: Int, r: Float, w: Float) = GradientDrawable().apply { setColor(fill); cornerRadius = r * k; setStroke(px(w).coerceAtLeast(1), stroke) }
        fun image(res: Int) = ImageView(this).apply { setImageResource(res); scaleType = ImageView.ScaleType.FIT_XY }
        fun <T : View> T.target(run: () -> Unit): T = apply {
            id = View.generateViewId()
            isFocusable = true
            isFocusableInTouchMode = true
            defaultFocusHighlightEnabled = false
            setOnHoverListener { v, e -> if (e.actionMasked == MotionEvent.ACTION_HOVER_ENTER) v.requestFocus(); false }
            setOnClickListener { hide(); run() }
        }

        val shade = object : FrameLayout(this) {
            override fun dispatchKeyEvent(e: KeyEvent): Boolean {
                if (e.keyCode == KeyEvent.KEYCODE_BACK || e.keyCode == KeyEvent.KEYCODE_ESCAPE) {
                    if (e.action == KeyEvent.ACTION_UP) hide()
                    return true
                }
                return super.dispatchKeyEvent(e)
            }
        }
        shade.setBackgroundColor(0xB8000000.toInt())
        shade.setOnClickListener { hide() }
        shade.isFocusable = false
        val box = FrameLayout(this).apply { background = shape(0xFF0B0C0E.toInt(), 0xFFD5D6D8.toInt(), 26f, 3f); isClickable = true; isFocusable = false }
        shade.addView(box, FrameLayout.LayoutParams(px(740f), px(680f), Gravity.CENTER))
        box.place(image(R.drawable.logo_word), 60f, 62f, 183f, 52f)
        box.place(image(R.drawable.logo_crown), 252f, 46f, 84f, 70f)
        box.place(TextView(this).apply {
            text = "×"; setTextColor(Color.WHITE); gravity = Gravity.CENTER; includeFontPadding = false
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 64 * k)
            contentDescription = texts.getString(R.string.close)
            setOnClickListener { hide() }
            isFocusable = false
        }, 630f, 36f, 70f, 70f)

        val vpn = vpnOn()
        val rows = listOf(
            Triple(R.drawable.f_home, R.string.m_home, ::goHome),
            Triple(R.drawable.f_back, R.string.m_back) { main.postDelayed({ performGlobalAction(GLOBAL_ACTION_BACK) }, 200); Unit },
            Triple(if (vpn) R.drawable.st_shield else R.drawable.st_shield_off, if (vpn) R.string.m_vpn_on else R.string.m_vpn_off, ::openVpn),
            Triple(R.drawable.f_stop, R.string.m_close, ::closeApp),
        ).mapIndexed { i, (icon, label, run) ->
            val v = FrameLayout(this).target(run)
            v.background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused), shape(0xFF2C2E35.toInt(), Color.WHITE, 10f, 4f))
                addState(intArrayOf(), GradientDrawable().apply { setColor(0xFF0D0F11.toInt()) })
            }
            v.contentDescription = texts.getString(label)
            v.place(image(icon), 42f, 33f, 50f, if (i == 2) 58f else 50f)
            v.place(TextView(this).apply {
                text = texts.getString(label); setTextColor(Color.WHITE); gravity = Gravity.CENTER_VERTICAL; includeFontPadding = false
                typeface = Typeface.create("sans-serif", Typeface.NORMAL); maxLines = 1
                setTextSize(TypedValue.COMPLEX_UNIT_PX, 40 * k)
            }, 138f, 14f, 510f, 88f)
            box.place(v, 36f, 164f + i * 122, 668f, 116f)
            v
        }
        rows.forEachIndexed { i, v ->
            v.nextFocusUpId = rows[(i - 1).coerceAtLeast(0)].id
            v.nextFocusDownId = rows[(i + 1).coerceAtMost(rows.lastIndex)].id
            v.nextFocusLeftId = v.id
            v.nextFocusRightId = v.id
        }
        val p = WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        p.title = "Menu FUGA"
        try { windows.addView(shade, p) } catch (e: Exception) { android.util.Log.w("FUGA", "Menu impossible : $e"); return }
        menu = shade
        rows.first().requestFocus()
    }

    private fun vpnOn(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        return cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
    }

    private fun goHome() = open(Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))

    private fun openVpn() = open(Apps.protonVpn.intent(this) ?: Intent(this, SettingsActivity::class.java))

    /** Android interdit d'arrêter l'appli d'un autre éditeur : on coupe le son et on la quitte. */
    private fun closeApp() {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) audio.dispatchMediaKeyEvent(KeyEvent(a, KeyEvent.KEYCODE_MEDIA_PAUSE))
        goHome()
    }

    private fun open(i: Intent) {
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { performGlobalAction(GLOBAL_ACTION_HOME) }
    }

    companion object {
        val KEYS = setOf(KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_F12)
        /** Vrai quand l'utilisateur a activé le menu dans l'accessibilité d'Android. */
        var running = false
            private set
    }
}
