package com.gpssimlab.sim

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat

/** Read-only checks describing whether the device is ready for simulation. */
data class DeviceReadiness(
    val developerOptionsEnabled: Boolean,
    val selectedAsMockApp: Boolean,
    val fineLocationGranted: Boolean,
    val coarseLocationGranted: Boolean,
    val notificationsGranted: Boolean,
    val locationServicesEnabled: Boolean,
) {
    val canSimulate: Boolean get() = selectedAsMockApp && (fineLocationGranted || coarseLocationGranted)
}

object MockLocationStatus {

    /**
     * True when the user picked this app in Developer options > "Select mock location app".
     * Android records that choice as the MOCK_LOCATION app-op; there is no runtime permission dialog for it.
     */
    fun isSelectedMockApp(context: Context): Boolean = try {
        val ops = context.getSystemService(AppOpsManager::class.java)
        ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), context.packageName) ==
            AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) {
        false
    }

    fun isDeveloperOptionsEnabled(context: Context): Boolean =
        Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1

    fun readiness(context: Context): DeviceReadiness {
        fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
        val lm = context.getSystemService(LocationManager::class.java)
        return DeviceReadiness(
            developerOptionsEnabled = isDeveloperOptionsEnabled(context),
            selectedAsMockApp = isSelectedMockApp(context),
            fineLocationGranted = granted(Manifest.permission.ACCESS_FINE_LOCATION),
            coarseLocationGranted = granted(Manifest.permission.ACCESS_COARSE_LOCATION),
            notificationsGranted = if (android.os.Build.VERSION.SDK_INT >= 33) granted(Manifest.permission.POST_NOTIFICATIONS) else true,
            locationServicesEnabled = runCatching { lm.isLocationEnabled }.getOrDefault(false),
        )
    }

    fun developerSettingsIntent(): Intent =
        Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun deviceInfoIntent(): Intent =
        Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun appSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun locationSettingsIntent(): Intent =
        Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
