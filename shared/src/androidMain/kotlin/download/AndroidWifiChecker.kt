package download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Android implementation of WifiChecker.
 *
 * Uses ConnectivityManager and NetworkCapabilities to check network status.
 */
class AndroidWifiChecker(private val context: Context) : WifiChecker {

    private val connectivityManager: ConnectivityManager by lazy {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    override suspend fun isWifiConnected(): Boolean = withContext(Dispatchers.IO) {
        val network = connectivityManager.activeNetwork ?: return@withContext false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return@withContext false

        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    override suspend fun isUnmeteredConnection(): Boolean = withContext(Dispatchers.IO) {
        val network = connectivityManager.activeNetwork ?: return@withContext false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return@withContext false

        // Check if connection is unmetered (not cellular data)
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}