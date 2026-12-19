package tv.fuga.launcher

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextClock
import android.widget.TextView
import kotlin.math.min

/** Accueil FUGA. Toutes les cotes sont celles de la maquette 1920 x 1080, mises à l'échelle de l'écran. */
class HomeActivity : StageActivity() {
    private lateinit var stage: FrameLayout
    private lateinit var monitor: StatusMonitor
    private lateinit var wifi: ImageView
    private lateinit var shield: ImageView
    private lateinit var remote: ImageView
    private lateinit var batteryText: TextView
    private lateinit var battery: BatteryView
    private lateinit var charge: ImageView
    private val tiles = mutableListOf<View>()
    private var overlay: View? = null
    private var lastFocus = 5
    private val builtLanguage by lazy { prefs.language }
    private var status = StatusMonitor.Status()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        builtLanguage // langue de cet écran, comparée au retour du premier démarrage
        monitor = StatusMonitor(this) { status = it; showStatus() }
    }

    override fun onStart() { super.onStart(); monitor.start() }
    override fun onStop() { monitor.stop(); super.onStop() }

    override fun onResume() {
        super.onResume()
        if (!prefs.setupDone) {
            startActivity(Intent(this, SetupActivity::class.java))
            return
        }
        if (prefs.language != builtLanguage) { recreate(); return }
        if (overlay == null) tiles.getOrNull(lastFocus)?.requestFocus()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        closeOverlay()
    }

    /** Retour ferme le panneau ouvert ; sur l'accueil, il ne fait rien. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { closeOverlay() }

    // --- Construction de l'écran ---

    override fun build() {
        overlay = null
        root.removeAllViews()
        tiles.clear()
        root.addView(ImageView(this).apply {
            setImageResource(R.drawable.bg_home)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }, FrameLayout.LayoutParams(-1, -1))
        stage = FrameLayout(this)
        root.addView(stage, FrameLayout.LayoutParams(px(1920f), px(1080f), Gravity.CENTER))

        stage.place(image(R.drawable.logo_word), 46f, 70.5f, 190f, 54f)
        stage.place(image(R.drawable.logo_crown), 252f, 55f, 85f, 70.7f)

        stage.place(TextClock(this).styled(45f, regular).apply {
            format12Hour = "HH:mm"
            format24Hour = "HH:mm"
        }, 1005f, 44f, 150f, 60f)
        wifi = image(R.drawable.st_wifi).also { stage.place(it, 1202f, 49f, 66f, 52f) }
        shield = image(R.drawable.st_shield).also { stage.place(it, 1314f, 35f, 62f, 76f) }
        remote = image(R.drawable.st_remote).also { stage.place(it, 1451f, 34f, 45f, 78f) }
        batteryText = TextView(this).styled(45f, regular).also { stage.place(it, 1564f, 44f, 120f, 60f) }
        battery = BatteryView(this).also { stage.place(it, 1685f, 49f, 140f, 50f) }
        charge = image(R.drawable.st_charge).also { stage.place(it, 1851f, 64f, 16f, 20f) }

        TILES.forEachIndexed { i, t ->
            val v = focusable(FrameLayout(this)).apply {
                contentDescription = getString(t.label)
                setOnClickListener { run(t) }
            }
            v.place(image(t.icon), 148f, 45f, 120f, 114f)
            v.place(TextView(this).styled(45f, medium, Gravity.CENTER_HORIZONTAL).apply {
                setText(t.label)
            }, 0f, 192f, 416f, 60f)
            stage.place(v, TILE_X[i % 4], TILE_Y[i / 4], 416f, 274f)
            tiles += v
        }
        linkTiles()
        showStatus()
        tiles[lastFocus].requestFocus()
    }

    /** Déplacement aux flèches : on reste sur place aux bords, et DROIT descend vers SETTINGS. */
    private fun linkTiles() = tiles.forEachIndexed { i, v ->
        fun id(n: Int) = tiles[n].id
        v.nextFocusLeftId = id(if (i % 4 > 0) i - 1 else i)
        v.nextFocusRightId = id(if (i % 4 < 3 && i < tiles.lastIndex) i + 1 else i)
        v.nextFocusUpId = id(if (i >= 4) i - 4 else i)
        v.nextFocusDownId = id(if (i < 8) min(i + 4, tiles.lastIndex) else i)
        v.setOnFocusChangeListener { _, has -> if (has) lastFocus = i }
    }

    private fun showStatus() {
        if (tiles.isEmpty()) return
        wifi.alpha = if (status.network) 1f else .3f
        wifi.contentDescription = getString(if (status.network) R.string.cd_network_on else R.string.cd_network_off)
        shield.setImageResource(if (status.vpn) R.drawable.st_shield else R.drawable.st_shield_off)
        shield.contentDescription = getString(if (status.vpn) R.string.cd_vpn_on else R.string.cd_vpn_off)
        remote.alpha = if (status.remote) 1f else .3f
        remote.contentDescription = getString(if (status.remote) R.string.cd_remote_on else R.string.cd_remote_off)
        val level = status.battery
        val shown = if (level != null) View.VISIBLE else View.GONE
        batteryText.visibility = shown
        battery.visibility = shown
        charge.visibility = if (level != null && status.charging) View.VISIBLE else View.GONE
        if (level != null) {
            batteryText.text = "$level%"
            battery.level = level
        }
    }

    // --- Actions ---

    private fun run(t: Tile) {
        when (val a = t.action) {
            is Action.Open -> open(a.app)
            is Action.Choose -> choose(a.apps)
            Action.Soon -> message(getString(R.string.soon_title), getString(R.string.soon_text, getString(t.label)))
            Action.AndroidSettings -> start(Intent(Settings.ACTION_SETTINGS), getString(t.label))
        }
    }

    private fun open(app: ExternalApp) {
        val i = app.intent(this)
        if (i == null) {
            message(getString(R.string.missing_title, app.label), getString(R.string.missing_text))
        } else {
            start(i, app.label)
        }
    }

    private fun start(i: Intent, label: String) {
        try {
            closeOverlay()
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            message(getString(R.string.open_failed, label), "")
        }
    }

    // --- Panneaux ---

    private fun panel(height: Float): FrameLayout {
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
        box.place(image(R.drawable.logo_word), 50f, 55f, 149f, 42f)
        box.place(image(R.drawable.logo_crown), 212f, 43f, 66f, 54.6f)
        shade.addView(box, FrameLayout.LayoutParams(px(900f), px(height), Gravity.CENTER))
        root.addView(shade, FrameLayout.LayoutParams(-1, -1))
        overlay = shade
        return box
    }

    private fun closeOverlay() {
        val o = overlay ?: return
        overlay = null
        root.removeView(o)
        stage.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        tiles.getOrNull(lastFocus)?.requestFocus()
    }

    private fun choose(apps: List<ExternalApp>) {
        val box = panel(150f + apps.size * 190f + 30f)
        val rows = apps.mapIndexed { i, app ->
            val pkg = app.installedPackage(this)
            val row = focusable(FrameLayout(this)).apply {
                contentDescription = app.label
                setOnClickListener { open(app) }
            }
            if (pkg != null) {
                row.place(ImageView(this).apply {
                    setImageDrawable(packageManager.getApplicationIcon(pkg))
                }, 36f, 37f, 96f, 96f)
            } else {
                row.place(TextView(this).styled(48f, medium, Gravity.CENTER_HORIZONTAL).apply {
                    text = app.label.take(1)
                    background = GradientDrawable().apply { setColor(0xFF2B2D31.toInt()); cornerRadius = 20 * k }
                }, 36f, 37f, 96f, 96f)
            }
            row.place(TextView(this).styled(42f, medium).apply { text = app.label }, 166f, 32f, 540f, 54f)
            row.place(TextView(this).styled(30f, regular).apply {
                setText(if (pkg != null) app.description else R.string.not_installed)
                setTextColor(0xFFB3B3B3.toInt())
            }, 166f, 88f, 540f, 44f)
            row.place(TextView(this).styled(56f, regular, Gravity.CENTER_HORIZONTAL).apply { text = "›" }, 730f, 45f, 50f, 76f)
            box.place(row, 50f, 140f + i * 190f, 800f, 170f)
            row
        }
        rows.forEachIndexed { i, v ->
            v.nextFocusLeftId = v.id
            v.nextFocusRightId = v.id
            v.nextFocusUpId = rows[(i - 1).coerceAtLeast(0)].id
            v.nextFocusDownId = rows[(i + 1).coerceAtMost(rows.lastIndex)].id
        }
        rows.first().requestFocus()
    }

    private fun message(title: String, text: String) {
        val box = panel(450f)
        box.place(TextView(this).styled(46f, medium).apply { this.text = title }, 50f, 130f, 800f, 70f)
        box.place(TextView(this).styled(34f, regular).apply {
            this.text = text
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

    private companion object {
        val TILE_X = floatArrayOf(94f, 532f, 973f, 1412f)
        val TILE_Y = floatArrayOf(187f, 483f, 777f)
    }
}
