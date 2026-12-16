package dev.neo.features.settings.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import dev.neo.features.settings.ui.SettingsScreen

fun EntryProviderScope<NavKey>.settingsEntry(onBack: () -> Unit) {
    entry<SettingsRoute> { SettingsScreen(onBack = onBack) }
}
