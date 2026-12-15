package dev.neo.features.home.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import dev.neo.features.home.ui.HomeScreen

fun EntryProviderScope<NavKey>.homeEntry() {
    entry<HomeRoute> { HomeScreen() }
}
