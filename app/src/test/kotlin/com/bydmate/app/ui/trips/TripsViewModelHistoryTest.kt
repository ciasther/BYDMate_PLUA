package com.bydmate.app.ui.trips

import com.bydmate.app.data.local.dao.TripPointDao
import com.bydmate.app.data.local.entity.TripEntity
import com.bydmate.app.data.nativestack.VehicleKind
import com.bydmate.app.data.nativestack.VehicleKindMonitor
import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.data.repository.TripRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class TripsViewModelHistoryTest {

    @get:Rule val tmp = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val repo = mockk<TripRepository>(relaxed = true)

    @Before fun setUp() { Dispatchers.setMain(dispatcher) }

    @After fun tearDown() { Dispatchers.resetMain() }

    private fun trip(id: Long, km: Double?) =
        TripEntity(id = id, startTs = System.currentTimeMillis() - id * 60_000, distanceKm = km, kwhConsumed = 1.0)

    private fun vm(trips: List<TripEntity>): TripsViewModel {
        coEvery { repo.getTripsByDateRange(any(), any()) } returns flowOf(trips)
        val settings = mockk<SettingsRepository>(relaxed = true)
        val monitor = mockk<VehicleKindMonitor> { every { kind } returns MutableStateFlow(VehicleKind.UNKNOWN) }
        return TripsViewModel(repo, mockk<TripPointDao>(relaxed = true), settings, monitor).also {
            it.ioDispatcher = dispatcher
            it.downloadsDir = { tmp.root }
        }
    }

    private fun idle() = dispatcher.scheduler.advanceUntilIdle()

    @Test fun `custom range includes the whole end day and swaps reversed dates`() {
        val vm = vm(emptyList())
        idle()
        val utc = { d: Int -> LocalDate.of(2026, 3, d).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }

        vm.setCustomRange(utc(12), utc(10))
        idle()

        val zone = ZoneId.systemDefault()
        val from = LocalDate.of(2026, 3, 10).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = LocalDate.of(2026, 3, 13).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        coVerify { repo.getTripsByDateRange(from, to) }
        assertEquals(TripPeriod.CUSTOM, vm.uiState.value.period)
    }

    @Test fun `export of an empty list writes nothing`() {
        val vm = vm(emptyList())
        idle()
        vm.exportCsv()
        idle()
        assertEquals(0, tmp.root.list()!!.size)
        assertNull(vm.uiState.value.exportMessage)
    }

    @Test fun `export holds exactly the filtered trips`() {
        val vm = vm(listOf(trip(1, 10.0), trip(2, 0.0), trip(3, 5.0)))
        vm.setFilter(TripFilter.TRIPS_ONLY)
        idle()

        vm.exportCsv()
        idle()

        val name = vm.uiState.value.exportMessage?.fileName
        assertNotNull(name)
        assertTrue(name!!.startsWith("bydmate_trips_"))
        val lines = File(tmp.root, name).readText(Charsets.UTF_8).trim().lines()
        assertEquals(3, lines.size)
    }

    @Test fun `export failure gives a message without a file name and keeps the list`() {
        val blocker = tmp.newFile("blocker")
        val vm = vm(listOf(trip(1, 10.0)))
        idle()
        vm.downloadsDir = { File(blocker, "sub") }

        vm.exportCsv()
        idle()

        assertNotNull(vm.uiState.value.exportMessage)
        assertNull(vm.uiState.value.exportMessage!!.fileName)
        assertEquals(1, vm.uiState.value.trips.size)
        vm.consumeExportMessage()
        assertNull(vm.uiState.value.exportMessage)
    }

    @Test fun `a second export the same day gets another file`() {
        val vm = vm(listOf(trip(1, 10.0)))
        idle()
        vm.exportCsv()
        idle()
        vm.exportCsv()
        idle()
        assertEquals(2, tmp.root.list()!!.size)
    }
}
