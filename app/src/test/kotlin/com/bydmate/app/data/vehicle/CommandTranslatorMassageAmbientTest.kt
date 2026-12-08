package com.bydmate.app.data.vehicle

import com.bydmate.app.data.vehicle.CommandTranslator.Resolved
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Massage, ambient brightness and passenger temperature strings, and their agreement with the allowlist. */
class CommandTranslatorMassageAmbientTest {

    private val allowlist: WriteAllowlist by lazy {
        val root = generateSequence(File(".").canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/assets/competitor-actions.json").exists() }
            ?: error("competitor-actions.json not found from ${File(".").canonicalPath}")
        val json = File(root, "app/src/main/assets/competitor-actions.json").readText()
        WriteAllowlist.loadProduction { json }
    }

    @Test fun `ambient brightness levels map to raw 2 3 4`() {
        for ((lvl, raw) in listOf(1 to 2, 2 to 3, 3 to 4)) {
            assertEquals(listOf(Resolved("ambient_light_lvl$lvl", raw)), CommandTranslator.resolve("氛围灯亮度${lvl}档"))
        }
        for (bad in listOf("氛围灯亮度0档", "氛围灯亮度4档", "氛围灯亮度5档", "氛围灯亮度档", "氛围灯亮度-1档")) {
            assertTrue(bad, CommandTranslator.resolve(bad).isEmpty())
        }
    }

    @Test fun `massage levels and off for both seats`() {
        for ((seat, name) in listOf("主驾" to "driver", "副驾" to "passenger")) {
            for (l in 1..3) assertEquals(listOf(Resolved("${name}_massage_lvl$l", l)), CommandTranslator.resolve("${seat}按摩${l}档"))
            assertEquals(listOf(Resolved("${name}_massage_off", 1)), CommandTranslator.resolve("${seat}按摩关闭"))
        }
    }

    @Test fun `massage modes map to 2 to 6 in a fixed order`() {
        val modes = listOf("脉冲" to "pulse", "肩部" to "shoulder", "拉伸" to "stretch", "腰部" to "waist", "波浪" to "wave")
        for ((seat, name) in listOf("主驾" to "driver", "副驾" to "passenger")) {
            modes.forEachIndexed { i, (zh, mode) ->
                assertEquals(listOf(Resolved("${name}_massage_$mode", i + 2)), CommandTranslator.resolve("${seat}按摩$zh"))
            }
        }
    }

    @Test fun `unknown massage level or mode resolves to nothing`() {
        for (bad in listOf("主驾按摩0档", "主驾按摩4档", "主驾按摩9档", "副驾按摩未知", "后排按摩1档", "主驾按摩", "按摩1档")) {
            assertTrue(bad, CommandTranslator.resolve(bad).isEmpty())
        }
    }

    @Test fun `the D+ prefix is stripped for the new strings too`() {
        assertEquals(listOf(Resolved("driver_massage_lvl2", 2)), CommandTranslator.resolve("迪加主驾按摩2档"))
    }

    @Test fun `passenger temperature is clamped to 16 to 33`() {
        assertEquals(listOf(Resolved("ac_temp_deputy", 24)), CommandTranslator.resolve("设置副驾温度24"))
        assertEquals(listOf(Resolved("ac_temp_deputy", 16)), CommandTranslator.resolve("设置副驾温度16"))
        assertEquals(listOf(Resolved("ac_temp_deputy", 33)), CommandTranslator.resolve("设置副驾温度33"))
        assertEquals(listOf(Resolved("ac_temp_deputy", 16)), CommandTranslator.resolve("设置副驾温度15"))
        assertEquals(listOf(Resolved("ac_temp_deputy", 16)), CommandTranslator.resolve("设置副驾温度0"))
        assertEquals(listOf(Resolved("ac_temp_deputy", 33)), CommandTranslator.resolve("设置副驾温度34"))
        assertEquals(listOf(Resolved("ac_temp_deputy", 33)), CommandTranslator.resolve("设置副驾温度99"))
    }

    @Test fun `passenger temperature rejects non numbers and does not touch the driver temperature`() {
        for (bad in listOf("设置副驾温度", "设置副驾温度abc", "设置副驾温度-5", "设置副驾温度24度", "设置副驾温度2 4")) {
            assertTrue(bad, CommandTranslator.resolve(bad).isEmpty())
        }
        assertEquals(listOf(Resolved("ac_temp_main", 22)), CommandTranslator.resolve("设置温度22"))
    }

    @Test fun `a passenger temperature too large for an Int does not crash`() {
        try {
            val r = CommandTranslator.resolve("设置副驾温度99999999999999")
            assertTrue(r.isEmpty() || r.single().value == 33)
        } catch (e: NumberFormatException) {
            throw AssertionError("overflowing digits must not throw", e)
        }
    }

    @Test fun `every resolved new action exists in the allowlist with its exact value allowed`() {
        val strings = buildList {
            for (seat in listOf("主驾", "副驾")) {
                for (l in 1..3) add("${seat}按摩${l}档")
                add("${seat}按摩关闭")
                for (m in listOf("脉冲", "肩部", "拉伸", "腰部", "波浪")) add("${seat}按摩$m")
            }
            for (l in 1..3) add("氛围灯亮度${l}档")
            add("设置副驾温度16"); add("设置副驾温度33")
        }
        for (s in strings) {
            val r = CommandTranslator.resolve(s).single()
            val e = allowlist.find(r.actionName)
            assertNotNull("$s -> ${r.actionName} missing in the allowlist", e)
            assertTrue("$s: ${r.value} outside ${e!!.valueMin}..${e.valueMax}", r.value in e.valueMin..e.valueMax)
            assertTrue("$s: value not allowed", WriteAllowlist.valuesAllowed(e.copy(valueMin = r.value, valueMax = r.value)))
        }
    }
}
