package com.mihaicrisan.busucluj.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether the phone's default network can carry traffic, so a lost network shows
 * as offline in seconds instead of after the socket's 30 s silence timeout.
 * Usable means INTERNET, not VALIDATED: a network whose connectivity check is
 * blocked would read as offline while the backend answers, and a captive portal
 * still turns offline through the socket's own grace.
 */
class NetworkMonitor(context: Context) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val _isUsable = MutableStateFlow(connectivity.hasUsableNetwork())
    val isUsable: StateFlow<Boolean> = _isUsable.asStateFlow()
    private val _isValidated = MutableStateFlow(connectivity.getNetworkCapabilities(connectivity.activeNetwork).isValidated)

    /** Android's own check got through: only then is an extra connection attempt worth making. */
    val isValidated: StateFlow<Boolean> = _isValidated.asStateFlow()
    private val _networkInterface = MutableStateFlow(connectivity.getNetworkCapabilities(connectivity.activeNetwork).networkInterface)

    /** What carries the default network's traffic, for transport reports. */
    val networkInterface: StateFlow<NetworkInterface> = _networkInterface.asStateFlow()

    private var defaultNetwork: Network? = null

    init {
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                defaultNetwork = network
                _isUsable.value = capabilities.isUsable
                _isValidated.value = capabilities.isValidated
                _networkInterface.value = capabilities.networkInterface
            }

            override fun onLost(network: Network) {
                if (network != defaultNetwork) return
                defaultNetwork = null
                _isUsable.value = false
                _isValidated.value = false
                _networkInterface.value = NetworkInterface.NONE
            }
        })
    }
}

fun ConnectivityManager.hasUsableNetwork(): Boolean = getNetworkCapabilities(activeNetwork).isUsable

private val NetworkCapabilities?.isValidated get() = isUsable && this?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

private val NetworkCapabilities?.isUsable get() = this?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

enum class NetworkInterface { WIFI, CELLULAR, WIRED, OTHER, NONE }

/** Wi-Fi before cellular: a VPN also lists what it runs over. */
fun networkInterface(usable: Boolean, hasTransport: (Int) -> Boolean): NetworkInterface = when {
    !usable -> NetworkInterface.NONE
    hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkInterface.WIFI
    hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkInterface.CELLULAR
    hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkInterface.WIRED
    else -> NetworkInterface.OTHER
}

private val NetworkCapabilities?.networkInterface get() = networkInterface(isUsable) { this?.hasTransport(it) == true }
