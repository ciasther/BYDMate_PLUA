package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceUnsupportedTest {

    private val ids = listOf(
        "high_beam", "low_beam", "fog_light", "ambient_color", "dual_zone", "drl_auto", "phone_call", "sms", "weather",
        "wifi", "bluetooth", "screen_brightness", "mirror_fold", "massage", "horn", "wipers",
        "later", "reminder", "rule_off", "rule_add",
    )

    @Test fun `every feature the car lacks has a refusal of its own in both languages`() {
        val said = listOf(VoiceLanguage.PL, VoiceLanguage.UK).flatMap { language ->
            ids.map { id ->
                assertTrue(id, VoiceUnsupported.isKnown(id))
                VoiceUnsupported.message(id, language).also { assertTrue("$id $language", it.isNotBlank()) }
            }
        }
        assertEquals(2 * ids.size, said.toSet().size)
    }

    @Test fun `a refusal says what will not be done and what can be`() {
        assertEquals("Nie zadzwonię, tego nie umiem", VoiceUnsupported.message("phone_call", VoiceLanguage.PL))
        assertEquals("Скажу температуру надворі, але погоду не перевірю", VoiceUnsupported.message("weather", VoiceLanguage.UK))
        assertEquals("Mogę zrobić to teraz, ale na później nie zaplanuję", VoiceUnsupported.message("later", VoiceLanguage.PL))
        assertEquals("Можу зробити це зараз, але на потім не запланую", VoiceUnsupported.message("later", VoiceLanguage.UK))
        assertEquals("Przypomnień ani budzika nie ustawię, tego nie umiem", VoiceUnsupported.message("reminder", VoiceLanguage.PL))
        assertEquals("Нагадувань і будильника не поставлю, цього не вмію", VoiceUnsupported.message("reminder", VoiceLanguage.UK))
    }

    /** What each refusal offers, as a driver would ask for it right away; ids without a command to offer are left out. */
    private val offered = mapOf(
        "low_beam" to ("włącz światła dzienne" to "увімкни денні ходові вогні"),
        "ambient_color" to ("zmień jasność oświetlenia" to "зміни яскравість підсвітки"),
        "dual_zone" to ("ustaw temperaturę pasażera" to "встанови температуру для пасажира"),
        "drl_auto" to ("włącz światła dzienne" to "увімкни денні вогні"),
        "weather" to ("temperatura na zewnątrz" to "температура надворі"),
        "wifi" to ("włącz hotspot" to "увімкни точку доступу"),
        "screen_brightness" to ("wyłącz ekran" to "вимкни екран"),
        "mirror_fold" to ("ogrzej lusterka" to "обігрій дзеркала"),
        "massage" to ("włącz masaż kierowcy" to "увімкни масаж водія"),
        "horn" to ("włącz światła awaryjne" to "увімкни аварійну сигналізацію"),
        "later" to ("zrób to teraz" to "зроби це зараз"),
        "wipers" to ("włącz odmrażanie przedniej szyby" to "увімкни обігрів лобового скла"),
    )

    @Test fun `asking at once for what a refusal offers is no echo of it`() {
        val offers = Regex("\\b(mogę|powiem|можу|скажу)\\b", RegexOption.IGNORE_CASE)
        for (language in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            val offering = ids.filter { id -> VoiceUnsupported.message(id, language).split(' ', ',').any(offers::matches) }
            assertEquals("$language: refusals with an offer", offered.keys, offering.toSet())
            offering.forEach { assertNoEcho(it, language) }
        }
    }

    private fun assertNoEcho(id: String, language: VoiceLanguage) {
        val refusal = VoiceUnsupported.message(id, language)
        val said = offered.getValue(id).let { if (language == VoiceLanguage.UK) it.second else it.first }
        val filter = SelfEchoFilter { 10_000L }
        filter.noteSpoken(refusal)
        filter.onPlaybackEnd()
        assertFalse("'$said' after '$refusal'", filter.isTail(said, startAgeMs = 0))
        val tail = refusal.replace(",", "").split(' ').takeLast(2).joinToString(" ")
        assertTrue("the end of '$refusal' is an echo", filter.isTail(tail, startAgeMs = 0))
    }

    @Test fun `every feature the dictionaries refuse has its text`() {
        for (pack in listOf(VoiceLangPack.PL, VoiceLangPack.UK)) {
            val used = TestDictionaries.of(pack).phrases().mapNotNull { (it.second as? ParseResult.Unsupported)?.id }.toSet()
            assertTrue(pack.name, used.isNotEmpty())
            assertEquals(pack.name, emptySet<String>(), used - ids.toSet())
        }
    }

    @Test fun `an unknown feature is not known and has no text`() {
        assertFalse(VoiceUnsupported.isKnown("teleport"))
        assertThrows(NoSuchElementException::class.java) { VoiceUnsupported.message("teleport", VoiceLanguage.PL) }
        assertNotEquals(VoiceUnsupported.refusalCode("sms"), VoiceUnsupported.refusalCode("wifi"))
        assertEquals("unsupported:sms", VoiceUnsupported.refusalCode("sms"))
    }
}
