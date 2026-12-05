package com.ansh.alya

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

class AlyaVoiceEngine(
    private val context: Context,
    private val onStatusChange: (String) -> Unit,
    private val onSpeakingState: (Boolean) -> Unit,
    private val onUserSpoke: (String) -> Unit
) {
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    var isContinuousMode = false
    var isSpeaking = false
        private set

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("hi", "IN")
                applySavedVoice()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post {
                            isSpeaking = true
                            onSpeakingState(true)
                            onStatusChange("Bol rahi hai...")
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            isSpeaking = false
                            onSpeakingState(false)
                            if (isContinuousMode) {
                                startListening()
                            } else {
                                onStatusChange("Ready hai, Ansh")
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            isSpeaking = false
                            onSpeakingState(false)
                            if (isContinuousMode) startListening()
                        }
                    }
                })
            }
        }
    }

    fun getAvailableIndianVoices(): List<Voice> {
        val voices = tts?.voices ?: return emptyList()
        val indian = voices.filter {
            (it.locale.country.equals("IN", true) || it.locale.language.equals("hi", true)) &&
                    !it.isNetworkConnectionRequired
        }.sortedBy { it.name }
        return indian.ifEmpty { voices.take(8).toList() }
    }

    fun setVoiceByName(voiceName: String) {
        val match = tts?.voices?.firstOrNull { it.name == voiceName } ?: return
        tts?.voice = match
        AlyaBrain.getPrefs(context).edit().putString("selected_voice", voiceName).apply()
    }

    fun applySavedVoice() {
        val saved = AlyaBrain.getPrefs(context).getString("selected_voice", "") ?: ""
        val voices = tts?.voices ?: return
        if (saved.isNotEmpty()) {
            voices.firstOrNull { it.name == saved }?.let {
                tts?.voice = it
                return
            }
        }
        // Default to sweetest Indian female voice
        val bestFemale = voices.firstOrNull {
            it.locale.country.equals("IN", true) &&
                    (it.name.contains("female", true) || it.name.contains("hin", true) || it.name.contains("ind", true))
        } ?: voices.firstOrNull { it.locale.country.equals("IN", true) }
        bestFemale?.let { tts?.voice = it }
        tts?.setPitch(1.08f)
        tts?.setSpeechRate(1.02f)
    }

    fun speak(text: String) {
        if (text.isBlank()) return
        stopListening()
        val clean = text.replace("*", "").replace("#", "")
        val params = Bundle()
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, params, "alya_utt_${System.currentTimeMillis()}")
    }

    fun startListening() {
        mainHandler.post {
            try {
                if (isSpeaking) {
                    tts?.stop()
                    isSpeaking = false
                    onSpeakingState(false)
                }
                recognizer?.destroy()
                recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                recognizer?.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        onStatusChange("Sun rahi hai...")
                    }
                    override fun onBeginningOfSpeech() {
                        onStatusChange("Aapki baat sun rahi hai...")
                    }
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        onStatusChange("Soch rahi hai...")
                    }
                    override fun onError(error: Int) {
                        if (isContinuousMode && !isSpeaking) {
                            mainHandler.postDelayed({ startListening() }, 700)
                        } else {
                            onStatusChange("Tap mic to talk")
                        }
                    }
                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val heard = matches?.firstOrNull()?.trim() ?: ""
                        if (heard.isNotEmpty()) {
                            onUserSpoke(heard)
                        } else if (isContinuousMode) {
                            startListening()
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                }
                recognizer?.startListening(intent)
            } catch (_: Exception) {
                onStatusChange("Mic error")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                recognizer?.stopListening()
                recognizer?.cancel()
            } catch (_: Exception) {}
        }
    }

    fun destroy() {
        isContinuousMode = false
        stopListening()
        tts?.stop()
        tts?.shutdown()
    }
}
