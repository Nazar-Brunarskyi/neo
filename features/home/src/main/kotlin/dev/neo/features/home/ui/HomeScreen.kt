package dev.neo.features.home.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.neo.core.ui.NeoTheme
import dev.neo.core.update.UpdateFailure
import dev.neo.features.home.R

// Stateful: collects state and owns the system requests. Called from the entry function only.
@Composable
internal fun HomeScreen(viewModel: HomeViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Android has no result for this settings page; the install is simply tried again on return.
    val installPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.update()
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    // Without this permission the "new version" notification never appears. Android shows the
    // question at most twice, so asking on every open is safe.
    LaunchedEffect(context, notificationPermission) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    HomeScreen(
        uiState = uiState,
        onCheck = viewModel::check,
        onUpdate = viewModel::update,
        onAllowInstall = {
            installPermission.launch(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
            )
        }
    )
}

// Stateless: previewed.
@Composable
internal fun HomeScreen(
    uiState: HomeUiState,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onAllowInstall: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(modifier = modifier) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(stringResource(R.string.home_title), style = MaterialTheme.typography.displaySmall)
            Text(
                stringResource(R.string.home_version, uiState.versionName),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (uiState.updatedFrom != null) {
                UpdatedCard(from = uiState.updatedFrom, to = uiState.versionName)
            }
            UpdateCard(
                update = uiState.update,
                needsInstallPermission = uiState.needsInstallPermission,
                onCheck = onCheck,
                onUpdate = onUpdate,
                onAllowInstall = onAllowInstall
            )
        }
    }
}

@Composable
private fun UpdatedCard(from: String, to: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
    ) {
        Text(
            stringResource(R.string.home_updated_from, from, to),
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onTertiaryContainer
        )
    }
}

@Composable
private fun UpdateCard(
    update: UpdateUi,
    needsInstallPermission: Boolean,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onAllowInstall: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.home_update_heading), style = MaterialTheme.typography.titleMedium)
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
        OutlinedButton(onClick = onUpdate, modifier = modifier) { Text(stringResource(R.string.home_action_retry)) }
        return
    }

    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            needsInstallPermission ->
                Button(onClick = onAllowInstall) { Text(stringResource(R.string.home_action_allow_install)) }

            update is UpdateUi.Available ->
                Button(onClick = onUpdate) { Text(stringResource(R.string.home_action_update)) }

            update is UpdateUi.Failed && update.canRetry ->
                Button(onClick = onUpdate) { Text(stringResource(R.string.home_action_retry)) }
        }
        OutlinedButton(onClick = onCheck) { Text(stringResource(R.string.home_action_check)) }
    }
}

@Composable
private fun UpdateUi.statusText(): String = when (this) {
    UpdateUi.Idle -> stringResource(R.string.home_update_idle)

    UpdateUi.Checking -> stringResource(R.string.home_update_checking)

    UpdateUi.UpToDate -> stringResource(R.string.home_update_up_to_date)

    is UpdateUi.Available -> stringResource(R.string.home_update_available, versionName)

    is UpdateUi.Downloading ->
        percent?.let { stringResource(R.string.home_update_downloading_percent, it) }
            ?: stringResource(R.string.home_update_downloading)

    UpdateUi.Installing -> stringResource(R.string.home_update_installing)

    is UpdateUi.Failed -> stringResource(reason.messageRes())
}

@StringRes
private fun UpdateFailure.messageRes(): Int = when (this) {
    UpdateFailure.NotConfigured -> R.string.home_failure_not_configured
    UpdateFailure.Network -> R.string.home_failure_network
    UpdateFailure.BadManifest -> R.string.home_failure_bad_manifest
    UpdateFailure.ChecksumMismatch -> R.string.home_failure_checksum
    UpdateFailure.PlayProtectTimeout -> R.string.home_failure_play_protect
    UpdateFailure.NeedsInstallPermission -> R.string.home_failure_install_permission
    UpdateFailure.Rejected -> R.string.home_failure_rejected
    UpdateFailure.Unknown -> R.string.home_failure_unknown
}

private class HomeStatePreviews : PreviewParameterProvider<HomeUiState> {
    private fun state(update: UpdateUi, updatedFrom: String? = null, needsPermission: Boolean = false) =
        HomeUiState("0.1.0", update, updatedFrom, needsPermission)

    override val values = sequenceOf(
        state(UpdateUi.Idle),
        state(UpdateUi.Checking),
        state(UpdateUi.UpToDate, updatedFrom = "0.0.9"),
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
private fun HomeScreenPreview(@PreviewParameter(HomeStatePreviews::class) uiState: HomeUiState) {
    NeoTheme {
        HomeScreen(uiState = uiState, onCheck = {}, onUpdate = {}, onAllowInstall = {})
    }
}
