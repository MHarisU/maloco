package network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Android implementation of NetworkMonitor using ConnectivityManager.
 *
 * @property context Android application context
 */
class AndroidNetworkMonitor(
    private val context: Context
) : BaseNetworkMonitor() {

    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun startMonitoring() {
        super.startMonitoring()

        connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as ConnectivityManager

        val networkRequest = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _networkStatus.value = NetworkStatus.AVAILABLE
            }

            override fun onLost(network: Network) {
                _networkStatus.value = NetworkStatus.UNAVAILABLE
            }

            override fun onUnavailable() {
                _networkStatus.value = NetworkStatus.UNAVAILABLE
            }
        }

        try {
            connectivityManager?.registerNetworkCallback(networkRequest, networkCallback!!)
            // Check current status immediately
            checkCurrentStatus()
        } catch (e: SecurityException) {
            // Handle missing permission
            _networkStatus.value = NetworkStatus.UNKNOWN
        }
    }

    override fun stopMonitoring() {
        super.stopMonitoring()

        try {
            networkCallback?.let { callback ->
                connectivityManager?.unregisterNetworkCallback(callback)
            }
        } catch (e: Exception) {
            // Ignore errors during cleanup
        }

        networkCallback = null
    }

    override suspend fun isNetworkAvailable(): Boolean {
        return try {
            val cm = connectivityManager ?: return false
            val network = cm.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(network) ?: return false

            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (e: SecurityException) {
            false
        }
    }

    private fun checkCurrentStatus() {
        try {
            val cm = connectivityManager ?: return
            val network = cm.activeNetwork
            val capabilities = cm.getNetworkCapabilities(network)

            if (capabilities != null &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                _networkStatus.value = NetworkStatus.AVAILABLE
            } else {
                _networkStatus.value = NetworkStatus.UNAVAILABLE
            }
        } catch (e: SecurityException) {
            _networkStatus.value = NetworkStatus.UNKNOWN
        }
    }
}