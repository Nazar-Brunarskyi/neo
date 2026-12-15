package dev.neo.core.update

import java.net.URI
import java.net.URISyntaxException
import kotlinx.serialization.Serializable

/** The `update.json` file published next to every release. */
@Serializable
data class UpdateManifest(
    val versionCode: Int,
    val versionName: String,
    /** Address of the APK, absolute or relative to the manifest's own address. */
    val apk: String,
    val sha256: String,
    val notes: String = ""
)

/** A release newer than the installed one, ready to download. */
data class AvailableUpdate(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val notes: String
)

/** Why a check or an install did not finish. The screen turns each into a sentence for the owner. */
enum class UpdateFailure {
    /** The build has no feed address: updates are not set up yet. */
    NotConfigured,
    Network,
    BadManifest,
    ChecksumMismatch,

    /** The Play Protect window was left unanswered until the system gave up (about 30 seconds). */
    PlayProtectTimeout,
    NeedsInstallPermission,
    Rejected,
    Unknown
}

/** Returns the update this manifest describes, or null when the installed version is the same or newer. */
fun UpdateManifest.toAvailableUpdate(feedUrl: String, installedVersionCode: Int): AvailableUpdate? {
    if (versionCode <= installedVersionCode) return null
    return AvailableUpdate(
        versionCode = versionCode,
        versionName = versionName,
        apkUrl = resolveApkUrl(feedUrl, apk) ?: return null,
        sha256 = sha256.lowercase(),
        notes = notes
    )
}

/**
 * The web address the APK is downloaded from, or null when the manifest's value cannot be used.
 * A manifest is written by hand or by a script, so a stray space must not crash the app on every open.
 */
internal fun resolveApkUrl(feedUrl: String, apk: String): String? {
    val resolved = try {
        URI(feedUrl).resolve(apk)
    } catch (e: URISyntaxException) {
        return null
    } catch (e: IllegalArgumentException) {
        return null
    }
    val isWebAddress = (resolved.scheme == "https" || resolved.scheme == "http") && !resolved.host.isNullOrBlank()
    return if (isWebAddress) resolved.toString() else null
}
