package com.rayxe.rayai.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class SpeechOutput(context: Context) : AutoCloseable {
    @Volatile private var ready = false
    private lateinit var engine: TextToSpeech

    init {
        engine = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                val languageResult = engine.setLanguage(Locale.getDefault())
                if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
                    languageResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) ready = false
            }
        }
    }

    fun speak(text: String) {
        if (ready && text.isNotBlank()) {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ray-${System.currentTimeMillis()}")
        }
    }

    fun stop() {
        if (::engine.isInitialized) engine.stop()
    }

    override fun close() {
        ready = false
        if (::engine.isInitialized) {
            engine.stop()
            engine.shutdown()
        }
    }
}
