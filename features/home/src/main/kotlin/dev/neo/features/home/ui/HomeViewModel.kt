package dev.neo.features.home.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.neo.core.update.UpdateConfig
import dev.neo.core.update.UpdateRepository
import dev.neo.core.update.UpdateState
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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

    private fun onOpened() {
        viewModelScope.launch {
            repository.consumeVersionChange()?.let { updatedFrom.value = it.from }
        }
        viewModelScope.launch { repository.check() }
    }

    private fun toUiState(state: UpdateState, updatedFrom: String?) = HomeUiState(
        versionName = config.versionName,
        updatedFrom = updatedFrom,
        availableVersion = state.knownUpdateVersion()
    )

    // A failed install keeps its update, so the banner stays until the owner deals with it in settings.
    private fun UpdateState.knownUpdateVersion(): String? = when (this) {
        is UpdateState.Available -> update.versionName
        is UpdateState.Downloading -> update.versionName
        is UpdateState.Installing -> update.versionName
        is UpdateState.Failed -> update?.versionName
        UpdateState.Idle, UpdateState.Checking, UpdateState.UpToDate -> null
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
