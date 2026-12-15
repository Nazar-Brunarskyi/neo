package dev.neo.core.update

import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the app module tells the update module about the build it is running. */
data class UpdateConfig(
    /** Address of update.json; empty when updates are not set up. */
    val feedUrl: String,
    val versionCode: Int,
    val versionName: String
)

sealed interface UpdateState {
    data object Idle : UpdateState

    data object Checking : UpdateState

    data object UpToDate : UpdateState

    data class Available(val update: AvailableUpdate) : UpdateState

    data class Downloading(val update: AvailableUpdate, val percent: Int?) : UpdateState

    /** Handed to the system; waiting for it and for the owner's answer in the Play Protect window. */
    data class Installing(val update: AvailableUpdate) : UpdateState

    data class Failed(val reason: UpdateFailure, val update: AvailableUpdate?) : UpdateState
}

interface UpdateRepository {
    val state: StateFlow<UpdateState>
    val lastCheckedAt: Flow<Instant?>

    /** Looks for a newer release. Returns the state it ended in. */
    suspend fun check(): UpdateState

    /** Downloads and installs the available update. Does nothing when there is none. */
    suspend fun downloadAndInstall()

    /** Returns the version change once after the app was updated. */
    suspend fun consumeVersionChange(): VersionChange?

    /** Whether the owner has allowed NeO to install apps. */
    fun canInstallPackages(): Boolean
}

/** Where the system's answer about an install lands. */
internal interface InstallResultSink {
    /** [failure] is null when the install succeeded. */
    fun onInstallResult(sessionId: Int, failure: UpdateFailure?)
}

@Singleton
internal class DefaultUpdateRepository @Inject constructor(
    private val feed: UpdateFeed,
    private val downloader: ApkDownloader,
    private val installer: SessionInstaller,
    private val settings: UpdateSettings,
    private val tracker: VersionTracker,
    private val clock: Clock,
    private val config: UpdateConfig
) : UpdateRepository,
    InstallResultSink {

    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    override val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    // The app start and the background worker may check at the same moment.
    private val checkMutex = Mutex()

    // The install session handed to the system and not answered yet. Set from the IO thread,
    // read by the result receiver on the main thread.
    @Volatile
    private var pendingSessionId: Int? = null

    override val lastCheckedAt: Flow<Instant?> = settings.lastCheckedAt

    override suspend fun check(): UpdateState = checkMutex.withLock {
        val previous = mutableState.value
        // A background check must not wipe out an install the owner has started.
        if (previous is UpdateState.Downloading || previous is UpdateState.Installing) return previous

        mutableState.value = UpdateState.Checking
        val next = try {
            when (val result = feed.fetch()) {
                is FeedResult.Success -> {
                    settings.setLastCheckedAt(clock.instant())
                    val found = result.manifest.toAvailableUpdate(config.feedUrl, config.versionCode)
                    when {
                        found == null -> UpdateState.UpToDate
                        previous.explainsFailedInstallOf(found) -> previous
                        else -> UpdateState.Available(found)
                    }
                }

                // The update found earlier is still there; a check that could not reach the server
                // must not take the "Update" button away.
                is FeedResult.Failure ->
                    if (previous.knownUpdate() != null) previous else UpdateState.Failed(result.reason, update = null)
            }
        } catch (e: CancellationException) {
            // The screen that asked was closed. Without this the state would say "checking" forever.
            mutableState.compareAndSet(UpdateState.Checking, previous)
            throw e
        }
        mutableState.value = next
        next
    }

    override suspend fun downloadAndInstall() {
        val update = when (val current = mutableState.value) {
            is UpdateState.Available -> current.update

            is UpdateState.Failed -> current.update ?: return

            // The system never answered (for example its confirmation window could not open):
            // drop that attempt and start over.
            is UpdateState.Installing -> {
                pendingSessionId?.let(installer::abandon)
                pendingSessionId = null
                current.update
            }

            else -> return
        }
        if (!installer.canInstall()) {
            mutableState.value = UpdateState.Failed(UpdateFailure.NeedsInstallPermission, update)
            return
        }

        mutableState.value = UpdateState.Downloading(update, percent = null)
        val failure = try {
            val download = downloader.download(update) { percent ->
                mutableState.value = UpdateState.Downloading(update, percent)
            }
            when (download) {
                is DownloadResult.Failure -> download.reason

                // "Installing" is set before the system is asked, so a quick answer is never overwritten.
                is DownloadResult.Success -> installer.commit(download.file) { sessionId ->
                    pendingSessionId = sessionId
                    mutableState.value = UpdateState.Installing(update)
                }
            }
        } catch (e: CancellationException) {
            // The owner left the screen mid-download; let them start again instead of a stuck progress bar.
            // An install already handed to the system goes on and keeps its own state.
            if (mutableState.value is UpdateState.Downloading) mutableState.value = UpdateState.Available(update)
            throw e
        }
        if (failure != null) {
            pendingSessionId = null
            mutableState.value = UpdateState.Failed(failure, update)
        }
    }

    override fun onInstallResult(sessionId: Int, failure: UpdateFailure?) {
        val current = mutableState.value
        val pending = pendingSessionId
        val update = when {
            pending == sessionId -> (current as? UpdateState.Installing)?.update

            // A new process: the install was started by one that is gone, so there is nothing to retry.
            pending == null && current !is UpdateState.Downloading && current !is UpdateState.Installing -> null

            // An answer about an earlier attempt must not touch the current one.
            else -> return
        }
        pendingSessionId = null
        mutableState.value = if (failure == null) UpdateState.UpToDate else UpdateState.Failed(failure, update)
    }

    /** The update this state still lets the owner install. */
    private fun UpdateState.knownUpdate(): AvailableUpdate? = when (this) {
        is UpdateState.Available -> update
        is UpdateState.Failed -> update
        else -> null
    }

    /**
     * True when this state tells the owner why installing [found] did not work. The check made when
     * the app is opened again must not replace that explanation with a plain "update available".
     * A missing permission is different: it may have been granted since, so the update is offered anew.
     */
    private fun UpdateState.explainsFailedInstallOf(found: AvailableUpdate): Boolean = this is UpdateState.Failed &&
        update?.versionCode == found.versionCode &&
        reason != UpdateFailure.NeedsInstallPermission

    override suspend fun consumeVersionChange(): VersionChange? = tracker.consumeVersionChange()

    override fun canInstallPackages(): Boolean = installer.canInstall()
}
