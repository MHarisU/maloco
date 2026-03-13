package ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.datetime.Instant
import models.Conversation
import models.ConversationId
import org.koin.compose.koinInject
import presentation.ChatViewModel
import ui.components.AppIcons
import ui.theme.OnSurfaceVariant

/**
 * Screen displaying list of conversations.
 *
 * Features:
 * - List of recent conversations with preview
 * - FAB to create new conversation
 * - Delete individual conversations
 * - Navigate to settings
 *
 * @param onSelectConversation Callback when a conversation is selected
 * @param onNewConversation Callback to create new conversation
 * @param onNavigateToSettings Callback to open settings
 * @param viewModel The chat ViewModel (injected via Koin)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationListScreen(
    onSelectConversation: (ConversationId) -> Unit,
    onNewConversation: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChatViewModel = koinInject()
) {
    val uiState by viewModel.uiState.collectAsState()

    Scaffold(
        modifier = modifier,
        topBar = {
            ConversationListTopBar(
                onSettings = onNavigateToSettings
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNewConversation,
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                AppIcons.Add(
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                uiState.isLoadingConversations -> {
                    LoadingContent()
                }
                uiState.conversations.isEmpty() -> {
                    EmptyStateContent(
                        onNewConversation = onNewConversation
                    )
                }
                else -> {
                    ConversationList(
                        conversations = uiState.conversations,
                        onSelectConversation = onSelectConversation,
                        onDeleteConversation = { viewModel.deleteConversation(it) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

/**
 * Top app bar for the conversation list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConversationListTopBar(
    onSettings: () -> Unit
) {
    TopAppBar(
        title = {
            Text(text = "Maloco")
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface
        ),
        actions = {
            IconButton(onClick = onSettings) {
                AppIcons.Settings(
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    )
}

/**
 * Loading content shown while fetching conversations.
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
 * Empty state when no conversations exist.
 */
@Composable
private fun EmptyStateContent(
    onNewConversation: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AppIcons.Chat(
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "No conversations yet",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Start a new conversation by tapping the + button",
            style = MaterialTheme.typography.bodyMedium,
            color = OnSurfaceVariant
        )

        Spacer(modifier = Modifier.height(24.dp))
    }
}

/**
 * List of conversations.
 */
@Composable
private fun ConversationList(
    conversations: List<Conversation>,
    onSelectConversation: (ConversationId) -> Unit,
    onDeleteConversation: (ConversationId) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        items(
            items = conversations,
            key = { it.id.value }
        ) { conversation ->
            ConversationItem(
                conversation = conversation,
                onClick = { onSelectConversation(conversation.id) },
                onDelete = { onDeleteConversation(conversation.id) }
            )
        }
    }
}

/**
 * Individual conversation item in the list.
 */
@Composable
private fun ConversationItem(
    conversation: Conversation,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Conversation icon
        AppIcons.Chat(
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.width(12.dp))

        // Conversation content
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = conversation.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Last message preview (if available)
            val lastMessage = conversation.messages.lastOrNull()
            if (lastMessage != null) {
                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = lastMessage.content.take(50) +
                            if (lastMessage.content.length > 50) "..." else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Timestamp
        Text(
            text = formatRelativeTime(conversation.updatedAt),
            style = MaterialTheme.typography.labelSmall,
            color = OnSurfaceVariant
        )

        // Delete button
        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(40.dp)
        ) {
            AppIcons.Delete(
                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
            )
        }
    }
}

/**
 * Format a timestamp as relative time.
 *
 * @param instant The timestamp to format
 * @return Relative time string (e.g., "2m", "1h", "Yesterday")
 */
private fun formatRelativeTime(instant: Instant): String {
    val now = kotlinx.datetime.Clock.System.now()
    val diffMs = now.toEpochMilliseconds() - instant.toEpochMilliseconds()

    val minutes = diffMs / 60_000
    val hours = diffMs / 3_600_000
    val days = diffMs / 86_400_000

    return when {
        minutes < 1 -> "now"
        minutes < 60 -> "${minutes}m"
        hours < 24 -> "${hours}h"
        days == 1L -> "Yesterday"
        days < 7 -> "${days}d"
        else -> {
            // Format as date for older items
            "Older"
        }
    }
}