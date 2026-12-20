package tv.fuga.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.io.File
import java.text.Collator
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Fichiers de la clé HDMI et des clés USB. */
class FilesActivity : StageActivity() {
    private class Entry(val file: File, val kind: FileTools.Kind, val detail: String, val size: String?)

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    /** Dossier affiché, ou null sur la page d'accueil des fichiers. */
    private var dir: File? = null
    /** Racine du dossier affiché, et son nom. */
    private var base: File? = null
    private var baseName = ""
    private var entries: List<Entry> = emptyList()
    /** Retient la ligne choisie dans chaque dossier, pour la retrouver au retour. */
    private val spots = HashMap<String, Int>()
    private var rootRow = 0
    private val rows = mutableListOf<View>()
    private val subtitles = mutableListOf<TextView>()
    private var list: ListView? = null
    private var note: TextView? = null
    private val adapter = Rows()
    private var ask = 0
    private var copying: AtomicBoolean? = null

    private val downloads get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    private val documents get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)

    /** Clé USB branchée ou retirée pendant que l'écran est ouvert. */
    private val usb = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val b = base
            if (dir != null && b != null && !b.canRead()) { copying?.set(true); closeOverlay(); dir = null; build() } else if (overlay == null) refresh()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val f = IntentFilter().apply {
            listOf(Intent.ACTION_MEDIA_MOUNTED, Intent.ACTION_MEDIA_UNMOUNTED, Intent.ACTION_MEDIA_EJECT, Intent.ACTION_MEDIA_REMOVED, Intent.ACTION_MEDIA_BAD_REMOVAL).forEach(::addAction)
            addDataScheme("file")
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(usb, f, RECEIVER_EXPORTED) else registerReceiver(usb, f)
    }

    override fun onResume() { super.onResume(); if (overlay == null) refresh() }

    override fun onDestroy() {
        copying?.set(true)
        unregisterReceiver(usb)
        worker.shutdown()
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val d = dir
        when {
            copying != null -> copying?.set(true)
            overlay != null -> closeOverlay()
            d == null -> finish()
            d == base -> { dir = null; build() }
            else -> show(d.parentFile!!)
        }
    }

    override fun restoreFocus() { if (dir != null) list?.requestFocus() else rows.getOrNull(rootRow)?.requestFocus() }

    override fun build() {
        plainStage(68f)
        rows.clear()
        subtitles.clear()
        list = null
        note = null
        stage.place(TextView(this).styled(34f, regular, Gravity.END).apply {
            text = dir?.let { d ->
                (listOf(getString(R.string.screen_files), baseName) + d.relativeTo(base!!).path.split('/').filter { it.isNotEmpty() }).joinToString("  ›  ")
            } ?: getString(R.string.screen_files)
            setTextColor(MUTED)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
        }, 560f, 64f, 1270f, 60f)
        if (dir == null) buildRoot() else buildFolder()
        refresh()
        restoreFocus()
    }

    // --- Page d'accueil ---

    private fun buildRoot() {
        listOf(
            Triple(R.drawable.f_folder, R.string.f_downloads) { enter(downloads, R.string.f_downloads) },
            Triple(R.drawable.f_doc, R.string.f_documents) { enter(documents, R.string.f_documents) },
            Triple(R.drawable.f_usb, R.string.f_usb, ::openUsb),
            Triple(R.drawable.f_book, R.string.f_library, ::openLibrary),
        ).forEachIndexed { i, (icon, label, run) ->
            val v = focusable(FrameLayout(this), rowBackground())
            v.contentDescription = getString(label)
            v.place(image(icon), 38f, 46f, 58f, 58f)
            v.place(TextView(this).styled(40f, regular).apply { setText(label); fit() }, 142f, 24f, 1400f, 56f)
            val sub = TextView(this).styled(28f, regular).apply { setTextColor(0xFFA6A8AD.toInt()); maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
            v.place(sub, 142f, 82f, 1400f, 42f)
            subtitles += sub
            v.place(TextView(this).styled(72f, regular, Gravity.CENTER_HORIZONTAL).apply { text = "›"; setTextColor(0xFF9A9CA1.toInt()) }, 1650f, 20f, 70f, 100f)
            v.setOnClickListener { run() }
            stage.place(v, 84f, 170f + i * 150, 1752f, 148f)
            rows += v
        }
        val used = Storage.usedPercent(this)
        val v = focusable(FrameLayout(this), rowBackground())
        v.contentDescription = getString(R.string.f_storage)
        v.place(TextView(this).styled(40f, regular).apply { setText(R.string.f_storage); maxLines = 1 }, 38f, 18f, 1000f, 60f)
        v.place(StorageActivity.bar(this, k, used), 38f, 98f, 1460f, 44f)
        v.place(TextView(this).styled(40f, regular, Gravity.END).apply { text = getString(R.string.percent, used); maxLines = 1 }, 1520f, 90f, 190f, 60f)
        v.setOnClickListener { startActivity(Intent(this, StorageActivity::class.java)) }
        stage.place(v, 84f, 800f, 1752f, 190f)
        rows += v
        rows.forEachIndexed { i, r ->
            r.nextFocusUpId = rows[(i - 1).coerceAtLeast(0)].id
            r.nextFocusDownId = rows[(i + 1).coerceAtMost(rows.lastIndex)].id
            r.nextFocusLeftId = r.id
            r.nextFocusRightId = r.id
            r.setOnFocusChangeListener { _, has -> if (has) rootRow = i }
        }
    }

    private fun refreshRoot() {
        val ok = Storage.canRead(this)
        val need = getString(R.string.f_need)
        subtitles[2].text = Storage.drives(this).joinToString { "${it.name} · ${Storage.size(this, it.dir.totalSpace)}" }.ifEmpty { getString(R.string.f_usb_none) }
        subtitles[3].setText(R.string.f_library_sub)
        if (!ok) { subtitles[0].text = need; subtitles[1].text = need; return }
        val id = ++ask
        worker.execute {
            val n = listOf(downloads, documents).map { visible(it).size }
            main.post { if (id == ask && dir == null) n.forEachIndexed { i, c -> subtitles[i].text = count(c) } }
        }
    }

    private fun count(n: Int) = resources.getQuantityString(R.plurals.files, n, n.toString())

    private fun openUsb() {
        val drives = Storage.drives(this)
        when {
            drives.isEmpty() -> message(getString(R.string.f_usb_none), getString(R.string.f_usb_none_text))
            !allowed() -> Unit
            drives.size == 1 -> enter(drives[0].dir, R.string.f_usb)
            else -> dialog(getString(R.string.f_usb), "", *drives.take(3).map { d -> d.name to { enter(d.dir, R.string.f_usb) } }.toTypedArray())
        }
    }

    private fun openLibrary() {
        val kiwix = CatalogueApp.load(this).first { it.id == "kiwix" }
        val i = kiwix.launch(this)
        if (i != null) loading { start(i) }
        else dialog(getString(R.string.missing_title, "Kiwix"), getString(R.string.missing_install),
            getString(R.string.app_install) to { ChoiceActivity.install(this, kiwix) }, getString(R.string.close) to {})
    }

    // --- Autorisation ---

    private fun allowed(): Boolean {
        if (Storage.canRead(this)) return true
        dialog(getString(R.string.f_access), getString(R.string.f_access_text),
            getString(R.string.allow) to { askAccess(this) }, getString(R.string.cancel) to {})
        return false
    }

    // --- Dossier ---

    private fun enter(d: File, name: Int) {
        if (!allowed()) return
        d.mkdirs()
        base = d
        baseName = getString(name)
        spots.keys.removeAll { it.startsWith(d.path) }
        show(d)
    }

    private fun show(d: File) { dir = d; entries = emptyList(); build() }

    private fun visible(d: File): List<File> = d.listFiles()?.filter { !it.isHidden && !it.name.endsWith(".part") }.orEmpty()

    private fun buildFolder() {
        stage.clipChildren = true
        val on = shape(0xFF2C2E35.toInt(), Color.WHITE)
        val v = ListView(this).apply {
            adapter = this@FilesActivity.adapter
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
            setOnItemClickListener { _, _, i, _ -> entries.getOrNull(i)?.let { e -> spots[dir!!.path] = i; if (e.kind == FileTools.Kind.FOLDER) show(e.file) else openFile(e) } }
            setOnItemLongClickListener { _, _, i, _ -> entries.getOrNull(i)?.let { e -> spots[dir!!.path] = i; actions(e) }; true }
        }
        list = v
        stage.place(v, 84f, 170f, 1752f, VISIBLE * ROW)
        note = TextView(this).styled(38f, regular, Gravity.CENTER_HORIZONTAL).apply { setTextColor(MUTED); setText(R.string.f_loading) }
            .also { stage.place(it, 84f, 440f, 1752f, 80f) }
        stage.place(TextView(this).styled(26f, regular, Gravity.CENTER_HORIZONTAL).apply { setText(R.string.f_hint); setTextColor(MUTED); fit() }, 84f, 1004f, 1752f, 44f)
    }

    private fun refresh() {
        if (rows.isEmpty() && list == null) return
        val d = dir
        if (d == null) { refreshRoot(); return }
        val id = ++ask
        worker.execute {
            val order = Collator.getInstance(resources.configuration.locales[0])
            val found = visible(d).map { f ->
                val kind = FileTools.kind(f)
                Entry(f, kind, if (kind == FileTools.Kind.FOLDER) count(visible(f).size) else getString(kindName(kind)),
                    if (kind == FileTools.Kind.FOLDER) null else Storage.size(this, f.length()))
            }.sortedWith(compareBy<Entry> { it.kind != FileTools.Kind.FOLDER }.thenBy(order) { it.file.name })
            main.post {
                if (id != ask || dir != d) return@post
                entries = found
                adapter.notifyDataSetChanged()
                note?.visibility = if (found.isEmpty()) View.VISIBLE else View.GONE
                note?.setText(R.string.f_empty)
                list?.apply {
                    layoutParams = layoutParams.apply { height = px(minOf(found.size, VISIBLE).coerceAtLeast(1) * ROW) }
                    if (found.isNotEmpty()) setSelection((spots[d.path] ?: 0).coerceAtMost(found.lastIndex))
                }
            }
        }
    }

    private fun kindName(k: FileTools.Kind) = when (k) {
        FileTools.Kind.VIDEO -> R.string.f_video
        FileTools.Kind.AUDIO -> R.string.f_audio
        FileTools.Kind.IMAGE -> R.string.f_image
        FileTools.Kind.TEXT -> R.string.f_text
        FileTools.Kind.PDF, FileTools.Kind.DOCUMENT -> R.string.f_document
        FileTools.Kind.APP -> R.string.f_app
        else -> R.string.f_other
    }

    private inner class Rows : BaseAdapter() {
        override fun getCount() = entries.size
        override fun getItem(i: Int) = entries[i]
        override fun getItemId(i: Int) = i.toLong()

        override fun getView(i: Int, old: View?, parent: ViewGroup): View {
            val ctx = this@FilesActivity
            val e = entries[i]
            val row = LinearLayout(ctx)
            row.gravity = Gravity.CENTER_VERTICAL
            row.layoutParams = AbsListView.LayoutParams(-1, px(ROW - 2f))
            row.contentDescription = e.file.name
            row.addView(ImageView(ctx).apply {
                setImageResource(when (e.kind) {
                    FileTools.Kind.FOLDER -> R.drawable.f_folder
                    FileTools.Kind.VIDEO, FileTools.Kind.AUDIO -> R.drawable.f_play
                    FileTools.Kind.IMAGE -> R.drawable.f_img
                    else -> R.drawable.f_doc
                })
            }, LinearLayout.LayoutParams(px(58f), px(58f)).apply { leftMargin = px(38f); rightMargin = px(46f) })
            val names = LinearLayout(ctx)
            names.orientation = LinearLayout.VERTICAL
            names.addView(TextView(ctx).styled(40f, regular).apply { text = e.file.name; maxLines = 1; ellipsize = TextUtils.TruncateAt.MIDDLE })
            names.addView(TextView(ctx).styled(28f, regular).apply { text = e.detail; maxLines = 1; setTextColor(0xFFA6A8AD.toInt()); setPadding(0, px(6f), 0, 0) })
            row.addView(names, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(TextView(ctx).styled(if (e.size == null) 72f else 32f, regular, Gravity.END).apply {
                text = e.size ?: "›"; maxLines = 1; setTextColor(0xFF9A9CA1.toInt())
            }, LinearLayout.LayoutParams(px(220f), -2).apply { rightMargin = px(44f) })
            return row
        }
    }

    // --- Ouvrir ---

    private fun openFile(e: Entry) {
        val own = e.kind == FileTools.Kind.IMAGE || e.kind == FileTools.Kind.TEXT || e.kind == FileTools.Kind.PDF
        if (own) { startActivity(ViewerActivity.intent(this, e.file)); return }
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(SharedFiles.uri(e.file), SharedFiles.mime(e.file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { startActivity(view); return } catch (_: Exception) { }
        if (e.kind == FileTools.Kind.VIDEO || e.kind == FileTools.Kind.AUDIO) startActivity(ViewerActivity.intent(this, e.file))
        else message(getString(R.string.open_failed, e.file.name), getString(R.string.f_noapp))
    }

    private fun start(i: Intent) {
        try { startActivity(i) } catch (_: Exception) { message(getString(R.string.open_failed, "Kiwix"), "") }
    }

    // --- Copier, supprimer ---

    private fun actions(e: Entry) {
        val drives = Storage.drives(this)
        val fromUsb = drives.any { e.file.startsWith(it.dir) }
        val buttons = mutableListOf<Pair<String, () -> Unit>>()
        if (fromUsb) buttons += getString(R.string.f_to_stick) to { copy(e, downloads) }
        else if (drives.isNotEmpty()) buttons += getString(R.string.f_to_usb) to { copy(e, drives[0].dir) }
        buttons += getString(R.string.f_delete) to { confirmDelete(e) }
        buttons += getString(R.string.close) to {}
        dialog(e.file.name, listOfNotNull(e.detail, e.size).joinToString(" · "), *buttons.toTypedArray())
    }

    private fun confirmDelete(e: Entry) = dialog(getString(R.string.f_delete_ask, e.file.name), getString(R.string.f_delete_text),
        getString(R.string.cancel) to {},
        getString(R.string.f_delete) to {
            worker.execute {
                val ok = e.file.deleteRecursively()
                MediaScannerConnection.scanFile(applicationContext, arrayOf(e.file.path), null, null)
                main.post { if (!ok) message(getString(R.string.f_delete), getString(R.string.f_delete_bad)); refresh() }
            }
        })

    private fun copy(e: Entry, to: File) {
        val stop = AtomicBoolean(false)
        copying = stop
        val box = panel(430f)
        box.place(TextView(this).styled(46f, medium).apply { setText(R.string.f_copying); fit() }, 50f, 125f, 800f, 64f)
        val name = TextView(this).styled(30f, regular).apply { text = e.file.name; maxLines = 1; ellipsize = TextUtils.TruncateAt.MIDDLE; setTextColor(MUTED) }
        box.place(name, 50f, 190f, 800f, 46f)
        val track = FrameLayout(this)
        box.place(track, 50f, 252f, 800f, 26f)
        fun draw(p: Int) { track.removeAllViews(); track.addView(StorageActivity.bar(this, k, p), FrameLayout.LayoutParams(-1, -1)) }
        draw(0)
        val cancel = focusable(TextView(this).styled(34f, regular, Gravity.CENTER_HORIZONTAL), buttonBackground()).apply {
            setText(R.string.cancel); fit(); setOnClickListener { stop.set(true) }
        }
        box.place(cancel, 50f, 310f, 250f, 84f)
        listOf<(Int) -> Unit>(cancel::setNextFocusLeftId, cancel::setNextFocusRightId, cancel::setNextFocusUpId, cancel::setNextFocusDownId).forEach { it(cancel.id) }
        cancel.requestFocus()
        // Un clic à côté du panneau ne doit pas masquer une copie en cours.
        overlay?.setOnClickListener(null)
        worker.execute {
            var title = R.string.f_copy_bad
            var text: String? = getString(R.string.f_copy_bad_text)
            try {
                val need = FileTools.size(e.file)
                val free = to.usableSpace
                if (need + 10_000_000 > free) text = getString(R.string.f_space, Storage.size(this, free), Storage.size(this, need))
                else {
                    var shown = 0
                    val done = FileTools.copy(e.file, to, stop::get) { n ->
                        val p = if (need > 0) (n * 100 / need).toInt().coerceAtMost(100) else 100
                        if (p != shown) { shown = p; main.post { if (copying === stop) draw(p) } }
                    }
                    MediaScannerConnection.scanFile(applicationContext, arrayOf(done.path), null, null)
                    title = R.string.f_copied
                    text = getString(R.string.f_copied_text, done.name)
                }
            } catch (_: FileTools.Stopped) {
                text = null
            } catch (x: Exception) {
                Log.w("FUGA", "Copie impossible : $x")
                if (e.file.walkTopDown().any { it.isFile && it.length() >= 4_294_967_295 }) text = getString(R.string.f_big)
            }
            main.post {
                if (copying !== stop) return@post
                copying = null
                closeOverlay()
                text?.let { message(getString(title), it) }
            }
        }
    }

    // --- Dessin ---

    private fun shape(fill: Int, stroke: Int) = GradientDrawable().apply {
        setColor(fill); cornerRadius = 10 * k; setStroke(px(4f).coerceAtLeast(1), stroke)
    }

    private fun rowBackground() = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), shape(0xFF2C2E35.toInt(), Color.WHITE))
        addState(intArrayOf(), GradientDrawable().apply { setColor(0xFF0D0F11.toInt()) })
    }

    companion object {
        private const val ROW = 136f
        private const val VISIBLE = 6

        fun askAccess(a: StageActivity) {
            if (Build.VERSION.SDK_INT < 30) {
                a.requestPermissions(arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
                return
            }
            val me = Uri.parse("package:${a.packageName}")
            a.openAndroid(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, me),
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me)
            )
        }
    }
}
