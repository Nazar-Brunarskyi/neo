package dev.neo.features.power.widget

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Tells a live widget session to recompute "now".
 *
 * updateAll() on a running Glance session recomposes nothing whose inputs did not change, and the
 * session's own delay() counts uptime, which stands still while the phone sleeps. Without this signal a
 * boundary alarm that fires after a sleep would leave the old status on screen.
 */
@Singleton
internal class PowerRedrawSignal @Inject constructor() {
    private val state = MutableStateFlow(0)

    val generation: StateFlow<Int> = state.asStateFlow()

    fun bump() {
        state.update { it + 1 }
    }
}
