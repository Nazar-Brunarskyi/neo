package dev.neo.core.update

import dev.neo.core.data.NeoJson
import dev.neo.core.data.neoHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DefaultUpdateRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val now = Instant.parse("2026-12-15T20:00:00Z")
    private val feedUrl = "https://h.example/update.json"
    private val apkBytes = ByteArray(50_000) { (it % 97).toByte() }

    private var manifestVersionCode = 2
    private var manifestSha = sha256Of(apkBytes)
    private var networkDown = false
    private var hangOn: String? = null
    private var apkRequests = 0

    private val settings = FakeUpdateSettings()
    private val installer = FakeSessionInstaller()

    private val expectedUpdate
        get() = AvailableUpdate(2, "0.1.1", "https://h.example/neo.apk", manifestSha, "")

    private fun repository(): DefaultUpdateRepository {
        val engine = MockEngine { request ->
            if (networkDown) throw IOException("offline")
            if (request.url.encodedPath == hangOn) awaitCancellation()
            when (request.url.encodedPath) {
                "/update.json" -> respond(
                    """{"versionCode":$manifestVersionCode,"versionName":"0.1.1","apk":"neo.apk","sha256":"$manifestSha"}""",
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/json")
                )

                else -> {
                    apkRequests++
                    respond(apkBytes, HttpStatusCode.OK)
                }
            }
        }
        val client = neoHttpClient(engine, NeoJson)
        val config = UpdateConfig(feedUrl = feedUrl, versionCode = 1, versionName = "0.1.0")
        return DefaultUpdateRepository(
            feed = UpdateFeed(client, NeoJson, feedUrl),
            downloader = ApkDownloader(client, temp.root.resolve("update"), Dispatchers.IO),
            installer = installer,
            settings = settings,
            tracker = VersionTracker(settings, config.versionName),
            clock = Clock.fixed(now, ZoneOffset.UTC),
            config = config
        )
    }

    @Test
    fun `a newer release becomes available and the check time is remembered`() = runTest {
        val repository = repository()

        repository.check()

        assertEquals(UpdateState.Available(expectedUpdate), repository.state.value)
        assertEquals(now, settings.checked.value)
    }

    @Test
    fun `the installed version is up to date`() = runTest {
        manifestVersionCode = 1
        val repository = repository()

        repository.check()

        assertEquals(UpdateState.UpToDate, repository.state.value)
    }

    @Test
    fun `a failed check is reported and does not count as checked`() = runTest {
        networkDown = true
        val repository = repository()

        repository.check()

        assertEquals(UpdateState.Failed(UpdateFailure.Network, update = null), repository.state.value)
        assertNull(settings.checked.value)
    }

    @Test
    fun `installing hands the downloaded apk to the system`() = runTest {
        val repository = repository()
        repository.check()

        repository.downloadAndInstall()

        assertEquals(UpdateState.Installing(expectedUpdate), repository.state.value)
        assertEquals(1, installer.committed.size)
        assertArrayEquals(apkBytes, installer.committed.single())
    }

    @Test
    fun `without the install permission nothing is downloaded`() = runTest {
        installer.allowed = false
        val repository = repository()
        repository.check()

        repository.downloadAndInstall()

        assertEquals(
            UpdateState.Failed(UpdateFailure.NeedsInstallPermission, expectedUpdate),
            repository.state.value
        )
        assertEquals(0, apkRequests)
    }

    @Test
    fun `a corrupted download never reaches the system installer`() = runTest {
        manifestSha = "0".repeat(64)
        val repository = repository()
        repository.check()

        repository.downloadAndInstall()

        assertEquals(UpdateState.Failed(UpdateFailure.ChecksumMismatch, expectedUpdate), repository.state.value)
        assertEquals(0, installer.committed.size)
    }

    @Test
    fun `an unanswered Play Protect window can be retried`() = runTest {
        val repository = repository()
        repository.check()
        repository.downloadAndInstall()

        repository.onInstallResult(installer.lastSessionId, UpdateFailure.PlayProtectTimeout)

        assertEquals(UpdateState.Failed(UpdateFailure.PlayProtectTimeout, expectedUpdate), repository.state.value)

        repository.downloadAndInstall()

        assertEquals(UpdateState.Installing(expectedUpdate), repository.state.value)
        assertEquals(2, installer.committed.size)
    }

    @Test
    fun `a check does not interrupt an install in progress`() = runTest {
        val repository = repository()
        repository.check()
        repository.downloadAndInstall()

        repository.check()

        assertEquals(UpdateState.Installing(expectedUpdate), repository.state.value)
    }

    @Test
    fun `installing with nothing available does nothing`() = runTest {
        val repository = repository()

        repository.downloadAndInstall()

        assertEquals(UpdateState.Idle, repository.state.value)
        assertEquals(0, apkRequests)
    }

    @Test
    fun `a cancelled check does not stay at checking`() = runTest {
        hangOn = "/update.json"
        val repository = repository()
        val job = launch { repository.check() }
        repository.state.first { it == UpdateState.Checking }

        job.cancelAndJoin()

        assertEquals(UpdateState.Idle, repository.state.value)
    }

    @Test
    fun `a cancelled download can be started again`() = runTest {
        val repository = repository()
        repository.check()
        hangOn = "/neo.apk"
        val job = launch { repository.downloadAndInstall() }
        repository.state.first { it is UpdateState.Downloading }

        job.cancelAndJoin()

        assertEquals(UpdateState.Available(expectedUpdate), repository.state.value)
    }

    @Test
    fun `a check keeps an install failure for the same version`() = runTest {
        val repository = repository()
        repository.check()
        repository.downloadAndInstall()
        repository.onInstallResult(installer.lastSessionId, UpdateFailure.PlayProtectTimeout)

        repository.check()

        assertEquals(UpdateState.Failed(UpdateFailure.PlayProtectTimeout, expectedUpdate), repository.state.value)
    }

    @Test
    fun `a check after a missing install permission offers the update again`() = runTest {
        installer.allowed = false
        val repository = repository()
        repository.check()
        repository.downloadAndInstall()

        repository.check()

        assertEquals(UpdateState.Available(expectedUpdate), repository.state.value)
    }

    @Test
    fun `a failed check does not forget the update already found`() = runTest {
        val repository = repository()
        repository.check()
        networkDown = true

        repository.check()

        assertEquals(UpdateState.Available(expectedUpdate), repository.state.value)
    }

    @Test
    fun `a session that could not be started is reported`() = runTest {
        installer.commitFailure = UpdateFailure.Unknown
        val repository = repository()
        repository.check()

        repository.downloadAndInstall()

        assertEquals(UpdateState.Failed(UpdateFailure.Unknown, expectedUpdate), repository.state.value)
    }

    @Test
    fun `a result that arrives while the system is still committing is not lost`() = runTest {
        val repository = repository()
        repository.check()
        installer.duringCommit = { repository.onInstallResult(it, UpdateFailure.Rejected) }

        repository.downloadAndInstall()

        assertEquals(UpdateState.Failed(UpdateFailure.Rejected, expectedUpdate), repository.state.value)
    }

    @Test
    fun `a result of an earlier attempt does not touch the current one`() = runTest {
        val repository = repository()
        repository.check()
        repository.downloadAndInstall()
        val firstSession = installer.lastSessionId
        repository.onInstallResult(firstSession, UpdateFailure.PlayProtectTimeout)
        repository.downloadAndInstall()

        repository.onInstallResult(firstSession, UpdateFailure.Rejected)

        assertEquals(UpdateState.Installing(expectedUpdate), repository.state.value)
    }

    @Test
    fun `an install that never answers can be started again`() = runTest {
        val repository = repository()
        repository.check()
        repository.downloadAndInstall()
        val stuckSession = installer.lastSessionId

        repository.downloadAndInstall()

        assertEquals(UpdateState.Installing(expectedUpdate), repository.state.value)
        assertEquals(listOf(stuckSession), installer.abandoned)
        assertEquals(2, installer.committed.size)
    }

    @Test
    fun `a successful install result means the app is up to date`() = runTest {
        val repository = repository()
        repository.check()
        repository.downloadAndInstall()

        repository.onInstallResult(installer.lastSessionId, failure = null)

        assertEquals(UpdateState.UpToDate, repository.state.value)
    }

    @Test
    fun `a failure that arrives in a fresh process is shown without an update to retry`() = runTest {
        val repository = repository()

        repository.onInstallResult(7, UpdateFailure.Rejected)

        assertEquals(UpdateState.Failed(UpdateFailure.Rejected, update = null), repository.state.value)
    }
}
