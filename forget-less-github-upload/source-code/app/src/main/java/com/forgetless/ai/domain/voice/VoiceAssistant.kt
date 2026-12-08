package com.forgetless.ai.domain.voice

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

sealed class VoiceCommand {
    data class MarkRemembered(val itemName: String) : VoiceCommand()
    data class CreateTask(val parsed: ParsedVoiceTask) : VoiceCommand()
    object WhatsMyRisk : VoiceCommand()
    object ReadTodayChecklist : VoiceCommand()
    data class Unknown(val heardText: String) : VoiceCommand()
}

/**
 * Fully offline, no API key, no cloud calls, no continuous background recording —
 * speech recognition only runs while the user is actively holding/tapping the mic button.
 * This is the "voice command" style assistant chosen (vs. a cloud LLM), so it works for
 * free and keeps everything on-device per the app's privacy stance.
 */
class VoiceAssistant(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    fun initTts(onReady: (Boolean) -> Unit) {
        tts = TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) tts?.language = Locale.getDefault()
            onReady(ttsReady)
        }
    }

    fun speak(text: String) {
        if (!ttsReady) return
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "forgetless_utterance")
    }

    fun testVoice() = speak("Hi, I'm your ForgetLess assistant. I'll remind you before you leave.")

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
    }

    fun isSpeechRecognitionAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun buildRecognizerIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
    }

    /** Rule-based parser supporting status queries and natural-language task creation. */
    fun parseCommand(heardText: String): VoiceCommand {
        val text = heardText.lowercase().trim()
        return when {
            text.startsWith("mark") && text.contains("remembered") -> {
                val item = text.removePrefix("mark").substringBefore("as remembered").trim()
                VoiceCommand.MarkRemembered(item)
            }
            text.contains("what's my risk") || text.contains("whats my risk") || text == "risk" -> VoiceCommand.WhatsMyRisk
            text.contains("read checklist") || text.contains("what do i need") -> VoiceCommand.ReadTodayChecklist
            text.isNotBlank() -> VoiceCommand.CreateTask(VoiceTaskParser.parse(heardText))
            else -> VoiceCommand.Unknown(heardText)
        }
    }
}
