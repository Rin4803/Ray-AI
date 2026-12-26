package com.rayxe.rayai.ui

import android.Manifest
import android.content.Intent
import android.provider.Settings
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.rayxe.rayai.control.RayAccessibilityService
import com.rayxe.rayai.core.AssistantEngine
import com.rayxe.rayai.data.ChatMessage
import com.rayxe.rayai.data.LocalStore
import com.rayxe.rayai.data.SavedMemory
import com.rayxe.rayai.voice.SpeechInput
import com.rayxe.rayai.voice.SpeechOutput

private enum class RayTab(val title: String, val symbol: String) {
    CHAT("Chat", "◉"), MEMORY("Memory", "▤"), SKILLS("Skills", "◇"), SETTINGS("Settings", "⚙")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RayApp() {
    val context = LocalContext.current
    val store = remember { LocalStore(context) }
    val engine = remember { AssistantEngine() }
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
    var draft by remember { mutableStateOf("") }
    var speechStatus by remember { mutableStateOf("ไมโครโฟนปิดอยู่") }
    var speechOutputStatus by remember { mutableStateOf("กำลังเตรียมระบบเสียง...") }
    val speechInput = remember {
        SpeechInput(context, onResult = { draft = it }, onStatus = { speechStatus = it })
    }
    val speechOutput = remember { SpeechOutput(context) { speechOutputStatus = it } }

    DisposableEffect(Unit) {
        onDispose {
            speechInput.close()
            speechOutput.close()
        }
    }

    val microphonePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) speechInput.start() else speechStatus = "ไม่ได้รับอนุญาตให้ใช้ไมโครโฟน"
    }

    fun openAccessibilitySettings() {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun refreshAccessibilityStatus() {
        accessibilityEnabled = RayAccessibilityService.isEnabled(context)
    }

    fun startListening() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) speechInput.start()
        else microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun appendMessage(message: ChatMessage) {
        messages.add(message)
        while (messages.size > 120) messages.removeAt(0)
        store.saveMessages(messages.toList())
    }

    fun sendMessage(raw: String) {
        val text = raw.trim()
        if (text.isBlank()) return
        appendMessage(ChatMessage("user", text))
        val answer = engine.reply(text, memories.size)
        appendMessage(ChatMessage("assistant", answer))
        if (voiceOutputEnabled) speechOutput.speak(answer)
        draft = ""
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
                onDraftChange = { draft = it }, onSend = ::sendMessage, onListen = ::startListening,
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
                accessibilityEnabled = accessibilityEnabled,
                onOpenAccessibilitySettings = ::openAccessibilitySettings,
                onRefreshAccessibilityStatus = ::refreshAccessibilityStatus,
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
    onSpeakMessage: (String) -> Unit,
    onDraftChange: (String) -> Unit, onSend: (String) -> Unit, onListen: () -> Unit,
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
        Text("เสียงพูด: $voiceStatus", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp))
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
                IconButton(onClick = onListen, modifier = Modifier.size(48.dp)) {
                    Text("🎙", style = MaterialTheme.typography.titleLarge)
                }
                Text("พูด", style = MaterialTheme.typography.labelSmall)
            }
            Button(onClick = { onSend(draft) }, modifier = Modifier.height(54.dp)) { Text("ส่ง") }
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
    onOpenAccessibilitySettings: () -> Unit,
    onRefreshAccessibilityStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val skills = listOf(
        "สนทนาออฟไลน์" to "พร้อมใช้งาน · ตอบด้วยกฎพื้นฐาน ไม่ใช่ LLM",
        "ความจำในเครื่อง" to "พร้อมใช้งาน · บันทึกและลบข้อมูลได้",
        "รับเสียงเมื่อกดปุ่ม" to "ต้องอนุญาตไมโครโฟน · ขึ้นกับบริการรู้จำเสียงในเครื่อง",
        "อ่านข้อความออกเสียง" to "ขึ้นกับ Text-to-Speech และเสียงภาษาที่ติดตั้ง",
        "ค้นเว็บและข่าวสด" to "ยังไม่เปิดใช้",
        "แปลข้อความบนหน้าจอ" to "ยังไม่เปิดใช้",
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
    accessibilityEnabled: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onRefreshAccessibilityStatus: () -> Unit,
    onClearChat: () -> Unit, modifier: Modifier = Modifier
) {
    var showClearDialog by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                Text("รุ่นนี้เก็บแชตและความจำไว้ในพื้นที่ส่วนตัวของแอป ไม่มีการอัปโหลดเนื้อหาแชต")
                Text("การรับเสียงจะเริ่มเมื่อกดปุ่มไมโครโฟนเท่านั้น",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("สถานะเสียง: $voiceStatus", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    "สิทธิ์นี้อ่านข้อความบนหน้าจอและแตะหรือพิมพ์แทนคุณได้ อย่าเปิดให้แอปที่ไม่ไว้วางใจ และปิดสิทธิ์ได้ทุกเมื่อ",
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
