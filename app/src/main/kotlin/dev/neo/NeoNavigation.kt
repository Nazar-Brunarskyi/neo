package dev.neo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.neo.features.home.navigation.HomeRoute
import dev.neo.features.home.navigation.homeEntry
import dev.neo.features.power.navigation.powerEntry
import dev.neo.features.settings.navigation.settingsEntry

@Composable
internal fun NeoNavigation(pendingRoute: NavKey?, onRouteOpened: () -> Unit) {
    val backStack = rememberNavBackStack(HomeRoute)

    LaunchedEffect(pendingRoute) {
        if (pendingRoute == null) return@LaunchedEffect
        val stack = stackFor(pendingRoute)
        backStack.clear()
        backStack.addAll(stack)
        onRouteOpened()
    }

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            // Without it every ViewModel lives as long as the Activity.
            rememberViewModelStoreNavEntryDecorator()
        ),
        entryProvider = entryProvider {
            homeEntry()
            powerEntry(onBack = { backStack.removeLastOrNull() })
            settingsEntry(onBack = { backStack.removeLastOrNull() })
        }
    )
}
