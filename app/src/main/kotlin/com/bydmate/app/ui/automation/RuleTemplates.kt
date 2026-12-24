package com.bydmate.app.ui.automation

import com.bydmate.app.data.automation.PowerOffWiperRule
import com.bydmate.app.data.automation.serviceStartTrigger
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.data.local.entity.RuleEntity
import com.bydmate.app.data.local.entity.TriggerDef
import com.bydmate.app.data.telegram.ReportField
import com.bydmate.app.data.telegram.TELEGRAM_REPORT_KIND
import org.json.JSONObject

/** [names] in order: zh, en, ru, pl, uk. */
private fun tName(lang: String, vararg names: String): String =
    when (lang) { "zh" -> names[0]; "ru", "be" -> names[2]; "pl" -> names[3]; "uk" -> names[4]; else -> names[1] }

private fun tempBelowZero(lang: String) = tName(
    lang, "车外温度 < 0°C", "Outside Temp < 0°C", "Темп. снаружи < 0°C",
    "Temp. zewn. < 0°C", "Темп. надворі < 0°C",
)

private fun startupTrigger(lang: String) = serviceStartTrigger(tName(
    lang, "BYDMate 启动", "BYDMate startup", "Запуск BYDMate", "Uruchomienie BYDMate", "Запуск BYDMate",
))

private fun autoAc(lang: String) = ActionDef(
    "自动空调", tName(lang, "自动空调", "Auto AC", "Авто AC", "Klimatyzacja auto", "Авто клімат"),
)

/** Disabled power-off wiper rule of 4.8: also added once to installs made before it. */
internal fun powerOffWiperTemplate(lang: String): RuleEntity = RuleEntity(
    name = tName(
        lang, "熄火抬起雨刮", "Wipers up at power-off", "Дворники при выключении",
        "Wycieraczki w górę po wyłączeniu", "Двірники вгору при вимкненні",
    ),
    enabled = false,
    triggerLogic = "AND",
    triggers = TriggerDef.listToJson(listOf(
        TriggerDef(
            param = "PowerOff",
            chineseName = "熄火",
            operator = "==",
            value = "true",
            displayName = tName(
                lang, "车辆熄火", "Car switches off", "Машина выключается",
                "Samochód się wyłącza", "Авто вимикається",
            ),
            kind = PowerOffWiperRule.KIND,
        ),
        TriggerDef("ExtTemp", "车外温度", "<", "0", tempBelowZero(lang)),
    )),
    actions = ActionDef.listToJson(listOf(
        ActionDef(
            PowerOffWiperRule.ACTION,
            tName(
                lang, "雨刮：维修位置", "Wipers: service position", "Дворники: сервисное положение",
                "Wycieraczki: pozycja serwisowa", "Двірники: сервісне положення",
            ),
        )
    )),
    cooldownSeconds = 60,
)

