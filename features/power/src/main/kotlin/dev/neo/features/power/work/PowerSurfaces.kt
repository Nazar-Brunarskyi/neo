package dev.neo.features.power.work

import android.content.Context
import androidx.glance.appwidget.updateAll
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.neo.features.power.widget.PowerWidget
import javax.inject.Inject

/** Everything outside the screen that shows this feature: the widget and the alarm for the next boundary. */
internal interface PowerSurfaces {
    suspend fun sync()
}

internal class DefaultPowerSurfaces @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alarm: PowerBoundaryAlarm
) : PowerSurfaces {

    override suspend fun sync() {
        PowerWidget().updateAll(context)
        alarm.scheduleNext()
    }
}
