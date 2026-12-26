package com.rayxe.rayai.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** User-controlled speech output with explicit language/engine status reporting. */
class SpeechOutput(
    context: Context,
    private val onStatus: (String) -> Unit
) : AutoCloseable {
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var ready = false
    @Volatile private var closed = false
    @Volatile private var pendingText: String? = null
    private var engine: TextToSpeech? = null

    init {
        report("กำลังเตรียมระบบเสียง...")
        engine = TextToSpeech(context.applicationContext) { status ->
            val current = engine
            if (status != TextToSpeech.SUCCESS || current == null) {
                report("เริ่มระบบเสียงไม่ได้ ตรวจสอบบริการ Text-to-Speech ในการตั้งค่า Android")
                return@TextToSpeech
            }
            current.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    report("RAY กำลังพูด")
                }

                override fun onDone(utteranceId: String?) {
                    report("RAY อ่านข้อความจบแล้ว")
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    report("ระบบเสียงอ่านไม่สำเร็จ")
                }
            })
            ready = true
            report("ระบบเสียงพร้อมแล้ว")
            val queued = pendingText
            pendingText = null
            if (!queued.isNullOrBlank()) speak(queued)
        }
    }

    fun speak(text: String) {
        if (closed || text.isBlank()) return
        val current = engine
        if (!ready || current == null) {
            pendingText = text
            report("กำลังเตรียมเสียง รอสักครู่...")
            return
        }

        val containsThai = text.any { it in '\u0E00'..'\u0E7F' }
        val locale = if (containsThai) Locale.forLanguageTag("th-TH") else Locale.getDefault()
        if (current.isLanguageAvailable(locale) < TextToSpeech.LANG_AVAILABLE) {
            report(
                if (containsThai) {
                    "ยังไม่มีเสียงภาษาไทยใน Android: ติดตั้งเสียงภาษาไทยที่การตั้งค่า Text-to-Speech"
                } else {
                    "ไม่มีเสียงภาษาที่เลือกใน Android: ตรวจสอบการตั้งค่า Text-to-Speech"
                }
            )
            return
        }

        val languageResult = current.setLanguage(locale)
        if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
            languageResult == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            report("เสียงภาษานี้ยังไม่พร้อม ติดตั้งข้อมูลเสียงจากการตั้งค่า Android")
            return
        }

        val result = current.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "ray-${System.currentTimeMillis()}"
        )
        if (result == TextToSpeech.ERROR) report("ส่งข้อความไปยังระบบเสียงไม่สำเร็จ")
    }

    fun stop() {
        engine?.stop()
        pendingText = null
        report("หยุดเสียงแล้ว")
    }

    private fun report(message: String) {
        if (!closed) mainHandler.post { if (!closed) onStatus(message) }
    }

    override fun close() {
        closed = true
        ready = false
        pendingText = null
        engine?.stop()
        engine?.shutdown()
        engine = null
    }
}