/** Disabled starter rules a fresh install gets once, named in [lang]. */
@Suppress("LongMethod") // a data table: one entry per template
internal fun starterTemplates(lang: String): List<RuleEntity> {
    return listOf(
        RuleEntity(
            name = tName(
                lang, "高速关窗", "Close windows on highway", "Закрыть окна на трассе",
                "Zamknij okna na autostradzie", "Закрити вікна на трасі",
            ),
            enabled = false,
            triggerLogic = "AND",
            triggers = TriggerDef.listToJson(listOf(
                TriggerDef("Speed", "车速", ">", "100",
                    tName(lang, "车速 > 100 km/h", "Speed > 100 km/h", "Скорость > 100 км/ч",
                        "Prędkość > 100 km/h", "Швидкість > 100 км/год"))
            )),
            actions = ActionDef.listToJson(listOf(
                ActionDef("车窗关闭",
                    tName(lang, "关闭所有车窗", "Close All Windows", "Закрыть все окна",
                        "Zamknij wszystkie okna", "Закрити всі вікна"))
            )),
            cooldownSeconds = 60
        ),
        RuleEntity(
            name = tName(lang, "冬季启动", "Winter start", "Зимний старт", "Zimowy start", "Зимовий старт"),
            enabled = false,
            triggerLogic = "AND",
            triggers = TriggerDef.listToJson(listOf(
                TriggerDef("ExtTemp", "车外温度", "<", "0", tempBelowZero(lang)),
                startupTrigger(lang)
            )),
            actions = ActionDef.listToJson(listOf(
                ActionDef("主驾座椅加热2档",
                    tName(lang, "主驾座椅加热2档", "Driver Heat 2", "Подогрев водителя 2",
                        "Podgrzewanie kierowcy 2", "Підігрів водія 2")),
                ActionDef("后视镜加热",
                    tName(lang, "后窗除霜开", "Rear Defrost On", "Обогрев заднего стекла вкл",
                        "Odmrażanie tylnej szyby wł.", "Обігрів заднього скла увімк."))
            )),
            cooldownSeconds = 600
        ),
        RuleEntity(
            name = tName(lang, "低电量ECO", "ECO at low SOC", "Эко при низком заряде",
                "ECO przy niskim naładowaniu", "Еко при низькому заряді"),
            enabled = false,
            triggerLogic = "AND",
            triggers = TriggerDef.listToJson(listOf(
                TriggerDef("SOC", "电量百分比", "<", "15", "SOC < 15%")
            )),
            actions = ActionDef.listToJson(listOf(
                ActionDef("ECO模式", tName(lang, "ECO 模式", "ECO Mode", "ECO режим", "Tryb ECO", "Режим ECO"))
            )),
            cooldownSeconds = 300
        ),
        RuleEntity(
            name = tName(lang, "夏季制冷", "Summer cooling", "Летнее охлаждение", "Letnie chłodzenie", "Літнє охолодження"),
            enabled = false,
            triggerLogic = "AND",
            triggers = TriggerDef.listToJson(listOf(
                TriggerDef("InsideTemp", "车内温度", ">", "30",
                    tName(lang, "车内温度 > 30°C", "Cabin Temp > 30°C", "Темп. салона > 30°C",
                        "Temp. w kabinie > 30°C", "Темп. в салоні > 30°C")),
                startupTrigger(lang)
            )),
            actions = ActionDef.listToJson(listOf(
                ActionDef("主驾座椅通风1档",
                    tName(lang, "主驾座椅通风1档", "Driver Vent 1", "Вентиляция водителя 1",
                        "Went. fotela kierowcy 1", "Вентиляція водія 1")),
                autoAc(lang)
            )),
            cooldownSeconds = 600
        ),
        RuleEntity(
            name = tName(lang, "行驶开遮阳帘", "Sunshade while driving", "Шторка при движении",
                "Roleta podczas jazdy", "Шторка під час руху"),
            enabled = false,
            triggerLogic = "AND",
            triggers = TriggerDef.listToJson(listOf(
                TriggerDef("Gear", "档位", "==", "4",
                    tName(lang, "档位 = D", "Gear = D", "Передача = D", "Bieg = D", "Передача = D"))
            )),
            actions = ActionDef.listToJson(listOf(
                ActionDef("遮阳帘打开",
                    tName(lang, "遮阳帘打开", "Sunshade Open", "Открыть шторку", "Otwórz roletę", "Відкрити шторку"))
            )),
            cooldownSeconds = 600
        ),
        RuleEntity(
            name = tName(lang, "充电时空调", "Climate while charging", "Климат при зарядке",
                "Klimatyzacja podczas ładowania", "Клімат під час заряджання"),
            enabled = false,
            triggerLogic = "AND",
            triggers = TriggerDef.listToJson(listOf(
                TriggerDef("ChargingStatus", "充电状态", "==", "2",
                    tName(lang, "充电状态 = 充电中", "Charging Status = Charging", "Зарядка = Начата",
                        "Ładowanie = w toku", "Заряджання = триває")),
                TriggerDef("ExtTemp", "车外温度", "<", "5",
                    tName(lang, "车外温度 < 5°C", "Outside Temp < 5°C", "Темп. снаружи < 5°C",
                        "Temp. zewn. < 5°C", "Темп. надворі < 5°C"))
            )),
            actions = ActionDef.listToJson(listOf(
                autoAc(lang),
                ActionDef("主驾座椅加热1档",
                    tName(lang, "主驾座椅加热1档", "Driver Heat 1", "Подогрев водителя 1",
                        "Podgrzewanie kierowcy 1", "Підігрів водія 1"))
            )),
            cooldownSeconds = 600
        ),
    ) + comfortTemplates(lang) + alertTemplates(lang) + telegramReportTemplates(lang) + powerOffWiperTemplate(lang) +
        spokenAlertTemplates(lang)
}

