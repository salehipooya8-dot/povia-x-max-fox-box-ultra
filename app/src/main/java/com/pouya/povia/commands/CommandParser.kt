package com.pouya.povia.commands

import com.pouya.povia.data.BrightnessMode
import com.pouya.povia.data.Command
import com.pouya.povia.data.GlobalAct
import com.pouya.povia.data.MediaAct
import com.pouya.povia.data.QuickToggle
import com.pouya.povia.data.RingerKind
import com.pouya.povia.data.SettingsTarget
import com.pouya.povia.data.Talk
import com.pouya.povia.utils.NumberWords
import com.pouya.povia.utils.TextUtils
import kotlin.math.abs

/**
 * Flexible rule-based understanding of Persian/English requests.
 * Extra polite words, word order and small recognition mistakes are tolerated:
 * keywords are searched anywhere in the sentence (spaces ignored) and long keywords
 * also match with one wrong letter.
 */
class CommandParser {

    enum class Confirmation { YES, NO, NONE }

    private fun ns(vararg w: String) = w.map { TextUtils.normalize(it) }.toSet()

    private val ignored = ns("پویا", "پوویا", "پوییا", "povia", "poya", "pouya", "هی", "hey", "لطفا", "please")
    private val yesWords = ns("بله", "آره", "باشه", "تایید", "تأیید", "بزن", "بفرست", "yes", "ok", "okay", "sure")
    private val noWords = ns("نه", "نخیر", "لغو", "کنسل", "بیخیال", "نکن", "نمیخوام", "no", "cancel", "stop")
    private val appFillers = ns(
        "باز", "بازکن", "کن", "کنی", "کنید", "بکن", "اجرا", "را", "رو", "برنامه", "ی", "اپلیکیشن", "اپ", "app",
        "open", "launch", "start", "run", "برو", "به", "بزن", "the", "my", "میشه", "میتونی", "میخوام", "برام",
        "برای", "من", "یه", "یک", "لطفا", "ببین", "الان", "همین", "حالا", "خب", "دوباره", "بیار", "بالا"
    )
    private val sequenceSplit = Regex(" (?:و )?(?:بعد از اون|بعد از ان|بعد از این|بعدش|سپس|بعد(?! از ظهر)) ")
    private val messageApps = listOf(
        "واتساپ", "واتس اپ", "واتساب", "whatsapp", "تلگرام", "telegram", "ایتا", "eitaa", "بله", "روبیکا",
        "سروش", "اینستاگرام", "instagram", "پیامک", "اس ام اس", "sms"
    ).map { TextUtils.normalize(it) }

    private val jokes = listOf(Talk.JOKE)

    fun confirmation(text: String): Confirmation {
        val words = TextUtils.normalize(text).split(" ").filter { it.isNotBlank() }
        if (words.any { it in noWords }) return Confirmation.NO
        if (words.any { it in yesWords }) return Confirmation.YES
        return Confirmation.NONE
    }

    /** One sentence may hold several commands ("... و ... " / "... بعد ..."). */
    fun parseAll(raw: String): List<Command> {
        val t = clean(raw)
        if (t.isBlank()) return listOf(Command.Unknown)

        val seq = sequenceSplit.split(t).filter { it.isNotBlank() }
        if (seq.size > 1) {
            val cmds = seq.map { parseOne(it) }
            if (cmds.none { it is Command.Unknown }) return cmds
        }

        val whole = parseOne(t)
        val single = whole is Command.SendMessage || whole is Command.Calculate || whole is Command.WebSearch ||
            whole is Command.TypeText || whole is Command.Navigate || whole is Command.SetAlarm
        if (!single && " و " in t) {
            val parts = t.split(" و ").filter { it.isNotBlank() }.map { parseOne(it) }
            val concrete = parts.size >= 2 && parts.all {
                it !is Command.Unknown && it !is Command.MaybeApp && it !is Command.SmallTalk
            }
            if (concrete) return parts
        }
        return listOf(whole)
    }

    fun parse(raw: String): Command = parseAll(raw).first()

    private fun clean(raw: String): String =
        TextUtils.normalize(raw).split(" ").filter { it.isNotBlank() && it !in ignored }
            .joinToString(" ").replace("جست و جو", "جستجو")

