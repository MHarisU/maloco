package ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Placeholder for shared ChatScreen.
 *
 * The actual implementation is in ui.screens.ChatScreen.
 * Use ui.screens.ChatScreen directly or use AppNavigation for full navigation.
 */

/**
 * Entry point for the ChatScreen.
 *
 * Delegates to the actual implementation in ui.screens.
 *
 * @param modifier Modifier for the screen
 */
@Composable
fun ChatScreen(modifier: Modifier = Modifier) {
    // This is a placeholder - use AppNavigation for full navigation
    // or ui.screens.ConversationListScreen directly
    ui.screens.ConversationListScreen(
        onSelectConversation = {},
        onNewConversation = {},
        onNavigateToSettings = {},
        modifier = modifier
    )
}