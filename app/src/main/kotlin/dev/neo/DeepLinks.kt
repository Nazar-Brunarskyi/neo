package dev.neo

import android.net.Uri
import androidx.navigation3.runtime.NavKey
import dev.neo.features.home.navigation.HomeRoute

/**
 * Turns an address like neo://home into the screen it names. Widgets and notifications live in
 * feature modules and cannot see routes of other modules, so they open screens by address.
 * Returns null for an address NeO does not know.
 */
internal fun routeFor(link: Uri?): NavKey? {
    if (link?.scheme != "neo") return null
    return when (link.host) {
        "home" -> HomeRoute
        else -> null
    }
}
