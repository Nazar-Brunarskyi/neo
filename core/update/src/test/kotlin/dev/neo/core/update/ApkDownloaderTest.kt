package dev.neo.core.update

import dev.neo.core.data.NeoJson
import dev.neo.core.data.neoHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ApkDownloaderTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val apkBytes = ByteArray(200_000) { (it % 251).toByte() }

    private fun update(sha256: String) = AvailableUpdate(
        versionCode = 2,
        versionName = "0.1.1",
        apkUrl = "https://h.example/neo.apk",
        sha256 = sha256,
        notes = ""
    )

    private fun downloader(handler: MockRequestHandleScope.() -> HttpResponseData) = ApkDownloader(
        client = neoHttpClient(MockEngine { handler() }, NeoJson),
        directory = temp.root.resolve("update"),
        ioDispatcher = Dispatchers.IO
    )

    private fun MockRequestHandleScope.apk() = respond(
        apkBytes,
        HttpStatusCode.OK,
        headersOf(HttpHeaders.ContentLength, apkBytes.size.toString())
    )

    private fun filesLeft(): List<String> = temp.root.resolve("update").list()?.toList().orEmpty()

    @Test
    fun `a download with the right checksum is kept`() = runTest {
        val result = downloader { apk() }.download(update(sha256Of(apkBytes))) {}

        assertTrue("expected Success, got $result", result is DownloadResult.Success)
        assertArrayEquals(apkBytes, (result as DownloadResult.Success).file.readBytes())
    }

    @Test
    fun `a download with the wrong checksum is deleted`() = runTest {
        val result = downloader { apk() }.download(update("0".repeat(64))) {}

        assertEquals(DownloadResult.Failure(UpdateFailure.ChecksumMismatch), result)
        assertEquals(emptyList<String>(), filesLeft())
    }

    @Test
    fun `a broken connection is a network failure and leaves no file`() = runTest {
        val result = downloader { throw IOException("reset") }.download(update(sha256Of(apkBytes))) {}

        assertEquals(DownloadResult.Failure(UpdateFailure.Network), result)
        assertEquals(emptyList<String>(), filesLeft())
    }

    @Test
    fun `a missing apk is a bad manifest`() = runTest {
        val result = downloader { respond("nope", HttpStatusCode.NotFound) }.download(update(sha256Of(apkBytes))) {}

        assertEquals(DownloadResult.Failure(UpdateFailure.BadManifest), result)
        assertEquals(emptyList<String>(), filesLeft())
    }

    @Test
    fun `progress ends at one hundred percent`() = runTest {
        val seen = mutableListOf<Int?>()

        downloader { apk() }.download(update(sha256Of(apkBytes))) { seen += it }

        assertEquals(100, seen.last())
    }
}
