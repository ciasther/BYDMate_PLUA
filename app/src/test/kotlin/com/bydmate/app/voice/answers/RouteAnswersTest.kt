package com.bydmate.app.voice.answers

import com.bydmate.app.navdata.NavGuidanceHub.Snapshot
import com.bydmate.app.voice.VehicleQuestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class RouteAnswersTest {

    private val zone = ZoneOffset.UTC
    private val now = LocalDateTime.of(2026, 12, 23, 9, 5).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun way(km: Int) = Snapshot(active = true, totalDistMeters = km * 1000)

    private fun reach(km: Int, range: Double?, hybrid: Boolean = false, uk: Boolean = false) = RouteAnswers.canReach(way(km), range, hybrid, uk)

    // --- can I reach it ---

    @Test fun `enough range is a plain yes`() {
        assertEquals("Tak. Do celu 100 kilometrów, zasięg 200 kilometrów.", reach(100, 200.0))
        assertEquals("Так. До мети 100 кілометрів, запас ходу 200 кілометрів.", reach(100, 200.0, uk = true))
    }

    @Test fun `a long way needs 15 percent to spare`() {
        assertEquals("Tak. Do celu 200 kilometrów, zasięg 230 kilometrów.", reach(200, 230.0))
        assertEquals("Na styk: do celu 200 kilometrów, zasięg 230 kilometrów. Lepiej doładować po drodze.", reach(200, 229.9))
        assertEquals("Впритул: до мети 200 кілометрів, запас ходу 229 кілометрів. Краще підзарядитися дорогою.", reach(200, 229.0, uk = true))
    }

    @Test fun `a short way needs 10 kilometres to spare`() {
        assertEquals("Tak. Do celu 20 kilometrów, zasięg 30 kilometrów.", reach(20, 30.0))
        assertEquals("Na styk: do celu 20 kilometrów, zasięg 29 kilometrów. Lepiej doładować po drodze.", reach(20, 29.0))
    }

    @Test fun `too short a range is a no, the exact distance is still close`() {
        assertEquals("Nie na tym ładowaniu: do celu 100 kilometrów, zasięg 99 kilometrów.", reach(100, 99.0))
        assertEquals("На цьому заряді ні: до мети 100 кілометрів, запас ходу 99 кілометрів.", reach(100, 99.0, uk = true))
        assertEquals("Na styk: do celu 100 kilometrów, zasięg 100 kilometrów. Lepiej doładować po drodze.", reach(100, 100.0))
    }

    @Test fun `a hybrid may refuel too`() {
        assertEquals("Nie bez tankowania albo ładowania: do celu 100 kilometrów, zasięg 50 kilometrów.", reach(100, 50.0, hybrid = true))
        assertEquals("Без заправки чи заряджання ні: до мети 100 кілометрів, запас ходу 50 кілометрів.", reach(100, 50.0, hybrid = true, uk = true))
        assertEquals("Na styk: do celu 100 kilometrów, zasięg 105 kilometrów. Lepiej zatankować albo doładować po drodze.", reach(100, 105.0, hybrid = true))
    }

    @Test fun `without a route or its length only the range is said`() {
        val off = Snapshot(active = false, totalDistMeters = 50_000)
        assertEquals("Nawigacja teraz nie prowadzi. Zasięg to 200 kilometrów.", RouteAnswers.canReach(off, 200.0, false, false))
        assertEquals("Навігація зараз не веде. Запас ходу 200 кілометрів.", RouteAnswers.canReach(off, 200.0, false, true))
        assertEquals("Nawigacja nie podaje odległości do celu. Zasięg to 200 kilometrów.", reach(0, 200.0))
        assertEquals("Навігація не показує відстань до мети. Запас ходу 200 кілометрів.", reach(0, 200.0, uk = true))
    }

    @Test fun `without a real range there is no answer`() {
        for (bad in listOf(null, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) assertNull("$bad", reach(100, bad))
    }

    // --- guidance ---

    private fun nav(q: VehicleQuestion, s: Snapshot, uk: Boolean = false) = RouteAnswers.nav(q, s, now, zone, uk)

    @Test fun `arrival time and the way left`() {
        val s = way(82).copy(etaSeconds = 3900)
        assertEquals("Do celu: 1 godzina 5 minut, 82 kilometry. Na miejscu o 10:10.", nav(VehicleQuestion.NAV_ETA, s))
        assertEquals("До мети: 1 година 5 хвилин, 82 кілометри. Прибуття о 10:10.", nav(VehicleQuestion.NAV_ETA, s, uk = true))
        assertEquals("Do celu: 82 kilometry.", nav(VehicleQuestion.NAV_ETA, way(82)))
        assertNull(nav(VehicleQuestion.NAV_ETA, Snapshot(active = true)))
    }

    @Test fun `the next turn`() {
        val s = way(5).copy(maneuverGaode = 1, distanceMeters = 300)
        assertEquals("Za 300 metrów skręć w lewo.", nav(VehicleQuestion.NAV_NEXT, s))
        assertEquals("Через 300 метрів поверніть ліворуч.", nav(VehicleQuestion.NAV_NEXT, s, uk = true))
        assertEquals("Za 1,5 kilometra zawróć.", nav(VehicleQuestion.NAV_NEXT, s.copy(maneuverGaode = 9, distanceMeters = 1500)))
        assertEquals("Skręć w lewo.", nav(VehicleQuestion.NAV_NEXT, s.copy(distanceMeters = 0)))
        assertEquals("Na rondzie zjazd numer 2.", nav(VehicleQuestion.NAV_NEXT, s.copy(maneuverGaode = 26, distanceMeters = 0)))
        assertNull(nav(VehicleQuestion.NAV_NEXT, s.copy(maneuverGaode = 99)))
    }

    @Test fun `the speed limit`() {
        assertEquals("Ograniczenie prędkości: 50 kilometrów na godzinę.", nav(VehicleQuestion.NAV_LIMIT, way(5).copy(speedLimit = 50)))
        assertEquals("Обмеження швидкості: 50 кілометрів на годину.", nav(VehicleQuestion.NAV_LIMIT, way(5).copy(speedLimit = 50), uk = true))
        assertNull(nav(VehicleQuestion.NAV_LIMIT, way(5)))
    }

    @Test fun `stopped guidance answers nothing even with old figures`() {
        val s = Snapshot(active = false, etaSeconds = 600, totalDistMeters = 5000, speedLimit = 50, maneuverGaode = 1)
        for (q in listOf(VehicleQuestion.NAV_ETA, VehicleQuestion.NAV_NEXT, VehicleQuestion.NAV_LIMIT)) assertNull("$q", nav(q, s))
    }

    // --- music and the clock ---

    @Test fun `what plays now`() {
        assertEquals("Teraz gra: Queen, Bohemian Rhapsody.", RouteAnswers.playing(NowPlaying("Bohemian Rhapsody", "Queen"), false))
        assertEquals("Зараз грає: Queen.", RouteAnswers.playing(NowPlaying(" ", "Queen"), true))
        assertEquals("Teraz nic nie gra.", RouteAnswers.playing(NowPlaying(null, null), false))
        assertEquals("Зараз нічого не грає.", RouteAnswers.playing(NowPlaying(null, null), true))
        assertNull(RouteAnswers.playing(null, false))
    }

    @Test fun `the time and the date`() {
        assertEquals("Jest 9:05.", RouteAnswers.clock(VehicleQuestion.TIME_NOW, now, zone, false))
        assertEquals("Зараз 9:05.", RouteAnswers.clock(VehicleQuestion.TIME_NOW, now, zone, true))
        assertEquals("Dziś środa, 23 grudnia.", RouteAnswers.clock(VehicleQuestion.DATE_TODAY, now, zone, false))
        assertEquals("Сьогодні середа, 23 грудня.", RouteAnswers.clock(VehicleQuestion.DATE_TODAY, now, zone, true))
    }
}
