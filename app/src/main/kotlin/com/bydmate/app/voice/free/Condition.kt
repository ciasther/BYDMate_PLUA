package com.bydmate.app.voice.free

/** "jak będzie gorąco", "jak wyjedziemy", "коли зупинимось": what a command waits for; never "jak w piecu" or "jak możesz". Pure. */
internal object Condition {
    private const val MAX = 5
    private val IF = setOf("jak", "kiedy", "gdy", "jeśli", "jeżeli", "як", "коли", "якщо", "щойно")
    private val SURE = setOf("jeśli", "jeżeli", "якщо", "gdyby", "якби")
    val WERE = setOf("gdyby", "jakby", "якби")

    /** Never asks a question. */
    val ONCE = WERE + setOf("gdy", "щойно")
    private val WAS = setOf("było", "zrobiło", "zaczęło", "було", "стало", "почало", "почався")
    private val WHY = setOf("bo", "żeby", "бо", "щоб")
    private val CAN = Regex("można|mógł|mogła|możliw.*|łaska|можна|зможеш|можлив.*|ласка|змога")
    private val WILL = Regex(
        "będzie|będę|będą|zacznie|zrobi|przestanie|(wy|w|do|za|prze|przy|pod|z|od|na|po)(jadę|jedziemy|jedzie|jadą)|ruszę|ruszymy|(za|prze)?(stanę|staniemy)|zatrzymam|zatrzymamy|" +
            "(wy|w|prze)(siądę|siądziemy|siądzie|siądą)|wrócę|wrócimy|(wy|do|w|przy)(jdę|jdziemy)|dotrę|dotrzemy|zaparkuję|zaparkujemy|skończę|skończymy|" +
            "буде|будуть|почне|почнеться|стане|піде|перестане|(ви|в|у|до|за|пере|при|під|з|від|по)(їду|їдемо|їде|їдемось|їдуть)|(ви|пере)?руш(у|имо)|зупин(юсь|юся|имо|имось|имося|емось|емося)|" +
            "стану|станемо|(ви|зай|прий|ді)(йду|йдемо|ду|демо)|(ви|пере)?(сяду|сядемо|сяде|сядуть)|поверн(у|усь|уся|емо|емось|емося)|припарку(ю|юсь|юся|ємо|ємось|ємося)|закінч(у|имо)",
    )

    private const val WHO = "ja|ty|on|ona|my|wy|oni|ten|ta|to|я|ти|він|вона|ми|ви|вони|той|та|це"
    private const val USED = "(?:cię |ci |тебе |тобі )?(?:lubię|lubimy|chcę|chcemy|chcesz|wolę|wolisz|prosił\\S+|mówił\\S+|люблю|любимо|хочу|хочемо|хочеш|просив|просила|казав|казала)"
    private const val DESCRIBED = "\\S+(?:ym|im|ej|ych|ich|ego|ą(?= \\S+ą$)|ому|ім|ій|их|ого|ою(?= \\S+[оеє]ю$))"

    private val IT = setOf("go", "ją", "tam", "його", "її", "там")
    private val AS = setOf("jak", "як")

    private val THINGS = setOf("łza", "lodówka", "skała", "smoła", "patelnia", "szklanka", "сльоза", "скеля", "сковорідка", "крига")

    /** "jak gówniarz", "як верблюд" have none. */
    private val VERB = Regex(".*(?:[eąęyia]|my|ło|ł|ć|[aeiy]m|sz|[єею]|[иія]ть|[ую]ть|мо|л[оаи]|в|ся|сь|те|ти|у)")

    /** Only compares: "jak w piecu", "jak w starym piecu", "jak ty", "jak ja lubię", "jak zwykle"; "jak również" joins. */
    private val LIKE = Regex(
        "(?:$WHO)|(?:(?:$WHO) )?$USED|(?:w|we|na|u|z|za|dla|pod|przy|у|в|на|з|за|для|під|при) (?:$DESCRIBED )?(?!się |mi |nam )\\S+|" +
            "(?:zwykle|zawsze|ostatnio|wcześniej|poprzednio|dawniej|nigdy|przedtem|wczoraj|jest|było|trzeba|należy|leci|завжди|зазвичай|раніше|минулого|ніколи|вчора|учора|є|було|треба|слід)(?: .*)?|" +
            "(?:naj|най|diab|choler|чорт|біс|холер|nie wiem|не знаю)\\S*(?: .*)?|(?:również|także|też|і|й|також)(?: .*)?|" +
            "(?:ci |no )?(?:już )?(?:wreszcie|nareszcie|w końcu)|(?:вже|уже|нарешті|врешті)(?: нарешті)?",
    )

    /** "jeśli masz ochotę", "jak będziesz mógł to", "якщо не проти": waits for nothing. */
    private val POLITE = Regex(
        "(?:(?:to|tylko|już|будеш) )*(?:będziesz |będziecie )?(?:możesz|możecie|mógł|mogła|mógłbyś|mogłabyś|zechcesz|chcesz|(?:masz|macie|miał|miała|znajdziesz) (?:\\S+ )?(?:chwil\\S+|czas|ochotę|możliwość)|" +
            "nie masz nic przeciw\\S*|nie (?:problem|kłopot|sprawi\\S*(?: ci)? (?:problemu|kłopotu))|żaden (?:problem|kłopot)|można|się da|da się|się uda|uda się|łaska|" +
            "можеш|зможеш|можете|зможете|міг|могла|хочеш|захочеш|(?:маєш|матимеш|є|буде|знайдеш) (?:\\S+ )?(?:хвил\\S+|час|бажання|змога|можливість|нагода)|(?:ти )?(?:не маєш нічого |нічого не маєш )?(?:не )?проти|" +
            "(?:це )?не (?:проблема|важко)|можна|вийде|вдасться|ласка)(?: (?:temu|to|цього|то))?",
    )
    private val OURS = Regex(".*(my|мо)")

    /** Whether a command has to wait for the clause from [i] to [end]; null when that only compares or is no clause. */
    fun waits(tokens: List<String>, i: Int, end: Int): Waits? {
        val clause = tokens.subList(minOf(i + 1, end), end)
        val said = clause.joinToString(" ")
        return when {
            tokens[i] !in IF && tokens[i] !in WERE || clause.isEmpty() || tokens.getOrNull(i - 1) in WHY || like(tokens[i], said) -> null
            POLITE.matches(said) -> Waits.NOW
            at(tokens, i) || clause.any(OURS::matches) || tokens[i] in SURE -> Waits.LATER
            else -> Waits.MAYBE
        }
    }

    /** "jak gówniarz", "каміння як голова": the word behind [i] is only what something looks like. */
    fun compares(tokens: List<String>, i: Int, end: Int): Boolean =
        tokens[i] in AS && i + 1 < end && tokens[i + 1] !in IT && !like(tokens[i], tokens.subList(i + 1, end).joinToString(" ")) && (tokens[i + 1] in THINGS || tokens.subList(i + 1, end).none { VERB.matches(it) || WILL.matches(it) })

    private fun like(word: String, said: String): Boolean = word !in ONCE && word !in SURE && LIKE.matches(said)

    /** One begins at the word [i]. */
    fun at(tokens: List<String>, i: Int): Boolean {
        if (tokens[i] !in IF && tokens[i] !in WERE || tokens.getOrNull(i - 1) in WHY) return false
        val clause = tokens.drop(i + 1).take(MAX).takeWhile { it !in WHY }
        return clause.any { WILL.matches(it) || (it in WAS && tokens[i] in WERE) } && clause.none(CAN::matches)
    }
}
