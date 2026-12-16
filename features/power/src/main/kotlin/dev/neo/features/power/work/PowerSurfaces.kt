package dev.neo.features.power.work

import android.content.Context
import androidx.glance.appwidget.updateAll
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.neo.features.power.widget.PowerRedrawSignal
import dev.neo.features.power.widget.PowerWidget
import javax.inject.Inject

/** Everything outside the screen that shows this feature: the widget, the status notification and the alarm for the next boundary. */
internal interface PowerSurfaces {
    suspend fun sync()
}

internal class DefaultPowerSurfaces @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alarm: PowerBoundaryAlarm,
    private val notifier: PowerNotifier,
    private val redrawSignal: PowerRedrawSignal
) : PowerSurfaces {

    override suspend fun sync() {
        // A live session ignores updateAll() for its clock, so it needs the signal; updateAll() is
        // still needed to start a session when none is alive.
        redrawSignal.bump()
        try {
            PowerWidget().updateAll(context)
            notifier.sync()
        } finally {
            // A widget or notification that fails must not also cost the next boundary's alarm.
            alarm.scheduleNext()
        }
    }
}
