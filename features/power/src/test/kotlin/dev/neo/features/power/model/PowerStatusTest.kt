package dev.neo.features.power.model

import dev.neo.features.power.kyiv
import dev.neo.features.power.outage
import dev.neo.features.power.powerData
import dev.neo.features.power.publication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

private val today = publication(
    "2026-12-16",
    "3.1" to listOf(outage("06:00", "09:30"), outage("16:30", "20:00")),
    "4.2" to listOf(outage("10:00", "12:30"), outage("21:30", "24:00")),
    "5.1" to emptyList()
)
private val noon = kyiv("2026-12-16T12:17")
private fun tomorrow(vararg groups: Pair<String, List<Outage>>) = publication("2026-12-17", *groups)

// Checked at the same moment, so staleness never interferes.
private fun at(time: String, vararg pubs: Publication, group: String = "3.1") =
    powerStatus(powerData(*pubs, group = group, checkedAt = time), kyiv(time))

internal class PowerStatusTest {
    @Test fun `no group chosen`() =
        assertEquals(PowerStatus(PowerKind.NoGroup), powerStatus(powerData(today, group = null), noon))

    @Test fun `without today's schedule the last answer decides`() {
        fun kindAfter(outcome: TodayOutcome?) = powerStatus(powerData(outcome = outcome, checkedAt = null), noon).kind
        assertEquals(PowerKind.NotLoaded, kindAfter(null))
        assertEquals(PowerKind.LoadFailed, kindAfter(TodayOutcome.Failed))
        assertEquals(PowerKind.Unreadable, kindAfter(TodayOutcome.Unreadable))
        assertEquals(PowerKind.NoSchedule, kindAfter(TodayOutcome.Empty))
        assertEquals(PowerKind.NoSchedule, kindAfter(TodayOutcome.Published)) // a new day began, nothing for it yet
    }

    @Test fun `a stored publication without the chosen group's line is unreadable`() =
        assertEquals(PowerStatus(PowerKind.Unreadable), at("2026-12-16T12:17", today, group = "6.2"))

    @Test fun `yesterday's schedule is never used as today's`() =
        assertEquals(PowerStatus(PowerKind.NoSchedule), at("2026-12-17T00:20", today))

    @Test fun `power is on until the next outage`() = assertEquals(
        PowerStatus(PowerKind.OnUntil, kyiv("2026-12-16T16:30"), "16:30"),
        at("2026-12-16T12:17", today)
    )

    @Test fun `power is off until the outage ends`() = assertEquals(
        PowerStatus(PowerKind.OffUntil, kyiv("2026-12-16T20:00"), "20:00"),
        at("2026-12-16T17:50", today)
    )

    @Test fun `the switch moment itself already belongs to the new state`() {
        assertEquals(PowerKind.OnUntil, at("2026-12-16T16:29:59", today).kind)
        assertEquals(PowerStatus(PowerKind.OffUntil, kyiv("2026-12-16T20:00"), "20:00"), at("2026-12-16T16:30:00", today))
        assertEquals(PowerKind.OffUntil, at("2026-12-16T19:59:59", today).kind)
        assertEquals(PowerKind.OnNoOutagesToday, at("2026-12-16T20:00:00", today).kind)
    }

    @Test fun `the next outage tomorrow is marked as tomorrow`() = assertEquals(
        PowerStatus(PowerKind.OnUntil, kyiv("2026-12-17T08:00"), "08:00", untilTomorrow = true),
        at("2026-12-16T20:30", today, tomorrow("3.1" to listOf(outage("08:00", "10:00"))))
    )

    @Test fun `nothing ahead and no schedule for tomorrow`() =
        assertEquals(PowerStatus(PowerKind.OnNoOutagesToday), at("2026-12-16T20:30", today))

    @Test fun `nothing ahead and tomorrow is clear too`() =
        assertEquals(PowerStatus(PowerKind.OnNothingPlanned), at("2026-12-16T20:30", today, tomorrow("3.1" to emptyList())))

