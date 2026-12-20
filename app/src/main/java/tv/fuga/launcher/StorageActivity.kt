package tv.fuga.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.storage.StorageManager
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import java.util.concurrent.Executors

/** Détail de la mémoire et nettoyage rapide. */
class StorageActivity : StageActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var parts: Storage.Parts? = null
    private var note: String? = null
    private var before = 0L
    /** Reprend le nettoyage après l'autorisation d'accès aux fichiers. */
    private var resumeClean = false
    private var clean: View? = null
    private var details: View? = null

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (overlay != null) closeOverlay() else finish() }

    override fun restoreFocus() { clean?.requestFocus() }

    override fun onDestroy() { main.removeCallbacksAndMessages(null); worker.shutdown(); super.onDestroy() }

    override fun onResume() {
        super.onResume()
        measure()
        if (resumeClean) { resumeClean = false; if (Storage.canRead(this)) cleanUp() }
    }

    private fun measure() = worker.execute {
        val p = try { Storage.parts(this) } catch (e: Exception) { Log.w("FUGA", "Mesure impossible : $e"); null }
        main.post { parts = p; if (overlay == null && clean != null) build() }
    }

    override fun build() {
        plainStage(68f)
        val used = Storage.usedPercent(this)
        stage.place(TextView(this).styled(40f, regular).apply { setText(R.string.f_storage); maxLines = 1 }, 560f, 52f, 600f, 60f)
        stage.place(TextView(this).styled(30f, regular, Gravity.END).apply {
            text = getString(R.string.s_free, Storage.size(this@StorageActivity, Storage.free()), Storage.size(this@StorageActivity, Storage.total(this@StorageActivity)))
            setTextColor(MUTED); fit()
        }, 1100f, 52f, 580f, 60f)
        stage.place(bar(this, k, used), 560f, 126f, 1120f, 44f)
        stage.place(TextView(this).styled(40f, regular, Gravity.END).apply { text = getString(R.string.percent, used); maxLines = 1 }, 1690f, 118f, 146f, 60f)

        val p = parts
        listOf(
            Triple(0xFFF5911E, R.string.s_stream, p?.streaming), Triple(0xFF1583F0, R.string.s_apps, p?.apps),
            Triple(0xFF2ECC71, R.string.s_messages, p?.messages), Triple(0xFF9B6BB0, R.string.f_library, p?.library),
            Triple(0xFFA9ABB3, R.string.s_other, p?.other)
        ).forEachIndexed { i, (color, label, value) ->
            val y = 290f + i * 112
            stage.place(View(this).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color.toInt()) } }, 100f, y + 11, 38f, 38f)
            stage.place(TextView(this).styled(40f, regular).apply { setText(label); fit() }, 174f, y, 640f, 60f)
            stage.place(TextView(this).styled(40f, regular, Gravity.END).apply { text = value?.let { getString(R.string.percent, it) } ?: "–"; maxLines = 1 }, 820f, y, 200f, 60f)
        }

        stage.place(View(this).apply { background = GradientDrawable().apply { setColor(0xFF1B1D21.toInt()); cornerRadius = 16 * k } }, 1120f, 280f, 716f, 430f)
        stage.place(TextView(this).styled(40f, regular).apply { setText(R.string.s_keep); setLineSpacing(0f, 1.25f); fit(2) }, 1170f, 320f, 616f, 140f)
        val c = focusable(FrameLayout(this), buttonBackground())
        c.contentDescription = getString(R.string.s_clean)
        c.place(image(R.drawable.f_trash), 90f, 34f, 50f, 50f)
        c.place(TextView(this).styled(38f, regular).apply { setText(R.string.s_clean); fit() }, 170f, 20f, 420f, 80f)
        c.setOnClickListener { askClean() }
        stage.place(c, 1170f, 540f, 616f, 120f)
        clean = c
        stage.place(TextView(this).styled(30f, regular, Gravity.START).apply {
            text = note ?: getString(R.string.s_note)
            setLineSpacing(0f, 1.25f); setTextColor(MUTED); fit(3)
        }, 1120f, 730f, 716f, 140f)
        details = null
        if (p == null) {
            val d = buttonAt(getString(R.string.s_details), 1120f, 890f, 716f, 92f) {
                dialog(getString(R.string.s_details), getString(R.string.s_details_text),
                    getString(R.string.allow) to {
                        openAndroid(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:$packageName")), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }, getString(R.string.cancel) to {})
            }
            details = d
            c.nextFocusDownId = d.id
            d.nextFocusUpId = c.id
            d.nextFocusDownId = d.id
            d.nextFocusLeftId = d.id
            d.nextFocusRightId = d.id
        } else c.nextFocusDownId = c.id
        c.nextFocusUpId = c.id
        c.nextFocusLeftId = c.id
        c.nextFocusRightId = c.id
        if (overlay == null) c.requestFocus()
    }

    // --- Nettoyage ---

    private fun askClean() {
        if (Build.VERSION.SDK_INT >= 30 && !Storage.canRead(this)) {
            dialog(getString(R.string.f_access), getString(R.string.f_access_text),
                getString(R.string.allow) to { resumeClean = true; FilesActivity.askAccess(this) }, getString(R.string.cancel) to {})
        } else cleanUp()
    }

    /** Vide ce que FUGA a téléchargé, puis demande à Android de vider les caches des applis (il le confirme). */
    private fun cleanUp() {
        before = Storage.free()
        if (!Installer.busy) cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                @Suppress("DEPRECATION")
                startActivityForResult(Intent(StorageManager.ACTION_CLEAR_APP_CACHE), CLEAN)
                return
            } catch (e: Exception) { Log.w("FUGA", "Nettoyage Android absent : $e") }
        }
        finished()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(code, result, data)
        if (code != CLEAN) return
        Log.i("FUGA", "Nettoyage Android : réponse $result")
        if (result == Activity.RESULT_OK) main.postDelayed(::finished, 1200)
    }

    private fun finished() {
        val freed = Storage.free() - before
        note = if (freed < 1_000_000) getString(R.string.s_nothing) else getString(R.string.s_done, Storage.size(this, freed))
        build()
        measure()
    }

    companion object {
        private const val CLEAN = 7

        /** Barre bleue arrondie, remplie à [percent] %. */
        fun bar(c: Context, k: Float, percent: Int) = View(c).apply {
            val track = GradientDrawable().apply { setColor(0xFF2B2D31.toInt()); cornerRadius = 22 * k }
            val fill = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFF1583F0.toInt(), 0xFF5FB0FF.toInt())).apply { cornerRadius = 22 * k }
            val clip = ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL).apply { level = percent.coerceIn(0, 100) * 100 }
            background = LayerDrawable(arrayOf(track, clip))
        }
    }
}
