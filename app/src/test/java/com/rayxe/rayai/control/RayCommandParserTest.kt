package com.rayxe.rayai.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RayCommandParserTest {
    @Test fun understandsSeveralThaiOpenVerbs() {
        val phrases = listOf("เปิด YouTube", "เข้า YouTube", "เข้าไป YouTube", "ไปที่ YouTube", "เปลี่ยนไป YouTube", "สลับเข้า YouTube", "เปิด YouTube ให้หน่อย")
        phrases.forEach { phrase ->
            assertEquals(RayDeviceCommand.OpenApp("YouTube"), RayCommandParser.parse(phrase))
        }
    }

    @Test fun understandsExitAndNavigationVerbs() {
        assertEquals(RayDeviceCommand.Home, RayCommandParser.parse("ออกจากเกม"))
        assertEquals(RayDeviceCommand.Home, RayCommandParser.parse("ปิดแอป"))
        assertEquals(RayDeviceCommand.Back, RayCommandParser.parse("ย้อนกลับ"))
    }

    @Test fun understandsTapAndType() {
        assertEquals(RayDeviceCommand.Tap("ค้นหา"), RayCommandParser.parse("แตะ ค้นหา"))
        assertEquals(RayDeviceCommand.Type("สวัสดี"), RayCommandParser.parse("พิมพ์ สวัสดี"))
    }

    @Test fun screenMonitoringHasSeparateOnAndOffCommands() {
        assertEquals(RayDeviceCommand.StartScreenMonitoring, RayCommandParser.parse("อ่านหน้าจอตลอด"))
        assertEquals(RayDeviceCommand.StopScreenMonitoring, RayCommandParser.parse("หยุดอ่านหน้าจอ"))
        assertTrue(RayCommandParser.parse("คำถามทั่วไป") == null)
    }
}
