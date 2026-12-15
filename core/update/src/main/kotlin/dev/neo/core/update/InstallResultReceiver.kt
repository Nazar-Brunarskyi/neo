package dev.neo.core.update

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Receives what the system installer says about the session started by [PackageSessionInstaller]. */
@AndroidEntryPoint
internal class InstallResultReceiver : BroadcastReceiver() {

    @Inject
    lateinit var sink: InstallResultSink

    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, NO_SESSION)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        Log.i(TAG, "Install session $sessionId status $status: $message")

        when (status) {
            // Android wants the owner to confirm in its own window. It can happen even for a self-update.
            // If NeO is not on screen the system silently refuses to open the window; the screen then
            // stays at "installing" and offers "try again".
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmation = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                if (confirmation == null) {
                    sink.onInstallResult(sessionId, UpdateFailure.Unknown)
                    return
                }
                try {
                    context.startActivity(confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: ActivityNotFoundException) {
                    sink.onInstallResult(sessionId, UpdateFailure.Unknown)
                }
            }

            // After a successful self-update the system usually stops this process before this arrives.
            PackageInstaller.STATUS_SUCCESS -> sink.onInstallResult(sessionId, null)

            else -> sink.onInstallResult(sessionId, installFailureFor(status, message))
        }
    }

    private companion object {
        const val TAG = "NeoUpdate"
        const val NO_SESSION = -1
    }
}
