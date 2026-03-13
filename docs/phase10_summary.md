# Phase 10 Summary: Model Selection UI with Persistence

## What was implemented

This phase implemented model selection UI with persistent storage, allowing users to choose between Local, Cloud, and Auto routing modes with their preference saved across app sessions.

### Key Features

- **Routing Mode Selection** - Toggle between LOCAL, CLOUD, and AUTO modes
- **Persistent Settings** - User preferences saved to SQLite database
- **Settings Repository** - New repository for managing user preferences
- **Database Migration** - Automatic table creation for settings (handles existing databases)

## Files Created

| File | Description |
|------|-------------|
| `shared/src/commonMain/kotlin/repository/SettingsRepository.kt` | Repository for persisting user settings |

## Files Modified

| File | Description |
|------|-------------|
| `shared/src/commonMain/sqm/database/maloco.sq` | Added settings table and queries |
| `shared/src/commonMain/kotlin/ai/ModelRouter.kt` | Added initialRoutingMode parameter |
| `shared/src/commonMain/kotlin/di/AppModule.kt` | Added SettingsRepository bindings |
| `shared/src/commonMain/kotlin/presentation/ChatViewModel.kt` | Added settings persistence on mode change |
| `shared/src/androidMain/kotlin/database/AndroidDatabaseDriverFactory.kt` | Added database migration callback |
| `shared/src/commonTest/kotlin/presentation/ChatViewModelTest.kt` | Updated tests for new dependency |

## Architecture

### Settings Table Schema

```sql
CREATE TABLE settings (
    key TEXT PRIMARY KEY NOT NULL,
    value TEXT NOT NULL
);
```

### Settings Keys

| Key | Description | Default |
|-----|-------------|---------|
| `routing_mode` | LLM provider selection mode | `AUTO` |
| `selected_model` | Currently selected model ID | `null` |
| `temperature` | Generation temperature | `0.7` |
| `max_tokens` | Maximum tokens for generation | `2048` |

### AppSettings Data Class

```kotlin
data class AppSettings(
    val routingMode: RoutingMode = RoutingMode.AUTO,
    val selectedModel: String? = null,
    val temperature: Float = 0.7f,
    val maxTokens: Int = 2048
)
```

### ISettingsRepository Interface

```kotlin
interface ISettingsRepository {
    suspend fun getSettings(): AppSettings
    fun getSettingsFlow(): StateFlow<AppSettings>
    suspend fun saveRoutingMode(mode: RoutingMode)
    suspend fun saveSelectedModel(modelId: String?)
    suspend fun saveTemperature(temperature: Float)
    suspend fun saveMaxTokens(maxTokens: Int)
}
```

## Implementation Details

### Database Migration

To handle existing databases that don't have the settings table, the `AndroidDatabaseDriverFactory` creates the table on every database open:

```kotlin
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
```

### Settings Persistence Flow

1. **App Start**: `SettingsRepository` loads settings from database in `init` block
2. **Error Handling**: If settings table doesn't exist, returns defaults gracefully
3. **Koin DI**: `ModelRouter` receives persisted routing mode from `SettingsRepository`
4. **User Changes Mode**: `ChatViewModel.setRoutingMode()` updates UI state AND persists to database
5. **App Restart**: Settings automatically restored from database

### ModelRouter Initialization

```kotlin
single {
    val settings = get<SettingsRepository>()
    ModelRouter(
        localProvider = get(named("local")),
        cloudProvider = get(named("cloud")),
        networkMonitor = get(),
        initialRoutingMode = settings.getSettingsFlow().value.routingMode
    )
}
```

### ChatViewModel Persistence

```kotlin
fun setRoutingMode(mode: RoutingMode) {
    modelRouter.setRoutingMode(mode)
    _uiState.value = _uiState.value.copy(
        routingMode = mode,
        statusMessage = modelRouter.getStatusDescription()
    )
    // Persist the routing mode setting
    coroutineScope.launch {
        settingsRepository.saveRoutingMode(mode)
    }
}
```

### SettingsScreen UI (Already Existed from Phase 9)

The SettingsScreen already had the routing mode UI from Phase 9:

```kotlin
RoutingModeOption(
    mode = RoutingMode.LOCAL,
    currentMode = currentMode,
    title = "On-device (Local)",
    description = "Run AI locally on your device. Private, works offline.",
    onSelect = { onModeSelected(RoutingMode.LOCAL) }
)

RoutingModeOption(
    mode = RoutingMode.CLOUD,
    currentMode = currentMode,
    title = "Cloud (API)",
    description = "Use cloud AI service. Requires internet.",
    onSelect = { onModeSelected(RoutingMode.CLOUD) }
)

RoutingModeOption(
    mode = RoutingMode.AUTO,
    currentMode = currentMode,
    title = "Auto",
    description = "Automatically choose best option based on conditions.",
    onSelect = { onModeSelected(RoutingMode.AUTO) }
)
```

## Dependency Injection Updates

### New Bindings in AppModule

```kotlin
// SettingsRepository for user preferences
single<SettingsRepository> {
    SettingsRepository(get())
}

// Bind interface to implementation
single<ISettingsRepository> { get<SettingsRepository>() }
```

### ChatViewModel Binding Update

```kotlin
single {
    ChatViewModel(
        modelRouter = get(),
        networkMonitor = get(),
        repository = get(),
        settingsRepository = get()  // New dependency
    )
}
```

## Test Updates

### FakeSettingsRepository for Testing

```kotlin
private class FakeSettingsRepository : ISettingsRepository {
    private var _settings = AppSettings()
    private val _settingsFlow = MutableStateFlow(_settings)

    override suspend fun getSettings(): AppSettings = _settings

    override fun getSettingsFlow(): StateFlow<AppSettings> = _settingsFlow.asStateFlow()

    override suspend fun saveRoutingMode(mode: RoutingMode) {
        _settings = _settings.copy(routingMode = mode)
        _settingsFlow.value = _settings
    }
    // ... other methods
}
```

## Build Status

- ✅ `shared:compileDebugKotlinAndroid` - Successful
- ✅ `shared:testDebugUnitTest` - All tests pass
- ✅ `app:assembleDebug` - Successful
- ✅ App launches on emulator without crashes
- ✅ Database migration handles missing settings table

## User Flow

1. User opens Settings screen
2. Current routing mode is displayed (loaded from persistence)
3. User taps on LOCAL/CLOUD/AUTO option
4. UI updates immediately
5. Setting is persisted to SQLite database in background
6. On app restart, previously selected mode is restored

## Future Enhancements

- Add model-specific settings (temperature slider, max tokens)
- Add "Downloaded Models" management screen
- Add API key configuration for cloud provider
- Add model performance metrics display
- Add onboarding wizard for first-time users

## Known Issues

### Local LLM on Emulator

The Cactus SDK native libraries (`libcactus.so`) are only available for ARM architectures (`arm64-v8a`), not for x86/x86_64. When running on an x86 emulator:

- **Error**: `java.lang.UnsatisfiedLinkError: dlopen failed: library "libcactus.so" not found`
- **Workaround**: Use an ARM emulator image or test on a real ARM device
- **Cloud mode**: Works correctly on all platforms
- **Settings persistence**: Works correctly on all platforms

### Cleartext HTTP Traffic

For local development/testing with Ollama on localhost, the app uses cleartext HTTP. This is enabled via `android:usesCleartextTraffic="true"` in the manifest. For production, consider:
- Using HTTPS for cloud endpoints
- Restricting cleartext traffic to localhost only via network security config