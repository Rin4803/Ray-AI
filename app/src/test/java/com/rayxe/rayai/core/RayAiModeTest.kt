package com.rayxe.rayai.core

import org.junit.Assert.assertEquals
import org.junit.Test

class RayAiModeTest {
    @Test
    fun unknownOrMissingStoredModeFallsBackToLocalOnly() {
        assertEquals(RayAiMode.LOCAL_ONLY, RayAiMode.fromStored(null))
        assertEquals(RayAiMode.LOCAL_ONLY, RayAiMode.fromStored("not-a-provider"))
    }

    @Test
    fun everySupportedModeCanBeRestored() {
        RayAiMode.entries.forEach { mode ->
            assertEquals(mode, RayAiMode.fromStored(mode.name))
        }
    }

    @Test
    fun remoteContextSharingIsDisabledByDefault() {
        val settings = RayRemoteSettings()
        assertEquals(RayAiMode.LOCAL_ONLY, settings.mode)
        assertEquals(false, settings.shareScreenContext)
        assertEquals(false, settings.shareMemories)
        assertEquals(false, settings.shareConversationHistory)
    }

    @Test
    fun defaultProviderModelIdsMatchPublishedApiModels() {
        assertEquals("gpt-6-luna", RayRemoteSettings.DEFAULT_OPENAI_MODEL)
        assertEquals("claude-sonnet-5-5", RayRemoteSettings.DEFAULT_ANTHROPIC_MODEL)
    }

    @Test
    fun softwareTasksUseTheSoftwareSpecialistRoute() {
        assertEquals(true, RayTaskRouter.isSoftwareDevelopment("ช่วยแก้บั๊ก Kotlin ใน Android app"))
        assertEquals(true, RayTaskRouter.isSoftwareDevelopment("Please debug this Python function"))
        assertEquals(false, RayTaskRouter.isSoftwareDevelopment("ช่วยสรุปประวัติศาสตร์ให้หน่อย"))
    }
}
