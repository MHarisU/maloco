package ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import kotlinx.datetime.Instant
import models.AssistantMessage
import models.ConversationMessage
import models.MessageRole
import models.SystemMessage
import models.UserMessage
import ui.theme.AssistantMessageBackground
import ui.theme.OnBackground
import ui.theme.OnSurfaceVariant
import ui.theme.SystemMessageBackground
import ui.theme.UserMessageBackground

/**
 * Chat message bubble with role-based styling.
 *
 * Displays different styles for user, assistant, and system messages:
 * - User: Blue background, aligned right
 * - Assistant: Purple background, aligned left
 * - System: Gray background, centered
 *
 * @param message The message to display
 * @param isStreaming Whether this message is currently being streamed
 * @param showTimestamp Whether to show the message timestamp
 * @param modifier Modifier for the bubble
 */
@Composable
fun MessageBubble(
    message: ConversationMessage,
    isStreaming: Boolean = false,
    showTimestamp: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isUser = message is UserMessage
    val isSystem = message is SystemMessage

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = when {
            isUser -> Arrangement.End
            isSystem -> Arrangement.Center
            else -> Arrangement.Start
        }
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .background(
                    color = when {
                        isUser -> UserMessageBackground
                        isSystem -> SystemMessageBackground
                        else -> AssistantMessageBackground
                    },
                    shape = RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isUser) 16.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 16.dp
                    )
                )
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Column {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = OnBackground
                )

                if (isStreaming && message is AssistantMessage) {
                    StreamingCursor()
                }

                if (showTimestamp) {
                    Text(
                        text = formatTimestamp(message.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = OnSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .alpha(0.7f)
                    )
                }
            }
        }
    }
}

/**
 * Animated cursor for streaming messages.
 */
@Composable
private fun StreamingCursor() {
    val infiniteTransition = rememberInfiniteTransition(label = "cursor")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cursor_alpha"
    )

    Text(
        text = "|",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.alpha(alpha)
    )
}

/**
 * Format timestamp for display.
 *
 * @param timestamp The instant to format
 * @return Formatted time string (e.g., "10:30 AM")
 */
private fun formatTimestamp(timestamp: Instant): String {
    val localDateTime = timestamp.toEpochMilliseconds()
    // Simple formatting - in production, use proper timezone-aware formatting
    val hours = ((localDateTime / 3_600_000) % 24).toInt()
    val minutes = ((localDateTime / 60_000) % 60).toInt()
    val amPm = if (hours < 12) "AM" else "PM"
    val displayHours = if (hours % 12 == 0) 12 else hours % 12
    return String.format("%d:%02d %s", displayHours, minutes, amPm)
}

/**
 * Preview of message bubbles in different states.
 */
@Composable
fun MessageBubblePreview() {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MessageBubble(
            message = UserMessage(
                id = "1",
                content = "Hello, how are you?",
                timestamp = kotlinx.datetime.Clock.System.now()
            )
        )

        MessageBubble(
            message = AssistantMessage(
                id = "2",
                content = "I'm doing well, thank you for asking!",
                timestamp = kotlinx.datetime.Clock.System.now()
            )
        )

        MessageBubble(
            message = AssistantMessage(
                id = "3",
                content = "This message is still being streamed",
                timestamp = kotlinx.datetime.Clock.System.now(),
                isComplete = false
            ),
            isStreaming = true
        )

        MessageBubble(
            message = SystemMessage(
                id = "4",
                content = "System message: You are now connected."
            )
        )
    }
}