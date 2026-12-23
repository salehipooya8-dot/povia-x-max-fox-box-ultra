package com.pouya.povia

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pouya.povia.utils.Diagnostics
import kotlinx.coroutines.launch
import com.pouya.povia.data.AppSettings
import com.pouya.povia.data.AssistantState
import com.pouya.povia.data.VoiceSlot
import com.pouya.povia.services.OverlayService
import com.pouya.povia.services.ServiceState
import com.pouya.povia.services.VoiceService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

class AssistantViewModel(app: Application) : AndroidViewModel(app) {
    private val c = (app as PoviaApp).controller

    val ui = c.ui
    val settings: StateFlow<AppSettings> = c.prefs.settings
    val ttsAvailable: StateFlow<Boolean> = c.ttsAvailable
    val permissionRequests: SharedFlow<String> = c.permissionRequests
    val bubbleOn: StateFlow<Boolean> = ServiceState.bubble
    val standbyOn: StateFlow<Boolean> = ServiceState.standby
    val voiceCounts = c.bank.counts
    val recordingSlot = c.bank.recording
    val autoListen = MutableStateFlow(false)
    val modelStatus = c.vosk.models.status
    val diagLines = MutableStateFlow<List<String>>(emptyList())
    val diagRunning = MutableStateFlow(false)

    fun downloadModel(lang: String) = c.vosk.models.download(lang)

    fun runDiagnostics() {
        if (diagRunning.value) return
        viewModelScope.launch {
            diagRunning.value = true
            diagLines.value = listOf("در حال بررسی… در پایان ۳ ثانیه نزدیک میکروفون حرف بزن (مثلاً «یک دو سه»).")
            diagLines.value = Diagnostics.run(getApplication(), c.vosk.models)
            diagRunning.value = false
        }
    }

    fun toggleMic() {
        if (ui.value.state == AssistantState.LISTENING) c.stopListening() else c.startListening()
    }

    fun startListening() = c.startListening()
    fun submit(text: String) = c.submitText(text, fromVoice = false)
    fun confirm() = c.confirmPending()
    fun cancel() = c.cancelPending()
    fun clearHistory() = c.clearHistory()
    fun testVoice() = c.testVoice()
    fun dismissError() = c.dismissError()
    fun updateSettings(transform: (AppSettings) -> AppSettings) = c.prefs.update(transform)

    /** Returns false when recording could not start (no permission / limit reached) or was too short. */
    fun toggleRecording(slot: VoiceSlot): Boolean = c.toggleRecording(slot)
    fun playSlot(slot: VoiceSlot) = c.bank.playSample(slot)
    fun deleteSlot(slot: VoiceSlot) = c.bank.deleteAll(slot)
    fun importClip(slot: VoiceSlot, uri: Uri): Boolean = c.bank.importClip(slot, uri)

    fun setStandby(on: Boolean) {
        val ctx = getApplication<Application>()
        try {
            if (on) VoiceService.start(ctx) else VoiceService.stop(ctx)
        } catch (e: Exception) {
            c.report("شروع یا توقف حالت آماده‌باش ممکن نشد.")
        }
    }

    fun setBubble(on: Boolean) {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, OverlayService::class.java)
        try {
            if (on) ctx.startService(intent) else ctx.stopService(intent)
        } catch (e: Exception) {
            c.report("نمایش حباب شناور ممکن نشد.")
        }
    }
}
