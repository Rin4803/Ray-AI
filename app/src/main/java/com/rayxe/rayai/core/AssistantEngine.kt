package com.rayxe.rayai.core

/** Routes requests to registered local skills, with an honest offline fallback. */
class AssistantEngine(
    private val skills: SkillRegistry = BuiltinSkills.createRegistry()
) {
    fun reply(input: String, savedMemoryCount: Int = 0): String {
        if (input.isBlank()) return "พิมพ์ข้อความหรือกดปุ่มไมโครโฟนเพื่อเริ่มต้น"
        return when (val result = skills.dispatch(input, SkillContext(savedMemoryCount))) {
            is SkillResponse.Handled -> result.message
            null -> "รับข้อความแล้ว แต่ยังไม่มีโมเดลภาษาในเครื่องพร้อมตอบคำถามทั่วไป ไปที่ Settings แล้วติดตั้งและโหลดสมอง AI ก่อน จากนั้นลองส่งคำถามอีกครั้ง"
        }
    }
}