/**
 * Comfort profiles: a widget button and a PL/UK spoken phrase start the same actions. No window or
 * sunroof actions. The night profile is absent: the `screen` action only switches the backlight on or
 * off, it cannot dim.
 */
internal fun comfortTemplates(lang: String): List<RuleEntity> {
    fun action(command: String, zh: String, en: String, ru: String, pl: String, uk: String) =
        ActionDef(command, tName(lang, zh, en, ru, pl, uk))
    fun profile(name: String, button: Int, phrasePl: String, phraseUk: String, actions: List<ActionDef>) = RuleEntity(
        name = name,
        enabled = false,
        triggerLogic = "OR",
        triggers = TriggerDef.listToJson(listOf(
            newButtonPressTrigger(button),
            TriggerDef("Voice", "语音", "==", phrasePl, phrasePl, "voice"),
            TriggerDef("Voice", "语音", "==", phraseUk, phraseUk, "voice"),
        )),
        actions = ActionDef.listToJson(actions),
        cooldownSeconds = 60,
    )
    return listOf(
        profile(
            tName(lang, "冬季舒适", "Winter comfort", "Зимний комфорт", "Profil zimowy", "Зимовий профіль"),
            1, "profil zimowy", "зимовий профіль",
            listOf(
                action("主驾座椅加热3档", "主驾座椅加热3档", "Driver Heat 3", "Подогрев водителя 3",
                    "Podgrzewanie kierowcy 3", "Підігрів водія 3"),
                action("副驾座椅加热3档", "副驾座椅加热3档", "Passenger Heat 3", "Подогрев пассажира 3",
                    "Podgrzewanie pasażera 3", "Підігрів пасажира 3"),
                action("方向盘加热", "方向盘加热", "Steering Heat On", "Подогрев руля вкл",
                    "Ogrzewanie kierownicy wł.", "Підігрів керма увімк."),
                autoAc(lang),
                action("设置温度22", "温度 22°C", "Temperature 22°C", "Температура 22°C",
                    "Temperatura 22°C", "Температура 22°C"),
                action("后视镜加热", "后窗除霜开", "Rear Defrost On", "Обогрев заднего стекла вкл",
                    "Odmrażanie tylnej szyby wł.", "Обігрів заднього скла увімк."),
            ),
        ),
        profile(
            tName(lang, "夏季舒适", "Summer comfort", "Летний комфорт", "Profil letni", "Літній профіль"),
            2, "profil letni", "літній профіль",
            listOf(
                autoAc(lang),
                action("设置温度21", "温度 21°C", "Temperature 21°C", "Температура 21°C",
                    "Temperatura 21°C", "Температура 21°C"),
                action("主驾座椅通风2档", "主驾座椅通风2档", "Driver Vent 2", "Вентиляция водителя 2",
                    "Went. fotela kierowcy 2", "Вентиляція водія 2"),
                action("副驾座椅通风2档", "副驾座椅通风2档", "Passenger Vent 2", "Вентиляция пассажира 2",
                    "Went. fotela pasażera 2", "Вентиляція пасажира 2"),
            ),
        ),
        profile(
            tName(lang, "防雾", "Anti-fog", "Антизапотевание", "Przeciw parowaniu", "Проти запотівання"),
            3, "przeciw parowaniu", "проти запотівання",
            listOf(
                action("除霜", "吹前挡风玻璃", "Blow on Windshield", "Обдув лобового стекла",
                    "Nawiew na przednią szybę", "Обдув лобового скла"),
                autoAc(lang),
                action("外循环", "外循环", "Fresh Air", "Внешняя циркуляция",
                    "Obieg zewnętrzny", "Зовнішня циркуляція"),
                action("后视镜加热", "后窗除霜开", "Rear Defrost On", "Обогрев заднего стекла вкл",
                    "Odmrażanie tylnej szyby wł.", "Обігрів заднього скла увімк."),
            ),
        ),
    )
}

