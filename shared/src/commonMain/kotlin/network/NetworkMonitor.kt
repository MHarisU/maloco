package network

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Network connectivity status
 */
enum class NetworkStatus {
    /**
     * Network is available and connected
     */
    AVAILABLE,

    /**
     * Network is unavailable or disconnected
     */
    UNAVAILABLE,

    /**
     * Network status is unknown (checking...)
     */
    UNKNOWN
}

/**
 * Monitor for network connectivity status.
 *
 * Provides real-time network status updates via Kotlin Flow.
 * Implementations should be platform-specific.
 */
interface NetworkMonitor {
    /**
     * Current network status as a StateFlow
     */
    val networkStatus: StateFlow<NetworkStatus>

    /**
     * Check if network is currently available.
     * Convenience method for one-time checks.
     *
     * @return true if network is available
     */
    suspend fun isNetworkAvailable(): Boolean

    /**
     * Start monitoring network status.
     * Implementations should begin listening for connectivity changes.
     */
    fun startMonitoring()

    /**
     * Stop monitoring network status.
     * Clean up any listeners or resources.
     */
    fun stopMonitoring()
}

/**
 * Base implementation of NetworkMonitor with common functionality.
 * Platform-specific implementations should extend this class.
 */
abstract class BaseNetworkMonitor : NetworkMonitor {

    protected val _networkStatus = MutableStateFlow(NetworkStatus.UNKNOWN)

    override val networkStatus: StateFlow<NetworkStatus>
        get() = _networkStatus.asStateFlow()

    override suspend fun isNetworkAvailable(): Boolean {
        return _networkStatus.value == NetworkStatus.AVAILABLE
    }

    override fun startMonitoring() {
        _networkStatus.value = NetworkStatus.UNKNOWN
    }

    override fun stopMonitoring() {
        _networkStatus.value = NetworkStatus.UNKNOWN
    }
}