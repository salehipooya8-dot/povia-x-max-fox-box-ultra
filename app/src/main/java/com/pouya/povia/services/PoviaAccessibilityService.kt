package com.pouya.povia.services

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.pouya.povia.data.GlobalAct
import com.pouya.povia.utils.TextUtils
import kotlinx.coroutines.delay

enum class TileResult { CHANGED, ALREADY, NOT_FOUND }

/**
 * Lets POVIA act like a user on screen: back/home/recents, notification panel, quick settings,
 * screenshot, lock, taps on labelled buttons, typing and scrolling inside other apps.
 * It is enabled by the user in Android accessibility settings and only acts on voice/text commands.
 */
class PoviaAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    // ---------- global actions ----------

    fun global(act: GlobalAct): Boolean {
        val code = when (act) {
            GlobalAct.BACK -> GLOBAL_ACTION_BACK
            GlobalAct.HOME -> GLOBAL_ACTION_HOME
            GlobalAct.RECENTS -> GLOBAL_ACTION_RECENTS
            GlobalAct.NOTIFICATIONS -> GLOBAL_ACTION_NOTIFICATIONS
            GlobalAct.QUICK_SETTINGS -> GLOBAL_ACTION_QUICK_SETTINGS
            GlobalAct.SCREENSHOT -> if (Build.VERSION.SDK_INT >= 28) GLOBAL_ACTION_TAKE_SCREENSHOT else return false
            GlobalAct.LOCK -> if (Build.VERSION.SDK_INT >= 28) GLOBAL_ACTION_LOCK_SCREEN else return false
            GlobalAct.POWER_MENU -> GLOBAL_ACTION_POWER_DIALOG
        }
        return performGlobalAction(code)
    }

    // ---------- finding and clicking ----------

    private fun roots(): List<AccessibilityNodeInfo> {
        val list = mutableListOf<AccessibilityNodeInfo>()
        rootInActiveWindow?.let { list += it }
        try {
            windows?.forEach { w -> w.root?.let { r -> if (list.none { it == r }) list += r } }
        } catch (e: Exception) {
            // windows not available
        }
        return list
    }

    private fun find(node: AccessibilityNodeInfo?, depth: Int = 0, pred: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (node == null || depth > 45) return null
        if (pred(node)) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val r = find(child, depth + 1, pred)
            if (r != null) return r
        }
        return null
    }

    private fun findAny(pred: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        for (r in roots()) {
            val n = find(r, 0, pred)
            if (n != null) return n
        }
        return null
    }

    private fun matches(n: AccessibilityNodeInfo, labels: List<String>): Boolean {
        val t = TextUtils.normalize(n.text?.toString().orEmpty())
        val d = TextUtils.normalize(n.contentDescription?.toString().orEmpty())
        return labels.any { l -> (t.isNotEmpty() && t.contains(l)) || (d.isNotEmpty() && d.contains(l)) }
    }

    private fun clickNode(n: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = n
        var hops = 0
        while (cur != null && hops < 6) {
            if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            cur = cur.parent
            hops++
        }
        return false
    }

    /** Waits up to [timeoutMs] for a node whose text/description contains one of [labels] and taps it. */
    suspend fun clickLabel(labels: List<String>, timeoutMs: Long = 4000): Boolean {
        val ls = labels.map { TextUtils.normalize(it) }.filter { it.isNotBlank() }
        if (ls.isEmpty()) return false
        val end = SystemClock.elapsedRealtime() + timeoutMs
        do {
            val n = findAny { matches(it, ls) }
            if (n != null && clickNode(n)) return true
            delay(300)
        } while (SystemClock.elapsedRealtime() < end)
        return false
    }

    fun typeText(text: String): Boolean {
        val target = roots().firstNotNullOfOrNull { it.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }
            ?: findAny { it.isEditable } ?: return false
        val existing = target.text?.toString().orEmpty()
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, existing + text)
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun scroll(down: Boolean): Boolean {
        val n = findAny { it.isScrollable } ?: return false
        return n.performAction(
            if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        )
    }

    // ---------- quick settings tiles ----------

    private fun tileState(node: AccessibilityNodeInfo): Boolean? {
        var cur: AccessibilityNodeInfo? = node
        var hops = 0
        while (cur != null && hops < 3) {
            if (cur.isCheckable) return cur.isChecked
            if (Build.VERSION.SDK_INT >= 30) {
                val sd = TextUtils.normalize(cur.stateDescription?.toString().orEmpty())
                if (sd.isNotEmpty()) {
                    if (sd.contains("خاموش") || sd == "off" || sd.contains("off")) return false
                    if (sd.contains("روشن") || sd == "on" || sd.contains("on")) return true
                }
            }
            val cd = TextUtils.normalize(cur.contentDescription?.toString().orEmpty())
            if (cd.endsWith("خاموش") || cd.endsWith(" off")) return false
            if (cd.endsWith("روشن") || cd.endsWith(" on")) return true
            cur = cur.parent
            hops++
        }
        return null
    }

    /** Opens quick settings, flips the tile if needed ([desired] null = just toggle), then closes the panel. */
    suspend fun setTile(labels: List<String>, desired: Boolean?): TileResult {
        performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        delay(900)
        val ls = labels.map { TextUtils.normalize(it) }
        var result = TileResult.NOT_FOUND
        val end = SystemClock.elapsedRealtime() + 3500
        loop@ while (SystemClock.elapsedRealtime() < end) {
            for (l in ls) {
                val node = findAny { matches(it, listOf(l)) } ?: continue
                val state = tileState(node)
                result = if (desired != null && state == desired) {
                    TileResult.ALREADY
                } else if (clickNode(node)) {
                    TileResult.CHANGED
                } else {
                    TileResult.NOT_FOUND
                }
                if (result != TileResult.NOT_FOUND) break@loop
            }
            delay(300)
        }
        delay(400)
        performGlobalAction(GLOBAL_ACTION_BACK)
        return result
    }

    companion object {
        @Volatile
        var instance: PoviaAccessibilityService? = null

        fun isEnabled(ctx: Context): Boolean {
            val enabled = Settings.Secure.getString(
                ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val me = ComponentName(ctx, PoviaAccessibilityService::class.java).flattenToString()
            return enabled.split(':').any { it.equals(me, ignoreCase = true) }
        }
    }
}
