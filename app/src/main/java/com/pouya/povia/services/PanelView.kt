package com.pouya.povia.services

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.pouya.povia.data.AssistantState
import com.pouya.povia.data.UiState

/** Bottom assistant panel drawn over other apps (like a voice-assistant sheet). */
class PanelView(ctx: Context) : FrameLayout(ctx) {

    var onMic: () -> Unit = {}
    var onClose: () -> Unit = {}
    var onConfirm: () -> Unit = {}
    var onCancel: () -> Unit = {}
    var onAccessibility: () -> Unit = {}

    private val mint = 0xFF7CF5C8.toInt()
    private val warn = 0xFFFFB86B.toInt()
    private val statusT = label(13f, mint, bold = true)
    private val recT = label(16f, 0xFFE6FFF4.toInt())
    private val replyT = label(15f, mint)
    private val mic = button("🎤", 26f, mint, Color.BLACK, round = true)
    private val confirmRow = LinearLayout(ctx)
    private val a11yBtn = button("فعال‌سازی دسترسی‌پذیری", 14f, 0xFF123528.toInt(), mint)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun label(size: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
    }

    private fun button(text: String, size: Float, bg: Int, fg: Int, round: Boolean = false) = TextView(context).apply {
        this.text = text
        textSize = size
        setTextColor(fg)
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        background = GradientDrawable().apply {
            setColor(bg)
            if (round) shape = GradientDrawable.OVAL else cornerRadius = dp(22).toFloat()
        }
        if (!round) setPadding(dp(16), dp(10), dp(16), dp(10))
    }

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        setPadding(dp(10), 0, dp(10), dp(14))
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(16))
            background = GradientDrawable().apply {
                setColor(0xF50C241A.toInt())
                cornerRadius = dp(30).toFloat()
                setStroke(dp(1), 0x557CF5C8)
            }
        }
        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        val title = label(16f, mint, bold = true).apply { text = "POVIA" }
        header.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(statusT)
        val close = label(20f, 0xFF8FB5A4.toInt()).apply {
            text = "  ✕  "
            setOnClickListener { onClose() }
        }
        header.addView(close)
        card.addView(header)
        card.addView(recT, lp(top = 8))
        card.addView(replyT, lp(top = 4))

        confirmRow.gravity = Gravity.CENTER
        val yes = button("تأیید", 15f, mint, Color.BLACK).apply { setOnClickListener { onConfirm() } }
        val no = button("لغو", 15f, 0xFF123528.toInt(), 0xFFE6FFF4.toInt()).apply { setOnClickListener { onCancel() } }
        confirmRow.addView(yes, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        confirmRow.addView(no)
        card.addView(confirmRow, lp(top = 10))

        a11yBtn.setOnClickListener { onAccessibility() }
        card.addView(a11yBtn, lp(top = 10))

        mic.setOnClickListener { onMic() }
        card.addView(mic, LinearLayout.LayoutParams(dp(68), dp(68)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(12)
        })
        addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        render(UiState())
    }

    private fun lp(top: Int) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(top) }

    fun render(ui: UiState) {
        statusT.text = when (ui.state) {
            AssistantState.READY -> "آماده"
            AssistantState.LISTENING -> "در حال شنیدن…"
            AssistantState.PROCESSING -> "در حال پردازش…"
            AssistantState.EXECUTING -> "در حال اجرا…"
        }
        recT.text = if (ui.state == AssistantState.LISTENING && ui.partial.isNotBlank()) ui.partial
        else ui.recognized.ifBlank { "بگو: «واتساپ رو باز کن»" }
        val msg = ui.error ?: ui.reply
        replyT.text = msg
        replyT.visibility = if (msg.isBlank()) GONE else VISIBLE
        confirmRow.visibility = if (ui.pending != null) VISIBLE else GONE
        a11yBtn.visibility = if (ui.needsAccessibility) VISIBLE else GONE
        val listening = ui.state == AssistantState.LISTENING
        mic.text = if (listening) "■" else "🎤"
        (mic.background as GradientDrawable).setColor(if (listening) warn else mint)
    }
}
