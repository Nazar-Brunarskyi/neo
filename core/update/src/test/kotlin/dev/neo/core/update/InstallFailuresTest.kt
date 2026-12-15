package dev.neo.core.update

import android.content.pm.PackageInstaller
import org.junit.Assert.assertEquals
import org.junit.Test

class InstallFailuresTest {

    @Test
    fun `an unanswered Play Protect window is recognised`() {
        // Observed on the owner's phone: status 3 with this text after about 30 seconds without an answer.
        val failure = installFailureFor(
            PackageInstaller.STATUS_FAILURE_ABORTED,
            "INSTALL_FAILED_VERIFICATION_FAILURE: Install not allowed"
        )

        assertEquals(UpdateFailure.PlayProtectTimeout, failure)
    }

    @Test
    fun `an aborted install with another message is a refusal`() {
        assertEquals(
            UpdateFailure.Rejected,
            installFailureFor(PackageInstaller.STATUS_FAILURE_ABORTED, "User rejected")
        )
    }

    @Test
    fun `an aborted install without a message is a refusal`() {
        assertEquals(UpdateFailure.Rejected, installFailureFor(PackageInstaller.STATUS_FAILURE_ABORTED, null))
    }

    @Test
    fun `an invalid package is an unknown failure`() {
        assertEquals(UpdateFailure.Unknown, installFailureFor(PackageInstaller.STATUS_FAILURE_INVALID, null))
    }

    @Test
    fun `a generic failure is an unknown failure`() {
        assertEquals(UpdateFailure.Unknown, installFailureFor(PackageInstaller.STATUS_FAILURE, "something else"))
    }
}
