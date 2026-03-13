package network

/**
 * Factory for creating platform-specific NetworkMonitor instances.
 *
 * Use this factory to get the appropriate NetworkMonitor implementation
 * for the current platform (Android/iOS).
 */
expect class NetworkMonitorFactory() {
    /**
     * Create a NetworkMonitor instance for the current platform.
     *
     * @return Platform-specific NetworkMonitor implementation
     */
    fun create(): NetworkMonitor
}