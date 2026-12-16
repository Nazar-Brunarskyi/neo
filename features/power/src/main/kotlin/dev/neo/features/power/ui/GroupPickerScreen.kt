package dev.neo.features.power.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.neo.core.ui.NeoBackButton
import dev.neo.core.ui.NeoTheme
import dev.neo.features.power.R
import dev.neo.features.power.model.POWER_GROUPS

private const val COLUMNS = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GroupPickerScreen(
    selected: String?,
    onGroupSelected: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.power_group_row)) },
                navigationIcon = { NeoBackButton(onClick = onBack) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.power_group_picker_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (row in POWER_GROUPS.chunked(COLUMNS)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (group in row) {
                            GroupButton(
                                group = group,
                                isSelected = group == selected,
                                onClick = { onGroupSelected(group) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupButton(group: String, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val container = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val content = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(16.dp),
        color = container,
        contentColor = content
    ) {
        Box(contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = group, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                if (isSelected) {
                    // The text already names the group, so the tick is decorative.
                    Icon(painter = painterResource(R.drawable.power_ic_check), contentDescription = null, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun GroupPickerScreenPreview() {
    NeoTheme { GroupPickerScreen(selected = "3.1", onGroupSelected = {}, onBack = {}) }
}
