package dev.neo.core.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStartTaskTest {

    private class Recording(private val log: MutableList<String>, private val name: String) : AppStartTask {
        override suspend fun onAppStart() {
            log += name
        }
    }

    private class Failing(private val error: Exception) : AppStartTask {
        override suspend fun onAppStart(): Unit = throw error
    }

    @Test
    fun `a failing task does not stop the tasks after it`() = runTest {
        val log = mutableListOf<String>()
        val failing = Failing(IllegalStateException("boom"))
        val failures = mutableListOf<AppStartTask>()

        runStartTasks(listOf(Recording(log, "first"), failing, Recording(log, "last"))) { task, _ -> failures += task }

        assertEquals(listOf("first", "last"), log)
        assertEquals(listOf<AppStartTask>(failing), failures)
    }

    @Test
    fun `cancellation is not swallowed`() = runTest {
        val log = mutableListOf<String>()

        val thrown = runCatching {
            runStartTasks(listOf(Failing(CancellationException("stop")), Recording(log, "after"))) { _, _ -> }
        }.exceptionOrNull()

        assertTrue("expected CancellationException, got $thrown", thrown is CancellationException)
        assertEquals(emptyList<String>(), log)
    }
}
