package tv.fuga.launcher

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import java.util.concurrent.Executors

/** Réglages FUGA : connexion, télécommande, VPN, affichage et langue. */
class SettingsActivity : StageActivity() {
    private class Section(val label: Int, val icon: Int)
    private class Row(val label: String, val value: String? = null, val dot: Boolean? = null, val check: Boolean = false, val arrow: Boolean = false, val run: () -> Unit = {})

    private val sections = listOf(
        Section(R.string.set_connection, R.drawable.set_connection),
        Section(R.string.set_remote, R.drawable.set_remote),
        Section(R.string.tile_vpn, R.drawable.set_vpn),
        Section(R.string.set_display, R.drawable.set_display),
        Section(R.string.set_language, R.drawable.set_language),
    )
    private lateinit var monitor: StatusMonitor
    private var status = StatusMonitor.Status()
    private var section = 0
    /** Ligne sélectionnée à droite, ou -1 quand on est dans le menu de gauche. */
    private var row = -1
    private var test: String? = null
    private var pane: FrameLayout? = null
    private val menu = mutableListOf<View>()
    private val rows = mutableListOf<View>()
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        section = savedInstanceState?.getInt("section") ?: 0
        row = savedInstanceState?.getInt("row") ?: -1
        monitor = StatusMonitor(this) { if (it != status) { status = it; refresh() } }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("section", section)
        out.putInt("row", row)
    }

    override fun onStart() { super.onStart(); monitor.start() }
    override fun onStop() { monitor.stop(); super.onStop() }
    override fun onResume() { super.onResume(); refresh() }
    override fun onDestroy() { main.removeCallbacksAndMessages(null); worker.shutdown(); super.onDestroy() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            overlay != null -> closeOverlay()
            row >= 0 -> menu[section].requestFocus()
            else -> finish()
        }
    }

    override fun restoreFocus() { (rows.getOrNull(row) ?: menu.getOrNull(section))?.requestFocus() }

    override fun build() {
        plainStage(68f)
        menu.clear()
        stage.place(frame(0xFF060708.toInt()), 60f, 160f, 568f, 840f)
        stage.place(frame(0xFF0B0C0E.toInt()), 660f, 160f, 1176f, 840f)
        val wanted = row
        sections.forEachIndexed { i, s ->
            val v = focusable(FrameLayout(this), menuBackground())
            v.contentDescription = getString(s.label)
            v.place(image(s.icon), 30f, 33f, 46f, 46f)
            v.place(TextView(this).styled(38f, regular).apply { setText(s.label); fit() }, 110f, 16f, 390f, 80f)
            v.setOnFocusChangeListener { _, has ->
                if (has) { row = -1; if (section != i) { section = i; test = null; refresh() } else mark() }
            }
            v.setOnClickListener { rows.getOrNull(firstRow())?.requestFocus() }
            stage.place(v, 84f, 184f + i * 122, 520f, 112f)
            menu += v
        }
        menu.forEachIndexed { i, v ->
            v.nextFocusUpId = menu[(i - 1).coerceAtLeast(0)].id
            v.nextFocusDownId = menu[(i + 1).coerceAtMost(menu.lastIndex)].id
            v.nextFocusLeftId = v.id
        }
        pane = FrameLayout(this).also { stage.place(it, 700f, 170f, 1096f, 820f) }
        row = wanted
        refresh()
        restoreFocus()
    }

    private fun mark() = menu.forEachIndexed { i, v -> v.isSelected = i == section }

    /** Dans Langue, la flèche droite va sur la langue en cours. */
    private fun firstRow() = if (section == 4) Languages.ALL.keys.indexOf(prefs.language).coerceAtLeast(0) else 0

    private fun refresh() {
        val box = pane ?: return
        mark()
        val keep = row
        val hadFocus = rows.any { it.isFocused }
        // Le menu garde la main pendant que la page de droite est refaite.
        if (hadFocus) box.descendantFocusability = FrameLayout.FOCUS_BLOCK_DESCENDANTS
        box.removeAllViews()
        rows.clear()
        box.descendantFocusability = FrameLayout.FOCUS_AFTER_DESCENDANTS
        box.place(TextView(this).styled(44f, medium).apply { setText(sections[section].label); maxLines = 1 }, 36f, 14f, 1000f, 70f)
        content().forEachIndexed { i, r ->
            val v = focusable(FrameLayout(this), rowBackground())
            v.contentDescription = r.label
            v.place(TextView(this).styled(38f, regular).apply { text = r.label; fit() }, 36f, 12f, if (r.value != null) 560f else 900f, 88f)
            r.value?.let { s ->
                v.place(TextView(this).styled(34f, regular, Gravity.END).apply {
                    text = s; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setTextColor(MUTED)
                }, 600f, 12f, if (r.dot != null) 400f else 450f, 88f)
            }
            r.dot?.let { on ->
                v.place(View(this).apply {
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(if (on) 0xFF34C26B.toInt() else 0xFF77787B.toInt()) }
                }, 1026f, 46f, 20f, 20f)
            }
            if (r.check) v.place(image(R.drawable.ic_check).apply { setColorFilter(0xFF34C26B.toInt()) }, 1006f, 36f, 44f, 40f)
            if (r.arrow && r.value == null) v.place(TextView(this).styled(72f, regular, Gravity.END).apply {
                text = "›"; setTextColor(0xFF9A9CA1.toInt())
            }, 990f, 4f, 60f, 100f)
            v.setOnFocusChangeListener { _, has -> if (has) row = i }
            v.setOnClickListener { r.run() }
            box.place(v, 0f, 102f + i * 116, 1096f, 112f)
            rows += v
        }
        rows.forEachIndexed { i, v ->
            v.nextFocusLeftId = menu[section].id
            v.nextFocusRightId = v.id
            v.nextFocusUpId = rows[(i - 1).coerceAtLeast(0)].id
            v.nextFocusDownId = rows[(i + 1).coerceAtMost(rows.lastIndex)].id
        }
        menu.forEachIndexed { i, v -> v.nextFocusRightId = if (i == section) rows[firstRow()].id else v.id }
        row = keep
        if (hadFocus && overlay == null) rows.getOrNull(keep.coerceIn(0, rows.lastIndex))?.requestFocus()
    }

    private fun content(): List<Row> = when (section) {
        0 -> {
            val net = CurrentNetwork.of(this)
            listOf(
                Row(getString(R.string.set_wifi), arrow = true) { open(Settings.ACTION_WIFI_SETTINGS) },
                Row(getString(R.string.set_current), net?.name ?: getString(R.string.set_none), dot = net != null) { open(Settings.ACTION_WIFI_SETTINGS) },
                Row(getString(R.string.set_test), test, arrow = true, run = ::testConnection)
            )
        }
        1 -> listOf(
            Row(getString(R.string.set_status), getString(if (status.remote) R.string.set_connected else R.string.set_disconnected), dot = status.remote),
            Row(getString(R.string.set_pair), arrow = true) { open(Settings.ACTION_BLUETOOTH_SETTINGS) },
            Row(getString(R.string.set_help), arrow = true) { dialog("HID HOP", getString(R.string.set_help_text), getString(R.string.ok) to {}) },
            Row(getString(R.string.m_title), getString(if (MenuService.running) R.string.on else R.string.off), dot = MenuService.running) { offerMenu() }
        )
        2 -> listOf(
            Row(getString(R.string.set_status), getString(if (status.vpn) R.string.set_protected else R.string.set_unprotected), dot = status.vpn),
            Row(getString(R.string.set_vpn_open), arrow = true, run = ::openVpn),
            Row(getString(R.string.set_vpn_block), arrow = true) { open(Settings.ACTION_VPN_SETTINGS) }
        )
        3 -> listOf(
            Row(getString(R.string.set_picture), arrow = true) { open(Settings.ACTION_DISPLAY_SETTINGS) },
            Row(getString(R.string.set_again), arrow = true) {
                dialog(getString(R.string.set_again), getString(R.string.set_again_text), getString(R.string.set_again_go) to ::runSetupAgain, getString(R.string.cancel) to {})
            },
            Row(getString(R.string.set_android), arrow = true) { open(Settings.ACTION_SETTINGS) }
        )
        else -> Languages.ALL.map { (code, name) -> Row(name, check = code == prefs.language) { pick(code) } }
    }

    // --- Actions ---

    private fun pick(code: String) {
        if (code == prefs.language) return
        prefs.language = code
        recreate() // l'accueil fait de même à son retour
    }

    private fun runSetupAgain() {
        prefs.setupStep = 0
        prefs.setupDone = false
        finish() // l'accueil relance le premier démarrage
    }

    private fun openVpn() {
        val i = Apps.protonVpn.intent(this)
        if (i != null) {
            try { startActivity(i) } catch (_: Exception) { message(getString(R.string.open_failed, "Proton VPN"), "") }
        } else dialog(getString(R.string.missing_title, "Proton VPN"), getString(R.string.missing_install),
            getString(R.string.app_install) to { ChoiceActivity.install(this, CatalogueApp.load(this).first { it.id == "proton" }) },
            getString(R.string.close) to {})
    }

    /** Page d'Android demandée, ou réglages généraux si la clé ne l'a pas. */
    private fun open(action: String) {
        for (a in listOf(action, Settings.ACTION_SETTINGS)) {
            try { startActivity(Intent(a)); return } catch (_: Exception) { }
        }
        message(getString(R.string.open_failed, "Android"), "")
    }

    private fun testConnection() {
        test = getString(R.string.set_testing)
        refresh()
        worker.execute {
            val ms = try {
                val t = SystemClock.elapsedRealtime()
                val h = CatalogueApp.connect("https://www.wikipedia.org/")
                try { if (h.responseCode in 200..399) SystemClock.elapsedRealtime() - t else null } finally { h.disconnect() }
            } catch (_: Exception) { null }
            main.post {
                test = if (ms != null) getString(R.string.set_test_ok, ms.toInt()) else getString(R.string.set_test_bad)
                refresh()
            }
        }
    }

    // --- Dessin ---

    private fun frame(color: Int) = View(this).apply {
        background = GradientDrawable().apply { setColor(color); cornerRadius = 14 * k; setStroke(px(2f).coerceAtLeast(1), 0xFF24262A.toInt()) }
    }

    private fun shape(fill: Int, stroke: Int) = GradientDrawable().apply {
        setColor(fill); cornerRadius = 10 * k; setStroke(px(4f).coerceAtLeast(1), stroke)
    }

    private fun menuBackground() = StateListDrawable().apply {
        val blue = 0xFF1B2A7C.toInt()
        addState(intArrayOf(android.R.attr.state_focused), shape(blue, Color.WHITE))
        addState(intArrayOf(android.R.attr.state_selected), shape(blue, Color.TRANSPARENT))
        addState(intArrayOf(), shape(Color.TRANSPARENT, Color.TRANSPARENT))
    }

    private fun rowBackground() = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), shape(0xFF2C2E35.toInt(), Color.WHITE))
        addState(intArrayOf(), GradientDrawable().apply { setColor(0xFF111316.toInt()); cornerRadius = 10 * k })
    }
}
