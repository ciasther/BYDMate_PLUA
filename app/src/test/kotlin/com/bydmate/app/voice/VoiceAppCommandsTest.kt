package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** App launch/install, navigation verbs and app actions: order inside [NluParser] and what must never match. */
class VoiceAppCommandsTest {

    private val pl = VoiceLanguage.PL
    private val uk = VoiceLanguage.UK

    private fun parse(text: String, lang: VoiceLanguage = pl, fuzzy: Boolean = false) = NluParser.parse(text, lang, fuzzy)

    private fun isAppResult(r: ParseResult) = r is ParseResult.AppLaunch || r is ParseResult.AppInstall

    @Test fun `launch and install carry the spoken name`() {
        assertEquals(ParseResult.AppLaunch("waze"), parse("uruchom waze"))
        assertEquals(ParseResult.AppInstall("telegram"), parse("zainstaluj telegram"))
        assertEquals(ParseResult.AppLaunch("ютуб"), parse("запусти ютуб", uk))
        assertEquals(ParseResult.AppInstall("телеграм"), parse("встанови телеграм", uk))
    }

    @Test fun `a bare verb or a verb with only a filler noun is not an app command`() {
        for (t in listOf("uruchom", "zainstaluj", "uruchom aplikację", "zainstaluj aplikację", "odpal")) {
            assertFalse(t, isAppResult(parse(t)))
        }
        for (t in listOf("запусти", "встанови", "запусти застосунок")) assertFalse(t, isAppResult(parse(t, uk)))
    }

    @Test fun `a car word after the verb is never an app name`() {
        for (t in listOf("uruchom klimatyzację", "odpal klimatyzację", "zainstaluj klimatyzację", "uruchom wycieraczki", "włącz wycieraczki")) {
            assertFalse("$t -> ${parse(t)}", isAppResult(parse(t)))
        }
    }

    @Test fun `a name of thirteen words or more is refused, twelve is allowed`() {
        val twelve = (1..12).joinToString(" ") { "app$it" }
        assertEquals(ParseResult.AppLaunch(twelve), parse("uruchom $twelve"))
        assertFalse(isAppResult(parse("uruchom $twelve app13")))
    }

    @Test fun `a command phrase wins over an app reading`() {
        assertTrue(parse("włącz klimatyzację") is ParseResult.Command)
        assertFalse(isAppResult(parse("włącz klimatyzację")))
    }

    @Test fun `fuzzy never turns a typo of the verb into an app launch`() {
        for (t in listOf("uruchon waze", "uruhom waze", "zainstalój telegram")) {
            assertFalse("$t -> ${parse(t, fuzzy = true)}", isAppResult(parse(t, fuzzy = true)))
        }
    }

    @Test fun `a misheard car command never starts an app through fuzzy`() {
        val r = parse("odpal klimy.", fuzzy = true)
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
        val r = parse("daj cieplej", fuzzy = true)
        assertFalse(r.toString(), r is ParseResult.NavigateSearch || r is ParseResult.Navigate)
    }

    @Test fun `fuzzy never runs or proposes an app action, an unsupported feature or help`() {
        val typos = mapOf(
            "włącz tryb wartownik" to pl, "włącz tryb wartowniko" to pl, "włącz światła drogowee" to pl,
            "co mogę powiedziećć" to pl, "pomocc" to pl, "що я можу сказатии" to uk, "увімкни дальнє світлоо" to uk,
        )
        for ((t, lang) in typos) {
            val r = parse(t, lang, fuzzy = true)
            assertFalse("$t -> $r", r is ParseResult.AppAction || r is ParseResult.Unsupported || r is ParseResult.Help)
        }
    }

    @Test fun `exact phrases give the app action, unsupported and help results`() {
        assertEquals(ParseResult.AppAction(com.bydmate.app.data.automation.AppActions.sentry(true)), parse("włącz tryb wartownika"))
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
