package com.example.smartvehicledashboard.navigation

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Speaks navigation instructions. Plays as navigation guidance, so music is
 * turned down for a moment rather than stopped. Indian English first.
 */
class VoiceGuide(context: Context) {

    private var tts: TextToSpeech? = null
    private var ready = false

    /** Voice guidance on or off (the speaker button). */
    var enabled = true

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            val engine = tts
            if (status == TextToSpeech.SUCCESS && engine != null) {
                engine.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                ready = listOf(Locale("en", "IN"), Locale.UK, Locale.US).any { locale ->
                    val result = engine.setLanguage(locale)
                    result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
                }
            }
        }
    }

    fun speak(message: String) {
        if (ready && enabled) tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "navigation")
    }

    fun stop() {
        tts?.stop()
    }

    fun release() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
    }
}
