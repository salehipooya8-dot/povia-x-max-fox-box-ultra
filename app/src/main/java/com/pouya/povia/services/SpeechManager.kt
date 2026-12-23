package com.pouya.povia.services

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Wraps Android SpeechRecognizer. Main thread only.
 * Tries, in order: default recognizer with language -> default without language ->
 * Google's recognition service directly. If the engine itself is broken, [Listener.onEngineFailure] is called.
 */
class SpeechManager(private val context: Context, private val listener: Listener) {

    interface Listener {
        fun onPartial(text: String)
        fun onFinal(alternatives: List<String>)
        fun onFailure(message: String)
        /** No usable recognition engine on this phone. */
        fun onEngineFailure() {}
    }

    private var recognizer: SpeechRecognizer? = null

    private fun googleInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(GOOGLE_APP, 0)
        true
    } catch (e: Exception) {
        false
    }

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context) || googleInstalled()

    fun start(languageTag: String, withLanguage: Boolean = true, useGoogle: Boolean = false) {
        release()
        val r = try {
            if (useGoogle) {
                SpeechRecognizer.createSpeechRecognizer(context, ComponentName(GOOGLE_APP, GOOGLE_SERVICE))
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        } catch (e: Exception) {
            null
        }
        if (r == null) {
            if (!useGoogle && googleInstalled()) start(languageTag, withLanguage, true) else listener.onEngineFailure()
            return
        }
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onPartialResults(partialResults: Bundle?) {
                val t = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!t.isNullOrBlank()) listener.onPartial(t)
            }

            override fun onResults(results: Bundle?) {
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.filter { it.isNotBlank() }.orEmpty()
                release()
                if (list.isEmpty()) listener.onFailure(messageFor(SpeechRecognizer.ERROR_NO_MATCH))
                else listener.onFinal(list)
            }

            override fun onError(error: Int) {
                release()
                val langProblem = error == 12 || error == 13
                when {
                    langProblem && withLanguage -> start(languageTag, false, useGoogle)
                    !useGoogle && (langProblem || error == SpeechRecognizer.ERROR_CLIENT || error == 11) && googleInstalled() ->
                        start(languageTag, true, true)
                    error == SpeechRecognizer.ERROR_CLIENT || error == 11 -> listener.onEngineFailure()
                    else -> listener.onFailure(messageFor(error))
                }
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            if (withLanguage) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            }
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        try {
            r.startListening(intent)
        } catch (e: Exception) {
            release()
            if (!useGoogle && googleInstalled()) start(languageTag, withLanguage, true) else listener.onEngineFailure()
        }
    }

    /** Stops listening; the recognizer still delivers what it heard so far. */
    fun stop() {
        try {
            recognizer?.stopListening()
        } catch (e: Exception) {
            release()
        }
    }

    fun release() {
        val r = recognizer ?: return
        recognizer = null
        try {
            r.cancel()
            r.destroy()
        } catch (e: Exception) {
            // already released
        }
    }

    private fun messageFor(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
            "صدایی تشخیص داده نشد. دوباره تلاش کن."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "اتصال اینترنت برای تشخیص گفتار مشکل دارد. اینترنت را بررسی کن یا فرمان را تایپ کن."
        SpeechRecognizer.ERROR_AUDIO -> "مشکل در دریافت صدای میکروفون."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "مجوز میکروفون داده نشده است."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "سرویس گفتار مشغول است. چند لحظه بعد دوباره تلاش کن."
        SpeechRecognizer.ERROR_SERVER -> "سرویس تشخیص گفتار پاسخ نداد. دوباره تلاش کن."
        12, 13 -> "سرویس گفتار گوشی این زبان را ندارد. در تنظیمات POVIA «تنظیمات ورودی صدا» را بزن و بسته زبان را در برنامه Google دانلود کن، یا فرمان را تایپ کن."
        else -> "تشخیص گفتار با خطا روبه‌رو شد. دوباره تلاش کن."
    }

    companion object {
        const val GOOGLE_APP = "com.google.android.googlequicksearchbox"
        const val GOOGLE_SERVICE = "com.google.android.voicesearch.serviceapi.GoogleRecognitionService"
    }
}
