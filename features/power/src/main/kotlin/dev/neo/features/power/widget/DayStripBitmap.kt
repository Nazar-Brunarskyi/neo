package dev.neo.features.power.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.neo.core.ui.TrackColors
import dev.neo.features.power.model.StripBar

/**
 * Draws the day strip and the "now" marker. Glance has no Canvas, so the widget shows this as an image.
 * Sizes follow [barHeightPx], which is 12dp: the marker is a quarter of it wide (3dp), its outline a twelfth (1dp).
 */
internal fun renderDayStrip(
    bars: List<StripBar>,
    nowX: Float?,
    widthPx: Int,
    heightPx: Int,
    barHeightPx: Float,
    track: TrackColors,
    marker: Color,
    outline: Color
): Bitmap {
    val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val top = (heightPx - barHeightPx) / 2
    val strip = RectF(0f, top, widthPx.toFloat(), top + barHeightPx)

    canvas.save()
    // Clipping the whole strip rounds only its two outer ends; the gaps between segments stay square.
    canvas.clipPath(Path().apply { addRoundRect(strip, barHeightPx / 2, barHeightPx / 2, Path.Direction.CW) })
    for (bar in bars) {
        // A segment narrower than the gap comes out inverted.
        if (bar.right <= bar.left) continue
        paint.color = (if (bar.powerOn) track.on else track.off).toArgb()
        canvas.drawRect(bar.left, top, bar.right, top + barHeightPx, paint)
    }
    canvas.restore()

    if (nowX != null) {
        val markerWidth = barHeightPx / 4
        val outlineWidth = barHeightPx / 12
        val x = nowX.coerceIn(markerWidth / 2 + outlineWidth, widthPx - markerWidth / 2 - outlineWidth)
        paint.color = outline.toArgb()
        canvas.drawRect(x - markerWidth / 2 - outlineWidth, 0f, x + markerWidth / 2 + outlineWidth, heightPx.toFloat(), paint)
        paint.color = marker.toArgb()
        canvas.drawRect(x - markerWidth / 2, 0f, x + markerWidth / 2, heightPx.toFloat(), paint)
    }
    return bitmap
}
