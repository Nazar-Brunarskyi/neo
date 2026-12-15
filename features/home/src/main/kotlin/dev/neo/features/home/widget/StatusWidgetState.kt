package dev.neo.features.home.widget

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** What the status widget shows, already formatted. */
internal data class StatusWidgetState(
    val versionName: String,
    /** "09:05"; null when updates were never checked. */
    val checkedTime: String?,
    /** "14.12"; null when the check was today. A bare time from another day would mislead. */
    val checkedDate: String?
)

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
private val dateFormat = DateTimeFormatter.ofPattern("dd.MM")

internal fun statusWidgetState(
    versionName: String,
    lastCheckedAt: Instant?,
    now: Instant,
    zone: ZoneId
): StatusWidgetState {
    val checked = lastCheckedAt?.atZone(zone)
    val isToday = checked?.toLocalDate() == now.atZone(zone).toLocalDate()
    return StatusWidgetState(
        versionName = versionName,
        checkedTime = checked?.format(timeFormat),
        checkedDate = checked?.takeUnless { isToday }?.format(dateFormat)
    )
}
