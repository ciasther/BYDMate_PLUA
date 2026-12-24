package com.bydmate.app.voice.answers

import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.voice.VehicleQuestion

/** Doors, windows, trunks, the hood and the lock. Every reading outside its known values counts as missing. */
internal object OpeningAnswers {

    private enum class Kind(val closed: IntRange, val open: IntRange) {
        HINGE(0..0, 1..1),
        PANE(0..0, 1..100),
        HATCH(2..2, 1..3),
    }

    /** [optional]: the sunroof and the front trunk: many cars lack them, so without a reading they are left out, not called missing. */
    private class Panel(val item: AnswerItem, val value: Int?, optional: Boolean) {
        val counts = value != null || !optional
    }

    fun answer(q: VehicleQuestion, d: DiParsData, uk: Boolean): String? = when (q) {
        VehicleQuestion.ALL_CLOSED -> allClosed(d, uk)
        VehicleQuestion.WINDOWS_STATE -> windows(d, uk)
        VehicleQuestion.LOCKED -> locked(d, uk)
        else -> null
    }

    /** "Otwarte: ..." or null when nothing is known to be open. */
    fun openParts(d: DiParsData, uk: Boolean): String? = (doors(d, uk) + panes(d, uk) + lids(d, uk))
        .filter { it.item.on == true }
        .takeIf { it.isNotEmpty() }
        ?.joinToString(", ", if (uk) "Відчинено: " else "Otwarte: ", ".") { it.item.name }

    fun locked(d: DiParsData, uk: Boolean): String? = when (d.lockFL) {
        1 -> if (uk) "Авто не замкнене." else "Auto nie jest zaryglowane."
        2 -> if (uk) "Авто замкнене." else "Auto jest zaryglowane."
        else -> null
    }

    private fun panel(name: Pair<String, String>, uk: Boolean, value: Int?, kind: Kind, optional: Boolean = false): Panel {
        val open = when (value) {
            null -> null
            in kind.closed -> false
            in kind.open -> true
            else -> null
        }
        return Panel(AnswerItem(name.first, name.second, uk, open), value, optional)
    }

    private fun doors(d: DiParsData, uk: Boolean): List<Panel> = listOf(
        panel("lewe przednie drzwi" to "ліві передні двері", uk, d.doorFL, Kind.HINGE),
        panel("prawe przednie drzwi" to "праві передні двері", uk, d.doorFR, Kind.HINGE),
        panel("lewe tylne drzwi" to "ліві задні двері", uk, d.doorRL, Kind.HINGE),
        panel("prawe tylne drzwi" to "праві задні двері", uk, d.doorRR, Kind.HINGE),
    )

    private fun lids(d: DiParsData, uk: Boolean): List<Panel> = listOf(
        panel("bagażnik" to "багажник", uk, d.trunk, Kind.HATCH),
        panel("przedni bagażnik" to "передній багажник", uk, d.frontTrunk, Kind.HATCH, optional = true),
        panel("maska" to "капот", uk, d.hood, Kind.HINGE),
    )

    private fun panes(d: DiParsData, uk: Boolean): List<Panel> = listOf(
        panel("okno kierowcy" to "вікно водія", uk, d.windowFL, Kind.PANE),
        panel("okno pasażera" to "вікно пасажира", uk, d.windowFR, Kind.PANE),
        panel("lewa tylna szyba" to "ліве заднє вікно", uk, d.windowRL, Kind.PANE),
        panel("prawa tylna szyba" to "праве заднє вікно", uk, d.windowRR, Kind.PANE),
        panel("szyberdach" to "люк", uk, d.sunroof, Kind.PANE, optional = true),
    )

    private fun allClosed(d: DiParsData, uk: Boolean): String? {
        val panels = (doors(d, uk) + panes(d, uk) + lids(d, uk)).filter { it.counts }
        if (panels.all { it.item.on == null }) return null
        val missing = AnswerLists.missing(panels.filter { it.item.on == null }.map { it.item.name }, uk)
        val open = openParts(d, uk)
        val head = when {
            open != null -> (if (uk) "Не все зачинено. " else "Nie wszystko jest zamknięte. ") + open
            missing != null -> if (uk) "Відомі двері й вікна зачинені." else "Odczytane drzwi i okna są zamknięte."
            uk -> "Все зачинено."
            else -> "Wszystko jest zamknięte."
        }
        return listOfNotNull(head, missing, locked(d, uk)).joinToString(" ")
    }

    private fun windows(d: DiParsData, uk: Boolean): String? {
        val panels = panes(d, uk).filter { it.counts }
        if (panels.all { it.item.on == null }) return null
        val missing = AnswerLists.missing(panels.filter { it.item.on == null }.map { it.item.name }, uk)
        val (ajar, wide) = panels.filter { it.item.on == true }.partition { (it.value ?: 0) <= AJAR_MAX }
        val open = listOfNotNull(
            list(wide, if (uk) "Відчинено" else "Otwarte", uk, withPercent = true),
            list(ajar, if (uk) "Прочинено" else "Uchylone", uk, withPercent = false),
        )
        val closed = when {
            ajar.size + wide.size == panels.size -> null
            open.isNotEmpty() -> if (uk) "Решта зачинена." else "Reszta jest zamknięta."
            missing != null -> if (uk) "Відомі вікна зачинені." else "Odczytane okna są zamknięte."
            else -> if (uk) "Усі вікна зачинені." else "Wszystkie okna są zamknięte."
        }
        // "The rest is closed" is only true when every pane was read.
        val rest = closed.takeIf { open.isEmpty() || missing == null }
        return (open + listOfNotNull(rest, missing)).joinToString(" ")
    }

    private fun list(panels: List<Panel>, head: String, uk: Boolean, withPercent: Boolean): String? =
        panels.takeIf { it.isNotEmpty() }?.joinToString(", ", "$head: ", ".") { p ->
            val value = p.value ?: 0
            val percent = if (withPercent && value < FULLY_OPEN) (if (uk) " на " else " na ") + AnswerWords.percent(value, uk) else ""
            p.item.name + percent
        }

    /** Up to this opening a window is said to be ajar, without the percent. */
    private const val AJAR_MAX = 30
    private const val FULLY_OPEN = 100
}
