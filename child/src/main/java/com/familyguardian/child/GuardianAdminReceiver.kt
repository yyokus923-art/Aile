package com.familyguardian.child

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.UserManager

class GuardianAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        applyOwnerPolicies(context)
    }

    companion object {
        fun component(context: Context) = ComponentName(context, GuardianAdminReceiver::class.java)

        fun isDeviceOwner(context: Context): Boolean {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            return dpm.isDeviceOwnerApp(context.packageName)
        }

        fun applyOwnerPolicies(context: Context) {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            if (!dpm.isDeviceOwnerApp(context.packageName)) return
            // Prevent accidental removal while this device is enrolled and managed.
            dpm.setUninstallBlocked(component(context), context.packageName, true)
            // Keep normal Android settings and user visibility intact; no covert policy changes.
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                dpm.setUserRestriction(component(context), UserManager.DISALLOW_ADD_USER, true)
            }
        }
    }
}
