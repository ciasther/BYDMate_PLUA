package com.bydmate.app.voice

import com.bydmate.app.data.automation.AppActions
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.remote.diParsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What "cofnij" brings back, read from the car just before the command. */
class VoiceUndoTest {

    private fun cmd(vararg commands: String) = ParseResult.Command(commands.toList())

    private fun assertUndo(expected: String?, command: String, before: DiParsData) =
        assertEquals(command, expected?.let { cmd(it) }, VoiceUndo.inverse(cmd(command), before))

    // --- climate ---

    @Test fun `the temperature goes back to the one read before`() {
        assertUndo("设置温度20", "设置温度25", diParsData(acTemp = 20))
        assertEquals(cmd("设置温度20"), VoiceUndo.inverse(ParseResult.RelativeTemp(2), diParsData(acTemp = 20)))
        assertUndo("设置温度16", "设置温度25", diParsData(acTemp = 16))
        assertUndo("设置温度33", "设置温度25", diParsData(acTemp = 33))
        for (bad in listOf(null, 0, 15, 34)) {
            assertUndo(null, "设置温度25", diParsData(acTemp = bad))
            assertNull(VoiceUndo.inverse(ParseResult.RelativeTemp(1), diParsData(acTemp = bad)))
        }
    }

    @Test fun `the fan goes back to its level, out of the automatic mode back into it`() {
        assertUndo("风量3", "风量7", diParsData(fanLevel = 3).copy(acCtrlMode = 1))
        assertUndo("空调自动", "风量7", diParsData(fanLevel = 3).copy(acCtrlMode = 0))
        assertEquals(cmd("风量3"), VoiceUndo.inverse(ParseResult.Step(StepTarget.FAN, 1), diParsData(fanLevel = 3)))
        for (bad in listOf(null, 0, 8)) assertUndo(null, "风量7", diParsData(fanLevel = bad))
    }

    @Test fun `the climate switches go back`() {
        assertUndo("关闭空调", "自动空调", diParsData(acStatus = 0))
        assertUndo("自动空调", "关闭空调", diParsData(acStatus = 1))
        assertUndo(null, "关闭空调", diParsData())
        assertUndo("外循环", "内循环", diParsData(acCirc = 0))
        assertUndo("内循环", "外循环", diParsData(acCirc = 1))
        assertUndo("关闭吹前挡", "吹前挡", diParsData().copy(acDefrostFront = 0))
        assertUndo("吹面", "吹脚", diParsData().copy(acWindMode = 1, acCtrlMode = 1))
        assertUndo("除霜", "吹脚", diParsData().copy(acWindMode = 5, acCtrlMode = 1))
        assertUndo(null, "吹脚", diParsData().copy(acWindMode = 6, acCtrlMode = 1))
        assertUndo("关闭空调", "打开空调通风", diParsData(acStatus = 0))
        assertUndo(null, "打开空调通风", diParsData(acStatus = 1))
    }

    // --- seats, windows, roof ---

    @Test fun `a front seat goes back to its level or off`() {
        assertUndo("主驾座椅加热2档", "主驾座椅加热关闭", diParsData().copy(seatHeatDriver = 2))
        assertUndo("副驾座椅通风关闭", "副驾座椅通风3档", diParsData().copy(seatVentPassenger = 0))
        assertEquals(cmd("副驾座椅加热1档"), VoiceUndo.inverse(ParseResult.Step(StepTarget.SEAT_HEAT_PASSENGER, 1), diParsData().copy(seatHeatPassenger = 1)))
        for (bad in listOf(null, 6, -1)) assertUndo(null, "主驾座椅加热2档", diParsData().copy(seatHeatDriver = bad))
    }

    @Test fun `a window goes back to where it stood, the reading noise aside`() {
        for ((read, back) in mapOf(0 to 0, 2 to 0, 3 to 3, 40 to 40, 97 to 97, 98 to 100, 100 to 100)) {
            assertUndo("主驾打开$back", "主驾打开50", diParsData(windowFL = read))
        }
        for (bad in listOf(null, -1, 101)) assertUndo(null, "主驾打开0", diParsData(windowFL = bad))
    }

    @Test fun `a command for all windows brings back each door or nothing`() {
        val before = diParsData(windowFL = 0, windowFR = 100, windowRL = 30, windowRR = 0)
        assertEquals(cmd("主驾打开0", "副驾打开100", "后左打开30", "后右打开0"), VoiceUndo.inverse(cmd("车窗全开"), before))
        assertEquals(cmd("后左打开30", "后右打开0"), VoiceUndo.inverse(cmd("后排车窗关闭"), before))
        assertNull(VoiceUndo.inverse(cmd("车窗全开"), before.copy(windowRR = null)))
    }

    @Test fun `the roof goes back only to a position it can be sent to`() {
        for ((read, back) in mapOf(0 to "天窗打开0", 7 to "天窗通风", 50 to "天窗打开50", 100 to "天窗打开100")) {
            assertUndo(back, "天窗打开100", diParsData(sunroof = read))
        }
        for (bad in listOf(null, 20, 60)) assertUndo(null, "天窗打开100", diParsData(sunroof = bad))
    }

    // --- lights, road modes, sound ---

    @Test fun `daytime lights and hazards go back`() {
        assertUndo("打开日行灯", "关闭日行灯", diParsData(drl = 1))
        assertUndo("关闭日行灯", "打开日行灯", diParsData(drl = 2))
        assertUndo("双闪关闭", "双闪打开", diParsData(turnSignal = 1))
        assertUndo("双闪打开", "双闪关闭", diParsData(turnSignal = 6))
        assertUndo(null, "双闪打开", diParsData(turnSignal = 0))
    }

