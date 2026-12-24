package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.StepTarget
import com.bydmate.app.voice.VehicleQuestion

/** A word or two said right after a command and about it: "stop", "za dużo", "jeszcze trochę", "wszystkie". Pure. */
internal class After(private val lexicon: Lexicon, private val reader: WordReader) {

    /** Null when [tokens] say something else, or [last] was about another thing. */
    fun read(tokens: List<String>, last: ParseResult): ParseResult? {
        val words = reader.words(tokens)
        val lexemes = reader.read(words)
        val roles = lexicon.named.roles(words, ROLES) { i -> lexemes.first { i in it.from until it.to }.soft }.orEmpty()
        return roles.firstNotNullOfOrNull { meant(it, last) }
    }

    /** "stop" after several things that cannot all be stopped: better nothing than half of it. */
    fun unclear(tokens: List<String>, last: ParseResult): Boolean =
        tokens.joinToString(" ") in STOPS && Results.commands(last).size + (if (last is ParseResult.Sequence) 1 else 0) > 1 && read(tokens, last) == null

    private fun meant(role: String, last: ParseResult): ParseResult? = when (role) {
        "after.stop" -> stopped(last) ?: ParseResult.Undo.takeIf { left(last) }
        "after.enough" -> stopped(last)
        "after.much" -> resized(last, LESS)
        "after.more" -> resized(last, MORE)
        "after.all" -> all(last)
        "after.hot" -> cooler(last)
        "after.other" -> other(last)
        "after.glass" -> ParseResult.Command(listOf("吹脚除霜")).takeIf { last == ParseResult.Command(listOf("吹脚")) }
        else -> asked(role, last)
    }

    /** "a na zewnątrz", "a baterii": the same question about another thing. */
    private fun asked(role: String, last: ParseResult): ParseResult? = when (role) {
        "after.outside" -> ParseResult.Ask(VehicleQuestion.OUTSIDE_TEMP).takeIf { last is ParseResult.Ask && last.question in TEMPS }
        "after.battery" -> ParseResult.Ask(VehicleQuestion.SOC).takeIf { last is ParseResult.Ask && last.question in RANGES }
        "after.inside" -> ParseResult.Ask(VehicleQuestion.CABIN_TEMP).takeIf { last == ParseResult.Ask(VehicleQuestion.OUTSIDE_TEMP) }
        else -> null
    }

    private fun stopped(last: ParseResult): ParseResult? = (Halt.read(emptyList(), last) as? Sense.Do)?.result

    /** Windows and a route know no "stop": they go back to what was. */
    private fun left(last: ParseResult): Boolean = when (last) {
        is ParseResult.Sequence -> last.parts.all(::left)
        is ParseResult.Command -> last.commands.all { CommandShape.frame(it)?.any("obj.window", "obj.windows") == true }
        is ParseResult.Navigate, is ParseResult.NavigateSearch, is ParseResult.Place -> true
        else -> false
    }

    private fun resized(last: ParseResult, sizes: List<Pair<String, String>>): ParseResult? {
        val moved = Results.commands(last).takeIf { last is ParseResult.Command }.orEmpty().map { c ->
            val (from, to) = sizes.firstOrNull { c.endsWith(it.first) && OPENS.matches(c) } ?: return null
            c.removeSuffix(from) to to
        }
        val out = moved.flatMap { (door, to) -> if (to == WIDER) Doors.members(door).map { it + to } else listOf(door + (if (door == ROOF && to == "半开") "打开50" else to)) }
        return if (out.isEmpty()) null else ParseResult.Command(out)
    }

    private fun all(last: ParseResult): ParseResult? {
        val door = Results.commands(last).lastOrNull { DOOR.matches(it) } ?: return null
        val how = when {
            door.endsWith("打开100") || door.endsWith("全开") -> Opening.OPEN
            door.endsWith("打开0") || door.endsWith("关闭") -> Opening.CLOSE
            door.endsWith("半开") -> Opening.HALF
            door.endsWith("通风") -> Opening.AJAR
            else -> return null
        }
        return ParseResult.Command(listOf(Doors.ALL + how.group))
    }

    /** "za gorąco" right after the seat was heated is about the seat. */
    private fun cooler(last: ParseResult): ParseResult? = when {
        last is ParseResult.Step && last.target in HEATS -> last.copy(delta = -1)
        last is ParseResult.Command && last.commands.all(HEATED::matches) -> Recall.again(last, -1)
        else -> null
    }

    /** "drugi też": the seat or the window across. */
    private fun other(last: ParseResult): ParseResult? {
        val here = Results.commands(last).takeIf { last is ParseResult.Command }.orEmpty()
        val across = here.map { c -> if (c.startsWith(Doors.DRIVER)) c.replaceFirst(Doors.DRIVER, Doors.PASSENGER) else c.replaceFirst(Doors.PASSENGER, Doors.DRIVER) }
        return if (here.isEmpty() || across.zip(here).any { (a, b) -> a == b }) null else ParseResult.Command(across)
    }

    companion object {
        /** "jedź do domu", "nie, do pracy": [said] is the same wish put right. */
        fun corrects(tokens: List<String>, last: ParseResult, said: Understanding): Boolean =
            tokens.firstOrNull() in NO && goes(last) && said is Understanding.Confirm && goes(said.result)

        private fun goes(r: ParseResult): Boolean = r is ParseResult.Navigate || r is ParseResult.Place

        private val STOPS = setOf("stop", "stój", "стоп", "стій")
        private val NO = setOf("nie", "ні")
        private val TEMPS = setOf(VehicleQuestion.OUTSIDE_TEMP, VehicleQuestion.CABIN_TEMP, VehicleQuestion.AC_TEMP)
        private val RANGES = setOf(VehicleQuestion.RANGE, VehicleQuestion.EV_RANGE, VehicleQuestion.FUEL_PERCENT)
        private val ROLES = setOf(
            "after.stop", "after.enough", "after.much", "after.more", "after.all", "after.hot", "after.inside",
            "after.outside", "after.battery", "after.glass", "after.other",
        )
        private const val ROOF = "天窗"
        private const val WIDER = "打开75"
        private val LESS = listOf("打开100" to "半开", "全开" to "半开")
        private val MORE = listOf(
            "打开50" to "打开100", "半开" to WIDER, "通风" to "半开", WIDER to "打开100",
            "打开100" to "打开100", "全开" to "全开", "打开0" to "打开0", "关闭" to "关闭",
        )
        private val DOOR = Regex("(主驾|副驾|后左|后右|车窗|前排车窗|后排车窗)(打开\\d+|全开|关闭|半开|通风)")
        private val OPENS = Regex("(主驾|副驾|后左|后右|车窗|前排车窗|后排车窗|天窗)(打开\\d+|全开|关闭|半开|通风)")
        private val HEATS = setOf(StepTarget.SEAT_HEAT_DRIVER, StepTarget.SEAT_HEAT_PASSENGER, StepTarget.WHEEL_HEAT)
        private val HEATED = Regex("(主驾|副驾)座椅加热\\d档|方向盘加热(\\d档)?")
    }
}
