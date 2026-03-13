package ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/**
 * Message input field with send button.
 *
 * Provides a text input field for composing messages with:
 * - Send button to submit the message
 * - Cancel button during generation to stop streaming
 * - Placeholder text when empty
 * - Single-line or multi-line input options
 *
 * @param text Current input text
 * @param onTextChange Callback when text changes
 * @param onSend Callback when send button is pressed
 * @param isGenerating Whether generation is in progress
 * @param onCancel Callback when cancel button is pressed during generation
 * @param placeholder Placeholder text for empty input
 * @param enabled Whether the input is enabled
 * @param modifier Modifier for the component
 */
@Composable
fun MessageInput(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    isGenerating: Boolean = false,
    onCancel: () -> Unit = {},
    placeholder: String = "Type a message...",
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text(placeholder) },
                enabled = enabled && !isGenerating,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Send
                ),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (text.isNotBlank()) {
                            onSend()
                        }
                    }
                ),
                shape = RoundedCornerShape(24.dp)
            )

            if (isGenerating) {
                // Cancel button during generation
                IconButton(
                    onClick = onCancel,
                    enabled = true
                ) {
                    AppIcons.Close(
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                // Send button
                IconButton(
                    onClick = onSend,
                    enabled = enabled && text.isNotBlank()
                ) {
                    AppIcons.Send(
                        tint = if (text.isNotBlank()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

/**
 * Compact message input for smaller screens.
 */
@Composable
fun CompactMessageInput(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    isGenerating: Boolean = false,
    onCancel: () -> Unit = {},
    placeholder: String = "Message...",
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier.weight(1f),
            placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyMedium) },
            enabled = enabled && !isGenerating,
            maxLines = 3,
            singleLine = false,
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Send
            ),
            keyboardActions = KeyboardActions(
                onSend = {
                    if (text.isNotBlank()) {
                        onSend()
                    }
                }
            ),
            shape = RoundedCornerShape(20.dp)
        )

        if (isGenerating) {
            IconButton(onClick = onCancel) {
                AppIcons.Close(
                    tint = MaterialTheme.colorScheme.error
                )
            }
        } else {
            IconButton(
                onClick = onSend,
                enabled = enabled && text.isNotBlank()
            ) {
                AppIcons.Send(
                    tint = if (text.isNotBlank()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}