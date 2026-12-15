package dev.neo.spike

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

private const val BACKGROUND_DELAY_SECONDS = 30L

class MainActivity : ComponentActivity() {
    private val askNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifier.ensureChannel(this)
        UpdateTracker.check(this, "відкриття додатка")
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent { SpikeScreen() }
    }
}

@Composable
private fun SpikeScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version = remember { currentVersion(context) }
    var url by rememberSaveable { mutableStateOf(Updater.DEFAULT_BASE_URL) }
    var log by remember { mutableStateOf(SpikeLog.read(context)) }
    var canInstall by remember { mutableStateOf(context.packageManager.canRequestPackageInstalls()) }

    LaunchedEffect(Unit) {
        while (true) {
            log = SpikeLog.read(context)
            canInstall = context.packageManager.canRequestPackageInstalls()
            delay(1000)
        }
    }

    // The colour flips with every version, so an update is obvious at a glance.
    val background = if (version % 2 == 1L) Color(0xFF1E3A8A) else Color(0xFF14532D)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .safeDrawingPadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("NeO Spike", color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp)
        Text("Версія $version", color = Color.White, fontSize = 56.sp, fontWeight = FontWeight.Bold)

        if (!canInstall) {
            Text(
                "Крок 1: один раз дозволь NeO Spike встановлювати оновлення.",
                color = Color(0xFFFDE68A)
            )
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                }
            ) { Text("Відкрити налаштування дозволу") }
        } else {
            Text("Дозвіл на встановлення: є", color = Color.White.copy(alpha = 0.7f))
        }

        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("Звідки брати оновлення", color = Color.White.copy(alpha = 0.7f)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White)
        )

        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch(Dispatchers.IO) {
                    Updater.checkAndInstall(context.applicationContext, url, "кнопка")
                }
            }
        ) { Text("Оновити зараз") }

        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val request = OneTimeWorkRequestBuilder<UpdateWorker>()
                    .setInitialDelay(BACKGROUND_DELAY_SECONDS, TimeUnit.SECONDS)
                    .setInputData(workDataOf(UpdateWorker.KEY_URL to url))
                    .build()
                WorkManager.getInstance(context)
                    .enqueueUniqueWork("spike-update", ExistingWorkPolicy.REPLACE, request)
                SpikeLog.add(
                    context,
                    "заплановано фонове оновлення через $BACKGROUND_DELAY_SECONDS с — згорни додаток"
                )
            }
        ) { Text("Оновити через $BACKGROUND_DELAY_SECONDS с у фоні", color = Color.White) }

        TextButton(onClick = { SpikeLog.clear(context); log = emptyList() }) {
            Text("Очистити журнал", color = Color.White.copy(alpha = 0.7f))
        }

        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
            items(log) { line ->
                Text(
                    line,
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }
    }
}
