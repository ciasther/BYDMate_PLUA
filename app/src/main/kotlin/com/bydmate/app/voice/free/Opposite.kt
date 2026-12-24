package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** What puts a done thing the other way round ("a teraz odwrotnie"). Pure. */
internal object Opposite {
    private val MEDIA = mapOf("next" to "prev", "prev" to "next", "pause" to "play", "play" to "pause")
    private val PAIRS: Map<String, String> = listOf(
        "自动空调" to "关闭空调", "内循环" to "外循环", "空调自动" to "空调手动", "吹前挡" to "关闭吹前挡", "方向盘加热" to "关闭方向盘加热",
        "后视镜加热" to "关闭后视镜加热", "遮阳帘打开" to "遮阳帘关闭", "车门上锁" to "车门解锁", "开后备箱" to "关后备箱",
        "前备箱打开" to "前备箱关闭", "打开尾翼" to "关闭尾翼", "天窗打开100" to "天窗打开0", "打开电池预热" to "关闭电池预热",
        "冰箱制冷" to "冰箱关闭",
    ).flatMap { (a, b) -> listOf(a to b, b to a) }.toMap() + mapOf("天窗通风" to "天窗打开0", "天窗打开50" to "天窗打开0")
    private val DOOR = Regex("(主驾|副驾|后左|后右|车窗|前排车窗|后排车窗)(打开|全开|关闭|半开|通风).*")

    /** The opposite of [result], or null when there is no such thing. */
    fun of(result: ParseResult): ParseResult? = when (result) {
        is ParseResult.RelativeTemp -> ParseResult.RelativeTemp(-result.sign)
        is ParseResult.Step -> result.copy(delta = -result.delta)
        is ParseResult.Volume -> volume(result.payload)
        is ParseResult.Media -> MEDIA[result.key]?.let { ParseResult.Media(it) }
        is ParseResult.AppAction -> switched(result)
        is ParseResult.Command -> ParseResult.Command(result.commands.map { flip(it) ?: return null })
        is ParseResult.Sequence -> Results.join(result.parts.map { of(it) ?: return null })
        else -> null
    }

    private fun volume(payload: String): ParseResult? = when (payload) {
        "mute" -> ParseResult.Volume("unmute")
        "unmute" -> ParseResult.Volume("mute")
        else -> payload.drop(1).toIntOrNull()?.takeIf { !payload.first().isDigit() }?.let { Recall.volume(payload, -1, it) }
    }

    private fun switched(result: ParseResult): ParseResult? =
        SwitchSense.ALL.values.firstNotNullOfOrNull { if (it.on == result) it.off else if (it.off == result) it.on else null }

    private fun flip(command: String): String? {
        PAIRS[command]?.let { return it }
        val door = DOOR.matchEntire(command)?.groupValues?.get(1)
        val frame = CommandShape.frame(command) ?: return null
        return when {
            door != null -> {
                val opening = if ("act.close" in frame) Opening.OPEN else Opening.CLOSE
                door + if (door in Doors.EACH) opening.door else opening.group
            }
            "obj.seat" in frame -> command.substringBefore("档").trimEnd { it.isDigit() }.removeSuffix("关闭") + if ("act.off" in frame) "1档" else "关闭"
            "obj.wheel" in frame -> "关闭方向盘加热"
            else -> (switched(ParseResult.Command(command)) as? ParseResult.Command)?.command
        }
    }
}
