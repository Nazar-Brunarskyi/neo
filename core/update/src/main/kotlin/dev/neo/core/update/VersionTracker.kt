package dev.neo.core.update

data class VersionChange(val from: String, val to: String)

/**
 * Notices that the app was updated by comparing the version it remembers with the version running now.
 * The system's MY_PACKAGE_REPLACED broadcast was skipped on the owner's phone, so it is not used.
 */
class VersionTracker(private val settings: UpdateSettings, private val currentVersionName: String) {
    /** Returns the change once after an update; null on a first start and on every later call. */
    suspend fun consumeVersionChange(): VersionChange? {
        val seen = settings.lastSeenVersion()
        if (seen == currentVersionName) return null
        settings.setLastSeenVersion(currentVersionName)
        return seen?.let { VersionChange(from = it, to = currentVersionName) }
    }
}
