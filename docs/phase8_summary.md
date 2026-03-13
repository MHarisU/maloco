# Phase 8 Summary: Model Download System

## What was implemented

This phase implemented a complete model download system with progress tracking, resume support, WiFi recommendations, and platform-specific storage.

### Key Components

1. **Download Domain Models** - Data classes for download state and progress
2. **FileStorage Interface** - Platform-specific file operations
3. **WifiChecker Interface** - Platform-specific network status
4. **ModelDownloadRepository** - Download operations with resume support
5. **DownloadViewModel** - UI state management for downloads

## Files Created

| File | Description |
|------|-------------|
| `shared/src/commonMain/kotlin/download/DownloadModels.kt` | Download state and progress classes |
| `shared/src/commonMain/kotlin/download/FileStorage.kt` | FileStorage interface |
| `shared/src/commonMain/kotlin/download/WifiChecker.kt` | WifiChecker interface |
| `shared/src/commonMain/kotlin/download/ModelDownloadRepository.kt` | IModelDownloadRepository interface |
| `shared/src/commonMain/kotlin/download/ModelDownloadRepositoryImpl.kt` | Download implementation |
| `shared/src/commonMain/kotlin/presentation/DownloadViewModel.kt` | Download UI state management |
| `shared/src/androidMain/kotlin/download/AndroidFileStorage.kt` | Android file storage |
| `shared/src/androidMain/kotlin/download/AndroidWifiChecker.kt` | Android WiFi checker |
| `shared/src/iosMain/kotlin/download/IosFileStorage.kt` | iOS file storage |
| `shared/src/iosMain/kotlin/download/IosWifiChecker.kt` | iOS WiFi checker |
| `shared/src/commonTest/kotlin/download/ModelDownloadRepositoryTest.kt` | Unit tests |

## Files Modified

| File | Description |
|------|-------------|
| `shared/src/commonMain/kotlin/di/AppModule.kt` | Added download bindings |
| `shared/src/androidMain/kotlin/di/AndroidKoinModule.kt` | Added FileStorage and WifiChecker |
| `shared/src/iosMain/kotlin/di/IosKoinModule.kt` | Added FileStorage and WifiChecker |

## Architecture

### Download State Machine

```
      ┌─────────┐
      │  IDLE   │
      └────┬────┘
           │ startDownload()
           ▼
    ┌──────────────┐
    │ DOWNLOADING  │◄─────────────────┐
    └──────┬───────┘                  │
           │                           │
     ┌─────┴─────┐                     │
     │           │                     │
     ▼           ▼                     │
┌─────────┐ ┌─────────┐                │
│ PAUSED  │ │ FAILED  │                │
└────┬────┘ └─────────┘                │
     │                                 │
     │ resumeDownload()                │
     └─────────────────────────────────┘
           │
           ▼
    ┌───────────┐
    │ COMPLETED │
    └───────────┘

Special state: WAITING_FOR_WIFI (when not on WiFi)
```

### Download Flow

```
User initiates download
        │
        ▼
Check WiFi status
        │
        ├─── Not on WiFi ────► Set state to WAITING_FOR_WIFI
        │                            (can still proceed)
        │
        ▼
Check for partial file
        │
        ├─── Partial exists ────► Send Range header
        │                              │
        │                              ├─── 206 Partial Content ──► Resume download
        │                              └─── 200 OK ─────────────────► Start fresh
        │
        └─── No partial ────► Send normal request
                                    │
                                    ▼
                            Stream response to file
                                    │
                                    ├─── Each chunk ────► Update progress
                                    │
                                    ▼
                            On complete ────► Rename .partial to final
                                    │
                                    ▼
                            Set state to COMPLETED
```

### Resume Support

The download system supports resuming interrupted downloads:

1. **Partial File Storage**: Downloads are saved as `.partial` files during download
2. **HTTP Range Headers**: If a partial file exists, sends `Range: bytes=<existingSize>-` header
3. **Server Response Handling**:
   - `206 Partial Content`: Server supports resume, append to existing file
   - `200 OK`: Server doesn't support resume, start fresh
   - `416 Range Not Satisfiable`: Invalid range, delete partial and restart
4. **Atomic Completion**: Partial file is renamed to final name only on success

### Platform-Specific Storage

**Android** (`AndroidFileStorage`):
```kotlin
// Uses app's internal storage
fun getModelDirectory(): String {
    return context.filesDir.absolutePath + "/models"
}
```

**iOS** (`IosFileStorage`):
```kotlin
// Uses app's documents directory
fun getModelDirectory(): String {
    val documentsDirectory = NSSearchPathForDirectoriesInDomains(
        NSDocumentDirectory, NSUserDomainMask, true
    ).firstOrNull()
    return documentsDirectory + "/models"
}
```

### WiFi Check

**Android** (`AndroidWifiChecker`):
```kotlin
override suspend fun isWifiConnected(): Boolean {
    val network = connectivityManager.activeNetwork ?: return false
    val capabilities = connectivityManager.getNetworkCapabilities(network)
        ?: return false
    return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
}
```

**iOS** (`IosWifiChecker`):
```kotlin
override suspend fun isWifiConnected(): Boolean = suspendCoroutine { continuation ->
    val monitor = NWPathMonitor()
    monitor.pathUpdateHandler = { path ->
        val isWifi = nw_path_uses_interface_type(path, NWInterfaceTypeWiFi)
        monitor.cancel()
        continuation.resume(isWifi)
    }
    monitor.start(dispatch_queue_create("com.maloco.wifi.checker", null))
}
```

