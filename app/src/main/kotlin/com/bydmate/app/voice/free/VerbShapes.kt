package com.bydmate.app.voice.free

/** "stem command infinitive", "+" for the verbs that start or open. */
internal val PL_VERBS = listOf(
    "(włąc[zz]|wlacz|załącz|powłącz) włącz włączyć +", "(wyłąc|wylacz|odłącz|powyłącz|rozłącz) wyłącz wyłączyć", "uruch[oa]m uruchom uruchomić +",
    "(odpal|zapal|pozapal|zaświe[cć]) włącz włączyć +", "((z|wy|po|przy)?ga(s[ilzłn]|ś|sz)) zgaś zgasić", "(pootw|otw[oóae]r|otwier) otwórz otworzyć +",
    "(zamkn|zamkni|zamyk|pozamyk|domyk|domkn|przymk|przymyk|zasuń|zasun) zamknij zamknąć", "(za|s|do)?kończ zakończ zakończyć", "(przerw|przeryw) przerwij przerwać",
    "dezaktyw wyłącz wyłączyć", "aktyw włącz włączyć +",
)

internal val UK_VERBS = listOf(
    "([увиі]*[ві]мкн|вмик|вмк|включ|уключ|вруб|запал|засвіт|засвіч) увімкни увімкнути +", "(вимк|вимик|повимик|виклю|відключ|вируб|отключ) вимкни вимкнути",
    "запус[тк] увімкни увімкнути +", "((за|по|з|ви)?га[шс]|тушит) вимкни вимкнути", "(відкри|відчин|повідч|повідкр|откр) відкрий відкрити +",
    "(закри|закро|дочин|зачин|позач|позакр|причин|замкн|замик) закрий закрити", "(закінч|кінча|заверш) закінчи закінчити", "(перерв|перерива|припин) припини припинити",
    "деактив вимкни вимкнути", "актив увімкни увімкнути +",
)

internal object PolishShape : VerbShape {
    override val would = Regex(".*(ł|ła|li|ły|ło)by(ś|ście|m|śmy)?")
    override val mine = Regex(".*by(m|śmy)")
    override val by = setOf("byś", "byście")
    override val me = emptySet<String>()
    override val past = Regex(".*(ł|ła|li|ły|ło|łem|łam|łeś|łaś|liśmy|łyśmy)")
    override val we = Regex(".*(amy|imy|ymy|emy|ijmy|zmy|śmy|jmy)")
    override val itself = Regex(".*([yieaą]|ł|ła|ło|ły)")
    override val state = Regex(".*(on|t|zon|ion)(y|e|a|ą|ej|ego)")
    override val order = Regex(".*(cz|[iy]j|aj|órz|erz|om|al|aś|ąś|kaj)(cie|że)?")
    override val deed = Regex(".*(ć|enie|enia|cie|cia)")
    override val future = Regex(".*(sz|cie|[yieaą])")
    override val let = setOf("niech", "niechaj", "żeby", "aby", "by", "ma", "mają", "miało", "miała", "miały", "miał", "zrób", "zróbcie", "spraw", "chcę")
    override val self = setOf("się", "sam", "sama", "samo", "same")
    override val being = setOf("być", "było", "była", "był", "były", "będzie", "będą", "zostanie", "zostało", "została")
    override val whether = setOf("czy")
    override val not = "nie"
    override val wish = "chcę"
    override val urges = Regex(
        "(^| )(ile (jeszcze |razy )*(można|mam|mamy|trzeba|razy)( (ci|cię|wam|was|to))*( (czekać|prosić|mówić|powtarzać))?( żeby| na)?|(no )?(to )?kiedy (ty )?(wreszcie|w końcu|nareszcie)( ktoś)?|" +
            "jak długo (jeszcze )?(mam|można|trzeba)( (czekać|prosić))?|czy (ty )?(w ogóle |wreszcie |w końcu )?(zamierzasz|masz zamiar|raczysz|łaskawie)|" +
            "(zamierzasz|raczysz) (w ogóle |wreszcie |w końcu )?|doczekam się|(czy )?(nie )?(byłoby|będzie|to) (ci )?(problemem|kłopotem|problem)|" +
            "czy (byłbyś|byłabyś) (tak )?(łaskaw|łaskawa|uprzejmy|uprzejma|miły|miła)|bądź (tak )?(łaskaw|uprzejmy|miły|dobry)|" +
            "(czy )?(nie )?(byłoby|jest) ci (za )?(trudno|ciężko)|na co (ty )?czekasz|ruszże się)(?= |$)",
    )
    override val who = setOf("kto", "ktoś")
    override val tired = setOf("wreszcie", "w", "końcu", "nareszcie", "ktoś", "tu", "to", "mi", "tutaj", "będzie", "ma", "no", "łaskawie", "ogóle", "ten", "ty")
    override val slip = Regex("(^| )(przypadkiem|przez przypadek|przypadkowo|przez pomyłkę|omyłkowo|pomyłkowo|niechcący|niechcąco|niepotrzebnie|niespecjalnie)(?= |$)")
    override val undo = mapOf("włącz" to "wyłącz", "uruchom" to "wyłącz", "wyłącz" to "włącz", "otwórz" to "zamknij", "zamknij" to "otwórz")
    override val no = setOf("nie")
    override val able = Regex("^(a |ej |hej )?(czy )?(nie )?(może )?(ty )?(da(sz|cie)|dał(a)?byś|dalibyście|dałyby[śs]cie) (ty )?radę( mi| może)? (?=[^ ]+(ć|c)( |$))")
    override val alone = "sam"
    override val repeats = Regex(".*(a|ają)")
}

