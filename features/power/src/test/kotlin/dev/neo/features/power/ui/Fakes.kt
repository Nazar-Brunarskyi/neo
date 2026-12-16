package dev.neo.features.power.ui

import dev.neo.features.power.data.PowerRepository
import dev.neo.features.power.data.RefreshResult
import dev.neo.features.power.model.PowerData
import dev.neo.features.power.work.PowerSurfaces
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakePowerRepository(initial: PowerData = PowerData()) : PowerRepository {
    val current = MutableStateFlow(initial)
    var refreshes = 0

    /** When set, refresh() waits for it, so a test can look at the "refreshing" state. */
    var refreshGate: CompletableDeferred<Unit>? = null

    override fun observePower(): Flow<PowerData> = current

    override suspend fun selectGroup(group: String) {
        current.value = current.value.copy(group = group)
    }

    override suspend fun setLockScreenStatus(enabled: Boolean) {
        current.value = current.value.copy(lockScreenStatus = enabled)
    }

    override suspend fun refresh(): RefreshResult {
        refreshes++
        refreshGate?.await()
        return RefreshResult.Updated
    }
}

internal class FakePowerSurfaces : PowerSurfaces {
    var syncs = 0

    override suspend fun sync() {
        syncs++
    }
}

/** Zone is UTC on purpose: the screen must still count in Europe/Kyiv. */
internal class MutableClock(var now: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = this

    override fun instant(): Instant = now
}
