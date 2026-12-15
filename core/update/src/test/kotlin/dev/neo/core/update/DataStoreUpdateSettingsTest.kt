package dev.neo.core.update

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreUpdateSettingsTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun TestScope.realStore(): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = backgroundScope
    ) { temp.root.resolve("update_settings.preferences_pb") }

    /** Storage whose file cannot be read or written, as after a damaged or full disk. */
    private val brokenStore = object : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow { throw IOException("disk") }

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            throw IOException("disk")
    }

    @Test
    fun `nothing is remembered on the first start`() = runTest {
        val settings = DataStoreUpdateSettings(realStore())

        assertNull(settings.lastSeenVersion())
        assertNull(settings.lastAnnouncedVersionCode())
        assertNull(settings.lastCheckedAt.first())
    }

    @Test
    fun `saved values are read back`() = runTest {
        val settings = DataStoreUpdateSettings(realStore())
        val checkedAt = Instant.parse("2026-12-15T20:05:00Z")

        settings.setLastSeenVersion("0.1.0")
        settings.setLastAnnouncedVersionCode(3)
        settings.setLastCheckedAt(checkedAt)

        assertEquals("0.1.0", settings.lastSeenVersion())
        assertEquals(3, settings.lastAnnouncedVersionCode())
        assertEquals(checkedAt, settings.lastCheckedAt.first())
    }

    @Test
    fun `unreadable storage reads as nothing remembered`() = runTest {
        val settings = DataStoreUpdateSettings(brokenStore)

        assertNull(settings.lastSeenVersion())
        assertNull(settings.lastAnnouncedVersionCode())
        assertNull(settings.lastCheckedAt.first())
    }

    @Test
    fun `unwritable storage does not break the caller`() = runTest {
        val settings = DataStoreUpdateSettings(brokenStore)

        settings.setLastSeenVersion("0.1.0")
        settings.setLastAnnouncedVersionCode(3)
        settings.setLastCheckedAt(Instant.parse("2026-12-15T20:05:00Z"))
    }
}
