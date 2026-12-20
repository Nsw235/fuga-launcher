package tv.fuga.launcher

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/** Listes Stream, TV gratuite et Messaging : ouvre l'appli, propose de l'installer, ou son site officiel. */
class ChoiceActivity : StageActivity() {
    private class Entry(
        val name: String, val description: Int,
        val app: CatalogueApp? = null, val site: String? = null,
        /** Le site ne marche qu'en version ordinateur. */
        val desktop: Boolean = false, val group: String? = null,
    )

    private val group by lazy { intent.getStringExtra("group") ?: "stream" }
    private val entries by lazy { load() }
    private var list: ListView? = null
    private val adapter = Rows()

    private fun load(): List<Entry> {
        val all = CatalogueApp.load(this).associateBy { it.id }
        fun app(id: String, desktop: Boolean = false) = all.getValue(id).let { Entry(it.name, it.description, it, it.site, desktop) }
        return when (group) {
            "tv" -> listOf("molotov", "pluto", "francetv", "tf1", "m6", "arte").map { app(it) }
            "messaging" -> listOf(
                app("telegram"), app("signal"), app("whatsapp", desktop = true),
                Entry("Snapchat", R.string.d_snapchat, site = "https://web.snapchat.com", desktop = true)
            )
            else -> listOf(app("stremio"), app("smarttube"), Entry(getString(R.string.tv_free), R.string.d_tv_free, group = "tv"))
        }
    }

    override fun onResume() { super.onResume(); adapter.notifyDataSetChanged() }

    override fun restoreFocus() { list?.requestFocus() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (overlay != null) closeOverlay() else finish() }

    override fun build() {
        plainStage(68f)
        stage.clipChildren = true
        val height = if (group == "messaging") 150f else 136f
        adapter.rowHeight = height
        stage.place(TextView(this).styled(34f, regular, Gravity.END).apply {
            text = when (group) {
                "tv" -> getString(R.string.tv_path)
                "messaging" -> getString(R.string.screen_messages)
                else -> getString(R.string.screen_stream)
            }
            setTextColor(MUTED)
            maxLines = 1
        }, 640f, 64f, 1190f, 60f)
        val on = GradientDrawable().apply { setColor(0xFF2C2E35.toInt()); cornerRadius = 10 * k; setStroke(px(4f).coerceAtLeast(1), Color.WHITE) }
        val v = ListView(this).apply {
            adapter = this@ChoiceActivity.adapter
            setBackgroundColor(0xFF0B0C0E.toInt())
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
            setOnItemClickListener { _, _, i, _ -> choose(entries[i]) }
        }
        list = v
        stage.place(v, 84f, 170f, 1752f, entries.size * height)
        if (group == "tv") stage.place(TextView(this).styled(24f, regular, Gravity.CENTER_HORIZONTAL).apply {
            setText(R.string.tv_note)
            setTextColor(0xFF8F9196.toInt())
        }, 84f, 1010f, 1752f, 44f)
        v.requestFocus()
    }

    private inner class Rows : BaseAdapter() {
        var rowHeight = 136f
        override fun getCount() = entries.size
        override fun getItem(i: Int) = entries[i]
        override fun getItemId(i: Int) = i.toLong()

        override fun getView(i: Int, old: View?, parent: ViewGroup): View {
            val ctx = this@ChoiceActivity
            val e = entries[i]
            val row = LinearLayout(ctx)
            row.gravity = Gravity.CENTER_VERTICAL
            row.layoutParams = AbsListView.LayoutParams(-1, px(rowHeight - 2f))
            row.contentDescription = e.name
            val pkg = e.app?.installed(ctx)
            val icon: View = if (pkg != null) ImageView(ctx).apply { setImageDrawable(packageManager.getApplicationIcon(pkg)) }
            else TextView(ctx).styled(44f, medium, Gravity.CENTER_HORIZONTAL).apply {
                text = e.name.take(1)
                background = GradientDrawable().apply { setColor(0xFF2B2D31.toInt()); cornerRadius = 20 * k }
            }
            row.addView(icon, LinearLayout.LayoutParams(px(92f), px(92f)).apply { leftMargin = px(36f); rightMargin = px(44f) })
            val names = LinearLayout(ctx)
            names.orientation = LinearLayout.VERTICAL
            names.addView(TextView(ctx).styled(40f, regular).apply { text = e.name; maxLines = 1 })
            names.addView(TextView(ctx).styled(27f, regular).apply {
                setText(e.description); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                setTextColor(0xFFA6A8AD.toInt()); setPadding(0, px(8f), 0, 0)
            })
            row.addView(names, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(TextView(ctx).styled(72f, regular, Gravity.CENTER_HORIZONTAL).apply { text = "›"; setTextColor(0xFF9A9CA1.toInt()) },
                LinearLayout.LayoutParams(px(84f), -2))
            return row
        }
    }

    private fun choose(e: Entry) {
        if (e.group != null) { startActivity(intent(this, e.group)); return }
        e.app?.launch(this)?.let { i -> loading { go(i, e.name) }; return }
        val canInstall = e.app != null && (e.app.direct || e.app.playIntent(this) != null)
        val buttons = mutableListOf<Pair<String, () -> Unit>>()
        if (canInstall) buttons += getString(R.string.app_install) to { install(this, e.app!!) }
        if (e.site != null) buttons += getString(R.string.web_site) to { web(e) }
        buttons += getString(R.string.close) to {}
        val text = when {
            buttons.size == 1 -> R.string.unavailable_text
            e.site == null -> R.string.missing_install
            e.desktop && !canInstall -> R.string.web_desktop
            e.desktop -> R.string.missing_desktop
            !canInstall -> R.string.missing_site
            else -> R.string.missing_both
        }
        dialog(if (e.app == null) e.name else getString(R.string.missing_title, e.name), getString(text), *buttons.toTypedArray())
    }

    private fun web(e: Entry) {
        val view = Intent(Intent.ACTION_VIEW, Uri.parse(e.site))
        val brave = Apps.brave.installedPackage(this)?.let { Intent(view).setPackage(it) }
        for (i in listOfNotNull(brave, view)) {
            try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Exception) { }
        }
        message(getString(R.string.open_failed, e.name), getString(R.string.no_browser))
    }

    private fun go(i: Intent, label: String) {
        try { startActivity(i) } catch (_: Exception) { message(getString(R.string.open_failed, label), "") }
    }

    companion object {
        fun intent(c: Context, group: String): Intent = Intent(c, ChoiceActivity::class.java).putExtra("group", group)

        /** Fiche Play Store si possible, sinon téléchargement chez l'éditeur dans le catalogue. */
        fun install(a: StageActivity, app: CatalogueApp) {
            app.playIntent(a)?.let { try { a.startActivity(it); return } catch (_: Exception) { } }
            a.startActivity(Intent(a, CatalogueActivity::class.java).putExtra("install", app.id))
        }
    }
}
