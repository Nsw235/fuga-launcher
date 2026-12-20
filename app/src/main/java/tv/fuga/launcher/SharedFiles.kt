package tv.fuga.launcher

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileNotFoundException

/** Prête un fichier, en lecture seule, à l'appli choisie pour l'ouvrir. */
class SharedFiles : ContentProvider() {
    override fun onCreate() = true

    private fun file(uri: Uri): File {
        val f = File(uri.path ?: throw FileNotFoundException()).canonicalFile
        // Uniquement la mémoire partagée et les clés USB, jamais les données privées de FUGA.
        if (!f.path.startsWith("/storage/") || !f.isFile) throw FileNotFoundException()
        return f
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("lecture seule")
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = mime(File(uri.path.orEmpty()))

    override fun query(uri: Uri, projection: Array<String>?, s: String?, a: Array<String>?, o: String?): MatrixCursor {
        val f = file(uri)
        val cols = (projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE))
            .filter { it == OpenableColumns.DISPLAY_NAME || it == OpenableColumns.SIZE }
        return MatrixCursor(cols.toTypedArray()).apply {
            addRow(cols.map { if (it == OpenableColumns.SIZE) f.length() else f.name })
        }
    }

    override fun insert(uri: Uri, v: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0

    companion object {
        fun uri(f: File): Uri = Uri.Builder().scheme("content").authority("tv.fuga.launcher.files").path(f.canonicalPath).build()

        fun mime(f: File): String = when (val e = f.extension.lowercase()) {
            "apk" -> "application/vnd.android.package-archive"
            "mkv" -> "video/x-matroska"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(e) ?: "application/octet-stream"
        }
    }
}
