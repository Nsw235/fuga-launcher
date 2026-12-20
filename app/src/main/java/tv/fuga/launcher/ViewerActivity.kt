package tv.fuga.launcher

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.MediaController
import android.widget.ScrollView
import android.widget.TextView
import android.widget.VideoView
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max

/** Lecteur simple : images, textes et PDF ; vidéos et sons quand aucune appli ne sait les lire. */
class ViewerActivity : StageActivity() {
    private val file by lazy { File(intent.getStringExtra("file")!!) }
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var page = 0
    private var pages = 0
    private var position = 0
    private var video: VideoView? = null
    private var failed = false

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (overlay != null && !failed) closeOverlay() else finish() }

    override fun restoreFocus() { if (failed) finish() }

    override fun onPause() { position = video?.currentPosition ?: 0; video?.pause(); super.onPause() }
    override fun onDestroy() { main.removeCallbacksAndMessages(null); worker.shutdown(); super.onDestroy() }

    override fun build() {
        root.removeAllViews()
        root.setBackgroundColor(Color.BLACK)
        stage = FrameLayout(this)
        root.addView(stage, FrameLayout.LayoutParams(-1, -1))
        when (FileTools.kind(file)) {
            FileTools.Kind.IMAGE -> show {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { d, info, _ ->
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val over = max(info.size.width / 1920, info.size.height / 1080)
                    if (over > 1) d.setTargetSampleSize(over)
                }
            }
            FileTools.Kind.PDF -> showPage()
            FileTools.Kind.TEXT -> showText()
            else -> play()
        }
    }

    private fun show(load: () -> Bitmap) {
        worker.execute {
            val b = try { load() } catch (e: Throwable) { Log.w("FUGA", "Lecture impossible : $e"); null }
            main.post {
                if (b == null) { fail(); return@post }
                stage.removeAllViews()
                stage.addView(ImageView(this).apply { setImageBitmap(b); scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = file.name }, FrameLayout.LayoutParams(-1, -1))
                if (pages > 1) stage.addView(TextView(this).styled(30f, medium, Gravity.CENTER_HORIZONTAL).apply {
                    text = "${page + 1} / $pages"; setBackgroundColor(0xB3000000.toInt()); setPadding(px(24f), px(10f), px(24f), px(10f))
                }, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply { rightMargin = px(40f); bottomMargin = px(40f) })
            }
        }
    }

    private fun showPage() = show {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { pdf ->
                pages = pdf.pageCount
                page = page.coerceIn(0, pages - 1)
                pdf.openPage(page).use { p ->
                    val s = minOf(1920f / p.width, 1080f / p.height) * 1.3f
                    Bitmap.createBitmap((p.width * s).toInt().coerceAtLeast(1), (p.height * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(Color.WHITE)
                        p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
        }
    }

    private fun showText() = worker.execute {
        val text = try {
            file.inputStream().use { s ->
                val buf = ByteArray(200_000)
                var n = 0
                while (n < buf.size) { val r = s.read(buf, n, buf.size - n); if (r < 0) break; n += r }
                String(buf, 0, n) + if (n == buf.size) "…" else ""
            }
        } catch (e: Exception) { null }
        main.post {
            if (text == null) { fail(); return@post }
            val scroll = ScrollView(this).apply { isFocusable = true; isFocusableInTouchMode = true; defaultFocusHighlightEnabled = false }
            scroll.addView(TextView(this).styled(34f, regular).apply {
                this.text = text; maxLines = Int.MAX_VALUE; gravity = Gravity.TOP; setLineSpacing(0f, 1.35f); setTextColor(SOFT)
                setPadding(px(160f), px(90f), px(160f), px(90f))
            })
            stage.addView(scroll, FrameLayout.LayoutParams(-1, -1))
            scroll.requestFocus()
        }
    }

    private fun play() {
        val v = VideoView(this)
        video = v
        stage.addView(v, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        v.setMediaController(MediaController(this).also { it.setAnchorView(v) })
        v.setOnErrorListener { _, _, _ -> fail(); true }
        v.setOnCompletionListener { finish() }
        v.setVideoURI(Uri.fromFile(file))
        if (position > 0) v.seekTo(position)
        v.start()
        v.requestFocus()
    }

    private fun fail() {
        failed = true
        stage.visibility = View.VISIBLE
        message(getString(R.string.open_failed, file.name), getString(R.string.f_noapp))
    }

    override fun onKeyDown(code: Int, e: KeyEvent): Boolean {
        if (pages > 1 && overlay == null) {
            val to = when (code) {
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_PAGE_DOWN -> page + 1
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_PAGE_UP -> page - 1
                else -> return super.onKeyDown(code, e)
            }
            if (to in 0 until pages) { page = to; showPage() }
            return true
        }
        return super.onKeyDown(code, e)
    }

    companion object {
        fun intent(c: Context, f: File): Intent = Intent(c, ViewerActivity::class.java).putExtra("file", f.path)
    }
}