    @Test fun `a day without outages`() =
        assertEquals(PowerStatus(PowerKind.OnNoOutagesToday), at("2026-12-16T12:17", today, group = "5.1"))

    @Test fun `an outage split at midnight is one outage`() = assertEquals(
        PowerStatus(PowerKind.OffUntil, kyiv("2026-12-17T04:00"), "04:00", untilTomorrow = true),
        at("2026-12-16T22:00", today, tomorrow("4.2" to listOf(outage("00:00", "04:00"))), group = "4.2")
    )

    @Test fun `an outage that reaches midnight without tomorrow's schedule lasts at least until midnight`() = assertEquals(
        PowerStatus(PowerKind.OffAtLeastUntil, kyiv("2026-12-17T00:00"), "00:00"),
        at("2026-12-16T22:00", today, group = "4.2")
    )

    @Test fun `an outage that ends at midnight is not called tomorrow`() = assertEquals(
        PowerStatus(PowerKind.OffUntil, kyiv("2026-12-17T00:00"), "00:00"),
        at("2026-12-16T22:00", today, tomorrow("4.2" to listOf(outage("06:00", "08:00"))), group = "4.2")
    )

    @Test fun `touching outages inside a day are one outage`() {
        val day = publication("2026-12-16", "3.1" to listOf(outage("08:00", "09:00"), outage("09:00", "11:00")))
        assertEquals(listOf(outage("08:00", "11:00")), outagesOn(powerData(day), LocalDate.of(2026, 12, 16)))
        assertEquals(kyiv("2026-12-16T11:00"), at("2026-12-16T08:30", day).until)
        assertNull(outagesOn(powerData(day), LocalDate.of(2026, 12, 17)))
        assertNull(outagesOn(powerData(day, group = "1.1"), LocalDate.of(2026, 12, 16)))
    }

    @Test fun `unsorted and overlapping outages are sorted and merged`() {
        val day = publication(
            "2026-12-16",
            "3.1" to listOf(outage("16:00", "18:00"), outage("06:00", "09:00"), outage("08:00", "10:00"))
        )
        assertEquals(
            listOf(outage("06:00", "10:00"), outage("16:00", "18:00")),
            outagesOn(powerData(day), LocalDate.of(2026, 12, 16))
        )
        assertEquals(kyiv("2026-12-16T10:00"), at("2026-12-16T07:00", day).until)
    }

    @Test fun `stale after more than two hours without a successful check`() {
        fun stale(checkedAt: String?) = powerStatus(powerData(today, checkedAt = checkedAt), noon).stale
        assertNull(stale("2026-12-16T10:17")) // exactly two hours is not stale yet
        assertEquals(Stale("10:16", null), stale("2026-12-16T10:16"))
        assertEquals(Stale("21:40", "15.12"), stale("2026-12-15T21:40")) // not today: the date is added
        assertEquals(Stale(null, null), stale(null)) // a schedule that was never confirmed
        assertEquals(PowerKind.OnUntil, powerStatus(powerData(today, checkedAt = null), noon).kind) // still counted
    }

    @Test fun `grey states carry no stale mark`() =
        assertNull(powerStatus(powerData(checkedAt = "2026-12-15T21:40", outcome = TodayOutcome.Empty), noon).stale)

    @Test fun `the next redraw is the earliest of boundary, midnight and the moment data turn stale`() {
        fun next(time: String, data: PowerData) = nextRedrawAfter(data, kyiv(time))
        assertEquals(kyiv("2026-12-16T14:10:01"), next("2026-12-16T12:17", powerData(today))) // stale moment
        assertEquals(kyiv("2026-12-16T16:30"), next("2026-12-16T13:30", powerData(today, checkedAt = "2026-12-16T11:00")))
        assertEquals(kyiv("2026-12-17T00:00"), next("2026-12-16T20:30", powerData(today, checkedAt = "2026-12-16T18:00")))
        assertEquals(kyiv("2026-12-17T00:00"), next("2026-12-16T12:17", powerData(checkedAt = null, outcome = null)))
        assertNull(next("2026-12-16T12:17", powerData(today, group = null)))
    }
}
