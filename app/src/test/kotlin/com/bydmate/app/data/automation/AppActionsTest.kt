package com.bydmate.app.data.automation

import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.voice.CommandExpr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AppActionsTest {

    private val ids = listOf(
        "sentry_on", "sentry_off", "screen_on", "screen_off", "split_toggle", "split_close",
        "hotspot_on", "hotspot_off", "cluster_on", "cluster_off", "go_home", "go_back",
    )

    private fun dictionary(code: String): String =
        AppActionsTest::class.java.classLoader!!.getResourceAsStream("voice/${code}_commands.txt")!!
            .bufferedReader(Charsets.UTF_8).use { it.readText() }

    private fun usedIds(code: String): Set<String> =
        Regex("""ACTION\s+(\S+)""").findAll(dictionary(code)).map { it.groupValues[1] }.toSet()

    @Test fun `every id a dictionary uses builds an action`() {
        for (code in listOf("pl", "uk")) {
            val used = usedIds(code)
            assertTrue("$code uses no ACTION", used.isNotEmpty())
            for (id in used) assertNotNull("$code: $id", AppActions.voice(id))
        }
    }

    @Test fun `both languages offer every action the builder knows`() {
        for (code in listOf("pl", "uk")) assertEquals(code, ids.toSet(), usedIds(code))
    }

    @Test fun `voice ids build exactly what the agent builders build`() {
        assertEquals(AppActions.sentry(true), AppActions.voice("sentry_on"))
        assertEquals(AppActions.sentry(false), AppActions.voice("sentry_off"))
        assertEquals(AppActions.screen(true), AppActions.voice("screen_on"))
        assertEquals(AppActions.screen(false), AppActions.voice("screen_off"))
        assertEquals(AppActions.hotspot(true), AppActions.voice("hotspot_on"))
        assertEquals(AppActions.hotspot(false), AppActions.voice("hotspot_off"))
        assertEquals(AppActions.clusterProjection(true), AppActions.voice("cluster_on"))
        assertEquals(AppActions.clusterProjection(false), AppActions.voice("cluster_off"))
        assertEquals(AppActions.splitScreenToggle(), AppActions.voice("split_toggle"))
        assertEquals(AppActions.splitScreenClose(), AppActions.voice("split_close"))
        assertEquals(AppActions.goHome(), AppActions.voice("go_home"))
        assertEquals(AppActions.goBack(), AppActions.voice("go_back"))
    }

    @Test fun `on and off differ in payload, never in kind`() {
        for (name in listOf("sentry", "screen", "hotspot")) {
            val on = AppActions.voice("${name}_on")!!
            val off = AppActions.voice("${name}_off")!!
            assertEquals(on.kind, off.kind)
            assertEquals("1", on.payload)
            assertEquals("0", off.payload)
        }
        assertEquals("1", AppActions.voice("cluster_on")!!.payload)
        assertEquals("0", AppActions.voice("cluster_off")!!.payload)
    }

    @Test fun `app level actions carry no vehicle command and no payload`() {
        for (id in listOf("split_toggle", "split_close", "go_home", "go_back")) {
            val a: ActionDef = AppActions.voice(id)!!
            assertEquals(id, "", a.command)
            assertNull(id, a.payload)
        }
    }

    @Test fun `unknown, empty and differently cased ids build nothing`() {
        for (id in listOf("", "sentry", "SENTRY_ON", "sentry_on ", "high_beam", "split_open", "go_home2")) {
            assertNull("\"$id\"", AppActions.voice(id))
        }
    }

    @Test fun `an unknown action id in a dictionary is a load error`() {
        for (bad in listOf("ACTION nope", "ACTION ", "ACTION sentry_on_off")) {
            try {
                CommandExpr.parse(bad)
                fail("\"$bad\" must not parse")
            } catch (_: IllegalArgumentException) {
            }
        }
    }
}
