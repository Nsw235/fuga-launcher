package tv.fuga.launcher

import android.Manifest
import android.animation.ObjectAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView

/** Premier démarrage : chargement, langue, télécommande, Internet, Proton VPN, c'est prêt. */
class SetupActivity : StageActivity() {
    private companion object {
        const val LOADING = -1
        const val LANGUAGE = 0
        const val REMOTE = 1
        const val NETWORK = 2
        const val VPN = 3
        const val DONE = 4
        const val LOADING_MS = 2500L
        const val NO_INPUT_MS = 15_000L
        const val DONE_MS = 3500L
        const val SOFT = 0xFFDCDDDF.toInt()
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var stage: FrameLayout
    private lateinit var monitor: StatusMonitor
    private var status = StatusMonitor.Status()
    private var step = LOADING
    private var ready = false
    private var sawInput = false
    private var remoteWorks = false
    private var askedLocation = false
    private var openedVpn = false
    private var shownNetwork: String? = null
    private var vpnText: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        step = savedInstanceState?.getInt("step", LOADING) ?: LOADING
        remoteWorks = savedInstanceState?.getBoolean("remote") ?: false
        askedLocation = savedInstanceState?.getBoolean("asked") ?: false
        monitor = StatusMonitor(this) { status = it; onStatus() }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("step", step)
        out.putBoolean("remote", remoteWorks)
        out.putBoolean("asked", askedLocation)
    }

    override fun onStart() { super.onStart(); monitor.start() }
    override fun onStop() { monitor.stop(); super.onStop() }
    override fun onDestroy() { main.removeCallbacksAndMessages(null); super.onDestroy() }

    override fun onResume() {
        super.onResume()
        if (ready && step == NETWORK) show(NETWORK)
        onStatus()
    }

    override fun build() {
        ready = true
        root.removeAllViews()
        root.setBackgroundColor(0xFF07090B.toInt())
        stage = FrameLayout(this)
        root.addView(stage, FrameLayout.LayoutParams(px(1920f), px(1080f), Gravity.CENTER))
        show(step)
    }

    // --- Enchaînement ---

    private fun show(s: Int) {
        step = s
        if (s >= LANGUAGE) prefs.setupStep = s
        main.removeCallbacksAndMessages(null)
        stage.removeAllViews()
        vpnText = null
        shownNetwork = null
        when (s) {
            LOADING -> loading()
            LANGUAGE -> language()
            REMOTE -> remote()
            NETWORK -> network()
            VPN -> vpn()
            DONE -> done()
        }
    }

    private fun finishSetup() {
        prefs.setupDone = true
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when (step) {
            REMOTE -> show(LANGUAGE)
            NETWORK -> show(if (remoteWorks) LANGUAGE else REMOTE)
            VPN -> show(NETWORK)
            DONE -> show(VPN)
        }
    }

    private fun onStatus() {
        if (!ready) return
        if (step == NETWORK && networkKey() != shownNetwork) show(NETWORK)
        if (step == VPN && openedVpn && status.vpn && hasWindowFocus()) show(DONE)
    }

    // --- Détection de la télécommande ---
    // Le dongle est visible par Android même si l'iPhone n'est pas relié :
    // seule une vraie action (mouvement, clic, touche) prouve que la télécommande marche.

    private fun noticed(e: InputEvent): Boolean {
        val first = !sawInput
        sawInput = true
        val d = e.device
        if (d != null && !d.isVirtual && d.isExternal) remoteWorks = true
        if (step == LANGUAGE && first) main.removeCallbacksAndMessages(null)
        if (step != REMOTE) return false
        val ok = e is KeyEvent && e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 &&
            (e.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || e.keyCode == KeyEvent.KEYCODE_ENTER)
        val click = e is MotionEvent && e.actionMasked == MotionEvent.ACTION_DOWN
        if (!remoteWorks && !ok && !click) return false
        show(if (languageChosen) NETWORK else LANGUAGE)
        return true
    }

    /** Faux quand l'écran télécommande est apparu tout seul, avant le choix de la langue. */
    private var languageChosen = true

    override fun dispatchKeyEvent(e: KeyEvent) =
        if (e.keyCode != KeyEvent.KEYCODE_BACK && noticed(e)) true else super.dispatchKeyEvent(e)
    override fun dispatchGenericMotionEvent(e: MotionEvent) = noticed(e) || super.dispatchGenericMotionEvent(e)
    override fun dispatchTouchEvent(e: MotionEvent) = noticed(e) || super.dispatchTouchEvent(e)

