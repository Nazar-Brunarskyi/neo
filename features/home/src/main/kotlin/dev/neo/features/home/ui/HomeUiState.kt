package dev.neo.features.home.ui

internal data class HomeUiState(
    val versionName: String,
    /** Set on the first start after an update: the version the app was updated from. */
    val updatedFrom: String?,
    /** The version of a known update ("0.2.1"); null while none is known. */
    val availableVersion: String?
)
