package com.bydmate.app.voice

import com.bydmate.app.data.automation.AppActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** App launch/install, navigation verbs and app actions: order inside [NluParser] and what must never match. */
class VoiceAppCommandsTest {

    private val pl = VoiceLanguage.PL
    private val uk = VoiceLanguage.UK

    private fun parse(text: String, lang: VoiceLanguage = pl) = NluParser.parse(text, lang)

    /** What the assistant does with [text]: apps are named in free speech, not in the dictionary. */
    private fun ran(text: String, lang: VoiceLanguage = pl) = TestUnderstanding.ran(text, lang)

    private fun isAppResult(r: ParseResult) = r is ParseResult.AppLaunch || r is ParseResult.AppInstall

    @Test fun `launch and install carry the spoken name`() {
        assertEquals(ParseResult.AppLaunch("waze"), ran("uruchom waze"))
        assertEquals(ParseResult.AppInstall("telegram"), ran("zainstaluj telegram"))
        assertEquals(ParseResult.AppLaunch("ютуб"), ran("запусти ютуб", uk))
        assertEquals(ParseResult.AppInstall("телеграм"), ran("встанови телеграм", uk))
    }

    @Test fun `a bare verb or a verb with only a filler noun is not an app command`() {
        for (t in listOf("uruchom", "zainstaluj", "uruchom aplikację", "zainstaluj aplikację", "odpal")) {
            assertFalse(t, isAppResult(ran(t)))
        }
        for (t in listOf("запусти", "встанови", "запусти застосунок")) assertFalse(t, isAppResult(ran(t, uk)))
    }

    @Test fun `a car word after the verb is never an app name`() {
        for (t in listOf("uruchom klimatyzację", "odpal klimatyzację", "zainstaluj klimatyzację", "uruchom wycieraczki", "włącz wycieraczki")) {
            assertFalse("$t -> ${ran(t)}", isAppResult(ran(t)))
        }
    }

    @Test fun `an app of thirteen words or more is not installed, twelve is allowed`() {
        val twelve = (1..12).joinToString(" ") { "app$it" }
        assertEquals(ParseResult.AppInstall(twelve), ran("zainstaluj $twelve"))
        for (verb in listOf("zainstaluj", "uruchom")) assertEquals(verb, ParseResult.Unrecognized, ran("$verb $twelve app13"))
    }

    @Test fun `a command phrase wins over an app reading`() {
        assertEquals(listOf("自动空调"), TestUnderstanding.commands(ran("włącz klimatyzację")))
    }

    @Test fun `a typo of the verb still means the named app`() {
        assertEquals(ParseResult.AppLaunch("waze"), ran("uruhom waze"))
    }

    @Test fun `a typo too far to be sure of runs nothing and turns into nothing else`() {
        for ((t, own) in listOf(
            "uruchon waze" to ParseResult.AppLaunch("waze"), "zainstalój telegram" to ParseResult.AppInstall("telegram"),
        )) {
            assertEquals(t, ParseResult.Unrecognized, ran(t))
            assertTrue(t, TestUnderstanding.asked(t, pl) in listOf(null, own))
        }
        val highBeam = "włącz światła drogowee"
        assertEquals(ParseResult.Unrecognized, ran(highBeam))
        val asked = TestUnderstanding.asked(highBeam, pl)
        assertTrue("$asked", asked == null || asked is ParseResult.Choice)
        val otherThanLights = TestUnderstanding.commands(asked) - setOf("打开车内灯", "氛围灯打开", "打开日行灯")
        assertEquals("a question about lights only", emptyList<String>(), otherThanLights)
    }

    @Test fun `a misheard car command never starts an app`() {
        val r = TestUnderstanding.ran("odpal klimy.", pl)
        assertFalse("a car word is never an app name: $r", r == ParseResult.AppLaunch("klimy"))
    }

    @Test fun `navigation verbs go to a place and never swallow a number or a temperature request`() {
        val go = parse("dawaj do Krakowa")
        assertTrue(go.toString(), go is ParseResult.NavigateSearch && go.query == "krakowa" && go.go)
        for (t in listOf("dawaj na 22", "dawaj 22 stopnie", "dawaj cieplej")) {
            val r = parse(t)
            assertFalse("$t -> $r", r is ParseResult.NavigateSearch || r is ParseResult.Navigate)
        }
        for (t in listOf("давай на 22", "давай 22 градуси")) {
            val r = parse(t, uk)
            assertFalse("$t -> $r", r is ParseResult.NavigateSearch || r is ParseResult.Navigate)
        }
    }

    @Test fun `a typo of the navigation verb with a car word is not a route`() {
        val r = TestUnderstanding.ran("daj cieplej", pl)
        assertFalse(r.toString(), r is ParseResult.NavigateSearch || r is ParseResult.Navigate)
    }

    @Test fun `a typo means what the phrase without it does`() {
        val sentry = ParseResult.AppAction(AppActions.sentry(true))
        for ((t, lang, own) in listOf(
            Triple("włącz tryb wartownik", pl, sentry), Triple("włącz tryb wartowniko", pl, sentry),
            Triple("увімкни дальнє світлоо", uk, ParseResult.Unsupported("high_beam")),
            Triple("co mogę powiedziećć", pl, ParseResult.Help), Triple("pomocc", pl, ParseResult.Help),
            Triple("що я можу сказатии", uk, ParseResult.Help),
        )) assertEquals(t, own, TestUnderstanding.ran(t, lang))
    }

    @Test fun `exact phrases give the app action, unsupported and help results`() {
        assertEquals(ParseResult.AppAction(AppActions.sentry(true)), parse("włącz tryb wartownika"))
        assertEquals(ParseResult.Unsupported("high_beam"), parse("włącz światła drogowe"))
        assertEquals(ParseResult.Unsupported("high_beam"), parse("увімкни дальнє світло", uk))
        assertEquals(ParseResult.Help, parse("co mogę powiedzieć"))
        assertEquals(ParseResult.Help, parse("що я можу сказати", uk))
    }

    @Test fun `russian has no app commands`() {
        val r = parse("запусти ютуб", VoiceLanguage.RU)
        assertFalse(r.toString(), isAppResult(r))
    }
}
