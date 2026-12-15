package dev.neo.core.update

import java.io.File
import java.security.MessageDigest
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class FakeUpdateSettings(var seen: String? = null, var announced: Int? = null) : UpdateSettings {
    val checked = MutableStateFlow<Instant?>(null)
    override val lastCheckedAt: Flow<Instant?> = checked

    override suspend fun setLastCheckedAt(instant: Instant) {
        checked.value = instant
    }

    override suspend fun lastSeenVersion(): String? = seen

    override suspend fun setLastSeenVersion(version: String) {
        seen = version
    }

    override suspend fun lastAnnouncedVersionCode(): Int? = announced

    override suspend fun setLastAnnouncedVersionCode(versionCode: Int) {
        announced = versionCode
    }
}

internal class FakeSessionInstaller(var allowed: Boolean = true, var commitFailure: UpdateFailure? = null) :
    SessionInstaller {
    val committed = mutableListOf<ByteArray>()
    val abandoned = mutableListOf<Int>()
    var lastSessionId = 0

    /** Runs while the system is "committing", after the session id is known. */
    var duringCommit: (sessionId: Int) -> Unit = {}

    override fun canInstall(): Boolean = allowed

    override suspend fun commit(apk: File, onSessionCreated: (sessionId: Int) -> Unit): UpdateFailure? {
        committed += apk.readBytes()
        commitFailure?.let { return it }
        lastSessionId++
        onSessionCreated(lastSessionId)
        duringCommit(lastSessionId)
        return null
    }

    override fun abandon(sessionId: Int) {
        abandoned += sessionId
    }
}

internal fun sha256Of(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

/** A repository whose next check ends in [next]. */
internal class FakeUpdateRepository(var next: UpdateState = UpdateState.UpToDate) : UpdateRepository {
    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    override val state: StateFlow<UpdateState> = mutableState
    override val lastCheckedAt: Flow<Instant?> = MutableStateFlow(null)

    override suspend fun check(): UpdateState {
        mutableState.value = next
        return next
    }

    override suspend fun downloadAndInstall() = Unit

    override suspend fun consumeVersionChange(): VersionChange? = null

    override fun canInstallPackages(): Boolean = true
}