    private fun has(c: String, vararg keys: String) = keys.any { c.contains(TextUtils.key(it)) }

    /** Like [has] but long single-word keys also match with one wrong letter. */
    private fun hasF(tokens: List<String>, c: String, vararg keys: String): Boolean {
        if (has(c, *keys)) return true
        return keys.any { k ->
            val nk = TextUtils.key(k)
            nk.length >= 5 && tokens.any { abs(it.length - nk.length) <= 1 && TextUtils.levenshtein(it, nk) <= 1 }
        }
    }

    private fun parseOne(t: String): Command {
        val tokens = t.split(" ").filter { it.isNotBlank() }
        val c = t.replace(" ", "")
        if (tokens.isEmpty()) return Command.Unknown

        // ---- small talk ----
        if (has(c, "جوک", "لطیفه", "جک بگو", "joke")) return Command.SmallTalk(Talk.JOKE)
        if (tokens.size <= 6) {
            if (has(c, "اسمتچیه", "اسمتچیست", "توکیهستی", "کیهستی", "خودتومعرفی", "whatsyourname")) return Command.SmallTalk(Talk.NAME)
            if (has(c, "حالتچطوره", "حالتچطور", "چطوری", "خوبی", "howareyou")) return Command.SmallTalk(Talk.HOW_ARE_YOU)
            if (has(c, "مرسی", "ممنون", "تشکر", "دستتدردنکنه", "سپاس", "thanks", "thankyou")) return Command.SmallTalk(Talk.THANKS)
            if (tokens.size <= 3 && tokens.any { it in ns("سلام", "درود", "hi", "hello", "صبحبخیر", "شببخیر") }) {
                return Command.SmallTalk(Talk.GREETING)
            }
        }

        // ---- messages ----
        if (has(c, "پیامبده", "پیامبفرست", "پیامبزن", "پیامارسال", "ارسالپیام", "پیامبنویس", "sendmessage", "sendatext",
                "اساماس", "پیامکبده", "پیامکبفرست", "پیامکبزن") && !has(c, "بخوان")
        ) {
            val body = messageBody(t)
            val target = if (body == null) t else t.substring(0, t.indexOf(body).coerceAtLeast(0))
            val app = messageApps.firstOrNull { TextUtils.containsWord(target, it) }
            return Command.SendMessage(target.trim(), body.orEmpty(), app)
        }

        // ---- open a chat ----
        if (has(c, "چت", "گفتگو", "مکالمه", "chatwith", "openchat") && has(c, "باز", "برو", "بیار", "open") &&
            !has(c, "جیپیتی", "chatgpt", "جیپیتی")
        ) {
            val app = messageApps.firstOrNull { TextUtils.containsWord(t, it) }
            return Command.OpenChat(t, app)
        }

        // ---- calls ----
        if (hasF(tokens, c, "تماسبگیر", "زنگبزن", "تلفنبزن", "شمارهبگیر", "تماسبگیرید", "call", "dial", "phone")) {
            val q = tokens.filter { it !in callNoise }.joinToString(" ")
            if (q.isNotBlank()) return Command.Call(q)
        }

        // ---- accessibility globals ----
        if (hasF(tokens, c, "اسکرینشات", "اسکرینشوت", "عکسازصفحه", "screenshot", "کپچر")) return Command.Global(GlobalAct.SCREENSHOT)
        if (has(c, "تنظیماتسریع", "پنلتنظیمات", "quicksettings", "منویسریع", "پردهتنظیمات")) return Command.Global(GlobalAct.QUICK_SETTINGS)
        if (hasF(tokens, c, "پنلاعلان", "اعلانها", "نوتیفیکیشن", "نوتیف", "notification", "پردهاعلان", "سایهاعلان", "اعلان")) {
            return Command.Global(GlobalAct.NOTIFICATIONS)
        }
        if (has(c, "منویخاموشی", "powermenu", "خاموشکنگوشی", "خاموشکنموبایل")) return Command.Global(GlobalAct.POWER_MENU)
        if (has(c, "قفلکن", "قفلصفحه", "lockscreen", "صفحهروخاموش", "صفحهراخاموش", "خاموشکنصفحه", "lockphone")) return Command.Global(GlobalAct.LOCK)
        if (has(c, "صفحهاصلی", "هوم", "homescreen", "gohome") || tokens.contains("home")) return Command.Global(GlobalAct.HOME)
        if (has(c, "برنامههایاخیر", "برنامههایاخیر", "چندوظیفه", "recentapps", "recents")) return Command.Global(GlobalAct.RECENTS)
        if (tokens.any { it in ns("برگرد", "بک", "back") } || has(c, "بازگشت", "برگردعقب", "goback")) {
            if (!has(c, "برنامه") || tokens.size <= 3) return Command.Global(GlobalAct.BACK)
        }

        // ---- alarm / timer ----
        if (has(c, "تایمر", "timer", "زمانسنج", "شمارشمعکوس")) {
            val s = durationSeconds(tokens)
            return if (s > 0) Command.SetTimer(s) else Command.OpenApp("ساعت")
        }
        if (has(c, "الارم", "alarm", "بیدارمکن", "بیدارباش", "ساعتبذار") && !has(c, "چنده")) {
            return parseAlarm(tokens, c) ?: Command.OpenApp("ساعت")
        }

        // ---- search & navigation ----
        if (has(c, "مسیر", "مسیریابی", "navigate", "directions", "نزدیکترین", "نزدیکتر")) {
            val place = tokens.filter { it !in navNoise }.joinToString(" ")
            return Command.Navigate(place)
        }
        if (has(c, "سرچ", "جستجو", "گوگلکن", "search", "googleit")) {
            val q = tokens.filter { it !in searchNoise }.joinToString(" ")
            if (q.isNotBlank()) return Command.WebSearch(q)
        }

        // ---- information ----
        if (has(c, "ساعتچنده", "ساعتچنداست", "چهساعتیه", "چهساعتهه", "whattime", "timeisit") || (tokens.size <= 3 && tokens.contains("ساعت"))) {
            return Command.TimeNow
        }
        if (!has(c, "تنظیم") && has(c, "تاریخ", "امروزچندمه", "چندمهامروز", "امروزچهروز", "امروزچندشنبه", "whatdate", "todaysdate", "روزهفته")) return Command.DateToday
        if (has(c, "باتری", "شارژ", "battery") && has(c, "چقدر", "چنده", "درصد", "چندتا", "وضعیت", "level", "percent", "چطوره", "مونده")) {
            return Command.BatteryLevel
        }

        // ---- flashlight ----
        if (has(c, "چراغقوه", "چراغقوه", "flashlight", "torch", "فلش")) {
            return Command.Flashlight(on = !has(c, "خاموش", "off", "غیرفعال"))
        }

        // ---- on/off settings ----
        val toggle = toggleOf(c)
        if (toggle != null && !has(c, "تنظیم", "setting")) {
            val off = has(c, "خاموش", "غیرفعال", "قطع", "ببند", "disable") || tokens.contains("off")
            val on = has(c, "روشن", "فعال", "باز", "وصل", "enable", "بزن") || tokens.contains("on")
            return when {
                off -> Command.Toggle(toggle, false)
                on -> Command.Toggle(toggle, true)
                else -> Command.OpenSettings(targetFor(toggle))
            }
        }

        // ---- brightness ----
        if (has(c, "روشنایی", "نورصفحه", "brightness", "نورگوشی", "نورموبایل") && !has(c, "تنظیم")) {
            val mode = when {
                has(c, "حداکثر", "بیشترین", "فول", "ماکس", "max") -> BrightnessMode.MAX
                has(c, "حداقل", "کمترین", "min") -> BrightnessMode.MIN
                has(c, "زیاد", "بالا", "بیشتر", "روشنتر", "افزایش") -> BrightnessMode.UP
                has(c, "کم", "پایین", "تاریکتر", "کاهش", "کمتر") -> BrightnessMode.DOWN
                else -> null
            }
            return if (mode != null) Command.Brightness(mode) else Command.OpenSettings(SettingsTarget.DISPLAY)
        }

        // ---- ringer / volume ----
        if (has(c, "بیصدا", "سایلنت", "silent", "میوت", "mute", "خفهکن", "قطعصدا", "صداروقطع")) return Command.Ringer(RingerKind.SILENT)
        if (has(c, "ویبره", "لرزش", "vibrate")) return Command.Ringer(RingerKind.VIBRATE)
        if (has(c, "حالتزنگ", "حالتعادی", "حالتنرمال", "ringermode")) return Command.Ringer(RingerKind.NORMAL)

        if (has(c, "صدا", "volume", "ولوم", "صوت") && !has(c, "تنظیم", "setting")) {
            if (has(c, "حداکثر", "ماکس", "فول", "بیشترین", "max")) return Command.VolumeSet(100)
            if (has(c, "حداقل", "کمترین")) return Command.VolumeSet(0)
            val pct = NumberWords.extract(tokens).firstOrNull()?.value
            if (pct != null && pct in 0..100 && has(c, "درصد", "روی", "%", "percent", "برسون", "بذار")) return Command.VolumeSet(pct)
            val up = has(c, "زیاد", "بالا", "افزایش", "بلند", "up", "increase", "raise", "louder", "بیشتر")
            val down = has(c, "کم", "کاهش", "پایین", "down", "decrease", "lower", "quieter", "آهسته")
            if (up && !down) return Command.VolumeUp
            if (down && !up) return Command.VolumeDown
        }

        // ---- media keys ----
        val musicWord = has(c, "اهنگ", "موزیک", "music", "ترک", "song")
        if (has(c, "بعدی", "next", "ردکن") && (musicWord || tokens.size <= 3)) return Command.Media(MediaAct.NEXT)
        if (has(c, "قبلی", "previous") && (musicWord || tokens.size <= 3)) return Command.Media(MediaAct.PREV)
        if (has(c, "پاز", "pause", "توقف", "متوقف") && (musicWord || tokens.size <= 3)) return Command.Media(MediaAct.PAUSE)
        if (has(c, "پخشکن", "پلی", "play", "ادامهبده", "اهنگبذار", "موزیکبذار") && tokens.size <= 5) return Command.Media(MediaAct.PLAY)

        // ---- settings pages ----
        if (has(c, "تنظیم", "setting")) return Command.OpenSettings(settingsTarget(c))
        if (has(c, "باتری", "battery")) return Command.OpenSettings(SettingsTarget.BATTERY)

        // ---- camera / gallery / calculator ----
        if (hasF(tokens, c, "دوربین", "camera", "عکسبگیر", "عکسبنداز", "فیلمبگیر")) return Command.OpenCamera
        if (hasF(tokens, c, "گالری", "gallery")) return Command.OpenGallery
        if (has(c, "ماشینحساب", "calculator", "کالکولیتور")) return Command.OpenCalculator

        // ---- control other apps (accessibility) ----
        if (has(c, "اسکرول", "scroll") ||
            (has(c, "پایین", "بالا") && has(c, "برو", "بیار", "بکش") && !has(c, "صدا", "روشنایی", "نور"))
        ) {
            return Command.Scroll(down = has(c, "پایین", "down"))
        }
        Regex("^(?:بنویس|تایپ کن|تایپ|type|write) (.+)$").find(t)?.let { return Command.TypeText(it.groupValues[1]) }
        Regex("^(.+?) (?:رو |را )?(?:بنویس|تایپ کن)$").find(t)?.let { return Command.TypeText(it.groupValues[1]) }
        for (re in clickPatterns) {
            val m = re.find(t) ?: continue
            val label = m.groupValues[1].split(" ").filter { it !in ns("رو", "را", "کن") }.joinToString(" ").trim()
            if (label.isNotBlank()) return Command.ClickText(label)
        }

        // ---- calculation ----
        calcExpression(t)?.let { return Command.Calculate(it) }

        // ---- open an app (free wording) ----
        val hasOpen = has(c, "باز", "اجرا", "open", "launch", "برو", "start", "بیارالا") || tokens.contains("run")
        val name = tokens.filter { it !in appFillers }.joinToString(" ")
        if (hasOpen && name.isNotBlank()) return Command.OpenApp(t)
        if (tokens.size <= 3 && name.isNotBlank()) return Command.MaybeApp(t)
        return Command.Unknown
    }

