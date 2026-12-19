package tv.fuga.launcher

import android.content.Context
import android.hardware.BatteryState
import android.hardware.input.InputManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.InputDevice

/** Suit l'état réel du réseau, du VPN et de la télécommande. */
class StatusMonitor(context: Context, private val onChange: (Status) -> Unit) {

    data class Status(
        val network: Boolean = false,
        val vpn: Boolean = false,
        val remote: Boolean = false,
        /** Batterie en %, ou null tant que la télécommande ne la transmet pas. */
        val battery: Int? = null,
        val charging: Boolean = false,
    )

    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val im = context.getSystemService(InputManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val networks = mutableSetOf<Network>()
    private val vpns = mutableSetOf<Network>()
    private var status = Status()

    private inner class Tracker(private val set: MutableSet<Network>) : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { set.add(network); publish() }
        override fun onLost(network: Network) { set.remove(network); publish() }
    }

    private var netCallback: Tracker? = null
    private var vpnCallback: Tracker? = null

    private val inputListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(id: Int) = publish()
        override fun onInputDeviceRemoved(id: Int) = publish()
        override fun onInputDeviceChanged(id: Int) = publish()
    }

    private val poll = object : Runnable {
        override fun run() { publish(); main.postDelayed(this, 60_000) }
    }

    fun start() {
        networks.clear(); vpns.clear()
        val net = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        val vpn = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build()
        netCallback = Tracker(networks).also { cm.registerNetworkCallback(net, it, main) }
        vpnCallback = Tracker(vpns).also { cm.registerNetworkCallback(vpn, it, main) }
        im.registerInputDeviceListener(inputListener, main)
        main.post(poll)
    }

    fun stop() {
        netCallback?.let(cm::unregisterNetworkCallback); netCallback = null
        vpnCallback?.let(cm::unregisterNetworkCallback); vpnCallback = null
        im.unregisterInputDeviceListener(inputListener)
        main.removeCallbacks(poll)
    }

    private fun publish() {
        val remotes = InputDevice.getDeviceIds().toList()
            .mapNotNull { InputDevice.getDevice(it) }
            .filter { !it.isVirtual && it.isExternal && it.supportsSource(InputDevice.SOURCE_MOUSE) }
        var level: Int? = null
        var charging = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            remotes.map { it.batteryState }.firstOrNull { it.isPresent && !it.capacity.isNaN() }?.let {
                level = (it.capacity * 100).toInt().coerceIn(0, 100)
                charging = it.status == BatteryState.STATUS_CHARGING
            }
        }
        status = Status(networks.isNotEmpty(), vpns.isNotEmpty(), remotes.isNotEmpty(), level, charging)
        onChange(status)
    }
}
