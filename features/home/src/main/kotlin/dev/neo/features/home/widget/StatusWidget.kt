package dev.neo.features.home.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import dagger.hilt.android.EntryPointAccessors
import dev.neo.core.widget.NeoWidgetScaffold
import dev.neo.features.home.R
import kotlinx.coroutines.flow.first

/** Shows the installed version and when updates were last checked. Tapping it opens the home screen. */
internal class StatusWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val deps = EntryPointAccessors.fromApplication(context, StatusWidgetEntryPoint::class.java)
        val repository = deps.updateRepository()
        val versionName = deps.updateConfig().versionName
        val clock = deps.clock()
        // Read once before provideContent: the widget never flashes "loading" over known data.
        val initial = repository.lastCheckedAt.first()

        provideContent {
            // Keep observing: update() does not restart a live session, so a single read goes stale.
            val lastCheckedAt by repository.lastCheckedAt.collectAsState(initial)
            StatusWidgetContent(statusWidgetState(versionName, lastCheckedAt, clock.instant(), clock.zone))
        }
    }

    override fun onCompositionError(context: Context, glanceId: GlanceId, appWidgetId: Int, throwable: Throwable) {
        Log.e(TAG, "Status widget could not be drawn", throwable)
        val fallback = RemoteViews(context.packageName, R.layout.home_status_widget_error)
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    private companion object {
        const val TAG = "NeoStatusWidget"
    }
}

@Composable
private fun StatusWidgetContent(state: StatusWidgetState) {
    val context = LocalContext.current
    val openHome = Intent(Intent.ACTION_VIEW, HOME_LINK.toUri()).setPackage(context.packageName)
    val checked = when {
        state.checkedTime == null -> context.getString(R.string.home_widget_never_checked)
        state.checkedDate == null -> context.getString(R.string.home_widget_checked_at, state.checkedTime)
        else -> context.getString(R.string.home_widget_checked_on, state.checkedDate, state.checkedTime)
    }

    NeoWidgetScaffold(modifier = GlanceModifier.clickable(actionStartActivity(openHome))) {
        Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = context.getString(R.string.home_widget_title, state.versionName),
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Text(
                text = checked,
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
                maxLines = 1
            )
        }
    }
}

private const val HOME_LINK = "neo://home"
