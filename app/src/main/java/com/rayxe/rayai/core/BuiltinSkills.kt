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
            val value = input.lowercase(Locale.ROOT)
            return listOf("สวัสดี", "หวัดดี", "hello", "hi").any { value.contains(it) }
        }
        override fun execute(input: String, context: SkillContext) =
            SkillResponse.Handled("สวัสดี ฉันคือ RAY AI ตอนนี้ทำงานด้วยระบบพื้นฐานบนอุปกรณ์ สามารถคุยและบันทึกความจำในเครื่องได้")
    }

    private object HelpSkill : RaySkill {
        override val id = "help"
        override val title = "Capabilities"
        override val description = "Explains the capabilities currently available in this build."
        override fun canHandle(input: String): Boolean {
            val value = input.lowercase(Locale.ROOT)
            return listOf("คุณทำอะไรได้", "ช่วยอะไรได้", "ความสามารถ").any { value.contains(it) }
        }
        override fun execute(input: String, context: SkillContext) =
            SkillResponse.Handled("ตอนนี้ฉันช่วยสนทนาแบบออฟไลน์ จัดเก็บประวัติแชตและความจำในเครื่อง รับเสียงเมื่อคุณกดไมโครโฟน และอ่านคำตอบออกเสียงได้ ความสามารถออนไลน์และการควบคุมแอปยังอยู่ในแผนพัฒนา")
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
