package com.bydmate.app.voice.answers

import com.bydmate.app.data.autoservice.Pm25
import com.bydmate.app.data.carstatus.CarServiceStatus
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.data.telegram.LiveTrip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Answers with a source of their own: air, faults, service, seats, energy, the trip and the car report. */
class SourceAnswersTest {

    private fun assertBoth(pl: String?, ukrainian: String?, say: (uk: Boolean) -> String?) {
        assertEquals(pl, say(false))
        assertEquals(ukrainian, say(true))
    }

    // --- air ---

    @Test fun `micrograms agree with the last figure said`() {
        for ((n, noun) in mapOf(
            1 to "mikrogram", 2 to "mikrogramy", 5 to "mikrogramów", 21 to "mikrogramów", 22 to "mikrogramy", 30 to "mikrogramów",
        )) {
            assertEquals("Pył PM2,5: w kabinie 7, na zewnątrz $n $noun na metr sześcienny.", ServiceAnswers.air(Pm25(7, n, null, null), false))
        }
        for ((n, noun) in mapOf(
            1 to "мікрограм", 2 to "мікрограми", 5 to "мікрограмів", 21 to "мікрограм", 22 to "мікрограми", 30 to "мікрограмів",
        )) {
            assertEquals("Пил PM2,5: у салоні 7, надворі $n $noun на кубічний метр.", ServiceAnswers.air(Pm25(7, n, null, null), true))
        }
        assertBoth("Pył PM2,5: w kabinie 1 mikrogram na metr sześcienny.", "Пил PM2,5: у салоні 1 мікрограм на кубічний метр.") {
            ServiceAnswers.air(Pm25(1, null, null, null), it)
        }
    }

    @Test fun `the verdict is the grade of the sensor`() {
        val pl = listOf("czyste", "czyste", "przeciętne", "przeciętne", "zanieczyszczone", "zanieczyszczone")
        val uk = listOf("чисте", "чисте", "посереднє", "посереднє", "забруднене", "забруднене")
        for (level in 1..6) {
            assertBoth("Powietrze w kabinie jest ${pl[level - 1]}.", "Повітря в салоні ${uk[level - 1]}.") {
                ServiceAnswers.air(Pm25(null, null, level, null), it)
            }
        }
        for (bad in listOf(0, 7)) assertBoth(null, null) { ServiceAnswers.air(Pm25(null, null, bad, null), it) }
        assertBoth(null, null) { ServiceAnswers.air(null, it) }
    }

    // --- faults and service ---

    @Test fun `faults come from the car, else from the last scan`() {
        fun car(n: Int?) = CarServiceStatus(faults = n, daysLeft = null, kmLeft = null)
        assertBoth("Auto nie zgłasza usterek.", "Авто не повідомляє про несправності.") { ServiceAnswers.faults(car(0), 5, it) }
        assertBoth("Auto zgłasza 1 usterkę.", "Авто повідомляє: 1 несправність.") { ServiceAnswers.faults(car(1), null, it) }
        assertBoth("Auto zgłasza 3 usterki.", "Авто повідомляє: 3 несправності.") { ServiceAnswers.faults(car(3), null, it) }
        assertBoth("Ostatnie sprawdzenie pokazało 5 usterek.", "Остання перевірка: 5 несправностей.") { ServiceAnswers.faults(car(null), 5, it) }
        assertBoth("Ostatnie sprawdzenie nie pokazało aktywnych usterek.", "Остання перевірка не показала активних несправностей.") {
            ServiceAnswers.faults(null, 0, it)
        }
        assertBoth(null, null) { ServiceAnswers.faults(null, null, it) }
    }

