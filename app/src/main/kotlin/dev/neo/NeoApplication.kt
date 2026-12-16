package dev.neo

import android.app.Application
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import dev.neo.core.data.AppStartTask
import dev.neo.core.data.ApplicationScope
import dev.neo.core.data.runStartTasks
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@HiltAndroidApp
class NeoApplication :
    Application(),
    Configuration.Provider {

    @Inject
    lateinit var startTasks: Set<@JvmSuppressWildcards AppStartTask>

    @Inject
    @ApplicationScope
    lateinit var appScope: CoroutineScope

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    // Read lazily by WorkManager, after injection has happened.
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    // Lets BootReceiver keep the process alive until the start tasks have finished.
    lateinit var startJob: Job
        private set

    override fun onCreate() {
        super.onCreate()
        // Every process start, whatever woke the app: open, widget, worker, broadcast.
        startJob = appScope.launch {
            runStartTasks(startTasks) { task, error ->
                Log.e(TAG, "Start task failed: ${task::class.simpleName}", error)
            }
        }
    }

    private companion object {
        const val TAG = "NeoApplication"
    }
}
