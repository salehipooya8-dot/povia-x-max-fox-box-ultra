package com.pouya.povia.commands

import android.Manifest
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.SmsManager
import android.view.KeyEvent
import com.pouya.povia.data.BrightnessMode
import com.pouya.povia.data.Command
import com.pouya.povia.data.ExecResult
import com.pouya.povia.data.GlobalAct
import com.pouya.povia.data.MediaAct
import com.pouya.povia.data.PendingAction
import com.pouya.povia.data.QuickToggle
import com.pouya.povia.data.RingerKind
import com.pouya.povia.data.SettingsTarget
import com.pouya.povia.data.Talk
import com.pouya.povia.data.VoiceSlot
import com.pouya.povia.services.PoviaAccessibilityService
import com.pouya.povia.services.TileResult
import com.pouya.povia.utils.Calc
import com.pouya.povia.utils.DateText
import com.pouya.povia.utils.PermissionManager
import com.pouya.povia.utils.TextUtils
import com.pouya.povia.utils.startSafely
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Executes only whitelisted commands. No shell, no arbitrary code.
 * Calls and messages are never sent without an explicit user confirmation.
 */
class CommandEngine(private val ctx: Context) {
    private val launcher = AppLauncher(ctx)
    private val settings = SettingsManager(ctx)
    private val flashlight = FlashlightController(ctx)
    private val contacts = ContactFinder(ctx)
    private val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val a11y get() = PoviaAccessibilityService.instance

    private val jokes = listOf(
        "معلم پرسید: چرا دیر آمدی؟ شاگرد گفت: چون تابلو نوشته بود مدرسه، آهسته برانید!",
        "به کامپیوتر گفتم خسته‌ای؟ گفت نه، فقط یه کم هنگ کردم.",
        "یکی از دوستم پرسید گوشی‌ات چند گیگه؟ گفتم سنگینیش به گیگ نیست، به شارژه.",
        "ماهی‌ها چرا کامپیوتر ندارن؟ چون از نت می‌ترسن!"
    )

    private fun ok(msg: String, slot: VoiceSlot? = VoiceSlot.DONE) = ExecResult(msg, true, slot = slot)
    private fun fail(msg: String) = ExecResult(msg, false, slot = VoiceSlot.FAILED)
    private fun info(msg: String) = ExecResult(msg, true, slot = null)
    private fun needA11y(msg: String) =
        ExecResult(msg, false, needsAccessibility = true, slot = VoiceSlot.FAILED)

    suspend fun execute(cmd: Command): ExecResult = try {
        refine(cmd, dispatch(cmd))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        fail("اجرای فرمان با خطا روبه‌رو شد. دوباره تلاش کن.")
    }

    private suspend fun dispatch(cmd: Command): ExecResult = when (cmd) {
        is Command.OpenApp -> {
            val app = launcher.findInText(cmd.query) ?: launcher.find(cmd.query)
            when {
                app == null -> fail("برنامه‌ای با این نام پیدا نکردم.")
                launcher.launch(app) -> ok("«${app.label}» باز شد.")
                else -> fail("نتوانستم «${app.label}» را باز کنم.")
            }
        }

        is Command.MaybeApp -> {
            val app = launcher.findInText(cmd.query)
            when {
                app == null -> ExecResult("", false, notUnderstood = true)
                launcher.launch(app) -> ok("«${app.label}» باز شد.")
                else -> fail("نتوانستم «${app.label}» را باز کنم.")
            }
        }

        is Command.OpenSettings -> openSettingsResult(cmd.target)

        is Command.Toggle -> toggle(cmd)

        Command.VolumeUp -> changeVolume(AudioManager.ADJUST_RAISE)
        Command.VolumeDown -> changeVolume(AudioManager.ADJUST_LOWER)
        is Command.VolumeSet -> {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, max * cmd.percent / 100, AudioManager.FLAG_SHOW_UI)
            ok("صدای رسانه روی ${cmd.percent} درصد قرار گرفت.")
        }

