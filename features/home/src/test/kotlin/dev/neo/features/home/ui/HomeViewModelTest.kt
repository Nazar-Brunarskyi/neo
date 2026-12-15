package dev.neo.features.home.ui

import dev.neo.core.update.AvailableUpdate
import dev.neo.core.update.UpdateConfig
import dev.neo.core.update.UpdateFailure
import dev.neo.core.update.UpdateState
import dev.neo.core.update.VersionChange
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HomeViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val config = UpdateConfig(feedUrl = "https://h.example/update.json", versionCode = 1, versionName = "0.1.0")
    private val update = AvailableUpdate(2, "0.1.1", "https://h.example/neo.apk", "0".repeat(64), "Виправлення")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Builds the ViewModel and keeps its state subscribed, the way the open screen does. */
    private fun TestScope.open(repository: FakeUpdateRepository): HomeViewModel {
        val viewModel = HomeViewModel(repository, config)
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect() }
        return viewModel
    }

    @Test
    fun `shows the installed version`() = runTest(dispatcher) {
        val viewModel = open(FakeUpdateRepository())

        assertEquals("0.1.0", viewModel.uiState.value.versionName)
    }

    @Test
    fun `opening the screen checks for an update`() = runTest(dispatcher) {
        val repository = FakeUpdateRepository()

        open(repository)

        assertEquals(1, repository.checks)
    }

    @Test
    fun `every update state has its own picture`() = runTest(dispatcher) {
        val cases = listOf(
            UpdateState.Idle to UpdateUi.Idle,
            UpdateState.Checking to UpdateUi.Checking,
            UpdateState.UpToDate to UpdateUi.UpToDate,
            UpdateState.Available(update) to UpdateUi.Available("0.1.1", "Виправлення"),
            UpdateState.Downloading(update, 40) to UpdateUi.Downloading(40),
            UpdateState.Downloading(update, null) to UpdateUi.Downloading(null),
            UpdateState.Installing(update) to UpdateUi.Installing
        )
        val repository = FakeUpdateRepository()
        val viewModel = open(repository)

        cases.forEach { (state, expected) ->
            repository.current.value = state

            assertEquals(expected, viewModel.uiState.value.update)
        }
    }

    @Test
    fun `an unanswered Play Protect window offers a retry`() = runTest(dispatcher) {
        val viewModel = open(FakeUpdateRepository(UpdateState.Failed(UpdateFailure.PlayProtectTimeout, update)))

        assertEquals(UpdateUi.Failed(UpdateFailure.PlayProtectTimeout, canRetry = true), viewModel.uiState.value.update)
    }

    @Test
    fun `updates that are not set up cannot be retried`() = runTest(dispatcher) {
        val viewModel = open(FakeUpdateRepository(UpdateState.Failed(UpdateFailure.NotConfigured, update = null)))

        assertEquals(UpdateUi.Failed(UpdateFailure.NotConfigured, canRetry = false), viewModel.uiState.value.update)
    }

    @Test
    fun `a missing install permission is asked for`() = runTest(dispatcher) {
        val viewModel = open(FakeUpdateRepository(UpdateState.Failed(UpdateFailure.NeedsInstallPermission, update)))

        assertTrue(viewModel.uiState.value.needsInstallPermission)
    }

    @Test
    fun `other failures do not ask for the install permission`() = runTest(dispatcher) {
        val viewModel = open(FakeUpdateRepository(UpdateState.Failed(UpdateFailure.Network, update)))

        assertFalse(viewModel.uiState.value.needsInstallPermission)
    }

    @Test
    fun `the first start after an update says which version it came from`() = runTest(dispatcher) {
        val repository = FakeUpdateRepository().apply { versionChange = VersionChange("0.0.9", "0.1.0") }

        val viewModel = open(repository)

        assertEquals("0.0.9", viewModel.uiState.value.updatedFrom)
    }

    @Test
    fun `an ordinary start says nothing about an update`() = runTest(dispatcher) {
        val viewModel = open(FakeUpdateRepository())

        assertNull(viewModel.uiState.value.updatedFrom)
    }

    @Test
    fun `check asks the repository again`() = runTest(dispatcher) {
        val repository = FakeUpdateRepository()
        val viewModel = open(repository)

        viewModel.check()

        assertEquals(2, repository.checks)
    }

    @Test
    fun `update waits for a running check before it installs`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeUpdateRepository().apply {
            checkGate = gate
            checkResult = UpdateState.Available(update)
        }
        val viewModel = open(repository)

        viewModel.update()
        assertEquals(0, repository.installs)

        gate.complete(Unit)

        assertEquals(1, repository.installs)
    }

    @Test
    fun `update in a fresh process looks for the update first`() = runTest(dispatcher) {
        // Android may restart the app when "install unknown apps" is granted; the screen then
        // asks to continue the update before anything was checked.
        val repository = FakeUpdateRepository().apply { checkResult = UpdateState.Available(update) }
        val viewModel = HomeViewModel(repository, config)

        viewModel.update()

        assertEquals(1, repository.checks)
        assertEquals(1, repository.installs)
    }
}
