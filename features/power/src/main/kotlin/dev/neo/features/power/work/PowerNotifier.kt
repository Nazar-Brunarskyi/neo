package dev.neo.features.power.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.neo.features.power.R
import dev.neo.features.power.data.PowerRepository
import dev.neo.features.power.model.powerStatus
import dev.neo.features.power.widget.Phrase
import dev.neo.features.power.widget.PowerWidgetModel
import dev.neo.features.power.widget.WidgetTone
import dev.neo.features.power.widget.powerWidgetModel
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** What the status notification says; [timerTo] null means there is nothing to count down to. */
internal data class PowerNotice(val title: Phrase, val text: Phrase?, val timerTo: Instant?)

/** Null when the switch is off or the state is grey: a countdown to nothing is worse than no notification. */
internal fun powerNotice(enabled: Boolean, model: PowerWidgetModel): PowerNotice? {
    if (!enabled || model.tone == WidgetTone.Neutral) return null
    val title = model.label ?: return null
    return PowerNotice(title, model.longLine, model.timerTo)
}

internal interface PowerNotifier {
    fun createChannels()

    /** Shows, updates or removes the status notification to match the stored switch and schedule. */
    suspend fun sync()
}

internal class DefaultPowerNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: PowerRepository,
    private val clock: Clock
) : PowerNotifier {

    override fun createChannels() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.power_channel_status),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.power_channel_status_description)
            // The notification is a status, not an alert: it must never make a sound.
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
    }

    override suspend fun sync() {
        val data = repository.observePower().first()
        val notice = powerNotice(data.lockScreenStatus, powerWidgetModel(powerStatus(data, clock.instant())))
        val manager = NotificationManagerCompat.from(context)
        if (notice == null || !manager.areNotificationsEnabled()) {
            manager.cancel(TAG, NOTIFICATION_ID)
            return
        }
        try {
            manager.notify(TAG, NOTIFICATION_ID, build(notice))
        } catch (e: SecurityException) { // permission revoked between the check and the call
            Log.w(LOG_TAG, "Status notification not shown: permission was revoked", e)
        }
    }

    private fun build(notice: PowerNotice): android.app.Notification {
        val title = resolve(notice.title)
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(Intent.ACTION_VIEW, POWER_LINK.toUri()).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.power_ic_bulb)
            .setContentTitle(title)
            .setContentText(notice.text?.let(::resolve))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setRequestPromotedOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(open)
        val timerTo = notice.timerTo
        if (timerTo != null) {
            builder.setWhen(timerTo.toEpochMilli())
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        } else {
            builder.setShowWhen(false).setShortCriticalText(title)
        }
        return builder.build()
    }

    private fun resolve(phrase: Phrase): String = context.getString(phrase.id, *phrase.args.toTypedArray())

    private companion object {
        const val CHANNEL_ID = "power_status"
        const val TAG = "power"
        const val NOTIFICATION_ID = 1
        const val POWER_LINK = "neo://power"
        const val LOG_TAG = "PowerNotifier"
    }
}
