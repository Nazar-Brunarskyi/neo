package dev.neo.features.power.widget

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.neo.features.power.data.PowerRepository
import java.time.Clock

// Glance widgets are created by the system, so they cannot be injected; they ask for what they need.
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface PowerWidgetEntryPoint {
    fun powerRepository(): PowerRepository

    fun clock(): Clock

    fun redrawSignal(): PowerRedrawSignal
}