    // --- Écrans (cotes de la maquette) ---

    private fun text(str: String, centerY: Float, size: Float, bold: Boolean, lines: Int = 1, spacing: Float = 1.4f): TextView {
        val v = TextView(this).styled(size, if (bold) medium else regular, Gravity.CENTER_HORIZONTAL)
        v.maxLines = lines
        v.text = str
        v.setLineHeight(px(size * spacing))
        if (!bold) v.setTextColor(SOFT)
        val h = size * spacing * lines + 16f
        stage.place(v, 360f, centerY - h / 2, 1200f, h)
        return v
    }

    private fun buttonBackground() = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFF2B2D36.toInt(), 0xFF3A3C45.toInt())
        ).apply { cornerRadius = 12 * k; setStroke(px(3f).coerceAtLeast(1), Color.WHITE) })
        addState(intArrayOf(), GradientDrawable().apply {
            setColor(0xFF0F1214.toInt()); cornerRadius = 12 * k; setStroke(px(2f).coerceAtLeast(1), 0xFF15181B.toInt())
        })
    }

    private fun button(str: String, centerY: Float, w: Float, h: Float, onClick: () -> Unit): TextView {
        val b = focusable(TextView(this).styled(42f, regular, Gravity.CENTER_HORIZONTAL), buttonBackground())
        b.text = str
        b.maxLines = 1
        b.setTextColor(SOFT)
        b.setOnClickListener { onClick() }
        stage.place(b, 960f - w / 2, centerY - h / 2, w, h)
        return b
    }

    private fun chain(vararg b: View, focus: Int = 0) {
        b.forEachIndexed { i, v ->
            v.nextFocusLeftId = v.id
            v.nextFocusRightId = v.id
            v.nextFocusUpId = b[(i - 1).coerceAtLeast(0)].id
            v.nextFocusDownId = b[(i + 1).coerceAtMost(b.size - 1)].id
        }
        b[focus].requestFocus()
    }

    private fun loading() {
        stage.place(image(R.drawable.logo_crown).apply { setColorFilter(0xFFF1F1F2.toInt()) }, 802f, 235f, 315f, 262f)
        stage.place(image(R.drawable.logo_word).apply { setColorFilter(0xFFC3C4C7.toInt()) }, 788f, 537f, 344f, 98f)
        fun bar(color: Int) = View(this).apply {
            background = GradientDrawable().apply { setColor(color); cornerRadius = 10 * k }
        }
        val track = FrameLayout(this).apply {
            background = GradientDrawable().apply { setColor(0xFF37383B.toInt()); cornerRadius = 10 * k }
            clipToOutline = true
        }
        val fill = bar(0xFFF4F4F5.toInt())
        track.place(fill, 0f, 0f, 488f, 20f)
        stage.place(track, 716f, 862f, 488f, 20f)
        ObjectAnimator.ofFloat(fill, View.TRANSLATION_X, -488f * k, 0f).setDuration(LOADING_MS).start()
        text(getString(R.string.setup_starting), 956f, 42f, false).setTextColor(0xFFD0D1D3.toInt())
        main.postDelayed({ show(prefs.setupStep) }, LOADING_MS + 150)
    }

    private fun language() {
        languageChosen = true
        text(getString(R.string.setup_language), 233f, 48f, true)
        val fr = button(getString(R.string.setup_french), 463f, 452f, 124f) { pick("fr") }
        val en = button(getString(R.string.setup_english), 628f, 452f, 124f) { pick("en") }
        chain(fr, en, focus = if (prefs.language == "en") 1 else 0)
        // Sans télécommande, impossible de choisir : on montre alors comment la relier.
        if (!sawInput) main.postDelayed({ languageChosen = false; show(REMOTE) }, NO_INPUT_MS)
    }

    private fun pick(language: String) {
        val changed = prefs.language != language
        prefs.language = language
        step = if (remoteWorks) NETWORK else REMOTE
        prefs.setupStep = step
        if (changed) recreate() else show(step)
    }

    private fun remote() {
        text(getString(R.string.setup_remote_title), 165f, 48f, true, 2)
        stage.place(image(R.drawable.ic_phone), 912f, 302f, 96f, 180f)
        text(getString(R.string.setup_remote_text), 641f, 44f, false, 3)
        repeat(4) { i ->
            stage.place(TextView(this).styled(58f, medium, Gravity.CENTER_HORIZONTAL).apply {
                text = "•"
                background = GradientDrawable().apply { setColor(0xFF24272D.toInt()); cornerRadius = 12 * k }
            }, 757f + i * 104f, 801f, 94f, 114f)
        }
    }

    // --- Internet ---

    private class Net(val name: String, val locked: Boolean)

    private fun hasLocation() =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun currentNetwork(): Net? {
        val cm = getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        val caps = cm.allNetworks.mapNotNull(cm::getNetworkCapabilities)
            .filter { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) }
        if (caps.any { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) }) {
            @Suppress("DEPRECATION")
            val info = applicationContext.getSystemService(WifiManager::class.java)?.connectionInfo
            @Suppress("DEPRECATION")
            val ssid = info?.ssid?.removeSurrounding("\"")
                ?.takeIf { hasLocation() && it.isNotBlank() && it != WifiManager.UNKNOWN_SSID }
            val locked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info != null &&
                info.currentSecurityType !in listOf(WifiInfo.SECURITY_TYPE_OPEN, WifiInfo.SECURITY_TYPE_UNKNOWN)
            return Net(ssid ?: getString(R.string.setup_net_wifi), locked)
        }
        return if (caps.isEmpty()) null else Net(getString(R.string.setup_net_wired), false)
    }

    private fun networkKey() = currentNetwork()?.let { "${it.name}/${it.locked}" } ?: "-"

    private fun network() {
        val net = currentNetwork()
        shownNetwork = networkKey()
        text(getString(R.string.setup_net_title), 214f, 48f, true)
        if (net == null) {
            chain(
                button(getString(R.string.setup_net_choose), 392f, 560f, 112f, ::openWifi),
                button(getString(R.string.setup_net_skip), 531f, 560f, 96f) { show(VPN) }
            )
            return
        }
        val row = focusable(FrameLayout(this), buttonBackground()).apply {
            contentDescription = net.name
            setOnClickListener { show(VPN) }
        }
        row.place(image(R.drawable.ic_check), 26f, 39f, 38f, 34f)
        row.place(TextView(this).styled(42f, regular).apply {
            text = net.name
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }, 84f, 16f, if (net.locked) 328f else 390f, 80f)
        if (net.locked) row.place(image(R.drawable.ic_lock), 422f, 32f, 40f, 48f)
        stage.place(row, 714f, 336f, 492f, 112f)
        chain(row, button(getString(R.string.setup_net_other), 531f, 492f, 96f, ::openWifi))
        if (!askedLocation && !hasLocation()) {
            askedLocation = true
            requestPermissions(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION
            ), 1)
        }
    }

    private fun openWifi() {
        for (action in listOf(Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_SETTINGS)) {
            try { startActivity(Intent(action)); return } catch (_: Exception) { }
        }
    }

    // --- Proton VPN ---

    private fun vpn() {
        text(getString(R.string.setup_vpn_title), 139f, 48f, true)
        stage.place(image(R.drawable.ic_vpn), 880f, 225f, 160f, 152f)
        vpnText = text(getString(R.string.setup_vpn_text), 466f, 42f, false, 2)
        chain(
            button(getString(R.string.setup_vpn_login), 635f, 580f, 118f, ::openVpn),
            button(getString(R.string.setup_skip), 785f, 580f, 118f) { show(DONE) },
            button(getString(R.string.setup_vpn_already), 935f, 580f, 118f) { show(DONE) }
        )
    }

    private fun openVpn() {
        val i = Apps.protonVpn.intent(this)
        try {
            if (i != null) { openedVpn = true; startActivity(i); return }
        } catch (_: Exception) { }
        vpnText?.setText(R.string.setup_vpn_missing)
    }

    private fun done() {
        stage.place(image(R.drawable.ic_ready), 862f, 226f, 196f, 196f)
        text(getString(R.string.setup_done_title), 564f, 54f, true)
        text(getString(R.string.setup_done_text), 697f, 42f, false, 2)
        main.postDelayed(::finishSetup, DONE_MS)
    }
}
