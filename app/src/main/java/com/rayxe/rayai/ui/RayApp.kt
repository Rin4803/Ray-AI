package com.rayxe.rayai.ui

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.provider.Settings
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.rayxe.rayai.control.RayAccessibilityService
import com.rayxe.rayai.control.RayCommandParser
import com.rayxe.rayai.control.RayControlContract
import com.rayxe.rayai.core.AssistantEngine
import com.rayxe.rayai.core.LocalAiBrain
import com.rayxe.rayai.core.LocalAiState
import com.rayxe.rayai.core.RayModelOutput
import com.rayxe.rayai.core.RayModelResponseParser
import com.rayxe.rayai.core.RayAiMode
import com.rayxe.rayai.core.RayMultiAgentCoordinator
import com.rayxe.rayai.core.RayRemoteSettings
import com.rayxe.rayai.data.ChatMessage
import com.rayxe.rayai.data.LocalStore
import com.rayxe.rayai.data.SavedMemory
import com.rayxe.rayai.voice.RayVoiceService
import com.rayxe.rayai.voice.SpeechOutput
import kotlinx.coroutines.launch

private enum class RayTab(val title: String, val symbol: String) {
    CHAT("Chat", "◉"), MEMORY("Memory", "▤"), SKILLS("Skills", "◇"), SETTINGS("Settings", "⚙")
}

