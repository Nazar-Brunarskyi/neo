package dev.neo.features.home.ui

import dev.neo.core.update.AvailableUpdate
import dev.neo.core.update.UpdateConfig
import dev.neo.core.update.UpdateFailure
import dev.neo.core.update.UpdateState
import dev.neo.core.update.VersionChange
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
import org.junit.Assert.assertNull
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
    fun `opening the screen checks for an update`() = runTest(dispatcher) {
        val repository = FakeUpdateRepository()

        open(repository)

        assertEquals(1, repository.checks)
    }

    @Test
    fun `a known update is offered on the home screen`() = runTest(dispatcher) {
        val repository = FakeUpdateRepository()
        val viewModel = open(repository)
        val known = listOf(
            UpdateState.Available(update),
            UpdateState.Downloading(update, 40),
            UpdateState.Installing(update),
            UpdateState.Failed(UpdateFailure.PlayProtectTimeout, update)
        )
        known.forEach { state ->
            repository.current.value = state
            assertEquals("0.1.1", viewModel.uiState.value.availableVersion)
        }
        listOf(
            UpdateState.Idle,
            UpdateState.Checking,
            UpdateState.UpToDate,
            UpdateState.Failed(UpdateFailure.Network, update = null)
        ).forEach { state ->
            repository.current.value = state
            assertNull(viewModel.uiState.value.availableVersion)
        }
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
}
