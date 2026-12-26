package com.rayxe.rayai.control

import android.content.Context
import android.content.Intent

/** Package-scoped broadcasts shared by chat, voice and accessibility services. */
object RayControlContract {
    const val ACTION_COMMAND = "com.rayxe.rayai.ACTION_COMMAND"
    const val ACTION_PLAN = "com.rayxe.rayai.ACTION_PLAN"
    const val ACTION_AGENT_REQUEST = "com.rayxe.rayai.ACTION_AGENT_REQUEST"
    const val ACTION_AGENT_COMMAND = "com.rayxe.rayai.ACTION_AGENT_COMMAND"
    const val ACTION_AGENT_DONE = "com.rayxe.rayai.ACTION_AGENT_DONE"
    const val ACTION_TRANSCRIPT = "com.rayxe.rayai.ACTION_TRANSCRIPT"
    const val ACTION_RESULT = "com.rayxe.rayai.ACTION_RESULT"
    const val ACTION_STATUS = "com.rayxe.rayai.ACTION_STATUS"
    const val ACTION_SCREEN_CONTEXT = "com.rayxe.rayai.ACTION_SCREEN_CONTEXT"
    const val ACTION_SCREEN_MONITORING_STATUS = "com.rayxe.rayai.ACTION_SCREEN_MONITORING_STATUS"
    const val ACTION_START_LISTENING = "com.rayxe.rayai.action.START_LISTENING"
    const val ACTION_STOP_LISTENING = "com.rayxe.rayai.action.STOP_LISTENING"

    const val EXTRA_TEXT = "text"
    const val EXTRA_SOURCE = "source"
    const val EXTRA_ENABLED = "enabled"
    const val EXTRA_COMMANDS = "commands"
    const val EXTRA_GOAL = "goal"
    const val EXTRA_AGENT_GOAL = "agent_goal"
    const val EXTRA_AGENT_STEP = "agent_step"
    const val EXTRA_AGENT_LAST_COMMAND = "agent_last_command"
    const val EXTRA_AGENT_RESULT = "agent_result"

    const val PREFS = "ray_control_state"
    const val KEY_LISTENING = "continuous_listening"
    const val KEY_SCREEN_MONITORING = "screen_monitoring"
    const val KEY_LAST_SCREEN_TEXT = "last_screen_text"
    const val KEY_LAST_SCREEN_AT = "last_screen_at"

    fun intent(context: Context, action: String): Intent =
        Intent(action).setPackage(context.packageName)

    fun publishStatus(context: Context, message: String, listening: Boolean) {
        context.sendBroadcast(
            intent(context, ACTION_STATUS)
                .putExtra(EXTRA_TEXT, message)
                .putExtra(EXTRA_ENABLED, listening)
        )
    }
}
