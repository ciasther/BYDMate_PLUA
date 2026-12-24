package com.bydmate.app.voice.speech

import com.bydmate.app.voice.ParseResult

/** The [SpeechTable] row of a result that is not a vehicle command; [name] fills its {name}. */
internal class ResultKey(val key: String, val name: String? = null)

internal object ResultKeys {

    /** Null when the result is not an action to announce (a question, a choice, "nieważne", "koniec"). */
    fun of(r: ParseResult): ResultKey? = when (r) {
        is ParseResult.RelativeTemp -> ResultKey("TEMP:${signed(r.sign)}")
        is ParseResult.Volume -> ResultKey("VOL:${r.payload}")
        is ParseResult.Step -> ResultKey("STEP:${r.target.id}:${signed(r.delta)}")
        is ParseResult.AppAction -> ResultKey(listOfNotNull("ACTION", r.action.kind, r.action.payload).joinToString(":"))
        is ParseResult.RunRule -> ResultKey("RULE", said(r.name))
        ParseResult.Undo -> ResultKey("UNDO")
        ParseResult.Help -> ResultKey("HELP")
        else -> media(r) ?: navigation(r) ?: app(r)
    }

    private fun media(r: ParseResult): ResultKey? = when (r) {
        ParseResult.Music -> ResultKey("MUSIC")
        is ParseResult.Media -> ResultKey("MEDIA:${r.key}")
        is ParseResult.PlayMusic -> ResultKey("PLAY", said(r.query))
        is ParseResult.YouTube -> ResultKey("YOUTUBE", said(r.query))
        else -> null
    }

    private fun navigation(r: ParseResult): ResultKey? = when (r) {
        is ParseResult.Navigate -> ResultKey(if (r.go) "NAVIGATE:${r.shortcut}" else "ROUTE:${r.shortcut}")
        ParseResult.OpenNavigator -> ResultKey("OPEN_NAVIGATOR")
        ParseResult.CloseNavigator -> ResultKey("CLOSE_NAVIGATOR")
        is ParseResult.NavigateSearch -> ResultKey(if (r.go) "SEARCH_GO" else "SEARCH", said(r.query))
        is ParseResult.Place -> ResultKey(if (r.go) "PLACE_GO" else "PLACE", said(r.name))
        is ParseResult.SavePlace -> ResultKey("SAVE_PLACE", said(r.name))
        else -> null
    }

    private fun app(r: ParseResult): ResultKey? = when (r) {
        is ParseResult.AppLaunch -> ResultKey("APP_LAUNCH", said(r.name))
        is ParseResult.CloseApp -> ResultKey("APP_CLOSE", said(r.name))
        is ParseResult.AppInstall -> ResultKey("APP_INSTALL", said(r.query))
        else -> null
    }

    private fun signed(n: Int): String = if (n > 0) "+$n" else "$n"

    /** Recognized text is lower case: names read better with a capital. */
    private fun said(text: String): String = text.trim().replaceFirstChar { it.uppercase() }
}
