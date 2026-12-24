package com.bydmate.app.ui.automation

import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.RuleDraftValidator
import com.bydmate.app.data.automation.SharedRule
import com.bydmate.app.data.automation.SpeechPlaceholder
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.data.local.entity.TriggerDef
import com.bydmate.app.data.vehicle.CommandTranslator
import com.bydmate.app.data.vehicle.WriteAllowlist
import com.bydmate.app.voice.VoicePhrase
import com.bydmate.app.voice.VoiceTriggerValidation
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** «Эко при низком заряде» is back exactly as before its removal in ec94f907 (#253). */
class StarterTemplatesTest {

    @Test fun `eco at low charge is shipped disabled with SOC below 15 and a 300 s cooldown`() {
        val rule = starterTemplates("ru").single { it.name == "Эко при низком заряде" }
        assertFalse(rule.enabled)
        assertEquals("AND", rule.triggerLogic)
        assertEquals(300, rule.cooldownSeconds)
        val trigger = TriggerDef.listFromJson(rule.triggers).single()
        assertEquals("SOC", trigger.param)
        assertEquals("<", trigger.operator)
        assertEquals("15", trigger.value)
        val action = ActionDef.listFromJson(rule.actions).single()
        assertEquals("ECO模式", action.command)
        assertEquals("ECO режим", action.displayName)
        assertTrue(CommandTranslator.resolve(action.command).isNotEmpty())
    }

    @Test fun `winter start and summer cooling wait for the BYDMate start, only the sunshade for gear D`() {
        for (lang in listOf("ru", "be", "en", "es", "pl", "pt", "zh", "uk")) {
            val triggers = starterTemplates(lang).flatMap { TriggerDef.listFromJson(it.triggers) }
            assertTrue(lang, triggers.none { it.param == "PowerState" })
        }
        val ru = starterTemplates("ru")
        fun lastTrigger(name: String) = TriggerDef.listFromJson(ru.single { it.name == name }.triggers).last()
        for (name in listOf("Зимний старт", "Летнее охлаждение")) {
            val start = lastTrigger(name)
            assertEquals(name, "service_start", start.kind)
            assertEquals(name, "Запуск BYDMate", start.displayName)
        }
        assertEquals("ExtTemp", TriggerDef.listFromJson(ru.single { it.name == "Зимний старт" }.triggers).first().param)
        assertEquals("InsideTemp", TriggerDef.listFromJson(ru.single { it.name == "Летнее охлаждение" }.triggers).first().param)
        val gear = lastTrigger("Шторка при движении")
        assertEquals("Gear", gear.param)
        assertEquals("4", gear.value)
        assertEquals("Передача = D", gear.displayName)
        assertTrue(TRIGGER_PARAMS.none { it.param == "PowerState" })
    }

    @Test fun `wipers at power-off ship disabled, raise the wipers on a power-off below 0 C`() {
        for (rules in listOf(starterTemplates("ru"), listOf(powerOffWiperTemplate("ru")))) {
            val rule = rules.single { it.name == "Дворники при выключении" }
            assertFalse(rule.enabled)
            assertEquals("AND", rule.triggerLogic)
            val triggers = TriggerDef.listFromJson(rule.triggers)
            assertEquals(com.bydmate.app.data.automation.PowerOffWiperRule.KIND, triggers[0].kind)
            assertEquals("ExtTemp", triggers[1].param)
            assertEquals("<", triggers[1].operator)
            assertEquals("0", triggers[1].value)
            val action = ActionDef.listFromJson(rule.actions).single()
            assertEquals(com.bydmate.app.data.automation.PowerOffWiperRule.ACTION, action.command)
            assertTrue(CommandTranslator.resolve(action.command).isNotEmpty())
        }
    }

    @Test fun `the rule name follows the language`() {
        assertTrue(starterTemplates("en").any { it.name == "ECO at low SOC" })
        assertTrue(starterTemplates("zh").any { it.name == "低电量ECO" })
        assertTrue(starterTemplates("be").any { it.name == "Эко при низком заряде" })
        assertTrue(starterTemplates("pl").any { it.name == "ECO przy niskim naładowaniu" })
        assertTrue(starterTemplates("uk").any { it.name == "Еко при низькому заряді" })
    }

    @Test fun `every starter rule has its own Polish and Ukrainian name, not the English one`() {
        val en = starterTemplates("en")
        for (lang in listOf("pl", "uk")) {
            val localized = starterTemplates(lang)
            assertEquals("$lang: only the spoken alerts come on top", en.size + spokenAlertTemplates(lang).size, localized.size)
            en.zip(localized).forEach { (e, l) -> assertNotEquals("$lang: ${e.name}", e.name, l.name) }
            assertEquals("$lang: names must be unique", localized.size, localized.map { it.name }.toSet().size)
        }
    }

    @Test fun `no starter rule, trigger or action has a blank name in any language`() {
        for (lang in listOf("ru", "be", "en", "es", "pl", "pt", "zh", "uk")) {
            for (rule in starterTemplates(lang)) {
                assertFalse("$lang: rule name", rule.name.isBlank())
                TriggerDef.listFromJson(rule.triggers).forEach { assertFalse("$lang ${rule.name}: trigger", it.displayName.isBlank()) }
                ActionDef.listFromJson(rule.actions).forEach { assertFalse("$lang ${rule.name}: action", it.displayName.isBlank()) }
            }
        }
    }

    @Test fun `two Telegram report templates ship disabled with a report action`() {
        val rules = telegramReportTemplates("ru")
        assertEquals(listOf("Где машина", "Статус при запуске"), rules.map { it.name })
        rules.forEach { rule ->
            assertFalse(rule.enabled)
            val action = ActionDef.listFromJson(rule.actions).single()
            assertEquals("telegram_report", action.kind)
            assertTrue(action.payload!!.contains("\"soc\""))
        }
        assertTrue(starterTemplates("ru").map { it.name }.containsAll(listOf("Где машина", "Статус при запуске")))
    }

    @Test fun `the Telegram report templates have their own name in every interface language`() {
        assertEquals(listOf("Дзе машына", "Стан пры запуску"), telegramReportTemplates("be").map { it.name })
        assertEquals(listOf("Gdzie jest samochód", "Stan przy uruchomieniu"), telegramReportTemplates("pl").map { it.name })
        assertEquals(listOf("Onde está o carro", "Status ao iniciar"), telegramReportTemplates("pt").map { it.name })
        assertEquals(listOf("Dónde está el coche", "Estado al iniciar"), telegramReportTemplates("es").map { it.name })
    }

    @Test fun `the Telegram report trigger and action names follow the language too`() {
        for (lang in listOf("ru", "be", "en", "es", "pl", "pt", "zh", "uk")) {
            val rules = telegramReportTemplates(lang)
            val gearTrigger = TriggerDef.listFromJson(rules[0].triggers).single()
            val startupTrigger = TriggerDef.listFromJson(rules[1].triggers).single()
            val actionName = ActionDef.listFromJson(rules[0].actions).single().displayName
            assertFalse(lang, gearTrigger.displayName.isBlank())
            assertFalse(lang, startupTrigger.displayName.isBlank())
            assertFalse(lang, actionName.isBlank())
        }
        assertEquals("Перадача = P", TriggerDef.listFromJson(telegramReportTemplates("be").first().triggers).single().displayName)
        assertEquals("Bieg = P", TriggerDef.listFromJson(telegramReportTemplates("pl").first().triggers).single().displayName)
        assertEquals("Marcha = P", TriggerDef.listFromJson(telegramReportTemplates("pt").first().triggers).single().displayName)
        assertEquals("Справаздача ў Telegram", ActionDef.listFromJson(telegramReportTemplates("be").first().actions).single().displayName)
        assertEquals("Raport w Telegramie", ActionDef.listFromJson(telegramReportTemplates("pl").first().actions).single().displayName)
        assertEquals("Relatório no Telegram", ActionDef.listFromJson(telegramReportTemplates("pt").first().actions).single().displayName)
        assertEquals("Informe en Telegram", ActionDef.listFromJson(telegramReportTemplates("es").first().actions).single().displayName)
    }

    @Test fun `the Telegram report templates have Ukrainian names, not the English fallback`() {
        assertEquals(listOf("Де автомобіль", "Стан при запуску"), telegramReportTemplates("uk").map { it.name })
        assertEquals("Передача = P", TriggerDef.listFromJson(telegramReportTemplates("uk").first().triggers).single().displayName)
        assertEquals("Запуск BYDMate", TriggerDef.listFromJson(telegramReportTemplates("uk")[1].triggers).single().displayName)
        assertEquals("Звіт у Telegram", ActionDef.listFromJson(telegramReportTemplates("uk").first().actions).single().displayName)
        val en = telegramReportTemplates("en").map { it.name }
        for (lang in listOf("ru", "be", "es", "pl", "pt", "zh", "uk")) {
            assertTrue(lang, telegramReportTemplates(lang).map { it.name }.none { it in en })
        }
    }

    // --- Comfort profiles: winter, summer, anti-fog ---

    private val comfortLangs = listOf("ru", "be", "en", "es", "pl", "pt", "zh", "uk")
    private val opening = listOf("window_", "sunroof_", "trunk", "doors_")

    private val allowlist: WriteAllowlist by lazy {
        val root = generateSequence(File(".").canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/assets/competitor-actions.json").exists() }
            ?: error("Cannot find app/src/main/assets/competitor-actions.json from ${File(".").canonicalPath}")
        WriteAllowlist.loadProduction { File(root, "app/src/main/assets/competitor-actions.json").readText() }
    }

    @Test fun `comfort templates are three disabled profiles started by a widget button or a spoken phrase`() {
        for (lang in comfortLangs) {
            val rules = comfortTemplates(lang)
            assertEquals(lang, 3, rules.size)
            rules.forEachIndexed { i, rule ->
                assertFalse("$lang ${rule.name}: must ship disabled", rule.enabled)
                assertEquals("$lang ${rule.name}: any one trigger starts it", "OR", rule.triggerLogic)
                assertTrue("$lang ${rule.name}: cooldown", rule.cooldownSeconds > 0)
                val triggers = TriggerDef.listFromJson(rule.triggers)
                assertEquals(lang, listOf("button_press", "voice", "voice"), triggers.map { it.kind })
                assertEquals("$lang ${rule.name}: widget button", (i + 1).toString(), triggers[0].value)
                assertTrue("$lang ${rule.name}: actions", ActionDef.listFromJson(rule.actions).isNotEmpty())
            }
        }
    }

    @Test fun `comfort profiles are in the starter set exactly once, still disabled`() {
        for (lang in comfortLangs) {
            val starters = starterTemplates(lang)
            for (rule in comfortTemplates(lang)) {
                assertEquals("$lang ${rule.name}", 1, starters.count { it.name == rule.name })
                assertFalse("$lang ${rule.name}", starters.single { it.name == rule.name }.enabled)
            }
            assertTrue("$lang: every starter ships disabled", starters.none { it.enabled })
        }
    }

    @Test fun `comfort profile names are Polish and Ukrainian, not English`() {
        val en = comfortTemplates("en").map { it.name }
        assertEquals(listOf("Winter comfort", "Summer comfort", "Anti-fog"), en)
        assertEquals(listOf("Profil zimowy", "Profil letni", "Przeciw parowaniu"), comfortTemplates("pl").map { it.name })
        assertEquals(listOf("Зимовий профіль", "Літній профіль", "Проти запотівання"), comfortTemplates("uk").map { it.name })
        for (lang in listOf("pl", "uk", "ru", "zh")) {
            comfortTemplates(lang).zip(en).forEach { (rule, english) -> assertNotEquals("$lang: $english", english, rule.name) }
        }
        for (lang in comfortLangs) {
            val names = comfortTemplates(lang).map { it.name }
            assertEquals("$lang: names must be unique", 3, names.toSet().size)
        }
    }

    @Test fun `every comfort action is named in every language`() {
        for (lang in comfortLangs) for (rule in comfortTemplates(lang)) {
            ActionDef.listFromJson(rule.actions).forEach { assertFalse("$lang ${rule.name} ${it.command}", it.displayName.isBlank()) }
        }
        val en = comfortTemplates("en").flatMap { ActionDef.listFromJson(it.actions) }
        for (lang in listOf("pl", "uk", "ru")) {
            val localized = comfortTemplates(lang).flatMap { ActionDef.listFromJson(it.actions) }
            assertEquals(en.map { it.command }, localized.map { it.command })
            en.zip(localized).forEach { (e, l) -> assertNotEquals("$lang ${e.command}", e.displayName, l.displayName) }
        }
    }

    private fun comfortActions(): List<Pair<String, ActionDef>> = comfortLangs.flatMap { lang ->
        comfortTemplates(lang).flatMap { rule -> ActionDef.listFromJson(rule.actions).map { "$lang ${rule.name}" to it } }
    }

    @Test fun `comfort profiles open no window, sunroof, trunk or lock`() {
        for ((where, action) in comfortActions()) {
            val what = "$where ${action.command}"
            assertEquals(what, "param", action.kind)
            assertFalse(what, ActionDispatcher.isWindowOpenCommand(action.command))
            assertFalse(what, ActionDispatcher.isSunroofOpenCommand(action.command))
            assertFalse(what, listOf("打开", "开锁", "解锁", "后备箱", "前备箱", "天窗", "车窗").any { action.command.contains(it) })
            val names = CommandTranslator.resolve(action.command).map { it.actionName }
            assertTrue("$what -> $names", names.none { name -> opening.any { name.contains(it) } })
        }
        assertTrue("the actions to check", comfortActions().size >= 3 * comfortLangs.size)
    }

    @Test fun `every comfort command is known to the translator and written inside the allowlist`() {
        val seen = mutableSetOf<String>()
        for (rule in comfortTemplates("en")) for (action in ActionDef.listFromJson(rule.actions)) {
            seen += action.command
            val seat = CommandTranslator.resolveSeat(action.command)
            if (seat != null) {
                // Seat levels go through the seat channel, proven per value in LevelFamilyTest.
                assertTrue("${action.command}: level", seat.level in 1..5)
                assertNotNull("${action.command}: not a level family value", LevelFamily.of(action.command))
                continue
            }
            val resolved = CommandTranslator.resolve(action.command)
            assertTrue("${rule.name}: ${action.command} is unknown to the translator", resolved.isNotEmpty())
            for (r in resolved) {
                val entry = allowlist.find(r.actionName)
                assertNotNull("${action.command} -> ${r.actionName} is not in the allowlist", entry)
                assertTrue(
                    "${action.command} -> ${r.actionName}=${r.value} outside [${entry!!.valueMin}..${entry.valueMax}]",
                    r.value in entry.valueMin..entry.valueMax,
                )
            }
        }
        assertTrue("the commands to check", seen.size >= 10)
    }

    @Test fun `every comfort profile does what its name says`() {
        val commands = comfortTemplates("en").associate { rule -> rule.name to ActionDef.listFromJson(rule.actions).map { it.command } }
        val winter = commands.getValue("Winter comfort")
        assertTrue(winter.any { it.startsWith("主驾座椅加热") })
        assertTrue(winter.any { it.startsWith("副驾座椅加热") })
        assertTrue(winter.contains("方向盘加热"))
        assertTrue("winter must not ventilate the seats", winter.none { it.contains("通风") })
        val summer = commands.getValue("Summer comfort")
        assertTrue(summer.any { it.startsWith("主驾座椅通风") })
        assertTrue("summer must not heat the seats or the wheel", summer.none { it.contains("加热") })
        val antiFog = commands.getValue("Anti-fog")
        assertTrue(antiFog.contains("除霜"))
        assertTrue(antiFog.contains("外循环"))
    }

    @Test fun `comfort voice phrases match what is said, only their own profile, in both languages`() {
        val rules = comfortTemplates("pl")
        val phrases = rules.map { r -> TriggerDef.listFromJson(r.triggers).filter { it.kind == "voice" }.map { it.value } }
        assertEquals(listOf(listOf("profil zimowy", "зимовий профіль"), listOf("profil letni", "літній профіль"), listOf("przeciw parowaniu", "проти запотівання")), phrases)
        assertEquals("both languages ride on every language's template", phrases, comfortTemplates("uk").map { r -> TriggerDef.listFromJson(r.triggers).filter { it.kind == "voice" }.map { it.value } })
        val all = phrases.flatten()
        assertEquals("no two phrases collide", all.size, all.map { VoicePhrase.normalize(it) }.toSet().size)
        phrases.forEachIndexed { i, own ->
            own.forEach { phrase ->
                assertTrue(phrase, VoicePhrase.isExact(phrase.replaceFirstChar { it.uppercase() } + ".", phrase))
                phrases.filterIndexed { j, _ -> j != i }.flatten().forEach { other ->
                    assertFalse("$phrase vs $other", VoicePhrase.isExact(other, phrase))
                }
            }
        }
        assertEquals(VoiceTriggerValidation.Collision.None, VoiceTriggerValidation.check("profil zimowy", emptyMap()))
    }

    // --- Alerts: low battery, low fuel, low tires, charged ---

    private val alertLangs = comfortLangs

    private fun alertActions(rule: com.bydmate.app.data.local.entity.RuleEntity) = ActionDef.listFromJson(rule.actions)

    private fun spoken(rule: com.bydmate.app.data.local.entity.RuleEntity): String =
        JSONObject(alertActions(rule).first { it.kind == "speak" }.payload!!).getString("text")

    @Test fun `alert templates are four disabled rules with a 30 minute cooldown`() {
        for (lang in alertLangs) {
            val rules = alertTemplates(lang)
            assertEquals(lang, 4, rules.size)
            for (r in rules) {
                assertFalse("$lang ${r.name} enabled", r.enabled)
                assertTrue("$lang ${r.name} cooldown ${r.cooldownSeconds}", r.cooldownSeconds >= 1800)
                assertTrue("$lang name", r.name.isNotBlank())
            }
        }
    }

    @Test fun `alert conditions are the documented thresholds and logic`() {
        val rules = alertTemplates("en")
        fun cond(i: Int) = TriggerDef.listFromJson(rules[i].triggers).map { Triple(it.param, it.operator, it.value) }
        assertEquals(listOf(Triple("SOC", "<", "20")), cond(0))
        assertEquals(listOf(Triple("FuelPercent", "<", "15")), cond(1))
        assertEquals(
            listOf("TirePressFL", "TirePressFR", "TirePressRL", "TirePressRR").map { Triple(it, "<", "200") },
            cond(2),
        )
        assertEquals("OR", rules[2].triggerLogic)
        assertEquals(listOf(Triple("SOC", ">=", "80"), Triple("ChargingStatus", "==", "2")), cond(3))
        assertEquals("AND", rules[3].triggerLogic)
        assertEquals("AND", rules[0].triggerLogic)
        assertEquals("AND", rules[1].triggerLogic)
    }

    @Test fun `every alert passes the rule editor checks in every language`() {
        for (lang in alertLangs) for (r in alertTemplates(lang)) {
            val where = "$lang ${r.name}"
            assertNull(where, RuleDraftValidator.validateActions(alertActions(r)))
            for (t in TriggerDef.listFromJson(r.triggers)) {
                assertTrue("$where ${t.param} is a catalog parameter", TRIGGER_PARAMS.any { it.param == t.param })
            }
        }
    }

    @Test fun `alerts only speak and notify, never change the car`() {
        for (lang in alertLangs) for (r in alertTemplates(lang)) {
            val kinds = alertActions(r).map { it.kind }
            assertEquals("$lang ${r.name}", listOf("speak", "notification"), kinds)
            assertTrue(alertActions(r).all { it.command.isEmpty() })
        }
    }

    @Test fun `alert spoken text and notification are not empty`() {
        for (lang in alertLangs) for (r in alertTemplates(lang)) {
            assertTrue("$lang ${r.name} speak", spoken(r).isNotBlank())
            val notification = JSONObject(alertActions(r).first { it.kind == "notification" }.payload!!)
            assertEquals("$lang ${r.name} title", r.name, notification.getString("title"))
            assertTrue("$lang ${r.name} text", notification.getString("text").isNotBlank())
        }
    }

    @Test fun `Polish and Ukrainian alerts speak their own language`() {
        val ru = alertTemplates("ru").map { spoken(it) }
        val en = alertTemplates("en").map { spoken(it) }
        for (lang in listOf("pl", "uk")) {
            val own = alertTemplates(lang)
            own.forEachIndexed { i, r ->
                assertNotEquals("$lang ${r.name} = ru", ru[i], spoken(r))
                assertNotEquals("$lang ${r.name} = en", en[i], spoken(r))
                assertNotEquals("$lang name = ru", alertTemplates("ru")[i].name, r.name)
                assertNotEquals("$lang name = en", alertTemplates("en")[i].name, r.name)
            }
        }
        for (r in alertTemplates("uk")) {
            val text = spoken(r) + r.name + r.triggers
            assertFalse("Russian letter in uk: $text", text.any { it in "ыэъёЫЭЪЁ" })
        }
    }

    @Test fun `alerts are in the starter set exactly once, with names unique among all templates`() {
        for (lang in alertLangs) {
            val all = starterTemplates(lang)
            for (rule in alertTemplates(lang)) {
                assertEquals("$lang ${rule.name}", 1, all.count { it.name == rule.name })
            }
            assertEquals("$lang: names must be unique", all.size, all.map { it.name }.toSet().size)
        }
    }

    @Test fun `the rear window heat has one name in every ready rule that uses it`() {
        val names = mapOf("en" to "Rear Defrost On", "pl" to "Odmrażanie tylnej szyby wł.", "uk" to "Обігрів заднього скла увімк.")
        for ((lang, name) in names) {
            val used = starterTemplates(lang).flatMap { ActionDef.listFromJson(it.actions) }.filter { it.command == "后视镜加热" }
            assertTrue(lang, used.isNotEmpty())
            assertEquals(lang, setOf(name), used.map { it.displayName }.toSet())
        }
    }

    // --- Spoken alerts: Polish and Ukrainian only ---

    private val spokenLangs = listOf("pl", "uk")

    @Test fun `spoken alerts exist in Polish and Ukrainian only`() {
        for (lang in comfortLangs - spokenLangs.toSet()) assertTrue(lang, spokenAlertTemplates(lang).isEmpty())
        for (lang in spokenLangs) {
            val names = spokenAlertTemplates(lang).map { it.name }
            assertEquals(lang, 7, names.size)
            assertTrue("$lang: in the starter set", starterTemplates(lang).map { it.name }.containsAll(names))
        }
        assertTrue(spokenAlertTemplates("pl").zip(spokenAlertTemplates("uk")).none { (pl, uk) -> pl.name == uk.name || spoken(pl) == spoken(uk) })
    }

    @Test fun `the alerts about windows and the trunk say what is open, none speaks of a finished charge`() {
        val expected = mapOf(
            "pl" to listOf(
                "Deszcz, a okna otwarte" to "Pada deszcz, a otwarte: {okna}.",
                "Otwarte okna na postoju" to "Uwaga, otwarte: {okna}.",
                "Otwarty bagażnik na postoju" to "Bagażnik jest otwarty.",
            ),
            "uk" to listOf(
                "Дощ, а вікна відчинені" to "Іде дощ, а відчинено: {вікна}.",
                "Відчинені вікна на стоянці" to "Увага, відчинено: {вікна}.",
                "Відчинений багажник на стоянці" to "Багажник відчинений.",
            ),
        )
        for ((lang, alerts) in expected) {
            assertEquals(lang, alerts, spokenAlertTemplates(lang).take(3).map { it.name to spoken(it) })
            val charge = Regex("ładowan|заряджан", RegexOption.IGNORE_CASE)
            assertTrue(lang, spokenAlertTemplates(lang).none { charge.containsMatchIn(it.name + spoken(it)) })
        }
    }

    @Test fun `spoken alerts ship disabled, repeat no sooner than two minutes and only speak`() {
        for (lang in spokenLangs) for (r in spokenAlertTemplates(lang)) {
            assertFalse("$lang ${r.name} enabled", r.enabled)
            assertTrue("$lang ${r.name} cooldown ${r.cooldownSeconds}", r.cooldownSeconds >= 120)
            assertEquals("$lang ${r.name}", listOf("speak"), alertActions(r).map { it.kind })
            assertTrue("$lang ${r.name}", alertActions(r).all { it.command.isEmpty() })
        }
    }

    @Test fun `every spoken alert passes the import and the editor checks`() {
        for (lang in spokenLangs) for (r in spokenAlertTemplates(lang)) {
            assertNull("$lang ${r.name}", importProblem(SharedRule.fromEntity(r)))
            assertNull("$lang ${r.name}", RuleDraftValidator.validateActions(alertActions(r)))
        }
    }

    @Test fun `every marker of a spoken alert is one the car can fill`() {
        val marker = Regex("\\{([^{}]+)\\}")
        for (lang in spokenLangs) {
            val used = spokenAlertTemplates(lang).flatMap { r -> marker.findAll(spoken(r)).map { it.groupValues[1] } }
            val known = SpeechPlaceholder.entries.map { if (lang == "uk") it.uk else it.pl }
            assertTrue("$lang uses markers", used.isNotEmpty())
            assertTrue("$lang unknown: ${used - known.toSet()}", known.containsAll(used))
        }
    }
}
