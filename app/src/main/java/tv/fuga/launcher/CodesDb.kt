package tv.fuga.launcher

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.Closeable
import java.io.File
import java.util.zip.GZIPInputStream

/** Codes français hors ligne, en lecture seule. Voir tools/legi/build.py pour leur fabrication. */
class CodesDb private constructor(private val db: SQLiteDatabase) : Closeable {
    class Code(val id: Int, val title: String, val root: Int)
    /** Une section ([article] faux) ou un article, dans l'ordre du code. */
    class Entry(val id: Int, val article: Boolean, val title: String, val count: Int, val excerpt: String)
    class Article(val id: Int, val code: Int, val codeTitle: String, val section: String, val num: String, val since: String, val body: String)
    class Hit(val id: Int, val num: String, val code: String, val excerpt: String)

    /** Date des textes, au format AAAA-MM-JJ. */
    val date: String = rows("SELECT v FROM meta WHERE k='date'") { it.getString(0) }.first()
    val codes: List<Code> = rows("SELECT id,title,root FROM code ORDER BY id") { Code(it.getInt(0), it.getString(1), it.getInt(2)) }

    private fun <T> rows(sql: String, vararg args: Any, map: (Cursor) -> T): List<T> =
        db.rawQuery(sql, args.map { it.toString() }.toTypedArray()).use { c ->
            val out = ArrayList<T>(c.count)
            while (c.moveToNext()) out += map(c)
            out
        }

    fun children(node: Int): List<Entry> = rows(
        "SELECT id,0,title,n,'',pos FROM node WHERE parent=CAST(? AS INTEGER) " +
            "UNION ALL SELECT id,1,num,0,substr(body,1,160),pos FROM art WHERE node=CAST(? AS INTEGER) ORDER BY 6", node, node
    ) { Entry(it.getInt(0), it.getInt(1) == 1, it.getString(2), it.getInt(3), it.getString(4).replace('\n', ' ')) }

    fun article(id: Int): Article? = rows(
        "SELECT a.id,a.code,c.title,n.title,a.num,a.since,a.body FROM art a JOIN code c ON c.id=a.code " +
            "JOIN node n ON n.id=a.node WHERE a.id=CAST(? AS INTEGER)", id
    ) { Article(it.getInt(0), it.getInt(1), it.getString(2), it.getString(3), it.getString(4), it.getString(5), it.getString(6)) }.firstOrNull()

    /** Numéro exact d'abord, puis articles contenant tous les mots. */
    fun search(q: String, limit: Int): List<Hit> {
        val ids = LinkedHashSet<Int>()
        LawQuery.articleKey(q)?.let { k ->
            ids += rows("SELECT id FROM art WHERE numkey=? ORDER BY id", k) { it.getInt(0) }
            ids += rows("SELECT id FROM art WHERE numkey>? AND numkey<? ORDER BY numkey LIMIT $limit", k, "$k~") { it.getInt(0) }
        }
        LawQuery.match(q)?.let { m ->
            ids += rows("SELECT docid FROM fts WHERE fts MATCH ? LIMIT $limit", m) { it.getInt(0) }
        }
        if (ids.isEmpty()) return emptyList()
        val kept = ids.take(limit)
        val found = rows(
            "SELECT a.id,a.num,c.title,a.body FROM art a JOIN code c ON c.id=a.code WHERE a.id IN (${kept.joinToString(",")})"
        ) { Hit(it.getInt(0), it.getString(1), it.getString(2), LawQuery.snippet(it.getString(3), q)) }.associateBy { it.id }
        return kept.mapNotNull(found::get)
    }

    override fun close() = db.close()

    companion object {
        private fun file(c: Context) = File(c.filesDir, "codes-${c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode}.db")

        fun isReady(c: Context) = file(c).exists()

        /** Décompresse la base à la première ouverture de chaque version, puis l'ouvre. À appeler hors de l'écran. */
        fun open(c: Context): CodesDb {
            val f = file(c)
            if (!f.exists()) {
                c.filesDir.listFiles { x -> x.name.startsWith("codes") }?.forEach { it.delete() }
                val tmp = File(c.filesDir, "codes.tmp")
                try {
                    GZIPInputStream(c.assets.open("codes.bin"), 1 shl 16).use { i -> tmp.outputStream().use { i.copyTo(it, 1 shl 16) } }
                    check(tmp.renameTo(f))
                } finally {
                    tmp.delete()
                }
            }
            return CodesDb(SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS))
        }
    }
}
