package dev.neo.features.power.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import dev.neo.core.data.ApplicationScope
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Fires at a status boundary: redraws the widget and sets the alarm for the next one. */
@AndroidEntryPoint
internal class PowerBoundaryReceiver : BroadcastReceiver() {
    @Inject
    lateinit var surfaces: PowerSurfaces

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        // Keeps the process alive until the coroutine ends.
        val pending = goAsync()
        scope.launch {
            try {
                surfaces.sync()
            } finally {
                pending.finish()
            }
        }
    }
}
