package dev.neo

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.NavKey
import dagger.hilt.android.AndroidEntryPoint
import dev.neo.core.ui.NeoTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    // A screen asked for by a widget or a notification, waiting to be shown.
    private var pendingRoute by mutableStateOf<NavKey?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After a rotation the old intent is delivered again; the screen it named is already open.
        if (savedInstanceState == null) pendingRoute = routeFor(intent?.data)
        setContent {
            NeoTheme {
                NeoNavigation(pendingRoute = pendingRoute, onRouteOpened = { pendingRoute = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingRoute = routeFor(intent.data)
    }
}
