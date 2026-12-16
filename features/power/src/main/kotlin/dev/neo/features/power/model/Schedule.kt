package dev.neo.features.power.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

// The schedule is published in Kyiv time, whatever zone the phone's clock is in.
internal val KYIV: ZoneId = ZoneId.of("Europe/Kyiv")

internal val POWER_GROUPS: List<String> =
    listOf("1.1", "1.2", "2.1", "2.2", "3.1", "3.2", "4.1", "4.2", "5.1", "5.2", "6.1", "6.2")

/** Minutes from the start of the schedule's day; 0 <= startMinute < endMinute <= 1440. */
internal data class Outage(val startMinute: Int, val endMinute: Int)

internal data class Publication(
    /** From the line "Графік ... на 16.12.2026". */
    val date: LocalDate,
    /** From "Інформація станом на 21:32 15.12.2026"; null when that line is missing. */
    val asOf: LocalDateTime?,
    /** Only groups whose line was read; an empty list means "Електроенергія є". */
    val groups: Map<String, List<Outage>>
)

/** What the latest answer of the "today" address was. Decides the grey state when today's schedule is missing. */
internal enum class TodayOutcome { Published, Empty, Unreadable, Failed }

/** Everything the feature keeps on the phone. */
internal data class PowerData(
    /** null: not chosen yet. */
    val group: String? = null,
    /** By the publication's own date. */
    val publications: Map<LocalDate, Publication> = emptyMap(),
    /** Last successful check. */
    val lastCheckedAt: Instant? = null,
    /** null: no answer yet. */
    val lastOutcome: TodayOutcome? = null,
    /** Whether the ongoing status notification (the lock screen's Now bar) is on. */
    val lockScreenStatus: Boolean = false
)

/** Outages of the chosen group on [date], sorted, touching ones merged; null when there is no schedule for it. */
internal fun outagesOn(data: PowerData, date: LocalDate): List<Outage>? {
    val group = data.group ?: return null
    val outages = data.publications[date]?.groups?.get(group) ?: return null
    // The parser does not promise order or non-overlap, so normalise here once for every reader.
    val merged = mutableListOf<Outage>()
    for (outage in outages.sortedBy { it.startMinute }) {
        val last = merged.lastOrNull()
        if (last != null && outage.startMinute <= last.endMinute) {
            merged[merged.lastIndex] = Outage(last.startMinute, maxOf(last.endMinute, outage.endMinute))
        } else {
            merged += outage
        }
    }
    return merged
}
