package com.bydmate.app.voice.free

import com.bydmate.app.voice.ChoiceOption
import com.bydmate.app.voice.ParseResult

/** How far something opens: the ending of the command for one door and for a group of them. */
internal enum class Opening(val door: String, val group: String) {
    OPEN("打开100", "全开"), CLOSE("打开0", "关闭"), HALF("半开", "半开"), AJAR("通风", "通风"), PERCENT("", "");

    companion object {
        fun ajar(command: String): Boolean = (Doors.EACH + Doors.ALL).any { command == it + AJAR.door }

        /** The opening [f] asks for, and true when it must be confirmed; null when it asks for none. */
        fun of(f: Frame): Pair<Opening, Boolean>? {
            val closes = f.any("act.close", "act.up", "st.closed")
            if (f.number != null) return byNumber(f, closes)
            if (f.percent) return null
            if ("amt.half" in f || "amt.most" in f) return HALF to false
            if (f.any("amt.little", "amt.third", "amt.quarter", "amt.min")) return AJAR to closes
            return when {
                f.any("act.ajar", "act.air") -> AJAR to false
                closes -> CLOSE to false
                f.any("act.open", "act.down", "st.open") -> OPEN to false
                else -> null
            }
        }

        private fun byNumber(f: Frame, closes: Boolean): Pair<Opening, Boolean>? = when {
            f.delta || f.number !in 0..100 -> null
            f.number == 0 -> CLOSE to false
            f.percent && f.number == HALF_WAY -> HALF to closes
            f.number == 100 -> (if (closes) CLOSE else OPEN) to closes
            else -> PERCENT to (closes || (!f.percent && requireNotNull(f.number) < MIN_BARE))
        }

        /** "okno na dwa" is hardly two percent. */
        private const val MIN_BARE = 10
        private const val HALF_WAY = 50
    }
}

/** Doors by the place words of a clause; [either]: they are alternatives to ask about. */
internal class Doors(val names: List<String>, val either: Boolean = false) {
    companion object {
        const val DRIVER = "主驾"
        const val PASSENGER = "副驾"
        const val REAR_LEFT = "后左"
        const val REAR_RIGHT = "后右"
        const val ALL = "车窗"
        const val FRONT = "前排车窗"
        const val REAR = "后排车窗"
        val EACH = listOf(DRIVER, PASSENGER, REAR_LEFT, REAR_RIGHT)
        private val MEMBERS = mapOf(ALL to EACH, FRONT to listOf(DRIVER, PASSENGER), REAR to listOf(REAR_LEFT, REAR_RIGHT))

        fun members(name: String): List<String> = MEMBERS[name] ?: listOf(name)

        /** [plural]: "okna", so a side means both doors on it. */
        fun of(place: Set<String>, plural: Boolean): Doors {
            val rear = "at.rear" in place
            return when {
                "at.rl" in place || (rear && ("at.left" in place || place.any { it == "at.driver" || it == "at.me" })) -> Doors(listOf(REAR_LEFT))
                "at.rr" in place || (rear && "at.right" in place) -> Doors(listOf(REAR_RIGHT))
                rear && "at.passenger" in place -> Doors(members(REAR), either = !plural)
                else -> frontOrGroup(place, plural)
            }
        }

        private fun frontOrGroup(place: Set<String>, plural: Boolean): Doors {
            val front = "at.front" in place
            return when {
                "at.driver" in place || "at.me" in place || (front && "at.left" in place) -> Doors(listOf(DRIVER))
                "at.passenger" in place || (front && "at.right" in place) -> Doors(listOf(PASSENGER))
                front -> Doors(listOf(FRONT))
                "at.rear" in place -> Doors(listOf(REAR))
                "at.left" in place -> Doors(listOf(DRIVER, REAR_LEFT), either = !plural)
                "at.right" in place -> Doors(listOf(PASSENGER, REAR_RIGHT), either = !plural)
                else -> Doors(listOf(ALL))
            }
        }
    }
}

/** Windows and the sunroof. */
internal class OpeningSense(private val names: Map<String, List<String>>) {

    fun windows(said: Frame): Sense? {
        val f = shared(said)
        val everything = "obj.all" in f && !f.any(NAMED)
        val meant = everything || f.any(NAMED) || byPlace(f)
        if (!meant || !f.only(WINDOWS) || f.any(OTHERWISE)) return null
        val (how, unsure) = Opening.of(f) ?: return null
        return if (everything && f.places.isEmpty() && f.spared.isEmpty()) everything(how) else doors(f)?.let { moved(f, it, how, unsure) }
    }

    /** A nameless side, or "zamknij ten z przodu", may be a window, a trunk or something else. */
    private fun moved(f: Frame, doors: Doors, how: Opening, unsure: Boolean): Sense {
        val nameless = !f.hasObject
        val which = doors.either || (nameless && doors.names.size > 1 && f.places.size == 1)
        if (which) return Sense.Pick(doors.names.map { ChoiceOption(names.getValue(it), commands(listOf(it), how, f.number)) })
        val group = nameless && f.places.any { it == setOf("at.front") || it == setOf("at.rear") }
        return Sense.Do(ParseResult.Command(commands(doors.names, how, f.number)), unsure || group)
    }

