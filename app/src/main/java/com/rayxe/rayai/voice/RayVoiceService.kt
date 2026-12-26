package com.rayxe.rayai.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.rayxe.rayai.MainActivity
import com.rayxe.rayai.R
import com.rayxe.rayai.control.RayControlContract
import com.rayxe.rayai.control.RayCommandParser
import com.rayxe.rayai.control.RayAccessibilityService
import com.rayxe.rayai.core.AssistantEngine

/**
 * Visible, user-started continuous speech session.
 *
 * It restarts Android's one-utterance SpeechRecognizer after each result/error.
 * This is not a hidden hotword detector and depends on the device's recognition service.
 */
class RayVoiceService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var speechOutput: SpeechOutput? = null
    private var enabled = false
    private var usingOnDeviceRecognizer = false
    private var restartPending = false
    private var retryCount = 0
    @Volatile private var speechOutputActive = false

    private val resultReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val message = intent?.getStringExtra(RayControlContract.EXTRA_TEXT).orEmpty()
            if (enabled && message.isNotBlank()) speechOutput?.speak(message)
        }
    }

    private val restartRunnable = Runnable {
        restartPending = false
        if (enabled) startOneRecognition()
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        speechOutput = SpeechOutput(this) { status ->
            when (status) {
                "RAY กำลังพูด" -> {
                    speechOutputActive = true
                    restartPending = false
                    handler.removeCallbacks(restartRunnable)
                    recognizer?.let { runCatching { it.cancel() } }
                }
                "RAY อ่านข้อความจบแล้ว", "ระบบเสียงอ่านไม่สำเร็จ" -> {
                    speechOutputActive = false
                    scheduleRestart(800L)
                }
            }
        }
        val filter = IntentFilter(RayControlContract.ACTION_RESULT)
        ContextCompat.registerReceiver(
            this,
            resultReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            RayControlContract.ACTION_STOP_LISTENING -> {
                stopListeningSession()
                stopSelf()
                return START_NOT_STICKY
            }
            RayControlContract.ACTION_START_LISTENING, null -> startListeningSession()
        }
        return START_STICKY
    }

    private fun startListeningSession() {
        if (enabled) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            RayControlContract.publishStatus(this, "ยังไม่ได้อนุญาตไมโครโฟน", false)
            stopSelf()
            return
        }

        try {
            val notification = buildNotification("กำลังเปิดไมโครโฟน...")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: SecurityException) {
            RayControlContract.publishStatus(
                this,
                "Android ไม่อนุญาตให้เริ่มฟัง ตรวจสอบสิทธิ์ไมโครโฟนและเปิดจากหน้า RAY AI",
                false
            )
            stopSelf()
            return
        } catch (_: RuntimeException) {
            RayControlContract.publishStatus(this, "เริ่มบริการไมโครโฟนไม่ได้", false)
            stopSelf()
            return
        }

        enabled = true
        getSharedPreferences(RayControlContract.PREFS, MODE_PRIVATE)
            .edit().putBoolean(RayControlContract.KEY_LISTENING, true).apply()
        RayControlContract.publishStatus(
            this,
            "เปิดฟังต่อเนื่องแล้ว · คำสั่งจะถูกประมวลผลอัตโนมัติ",
            true
        )
        createRecognizer()
    }

    private fun createRecognizer() {
        if (!enabled) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            RayControlContract.publishStatus(this, "เครื่องนี้ไม่มีบริการรู้จำเสียง", false)
            stopListeningSession()
            stopSelf()
            return
        }

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
            ) {
                usingOnDeviceRecognizer = true
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            } else {
                usingOnDeviceRecognizer = false
                SpeechRecognizer.createSpeechRecognizer(this)
            }
        }.onSuccess { speech ->
            recognizer = speech
            speech.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {
                    retryCount = 0
                    updateNotification(
                        if (usingOnDeviceRecognizer) "กำลังฟัง · ใช้ระบบรู้จำเสียงในเครื่อง"
                        else "กำลังฟัง · ขึ้นกับบริการรู้จำเสียงของ Android"
                    )
                    RayControlContract.publishStatus(
                        this@RayVoiceService,
                        if (usingOnDeviceRecognizer) "กำลังฟังต่อเนื่อง · ระบบรู้จำเสียงในเครื่อง"
                        else "กำลังฟังต่อเนื่อง · บริการรู้จำเสียงอาจใช้อินเทอร์เน็ต",
                        true
                    )
                }

                override fun onBeginningOfSpeech() {
                    RayControlContract.publishStatus(this@RayVoiceService, "ได้ยินเสียงแล้ว กำลังฟังคำสั่ง", true)
                }

                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    RayControlContract.publishStatus(this@RayVoiceService, "กำลังแปลงเสียงเป็นข้อความ", true)
                }

                override fun onError(error: Int) {
                    if (speechOutputActive) return
                    val delay = when (error) {
                        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS,
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1800L
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                        SpeechRecognizer.ERROR_SERVER,
                        SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> 2500L
                        else -> 550L
                    }
                    if (error != SpeechRecognizer.ERROR_NO_MATCH &&
                        error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ) {
                        RayControlContract.publishStatus(
                            this@RayVoiceService,
                            "บริการรู้จำเสียงสะดุด กำลังลองเชื่อมต่อใหม่",
                            true
                        )
                    }
                    scheduleRestart(delay)
                }

                override fun onResults(results: android.os.Bundle?) {
                    if (speechOutputActive) return
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (spoken.isNotBlank()) {
                        retryCount = 0
                        sendBroadcast(
                            RayControlContract.intent(
                                this@RayVoiceService,
                                RayControlContract.ACTION_TRANSCRIPT
                            ).putExtra(RayControlContract.EXTRA_TEXT, spoken)
                        )
                        if (RayCommandParser.parse(spoken) != null) {
                            if (RayAccessibilityService.isEnabled(this@RayVoiceService)) {
                                sendBroadcast(
                                    RayControlContract.intent(
                                        this@RayVoiceService,
                                        RayControlContract.ACTION_COMMAND
                                    )
                                        .putExtra(RayControlContract.EXTRA_TEXT, spoken)
                                        .putExtra(RayControlContract.EXTRA_SOURCE, "voice")
                                )
                            } else {
                                sendBroadcast(
                                    RayControlContract.intent(this@RayVoiceService, RayControlContract.ACTION_RESULT)
                                        .putExtra(RayControlContract.EXTRA_TEXT, "ต้องเปิดสิทธิ์ Accessibility ของ RAY AI ก่อนจึงจะควบคุมแอปอื่นได้")
                                )
                            }
                        } else {
                            val reply = AssistantEngine().reply(spoken)
                            sendBroadcast(
                                RayControlContract.intent(this@RayVoiceService, RayControlContract.ACTION_RESULT)
                                    .putExtra(RayControlContract.EXTRA_TEXT, reply)
                            )
                        }
                    }
                    scheduleRestart(500L)
                }

                override fun onPartialResults(partialResults: android.os.Bundle?) = Unit
                override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
            })
            startOneRecognition()
        }.onFailure {
            RayControlContract.publishStatus(this, "สร้างระบบรู้จำเสียงไม่สำเร็จ", false)
            stopListeningSession()
            stopSelf()
        }
    }

    private fun startOneRecognition() {
        val speech = recognizer ?: return
        if (!enabled) return
        val recognitionIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "th-TH")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "RAY AI กำลังฟังคำสั่ง")
        }
        try {
            speech.startListening(recognitionIntent)
        } catch (_: RuntimeException) {
            scheduleRestart(1200L)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!enabled || restartPending) return
        restartPending = true
        handler.postDelayed(restartRunnable, delayMs)
    }

    private fun stopListeningSession() {
        enabled = false
        speechOutputActive = false
        restartPending = false
        handler.removeCallbacks(restartRunnable)
        recognizer?.let { speech ->
            runCatching { speech.cancel() }
            runCatching { speech.destroy() }
        }
        recognizer = null
        getSharedPreferences(RayControlContract.PREFS, MODE_PRIVATE)
            .edit().putBoolean(RayControlContract.KEY_LISTENING, false).apply()
        RayControlContract.publishStatus(this, "ปิดการฟังต่อเนื่องแล้ว", false)
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun buildNotification(status: String): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            11,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this,
            12,
            Intent(this, RayVoiceService::class.java).setAction(RayControlContract.ACTION_STOP_LISTENING),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("RAY AI · กำลังฟัง")
            .setContentText(status)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "หยุดฟัง", stop)
            .build()
    }

    private fun updateNotification(status: String) {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(status))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "RAY AI · การฟังต่อเนื่อง",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "แสดงสถานะเมื่อ RAY AI เปิดรับคำสั่งเสียงต่อเนื่อง"
                setShowBadge(false)
            }
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        stopListeningSession()
        runCatching { unregisterReceiver(resultReceiver) }
        speechOutput?.close()
        speechOutput = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "ray_voice_foreground"
        private const val NOTIFICATION_ID = 4107

        fun isEnabled(context: Context): Boolean =
            context.getSharedPreferences(RayControlContract.PREFS, Context.MODE_PRIVATE)
                .getBoolean(RayControlContract.KEY_LISTENING, false)
    }
}
