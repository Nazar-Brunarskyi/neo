package dev.neo.spike

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Log kept in a file, so it survives the process being killed by the update. */
object SpikeLog {
    private val time = DateTimeFormatter.ofPattern("HH:mm:ss")

    private fun file(context: Context) = File(context.filesDir, "spike-log.txt")

    @Synchronized
    fun add(context: Context, message: String) {
        file(context).appendText("${LocalTime.now().format(time)}  $message\n")
    }

    @Synchronized
    fun read(context: Context): List<String> =
        file(context).takeIf { it.exists() }?.readLines()?.asReversed() ?: emptyList()

    @Synchronized
    fun clear(context: Context) {
        file(context).delete()
    }
}

/** Remembers whether Android asked the user to confirm the install, across the update. */
object SpikeState {
    private const val PREFS = "spike"
    private const val KEY_ASKED = "user_action_requested"

    fun setUserActionRequested(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ASKED, value).commit()
    }

    fun wasUserActionRequested(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ASKED, false)
}

/**
 * Notices that the installed version changed. Needed because on the S24 Ultra the system
 * skipped MY_PACKAGE_REPLACED, so the app cannot rely on that broadcast alone.
 */
object UpdateTracker {
    private const val PREFS = "spike"
    private const val KEY_LAST = "last_seen_version"

    @Synchronized
    fun check(context: Context, noticedBy: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = currentVersion(context)
        val last = prefs.getLong(KEY_LAST, -1)
        if (last == current) return
        prefs.edit().putLong(KEY_LAST, current).commit()
        if (last == -1L) return // first run of a version that has this tracker
        val silent = !SpikeState.wasUserActionRequested(context)
        SpikeLog.add(
            context,
            (if (silent) "✅ ОНОВЛЕНО ТИХО" else "оновлено після підтвердження") +
                " v$last → v$current (помітив: $noticedBy)"
        )
        Notifier.show(
            context, 1, "NeO Spike оновився",
            "Тепер версія $current" + if (silent) " — без жодного запиту" else "",
            Intent(context, MainActivity::class.java)
        )
    }
}

fun currentVersion(context: Context): Long =
    context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode

object Notifier {
    private const val CHANNEL = "updates"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Оновлення", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    fun show(context: Context, id: Int, title: String, text: String, tapIntent: Intent) {
        ensureChannel(context)
        val pending = PendingIntent.getActivity(
            context, id, tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = android.app.Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        // Silently does nothing if the notification permission was not granted.
        context.getSystemService(NotificationManager::class.java).notify(id, notification)
    }
}