    @Test fun `service by distance, by days, overdue and unknown`() {
        fun status(km: Int?, days: Int?) = CarServiceStatus(faults = null, daysLeft = days, kmLeft = km)
        assertBoth("Do przeglądu: 1200 kilometrów lub 1 dzień.", "До технічного обслуговування: 1200 кілометрів або 1 день.") {
            ServiceAnswers.service(status(1200, 1), it)
        }
        assertBoth("Do przeglądu: 22 dni.", "До технічного обслуговування: 22 дні.") { ServiceAnswers.service(status(null, 22), it) }
        assertBoth("Przegląd jest już potrzebny.", "Уже час на технічне обслуговування.") { ServiceAnswers.service(status(0, 100), it) }
        assertBoth(null, null) { ServiceAnswers.service(null, it) }
        assertNull("too far for the report", ServiceAnswers.serviceSoon(status(1001, 31), false))
        assertEquals("Do przeglądu: 1000 kilometrów lub 31 dni.", ServiceAnswers.serviceSoon(status(1000, 31), false))
        assertEquals("Do przeglądu: 1001 kilometrów lub 30 dni.", ServiceAnswers.serviceSoon(status(1001, 30), false))
    }

    // --- seats and the wheel ---

    @Test fun `seats on, all off, partly unknown`() {
        assertBoth("Włączone: grzanie fotela kierowcy 2, wentylacja fotela pasażera 1.", "Увімкнено: підігрів сидіння водія 2, вентиляція сидіння пасажира 1.") {
            SeatAnswers.seats(SeatLevels(2, 0, 0, 1), it)
        }
        assertBoth("Grzanie i wentylacja foteli nie są włączone.", "Підігрів і вентиляцію сидінь не ввімкнено.") { SeatAnswers.seats(SeatLevels(0, 0, 0, 0), it) }
        assertBoth(
            "Grzanie i wentylacja foteli nie są włączone. Brak odczytu: wentylacja fotela pasażera.",
            "Підігрів і вентиляцію сидінь не ввімкнено. Немає даних: вентиляція сидіння пасажира.",
        ) { SeatAnswers.seats(SeatLevels(0, 0, 0, 6), it) }
        assertBoth(null, null) { SeatAnswers.seats(SeatLevels(null, null, null, null), it) }
    }

    @Test fun `the heated wheel`() {
        assertBoth("Grzanie kierownicy jest włączone.", "Підігрів керма увімкнено.") { SeatAnswers.wheelHeat(2, it) }
        assertBoth("Grzanie kierownicy jest wyłączone.", "Підігрів керма вимкнено.") { SeatAnswers.wheelHeat(1, it) }
        for (bad in listOf(null, 0, 65535)) assertBoth(null, null) { SeatAnswers.wheelHeat(bad, it) }
    }

    // --- energy ---

    private val charging = diParsData(soc = 50, chargeGunState = 2, chargingStatus = 2).copy(batteryPowerW = -10_000.0)

    @Test fun `charging power, and why there is none`() {
        assertBoth("Ładowanie z mocą 10,0 kilowata.", "Заряджання потужністю 10,0 кіловата.") { EnergyAnswers.chargePower(charging, it) }
        assertBoth("Auto nie jest podłączone do ładowarki.", "Авто не підключене до зарядки.") {
            EnergyAnswers.chargePower(diParsData(chargeGunState = 1, chargingStatus = 1), it)
        }
        assertBoth(null, null) { EnergyAnswers.chargePower(charging.copy(batteryPowerW = 5_000.0), it) }
    }

    @Test fun `charging time is rounded to five minutes from half an hour up`() {
        assertBoth("Do pełna zostało około 3 godzin.", "До повного заряду залишилося приблизно 3 години.") { EnergyAnswers.chargeTime(charging, 60.0, it) }
        assertEquals("Do pełna zostało około 1 godziny 5 minut.", EnergyAnswers.chargeTime(charging.copy(soc = 82), 60.0, false))
        assertEquals("Do pełna zostało około 4 minut.", EnergyAnswers.chargeTime(charging.copy(soc = 99), 60.0, false))
        assertBoth("Bateria jest naładowana do pełna.", "Батарея заряджена повністю.") { EnergyAnswers.chargeTime(charging.copy(soc = 100), null, it) }
        assertBoth(null, null) { EnergyAnswers.chargeTime(charging, null, it) }
        assertBoth(null, null) { EnergyAnswers.chargeTime(charging.copy(soc = null), 60.0, it) }
    }

