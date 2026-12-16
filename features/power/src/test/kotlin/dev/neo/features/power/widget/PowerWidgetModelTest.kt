package dev.neo.features.power.widget

import dev.neo.features.power.R
import dev.neo.features.power.kyiv
import dev.neo.features.power.model.PowerKind
import dev.neo.features.power.model.PowerStatus
import dev.neo.features.power.model.Stale
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.junit.Assert.assertEquals

private val until = kyiv("2026-12-16T16:00")

private fun model(kind: PowerKind, time: String? = null, tomorrow: Boolean = false, stale: Stale? = null) =
    powerWidgetModel(PowerStatus(kind, until.takeIf { time != null }, time, tomorrow, stale))

private fun p(id: Int, vararg args: String) = Phrase(id, args.toList())

internal class PowerWidgetModelTest {

    @Test fun `grey states say what is wrong and what to do`() {
        assertEquals(
            PowerWidgetModel(
                WidgetTone.Neutral,
                null,
                p(R.string.power_no_group_title),
                p(R.string.power_widget_open_neo),
                p(R.string.power_widget_open_neo),
                null,
                p(R.string.power_widget_open_neo)
            ),
            model(PowerKind.NoGroup)
        )
        assertEquals(PowerWidgetModel(WidgetTone.Neutral, null, p(R.string.power_loading), null, null, null, null), model(PowerKind.NotLoaded))
        assertEquals(p(R.string.power_load_failed_title), model(PowerKind.LoadFailed).title)
        assertEquals(p(R.string.power_load_failed_text), model(PowerKind.LoadFailed).shortLine)
        assertEquals(p(R.string.power_widget_unreadable_title), model(PowerKind.Unreadable).title)
        assertEquals(p(R.string.power_widget_open_neo), model(PowerKind.Unreadable).shortLine)
        assertEquals(p(R.string.power_widget_no_schedule_title), model(PowerKind.NoSchedule).title)
        assertEquals(p(R.string.power_widget_no_schedule_text), model(PowerKind.NoSchedule).shortLine)
    }

    @Test fun `power on with a known boundary shows the timer`() = assertEquals(
        PowerWidgetModel(
            WidgetTone.On,
            until,
            null,
            p(R.string.power_short_on_until, "16:00"),
            p(R.string.power_line_on_until, "16:00"),
            p(R.string.power_label_on),
            p(R.string.power_square_until, "16:00")
        ),
        model(PowerKind.OnUntil, "16:00")
    )

    @Test fun `a boundary tomorrow says so`() {
        assertEquals(p(R.string.power_short_on_until_tomorrow, "08:00"), model(PowerKind.OnUntil, "08:00", tomorrow = true).shortLine)
        assertEquals(p(R.string.power_line_on_until_tomorrow, "08:00"), model(PowerKind.OnUntil, "08:00", tomorrow = true).longLine)
        assertEquals(p(R.string.power_short_off_until_tomorrow, "04:00"), model(PowerKind.OffUntil, "04:00", tomorrow = true).shortLine)
        assertEquals(p(R.string.power_line_off_until_tomorrow, "04:00"), model(PowerKind.OffUntil, "04:00", tomorrow = true).longLine)
    }

    @Test fun `power on without a boundary has no timer`() {
        val expected = PowerWidgetModel(
            WidgetTone.On,
            null,
            p(R.string.power_label_on),
            p(R.string.power_line_no_outages_today),
            p(R.string.power_line_no_outages_today),
            p(R.string.power_label_on),
            p(R.string.power_line_no_outages_today)
        )
        assertEquals(expected, model(PowerKind.OnNoOutagesToday))
        assertEquals(p(R.string.power_line_nothing_planned), model(PowerKind.OnNothingPlanned).shortLine)
    }

