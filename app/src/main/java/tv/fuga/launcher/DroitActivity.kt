package tv.fuga.launcher

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors
import kotlin.math.min

/** Codes français hors ligne : sommaire, articles et recherche. */
class DroitActivity : StageActivity() {
    private sealed class Page {
        var selected = 0
        data object Home : Page()
        data object Others : Page()
        class Tree(val node: Int, val path: String) : Page()
        class Article(var id: Int) : Page()
        class Search : Page() { var query = ""; var key = 10; var inResults = false }
    }

    private class Row(val title: String, val sub: String? = null, val end: String? = null, val icon: Int = 0, val open: () -> Unit)

    private val pages = ArrayDeque<Page>().apply { add(Page.Home.also { it.selected = 0 }) }
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var db: CodesDb? = null
    private var failed = false
    private var token = 0
    private lateinit var head: TextView
    private lateinit var foot: TextView
    private var scroll: ScrollView? = null
    private var field: TextView? = null
    private var count: TextView? = null
    private var results: ListView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = applicationContext
        worker.execute {
            val opened = try { CodesDb.open(app) } catch (_: Exception) { null }
            main.post {
                if (isDestroyed) opened?.close() else { db = opened; failed = opened == null; if (k > 0 && root.childCount > 0) build() }
            }
        }
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        val d = db
        worker.execute { d?.close() }
        worker.shutdown()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (pages.size > 1) { pages.removeLast(); build() } else finish()
    }

    private fun go(p: Page) { pages.addLast(p); build() }

    override fun build() {
        plainStage(68f)
        stage.clipChildren = true
        scroll = null; field = null; count = null; results = null
        token++
        head = TextView(this).styled(34f, regular, Gravity.END).apply {
            setTextColor(MUTED); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        }
        stage.place(head, 640f, 64f, 1190f, 60f)
        foot = TextView(this).styled(24f, regular, Gravity.CENTER_HORIZONTAL).apply { setTextColor(0xFF8F9196.toInt()); maxLines = 1 }
        stage.place(foot, 84f, 1018f, 1752f, 40f)
        val d = db
        if (d == null) {
            center(if (failed) R.string.law_error else R.string.law_preparing, if (failed) R.string.law_error_text else R.string.law_preparing_text)
            return
        }
        foot.fit()
        foot.text = getString(R.string.law_source, day(d.date))
        when (val p = pages.last()) {
            Page.Home -> home(d, p)
            Page.Others -> {
                head.setText(R.string.law_others)
                list(p, d.codes.drop(4).map { c -> Row(c.title) { go(Page.Tree(c.root, c.title)) } }, 104f)
            }
            is Page.Tree -> {
                head.text = p.path
                val code = p.path.substringBefore("  ›  ")
                list(p, d.children(p.node).map { e ->
                    if (e.article) Row(name(e.title), e.excerpt) { go(Page.Article(e.id)) }
                    else Row(e.title, end = resources.getQuantityString(R.plurals.law_articles, e.count, e.count)) {
                        go(Page.Tree(e.id, "$code  ›  ${e.title}"))
                    }
                }, 130f)
            }
            is Page.Article -> article(d, p)
            is Page.Search -> search(p)
        }
    }

    private fun name(num: String) = if (num.isEmpty() || !num.any(Char::isDigit)) num.ifEmpty { "Article" } else getString(R.string.law_article, num)
    private fun day(iso: String) = iso.split("-").reversed().joinToString("/")

    private fun center(title: Int, text: Int) {
        stage.place(TextView(this).styled(46f, medium, Gravity.CENTER_HORIZONTAL).apply { setText(title) }, 260f, 430f, 1400f, 70f)
        stage.place(TextView(this).styled(34f, regular, Gravity.CENTER_HORIZONTAL).apply { setText(text); setTextColor(MUTED) }, 260f, 505f, 1400f, 90f)
    }

    private fun home(d: CodesDb, p: Page) {
        stage.place(image(R.drawable.ic_droit), 1130f, 46f, 96f, 92f)
        val icons = listOf(R.drawable.law_civil, R.drawable.law_penal, R.drawable.law_travail, R.drawable.law_commerce)
        val names = listOf(R.string.law_civil, R.string.law_penal, R.string.law_travail, R.string.law_commerce)
        val rows = d.codes.take(4).mapIndexed { i, c -> Row(getString(names[i]), icon = icons[i]) { go(Page.Tree(c.root, c.title)) } } +
            Row(getString(R.string.law_others), icon = R.drawable.law_autres) { go(Page.Others.also { it.selected = 0 }) } +
            Row(getString(R.string.law_search), icon = R.drawable.law_cherche) { go(Page.Search()) }
        list(p, rows, 136f)
    }

    // --- Listes ---

    private fun list(p: Page, rows: List<Row>, height: Float) {
        val v = listView(rows, height)
        stage.place(v, 84f, 170f, 1752f, fit(rows.size, height, 820f))
        v.setOnItemClickListener { _, _, i, _ -> p.selected = i; rows[i].open() }
        v.requestFocus()
        v.setSelectionFromTop(p.selected, if (p.selected > 2) px(height * 2) else 0)
        if (p.selected <= 2) v.setSelection(p.selected)
    }

    /** Hauteur d'un nombre entier de lignes. */
    private fun fit(rows: Int, height: Float, max: Float) = min(rows, (max / height).toInt()) * height

    private fun listView(rows: List<Row>, height: Float) = ListView(this).apply {
        adapter = Rows(rows, height)
        val highlight = GradientDrawable().apply {
            setColor(0xFF2C2E35.toInt()); cornerRadius = 8 * k; setStroke(px(3f).coerceAtLeast(1), Color.WHITE)
        }
        // visible seulement quand la liste a la main, pas quand on est sur le clavier
        selector = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), highlight)
            addState(intArrayOf(android.R.attr.state_pressed), highlight)
            addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
        }
        setDrawSelectorOnTop(false)
        setBackgroundColor(0xFF0D0E10.toInt())
        divider = ColorDrawable(0xFF232529.toInt())
        dividerHeight = px(2f).coerceAtLeast(1)
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        cacheColorHint = Color.TRANSPARENT
        defaultFocusHighlightEnabled = false
        isFocusableInTouchMode = true
    }

    private inner class Rows(val rows: List<Row>, val rowHeight: Float) : BaseAdapter() {
        override fun getCount() = rows.size
        override fun getItem(i: Int) = rows[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, old: View?, parent: ViewGroup): View {
            val r = rows[i]
            val v = LinearLayout(this@DroitActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = AbsListView.LayoutParams(-1, px(rowHeight - 2f))
                contentDescription = r.title
            }
            if (r.icon != 0) v.addView(image(r.icon), LinearLayout.LayoutParams(px(62f), px(62f)).apply { leftMargin = px(44f) })
            val box = LinearLayout(this@DroitActivity).apply { orientation = LinearLayout.VERTICAL }
            box.addView(TextView(this@DroitActivity).styled(38f, if (r.sub != null) medium else regular).apply {
                text = r.title
                maxLines = if (r.sub != null) 1 else 2
                ellipsize = TextUtils.TruncateAt.END
            })
            if (!r.sub.isNullOrEmpty()) box.addView(TextView(this@DroitActivity).styled(26f, regular).apply {
                text = r.sub; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setTextColor(0xFFA6A8AD.toInt()); setPadding(0, px(6f), 0, 0)
            })
            v.addView(box, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = px(if (r.icon != 0) 56f else 44f); rightMargin = px(24f) })
            if (r.end != null) v.addView(TextView(this@DroitActivity).styled(28f, regular).apply { text = r.end; maxLines = 1; setTextColor(0xFF8F9196.toInt()) })
            v.addView(TextView(this@DroitActivity).styled(72f, regular, Gravity.CENTER_HORIZONTAL).apply { text = "›"; setTextColor(0xFF9A9CA1.toInt()) },
                LinearLayout.LayoutParams(px(84f), -2))
            return v
        }
    }

    // --- Article ---

    private fun article(d: CodesDb, p: Page.Article) {
        val a = d.article(p.id) ?: return
        head.text = "${a.codeTitle}  ›  ${a.section}"
        foot.setText(R.string.law_article_help)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(70f), px(40f), px(70f), px(40f))
        }
        column.addView(TextView(this).styled(50f, medium).apply { text = name(a.num) })
        column.addView(TextView(this).styled(26f, regular).apply {
            text = getString(R.string.law_since, day(a.since)); setTextColor(0xFF8F9196.toInt()); setPadding(0, px(10f), 0, px(34f))
        })
        a.body.split('\n').forEach { line ->
            column.addView(TextView(this).styled(37f, regular).apply {
                text = line; maxLines = Int.MAX_VALUE; setLineSpacing(0f, 1.3f); setPadding(0, 0, 0, px(22f))
            })
        }
        val s = ScrollView(this).apply {
            background = GradientDrawable().apply { setColor(0xFF0D0E10.toInt()); cornerRadius = 10 * k }
            clipToOutline = true
            isFocusableInTouchMode = true
            defaultFocusHighlightEnabled = false
            addView(column)
        }
        stage.place(s, 84f, 170f, 1752f, 800f)
        s.requestFocus()
        scroll = s
    }

    private fun neighbour(step: Int) {
        val p = pages.last() as? Page.Article ?: return
        val d = db ?: return
        val here = d.article(p.id) ?: return
        val next = d.article(p.id + step) ?: return
        if (next.code == here.code) { p.id = next.id; build() }
    }

    // --- Recherche ---

    private val letters = listOf("1234567890", "azertyuiop", "qsdfghjklm", "wxcvbn-'.")

    private fun search(p: Page.Search) {
        head.setText(R.string.law_search_title)
        field = TextView(this).styled(38f, regular).apply {
            background = GradientDrawable().apply { setColor(0xFF15181B.toInt()); cornerRadius = 10 * k; setStroke(px(2f).coerceAtLeast(1), 0xFF3A3C40.toInt()) }
            setPadding(px(30f), 0, px(20f), 0)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
        }
        stage.place(field!!, 84f, 170f, 690f, 92f)
        val keys = mutableListOf<View>()
        fun key(label: String, x: Float, y: Float, w: Float, run: () -> Unit) {
            val i = keys.size
            val b = buttonAt(label, x, y, w, 78f, 34f) { p.key = i; p.inResults = false; run() }
            keys += b
        }
        letters.forEachIndexed { y, line -> line.forEachIndexed { x, c -> key(c.toString(), 84f + x * 69, 290f + y * 86, 63f) { type(p, c) } } }
        key(getString(R.string.law_space), 84f, 634f, 330f) { type(p, ' ') }
        key(getString(R.string.law_erase), 420f, 634f, 174f) { p.query = p.query.dropLast(1); changed(p) }
        key(getString(R.string.law_clear), 600f, 634f, 174f) { p.query = ""; changed(p) }
        stage.place(TextView(this).styled(27f, regular).apply {
            setText(R.string.law_keyboard_tip); setTextColor(0xFF8F9196.toInt()); setLineSpacing(0f, 1.2f)
        }, 84f, 730f, 690f, 90f)
        count = TextView(this).styled(30f, regular).apply { setTextColor(MUTED); maxLines = 1 }
        stage.place(count!!, 830f, 170f, 1006f, 44f)
        keys[p.key].requestFocus()
        changed(p, delay = 0)
    }

    private fun type(p: Page.Search, c: Char) {
        if (p.query.length < 60) p.query += c
        changed(p)
    }

    private fun changed(p: Page.Search, delay: Long = 250) {
        val q = p.query.trim()
        field?.apply {
            text = if (p.query.isEmpty()) getString(R.string.law_hint) else p.query + "|"
            setTextColor(if (p.query.isEmpty()) 0xFF7D7F84.toInt() else Color.WHITE)
        }
        val mine = ++token
        if (q.length < 2) {
            count?.setText(R.string.law_type_more)
            showHits(p, emptyList())
            return
        }
        count?.setText(R.string.law_searching)
        val d = db ?: return
        main.postDelayed({
            if (mine == token) worker.execute {
                val hits = try { d.search(q, LIMIT) } catch (_: Exception) { emptyList() }
                main.post {
                    if (mine == token && !isDestroyed) {
                        val n = if (hits.size >= LIMIT) "$LIMIT+" else hits.size.toString()
                        count?.text = resources.getQuantityString(R.plurals.law_results, hits.size, n)
                        showHits(p, hits)
                    }
                }
            }
        }, delay)
    }

    private fun showHits(p: Page.Search, hits: List<CodesDb.Hit>) {
        results?.let(stage::removeView)
        results = null
        if (hits.isEmpty()) return
        val rows = hits.map { h -> Row("${h.num.ifEmpty { "Article" }} · ${h.code}", h.excerpt) {} }
        val v = listView(rows, 122f)
        v.setOnItemClickListener { _, _, i, _ -> p.selected = i; p.inResults = true; go(Page.Article(hits[i].id)) }
        stage.place(v, 830f, 225f, 1006f, fit(rows.size, 122f, 760f))
        results = v
        if (p.inResults) {
            v.requestFocus()
            v.setSelection(p.selected.coerceAtMost(rows.lastIndex))
        }
    }

    // --- Touches ---

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        when (val p = pages.last()) {
            is Page.Article -> scroll?.let { s ->
                val used = e.keyCode in listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)
                if (used && e.action == KeyEvent.ACTION_DOWN) when (e.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> s.smoothScrollBy(0, -px(260f))
                    KeyEvent.KEYCODE_DPAD_DOWN -> s.smoothScrollBy(0, px(260f))
                    KeyEvent.KEYCODE_DPAD_LEFT -> if (e.repeatCount == 0) neighbour(-1)
                    KeyEvent.KEYCODE_DPAD_RIGHT -> if (e.repeatCount == 0) neighbour(1)
                }
                if (used) return true
            }
            is Page.Search -> {
                if (e.keyCode == KeyEvent.KEYCODE_DEL && p.query.isNotEmpty()) {
                    if (e.action == KeyEvent.ACTION_DOWN) { p.inResults = false; p.query = p.query.dropLast(1); changed(p) }
                    return true
                }
                val c = e.unicodeChar
                if (c >= 32 && c and KeyCharacterMap.COMBINING_ACCENT == 0 && !e.isCtrlPressed && !e.isMetaPressed) {
                    if (e.action == KeyEvent.ACTION_DOWN) { p.inResults = false; type(p, c.toChar()) }
                    return true
                }
            }
            else -> Unit
        }
        return super.dispatchKeyEvent(e)
    }

    private companion object { const val LIMIT = 200 }
}
