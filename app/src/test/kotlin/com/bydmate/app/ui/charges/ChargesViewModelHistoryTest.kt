package com.bydmate.app.ui.charges

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.bydmate.app.data.local.dao.BatterySnapshotDao
import com.bydmate.app.data.local.dao.PlaceDao
import com.bydmate.app.data.local.entity.ChargeEntity
import com.bydmate.app.data.local.entity.PlaceEntity
import com.bydmate.app.data.repository.ChargeRepository
import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.domain.battery.BatteryStateRepository
import com.bydmate.app.domain.cost.CostCalculator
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ChargesViewModelHistoryTest {

    @get:Rule val tmp = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val places = MutableStateFlow<List<PlaceEntity>>(emptyList())
    private val repo = mockk<ChargeRepository>(relaxed = true)
    private val perMetre = 1.0 / 111_194.93
    private val home = PlaceEntity(id = 1, name = "Dom", lat = 53.9, lon = 27.5, radiusM = 50)

    @Before fun setUp() { Dispatchers.setMain(dispatcher) }

    @After fun tearDown() { Dispatchers.resetMain() }

    private fun charge(id: Long, metresNorth: Double?) = ChargeEntity(
        id = id, startTs = System.currentTimeMillis() - id * 1000, kwhCharged = 10.0, cost = 2.0,
        lat = metresNorth?.let { home.lat + it * perMetre },
        lon = metresNorth?.let { home.lon },
    )

    private fun vm(charges: List<ChargeEntity>): ChargesViewModel {
        coEvery { repo.getChargesByDateRange(any(), any()) } returns flowOf(charges)
        coEvery { repo.hasLegacyCharges() } returns false
        val settings = mockk<SettingsRepository>(relaxed = true)
        val battery = mockk<BatteryStateRepository>()
        coEvery { battery.refresh() } throws IllegalStateException("offline")
        val snapshots = mockk<BatterySnapshotDao> { every { getAll() } returns flowOf(emptyList()) }
        val placeDao = mockk<PlaceDao> { every { getAll() } returns places }
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        return ChargesViewModel(ctx, repo, snapshots, settings, battery, mockk<CostCalculator>(relaxed = true), placeDao)
            .also {
                it.ioDispatcher = dispatcher
                it.downloadsDir = { tmp.root }
            }
    }

    private fun shown(vm: ChargesViewModel) =
        vm.uiState.value.months.flatMap { m -> m.days.flatMap { it.charges } }.map { it.id }

    private fun idle() = dispatcher.scheduler.advanceUntilIdle()

    @Test fun `custom range queries from the first day start to the last day end`() {
        val vm = vm(emptyList())
        idle()
        val zone = ZoneId.systemDefault()
        val utc = { d: Int -> LocalDate.of(2026, 3, d).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }

        vm.setCustomRange(utc(12), utc(10))
        idle()

        val from = LocalDate.of(2026, 3, 10).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = LocalDate.of(2026, 3, 13).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        coVerify { repo.getChargesByDateRange(from, to) }
        assertEquals(ChargesPeriod.CUSTOM, vm.uiState.value.period)
        assertEquals(from, vm.uiState.value.customFrom)
        assertEquals(to, vm.uiState.value.customTo)
    }

    @Test fun `place filter keeps only charges inside the radius`() {
        places.value = listOf(home)
        val vm = vm(listOf(charge(1, 49.0), charge(2, 51.0), charge(3, null), charge(4, 0.0)))
        idle()
        assertEquals(setOf(1L, 2L, 3L, 4L), shown(vm).toSet())

        vm.setPlace(1L)
        idle()

        assertEquals(setOf(1L, 4L), shown(vm).toSet())
        assertEquals(2, vm.uiState.value.periodSummary.sessionCount)
        assertEquals(20.0, vm.uiState.value.periodSummary.totalKwh, 1e-9)
    }

    @Test fun `clearing the place shows all charges again`() {
        places.value = listOf(home)
        val vm = vm(listOf(charge(1, 0.0), charge(2, null)))
        vm.setPlace(1L)
        idle()
        assertEquals(listOf(1L), shown(vm))

        vm.setPlace(null)
        idle()

        assertEquals(setOf(1L, 2L), shown(vm).toSet())
    }

    @Test fun `a place with no charges gives an empty list not an error`() {
        places.value = listOf(home)
        val vm = vm(listOf(charge(1, 500.0)))
        vm.setPlace(1L)
        idle()
        assertTrue(vm.uiState.value.months.isEmpty())
        assertEquals(0, vm.uiState.value.periodSummary.sessionCount)
    }

    @Test fun `export of an empty list writes nothing and sets no message`() {
        val vm = vm(emptyList())
        idle()
        vm.exportCsv()
        idle()
        assertEquals(0, tmp.root.list()!!.size)
        assertNull(vm.uiState.value.exportMessage)
    }

    @Test fun `export writes only the filtered charges with bom and reports the file name`() {
        places.value = listOf(home)
        val vm = vm(listOf(charge(1, 0.0), charge(2, 500.0), charge(3, null)))
        vm.setPlace(1L)
        idle()

        vm.exportCsv()
        idle()

        val name = vm.uiState.value.exportMessage?.fileName
        assertNotNull(name)
        val bytes = File(tmp.root, name!!).readBytes()
        assertEquals(listOf(0xEF, 0xBB, 0xBF), bytes.take(3).map { it.toInt() and 0xFF })
        assertEquals(2, bytes.toString(Charsets.UTF_8).trim().lines().size)
        assertTrue(name.startsWith("bydmate_charges_"))
    }

    @Test fun `export failure gives a message without a file name and no exception`() {
        val blocker = tmp.newFile("blocker")
        val vm = vm(listOf(charge(1, null)))
        idle()
        vm.downloadsDir = { File(blocker, "sub") }

        vm.exportCsv()
        idle()

        val message = vm.uiState.value.exportMessage
        assertNotNull(message)
        assertNull(message!!.fileName)
        assertEquals(1, shown(vm).size)
    }

    @Test fun `two exports on one day never overwrite each other and the message can be consumed`() {
        val vm = vm(listOf(charge(1, null)))
        idle()
        vm.exportCsv()
        idle()
        val first = vm.uiState.value.exportMessage!!.fileName
        vm.consumeExportMessage()
        assertNull(vm.uiState.value.exportMessage)

        vm.exportCsv()
        idle()

        val second = vm.uiState.value.exportMessage!!.fileName
        assertTrue(first != second)
        assertEquals(2, tmp.root.list()!!.size)
    }

    @Test fun `a selected place that vanishes from the list is deselected and all charges return`() {
        places.value = listOf(home)
        val vm = vm(listOf(charge(1, 0.0), charge(2, 500.0), charge(3, null)))
        vm.setPlace(1L)
        idle()
        assertEquals(1L, vm.uiState.value.selectedPlaceId)
        assertEquals(setOf(1L), shown(vm).toSet())

        places.value = emptyList()
        idle()

        assertNull(vm.uiState.value.selectedPlaceId)
        assertEquals(setOf(1L, 2L, 3L), shown(vm).toSet())
    }

    @Test fun `a selected place that stays in the list stays selected when the list changes`() {
        val work = PlaceEntity(id = 2, name = "Praca", lat = 10.0, lon = 10.0, radiusM = 50)
        places.value = listOf(home)
        val vm = vm(listOf(charge(1, 0.0)))
        vm.setPlace(1L)
        idle()

        places.value = listOf(home, work)
        idle()

        assertEquals(1L, vm.uiState.value.selectedPlaceId)
        assertEquals(listOf(1L), shown(vm))
    }
}
