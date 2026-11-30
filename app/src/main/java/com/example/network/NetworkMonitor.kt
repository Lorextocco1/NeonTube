package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections

class NetworkMonitor(context: Context) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val validNetworks: MutableSet<Network> = Collections.synchronizedSet(mutableSetOf())

    private val _isOnline = MutableStateFlow(checkIsOnlineNow())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val caps = connectivityManager.getNetworkCapabilities(network)
            if (hasInternetTransport(caps)) {
                validNetworks.add(network)
                _isOnline.value = true
            }
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            if (hasInternetTransport(networkCapabilities)) {
                validNetworks.add(network)
            } else {
                validNetworks.remove(network)
            }
            _isOnline.value = validNetworks.isNotEmpty() || checkIsOnlineNow()
        }

        override fun onLost(network: Network) {
            validNetworks.remove(network)
            _isOnline.value = hasAnyOtherValidNetwork(excluding = network)
        }

        override fun onUnavailable() {
            validNetworks.clear()
            _isOnline.value = checkIsOnlineNow()
        }
    }

    init {
        try {
            val active = connectivityManager.activeNetwork
            if (active != null && hasInternetTransport(connectivityManager.getNetworkCapabilities(active))) {
                validNetworks.add(active)
            }
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(request, networkCallback)
        } catch (_: Exception) {
            _isOnline.value = checkIsOnlineNow()
        }
    }

    fun release() {
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
        }
    }

    private fun checkIsOnlineNow(): Boolean {
        return try {
            val active = connectivityManager.activeNetwork ?: return false
            hasInternetTransport(connectivityManager.getNetworkCapabilities(active))
        } catch (_: Exception) {
            false
        }
    }

    private fun hasAnyOtherValidNetwork(excluding: Network): Boolean {
        val snapshot = synchronized(validNetworks) { validNetworks.toList() }
        for (net in snapshot) {
            if (net == excluding) continue
            val caps = try {
                connectivityManager.getNetworkCapabilities(net)
            } catch (_: Exception) {
                null
            }
            if (hasInternetTransport(caps)) {
                return true
            } else {
                validNetworks.remove(net)
            }
        }
        val active = try {
            connectivityManager.activeNetwork
        } catch (_: Exception) {
            null
        }
        return active != null && active != excluding &&
            hasInternetTransport(runCatching { connectivityManager.getNetworkCapabilities(active) }.getOrNull())
    }

    companion object {
        internal fun hasInternetTransport(caps: NetworkCapabilities?): Boolean {
            if (caps == null) return false
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
            return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }
    }
}
