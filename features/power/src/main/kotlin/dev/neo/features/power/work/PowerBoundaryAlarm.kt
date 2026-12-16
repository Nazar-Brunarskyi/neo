package dev.neo.features.power.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.neo.features.power.data.PowerRepository
import dev.neo.features.power.model.nextRedrawAfter
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** One alarm, set for the nearest moment the widget must change without new data. */
internal class PowerBoundaryAlarm @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: PowerRepository,
    private val clock: Clock
) {
    suspend fun scheduleNext() {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, PowerBoundaryReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val next = nextRedrawAfter(repository.observePower().first(), clock.instant())
        when {
            next == null -> alarms.cancel(intent)
            alarms.canScheduleExactAlarms() ->
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), intent)
            // Late is better than never: the widget computes its state itself, the alarm only speeds up the redraw.
            else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), intent)
        }
    }
}
