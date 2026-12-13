package com.familyguardian.child

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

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
            // Device Owner privileges are used only for parent-configured app limits.
            // No uninstall lock or global user restrictions are applied automatically.
            isDeviceOwner(context)
        }
    }
}
