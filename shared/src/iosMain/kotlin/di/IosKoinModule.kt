package di

import database.DatabaseDriverFactory
import database.IosDatabaseDriverFactory
import database.MalocoDatabase
import download.FileStorage
import download.IosFileStorage
import download.IosWifiChecker
import download.WifiChecker
import network.NetworkMonitor
import network.NetworkMonitorFactory
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * iOS-specific Koin module initialization.
 *
 * Provides iOS-specific dependencies including:
 * - NetworkMonitor with NWPathMonitor
 * - Database with iOS driver
 * - Platform-specific configurations
 */
object IosKoinModule {

    /**
     * Create the iOS Koin module.
     *
     * @return Koin module with iOS-specific bindings
     */
    fun create(): Module {
        // Create platform-specific instances
        val networkMonitor = NetworkMonitorFactory().create()
        val database = createDatabase()
        val fileStorage = IosFileStorage()
        val wifiChecker = IosWifiChecker()

        return module {
            // NetworkMonitor
            single<NetworkMonitor> { networkMonitor }

            // Database
            single<MalocoDatabase> { database }

            // FileStorage for model downloads
            single<FileStorage> { fileStorage }

            // WifiChecker for WiFi status
            single<WifiChecker> { wifiChecker }
        }
    }

    /**
     * Create the database instance.
     *
     * @return MalocoDatabase instance
     */
    private fun createDatabase(): MalocoDatabase {
        val driverFactory: DatabaseDriverFactory = IosDatabaseDriverFactory()
        return MalocoDatabase(driverFactory.createDriver())
    }
}