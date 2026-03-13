package repository

import ai.RoutingMode
import database.MalocoDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Application settings keys
 */
object SettingsKeys {
    const val ROUTING_MODE = "routing_mode"
    const val SELECTED_MODEL = "selected_model"
    const val TEMPERATURE = "temperature"
    const val MAX_TOKENS = "max_tokens"
}

/**
 * User preferences for the application.
 */
data class AppSettings(
    val routingMode: RoutingMode = RoutingMode.AUTO,
    val selectedModel: String? = null,
    val temperature: Float = 0.7f,
    val maxTokens: Int = 2048
)

/**
 * Interface for settings repository operations.
 */
interface ISettingsRepository {
    /**
     * Get the current settings.
     */
    suspend fun getSettings(): AppSettings

    /**
     * Get settings as a StateFlow for reactive updates.
     */
    fun getSettingsFlow(): StateFlow<AppSettings>

    /**
     * Save the routing mode.
     */
    suspend fun saveRoutingMode(mode: RoutingMode)

    /**
     * Save the selected model.
     */
    suspend fun saveSelectedModel(modelId: String?)

    /**
     * Save temperature setting.
     */
    suspend fun saveTemperature(temperature: Float)

    /**
     * Save max tokens setting.
     */
    suspend fun saveMaxTokens(maxTokens: Int)
}

/**
 * Repository for managing user settings persistence.
 *
 * Stores settings in the database for persistence across app sessions.
 * Handles missing settings table gracefully (e.g., after database schema upgrade).
 */
class SettingsRepository(
    private val database: MalocoDatabase
) : ISettingsRepository {

    private val _settingsFlow = MutableStateFlow(AppSettings())

    /**
     * Default settings values
     */
    companion object {
        val DEFAULT_ROUTING_MODE = RoutingMode.AUTO
        const val DEFAULT_TEMPERATURE = 0.7f
        const val DEFAULT_MAX_TOKENS = 2048
    }

    init {
        // Load settings synchronously on init, with error handling for missing table
        _settingsFlow.value = loadSettingsFromDatabaseSafe()
    }

    /**
     * Get the current settings.
     */
    override suspend fun getSettings(): AppSettings {
        return _settingsFlow.value
    }

    /**
     * Get settings as a StateFlow for reactive updates.
     */
    override fun getSettingsFlow(): StateFlow<AppSettings> {
        return _settingsFlow.asStateFlow()
    }

    /**
     * Save the routing mode.
     */
    override suspend fun saveRoutingMode(mode: RoutingMode) {
        saveSettingSafe(SettingsKeys.ROUTING_MODE, mode.name)
        _settingsFlow.value = _settingsFlow.value.copy(routingMode = mode)
    }

    /**
     * Save the selected model.
     */
    override suspend fun saveSelectedModel(modelId: String?) {
        if (modelId != null) {
            saveSettingSafe(SettingsKeys.SELECTED_MODEL, modelId)
        } else {
            deleteSettingSafe(SettingsKeys.SELECTED_MODEL)
        }
        _settingsFlow.value = _settingsFlow.value.copy(selectedModel = modelId)
    }

    /**
     * Save temperature setting.
     */
    override suspend fun saveTemperature(temperature: Float) {
        saveSettingSafe(SettingsKeys.TEMPERATURE, temperature.toString())
        _settingsFlow.value = _settingsFlow.value.copy(temperature = temperature)
    }

    /**
     * Save max tokens setting.
     */
    override suspend fun saveMaxTokens(maxTokens: Int) {
        saveSettingSafe(SettingsKeys.MAX_TOKENS, maxTokens.toString())
        _settingsFlow.value = _settingsFlow.value.copy(maxTokens = maxTokens)
    }

    /**
     * Load settings from database with error handling for missing table.
     */
    private fun loadSettingsFromDatabaseSafe(): AppSettings {
        return try {
            val routingMode = getSettingValueSafe(SettingsKeys.ROUTING_MODE)
                ?.let { try { RoutingMode.valueOf(it) } catch (e: IllegalArgumentException) { DEFAULT_ROUTING_MODE } }
                ?: DEFAULT_ROUTING_MODE

            val selectedModel = getSettingValueSafe(SettingsKeys.SELECTED_MODEL)

            val temperature = getSettingValueSafe(SettingsKeys.TEMPERATURE)
                ?.toFloatOrNull()
                ?: DEFAULT_TEMPERATURE

            val maxTokens = getSettingValueSafe(SettingsKeys.MAX_TOKENS)
                ?.toIntOrNull()
                ?: DEFAULT_MAX_TOKENS

            AppSettings(
                routingMode = routingMode,
                selectedModel = selectedModel,
                temperature = temperature,
                maxTokens = maxTokens
            )
        } catch (e: Exception) {
            // If settings table doesn't exist yet, return defaults
            AppSettings()
        }
    }

    /**
     * Get a setting value safely, returning null if table doesn't exist.
     */
    private fun getSettingValueSafe(key: String): String? {
        return try {
            database.malocoQueries
                .getSettingByKey(key)
                .executeAsOneOrNull()
                ?.value_
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Save a setting value safely, ignoring errors if table doesn't exist.
     */
    private fun saveSettingSafe(key: String, value: String) {
        try {
            database.malocoQueries.insertSetting(key, value)
        } catch (e: Exception) {
            // Table might not exist yet - settings will work in memory but won't persist
            // This is expected for first run after schema upgrade
        }
    }

    /**
     * Delete a setting safely, ignoring errors if table doesn't exist.
     */
    private fun deleteSettingSafe(key: String) {
        try {
            database.malocoQueries.deleteSetting(key)
        } catch (e: Exception) {
            // Table might not exist
        }
    }
}