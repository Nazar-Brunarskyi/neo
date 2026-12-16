package dev.neo.features.power.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.neo.features.power.data.PowerRepository
import dev.neo.features.power.model.KYIV
import dev.neo.features.power.model.Outage
import dev.neo.features.power.model.PowerData
import dev.neo.features.power.model.PowerKind
import dev.neo.features.power.model.countdown
import dev.neo.features.power.model.dayStrip
import dev.neo.features.power.model.formatMinute
import dev.neo.features.power.model.kyivMinuteOfDay
import dev.neo.features.power.model.outagesOn
import dev.neo.features.power.model.powerStatus
import dev.neo.features.power.work.PowerSurfaces
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
internal class PowerViewModel @Inject constructor(
    private val repository: PowerRepository,
    private val surfaces: PowerSurfaces,
    private val clock: Clock
) : ViewModel() {

    private val refreshing = MutableStateFlow(false)

    // Schedule boundaries sit on :00 and :30, so a tick on every whole minute is enough to switch state on time.
    private val now: Flow<Instant> = flow {
        while (true) {
            emit(clock.instant())
            delay(MINUTE_MILLIS - clock.millis() % MINUTE_MILLIS + 1)
        }
    }

    val uiState: StateFlow<PowerUiState> =
        combine(repository.observePower(), now, refreshing, ::toUiState)
            // Runs on first open and on return after more than 5 s away.
            .onStart { refresh() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), PowerUiState.Loading)

    fun refresh() {
        if (refreshing.value) return
        refreshing.value = true
        viewModelScope.launch {
            try {
                repository.refresh()
            } finally {
                refreshing.value = false
            }
            // The widget and the alarm must follow what the screen just loaded.
            surfaces.sync()
        }
    }

    fun selectGroup(group: String) {
        viewModelScope.launch {
            repository.selectGroup(group)
            surfaces.sync()
            refresh()
        }
    }

    fun setLockScreenStatus(enabled: Boolean) {
        viewModelScope.launch {
            repository.setLockScreenStatus(enabled)
            // The notification is posted or removed by the surfaces; no need to reload the schedule.
            surfaces.sync()
        }
    }

    private fun toUiState(data: PowerData, now: Instant, isRefreshing: Boolean): PowerUiState {
        val group = data.group ?: return PowerUiState.NoGroup
        val status = powerStatus(data, now)
        val today = now.atZone(KYIV).toLocalDate()
        val nowMinute = kyivMinuteOfDay(now)
        return PowerUiState.Content(
            group = group,
            kind = status.kind,
            countdown = status.until?.let { countdown(now, it) },
            untilTime = status.untilTime,
            untilTomorrow = status.untilTomorrow,
            stale = status.stale,
            today = dayUi(today, outagesOn(data, today), nowMinute),
            tomorrow = dayUi(today.plusDays(1), outagesOn(data, today.plusDays(1)), nowMinute = null),
            asOf = asOf(data, today),
            isRefreshing = isRefreshing,
            lockScreenStatus = data.lockScreenStatus
        )
    }

    private fun dayUi(date: LocalDate, outages: List<Outage>?, nowMinute: Int?) = DayUi(
        title = date.format(DAY_TITLE),
        outages = outages?.map { outageUi(it, nowMinute) },
        strip = outages?.let(::dayStrip).orEmpty(),
        nowMinute = nowMinute
    )

    private fun outageUi(outage: Outage, nowMinute: Int?): OutageUi {
        val note = when {
            nowMinute == null -> OutageNote.None
            outage.endMinute <= nowMinute -> OutageNote.Past
            outage.startMinute <= nowMinute -> OutageNote.Now
            else -> OutageNote.None
        }
        return OutageUi(formatMinute(outage.startMinute), formatMinute(outage.endMinute), note)
    }

    private fun asOf(data: PowerData, today: LocalDate): String? {
        val asOf = data.publications[today]?.asOf ?: return null
        return asOf.format(if (asOf.toLocalDate() == today) TIME else TIME_AND_DATE)
    }

    private companion object {
        const val MINUTE_MILLIS = 60_000L
        const val STOP_TIMEOUT_MILLIS = 5_000L
        val DAY_TITLE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("uk"))
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        val TIME_AND_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm dd.MM")
    }
}
