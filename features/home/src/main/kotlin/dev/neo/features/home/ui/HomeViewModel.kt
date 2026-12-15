package dev.neo.features.home.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.neo.core.update.UpdateConfig
import dev.neo.core.update.UpdateFailure
import dev.neo.core.update.UpdateRepository
import dev.neo.core.update.UpdateState
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
internal class HomeViewModel @Inject constructor(
    private val repository: UpdateRepository,
    private val config: UpdateConfig
) : ViewModel() {

    private val updatedFrom = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HomeUiState> =
        combine(repository.state, updatedFrom, ::toUiState)
            // Runs on first open and on return after more than 5 s away: "check when the app is opened".
            .onStart { onOpened() }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                toUiState(repository.state.value, updatedFrom = null)
            )

    fun check() {
        viewModelScope.launch { repository.check() }
    }

    fun update() {
        viewModelScope.launch {
            // Returning from system settings starts a check; installing has to wait for its answer.
            repository.state.first { it !is UpdateState.Checking }
            // Android may restart the app when "install unknown apps" is granted; the new process
            // has not looked for the update yet.
            if (repository.state.value is UpdateState.Idle) repository.check()
            repository.downloadAndInstall()
        }
    }

    private fun onOpened() {
        viewModelScope.launch {
            repository.consumeVersionChange()?.let { updatedFrom.value = it.from }
        }
        check()
    }

    private fun toUiState(state: UpdateState, updatedFrom: String?) = HomeUiState(
        versionName = config.versionName,
        update = state.toUi(),
        updatedFrom = updatedFrom,
        needsInstallPermission = state is UpdateState.Failed && state.reason == UpdateFailure.NeedsInstallPermission
    )

    private fun UpdateState.toUi(): UpdateUi = when (this) {
        UpdateState.Idle -> UpdateUi.Idle

        UpdateState.Checking -> UpdateUi.Checking

        UpdateState.UpToDate -> UpdateUi.UpToDate

        is UpdateState.Available -> UpdateUi.Available(update.versionName, update.notes)

        is UpdateState.Downloading -> UpdateUi.Downloading(percent)

        is UpdateState.Installing -> UpdateUi.Installing

        // Without a known update there is nothing to install again; only a new check helps.
        is UpdateState.Failed -> UpdateUi.Failed(reason, canRetry = update != null)
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
