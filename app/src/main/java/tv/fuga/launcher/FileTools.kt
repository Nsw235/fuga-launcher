package tv.fuga.launcher

import java.io.File
import java.io.IOException

/** Noms, types et copie de fichiers. Testable sans Android. */
object FileTools {
    enum class Kind { FOLDER, VIDEO, AUDIO, IMAGE, TEXT, PDF, DOCUMENT, APP, OTHER }

    class Stopped : Exception()

    private val kinds = mapOf(
        Kind.VIDEO to "mp4 mkv avi mov webm m4v ts mpg mpeg 3gp flv wmv",
        Kind.AUDIO to "mp3 flac ogg opus m4a aac wav wma",
        Kind.IMAGE to "jpg jpeg png gif webp bmp heic heif",
        Kind.TEXT to "txt log md csv json xml srt ini conf",
        Kind.PDF to "pdf",
        Kind.DOCUMENT to "doc docx odt rtf xls xlsx ods ppt pptx odp epub zim",
        Kind.APP to "apk",
    ).flatMap { (kind, list) -> list.split(' ').map { it to kind } }.toMap()

    fun kind(f: File): Kind = if (f.isDirectory) Kind.FOLDER else kinds[f.extension.lowercase()] ?: Kind.OTHER

    /** Nom accepté par les clés USB (FAT32, exFAT). */
    fun safeName(name: String) = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trimEnd('.', ' ').ifEmpty { "_" }

    /** Ne remplace jamais un fichier existant : « film (1).mkv ». */
    fun freeName(dir: File, name: String): File {
        val safe = safeName(name)
        val dot = safe.lastIndexOf('.').takeIf { it > 0 } ?: safe.length
        return generateSequence(0) { it + 1 }
            .map { File(dir, if (it == 0) safe else safe.take(dot) + " ($it)" + safe.drop(dot)) }
            .first { !it.exists() }
    }

    fun size(f: File): Long = f.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /**
     * Copie un fichier ou un dossier. Le résultat n'apparaît sous son vrai nom qu'une fois complet et contrôlé ;
     * en cas d'échec ou d'arrêt, la copie partielle est effacée.
     */
    fun copy(from: File, dir: File, stopped: () -> Boolean, progress: (Long) -> Unit): File {
        val target = freeName(dir, from.name)
        val part = freeName(dir, target.name + ".part")
        var done = 0L
        fun one(a: File, b: File) {
            if (stopped()) throw Stopped()
            if (a.isDirectory) {
                if (!b.mkdir()) throw IOException("dossier refusé")
                for (c in a.listFiles() ?: throw IOException("dossier illisible")) one(c, freeName(b, c.name))
                return
            }
            a.inputStream().use { input ->
                b.outputStream().use { out ->
                    val buf = ByteArray(1 shl 18)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        if (stopped()) throw Stopped()
                        out.write(buf, 0, n)
                        done += n
                        progress(done)
                    }
                    out.fd.sync()
                }
            }
            if (a.length() != b.length()) throw IOException("taille différente")
        }
        try {
            one(from, part)
            if (!part.renameTo(target)) throw IOException("nom refusé")
            return target
        } catch (e: Exception) {
            part.deleteRecursively()
            throw e
        }
    }
}
