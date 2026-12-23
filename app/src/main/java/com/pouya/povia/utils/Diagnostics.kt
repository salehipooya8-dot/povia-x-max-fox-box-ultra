package com.pouya.povia.utils

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.speech.SpeechRecognizer
import com.pouya.povia.services.SpeechManager
import com.pouya.povia.services.VoskModels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Shows what is really wrong on the phone instead of guessing. */
object Diagnostics {

    private fun installed(ctx: Context, pkg: String): Boolean? = try {
        ctx.packageManager.getApplicationInfo(pkg, 0).enabled
    } catch (e: Exception) {
        null
    }

    suspend fun run(ctx: Context, models: VoskModels): List<String> = withContext(Dispatchers.IO) {
        val out = mutableListOf<String>()
        fun add(ok: Boolean?, msg: String) {
            out += (if (ok == true) "✅ " else if (ok == false) "❌ " else "ℹ️ ") + msg
        }
        add(PermissionManager.hasMic(ctx), "مجوز میکروفون برای POVIA")
        add(SpeechRecognizer.isRecognitionAvailable(ctx), "سرویس تشخیص گفتار اندروید (SpeechRecognizer)")
        val g = installed(ctx, SpeechManager.GOOGLE_APP)
        add(g == true, if (g == null) "برنامه Google روی گوشی نیست" else if (g) "برنامه Google نصب و فعال است" else "برنامه Google غیرفعال است")
        val gt = installed(ctx, "com.google.android.tts")
        add(gt == true, if (gt == null) "Speech Services by Google (صدای گوشی) نصب نیست" else "Speech Services by Google نصب است")
        val ttsEngines = ctx.packageManager.queryIntentServices(Intent("android.intent.action.TTS_SERVICE"), 0).size
        add(ttsEngines > 0, "موتورهای متن‌به‌گفتار روی گوشی: $ttsEngines (صدای فارسی معمولاً در Google نیست)")
        val st = models.status.value
        add(st["fa"]?.installed == true, "مدل آفلاین فارسی: " + if (st["fa"]?.installed == true) "دانلود شده" else "دانلود نشده")
        add(st["en"]?.installed == true, "مدل آفلاین انگلیسی: " + if (st["en"]?.installed == true) "دانلود شده" else "دانلود نشده")

        if (PermissionManager.hasMic(ctx)) {
            val peak = micPeak()
            when {
                peak < 0 -> add(false, "میکروفون باز نشد؛ شاید برنامه‌ی دیگری یا تنظیم حریم خصوصی Honor آن را بسته است.")
                peak < 300 -> add(false, "میکروفون در ۳ ثانیه تقریباً هیچ صدایی نگرفت (سطح $peak). یا حرف نزدی، یا Honor دسترسی میکروفون را به POVIA نمی‌دهد.")
                else -> add(true, "میکروفون کار می‌کند (سطح صدا $peak)")
            }
        }
        out
    }

    /** Records 3 seconds and returns the loudest sample, or -1 if the microphone cannot be opened. */
    private fun micPeak(): Int {
        val rate = 16000
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return -1
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, min * 2)
        } catch (e: Exception) {
            return -1
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return -1
        }
        var peak = 0
        try {
            rec.startRecording()
            val buf = ShortArray(min)
            val end = System.currentTimeMillis() + 3000
            while (System.currentTimeMillis() < end) {
                val n = rec.read(buf, 0, buf.size)
                for (i in 0 until n) peak = maxOf(peak, abs(buf[i].toInt()))
            }
        } catch (e: Exception) {
            return -1
        } finally {
            try { rec.stop() } catch (e: Exception) { /* ignore */ }
            rec.release()
        }
        return peak
    }
}
