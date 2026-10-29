package com.pushblock.app.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import android.telecom.TelecomManager

/** Applis qu'on ne peut pas surveiller (sinon on pourrait se bloquer hors de l'appli, du téléphone ou des réglages). */
object MonitorableApps {
    const val SETTINGS_PACKAGE = "com.android.settings"
    const val SYSTEMUI_PACKAGE = "com.android.systemui"

    /** Packages interdits : PushBlock, les réglages, systemui et les applis par défaut [defaults] (lanceur, téléphone, SMS). */
    fun forbidden(ownPackage: String, defaults: Collection<String?>): Set<String> =
        defaults.filterNotNull().toSet() + ownPackage + SETTINGS_PACKAGE + SYSTEMUI_PACKAGE

    fun filter(packages: Set<String>, forbidden: Set<String>): Set<String> = packages - forbidden

    /** Lanceur, Téléphone et SMS par défaut de cet appareil (lus à chaque appel, ils peuvent changer). */
    fun forbidden(context: Context): Set<String> {
        val pm = context.packageManager
        val home = pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
        val dialer = runCatching { context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()
        val sms = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
        val defaults = listOf(home, dialer, sms)
        return forbidden(context.packageName, defaults)
    }
}
