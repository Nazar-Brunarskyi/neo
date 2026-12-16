package dev.neo.features.settings.ui

import dev.neo.core.update.UpdateFailure

internal data class SettingsUiState(
    val versionName: String,
    val update: UpdateUi,
    val needsInstallPermission: Boolean
)

internal sealed interface UpdateUi {
    data object Idle : UpdateUi

    data object Checking : UpdateUi

    data object UpToDate : UpdateUi

    data class Available(val versionName: String, val notes: String) : UpdateUi

    data class Downloading(val percent: Int?) : UpdateUi

    data object Installing : UpdateUi

    data class Failed(val reason: UpdateFailure, val canRetry: Boolean) : UpdateUi
}
