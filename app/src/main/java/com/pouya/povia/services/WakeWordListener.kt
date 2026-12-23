package com.pouya.povia.services

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.pouya.povia.AssistantController
import com.pouya.povia.utils.TextUtils

/**
 * "پویا" wake word. Uses the offline engine when its model is installed (no beeps, no Google);
 * otherwise falls back to a restart loop of the phone's recognizer (more battery, may beep).
 */
class WakeWordListener(
    context: Context,
    private val controller: AssistantController,
    private val language: () -> String
) : SpeechManager.Listener {

    private val speech = SpeechManager(context, this)
    private val handler = Handler(Looper.getMainLooper())
    private var running = false
    private var failures = 0
    private val wakeWords = listOf("پویا", "پوویا", "پوییا", "povia", "poya", "pouya", "پوی یا", "پو یا")
        .map { TextUtils.normalize(it) }

    private fun hasWake(text: String): Boolean {
        val t = TextUtils.normalize(text)
        return wakeWords.any { t.contains(it) }
    }

    private fun shortLang() = language().substringBefore('-')

    fun setActive(on: Boolean) {
        if (on == running) return
        running = on
        if (on) {
            failures = 0
            if (controller.vosk.isInstalled(shortLang())) {
                controller.vosk.startWake(
                    shortLang(), wakeWords,
                    onHit = { controller.onWake(it) },
                    onError = { msg -> running = false; controller.report(msg) }
                )
            } else {
                begin()
            }
        } else {
            handler.removeCallbacksAndMessages(null)
            controller.vosk.stopWake()
            speech.release()
        }
    }

    private fun begin() {
        if (running) speech.start(language())
    }

    private fun restart(delayMs: Long) {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ begin() }, delayMs)
    }

    override fun onPartial(text: String) {}

    override fun onFinal(alternatives: List<String>) {
        failures = 0
        val hit = alternatives.firstOrNull { hasWake(it) }
        if (hit != null) controller.onWake(hit) else restart(200)
    }

    override fun onFailure(message: String) {
        failures++
        if (failures > 10) {
            running = false
            controller.report("گوش‌به‌زنگ «پویا» متوقف شد: $message")
        } else {
            restart(if (failures > 3) 3000 else 800)
        }
    }

    override fun onEngineFailure() {
        running = false
        controller.report("گوش‌به‌زنگ «پویا» کار نکرد؛ موتور آفلاین را از تنظیمات دانلود کن.")
    }
}
