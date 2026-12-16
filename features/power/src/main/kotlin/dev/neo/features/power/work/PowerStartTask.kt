package dev.neo.features.power.work

import android.content.Context
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.neo.core.data.AppStartTask
import dev.neo.core.data.ApplicationScope
import dev.neo.features.power.data.PowerRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Restores the periodic work, the alarm and the widget after every process start. */
internal class PowerStartTask @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: PowerRepository,
    private val surfaces: PowerSurfaces,
    @ApplicationScope private val scope: CoroutineScope
) : AppStartTask {

    override suspend fun onAppStart() {
        PowerRefreshWorker.schedule(WorkManager.getInstance(context))
        surfaces.sync()
        // Launched, not awaited: a start task must not wait for the network.
        scope.launch {
            repository.refresh()
            surfaces.sync()
        }
    }
}