    @Test fun `a road mode goes back to a road mode`() {
        for ((target, back) in mapOf(1 to "普通模式", 2 to "ECO模式", 3 to "运动模式")) {
            assertUndo(back, "运动模式", diParsData().copy(driveModeTarget = target))
        }
        assertUndo(null, "运动模式", diParsData().copy(driveModeTarget = 4))
        assertUndo(null, "运动模式", diParsData())
    }

    @Test fun `the volume goes back to the level heard before, never by a step`() {
        for (payload in listOf("+3", "-1", "10", "50%")) {
            assertEquals(payload, ParseResult.Volume("38"), VoiceUndo.inverse(ParseResult.Volume(payload), null, volume = 38))
            assertNull("$payload without a level", VoiceUndo.inverse(ParseResult.Volume(payload), null, volume = null))
        }
    }

    @Test fun `the sound is switched back only when the command really switched it`() {
        fun back(payload: String, volume: Int?) = VoiceUndo.inverse(ParseResult.Volume(payload), null, volume)
        for (heard in listOf(1, 10, null)) assertEquals("mute at $heard", ParseResult.Volume("unmute"), back("mute", heard))
        assertNull("it was silent already", back("mute", 0))
        assertEquals(ParseResult.Volume("mute"), back("unmute", 0))
        for (heard in listOf(1, 10, null)) assertNull("unmute at $heard", back("unmute", heard))
    }

    @Test fun `the next track goes back to the previous one, a pause does not`() {
        assertEquals(ParseResult.Media("prev"), VoiceUndo.inverse(ParseResult.Media("next"), null))
        assertNull(VoiceUndo.inverse(ParseResult.Media("pause"), null))
    }

    // --- a route ---

    @Test fun `a route that was started is taken back by closing the navigation, also without a reading`() {
        for (before in listOf(null, diParsData(speed = 50))) {
            for (route in listOf(ParseResult.Navigate("home"), ParseResult.Place("działka"), ParseResult.NavigateSearch("kraków", go = true))) {
                assertEquals("$route", ParseResult.CloseNavigator, VoiceUndo.inverse(route, before))
            }
        }
    }

    @Test fun `a route only shown and an opened navigation stay`() {
        for (r in listOf(
            ParseResult.Navigate("home", go = false), ParseResult.Place("działka", go = false),
            ParseResult.NavigateSearch("kraków", go = false), ParseResult.OpenNavigator, ParseResult.CloseNavigator,
        )) assertNull("$r", VoiceUndo.inverse(r, diParsData()))
    }

    @Test fun `a route and the windows go back together, the windows first`() {
        val both = ParseResult.Sequence(listOf(ParseResult.Navigate("home"), cmd("主驾打开0")))
        assertEquals(
            ParseResult.Sequence(listOf(cmd("主驾打开40"), ParseResult.CloseNavigator)),
            VoiceUndo.inverse(both, diParsData(windowFL = 40)),
        )
        assertNull("all or none", VoiceUndo.inverse(both, null))
    }

    // --- several at once ---

    @Test fun `several commands go back in the reverse order, all or none`() {
        val before = diParsData(windowFL = 0, acStatus = 0)
        assertEquals(cmd("关闭空调", "主驾打开0"), VoiceUndo.inverse(cmd("主驾打开100", "自动空调"), before))
        assertNull(VoiceUndo.inverse(cmd("主驾打开100", "车门上锁"), before))
    }

    @Test fun `a sequence skips its questions and keeps results of other kinds apart`() {
        val before = diParsData(windowFL = 0)
        val r = ParseResult.Sequence(listOf(cmd("主驾打开100"), ParseResult.Ask(VehicleQuestion.SOC), ParseResult.Volume("+1")))
        assertEquals(ParseResult.Sequence(listOf(ParseResult.Volume("20"), cmd("主驾打开0"))), VoiceUndo.inverse(r, before, volume = 20))
        assertNull(VoiceUndo.inverse(ParseResult.Sequence(listOf(ParseResult.Ask(VehicleQuestion.SOC))), before))
        assertNull(VoiceUndo.inverse(ParseResult.Sequence(listOf(cmd("主驾打开100"), ParseResult.Music)), before))
    }

    // --- never ---

    @Test fun `locks, trunks, terrain modes, the spoiler and rear seats are never undone`() {
        val full = diParsData(lockFL = 2, trunk = 2, windowFL = 0, acStatus = 1, acTemp = 22).copy(driveModeTarget = 1)
        for (command in listOf(
            "车门解锁", "车门上锁", "开后备箱", "关后备箱", "前备箱打开", "前备箱关闭", "雪地模式", "沙地模式", "泥地模式",
            "山地模式", "岩石模式", "智能模式", "打开尾翼", "关闭尾翼", "后左座椅加热1档", "方向盘加热",
        )) assertUndo(null, command, full)
        assertNull(VoiceUndo.inverse(ParseResult.AppAction(AppActions.sentry(false)), full))
        assertNull(VoiceUndo.inverse(ParseResult.Step(StepTarget.WHEEL_HEAT, 1), full))
    }

    @Test fun `without a reading taken before nothing in the car is undone`() {
        for (r in listOf(cmd("主驾打开100"), ParseResult.RelativeTemp(1), ParseResult.Step(StepTarget.FAN, 1), cmd())) {
            assertNull("$r", VoiceUndo.inverse(r, null))
        }
    }
}
