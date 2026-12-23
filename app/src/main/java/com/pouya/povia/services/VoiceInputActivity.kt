package com.pouya.povia.services

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.pouya.povia.PoviaApp

/**
 * Invisible helper: opens the phone's own voice-input dialog (usually Google's) and hands the
 * result to POVIA. Used when the SpeechRecognizer API itself does not work on the phone.
 */
class VoiceInputActivity : ComponentActivity() {

    private val controller get() = (application as PoviaApp).controller

    private val launcher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val list = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        if (res.resultCode == RESULT_OK && !list.isNullOrEmpty()) {
            controller.onFinal(list)
        } else {
            controller.report("چیزی دریافت نشد. دوباره تلاش کن یا فرمان را تایپ کن.")
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lang = controller.prefs.settings.value.language
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "بفرمایید…")
        try {
            launcher.launch(i)
        } catch (e: ActivityNotFoundException) {
            controller.report("هیچ سرویس تشخیص گفتاری روی گوشی پیدا نشد. برنامه Google را نصب یا فعال کن، یا فرمان را تایپ کن.")
            finish()
        }
    }
}
