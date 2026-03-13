package ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ai.RoutingMode
import download.AvailableModels
import org.koin.compose.koinInject
import presentation.ChatViewModel
import presentation.DownloadViewModel
import ui.components.AppIcons
import ui.theme.OnSurfaceVariant

/**
 * Settings screen for app configuration.
 *
 * Features:
 * - Routing mode selection (LOCAL/CLOUD/AUTO)
 * - Model download status
 * - About section
 *
 * @param onNavigateBack Callback when back is pressed
 * @param onNavigateToDownload Callback to open download screen
 * @param chatViewModel The chat ViewModel (injected via Koin)
 * @param downloadViewModel The download ViewModel (injected via Koin)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToDownload: () -> Unit = {},
    chatViewModel: ChatViewModel = koinInject(),
    downloadViewModel: DownloadViewModel = koinInject()
) {
    val chatUiState by chatViewModel.uiState.collectAsState()
    val downloadUiState by downloadViewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            SettingsTopBar(onNavigateBack = onNavigateBack)
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Routing Mode Section
            RoutingModeSection(
                currentMode = chatUiState.routingMode,
                onModeSelected = { chatViewModel.setRoutingMode(it) }
            )

            // Model Download Section
            ModelDownloadSection(
                downloadedModels = downloadUiState.downloadedModels,
                selectedModel = downloadUiState.selectedModel,
                isWifiConnected = downloadUiState.isWifiConnected,
                onDownloadClick = onNavigateToDownload
            )

            // About Section
            AboutSection()

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

/**
 * Top app bar for settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsTopBar(onNavigateBack: () -> Unit) {
    TopAppBar(
        title = { Text("Settings") },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface
        ),
        navigationIcon = {
            IconButton(onClick = onNavigateBack) {
                AppIcons.ArrowBack(
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    )
}

/**
 * Routing mode selection section.
 */
@Composable
private fun RoutingModeSection(
    currentMode: RoutingMode,
    onModeSelected: (RoutingMode) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "AI Provider",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Choose how to run the AI model",
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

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
        }
    }
}

/**
 * Individual routing mode option.
 */
@Composable
private fun RoutingModeOption(
    mode: RoutingMode,
    currentMode: RoutingMode,
    title: String,
    description: String,
    onSelect: () -> Unit
) {
    val selected = mode == currentMode

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onSelect,
                role = Role.RadioButton
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = null
        )

        Spacer(modifier = Modifier.width(12.dp))

        when (mode) {
            RoutingMode.LOCAL -> AppIcons.Computer(
                modifier = Modifier.size(24.dp),
                tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    OnSurfaceVariant
                }
            )
            RoutingMode.CLOUD -> AppIcons.Cloud(
                modifier = Modifier.size(24.dp),
                tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    OnSurfaceVariant
                }
            )
            RoutingMode.AUTO -> AppIcons.Settings(
                modifier = Modifier.size(24.dp),
                tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    OnSurfaceVariant
                }
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceVariant
            )
        }
    }
}

/**
 * Model download section.
 */
@Composable
private fun ModelDownloadSection(
    downloadedModels: List<String>,
    selectedModel: download.ModelInfo?,
    isWifiConnected: Boolean,
    onDownloadClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "Model Management",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Available models
            Text(
                text = "Available Models:",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            AvailableModels.ALL.forEach { model ->
                val isDownloaded = downloadedModels.contains(model.fileName)
                val isSelected = selectedModel?.fileName == model.fileName

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isDownloaded) {
                        AppIcons.Computer(
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    } else {
                        AppIcons.CloudDownload(
                            modifier = Modifier.size(20.dp),
                            tint = OnSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = model.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Text(
                            text = formatFileSize(model.sizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = OnSurfaceVariant
                        )
                    }

                    Text(
                        text = if (isDownloaded) "Downloaded" else "Not downloaded",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isDownloaded) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            OnSurfaceVariant
                        }
                    )
                }
            }

            if (!isWifiConnected) {
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "WiFi recommended for downloading models",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/**
 * About section.
 */
@Composable
private fun AboutSection() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIcons.Info(
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.width(12.dp))

                Text(
                    text = "About Maloco",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Maloco is an AI chat application powered by on-device and cloud AI models.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Version 1.0.0",
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceVariant
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Built with Kotlin Multiplatform",
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceVariant
            )
        }
    }
}

/**
 * Format file size in human-readable format.
 */
private fun formatFileSize(bytes: Long): String {
    val kb = 1024L
    val mb = kb * 1024
    val gb = mb * 1024

    return when {
        bytes >= gb -> String.format("%.1f GB", bytes.toFloat() / gb)
        bytes >= mb -> String.format("%.1f MB", bytes.toFloat() / mb)
        bytes >= kb -> String.format("%.1f KB", bytes.toFloat() / kb)
        else -> "$bytes B"
    }
}