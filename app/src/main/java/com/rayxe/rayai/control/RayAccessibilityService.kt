package com.rayxe.rayai.control

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.abs

/**
 * User-enabled app-control service.
 *
 * It does not inspect screen events passively. It reads a foreground app only after a
 * direct command from the visible RAY floating panel.
 */
class RayAccessibilityService : AccessibilityService() {
    private lateinit var windowManager: WindowManager
    private var bubble: TextView? = null
    private var panel: LinearLayout? = null
    private var statusView: TextView? = null
    private var inputView: EditText? = null
    private var confirmArea: LinearLayout? = null
    private var confirmText: TextView? = null
    private var pending: PendingAction? = null
    private var controlReceiver: BroadcastReceiver? = null
    private val screenHandler = Handler(Looper.getMainLooper())
    private var lastScreenReadAt = 0L
    private var screenReadPending = false
    private var screenToggleButton: Button? = null
    private val screenReadRunnable = Runnable {
        screenReadPending = false
        captureScreenContext()
    }

    private sealed interface PendingAction {
        data class Tap(val target: String) : PendingAction
        data class Type(val value: String) : PendingAction
    }

    companion object {
        fun isEnabled(context: android.content.Context): Boolean {
            val configured = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            val expected = ComponentName(context, RayAccessibilityService::class.java).flattenToString()
            return configured.split(':').any { it.equals(expected, ignoreCase = true) }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        registerControlReceiver()
        showBubble()
        if (isScreenMonitoringEnabled()) scheduleScreenRead(force = true)
    }

    /** Screen text is sampled only after the user explicitly enables monitoring. */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val item = event ?: return
        if (!isScreenMonitoringEnabled()) return
        when (item.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED,
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_FOCUSED -> scheduleScreenRead()
        }
    }

    override fun onInterrupt() {
        cancelPending()
    }

