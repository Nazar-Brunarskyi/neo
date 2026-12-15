package dev.neo.core.update

import javax.inject.Inject

/** Tells the owner that a newer version exists. */
internal interface UpdateAnnouncer {
    /** Returns false when the notification could not be shown, for example because notifications are off. */
    fun announce(update: AvailableUpdate): Boolean

    fun withdraw()
}

/** What the periodic worker does: check, and announce each new version only once. */
internal class BackgroundUpdateCheck @Inject constructor(
    private val repository: UpdateRepository,
    private val settings: UpdateSettings,
    private val announcer: UpdateAnnouncer,
    private val config: UpdateConfig
) {
    /** Returns true when the check failed for a reason that may pass soon, so it is worth retrying. */
    suspend fun run(): Boolean = when (val state = repository.check()) {
        is UpdateState.Available -> {
            val announced = settings.lastAnnouncedVersionCode()
            // Every 6 hours the same version is found again; one notification per version is enough.
            if (announced == null || state.update.versionCode > announced) {
                if (announcer.announce(state.update)) {
                    settings.setLastAnnouncedVersionCode(state.update.versionCode)
                }
            }
            false
        }

        is UpdateState.Failed -> state.reason == UpdateFailure.Network

        else -> false
    }

    /** Removes "a new version is ready" once that version is the one running. */
    suspend fun withdrawStaleAnnouncement() {
        val announced = settings.lastAnnouncedVersionCode() ?: return
        if (announced <= config.versionCode) announcer.withdraw()
    }
}
