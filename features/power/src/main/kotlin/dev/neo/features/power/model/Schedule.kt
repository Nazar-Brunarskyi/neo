package dev.neo.features.power.model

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
