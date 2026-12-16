package dev.neo.features.power.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.util.Log
import android.widget.RemoteViews
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import dagger.hilt.android.EntryPointAccessors
import dev.neo.features.power.R
import dev.neo.features.power.model.nextRedrawAfter
import java.time.Duration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** Shows how long the power stays on or off. Tapping it opens the power screen. */
internal class PowerWidget : GlanceAppWidget() {
    // One phone: compose for the actual size, read it with LocalSize.current.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val deps = EntryPointAccessors.fromApplication(context, PowerWidgetEntryPoint::class.java)
        val repository = deps.powerRepository()
        val clock = deps.clock()
        val redrawSignal = deps.redrawSignal()
        // Read once before provideContent: the widget never flashes "loading" over known data.
        val initial = repository.observePower().first()

        provideContent {
            // Keep observing: update() does not restart a live session, so a single read goes stale.
            val data by repository.observePower().collectAsState(initial)
            // update() does not move "now" in a live session, and delay() below stands still while the
            // phone sleeps; sync() bumps this so a boundary alarm after a sleep still restarts the block.
            val tick by redrawSignal.generation.collectAsState()
            // Time is state too: a plain clock.instant() would keep the old status after a boundary.
            // The block sets "now" at its top, so every restart (new data or a tick) reads the clock again.
            val now by produceState(clock.instant(), data, tick) {
                value = clock.instant()
                while (true) {
                    val next = nextRedrawAfter(data, value) ?: break
                    delay(Duration.between(clock.instant(), next).toMillis().coerceAtLeast(0) + 1)
                    value = clock.instant()
                }
            }
            PowerWidgetContent(data, now, clock)
        }
    }

    override fun onCompositionError(context: Context, glanceId: GlanceId, appWidgetId: Int, throwable: Throwable) {
        Log.e(TAG, "Power widget could not be drawn", throwable)
        val fallback = RemoteViews(context.packageName, R.layout.power_widget_error)
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    private companion object {
        const val TAG = "NeoPowerWidget"
    }
}
