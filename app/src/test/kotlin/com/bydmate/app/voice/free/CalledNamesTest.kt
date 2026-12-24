package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.ParseResult.AppLaunch
import com.bydmate.app.voice.ParseResult.CloseApp
import com.bydmate.app.voice.ParseResult.Command
import com.bydmate.app.voice.ParseResult.Navigate
import com.bydmate.app.voice.ParseResult.Place
import com.bydmate.app.voice.ParseResult.RunRule
import com.bydmate.app.voice.ParseResult.SavePlace
import com.bydmate.app.voice.ParseResult.Sequence
import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

/** Names of automations, places and apps are compared whole, before their words are read as wishes. */
class CalledNamesTest {

    private val names = KnownNames(
        places = listOf("Dom", "Dom i ogród", "Дім та сад", "Działka"),
        rules = listOf(
            "Zamknij okna", "Ogrzej auto", "Jazda i muzyka", "Tryb 2, noc", "Wieczór", "Їду додому", "Вимкни світло", "Музика та 5 хвилин",
        ),
        apps = listOf("Mapy i nawigacja", "Карти та навігація", "Okna"),
    )

    private fun of(text: String, language: VoiceLanguage) = TestUnderstanding.of(text, language, names = names)

    private fun assertRuns(language: VoiceLanguage, vararg rows: Pair<String, ParseResult>) {
        val wrong = rows.mapNotNull { (text, expected) ->
            val got = of(text, language)
            "'$text' gave $got, not $expected".takeIf { (got as? Understanding.Run)?.result != expected }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test fun `an automation is found by its whole name`() {
        assertRuns(
            VoiceLanguage.PL,
            "uruchom automatyzację Zamknij okna" to RunRule("Zamknij okna"),
            "włącz scenariusz zamknij okno proszę" to RunRule("Zamknij okna"),
            "uruchom automatyzację o nazwie zamknij okna" to RunRule("Zamknij okna"),
            "odpal scenariusz ogrzej auto" to RunRule("Ogrzej auto"),
            "zrób regułę ogrzej auto" to RunRule("Ogrzej auto"),
            "uruchom automatyzację jazda i muzykę" to RunRule("Jazda i muzyka"),
            "uruchom automatyzację tryb dwa noc" to RunRule("Tryb 2, noc"),
            "uruchom automatyzację wieczór i zamknij okna" to Sequence(listOf(RunRule("Wieczór"), Command("车窗关闭"))),
        )
        assertRuns(
            VoiceLanguage.UK,
            "запусти автоматизацію Їду додому" to RunRule("Їду додому"),
            "увімкни правило вимкни світло" to RunRule("Вимкни світло"),
            "запусти сценарій музика та п'ять хвилин" to RunRule("Музика та 5 хвилин"),
        )
    }

    @Test fun `another verb or number is another automation, kept as it was said`() {
        assertRuns(
            VoiceLanguage.PL,
            "uruchom automatyzację tryb trzy noc" to RunRule("tryb trzy noc"),
            "uruchom automatyzację otwórz okna" to RunRule("otwórz okna"),
            "uruchom automatyzację umyj auto i jedź" to RunRule("umyj auto i jedź"),
        )
        assertRuns(VoiceLanguage.UK, "запусти автоматизацію у вимкни світло" to RunRule("увімкни світло"))
    }

    @Test fun `a slip in the name asks, a negation does nothing`() {
        val u = of("uruchom automatyzację zamknij okma", VoiceLanguage.PL)
        assertEquals(RunRule("Zamknij okna"), (u as? Understanding.Confirm)?.result)
        assertEquals(Understanding.None, of("nie uruchamiaj automatyzacji zamknij okna", VoiceLanguage.PL))
    }

    @Test fun `a place is found by its whole name`() {
        assertRuns(
            VoiceLanguage.PL,
            "nawiguj: Dom i ogród" to Place("Dom i ogród"),
            "jedź do domu i ogrodu" to Place("Dom i ogród"),
            "pokaż trasę do domu i ogrodu" to Place("Dom i ogród"),
            "pokaż na mapie dom i ogród" to Place("Dom i ogród", go = false),
        )
        assertRuns(VoiceLanguage.UK, "їдь до дім та сад" to Place("Дім та сад"))
    }

    @Test fun `a place is saved under its whole name, another wish aside`() {
        assertRuns(
            VoiceLanguage.PL,
            "zapisz to miejsce jako Dom i ogród" to SavePlace("Dom i ogród"),
            "zapisz to miejsce jako Sklep i myjnia" to SavePlace("sklep i myjnia"),
            "zapisz to miejsce jako sklep i włącz klimę" to Sequence(listOf(SavePlace("sklep"), Command("自动空调"))),
        )
    }

    @Test fun `an app is found by its whole name`() {
        assertRuns(
            VoiceLanguage.PL,
            "otwórz Mapy i nawigacja" to AppLaunch("Mapy i nawigacja"),
            "zamknij mapy i nawigację" to CloseApp("Mapy i nawigacja"),
            "otwórz aplikację okna" to AppLaunch("Okna"),
        )
        assertRuns(VoiceLanguage.UK, "відкрий Карти та навігація" to AppLaunch("Карти та навігація"))
    }

    @Test fun `a plain car command stays one whatever the names are`() {
        assertRuns(
            VoiceLanguage.PL,
            "zamknij okna" to Command("车窗关闭"), "otwórz okna" to Command("车窗全开"), "jedź do domu" to Navigate("home"),
        )
        assertRuns(
            VoiceLanguage.UK,
            "вимкни світло" to Command("关闭车内灯"), "їдь додому" to Navigate("home"), "їду додому" to Navigate("home"),
        )
    }
}
