package com.bydmate.app.voice.answers

import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.voice.VehicleQuestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Every kind of answer read from the live snapshot, in both languages. */
class SnapshotAnswersTest {

    private fun assertSaid(q: VehicleQuestion, d: DiParsData, pl: String?, uk: String?) {
        assertEquals("$q pl", pl, SnapshotAnswers.answer(q, d, uk = false))
        assertEquals("$q uk", uk, SnapshotAnswers.answer(q, d, uk = true))
    }

    private fun assertSilent(q: VehicleQuestion, d: DiParsData) = assertSaid(q, d, null, null)

    private val closed = diParsData(
        doorFL = 0, doorFR = 0, doorRL = 0, doorRR = 0, windowFL = 0, windowFR = 0, windowRL = 0, windowRR = 0,
        sunroof = 0, trunk = 2, hood = 0,
    )

    // --- openings ---

    @Test fun `the lock is said on its own and after a closed car`() {
        assertSaid(VehicleQuestion.LOCKED, diParsData(lockFL = 2), "Auto jest zaryglowane.", "Авто замкнене.")
        assertSaid(VehicleQuestion.LOCKED, diParsData(lockFL = 1), "Auto nie jest zaryglowane.", "Авто не замкнене.")
        assertSilent(VehicleQuestion.LOCKED, diParsData(lockFL = 0))
        assertSaid(
            VehicleQuestion.ALL_CLOSED, closed.copy(lockFL = 1),
            "Wszystko jest zamknięte. Auto nie jest zaryglowane.", "Все зачинено. Авто не замкнене.",
        )
    }

    @Test fun `a long list of missing sensors is not read out`() {
        assertSaid(
            VehicleQuestion.ALL_CLOSED, diParsData(doorFL = 0),
            "Odczytane drzwi i okna są zamknięte. Brak odczytu z części czujników.",
            "Відомі двері й вікна зачинені. Немає даних від частини датчиків.",
        )
    }

    @Test fun `windows tell open from ajar at 30 percent`() {
        val q = VehicleQuestion.WINDOWS_STATE
        assertSaid(q, closed, "Wszystkie okna są zamknięte.", "Усі вікна зачинені.")
        assertSaid(
            q, closed.copy(windowFL = 30, windowFR = 31),
            "Otwarte: okno pasażera na 31 procent. Uchylone: okno kierowcy. Reszta jest zamknięta.",
            "Відчинено: вікно пасажира на 31 відсоток. Прочинено: вікно водія. Решта зачинена.",
        )
        assertSaid(q, closed.copy(windowFL = 100), "Otwarte: okno kierowcy. Reszta jest zamknięta.", "Відчинено: вікно водія. Решта зачинена.")
        assertSaid(
            q, closed.copy(windowFL = 100, windowRR = null),
            "Otwarte: okno kierowcy. Brak odczytu: prawa tylna szyba.", "Відчинено: вікно водія. Немає даних: праве заднє вікно.",
        )
        assertSilent(q, diParsData())
    }

    // --- tires ---

    @Test fun `one wheel with its temperature and a low pressure warning`() {
        assertSaid(
            VehicleQuestion.TIRE_FL, diParsData(tirePressFL = 209).copy(tyreTempFL = 20),
            "Lewa przednia opona: 2,1 bara, 20 stopni. Ciśnienie jest za niskie.",
            "Ліва передня шина: 2,1 бара, 20 градусів. Тиск занизький.",
        )
        assertSaid(VehicleQuestion.TIRE_RR, diParsData(tirePressRR = 210), "Prawa tylna opona: 2,1 bara.", "Права задня шина: 2,1 бара.")
        assertSilent(VehicleQuestion.TIRE_RL, diParsData(tirePressFL = 230))
    }

    @Test fun `tire temperatures name the wheels without one`() {
        val d = diParsData().copy(tyreTempFL = -3, tyreTempFR = 22, tyreTempRL = 200)
        assertSaid(
            VehicleQuestion.TIRE_TEMP, d,
            "Temperatura opon: lewa przednia minus 3, prawa przednia 22 stopnie. Brak odczytu: lewa tylna, prawa tylna.",
            "Температура шин: ліва передня мінус 3, права передня 22 градуси. Немає даних: ліва задня, права задня.",
        )
    }

    // --- climate, fan, lights ---

    @Test fun `the climate tells what is known`() {
        val q = VehicleQuestion.CLIMATE_STATE
        assertSaid(q, diParsData(acStatus = 0, acTemp = 22), "Klima jest wyłączona.", "Клімат вимкнено.")
        assertSaid(q, diParsData(acStatus = 1), "Klima działa.", "Клімат працює.")
        assertSaid(
            q, diParsData(acStatus = 1, acTemp = 22, fanLevel = 3, acCirc = 1).copy(acCtrlMode = 0),
            "Klima działa: 22 stopnie, nawiew 3, tryb automatyczny, obieg wewnętrzny.",
            "Клімат працює: 22 градуси, обдув 3, автоматичний режим, рециркуляція.",
        )
        assertSilent(q, diParsData(acTemp = 22))
    }

