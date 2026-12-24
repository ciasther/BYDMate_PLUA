package com.bydmate.app.voice.free

/** "jak będzie gorąco", "jak wyjedziemy", "коли зупинимось": what is still to come; never "jak w piecu" or "jak możesz". Pure. */
internal object Condition {
    private const val MAX = 5
    private val IF = setOf("jak", "kiedy", "gdy", "jeśli", "jeżeli", "як", "коли", "якщо", "щойно")
    private val SURE = setOf("jeśli", "jeżeli", "якщо")
    private val WERE = setOf("gdyby", "якби")
    private val WAS = setOf("było", "zrobiło", "zaczęło", "було", "стало", "почало", "почався")
    private val WHY = setOf("bo", "żeby", "бо", "щоб")
    private val CAN = Regex("można|mógł|mogła|możliw.*|łaska|можна|зможеш|можлив.*|ласка|змога")
    private val WILL = Regex(
        "będzie|będę|będą|zacznie|zrobi|przestanie|(wy|w|do|za|prze|przy|pod|z|od|na|po)(jadę|jedziemy|jedzie|jadą)|ruszę|ruszymy|(za|prze)?(stanę|staniemy)|zatrzymam|zatrzymamy|" +
            "(wy|w|prze)(siądę|siądziemy|siądzie|siądą)|wrócę|wrócimy|(wy|do|w|przy)(jdę|jdziemy)|dotrę|dotrzemy|zaparkuję|zaparkujemy|skończę|skończymy|" +
            "буде|будуть|почне|почнеться|стане|піде|перестане|(ви|в|у|до|за|пере|при|під|з|від|по)(їду|їдемо|їде|їдемось|їдуть)|(ви|пере)?руш(у|имо)|зупин(юсь|юся|имо|имось|имося|емось|емося)|" +
            "стану|станемо|(ви|зай|прий|ді)(йду|йдемо|ду|демо)|(ви|пере)?(сяду|сядемо|сяде|сядуть)|поверн(у|усь|уся|емо|емось|емося)|припарку(ю|юсь|юся|ємо|ємось|ємося)|закінч(у|имо)",
    )

    /** Only compares, or is polite: "jak w piecu", "jak zwykle", "як завжди". */
    private val LIKE = Regex(
        "(?:tylko |już |тільки )?(?:w|we|na|u|z|za|dla|pod|przy|diab\\S+|choler\\S+|nie wiem.*|zwykle|zawsze|ostatnio|wcześniej|wczoraj|dawniej|nigdy|przedtem|było|był|była|trzeba|należy|lubię|lubimy|" +
            "prosił\\S+|mówił\\S+|chcesz|wolisz|możesz|da się|się da|naj\\S+|ten|ta|to|ja|my|ty|on|ona|jest|" +
            "у|в|на|з|за|для|під|чорт\\S*|біс\\S*|холера|не знаю.*|завжди|зазвичай|вчора|учора|раніше|минулого|ніколи|було|був|була|треба|слід|люблю|любимо|(?:я )?(?:просив|просила|казав|казала)|" +
            "хочеш|можеш|можна|най\\S+|той|та|це|я|ми|ти|він|вона|є)(?: .*)?",
    )
    private val OURS = Regex(".*(my|мо)")

    /** Whether a command has to wait for the clause from [i] to [end]; null when that only compares, is polite or is no clause. */
    fun waits(tokens: List<String>, i: Int, end: Int): Waits? {
        val clause = tokens.subList(minOf(i + 1, end), end)
        return when {
            tokens[i] !in IF || clause.isEmpty() || tokens.getOrNull(i - 1) in WHY -> null
            at(tokens, i) -> Waits.LATER
            LIKE.matches(clause.joinToString(" ")) || clause.any(CAN::matches) -> null
            clause.any(OURS::matches) || tokens[i] in SURE -> Waits.LATER
            else -> Waits.MAYBE
        }
    }

    /** One begins at the word [i]. */
    fun at(tokens: List<String>, i: Int): Boolean {
        if (tokens[i] !in IF && tokens[i] !in WERE || tokens.getOrNull(i - 1) in WHY) return false
        val clause = tokens.drop(i + 1).take(MAX).takeWhile { it !in WHY }
        return clause.any { WILL.matches(it) || (it in WAS && tokens[i] in WERE) } && clause.none(CAN::matches)
    }
}
