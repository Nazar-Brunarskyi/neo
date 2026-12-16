package dev.neo.features.power.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.neo.features.power.model.PowerData
import dev.neo.features.power.model.TodayOutcome
import dev.neo.features.power.outage
import dev.neo.features.power.powerData
import dev.neo.features.power.publication
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

internal class DataStorePowerStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    // The same corruption handler as the app's store, so a damaged file behaves as it does on the phone.
    private fun TestScope.realStore(): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        corruptionHandler = powerSettingsCorruptionHandler(),
        scope = backgroundScope
    ) { temp.root.resolve("power_settings.preferences_pb") }

    /** Storage whose file cannot be read or written, as after a damaged or full disk. */
    private val brokenStore = object : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow { throw IOException("disk") }

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            throw IOException("disk")
    }

    private val full = powerData(
        publication("2026-12-16", "3.1" to listOf(outage("06:00", "09:30")), "5.1" to emptyList(), asOf = "2026-12-15T21:32"),
        publication("2026-12-17", "3.1" to listOf(outage("00:00", "04:00")), asOf = null),
        outcome = TodayOutcome.Empty
    )

    @Test
    fun `a fresh store is empty`() = runTest {
        assertEquals(PowerData(), DataStorePowerStore(realStore()).data.first())
    }

    @Test
    fun `everything saved is read back`() = runTest {
        val store = DataStorePowerStore(realStore())
        store.update { full }
        assertEquals(full, store.data.first())
    }

    @Test
    fun `a removed publication is removed from the file`() = runTest {
        val store = DataStorePowerStore(realStore())
        store.update { full }
        store.update { it.copy(publications = it.publications - LocalDate.of(2026, 12, 16)) }
        assertEquals(setOf(LocalDate.of(2026, 12, 17)), store.data.first().publications.keys)
    }

    @Test
    fun `unreadable storage reads as nothing saved and a failed write does not throw`() = runTest {
        val store = DataStorePowerStore(brokenStore)
        assertEquals(PowerData(), store.data.first())
        store.update { full }
        assertEquals(PowerData(), store.data.first())
    }

    @Test
    fun `a damaged publication is skipped, the rest survives`() = runTest {
        val raw = realStore()
        val store = DataStorePowerStore(raw)
        store.update { full }
        raw.edit { it[stringPreferencesKey("publication_2026-12-16")] = "{not json" }
        assertEquals(setOf(LocalDate.of(2026, 12, 17)), store.data.first().publications.keys)
        assertEquals("3.1", store.data.first().group)
    }

    @Test
    fun `a corrupted file is replaced and the next save is kept`() = runTest {
        temp.root.resolve("power_settings.preferences_pb").writeBytes(ByteArray(16) { 0xFF.toByte() })
        val store = DataStorePowerStore(realStore())
        assertEquals(PowerData(), store.data.first())
        store.update { full }
        assertEquals(full, store.data.first())
    }

    @Test
    fun `the lock screen switch is off by default and survives a restart`() = runTest {
        val store = DataStorePowerStore(realStore())
        assertEquals(false, store.data.first().lockScreenStatus)
        store.update { it.copy(lockScreenStatus = true) }
        assertEquals(true, store.data.first().lockScreenStatus)
        store.update { it.copy(lockScreenStatus = false) }
        assertEquals(false, store.data.first().lockScreenStatus)
    }
}
