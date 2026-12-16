package dev.neo.features.settings.ui

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.neo.core.ui.NeoBackButton
import dev.neo.core.ui.NeoTheme
import dev.neo.core.update.UpdateFailure
import dev.neo.features.settings.R

// Stateful: collects state and owns the system requests. Called from the entry function only.
@Composable
internal fun SettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Android has no result for this settings page; the install is simply tried again on return.
    val installPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.update()
    }

    // The owner changes this on the phone's own settings page, so it is read again on every return.
    var backgroundUnrestricted by remember { mutableStateOf(context.isBackgroundUnrestricted()) }
    LifecycleResumeEffect(context) {
        backgroundUnrestricted = context.isBackgroundUnrestricted()
        onPauseOrDispose {}
    }

    SettingsScreen(
        uiState = uiState,
        backgroundUnrestricted = backgroundUnrestricted,
        onBack = onBack,
        onCheck = viewModel::check,
        onUpdate = viewModel::update,
        onAllowInstall = {
            installPermission.launch(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
            )
        },
        // The app's page in phone settings is the way to its "Battery" item.
        onOpenBackground = {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
            )
        }
    )
}

private fun Context.isBackgroundUnrestricted(): Boolean =
    getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

// Stateless: previewed.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    uiState: SettingsUiState,
    backgroundUnrestricted: Boolean,
    onBack: () -> Unit,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onAllowInstall: () -> Unit,
    onOpenBackground: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = { NeoBackButton(onClick = onBack) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            UpdateCard(
                versionName = uiState.versionName,
                update = uiState.update,
                needsInstallPermission = uiState.needsInstallPermission,
                onCheck = onCheck,
                onUpdate = onUpdate,
                onAllowInstall = onAllowInstall
            )
            BackgroundRow(unrestricted = backgroundUnrestricted, onClick = onOpenBackground)
        }
    }
}

@Composable
private fun BackgroundRow(unrestricted: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stringResource(R.string.settings_background_row), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(
                    if (unrestricted) R.string.settings_background_unrestricted else R.string.settings_background_restricted
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun UpdateCard(
    versionName: String,
    update: UpdateUi,
    needsInstallPermission: Boolean,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onAllowInstall: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.settings_update_heading), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.settings_version, versionName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(update.statusText(), style = MaterialTheme.typography.bodyLarge)

            if (update is UpdateUi.Available && update.notes.isNotBlank()) {
                Text(
                    update.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (update is UpdateUi.Downloading) {
                val percent = update.percent
                if (percent == null) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
                }
            }
            if (update is UpdateUi.Checking || update is UpdateUi.Installing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            UpdateActions(
                update = update,
                needsInstallPermission = needsInstallPermission,
                onCheck = onCheck,
                onUpdate = onUpdate,
                onAllowInstall = onAllowInstall
            )
        }
    }
}

@Composable
private fun UpdateActions(
    update: UpdateUi,
    needsInstallPermission: Boolean,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onAllowInstall: () -> Unit,
    modifier: Modifier = Modifier
) {
    // While a check or a download is running there is nothing to press.
    if (update is UpdateUi.Checking || update is UpdateUi.Downloading) return
    if (update is UpdateUi.Installing) {
        // The only way out when the system never shows its window or never answers.
        OutlinedButton(onClick = onUpdate, modifier = modifier) { Text(stringResource(R.string.settings_action_retry)) }
        return
    }

    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            needsInstallPermission ->
                Button(onClick = onAllowInstall) { Text(stringResource(R.string.settings_action_allow_install)) }

            update is UpdateUi.Available ->
                Button(onClick = onUpdate) { Text(stringResource(R.string.settings_action_update)) }

            update is UpdateUi.Failed && update.canRetry ->
                Button(onClick = onUpdate) { Text(stringResource(R.string.settings_action_retry)) }
        }
        OutlinedButton(onClick = onCheck) { Text(stringResource(R.string.settings_action_check)) }
    }
}

@Composable
private fun UpdateUi.statusText(): String = when (this) {
    UpdateUi.Idle -> stringResource(R.string.settings_update_idle)

    UpdateUi.Checking -> stringResource(R.string.settings_update_checking)

    UpdateUi.UpToDate -> stringResource(R.string.settings_update_up_to_date)

    is UpdateUi.Available -> stringResource(R.string.settings_update_available, versionName)

    is UpdateUi.Downloading ->
        percent?.let { stringResource(R.string.settings_update_downloading_percent, it) }
            ?: stringResource(R.string.settings_update_downloading)

    UpdateUi.Installing -> stringResource(R.string.settings_update_installing)

    is UpdateUi.Failed -> stringResource(reason.messageRes())
}

@StringRes
private fun UpdateFailure.messageRes(): Int = when (this) {
    UpdateFailure.NotConfigured -> R.string.settings_failure_not_configured
    UpdateFailure.Network -> R.string.settings_failure_network
    UpdateFailure.BadManifest -> R.string.settings_failure_bad_manifest
    UpdateFailure.ChecksumMismatch -> R.string.settings_failure_checksum
    UpdateFailure.PlayProtectTimeout -> R.string.settings_failure_play_protect
    UpdateFailure.NeedsInstallPermission -> R.string.settings_failure_install_permission
    UpdateFailure.Rejected -> R.string.settings_failure_rejected
    UpdateFailure.Unknown -> R.string.settings_failure_unknown
}

private class SettingsStatePreviews : PreviewParameterProvider<SettingsUiState> {
    private fun state(update: UpdateUi, needsPermission: Boolean = false) =
        SettingsUiState("0.1.0", update, needsPermission)

    override val values = sequenceOf(
        state(UpdateUi.Idle),
        state(UpdateUi.Checking),
        state(UpdateUi.UpToDate),
        state(UpdateUi.Available("0.1.1", "Віджет світла")),
        state(UpdateUi.Downloading(40)),
        state(UpdateUi.Installing),
        state(UpdateUi.Failed(UpdateFailure.PlayProtectTimeout, canRetry = true)),
        state(UpdateUi.Failed(UpdateFailure.NeedsInstallPermission, canRetry = true), needsPermission = true),
        state(UpdateUi.Failed(UpdateFailure.NotConfigured, canRetry = false))
    )
}

@PreviewLightDark
@Composable
private fun SettingsScreenPreview(@PreviewParameter(SettingsStatePreviews::class) uiState: SettingsUiState) {
    NeoTheme {
        SettingsScreen(
            uiState = uiState,
            backgroundUnrestricted = true,
            onBack = {},
            onCheck = {},
            onUpdate = {},
            onAllowInstall = {},
            onOpenBackground = {}
        )
    }
}

@PreviewLightDark
@Composable
private fun BackgroundRowPreview(@PreviewParameter(BackgroundPreviews::class) unrestricted: Boolean) {
    NeoTheme {
        BackgroundRow(unrestricted = unrestricted, onClick = {})
    }
}

private class BackgroundPreviews : PreviewParameterProvider<Boolean> {
    override val values = sequenceOf(true, false)
}
