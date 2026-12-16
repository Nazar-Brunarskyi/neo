package dev.neo.features.power.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import dev.neo.core.ui.NeoStateColors
import dev.neo.features.power.model.StripSegment
import dev.neo.features.power.model.stripBars

private const val MINUTES_IN_DAY = 1440f

/** The whole day as one bar: yellow while power is on, dark while it is off, a red mark at "now". */
@Composable
internal fun DayStrip(segments: List<StripSegment>, nowMinute: Int?, modifier: Modifier = Modifier) {
    val cardColor = MaterialTheme.colorScheme.surfaceContainer
    Canvas(modifier = modifier.fillMaxWidth().height(20.dp)) {
        val barHeight = 14.dp.toPx()
        val barTop = (size.height - barHeight) / 2
        val gap = 2.dp.toPx()
        val tracks = NeoStateColors.TrackOnSurface
        for (bar in stripBars(segments, size.width, gap)) {
            // A segment narrower than the gap would come out inverted.
            val width = bar.right - bar.left
            if (width <= 0f) continue
            drawRoundRect(
                color = if (bar.powerOn) tracks.on else tracks.off,
                topLeft = Offset(bar.left, barTop),
                size = Size(width, barHeight),
                cornerRadius = CornerRadius(minOf(barHeight, width) / 2)
            )
        }
        if (nowMinute != null) {
            val x = nowMinute / MINUTES_IN_DAY * size.width
            val markWidth = 3.dp.toPx()
            val outline = 1.dp.toPx()
            // The outline in the card colour keeps the mark visible over a dark segment.
            drawRoundRect(
                color = cardColor,
                topLeft = Offset(x - markWidth / 2 - outline, 0f),
                size = Size(markWidth + 2 * outline, size.height),
                cornerRadius = CornerRadius(markWidth)
            )
            drawRoundRect(
                color = NeoStateColors.NowMarker,
                topLeft = Offset(x - markWidth / 2, outline),
                size = Size(markWidth, size.height - 2 * outline),
                cornerRadius = CornerRadius(markWidth / 2)
            )
        }
    }
}
