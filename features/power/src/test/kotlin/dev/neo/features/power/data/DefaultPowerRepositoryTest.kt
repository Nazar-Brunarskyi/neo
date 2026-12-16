package dev.neo.features.power.data

import dev.neo.core.data.NeoJson
import dev.neo.core.data.neoHttpClient
import dev.neo.features.power.fixtureJson
import dev.neo.features.power.fixtureRawHtml
import dev.neo.features.power.kyiv
import dev.neo.features.power.model.Outage
import dev.neo.features.power.model.PowerData
import dev.neo.features.power.model.TodayOutcome
import dev.neo.features.power.model.outagesOn
import dev.neo.features.power.outage
import dev.neo.features.power.publication
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal class DefaultPowerRepositoryTest {
    private val store = InMemoryPowerStore(PowerData(group = "3.1"))
    private val requests = mutableListOf<HttpRequestData>()
    private val notPublished = fixtureJson("tomorrow-item-256-empty.json")
    private val dec16 = LocalDate.of(2026, 12, 16)

    private fun MockRequestHandleScope.json(body: String) =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun body(rawHtml: String) = buildJsonObject { put("rawHtml", rawHtml) }.toString()

    private fun repository(
        now: String,
        tomorrow: MockRequestHandleScope.() -> HttpResponseData = { json(notPublished) },
        today: MockRequestHandleScope.() -> HttpResponseData
    ): DefaultPowerRepository {
        val engine = MockEngine { request ->
            requests += request
            if (request.url.toString() == PowerApi.TODAY_URL) today() else tomorrow()
        }
        // The clock's own zone is UTC on purpose: dates must come from Europe/Kyiv, not from the clock.
        return DefaultPowerRepository(PowerApi(neoHttpClient(engine, NeoJson), NeoJson), store, Clock.fixed(kyiv(now), ZoneOffset.UTC))
    }

    private suspend fun stored() = store.data.first()

    private suspend fun refresh(now: String, fixture: String) = repository(now) { json(fixtureJson(fixture)) }.refresh()

    @Test
    fun `nothing is requested until a group is chosen`() = runTest {
        store.update { PowerData() }
        assertEquals(RefreshResult.Skipped, refresh("2026-12-16T12:17", "today-item-238.json"))
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `both addresses are asked for JSON and nothing about the owner is sent`() = runTest {
        refresh("2026-12-16T12:17", "today-item-238.json")
        assertEquals(listOf(PowerApi.TODAY_URL, PowerApi.TOMORROW_URL), requests.map { it.url.toString() })
        // The exact URLs above already prove there are no parameters. Content negotiation may add its own Accept value.
        assertTrue(requests.all { r -> r.headers.getAll(HttpHeaders.Accept).orEmpty().any { "application/json" in it } })
    }

    @Test
    fun `a publication for today is saved and the check counts`() = runTest {
        assertEquals(RefreshResult.Updated, refresh("2026-12-16T12:17", "today-item-238.json"))
        assertEquals(setOf(dec16), stored().publications.keys)
        assertEquals(12, stored().publications.getValue(dec16).groups.size) // every group, so a group change needs no network
        assertEquals(kyiv("2026-12-16T12:17"), stored().lastCheckedAt)
        assertEquals(TodayOutcome.Published, stored().lastOutcome)
    }

    @Test
    fun `a publication belongs to its own date, whichever address it came from`() = runTest {
        val result = repository("2026-12-15T21:40", tomorrow = { json(fixtureJson("today-item-238.json")) }) { json(notPublished) }.refresh()
        assertEquals(RefreshResult.Updated, result) // "today" is understood and empty, nothing stored for it
        assertEquals(setOf(dec16), stored().publications.keys) // saved as tomorrow's
        assertEquals(TodayOutcome.Empty, stored().lastOutcome)
    }

    @Test
    fun `an older publication does not replace a newer one`() = runTest {
        refresh("2026-12-13T20:35", "archive-1272-after-revert.json") // as of 20:33: the outage of 3.1 is cancelled
        assertEquals(RefreshResult.Updated, refresh("2026-12-13T20:40", "archive-1271-before-revert.json")) // as of 20:23
        assertEquals(emptyList<Outage>(), outagesOn(stored(), LocalDate.of(2026, 12, 13)))
        assertEquals(kyiv("2026-12-13T20:40"), stored().lastCheckedAt) // the answer was still a valid check
    }

    @Test
    fun `a newer publication replaces an older one`() = runTest {
        refresh("2026-12-13T20:25", "archive-1271-before-revert.json")
        refresh("2026-12-13T20:35", "archive-1272-after-revert.json")
        assertEquals(emptyList<Outage>(), outagesOn(stored(), LocalDate.of(2026, 12, 13)))
    }

    @Test
    fun `a failed request erases nothing and may be retried`() = runTest {
        refresh("2026-12-16T12:17", "today-item-238.json")
        for (failure in listOf<MockRequestHandleScope.() -> HttpResponseData>(
            { throw IOException("no route") },
            { respondError(HttpStatusCode.InternalServerError) },
            { respond("<html>Wi-Fi login</html>", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html")) }
        )) {
            assertEquals(RefreshResult.Retryable, repository("2026-12-16T13:00", today = failure).refresh())
            assertEquals(setOf(dec16), stored().publications.keys)
            assertEquals(kyiv("2026-12-16T12:17"), stored().lastCheckedAt)
            assertEquals(TodayOutcome.Failed, stored().lastOutcome)
        }
    }

    @Test
    fun `a refused request is a failure that a retry will not fix`() = runTest {
        assertEquals(RefreshResult.Failed, repository("2026-12-16T12:17") { respondError(HttpStatusCode.NotFound) }.refresh())
        assertEquals(TodayOutcome.Failed, stored().lastOutcome)
        assertNull(stored().lastCheckedAt)
    }

    @Test
    fun `tomorrow is saved even when today fails, and a failed tomorrow changes nothing`() = runTest {
        val result = repository("2025-11-19T21:50", tomorrow = { json(fixtureJson("archive-overnight-day2.json")) }) {
            throw IOException("no route")
        }.refresh()
        assertEquals(RefreshResult.Retryable, result)
        assertEquals(setOf(LocalDate.of(2025, 11, 20)), stored().publications.keys)
        assertNull(stored().lastCheckedAt) // only the "today" request counts

        val again = repository("2025-11-19T21:55", tomorrow = { throw IOException("no route") }) {
            json(fixtureJson("archive-overnight-day1.json"))
        }.refresh()
        assertEquals(RefreshResult.Updated, again)
        assertEquals(setOf(LocalDate.of(2025, 11, 19), LocalDate.of(2025, 11, 20)), stored().publications.keys)
    }

    @Test
    fun `an empty answer with nothing stored is a successful check`() = runTest {
        assertEquals(RefreshResult.Updated, repository("2026-12-16T12:17") { json(notPublished) }.refresh())
        assertEquals(TodayOutcome.Empty, stored().lastOutcome)
        assertEquals(kyiv("2026-12-16T12:17"), stored().lastCheckedAt)
    }

    @Test
    fun `an empty answer while a schedule is stored is a failure, not a cancellation`() = runTest {
        refresh("2026-12-16T12:17", "today-item-238.json")
        assertEquals(RefreshResult.Failed, repository("2026-12-16T13:00") { json(notPublished) }.refresh())
        assertEquals(setOf(dec16), stored().publications.keys)
        assertEquals(kyiv("2026-12-16T12:17"), stored().lastCheckedAt)
    }

    @Test
    fun `an unreadable answer does not count and erases nothing`() = runTest {
        refresh("2026-12-16T12:17", "today-item-238.json")
        assertEquals(RefreshResult.Failed, repository("2026-12-16T13:00") { json(body("<p>Технічні роботи</p>")) }.refresh())
        assertEquals(TodayOutcome.Unreadable, stored().lastOutcome)
        assertEquals(setOf(dec16), stored().publications.keys)
        assertEquals(kyiv("2026-12-16T12:17"), stored().lastCheckedAt)
    }

    @Test
    fun `a broken line of the chosen group makes the publication unreadable and it is not saved`() = runTest {
        val broken = fixtureRawHtml("today-item-238.json")
            .replace("Група 3.1. Електроенергії немає з 06:00 до 09:30", "Група 3.1. Щось нове 06:00")
        assertEquals(RefreshResult.Failed, repository("2026-12-16T12:17") { json(body(broken)) }.refresh())
        assertEquals(TodayOutcome.Unreadable, stored().lastOutcome)
        assertTrue(stored().publications.isEmpty())
    }

    @Test
    fun `yesterday's publication in today's address is an empty answer and is not saved`() = runTest {
        assertEquals(RefreshResult.Updated, refresh("2026-12-17T00:20", "today-item-238.json")) // dated 16.12
        assertTrue(stored().publications.isEmpty())
        assertEquals(TodayOutcome.Empty, stored().lastOutcome)

        store.update { it.copy(publications = mapOf(LocalDate.of(2026, 12, 17) to publication("2026-12-17", "3.1" to emptyList()))) }
        assertEquals(RefreshResult.Failed, refresh("2026-12-17T00:30", "today-item-238.json")) // a schedule is stored: not counted
        assertEquals(kyiv("2026-12-17T00:20"), stored().lastCheckedAt)
    }

    @Test
    fun `the garbage publication from 2024 is ignored`() = runTest {
        assertEquals(RefreshResult.Updated, refresh("2026-12-16T12:17", "archive-540-garbage-old-markup.json"))
        assertTrue(stored().publications.isEmpty())
        assertEquals(TodayOutcome.Empty, stored().lastOutcome)
    }

    @Test
    fun `publications older than yesterday are removed`() = runTest {
        store.update {
            it.copy(
                publications = listOf("2026-12-14", "2026-12-15").associate { d ->
                    LocalDate.parse(d) to publication(d, "3.1" to emptyList())
                }
            )
        }
        refresh("2026-12-16T12:17", "today-item-238.json")
        assertEquals(setOf(LocalDate.of(2026, 12, 15), dec16), stored().publications.keys)
    }

    @Test
    fun `choosing a group keeps the stored publications`() = runTest {
        refresh("2026-12-16T12:17", "today-item-238.json")
        val repository = repository("2026-12-16T12:20") { json(notPublished) }
        repository.selectGroup("4.2")
        assertEquals("4.2", repository.observePower().first().group)
        assertEquals(listOf(outage("10:00", "12:30"), outage("21:30", "24:00")), outagesOn(stored(), dec16))
    }

    @Test
    fun `the lock screen switch is saved and leaves the group alone`() = runTest {
        store.update { it.copy(group = "1.2") }
        repository("2026-12-16T12:20") { json(notPublished) }.setLockScreenStatus(true)
        assertEquals(true, stored().lockScreenStatus)
        assertEquals("1.2", stored().group)
    }
}
