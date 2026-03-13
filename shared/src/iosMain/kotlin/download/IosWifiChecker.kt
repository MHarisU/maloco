package download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Network.NWInterfaceTypeWiFi
import platform.Network.NWInterfaceTypeWiredEthernet
import platform.Network.NWPath
import platform.Network.NWPathMonitor
import platform.Network.nw_path_uses_interface_type
import platform.darwin.dispatch_queue_create
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/**
 * iOS implementation of WifiChecker.
 *
 * Uses NWPathMonitor to check network interface types.
 */
class IosWifiChecker : WifiChecker {

    override suspend fun isWifiConnected(): Boolean = withContext(Dispatchers.Default) {
        suspendCoroutine { continuation ->
            val monitor = NWPathMonitor()

            monitor.pathUpdateHandler = { path ->
                val isWifi = nw_path_uses_interface_type(path, NWInterfaceTypeWiFi)
                monitor.cancel()
                continuation.resume(isWifi)
            }

            val queue = dispatch_queue_create("com.maloco.wifi.checker", null)
            monitor.start(queue)
        }
    }

    override suspend fun isUnmeteredConnection(): Boolean = withContext(Dispatchers.Default) {
        suspendCoroutine { continuation ->
            val monitor = NWPathMonitor()

            monitor.pathUpdateHandler = { path ->
                // Unmetered if using WiFi or Wired Ethernet
                val isUnmetered = nw_path_uses_interface_type(path, NWInterfaceTypeWiFi) ||
                    nw_path_uses_interface_type(path, NWInterfaceTypeWiredEthernet)
                monitor.cancel()
                continuation.resume(isUnmetered)
            }

            val queue = dispatch_queue_create("com.maloco.network.checker", null)
            monitor.start(queue)
        }
    }
}