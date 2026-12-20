package tv.fuga.launcher

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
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
    private lateinit var monitor: StatusMonitor
    private lateinit var wifi: ImageView
    private lateinit var shield: ImageView
    private lateinit var remote: ImageView
    private lateinit var batteryText: TextView
    private lateinit var battery: BatteryView
    private lateinit var charge: ImageView
    private val tiles = mutableListOf<View>()
    private var lastFocus = 5
    private val builtLanguage by lazy { prefs.language }
    private var status = StatusMonitor.Status()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lastFocus = savedInstanceState?.getInt("focus", 5) ?: 5
        builtLanguage // langue de cet écran, comparée au retour du premier démarrage
        monitor = StatusMonitor(this) { status = it; showStatus() }
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt("focus", lastFocus) }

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
        warnIfFull()
    }

    /** Une seule fois par démarrage de FUGA : sous 1 Go libre, la clé ralentit. */
    private fun warnIfFull() {
        val free = Storage.free()
        if (warned || overlay != null || tiles.isEmpty() || free >= Storage.KEEP_FREE) return
        warned = true
        dialog(getString(R.string.s_low), getString(R.string.s_low_text, Storage.size(this, free)),
            getString(R.string.f_storage) to { startActivity(Intent(this, StorageActivity::class.java)) },
            getString(R.string.close) to {})
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        closeOverlay()
    }

    /** Retour ferme le panneau ouvert ; sur l'accueil, il ne fait rien. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { closeOverlay() }

    override fun restoreFocus() { tiles.getOrNull(lastFocus)?.requestFocus() }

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
                fit()
            }, 0f, 192f, 416f, 60f)
            stage.place(v, TILE_X[i % 4], TILE_Y[i / 4], 416f, 274f)
            tiles += v
        }
        linkTiles()
        showStatus()
        tiles[lastFocus].requestFocus()
        if (prefs.setupDone) warnIfFull()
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
            is Action.Open -> open(a.app, a.id)
            is Action.Choose -> start(ChoiceActivity.intent(this, a.group), getString(t.label))
            is Action.Screen -> start(Intent(this, a.activity), getString(t.label))
        }
    }

    private fun open(app: ExternalApp, id: String) {
        val i = app.intent(this)
        if (i == null) {
            dialog(getString(R.string.missing_title, app.label), getString(R.string.missing_install),
                getString(R.string.app_install) to { ChoiceActivity.install(this, CatalogueApp.load(this).first { it.id == id }) },
                getString(R.string.close) to {})
        } else {
            loading { try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { message(getString(R.string.open_failed, app.label), "") } }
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

    private companion object {
        var warned = false
        val TILE_X = floatArrayOf(94f, 532f, 973f, 1412f)
        val TILE_Y = floatArrayOf(187f, 483f, 777f)
    }
}