    // ---------------- helpers ----------------

    private val callNoise = ns(
        "تماس", "بگیر", "بگیرید", "زنگ", "بزن", "بزنید", "تلفن", "شماره", "با", "به", "رو", "را", "call", "dial",
        "phone", "برام", "میشه", "میخوام", "کن", "لطفا"
    )
    private val navNoise = ns(
        "مسیر", "مسیریابی", "به", "تا", "نشون", "نشان", "بده", "بدی", "رو", "را", "برام", "پیدا", "کن", "navigate",
        "directions", "to", "نزدیکترین", "نزدیک", "ترین", "میخوام", "برو", "میشه"
    )
    private val searchNoise = ns(
        "سرچ", "جستجو", "گوگل", "کن", "کنید", "بکن", "در", "درباره", "مورد", "برای", "راجع", "به", "رو", "را",
        "search", "google", "for", "about", "اینترنت", "وب", "توی", "تو", "میشه", "برام"
    )
    private val clickPatterns = listOf(
        Regex("^(?:روی|رو) (.+?) (?:کلیک|بزن|لمس|تپ|فشار)(?: کن)?$"),
        Regex("^(?:کلیک|تپ|لمس) (?:کن )?(?:روی|رو) (.+)$"),
        Regex("^click (?:on )?(.+)$")
    )

