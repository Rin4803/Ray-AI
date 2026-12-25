package com.rayxe.rayai.core

import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantEngineTest {
    private val engine = AssistantEngine()

    @Test fun greetingGetsWelcomeResponse() {
        assertTrue(engine.reply("สวัสดี").contains("RAY AI"))
    }

    @Test fun emptyInputPromptsUser() {
        assertTrue(engine.reply("   ").isNotBlank())
    }

    @Test fun currentNewsIsNotInventedOffline() {
        assertTrue(engine.reply("ขอข่าวล่าสุดวันนี้").contains("ยังไม่ได้เปิดใช้"))
    }
}
