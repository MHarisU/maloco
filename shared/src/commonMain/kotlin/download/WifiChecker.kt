package download

/**
 * Interface for checking WiFi network status.
 *
 * Used to recommend WiFi before downloading large model files.
 * Implementations should check for unmetered connections (WiFi or Ethernet).
 */
interface WifiChecker {
    /**
     * Check if the device is connected to WiFi.
     *
     * @return True if connected to WiFi, false otherwise
     */
    suspend fun isWifiConnected(): Boolean

    /**
     * Check if the connection is unmetered (WiFi or Ethernet).
     *
     * This is more permissive than [isWifiConnected] as it includes
     * Ethernet connections which are also typically unmetered.
     *
     * @return True if on an unmetered connection, false otherwise
     */
    suspend fun isUnmeteredConnection(): Boolean
}