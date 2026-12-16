package dev.neo.features.power.ui

import android.appwidget.AppWidgetManager
import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.neo.core.ui.NeoBackButton
import dev.neo.core.ui.NeoStateColors
import dev.neo.core.ui.NeoTheme
import dev.neo.core.ui.StatePalette
import dev.neo.features.power.R
import dev.neo.features.power.model.Countdown
import dev.neo.features.power.model.PowerKind
import dev.neo.features.power.model.Stale
import dev.neo.features.power.model.StripSegment
import dev.neo.features.power.widget.PowerWidgetReceiver
import dev.neo.features.power.widget.statusLineRes

// Stateful: collects state and owns the system requests. Called from the entry function only.
@Composable
internal fun PowerScreen(onBack: () -> Unit, viewModel: PowerViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val widgetManager = AppWidgetManager.getInstance(context)
    // Picking a group is a state of this screen, not a destination, so Back returns to the section.
    var pickingGroup by rememberSaveable { mutableStateOf(false) }

    // The switch turns on only after the owner allows notifications; a refusal leaves it off.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.setLockScreenStatus(true)
    }

    BackHandler(enabled = pickingGroup) { pickingGroup = false }

    if (pickingGroup) {
        GroupPickerScreen(
            selected = (uiState as? PowerUiState.Content)?.group,
            onGroupSelected = { group ->
                viewModel.selectGroup(group)
                pickingGroup = false
            },
            onBack = { pickingGroup = false }
        )
    } else {
        PowerScreen(
            uiState = uiState,
            canPinWidget = widgetManager.isRequestPinAppWidgetSupported,
            onBack = onBack,
            onRetry = viewModel::refresh,
            onPickGroup = { pickingGroup = true },
            onAddWidget = {
                widgetManager.requestPinAppWidget(ComponentName(context, PowerWidgetReceiver::class.java), null, null)
            },
            onLockScreenStatusChange = { enabled ->
                val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
                when {
                    !enabled -> viewModel.setLockScreenStatus(false)
                    allowed -> viewModel.setLockScreenStatus(true)
                    else -> notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        )
    }
}

// Stateless: previewed.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PowerScreen(
    uiState: PowerUiState,
    canPinWidget: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPickGroup: () -> Unit,
    onAddWidget: () -> Unit,
    onLockScreenStatusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.power_title)) },
                navigationIcon = { NeoBackButton(onClick = onBack) }
            )
        }
    ) { innerPadding ->
        when (uiState) {
            PowerUiState.Loading -> Box(Modifier.fillMaxSize().padding(innerPadding))
            PowerUiState.NoGroup -> Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                StatusCard(
                    palette = NeoStateColors.Neutral,
                    title = stringResource(R.string.power_no_group_title),
                    line = stringResource(R.string.power_no_group_text)
                )
                Button(onClick = onPickGroup, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.power_no_group_action))
                }
            }
            is PowerUiState.Content -> ContentBody(
                state = uiState,
                canPinWidget = canPinWidget,
                onRetry = onRetry,
                onPickGroup = onPickGroup,
                onAddWidget = onAddWidget,
                onLockScreenStatusChange = onLockScreenStatusChange,
                modifier = Modifier.fillMaxSize().padding(innerPadding)
            )
        }
    }
}

