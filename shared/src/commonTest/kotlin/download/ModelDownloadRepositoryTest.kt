package download

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Unit tests for ModelDownloadRepository.
 *
 * Tests download progress tracking, resume support, and error handling.
 */
class ModelDownloadRepositoryTest {

    /**
     * Fake implementation of FileStorage for testing.
     */
    private class FakeFileStorage : FileStorage {
        private val files = mutableMapOf<String, ByteArray>()

        override fun getModelDirectory(): String = "/test/models"

        override fun getFullPath(fileName: String): String = "/test/models/$fileName"

        override fun getPartialPath(fileName: String): String = "/test/models/$fileName.partial"

        override fun fileExists(path: String): Boolean = files.containsKey(path)

        override fun getFileSize(path: String): Long = files[path]?.size?.toLong() ?: 0L

        override fun deleteFile(path: String): Boolean {
            return files.remove(path) != null
        }

        override fun renameFile(from: String, to: String): Boolean {
            val data = files.remove(from) ?: return false
            files[to] = data
            return true
        }

        override fun ensureModelDirectory(): Boolean = true

        override fun writeFile(path: String, data: ByteArray, append: Boolean): Boolean {
            if (append && files.containsKey(path)) {
                val existing = files[path]!!
                files[path] = existing + data
            } else {
                files[path] = data
            }
            return true
        }

        override fun readFile(path: String): ByteArray? = files[path]

        override fun listModelFiles(): List<String> {
            return files.keys
                .filter { !it.endsWith(".partial") }
                .map { it.substringAfterLast("/") }
        }
    }

    /**
     * Fake implementation of WifiChecker for testing.
     */
    private class FakeWifiChecker(
        private val isWifi: Boolean = true,
        private val isUnmetered: Boolean = true
    ) : WifiChecker {
        override suspend fun isWifiConnected(): Boolean = isWifi
        override suspend fun isUnmeteredConnection(): Boolean = isUnmetered
    }
}