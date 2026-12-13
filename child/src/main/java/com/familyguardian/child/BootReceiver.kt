package com.familyguardian.child

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val prefs = context.getSharedPreferences("family_guardian_child", Context.MODE_PRIVATE)
        val deviceId = prefs.getString("device_id", null)
        val server = prefs.getString("server", null)
        if (deviceId.isNullOrBlank() || server.isNullOrBlank()) return
        try {
            val service = Intent(context, GuardianMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(service)
            else context.startService(service)
        } catch (_: Exception) {
            // Android may defer background work; the user can reopen the app to resume monitoring.
        }
    }
}
