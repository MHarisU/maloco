package network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Unit tests for NetworkMonitor interfaces and base implementation.
 *
 * Tests network status values and monitor interface behavior.
 */
class NetworkMonitorTest {

    /**
     * Mock implementation of BaseNetworkMonitor for testing
     */
    private class TestableNetworkMonitor : BaseNetworkMonitor() {
        fun setNetworkStatus(status: NetworkStatus) {
            _networkStatus.value = status
        }
    }

    @Test
    fun testNetworkStatusValues() {
        val statuses = NetworkStatus.values()
        assertEquals(3, statuses.size)
        assertTrue(statuses.contains(NetworkStatus.AVAILABLE))
        assertTrue(statuses.contains(NetworkStatus.UNAVAILABLE))
        assertTrue(statuses.contains(NetworkStatus.UNKNOWN))
    }

    @Test
    fun testNetworkStatusAvailable() {
        assertEquals("AVAILABLE", NetworkStatus.AVAILABLE.name)
    }

    @Test
    fun testNetworkStatusUnavailable() {
        assertEquals("UNAVAILABLE", NetworkStatus.UNAVAILABLE.name)
    }

    @Test
    fun testNetworkStatusUnknown() {
        assertEquals("UNKNOWN", NetworkStatus.UNKNOWN.name)
    }

    @Test
    fun testBaseNetworkMonitorInitialState() {
        val monitor = TestableNetworkMonitor()

        assertEquals(NetworkStatus.UNKNOWN, monitor.networkStatus.value)
    }

    @Test
    fun testBaseNetworkMonitorSetStatus() {
        val monitor = TestableNetworkMonitor()

        monitor.setNetworkStatus(NetworkStatus.AVAILABLE)
        assertEquals(NetworkStatus.AVAILABLE, monitor.networkStatus.value)

        monitor.setNetworkStatus(NetworkStatus.UNAVAILABLE)
        assertEquals(NetworkStatus.UNAVAILABLE, monitor.networkStatus.value)
    }

    @Test
    fun testBaseNetworkMonitorIsAvailable() = kotlinx.coroutines.test.runTest {
        val monitor = TestableNetworkMonitor()

        monitor.setNetworkStatus(NetworkStatus.AVAILABLE)
        assertTrue(monitor.isNetworkAvailable())

        monitor.setNetworkStatus(NetworkStatus.UNAVAILABLE)
        assertFalse(monitor.isNetworkAvailable())

        monitor.setNetworkStatus(NetworkStatus.UNKNOWN)
        assertFalse(monitor.isNetworkAvailable())
    }

    @Test
    fun testBaseNetworkMonitorStartStop() {
        val monitor = TestableNetworkMonitor()

        monitor.setNetworkStatus(NetworkStatus.AVAILABLE)
        monitor.startMonitoring()
        assertEquals(NetworkStatus.UNKNOWN, monitor.networkStatus.value)

        monitor.setNetworkStatus(NetworkStatus.AVAILABLE)
        monitor.stopMonitoring()
        assertEquals(NetworkStatus.UNKNOWN, monitor.networkStatus.value)
    }

    @Test
    fun testNetworkMonitorInterface() {
        // Verify interface methods exist
        val monitor: NetworkMonitor = TestableNetworkMonitor()

        // Test that methods are callable
        monitor.startMonitoring()
        monitor.stopMonitoring()
    }
}