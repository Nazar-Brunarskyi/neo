package dev.neo.features.settings.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.neo.core.update.UpdateConfig
import dev.neo.core.update.UpdateFailure
import dev.neo.core.update.UpdateRepository
import dev.neo.core.update.UpdateState
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
internal class SettingsViewModel @Inject constructor(
    private val repository: UpdateRepository,
    private val config: UpdateConfig
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> =
        repository.state.map(::toUiState)
            // Runs on first open and on return after more than 5 s away: "check when the app is opened".
            // Needed here too: the notification opens settings directly, with no home screen under it.
            .onStart { onOpened() }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                toUiState(repository.state.value)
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
        check()
    }

    private fun toUiState(state: UpdateState) = SettingsUiState(
        versionName = config.versionName,
        update = state.toUi(),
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
