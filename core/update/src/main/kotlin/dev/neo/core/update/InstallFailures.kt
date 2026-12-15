package dev.neo.core.update

import android.content.pm.PackageInstaller

/**
 * Turns what the system installer reported into a reason the owner can act on.
 *
 * On the owner's phone an unanswered Play Protect window ends, after about 30 seconds, as
 * STATUS_FAILURE_ABORTED with "INSTALL_FAILED_VERIFICATION_FAILURE" in the message.
 */
fun installFailureFor(status: Int, message: String?): UpdateFailure = when {
    status == PackageInstaller.STATUS_FAILURE_ABORTED &&
        message?.contains("INSTALL_FAILED_VERIFICATION_FAILURE") == true -> UpdateFailure.PlayProtectTimeout

    status == PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateFailure.Rejected

    else -> UpdateFailure.Unknown
}
