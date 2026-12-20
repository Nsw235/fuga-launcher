package tv.fuga.launcher

import android.content.Context
import android.content.Intent

/** Une appli externe. Plusieurs noms de paquet possibles : le premier installé est utilisé. */
class ExternalApp(val label: String, val description: Int, vararg val packages: String) {
    fun installedPackage(c: Context): String? = packages.firstOrNull { launchIntent(c, it) != null }

    fun intent(c: Context): Intent? = packages.firstNotNullOfOrNull { launchIntent(c, it) }

    private fun launchIntent(c: Context, pkg: String): Intent? {
        val pm = c.packageManager
        return pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)
    }
}

object Apps {
    val brave = ExternalApp("Brave", 0, "com.brave.browser")
    val tor = ExternalApp("Tor Browser", 0, "org.torproject.torbrowser")
    val protonVpn = ExternalApp("Proton VPN", 0, "ch.protonvpn.android")
    val airScreen = ExternalApp("AirScreen", 0, "com.ionitech.airscreen")
    val stremio = ExternalApp("Stremio", R.string.stremio_desc, "com.stremio.one")
    val smartTube = ExternalApp(
        "SmartTube", R.string.smarttube_desc,
        "org.smarttube.stable", "org.smarttube.beta",
        "com.teamsmart.videomanager.tv", "com.liskovsoft.smarttubetv.beta"
    )
    val telegram = ExternalApp(
        "Telegram", R.string.telegram_desc,
        "org.telegram.messenger", "org.telegram.messenger.web"
    )
    val signal = ExternalApp("Signal", R.string.signal_desc, "org.thoughtcrime.securesms")
}

sealed interface Action {
    class Open(val app: ExternalApp) : Action
    class Choose(val apps: List<ExternalApp>) : Action
    class Screen(val activity: Class<out android.app.Activity>) : Action
    data object Soon : Action
    data object AndroidSettings : Action
}

class Tile(val label: Int, val icon: Int, val action: Action)

/** Les 11 tuiles, dans l'ordre de l'écran (4 par ligne). */
val TILES = listOf(
    Tile(R.string.tile_internet, R.drawable.ic_internet, Action.Open(Apps.brave)),
    Tile(R.string.tile_tor, R.drawable.ic_tor, Action.Open(Apps.tor)),
    Tile(R.string.tile_vpn, R.drawable.ic_vpn, Action.Open(Apps.protonVpn)),
    Tile(R.string.tile_stream, R.drawable.ic_stream, Action.Choose(listOf(Apps.stremio, Apps.smartTube))),
    Tile(R.string.tile_cast, R.drawable.ic_cast, Action.Open(Apps.airScreen)),
    Tile(R.string.tile_games, R.drawable.ic_games, Action.Screen(GamesActivity::class.java)),
    Tile(R.string.tile_messaging, R.drawable.ic_messaging, Action.Choose(listOf(Apps.telegram, Apps.signal))),
    Tile(R.string.tile_droit, R.drawable.ic_droit, Action.Screen(DroitActivity::class.java)),
    Tile(R.string.tile_files, R.drawable.ic_files, Action.Soon),
    Tile(R.string.tile_apps, R.drawable.ic_apps, Action.Screen(CatalogueActivity::class.java)),
    Tile(R.string.tile_settings, R.drawable.ic_settings, Action.AndroidSettings),
)
