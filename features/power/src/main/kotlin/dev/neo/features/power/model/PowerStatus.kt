package dev.neo.features.power.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal enum class PowerKind {
    // grey
    NoGroup,
    NotLoaded,
    LoadFailed,
    Unreadable,
    NoSchedule,

    // yellow
    OnUntil,
    OnNoOutagesToday,
    OnNothingPlanned,

    // dark
    OffUntil,
    OffAtLeastUntil
}

/** "09:15"; date "15.12" only when not today; both null: never checked. */
internal data class Stale(val time: String?, val date: String?)

internal data class PowerStatus(
    val kind: PowerKind,
    /** Countdown target: OnUntil, OffUntil, OffAtLeastUntil. */
    val until: Instant? = null,
    /** "16:00", Europe/Kyiv. */
    val untilTime: String? = null,
    val untilTomorrow: Boolean = false,
    /** Only for yellow and dark kinds. */
    val stale: Stale? = null
)

internal val STALE_AFTER: Duration = Duration.ofHours(2)

private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
private val DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM")

// Local-time arithmetic, not Instant arithmetic, so the minute always means Kyiv wall time.
private fun instantAt(date: LocalDate, minute: Int): Instant =
    date.atStartOfDay().plusMinutes(minute.toLong()).atZone(KYIV).toInstant()

private fun greyStatus(data: PowerData, today: LocalDate): PowerStatus {
    // A stored publication for today that lacks the group's line cannot be read for this group.
    if (data.publications.containsKey(today)) return PowerStatus(PowerKind.Unreadable)
    val kind = when (data.lastOutcome) {
        null -> PowerKind.NotLoaded
        TodayOutcome.Failed -> PowerKind.LoadFailed
        TodayOutcome.Unreadable -> PowerKind.Unreadable
        // Published: a new day began and nothing for it has arrived yet.
        TodayOutcome.Empty, TodayOutcome.Published -> PowerKind.NoSchedule
    }
    return PowerStatus(kind)
}

private fun staleOf(data: PowerData, now: Instant, today: LocalDate): Stale? {
    val checked = data.lastCheckedAt ?: return Stale(null, null)
    if (Duration.between(checked, now) <= STALE_AFTER) return null
    val local = checked.atZone(KYIV)
    val date = if (local.toLocalDate() == today) null else local.format(DATE_FORMAT)
    return Stale(local.format(TIME_FORMAT), date)
}

internal fun powerStatus(data: PowerData, now: Instant): PowerStatus {
    if (data.group == null) return PowerStatus(PowerKind.NoGroup)
    val today = now.atZone(KYIV).toLocalDate()
    val tomorrow = today.plusDays(1)
    val todayOutages = outagesOn(data, today) ?: return greyStatus(data, today)
    val tomorrowOutages = outagesOn(data, tomorrow)

    // One timeline over today and tomorrow, so an outage split at midnight is a single outage.
    val timeline = mutableListOf<Pair<Instant, Instant>>()
    for ((date, outages) in listOf(today to todayOutages, tomorrow to (tomorrowOutages ?: emptyList()))) {
        for (outage in outages) {
            val start = instantAt(date, outage.startMinute)
            val end = instantAt(date, outage.endMinute)
            val last = timeline.lastOrNull()
            if (last != null && start <= last.second) {
                timeline[timeline.lastIndex] = last.first to maxOf(last.second, end)
            } else {
                timeline += start to end
            }
        }
    }

    // The start of an outage already belongs to it; its end already does not.
    val current = timeline.firstOrNull { now >= it.first && now < it.second }
    val stale = staleOf(data, now, today)
    if (current != null) {
        val end = current.second
        val atMidnight = end == instantAt(tomorrow, 0)
        val kind = if (atMidnight && tomorrowOutages == null) PowerKind.OffAtLeastUntil else PowerKind.OffUntil
        return boundary(kind, end, today, stale)
    }
    val next = timeline.firstOrNull { it.first > now }
    if (next != null) return boundary(PowerKind.OnUntil, next.first, today, stale)
    val kind = if (tomorrowOutages == null) PowerKind.OnNoOutagesToday else PowerKind.OnNothingPlanned
    return PowerStatus(kind, stale = stale)
}

private fun boundary(kind: PowerKind, at: Instant, today: LocalDate, stale: Stale?): PowerStatus {
    val local = at.atZone(KYIV)
    val time = local.format(TIME_FORMAT)
    return PowerStatus(
        kind = kind,
        until = at,
        untilTime = time,
        untilTomorrow = local.toLocalDate().isAfter(today) && time != "00:00",
        stale = stale
    )
}

/** When the widget must be redrawn next without new data; null when no group is chosen. */
internal fun nextRedrawAfter(data: PowerData, now: Instant): Instant? {
    if (data.group == null) return null
    val midnight = instantAt(now.atZone(KYIV).toLocalDate().plusDays(1), 0)
    val candidates = listOfNotNull(
        powerStatus(data, now).until,
        midnight,
        data.lastCheckedAt?.plus(STALE_AFTER)?.plusSeconds(1)
    )
    return candidates.filter { it > now }.minOrNull()
}