private fun shouldAttachScreenContext(input: String): Boolean {
    val value = input.lowercase()
    return listOf(
        "หน้าจอ", "บนจอ", "ปุ่ม", "แตะ", "กด", "พิมพ์", "ช่อง", "ในแอป",
        "แอปที่เปิด", "อ่านให้", "อ่านตรง", "อยู่ตรงไหน", "ช่วยดู", "ภาพนี้"
    ).any { marker -> value.contains(marker) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RayApp() {
    val context = LocalContext.current
    val store = remember { LocalStore(context) }
    val engine = remember { AssistantEngine() }
    val brain = remember { LocalAiBrain(context) }
    val brainState by brain.state.collectAsState()
    val remoteCoordinator = remember { RayMultiAgentCoordinator(context) }
    var remoteSettings by remember { mutableStateOf(remoteCoordinator.settingsStore.load()) }
    var openAiKeyConfigured by remember { mutableStateOf(remoteCoordinator.keyVault.hasKey(RayMultiAgentCoordinator.PROVIDER_OPENAI)) }
    var claudeKeyConfigured by remember { mutableStateOf(remoteCoordinator.keyVault.hasKey(RayMultiAgentCoordinator.PROVIDER_ANTHROPIC)) }
    var remoteStatus by remember { mutableStateOf("โหมด Local AI เท่านั้น · ไม่มีการเรียก API ภายนอก") }
    var remoteBusy by remember { mutableStateOf(false) }
    val remoteScope = rememberCoroutineScope()
    val messages = remember {
        mutableStateListOf<ChatMessage>().apply {
            addAll(store.loadMessages())
            if (isEmpty()) {
                add(ChatMessage("assistant", "ฉันคือ RAY AI รุ่นเริ่มต้น พร้อมทำงานแบบ local-first คุณสามารถพิมพ์หรือกดไมโครโฟนเพื่อพูดได้"))
                store.saveMessages(toList())
            }
        }
    }
    val memories = remember { mutableStateListOf<SavedMemory>().apply { addAll(store.loadMemories()) } }
    var selectedTab by remember { mutableStateOf(RayTab.CHAT) }
    var voiceOutputEnabled by remember { mutableStateOf(store.voiceOutputEnabled) }
    var accessibilityEnabled by remember { mutableStateOf(RayAccessibilityService.isEnabled(context)) }
    var voiceListeningEnabled by remember { mutableStateOf(RayVoiceService.isEnabled(context)) }
    var screenMonitoringEnabled by remember {
        mutableStateOf(
            context.getSharedPreferences(RayControlContract.PREFS, android.content.Context.MODE_PRIVATE)
                .getBoolean(RayControlContract.KEY_SCREEN_MONITORING, false)
        )
    }
    var latestScreenContext by remember {
        mutableStateOf(
            context.getSharedPreferences(RayControlContract.PREFS, android.content.Context.MODE_PRIVATE)
                .getString(RayControlContract.KEY_LAST_SCREEN_TEXT, "").orEmpty()
        )
    }
    var draft by remember { mutableStateOf("") }
    var speechStatus by remember {
        mutableStateOf(if (voiceListeningEnabled) "กำลังฟังต่อเนื่อง" else "ไมโครโฟนปิดอยู่")
    }
    var speechOutputStatus by remember { mutableStateOf("กำลังเตรียมระบบเสียง...") }
    var autoLoadRequested by remember { mutableStateOf(false) }
    val speechOutput = remember { SpeechOutput(context) { speechOutputStatus = it } }

    DisposableEffect(Unit) {
        onDispose {
            speechOutput.close()
            brain.close()
        }
    }

    LaunchedEffect(
        brainState.modelAvailable,
        brainState.loading,
        brainState.ready,
        brainState.verifying,
        brainState.downloading
    ) {
        if (
            brainState.modelAvailable &&
            !brainState.loading &&
            !brainState.ready &&
            !brainState.verifying &&
            !brainState.downloading &&
            !autoLoadRequested
        ) {
            autoLoadRequested = true
            brain.loadModel(messages.toList(), memories.map { it.text })
        }
        if (!brainState.modelAvailable) autoLoadRequested = false
    }

    val microphonePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, RayVoiceService::class.java).setAction(RayControlContract.ACTION_START_LISTENING)
            )
            voiceListeningEnabled = true
            speechStatus = "กำลังเปิดฟังต่อเนื่อง..."
        } else {
            voiceListeningEnabled = false
            speechStatus = "ไม่ได้รับอนุญาตไมโครโฟน ไปที่ App info > Permissions > Microphone > Allow"
        }
    }

    fun openAccessibilitySettings() {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun refreshAccessibilityStatus() {
        accessibilityEnabled = RayAccessibilityService.isEnabled(context)
        voiceListeningEnabled = RayVoiceService.isEnabled(context)
        screenMonitoringEnabled = context.getSharedPreferences(
            RayControlContract.PREFS, android.content.Context.MODE_PRIVATE
        ).getBoolean(RayControlContract.KEY_SCREEN_MONITORING, false)
        latestScreenContext = context.getSharedPreferences(
            RayControlContract.PREFS, android.content.Context.MODE_PRIVATE
        ).getString(RayControlContract.KEY_LAST_SCREEN_TEXT, "").orEmpty()
    }

    fun startListening() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, RayVoiceService::class.java).setAction(RayControlContract.ACTION_START_LISTENING)
            )
            voiceListeningEnabled = true
            speechStatus = "กำลังเปิดฟังต่อเนื่อง..."
        } else {
            val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            microphonePermission.launch(permissions.toTypedArray())
        }
    }

    fun stopListening() {
        context.stopService(Intent(context, RayVoiceService::class.java))
        voiceListeningEnabled = false
        speechStatus = "ปิดการฟังต่อเนื่องแล้ว"
    }

    fun setScreenMonitoring(enabled: Boolean) {
        screenMonitoringEnabled = enabled
        context.getSharedPreferences(RayControlContract.PREFS, android.content.Context.MODE_PRIVATE)
            .edit().putBoolean(RayControlContract.KEY_SCREEN_MONITORING, enabled).apply()
        context.sendBroadcast(
            RayControlContract.intent(context, RayControlContract.ACTION_SCREEN_MONITORING_STATUS)
                .putExtra(RayControlContract.EXTRA_ENABLED, enabled)
        )
    }

    fun appendMessage(message: ChatMessage) {
        messages.add(message)
        while (messages.size > 120) messages.removeAt(0)
        store.saveMessages(messages.toList())
    }

    fun speakAssistantReply(answer: String) {
        if (!voiceOutputEnabled || answer.isBlank()) return
        if (voiceListeningEnabled) {
            context.sendBroadcast(
                RayControlContract.intent(context, RayControlContract.ACTION_RESULT)
                    .putExtra(RayControlContract.EXTRA_TEXT, answer)
            )
        } else {
            speechOutput.speak(answer)
        }
    }

    fun handleBrainReply(rawReply: String) {
        when (val output = RayModelResponseParser.parse(rawReply)) {
            is RayModelOutput.Text -> {
                val answer = output.content.ifBlank { "ฉันยังสร้างคำตอบไม่ได้ ลองถามอีกครั้ง" }
                appendMessage(ChatMessage("assistant", answer))
                speakAssistantReply(answer)
            }
            is RayModelOutput.TaskPlan -> {
                if (!accessibilityEnabled) {
                    val answer = "แผนนี้ต้องเปิดสิทธิ์ Accessibility ของ RAY AI ก่อน จึงจะทำตามขั้นตอนได้"
                    appendMessage(ChatMessage("assistant", answer))
                    speakAssistantReply(answer)
                } else {
                    val summary = "วางแผน “${output.goal}” ไว้ ${output.commands.size} ขั้นตอน · RAY จะประเมินหน้าจอใหม่หลังแต่ละขั้น (สูงสุด 10 ขั้น) และขอยืนยันก่อนแตะหรือพิมพ์"
                    appendMessage(ChatMessage("assistant", summary))
                    context.sendBroadcast(
                        RayControlContract.intent(context, RayControlContract.ACTION_PLAN)
                            .putStringArrayListExtra(RayControlContract.EXTRA_COMMANDS, ArrayList(output.commands))
                            .putExtra(RayControlContract.EXTRA_GOAL, output.goal)
                    )
                    speakAssistantReply("ฉันวางแผนแล้ว กำลังทำทีละขั้นและจะตรวจผลทุกครั้ง")
                }
            }
            is RayModelOutput.AgentDone -> {
                val answer = output.message.ifBlank { "งานนี้เสร็จแล้ว" }
                appendMessage(ChatMessage("assistant", answer))
                speakAssistantReply(answer)
            }
            is RayModelOutput.DeviceAction -> {
                if (!accessibilityEnabled) {
                    val answer = "คำสั่งนี้ต้องเปิดสิทธิ์ Accessibility ของ RAY AI ก่อน จึงจะควบคุมแอปอื่นได้"
                    appendMessage(ChatMessage("assistant", answer))
                    speakAssistantReply(answer)
                } else {
                    val command = output.command
                    if (RayCommandParser.parse(command) != null) {
                        context.sendBroadcast(
                            RayControlContract.intent(context, RayControlContract.ACTION_COMMAND)
                                .putExtra(RayControlContract.EXTRA_TEXT, command)
                                .putExtra(RayControlContract.EXTRA_SOURCE, "ai")
                        )
                    } else {
                        val answer = "คำสั่งที่ AI เสนอไม่ตรงกับความสามารถที่ติดตั้งอยู่"
                        appendMessage(ChatMessage("assistant", answer))
                        speakAssistantReply(answer)
                    }
                }
            }
        }
    }

    fun requestAiResponse(
        prompt: String,
        screenContext: String = "",
        selectedMemories: List<String> = emptyList(),
        chatHistory: List<ChatMessage> = emptyList(),
        onProgress: (String) -> Unit = {},
        onComplete: (Result<String>) -> Unit
    ) {
        if (remoteSettings.mode == RayAiMode.LOCAL_ONLY) {
            brain.sendMessage(prompt, screenContext, selectedMemories, onProgress, onComplete)
            return
        }
        if (remoteBusy) {
            onComplete(Result.failure(IllegalStateException("RAY กำลังรอคำตอบจาก AI ภายนอกอยู่")))
            return
        }
        if (!remoteCoordinator.isConfigured(remoteSettings.mode)) {
            onComplete(Result.failure(IllegalStateException("ยังไม่ได้ตั้งค่า API key ของ AI ที่เลือก ไปที่ Settings > AI หลายค่าย")))
            return
        }
        remoteBusy = true
        onProgress("กำลังส่งคำขอให้ AI ภายนอก · โหมด " + remoteSettings.mode.label)
        remoteScope.launch {
            val result = runCatching {
                remoteCoordinator.answer(prompt, screenContext, selectedMemories, chatHistory)
            }
            remoteBusy = false
            remoteStatus = if (result.isSuccess) {
                "คำขอสำเร็จ · " + remoteSettings.mode.label
            } else {
                "คำขอไม่สำเร็จ · " + (result.exceptionOrNull()?.message ?: "ข้อผิดพลาด")
            }
            onComplete(result)
        }
    }

    fun sendMessage(raw: String) {
        val text = raw.trim()
        if (text.isBlank()) return
        appendMessage(ChatMessage("user", text))
        if (accessibilityEnabled && RayCommandParser.parse(text) != null) {
            context.sendBroadcast(
                RayControlContract.intent(context, RayControlContract.ACTION_COMMAND)
                    .putExtra(RayControlContract.EXTRA_TEXT, text)
                    .putExtra(RayControlContract.EXTRA_SOURCE, "chat")
            )
        } else if (brainState.busy || remoteBusy) {
            appendMessage(ChatMessage(
                "assistant",
                "RAY กำลังตอบคำถามก่อนหน้าอยู่ ข้อความใหม่นี้ยังไม่ได้ส่ง กรุณาส่งอีกครั้งเมื่อสถานะกลับมาพร้อม"
            ))
        } else if (remoteSettings.mode != RayAiMode.LOCAL_ONLY) {
            val placeholder = ChatMessage("assistant", "กำลังเริ่มคิด...")
            messages.add(placeholder)
            val requestScreenContext = if (
                screenMonitoringEnabled && shouldAttachScreenContext(text)
            ) latestScreenContext else ""
            requestAiResponse(
                text,
                requestScreenContext,
                memories.map { it.text },
                chatHistory = messages.toList().dropLast(1),
                onProgress = { partial ->
                    val index = messages.indexOfLast { it.createdAt == placeholder.createdAt }
                    if (index >= 0) messages[index] = placeholder.copy(content = partial)
                }
            ) { result ->
                val placeholderIndex = messages.indexOfLast { it.createdAt == placeholder.createdAt }
                if (placeholderIndex >= 0) messages.removeAt(placeholderIndex)
                store.saveMessages(messages.toList())
                result.onSuccess(::handleBrainReply)
                result.onFailure { error ->
                    val answer = "AI ตอบไม่สำเร็จ: " + (error.message ?: "ข้อผิดพลาดที่ไม่ทราบสาเหตุ")
                    appendMessage(ChatMessage("assistant", answer))
                    speakAssistantReply(answer)
                }
            }
        } else if (brainState.ready) {
            val placeholder = ChatMessage("assistant", "กำลังเริ่มคิด...")
            messages.add(placeholder)
            val requestScreenContext = if (
                screenMonitoringEnabled && shouldAttachScreenContext(text)
            ) latestScreenContext else ""
            brain.sendMessage(
                text,
                requestScreenContext,
                memories.map { it.text },
                onProgress = { partial ->
                    val visible = partial.trimStart()
                    if (
                        visible.isNotBlank() &&
                        !visible.startsWith("<RAY_") &&
                        !visible.contains("<think>", ignoreCase = true)
                    ) {
                        val index = messages.indexOfLast { it.createdAt == placeholder.createdAt }
                        if (index >= 0) messages[index] = placeholder.copy(content = partial)
                    }
                }
            ) { result ->
                val placeholderIndex = messages.indexOfLast { it.createdAt == placeholder.createdAt }
                if (placeholderIndex >= 0) messages.removeAt(placeholderIndex)
                store.saveMessages(messages.toList())
                result.onSuccess(::handleBrainReply)
                result.onFailure { error ->
                    val answer = "สมอง AI ตอบไม่สำเร็จ: " + (error.message ?: "ข้อผิดพลาดที่ไม่ทราบสาเหตุ")
                    appendMessage(ChatMessage("assistant", answer))
                    speakAssistantReply(answer)
                }
            }
        } else if (brainState.modelAvailable || brainState.loading || brainState.verifying) {
            val answer = "กำลังเตรียมสมอง AI ในเครื่อง กรุณารอให้สถานะเปลี่ยนเป็นพร้อมใช้งานแล้วส่งคำถามอีกครั้ง"
            appendMessage(ChatMessage("assistant", answer))
        } else {
            val answer = engine.reply(text, memories.size)
            appendMessage(ChatMessage("assistant", answer))
            speakAssistantReply(answer)
        }
        draft = ""
    }

    fun loadLocalAi() {
        autoLoadRequested = true
        brain.loadModel(messages.toList(), memories.map { it.text })
    }

    fun deleteLocalAi() {
        autoLoadRequested = false
        brain.deleteModel()
    }

    val currentVoiceOutputEnabled by rememberUpdatedState(voiceOutputEnabled)
    val currentVoiceListeningEnabled by rememberUpdatedState(voiceListeningEnabled)
    val currentAppendMessage by rememberUpdatedState<(ChatMessage) -> Unit> { appendMessage(it) }
    val currentSendMessage by rememberUpdatedState<(String) -> Unit> { sendMessage(it) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: android.content.Context?, intent: Intent?) {
                when (intent?.action) {
                    RayControlContract.ACTION_TRANSCRIPT -> {
                        val spoken = intent.getStringExtra(RayControlContract.EXTRA_TEXT).orEmpty()
                        if (spoken.isNotBlank()) {
                            if (RayCommandParser.parse(spoken) != null) {
                                currentAppendMessage(ChatMessage("user", spoken))
                            } else {
                                currentSendMessage(spoken)
                            }
                        }
                    }
                    RayControlContract.ACTION_AGENT_REQUEST -> {
                        val goal = intent.getStringExtra(RayControlContract.EXTRA_AGENT_GOAL).orEmpty().take(160)
                        val step = intent.getIntExtra(RayControlContract.EXTRA_AGENT_STEP, 0)
                        val lastCommand = intent.getStringExtra(RayControlContract.EXTRA_AGENT_LAST_COMMAND).orEmpty().take(200)
                        val lastResult = intent.getStringExtra(RayControlContract.EXTRA_AGENT_RESULT).orEmpty().take(500)
                        val screen = intent.getStringExtra(RayControlContract.EXTRA_TEXT).orEmpty().take(1200)
                        val prompt = """
                            RAY_AGENT_CONTINUE
                            เป้าหมายของผู้ใช้: $goal
                            ทำสำเร็จแล้ว $step ขั้น
                            การกระทำล่าสุด: $lastCommand
                            ผลที่ Android รายงาน: $lastResult
                            เลือกการกระทำถัดไปเพียงหนึ่งอย่างจากเป้าหมายและผลที่เกิดขึ้นจริง
                            ถ้ายังต้องทำต่อ ให้ตอบ <RAY_ACTION>{"action":"ชื่อการกระทำ","target":"เป้าหมายถ้ามี"}</RAY_ACTION>
                            ถ้างานเสร็จแล้ว หรือไม่สามารถทำต่อโดยไม่เดา ให้ตอบ <RAY_DONE>บอกผู้ใช้สั้น ๆ ว่าเสร็จหรือควรทำอะไรต่อ</RAY_DONE>
                            ห้ามส่งแผนหลายขั้นในรอบนี้ ห้ามอ้างว่าทำสำเร็จก่อน Android ยืนยัน และห้ามทำคำสั่งที่ไม่อยู่ในรายการอนุญาต
                        """.trimIndent()
                        requestAiResponse(prompt, screen, memories.map { it.text }, chatHistory = messages.toList()) { result ->
                            result.onSuccess { raw ->
                                when (val output = RayModelResponseParser.parse(raw)) {
                                    is RayModelOutput.DeviceAction -> {
                                        currentAppendMessage(ChatMessage("assistant", "ขั้นถัดไป: ${output.command}"))
                                        context.sendBroadcast(
                                            RayControlContract.intent(context, RayControlContract.ACTION_AGENT_COMMAND)
                                                .putExtra(RayControlContract.EXTRA_TEXT, output.command)
                                        )
                                    }
                                    is RayModelOutput.TaskPlan -> {
                                        val command = output.commands.firstOrNull()
                                        if (command.isNullOrBlank()) {
                                            context.sendBroadcast(
                                                RayControlContract.intent(context, RayControlContract.ACTION_AGENT_DONE)
                                                    .putExtra(RayControlContract.EXTRA_TEXT, "RAY ไม่พบขั้นตอนถัดไปที่ทำได้")
                                            )
                                        } else {
                                            currentAppendMessage(ChatMessage("assistant", "ขั้นถัดไป: $command"))
                                            context.sendBroadcast(
                                                RayControlContract.intent(context, RayControlContract.ACTION_AGENT_COMMAND)
                                                    .putExtra(RayControlContract.EXTRA_TEXT, command)
                                            )
                                        }
                                    }
                                    is RayModelOutput.AgentDone -> {
                                        currentAppendMessage(ChatMessage("assistant", output.message))
                                        context.sendBroadcast(
                                            RayControlContract.intent(context, RayControlContract.ACTION_AGENT_DONE)
                                                .putExtra(RayControlContract.EXTRA_TEXT, output.message)
                                        )
                                    }
                                    is RayModelOutput.Text -> {
                                        val message = output.content.ifBlank { "RAY หยุดแผน เพราะยังตัดสินใจขั้นถัดไปไม่ได้" }
                                        currentAppendMessage(ChatMessage("assistant", message))
                                        context.sendBroadcast(
                                            RayControlContract.intent(context, RayControlContract.ACTION_AGENT_DONE)
                                                .putExtra(RayControlContract.EXTRA_TEXT, message)
                                        )
                                    }
                                }
                            }
                            result.onFailure { error ->
                                val message = "RAY หยุดแผน เพราะ AI ประเมินขั้นถัดไปไม่สำเร็จ: ${error.message ?: "ข้อผิดพลาด"}"
                                currentAppendMessage(ChatMessage("assistant", message))
                                context.sendBroadcast(
                                    RayControlContract.intent(context, RayControlContract.ACTION_AGENT_DONE)
                                        .putExtra(RayControlContract.EXTRA_TEXT, message)
                                )
                            }
                        }
                    }
                    RayControlContract.ACTION_RESULT -> {
                        val result = intent.getStringExtra(RayControlContract.EXTRA_TEXT).orEmpty()
                        if (result.isNotBlank()) {
                            currentAppendMessage(ChatMessage("assistant", result))
                            if (currentVoiceOutputEnabled && !currentVoiceListeningEnabled) speechOutput.speak(result)
                        }
                    }
                    RayControlContract.ACTION_STATUS -> {
                        speechStatus = intent.getStringExtra(RayControlContract.EXTRA_TEXT).orEmpty()
                        voiceListeningEnabled = intent.getBooleanExtra(RayControlContract.EXTRA_ENABLED, false)
                    }
                    RayControlContract.ACTION_SCREEN_CONTEXT -> {
                        latestScreenContext = intent.getStringExtra(RayControlContract.EXTRA_TEXT).orEmpty()
                    }
                    RayControlContract.ACTION_SCREEN_MONITORING_STATUS -> {
                        screenMonitoringEnabled = intent.getBooleanExtra(RayControlContract.EXTRA_ENABLED, false)
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(RayControlContract.ACTION_TRANSCRIPT)
            addAction(RayControlContract.ACTION_RESULT)
            addAction(RayControlContract.ACTION_AGENT_REQUEST)
            addAction(RayControlContract.ACTION_STATUS)
            addAction(RayControlContract.ACTION_SCREEN_CONTEXT)
            addAction(RayControlContract.ACTION_SCREEN_MONITORING_STATUS)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(title = {
                Column {
                    Text("RAY AI", fontWeight = FontWeight.Bold)
                    Text("LOCAL-FIRST ASSISTANT", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary)
                }
            })
        },
        bottomBar = {
            NavigationBar {
                RayTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Text(tab.symbol) },
                        label = { Text(tab.title) }
                    )
                }
            }
        }
    ) { padding ->
        when (selectedTab) {
            RayTab.CHAT -> ChatScreen(
                messages = messages, draft = draft, speechStatus = speechStatus,
                voiceStatus = speechOutputStatus, onSpeakMessage = { speechOutput.speak(it) },
                voiceListeningEnabled = voiceListeningEnabled,
                latestScreenContext = if (screenMonitoringEnabled) latestScreenContext else "",
                brainStatus = brainState.status,
                brainBusy = brainState.busy || remoteBusy,
                onDraftChange = { draft = it }, onSend = ::sendMessage,
                onToggleListening = { if (voiceListeningEnabled) stopListening() else startListening() },
                modifier = Modifier.padding(padding)
            )
            RayTab.MEMORY -> MemoryScreen(
                memories = memories,
                onAdd = { text -> memories.add(0, store.addMemory(text)) },
                onRemove = { item -> store.removeMemory(item.id); memories.remove(item) },
                modifier = Modifier.padding(padding)
            )
            RayTab.SKILLS -> SkillsScreen(
                accessibilityEnabled = accessibilityEnabled,
                localAiState = brainState,
                voiceListeningEnabled = voiceListeningEnabled,
                screenMonitoringEnabled = screenMonitoringEnabled,
                onOpenAccessibilitySettings = ::openAccessibilitySettings,
                onRefreshAccessibilityStatus = ::refreshAccessibilityStatus,
                modifier = Modifier.padding(padding)
            )
            RayTab.SETTINGS -> SettingsScreen(
                voiceOutputEnabled = voiceOutputEnabled,
                onVoiceOutputChanged = {
                    voiceOutputEnabled = it
                    store.voiceOutputEnabled = it
                    if (!it) speechOutput.stop()
                },
                voiceStatus = speechOutputStatus,
                onTestVoice = { speechOutput.speak("สวัสดี ฉันคือ RAY AI นี่คือการทดสอบเสียงภาษาไทย") },
                voiceListeningEnabled = voiceListeningEnabled,
                onVoiceListeningChanged = { if (it) startListening() else stopListening() },
                localAiState = brainState,
                onDownloadLocalAi = { brain.downloadModel(allowMetered = false) },
                onDownloadLocalAiMobile = { brain.downloadModel(allowMetered = true) },
                onCancelLocalAiDownload = { brain.cancelDownload() },
                onLoadLocalAi = ::loadLocalAi,
                onDeleteLocalAi = ::deleteLocalAi,
                screenMonitoringEnabled = screenMonitoringEnabled,
                onScreenMonitoringChanged = ::setScreenMonitoring,
                accessibilityEnabled = accessibilityEnabled,
                onOpenAccessibilitySettings = ::openAccessibilitySettings,
                onRefreshAccessibilityStatus = ::refreshAccessibilityStatus,
                remoteSettings = remoteSettings,
                openAiKeyConfigured = openAiKeyConfigured,
                claudeKeyConfigured = claudeKeyConfigured,
                remoteStatus = remoteStatus,
                onRemoteModeChanged = { mode ->
                    remoteCoordinator.settingsStore.saveMode(mode)
                    remoteSettings = remoteCoordinator.settingsStore.load()
                    remoteStatus = "เลือกโหมด " + mode.label
                },
                onSaveOpenAiKey = { key ->
                    runCatching {
                        remoteCoordinator.keyVault.save(RayMultiAgentCoordinator.PROVIDER_OPENAI, key)
                        openAiKeyConfigured = true
                    }.exceptionOrNull()?.message
                },
                onRemoveOpenAiKey = {
                    remoteCoordinator.keyVault.remove(RayMultiAgentCoordinator.PROVIDER_OPENAI)
                    openAiKeyConfigured = false
                    remoteStatus = "ลบ OpenAI API key แล้ว"
                },
                onSaveClaudeKey = { key ->
                    runCatching {
                        remoteCoordinator.keyVault.save(RayMultiAgentCoordinator.PROVIDER_ANTHROPIC, key)
                        claudeKeyConfigured = true
                    }.exceptionOrNull()?.message
                },
                onRemoveClaudeKey = {
                    remoteCoordinator.keyVault.remove(RayMultiAgentCoordinator.PROVIDER_ANTHROPIC)
                    claudeKeyConfigured = false
                    remoteStatus = "ลบ Claude API key แล้ว"
                },
                onOpenAiModelChanged = { model ->
                    remoteCoordinator.settingsStore.saveOpenAiModel(model)
                    remoteSettings = remoteCoordinator.settingsStore.load()
                },
                onClaudeModelChanged = { model ->
                    remoteCoordinator.settingsStore.saveAnthropicModel(model)
                    remoteSettings = remoteCoordinator.settingsStore.load()
                },
                onRemoteScreenShareChanged = { enabled ->
                    remoteCoordinator.settingsStore.setShareScreenContext(enabled)
                    remoteSettings = remoteCoordinator.settingsStore.load()
                },
                onRemoteMemoryShareChanged = { enabled ->
                    remoteCoordinator.settingsStore.setShareMemories(enabled)
                    remoteSettings = remoteCoordinator.settingsStore.load()
                },
                onRemoteHistoryShareChanged = { enabled ->
                    remoteCoordinator.settingsStore.setShareConversationHistory(enabled)
                    remoteSettings = remoteCoordinator.settingsStore.load()
                },
                onClearChat = {
                    messages.clear()
                    store.clearMessages()
                    appendMessage(ChatMessage("assistant", "ล้างประวัติแชตแล้ว เริ่มบทสนทนาใหม่ได้เลย"))
                },
                modifier = Modifier.padding(padding)
            )
        }
    }
}

