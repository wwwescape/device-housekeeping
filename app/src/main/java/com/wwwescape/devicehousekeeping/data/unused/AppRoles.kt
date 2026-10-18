package com.wwwescape.devicehousekeeping.data.unused

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.WallpaperManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import androidx.core.app.NotificationManagerCompat

/** Finds apps that do their job without ever being opened, because the user put them in charge
 * of something: the keyboard, the home screen, accessibility, notifications, the screen saver… */
internal object AppRoles {

    /** Each source is optional: TVs and watches lack some of these services. */
    fun activePackages(context: Context): Set<String> = buildSet {
        fun source(read: () -> Iterable<String?>) {
            runCatching(read).getOrNull()?.forEach { if (it != null) add(it) }
        }
        source { context.getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName } }
        source {
            context.getSystemService(AccessibilityManager::class.java)
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .map { it.resolveInfo?.serviceInfo?.packageName }
        }
        source { NotificationManagerCompat.getEnabledListenerPackages(context) }
        source { context.getSystemService(DevicePolicyManager::class.java).activeAdmins.orEmpty().map { it.packageName } }
        source { listOf(WallpaperManager.getInstance(context).wallpaperInfo?.packageName) }
        source { listOf(context.getSystemService(TelecomManager::class.java).defaultDialerPackage) }
        source { listOf(Telephony.Sms.getDefaultSmsPackage(context)) }
        source { listOf(defaultHandler(context, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))) }
        source { listOf(defaultHandler(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")))) }
        source { componentsIn(context, "screensaver_components") }
        source { componentsIn(context, "autofill_service") }
    }

    private fun defaultHandler(context: Context, intent: Intent): String? =
        context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName

    /** Settings without a public constant; a device that doesn't share one is simply skipped. */
    private fun componentsIn(context: Context, setting: String): List<String?> =
        Settings.Secure.getString(context.contentResolver, setting).orEmpty()
            .split(',')
            .map { ComponentName.unflattenFromString(it)?.packageName }
}
