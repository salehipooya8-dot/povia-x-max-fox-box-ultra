package com.pouya.povia.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pouya.povia.data.AppSettings
import com.pouya.povia.data.ReplyMode
import com.pouya.povia.data.SpeechEngine
import com.pouya.povia.services.ModelStatus
import com.pouya.povia.data.VoiceSlot
import com.pouya.povia.data.VoiceSource
import com.pouya.povia.ui.components.PoviaCard
import com.pouya.povia.ui.components.SectionTitle
import com.pouya.povia.ui.components.SwitchRow
import com.pouya.povia.ui.theme.PoviaColors
import com.pouya.povia.utils.PermissionManager

@Composable
fun SettingsScreen(
    settings: AppSettings,
    ttsAvailable: Boolean,
    standbyOn: Boolean,
    bubbleOn: Boolean,
    permissions: List<PermissionManager.Item>,
    ignoringBattery: Boolean,
    onBack: () -> Unit,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onToggleBubble: () -> Unit,
    onToggleStandby: () -> Unit,
    onGrant: (PermissionManager.Item) -> Unit,
    onTestVoice: () -> Unit,
    onClearHistory: () -> Unit,
    onOpen: (Intent) -> Unit,
    voiceCounts: Map<VoiceSlot, Int>,
    recordingSlot: VoiceSlot?,
    onRecord: (VoiceSlot) -> Unit,
    onImport: (VoiceSlot) -> Unit,
    onPlaySlot: (VoiceSlot) -> Unit,
    onDeleteSlot: (VoiceSlot) -> Unit,
    onShowPanel: () -> Unit,
    onToggleWake: (Boolean) -> Unit,
    modelStatus: Map<String, ModelStatus>,
    onDownloadModel: (String) -> Unit,
    diagLines: List<String>,
    diagRunning: Boolean,
    onRunDiag: () -> Unit
) {
    val ctx = LocalContext.current
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(PoviaColors.BgTop, PoviaColors.Bg)))
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت", tint = PoviaColors.Mint)
            }
            Text("تنظیمات", color = PoviaColors.Text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }

        SectionTitle("موتور شنیدن آفلاین (بدون Google)")
        PoviaCard {
            Text(
                "اگر POVIA حرف‌هایت را نمی‌شنود، مشکل معمولاً سرویس گفتار Google گوشی است. این موتور آفلاین داخل خود برنامه کار می‌کند: یک بار دانلود (حدود ۴۰ تا ۶۰ مگابایت، بهتر با وای‌فای) و بعد بدون اینترنت و بدون Google می‌شنود. دقت مدل کوچک فارسی متوسط است؛ واضح و نزدیک میکروفون حرف بزن.",
                color = PoviaColors.TextDim, style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            listOf("fa" to "فارسی", "en" to "انگلیسی").forEach { (code, name) ->
                val st = modelStatus[code] ?: ModelStatus()
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("مدل $name", color = PoviaColors.Text, fontWeight = FontWeight.SemiBold)
                        Text(
                            when {
                                st.installed -> "دانلود شده ✓"
                                st.progress >= 0 -> "در حال دانلود… ${st.progress}٪"
                                st.error != null -> "خطا: ${st.error}"
                                else -> "دانلود نشده"
                            },
                            color = if (st.error != null) PoviaColors.Warn else PoviaColors.TextDim,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (!st.installed && st.progress < 0) {
                        Button(
                            onClick = { onDownloadModel(code) },
                            colors = ButtonDefaults.buttonColors(containerColor = PoviaColors.Mint, contentColor = PoviaColors.Bg)
                        ) { Text("دانلود") }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    SpeechEngine.AUTO to "خودکار",
                    SpeechEngine.VOSK to "فقط آفلاین",
                    SpeechEngine.GOOGLE to "فقط Google"
                ).forEach { (e, label) ->
                    FilterChip(
                        selected = settings.engine == e,
                        onClick = { onUpdate { s -> s.copy(engine = e) } },
                        label = { Text(label) },
                        colors = chipColors()
                    )
                }
            }
        }

        SectionTitle("تشخیص مشکل شنیدن")
        PoviaCard {
            Text(
                "این تست می‌گوید مشکل از مجوز، Google، مدل آفلاین یا خود میکروفون است.",
                color = PoviaColors.TextDim, style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = onRunDiag,
                enabled = !diagRunning,
                colors = ButtonDefaults.buttonColors(containerColor = PoviaColors.Mint, contentColor = PoviaColors.Bg)
            ) { Text(if (diagRunning) "در حال بررسی…" else "اجرای تشخیص") }
            diagLines.forEach {
                Text(it, color = PoviaColors.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
            }
        }

        SectionTitle("دستیار پیش‌فرض و پنل پایین صفحه")
        PoviaCard {
            Text(
                "POVIA را «دستیار دیجیتال» گوشی کن تا با دکمه/اشاره‌ی دستیار (مثلاً نگه داشتن دکمه پاور) از پایین صفحه بالا بیاید و روی هر برنامه‌ای که باز می‌کنی بماند. مسیر: تنظیمات ← برنامه‌ها ← برنامه‌های پیش‌فرض ← دستیار دیجیتال ← POVIA.",
                color = PoviaColors.TextDim, style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onOpen(Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS)) },
                    shape = RoundedCornerShape(24.dp)
                ) { Text("انتخاب دستیار", color = PoviaColors.Mint) }
                OutlinedButton(onClick = onShowPanel, shape = RoundedCornerShape(24.dp)) {
                    Text("نمایش پنل", color = PoviaColors.Mint)
                }
            }
            Spacer(Modifier.height(8.dp))
            SwitchRow(
                "صدا زدن «پویا» (آزمایشی)",
                "با گفتن «پویا» (یا «پویا، واتساپ رو باز کن») پنل بالا می‌آید. نیاز به آماده‌باش، سرویس گفتار Google و مصرف باتری بیشتر دارد؛ ممکن است روی بعضی گوشی‌ها هر چند ثانیه بوق بزند.",
                settings.wakeWord
            ) { onToggleWake(it) }
        }

        SectionTitle("سرویس‌ها")
        PoviaCard {
            SwitchRow(
                "حباب شناور", "نمایش روی برنامه‌های دیگر؛ لمس = باز شدن POVIA و شنود، لمس طولانی = شنود در همان‌جا",
                bubbleOn
            ) { onToggleBubble() }
            SwitchRow(
                "سرویس صوتی (آماده‌باش)", "اعلان دائمی با دکمه شنود. بدون کلمه بیدارباش.",
                standbyOn
            ) { onToggleStandby() }
        }

        SectionTitle("صدای پاسخ")
        PoviaCard {
            var vol by remember(settings.ttsVolume) { mutableFloatStateOf(settings.ttsVolume) }
            var rate by remember(settings.ttsRate) { mutableFloatStateOf(settings.ttsRate) }
            Text("بلندی صدا", color = PoviaColors.Text)
            Slider(
                value = vol, onValueChange = { vol = it }, valueRange = 0.2f..1f,
                onValueChangeFinished = { onUpdate { s -> s.copy(ttsVolume = vol) } },
                colors = SliderDefaults.colors(thumbColor = PoviaColors.Mint, activeTrackColor = PoviaColors.Mint)
            )
            Text("سرعت صحبت", color = PoviaColors.Text)
            Slider(
                value = rate, onValueChange = { rate = it }, valueRange = 0.5f..1.5f,
                onValueChangeFinished = { onUpdate { s -> s.copy(ttsRate = rate) } },
                colors = SliderDefaults.colors(thumbColor = PoviaColors.Mint, activeTrackColor = PoviaColors.Mint)
            )
            OutlinedButton(onClick = onTestVoice, shape = RoundedCornerShape(24.dp)) {
                Text("آزمایش صدا", color = PoviaColors.Mint)
            }
            if (!ttsAvailable) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "صدای این زبان روی گوشی نصب نیست؛ پاسخ‌ها فقط نوشتاری نمایش داده می‌شوند. از تنظیمات تبدیل متن به گفتار، صدای فارسی را نصب کن.",
                    color = PoviaColors.Warn, style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(
                    onClick = { onOpen(Intent("com.android.settings.TTS_SETTINGS")) },
                    shape = RoundedCornerShape(24.dp)
                ) { Text("تنظیمات تبدیل متن به گفتار", color = PoviaColors.Mint) }
            }
        }

        SectionTitle("زبان تشخیص گفتار")
        PoviaCard {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("fa-IR" to "فارسی", "en-US" to "English").forEach { (tag, label) ->
                    FilterChip(
                        selected = settings.language == tag,
                        onClick = { onUpdate { s -> s.copy(language = tag) } },
                        label = { Text(label) },
                        colors = chipColors()
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "اگر زبان کار نکرد، بسته زبان آن باید در سرویس گفتار گوشی (Google) نصب باشد.",
                color = PoviaColors.TextDim, style = MaterialTheme.typography.bodySmall
            )
            OutlinedButton(
                onClick = { onOpen(Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS)) },
                shape = RoundedCornerShape(24.dp)
            ) { Text("تنظیمات ورودی صدا", color = PoviaColors.Mint) }
        }

        SectionTitle("نحوه پاسخ‌گویی")
        PoviaCard {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    ReplyMode.VOICE_AND_TEXT to "صوتی و متنی",
                    ReplyMode.TEXT_ONLY to "فقط متنی",
                    ReplyMode.VOICE_ONLY to "فقط صوتی"
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = settings.replyMode == mode,
                        onClick = { onUpdate { s -> s.copy(replyMode = mode) } },
                        label = { Text(label) },
                        colors = chipColors()
                    )
                }
            }
            SwitchRow("ذخیره تاریخچه فرمان‌ها", "فقط متن فرمان و پاسخ، روی همین گوشی", settings.saveHistory) { v ->
                onUpdate { s -> s.copy(saveHistory = v) }
            }
            OutlinedButton(onClick = onClearHistory, shape = RoundedCornerShape(24.dp)) {
                Text("پاک کردن تاریخچه", color = PoviaColors.Mint)
            }
        }

        SectionTitle("صدای POVIA (صدای ضبط‌شده‌ی خودت)")
        PoviaCard {
            Text(
                "ضبط‌شده: ${voiceCounts.values.count { it > 0 }} از ${VoiceSlot.values().size} جمله",
                color = PoviaColors.Mint, fontWeight = FontWeight.Bold
            )
            Text(
                "برای هر موقعیت تا ۵ صدا ضبط کن یا فایل صوتی بده؛ POVIA یکی را تصادفی پخش می‌کند. جمله‌های متغیر (ساعت، نتیجه محاسبه، جوک…) را نمی‌شود از پیش ضبط کرد و با صدای گوشی (TTS) خوانده می‌شوند.",
                color = PoviaColors.TextDim, style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    VoiceSource.CUSTOM_THEN_TTS to "صدای من، بعد TTS",
                    VoiceSource.TTS_ONLY to "فقط TTS",
                    VoiceSource.CUSTOM_ONLY to "فقط صدای من"
                ).forEach { (src, label) ->
                    FilterChip(
                        selected = settings.voiceSource == src,
                        onClick = { onUpdate { s -> s.copy(voiceSource = src) } },
                        label = { Text(label) },
                        colors = chipColors()
                    )
                }
            }
        }
        VoiceSlot.values().forEach { slot ->
            val count = voiceCounts[slot] ?: 0
            val recording = recordingSlot == slot
            PoviaCard {
                Text("بگو: «${slot.label}»", color = PoviaColors.Text, fontWeight = FontWeight.Bold)
                Text(
                    slot.hint + " — $count صدا ضبط شده",
                    color = PoviaColors.TextDim, style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { onRecord(slot) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (recording) PoviaColors.Warn else PoviaColors.Mint,
                            contentColor = PoviaColors.Bg
                        )
                    ) { Text(if (recording) "توقف ضبط" else "ضبط") }
                    OutlinedButton(onClick = { onImport(slot) }, shape = RoundedCornerShape(24.dp)) {
                        Text("فایل", color = PoviaColors.Mint)
                    }
                    if (count > 0) {
                        OutlinedButton(onClick = { onPlaySlot(slot) }, shape = RoundedCornerShape(24.dp)) {
                            Text("پخش", color = PoviaColors.Mint)
                        }
                        OutlinedButton(onClick = { onDeleteSlot(slot) }, shape = RoundedCornerShape(24.dp)) {
                            Text("حذف", color = PoviaColors.Warn)
                        }
                    }
                }
            }
        }

        SectionTitle("مجوزهای موردنیاز")
        PoviaCard {
            permissions.forEachIndexed { index, p ->
                if (index > 0) Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            p.title + if (p.required) " (ضروری)" else " (اختیاری)",
                            color = PoviaColors.Text, fontWeight = FontWeight.SemiBold
                        )
                        Text(p.why, color = PoviaColors.TextDim, style = MaterialTheme.typography.bodySmall)
                    }
                    if (p.granted) {
                        Text("فعال", color = PoviaColors.Mint, fontWeight = FontWeight.Bold)
                    } else {
                        Button(
                            onClick = { onGrant(p) },
                            colors = ButtonDefaults.buttonColors(containerColor = PoviaColors.Mint, contentColor = PoviaColors.Bg)
                        ) { Text("اعطا") }
                    }
                }
            }
        }

        SectionTitle("راهنمای فعال‌سازی دسترسی‌ها")
        PoviaCard {
            Text(
                "۱) میکروفون را اجازه بده تا فرمان صوتی کار کند.\n" +
                    "۲) برای حباب، «نمایش روی برنامه‌های دیگر» را روشن کن.\n" +
                    "۳) اگر اندروید یا سازنده گوشی اجازه را به‌طور دائمی رد کرده، از «تنظیمات برنامه» وارد Permissions شو و دستی روشنش کن.\n" +
                    "۴) در Honor/MagicOS: تنظیمات ← باتری ← راه‌اندازی برنامه ← POVIA ← «مدیریت دستی» و هر سه گزینه (راه‌اندازی خودکار، راه‌اندازی ثانویه، اجرا در پس‌زمینه) را روشن کن. اگر گزینه «پنجره بازشو در پس‌زمینه» دیدی آن را هم اجازه بده.\n" +
                    "۵) تشخیص گفتار: برنامه Google و «Speech Services by Google» باید نصب و به‌روز باشند و بسته زبان فارسی (و انگلیسی) در تنظیمات صدای Google دانلود شده باشد. بدون سرویس گفتار، می‌توانی فرمان را تایپ کنی.\n" +
                    "تبدیل متن به گفتار: Google صدای فارسی ندارد. برای شنیدن پاسخ فارسی، صدای خودت را در «صدای POVIA» ضبط کن یا یک موتور TTS فارسی دیگر نصب کن؛ در غیر این صورت پاسخ‌ها فقط نوشته می‌شوند.\n" +
                    "۶) دسترسی‌پذیری: تنظیمات ← دسترسی‌پذیری (Accessibility) ← برنامه‌های نصب‌شده ← POVIA را روشن کن. اگر اندروید ۱۳ یا بالاتر گزینه را خاکستری کرد: تنظیمات برنامه ← سه‌نقطه بالا ← «Allow restricted settings» و دوباره تلاش کن.",
                color = PoviaColors.TextDim, style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { onOpen(PermissionManager.appDetailsIntent(ctx)) }, shape = RoundedCornerShape(24.dp)) {
                Text("تنظیمات برنامه", color = PoviaColors.Mint)
            }
        }

        SectionTitle("مصرف باتری")
        PoviaCard {
            Text(
                if (ignoringBattery) "POVIA از بهینه‌سازی باتری مستثنی است؛ سرویس‌ها کمتر کشته می‌شوند."
                else "بهینه‌سازی باتری برای POVIA فعال است و ممکن است حباب یا سرویس در پس‌زمینه بسته شود.",
                color = PoviaColors.Text
            )
            Text(
                "POVIA فقط هنگام شنود از میکروفون استفاده می‌کند و در حالت آماده‌باش شنود پیوسته ندارد، پس مصرف باتری آن ناچیز است.",
                color = PoviaColors.TextDim, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp)
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { onOpen(PermissionManager.batteryIntent()) }, shape = RoundedCornerShape(24.dp)) {
                Text("تنظیمات بهینه‌سازی باتری", color = PoviaColors.Mint)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = PoviaColors.Mint,
    selectedLabelColor = PoviaColors.Bg,
    labelColor = PoviaColors.Text
)
