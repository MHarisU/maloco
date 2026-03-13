package download

/**
 * Interface for platform-specific file storage operations.
 *
 * Provides methods for managing model files in platform-specific storage locations.
 * Implementations should use appropriate storage locations for each platform:
 * - Android: context.filesDir.absolutePath + "/models"
 * - iOS: NSDocumentDirectory + "/models"
 */
interface FileStorage {
    /**
     * Get the directory where model files are stored.
     *
     * @return Absolute path to the model storage directory
     */
    fun getModelDirectory(): String

    /**
     * Get the full path for a model file.
     *
     * @param fileName The filename of the model
     * @return Absolute path to the model file
     */
    fun getFullPath(fileName: String): String

    /**
     * Get the path for a partial (in-progress) download.
     *
     * @param fileName The filename of the model
     * @return Absolute path to the partial file (fileName + ".partial")
     */
    fun getPartialPath(fileName: String): String

    /**
     * Check if a file exists at the given path.
     *
     * @param path Absolute path to check
     * @return True if file exists, false otherwise
     */
    fun fileExists(path: String): Boolean

    /**
     * Get the size of a file in bytes.
     *
     * @param path Absolute path to the file
     * @return File size in bytes, or 0 if file doesn't exist
     */
    fun getFileSize(path: String): Long

    /**
     * Delete a file at the given path.
     *
     * @param path Absolute path to the file
     * @return True if file was deleted, false otherwise
     */
    fun deleteFile(path: String): Boolean

    /**
     * Rename/move a file from one path to another.
     *
     * @param from Source path
     * @param to Destination path
     * @return True if rename succeeded, false otherwise
     */
    fun renameFile(from: String, to: String): Boolean

    /**
     * Ensure the model directory exists, creating it if necessary.
     *
     * @return True if directory exists or was created, false on failure
     */
    fun ensureModelDirectory(): Boolean

    /**
     * Write data to a file, optionally appending.
     *
     * @param path Absolute path to the file
     * @param data Bytes to write
     * @param append Whether to append to existing file
     * @return True if write succeeded, false otherwise
     */
    fun writeFile(path: String, data: ByteArray, append: Boolean = false): Boolean

    /**
     * Read data from a file.
     *
     * @param path Absolute path to the file
     * @return File contents, or null if file doesn't exist
     */
    fun readFile(path: String): ByteArray?

    /**
     * List all model files in the storage directory.
     *
     * @return List of filenames (not full paths)
     */
    fun listModelFiles(): List<String>
}