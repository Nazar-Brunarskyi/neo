package dev.neo.features.settings.ui

import dev.neo.core.update.UpdateRepository
import dev.neo.core.update.UpdateState
import dev.neo.core.update.VersionChange
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class FakeUpdateRepository(initial: UpdateState = UpdateState.Idle) : UpdateRepository {
    val current = MutableStateFlow(initial)
    override val state: StateFlow<UpdateState> = current
    override val lastCheckedAt: Flow<Instant?> = MutableStateFlow(null)

    /** The state a check ends in; null leaves the state as it is. */
    var checkResult: UpdateState? = null

    /** When set, a check shows "checking" and waits for this before it finishes. */
    var checkGate: CompletableDeferred<Unit>? = null
    var versionChange: VersionChange? = null
    var checks = 0
    var installs = 0

    override suspend fun check(): UpdateState {
        checks++
        checkGate?.let { gate ->
            current.value = UpdateState.Checking
            gate.await()
        }
        checkResult?.let { current.value = it }
        return current.value
    }

    // Like the real one: installs only when an update is known.
    override suspend fun downloadAndInstall() {
        val state = current.value
        val known = state is UpdateState.Available ||
            state is UpdateState.Installing ||
            (state is UpdateState.Failed && state.update != null)
        if (known) installs++
    }

    override suspend fun consumeVersionChange(): VersionChange? = versionChange.also { versionChange = null }

    override fun canInstallPackages(): Boolean = true
}
