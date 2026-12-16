package dev.neo.features.power.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.neo.features.power.data.PowerRepository
import dev.neo.features.power.data.RefreshResult
import java.util.concurrent.TimeUnit

private const val MAX_RETRIES = 3

/** Pure part of the worker: a network failure is worth a few quick retries, anything else waits for the next run. */
internal fun shouldRetry(result: RefreshResult, runAttemptCount: Int): Boolean =
    result == RefreshResult.Retryable && runAttemptCount < MAX_RETRIES

/** Fetches the schedule every 15 minutes while the app is closed. */
@HiltWorker
internal class PowerRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: PowerRepository,
    private val surfaces: PowerSurfaces
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val result = repository.refresh()
        // Whatever the result: the "now" mark and the stale-data mark move with time, not with data.
        surfaces.sync()
        return if (shouldRetry(result, runAttemptCount)) Result.retry() else Result.success()
    }

    companion object {
        private const val NAME = "power-refresh"
        private const val INTERVAL_MINUTES = 15L

        fun schedule(workManager: WorkManager) {
            val request = PeriodicWorkRequestBuilder<PowerRefreshWorker>(INTERVAL_MINUTES, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            // UPDATE keeps the original enqueue time, so calling this on every app start does not reset the timer.
            workManager.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
