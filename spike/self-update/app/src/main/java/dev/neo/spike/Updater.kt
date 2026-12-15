package dev.neo.spike

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

object Updater {
    /** The Mac serves the update here; `adb reverse` makes it reachable as localhost on the phone. */
    const val DEFAULT_BASE_URL = "http://127.0.0.1:8765"

    /** Checks version.txt, downloads neo-spike.apk if it is newer, and installs it. Blocking. */
    fun checkAndInstall(context: Context, baseUrl: String, trigger: String) {
        val base = baseUrl.trim().trimEnd('/')
        val current = currentVersion(context)
        SpikeLog.add(context, "[$trigger] перевіряю $base (зараз v$current)")
        try {
            val remote = open("$base/version.txt").inputStream.bufferedReader().use { it.readText() }
                .trim().toLong()
            if (remote <= current) {
                SpikeLog.add(context, "новішої версії немає (на сервері v$remote)")
                return
            }
            SpikeLog.add(context, "знайдено v$remote, завантажую")
            val apk = File(context.cacheDir, "update.apk")
            open("$base/neo-spike.apk").inputStream.use { input ->
                apk.outputStream().use { input.copyTo(it) }
            }
            SpikeLog.add(context, "завантажено ${apk.length() / 1024} КБ, встановлюю")
            install(context, apk)
        } catch (e: Exception) {
            SpikeLog.add(context, "ПОМИЛКА: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 30_000
        }

    private fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            // The whole point of the spike: ask Android to skip the confirmation dialog.
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        SpikeState.setUserActionRequested(context, false)
        UpdateTracker.check(context, "перед встановленням") // remember the version we update from
        WorkManager.getInstance(context).enqueueUniqueWork(
            "post-update-check", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<PostUpdateWorker>().setInitialDelay(25, TimeUnit.SECONDS).build()
        )
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val callback = PendingIntent.getBroadcast(
                context, sessionId,
                Intent(context, InstallResultReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            session.commit(callback.intentSender)
        }
        SpikeLog.add(context, "сесію $sessionId передано системі, чекаю")
    }
}

/** Runs the update from the background, the way the real NeO would. */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        UpdateTracker.check(applicationContext, "фонова задача")
        val url = inputData.getString(KEY_URL) ?: Updater.DEFAULT_BASE_URL
        Updater.checkAndInstall(applicationContext, url, "фон")
        Result.success()
    }

    companion object {
        const val KEY_URL = "url"
    }
}

/** Android reports here when the install needs the user or fails. Success kills the process first. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                SpikeState.setUserActionRequested(context, true)
                SpikeLog.add(context, "⚠️ Android ПРОСИТЬ ПІДТВЕРДЖЕННЯ (не тихо)")
                val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(confirm)
                } catch (e: Exception) {
                    SpikeLog.add(context, "не зміг відкрити вікно підтвердження сам: ${e.message}")
                }
                Notifier.show(
                    context, 2, "NeO Spike: потрібне підтвердження",
                    "Натисни, щоб дозволити оновлення", confirm
                )
            }

            PackageInstaller.STATUS_SUCCESS ->
                SpikeLog.add(context, "система повідомила про успіх")

            else ->
                SpikeLog.add(context, "❌ встановлення не вдалося: статус $status, $message")
        }
    }
}

/** The system's "you were updated" signal. Not reliable on this phone, so it is only one of the triggers. */
class PackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        UpdateTracker.check(context, "сигнал системи")
    }
}

/** Scheduled just before the install, so the new version wakes up even with no signal and no open screen. */
class PostUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        UpdateTracker.check(applicationContext, "фонова перевірка")
        return Result.success()
    }
}
