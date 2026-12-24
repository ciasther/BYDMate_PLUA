package com.bydmate.app.voice.run

import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceCommandLabels
import com.bydmate.app.voice.VoiceGate
import com.bydmate.app.voice.VoiceLanguage

/** Sends vehicle commands and app actions to the dispatcher, whose safety gates see the live snapshot. */
internal class LocalActions(private val gate: VoiceGate, private val dispatcher: ActionDispatcher, val refusals: DispatchRefusals) {

    /** The commands in the order said. One that is refused or fails does not stop the others, a car that does
     *  not answer does: what ran and what did not are told apart. */
    suspend fun commands(commands: List<String>, language: VoiceLanguage): List<Outcome> {
        val snapshot = gate.vehicleSnapshot()
        val done = mutableListOf<String>()
        val refused = linkedMapOf<Refusal, MutableList<String>>()
        for ((i, command) in commands.withIndex()) {
            val refusal = refusals.unknownSpeed(command, snapshot, language) ?: send(command, snapshot, language)
            if (refusal == null) {
                done += command
            } else {
                val same = refused.keys.firstOrNull { it.text == refusal.text } ?: refusal
                refused.getOrPut(same) { mutableListOf() } += if (refusal.unreachable) commands.drop(i) else listOf(command)
                if (refusal.unreachable) break
            }
        }
        val ran = done.takeIf { it.isNotEmpty() }?.let { Outcome.Done(VoiceCommandLabels.of(it), ParseResult.Command(it)) }
        return listOfNotNull(ran) + refused.map { (why, held) -> refused(VoiceCommandLabels.of(held), why) }
    }

    private suspend fun send(command: String, data: DiParsData?, language: VoiceLanguage): Refusal? {
        val result = dispatcher.dispatch(ActionDef(command = command, displayName = command, kind = "param"), data)
        return if (result.success) null else refusals.of(command, result, language)
    }

    /** The media volume the driver hears, in steps of the car's scale; null when it cannot be read. */
    suspend fun mediaVolume(): Int? = readOrNull { dispatcher.mediaVolume() }

    /** Whether the app [pkg] is open anywhere on the car's screens; null when that cannot be read. */
    suspend fun isRunning(pkg: String): Boolean? = readOrNull { dispatcher.isAppRunning(pkg) }

    /** One action of the app itself; [failureText] is said instead of the dispatcher's reason. */
    suspend fun app(action: ActionDef, done: Outcome.Done, language: VoiceLanguage, failureText: String? = null): Outcome {
        val result = dispatcher.dispatch(action, gate.vehicleSnapshot())
        if (result.success) return done
        val refusal = refusals.failed(result.reason, language)
        return if (failureText == null) refused(done.label, refusal) else Outcome.Refused(done.label, failureText, refusal.code, refusal.reason)
    }

    private fun refused(label: String, why: Refusal) = Outcome.Refused(label, why.text, why.code, why.reason)
}
