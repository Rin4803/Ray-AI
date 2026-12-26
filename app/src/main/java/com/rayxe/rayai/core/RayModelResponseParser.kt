package com.rayxe.rayai.core

import org.json.JSONObject

sealed interface RayModelOutput {
    data class Text(val content: String) : RayModelOutput
    data class DeviceAction(val command: String) : RayModelOutput
}

/** Parses only the small, explicit action contract supported by RAY's Android service. */
object RayModelResponseParser {
    private val actionBlock = Regex("""(?is)<RAY_ACTION>\s*(\{.*?})\s*</RAY_ACTION>""")

    fun parse(raw: String): RayModelOutput {
        val visible = raw.replace(Regex("(?is)<think>.*?</think>"), "").trim()
        val match = actionBlock.find(visible) ?: return RayModelOutput.Text(visible)
        val action = runCatching { JSONObject(match.groupValues[1]) }.getOrNull()
            ?: return RayModelOutput.Text("โมเดลส่งรูปแบบคำสั่งที่อ่านไม่ได้ กรุณาลองพูดใหม่")

        val actionName = action.optString("action").trim().lowercase()
        val target = action.optString("target").trim()
        val command = when (actionName) {
            "open_app" -> target.takeIf { it.isNotBlank() }?.let { "เปิด $it" }
            "go_home" -> "กลับหน้าหลัก"
            "back" -> "ย้อนกลับ"
            "scroll_down" -> "เลื่อนลง"
            "scroll_up" -> "เลื่อนขึ้น"
            "read_screen" -> "อ่านหน้าจอ"
            "tap_text" -> target.takeIf { it.isNotBlank() }?.let { "แตะ $it" }
            "type_text" -> target.takeIf { it.isNotBlank() }?.let { "พิมพ์ $it" }
            else -> null
        }
        return if (command == null) {
            RayModelOutput.Text("คำสั่งนี้ยังไม่อยู่ในชุดความสามารถที่ RAY เปิดให้ใช้")
        } else {
            RayModelOutput.DeviceAction(command)
        }
    }
}
