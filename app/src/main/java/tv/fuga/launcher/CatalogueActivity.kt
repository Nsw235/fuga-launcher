package tv.fuga.launcher

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/** Catalogue FUGA : seules les applis de catalogue.json sont proposées. */
class CatalogueActivity : StageActivity() {
    private val cats = listOf("" to R.string.cat_featured, "web" to R.string.cat_web, "stream" to R.string.cat_stream, "games" to R.string.cat_games)
    private val letters = listOf("1234567890", "azertyuiop", "qsdfghjklm", "wxcvbn-'.")
    private val all by lazy { CatalogueApp.load(this) }
    private var shown = emptyList<CatalogueApp>()
    private var installed = emptyMap<String, String>()
    private var tab = 0
    private var searching = false
    private var query = ""
    private var asked: CatalogueApp? = null
    private var waitingPermission: CatalogueApp? = null
    private var list: ListView? = null
    private var more: TextView? = null
    private var field: TextView? = null
    private var none: TextView? = null
    private val tabs = mutableListOf<TextView>()
    private val adapter = Rows()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tab = savedInstanceState?.getInt("tab") ?: 0
        // Ouvert depuis une autre tuile pour installer une appli précise.
        if (savedInstanceState == null) asked = intent.getStringExtra("install")?.let { id -> all.firstOrNull { it.id == id } }?.also { a ->
            tab = cats.indexOfFirst { it.first == (if (a.cat == "tv") "stream" else a.cat) }.coerceAtLeast(0)
        }
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt("tab", tab) }

    override fun onResume() {
        super.onResume()
        Installer.onChange = ::refresh
        waitingPermission?.let { a ->
            waitingPermission = null
            if (packageManager.canRequestPackageInstalls()) Installer.start(this, a)
        }
        if (root.childCount > 0) refresh()
    }

    override fun onPause() { Installer.onChange = null; super.onPause() }

    override fun restoreFocus() { list?.requestFocus() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            overlay != null -> closeOverlay()
            searching -> { searching = false; query = ""; build() }
            else -> finish()
        }
    }

    override fun build() {
        plainStage(68f)
        stage.clipChildren = true
        tabs.clear()
        field = null; more = null; none = null
        if (searching) buildSearch() else buildTabs()
        refresh()
        if (!searching) list?.requestFocus()
        asked?.let { a ->
            asked = null
            list?.setSelection(shown.indexOf(a).coerceAtLeast(0))
            if (installed[a.id] == null && Installer.state(a) == null) install(a)
        }
    }

    // --- Écran par onglets ---

    private fun buildTabs() {
        val search = focusable(FrameLayout(this), buttonState(Color.TRANSPARENT, Color.TRANSPARENT))
        search.contentDescription = getString(R.string.cat_search)
        search.place(image(R.drawable.law_cherche), 18f, 18f, 56f, 56f)
        search.setOnClickListener { searching = true; query = ""; build() }
        stage.place(search, 1744f, 52f, 92f, 92f)
        val x = floatArrayOf(84f, 370f, 690f, 1000f)
        val w = floatArrayOf(286f, 320f, 310f, 220f)
        cats.forEachIndexed { i, (_, label) ->
            val t = focusable(TextView(this).styled(38f, regular, Gravity.CENTER_HORIZONTAL), tabState())
            t.setText(label)
            t.fit()
            t.setOnClickListener { tab = i; select(); list?.setSelection(0) }
            stage.place(t, x[i], 170f, w[i], 92f)
            tabs += t
        }
        val v = rows(150f)
        stage.place(v, 84f, 280f, 1752f, 750f)
        tabs.forEachIndexed { i, t ->
            t.nextFocusUpId = search.id
            t.nextFocusDownId = v.id
            t.nextFocusLeftId = tabs[(i - 1).coerceAtLeast(0)].id
            t.nextFocusRightId = if (i < tabs.lastIndex) tabs[i + 1].id else search.id
        }
        search.nextFocusLeftId = tabs.last().id
        search.nextFocusDownId = tabs.last().id
        more = TextView(this).styled(26f, regular, Gravity.CENTER_HORIZONTAL).apply { setTextColor(MUTED) }
        stage.place(more!!, 84f, 1034f, 1752f, 36f)
        select()
    }

    private fun select() {
        tabs.forEachIndexed { i, t ->
            t.isSelected = i == tab
            t.setTextColor(if (i == tab) 0xFF15171B.toInt() else SOFT)
        }
        list?.nextFocusUpId = tabs[tab].id
        refresh()
    }

    // --- Recherche ---

    private fun buildSearch() {
        field = TextView(this).styled(38f, regular).apply {
            background = GradientDrawable().apply { setColor(0xFF15181B.toInt()); cornerRadius = 10 * k; setStroke(px(2f).coerceAtLeast(1), 0xFF3A3C40.toInt()) }
            setPadding(px(30f), 0, px(20f), 0)
            maxLines = 1
        }
        stage.place(field!!, 84f, 170f, 690f, 92f)
        var first: View? = null
        letters.forEachIndexed { y, line ->
            line.forEachIndexed { x, c ->
                val b = buttonAt(c.toString(), 84f + x * 69, 290f + y * 86, 63f, 78f, 34f) { type(c.toString()) }
                if (c == 'a') first = b
            }
        }
        buttonAt(getString(R.string.law_space), 84f, 634f, 330f, 78f, 34f) { type(" ") }
        buttonAt(getString(R.string.law_erase), 420f, 634f, 174f, 78f, 34f) { query = query.dropLast(1); refresh() }
        buttonAt(getString(R.string.law_clear), 600f, 634f, 174f, 78f, 34f) { query = ""; refresh() }
        none = TextView(this).styled(30f, regular).apply { setText(R.string.cat_none); setTextColor(MUTED) }
        stage.place(none!!, 830f, 180f, 1006f, 60f)
        stage.place(rows(132f), 830f, 170f, 1006f, 792f)
        first?.requestFocus()
    }

    private fun type(s: String) { if (query.length < 30) query += s; refresh() }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (searching && overlay == null) {
            val c = e.unicodeChar
            val erase = e.keyCode == KeyEvent.KEYCODE_DEL && query.isNotEmpty()
            if (erase || c >= 32 && c and KeyCharacterMap.COMBINING_ACCENT == 0 && !e.isCtrlPressed && !e.isMetaPressed) {
                if (e.action == KeyEvent.ACTION_DOWN) if (erase) { query = query.dropLast(1); refresh() } else type(c.toChar().toString())
                return true
            }
        }
        return super.dispatchKeyEvent(e)
    }

    // --- Liste ---

    private fun rows(height: Float): ListView {
        adapter.rowHeight = height
        val v = ListView(this).apply {
            id = View.generateViewId()
            adapter = this@CatalogueActivity.adapter
            setBackgroundColor(0xFF0B0C0E.toInt())
            val on = GradientDrawable().apply { setColor(0xFF2C2E35.toInt()); cornerRadius = 10 * k; setStroke(px(4f).coerceAtLeast(1), Color.WHITE) }
            selector = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused), on)
                addState(intArrayOf(android.R.attr.state_pressed), on)
                addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
            }
            setDrawSelectorOnTop(false)
            divider = ColorDrawable(0xFF1D1F23.toInt())
            dividerHeight = px(2f).coerceAtLeast(1)
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            defaultFocusHighlightEnabled = false
            isFocusableInTouchMode = true
            setOnItemClickListener { _, _, i, _ -> shown.getOrNull(i)?.let(::choose) }
            setOnScrollListener(object : AbsListView.OnScrollListener {
                override fun onScrollStateChanged(v: AbsListView, s: Int) = Unit
                override fun onScroll(v: AbsListView, first: Int, visible: Int, total: Int) {
                    val left = total - first - visible
                    more?.text = if (left > 0) getString(R.string.cat_more, left) else ""
                }
            })
        }
        list = v
        return v
    }

    private fun refresh() {
        if (list == null) return
        installed = all.mapNotNull { a -> a.installed(this)?.let { a.id to it } }.toMap()
        val q = LawQuery.fold(query.trim())
        shown = when {
            searching -> all.filter { q in LawQuery.fold(it.name + " " + getString(it.description)) }
            tab == 0 -> all.filter { it.cat != "games" && it.cat != "tv" }
            else -> all.filter { it.cat == cats[tab].first || (it.cat == "tv" && cats[tab].first == "stream") }
        }
        field?.apply {
            text = if (query.isEmpty()) getString(R.string.cat_hint) else "$query|"
            setTextColor(if (query.isEmpty()) 0xFF7D7F84.toInt() else Color.WHITE)
        }
        none?.visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
        // La liste s'arrête à sa dernière ligne.
        list?.apply {
            val h = px(minOf(shown.size, (if (searching) 792f else 750f).div(this@CatalogueActivity.adapter.rowHeight).toInt()) * this@CatalogueActivity.adapter.rowHeight)
            if (layoutParams.height != h) { layoutParams.height = h; requestLayout() }
        }
        adapter.notifyDataSetChanged()
        Installer.confirm?.let { ask ->
            Installer.confirm = null
            try { startActivity(ask) } catch (_: Exception) { }
        }
        Installer.failure?.let { f ->
            Installer.failure = null
            message(getString(R.string.install_failed, f.app.name), when (f.problem) {
                Installer.Problem.NETWORK -> getString(R.string.err_network)
                Installer.Problem.SPACE -> getString(R.string.err_space, f.megabytes.coerceAtLeast(500))
                Installer.Problem.SIGNATURE -> getString(R.string.err_signature)
                Installer.Problem.SYSTEM -> getString(R.string.err_system)
            })
        }
    }

    private inner class Rows : BaseAdapter() {
        var rowHeight = 150f
        override fun getCount() = shown.size
        override fun getItem(i: Int) = shown[i]
        override fun getItemId(i: Int) = i.toLong()

        override fun getView(i: Int, old: View?, parent: ViewGroup): View {
            val a = shown[i]
            val ctx = this@CatalogueActivity
            val row = LinearLayout(ctx)
            row.gravity = Gravity.CENTER_VERTICAL
            row.layoutParams = AbsListView.LayoutParams(-1, px(rowHeight - 2f))
            val pkg = installed[a.id]
            val icon: View = if (pkg != null) ImageView(ctx).apply { setImageDrawable(packageManager.getApplicationIcon(pkg)) }
            else TextView(ctx).styled(48f, medium, Gravity.CENTER_HORIZONTAL).apply {
                text = a.name.take(1)
                background = GradientDrawable().apply { setColor(0xFF2B2D31.toInt()); cornerRadius = 20 * k }
            }
            row.addView(icon, LinearLayout.LayoutParams(px(92f), px(92f)).apply { leftMargin = px(36f); rightMargin = px(48f) })
            val names = LinearLayout(ctx)
            names.orientation = LinearLayout.VERTICAL
            names.addView(TextView(ctx).styled(40f, regular).apply { text = a.name; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            names.addView(TextView(ctx).styled(27f, regular).apply {
                setText(a.description); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                setTextColor(0xFFA6A8AD.toInt()); setPadding(0, px(8f), 0, 0)
            })
            row.addView(names, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(badge(a, pkg != null), LinearLayout.LayoutParams(px(300f), px(88f)).apply { leftMargin = px(20f); rightMargin = px(28f) })
            row.contentDescription = a.name
            return row
        }

        private fun badge(a: CatalogueApp, isInstalled: Boolean): View {
            val s = Installer.state(a)
            val box = FrameLayout(this@CatalogueActivity)
            box.background = GradientDrawable().apply {
                setColor(if (isInstalled && s == null) 0xFF101315.toInt() else 0xFF24272C.toInt()); cornerRadius = 12 * k
            }
            box.clipToOutline = true
            if (s != null && s.phase == Installer.Phase.DOWNLOADING) {
                box.place(View(this@CatalogueActivity).apply { setBackgroundColor(0xFF4A4E58.toInt()) }, 0f, 0f, 3f * s.percent, 88f)
            }
            val label = TextView(this@CatalogueActivity).styled(38f, regular, Gravity.CENTER_HORIZONTAL)
            label.maxLines = 1
            when {
                s?.phase == Installer.Phase.DOWNLOADING -> label.text = "${s.percent} %"
                s?.phase == Installer.Phase.WAITING -> label.setText(R.string.app_waiting)
                s?.phase == Installer.Phase.CHECKING -> label.setText(R.string.app_checking)
                s?.phase == Installer.Phase.CONFIRM -> label.setText(R.string.app_confirm)
                isInstalled -> { label.setText(R.string.app_installed); label.setTextColor(0xFF34C26B.toInt()) }
                a.direct || a.playIntent(this@CatalogueActivity) != null -> label.setText(R.string.app_install)
                else -> { label.setText(R.string.app_unavailable); label.setTextColor(0xFF7D7F84.toInt()) }
            }
            label.fit()
            label.setPadding(px(10f), 0, px(10f), 0)
            box.addView(label, FrameLayout.LayoutParams(-1, -1))
            return box
        }
    }

    // --- Actions ---

    private fun choose(a: CatalogueApp) {
        val pkg = installed[a.id]
        val s = Installer.state(a)
        when {
            s?.phase == Installer.Phase.DOWNLOADING || s?.phase == Installer.Phase.WAITING ->
                dialog(getString(R.string.stop_title), a.name, getString(R.string.stop) to { Installer.stop(a) }, getString(R.string.close) to {})
            s != null -> Unit
            pkg != null -> dialog(a.name, getString(a.description),
                getString(R.string.app_open) to { a.launch(this)?.let { go(it, a.name) } },
                getString(R.string.app_remove) to { go(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")), a.name) },
                getString(R.string.close) to {})
            else -> install(a)
        }
    }

    private fun install(a: CatalogueApp) {
        a.playIntent(this)?.let { i ->
            try { startActivity(i); return } catch (_: Exception) { }
        }
        if (!a.direct) {
            message(getString(R.string.unavailable_title, a.name), getString(R.string.unavailable_text))
        } else if (packageManager.canRequestPackageInstalls()) {
            Installer.start(this, a)
        } else {
            dialog(getString(R.string.allow_title), getString(R.string.allow_text),
                getString(R.string.allow) to {
                    waitingPermission = a
                    go(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")), "Android")
                },
                getString(R.string.cancel) to {})
        }
    }

    private fun go(i: Intent, label: String) {
        try { startActivity(i) } catch (_: Exception) { message(getString(R.string.open_failed, label), "") }
    }

    private fun buttonState(fill: Int, stroke: Int) = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), shape(0xFF2C2E35.toInt(), Color.WHITE))
        addState(intArrayOf(), shape(fill, stroke))
    }

    private fun tabState() = StateListDrawable().apply {
        val f = android.R.attr.state_focused
        val s = android.R.attr.state_selected
        addState(intArrayOf(f, s), shape(0xFFA4A9B8.toInt(), Color.WHITE))
        addState(intArrayOf(s), shape(0xFFA4A9B8.toInt(), 0xFFA4A9B8.toInt()))
        addState(intArrayOf(f), shape(0xFF34363F.toInt(), Color.WHITE))
        addState(intArrayOf(), shape(Color.TRANSPARENT, 0xFF17191C.toInt()))
    }

    private fun shape(fill: Int, stroke: Int) = GradientDrawable().apply {
        setColor(fill); cornerRadius = 4 * k; setStroke(px(4f).coerceAtLeast(1), stroke)
    }
}
