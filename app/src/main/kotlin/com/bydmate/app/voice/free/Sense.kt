package com.bydmate.app.voice.free

import com.bydmate.app.voice.ChoiceOption
import com.bydmate.app.voice.NumberSlot
import com.bydmate.app.voice.ParseResult

/** What one clause asks for. */
internal sealed interface Sense {
    /** [ask]: never without the driver's "yes", however clear the words are. */
    data class Do(val result: ParseResult, val ask: Boolean = false) : Sense

    data class Pick(val options: List<ChoiceOption>) : Sense

    data class Number(val slot: NumberSlot) : Sense
}

internal fun run(vararg commands: String): Sense = Sense.Do(ParseResult.Command(commands.toList()))
internal fun run(commands: List<String>): Sense = Sense.Do(ParseResult.Command(commands))
internal fun ask(commands: List<String>): Sense = Sense.Do(ParseResult.Command(commands), ask = true)
internal fun ask(vararg commands: String): Sense = Sense.Do(ParseResult.Command(commands.toList()), ask = true)

/** Gives a clause its meaning; [names] are the spoken names of the options it may have to offer. Pure. */
internal class SenseMaker(names: Map<String, List<String>>) {
    private val openings = OpeningSense(names)

    fun read(f: Frame): Sense? {
        if (contradicts(f)) return null
        return readers.firstNotNullOfOrNull { it(f) }
    }

    // The first reader that recognizes its objects decides: the narrow ones stand before the broad ones.
    private val readers: List<(Frame) -> Sense?> = listOf(
        { DriveSense.read(it, names) }, LockSense::read, GlassSense::rearWindow, GlassSense::defrost, AirSense::airflow, SeatSense::read, HeatSense::read,
        AirSense::fan, openings::windows, openings::roof, ShadeSense::read, { SwitchSense.read(it, names) },
        SoundSense::volume, SoundSense::player, { HeatSense.heater(it, names) }, ClimateSense::mode, ClimateSense::temperature,
    )

    private fun contradicts(f: Frame): Boolean =
        OPPOSITES.any { (a, b) -> a in f && b in f } || f.acts.count { it !in HELPERS } > 1 || twoWishes(f)

    /** "otwórz okno, ciszej": two wishes, for two clauses. */
    private fun twoWishes(f: Frame): Boolean =
        (f.any("cmp.louder", "cmp.quieter") && !f.only(SOUND)) || (f.any("cmp.warmer", "cmp.colder") && f.any(OPENED))

    private companion object {
        val SOUND = setOf("obj.volume", "obj.music", "obj.track", "obj.all")
        val OPENED = setOf("obj.window", "obj.windows", "obj.roof", "obj.shade")

        /** Verbs that only help another one: "zrób żeby grzało", "przestań grzać". */
        val HELPERS = setOf("act.set", "act.on", "act.off", "act.show", "act.run", "act.play", "act.quit", "act.more", "act.less", "act.aim")
    }
}

/** Concepts that turn each other around: together they contradict, one for the other is the opposite wish. */
internal val OPPOSITES: List<Pair<String, String>> = listOf(
    "act.open" to "act.close", "act.on" to "act.off", "act.more" to "act.less", "act.up" to "act.down",
    "cmp.warmer" to "cmp.colder", "cmp.louder" to "cmp.quieter", "cmp.stronger" to "cmp.weaker", "cmp.more" to "cmp.less",
    "act.lock" to "act.unlock", "act.heat" to "act.cool", "act.open" to "act.ajar", "act.close" to "act.ajar",
    "act.next" to "act.prev", "act.play" to "act.stop", "act.on" to "act.close", "act.open" to "act.off",
    "act.cover" to "act.uncover", "act.mute" to "act.unmute", "amt.max" to "amt.min",
)
