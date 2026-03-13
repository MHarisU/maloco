package network

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.Network.NWPath
import platform.Network.NWPathMonitor
import platform.Network.NWPathStatus
import platform.Network.nw_path_monitor_cancel
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_get_status
import platform.Network.nw_path_status_satisfied
import platform.Network.nw_path_status_unsatisfied
import platform.Network.nw_path_status_unknown
import platform.Foundation.NSOperationQueue

/**
 * iOS implementation of NetworkMonitor using Network.framework.
 *
 * Uses NWPathMonitor for efficient network status monitoring.
 */
@OptIn(ExperimentalForeignApi::class)
class IosNetworkMonitor : BaseNetworkMonitor() {

    private var pathMonitor: NWPathMonitor? = null

    override fun startMonitoring() {
        super.startMonitoring()

        pathMonitor = nw_path_monitor_create()

        pathMonitor?.let { monitor ->
            // Set the update handler
            nw_path_monitor_set_update_handler(monitor) { path ->
                updateNetworkStatus(path)
            }

            // Use the main queue for updates
            nw_path_monitor_set_queue(monitor, NSOperationQueue.mainQueue)

            // Start monitoring
            nw_path_monitor_start(monitor)
        }
    }

    override fun stopMonitoring() {
        super.stopMonitoring()

        pathMonitor?.let { monitor ->
            nw_path_monitor_cancel(monitor)
        }
        pathMonitor = null
    }

    override suspend fun isNetworkAvailable(): Boolean {
        return _networkStatus.value == NetworkStatus.AVAILABLE
    }

    private fun updateNetworkStatus(path: NWPath) {
        val status = nw_path_get_status(path)

        _networkStatus.value = when (status) {
            nw_path_status_satisfied -> NetworkStatus.AVAILABLE
            nw_path_status_unsatisfied -> NetworkStatus.UNAVAILABLE
            else -> NetworkStatus.UNKNOWN
        }
    }
}