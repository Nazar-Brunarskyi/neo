package dev.neo.features.power.widget

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.wrapContentSize
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.neo.core.ui.NeoStateColors
import dev.neo.core.ui.StatePalette
import dev.neo.core.ui.TrackColors
import dev.neo.core.widget.NeoWidgetScaffold
import dev.neo.features.power.R
import dev.neo.features.power.model.KYIV
import dev.neo.features.power.model.PowerData
import dev.neo.features.power.model.dayStrip
import dev.neo.features.power.model.kyivMinuteOfDay
import dev.neo.features.power.model.outagesOn
import dev.neo.features.power.model.powerStatus
import dev.neo.features.power.model.stripBars
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Set to false to draw the large layout without the day strip, if the bitmap misbehaves on the phone. */
private const val SHOW_DAY_STRIP = true

private const val POWER_LINK = "neo://power"
private const val HORIZONTAL_PADDING_DP = 32
private const val STRIP_HEIGHT_DP = 18
private const val STRIP_BAR_HEIGHT_DP = 12
private const val STRIP_GAP_DP = 2
private const val MAX_STRIP_WIDTH_PX = 1200
private val LARGE_HOUR_LABELS = listOf("0", "6", "12", "18", "24")
private val SQUARE_HOUR_LABELS = listOf("0", "12", "24")

