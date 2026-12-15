package dev.neo.core.update

import android.content.Context
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.neo.core.data.AppStartTask
import javax.inject.Inject

/**
 * Puts the update machinery back in place on every process start: after an app update or a force stop
 * the periodic check may be gone, and a notification about the version now running is stale.
 */
internal class UpdateStartTask @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notifier: UpdateNotifier,
    private val check: BackgroundUpdateCheck
) : AppStartTask {

    override suspend fun onAppStart() {
        notifier.createChannel()
        UpdateCheckWorker.schedule(WorkManager.getInstance(context))
        check.withdrawStaleAnnouncement()
    }
}
