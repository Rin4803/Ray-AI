package com.rayxe.rayai.core

/** Routes requests to registered local skills, with an honest offline fallback. */
class AssistantEngine(
    private val skills: SkillRegistry = BuiltinSkills.createRegistry()
) {
    fun reply(input: String, savedMemoryCount: Int = 0): String {
        if (input.isBlank()) return "พิมพ์ข้อความหรือกดปุ่มไมโครโฟนเพื่อเริ่มต้น"
        return when (val result = skills.dispatch(input, SkillContext(savedMemoryCount))) {
            is SkillResponse.Handled -> result.message
            null -> "ได้รับข้อความแล้ว แต่สมองออฟไลน์รุ่นเริ่มต้นยังตอบคำถามทั่วไปได้จำกัด ฉันจะไม่แต่งข้อมูลที่ไม่รู้ หากต้องการคำตอบที่กว้างขึ้นต้องเพิ่มโมเดล AI หรือ Skill ที่ผ่านการทดสอบ"
        }
    }
}
