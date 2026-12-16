package dev.neo.features.power.work

import dev.neo.features.power.R
import dev.neo.features.power.kyiv
import dev.neo.features.power.model.PowerKind
import dev.neo.features.power.model.PowerStatus
import dev.neo.features.power.model.Stale
import dev.neo.features.power.widget.Phrase
import dev.neo.features.power.widget.powerWidgetModel
import org.junit.Assert.assertEquals
import org.junit.Test

private val until = kyiv("2026-12-16T16:00")

private fun notice(enabled: Boolean, kind: PowerKind, time: String? = null, stale: Stale? = null) =
    powerNotice(enabled, powerWidgetModel(PowerStatus(kind, until.takeIf { time != null }, time, false, stale)))

internal class PowerNoticeTest {
    @Test
    fun `switched off means no notification`() =
        assertEquals(null, notice(false, PowerKind.OnUntil, "16:00"))

    @Test
    fun `power on counts down to the outage`() = assertEquals(
        PowerNotice(Phrase(R.string.power_label_on), Phrase(R.string.power_line_on_until, listOf("16:00")), until),
        notice(true, PowerKind.OnUntil, "16:00")
    )

    @Test
    fun `power off counts down to the return`() = assertEquals(
        PowerNotice(Phrase(R.string.power_label_off), Phrase(R.string.power_line_off_until, listOf("20:00")), until),
        notice(true, PowerKind.OffUntil, "20:00")
    )

    @Test
    fun `no outages today has no timer`() = assertEquals(
        PowerNotice(Phrase(R.string.power_label_on), Phrase(R.string.power_line_no_outages_today), null),
        notice(true, PowerKind.OnNoOutagesToday)
    )

    @Test
    fun `grey states have no notification`() {
        for (kind in listOf(PowerKind.NoGroup, PowerKind.NotLoaded, PowerKind.LoadFailed, PowerKind.Unreadable, PowerKind.NoSchedule)) {
            assertEquals(null, notice(true, kind))
        }
    }

    @Test
    fun `stale data are said in the text`() = assertEquals(
        Phrase(R.string.power_widget_stale, listOf("09:15")),
        notice(true, PowerKind.OnUntil, "16:00", Stale("09:15", null))?.text
    )
}
