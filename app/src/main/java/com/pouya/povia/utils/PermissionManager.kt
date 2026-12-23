package com.pouya.povia.utils

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

object PermissionManager {

    enum class Kind { RUNTIME, OVERLAY, ACCESSIBILITY, WRITE_SETTINGS }

    data class Item(
        val id: String,
        val title: String,
        val why: String,
        val granted: Boolean,
        val kind: Kind,
        val permission: String?,
        val required: Boolean
    )

    fun granted(ctx: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED

    fun hasMic(ctx: Context) = granted(ctx, Manifest.permission.RECORD_AUDIO)
    fun hasContacts(ctx: Context) = granted(ctx, Manifest.permission.READ_CONTACTS)
    fun hasCallPhone(ctx: Context) = granted(ctx, Manifest.permission.CALL_PHONE)
    fun hasNotifications(ctx: Context) =
        Build.VERSION.SDK_INT < 33 || granted(ctx, Manifest.permission.POST_NOTIFICATIONS)

    fun hasOverlay(ctx: Context) = Settings.canDrawOverlays(ctx)
    fun hasAccessibility(ctx: Context) =
        com.pouya.povia.services.PoviaAccessibilityService.isEnabled(ctx)
    fun hasWriteSettings(ctx: Context) = Settings.System.canWrite(ctx)

    fun accessibilityIntent() = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    fun writeSettingsIntent(ctx: Context) = Intent(
        Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")
    )

    fun ignoringBatteryOptimizations(ctx: Context): Boolean {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }

    fun overlayIntent(ctx: Context) = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${ctx.packageName}")
    )

    fun appDetailsIntent(ctx: Context) = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", ctx.packageName, null)
    )

    fun batteryIntent() = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

    /** Title and explanation shown before a runtime permission is requested. */
    fun explain(permission: String): Pair<String, String> = when (permission) {
        Manifest.permission.RECORD_AUDIO -> "دسترسی به میکروفون" to
            "POVIA برای شنیدن فرمان صوتی تو به میکروفون نیاز دارد. فقط وقتی دکمه میکروفون را می‌زنی گوش می‌دهد و صدا را ذخیره نمی‌کند. تشخیص گفتار را سرویس گفتار خود گوشی (معمولاً Google) انجام می‌دهد."
        Manifest.permission.POST_NOTIFICATIONS -> "نمایش اعلان" to
            "حالت آماده‌باش با یک اعلان دائمی نشان داده می‌شود تا بدانی سرویس روشن است و بتوانی از اعلان شنود را شروع یا سرویس را متوقف کنی."
        Manifest.permission.READ_CONTACTS -> "دسترسی به مخاطبین" to
            "برای فرمان‌هایی مثل «با علی تماس بگیر»، POVIA باید نام را میان مخاطبینت جست‌وجو کند. مخاطبین جایی ذخیره یا ارسال نمی‌شوند."
        Manifest.permission.SEND_SMS -> "ارسال پیامک" to
            "اگر این مجوز را بدهی، بعد از تأیید تو پیامک مستقیم ارسال می‌شود. بدون آن، متن پیامک در برنامه پیامک آماده می‌شود."
        Manifest.permission.CALL_PHONE -> "تماس مستقیم" to
            "اگر این مجوز را بدهی، بعد از تأیید تو تماس مستقیم برقرار می‌شود. بدون آن، فقط شماره‌گیر باز می‌شود و خودت دکمه تماس را می‌زنی."
        else -> "مجوز لازم" to "این قابلیت به یک مجوز نیاز دارد."
    }

    fun items(ctx: Context): List<Item> {
        fun runtime(id: String, perm: String, required: Boolean, isGranted: Boolean = granted(ctx, perm)): Item {
            val (title, why) = explain(perm)
            return Item(id, title, why, isGranted, Kind.RUNTIME, perm, required)
        }
        return listOf(
            runtime("mic", Manifest.permission.RECORD_AUDIO, true),
            runtime("notif", Manifest.permission.POST_NOTIFICATIONS, false, hasNotifications(ctx)),
            Item(
                "overlay", "نمایش روی برنامه‌های دیگر",
                "برای حباب شناور و اجرای فرمان‌ها وقتی برنامه‌ی دیگری روی صفحه است.",
                hasOverlay(ctx), Kind.OVERLAY, null, false
            ),
            runtime("contacts", Manifest.permission.READ_CONTACTS, false),
            runtime("call", Manifest.permission.CALL_PHONE, false),
            runtime("sms", Manifest.permission.SEND_SMS, false),
            Item(
                "a11y", "دسترسی‌پذیری (کنترل برنامه‌های دیگر)",
                "برای پیام‌رسانی خودکار، اسکرین‌شات، پنل اعلان، برگشت/خانه، روشن و خاموش کردن وای‌فای و بلوتوث، لمس و تایپ در برنامه‌ها.",
                hasAccessibility(ctx), Kind.ACCESSIBILITY, null, false
            ),
            Item(
                "writesettings", "تغییر تنظیمات سیستم",
                "فقط برای تغییر روشنایی صفحه با فرمان صوتی.",
                hasWriteSettings(ctx), Kind.WRITE_SETTINGS, null, false
            )
        )
    }
}