    private fun messageBody(t: String): String? {
        val patterns = listOf(
            Regex("(?:پیام(?:ک)?|اس ام اس|sms) (?:بده|بفرست|بزن|ارسال کن|بنویس)(?: که| بگو| با متن| به این مضمون| متن)? (.+)$"),
            Regex(" (?:که|بگو|با متن|متنش|متن|بنویس|بگو که) (.+)$")
        )
        for (re in patterns) {
            val m = re.find(t) ?: continue
            val body = m.groupValues[1].trim()
            if (body.isNotBlank()) return body
        }
        return null
    }

    private fun toggleOf(c: String): QuickToggle? = when {
        has(c, "هاتسپات", "hotspot", "نقطهاتصال", "اشتراکاینترنت") -> QuickToggle.HOTSPOT
        has(c, "وایفای", "wifi", "wlan") -> QuickToggle.WIFI
        has(c, "بلوتوث", "بلوتوس", "bluetooth") -> QuickToggle.BLUETOOTH
        has(c, "حالتپرواز", "پرواز", "airplane", "flightmode") -> QuickToggle.AIRPLANE
        has(c, "چرخشخودکار", "چرخشصفحه", "چرخش", "autorotate", "rotation") -> QuickToggle.ROTATION
        has(c, "مزاحمنشو", "dnd", "donotdisturb") -> QuickToggle.DND
        has(c, "موقعیتمکانی", "لوکیشن", "location", "gps", "جیپیاس") -> QuickToggle.LOCATION
        has(c, "دادهموبایل", "دادههمراه", "دادهتلفنهمراه", "اینترنتهمراه", "اینترنتسیمکارت", "mobiledata", "اینترنتگوشی") -> QuickToggle.MOBILE_DATA
        has(c, "صرفهجویی", "باتریسیور", "batterysaver", "ذخیرهباتری") -> QuickToggle.BATTERY_SAVER
        has(c, "nfc", "انافسی") -> QuickToggle.NFC
        else -> null
    }

