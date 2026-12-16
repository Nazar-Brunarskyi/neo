package dev.neo.features.power.data

import dev.neo.features.power.fixtureRawHtml
import dev.neo.features.power.model.Outage
import dev.neo.features.power.model.POWER_GROUPS
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun published(html: String) = (parseSchedule(html) as ParsedSchedule.Published).publication

private val todayHtml = fixtureRawHtml("today-item-238.json")
private val line31 = "Група 3.1. Електроенергії немає з 06:00 до 09:30, з 16:30 до 20:00."

internal class ScheduleParserTest {
    @Test fun `today's publication gives the date, the as-of time and all twelve groups`() {
        val p = published(todayHtml)
        assertEquals(LocalDate.of(2026, 12, 16), p.date)
        assertEquals(LocalDateTime.of(2026, 12, 15, 21, 32), p.asOf)
        assertEquals(POWER_GROUPS.toSet(), p.groups.keys)
        assertEquals(listOf(Outage(570, 780), Outage(990, 1200)), p.groups["1.2"])
        assertEquals(listOf(Outage(600, 750), Outage(1290, 1440)), p.groups["4.2"]) // "до 24:00"
    }

    @Test fun `five intervals in one line are all read`() = assertEquals(
        listOf(Outage(60, 270), Outage(480, 540), Outage(660, 690), Outage(900, 1110), Outage(1320, 1440)),
        published(fixtureRawHtml("archive-810-five-intervals.json")).groups["1.2"]
    )

    @Test fun `power for everyone is twelve empty lists`() {
        val p = published(fixtureRawHtml("archive-563-all-clear.json"))
        assertEquals(12, p.groups.size)
        assertTrue(p.groups.values.all { it.isEmpty() })
    }

    @Test fun `old markup is read and zero-length intervals are dropped`() {
        val p = published(fixtureRawHtml("archive-540-garbage-old-markup.json"))
        assertEquals(LocalDate.of(2024, 8, 12), p.date)
        assertEquals(LocalDateTime.of(2024, 8, 12, 0, 0), p.asOf)
        assertEquals(12, p.groups.size)
        assertEquals(emptyList<Outage>(), p.groups["1.2"]) // "з 00:00 до 00:00"
        assertEquals(emptyList<Outage>(), p.groups["6.2"]) // four such intervals
    }

    @Test fun `no text means not published`() {
        assertEquals(ParsedSchedule.Empty, parseSchedule(fixtureRawHtml("tomorrow-item-256-empty.json")))
        assertEquals(ParsedSchedule.Empty, parseSchedule("  \n"))
        assertEquals(ParsedSchedule.Empty, parseSchedule("<div><p></p></div>"))
    }

    @Test fun `text without the date line is unreadable`() = assertEquals(
        ParsedSchedule.Unreadable,
        parseSchedule("<div><p>Технічні роботи на сайті</p><p>$line31</p></div>")
    )

    @Test fun `a broken group line drops only that group`() {
        for (broken in listOf(
            "Група 3.1. Електроенергії немає з 06:00 по 09:30.", // unknown wording
            "Група 3.1. Електроенергії немає з 13:00 до 09:30.", // ends before it starts
            "Група 3.1. Електроенергії немає з 25:00 до 26:00.", // no such time
            "Група 3.1."
        )) {
            val p = published(todayHtml.replace(line31, broken))
            assertFalse(broken, "3.1" in p.groups)
            assertEquals(broken, 11, p.groups.size)
        }
    }

    @Test fun `a missing as-of line leaves the publication usable`() {
        val p = published(todayHtml.replace("<p><b>Інформація станом на 21:32 15.12.2026</b></p>\n", ""))
        assertNull(p.asOf)
        assertEquals(12, p.groups.size)
    }

    @Test fun `unknown tags around the lines do not matter`() {
        val html = "<section><h3>Графік погодинних відключень на 16.12.2026</h3><span>$line31</span><br/>" +
            "<span>Група 9.9. Електроенергія є.</span></section>"
        assertEquals(mapOf("3.1" to listOf(Outage(360, 570), Outage(990, 1200))), published(html).groups) // 9.9 is not a group
    }

    @Test fun `an inline tag around the group label does not split the line`() =
        assertGroup31Read(todayHtml.replaceChecked("<p>Група 3.1. ", "<p><b>Група 3.1.</b> "))

    @Test fun `an inline tag around a time does not split the line`() = assertGroup31Read(
        todayHtml.replaceChecked("з 06:00 до 09:30, з 16:30", "з <span>06:00</span> до 09:30, з 16:30")
    )

    @Test fun `runs of spaces, tabs and non-breaking spaces count as one space`() {
        val spaced = "Група 3.1.  Електроенергії\u00A0немає з&nbsp;06:00 до\t09:30,  з 16:30 до 20:00."
        assertGroup31Read(todayHtml.replaceChecked(line31, spaced))
    }

    @Test fun `the final period of a group line is optional`() =
        assertGroup31Read(todayHtml.replaceChecked(line31, line31.removeSuffix(".")))

    @Test fun `a space before a comma or the final period is tolerated`() = assertGroup31Read(
        todayHtml.replaceChecked(line31, "Група 3.1. Електроенергії немає з 06:00 до 09:30 , з 16:30 до 20:00 .")
    )

    @Test fun `power on without the final period is read`() {
        val html = fixtureRawHtml("archive-563-all-clear.json")
            .replaceChecked("Група 3.1. Електроенергія є.", "Група 3.1. Електроенергія є")
        assertEquals(emptyList<Outage>(), published(html).groups["3.1"])
    }

    @Test fun `block tags alone still end lines`() {
        val p = published(todayHtml.replaceChecked("\n", ""))
        assertEquals(12, p.groups.size)
        assertEquals(LocalDateTime.of(2026, 12, 15, 21, 32), p.asOf)
    }
}

private fun assertGroup31Read(html: String) {
    val p = published(html)
    assertEquals(listOf(Outage(360, 570), Outage(990, 1200)), p.groups["3.1"])
    assertEquals(12, p.groups.size)
}

/** Replaces every match, failing when there is none: a replacement that misses tests nothing. */
private fun String.replaceChecked(old: String, new: String): String {
    val result = replace(old, new)
    assertNotEquals("\"$old\" is not in the fixture", this, result)
    return result
}
