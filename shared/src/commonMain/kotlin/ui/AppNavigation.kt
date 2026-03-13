package ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import models.ConversationId
import org.koin.compose.koinInject
import presentation.ChatViewModel
import ui.screens.ChatScreen
import ui.screens.ConversationListScreen
import ui.screens.DownloadScreen
import ui.screens.SettingsScreen

/**
 * Main navigation component for the app.
 *
 * Uses simple StateFlow-based navigation without external libraries.
 * Manages navigation between ConversationList, Chat, and Settings screens.
 *
 * @param modifier Modifier for the navigation container
 * @param navigationState The navigation state (injected via Koin)
 * @param chatViewModel The chat ViewModel (injected via Koin)
 */
@Composable
fun AppNavigation(
    modifier: Modifier = Modifier.fillMaxSize(),
    navigationState: NavigationState = koinInject(),
    chatViewModel: ChatViewModel = koinInject()
) {
    val currentScreen by navigationState.currentScreen.collectAsState()

    when (val screen = currentScreen) {
        is Screen.ConversationList -> {
            ConversationListScreen(
                onSelectConversation = { conversationId ->
                    navigationState.navigateTo(Screen.Chat(conversationId))
                },
                onNewConversation = {
                    navigationState.navigateTo(Screen.Chat())
                },
                onNavigateToSettings = {
                    navigationState.navigateTo(Screen.Settings)
                },
                viewModel = chatViewModel
            )
        }

        is Screen.Chat -> {
            ChatScreen(
                conversationId = screen.conversationId,
                onNavigateBack = {
                    navigationState.goBack()
                },
                onNavigateToSettings = {
                    navigationState.navigateTo(Screen.Settings)
                },
                viewModel = chatViewModel
            )
        }

        is Screen.Settings -> {
            SettingsScreen(
                onNavigateBack = {
                    navigationState.goBack()
                },
                onNavigateToDownload = {
                    navigationState.navigateTo(Screen.Download)
                },
                chatViewModel = chatViewModel
            )
        }

        is Screen.Download -> {
            DownloadScreen(
                onNavigateBack = {
                    navigationState.goBack()
                }
            )
        }
    }
}

/**
 * Extension function to create a new conversation and navigate to it.
 *
 * @param conversationId The ID of the newly created conversation
 */
fun NavigationState.navigateToNewConversation(conversationId: ConversationId) {
    navigateTo(Screen.Chat(conversationId))
}

/**
 * Extension function to navigate to existing conversation.
 *
 * @param conversationId The ID of the conversation to open
 */
fun NavigationState.navigateToConversation(conversationId: ConversationId) {
    navigateTo(Screen.Chat(conversationId))
}

/**
 * Extension function to reset to conversation list.
 */
fun NavigationState.navigateToHome() {
    navigateToRoot()
}