/** Ready-made alerts, disabled: spoken text plus a notification; thresholds are editable. */
internal fun alertTemplates(lang: String): List<RuleEntity> {
    fun alert(name: String, triggers: List<TriggerDef>, logic: String, text: String) = RuleEntity(
        name = name,
        enabled = false,
        triggerLogic = logic,
        triggers = TriggerDef.listToJson(triggers),
        actions = ActionDef.listToJson(listOf(
            ActionDef("", text, kind = "speak", payload = JSONObject().put("text", text).toString()),
            ActionDef(
                "", text, kind = "notification",
                payload = JSONObject().put("title", name).put("text", text).toString(),
            ),
        )),
        cooldownSeconds = ALERT_COOLDOWN_SECONDS,
    )
    fun tire(param: String, zh: String, en: String, ru: String, pl: String, uk: String) =
        TriggerDef(param, zh, "<", "200", tName(lang, zh, en, ru, pl, uk))
    return listOf(
        alert(
            tName(lang, "电量低", "Low battery", "Низкий заряд", "Niski poziom baterii", "Низький заряд"),
            listOf(TriggerDef("SOC", "电量百分比", "<", "20",
                tName(lang, "电量 < 20%", "SOC < 20%", "SOC < 20%", "SOC < 20%", "SOC < 20%"))),
            "AND",
            tName(lang, "电量低于20%", "Battery is below 20 percent", "Заряд батареи ниже 20 процентов",
                "Poziom baterii poniżej 20 procent", "Заряд батареї нижче 20 відсотків"),
        ),
        alert(
            tName(lang, "油量低", "Low fuel", "Мало топлива", "Mało paliwa", "Мало пального"),
            listOf(TriggerDef("FuelPercent", "油量百分比", "<", "15",
                tName(lang, "油量 < 15%", "Fuel < 15%", "Топливо < 15%", "Paliwo < 15%", "Пальне < 15%"))),
            "AND",
            tName(lang, "油量低于15%", "Fuel is below 15 percent", "Топлива меньше 15 процентов",
                "Poziom paliwa poniżej 15 procent", "Пального менше 15 відсотків"),
        ),
        alert(
            tName(lang, "胎压低", "Low tire pressure", "Низкое давление в шинах",
                "Niskie ciśnienie w oponach", "Низький тиск у шинах"),
            listOf(
                tire("TirePressFL", "左前轮气压 < 200 kPa", "Front left tire < 200 kPa",
                    "Левое переднее колесо < 200 kPa", "Lewe przednie koło < 200 kPa", "Ліве переднє колесо < 200 kPa"),
                tire("TirePressFR", "右前轮气压 < 200 kPa", "Front right tire < 200 kPa",
                    "Правое переднее колесо < 200 kPa", "Prawe przednie koło < 200 kPa", "Праве переднє колесо < 200 kPa"),
                tire("TirePressRL", "左后轮气压 < 200 kPa", "Rear left tire < 200 kPa",
                    "Левое заднее колесо < 200 kPa", "Lewe tylne koło < 200 kPa", "Ліве заднє колесо < 200 kPa"),
                tire("TirePressRR", "右后轮气压 < 200 kPa", "Rear right tire < 200 kPa",
                    "Правое заднее колесо < 200 kPa", "Prawe tylne koło < 200 kPa", "Праве заднє колесо < 200 kPa"),
            ),
            "OR",
            tName(lang, "胎压过低", "Low tire pressure", "Низкое давление в шинах",
                "Niskie ciśnienie w oponach", "Низький тиск у шинах"),
        ),
        alert(
            tName(lang, "已充电", "Charged", "Заряжено", "Naładowano", "Заряджено"),
            listOf(
                TriggerDef("SOC", "电量百分比", ">=", "80",
                    tName(lang, "电量 >= 80%", "SOC >= 80%", "SOC >= 80%", "SOC >= 80%", "SOC >= 80%")),
                TriggerDef("ChargingStatus", "充电状态", "==", "2",
                    tName(lang, "充电状态 = 充电中", "Charging Status = Charging", "Зарядка = Начата",
                        "Ładowanie = w toku", "Заряджання = триває")),
            ),
            "AND",
            tName(lang, "电量已达80%", "Battery reached 80 percent", "Батарея заряжена до 80 процентов",
                "Bateria naładowana do 80 procent", "Батарею заряджено до 80 відсотків"),
        ),
    )
}

