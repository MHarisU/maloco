package com.victus.maloco

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.victus.maloco.ui.theme.MalocoTheme
import di.AndroidKoinModule
import di.AppModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.GlobalContext
import ui.navigation.AppNavigation

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize Koin DI if not already initialized
        if (GlobalContext.getOrNull() == null) {
            // Set platform-specific Ollama base URL (handles Android emulator networking)
            AppModule.platformBaseUrl = AndroidKoinModule.getOllamaBaseUrl()

            startKoin {
                androidContext(this@MainActivity)
                modules(
                    AndroidKoinModule.create(this@MainActivity),
                    AppModule.appModule
                )
            }
        }

        enableEdgeToEdge()

        setContent {
            MalocoTheme {
                AppNavigation(
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}