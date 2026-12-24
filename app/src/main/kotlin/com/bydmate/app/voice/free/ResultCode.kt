package com.bydmate.app.voice.free

import com.bydmate.app.data.automation.AppActions
import com.bydmate.app.voice.CourtesyKind
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.StepTarget
import com.bydmate.app.voice.VehicleQuestion
import com.bydmate.app.voice.VoiceUnsupported

/** The written form of a result in the lexicon: "ASK:soc", "TEMP:+1", "ACTION:go_home" or vehicle commands joined by "+". */
internal object ResultCode {
    private val WORDS: Map<String, ParseResult> = mapOf(
        "UNDO" to ParseResult.Undo, "CANCEL" to ParseResult.Cancel, "END" to ParseResult.End, "HELP" to ParseResult.Help,
        "MUSIC" to ParseResult.Music, "OPEN_NAVIGATOR" to ParseResult.OpenNavigator,
        "CLOSE_NAVIGATOR" to ParseResult.CloseNavigator,
    )

    /** Throws [IllegalArgumentException] on an unknown code. */
    fun parse(code: String): ParseResult =
        WORDS[code] ?: code.substringAfter(':', "").let { goal(code.substringBefore(':'), it) ?: coded(code.substringBefore(':'), it) } ?: commands(code)

    private fun goal(head: String, value: String): ParseResult? = when (head) {
        "NAVIGATE" -> ParseResult.Navigate(value)
        "ROUTE" -> ParseResult.Navigate(value, go = false)
        "SEARCH" -> ParseResult.NavigateSearch(value.replace('_', ' '), go = false)
        "APP_LAUNCH" -> ParseResult.AppLaunch(value)
        "CLOSE_APP" -> ParseResult.CloseApp(value)
        else -> null
    }

    private fun coded(head: String, value: String): ParseResult? = when (head) {
        "ASK" -> ParseResult.Ask(requireNotNull(VehicleQuestion.of(value)) { "unknown question \"$value\"" })
        "TEMP" -> ParseResult.RelativeTemp(value.toInt())
        "VOL" -> ParseResult.Volume(value)
        "MEDIA" -> ParseResult.Media(value)
        "STEP" -> step(value)
        "ACTION" -> ParseResult.AppAction(requireNotNull(AppActions.voice(value)) { "unknown action \"$value\"" })
        "UNSUPPORTED" -> ParseResult.Unsupported(value).also { require(VoiceUnsupported.isKnown(value)) { "unknown feature \"$value\"" } }
        "COURTESY" -> ParseResult.Courtesy(requireNotNull(CourtesyKind.entries.firstOrNull { it.id == value }) { "unknown courtesy \"$value\"" })
        else -> null
    }

    private fun step(value: String): ParseResult.Step {
        val id = value.substringBeforeLast(':')
        val target = requireNotNull(StepTarget.entries.firstOrNull { it.id == id }) { "unknown step \"$id\"" }
        return ParseResult.Step(target, value.substringAfterLast(':').toInt())
    }

    private fun commands(code: String): ParseResult {
        require(':' !in code && code.any { it > '\u2E80' }) { "bad result \"$code\"" }
        return ParseResult.Command(code.split('+'))
    }
}
