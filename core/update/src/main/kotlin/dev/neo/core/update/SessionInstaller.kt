package dev.neo.core.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.neo.core.data.IoDispatcher
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Hands a verified APK to the system installer. */
internal interface SessionInstaller {
    /** Whether the owner has allowed NeO to install apps ("Install unknown apps" in system settings). */
    fun canInstall(): Boolean

    /**
     * Starts the install. [onSessionCreated] is called with the session id just before the system is
     * asked to install. Returns null when the system accepted the request; the outcome then arrives in
     * [InstallResultReceiver]. Returns a failure when the session could not be started.
     */
    suspend fun commit(apk: File, onSessionCreated: (sessionId: Int) -> Unit): UpdateFailure?

    /** Drops a session that is no longer wanted. Safe to call for a session that is already gone. */
    fun abandon(sessionId: Int)
}

internal class PackageSessionInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : SessionInstaller {

    private val packageInstaller get() = context.packageManager.packageInstaller

    override fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    override suspend fun commit(apk: File, onSessionCreated: (sessionId: Int) -> Unit): UpdateFailure? =
        withContext(ioDispatcher) {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(apk.length())
                setInstallReason(PackageManager.INSTALL_REASON_USER)
                // NeO updates itself, so Android may skip its own confirmation. Play Protect still asks.
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            var sessionId: Int? = null
            val failure = try {
                val id = packageInstaller.createSession(params)
                sessionId = id
                packageInstaller.openSession(id).use { session ->
                    session.openWrite(apk.name, 0, apk.length()).use { output ->
                        apk.inputStream().use { input -> input.copyTo(output) }
                        session.fsync(output)
                    }
                    // Mutable on purpose: the system writes the status and message into this intent.
                    val callback = PendingIntent.getBroadcast(
                        context,
                        id,
                        Intent(context, InstallResultReceiver::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                    )
                    onSessionCreated(id)
                    session.commit(callback.intentSender)
                }
                null
            } catch (e: IOException) { // no space, or the session was closed under us
                UpdateFailure.Unknown
            } catch (e: SecurityException) { // the install permission was taken away meanwhile
                UpdateFailure.NeedsInstallPermission
            } catch (e: IllegalStateException) { // too many open sessions, or the session is already sealed
                UpdateFailure.Unknown
            } catch (e: IllegalArgumentException) { // the system refused the session parameters
                UpdateFailure.Unknown
            }
            // A session that failed half-way keeps its copy of the APK until it is abandoned.
            if (failure != null) sessionId?.let(::abandon)
            failure
        }

    override fun abandon(sessionId: Int) {
        try {
            packageInstaller.abandonSession(sessionId)
        } catch (e: SecurityException) {
            // The session is already finished or gone: nothing left to drop.
        }
    }
}
