package com.rayxe.rayai.control

sealed interface RayDeviceCommand {
    data class OpenApp(val name: String) : RayDeviceCommand
    data class CloseCurrent(val target: String?) : RayDeviceCommand
    data object Back : RayDeviceCommand
    data object Home : RayDeviceCommand
    data object ReadScreen : RayDeviceCommand
    data object CaptureScreen : RayDeviceCommand
    data object SelectScreenRegion : RayDeviceCommand
    data object StartScreenMonitoring : RayDeviceCommand
    data object StopScreenMonitoring : RayDeviceCommand
    data object ScrollDown : RayDeviceCommand
    data object ScrollUp : RayDeviceCommand
    data class Tap(val target: String) : RayDeviceCommand
    data object TapSelectedRegion : RayDeviceCommand
    data class Type(val text: String, val field: String? = null) : RayDeviceCommand
    data object Stop : RayDeviceCommand
}

/** Deterministic Thai/English command parser; intentionally not presented as a general AI planner. */
object RayCommandParser {
    fun parse(raw: String): RayDeviceCommand? {
        val input = clean(raw)
        if (input.isBlank()) return null
        // Compound requests belong to the language-model planner, not the one-command shortcut.
        if (listOf("แล้ว", "จากนั้น", "ต่อด้วย", "และ").any { input.contains(it) }) return null
        val lower = input.lowercase()

        if (lower in setOf("หยุด", "stop", "ยกเลิก", "cancel")) return RayDeviceCommand.Stop
        if (lower in setOf(
                "หยุดอ่านหน้าจอ", "ปิดอ่านหน้าจอ", "หยุดติดตามหน้าจอ",
                "stop screen monitoring", "stop reading screen"
            )
        ) return RayDeviceCommand.StopScreenMonitoring
        if (lower in setOf(
                "อ่านหน้าจอตลอด", "อ่านหน้าจออัตโนมัติ", "ติดตามหน้าจอ",
                "เปิดอ่านหน้าจออัตโนมัติ", "start screen monitoring", "monitor screen"
            )
        ) return RayDeviceCommand.StartScreenMonitoring
        if (lower in setOf(
                "อ่านหน้าจอ", "อ่านข้อความบนหน้าจอ", "อ่านข้อความหน้าจอ",
                "ตอนนี้หน้าจอเขียนว่าอะไร", "what is on screen", "read screen"
            )
        ) return RayDeviceCommand.ReadScreen
        if (lower in setOf(
                "อ่านภาพ", "สแกนหน้าจอ", "อ่านภาพหน้าจอ", "จับภาพแล้วอ่านข้อความ",
                "ocr screen", "read screen image", "scan screen"
            )
        ) return RayDeviceCommand.CaptureScreen
        if (lower in setOf(
                "เลือกบริเวณหน้าจอ", "เลือกบริเวณ", "วงบริเวณ", "วงส่วนนี้",
                "เลือกส่วนของหน้าจอ", "select screen area", "select region"
            )
        ) return RayDeviceCommand.SelectScreenRegion
        if (lower in setOf("เลื่อนลง", "เลื่อนลงไป", "scroll down", "swipe up")) {
            return RayDeviceCommand.ScrollDown
        }
        if (lower in setOf("เลื่อนขึ้น", "เลื่อนขึ้นไป", "scroll up", "swipe down")) {
            return RayDeviceCommand.ScrollUp
        }
        if (lower in setOf("ย้อนกลับ", "กลับไปก่อนหน้า", "กลับ", "back")) return RayDeviceCommand.Back
        if (lower in setOf(
                "หน้าหลัก", "กลับหน้าหลัก", "กลับหน้าแรก", "ออกจากเกม",
                "ออกจากแอป", "ปิดแอป", "home", "go home", "exit app", "exit game"
            )
        ) return RayDeviceCommand.Home

        val closeTarget = afterPrefix(
            input,
            listOf("ปิดแอป", "ปิด", "ออกจากแอป", "ออกจาก")
        )
        if (closeTarget != null) {
            return RayDeviceCommand.CloseCurrent(closeTarget.takeIf { it.isNotBlank() })
        }

        if (lower in setOf(
                "แตะตรงที่เลือก", "กดตรงที่เลือก", "แตะบริเวณที่เลือก", "แตะตำแหน่งที่เลือก",
                "แตะกรอบที่เลือก", "tap selected area", "tap selected region"
            )
        ) return RayDeviceCommand.TapSelectedRegion

        val tapTarget = afterPrefix(input, listOf("แตะ", "กด", "คลิก", "tap", "click"))
        if (tapTarget != null) return tapTarget.takeIf { it.isNotBlank() }?.let(RayDeviceCommand::Tap)

        val thaiFieldMatch = Regex(
            """^(?:พิมพ์|ใส่ข้อความ|เขียนว่า)\\s*(.+?)\\s+(?:ลง)?ใน(?:ช่อง|กล่อง)\\s*(.+)$"""
        ).find(input)
        if (thaiFieldMatch != null) {
            val value = thaiFieldMatch.groupValues[1].trim()
            val field = thaiFieldMatch.groupValues[2].trim()
            if (value.isNotBlank() && field.isNotBlank()) return RayDeviceCommand.Type(value, field)
        }
        val englishFieldMatch = Regex(
            """^type\\s+(.+?)\\s+(?:in|into)\\s+(.+)$""",
            RegexOption.IGNORE_CASE
        ).find(input)
        if (englishFieldMatch != null) {
            val value = englishFieldMatch.groupValues[1].trim()
            val field = englishFieldMatch.groupValues[2].trim()
            if (value.isNotBlank() && field.isNotBlank()) return RayDeviceCommand.Type(value, field)
        }

        val typeText = afterPrefix(input, listOf("พิมพ์", "ใส่ข้อความ", "เขียนว่า", "type"))
        if (typeText != null) return typeText.takeIf { it.isNotBlank() }?.let { RayDeviceCommand.Type(it) }

        val openTarget = afterPrefix(
            input,
            listOf(
                "สั่งให้เปิดแอป", "ช่วยเปิด", "เปลี่ยนแอปไปที่", "เปลี่ยนแอปไป",
                "เปลี่ยนไปยัง", "สลับไปยัง", "เปลี่ยนเข้า", "เปลี่ยนไป", "สลับเข้า", "สลับไป",
                "เข้าไปที่", "กลับไปที่", "เข้าแอป", "เปิดแอปพลิเคชัน", "เปิดแอป", "เปิดเกม",
                "เรียกแอป", "เรียก", "ย้ายไป", "เข้าไป", "เข้า", "กลับไป", "ไปที่", "ไปยัง",
                "เปิด", "switch to", "go to", "open app", "launch", "open"
            )
        )
        if (openTarget != null && openTarget.isNotBlank()) return RayDeviceCommand.OpenApp(openTarget)

        return null
    }

    private fun clean(raw: String): String {
        var result = raw.trim().replace(Regex("\\s+"), " ")
        val suffixes = listOf("ให้หน่อย", "ให้ที", "หน่อย", "ที", "ด้วย", "please")
        for (suffix in suffixes) {
            if (result.endsWith(suffix, ignoreCase = true)) {
                result = result.dropLast(suffix.length).trim()
                break
            }
        }
        return result.trim().trimEnd('ๆ', '.', '!', '?')
    }

    private fun afterPrefix(value: String, prefixes: List<String>): String? {
        for (prefix in prefixes.sortedByDescending { it.length }) {
            if (!value.startsWith(prefix, ignoreCase = true)) continue
            val remainder = value.substring(prefix.length)
            val isEnglishPrefix = prefix.any { it.code in 65..90 || it.code in 97..122 }
            if (isEnglishPrefix && remainder.firstOrNull()?.isWhitespace() != true) continue
            val target = remainder.trim()
            if (target.isNotBlank()) return target
        }
        return null
    }
}
