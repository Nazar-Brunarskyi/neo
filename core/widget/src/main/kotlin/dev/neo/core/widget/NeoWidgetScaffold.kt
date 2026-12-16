package dev.neo.core.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.unit.ColorProvider

/**
 * The frame every NeO widget is drawn in: system colours, the system corner radius and inner padding.
 * There is no outer margin: the content fills the whole cell.
 * [background] replaces the theme's widget background; null keeps it.
 */
@Composable
fun NeoWidgetScaffold(
    modifier: GlanceModifier = GlanceModifier,
    background: ColorProvider? = null,
    content: @Composable () -> Unit
) {
    GlanceTheme {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(background ?: GlanceTheme.colors.widgetBackground)
                .cornerRadius(android.R.dimen.system_app_widget_background_radius)
                .padding(16.dp)
        ) {
            content()
        }
    }
}
