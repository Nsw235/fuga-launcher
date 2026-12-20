package tv.fuga.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Choix du lien le plus récent dans une page de téléchargement. Testable sans Android. */
object Links {
    private fun numbers(s: String) = Regex("\\d+").findAll(s).map { it.value.toBigInteger() }.toList()

    /** Remet à plat les liens écrits dans du HTML ou du JSON. */
    fun plain(page: String) = page.replace("\\/", "/").replace("\\u0026", "&").replace("&amp;", "&")

    fun newest(page: String, pattern: String): String? =
        Regex(pattern).findAll(page).map { it.value }.distinct().maxWithOrNull { a, b ->
            val x = numbers(a)
            val y = numbers(b)
            (0 until minOf(x.size, y.size)).map { x[it].compareTo(y[it]) }.firstOrNull { it != 0 } ?: x.size.compareTo(y.size)
        }
}

/** Une appli du catalogue FUGA (assets/catalogue.json). */
class CatalogueApp(j: JSONObject) {
    val id: String = j.getString("id")
    val name: String = j.getString("name")
    val cat: String = j.getString("cat")
    val packages = strings(j.getJSONArray("packages"))
    val certs = j.optJSONArray("certs")?.let(::strings).orEmpty()
    val site: String? = j.optString("site").ifEmpty { null }
    private val onPlay = j.optBoolean("play", true)
    private val source: JSONObject? = j.optJSONObject("source")
    private val app = ExternalApp(name, 0, *packages.toTypedArray())

    val description = when (id) {
        "brave" -> R.string.d_brave
        "tor" -> R.string.d_tor
        "stremio" -> R.string.d_stremio
        "telegram" -> R.string.d_telegram
        "signal" -> R.string.d_signal
        "proton" -> R.string.d_proton
        "smarttube" -> R.string.d_smarttube
        "airscreen" -> R.string.d_airscreen
        "kiwix" -> R.string.d_kiwix
        "mpg" -> R.string.d_mpg
        "osm" -> R.string.d_osm
        "playstation" -> R.string.d_playstation
        "whatsapp" -> R.string.d_whatsapp
        "molotov" -> R.string.d_molotov
        "pluto" -> R.string.d_pluto
        "francetv" -> R.string.d_francetv
        "tf1" -> R.string.d_tf1
        "m6" -> R.string.d_m6
        "arte" -> R.string.d_arte
        "lichess" -> R.string.d_lichess
        else -> R.string.d_strategy
    }

    fun installed(c: Context) = app.installedPackage(c)
    fun launch(c: Context) = app.intent(c)

    /** Fiche Play Store, si le Play Store est présent et actif. */
    fun playIntent(c: Context): Intent? {
        if (!onPlay) return null
        return Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${packages.first()}"))
            .setPackage("com.android.vending").takeIf { it.resolveActivity(c.packageManager) != null }
    }

    private fun wanted(): String? {
        val s = source ?: return null
        val abi = Build.SUPPORTED_ABIS.firstOrNull { s.has(it) }
        return if (abi != null) s.getString(abi) else s.optString("any").ifEmpty { null }
    }

    /** Vrai si l'éditeur propose un fichier pour cette clé et que sa signature est connue. */
    val direct get() = wanted() != null && certs.isNotEmpty()

    /** Adresse du fichier chez l'éditeur. Même logique que tools/catalogue/check.py. */
    fun resolve(): String {
        val s = source!!
        val want = wanted()!!
        return when (s.getString("type")) {
            "direct" -> want
            "json" -> JSONObject(read(want)).getString(s.getString("field"))
            "github" -> try { githubApi(s.getString("url"), Regex(want)) } catch (e: Exception) {
                // L'API limite le nombre de demandes par adresse Internet : la page publique prend le relais.
                Log.w("FUGA", "API GitHub indisponible pour $id : $e")
                githubPage(s.getString("url"), Regex(want))
            }
            else -> URL(URL(s.getString("url")), Links.newest(Links.plain(read(s.getString("url"))), want)!!).toString()
        }
    }

    private fun githubApi(url: String, name: Regex): String {
        val releases = JSONArray(read(url))
        return (0 until releases.length()).map(releases::getJSONObject)
            .filter { !it.optBoolean("prerelease") && !it.optBoolean("draft") }
            .flatMap { r -> r.getJSONArray("assets").let { a -> (0 until a.length()).map(a::getJSONObject) } }
            .first { name.containsMatchIn(it.getString("name")) }.getString("browser_download_url")
    }

    private fun githubPage(api: String, name: Regex): String {
        val repo = api.substringAfter("/repos/").substringBefore("/releases")
        val latest = connect("https://github.com/$repo/releases/latest")
        val tag = try { latest.inputStream.close(); latest.url.path.substringAfter("/releases/tag/", "") } finally { latest.disconnect() }
        check(tag.isNotEmpty())
        val page = Links.plain(read("https://github.com/$repo/releases/expanded_assets/$tag"))
        return Regex("/$repo/releases/download/[^\"]+").findAll(page).map { it.value }
            .first { name.containsMatchIn(Uri.decode(it.substringAfterLast('/'))) }.let { "https://github.com$it" }
    }

    private fun read(url: String) = connect(url).run { try { inputStream.bufferedReader().readText() } finally { disconnect() } }

    companion object {
        private fun strings(a: JSONArray) = (0 until a.length()).map(a::getString)

        fun load(c: Context): List<CatalogueApp> {
            val text = c.assets.open("catalogue.json").bufferedReader().use { it.readText() }
            val a = JSONObject(text).getJSONArray("apps")
            return (0 until a.length()).map { CatalogueApp(a.getJSONObject(it)) }
        }

        fun connect(url: String): HttpURLConnection {
            require(url.startsWith("https://"))
            return (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) FUGA")
            }
        }
    }
}
