package dev.neo.features.home.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import dev.neo.features.home.ui.HomeScreen

/** One row of the home list. `app` supplies the rows, so home does not know the other features. */
data class HomeSection(val id: String, val title: String, val onClick: () -> Unit)

fun EntryProviderScope<NavKey>.homeEntry(sections: List<HomeSection>, onOpenSettings: () -> Unit) {
    entry<HomeRoute> { HomeScreen(sections = sections, onOpenSettings = onOpenSettings) }
}
