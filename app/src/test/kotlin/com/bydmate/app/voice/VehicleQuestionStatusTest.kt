package com.bydmate.app.voice

import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.remote.diParsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VehicleQuestionStatusTest {

    private val pl = VoiceLanguage.PL
    private val uk = VoiceLanguage.UK

    private fun say(q: VehicleQuestion, d: DiParsData?, language: VoiceLanguage) = q.answer(d, null, language)

    private fun closedCar(): DiParsData = diParsData(
        doorFL = 0, doorFR = 0, doorRL = 0, doorRR = 0, windowFL = 0, windowFR = 0, windowRL = 0, windowRR = 0,
        sunroof = 0, trunk = 2, hood = 0,
    )

    // --- tire pressure ---

    @Test fun `tire pressure is kPa as bar per wheel in order`() {
        val d = diParsData(tirePressFL = 210, tirePressFR = 220, tirePressRL = 230, tirePressRR = 240)
        assertEquals(
            "Ciśnienie w oponach: lewa przednia 2,1, prawa przednia 2,2, lewa tylna 2,3, prawa tylna 2,4 bara.",
            say(VehicleQuestion.TIRE_PRESSURE, d, pl),
        )
        assertEquals(
            "Тиск у шинах: ліва передня 2,1, права передня 2,2, ліва задня 2,3, права задня 2,4 бара.",
            say(VehicleQuestion.TIRE_PRESSURE, d, uk),
        )
    }

    @Test fun `tire pressure with one wheel missing, zero or negative says the others and names it`() {
        val full = listOf(210, 220, 230, 240)
        val said = mapOf(
            pl to Triple("Ciśnienie w oponach: ", listOf("lewa przednia", "prawa przednia", "lewa tylna", "prawa tylna"), " bara. Brak odczytu: "),
            uk to Triple("Тиск у шинах: ", listOf("ліва передня", "права передня", "ліва задня", "права задня"), " бара. Немає даних: "),
        )
        for (bad in listOf(null, 0, -5)) for (wheel in 0..3) {
            val v = full.mapIndexed { i, kpa -> if (i == wheel) bad else kpa }
            val d = diParsData(tirePressFL = v[0], tirePressFR = v[1], tirePressRL = v[2], tirePressRR = v[3])
            for ((language, text) in said) {
                val known = (0..3).filter { it != wheel }.joinToString(", ") { "${text.second[it]} 2,${it + 1}" }
                assertEquals(text.first + known + text.third + text.second[wheel] + ".", say(VehicleQuestion.TIRE_PRESSURE, d, language))
            }
        }
    }

    @Test fun `tire pressure with no wheel read has no answer`() {
        for (language in listOf(pl, uk)) {
            assertNull(say(VehicleQuestion.TIRE_PRESSURE, diParsData(), language))
            assertNull(say(VehicleQuestion.TIRE_PRESSURE, diParsData(tirePressFL = 0, tirePressFR = -1), language))
        }
    }

    // --- mileage ---

    @Test fun `mileage declines the noun`() {
        val plWords = mapOf(
            1 to "kilometr", 2 to "kilometry", 5 to "kilometrów", 12 to "kilometrów", 22 to "kilometry",
            101 to "kilometrów", 112 to "kilometrów",
        )
        for ((km, noun) in plWords) {
            assertEquals("Przebieg wynosi $km $noun.", say(VehicleQuestion.MILEAGE, diParsData(mileage = km.toDouble()), pl))
        }
        val ukWords = mapOf(
            1 to "кілометр", 2 to "кілометри", 5 to "кілометрів", 11 to "кілометрів", 22 to "кілометри",
            101 to "кілометр", 111 to "кілометрів",
        )
        for ((km, noun) in ukWords) {
            assertEquals("Пробіг $km $noun.", say(VehicleQuestion.MILEAGE, diParsData(mileage = km.toDouble()), uk))
        }
    }

    @Test fun `mileage rounds and refuses zero, negative, null and non finite`() {
        assertEquals("Przebieg wynosi 123457 kilometrów.", say(VehicleQuestion.MILEAGE, diParsData(mileage = 123456.6), pl))
        for (bad in listOf(null, 0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            for (language in listOf(pl, uk)) assertNull("$bad", say(VehicleQuestion.MILEAGE, diParsData(mileage = bad), language))
        }
    }

    // --- battery temperature ---

    @Test fun `battery temperature declines degrees and keeps the sign`() {
        val expectedPl = mapOf(
            1 to "1 stopień", 2 to "2 stopnie", 5 to "5 stopni", 22 to "22 stopnie", 0 to "0 stopni",
            -3 to "minus 3 stopnie", -40 to "minus 40 stopni", 100 to "100 stopni",
        )
        for ((t, text) in expectedPl) {
            assertEquals("Temperatura baterii to $text.", say(VehicleQuestion.BATTERY_TEMP, diParsData(avgBatTemp = t), pl))
        }
        assertEquals("Температура батареї 22 градуси.", say(VehicleQuestion.BATTERY_TEMP, diParsData(avgBatTemp = 22), uk))
        assertEquals("Температура батареї 21 градус.", say(VehicleQuestion.BATTERY_TEMP, diParsData(avgBatTemp = 21), uk))
        assertEquals("Температура батареї мінус 5 градусів.", say(VehicleQuestion.BATTERY_TEMP, diParsData(avgBatTemp = -5), uk))
    }

    @Test fun `battery temperature outside the sensor range or unknown has no answer`() {
        for (bad in listOf(null, -41, 101, 255, Int.MIN_VALUE)) {
            for (language in listOf(pl, uk)) assertNull("$bad", say(VehicleQuestion.BATTERY_TEMP, diParsData(avgBatTemp = bad), language))
        }
    }

    // --- charging ---

    @Test fun `charging reads the gun first and the charging status only with a gun`() {
        fun q(gun: Int?, status: Int?, l: VoiceLanguage) = say(VehicleQuestion.CHARGING, diParsData(chargeGunState = gun, chargingStatus = status), l)
        for (status in listOf(null, 0, 1, 2)) {
            assertEquals("Auto nie jest podłączone do ładowarki.", q(1, status, pl))
            assertEquals("Авто не підключене до зарядки.", q(1, status, uk))
        }
        for (gun in listOf(2, 3, 4)) {
            assertEquals("Ładowarka jest podłączona, ale ładowanie nie trwa.", q(gun, 1, pl))
            assertEquals("Auto się teraz ładuje.", q(gun, 2, pl))
            assertEquals("Зарядку підключено, але заряджання не триває.", q(gun, 1, uk))
            assertEquals("Авто зараз заряджається.", q(gun, 2, uk))
            for (other in listOf(null, 0, 3, -1, 13)) {
                for (l in listOf(pl, uk)) assertNull("$gun $other", q(gun, other, l))
            }
        }
        for (gun in listOf(null, 0)) for (status in listOf(null, 0, 1, 2, 3)) {
            for (l in listOf(pl, uk)) assertNull("gun=$gun status=$status", q(gun, status, l))
        }
    }

    // --- energy ---

    @Test fun `energy is the remaining kWh with one decimal`() {
        val d = diParsData(soc = 60).copy(batteryRemainKwh = 45.67)
        assertEquals("W baterii zostało 45,7 kilowatogodziny.", say(VehicleQuestion.ENERGY_KWH, d, pl))
        assertEquals("У батареї залишилось 45,7 кіловат-години.", say(VehicleQuestion.ENERGY_KWH, d, uk))
    }

    @Test fun `energy of zero next to a charge, negative, non finite or unknown has no answer`() {
        val bad = listOf<Pair<Double?, Int?>>(
            0.0 to 50, 0.0 to null, -3.0 to null, -3.0 to 50, Double.NaN to null, Double.POSITIVE_INFINITY to null, null to 50,
        )
        for ((kwh, soc) in bad) {
            val d = diParsData(soc = soc).copy(batteryRemainKwh = kwh)
            for (language in listOf(pl, uk)) assertNull("$kwh $soc", say(VehicleQuestion.ENERGY_KWH, d, language))
        }
    }

    // --- work mode ---

    @Test fun `work mode maps 1 2 and 3 and nothing else`() {
        assertEquals("Tryb napędu: elektryczny.", say(VehicleQuestion.WORK_MODE, diParsData(workMode = 1), pl))
        assertEquals("Tryb napędu: wymuszony elektryczny.", say(VehicleQuestion.WORK_MODE, diParsData(workMode = 2), pl))
        assertEquals("Tryb napędu: hybrydowy.", say(VehicleQuestion.WORK_MODE, diParsData(workMode = 3), pl))
        assertEquals("Режим роботи: електричний.", say(VehicleQuestion.WORK_MODE, diParsData(workMode = 1), uk))
        assertEquals("Режим роботи: примусовий електричний.", say(VehicleQuestion.WORK_MODE, diParsData(workMode = 2), uk))
        assertEquals("Режим роботи: гібридний.", say(VehicleQuestion.WORK_MODE, diParsData(workMode = 3), uk))
        for (other in listOf(null, 0, 4, -1)) {
            for (language in listOf(pl, uk)) assertNull("$other", say(VehicleQuestion.WORK_MODE, diParsData(workMode = other), language))
        }
    }

    // --- all closed ---

    @Test fun `everything closed is said so`() {
        assertEquals("Wszystko jest zamknięte.", say(VehicleQuestion.ALL_CLOSED, closedCar(), pl))
        assertEquals("Все зачинено.", say(VehicleQuestion.ALL_CLOSED, closedCar(), uk))
    }

    @Test fun `one open part is named`() {
        assertEquals(
            "Nie wszystko jest zamknięte. Otwarte: lewe przednie drzwi.",
            say(VehicleQuestion.ALL_CLOSED, closedCar().copy(doorFL = 1), pl),
        )
        assertEquals(
            "Не все зачинено. Відчинено: ліві передні двері.",
            say(VehicleQuestion.ALL_CLOSED, closedCar().copy(doorFL = 1), uk),
        )
        for (pane in listOf(1, 50, 100)) {
            assertEquals(
                "Nie wszystko jest zamknięte. Otwarte: szyberdach.",
                say(VehicleQuestion.ALL_CLOSED, closedCar().copy(sunroof = pane), pl),
            )
        }
    }

    @Test fun `several open parts are all named`() {
        val d = closedCar().copy(doorFR = 1, windowRR = 30, trunk = 3, hood = 1)
        assertEquals(
            "Nie wszystko jest zamknięte. Otwarte: prawe przednie drzwi, prawa tylna szyba, bagażnik, maska.",
            say(VehicleQuestion.ALL_CLOSED, d, pl),
        )
        assertEquals(
            "Не все зачинено. Відчинено: праві передні двері, праве заднє вікно, багажник, капот.",
            say(VehicleQuestion.ALL_CLOSED, d, uk),
        )
    }

    @Test fun `a missing or out of range reading is named, never reported as closed`() {
        val missing: List<Triple<String, String, (DiParsData) -> DiParsData>> = listOf(
            Triple("lewe przednie drzwi", "ліві передні двері") { it.copy(doorFL = null) },
            Triple("prawe przednie drzwi", "праві передні двері") { it.copy(doorFR = null) },
            Triple("lewe tylne drzwi", "ліві задні двері") { it.copy(doorRL = null) },
            Triple("prawe tylne drzwi", "праві задні двері") { it.copy(doorRR = null) },
            Triple("okno kierowcy", "вікно водія") { it.copy(windowFL = null) },
            Triple("okno pasażera", "вікно пасажира") { it.copy(windowFR = null) },
            Triple("lewa tylna szyba", "ліве заднє вікно") { it.copy(windowRL = null) },
            Triple("prawa tylna szyba", "праве заднє вікно") { it.copy(windowRR = null) },
            Triple("bagażnik", "багажник") { it.copy(trunk = null) },
            Triple("maska", "капот") { it.copy(hood = null) },
            Triple("bagażnik", "багажник") { it.copy(trunk = 0) },
            Triple("bagażnik", "багажник") { it.copy(trunk = 4) },
            Triple("lewe przednie drzwi", "ліві передні двері") { it.copy(doorFL = 2) },
            Triple("okno kierowcy", "вікно водія") { it.copy(windowFL = 101) },
            Triple("lewa tylna szyba", "ліве заднє вікно") { it.copy(windowRL = -1) },
            Triple("maska", "капот") { it.copy(hood = 2) },
        )
        for ((namePl, nameUk, change) in missing) {
            val d = change(closedCar())
            assertEquals("Odczytane drzwi i okna są zamknięte. Brak odczytu: $namePl.", say(VehicleQuestion.ALL_CLOSED, d, pl))
            assertEquals("Відомі двері й вікна зачинені. Немає даних: $nameUk.", say(VehicleQuestion.ALL_CLOSED, d, uk))
        }
        assertNull(say(VehicleQuestion.ALL_CLOSED, diParsData(), pl))
    }

    @Test fun `a car without a sunroof is simply closed`() {
        assertEquals("Wszystko jest zamknięte.", say(VehicleQuestion.ALL_CLOSED, closedCar().copy(sunroof = null), pl))
        assertEquals("Все зачинено.", say(VehicleQuestion.ALL_CLOSED, closedCar().copy(sunroof = null), uk))
    }

    @Test fun `a missing reading does not hide an open part`() {
        val d = closedCar().copy(doorFL = 1, hood = null)
        assertEquals("Nie wszystko jest zamknięte. Otwarte: lewe przednie drzwi. Brak odczytu: maska.", say(VehicleQuestion.ALL_CLOSED, d, pl))
        assertEquals("Не все зачинено. Відчинено: ліві передні двері. Немає даних: капот.", say(VehicleQuestion.ALL_CLOSED, d, uk))
    }

    @Test fun `no snapshot has no answer for any status question`() {
        for (q in listOf(
            VehicleQuestion.TIRE_PRESSURE, VehicleQuestion.MILEAGE, VehicleQuestion.BATTERY_TEMP,
            VehicleQuestion.CHARGING, VehicleQuestion.ENERGY_KWH, VehicleQuestion.ALL_CLOSED, VehicleQuestion.WORK_MODE,
        )) for (language in listOf(pl, uk)) assertNull("$q", say(q, null, language))
    }
}