    @Test fun `battery health within sane limits`() {
        assertBoth("Kondycja baterii: 97 procent.", "Стан здоров’я батареї: 97 відсотків.") { EnergyAnswers.health(96.6, it) }
        for (bad in listOf(null, 49.9, 100.1)) assertBoth(null, null) { EnergyAnswers.health(bad, it) }
    }

    @Test fun `consumption now and on average`() {
        assertBoth("Zużycie: 16,3 kilowatogodziny na 100 kilometrów.", "Витрата: 16,3 кіловат-години на 100 кілометрів.") {
            EnergyAnswers.consumption(16.3, average = false, it)
        }
        assertBoth("Średnie zużycie: 16,3 kilowatogodziny na 100 kilometrów.", "Середня витрата 16,3 кіловат-години на 100 кілометрів.") {
            EnergyAnswers.consumption(16.3, average = true, it)
        }
        for (bad in listOf(null, 0.0, -1.0, Double.NaN)) assertBoth(null, null) { EnergyAnswers.consumption(bad, average = false, it) }
    }

    @Test fun `the trip under way`() {
        val trip = LiveTrip(km = 20.0, kwh = 3.0, startedAtMs = 0)
        assertBoth(
            "Ta trasa: 20 kilometrów, 1 godzina 1 minuta, zużycie 15,0 kilowatogodziny na 100 kilometrów.",
            "Ця поїздка: 20 кілометрів, 1 година 1 хвилина, витрата 15,0 кіловат-години на 100 кілометрів.",
        ) { EnergyAnswers.trip(trip, 61 * 60_000L, it) }
        assertBoth("Ta trasa: 20 kilometrów.", "Ця поїздка: 20 кілометрів.") { EnergyAnswers.trip(trip.copy(kwh = null), 0, it) }
        assertBoth(null, null) { EnergyAnswers.trip(null, 0, it) }
        assertBoth(null, null) { EnergyAnswers.trip(trip.copy(km = 0.0), 0, it) }
    }

    // --- the report ---

    @Test fun `the report starts with the battery and holds five sentences at most`() {
        val d = diParsData(
            soc = 72, tirePressFL = 230, tirePressFR = 230, tirePressRL = 230, tirePressRR = 230, windowFL = 100, voltage12v = 11.0,
        )
        val status = CarServiceStatus(faults = 0, daysLeft = 10, kmLeft = null)
        assertBoth(
            "Bateria 72 procent, zasięg 300 kilometrów. Ciśnienie w oponach jest w porządku. Otwarte: okno kierowcy. " +
                "Auto nie zgłasza usterek. Do przeglądu: 10 dni.",
            "Заряд 72 відсотки, запас ходу 300 кілометрів. Тиск у шинах у нормі. Відчинено: вікно водія. " +
                "Авто не повідомляє про несправності. До технічного обслуговування: 10 днів.",
        ) { CarReport.say(d, 300.0, status, it) }
    }

    @Test fun `the report leaves out what is unknown and warns about a low tire and an unlocked car`() {
        assertBoth(
            "Za niskie ciśnienie w oponach: lewa przednia 1,9 bara. Auto nie jest zaryglowane.",
            "Низький тиск у шинах: ліва передня 1,9 бара. Авто не замкнене.",
        ) { CarReport.say(diParsData(tirePressFL = 190, lockFL = 1), null, null, it) }
        assertBoth(null, null) { CarReport.say(null, null, null, it) }
        assertTrue("a locked car is no news", CarReport.say(diParsData(soc = 50, lockFL = 2), null, null, false) == "Bateria 50 procent.")
    }
}
