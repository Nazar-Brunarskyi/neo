package dev.neo

import android.net.Uri
import androidx.navigation3.runtime.NavKey
import dev.neo.features.home.navigation.HomeRoute
import dev.neo.features.power.navigation.PowerRoute
import dev.neo.features.settings.navigation.SettingsRoute

/**
 * Turns an address like neo://home into the screen it names. Widgets and notifications live in
 * feature modules and cannot see routes of other modules, so they open screens by address.
 * Returns null for an address NeO does not know.
 */
internal fun routeFor(link: Uri?): NavKey? = routeForLink(link?.scheme, link?.host)

// Pure, so that it can be tested on the JVM without an Android Uri.
internal fun routeForLink(scheme: String?, host: String?): NavKey? {
    if (scheme != "neo") return null
    return when (host) {
        "home" -> HomeRoute
        "power" -> PowerRoute
        "settings" -> SettingsRoute
        else -> null
    }
}

/** Home is always the bottom of the stack; any other screen sits on top of it exactly once. */
internal fun stackFor(route: NavKey): List<NavKey> =
    if (route == HomeRoute) listOf(HomeRoute) else listOf(HomeRoute, route)

/**
 * Back from [route]: pops it only while it is on top. A second tap on a top-bar arrow arrives after the
 * screen is gone and would otherwise pop Home, and NavDisplay crashes on an empty stack.
 */
internal fun popTo(stack: MutableList<NavKey>, route: NavKey) {
    if (stack.lastOrNull() == route) stack.removeAt(stack.lastIndex)
}

// System back: NavDisplay requires a non-empty back stack, so the last screen is never popped.
internal fun popTop(stack: MutableList<NavKey>) {
    if (stack.size > 1) stack.removeAt(stack.lastIndex)
}
