package com.rayxe.rayai.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RayCommandParserTest {
    @Test fun understandsSeveralThaiOpenVerbs() {
        val phrases = listOf(
            "เปิด YouTube", "เข้า YouTube", "เข้าไป YouTube",
            "ไปที่ YouTube", "เปลี่ยนไป YouTube", "สลับเข้า YouTube",
            "เปิด YouTube ให้หน่อย", "เปิดYouTube", "เรียก YouTube",
            "ช่วยเปิด YouTube", "เปลี่ยนไปยัง YouTube", "กลับไปที่ YouTube"
        )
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
        assertEquals(RayDeviceCommand.TapSelectedRegion, RayCommandParser.parse("แตะตรงที่เลือก"))
        assertEquals(RayDeviceCommand.TapSelectedRegion, RayCommandParser.parse("tap selected region"))
        assertEquals(RayDeviceCommand.Type("สวัสดี"), RayCommandParser.parse("พิมพ์ สวัสดี"))
        assertEquals(RayDeviceCommand.Type("เพลงที่ชอบ", "ค้นหา"), RayCommandParser.parse("พิมพ์เพลงที่ชอบในช่องค้นหา"))
        assertEquals(RayDeviceCommand.Type("เพลงที่ชอบ", "ค้นหา"), RayCommandParser.parse("พิมพ์ เพลงที่ชอบ ในช่อง ค้นหา"))
        assertEquals(RayDeviceCommand.Type("hello world", "search"), RayCommandParser.parse("type hello world in search"))
    }

    @Test fun screenMonitoringHasSeparateOnAndOffCommands() {
        assertEquals(RayDeviceCommand.StartScreenMonitoring, RayCommandParser.parse("อ่านหน้าจอตลอด"))
        assertEquals(RayDeviceCommand.StopScreenMonitoring, RayCommandParser.parse("หยุดอ่านหน้าจอ"))
        assertNull(RayCommandParser.parse("คำถามทั่วไป"))
    }

    @Test fun screenImageFeaturesHaveDistinctCommands() {
        assertEquals(RayDeviceCommand.CaptureScreen, RayCommandParser.parse("อ่านภาพ"))
        assertEquals(RayDeviceCommand.SelectScreenRegion, RayCommandParser.parse("เลือกบริเวณ"))
        assertEquals(RayDeviceCommand.SelectScreenRegion, RayCommandParser.parse("วงส่วนนี้"))
    }

    @Test fun recognizesTikTokRequestsInThaiAndEnglish() {
        assertEquals(RayDeviceCommand.OpenApp("TikTok"), RayCommandParser.parse("เปิด TikTok"))
        assertEquals(RayDeviceCommand.OpenApp("TikTok"), RayCommandParser.parse("เปิดTikTok"))
        assertEquals(RayDeviceCommand.OpenApp("TikTok"), RayCommandParser.parse("สั่งให้เปิดแอปTikTok"))
        assertEquals(RayDeviceCommand.OpenApp("ติ๊กต็อก"), RayCommandParser.parse("เข้า ติ๊กต็อก"))
        assertEquals(RayDeviceCommand.OpenApp("ติ๊กต๊อก"), RayCommandParser.parse("เปิด ติ๊กต๊อก ให้หน่อย"))
    }

    @Test fun recognizesMoreAppOpenVerbs() {
        assertEquals(RayDeviceCommand.OpenApp("Instagram"), RayCommandParser.parse("เปลี่ยนเข้า Instagram"))
        assertEquals(RayDeviceCommand.OpenApp("Roblox"), RayCommandParser.parse("สลับเข้า Roblox"))
        assertEquals(RayDeviceCommand.OpenApp("Free Fire"), RayCommandParser.parse("ไปที่ Free Fire"))
    }

    @Test fun compoundRequestsAreSentToTheAiPlanner() {
        assertNull(RayCommandParser.parse("เปิด YouTube แล้วค้นหาเพลง"))
        assertNull(RayCommandParser.parse("เปิดเกม จากนั้นเข้าแมพที่ต้องการ"))
        assertNull(RayCommandParser.parse("เปิด Instagram และเขียนข้อความ"))
    }
}
