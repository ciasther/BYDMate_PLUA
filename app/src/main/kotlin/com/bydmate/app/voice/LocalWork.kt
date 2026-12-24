package com.bydmate.app.voice

import com.bydmate.app.voice.free.TurnMemory
import com.bydmate.app.voice.run.LocalLevelTexts
import com.bydmate.app.voice.run.LocalTexts
import com.bydmate.app.voice.run.Outcome
import com.bydmate.app.voice.run.OutcomeSpeech
import com.bydmate.app.voice.session.TurnRecall
import com.bydmate.app.voice.session.UndoSlot

/** Runs things and remembers the last one done: what "a bit more" goes on from and what an undo brings back.
 *  Both outlive the conversation. */
internal class LocalWork(val runner: LocalRunner, private val gate: VoiceGate, clock: () -> Long) {
    private val recall = TurnRecall(clock)
    private val undoSlot = UndoSlot(clock)

    val memory: TurnMemory? get() = recall.recall()
    val canUndo: Boolean get() = undoSlot.isKept

    suspend fun placeExists(name: String): Boolean = runner.goals.places()?.exists(name) == true

    suspend fun run(result: ParseResult, language: VoiceLanguage, phrase: String, confirmed: Boolean): List<Outcome> {
        // Read just before: an old snapshot would bring back something that was not so.
        val before = gate.freshSnapshot()?.let { if (VoiceUndo.needsSeats(result)) runner.climate.withKnownSeats(it) else it }
        val volume = runner.actions.mediaVolume()
        val earlier = undoSlot.lift()
        val outcomes = runner.run(result, language, confirmed)
        val done = outcomes.filterIsInstance<Outcome.Done>().map { it.did }
        if (done.isEmpty()) {
            undoSlot.restore(earlier)
            return outcomes
        }
        recall.keep(TurnMemory(result, phrase))
        undoSlot.keep(VoiceUndo.inverse(done.singleOrNull() ?: ParseResult.Sequence(done), before, volume))
        return outcomes
    }

    suspend fun fire(rule: VoiceAutomationMatch, language: VoiceLanguage, phrase: String): Outcome {
        val earlier = undoSlot.lift()
        val outcome = runner.rules.run(rule, language)
        if (outcome is Outcome.Done) recall.keep(TurnMemory(outcome.did, phrase)) else undoSlot.restore(earlier)
        return outcome
    }

    suspend fun undo(language: VoiceLanguage): List<Outcome> {
        val back = undoSlot.take()
            ?: return listOf(Outcome.Refused("undo", LocalTexts.cannotUndo(language), VoiceRefusal.DISPATCH_FAILED, "nothing to undo"))
        val outcomes = runner.run(back, language)
        if (outcomes.any { it is Outcome.Done }) recall.keep(TurnMemory(back, ""))
        return outcomes.map { earlierVolume(it, language) }
    }

    /** A level brought back is a step of the car's own scale: said as a number it could pass for a percentage. */
    private fun earlierVolume(outcome: Outcome, language: VoiceLanguage): Outcome {
        val level = ((outcome as? Outcome.Done)?.did as? ParseResult.Volume)?.payload?.toIntOrNull() ?: return outcome
        return Outcome.Done(outcome.label, ParseResult.Volume("$level"), LocalLevelTexts.earlierVolume(language))
    }

    fun undoText(outcomes: List<Outcome>, language: VoiceLanguage): String {
        val text = OutcomeSpeech.all(outcomes, language)
        return if (outcomes.firstOrNull() is Outcome.Done) LocalTexts.undone(language, text) else text
    }
}
