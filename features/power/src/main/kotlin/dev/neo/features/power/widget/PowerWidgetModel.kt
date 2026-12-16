package dev.neo.features.power.widget

import androidx.annotation.StringRes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.neo.features.power.R
import dev.neo.features.power.model.PowerKind
import dev.neo.features.power.model.PowerStatus
import dev.neo.features.power.model.Stale
import java.time.Instant

internal enum class WidgetTone { On, Off, Neutral }

/** A string resource with its arguments, resolved where a Context is at hand. */
internal data class Phrase(@StringRes val id: Int, val args: List<String> = emptyList())

internal data class PowerWidgetModel(
    val tone: WidgetTone,
    /** Chronometer target; null: [title] is shown instead. */
    val timerTo: Instant?,
    val title: Phrase?,
    /** Second line of the small layout. */
    val shortLine: Phrase?,
    /** Line under the timer in the large layout. */
    val longLine: Phrase?,
    /** Header of the large layout; null in grey states. */
    val label: Phrase?,
    /** Line of the narrow layouts: only the boundary time, so it fits two cells. */
    val squareLine: Phrase?
)

internal enum class WidgetLayout { Small, Square, Large }

/** Below this width two cells are all there is, and the long lines would not fit. */
internal val NARROW_LAYOUT_MAX_WIDTH: Dp = 200.dp

internal fun isNarrow(width: Dp): Boolean = width < NARROW_LAYOUT_MAX_WIDTH

/** Narrow and tall is square for every tone; grey states have little to say, so wide ones stay small. */
internal fun widgetLayout(width: Dp, height: Dp, tone: WidgetTone): WidgetLayout = when {
    isNarrow(width) && height >= LARGE_LAYOUT_MIN_HEIGHT -> WidgetLayout.Square
    !isNarrow(width) && height >= LARGE_LAYOUT_MIN_HEIGHT && tone != WidgetTone.Neutral -> WidgetLayout.Large
    else -> WidgetLayout.Small
}

/** Below this height the widget has no room for the day strip and uses the small layout. */
internal val LARGE_LAYOUT_MIN_HEIGHT: Dp = 120.dp

/**
 * The long status line under the countdown, shared by the widget and the screen. Null for grey kinds, which have
 * their own wording. Timed kinds take the boundary time as the only argument.
 */
@StringRes
internal fun statusLineRes(kind: PowerKind, untilTomorrow: Boolean): Int? = when (kind) {
    PowerKind.OnUntil ->
        if (untilTomorrow) R.string.power_line_on_until_tomorrow else R.string.power_line_on_until
    PowerKind.OffUntil ->
        if (untilTomorrow) R.string.power_line_off_until_tomorrow else R.string.power_line_off_until
    PowerKind.OffAtLeastUntil -> R.string.power_line_off_at_least
    PowerKind.OnNoOutagesToday -> R.string.power_line_no_outages_today
    PowerKind.OnNothingPlanned -> R.string.power_line_nothing_planned
    else -> null
}

private fun phrase(@StringRes id: Int, vararg args: String) = Phrase(id, args.toList())

private fun grey(title: Int, line: Int? = null) =
    PowerWidgetModel(
        WidgetTone.Neutral,
        null,
        phrase(title),
        line?.let { phrase(it) },
        line?.let { phrase(it) },
        null,
        line?.let { phrase(it) }
    )

private fun staleLine(stale: Stale): Phrase = when {
    stale.time == null -> phrase(R.string.power_widget_stale_unknown)
    stale.date == null -> phrase(R.string.power_widget_stale, stale.time)
    else -> phrase(R.string.power_widget_stale_date, stale.time, stale.date)
}

internal fun powerWidgetModel(status: PowerStatus): PowerWidgetModel {
    val time = status.untilTime.orEmpty()
    val tomorrow = status.untilTomorrow
    val model = when (status.kind) {
        PowerKind.NoGroup -> grey(R.string.power_no_group_title, R.string.power_widget_open_neo)
        PowerKind.NotLoaded -> grey(R.string.power_loading)
        PowerKind.LoadFailed -> grey(R.string.power_load_failed_title, R.string.power_load_failed_text)
        PowerKind.Unreadable -> grey(R.string.power_widget_unreadable_title, R.string.power_widget_open_neo)
        PowerKind.NoSchedule -> grey(R.string.power_widget_no_schedule_title, R.string.power_widget_no_schedule_text)
        PowerKind.OnUntil -> PowerWidgetModel(
            WidgetTone.On,
            status.until,
            null,
            phrase(if (tomorrow) R.string.power_short_on_until_tomorrow else R.string.power_short_on_until, time),
            longLine(status),
            phrase(R.string.power_label_on),
            phrase(if (tomorrow) R.string.power_square_until_tomorrow else R.string.power_square_until, time)
        )
        PowerKind.OnNoOutagesToday -> onWithoutTimer(R.string.power_line_no_outages_today)
        PowerKind.OnNothingPlanned -> onWithoutTimer(R.string.power_line_nothing_planned)
        PowerKind.OffUntil -> PowerWidgetModel(
            WidgetTone.Off,
            status.until,
            null,
            phrase(if (tomorrow) R.string.power_short_off_until_tomorrow else R.string.power_short_off_until, time),
            longLine(status),
            phrase(R.string.power_label_off),
            phrase(if (tomorrow) R.string.power_square_until_tomorrow else R.string.power_square_until, time)
        )
        PowerKind.OffAtLeastUntil -> PowerWidgetModel(
            WidgetTone.Off,
            status.until,
            null,
            phrase(R.string.power_line_off_at_least, time),
            longLine(status),
            phrase(R.string.power_label_off),
            phrase(R.string.power_square_at_least, time)
        )
    }
    val stale = status.stale ?: return model
    // Old data matter more than the boundary line, so the warning takes its place; the timer stays.
    return model.copy(shortLine = staleLine(stale), longLine = staleLine(stale), squareLine = staleLine(stale))
}

private fun longLine(status: PowerStatus): Phrase? =
    statusLineRes(status.kind, status.untilTomorrow)?.let { phrase(it, status.untilTime.orEmpty()) }

private fun onWithoutTimer(@StringRes line: Int) = PowerWidgetModel(
    WidgetTone.On,
    null,
    phrase(R.string.power_label_on),
    phrase(line),
    phrase(line),
    phrase(R.string.power_label_on),
    phrase(line)
)
