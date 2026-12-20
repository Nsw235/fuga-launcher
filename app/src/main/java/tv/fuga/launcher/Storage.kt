package tv.fuga.launcher

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.text.format.Formatter
import java.io.File
import kotlin.math.roundToInt

/** Mesures de la mémoire de la clé HDMI et des clés USB branchées. */
object Storage {
    const val KEEP_FREE = 1_000_000_000L

    /** Parts de l'espace occupé, en %, ou null sans l'accès aux statistiques. */
    class Parts(val streaming: Int, val apps: Int, val messages: Int, val library: Int) {
        val other = (100 - streaming - apps - messages - library).coerceAtLeast(0)
    }

    class Drive(val name: String, val dir: File)

    fun free(): Long = Environment.getDataDirectory().usableSpace

    fun total(c: Context): Long = try {
        c.getSystemService(StorageStatsManager::class.java).getTotalBytes(StorageManager.UUID_DEFAULT)
    } catch (_: Exception) { Environment.getDataDirectory().totalSpace }

    fun usedPercent(c: Context): Int {
        val total = total(c).coerceAtLeast(1)
        return ((total - free()) * 100.0 / total).roundToInt().coerceIn(0, 100)
    }

    fun size(c: Context, bytes: Long): String = Formatter.formatShortFileSize(c, bytes.coerceAtLeast(0))

    fun canRead(c: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else c.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED

    fun canMeasure(c: Context): Boolean {
        val ops = c.getSystemService(AppOpsManager::class.java)
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
    }

    fun drives(c: Context): List<Drive> =
        c.getSystemService(StorageManager::class.java).storageVolumes
            .filter { it.isRemovable && it.state == Environment.MEDIA_MOUNTED }
            .mapNotNull { v -> folder(v)?.let { Drive(v.getDescription(c), it) } }

    private fun folder(v: StorageVolume): File? =
        (if (Build.VERSION.SDK_INT >= 30) v.directory else null) ?: v.uuid?.let { File("/storage/$it") }

    /** Long : à appeler hors de l'écran. */
    fun parts(c: Context): Parts? {
        if (!canMeasure(c)) return null
        val stats = c.getSystemService(StorageStatsManager::class.java)
        val cats = CatalogueApp.load(c).flatMap { a -> a.packages.map { it to a } }.toMap()
        val pm = c.packageManager
        val found = listOf(Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER).flatMap { cat ->
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(cat), 0).map { it.activityInfo.packageName }
        }.toSet() + c.packageName
        val sums = LongArray(4)
        for (pkg in found) {
            val s = try {
                stats.queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, Process.myUserHandle())
            } catch (_: Exception) { continue }
            val all = s.appBytes + s.dataBytes
            val app = cats[pkg]
            when {
                app?.cat == "chat" -> sums[2] += all
                app?.id == "kiwix" -> sums[3] += all
                app?.cat == "stream" || app?.cat == "tv" -> { sums[0] += s.cacheBytes; sums[1] += all - s.cacheBytes }
                else -> sums[1] += all
            }
        }
        val used = (total(c) - free()).coerceAtLeast(1)
        val p = sums.map { (it * 100.0 / used).roundToInt().coerceIn(0, 100) }
        return Parts(p[0], p[1], p[2], p[3])
    }
}