@Composable
private fun ContentBody(
    state: PowerUiState.Content,
    canPinWidget: Boolean,
    onRetry: () -> Unit,
    onPickGroup: () -> Unit,
    onAddWidget: () -> Unit,
    onLockScreenStatusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        StateCard(state)
        if (state.kind == PowerKind.LoadFailed) {
            Text(
                text = stringResource(R.string.power_load_failed_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onRetry, enabled = !state.isRefreshing, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.power_action_retry))
            }
        }

        val todayOutages = state.today.outages
        if (todayOutages != null) {
            SectionHeading(stringResource(R.string.power_today, state.today.title))
            SectionCard {
                DayStrip(
                    segments = state.today.strip,
                    nowMinute = state.today.nowMinute,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                )
                OutageList(todayOutages, showNotes = true)
            }
        }
        if (todayOutages != null || state.tomorrow.outages != null) {
            SectionHeading(stringResource(R.string.power_tomorrow, state.tomorrow.title))
            SectionCard {
                val tomorrowOutages = state.tomorrow.outages
                if (tomorrowOutages == null) {
                    PlainRow(stringResource(R.string.power_tomorrow_missing))
                } else {
                    OutageList(tomorrowOutages, showNotes = false)
                }
            }
        }

        SectionHeading(stringResource(R.string.power_settings_heading))
        SectionCard {
            SettingRow(stringResource(R.string.power_group_row), state.group, onPickGroup)
            if (canPinWidget) {
                SettingRow(
                    stringResource(R.string.power_widget_row),
                    stringResource(R.string.power_widget_row_action),
                    onAddWidget
                )
            }
            SwitchRow(
                title = stringResource(R.string.power_lock_row),
                checked = state.lockScreenStatus,
                onCheckedChange = onLockScreenStatusChange
            )
        }
        if (state.lockScreenStatus) {
            Text(
                text = stringResource(R.string.power_lock_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        val footer = when {
            state.asOf != null -> stringResource(R.string.power_footer, state.asOf)
            todayOutages != null -> stringResource(R.string.power_footer_plain)
            else -> null
        }
        if (footer != null) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
            )
        }
    }
}

@Composable
private fun StateCard(state: PowerUiState.Content) {
    val untilTime = state.untilTime.orEmpty()
    val line = statusLineRes(state.kind, state.untilTomorrow)?.let { stringResource(it, untilTime) }
    when (state.kind) {
        PowerKind.OnUntil, PowerKind.OffUntil, PowerKind.OffAtLeastUntil -> {
            val on = state.kind == PowerKind.OnUntil
            StatusCard(
                palette = if (on) NeoStateColors.Bright else NeoStateColors.Dark,
                label = stringResource(if (on) R.string.power_label_on else R.string.power_label_off),
                countdown = state.countdown?.let { countdownText(it) },
                line = line,
                stale = state.stale
            )
        }
        PowerKind.OnNoOutagesToday, PowerKind.OnNothingPlanned -> StatusCard(
            palette = NeoStateColors.Bright,
            title = stringResource(R.string.power_label_on),
            line = line,
            stale = state.stale
        )
        PowerKind.NotLoaded -> StatusCard(NeoStateColors.Neutral, title = stringResource(R.string.power_loading))
        PowerKind.LoadFailed -> StatusCard(
            NeoStateColors.Neutral,
            title = stringResource(R.string.power_load_failed_title),
            line = stringResource(R.string.power_load_failed_text)
        )
        PowerKind.Unreadable -> StatusCard(NeoStateColors.Neutral, title = stringResource(R.string.power_unreadable))
        PowerKind.NoSchedule -> StatusCard(NeoStateColors.Neutral, title = stringResource(R.string.power_no_schedule))
        // Content is never built for NoGroup; the grey card is the harmless fallback.
        PowerKind.NoGroup -> StatusCard(NeoStateColors.Neutral, title = stringResource(R.string.power_no_group_title))
    }
}

@Composable
private fun countdownText(countdown: Countdown): String = when {
    countdown.hours == 0 -> stringResource(R.string.power_countdown_minutes, countdown.minutes)
    countdown.minutes == 0 -> stringResource(R.string.power_countdown_hours, countdown.hours)
    else -> stringResource(R.string.power_countdown_hours_minutes, countdown.hours, countdown.minutes)
}

/** One card for every state. A countdown card has [label] and [countdown]; the others have a [title] instead. */
@Composable
private fun StatusCard(
    palette: StatePalette,
    modifier: Modifier = Modifier,
    label: String? = null,
    countdown: String? = null,
    title: String? = null,
    line: String? = null,
    stale: Stale? = null
) {
    Column(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(palette.background).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (label != null) CardText(label, 14.sp, palette.content)
        if (countdown != null) CardText(countdown, 44.sp, palette.content)
        if (title != null) CardText(title, 28.sp, palette.content)
        if (line != null) CardText(line, 16.sp, palette.contentSecondary, FontWeight.Normal)
        if (stale != null) CardText(staleText(stale), 14.sp, palette.contentSecondary, FontWeight.Normal)
    }
}

@Composable
private fun CardText(text: String, size: androidx.compose.ui.unit.TextUnit, color: Color, weight: FontWeight = FontWeight.Medium) {
    Text(text = text, fontSize = size, fontWeight = weight, color = color)
}