    override fun onDestroy() {
        cancelPending()
        screenHandler.removeCallbacks(screenReadRunnable)
        controlReceiver?.let { runCatching { unregisterReceiver(it) } }
        controlReceiver = null
        if (this::windowManager.isInitialized) {
            removeOverlay(panel)
            removeOverlay(bubble)
        }
        panel = null
        bubble = null
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radiusDp: Float = 16f): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp.toInt()).toFloat()
        }

    private fun overlayLayout(
        width: Int,
        height: Int,
        flags: Int,
        gravityValue: Int
    ) = WindowManager.LayoutParams(
        width,
        height,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        flags,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = gravityValue
    }

    private fun showBubble() {
        if (bubble != null) return
        val view = TextView(this).apply {
            text = "RAY"
            textSize = 15f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            background = rounded(0xFF8065E8.toInt(), 28f)
            elevation = dp(8).toFloat()
            contentDescription = "เปิดแถบควบคุม RAY AI"
        }
        val params = overlayLayout(
            dp(58),
            dp(58),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            Gravity.TOP or Gravity.END
        ).apply {
            x = dp(12)
            y = dp(220)
        }
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        val touchSlop = android.view.ViewConfiguration.get(this).scaledTouchSlop
        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) moved = true
                    if (moved) {
                        params.x = (startX - dx.toInt()).coerceAtLeast(0)
                        params.y = (startY + dy.toInt()).coerceAtLeast(dp(48))
                        runCatching { windowManager.updateViewLayout(view, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) togglePanel()
                    true
                }
                else -> true
            }
        }
        try {
            windowManager.addView(view, params)
            bubble = view
        } catch (_: RuntimeException) {
            bubble = null
        }
    }

    private fun togglePanel() {
        if (panel == null) showPanel() else hidePanel()
    }

    private fun showPanel() {
        if (panel != null) return
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(0xF21B2030.toInt(), 18f)
            elevation = dp(12).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "RAY AI · ควบคุมแอป"
            textSize = 15f
            setTextColor(0xFFFFFFFF.toInt())
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val close = makeButton("ปิด") { hidePanel() }
        header.addView(title, LinearLayout.LayoutParams(0, dp(42), 1f))
        header.addView(close, LinearLayout.LayoutParams(dp(62), dp(40)))
        root.addView(header)

        val note = TextView(this).apply {
            text = "สั่งได้ เช่น เปิด YouTube · อ่านหน้าจอ · แตะ ค้นหา · เลื่อนลง"
            textSize = 12f
            setTextColor(0xFFCBD1E0.toInt())
            setPadding(0, dp(4), 0, dp(8))
        }
        root.addView(note)

        val edit = EditText(this).apply {
            hint = "พิมพ์คำสั่งถึง RAY..."
            textSize = 14f
            minLines = 1
            maxLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF9BA4B8.toInt())
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(0xFF30384B.toInt(), 10f)
        }
        inputView = edit
        root.addView(edit, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(4))
        }
        actions.addView(makeButton("ส่ง") { runInputCommand() }, LinearLayout.LayoutParams(0, dp(42), 1f))
        val monitorButton = makeButton(if (isScreenMonitoringEnabled()) "หยุดอ่านจอ" else "อ่านจอตลอด") {
            setScreenMonitoringEnabled(!isScreenMonitoringEnabled())
        }
        screenToggleButton = monitorButton
        actions.addView(monitorButton, LinearLayout.LayoutParams(0, dp(42), 1.3f))
        actions.addView(makeButton("อ่านตอนนี้") { setStatus(readVisibleText()) }, LinearLayout.LayoutParams(0, dp(42), 1.1f))
        root.addView(actions)

        val confirm = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, 0)
            visibility = View.GONE
        }
        val confirmLabel = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFFFFE3A3.toInt())
        }
        confirmText = confirmLabel
        confirm.addView(confirmLabel)
        val confirmButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        confirmButtons.addView(
            makeButton("ยืนยัน") { runPendingAction() },
            LinearLayout.LayoutParams(0, dp(42), 1f)
        )
        confirmButtons.addView(
            makeButton("ยกเลิก") { cancelPending() },
            LinearLayout.LayoutParams(0, dp(42), 1f)
        )
        confirm.addView(confirmButtons)
        confirmArea = confirm
        root.addView(confirm)

        val status = TextView(this).apply {
            text = if (isScreenMonitoringEnabled()) "พร้อมรับคำสั่ง · เปิดติดตามข้อความบนหน้าจออยู่" else "พร้อมรับคำสั่ง · ติดตามหน้าจอปิดอยู่"
            textSize = 12f
            setTextColor(0xFFD5D9E4.toInt())
            setPadding(0, dp(8), 0, 0)
        }
        statusView = status
        root.addView(status)

        val panelWidth = minOf(dp(340), resources.displayMetrics.widthPixels - dp(24))
        val params = overlayLayout(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ).apply {
            y = dp(84)
        }
        try {
            windowManager.addView(root, params)
            panel = root
        } catch (_: RuntimeException) {
            panel = null
            setStatus("เปิดแถบควบคุมไม่สำเร็จ")
        }
    }

    private fun makeButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 12f
            isAllCaps = false
            setOnClickListener { action() }
        }

    private fun hidePanel() {
        removeOverlay(panel)
        panel = null
        statusView = null
        inputView = null
        confirmArea = null
        confirmText = null
        screenToggleButton = null
    }

    private fun removeOverlay(view: View?) {
        if (view != null) runCatching { windowManager.removeView(view) }
    }

    private fun setStatus(message: String) {
        statusView?.text = message
        if (message.isNotBlank()) {
            sendBroadcast(
                RayControlContract.intent(this, RayControlContract.ACTION_RESULT)
                    .putExtra(RayControlContract.EXTRA_TEXT, message)
            )
        }
    }

    private fun registerControlReceiver() {
        if (controlReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    RayControlContract.ACTION_COMMAND -> {
                        val command = intent.getStringExtra(RayControlContract.EXTRA_TEXT).orEmpty()
                        val source = intent.getStringExtra(RayControlContract.EXTRA_SOURCE).orEmpty()
                        if (command.isBlank()) return
                        if (source == "voice" && panel == null) showPanel()
                        if (!processCommand(command)) {
                            setStatus("ยังไม่เข้าใจคำสั่งนี้: \"$command\" · ลองเปิดแอป อ่านหน้าจอ แตะ พิมพ์ หรือเลื่อน")
                        }
                    }
                    RayControlContract.ACTION_SCREEN_MONITORING_STATUS -> {
                        val enabled = intent.getBooleanExtra(RayControlContract.EXTRA_ENABLED, false)
                        if (enabled) scheduleScreenRead(force = true) else {
                            screenHandler.removeCallbacks(screenReadRunnable)
                            screenReadPending = false
                        }
                        updatePanelMonitoringLabel()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(RayControlContract.ACTION_COMMAND)
            addAction(RayControlContract.ACTION_SCREEN_MONITORING_STATUS)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        controlReceiver = receiver
    }

    private fun isScreenMonitoringEnabled(): Boolean =
        getSharedPreferences(RayControlContract.PREFS, MODE_PRIVATE)
            .getBoolean(RayControlContract.KEY_SCREEN_MONITORING, false)

    private fun setScreenMonitoringEnabled(enabled: Boolean) {
        getSharedPreferences(RayControlContract.PREFS, MODE_PRIVATE)
            .edit().putBoolean(RayControlContract.KEY_SCREEN_MONITORING, enabled).apply()
        if (enabled) {
            setStatus("เปิดอ่านข้อความบนหน้าจออัตโนมัติแล้ว · ปิดได้ทุกเมื่อจาก RAY")
            scheduleScreenRead(force = true)
        } else {
            screenHandler.removeCallbacks(screenReadRunnable)
            screenReadPending = false
            setStatus("หยุดติดตามหน้าจอแล้ว")
        }
        updatePanelMonitoringLabel()
        sendBroadcast(
            RayControlContract.intent(this, RayControlContract.ACTION_SCREEN_MONITORING_STATUS)
                .putExtra(RayControlContract.EXTRA_ENABLED, enabled)
        )
    }

    private fun updatePanelMonitoringLabel() {
        screenToggleButton?.text = if (isScreenMonitoringEnabled()) "หยุดอ่านจอ" else "อ่านจอตลอด"
    }

    private fun scheduleScreenRead(force: Boolean = false) {
        if (!isScreenMonitoringEnabled() || screenReadPending) return
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastScreenReadAt < 900L) return
        screenReadPending = true
        screenHandler.postDelayed(screenReadRunnable, 300L)
    }

    private fun captureScreenContext() {
        if (!isScreenMonitoringEnabled()) return
        lastScreenReadAt = SystemClock.elapsedRealtime()
        val contextText = readVisibleText()
        if (contextText.startsWith("ยังอ่านหน้าจอไม่ได้") ||
            contextText.startsWith("ไม่พบข้อความ") ||
            contextText == "กำลังอยู่ในหน้า RAY AI"
        ) return

        val prefs = getSharedPreferences(RayControlContract.PREFS, MODE_PRIVATE)
        val previous = prefs.getString(RayControlContract.KEY_LAST_SCREEN_TEXT, null)
        if (contextText != previous) {
            prefs.edit()
                .putString(RayControlContract.KEY_LAST_SCREEN_TEXT, contextText)
                .putLong(RayControlContract.KEY_LAST_SCREEN_AT, System.currentTimeMillis())
                .apply()
            sendBroadcast(
                RayControlContract.intent(this, RayControlContract.ACTION_SCREEN_CONTEXT)
                    .putExtra(RayControlContract.EXTRA_TEXT, contextText)
            )
        }
    }

    private fun runInputCommand() {
        val command = inputView?.text?.toString()?.trim().orEmpty()
        if (command.isBlank()) {
            setStatus("พิมพ์คำสั่งก่อน")
            return
        }
        if (!processCommand(command)) setStatus("คำสั่งนี้ยังไม่รองรับในรุ่นนี้")
    }

    private fun processCommand(command: String): Boolean {
        return when (val parsed = RayCommandParser.parse(command)) {
            is RayDeviceCommand.OpenApp -> {
                openApp(parsed.name)
                true
            }
            is RayDeviceCommand.CloseCurrent -> {
                val ok = performGlobalAction(GLOBAL_ACTION_HOME)
                setStatus(
                    if (ok) {
                        if (parsed.target.isNullOrBlank()) "ออกจากหน้าปัจจุบันแล้ว · Android ไม่อนุญาตให้บังคับปิดโปรเซสของแอปอื่น"
                        else "ออกจากหน้าแอปแล้ว · Android ไม่อนุญาตให้บังคับปิดแอปอื่น"
                    } else "Android ไม่รับคำสั่งกลับหน้าหลัก"
                )
                true
            }
            RayDeviceCommand.Back -> {
                val ok = performGlobalAction(GLOBAL_ACTION_BACK)
                setStatus(if (ok) "ย้อนกลับแล้ว" else "Android ไม่รับคำสั่งย้อนกลับ")
                true
            }
            RayDeviceCommand.Home -> {
                val ok = performGlobalAction(GLOBAL_ACTION_HOME)
                setStatus(if (ok) "กลับหน้าหลักแล้ว" else "Android ไม่รับคำสั่งหน้าหลัก")
                true
            }
            RayDeviceCommand.ReadScreen -> {
                setStatus(readVisibleText())
                true
            }
            RayDeviceCommand.StartScreenMonitoring -> {
                setScreenMonitoringEnabled(true)
                true
            }
            RayDeviceCommand.StopScreenMonitoring -> {
                setScreenMonitoringEnabled(false)
                true
            }
            RayDeviceCommand.ScrollDown -> {
                setStatus(scrollScreen(forward = true))
                true
            }
            RayDeviceCommand.ScrollUp -> {
                setStatus(scrollScreen(forward = false))
                true
            }
            is RayDeviceCommand.Tap -> {
                if (isSensitiveTarget(parsed.target)) {
                    setStatus("RAY บล็อกการแตะปุ่มที่เกี่ยวกับการจ่ายเงิน ซื้อ โอน ลบ หรือความปลอดภัยของบัญชี")
                } else {
                    pending = PendingAction.Tap(parsed.target)
                    val warning = if (isExternalCommitTarget(parsed.target)) {
                        "กำลังจะกด “${parsed.target}” ซึ่งอาจส่งหรือเผยแพร่ข้อมูล โปรดตรวจข้อความและไฟล์ก่อนยืนยัน"
                    } else {
                        "กำลังจะค้นหาและแตะ “${parsed.target}” บนแอปที่เปิดอยู่"
                    }
                    askForConfirmation(warning)
                }
                true
            }
            is RayDeviceCommand.Type -> {
                if (parsed.text.isBlank()) {
                    setStatus("ระบุข้อความที่ต้องการพิมพ์")
                } else {
                    pending = PendingAction.Type(parsed.text)
                    askForConfirmation("กำลังจะพิมพ์ข้อความนี้ลงในช่องที่กำลังเลือกอยู่")
                }
                true
            }
            RayDeviceCommand.Stop -> {
                cancelPending()
                setStatus("ยกเลิกรายการที่รออยู่แล้ว")
                true
            }
            null -> false
        }
    }

    private fun isSensitiveTarget(value: String): Boolean {
        val text = value.lowercase(Locale.ROOT)
        val blocked = listOf(
            "จ่าย", "ชำระ", "pay", "ซื้อ", "buy", "purchase", "โอน", "transfer",
            "ลบ", "delete", "remove", "รหัสผ่าน", "password", "otp", "pin",
            "เปลี่ยนรหัส", "security", "ความปลอดภัย", "บัญชีผู้ใช้"
        )
        return blocked.any { text.contains(it) }
    }

    private fun isExternalCommitTarget(value: String): Boolean {
        val text = value.lowercase(Locale.ROOT)
        return listOf("ส่ง", "send", "submit", "โพสต์", "post", "แชร์", "share", "เผยแพร่", "publish")
            .any { text.contains(it) }
    }

    private fun openApp(query: String) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = try {
            packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_DEFAULT_ONLY)
                .map { info ->
                    info.activityInfo.packageName to info.loadLabel(packageManager).toString()
                }
                .distinctBy { it.first }
        } catch (_: RuntimeException) {
            emptyList()
        }
        val needle = query.lowercase(Locale.ROOT)
        val found = matches.filter { (pkg, label) ->
            label.lowercase(Locale.ROOT).contains(needle) || pkg.lowercase(Locale.ROOT).contains(needle)
        }
        val exact = found.filter { it.second.equals(query, ignoreCase = true) }
        val candidates = if (exact.isNotEmpty()) exact else found
        if (candidates.size != 1) {
            val names = candidates.take(5).joinToString(", ") { it.second }
            setStatus(
                if (candidates.isEmpty()) "ไม่พบแอป “$query”"
                else "พบหลายแอป: $names · พิมพ์ชื่อให้ชัดขึ้น"
            )
            return
        }
        val packageName = candidates.first().first
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch == null) {
            setStatus("แอปนี้ไม่มีหน้าสำหรับเปิดโดยตรง")
            return
        }
        try {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launch)
            setStatus("กำลังเปิด ${candidates.first().second}")
        } catch (_: RuntimeException) {
            setStatus("เปิดแอปนี้ไม่สำเร็จ")
        }
    }

    private fun askForConfirmation(message: String) {
        confirmText?.text = "$message\nกด “ยืนยัน” เมื่อแน่ใจ หรือ “ยกเลิก” เพื่อไม่ทำรายการ"
        confirmArea?.visibility = View.VISIBLE
        setStatus("รอการยืนยันจากคุณ")
    }

    private fun cancelPending() {
        pending = null
        confirmArea?.visibility = View.GONE
        setStatus("ยกเลิกรายการแล้ว")
    }

    private fun runPendingAction() {
        val action = pending ?: return
        pending = null
        confirmArea?.visibility = View.GONE
        when (action) {
            is PendingAction.Tap -> setStatus(tapVisibleText(action.target))
            is PendingAction.Type -> setStatus(typeIntoFocusedField(action.value))
        }
    }

    private fun activeAppRoot(): AccessibilityNodeInfo? {
        return try {
            val appWindows = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            val window = appWindows.firstOrNull { it.isFocused }
                ?: appWindows.firstOrNull { it.isActive }
                ?: appWindows.firstOrNull()
            window?.root
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun visibleNodes(root: AccessibilityNodeInfo, limit: Int = 160): List<AccessibilityNodeInfo> {
        val result = ArrayList<AccessibilityNodeInfo>()
        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && result.size < limit) {
            val node = queue.removeFirst()
            result.add(node)
            for (index in 0 until node.childCount) {
                val child = try { node.getChild(index) } catch (_: RuntimeException) { null }
                if (child != null) queue.add(child)
            }
        }
        return result
    }

    private fun readVisibleText(): String {
        val root = activeAppRoot() ?: return "ยังอ่านหน้าจอไม่ได้ ลองเปิดแอปที่ต้องการก่อน"
        if (root.packageName?.toString() == packageName) return "กำลังอยู่ในหน้า RAY AI"
        val items = LinkedHashSet<String>()
        visibleNodes(root).forEach { node ->
            if (!node.isVisibleToUser || node.isPassword) return@forEach
            val text = node.text?.toString()?.trim().orEmpty()
            val description = node.contentDescription?.toString()?.trim().orEmpty()
            if (text.isNotBlank() && text.length < 180) items.add(text)
            if (description.isNotBlank() && description.length < 120) items.add(description)
        }
        val result = items.take(24).joinToString(" · ")
        return if (result.isBlank()) "ไม่พบข้อความที่อ่านได้บนหน้าจอนี้"
        else "ข้อความบนหน้าจอ: " + result.take(1100)
    }

    private fun tapVisibleText(target: String): String {
        val root = activeAppRoot() ?: return "ไม่พบแอปที่เปิดอยู่ให้ควบคุม"
        val needle = target.lowercase(Locale.ROOT)
        val matches = visibleNodes(root).filter { node ->
            if (!node.isVisibleToUser || node.isPassword) return@filter false
            val text = node.text?.toString().orEmpty().lowercase(Locale.ROOT)
            val desc = node.contentDescription?.toString().orEmpty().lowercase(Locale.ROOT)
            text == needle || desc == needle || text.contains(needle) || desc.contains(needle)
        }.sortedBy { node ->
            val text = node.text?.toString().orEmpty()
            if (text.equals(target, ignoreCase = true)) 0 else text.length
        }
        val matched = matches.firstOrNull() ?: return "ไม่พบข้อความ “$target” บนหน้าจอ"
        var candidate: AccessibilityNodeInfo? = matched
        while (candidate != null) {
            if (candidate.isClickable && candidate.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return "แตะ “$target” แล้ว"
            }
            candidate = candidate.parent
        }
        if (matched.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return "แตะ “$target” แล้ว"
        return "พบ “$target” แต่แอปไม่อนุญาตให้แตะรายการนี้"
    }

    private fun typeIntoFocusedField(value: String): String {
        val root = activeAppRoot() ?: return "ไม่พบแอปที่เปิดอยู่ให้ควบคุม"
        val node = try {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        } catch (_: RuntimeException) {
            null
        } ?: return "แตะช่องข้อความในแอปก่อน แล้วจึงสั่ง RAY ให้พิมพ์"
        val fieldInfo = listOf(
            node.hintText?.toString().orEmpty(),
            node.viewIdResourceName.orEmpty(),
            node.contentDescription?.toString().orEmpty()
        ).joinToString(" ").lowercase(Locale.ROOT)
        val sensitiveField = node.isPassword || listOf(
            "password", "passcode", "otp", "verification", "รหัสผ่าน", "รหัสยืนยัน", "รหัส otp"
        ).any { fieldInfo.contains(it) }
        if (sensitiveField) return "RAY จะไม่พิมพ์ลงในช่องรหัสผ่านหรือรหัสยืนยัน"
        if (!node.isEditable) return "ช่องที่เลือกอยู่ไม่ใช่ช่องข้อความ"
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return if (ok) "พิมพ์ข้อความแล้ว" else "แอปไม่อนุญาตให้แก้ไขช่องนี้"
    }

    private fun scrollScreen(forward: Boolean): String {
        val root = activeAppRoot() ?: return "ไม่พบแอปที่เปิดอยู่ให้ควบคุม"
        val scrollable = visibleNodes(root).firstOrNull { it.isVisibleToUser && it.isScrollable }
            ?: return "ไม่พบพื้นที่ที่เลื่อนได้บนหน้าจอ"
        val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        return if (scrollable.performAction(action)) {
            if (forward) "เลื่อนลงแล้ว" else "เลื่อนขึ้นแล้ว"
        } else "แอปไม่รับคำสั่งเลื่อนหน้าจอ"
    }

}
