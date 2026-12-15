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
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateFeedTest {

    private val sha = "b".repeat(64)
    private val validBody = """{"versionCode":7,"versionName":"0.3.0","apk":"neo.apk","sha256":"$sha","notes":"n"}"""

    private var requests = 0

    private fun feed(
        url: String = "https://h.example/update.json",
        handler: MockRequestHandleScope.() -> HttpResponseData
    ): UpdateFeed {
        val engine = MockEngine {
            requests++
            handler()
        }
        return UpdateFeed(neoHttpClient(engine, NeoJson), NeoJson, url)
    }

    private fun MockRequestHandleScope.json(body: String, contentType: String = "application/json") =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, contentType))

    @Test
    fun `a valid manifest is returned`() = runTest {
        val result = feed { json(validBody) }.fetch()

        assertEquals(
            FeedResult.Success(UpdateManifest(7, "0.3.0", "neo.apk", sha, "n")),
            result
        )
    }

    @Test
    fun `a manifest served as a plain download is still read`() = runTest {
        // GitHub serves release assets as application/octet-stream.
        val result = feed { json(validBody, contentType = "application/octet-stream") }.fetch()

        assertEquals(FeedResult.Success(UpdateManifest(7, "0.3.0", "neo.apk", sha, "n")), result)
    }

    @Test
    fun `an empty feed address means updates are not set up, and no request is made`() = runTest {
        val result = feed(url = "") { json(validBody) }.fetch()

        assertEquals(FeedResult.Failure(UpdateFailure.NotConfigured), result)
        assertEquals(0, requests)
    }

    @Test
    fun `no connection is a network failure`() = runTest {
        val result = feed { throw IOException("no route") }.fetch()

        assertEquals(FeedResult.Failure(UpdateFailure.Network), result)
    }

    @Test
    fun `a server error is a network failure`() = runTest {
        val result = feed { respond("down", HttpStatusCode.InternalServerError) }.fetch()

        assertEquals(FeedResult.Failure(UpdateFailure.Network), result)
    }

    @Test
    fun `a missing manifest is a bad manifest`() = runTest {
        val result = feed { respond("nope", HttpStatusCode.NotFound) }.fetch()

        assertEquals(FeedResult.Failure(UpdateFailure.BadManifest), result)
    }

    @Test
    fun `a web page instead of json is a bad manifest`() = runTest {
        // What a Wi-Fi login page looks like to the app.
        val result = feed { json("<html><body>Sign in</body></html>", contentType = "text/html") }.fetch()

        assertEquals(FeedResult.Failure(UpdateFailure.BadManifest), result)
    }

    @Test
    fun `a manifest without a checksum is a bad manifest`() = runTest {
        val result = feed { json("""{"versionCode":7,"versionName":"0.3.0","apk":"neo.apk"}""") }.fetch()

        assertEquals(FeedResult.Failure(UpdateFailure.BadManifest), result)
    }

    @Test
    fun `a checksum that is not sha-256 is a bad manifest`() = runTest {
        val body = """{"versionCode":7,"versionName":"0.3.0","apk":"neo.apk","sha256":"abc"}"""

        val result = feed { json(body) }.fetch()

        assertEquals(FeedResult.Failure(UpdateFailure.BadManifest), result)
    }

    @Test
    fun `an apk address that cannot be opened is a bad manifest`() = runTest {
        listOf("neo 0.3.0.apk", "ftp://h.example/neo.apk", "file:///sdcard/neo.apk").forEach { apk ->
            val body = """{"versionCode":7,"versionName":"0.3.0","apk":"$apk","sha256":"$sha"}"""

            val result = feed { json(body) }.fetch()

            assertEquals(apk, FeedResult.Failure(UpdateFailure.BadManifest), result)
        }
    }
}
