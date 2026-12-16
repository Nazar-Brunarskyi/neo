package dev.neo.features.power.data

import dev.neo.features.power.model.KYIV
import dev.neo.features.power.model.PowerData
import dev.neo.features.power.model.Publication
import dev.neo.features.power.model.TodayOutcome
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.ServerResponseException
import java.io.IOException
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException

internal interface PowerRepository {
    fun observePower(): Flow<PowerData>

    suspend fun selectGroup(group: String)

    suspend fun setLockScreenStatus(enabled: Boolean)

    /** Never throws, except on cancellation. */
    suspend fun refresh(): RefreshResult
}

/** What one request gave back. */
private sealed interface Answer {
    data class Read(val parsed: ParsedSchedule) : Answer

    data object Retryable : Answer

    data object Failed : Answer
}

@Singleton
internal class DefaultPowerRepository @Inject constructor(
    private val api: PowerApi,
    private val store: PowerStore,
    private val clock: Clock
) : PowerRepository {

    // The worker and the screen may refresh at the same moment.
    private val refreshLock = Mutex()

    override fun observePower(): Flow<PowerData> = store.data

    override suspend fun selectGroup(group: String) {
        store.update { it.copy(group = group) }
    }

    override suspend fun setLockScreenStatus(enabled: Boolean) {
        store.update { it.copy(lockScreenStatus = enabled) }
    }

    override suspend fun refresh(): RefreshResult = refreshLock.withLock {
        if (store.data.first().group == null) return RefreshResult.Skipped
        val today = answer { api.fetchToday() }
        val tomorrow = answer { api.fetchTomorrow() }
        val now = clock.instant()
        var result: RefreshResult = RefreshResult.Skipped
        // One write for both answers, so a reader never sees one of them applied without the other.
        store.update { current ->
            val outcome = apply(current, today, tomorrow, now)
            result = outcome.second
            outcome.first
        }
        result
    }

    private suspend fun answer(request: suspend () -> String): Answer = try {
        Answer.Read(parseSchedule(request()))
    } catch (e: IOException) { // no network, includes Ktor timeouts
        Answer.Retryable
    } catch (e: ServerResponseException) { // 5xx
        Answer.Retryable
    } catch (e: ResponseException) { // 3xx, 4xx
        Answer.Failed
    } catch (e: SerializationException) { // 200 but not JSON, e.g. a Wi-Fi login page
        Answer.Retryable
    }

    private fun apply(
        current: PowerData,
        todayAnswer: Answer,
        tomorrowAnswer: Answer,
        now: Instant
    ): Pair<PowerData, RefreshResult> {
        val group = current.group ?: return current to RefreshResult.Skipped
        val today = now.atZone(KYIV).toLocalDate()
        val tomorrow = today.plusDays(1)

        // The date inside the publication decides where it is kept, not the address it came from.
        val publications = current.publications.toMutableMap()
        for (answer in listOf(todayAnswer, tomorrowAnswer)) {
            val parsed = (answer as? Answer.Read)?.parsed as? ParsedSchedule.Published ?: continue
            val publication = parsed.publication
            if (publication.date != today && publication.date != tomorrow) continue
            if (group !in publication.groups) continue
            if (isNewer(publication, publications[publication.date])) publications[publication.date] = publication
        }
        // Yesterday stays: the midnight boundary of a night outage still needs it.
        publications.keys.removeAll { it < today.minusDays(1) }

        val hasToday = publications[today]?.groups?.containsKey(group) == true
        val withoutCheck = current.copy(publications = publications)
        fun failed(outcome: TodayOutcome, result: RefreshResult) =
            withoutCheck.copy(lastOutcome = outcome) to result
        fun checked(outcome: TodayOutcome) =
            withoutCheck.copy(lastOutcome = outcome, lastCheckedAt = now) to RefreshResult.Updated
        // An empty answer is a valid check only while there is no schedule to contradict it.
        fun empty() = if (hasToday) failed(TodayOutcome.Empty, RefreshResult.Failed) else checked(TodayOutcome.Empty)

        return when (todayAnswer) {
            Answer.Retryable -> failed(TodayOutcome.Failed, RefreshResult.Retryable)
            Answer.Failed -> failed(TodayOutcome.Failed, RefreshResult.Failed)
            is Answer.Read -> when (val parsed = todayAnswer.parsed) {
                ParsedSchedule.Empty -> empty()
                ParsedSchedule.Unreadable -> failed(TodayOutcome.Unreadable, RefreshResult.Failed)
                is ParsedSchedule.Published -> when {
                    parsed.publication.date != today -> empty()
                    group in parsed.publication.groups -> checked(TodayOutcome.Published)
                    else -> failed(TodayOutcome.Unreadable, RefreshResult.Failed)
                }
            }
        }
    }

    /** A publication without "as of" cannot be ordered, so it wins. */
    private fun isNewer(candidate: Publication, stored: Publication?): Boolean {
        val storedAsOf = stored?.asOf ?: return true
        val candidateAsOf = candidate.asOf ?: return true
        return !candidateAsOf.isBefore(storedAsOf)
    }
}
