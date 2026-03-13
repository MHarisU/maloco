package network

/**
 * iOS implementation of NetworkMonitorFactory.
 */
actual class NetworkMonitorFactory {
    /**
     * Create an IosNetworkMonitor.
     *
     * @return IosNetworkMonitor instance
     */
    actual fun create(): NetworkMonitor {
        return IosNetworkMonitor()
    }
}