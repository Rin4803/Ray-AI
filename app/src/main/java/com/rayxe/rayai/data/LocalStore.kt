package com.rayxe.rayai.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ChatMessage(val role: String, val content: String, val createdAt: Long = System.currentTimeMillis())
data class SavedMemory(val id: String, val text: String, val createdAt: Long)

class LocalStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("ray_local_store", Context.MODE_PRIVATE)

    fun loadMessages(): List<ChatMessage> = readArray(KEY_MESSAGES) { item ->
        ChatMessage(item.optString("role", "assistant"), item.optString("content", ""), item.optLong("createdAt", 0L))
    }.filter { it.content.isNotBlank() }

    fun saveMessages(messages: List<ChatMessage>) {
        val array = JSONArray()
        messages.takeLast(MAX_MESSAGES).forEach { message ->
            array.put(JSONObject()
                .put("role", message.role)
                .put("content", message.content)
                .put("createdAt", message.createdAt))
        }
        preferences.edit().putString(KEY_MESSAGES, array.toString()).apply()
    }

    fun loadMemories(): List<SavedMemory> = readArray(KEY_MEMORIES) { item ->
        SavedMemory(item.optString("id", UUID.randomUUID().toString()), item.optString("text", ""), item.optLong("createdAt", 0L))
    }.filter { it.text.isNotBlank() }.sortedByDescending { it.createdAt }

    fun addMemory(text: String): SavedMemory {
        val item = SavedMemory(UUID.randomUUID().toString(), text.trim(), System.currentTimeMillis())
        saveMemories(loadMemories() + item)
        return item
    }

    fun removeMemory(id: String) {
        saveMemories(loadMemories().filterNot { it.id == id })
    }

    private fun saveMemories(memories: List<SavedMemory>) {
        val array = JSONArray()
        memories.takeLast(MAX_MEMORIES).forEach { memory ->
            array.put(JSONObject()
                .put("id", memory.id)
                .put("text", memory.text)
                .put("createdAt", memory.createdAt))
        }
        preferences.edit().putString(KEY_MEMORIES, array.toString()).apply()
    }

    var voiceOutputEnabled: Boolean
        get() = preferences.getBoolean(KEY_VOICE_OUTPUT, false)
        set(value) { preferences.edit().putBoolean(KEY_VOICE_OUTPUT, value).apply() }

    fun clearMessages() {
        preferences.edit().remove(KEY_MESSAGES).apply()
    }

    private inline fun <T> readArray(key: String, transform: (JSONObject) -> T): List<T> {
        val raw = preferences.getString(key, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    add(transform(item))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private companion object {
        const val KEY_MESSAGES = "messages"
        const val KEY_MEMORIES = "memories"
        const val KEY_VOICE_OUTPUT = "voice_output_enabled"
        const val MAX_MESSAGES = 120
        const val MAX_MEMORIES = 200
    }
}
