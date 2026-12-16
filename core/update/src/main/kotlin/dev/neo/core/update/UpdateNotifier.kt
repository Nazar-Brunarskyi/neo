package dev.neo.core.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Shows and removes the "a new version is ready" notification. */
internal class UpdateNotifier @Inject constructor(@ApplicationContext private val context: Context) : UpdateAnnouncer {

    fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.update_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        )
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
    }

    override fun announce(update: AvailableUpdate): Boolean {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        // The second check covers notifications switched off for the app in system settings.
        if (!granted || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return false

        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(Intent.ACTION_VIEW, SETTINGS_LINK.toUri()).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.update_ic_notification)
            .setContentTitle(context.getString(R.string.update_notification_title))
            .setContentText(context.getString(R.string.update_notification_text, update.versionName))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        NotificationManagerCompat.from(context).notify(TAG, NOTIFICATION_ID, notification)
        return true
    }

    override fun withdraw() {
        NotificationManagerCompat.from(context).cancel(TAG, NOTIFICATION_ID)
    }

    private companion object {
        const val CHANNEL_ID = "update"
        const val TAG = "update"
        const val NOTIFICATION_ID = 1
        const val SETTINGS_LINK = "neo://settings"
    }
}
