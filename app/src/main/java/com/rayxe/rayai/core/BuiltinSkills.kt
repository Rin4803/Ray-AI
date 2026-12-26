package com.rayxe.rayai.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BuiltinSkills {
    fun createRegistry(): SkillRegistry = SkillRegistry(
        listOf(GreetingSkill, HelpSkill, CurrentTimeSkill, MemoryCountSkill, FreshInformationSkill)
    )

    private object GreetingSkill : RaySkill {
        override val id = "greeting"
        override val title = "Greeting"
        override val description = "Responds to a greeting without network access."
        override fun canHandle(input: String): Boolean {
            val value = input.trim().lowercase(Locale.ROOT).trimEnd('.', '!', '?', '。', '！', '？')
            return value in setOf("สวัสดี", "หวัดดี", "ดี", "ดีครับ", "ดีค่ะ", "ว่าไง", "ไง", "โย่", "โย", "hello", "hi", "hey") ||
                value.startsWith("สวัสดี") || value.startsWith("หวัดดี") ||
                value.startsWith("hello ") || value.startsWith("hey ")
        }
        override fun execute(input: String, context: SkillContext) =
            SkillResponse.Handled("ว่าไง ฉันคือ RAY AI พร้อมช่วยงานที่รองรับอยู่ในเครื่อง")
    }

    private object HelpSkill : RaySkill {
        override val id = "help"
        override val title = "Capabilities"
        override val description = "Explains the capabilities currently available in this build."
        override fun canHandle(input: String): Boolean {
            val value = input.lowercase(Locale.ROOT)
            return listOf(
                "ทำอะไรได้บ้าง", "ทำอะไรได้", "คุณทำอะไรได้", "เอ็งทำอะไรได้",
                "ช่วยอะไรได้", "ช่วยฉันได้", "ความสามารถ"
            ).any { value.contains(it) }
        }
        override fun execute(input: String, context: SkillContext) =
            SkillResponse.Handled(
                "ตอนนี้ RAY สนทนาออฟไลน์ด้วยโมเดลที่ติดตั้ง เก็บประวัติแชตและความจำไว้ในเครื่อง รับเสียงต่อเนื่องเมื่อเปิดใช้ อ่านคำตอบออกเสียง และควบคุมแอปได้เมื่อเปิดสิทธิ์ Accessibility เช่น เปิดแอป อ่านข้อความที่ Android เปิดเผย และแตะหรือพิมพ์โดยมีการยืนยันก่อน บางแอปอาจไม่เปิดเผยปุ่มหรือช่องกรอกข้อมูลให้ควบคุมได้ ส่วนการค้นเว็บ/ข่าวสดและคำปลุก Hey RAY ยังไม่เปิดใช้"
            )
    }

    private object CurrentTimeSkill : RaySkill {
        override val id = "local-time"
        override val title = "Device time"
        override val description = "Reads the device's current local time."
        override fun canHandle(input: String): Boolean {
            val value = input.lowercase(Locale.ROOT)
            return listOf("กี่โมง", "เวลาอะไร", "เวลาตอนนี้").any { value.contains(it) }
        }
        override fun execute(input: String, context: SkillContext): SkillResponse {
            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            return SkillResponse.Handled("เวลาบนอุปกรณ์ตอนนี้คือ $time")
        }
    }

    private object MemoryCountSkill : RaySkill {
        override val id = "memory-count"
        override val title = "Memory status"
        override val description = "Reports the number of local memories."
        override fun canHandle(input: String): Boolean {
            val value = input.lowercase(Locale.ROOT)
            return listOf("ความจำ", "จำอะไรไว้", "จำได้ไหม").any { value.contains(it) }
        }
        override fun execute(input: String, context: SkillContext) =
            SkillResponse.Handled("มีรายการความจำที่บันทึกไว้ ${context.savedMemoryCount} รายการ เปิดหน้า Memory เพื่อดู เพิ่ม หรือลบข้อมูลได้")
    }

    private object FreshInformationSkill : RaySkill {
        override val id = "fresh-information"
        override val title = "Fresh information"
        override val description = "Explains that online search is not implemented in this offline build."
        override val requiresNetwork = true
        override fun canHandle(input: String): Boolean {
            val value = input.lowercase(Locale.ROOT)
            return listOf("อินเทอร์เน็ต", "ข่าวล่าสุด", "ค้นหาเว็บ", "ข่าววันนี้").any { value.contains(it) }
        }
        override fun execute(input: String, context: SkillContext) =
            SkillResponse.Handled("ความสามารถค้นเว็บและข่าวสดยังไม่ได้เปิดใช้ รุ่นนี้ไม่มีการดึงข้อมูลออนไลน์ จึงไม่ควรเดาข้อมูลปัจจุบัน")
    }
}
