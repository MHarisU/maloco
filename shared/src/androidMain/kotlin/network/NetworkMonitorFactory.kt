package network

import android.content.Context

/**
 * Android implementation of NetworkMonitorFactory.
 */
actual class NetworkMonitorFactory {
    /**
     * Create an AndroidNetworkMonitor.
     *
     * Note: Requires a Context to be set before calling create().
     * Use NetworkMonitorFactory.withContext() to create an instance with context.
     */
    actual fun create(): NetworkMonitor {
        // This will throw if context is not provided
        // Use NetworkMonitorFactory.withContext(context) instead
        throw IllegalStateException("Use NetworkMonitorFactory.withContext(context) for Android")
    }

    companion object {
        /**
         * Create a NetworkMonitor with Android Context.
         *
         * @param context Android application context
         * @return AndroidNetworkMonitor instance
         */
        fun withContext(context: Context): NetworkMonitor {
            return AndroidNetworkMonitor(context)
        }
    }
}