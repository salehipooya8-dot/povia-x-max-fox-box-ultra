package com.pouya.povia.services

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

data class ModelStatus(val installed: Boolean = false, val progress: Int = -1, val error: String? = null)

/** Offline speech models (Vosk). Downloaded once from alphacephei.com, then work without internet or Google. */
class VoskModels(private val ctx: Context) {

    private val root = File(ctx.filesDir, "vosk").apply { mkdirs() }

    private val candidates = mapOf(
        "fa" to listOf("vosk-model-small-fa-0.42", "vosk-model-small-fa-0.5", "vosk-model-small-fa-0.4"),
        "en" to listOf("vosk-model-small-en-us-0.15")
    )

    private val _status = MutableStateFlow(candidates.keys.associateWith { ModelStatus(installed = modelDir(it) != null) })
    val status: StateFlow<Map<String, ModelStatus>> = _status.asStateFlow()

    fun modelDir(lang: String): File? = File(root, lang).takeIf { it.isDirectory && File(it, "am").exists() }

    private fun set(lang: String, st: ModelStatus) {
        _status.value = _status.value + (lang to st)
    }

    fun download(lang: String) {
        val ids = candidates[lang] ?: return
        if ((_status.value[lang]?.progress ?: -1) >= 0) return
        set(lang, ModelStatus(progress = 0))
        Thread {
            var err: String? = null
            for (id in ids) {
                try {
                    fetch(lang, id)
                    set(lang, ModelStatus(installed = true))
                    return@Thread
                } catch (e: FileNotFoundException) {
                    err = "فایل مدل روی سرور پیدا نشد."
                } catch (e: Exception) {
                    err = e.message ?: "دانلود ناموفق بود."
                    break
                }
            }
            set(lang, ModelStatus(installed = false, error = err ?: "دانلود ناموفق بود."))
        }.start()
    }

    private fun fetch(lang: String, id: String) {
        val conn = URL("https://alphacephei.com/vosk/models/$id.zip").openConnection() as HttpURLConnection
        conn.connectTimeout = 20000
        conn.readTimeout = 30000
        conn.connect()
        if (conn.responseCode != 200) throw FileNotFoundException("HTTP ${conn.responseCode}")
        val total = conn.contentLengthLong
        val zip = File(ctx.cacheDir, "$id.zip")
        conn.inputStream.use { input ->
            zip.outputStream().use { out ->
                val buf = ByteArray(65536)
                var read = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    read += n
                    if (total > 0) set(lang, ModelStatus(progress = (read * 90 / total).toInt().coerceIn(0, 90)))
                }
            }
        }
        set(lang, ModelStatus(progress = 92))
        val tmp = File(root, "${lang}_tmp")
        tmp.deleteRecursively()
        tmp.mkdirs()
        ZipInputStream(zip.inputStream().buffered()).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                val name = e.name.substringAfter('/', "")
                if (name.isNotEmpty()) {
                    val f = File(tmp, name)
                    if (!f.canonicalPath.startsWith(tmp.canonicalPath)) throw SecurityException("فایل زیپ نامعتبر")
                    if (e.isDirectory) f.mkdirs() else {
                        f.parentFile?.mkdirs()
                        f.outputStream().use { zis.copyTo(it) }
                    }
                }
                zis.closeEntry()
                e = zis.nextEntry
            }
        }
        zip.delete()
        if (!File(tmp, "am").exists()) throw IOException("مدل دانلودشده ناقص است.")
        File(root, lang).deleteRecursively()
        tmp.renameTo(File(root, lang))
    }
}
