package dev.neo.features.power

import dev.neo.features.power.model.KYIV
import dev.neo.features.power.model.Outage
import dev.neo.features.power.model.PowerData
import dev.neo.features.power.model.Publication
import dev.neo.features.power.model.TodayOutcome
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/** "2026-12-16T12:17" read as Kyiv wall time. */
internal fun kyiv(text: String): Instant = LocalDateTime.parse(text).atZone(KYIV).toInstant()

/** outage("21:30", "24:00") == Outage(1290, 1440). */
internal fun outage(from: String, to: String): Outage = Outage(minuteOfDay(from), minuteOfDay(to))

private fun minuteOfDay(text: String): Int {
    val (hours, minutes) = text.split(":").map { it.toInt() }
    return hours * 60 + minutes
}

internal fun publication(
    date: String,
    vararg groups: Pair<String, List<Outage>>,
    asOf: String? = "${date}T00:05"
): Publication = Publication(LocalDate.parse(date), asOf?.let(LocalDateTime::parse), groups.toMap())

internal fun powerData(
    vararg publications: Publication,
    group: String? = "3.1",
    checkedAt: String? = "2026-12-16T12:10",
    outcome: TodayOutcome? = TodayOutcome.Published
): PowerData = PowerData(
    group = group,
    publications = publications.associateBy { it.date },
    lastCheckedAt = checkedAt?.let(::kyiv),
    lastOutcome = outcome
)
