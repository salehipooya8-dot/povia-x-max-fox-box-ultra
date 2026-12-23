package com.pouya.povia.services

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import com.pouya.povia.MainActivity
import com.pouya.povia.PoviaApp
import com.pouya.povia.data.AssistantState
import com.pouya.povia.utils.PermissionManager
import com.pouya.povia.utils.startSafely
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Assistant sheet at the bottom of the screen. It stays over whatever app you open
 * (WhatsApp, Telegram...) until you close it with the X button, so you can keep giving commands.
 */
class PanelService : Service() {

    private lateinit var wm: WindowManager
    private var panel: PanelView? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val controller get() = (application as PoviaApp).controller

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (panel == null) addPanel()
        if (intent?.getBooleanExtra(EXTRA_LISTEN, false) == true) micAction(forceStart = true)
        return START_NOT_STICKY
    }

    private fun addPanel() {
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val view = PanelView(this)
        view.onClose = { stopSelf() }
        view.onMic = { micAction(forceStart = false) }
        view.onConfirm = { controller.confirmPending() }
        view.onCancel = { controller.cancelPending() }
        view.onAccessibility = { startSafely(PermissionManager.accessibilityIntent()) }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL }
        try {
            wm.addView(view, lp)
        } catch (e: Exception) {
            stopSelf()
            return
        }
        panel = view
        ServiceState.panel.value = true
        scope.launch { controller.ui.collect { panel?.render(it) } }
    }

    private fun micAction(forceStart: Boolean) {
        if (!forceStart && controller.ui.value.state == AssistantState.LISTENING) {
            controller.stopListening()
            return
        }
        try {
            if (PermissionManager.hasMic(this)) VoiceService.listen(this) else controller.startListening()
        } catch (e: Exception) {
            controller.startListening()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        panel?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
                // already removed
            }
        }
        panel = null
        ServiceState.panel.value = false
        super.onDestroy()
    }

    companion object {
        const val EXTRA_LISTEN = "com.pouya.povia.extra.PANEL_LISTEN"

        /** Shows the panel; without overlay permission it opens POVIA itself instead. */
        fun show(ctx: Context, listen: Boolean) {
            if (!Settings.canDrawOverlays(ctx)) {
                ctx.startSafely(
                    Intent(ctx, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra(MainActivity.EXTRA_AUTO_LISTEN, listen)
                )
                return
            }
            try {
                ctx.startService(Intent(ctx, PanelService::class.java).putExtra(EXTRA_LISTEN, listen))
            } catch (e: Exception) {
                // system refused to start the service from the background
            }
        }
    }
}
