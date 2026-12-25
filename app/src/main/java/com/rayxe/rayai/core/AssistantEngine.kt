package com.rayxe.rayai.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small offline fallback. This class is not a trained large language model. */
class AssistantEngine {
    fun reply(input: String, savedMemoryCount: Int = 0): String {
        val message = input.trim()
        if (message.isBlank()) return "พิมพ์ข้อความหรือกดปุ่มไมโครโฟนเพื่อเริ่มต้น"
        val normalized = message.lowercase(Locale.ROOT)
        return when {
            containsAny(normalized, "สวัสดี", "hello", "hi", "หวัดดี") ->
                "สวัสดี ฉันคือ RAY AI ตอนนี้ทำงานด้วยระบบพื้นฐานบนอุปกรณ์ สามารถคุยและบันทึกความจำในเครื่องได้"
            containsAny(normalized, "คุณทำอะไรได้", "ช่วยอะไรได้", "ความสามารถ") ->
                "ตอนนี้ฉันช่วยสนทนาแบบออฟไลน์ จัดเก็บประวัติแชตและความจำในเครื่อง รับเสียงเมื่อคุณกดไมโครโฟน และอ่านคำตอบออกเสียงได้ ความสามารถออนไลน์และการควบคุมแอปยังอยู่ในแผนพัฒนา"
            containsAny(normalized, "กี่โมง", "เวลาอะไร", "เวลาตอนนี้") -> {
                val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                "เวลาบนอุปกรณ์ตอนนี้คือ $time"
            }
            containsAny(normalized, "ความจำ", "จำอะไรไว้", "จำได้ไหม") ->
                "มีรายการความจำที่บันทึกไว้ $savedMemoryCount รายการ เปิดหน้า Memory เพื่อดู เพิ่ม หรือลบข้อมูลได้"
            containsAny(normalized, "โปรเจ็กต์", "ray ai", "โครงการ") ->
                "เป้าหมายของ RAY AI คือผู้ช่วยแบบ local-first ที่ขยายความสามารถผ่าน Skills ได้ เราจะพัฒนาทีละส่วนและทดสอบบนอุปกรณ์ก่อนเปิดใช้สิทธิ์ที่มีความเสี่ยง"
            containsAny(normalized, "อินเทอร์เน็ต", "ข่าวล่าสุด", "ค้นหาเว็บ", "ข่าววันนี้") ->
                "ความสามารถค้นเว็บและข่าวสดยังไม่ได้เปิดใช้ รุ่นนี้ไม่มีการดึงข้อมูลออนไลน์ จึงไม่ควรเดาข้อมูลปัจจุบัน"
            else ->
                "ได้รับข้อความแล้ว แต่สมองออฟไลน์รุ่นเริ่มต้นยังตอบคำถามทั่วไปได้จำกัด ฉันจะไม่แต่งข้อมูลที่ไม่รู้ หากต้องการข้อมูลล่าสุดต้องเพิ่มระบบค้นออนไลน์ในขั้นถัดไป"
        }
    }

    private fun containsAny(text: String, vararg phrases: String): Boolean = phrases.any { text.contains(it) }
}
