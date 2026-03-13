package database

import com.squareup.sqldelight.db.SqlDriver

/**
 * Platform-specific database driver factory interface.
 * Each platform (Android, iOS) provides its own implementation.
 */
interface DatabaseDriverFactory {
    /**
     * Creates a SQLDelight driver for the platform.
     *
     * @return SqlDriver instance for the current platform
     */
    fun createDriver(): SqlDriver
}

/**
 * Database name constant
 */
const val DATABASE_NAME = "maloco.db"