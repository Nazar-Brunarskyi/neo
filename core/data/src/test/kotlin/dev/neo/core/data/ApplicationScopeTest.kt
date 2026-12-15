package dev.neo.core.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApplicationScopeTest {

    @Test
    fun `a failed background job is reported and does not stop the others`() = runTest {
        val reported = mutableListOf<Throwable>()
        val scope = neoApplicationScope { reported += it }
        val secondRan = CompletableDeferred<Unit>()

        val failing = scope.launch { error("boom") }
        val healthy = scope.launch { secondRan.complete(Unit) }
        joinAll(failing, healthy)

        assertEquals(listOf("boom"), reported.map { it.message })
        assertTrue(secondRan.isCompleted)
    }
}
