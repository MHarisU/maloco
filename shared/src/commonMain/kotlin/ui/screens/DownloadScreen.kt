package ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import download.AvailableModels
import download.DownloadProgress
import download.DownloadState
import org.koin.compose.koinInject
import presentation.DownloadViewModel
import ui.theme.OnSurfaceVariant

/**
 * Download screen for model management.
 *
 * Features:
 * - List of available models with download status
 * - Download progress visualization
 * - Pause/resume/cancel download controls
 * - WiFi status indicator
 *
 * @param onNavigateBack Callback when back is pressed
 * @param viewModel The download ViewModel (injected via Koin)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadScreen(
    onNavigateBack: () -> Unit,
    viewModel: DownloadViewModel = koinInject()
) {
    val uiState by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            DownloadTopBar(onNavigateBack = onNavigateBack)
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // WiFi Status Card
            WifiStatusCard(isWifiConnected = uiState.isWifiConnected)

            // Model Download Section
            ModelDownloadSection(
                selectedModel = uiState.selectedModel,
                progress = uiState.progress,
                onModelSelect = { viewModel.selectModel(it) },
                onStartDownload = { viewModel.startDownload() },
                onPauseDownload = { viewModel.pauseDownload() },
                onResumeDownload = { viewModel.resumeDownload() },
                onCancelDownload = { viewModel.cancelDownload() },
                onDeleteModel = { viewModel.deleteModel(it) }
            )

            // Downloaded Models List
            DownloadedModelsSection(
                downloadedModels = uiState.downloadedModels,
                onDeleteModel = { viewModel.deleteModel(it) }
            )
        }
    }
}

/**
 * Top app bar for the download screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadTopBar(onNavigateBack: () -> Unit) {
    TopAppBar(
        title = { Text("Download Models") },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface
        ),
        navigationIcon = {
            androidx.compose.material3.IconButton(onClick = onNavigateBack) {
                ui.components.AppIcons.ArrowBack(
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    )
}

/**
 * WiFi status card showing connection status and recommendation.
 */