    /** "na jedną trzecią", "na trzy czwarte" as the percent they are. */
    private fun shared(f: Frame): Frame {
        val percent = if (f.number != null) null else SHARES.entries.firstOrNull { it.component1() in f }?.value
        return if (percent == null) f else f.copy(ids = f.ids + "unit.percent", number = percent)
    }

    /** "otwórz lewe tylne": only a window has a place. */
    private fun byPlace(f: Frame): Boolean =
        !f.hasObject && (f.places.isNotEmpty() || f.spared.isNotEmpty()) && f.any("act.open", "act.close", "act.ajar", "act.up", "act.down")

    private fun everything(how: Opening): Sense? = when (how) {
        Opening.CLOSE -> run("车窗关闭", "天窗打开0")
        Opening.AJAR -> run("车窗通风", "天窗通风")
        Opening.OPEN -> ask("车窗全开", "天窗打开100")
        else -> null
    }

    private fun doors(f: Frame): Doors? {
        val plural = f.any("obj.windows", "obj.all") || "obj.window" !in f
        val single = "obj.window" in f && !plural
        val named = f.places.map { Doors.of(it, plural) }
        val spared = f.spared.map { Doors.of(it, plural = true) }
        val from = when {
            spared.isNotEmpty() && named.isEmpty() -> listOf(Doors.ALL)
            named.isEmpty() -> listOf(if (single) Doors.DRIVER else Doors.ALL)
            else -> named.flatMap { it.names }.distinct().let { if (it.containsAll(listOf(Doors.FRONT, Doors.REAR)) || Doors.ALL in it) listOf(Doors.ALL) else it }
        }
        val out = spared.flatMap { it.names }.flatMap(Doors::members)
        if (out.isEmpty()) return Doors(from, either = named.size == 1 && named[0].either)
        return Doors(from.flatMap(Doors::members).filterNot { it in out }.distinct()).takeIf { it.names.isNotEmpty() }
    }

    private fun commands(doors: List<String>, how: Opening, percent: Int?): List<String> = when {
        how == Opening.PERCENT -> doors.flatMap(Doors::members).distinct().map { "${it}打开$percent" }
        else -> doors.map { if (it in Doors.EACH) it + how.door else it + how.group }
    }

    fun roof(f: Frame): Sense? {
        if ("obj.roof" !in f || !f.only("obj.roof", "obj.window")) return null
        if ("act.stop" in f) return run("天窗停止")
        if (f.any("act.cover", "act.uncover")) return ShadeSense.ofRoof(f)
        val (how, unsure) = Opening.of(f) ?: return null
        val command = when (how) {
            Opening.OPEN -> "天窗打开100"
            Opening.CLOSE -> "天窗打开0"
            Opening.HALF -> "天窗打开50"
            Opening.AJAR -> "天窗通风"
            Opening.PERCENT -> percent(requireNotNull(f.number))
        }
        // The car knows only ajar, half and open: any other percent is asked about.
        val near = how == Opening.PERCENT && f.number != HALF_PERCENT
        return if (unsure || near) ask(command) else run(command)
    }

    private fun percent(n: Int): String = if (n < HALF_PERCENT) "天窗通风" else "天窗打开50"

    private companion object {
        const val HALF_PERCENT = 50
        val SHARES = mapOf("amt.third" to 33, "amt.quarter" to 25, "amt.most" to 75)
        val NAMED = setOf("obj.window", "obj.windows")
        val WINDOWS = setOf("obj.window", "obj.windows", "obj.all", "obj.car", "obj.blow")
        val OTHERWISE = setOf("act.on", "act.off", "act.heat", "act.lock", "act.unlock")
    }
}

/** The shade under the sunroof. */
internal object ShadeSense {
    private const val HALF = "遮阳帘打开50"
    private const val OPEN = "遮阳帘打开"
    private const val CLOSE = "遮阳帘关闭"

    fun read(f: Frame): Sense? = when {
        "obj.shade" !in f || !f.only("obj.shade", "obj.roof") -> null
        "act.stop" in f -> run("遮阳帘停止")
        !f.hasAct -> named(f)
        f.any("act.cover", "act.close", "act.down") -> moved(f, if ("amt.half" in f) ask(HALF) else null, CLOSE)
        f.any("act.uncover", "act.hide", "act.open", "act.up") -> moved(f, ask(HALF), OPEN)
        else -> null
    }

    /** "zasłoń dach", "odsłoń dach do połowy" */
    fun ofRoof(f: Frame): Sense = if ("amt.half" in f) ask(HALF) else run(if ("act.cover" in f) CLOSE else OPEN)

    /** "roletka do połowy", "zasłonkę na górze": sure of the shade, not of what to do. */
    private fun named(f: Frame): Sense? = when {
        "amt.half" in f -> ask(HALF)
        f.hasDegree || f.ids.any { it.startsWith("st.") } -> null
        else -> ask(CLOSE)
    }

    /** All the way, or [partly] when some other amount was said. */
    private fun moved(f: Frame, partly: Sense?, whole: String): Sense? = if (f.hasDegree && "amt.max" !in f) partly else run(whole)
}
