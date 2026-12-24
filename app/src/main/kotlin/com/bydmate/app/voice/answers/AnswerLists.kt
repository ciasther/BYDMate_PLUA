package com.bydmate.app.voice.answers

/** One thing the car reports as on or off; [on] is null without a reading. */
internal class AnswerItem(pl: String, ukrainian: String, uk: Boolean, val on: Boolean?) {
    val name: String = if (uk) ukrainian else pl
}

/** Sentences over a list of parts: what is on or open, and what has no reading. */
internal object AnswerLists {

    /**
     * What is on first; [allOff] when nothing is. The readings the car did not give are named
     * after it; null when it gave none.
     */
    fun onOff(items: List<AnswerItem>, onHead: String, allOff: String, uk: Boolean): String? {
        if (items.all { it.on == null }) return null
        val on = items.filter { it.on == true }
        val head = if (on.isEmpty()) allOff else "$onHead: ${on.joinToString(", ") { it.name }}."
        return listOfNotNull(head, missing(items.filter { it.on == null }.map { it.name }, uk)).joinToString(" ")
    }

    /** "Brak odczytu: lewa tylna."; a long list is not read out. */
    fun missing(names: List<String>, uk: Boolean): String? = when {
        names.isEmpty() -> null
        names.size > MAX_MISSING -> if (uk) "Немає даних від частини датчиків." else "Brak odczytu z części czujników."
        uk -> "Немає даних: ${names.joinToString(", ")}."
        else -> "Brak odczytu: ${names.joinToString(", ")}."
    }

    fun capitalized(text: String): String = text.replaceFirstChar { it.uppercaseChar() }

    private const val MAX_MISSING = 3
}
