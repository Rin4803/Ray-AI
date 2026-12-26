package com.rayxe.rayai.core

import org.json.JSONObject

sealed interface RayModelOutput {
    data class Text(val content: String) : RayModelOutput
    data class DeviceAction(val command: String) : RayModelOutput
    data class TaskPlan(val goal: String, val commands: List<String>) : RayModelOutput
    data class AgentDone(val message: String) : RayModelOutput
}

/**
 * Converts model output into the narrow command vocabulary understood by RAY.
 * A model response is data, never executable code. Every command is validated again
 * by the Android service before it can run.
 */
object RayModelResponseParser {
    private val planBlock = Regex("""(?is)<RAY_PLAN>\s*(\{.*})\s*</RAY_PLAN>""")
    private val actionBlock = Regex("""(?is)<RAY_ACTION>\s*(\{.*?})\s*</RAY_ACTION>""")
    private val doneBlock = Regex("""(?is)<RAY_DONE>\s*(.*?)\s*</RAY_DONE>""")

    fun parse(raw: String): RayModelOutput {
        val visible = raw.replace(Regex("(?is)<think>.*?</think>"), "").trim()
        val doneMatch = doneBlock.find(visible)
        if (doneMatch != null) {
            return RayModelOutput.AgentDone(doneMatch.groupValues[1].trim().ifBlank { "งานนี้เสร็จแล้ว" })
        }

        val planMatch = planBlock.find(visible)
        if (planMatch != null) return parsePlan(planMatch.groupValues[1])

        val actionMatch = actionBlock.find(visible) ?: return RayModelOutput.Text(visible)
        val action = runCatching { JSONObject(actionMatch.groupValues[1]) }.getOrNull()
            ?: return RayModelOutput.Text("โมเดลส่งรูปแบบคำสั่งที่อ่านไม่ได้ กรุณาลองใหม่")
        val command = toCommand(action)
        return if (command == null) {
            RayModelOutput.Text("คำสั่งนี้ไม่อยู่ในชุดความสามารถที่ RAY อนุญาต")
        } else {
            RayModelOutput.DeviceAction(command)
        }
    }

    private fun parsePlan(json: String): RayModelOutput {
        val root = runCatching { JSONObject(json) }.getOrNull()
            ?: return RayModelOutput.Text("แผนงานที่ AI สร้างมีรูปแบบไม่ถูกต้อง")
        val goal = root.optString("goal").trim().take(MAX_GOAL_CHARS)
        val array = root.optJSONArray("steps")
            ?: return RayModelOutput.Text("แผนงานไม่มีรายการขั้นตอน")
        if (array.length() !in MIN_PLAN_STEPS..MAX_PLAN_STEPS) {
            return RayModelOutput.Text("แผนงานต้องมี $MIN_PLAN_STEPS ถึง $MAX_PLAN_STEPS ขั้นตอน")
        }

        val commands = ArrayList<String>(array.length())
        for (index in 0 until array.length()) {
            val action = array.optJSONObject(index)
                ?: return RayModelOutput.Text("ขั้นตอนที่ ${index + 1} ไม่ใช่คำสั่งที่ถูกต้อง")
            val command = toCommand(action)
                ?: return RayModelOutput.Text("ขั้นตอนที่ ${index + 1} ใช้การกระทำที่ RAY ไม่อนุญาต แผนนี้จึงถูกยกเลิกทั้งหมด")
            commands += command
        }
        return RayModelOutput.TaskPlan(
            goal = goal.ifBlank { "งานที่ผู้ใช้สั่ง" },
            commands = commands
        )
    }

    private fun toCommand(action: JSONObject): String? {
        val actionName = action.optString("action").trim().lowercase()
        val target = action.optString("target").trim()
        if (target.length > MAX_TARGET_CHARS) return null

        return when (actionName) {
            "open_app" -> target.takeIf { it.isNotBlank() }?.let { "เปิด $it" }
            "go_home" -> "กลับหน้าหลัก"
            "back" -> "ย้อนกลับ"
            "scroll_down" -> "เลื่อนลง"
            "scroll_up" -> "เลื่อนขึ้น"
            "read_screen" -> "อ่านหน้าจอ"
            "capture_screen" -> "อ่านภาพ"
            "select_screen_region" -> "เลือกบริเวณหน้าจอ"
            "tap_text" -> target.takeIf { it.isNotBlank() }?.let { "แตะ $it" }
            "tap_selected_region" -> "แตะบริเวณที่เลือก"
            "type_text" -> target.takeIf { it.isNotBlank() }?.let { value ->
                val field = action.optString("field").trim()
                if (field.isBlank()) "พิมพ์ $value" else "พิมพ์ $value ในช่อง $field"
            }
            else -> null
        }
    }

    private const val MIN_PLAN_STEPS = 2
    private const val MAX_PLAN_STEPS = 6
    private const val MAX_GOAL_CHARS = 160
    private const val MAX_TARGET_CHARS = 240
}
