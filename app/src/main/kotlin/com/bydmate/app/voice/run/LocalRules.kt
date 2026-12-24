package com.bydmate.app.voice.run

import com.bydmate.app.data.automation.ActionDispatcher.BlockReason
import com.bydmate.app.data.automation.AutomationEngine
import com.bydmate.app.data.automation.VoiceFireResult
import com.bydmate.app.voice.ChoiceOption
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceAutomationMatch
import com.bydmate.app.voice.VoiceAutomationResolver
import com.bydmate.app.voice.VoiceGate
import com.bydmate.app.voice.VoiceJournalEntry.Route
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceRefusal

/** Starts the driver's automations. */
internal class LocalRules(
    private val gate: VoiceGate,
    private val engine: AutomationEngine,
    private val resolver: VoiceAutomationResolver,
) {
    /** The buttons of "which one?" when several automations are called [name]; null when there is no doubt. */
    suspend fun choice(name: String): List<ChoiceOption>? = resolver.named(name).takeIf { it.size > 1 }
        ?.mapIndexed { i, rule -> ChoiceOption(listOf("${rule.ruleName} ${i + 1}"), listOf("$OPTION${rule.ruleId}")) }

    /** The automation a button of [choice] stands for; null for an option of vehicle commands. */
    fun chosen(option: ChoiceOption): VoiceAutomationMatch? =
        option.commands.singleOrNull()?.takeIf { it.startsWith(OPTION) }?.removePrefix(OPTION)?.toLongOrNull()
            ?.let { VoiceAutomationMatch(it, option.labels.first()) }

    suspend fun run(name: String, language: VoiceLanguage): Outcome {
        val rules = resolver.named(name)
        return when (rules.size) {
            0 -> refused(name, LocalNameTexts.unknownRule(language, name), VoiceRefusal.RULE_NOT_FOUND)
            1 -> run(rules.single(), language)
            else -> refused(name, LocalNameTexts.severalRules(language, name), VoiceRefusal.RULE_NOT_FOUND)
        }
    }

    suspend fun run(rule: VoiceAutomationMatch, language: VoiceLanguage): Outcome {
        val name = rule.ruleName
        val did = ParseResult.RunRule(name)
        return when (engine.fireVoiceRule(rule.ruleId, gate.vehicleSnapshot())) {
            // Its actions are only handed over to the engine by now, and may hold a delay: "Uruchamiam ...".
            VoiceFireResult.Fired -> Outcome.Done(name, did, route = Route.AUTOMATION)
            VoiceFireResult.Confirming -> Outcome.Done(name, did, LocalTexts.confirmOnScreen(language), route = Route.AUTOMATION)
            VoiceFireResult.ParkRequired -> refused(name, LocalNameTexts.ruleNeedsPark(language), VoiceRefusal.gate("park_required"))
            VoiceFireResult.SpeedUnknown -> refused(name, LocalGateTexts.of(language, SPEED_UNKNOWN), VoiceRefusal.gate("speed_unknown"))
            VoiceFireResult.NotFound -> refused(name, LocalNameTexts.unknownRule(language, name), VoiceRefusal.RULE_NOT_FOUND)
        }
    }

    private fun refused(name: String, text: String, code: String) = Outcome.Refused(name, text, code, reason = null, route = Route.AUTOMATION)

    private companion object {
        /** Never sent anywhere: [run] takes the rule itself. */
        const val OPTION = "rule:"
        val SPEED_UNKNOWN = BlockReason.SpeedUnknown
    }
}