    private fun targetFor(t: QuickToggle) = when (t) {
        QuickToggle.WIFI -> SettingsTarget.WIFI
        QuickToggle.BLUETOOTH -> SettingsTarget.BLUETOOTH
        QuickToggle.AIRPLANE -> SettingsTarget.AIRPLANE
        QuickToggle.LOCATION -> SettingsTarget.LOCATION
        QuickToggle.BATTERY_SAVER -> SettingsTarget.BATTERY
        QuickToggle.NFC -> SettingsTarget.NFC
        QuickToggle.DND, QuickToggle.ROTATION -> SettingsTarget.DISPLAY
        QuickToggle.HOTSPOT, QuickToggle.MOBILE_DATA -> SettingsTarget.GENERAL
    }

    private fun settingsTarget(c: String): SettingsTarget = when {
        has(c, "وایفای", "wifi") -> SettingsTarget.WIFI
        has(c, "بلوتوث", "bluetooth") -> SettingsTarget.BLUETOOTH
        has(c, "پرواز", "airplane") -> SettingsTarget.AIRPLANE
        has(c, "nfc", "انافسی") -> SettingsTarget.NFC
        has(c, "صدا", "sound", "volume", "زنگ") -> SettingsTarget.SOUND
        has(c, "نمایش", "صفحه", "display", "screen", "روشنایی", "brightness") -> SettingsTarget.DISPLAY
        has(c, "موقعیت", "لوکیشن", "location", "gps") -> SettingsTarget.LOCATION
        has(c, "باتری", "battery") -> SettingsTarget.BATTERY
        has(c, "تاریخ", "date") -> SettingsTarget.DATE
        has(c, "زبان", "language") -> SettingsTarget.LANGUAGE
        has(c, "حافظه", "ذخیرهسازی", "storage") -> SettingsTarget.STORAGE
        has(c, "دسترسیپذیری", "accessibility") -> SettingsTarget.ACCESSIBILITY
        has(c, "برنامه", "اپ", "apps", "application") -> SettingsTarget.APPS
        else -> SettingsTarget.GENERAL
    }

