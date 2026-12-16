package dev.neo.features.power.model

import java.time.Duration
import java.time.Instant

private const val MINUTES_IN_DAY = 1440

internal data class StripSegment(val startMinute: Int, val endMinute: Int, val powerOn: Boolean)

/** The whole day 0..1440 without holes, segments alternate. Takes the result of outagesOn(). */
internal fun dayStrip(outages: List<Outage>): List<StripSegment> {
    val segments = mutableListOf<StripSegment>()
    var cursor = 0
    for (outage in outages.sortedBy { it.startMinute }) {
        if (outage.startMinute > cursor) segments += StripSegment(cursor, outage.startMinute, powerOn = true)
        segments += StripSegment(outage.startMinute, outage.endMinute, powerOn = false)
        cursor = outage.endMinute
    }
    if (cursor < MINUTES_IN_DAY) segments += StripSegment(cursor, MINUTES_IN_DAY, powerOn = true)
    return segments
}

internal data class StripBar(val left: Float, val right: Float, val powerOn: Boolean)

/** Horizontal extents of the segments on a strip [width] wide, with [gap] between neighbours. Used by the screen and the widget. */
internal fun stripBars(segments: List<StripSegment>, width: Float, gap: Float): List<StripBar> =
    segments.mapIndexed { index, segment ->
        // Only inner edges give way to the gap; the strip's outer edges stay flush with its bounds.
        val left = segment.startMinute / MINUTES_IN_DAY.toFloat() * width + if (index == 0) 0f else gap / 2
        val right = segment.endMinute / MINUTES_IN_DAY.toFloat() * width - if (index == segments.lastIndex) 0f else gap / 2
        StripBar(left, right, segment.powerOn)
    }

internal data class Countdown(val hours: Int, val minutes: Int)

/** Whole hours and minutes until [until]; seconds are dropped, but the result is never below one minute. */
internal fun countdown(now: Instant, until: Instant): Countdown {
    val minutes = Duration.between(now, until).toMinutes().coerceAtLeast(1).toInt()
    return Countdown(minutes / 60, minutes % 60)
}

internal fun formatMinute(minuteOfDay: Int): String = "%02d:%02d".format(minuteOfDay / 60, minuteOfDay % 60)

/** Position of the "now" marker on the day strip. */
internal fun kyivMinuteOfDay(now: Instant): Int {
    val time = now.atZone(KYIV).toLocalTime()
    return time.hour * 60 + time.minute
}
