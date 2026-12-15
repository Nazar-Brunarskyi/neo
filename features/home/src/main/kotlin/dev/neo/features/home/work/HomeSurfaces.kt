package dev.neo.features.home.work

import android.content.Context
import androidx.glance.appwidget.updateAll
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.neo.features.home.widget.StatusWidget
import javax.inject.Inject

/** Everything of this feature that is shown outside the app and has to follow its data. */
internal class HomeSurfaces @Inject constructor(@ApplicationContext private val context: Context) {
    suspend fun sync() {
        StatusWidget().updateAll(context)
    }
}
