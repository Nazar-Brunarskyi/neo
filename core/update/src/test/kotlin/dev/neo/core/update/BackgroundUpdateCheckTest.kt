package dev.neo.core.update

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundUpdateCheckTest {

    private val repository = FakeUpdateRepository()
    private val settings = FakeUpdateSettings()
    private val announced = mutableListOf<AvailableUpdate>()
    private var notificationsAllowed = true
    private var withdrawn = 0
    private val announcer = object : UpdateAnnouncer {
        override fun announce(update: AvailableUpdate): Boolean {
            announced += update
            return notificationsAllowed
        }

        override fun withdraw() {
            withdrawn++
        }
    }
    private val config = UpdateConfig(feedUrl = "https://h.example/update.json", versionCode = 2, versionName = "0.1.1")
    private val check = BackgroundUpdateCheck(repository, settings, announcer, config)

    private fun update(versionCode: Int) =
        AvailableUpdate(versionCode, "0.1.$versionCode", "https://h.example/neo.apk", "0".repeat(64), "")

    @Test
    fun `a new version is announced once`() = runTest {
        repository.next = UpdateState.Available(update(3))

        check.run()
        check.run()

        assertEquals(listOf(update(3)), announced)
    }

    @Test
    fun `an even newer version is announced again`() = runTest {
        repository.next = UpdateState.Available(update(3))
        check.run()
        repository.next = UpdateState.Available(update(4))

        check.run()

        assertEquals(listOf(update(3), update(4)), announced)
    }

    @Test
    fun `nothing is announced when the app is up to date`() = runTest {
        repository.next = UpdateState.UpToDate

        val retry = check.run()

        assertTrue(announced.isEmpty())
        assertFalse(retry)
    }

    @Test
    fun `a network failure asks for a retry`() = runTest {
        repository.next = UpdateState.Failed(UpdateFailure.Network, update = null)

        assertTrue(check.run())
    }

    @Test
    fun `a broken manifest does not ask for a retry`() = runTest {
        repository.next = UpdateState.Failed(UpdateFailure.BadManifest, update = null)

        assertFalse(check.run())
    }

    @Test
    fun `a notification that could not be shown is tried again`() = runTest {
        notificationsAllowed = false
        repository.next = UpdateState.Available(update(3))

        check.run()
        check.run()

        assertEquals(2, announced.size)
    }

    @Test
    fun `the notification is withdrawn once that version is installed`() = runTest {
        settings.announced = 2

        check.withdrawStaleAnnouncement()

        assertEquals(1, withdrawn)
    }

    @Test
    fun `the notification stays while the announced version is still ahead`() = runTest {
        settings.announced = 3

        check.withdrawStaleAnnouncement()

        assertEquals(0, withdrawn)
    }
}