@Composable
private fun WifiStatusCard(isWifiConnected: Boolean) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(
                        color = if (isWifiConnected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        shape = CircleShape
                    )
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isWifiConnected) "WiFi Connected" else "Not Connected to WiFi",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )

                if (!isWifiConnected) {
                    Text(
                        text = "WiFi recommended for large model downloads",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

/**
 * Model download section with controls.
 */
@Composable
private fun ModelDownloadSection(
    selectedModel: download.ModelInfo?,
    progress: DownloadProgress,
    onModelSelect: (download.ModelInfo) -> Unit,
    onStartDownload: () -> Unit,
    onPauseDownload: () -> Unit,
    onResumeDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDeleteModel: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "Download Model",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Select a model to download. Large files recommended over WiFi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceVariant
                )
            }

            // Model Selection
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp)
                    )
            ) {
                AvailableModels.ALL.forEach { model ->
                    val isSelected = selectedModel?.fileName == model.fileName
                    val isDownloaded = progress.state == DownloadState.COMPLETED &&
                        progress.formattedProgress.contains(model.fileName)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                            .background(
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                shape = RoundedCornerShape(8.dp)
                            ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.RadioButton(
                            selected = isSelected,
                            onClick = { onModelSelect(model) }
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = model.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )

                            Text(
                                text = formatFileSize(model.sizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = OnSurfaceVariant
                            )
                        }

                        if (isSelected && isDownloaded) {
                            Text(
                                text = "Downloaded",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
            }

            // Download Controls
            DownloadControls(
                selectedModel = selectedModel,
                progress = progress,
                onStartDownload = onStartDownload,
                onPauseDownload = onPauseDownload,
                onResumeDownload = onResumeDownload,
                onCancelDownload = onCancelDownload,
                onDeleteModel = onDeleteModel
            )
        }
    }
}

/**
 * Download controls based on current state.
 */
@Composable
private fun DownloadControls(
    selectedModel: download.ModelInfo?,
    progress: DownloadProgress,
    onStartDownload: () -> Unit,
    onPauseDownload: () -> Unit,
    onResumeDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDeleteModel: (String) -> Unit
) {
    val isDownloading = progress.state == DownloadState.DOWNLOADING
    val isPaused = progress.state == DownloadState.PAUSED
    val isCompleted = progress.state == DownloadState.COMPLETED
    val isError = progress.state == DownloadState.FAILED

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        // Progress Bar
        if (isDownloading || isPaused) {
            Box(modifier = Modifier.padding(vertical = 8.dp)) {
                if (progress.totalBytes > 0) {
                    Column {
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = progress.percentage / 100f,
                            modifier = Modifier.fillMaxWidth(),
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${(progress.percentage * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall
                            )

                            Text(
                                text = formatDownloadSpeed(progress.bytesPerSecond),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                } else {
                    // Indeterminate progress for unknown size
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Progress info text
        if (progress.state == DownloadState.DOWNLOADING) {
            Text(
                text = "Downloading: ${progress.formattedProgress}",
                style = MaterialTheme.typography.bodySmall
            )
        } else if (progress.state == DownloadState.PAUSED) {
            Text(
                text = "Paused: ${progress.formattedProgress}",
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceVariant
            )
        }

        // Action Buttons
        when {
            selectedModel == null -> {
                Button(
                    onClick = onStartDownload,
                    enabled = false,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Select a model first")
                }
            }

            isDownloading -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPauseDownload,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Pause")
                    }

                    Button(
                        onClick = onCancelDownload,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                }
            }

            isPaused -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onResumeDownload,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Resume")
                    }

                    Button(
                        onClick = onCancelDownload,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                }
            }

            isCompleted -> {
                Button(
                    onClick = { onDeleteModel(selectedModel.fileName) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Delete Model")
                }
            }

            isError -> {
                Button(
                    onClick = onResumeDownload,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Retry Download")
                }
            }

            else -> {
                Button(
                    onClick = onStartDownload,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Download ${selectedModel.name}")
                }
            }
        }
    }
}

/**
 * Section showing downloaded models list.
 */
@Composable
private fun DownloadedModelsSection(
    downloadedModels: List<String>,
    onDeleteModel: (String) -> Unit
) {
    Column {
        Text(
            text = "Downloaded Models",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium
        )

        if (downloadedModels.isEmpty()) {
            EmptyDownloadedState()
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(downloadedModels) { fileName ->
                    DownloadedModelItem(
                        fileName = fileName,
                        onDelete = onDeleteModel
                    )
                }
            }
        }
    }
}

/**
 * Empty state for downloaded models list.
 */
@Composable
private fun EmptyDownloadedState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ui.components.AppIcons.Computer(
            modifier = Modifier.size(48.dp),
            tint = OnSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "No models downloaded yet",
            style = MaterialTheme.typography.bodyMedium,
            color = OnSurfaceVariant
        )
    }
}

/**
 * Individual downloaded model item in the list.
 */
@Composable
private fun DownloadedModelItem(
    fileName: String,
    onDelete: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ui.components.AppIcons.Computer(
                tint = MaterialTheme.colorScheme.tertiary
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "Ready to use",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            androidx.compose.material3.IconButton(
                onClick = { onDelete(fileName) },
                modifier = Modifier.size(40.dp)
            ) {
                ui.components.AppIcons.Delete(
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/**
 * Format download speed in human-readable format.
 */
private fun formatDownloadSpeed(bytesPerSecond: Long): String {
    if (bytesPerSecond <= 0) return ""

    return when {
        bytesPerSecond >= 1_000_000 -> String.format("%.1f MB/s", bytesPerSecond / 1_000_000.0)
        bytesPerSecond >= 1_000 -> String.format("%.1f KB/s", bytesPerSecond / 1_000.0)
        else -> "$bytesPerSecond B/s"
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