        is Command.Ringer -> ringer(cmd.kind)
        is Command.Brightness -> brightness(cmd.mode)

        Command.OpenCamera -> startOrFail(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "دوربین باز شد.", "برنامه دوربین پیدا نشد.")

        Command.OpenGallery -> {
            val i = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
            if (ctx.startSafely(i)) ok("گالری باز شد.") else {
                val app = launcher.find("gallery") ?: launcher.find("photos")
                if (app != null && launcher.launch(app)) ok("گالری باز شد.") else fail("برنامه گالری پیدا نشد.")
            }
        }

        Command.OpenCalculator -> {
            val i = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)
            if (ctx.startSafely(i)) ok("ماشین‌حساب باز شد.") else {
                val app = launcher.find("calculator") ?: launcher.find("ماشین حساب")
                if (app != null && launcher.launch(app)) ok("ماشین‌حساب باز شد.") else fail("برنامه ماشین‌حساب پیدا نشد.")
            }
        }

        is Command.Flashlight -> when {
            !flashlight.isSupported -> fail("این دستگاه چراغ‌قوه ندارد.")
            flashlight.set(cmd.on) -> ok(if (cmd.on) "چراغ‌قوه روشن شد." else "چراغ‌قوه خاموش شد.")
            else -> fail("چراغ‌قوه در دسترس نیست؛ شاید دوربین در حال استفاده است.")
        }

        is Command.Call -> {
            if (!PermissionManager.hasContacts(ctx)) permissionResult("برای پیدا کردن مخاطب، مجوز مخاطبین لازم است.", Manifest.permission.READ_CONTACTS)
            else {
                val m = withContext(Dispatchers.IO) { contacts.findBest(cmd.query) }
                if (m == null) fail("مخاطبی با این نام پیدا نکردم.")
                else ExecResult(
                    "با ${m.name} تماس بگیرم؟ بگو «بله» یا «لغو».", true,
                    pending = PendingAction.Call(m.name, m.number), slot = VoiceSlot.CONFIRM
                )
            }
        }

        is Command.SendMessage -> {
            if (cmd.body.isBlank()) {
                fail("چه پیامی بفرستم؟ مثلاً بگو: به علی پیام بده سلام.")
            } else if (!PermissionManager.hasContacts(ctx)) {
                permissionResult("برای پیدا کردن مخاطب، مجوز مخاطبین لازم است.", Manifest.permission.READ_CONTACTS)
            } else {
                val m = withContext(Dispatchers.IO) { contacts.findBest(cmd.target) }
                if (m == null) fail("مخاطب را پیدا نکردم.")
                else ExecResult(
                    "این پیام را برای ${m.name} بفرستم؟ «${cmd.body}»", true,
                    pending = PendingAction.SendMessage(m.name, m.number, cmd.body, cmd.app), slot = VoiceSlot.CONFIRM
                )
            }
        }

        is Command.OpenChat -> openChat(cmd)

        is Command.Global -> global(cmd.act)

        is Command.ClickText -> {
            val svc = a11y
            if (svc == null) needA11y("برای لمس دکمه‌ها در برنامه‌های دیگر، «دسترسی‌پذیری» POVIA را فعال کن.")
            else if (svc.clickLabel(listOf(cmd.label), 3500)) ok("روی «${cmd.label}» زدم.")
            else fail("روی صفحه چیزی با نام «${cmd.label}» پیدا نکردم.")
        }

        is Command.TypeText -> {
            val svc = a11y
            if (svc == null) needA11y("برای تایپ در برنامه‌های دیگر، «دسترسی‌پذیری» POVIA را فعال کن.")
            else if (svc.typeText(cmd.text)) ok("نوشتم.") else fail("کادر متنی فعالی پیدا نکردم؛ اول روی کادر بزن.")
        }

        is Command.Scroll -> {
            val svc = a11y
            if (svc == null) needA11y("برای اسکرول در برنامه‌های دیگر، «دسترسی‌پذیری» POVIA را فعال کن.")
            else if (svc.scroll(cmd.down)) ok(if (cmd.down) "پایین رفتم." else "بالا رفتم.") else fail("چیزی برای اسکرول پیدا نکردم.")
        }

        is Command.Media -> {
            val code = when (cmd.act) {
                MediaAct.PLAY_PAUSE -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                MediaAct.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
                MediaAct.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
                MediaAct.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
                MediaAct.PREV -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            }
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
            ok("انجام شد.")
        }

        Command.TimeNow -> info(DateText.nowFa())
        Command.DateToday -> info(DateText.todayFa())
        Command.BatteryLevel -> {
            val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            info("باتری $pct درصد است" + if (bm.isCharging) " و در حال شارژ است." else ".")
        }

        is Command.SetAlarm -> {
            val i = Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, cmd.hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, cmd.minute)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "POVIA")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            val t = "%02d:%02d".format(cmd.hour, cmd.minute)
            startOrFail(i, "آلارم برای ساعت $t تنظیم شد.", "برنامه ساعت برای تنظیم آلارم پیدا نشد.")
        }

        is Command.SetTimer -> {
            val i = Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, cmd.seconds)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            val min = cmd.seconds / 60
            val sec = cmd.seconds % 60
            val txt = if (min > 0 && sec > 0) "$min دقیقه و $sec ثانیه" else if (min > 0) "$min دقیقه" else "$sec ثانیه"
            startOrFail(i, "تایمر $txt شروع شد.", "برنامه ساعت برای تایمر پیدا نشد.")
        }

        is Command.WebSearch -> {
            val i = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, cmd.query)
            if (ctx.startSafely(i)) ok("در اینترنت جست‌وجو شد: ${cmd.query}")
            else startOrFail(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(cmd.query))),
                "در اینترنت جست‌وجو شد: ${cmd.query}", "مرورگر پیدا نشد."
            )
        }

        is Command.Navigate -> {
            if (cmd.place.isBlank()) {
                val app = launcher.find("maps")
                if (app != null && launcher.launch(app)) ok("نقشه باز شد.") else fail("برنامه نقشه پیدا نشد.")
            } else {
                val i = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(cmd.place)))
                startOrFail(i, "«${cmd.place}» روی نقشه باز شد.", "برنامه نقشه پیدا نشد.")
            }
        }

        is Command.Calculate -> {
            val v = Calc.eval(cmd.expression)
            if (v == null || v.isNaN() || v.isInfinite()) fail("نتوانستم این محاسبه را انجام بدهم.")
            else {
                val txt = if (v == Math.floor(v) && Math.abs(v) < 1e12) v.toLong().toString() else "%.4f".format(v).trimEnd('0').trimEnd('.')
                info("حاصل می‌شود $txt")
            }
        }

        is Command.SmallTalk -> when (cmd.kind) {
            Talk.GREETING -> ExecResult("سلام! من پویا هستم. چه کاری برات انجام بدم؟", true, slot = VoiceSlot.GREETING)
            Talk.NAME -> info("من POVIA هستم، دستیار صوتی فارسی گوشی تو.")
            Talk.HOW_ARE_YOU -> ExecResult("ممنون، آماده‌ام. تو چطوری؟", true, slot = VoiceSlot.GREETING)
            Talk.THANKS -> ExecResult("خواهش می‌کنم!", true, slot = VoiceSlot.THANKS)
            Talk.JOKE -> info(jokes.random())
        }

        Command.Unknown -> ExecResult("", false, notUnderstood = true)
    }

    // ---------- confirmed actions ----------

    suspend fun confirm(action: PendingAction): ExecResult = try {
        refineConfirm(action, when (action) {
            is PendingAction.Call -> {
                val uri = Uri.fromParts("tel", action.number, null)
                if (PermissionManager.hasCallPhone(ctx)) {
                    if (ctx.startSafely(Intent(Intent.ACTION_CALL, uri))) ok("در حال تماس با ${action.name}.") else fail("تماس برقرار نشد.")
                } else {
                    if (ctx.startSafely(Intent(Intent.ACTION_DIAL, uri)))
                        ok("شماره‌گیر با شماره ${action.name} باز شد؛ دکمه تماس را بزن.")
                    else fail("شماره‌گیر پیدا نشد.")
                }
            }
            is PendingAction.SendMessage -> sendMessage(action)
        })
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        fail("انجام کار با خطا روبه‌رو شد.")
    }

    private val sendLabels = listOf("Send", "ارسال", "فرستادن", "Send message")

    private suspend fun sendMessage(a: PendingAction.SendMessage): ExecResult {
        val app = a.app?.let { TextUtils.normalize(it) }
        val digits = a.number.filter { it.isDigit() || it == '+' }
        return when {
            app == null || app == "پیامک" || app == "اس ام اس" || app == "sms" -> sendSms(a, digits)
            app.contains("واتس") || app.contains("whatsapp") -> sendWhatsApp(a, digits)
            else -> shareToApp(a, app)
        }
    }

    private suspend fun sendSms(a: PendingAction.SendMessage, number: String): ExecResult {
        if (PermissionManager.granted(ctx, Manifest.permission.SEND_SMS)) {
            return try {
                @Suppress("DEPRECATION")
                val sms = if (android.os.Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java) else SmsManager.getDefault()
                val parts = sms.divideMessage(a.body)
                sms.sendMultipartTextMessage(number, null, parts, null, null)
                ok("پیامک برای ${a.name} ارسال شد.")
            } catch (e: Exception) {
                fail("ارسال پیامک ممکن نشد.")
            }
        }
        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).putExtra("sms_body", a.body)
        if (!ctx.startSafely(i)) return fail("برنامه پیامک پیدا نشد.")
        val svc = a11y
        return if (svc != null && svc.clickLabel(sendLabels, 6000)) ok("پیامک برای ${a.name} ارسال شد.")
        else ok("متن پیامک آماده شد؛ دکمه ارسال را بزن. (برای ارسال خودکار، مجوز پیامک یا دسترسی‌پذیری را فعال کن.)")
    }

    private suspend fun sendWhatsApp(a: PendingAction.SendMessage, number: String): ExecResult {
        var intl = number.trimStart('+')
        if (intl.startsWith("00")) intl = intl.drop(2)
        if (intl.startsWith("09")) intl = "98" + intl.drop(1)
        val pkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { launcher.isInstalled(it) }
            ?: return fail("واتساپ روی گوشی نصب نیست.")
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$intl?text=" + Uri.encode(a.body))).setPackage(pkg)
        if (!ctx.startSafely(i)) return fail("نتوانستم واتساپ را باز کنم.")
        val svc = a11y
        return if (svc != null && svc.clickLabel(sendLabels, 8000)) ok("پیام برای ${a.name} در واتساپ ارسال شد.")
        else ok("پیام در واتساپ آماده شد؛ دکمه ارسال را بزن. (برای ارسال خودکار، دسترسی‌پذیری را فعال کن.)")
    }

    /** Generic apps (Telegram, Eitaa, Bale...): share the text, then try to pick the contact and press send. */
    private suspend fun shareToApp(a: PendingAction.SendMessage, appName: String): ExecResult {
        val app = launcher.find(appName) ?: return fail("برنامه «$appName» روی گوشی نصب نیست.")
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, a.body).setPackage(app.pkg)
        if (!ctx.startSafely(i)) return fail("نتوانستم «${app.label}» را باز کنم.")
        val svc = a11y ?: return ok("متن در «${app.label}» آماده شد؛ مخاطب را انتخاب کن و ارسال را بزن. (برای ارسال خودکار، دسترسی‌پذیری را فعال کن.)")
        if (!svc.clickLabel(listOf(a.name), 9000)) {
            return ok("متن در «${app.label}» آماده شد ولی «${a.name}» را در فهرست پیدا نکردم؛ خودت انتخابش کن.")
        }
        return if (svc.clickLabel(sendLabels, 6000)) ok("پیام برای ${a.name} در «${app.label}» ارسال شد.")
        else ok("مخاطب انتخاب شد؛ اگر پیام نرفت دکمه ارسال را بزن.")
    }

    /** Picks the recordable sentence that matches what actually happened. */
    private fun refine(cmd: Command, r: ExecResult): ExecResult {
        if (r.notUnderstood) return r
        val slot: VoiceSlot? = when {
            r.needsAccessibility -> VoiceSlot.NEED_A11Y
            r.needsPermission != null -> VoiceSlot.NEED_PERM
            r.pending != null -> VoiceSlot.CONFIRM
            !r.success -> when {
                r.message.contains("مخاطب") -> VoiceSlot.CONTACT_NOT_FOUND
                cmd is Command.OpenApp || cmd is Command.MaybeApp -> VoiceSlot.NOT_FOUND
                cmd is Command.SendMessage && cmd.body.isBlank() -> VoiceSlot.ASK_BODY
                else -> VoiceSlot.FAILED
            }
            else -> when (cmd) {
                is Command.OpenApp, is Command.MaybeApp, is Command.OpenSettings, Command.OpenCamera,
                Command.OpenGallery, Command.OpenCalculator, is Command.OpenChat, is Command.Navigate -> VoiceSlot.OPENED
                is Command.Toggle -> when {
                    r.message.contains("از قبل") -> VoiceSlot.ALREADY
                    cmd.on -> VoiceSlot.ON
                    else -> VoiceSlot.OFF
                }
                is Command.Flashlight -> if (cmd.on) VoiceSlot.ON else VoiceSlot.OFF
                Command.VolumeUp -> VoiceSlot.VOLUME_UP
                Command.VolumeDown -> VoiceSlot.VOLUME_DOWN
                is Command.Brightness -> VoiceSlot.BRIGHTNESS
                is Command.Ringer -> when {
                    cmd.kind == RingerKind.NORMAL -> VoiceSlot.NORMAL_RING
                    cmd.kind == RingerKind.VIBRATE || r.message.contains("ویبره") -> VoiceSlot.VIBRATE
                    else -> VoiceSlot.SILENT
                }
                is Command.Global -> when (cmd.act) {
                    GlobalAct.SCREENSHOT -> VoiceSlot.SCREENSHOT
                    GlobalAct.LOCK -> VoiceSlot.LOCKED
                    GlobalAct.NOTIFICATIONS, GlobalAct.QUICK_SETTINGS, GlobalAct.RECENTS, GlobalAct.POWER_MENU -> VoiceSlot.PANEL_OPENED
                    else -> VoiceSlot.DONE
                }
                is Command.SetAlarm -> VoiceSlot.ALARM_SET
                is Command.SetTimer -> VoiceSlot.TIMER_SET
                is Command.WebSearch -> VoiceSlot.SEARCHING
                is Command.ClickText -> VoiceSlot.TAPPED
                is Command.TypeText -> VoiceSlot.TYPED
                is Command.Scroll -> VoiceSlot.SCROLLED
                is Command.SmallTalk -> when (cmd.kind) {
                    Talk.GREETING -> VoiceSlot.GREETING
                    Talk.THANKS -> VoiceSlot.THANKS
                    Talk.HOW_ARE_YOU -> VoiceSlot.HOW_ARE_YOU
                    Talk.NAME -> VoiceSlot.NAME
                    Talk.JOKE -> null
                }
                Command.TimeNow, Command.DateToday, Command.BatteryLevel, is Command.Calculate -> null
                else -> VoiceSlot.DONE
            }
        }
        return r.copy(slot = slot)
    }

    private fun refineConfirm(action: PendingAction, r: ExecResult): ExecResult {
        val slot = if (!r.success) VoiceSlot.FAILED else when (action) {
            is PendingAction.Call -> if (r.message.contains("شماره‌گیر")) VoiceSlot.DIALER else VoiceSlot.CALLING
            is PendingAction.SendMessage -> if (r.message.contains("آماده")) VoiceSlot.MSG_READY else VoiceSlot.MSG_SENT
        }
        return r.copy(slot = slot)
    }

    private suspend fun openChat(cmd: Command.OpenChat): ExecResult {
        if (!PermissionManager.hasContacts(ctx)) {
            return permissionResult("برای پیدا کردن مخاطب، مجوز مخاطبین لازم است.", Manifest.permission.READ_CONTACTS)
        }
        val m = withContext(Dispatchers.IO) { contacts.findBest(cmd.target) } ?: return fail("مخاطب را پیدا نکردم.")
        val digits = m.number.filter { it.isDigit() || it == '+' }
        var intl = digits.trimStart('+')
        if (intl.startsWith("00")) intl = intl.drop(2)
        if (intl.startsWith("09")) intl = "98" + intl.drop(1)
        val app = cmd.app?.let { TextUtils.normalize(it) }
        return when {
            app == null || app.contains("واتس") || app.contains("whatsapp") -> {
                val pkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { launcher.isInstalled(it) }
                if (pkg == null) fail("واتساپ روی گوشی نصب نیست.")
                else if (ctx.startSafely(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$intl")).setPackage(pkg)))
                    ok("چت ${m.name} در واتساپ باز شد.")
                else fail("نتوانستم چت را باز کنم.")
            }
            app.contains("تلگرام") || app.contains("telegram") -> {
                val pkg = launcher.find("telegram")?.pkg
                val i = Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?phone=$intl"))
                if (pkg != null) i.setPackage(pkg)
                if (ctx.startSafely(i)) ok("چت ${m.name} در تلگرام باز شد.") else fail("نتوانستم چت را در تلگرام باز کنم.")
            }
            app == "پیامک" || app == "اس ام اس" || app == "sms" ->
                if (ctx.startSafely(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$digits")))) ok("پیامک‌های ${m.name} باز شد.") else fail("برنامه پیامک پیدا نشد.")
            else -> fail("باز کردن چت مخاطب برای این برنامه هنوز پشتیبانی نمی‌شود. واتساپ، تلگرام یا پیامک را بگو.")
        }
    }

    fun openChatGpt(): ExecResult =
        if (launcher.launchPackage(CHATGPT_PACKAGE)) ok("ChatGPT باز شد.")
        else ExecResult("متوجه نشدم و برنامه ChatGPT هم روی گوشی نصب نیست.", false, slot = VoiceSlot.NO_CHATGPT)

    // ---------- pieces ----------

    private fun permissionResult(msg: String, permission: String) =
        ExecResult(msg, false, needsPermission = permission, slot = VoiceSlot.FAILED)

    private fun openSettingsResult(target: SettingsTarget): ExecResult =
        if (settings.open(target)) ok("${settings.label(target)} باز شد.") else fail("نتوانستم ${settings.label(target)} را باز کنم.")

    private suspend fun toggle(cmd: Command.Toggle): ExecResult {
        val word = if (cmd.on) "روشن" else "خاموش"
        val svc = a11y
        if (svc == null) {
            val target = when (cmd.toggle) {
                QuickToggle.WIFI -> SettingsTarget.WIFI
                QuickToggle.BLUETOOTH -> SettingsTarget.BLUETOOTH
                QuickToggle.AIRPLANE -> SettingsTarget.AIRPLANE
                QuickToggle.LOCATION -> SettingsTarget.LOCATION
                QuickToggle.NFC -> SettingsTarget.NFC
                QuickToggle.BATTERY_SAVER -> SettingsTarget.BATTERY
                else -> SettingsTarget.GENERAL
            }
            settings.open(target)
            return needA11y("برای ${word} کردن مستقیم ${cmd.toggle.fa} باید «دسترسی‌پذیری» POVIA فعال باشد؛ فعلاً صفحه تنظیمات را باز کردم.")
        }
        return when (svc.setTile(cmd.toggle.labels, cmd.on)) {
            TileResult.CHANGED -> ok("${cmd.toggle.fa} $word شد.")
            TileResult.ALREADY -> ok("${cmd.toggle.fa} از قبل $word بود.")
            TileResult.NOT_FOUND -> fail("دکمه ${cmd.toggle.fa} را در تنظیمات سریع پیدا نکردم. این گوشی نام دیگری برای آن دارد.")
        }
    }

    private fun global(act: GlobalAct): ExecResult {
        val svc = a11y ?: return needA11y("برای این کار باید «دسترسی‌پذیری» POVIA را فعال کنی.")
        val done = svc.global(act)
        val name = when (act) {
            GlobalAct.BACK -> "برگشتم."
            GlobalAct.HOME -> "رفتم به صفحه اصلی."
            GlobalAct.RECENTS -> "برنامه‌های اخیر باز شد."
            GlobalAct.NOTIFICATIONS -> "پنل اعلان‌ها باز شد."
            GlobalAct.QUICK_SETTINGS -> "تنظیمات سریع باز شد."
            GlobalAct.SCREENSHOT -> "اسکرین‌شات گرفته شد."
            GlobalAct.LOCK -> "صفحه قفل شد."
            GlobalAct.POWER_MENU -> "منوی خاموشی باز شد."
        }
        return if (done) ok(name) else fail("اندروید این کار را انجام نداد.")
    }

    private fun ringer(kind: RingerKind): ExecResult = try {
        when (kind) {
            RingerKind.SILENT -> try {
                audio.ringerMode = AudioManager.RINGER_MODE_SILENT
                ok("گوشی بی‌صدا شد.")
            } catch (e: SecurityException) {
                audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                ok("گوشی روی ویبره رفت. برای بی‌صدای کامل، دسترسی «مزاحم نشوید» لازم است.")
            }
            RingerKind.VIBRATE -> { audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE; ok("گوشی روی ویبره رفت.") }
            RingerKind.NORMAL -> { audio.ringerMode = AudioManager.RINGER_MODE_NORMAL; ok("حالت زنگ عادی شد.") }
        }
    } catch (e: Exception) {
        fail("تغییر حالت زنگ ممکن نشد.")
    }

    private fun brightness(mode: BrightnessMode): ExecResult {
        if (!Settings.System.canWrite(ctx)) {
            ctx.startSafely(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
            return fail("برای تغییر روشنایی باید «تغییر تنظیمات سیستم» را برای POVIA روشن کنی؛ صفحه‌اش را باز کردم.")
        }
        val cr = ctx.contentResolver
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        val cur = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
        val new = when (mode) {
            BrightnessMode.UP -> cur + 50
            BrightnessMode.DOWN -> cur - 50
            BrightnessMode.MAX -> 255
            BrightnessMode.MIN -> 10
        }.coerceIn(5, 255)
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, new)
        return ok("روشنایی روی ${new * 100 / 255} درصد قرار گرفت.")
    }

    private fun changeVolume(direction: Int): ExecResult {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val word = if (direction == AudioManager.ADJUST_RAISE) "زیاد" else "کم"
        return ok("صدای رسانه $word شد؛ الان $cur از $max است.")
    }

    private fun startOrFail(intent: Intent, okMsg: String, failMsg: String): ExecResult =
        if (ctx.startSafely(intent)) ok(okMsg) else fail(failMsg)

    companion object {
        const val CHATGPT_PACKAGE = "com.openai.chatgpt"
    }
}
