package dev.neo.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateModelsTest {

    private val feedUrl = "https://h.example/x/update.json"
    private val sha = "a".repeat(64)

    private fun manifest(versionCode: Int, apk: String = "neo.apk") =
        UpdateManifest(versionCode = versionCode, versionName = "0.2.0", apk = apk, sha256 = sha, notes = "notes")

    @Test
    fun `a higher version code is an available update`() {
        val update = manifest(versionCode = 5).toAvailableUpdate(feedUrl, installedVersionCode = 4)

        assertEquals(
            AvailableUpdate(
                versionCode = 5,
                versionName = "0.2.0",
                apkUrl = "https://h.example/x/neo.apk",
                sha256 = sha,
                notes = "notes"
            ),
            update
        )
    }

    @Test
    fun `the installed version is not an update`() {
        assertNull(manifest(versionCode = 4).toAvailableUpdate(feedUrl, installedVersionCode = 4))
    }

    @Test
    fun `an older version is not an update`() {
        assertNull(manifest(versionCode = 3).toAvailableUpdate(feedUrl, installedVersionCode = 4))
    }

    @Test
    fun `an absolute apk address is used as written`() {
        val update = manifest(versionCode = 5, apk = "https://cdn.example/v5/neo.apk")
            .toAvailableUpdate(feedUrl, installedVersionCode = 4)

        assertEquals("https://cdn.example/v5/neo.apk", update?.apkUrl)
    }

    @Test
    fun `an apk address that cannot be resolved gives no update instead of throwing`() {
        val manifest = UpdateManifest(2, "0.1.1", "neo 0.1.1.apk", "a".repeat(64))

        assertNull(manifest.toAvailableUpdate("https://h.example/x/update.json", installedVersionCode = 1))
    }
}
