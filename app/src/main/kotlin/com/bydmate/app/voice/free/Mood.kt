package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** How a verb is said: told to the car, named ("otworzyć"), or told about somebody ("otworzy", "otworzył"). */
internal enum class Mood {
    COMMAND, NAMED, TOLD;

    companion object {
        private val PL_NAMED = Regex(".*(ć|[yieąau]c)$")
        private val UK_NAMED = Regex(".*(ти|ть)(ся|сь)?$")

        /** "puść", "podkręć", "пусти", "крути": told, although they end like "otworzyć" and "зачинити". */
        private val PL_COMMAND = Regex(".*([uy]ść|ręć|rzuć|róć|świeć|leć)$")
        private val UK_COMMAND = Regex(".*(пусти|крути|світи|верти|чисти|запали)$")
        private val PL_TOLD = Regex(".*[yeiaąę]$")
        private val UK_TOLD = Regex(".*[єеаюу]$")

        /** "otwórzcie", "otwórzże", "otworzymy" ask; "otwieranie" is a noun. */
        private val PL_ASKING = Regex(".*(cie|że|my|[ae]nie|[ae]nia)$")
        private val UK_ASKING = Regex(".*(те|же|ння)$")

        fun of(word: Word, pack: VoiceLangPack): Mood {
            val polish = pack == VoiceLangPack.PL
            val raw = word.own
            return when {
                if (polish) PL_NAMED.matches(raw) && !PL_COMMAND.matches(raw) else UK_NAMED.matches(raw) && !UK_COMMAND.matches(raw) -> NAMED
                Spelling.looksPast(raw, pack) && (polish || !UK_COMMAND.matches(raw)) -> TOLD
                (if (polish) PL_ASKING else UK_ASKING).matches(raw) -> COMMAND
                (if (polish) PL_TOLD else UK_TOLD).matches(raw) -> TOLD
                else -> COMMAND
            }
        }
    }
}
