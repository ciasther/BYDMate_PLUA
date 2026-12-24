package com.bydmate.app.voice

import android.util.Log
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.ui.navigation.ExternalRoute
import com.bydmate.app.voice.answers.VehicleAnswer
import com.bydmate.app.voice.answers.VehicleAnswers
import com.bydmate.app.voice.run.LocalActions
import com.bydmate.app.voice.run.LocalClimate
import com.bydmate.app.voice.run.LocalGoals
import com.bydmate.app.voice.run.LocalRules
import com.bydmate.app.voice.run.LocalTexts
import com.bydmate.app.voice.run.Outcome
import com.bydmate.app.voice.session.CommandTools

/**
 * Carries out what a Polish or Ukrainian driver asked for and tells what came of each part; says and
 * shows nothing itself. Everything goes through the dispatcher, the rule engine and their gates.
 */
internal class LocalRunner(
    private val tools: CommandTools,
    val actions: LocalActions,
    val climate: LocalClimate,
    val goals: LocalGoals,
    val rules: LocalRules,
    private val answers: () -> VehicleAnswers?,
) {
    /** Empty for what is no action of its own ("nieważne", "koniec"). [confirmed]: the driver has said yes to exactly this. */
    suspend fun run(result: ParseResult, language: VoiceLanguage, confirmed: Boolean = false): List<Outcome> = when (result) {
        is ParseResult.Sequence -> result.parts.flatMap { part(it, language) }
        is ParseResult.Command -> actions.commands(result.commands, language)
        is ParseResult.RelativeTemp -> climate.temp(result.sign, language)
        is ParseResult.Step -> climate.step(result, language)
        is ParseResult.Volume -> listOf(volume(result, language))
        is ParseResult.Ask -> listOf(answer(result, language))
        is ParseResult.RunRule -> listOf(rules.run(result.name, language))
        is ParseResult.Unsupported -> listOf(unsupported(result, language))
        ParseResult.Help -> listOf(help(language))
        else -> listOfNotNull(goal(result, language, confirmed) ?: online(result, language))
    }

    /** A part that would need a word with the driver first is told, never left out in silence. */
    private suspend fun part(result: ParseResult, language: VoiceLanguage): List<Outcome> = run(result, language).ifEmpty {
        if (result == ParseResult.End || result is ParseResult.Courtesy) emptyList()
        else listOf(Outcome.Refused("unclear part", LocalTexts.sayAgain(language), VoiceRefusal.UNRECOGNIZED, reason = null))
    }

    private suspend fun goal(result: ParseResult, language: VoiceLanguage, confirmed: Boolean): Outcome? = when (result) {
        is ParseResult.Navigate -> goals.homeOrWork(result, language)
        ParseResult.OpenNavigator -> goals.openNavigator(language)
        ParseResult.CloseNavigator -> goals.closeNavigator(language)
        is ParseResult.Place -> goals.place(result, language)
        is ParseResult.SavePlace -> goals.save(result, replace = confirmed, language)
        else -> null
    }

    private suspend fun volume(result: ParseResult.Volume, language: VoiceLanguage): Outcome =
        actions.app(ActionDef(command = "media_volume", displayName = "media_volume", kind = "media_volume", payload = result.payload),
            Outcome.Done("media_volume=${result.payload}", result), language)

    /** Transport keys, music, map search, YouTube and other apps. A missing app is said plainly, never replaced by another one. */
    private suspend fun online(result: ParseResult, language: VoiceLanguage): Outcome? {
        val pack = VoiceLangPack.of(language) ?: return null
        fun missing(label: String, text: String, reason: String) = Outcome.Refused(label, text, VoiceRefusal.DISPATCH_FAILED, reason)
        return when (val plan = tools.online.plan(result, language)) {
            null -> null
            is VoiceOnlineActions.Plan.Missing -> missing(plan.label, pack.appNotInstalled(plan.app), "app not installed: ${plan.app}")
            is VoiceOnlineActions.Plan.ChooseMusicApp -> missing(plan.label, pack.chooseMusicApp, "music app not chosen")
            is VoiceOnlineActions.Plan.NotFound -> missing(plan.label, VoiceRefusalText.appNotFound(language, plan.name), "app not found")
            is VoiceOnlineActions.Plan.CarPart -> missing(plan.label, VoiceRefusalText.carPartStays(language), "part of the car")
            is VoiceOnlineActions.Plan.Run ->
                actions.app(plan.action, Outcome.Done(plan.label, result, closes = plan.closeSession), language, plan.failureText)
        }
    }

    private suspend fun answer(ask: ParseResult.Ask, language: VoiceLanguage): Outcome {
        val label = "ask:${ask.question.id}"
        return when (val answer = answers()?.answer(ask.question, language)) {
            is VehicleAnswer.Text -> Outcome.Told(label, answer.text)
            else -> Outcome.NoData(label, LocalTexts.noData(language))
        }
    }

    /** A feature the app does not drive: refused with its own code, nothing is dispatched. */
    private fun unsupported(result: ParseResult.Unsupported, language: VoiceLanguage): Outcome {
        val text = VoiceUnsupported.message(result.id, language)
        return Outcome.Refused("unsupported=${result.id}", text, VoiceUnsupported.refusalCode(result.id), text, VoiceJournalEntry.Route.REFUSED)
    }

    private fun help(language: VoiceLanguage): Outcome {
        val opened = runCatching { tools.context.startActivity(ExternalRoute.intent(tools.context, ExternalRoute.VOICE_HELP)) }
            .onFailure { Log.w("VoiceController", "open voice help failed: ${it.message}") }
            .isSuccess
        return if (opened) Outcome.Told("help", VoiceRefusalText.openingHelp(language))
        else Outcome.Refused("help", LocalTexts.failed(language, reason = null), VoiceRefusal.DISPATCH_FAILED, "help screen not opened")
    }
}
