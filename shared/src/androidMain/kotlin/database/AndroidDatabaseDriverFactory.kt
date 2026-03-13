package database

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import com.squareup.sqldelight.android.AndroidSqliteDriver
import com.squareup.sqldelight.db.SqlDriver

/**
 * Android implementation of DatabaseDriverFactory.
 * Uses AndroidSqliteDriver for SQLite database access.
 */
class AndroidDatabaseDriverFactory(
    private val context: Context
) : DatabaseDriverFactory {

    override fun createDriver(): SqlDriver {
        return AndroidSqliteDriver(
            schema = MalocoDatabase.Schema,
            context = context,
            name = DATABASE_NAME,
            callback = object : AndroidSqliteDriver.Callback(MalocoDatabase.Schema) {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    // Ensure settings table exists (for migration from older versions)
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS settings (" +
                        "key TEXT PRIMARY KEY NOT NULL, " +
                        "value TEXT NOT NULL)"
                    )
                }
            }
        )
    }
}