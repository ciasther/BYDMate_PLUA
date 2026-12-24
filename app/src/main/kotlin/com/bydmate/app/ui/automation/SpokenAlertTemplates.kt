package com.bydmate.app.ui.automation

import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.data.local.entity.RuleEntity
import com.bydmate.app.data.local.entity.TriggerDef
import org.json.JSONObject

private const val TEN_MINUTES = 600
private const val ONE_HOUR = 3600
private const val TWO_MINUTES = 120

/** One condition with its Polish and Ukrainian label. */
private class SpokenCondition(
    val param: String, val zh: String, val operator: String, val value: String, val pl: String, val uk: String,
)

/** One warning; [name] and [text] in Polish and in Ukrainian. */
private class Spoken(
    val name: Pair<String, String>,
    val text: Pair<String, String>,
    val conditions: List<SpokenCondition>,
    val cooldown: Int,
    val oncePerTrip: Boolean = false,
)

private val moving = SpokenCondition("Speed", "车速", ">", "0", "Samochód jedzie", "Авто рухається")
private val parked = SpokenCondition("Gear", "档位", "==", "1", "Bieg = P", "Передача = P")
private val driverDoorOpen = SpokenCondition("DoorFL", "主驾车门", "==", "1", "Drzwi kierowcy otwarte", "Двері водія відчинені")

private val spokenAlerts = listOf(
    Spoken(
        "Deszcz, a okna otwarte" to "Дощ, а вікна відчинені",
        "Pada deszcz, a otwarte: {okna}." to "Іде дощ, а відчинено: {вікна}.",
        listOf(SpokenCondition("Rain", "雨量", ">", "0", "Pada deszcz", "Іде дощ")),
        TEN_MINUTES,
    ),
    Spoken(
        "Otwarte okna na postoju" to "Відчинені вікна на стоянці",
        "Uwaga, otwarte: {okna}." to "Увага, відчинено: {вікна}.",
        listOf(parked, driverDoorOpen),
        TWO_MINUTES,
    ),
    Spoken(
        "Otwarty bagażnik na postoju" to "Відчинений багажник на стоянці",
        "Bagażnik jest otwarty." to "Багажник відчинений.",
        listOf(parked, driverDoorOpen, SpokenCondition("Trunk", "后备箱门", "==", "1", "Bagażnik otwarty", "Багажник відчинений")),
        TWO_MINUTES,
    ),
    Spoken(
        "Mróz na drodze" to "Мороз на дорозі",
        "Na zewnątrz {temperatura}. Może być ślisko." to "Надворі {температура}. Може бути слизько.",
        listOf(SpokenCondition("ExtTemp", "车外温度", "<=", "0", "Temp. zewn. ≤ 0°C", "Темп. надворі ≤ 0°C"), moving),
        ONE_HOUR, oncePerTrip = true,
    ),
    Spoken(
        "Słaby akumulator 12 V" to "Слабкий акумулятор 12 В",
        "Słaby akumulator 12 woltów. Warto go sprawdzić." to "Слабкий акумулятор 12 вольт. Варто його перевірити.",
        listOf(SpokenCondition("Voltage12V", "蓄电池电压", "<", "11.8", "Akumulator < 11,8 V", "Акумулятор < 11,8 В")),
        ONE_HOUR,
    ),
    Spoken(
        "Słaba bateria kluczyka" to "Слабка батарейка ключа",
        "Słaba bateria w kluczyku." to "Слабка батарейка в ключі.",
        listOf(SpokenCondition("KeyBattery", "钥匙电池状态", ">", "0", "Bateria kluczyka słaba", "Батарейка ключа слабка"), moving),
        ONE_HOUR, oncePerTrip = true,
    ),
    Spoken(
        "Powitanie w drodze" to "Привітання в дорозі",
        "Dzień dobry. Bateria: {bateria}. Zasięg: {zasięg}. Na zewnątrz {temperatura}." to
        "Доброго дня. Батарея: {батарея}. Запас ходу: {запас}. Надворі {температура}.",
        listOf(moving),
        ONE_HOUR, oncePerTrip = true,
    ),
)

/** Disabled spoken warnings; they exist in Polish and Ukrainian only, other languages get none. */
internal fun spokenAlertTemplates(lang: String): List<RuleEntity> {
    if (lang != "pl" && lang != "uk") return emptyList()
    val uk = lang == "uk"
    return spokenAlerts.map { alert ->
        val text = if (uk) alert.text.second else alert.text.first
        RuleEntity(
            name = if (uk) alert.name.second else alert.name.first,
            enabled = false,
            triggerLogic = "AND",
            triggers = TriggerDef.listToJson(alert.conditions.map {
                TriggerDef(it.param, it.zh, it.operator, it.value, if (uk) it.uk else it.pl)
            }),
            actions = ActionDef.listToJson(listOf(
                ActionDef("", text, kind = "speak", payload = JSONObject().put("text", text).toString()),
            )),
            cooldownSeconds = alert.cooldown,
            fireOncePerTrip = alert.oncePerTrip,
        )
    }
}
