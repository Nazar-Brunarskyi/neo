package dev.neo.core.update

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
import java.util.concurrent.TimeUnit

/** Looks for a newer version every 6 hours while the app is closed. */
@HiltWorker
internal class UpdateCheckWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val check: BackgroundUpdateCheck
) : CoroutineWorker(context, params) {

    // A few quick retries when the network drops; after that the next 6-hour run is soon enough.
    override suspend fun doWork(): Result =
        if (check.run() && runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()

    companion object {
        private const val WORK_NAME = "update-check"
        private const val INTERVAL_HOURS = 6L
        private const val MAX_RETRIES = 3

        fun schedule(workManager: WorkManager) {
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            // UPDATE keeps the running schedule but applies new settings after an app update.
            workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
