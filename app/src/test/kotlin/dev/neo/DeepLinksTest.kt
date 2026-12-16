package dev.neo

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
}