@Composable
private fun ChatScreen(
    messages: List<ChatMessage>, draft: String, speechStatus: String, voiceStatus: String,
    voiceListeningEnabled: Boolean, latestScreenContext: String,
    brainStatus: String, brainBusy: Boolean,
    onSpeakMessage: (String) -> Unit,
    onDraftChange: (String) -> Unit, onSend: (String) -> Unit, onToggleListening: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }
    Column(
        modifier = modifier.fillMaxSize().imePadding().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) { items(messages) { message -> ChatBubble(message, onSpeak = onSpeakMessage) } }
        Text(speechStatus, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp))
        Text(
            if (brainBusy) "สมอง AI: กำลังคิด..." else "สมอง AI: $brainStatus",
            style = MaterialTheme.typography.labelSmall,
            color = if (brainBusy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp)
        )
        Text("เสียงพูด: $voiceStatus", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp))
        if (latestScreenContext.isNotBlank()) {
            Text(
                latestScreenContext.take(220),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draft, onValueChange = onDraftChange, modifier = Modifier.weight(1f),
                placeholder = { Text("พิมพ์ข้อความถึง RAY...") }, maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onToggleListening, modifier = Modifier.size(48.dp)) {
                    Text(if (voiceListeningEnabled) "■" else "🎙", style = MaterialTheme.typography.titleLarge)
                }
                Text(if (voiceListeningEnabled) "หยุดฟัง" else "ฟังตลอด", style = MaterialTheme.typography.labelSmall)
            }
            Button(
                onClick = { onSend(draft) },
                enabled = !brainBusy,
                modifier = Modifier.height(54.dp)
            ) { Text(if (brainBusy) "คิดอยู่" else "ส่ง") }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessage, onSpeak: (String) -> Unit) {
    val isUser = message.role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(
                topStart = 18.dp, topEnd = 18.dp,
                bottomEnd = if (isUser) 5.dp else 18.dp,
                bottomStart = if (isUser) 18.dp else 5.dp
            ),
            modifier = Modifier.widthIn(max = 340.dp)
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(message.content, style = MaterialTheme.typography.bodyLarge)
                if (!isUser) {
                    TextButton(onClick = { onSpeak(message.content) }) { Text("ฟังอีกครั้ง") }
                }
            }
        }
    }
}

