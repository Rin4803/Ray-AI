package com.rayxe.rayai.core

import org.junit.Assert.assertTrue
import org.junit.Test

class SkillRegistryTest {
    @Test fun dispatchesMatchingSkill() {
        val response = BuiltinSkills.createRegistry().dispatch("สวัสดี", SkillContext(0))
        assertTrue(response is SkillResponse.Handled)
        assertTrue((response as SkillResponse.Handled).message.contains("RAY AI"))
    }

    @Test fun colloquialGreetingDoesNotNeedTheLanguageModel() {
        val registry = BuiltinSkills.createRegistry()
        assertTrue(registry.dispatch("โย่", SkillContext(0)) is SkillResponse.Handled)
        assertTrue(registry.dispatch("ไง", SkillContext(0)) is SkillResponse.Handled)
    }

    @Test fun colloquialCapabilityQuestionDoesNotNeedTheLanguageModel() {
        val response = BuiltinSkills.createRegistry().dispatch("เอ็งทำอะไรได้บ้าง", SkillContext(0))
        assertTrue(response is SkillResponse.Handled)
        assertTrue((response as SkillResponse.Handled).message.contains("สนทนาออฟไลน์"))
    }

    @Test fun memorySkillUsesSuppliedCount() {
        val response = BuiltinSkills.createRegistry().dispatch("มีความจำกี่รายการ", SkillContext(7))
        assertTrue((response as SkillResponse.Handled).message.contains("7"))
    }

    @Test fun currentInformationIsClearlyUnavailableOffline() {
        val response = BuiltinSkills.createRegistry().dispatch("ข่าวล่าสุดวันนี้", SkillContext(0))
        assertTrue((response as SkillResponse.Handled).message.contains("ยังไม่ได้เปิดใช้"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun duplicateIdsAreRejected() {
        val skill = object : RaySkill {
            override val id = "same"
            override val title = "test"
            override val description = "test"
            override fun canHandle(input: String) = false
            override fun execute(input: String, context: SkillContext) = SkillResponse.Handled("ok")
        }
        SkillRegistry(listOf(skill, skill))
    }
}
