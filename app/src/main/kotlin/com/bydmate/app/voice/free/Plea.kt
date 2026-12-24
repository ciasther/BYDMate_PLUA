package com.bydmate.app.voice.free

/** A sentence with its verbs as the driver bent them: whether they tell the car to do something. Pure. */
internal class Plea(private val verbs: TurningVerbs, private val shape: VerbShape, private val chatter: VerbChatter) {

    /** [said] without "dałbyś radę", "чи змогла б" ahead of what is to be done. */
    fun able(said: List<String>): List<String> = chatter.able(said)

    /** [said] without politeness and impatience. */
    fun of(said: List<String>): List<String> = able(said).let { if (it.any(::turns)) chatter.unurged(it) else it }

    fun turns(word: String): Boolean = verbs.at(word) != null

    /** "włącz", "zamykaj": told to the car, not asked, wished or told about. */
    fun orders(words: List<String>): Boolean = words.any(verbs::orders)

    /** "zamknąć okna czy nie" */
    fun wonders(words: List<String>): Boolean = chatter.wonders(words)

    /** "tak się zamyka okna", "klima się włącza"; "klima włączyła się przypadkiem" wants it off. */
    fun itself(words: List<String>): Boolean =
        words.none { it in shape.let } && words.indices.any { verbs.alone(words, it) } && chatter.slipped(words) == null
}
