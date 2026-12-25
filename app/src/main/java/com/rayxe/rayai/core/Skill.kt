package com.rayxe.rayai.core

data class SkillContext(val savedMemoryCount: Int)

sealed interface SkillResponse {
    data class Handled(val message: String) : SkillResponse
}

interface RaySkill {
    val id: String
    val title: String
    val description: String
    val requiresNetwork: Boolean get() = false
    val requiresConfirmation: Boolean get() = false
    fun canHandle(input: String): Boolean
    fun execute(input: String, context: SkillContext): SkillResponse
}

class SkillRegistry(skills: List<RaySkill>) {
    private val registeredSkills = skills.toList()

    init {
        require(registeredSkills.map { it.id }.distinct().size == registeredSkills.size) {
            "Skill IDs must be unique"
        }
    }

    fun dispatch(input: String, context: SkillContext): SkillResponse? {
        val skill = registeredSkills.firstOrNull { it.canHandle(input) } ?: return null
        return skill.execute(input, context)
    }

    fun descriptors(): List<SkillDescriptor> = registeredSkills.map {
        SkillDescriptor(it.id, it.title, it.description, it.requiresNetwork, it.requiresConfirmation)
    }
}

data class SkillDescriptor(
    val id: String,
    val title: String,
    val description: String,
    val requiresNetwork: Boolean,
    val requiresConfirmation: Boolean
)
