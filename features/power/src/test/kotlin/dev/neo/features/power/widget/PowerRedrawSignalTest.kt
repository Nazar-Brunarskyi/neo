package dev.neo.features.power.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

internal class PowerRedrawSignalTest {

    @Test fun `every bump changes the value`() {
        val signal = PowerRedrawSignal()
        val seen = mutableSetOf(signal.generation.value)
        repeat(3) {
            val before = signal.generation.value
            signal.bump()
            assertNotEquals(before, signal.generation.value)
            seen += signal.generation.value
        }
        // A value seen before would let a collector miss a bump as "no change".
        assertEquals(4, seen.size)
    }
}
