package com.rayxe.rayai.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/** User-triggered speech recognition; no background or always-on microphone. */
class SpeechInput(
    context: Context,
    private val onResult: (String) -> Unit,
    private val onStatus: (String) -> Unit
) : AutoCloseable {
    private val recognizer: SpeechRecognizer? =
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        } else null

    init {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { onStatus("กำลังฟัง พูดได้เลย") }
            override fun onBeginningOfSpeech() { onStatus("กำลังรับเสียง") }
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() { onStatus("กำลังประมวลผลเสียง") }
            override fun onError(error: Int) { onStatus("รับเสียงไม่สำเร็จ ลองใหม่อีกครั้ง") }
            override fun onResults(results: Bundle?) {
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (spoken.isNotBlank()) {
                    onResult(spoken)
                    onStatus("รับข้อความแล้ว")
                } else onStatus("ไม่พบคำพูด ลองใหม่อีกครั้ง")
            }
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
    }

    fun start() {
        val service = recognizer
        if (service == null) {
            onStatus("อุปกรณ์นี้ไม่มีบริการรู้จำเสียง")
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "พูดกับ RAY AI")
        }
        try {
            service.startListening(intent)
        } catch (_: Exception) {
            onStatus("เริ่มรับเสียงไม่ได้ ตรวจสอบสิทธิ์ไมโครโฟน")
        }
    }

    override fun close() {
        recognizer?.cancel()
        recognizer?.destroy()
    }
}
