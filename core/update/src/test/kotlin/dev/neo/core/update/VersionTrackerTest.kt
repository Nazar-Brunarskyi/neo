package dev.neo.core.update

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VersionTrackerTest {

    @Test
    fun `the first start reports no change and remembers the version`() = runTest {
        val settings = FakeUpdateSettings(seen = null)

        val change = VersionTracker(settings, currentVersionName = "0.1.0").consumeVersionChange()

        assertNull(change)
        assertEquals("0.1.0", settings.seen)
    }

    @Test
    fun `the same version reports no change`() = runTest {
        val settings = FakeUpdateSettings(seen = "0.1.0")

        assertNull(VersionTracker(settings, currentVersionName = "0.1.0").consumeVersionChange())
    }

    @Test
    fun `a new version is reported once`() = runTest {
        val settings = FakeUpdateSettings(seen = "0.1.0")
        val tracker = VersionTracker(settings, currentVersionName = "0.1.1")

        assertEquals(VersionChange(from = "0.1.0", to = "0.1.1"), tracker.consumeVersionChange())
        assertNull(tracker.consumeVersionChange())
        assertEquals("0.1.1", settings.seen)
    }
}
