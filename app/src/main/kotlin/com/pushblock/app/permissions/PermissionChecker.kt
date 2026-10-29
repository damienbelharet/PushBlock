package com.pushblock.app.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.pushblock.app.service.ProtectionMonitor

/** Lit l'état réel des permissions (à rappeler à chaque onResume). */
object PermissionChecker {
    fun read(context: Context): PermissionStatus {
        val ctx = context.applicationContext
        return PermissionStatus(
            camera = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
            notifications = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
            accessibility = ProtectionMonitor.isAccessibilityEnabled(ctx),
            batteryExempt = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName),
        )
    }
}
