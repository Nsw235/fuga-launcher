package tv.fuga.launcher

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Téléchargement chez l'éditeur, contrôle du nom et de la signature, puis installation.
 * Android demande toujours la confirmation finale.
 */
object Installer {
    enum class Phase { WAITING, DOWNLOADING, CHECKING, CONFIRM }
    enum class Problem { NETWORK, SPACE, SIGNATURE, SYSTEM }
    class State(val phase: Phase, val percent: Int = 0)
    class Failure(val app: CatalogueApp, val problem: Problem, val megabytes: Int = 0)

    private class Refused(val problem: Problem, val megabytes: Int = 0) : Exception()
    private class Stopped : Exception()

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val states = HashMap<String, State>()
    private val jobs = HashMap<String, CatalogueApp>()
    private val stopped = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Écran du catalogue, quand il est visible. */
    var onChange: (() -> Unit)? = null
    var failure: Failure? = null
    /** Demande de confirmation d'Android, à afficher par l'écran du catalogue. */
    var confirm: Intent? = null

    fun state(app: CatalogueApp) = states[app.id]
    val busy get() = states.isNotEmpty()

    private fun set(app: CatalogueApp, s: State?) = main.post {
        if (s == null) { states.remove(app.id); jobs.remove(app.id) } else states[app.id] = s
        onChange?.invoke()
    }

    fun stop(app: CatalogueApp) { stopped += app.id }

    fun start(context: Context, app: CatalogueApp) {
        if (states.containsKey(app.id)) return
        val c = context.applicationContext
        stopped -= app.id
        states[app.id] = State(Phase.WAITING)
        jobs[app.id] = app
        onChange?.invoke()
        worker.execute {
            val file = File(c.cacheDir, "${app.id}.apk")
            try {
                download(c, app, file)
                set(app, State(Phase.CHECKING, 100))
                val pkg = check(c, app, file)
                commit(c, app, pkg, file)
                set(app, State(Phase.CONFIRM, 100))
            } catch (_: Stopped) {
                set(app, null)
            } catch (e: Exception) {
                Log.w("FUGA", "Installation de ${app.id} impossible : $e", e)
                val r = e as? Refused ?: Refused(if (e is IOException) Problem.NETWORK else Problem.SYSTEM)
                fail(app, r.problem, r.megabytes)
            } finally {
                file.delete()
            }
        }
    }

    private fun fail(app: CatalogueApp, p: Problem, mb: Int = 0) {
        main.post { failure = Failure(app, p, mb) }
        set(app, null)
    }

    private fun download(c: Context, app: CatalogueApp, file: File) {
        fun live() { if (app.id in stopped) throw Stopped() }
        live()
        set(app, State(Phase.DOWNLOADING, 0))
        val url = try { app.resolve() } catch (e: IOException) { throw e } catch (e: Exception) { Log.w("FUGA", "Source de ${app.id}", e); throw Refused(Problem.NETWORK) }
        val h = CatalogueApp.connect(url)
        try {
            if (h.responseCode != 200) Log.w("FUGA", "${app.id} : réponse ${h.responseCode}")
            if (h.responseCode != 200) throw Refused(Problem.NETWORK)
            val size = h.contentLengthLong
            // Il faut la place du fichier, de sa copie pour Android et de l'appli installée.
            val need = size * 3
            if (size > 0 && c.cacheDir.usableSpace < need) throw Refused(Problem.SPACE, ((need - c.cacheDir.usableSpace) / 1_000_000 + 1).toInt())
            var done = 0L
            var shown = 0
            h.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        live()
                        out.write(buf, 0, n)
                        done += n
                        val p = if (size > 0) (done * 100 / size).toInt() else 0
                        if (p != shown) { shown = p; set(app, State(Phase.DOWNLOADING, p)) }
                    }
                }
            }
            if (size > 0 && done != size) throw Refused(Problem.NETWORK)
        } finally {
            h.disconnect()
        }
    }

    /** Renvoie le nom du paquet, ou refuse le fichier s'il ne vient pas de l'éditeur attendu. */
    private fun check(c: Context, app: CatalogueApp, file: File): String {
        val info: PackageInfo = c.packageManager.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: throw Refused(Problem.SIGNATURE)
        val signers = info.signingInfo?.apkContentsSigners.orEmpty().map { s ->
            MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
        }
        if (info.packageName !in app.packages || signers.isEmpty() || !app.certs.containsAll(signers)) throw Refused(Problem.SIGNATURE)
        return info.packageName
    }

    private fun commit(c: Context, app: CatalogueApp, pkg: String, file: File) {
        val installer = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(pkg)
            setSize(file.length())
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { s ->
                s.openWrite("base.apk", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out, 1 shl 16) }
                    s.fsync(out)
                }
                val back = Intent(c, InstallReceiver::class.java).putExtra("app", app.id)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                s.commit(PendingIntent.getBroadcast(c, id, back, flags).intentSender)
            }
        } catch (e: Exception) {
            try { installer.abandonSession(id) } catch (_: Exception) { }
            throw if (e is IOException) Refused(Problem.SPACE, 0) else e
        }
    }

    /** Réponse d'Android. */
    fun answer(intent: Intent) {
        val app = jobs[intent.getStringExtra("app")]
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT)
                onChange?.invoke()
            }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> app?.let { set(it, null) }
            PackageInstaller.STATUS_FAILURE_STORAGE -> app?.let { fail(it, Problem.SPACE) }
            else -> app?.let { fail(it, Problem.SYSTEM) }
        }
    }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Installer.answer(intent)
}
