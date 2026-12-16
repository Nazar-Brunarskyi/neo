package dev.neo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.neo.features.home.navigation.HomeRoute
import dev.neo.features.home.navigation.HomeSection
import dev.neo.features.home.navigation.homeEntry
import dev.neo.features.power.navigation.PowerRoute
import dev.neo.features.power.navigation.powerEntry
import dev.neo.features.settings.navigation.SettingsRoute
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

    // The entry provider has no composable context, so the title is read here.
    val powerTitle = stringResource(R.string.app_section_power)

    // A double tap must not open the same screen twice.
    fun open(route: NavKey) {
        if (backStack.lastOrNull() != route) backStack.add(route)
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
            homeEntry(
                sections = listOf(HomeSection(id = "power", title = powerTitle, onClick = { open(PowerRoute) })),
                onOpenSettings = { open(SettingsRoute) }
            )
            powerEntry(onBack = { popTo(backStack, PowerRoute) })
            settingsEntry(onBack = { popTo(backStack, SettingsRoute) })
        }
    )
}
