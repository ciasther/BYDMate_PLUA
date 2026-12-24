package com.bydmate.app.voice.free

import com.bydmate.app.voice.ChoiceOption

/** Drive modes and the spoiler: always confirmed, they change how the car drives. */
internal object DriveSense {
    val MODES: Map<String, String> = mapOf(
        "mode.eco" to "ECO模式", "mode.normal" to "普通模式", "mode.sport" to "运动模式", "mode.snow" to "雪地模式",
        "mode.sand" to "沙地模式", "mode.mud" to "泥地模式", "mode.mountain" to "山地模式", "mode.smart" to "智能模式",
        "mode.rock" to "岩石模式",
    )

    private val CHANGES = setOf("act.set", "act.on")
    private val OTHERWISE = setOf("act.off", "act.quit", "act.close", "act.open", "act.show")

    /** What "zmień tryb jazdy" offers. */
    private val USUAL = listOf("mode.eco", "mode.normal", "mode.sport").map(MODES::getValue)

    fun read(f: Frame, names: Map<String, List<String>>): Sense? = when {
        "obj.spoiler" in f -> spoiler(f)
        f.only("obj.mode") && "obj.mode" in f && f.any(CHANGES) && !f.any(OTHERWISE) && !f.hasDegree && f.places.isEmpty() ->
            Sense.Pick(USUAL.map { ChoiceOption(names.getValue(it), listOf(it)) })
        else -> mode(f)
    }

    private val ENDS = setOf("act.off", "act.quit", "act.stop", "act.close", "is.without")

    private fun mode(f: Frame): Sense? {
        val mode = f.objects.filter { it in MODES }.singleOrNull() ?: return null
        if (!f.only(mode, "obj.mode", "obj.car") || f.hasDegree) return null
        // "wyłącz sport": what is left is the usual mode.
        if (f.any(ENDS)) return if (mode == "mode.normal") null else ask(MODES.getValue("mode.normal"))
        if (f.any(OTHERWISE - "act.show")) return null
        return if ("obj.mode" in f || f.hasAct) ask(MODES.getValue(mode)) else null
    }

    private fun spoiler(f: Frame): Sense? = when {
        !f.only("obj.spoiler", "obj.auto", "obj.mode") || f.hasDegree -> null
        "obj.auto" in f -> if (f.any("act.off", "act.quit")) null else ask("尾翼自动模式")
        f.any("act.up", "act.open", "act.show") -> ask("打开尾翼")
        f.any("act.down", "act.close", "act.hide") -> ask("关闭尾翼")
        else -> null
    }
}

/** Locks, trunks and the car itself: whatever opens is confirmed. */
internal object LockSense {
    fun read(f: Frame): Sense? = when {
        f.any("obj.trunk", "obj.frunk") -> trunk(f)
        f.any("act.lock", "act.unlock") -> lock(f)
        "obj.lock" in f && f.only("obj.lock", "obj.car", "obj.door") -> car(f)
        "obj.car" in f && f.only("obj.car") -> car(f)
        else -> null
    }

    private fun trunk(f: Frame): Sense? = when {
        "obj.frunk" in f && f.places.any { "at.rear" in it } -> lid(f, "开后备箱", "关后备箱")
        "obj.trunk" in f -> if (f.only("obj.trunk")) lid(f, "开后备箱", "关后备箱") else null
        else -> if (f.only("obj.frunk")) lid(f, "前备箱打开", "前备箱关闭") else null
    }

    private fun lid(f: Frame, open: String, close: String): Sense? = when {
        f.hasDegree -> null
        // "przymknij" leaves a window ajar, a lid it shuts.
        f.any("act.close", "act.down", "is.shut") -> ask(close)
        f.any("act.open", "act.up", "act.ajar", "act.unlock") -> ask(open)
        else -> null
    }

    private fun lock(f: Frame): Sense? = when {
        !f.only("obj.car", "obj.door", "obj.lock", "obj.all") || f.places.any { it != setOf("at.all") } || f.hasDegree -> null
        "act.lock" in f -> run("车门上锁")
        else -> ask("车门解锁")
    }

    private fun car(f: Frame): Sense? = when {
        f.hasDegree -> null
        "act.close" in f -> run("车门上锁")
        "act.open" in f -> ask("车门解锁")
        else -> null
    }
}
