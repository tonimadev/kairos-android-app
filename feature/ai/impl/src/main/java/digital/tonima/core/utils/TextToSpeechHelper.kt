package digital.tonima.core.utils

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TextToSpeechHelper
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private var tts: TextToSpeech? = null
        private var isInitialized = false
        private var onDoneCallback: (() -> Unit)? = null
        private var pendingText: String? = null

        fun speak(
            text: String,
            onDone: (() -> Unit)? = null,
        ) {
            this.onDoneCallback = onDone
            if (tts == null) {
                pendingText = text
                initTts {
                    pendingText?.let { speakText(it) }
                    pendingText = null
                }
            } else if (isInitialized) {
                speakText(text)
            } else {
                // The engine is still starting: keep only the latest request and speak it once ready.
                pendingText = text
            }
        }

        private fun initTts(onInitSuccess: () -> Unit) {
            tts =
                TextToSpeech(context) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        val result = tts?.setLanguage(Locale.getDefault())
                        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                            Log.e("TTS", "Language not supported")
                            pendingText = null
                            notifyDoneAndClear()
                        } else {
                            isInitialized = true
                            setupUtteranceListener()
                            onInitSuccess()
                        }
                    } else {
                        Log.e("TTS", "Initialization failed")
                        pendingText = null
                        notifyDoneAndClear()
                    }
                }
        }

        private fun setupUtteranceListener() {
            tts?.setOnUtteranceProgressListener(
                object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit

                    override fun onDone(utteranceId: String?) {
                        notifyDoneAndClear()
                    }

                    override fun onError(utteranceId: String?) {
                        notifyDoneAndClear()
                    }
                },
            )
        }

        private fun notifyDoneAndClear() {
            val callback = onDoneCallback
            onDoneCallback = null
            callback?.invoke()
        }

        private fun speakText(text: String) {
            val cleanedText = text.replace(MARKDOWN_SYMBOLS, "")
            val params = android.os.Bundle()
            params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "ai_response")
            val status = tts?.speak(cleanedText, TextToSpeech.QUEUE_FLUSH, params, "ai_response")
            if (status != TextToSpeech.SUCCESS) {
                notifyDoneAndClear()
            }
        }

        fun stop() {
            onDoneCallback = null
            pendingText = null
            tts?.stop()
        }

        fun shutdown() {
            onDoneCallback = null
            pendingText = null
            tts?.stop()
            tts?.shutdown()
            tts = null
            isInitialized = false
        }

        private companion object {
            // Bold/italic/heading/code markers are noise when read aloud.
            val MARKDOWN_SYMBOLS = Regex("[*_#`]+")
        }
    }