private const val ALERT_COOLDOWN_SECONDS = 1800

/** The two Telegram report rules of 3.19, disabled: also added once to installs made before it. */
internal fun telegramReportTemplates(lang: String): List<RuleEntity> {
    // Local helper with be/pt/es on top of the shared tName; uk defaults to en.
    fun tName(zh: String, en: String, ru: String, be: String, pl: String, pt: String, es: String = en, uk: String = en): String = when (lang) {
        "zh" -> zh
        "ru" -> ru
        "be" -> be
        "pl" -> pl
        "pt" -> pt
        "es" -> es
        "uk" -> uk
        else -> en
    }
    val reportName = tName(
        "Telegram 报告", "Telegram report", "Отчёт в Telegram",
        "Справаздача ў Telegram", "Raport w Telegramie", "Relatório no Telegram", "Informe en Telegram", "Звіт у Telegram",
    )
    fun report(vararg fields: ReportField) = ActionDef(
        command = "",
        displayName = reportName,
        kind = TELEGRAM_REPORT_KIND,
        payload = telegramReportPayload(fields.toSet(), ""),
    )
    return listOf(
        RuleEntity(
            name = tName(
                "车在哪里", "Where the car is", "Где машина",
                "Дзе машына", "Gdzie jest samochód", "Onde está o carro", "Dónde está el coche", "Де автомобіль",
            ),
            enabled = false,
            triggerLogic = "AND",
            triggers = TriggerDef.listToJson(listOf(
                TriggerDef("Gear", "档位", "==", "1", tName(
                    "档位 = P", "Gear = P", "Передача = P", "Перадача = P", "Bieg = P", "Marcha = P", "Marcha = P", "Передача = P",
                ))
            )),
            actions = ActionDef.listToJson(listOf(report(ReportField.LOCATION, ReportField.SOC, ReportField.RANGE))),
            cooldownSeconds = 60
        ),
        RuleEntity(
            name = tName(
                "启动时状态", "Status at start", "Статус при запуске",
                "Стан пры запуску", "Stan przy uruchomieniu", "Status ao iniciar", "Estado al iniciar", "Стан при запуску",
            ),
            enabled = false,
            triggerLogic = "AND",
            triggers = TriggerDef.listToJson(listOf(
                serviceStartTrigger(tName(
                    "BYDMate 启动", "BYDMate startup", "Запуск BYDMate",
                    "Запуск BYDMate", "Uruchomienie BYDMate", "Inicialização do BYDMate", "Inicio de BYDMate", "Запуск BYDMate",
                ))
            )),
            actions = ActionDef.listToJson(listOf(report(ReportField.SOC, ReportField.RANGE, ReportField.TRIP))),
            cooldownSeconds = 60
        ),
    )
}