## DownloadProgress Data Class

```kotlin
data class DownloadProgress(
    val bytesDownloaded: Long = 0,
    val totalBytes: Long = 0,
    val percentage: Float = 0f,
    val bytesPerSecond: Long = 0,
    val state: DownloadState = DownloadState.IDLE,
    val errorMessage: String? = null
) {
    // Computed properties
    val isActive: Boolean           // DOWNLOADING or PAUSED
    val canResume: Boolean          // PAUSED with partial data
    val canStart: Boolean           // IDLE or FAILED
    val estimatedTimeRemaining: Float?  // Seconds remaining
    val formattedSpeed: String      // "1.5 MB/s"
    val formattedProgress: String   // "150 MB / 500 MB"
}
```

## DownloadViewModel UI State

```kotlin
data class DownloadUiState(
    val progress: DownloadProgress = DownloadProgress(),
    val isWifiConnected: Boolean = false,
    val isUnmeteredConnection: Boolean = false,
    val downloadedModels: List<String> = emptyList(),
    val selectedModel: ModelInfo? = null,
    val errorMessage: String? = null,
    val isCheckingWifi: Boolean = false
)
```

## Available Models

```kotlin
object AvailableModels {
    val QWEN_35_0_8B = ModelInfo(
        name = "Qwen3.5-0.8B",
        url = "https://huggingface.co/.../qwen2.5-0.5b-instruct-q4_k_m.gguf",
        fileName = "qwen2.5-0.5b-instruct-q4_k_m.gguf",
        sizeBytes = 394_264_985
    )

    val DEFAULT_MODEL = QWEN_35_0_8B
    val ALL: List<ModelInfo> = listOf(QWEN_35_0_8B)
}
```

## Koin Dependency Injection

### AppModule (Common)

```kotlin
val appModule: Module = module {
    // ... existing bindings

    // HttpClient for network operations
    single { createHttpClient() }

    // ModelDownloadRepository
    single<IModelDownloadRepository> {
        ModelDownloadRepositoryImpl(
            httpClient = get(),
            fileStorage = get(),
            wifiChecker = get()
        )
    }

    // DownloadViewModel
    single {
        DownloadViewModel(
            downloadRepository = get(),
            wifiChecker = get()
        )
    }
}
```

### AndroidKoinModule

```kotlin
fun create(context: Context): Module {
    val fileStorage = AndroidFileStorage(context)
    val wifiChecker = AndroidWifiChecker(context)

    return module {
        // ... existing bindings

        single<FileStorage> { fileStorage }
        single<WifiChecker> { wifiChecker }
    }
}
```

### IosKoinModule

```kotlin
fun create(): Module {
    val fileStorage = IosFileStorage()
    val wifiChecker = IosWifiChecker()

    return module {
        // ... existing bindings

        single<FileStorage> { fileStorage }
        single<WifiChecker> { wifiChecker }
    }
}
```

## Usage Examples

### Start Download

```kotlin
@Composable
fun DownloadScreen(viewModel: DownloadViewModel = get()) {
    val uiState by viewModel.uiState.collectAsState()

    Column {
        // WiFi warning
        if (!uiState.isWifiConnected) {
            Text("⚠️ WiFi recommended for downloading large files")
        }

        // Progress bar
        if (uiState.progress.state == DownloadState.DOWNLOADING) {
            LinearProgressIndicator(
                progress = uiState.progress.percentage / 100f
            )
            Text(uiState.progress.formattedProgress)
            Text(uiState.progress.formattedSpeed)
        }

        // Download button
        Button(
            onClick = { viewModel.startDownload() },
            enabled = uiState.progress.canStart
        ) {
            Text("Download Model")
        }

        // Pause/Resume
        if (uiState.progress.state == DownloadState.DOWNLOADING) {
            Button(onClick = { viewModel.pauseDownload() }) {
                Text("Pause")
            }
        } else if (uiState.progress.state == DownloadState.PAUSED) {
            Button(onClick = { viewModel.resumeDownload() }) {
                Text("Resume")
            }
        }
    }
}
```

### Check Downloaded Models

```kotlin
// Get path for downloaded model
val path = viewModel.getModelPath("qwen2.5-0.5b-instruct-q4_k_m.gguf")

// Use with CactusLocalProvider
if (path != null) {
    CactusLocalProvider(
        modelPath = path,
        contextSize = 2048
    )
}
```

## Integration with Previous Phases

- **Phase 5**: CactusLocalProvider can use downloaded model path
- **Phase 6**: NetworkMonitor provides network status
- **Phase 7**: ChatViewModel can check for downloaded models before inference

## Build Status

- ✅ `shared:compileDebugKotlinAndroid` - Successful
- ✅ `shared:testDebugUnitTest` - All tests pass
- ✅ `shared:assembleDebug` - Successful

## Notes

- Downloads are stored in app-specific storage (not external storage)
- Partial downloads use `.partial` extension and are renamed on completion
- HTTP Range header is used for resume support
- WiFi check is advisory - downloads proceed even on mobile data
- Ktor HttpClient with streaming is used for efficient large file downloads
- Progress updates are throttled to avoid UI overhead