package dev.neo

import androidx.navigation3.runtime.NavKey
import dev.neo.features.home.navigation.HomeRoute
import dev.neo.features.power.navigation.PowerRoute
import dev.neo.features.settings.navigation.SettingsRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

internal class DeepLinksTest {
    @Test fun `known addresses open their screens`() {
        assertEquals(HomeRoute, routeForLink("neo", "home"))
        assertEquals(PowerRoute, routeForLink("neo", "power"))
    }

    @Test fun `unknown addresses open nothing`() {
        assertNull(routeForLink("neo", "nowhere"))
        assertNull(routeForLink("https", "power"))
        assertNull(routeForLink(null, null))
    }

    @Test fun `a section opens on top of home so that Back returns to home`() {
        assertEquals(listOf(HomeRoute), stackFor(HomeRoute))
        assertEquals(listOf(HomeRoute, PowerRoute), stackFor(PowerRoute))
    }

    @Test fun `the settings address opens settings on top of home`() {
        assertEquals(SettingsRoute, routeForLink("neo", "settings"))
        assertEquals(listOf(HomeRoute, SettingsRoute), stackFor(SettingsRoute))
    }

    @Test fun `back from a screen pops only that screen`() {
        val stack = mutableListOf<NavKey>(HomeRoute, PowerRoute)
        popTo(stack, PowerRoute)
        assertEquals(listOf(HomeRoute), stack)
    }

    @Test fun `a second back tap leaves home in place`() {
        val stack = mutableListOf<NavKey>(HomeRoute, SettingsRoute)
        popTo(stack, SettingsRoute)
        popTo(stack, SettingsRoute)
        assertEquals(listOf(HomeRoute), stack)
    }

    @Test fun `back for a screen that is not on top changes nothing`() {
        val stack = mutableListOf<NavKey>(HomeRoute, SettingsRoute)
        popTo(stack, PowerRoute)
        assertEquals(listOf(HomeRoute, SettingsRoute), stack)
        val homeOnly = mutableListOf<NavKey>(HomeRoute)
        popTo(homeOnly, PowerRoute)
        assertEquals(listOf(HomeRoute), homeOnly)
    }

    @Test fun `system back pops the top screen but never home`() {
        val stack = mutableListOf<NavKey>(HomeRoute, PowerRoute)
        popTop(stack)
        assertEquals(listOf(HomeRoute), stack)
        popTop(stack)
        assertEquals(listOf(HomeRoute), stack)
    }

    @Test fun `system back on a single screen changes nothing`() {
        val stack = mutableListOf<NavKey>(SettingsRoute)
        popTop(stack)
        assertEquals(listOf(SettingsRoute), stack)
    }
}