@Composable
private fun MemoryScreen(
    memories: List<SavedMemory>, onAdd: (String) -> Unit, onRemove: (SavedMemory) -> Unit,
    modifier: Modifier = Modifier
) {
    var draft by remember { mutableStateOf("") }
    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("ความจำในเครื่อง", style = MaterialTheme.typography.headlineSmall)
        Text("ข้อมูลจะถูกเก็บในพื้นที่ส่วนตัวของแอป และยังไม่ถูกส่งไปยังเซิร์ฟเวอร์",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draft, onValueChange = { draft = it }, modifier = Modifier.weight(1f),
                placeholder = { Text("เขียนสิ่งที่ต้องการให้ RAY จำ") }, maxLines = 3
            )
            Button(onClick = {
                if (draft.isNotBlank()) { onAdd(draft.trim()); draft = "" }
            }, modifier = Modifier.height(56.dp)) { Text("บันทึก") }
        }
        HorizontalDivider()
        if (memories.isEmpty()) Text("ยังไม่มีรายการความจำ")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(memories, key = { it.id }) { memory ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(memory.text, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onRemove(memory) }) { Text("ลบ") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SkillsScreen(
    accessibilityEnabled: Boolean,
    localAiState: LocalAiState,
    voiceListeningEnabled: Boolean,
    screenMonitoringEnabled: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onRefreshAccessibilityStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val skills = listOf(
        "สมอง AI ในเครื่อง" to when {
            localAiState.ready -> "พร้อมใช้งาน · สนทนาและวางคำสั่งพื้นฐานแบบออฟไลน์"
            localAiState.modelAvailable -> "ดาวน์โหลดโมเดลแล้ว · กดโหลดได้ใน Settings"
            localAiState.downloading -> "กำลังดาวน์โหลดโมเดล"
            else -> "ยังไม่ได้ติดตั้ง · ดาวน์โหลดได้ใน Settings"
        },
        "ระบบสำรองออฟไลน์" to "ทำงานด้วยกฎพื้นฐานเมื่อยังไม่ได้โหลดโมเดล AI",
        "ความจำในเครื่อง" to "พร้อมใช้งาน · บันทึกและลบข้อมูลได้",
        "รับเสียงต่อเนื่อง" to if (voiceListeningEnabled) "เปิดอยู่ · หยุดได้จาก Chat หรือการแจ้งเตือน" else "ปิดอยู่ · เปิดได้จาก Chat หรือ Settings",
        "ติดตามข้อความหน้าจอ" to if (screenMonitoringEnabled) "เปิดอยู่ · อ่านเฉพาะข้อความที่ Android เปิดเผย" else "ปิดอยู่ · เปิดได้จาก Settings",
        "อ่านข้อความออกเสียง" to "ขึ้นกับ Text-to-Speech และเสียงภาษาที่ติดตั้ง",
        "ค้นเว็บและข่าวสด" to "ยังไม่เปิดใช้",
        "เลือกกรอบและจำแนกภาพ" to "เพิ่มแล้ว · เลือกบริเวณหน้าจอ อ่านข้อความ และระบุหมวดวัตถุพื้นฐานในเครื่อง",
        "คำปลุก Hey RAY" to "ยังไม่เปิดใช้ · ต้องออกแบบตามข้อจำกัดแบตเตอรี่และไมโครโฟนของ Android",
        "ควบคุมแอปอื่น" to if (accessibilityEnabled) "เปิดใช้งานแล้ว · ใช้แถบ RAY ลอยบนหน้าจอ" else "ยังปิดอยู่ · ต้องเปิดสิทธิ์ Accessibility ด้วยตนเอง"
    )
    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Skills", style = MaterialTheme.typography.headlineSmall)
        Text("แต่ละความสามารถจะเปิดแยกกันได้ และต้องระบุสิทธิ์ที่ต้องใช้ก่อนเริ่มทำงาน",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ควบคุมแอปอื่น", fontWeight = FontWeight.SemiBold)
                Text(
                    if (accessibilityEnabled) "สิทธิ์เปิดอยู่ · แตะฟอง RAY ที่ลอยอยู่เหนือแอปอื่นเพื่อสั่งงาน"
                    else "ยังไม่ได้เปิดสิทธิ์ · RAY จะอ่านหน้าจอและแตะปุ่มได้เฉพาะเมื่อคุณเปิดสิทธิ์นี้และสั่งงานเอง",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onOpenAccessibilitySettings) { Text("ตั้งค่าสิทธิ์") }
                    TextButton(onClick = onRefreshAccessibilityStatus) { Text("ตรวจสอบ") }
                }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(skills) { (name, detail) ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Text(name, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    voiceOutputEnabled: Boolean, onVoiceOutputChanged: (Boolean) -> Unit,
    voiceStatus: String, onTestVoice: () -> Unit,
    voiceListeningEnabled: Boolean, onVoiceListeningChanged: (Boolean) -> Unit,
    localAiState: LocalAiState,
    onDownloadLocalAi: () -> Unit,
    onDownloadLocalAiMobile: () -> Unit,
    onCancelLocalAiDownload: () -> Unit,
    onLoadLocalAi: () -> Unit,
    onDeleteLocalAi: () -> Unit,
    screenMonitoringEnabled: Boolean, onScreenMonitoringChanged: (Boolean) -> Unit,
    accessibilityEnabled: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onRefreshAccessibilityStatus: () -> Unit,
    remoteSettings: RayRemoteSettings,
    openAiKeyConfigured: Boolean,
    claudeKeyConfigured: Boolean,
    remoteStatus: String,
    onRemoteModeChanged: (RayAiMode) -> Unit,
    onSaveOpenAiKey: (String) -> String?,
    onRemoveOpenAiKey: () -> Unit,
    onSaveClaudeKey: (String) -> String?,
    onRemoveClaudeKey: () -> Unit,
    onOpenAiModelChanged: (String) -> Unit,
    onClaudeModelChanged: (String) -> Unit,
    onRemoteScreenShareChanged: (Boolean) -> Unit,
    onRemoteMemoryShareChanged: (Boolean) -> Unit,
    onRemoteHistoryShareChanged: (Boolean) -> Unit,
    onClearChat: () -> Unit, modifier: Modifier = Modifier
) {
    var showClearDialog by remember { mutableStateOf(false) }
    var openAiKeyDraft by remember { mutableStateOf("") }
    var claudeKeyDraft by remember { mutableStateOf("") }
    var openAiModelDraft by remember(remoteSettings.openAiModel) { mutableStateOf(remoteSettings.openAiModel) }
    var claudeModelDraft by remember(remoteSettings.anthropicModel) { mutableStateOf(remoteSettings.anthropicModel) }
    var providerInputStatus by remember { mutableStateOf("") }
    var showDeleteModelDialog by remember { mutableStateOf(false) }
    var showMobileDownloadDialog by remember { mutableStateOf(false) }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("อ่านข้อความออกเสียง", fontWeight = FontWeight.SemiBold)
                    Text("ใช้เสียง Text-to-Speech ที่ติดตั้งใน Android",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = voiceOutputEnabled, onCheckedChange = onVoiceOutputChanged)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Text("ความเป็นส่วนตัว", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text("โหมด Local AI เก็บแชตและความจำไว้ในเครื่อง ส่วนโหมด OpenAI / Claude จะส่งเฉพาะข้อความที่จำเป็นตามตัวเลือกการแชร์")
                Text("เมื่อเปิดฟังต่อเนื่อง จะมีการแจ้งเตือนค้างและหยุดได้จากปุ่มหยุดฟัง การรู้จำเสียงอาจใช้อินเทอร์เน็ตตามบริการในเครื่อง",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("สมอง AI ในเครื่อง", fontWeight = FontWeight.SemiBold)
                Text(
                    "Qwen3-0.6B INT4 · ดาวน์โหลดประมาณ 345 MB · ใช้ GPU ก่อนและสลับ CPU อัตโนมัติเมื่อไดรเวอร์ไม่รองรับ · ใช้งานออฟไลน์ได้",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(localAiState.status, color = MaterialTheme.colorScheme.secondary)
                localAiState.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
                when {
                    localAiState.verifying -> {
                        Text("กำลังตรวจสอบขนาดและค่า SHA-256 ของโมเดล เพื่อป้องกันไฟล์เสีย")
                    }
                    localAiState.downloading -> {
                        Text("ดาวน์โหลดแล้ว " + localAiState.downloadProgress + "%")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = onCancelLocalAiDownload) { Text("ยกเลิกดาวน์โหลด") }
                            TextButton(onClick = { showMobileDownloadDialog = true }) {
                                Text("เปลี่ยนเป็นข้อมูลมือถือ")
                            }
                        }
                    }
                    localAiState.loading -> {
                        Text("กำลังเตรียมโมเดลใน RAM · อาจใช้เวลาสักครู่")
                    }
                    localAiState.ready -> {
                        Text("พร้อมสนทนาแบบออฟไลน์ · โหมดนี้ไม่ส่งคำถามไปยัง API ภายนอก")
                        TextButton(onClick = { showDeleteModelDialog = true }) { Text("ลบโมเดลเพื่อคืนพื้นที่") }
                    }
                    localAiState.modelAvailable -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onLoadLocalAi) { Text("โหลดสมอง AI") }
                            TextButton(onClick = { showDeleteModelDialog = true }) { Text("ลบโมเดล") }
                        }
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = { showMobileDownloadDialog = true }) {
                                Text("ดาวน์โหลดผ่านเครือข่ายที่ใช้อยู่")
                            }
                            TextButton(onClick = onDownloadLocalAi) {
                                Text("จำกัดการดาวน์โหลดไว้เฉพาะ Wi-Fi")
                            }
                        }
                    }
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("AI หลายค่าย", fontWeight = FontWeight.SemiBold)
                Text(
                    "เลือกให้ RAY ใช้ Local AI, OpenAI, Claude หรือให้ ChatGPT และ Claude ช่วยกันตรวจคำตอบ โหมด Local เป็นค่าเริ่มต้น",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                RayAiMode.entries.forEach { mode ->
                    if (remoteSettings.mode == mode) {
                        Button(onClick = { onRemoteModeChanged(mode) }, modifier = Modifier.fillMaxWidth()) {
                            Text("✓ " + mode.label)
                        }
                    } else {
                        TextButton(onClick = { onRemoteModeChanged(mode) }) {
                            Text(mode.label)
                        }
                    }
                }
                Text(remoteStatus, color = MaterialTheme.colorScheme.secondary)
                Text(
                    "OpenAI: " + if (openAiKeyConfigured) "บันทึก API key แล้ว" else "ยังไม่ได้ตั้งค่า API key",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = openAiKeyDraft,
                    onValueChange = { openAiKeyDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("OpenAI API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        providerInputStatus = onSaveOpenAiKey(openAiKeyDraft)
                            ?: "บันทึก OpenAI API key แบบเข้ารหัสแล้ว"
                        if (providerInputStatus.startsWith("บันทึก")) openAiKeyDraft = ""
                    }) { Text("บันทึก OpenAI key") }
                    if (openAiKeyConfigured) {
                        TextButton(onClick = onRemoveOpenAiKey) { Text("ลบ key") }
                    }
                }
                Text(
                    "Claude: " + if (claudeKeyConfigured) "บันทึก API key แล้ว" else "ยังไม่ได้ตั้งค่า API key",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = claudeKeyDraft,
                    onValueChange = { claudeKeyDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Claude API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        providerInputStatus = onSaveClaudeKey(claudeKeyDraft)
                            ?: "บันทึก Claude API key แบบเข้ารหัสแล้ว"
                        if (providerInputStatus.startsWith("บันทึก")) claudeKeyDraft = ""
                    }) { Text("บันทึก Claude key") }
                    if (claudeKeyConfigured) {
                        TextButton(onClick = onRemoveClaudeKey) { Text("ลบ key") }
                    }
                }
                OutlinedTextField(
                    value = openAiModelDraft,
                    onValueChange = { openAiModelDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("OpenAI model ID") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = claudeModelDraft,
                    onValueChange = { claudeModelDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Claude model ID") },
                    singleLine = true
                )
                TextButton(onClick = {
                    onOpenAiModelChanged(openAiModelDraft)
                    onClaudeModelChanged(claudeModelDraft)
                    providerInputStatus = "บันทึกชื่อโมเดลแล้ว"
                }) { Text("บันทึกชื่อโมเดล") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("อนุญาตแชร์ข้อความหน้าจอ")
                        Text("ปิดไว้เป็นค่าเริ่มต้น", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = remoteSettings.shareScreenContext,
                        onCheckedChange = onRemoteScreenShareChanged
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("อนุญาตแชร์ความจำ")
                        Text("ปิดไว้เป็นค่าเริ่มต้น", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = remoteSettings.shareMemories,
                        onCheckedChange = onRemoteMemoryShareChanged
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("อนุญาตแชร์ประวัติแชต")
                        Text("ส่งเฉพาะ 8 ข้อความล่าสุด เมื่อเปิดใช้งาน", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = remoteSettings.shareConversationHistory,
                        onCheckedChange = onRemoteHistoryShareChanged
                    )
                }
                if (providerInputStatus.isNotBlank()) {
                    Text(providerInputStatus, color = MaterialTheme.colorScheme.secondary)
                }
                Text(
                    "API key ถูกเข้ารหัสด้วย Android Keystore ก่อนเก็บในเครื่อง คำขอ AI ภายนอกอาจมีค่าใช้จ่ายตามผู้ให้บริการ การใช้โหมดร่วมมือเรียก OpenAI สองครั้งและ Claude หนึ่งครั้งต่อคำขอ",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("ฟังคำสั่งเสียงต่อเนื่อง", fontWeight = FontWeight.SemiBold)
                    Text(
                        "เปิดครั้งเดียวแล้วพูดคำสั่งได้เลย ไม่ต้องกดส่ง ระบบจะแสดงการแจ้งเตือนค้างขณะใช้ไมโครโฟน",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = voiceListeningEnabled, onCheckedChange = onVoiceListeningChanged)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("ติดตามข้อความบนหน้าจออัตโนมัติ", fontWeight = FontWeight.SemiBold)
                    Text(
                        "อ่านข้อความที่ Android เปิดเผยเมื่อหน้าแอปเปลี่ยน ข้อมูลอยู่ในเครื่อง โหมดนี้อาจใช้แบตเตอรี่เพิ่ม",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = screenMonitoringEnabled, onCheckedChange = onScreenMonitoringChanged)
            }
        }
        Text(
            "สถานะไมโครโฟน: ${if (voiceListeningEnabled) "กำลังฟังต่อเนื่อง" else "ปิดอยู่"}",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text("สถานะเสียงพูด: $voiceStatus", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onTestVoice) { Text("ทดลองเสียงภาษาไทย") }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("สิทธิ์ควบคุมแอปอื่น", fontWeight = FontWeight.SemiBold)
                Text(
                    if (accessibilityEnabled) "เปิดใช้งานแล้ว · จะมีฟอง RAY ลอยบนแอปอื่น"
                    else "ปิดอยู่ · ต้องเปิดเองใน Android Accessibility Settings",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "สิทธิ์นี้อ่านข้อความที่แอปเปิดเผย จับภาพหน้าจอเมื่อคุณสั่ง และแตะหรือพิมพ์แทนคุณได้ ใช้เฉพาะแอปที่ไว้วางใจและปิดสิทธิ์ได้ทุกเมื่อ",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onOpenAccessibilitySettings) { Text("ตั้งค่าสิทธิ์") }
                    TextButton(onClick = onRefreshAccessibilityStatus) { Text("ตรวจสอบอีกครั้ง") }
                }
            }
        }
        Button(onClick = { showClearDialog = true }) { Text("ล้างประวัติแชต") }
    }
    if (showMobileDownloadDialog) {
        AlertDialog(
            onDismissRequest = { showMobileDownloadDialog = false },
            title = { Text("ดาวน์โหลดผ่านเครือข่ายปัจจุบัน?") },
            text = {
                Text(
                    "ไฟล์โมเดลมีขนาดประมาณ 345 MB หากกำลังใช้ข้อมูลมือถือจะใช้ดาต้าปริมาณมากและอาจมีค่าใช้จ่าย ยืนยันเพื่ออนุญาตให้ RAY ดาวน์โหลดผ่าน Wi-Fi หรือข้อมูลมือถือที่เชื่อมต่ออยู่"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showMobileDownloadDialog = false
                    onDownloadLocalAiMobile()
                }) { Text("ยืนยันใช้เครือข่ายปัจจุบัน") }
            },
            dismissButton = {
                TextButton(onClick = { showMobileDownloadDialog = false }) { Text("ยกเลิก") }
            }
        )
    }
    if (showDeleteModelDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteModelDialog = false },
            title = { Text("ลบโมเดล AI ออกจากเครื่อง?") },
            text = { Text("ไฟล์โมเดล INT4 ประมาณ 328 MiB และไฟล์รุ่นเก่าที่เหลืออยู่จะถูกลบ แชตและความจำของคุณจะยังคงอยู่") },
            confirmButton = {
                TextButton(onClick = { onDeleteLocalAi(); showDeleteModelDialog = false }) { Text("ลบโมเดล") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteModelDialog = false }) { Text("ยกเลิก") }
            }
        )
    }
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("ล้างประวัติแชต?") },
            text = { Text("ข้อความสนทนาที่เก็บไว้ในแอปจะถูกลบ แต่รายการความจำจะไม่ถูกลบ") },
            confirmButton = {
                TextButton(onClick = { onClearChat(); showClearDialog = false }) { Text("ล้างประวัติ") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("ยกเลิก") }
            }
        )
    }
}
