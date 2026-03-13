package ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.RoutingMode
import kotlinx.datetime.Clock
import models.AssistantMessage
import models.ConversationId
import models.ConversationMessage
import org.koin.compose.koinInject
import presentation.ChatViewModel
import ui.components.LoadingDots
import ui.components.MessageBubble
import ui.components.MessageInput
import ui.components.AppIcons
import ui.theme.OnSurfaceVariant

/**
 * Main chat screen displaying conversation messages and input.
 *
 * Features:
 * - Message list with auto-scroll
 * - Streaming response display
 * - Message input with send/cancel
 * - Model initialization status
 * - Error handling with snackbar
 *
 * @param conversationId Optional conversation ID to load
 * @param onNavigateBack Callback when back is pressed
 * @param onNavigateToSettings Callback to open settings
 * @param viewModel The chat ViewModel (injected via Koin)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    conversationId: ConversationId? = null,
    onNavigateBack: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: ChatViewModel = koinInject()
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // Load conversation if ID provided
    LaunchedEffect(conversationId) {
        conversationId?.let { viewModel.loadConversation(it) }
    }

    // Auto-scroll to bottom on new messages
    LaunchedEffect(uiState.messages.size, uiState.streamingResponse) {
        if (uiState.messages.isNotEmpty()) {
            val lastIndex = uiState.messages.lastIndex
            listState.scrollToItem(lastIndex)
        }
    }

    // Show error in snackbar
    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearError()
        }
    }

    // Initialize model on first load
    LaunchedEffect(Unit) {
        if (!uiState.isModelReady) {
            viewModel.initializeModel()
        }
    }

    Scaffold(
        topBar = {
            ChatTopBar(
                title = uiState.conversationTitle,
                isGenerating = uiState.isGenerating,
                onNavigateBack = onNavigateBack,
                onNewChat = { viewModel.createNewConversation() },
                onDeleteChat = { showDeleteDialog = true },
                onSettings = onNavigateToSettings
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            MessageInput(
                text = uiState.inputText,
                onTextChange = { viewModel.updateInputText(it) },
                onSend = { viewModel.sendMessage() },
                isGenerating = uiState.isGenerating,
                onCancel = { viewModel.cancelGeneration() },
                enabled = uiState.isModelReady,
                modifier = Modifier.fillMaxWidth()
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                // Loading state
                uiState.isLoadingConversations -> {
                    LoadingContent()
                }

                // Model not ready
                !uiState.isModelReady && !uiState.isGenerating -> {
                    InitializingContent(
                        statusMessage = uiState.statusMessage
                    )
                }

                // Chat content
                else -> {
                    ChatContent(
                        messages = uiState.messages,
                        streamingResponse = uiState.streamingResponse,
                        isGenerating = uiState.isGenerating,
                        listState = listState,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    // Delete confirmation dialog
    if (showDeleteDialog) {
        DeleteConversationDialog(
            onConfirm = {
                viewModel.deleteCurrentConversation()
                showDeleteDialog = false
            },
            onDismiss = { showDeleteDialog = false }
        )
    }
}

/**
 * Top app bar for the chat screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatTopBar(
    title: String,
    isGenerating: Boolean,
    onNavigateBack: () -> Unit,
    onNewChat: () -> Unit,
    onDeleteChat: () -> Unit,
    onSettings: () -> Unit
) {
    TopAppBar(
        title = {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface
        ),
        navigationIcon = {
            IconButton(onClick = onNavigateBack) {
                AppIcons.ArrowBack(tint = MaterialTheme.colorScheme.onSurface)
            }
        },
        actions = {
            IconButton(onClick = onNewChat) {
                AppIcons.Add(tint = MaterialTheme.colorScheme.onSurface)
            }
            IconButton(onClick = onDeleteChat) {
                AppIcons.Delete(tint = MaterialTheme.colorScheme.error)
            }
            IconButton(onClick = onSettings) {
                AppIcons.Settings(tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    )
}

/**
 * Loading content shown during initialization.
 */
@Composable
private fun LoadingContent() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(48.dp),
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * Initializing content shown while model loads.
 */
@Composable
private fun InitializingContent(
    statusMessage: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(64.dp),
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = statusMessage.ifEmpty { "Initializing model..." },
            style = MaterialTheme.typography.bodyLarge,
            color = OnSurfaceVariant
        )
    }
}

/**
 * Main chat content with messages.
 */
@Composable
private fun ChatContent(
    messages: List<ConversationMessage>,
    streamingResponse: String,
    isGenerating: Boolean,
    listState: LazyListState,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        // Display all messages
        items(messages) { message ->
            MessageBubble(
                message = message,
                showTimestamp = true
            )
        }

        // Display streaming response
        if (streamingResponse.isNotEmpty()) {
            item {
                MessageBubble(
                    message = AssistantMessage(
                        id = "streaming",
                        content = streamingResponse,
                        timestamp = Clock.System.now(),
                        isComplete = false
                    ),
                    isStreaming = true
                )
            }
        }

        // Display typing indicator when generating but no stream yet
        if (isGenerating && streamingResponse.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    LoadingDots()
                }
            }
        }
    }
}

/**
 * Delete conversation confirmation dialog.
 */
@Composable
private fun DeleteConversationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete conversation") },
        text = { Text("Are you sure you want to delete this conversation? This action cannot be undone.") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Network status indicator.
 */
@Composable
private fun NetworkStatusIndicator(
    isOnline: Boolean,
    routingMode: RoutingMode
) {
    Row(
        modifier = Modifier.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val statusColor = when {
            !isOnline -> MaterialTheme.colorScheme.error
            routingMode == RoutingMode.LOCAL -> MaterialTheme.colorScheme.tertiary
            routingMode == RoutingMode.CLOUD -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.primary
        }

        Box(
            modifier = Modifier
                .size(8.dp)
                .background(statusColor, shape = CircleShape)
        )

        Text(
            text = when {
                !isOnline -> "Offline"
                routingMode == RoutingMode.LOCAL -> "Local"
                routingMode == RoutingMode.CLOUD -> "Cloud"
                else -> "Auto"
            },
            style = MaterialTheme.typography.labelSmall,
            color = OnSurfaceVariant
        )
    }
}