package dev.neo.features.home.widget

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.neo.core.update.UpdateConfig
import dev.neo.core.update.UpdateRepository
import java.time.Clock

// Glance widgets are created by the system, so they cannot be injected; they ask for what they need.
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface StatusWidgetEntryPoint {
    fun updateRepository(): UpdateRepository

    fun updateConfig(): UpdateConfig

    fun clock(): Clock
}
