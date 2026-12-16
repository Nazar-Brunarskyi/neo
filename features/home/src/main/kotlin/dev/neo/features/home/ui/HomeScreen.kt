package dev.neo.features.home.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.neo.core.ui.NeoTheme
import dev.neo.features.home.R
import dev.neo.features.home.navigation.HomeSection

// Stateful: collects state and owns the system request. Called from the entry function only.
@Composable
internal fun HomeScreen(
    sections: List<HomeSection>,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    // Without this permission the "new version" notification never appears. Android shows the
    // question at most twice, so asking on every open is safe.
    LaunchedEffect(context, notificationPermission) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    HomeScreen(uiState = uiState, sections = sections, onOpenSettings = onOpenSettings)
}

// Stateless: previewed.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(
    uiState: HomeUiState,
    sections: List<HomeSection>,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.home_title)) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            painter = painterResource(R.drawable.home_ic_settings),
                            contentDescription = stringResource(R.string.home_open_settings)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (uiState.availableVersion != null) {
                item(key = "update-banner") {
                    UpdateBanner(version = uiState.availableVersion, onClick = onOpenSettings)
                }
            }
            if (uiState.updatedFrom != null) {
                item(key = "updated-from") {
                    UpdatedCard(from = uiState.updatedFrom, to = uiState.versionName)
                }
            }
            items(sections, key = { it.id }) { section ->
                SectionRow(section = section)
            }
        }
    }
}

@Composable
private fun UpdateBanner(version: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Text(
            stringResource(R.string.home_update_banner, version),
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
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
private fun SectionRow(section: HomeSection, modifier: Modifier = Modifier) {
    Card(
        onClick = section.onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(section.title, fontSize = 16.sp)
            Icon(painter = painterResource(R.drawable.home_ic_chevron), contentDescription = null)
        }
    }
}

private class HomeStatePreviews : PreviewParameterProvider<HomeUiState> {
    override val values = sequenceOf(
        HomeUiState("0.1.0", updatedFrom = null, availableVersion = null),
        HomeUiState("0.1.0", updatedFrom = null, availableVersion = "0.2.1"),
        HomeUiState("0.1.0", updatedFrom = "0.0.9", availableVersion = null)
    )
}

@PreviewLightDark
@Composable
private fun HomeScreenPreview(@PreviewParameter(HomeStatePreviews::class) uiState: HomeUiState) {
    NeoTheme {
        HomeScreen(
            uiState = uiState,
            sections = listOf(HomeSection(id = "power", title = "Світло", onClick = {})),
            onOpenSettings = {}
        )
    }
}
