package dev.neo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Has no logic of its own: receiving the broadcast starts the process, and the start tasks restore
 * alarms, work and widgets. This only keeps the process alive until they are done.
 */
internal class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as? NeoApplication ?: return
        val pending = goAsync()
        app.appScope.launch {
            try {
                // A broadcast has about ten seconds; a slow task must not make the system kill us.
                withTimeoutOrNull(JOIN_TIMEOUT_MS) { app.startJob.join() }
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val JOIN_TIMEOUT_MS = 8_000L
    }
}
