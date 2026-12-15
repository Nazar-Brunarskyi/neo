package dev.neo.features.home.widget

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusWidgetStateTest {

    private val kyiv = ZoneId.of("Europe/Kyiv")
    private val now = Instant.parse("2026-12-15T10:00:00Z") // 12:00 in Kyiv

    @Test
    fun `never checked shows no time`() {
        val state = statusWidgetState("0.1.0", lastCheckedAt = null, now = now, zone = kyiv)

        assertEquals(StatusWidgetState("0.1.0", checkedTime = null, checkedDate = null), state)
    }

    @Test
    fun `a check made today shows only the local time`() {
        val state = statusWidgetState("0.1.0", Instant.parse("2026-12-15T07:05:00Z"), now, kyiv)

        assertEquals(StatusWidgetState("0.1.0", checkedTime = "09:05", checkedDate = null), state)
    }

    @Test
    fun `a check made on an earlier day also shows the date`() {
        val state = statusWidgetState("0.1.0", Instant.parse("2026-12-14T21:30:00Z"), now, kyiv)

        assertEquals(StatusWidgetState("0.1.0", checkedTime = "23:30", checkedDate = "14.12"), state)
    }

    @Test
    fun `today is decided by the phone's time zone, not by UTC`() {
        // 14 December in UTC, but already 00:30 on 15 December in Kyiv.
        val state = statusWidgetState("0.1.0", Instant.parse("2026-12-14T22:30:00Z"), now, kyiv)

        assertEquals(StatusWidgetState("0.1.0", checkedTime = "00:30", checkedDate = null), state)
    }
}
