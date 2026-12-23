package com.pouya.povia.services

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import com.pouya.povia.data.Prefs
import com.pouya.povia.data.VoiceSlot
import com.pouya.povia.utils.PermissionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** The user's own recorded (or imported) voice clips, grouped by reply situation. Stored privately on the phone. */
class VoiceBank(private val ctx: Context, private val prefs: Prefs) {

    private val dir = File(ctx.filesDir, "voice").apply { mkdirs() }
    private var recorder: MediaRecorder? = null
    private var recFile: File? = null
    private var player: MediaPlayer? = null

    private val _counts = MutableStateFlow(scan())
    val counts: StateFlow<Map<VoiceSlot, Int>> = _counts.asStateFlow()

    private val _recording = MutableStateFlow<VoiceSlot?>(null)
    val recording: StateFlow<VoiceSlot?> = _recording.asStateFlow()

    fun clips(slot: VoiceSlot): List<File> =
        dir.listFiles { f -> f.isFile && f.name.startsWith(slot.name + "_") }?.sortedBy { it.name } ?: emptyList()

    fun randomClip(slot: VoiceSlot): File? = clips(slot).randomOrNull()

    private fun scan(): Map<VoiceSlot, Int> = VoiceSlot.values().associateWith { clips(it).size }

    // ---------- recording ----------

    @Suppress("DEPRECATION")
    fun startRecording(slot: VoiceSlot): Boolean {
        if (recorder != null || !PermissionManager.hasMic(ctx)) return false
        if (clips(slot).size >= MAX_CLIPS) return false
        stop()
        val f = File(dir, "${slot.name}_${System.currentTimeMillis()}.m4a")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(44100)
            r.setAudioEncodingBitRate(96000)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            recFile = f
            _recording.value = slot
            true
        } catch (e: Exception) {
            r.release()
            f.delete()
            false
        }
    }

    /** Returns false when the recording was too short and was discarded. */
    fun stopRecording(): Boolean {
        val r = recorder ?: return false
        val f = recFile
        recorder = null
        recFile = null
        _recording.value = null
        var ok = true
        try {
            r.stop()
        } catch (e: RuntimeException) {
            ok = false
            f?.delete()
        } finally {
            r.release()
        }
        _counts.value = scan()
        return ok
    }

    // ---------- import / delete ----------

    fun importClip(slot: VoiceSlot, uri: Uri): Boolean {
        if (clips(slot).size >= MAX_CLIPS) return false
        return try {
            val f = File(dir, "${slot.name}_${System.currentTimeMillis()}.audio")
            ctx.contentResolver.openInputStream(uri)?.use { input -> f.outputStream().use { input.copyTo(it) } }
                ?: return false
            _counts.value = scan()
            true
        } catch (e: Exception) {
            false
        }
    }

    fun deleteAll(slot: VoiceSlot) {
        clips(slot).forEach { it.delete() }
        _counts.value = scan()
    }

    // ---------- playback ----------

    /** Plays [file]; [onDone] runs when playback ends or fails (not when stopped by [stop]). */
    fun play(file: File, onDone: () -> Unit) {
        stop()
        val p = MediaPlayer()
        try {
            val v = prefs.settings.value.ttsVolume
            p.setDataSource(file.absolutePath)
            p.setVolume(v, v)
            p.setOnCompletionListener {
                release(p)
                onDone()
            }
            p.setOnErrorListener { _, _, _ ->
                release(p)
                onDone()
                true
            }
            p.prepare()
            player = p
            p.start()
        } catch (e: Exception) {
            release(p)
            onDone()
        }
    }

    fun playSample(slot: VoiceSlot) {
        randomClip(slot)?.let { play(it) {} }
    }

    fun stop() {
        val p = player ?: return
        player = null
        try {
            p.setOnCompletionListener(null)
            p.setOnErrorListener(null)
            p.stop()
        } catch (e: Exception) {
            // not playing
        }
        p.release()
    }

    private fun release(p: MediaPlayer) {
        if (player === p) player = null
        try {
            p.release()
        } catch (e: Exception) {
            // ignore
        }
    }

    companion object {
        const val MAX_CLIPS = 5
    }
}
