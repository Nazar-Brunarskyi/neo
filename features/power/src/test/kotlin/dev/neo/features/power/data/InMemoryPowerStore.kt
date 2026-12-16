package dev.neo.features.power.data

import dev.neo.features.power.model.PowerData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal class InMemoryPowerStore(initial: PowerData = PowerData()) : PowerStore {
    private val state = MutableStateFlow(initial)

    override val data: Flow<PowerData> = state

    override suspend fun update(transform: (PowerData) -> PowerData) {
        state.update(transform)
    }
}