    private fun durationSeconds(tokens: List<String>): Int {
        val nums = NumberWords.extract(tokens)
        var total = 0
        for ((i, tok) in tokens.withIndex()) {
            val mult = when (tok) {
                "ثانیه", "sec", "seconds", "second" -> 1
                "دقیقه", "minute", "minutes", "min" -> 60
                "ساعت", "hour", "hours" -> 3600
                else -> 0
            }
            if (mult == 0) continue
            val num = nums.firstOrNull { it.end == i - 1 }?.value
            val frac = when (tokens.getOrNull(i - 1)) { "نیم" -> 0.5; "ربع" -> 0.25; else -> null }
            total += when {
                num != null -> num * mult
                frac != null -> (frac * mult).toInt()
                else -> 0
            }
            if (num != null && tokens.getOrNull(i + 1) == "و" && tokens.getOrNull(i + 2) == "نیم") total += mult / 2
        }
        return total
    }

    private fun parseAlarm(tokens: List<String>, c: String): Command? {
        val nums = NumberWords.extract(tokens)
        val sIdx = tokens.indexOf("ساعت")
        val hourNum = (if (sIdx >= 0) nums.firstOrNull { it.start > sIdx } else null) ?: nums.firstOrNull() ?: return null
        var hour = hourNum.value
        var minute = 0
        val next = nums.firstOrNull { it.start > hourNum.end && it.start <= hourNum.end + 3 }
        if (next != null && next.value < 60) minute = next.value
        val window = tokens.drop(hourNum.end + 1).take(3)
        if ("نیم" in window) minute = 30
        if ("ربع" in window) minute = 15
        when {
            has(c, "بعدازظهر", "عصر", "غروب") -> if (hour < 12) hour += 12
            has(c, "ظهر") -> if (hour in 1..5) hour += 12
            has(c, "شب") -> if (hour in 6..11) hour += 12 else if (hour == 12) hour = 0
            has(c, "صبح") -> if (hour == 12) hour = 0
        }
        if (hour !in 0..23 || minute !in 0..59) return null
        return Command.SetAlarm(hour, minute)
    }

    private fun calcExpression(t: String): String? {
        if (!t.any { it.isDigit() }) return null
        var s = " $t "
        val rep = listOf(
            " ضرب در " to " * ", " ضربدر " to " * ", " ضرب " to " * ", " در " to " * ", " x " to " * ",
            " به علاوه " to " + ", " بعلاوه " to " + ", " جمع " to " + ", " مثبت " to " + ", " plus " to " + ",
            " منهای " to " - ", " منها " to " - ", " منفی " to " - ", " minus " to " - ",
            " تقسیم بر " to " / ", " تقسیم " to " / ", " بخش بر " to " / ", " divided by " to " / "
        )
        for ((a, b) in rep) s = s.replace(a, b)
        val expr = s.filter { it.isDigit() || it in "+-*/(). " }.trim()
        val hasOp = expr.any { it in "+-*/" }
        val numbers = Regex("\\d+(?:\\.\\d+)?").findAll(expr).count()
        return if (hasOp && numbers >= 2) expr else null
    }
}
