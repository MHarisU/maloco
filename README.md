# Maloco

A Kotlin Multiplatform mobile app for local LLM inference with cloud fallback support.

## Features

- **Local LLM Inference** - Run AI models entirely on-device using Cactus SDK (arm64-v8a devices)
- **Cloud Fallback** - Connect to Ollama server for inference when local models unavailable
- **Model Management** - Download and manage GGUF models directly in the app
- **Conversation History** - Persistent chat history with SQLite database
- **Flexible Routing** - Auto/Local/Cloud modes for provider selection
- **Cross-Platform** - Shared Kotlin code for Android and iOS

## Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                    CompositeLocalProvider                    │
│                                                              │
│  ┌─────────────────┐     ┌────────────────────────────────┐ │
│  │ CactusProvider  │ YES │ → On-device inference          │ │
│  │ (arm64-v8a)     │────→│   (Qwen, Llama, Gemma, etc.)   │ │
│  └────────┬────────┘     └────────────────────────────────┘ │
│           │ NO                                              │
│           ▼                                                  │
│  ┌─────────────────┐     ┌────────────────────────────────┐ │
│  │ LlamaCppProvider│ YES │ → Fallback inference           │ │
│  │ (all arch)      │────→│   (requires native libs)       │ │
│  └────────┬────────┘     └────────────────────────────────┘ │
│           │ NO                                              │
│           ▼                                                  │
│     Provider Unavailable → Cloud mode (Ollama)              │
└─────────────────────────────────────────────────────────────┘
```

### Tech Stack

- **Language**: Kotlin 2.1
- **UI**: Compose Multiplatform
- **DI**: Koin
- **Database**: SQLDelight
- **Networking**: Ktor
- **Local Inference**: Cactus SDK, llama.cpp
- **Architecture**: MVVM with Repository pattern

## Supported Architectures

| Architecture | Device Type | Local Inference | Notes |
|-------------|-------------|-----------------|-------|
| arm64-v8a | Physical device | ✅ Cactus SDK | Optimized for ARM processors |
| x86_64 | Emulator | ⚠️ Limited | Falls back to cloud mode |
| x86 | Emulator | ⚠️ Limited | Falls back to cloud mode |

> **Note**: Cactus SDK native libraries are only available for arm64-v8a. Emulators typically fall back to cloud mode via Ollama.

## Requirements

- Android SDK 29+ (Android 10)
- Gradle 8.11.1+
- Android Gradle Plugin 8.9.1+
- For local inference: arm64-v8a device or Ollama server

## Setup

### 1. Clone the Repository

```bash
git clone https://github.com/MHarisU/maloco.git
cd maloco
```

### 2. Build the Project

```bash
./gradlew :app:assembleDebug
```

### 3. Install on Device/Emulator

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### 4. Configure Ollama Server (for Cloud Mode)

On your development machine (host for emulator):

```bash
# Install Ollama
curl -fsSL https://ollama.com/install.sh | sh

# Pull a model
ollama pull qwen2.5:0.5b

# Start the server (default port 11434)
ollama serve
```

The app automatically connects to `http://10.0.2.2:11434` on emulators (Android's way to reach host machine).

## Project Structure

```
maloco/
├── app/                           # Android application module
│   ├── src/main/
│   │   ├── java/.../MainActivity.kt
│   │   └── res/
│   └── build.gradle.kts
│
├── shared/                        # Kotlin Multiplatform shared module
│   ├── src/
│   │   ├── commonMain/            # Platform-agnostic code
│   │   │   ├── kotlin/
│   │   │   │   ├── ai/            # LLM providers
│   │   │   │   │   ├── AiService.kt
│   │   │   │   │   ├── CactusLocalProvider.kt
│   │   │   │   │   ├── LlamaCppProvider.kt
│   │   │   │   │   ├── CompositeLocalProvider.kt
│   │   │   │   │   ├── OllamaCloudProvider.kt
│   │   │   │   │   └── ModelRouter.kt
│   │   │   │   ├── di/           # Dependency injection
│   │   │   │   ├── ui/           # Compose UI
│   │   │   │   └── repository/   # Data layer
│   │   │   └── sqm/              # SQLDelight schema
│   │   │
│   │   ├── androidMain/          # Android-specific code
│   │   │   └── kotlin/
│   │   │       ├── ai/           # Android provider factory
│   │   │       └── di/           # Android Koin module
│   │   │
│   │   └── iosMain/              # iOS-specific code
│   │
│   └── build.gradle.kts
│
├── gradle/
│   ├── libs.versions.toml        # Version catalog
│   └── wrapper/
│
└── docs/                          # Documentation
```

## Configuration

### Model Settings

In `AppModule.kt`:

```kotlin
const val DEFAULT_MODEL_PATH = "qwen3.5-0.8b.gguf"
const val DEFAULT_CONTEXT_SIZE = 2048
const val DEFAULT_GPU_LAYERS = 0
```

### Routing Modes

- **LOCAL**: Always use on-device inference
- **CLOUD**: Always use Ollama server
- **AUTO**: Use cloud when network available, local when offline

## Troubleshooting

### "No local providers available" on emulator

This is expected behavior. Emulators run on x86_64 architecture, but Cactus SDK only supports arm64-v8a. Solutions:

1. **Use cloud mode**: Run Ollama on your host machine
2. **Use physical device**: Test on an Android phone (arm64-v8a)
3. **Use ARM emulator**: Create an ARM-based emulator (slower)

### App crashes on startup

1. Ensure you have a valid model file in app storage
2. Check that Ollama server is running for cloud mode
3. Verify network connectivity

### Build errors

```bash
./gradlew clean
./gradlew :app:assembleDebug
```

## Development

### Running Tests

```bash
./gradlew :shared:allTests
```

### Code Style

This project follows Kotlin coding conventions with ktlint formatting.

## Dependencies

| Dependency | Version | Purpose |
|------------|---------|---------|
| Cactus SDK | 1.2.0-beta | On-device LLM inference |
| Koin | 3.5.3 | Dependency injection |
| Ktor | 3.0.1 | HTTP client |
| SQLDelight | 1.5.3 | Database |
| Compose | 1.6.11 | UI framework |

## License

MIT License - See [LICENSE](LICENSE) for details.

## Contributing

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes (`git commit -m 'Add amazing feature'`)
4. Push to the branch (`git push origin feature/amazing-feature`)
5. Open a Pull Request

## Acknowledgments

- [Cactus SDK](https://github.com/withnear/cactus) - On-device LLM inference
- [llama.cpp](https://github.com/ggerganov/llama.cpp) - LLM inference engine
- [Ollama](https://ollama.ai) - Local LLM server
- [Compose Multiplatform](https://www.jetbrains.com/lp/compose-multiplatform/) - Cross-platform UI

## Author

**MHarisU**
- GitHub: [@MHarisU](https://github.com/MHarisU)