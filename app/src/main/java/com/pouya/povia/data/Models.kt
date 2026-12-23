package com.pouya.povia.data

enum class AssistantState { READY, LISTENING, PROCESSING, EXECUTING }

enum class ReplyMode { VOICE_AND_TEXT, TEXT_ONLY, VOICE_ONLY }

/** Where spoken replies come from. */
enum class VoiceSource { CUSTOM_THEN_TTS, TTS_ONLY, CUSTOM_ONLY }

/** Every fixed sentence POVIA can say. [label] is the exact sentence to record. */
enum class VoiceSlot(val label: String, val hint: String) {
    LISTENING("بفرما، گوش می‌دم", "وقتی شنود شروع می‌شود"),
    DONE("انجام شد", "اجرای موفق فرمان‌های عمومی"),
    NOT_UNDERSTOOD("متوجه نشدم، دوباره بگو", "وقتی فرمان فهمیده نشود"),
    FAILED("نشد انجامش بدم", "وقتی اجرای فرمان شکست بخورد"),
    CONFIRM("مطمئنی؟ تأیید می‌کنی؟", "قبل از تماس یا ارسال پیام"),
    CANCELLED("باشه، لغو شد", "وقتی فرمان لغو شود"),
    GREETING("سلام! چه کاری برات انجام بدم؟", "جواب سلام"),
    THANKS("خواهش می‌کنم", "جواب تشکر"),
    HOW_ARE_YOU("ممنون، آماده‌ام", "جواب احوال‌پرسی"),
    NAME("من پویا هستم", "وقتی اسمش را بپرسی"),
    OPENED("باز شد", "باز شدن برنامه، تنظیمات، دوربین، چت، نقشه"),
    NOT_FOUND("پیداش نکردم", "برنامه‌ای که نصب نیست"),
    ON("روشن شد", "چراغ‌قوه، وای‌فای، بلوتوث و غیره"),
    OFF("خاموش شد", "چراغ‌قوه، وای‌فای، بلوتوث و غیره"),
    ALREADY("از قبل همین‌طور بود", "وقتی چیزی از قبل روشن/خاموش بوده"),
    VOLUME_UP("صدا زیاد شد", "افزایش صدا"),
    VOLUME_DOWN("صدا کم شد", "کاهش صدا"),
    BRIGHTNESS("روشنایی تغییر کرد", "تغییر روشنایی"),
    SILENT("گوشی بی‌صدا شد", "حالت بی‌صدا"),
    VIBRATE("گوشی روی ویبره رفت", "حالت ویبره"),
    NORMAL_RING("حالت زنگ عادی شد", "حالت زنگ"),
    SCREENSHOT("اسکرین‌شات گرفته شد", "بعد از اسکرین‌شات"),
    PANEL_OPENED("پنل باز شد", "اعلان‌ها، تنظیمات سریع، برنامه‌های اخیر"),
    LOCKED("صفحه قفل شد", "قفل صفحه"),
    ALARM_SET("آلارم تنظیم شد", "بعد از ساختن آلارم"),
    TIMER_SET("تایمر شروع شد", "بعد از ساختن تایمر"),
    MSG_SENT("پیام ارسال شد", "ارسال موفق پیام"),
    MSG_READY("پیام آماده شد، دکمه ارسال را بزن", "وقتی ارسال خودکار ممکن نیست"),
    CALLING("در حال تماس", "تماس مستقیم"),
    DIALER("شماره‌گیر باز شد، دکمه تماس را بزن", "تماس از طریق شماره‌گیر"),
    CONTACT_NOT_FOUND("مخاطب را پیدا نکردم", "مخاطب ناشناس"),
    ASK_BODY("چه پیامی بفرستم؟", "وقتی متن پیام نگفته‌ای"),
    NEED_A11Y("دسترسی‌پذیری را فعال کن", "وقتی دسترسی‌پذیری خاموش است"),
    NEED_PERM("مجوز لازم است", "وقتی مجوزی داده نشده"),
    SEARCHING("جست‌وجو شد", "جست‌وجوی وب"),
    NO_CHATGPT("ChatGPT نصب نیست", "وقتی ChatGPT روی گوشی نیست"),
    TAPPED("روش زدم", "لمس دکمه"),
    TYPED("نوشتم", "تایپ متن"),
    SCROLLED("اسکرول شد", "اسکرول")
}

/** Which engine turns your voice into text. */
enum class SpeechEngine { AUTO, VOSK, GOOGLE }

enum class SettingsTarget {
    WIFI, BLUETOOTH, SOUND, DISPLAY, LOCATION, BATTERY, APPS, AIRPLANE, NFC, DATE,
    LANGUAGE, STORAGE, ACCESSIBILITY, GENERAL
}

enum class GlobalAct { BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, SCREENSHOT, LOCK, POWER_MENU }

