package com.rayxe.rayai.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RayModelResponseParserTest {
    @Test fun parsesAnOpenAppAction() {
        val output = RayModelResponseParser.parse(
            """<RAY_ACTION>{"action":"open_app","target":"YouTube"}</RAY_ACTION>"""
        )
        assertTrue(output is RayModelOutput.DeviceAction)
        assertEquals("เปิด YouTube", (output as RayModelOutput.DeviceAction).command)
    }

    @Test fun parsesTapAndTypeActions() {
        val tap = RayModelResponseParser.parse(
            """<RAY_ACTION>{"action":"tap_text","target":"ค้นหา"}</RAY_ACTION>"""
        )
        val type = RayModelResponseParser.parse(
            """<RAY_ACTION>{"action":"type_text","target":"สวัสดี"}</RAY_ACTION>"""
        )
        assertEquals("แตะ ค้นหา", (tap as RayModelOutput.DeviceAction).command)
        assertEquals("พิมพ์ สวัสดี", (type as RayModelOutput.DeviceAction).command)
        val namedField = RayModelResponseParser.parse(
            """<RAY_ACTION>{"action":"type_text","target":"เพลง","field":"ค้นหา"}</RAY_ACTION>"""
        )
        assertEquals("พิมพ์ เพลง ในช่อง ค้นหา", (namedField as RayModelOutput.DeviceAction).command)
    }

    @Test fun hidesModelThinkingFromVisibleText() {
        val output = RayModelResponseParser.parse("<think>internal</think>สวัสดี")
        assertEquals("สวัสดี", (output as RayModelOutput.Text).content)
    }

    @Test fun parsesLocalScreenOcrAndRegionSelectionActions() {
        val output = RayModelResponseParser.parse(
            """<RAY_ACTION>{"action":"capture_screen"}</RAY_ACTION>"""
        )
        assertEquals("อ่านภาพ", (output as RayModelOutput.DeviceAction).command)

        val region = RayModelResponseParser.parse(
            """<RAY_ACTION>{"action":"select_screen_region"}</RAY_ACTION>"""
        )
        assertEquals("เลือกบริเวณหน้าจอ", (region as RayModelOutput.DeviceAction).command)
    }

    @Test fun doesNotTurnUnsupportedActionsIntoDeviceCommands() {
        val output = RayModelResponseParser.parse(
            """<RAY_ACTION>{"action":"send_money","target":"account"}</RAY_ACTION>"""
        )
        assertTrue(output is RayModelOutput.Text)
    }

    @Test fun parsesAnOrderedMultiStepPlan() {
        val output = RayModelResponseParser.parse(
            """<RAY_PLAN>{"goal":"เปิดแอปและไปหน้าค้นหา","steps":[
                {"action":"open_app","target":"YouTube"},
                {"action":"tap_text","target":"ค้นหา"},
                {"action":"type_text","target":"เพลงที่ชอบ"}
            ]}</RAY_PLAN>"""
        )
        assertTrue(output is RayModelOutput.TaskPlan)
        val plan = output as RayModelOutput.TaskPlan
        assertEquals(3, plan.commands.size)
        assertEquals("เปิด YouTube", plan.commands[0])
        assertEquals("แตะ ค้นหา", plan.commands[1])
        assertEquals("พิมพ์ เพลงที่ชอบ", plan.commands[2])
    }

    @Test fun rejectsAPlanIfAnyStepIsNotAllowlisted() {
        val output = RayModelResponseParser.parse(
            """<RAY_PLAN>{"goal":"test","steps":[
                {"action":"open_app","target":"YouTube"},
                {"action":"delete_files","target":"all"}
            ]}</RAY_PLAN>"""
        )
        assertTrue(output is RayModelOutput.Text)
    }

    @Test fun parsesAgentCompletionMessage() {
        val output = RayModelResponseParser.parse("<RAY_DONE>ฉันทำงานนี้เสร็จแล้ว</RAY_DONE>")
        assertEquals(RayModelOutput.AgentDone("ฉันทำงานนี้เสร็จแล้ว"), output)
    }

    @Test fun rejectsPlansLongerThanSixSteps() {
        val steps = (1..7).joinToString(",") { """{"action":"back"}""" }
        val output = RayModelResponseParser.parse(
            """<RAY_PLAN>{"goal":"too long","steps":[$steps]}</RAY_PLAN>"""
        )
        assertTrue(output is RayModelOutput.Text)
    }
}