internal object UkrainianShape : VerbShape {
    override val would = Regex("(?!)")
    override val mine = Regex("(?!)")
    override val by = setOf("би", "б")
    override val me = setOf("я", "ми")
    override val past = Regex(".*(в|ла|ли|ло)(ся|сь)?")
    override val we = Regex(".*[єеиїі]мо")
    override val itself = Regex(".*(ться|вся|лася|лась|лося|лось|лися|лись)")
    override val state = Regex(".*((ен|єн)(о|ий|а|е|і)|[иу]т(о|ий|а|і)|рите)")
    override val order = Regex(".*([вмк]ни|[иі]й|ай|ій|ши|си|чи|іть|[иаі]йте|чини)")
    override val deed = Regex(".*(ти|ння|ття|ть)")
    override val future = Regex(".*(ш|є|е|ить|те|ять|уть|ють)")
    override val let = setOf("нехай", "хай", "най", "щоб", "шоб", "має", "мають", "мало", "мала", "мали", "мав", "зроби", "зробіть", "хочу")
    override val self = setOf("сам", "сама", "само", "самі")
    override val being = setOf("бути", "було", "була", "був", "були", "буде", "будуть", "стало")
    override val whether = setOf("чи")
    override val not = "не"
    override val wish = "хочу"
    override val urges = Regex(
        "(^| )(скільки (ще |разів )*(можна|треба|маю|маємо|мені|разів)( (тобі|тебе|вам|це|мені))*( (чекати|просити|казати|повторювати))?( щоб| на)?|(ну )?(та )?коли (ти )?(вже |уже )?(нарешті|врешті|зрештою)( хтось)?|" +
            "(ну )?коли (ти )?(вже|уже)|як довго (ще )?(можна|треба|маю|мені)( (чекати|просити))?|чи (ти )?(взагалі |нарешті |колись )?(збираєшся|маєш намір|думаєш|плануєш)|" +
            "(ти )?(взагалі |нарешті )?(збираєшся|думаєш) (взагалі |нарешті )?|дочекаюся|(чи )?(тобі |вам )?не (важко|складно|трудно|тяжко)( тобі| вам| було б| буде)*|" +
            "будь (такий |така )?(ласкавий|ласкава|добрий|добра|люб'язний)|на що (ти )?чекаєш|чого (ти )?чекаєш|" +
            "чи (це )?не проблема|чи ласкаво)(?= |$)",
    )
    override val who = setOf("хто", "хтось")
    override val tired = setOf("нарешті", "врешті", "вже", "уже", "решті", "тут", "мені", "буде", "має", "взагалі", "ну", "то", "хтось", "там", "ти", "це", "колись")
    override val slip = Regex("(^| )(випадково|помилково|через помилку|по помилці|ненароком|ненавмисно|нехотячи|даремно|дарма|випадком)(?= |$)")
    override val undo = mapOf("увімкни" to "вимкни", "вимкни" to "увімкни", "відкрий" to "закрий", "закрий" to "відкрий")
    override val no = setOf("ні", "нє")
    override val able = Regex("^(а |ей |гей )?(чи )?(не )?(ти |ви )?(зможе(ш|те)|зміг би|змогла б|змогли б)( ти| ви)?( мені)? (?=[^ ]+(ти|тися|тись|ть)( |$))")
    override val alone = "сам"
    override val repeats = Regex(".*(ються|ається|яється)")
}
