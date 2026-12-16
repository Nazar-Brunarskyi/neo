package dev.neo.features.power.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import dev.neo.features.power.ui.PowerScreen

fun EntryProviderScope<NavKey>.powerEntry(onBack: () -> Unit) {
    entry<PowerRoute> { PowerScreen(onBack = onBack) }
}
