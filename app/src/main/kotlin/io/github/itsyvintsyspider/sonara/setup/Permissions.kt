package io.github.itsyvintsyspider.sonara.setup

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager

data class PermissionStatus(val dump: Boolean, val notifications: Boolean, val battery: Boolean) {
    val allGranted get() = dump && notifications && battery
}

fun Context.hasDump() = granted(Manifest.permission.DUMP)

fun Context.permissionStatus() = PermissionStatus(
    dump = hasDump(),
    notifications = granted(Manifest.permission.POST_NOTIFICATIONS),
    battery = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName),
)

private fun Context.granted(permission: String) =
    checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
