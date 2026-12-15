package dev.neo.core.data

import io.ktor.client.call.body
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NeoHttpClientTest {

    @Serializable
    private data class Sample(val a: Int)

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    @Test
    fun `a 404 response is an error, not a success`() = runTest {
        val client = neoHttpClient(MockEngine { respond("missing", HttpStatusCode.NotFound) }, NeoJson)

        val failure = runCatching { client.get("https://example.invalid/x") }.exceptionOrNull()

        assertTrue("expected ClientRequestException, got $failure", failure is ClientRequestException)
    }

    @Test
    fun `a field the app does not know is ignored`() = runTest {
        val engine = MockEngine { respond("""{"a":1,"extra":true}""", HttpStatusCode.OK, jsonHeaders) }
        val client = neoHttpClient(engine, NeoJson)

        val sample: Sample = client.get("https://example.invalid/x").body()

        assertEquals(Sample(a = 1), sample)
    }
}