    @Test fun `power off counts down to the end of the outage`() {
        assertEquals(
            PowerWidgetModel(
                WidgetTone.Off,
                until,
                null,
                p(R.string.power_short_off_until, "16:00"),
                p(R.string.power_line_off_until, "16:00"),
                p(R.string.power_label_off),
                p(R.string.power_square_until, "16:00")
            ),
            model(PowerKind.OffUntil, "16:00")
        )
        val atLeast = model(PowerKind.OffAtLeastUntil, "00:00")
        assertEquals(p(R.string.power_line_off_at_least, "00:00"), atLeast.shortLine)
        assertEquals(p(R.string.power_line_off_at_least, "00:00"), atLeast.longLine)
        assertEquals(until, atLeast.timerTo)
    }

    @Test fun `stale data replace the second line and keep the timer`() {
        val stale = model(PowerKind.OnUntil, "16:00", stale = Stale("09:15", null))
        assertEquals(until, stale.timerTo)
        assertEquals(p(R.string.power_widget_stale, "09:15"), stale.shortLine)
        assertEquals(p(R.string.power_widget_stale, "09:15"), stale.longLine)
        assertEquals(p(R.string.power_widget_stale_date, "21:40", "15.12"), model(PowerKind.OffUntil, "16:00", stale = Stale("21:40", "15.12")).shortLine)
        assertEquals(p(R.string.power_widget_stale_unknown), model(PowerKind.OnNoOutagesToday, stale = Stale(null, null)).shortLine)
    }

    @Test fun `the narrow line keeps only the boundary time`() {
        assertEquals(p(R.string.power_square_until, "16:00"), model(PowerKind.OnUntil, "16:00").squareLine)
        assertEquals(p(R.string.power_square_until_tomorrow, "06:00"), model(PowerKind.OnUntil, "06:00", tomorrow = true).squareLine)
        assertEquals(p(R.string.power_square_until, "20:00"), model(PowerKind.OffUntil, "20:00").squareLine)
        assertEquals(p(R.string.power_square_until_tomorrow, "02:00"), model(PowerKind.OffUntil, "02:00", tomorrow = true).squareLine)
        assertEquals(p(R.string.power_square_at_least, "24:00"), model(PowerKind.OffAtLeastUntil, "24:00").squareLine)
    }

    @Test fun `states without a timer keep their own line when narrow`() {
        assertEquals(p(R.string.power_line_no_outages_today), model(PowerKind.OnNoOutagesToday).squareLine)
        assertEquals(p(R.string.power_line_nothing_planned), model(PowerKind.OnNothingPlanned).squareLine)
        assertEquals(p(R.string.power_widget_open_neo), model(PowerKind.NoGroup).squareLine)
        assertEquals(null, model(PowerKind.NotLoaded).squareLine)
    }

    @Test fun `stale data replace the narrow line too`() = assertEquals(
        p(R.string.power_widget_stale, "09:15"),
        model(PowerKind.OnUntil, "16:00", stale = Stale("09:15", null)).squareLine
    )

    @Test fun `the layout follows the size`() {
        assertEquals(WidgetLayout.Large, widgetLayout(334.dp, 177.dp, WidgetTone.On))
        assertEquals(WidgetLayout.Square, widgetLayout(148.dp, 169.dp, WidgetTone.On))
        assertEquals(WidgetLayout.Square, widgetLayout(148.dp, 169.dp, WidgetTone.Off))
        assertEquals(WidgetLayout.Small, widgetLayout(244.dp, 77.dp, WidgetTone.On))
        assertEquals(WidgetLayout.Small, widgetLayout(148.dp, 70.dp, WidgetTone.On))
    }

    @Test fun `grey states are small when wide and square when narrow`() {
        assertEquals(WidgetLayout.Small, widgetLayout(334.dp, 177.dp, WidgetTone.Neutral))
        assertEquals(WidgetLayout.Square, widgetLayout(148.dp, 169.dp, WidgetTone.Neutral))
    }

    @Test fun `the limits belong to the larger layout`() {
        assertEquals(WidgetLayout.Large, widgetLayout(200.dp, 120.dp, WidgetTone.On))
        assertEquals(WidgetLayout.Square, widgetLayout(199.dp, 120.dp, WidgetTone.On))
        assertEquals(WidgetLayout.Small, widgetLayout(199.dp, 119.dp, WidgetTone.On))
        assertEquals(true, isNarrow(199.dp))
        assertEquals(false, isNarrow(200.dp))
    }
}
