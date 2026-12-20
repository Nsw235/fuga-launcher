package tv.fuga.launcher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build

/** Réseau utilisé en ce moment. Le nom du Wi-Fi demande l'autorisation de localisation d'Android. */
class CurrentNetwork private constructor(val name: String, val locked: Boolean) {
    companion object {
        fun canReadName(c: Context) =
            c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

        fun of(c: Context): CurrentNetwork? {
            val cm = c.getSystemService(ConnectivityManager::class.java)
            @Suppress("DEPRECATION")
            val caps = cm.allNetworks.mapNotNull(cm::getNetworkCapabilities)
                .filter { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) }
            if (caps.any { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) }) {
                @Suppress("DEPRECATION")
                val info = c.applicationContext.getSystemService(WifiManager::class.java)?.connectionInfo
                @Suppress("DEPRECATION")
                val ssid = info?.ssid?.removeSurrounding("\"")
                    ?.takeIf { canReadName(c) && it.isNotBlank() && it != WifiManager.UNKNOWN_SSID }
                val locked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info != null &&
                    info.currentSecurityType !in listOf(WifiInfo.SECURITY_TYPE_OPEN, WifiInfo.SECURITY_TYPE_UNKNOWN)
                return CurrentNetwork(ssid ?: c.getString(R.string.setup_net_wifi), locked)
            }
            return if (caps.isEmpty()) null else CurrentNetwork(c.getString(R.string.setup_net_wired), false)
        }
    }
}