private fun StatePalette.text(sizeSp: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(color = ColorProvider(content), fontSize = sizeSp.sp, fontWeight = weight)

@Composable
internal fun PowerWidgetContent(data: PowerData, now: Instant, clock: Clock) {
    val context = LocalContext.current
    val model = powerWidgetModel(powerStatus(data, now))
    val palette = when (model.tone) {
        WidgetTone.On -> NeoStateColors.Bright
        WidgetTone.Off -> NeoStateColors.Dark
        WidgetTone.Neutral -> NeoStateColors.Neutral
    }
    val openPower = Intent(Intent.ACTION_VIEW, POWER_LINK.toUri()).setPackage(context.packageName)
    val size = LocalSize.current
    val layout = widgetLayout(size.width, size.height, model.tone)

    NeoWidgetScaffold(
        modifier = GlanceModifier.clickable(actionStartActivity(openPower)),
        background = ColorProvider(palette.background)
    ) {
        when (layout) {
            WidgetLayout.Large -> LargeLayout(data, now, clock, model, palette)
            WidgetLayout.Square -> SquareLayout(data, now, clock, model, palette)
            WidgetLayout.Small -> SmallLayout(context, clock, model, palette, narrow = isNarrow(size.width))
        }
    }
}

@Composable
private fun SmallLayout(context: Context, clock: Clock, model: PowerWidgetModel, palette: StatePalette, narrow: Boolean) {
    Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        if (model.timerTo != null) {
            Countdown(context, clock, model.timerTo, palette, sizeSp = 26)
        } else {
            model.title?.let { Text(text = it.resolve(context), style = palette.text(22, FontWeight.Bold), maxLines = 1) }
        }
        (if (narrow) model.squareLine else model.shortLine)?.let {
            Text(
                text = it.resolve(context),
                style = TextStyle(color = ColorProvider(palette.contentSecondary), fontSize = 13.sp),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SquareLayout(data: PowerData, now: Instant, clock: Clock, model: PowerWidgetModel, palette: StatePalette) {
    val context = LocalContext.current
    val secondary = TextStyle(color = ColorProvider(palette.contentSecondary), fontSize = 13.sp)
    Column(modifier = GlanceModifier.fillMaxSize()) {
        if (model.timerTo != null) {
            model.label?.let { Text(text = it.resolve(context), style = palette.text(13, FontWeight.Medium), maxLines = 1) }
            Countdown(context, clock, model.timerTo, palette, sizeSp = 28)
        } else {
            model.title?.let { Text(text = it.resolve(context), style = palette.text(20, FontWeight.Bold), maxLines = 2) }
        }
        model.squareLine?.let { Text(text = it.resolve(context), style = secondary, maxLines = 2) }
        if (SHOW_DAY_STRIP && model.tone != WidgetTone.Neutral) {
            Spacer(modifier = GlanceModifier.defaultWeight())
            DayStrip(data, now, model.tone, palette, SQUARE_HOUR_LABELS)
        }
    }
}

@Composable
private fun LargeLayout(data: PowerData, now: Instant, clock: Clock, model: PowerWidgetModel, palette: StatePalette) {
    val context = LocalContext.current
    val secondary = TextStyle(color = ColorProvider(palette.contentSecondary), fontSize = 14.sp)
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Without a timer the title already says it, so the label would repeat it.
            val label = model.label?.takeIf { model.timerTo != null }
            Text(
                text = label?.resolve(context).orEmpty(),
                style = palette.text(13, FontWeight.Medium),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight()
            )
            data.group?.let {
                Text(
                    text = context.getString(R.string.power_widget_group, it),
                    style = TextStyle(color = ColorProvider(palette.contentSecondary), fontSize = 13.sp),
                    maxLines = 1
                )
            }
        }
        if (model.timerTo != null) {
            Countdown(context, clock, model.timerTo, palette, sizeSp = 34)
        } else {
            model.title?.let { Text(text = it.resolve(context), style = palette.text(28, FontWeight.Bold), maxLines = 1) }
        }
        model.longLine?.let { Text(text = it.resolve(context), style = secondary, maxLines = 1) }
        if (SHOW_DAY_STRIP) {
            Spacer(modifier = GlanceModifier.defaultWeight())
            DayStrip(data, now, model.tone, palette, LARGE_HOUR_LABELS)
        }
    }
}

@Composable
private fun DayStrip(data: PowerData, now: Instant, tone: WidgetTone, palette: StatePalette, hourLabels: List<String>) {
    val context = LocalContext.current
    val today = now.atZone(KYIV).toLocalDate()
    val outages = outagesOn(data, today) ?: return
    val density = context.resources.displayMetrics.density
    val widthPx = ((LocalSize.current.width.value - HORIZONTAL_PADDING_DP) * density).toInt()
        .coerceIn(1, MAX_STRIP_WIDTH_PX)
    val minute = kyivMinuteOfDay(now)
    val track: TrackColors = if (tone == WidgetTone.On) NeoStateColors.TrackOnBright else NeoStateColors.TrackOnDark
    val bitmap = remember(outages, minute, widthPx, tone) {
        renderDayStrip(
            bars = stripBars(dayStrip(outages), widthPx.toFloat(), STRIP_GAP_DP * density),
            nowX = minute / MINUTES_IN_DAY * widthPx,
            widthPx = widthPx,
            heightPx = (STRIP_HEIGHT_DP * density).toInt(),
            barHeightPx = STRIP_BAR_HEIGHT_DP * density,
            track = track,
            marker = NeoStateColors.NowMarker,
            outline = palette.background
        )
    }
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = GlanceModifier.fillMaxWidth().height(STRIP_HEIGHT_DP.dp)
        )
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            hourLabels.forEachIndexed { index, label ->
                if (index > 0) Spacer(modifier = GlanceModifier.defaultWeight())
                Text(
                    text = label,
                    style = TextStyle(color = ColorProvider(palette.contentSecondary), fontSize = 12.sp)
                )
            }
        }
    }
}

private const val MINUTES_IN_DAY = 1440f

@Composable
private fun Countdown(context: Context, clock: Clock, target: Instant, palette: StatePalette, sizeSp: Int) {
    val millisLeft = Duration.between(clock.instant(), target).toMillis().coerceAtLeast(0)
    val views = RemoteViews(context.packageName, R.layout.power_widget_countdown).apply {
        setChronometerCountDown(R.id.power_countdown, true)
        setChronometer(R.id.power_countdown, SystemClock.elapsedRealtime() + millisLeft, null, true)
        // Set in code: GlanceTheme does not reach into XML.
        setTextColor(R.id.power_countdown, palette.content.toArgb())
        setTextViewTextSize(R.id.power_countdown, TypedValue.COMPLEX_UNIT_SP, sizeSp.toFloat())
    }
    // Glance wraps the views in a frame that fills its parent unless a size is given, which pushes
    // everything below the countdown out of the widget.
    AndroidRemoteViews(views, modifier = GlanceModifier.wrapContentSize())
}

private fun Phrase.resolve(context: Context): String = context.getString(id, *args.toTypedArray())