    @Test fun `the fan level and where it blows`() {
        val q = VehicleQuestion.FAN_LEVEL
        assertSaid(q, diParsData(acStatus = 1, fanLevel = 4).copy(acWindMode = 3), "Nawiew na poziomie 4, na nogi.", "Обдув на рівні 4, на ноги.")
        assertSaid(q, diParsData(acStatus = 0, fanLevel = 4), "Klima jest wyłączona.", "Клімат вимкнено.")
        for (bad in listOf(null, 0, 8)) assertSilent(q, diParsData(acStatus = 1, fanLevel = bad))
    }

    @Test fun `lights on, all off and unknown`() {
        val q = VehicleQuestion.LIGHTS_STATE
        val off = diParsData(lightLow = 0, drl = 2, turnSignal = 1).copy(lightHigh = 0, lightSide = 0)
        assertSaid(q, off, "Światła są wyłączone.", "Світло вимкнено.")
        assertSaid(q, off.copy(lightLow = 1, turnSignal = 6), "Włączone: światła mijania, światła awaryjne.", "Увімкнено: ближнє світло, аварійка.")
        assertSaid(q, off.copy(lightHigh = null), "Światła są wyłączone. Brak odczytu: światła drogowe.", "Світло вимкнено. Немає даних: дальнє світло.")
        assertSilent(q, diParsData())
    }

    // --- belts ---

    @Test fun `belts of the driver and of occupied seats only`() {
        val q = VehicleQuestion.SEATBELTS
        assertSaid(q, diParsData(seatbeltFL = 1), "Zapięte pasy: kierowca.", "Пристебнуто: водій.")
        val two = diParsData(seatbeltFL = 1).copy(seatbeltFR = 0, occupancyFR = 2, seatbeltRL = 0, occupancyRL = 1)
        assertSaid(q, two, "Niezapięte pasy: pasażer z przodu.", "Не пристебнуто: пасажир спереду.")
        assertSilent(q, diParsData())
        assertSilent(q, diParsData(seatbeltFL = 7))
    }

    // --- driving ---

    @Test fun `speed declines and stands still at zero`() {
        val q = VehicleQuestion.SPEED
        assertSaid(q, diParsData(speed = 0), "Auto stoi.", "Авто стоїть.")
        assertSaid(q, diParsData(speed = 1), "Prędkość 1 kilometr na godzinę.", "Швидкість 1 кілометр на годину.")
        assertSaid(q, diParsData(speed = 91), "Prędkość 91 kilometrów na godzinę.", "Швидкість 91 кілометр на годину.")
        for (bad in listOf(null, -1, 301)) assertSilent(q, diParsData(speed = bad))
    }

    @Test fun `gear and cruise control`() {
        assertSaid(VehicleQuestion.GEAR, diParsData(gear = 4), "Bieg D, jazda do przodu.", "Передача D, рух уперед.")
        assertSilent(VehicleQuestion.GEAR, diParsData(gear = 5))
        assertSaid(VehicleQuestion.CRUISE, diParsData().copy(cruiseMode = 3), "Tempomat jest włączony.", "Круїз-контроль увімкнено.")
        assertSaid(VehicleQuestion.CRUISE, diParsData().copy(cruiseMode = 2), "Tempomat jest wyłączony.", "Круїз-контроль вимкнено.")
        assertSilent(VehicleQuestion.CRUISE, diParsData().copy(cruiseMode = 0))
    }

    @Test fun `the drive mode really held beats the snapshot`() {
        val d = diParsData(driveMode = 2)
        assertSaid(VehicleQuestion.DRIVE_MODE, d, "Tryb jazdy: sportowy.", "Режим їзди: спортивний.")
        assertEquals("Tryb jazdy: ekonomiczny.", DrivingAnswers.driveMode(2, d, uk = false))
        assertEquals("Режим їзди: економічний.", DrivingAnswers.driveMode(2, d, uk = true))
        assertSilent(VehicleQuestion.DRIVE_MODE, diParsData(driveMode = 9))
    }

    @Test fun `the 12 volt battery is weak under 12,5 and bad under 12`() {
        val q = VehicleQuestion.VOLTAGE_12V
        assertSaid(q, diParsData(voltage12v = 12.5), "Napięcie akumulatora 12 woltów: 12,5 wolta.", "Напруга акумулятора 12 вольт: 12,5 вольта.")
        assertSaid(
            q, diParsData(voltage12v = 12.4),
            "Napięcie akumulatora 12 woltów: 12,4 wolta. To trochę za mało.", "Напруга акумулятора 12 вольт: 12,4 вольта. Це трохи замало.",
        )
        assertSaid(
            q, diParsData(voltage12v = 11.9),
            "Napięcie akumulatora 12 woltów: 11,9 wolta. To bardzo mało.", "Напруга акумулятора 12 вольт: 11,9 вольта. Це дуже мало.",
        )
        for (bad in listOf(null, 0.0, Double.NaN)) assertSilent(q, diParsData(voltage12v = bad))
    }

    @Test fun `the key battery`() {
        val q = VehicleQuestion.KEY_BATTERY
        assertSaid(q, diParsData().copy(keyBatteryStatus = 0), "Bateria w pilocie jest w porządku.", "Батарейка в ключі в порядку.")
        assertSaid(q, diParsData().copy(keyBatteryStatus = 1), "Bateria w pilocie jest słaba, warto ją wymienić.", "Батарейка в ключі сідає, варто замінити.")
        assertSilent(q, diParsData().copy(keyBatteryStatus = -1))
    }
}
