package dev.neo.features.power.data

import dev.neo.features.power.model.Outage
import dev.neo.features.power.model.POWER_GROUPS
import dev.neo.features.power.model.Publication
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

internal sealed interface ParsedSchedule {
    /** No text at all: the schedule is not published. */
    data object Empty : ParsedSchedule

    /** There is text, but no date line. */
    data object Unreadable : ParsedSchedule

    data class Published(val publication: Publication) : ParsedSchedule
}

// Only these tags end a line; "</br>" is how the old markup spells a break.
private val BLOCK_TAG = Regex("""<\s*/?\s*(?:p|br|div|li|tr|h[1-6])\b[^>]*>""", RegexOption.IGNORE_CASE)
private val TAG = Regex("<[^>]*>")
private val SPACES = Regex("[ \t\u00A0]+")
private val DATE_LINE = Regex("""^Графік.*\sна\s+(\d{2}\.\d{2}\.\d{4})""")
private val AS_OF_LINE = Regex("""станом на\s+(\d{2}:\d{2}\s+\d{2}\.\d{2}\.\d{4})""")
private val GROUP_LINE = Regex("""^Група\s+(\d\.\d)\.(.*)$""")
private val POWER_ON = Regex("""Електроенергія є ?\.?""")
private const val POWER_OFF_PREFIX = "Електроенергії немає"
private val INTERVALS = Regex("""з \d{2}:\d{2} до \d{2}:\d{2}( ?, з \d{2}:\d{2} до \d{2}:\d{2})* ?\.?""")
private val INTERVAL = Regex("""з (\d{2}):(\d{2}) до (\d{2}):(\d{2})""")
private val DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy")
private val AS_OF_FORMAT = DateTimeFormatter.ofPattern("HH:mm dd.MM.yyyy")

/** Never throws: anything it cannot read is dropped, so one bad line cannot hide the rest. */
internal fun parseSchedule(rawHtml: String): ParsedSchedule {
    // Lines, not markup: the site's tags vary between years, the text does not. An inline tag such as
    // <b> can sit inside a line, so only block tags end one; runs of spaces become one before matching.
    val lines = rawHtml.replace(BLOCK_TAG, "\n").replace(TAG, "").replace("&nbsp;", " ").lines()
        .map { it.replace(SPACES, " ").trim() }
        .filter { it.isNotEmpty() }
    if (lines.isEmpty()) return ParsedSchedule.Empty

    val date = lines.firstNotNullOfOrNull { line ->
        DATE_LINE.find(line)?.let { parseDate(it.groupValues[1]) }
    } ?: return ParsedSchedule.Unreadable
    val asOf = lines.firstNotNullOfOrNull { line ->
        AS_OF_LINE.find(line)?.let { parseAsOf(it.groupValues[1]) }
    }

    val groups = LinkedHashMap<String, List<Outage>>()
    for (line in lines) {
        val match = GROUP_LINE.find(line) ?: continue
        val group = match.groupValues[1]
        if (group !in POWER_GROUPS) continue
        val outages = parseGroupBody(match.groupValues[2].trim()) ?: continue
        groups[group] = outages
    }
    return ParsedSchedule.Published(Publication(date, asOf, groups))
}

private fun parseDate(text: String): LocalDate? = try {
    LocalDate.parse(text, DATE_FORMAT)
} catch (_: DateTimeException) {
    null
}

private fun parseAsOf(text: String): LocalDateTime? = try {
    LocalDateTime.parse(text.replace(Regex("\\s+"), " "), AS_OF_FORMAT)
} catch (_: DateTimeException) {
    null
}

/** Null when the text is not understood, so the caller drops the whole group. */
private fun parseGroupBody(body: String): List<Outage>? {
    if (POWER_ON.matches(body)) return emptyList()
    if (!body.startsWith(POWER_OFF_PREFIX)) return null
    val list = body.removePrefix(POWER_OFF_PREFIX).trim()
    if (!INTERVALS.matches(list)) return null

    val outages = mutableListOf<Outage>()
    for (match in INTERVAL.findAll(list)) {
        val (h1, m1, h2, m2) = match.destructured
        val start = toMinute(h1, m1) ?: return null
        val end = toMinute(h2, m2) ?: return null
        if (end < start) return null
        // The site writes "з 00:00 до 00:00" for "no outage".
        if (end == start) continue
        outages += Outage(start, end)
    }
    return outages
}

/** 24:00 is the end of the day (1440); any other hour must be 0..23. */
private fun toMinute(hour: String, minute: String): Int? {
    val h = hour.toInt()
    val m = minute.toInt()
    if (m !in 0..59) return null
    if (h == 24) return if (m == 0) 1440 else null
    return if (h in 0..23) h * 60 + m else null
}
