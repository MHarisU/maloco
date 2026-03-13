package ui.navigation

import models.ConversationId

/**
 * Sealed class representing all screens in the app.
 *
 * Used for type-safe navigation between different views.
 */
sealed class Screen {
    /**
     * List of all conversations.
     * This is the home screen of the app.
     */
    object ConversationList : Screen()

    /**
     * Chat screen for a specific conversation.
     *
     * @param conversationId The ID of the conversation to display.
     *                        If null, creates a new conversation.
     */
    data class Chat(val conversationId: ConversationId? = null) : Screen()

    /**
     * Settings screen for app configuration.
     */
    object Settings : Screen()

    /**
     * Model download screen.
     */
    object Download : Screen()
}