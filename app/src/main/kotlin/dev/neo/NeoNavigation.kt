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

@Composable
internal fun NeoNavigation(pendingRoute: NavKey?, onRouteOpened: () -> Unit) {
    val backStack = rememberNavBackStack(HomeRoute)

    LaunchedEffect(pendingRoute) {
        if (pendingRoute == null) return@LaunchedEffect
        // Home is always the bottom of the stack; any other screen sits on top of it exactly once.
        backStack.removeAll { it != HomeRoute }
        if (pendingRoute != HomeRoute) backStack.add(pendingRoute)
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
        entryProvider = entryProvider { homeEntry() }
    )
}
