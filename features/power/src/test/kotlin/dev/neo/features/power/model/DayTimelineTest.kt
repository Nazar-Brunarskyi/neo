package dev.neo.features.power.model

import dev.neo.features.power.kyiv
import dev.neo.features.power.outage
import org.junit.Assert.assertEquals
import org.junit.Test

internal class DayTimelineTest {
    private val day = listOf(outage("06:00", "09:30"), outage("16:30", "20:00"))

    @Test fun `the strip covers the whole day and alternates`() = assertEquals(
        listOf(
            StripSegment(0, 360, true), StripSegment(360, 570, false), StripSegment(570, 990, true),
            StripSegment(990, 1200, false), StripSegment(1200, 1440, true)
        ),
        dayStrip(day)
    )

    @Test fun `a clear day is one lit segment`() =
        assertEquals(listOf(StripSegment(0, 1440, true)), dayStrip(emptyList()))

    @Test fun `outages at the edges of the day leave no empty segments`() = assertEquals(
        listOf(StripSegment(0, 60, false), StripSegment(60, 1320, true), StripSegment(1320, 1440, false)),
        dayStrip(listOf(outage("00:00", "01:00"), outage("22:00", "24:00")))
    )

    @Test fun `bars keep the proportions of time with a gap between neighbours`() {
        val bars = stripBars(dayStrip(day), width = 288f, gap = 2f) // 0.2 px per minute
        val expected = listOf(0f to 71f, 73f to 113f, 115f to 197f, 199f to 239f, 241f to 288f)
        assertEquals(expected.size, bars.size)
        expected.forEachIndexed { i, (left, right) ->
            assertEquals(left, bars[i].left, 0.001f)
            assertEquals(right, bars[i].right, 0.001f)
        }
        assertEquals(listOf(true, false, true, false, true), bars.map { it.powerOn })
    }

    @Test fun `countdown in whole hours and minutes, never zero or negative`() {
        val now = kyiv("2026-12-16T12:16:48")
        assertEquals(Countdown(3, 43), countdown(now, kyiv("2026-12-16T16:00"))) // 3:43:12 left
        assertEquals(Countdown(0, 42), countdown(now, kyiv("2026-12-16T12:59:30")))
        assertEquals(Countdown(2, 0), countdown(kyiv("2026-12-16T14:00"), kyiv("2026-12-16T16:00")))
        assertEquals(Countdown(0, 1), countdown(now, kyiv("2026-12-16T12:17:10"))) // under a minute
        assertEquals(Countdown(0, 1), countdown(now, now))
        assertEquals(Countdown(0, 1), countdown(now, kyiv("2026-12-16T12:00"))) // a late redraw
    }

    @Test fun `minutes of a day as clock text`() {
        assertEquals("00:00", formatMinute(0))
        assertEquals("09:30", formatMinute(570))
        assertEquals("24:00", formatMinute(1440))
    }

    @Test fun `the now marker follows Kyiv time`() =
        assertEquals(737, kyivMinuteOfDay(kyiv("2026-12-16T12:17:30")))
}
