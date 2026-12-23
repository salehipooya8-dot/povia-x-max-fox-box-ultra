package com.pouya.povia.services

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.pouya.povia.utils.TextUtils
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.SpeechService

/**
 * Offline speech recognition (no Google, no internet). Used both for commands and for the wake word.
 * Main thread only (model loading runs on a worker thread).
 */
class VoskManager(
    private val ctx: Context,
    val models: VoskModels,
    private val listener: SpeechManager.Listener
) {
    private val main = Handler(Looper.getMainLooper())
    private var model: Model? = null
    private var modelLang: String? = null
    private var service: SpeechService? = null
    private var gen = 0
    private var wakeService: SpeechService? = null
    private var wakeGen = 0

    fun isInstalled(lang: String) = models.modelDir(lang) != null

    private fun loadModel(lang: String): Model {
        val cached = model
        if (cached != null && modelLang == lang) return cached
        val dir = models.modelDir(lang) ?: throw IllegalStateException("مدل دانلود نشده")
        model?.close()
        val m = Model(dir.absolutePath)
        model = m
        modelLang = lang
        return m
    }

    private fun text(json: String?, key: String): String = try {
        JSONObject(json ?: "{}").optString(key, "")
    } catch (e: Exception) {
        ""
    }

    // ---------------- commands ----------------

    fun start(lang: String) {
        release()
        val my = ++gen
        if (!isInstalled(lang)) {
            listener.onFailure("مدل شنیدن آفلاین دانلود نشده. از تنظیمات برنامه دانلودش کن.")
            return
        }
        Thread {
            try {
                val m = loadModel(lang)
                main.post { if (my == gen) begin(m) }
            } catch (e: Throwable) {
                main.post { if (my == gen) listener.onFailure("بارگذاری مدل آفلاین ناموفق بود: ${e.message}") }
            }
        }.start()
    }

    private fun begin(m: Model) {
        try {
            val svc = SpeechService(Recognizer(m, 16000.0f), 16000.0f)
            service = svc
            var delivered = false
            val l = object : org.vosk.android.RecognitionListener {
                override fun onPartialResult(hypothesis: String?) {
                    val t = text(hypothesis, "partial")
                    if (t.isNotBlank()) listener.onPartial(t)
                }

                override fun onResult(hypothesis: String?) = deliver(text(hypothesis, "text"))
                override fun onFinalResult(hypothesis: String?) {
                    val t = text(hypothesis, "text")
                    if (t.isNotBlank()) deliver(t) else if (!delivered) {
                        delivered = true
                        main.post { release(); listener.onFailure("صدایی تشخیص داده نشد. دوباره تلاش کن.") }
                    }
                }

                override fun onError(exception: Exception?) {
                    if (delivered) return
                    delivered = true
                    main.post { release(); listener.onFailure("خطا در موتور آفلاین: ${exception?.message}") }
                }

                override fun onTimeout() {
                    if (delivered) return
                    delivered = true
                    main.post { release(); listener.onFailure("صدایی تشخیص داده نشد. دوباره تلاش کن.") }
                }

                private fun deliver(t: String) {
                    if (t.isBlank() || delivered) return
                    delivered = true
                    main.post { release(); listener.onFinal(listOf(t)) }
                }
            }
            if (!svc.startListening(l, 12000)) {
                release()
                listener.onFailure("میکروفون شروع نشد. مجوز میکروفون یا برنامه‌ی دیگری که میکروفون را گرفته بررسی شود.")
            }
        } catch (e: Throwable) {
            release()
            listener.onFailure("شروع موتور آفلاین ناموفق بود: ${e.message}")
        }
    }

    /** Stops listening; the engine still delivers what it heard so far. */
    fun stop() {
        try {
            service?.stop()
        } catch (e: Exception) {
            release()
        }
    }

    fun release() {
        gen++
        val s = service ?: return
        service = null
        try {
            s.shutdown()
        } catch (e: Exception) {
            // ignore
        }
    }

    // ---------------- wake word ----------------

    fun startWake(lang: String, wakeWords: List<String>, onHit: (String) -> Unit, onError: (String) -> Unit) {
        stopWake()
        val my = ++wakeGen
        if (!isInstalled(lang)) { onError("مدل آفلاین دانلود نشده."); return }
        Thread {
            try {
                val m = loadModel(lang)
                main.post { if (my == wakeGen) beginWake(m, wakeWords, onHit, onError) }
            } catch (e: Throwable) {
                main.post { if (my == wakeGen) onError("بارگذاری مدل آفلاین ناموفق بود: ${e.message}") }
            }
        }.start()
    }

    private fun beginWake(m: Model, words: List<String>, onHit: (String) -> Unit, onError: (String) -> Unit) {
        try {
            val svc = SpeechService(Recognizer(m, 16000.0f), 16000.0f)
            wakeService = svc
            var fired = false
            fun check(t: String) {
                if (fired || t.isBlank()) return
                val n = TextUtils.normalize(t)
                if (words.any { n.contains(it) }) {
                    fired = true
                    main.post { stopWake(); onHit(t) }
                }
            }
            val l = object : org.vosk.android.RecognitionListener {
                override fun onPartialResult(hypothesis: String?) = check(text(hypothesis, "partial"))
                override fun onResult(hypothesis: String?) = check(text(hypothesis, "text"))
                override fun onFinalResult(hypothesis: String?) = check(text(hypothesis, "text"))
                override fun onError(exception: Exception?) {
                    main.post { stopWake(); onError("خطا در گوش‌به‌زنگ: ${exception?.message}") }
                }
                override fun onTimeout() {}
            }
            if (!svc.startListening(l)) {
                stopWake()
                onError("میکروفون برای گوش‌به‌زنگ شروع نشد.")
            }
        } catch (e: Throwable) {
            stopWake()
            onError("شروع گوش‌به‌زنگ ناموفق بود: ${e.message}")
        }
    }

    fun stopWake() {
        wakeGen++
        val s = wakeService ?: return
        wakeService = null
        try {
            s.shutdown()
        } catch (e: Exception) {
            // ignore
        }
    }
}
