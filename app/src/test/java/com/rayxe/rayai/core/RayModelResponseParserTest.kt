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
    }

    @Test fun hidesModelThinkingFromVisibleText() {
        val output = RayModelResponseParser.parse("<think>internal</think>สวัสดี")
        assertEquals("สวัสดี", (output as RayModelOutput.Text).content)
    }

    @Test fun doesNotTurnUnsupportedActionsIntoDeviceCommands() {
        val output = RayModelResponseParser.parse(
            """<RAY_ACTION>{"action":"send_message","target":"hello"}</RAY_ACTION>"""
        )
        assertTrue(output is RayModelOutput.Text)
    }
}
