package com.pouya.povia.services

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/** Makes POVIA selectable as the phone's "Digital assistant app". */
class PoviaInteractionService : VoiceInteractionService()

class PoviaSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = PoviaSession(this)
}

/** When the assistant gesture/button is used, show POVIA's bottom panel and start listening. */
class PoviaSession(context: Context) : VoiceInteractionSession(context) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        PanelService.show(context.applicationContext, listen = true)
        hide()
    }
}

/**
 * Required by Android for assistant registration only. POVIA does not provide speech recognition
 * for other apps; it uses the phone's own recognizer.
 */
class PoviaRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        listener?.error(SpeechRecognizer.ERROR_CLIENT)
    }

    override fun onCancel(listener: Callback?) {}
    override fun onStopListening(listener: Callback?) {}
}
