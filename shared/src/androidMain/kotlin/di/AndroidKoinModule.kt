package di

import android.content.Context
import android.os.Build
import com.cactus.CactusContextInitializer
import database.AndroidDatabaseDriverFactory
import database.DatabaseDriverFactory
import database.MalocoDatabase
import download.AndroidFileStorage
import download.AndroidWifiChecker
import download.FileStorage
import download.WifiChecker
import network.NetworkMonitor
import network.NetworkMonitorFactory
import org.koin.core.module.Module
import org.koin.dsl.module
import ai.OllamaCloudProvider

/**
 * Android-specific Koin module initialization.
 *
 * Provides Android-specific dependencies including:
 * - NetworkMonitor with Context
 * - Database with Android driver
 * - Platform-specific configurations
 * - Cactus SDK initialization (with graceful fallback for unsupported architectures)
 * - Ollama server URL configuration (handles Android emulator networking)
 */
object AndroidKoinModule {

    /**
     * Flag indicating whether Cactus native library is available.
     * Set during initialization to avoid repeated native library loading attempts.
     */
    private var cactusNativeAvailable: Boolean = false

    /**
     * Flag indicating whether llama.cpp native library is available.
     * Set during initialization to avoid repeated native library loading attempts.
     */
    private var llamaCppAvailable: Boolean = false

    /**
     * Check if Cactus native library is available for the current architecture.
     * Use this instead of trying to load the class directly.
     */
    fun isCactusNativeAvailable(): Boolean = cactusNativeAvailable

    /**
     * Check if llama.cpp native library is available.
     * llama.cpp supports all Android architectures (arm64-v8a, armeabi-v7a, x86, x86_64).
     */
    fun isLlamaCppNativeAvailable(): Boolean = llamaCppAvailable

    /**
     * Check if running on an Android emulator.
     * Used to configure network URLs appropriately (e.g., Ollama server address).
     */
    private fun isEmulator(): Boolean {
        return (Build.FINGERPRINT.startsWith("generic")
                || Build.FINGERPRINT.startsWith("unknown")
                || Build.MODEL.contains("google_sdk")
                || Build.MODEL.contains("Emulator")
                || Build.MODEL.contains("Android SDK built for x86")
                || Build.MANUFACTURER.contains("Genymotion")
                || Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic")
                || "google_sdk" == Build.PRODUCT
                || Build.HARDWARE.contains("goldfish")
                || Build.HARDWARE.contains("ranchu"))
    }

    /**
     * Get the base URL for Ollama server.
     * On Android emulator, use 10.0.2.2 to connect to host machine's localhost.
     * On physical devices, use the actual network address.
     */
    fun getOllamaBaseUrl(): String {
        return if (isEmulator()) {
            // Android emulator uses 10.0.2.2 to reach host machine's localhost
            "http://10.0.2.2:11434"
        } else {
            // On physical devices, connect to localhost (for testing) or configure in app
            OllamaCloudProvider.DEFAULT_BASE_URL
        }
    }

    /**
     * Check if the current process architecture is supported by the Cactus SDK.
     * Cactus SDK native libraries (libcactus.so) are only available for arm64-v8a.
     *
     * Note: The SDK may support other ARM architectures in theory, but the actual
     * native libraries are only bundled for arm64-v8a in the current release.
     * We check the primary ABI (Build.CPU_ABI or Build.SUPPORTED_ABIS[0]) which is
     * the architecture the app is actually running on.
     */
    private fun checkCactusSupport(): Boolean {
        // Cactus SDK native libraries are only available for arm64-v8a
        // Running on emulator (x86/x86_64) or older ARM devices will fail
        val supportedAbis = listOf("arm64-v8a")
        val primaryAbi = Build.CPU_ABI.takeIf { it.isNotEmpty() } ?: Build.SUPPORTED_ABIS.firstOrNull()
        val deviceAbis = Build.SUPPORTED_ABIS.toList()

        // Check if primary ABI (the one app runs on) is supported
        val primaryAbiSupported = primaryAbi != null && supportedAbis.contains(primaryAbi)

        println("[AndroidKoinModule] Primary ABI: $primaryAbi, All ABIs: ${deviceAbis.joinToString(", ")}")
        println("[AndroidKoinModule] Primary ABI supported: $primaryAbiSupported")
        println("[AndroidKoinModule] Running on emulator: ${isEmulator()}")
        println("[AndroidKoinModule] Ollama base URL: ${getOllamaBaseUrl()}")

        return primaryAbiSupported
    }

    /**
     * Check if llama.cpp native library is available.
     * llama.cpp via llamacpp-kotlin supports all Android architectures.
     */
    private fun checkLlamaCppSupport(): Boolean {
        return try {
            // Try to load the llamacpp-kotlin library class
            Class.forName("io.github.ljcamargo.llamacpp.LlamaLibrary")
            println("[AndroidKoinModule] llama.cpp native library available")
            true
        } catch (e: ClassNotFoundException) {
            println("[AndroidKoinModule] llamacpp-kotlin library not found")
            false
        } catch (e: Error) {
            // Catch UnsatisfiedLinkError and other errors
            println("[AndroidKoinModule] llama.cpp native library load error: ${e.message}")
            false
        }
    }

    /**
     * Create the Android Koin module with Context.
     *
     * @param context Android application context
     * @return Koin module with Android-specific bindings
     */
    fun create(context: Context): Module {
        // Initialize Cactus SDK for on-device LLM inference
        // Note: Cactus SDK native libraries are only available for arm64-v8a
        // The error will be caught and handled by the ModelRouter falling back to cloud
        val isCactusSupported = checkCactusSupport()
        if (isCactusSupported) {
            try {
                CactusContextInitializer.initialize(context)
                cactusNativeAvailable = true
                println("[AndroidKoinModule] Cactus SDK initialized successfully")
            } catch (e: UnsatisfiedLinkError) {
                // Native library not found (shouldn't happen on arm64-v8a devices, but just in case)
                println("[AndroidKoinModule] Cactus SDK native library not found: ${e.message}")
                cactusNativeAvailable = false
            } catch (e: Exception) {
                // Other initialization errors
                println("[AndroidKoinModule] Cactus SDK initialization failed: ${e.message}")
                cactusNativeAvailable = false
            }
        } else {
            cactusNativeAvailable = false
            println("[AndroidKoinModule] Cactus SDK not supported on this architecture (${Build.SUPPORTED_ABIS.joinToString(", ")}). Checking llama.cpp fallback...")
        }

        // Check llama.cpp availability (supports all architectures)
        llamaCppAvailable = checkLlamaCppSupport()
        if (llamaCppAvailable) {
            println("[AndroidKoinModule] llama.cpp fallback provider available (supports all architectures)")
        }

        // Log final provider status
        println("[AndroidKoinModule] Provider status: Cactus=${cactusNativeAvailable}, llama.cpp=${llamaCppAvailable}")
        if (!cactusNativeAvailable && !llamaCppAvailable) {
            println("[AndroidKoinModule] WARNING: No local providers available. App will use cloud-only mode.")
        }

        // Create platform-specific instances
        val networkMonitor = NetworkMonitorFactory.withContext(context)
        val database = createDatabase(context)
        val fileStorage = AndroidFileStorage(context)
        val wifiChecker = AndroidWifiChecker(context)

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
     * @param context Android application context
     * @return MalocoDatabase instance
     */
    private fun createDatabase(context: Context): MalocoDatabase {
        val driverFactory: DatabaseDriverFactory = AndroidDatabaseDriverFactory(context)
        return MalocoDatabase(driverFactory.createDriver())
    }
}