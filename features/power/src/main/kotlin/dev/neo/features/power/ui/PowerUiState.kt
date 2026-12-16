package dev.neo.features.power.ui

import dev.neo.features.power.model.Countdown
import dev.neo.features.power.model.PowerKind
import dev.neo.features.power.model.Stale
import dev.neo.features.power.model.StripSegment

internal sealed interface PowerUiState {
    /** The store has not answered yet. */
    data object Loading : PowerUiState

    data object NoGroup : PowerUiState

    data class Content(
        val group: String,
        /** Never NoGroup here. */
        val kind: PowerKind,
        /** For OnUntil, OffUntil, OffAtLeastUntil. */
        val countdown: Countdown?,
        val untilTime: String?,
        val untilTomorrow: Boolean,
        val stale: Stale?,
        val today: DayUi,
        val tomorrow: DayUi,
        /** Of today's publication: "11:40", or "21:32 15.12" when it is not from today. */
        val asOf: String?,
        val isRefreshing: Boolean,
        val lockScreenStatus: Boolean
    ) : PowerUiState
}

internal data class DayUi(
    /** "16 грудня". */
    val title: String,
    /** null: no schedule for this date. */
    val outages: List<OutageUi>?,
    /** Empty when [outages] is null. */
    val strip: List<StripSegment>,
    /** Today only. */
    val nowMinute: Int?
)

internal data class OutageUi(val from: String, val to: String, val note: OutageNote)

internal enum class OutageNote { None, Past, Now }