/** Quick-settings tiles POVIA can flip through the accessibility service. */
enum class QuickToggle(val fa: String, val labels: List<String>) {
    WIFI("وای‌فای", listOf("Wi-Fi", "WiFi", "WLAN", "وای‌فای", "وای فای", "Internet", "اینترنت")),
    BLUETOOTH("بلوتوث", listOf("Bluetooth", "بلوتوث")),
    AIRPLANE("حالت پرواز", listOf("Airplane mode", "Flight mode", "Airplane", "حالت پرواز", "پرواز")),
    ROTATION("چرخش خودکار", listOf("Auto-rotate", "Auto rotate", "Rotation", "چرخش خودکار", "چرخش")),
    DND("مزاحم نشوید", listOf("Do not disturb", "Do Not Disturb", "DND", "مزاحم نشوید")),
    LOCATION("موقعیت مکانی", listOf("Location", "موقعیت مکانی", "موقعیت")),
    HOTSPOT("هات‌اسپات", listOf("Hotspot", "Mobile hotspot", "هات‌اسپات", "نقطه اتصال", "اشتراک اینترنت")),
    MOBILE_DATA("داده همراه", listOf("Mobile data", "Data", "داده تلفن همراه", "داده همراه")),
    BATTERY_SAVER("صرفه‌جویی باتری", listOf("Battery Saver", "Power saving", "صرفه‌جویی باتری", "صرفه جویی")),
    NFC("NFC", listOf("NFC"))
}

enum class RingerKind { SILENT, VIBRATE, NORMAL }
enum class MediaAct { PLAY_PAUSE, PLAY, PAUSE, NEXT, PREV }
enum class BrightnessMode { UP, DOWN, MAX, MIN }
enum class Talk { GREETING, NAME, HOW_ARE_YOU, THANKS, JOKE }

sealed interface Command {
    data class OpenApp(val query: String) : Command
    /** Short phrase that may be just an app name; ignored if no app matches. */
    data class MaybeApp(val query: String) : Command
    data class OpenSettings(val target: SettingsTarget) : Command
    data class Toggle(val toggle: QuickToggle, val on: Boolean) : Command
    data object VolumeUp : Command
    data object VolumeDown : Command
    data class VolumeSet(val percent: Int) : Command
    data class Ringer(val kind: RingerKind) : Command
    data class Brightness(val mode: BrightnessMode) : Command
    data object OpenCamera : Command
    data object OpenGallery : Command
    data object OpenCalculator : Command
    data class Flashlight(val on: Boolean) : Command
    data class Call(val query: String) : Command
    /** [target] holds the words before the message body (recipient + app name). */
    data class SendMessage(val target: String, val body: String, val app: String?) : Command
    /** Opens the chat with a contact (WhatsApp by default). */
    data class OpenChat(val target: String, val app: String?) : Command
    data class Global(val act: GlobalAct) : Command
    data class ClickText(val label: String) : Command
    data class TypeText(val text: String) : Command
    data class Scroll(val down: Boolean) : Command
    data class Media(val act: MediaAct) : Command
    data object TimeNow : Command
    data object DateToday : Command
    data object BatteryLevel : Command
    data class SetAlarm(val hour: Int, val minute: Int) : Command
    data class SetTimer(val seconds: Int) : Command
    data class WebSearch(val query: String) : Command
    data class Navigate(val place: String) : Command
    data class Calculate(val expression: String) : Command
    data class SmallTalk(val kind: Talk) : Command
    data object Unknown : Command
}

sealed interface PendingAction {
    data class Call(val name: String, val number: String) : PendingAction
    data class SendMessage(val name: String, val number: String, val body: String, val app: String?) : PendingAction
}

data class ExecResult(
    val message: String,
    val success: Boolean,
    val pending: PendingAction? = null,
    val needsPermission: String? = null,
    val needsAccessibility: Boolean = false,
    val notUnderstood: Boolean = false,
    /** When set, a recorded clip for this slot replaces the spoken message. Null = always speak [message]. */
    val slot: VoiceSlot? = null
)

data class HistoryItem(val command: String, val reply: String, val time: Long)

data class AppSettings(
    val language: String = "fa-IR",
    val ttsVolume: Float = 1f,
    val ttsRate: Float = 0.95f,
    val replyMode: ReplyMode = ReplyMode.VOICE_AND_TEXT,
    val voiceSource: VoiceSource = VoiceSource.CUSTOM_THEN_TTS,
    val saveHistory: Boolean = true,
    val wakeWord: Boolean = false,
    val engine: SpeechEngine = SpeechEngine.AUTO
)

data class UiState(
    val state: AssistantState = AssistantState.READY,
    val recognized: String = "",
    val partial: String = "",
    val reply: String = "",
    val error: String? = null,
    val pending: PendingAction? = null,
    val history: List<HistoryItem> = emptyList(),
    val speechAvailable: Boolean = true,
    val needsAccessibility: Boolean = false
)
