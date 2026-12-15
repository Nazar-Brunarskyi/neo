package dev.neo.features.home.work

import dev.neo.core.data.AppStartTask
import dev.neo.core.data.ApplicationScope
import dev.neo.core.update.UpdateRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Redraws the status widget on every process start and after every update check. The check is made
 * by the update module, which cannot call into this feature, so the widget follows its result here.
 */
internal class HomeStartTask @Inject constructor(
    private val surfaces: HomeSurfaces,
    private val repository: UpdateRepository,
    @ApplicationScope private val scope: CoroutineScope
) : AppStartTask {

    override suspend fun onAppStart() {
        // Launched, not awaited: this flow never ends and other start tasks must still run.
        // Its first value redraws the widget at start, which also revives it after a force stop.
        scope.launch {
            repository.lastCheckedAt.collect { surfaces.sync() }
        }
    }
}
