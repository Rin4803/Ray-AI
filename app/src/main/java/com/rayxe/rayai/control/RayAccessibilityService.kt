package com.rayxe.rayai.control

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Path
import android.graphics.PointF
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.text.Editable
import android.text.TextWatcher
import android.view.Display
import android.util.DisplayMetrics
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
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale
import androidx.core.content.ContextCompat
import kotlin.math.abs
import java.io.File
import java.util.concurrent.Executors
import com.googlecode.tesseract.android.TessBaseAPI
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions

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
    private var appPickerContainer: LinearLayout? = null
    private var appPickerList: LinearLayout? = null
    private var appPickerCandidates: List<LauncherCandidate> = emptyList()
    private var regionSelector: RayRegionSelectorView? = null
    private var pendingRegionLabels: String? = null
    private var isRegionOcrPending = false
    private var lastSelectedPoint: PointF? = null
    private var selectedRegionPackage: String? = null
    private var selectedRegionAt = 0L
    private var activePlan: List<String>? = null
    private var activePlanGoal: String = ""
    private var activePlanIndex: Int = 0
    private var planExecutingStep = false
    private var planWaitingForConfirmation = false
    private var adaptiveAgent = false
    private var agentStepCount = 0
    private var statusVersion: Long = 0L
    private val planAdvanceRunnable = Runnable { runNextPlanStep() }
    private val ocrExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "ray-screen-ocr").apply { isDaemon = true }
    }
    private val ocrDownloads = LinkedHashMap<Long, String>()
    private var pendingOcrBitmap: Bitmap? = null
    private val ocrDownloadPoll = Runnable { pollOcrDownloads() }
    private val screenReadRunnable = Runnable {
        screenReadPending = false
        captureScreenContext()
    }

    private sealed interface PendingAction {
        data class Tap(val target: String) : PendingAction
        data class Type(val value: String, val field: String?) : PendingAction
        data object TapSelectedRegion : PendingAction
    }

    companion object {
        private const val MIN_PLAN_STEPS = 2
        private const val MAX_PLAN_STEPS = 6
        private const val MAX_AGENT_STEPS = 10
        private const val MAX_GOAL_CHARS = 160
        private const val PLAN_START_DELAY_MS = 250L
        private const val STEP_DELAY_MS = 650L
        private const val APP_TRANSITION_DELAY_MS = 1600L
        private const val SELECTED_REGION_TTL_MS = 60_000L
        private const val OCR_POLL_INTERVAL_MS = 1200L
        private const val MIN_TESSDATA_BYTES = 100_000L
        private const val MAX_OCR_TEXT_CHARS = 1600
        private const val MAX_IMAGE_LABELS = 5
        private const val TESSDATA_BASE_URL = "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main"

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
        screenHandler.removeCallbacks(planAdvanceRunnable)
        screenHandler.removeCallbacks(ocrDownloadPoll)
        pendingOcrBitmap?.recycle()
        pendingOcrBitmap = null
        ocrExecutor.shutdownNow()
        controlReceiver?.let { runCatching { unregisterReceiver(it) } }
        controlReceiver = null
        if (this::windowManager.isInitialized) {
            removeOverlay(regionSelector)
            regionSelector?.dispose()
            regionSelector = null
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
        root.addView(makeButton("เลือกจากรายชื่อแอปที่ติดตั้ง") { toggleAppPicker() })
        root.addView(makeButton("จับภาพ + อ่านข้อความไทย/อังกฤษ") { captureScreenshotAndOcr() })
        root.addView(makeButton("เลือกกรอบบนหน้าจอเพื่อถาม RAY") { captureScreenshotAndOcr(selectRegion = true) })
        root.addView(makeButton("เลือกจุดบนหน้าจอเพื่อแตะ") {
            captureScreenshotAndOcr(selectRegion = true, tapAfterSelection = true)
        })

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

    private fun toggleAppPicker() {
        val parent = panel ?: run {
            showPanel()
            panel
        } ?: return

        val existing = appPickerContainer
        if (existing != null) {
            parent.removeView(existing)
            appPickerContainer = null
            appPickerList = null
            appPickerCandidates = emptyList()
            return
        }

        val block = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(4))
        }
        val search = EditText(this).apply {
            hint = "ค้นหาจากชื่อแอปหรือเกมที่ติดตั้ง"
            textSize = 13f
            maxLines = 1
            inputType = InputType.TYPE_CLASS_TEXT
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF9BA4B8.toInt())
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(0xFF30384B.toInt(), 10f)
        }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = false
            addView(list)
        }
        block.addView(search, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        block.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(220)
        ))
        parent.addView(block)
        appPickerContainer = block
        appPickerList = list
        appPickerCandidates = installedLauncherCandidates()
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderInstalledAppList(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        renderInstalledAppList("")
        setStatus("พบแอปที่ Android แสดงใน Launcher ${appPickerCandidates.size} รายการ · แตะชื่อเพื่อเปิด")
    }

    private fun renderInstalledAppList(query: String) {
        val list = appPickerList ?: return
        list.removeAllViews()
        val needle = normalizeAppToken(query)
        val matches = appPickerCandidates.filter { candidate ->
            needle.isBlank() ||
                normalizeAppToken(candidate.label).contains(needle) ||
                candidate.packageName.lowercase(Locale.ROOT).contains(query.trim().lowercase(Locale.ROOT))
        }.take(120)

        if (matches.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "ไม่พบแอปที่ตรงกับคำค้นหา"
                textSize = 12f
                setTextColor(0xFFCBD1E0.toInt())
                setPadding(dp(8), dp(10), dp(8), dp(10))
            })
            return
        }

        matches.forEach { candidate ->
            val item = TextView(this).apply {
                text = candidate.label
                textSize = 14f
                setTextColor(0xFFFFFFFF.toInt())
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = rounded(0xFF30384B.toInt(), 8f)
                isClickable = true
                isFocusable = true
                setOnClickListener { launchCandidate(candidate) }
            }
            list.addView(item, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(3)
                bottomMargin = dp(3)
            })
        }
    }

    private fun hidePanel(cancelTask: Boolean = true) {
        if (cancelTask && (activePlan != null || pending != null)) abortActivePlan("หยุดแผนงานแล้ว")
        removeOverlay(panel)
        panel = null
        statusView = null
        inputView = null
        confirmArea = null
        confirmText = null
        screenToggleButton = null
        appPickerContainer = null
        appPickerList = null
        appPickerCandidates = emptyList()
    }

    private fun removeOverlay(view: View?) {
        if (view != null) runCatching { windowManager.removeView(view) }
    }

    private fun setStatus(
        message: String,
        waitForConfirmation: Boolean = false,
        successOverride: Boolean? = null,
        completePlanStep: Boolean = true
    ) {
        statusView?.text = message
        statusVersion += 1L
        if (message.isNotBlank()) {
            sendBroadcast(
                RayControlContract.intent(this, RayControlContract.ACTION_RESULT)
                    .putExtra(RayControlContract.EXTRA_TEXT, message)
            )
        }

        if (activePlan == null || !planExecutingStep || !completePlanStep) return
        planExecutingStep = false
        if (waitForConfirmation) {
            planWaitingForConfirmation = true
            return
        }
        planWaitingForConfirmation = false
        val succeeded = successOverride ?: !looksLikeFailure(message)
        if (!succeeded) {
            abortActivePlan("หยุดแผน “$activePlanGoal” ที่ขั้น ${activePlanIndex + 1}: $message")
            return
        }

        activePlanIndex += 1
        val previousCommand = activePlan?.getOrNull(activePlanIndex - 1).orEmpty()
        val delay = if (previousCommand.startsWith("เปิด ") || previousCommand.startsWith("เปลี่ยน ")) {
            APP_TRANSITION_DELAY_MS
        } else {
            STEP_DELAY_MS
        }
        screenHandler.removeCallbacks(planAdvanceRunnable)
        if (adaptiveAgent) {
            agentStepCount += 1
            if (agentStepCount >= MAX_AGENT_STEPS) {
                val goal = activePlanGoal
                clearActivePlan()
                setStatus("หยุดแผน “$goal” หลังทำ $MAX_AGENT_STEPS ขั้นเพื่อป้องกันการทำงานวนไม่สิ้นสุด · ตรวจผลบนหน้าจอ")
                return
            }
            screenHandler.postDelayed({
                if (adaptiveAgent && activePlan != null) {
                    requestAdaptiveAgentNextStep(previousCommand, message)
                }
            }, delay)
        } else {
            screenHandler.postDelayed(planAdvanceRunnable, delay)
        }
    }

    private fun looksLikeFailure(message: String): Boolean {
        val lower = message.lowercase(Locale.ROOT)
        val failureMarkers = listOf(
            "ไม่พบ", "ไม่พบข้อความ", "ไม่สำเร็จ", "ไม่อนุญาต", "ไม่รับคำสั่ง", "ไม่สามารถ",
            "ไม่ใช่ช่อง", "ถูกบล็อก", "ยังอ่านหน้าจอไม่ได้", "ไม่มีแอป",
            "ยังไม่เข้าใจ", "ยังอ่านข้อความหรือระบุ", "ข้อผิดพลาด"
        )
        return failureMarkers.any { lower.contains(it) }
    }

    private fun startPlan(goal: String, commands: List<String>) {
        abortActivePlan(null)
        if (commands.size !in MIN_PLAN_STEPS..MAX_PLAN_STEPS) {
            setStatus("แผนงานต้องมี $MIN_PLAN_STEPS ถึง $MAX_PLAN_STEPS ขั้นตอน")
            return
        }
        val validated = commands.map { command -> RayCommandParser.parse(command) }
        if (validated.any { it == null || it == RayDeviceCommand.Stop }) {
            setStatus("แผนนี้มีคำสั่งที่ RAY ไม่รองรับ จึงไม่ได้เริ่มทำ")
            return
        }
        activePlan = commands
        activePlanGoal = goal.take(MAX_GOAL_CHARS).ifBlank { "งานที่ผู้ใช้สั่ง" }
        activePlanIndex = 0
        planExecutingStep = false
        planWaitingForConfirmation = false
        adaptiveAgent = true
        agentStepCount = 0
        setStatus("เริ่มงานแบบปรับตามหน้าจอ: $activePlanGoal · สูงสุด $MAX_AGENT_STEPS ขั้น")
        screenHandler.postDelayed(planAdvanceRunnable, PLAN_START_DELAY_MS)
    }

    private fun runNextPlanStep() {
        val commands = activePlan ?: return
        if (planWaitingForConfirmation || planExecutingStep) return
        if (activePlanIndex >= commands.size) {
            val goal = activePlanGoal
            clearActivePlan()
            setStatus("ทำแผน “$goal” ครบทุกขั้นตอนแล้ว · ตรวจผลบนหน้าจออีกครั้ง")
            return
        }

        val command = commands[activePlanIndex]
        val stepLabel = if (adaptiveAgent) {
            "กำลังทำขั้น ${agentStepCount + 1}/$MAX_AGENT_STEPS"
        } else {
            "กำลังทำขั้น ${activePlanIndex + 1}/${commands.size}"
        }
        setStatus("$stepLabel: $command")
        val before = statusVersion
        planExecutingStep = true
        val accepted = processCommand(command)
        if (!accepted && planExecutingStep) {
            setStatus("คำสั่งในแผนไม่รองรับ: $command", successOverride = false)
        } else if (planExecutingStep && statusVersion == before) {
            setStatus("ระบบไม่รายงานผลของขั้นตอนนี้ จึงหยุดแผนเพื่อความปลอดภัย", successOverride = false)
        }
    }

    private fun clearActivePlan() {
        screenHandler.removeCallbacks(planAdvanceRunnable)
        activePlan = null
        activePlanGoal = ""
        activePlanIndex = 0
        planExecutingStep = false
        planWaitingForConfirmation = false
        adaptiveAgent = false
        agentStepCount = 0
    }

    private fun cancelRegionSelection() {
        val selector = regionSelector ?: return
        regionSelector = null
        runCatching { windowManager.removeView(selector) }
        selector.dispose()
        pendingRegionLabels = null
        isRegionOcrPending = false
    }

    private fun abortActivePlan(message: String?) {
        val hadPlan = activePlan != null
        clearActivePlan()
        cancelRegionSelection()
        pending = null
        confirmArea?.visibility = View.GONE
        if (hadPlan && !message.isNullOrBlank()) setStatus(message)
    }


    private fun requestAdaptiveAgentNextStep(previousCommand: String, lastResult: String) {
        if (!adaptiveAgent || activePlan == null) return
        setStatus("กำลังประเมินหน้าจอและเลือกขั้นตอนถัดไป...", completePlanStep = false)
        val screen = readVisibleText()
        sendBroadcast(
            RayControlContract.intent(this, RayControlContract.ACTION_AGENT_REQUEST)
                .putExtra(RayControlContract.EXTRA_AGENT_GOAL, activePlanGoal)
                .putExtra(RayControlContract.EXTRA_AGENT_STEP, agentStepCount)
                .putExtra(RayControlContract.EXTRA_AGENT_LAST_COMMAND, previousCommand.take(200))
                .putExtra(RayControlContract.EXTRA_AGENT_RESULT, lastResult.take(500))
                .putExtra(RayControlContract.EXTRA_TEXT, screen.take(1200))
        )
    }

    private fun acceptAdaptiveAgentCommand(command: String) {
        if (!adaptiveAgent || activePlan == null) return
        val parsed = RayCommandParser.parse(command)
        if (parsed == null || parsed == RayDeviceCommand.Stop) {
            abortActivePlan("หยุดแผน “$activePlanGoal” เพราะคำสั่งขั้นถัดไปไม่ผ่านการตรวจสอบ")
            return
        }
        if (agentStepCount >= MAX_AGENT_STEPS) {
            abortActivePlan("หยุดแผน “$activePlanGoal” เพราะถึงขีดจำกัด $MAX_AGENT_STEPS ขั้น")
            return
        }
        activePlan = listOf(command)
        activePlanIndex = 0
        planExecutingStep = false
        planWaitingForConfirmation = false
        screenHandler.removeCallbacks(planAdvanceRunnable)
        screenHandler.postDelayed(planAdvanceRunnable, PLAN_START_DELAY_MS)
    }

    private fun finishAdaptiveAgent(message: String) {
        if (!adaptiveAgent || activePlan == null) return
        clearActivePlan()
        setStatus(message.ifBlank { "RAY หยุดแผนงานแล้ว" })
    }

    private fun registerControlReceiver() {
        if (controlReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    RayControlContract.ACTION_PLAN -> {
                        val goal = intent.getStringExtra(RayControlContract.EXTRA_GOAL).orEmpty()
                        val commands = intent.getStringArrayListExtra(RayControlContract.EXTRA_COMMANDS)?.toList().orEmpty()
                        startPlan(goal, commands)
                    }
                    RayControlContract.ACTION_COMMAND -> {
                        val command = intent.getStringExtra(RayControlContract.EXTRA_TEXT).orEmpty()
                        val source = intent.getStringExtra(RayControlContract.EXTRA_SOURCE).orEmpty()
                        if (command.isBlank()) return
                        if (regionSelector != null && command !in listOf("เลือกบริเวณ", "เลือกบริเวณหน้าจอ", "วงบริเวณ")) {
                            cancelRegionSelection()
                        }
                        if (command in listOf("หยุด", "ยกเลิกรายการ")) {
                            if (activePlan != null || pending != null) {
                                abortActivePlan("ยกเลิกแผนตามคำสั่งของคุณแล้ว")
                                return
                            }
                        }
                        if (activePlan != null) {
                            abortActivePlan("หยุดแผนเดิม เพราะได้รับคำสั่งใหม่")
                        }
                        if (!processCommand(command)) {
                            setStatus("ยังไม่เข้าใจคำสั่งนี้: \"$command\" · ลองเปิดแอป อ่านหน้าจอ แตะ พิมพ์ หรือเลื่อน")
                        }
                    }
                    RayControlContract.ACTION_AGENT_COMMAND -> {
                        val command = intent.getStringExtra(RayControlContract.EXTRA_TEXT).orEmpty()
                        if (command.isNotBlank()) acceptAdaptiveAgentCommand(command)
                    }
                    RayControlContract.ACTION_AGENT_DONE -> {
                        finishAdaptiveAgent(intent.getStringExtra(RayControlContract.EXTRA_TEXT).orEmpty())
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
            addAction(RayControlContract.ACTION_PLAN)
            addAction(RayControlContract.ACTION_AGENT_COMMAND)
            addAction(RayControlContract.ACTION_AGENT_DONE)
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

    /**
     * Captures the active display only after the user presses the visible OCR button.
     * The screenshot is processed locally and discarded after OCR completes.
     */
    private fun captureScreenshotAndOcr(selectRegion: Boolean = false, tapAfterSelection: Boolean = false) {
        pendingRegionLabels = null
        isRegionOcrPending = false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            setStatus("การจับภาพหน้าจอผ่าน Accessibility ต้องใช้ Android 11 ขึ้นไป")
            return
        }
        setStatus(
            if (selectRegion) "กำลังจับภาพเพื่อให้คุณเลือกบริเวณบนหน้าจอ..."
            else "กำลังจับภาพหน้าจอเพื่ออ่านข้อความในเครื่อง...",
            completePlanStep = false
        )
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        val hardwareBuffer = result.hardwareBuffer
                        val hardwareBitmap = runCatching {
                            Bitmap.wrapHardwareBuffer(hardwareBuffer, result.colorSpace)
                        }.getOrNull()
                        val softwareBitmap = try {
                            hardwareBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                        } finally {
                            runCatching { hardwareBitmap?.recycle() }
                            hardwareBuffer.close()
                        }
                        if (softwareBitmap == null) {
                            setStatus("แปลงภาพหน้าจอไม่ได้")
                            return
                        }
                        val maxDimension = 1800
                        val scale = minOf(
                            1f,
                            maxDimension.toFloat() / maxOf(softwareBitmap.width, softwareBitmap.height)
                        )
                        val finalBitmap = if (scale < 1f) {
                            Bitmap.createScaledBitmap(
                                softwareBitmap,
                                (softwareBitmap.width * scale).toInt().coerceAtLeast(1),
                                (softwareBitmap.height * scale).toInt().coerceAtLeast(1),
                                true
                            ).also { softwareBitmap.recycle() }
                        } else softwareBitmap
                        if (selectRegion) showRegionSelector(finalBitmap, tapAfterSelection)
                        else ensureOcrLanguageData(finalBitmap)
                    }

                    override fun onFailure(errorCode: Int) {
                        setStatus(
                            when (errorCode) {
                                1 -> "จับภาพไม่ได้: หน้าจอหรือแอปนี้อาจปิดกั้นการจับภาพ"
                                else -> "จับภาพหน้าจอไม่สำเร็จ (รหัส $errorCode)"
                            }
                        )
                    }
                }
            )
        } catch (error: RuntimeException) {
            setStatus("เริ่มจับภาพหน้าจอไม่ได้: ${error.message ?: "ข้อผิดพลาด Android"}")
        }
    }

    private fun showRegionSelector(bitmap: Bitmap, tapAfterSelection: Boolean = false) {
        if (regionSelector != null) {
            bitmap.recycle()
            setStatus("มีหน้าต่างเลือกพื้นที่เปิดอยู่แล้ว")
            return
        }

        val sourcePackage = activeAppRoot()?.packageName?.toString()
        lateinit var selector: RayRegionSelectorView
        selector = RayRegionSelectorView(this, bitmap) { crop, normalizedPoint ->
            runCatching { windowManager.removeView(selector) }
            selector.dispose()
            regionSelector = null
            if (crop == null || normalizedPoint == null) {
                clearSelectedRegion()
                pendingRegionLabels = null
                isRegionOcrPending = false
                setStatus("ยกเลิกการเลือกพื้นที่แล้ว", successOverride = false)
            } else {
                lastSelectedPoint = normalizedPoint
                selectedRegionPackage = sourcePackage
                selectedRegionAt = SystemClock.elapsedRealtime()
                if (tapAfterSelection) {
                    crop.recycle()
                    pending = PendingAction.TapSelectedRegion
                    askForConfirmation("กำลังจะส่งคำสั่งแตะจุดกึ่งกลางของกรอบที่คุณเลือกไว้ในแอปเดิม")
                } else {
                    analyzeSelectedRegion(crop)
                }
            }
        }
        regionSelector = selector
        val params = overlayLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            Gravity.TOP or Gravity.START
        )
        try {
            windowManager.addView(selector, params)
            setStatus("ลากนิ้วล้อมกรอบที่ต้องการถาม แล้วปล่อยนิ้วเพื่อวิเคราะห์", completePlanStep = false)
        } catch (error: RuntimeException) {
            regionSelector = null
            selector.dispose()
            setStatus("เปิดตัวเลือกบริเวณหน้าจอไม่ได้: ${error.message ?: "ข้อผิดพลาด"}", successOverride = false)
        }
    }

    private fun analyzeSelectedRegion(crop: Bitmap) {
        pendingRegionLabels = null
        isRegionOcrPending = true
        val labelBitmap = runCatching { crop.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        if (labelBitmap == null) {
            ensureOcrLanguageData(crop)
            return
        }
        setStatus("กำลังวิเคราะห์บริเวณที่เลือกด้วย OCR และตัวจำแนกภาพในเครื่อง...", completePlanStep = false)
        runImageLabeling(labelBitmap) { labels ->
            pendingRegionLabels = labels
            ensureOcrLanguageData(crop)
        }
    }

    private fun runImageLabeling(bitmap: Bitmap, onComplete: (String) -> Unit) {
        val options = ImageLabelerOptions.Builder()
            .setConfidenceThreshold(0.35f)
            .build()
        val labeler = runCatching { ImageLabeling.getClient(options) }.getOrNull()
        if (labeler == null) {
            bitmap.recycle()
            onComplete("")
            return
        }

        try {
            labeler.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { labels ->
                    val summary = labels
                        .sortedByDescending { it.confidence }
                        .take(MAX_IMAGE_LABELS)
                        .joinToString(" · ") { label ->
                            "${label.text} ${(label.confidence * 100).toInt()}%"
                        }
                    onComplete(summary)
                }
                .addOnFailureListener {
                    onComplete("")
                }
                .addOnCompleteListener {
                    runCatching { labeler.close() }
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
        } catch (_: RuntimeException) {
            runCatching { labeler.close() }
            if (!bitmap.isRecycled) bitmap.recycle()
            onComplete("")
        }
    }

    private fun ocrDataRoot(): File =
        getExternalFilesDir("tesseract") ?: File(filesDir, "tesseract")

    private fun ensureOcrLanguageData(bitmap: Bitmap) {
        val dataRoot = ocrDataRoot()
        val tessdata = File(dataRoot, "tessdata")
        if (!tessdata.exists() && !tessdata.mkdirs()) {
            bitmap.recycle()
            setStatus("เตรียมโฟลเดอร์ OCR ไม่สำเร็จ")
            return
        }

        val languages = listOf("tha", "eng")
        val missing = languages.filter { language ->
            val file = File(tessdata, "$language.traineddata")
            if (file.exists() && file.length() < MIN_TESSDATA_BYTES) {
                runCatching { file.delete() }
            }
            !file.isFile || file.length() < MIN_TESSDATA_BYTES
        }
        if (missing.isEmpty()) {
            runLocalOcr(bitmap)
            return
        }

        if (ocrDownloads.isNotEmpty()) {
            pendingOcrBitmap?.recycle()
            pendingOcrBitmap = bitmap
            setStatus("กำลังดาวน์โหลดชุดภาษา OCR อยู่แล้ว รอสักครู่", completePlanStep = false)
            return
        }

        pendingOcrBitmap?.recycle()
        pendingOcrBitmap = bitmap
        try {
            missing.forEach { language ->
                val request = DownloadManager.Request(
                    Uri.parse("$TESSDATA_BASE_URL/$language.traineddata")
                )
                    .setTitle("RAY AI · ชุดภาษา OCR $language")
                    .setDescription("ดาวน์โหลดภาษาเพื่ออ่านข้อความบนหน้าจอ · Wi-Fi เท่านั้น")
                    .setAllowedOverMetered(false)
                    .setAllowedOverRoaming(false)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalFilesDir(
                        this,
                        "tesseract/tessdata",
                        "$language.traineddata"
                    )
                val id = (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                ocrDownloads[id] = language
            }
            setStatus("กำลังดาวน์โหลดชุดภาษา OCR ไทย/อังกฤษครั้งแรกผ่าน Wi-Fi", completePlanStep = false)
            screenHandler.removeCallbacks(ocrDownloadPoll)
            screenHandler.postDelayed(ocrDownloadPoll, OCR_POLL_INTERVAL_MS)
        } catch (error: RuntimeException) {
            ocrDownloads.keys.forEach { id ->
                runCatching { (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).remove(id) }
            }
            ocrDownloads.clear()
            pendingOcrBitmap?.recycle()
            pendingOcrBitmap = null
            setStatus("เริ่มดาวน์โหลดชุดภาษา OCR ไม่สำเร็จ: ${error.message ?: "ข้อผิดพลาด"}")
        }
    }

    private fun pollOcrDownloads() {
        if (ocrDownloads.isEmpty()) return
        val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        var stillRunning = false
        var failedLanguage: String? = null
        val iterator = ocrDownloads.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val cursor = runCatching {
                manager.query(DownloadManager.Query().setFilterById(entry.key))
            }.getOrNull()
            if (cursor == null) {
                failedLanguage = entry.value
                break
            }
            cursor.use {
                if (!it.moveToFirst()) {
                    failedLanguage = entry.value
                } else {
                    when (it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                        DownloadManager.STATUS_PENDING,
                        DownloadManager.STATUS_RUNNING,
                        DownloadManager.STATUS_PAUSED -> stillRunning = true
                        DownloadManager.STATUS_SUCCESSFUL -> iterator.remove()
                        DownloadManager.STATUS_FAILED -> failedLanguage = entry.value
                    }
                }
            }
            if (failedLanguage != null) break
        }

        if (failedLanguage != null) {
            ocrDownloads.keys.forEach { id -> runCatching { manager.remove(id) } }
            ocrDownloads.clear()
            pendingOcrBitmap?.recycle()
            pendingOcrBitmap = null
            setStatus("ดาวน์โหลดชุดภาษา OCR $failedLanguage ไม่สำเร็จ ลองเชื่อม Wi-Fi แล้วสั่งอ่านภาพใหม่")
            return
        }
        if (stillRunning || ocrDownloads.isNotEmpty()) {
            screenHandler.postDelayed(ocrDownloadPoll, OCR_POLL_INTERVAL_MS)
            return
        }

        val bitmap = pendingOcrBitmap
        pendingOcrBitmap = null
        if (bitmap != null) runLocalOcr(bitmap)
    }

    private fun runLocalOcr(bitmap: Bitmap) {
        setStatus("กำลังอ่านข้อความไทย/อังกฤษจากภาพในเครื่อง...", completePlanStep = false)
        ocrExecutor.execute {
            var recognized = ""
            var errorMessage: String? = null
            val api = TessBaseAPI()
            try {
                if (!api.init(ocrDataRoot().absolutePath, "tha+eng")) {
                    error("เปิดตัวอ่าน OCR ไม่สำเร็จ")
                }
                api.setImage(bitmap)
                recognized = api.getUTF8Text().orEmpty().trim()
            } catch (error: Throwable) {
                errorMessage = error.message ?: error.javaClass.simpleName
            } finally {
                runCatching { api.recycle() }
                bitmap.recycle()
            }
            screenHandler.post {
                val isRegion = isRegionOcrPending
                isRegionOcrPending = false
                val labels = pendingRegionLabels.orEmpty()
                pendingRegionLabels = null
                val parts = buildList {
                    if (recognized.isNotBlank()) {
                        val label = if (isRegion) "ข้อความในกรอบ (OCR): " else "ข้อความจากภาพหน้าจอ OCR: "
                        add(label + recognized.take(MAX_OCR_TEXT_CHARS))
                    }
                    if (labels.isNotBlank()) {
                        add("หมวดวัตถุที่ตัวจำแนกภาพคาดการณ์: " + labels)
                    }
                }
                if (parts.isNotEmpty()) {
                    val title = if (isRegion) "ข้อมูลจากบริเวณที่เลือก:" else "ข้อมูลจากภาพหน้าจอ:"
                    saveScreenContext(title + "\\n" + parts.joinToString("\\n"))
                }

                when {
                    !errorMessage.isNullOrBlank() && parts.isEmpty() ->
                        setStatus("OCR ทำงานไม่สำเร็จ: $errorMessage")
                    !errorMessage.isNullOrBlank() ->
                        setStatus("ตัวจำแนกภาพอ่านหมวดหมู่ได้ แต่ OCR ทำงานไม่สำเร็จ")
                    parts.isEmpty() ->
                        setStatus("ยังอ่านข้อความหรือระบุหมวดวัตถุในภาพนี้ไม่ได้")
                    isRegion && recognized.isBlank() ->
                        setStatus(
                            "ระบุหมวดวัตถุในกรอบที่เลือกได้แล้ว แต่ไม่พบข้อความ",
                            successOverride = labels.isNotBlank()
                        )
                    isRegion ->
                        setStatus("อ่านข้อความและวิเคราะห์ภาพในกรอบที่เลือกแล้ว · ถาม RAY ต่อใน Chat ได้")
                    recognized.isBlank() ->
                        setStatus("วิเคราะห์หมวดวัตถุในภาพหน้าจอแล้ว แต่ไม่พบข้อความ")
                    else ->
                        setStatus("อ่านข้อความจากภาพหน้าจอแล้ว · ${recognized.length} ตัวอักษร ส่งคำถามต่อใน Chat ได้")
                }
            }
        }
    }

    private fun saveScreenContext(value: String) {
        getSharedPreferences(RayControlContract.PREFS, MODE_PRIVATE)
            .edit()
            .putString(RayControlContract.KEY_LAST_SCREEN_TEXT, value)
            .putLong(RayControlContract.KEY_LAST_SCREEN_AT, System.currentTimeMillis())
            .apply()
        sendBroadcast(
            RayControlContract.intent(this, RayControlContract.ACTION_SCREEN_CONTEXT)
                .putExtra(RayControlContract.EXTRA_TEXT, value)
        )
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
            RayDeviceCommand.CaptureScreen -> {
                captureScreenshotAndOcr()
                true
            }
            RayDeviceCommand.SelectScreenRegion -> {
                captureScreenshotAndOcr(selectRegion = true)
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
            RayDeviceCommand.TapSelectedRegion -> {
                pending = PendingAction.TapSelectedRegion
                askForConfirmation("กำลังจะส่งคำสั่งแตะจุดกึ่งกลางของกรอบที่คุณเลือกไว้ในแอปเดิม")
                true
            }
            is RayDeviceCommand.Type -> {
                if (parsed.text.isBlank()) {
                    setStatus("ระบุข้อความที่ต้องการพิมพ์")
                } else {
                    pending = PendingAction.Type(parsed.text, parsed.field)
                    val fieldLabel = parsed.field?.let { " ในช่อง $it" }.orEmpty()
                    askForConfirmation("กำลังจะพิมพ์ข้อความนี้$fieldLabel")
                }
                true
            }
            RayDeviceCommand.Stop -> {
                cancelRegionSelection()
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

    private data class LauncherCandidate(
        val packageName: String,
        val activityName: String,
        val label: String
    )

    private fun installedLauncherCandidates(): List<LauncherCandidate> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return try {
            packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
                .mapNotNull { info ->
                    val activity = info.activityInfo ?: return@mapNotNull null
                    if (!activity.enabled || !activity.exported) return@mapNotNull null
                    LauncherCandidate(
                        packageName = activity.packageName,
                        activityName = activity.name,
                        label = info.loadLabel(packageManager).toString()
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase(Locale.ROOT) }
        } catch (error: RuntimeException) {
            setStatus("Android ไม่อนุญาตให้ค้นหารายการแอป: ${error.message ?: "Package visibility"}")
            emptyList()
        }
    }

    private fun launchCandidate(candidate: LauncherCandidate): Boolean {
        val launch = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(candidate.packageName, candidate.activityName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return try {
            startActivity(launch)
            setStatus("กำลังเปิด ${candidate.label}")
            hidePanel(cancelTask = false)
            true
        } catch (error: RuntimeException) {
            setStatus("เปิด ${candidate.label} ไม่สำเร็จ: ${error.message ?: "Android ปฏิเสธการเปิดแอป"}")
            false
        }
    }

    private fun normalizeAppToken(value: String): String =
        value.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"), "")

    private fun aliasesForAppQuery(query: String): Set<String> {
        val normalized = normalizeAppToken(query)
        return when (normalized) {
            "tiktok", "ติ๊กต็อก", "ติ๊กต๊อก", "ติ๊กตอก" -> setOf(
                "tiktok", "tiktoklite", "ติ๊กต็อก", "ติ๊กต๊อก", "ติ๊กตอก",
                "com.zhiliaoapp.musically", "com.zhiliaoapp.musically.go", "com.ss.android.ugc.trill"
            )
            "youtube", "ยูทูบ", "ยูทูป" -> setOf("youtube", "ยูทูบ", "ยูทูป")
            "instagram", "ไอจี", "อินสตาแกรม" -> setOf("instagram", "ไอจี", "อินสตาแกรม")
            "facebook", "เฟซบุ๊ก", "เฟสบุ๊ค" -> setOf("facebook", "เฟซบุ๊ก", "เฟสบุ๊ค")
            else -> setOf(normalized)
        }
    }

    private fun openApp(query: String) {
        val requested = normalizeAppToken(query)
        if (requested.isBlank()) {
            setStatus("ระบุชื่อแอปที่ต้องการเปิด")
            return
        }

        val matches = installedLauncherCandidates()

        if (matches.isEmpty()) {
            if (launchKnownPackage(query)) return
            setStatus("ไม่พบแอปที่เปิดได้ใน Launcher · ตรวจว่าแอปติดตั้งอยู่ เปิดใช้งานอยู่ และ Android แสดงแอปนี้ในรายการที่เปิดได้")
            return
        }

        val ranked = matches.mapNotNull { candidate ->
            val score = RayAppAliases.score(query, candidate.label, candidate.packageName)
            if (score > 0) candidate to score else null
        }.sortedByDescending { it.second }

        if (ranked.isEmpty()) {
            if (launchKnownPackage(query)) return
            val nearby = matches
                .map { it.label }
                .filter { label ->
                    val token = normalizeAppToken(label)
                    token.startsWith(requested.take(3)) || requested.startsWith(token.take(3))
                }
                .distinct()
                .take(6)
                .joinToString(", ")
            setStatus(
                if (nearby.isBlank()) {
                    "ไม่พบแอป “$query” ในแอปที่ติดตั้งและเปิดได้ · ตรวจชื่อหรือการติดตั้ง"
                } else {
                    "ยังไม่พบชื่อ “$query” · แอปที่ชื่อใกล้เคียง: $nearby"
                }
            )
            return
        }

        val bestScore = ranked.first().second
        val best = ranked.takeWhile { it.second == bestScore }.map { it.first }
        if (best.size != 1) {
            setStatus("พบแอปชื่อใกล้เคียงหลายตัว: " + best.take(5).joinToString(", ") { it.label } + " · ระบุชื่อเต็ม")
            return
        }

        launchCandidate(best.single())
    }


    /**
     * Fallback for well-known packages whose launcher label is localized or unusual.
     * The manifest declares these packages under <queries>; Android still decides whether
     * the package is installed and exposes a launcher activity.
     */
    private fun launchKnownPackage(query: String): Boolean {
        for (packageName in RayAppAliases.packagesFor(query)) {
            val launchIntent = try {
                packageManager.getLaunchIntentForPackage(packageName)
            } catch (_: RuntimeException) {
                null
            } ?: continue

            val label = runCatching {
                packageManager.getApplicationLabel(
                    packageManager.getApplicationInfo(packageName, 0)
                ).toString()
            }.getOrDefault(query)

            try {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                startActivity(launchIntent)
                setStatus("กำลังเปิด $label")
                hidePanel(cancelTask = false)
                return true
            } catch (error: RuntimeException) {
                setStatus("เปิด $label ไม่สำเร็จ: ${error.message ?: "Android ปฏิเสธการเปิดแอป"}")
                return true
            }
        }
        return false
    }

    private fun askForConfirmation(message: String) {
        if (panel == null) showPanel()
        confirmText?.text = "$message\nกด “ยืนยัน” เมื่อแน่ใจ หรือ “ยกเลิก” เพื่อไม่ทำรายการ"
        confirmArea?.visibility = View.VISIBLE
        setStatus("รอการยืนยันจากคุณ", waitForConfirmation = true)
    }

    private fun cancelPending() {
        val hadPending = pending != null
        pending = null
        confirmArea?.visibility = View.GONE
        if (hadPending && activePlan != null) {
            abortActivePlan("คุณยกเลิกขั้นตอนนี้ แผนจึงหยุดแล้ว")
        } else {
            setStatus("ยกเลิกรายการแล้ว", successOverride = false)
        }
    }

    private fun runPendingAction() {
        val action = pending ?: return
        pending = null
        confirmArea?.visibility = View.GONE
        planWaitingForConfirmation = false
        planExecutingStep = activePlan != null
        if (action == PendingAction.TapSelectedRegion) {
            dispatchTapSelectedRegion()
            return
        }
        val result = when (action) {
            is PendingAction.Tap -> tapVisibleText(action.target)
            is PendingAction.Type -> typeIntoFocusedField(action.value, action.field)
            PendingAction.TapSelectedRegion -> return
        }
        val success = when (action) {
            is PendingAction.Tap -> result.contains("แล้ว") && result.startsWith("แตะ")
            is PendingAction.Type -> result == "พิมพ์ข้อความแล้ว"
        }
        setStatus(result, successOverride = success)
    }


    /**
     * A selected screen region can be tapped only once, after explicit confirmation,
     * while the same app remains in the foreground. Coordinates are normalized from
     * the screenshot so the overlay scaling does not change the target.
     */
    private fun dispatchTapSelectedRegion() {
        val point = lastSelectedPoint
        if (point == null) {
            setStatus("ยังไม่ได้เลือกกรอบบนหน้าจอ · เลือกกรอบก่อนแล้วค่อยสั่งแตะ", successOverride = false)
            return
        }
        if (selectedRegionAt == 0L ||
            SystemClock.elapsedRealtime() - selectedRegionAt > SELECTED_REGION_TTL_MS
        ) {
            clearSelectedRegion()
            setStatus("กรอบที่เลือกหมดอายุแล้ว · เลือกบริเวณใหม่ก่อนสั่งแตะ", successOverride = false)
            return
        }
        val expectedPackage = selectedRegionPackage
        val currentPackage = activeAppRoot()?.packageName?.toString()
        if (expectedPackage.isNullOrBlank() || currentPackage != expectedPackage) {
            clearSelectedRegion()
            setStatus("หน้าจอเปลี่ยนจากตอนเลือกกรอบแล้ว · เลือกบริเวณใหม่เพื่อป้องกันการแตะผิดแอป", successOverride = false)
            return
        }

        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        if (metrics.widthPixels <= 0 || metrics.heightPixels <= 0) {
            setStatus("อ่านขนาดหน้าจอไม่ได้ จึงไม่ได้ส่งคำสั่งแตะ", successOverride = false)
            return
        }
        val x = (point.x * metrics.widthPixels).coerceIn(1f, (metrics.widthPixels - 1).toFloat())
        val y = (point.y * metrics.heightPixels).coerceIn(1f, (metrics.heightPixels - 1).toFloat())
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 90L))
            .build()
        val accepted = dispatchGesture(
            gesture,
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    clearSelectedRegion()
                    setStatus("แตะจุดกึ่งกลางบริเวณที่เลือกแล้ว", successOverride = true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    clearSelectedRegion()
                    setStatus("Android ยกเลิกการแตะบริเวณที่เลือก", successOverride = false)
                }
            },
            screenHandler
        )
        if (accepted) {
            setStatus("กำลังแตะจุดกึ่งกลางบริเวณที่เลือก...", completePlanStep = false)
        } else {
            clearSelectedRegion()
            setStatus("Android ไม่รับคำสั่งแตะ · ตรวจว่าเปิดสิทธิ์ Gesture ของ RAY แล้ว", successOverride = false)
        }
    }

    private fun clearSelectedRegion() {
        lastSelectedPoint = null
        selectedRegionPackage = null
        selectedRegionAt = 0L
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

    private fun typeIntoFocusedField(value: String, requestedField: String? = null): String {
        val root = activeAppRoot() ?: return "ไม่พบแอปที่เปิดอยู่ให้ควบคุม"
        val node = if (requestedField.isNullOrBlank()) {
            try {
                root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            } catch (_: RuntimeException) {
                null
            }
        } else {
            findEditableField(root, requestedField)
        } ?: return if (requestedField.isNullOrBlank()) {
            "ไม่พบช่องข้อความที่กำลังเลือกอยู่ · แตะช่องนั้นก่อน หรือระบุชื่อช่อง เช่น พิมพ์สวัสดีในช่องค้นหา"
        } else {
            "ไม่พบช่อง “$requestedField” บนหน้าจอปัจจุบัน"
        }

        val fieldInfo = listOf(
            node.hintText?.toString().orEmpty(),
            node.viewIdResourceName.orEmpty(),
            node.contentDescription?.toString().orEmpty(),
            node.text?.toString().orEmpty()
        ).joinToString(" ").lowercase(Locale.ROOT)
        val sensitiveField = node.isPassword || listOf(
            "password", "passcode", "otp", "verification", "รหัสผ่าน", "รหัสยืนยัน", "รหัส otp"
        ).any { fieldInfo.contains(it) }
        if (sensitiveField) return "RAY จะไม่พิมพ์ลงในช่องรหัสผ่านหรือรหัสยืนยัน"
        if (!node.isEditable) return "ช่องที่ระบุไม่ใช่ช่องข้อความ"

        if (!requestedField.isNullOrBlank()) {
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        val focusedNode = if (!requestedField.isNullOrBlank()) {
            try {
                root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            } catch (_: RuntimeException) {
                null
            } ?: node
        } else node
        if (focusedNode.isPassword) return "RAY จะไม่พิมพ์ลงในช่องรหัสผ่านหรือรหัสยืนยัน"

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        val ok = focusedNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return if (ok) "พิมพ์ข้อความแล้ว" else "แอปไม่อนุญาตให้แก้ไขช่องนี้"
    }

    private fun findEditableField(
        root: AccessibilityNodeInfo,
        requestedField: String
    ): AccessibilityNodeInfo? {
        val needle = normalizeAppToken(requestedField)
        if (needle.isBlank()) return null
        val ranked = visibleNodes(root).mapNotNull { node ->
            if (!node.isVisibleToUser || !node.isEditable || node.isPassword) return@mapNotNull null
            val labels = listOf(
                node.hintText?.toString().orEmpty(),
                node.viewIdResourceName.orEmpty(),
                node.contentDescription?.toString().orEmpty(),
                node.text?.toString().orEmpty(),
                node.parent?.text?.toString().orEmpty(),
                node.parent?.contentDescription?.toString().orEmpty()
            ).map(::normalizeAppToken).filter { it.isNotBlank() }
            val score = when {
                labels.any { it == needle } -> 120
                labels.any { it.contains(needle) } -> 100
                labels.any { needle.contains(it) && it.length >= 3 } -> 75
                else -> 0
            }
            if (score > 0) node to score else null
        }.sortedByDescending { it.second }
        val best = ranked.firstOrNull() ?: return null
        if (ranked.count { it.second == best.second } > 1) return null
        return best.first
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
