package dev.neo.features.power.work

import dev.neo.features.power.data.RefreshResult
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal class PowerRefreshWorkerTest {

    @Test fun `only a network failure is retried, and only three times`() {
        assertTrue(shouldRetry(RefreshResult.Retryable, runAttemptCount = 0))
        assertTrue(shouldRetry(RefreshResult.Retryable, runAttemptCount = 2))
        assertFalse(shouldRetry(RefreshResult.Retryable, runAttemptCount = 3))
        for (result in listOf(RefreshResult.Updated, RefreshResult.Skipped, RefreshResult.Failed)) {
            assertFalse(shouldRetry(result, runAttemptCount = 0))
        }
    }
}
