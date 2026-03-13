package ui.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import models.ConversationId

/**
 * Simple navigation state management for the app.
 *
 * Uses a back stack to support navigation history and back navigation.
 * No external navigation library needed for this simple use case.
 *
 * @property initialScreen The screen to start with (defaults to ConversationList)
 */
class NavigationState(
    initialScreen: Screen = Screen.ConversationList
) {
    private val _backStack = MutableStateFlow<List<Screen>>(listOf(initialScreen))

    /**
     * The current back stack of screens.
     */
    val backStack: StateFlow<List<Screen>> = _backStack.asStateFlow()

    /**
     * The current screen being displayed.
     */
    val currentScreen: StateFlow<Screen> = MutableStateFlow(initialScreen).also { flow ->
        // Keep currentScreen in sync with backStack - using collect here isn't ideal
        // Instead we'll just compute it on demand
    }

    /**
     * Whether there are screens to go back to.
     */
    val canGoBack: StateFlow<Boolean> = MutableStateFlow(initialScreen !is Screen.ConversationList)

    /**
     * Navigate to a new screen.
     *
     * @param screen The screen to navigate to
     */
    fun navigateTo(screen: Screen) {
        val currentBackStack = _backStack.value
        _backStack.value = currentBackStack + screen
        (currentScreen as MutableStateFlow).value = screen
        (canGoBack as MutableStateFlow).value = _backStack.value.size > 1
    }

    /**
     * Navigate to a new screen, replacing the current screen.
     *
     * @param screen The screen to navigate to
     */
    fun replaceWith(screen: Screen) {
        val currentBackStack = _backStack.value
        val newBackStack = if (currentBackStack.isNotEmpty()) {
            currentBackStack.dropLast(1) + screen
        } else {
            listOf(screen)
        }
        _backStack.value = newBackStack
        (currentScreen as MutableStateFlow).value = newBackStack.last()
        (canGoBack as MutableStateFlow).value = newBackStack.size > 1
    }

    /**
     * Go back to the previous screen.
     *
     * @return True if navigation was successful, false if at the root screen
     */
    fun goBack(): Boolean {
        val currentBackStack = _backStack.value
        if (currentBackStack.size > 1) {
            val newBackStack = currentBackStack.dropLast(1)
            _backStack.value = newBackStack
            (currentScreen as MutableStateFlow).value = newBackStack.last()
            (canGoBack as MutableStateFlow).value = newBackStack.size > 1
            return true
        }
        return false
    }

    /**
     * Navigate back to the root screen (ConversationList).
     */
    fun navigateToRoot() {
        _backStack.value = listOf(Screen.ConversationList)
        (currentScreen as MutableStateFlow).value = Screen.ConversationList
        (canGoBack as MutableStateFlow).value = false
    }

    /**
     * Clear the navigation stack and start fresh with a new screen.
     *
     * @param screen The screen to make the new root
     */
    fun resetTo(screen: Screen) {
        _backStack.value = listOf(screen)
        (currentScreen as MutableStateFlow).value = screen
        (canGoBack as MutableStateFlow).value = false
    }
}