@Composable
private fun staleText(stale: Stale): String = when {
    stale.time == null -> stringResource(R.string.power_stale_unknown)
    stale.date == null -> stringResource(R.string.power_stale, stale.time)
    else -> stringResource(R.string.power_stale_date, stale.time, stale.date)
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
    ) { content() }
}

@Composable
private fun OutageList(outages: List<OutageUi>, showNotes: Boolean) {
    if (outages.isEmpty()) {
        PlainRow(stringResource(R.string.power_no_outages))
        return
    }
    for (outage in outages) {
        val past = showNotes && outage.note == OutageNote.Past
        val color = if (past) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.power_outage_range, outage.from, outage.to),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = color
            )
            val note = when {
                !showNotes -> null
                outage.note == OutageNote.Past -> R.string.power_outage_past
                outage.note == OutageNote.Now -> R.string.power_outage_now
                else -> null
            }
            if (note != null) Text(text = stringResource(note), fontSize = 14.sp, color = color)
        }
    }
}

@Composable
private fun PlainRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = text, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = title, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
        Text(text = value, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = title, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        // The row handles the tap, so the switch itself is display-only.
        Switch(checked = checked, onCheckedChange = null)
    }
}

private val previewStrip = listOf(
    StripSegment(0, 480, powerOn = true),
    StripSegment(480, 720, powerOn = false),
    StripSegment(720, 1440, powerOn = true)
)

private fun previewContent(
    kind: PowerKind,
    stale: Stale? = null,
    withSchedule: Boolean = false,
    countdown: Countdown? = Countdown(3, 43)
) = PowerUiState.Content(
    group = "3.1",
    kind = kind,
    countdown = countdown,
    untilTime = "16:00",
    untilTomorrow = false,
    stale = stale,
    today = DayUi(
        title = "16 грудня",
        outages = if (withSchedule) {
            listOf(OutageUi("00:00", "04:00", OutageNote.Past), OutageUi("12:00", "16:00", OutageNote.Now))
        } else {
            null
        },
        strip = if (withSchedule) previewStrip else emptyList(),
        nowMinute = if (withSchedule) 750 else null
    ),
    tomorrow = DayUi(
        title = "17 грудня",
        outages = if (withSchedule) listOf(OutageUi("08:00", "12:00", OutageNote.None)) else null,
        strip = emptyList(),
        nowMinute = null
    ),
    asOf = if (withSchedule) "11:40" else null,
    isRefreshing = false,
    lockScreenStatus = false
)

@Composable
private fun PreviewScreen(state: PowerUiState) {
    NeoTheme {
        PowerScreen(
            uiState = state,
            canPinWidget = true,
            onBack = {},
            onRetry = {},
            onPickGroup = {},
            onAddWidget = {},
            onLockScreenStatusChange = {}
        )
    }
}

@PreviewLightDark
@Composable
private fun NoGroupPreview() = PreviewScreen(PowerUiState.NoGroup)

@PreviewLightDark
@Composable
private fun NotLoadedPreview() = PreviewScreen(previewContent(PowerKind.NotLoaded, countdown = null))

@PreviewLightDark
@Composable
private fun LoadFailedPreview() = PreviewScreen(previewContent(PowerKind.LoadFailed, countdown = null))

@PreviewLightDark
@Composable
private fun UnreadablePreview() = PreviewScreen(previewContent(PowerKind.Unreadable, countdown = null))

@PreviewLightDark
@Composable
private fun NoSchedulePreview() = PreviewScreen(previewContent(PowerKind.NoSchedule, countdown = null))

@PreviewLightDark
@Composable
private fun OnUntilPreview() = PreviewScreen(previewContent(PowerKind.OnUntil, withSchedule = true))

@PreviewLightDark
@Composable
private fun OnNoOutagesTodayPreview() =
    PreviewScreen(previewContent(PowerKind.OnNoOutagesToday, withSchedule = true, countdown = null))

@PreviewLightDark
@Composable
private fun OffUntilStalePreview() =
    PreviewScreen(previewContent(PowerKind.OffUntil, stale = Stale("09:15", null), withSchedule = true))

@PreviewLightDark
@Composable
private fun OffAtLeastUntilPreview() = PreviewScreen(previewContent(PowerKind.OffAtLeastUntil, withSchedule = true))
