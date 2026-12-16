package dev.neo.features.power.ui

import dev.neo.features.power.kyiv
import dev.neo.features.power.model.Countdown
import dev.neo.features.power.model.PowerData
import dev.neo.features.power.model.PowerKind
import dev.neo.features.power.model.Stale
import dev.neo.features.power.model.TodayOutcome
import dev.neo.features.power.outage
import dev.neo.features.power.powerData
import dev.neo.features.power.publication
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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

@OptIn(ExperimentalCoroutinesApi::class)
internal class PowerViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val today = publication(
        "2026-12-16",
        "3.1" to listOf(outage("06:00", "09:30"), outage("16:30", "20:00")),
        "4.2" to emptyList(),
        asOf = "2026-12-15T21:32"
    )
    private val clock = MutableClock(kyiv("2026-12-16T12:17"))
    private val repository = FakePowerRepository(powerData(today)) // group 3.1, checked at 12:10
    private val surfaces = FakePowerSurfaces()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Builds the ViewModel and keeps its state subscribed, the way the open screen does. */
    private fun TestScope.open(): PowerViewModel {
        val viewModel = PowerViewModel(repository, surfaces, clock)
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect() }
        return viewModel
    }

    private fun PowerViewModel.content() = uiState.value as PowerUiState.Content

    @Test fun `no group chosen`() = runTest(dispatcher) {
        repository.current.value = PowerData()
        assertEquals(PowerUiState.NoGroup, open().uiState.value)
    }

    @Test fun `the section shows the countdown and both days`() = runTest(dispatcher) {
        val content = open().content()
        assertEquals("3.1", content.group)
        assertEquals(PowerKind.OnUntil, content.kind)
        assertEquals(Countdown(4, 13), content.countdown)
        assertEquals("16:30", content.untilTime)
        assertNull(content.stale)
        assertEquals("16 грудня", content.today.title)
        assertEquals(
            listOf(OutageUi("06:00", "09:30", OutageNote.Past), OutageUi("16:30", "20:00", OutageNote.None)),
            content.today.outages
        )
        assertEquals(5, content.today.strip.size)
        assertEquals(737, content.today.nowMinute)
        assertEquals(DayUi("17 грудня", outages = null, strip = emptyList(), nowMinute = null), content.tomorrow)
        assertEquals("21:32 15.12", content.asOf)
    }

    @Test fun `the countdown moves by itself and the state switches on the boundary`() = runTest(dispatcher) {
        val viewModel = open()
        clock.now = kyiv("2026-12-16T12:18")
        advanceTimeBy(61_000)
        assertEquals(Countdown(4, 12), viewModel.content().countdown)

        clock.now = kyiv("2026-12-16T16:30")
        advanceTimeBy(61_000)
        assertEquals(PowerKind.OffUntil, viewModel.content().kind)
        assertEquals(Countdown(3, 30), viewModel.content().countdown)
        assertEquals(OutageNote.Now, viewModel.content().today.outages?.get(1)?.note)
    }

    @Test fun `grey kinds have no countdown and no list for today`() = runTest(dispatcher) {
        repository.current.value = powerData(checkedAt = null, outcome = TodayOutcome.Failed)
        val content = open().content()
        assertEquals(PowerKind.LoadFailed, content.kind)
        assertNull(content.countdown)
        assertNull(content.today.outages)
        assertNull(content.asOf)
    }

    @Test fun `an as-of time from today has no date`() = runTest(dispatcher) {
        repository.current.value = powerData(publication("2026-12-16", "3.1" to emptyList(), asOf = "2026-12-16T11:40"))
        assertEquals("11:40", open().content().asOf)
    }

    @Test fun `stale data are marked`() = runTest(dispatcher) {
        repository.current.value = powerData(today, checkedAt = "2026-12-16T09:15")
        assertEquals(Stale("09:15", null), open().content().stale)
    }

    @Test fun `opening the section refreshes and then redraws the widget`() = runTest(dispatcher) {
        open()
        assertEquals(1, repository.refreshes)
        assertEquals(1, surfaces.syncs)
    }

    @Test fun `refreshing is visible and does not start twice`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        repository.refreshGate = gate
        val viewModel = open()
        assertTrue(viewModel.content().isRefreshing)
        viewModel.refresh()
        assertEquals(1, repository.refreshes)
        gate.complete(Unit)
        assertFalse(viewModel.content().isRefreshing)
    }

    @Test fun `choosing a group saves it, redraws the widget and loads again`() = runTest(dispatcher) {
        val viewModel = open()
        viewModel.selectGroup("4.2")
        assertEquals("4.2", viewModel.content().group)
        assertEquals(PowerKind.OnNoOutagesToday, viewModel.content().kind)
        assertEquals(2, repository.refreshes)
        assertEquals(3, surfaces.syncs) // after the first refresh, after the choice, after the second refresh
    }

    @Test fun `the lock screen switch is shown as saved`() = runTest(dispatcher) {
        repository.current.value = repository.current.value.copy(lockScreenStatus = true)
        assertTrue(open().content().lockScreenStatus)
    }

    @Test fun `turning the switch on saves it and redraws what is outside the screen`() = runTest(dispatcher) {
        val viewModel = open()
        val syncsBefore = surfaces.syncs
        viewModel.setLockScreenStatus(true)
        assertTrue(repository.current.value.lockScreenStatus)
        assertEquals(syncsBefore + 1, surfaces.syncs)
    }
}
