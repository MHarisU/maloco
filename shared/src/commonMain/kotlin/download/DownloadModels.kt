package download

/**
 * State of a download operation.
 */
enum class DownloadState {
    /**
     * No download in progress, ready to start.
     */
    IDLE,

    /**
     * Download is currently in progress.
     */
    DOWNLOADING,

    /**
     * Download is paused, can be resumed.
     */
    PAUSED,

    /**
     * Download completed successfully.
     */
    COMPLETED,

    /**
     * Download failed with an error.
     */
    FAILED,

    /**
     * Waiting for WiFi connection (not on unmetered network).
     */
    WAITING_FOR_WIFI
}

/**
 * Progress information for a download operation.
 *
 * @property bytesDownloaded Number of bytes downloaded so far
 * @property totalBytes Total bytes to download (0 if unknown)
 * @property percentage Download percentage (0-100), 0 if total unknown
 * @property bytesPerSecond Current download speed in bytes per second
 * @property state Current download state
 * @property errorMessage Error message if state is FAILED
 */
data class DownloadProgress(
    val bytesDownloaded: Long = 0,
    val totalBytes: Long = 0,
    val percentage: Float = 0f,
    val bytesPerSecond: Long = 0,
    val state: DownloadState = DownloadState.IDLE,
    val errorMessage: String? = null
) {
    /**
     * Whether the download is currently active (downloading or paused).
     */
    val isActive: Boolean
        get() = state == DownloadState.DOWNLOADING || state == DownloadState.PAUSED

    /**
     * Whether the download can be resumed (paused with partial data).
     */
    val canResume: Boolean
        get() = state == DownloadState.PAUSED && bytesDownloaded > 0

    /**
     * Whether the download can be started (idle or failed).
     */
    val canStart: Boolean
        get() = state == DownloadState.IDLE || state == DownloadState.FAILED

    /**
     * Estimated time remaining in seconds, or null if cannot be calculated.
     */
    val estimatedTimeRemaining: Float?
        get() = if (bytesPerSecond > 0 && totalBytes > 0) {
            (totalBytes - bytesDownloaded).toFloat() / bytesPerSecond
        } else null

    /**
     * Formatted download speed (e.g., "1.5 MB/s").
     */
    val formattedSpeed: String
        get() = formatBytes(bytesPerSecond) + "/s"

    /**
     * Formatted progress (e.g., "150 MB / 500 MB").
     */
    val formattedProgress: String
        get() = "${formatBytes(bytesDownloaded)} / ${formatBytes(totalBytes)}"

    companion object {
        /**
         * Format bytes to human-readable string.
         */
        fun formatBytes(bytes: Long): String {
            return when {
                bytes < 1024 -> "$bytes B"
                bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024.0)
                bytes < 1024 * 1024 * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024))
                else -> String.format("%.1f GB", bytes / (1024.0 * 1024 * 1024))
            }
        }
    }
}

/**
 * Model information for download.
 *
 * @property name Display name of the model
 * @property url Download URL for the model file
 * @property fileName Local filename to save as
 * @property sizeBytes Expected file size in bytes (0 if unknown)
 */
data class ModelInfo(
    val name: String,
    val url: String,
    val fileName: String,
    val sizeBytes: Long = 0
)

/**
 * Predefined models available for download.
 */
object AvailableModels {
    /**
     * Qwen3.5-0.8B GGUF model from HuggingFace.
     */
    val QWEN_35_0_8B = ModelInfo(
        name = "Qwen3.5-0.8B",
        url = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf",
        fileName = "qwen2.5-0.5b-instruct-q4_k_m.gguf",
        sizeBytes = 394_264_985 // ~376 MB
    )

    /**
     * Default model to use.
     */
    val DEFAULT_MODEL = QWEN_35_0_8B

    /**
     * List of all available models.
     */
    val ALL: List<ModelInfo> = listOf(QWEN_35_0_8B)
}