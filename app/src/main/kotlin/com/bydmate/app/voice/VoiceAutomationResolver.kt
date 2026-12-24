package com.bydmate.app.voice

import com.bydmate.app.data.local.dao.RuleDao
import com.bydmate.app.data.local.entity.TriggerDef
import javax.inject.Inject
import javax.inject.Singleton

/** A user automation picked by its voice-trigger phrase. */
data class VoiceAutomationMatch(val ruleId: Long, val ruleName: String)

/**
 * Maps a recognized transcript to a user automation whose voice-trigger phrase is the whole
 * utterance, word for word after normalization ([VoicePhrase.isExact]). A match outranks every
 * other resolver (see VoiceController.resolve).
 */
@Singleton
class VoiceAutomationResolver @Inject constructor(
    private val ruleDao: RuleDao,
) {
    /** The first enabled rule whose voice phrase is the whole of [transcript]. */
    suspend fun match(transcript: String): VoiceAutomationMatch? =
        ruleDao.getEnabled().firstOrNull { rule ->
            voicePhrases(rule.triggers).any { VoicePhrase.isExact(transcript, it) }
        }?.let { VoiceAutomationMatch(it.id, it.name) }

    /** [transcript] is close to, but not, the voice phrase of an enabled rule: a misheard trigger,
     *  which the fuzzy dictionary match must not turn into some other command. */
    suspend fun isNear(transcript: String): Boolean =
        ruleDao.getEnabled().any { rule -> voicePhrases(rule.triggers).any { VoicePhrase.isNear(transcript, it) } }

    /** Every enabled rule called [name], as the driver's list shows them. */
    suspend fun named(name: String): List<VoiceAutomationMatch> =
        ruleDao.getEnabled().filter { it.name.trim().equals(name.trim(), ignoreCase = true) }.map { VoiceAutomationMatch(it.id, it.name) }

    private fun voicePhrases(triggersJson: String): List<String> =
        TriggerDef.listFromJson(triggersJson).filter { it.kind == "voice" }.map { it.value }
}
